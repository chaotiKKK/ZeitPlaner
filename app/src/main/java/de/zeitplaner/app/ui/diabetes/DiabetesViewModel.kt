package de.zeitplaner.app.ui.diabetes

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import de.zeitplaner.app.data.healthconnect.HealthConnectAvailability
import de.zeitplaner.app.data.healthconnect.HealthConnectDataSource
import de.zeitplaner.app.data.healthconnect.HealthConnectStatus
import de.zeitplaner.app.data.local.GlucoseReadingEntity
import de.zeitplaner.app.data.repository.AddReadingResult
import de.zeitplaner.app.data.repository.CsvImportSummary
import de.zeitplaner.app.data.repository.DiabetesRepository
import de.zeitplaner.app.data.repository.HealthSyncFailure
import de.zeitplaner.app.data.repository.HealthSyncResult
import de.zeitplaner.app.domain.diabetes.DiabetesSettings
import de.zeitplaner.app.domain.diabetes.DiabetesSettingsError
import de.zeitplaner.app.domain.diabetes.GlucoseCalculator
import de.zeitplaner.app.domain.diabetes.GlucosePoint
import de.zeitplaner.app.domain.diabetes.GlucoseStats
import de.zeitplaner.app.domain.diabetes.GlucoseStatus
import de.zeitplaner.app.domain.diabetes.GlucoseTrendInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class StatsPeriod(val days: Int) {
    SEVEN(7),
    FOURTEEN(14),
    THIRTY(30),
}

sealed interface ManualReadingOutcome {
    data object Added : ManualReadingOutcome
    data object Invalid : ManualReadingOutcome
    data object Failed : ManualReadingOutcome
}

data class DiabetesUiState(
    val readings: List<GlucoseReadingEntity> = emptyList(),
    val settings: DiabetesSettings = DiabetesSettings(),
    val latest: GlucoseReadingEntity? = null,
    val latestStatus: GlucoseStatus? = null,
    val latestFresh: Boolean = false,
    val trend: GlucoseTrendInfo? = null,
    val stats: GlucoseStats = GlucoseStats(),
    val statsPeriod: StatsPeriod = StatsPeriod.SEVEN,
    val lastSyncAt: Long = 0L,
    val healthConnect: HealthConnectStatus = HealthConnectStatus(),
    val healthConnectChecked: Boolean = false,
    val notificationsGranted: Boolean = false,
    val isSyncing: Boolean = false,
    val isBusy: Boolean = false,
)

@HiltViewModel
class DiabetesViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: DiabetesRepository,
    private val healthConnectDataSource: HealthConnectDataSource,
) : ViewModel() {

    private data class CoreSnapshot(
        val readings: List<GlucoseReadingEntity>,
        val settings: DiabetesSettings,
        val lastSyncAt: Long,
        val period: StatsPeriod,
        val now: Long = 0L,
    )

    private data class SystemSnapshot(
        val notificationsGranted: Boolean,
    )

    private data class ExtraSnapshot(
        val healthConnect: HealthConnectStatus,
        val healthConnectChecked: Boolean,
        val system: SystemSnapshot,
        val isSyncing: Boolean,
        val isBusy: Boolean,
    )

    val readPermission: String = healthConnectDataSource.readPermission()
    val backgroundPermission: String = healthConnectDataSource.backgroundPermission()

    private val statsPeriod = MutableStateFlow(StatsPeriod.SEVEN)
    private val healthStatus = MutableStateFlow(
        HealthConnectStatus(availability = healthConnectDataSource.availability()),
    )
    private val healthChecked = MutableStateFlow(false)
    private val systemStatus = MutableStateFlow(SystemSnapshot(notificationsGranted = notificationsGranted()))
    private val isSyncing = MutableStateFlow(false)
    private val isBusy = MutableStateFlow(false)

    private val baseCoreFlow = combine(
        repository.readings,
        repository.settings,
        repository.lastSyncAt,
        statsPeriod,
    ) { readings, settings, lastSyncAt, period ->
        CoreSnapshot(readings, settings, lastSyncAt, period)
    }

    // Recomputes freshness and statistics while the screen stays open (every 30 seconds).
    private val clockFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(FRESHNESS_TICK_MS)
        }
    }.flowOn(Dispatchers.Default)

    private val coreFlow = combine(baseCoreFlow, clockFlow) { core, now ->
        core.copy(now = now)
    }

    private val extraFlow = combine(
        healthStatus,
        healthChecked,
        systemStatus,
        isSyncing,
        isBusy,
    ) { hc, checked, system, syncing, busy ->
        ExtraSnapshot(hc, checked, system, syncing, busy)
    }

    val uiState: StateFlow<DiabetesUiState> = combine(coreFlow, extraFlow) { core, extras ->
        buildState(core, extras, core.now)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DiabetesUiState(
                healthConnect = healthStatus.value,
                notificationsGranted = systemStatus.value.notificationsGranted,
            ),
        )

    init {
        refreshSystemStatus()
    }

    fun setStatsPeriod(period: StatsPeriod) {
        statsPeriod.value = period
    }

    /** Refreshes notification permission and Health Connect status; call on resume and after grants. */
    fun refreshSystemStatus() {
        systemStatus.value = SystemSnapshot(notificationsGranted = notificationsGranted())
        viewModelScope.launch {
            refreshHealthConnectStatus()
        }
    }

    /** Called whenever the screen resumes: refreshes status and pulls fresh values if auto-sync is on. */
    fun onScreenResumed() {
        systemStatus.value = SystemSnapshot(notificationsGranted = notificationsGranted())
        viewModelScope.launch {
            refreshHealthConnectStatus()
            syncHealthConnectIfStale()
        }
    }

    /** Called while the screen stays visible so fresh sensor values appear without a manual tap. */
    fun onScreenTick() {
        viewModelScope.launch {
            refreshHealthConnectStatus()
            syncHealthConnectIfStale()
        }
    }

    private suspend fun syncHealthConnectIfStale() {
        try {
            repository.syncHealthConnectInForeground()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Silent foreground sync is best effort; manual sync reports errors.
        }
    }

    private suspend fun refreshHealthConnectStatus() {
        val status = runCatching { repository.healthConnectStatus() }
            .getOrDefault(HealthConnectStatus(availability = HealthConnectAvailability.UNAVAILABLE))
        healthStatus.value = status
        healthChecked.value = true
    }

    suspend fun addManualReading(input: String, note: String): ManualReadingOutcome {
        val unit = repository.settings.first().unit
        val mgDl = GlucoseCalculator.parseInputToMgDl(input, unit) ?: return ManualReadingOutcome.Invalid
        return try {
            when (repository.addManualReading(mgDl, note)) {
                is AddReadingResult.Added -> ManualReadingOutcome.Added
                AddReadingResult.InvalidValue -> ManualReadingOutcome.Invalid
            }
        } catch (_: Throwable) {
            ManualReadingOutcome.Failed
        }
    }

    suspend fun saveSettings(settings: DiabetesSettings): DiabetesSettingsError? =
        repository.saveSettings(settings)

    private val syncLock = Any()
    private var activeSync: Deferred<HealthSyncResult>? = null

    /**
     * Runs one Health Connect sync and shares its result with concurrent callers (for example a
     * manual tap and the permission result callback), so no false "failed" message appears.
     */
    suspend fun syncNow(): HealthSyncResult {
        val job = synchronized(syncLock) {
            activeSync ?: startSyncLocked().also { job ->
                activeSync = job
                job.start()
            }
        }
        return try {
            job.await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            HealthSyncResult.Failure(HealthSyncFailure.ERROR)
        }
    }

    private fun startSyncLocked(): Deferred<HealthSyncResult> {
        isSyncing.value = true
        val job = viewModelScope.async(start = CoroutineStart.LAZY) {
            try {
                val result = repository.syncHealthConnect()
                refreshHealthConnectStatus()
                result
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                HealthSyncResult.Failure(HealthSyncFailure.ERROR)
            }
        }
        job.invokeOnCompletion {
            synchronized(syncLock) {
                if (activeSync === job) {
                    activeSync = null
                    isSyncing.value = false
                }
            }
        }
        return job
    }

    suspend fun importCsv(uri: Uri): CsvImportSummary {
        isBusy.value = true
        return try {
            repository.importCsvFromUri(uri)
        } catch (_: Throwable) {
            CsvImportSummary(errors = listOf("CSV-Import fehlgeschlagen."))
        } finally {
            isBusy.value = false
        }
    }

    suspend fun exportCsv(uri: Uri): Int {
        isBusy.value = true
        return try {
            repository.exportCsvToUri(uri)
        } catch (_: Throwable) {
            -1
        } finally {
            isBusy.value = false
        }
    }

    suspend fun deleteReading(id: Long) {
        repository.deleteReading(id)
    }

    suspend fun deleteAllReadings() {
        isBusy.value = true
        try {
            repository.deleteAllReadings()
        } finally {
            isBusy.value = false
        }
    }

    private fun notificationsGranted(): Boolean {
        val runtimeGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun buildState(core: CoreSnapshot, extras: ExtraSnapshot, now: Long = System.currentTimeMillis()): DiabetesUiState {
        val sorted = core.readings.sortedWith(
            compareByDescending<GlucoseReadingEntity> { it.timestamp }.thenByDescending { it.id },
        )
        val latest = sorted.firstOrNull()
        val previous = sorted.getOrNull(1)
        val status = latest?.let { GlucoseCalculator.statusFor(it.valueMgDl, core.settings) }
        val fresh = latest != null && GlucoseCalculator.isFresh(latest.timestamp, now)
        val trend = if (latest != null && previous != null) {
            GlucoseCalculator.computeTrend(
                GlucosePoint(previous.timestamp, previous.valueMgDl),
                GlucosePoint(latest.timestamp, latest.valueMgDl),
            )
        } else {
            null
        }
        val windowStart = now - core.period.days * DAY_MS
        val stats = GlucoseCalculator.stats(
            readings = sorted.map { GlucosePoint(it.timestamp, it.valueMgDl) },
            startMillis = windowStart,
            endMillis = now,
            settings = core.settings,
        )
        return DiabetesUiState(
            readings = sorted,
            settings = core.settings,
            latest = latest,
            latestStatus = status,
            latestFresh = fresh,
            trend = trend,
            stats = stats,
            statsPeriod = core.period,
            lastSyncAt = core.lastSyncAt,
            healthConnect = extras.healthConnect,
            healthConnectChecked = extras.healthConnectChecked,
            notificationsGranted = extras.system.notificationsGranted,
            isSyncing = extras.isSyncing,
            isBusy = extras.isBusy,
        )
    }

    companion object {
        private const val DAY_MS = 24L * 60L * 60L * 1000L
        private const val FRESHNESS_TICK_MS = 30_000L
    }
}
