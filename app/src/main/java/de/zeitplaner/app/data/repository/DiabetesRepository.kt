package de.zeitplaner.app.data.repository

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import de.zeitplaner.app.data.healthconnect.HealthConnectAvailability
import de.zeitplaner.app.data.healthconnect.HealthConnectDataSource
import de.zeitplaner.app.data.healthconnect.HealthConnectStatus
import de.zeitplaner.app.data.local.GlucoseReadingDao
import de.zeitplaner.app.data.local.GlucoseReadingEntity
import de.zeitplaner.app.domain.diabetes.DiabetesSettings
import de.zeitplaner.app.domain.diabetes.DiabetesSettingsError
import de.zeitplaner.app.domain.diabetes.GlucoseAlarmEvaluator
import de.zeitplaner.app.domain.diabetes.GlucoseAlarmState
import de.zeitplaner.app.domain.diabetes.GlucoseCalculator
import de.zeitplaner.app.domain.diabetes.GlucoseCsv
import de.zeitplaner.app.domain.diabetes.GlucoseExportRow
import de.zeitplaner.app.domain.diabetes.GlucoseSource
import de.zeitplaner.app.domain.diabetes.GlucoseStatus
import de.zeitplaner.app.domain.diabetes.HealthConnectSyncPolicy
import de.zeitplaner.app.reminders.DiabetesAlarmNotifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

data class CsvImportSummary(
    val imported: Int = 0,
    val duplicates: Int = 0,
    val skipped: Int = 0,
    val errors: List<String> = emptyList(),
)

sealed interface AddReadingResult {
    data class Added(val id: Long) : AddReadingResult
    data object InvalidValue : AddReadingResult
}

enum class HealthSyncFailure {
    UNAVAILABLE,
    UPDATE_REQUIRED,
    PERMISSION_REQUIRED,
    ERROR,
}

sealed interface HealthSyncResult {
    data class Success(val fetched: Int, val imported: Int, val skipped: Int) : HealthSyncResult
    data class Failure(val reason: HealthSyncFailure) : HealthSyncResult
}

/**
 * Central local diabetes repository: glucose archive, CSV import/export, Health Connect sync and
 * threshold alarm evaluation. Nothing leaves the device.
 */
@Singleton
class DiabetesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: GlucoseReadingDao,
    private val settingsRepository: DiabetesSettingsRepository,
    private val healthConnect: HealthConnectDataSource,
    private val notifier: DiabetesAlarmNotifier,
) {
    val readings: Flow<List<GlucoseReadingEntity>> = dao.observeAll()
    val latestReading: Flow<GlucoseReadingEntity?> = dao.observeLatest()
    val settings: Flow<DiabetesSettings> = settingsRepository.settings
    val lastSyncAt: Flow<Long> = settingsRepository.lastSyncAt

    private val alarmMutex = Mutex()
    private val syncMutex = Mutex()

    suspend fun addManualReading(
        valueMgDl: Double,
        note: String,
        now: Long = System.currentTimeMillis(),
    ): AddReadingResult {
        if (!valueMgDl.isFinite() || valueMgDl !in GlucoseCalculator.MIN_MG_DL..GlucoseCalculator.MAX_MG_DL) {
            return AddReadingResult.InvalidValue
        }
        val id = dao.insertIgnore(
            GlucoseReadingEntity(
                valueMgDl = valueMgDl,
                timestamp = now,
                source = GlucoseSource.MANUAL,
                externalId = null,
                note = note.trim().take(500),
                createdAt = now,
            ),
        )
        if (id <= 0L) return AddReadingResult.InvalidValue
        evaluateAlarms(now)
        return AddReadingResult.Added(id)
    }

    suspend fun deleteReading(id: Long, now: Long = System.currentTimeMillis()) {
        val latestBefore = dao.getLatest()
        dao.deleteById(id)
        if (latestBefore?.id == id) {
            reconcileAfterDeletion(now)
        }
    }

    /**
     * Re-evaluates the alarm after the latest reading was deleted: either a remaining fresh
     * reading justifies a new alert, or the old alert state/notification is cleared.
     */
    private suspend fun reconcileAfterDeletion(now: Long) {
        alarmMutex.withLock {
            val settings = settingsRepository.currentSettings()
            val previous = settingsRepository.currentAlarmState()
            val latest = dao.getLatest()
            if (latest == null || !settings.alarmsEnabled || !GlucoseCalculator.isFresh(latest.timestamp, now)) {
                if (previous != GlucoseAlarmState()) {
                    settingsRepository.setAlarmState(GlucoseAlarmState())
                }
                notifier.cancel()
                return@withLock
            }
            val decision = GlucoseAlarmEvaluator.evaluate(
                valueMgDl = latest.valueMgDl,
                readingTimestamp = latest.timestamp,
                settings = settings,
                previous = GlucoseAlarmState(),
                now = now,
            )
            if (decision.state != previous) {
                settingsRepository.setAlarmState(decision.state)
            }
            val level: GlucoseStatus? = decision.alertLevel
            if (decision.shouldNotify && level != null) {
                notifier.notifyGlucoseAlarm(latest, level, settings)
            } else {
                notifier.cancel()
            }
        }
    }

    suspend fun deleteAllReadings() {
        dao.deleteAll()
        alarmMutex.withLock {
            settingsRepository.setAlarmState(GlucoseAlarmState())
            notifier.cancel()
        }
    }

    /** Validates and stores preferences, then re-evaluates the latest reading (if fresh). */
    suspend fun saveSettings(newSettings: DiabetesSettings): DiabetesSettingsError? {
        GlucoseCalculator.validateSettings(newSettings)?.let { return it }
        settingsRepository.saveSettings(newSettings)
        if (!newSettings.alarmsEnabled) notifier.cancel()
        evaluateAlarms(System.currentTimeMillis())
        return null
    }

    // ---------------------------------------------------------------------------------------------
    // CSV
    // ---------------------------------------------------------------------------------------------

    suspend fun importCsvText(content: String, now: Long = System.currentTimeMillis()): CsvImportSummary {
        val parsed = GlucoseCsv.parse(content)
        if (parsed.rows.isEmpty()) {
            return CsvImportSummary(skipped = parsed.skipped, errors = parsed.errors)
        }
        val entities = parsed.rows.map { row ->
            GlucoseReadingEntity(
                valueMgDl = row.valueMgDl,
                timestamp = row.timestamp,
                source = GlucoseSource.CSV,
                externalId = row.externalId,
                note = row.note,
                createdAt = now,
            )
        }
        val ids = dao.insertAllIgnore(entities)
        val imported = ids.count { it > 0L }
        if (imported > 0) evaluateAlarms(now)
        return CsvImportSummary(
            imported = imported,
            duplicates = parsed.rows.size - imported,
            skipped = parsed.skipped,
            errors = parsed.errors,
        )
    }

    suspend fun importCsvFromUri(uri: Uri): CsvImportSummary = withContext(Dispatchers.IO) {
        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext CsvImportSummary(errors = listOf("Datei konnte nicht geöffnet werden."))
            val buffer = ByteArrayOutputStream()
            val chunk = ByteArray(8192)
            var total = 0
            stream.use { input ->
                while (true) {
                    val read = input.read(chunk)
                    if (read < 0) break
                    total += read
                    if (total > MAX_CSV_BYTES) {
                        return@withContext CsvImportSummary(errors = listOf("Datei ist zu groß (maximal 2 MB)."))
                    }
                    buffer.write(chunk, 0, read)
                }
            }
            importCsvText(String(buffer.toByteArray(), Charsets.UTF_8))
        } catch (_: Throwable) {
            CsvImportSummary(errors = listOf("CSV-Datei konnte nicht gelesen werden."))
        }
    }

    /** Writes all local readings as UTF-8 CSV (with BOM for spreadsheet apps). Returns row count or -1. */
    suspend fun exportCsvToUri(uri: Uri): Int = withContext(Dispatchers.IO) {
        try {
            val current = settingsRepository.currentSettings()
            val rows = dao.getAllAscending().map { GlucoseExportRow(it.timestamp, it.valueMgDl, it.note) }
            val csv = GlucoseCsv.export(rows, current.unit)
            val output = context.contentResolver.openOutputStream(uri, "wt") ?: return@withContext -1
            output.bufferedWriter(Charsets.UTF_8).use { writer ->
                writer.write("\uFEFF")
                writer.write(csv)
            }
            rows.size
        } catch (_: Throwable) {
            -1
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Health Connect
    // ---------------------------------------------------------------------------------------------

    suspend fun healthConnectStatus(): HealthConnectStatus = healthConnect.status()

    /**
     * Automatic foreground sync: reads settings and the current Health Connect permission state,
     * applies [HealthConnectSyncPolicy.shouldSyncInForeground] and imports fresh values. All
     * checks run under the sync lock, so overlapping triggers (app foreground, screen resume,
     * polling) do not sync twice. Returns null when skipped.
     */
    suspend fun syncHealthConnectInForeground(
        now: Long = System.currentTimeMillis(),
    ): HealthSyncResult? = syncMutex.withLock {
        val settings = settingsRepository.currentSettings()
        val status = healthConnect.status()
        val lastSync = settingsRepository.currentLastSyncAt()
        val shouldSync = HealthConnectSyncPolicy.shouldSyncInForeground(
            autoSync = settings.autoSync,
            available = status.availability == HealthConnectAvailability.AVAILABLE,
            readGranted = status.readGranted,
            lastSyncAt = lastSync,
            now = now,
        )
        if (!shouldSync) null else syncHealthConnectLocked(now)
    }

    /**
     * Automatic background sync for WorkManager: applies
     * [HealthConnectSyncPolicy.shouldRunBackgroundSync] under the sync lock. Returns null when
     * skipped.
     */
    suspend fun syncHealthConnectInBackground(
        now: Long = System.currentTimeMillis(),
    ): HealthSyncResult? = syncMutex.withLock {
        val settings = settingsRepository.currentSettings()
        val status = healthConnect.status()
        val allowed = HealthConnectSyncPolicy.shouldRunBackgroundSync(
            autoSync = settings.autoSync,
            available = status.availability == HealthConnectAvailability.AVAILABLE,
            readGranted = status.readGranted,
            backgroundSupported = status.backgroundSupported,
            backgroundGranted = status.backgroundGranted,
        )
        if (!allowed) null else syncHealthConnectLocked(now)
    }

    suspend fun syncHealthConnect(now: Long = System.currentTimeMillis()): HealthSyncResult =
        syncMutex.withLock { syncHealthConnectLocked(now) }

    private suspend fun syncHealthConnectLocked(now: Long): HealthSyncResult {
        val status = healthConnect.status()
        when (status.availability) {
            HealthConnectAvailability.UNAVAILABLE -> return HealthSyncResult.Failure(HealthSyncFailure.UNAVAILABLE)
            HealthConnectAvailability.UPDATE_REQUIRED -> return HealthSyncResult.Failure(HealthSyncFailure.UPDATE_REQUIRED)
            HealthConnectAvailability.AVAILABLE -> Unit
        }
        if (!status.readGranted) return HealthSyncResult.Failure(HealthSyncFailure.PERMISSION_REQUIRED)
        return try {
            val lastSync = settingsRepository.currentLastSyncAt()
            val rawStart = when {
                lastSync <= 0L -> now - INITIAL_SYNC_DAYS * DAY_MS
                lastSync > now -> now - OVERLAP_MS
                else -> maxOf(now - MAX_LOOKBACK_DAYS * DAY_MS, lastSync - OVERLAP_MS)
            }
            val startMillis = rawStart.coerceAtMost(now - 60_000L)
            val records = healthConnect.readBloodGlucose(
                start = Instant.ofEpochMilli(startMillis),
                end = Instant.ofEpochMilli(now),
            )
            val entities = records.map { record ->
                GlucoseReadingEntity(
                    valueMgDl = record.valueMgDl,
                    timestamp = record.timestamp,
                    source = GlucoseSource.HEALTH_CONNECT,
                    externalId = record.externalId,
                    note = "",
                    createdAt = now,
                )
            }
            val ids = if (entities.isEmpty()) emptyList() else dao.insertAllIgnore(entities)
            val imported = ids.count { it > 0L }
            settingsRepository.setLastSyncAt(now)
            evaluateAlarms(now)
            HealthSyncResult.Success(
                fetched = records.size,
                imported = imported,
                skipped = records.size - imported,
            )
        } catch (_: SecurityException) {
            HealthSyncResult.Failure(HealthSyncFailure.PERMISSION_REQUIRED)
        } catch (_: Throwable) {
            HealthSyncResult.Failure(HealthSyncFailure.ERROR)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Alarm evaluation
    // ---------------------------------------------------------------------------------------------

    private suspend fun evaluateAlarms(now: Long) {
        alarmMutex.withLock {
            val currentSettings = settingsRepository.currentSettings()
            val previous = settingsRepository.currentAlarmState()
            val latest = dao.getLatest()
            val decision = GlucoseAlarmEvaluator.evaluate(
                valueMgDl = latest?.valueMgDl,
                readingTimestamp = latest?.timestamp,
                settings = currentSettings,
                previous = previous,
                now = now,
            )
            if (decision.state != previous) {
                settingsRepository.setAlarmState(decision.state)
            }
            val level: GlucoseStatus? = decision.alertLevel
            if (decision.shouldNotify && level != null && latest != null) {
                notifier.notifyGlucoseAlarm(latest, level, currentSettings)
            } else if (previous.lastAlertLevel != null && decision.state.lastAlertLevel == null) {
                // Reading clearly recovered (beyond hysteresis): remove the old alert.
                notifier.cancel()
            }
        }
    }

    /** Acknowledges the current alarm: cancels the notification and restarts the repeat cooldown. */
    suspend fun acknowledgeAlarm(now: Long = System.currentTimeMillis()) {
        alarmMutex.withLock {
            val previous = settingsRepository.currentAlarmState()
            if (previous.lastAlertLevel != null) {
                settingsRepository.setAlarmState(previous.copy(lastAlertAt = now))
            }
            notifier.cancel()
        }
    }

    companion object {
        private const val DAY_MS = 24L * 60L * 60L * 1000L
        /** Safely below Health Connect's 30-day limit for reads without history permission. */
        private const val INITIAL_SYNC_DAYS = 29L
        /** Stay safely below Health Connect's 30-day limit for non-history reads. */
        private const val MAX_LOOKBACK_DAYS = 28L
        /** Overlap catches records that sensor apps write late; external ids deduplicate them. */
        private const val OVERLAP_MS = 6L * 60L * 60L * 1000L
        private const val MAX_CSV_BYTES = 2 * 1024 * 1024
    }
}
