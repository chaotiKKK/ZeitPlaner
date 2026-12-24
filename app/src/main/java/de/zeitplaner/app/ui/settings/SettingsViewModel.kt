package de.zeitplaner.app.ui.settings

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import de.zeitplaner.app.data.local.CategoryEntity
import de.zeitplaner.app.data.local.TaskEntity
import de.zeitplaner.app.data.repository.CategoryResult
import de.zeitplaner.app.data.repository.SettingsRepository
import de.zeitplaner.app.data.repository.TaskRepository
import de.zeitplaner.app.domain.model.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PermissionStatus(
    val notificationsGranted: Boolean = false,
    val exactAlarmsGranted: Boolean = false,
    val fullScreenGranted: Boolean = false,
    val overlayGranted: Boolean = false,
    val locationPrimaryGranted: Boolean = false,
    val locationBackgroundGranted: Boolean = false,
    val locationBackgroundSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q,
) {
    val locationFullyGranted: Boolean get() = locationPrimaryGranted && locationBackgroundGranted
}

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val categories: List<CategoryEntity> = emptyList(),
    val taskCounts: Map<Long, Int> = emptyMap(),
    val permissions: PermissionStatus = PermissionStatus(),
    val isLoaded: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val repository: TaskRepository,
) : ViewModel() {

    private val _permissions = MutableStateFlow(readPermissions())

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        repository.categories,
        repository.tasks,
        _permissions,
    ) { settings, categories, tasks, permissions ->
        SettingsUiState(
            settings = settings,
            categories = categories,
            taskCounts = tasks.groupingBy(TaskEntity::categoryId).eachCount(),
            permissions = permissions,
            isLoaded = true,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SettingsUiState(permissions = _permissions.value),
        )

    // ---------------------------------------------------------------------------------------------
    // Settings
    // ---------------------------------------------------------------------------------------------

    fun setQuietHoursEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setQuietHoursEnabled(enabled) }
    }

    fun setQuietStartMinute(minute: Int) {
        viewModelScope.launch { settingsRepository.setQuietStartMinute(minute) }
    }

    fun setQuietEndMinute(minute: Int) {
        viewModelScope.launch { settingsRepository.setQuietEndMinute(minute) }
    }

    fun setDefaultMaxEscalation(level: Int) {
        viewModelScope.launch { settingsRepository.setDefaultMaxEscalation(level) }
    }

    fun setTtsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setTtsEnabled(enabled) }
    }

    // ---------------------------------------------------------------------------------------------
    // Categories
    // ---------------------------------------------------------------------------------------------

    suspend fun saveCategory(
        id: Long?,
        name: String,
        icon: String,
        colorHex: String,
        weeklyMinutes: Int,
        defaultMinutes: Int,
    ): CategoryResult = repository.saveCategory(id, name, icon, colorHex, weeklyMinutes, defaultMinutes)

    suspend fun deleteCategory(id: Long): CategoryResult = repository.deleteCategory(id)

    // ---------------------------------------------------------------------------------------------
    // Permissions
    // ---------------------------------------------------------------------------------------------

    fun refreshPermissions() {
        _permissions.value = readPermissions()
    }

    private fun readPermissions(): PermissionStatus {
        val notificationManager = NotificationManagerCompat.from(context)
        val notificationPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val notificationsGranted = notificationManager.areNotificationsEnabled() && notificationPermission

        val exactAlarmsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(AlarmManager::class.java)
            alarmManager?.canScheduleExactAlarms() ?: false
        } else {
            true
        }

        val fullScreenGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.canUseFullScreenIntent() ?: false
        } else {
            true
        }

        val overlayGranted = Settings.canDrawOverlays(context)

        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val primaryLocationGranted = fineGranted || coarseGranted
        val backgroundSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val backgroundGranted = if (backgroundSupported) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        return PermissionStatus(
            notificationsGranted = notificationsGranted,
            exactAlarmsGranted = exactAlarmsGranted,
            fullScreenGranted = fullScreenGranted,
            overlayGranted = overlayGranted,
            locationPrimaryGranted = primaryLocationGranted,
            locationBackgroundGranted = backgroundGranted,
            locationBackgroundSupported = backgroundSupported,
        )
    }
}
