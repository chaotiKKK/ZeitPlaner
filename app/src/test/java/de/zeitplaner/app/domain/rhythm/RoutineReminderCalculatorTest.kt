package de.zeitplaner.app.domain.rhythm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class RoutineReminderCalculatorTest {

    private val zone = ZoneId.of("Europe/Berlin")

    private fun date(year: Int, month: Int, day: Int): LocalDate = LocalDate.of(year, month, day)

    // Monday 2026-12-21 00:00 local time.
    private fun millis(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun maskOf(vararg days: DayOfWeek): Int =
        days.fold(0) { acc, day -> acc or RhythmCalculator.dayBit(day) }

    @Test
    fun triggerForDay_subtractsLeadMinutesFromStart() {
        val monday = date(2026, 12, 21)
        assertEquals(
            millis(2026, 12, 21, 7, 45),
            RoutineReminderCalculator.triggerForDay(monday, 8 * 60, 15, zone),
        )
        assertEquals(
            millis(2026, 12, 21, 8, 0),
            RoutineReminderCalculator.triggerForDay(monday, 8 * 60, 0, zone),
        )
    }

    @Test
    fun triggerForDay_leadCanCrossIntoPreviousDay() {
        val monday = date(2026, 12, 21)
        // Monday 01:00 with 4 hours lead -> Sunday 21:00.
        assertEquals(
            millis(2026, 12, 20, 21, 0),
            RoutineReminderCalculator.triggerForDay(monday, 60, 240, zone),
        )
    }

    @Test
    fun triggerForDay_leadIsClampedToValidRange() {
        val monday = date(2026, 12, 21)
        assertEquals(
            RoutineReminderCalculator.triggerForDay(monday, 8 * 60, 0, zone),
            RoutineReminderCalculator.triggerForDay(monday, 8 * 60, -30, zone),
        )
        assertEquals(
            RoutineReminderCalculator.triggerForDay(monday, 8 * 60, 240, zone),
            RoutineReminderCalculator.triggerForDay(monday, 8 * 60, 999, zone),
        )
    }

    @Test
    fun nextAfter_picksTodayWhenTriggerIsStillAhead() {
        val weekdays = maskOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        val result = RoutineReminderCalculator.nextAfter(
            daysMask = weekdays,
            startMinute = 8 * 60,
            leadMinutes = 15,
            nowMillis = millis(2026, 12, 21, 6, 0),
            zone = zone,
        )
        assertEquals(date(2026, 12, 21).toEpochDay(), result?.epochDay)
        assertEquals(millis(2026, 12, 21, 7, 45), result?.triggerAt)
    }

    @Test
    fun nextAfter_skipsWhenTriggerEqualsNow() {
        val weekdays = maskOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        val result = RoutineReminderCalculator.nextAfter(
            daysMask = weekdays,
            startMinute = 8 * 60,
            leadMinutes = 15,
            nowMillis = millis(2026, 12, 21, 7, 45),
            zone = zone,
        )
        assertEquals(date(2026, 12, 23).toEpochDay(), result?.epochDay)
        assertEquals(millis(2026, 12, 23, 7, 45), result?.triggerAt)
    }

    @Test
    fun nextAfter_findsNextWeekdayAcrossWeekend() {
        val weekdays = maskOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)
        val result = RoutineReminderCalculator.nextAfter(
            daysMask = weekdays,
            startMinute = 7 * 60,
            leadMinutes = 0,
            nowMillis = millis(2026, 12, 25, 8, 0), // Friday after trigger
            zone = zone,
        )
        assertEquals(date(2026, 12, 28).toEpochDay(), result?.epochDay)
        assertEquals(millis(2026, 12, 28, 7, 0), result?.triggerAt)
    }

    @Test
    fun nextAfter_leadFromPreviousDayFindsNextOccurrence() {
        // Sunday 20:00, Monday 01:00 routine with 240 min lead -> trigger Sunday 21:00.
        val mondays = maskOf(DayOfWeek.MONDAY)
        val result = RoutineReminderCalculator.nextAfter(
            daysMask = mondays,
            startMinute = 60,
            leadMinutes = 240,
            nowMillis = millis(2026, 12, 20, 20, 0),
            zone = zone,
        )
        assertEquals(date(2026, 12, 21).toEpochDay(), result?.epochDay)
        assertEquals(millis(2026, 12, 20, 21, 0), result?.triggerAt)

        val afterTrigger = RoutineReminderCalculator.nextAfter(
            daysMask = mondays,
            startMinute = 60,
            leadMinutes = 240,
            nowMillis = millis(2026, 12, 20, 21, 0),
            zone = zone,
        )
        assertEquals(date(2026, 12, 28).toEpochDay(), afterTrigger?.epochDay)
        assertEquals(millis(2026, 12, 27, 21, 0), afterTrigger?.triggerAt)
    }

    @Test
    fun nextAfter_afterCompletedDayStartsStrictlyAfterThatDay() {
        // Daily routine, user completed Monday at 07:50 after the 07:45 reminder.
        val daily = RhythmCalculator.ALL_DAYS_MASK
        val result = RoutineReminderCalculator.nextAfter(
            daysMask = daily,
            startMinute = 8 * 60,
            leadMinutes = 15,
            nowMillis = millis(2026, 12, 21, 7, 50),
            zone = zone,
            afterEpochDayExclusive = date(2026, 12, 21).toEpochDay(),
        )
        assertEquals(date(2026, 12, 22).toEpochDay(), result?.epochDay)
        assertEquals(millis(2026, 12, 22, 7, 45), result?.triggerAt)
    }

    @Test
    fun nextAfter_afterCompletedDaySkipsDaysWhoseTriggerAlreadyPassed() {
        // Completed a snoozed Sunday reminder on Monday 09:00; Monday trigger 07:45 already passed.
        val daily = RhythmCalculator.ALL_DAYS_MASK
        val result = RoutineReminderCalculator.nextAfter(
            daysMask = daily,
            startMinute = 8 * 60,
            leadMinutes = 15,
            nowMillis = millis(2026, 12, 21, 9, 0),
            zone = zone,
            afterEpochDayExclusive = date(2026, 12, 20).toEpochDay(),
        )
        assertEquals(date(2026, 12, 22).toEpochDay(), result?.epochDay)
        assertEquals(millis(2026, 12, 22, 7, 45), result?.triggerAt)
    }

    @Test
    fun nextAfter_zeroMaskReturnsNull() {
        assertNull(
            RoutineReminderCalculator.nextAfter(
                daysMask = 0,
                startMinute = 8 * 60,
                leadMinutes = 0,
                nowMillis = millis(2026, 12, 21, 6, 0),
                zone = zone,
            ),
        )
    }

    @Test
    fun missedGraceAndEarlyToleranceUseExactBoundaries() {
        val now = millis(2026, 12, 21, 12, 0)
        val grace = RoutineReminderCalculator.MISSED_GRACE_MILLIS
        assertFalse(RoutineReminderCalculator.isMissedBeyondGrace(now - grace, now))
        assertTrue(RoutineReminderCalculator.isMissedBeyondGrace(now - grace - 1, now))
        assertFalse(RoutineReminderCalculator.isEarly(now + RoutineReminderCalculator.EARLY_TOLERANCE_MILLIS, now))
        assertTrue(RoutineReminderCalculator.isEarly(now + RoutineReminderCalculator.EARLY_TOLERANCE_MILLIS + 1, now))
    }

    @Test
    fun leadOptionsMatchSupportedRangeAndAreNormalized() {
        assertEquals(listOf(0, 5, 10, 15, 30, 60, 120, 240), RoutineReminderCalculator.LEAD_OPTIONS)
        assertTrue(RoutineReminderCalculator.LEAD_OPTIONS.all { it in 0..240 })
        assertEquals(0, RoutineReminderCalculator.normalizeLead(-5))
        assertEquals(240, RoutineReminderCalculator.normalizeLead(500))
        assertEquals(15, RoutineReminderCalculator.normalizeLead(15))
        // Arbitrary voice values snap to the documented dropdown options.
        assertEquals(5, RoutineReminderCalculator.normalizeLead(7))
        assertEquals(10, RoutineReminderCalculator.normalizeLead(8))
        assertEquals(120, RoutineReminderCalculator.normalizeLead(180))
        assertTrue(RoutineReminderCalculator.LEAD_OPTIONS.all { RoutineReminderCalculator.normalizeLead(it) == it })
    }
}
