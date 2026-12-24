package de.zeitplaner.app.domain.planner

import de.zeitplaner.app.domain.model.CategorySpec
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.model.TaskSpec
import kotlin.math.max

enum class TrafficLight {
    GREEN,
    YELLOW,
    RED,
}

sealed interface PlanningWarning {
    data class NoOccurrence(val taskId: Long, val taskName: String) : PlanningWarning
    data class AllowedWeeksOutside(val taskId: Long, val taskName: String, val allowedWeeks: List<Int>) : PlanningWarning
    data class TimeWindowShorterThanTask(
        val taskId: Long,
        val taskName: String,
        val estimatedMinutes: Int,
        val windowMinutes: Int,
    ) : PlanningWarning

    data class ZeroCategoryCapacity(val categoryId: Long, val categoryName: String) : PlanningWarning
}

data class TaskDemand(
    val task: TaskSpec,
    val occurrences: Int,
    val minutes: Int,
    val warnings: List<PlanningWarning> = emptyList(),
) {
    val hours: Double get() = minutes / 60.0
}

data class CategoryLoad(
    val category: CategorySpec,
    val demandMinutes: Int,
    val capacityMinutes: Int,
    val occurrences: Int,
    val taskCount: Int,
) {
    val utilization: Double
        get() = when {
            capacityMinutes > 0 -> demandMinutes.toDouble() / capacityMinutes
            demandMinutes > 0 -> Double.POSITIVE_INFINITY
            else -> 0.0
        }

    val deficitMinutes: Int get() = max(0, demandMinutes - capacityMinutes)

    val trafficLight: TrafficLight get() = PlanningEngine.trafficLight(demandMinutes, capacityMinutes)
}

data class RealismSuggestion(
    /** Sum of all category deficits in minutes. */
    val extraMinutes: Int,
    /** Number of additional weeks that would make the plan feasible, or null if extending alone cannot fix it. */
    val extensionWeeks: Int?,
    /** Tasks whose removal fixes all category deficits (minimum count by largest tasks per category). */
    val tasksToMove: List<TaskDemand>,
    /** Large tasks that are candidates for splitting into smaller steps. */
    val splitCandidates: List<TaskDemand>,
    val overloadedCategories: List<CategoryLoad>,
)

data class PlanningAnalysis(
    val span: WeekSpan,
    val taskDemands: List<TaskDemand>,
    val categoryLoads: List<CategoryLoad>,
    val totalDemandMinutes: Int,
    val totalCapacityMinutes: Int,
    val warnings: List<PlanningWarning>,
    val hasTasks: Boolean,
    val suggestion: RealismSuggestion? = null,
) {
    val weeks: Int get() = span.weeks

    val utilization: Double
        get() = when {
            totalCapacityMinutes > 0 -> totalDemandMinutes.toDouble() / totalCapacityMinutes
            totalDemandMinutes > 0 -> Double.POSITIVE_INFINITY
            else -> 0.0
        }

    /** Overall light: worst of total utilization and every category utilization. */
    val trafficLight: TrafficLight
        get() {
            if (!hasTasks) return TrafficLight.GREEN
            var worst = PlanningEngine.trafficLight(totalDemandMinutes, totalCapacityMinutes)
            for (load in categoryLoads) {
                val categoryLight = load.trafficLight
                if (categoryLight.ordinal > worst.ordinal) worst = categoryLight
            }
            return worst
        }

    val totalDeficitMinutes: Int get() = max(0, totalDemandMinutes - totalCapacityMinutes)
}

enum class EarliestInfeasibleReason {
    NO_TASKS,
    ZERO_CAPACITY,
    WEEK_CONSTRAINTS,
    NOT_ENOUGH_CAPACITY,
}

data class EarliestPeriodOutcome(
    val found: Boolean,
    val start: WeekRef,
    val span: WeekSpan?,
    val analysis: PlanningAnalysis?,
    val maxWeeks: Int,
    val reason: EarliestInfeasibleReason?,
)

/**
 * Deterministic planning engine for both modes.
 *
 * Capacity is tracked per category, because category hours are not interchangeable
 * (for example child-care hours cannot cover paperwork). The total utilization still follows
 * the specification: sum(estimated effort) / sum(available time of used categories).
 */
object PlanningEngine {
    const val DEFAULT_MAX_HORIZON_WEEKS = 53

    fun trafficLight(demandMinutes: Int, capacityMinutes: Int): TrafficLight {
        if (demandMinutes <= 0) return TrafficLight.GREEN
        if (capacityMinutes <= 0) return TrafficLight.RED
        if (demandMinutes > capacityMinutes) return TrafficLight.RED
        // demand / capacity >= 0.80  <=>  5 * demand >= 4 * capacity (integer-safe)
        return if (demandMinutes.toLong() * 5L >= capacityMinutes.toLong() * 4L) {
            TrafficLight.YELLOW
        } else {
            TrafficLight.GREEN
        }
    }

    fun isOpenForPlanning(task: TaskSpec): Boolean = !(task.isCompleted && task.recurrence == RecurrenceType.ONCE)

    fun occurrencesForPlanning(task: TaskSpec, span: WeekSpan): Int? {
        if (!isOpenForPlanning(task)) return null
        if (task.recurrence == RecurrenceType.ONCE) return 1
        return RecurrenceCalculator.countOccurrences(task, span.startDate, span.endDateInclusive)
    }

    /**
     * Mode A: analyze a fixed period.
     * Completed one-time tasks are ignored. Recurring tasks count every occurrence in the period.
     */
    fun analyzePeriod(tasks: List<TaskSpec>, categories: List<CategorySpec>, span: WeekSpan): PlanningAnalysis {
        val active = tasks.filter(::isOpenForPlanning)
        val core = analyzeCore(active, categories, span)
        if (core.trafficLight != TrafficLight.RED || !core.hasTasks) return core
        val suggestion = buildSuggestion(active, categories, span, core)
        return core.copy(suggestion = suggestion)
    }

    /**
     * Mode B: earliest period starting at [start] (1..maxWeeks weeks) that fits all categories and
     * whose once-tasks' allowed calendar weeks are included. Returns the first feasible period
     * (green or yellow). A period is feasible when no category is over 100 %.
     */
    fun calculateEarliestPeriod(
        tasks: List<TaskSpec>,
        categories: List<CategorySpec>,
        start: WeekRef,
        maxWeeks: Int = DEFAULT_MAX_HORIZON_WEEKS,
    ): EarliestPeriodOutcome {
        require(maxWeeks >= 1) { "maxWeeks muss >= 1 sein" }
        val active = tasks.filter(::isOpenForPlanning)
        if (active.isEmpty()) {
            return EarliestPeriodOutcome(
                found = false,
                start = start,
                span = null,
                analysis = null,
                maxWeeks = maxWeeks,
                reason = EarliestInfeasibleReason.NO_TASKS,
            )
        }
        val categoriesById = categories.associateBy { it.id }
        val onceWithWeekLimits = active.filter { it.recurrence == RecurrenceType.ONCE && it.allowedWeeks.isNotEmpty() }

        var lastAnalysis: PlanningAnalysis? = null
        var lastConstraintsSatisfied = false
        for (length in 1..maxWeeks) {
            val span = WeekSpan(start, start.plusWeeks((length - 1).toLong()))
            val analysis = analyzeCore(active, categories, span)
            lastAnalysis = analysis
            val spanWeekNumbers = span.weekNumbers()
            lastConstraintsSatisfied = onceWithWeekLimits.all { task -> spanWeekNumbers.any { it in task.allowedWeeks } }
            val fitsAllCategories = analysis.categoryLoads.all { it.demandMinutes <= it.capacityMinutes }
            if (analysis.hasTasks && lastConstraintsSatisfied && fitsAllCategories) {
                return EarliestPeriodOutcome(
                    found = true,
                    start = start,
                    span = span,
                    analysis = analysis,
                    maxWeeks = maxWeeks,
                    reason = null,
                )
            }
        }

        val hasZeroCapacity = active.any { task -> (categoriesById[task.categoryId]?.weeklyMinutes ?: 0) <= 0 }
        val reason = when {
            hasZeroCapacity -> EarliestInfeasibleReason.ZERO_CAPACITY
            !lastConstraintsSatisfied -> EarliestInfeasibleReason.WEEK_CONSTRAINTS
            else -> EarliestInfeasibleReason.NOT_ENOUGH_CAPACITY
        }
        return EarliestPeriodOutcome(
            found = false,
            start = start,
            span = null,
            analysis = lastAnalysis,
            maxWeeks = maxWeeks,
            reason = reason,
        )
    }

    private fun analyzeCore(
        activeTasks: List<TaskSpec>,
        categories: List<CategorySpec>,
        span: WeekSpan,
    ): PlanningAnalysis {
        val categoriesById = categories.associateBy { it.id }
        val spanWeekNumbers = span.weekNumbers()
        val demands = mutableListOf<TaskDemand>()
        val warnings = mutableListOf<PlanningWarning>()

        for (task in activeTasks) {
            val category = categoriesById[task.categoryId] ?: continue
            val taskWarnings = mutableListOf<PlanningWarning>()
            val windowMinutes = timeWindowLength(task)
            if (windowMinutes != null && task.estimatedMinutes > windowMinutes) {
                taskWarnings.add(
                    PlanningWarning.TimeWindowShorterThanTask(
                        taskId = task.id,
                        taskName = task.name,
                        estimatedMinutes = task.estimatedMinutes,
                        windowMinutes = windowMinutes,
                    ),
                )
            }

            val demand = if (task.recurrence == RecurrenceType.ONCE) {
                val outside = task.allowedWeeks.isNotEmpty() && task.allowedWeeks.none { it in spanWeekNumbers }
                if (outside) {
                    taskWarnings.add(
                        PlanningWarning.AllowedWeeksOutside(
                            taskId = task.id,
                            taskName = task.name,
                            allowedWeeks = task.allowedWeeks,
                        ),
                    )
                }
                TaskDemand(task, occurrences = 1, minutes = task.estimatedMinutes, warnings = taskWarnings.toList())
            } else {
                val occurrences = RecurrenceCalculator.countOccurrences(task, span.startDate, span.endDateInclusive)
                if (occurrences == 0) {
                    taskWarnings.add(PlanningWarning.NoOccurrence(task.id, task.name))
                }
                TaskDemand(
                    task = task,
                    occurrences = occurrences,
                    minutes = occurrences * task.estimatedMinutes,
                    warnings = taskWarnings.toList(),
                )
            }
            demands.add(demand)
            warnings.addAll(demand.warnings)
            // Keep the compiler aware that category is part of the plan; grouping happens below.
            check(category.id == task.categoryId)
        }

        val loads = activeTasks
            .map { it.categoryId }
            .distinct()
            .mapNotNull { categoryId -> categoriesById[categoryId] }
            .map { category ->
                val categoryDemands = demands.filter { it.task.categoryId == category.id }
                val demandMinutes = categoryDemands.sumOf { it.minutes }
                val occurrences = categoryDemands.sumOf { it.occurrences }
                val capacity = safeMultiply(category.weeklyMinutes, span.weeks)
                CategoryLoad(
                    category = category,
                    demandMinutes = demandMinutes,
                    capacityMinutes = capacity,
                    occurrences = occurrences,
                    taskCount = categoryDemands.size,
                )
            }
            .sortedWith(compareBy<CategoryLoad> { it.category.sortOrder }.thenBy { it.category.id })

        for (load in loads) {
            if (load.category.weeklyMinutes <= 0 && load.demandMinutes > 0) {
                warnings.add(PlanningWarning.ZeroCategoryCapacity(load.category.id, load.category.name))
            }
        }

        val totalDemand = demands.sumOf { it.minutes }
        val totalCapacity = loads.sumOf { it.capacityMinutes }
        return PlanningAnalysis(
            span = span,
            taskDemands = demands,
            categoryLoads = loads,
            totalDemandMinutes = totalDemand,
            totalCapacityMinutes = totalCapacity,
            warnings = warnings,
            hasTasks = demands.isNotEmpty(),
            suggestion = null,
        )
    }

    private fun buildSuggestion(
        activeTasks: List<TaskSpec>,
        categories: List<CategorySpec>,
        span: WeekSpan,
        analysis: PlanningAnalysis,
    ): RealismSuggestion {
        val overloaded = analysis.categoryLoads.filter { it.demandMinutes > it.capacityMinutes }
        val extraMinutes = overloaded.sumOf { it.deficitMinutes }

        val tasksToMove = mutableListOf<TaskDemand>()
        for (load in overloaded) {
            var remainingDeficit = load.deficitMinutes
            val candidates = analysis.taskDemands
                .filter { it.task.categoryId == load.category.id && it.minutes > 0 }
                .sortedWith(compareByDescending<TaskDemand> { it.minutes }.thenBy { it.task.id })
            for (candidate in candidates) {
                if (remainingDeficit <= 0) break
                tasksToMove.add(candidate)
                remainingDeficit -= candidate.minutes
            }
        }

        val splitCandidates = analysis.taskDemands
            .filter { it.task.estimatedMinutes >= 120 }
            .sortedWith(compareByDescending<TaskDemand> { it.task.estimatedMinutes }.thenBy { it.task.id })
            .take(3)

        val zeroOverloaded = overloaded.any { it.category.weeklyMinutes <= 0 }
        var extensionWeeks: Int? = null
        if (!zeroOverloaded) {
            for (extraWeeks in 1..52) {
                val extendedSpan = WeekSpan(span.start, span.end.plusWeeks(extraWeeks.toLong()))
                val extended = analyzeCore(activeTasks, categories, extendedSpan)
                if (extended.categoryLoads.all { it.demandMinutes <= it.capacityMinutes }) {
                    extensionWeeks = extraWeeks
                    break
                }
            }
        }

        return RealismSuggestion(
            extraMinutes = extraMinutes,
            extensionWeeks = extensionWeeks,
            tasksToMove = tasksToMove,
            splitCandidates = splitCandidates,
            overloadedCategories = overloaded,
        )
    }

    private fun timeWindowLength(task: TaskSpec): Int? {
        val start = task.timeWindowStartMinute ?: return null
        val end = task.timeWindowEndMinute ?: return null
        val startNorm = Math.floorMod(start, 1440)
        val endNorm = Math.floorMod(end, 1440)
        val length = Math.floorMod(endNorm - startNorm, 1440)
        return if (length == 0) 1440 else length
    }

    private fun safeMultiply(a: Int, b: Int): Int {
        val result = a.toLong() * b.toLong()
        return result.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
    }
}
