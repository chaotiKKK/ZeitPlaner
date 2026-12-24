package de.zeitplaner.app.domain.rhythm

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Pure helpers for freely definable everyday routines.
 *
 * Days are stored as a bit mask: bit 0 = Monday, bit 1 = Tuesday ... bit 6 = Sunday.
 * Check-ins are stored as epoch days, so streaks and weekly rates can be computed without
 * any Android dependency.
 */
object RhythmCalculator {
    const val ALL_DAYS_MASK: Int = 0x7F
    const val WEEKDAYS_MASK: Int = 0x1F
    const val WEEKEND_MASK: Int = 0x60

    data class CompletionSummary(val scheduled: Int, val completed: Int) {
        val rate: Double get() = if (scheduled == 0) 0.0 else completed.toDouble() / scheduled.toDouble()
    }

    fun normalizeMask(daysMask: Int): Int = daysMask and ALL_DAYS_MASK

    fun dayBit(day: DayOfWeek): Int = 1 shl (day.value - 1)

    fun isScheduled(daysMask: Int, date: LocalDate): Boolean {
        val mask = normalizeMask(daysMask)
        return mask != 0 && (mask and dayBit(date.dayOfWeek)) != 0
    }

    fun weekStart(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** Latest scheduled date on or before [fromInclusive], or null if the mask has no days. */
    fun latestScheduledOnOrBefore(daysMask: Int, fromInclusive: LocalDate): LocalDate? {
        val mask = normalizeMask(daysMask)
        if (mask == 0) return null
        var cursor = fromInclusive
        repeat(7) {
            if (isScheduled(mask, cursor)) return cursor
            cursor = cursor.minusDays(1)
        }
        return null
    }

    /**
     * Consecutive scheduled days completed up to [referenceDate].
     *
     * If [referenceDate] itself is scheduled but still open, it is skipped for now so the streak
     * does not break before the day is over. A missed scheduled day in the past resets it to 0.
     * Future check-ins are ignored.
     */
    fun currentStreak(
        daysMask: Int,
        completedEpochDays: Set<Long>,
        referenceDate: LocalDate,
    ): Int {
        val mask = normalizeMask(daysMask)
        if (mask == 0) return 0
        val latest = latestScheduledOnOrBefore(mask, referenceDate) ?: return 0
        var cursor: LocalDate? = if (latest == referenceDate && latest.toEpochDay() !in completedEpochDays) {
            latestScheduledOnOrBefore(mask, latest.minusDays(1))
        } else {
            latest
        }
        var streak = 0
        while (cursor != null && cursor.toEpochDay() in completedEpochDays) {
            streak++
            cursor = latestScheduledOnOrBefore(mask, cursor.minusDays(1))
        }
        return streak
    }

    /** Counts scheduled days and completed check-ins inside the inclusive date span. */
    fun summarize(
        daysMask: Int,
        completedEpochDays: Set<Long>,
        startInclusive: LocalDate,
        endInclusive: LocalDate,
    ): CompletionSummary {
        if (endInclusive.isBefore(startInclusive)) return CompletionSummary(0, 0)
        val dates = scheduledDates(daysMask, startInclusive, endInclusive)
        val completed = dates.count { it.toEpochDay() in completedEpochDays }
        return CompletionSummary(scheduled = dates.size, completed = completed)
    }

    fun scheduledDates(
        daysMask: Int,
        startInclusive: LocalDate,
        endInclusive: LocalDate,
    ): List<LocalDate> {
        val mask = normalizeMask(daysMask)
        if (mask == 0 || endInclusive.isBefore(startInclusive)) return emptyList()
        val result = ArrayList<LocalDate>()
        var cursor = startInclusive
        while (!cursor.isAfter(endInclusive)) {
            if (isScheduled(mask, cursor)) result += cursor
            cursor = cursor.plusDays(1)
        }
        return result
    }
}
