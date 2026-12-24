package de.zeitplaner.app.domain.planner

import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.model.TaskSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class RecurrenceCalculatorTest {

    private fun task(
        recurrence: RecurrenceType,
        anchor: LocalDate,
        nWeeks: Int = 2,
        weekdaysOnly: Boolean = false,
        weekendOnly: Boolean = false,
        allowedWeeks: List<Int> = emptyList(),
    ) = TaskSpec(
        id = 1L,
        name = "Test",
        categoryId = 1L,
        estimatedMinutes = 30,
        recurrence = recurrence,
        recurrenceNWeeks = nWeeks,
        weekdaysOnly = weekdaysOnly,
        weekendOnly = weekendOnly,
        allowedWeeks = allowedWeeks,
        anchorEpochDay = anchor.toEpochDay(),
    )

    @Test
    fun once_occursOnlyInsideRangeOnAnchorDate() {
        val t = task(RecurrenceType.ONCE, LocalDate.of(2026, 3, 10))
        assertEquals(1, RecurrenceCalculator.countOccurrences(t, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31)))
        assertEquals(
            listOf(LocalDate.of(2026, 3, 10)),
            RecurrenceCalculator.occurrencesInRange(t, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31)),
        )
        assertEquals(0, RecurrenceCalculator.countOccurrences(t, LocalDate.of(2026, 3, 11), LocalDate.of(2026, 3, 31)))
        assertNull(RecurrenceCalculator.nextOccurrenceAfter(t, LocalDate.of(2026, 3, 1)))
    }

    @Test
    fun once_ignoresWeekdayAndWeekFilters() {
        val t = task(
            recurrence = RecurrenceType.ONCE,
            anchor = LocalDate.of(2026, 3, 10),
            weekdaysOnly = true,
            allowedWeeks = listOf(50),
        )
        // ONCE is evaluated directly on the anchor date; filters apply to recurrences only.
        assertEquals(1, RecurrenceCalculator.countOccurrences(t, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31)))
    }

    @Test
    fun daily_startsAtAnchorAndCountsEveryDay() {
        val t = task(RecurrenceType.DAILY, LocalDate.of(2026, 3, 5))
        assertEquals(4, RecurrenceCalculator.countOccurrences(t, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 8)))
        assertEquals(0, RecurrenceCalculator.countOccurrences(t, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 4)))
    }

    @Test
    fun daily_weekdaysOnlyCountsTenWeekdaysInTwoWeeks() {
        val t = task(RecurrenceType.DAILY, LocalDate.of(2026, 3, 1), weekdaysOnly = true)
        val dates = RecurrenceCalculator.occurrencesInRange(t, LocalDate.of(2026, 3, 2), LocalDate.of(2026, 3, 15))
        assertEquals(10, dates.size)
        assertEquals(LocalDate.of(2026, 3, 2), dates.first())
        assertEquals(LocalDate.of(2026, 3, 13), dates.last())
    }

    @Test
    fun daily_weekendOnlyCountsWeekendDays() {
        val t = task(RecurrenceType.DAILY, LocalDate.of(2026, 3, 1), weekendOnly = true)
        val dates = RecurrenceCalculator.occurrencesInRange(t, LocalDate.of(2026, 3, 2), LocalDate.of(2026, 3, 15))
        assertEquals(
            listOf(
                LocalDate.of(2026, 3, 7),
                LocalDate.of(2026, 3, 8),
                LocalDate.of(2026, 3, 14),
                LocalDate.of(2026, 3, 15),
            ),
            dates,
        )
    }

    @Test
    fun daily_allowedWeeksFilterUsesIsoWeekNumbers() {
        val t = task(RecurrenceType.DAILY, LocalDate.of(2026, 3, 1), allowedWeeks = listOf(10))
        val dates = RecurrenceCalculator.occurrencesInRange(t, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31))
        assertEquals(7, dates.size)
        assertEquals(LocalDate.of(2026, 3, 2), dates.first())
        assertEquals(LocalDate.of(2026, 3, 8), dates.last())
    }

    @Test
    fun daily_allowedWeeksBeforeAnchorProduceNoOccurrences() {
        val t = task(RecurrenceType.DAILY, LocalDate.of(2026, 3, 20), allowedWeeks = listOf(10))
        assertEquals(0, RecurrenceCalculator.countOccurrences(t, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31)))
    }

    @Test
    fun weekly_countsFourOccurrencesInFourWeeks() {
        val t = task(RecurrenceType.WEEKLY, LocalDate.of(2026, 1, 5))
        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 5),
                LocalDate.of(2026, 1, 12),
                LocalDate.of(2026, 1, 19),
                LocalDate.of(2026, 1, 26),
            ),
            RecurrenceCalculator.occurrencesInRange(t, LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 31)),
        )
    }

    @Test
    fun weekly_weekendOnlyShiftsCandidatesToSaturdayAndFiltersRangeAfterShift() {
        val t = task(RecurrenceType.WEEKLY, LocalDate.of(2026, 1, 5), weekendOnly = true)
        val dates = RecurrenceCalculator.occurrencesInRange(t, LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 26))
        // Jan 26 (Monday) shifts to Jan 31, which is outside the range and therefore not counted.
        assertEquals(
            listOf(LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 17), LocalDate.of(2026, 1, 24)),
            dates,
        )
    }

    @Test
    fun weekly_weekdaysOnlyShiftsWeekendCandidateToMonday() {
        val t = task(RecurrenceType.WEEKLY, LocalDate.of(2026, 1, 10), weekdaysOnly = true) // Saturday
        val dates = RecurrenceCalculator.occurrencesInRange(t, LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 26))
        assertEquals(
            listOf(LocalDate.of(2026, 1, 12), LocalDate.of(2026, 1, 19), LocalDate.of(2026, 1, 26)),
            dates,
        )
    }

    @Test
    fun everyNWeeks_stepsByN() {
        val t = task(RecurrenceType.EVERY_N_WEEKS, LocalDate.of(2026, 1, 5), nWeeks = 2)
        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 5),
                LocalDate.of(2026, 1, 19),
                LocalDate.of(2026, 2, 2),
                LocalDate.of(2026, 2, 16),
            ),
            RecurrenceCalculator.occurrencesInRange(t, LocalDate.of(2026, 1, 5), LocalDate.of(2026, 2, 28)),
        )
    }

    @Test
    fun everyNWeeks_clampsNWeeksToAtLeastOne() {
        val t = task(RecurrenceType.EVERY_N_WEEKS, LocalDate.of(2026, 1, 5), nWeeks = 0)
        assertEquals(4, RecurrenceCalculator.countOccurrences(t, LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 31)))
    }

    @Test
    fun monthly_clampsDayOfMonthToMonthEnd() {
        val t = task(RecurrenceType.MONTHLY, LocalDate.of(2026, 1, 31))
        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 31),
                LocalDate.of(2026, 2, 28),
                LocalDate.of(2026, 3, 31),
                LocalDate.of(2026, 4, 30),
            ),
            RecurrenceCalculator.occurrencesInRange(t, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 4, 30)),
        )
    }

    @Test
    fun monthly_weekendOnlyShiftsToNextAllowedDay() {
        val t = task(RecurrenceType.MONTHLY, LocalDate.of(2026, 1, 31), weekendOnly = true)
        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 31), // Saturday
                LocalDate.of(2026, 2, 28), // Saturday
                LocalDate.of(2026, 4, 4),  // Mar 31 is Tuesday -> next Saturday, outside March range
            ),
            RecurrenceCalculator.occurrencesInRange(t, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 4, 30)),
        )
    }

    @Test
    fun quarterly_stepsByThreeMonths() {
        val t = task(RecurrenceType.QUARTERLY, LocalDate.of(2026, 1, 15))
        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 15),
                LocalDate.of(2026, 4, 15),
                LocalDate.of(2026, 7, 15),
                LocalDate.of(2026, 10, 15),
            ),
            RecurrenceCalculator.occurrencesInRange(t, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)),
        )
    }

    @Test
    fun yearly_clampsLeapDayToFebruary28InNonLeapYears() {
        val t = task(RecurrenceType.YEARLY, LocalDate.of(2024, 2, 29))
        assertEquals(
            listOf(LocalDate.of(2025, 2, 28), LocalDate.of(2026, 2, 28)),
            RecurrenceCalculator.occurrencesInRange(t, LocalDate.of(2025, 1, 1), LocalDate.of(2026, 12, 31)),
        )
    }

    @Test
    fun nextOccurrenceAfter_isStrictlyAfterDate() {
        val weekly = task(RecurrenceType.WEEKLY, LocalDate.of(2026, 1, 5))
        assertEquals(LocalDate.of(2026, 1, 12), RecurrenceCalculator.nextOccurrenceAfter(weekly, LocalDate.of(2026, 1, 5)))
        assertEquals(LocalDate.of(2026, 1, 12), RecurrenceCalculator.nextOccurrenceAfter(weekly, LocalDate.of(2026, 1, 6)))

        val weekdays = task(RecurrenceType.DAILY, LocalDate.of(2026, 3, 1), weekdaysOnly = true)
        assertEquals(LocalDate.of(2026, 3, 9), RecurrenceCalculator.nextOccurrenceAfter(weekdays, LocalDate.of(2026, 3, 6)))
    }

    @Test
    fun allowedWeeks_compareWeekNumbersAcrossYears() {
        // Anchor 2026-12-28 is Monday of ISO week 53/2026. Week number 1 occurs next in 2027.
        val weekly = task(RecurrenceType.WEEKLY, LocalDate.of(2026, 12, 28), allowedWeeks = listOf(1))
        assertEquals(
            listOf(LocalDate.of(2027, 1, 4)),
            RecurrenceCalculator.occurrencesInRange(weekly, LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 31)),
        )

        // Daily task restricted to week number 1: only Jan 4..10 2027 match, not weeks 2..4 of 2027 or week 53 of 2026.
        val daily = task(RecurrenceType.DAILY, LocalDate.of(2026, 12, 28), allowedWeeks = listOf(1))
        val dates = RecurrenceCalculator.occurrencesInRange(daily, LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 31))
        assertEquals(7, dates.size)
        assertEquals(LocalDate.of(2027, 1, 4), dates.first())
        assertEquals(LocalDate.of(2027, 1, 10), dates.last())
    }

    @Test
    fun shiftToAllowedDay_withBothFlags_weekendWins() {
        assertEquals(
            LocalDate.of(2026, 3, 7), // Wednesday -> Saturday
            RecurrenceCalculator.shiftToAllowedDay(LocalDate.of(2026, 3, 4), weekdaysOnly = true, weekendOnly = true),
        )
        assertEquals(
            LocalDate.of(2026, 3, 4),
            RecurrenceCalculator.shiftToAllowedDay(LocalDate.of(2026, 3, 4), weekdaysOnly = false, weekendOnly = false),
        )
    }
}
