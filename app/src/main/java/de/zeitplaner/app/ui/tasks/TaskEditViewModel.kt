package de.zeitplaner.app.ui.tasks

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import de.zeitplaner.app.core.AppCoordinator
import de.zeitplaner.app.data.local.CategoryEntity
import de.zeitplaner.app.data.local.TaskDependencyEntity
import de.zeitplaner.app.data.local.TaskEntity
import de.zeitplaner.app.data.local.TaskStepEntity
import de.zeitplaner.app.data.repository.SettingsRepository
import de.zeitplaner.app.data.repository.TaskRepository
import de.zeitplaner.app.data.repository.TaskSaveResult
import de.zeitplaner.app.data.repository.TaskSaveError
import de.zeitplaner.app.domain.model.Priority
import de.zeitplaner.app.domain.model.QuietHoursMode
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.model.ReminderChannels
import de.zeitplaner.app.domain.planner.WeekListParser
import de.zeitplaner.app.domain.reminder.DependencyRules
import de.zeitplaner.app.domain.tasks.TaskRules
import de.zeitplaner.app.domain.voice.ParsedTaskDraft
import de.zeitplaner.app.domain.voice.VoiceParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject

data class TaskStepDraft(
    val id: Long = 0L,
    val title: String = "",
    val estimatedMinutesText: String = "10",
    val isDone: Boolean = false,
    val doneAt: Long? = null,
)

data class TaskEditUiState(
    val isLoading: Boolean = true,
    val isEditing: Boolean = false,
    val taskId: Long = 0L,
    val name: String = "",
    val categoryId: Long = 0L,
    val description: String = "",
    val estimatedMinutesText: String = "30",
    val minutesTouched: Boolean = false,
    val recurrence: RecurrenceType = RecurrenceType.ONCE,
    val recurrenceNWeeks: Int = 2,
    val priority: Priority = Priority.MEDIUM,
    val weekdaysOnly: Boolean = false,
    val weekendOnly: Boolean = false,
    val allowedWeeksText: String = "",
    val timeWindowEnabled: Boolean = false,
    val timeWindowStartMinute: Int = 9 * 60,
    val timeWindowEndMinute: Int = 17 * 60,
    val maxEscalation: Int = 3,
    val quietMode: QuietHoursMode = QuietHoursMode.GLOBAL,
    val quietStartMinute: Int = 22 * 60,
    val quietEndMinute: Int = 7 * 60,
    val channels: Int = ReminderChannels.NOTIFICATION,
    val reminderEnabled: Boolean = true,
    val reminderDateEpochDay: Long = LocalDate.now().toEpochDay(),
    val reminderMinuteOfDay: Int = 9 * 60,
    val geofenceLatText: String = "",
    val geofenceLngText: String = "",
    val geofenceRadiusText: String = "200",
    val tagsText: String = "",
    val steps: List<TaskStepDraft> = emptyList(),
    val dependencyIds: Set<Long> = emptySet(),
    val categories: List<CategoryEntity> = emptyList(),
    val allTasks: List<TaskEntity> = emptyList(),
    val dependencyEdges: List<TaskDependencyEntity> = emptyList(),
    val globalQuietEnabled: Boolean = true,
    val globalQuietStartMinute: Int = 22 * 60,
    val globalQuietEndMinute: Int = 7 * 60,
    val startDateEpochDay: Long = LocalDate.now().toEpochDay(),
    val createdAt: Long = System.currentTimeMillis(),
    val lastCompletedAt: Long? = null,
    val wasCompleted: Boolean = false,
    val savedSuccessfully: Boolean = false,
    val deleted: Boolean = false,
    val message: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class TaskEditViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val repository: TaskRepository,
    private val settingsRepository: SettingsRepository,
    private val coordinator: AppCoordinator,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(TaskEditUiState())
    val state: StateFlow<TaskEditUiState> = _state.asStateFlow()

    private val requestedTaskId: Long = savedStateHandle.get<Long>("taskId") ?: -1L
    private val source: String = savedStateHandle.get<String>("source") ?: ""

    init {
        viewModelScope.launch {
            val categories = repository.getCategories()
            val tasks = repository.getTasks()
            val dependencies = repository.getDependencies()
            val settings = settingsRepository.current()
            val existing = if (requestedTaskId > 0L) repository.getTask(requestedTaskId) else null

            val initial = if (existing != null) {
                val savedSteps = repository.getTaskSteps(existing.id).map { step ->
                    TaskStepDraft(
                        id = step.id,
                        title = step.title,
                        estimatedMinutesText = step.estimatedMinutes.toString(),
                        isDone = step.isDone,
                        doneAt = step.doneAt,
                    )
                }
                fromExisting(existing, categories, tasks, dependencies, settings.defaultMaxEscalation)
                    .copy(steps = savedSteps)
            } else {
                val draft = if (source == "voice") coordinator.pendingVoiceDraft else null
                coordinator.pendingVoiceDraft = null
                val base = newBaseState(categories, tasks, dependencies, settings.defaultMaxEscalation, settings.quietStartMinute, settings.quietEndMinute)
                if (draft != null) applyDraft(base, draft, categories) else base
            }
            _state.value = initial.copy(
                isLoading = false,
                globalQuietEnabled = settings.quietHoursEnabled,
                globalQuietStartMinute = settings.quietStartMinute,
                globalQuietEndMinute = settings.quietEndMinute,
            )
        }
    }

    private fun newBaseState(
        categories: List<CategoryEntity>,
        tasks: List<TaskEntity>,
        dependencies: List<TaskDependencyEntity>,
        defaultMaxEscalation: Int,
        quietStart: Int,
        quietEnd: Int,
    ): TaskEditUiState {
        val firstCategory = categories.firstOrNull()
        val defaultReminder = LocalDateTime.now().plusHours(1).withMinute(0).withSecond(0).withNano(0)
        return TaskEditUiState(
            isLoading = false,
            isEditing = false,
            taskId = 0L,
            categoryId = firstCategory?.id ?: 1L,
            estimatedMinutesText = (firstCategory?.defaultMinutes ?: 30).toString(),
            recurrence = RecurrenceType.ONCE,
            priority = Priority.MEDIUM,
            maxEscalation = defaultMaxEscalation.coerceIn(0, 5),
            quietMode = QuietHoursMode.GLOBAL,
            quietStartMinute = quietStart.coerceIn(0, 1439),
            quietEndMinute = quietEnd.coerceIn(0, 1439),
            channels = ReminderChannels.NOTIFICATION,
            reminderEnabled = true,
            reminderDateEpochDay = defaultReminder.toLocalDate().toEpochDay(),
            reminderMinuteOfDay = defaultReminder.hour * 60 + defaultReminder.minute,
            categories = categories,
            allTasks = tasks,
            dependencyEdges = dependencies,
            startDateEpochDay = LocalDate.now().toEpochDay(),
            createdAt = System.currentTimeMillis(),
        )
    }

    private fun fromExisting(
        task: TaskEntity,
        categories: List<CategoryEntity>,
        tasks: List<TaskEntity>,
        dependencies: List<TaskDependencyEntity>,
        defaultMaxEscalation: Int,
    ): TaskEditUiState {
        val zone = ZoneId.systemDefault()
        val defaultReminder = LocalDateTime.now().plusHours(1).withMinute(0).withSecond(0).withNano(0)
        var reminderDay = defaultReminder.toLocalDate().toEpochDay()
        var reminderMinute = defaultReminder.hour * 60 + defaultReminder.minute
        if (task.reminderAt != null) {
            val zdt = Instant.ofEpochMilli(task.reminderAt).atZone(zone)
            reminderDay = zdt.toLocalDate().toEpochDay()
            reminderMinute = zdt.hour * 60 + zdt.minute
        } else if (task.reminderTimeMinute != null) {
            reminderMinute = task.reminderTimeMinute.coerceIn(0, 1439)
            val candidate = LocalDate.now().atTime(reminderMinute / 60, reminderMinute % 60)
            reminderDay = if (candidate.isAfter(LocalDateTime.now())) {
                LocalDate.now().toEpochDay()
            } else {
                LocalDate.now().toEpochDay()
            }
        }
        val hasWindow = task.timeWindowStartMinute != null && task.timeWindowEndMinute != null
        return TaskEditUiState(
            isLoading = false,
            isEditing = true,
            taskId = task.id,
            name = task.name,
            categoryId = task.categoryId,
            description = task.description,
            estimatedMinutesText = task.estimatedMinutes.toString(),
            minutesTouched = true,
            recurrence = task.recurrence,
            recurrenceNWeeks = task.recurrenceNWeeks.coerceIn(1, 12),
            priority = task.priority,
            weekdaysOnly = task.weekdaysOnly,
            weekendOnly = task.weekendOnly,
            allowedWeeksText = WeekListParser.format(task.allowedWeeks),
            timeWindowEnabled = hasWindow,
            timeWindowStartMinute = task.timeWindowStartMinute ?: (9 * 60),
            timeWindowEndMinute = task.timeWindowEndMinute ?: (17 * 60),
            maxEscalation = task.maxEscalation.coerceIn(0, 5),
            quietMode = task.quietHoursMode,
            quietStartMinute = task.quietStartMinute.coerceIn(0, 1439),
            quietEndMinute = task.quietEndMinute.coerceIn(0, 1439),
            channels = task.channels,
            reminderEnabled = task.reminderEnabled,
            reminderDateEpochDay = reminderDay,
            reminderMinuteOfDay = reminderMinute,
            geofenceLatText = task.geofenceLat?.let { String.format(Locale.US, "%.6f", it) } ?: "",
            geofenceLngText = task.geofenceLng?.let { String.format(Locale.US, "%.6f", it) } ?: "",
            geofenceRadiusText = (task.geofenceRadiusM ?: 200).toString(),
            tagsText = task.tags.joinToString(", "),
            dependencyIds = dependencies.filter { it.taskId == task.id }.map { it.dependsOnTaskId }.toSet(),
            categories = categories,
            allTasks = tasks,
            dependencyEdges = dependencies,
            startDateEpochDay = task.startDateEpochDay,
            createdAt = task.createdAt,
            lastCompletedAt = task.lastCompletedAt,
            wasCompleted = task.isCompleted,
        )
    }

    private fun applyDraft(current: TaskEditUiState, draft: ParsedTaskDraft, categories: List<CategoryEntity>): TaskEditUiState {
        val matchedCategory = categories.firstOrNull { it.name.equals(draft.categoryName, ignoreCase = true) }
        val todayEpochDay = LocalDate.now().toEpochDay()
        val recurrence = draft.recurrence ?: current.recurrence
        val anchorForStart = draft.startDateEpochDay
            ?: if (draft.recurrence != null) (draft.reminderDateEpochDay ?: todayEpochDay) else current.startDateEpochDay
        var reminderDay = current.reminderDateEpochDay
        var reminderMinute = current.reminderMinuteOfDay
        if (draft.reminderDateEpochDay != null && draft.reminderMinuteOfDay != null) {
            reminderDay = draft.reminderDateEpochDay
            reminderMinute = draft.reminderMinuteOfDay
        } else if (draft.startDateEpochDay != null && draft.recurrence != null && draft.reminderDateEpochDay == null) {
            reminderDay = draft.startDateEpochDay
            reminderMinute = 9 * 60
        }
        val existingTags = current.tagsText.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val mergedTags = (existingTags + draft.tags).distinct()
        val hasWindow = draft.timeWindowStartMinute != null && draft.timeWindowEndMinute != null
        return current.copy(
            name = draft.name,
            categoryId = matchedCategory?.id ?: current.categoryId,
            estimatedMinutesText = (draft.estimatedMinutes ?: current.estimatedMinutesText.toIntOrNull() ?: 30).toString(),
            minutesTouched = draft.estimatedMinutes != null || current.minutesTouched,
            priority = draft.priority ?: current.priority,
            recurrence = recurrence,
            recurrenceNWeeks = draft.recurrenceNWeeks ?: current.recurrenceNWeeks,
            weekdaysOnly = draft.weekdaysOnly,
            weekendOnly = draft.weekendOnly,
            allowedWeeksText = if (draft.allowedWeeks.isNotEmpty()) WeekListParser.format(draft.allowedWeeks) else current.allowedWeeksText,
            timeWindowEnabled = if (hasWindow) true else current.timeWindowEnabled,
            timeWindowStartMinute = draft.timeWindowStartMinute ?: current.timeWindowStartMinute,
            timeWindowEndMinute = draft.timeWindowEndMinute ?: current.timeWindowEndMinute,
            reminderEnabled = true,
            reminderDateEpochDay = reminderDay,
            reminderMinuteOfDay = reminderMinute,
            tagsText = mergedTags.joinToString(", "),
            startDateEpochDay = anchorForStart,
        )
    }

    private fun edit(transform: (TaskEditUiState) -> TaskEditUiState) {
        _state.update { old ->
            if (old.isLoading) old else transform(old).copy(errorMessage = null, message = null)
        }
    }

    fun onNameChange(value: String) = edit { it.copy(name = value.take(140)) }
    fun onDescriptionChange(value: String) = edit { it.copy(description = value.take(2000)) }

    fun onCategorySelected(categoryId: Long) = edit { old ->
        val category = old.categories.firstOrNull { it.id == categoryId }
        val minutes = if (!old.minutesTouched && category != null) category.defaultMinutes.toString() else old.estimatedMinutesText
        old.copy(categoryId = categoryId, estimatedMinutesText = minutes)
    }

    fun onMinutesChange(value: String) = edit { old ->
        old.copy(estimatedMinutesText = value.filter { it.isDigit() }.take(3), minutesTouched = true)
    }

    fun onRecurrenceChange(value: RecurrenceType) = edit { it.copy(recurrence = value) }
    fun onRecurrenceNWeeksChange(value: Int) = edit { it.copy(recurrenceNWeeks = value.coerceIn(1, 12)) }
    fun onPriorityChange(value: Priority) = edit { it.copy(priority = value) }

    fun onWeekdaysOnlyChange(enabled: Boolean) = edit {
        it.copy(weekdaysOnly = enabled, weekendOnly = if (enabled) false else it.weekendOnly)
    }

    fun onWeekendOnlyChange(enabled: Boolean) = edit {
        it.copy(weekendOnly = enabled, weekdaysOnly = if (enabled) false else it.weekdaysOnly)
    }

    fun onAllowedWeeksChange(value: String) = edit { it.copy(allowedWeeksText = value.take(80)) }

    fun onTimeWindowEnabledChange(enabled: Boolean) = edit { it.copy(timeWindowEnabled = enabled) }
    fun onTimeWindowStartChange(minute: Int) = edit { it.copy(timeWindowStartMinute = minute.coerceIn(0, 1439)) }
    fun onTimeWindowEndChange(minute: Int) = edit { it.copy(timeWindowEndMinute = minute.coerceIn(0, 1439)) }

    fun onMaxEscalationChange(level: Int) = edit { it.copy(maxEscalation = level.coerceIn(0, 5)) }
    fun onQuietModeChange(mode: QuietHoursMode) = edit { it.copy(quietMode = mode) }
    fun onQuietStartChange(minute: Int) = edit { it.copy(quietStartMinute = minute.coerceIn(0, 1439)) }
    fun onQuietEndChange(minute: Int) = edit { it.copy(quietEndMinute = minute.coerceIn(0, 1439)) }

    fun onChannelToggle(channel: Int) = edit { old ->
        val currentlySelected = ReminderChannels.has(old.channels, channel)
        val candidate = if (currentlySelected) old.channels and channel.inv() else old.channels or channel
        old.copy(channels = ReminderChannels.normalize(candidate))
    }

    fun onReminderEnabledChange(enabled: Boolean) = edit {
        if (it.channels == 0) it else it.copy(reminderEnabled = enabled)
    }

    fun onReminderDateChange(epochDay: Long) = edit { it.copy(reminderDateEpochDay = epochDay) }
    fun onReminderMinuteChange(minute: Int) = edit { it.copy(reminderMinuteOfDay = minute.coerceIn(0, 1439)) }

    fun onGeofenceLatChange(value: String) = edit { it.copy(geofenceLatText = value.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' || ch == '-' || ch == ' ' }.take(16)) }
    fun onGeofenceLngChange(value: String) = edit { it.copy(geofenceLngText = value.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' || ch == '-' || ch == ' ' }.take(16)) }
    fun onGeofenceRadiusChange(value: String) = edit { it.copy(geofenceRadiusText = value.filter { it.isDigit() }.take(5)) }

    fun onTagsChange(value: String) = edit { it.copy(tagsText = value.take(240)) }

    fun onAddStep(title: String, minutesText: String) = edit { old ->
        val clean = title.trim()
        if (clean.isEmpty() || old.steps.size >= TaskRepository.MAX_STEPS) return@edit old
        val minutes = minutesText.filter { it.isDigit() }.take(3).ifEmpty { "10" }
        old.copy(
            steps = old.steps + TaskStepDraft(
                title = clean.take(140),
                estimatedMinutesText = minutes,
            ),
        )
    }

    fun onRemoveStep(index: Int) = edit { old ->
        if (index !in old.steps.indices) old else old.copy(steps = old.steps.filterIndexed { i, _ -> i != index })
    }

    fun onMoveStep(index: Int, delta: Int) = edit { old ->
        val target = index + delta
        if (index !in old.steps.indices || target !in old.steps.indices) return@edit old
        val reordered = old.steps.toMutableList()
        val item = reordered.removeAt(index)
        reordered.add(target, item)
        old.copy(steps = reordered)
    }

    fun onDependencyToggle(taskId: Long) = edit { old ->
        val next = if (taskId in old.dependencyIds) old.dependencyIds - taskId else old.dependencyIds + taskId
        old.copy(dependencyIds = next)
    }

    fun onVoiceResult(text: String) {
        _state.update { old ->
            if (old.isLoading) return@update old
            val draft = VoiceParser.parseTask(text, LocalDateTime.now(), old.categories.map { it.name })
            applyDraft(old, draft, old.categories).copy(
                errorMessage = null,
                message = "Spracheingabe übernommen: ${draft.name}",
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun useLastKnownLocation() {
        val fine = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            _state.update { it.copy(message = "Standortberechtigung fehlt. Bitte erlaube den Standortzugriff.") }
            return
        }
        try {
            val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            var best: Location? = null
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER,
            )
            for (provider in providers) {
                val location = try {
                    if (provider == LocationManager.PASSIVE_PROVIDER || manager.isProviderEnabled(provider)) {
                        manager.getLastKnownLocation(provider)
                    } else {
                        null
                    }
                } catch (_: SecurityException) {
                    null
                } catch (_: Throwable) {
                    null
                }
                if (location != null && (best == null || location.time > best.time)) {
                    best = location
                }
            }
            if (best == null) {
                _state.update {
                    it.copy(message = "Kein Standort verfügbar. Aktiviere den Standortdienst oder gib die Koordinaten von Hand ein.")
                }
            } else {
                val lat = String.format(Locale.US, "%.6f", best.latitude)
                val lng = String.format(Locale.US, "%.6f", best.longitude)
                edit { it.copy(geofenceLatText = lat, geofenceLngText = lng) }
                _state.update { it.copy(message = "Letzten bekannten Standort übernommen.") }
            }
        } catch (_: Throwable) {
            _state.update { it.copy(message = "Standort konnte nicht gelesen werden.") }
        }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    fun save() {
        val s = _state.value
        if (s.isLoading) return
        val name = s.name.trim()
        if (name.isEmpty()) {
            setError("Bitte gib der Aufgabe einen Namen.")
            return
        }
        val minutes = s.estimatedMinutesText.toIntOrNull()
        if (minutes == null || minutes !in 5..600) {
            setError("Der geschätzte Aufwand muss zwischen 5 und 600 Minuten liegen.")
            return
        }
        if (s.categories.none { it.id == s.categoryId }) {
            setError("Bitte wähle eine Kategorie.")
            return
        }
        val weeks = WeekListParser.parse(s.allowedWeeksText)
        if (weeks == null) {
            setError("Ungültige Kalenderwochen. Beispiele: „10, 12–14“ oder „5“.")
            return
        }
        if (s.timeWindowEnabled && s.timeWindowStartMinute == s.timeWindowEndMinute) {
            setError("Das Tageszeit-Fenster braucht unterschiedliche Start- und Endzeiten.")
            return
        }
        val normalizedChannels = ReminderChannels.normalize(s.channels)
        val reminderActive = s.reminderEnabled && normalizedChannels != 0
        val hasGeofenceChannel = ReminderChannels.has(normalizedChannels, ReminderChannels.GEOFENCE)
        var lat: Double? = null
        var lng: Double? = null
        var radius: Int? = null
        if (hasGeofenceChannel) {
            lat = s.geofenceLatText.trim().replace(',', '.').toDoubleOrNull()
            lng = s.geofenceLngText.trim().replace(',', '.').toDoubleOrNull()
            radius = s.geofenceRadiusText.trim().toIntOrNull()
            if (lat == null || lat !in -90.0..90.0) {
                setError("Bitte gib einen gültigen Breitengrad zwischen -90 und 90 ein.")
                return
            }
            if (lng == null || lng !in -180.0..180.0) {
                setError("Bitte gib einen gültigen Längengrad zwischen -180 und 180 ein.")
                return
            }
            if (radius == null || radius !in 50..5000) {
                setError("Der Geofence-Radius muss zwischen 50 und 5000 Metern liegen.")
                return
            }
        }
        val stepEntities = mutableListOf<TaskStepEntity>()
        s.steps.forEachIndexed { index, draft ->
            val stepTitle = draft.title.trim()
            if (stepTitle.isEmpty()) {
                setError("Schritt ${index + 1} braucht einen Namen.")
                return
            }
            val stepMinutes = draft.estimatedMinutesText.toIntOrNull()
            if (stepMinutes == null || stepMinutes !in 5..600) {
                setError("Schritt ${index + 1}: Die Dauer muss zwischen 5 und 600 Minuten liegen.")
                return
            }
            stepEntities += TaskStepEntity(
                id = draft.id,
                taskId = s.taskId,
                title = stepTitle.take(140),
                estimatedMinutes = stepMinutes,
                sortOrder = index,
                isDone = draft.isDone,
                doneAt = draft.doneAt,
            )
        }
        val dependenciesMap = s.dependencyEdges.groupBy({ it.taskId }, { it.dependsOnTaskId })
        if (s.taskId != 0L && DependencyRules.wouldCreateCycle(s.taskId, s.dependencyIds, dependenciesMap)) {
            setError("Diese Abhängigkeiten erzeugen einen Kreis. Eine Aufgabe kann nicht indirekt von sich selbst abhängen.")
            return
        }

        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val reminderEpoch = if (reminderActive) {
            LocalDate.ofEpochDay(s.reminderDateEpochDay)
                .atTime(s.reminderMinuteOfDay / 60, s.reminderMinuteOfDay % 60)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        } else {
            null
        }
        val tags = s.tagsText.split(',').map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }.distinct().take(12)
        val entity = TaskEntity(
            id = s.taskId,
            name = name,
            categoryId = s.categoryId,
            description = s.description.trim(),
            estimatedMinutes = minutes,
            recurrence = s.recurrence,
            recurrenceNWeeks = s.recurrenceNWeeks.coerceIn(1, 12),
            priority = s.priority,
            weekdaysOnly = s.weekdaysOnly,
            weekendOnly = s.weekendOnly,
            allowedWeeks = weeks,
            timeWindowStartMinute = if (s.timeWindowEnabled) s.timeWindowStartMinute else null,
            timeWindowEndMinute = if (s.timeWindowEnabled) s.timeWindowEndMinute else null,
            maxEscalation = s.maxEscalation.coerceIn(0, 5),
            quietHoursMode = s.quietMode,
            quietStartMinute = s.quietStartMinute,
            quietEndMinute = s.quietEndMinute,
            channels = normalizedChannels,
            geofenceLat = lat,
            geofenceLng = lng,
            geofenceRadiusM = radius,
            tags = tags,
            createdAt = s.createdAt,
            startDateEpochDay = s.startDateEpochDay,
            reminderEnabled = reminderActive,
            reminderAt = reminderEpoch,
            reminderTimeMinute = if (reminderActive) s.reminderMinuteOfDay else null,
            isReminderActive = false,
            escalationLevel = 0,
            isCompleted = if (s.recurrence == RecurrenceType.ONCE) {
                if (s.isEditing) s.wasCompleted && !reminderActive else false
            } else {
                false
            },
            lastCompletedAt = s.lastCompletedAt,
        )

        viewModelScope.launch {
            when (val result = repository.saveTask(entity, s.dependencyIds, stepEntities)) {
                is TaskSaveResult.Success -> _state.update { it.copy(savedSuccessfully = true, errorMessage = null) }
                is TaskSaveResult.Failure -> {
                    val message = when (result.reason) {
                        TaskSaveError.CATEGORY_MISSING -> "Die gewählte Kategorie existiert nicht mehr."
                        TaskSaveError.DEPENDENCY_CYCLE -> "Diese Abhängigkeiten erzeugen einen Kreis."
                        TaskSaveError.INVALID -> "Die Aufgabenangaben sind ungültig."
                    }
                    setError(message)
                }
            }
        }
    }

    fun delete() {
        val id = _state.value.taskId
        viewModelScope.launch {
            if (id > 0L) repository.deleteTask(id)
            _state.update { it.copy(deleted = true) }
        }
    }

    /**
     * Turns the open editor into an unsaved copy of the task: micro-steps are reset, completion
     * state and plan links stay with the original, and saving creates a new task.
     */
    fun duplicate() {
        val now = LocalDateTime.now()
        val english = Locale.getDefault().language == "en"
        _state.update { old ->
            if (old.isLoading || old.taskId == 0L) return@update old
            val copyReminderEnabled = if (old.wasCompleted) old.channels != 0 else old.reminderEnabled
            val (copyReminderDay, copyReminderMinute) =
                TaskRules.futureReminderSlot(now, old.reminderDateEpochDay, old.reminderMinuteOfDay)
            old.copy(
                isEditing = false,
                taskId = 0L,
                name = TaskRules.duplicateName(old.name, suffix = if (english) " (Copy)" else " (Kopie)"),
                steps = old.steps.map { it.copy(id = 0L, isDone = false, doneAt = null) },
                reminderEnabled = copyReminderEnabled,
                reminderDateEpochDay = copyReminderDay,
                reminderMinuteOfDay = copyReminderMinute,
                createdAt = System.currentTimeMillis(),
                lastCompletedAt = null,
                wasCompleted = false,
                savedSuccessfully = false,
                deleted = false,
                errorMessage = null,
                message = if (english) {
                    "Copy opened. Tap “Save” to create a new task."
                } else {
                    "Kopie geöffnet. Mit „Speichern“ wird eine neue Aufgabe angelegt."
                },
            )
        }
    }

    private fun setError(message: String) {
        _state.update { it.copy(errorMessage = message, message = null) }
    }
}
