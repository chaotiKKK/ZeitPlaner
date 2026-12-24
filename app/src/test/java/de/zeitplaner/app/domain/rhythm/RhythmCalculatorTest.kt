package de.zeitplaner.app.domain.rhythm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class RhythmCalculatorTest {

    private fun day(year: Int, month: Int, day: Int): LocalDate = LocalDate.of(year, month, day)

    @Test
    fun dayBitsMapMondayToBitZeroAndSundayToBitSix() {
        assertEquals(1 shl 0, RhythmCalculator.dayBit(DayOfWeek.MONDAY))
        assertEquals(1 shl 4, RhythmCalculator.dayBit(DayOfWeek.FRIDAY))
        assertEquals(1 shl 6, RhythmCalculator.dayBit(DayOfWeek.SUNDAY))
        assertEquals(0x7F, RhythmCalculator.ALL_DAYS_MASK)
        assertEquals(0x1F, RhythmCalculator.WEEKDAYS_MASK)
        assertEquals(0x60, RhythmCalculator.WEEKEND_MASK)
    }

    @Test
    fun isScheduledRespectsMaskAndIgnoresUnknownBits() {
        // 2026-12-21 is a Monday, 2026-12-27 a Sunday.
        val monday = day(2026, 12, 21)
        val saturday = day(2026, 12, 26)
        val sunday = day(2026, 12, 27)

        assertTrue(RhythmCalculator.isScheduled(RhythmCalculator.ALL_DAYS_MASK, monday))
        assertTrue(RhythmCalculator.isScheduled(RhythmCalculator.WEEKDAYS_MASK, monday))
        assertFalse(RhythmCalculator.isScheduled(RhythmCalculator.WEEKDAYS_MASK, saturday))
        assertTrue(RhythmCalculator.isScheduled(RhythmCalculator.WEEKEND_MASK, sunday))
        assertFalse(RhythmCalculator.isScheduled(RhythmCalculator.WEEKEND_MASK, monday))
        assertFalse(RhythmCalculator.isScheduled(0, monday))
        // Unknown higher bits are ignored, valid bits still apply.
        assertTrue(RhythmCalculator.isScheduled(-1, monday))
    }

    @Test
    fun weekStartIsAlwaysMonday() {
        val monday = day(2026, 12, 21)
        assertEquals(monday, RhythmCalculator.weekStart(monday))
        assertEquals(monday, RhythmCalculator.weekStart(day(2026, 12, 24)))
        assertEquals(monday, RhythmCalculator.weekStart(day(2026, 12, 27)))
        assertEquals(day(2026, 12, 28), RhythmCalculator.weekStart(day(2026, 12, 28)))
    }

    @Test
    fun latestScheduledFindsPreviousScheduledDayWithinAWeek() {
        val wednesday = day(2026, 12, 23)
        assertEquals(wednesday, RhythmCalculator.latestScheduledOnOrBefore(RhythmCalculator.WEEKDAYS_MASK, wednesday))
        val sunday = day(2026, 12, 27)
        assertEquals(day(2026, 12, 25), RhythmCalculator.latestScheduledOnOrBefore(RhythmCalculator.WEEKDAYS_MASK, sunday))
        assertNull(RhythmCalculator.latestScheduledOnOrBefore(0, sunday))
    }

    @Test
    fun dailyStreakCountsConsecutiveCompletedDays() {
        val today = day(2026, 12, 24)
        val done = setOf(
            today.minusDays(1).toEpochDay(),
            today.minusDays(2).toEpochDay(),
            today.minusDays(3).toEpochDay(),
        )
        assertEquals(3, RhythmCalculator.currentStreak(RhythmCalculator.ALL_DAYS_MASK, done, today))
    }

    @Test
    fun openTodayIsSkippedSoStreakDoesNotBreakYet() {
        val today = day(2026, 12, 24)
        val done = setOf(today.minusDays(1).toEpochDay(), today.minusDays(2).toEpochDay())
        assertEquals(2, RhythmCalculator.currentStreak(RhythmCalculator.ALL_DAYS_MASK, done, today))
        assertEquals(
            3,
            RhythmCalculator.currentStreak(RhythmCalculator.ALL_DAYS_MASK, done + today.toEpochDay(), today),
        )
    }

    @Test
    fun missedScheduledDayResetsStreakToZero() {
        val today = day(2026, 12, 24)
        val done = setOf(today.minusDays(2).toEpochDay(), today.minusDays(3).toEpochDay())
        assertEquals(0, RhythmCalculator.currentStreak(RhythmCalculator.ALL_DAYS_MASK, done, today))
    }

    @Test
    fun weekdayRoutineIgnoresWeekendAndCountsOnlyScheduledDays() {
        // Today is Sunday 2026-12-27. Scheduled days are Monday-Friday.
        val sunday = day(2026, 12, 27)
        val done = setOf(
            day(2026, 12, 25).toEpochDay(), // Friday
            day(2026, 12, 24).toEpochDay(), // Thursday
            day(2026, 12, 23).toEpochDay(), // Wednesday
        )
        assertEquals(3, RhythmCalculator.currentStreak(RhythmCalculator.WEEKDAYS_MASK, done, sunday))
    }

    @Test
    fun weekdayRoutineCanCompleteTodayAfterOfficeHours() {
        // Thursday 2026-12-24, not yet checked in: Wed, Tue, Mon and the Friday before form 4 days.
        val thursday = day(2026, 12, 24)
        val done = setOf(
            day(2026, 12, 23).toEpochDay(),
            day(2026, 12, 22).toEpochDay(),
            day(2026, 12, 21).toEpochDay(),
            day(2026, 12, 18).toEpochDay(), // Friday before the weekend
        )
        assertEquals(4, RhythmCalculator.currentStreak(RhythmCalculator.WEEKDAYS_MASK, done, thursday))
        assertEquals(
            5,
            RhythmCalculator.currentStreak(RhythmCalculator.WEEKDAYS_MASK, done + thursday.toEpochDay(), thursday),
        )
    }

    @Test
    fun weekendRoutineOnlyCountsWeekendDays() {
        val sunday = day(2026, 12, 27)
        val done = setOf(
            day(2026, 12, 26).toEpochDay(), // Saturday
            day(2026, 12, 20).toEpochDay(), // previous Sunday
            day(2026, 12, 19).toEpochDay(), // previous Saturday
        )
        // Saturday checked, Sunday still open: streak counts Sat + previous Sun + previous Sat = 3.
        assertEquals(3, RhythmCalculator.currentStreak(RhythmCalculator.WEEKEND_MASK, done, sunday))
    }

    @Test
    fun unscheduledDayDoesNotCreateOrBreakStreak() {
        // Monday/Wednesday/Friday routine. Today is Thursday 2026-12-24 (unscheduled).
        val thursday = day(2026, 12, 24)
        val done = setOf(
            day(2026, 12, 23).toEpochDay(), // Wednesday
            day(2026, 12, 21).toEpochDay(), // Monday
            day(2026, 12, 18).toEpochDay(), // Friday
        )
        val mwf = RhythmCalculator.dayBit(DayOfWeek.MONDAY) or
            RhythmCalculator.dayBit(DayOfWeek.WEDNESDAY) or
            RhythmCalculator.dayBit(DayOfWeek.FRIDAY)
        assertEquals(3, RhythmCalculator.currentStreak(mwf, done, thursday))
        // Missing Wednesday breaks the chain even when Monday and Friday are done.
        val missingWednesday = setOf(day(2026, 12, 21).toEpochDay(), day(2026, 12, 18).toEpochDay())
        assertEquals(0, RhythmCalculator.currentStreak(mwf, missingWednesday, thursday))
    }

    @Test
    fun zeroMaskAndEmptyCheckinsGiveZeroStreak() {
        val today = day(2026, 12, 24)
        assertEquals(0, RhythmCalculator.currentStreak(0, setOf(today.toEpochDay()), today))
        assertEquals(0, RhythmCalculator.currentStreak(RhythmCalculator.ALL_DAYS_MASK, emptySet(), today))
    }

    @Test
    fun summarizeCountsScheduledDaysAndCompletedCheckinsForWeek() {
        val weekStart = day(2026, 12, 21)
        val weekEnd = weekStart.plusDays(6)
        val done = setOf(
            day(2026, 12, 21).toEpochDay(),
            day(2026, 12, 23).toEpochDay(),
            day(2026, 12, 24).toEpochDay(), // Thursday is not scheduled for Mon/Wed/Fri
        )
        val mondayWednesdayFriday = RhythmCalculator.dayBit(DayOfWeek.MONDAY) or
            RhythmCalculator.dayBit(DayOfWeek.WEDNESDAY) or
            RhythmCalculator.dayBit(DayOfWeek.FRIDAY)
        val summary = RhythmCalculator.summarize(mondayWednesdayFriday, done, weekStart, weekEnd)
        assertEquals(3, summary.scheduled)
        assertEquals(2, summary.completed)
        assertEquals(2.0 / 3.0, summary.rate, 1e-9)

        val weekdays = RhythmCalculator.summarize(RhythmCalculator.WEEKDAYS_MASK, done, weekStart, weekEnd)
        assertEquals(5, weekdays.scheduled)
        assertEquals(3, weekdays.completed)
        assertEquals(0.6, weekdays.rate, 1e-9)
    }

    @Test
    fun summarizeHandlesEmptySpanAndZeroScheduledDays() {
        val start = day(2026, 12, 21)
        val summary = RhythmCalculator.summarize(RhythmCalculator.ALL_DAYS_MASK, emptySet(), start, start.minusDays(1))
        assertEquals(0, summary.scheduled)
        assertEquals(0, summary.completed)
        assertEquals(0.0, summary.rate, 1e-9)

        val weekendInWeekdays = RhythmCalculator.summarize(RhythmCalculator.WEEKEND_MASK, emptySet(), start, start.plusDays(4))
        assertEquals(0, weekendInWeekdays.scheduled)
        assertEquals(0.0, weekendInWeekdays.rate, 1e-9)
    }

    @Test
    fun scheduledDatesListsOnlyMatchingDaysInOrder() {
        val start = day(2026, 12, 21)
        val end = day(2026, 12, 27)
        val weekdays = RhythmCalculator.scheduledDates(RhythmCalculator.WEEKDAYS_MASK, start, end)
        assertEquals(5, weekdays.size)
        assertEquals(day(2026, 12, 21), weekdays.first())
        assertEquals(day(2026, 12, 25), weekdays.last())
        val weekend = RhythmCalculator.scheduledDates(RhythmCalculator.WEEKEND_MASK, start, end)
        assertEquals(listOf(day(2026, 12, 26), day(2026, 12, 27)), weekend)
        assertTrue(RhythmCalculator.scheduledDates(0, start, end).isEmpty())
    }

    @Test
    fun futureCheckinsAreIgnoredInCurrentStreak() {
        val today = day(2026, 12, 24)
        val done = setOf(
            today.plusDays(1).toEpochDay(),
            today.minusDays(1).toEpochDay(),
        )
        assertEquals(1, RhythmCalculator.currentStreak(RhythmCalculator.ALL_DAYS_MASK, done, today))
    }
}
