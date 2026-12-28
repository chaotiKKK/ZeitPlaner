@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package de.zeitplaner.app.ui.documents

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.zeitplaner.app.domain.documents.DocumentDueRules
import de.zeitplaner.app.domain.model.DocumentStatus
import de.zeitplaner.app.ui.components.EmptyState
import de.zeitplaner.app.ui.components.MetaChip
import de.zeitplaner.app.ui.components.ScreenHeader
import de.zeitplaner.app.ui.components.SectionCard
import de.zeitplaner.app.ui.theme.TrafficGreenContainer
import de.zeitplaner.app.ui.theme.TrafficGreenContent
import de.zeitplaner.app.ui.theme.TrafficRedContainer
import de.zeitplaner.app.ui.theme.TrafficRedContent
import de.zeitplaner.app.ui.theme.TrafficYellowContainer
import de.zeitplaner.app.ui.theme.TrafficYellowContent
import de.zeitplaner.app.ui.util.emoji
import de.zeitplaner.app.ui.util.formatDate
import de.zeitplaner.app.ui.util.label
import de.zeitplaner.app.ui.util.tr
import java.time.LocalDate

@Composable
fun DocumentListScreen(
    viewModel: DocumentListViewModel = hiltViewModel(),
    onOpenDocument: (Long) -> Unit = {},
    onBack: () -> Unit = {},
    onOpenBehoerdenpost: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val startScan = rememberDocumentScanStarter(
        onImages = viewModel::onScanImages,
        onError = viewModel::onScanError,
    )

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is DocumentListEvent.Message -> snackbarHostState.showSnackbar(event.text)
                is DocumentListEvent.OpenDocument -> onOpenDocument(event.documentId)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 92.dp),
        ) {
            item {
                ScreenHeader(
                    title = tr("Post & Dokumente", "Mail & documents"),
                    subtitle = tr(
                        "Scannen, digitalisieren, verwalten und bearbeiten",
                        "Scan, digitise, manage and edit",
                    ),
                    leading = {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = tr("Zurück", "Back"),
                            )
                        }
                    },
                    trailing = {
                        TextButton(onClick = onOpenBehoerdenpost) {
                            Text(tr("Amtspost", "Authorities"))
                        }
                    },
                )
            }
            item {
                SectionCard(
                    title = tr("Post scannen", "Scan mail"),
                    subtitle = tr(
                        "Kamera-Scan mit automatischer Kantenerkennung, Perspektivkorrektur und Texterkennung (OCR). Alles bleibt lokal auf dem Gerät.",
                        "Camera scan with automatic edge detection, perspective correction and text recognition (OCR). Everything stays local on the device.",
                    ),
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                ) {
                    if (state.isProcessing) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = state.processingMessage ?: tr("Wird verarbeitet …", "Processing …"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Button(
                        onClick = startScan,
                        enabled = !state.isProcessing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Post scannen", "Scan mail"))
                    }
                }
            }
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = viewModel::setQuery,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        placeholder = { Text(tr("Post durchsuchen (Titel, Absender, Text …)", "Search mail (title, sender, text …)")) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { viewModel.setQuery("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = tr("Suche löschen", "Clear search"))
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
                        FilterChip(
                            selected = state.statusFilter == null,
                            onClick = { viewModel.setStatusFilter(null) },
                            label = { Text(tr("Alle (${state.totalCount})", "All (${state.totalCount})")) },
                        )
                        DocumentStatus.values().forEach { status ->
                            FilterChip(
                                selected = state.statusFilter == status,
                                onClick = { viewModel.setStatusFilter(status) },
                                label = { Text(status.label()) },
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = state.dueFilter == DocumentDueFilter.ALL,
                            onClick = { viewModel.setDueFilter(DocumentDueFilter.ALL) },
                            label = { Text(tr("Alle Fälligkeiten", "All due dates")) },
                        )
                        FilterChip(
                            selected = state.dueFilter == DocumentDueFilter.DUE,
                            onClick = { viewModel.setDueFilter(DocumentDueFilter.DUE) },
                            label = {
                                Text(
                                    tr(
                                        "Fällig (${state.dueCount})",
                                        "Due (${state.dueCount})",
                                    ),
                                )
                            },
                        )
                        FilterChip(
                            selected = state.dueFilter == DocumentDueFilter.OVERDUE,
                            onClick = { viewModel.setDueFilter(DocumentDueFilter.OVERDUE) },
                            label = {
                                Text(
                                    tr(
                                        "Überfällig (${state.overdueCount})",
                                        "Overdue (${state.overdueCount})",
                                    ),
                                )
                            },
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
            if (state.rows.isEmpty()) {
                item {
                    if (state.totalCount == 0) {
                        EmptyState(
                            emoji = "✉️",
                            title = tr("Noch keine Post digitalisiert", "No mail digitised yet"),
                            text = tr(
                                "Scanne Briefe, Rechnungen oder Mitteilungen mit der Gerätekamera. Die Seiten werden als hochauflösende Bilder gespeichert, der Text wird auf dem Gerät erkannt und bleibt durchsuchbar.",
                                "Scan letters, invoices or notices with the device camera. Pages are stored as high-resolution images, text is recognised on the device and stays searchable.",
                            ),
                            actionLabel = tr("Erste Post scannen", "Scan first mail"),
                            onAction = startScan,
                        )
                    } else {
                        EmptyState(
                            emoji = "🔍",
                            title = tr("Keine Dokumente gefunden", "No documents found"),
                            text = tr(
                                "Passe Suche, Status- oder Fälligkeitsfilter an, um andere Dokumente zu sehen.",
                                "Adjust the search, status or due-date filter to see other documents.",
                            ),
                            actionLabel = tr("Filter zurücksetzen", "Reset filters"),
                            onAction = { viewModel.resetFilters() },
                        )
                    }
                }
            } else {
                items(items = state.rows, key = { it.document.id }) { row ->
                    DocumentCard(
                        row = row,
                        todayEpoch = state.todayEpoch,
                        onClick = { onOpenDocument(row.document.id) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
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
}

@Composable
private fun DocumentCard(
    row: DocumentRow,
    todayEpoch: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val document = row.document
    val firstPage = row.firstPage
    val thumbnail = if (firstPage != null) rememberScanImage(firstPage.fileName, maxDimension = 320) else null
    val dueEpoch = document.dueDateEpochDay
    val dueOverdue = DocumentDueRules.isOverdue(dueEpoch, document.status, todayEpoch)
    val dueToday = DocumentDueRules.isDueToday(dueEpoch, document.status, todayEpoch)
    val typeLine = "${document.type.emoji()} ${document.type.label()}" +
        if (document.sender.isNotBlank()) " · ${document.sender}" else ""

    ElevatedCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = androidx.compose.material3.CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = androidx.compose.material3.CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 64.dp, height = 86.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (thumbnail != null) {
                    Image(
                        bitmap = thumbnail,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(text = document.type.emoji(), style = MaterialTheme.typography.headlineSmall)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = document.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = typeLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    DocumentStatusChip(document.status)
                    MetaChip(
                        text = tr(
                            "${row.pageCount} ${if (row.pageCount == 1) "Seite" else "Seiten"}",
                            "${row.pageCount} ${if (row.pageCount == 1) "page" else "pages"}",
                        ),
                    )
                    if (document.documentDateEpochDay != null) {
                        MetaChip(text = formatDate(LocalDate.ofEpochDay(document.documentDateEpochDay)))
                    }
                    if (dueEpoch != null) {
                        MetaChip(
                            text = tr(
                                "Fällig: ${formatDate(LocalDate.ofEpochDay(dueEpoch))}",
                                "Due: ${formatDate(LocalDate.ofEpochDay(dueEpoch))}",
                            ),
                            containerColor = when {
                                dueOverdue -> TrafficRedContainer
                                dueToday -> TrafficYellowContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = when {
                                dueOverdue -> TrafficRedContent
                                dueToday -> TrafficYellowContent
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
                if (document.tags.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = document.tags.joinToString(" ") { "#$it" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun DocumentStatusChip(status: DocumentStatus) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (status) {
        DocumentStatus.NEW -> colors.primaryContainer to colors.onPrimaryContainer
        DocumentStatus.TO_DO -> TrafficYellowContainer to TrafficYellowContent
        DocumentStatus.WAITING -> colors.surfaceVariant to colors.onSurfaceVariant
        DocumentStatus.DONE -> TrafficGreenContainer to TrafficGreenContent
        DocumentStatus.ARCHIVED -> colors.surfaceVariant.copy(alpha = 0.65f) to colors.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = container,
        contentColor = content,
    ) {
        Text(
            text = status.label(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
