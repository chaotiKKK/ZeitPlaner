package de.zeitplaner.app.ui.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.zeitplaner.app.core.AppCoordinator
import de.zeitplaner.app.data.local.CategoryEntity
import de.zeitplaner.app.data.local.TaskEntity
import de.zeitplaner.app.data.local.toSpec
import de.zeitplaner.app.data.repository.PlanRepository
import de.zeitplaner.app.data.repository.TaskRepository
import de.zeitplaner.app.domain.model.PlanMode
import de.zeitplaner.app.domain.planner.EarliestPeriodOutcome
import de.zeitplaner.app.domain.planner.IsoWeeks
import de.zeitplaner.app.domain.planner.PeriodResolver
import de.zeitplaner.app.domain.planner.PeriodType
import de.zeitplaner.app.domain.planner.PlanningAnalysis
import de.zeitplaner.app.domain.planner.PlanningEngine
import de.zeitplaner.app.domain.planner.WeekRef
import de.zeitplaner.app.domain.planner.WeekSpan
import de.zeitplaner.app.domain.voice.VoiceParser
import de.zeitplaner.app.ui.util.formatWeekRef
import de.zeitplaner.app.ui.util.formatWeekSpan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class PlanFormState(
    val mode: PlanMode = PlanMode.PERIOD,
    val name: String = "",
    val selectedYear: Int = LocalDate.now().year,
    val periodType: PeriodType = PeriodType.QUARTER,
    val quarter: Int = PeriodResolver.quarterOf(LocalDate.now()),
    val month: Int = LocalDate.now().monthValue,
    val customStartWeek: Int = IsoWeeks.weekRef(LocalDate.now()).week,
    val customEndWeek: Int = (IsoWeeks.weekRef(LocalDate.now()).week + 3).coerceAtMost(IsoWeeks.weeksInYear(LocalDate.now().year)),
    val earliestYear: Int = LocalDate.now().year,
    val earliestWeek: Int = IsoWeeks.weekRef(LocalDate.now()).week,
    val selectedTaskIds: Set<Long> = emptySet(),
)

data class PlanUiState(
    val form: PlanFormState = PlanFormState(),
    val categories: List<CategoryEntity> = emptyList(),
    val categoriesById: Map<Long, CategoryEntity> = emptyMap(),
    val selectableTasks: List<TaskEntity> = emptyList(),
    val effectiveSelectedIds: Set<Long> = emptySet(),
    val span: WeekSpan = WeekSpan(WeekRef(LocalDate.now().year, 1), WeekRef(LocalDate.now().year, 1)),
    val earliestStart: WeekRef = IsoWeeks.weekRef(LocalDate.now()),
    val previewOccurrences: Map<Long, Int> = emptyMap(),
    val analysis: PlanningAnalysis? = null,
    val earliestOutcome: EarliestPeriodOutcome? = null,
)

sealed interface PlanEvent {
    data class Message(val text: String) : PlanEvent
    data class Saved(
        val planId: Long,
        val year: Int,
        val planName: String,
        val openInPlanner: Boolean,
    ) : PlanEvent
}

@HiltViewModel
class PlanViewModel @Inject constructor(
    private val repository: TaskRepository,
    private val planRepository: PlanRepository,
    private val coordinator: AppCoordinator,
) : ViewModel() {

    private val _form = MutableStateFlow(PlanFormState())
    private val _events = MutableSharedFlow<PlanEvent>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    private val initialUiState = buildState(_form.value, emptyList(), emptyList())

    val uiState: StateFlow<PlanUiState> = combine(
        _form,
        repository.categories,
        repository.tasks,
    ) { form, categories, tasks ->
        buildState(form, categories, tasks)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = initialUiState,
        )

    // ---------------------------------------------------------------------------------------------
    // Form updates
    // ---------------------------------------------------------------------------------------------

    fun setMode(mode: PlanMode) {
        _form.update { it.copy(mode = mode) }
    }

    fun setName(name: String) {
        _form.update { it.copy(name = name.take(80)) }
    }

    fun setPeriodType(type: PeriodType) {
        _form.update { it.copy(periodType = type) }
    }

    fun setQuarter(quarter: Int) {
        _form.update { it.copy(quarter = quarter.coerceIn(1, 4)) }
    }

    fun setMonth(month: Int) {
        _form.update { it.copy(month = month.coerceIn(1, 12)) }
    }

    fun setSelectedYear(year: Int) {
        _form.update { form -> form.copyWithYear(year) }
    }

    fun setCustomStartWeek(week: Int) {
        _form.update { form ->
            val maxWeek = IsoWeeks.weeksInYear(form.selectedYear)
            val start = week.coerceIn(1, maxWeek)
            form.copy(customStartWeek = start, customEndWeek = maxOf(form.customEndWeek, start).coerceAtMost(maxWeek))
        }
    }

    fun setCustomEndWeek(week: Int) {
        _form.update { form ->
            val maxWeek = IsoWeeks.weeksInYear(form.selectedYear)
            form.copy(customEndWeek = week.coerceIn(form.customStartWeek, maxWeek))
        }
    }

    fun stepEarliestYear(delta: Int) {
        _form.update { form ->
            val year = (form.earliestYear + delta).coerceIn(2000, 2100)
            val week = form.earliestWeek.coerceIn(1, IsoWeeks.weeksInYear(year))
            form.copy(earliestYear = year, earliestWeek = week)
        }
    }

    fun stepEarliestWeek(delta: Int) {
        _form.update { form ->
            val maxWeek = IsoWeeks.weeksInYear(form.earliestYear)
            form.copy(earliestWeek = (form.earliestWeek + delta).coerceIn(1, maxWeek))
        }
    }

    fun toggleTask(taskId: Long) {
        _form.update { form ->
            val next = if (taskId in form.selectedTaskIds) form.selectedTaskIds - taskId else form.selectedTaskIds + taskId
            form.copy(selectedTaskIds = next)
        }
    }

    fun selectAll() {
        val ids = uiState.value.selectableTasks.map { it.id }.toSet()
        _form.update { it.copy(selectedTaskIds = ids) }
    }

    fun clearSelection() {
        _form.update { it.copy(selectedTaskIds = emptySet()) }
    }

    // ---------------------------------------------------------------------------------------------
    // Voice input
    // ---------------------------------------------------------------------------------------------

    fun onVoicePeriod(text: String) {
        val form = _form.value
        if (form.mode == PlanMode.PERIOD) {
            val parsed = VoiceParser.parsePeriod(text, LocalDate.now(), form.selectedYear)
            if (parsed == null) {
                _events.tryEmit(
                    PlanEvent.Message(
                        "Zeitraum nicht erkannt. Beispiele: „März 2027“, „Q2 2026“, „KW 10 bis 20“.",
                    ),
                )
                return
            }
            _form.update {
                it.copy(
                    selectedYear = parsed.year,
                    periodType = PeriodType.CUSTOM,
                    customStartWeek = parsed.startWeek,
                    customEndWeek = parsed.endWeek,
                )
            }
            _events.tryEmit(
                PlanEvent.Message("Zeitraum übernommen: ${formatWeekSpan(WeekSpan(WeekRef(parsed.year, parsed.startWeek), WeekRef(parsed.year, parsed.endWeek)))}"),
            )
        } else {
            val ref = VoiceParser.parseStartWeek(text, LocalDate.now(), form.earliestYear)
            if (ref == null) {
                _events.tryEmit(
                    PlanEvent.Message(
                        "Start-KW nicht erkannt. Beispiele: „ab KW 40“, „nächste Woche“, „im März 2027“.",
                    ),
                )
                return
            }
            _form.update { it.copy(earliestYear = ref.year, earliestWeek = ref.week) }
            _events.tryEmit(PlanEvent.Message("Start übernommen: ${formatWeekRef(ref)}"))
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Saving
    // ---------------------------------------------------------------------------------------------

    fun savePlan(openInPlanner: Boolean) {
        val state = uiState.value
        val form = state.form
        val selectedIds = state.effectiveSelectedIds
        if (selectedIds.isEmpty()) {
            _events.tryEmit(PlanEvent.Message("Wähle mindestens eine Aufgabe aus."))
            return
        }
        val span: WeekSpan? = when (form.mode) {
            PlanMode.PERIOD -> state.span
            PlanMode.EARLIEST -> state.earliestOutcome?.takeIf { it.found }?.span
        }
        if (span == null) {
            _events.tryEmit(PlanEvent.Message("Es gibt noch keinen realistischen Zeitraum zum Speichern."))
            return
        }
        val planName = form.name.trim().ifBlank { autoName(form, span) }
        viewModelScope.launch {
            val id = planRepository.savePlan(planName, form.mode, span, selectedIds)
            if (id == null) {
                _events.emit(PlanEvent.Message("Plan konnte nicht gespeichert werden."))
            } else {
                if (openInPlanner) {
                    coordinator.showPlanInPlanner(span.start.year, id)
                }
                _events.emit(
                    PlanEvent.Saved(
                        planId = id,
                        year = span.start.year,
                        planName = planName,
                        openInPlanner = openInPlanner,
                    ),
                )
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Derived state
    // ---------------------------------------------------------------------------------------------

    private fun buildState(
        form: PlanFormState,
        categories: List<CategoryEntity>,
        tasks: List<TaskEntity>,
    ): PlanUiState {
        val categoriesById = categories.associateBy { it.id }
        val orderByCategory = categories.associate { it.id to it.sortOrder }
        val selectableTasks = tasks
            .filter { PlanningEngine.isOpenForPlanning(it.toSpec()) }
            .sortedWith(
                compareBy<TaskEntity> { orderByCategory[it.categoryId] ?: Int.MAX_VALUE }
                    .thenBy { it.name.lowercase() },
            )
        val selectableIds = selectableTasks.map { it.id }.toSet()
        val effectiveSelectedIds = form.selectedTaskIds.filter { it in selectableIds }.toSet()
        val span = resolvePeriodSpan(form)
        val earliestStart = runCatching {
            WeekRef(form.earliestYear, form.earliestWeek.coerceIn(1, IsoWeeks.weeksInYear(form.earliestYear)))
        }.getOrElse { IsoWeeks.weekRef(LocalDate.now()) }
        val categorySpecs = categories.map { it.toSpec() }
        val selectedSpecs = selectableTasks.filter { it.id in effectiveSelectedIds }.map { it.toSpec() }

        val analysis = if (form.mode == PlanMode.PERIOD) {
            PlanningEngine.analyzePeriod(selectedSpecs, categorySpecs, span)
        } else {
            null
        }
        val earliestOutcome = if (form.mode == PlanMode.EARLIEST && effectiveSelectedIds.isNotEmpty()) {
            PlanningEngine.calculateEarliestPeriod(
                tasks = selectedSpecs,
                categories = categorySpecs,
                start = earliestStart,
                maxWeeks = PlanningEngine.DEFAULT_MAX_HORIZON_WEEKS,
            )
        } else {
            null
        }
        val preview = if (form.mode == PlanMode.PERIOD) {
            selectableTasks.associate { task ->
                task.id to (PlanningEngine.occurrencesForPlanning(task.toSpec(), span) ?: 0)
            }
        } else {
            emptyMap()
        }

        return PlanUiState(
            form = form,
            categories = categories,
            categoriesById = categoriesById,
            selectableTasks = selectableTasks,
            effectiveSelectedIds = effectiveSelectedIds,
            span = span,
            earliestStart = earliestStart,
            previewOccurrences = preview,
            analysis = analysis,
            earliestOutcome = earliestOutcome,
        )
    }

    private fun resolvePeriodSpan(form: PlanFormState): WeekSpan {
        val year = form.selectedYear.coerceIn(2000, 2100)
        val maxWeek = IsoWeeks.weeksInYear(year)
        return when (form.periodType) {
            PeriodType.QUARTER -> PeriodResolver.quarter(year, form.quarter.coerceIn(1, 4))
            PeriodType.MONTH -> PeriodResolver.month(year, form.month.coerceIn(1, 12))
            PeriodType.CUSTOM -> {
                val start = form.customStartWeek.coerceIn(1, maxWeek)
                val end = form.customEndWeek.coerceIn(start, maxWeek)
                WeekSpan(WeekRef(year, start), WeekRef(year, end))
            }
        }
    }

    private fun PlanFormState.copyWithYear(year: Int): PlanFormState {
        val clampedYear = year.coerceIn(2000, 2100)
        val maxWeek = IsoWeeks.weeksInYear(clampedYear)
        val start = customStartWeek.coerceIn(1, maxWeek)
        val end = customEndWeek.coerceIn(start, maxWeek)
        return copy(
            selectedYear = clampedYear,
            customStartWeek = start,
            customEndWeek = end,
        )
    }

    private fun autoName(form: PlanFormState, span: WeekSpan): String = when (form.mode) {
        PlanMode.EARLIEST -> "Berechnet ab ${formatWeekRef(span.start)}"
        PlanMode.PERIOD -> when (form.periodType) {
            PeriodType.QUARTER -> "Q${form.quarter} ${form.selectedYear}"
            PeriodType.MONTH -> "${germanMonthName(form.month)} ${form.selectedYear}"
            PeriodType.CUSTOM -> if (span.start.week == span.end.week) {
                "KW ${span.start.week} · ${form.selectedYear}"
            } else {
                "KW ${span.start.week}–${span.end.week} · ${form.selectedYear}"
            }
        }
    }

    private fun germanMonthName(month: Int): String = listOf(
        "Januar", "Februar", "März", "April", "Mai", "Juni",
        "Juli", "August", "September", "Oktober", "November", "Dezember",
    )[(month - 1).coerceIn(0, 11)]
}
