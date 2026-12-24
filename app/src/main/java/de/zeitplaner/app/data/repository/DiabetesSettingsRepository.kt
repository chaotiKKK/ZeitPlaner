package de.zeitplaner.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import de.zeitplaner.app.domain.diabetes.DiabetesSettings
import de.zeitplaner.app.domain.diabetes.GlucoseAlarmState
import de.zeitplaner.app.domain.diabetes.GlucoseStatus
import de.zeitplaner.app.domain.diabetes.GlucoseUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.diabetesDataStore: DataStore<Preferences> by preferencesDataStore(name = "zeitplaner_diabetes")

/** Local DataStore for diabetes preferences, last sync time and alarm hysteresis state. */
@Singleton
class DiabetesSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val unit = stringPreferencesKey("unit")
        val targetLow = doublePreferencesKey("target_low_mg_dl")
        val targetHigh = doublePreferencesKey("target_high_mg_dl")
        val urgentLow = doublePreferencesKey("urgent_low_mg_dl")
        val urgentHigh = doublePreferencesKey("urgent_high_mg_dl")
        val alarmsEnabled = booleanPreferencesKey("alarms_enabled")
        val repeatMinutes = intPreferencesKey("repeat_minutes")
        val autoSync = booleanPreferencesKey("auto_sync")
        val lastSyncAt = longPreferencesKey("last_sync_at")
        val lastAlertLevel = stringPreferencesKey("last_alert_level")
        val lastAlertAt = longPreferencesKey("last_alert_at")
    }

    private val preferences: Flow<Preferences> = context.diabetesDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }

    val settings: Flow<DiabetesSettings> = preferences.map { it.toSettings() }

    val lastSyncAt: Flow<Long> = preferences.map { it[Keys.lastSyncAt] ?: 0L }

    val alarmState: Flow<GlucoseAlarmState> = preferences.map { it.toAlarmState() }

    suspend fun currentSettings(): DiabetesSettings = settings.first()

    suspend fun currentLastSyncAt(): Long = lastSyncAt.first()

    suspend fun currentAlarmState(): GlucoseAlarmState = alarmState.first()

    suspend fun saveSettings(settings: DiabetesSettings) {
        context.diabetesDataStore.edit { prefs ->
            prefs[Keys.unit] = settings.unit.name
            prefs[Keys.targetLow] = settings.targetLowMgDl
            prefs[Keys.targetHigh] = settings.targetHighMgDl
            prefs[Keys.urgentLow] = settings.urgentLowMgDl
            prefs[Keys.urgentHigh] = settings.urgentHighMgDl
            prefs[Keys.alarmsEnabled] = settings.alarmsEnabled
            prefs[Keys.repeatMinutes] = settings.repeatMinutes
            prefs[Keys.autoSync] = settings.autoSync
        }
    }

    suspend fun setLastSyncAt(value: Long) {
        context.diabetesDataStore.edit { prefs -> prefs[Keys.lastSyncAt] = value }
    }

    suspend fun setAlarmState(state: GlucoseAlarmState) {
        context.diabetesDataStore.edit { prefs ->
            val level = state.lastAlertLevel
            if (level == null) {
                prefs.remove(Keys.lastAlertLevel)
                prefs.remove(Keys.lastAlertAt)
            } else {
                prefs[Keys.lastAlertLevel] = level.name
                val at = state.lastAlertAt
                if (at != null) prefs[Keys.lastAlertAt] = at else prefs.remove(Keys.lastAlertAt)
            }
        }
    }

    private fun Preferences.toSettings(): DiabetesSettings {
        val defaults = DiabetesSettings()
        return DiabetesSettings(
            unit = this[Keys.unit]?.let { stored ->
                runCatching { GlucoseUnit.valueOf(stored) }.getOrNull()
            } ?: defaults.unit,
            targetLowMgDl = this[Keys.targetLow] ?: defaults.targetLowMgDl,
            targetHighMgDl = this[Keys.targetHigh] ?: defaults.targetHighMgDl,
            urgentLowMgDl = this[Keys.urgentLow] ?: defaults.urgentLowMgDl,
            urgentHighMgDl = this[Keys.urgentHigh] ?: defaults.urgentHighMgDl,
            alarmsEnabled = this[Keys.alarmsEnabled] ?: defaults.alarmsEnabled,
            repeatMinutes = (this[Keys.repeatMinutes] ?: defaults.repeatMinutes).coerceIn(5, 240),
            autoSync = this[Keys.autoSync] ?: defaults.autoSync,
        )
    }

    private fun Preferences.toAlarmState(): GlucoseAlarmState {
        val level = this[Keys.lastAlertLevel]?.let { stored ->
            runCatching { GlucoseStatus.valueOf(stored) }.getOrNull()?.takeIf { it.isAbnormal }
        } ?: return GlucoseAlarmState()
        return GlucoseAlarmState(
            lastAlertLevel = level,
            lastAlertAt = this[Keys.lastAlertAt],
        )
    }
}
