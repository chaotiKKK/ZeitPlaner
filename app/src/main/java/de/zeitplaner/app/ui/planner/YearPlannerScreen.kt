package de.zeitplaner.app.ui.planner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.zeitplaner.app.data.local.PlanEntity
import de.zeitplaner.app.domain.planner.PeriodResolver
import de.zeitplaner.app.domain.planner.PlanningAnalysis
import de.zeitplaner.app.domain.planner.TrafficLight
import de.zeitplaner.app.domain.planner.WeekRef
import de.zeitplaner.app.ui.components.MetaChip
import de.zeitplaner.app.ui.components.ScreenHeader
import de.zeitplaner.app.ui.components.SectionCard
import de.zeitplaner.app.ui.components.TrafficBadge
import de.zeitplaner.app.ui.components.trafficAccent
import de.zeitplaner.app.ui.components.trafficContainer
import de.zeitplaner.app.ui.components.trafficContent
import de.zeitplaner.app.ui.util.formatDateRange
import de.zeitplaner.app.ui.util.formatDuration
import de.zeitplaner.app.ui.util.formatPercent
import de.zeitplaner.app.ui.util.formatWeekSpan
import de.zeitplaner.app.ui.util.label
import de.zeitplaner.app.ui.util.tr
import de.zeitplaner.app.ui.util.weeksInQuarterMonthSummary
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YearPlannerScreen(
    viewModel: PlannerViewModel = hiltViewModel(),
    todayViewModel: TodayViewModel = hiltViewModel(),
    onOpenPlanTab: () -> Unit = {},
    onOpenTasksTab: () -> Unit = {},
    onOpenRhythmTab: () -> Unit = {},
    onOpenDocumentsTab: (Boolean) -> Unit = {},
    onOpenTask: (Long) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val todayOverview by todayViewModel.overview.collectAsStateWithLifecycle()
    var selectedWeek by remember { mutableStateOf<WeekRef?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                ScreenHeader(
                    title = tr("Jahresplaner", "Year planner"),
                    subtitle = tr(
                        "Kalenderwochen 1–${state.weeksInYear} · ${state.selectedYear}",
                        "Calendar weeks 1–${state.weeksInYear} · ${state.selectedYear}",
                    ),
                    trailing = {
                        IconButton(onClick = { viewModel.setYear(state.selectedYear - 1) }) {
                            Icon(
                                Icons.Rounded.ChevronLeft,
                                contentDescription = tr("Vorheriges Jahr", "Previous year"),
                            )
                        }
                        Text(
                            text = state.selectedYear.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.widthIn(min = 48.dp),
                        )
                        IconButton(onClick = { viewModel.setYear(state.selectedYear + 1) }) {
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = tr("Nächstes Jahr", "Next year"),
                            )
                        }
                    },
                )
            }
            item {
                TodayCard(
                    overview = todayOverview,
                    onOpenTasks = onOpenTasksTab,
                    onOpenRhythm = onOpenRhythmTab,
                    onOpenDocuments = { onOpenDocumentsTab(todayOverview.documentsDueCount > 0) },
                    onOpenTask = onOpenTask,
                    onCompleteTask = todayViewModel::completeTask,
                    onToggleRoutine = todayViewModel::toggleRoutineCheckin,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    LegendRow()
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetaChip(
                            text = tr(
                                "Jetzt: ${state.todayWeek}",
                                "Now: ${state.todayWeek}",
                            ),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        MetaChip(
                            text = if (state.planCount == 1) {
                                tr("1 gespeicherter Plan", "1 saved plan")
                            } else {
                                tr("${state.planCount} gespeicherte Pläne", "${state.planCount} saved plans")
                            },
                        )
                        if (state.selectedYear != state.todayWeek.year) {
                            TextButton(onClick = { viewModel.goToToday() }) {
                                Text(tr("Zu heute", "Go to today"))
                            }
                        }
                    }
                }
            }
            if (state.planCount == 0) {
                item {
                    SectionCard(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = tr("Noch keine Pläne", "No plans yet"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = tr(
                                "Prüfe einen Zeitraum im Planungsrechner und speichere ihn. Danach erscheint er hier farbig in den Kalenderwochen.",
                                "Check a period in the planner and save it. It will then appear here in colour on the calendar weeks.",
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = onOpenPlanTab) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Plan erstellen", "Create plan"))
                        }
                    }
                }
            }
            items(4) { index ->
                val quarter = index + 1
                QuarterCard(
                    year = state.selectedYear,
                    quarter = quarter,
                    state = state,
                    onWeekClick = { selectedWeek = it },
                )
            }
            item { Spacer(Modifier.height(16.dp)) }
        }

        val week = selectedWeek
        if (week != null) {
            val infos = state.weekCells[week.week].orEmpty()
            ModalBottomSheet(
                onDismissRequest = { selectedWeek = null },
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                ) {
                    Text(
                        text = tr("KW ${week.week} · ${week.year}", "CW ${week.week} · ${week.year}"),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = formatDateRange(week.startDate(), week.startDate().plusDays(6)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    if (infos.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = tr(
                                    "Für diese Woche ist kein Plan gespeichert.",
                                    "No saved plan covers this week.",
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    } else {
                        infos.forEach { info ->
                            PlanSheetCard(
                                info = info,
                                highlighted = info.plan.id == state.highlightPlanId,
                                onDelete = { viewModel.deletePlan(info.plan.id) },
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = {
                            selectedWeek = null
                            onOpenPlanTab()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Neuen Plan erstellen", "Create new plan"))
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LegendChip(TrafficLight.GREEN, tr("Realistisch < 80 %", "Realistic < 80%"))
        LegendChip(TrafficLight.YELLOW, tr("Knapp 80–100 %", "Tight 80–100%"))
        LegendChip(TrafficLight.RED, tr("Überlast > 100 %", "Overload > 100%"))
    }
}

@Composable
private fun LegendChip(light: TrafficLight, text: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = trafficContainer(light),
        contentColor = trafficContent(light),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .background(trafficAccent(light), CircleShape),
            )
            Spacer(Modifier.width(6.dp))
            Text(text = text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun QuarterCard(
    year: Int,
    quarter: Int,
    state: PlannerUiState,
    onWeekClick: (WeekRef) -> Unit,
) {
    val span = remember(year, quarter) { PeriodResolver.quarter(year, quarter) }
    val weeks = remember(span) { span.weekRefs().toList() }
    val monthsDe = when (quarter) {
        1 -> "Januar – März"
        2 -> "April – Juni"
        3 -> "Juli – September"
        else -> "Oktober – Dezember"
    }
    val monthsEn = when (quarter) {
        1 -> "January – March"
        2 -> "April – June"
        3 -> "July – September"
        else -> "October – December"
    }
    val monthSummary = remember(year, quarter) { weeksInQuarterMonthSummary(year, quarter) }

    SectionCard(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        title = tr("Quartal $quarter", "Quarter $quarter"),
        subtitle = "${tr(monthsDe, monthsEn)} · $monthSummary",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            weeks.chunked(7).forEach { rowWeeks ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    rowWeeks.forEach { weekRef ->
                        WeekCell(
                            weekRef = weekRef,
                            infos = state.weekCells[weekRef.week].orEmpty(),
                            isCurrent = weekRef == state.todayWeek,
                            highlightedPlanId = state.highlightPlanId,
                            onClick = { onWeekClick(weekRef) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(7 - rowWeeks.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekCell(
    weekRef: WeekRef,
    infos: List<PlanWeekInfo>,
    isCurrent: Boolean,
    highlightedPlanId: Long?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val worst = infos.maxWithOrNull(
        compareBy<PlanWeekInfo> { it.analysis.trafficLight.ordinal }
            .thenBy { if (it.analysis.utilization.isInfinite()) Double.MAX_VALUE else it.analysis.utilization },
    )
    val light = worst?.analysis?.trafficLight
    val container = if (light != null) trafficContainer(light) else MaterialTheme.colorScheme.surfaceContainerLow
    val content = if (light != null) trafficContent(light) else MaterialTheme.colorScheme.onSurface
    val accent = if (light != null) trafficAccent(light) else Color.Transparent
    val highlighted = highlightedPlanId != null && infos.any { it.plan.id == highlightedPlanId }
    val borderColor = when {
        highlighted -> MaterialTheme.colorScheme.primary
        isCurrent -> MaterialTheme.colorScheme.tertiary
        light != null -> accent.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    }
    val borderWidth = when {
        highlighted -> 2.5.dp
        isCurrent -> 2.dp
        light != null -> 1.5.dp
        else -> 1.dp
    }
    val lightLabel = light?.label() ?: tr("kein Plan", "no plan")
    val planWord = if (infos.size == 1) tr("1 Plan", "1 plan") else tr("${infos.size} Pläne", "${infos.size} plans")
    val description = tr(
        "KW ${weekRef.week}, $planWord, $lightLabel, ${formatPercent(worst?.analysis?.utilization ?: 0.0)}",
        "CW ${weekRef.week}, $planWord, $lightLabel, ${formatPercent(worst?.analysis?.utilization ?: 0.0)}",
    )
    val percentText = worst?.let { info ->
        val util = info.analysis.utilization
        if (util.isInfinite() || util > 9.99) ">999%" else "${(util * 100).roundToInt()}%"
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .height(68.dp)
            .semantics { contentDescription = description },
        shape = RoundedCornerShape(12.dp),
        color = container,
        contentColor = content,
        border = BorderStroke(borderWidth, borderColor),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "KW",
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp,
                    color = content.copy(alpha = 0.8f),
                )
                Text(
                    text = weekRef.week.toString(),
                    fontSize = 17.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                )
                if (percentText != null) {
                    Text(
                        text = percentText,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                } else {
                    Spacer(Modifier.height(12.dp))
                }
            }
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(6.dp)
                        .background(MaterialTheme.colorScheme.tertiary, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun PlanSheetCard(
    info: PlanWeekInfo,
    highlighted: Boolean,
    onDelete: () -> Unit,
) {
    val plan = info.plan
    val analysis = info.analysis
    val light = analysis.trafficLight
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (highlighted) 2.dp else 1.dp,
            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = plan.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${plan.mode.label()} · ${formatWeekSpan(analysis.span)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                TrafficBadge(light)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = tr(
                    "${formatPercent(analysis.utilization)} Auslastung · ${formatDuration(analysis.totalDemandMinutes)} Bedarf / ${formatDuration(analysis.totalCapacityMinutes)} verfügbar",
                    "${formatPercent(analysis.utilization)} utilization · ${formatDuration(analysis.totalDemandMinutes)} required / ${formatDuration(analysis.totalCapacityMinutes)} available",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = tr(
                    "${analysis.taskDemands.size} Aufgaben · ${analysis.weeks} Wochen",
                    "${analysis.taskDemands.size} tasks · ${analysis.weeks} weeks",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Plan löschen", "Delete plan"))
                }
            }
        }
    }
}
