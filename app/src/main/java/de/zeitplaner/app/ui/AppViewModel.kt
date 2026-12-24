package de.zeitplaner.app.ui

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import de.zeitplaner.app.core.AppCoordinator
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    private val coordinator: AppCoordinator,
) : ViewModel() {

    val pendingOpenTaskId: StateFlow<Long?> = coordinator.pendingOpenTaskId
    val pendingOpenDiabetes: StateFlow<Boolean> = coordinator.pendingOpenDiabetes
    val pendingOpenRhythm: StateFlow<Boolean> = coordinator.pendingOpenRhythm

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
