package de.zeitplaner.app.ui.rhythm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.zeitplaner.app.data.local.CategoryEntity
import de.zeitplaner.app.data.local.RoutineCheckinEntity
import de.zeitplaner.app.data.local.RoutineEntity
import de.zeitplaner.app.data.repository.DiabetesRepository
import de.zeitplaner.app.data.repository.RoutineRepository
import de.zeitplaner.app.data.repository.RoutineSaveResult
import de.zeitplaner.app.data.repository.SettingsRepository
import de.zeitplaner.app.data.repository.TaskRepository
import de.zeitplaner.app.domain.diabetes.GlucoseCalculator
import de.zeitplaner.app.domain.diabetes.GlucoseStatus
import de.zeitplaner.app.domain.diabetes.GlucoseUnit
import de.zeitplaner.app.domain.rhythm.RhythmCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class RoutineRow(
    val routine: RoutineEntity,
    val category: CategoryEntity?,
    val selectedDayScheduled: Boolean,
    val completedOnSelectedDay: Boolean,
    val streak: Int,
    val weekSummary: RhythmCalculator.CompletionSummary,
)

data class RhythmDaySummary(
    val date: LocalDate,
    val scheduled: Int,
    val completed: Int,
    val isToday: Boolean,
    val isFuture: Boolean,
    val isSelected: Boolean,
)

data class GlucoseQuickSummary(
    val hasReading: Boolean = false,
    val valueMgDl: Double? = null,
    val status: GlucoseStatus? = null,
    val timestamp: Long? = null,
    val fresh: Boolean = false,
    val unit: GlucoseUnit = GlucoseUnit.MG_DL,
    val alarmsEnabled: Boolean = false,
)

data class RhythmUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val today: LocalDate = LocalDate.now(),
    val weekDays: List<RhythmDaySummary> = emptyList(),
    val selectedDayRoutines: List<RoutineRow> = emptyList(),
    val allRoutines: List<RoutineRow> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val selectedScheduled: Int = 0,
    val selectedCompleted: Int = 0,
    val todayScheduled: Int = 0,
    val todayCompleted: Int = 0,
    val glucose: GlucoseQuickSummary = GlucoseQuickSummary(),
    val defaultMaxEscalation: Int = 3,
)

@HiltViewModel
class RhythmViewModel @Inject constructor(
    private val repository: RoutineRepository,
    taskRepository: TaskRepository,
    diabetesRepository: DiabetesRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val selectedDate = MutableStateFlow(LocalDate.now())

    private val diabetesSummary: Flow<GlucoseQuickSummary> = combine(
        diabetesRepository.latestReading,
        diabetesRepository.settings,
    ) { latest, settings ->
        val now = System.currentTimeMillis()
        GlucoseQuickSummary(
            hasReading = latest != null,
            valueMgDl = latest?.valueMgDl,
            status = latest?.let { GlucoseCalculator.statusFor(it.valueMgDl, settings) },
            timestamp = latest?.timestamp,
            fresh = latest != null && GlucoseCalculator.isFresh(latest.timestamp, now),
            unit = settings.unit,
            alarmsEnabled = settings.alarmsEnabled,
        )
    }

    private val overviewDefaults = combine(
        diabetesSummary,
        settingsRepository.settings,
    ) { glucose, settings -> glucose to settings.defaultMaxEscalation }

    val uiState: StateFlow<RhythmUiState> = combine(
        selectedDate,
        repository.routines,
        repository.checkins,
        taskRepository.categories,
        overviewDefaults,
    ) { date, routines, checkins, categories, (glucose, defaultMaxEscalation) ->
        buildState(date, routines, checkins, categories, glucose, defaultMaxEscalation)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = RhythmUiState(),
        )

    fun selectDate(date: LocalDate) {
        selectedDate.value = date
    }

    fun goToToday() {
        selectedDate.value = LocalDate.now()
    }

    fun previousWeek() {
        selectedDate.value = selectedDate.value.minusWeeks(1)
    }

    fun nextWeek() {
        selectedDate.value = selectedDate.value.plusWeeks(1)
    }

    fun toggleCheckin(routineId: Long) {
        val date = selectedDate.value
        if (date.isAfter(LocalDate.now())) return
        viewModelScope.launch {
            repository.toggleCheckin(routineId, date.toEpochDay())
        }
    }

    suspend fun saveRoutine(
        id: Long?,
        name: String,
        daysMask: Int,
        startMinute: Int,
        durationMinutes: Int,
        categoryId: Long?,
        notes: String,
        reminderEnabled: Boolean,
        reminderLeadMinutes: Int,
        channels: Int,
        maxEscalation: Int,
    ): RoutineSaveResult = repository.saveRoutine(
        id = id,
        name = name,
        daysMask = daysMask,
        startMinute = startMinute,
        durationMinutes = durationMinutes,
        categoryId = categoryId,
        notes = notes,
        reminderEnabled = reminderEnabled,
        reminderLeadMinutes = reminderLeadMinutes,
        channels = channels,
        maxEscalation = maxEscalation,
    )

    suspend fun deleteRoutine(id: Long) {
        repository.deleteRoutine(id)
    }

    private fun buildState(
        date: LocalDate,
        routines: List<RoutineEntity>,
        checkins: List<RoutineCheckinEntity>,
        categories: List<CategoryEntity>,
        glucose: GlucoseQuickSummary,
        defaultMaxEscalation: Int,
    ): RhythmUiState {
        val today = LocalDate.now()
        val todayEpoch = today.toEpochDay()
        val selectedEpoch = date.toEpochDay()
        val weekStart = RhythmCalculator.weekStart(date)
        val weekEnd = weekStart.plusDays(6)
        val categoriesById = categories.associateBy { it.id }
        val checkinDaysByRoutine: Map<Long, Set<Long>> = checkins
            .groupBy({ it.routineId }, { it.epochDay })
            .mapValues { (_, days) -> days.toSet() }

        val rows = routines.map { routine ->
            val doneDays = checkinDaysByRoutine[routine.id].orEmpty()
            RoutineRow(
                routine = routine,
                category = routine.categoryId?.let { categoriesById[it] },
                selectedDayScheduled = RhythmCalculator.isScheduled(routine.daysMask, date),
                completedOnSelectedDay = selectedEpoch in doneDays,
                streak = RhythmCalculator.currentStreak(routine.daysMask, doneDays, today),
                weekSummary = RhythmCalculator.summarize(routine.daysMask, doneDays, weekStart, weekEnd),
            )
        }

        val weekDays = (0L..6L).map { offset ->
            val day = weekStart.plusDays(offset)
            val epoch = day.toEpochDay()
            val scheduled = routines.count { RhythmCalculator.isScheduled(it.daysMask, day) }
            val completed = routines.count { routine ->
                RhythmCalculator.isScheduled(routine.daysMask, day) && epoch in checkinDaysByRoutine[routine.id].orEmpty()
            }
            RhythmDaySummary(
                date = day,
                scheduled = scheduled,
                completed = completed,
                isToday = day == today,
                isFuture = day.isAfter(today),
                isSelected = day == date,
            )
        }

        val selectedRows = rows
            .filter { it.selectedDayScheduled }
            .sortedWith(compareBy<RoutineRow> { it.routine.startMinute }.thenBy { it.routine.name.lowercase() })

        val todayScheduledRoutines = routines.filter { RhythmCalculator.isScheduled(it.daysMask, today) }
        val todayCompleted = todayScheduledRoutines.count { todayEpoch in checkinDaysByRoutine[it.id].orEmpty() }

        return RhythmUiState(
            selectedDate = date,
            today = today,
            weekDays = weekDays,
            selectedDayRoutines = selectedRows,
            allRoutines = rows.sortedWith(
                compareBy<RoutineRow> { it.routine.startMinute }.thenBy { it.routine.name.lowercase() },
            ),
            categories = categories,
            selectedScheduled = selectedRows.size,
            selectedCompleted = selectedRows.count { it.completedOnSelectedDay },
            todayScheduled = todayScheduledRoutines.size,
            todayCompleted = todayCompleted,
            glucose = glucose,
            defaultMaxEscalation = defaultMaxEscalation,
        )
    }
}
