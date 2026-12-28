@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package de.zeitplaner.app.ui.behoerdenpost

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.zeitplaner.app.data.repository.AndroidBankStatement
import de.zeitplaner.app.data.repository.AndroidSubmission
import de.zeitplaner.app.domain.behoerdenpost.ApplicationCatalog
import de.zeitplaner.app.domain.behoerdenpost.ApplicantProfile
import de.zeitplaner.app.domain.behoerdenpost.BEHOERDENPOST_DISCLAIMER_DE
import de.zeitplaner.app.domain.behoerdenpost.BEHOERDENPOST_DISCLAIMER_EN
import de.zeitplaner.app.domain.behoerdenpost.BankStatementParser
import de.zeitplaner.app.domain.behoerdenpost.ContactChannel
import de.zeitplaner.app.domain.behoerdenpost.StatementFormat
import de.zeitplaner.app.domain.behoerdenpost.formatBytes
import de.zeitplaner.app.domain.behoerdenpost.formatGermanDate
import de.zeitplaner.app.domain.behoerdenpost.instructionDe
import de.zeitplaner.app.domain.behoerdenpost.instructionEn
import de.zeitplaner.app.domain.behoerdenpost.labelDe
import de.zeitplaner.app.domain.behoerdenpost.labelEn
import de.zeitplaner.app.ui.components.DropdownField
import de.zeitplaner.app.ui.components.ScreenHeader
import de.zeitplaner.app.ui.components.SectionCard
import de.zeitplaner.app.ui.util.emoji
import de.zeitplaner.app.ui.util.isEnglishUi
import de.zeitplaner.app.ui.util.label
import de.zeitplaner.app.ui.util.tr
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun formatDateShort(epochDay: Long?): String = if (epochDay == null) "" else formatGermanDate(epochDay)

private fun formatTimestamp(millis: Long): String {
    if (millis <= 0L) return "–"
    return DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
        .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
}

@Composable
fun BehoerdenpostScreen(
    viewModel: BehoerdenpostViewModel = hiltViewModel(),
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val english = isEnglishUi()
    val loc: (String, String) -> String = { de, en -> if (english) en else de }

    var profile by remember(state.profile) { mutableStateOf(state.profile) }
    var templateId by rememberSaveable { mutableStateOf("wohngeld-erst") }
    var authorityId by rememberSaveable { mutableStateOf("wohngeld") }
    var subject by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var reference by rememberSaveable { mutableStateOf("") }
    var customName by rememberSaveable { mutableStateOf("") }
    var customAddress by rememberSaveable { mutableStateOf("") }
    var customUrl by rememberSaveable { mutableStateOf("") }
    var formInitialized by rememberSaveable { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var extraUris by remember { mutableStateOf(listOf<Uri>()) }
    var showSubmitDialog by remember { mutableStateOf<AndroidSubmission?>(null) }
    var submitReference by remember { mutableStateOf("") }

    val applyTemplate: (String) -> Unit = { id ->
        val template = ApplicationCatalog.template(id)
        val authority = ApplicationCatalog.authority(template.authorityId)
        templateId = template.id
        authorityId = authority.id
        subject = loc(template.subjectDe, template.subjectEn)
        body = ApplicationCatalog.renderTemplateText(
            text = loc(template.bodyDe, template.bodyEn),
            profile = profile,
            authorityName = loc(authority.name, authority.nameEn),
            reference = reference,
        )
    }

    LaunchedEffect(state.loaded) {
        if (state.loaded && !formInitialized) {
            applyTemplate(templateId)
            formInitialized = true
        }
    }
    LaunchedEffect(state.message) {
        val message = state.message
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeMessage()
        }
    }
    LaunchedEffect(state.statements) {
        val existing = state.statements.map { it.id }.toSet()
        if (selectedIds.any { it !in existing }) selectedIds = selectedIds.intersect(existing)
    }
    // Pick up bank statements imported in the background when returning to the screen.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshFromStore()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val pickStatements = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) viewModel.importUris(uris)
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val label = Uri.decode(uri.lastPathSegment?.substringAfterLast(':') ?: uri.toString())
            viewModel.onFolderPicked(uri, label.ifBlank { uri.toString() })
        }
    }
    val pickExtras = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        extraUris = uris
    }

    fun showMessage(text: String) {
        scope.launch { snackbarHostState.showSnackbar(text) }
    }

    fun openUrl(url: String) {
        if (url.isBlank()) {
            showMessage(loc("Kein offizieller Link hinterlegt.", "No official link stored."))
            return
        }
        val result = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        if (result.isFailure) showMessage(loc("Link konnte nicht geöffnet werden: $url", "Link could not be opened: $url"))
    }

    fun sharePaths(paths: List<String>, mime: String, title: String) {
        val uris = paths.mapNotNull { path ->
            runCatching { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(path)) }.getOrNull()
        }
        if (uris.isEmpty()) {
            showMessage(loc("Keine Datei zum Teilen gefunden.", "No file found to share."))
            return
        }
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uris.first())
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            }
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val result = runCatching { context.startActivity(Intent.createChooser(intent, title)) }
        if (result.isFailure) showMessage(loc("Teilen ist auf diesem Gerät nicht verfügbar.", "Sharing is not available on this device."))
    }

    val currentAuthority = ApplicationCatalog.authority(authorityId)
    val currentTemplate = ApplicationCatalog.template(templateId)
    val channel = if (currentAuthority.id == "custom") ContactChannel.CUSTOM else currentAuthority.channel
    val officialUrl = when {
        currentAuthority.id == "custom" -> customUrl.trim()
        currentAuthority.id == currentTemplate.authorityId -> ApplicationCatalog.officialUrlFor(currentTemplate, currentAuthority)
        else -> currentAuthority.url
    }
    val templateOptions = ApplicationCatalog.templates.map { it.id to loc(it.titleDe, it.titleEn) }
    val authorityOptions = ApplicationCatalog.authorities.map { it.id to "${loc(it.name, it.nameEn)} · ${it.category}" }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            item {
                ScreenHeader(
                    title = loc("Amtspost & Kontoauszüge", "Authority mail & bank statements"),
                    subtitle = loc(
                        "Kontoauszüge importieren, Anträge als PDF erzeugen und sicher an Behörden übergeben",
                        "Import bank statements, create application PDFs and hand them to authorities safely",
                    ),
                    leading = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = loc("Zurück", "Back"))
                        }
                    },
                )
            }
            item {
                SectionCard(
                    modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = loc(BEHOERDENPOST_DISCLAIMER_DE, BEHOERDENPOST_DISCLAIMER_EN),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            // Profile
            item {
                SectionCard(
                    title = loc("Antragsteller-Profil", "Applicant profile"),
                    subtitle = loc(
                        "Erscheint im Antragsschreiben. Bleibt lokal; Bank-Zugangsdaten werden nie abgefragt.",
                        "Appears in the application letter. Stored locally; bank credentials are never requested.",
                    ),
                    modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
                ) {
                    ProfileField(loc("Vollständiger Name", "Full name"), profile.fullName) { profile = profile.copy(fullName = it) }
                    ProfileField(loc("Straße und Hausnummer", "Street and number"), profile.street) { profile = profile.copy(street = it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) {
                            ProfileField(loc("PLZ", "Postcode"), profile.postalCode) { profile = profile.copy(postalCode = it) }
                        }
                        Box(Modifier.weight(2f)) {
                            ProfileField(loc("Ort", "City"), profile.city) { profile = profile.copy(city = it) }
                        }
                    }
                    ProfileField(loc("Ort für Datum", "Place for date"), profile.place) { profile = profile.copy(place = it) }
                    ProfileField(loc("E-Mail (optional)", "Email (optional)"), profile.email) { profile = profile.copy(email = it) }
                    ProfileField(loc("Telefon (optional)", "Phone (optional)"), profile.phone) { profile = profile.copy(phone = it) }
                    Button(onClick = { viewModel.saveProfile(profile) }) {
                        Text(loc("Profil speichern", "Save profile"))
                    }
                }
            }

            // Bank statements
            item {
                SectionCard(
                    title = loc("Kontoauszüge", "Bank statements"),
                    subtitle = loc(
                        "PDF, JPG/PNG, DOC(X), CSV, CAMT.053 (XML) und MT940. Dateien werden lokal kopiert und per SHA-256 dedupliziert. Bei PDFs kommt der Zeitraum aus dem Dateinamen (z. B. Kontoauszug_2026-05.pdf).",
                        "PDF, JPG/PNG, DOC(X), CSV, CAMT.053 (XML) and MT940. Files are copied locally and deduplicated by SHA-256. For PDFs the period comes from the file name (e.g. Kontoauszug_2026-05.pdf).",
                    ),
                    modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
                ) {
                    Text(
                        text = loc("Bankordner: ", "Bank folder: ") + (state.bankFolderLabel.ifBlank { state.bankFolderUri.ifBlank { loc("keiner gewählt", "none selected") } }),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(onClick = { pickStatements.launch(arrayOf("*/*")) }) {
                            Text(loc("Dateien hinzufügen", "Add files"))
                        }
                        OutlinedButton(onClick = { pickFolder.launch(null) }) {
                            Text(loc("Bankordner wählen", "Choose bank folder"))
                        }
                        OutlinedButton(onClick = { viewModel.scanNow() }) {
                            Text(loc("Jetzt scannen", "Scan now"))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = state.autoImport, onCheckedChange = { checked ->
                            if (checked && state.bankFolderUri.isBlank()) pickFolder.launch(null)
                            else viewModel.setAutoImport(checked)
                        })
                        Text(
                            text = loc("Automatisch aus Bankordner importieren (beim App-Start und Öffnen)", "Import automatically from bank folder (on app start and open)"),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (state.lastScanAt > 0) {
                        Text(
                            text = loc(
                                "Letzter Scan: ${formatTimestamp(state.lastScanAt)} · ${state.lastScanImported} neu",
                                "Last scan: ${formatTimestamp(state.lastScanAt)} · ${state.lastScanImported} new",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    if (state.statements.isEmpty()) {
                        Text(
                            loc("Noch keine Kontoauszüge importiert.", "No bank statements imported yet."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        val allSelected = selectedIds.size == state.statements.size && state.statements.isNotEmpty()
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                selectedIds = if (allSelected) emptySet() else state.statements.map { it.id }.toSet()
                            }) {
                                Text(if (allSelected) loc("Auswahl aufheben", "Clear selection") else loc("Alle auswählen", "Select all"))
                            }
                        }
                        state.statements.forEach { statement ->
                            StatementRow(
                                statement = statement,
                                checked = statement.id in selectedIds,
                                loc = loc,
                                onChecked = { checked ->
                                    selectedIds = if (checked) selectedIds + statement.id else selectedIds - statement.id
                                },
                                onDelete = { viewModel.deleteStatement(statement.id) },
                            )
                        }
                    }
                }
            }

            // Application
            item {
                SectionCard(
                    title = loc("Antrag oder Schreiben erstellen", "Create application or letter"),
                    subtitle = loc(
                        "Vorlage und Empfänger wählen, Text prüfen und ergänzen, Kontoauszüge oben markieren. Erzeugt PDF, kopiert Anlagen und schreibt eine Übergabe-Checkliste.",
                        "Choose template and recipient, review and complete the text, select bank statements above. Creates a PDF, copies attachments and writes a handover checklist.",
                    ),
                    modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
                ) {
                    DropdownField(
                        label = loc("Vorlage", "Template"),
                        selected = templateId,
                        options = templateOptions,
                        onSelect = { id -> applyTemplate(id) },
                    )
                    Spacer(Modifier.height(6.dp))
                    DropdownField(
                        label = loc("Empfänger", "Recipient"),
                        selected = authorityId,
                        options = authorityOptions,
                        onSelect = { id -> authorityId = id },
                    )
                    if (authorityId == "custom") {
                        Spacer(Modifier.height(6.dp))
                        ProfileField(loc("Name der Behörde / Empfänger", "Authority / recipient name"), customName) { customName = it }
                        ProfileField(loc("Anschrift", "Address"), customAddress, singleLine = false) { customAddress = it }
                        ProfileField(loc("Offizieller Link (https://…)", "Official link (https://…)"), customUrl) { customUrl = it }
                    }
                    Spacer(Modifier.height(6.dp))
                    val template = currentTemplate
                    Text(
                        text = loc(template.descriptionDe, template.descriptionEn),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val requiredDocs = if (english) template.requiredDocumentsEn else template.requiredDocumentsDe
                    if (requiredDocs.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = loc("Typische Unterlagen: ", "Typical documents: ") + requiredDocs.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    ProfileField(loc("Betreff", "Subject"), subject) { subject = it }
                    ProfileField(loc("Referenz / Aktenzeichen (optional)", "Reference (optional)"), reference) { reference = it }
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text(loc("Text des Antrags / Schreibens", "Text of the application / letter")) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 6,
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(onClick = { pickExtras.launch(arrayOf("*/*")) }) {
                            Text(loc("Weitere Anlagen hinzufügen", "Add more attachments"))
                        }
                        if (extraUris.isNotEmpty()) {
                            TextButton(onClick = { extraUris = emptyList() }) {
                                Text(loc("Anlagen leeren (${extraUris.size})", "Clear attachments (${extraUris.size})"))
                            }
                        }
                    }
                    if (extraUris.isNotEmpty()) {
                        Text(
                            loc("${extraUris.size} weitere Anlage(n) ausgewählt.", "${extraUris.size} additional attachment(s) selected."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                        ) {
                            Text(
                                text = loc("Kanal: ", "Channel: ") + loc(channel.labelDe(), channel.labelEn()),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = loc(channel.instructionDe(), channel.instructionEn()),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            val notes = loc(currentAuthority.notesDe, currentAuthority.notesEn)
                            if (notes.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = loc("Hinweis: ", "Note: ") + notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (officialUrl.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = loc("Offizieller Link: ", "Official link: ") + officialUrl,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Button(
                            enabled = !state.busy,
                            onClick = {
                                viewModel.createPackage(
                                    profile = profile,
                                    templateId = templateId,
                                    authorityId = authorityId,
                                    subject = subject,
                                    body = body,
                                    reference = reference,
                                    statementIds = selectedIds,
                                    extraUris = extraUris,
                                    customName = customName,
                                    customAddress = customAddress,
                                    customUrl = customUrl,
                                )
                            },
                        ) {
                            Text(if (state.busy) loc("Erstellt…", "Creating…") else loc("Paket erstellen", "Create package"))
                        }
                        OutlinedButton(onClick = { openUrl(officialUrl) }) {
                            Text(loc("Offiziellen Kanal öffnen", "Open official channel"))
                        }
                    }
                    Text(
                        text = loc(
                            "Der tatsächliche Upload und das Absenden erfolgen im offiziellen Portal. ZeitPlaner sendet nichts automatisch.",
                            "The actual upload and submission happen in the official portal. ZeitPlaner does not send anything automatically.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // History
            item {
                SectionCard(
                    title = loc("Übergabenachweis", "Handover record"),
                    subtitle = loc(
                        "Pakete starten als „vorbereitet“. Erst nach dem Absenden im Portal manuell als übermittelt markieren und Referenz eintragen.",
                        "Packages start as “prepared”. Only after submitting in the portal mark them manually as submitted and add the reference.",
                    ),
                    modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
                ) {
                    if (state.submissions.isEmpty()) {
                        Text(
                            loc("Noch keine Pakete erstellt.", "No packages created yet."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        state.submissions.forEachIndexed { index, submission ->
                            if (index > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                            SubmissionRow(
                                submission = submission,
                                context = context,
                                loc = loc,
                                onSharePdf = {
                                    sharePaths(listOf(submission.pdfPath), "application/pdf", loc("Antrag teilen", "Share application"))
                                },
                                onShareAll = {
                                    val paths = submission.fileNames.map { File(submission.packageDir, it).absolutePath }
                                    sharePaths(paths, "*/*", loc("Paket teilen", "Share package"))
                                },
                                onOpenChannel = { openUrl(submission.officialUrl) },
                                onMarkSubmitted = {
                                    submitReference = submission.reference
                                    showSubmitDialog = submission
                                },
                                onReset = { viewModel.markSubmitted(submission.id, false, submission.reference) },
                            )
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
        )
    }

    state.lastPackage?.let { pkg ->
        AlertDialog(
            onDismissRequest = { viewModel.clearLastPackage() },
            title = { Text(loc("Übergabepaket erstellt", "Handover package created")) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        loc("Nur lokal gespeichert – nichts wurde hochgeladen.", "Stored locally only – nothing was uploaded."),
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(loc("Ordner: ", "Folder: ") + pkg.packageDir, style = MaterialTheme.typography.bodySmall)
                    if (pkg.warnings.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        pkg.warnings.forEach { warning ->
                            Text("• $warning", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(loc("Nächste Schritte:", "Next steps:"), fontWeight = FontWeight.Bold)
                    pkg.instructions.forEachIndexed { i, step ->
                        Text("${i + 1}. $step", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    sharePaths(listOf(pkg.pdfPath), "application/pdf", loc("Antrag teilen", "Share application"))
                    viewModel.clearLastPackage()
                }) { Text(loc("PDF teilen", "Share PDF")) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.clearLastPackage() }) { Text(loc("Schließen", "Close")) }
            },
        )
    }

    showSubmitDialog?.let { submission ->
        AlertDialog(
            onDismissRequest = { showSubmitDialog = null },
            title = { Text(loc("Übermittlung bestätigen", "Confirm submission")) },
            text = {
                Column {
                    Text(
                        loc(
                            "ZeitPlaner hat nichts gesendet. Nur bestätigen, wenn du das Paket selbst im offiziellen Kanal abgesendet hast.",
                            "ZeitPlaner did not send anything. Confirm only if you submitted the package yourself in the official channel.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = submitReference,
                        onValueChange = { submitReference = it },
                        label = { Text(loc("Referenz / Eingangsbestätigung (optional)", "Reference / receipt (optional)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.markSubmitted(submission.id, true, submitReference)
                    showSubmitDialog = null
                }) { Text(loc("Als übermittelt markieren", "Mark as submitted")) }
            },
            dismissButton = {
                TextButton(onClick = { showSubmitDialog = null }) { Text(loc("Abbrechen", "Cancel")) }
            },
        )
    }
}

@Composable
private fun ProfileField(
    label: String,
    value: String,
    singleLine: Boolean = true,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
    )
}

@Composable
private fun StatementRow(
    statement: AndroidBankStatement,
    checked: Boolean,
    loc: (String, String) -> String,
    onChecked: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val format = runCatching { StatementFormat.valueOf(statement.format) }.getOrDefault(StatementFormat.OTHER)
    val period = when {
        statement.periodFromEpochDay != null && statement.periodToEpochDay != null &&
            statement.periodFromEpochDay != statement.periodToEpochDay ->
            "${formatDateShort(statement.periodFromEpochDay)} – ${formatDateShort(statement.periodToEpochDay)}"
        statement.periodFromEpochDay != null -> formatDateShort(statement.periodFromEpochDay)
        else -> loc("Zeitraum unbekannt", "period unknown")
    }
    val details = buildList {
        add(loc(format.labelDe, format.labelEn))
        if (statement.bank.isNotBlank()) add(statement.bank)
        if (statement.account.isNotBlank()) add(statement.account)
        add(period)
        if (statement.transactionCount > 0) add(loc("${statement.transactionCount} Buchungen", "${statement.transactionCount} transactions"))
        add(formatBytes(statement.sizeBytes))
        add(if (statement.source == "FOLDER") loc("Bankordner", "bank folder") else loc("manuell", "manual"))
    }.joinToString(" · ")
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Checkbox(checked = checked, onCheckedChange = onChecked)
        Column(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
            Text(statement.fileName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (statement.warning.isNotBlank()) {
                Text(statement.warning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Rounded.Delete, contentDescription = loc("Kontoauszug löschen", "Delete bank statement"))
        }
    }
}

@Composable
private fun SubmissionRow(
    submission: AndroidSubmission,
    context: Context,
    loc: (String, String) -> String,
    onSharePdf: () -> Unit,
    onShareAll: () -> Unit,
    onOpenChannel: () -> Unit,
    onMarkSubmitted: () -> Unit,
    onReset: () -> Unit,
) {
    val channel = runCatching { ContactChannel.valueOf(submission.channel) }.getOrNull()
    val submitted = submission.status == "SUBMITTED"
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(submission.subject.ifBlank { loc("(ohne Betreff)", "(no subject)") }, fontWeight = FontWeight.Bold)
        Text(
            text = "${submission.authorityName} · ${channel?.let { loc(it.labelDe(), it.labelEn()) } ?: submission.channel}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = loc("Erstellt: ", "Created: ") + formatTimestamp(submission.createdAt) +
                " · " + if (submitted) loc("Übermittelt", "Submitted") + " " + formatTimestamp(submission.submittedAt ?: 0L) else loc("Vorbereitet", "Prepared"),
            style = MaterialTheme.typography.bodySmall,
            color = if (submitted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (submission.reference.isNotBlank()) {
            Text(
                text = loc("Referenz: ", "Reference: ") + submission.reference,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TextButton(onClick = onSharePdf) { Text(loc("PDF teilen", "Share PDF")) }
            TextButton(onClick = onShareAll) { Text(loc("Paket teilen", "Share package")) }
            if (submission.officialUrl.isNotBlank()) {
                TextButton(onClick = onOpenChannel) { Text(loc("Kanal öffnen", "Open channel")) }
            }
            if (submitted) {
                TextButton(onClick = onReset) { Text(loc("Zurücksetzen", "Reset")) }
            } else {
                TextButton(onClick = onMarkSubmitted) { Text(loc("Als übermittelt markieren", "Mark as submitted")) }
            }
        }
    }
}
