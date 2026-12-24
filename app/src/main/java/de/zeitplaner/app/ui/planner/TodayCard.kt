package de.zeitplaner.app.ui.planner

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.zeitplaner.app.domain.today.TodayOverview
import de.zeitplaner.app.ui.components.SectionCard
import de.zeitplaner.app.ui.theme.TrafficGreenContainer
import de.zeitplaner.app.ui.theme.TrafficGreenContent
import de.zeitplaner.app.ui.theme.TrafficRedContainer
import de.zeitplaner.app.ui.theme.TrafficRedContent
import de.zeitplaner.app.ui.theme.TrafficYellowContainer
import de.zeitplaner.app.ui.theme.TrafficYellowContent
import de.zeitplaner.app.ui.util.formatDate
import de.zeitplaner.app.ui.util.formatReminderShort
import de.zeitplaner.app.ui.util.formatTimeOfDay
import de.zeitplaner.app.ui.util.tr
import java.time.LocalDate

/**
 * Daily overview on the planner tab: actionable tasks and routines for today plus due mail.
 * All actions stay local and use the existing repositories.
 */
@Composable
fun TodayCard(
    overview: TodayOverview,
    onOpenTasks: () -> Unit,
    onOpenRhythm: () -> Unit,
    onOpenDocuments: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onCompleteTask: (Long) -> Unit,
    onToggleRoutine: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val routineAllDone = overview.routineTotal > 0 && overview.routineCompleted >= overview.routineTotal
    val routineTileContainer = when {
        overview.routineTotal == 0 -> colors.surfaceVariant
        routineAllDone -> TrafficGreenContainer
        else -> colors.primaryContainer
    }
    val routineTileContent = when {
        overview.routineTotal == 0 -> colors.onSurfaceVariant
        routineAllDone -> TrafficGreenContent
        else -> colors.onPrimaryContainer
    }
    val documentTileContainer = when {
        overview.documentsOverdue > 0 -> TrafficRedContainer
        overview.documentsDueToday > 0 -> TrafficYellowContainer
        else -> colors.surfaceVariant
    }
    val documentTileContent = when {
        overview.documentsOverdue > 0 -> TrafficRedContent
        overview.documentsDueToday > 0 -> TrafficYellowContent
        else -> colors.onSurfaceVariant
    }

    SectionCard(
        title = tr("Heute", "Today"),
        subtitle = tr(
            "Dein Tagesüberblick · ${formatDate(LocalDate.ofEpochDay(overview.dateEpochDay))}",
            "Your daily overview · ${formatDate(LocalDate.ofEpochDay(overview.dateEpochDay))}",
        ),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TodayTile(
                modifier = Modifier.weight(1f),
                emoji = "📝",
                title = tr("Aufgaben", "Tasks"),
                value = overview.agendaTaskCount.toString(),
                subtitle = if (overview.overdueTaskCount > 0) {
                    tr("${overview.overdueTaskCount} überfällig", "${overview.overdueTaskCount} overdue")
                } else {
                    tr("heute fällig", "due today")
                },
                container = if (overview.overdueTaskCount > 0) TrafficRedContainer else colors.primaryContainer,
                content = if (overview.overdueTaskCount > 0) TrafficRedContent else colors.onPrimaryContainer,
                onClick = onOpenTasks,
            )
            TodayTile(
                modifier = Modifier.weight(1f),
                emoji = "🔁",
                title = tr("Alltag", "Everyday"),
                value = if (overview.routineTotal == 0) "–" else "${overview.routineCompleted}/${overview.routineTotal}",
                subtitle = when {
                    overview.routineTotal == 0 -> tr("keine Routine", "no routine")
                    overview.openRoutineCount == 0 -> tr("alles erledigt", "all done")
                    else -> tr("${overview.openRoutineCount} offen", "${overview.openRoutineCount} open")
                },
                container = routineTileContainer,
                content = routineTileContent,
                onClick = onOpenRhythm,
            )
            TodayTile(
                modifier = Modifier.weight(1f),
                emoji = "✉️",
                title = tr("Post", "Mail"),
                value = overview.documentsDueCount.toString(),
                subtitle = when {
                    overview.documentsOverdue > 0 -> tr("${overview.documentsOverdue} überfällig", "${overview.documentsOverdue} overdue")
                    overview.documentsDueToday > 0 -> tr("heute fällig", "due today")
                    else -> tr("nichts fällig", "nothing due")
                },
                container = documentTileContainer,
                content = documentTileContent,
                onClick = onOpenDocuments,
            )
        }

        if (overview.agendaTasks.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = tr("Aufgaben im Blick", "Tasks in focus"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
            )
            overview.agendaTasks.forEach { item ->
                val completeTaskLabel = tr(
                    "Aufgabe erledigen: ${item.name}",
                    "Complete task: ${item.name}",
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = false,
                        onCheckedChange = { onCompleteTask(item.id) },
                        modifier = Modifier.semantics { contentDescription = completeTaskLabel },
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenTask(item.id) }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val statusText = when {
                                item.isReminderActive -> tr("Jetzt fällig", "Due now")
                                item.overdue && item.reminderAt != null -> tr(
                                    "Überfällig · ${formatReminderShort(item.reminderAt)}",
                                    "Overdue · ${formatReminderShort(item.reminderAt)}",
                                )

                                item.reminderAt != null -> formatReminderShort(item.reminderAt)
                                else -> ""
                            }
                            if (statusText.isNotEmpty()) {
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        item.isReminderActive -> colors.error
                                        item.overdue -> colors.error
                                        else -> colors.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            if (overview.agendaTaskCount > overview.agendaTasks.size) {
                Text(
                    text = tr(
                        "+${overview.agendaTaskCount - overview.agendaTasks.size} weitere Aufgaben",
                        "+${overview.agendaTaskCount - overview.agendaTasks.size} more tasks",
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primary,
                )
            }
        }

        if (overview.routineTotal > 0) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = tr("Alltag heute", "Everyday today"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
            )
            if (overview.openRoutines.isEmpty()) {
                Text(
                    text = tr("Alle Routinen für heute erledigt. 🎉", "All routines for today done. 🎉"),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.primary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            } else {
                overview.openRoutines.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val completeRoutineLabel = tr(
                            "Routine erledigen: ${item.name}",
                            "Complete routine: ${item.name}",
                        )
                        Checkbox(
                            checked = false,
                            onCheckedChange = { onToggleRoutine(item.id) },
                            modifier = Modifier.semantics { contentDescription = completeRoutineLabel },
                        )
                        Text(
                            text = "${formatTimeOfDay(item.startMinute)} · ${item.name} · ${item.durationMinutes} Min",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (overview.openRoutineCount > overview.openRoutines.size) {
                    Text(
                        text = tr(
                            "+${overview.openRoutineCount - overview.openRoutines.size} weitere Routinen im Alltag",
                            "+${overview.openRoutineCount - overview.openRoutines.size} more routines in Everyday",
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primary,
                    )
                }
            }
        }

        if (overview.documentsDueCount > 0) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = tr(
                    "Post fällig: ${overview.documentsDueToday} heute · ${overview.documentsOverdue} überfällig",
                    "Mail due: ${overview.documentsDueToday} today · ${overview.documentsOverdue} overdue",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = if (overview.documentsOverdue > 0) colors.error else colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TodayTile(
    emoji: String,
    title: String,
    value: String,
    subtitle: String,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = container,
        contentColor = content,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = emoji, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
