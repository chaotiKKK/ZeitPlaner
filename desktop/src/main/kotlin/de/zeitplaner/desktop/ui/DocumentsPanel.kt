package de.zeitplaner.desktop.ui

import de.zeitplaner.app.domain.documents.DocumentDueRules
import de.zeitplaner.app.domain.documents.DocumentUtils
import de.zeitplaner.app.domain.model.DocumentStatus
import de.zeitplaner.app.domain.model.DocumentType
import de.zeitplaner.desktop.data.DesktopStore
import de.zeitplaner.desktop.data.DocumentError
import de.zeitplaner.desktop.data.DueFilter
import de.zeitplaner.desktop.model.DDocument
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Desktop
import java.awt.Dimension
import java.awt.Window
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.io.File
import javax.swing.Box
import javax.swing.JFileChooser
import javax.swing.JPanel
import javax.swing.JTable
import javax.swing.JTextArea
import javax.swing.SwingUtilities
import javax.swing.border.EmptyBorder
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener
import javax.swing.event.ListSelectionEvent

private fun dueFilterLabel(filter: DueFilter): String = when (filter) {
    DueFilter.ALL -> tr("Alle Fälligkeiten", "All due states")
    DueFilter.DUE -> tr("Heute fällig", "Due today")
    DueFilter.OVERDUE -> tr("Überfällig", "Overdue")
}

/** Mail and document tracker (metadata, due dates, search, optional local file link). */
class DocumentsPanel(private val store: DesktopStore) : JPanel(BorderLayout()) {

    private val searchField = textField(18)
    private val statusOptions: List<DocumentStatus?> = listOf<DocumentStatus?>(null) + DocumentStatus.entries
    private val statusCombo = labeledCombo(statusOptions) { status -> status?.label() ?: tr("Alle Status", "All statuses") }
    private val dueCombo = labeledCombo(DueFilter.entries) { dueFilterLabel(it) }
    private val countLabel = mutedLabel("")
    private val columns = listOf(
        tr("Titel", "Title"),
        tr("Typ", "Type"),
        tr("Status", "Status"),
        tr("Absender", "Sender"),
        tr("Fällig", "Due"),
        tr("Tags", "Tags"),
    )
    private val model = SimpleTableModel(columns)
    private val table = JTable(model)
    private var rowIds: List<Long> = emptyList()
    private var rowColors: List<Color?> = emptyList()
    private val detailsArea = JTextArea(3, 40).apply {
        isEditable = false
        lineWrap = true
        wrapStyleWord = true
        font = uiFont(12.5f)
        background = SURFACE
        foreground = TEXT_SECONDARY
        border = EmptyBorder(6, 8, 6, 8)
    }

    init {
        background = BG_COLOR
        val page = pagePanel(
            tr("Post & Dokumente", "Mail & documents"),
            tr(
                "Dokumente mit Typ, Status, Fälligkeitsdatum, Suche und optionaler Verknüpfung zu einer lokalen Datei. Kamera-Scan und OCR gibt es nur in der Android-App.",
                "Documents with type, status, due date, search, and an optional link to a local file. Camera scan and OCR are available only in the Android app.",
            ),
        )
        val card = CardPanel(14)
        val top = vBox()

        val filterRow = JPanel(BorderLayout()).apply { isOpaque = false }
        val filters = hBox(8, bodyLabel(tr("Status", "Status")), statusCombo, bodyLabel(tr("Fällig", "Due")), dueCombo)
        filterRow.add(filters, BorderLayout.WEST)
        searchField.toolTipText = tr("Suche in Titel, Absender, Empfänger, Aktenzeichen, Notizen und Tags", "Search in title, sender, recipient, reference, notes, and tags")
        searchField.document.addDocumentListener(object : DocumentListener {
            override fun insertUpdate(e: DocumentEvent?) = refreshData()
            override fun removeUpdate(e: DocumentEvent?) = refreshData()
            override fun changedUpdate(e: DocumentEvent?) = refreshData()
        })
        statusCombo.addActionListener { refreshData() }
        dueCombo.addActionListener { refreshData() }
        filterRow.add(hBox(6, mutedLabel(tr("Suche", "Search")), searchField), BorderLayout.EAST)
        top.add(filterRow)
        top.add(Box.createVerticalStrut(10))

        val actionRow = JPanel(BorderLayout()).apply { isOpaque = false }
        val actions = hBox(8)
        actions.add(primaryButton(tr("Neues Dokument", "New document")) { openEditor(null) })
        actions.add(secondaryButton(tr("Bearbeiten", "Edit")) { withSelected { openEditor(it) } })
        actions.add(secondaryButton(tr("Datei öffnen", "Open file")) { withSelected { openAttachedFile(it) } })
        actions.add(dangerButton(tr("Löschen", "Delete")) { withSelected { deleteDocument(it) } })
        actionRow.add(actions, BorderLayout.WEST)
        actionRow.add(countLabel, BorderLayout.EAST)
        top.add(actionRow)
        card.add(top, BorderLayout.NORTH)

        styleTable(table)
        table.setDefaultRenderer(Any::class.java, paddedRenderer())
        table.columnModel.getColumn(0).apply {
            preferredWidth = 230
            cellRenderer = paddedRenderer(bold = true, foregroundForRow = { rowColors.getOrNull(it) })
        }
        table.columnModel.getColumn(1).preferredWidth = 110
        table.columnModel.getColumn(2).preferredWidth = 110
        table.columnModel.getColumn(3).preferredWidth = 140
        table.columnModel.getColumn(4).apply {
            preferredWidth = 130
            cellRenderer = paddedRenderer(foregroundForRow = { rowColors.getOrNull(it) })
        }
        table.columnModel.getColumn(5).preferredWidth = 140
        table.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (!SwingUtilities.isLeftMouseButton(e) || e.clickCount != 2) return
                val row = table.rowAtPoint(e.point)
                val id = rowIds.getOrNull(row) ?: return
                store.data.documents.firstOrNull { it.id == id }?.let { openEditor(it) }
            }
        })
        table.selectionModel.addListSelectionListener { _: ListSelectionEvent -> updateDetails() }
        val tableScroll = scroll(table)
        tableScroll.border = EmptyBorder(8, 0, 6, 0)
        card.add(tableScroll, BorderLayout.CENTER)
        card.add(detailsArea, BorderLayout.SOUTH)
        page.add(card, BorderLayout.CENTER)
        add(page, BorderLayout.CENTER)
    }

    private fun selectedDocument(): DDocument? {
        val row = table.selectedRow
        if (row < 0) return null
        val id = rowIds.getOrNull(row) ?: return null
        return store.data.documents.firstOrNull { it.id == id }
    }

    private fun withSelected(action: (DDocument) -> Unit) {
        val doc = selectedDocument()
        if (doc == null) {
            infoDialog(this, tr("Bitte zuerst ein Dokument in der Liste auswählen.", "Please select a document in the list first."))
        } else {
            action(doc)
        }
    }

    private fun openEditor(doc: DDocument?) {
        DocumentEditDialog(SwingUtilities.getWindowAncestor(this), store, doc).showDialog()
    }

    private fun openAttachedFile(doc: DDocument) {
        val path = doc.filePath
        if (path.isNullOrBlank()) {
            infoDialog(this, tr("Für dieses Dokument ist keine Datei verknüpft. Bearbeite das Dokument, um eine Datei zu wählen.", "No file is linked to this document. Edit the document to choose a file."))
            return
        }
        val file = File(path)
        if (!file.isFile) {
            errorDialog(this, tr("Die verknüpfte Datei wurde nicht gefunden:\n$path", "The linked file was not found:\n$path"))
            return
        }
        val result = runCatching {
            if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                throw IllegalStateException(tr("Öffnen mit dem Systemprogramm wird nicht unterstützt.", "Opening with the system application is not supported."))
            }
            Desktop.getDesktop().open(file)
        }
        if (result.isFailure) {
            errorDialog(this, tr("Datei konnte nicht geöffnet werden: ${result.exceptionOrNull()?.message}\n$path", "File could not be opened: ${result.exceptionOrNull()?.message}\n$path"))
        }
    }

    private fun deleteDocument(doc: DDocument) {
        if (!confirmDialog(
                this,
                tr("Dokument „${doc.title}“ wirklich löschen? Die verknüpfte Datei bleibt erhalten.", "Really delete document “${doc.title}”? The linked file is kept."),
                tr("Dokument löschen", "Delete document"),
            )
        ) {
            return
        }
        store.deleteDocument(doc.id)
    }

    fun refreshData() {
        val now = System.currentTimeMillis()
        val today = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        val todayEpoch = today.toEpochDay()
        val statusFilter = statusCombo.selectedItem as? DocumentStatus
        val dueFilter = dueCombo.selectedItem as? DueFilter ?: DueFilter.ALL
        val docs = store.filterDocuments(searchField.text, statusFilter, dueFilter, todayEpoch)
        val selectedId = selectedDocument()?.id
        rowIds = docs.map { it.id }
        rowColors = docs.map { doc ->
            when {
                DocumentDueRules.isOverdue(doc.dueDateEpochDay, doc.status, todayEpoch) -> RED_ACCENT
                DocumentDueRules.isClosed(doc.status) -> OUTLINE
                else -> null
            }
        }
        model.setRows(
            docs.map { doc ->
                val dueText = when {
                    doc.dueDateEpochDay == null -> "–"
                    DocumentDueRules.isOverdue(doc.dueDateEpochDay, doc.status, todayEpoch) ->
                        tr("Überfällig (${formatEpochDay(doc.dueDateEpochDay)})", "Overdue (${formatEpochDay(doc.dueDateEpochDay)})")
                    doc.dueDateEpochDay == todayEpoch -> tr("Heute", "Today")
                    else -> formatEpochDay(doc.dueDateEpochDay)
                }
                listOf(
                    if (doc.filePath.isNullOrBlank()) doc.title else "📎 ${doc.title}",
                    "${doc.type.emoji()} ${doc.type.label()}",
                    doc.status.label(),
                    doc.sender,
                    dueText,
                    doc.tags.joinToString(", ") { "#$it" },
                )
            },
        )
        countLabel.text = tr(
            "${docs.size} von ${store.data.documents.size} Dokumenten",
            "${docs.size} of ${store.data.documents.size} documents",
        )
        if (selectedId != null) {
            val row = rowIds.indexOf(selectedId)
            if (row >= 0) table.setRowSelectionInterval(row, row)
        }
        updateDetails()
    }

    private fun updateDetails() {
        val doc = selectedDocument()
        detailsArea.text = if (doc == null) {
            tr(
                "Wähle ein Dokument aus, um Notizen und Details zu sehen.",
                "Select a document to see notes and details.",
            )
        } else {
            buildString {
                append(doc.title)
                if (doc.reference.isNotBlank()) append(" · ").append(tr("Aktenzeichen: ", "Reference: ")).append(doc.reference)
                doc.recipient.takeIf { it.isNotBlank() }?.let { append(" · ").append(tr("Empfänger: ", "Recipient: ")).append(it) }
                if (doc.documentDateEpochDay != null) append(" · ").append(tr("Datum: ", "Date: ")).append(formatEpochDay(doc.documentDateEpochDay))
                if (doc.notes.isNotBlank()) append("\n").append(doc.notes)
                if (!doc.filePath.isNullOrBlank()) append("\n").append(tr("Datei: ", "File: ")).append(doc.filePath)
            }
        }
        detailsArea.caretPosition = 0
    }
}

/** Editor for a new or existing document. */
class DocumentEditDialog(
    owner: Window?,
    private val store: DesktopStore,
    private val existing: DDocument?,
) : FormDialog(owner, if (existing == null) tr("Neues Dokument", "New document") else tr("Dokument bearbeiten", "Edit document")) {

    private val titleField = textField(28).apply { text = existing?.title.orEmpty() }
    private val typeCombo = labeledCombo(DocumentType.entries) { "${it.emoji()} ${it.label()}" }.apply {
        selectedItem = existing?.type ?: DocumentType.OTHER
    }
    private val statusCombo = labeledCombo(DocumentStatus.entries) { it.label() }.apply {
        selectedItem = existing?.status ?: DocumentStatus.NEW
    }
    private val senderField = textField(24).apply { text = existing?.sender.orEmpty() }
    private val recipientField = textField(24).apply { text = existing?.recipient.orEmpty() }
    private val documentDate = OptionalDateField(existing?.documentDateEpochDay)
    private val dueDate = OptionalDateField(existing?.dueDateEpochDay)
    private val referenceField = textField(20).apply { text = existing?.reference.orEmpty() }
    private val tagsField = textField(22).apply { text = existing?.tags.orEmpty().joinToString(", ") }
    private val notesArea = textArea(3, 28).apply { text = existing?.notes.orEmpty() }
    private val fileField = textField(22).apply { text = existing?.filePath.orEmpty() }

    init {
        addRow(tr("Titel", "Title"), titleField)
        addRow(tr("Typ", "Type"), typeCombo)
        addRow(tr("Status", "Status"), statusCombo)
        addRow(tr("Absender", "Sender"), senderField)
        addRow(tr("Empfänger", "Recipient"), recipientField)
        addRow(tr("Dokumentdatum", "Document date"), documentDate)
        addRow(tr("Fälligkeitsdatum", "Due date"), dueDate)
        addRow(tr("Aktenzeichen", "Reference"), referenceField)
        addRow(tr("Tags", "Tags"), tagsField)
        addRow(tr("Notizen", "Notes"), scroll(notesArea).apply { preferredSize = Dimension(340, 76) })

        val chooseFile = secondaryButton(tr("Datei wählen…", "Choose file…")) {
            val chooser = JFileChooser()
            chooser.dialogTitle = tr("Datei verknüpfen", "Link file")
            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                fileField.text = chooser.selectedFile.absolutePath
            }
        }
        val clearFile = secondaryButton(tr("Entfernen", "Remove")) { fileField.text = "" }
        val fileRow = hBox(6, fileField, chooseFile, clearFile)
        addRow(tr("Datei (optional)", "File (optional)"), fileRow)

        onSave {
            if (titleField.text.isBlank()) {
                errorDialog(this, documentErrorText(DocumentError.EMPTY_TITLE))
                return@onSave false
            }
            val base = existing ?: DDocument()
            val doc = base.copy(
                title = titleField.text.trim(),
                type = typeCombo.selectedItem as DocumentType,
                status = statusCombo.selectedItem as DocumentStatus,
                sender = senderField.text.trim(),
                recipient = recipientField.text.trim(),
                documentDateEpochDay = documentDate.epochDayOrNull(),
                dueDateEpochDay = dueDate.epochDayOrNull(),
                reference = referenceField.text.trim(),
                tags = DocumentUtils.parseTags(tagsField.text),
                notes = notesArea.text.trim(),
                filePath = fileField.text.trim().ifEmpty { null },
            )
            val error = store.saveDocument(doc)
            if (error != null) {
                errorDialog(this, documentErrorText(error))
                false
            } else {
                true
            }
        }
    }
}
