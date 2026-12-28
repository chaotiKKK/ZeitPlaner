package de.zeitplaner.desktop.data

import de.zeitplaner.app.domain.behoerdenpost.ApplicationCatalog
import de.zeitplaner.app.domain.behoerdenpost.ApplicantProfile
import de.zeitplaner.app.domain.behoerdenpost.BankStatementParser
import de.zeitplaner.app.domain.behoerdenpost.ContactChannel
import de.zeitplaner.app.domain.behoerdenpost.PackageAttachment
import de.zeitplaner.app.domain.behoerdenpost.PackageBuildResult
import de.zeitplaner.app.domain.behoerdenpost.PackageRequest
import de.zeitplaner.app.domain.behoerdenpost.SubmissionPackageBuilder
import de.zeitplaner.app.domain.behoerdenpost.formatBytes
import de.zeitplaner.app.domain.diabetes.DiabetesSettings
import de.zeitplaner.app.domain.diabetes.DiabetesSettingsError
import de.zeitplaner.app.domain.diabetes.GlucoseAlarmDecision
import de.zeitplaner.app.domain.diabetes.GlucoseAlarmEvaluator
import de.zeitplaner.app.domain.diabetes.GlucoseCalculator
import de.zeitplaner.app.domain.diabetes.GlucoseCsv
import de.zeitplaner.app.domain.diabetes.GlucoseExportRow
import de.zeitplaner.app.domain.diabetes.GlucoseSource
import de.zeitplaner.app.domain.diabetes.GlucoseStats
import de.zeitplaner.app.domain.documents.DocumentDueRules
import de.zeitplaner.app.domain.model.DefaultCategories
import de.zeitplaner.app.domain.model.DocumentStatus
import de.zeitplaner.app.domain.model.PlanMode
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.model.ReminderChannels
import de.zeitplaner.app.domain.planner.PlanningAnalysis
import de.zeitplaner.app.domain.planner.PlanningEngine
import de.zeitplaner.app.domain.planner.RecurrenceCalculator
import de.zeitplaner.app.domain.planner.WeekRef
import de.zeitplaner.app.domain.planner.WeekSpan
import de.zeitplaner.app.domain.reminder.DependencyRules
import de.zeitplaner.app.domain.reminder.EscalationPolicy
import de.zeitplaner.app.domain.reminder.QuietHours
import de.zeitplaner.app.domain.rhythm.RhythmCalculator
import de.zeitplaner.app.domain.tasks.TaskRules
import de.zeitplaner.desktop.model.DAlarmState
import de.zeitplaner.desktop.model.DApplicantProfile
import de.zeitplaner.desktop.model.DBankStatement
import de.zeitplaner.desktop.model.DBehoerdenpostSettings
import de.zeitplaner.desktop.model.DCategory
import de.zeitplaner.desktop.model.DCheckIn
import de.zeitplaner.desktop.model.DDocument
import de.zeitplaner.desktop.model.DPlan
import de.zeitplaner.desktop.model.DReading
import de.zeitplaner.desktop.model.DRoutine
import de.zeitplaner.desktop.model.DSettings
import de.zeitplaner.desktop.model.DSubmissionLog
import de.zeitplaner.desktop.model.DTask
import de.zeitplaner.desktop.model.DTaskStep
import de.zeitplaner.desktop.model.DesktopData
import de.zeitplaner.desktop.model.DGlucoseSettings
import de.zeitplaner.desktop.model.isOnceDone
import de.zeitplaner.desktop.model.toDomain
import de.zeitplaner.desktop.model.toDto
import de.zeitplaner.desktop.model.toPoint
import de.zeitplaner.desktop.model.toSpec
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

enum class CategoryError { EMPTY_NAME, INVALID_VALUES, NOT_FOUND, CANNOT_DELETE_DEFAULT, CATEGORY_IN_USE }

enum class TaskError { EMPTY_NAME, INVALID_VALUES, CATEGORY_MISSING, INVALID_WEEK_LIST, NOT_FOUND, DEPENDENCY_CYCLE }

enum class RoutineError { EMPTY_NAME, INVALID_DAYS, INVALID_VALUES, NOT_FOUND }

enum class DocumentError { EMPTY_TITLE, NOT_FOUND }

enum class TaskFilter { ALL, OPEN, TODAY, OVERDUE, DONE }

enum class DueFilter { ALL, DUE, OVERDUE }

data class CsvImportSummary(
    val imported: Int = 0,
    val duplicates: Int = 0,
    val skipped: Int = 0,
    val errors: List<String> = emptyList(),
)

data class BankImportSummary(
    val imported: Int = 0,
    val duplicates: Int = 0,
    val skipped: Int = 0,
    val errors: List<String> = emptyList(),
)

sealed interface SubmissionPackageOutcome {
    data class Success(
        val log: DSubmissionLog,
        val packageDir: String,
        val pdfPath: String,
        val instructions: List<String>,
        val warnings: List<String>,
    ) : SubmissionPackageOutcome

    data class Failure(val errors: List<String>) : SubmissionPackageOutcome
}

sealed interface AddReadingOutcome {
    data class Added(val id: Long) : AddReadingOutcome
    data object Invalid : AddReadingOutcome
}

/**
 * Local JSON store for the Windows app. All data stays in one file in %APPDATA%\ZeitPlaner
 * (or the directory given by the system property zeitplaner.dataDir). Data-changing methods save
 * immediately and notify registered listeners (the Swing UI refreshes in response).
 */
class DesktopStore(val dataFile: Path = defaultDataFile()) {

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }
    private val listeners = mutableListOf<() -> Unit>()

    var data: DesktopData = defaultData()
        private set

    fun dataDirectory(): Path = dataFile.toAbsolutePath().parent

    fun addListener(listener: () -> Unit) {
        listeners += listener
    }

    fun load(): DesktopData {
        val loaded = if (Files.isRegularFile(dataFile)) {
            try {
                json.decodeFromString<DesktopData>(Files.readString(dataFile))
            } catch (_: Exception) {
                preserveCorruptDataFile()
                null
            }
        } else {
            null
        }
        data = if (loaded == null) defaultData() else normalize(loaded)
        return data
    }

    /** Keeps a copy of an unreadable data file so the next save cannot destroy it silently. */
    private fun preserveCorruptDataFile() {
        runCatching {
            val source = dataFile.toAbsolutePath()
            val target = source.resolveSibling(source.fileName.toString() + ".corrupt-" + System.currentTimeMillis())
            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun normalize(value: DesktopData): DesktopData =
        if (value.categories.isEmpty()) value.copy(categories = defaultCategories()) else value

    private fun encode(): String = json.encodeToString(data)

    private fun persist() {
        val target = dataFile.toAbsolutePath()
        target.parent?.let { Files.createDirectories(it) }
        val tmp = target.resolveSibling(target.fileName.toString() + ".tmp")
        Files.writeString(tmp, encode())
        try {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: Exception) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING)
        }
        listeners.toList().forEach { listener -> runCatching { listener() } }
    }

    private fun update(newData: DesktopData) {
        data = newData
        persist()
    }

    private fun nextId(): Long {
        var max = 0L
        fun scan(ids: List<Long>) {
            for (id in ids) if (id > max) max = id
        }
        scan(data.categories.map { it.id })
        scan(data.tasks.map { it.id })
        scan(data.routines.map { it.id })
        scan(data.documents.map { it.id })
        scan(data.readings.map { it.id })
        scan(data.plans.map { it.id })
        scan(data.bankStatements.map { it.id })
        scan(data.submissions.map { it.id })
        return max + 1
    }

    private fun minuteOfDay(millis: Long, zone: ZoneId = ZoneId.systemDefault()): Int {
        val time = Instant.ofEpochMilli(millis).atZone(zone)
        return time.hour * 60 + time.minute
    }

    // ---------------------------------------------------------------------------------------------
    // Categories
    // ---------------------------------------------------------------------------------------------

    fun saveCategory(
        id: Long?,
        name: String,
        icon: String,
        colorHex: String,
        weeklyMinutes: Int,
        defaultMinutes: Int,
    ): CategoryError? {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return CategoryError.EMPTY_NAME
        val cleanIcon = icon.trim().ifEmpty { "📌" }.take(8)
        val cleanColor = colorHex.trim().uppercase()
        if (!Regex("^#[0-9A-F]{6}$").matches(cleanColor)) return CategoryError.INVALID_VALUES
        if (weeklyMinutes !in 0..(7 * 24 * 60) || defaultMinutes !in 5..600) return CategoryError.INVALID_VALUES
        if (id == null) {
            val sortOrder = (data.categories.maxOfOrNull { it.sortOrder } ?: 0) + 1
            val category = DCategory(
                id = nextId(),
                name = cleanName.take(40),
                icon = cleanIcon,
                colorHex = cleanColor,
                weeklyMinutes = weeklyMinutes,
                defaultMinutes = defaultMinutes,
                isDefault = false,
                sortOrder = sortOrder,
            )
            update(data.copy(categories = data.categories + category))
            return null
        }
        val existing = data.categories.firstOrNull { it.id == id } ?: return CategoryError.NOT_FOUND
        val updated = existing.copy(
            name = cleanName.take(40),
            icon = cleanIcon,
            colorHex = cleanColor,
            weeklyMinutes = weeklyMinutes,
            defaultMinutes = defaultMinutes,
        )
        update(data.copy(categories = data.categories.map { if (it.id == id) updated else it }))
        return null
    }

    fun deleteCategory(id: Long): CategoryError? {
        val existing = data.categories.firstOrNull { it.id == id } ?: return CategoryError.NOT_FOUND
        if (existing.isDefault) return CategoryError.CANNOT_DELETE_DEFAULT
        if (data.tasks.any { it.categoryId == id }) return CategoryError.CATEGORY_IN_USE
        update(
            data.copy(
                categories = data.categories.filterNot { it.id == id },
                routines = data.routines.map { if (it.categoryId == id) it.copy(categoryId = null) else it },
            ),
        )
        return null
    }

    // ---------------------------------------------------------------------------------------------
    // Tasks
    // ---------------------------------------------------------------------------------------------

    fun saveTask(task: DTask, now: Long = System.currentTimeMillis()): TaskError? {
        val cleanName = task.name.trim()
        if (cleanName.isEmpty()) return TaskError.EMPTY_NAME
        if (task.estimatedMinutes !in 5..600) return TaskError.INVALID_VALUES
        if (data.categories.none { it.id == task.categoryId }) return TaskError.CATEGORY_MISSING
        if (task.weekdaysOnly && task.weekendOnly) return TaskError.INVALID_VALUES
        if (task.allowedWeeks.any { it !in 1..53 }) return TaskError.INVALID_WEEK_LIST
        if (task.recurrenceNWeeks !in 1..12) return TaskError.INVALID_VALUES
        if (task.steps.size > MAX_STEPS) return TaskError.INVALID_VALUES
        val usedStepIds = mutableSetOf<Long>()
        var nextStepId = task.steps.maxOfOrNull { it.id }?.coerceAtLeast(0L) ?: 0L
        val cleanSteps = task.steps.mapIndexed { index, step ->
            val stepTitle = step.title.trim()
            if (stepTitle.isEmpty() || step.estimatedMinutes !in 5..600) return TaskError.INVALID_VALUES
            val stepId = if (step.id > 0L && step.id !in usedStepIds) {
                step.id
            } else {
                do {
                    nextStepId++
                } while (nextStepId in usedStepIds)
                nextStepId
            }
            usedStepIds += stepId
            step.copy(
                id = stepId,
                title = stepTitle.take(140),
                sortOrder = index,
                doneAt = if (step.isDone) step.doneAt ?: task.lastCompletedAt else null,
            )
        }

        val existing = if (task.id != 0L) {
            data.tasks.firstOrNull { it.id == task.id } ?: return TaskError.NOT_FOUND
        } else {
            null
        }
        val taskId = existing?.id ?: nextId()
        val existingIds = data.tasks.mapTo(mutableSetOf()) { it.id }
        val requestedDependencies = task.dependsOnTaskIds.distinct()
        if (task.id != 0L && task.id in requestedDependencies) return TaskError.DEPENDENCY_CYCLE
        val cleanDependencies = requestedDependencies
            .filter { it != taskId && it in existingIds }
        val dependencyGraph = data.tasks.associate { it.id to it.dependsOnTaskIds }
        if (DependencyRules.wouldCreateCycle(taskId, cleanDependencies, dependencyGraph)) {
            return TaskError.DEPENDENCY_CYCLE
        }
        val onceCompleted = task.recurrence == RecurrenceType.ONCE && task.isCompleted
        val channels = ReminderChannels.normalize(task.channels)
        val reminderEnabled = task.reminderEnabled && channels != 0 && !onceCompleted
        val reminderAt = if (reminderEnabled) task.reminderAt else null
        val reminderChanged = existing?.reminderAt != reminderAt || existing?.reminderEnabled != reminderEnabled
        val isActive = if (reminderChanged) false else existing?.isReminderActive ?: false
        val escalation = if (reminderChanged) 0 else existing?.escalationLevel ?: 0
        val reminderTimeMinute = when {
            reminderEnabled && reminderAt != null -> task.reminderTimeMinute ?: minuteOfDay(reminderAt)
            else -> task.reminderTimeMinute
        }
        val windowStart = task.timeWindowStartMinute?.coerceIn(0, 1439)
        val windowEnd = task.timeWindowEndMinute?.coerceIn(0, 1439)
        val completeWindow = windowStart != null && windowEnd != null
        val clean = task.copy(
            id = taskId,
            name = cleanName.take(140),
            description = task.description.trim().take(2000),
            recurrenceNWeeks = task.recurrenceNWeeks.coerceIn(1, 12),
            maxEscalation = task.maxEscalation.coerceIn(0, 5),
            allowedWeeks = task.allowedWeeks.distinct().sorted(),
            timeWindowStartMinute = if (completeWindow) windowStart else null,
            timeWindowEndMinute = if (completeWindow) windowEnd else null,
            channels = channels,
            quietStartMinute = task.quietStartMinute.coerceIn(0, 1439),
            quietEndMinute = task.quietEndMinute.coerceIn(0, 1439),
            tags = task.tags.map { it.trim().take(40) }.filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }.take(20),
            createdAt = existing?.createdAt ?: if (task.createdAt != 0L) task.createdAt else now,
            reminderEnabled = reminderEnabled,
            reminderAt = reminderAt,
            reminderTimeMinute = reminderTimeMinute,
            isReminderActive = isActive,
            escalationLevel = escalation,
            isCompleted = onceCompleted,
            lastCompletedAt = if (onceCompleted) {
                task.lastCompletedAt ?: existing?.lastCompletedAt
            } else {
                task.lastCompletedAt
            },
            steps = cleanSteps,
            dependsOnTaskIds = cleanDependencies,
        )
        update(
            data.copy(
                tasks = if (existing == null) data.tasks + clean else data.tasks.map { if (it.id == clean.id) clean else it },
            ),
        )
        return null
    }

    fun deleteTask(taskId: Long) {
        if (data.tasks.none { it.id == taskId }) return
        val remaining = data.tasks.filterNot { it.id == taskId }.map { task ->
            if (taskId in task.dependsOnTaskIds) {
                task.copy(dependsOnTaskIds = task.dependsOnTaskIds.filterNot { it == taskId })
            } else {
                task
            }
        }
        val plans = data.plans.mapNotNull { plan ->
            if (plan.taskIds.any { it == taskId }) {
                val ids = plan.taskIds.filterNot { it == taskId }
                if (ids.isEmpty()) null else plan.copy(taskIds = ids)
            } else {
                plan
            }
        }
        update(data.copy(tasks = remaining, plans = plans))
    }

    private fun completeOnce(task: DTask, now: Long): DTask = task.copy(
        isCompleted = true,
        isReminderActive = false,
        reminderAt = null,
        escalationLevel = 0,
        reminderEnabled = false,
        lastCompletedAt = now,
    )

    /** Clears step progress for a new occurrence or a reopened task. */
    private fun resetSteps(task: DTask): List<DTaskStep> =
        task.steps.map { it.copy(isDone = false, doneAt = null) }

    /** Moves pending reminders of newly unblocked tasks to now. */
    private fun triggerDependents(completedTaskId: Long, now: Long, tasks: List<DTask>): List<DTask> {
        val specs = tasks.associate { it.id to it.toSpec() }
        return tasks.map { candidate ->
            if (candidate.id == completedTaskId || completedTaskId !in candidate.dependsOnTaskIds) return@map candidate
            if (candidate.isOnceDone() || !candidate.reminderEnabled || candidate.channels == 0) return@map candidate
            val reminderAt = candidate.reminderAt ?: return@map candidate
            if (candidate.isReminderActive || reminderAt <= now) return@map candidate
            if (!DependencyRules.isSatisfied(candidate.dependsOnTaskIds, specs)) return@map candidate
            candidate.copy(reminderAt = now)
        }
    }

    /** True when all prerequisites are done or no longer exist. */
    fun isDependencySatisfied(task: DTask): Boolean {
        if (task.dependsOnTaskIds.isEmpty()) return true
        val specs = data.tasks.associate { it.id to it.toSpec() }
        return DependencyRules.isSatisfied(task.dependsOnTaskIds, specs)
    }

    /** Precomputes dependency satisfaction for all tasks in one pass (used by the task list). */
    fun dependencySatisfaction(): Map<Long, Boolean> {
        val specs = data.tasks.associate { it.id to it.toSpec() }
        return data.tasks.associate { it.id to DependencyRules.isSatisfied(it.dependsOnTaskIds, specs) }
    }

    /** Marks a one-time task as done or open again. Recurring tasks use [completeTask]. */
    fun setTaskCompleted(taskId: Long, completed: Boolean, now: Long = System.currentTimeMillis()) {
        val task = data.tasks.firstOrNull { it.id == taskId } ?: return
        if (task.recurrence != RecurrenceType.ONCE) return
        if (task.isCompleted == completed) return
        val updated = if (completed) {
            completeOnce(task, now)
        } else {
            task.copy(
                isCompleted = false,
                isReminderActive = false,
                reminderAt = null,
                escalationLevel = 0,
                steps = resetSteps(task),
            )
        }
        val tasks = data.tasks.map { if (it.id == taskId) updated else it }
        update(data.copy(tasks = if (completed) triggerDependents(taskId, now, tasks) else tasks))
    }

    /** Quick completion: closes one-time tasks and rolls recurring tasks to their next occurrence. */
    fun completeTask(taskId: Long, now: Long = System.currentTimeMillis()) {
        val task = data.tasks.firstOrNull { it.id == taskId } ?: return
        val updated = if (task.recurrence == RecurrenceType.ONCE) {
            if (task.isCompleted) return
            completeOnce(task, now)
        } else {
            completeRecurring(task, now)
        }
        val tasks = data.tasks.map { if (it.id == taskId) updated else it }
        update(data.copy(tasks = triggerDependents(taskId, now, tasks)))
    }

    /** Marks the next open step; the last step completes the task. Returns true if the task completed. */
    fun completeNextStep(taskId: Long, now: Long = System.currentTimeMillis()): Boolean {
        val task = data.tasks.firstOrNull { it.id == taskId } ?: return false
        if (task.isOnceDone() || task.steps.isEmpty()) return false
        val nextIndex = task.steps.indexOfFirst { !it.isDone }
        if (nextIndex < 0) return false
        val updatedSteps = task.steps.mapIndexed { index, step ->
            if (index == nextIndex) step.copy(isDone = true, doneAt = now) else step
        }
        if (updatedSteps.any { !it.isDone }) {
            update(data.copy(tasks = data.tasks.map { if (it.id == taskId) it.copy(steps = updatedSteps) else it }))
            return false
        }
        val withSteps = task.copy(steps = updatedSteps)
        val completed = if (withSteps.recurrence == RecurrenceType.ONCE) {
            completeOnce(withSteps, now)
        } else {
            completeRecurring(withSteps, now)
        }
        val tasks = data.tasks.map { if (it.id == taskId) completed else it }
        update(data.copy(tasks = triggerDependents(taskId, now, tasks)))
        return true
    }

    private fun completeRecurring(task: DTask, now: Long): DTask {
        val zone = ZoneId.systemDefault()
        val zdt = Instant.ofEpochMilli(now).atZone(zone)
        val today = zdt.toLocalDate()
        val nextDate = RecurrenceCalculator.nextOccurrenceAfter(task.toSpec(), today)
        val timeMinute = task.reminderTimeMinute
            ?: task.reminderAt?.let { minuteOfDay(it, zone) }
            ?: (zdt.hour * 60 + zdt.minute)
        val remindersWanted = task.reminderEnabled && task.channels != 0
        val nextAt = if (nextDate != null && remindersWanted) {
            nextDate.atTime(timeMinute / 60, timeMinute % 60).atZone(zone).toInstant().toEpochMilli()
        } else {
            null
        }
        return task.copy(
            isCompleted = false,
            isReminderActive = false,
            reminderAt = nextAt,
            reminderTimeMinute = timeMinute,
            escalationLevel = 0,
            lastCompletedAt = now,
            reminderEnabled = remindersWanted,
            steps = resetSteps(task),
        )
    }

    /** Copies a task with the " (Kopie)" suffix and moves a past reminder to the next free slot. */
    fun duplicateTask(taskId: Long, now: Long = System.currentTimeMillis()): Long? {
        val task = data.tasks.firstOrNull { it.id == taskId } ?: return null
        val zone = ZoneId.systemDefault()
        var reminderAt = task.reminderAt
        var reminderTimeMinute = task.reminderTimeMinute
        val reminderEnabled = task.reminderEnabled && !task.isOnceDone()
        if (reminderEnabled && reminderAt != null && reminderAt <= now) {
            val zdt = Instant.ofEpochMilli(reminderAt).atZone(zone)
            val (day, minute) = TaskRules.futureReminderSlot(
                LocalDateTime.now(zone),
                zdt.toLocalDate().toEpochDay(),
                zdt.hour * 60 + zdt.minute,
            )
            reminderAt = LocalDate.ofEpochDay(day).atTime(minute / 60, minute % 60)
                .atZone(zone).toInstant().toEpochMilli()
            reminderTimeMinute = minute
        }
        val existingIds = data.tasks.map { it.id }.toSet()
        val copy = task.copy(
            id = nextId(),
            name = TaskRules.duplicateName(task.name),
            createdAt = now,
            startDateEpochDay = LocalDate.now(zone).toEpochDay(),
            reminderEnabled = reminderEnabled,
            reminderAt = if (reminderEnabled) reminderAt else null,
            reminderTimeMinute = reminderTimeMinute,
            isReminderActive = false,
            escalationLevel = 0,
            isCompleted = false,
            lastCompletedAt = null,
            steps = task.steps.mapIndexed { index, step ->
                step.copy(id = index + 1L, sortOrder = index, isDone = false, doneAt = null)
            },
            dependsOnTaskIds = task.dependsOnTaskIds.filter { it in existingIds }.distinct(),
        )
        update(data.copy(tasks = data.tasks + copy))
        return copy.id
    }

    /** Filters and sorts tasks like the Android task list (filter, search, open first, priority). */
    fun filterTasks(
        filter: TaskFilter,
        query: String = "",
        now: Long = System.currentTimeMillis(),
    ): List<DTask> {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val categoriesById = data.categories.associateBy { it.id }
        fun isOnceDone(task: DTask): Boolean = task.isOnceDone()
        fun isDueToday(task: DTask): Boolean = TaskRules.isDueToday(
            task.reminderAt, task.isReminderActive, isOnceDone(task), dayStart, dayEnd,
        )
        fun isOverdue(task: DTask): Boolean = TaskRules.isOverdue(
            task.reminderAt, isOnceDone(task), dayStart, task.isReminderActive,
        )
        val openTasks = data.tasks.filter { !isOnceDone(it) }
        val selected = when (filter) {
            TaskFilter.ALL -> data.tasks
            TaskFilter.OPEN -> openTasks
            TaskFilter.TODAY -> openTasks.filter(::isDueToday)
            TaskFilter.OVERDUE -> openTasks.filter(::isOverdue)
            TaskFilter.DONE -> data.tasks.filter(::isOnceDone)
        }
        val q = query.trim().lowercase()
        return selected.asSequence()
            .filter { task ->
                if (q.isEmpty()) return@filter true
                val categoryName = categoriesById[task.categoryId]?.name.orEmpty()
                task.name.lowercase().contains(q) ||
                    task.description.lowercase().contains(q) ||
                    task.tags.any { it.lowercase().contains(q) } ||
                    categoryName.lowercase().contains(q)
            }
            .sortedWith(
                compareBy<DTask> { it.recurrence == RecurrenceType.ONCE && it.isCompleted }
                    .thenByDescending { it.priority.ordinal }
                    .thenBy { it.reminderAt ?: Long.MAX_VALUE }
                    .thenBy { it.name.lowercase() },
            )
            .toList()
    }

    // ---------------------------------------------------------------------------------------------
    // Task reminders (fire only while the Windows app is running)
    // ---------------------------------------------------------------------------------------------

    /**
     * Pending task reminders that are due now and not inside their quiet window. Reminders that
     * fall into quiet hours stay pending and fire after the quiet window ends.
     */
    fun dueTaskReminders(now: Long = System.currentTimeMillis()): List<DTask> {
        val zone = ZoneId.systemDefault()
        val minuteOfDay = minuteOfDay(now, zone)
        val appSettings = data.settings.toDomain()
        return data.tasks.asSequence()
            .filter { task ->
                if (task.isOnceDone()) return@filter false
                if (!task.reminderEnabled || task.channels == 0) return@filter false
                val reminderAt = task.reminderAt ?: return@filter false
                if (task.isReminderActive || reminderAt > now) return@filter false
                val window = QuietHours.resolve(
                    task.quietHoursMode,
                    task.quietStartMinute,
                    task.quietEndMinute,
                    appSettings,
                )
                !(window.enabled && QuietHours.isQuiet(minuteOfDay, window.startMinute, window.endMinute))
            }
            .sortedBy { it.reminderAt }
            .toList()
    }

    /** Moves a due reminder into the active state (so it shows as due without firing again). */
    fun fireTaskReminder(taskId: Long, now: Long = System.currentTimeMillis()): DTask? {
        val task = data.tasks.firstOrNull { it.id == taskId } ?: return null
        if (task.isOnceDone() || !task.reminderEnabled) return null
        val reminderAt = task.reminderAt ?: return null
        if (task.isReminderActive || reminderAt > now) return null
        if (!isDependencySatisfied(task)) {
            val retryAt = now + DEPENDENCY_RETRY_MILLIS
            val waiting = task.copy(reminderAt = retryAt)
            update(data.copy(tasks = data.tasks.map { if (it.id == taskId) waiting else it }))
            return null
        }
        val updated = task.copy(reminderAt = null, isReminderActive = true)
        update(data.copy(tasks = data.tasks.map { if (it.id == taskId) updated else it }))
        return updated
    }

    /** Snoozes an active task reminder with the same escalation table as the Android app. */
    fun snoozeTaskReminder(taskId: Long, now: Long = System.currentTimeMillis()) {
        val task = data.tasks.firstOrNull { it.id == taskId } ?: return
        if (!task.isReminderActive || task.isOnceDone()) return
        val effective = EscalationPolicy.effectiveLevel(task.escalationLevel, task.maxEscalation)
        val decision = EscalationPolicy.snooze(effective, task.maxEscalation)
        val nextAt = now + decision.delayMinutes * 60_000L
        val updated = task.copy(
            reminderAt = nextAt,
            isReminderActive = false,
            reminderEnabled = true,
            escalationLevel = decision.nextLevel,
        )
        update(data.copy(tasks = data.tasks.map { if (it.id == taskId) updated else it }))
    }

    // ---------------------------------------------------------------------------------------------
    // Routines and check-ins
    // ---------------------------------------------------------------------------------------------

    fun saveRoutine(routine: DRoutine, now: Long = System.currentTimeMillis()): RoutineError? {
        val cleanName = routine.name.trim()
        if (cleanName.isEmpty()) return RoutineError.EMPTY_NAME
        val mask = RhythmCalculator.normalizeMask(routine.daysMask)
        if (mask == 0) return RoutineError.INVALID_DAYS
        if (routine.startMinute !in 0..1439 || routine.durationMinutes !in 5..600) return RoutineError.INVALID_VALUES
        val existing = if (routine.id != 0L) {
            data.routines.firstOrNull { it.id == routine.id } ?: return RoutineError.NOT_FOUND
        } else {
            null
        }
        val categoryId = routine.categoryId?.takeIf { id -> data.categories.any { it.id == id } }
        val clean = routine.copy(
            id = existing?.id ?: nextId(),
            name = cleanName.take(80),
            daysMask = mask,
            categoryId = categoryId,
            notes = routine.notes.trim().take(600),
            createdAt = existing?.createdAt ?: now,
            // Routine reminders are Android-only; the Windows app uses check-ins.
            reminderEnabled = false,
            reminderLeadMinutes = 0,
            channels = ReminderChannels.NOTIFICATION,
            reminderAt = null,
            reminderDay = null,
            isReminderActive = false,
            escalationLevel = 0,
        )
        update(
            data.copy(
                routines = if (existing == null) data.routines + clean else data.routines.map { if (it.id == clean.id) clean else it },
            ),
        )
        return null
    }

    fun deleteRoutine(id: Long) {
        if (data.routines.none { it.id == id }) return
        update(
            data.copy(
                routines = data.routines.filterNot { it.id == id },
                checkins = data.checkins.filterNot { it.routineId == id },
            ),
        )
    }

    /** Toggles the check-in for one routine on one day (today or a past day). */
    fun toggleCheckin(routineId: Long, epochDay: Long, now: Long = System.currentTimeMillis()) {
        if (data.routines.none { it.id == routineId }) return
        val todayEpoch = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        if (epochDay > todayEpoch) return
        val existing = data.checkins.firstOrNull { it.routineId == routineId && it.epochDay == epochDay }
        val newCheckins = if (existing != null) {
            data.checkins.filterNot { it.routineId == routineId && it.epochDay == epochDay }
        } else {
            data.checkins + DCheckIn(routineId = routineId, epochDay = epochDay, completedAt = now)
        }
        update(data.copy(checkins = newCheckins))
    }

    fun checkedEpochDays(routineId: Long): Set<Long> =
        data.checkins.filter { it.routineId == routineId }.map { it.epochDay }.toSet()

    fun checkedRoutineIds(epochDay: Long): Set<Long> =
        data.checkins.filter { it.epochDay == epochDay }.map { it.routineId }.toSet()

    // ---------------------------------------------------------------------------------------------
    // Documents
    // ---------------------------------------------------------------------------------------------

    fun saveDocument(document: DDocument, now: Long = System.currentTimeMillis()): DocumentError? {
        val cleanTitle = document.title.trim()
        if (cleanTitle.isEmpty()) return DocumentError.EMPTY_TITLE
        val existing = if (document.id != 0L) {
            data.documents.firstOrNull { it.id == document.id } ?: return DocumentError.NOT_FOUND
        } else {
            null
        }
        val clean = document.copy(
            id = existing?.id ?: nextId(),
            title = cleanTitle.take(120),
            sender = document.sender.trim().take(120),
            recipient = document.recipient.trim().take(120),
            reference = document.reference.trim().take(120),
            notes = document.notes.trim().take(4000),
            tags = document.tags.map { it.trim().removePrefix("#").trim().take(40) }
                .filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(20),
            ocrText = document.ocrText.take(20000),
            filePath = document.filePath?.trim()?.takeIf { it.isNotEmpty() },
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        update(
            data.copy(
                documents = if (existing == null) data.documents + clean else data.documents.map { if (it.id == clean.id) clean else it },
            ),
        )
        return null
    }

    fun deleteDocument(id: Long) {
        if (data.documents.none { it.id == id }) return
        update(data.copy(documents = data.documents.filterNot { it.id == id }))
    }

    /** Filters documents by search query, status and due state (all open lists, newest first). */
    fun filterDocuments(
        query: String = "",
        status: DocumentStatus? = null,
        dueFilter: DueFilter = DueFilter.ALL,
        todayEpochDay: Long,
    ): List<DDocument> {
        val q = query.trim().lowercase().removePrefix("#")
        return data.documents.asSequence()
            .filter { doc ->
                if (status != null && doc.status != status) return@filter false
                when (dueFilter) {
                    DueFilter.ALL -> true
                    DueFilter.DUE -> DocumentDueRules.isDueToday(doc.dueDateEpochDay, doc.status, todayEpochDay)
                    DueFilter.OVERDUE -> DocumentDueRules.isOverdue(doc.dueDateEpochDay, doc.status, todayEpochDay)
                }
            }
            .filter { doc ->
                if (q.isEmpty()) return@filter true
                doc.title.lowercase().contains(q) ||
                    doc.sender.lowercase().contains(q) ||
                    doc.recipient.lowercase().contains(q) ||
                    doc.reference.lowercase().contains(q) ||
                    doc.notes.lowercase().contains(q) ||
                    doc.ocrText.lowercase().contains(q) ||
                    doc.tags.any { it.lowercase().contains(q) }
            }
            .sortedWith(compareByDescending<DDocument> { it.createdAt }.thenByDescending { it.id })
            .toList()
    }

    // ---------------------------------------------------------------------------------------------
    // Plans
    // ---------------------------------------------------------------------------------------------

    fun savePlan(
        name: String,
        mode: PlanMode,
        span: WeekSpan,
        taskIds: Collection<Long>,
        now: Long = System.currentTimeMillis(),
    ): Long? {
        val validIds = taskIds.filter { id -> data.tasks.any { it.id == id } }.distinct()
        if (validIds.isEmpty()) return null
        val id = nextId()
        val plan = DPlan(
            id = id,
            name = name.trim().ifBlank { defaultPlanName(mode, span) }.take(80),
            mode = mode,
            startYear = span.start.year,
            startWeek = span.start.week,
            endYear = span.end.year,
            endWeek = span.end.week,
            createdAt = now,
            taskIds = validIds,
        )
        update(data.copy(plans = data.plans + plan))
        return id
    }

    fun deletePlan(planId: Long) {
        if (data.plans.none { it.id == planId }) return
        update(data.copy(plans = data.plans.filterNot { it.id == planId }))
    }

    fun planSpan(plan: DPlan): WeekSpan? = runCatching {
        WeekSpan(WeekRef(plan.startYear, plan.startWeek), WeekRef(plan.endYear, plan.endWeek))
    }.getOrNull()

    fun planAnalysis(plan: DPlan): PlanningAnalysis? {
        val span = planSpan(plan) ?: return null
        val tasks = plan.taskIds.mapNotNull { id -> data.tasks.firstOrNull { it.id == id }?.toSpec() }
        return PlanningEngine.analyzePeriod(tasks, data.categories.map { it.toSpec() }, span)
    }

    private fun defaultPlanName(mode: PlanMode, span: WeekSpan): String {
        val weeks = if (span.start.week == span.end.week) {
            "KW ${span.start.week}"
        } else {
            "KW ${span.start.week}–${span.end.week}"
        }
        return if (mode == PlanMode.EARLIEST) "Berechnet ab $weeks" else "Plan $weeks"
    }

    // ---------------------------------------------------------------------------------------------
    // Glucose diary
    // ---------------------------------------------------------------------------------------------

    fun addManualReading(input: String, note: String, now: Long = System.currentTimeMillis()): AddReadingOutcome {
        val mgDl = GlucoseCalculator.parseInputToMgDl(input, data.glucoseSettings.unit)
            ?: return AddReadingOutcome.Invalid
        val id = nextId()
        val reading = DReading(
            id = id,
            valueMgDl = mgDl,
            timestamp = now,
            source = GlucoseSource.MANUAL,
            externalId = null,
            note = note.trim().take(500),
            createdAt = now,
        )
        data = data.copy(readings = data.readings + reading)
        persist()
        return AddReadingOutcome.Added(id)
    }

    fun deleteReading(id: Long) {
        if (data.readings.none { it.id == id }) return
        update(data.copy(readings = data.readings.filterNot { it.id == id }, alarmState = DAlarmState()))
    }

    fun deleteAllReadings() {
        if (data.readings.isEmpty() && data.alarmState == DAlarmState()) return
        update(data.copy(readings = emptyList(), alarmState = DAlarmState()))
    }

    fun latestReading(): DReading? =
        data.readings.maxWithOrNull(compareBy<DReading> { it.timestamp }.thenBy { it.id })

    fun readingsDescending(): List<DReading> =
        data.readings.sortedWith(compareByDescending<DReading> { it.timestamp }.thenByDescending { it.id })

    fun importCsv(content: String, now: Long = System.currentTimeMillis()): CsvImportSummary {
        val parsed = GlucoseCsv.parse(content)
        if (parsed.rows.isEmpty()) return CsvImportSummary(skipped = parsed.skipped, errors = parsed.errors)
        val existingIds = data.readings.mapNotNull { it.externalId }.toMutableSet()
        val existingKeys = data.readings.map { readingKey(it.timestamp, it.valueMgDl, it.note) }.toMutableSet()
        var next = nextId()
        val newReadings = mutableListOf<DReading>()
        var duplicates = 0
        for (row in parsed.rows) {
            val key = readingKey(row.timestamp, row.valueMgDl, row.note)
            if (row.externalId in existingIds || key in existingKeys) {
                duplicates++
                continue
            }
            existingIds += row.externalId
            existingKeys += key
            newReadings += DReading(
                id = next++,
                valueMgDl = row.valueMgDl,
                timestamp = row.timestamp,
                source = GlucoseSource.CSV,
                externalId = row.externalId,
                note = row.note,
                createdAt = now,
            )
        }
        if (newReadings.isNotEmpty()) update(data.copy(readings = data.readings + newReadings))
        return CsvImportSummary(
            imported = newReadings.size,
            duplicates = duplicates,
            skipped = parsed.skipped,
            errors = parsed.errors,
        )
    }

    // Dedupe key across manual and CSV readings: same second, same rounded mg/dL value and note.
    private fun readingKey(timestamp: Long, valueMgDl: Double, note: String): String =
        "${timestamp / 1000L}|${valueMgDl.roundToInt()}|${note.trim()}"

    fun exportCsv(): String = GlucoseCsv.export(
        rows = data.readings.map { GlucoseExportRow(it.timestamp, it.valueMgDl, it.note) },
        unit = data.glucoseSettings.unit,
    )

    /** Validates and stores diabetes preferences. The caller re-evaluates alarms afterwards. */
    fun saveGlucoseSettings(settings: DiabetesSettings): DiabetesSettingsError? {
        GlucoseCalculator.validateSettings(settings)?.let { return it }
        update(
            data.copy(
                glucoseSettings = settings.toDto(),
                alarmState = if (settings.alarmsEnabled) data.alarmState else DAlarmState(),
            ),
        )
        return null
    }

    /** Runs the shared alarm state machine and returns whether the UI should alert the user. */
    fun evaluateGlucoseAlarm(now: Long = System.currentTimeMillis()): GlucoseAlarmDecision {
        val latest = latestReading()
        val decision = GlucoseAlarmEvaluator.evaluate(
            valueMgDl = latest?.valueMgDl,
            readingTimestamp = latest?.timestamp,
            settings = data.glucoseSettings.toDomain(),
            previous = data.alarmState.toDomain(),
            now = now,
        )
        val newState = DAlarmState(
            lastAlertLevel = decision.state.lastAlertLevel,
            lastAlertAt = decision.state.lastAlertAt,
        )
        if (newState != data.alarmState) update(data.copy(alarmState = newState))
        return decision
    }

    /** Restarts the alarm repeat cooldown after the user acknowledged the alert. */
    fun acknowledgeGlucoseAlarm(now: Long = System.currentTimeMillis()) {
        val state = data.alarmState
        if (state.lastAlertLevel == null || state.lastAlertAt == now) return
        update(data.copy(alarmState = state.copy(lastAlertAt = now)))
    }

    fun glucoseStats(days: Int, now: Long = System.currentTimeMillis()): GlucoseStats {
        val start = now - days * 24L * 60L * 60L * 1000L
        return GlucoseCalculator.stats(
            readings = data.readings.map { it.toPoint() },
            startMillis = start,
            endMillis = now,
            settings = data.glucoseSettings.toDomain(),
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Authority mail (Amtspost): profile, bank statement inbox, package generation
    // ---------------------------------------------------------------------------------------------

    fun saveApplicantProfile(profile: DApplicantProfile) {
        update(
            data.copy(
                applicantProfile = profile.copy(
                    fullName = profile.fullName.trim().take(140),
                    street = profile.street.trim().take(140),
                    postalCode = profile.postalCode.trim().take(20),
                    city = profile.city.trim().take(80),
                    email = profile.email.trim().take(140),
                    phone = profile.phone.trim().take(60),
                    place = profile.place.trim().take(80),
                ),
            ),
        )
    }

    fun saveBehoerdenpostSettings(settings: DBehoerdenpostSettings) {
        update(
            data.copy(
                behoerdenpostSettings = settings.copy(
                    inboxFolder = settings.inboxFolder.trim().take(1000),
                    lastScanImported = settings.lastScanImported.coerceAtLeast(0),
                ),
            ),
        )
    }

    fun behoerdenpostDir(): Path = dataDirectory().resolve("behoerdenpost")
    fun bankStatementDir(): Path = behoerdenpostDir().resolve("kontoauszuege")
    fun packagesDir(): Path = behoerdenpostDir().resolve("pakete")

    fun applicantProfile(): ApplicantProfile = with(data.applicantProfile) {
        ApplicantProfile(fullName, street, postalCode, city, email, phone, place.ifBlank { city })
    }

    fun importBankStatements(
        files: List<Path>,
        source: String = "MANUAL",
        now: Long = System.currentTimeMillis(),
    ): BankImportSummary {
        if (files.isEmpty()) return BankImportSummary()
        var imported = 0
        var duplicates = 0
        var skipped = 0
        val errors = mutableListOf<String>()
        val existingHashes = data.bankStatements.mapTo(mutableSetOf()) { it.sha256 }
        val newStatements = data.bankStatements.toMutableList()
        var next = nextId()
        for (file in files) {
            val name = file.fileName?.toString().orEmpty()
            try {
                if (name.isBlank() || !Files.isRegularFile(file) || !BankStatementParser.isSupported(name)) {
                    skipped++
                    errors += "$name: Dateityp wird nicht unterstützt."
                    continue
                }
                val size = Files.size(file)
                if (size <= 0L || size > SubmissionPackageBuilder.MAX_ATTACHMENT_BYTES) {
                    skipped++
                    errors += "$name: Datei ist leer oder größer als 25 MB."
                    continue
                }
                val bytes = Files.readAllBytes(file)
                val hash = sha256Hex(bytes)
                if (hash in existingHashes) {
                    duplicates++
                    continue
                }
                val safeName = SubmissionPackageBuilder.sanitizeFileName(name)
                val storedName = "${hash.take(16)}_$safeName"
                val dir = bankStatementDir()
                Files.createDirectories(dir)
                Files.write(dir.resolve(storedName), bytes)
                val parsed = BankStatementParser.parse(name, bytes)
                newStatements += DBankStatement(
                    id = next++,
                    fileName = safeName,
                    storedName = storedName,
                    sha256 = hash,
                    format = parsed.format.name,
                    bank = parsed.bank,
                    account = parsed.account,
                    periodFromEpochDay = parsed.periodFromEpochDay,
                    periodToEpochDay = parsed.periodToEpochDay,
                    transactionCount = parsed.transactionCount,
                    creditsCents = parsed.creditsCents,
                    debitsCents = parsed.debitsCents,
                    currency = parsed.currency,
                    source = source,
                    importedAt = now,
                    sizeBytes = size,
                    warning = parsed.warnings.joinToString(" "),
                )
                existingHashes += hash
                imported++
            } catch (error: Exception) {
                skipped++
                errors += "$name: ${error.message ?: error.javaClass.simpleName}"
            }
        }
        if (imported > 0) update(data.copy(bankStatements = newStatements))
        return BankImportSummary(imported, duplicates, skipped, errors)
    }

    fun scanBankInbox(now: Long = System.currentTimeMillis()): BankImportSummary {
        val folderText = data.behoerdenpostSettings.inboxFolder
        if (folderText.isBlank()) return BankImportSummary()
        val folder = Paths.get(folderText)
        if (!Files.isDirectory(folder)) {
            val message = "Bankordner nicht gefunden: $folderText"
            return BankImportSummary(skipped = 1, errors = listOf(message))
        }
        val files = try {
            Files.newDirectoryStream(folder).use { stream ->
                stream.filter { Files.isRegularFile(it) && BankStatementParser.isSupported(it.fileName.toString()) }
                    .sortedBy { it.fileName.toString().lowercase() }
            }
        } catch (error: Exception) {
            return BankImportSummary(skipped = 1, errors = listOf("Bankordner konnte nicht gelesen werden: ${error.message ?: error.javaClass.simpleName}"))
        }
        val summary = importBankStatements(files, "FOLDER", now)
        val settings = data.behoerdenpostSettings
        if (settings.lastScanAt != now || settings.lastScanImported != summary.imported) {
            update(data.copy(behoerdenpostSettings = settings.copy(lastScanAt = now, lastScanImported = summary.imported)))
        }
        return summary
    }

    fun deleteBankStatement(id: Long) {
        val statement = data.bankStatements.firstOrNull { it.id == id } ?: return
        runCatching { Files.deleteIfExists(bankStatementDir().resolve(statement.storedName)) }
        update(data.copy(bankStatements = data.bankStatements.filterNot { it.id == id }))
    }

    fun createSubmissionPackage(
        templateId: String,
        authorityId: String,
        subject: String,
        body: String,
        reference: String,
        statementIds: Collection<Long>,
        extraFiles: List<Path> = emptyList(),
        customName: String = "",
        customAddress: String = "",
        customUrl: String = "",
        english: Boolean = false,
        now: Long = System.currentTimeMillis(),
        dateEpochDay: Long = LocalDate.now().toEpochDay(),
    ): SubmissionPackageOutcome {
        val template = ApplicationCatalog.template(templateId)
        val catalogAuthority = ApplicationCatalog.authority(authorityId)
        val isCustom = catalogAuthority.id == "custom"
        val authorityName = if (isCustom) customName.trim() else catalogAuthority.name
        val authorityAddress = if (isCustom) customAddress.trim() else catalogAuthority.address
        val channel = if (isCustom) ContactChannel.CUSTOM else catalogAuthority.channel
        val officialUrl = when {
            isCustom -> customUrl.trim()
            catalogAuthority.id == template.authorityId -> ApplicationCatalog.officialUrlFor(template, catalogAuthority)
            else -> catalogAuthority.url
        }
        val selected = statementIds.distinct().mapNotNull { id -> data.bankStatements.firstOrNull { it.id == id } }
        val attachments = mutableListOf<PackageAttachment>()
        val metadata = mutableListOf<String>()
        val readErrors = mutableListOf<String>()
        for (statement in selected) {
            val file = bankStatementDir().resolve(statement.storedName)
            if (!Files.isRegularFile(file)) {
                readErrors += "${statement.fileName}: gespeicherte Datei fehlt."
                continue
            }
            runCatching { Files.readAllBytes(file) }.onSuccess { bytes ->
                attachments += PackageAttachment(statement.fileName, bytes, if (english) "Bank statement" else "Kontoauszug")
                val period = StatementSummaryText.of(statement)
                val details = buildList {
                    if (statement.bank.isNotBlank()) add(statement.bank)
                    if (statement.account.isNotBlank()) add(statement.account)
                    if (period.isNotBlank()) add(period)
                    if (statement.transactionCount > 0) add(if (english) "${statement.transactionCount} transactions" else "${statement.transactionCount} Buchungen")
                    add(formatBytes(statement.sizeBytes))
                }.joinToString(" · ")
                metadata += "${statement.fileName}: $details"
            }.onFailure { error ->
                readErrors += "${statement.fileName}: ${error.message ?: error.javaClass.simpleName}"
            }
        }
        val extras = mutableListOf<PackageAttachment>()
        for (file in extraFiles) {
            val name = file.fileName?.toString().orEmpty()
            try {
                if (!Files.isRegularFile(file)) {
                    readErrors += "$name: Datei nicht gefunden."
                    continue
                }
                if (Files.size(file) > SubmissionPackageBuilder.MAX_ATTACHMENT_BYTES) {
                    readErrors += "$name: größer als 25 MB."
                    continue
                }
                extras += PackageAttachment(name, Files.readAllBytes(file), if (english) "Attachment" else "Anlage")
            } catch (error: Exception) {
                readErrors += "$name: ${error.message ?: error.javaClass.simpleName}"
            }
        }
        if (readErrors.isNotEmpty()) return SubmissionPackageOutcome.Failure(readErrors)
        val profile = applicantProfile()
        val request = PackageRequest(
            profile = profile,
            authorityName = authorityName,
            authorityAddress = authorityAddress,
            channel = channel,
            officialUrl = officialUrl,
            templateTitle = if (english) template.titleEn else template.titleDe,
            subject = subject.trim(),
            reference = reference.trim(),
            body = body.trim(),
            place = profile.place.ifBlank { profile.city },
            dateEpochDay = dateEpochDay,
            statements = attachments,
            extraAttachments = extras,
            statementMetadata = metadata,
            english = english,
        )
        val built = when (val result = SubmissionPackageBuilder.build(request)) {
            is PackageBuildResult.Failure -> return SubmissionPackageOutcome.Failure(result.errors)
            is PackageBuildResult.Success -> result.pkg
        }
        return try {
            val id = nextId()
            val stamp = LocalDateTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
            val packageDir = packagesDir().resolve("${stamp}_${template.id}_$id")
            Files.createDirectories(packageDir)
            val pdfPath = packageDir.resolve(built.letterFileName)
            Files.write(pdfPath, built.letterPdf)
            for (attachment in built.attachments) {
                Files.write(packageDir.resolve(attachment.fileName), attachment.bytes)
            }
            Files.writeString(packageDir.resolve(built.manifestFileName), built.manifestText)
            val log = DSubmissionLog(
                id = id,
                createdAt = now,
                authorityId = catalogAuthority.id,
                authorityName = authorityName,
                templateId = template.id,
                subject = subject.trim(),
                channel = channel.name,
                officialUrl = built.officialUrl,
                packageDir = packageDir.toString(),
                pdfPath = pdfPath.toString(),
                fileNames = listOf(built.letterFileName) + built.attachments.map { it.fileName },
                status = "PREPARED",
            )
            update(data.copy(submissions = data.submissions + log))
            SubmissionPackageOutcome.Success(log, packageDir.toString(), pdfPath.toString(), built.instructions, built.warnings)
        } catch (error: Exception) {
            SubmissionPackageOutcome.Failure(listOf("Paket konnte nicht gespeichert werden: ${error.message ?: error.javaClass.simpleName}"))
        }
    }

    fun markSubmissionSubmitted(
        id: Long,
        submitted: Boolean,
        reference: String = "",
        now: Long = System.currentTimeMillis(),
    ) {
        val existing = data.submissions.firstOrNull { it.id == id } ?: return
        val updated = existing.copy(
            status = if (submitted) "SUBMITTED" else "PREPARED",
            submittedAt = if (submitted) existing.submittedAt ?: now else null,
            reference = reference.trim().take(160),
        )
        update(data.copy(submissions = data.submissions.map { if (it.id == id) updated else it }))
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private object StatementSummaryText {
        fun of(statement: DBankStatement): String {
            val from = statement.periodFromEpochDay
            val to = statement.periodToEpochDay
            return when {
                from != null && to != null && from == to -> formatGermanDate(from)
                from != null && to != null -> "${formatGermanDate(from)} – ${formatGermanDate(to)}"
                from != null -> "ab ${formatGermanDate(from)}"
                to != null -> "bis ${formatGermanDate(to)}"
                else -> ""
            }
        }

        private fun formatGermanDate(epochDay: Long): String {
            val date = LocalDate.ofEpochDay(epochDay)
            return "%02d.%02d.%04d".format(date.dayOfMonth, date.monthValue, date.year)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Settings and backups
    // ---------------------------------------------------------------------------------------------

    fun saveAppSettings(settings: DSettings) {
        update(
            data.copy(
                settings = settings.copy(
                    quietStartMinute = settings.quietStartMinute.coerceIn(0, 1439),
                    quietEndMinute = settings.quietEndMinute.coerceIn(0, 1439),
                    defaultMaxEscalation = settings.defaultMaxEscalation.coerceIn(0, 5),
                ),
            ),
        )
    }

    /** Writes a JSON backup copy of the current data. */
    fun exportBackup(target: Path): Boolean = runCatching {
        val absolute = target.toAbsolutePath()
        absolute.parent?.let { Files.createDirectories(it) }
        Files.writeString(absolute, encode())
    }.isSuccess

    /** Replaces all data with a valid backup file. Returns an error message, or null on success. */
    fun importBackup(source: Path): String? = try {
        val text = Files.readString(source)
        val element = json.parseToJsonElement(text)
        if (element !is JsonObject) {
            throw IllegalArgumentException("Ungültige Sicherungsdatei: JSON-Objekt erwartet.")
        }
        val schemaVersion = (element["schemaVersion"] as? JsonPrimitive)?.intOrNull
            ?: throw IllegalArgumentException("Ungültige Sicherungsdatei: schemaVersion fehlt.")
        if (schemaVersion != 1) {
            throw IllegalArgumentException("Nicht unterstützte Sicherungsversion: $schemaVersion.")
        }
        val contentKeys = listOf("categories", "tasks", "routines", "documents", "readings", "plans")
        if (contentKeys.none { it in element }) {
            throw IllegalArgumentException("Ungültige Sicherungsdatei: keine ZeitPlaner-Daten gefunden.")
        }
        val imported = normalize(json.decodeFromString<DesktopData>(element.toString()))
        update(imported)
        null
    } catch (e: Exception) {
        e.message ?: "Ungültige Sicherungsdatei."
    }

    companion object {
        const val MAX_STEPS = 30
        const val DEPENDENCY_RETRY_MILLIS = 15 * 60_000L

        fun defaultCategories(): List<DCategory> = DefaultCategories.ALL.map {
            DCategory(
                id = it.id,
                name = it.name,
                icon = it.icon,
                colorHex = it.colorHex,
                weeklyMinutes = it.weeklyMinutes,
                defaultMinutes = it.defaultMinutes,
                isDefault = it.isDefault,
                sortOrder = it.sortOrder,
            )
        }

        fun defaultData(): DesktopData = DesktopData(categories = defaultCategories())

        fun defaultDataDirectory(): Path {
            val override = System.getProperty("zeitplaner.dataDir")
            if (!override.isNullOrBlank()) return Paths.get(override)
            // Windows: %APPDATA%\ZeitPlaner
            val appData = System.getenv("APPDATA")
            if (!appData.isNullOrBlank()) return Paths.get(appData, "ZeitPlaner")
            val xdg = System.getenv("XDG_CONFIG_HOME")
            if (!xdg.isNullOrBlank()) return Paths.get(xdg, "zeitplaner")
            return Paths.get(System.getProperty("user.home"), ".zeitplaner")
        }

        fun defaultDataFile(): Path = defaultDataDirectory().resolve("zeitplaner.json")
    }
}
