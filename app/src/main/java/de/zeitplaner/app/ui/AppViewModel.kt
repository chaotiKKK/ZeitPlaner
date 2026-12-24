package de.zeitplaner.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.zeitplaner.app.core.AppCoordinator
import de.zeitplaner.app.data.repository.DiabetesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    private val coordinator: AppCoordinator,
    private val diabetesRepository: DiabetesRepository,
) : ViewModel() {

    val pendingOpenTaskId: StateFlow<Long?> = coordinator.pendingOpenTaskId
    val pendingOpenDiabetes: StateFlow<Boolean> = coordinator.pendingOpenDiabetes
    val pendingOpenRhythm: StateFlow<Boolean> = coordinator.pendingOpenRhythm

    private var foregroundSyncActive = false

    /**
     * Best-effort Health Connect sync whenever ZeitPlaner comes to the foreground on any tab, so
     * glucose alarms and the Alltag glucose card work on current readings without opening the
     * diabetes screen first. This is a no-op when auto-sync is off or access is missing; the
     * diabetes screen still reports errors for manual syncs.
     */
    fun onAppForeground() {
        if (foregroundSyncActive) return
        foregroundSyncActive = true
        viewModelScope.launch {
            try {
                diabetesRepository.syncHealthConnectInForeground()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Best effort: the diabetes screen reports errors for manual syncs.
            } finally {
                foregroundSyncActive = false
            }
        }
    }

    fun consumeOpenTask() {
        coordinator.consumeOpenTask()
    }

    fun consumeOpenDiabetes() {
        coordinator.consumeOpenDiabetes()
    }

    fun consumeOpenRhythm() {
        coordinator.consumeOpenRhythm()
    }
}
