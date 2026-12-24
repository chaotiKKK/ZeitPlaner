@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package de.zeitplaner.app.ui.tasks

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.zeitplaner.app.domain.model.Priority
import de.zeitplaner.app.domain.model.QuietHoursMode
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.model.ReminderChannels
import de.zeitplaner.app.data.repository.TaskRepository
import de.zeitplaner.app.ui.components.DatePickerField
import de.zeitplaner.app.ui.components.DropdownField
import de.zeitplaner.app.ui.components.InfoBanner
import de.zeitplaner.app.ui.components.SectionCard
import de.zeitplaner.app.ui.components.SmallStepper
import de.zeitplaner.app.ui.components.TimePickerField
import de.zeitplaner.app.ui.theme.TrafficYellowContainer
import de.zeitplaner.app.ui.theme.TrafficYellowContent
import de.zeitplaner.app.ui.util.formatTimeOfDay
import de.zeitplaner.app.ui.util.formatWeeklyHours
import de.zeitplaner.app.ui.util.label
import de.zeitplaner.app.ui.util.recurrenceDescription
import de.zeitplaner.app.ui.util.tr
import de.zeitplaner.app.ui.voice.VoiceInputButton
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

@Composable
fun TaskEditScreen(
    viewModel: TaskEditViewModel = hiltViewModel(),
    onDone: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showDependencyDialog by remember { mutableStateOf(false) }

    val locationDeniedMessage = tr(
        "Ohne Standortberechtigung kann der Standort nicht gelesen werden.",
        "Location permission is required to read the location.",
    )
    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.useLastKnownLocation()
        } else {
            Toast.makeText(context, locationDeniedMessage, Toast.LENGTH_LONG).show()
        }
    }
    val pickLocation: () -> Unit = {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            viewModel.useLastKnownLocation()
        } else {
            locationLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
    }

    LaunchedEffect(state.savedSuccessfully) {
        if (state.savedSuccessfully) onDone()
    }
    LaunchedEffect(state.deleted) {
        if (state.deleted) onDone()
    }
    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        viewModel.consumeMessage()
        snackbarHostState.showSnackbar(message)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (state.isEditing) tr("Aufgabe bearbeiten", "Edit task") else tr("Neue Aufgabe", "New task"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Zurück", "Back"))
                    }
                },
                actions = {
                    if (state.isEditing) {
                        IconButton(onClick = viewModel::duplicate) {
                            Icon(
                                Icons.Rounded.ContentCopy,
                                contentDescription = tr("Aufgabe duplizieren", "Duplicate task"),
                            )
                        }
                    }
                    VoiceInputButton(
                        prompt = tr("Aufgabe diktieren", "Dictate task"),
                        fallbackHint = tr(
                            "z. B. Wäsche waschen 45 Minuten morgen 18 Uhr Kategorie Wäsche Priorität hoch",
                            "German command, e.g. Wäsche waschen 45 Minuten morgen 18 Uhr Kategorie Wäsche",
                        ),
                        onResult = viewModel::onVoiceResult,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
        bottomBar = {
            if (!state.isLoading) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    shadowElevation = 8.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (state.isEditing) {
                            OutlinedButton(onClick = { showDeleteDialog = true }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(tr("Löschen", "Delete"))
                            }
                        }
                        Button(
                            onClick = viewModel::save,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(tr("Speichern", "Save"))
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.errorMessage != null) {
                item {
                    InfoBanner(
                        text = state.errorMessage.orEmpty(),
                        icon = Icons.Outlined.ErrorOutline,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
            item { BasicsCard(state, viewModel) }
            item { StepsCard(state, viewModel) }
            item { RecurrencePriorityCard(state, viewModel) }
            item { ConstraintsCard(state, viewModel) }
            item { ReminderCard(state, viewModel) }
            item { QuietHoursCard(state, viewModel) }
            item { ChannelsCard(state, viewModel, onPickLocation = pickLocation) }
            item { DependenciesTagsCard(state, viewModel, onOpenDependencies = { showDependencyDialog = true }) }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(tr("Aufgabe löschen?", "Delete task?")) },
            text = {
                Text(
                    tr(
                        "Möchtest du „${state.name}“ wirklich löschen? Erinnerungen, Abhängigkeiten und Verknüpfungen zu Plänen werden entfernt.",
                        "Do you really want to delete “${state.name}”? Reminders, dependencies and plan links will be removed.",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.delete()
                    },
                ) {
                    Text(tr("Löschen", "Delete"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text(tr("Abbrechen", "Cancel")) }
            },
        )
    }

    if (showDependencyDialog) {
        DependencyDialog(
            state = state,
            onToggle = viewModel::onDependencyToggle,
            onDismiss = { showDependencyDialog = false },
        )
    }
}

@Composable
private fun BasicsCard(state: TaskEditUiState, viewModel: TaskEditViewModel) {
    val minutes = state.estimatedMinutesText.toIntOrNull()
    val minutesValid = minutes != null && minutes in 5..600
    val selectedCategory = state.categories.firstOrNull { it.id == state.categoryId }
    SectionCard(title = tr("Grundlagen", "Basics")) {
        OutlinedTextField(
            value = state.name,
            onValueChange = viewModel::onNameChange,
            label = { Text(tr("Name", "Name")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        DropdownField(
            label = tr("Kategorie", "Category"),
            selected = state.categoryId,
            options = state.categories.map { it.id to "${it.icon} ${it.name}" },
            onSelect = viewModel::onCategorySelected,
            supportingText = selectedCategory?.let { category ->
                tr(
                    "Standarddauer ${category.defaultMinutes} Min · ${formatWeeklyHours(category.weeklyMinutes)} pro Woche verfügbar",
                    "Default duration ${category.defaultMinutes} min · ${formatWeeklyHours(category.weeklyMinutes)} available per week",
                )
            },
        )
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = state.description,
            onValueChange = viewModel::onDescriptionChange,
            label = { Text(tr("Beschreibung (optional)", "Description (optional)")) },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = state.estimatedMinutesText,
            onValueChange = viewModel::onMinutesChange,
            label = { Text(tr("Geschätzter Aufwand", "Estimated effort")) },
            suffix = { Text("Min") },
            singleLine = true,
            isError = !minutesValid,
            supportingText = {
                Text(
                    if (minutesValid) {
                        tr("5–600 Minuten", "5–600 minutes")
                    } else {
                        tr("Bitte 5 bis 600 Minuten eingeben.", "Please enter 5 to 600 minutes.")
                    },
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(15, 30, 45, 60, 90, 120).forEach { value ->
                SuggestionChip(
                    onClick = { viewModel.onMinutesChange(value.toString()) },
                    label = { Text("$value Min") },
                )
            }
        }
    }
}

@Composable
private fun StepsCard(state: TaskEditUiState, viewModel: TaskEditViewModel) {
    var newTitle by rememberSaveable { mutableStateOf("") }
    var newMinutes by rememberSaveable { mutableStateOf("10") }
    val minutesValue = newMinutes.toIntOrNull()
    val minutesValid = minutesValue != null && minutesValue in 5..600
    val canAdd = newTitle.isNotBlank() && minutesValid && state.steps.size < TaskRepository.MAX_STEPS
    SectionCard(
        title = tr("Schritt für Schritt", "Step by step"),
        subtitle = tr(
            "Zerlege die Aufgabe in kleine, frei definierbare Schritte. Der letzte Schritt schließt die Aufgabe automatisch ab – so senkst du die Hürde Stück für Stück.",
            "Break the task into small, freely definable steps. The last step completes the task automatically – lowering the hurdle bit by bit.",
        ),
    ) {
        if (state.steps.isEmpty()) {
            Text(
                text = tr(
                    "Noch keine Schritte. Füge den ersten kleinen Schritt hinzu – auch 5 Minuten zählen.",
                    "No steps yet. Add the first small step – even 5 minutes count.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            state.steps.forEachIndexed { index, step ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (step.isDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                        contentColor = if (step.isDone) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (step.isDone) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            } else {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = step.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            textDecoration = if (step.isDone) TextDecoration.LineThrough else null,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${step.estimatedMinutesText.ifBlank { "?" }} Min" +
                                if (step.isDone) " · " + tr("erledigt", "done") else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = { viewModel.onMoveStep(index, -1) },
                        enabled = index > 0,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            Icons.Rounded.KeyboardArrowUp,
                            contentDescription = tr("Schritt nach oben", "Move step up"),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = { viewModel.onMoveStep(index, 1) },
                        enabled = index < state.steps.lastIndex,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = tr("Schritt nach unten", "Move step down"),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = { viewModel.onRemoveStep(index) },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = tr("Schritt entfernen", "Remove step"),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(Modifier.height(10.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = newTitle,
                onValueChange = { newTitle = it.take(140) },
                label = { Text(tr("Neuer Schritt", "New step")) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = newMinutes,
                onValueChange = { newMinutes = it.filter { ch -> ch.isDigit() }.take(3) },
                placeholder = { Text("Min") },
                singleLine = true,
                isError = newMinutes.isNotEmpty() && !minutesValid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(82.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(
            onClick = {
                viewModel.onAddStep(newTitle, newMinutes)
                newTitle = ""
            },
            enabled = canAdd,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(tr("Schritt hinzufügen", "Add step"))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = tr(
                "${state.steps.size} von ${TaskRepository.MAX_STEPS} Schritten · Dauer je 5–600 Minuten. In der Aufgabenliste erledigst du immer den nächsten offenen Schritt.",
                "${state.steps.size} of ${TaskRepository.MAX_STEPS} steps · 5–600 minutes each. In the task list you complete the next open step.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RecurrencePriorityCard(state: TaskEditUiState, viewModel: TaskEditViewModel) {
    SectionCard(title = tr("Wiederholung & Priorität", "Recurrence & priority")) {
        DropdownField(
            label = tr("Wiederholung", "Recurrence"),
            selected = state.recurrence,
            options = RecurrenceType.values().map { it to it.label() },
            onSelect = viewModel::onRecurrenceChange,
        )
        if (state.recurrence == RecurrenceType.EVERY_N_WEEKS) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr("Abstand in Wochen", "Interval in weeks"),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                SmallStepper(
                    text = "${state.recurrenceNWeeks} Wochen",
                    onDecrease = { viewModel.onRecurrenceNWeeksChange(state.recurrenceNWeeks - 1) },
                    onIncrease = { viewModel.onRecurrenceNWeeksChange(state.recurrenceNWeeks + 1) },
                    decreaseEnabled = state.recurrenceNWeeks > 1,
                    increaseEnabled = state.recurrenceNWeeks < 12,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = tr("Priorität", "Priority"),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Priority.values().forEach { priority ->
                val selected = state.priority == priority
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.onPriorityChange(priority) },
                    label = { Text(priority.label()) },
                    leadingIcon = if (selected) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@Composable
private fun ConstraintsCard(state: TaskEditUiState, viewModel: TaskEditViewModel) {
    SectionCard(title = tr("Zeitfenster-Constraints", "Time constraints")) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FilterChip(
                selected = state.weekdaysOnly,
                onClick = { viewModel.onWeekdaysOnlyChange(!state.weekdaysOnly) },
                label = { Text(tr("Nur werktags", "Weekdays only")) },
                leadingIcon = if (state.weekdaysOnly) {
                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else {
                    null
                },
            )
            FilterChip(
                selected = state.weekendOnly,
                onClick = { viewModel.onWeekendOnlyChange(!state.weekendOnly) },
                label = { Text(tr("Nur am Wochenende", "Weekends only")) },
                leadingIcon = if (state.weekendOnly) {
                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else {
                    null
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = state.allowedWeeksText,
            onValueChange = viewModel::onAllowedWeeksChange,
            label = { Text(tr("Bestimmte Kalenderwochen", "Allowed calendar weeks")) },
            placeholder = { Text("z. B. 10, 12–14") },
            supportingText = {
                Text(tr("Leer = alle Wochen. Mehrere mit Komma, Bereiche mit –.", "Empty = all weeks. Commas separate values, – makes ranges."))
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr("Tageszeit-Fenster", "Time-of-day window"),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = tr("Aufgabe nur zwischen zwei Uhrzeiten", "Task only between two times"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = state.timeWindowEnabled,
                onCheckedChange = viewModel::onTimeWindowEnabledChange,
            )
        }
        if (state.timeWindowEnabled) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TimePickerField(
                    label = tr("Von", "From"),
                    minuteOfDay = state.timeWindowStartMinute,
                    onMinuteChange = viewModel::onTimeWindowStartChange,
                    modifier = Modifier.weight(1f),
                )
                TimePickerField(
                    label = tr("Bis", "To"),
                    minuteOfDay = state.timeWindowEndMinute,
                    onMinuteChange = viewModel::onTimeWindowEndChange,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = tr(
                    "Über Mitternacht (z. B. 22:00–06:00) ist erlaubt.",
                    "Crossing midnight (e.g. 22:00–06:00) is allowed.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ReminderCard(state: TaskEditUiState, viewModel: TaskEditViewModel) {
    val channelsEmpty = state.channels == 0
    val reminderActive = state.reminderEnabled && !channelsEmpty
    val zone = ZoneId.systemDefault()
    val reminderPast = reminderActive && runCatching {
        LocalDate.ofEpochDay(state.reminderDateEpochDay)
            .atTime(state.reminderMinuteOfDay / 60, state.reminderMinuteOfDay % 60)
            .atZone(zone)
            .toInstant()
            .toEpochMilli() < System.currentTimeMillis()
    }.getOrDefault(false)

    SectionCard(title = tr("Erinnerung & Eskalation", "Reminder & escalation")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr("Erinnerung aktiv", "Reminder active"),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (channelsEmpty) {
                        tr("Wähle unten zuerst einen Kanal.", "Choose a channel below first.")
                    } else {
                        tr("Erinnert dich zum gewählten Zeitpunkt.", "Reminds you at the chosen time.")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = reminderActive,
                onCheckedChange = viewModel::onReminderEnabledChange,
                enabled = !channelsEmpty,
            )
        }
        if (reminderActive) {
            Spacer(Modifier.height(10.dp))
            DatePickerField(
                label = tr("Datum", "Date"),
                epochDay = state.reminderDateEpochDay,
                onEpochDayChange = viewModel::onReminderDateChange,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            TimePickerField(
                label = tr("Uhrzeit", "Time"),
                minuteOfDay = state.reminderMinuteOfDay,
                onMinuteChange = viewModel::onReminderMinuteChange,
                modifier = Modifier.fillMaxWidth(),
            )
            if (reminderPast) {
                Spacer(Modifier.height(8.dp))
                InfoBanner(
                    text = tr(
                        "Der Zeitpunkt liegt in der Vergangenheit. Die Erinnerung wird sofort nach dem Speichern ausgelöst.",
                        "The time is in the past. The reminder fires right after saving.",
                    ),
                    icon = Icons.Outlined.Info,
                    containerColor = TrafficYellowContainer,
                    contentColor = TrafficYellowContent,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = tr(
                "Maximale Eskalationsstufe: ${state.maxEscalation} von 5",
                "Maximum escalation level: ${state.maxEscalation} of 5",
            ),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Slider(
            value = state.maxEscalation.toFloat(),
            onValueChange = { viewModel.onMaxEscalationChange(it.roundToInt()) },
            valueRange = 0f..5f,
            steps = 4,
        )
        Text(
            text = tr(
                "Jedes „Später“ erhöht die Stufe: kürzere Wartezeit, dringlichere Töne und Vibration – ab Stufe 3 Vollbild, ab Stufe 4 Overlay. 0 = keine Steigerung.",
                "Each “Later” raises the level: shorter delay, more urgent sound and vibration – from level 3 full screen, from level 4 overlay. 0 = no escalation.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun QuietHoursCard(state: TaskEditUiState, viewModel: TaskEditViewModel) {
    SectionCard(title = tr("Ruhezeiten", "Quiet hours")) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            QuietHoursMode.values().forEach { mode ->
                val selected = state.quietMode == mode
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.onQuietModeChange(mode) },
                    label = { Text(mode.label()) },
                    leadingIcon = if (selected) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else {
                        null
                    },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        when (state.quietMode) {
            QuietHoursMode.GLOBAL -> Text(
                text = if (state.globalQuietEnabled) {
                    tr(
                        "Es gelten die globalen Ruhezeiten: ${formatTimeOfDay(state.globalQuietStartMinute)}–${formatTimeOfDay(state.globalQuietEndMinute)}. Erinnerungen werden bis zum Ende der Ruhezeit verschoben.",
                        "Global quiet hours apply: ${formatTimeOfDay(state.globalQuietStartMinute)}–${formatTimeOfDay(state.globalQuietEndMinute)}. Reminders are postponed until the quiet time ends.",
                    )
                } else {
                    tr(
                        "Die globalen Ruhezeiten sind in den Einstellungen ausgeschaltet.",
                        "Global quiet hours are switched off in settings.",
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            QuietHoursMode.CUSTOM -> {
                Text(
                    text = tr("Eigene Ruhezeiten für diese Aufgabe", "Custom quiet hours for this task"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TimePickerField(
                        label = tr("Von", "From"),
                        minuteOfDay = state.quietStartMinute,
                        onMinuteChange = viewModel::onQuietStartChange,
                        modifier = Modifier.weight(1f),
                    )
                    TimePickerField(
                        label = tr("Bis", "To"),
                        minuteOfDay = state.quietEndMinute,
                        onMinuteChange = viewModel::onQuietEndChange,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = tr(
                        "Gleiche Start- und Endzeit = keine Ruhezeit.",
                        "Same start and end time = no quiet time.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            QuietHoursMode.OFF -> Text(
                text = tr(
                    "Für diese Aufgabe gelten keine Ruhezeiten.",
                    "No quiet hours apply to this task.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ChannelsCard(
    state: TaskEditUiState,
    viewModel: TaskEditViewModel,
    onPickLocation: () -> Unit,
) {
    val geofenceSelected = ReminderChannels.has(state.channels, ReminderChannels.GEOFENCE)
    val options = listOf(
        ReminderChannels.NOTIFICATION to tr("Benachrichtigung", "Notification"),
        ReminderChannels.TTS to tr("Sprachansage", "Voice output"),
        ReminderChannels.VIBRATION to tr("Vibration", "Vibration"),
        ReminderChannels.FULLSCREEN to tr("Vollbild", "Full screen"),
        ReminderChannels.OVERLAY to tr("Overlay", "Overlay"),
        ReminderChannels.GEOFENCE to tr("Geofence", "Geofence"),
    )
    SectionCard(
        title = tr("Erinnerungs-Kanäle", "Reminder channels"),
        subtitle = tr(
            "Opt-in: Benachrichtigung ist die Basis, alle weiteren Kanäle schaltest du gezielt dazu.",
            "Opt-in: notification is the base, add every other channel explicitly.",
        ),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { (bit, label) ->
                val selected = ReminderChannels.has(state.channels, bit)
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.onChannelToggle(bit) },
                    label = { Text(label) },
                    leadingIcon = if (selected) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else {
                        null
                    },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = tr(
                "Vollbild erscheint ab Stufe 3, Overlay ab Stufe 4. Geofence löst beim Betreten des Standorts aus.",
                "Full screen appears from level 3, overlay from level 4. Geofence triggers when you enter the location.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.channels == 0) {
            Spacer(Modifier.height(8.dp))
            InfoBanner(
                text = tr(
                    "Kein Kanal gewählt: Es werden keine Erinnerungen ausgelöst.",
                    "No channel selected: no reminders will be triggered.",
                ),
                containerColor = TrafficYellowContainer,
                contentColor = TrafficYellowContent,
            )
        }
        if (geofenceSelected) {
            Spacer(Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))
            Text(
                text = tr("Geofence-Standort", "Geofence location"),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = state.geofenceLatText,
                    onValueChange = viewModel::onGeofenceLatChange,
                    label = { Text(tr("Breitengrad", "Latitude")) },
                    placeholder = { Text("52.5200") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = state.geofenceLngText,
                    onValueChange = viewModel::onGeofenceLngChange,
                    label = { Text(tr("Längengrad", "Longitude")) },
                    placeholder = { Text("13.4050") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = state.geofenceRadiusText,
                onValueChange = viewModel::onGeofenceRadiusChange,
                label = { Text(tr("Radius (Meter)", "Radius (metres)")) },
                suffix = { Text("m") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onPickLocation,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Outlined.LocationOn, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(tr("Letzten Standort übernehmen", "Use last known location"))
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = tr(
                    "Erlaubt sind 50–5000 m. Für zuverlässige Auslösung im Hintergrund braucht die App zusätzlich „Standort immer erlauben“ (Einstellungen → Berechtigungen).",
                    "Allowed: 50–5000 m. For reliable background triggers, also allow “Location all the time” (Settings → Permissions).",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DependenciesTagsCard(
    state: TaskEditUiState,
    viewModel: TaskEditViewModel,
    onOpenDependencies: () -> Unit,
) {
    val selectedTasks = state.dependencyIds.mapNotNull { id -> state.allTasks.firstOrNull { it.id == id } }
    SectionCard(title = tr("Abhängigkeiten & Tags", "Dependencies & tags")) {
        Text(
            text = tr("Voraussetzungen", "Prerequisites"),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        if (selectedTasks.isEmpty()) {
            Text(
                text = tr(
                    "Keine Abhängigkeiten. Diese Aufgabe kann sofort erinnert werden.",
                    "No dependencies. This task can be reminded right away.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                selectedTasks.forEach { dependency ->
                    InputChip(
                        selected = false,
                        onClick = { viewModel.onDependencyToggle(dependency.id) },
                        label = {
                            Text(
                                text = dependency.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingIcon = {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = tr("Abhängigkeit entfernen", "Remove dependency"),
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onOpenDependencies,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.Link, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(tr("Voraussetzungen auswählen", "Choose prerequisites"))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = tr(
                "Eine Aufgabe wird erst erinnert, wenn ihre Voraussetzungen erfüllt sind.",
                "A task is only reminded when its prerequisites are fulfilled.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = state.tagsText,
            onValueChange = viewModel::onTagsChange,
            label = { Text(tr("Tags", "Tags")) },
            placeholder = { Text(tr("z. B. Haushalt, Steuer", "e.g. household, taxes")) },
            supportingText = { Text(tr("Mit Komma trennen.", "Separate with commas.")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DependencyDialog(
    state: TaskEditUiState,
    onToggle: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val candidates = state.allTasks.filter { it.id != state.taskId }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Voraussetzungen wählen", "Choose prerequisites")) },
        text = {
            if (candidates.isEmpty()) {
                Text(
                    tr(
                        "Es gibt noch keine anderen Aufgaben, die als Voraussetzung dienen können.",
                        "There are no other tasks that can serve as prerequisites yet.",
                    ),
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(items = candidates, key = { it.id }) { task ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggle(task.id) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = task.id in state.dependencyIds,
                                onCheckedChange = { onToggle(task.id) },
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = task.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${recurrenceDescription(task.recurrence, task.recurrenceNWeeks)} · ${tr("Voraussetzung", "prerequisite")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("Fertig", "Done")) }
        },
    )
}
