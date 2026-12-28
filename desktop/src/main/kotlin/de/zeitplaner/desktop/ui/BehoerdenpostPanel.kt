package de.zeitplaner.desktop.ui

import de.zeitplaner.app.domain.behoerdenpost.ApplicationCatalog
import de.zeitplaner.app.domain.behoerdenpost.ApplicationTemplate
import de.zeitplaner.app.domain.behoerdenpost.Authority
import de.zeitplaner.app.domain.behoerdenpost.BankStatementParser
import de.zeitplaner.app.domain.behoerdenpost.BEHOERDENPOST_DISCLAIMER_DE
import de.zeitplaner.app.domain.behoerdenpost.BEHOERDENPOST_DISCLAIMER_EN
import de.zeitplaner.app.domain.behoerdenpost.ContactChannel
import de.zeitplaner.app.domain.behoerdenpost.StatementFormat
import de.zeitplaner.app.domain.behoerdenpost.SubmissionPackageBuilder
import de.zeitplaner.app.domain.behoerdenpost.formatBytes
import de.zeitplaner.app.domain.behoerdenpost.instructionDe
import de.zeitplaner.app.domain.behoerdenpost.instructionEn
import de.zeitplaner.app.domain.behoerdenpost.labelDe
import de.zeitplaner.app.domain.behoerdenpost.labelEn
import de.zeitplaner.desktop.data.DesktopStore
import de.zeitplaner.desktop.data.SubmissionPackageOutcome
import de.zeitplaner.desktop.model.DApplicantProfile
import de.zeitplaner.desktop.model.DBankStatement
import de.zeitplaner.desktop.model.DSubmissionLog
import java.awt.BorderLayout
import java.awt.Desktop
import java.awt.Dimension
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import javax.swing.Box
import javax.swing.JFileChooser
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JTable
import javax.swing.JTextArea
import javax.swing.ListSelectionModel
import javax.swing.SwingUtilities
import javax.swing.Timer
import javax.swing.border.EmptyBorder
import javax.swing.filechooser.FileNameExtensionFilter

/**
 * Authority mail ("Amtspost"): imported bank statements, generated application letters and a
 * documented handover to official portals. Nothing is uploaded automatically; the panel opens
 * the official channel and records a manual submission confirmation.
 */
class BehoerdenpostPanel(private val store: DesktopStore) : JPanel(BorderLayout()) {

    private val fullNameField = textField(26)
    private val streetField = textField(26)
    private val postalCodeField = textField(7)
    private val cityField = textField(16)
    private val emailField = textField(22)
    private val phoneField = textField(16)
    private val placeField = textField(14)
    private val profileStatus = mutedLabel("")

    private val statementColumns = listOf(
        tr("Datei", "File"),
        tr("Format", "Format"),
        tr("Bank", "Bank"),
        tr("Konto", "Account"),
        tr("Zeitraum", "Period"),
        tr("Buchungen", "Transactions"),
        tr("Quelle", "Source"),
        tr("Größe", "Size"),
    )
    private val statementModel = SimpleTableModel(statementColumns)
    private val statementTable = JTable(statementModel)
    private var statementRows: List<DBankStatement> = emptyList()
    private val statementStatus = mutedLabel("")
    private val folderLabel = mutedLabel("")
    private val autoImportBox = checkBox(tr("Automatisch aus Bankordner importieren", "Import automatically from bank folder"), false)
    private var updatingSettings = false
    private var scanning = false
    private val scanTimer = Timer(60_000) { autoScanIfEnabled() }

    private val templateCombo = labeledCombo(ApplicationCatalog.templates) { template ->
        tr(template.titleDe, template.titleEn)
    }
    private val authorityCombo = labeledCombo(ApplicationCatalog.authorities) { authority ->
        "${tr(authority.name, authority.nameEn)} · ${authority.category}"
    }
    private var updatingForm = false
    private val subjectField = textField(46)
    private val referenceField = textField(24)
    private val bodyArea = textArea(9, 52)
    private val customNameField = textField(34)
    private val customAddressArea = textArea(3, 34)
    private val customUrlField = textField(44)
    private val extraFiles = mutableListOf<File>()
    private val extraFilesLabel = mutedLabel("")
    private val channelLabel = JTextArea(5, 46).apply {
        isEditable = false
        lineWrap = true
        wrapStyleWord = true
        font = uiFont(12f)
        background = SURFACE_VARIANT
        foreground = TEXT_PRIMARY
        border = EmptyBorder(8, 10, 8, 10)
    }
    private val urlLabel = mutedLabel("")
    private val formStatus = mutedLabel("")
    private var lastPackageDir: String = ""

    private val historyColumns = listOf(
        tr("Erstellt", "Created"),
        tr("Empfänger", "Recipient"),
        tr("Betreff", "Subject"),
        tr("Kanal", "Channel"),
        tr("Status", "Status"),
        tr("Referenz", "Reference"),
    )
    private val historyModel = SimpleTableModel(historyColumns)
    private val historyTable = JTable(historyModel)
    private var historyRows: List<DSubmissionLog> = emptyList()
    private val historyStatus = mutedLabel("")
    private val showSubmittedButton = secondaryButton(tr("Als übermittelt markieren", "Mark as submitted")) { markSelected(true) }
    private val resetSubmittedButton = secondaryButton(tr("Auf „vorbereitet“ zurücksetzen", "Reset to “prepared”")) { markSelected(false) }
    private val openPackageButton = secondaryButton(tr("Paketordner öffnen", "Open package folder")) { openSelectedPackage() }
    private val openPdfButton = secondaryButton(tr("PDF öffnen", "Open PDF")) { openSelectedPdf() }

    init {
        background = BG_COLOR
        val page = pagePanel(
            tr("Amtspost & Kontoauszüge", "Authority mail & bank statements"),
            tr(
                "Kontoauszüge aus Bank-Exportordnern importieren, Anträge als PDF erzeugen und das Übergabepaket an den offiziellen Kanal übergeben. Kein automatischer Login, kein automatischer Upload.",
                "Import bank statements from bank export folders, create application PDFs and hand the package to the official channel. No automatic login, no automatic upload.",
            ),
        )
        val wrapper = vBox()
        wrapper.border = EmptyBorder(4, 2, 16, 2)
        wrapper.add(disclaimerCard())
        wrapper.add(Box.createVerticalStrut(12))
        wrapper.add(profileCard())
        wrapper.add(Box.createVerticalStrut(12))
        wrapper.add(statementsCard())
        wrapper.add(Box.createVerticalStrut(12))
        wrapper.add(applicationCard())
        wrapper.add(Box.createVerticalStrut(12))
        wrapper.add(historyCard())
        page.add(scroll(wrapper), BorderLayout.CENTER)
        add(page, BorderLayout.CENTER)

        loadProfileFields()
        applyTemplateSelection(initial = true)
        refreshData()
        scanTimer.start()
        SwingUtilities.invokeLater { autoScanIfEnabled() }
    }

    private fun disclaimerCard(): JPanel {
        val card = CardPanel(12)
        val inner = vBox()
        inner.add(
            bodyLabel(
                tr(
                    "Der Digitale Briefkasten Wiesbaden und die übrigen amtlichen Kanäle sind Webportale ohne öffentliche Upload-Schnittstelle. ZeitPlaner erzeugt Schreiben und Paket und öffnet den offiziellen Kanal; prüfen, absenden und als übermittelt markieren musst du selbst.",
                    "The Wiesbaden digital mailbox and the other official channels are web portals without a public upload interface for third parties. ZeitPlaner creates the letter and package and opens the official channel; you must review, submit and mark it as submitted yourself.",
                ),
            ),
        )
        card.add(inner, BorderLayout.NORTH)
        return card
    }

    private fun profileCard(): JPanel {
        val card = CardPanel(14)
        val inner = vBox()
        inner.add(headingLabel(tr("Antragsteller-Profil", "Applicant profile")))
        inner.add(Box.createVerticalStrut(4))
        inner.add(
            mutedLabel(
                tr(
                    "Diese Angaben erscheinen im Antragsschreiben. Sie bleiben lokal in der ZeitPlaner-JSON-Datei; Bank-Zugangsdaten werden nie abgefragt oder gespeichert.",
                    "These details appear in the application letter. They stay local in the ZeitPlaner JSON file; bank credentials are never requested or stored.",
                ),
            ),
        )
        inner.add(Box.createVerticalStrut(8))
        inner.add(hBox(8, bodyLabel(tr("Name", "Name")), fullNameField, bodyLabel(tr("Straße/Hausnr.", "Street/no.")), streetField))
        inner.add(hBox(8, bodyLabel(tr("PLZ", "Postcode")), postalCodeField, bodyLabel(tr("Ort", "City")), cityField, bodyLabel(tr("Ort für Datum", "Place for date")), placeField))
        inner.add(hBox(8, bodyLabel(tr("E-Mail (optional)", "Email (optional)")), emailField, bodyLabel(tr("Telefon (optional)", "Phone (optional)")), phoneField))
        inner.add(Box.createVerticalStrut(6))
        inner.add(
            hBox(
                10,
                primaryButton(tr("Profil speichern", "Save profile")) { saveProfile() },
                profileStatus,
            ),
        )
        card.add(inner, BorderLayout.NORTH)
        return card
    }

    private fun statementsCard(): JPanel {
        val card = CardPanel(14)
        val inner = vBox()
        inner.add(headingLabel(tr("Kontoauszüge", "Bank statements")))
        inner.add(Box.createVerticalStrut(4))
        inner.add(
            mutedLabel(
                tr(
                    "PDF, JPG/PNG, DOC(X), CSV, CAMT.053 (XML) und MT940. Dateien werden lokal in den ZeitPlaner-Datenordner kopiert, per SHA-256 dedupliziert und nie hochgeladen. Bei PDFs wird der Zeitraum aus dem Dateinamen gelesen (z. B. Kontoauszug_2026-05.pdf); XML/MT940/CSV werden ausgelesen.",
                    "PDF, JPG/PNG, DOC(X), CSV, CAMT.053 (XML) and MT940. Files are copied locally into the ZeitPlaner data folder, deduplicated by SHA-256 and never uploaded. For PDFs the period comes from the file name (e.g. Kontoauszug_2026-05.pdf); XML/MT940/CSV are parsed.",
                ),
            ),
        )
        inner.add(Box.createVerticalStrut(8))
        inner.add(hBox(8, folderLabel))
        inner.add(
            hBox(
                8,
                secondaryButton(tr("Dateien hinzufügen…", "Add files…")) { chooseStatementFiles() },
                secondaryButton(tr("Bankordner wählen…", "Choose bank folder…")) { chooseBankFolder() },
                autoImportBox,
                secondaryButton(tr("Jetzt scannen", "Scan now")) { scanNow() },
            ),
        )
        inner.add(Box.createVerticalStrut(6))
        inner.add(
            hBox(
                8,
                secondaryButton(tr("Alle auswählen", "Select all")) { selectAllStatements(true) },
                secondaryButton(tr("Auswahl aufheben", "Clear selection")) { selectAllStatements(false) },
                secondaryButton(tr("Ausgewählte löschen", "Delete selected")) { deleteSelectedStatements() },
                mutedLabel(tr("Mehrfachauswahl mit Strg/Umschalt für das Paket", "Use Ctrl/Shift for multi-selection in the package")),
            ),
        )
        styleTable(statementTable)
        statementTable.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION)
        statementTable.setDefaultRenderer(Any::class.java, paddedRenderer())
        statementTable.columnModel.getColumn(0).preferredWidth = 210
        statementTable.columnModel.getColumn(1).preferredWidth = 105
        statementTable.columnModel.getColumn(2).preferredWidth = 120
        statementTable.columnModel.getColumn(3).preferredWidth = 120
        statementTable.columnModel.getColumn(4).preferredWidth = 150
        statementTable.columnModel.getColumn(5).preferredWidth = 80
        statementTable.columnModel.getColumn(6).preferredWidth = 75
        statementTable.columnModel.getColumn(7).preferredWidth = 70
        statementTable.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (SwingUtilities.isLeftMouseButton(e) && e.clickCount == 2) {
                    val row = statementTable.rowAtPoint(e.point)
                    if (row >= 0) {
                        val statement = statementRows.getOrNull(row) ?: return
                        val path = store.bankStatementDir().resolve(statement.storedName)
                        openPath(path)
                    }
                }
            }
        })
        val tableScroll = scroll(statementTable).apply {
            preferredSize = Dimension(980, 170)
            minimumSize = Dimension(500, 120)
        }
        inner.add(tableScroll)
        inner.add(Box.createVerticalStrut(4))
        inner.add(statementStatus)
        autoImportBox.addActionListener {
            if (updatingSettings) return@addActionListener
            val current = store.data.behoerdenpostSettings
            val enabled = autoImportBox.isSelected
            if (enabled && current.inboxFolder.isBlank()) {
                autoImportBox.isSelected = false
                chooseBankFolder()
                return@addActionListener
            }
            store.saveBehoerdenpostSettings(current.copy(autoImport = enabled))
            updateFolderLabel()
            statementStatus.text = if (enabled) {
                tr("Automatischer Import aktiv: prüft den Bankordner beim Öffnen und einmal pro Minute.", "Automatic import active: checks the bank folder on open and once a minute.")
            } else {
                tr("Automatischer Import aus.", "Automatic import off.")
            }
            if (enabled) scanNow()
        }
        card.add(inner, BorderLayout.NORTH)
        return card
    }

    private fun applicationCard(): JPanel {
        val card = CardPanel(14)
        val inner = vBox()
        inner.add(headingLabel(tr("Antrag oder Schreiben erstellen", "Create application or letter")))
        inner.add(Box.createVerticalStrut(4))
        inner.add(
            mutedLabel(
                tr(
                    "Vorlage und Empfänger wählen, Text prüfen und ergänzen, Kontoauszüge in der Tabelle oben markieren. ZeitPlaner erzeugt ein PDF-Schreiben, kopiert die Anlagen und schreibt eine Übergabe-Checkliste in den Paketordner.",
                    "Choose template and recipient, review and complete the text, and select bank statements in the table above. ZeitPlaner creates a PDF letter, copies attachments and writes a handover checklist into the package folder.",
                ),
            ),
        )
        inner.add(Box.createVerticalStrut(8))
        inner.add(hBox(8, bodyLabel(tr("Vorlage", "Template")), templateCombo))
        inner.add(hBox(8, bodyLabel(tr("Empfänger", "Recipient")), authorityCombo))
        inner.add(hBox(8, bodyLabel(tr("Betreff", "Subject")), subjectField, bodyLabel(tr("Referenz/Aktenzeichen", "Reference")), referenceField))
        inner.add(
            hBox(
                8,
                bodyLabel(tr("Empfänger (nur „Andere Behörde“)", "Recipient (only “Other authority”)")),
                customNameField,
                bodyLabel(tr("Anschrift", "Address")),
                customAddressArea,
                bodyLabel(tr("Offizieller Link (https://…)", "Official link (https://…)")),
                customUrlField,
            ),
        )
        inner.add(Box.createVerticalStrut(4))
        inner.add(bodyLabel(tr("Text des Antrags / Schreibens", "Text of the application / letter")))
        val bodyScroll = scroll(bodyArea).apply {
            preferredSize = Dimension(980, 190)
            minimumSize = Dimension(500, 130)
        }
        inner.add(bodyScroll)
        inner.add(Box.createVerticalStrut(6))
        inner.add(
            hBox(
                8,
                secondaryButton(tr("Weitere Anlagen hinzufügen…", "Add more attachments…")) { chooseExtraFiles() },
                secondaryButton(tr("Anlagen leeren", "Clear attachments")) {
                    extraFiles.clear()
                    updateExtraFilesLabel()
                },
                extraFilesLabel,
            ),
        )
        inner.add(Box.createVerticalStrut(6))
        inner.add(scroll(channelLabel).apply {
            preferredSize = Dimension(980, 96)
            minimumSize = Dimension(500, 80)
            viewport.background = SURFACE_VARIANT
        })
        inner.add(Box.createVerticalStrut(2))
        inner.add(urlLabel)
        inner.add(Box.createVerticalStrut(8))
        inner.add(
            hBox(
                8,
                primaryButton(tr("Paket erstellen", "Create package")) { generatePackage() },
                secondaryButton(tr("Offiziellen Kanal öffnen", "Open official channel")) { openOfficialChannel() },
                secondaryButton(tr("Letzten Paketordner öffnen", "Open last package folder")) {
                    val dir = lastPackageDir.ifBlank { store.data.submissions.lastOrNull()?.packageDir.orEmpty() }
                    if (dir.isBlank()) infoDialog(this, tr("Noch kein Paket erstellt.", "No package created yet."))
                    else openPath(Path.of(dir))
                },
                formStatus,
            ),
        )
        templateCombo.addActionListener {
            if (!updatingForm) applyTemplateSelection(initial = false)
        }
        authorityCombo.addActionListener {
            if (!updatingForm) updateChannelInfo()
        }
        card.add(inner, BorderLayout.NORTH)
        return card
    }

    private fun historyCard(): JPanel {
        val card = CardPanel(14)
        val inner = vBox()
        inner.add(headingLabel(tr("Übergabenachweis", "Handover record")))
        inner.add(Box.createVerticalStrut(4))
        inner.add(
            mutedLabel(
                tr(
                    "Jedes erzeugte Paket wird als „vorbereitet“ gespeichert. Erst nach dem Absenden im offiziellen Portal markierst du es manuell als übermittelt und trägst die Referenz ein. So bleibt nachvollziehbar, was wann wohin ging.",
                    "Every created package is stored as “prepared”. Only after submitting in the official portal do you mark it manually as submitted and add the reference. This keeps track of what went where and when.",
                ),
            ),
        )
        inner.add(Box.createVerticalStrut(8))
        inner.add(hBox(8, openPackageButton, openPdfButton, showSubmittedButton, resetSubmittedButton, historyStatus))
        styleTable(historyTable)
        historyTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION)
        historyTable.setDefaultRenderer(Any::class.java, paddedRenderer())
        historyTable.columnModel.getColumn(0).preferredWidth = 145
        historyTable.columnModel.getColumn(1).preferredWidth = 220
        historyTable.columnModel.getColumn(2).preferredWidth = 220
        historyTable.columnModel.getColumn(3).preferredWidth = 155
        historyTable.columnModel.getColumn(4).preferredWidth = 115
        historyTable.columnModel.getColumn(5).preferredWidth = 130
        historyTable.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (SwingUtilities.isLeftMouseButton(e) && e.clickCount == 2) openSelectedPackage()
            }
        })
        inner.add(
            scroll(historyTable).apply {
                preferredSize = Dimension(980, 170)
                minimumSize = Dimension(500, 120)
            },
        )
        card.add(inner, BorderLayout.NORTH)
        return card
    }

    // ---------------------------------------------------------------------------------------------
    // Profile and catalog
    // ---------------------------------------------------------------------------------------------

    private fun loadProfileFields() {
        val p = store.data.applicantProfile
        fullNameField.text = p.fullName
        streetField.text = p.street
        postalCodeField.text = p.postalCode
        cityField.text = p.city
        emailField.text = p.email
        phoneField.text = p.phone
        placeField.text = p.place
    }

    private fun profileFromFields(): DApplicantProfile = DApplicantProfile(
        fullName = fullNameField.text.trim(),
        street = streetField.text.trim(),
        postalCode = postalCodeField.text.trim(),
        city = cityField.text.trim(),
        email = emailField.text.trim(),
        phone = phoneField.text.trim(),
        place = placeField.text.trim().ifBlank { cityField.text.trim() },
    )

    private fun saveProfile(showStatus: Boolean = true) {
        store.saveApplicantProfile(profileFromFields())
        if (showStatus) profileStatus.text = tr("Profil gespeichert.", "Profile saved.")
    }

    private fun applyTemplateSelection(initial: Boolean) {
        val template = templateCombo.selectedItem as? ApplicationTemplate ?: return
        val authority = ApplicationCatalog.authority(template.authorityId)
        updatingForm = true
        try {
            authorityCombo.selectedItem = authority
            subjectField.text = tr(template.subjectDe, template.subjectEn)
            val profile = store.applicantProfile()
            val bodySource = tr(template.bodyDe, template.bodyEn)
            bodyArea.text = ApplicationCatalog.renderTemplateText(bodySource, profile, tr(authority.name, authority.nameEn), referenceField.text)
            if (!initial) formStatus.text = tr("Vorlage eingesetzt – bitte Platzhalter ergänzen.", "Template inserted – please complete placeholders.")
        } finally {
            updatingForm = false
        }
        updateChannelInfo()
    }

    private fun selectedAuthority(): Authority =
        authorityCombo.selectedItem as? Authority ?: ApplicationCatalog.authority("custom")

    private fun selectedTemplate(): ApplicationTemplate =
        templateCombo.selectedItem as? ApplicationTemplate ?: ApplicationCatalog.template("allgemein")

    private fun currentChannel(): ContactChannel {
        val authority = selectedAuthority()
        return if (authority.id == "custom") ContactChannel.CUSTOM else authority.channel
    }

    private fun currentOfficialUrl(): String {
        val authority = selectedAuthority()
        val template = selectedTemplate()
        return when {
            authority.id == "custom" -> customUrlField.text.trim()
            authority.id == template.authorityId -> ApplicationCatalog.officialUrlFor(template, authority)
            else -> authority.url
        }
    }

    private fun updateChannelInfo() {
        val authority = selectedAuthority()
        val channel = currentChannel()
        val url = currentOfficialUrl()
        val description = if (channel == ContactChannel.CUSTOM) {
            tr(ContactChannel.CUSTOM.instructionDe(), ContactChannel.CUSTOM.instructionEn())
        } else {
            tr(channel.instructionDe(), channel.instructionEn())
        }
        val notes = tr(authority.notesDe, authority.notesEn)
        channelLabel.text = buildString {
            append(tr("Kanal: ", "Channel: ")).append(tr(channel.labelDe(), channel.labelEn())).append('\n')
            append(description)
            if (notes.isNotBlank()) {
                append('\n').append(tr("Hinweis: ", "Note: ")).append(notes)
            }
        }
        channelLabel.caretPosition = 0
        urlLabel.text = if (url.isBlank()) {
            tr("Kein offizieller Link hinterlegt – bitte bei „Andere Behörde“ eintragen.", "No official link stored – please enter one for “Other authority”.")
        } else {
            tr("Offizieller Link: ", "Official link: ") + url
        }
        val custom = authority.id == "custom"
        customNameField.isEnabled = custom
        customAddressArea.isEnabled = custom
        customUrlField.isEnabled = custom
    }

    private fun updateExtraFilesLabel() {
        extraFilesLabel.text = when {
            extraFiles.isEmpty() -> tr("Keine weiteren Anlagen", "No additional attachments")
            else -> tr("${extraFiles.size} weitere Anlage(n): ", "${extraFiles.size} additional attachment(s): ") +
                extraFiles.joinToString(", ") { it.name }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Bank statement import
    // ---------------------------------------------------------------------------------------------

    private fun updateFolderLabel() {
        val settings = store.data.behoerdenpostSettings
        folderLabel.text = if (settings.inboxFolder.isBlank()) {
            tr("Bankordner: keiner gewählt", "Bank folder: none selected")
        } else {
            tr("Bankordner: ", "Bank folder: ") + settings.inboxFolder
        }
        updatingSettings = true
        try {
            autoImportBox.isSelected = settings.autoImport
        } finally {
            updatingSettings = false
        }
    }

    private fun chooseStatementFiles() {
        val chooser = JFileChooser().apply {
            dialogTitle = tr("Kontoauszüge auswählen", "Choose bank statements")
            isMultiSelectionEnabled = true
            fileSelectionMode = JFileChooser.FILES_ONLY
            fileFilter = FileNameExtensionFilter(
                tr("Kontoauszüge (PDF, CSV, XML, MT940, Bilder, DOCX)", "Bank statements (PDF, CSV, XML, MT940, images, DOCX)"),
                "pdf", "csv", "xml", "mt940", "sta", "txt", "jpg", "jpeg", "png", "doc", "docx",
            )
        }
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return
        val files = chooser.selectedFiles.map { it.toPath() }
        val summary = store.importBankStatements(files, "MANUAL")
        showImportSummary(summary)
    }

    private fun chooseBankFolder() {
        val current = store.data.behoerdenpostSettings
        val chooser = JFileChooser().apply {
            dialogTitle = tr("Bank-Exportordner wählen", "Choose bank export folder")
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            if (current.inboxFolder.isNotBlank()) selectedFile = File(current.inboxFolder)
        }
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return
        val folder = chooser.selectedFile.absolutePath
        store.saveBehoerdenpostSettings(current.copy(inboxFolder = folder, autoImport = true))
        updateFolderLabel()
        statementStatus.text = tr("Bankordner gespeichert. Automatischer Import ist aktiv.", "Bank folder saved. Automatic import is active.")
        scanNow()
    }

    private fun scanNow() {
        val settings = store.data.behoerdenpostSettings
        if (settings.inboxFolder.isBlank()) {
            statementStatus.text = tr("Bitte zuerst einen Bankordner wählen.", "Please choose a bank folder first.")
            return
        }
        if (scanning) return
        scanning = true
        try {
            val summary = store.scanBankInbox()
            showImportSummary(summary, prefix = tr("Bankordner geprüft: ", "Bank folder checked: "))
        } finally {
            scanning = false
        }
    }

    private fun autoScanIfEnabled() {
        val settings = store.data.behoerdenpostSettings
        if (!settings.autoImport || settings.inboxFolder.isBlank() || scanning) return
        scanNow()
    }

    private fun showImportSummary(
        summary: de.zeitplaner.desktop.data.BankImportSummary,
        prefix: String = "",
    ) {
        val parts = buildList {
            add(tr("${summary.imported} neu importiert", "${summary.imported} newly imported"))
            if (summary.duplicates > 0) add(tr("${summary.duplicates} bereits vorhanden", "${summary.duplicates} already present"))
            if (summary.skipped > 0) add(tr("${summary.skipped} übersprungen", "${summary.skipped} skipped"))
        }
        statementStatus.text = prefix + parts.joinToString(" · ")
        if (summary.errors.isNotEmpty()) {
            statementStatus.toolTipText = summary.errors.joinToString("\n")
            statementStatus.text = (prefix + parts.joinToString(" · ") + " – " + summary.errors.first()).trim()
        } else {
            statementStatus.toolTipText = null
        }
    }

    private fun selectAllStatements(select: Boolean) {
        if (select && statementTable.rowCount > 0) {
            statementTable.setRowSelectionInterval(0, statementTable.rowCount - 1)
        } else {
            statementTable.clearSelection()
        }
    }

    private fun selectedStatementIds(): List<Long> =
        statementTable.selectedRows.toList().mapNotNull { row -> statementRows.getOrNull(row)?.id }

    private fun deleteSelectedStatements() {
        val ids = selectedStatementIds()
        if (ids.isEmpty()) {
            infoDialog(this, tr("Bitte zuerst Kontoauszüge in der Tabelle markieren.", "Please select bank statements in the table first."))
            return
        }
        if (!confirmDialog(
                this,
                tr("${ids.size} Kontoauszug/Kontoauszüge aus ZeitPlaner löschen? Die Kopie im ZeitPlaner-Datenordner wird entfernt; die Originaldatei im Bankordner bleibt erhalten.", "Delete ${ids.size} bank statement(s) from ZeitPlaner? The copy in the ZeitPlaner data folder is removed; the original file in the bank folder is kept."),
                tr("Kontoauszüge löschen", "Delete bank statements"),
            )
        ) {
            return
        }
        ids.forEach { store.deleteBankStatement(it) }
        statementStatus.text = tr("${ids.size} Kontoauszug/Kontoauszüge gelöscht.", "${ids.size} bank statement(s) deleted.")
    }

    // ---------------------------------------------------------------------------------------------
    // Package generation and handover
    // ---------------------------------------------------------------------------------------------

    private fun chooseExtraFiles() {
        val chooser = JFileChooser().apply {
            dialogTitle = tr("Weitere Anlagen auswählen", "Choose additional attachments")
            isMultiSelectionEnabled = true
            fileSelectionMode = JFileChooser.FILES_ONLY
            fileFilter = FileNameExtensionFilter(
                tr("Unterstützte Anlagen (PDF, Bilder, DOCX, CSV, XML, MT94x)", "Supported attachments (PDF, images, DOCX, CSV, XML, MT94x)"),
                "pdf", "csv", "xml", "mt940", "sta", "txt", "jpg", "jpeg", "png", "doc", "docx",
            )
        }
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            extraFiles.clear()
            extraFiles += chooser.selectedFiles
            updateExtraFilesLabel()
        }
    }

    private fun generatePackage() {
        saveProfile(showStatus = false)
        val template = selectedTemplate()
        val authority = selectedAuthority()
        val english = englishUi
        val outcome = store.createSubmissionPackage(
            templateId = template.id,
            authorityId = authority.id,
            subject = subjectField.text,
            body = bodyArea.text,
            reference = referenceField.text,
            statementIds = selectedStatementIds(),
            extraFiles = extraFiles.map { it.toPath() },
            customName = customNameField.text,
            customAddress = customAddressArea.text,
            customUrl = customUrlField.text,
            english = english,
        )
        when (outcome) {
            is SubmissionPackageOutcome.Failure -> {
                errorDialog(
                    this,
                    outcome.errors.joinToString("\n• ", prefix = "• "),
                    tr("Paket konnte nicht erstellt werden", "Package could not be created"),
                )
            }
            is SubmissionPackageOutcome.Success -> {
                lastPackageDir = outcome.packageDir
                val message = buildString {
                    appendLine(tr("Das Paket wurde erstellt und nur lokal gespeichert.", "The package was created and stored locally only."))
                    appendLine(tr("Ordner: ", "Folder: ") + outcome.packageDir)
                    appendLine(tr("Dateien: ", "Files: ") + outcome.log.fileNames.joinToString(", "))
                    if (outcome.warnings.isNotEmpty()) {
                        appendLine()
                        appendLine(tr("Hinweise:", "Notes:"))
                        outcome.warnings.forEach { appendLine("• $it") }
                    }
                    appendLine()
                    appendLine(tr("Nächste Schritte:", "Next steps:"))
                    outcome.instructions.forEachIndexed { index, step -> appendLine("${index + 1}. $step") }
                }.trim()
                infoDialog(this, message, tr("Übergabepaket erstellt", "Handover package created"))
                formStatus.text = tr("Paket erstellt – Übergabe im offiziellen Kanal ausstehend.", "Package created – handover in the official channel pending.")
            }
        }
    }

    private fun openOfficialChannel() {
        val url = currentOfficialUrl()
        if (url.isBlank()) {
            infoDialog(
                this,
                tr("Kein offizieller Link hinterlegt. Bitte bei „Andere Behörde“ den offiziellen Link eintragen oder die Behörde direkt öffnen.", "No official link stored. Enter the official link for “Other authority” or open the authority directly."),
                tr("Offizieller Kanal", "Official channel"),
            )
            return
        }
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            infoDialog(this, tr("Bitte diesen Link im Browser öffnen:\n$url", "Please open this link in your browser:\n$url"), tr("Offizieller Kanal", "Official channel"))
            return
        }
        runCatching { Desktop.getDesktop().browse(URI(url)) }.onFailure { error ->
            errorDialog(this, tr("Link konnte nicht geöffnet werden: ${error.message}\n$url", "Link could not be opened: ${error.message}\n$url"))
        }
    }

    private fun openSelectedPackage() {
        val log = selectedLog() ?: return missingSelection()
        if (log.packageDir.isBlank()) {
            infoDialog(this, tr("Der Paketordner ist nicht mehr gespeichert.", "The package folder is no longer stored."))
            return
        }
        openPath(Path.of(log.packageDir))
    }

    private fun openSelectedPdf() {
        val log = selectedLog() ?: return missingSelection()
        if (log.pdfPath.isBlank()) {
            infoDialog(this, tr("Die PDF-Datei ist nicht mehr gespeichert.", "The PDF file is no longer stored."))
            return
        }
        openPath(Path.of(log.pdfPath))
    }

    private fun markSelected(submitted: Boolean) {
        val log = selectedLog() ?: return missingSelection()
        if (submitted) {
            val reference = JOptionPane.showInputDialog(
                this,
                tr(
                    "Erst nach dem Absenden im offiziellen Portal bestätigen.\nDatum/Uhrzeit werden automatisch gesetzt. Referenz oder Eingangsbestätigung (optional):",
                    "Confirm only after submitting in the official portal.\nDate/time are set automatically. Reference or receipt confirmation (optional):",
                ),
                log.reference,
            ) ?: return
            if (!confirmDialog(
                    this,
                    tr(
                        "Versand von „${log.subject}“ an ${log.authorityName} als übermittelt markieren? ZeitPlaner hat nichts gesendet – bitte nur bestätigen, wenn du das Paket selbst im offiziellen Kanal abgesendet hast.",
                        "Mark “${log.subject}” to ${log.authorityName} as submitted? ZeitPlaner did not send anything – confirm only if you submitted the package yourself in the official channel.",
                    ),
                    tr("Übermittlung bestätigen", "Confirm submission"),
                )
            ) {
                return
            }
            store.markSubmissionSubmitted(log.id, true, reference)
            historyStatus.text = tr("Als übermittelt gespeichert.", "Saved as submitted.")
        } else {
            if (!confirmDialog(
                    this,
                    tr("Status auf „vorbereitet“ zurücksetzen?", "Reset status to “prepared”?"),
                    tr("Status zurücksetzen", "Reset status"),
                )
            ) {
                return
            }
            store.markSubmissionSubmitted(log.id, false, log.reference)
            historyStatus.text = tr("Status zurückgesetzt.", "Status reset.")
        }
    }

    private fun missingSelection() {
        infoDialog(this, tr("Bitte zuerst einen Eintrag im Übergabenachweis markieren.", "Please select an entry in the handover record first."))
    }

    private fun selectedLog(): DSubmissionLog? {
        val row = historyTable.selectedRow
        return historyRows.getOrNull(row)
    }

    private fun openPath(path: Path) {
        val file = path.toFile()
        if (!Files.exists(path)) {
            infoDialog(this, tr("Datei oder Ordner existiert nicht mehr:\n$path", "File or folder no longer exists:\n$path"))
            return
        }
        val result = runCatching {
            if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                throw IllegalStateException(tr("Öffnen mit dem Systemprogramm wird nicht unterstützt.", "Opening with the system application is not supported."))
            }
            Desktop.getDesktop().open(file)
        }
        if (result.isFailure) {
            errorDialog(this, tr("Konnte nicht geöffnet werden: ${result.exceptionOrNull()?.message}\n$path", "Could not open: ${result.exceptionOrNull()?.message}\n$path"))
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Refresh
    // ---------------------------------------------------------------------------------------------

    fun refreshData() {
        updateFolderLabel()
        updateExtraFilesLabel()

        val selectedStatementIds = selectedStatementIds().toSet()
        statementRows = store.data.bankStatements.sortedByDescending { it.importedAt }
        statementModel.setRows(
            statementRows.map { statement ->
                val format = runCatching { StatementFormat.valueOf(statement.format) }.getOrDefault(StatementFormat.OTHER)
                listOf(
                    statement.fileName,
                    tr(format.labelDe, format.labelEn),
                    statement.bank.ifBlank { "–" },
                    statement.account.ifBlank { "–" },
                    periodText(statement).ifBlank { "–" },
                    if (statement.transactionCount > 0) statement.transactionCount.toString() else "–",
                    if (statement.source == "FOLDER") tr("Bankordner", "Bank folder") else tr("Manuell", "Manual"),
                    formatBytes(statement.sizeBytes),
                )
            },
        )
        if (selectedStatementIds.isNotEmpty()) {
            statementRows.forEachIndexed { index, statement ->
                if (statement.id in selectedStatementIds) statementTable.addRowSelectionInterval(index, index)
            }
        }

        val selectedLogId = selectedLog()?.id
        historyRows = store.data.submissions.sortedByDescending { it.createdAt }
        historyModel.setRows(
            historyRows.map { log ->
                val channel = runCatching { ContactChannel.valueOf(log.channel) }.getOrNull()
                listOf(
                    formatDateTime(log.createdAt),
                    log.authorityName,
                    log.subject,
                    channel?.let { tr(it.labelDe(), it.labelEn()) } ?: log.channel,
                    if (log.status == "SUBMITTED") tr("Übermittelt", "Submitted") else tr("Vorbereitet", "Prepared"),
                    log.reference.ifBlank { "–" },
                )
            },
        )
        if (selectedLogId != null) {
            val row = historyRows.indexOfFirst { it.id == selectedLogId }
            if (row >= 0) historyTable.setRowSelectionInterval(row, row)
        }
        val selected = selectedLog()
        showSubmittedButton.isEnabled = selected != null && selected.status != "SUBMITTED"
        resetSubmittedButton.isEnabled = selected != null && selected.status == "SUBMITTED"
        val prepared = historyRows.count { it.status != "SUBMITTED" }
        val submitted = historyRows.size - prepared
        historyStatus.text = tr("$prepared vorbereitet · $submitted übermittelt", "$prepared prepared · $submitted submitted")
        if (lastPackageDir.isBlank()) lastPackageDir = historyRows.firstOrNull()?.packageDir.orEmpty()
        if (statementStatus.text.isBlank()) {
            val folder = store.data.behoerdenpostSettings.inboxFolder
            statementStatus.text = if (folder.isBlank()) {
                tr("Noch keine Kontoauszüge importiert. Manuell hinzufügen oder Bankordner wählen.", "No bank statements imported yet. Add manually or choose a bank folder.")
            } else {
                tr("Bereit. Kontoauszüge werden lokal gespeichert.", "Ready. Bank statements are stored locally.")
            }
        }
    }

    private fun periodText(statement: DBankStatement): String {
        val from = statement.periodFromEpochDay
        val to = statement.periodToEpochDay
        return when {
            from != null && to != null && from == to -> formatEpochDay(from)
            from != null && to != null -> "${formatEpochDay(from)} – ${formatEpochDay(to)}"
            from != null -> tr("ab ", "from ") + formatEpochDay(from)
            to != null -> tr("bis ", "to ") + formatEpochDay(to)
            else -> ""
        }
    }
}
