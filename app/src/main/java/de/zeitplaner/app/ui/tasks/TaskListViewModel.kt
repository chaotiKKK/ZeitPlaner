package de.zeitplaner.app.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.zeitplaner.app.core.AppCoordinator
import de.zeitplaner.app.data.local.CategoryEntity
import de.zeitplaner.app.data.local.TaskDependencyEntity
import de.zeitplaner.app.data.local.TaskEntity
import de.zeitplaner.app.data.local.TaskStepEntity
import de.zeitplaner.app.data.local.toSpec
import de.zeitplaner.app.data.repository.TaskRepository
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.reminder.DependencyRules
import de.zeitplaner.app.domain.tasks.TaskRules
import de.zeitplaner.app.domain.voice.VoiceParser
import de.zeitplaner.app.ui.util.formatReminderShort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject

enum class TaskFilter {
    ALL,
    OPEN,
    TODAY,
    OVERDUE,
    DONE,
}

data class TaskRow(
    val task: TaskEntity,
    val category: CategoryEntity?,
    val dependencyCount: Int,
    val waitingForDependency: Boolean,
    val overdue: Boolean = false,
    val steps: List<TaskStepEntity> = emptyList(),
)

data class TaskListUiState(
    val rows: List<TaskRow> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val query: String = "",
    val filter: TaskFilter = TaskFilter.OPEN,
    val categoryFilterId: Long? = null,
    val totalCount: Int = 0,
    val totalOpen: Int = 0,
    val dueToday: Int = 0,
    val overdueCount: Int = 0,
    val doneCount: Int = 0,
)

sealed interface TaskListEvent {
    data class Message(val text: String) : TaskListEvent
    data object OpenVoiceEditor : TaskListEvent
}

private data class ListFilters(
    val query: String = "",
    val filter: TaskFilter = TaskFilter.OPEN,
    val categoryId: Long? = null,
)

@HiltViewModel
class TaskListViewModel @Inject constructor(
    private val repository: TaskRepository,
    private val coordinator: AppCoordinator,
) : ViewModel() {

    private val filters = MutableStateFlow(ListFilters())
    private val _events = MutableSharedFlow<TaskListEvent>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    val uiState: StateFlow<TaskListUiState> = combine(
        filters,
        repository.tasks,
        repository.categories,
        repository.dependencies,
        repository.taskSteps,
    ) { currentFilters, tasks, categories, dependencies, steps ->
        buildState(currentFilters, tasks, categories, dependencies, steps)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TaskListUiState(),
        )

    fun setQuery(query: String) {
        filters.value = filters.value.copy(query = query)
    }

    fun setFilter(filter: TaskFilter) {
        filters.value = filters.value.copy(filter = filter)
    }

    fun setCategoryFilter(categoryId: Long?) {
        filters.value = filters.value.copy(categoryId = categoryId)
    }

    fun resetFilters() {
        filters.value = ListFilters()
    }

    fun onVoiceCommand(text: String) {
        val categoryNames = uiState.value.categories.map { it.name }
        val draft = VoiceParser.parseTask(text, LocalDateTime.now(), categoryNames)
        coordinator.pendingVoiceDraft = draft
        _events.tryEmit(TaskListEvent.OpenVoiceEditor)
    }

    fun completeNextStep(taskId: Long) {
        viewModelScope.launch {
            val task = repository.getTask(taskId) ?: return@launch
            val completed = repository.completeNextStep(taskId)
            val message = if (completed) {
                val updated = repository.getTask(taskId)
                if (task.recurrence == RecurrenceType.ONCE) {
                    "Aufgabe erledigt: ${task.name}"
                } else {
                    val next = updated?.reminderAt
                    if (next != null) "Alle Schritte erledigt. Nächster Termin: ${formatReminderShort(next)}" else "Alle Schritte erledigt."
                }
            } else {
                "Schritt erledigt"
            }
            _events.tryEmit(TaskListEvent.Message(message))
        }
    }

    fun onToggle(task: TaskEntity) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            if (task.recurrence == RecurrenceType.ONCE) {
                val completed = !task.isCompleted
                repository.setTaskCompleted(task.id, completed, now)
                _events.tryEmit(
                    TaskListEvent.Message(
                        if (completed) "Erledigt: ${task.name}" else "Wieder geöffnet: ${task.name}",
                    ),
                )
            } else {
                repository.completeTask(task.id, now)
                val updated = repository.getTask(task.id)
                val next = updated?.reminderAt
                val message = if (next != null) {
                    "Erledigt. Nächster Termin: ${formatReminderShort(next)}"
                } else {
                    "Erledigt. Kein weiterer Termin geplant."
                }
                _events.tryEmit(TaskListEvent.Message(message))
            }
        }
    }

    private fun buildState(
        currentFilters: ListFilters,
        tasks: List<TaskEntity>,
        categories: List<CategoryEntity>,
        dependencies: List<TaskDependencyEntity>,
        steps: List<TaskStepEntity>,
    ): TaskListUiState {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        fun isOnceAndDone(task: TaskEntity): Boolean =
            TaskRules.isOnceDone(task.isCompleted, task.recurrence)

        fun isDueToday(task: TaskEntity): Boolean =
            TaskRules.isDueToday(task.reminderAt, task.isReminderActive, isOnceAndDone(task), dayStart, dayEnd)

        fun isOverdue(task: TaskEntity): Boolean =
            TaskRules.isOverdue(task.reminderAt, isOnceAndDone(task), dayStart, task.isReminderActive)

        val openTasks = tasks.filter { !isOnceAndDone(it) }
        val totalOpen = openTasks.size
        val dueToday = openTasks.count(::isDueToday)
        val overdueCount = openTasks.count(::isOverdue)
        val doneCount = tasks.count(::isOnceAndDone)

        val categoriesById = categories.associateBy { it.id }
        val effectiveCategoryId = currentFilters.categoryId?.takeIf { id -> categoriesById.containsKey(id) }
        val query = currentFilters.query.trim().lowercase()

        fun matches(task: TaskEntity): Boolean {
            if (effectiveCategoryId != null && task.categoryId != effectiveCategoryId) return false
            if (query.isEmpty()) return true
            val categoryName = categoriesById[task.categoryId]?.name.orEmpty()
            return task.name.lowercase().contains(query) ||
                task.description.lowercase().contains(query) ||
                task.tags.any { it.lowercase().contains(query) } ||
                categoryName.lowercase().contains(query)
        }

        val selectedByFilter = when (currentFilters.filter) {
            TaskFilter.ALL -> tasks
            TaskFilter.OPEN -> openTasks
            TaskFilter.TODAY -> openTasks.filter(::isDueToday)
            TaskFilter.OVERDUE -> openTasks.filter(::isOverdue)
            TaskFilter.DONE -> tasks.filter(::isOnceAndDone)
        }

        val specs = tasks.associate { it.id to it.toSpec() }
        val depsByTask = dependencies.groupBy({ it.taskId }, { it.dependsOnTaskId })
        val stepsByTask = steps.groupBy { it.taskId }

        val rows = selectedByFilter
            .filter(::matches)
            .map { task ->
                val dependencyIds = depsByTask[task.id].orEmpty()
                TaskRow(
                    task = task,
                    category = categoriesById[task.categoryId],
                    dependencyCount = dependencyIds.size,
                    waitingForDependency = dependencyIds.isNotEmpty() && !DependencyRules.isSatisfied(dependencyIds, specs),
                    overdue = isOverdue(task),
                    steps = stepsByTask[task.id].orEmpty(),
                )
            }
            .sortedWith(
                compareBy<TaskRow> { it.task.recurrence == RecurrenceType.ONCE && it.task.isCompleted }
                    .thenByDescending { it.task.priority.ordinal }
                    .thenBy { it.task.reminderAt ?: Long.MAX_VALUE }
                    .thenBy { it.task.name.lowercase() },
            )

        return TaskListUiState(
            rows = rows,
            categories = categories,
            query = currentFilters.query,
            filter = currentFilters.filter,
            categoryFilterId = effectiveCategoryId,
            totalCount = tasks.size,
            totalOpen = totalOpen,
            dueToday = dueToday,
            overdueCount = overdueCount,
            doneCount = doneCount,
        )
    }
}
