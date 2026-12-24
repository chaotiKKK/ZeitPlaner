package de.zeitplaner.app.core

import de.zeitplaner.app.domain.voice.ParsedTaskDraft
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class PlannerHighlight(val year: Int, val planId: Long)

/** Small in-process event hub for navigation, planner highlighting and voice drafts. */
@Singleton
class AppCoordinator @Inject constructor() {
    private val _pendingOpenTaskId = MutableStateFlow<Long?>(null)
    val pendingOpenTaskId = _pendingOpenTaskId.asStateFlow()

    private val _pendingOpenDiabetes = MutableStateFlow(false)
    val pendingOpenDiabetes = _pendingOpenDiabetes.asStateFlow()

    private val _pendingOpenRhythm = MutableStateFlow(false)
    val pendingOpenRhythm = _pendingOpenRhythm.asStateFlow()

    private val _plannerHighlight = MutableStateFlow<PlannerHighlight?>(null)
    val plannerHighlight = _plannerHighlight.asStateFlow()

    /** Set by the task list before navigating to the editor with source=voice; consumed once. */
    var pendingVoiceDraft: ParsedTaskDraft? = null

    fun openTaskFromIntent(taskId: Long?) {
        if (taskId != null && taskId > 0L) {
            _pendingOpenTaskId.value = taskId
        }
    }

    fun consumeOpenTask() {
        _pendingOpenTaskId.value = null
    }

    fun openDiabetesFromIntent() {
        _pendingOpenDiabetes.value = true
    }

    fun consumeOpenDiabetes() {
        _pendingOpenDiabetes.value = false
    }

    fun openRhythmFromIntent() {
        _pendingOpenRhythm.value = true
    }

    fun consumeOpenRhythm() {
        _pendingOpenRhythm.value = false
    }

    fun showPlanInPlanner(year: Int, planId: Long) {
        _plannerHighlight.value = PlannerHighlight(year = year, planId = planId)
    }

    fun clearPlannerHighlight() {
        _plannerHighlight.value = null
    }
}
