@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package de.zeitplaner.app.ui.documents

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.zeitplaner.app.domain.model.DocumentStatus
import de.zeitplaner.app.domain.model.DocumentType
import de.zeitplaner.app.ui.components.DropdownField
import de.zeitplaner.app.ui.components.InfoBanner
import de.zeitplaner.app.ui.components.OptionalDatePickerField
import de.zeitplaner.app.ui.components.SectionCard
import de.zeitplaner.app.ui.util.emoji
import de.zeitplaner.app.ui.util.formatDateTime
import de.zeitplaner.app.ui.util.label
import de.zeitplaner.app.ui.util.tr

@Composable
fun DocumentEditScreen(
    viewModel: DocumentEditViewModel = hiltViewModel(),
    onDone: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val startScan = rememberDocumentScanStarter(
        onImages = viewModel::onScanImages,
        onError = viewModel::onScanError,
    )
    var showDeleteDialog by remember { mutableStateOf(false) }
    var viewerPageIndex by remember { mutableStateOf<Int?>(null) }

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
                        text = tr("Dokument bearbeiten", "Edit document"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Zurück", "Back"))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
        bottomBar = {
            if (!state.isLoading && !state.notFound) {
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
                        OutlinedButton(
                            onClick = { showDeleteDialog = true },
                            enabled = !state.isProcessing,
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Löschen", "Delete"))
                        }
                        Button(
                            onClick = viewModel::save,
                            enabled = !state.isProcessing,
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
        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            state.notFound -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = tr("Dokument nicht gefunden", "Document not found"),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = tr(
                            "Das Dokument wurde möglicherweise gelöscht.",
                            "The document may have been deleted.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onDone) { Text(tr("Zurück", "Back")) }
                }
            }

            else -> {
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
                    item { DocumentBasicsCard(state, viewModel) }
                    item { CorrespondentCard(state, viewModel) }
                    item { MetadataCard(state, viewModel) }
                    item { NotesCard(state, viewModel) }
                    item {
                        PagesCard(
                            state = state,
                            viewModel = viewModel,
                            onScan = startScan,
                            onViewPage = { index -> viewerPageIndex = index },
                        )
                    }
                    item { OcrCard(state, viewModel) }
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(tr("Dokument löschen?", "Delete document?")) },
            text = {
                Text(
                    tr(
                        "Möchtest du „${state.title}“ mit allen gescannten Seiten wirklich löschen? Die Bilddateien werden ebenfalls entfernt.",
                        "Do you really want to delete “${state.title}” with all scanned pages? The image files will be removed as well.",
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

    val viewerIndex = viewerPageIndex
    if (viewerIndex != null) {
        val page = state.pages.getOrNull(viewerIndex)
        if (page != null) {
            DocumentPageViewerDialog(
                fileName = page.fileName,
                title = tr(
                    "Seite ${viewerIndex + 1} von ${state.pages.size}",
                    "Page ${viewerIndex + 1} of ${state.pages.size}",
                ),
                onDismiss = { viewerPageIndex = null },
            )
        } else {
            viewerPageIndex = null
        }
    }
}

@Composable
private fun DocumentBasicsCard(state: DocumentEditUiState, viewModel: DocumentEditViewModel) {
    SectionCard(title = tr("Dokument", "Document")) {
        OutlinedTextField(
            value = state.title,
            onValueChange = viewModel::onTitleChange,
            label = { Text(tr("Titel", "Title")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        DropdownField(
            label = tr("Dokumenttyp", "Document type"),
            selected = state.type,
            options = DocumentType.values().map { type -> type to "${type.emoji()} ${type.label()}" },
            onSelect = viewModel::onTypeChange,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        DropdownField(
            label = tr("Status", "Status"),
            selected = state.status,
            options = DocumentStatus.values().map { status -> status to status.label() },
            onSelect = viewModel::onStatusChange,
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.createdAt > 0L) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = tr("Erfasst am ${formatDateTime(state.createdAt)}", "Captured on ${formatDateTime(state.createdAt)}"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CorrespondentCard(state: DocumentEditUiState, viewModel: DocumentEditViewModel) {
    SectionCard(title = tr("Absender & Empfänger", "Sender & recipient")) {
        OutlinedTextField(
            value = state.sender,
            onValueChange = viewModel::onSenderChange,
            label = { Text(tr("Absender", "Sender")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = state.recipient,
            onValueChange = viewModel::onRecipientChange,
            label = { Text(tr("Empfänger", "Recipient")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MetadataCard(state: DocumentEditUiState, viewModel: DocumentEditViewModel) {
    SectionCard(title = tr("Daten & Ablage", "Dates & filing")) {
        OptionalDatePickerField(
            label = tr("Dokumentdatum", "Document date"),
            epochDay = state.documentDateEpochDay,
            onEpochDayChange = viewModel::onDocumentDateChange,
            enabled = !state.isProcessing,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OptionalDatePickerField(
            label = tr("Fällig am", "Due date"),
            epochDay = state.dueDateEpochDay,
            onEpochDayChange = viewModel::onDueDateChange,
            enabled = !state.isProcessing,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = state.reference,
            onValueChange = viewModel::onReferenceChange,
            label = { Text(tr("Aktenzeichen / Referenz", "Reference number")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = state.tagsText,
            onValueChange = viewModel::onTagsChange,
            label = { Text(tr("Tags", "Tags")) },
            placeholder = { Text(tr("z. B. Versicherung, Steuer", "e.g. insurance, taxes")) },
            supportingText = { Text(tr("Mit Komma trennen.", "Separate with commas.")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun NotesCard(state: DocumentEditUiState, viewModel: DocumentEditViewModel) {
    SectionCard(title = tr("Notizen", "Notes")) {
        OutlinedTextField(
            value = state.notes,
            onValueChange = viewModel::onNotesChange,
            label = { Text(tr("Eigene Notizen zum Dokument", "Your notes about the document")) },
            minLines = 3,
            maxLines = 8,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PagesCard(
    state: DocumentEditUiState,
    viewModel: DocumentEditViewModel,
    onScan: () -> Unit,
    onViewPage: (Int) -> Unit,
) {
    SectionCard(
        title = tr("Gescannte Seiten", "Scanned pages"),
        subtitle = tr(
            "Hochauflösende JPEG-Seiten, lokal in der App gespeichert",
            "High-resolution JPEG pages, stored locally in the app",
        ),
    ) {
        if (state.pages.isEmpty()) {
            Text(
                text = tr(
                    "Noch keine Seiten vorhanden. Scanne die erste Seite mit der Gerätekamera.",
                    "No pages yet. Scan the first page with the device camera.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        } else {
            state.pages.forEachIndexed { index, page ->
                val preview = rememberScanImage(page.fileName, maxDimension = 360)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 64.dp, height = 86.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onViewPage(index) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (preview != null) {
                            Image(
                                bitmap = preview,
                                contentDescription = tr("Seite ${index + 1} öffnen", "Open page ${index + 1}"),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text("🖼️", style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("Seite ${index + 1}", "Page ${index + 1}"),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (page.width > 0 && page.height > 0) {
                                "${page.width} × ${page.height} px · JPEG"
                            } else {
                                "JPEG"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { onViewPage(index) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            ) { Text(tr("Ansehen", "View")) }
                            IconButton(
                                onClick = { viewModel.onMovePage(index, -1) },
                                enabled = index > 0,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = tr("Seite nach oben", "Move page up"),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = { viewModel.onMovePage(index, 1) },
                                enabled = index < state.pages.lastIndex,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = tr("Seite nach unten", "Move page down"),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = { viewModel.onRemovePage(index) },
                                enabled = !state.isProcessing,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = tr("Seite entfernen", "Remove page"),
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
                if (index < state.pages.lastIndex) {
                    HorizontalDivider()
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        if (state.isProcessing) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = state.processingMessage ?: tr("Wird verarbeitet …", "Processing …"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        OutlinedButton(
            onClick = onScan,
            enabled = !state.isProcessing,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(tr("Weitere Seiten scannen", "Scan more pages"))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = tr(
                "Die Kamera erkennt Kanten automatisch, korrigiert die Perspektive und speichert jede Seite als hochauflösendes JPEG. Ohne Google Play-Dienste wird die Systemkamera als Rückfall verwendet.",
                "The camera detects edges automatically, corrects perspective and stores every page as high-resolution JPEG. Without Google Play services the system camera is used as fallback.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun OcrCard(state: DocumentEditUiState, viewModel: DocumentEditViewModel) {
    SectionCard(
        title = tr("Erkannter Text (OCR)", "Recognised text (OCR)"),
        subtitle = tr(
            "Auf dem Gerät erkannt – du kannst den Text hier bearbeiten, ergänzen oder löschen.",
            "Recognised on the device – you can edit, extend or clear the text here.",
        ),
    ) {
        OutlinedTextField(
            value = state.ocrText,
            onValueChange = viewModel::onOcrTextChange,
            label = { Text(tr("Dokumenttext", "Document text")) },
            placeholder = { Text(tr("Kein Text erkannt.", "No text recognised.")) },
            minLines = 6,
            maxLines = 14,
            enabled = !state.isProcessing,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = viewModel::runOcrForAllPages,
            enabled = !state.isProcessing && state.pages.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(tr("Text neu erkennen", "Recognise text again"))
        }
    }
}

@Composable
private fun DocumentPageViewerDialog(
    fileName: String,
    title: String,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                ZoomableScanImage(fileName = fileName, modifier = Modifier.fillMaxSize())
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        modifier = Modifier
                            .weight(1f)
                            .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), CircleShape),
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = tr("Schließen", "Close"),
                            tint = Color.White,
                        )
                    }
                }
                Text(
                    text = tr(
                        "Mit zwei Fingern zoomen · Doppeltippen für Zoom",
                        "Pinch to zoom · double-tap to zoom",
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 20.dp),
                )
            }
        }
    }
}

@Composable
private fun ZoomableScanImage(
    fileName: String,
    modifier: Modifier = Modifier,
) {
    val bitmap = rememberScanImage(fileName, maxDimension = 2600)
    var scale by remember(fileName) { mutableFloatStateOf(1f) }
    var offset by remember(fileName) { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val nextScale = (scale * zoomChange).coerceIn(1f, 6f)
        scale = nextScale
        offset = if (nextScale <= 1f) {
            Offset.Zero
        } else {
            Offset(offset.x + panChange.x, offset.y + panChange.y)
        }
    }
    Box(
        modifier = modifier
            .clipToBounds()
            .transformable(state = transformState)
            .pointerInput(fileName) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                            offset = Offset.Zero
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap == null) {
            CircularProgressIndicator(color = Color.White)
        } else {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
        }
    }
}
