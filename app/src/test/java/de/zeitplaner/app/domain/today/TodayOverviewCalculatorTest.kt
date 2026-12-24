package de.zeitplaner.app.domain.today

import de.zeitplaner.app.domain.model.DocumentStatus
import de.zeitplaner.app.domain.model.Priority
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.rhythm.RhythmCalculator
import de.zeitplaner.app.domain.tasks.TaskRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class TodayOverviewCalculatorTest {

    private val zone = ZoneId.of("Europe/Berlin")
    // Thursday, 2026-12-24 10:00 local time.
    private val now = LocalDateTime.of(2026, 12, 24, 10, 0).atZone(zone).toInstant().toEpochMilli()
    private val todayEpoch = LocalDate.of(2026, 12, 24).toEpochDay()
    private val todayMask = RhythmCalculator.dayBit(DayOfWeek.THURSDAY)

    private fun millis(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun task(
        id: Long,
        name: String,
        reminderAt: Long? = null,
        active: Boolean = false,
        completed: Boolean = false,
        recurrence: RecurrenceType = RecurrenceType.ONCE,
        priority: Priority = Priority.MEDIUM,
    ) = TodayTaskInput(
        id = id,
        name = name,
        recurrence = recurrence,
        priority = priority,
        isCompleted = completed,
        isReminderActive = active,
        reminderAt = reminderAt,
    )

    private fun routine(
        id: Long,
        name: String,
        startMinute: Int,
        mask: Int = todayMask,
    ) = TodayRoutineInput(
        id = id,
        name = name,
        daysMask = mask,
        startMinute = startMinute,
        durationMinutes = 15,
    )

    @Test
    fun tasks_countDueTodayAndOverdue_andIgnoreCompletedOnce() {
        val overview = TodayOverviewCalculator.calculate(
            nowMillis = now,
            zone = zone,
            tasks = listOf(
                task(1, "Aktiv", active = true, priority = Priority.CRITICAL),
                task(2, "Heute Abend", reminderAt = millis(24, 18)),
                task(3, "Gestern", reminderAt = millis(23, 18)),
                task(4, "Vorgestern", reminderAt = millis(22, 8)),
                task(5, "Erledigt", reminderAt = millis(23, 9), completed = true),
                task(6, "Morgen", reminderAt = millis(25, 8)),
                task(7, "Ohne Erinnerung"),
            ),
            routines = emptyList(),
            checkedRoutineIdsToday = emptySet(),
            documents = emptyList(),
            maxTaskItems = 10,
        )

        assertEquals(todayEpoch, overview.dateEpochDay)
        assertEquals(2, overview.dueTaskCount)
        assertEquals(2, overview.overdueTaskCount)
        assertEquals(4, overview.agendaTaskCount)
        // Active first, then oldest overdue, then earliest due today.
        assertEquals(listOf(1L, 4L, 3L, 2L), overview.agendaTasks.map { it.id })
        assertTrue(overview.agendaTasks[0].isReminderActive)
        assertTrue(overview.agendaTasks[1].overdue)
        assertTrue(overview.agendaTasks[2].overdue)
        assertFalse(overview.agendaTasks[3].overdue)
    }

    @Test
    fun tasks_agendaIsLimitedWithoutChangingCounts() {
        val overview = TodayOverviewCalculator.calculate(
            nowMillis = now,
            zone = zone,
            tasks = listOf(
                task(1, "A", reminderAt = millis(24, 11)),
                task(2, "B", reminderAt = millis(24, 12)),
                task(3, "C", reminderAt = millis(24, 13)),
                task(4, "D", reminderAt = millis(24, 14)),
            ),
            routines = emptyList(),
            checkedRoutineIdsToday = emptySet(),
            documents = emptyList(),
            maxTaskItems = 2,
        )
        assertEquals(4, overview.dueTaskCount)
        assertEquals(listOf(1L, 2L), overview.agendaTasks.map { it.id })
    }

    @Test
    fun routines_countCheckins_todayOnly_andShowEarliestOpen() {
        val overview = TodayOverviewCalculator.calculate(
            nowMillis = now,
            zone = zone,
            tasks = emptyList(),
            routines = listOf(
                routine(1, "Frühstück", 7 * 60),
                routine(2, "Meditation", 8 * 60),
                routine(3, "Abend", 20 * 60),
                routine(4, "Anderer Tag", 9 * 60, mask = RhythmCalculator.dayBit(DayOfWeek.MONDAY)),
            ),
            checkedRoutineIdsToday = setOf(3L, 999L),
            documents = emptyList(),
            maxRoutineItems = 1,
        )
        assertEquals(3, overview.routineTotal)
        assertEquals(1, overview.routineCompleted)
        assertEquals(2, overview.openRoutineCount)
        assertEquals(listOf(1L), overview.openRoutines.map { it.id })
    }

    @Test
    fun routines_allDone_returnsEmptyOpenList() {
        val overview = TodayOverviewCalculator.calculate(
            nowMillis = now,
            zone = zone,
            tasks = emptyList(),
            routines = listOf(routine(1, "A", 7 * 60)),
            checkedRoutineIdsToday = setOf(1L),
            documents = emptyList(),
        )
        assertEquals(1, overview.routineTotal)
        assertEquals(1, overview.routineCompleted)
        assertEquals(0, overview.openRoutineCount)
        assertTrue(overview.openRoutines.isEmpty())
    }

    @Test
    fun documents_countDueTodayAndOverdue_ignoreClosedAndFuture() {
        val overview = TodayOverviewCalculator.calculate(
            nowMillis = now,
            zone = zone,
            tasks = emptyList(),
            routines = emptyList(),
            checkedRoutineIdsToday = emptySet(),
            documents = listOf(
                TodayDocumentInput(todayEpoch, DocumentStatus.NEW),
                TodayDocumentInput(todayEpoch, DocumentStatus.TO_DO),
                TodayDocumentInput(todayEpoch - 1, DocumentStatus.WAITING),
                TodayDocumentInput(todayEpoch - 5, DocumentStatus.TO_DO),
                TodayDocumentInput(todayEpoch - 2, DocumentStatus.DONE),
                TodayDocumentInput(todayEpoch - 2, DocumentStatus.ARCHIVED),
                TodayDocumentInput(todayEpoch + 1, DocumentStatus.NEW),
                TodayDocumentInput(null, DocumentStatus.NEW),
            ),
        )
        assertEquals(2, overview.documentsDueToday)
        assertEquals(2, overview.documentsOverdue)
        assertEquals(4, overview.documentsDueCount)
    }

    @Test
    fun taskRules_boundariesAndDuplicateName() {
        val dayStart = millis(24, 0)
        val dayEnd = millis(25, 0)
        assertTrue(TaskRules.isDueToday(dayStart, false, false, dayStart, dayEnd))
        assertTrue(TaskRules.isDueToday(dayEnd - 1, false, false, dayStart, dayEnd))
        assertFalse(TaskRules.isDueToday(dayEnd, false, false, dayStart, dayEnd))
        assertFalse(TaskRules.isDueToday(null, false, false, dayStart, dayEnd))
        assertTrue(TaskRules.isDueToday(null, true, false, dayStart, dayEnd))
        assertFalse(TaskRules.isDueToday(null, true, true, dayStart, dayEnd))

        assertTrue(TaskRules.isOverdue(dayStart - 1, false, dayStart))
        assertFalse(TaskRules.isOverdue(dayStart, false, dayStart))
        assertFalse(TaskRules.isOverdue(dayStart - 1, true, dayStart))
        assertFalse(TaskRules.isOverdue(dayStart - 1, false, dayStart, isReminderActive = true))
        assertFalse(TaskRules.isOverdue(null, false, dayStart))

        assertTrue(TaskRules.isOnceDone(true, RecurrenceType.ONCE))
        assertFalse(TaskRules.isOnceDone(true, RecurrenceType.DAILY))
        assertFalse(TaskRules.isOnceDone(false, RecurrenceType.ONCE))

        assertEquals("Wäsche (Kopie)", TaskRules.duplicateName("Wäsche"))
        assertEquals("Wäsche (Kopie)", TaskRules.duplicateName("Wäsche (Kopie)"))
        val longCopy = TaskRules.duplicateName("x".repeat(140))
        assertEquals(140, longCopy.length)
        assertTrue(longCopy.endsWith(" (Kopie)"))
        assertEquals("Wäsche (Copy)", TaskRules.duplicateName("Wäsche", suffix = " (Copy)"))
        assertEquals("Wäsche (Copy)", TaskRules.duplicateName("Wäsche (Copy)", suffix = " (Copy)"))
    }

    @Test
    fun activeOldReminder_isDueNowOnly_andNeverDoubleCounted() {
        val overview = TodayOverviewCalculator.calculate(
            nowMillis = now,
            zone = zone,
            tasks = listOf(
                task(1, "Aufgeschoben", reminderAt = millis(23, 18), active = true),
                task(2, "Gestern", reminderAt = millis(23, 19)),
            ),
            routines = emptyList(),
            checkedRoutineIdsToday = emptySet(),
            documents = emptyList(),
        )
        assertEquals(1, overview.dueTaskCount)
        assertEquals(1, overview.overdueTaskCount)
        assertEquals(2, overview.agendaTaskCount)
        assertEquals(listOf(1L, 2L), overview.agendaTasks.map { it.id })
        assertTrue(overview.agendaTasks[0].isReminderActive)
        assertFalse(overview.agendaTasks[0].overdue)
        assertTrue(overview.agendaTasks[1].overdue)
    }

    @Test
    fun futureReminderSlot_keepsFuture_andMovesPastOrCurrentToNextQuarterHour() {
        val nowLocal = LocalDateTime.of(2026, 12, 24, 10, 7, 30)
        val today = nowLocal.toLocalDate().toEpochDay()
        val tomorrow = nowLocal.toLocalDate().plusDays(1).toEpochDay()

        // Future day and time stays untouched.
        assertEquals(tomorrow to (9 * 60 + 5), TaskRules.futureReminderSlot(nowLocal, tomorrow, 9 * 60 + 5))
        // Later today stays untouched.
        assertEquals(today to (10 * 60 + 8), TaskRules.futureReminderSlot(nowLocal, today, 10 * 60 + 8))
        // Past day moves to the next quarter-hour today.
        assertEquals(today to (10 * 60 + 15), TaskRules.futureReminderSlot(nowLocal, today - 1, 8 * 60))
        // Current elapsed minute moves forward too.
        assertEquals(today to (10 * 60 + 15), TaskRules.futureReminderSlot(nowLocal, today, 10 * 60))
        // Exactly now is not in the future.
        val exact = LocalDateTime.of(2026, 12, 24, 10, 15, 0)
        assertEquals(today to (10 * 60 + 30), TaskRules.futureReminderSlot(exact, today, 10 * 60 + 15))
        // Late evening rolls over to midnight of the next day.
        val late = LocalDateTime.of(2026, 12, 24, 23, 55, 0)
        assertEquals(tomorrow to 0, TaskRules.futureReminderSlot(late, today, 23 * 60 + 30))
    }
}
