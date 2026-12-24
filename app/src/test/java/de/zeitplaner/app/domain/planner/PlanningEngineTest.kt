package de.zeitplaner.app.domain.planner

import de.zeitplaner.app.domain.model.CategorySpec
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.model.TaskSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PlanningEngineTest {

    private fun category(id: Long, weeklyMinutes: Int, name: String = "Kat$id") = CategorySpec(
        id = id,
        name = name,
        icon = "📌",
        colorHex = "#7FD1C1",
        weeklyMinutes = weeklyMinutes,
        defaultMinutes = 30,
        sortOrder = id.toInt(),
    )

    private fun task(
        id: Long,
        categoryId: Long,
        minutes: Int,
        recurrence: RecurrenceType = RecurrenceType.ONCE,
        anchor: LocalDate = LocalDate.of(2026, 1, 1),
        nWeeks: Int = 2,
        weekdaysOnly: Boolean = false,
        weekendOnly: Boolean = false,
        allowedWeeks: List<Int> = emptyList(),
        timeWindowStartMinute: Int? = null,
        timeWindowEndMinute: Int? = null,
        isCompleted: Boolean = false,
    ) = TaskSpec(
        id = id,
        name = "Aufgabe $id",
        categoryId = categoryId,
        estimatedMinutes = minutes,
        recurrence = recurrence,
        recurrenceNWeeks = nWeeks,
        weekdaysOnly = weekdaysOnly,
        weekendOnly = weekendOnly,
        allowedWeeks = allowedWeeks,
        timeWindowStartMinute = timeWindowStartMinute,
        timeWindowEndMinute = timeWindowEndMinute,
        anchorEpochDay = anchor.toEpochDay(),
        isCompleted = isCompleted,
    )

    private fun span2026(startWeek: Int, endWeek: Int) = WeekSpan(WeekRef(2026, startWeek), WeekRef(2026, endWeek))

    // ---------------------------------------------------------------------------------------------
    // Traffic-light thresholds
    // ---------------------------------------------------------------------------------------------

    @Test
    fun trafficLight_exactBoundaries() {
        assertEquals(TrafficLight.GREEN, PlanningEngine.trafficLight(0, 0))
        assertEquals(TrafficLight.GREEN, PlanningEngine.trafficLight(0, 100))
        assertEquals(TrafficLight.RED, PlanningEngine.trafficLight(1, 0))
        assertEquals(TrafficLight.GREEN, PlanningEngine.trafficLight(79, 100))
        assertEquals(TrafficLight.YELLOW, PlanningEngine.trafficLight(80, 100))
        assertEquals(TrafficLight.YELLOW, PlanningEngine.trafficLight(100, 100))
        assertEquals(TrafficLight.RED, PlanningEngine.trafficLight(101, 100))
        assertEquals(TrafficLight.GREEN, PlanningEngine.trafficLight(143, 180))
        assertEquals(TrafficLight.YELLOW, PlanningEngine.trafficLight(144, 180))
        assertEquals(TrafficLight.YELLOW, PlanningEngine.trafficLight(180, 180))
        assertEquals(TrafficLight.RED, PlanningEngine.trafficLight(181, 180))
    }

    @Test
    fun analyzePeriod_79_80_and_over100Percent() {
        val category = category(1, weeklyMinutes = 300) // 2 weeks -> 600 minutes capacity
        val span = span2026(10, 11)

        val green = PlanningEngine.analyzePeriod(listOf(task(1, 1, 479)), listOf(category), span)
        assertEquals(479.0 / 600.0, green.utilization, 1e-9)
        assertEquals(TrafficLight.GREEN, green.trafficLight)
        assertEquals(TrafficLight.GREEN, green.categoryLoads.single().trafficLight)

        val yellow = PlanningEngine.analyzePeriod(listOf(task(1, 1, 480)), listOf(category), span)
        assertEquals(0.8, yellow.utilization, 1e-9)
        assertEquals(TrafficLight.YELLOW, yellow.trafficLight)

        val exact = PlanningEngine.analyzePeriod(listOf(task(1, 1, 600)), listOf(category), span)
        assertEquals(1.0, exact.utilization, 1e-9)
        assertEquals(TrafficLight.YELLOW, exact.trafficLight)

        val red = PlanningEngine.analyzePeriod(listOf(task(1, 1, 601)), listOf(category), span)
        assertTrue(red.utilization > 1.0)
        assertEquals(TrafficLight.RED, red.trafficLight)
    }

    // ---------------------------------------------------------------------------------------------
    // Overall utilization vs per-category utilization
    // ---------------------------------------------------------------------------------------------

    @Test
    fun overallTraffic_isWorstOfTotalAndPerCategory() {
        // Category A: 300 min/week * 2 = 600 capacity. Category B: 1200 min/week * 2 = 2400 capacity.
        val categories = listOf(category(1, 300), category(2, 1200))
        val span = span2026(10, 11)

        // A: 500/600 = 83.3% (yellow), B: 600/2400 = 25% (green), total 1100/3000 = 36.7% (green)
        val yellow = PlanningEngine.analyzePeriod(
            listOf(task(1, 1, 500), task(2, 2, 600)),
            categories,
            span,
        )
        assertEquals(1100.0 / 3000.0, yellow.utilization, 1e-9)
        assertTrue(yellow.utilization < 0.8)
        assertEquals(TrafficLight.YELLOW, yellow.categoryLoads.first { it.category.id == 1L }.trafficLight)
        assertEquals(TrafficLight.GREEN, yellow.categoryLoads.first { it.category.id == 2L }.trafficLight)
        assertEquals(TrafficLight.YELLOW, yellow.trafficLight)

        // A: 700/600 = 116.7% (red), B: 600/2400 = 25% (green), total 1300/3000 = 43.3% (green)
        val red = PlanningEngine.analyzePeriod(
            listOf(task(1, 1, 700), task(2, 2, 600)),
            categories,
            span,
        )
        assertEquals(1300.0 / 3000.0, red.utilization, 1e-9)
        assertEquals(TrafficLight.RED, red.categoryLoads.first { it.category.id == 1L }.trafficLight)
        assertEquals(TrafficLight.RED, red.trafficLight)
        assertNotNull(red.suggestion)
        assertEquals(listOf(1L), red.suggestion!!.overloadedCategories.map { it.category.id })
        assertEquals(100, red.suggestion!!.extraMinutes)
    }

    @Test
    fun analyzePeriod_countsRecurringOccurrencesWithinWeeks() {
        val categories = listOf(category(1, 600))
        val span = span2026(10, 11) // Monday 2026-03-02 .. Sunday 2026-03-15
        val daily = task(
            id = 1,
            categoryId = 1,
            minutes = 30,
            recurrence = RecurrenceType.DAILY,
            anchor = LocalDate.of(2026, 3, 1),
        )
        val analysis = PlanningEngine.analyzePeriod(listOf(daily), categories, span)
        val load = analysis.categoryLoads.single()
        assertEquals(14, load.occurrences)
        assertEquals(420, load.demandMinutes)
        assertEquals(1200, load.capacityMinutes)
        assertEquals(420.0 / 1200.0, load.utilization, 1e-9)
        assertEquals(TrafficLight.GREEN, analysis.trafficLight)
    }

    @Test
    fun analyzePeriod_ignoresCompletedOnceTasks() {
        val category = category(1, 0)
        val done = task(1, 1, 60, isCompleted = true)
        val analysis = PlanningEngine.analyzePeriod(listOf(done), listOf(category), span2026(10, 11))
        assertFalse(analysis.hasTasks)
        assertTrue(analysis.taskDemands.isEmpty())
        assertTrue(analysis.categoryLoads.isEmpty())
        assertEquals(0, analysis.totalDemandMinutes)
        assertEquals(0, analysis.totalCapacityMinutes)
        assertEquals(TrafficLight.GREEN, analysis.trafficLight)
        assertNull(analysis.suggestion)
        assertFalse(PlanningEngine.isOpenForPlanning(done))
        assertTrue(PlanningEngine.isOpenForPlanning(done.copy(isCompleted = false)))
        // A recurring task stays open for planning even when a previous occurrence was completed.
        assertTrue(PlanningEngine.isOpenForPlanning(done.copy(recurrence = RecurrenceType.WEEKLY)))
    }

    @Test
    fun occurrencesForPlanning_onceCountsOneEvenAllowedWeeksOutside() {
        val span = span2026(10, 11)
        val once = task(1, 1, 60, allowedWeeks = listOf(50))
        assertEquals(1, PlanningEngine.occurrencesForPlanning(once, span))
        val recurring = task(2, 1, 60, recurrence = RecurrenceType.WEEKLY, anchor = LocalDate.of(2026, 3, 2))
        assertEquals(2, PlanningEngine.occurrencesForPlanning(recurring, span))
    }

    // ---------------------------------------------------------------------------------------------
    // Warnings
    // ---------------------------------------------------------------------------------------------

    @Test
    fun warnings_allowedWeeksOutsideAndTimeWindowShorterThanTask() {
        val category = category(1, 1000)
        val span = span2026(10, 11)
        val outside = task(1, 1, 60, allowedWeeks = listOf(50))
        val shortWindow = task(
            id = 2,
            categoryId = 1,
            minutes = 120,
            timeWindowStartMinute = 9 * 60,
            timeWindowEndMinute = 10 * 60,
        )
        val analysis = PlanningEngine.analyzePeriod(listOf(outside, shortWindow), listOf(category), span)

        val outsideWarnings = analysis.taskDemands.first { it.task.id == 1L }.warnings
        assertTrue(outsideWarnings.any { it is PlanningWarning.AllowedWeeksOutside && it.allowedWeeks == listOf(50) })
        assertEquals(60, analysis.taskDemands.first { it.task.id == 1L }.minutes)

        val windowWarning = analysis.taskDemands.first { it.task.id == 2L }.warnings
            .filterIsInstance<PlanningWarning.TimeWindowShorterThanTask>()
            .single()
        assertEquals(120, windowWarning.estimatedMinutes)
        assertEquals(60, windowWarning.windowMinutes)
        assertTrue(analysis.warnings.containsAll(outsideWarnings + windowWarning))
    }

    @Test
    fun warnings_missingOccurrenceStillHasZeroDemand() {
        val category = category(1, 600)
        val span = span2026(8, 8) // 2026-02-16 .. 2026-02-22
        val monthly = task(
            id = 1,
            categoryId = 1,
            minutes = 60,
            recurrence = RecurrenceType.MONTHLY,
            anchor = LocalDate.of(2026, 1, 31),
        )
        val analysis = PlanningEngine.analyzePeriod(listOf(monthly), listOf(category), span)
        val demand = analysis.taskDemands.single()
        assertEquals(0, demand.occurrences)
        assertEquals(0, demand.minutes)
        assertTrue(demand.warnings.any { it is PlanningWarning.NoOccurrence })
        val load = analysis.categoryLoads.single()
        assertEquals(0, load.demandMinutes)
        assertEquals(1, load.taskCount)
        assertEquals(0, load.occurrences)
        assertTrue(analysis.hasTasks)
        assertEquals(TrafficLight.GREEN, analysis.trafficLight)
    }

    @Test
    fun warnings_zeroCategoryCapacityIsReported() {
        val category = category(1, 0)
        val analysis = PlanningEngine.analyzePeriod(listOf(task(1, 1, 60)), listOf(category), span2026(10, 11))
        assertTrue(analysis.warnings.any { it is PlanningWarning.ZeroCategoryCapacity && it.categoryId == 1L })
        assertEquals(TrafficLight.RED, analysis.trafficLight)
        val load = analysis.categoryLoads.single()
        assertTrue(load.utilization.isInfinite())
        assertEquals(60, load.deficitMinutes)
    }

    // ---------------------------------------------------------------------------------------------
    // Red suggestion (Modus A)
    // ---------------------------------------------------------------------------------------------

    @Test
    fun redSuggestion_reportsExtraTimeTasksToMoveExtensionAndSplitCandidates() {
        val category = category(1, 300) // 2 weeks -> 600 capacity
        val span = span2026(10, 11)
        val tasks = listOf(task(1, 1, 400), task(2, 1, 300), task(3, 1, 100))
        val analysis = PlanningEngine.analyzePeriod(tasks, listOf(category), span)

        assertEquals(800, analysis.totalDemandMinutes)
        assertEquals(600, analysis.totalCapacityMinutes)
        assertEquals(TrafficLight.RED, analysis.trafficLight)
        val suggestion = analysis.suggestion
        assertNotNull(suggestion)
        suggestion!!
        assertEquals(200, suggestion.extraMinutes)
        assertEquals(1, suggestion.extensionWeeks)
        assertEquals(listOf(1L), suggestion.tasksToMove.map { it.task.id })
        assertEquals(listOf(1L, 2L), suggestion.splitCandidates.map { it.task.id })
        assertEquals(listOf(1L), suggestion.overloadedCategories.map { it.category.id })
    }

    @Test
    fun redSuggestion_noExtensionWhenRecurringTaskPermanentlyOverloadsCategory() {
        val category = category(1, 120) // 120 min/week
        val span = span2026(41, 41) // 2026-10-05 .. 2026-10-11
        val daily = task(
            id = 1,
            categoryId = 1,
            minutes = 30,
            recurrence = RecurrenceType.DAILY,
            anchor = LocalDate.of(2026, 10, 5),
        )
        val analysis = PlanningEngine.analyzePeriod(listOf(daily), listOf(category), span)

        assertEquals(7, analysis.taskDemands.single().occurrences)
        assertEquals(210, analysis.totalDemandMinutes)
        assertEquals(120, analysis.totalCapacityMinutes)
        val suggestion = analysis.suggestion!!
        assertEquals(90, suggestion.extraMinutes)
        assertNull(suggestion.extensionWeeks)
        assertEquals(listOf(1L), suggestion.tasksToMove.map { it.task.id })
        assertTrue(suggestion.splitCandidates.isEmpty())
    }

    @Test
    fun redSuggestion_zeroCapacityCategoryCannotBeFixedByExtension() {
        val category = category(1, 0)
        val analysis = PlanningEngine.analyzePeriod(listOf(task(1, 1, 60)), listOf(category), span2026(10, 11))
        val suggestion = analysis.suggestion!!
        assertEquals(60, suggestion.extraMinutes)
        assertNull(suggestion.extensionWeeks)
        assertEquals(0, suggestion.overloadedCategories.single().category.weeklyMinutes)
        assertEquals(listOf(1L), suggestion.tasksToMove.map { it.task.id })
    }

    @Test
    fun yellowAndGreen_haveNoSuggestion() {
        val category = category(1, 300)
        val yellow = PlanningEngine.analyzePeriod(listOf(task(1, 1, 500)), listOf(category), span2026(10, 11))
        assertEquals(TrafficLight.YELLOW, yellow.trafficLight)
        assertNull(yellow.suggestion)

        val green = PlanningEngine.analyzePeriod(listOf(task(1, 1, 400)), listOf(category), span2026(10, 11))
        assertEquals(TrafficLight.GREEN, green.trafficLight)
        assertNull(green.suggestion)
    }

    // ---------------------------------------------------------------------------------------------
    // Modus B: tasks -> earliest realistic period
    // ---------------------------------------------------------------------------------------------

    @Test
    fun earliestPeriod_returnsFirstPeriodAtExactly100Percent() {
        val category = category(1, 300) // 300 min/week
        val outcome = PlanningEngine.calculateEarliestPeriod(
            tasks = listOf(task(1, 1, 600)),
            categories = listOf(category),
            start = WeekRef(2026, 10),
        )
        assertTrue(outcome.found)
        assertEquals(WeekRef(2026, 10), outcome.span!!.start)
        assertEquals(WeekRef(2026, 11), outcome.span.end)
        assertEquals(2, outcome.span.weeks)
        assertEquals(1.0, outcome.analysis!!.utilization, 1e-9)
        assertEquals(TrafficLight.YELLOW, outcome.analysis.trafficLight)
        assertNull(outcome.reason)
    }

    @Test
    fun earliestPeriod_returnsGreenPeriodWhenItFits() {
        val category = category(1, 500) // 500 min/week
        val outcome = PlanningEngine.calculateEarliestPeriod(
            tasks = listOf(task(1, 1, 600)),
            categories = listOf(category),
            start = WeekRef(2026, 10),
        )
        assertTrue(outcome.found)
        assertEquals(2, outcome.span!!.weeks)
        assertEquals(0.6, outcome.analysis!!.utilization, 1e-9)
        assertEquals(TrafficLight.GREEN, outcome.analysis.trafficLight)
    }

    @Test
    fun earliestPeriod_waitsUntilOnceTaskAllowedWeekIsInsideSpan() {
        val category = category(1, 1000)
        val constrained = task(1, 1, 100, allowedWeeks = listOf(45))
        val outcome = PlanningEngine.calculateEarliestPeriod(
            tasks = listOf(constrained),
            categories = listOf(category),
            start = WeekRef(2026, 40),
        )
        assertTrue(outcome.found)
        assertEquals(WeekRef(2026, 40), outcome.span!!.start)
        assertEquals(WeekRef(2026, 45), outcome.span.end)
        assertEquals(6, outcome.span.weeks)

        val tooShort = PlanningEngine.calculateEarliestPeriod(
            tasks = listOf(constrained),
            categories = listOf(category),
            start = WeekRef(2026, 40),
            maxWeeks = 5,
        )
        assertFalse(tooShort.found)
        assertEquals(EarliestInfeasibleReason.WEEK_CONSTRAINTS, tooShort.reason)
        assertNotNull(tooShort.analysis)
        assertNull(tooShort.span)
    }

    @Test
    fun earliestPeriod_crossesYearBoundary() {
        assertEquals(53, IsoWeeks.weeksInYear(2026))
        val category = category(1, 300)
        val outcome = PlanningEngine.calculateEarliestPeriod(
            tasks = listOf(task(1, 1, 600)),
            categories = listOf(category),
            start = WeekRef(2026, 53),
        )
        assertTrue(outcome.found)
        val span = outcome.span!!
        assertEquals(WeekRef(2026, 53), span.start)
        assertEquals(WeekRef(2027, 1), span.end)
        assertEquals(2, span.weeks)
        assertEquals(600, outcome.analysis!!.totalCapacityMinutes)
        assertEquals(TrafficLight.YELLOW, outcome.analysis!!.trafficLight)
    }

    @Test
    fun earliestPeriod_infeasibleDueToPermanentRecurringOverload() {
        val category = category(1, 120) // 2 h/week
        val monthly = task(
            id = 1,
            categoryId = 1,
            minutes = 600,
            recurrence = RecurrenceType.MONTHLY,
            anchor = LocalDate.of(2026, 10, 5),
        )
        val outcome = PlanningEngine.calculateEarliestPeriod(
            tasks = listOf(monthly),
            categories = listOf(category),
            start = WeekRef(2026, 41),
            maxWeeks = 24,
        )
        assertFalse(outcome.found)
        assertNull(outcome.span)
        assertEquals(EarliestInfeasibleReason.NOT_ENOUGH_CAPACITY, outcome.reason)
        assertNotNull(outcome.analysis)
        assertTrue(outcome.analysis!!.categoryLoads.any { it.demandMinutes > it.capacityMinutes })
    }

    @Test
    fun earliestPeriod_infeasibleReasons_zeroCapacityNoTasksAndCompletedOnce() {
        val zero = PlanningEngine.calculateEarliestPeriod(
            tasks = listOf(task(1, 1, 60)),
            categories = listOf(category(1, 0)),
            start = WeekRef(2026, 10),
        )
        assertFalse(zero.found)
        assertEquals(EarliestInfeasibleReason.ZERO_CAPACITY, zero.reason)

        val noTasks = PlanningEngine.calculateEarliestPeriod(
            tasks = emptyList(),
            categories = listOf(category(1, 600)),
            start = WeekRef(2026, 10),
        )
        assertFalse(noTasks.found)
        assertEquals(EarliestInfeasibleReason.NO_TASKS, noTasks.reason)
        assertNull(noTasks.analysis)

        val completedOnce = PlanningEngine.calculateEarliestPeriod(
            tasks = listOf(task(1, 1, 60, isCompleted = true)),
            categories = listOf(category(1, 600)),
            start = WeekRef(2026, 10),
        )
        assertFalse(completedOnce.found)
        assertEquals(EarliestInfeasibleReason.NO_TASKS, completedOnce.reason)
    }

    @Test
    fun earliestPeriod_isFirstFeasiblePeriodForRecurringTask() {
        val category = category(1, 150) // 2.5 h/week, monthly task of 10 h eventually fits
        val monthly = task(
            id = 1,
            categoryId = 1,
            minutes = 600,
            recurrence = RecurrenceType.MONTHLY,
            anchor = LocalDate.of(2026, 10, 5),
        )
        val start = WeekRef(2026, 41)
        val outcome = PlanningEngine.calculateEarliestPeriod(
            tasks = listOf(monthly),
            categories = listOf(category),
            start = start,
            maxWeeks = PlanningEngine.DEFAULT_MAX_HORIZON_WEEKS,
        )
        assertTrue(outcome.found)
        val foundSpan = outcome.span!!
        assertTrue(foundSpan.weeks > 1)
        assertTrue(outcome.analysis!!.categoryLoads.all { it.demandMinutes <= it.capacityMinutes })

        // Prove minimality: every shorter period from the start is overloaded.
        for (length in 1 until foundSpan.weeks) {
            val shorter = WeekSpan(start, start.plusWeeks((length - 1).toLong()))
            val analysis = PlanningEngine.analyzePeriod(listOf(monthly), listOf(category), shorter)
            assertTrue(
                "Length $length should not be feasible",
                analysis.categoryLoads.any { it.demandMinutes > it.capacityMinutes },
            )
        }
    }

    @Test
    fun earliestPeriod_respectsAtMostTheGivenHorizon() {
        val category = category(1, 300)
        val outcome = PlanningEngine.calculateEarliestPeriod(
            tasks = listOf(task(1, 1, 600)),
            categories = listOf(category),
            start = WeekRef(2026, 10),
            maxWeeks = 1,
        )
        assertFalse(outcome.found)
        assertEquals(EarliestInfeasibleReason.NOT_ENOUGH_CAPACITY, outcome.reason)
        assertEquals(1, outcome.maxWeeks)
        assertEquals(1, outcome.analysis!!.span.weeks)
    }
}
