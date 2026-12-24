@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package de.zeitplaner.app.ui.rhythm

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.zeitplaner.app.data.local.CategoryEntity
import de.zeitplaner.app.data.local.RoutineEntity
import de.zeitplaner.app.data.repository.RoutineSaveResult
import de.zeitplaner.app.domain.diabetes.GlucoseCalculator
import de.zeitplaner.app.domain.model.ReminderChannels
import de.zeitplaner.app.domain.rhythm.RhythmCalculator
import de.zeitplaner.app.domain.rhythm.RoutineReminderCalculator
import de.zeitplaner.app.domain.voice.ParsedRoutineDraft
import de.zeitplaner.app.domain.voice.VoiceParser
import de.zeitplaner.app.ui.diabetes.glucoseStatusAccent
import de.zeitplaner.app.ui.diabetes.glucoseStatusContainer
import de.zeitplaner.app.ui.diabetes.glucoseStatusContent
import de.zeitplaner.app.ui.components.CategoryBadge
import de.zeitplaner.app.ui.components.DropdownField
import de.zeitplaner.app.ui.components.MetaChip
import de.zeitplaner.app.ui.components.ScreenHeader
import de.zeitplaner.app.ui.components.SectionCard
import de.zeitplaner.app.ui.components.TimePickerField
import de.zeitplaner.app.ui.theme.TrafficGreenContainer
import de.zeitplaner.app.ui.theme.TrafficGreenContent
import de.zeitplaner.app.ui.theme.TrafficYellowContainer
import de.zeitplaner.app.ui.theme.TrafficYellowContent
import de.zeitplaner.app.ui.util.formatDate
import de.zeitplaner.app.ui.util.formatDateRange
import de.zeitplaner.app.ui.util.formatDuration
import de.zeitplaner.app.ui.util.formatTimeOfDay
import de.zeitplaner.app.ui.util.glucoseStatusLabel
import de.zeitplaner.app.ui.util.isEnglishUi
import de.zeitplaner.app.ui.util.tr
import de.zeitplaner.app.ui.voice.VoiceInputButton
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun DailyRhythmScreen(
    onOpenDiabetes: () -> Unit = {},
    viewModel: RhythmViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var editorVisible by remember { mutableStateOf(false) }
    var editorRoutine by remember { mutableStateOf<RoutineEntity?>(null) }
    var editorDraft by remember { mutableStateOf<ParsedRoutineDraft?>(null) }
    var deleteTarget by remember { mutableStateOf<RoutineEntity?>(null) }

    val weekdayShort = if (isEnglishUi()) {
        listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    } else {
        listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
    }
    val weekdayLong = if (isEnglishUi()) {
        listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    } else {
        listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")
    }

    val savedMessage = tr("Routine gespeichert", "Routine saved")
    val deletedMessage = tr("Routine gelöscht", "Routine deleted")
    val saveFailedMessage = tr("Routine konnte nicht gespeichert werden.", "Routine could not be saved.")
    val weekStart = RhythmCalculator.weekStart(state.selectedDate)
    val weekEnd = weekStart.plusDays(6)

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 2.dp, bottom = 28.dp),
        ) {
            item {
                ScreenHeader(
                    title = tr("Alltag & Rhythmus", "Everyday rhythm"),
                    subtitle = tr(
                        "Freie Routinen für einen stabilen Alltag",
                        "Freely defined routines for a steady everyday life",
                    ),
                    trailing = {
                        VoiceInputButton(
                            prompt = tr("Routine diktieren", "Dictate routine"),
                            fallbackHint = tr(
                                "z. B. Zähne putzen täglich 7 Uhr 5 Minuten Erinnerung 10 Minuten vorher",
                                "German command, e.g. Zähne putzen täglich 7 Uhr 5 Minuten Erinnerung 10 Minuten vorher",
                            ),
                            onResult = { raw ->
                                editorRoutine = null
                                editorDraft = VoiceParser.parseRoutine(
                                    rawText = raw,
                                    categories = state.categories.map { it.name },
                                )
                                editorVisible = true
                            },
                        )
                    },
                )
            }
            item {
                GlucoseQuickCard(
                    summary = state.glucose,
                    onOpen = onOpenDiabetes,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                )
            }
            item {
                WeekCard(
                    state = state,
                    weekStart = weekStart,
                    weekEnd = weekEnd,
                    weekdayShort = weekdayShort,
                    onPreviousWeek = viewModel::previousWeek,
                    onNextWeek = viewModel::nextWeek,
                    onToday = viewModel::goToToday,
                    onSelectDate = viewModel::selectDate,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                )
            }
            item {
                SelectedDayCard(
                    state = state,
                    weekdayLong = weekdayLong,
                    onToggle = viewModel::toggleCheckin,
                    onEdit = { routine ->
                        editorRoutine = routine
                        editorDraft = null
                        editorVisible = true
                    },
                    onAdd = {
                        editorRoutine = null
                        editorDraft = null
                        editorVisible = true
                    },
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                )
            }
            item {
                MyRoutinesCard(
                    state = state,
                    onEdit = { routine ->
                        editorRoutine = routine
                        editorDraft = null
                        editorVisible = true
                    },
                    onAdd = {
                        editorRoutine = null
                        editorDraft = null
                        editorVisible = true
                    },
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                )
            }
            item {
                SectionCard(
                    title = tr("So funktioniert's", "How it works"),
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                ) {
                    Text(
                        text = tr(
                            "Routinen sind frei definierbar: Name, Tage, Startzeit, Dauer, Kategorie und Notiz bestimmst du selbst. Optional erinnert dich ZeitPlaner rechtzeitig vor dem Start – mit Vorlauf, Kanälen und Eskalation. Hake eine Routine an ihrem Tag ab. Die Serie zählt aufeinanderfolgende geplante Tage – heute bleibt bis Tagesende offen, ein verpasster geplanter Tag setzt die Serie zurück. Die Wochenleiste zeigt, wie gleichmäßig dein Rhythmus läuft.",
                            "Routines are freely definable: you choose the name, days, start time, duration, category and note. Optionally ZeitPlaner reminds you in time before the start – with lead time, channels and escalation. Tick a routine on its scheduled day. The streak counts consecutive scheduled days – today stays open until the end of the day and a missed scheduled day resets the streak. The week strip shows how steady your rhythm is.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }

    if (editorVisible) {
        RoutineEditorDialog(
            initial = editorRoutine,
            initialDraft = editorDraft,
            categories = state.categories,
            weekdayShort = weekdayShort,
            defaultMaxEscalation = state.defaultMaxEscalation,
            onDismiss = {
                editorVisible = false
                editorRoutine = null
                editorDraft = null
            },
            onSave = { name, daysMask, startMinute, durationMinutes, categoryId, notes, reminderEnabled, reminderLeadMinutes, channels, maxEscalation ->
                val editingId = editorRoutine?.id
                scope.launch {
                    when (
                        viewModel.saveRoutine(
                            id = editingId,
                            name = name,
                            daysMask = daysMask,
                            startMinute = startMinute,
                            durationMinutes = durationMinutes,
                            categoryId = categoryId,
                            notes = notes,
                            reminderEnabled = reminderEnabled,
                            reminderLeadMinutes = reminderLeadMinutes,
                            channels = channels,
                            maxEscalation = maxEscalation,
                        )
                    ) {
                        is RoutineSaveResult.Success -> {
                            editorVisible = false
                            editorRoutine = null
                            editorDraft = null
                            snackbarHostState.showSnackbar(savedMessage)
                        }

                        is RoutineSaveResult.Failure -> {
                            snackbarHostState.showSnackbar(saveFailedMessage)
                        }
                    }
                }
            },
            onDelete = editorRoutine?.let { routine ->
                {
                    editorVisible = false
                    deleteTarget = routine
                }
            },
        )
    }

    deleteTarget?.let { routine ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(tr("Routine löschen?", "Delete routine?")) },
            text = {
                Text(
                    tr(
                        "Möchtest du „${routine.name}“ und alle zugehörigen Abhakungen wirklich löschen?",
                        "Do you really want to delete “${routine.name}” and all its check-ins?",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = routine.id
                        deleteTarget = null
                        scope.launch {
                            viewModel.deleteRoutine(id)
                            snackbarHostState.showSnackbar(deletedMessage)
                        }
                    },
                ) {
                    Text(tr("Löschen", "Delete"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(tr("Abbrechen", "Cancel")) }
            },
        )
    }
}

@Composable
private fun GlucoseQuickCard(
    summary: GlucoseQuickSummary,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val english = isEnglishUi()
    SectionCard(
        title = tr("Glukose & Alarme", "Glucose & alarms"),
        subtitle = if (summary.hasReading) {
            tr("Zuletzt gespeicherter Wert", "Latest stored reading")
        } else {
            tr(
                "Werte verwalten und Schwellenwert-Alarme setzen",
                "Manage readings and set threshold alarms",
            )
        },
        modifier = modifier,
    ) {
        val status = summary.status
        val value = summary.valueMgDl
        val timestamp = summary.timestamp
        if (summary.hasReading && status != null && value != null && timestamp != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = glucoseStatusContainer(status),
                contentColor = glucoseStatusContent(status),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(glucoseStatusAccent(status), CircleShape),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = GlucoseCalculator.format(value, summary.unit),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        val ageMinutes = GlucoseCalculator.ageMinutes(timestamp, System.currentTimeMillis())
                        val ageText = if (ageMinutes < 1) {
                            tr("gerade eben", "just now")
                        } else {
                            tr("vor $ageMinutes Min.", "$ageMinutes min ago")
                        }
                        val statusText = glucoseStatusLabel(status, english)
                        Text(
                            text = "$statusText · $ageText",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (!summary.fresh) {
                        MetaChip(
                            text = tr("Älter als 30 Min.", "Older than 30 min"),
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (summary.alarmsEnabled) {
                    tr("Alarme aktiv", "Alarms on")
                } else {
                    tr("Alarme aus", "Alarms off")
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (summary.alarmsEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(onClick = onOpen) {
                Icon(
                    Icons.Rounded.MonitorHeart,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(tr("Öffnen", "Open"))
            }
        }
    }
}

@Composable
private fun WeekCard(
    state: RhythmUiState,
    weekStart: LocalDate,
    weekEnd: LocalDate,
    weekdayShort: List<String>,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onToday: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(
        title = tr("Woche", "Week"),
        modifier = modifier,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPreviousWeek) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = tr("Vorherige Woche", "Previous week"))
            }
            Text(
                text = formatDateRange(weekStart, weekEnd),
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onNextWeek) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = tr("Nächste Woche", "Next week"))
            }
        }
        if (state.selectedDate != state.today) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TextButton(onClick = onToday) {
                    Text(tr("Zu heute springen", "Jump to today"))
                }
            }
        } else {
            Spacer(Modifier.height(4.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            state.weekDays.forEachIndexed { index, day ->
                val complete = day.scheduled > 0 && day.completed >= day.scheduled
                val container = when {
                    day.isSelected -> MaterialTheme.colorScheme.primaryContainer
                    complete -> TrafficGreenContainer
                    day.completed > 0 -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    day.isFuture -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                }
                val content = when {
                    day.isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                    complete -> TrafficGreenContent
                    day.completed > 0 -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(container)
                        .clickable { onSelectDate(day.date) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = weekdayShort.getOrElse(index) { "" },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = content,
                    )
                    Text(
                        text = day.date.dayOfMonth.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = content,
                    )
                    Text(
                        text = if (day.scheduled == 0) "–" else "${day.completed}/${day.scheduled}",
                        style = MaterialTheme.typography.labelSmall,
                        color = content,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .background(
                                color = if (day.isToday) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = CircleShape,
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedDayCard(
    state: RhythmUiState,
    weekdayLong: List<String>,
    onToggle: (Long) -> Unit,
    onEdit: (RoutineEntity) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isToday = state.selectedDate == state.today
    val isFuture = state.selectedDate.isAfter(state.today)
    val dayName = weekdayLong.getOrElse(state.selectedDate.dayOfWeek.value - 1) { "" }
    val title = if (isToday) {
        tr("Heute · $dayName, ${formatDate(state.selectedDate)}", "Today · $dayName, ${formatDate(state.selectedDate)}")
    } else {
        "$dayName, ${formatDate(state.selectedDate)}"
    }
    val subtitle = when {
        isFuture -> tr(
            "Zukunft – Abhaken ist ab dem Tag selbst möglich.",
            "Future – check-in is possible from the day itself.",
        )
        state.selectedScheduled == 0 -> tr(
            "Keine Routine für diesen Tag geplant.",
            "No routines scheduled for this day.",
        )
        else -> tr(
            "${state.selectedCompleted} von ${state.selectedScheduled} erledigt",
            "${state.selectedCompleted} of ${state.selectedScheduled} done",
        )
    }

    SectionCard(title = title, subtitle = subtitle, modifier = modifier) {
        if (state.selectedScheduled > 0) {
            LinearProgressIndicator(
                progress = { state.selectedCompleted.toFloat() / state.selectedScheduled.toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                strokeCap = StrokeCap.Round,
            )
            Spacer(Modifier.height(8.dp))
        }
        if (state.selectedDayRoutines.isEmpty()) {
            Text(
                text = tr(
                    "Für diesen Tag ist noch nichts geplant. Lege eine Routine an, die zu deinem Alltag passt.",
                    "Nothing is planned for this day yet. Create a routine that fits your everyday life.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(tr("Routine hinzufügen", "Add routine"))
            }
        } else {
            state.selectedDayRoutines.forEach { row ->
                SelectedRoutineRow(
                    row = row,
                    isFuture = isFuture,
                    onToggle = { onToggle(row.routine.id) },
                    onEdit = { onEdit(row.routine) },
                )
            }
        }
    }
}

@Composable
private fun SelectedRoutineRow(
    row: RoutineRow,
    isFuture: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
) {
    val routine = row.routine
    val endMinute = routine.startMinute + routine.durationMinutes
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Checkbox(
            checked = row.completedOnSelectedDay,
            onCheckedChange = { onToggle() },
            enabled = !isFuture,
        )
        Spacer(Modifier.width(4.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${formatTimeOfDay(routine.startMinute)}–${formatTimeOfDay(endMinute)} · ${formatDuration(routine.durationMinutes)}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = routine.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textDecoration = if (row.completedOnSelectedDay) TextDecoration.LineThrough else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (routine.notes.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = routine.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(5.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                CategoryBadge(
                    category = row.category,
                    fallbackText = tr("Ohne Kategorie", "No category"),
                )
                MetaChip(
                    text = streakText(row.streak),
                    containerColor = if (row.streak > 0) TrafficYellowContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (row.streak > 0) TrafficYellowContent else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (routine.reminderEnabled) {
                    MetaChip(text = reminderChipText(routine))
                }
            }
        }
        IconButton(onClick = onEdit) {
            Icon(Icons.Rounded.Edit, contentDescription = tr("Routine bearbeiten", "Edit routine"))
        }
    }
}

@Composable
private fun MyRoutinesCard(
    state: RhythmUiState,
    onEdit: (RoutineEntity) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(
        title = tr("Meine Routinen", "My routines"),
        subtitle = tr(
            "Tage, Startzeit, Dauer, Kategorie und Notiz frei definierbar",
            "Days, start time, duration, category and note freely definable",
        ),
        modifier = modifier,
    ) {
        if (state.allRoutines.isEmpty()) {
            Text(
                text = tr(
                    "Noch keine Routinen. Starte mit einem kleinen wiederkehrenden Schritt, zum Beispiel 10 Minuten aufräumen oder 15 Minuten Pause.",
                    "No routines yet. Start with a small recurring step, for example 10 minutes of tidying or a 15-minute break.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            state.allRoutines.forEachIndexed { index, row ->
                if (index > 0) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                }
                val routine = row.routine
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onEdit(routine) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = routine.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${daysSummary(routine.daysMask)} · ${formatTimeOfDay(routine.startMinute)} · ${formatDuration(routine.durationMinutes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (row.category != null) {
                                CategoryBadge(category = row.category)
                            }
                            MetaChip(
                                text = tr(
                                    "Diese Woche ${row.weekSummary.completed}/${row.weekSummary.scheduled}",
                                    "This week ${row.weekSummary.completed}/${row.weekSummary.scheduled}",
                                ),
                            )
                            if (routine.reminderEnabled) {
                                MetaChip(text = reminderChipText(routine))
                            }
                            if (row.streak > 0) {
                                MetaChip(
                                    text = streakText(row.streak),
                                    containerColor = TrafficYellowContainer,
                                    contentColor = TrafficYellowContent,
                                )
                            }
                        }
                    }
                    IconButton(onClick = { onEdit(routine) }) {
                        Icon(Icons.Rounded.Edit, contentDescription = tr("Routine bearbeiten", "Edit routine"))
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(tr("Neue Routine", "New routine"))
        }
    }
}

@Composable
private fun reminderChipText(routine: RoutineEntity): String {
    val lead = when {
        routine.reminderLeadMinutes <= 0 -> tr("zum Start", "at start")
        routine.reminderLeadMinutes < 60 -> tr(
            "${routine.reminderLeadMinutes} Min vorher",
            "${routine.reminderLeadMinutes} min before",
        )
        routine.reminderLeadMinutes == 60 -> tr("1 Std vorher", "1 h before")
        else -> tr("${routine.reminderLeadMinutes / 60} Std vorher", "${routine.reminderLeadMinutes / 60} h before")
    }
    return "⏰ $lead"
}

@Composable
private fun leadOptionLabel(minutes: Int): String = when {
    minutes <= 0 -> tr("Zum Start", "At start")
    minutes < 60 -> tr("$minutes Minuten vorher", "$minutes minutes before")
    minutes == 60 -> tr("1 Stunde vorher", "1 hour before")
    else -> tr("${minutes / 60} Stunden vorher", "${minutes / 60} hours before")
}

@Composable
private fun streakText(streak: Int): String = when (streak) {
    0 -> tr("Noch keine Serie", "No streak yet")
    1 -> tr("🔥 1 Tag Serie", "🔥 1-day streak")
    else -> tr("🔥 $streak Tage Serie", "🔥 $streak-day streak")
}

@Composable
private fun daysSummary(daysMask: Int): String {
    val mask = RhythmCalculator.normalizeMask(daysMask)
    if (mask == 0) return "–"
    if (mask == RhythmCalculator.ALL_DAYS_MASK) return tr("Täglich", "Daily")
    if (mask == RhythmCalculator.WEEKDAYS_MASK) return tr("Mo–Fr", "Mon–Fri")
    if (mask == RhythmCalculator.WEEKEND_MASK) return tr("Wochenende", "Weekend")
    val labels = if (isEnglishUi()) {
        listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    } else {
        listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
    }
    return labels.filterIndexed { index, _ -> (mask and (1 shl index)) != 0 }.joinToString(", ")
}

@Composable
private fun RoutineEditorDialog(
    initial: RoutineEntity?,
    initialDraft: ParsedRoutineDraft?,
    categories: List<CategoryEntity>,
    weekdayShort: List<String>,
    defaultMaxEscalation: Int,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        daysMask: Int,
        startMinute: Int,
        durationMinutes: Int,
        categoryId: Long?,
        notes: String,
        reminderEnabled: Boolean,
        reminderLeadMinutes: Int,
        channels: Int,
        maxEscalation: Int,
    ) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val draft = initialDraft
    val initialKey = initial?.id?.takeIf { it > 0L } ?: (-1L - (draft?.hashCode()?.toLong() ?: 0L))
    val draftCategoryId = draft?.categoryName
        ?.let { name -> categories.firstOrNull { it.name.equals(name, ignoreCase = true) }?.id }
        ?: 0L
    var name by remember(initialKey) { mutableStateOf(draft?.name ?: initial?.name ?: "") }
    var daysMask by remember(initialKey) {
        mutableIntStateOf(
            RhythmCalculator.normalizeMask(
                draft?.daysMask ?: initial?.daysMask ?: RhythmCalculator.ALL_DAYS_MASK,
            ),
        )
    }
    var startMinute by remember(initialKey) { mutableIntStateOf(draft?.startMinute ?: initial?.startMinute ?: 8 * 60) }
    var durationText by remember(initialKey) {
        mutableStateOf((draft?.durationMinutes ?: initial?.durationMinutes ?: 15).toString())
    }
    var categoryId by remember(initialKey) {
        mutableLongStateOf(if (draft != null) draftCategoryId else (initial?.categoryId ?: 0L))
    }
    var notes by remember(initialKey) { mutableStateOf(initial?.notes ?: "") }
    var reminderEnabled by remember(initialKey) {
        mutableStateOf(draft?.reminderEnabled ?: initial?.reminderEnabled ?: false)
    }
    var reminderLead by remember(initialKey) {
        mutableIntStateOf(
            RoutineReminderCalculator.normalizeLead(
                draft?.reminderLeadMinutes ?: initial?.reminderLeadMinutes ?: 0,
            ),
        )
    }
    var channels by remember(initialKey) {
        mutableIntStateOf(
            ReminderChannels.normalizeRoutine(
                draft?.channels ?: initial?.channels ?: ReminderChannels.NOTIFICATION,
            ),
        )
    }
    var maxEscalation by remember(initialKey) {
        mutableIntStateOf(
            (draft?.maxEscalation ?: initial?.maxEscalation ?: defaultMaxEscalation).coerceIn(0, 5),
        )
    }
    var localError by remember(initialKey) { mutableStateOf<String?>(null) }
    val channelOptions = listOf(
        Triple(ReminderChannels.VIBRATION, "Vibration", "Vibration"),
        Triple(ReminderChannels.TTS, "Sprachansage", "Voice announcement"),
        Triple(ReminderChannels.FULLSCREEN, "Vollbild", "Fullscreen"),
        Triple(ReminderChannels.OVERLAY, "Overlay", "Overlay"),
    )

    val errorName = tr("Bitte gib der Routine einen Namen.", "Please give the routine a name.")
    val errorDays = tr("Bitte wähle mindestens einen Tag.", "Please choose at least one day.")
    val errorDuration = tr(
        "Die Dauer muss zwischen 5 und 600 Minuten liegen.",
        "Duration must be between 5 and 600 minutes.",
    )
    val categoryOptions = listOf(0L to tr("Ohne Kategorie", "No category")) +
        categories.map { category -> category.id to "${category.icon} ${category.name}" }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial == null) tr("Neue Routine", "New routine") else tr("Routine bearbeiten", "Edit routine"),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80); localError = null },
                    label = { Text(tr("Name", "Name")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = tr("Tage", "Days"),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    weekdayShort.forEachIndexed { index, label ->
                        val bit = 1 shl index
                        val selected = (daysMask and bit) != 0
                        FilterChip(
                            selected = selected,
                            onClick = {
                                daysMask = daysMask xor bit
                                localError = null
                            },
                            label = { Text(label) },
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(
                        onClick = { daysMask = RhythmCalculator.ALL_DAYS_MASK; localError = null },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) { Text(tr("Täglich", "Daily")) }
                    TextButton(
                        onClick = { daysMask = RhythmCalculator.WEEKDAYS_MASK; localError = null },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) { Text(tr("Mo–Fr", "Mon–Fri")) }
                    TextButton(
                        onClick = { daysMask = RhythmCalculator.WEEKEND_MASK; localError = null },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) { Text(tr("Wochenende", "Weekend")) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TimePickerField(
                        label = tr("Start", "Start"),
                        minuteOfDay = startMinute,
                        onMinuteChange = { startMinute = it.coerceIn(0, 1439) },
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = durationText,
                        onValueChange = { durationText = it.filter { ch -> ch.isDigit() }.take(3); localError = null },
                        label = { Text(tr("Dauer", "Duration")) },
                        suffix = { Text("Min") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("Erinnerung", "Reminder"),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = tr("Optional – zusätzlich zum Check-in", "Optional – in addition to check-in"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = reminderEnabled,
                        onCheckedChange = { reminderEnabled = it },
                    )
                }
                if (reminderEnabled) {
                    DropdownField(
                        label = tr("Vorlauf", "Lead time"),
                        selected = reminderLead,
                        options = RoutineReminderCalculator.LEAD_OPTIONS.map { it to leadOptionLabel(it) },
                        onSelect = { reminderLead = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = tr("Kanäle (Benachrichtigung immer aktiv)", "Channels (notification always on)"),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        channelOptions.forEach { (bit, de, en) ->
                            val selected = (channels and bit) != 0
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    channels = ReminderChannels.normalizeRoutine(
                                        if (selected) {
                                            (channels and bit.inv()) or ReminderChannels.NOTIFICATION
                                        } else {
                                            channels or bit
                                        },
                                    )
                                },
                                label = { Text(tr(de, en)) },
                            )
                        }
                    }
                    Text(
                        text = tr(
                            "Geofence ist für Routinen nicht verfügbar.",
                            "Geofence is not available for routines.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = tr(
                            "Maximale Eskalationsstufe: $maxEscalation von 5",
                            "Maximum escalation level: $maxEscalation of 5",
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Slider(
                        value = maxEscalation.toFloat(),
                        onValueChange = { maxEscalation = it.roundToInt().coerceIn(0, 5) },
                        valueRange = 0f..5f,
                        steps = 4,
                    )
                    Text(
                        text = tr(
                            "„Später“ erhöht die Stufe bis zum Maximum; die globalen Ruhezeiten gelten auch für Routinen.",
                            "“Later” raises the level up to the maximum; global quiet hours also apply to routines.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownField(
                    label = tr("Kategorie (optional)", "Category (optional)"),
                    selected = categoryId,
                    options = categoryOptions,
                    onSelect = { categoryId = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(600) },
                    label = { Text(tr("Notiz (optional)", "Note (optional)")) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (localError != null) {
                    Text(
                        text = localError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val cleanName = name.trim()
                    val duration = durationText.toIntOrNull()
                    when {
                        cleanName.isEmpty() -> localError = errorName
                        RhythmCalculator.normalizeMask(daysMask) == 0 -> localError = errorDays
                        duration == null || duration !in 5..600 -> localError = errorDuration
                        else -> {
                            localError = null
                            onSave(
                                cleanName,
                                RhythmCalculator.normalizeMask(daysMask),
                                startMinute,
                                duration,
                                categoryId.takeIf { it > 0L },
                                notes.trim(),
                                reminderEnabled,
                                if (reminderEnabled) reminderLead else 0,
                                ReminderChannels.normalizeRoutine(channels or ReminderChannels.NOTIFICATION),
                                maxEscalation,
                            )
                        }
                    }
                },
            ) { Text(tr("Speichern", "Save")) }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(tr("Löschen", "Delete"), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) }
            }
        },
    )
}
