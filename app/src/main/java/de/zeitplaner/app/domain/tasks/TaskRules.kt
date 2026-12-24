package de.zeitplaner.app.domain.tasks

import de.zeitplaner.app.domain.model.RecurrenceType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Pure rules shared by the task list, task editor and the daily overview. */
object TaskRules {
    fun isOnceDone(isCompleted: Boolean, recurrence: RecurrenceType): Boolean =
        recurrence == RecurrenceType.ONCE && isCompleted

    fun isDueToday(
        reminderAt: Long?,
        isReminderActive: Boolean,
        isOnceDone: Boolean,
        dayStartMillis: Long,
        dayEndMillis: Long,
    ): Boolean {
        if (isOnceDone) return false
        if (isReminderActive) return true
        val reminder = reminderAt ?: return false
        return reminder >= dayStartMillis && reminder < dayEndMillis
    }

    /**
     * A reminder from a day before today. Today's elapsed reminder times still count as due today,
     * and an already active alert counts as due now instead of overdue.
     */
    fun isOverdue(
        reminderAt: Long?,
        isOnceDone: Boolean,
        dayStartMillis: Long,
        isReminderActive: Boolean = false,
    ): Boolean = !isOnceDone && !isReminderActive && reminderAt != null && reminderAt < dayStartMillis

    /** Appends the copy suffix once and keeps the result within the task name limit. */
    fun duplicateName(name: String, maxLength: Int = 140, suffix: String = " (Kopie)"): String {
        val clean = name.trim()
        if (clean.endsWith(suffix)) return clean.take(maxLength)
        val maxBase = (maxLength - suffix.length).coerceAtLeast(1)
        return clean.take(maxBase).trimEnd() + suffix
    }

    /**
     * Returns a reminder day/time for a duplicated task that is strictly after [now] in local time.
     * A future value is kept; a past or current value moves to the next quarter-hour slot
     * (rolling over to 00:00 of the next day at midnight).
     */
    fun futureReminderSlot(
        now: LocalDateTime,
        dateEpochDay: Long,
        minuteOfDay: Int,
    ): Pair<Long, Int> {
        val normalizedMinute = minuteOfDay.coerceIn(0, 1439)
        val candidate = LocalDateTime.of(
            LocalDate.ofEpochDay(dateEpochDay),
            LocalTime.of(normalizedMinute / 60, normalizedMinute % 60),
        )
        if (candidate.isAfter(now)) return dateEpochDay to normalizedMinute
        val nextSlot = ((now.hour * 60 + now.minute) / 15 + 1) * 15
        return if (nextSlot >= 24 * 60) {
            now.toLocalDate().plusDays(1).toEpochDay() to 0
        } else {
            now.toLocalDate().toEpochDay() to nextSlot
        }
    }
}
