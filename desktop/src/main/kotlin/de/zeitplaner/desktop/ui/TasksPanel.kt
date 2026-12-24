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
import de.zeitplaner.desktop.model.DTaskStep
import de.zeitplaner.desktop.model.isOnceDone
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Cursor
import java.awt.FlowLayout
import java.awt.Window
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.DefaultListCellRenderer
import javax.swing.DefaultListModel
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JLabel
import javax.swing.JList
import javax.swing.JPanel
import javax.swing.JTable
import javax.swing.ListSelectionModel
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
        tr("Schritte", "Steps"),
        tr("Abhängigkeit", "Dependency"),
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
                "Alle Aufgaben mit Kategorie, Aufwand, Wiederholung, Schritten, Abhängigkeiten und optionaler Erinnerung. Erinnerungen werden angezeigt, solange ZeitPlaner läuft.",
                "All tasks with category, effort, recurrence, steps, dependencies, and an optional reminder. Reminders are shown while ZeitPlaner is running.",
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
        actions.add(secondaryButton(tr("Schritt fertig", "Complete step")) { withSelected { completeNextStep(it) } })
        actions.add(secondaryButton(tr("Duplizieren", "Duplicate")) { withSelected { duplicate(it) } })
        actions.add(dangerButton(tr("Löschen", "Delete")) { withSelected { delete(it) } })
        actionRow.add(actions, BorderLayout.WEST)
        actionRow.add(countLabel, BorderLayout.EAST)
        top.add(actionRow)
        card.add(top, BorderLayout.NORTH)

        styleTable(table)
        table.autoResizeMode = JTable.AUTO_RESIZE_OFF
        table.setDefaultRenderer(Any::class.java, paddedRenderer())
        table.columnModel.getColumn(0).apply {
            preferredWidth = 36
            minWidth = 36
            maxWidth = 44
            cellRenderer = paddedRenderer(SwingConstants.CENTER, bold = true)
        }
        table.columnModel.getColumn(1).apply {
            preferredWidth = 200
            cellRenderer = paddedRenderer(bold = true, foregroundForRow = { rowColors.getOrNull(it) }, tooltipForRow = { rowTooltips.getOrNull(it) })
        }
        table.columnModel.getColumn(2).preferredWidth = 110
        table.columnModel.getColumn(3).apply {
            preferredWidth = 65
            cellRenderer = paddedRenderer(SwingConstants.RIGHT)
        }
        table.columnModel.getColumn(4).preferredWidth = 105
        table.columnModel.getColumn(5).preferredWidth = 75
        table.columnModel.getColumn(6).apply {
            preferredWidth = 120
            cellRenderer = paddedRenderer(foregroundForRow = { rowColors.getOrNull(it) })
        }
        table.columnModel.getColumn(7).apply {
            preferredWidth = 170
            cellRenderer = paddedRenderer(
                foregroundForRow = { rowColors.getOrNull(it) },
                tooltipForRow = { rowTooltips.getOrNull(it) },
            )
        }
        table.columnModel.getColumn(8).apply {
            preferredWidth = 175
            cellRenderer = paddedRenderer(
                foregroundForRow = { rowColors.getOrNull(it) },
                tooltipForRow = { rowTooltips.getOrNull(it) },
            )
        }
        table.columnModel.getColumn(9).apply {
            preferredWidth = 100
            cellRenderer = paddedRenderer(tooltipForRow = { rowTooltips.getOrNull(it) })
        }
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

    private fun completeNextStep(task: DTask) {
        if (task.isOnceDone() || task.steps.none { !it.isDone }) {
            infoDialog(this, tr("Diese Aufgabe hat keine offenen Schritte.", "This task has no open steps."))
            return
        }
        store.completeNextStep(task.id)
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
            button.foreground = if (selected) ON_PRIMARY else UIManagerForeground()
            button.isOpaque = selected
            button.putClientProperty("JButton.buttonType", if (selected) "roundRect" else "outlined")
        }
        val selectedId = selectedTask()?.id
        val tasks = store.filterTasks(filter, query = searchField.text, now = now)
        val categories = store.data.categories.associateBy { it.id }
        val tasksById = store.data.tasks.associateBy { it.id }
        val dependencySatisfied = store.dependencySatisfaction()
        val waitingTaskIds = tasks
            .filter { it.dependsOnTaskIds.isNotEmpty() && dependencySatisfied[it.id] == false }
            .mapTo(mutableSetOf()) { it.id }
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        rowIds = tasks.map { it.id }
        rowColors = tasks.map { task ->
            val overdue = TaskRules.isOverdue(task.reminderAt, task.isOnceDone(), dayStart, task.isReminderActive)
            when {
                overdue -> ERROR_RED
                task.isOnceDone() -> OUTLINE
                task.id in waitingTaskIds -> YELLOW_ACCENT
                else -> null
            }
        }
        rowTooltips = tasks.map { task ->
            buildString {
                if (task.description.isNotBlank()) append(task.description).append("\n")
                if (task.steps.isNotEmpty()) {
                    append(tr("Schritte:", "Steps:")).append("\n")
                    task.steps.forEach { step ->
                        append(if (step.isDone) "✓ " else "○ ").append(step.title)
                        append(" · ").append(tr("${step.estimatedMinutes} Min", "${step.estimatedMinutes} min")).append("\n")
                    }
                }
                if (task.dependsOnTaskIds.isNotEmpty()) {
                    val names = task.dependsOnTaskIds.mapNotNull { id -> tasksById[id]?.name }
                    if (names.isNotEmpty()) {
                        append(tr("Voraussetzungen: ", "Prerequisites: ")).append(names.joinToString(", ")).append("\n")
                    }
                }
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
                val stepDone = task.steps.count { it.isDone }
                val nextStep = if (done) null else task.steps.firstOrNull { !it.isDone }
                val stepsText = when {
                    task.steps.isEmpty() -> "—"
                    nextStep != null -> tr(
                        "$stepDone/${task.steps.size} · ${nextStep.title}",
                        "$stepDone/${task.steps.size} · ${nextStep.title}",
                    )
                    else -> "$stepDone/${task.steps.size}"
                }
                val dependencyText = when {
                    task.dependsOnTaskIds.isEmpty() -> "—"
                    task.id in waitingTaskIds -> tr("Wartet auf Voraussetzung", "Waiting for prerequisite")
                    else -> tr("Voraussetzung erfüllt", "Prerequisite met")
                }
                listOf(
                    symbol,
                    task.name,
                    category?.let { "${it.icon} ${it.name}" } ?: "–",
                    tr("${task.estimatedMinutes} Min", "${task.estimatedMinutes} min"),
                    recurrenceText(task.recurrence, task.recurrenceNWeeks),
                    task.priority.label(),
                    reminder,
                    stepsText,
                    dependencyText,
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
    private val steps = existing?.steps.orEmpty().sortedBy { it.sortOrder }.map { it.copy() }.toMutableList()
    private val stepsModel = DefaultListModel<DTaskStep>()
    private val stepsList = JList(stepsModel)
    private val stepTitleField = textField(20)
    private val stepMinutesSpinner = intSpinner(5, 600, 10, 5)
    private val addStepButton = secondaryButton(tr("Hinzufügen", "Add")) { addStep() }
    private val stepUpButton = secondaryButton("↑") { moveSelectedStep(-1) }
    private val stepDownButton = secondaryButton("↓") { moveSelectedStep(1) }
    private val stepRemoveButton = secondaryButton(tr("Entfernen", "Remove")) { removeSelectedStep() }
    private val stepsCountLabel = mutedLabel("")
    private val dependencyTasks = store.data.tasks
        .filter { it.id != existing?.id }
        .sortedBy { it.name.lowercase() }
    private val dependencyBoxes = mutableListOf<Pair<Long, JCheckBox>>()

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

        stepsList.apply {
            visibleRowCount = 4
            selectionMode = ListSelectionModel.SINGLE_SELECTION
            background = SURFACE
            foreground = TEXT_PRIMARY
            fixedCellHeight = 28
            cellRenderer = object : DefaultListCellRenderer() {
                override fun getListCellRendererComponent(
                    list: JList<*>?,
                    value: Any?,
                    index: Int,
                    isSelected: Boolean,
                    cellHasFocus: Boolean,
                ): Component {
                    val step = value as? DTaskStep
                    val done = step?.isDone == true
                    val text = step?.let {
                        tr(
                            "${index + 1}. ${if (done) "✓ " else ""}${it.title} · ${it.estimatedMinutes} Min",
                            "${index + 1}. ${if (done) "✓ " else ""}${it.title} · ${it.estimatedMinutes} min",
                        )
                    }.orEmpty()
                    val component = super.getListCellRendererComponent(list, text, index, isSelected, cellHasFocus)
                    if (component is JLabel) {
                        component.font = uiFont(13f, done)
                        component.border = EmptyBorder(4, 8, 4, 8)
                    }
                    return component
                }
            }
        }
        stepsList.addListSelectionListener { if (!it.valueIsAdjusting) updateStepControls() }
        stepTitleField.toolTipText = tr("Titel des Schritts (max. 140 Zeichen)", "Step title (max. 140 characters)")
        stepTitleField.addActionListener { addStep() }

        val stepsBox = vBox()
        stepsBox.add(bodyLabel(tr("Aufgabenschritte", "Task steps")))
        stepsBox.add(Box.createVerticalStrut(2))
        stepsBox.add(
            mutedLabel(
                tr(
                    "Bis zu 30 Teilschritte (5–600 Min je Schritt). Der letzte offene Schritt schließt die Aufgabe ab; bei wiederkehrenden Aufgaben starten die Schritte neu.",
                    "Up to 30 steps (5–600 min each). The last open step completes the task; recurring tasks restart the steps.",
                ),
            ),
        )
        stepsBox.add(Box.createVerticalStrut(6))
        stepsBox.add(
            scroll(stepsList).apply {
                preferredSize = java.awt.Dimension(480, 110)
                alignmentX = Component.LEFT_ALIGNMENT
            },
        )
        stepsBox.add(Box.createVerticalStrut(6))
        stepsBox.add(
            hBox(6, stepTitleField, stepMinutesSpinner, bodyLabel("Min"), addStepButton).apply {
                alignmentX = Component.LEFT_ALIGNMENT
            },
        )
        stepsBox.add(Box.createVerticalStrut(4))
        stepsBox.add(
            hBox(6, stepUpButton, stepDownButton, stepRemoveButton, stepsCountLabel).apply {
                alignmentX = Component.LEFT_ALIGNMENT
            },
        )
        addBlock(stepsBox, 8, 8)

        val dependencyBox = vBox()
        dependencyBox.add(bodyLabel(tr("Voraussetzungen", "Prerequisites")))
        dependencyBox.add(Box.createVerticalStrut(2))
        dependencyBox.add(
            mutedLabel(
                tr(
                    "Aufgaben, die zuerst erledigt sein müssen. Eine Aufgabe wird erst erinnert, wenn alle Voraussetzungen erfüllt sind.",
                    "Tasks that must be completed first. A task is only reminded once all prerequisites are met.",
                ),
            ),
        )
        dependencyBox.add(Box.createVerticalStrut(4))
        if (dependencyTasks.isEmpty()) {
            dependencyBox.add(mutedLabel(tr("Keine weiteren Aufgaben vorhanden.", "No other tasks available.")))
        } else {
            val existingDependencies = existing?.dependsOnTaskIds.orEmpty().toSet()
            val dependencyPanel = JPanel().apply {
                layout = BoxLayout(this, BoxLayout.Y_AXIS)
                isOpaque = false
            }
            dependencyTasks.forEach { candidate ->
                val label = candidate.name + if (candidate.isOnceDone()) " ✓" else ""
                val box = checkBox(label, candidate.id in existingDependencies)
                box.alignmentX = Component.LEFT_ALIGNMENT
                dependencyBoxes += candidate.id to box
                dependencyPanel.add(box)
            }
            dependencyBox.add(
                scroll(dependencyPanel).apply {
                    preferredSize = java.awt.Dimension(480, 110)
                    alignmentX = Component.LEFT_ALIGNMENT
                },
            )
        }
        addBlock(dependencyBox, 8, 8)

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
        rebuildStepList()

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
                steps = steps.toList(),
                dependsOnTaskIds = dependencyBoxes.filter { it.second.isSelected }.map { it.first },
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

    private fun rebuildStepList(selectedIndex: Int = stepsList.selectedIndex) {
        stepsModel.clear()
        steps.forEach { stepsModel.addElement(it) }
        if (steps.isNotEmpty()) {
            stepsList.selectedIndex = selectedIndex.coerceIn(0, steps.lastIndex)
        }
        updateStepControls()
    }

    private fun updateStepControls() {
        val index = stepsList.selectedIndex
        val canAdd = steps.size < DesktopStore.MAX_STEPS
        stepsCountLabel.text = tr("${steps.size} von ${DesktopStore.MAX_STEPS} Schritten", "${steps.size} of ${DesktopStore.MAX_STEPS} steps")
        addStepButton.isEnabled = canAdd
        stepTitleField.isEnabled = canAdd
        stepMinutesSpinner.isEnabled = canAdd
        stepUpButton.isEnabled = index > 0
        stepDownButton.isEnabled = index in 0 until steps.lastIndex
        stepRemoveButton.isEnabled = index in steps.indices
    }

    private fun addStep() {
        val title = stepTitleField.text.trim()
        if (title.isEmpty() || steps.size >= DesktopStore.MAX_STEPS) {
            errorDialog(this, tr("Bitte einen Schritt-Titel eingeben (maximal 30 Schritte).", "Please enter a step title (maximum 30 steps)."))
            return
        }
        steps += DTaskStep(
            id = (steps.maxOfOrNull { it.id } ?: 0L) + 1L,
            title = title.take(140),
            estimatedMinutes = spinnerIntValue(stepMinutesSpinner),
        )
        stepTitleField.text = ""
        rebuildStepList(selectedIndex = steps.lastIndex)
        stepsList.ensureIndexIsVisible(steps.lastIndex)
    }

    private fun moveSelectedStep(delta: Int) {
        val index = stepsList.selectedIndex
        val target = index + delta
        if (index !in steps.indices || target !in steps.indices) return
        val item = steps.removeAt(index)
        steps.add(target, item)
        rebuildStepList(selectedIndex = target)
    }

    private fun removeSelectedStep() {
        val index = stepsList.selectedIndex
        if (index !in steps.indices) return
        steps.removeAt(index)
        rebuildStepList(selectedIndex = index.coerceAtMost(steps.lastIndex))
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
