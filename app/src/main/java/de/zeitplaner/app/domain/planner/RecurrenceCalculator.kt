package de.zeitplaner.app.domain.planner

import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.model.TaskSpec
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.min

/**
 * Pure recurrence calculation for planning and for scheduling the next reminder.
 *
 * Rules:
 * - ONCE: one anchor date.
 * - DAILY: every day starting at the anchor date, filtered by weekday/weekend and allowed KWs.
 * - WEEKLY / EVERY_N_WEEKS: anchor date + 7 days / + 7*N days. Weekly-or-longer occurrences are
 *   shifted forward to the next allowed weekday/weekend day (max. 6 days). The allowed-KW filter
 *   uses the shifted execution date.
 * - MONTHLY / QUARTERLY / YEARLY: same day-of-month as the anchor (clamped to month end) every
 *   1/3/12 months, then shifted forward to the next allowed weekday/weekend day.
 * - allowedWeeks is a list of ISO week numbers (1..53), compared across years.
 */
object RecurrenceCalculator {

    fun generateOccurrences(task: TaskSpec, rangeStart: LocalDate, rangeEnd: LocalDate): Sequence<LocalDate> {
        if (rangeEnd < rangeStart) return emptySequence()
        val anchor = LocalDate.ofEpochDay(task.anchorEpochDay)
        return when (task.recurrence) {
            RecurrenceType.ONCE -> {
                if (!anchor.isBefore(rangeStart) && !anchor.isAfter(rangeEnd)) sequenceOf(anchor) else emptySequence()
            }

            RecurrenceType.DAILY -> generateDaily(task, anchor, rangeStart, rangeEnd)
            RecurrenceType.WEEKLY -> generateStep(task, anchor, 7L, rangeStart, rangeEnd)
            RecurrenceType.EVERY_N_WEEKS -> generateStep(
                task,
                anchor,
                7L * task.recurrenceNWeeks.coerceAtLeast(1),
                rangeStart,
                rangeEnd,
            )

            RecurrenceType.MONTHLY -> generateMonths(task, anchor, 1, rangeStart, rangeEnd)
            RecurrenceType.QUARTERLY -> generateMonths(task, anchor, 3, rangeStart, rangeEnd)
            RecurrenceType.YEARLY -> generateMonths(task, anchor, 12, rangeStart, rangeEnd)
        }
    }

    fun occurrencesInRange(task: TaskSpec, rangeStart: LocalDate, rangeEnd: LocalDate): List<LocalDate> =
        generateOccurrences(task, rangeStart, rangeEnd).toList()

    fun countOccurrences(task: TaskSpec, rangeStart: LocalDate, rangeEnd: LocalDate): Int =
        generateOccurrences(task, rangeStart, rangeEnd).count()

    /** First recurring occurrence strictly after [afterDate], or null for ONCE / no occurrence within the horizon. */
    fun nextOccurrenceAfter(task: TaskSpec, afterDate: LocalDate, horizonDays: Long = 366L * 5): LocalDate? {
        if (task.recurrence == RecurrenceType.ONCE) return null
        val start = afterDate.plusDays(1)
        val end = afterDate.plusDays(horizonDays)
        return generateOccurrences(task, start, end).firstOrNull()
    }

    /** First occurrence in [rangeStart, rangeEnd] for any recurrence type. */
    fun firstOccurrenceInRange(task: TaskSpec, rangeStart: LocalDate, rangeEnd: LocalDate): LocalDate? =
        generateOccurrences(task, rangeStart, rangeEnd).firstOrNull()

    private fun generateDaily(
        task: TaskSpec,
        anchor: LocalDate,
        rangeStart: LocalDate,
        rangeEnd: LocalDate,
    ): Sequence<LocalDate> {
        val from = maxOf(anchor, rangeStart)
        if (from > rangeEnd) return emptySequence()
        return generateSequence(from) { it.plusDays(1) }
            .takeWhile { !it.isAfter(rangeEnd) }
            .filter { date -> matchesDayFilter(date, task.weekdaysOnly, task.weekendOnly) && matchesWeekFilter(date, task) }
    }

    private fun generateStep(
        task: TaskSpec,
        anchor: LocalDate,
        stepDays: Long,
        rangeStart: LocalDate,
        rangeEnd: LocalDate,
    ): Sequence<LocalDate> {
        val daysToStart = ChronoUnit.DAYS.between(anchor, rangeStart)
        // A candidate can be shifted up to 6 days forward, so start a few steps before the range.
        var k = if (daysToStart <= 6L) 0L else (daysToStart - 6L) / stepDays
        return generateSequence {
            val candidate = anchor.plusDays(k * stepDays)
            k += 1
            candidate
        }
            .takeWhile { !it.isAfter(rangeEnd) }
            .map { candidate -> shiftToAllowedDay(candidate, task.weekdaysOnly, task.weekendOnly) }
            .filter { adjusted ->
                !adjusted.isBefore(rangeStart) && !adjusted.isAfter(rangeEnd) && matchesWeekFilter(adjusted, task)
            }
    }

    private fun generateMonths(
        task: TaskSpec,
        anchor: LocalDate,
        monthStep: Long,
        rangeStart: LocalDate,
        rangeEnd: LocalDate,
    ): Sequence<LocalDate> {
        val monthsToStart = (rangeStart.year - anchor.year) * 12L + (rangeStart.monthValue - anchor.monthValue)
        // One extra step back because a candidate in the previous month can be shifted into range.
        var k = if (monthsToStart <= 1L) 0L else (monthsToStart - 1L) / monthStep
        val anchorMonth = YearMonth.from(anchor)
        return generateSequence {
            val month = anchorMonth.plusMonths(k * monthStep)
            k += 1
            month.atDay(min(anchor.dayOfMonth, month.lengthOfMonth()))
        }
            .takeWhile { !it.isAfter(rangeEnd) }
            .map { candidate -> shiftToAllowedDay(candidate, task.weekdaysOnly, task.weekendOnly) }
            .filter { adjusted ->
                !adjusted.isBefore(rangeStart) && !adjusted.isAfter(rangeEnd) && matchesWeekFilter(adjusted, task)
            }
    }

    private fun matchesWeekFilter(date: LocalDate, task: TaskSpec): Boolean {
        if (task.allowedWeeks.isEmpty()) return true
        return IsoWeeks.weekRef(date).week in task.allowedWeeks
    }

    private fun matchesDayFilter(date: LocalDate, weekdaysOnly: Boolean, weekendOnly: Boolean): Boolean {
        if (weekdayConstraintActive(weekdaysOnly, weekendOnly)) {
            return if (weekendOnly) isWeekend(date) else !isWeekend(date)
        }
        return true
    }

    private fun weekdayConstraintActive(weekdaysOnly: Boolean, weekendOnly: Boolean): Boolean =
        weekdaysOnly || weekendOnly

    /** Shifts to the next allowed day. If both flags are set, weekendOnly wins (UI prevents that state). */
    fun shiftToAllowedDay(date: LocalDate, weekdaysOnly: Boolean, weekendOnly: Boolean): LocalDate {
        if (!weekdayConstraintActive(weekdaysOnly, weekendOnly)) return date
        return if (weekendOnly) {
            date.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY))
        } else {
            date.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY))
        }
    }

    private fun isWeekend(date: LocalDate): Boolean =
        date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
}
