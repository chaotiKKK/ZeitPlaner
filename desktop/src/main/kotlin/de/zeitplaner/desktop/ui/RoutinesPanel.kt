package de.zeitplaner.desktop.ui

import de.zeitplaner.app.domain.planner.IsoWeeks
import de.zeitplaner.app.domain.rhythm.RhythmCalculator
import de.zeitplaner.desktop.data.DesktopStore
import de.zeitplaner.desktop.model.DCategory
import de.zeitplaner.desktop.model.DRoutine
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.GridLayout
import java.awt.Window
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JTable
import javax.swing.SwingConstants
import javax.swing.SwingUtilities
import javax.swing.border.EmptyBorder

/** Daily routines with a week strip, check-ins for today/past days, streaks and weekly rates. */
class RoutinesPanel(private val store: DesktopStore) : JPanel(BorderLayout()) {

    private var selectedDate: LocalDate = LocalDate.now()
    private val weekLabel = headingLabel("")
    private val dayStrip = JPanel(GridLayout(1, 7, 6, 0)).apply { isOpaque = false }
    private val selectedDayTitle = headingLabel("")
    private val selectedDayProgress = JLabel("")
    private val dayList = vBox()
    private val columns = listOf(
        tr("Name", "Name"),
        tr("Tage", "Days"),
        tr("Start", "Start"),
        tr("Dauer", "Duration"),
        tr("Kategorie", "Category"),
        tr("Serie", "Streak"),
        tr("Diese Woche", "This week"),
    )
    private val model = SimpleTableModel(columns)
    private val table = JTable(model)
    private var rowRoutineIds: List<Long> = emptyList()
    private val wrapper = vBox()

    init {
        background = BG_COLOR
        val page = pagePanel(
            tr("Alltag & Rhythmus", "Daily life & rhythm"),
            tr(
                "Wiederkehrende Routinen mit Wochentagen, Startzeit und Dauer. Abhaken ist für heute und vergangene Tage möglich; Zukunftstage sind gesperrt.",
                "Recurring routines with weekdays, start time, and duration. Check-off works for today and past days; future days are locked.",
            ),
        )
        wrapper.border = EmptyBorder(0, 0, 16, 0)

        // Day view card
        val dayCard = CardPanel(14)
        val dayInner = vBox()
        val navRow = JPanel(BorderLayout()).apply { isOpaque = false }
        val navButtons = hBox(6)
        navButtons.add(secondaryButton("‹") { shiftWeek(-1) })
        navButtons.add(weekLabel)
        navButtons.add(secondaryButton("›") { shiftWeek(1) })
        navButtons.add(secondaryButton(tr("Heute", "Today")) {
            selectedDate = LocalDate.now()
            refreshData()
        })
        navRow.add(navButtons, BorderLayout.WEST)
        dayInner.add(navRow)
        dayInner.add(Box.createVerticalStrut(10))
        dayInner.add(dayStrip)
        dayInner.add(Box.createVerticalStrut(12))
        val selectedHeader = JPanel(BorderLayout()).apply {
            isOpaque = false
            border = EmptyBorder(0, 2, 6, 2)
        }
        selectedHeader.add(selectedDayTitle, BorderLayout.WEST)
        selectedHeader.add(selectedDayProgress, BorderLayout.EAST)
        dayInner.add(selectedHeader)
        dayList.border = EmptyBorder(0, 2, 4, 2)
        dayInner.add(dayList)
        dayCard.add(dayInner, BorderLayout.NORTH)
        wrapper.add(dayCard)
        wrapper.add(Box.createVerticalStrut(12))

        // All routines card
        val routinesCard = CardPanel(14)
        val routinesInner = vBox()
        val header = JPanel(BorderLayout()).apply { isOpaque = false }
        header.add(headingLabel(tr("Alle Routinen", "All routines")), BorderLayout.WEST)
        val actions = hBox(8)
        actions.add(primaryButton(tr("Neue Routine", "New routine")) { openEditor(null) })
        actions.add(secondaryButton(tr("Bearbeiten", "Edit")) { withSelected { openEditor(it) } })
        actions.add(dangerButton(tr("Löschen", "Delete")) { withSelected { deleteRoutine(it) } })
        header.add(actions, BorderLayout.EAST)
        routinesInner.add(header)
        routinesInner.add(Box.createVerticalStrut(8))

        styleTable(table)
        table.setDefaultRenderer(Any::class.java, paddedRenderer())
        table.columnModel.getColumn(0).apply {
            preferredWidth = 210
            cellRenderer = paddedRenderer(bold = true)
        }
        table.columnModel.getColumn(1).preferredWidth = 150
        table.columnModel.getColumn(2).preferredWidth = 70
        table.columnModel.getColumn(3).preferredWidth = 80
        table.columnModel.getColumn(4).preferredWidth = 130
        table.columnModel.getColumn(5).apply {
            preferredWidth = 70
            cellRenderer = paddedRenderer(SwingConstants.CENTER)
        }
        table.columnModel.getColumn(6).apply {
            preferredWidth = 100
            cellRenderer = paddedRenderer(SwingConstants.CENTER)
        }
        table.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (!SwingUtilities.isLeftMouseButton(e) || e.clickCount != 2) return
                val row = table.rowAtPoint(e.point)
                val id = rowRoutineIds.getOrNull(row) ?: return
                store.data.routines.firstOrNull { it.id == id }?.let { openEditor(it) }
            }
        })
        val tableScroll = scroll(table)
        tableScroll.preferredSize = Dimension(600, 170)
        tableScroll.border = EmptyBorder(0, 0, 0, 0)
        routinesInner.add(tableScroll)
        routinesCard.add(routinesInner, BorderLayout.NORTH)
        wrapper.add(routinesCard)
        wrapper.add(Box.createVerticalStrut(12))

        val scrollWrapper = JPanel(BorderLayout()).apply {
            background = BG_COLOR
            add(wrapper, BorderLayout.NORTH)
        }
        page.add(scroll(scrollWrapper), BorderLayout.CENTER)
        add(page, BorderLayout.CENTER)
    }

    private fun shiftWeek(delta: Int) {
        selectedDate = selectedDate.plusWeeks(delta.toLong())
        refreshData()
    }

    private fun selectedRoutine(): DRoutine? {
        val row = table.selectedRow
        if (row < 0) return null
        val id = rowRoutineIds.getOrNull(row) ?: return null
        return store.data.routines.firstOrNull { it.id == id }
    }

    private fun withSelected(action: (DRoutine) -> Unit) {
        val routine = selectedRoutine()
        if (routine == null) {
            infoDialog(this, tr("Bitte zuerst eine Routine in der Tabelle auswählen.", "Please select a routine in the table first."))
        } else {
            action(routine)
        }
    }

    private fun openEditor(routine: DRoutine?) {
        RoutineEditDialog(SwingUtilities.getWindowAncestor(this), store, routine).showDialog()
    }

    private fun deleteRoutine(routine: DRoutine) {
        if (!confirmDialog(
                this,
                tr("Routine „${routine.name}“ mit allen Abhakungen löschen?", "Delete routine “${routine.name}” with all check-ins?"),
                tr("Routine löschen", "Delete routine"),
            )
        ) {
            return
        }
        store.deleteRoutine(routine.id)
    }

    fun refreshData() {
        val today = LocalDate.now()
        val data = store.data
        val categories = data.categories.associateBy { it.id }
        val weekStart = RhythmCalculator.weekStart(selectedDate)
        val weekEnd = weekStart.plusDays(6)

        // Week label and navigation
        val iso = IsoWeeks.weekRef(weekStart)
        val fmt = DateTimeFormatter.ofPattern("dd.MM.", uiLocale)
        weekLabel.text = tr(
            "KW ${iso.week}/${iso.year} · ${weekStart.format(fmt)}–${weekEnd.format(fmt)}${weekEnd.year}",
            "CW ${iso.week}/${iso.year} · ${weekStart.format(fmt)}–${weekEnd.format(fmt)}${weekEnd.year}",
        )

        // Day strip
        dayStrip.removeAll()
        val allCheckins = data.checkins.groupBy({ it.routineId }, { it.epochDay })
        for (offset in 0..6) {
            val date = weekStart.plusDays(offset.toLong())
            val scheduled = data.routines.filter { RhythmCalculator.isScheduled(it.daysMask, date) }
            val done = scheduled.count { routine -> date.toEpochDay() in allCheckins[routine.id].orEmpty() }
            val selected = date == selectedDate
            val badgeText = if (scheduled.isEmpty()) "–" else "$done/${scheduled.size}"
            val button = JButton(
                "<html><center><b>${weekdayShort(date.dayOfWeek)}</b><br>${date.dayOfMonth}.${date.monthValue}.<br>$badgeText</center></html>",
            ).apply {
                putClientProperty("JButton.buttonType", "roundRect")
                font = uiFont(11.5f)
                isFocusPainted = false
                cursor = java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR)
                preferredSize = Dimension(80, 62)
                background = if (selected) PRIMARY else (if (date == today) PRIMARY_PASTEL else null)
                foreground = if (selected) Color.WHITE else TEXT_PRIMARY
                isOpaque = selected || date == today
                addActionListener {
                    selectedDate = date
                    refreshData()
                }
            }
            dayStrip.add(button)
        }
        dayStrip.revalidate()
        dayStrip.repaint()

        // Selected day content
        selectedDayTitle.text = formatDateLong(selectedDate)
        val selectedEpochDay = selectedDate.toEpochDay()
        val todayEpochDay = today.toEpochDay()
        val dayRoutines = data.routines
            .filter { RhythmCalculator.isScheduled(it.daysMask, selectedDate) }
            .sortedWith(compareBy({ it.startMinute }, { it.name.lowercase() }))
        val checkedToday = dayRoutines.count { routine -> selectedEpochDay in allCheckins[routine.id].orEmpty() }
        selectedDayProgress.apply {
            text = tr("$checkedToday von ${dayRoutines.size} erledigt", "$checkedToday of ${dayRoutines.size} done")
            font = uiFont(12f, true)
            foreground = if (dayRoutines.isNotEmpty() && checkedToday == dayRoutines.size) GREEN_ACCENT else TEXT_SECONDARY
        }
        dayList.removeAll()
        if (dayRoutines.isEmpty()) {
            dayList.add(mutedLabel(tr("Für diesen Tag sind keine Routinen geplant.", "No routines scheduled for this day.")))
            dayList.add(Box.createVerticalStrut(4))
            dayList.add(linkButton(tr("+ Neue Routine", "+ New routine")) { openEditor(null) })
        } else {
            val future = selectedDate > today
            if (future) {
                dayList.add(mutedLabel(tr("Zukunftstag: Abhaken ist erst ab dem Tag selbst möglich.", "Future day: check-off is only possible from the day itself.")))
                dayList.add(Box.createVerticalStrut(4))
            }
            dayRoutines.forEach { routine ->
                val checked = selectedEpochDay in allCheckins[routine.id].orEmpty()
                val row = JPanel(BorderLayout(8, 0)).apply {
                    isOpaque = false
                    border = EmptyBorder(4, 0, 4, 0)
                }
                val box = JCheckBox().apply {
                    isOpaque = false
                    isFocusPainted = false
                    isSelected = checked
                    isEnabled = !future
                    toolTipText = tr("Für diesen Tag abhaken", "Check off for this day")
                    addActionListener { store.toggleCheckin(routine.id, selectedEpochDay) }
                }
                row.add(box, BorderLayout.WEST)
                val texts = vBox()
                texts.add(bodyLabel(routine.name).apply { font = uiFont(13f, true) })
                val category = routine.categoryId?.let { categories[it] }
                val details = buildString {
                    append(formatTimeMinute(routine.startMinute))
                    append(" · ").append(tr("${routine.durationMinutes} Min", "${routine.durationMinutes} min"))
                    if (category != null) append(" · ").append(category.icon).append(' ').append(category.name)
                    if (routine.notes.isNotBlank()) append(" · ").append(routine.notes.lineSequence().first().take(80))
                }
                texts.add(mutedLabel(details))
                row.add(texts, BorderLayout.CENTER)
                if (checked) {
                    row.add(badge(tr("Erledigt", "Done"), GREEN_BG, GREEN_FG), BorderLayout.EAST)
                }
                dayList.add(row)
            }
        }
        dayList.revalidate()
        dayList.repaint()

        // All routines table
        val todayEpoch = today.toEpochDay()
        val currentWeekStart = RhythmCalculator.weekStart(today)
        val currentWeekEnd = currentWeekStart.plusDays(6)
        val routines = data.routines.sortedWith(compareBy({ it.startMinute }, { it.name.lowercase() }))
        val selectedId = selectedRoutine()?.id
        rowRoutineIds = routines.map { it.id }
        model.setRows(
            routines.map { routine ->
                val checkedDays = allCheckins[routine.id].orEmpty().toSet()
                val streak = RhythmCalculator.currentStreak(routine.daysMask, checkedDays, today)
                val week = RhythmCalculator.summarize(routine.daysMask, checkedDays, currentWeekStart, currentWeekEnd)
                val category = routine.categoryId?.let { categories[it] }
                listOf(
                    routine.name,
                    daysMaskLabel(routine.daysMask),
                    formatTimeMinute(routine.startMinute),
                    tr("${routine.durationMinutes} Min", "${routine.durationMinutes} min"),
                    category?.let { "${it.icon} ${it.name}" } ?: "–",
                    if (streak == 1) tr("1 Tag", "1 day") else tr("$streak Tage", "$streak days"),
                    "${week.completed}/${week.scheduled}",
                )
            },
        )
        if (selectedId != null) {
            val row = rowRoutineIds.indexOf(selectedId)
            if (row >= 0) table.setRowSelectionInterval(row, row)
        }
        wrapper.revalidate()
        wrapper.repaint()
    }
}

/** Editor for a new or existing routine (check-in based, no Android-style reminder channels). */
class RoutineEditDialog(
    owner: Window?,
    private val store: DesktopStore,
    private val existing: DRoutine?,
) : FormDialog(owner, if (existing == null) tr("Neue Routine", "New routine") else tr("Routine bearbeiten", "Edit routine")) {

    private val nameField = textField(28).apply { text = existing?.name.orEmpty() }
    private val weekdayBoxes: Map<DayOfWeek, JCheckBox> = DayOfWeek.entries.associateWith { day ->
        val bit = 1 shl (day.value - 1)
        val initialMask = existing?.daysMask ?: RhythmCalculator.WEEKDAYS_MASK
        checkBox(weekdayShort(day), (initialMask and bit) != 0)
    }
    private val startField = TimeField(existing?.startMinute ?: 8 * 60)
    private val durationSpinner = intSpinner(5, 600, existing?.durationMinutes ?: 15, 5)
    private val categoryOptions: List<DCategory?> = listOf<DCategory?>(null) + store.data.categories.sortedBy { it.sortOrder }
    private val categoryCombo = labeledCombo(categoryOptions) { category ->
        category?.let { "${it.icon} ${it.name}" } ?: tr("Keine Kategorie", "No category")
    }.apply {
        val index = categoryOptions.indexOfFirst { it?.id == existing?.categoryId }
        selectedIndex = if (index >= 0) index else 0
    }
    private val notesArea = textArea(3, 28).apply { text = existing?.notes.orEmpty() }

    init {
        addRow(tr("Name", "Name"), nameField)
        val quick = hBox(6)
        quick.add(secondaryButton(tr("Täglich", "Daily")) { setDays(RhythmCalculator.ALL_DAYS_MASK) })
        quick.add(secondaryButton(tr("Werktags", "Weekdays")) { setDays(RhythmCalculator.WEEKDAYS_MASK) })
        quick.add(secondaryButton(tr("Wochenende", "Weekend")) { setDays(RhythmCalculator.WEEKEND_MASK) })
        addRow(tr("Schnellwahl", "Quick select"), quick)
        val daysPanel = JPanel(GridLayout(1, 7, 4, 0)).apply { isOpaque = false }
        DayOfWeek.entries.forEach { day -> daysPanel.add(weekdayBoxes.getValue(day)) }
        addRow(tr("Wochentage", "Weekdays"), daysPanel)
        addRow(tr("Startzeit", "Start time"), startField)
        addRow(tr("Dauer (Minuten)", "Duration (minutes)"), durationSpinner)
        addRow(tr("Kategorie", "Category"), categoryCombo)
        addRow(tr("Notiz", "Note"), scroll(notesArea).apply { preferredSize = Dimension(340, 76) })

        onSave {
            if (nameField.text.isBlank()) {
                errorDialog(this, routineErrorText(de.zeitplaner.desktop.data.RoutineError.EMPTY_NAME))
                return@onSave false
            }
            val mask = maskFromBoxes()
            if (mask == 0) {
                errorDialog(this, routineErrorText(de.zeitplaner.desktop.data.RoutineError.INVALID_DAYS))
                return@onSave false
            }
            val base = existing ?: DRoutine()
            val routine = base.copy(
                name = nameField.text.trim(),
                daysMask = mask,
                startMinute = startField.minutesOfDay,
                durationMinutes = spinnerIntValue(durationSpinner),
                categoryId = (categoryCombo.selectedItem as DCategory?)?.id,
                notes = notesArea.text.trim(),
            )
            val error = store.saveRoutine(routine)
            if (error != null) {
                errorDialog(this, routineErrorText(error))
                false
            } else {
                true
            }
        }
    }

    private fun setDays(mask: Int) {
        weekdayBoxes.forEach { (day, box) -> box.isSelected = (mask and (1 shl (day.value - 1))) != 0 }
    }

    private fun maskFromBoxes(): Int {
        var mask = 0
        weekdayBoxes.forEach { (day, box) -> if (box.isSelected) mask = mask or (1 shl (day.value - 1)) }
        return RhythmCalculator.normalizeMask(mask)
    }
}
