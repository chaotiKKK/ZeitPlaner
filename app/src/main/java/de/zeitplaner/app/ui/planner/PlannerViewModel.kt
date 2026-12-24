package de.zeitplaner.app.ui.planner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.zeitplaner.app.core.AppCoordinator
import de.zeitplaner.app.core.PlannerHighlight
import de.zeitplaner.app.data.local.CategoryEntity
import de.zeitplaner.app.data.local.PlanEntity
import de.zeitplaner.app.data.local.PlanTaskEntity
import de.zeitplaner.app.data.local.TaskEntity
import de.zeitplaner.app.data.local.toSpec
import de.zeitplaner.app.data.repository.PlanRepository
import de.zeitplaner.app.data.repository.TaskRepository
import de.zeitplaner.app.domain.planner.IsoWeeks
import de.zeitplaner.app.domain.planner.PeriodResolver
import de.zeitplaner.app.domain.planner.PlanningAnalysis
import de.zeitplaner.app.domain.planner.PlanningEngine
import de.zeitplaner.app.domain.planner.WeekRef
import de.zeitplaner.app.domain.planner.WeekSpan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class PlanWeekInfo(
    val plan: PlanEntity,
    val analysis: PlanningAnalysis,
)

data class PlannerUiState(
    val selectedYear: Int = LocalDate.now().year,
    val weeksInYear: Int = IsoWeeks.weeksInYear(LocalDate.now().year),
    val todayWeek: WeekRef = IsoWeeks.weekRef(LocalDate.now()),
    val weekCells: Map<Int, List<PlanWeekInfo>> = emptyMap(),
    val planCount: Int = 0,
    val highlightPlanId: Long? = null,
)

private data class PlannerData(
    val categories: List<CategoryEntity>,
    val tasks: List<TaskEntity>,
    val plans: List<PlanEntity>,
    val planTasks: List<PlanTaskEntity>,
)

@HiltViewModel
class PlannerViewModel @Inject constructor(
    private val repository: TaskRepository,
    private val planRepository: PlanRepository,
    private val coordinator: AppCoordinator,
) : ViewModel() {

    private val selectedYear = MutableStateFlow(LocalDate.now().year)

    private val dataFlow = combine(
        repository.categories,
        repository.tasks,
        repository.plans,
        repository.planTasks,
    ) { categories, tasks, plans, planTasks ->
        PlannerData(categories, tasks, plans, planTasks)
    }

    val uiState: StateFlow<PlannerUiState> = combine(
        selectedYear,
        dataFlow,
        coordinator.plannerHighlight,
    ) { year, data, highlight ->
        buildState(selectedYear = highlight?.year ?: year, data = data, highlight = highlight)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = PlannerUiState(),
        )

    init {
        viewModelScope.launch {
            coordinator.plannerHighlight.collect { highlight ->
                if (highlight != null) selectedYear.value = highlight.year
            }
        }
    }

    fun setYear(year: Int) {
        coordinator.clearPlannerHighlight()
        selectedYear.value = year.coerceIn(2000, 2100)
    }

    fun goToToday() {
        setYear(LocalDate.now().year)
    }

    fun deletePlan(planId: Long) {
        viewModelScope.launch {
            planRepository.deletePlan(planId)
            if (coordinator.plannerHighlight.value?.planId == planId) {
                coordinator.clearPlannerHighlight()
            }
        }
    }

    private fun buildState(
        selectedYear: Int,
        data: PlannerData,
        highlight: PlannerHighlight?,
    ): PlannerUiState {
        val categoriesById = data.categories.associateBy { it.id }
        val tasksById = data.tasks.associateBy { it.id }
        val categorySpecs = data.categories.map { it.toSpec() }
        val taskIdsByPlan = data.planTasks.groupBy({ it.planId }, { it.taskId })
        val today = LocalDate.now()

        val cells = mutableMapOf<Int, MutableList<PlanWeekInfo>>()
        for (plan in data.plans) {
            val span = runCatching {
                WeekSpan(WeekRef(plan.startYear, plan.startWeek), WeekRef(plan.endYear, plan.endWeek))
            }.getOrNull() ?: continue
            val taskSpecs = taskIdsByPlan[plan.id].orEmpty().mapNotNull { tasksById[it]?.toSpec() }
            val analysis = PlanningEngine.analyzePeriod(taskSpecs, categorySpecs, span)
            val info = PlanWeekInfo(plan = plan, analysis = analysis)
            for (weekRef in span.weeksInYear(selectedYear)) {
                cells.getOrPut(weekRef.week) { mutableListOf() }.add(info)
            }
        }
        // Stable order: newest plan first inside each week sheet.
        val sortedCells = cells.mapValues { (_, infos) -> infos.sortedByDescending { it.plan.createdAt } }

        return PlannerUiState(
            selectedYear = selectedYear,
            weeksInYear = IsoWeeks.weeksInYear(selectedYear),
            todayWeek = IsoWeeks.weekRef(today),
            weekCells = sortedCells,
            planCount = data.plans.size,
            highlightPlanId = highlight?.planId,
        )
    }
}
