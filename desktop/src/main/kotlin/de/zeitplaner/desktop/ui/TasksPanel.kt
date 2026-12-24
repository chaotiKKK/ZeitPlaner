package de.zeitplaner.desktop.ui

import de.zeitplaner.app.domain.documents.DocumentUtils
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.model.ReminderChannels
import de.zeitplaner.app.domain.planner.WeekListParser
import de.zeitplaner.app.domain.tasks.TaskRules
import de.zeitplaner.desktop.data.DesktopStore
import de.zeitplaner.desktop.data.TaskError
import de.zeitplaner.desktop.data.TaskFilter
import de.zeitplaner.desktop.model.DTask
import de.zeitplaner.desktop.model.isOnceDone
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Cursor
import java.awt.FlowLayout
import java.awt.Window
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.swing.Box
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JTable
import javax.swing.SwingConstants
import javax.swing.SwingUtilities
import javax.swing.border.EmptyBorder
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener

/** Task list with filter chips, search, edit/duplicate/delete and quick completion. */
class TasksPanel(private val store: DesktopStore) : JPanel(BorderLayout()) {

    private var filter = TaskFilter.ALL
    private val searchField = textField(22)
    private val filterButtons = linkedMapOf<TaskFilter, JButton>()
    private val countLabel = mutedLabel("")
    private val columns = listOf(
        "",
        tr("Name", "Name"),
        tr("Kategorie", "Category"),
        tr("Aufwand", "Effort"),
        tr("Wiederholung", "Recurrence"),
        tr("Priorität", "Priority"),
        tr("Erinnerung", "Reminder"),
        tr("Tags", "Tags"),
    )
    private val model = SimpleTableModel(columns)
    private val table = JTable(model)
    private var rowIds: List<Long> = emptyList()
    private var rowColors: List<Color?> = emptyList()
    private var rowTooltips: List<String?> = emptyList()

    init {
        background = BG_COLOR
        val page = pagePanel(
            tr("Aufgaben", "Tasks"),
            tr(
                "Alle Aufgaben mit Kategorie, Aufwand, Wiederholung und optionaler Erinnerung. Erinnerungen werden angezeigt, solange ZeitPlaner läuft.",
                "All tasks with category, effort, recurrence, and an optional reminder. Reminders are shown while ZeitPlaner is running.",
            ),
        )
        val card = CardPanel(14)

        val top = vBox()
        val filterRow = JPanel(BorderLayout()).apply { isOpaque = false }
        val chips = hBox(6)
        TaskFilter.entries.forEach { entry ->
            val button = secondaryButton(taskFilterLabel(entry)) {
                filter = entry
                refreshData()
            }
            filterButtons[entry] = button
            chips.add(button)
        }
        filterRow.add(chips, BorderLayout.WEST)
        searchField.toolTipText = tr("Suche in Name, Beschreibung, Tags und Kategorie", "Search in name, description, tags, and category")
        searchField.document.addDocumentListener(object : DocumentListener {
            override fun insertUpdate(e: DocumentEvent?) = refreshData()
            override fun removeUpdate(e: DocumentEvent?) = refreshData()
            override fun changedUpdate(e: DocumentEvent?) = refreshData()
        })
        val searchBox = hBox(6, mutedLabel(tr("Suche", "Search")), searchField)
        filterRow.add(searchBox, BorderLayout.EAST)
        top.add(filterRow)
        top.add(Box.createVerticalStrut(10))

        val actionRow = JPanel(BorderLayout()).apply { isOpaque = false }
        val actions = hBox(8)
        actions.add(primaryButton(tr("Neue Aufgabe", "New task")) { openEditor(null) })
        actions.add(secondaryButton(tr("Bearbeiten", "Edit")) { withSelected { openEditor(it) } })
        actions.add(secondaryButton(tr("Erledigt", "Done")) { withSelected { toggleDone(it) } })
        actions.add(secondaryButton(tr("Duplizieren", "Duplicate")) { withSelected { duplicate(it) } })
        actions.add(dangerButton(tr("Löschen", "Delete")) { withSelected { delete(it) } })
        actionRow.add(actions, BorderLayout.WEST)
        actionRow.add(countLabel, BorderLayout.EAST)
        top.add(actionRow)
        card.add(top, BorderLayout.NORTH)

        styleTable(table)
        table.setDefaultRenderer(Any::class.java, paddedRenderer())
        table.columnModel.getColumn(0).apply {
            preferredWidth = 36
            minWidth = 36
            maxWidth = 44
            cellRenderer = paddedRenderer(SwingConstants.CENTER, bold = true)
        }
        table.columnModel.getColumn(1).apply {
            preferredWidth = 240
            cellRenderer = paddedRenderer(bold = true, foregroundForRow = { rowColors.getOrNull(it) }, tooltipForRow = { rowTooltips.getOrNull(it) })
        }
        table.columnModel.getColumn(2).preferredWidth = 140
        table.columnModel.getColumn(3).apply {
            preferredWidth = 80
            cellRenderer = paddedRenderer(SwingConstants.RIGHT)
        }
        table.columnModel.getColumn(4).preferredWidth = 130
        table.columnModel.getColumn(5).preferredWidth = 90
        table.columnModel.getColumn(6).apply {
            preferredWidth = 150
            cellRenderer = paddedRenderer(foregroundForRow = { rowColors.getOrNull(it) })
        }
        table.columnModel.getColumn(7).preferredWidth = 140
        table.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (!SwingUtilities.isLeftMouseButton(e)) return
                val row = table.rowAtPoint(e.point)
                if (row < 0) return
                val column = table.columnAtPoint(e.point)
                val id = rowIds.getOrNull(row) ?: return
                if (column == 0) {
                    store.data.tasks.firstOrNull { it.id == id }?.let { toggleDone(it) }
                } else if (e.clickCount == 2) {
                    store.data.tasks.firstOrNull { it.id == id }?.let { openEditor(it) }
                }
            }
        })
        val tableScroll = scroll(table)
        tableScroll.border = EmptyBorder(8, 0, 0, 0)
        card.add(tableScroll, BorderLayout.CENTER)
        page.add(card, BorderLayout.CENTER)
        add(page, BorderLayout.CENTER)
    }

    private fun selectedTask(): DTask? {
        val row = table.selectedRow
        if (row < 0) return null
        val id = rowIds.getOrNull(row) ?: return null
        return store.data.tasks.firstOrNull { it.id == id }
    }

    private fun withSelected(action: (DTask) -> Unit) {
        val task = selectedTask()
        if (task == null) {
            infoDialog(this, tr("Bitte zuerst eine Aufgabe in der Liste auswählen.", "Please select a task in the list first."))
        } else {
            action(task)
        }
    }

    private fun openEditor(task: DTask?) {
        TaskEditDialog(SwingUtilities.getWindowAncestor(this), store, task).showDialog()
    }

    private fun toggleDone(task: DTask) {
        val now = System.currentTimeMillis()
        if (task.recurrence == RecurrenceType.ONCE) {
            store.setTaskCompleted(task.id, !task.isCompleted, now)
        } else {
            store.completeTask(task.id, now)
        }
    }

    private fun duplicate(task: DTask) {
        val newId = store.duplicateTask(task.id)
        if (newId != null) {
            table.clearSelection()
            val row = rowIds.indexOf(newId)
            if (row >= 0) table.setRowSelectionInterval(row, row)
        }
    }

    private fun delete(task: DTask) {
        if (!confirmDialog(
                this,
                tr("Aufgabe „${task.name}“ wirklich löschen?", "Really delete task “${task.name}”?"),
                tr("Aufgabe löschen", "Delete task"),
            )
        ) {
            return
        }
        store.deleteTask(task.id)
    }

    fun refreshData() {
        val now = System.currentTimeMillis()
        val counts = TaskFilter.entries.associateWith { entry ->
            store.filterTasks(entry, query = "", now = now).size
        }
        filterButtons.forEach { (entry, button) ->
            button.text = "${taskFilterLabel(entry)} (${counts[entry] ?: 0})"
            val selected = entry == filter
            button.background = if (selected) PRIMARY else null
            button.foreground = if (selected) Color.WHITE else UIManagerForeground()
            button.isOpaque = selected
            button.putClientProperty("JButton.buttonType", if (selected) "roundRect" else "outlined")
        }
        val selectedId = selectedTask()?.id
        val tasks = store.filterTasks(filter, query = searchField.text, now = now)
        val categories = store.data.categories.associateBy { it.id }
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        rowIds = tasks.map { it.id }
        rowColors = tasks.map { task ->
            val overdue = TaskRules.isOverdue(task.reminderAt, task.isOnceDone(), dayStart, task.isReminderActive)
            when {
                overdue -> ERROR_RED
                task.isOnceDone() -> OUTLINE
                else -> null
            }
        }
        rowTooltips = tasks.map { task ->
            buildString {
                if (task.description.isNotBlank()) append(task.description).append("\n")
                if (task.tags.isNotEmpty()) append(tr("Tags: ", "Tags: ")).append(task.tags.joinToString(", "))
            }.trim().ifEmpty { null }
        }
        model.setRows(
            tasks.mapIndexed { index, task ->
                val category = categories[task.categoryId]
                val done = task.isOnceDone()
                val symbol = when {
                    done -> "✓"
                    task.recurrence != RecurrenceType.ONCE -> "↻"
                    else -> "○"
                }
                val reminder = when {
                    done -> "—"
                    task.isReminderActive -> tr("Jetzt fällig", "Due now")
                    task.reminderEnabled && task.reminderAt != null -> formatReminder(task.reminderAt, now)
                    else -> "—"
                }
                listOf(
                    symbol,
                    task.name,
                    category?.let { "${it.icon} ${it.name}" } ?: "–",
                    tr("${task.estimatedMinutes} Min", "${task.estimatedMinutes} min"),
                    recurrenceText(task.recurrence, task.recurrenceNWeeks),
                    task.priority.label(),
                    reminder,
                    task.tags.joinToString(", ") { "#$it" },
                )
            },
        )
        countLabel.text = tr(
            "${tasks.size} von ${store.data.tasks.size} Aufgaben",
            "${tasks.size} of ${store.data.tasks.size} tasks",
        )
        if (selectedId != null) {
            val row = rowIds.indexOf(selectedId)
            if (row >= 0) {
                table.setRowSelectionInterval(row, row)
                table.scrollRectToVisible(table.getCellRect(row, 0, true))
            }
        }
    }

    private fun UIManagerForeground(): Color = javax.swing.UIManager.getColor("Button.foreground") ?: TEXT_PRIMARY
}

/** Editor for a new or existing task. */
class TaskEditDialog(
    owner: Window?,
    private val store: DesktopStore,
    private val existing: DTask?,
) : FormDialog(owner, if (existing == null) tr("Neue Aufgabe", "New task") else tr("Aufgabe bearbeiten", "Edit task")) {

    private val zone = ZoneId.systemDefault()
    private val nameField = textField(30).apply { text = existing?.name.orEmpty() }
    private val categoryCombo = labeledCombo(store.data.categories) { "${it.icon} ${it.name}" }.apply {
        selectedItem = store.data.categories.firstOrNull { it.id == existing?.categoryId } ?: store.data.categories.firstOrNull()
    }
    private val descriptionArea = textArea(3, 30).apply { text = existing?.description.orEmpty() }
    private val effortSpinner = intSpinner(5, 600, existing?.estimatedMinutes ?: 30, 5)
    private val recurrenceCombo = labeledCombo(RecurrenceType.entries) { it.label() }.apply {
        selectedItem = existing?.recurrence ?: RecurrenceType.ONCE
    }
    private val nWeeksSpinner = intSpinner(1, 12, existing?.recurrenceNWeeks ?: 2)
    private val priorityCombo = labeledCombo(de.zeitplaner.app.domain.model.Priority.entries) { it.label() }.apply {
        selectedItem = existing?.priority ?: de.zeitplaner.app.domain.model.Priority.MEDIUM
    }
    private val weekdaysOnlyBox = checkBox(tr("nur werktags", "weekdays only"), existing?.weekdaysOnly ?: false)
    private val weekendOnlyBox = checkBox(tr("nur Wochenende", "weekend only"), existing?.weekendOnly ?: false)
    private val weeksField = textField(18).apply {
        text = WeekListParser.format(existing?.allowedWeeks.orEmpty())
        toolTipText = tr("Kommagetrennte KW-Liste, z. B. 10, 12–14. Leer = keine Einschränkung.", "Comma-separated CW list, e.g. 10, 12–14. Empty = no restriction.")
    }
    private val windowCheck = checkBox(
        tr("Zeitfenster verwenden", "Use time window"),
        existing?.timeWindowStartMinute != null && existing?.timeWindowEndMinute != null,
    )
    private val windowStart = TimeField(existing?.timeWindowStartMinute ?: 9 * 60)
    private val windowEnd = TimeField(existing?.timeWindowEndMinute ?: 17 * 60)
    private val reminderCheck = checkBox(
        tr("Erinnerung (nur solange ZeitPlaner läuft)", "Reminder (only while ZeitPlaner runs)"),
        existing?.reminderEnabled ?: false,
    )
    private val reminderDate: javax.swing.JSpinner
    private val reminderTime: TimeField
    private val startDate = dateSpinner(existing?.startDateEpochDay ?: LocalDate.now().toEpochDay())
    private val tagsField = textField(22).apply { text = existing?.tags.orEmpty().joinToString(", ") }
    private val escalationSpinner = intSpinner(
        0,
        5,
        existing?.maxEscalation ?: store.data.settings.defaultMaxEscalation,
    )

    init {
        val defaultReminderMinute = existing?.reminderTimeMinute
            ?: existing?.reminderAt?.let { millis ->
                val time = Instant.ofEpochMilli(millis).atZone(zone)
                time.hour * 60 + time.minute
            }
            ?: java.time.LocalDateTime.now(zone).plusHours(1).withMinute(0).withSecond(0).withNano(0).let { it.hour * 60 + it.minute }
        val reminderEpochDay = existing?.reminderAt?.let { millis ->
            Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().toEpochDay()
        } ?: LocalDate.now().toEpochDay()
        reminderDate = dateSpinner(reminderEpochDay)
        reminderTime = TimeField(defaultReminderMinute)

        addRow(tr("Name", "Name"), nameField)
        addRow(tr("Kategorie", "Category"), categoryCombo)
        addRow(tr("Beschreibung", "Description"), scroll(descriptionArea).apply { preferredSize = java.awt.Dimension(360, 76) })
        addRow(tr("Aufwand (Minuten)", "Effort (minutes)"), effortSpinner)

        val recurrenceRow = hBox(6, recurrenceCombo, nWeeksSpinner, bodyLabel(tr("Wochen", "weeks")))
        addRow(tr("Wiederholung", "Recurrence"), recurrenceRow)
        addRow(tr("Priorität", "Priority"), priorityCombo)

        weekdaysOnlyBox.addActionListener { if (weekdaysOnlyBox.isSelected) weekendOnlyBox.isSelected = false }
        weekendOnlyBox.addActionListener { if (weekendOnlyBox.isSelected) weekdaysOnlyBox.isSelected = false }
        val constraints = vBox()
        constraints.add(hBox(12, weekdaysOnlyBox, weekendOnlyBox))
        constraints.add(Box.createVerticalStrut(4))
        constraints.add(hBox(8, bodyLabel(tr("Nur in KW", "Only in CW")), weeksField))
        constraints.add(Box.createVerticalStrut(2))
        constraints.add(mutedLabel(tr("KW-Liste z. B. „10, 12–14“; leer lassen für alle Wochen.", "CW list e.g. “10, 12–14”; leave empty for all weeks.")))
        addBlock(constraints, 2, 8)

        windowCheck.addActionListener {
            windowStart.isEnabled = windowCheck.isSelected
            windowEnd.isEnabled = windowCheck.isSelected
            windowStart.components.forEach { it.isEnabled = windowCheck.isSelected }
            windowEnd.components.forEach { it.isEnabled = windowCheck.isSelected }
        }
        val windowRow = hBox(6, windowCheck, windowStart, bodyLabel(tr("bis", "to")), windowEnd)
        addRow(tr("Zeitfenster", "Time window"), windowRow)
        setWindowEnabled(windowCheck.isSelected)

        reminderCheck.addActionListener { setReminderEnabled(reminderCheck.isSelected) }
        val reminderRow = vBox()
        reminderRow.add(reminderCheck)
        reminderRow.add(Box.createVerticalStrut(4))
        reminderRow.add(hBox(8, reminderDate, reminderTime))
        reminderRow.add(Box.createVerticalStrut(2))
        reminderRow.add(mutedLabel(tr("Fällige Erinnerungen erscheinen als Hinweis im Infobereich und als Dialog, solange ZeitPlaner geöffnet oder im Infobereich ist.", "Due reminders appear as a tray notification and dialog while ZeitPlaner is open or in the notification area.")))
        addBlock(reminderRow, 2, 8)
        setReminderEnabled(reminderCheck.isSelected)

        addRow(tr("Startdatum (Anker)", "Start date (anchor)"), startDate)
        addRow(tr("Tags", "Tags"), tagsField)
        addRow(tr("Max. Eskalationsstufe", "Max. escalation level"), escalationSpinner)

        recurrenceCombo.addActionListener { updateNWeeks() }
        updateNWeeks()

        onSave {
            if (nameField.text.isBlank()) {
                errorDialog(this, taskErrorText(TaskError.EMPTY_NAME))
                return@onSave false
            }
            val weeks = WeekListParser.parse(weeksField.text)
            if (weeks == null) {
                errorDialog(this, taskErrorText(TaskError.INVALID_WEEK_LIST))
                return@onSave false
            }
            if (weekdaysOnlyBox.isSelected && weekendOnlyBox.isSelected) {
                errorDialog(this, taskErrorText(TaskError.INVALID_VALUES))
                return@onSave false
            }
            val category = categoryCombo.selectedItem as? de.zeitplaner.desktop.model.DCategory
            if (category == null) {
                errorDialog(this, taskErrorText(TaskError.CATEGORY_MISSING))
                return@onSave false
            }
            val recurrence = recurrenceCombo.selectedItem as RecurrenceType
            val reminderEnabled = reminderCheck.isSelected
            val reminderAt = if (reminderEnabled) {
                val epochDay = dateSpinnerEpochDay(reminderDate)
                LocalDate.ofEpochDay(epochDay).atTime(reminderTime.minutesOfDay / 60, reminderTime.minutesOfDay % 60)
                    .atZone(zone).toInstant().toEpochMilli()
            } else {
                null
            }
            val base = existing ?: DTask()
            val wasCompletedOnce = existing?.recurrence == RecurrenceType.ONCE && existing.isCompleted
            val task = base.copy(
                name = nameField.text.trim(),
                categoryId = category.id,
                description = descriptionArea.text.trim(),
                estimatedMinutes = spinnerIntValue(effortSpinner),
                recurrence = recurrence,
                recurrenceNWeeks = spinnerIntValue(nWeeksSpinner),
                priority = priorityCombo.selectedItem as de.zeitplaner.app.domain.model.Priority,
                weekdaysOnly = weekdaysOnlyBox.isSelected,
                weekendOnly = weekendOnlyBox.isSelected,
                allowedWeeks = weeks,
                timeWindowStartMinute = if (windowCheck.isSelected) windowStart.minutesOfDay else null,
                timeWindowEndMinute = if (windowCheck.isSelected) windowEnd.minutesOfDay else null,
                maxEscalation = spinnerIntValue(escalationSpinner),
                channels = if (base.channels != 0) base.channels else ReminderChannels.NOTIFICATION,
                tags = DocumentUtils.parseTags(tagsField.text),
                startDateEpochDay = dateSpinnerEpochDay(startDate),
                reminderEnabled = reminderEnabled,
                reminderAt = reminderAt,
                reminderTimeMinute = if (reminderEnabled) reminderTime.minutesOfDay else base.reminderTimeMinute,
                isCompleted = if (recurrence == RecurrenceType.ONCE) {
                    // Enabling a reminder on a completed one-time task reopens it.
                    if (wasCompletedOnce && reminderEnabled) false else base.isCompleted
                } else {
                    false
                },
                lastCompletedAt = base.lastCompletedAt,
            )
            val error = store.saveTask(task)
            if (error != null) {
                errorDialog(this, taskErrorText(error))
                false
            } else {
                true
            }
        }
    }

    private fun updateNWeeks() {
        val enabled = recurrenceCombo.selectedItem == RecurrenceType.EVERY_N_WEEKS
        nWeeksSpinner.isEnabled = enabled
        nWeeksSpinner.components.forEach { it.isEnabled = enabled }
    }

    private fun setWindowEnabled(enabled: Boolean) {
        windowStart.isEnabled = enabled
        windowEnd.isEnabled = enabled
        listOf(windowStart, windowEnd).forEach { field ->
            field.components.forEach { it.isEnabled = enabled }
        }
    }

    private fun setReminderEnabled(enabled: Boolean) {
        reminderDate.isEnabled = enabled
        reminderTime.components.forEach { it.isEnabled = enabled }
        (reminderTime.components.filterIsInstance<javax.swing.JPanel>()).forEach { panel ->
            panel.components.forEach { it.isEnabled = enabled }
        }
        reminderTime.components.forEach { component ->
            if (component is java.awt.Container) component.components.forEach { it.isEnabled = enabled }
        }
    }
}
