package de.zeitplaner.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import de.zeitplaner.app.domain.model.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "zeitplaner_settings")

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val quietEnabled = booleanPreferencesKey("quiet_hours_enabled")
        val quietStart = intPreferencesKey("quiet_hours_start_minute")
        val quietEnd = intPreferencesKey("quiet_hours_end_minute")
        val defaultMaxEscalation = intPreferencesKey("default_max_escalation")
        val ttsEnabled = booleanPreferencesKey("tts_enabled")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            AppSettings(
                quietHoursEnabled = prefs[Keys.quietEnabled] ?: true,
                quietStartMinute = (prefs[Keys.quietStart] ?: (22 * 60)).coerceIn(0, 1439),
                quietEndMinute = (prefs[Keys.quietEnd] ?: (7 * 60)).coerceIn(0, 1439),
                defaultMaxEscalation = (prefs[Keys.defaultMaxEscalation] ?: 3).coerceIn(0, 5),
                ttsEnabled = prefs[Keys.ttsEnabled] ?: true,
            )
        }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setQuietHoursEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.quietEnabled] = enabled }
    }

    suspend fun setQuietStartMinute(minute: Int) {
        context.settingsDataStore.edit { it[Keys.quietStart] = minute.coerceIn(0, 1439) }
    }

    suspend fun setQuietEndMinute(minute: Int) {
        context.settingsDataStore.edit { it[Keys.quietEnd] = minute.coerceIn(0, 1439) }
    }

    suspend fun setDefaultMaxEscalation(level: Int) {
        context.settingsDataStore.edit { it[Keys.defaultMaxEscalation] = level.coerceIn(0, 5) }
    }

    suspend fun setTtsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.ttsEnabled] = enabled }
    }
}
