package de.zeitplaner.app.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.zeitplaner.app.domain.model.Priority
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.ui.components.CategoryBadge
import de.zeitplaner.app.ui.components.EmptyState
import de.zeitplaner.app.ui.components.MetaChip
import de.zeitplaner.app.ui.components.ScreenHeader
import de.zeitplaner.app.ui.components.parseCategoryColor
import de.zeitplaner.app.ui.theme.TealDeep
import de.zeitplaner.app.ui.theme.TealPastel
import de.zeitplaner.app.ui.theme.TextSecondary
import de.zeitplaner.app.ui.theme.TrafficRedContainer
import de.zeitplaner.app.ui.theme.TrafficRedContent
import de.zeitplaner.app.ui.theme.TrafficYellowContainer
import de.zeitplaner.app.ui.theme.TrafficYellowContent
import de.zeitplaner.app.ui.util.formatDuration
import de.zeitplaner.app.ui.util.formatReminderShort
import de.zeitplaner.app.ui.util.label
import de.zeitplaner.app.ui.util.recurrenceDescription
import de.zeitplaner.app.ui.util.tr
import de.zeitplaner.app.ui.voice.VoiceInputButton

@Composable
fun TaskListScreen(
    viewModel: TaskListViewModel = hiltViewModel(),
    onAddTask: () -> Unit = {},
    onEditTask: (Long) -> Unit = {},
    onVoiceEditor: () -> Unit = {},
    onOpenDocuments: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is TaskListEvent.Message -> snackbarHostState.showSnackbar(event.text)
                TaskListEvent.OpenVoiceEditor -> onVoiceEditor()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 112.dp),
        ) {
            item {
                ScreenHeader(
                    title = tr("Aufgaben", "Tasks"),
                    subtitle = tr(
                        "${state.totalOpen} offen · ${state.dueToday} heute fällig · ${state.doneCount} erledigt",
                        "${state.totalOpen} open · ${state.dueToday} due today · ${state.doneCount} done",
                    ),
                    trailing = {
                        FilledTonalButton(
                            onClick = onOpenDocuments,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Post", "Mail"))
                        }
                    },
                )
            }
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = viewModel::setQuery,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        placeholder = { Text(tr("Aufgaben durchsuchen", "Search tasks")) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { viewModel.setQuery("") }) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = tr("Suche löschen", "Clear search"),
                                    )
                                }
                            }
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterPill(
                            text = tr("Alle (${state.totalCount})", "All (${state.totalCount})"),
                            selected = state.filter == TaskFilter.ALL,
                            onClick = { viewModel.setFilter(TaskFilter.ALL) },
                        )
                        FilterPill(
                            text = tr("Offen (${state.totalOpen})", "Open (${state.totalOpen})"),
                            selected = state.filter == TaskFilter.OPEN,
                            onClick = { viewModel.setFilter(TaskFilter.OPEN) },
                        )
                        FilterPill(
                            text = tr("Heute (${state.dueToday})", "Today (${state.dueToday})"),
                            selected = state.filter == TaskFilter.TODAY,
                            onClick = { viewModel.setFilter(TaskFilter.TODAY) },
                        )
                        FilterPill(
                            text = tr("Überfällig (${state.overdueCount})", "Overdue (${state.overdueCount})"),
                            selected = state.filter == TaskFilter.OVERDUE,
                            onClick = { viewModel.setFilter(TaskFilter.OVERDUE) },
                        )
                        FilterPill(
                            text = tr("Erledigt (${state.doneCount})", "Done (${state.doneCount})"),
                            selected = state.filter == TaskFilter.DONE,
                            onClick = { viewModel.setFilter(TaskFilter.DONE) },
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = state.categoryFilterId == null,
                            onClick = { viewModel.setCategoryFilter(null) },
                            label = { Text(tr("Alle Kategorien", "All categories")) },
                            leadingIcon = if (state.categoryFilterId == null) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else {
                                null
                            },
                        )
                        state.categories.forEach { category ->
                            val selected = state.categoryFilterId == category.id
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.setCategoryFilter(if (selected) null else category.id) },
                                label = { Text("${category.icon} ${category.name}") },
                                leadingIcon = if (selected) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
            if (state.rows.isEmpty()) {
                item {
                    if (state.totalCount == 0) {
                        EmptyState(
                            emoji = "📝",
                            title = tr("Noch keine Aufgaben", "No tasks yet"),
                            text = tr(
                                "Lege deine erste Aufgabe an – per Hand oder einfach per Spracheingabe.",
                                "Create your first task – manually or simply by voice.",
                            ),
                            actionLabel = tr("Erste Aufgabe anlegen", "Create first task"),
                            onAction = onAddTask,
                        )
                    } else {
                        EmptyState(
                            emoji = "🔍",
                            title = tr("Keine Aufgaben gefunden", "No tasks found"),
                            text = tr(
                                "Passe Suche oder Filter an, um andere Aufgaben zu sehen.",
                                "Adjust the search or filters to see other tasks.",
                            ),
                            actionLabel = tr("Filter zurücksetzen", "Reset filters"),
                            onAction = { viewModel.resetFilters() },
                        )
                    }
                }
            } else {
                items(items = state.rows, key = { it.task.id }) { row ->
                    TaskCard(
                        row = row,
                        onToggle = { viewModel.onToggle(row.task) },
                        onCompleteStep = { viewModel.completeNextStep(row.task.id) },
                        onClick = { onEditTask(row.task.id) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            VoiceInputButton(
                prompt = tr("Aufgabe diktieren", "Dictate task"),
                fallbackHint = tr(
                    "z. B. Wäsche waschen 45 Minuten morgen 18 Uhr Kategorie Wäsche Priorität hoch",
                    "German command, e.g. Wäsche waschen 45 Minuten morgen 18 Uhr Kategorie Wäsche",
                ),
                onResult = { viewModel.onVoiceCommand(it) },
                label = tr("Diktieren", "Dictate"),
            )
            ExtendedFloatingActionButton(
                onClick = onAddTask,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text(tr("Neue Aufgabe", "New task")) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = 86.dp),
        )
    }
}

@Composable
private fun FilterPill(text: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = text,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        },
        leadingIcon = if (selected) {
            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
        } else {
            null
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskCard(
    row: TaskRow,
    onToggle: () -> Unit,
    onCompleteStep: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val task = row.task
    val category = row.category
    val color = category?.let { parseCategoryColor(it.colorHex) } ?: MaterialTheme.colorScheme.outlineVariant
    val isOnceDone = task.recurrence == RecurrenceType.ONCE && task.isCompleted
    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val (priorityContainer, priorityContent) = priorityColors(task.priority)
    val dueNowLabel = tr("Jetzt fällig", "Due now")

    ElevatedCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = androidx.compose.material3.CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = androidx.compose.material3.CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .fillMaxHeight()
                    .background(color),
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 2.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Checkbox(
                    checked = isOnceDone,
                    onCheckedChange = { onToggle() },
                    colors = CheckboxDefaults.colors(
                        checkedColor = primary,
                        checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
                Column(modifier = Modifier.weight(1f).padding(top = 6.dp)) {
                    Text(
                        text = task.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textDecoration = if (isOnceDone) TextDecoration.LineThrough else null,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (task.description.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = task.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CategoryBadge(
                            category = category,
                            fallbackText = tr("Ohne Kategorie", "No category"),
                        )
                        MetaChip(
                            text = formatDuration(task.estimatedMinutes),
                            icon = Icons.Outlined.Schedule,
                        )
                        MetaChip(text = recurrenceDescription(task.recurrence, task.recurrenceNWeeks))
                        MetaChip(
                            text = task.priority.label(),
                            containerColor = priorityContainer,
                            contentColor = priorityContent,
                        )
                        if (!isOnceDone && task.isReminderActive) {
                            MetaChip(
                                text = dueNowLabel,
                                icon = Icons.Outlined.NotificationsActive,
                                containerColor = TrafficYellowContainer,
                                contentColor = TrafficYellowContent,
                            )
                        } else if (row.overdue && task.reminderAt != null) {
                            MetaChip(
                                text = tr(
                                    "Überfällig · ${formatReminderShort(task.reminderAt)}",
                                    "Overdue · ${formatReminderShort(task.reminderAt)}",
                                ),
                                icon = Icons.Outlined.Notifications,
                                containerColor = TrafficRedContainer,
                                contentColor = TrafficRedContent,
                            )
                        } else if (!isOnceDone && task.reminderEnabled && task.reminderAt != null) {
                            MetaChip(
                                text = formatReminderShort(task.reminderAt),
                                icon = Icons.Outlined.Notifications,
                                containerColor = primaryContainer,
                                contentColor = onPrimaryContainer,
                            )
                        }
                        if (row.dependencyCount > 0) {
                            MetaChip(
                                text = if (row.waitingForDependency) {
                                    tr("Wartet auf Voraussetzung", "Waiting for prerequisite")
                                } else {
                                    tr("Voraussetzung erfüllt", "Prerequisite fulfilled")
                                },
                                icon = Icons.Rounded.Link,
                                containerColor = if (row.waitingForDependency) {
                                    TrafficYellowContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                contentColor = if (row.waitingForDependency) {
                                    TrafficYellowContent
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                    if (task.tags.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = task.tags.joinToString(" ") { "#$it" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (row.steps.isNotEmpty()) {
                        val doneCount = row.steps.count { it.isDone }
                        val nextStep = row.steps.firstOrNull { !it.isDone }
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = tr("Schritt $doneCount/${row.steps.size}", "Step $doneCount/${row.steps.size}"),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = primary,
                                )
                                Spacer(Modifier.weight(1f))
                                if (nextStep != null && !isOnceDone) {
                                    Text(
                                        text = tr("Nächster Schritt", "Next step"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            LinearProgressIndicator(
                                progress = { doneCount.toFloat() / row.steps.size },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp),
                                strokeCap = StrokeCap.Round,
                            )
                            if (nextStep != null && !isOnceDone) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = primaryContainer.copy(alpha = 0.55f),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = nextStep.title,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = onPrimaryContainer,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = tr(
                                                    "${nextStep.estimatedMinutes} Min",
                                                    "${nextStep.estimatedMinutes} min",
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = onPrimaryContainer,
                                            )
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        FilledTonalButton(
                                            onClick = onCompleteStep,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.height(34.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(tr("Fertig", "Done"))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun priorityColors(priority: Priority): Pair<Color, Color> = when (priority) {
    Priority.LOW -> Color(0xFFE3EFEB) to TextSecondary
    Priority.MEDIUM -> TealPastel to TealDeep
    Priority.HIGH -> TrafficYellowContainer to TrafficYellowContent
    Priority.CRITICAL -> TrafficRedContainer to TrafficRedContent
}
