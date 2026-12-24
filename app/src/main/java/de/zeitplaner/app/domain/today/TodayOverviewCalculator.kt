package de.zeitplaner.app.domain.today

import de.zeitplaner.app.domain.documents.DocumentDueRules
import de.zeitplaner.app.domain.model.DocumentStatus
import de.zeitplaner.app.domain.model.Priority
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.rhythm.RhythmCalculator
import de.zeitplaner.app.domain.tasks.TaskRules
import java.time.Instant
import java.time.ZoneId

data class TodayTaskInput(
    val id: Long,
    val name: String,
    val recurrence: RecurrenceType,
    val priority: Priority,
    val isCompleted: Boolean,
    val isReminderActive: Boolean,
    val reminderAt: Long?,
)

data class TodayRoutineInput(
    val id: Long,
    val name: String,
    val daysMask: Int,
    val startMinute: Int,
    val durationMinutes: Int,
)

data class TodayDocumentInput(
    val dueDateEpochDay: Long?,
    val status: DocumentStatus,
)

data class TodayTaskItem(
    val id: Long,
    val name: String,
    val reminderAt: Long?,
    val isReminderActive: Boolean,
    val overdue: Boolean,
)

data class TodayRoutineItem(
    val id: Long,
    val name: String,
    val startMinute: Int,
    val durationMinutes: Int,
)

data class TodayOverview(
    val dateEpochDay: Long,
    val dueTaskCount: Int = 0,
    val overdueTaskCount: Int = 0,
    /** Open tasks due today or overdue, active alerts first, then oldest overdue and earliest due time. */
    val agendaTasks: List<TodayTaskItem> = emptyList(),
    val openRoutineCount: Int = 0,
    val routineTotal: Int = 0,
    val routineCompleted: Int = 0,
    val openRoutines: List<TodayRoutineItem> = emptyList(),
    val documentsDueToday: Int = 0,
    val documentsOverdue: Int = 0,
) {
    val agendaTaskCount: Int get() = dueTaskCount + overdueTaskCount
    val documentsDueCount: Int get() = documentsDueToday + documentsOverdue
}

/** Pure aggregation for the "Heute" card on the planner tab. */
object TodayOverviewCalculator {
    fun calculate(
        nowMillis: Long,
        zone: ZoneId,
        tasks: List<TodayTaskInput>,
        routines: List<TodayRoutineInput>,
        checkedRoutineIdsToday: Set<Long>,
        documents: List<TodayDocumentInput>,
        maxTaskItems: Int = 3,
        maxRoutineItems: Int = 3,
    ): TodayOverview {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val todayEpoch = today.toEpochDay()
        val dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        val openTasks = tasks.filterNot { TaskRules.isOnceDone(it.isCompleted, it.recurrence) }
        val dueTasks = openTasks.filter {
            TaskRules.isDueToday(it.reminderAt, it.isReminderActive, false, dayStart, dayEnd)
        }
        val overdueTasks = openTasks.filter {
            TaskRules.isOverdue(it.reminderAt, false, dayStart, it.isReminderActive)
        }
        val agenda = (dueTasks + overdueTasks)
            .distinctBy { it.id }
            .sortedWith(
                compareBy<TodayTaskInput> {
                    when {
                        it.isReminderActive -> 0
                        TaskRules.isOverdue(it.reminderAt, false, dayStart, it.isReminderActive) -> 1
                        else -> 2
                    }
                }
                    .thenBy { it.reminderAt ?: Long.MAX_VALUE }
                    .thenByDescending { it.priority.ordinal }
                    .thenBy { it.name.lowercase() },
            )

        val scheduledRoutines = routines.filter { RhythmCalculator.isScheduled(it.daysMask, today) }
        val completedRoutines = scheduledRoutines.count { it.id in checkedRoutineIdsToday }
        val openRoutines = scheduledRoutines
            .filterNot { it.id in checkedRoutineIdsToday }
            .sortedWith(compareBy<TodayRoutineInput> { it.startMinute }.thenBy { it.name.lowercase() })

        val documentsDueToday = documents.count {
            DocumentDueRules.isDueToday(it.dueDateEpochDay, it.status, todayEpoch)
        }
        val documentsOverdue = documents.count {
            DocumentDueRules.isOverdue(it.dueDateEpochDay, it.status, todayEpoch)
        }

        val taskLimit = maxTaskItems.coerceAtLeast(0)
        val routineLimit = maxRoutineItems.coerceAtLeast(0)
        return TodayOverview(
            dateEpochDay = todayEpoch,
            dueTaskCount = dueTasks.size,
            overdueTaskCount = overdueTasks.size,
            agendaTasks = agenda.take(taskLimit).map { task ->
                TodayTaskItem(
                    id = task.id,
                    name = task.name,
                    reminderAt = task.reminderAt,
                    isReminderActive = task.isReminderActive,
                    overdue = TaskRules.isOverdue(task.reminderAt, false, dayStart, task.isReminderActive),
                )
            },
            openRoutineCount = openRoutines.size,
            routineTotal = scheduledRoutines.size,
            routineCompleted = completedRoutines,
            openRoutines = openRoutines.take(routineLimit).map { routine ->
                TodayRoutineItem(
                    id = routine.id,
                    name = routine.name,
                    startMinute = routine.startMinute,
                    durationMinutes = routine.durationMinutes,
                )
            },
            documentsDueToday = documentsDueToday,
            documentsOverdue = documentsOverdue,
        )
    }
}
