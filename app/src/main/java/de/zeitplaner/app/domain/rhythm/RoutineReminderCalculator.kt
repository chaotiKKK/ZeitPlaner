package de.zeitplaner.app.domain.rhythm

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A scheduled routine reminder: [epochDay] is the scheduled routine day, [triggerAt] epoch millis. */
data class ScheduledRoutineReminder(
    val epochDay: Long,
    val triggerAt: Long,
)

/**
 * Pure timing rules for optional routine reminders.
 *
 * - The trigger for a scheduled day is `start time - lead minutes`. A lead can move the trigger
 *   to the previous calendar day (for example 01:00 with 240 minutes lead).
 * - The next reminder is the first scheduled date (optionally strictly after a completed day)
 *   whose trigger lies strictly after "now".
 * - Reminders overdue by more than [MISSED_GRACE_MILLIS] are considered missed and skipped.
 */
object RoutineReminderCalculator {
    const val MIN_LEAD_MINUTES = 0
    const val MAX_LEAD_MINUTES = 240
    const val EARLY_TOLERANCE_MILLIS = 5_000L
    const val MISSED_GRACE_MINUTES = 240L
    const val MISSED_GRACE_MILLIS = MISSED_GRACE_MINUTES * 60_000L

    val LEAD_OPTIONS: List<Int> = listOf(0, 5, 10, 15, 30, 60, 120, 240)

    /**
     * Clamps to 0–240 and snaps to the nearest supported lead option so stored values always
     * match the editor dropdown and the documented formula.
     */
    fun normalizeLead(leadMinutes: Int): Int {
        val clamped = leadMinutes.coerceIn(MIN_LEAD_MINUTES, MAX_LEAD_MINUTES)
        return LEAD_OPTIONS.minByOrNull { kotlin.math.abs(it - clamped) } ?: 0
    }

    /** Trigger timestamp for a routine scheduled on [date] (inclusive of lead time before start). */
    fun triggerForDay(date: LocalDate, startMinute: Int, leadMinutes: Int, zone: ZoneId): Long {
        val minute = startMinute.coerceIn(0, 1439)
        return date.atTime(minute / 60, minute % 60)
            .atZone(zone)
            .minusMinutes(normalizeLead(leadMinutes).toLong())
            .toInstant()
            .toEpochMilli()
    }

    fun triggerForEpochDay(epochDay: Long, startMinute: Int, leadMinutes: Int, zone: ZoneId): Long =
        triggerForDay(LocalDate.ofEpochDay(epochDay), startMinute, leadMinutes, zone)

    /**
     * Earliest scheduled date whose trigger is strictly after [nowMillis].
     *
     * @param afterEpochDayExclusive when given, only scheduled days strictly after this day are
     *   candidates (used after completing a routine on [epochDay]).
     */
    fun nextAfter(
        daysMask: Int,
        startMinute: Int,
        leadMinutes: Int,
        nowMillis: Long,
        zone: ZoneId,
        afterEpochDayExclusive: Long? = null,
    ): ScheduledRoutineReminder? {
        val mask = RhythmCalculator.normalizeMask(daysMask)
        if (mask == 0) return null
        val lead = normalizeLead(leadMinutes)
        val todayEpoch = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate().toEpochDay()
        // A lead of up to 240 minutes can move the trigger to the day before the routine day.
        val earliestEpoch = maxOf(
            todayEpoch - 1L,
            afterEpochDayExclusive?.plus(1L) ?: Long.MIN_VALUE,
        )
        for (offset in 0L until 370L) {
            val epochDay = earliestEpoch + offset
            if (afterEpochDayExclusive != null && epochDay <= afterEpochDayExclusive) continue
            val date = LocalDate.ofEpochDay(epochDay)
            if (!RhythmCalculator.isScheduled(mask, date)) continue
            val trigger = triggerForDay(date, startMinute, lead, zone)
            if (trigger > nowMillis) {
                return ScheduledRoutineReminder(epochDay, trigger)
            }
        }
        return null
    }

    fun isEarly(triggerAt: Long, nowMillis: Long): Boolean =
        triggerAt > nowMillis + EARLY_TOLERANCE_MILLIS

    fun isMissedBeyondGrace(triggerAt: Long, nowMillis: Long): Boolean =
        nowMillis - triggerAt > MISSED_GRACE_MILLIS
}
