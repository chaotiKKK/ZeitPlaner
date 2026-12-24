package de.zeitplaner.app.data.repository

import androidx.room.withTransaction
import de.zeitplaner.app.data.local.AppDatabase
import de.zeitplaner.app.data.local.CategoryDao
import de.zeitplaner.app.data.local.CategoryEntity
import de.zeitplaner.app.data.local.PlanDao
import de.zeitplaner.app.data.local.PlanEntity
import de.zeitplaner.app.data.local.PlanTaskEntity
import de.zeitplaner.app.data.local.TaskDao
import de.zeitplaner.app.data.local.TaskDependencyDao
import de.zeitplaner.app.data.local.TaskDependencyEntity
import de.zeitplaner.app.data.local.TaskEntity
import de.zeitplaner.app.data.local.TaskStepDao
import de.zeitplaner.app.data.local.TaskStepEntity
import de.zeitplaner.app.data.local.toSpec
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.model.ReminderChannels
import de.zeitplaner.app.domain.planner.RecurrenceCalculator
import de.zeitplaner.app.domain.reminder.DependencyRules
import de.zeitplaner.app.domain.reminder.EscalationPolicy
import de.zeitplaner.app.domain.reminder.QuietHours
import de.zeitplaner.app.reminders.GeofenceManager
import de.zeitplaner.app.reminders.ReminderDelivery
import de.zeitplaner.app.reminders.ReminderScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

sealed interface CategoryResult {
    data class Success(val id: Long) : CategoryResult
    data class Failure(val reason: CategoryError) : CategoryResult
}

enum class CategoryError {
    EMPTY_NAME,
    INVALID_VALUES,
    NOT_FOUND,
    CANNOT_DELETE_DEFAULT,
    CATEGORY_IN_USE,
}

sealed interface TaskSaveResult {
    data class Success(val taskId: Long) : TaskSaveResult
    data class Failure(val reason: TaskSaveError) : TaskSaveResult
}

enum class TaskSaveError {
    INVALID,
    CATEGORY_MISSING,
    DEPENDENCY_CYCLE,
}

/**
 * Single source of truth for categories, tasks, dependencies, plans and reminder state transitions.
 * All reminder state changes run under one Mutex so alarm broadcasts, watchdog work and UI actions
 * cannot interleave.
 */
@Singleton
class TaskRepository @Inject constructor(
    private val database: AppDatabase,
    private val categoryDao: CategoryDao,
    private val taskDao: TaskDao,
    private val dependencyDao: TaskDependencyDao,
    private val planDao: PlanDao,
    private val stepDao: TaskStepDao,
    private val settingsRepository: SettingsRepository,
    private val scheduler: ReminderScheduler,
    private val geofenceManager: GeofenceManager,
    private val delivery: ReminderDelivery,
) {
    private val mutex = Mutex()

    val categories: Flow<List<CategoryEntity>> = categoryDao.observeAll()
    val tasks: Flow<List<TaskEntity>> = taskDao.observeAll()
    val taskSteps: Flow<List<TaskStepEntity>> = stepDao.observeAll()
    val dependencies: Flow<List<TaskDependencyEntity>> = dependencyDao.observeAll()
    val plans: Flow<List<PlanEntity>> = planDao.observePlans()
    val planTasks: Flow<List<PlanTaskEntity>> = planDao.observePlanTasks()

    // ---------------------------------------------------------------------------------------------
    // Read helpers
    // ---------------------------------------------------------------------------------------------

    suspend fun getTask(taskId: Long): TaskEntity? = taskDao.getById(taskId)
    suspend fun getTaskSteps(taskId: Long): List<TaskStepEntity> = stepDao.getForTask(taskId)
    suspend fun getTasks(): List<TaskEntity> = taskDao.getAll()
    suspend fun getCategories(): List<CategoryEntity> = categoryDao.getAll()
    suspend fun getDependencies(): List<TaskDependencyEntity> = dependencyDao.getAll()

    // ---------------------------------------------------------------------------------------------
    // Categories
    // ---------------------------------------------------------------------------------------------

    suspend fun saveCategory(
        id: Long?,
        name: String,
        icon: String,
        colorHex: String,
        weeklyMinutes: Int,
        defaultMinutes: Int,
    ): CategoryResult = mutex.withLock {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return CategoryResult.Failure(CategoryError.EMPTY_NAME)
        val cleanIcon = icon.trim().ifEmpty { "📌" }
        val cleanColor = colorHex.trim().uppercase()
        if (!Regex("^#[0-9A-F]{6}$").matches(cleanColor)) {
            return CategoryResult.Failure(CategoryError.INVALID_VALUES)
        }
        if (weeklyMinutes !in 0..(7 * 24 * 60) || defaultMinutes !in 5..600) {
            return CategoryResult.Failure(CategoryError.INVALID_VALUES)
        }
        if (id == null) {
            val sortOrder = categoryDao.maxSortOrder() + 1
            val newId = categoryDao.insert(
                CategoryEntity(
                    name = cleanName.take(40),
                    icon = cleanIcon.take(8),
                    colorHex = cleanColor,
                    weeklyMinutes = weeklyMinutes,
                    defaultMinutes = defaultMinutes,
                    isDefault = false,
                    sortOrder = sortOrder,
                ),
            )
            return CategoryResult.Success(newId)
        }
        val existing = categoryDao.getById(id) ?: return CategoryResult.Failure(CategoryError.NOT_FOUND)
        categoryDao.update(
            existing.copy(
                name = cleanName.take(40),
                icon = cleanIcon.take(8),
                colorHex = cleanColor,
                weeklyMinutes = weeklyMinutes,
                defaultMinutes = defaultMinutes,
            ),
        )
        CategoryResult.Success(id)
    }

    suspend fun deleteCategory(id: Long): CategoryResult = mutex.withLock {
        val existing = categoryDao.getById(id) ?: return CategoryResult.Failure(CategoryError.NOT_FOUND)
        if (existing.isDefault) return CategoryResult.Failure(CategoryError.CANNOT_DELETE_DEFAULT)
        if (categoryDao.countTasks(id) > 0) return CategoryResult.Failure(CategoryError.CATEGORY_IN_USE)
        categoryDao.delete(existing)
        CategoryResult.Success(id)
    }

    // ---------------------------------------------------------------------------------------------
    // Tasks
    // ---------------------------------------------------------------------------------------------

    suspend fun saveTask(
        task: TaskEntity,
        dependencyIds: Collection<Long>,
        steps: List<TaskStepEntity> = emptyList(),
    ): TaskSaveResult = mutex.withLock {
        val cleanName = task.name.trim()
        if (cleanName.isEmpty() || task.estimatedMinutes !in 5..600) {
            return TaskSaveResult.Failure(TaskSaveError.INVALID)
        }
        if (steps.size > MAX_STEPS) return TaskSaveResult.Failure(TaskSaveError.INVALID)
        val cleanSteps = steps.mapIndexed { index, step ->
            val title = step.title.trim()
            if (title.isEmpty() || step.estimatedMinutes !in 5..600) {
                return TaskSaveResult.Failure(TaskSaveError.INVALID)
            }
            step.copy(
                id = 0L,
                title = title.take(140),
                estimatedMinutes = step.estimatedMinutes,
                sortOrder = index,
                doneAt = if (step.isDone) step.doneAt ?: task.lastCompletedAt else null,
            )
        }
        if (categoryDao.getById(task.categoryId) == null) {
            return TaskSaveResult.Failure(TaskSaveError.CATEGORY_MISSING)
        }

        val allTasks = taskDao.getAll()
        val existingIds = allTasks.map { it.id }.toSet()
        val cleanDependencies = dependencyIds
            .filter { it > 0L && it != task.id && it in existingIds }
            .distinct()

        if (task.id != 0L) {
            val existingMap = dependencyDao.getAll().groupBy({ it.taskId }, { it.dependsOnTaskId })
            if (DependencyRules.wouldCreateCycle(task.id, cleanDependencies, existingMap)) {
                return TaskSaveResult.Failure(TaskSaveError.DEPENDENCY_CYCLE)
            }
        }

        val normalizedChannels = ReminderChannels.normalize(task.channels)
        val isOnceCompleted = task.recurrence == RecurrenceType.ONCE && task.isCompleted
        val effectiveReminderEnabled = task.reminderEnabled && normalizedChannels != 0 && !isOnceCompleted
        val effectiveReminderAt = if (effectiveReminderEnabled) task.reminderAt else null
        val normalizedWindowStart = task.timeWindowStartMinute?.coerceIn(0, 1439)
        val normalizedWindowEnd = task.timeWindowEndMinute?.coerceIn(0, 1439)
        val hasCompleteWindow = normalizedWindowStart != null && normalizedWindowEnd != null

        val toSave = task.copy(
            name = cleanName.take(140),
            description = task.description.trim().take(2000),
            estimatedMinutes = task.estimatedMinutes,
            recurrenceNWeeks = task.recurrenceNWeeks.coerceIn(1, 12),
            maxEscalation = task.maxEscalation.coerceIn(0, 5),
            channels = normalizedChannels,
            weekdaysOnly = task.weekdaysOnly && !task.weekendOnly,
            weekendOnly = task.weekendOnly,
            timeWindowStartMinute = if (hasCompleteWindow) normalizedWindowStart else null,
            timeWindowEndMinute = if (hasCompleteWindow) normalizedWindowEnd else null,
            allowedWeeks = task.allowedWeeks.filter { it in 1..53 }.distinct().sorted(),
            quietStartMinute = task.quietStartMinute.coerceIn(0, 1439),
            quietEndMinute = task.quietEndMinute.coerceIn(0, 1439),
            tags = task.tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(12),
            reminderEnabled = effectiveReminderEnabled,
            reminderAt = effectiveReminderAt,
            reminderTimeMinute = task.reminderTimeMinute?.coerceIn(0, 1439),
            isReminderActive = false,
            escalationLevel = 0,
            isCompleted = isOnceCompleted,
            lastCompletedAt = task.lastCompletedAt,
        )

        val savedId = database.withTransaction {
            val id = if (toSave.id == 0L) {
                taskDao.insert(toSave)
            } else {
                taskDao.update(toSave)
                toSave.id
            }
            dependencyDao.deleteForTask(id)
            if (cleanDependencies.isNotEmpty()) {
                dependencyDao.insertAll(cleanDependencies.map { TaskDependencyEntity(taskId = id, dependsOnTaskId = it) })
            }
            stepDao.deleteForTask(id)
            if (cleanSteps.isNotEmpty()) {
                stepDao.insertAll(cleanSteps.map { it.copy(taskId = id) })
            }
            id
        }
        val saved = toSave.copy(id = savedId)

        scheduler.cancel(savedId)
        delivery.cancel(savedId)
        if (saved.reminderEnabled && saved.reminderAt != null) {
            scheduler.schedule(savedId, saved.reminderAt)
        }
        val geofenceActive = saved.reminderEnabled &&
            ReminderChannels.has(saved.channels, ReminderChannels.GEOFENCE) &&
            saved.geofenceLat != null && saved.geofenceLng != null
        if (geofenceActive) {
            geofenceManager.syncTask(savedId, true, saved.geofenceLat, saved.geofenceLng, saved.geofenceRadiusM)
        } else {
            geofenceManager.removeTask(savedId)
        }
        TaskSaveResult.Success(savedId)
    }

    suspend fun deleteTask(taskId: Long) = mutex.withLock {
        val task = taskDao.getById(taskId) ?: return
        scheduler.cancel(taskId)
        delivery.cancel(taskId)
        geofenceManager.removeTask(taskId)
        database.withTransaction {
            stepDao.deleteForTask(taskId)
            taskDao.deleteById(taskId)
            planDao.deleteEmptyPlans()
        }
    }

    /** Marks a one-time task as done or open again. Recurring tasks use [completeOccurrence]. */
    suspend fun setTaskCompleted(taskId: Long, completed: Boolean, now: Long = System.currentTimeMillis()) =
        mutex.withLock {
            val task = taskDao.getById(taskId) ?: return
            if (task.recurrence != RecurrenceType.ONCE) return
            if (completed) {
                completeOnceLocked(task, now)
                return
            }
            scheduler.cancel(taskId)
            delivery.cancel(taskId)
            taskDao.update(
                task.copy(
                    isCompleted = false,
                    isReminderActive = false,
                    reminderAt = null,
                    escalationLevel = 0,
                ),
            )
            // Reopening a one-time task starts its micro-steps from the beginning again.
            stepDao.resetForTask(taskId)
        }

    /** Quick completion: closes one-time tasks and rolls recurring tasks to their next occurrence. */
    suspend fun completeTask(taskId: Long, now: Long = System.currentTimeMillis()) = mutex.withLock {
        val task = taskDao.getById(taskId) ?: return
        if (task.recurrence == RecurrenceType.ONCE) {
            if (!task.isCompleted) completeOnceLocked(task, now)
        } else {
            completeOccurrenceLocked(task, now)
        }
    }

    private suspend fun completeOnceLocked(task: TaskEntity, now: Long) {
        val taskId = task.id
        scheduler.cancel(taskId)
        delivery.cancel(taskId)
        taskDao.update(
            task.copy(
                isCompleted = true,
                isReminderActive = false,
                reminderAt = null,
                escalationLevel = 0,
                reminderEnabled = false,
                lastCompletedAt = now,
            ),
        )
        geofenceManager.removeTask(taskId)
        triggerDependentsLocked(taskId, now)
    }

    /**
     * Completes the current occurrence. One-time tasks are closed. Recurring tasks get their next
     * reminder computed strictly after today and keep their configured time of day.
     */
    suspend fun completeOccurrence(taskId: Long, now: Long = System.currentTimeMillis()) = mutex.withLock {
        val task = taskDao.getById(taskId) ?: return
        completeOccurrenceLocked(task, now)
    }

    /**
     * Marks the next open micro-step as done. Returns true when this completed the whole task
     * (one-time task closed or recurring task rescheduled and its steps reset for the next round).
     */
    suspend fun completeNextStep(taskId: Long, now: Long = System.currentTimeMillis()): Boolean = mutex.withLock {
        val task = taskDao.getById(taskId) ?: return@withLock false
        if (task.recurrence == RecurrenceType.ONCE && task.isCompleted) return@withLock false
        val steps = stepDao.getForTask(taskId)
        val next = steps.firstOrNull { !it.isDone } ?: return@withLock false
        stepDao.update(next.copy(isDone = true, doneAt = now))
        val allDone = steps.all { it.isDone || it.id == next.id }
        if (allDone) {
            completeOccurrenceLocked(task, now)
            true
        } else {
            false
        }
    }

    private suspend fun completeOccurrenceLocked(task: TaskEntity, now: Long) {
        val taskId = task.id
        scheduler.cancel(taskId)
        delivery.cancel(taskId)
        val zone = ZoneId.systemDefault()
        val zdt = Instant.ofEpochMilli(now).atZone(zone)
        val today = zdt.toLocalDate()

        if (task.recurrence == RecurrenceType.ONCE) {
            completeOnceLocked(task, now)
            return
        }

        val nextDate = RecurrenceCalculator.nextOccurrenceAfter(task.toSpec(), today)
        val timeMinute = task.reminderTimeMinute ?: task.reminderAt?.let { millis ->
            val saved = Instant.ofEpochMilli(millis).atZone(zone)
            saved.hour * 60 + saved.minute
        } ?: (zdt.hour * 60 + zdt.minute)
        val remindersWanted = task.reminderEnabled && task.channels != 0
        val nextAt = if (nextDate != null && remindersWanted) {
            nextDate.atTime(timeMinute / 60, timeMinute % 60).atZone(zone).toInstant().toEpochMilli()
        } else {
            null
        }
        val updated = task.copy(
            isCompleted = false,
            isReminderActive = false,
            reminderAt = nextAt,
            reminderTimeMinute = timeMinute,
            escalationLevel = 0,
            lastCompletedAt = now,
            reminderEnabled = remindersWanted,
        )
        taskDao.update(updated)
        // The next occurrence starts with a fresh, freely defined step sequence.
        stepDao.resetForTask(taskId)
        if (nextAt != null) {
            scheduler.schedule(taskId, nextAt)
        }
        triggerDependentsLocked(taskId, now)
    }

    // ---------------------------------------------------------------------------------------------
    // Reminder state machine
    // ---------------------------------------------------------------------------------------------

    suspend fun snoozeTask(taskId: Long, now: Long = System.currentTimeMillis()) = mutex.withLock {
        val task = taskDao.getById(taskId) ?: return
        if (!task.isReminderActive) return
        if (task.isCompleted && task.recurrence == RecurrenceType.ONCE) return

        val effective = EscalationPolicy.effectiveLevel(task.escalationLevel, task.maxEscalation)
        val decision = EscalationPolicy.snooze(effective, task.maxEscalation)
        val nextAt = now + decision.delayMinutes * 60_000L
        val updated = task.copy(
            escalationLevel = decision.nextLevel,
            isReminderActive = false,
            reminderAt = nextAt,
            reminderEnabled = true,
        )
        taskDao.update(updated)
        scheduler.cancel(taskId)
        delivery.cancel(taskId)
        scheduler.schedule(taskId, nextAt)
    }

    suspend fun fireReminder(taskId: Long, now: Long = System.currentTimeMillis()) = mutex.withLock {
        fireLocked(taskId, now)
    }

    /**
     * Called by the periodic WorkManager watchdog as a safety net for missed or inexact alarms.
     * Future pending alarms are re-armed too, in case the OS dropped them.
     */
    suspend fun fireDueReminders(now: Long = System.currentTimeMillis()) = mutex.withLock {
        for (task in taskDao.getPendingReminders()) {
            val triggerAt = task.reminderAt ?: continue
            if (triggerAt <= now) {
                fireLocked(task.id, now)
            } else {
                scheduler.schedule(task.id, triggerAt)
            }
        }
    }

    private suspend fun fireLocked(taskId: Long, now: Long) {
        val task = taskDao.getById(taskId) ?: return
        if (task.isCompleted && task.recurrence == RecurrenceType.ONCE) {
            scheduler.cancel(taskId)
            delivery.cancel(taskId)
            return
        }
        if (!task.reminderEnabled || task.channels == 0) {
            scheduler.cancel(taskId)
            return
        }
        if (task.isReminderActive) return
        val scheduled = task.reminderAt ?: return
        if (scheduled > now + EARLY_TOLERANCE_MILLIS) {
            // Early or stale trigger: wait for the real due time.
            scheduler.schedule(taskId, scheduled)
            return
        }

        val settings = settingsRepository.current()
        val zone = ZoneId.systemDefault()
        val nowZdt = Instant.ofEpochMilli(now).atZone(zone)
        val quiet = QuietHours.resolve(task.quietHoursMode, task.quietStartMinute, task.quietEndMinute, settings)
        if (quiet.enabled) {
            val quietEnd = QuietHours.nextQuietEnd(nowZdt, quiet.startMinute, quiet.endMinute)
            if (quietEnd != null) {
                val target = quietEnd.toInstant().toEpochMilli()
                if (target > now) {
                    taskDao.updateReminderAt(taskId, target)
                    scheduler.schedule(taskId, target)
                    return
                }
            }
        }

        val dependencyIds = dependencyDao.getForTask(taskId).map { it.dependsOnTaskId }
        if (dependencyIds.isNotEmpty()) {
            val specs = taskDao.getAll().associate { it.id to it.toSpec() }
            if (!DependencyRules.isSatisfied(dependencyIds, specs)) {
                val nextAt = now + DEPENDENCY_RETRY_MILLIS
                taskDao.updateReminderAt(taskId, nextAt)
                scheduler.schedule(taskId, nextAt)
                return
            }
        }

        // Allow a few milliseconds of alarm-clock early firing by claiming relative to max(now, scheduled).
        val claimTime = maxOf(now, scheduled)
        if (taskDao.claimReminder(taskId, claimTime) == 0) return
        val activeTask = taskDao.getById(taskId) ?: return
        val category = categoryDao.getById(activeTask.categoryId)
        delivery.deliver(activeTask, category, settings.ttsEnabled)
    }

    /** Geofence entry is an additional trigger. Quiet hours and dependencies still apply. */
    suspend fun handleGeofenceTrigger(taskId: Long, now: Long = System.currentTimeMillis()) = mutex.withLock {
        val task = taskDao.getById(taskId) ?: return
        if (task.isCompleted && task.recurrence == RecurrenceType.ONCE) return
        val normalized = ReminderChannels.normalize(task.channels)
        if (!task.reminderEnabled || normalized == 0) return
        if (!ReminderChannels.has(normalized, ReminderChannels.GEOFENCE)) return
        if (task.isReminderActive) return
        val current = task.reminderAt
        if (current == null || current > now) {
            taskDao.updateReminderAt(taskId, now)
            scheduler.cancel(taskId)
        }
        fireLocked(taskId, now)
    }

    /**
     * Restores alarms, active notifications and geofences after reboot/app update/time change.
     */
    suspend fun restoreAfterBoot(now: Long = System.currentTimeMillis()) = mutex.withLock {
        val settings = settingsRepository.current()
        val zone = ZoneId.systemDefault()
        val nowZdt = Instant.ofEpochMilli(now).atZone(zone)

        for (task in taskDao.getActiveReminders()) {
            if (!task.reminderEnabled || task.channels == 0) continue
            // App-start restore must not re-alert an already visible reminder.
            if (delivery.isNotificationActive(task.id)) continue
            val quiet = QuietHours.resolve(task.quietHoursMode, task.quietStartMinute, task.quietEndMinute, settings)
            val quietEnd = if (quiet.enabled) QuietHours.nextQuietEnd(nowZdt, quiet.startMinute, quiet.endMinute) else null
            if (quietEnd != null) {
                val target = quietEnd.toInstant().toEpochMilli()
                val updated = task.copy(isReminderActive = false, reminderAt = target)
                taskDao.update(updated)
                scheduler.schedule(task.id, target)
            } else {
                val category = categoryDao.getById(task.categoryId)
                delivery.deliver(task, category, settings.ttsEnabled)
            }
        }

        val pending = taskDao.getPendingReminders()
        for (task in pending) {
            val triggerAt = task.reminderAt ?: continue
            if (triggerAt <= now) {
                fireLocked(task.id, now)
            } else {
                scheduler.schedule(task.id, triggerAt)
            }
        }
        geofenceManager.resync(taskDao.getGeofenceCandidates())
    }

    /** Registers all geofences again, for example after location permission was granted. */
    suspend fun resyncGeofences() = mutex.withLock {
        geofenceManager.resync(taskDao.getGeofenceCandidates())
    }

    private suspend fun triggerDependentsLocked(completedTaskId: Long, now: Long) {
        val allDependencies = dependencyDao.getAll()
        val dependentIds = allDependencies
            .filter { it.dependsOnTaskId == completedTaskId }
            .map { it.taskId }
            .distinct()
        if (dependentIds.isEmpty()) return

        val allTasks = taskDao.getAll()
        val byId = allTasks.associateBy { it.id }
        val specs = allTasks.associate { it.id to it.toSpec() }
        val depsByTask = allDependencies.groupBy({ it.taskId }, { it.dependsOnTaskId })

        for (dependentId in dependentIds) {
            val dependent = byId[dependentId] ?: continue
            if (dependent.isCompleted && dependent.recurrence == RecurrenceType.ONCE) continue
            if (!dependent.reminderEnabled || dependent.channels == 0 || dependent.isReminderActive) continue
            val pending = dependent.reminderAt ?: continue
            if (pending <= now) continue
            if (DependencyRules.isSatisfied(depsByTask[dependentId].orEmpty(), specs)) {
                taskDao.updateReminderAt(dependentId, now)
                scheduler.cancel(dependentId)
                scheduler.schedule(dependentId, now)
            }
        }
    }

    companion object {
        const val MAX_STEPS = 30
        private const val EARLY_TOLERANCE_MILLIS = 5_000L
        private const val DEPENDENCY_RETRY_MILLIS = 15 * 60_000L
    }
}
