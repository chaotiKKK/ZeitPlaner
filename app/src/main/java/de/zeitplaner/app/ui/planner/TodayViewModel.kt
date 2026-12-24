package de.zeitplaner.app.ui.planner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.zeitplaner.app.data.repository.DocumentRepository
import de.zeitplaner.app.data.repository.RoutineRepository
import de.zeitplaner.app.data.repository.TaskRepository
import de.zeitplaner.app.domain.today.TodayDocumentInput
import de.zeitplaner.app.domain.today.TodayOverview
import de.zeitplaner.app.domain.today.TodayOverviewCalculator
import de.zeitplaner.app.domain.today.TodayRoutineInput
import de.zeitplaner.app.domain.today.TodayTaskInput
import de.zeitplaner.app.ui.util.minuteTicker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/**
 * Owns the "Heute" card state so routine check-ins and document edits do not recalculate the
 * whole year planner. A one-minute ticker keeps today's counts correct across midnight.
 */
@HiltViewModel
class TodayViewModel @Inject constructor(
    private val taskRepository: TaskRepository,
    private val routineRepository: RoutineRepository,
    private val documentRepository: DocumentRepository,
) : ViewModel() {

    private val completingTaskIds = mutableSetOf<Long>()

    val overview: StateFlow<TodayOverview> = combine(
        taskRepository.tasks,
        routineRepository.routines,
        routineRepository.checkins,
        documentRepository.documents,
        minuteTicker(),
    ) { tasks, routines, checkins, documents, nowMillis ->
        val zone = ZoneId.systemDefault()
        val todayEpoch = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate().toEpochDay()
        TodayOverviewCalculator.calculate(
            nowMillis = nowMillis,
            zone = zone,
            tasks = tasks.map { task ->
                TodayTaskInput(
                    id = task.id,
                    name = task.name,
                    recurrence = task.recurrence,
                    priority = task.priority,
                    isCompleted = task.isCompleted,
                    isReminderActive = task.isReminderActive,
                    reminderAt = task.reminderAt,
                )
            },
            routines = routines.map { routine ->
                TodayRoutineInput(
                    id = routine.id,
                    name = routine.name,
                    daysMask = routine.daysMask,
                    startMinute = routine.startMinute,
                    durationMinutes = routine.durationMinutes,
                )
            },
            checkedRoutineIdsToday = checkins
                .filter { it.epochDay == todayEpoch }
                .map { it.routineId }
                .toSet(),
            documents = documents.map { document ->
                TodayDocumentInput(
                    dueDateEpochDay = document.dueDateEpochDay,
                    status = document.status,
                )
            },
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TodayOverview(dateEpochDay = LocalDate.now().toEpochDay()),
        )

    fun toggleRoutineCheckin(routineId: Long) {
        viewModelScope.launch {
            routineRepository.toggleCheckin(routineId, LocalDate.now().toEpochDay())
        }
    }

    /**
     * Completes an agenda task from the Today card. Repeated taps while the first completion is
     * still running are ignored so a recurring task cannot skip multiple occurrences.
     */
    fun completeTask(taskId: Long) {
        if (!completingTaskIds.add(taskId)) return
        viewModelScope.launch {
            try {
                taskRepository.completeTask(taskId)
            } finally {
                completingTaskIds.remove(taskId)
            }
        }
    }
}
