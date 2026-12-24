@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package de.zeitplaner.app.ui.plan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.zeitplaner.app.data.local.CategoryEntity
import de.zeitplaner.app.data.local.TaskEntity
import de.zeitplaner.app.domain.model.PlanMode
import de.zeitplaner.app.domain.planner.CategoryLoad
import de.zeitplaner.app.domain.planner.EarliestInfeasibleReason
import de.zeitplaner.app.domain.planner.EarliestPeriodOutcome
import de.zeitplaner.app.domain.planner.IsoWeeks
import de.zeitplaner.app.domain.planner.PeriodType
import de.zeitplaner.app.domain.planner.PlanningAnalysis
import de.zeitplaner.app.domain.planner.PlanningWarning
import de.zeitplaner.app.domain.planner.RealismSuggestion
import de.zeitplaner.app.domain.planner.TrafficLight
import de.zeitplaner.app.domain.planner.WeekSpan
import de.zeitplaner.app.ui.components.DropdownField
import de.zeitplaner.app.ui.components.InfoBanner
import de.zeitplaner.app.ui.components.ScreenHeader
import de.zeitplaner.app.ui.components.SectionCard
import de.zeitplaner.app.ui.components.SmallStepper
import de.zeitplaner.app.ui.components.trafficAccent
import de.zeitplaner.app.ui.components.trafficContainer
import de.zeitplaner.app.ui.components.trafficContent
import de.zeitplaner.app.ui.theme.TrafficRedContainer
import de.zeitplaner.app.ui.theme.TrafficRedContent
import de.zeitplaner.app.ui.theme.TrafficYellowContainer
import de.zeitplaner.app.ui.theme.TrafficYellowContent
import de.zeitplaner.app.ui.util.emoji
import de.zeitplaner.app.ui.util.formatDate
import de.zeitplaner.app.ui.util.formatDateRange
import de.zeitplaner.app.ui.util.formatDuration
import de.zeitplaner.app.ui.util.formatPercent
import de.zeitplaner.app.ui.util.formatWeekRef
import de.zeitplaner.app.ui.util.formatWeekSpan
import de.zeitplaner.app.ui.util.formatWeeklyHours
import de.zeitplaner.app.ui.util.label
import de.zeitplaner.app.ui.util.recurrenceDescription
import de.zeitplaner.app.ui.util.tr
import de.zeitplaner.app.ui.voice.VoiceInputButton

@Composable
fun PlanScreen(
    viewModel: PlanViewModel = hiltViewModel(),
    onOpenPlanner: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val savedPrefix = tr("Plan gespeichert", "Plan saved")

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is PlanEvent.Message -> snackbarHostState.showSnackbar(event.text)
                is PlanEvent.Saved -> {
                    if (event.openInPlanner) {
                        onOpenPlanner()
                    } else {
                        snackbarHostState.showSnackbar("$savedPrefix: ${event.planName}")
                    }
                }
            }
        }
    }

    val form = state.form
    val canSave = when (form.mode) {
        PlanMode.PERIOD -> state.effectiveSelectedIds.isNotEmpty() && state.analysis != null
        PlanMode.EARLIEST -> state.earliestOutcome?.found == true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            ScreenHeader(
                title = tr("Planen", "Plan"),
                subtitle = tr(
                    "Realismus-Check & Zeitraumberechnung",
                    "Realism check & period calculation",
                ),
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { ModeSelector(selected = form.mode, onSelect = viewModel::setMode) }
                item {
                    if (form.mode == PlanMode.PERIOD) {
                        PeriodCard(state = state, viewModel = viewModel)
                    } else {
                        StartPointCard(state = state, viewModel = viewModel)
                    }
                }
                item { TaskSelectionCard(state = state, viewModel = viewModel) }
                item {
                    SectionCard(title = tr("3. Ergebnis", "3. Result")) {
                        when (form.mode) {
                            PlanMode.PERIOD -> {
                                val analysis = state.analysis
                                if (state.effectiveSelectedIds.isEmpty() || analysis == null) {
                                    ResultPlaceholder(
                                        tr(
                                            "Wähle oben Aufgaben aus. Sobald mindestens eine Aufgabe gewählt ist, erscheint hier die Ampel-Bewertung mit Auslastung pro Kategorie und Verbesserungsvorschlägen.",
                                            "Select tasks above. As soon as at least one task is chosen, the traffic-light rating with per-category utilization and suggestions appears here.",
                                        ),
                                    )
                                } else {
                                    AnalysisContent(analysis = analysis)
                                }
                            }

                            PlanMode.EARLIEST -> {
                                val outcome = state.earliestOutcome
                                if (state.effectiveSelectedIds.isEmpty() || outcome == null) {
                                    ResultPlaceholder(
                                        tr(
                                            "Wähle oben Aufgaben und einen Startpunkt. Der Rechner sucht dann den frühesten Zeitraum, in dem alle gewählten Aufgaben realistisch Platz haben.",
                                            "Select tasks and a start point above. The calculator then finds the earliest period in which all selected tasks fit realistically.",
                                        ),
                                    )
                                } else if (outcome.found) {
                                    FoundEarliestContent(outcome)
                                } else {
                                    NotFoundContent(outcome)
                                }
                            }
                        }
                    }
                }
                if (canSave) {
                    item { SavePlanCard(state = state, viewModel = viewModel) }
                }
                item { FormulaHintCard() }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun ModeSelector(selected: PlanMode, onSelect: (PlanMode) -> Unit) {
    val modes = PlanMode.values()
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        modes.forEachIndexed { index, mode ->
            SegmentedButton(
                selected = selected == mode,
                onClick = { onSelect(mode) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                label = {
                    Text(
                        text = mode.label(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 13.sp,
                    )
                },
            )
        }
    }
}

@Composable
private fun PeriodCard(state: PlanUiState, viewModel: PlanViewModel) {
    val form = state.form
    val maxWeek = IsoWeeks.weeksInYear(form.selectedYear)
    SectionCard(
        title = tr("1. Zeitraum wählen", "1. Choose period"),
        subtitle = tr(
            "Quartal, Monat oder beliebige Kalenderwochen – auch per Sprache.",
            "Quarter, month or any calendar weeks – also by voice.",
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = tr("Jahr", "Year"),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            SmallStepper(
                text = form.selectedYear.toString(),
                onDecrease = { viewModel.setSelectedYear(form.selectedYear - 1) },
                onIncrease = { viewModel.setSelectedYear(form.selectedYear + 1) },
                decreaseEnabled = form.selectedYear > 2000,
                increaseEnabled = form.selectedYear < 2100,
                decreaseDescription = tr("Vorheriges Jahr", "Previous year"),
                increaseDescription = tr("Nächstes Jahr", "Next year"),
            )
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PeriodType.values().forEach { type ->
                FilterChip(
                    selected = form.periodType == type,
                    onClick = { viewModel.setPeriodType(type) },
                    label = { Text(periodTypeLabel(type)) },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        when (form.periodType) {
            PeriodType.QUARTER -> {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    (1..4).forEach { quarter ->
                        FilterChip(
                            selected = form.quarter == quarter,
                            onClick = { viewModel.setQuarter(quarter) },
                            label = { Text("Q$quarter") },
                        )
                    }
                }
            }

            PeriodType.MONTH -> {
                DropdownField(
                    label = tr("Monat", "Month"),
                    selected = form.month,
                    options = (1..12).map { it to monthName(it) },
                    onSelect = viewModel::setMonth,
                )
            }

            PeriodType.CUSTOM -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DropdownField(
                        label = tr("Von KW", "From CW"),
                        selected = form.customStartWeek,
                        options = (1..maxWeek).map { it to "KW $it" },
                        onSelect = viewModel::setCustomStartWeek,
                        modifier = Modifier.weight(1f),
                    )
                    DropdownField(
                        label = tr("Bis KW", "To CW"),
                        selected = form.customEndWeek,
                        options = (form.customStartWeek..maxWeek).map { it to "KW $it" },
                        onSelect = viewModel::setCustomEndWeek,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Text(
                    text = formatWeekSpan(state.span),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = spanDateLine(state.span),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        VoiceInputButton(
            prompt = tr("Zeitraum diktieren", "Dictate period"),
            fallbackHint = tr(
                "z. B. März 2027, Q2 2026, KW 10 bis 20",
                "German command, e.g. März 2027, Q2 2026, KW 10 bis 20",
            ),
            onResult = viewModel::onVoicePeriod,
            label = tr("Zeitraum diktieren", "Dictate period"),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun StartPointCard(state: PlanUiState, viewModel: PlanViewModel) {
    val form = state.form
    val maxWeek = IsoWeeks.weeksInYear(form.earliestYear)
    SectionCard(
        title = tr("1. Startpunkt wählen", "1. Choose start point"),
        subtitle = tr(
            "Die Berechnung beginnt in dieser Kalenderwoche und sucht den frühesten realistischen Zeitraum.",
            "The calculation starts in this calendar week and finds the earliest realistic period.",
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = tr("Startjahr", "Start year"),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            SmallStepper(
                text = form.earliestYear.toString(),
                onDecrease = { viewModel.stepEarliestYear(-1) },
                onIncrease = { viewModel.stepEarliestYear(1) },
                decreaseEnabled = form.earliestYear > 2000,
                increaseEnabled = form.earliestYear < 2100,
                decreaseDescription = tr("Vorheriges Jahr", "Previous year"),
                increaseDescription = tr("Nächstes Jahr", "Next year"),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = tr("Start-KW", "Start CW"),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            SmallStepper(
                text = tr("KW ${state.earliestStart.week}", "CW ${state.earliestStart.week}"),
                onDecrease = { viewModel.stepEarliestWeek(-1) },
                onIncrease = { viewModel.stepEarliestWeek(1) },
                decreaseEnabled = form.earliestWeek > 1,
                increaseEnabled = form.earliestWeek < maxWeek,
                decreaseDescription = tr("Frühere Woche", "Earlier week"),
                increaseDescription = tr("Spätere Woche", "Later week"),
            )
        }
        Spacer(Modifier.height(12.dp))
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Text(
                    text = tr(
                        "Start: ${formatWeekRef(state.earliestStart)}",
                        "Start: ${formatWeekRef(state.earliestStart)}",
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = tr(
                        "Wochenbeginn: ${formatDate(state.earliestStart.startDate(), "EEEE, dd.MM.yyyy")}",
                        "Week begins: ${formatDate(state.earliestStart.startDate(), "EEEE, dd.MM.yyyy")}",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        VoiceInputButton(
            prompt = tr("Startpunkt diktieren", "Dictate start point"),
            fallbackHint = tr(
                "z. B. ab KW 40, nächste Woche, im März 2027",
                "German command, e.g. ab KW 40, nächste Woche, im März 2027",
            ),
            onResult = viewModel::onVoicePeriod,
            label = tr("Startpunkt diktieren", "Dictate start point"),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun TaskSelectionCard(state: PlanUiState, viewModel: PlanViewModel) {
    val selectedCount = state.effectiveSelectedIds.size
    val mode = state.form.mode
    SectionCard(
        title = tr("2. Aufgaben wählen", "2. Choose tasks"),
        subtitle = tr(
            "Einzeln, mehrere oder alle. Wiederholungen werden im Zeitraum automatisch mitgezählt; erledigte einmalige Aufgaben bleiben außen vor.",
            "Single, several or all. Recurrences are counted automatically within the period; completed one-time tasks are left out.",
        ),
    ) {
        if (state.selectableTasks.isEmpty()) {
            InfoBanner(
                text = tr(
                    "Es gibt noch keine offenen Aufgaben. Lege zuerst im Tab „Aufgaben“ eine Aufgabe an.",
                    "There are no open tasks yet. Create a task in the “Tasks” tab first.",
                ),
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (mode == PlanMode.PERIOD) {
                        tr(
                            "$selectedCount von ${state.selectableTasks.size} ausgewählt",
                            "$selectedCount of ${state.selectableTasks.size} selected",
                        )
                    } else {
                        tr(
                            "$selectedCount von ${state.selectableTasks.size} ausgewählt",
                            "$selectedCount of ${state.selectableTasks.size} selected",
                        )
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = viewModel::selectAll,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text(tr("Alle auswählen", "Select all"))
                }
                TextButton(
                    onClick = viewModel::clearSelection,
                    enabled = selectedCount > 0,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text(tr("Auswahl löschen", "Clear selection"))
                }
            }
            Spacer(Modifier.height(4.dp))
            val previewEnabled = mode == PlanMode.PERIOD
            state.selectableTasks.forEachIndexed { index, task ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 2.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                }
                TaskSelectRow(
                    task = task,
                    category = state.categoriesById[task.categoryId],
                    selected = task.id in state.effectiveSelectedIds,
                    occurrencePreview = if (previewEnabled) state.previewOccurrences[task.id] ?: 0 else null,
                    onToggle = { viewModel.toggleTask(task.id) },
                )
            }
        }
    }
}

@Composable
private fun TaskSelectRow(
    task: TaskEntity,
    category: CategoryEntity?,
    selected: Boolean,
    occurrencePreview: Int?,
    onToggle: () -> Unit,
) {
    val categoryLabel = category?.let { "${it.icon} ${it.name}" } ?: "–"
    val meta = if (occurrencePreview != null) {
        "$categoryLabel · ${recurrenceDescription(task.recurrence, task.recurrenceNWeeks)}"
    } else {
        "$categoryLabel · ${formatDuration(task.estimatedMinutes)} · ${recurrenceDescription(task.recurrence, task.recurrenceNWeeks)}"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = selected, onCheckedChange = { onToggle() })
        Spacer(Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (occurrencePreview != null) {
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                if (occurrencePreview == 0) {
                    Text(
                        text = tr("0× im Zeitraum", "0× in period"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                    )
                } else {
                    Text(
                        text = "$occurrencePreview×",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = formatDuration(occurrencePreview * task.estimatedMinutes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultPlaceholder(text: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(14.dp),
        )
    }
}

@Composable
private fun AnalysisContent(analysis: PlanningAnalysis) {
    val light = analysis.trafficLight
    val content = trafficContent(light)
    val accent = trafficAccent(light)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = trafficContainer(light),
        contentColor = content,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = light.emoji(), fontSize = 28.sp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = light.label(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = tr("Auslastung", "Utilization"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    text = formatPercent(analysis.utilization),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { utilizationFraction(analysis.utilization) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(6.dp)),
                color = accent,
                trackColor = Color.White.copy(alpha = 0.6f),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = tr(
                    "Bedarf: ${formatDuration(analysis.totalDemandMinutes)} · Verfügbar: ${formatDuration(analysis.totalCapacityMinutes)} · ${analysis.weeks} ${if (analysis.weeks == 1) "Woche" else "Wochen"}",
                    "Demand: ${formatDuration(analysis.totalDemandMinutes)} · Available: ${formatDuration(analysis.totalCapacityMinutes)} · ${analysis.weeks} ${if (analysis.weeks == 1) "week" else "weeks"}",
                ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            val occurrences = analysis.taskDemands.sumOf { it.occurrences }
            val taskCount = analysis.taskDemands.size
            Spacer(Modifier.height(2.dp))
            Text(
                text = tr(
                    "$taskCount ${if (taskCount == 1) "Aufgabe" else "Aufgaben"} · $occurrences ${if (occurrences == 1) "Einsatz" else "Einsätze"} im Zeitraum",
                    "$taskCount ${if (taskCount == 1) "task" else "tasks"} · $occurrences ${if (occurrences == 1) "occurrence" else "occurrences"} in the period",
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    Spacer(Modifier.height(14.dp))
    Text(
        text = tr("Auslastung nach Kategorie", "Utilization by category"),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.height(6.dp))
    analysis.categoryLoads.forEachIndexed { index, load ->
        if (index > 0) Spacer(Modifier.height(10.dp))
        CategoryLoadRow(load)
    }

    if (analysis.warnings.isNotEmpty()) {
        Spacer(Modifier.height(14.dp))
        WarningsBox(analysis.warnings)
    }

    val suggestion = analysis.suggestion
    if (suggestion != null) {
        Spacer(Modifier.height(14.dp))
        SuggestionBox(suggestion = suggestion, currentWeeks = analysis.weeks)
    }
}

@Composable
private fun CategoryLoadRow(load: CategoryLoad) {
    val light = load.trafficLight
    val fraction = utilizationFraction(load.utilization)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = load.category.icon, fontSize = 20.sp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = load.category.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatPercent(load.utilization),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(5.dp)),
            color = trafficAccent(light),
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = tr(
                "${formatDuration(load.demandMinutes)} von ${formatDuration(load.capacityMinutes)} · ${load.occurrences}× · ${load.taskCount} ${if (load.taskCount == 1) "Aufgabe" else "Aufgaben"} · ${formatWeeklyHours(load.category.weeklyMinutes)}/Woche",
                "${formatDuration(load.demandMinutes)} of ${formatDuration(load.capacityMinutes)} · ${load.occurrences}× · ${load.taskCount} ${if (load.taskCount == 1) "task" else "tasks"} · ${formatWeeklyHours(load.category.weeklyMinutes)}/week",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WarningsBox(warnings: List<PlanningWarning>) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = TrafficYellowContainer,
        contentColor = TrafficYellowContent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                text = tr("Hinweise", "Notes"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            warnings.forEach { warning ->
                Row(
                    modifier = Modifier.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text("•", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = warningText(warning),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun warningText(warning: PlanningWarning): String = when (warning) {
    is PlanningWarning.NoOccurrence -> tr(
        "„${warning.taskName}“ hat im gewählten Zeitraum keine Ausführung (Wiederholung oder Startdatum).",
        "“${warning.taskName}” has no occurrence in the selected period (recurrence or start date).",
    )

    is PlanningWarning.AllowedWeeksOutside -> tr(
        "„${warning.taskName}“ ist nur für KW ${warning.allowedWeeks.joinToString(", ")} erlaubt. Der Aufwand wird trotzdem eingeplant.",
        "“${warning.taskName}” is only allowed in CW ${warning.allowedWeeks.joinToString(", ")}. Its effort is still included.",
    )

    is PlanningWarning.TimeWindowShorterThanTask -> tr(
        "Das Tageszeit-Fenster von „${warning.taskName}“ (${formatDuration(warning.windowMinutes)}) ist kürzer als der geschätzte Aufwand (${warning.estimatedMinutes} Min).",
        "The time-of-day window of “${warning.taskName}” (${formatDuration(warning.windowMinutes)}) is shorter than the estimated effort (${warning.estimatedMinutes} min).",
    )

    is PlanningWarning.ZeroCategoryCapacity -> tr(
        "Für die Kategorie „${warning.categoryName}“ sind 0 Stunden pro Woche hinterlegt. Erhöhe sie in den Einstellungen.",
        "The category “${warning.categoryName}” has 0 hours per week configured. Increase it in settings.",
    )
}

@Composable
private fun SuggestionBox(suggestion: RealismSuggestion, currentWeeks: Int) {
    val options = mutableListOf<String>()

    if (suggestion.tasksToMove.isNotEmpty()) {
        val count = suggestion.tasksToMove.size
        val names = suggestion.tasksToMove.take(3).joinToString(", ") { "„${it.task.name}“" }
        options.add(
            if (count == 1) {
                tr(
                    "Verschiebe $names in einen anderen Zeitraum oder streiche die Aufgabe.",
                    "Move $names to another period or drop the task.",
                )
            } else {
                tr(
                    "Verschiebe $count Aufgaben in einen anderen Zeitraum oder streiche sie: $names${if (count > 3) " …" else ""}.",
                    "Move $count tasks to another period or drop them: $names${if (count > 3) " …" else ""}.",
                )
            },
        )
    }

    val extensionWeeks = suggestion.extensionWeeks
    val zeroOverloaded = suggestion.overloadedCategories.filter { it.category.weeklyMinutes <= 0 }
    val extensionText = when {
        extensionWeeks != null -> tr(
            "Verlängere den Zeitraum um $extensionWeeks ${if (extensionWeeks == 1) "Woche" else "Wochen"} auf ${currentWeeks + extensionWeeks} Wochen.",
            "Extend the period by $extensionWeeks ${if (extensionWeeks == 1) "week" else "weeks"} to ${currentWeeks + extensionWeeks} weeks.",
        )

        zeroOverloaded.isNotEmpty() -> tr(
            "Erhöhe die Wochenstunden für ${zeroOverloaded.joinToString(", ") { "„${it.category.name}“" }} in den Einstellungen – aktuell sind dort 0 Stunden hinterlegt.",
            "Increase the weekly hours for ${zeroOverloaded.joinToString(", ") { "“${it.category.name}”" }} in settings – currently 0 hours are configured.",
        )

        else -> tr(
            "Eine Verlängerung allein genügt nicht, weil wiederkehrende Aufgaben die Kategorie dauerhaft überlasten. Erhöhe die Wochenstunden oder reduziere die Wiederholung.",
            "Extending alone is not enough because recurring tasks permanently overload the category. Increase the weekly hours or reduce the recurrence.",
        )
    }
    options.add(extensionText)

    val splitCandidates = suggestion.splitCandidates
    options.add(
        if (splitCandidates.isNotEmpty()) {
            tr(
                "Zerlege große Aufgaben in kleinere Schritte, z. B. „${splitCandidates.first().task.name}“ (${splitCandidates.first().task.estimatedMinutes} Min) in Teile von 30–60 Minuten mit eigener Erinnerung.",
                "Split large tasks into smaller steps, e.g. “${splitCandidates.first().task.name}” (${splitCandidates.first().task.estimatedMinutes} min) into parts of 30–60 minutes with their own reminder.",
            )
        } else {
            tr(
                "Zerlege große Aufgaben in kleinere Schritte mit eigener Erinnerung, damit die Zeit realistisch geschätzt wird.",
                "Split large tasks into smaller steps with their own reminder so the time is estimated realistically.",
            )
        },
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = tr("So wird der Plan realistisch", "How to make the plan realistic"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = tr(
                    "Du brauchst ${formatDuration(suggestion.extraMinutes)} mehr Zeit.",
                    "You need ${formatDuration(suggestion.extraMinutes)} more time.",
                ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TrafficRedContent,
            )
            Spacer(Modifier.height(10.dp))
            options.forEachIndexed { index, option ->
                Row(
                    modifier = Modifier.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.width(24.dp),
                    ) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 3.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = option,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun FoundEarliestContent(outcome: EarliestPeriodOutcome) {
    val span = outcome.span ?: return
    val analysis = outcome.analysis ?: return
    Text(
        text = tr("Frühester realistischer Zeitraum", "Earliest realistic period"),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
    Spacer(Modifier.height(2.dp))
    Text(
        text = formatWeekSpan(span),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text = spanDateLine(span),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(4.dp))
    Text(
        text = tr(
            "Startpunkt war ${formatWeekRef(outcome.start)}. Gesucht wurden bis zu ${outcome.maxWeeks} Wochen; der erste Zeitraum ohne Überlastung ist hervorgehoben. Mit „Im Jahresplaner anzeigen“ wird er dort grafisch markiert.",
            "The start point was ${formatWeekRef(outcome.start)}. Up to ${outcome.maxWeeks} weeks were searched; the first period without overload is shown. “Show in year planner” highlights it there graphically.",
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(12.dp))
    AnalysisContent(analysis)
}

@Composable
private fun NotFoundContent(outcome: EarliestPeriodOutcome) {
    val reasonText = when (outcome.reason) {
        EarliestInfeasibleReason.NO_TASKS -> tr(
            "Es ist keine offene Aufgabe ausgewählt.",
            "No open task is selected.",
        )

        EarliestInfeasibleReason.ZERO_CAPACITY -> tr(
            "Mindestens eine gewählte Kategorie hat 0 Wochenstunden. Erhöhe die verfügbare Zeit in den Einstellungen oder wähle eine andere Kategorie.",
            "At least one selected category has 0 weekly hours. Increase the available time in settings or choose another category.",
        )

        EarliestInfeasibleReason.WEEK_CONSTRAINTS -> tr(
            "Die erlaubten Kalenderwochen der einmaligen Aufgaben sind innerhalb von ${outcome.maxWeeks} Wochen nicht mit ausreichend Kapazität erreichbar. Prüfe die KW-Constraints oder wähle einen anderen Startpunkt.",
            "The allowed calendar weeks of the one-time tasks cannot be reached with sufficient capacity within ${outcome.maxWeeks} weeks. Check the week constraints or choose another start point.",
        )

        EarliestInfeasibleReason.NOT_ENOUGH_CAPACITY, null -> tr(
            "Auch nach ${outcome.maxWeeks} Wochen bleibt mindestens eine Kategorie über 100 % Auslastung. Wiederkehrende Aufgaben brauchen dauerhaft mehr Zeit, als pro Woche verfügbar ist. Erhöhe die Wochenstunden oder reduziere die Wiederholung.",
            "Even after ${outcome.maxWeeks} weeks at least one category stays above 100% utilization. Recurring tasks permanently need more time than is available per week. Increase the weekly hours or reduce the recurrence.",
        )
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = TrafficRedContainer,
        contentColor = TrafficRedContent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "🔴", fontSize = 26.sp)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = tr("Kein realistischer Zeitraum gefunden", "No realistic period found"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = reasonText,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    val analysis = outcome.analysis
    if (analysis != null && analysis.categoryLoads.isNotEmpty()) {
        Spacer(Modifier.height(14.dp))
        Text(
            text = tr(
                "Auslastung nach ${outcome.maxWeeks} Wochen",
                "Utilization after ${outcome.maxWeeks} weeks",
            ),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        analysis.categoryLoads.forEachIndexed { index, load ->
            if (index > 0) Spacer(Modifier.height(10.dp))
            CategoryLoadRow(load)
        }
    }
}

@Composable
private fun SavePlanCard(state: PlanUiState, viewModel: PlanViewModel) {
    SectionCard(
        title = tr("Plan speichern", "Save plan"),
        subtitle = tr(
            "Gespeicherte Pläne erscheinen im Jahresplaner und bleiben dort markierbar.",
            "Saved plans appear in the year planner and stay selectable there.",
        ),
    ) {
        OutlinedTextField(
            value = state.form.name,
            onValueChange = viewModel::setName,
            label = { Text(tr("Planname (optional)", "Plan name (optional)")) },
            placeholder = { Text(tr("Leer = automatischer Name", "Empty = automatic name")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { viewModel.savePlan(openInPlanner = true) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(tr("Im Jahresplaner speichern & anzeigen", "Save & show in year planner"))
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { viewModel.savePlan(openInPlanner = false) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(tr("Nur speichern", "Save only"))
        }
    }
}

@Composable
private fun FormulaHintCard() {
    SectionCard(title = tr("So rechnet ZeitPlaner", "How ZeitPlaner calculates")) {
        Text(
            text = tr(
                "Auslastung einer Kategorie = Summe des geschätzten Aufwands aller Aufgaben der Kategorie im Zeitraum ÷ (Wochenstunden der Kategorie × Anzahl Wochen).\n" +
                    "Aufwand je Aufgabe = geschätzte Minuten × Anzahl Ausführungen im Zeitraum (Wiederholungen werden über die Kalenderwochen gezählt).\n" +
                    "🟢 unter 80 % · 🟡 80–100 % · 🔴 über 100 %. Die Gesamtampel ist die schlechteste Kategorie bzw. die Gesamtauslastung (Summe Bedarf ÷ Summe verfügbare Zeit der genutzten Kategorien).",
                "Category utilization = sum of estimated effort of all tasks in the category within the period ÷ (weekly hours of the category × number of weeks).\n" +
                    "Effort per task = estimated minutes × occurrences in the period (recurrences are counted across calendar weeks).\n" +
                    "🟢 below 80% · 🟡 80–100% · 🔴 above 100%. The overall light is the worst category or the overall utilization (total demand ÷ total available time of used categories).",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun periodTypeLabel(type: PeriodType): String = when (type) {
    PeriodType.QUARTER -> tr("Quartal", "Quarter")
    PeriodType.MONTH -> tr("Monat", "Month")
    PeriodType.CUSTOM -> tr("Kalenderwochen", "Calendar weeks")
}

@Composable
private fun monthName(month: Int): String = when (month) {
    1 -> tr("Januar", "January")
    2 -> tr("Februar", "February")
    3 -> tr("März", "March")
    4 -> tr("April", "April")
    5 -> tr("Mai", "May")
    6 -> tr("Juni", "June")
    7 -> tr("Juli", "July")
    8 -> tr("August", "August")
    9 -> tr("September", "September")
    10 -> tr("Oktober", "October")
    11 -> tr("November", "November")
    else -> tr("Dezember", "December")
}

@Composable
private fun spanDateLine(span: WeekSpan): String {
    val weeksLabel = if (span.weeks == 1) tr("Woche", "week") else tr("Wochen", "weeks")
    return "${formatDateRange(span.startDate, span.endDateInclusive)} · ${span.weeks} $weeksLabel"
}

private fun utilizationFraction(value: Double): Float = when {
    value.isNaN() || value <= 0.0 -> 0f
    value.isInfinite() || value >= 1.0 -> 1f
    else -> value.toFloat()
}
