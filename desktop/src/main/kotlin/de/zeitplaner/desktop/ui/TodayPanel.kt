package de.zeitplaner.desktop.ui

import de.zeitplaner.app.domain.diabetes.GlucoseCalculator
import de.zeitplaner.app.domain.diabetes.GlucosePoint
import de.zeitplaner.app.domain.documents.DocumentDueRules
import de.zeitplaner.app.domain.model.DocumentStatus
import de.zeitplaner.app.domain.planner.IsoWeeks
import de.zeitplaner.app.domain.rhythm.RhythmCalculator
import de.zeitplaner.app.domain.today.TodayDocumentInput
import de.zeitplaner.app.domain.today.TodayOverviewCalculator
import de.zeitplaner.app.domain.today.TodayRoutineInput
import de.zeitplaner.app.domain.today.TodayTaskInput
import de.zeitplaner.desktop.data.DesktopStore
import de.zeitplaner.desktop.model.isOnceDone
import de.zeitplaner.desktop.model.toDomain
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Cursor
import java.awt.GridLayout
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.swing.Box
import javax.swing.JCheckBox
import javax.swing.JLabel
import javax.swing.JPanel

/** Start tab: date, summary tiles and the agenda for today (tasks, routines, mail, glucose). */
class TodayPanel(
    private val store: DesktopStore,
    private val openTab: (Int) -> Unit,
) : JPanel(BorderLayout()) {

    private val content = vBox()
    private val wrapper = JPanel(BorderLayout()).apply {
        background = BG_COLOR
        add(content, BorderLayout.NORTH)
    }

    init {
        background = BG_COLOR
        add(scroll(wrapper), BorderLayout.CENTER)
    }

    fun refreshData() {
        content.removeAll()
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val todayEpoch = today.toEpochDay()
        val data = store.data
        val categories = data.categories.associateBy { it.id }

        // Header
        val header = JPanel(BorderLayout()).apply {
            isOpaque = false
            border = javax.swing.border.EmptyBorder(6, 4, 14, 4)
        }
        val titleBlock = vBox()
        titleBlock.add(titleLabel(tr("Heute", "Today")))
        titleBlock.add(Box.createVerticalStrut(4))
        titleBlock.add(mutedLabel("${formatDateLong(today)}  ·  ${tr("KW", "CW")} ${IsoWeeks.weekRef(today).week}/${today.year}"))
        header.add(titleBlock, BorderLayout.WEST)
        content.add(header)
        content.add(Box.createVerticalStrut(10))

        // Shared calculations
        val checkedRoutineIds = store.checkedRoutineIds(todayEpoch)
        val overview = TodayOverviewCalculator.calculate(
            nowMillis = now,
            zone = zone,
            tasks = data.tasks.map { task ->
                TodayTaskInput(
                    id = task.id,
                    name = task.name,
                    recurrence = task.recurrence,
                    priority = task.priority,
                    isCompleted = task.isCompleted,
                    isReminderActive = task.isReminderActive,
                    reminderAt = task.reminderAt,
                )
            },
            routines = data.routines.map { routine ->
                TodayRoutineInput(routine.id, routine.name, routine.daysMask, routine.startMinute, routine.durationMinutes)
            },
            checkedRoutineIdsToday = checkedRoutineIds,
            documents = data.documents.map { TodayDocumentInput(it.dueDateEpochDay, it.status) },
            maxTaskItems = 100,
            maxRoutineItems = 100,
        )

        // Summary tiles
        val grid = JPanel(GridLayout(1, 4, 12, 0)).apply { isOpaque = false }
        val latest = store.latestReading()
        val glucoseSettings = data.glucoseSettings.toDomain()
        val glucoseSubtitle: String
        val glucoseValue: String
        if (latest != null) {
            val status = GlucoseCalculator.statusFor(latest.valueMgDl, glucoseSettings)
            glucoseValue = "${formatGlucoseValue(latest.valueMgDl, glucoseSettings.unit)} ${glucoseSettings.unit.symbol}"
            glucoseSubtitle = "${status.label()} · ${ageText(latest.timestamp, now)}"
        } else {
            glucoseValue = "–"
            glucoseSubtitle = tr("Keine Werte", "No readings")
        }
        grid.add(
            summaryTile(
                title = tr("Aufgaben", "Tasks"),
                value = "${overview.agendaTaskCount}",
                subtitle = tr("${overview.dueTaskCount} heute · ${overview.overdueTaskCount} überfällig", "${overview.dueTaskCount} today · ${overview.overdueTaskCount} overdue"),
                accent = if (overview.overdueTaskCount > 0) RED_ACCENT else PRIMARY,
                onClick = { openTab(1) },
            ),
        )
        grid.add(
            summaryTile(
                title = tr("Routinen", "Routines"),
                value = "${overview.routineCompleted}/${overview.routineTotal}",
                subtitle = tr("${overview.openRoutineCount} offen", "${overview.openRoutineCount} open"),
                accent = if (overview.openRoutineCount > 0) YELLOW_ACCENT else GREEN_ACCENT,
                onClick = { openTab(3) },
            ),
        )
        grid.add(
            summaryTile(
                title = tr("Post", "Mail"),
                value = "${overview.documentsDueCount}",
                subtitle = tr("${overview.documentsDueToday} heute · ${overview.documentsOverdue} überfällig", "${overview.documentsDueToday} today · ${overview.documentsOverdue} overdue"),
                accent = if (overview.documentsOverdue > 0) RED_ACCENT else PRIMARY,
                onClick = { openTab(5) },
            ),
        )
        grid.add(
            summaryTile(
                title = tr("Glukose", "Glucose"),
                value = glucoseValue,
                subtitle = glucoseSubtitle,
                accent = if (latest != null) GlucoseCalculator.statusFor(latest.valueMgDl, glucoseSettings).color() else PRIMARY,
                onClick = { openTab(4) },
            ),
        )
        content.add(grid)
        content.add(Box.createVerticalStrut(12))

        // Two-column row: tasks and routines
        val columns = JPanel(GridLayout(1, 2, 12, 0)).apply { isOpaque = false }

        // Tasks card
        val tasksCard = CardPanel()
        val tasksHeader = JPanel(BorderLayout()).apply { isOpaque = false }
        tasksHeader.add(headingLabel(tr("Aufgaben im Blick", "Tasks in focus")), BorderLayout.WEST)
        tasksHeader.add(linkButton(tr("Alle anzeigen", "Show all")) { openTab(1) }, BorderLayout.EAST)
        tasksCard.add(tasksHeader, BorderLayout.NORTH)
        val taskList = vBox().apply { border = javax.swing.border.EmptyBorder(8, 0, 0, 0) }
        val tasksById = data.tasks.associateBy { it.id }
        if (overview.agendaTasks.isEmpty()) {
            taskList.add(mutedLabel(tr("Keine offenen Aufgaben für heute oder überfällig.", "No open tasks due today or overdue.")))
            taskList.add(Box.createVerticalStrut(4))
            taskList.add(linkButton(tr("+ Neue Aufgabe", "+ New task")) { openTab(1) })
        } else {
            overview.agendaTasks.take(8).forEach { item ->
                val task = tasksById[item.id] ?: return@forEach
                val category = categories[task.categoryId]
                val row = JPanel(BorderLayout(8, 0)).apply {
                    isOpaque = false
                    border = javax.swing.border.EmptyBorder(4, 0, 4, 0)
                }
                val box = JCheckBox().apply {
                    isOpaque = false
                    isFocusPainted = false
                    toolTipText = tr("Erledigt", "Done")
                    addActionListener {
                        if (task.isOnceDone()) {
                            store.setTaskCompleted(task.id, true)
                        } else {
                            store.completeTask(task.id)
                        }
                    }
                }
                row.add(box, BorderLayout.WEST)
                val texts = vBox()
                texts.add(bodyLabel(task.name).apply { font = uiFont(13f, true) })
                val detail = buildString {
                    append(category?.icon ?: "").append(' ').append(category?.name ?: "")
                    append(" · ").append(tr("${task.estimatedMinutes} Min", "${task.estimatedMinutes} min"))
                    if (task.steps.isNotEmpty()) {
                        val doneSteps = task.steps.count { it.isDone }
                        append(" · ").append(tr("Schritte $doneSteps/${task.steps.size}", "steps $doneSteps/${task.steps.size}"))
                        if (!task.isOnceDone()) {
                            task.steps.firstOrNull { !it.isDone }?.let { append(" · ").append(it.title) }
                        }
                    }
                }
                texts.add(mutedLabel(detail))
                row.add(texts, BorderLayout.CENTER)
                val badgeText = when {
                    item.isReminderActive -> tr("Jetzt fällig", "Due now")
                    item.overdue -> tr("Überfällig", "Overdue")
                    else -> formatReminder(item.reminderAt, now)
                }
                val badgeBg = if (item.overdue || item.isReminderActive) RED_BG else SURFACE_VARIANT
                val badgeFg = if (item.overdue || item.isReminderActive) RED_FG else TEXT_SECONDARY
                row.add(badge(badgeText, badgeBg, badgeFg), BorderLayout.EAST)
                taskList.add(row)
            }
            if (overview.agendaTasks.size > 8) {
                taskList.add(Box.createVerticalStrut(4))
                taskList.add(mutedLabel(tr("… und ${overview.agendaTasks.size - 8} weitere", "… and ${overview.agendaTasks.size - 8} more")))
            }
        }
        tasksCard.add(taskList, BorderLayout.CENTER)
        columns.add(tasksCard)

        // Routines card
        val routinesCard = CardPanel()
        val routinesHeader = JPanel(BorderLayout()).apply { isOpaque = false }
        routinesHeader.add(headingLabel(tr("Routinen heute", "Routines today")), BorderLayout.WEST)
        routinesHeader.add(linkButton(tr("Alle anzeigen", "Show all")) { openTab(3) }, BorderLayout.EAST)
        routinesCard.add(routinesHeader, BorderLayout.NORTH)
        val routineList = vBox().apply { border = javax.swing.border.EmptyBorder(8, 0, 0, 0) }
        val scheduledToday = data.routines
            .filter { RhythmCalculator.isScheduled(it.daysMask, today) }
            .sortedWith(compareBy({ it.startMinute }, { it.name.lowercase() }))
        if (scheduledToday.isEmpty()) {
            routineList.add(mutedLabel(tr("Heute sind keine Routinen geplant.", "No routines scheduled for today.")))
            routineList.add(Box.createVerticalStrut(4))
            routineList.add(linkButton(tr("+ Neue Routine", "+ New routine")) { openTab(3) })
        } else {
            scheduledToday.forEach { routine ->
                val row = JPanel(BorderLayout(8, 0)).apply {
                    isOpaque = false
                    border = javax.swing.border.EmptyBorder(4, 0, 4, 0)
                }
                val box = JCheckBox().apply {
                    isOpaque = false
                    isFocusPainted = false
                    isSelected = routine.id in checkedRoutineIds
                    toolTipText = tr("Für heute abhaken", "Check off for today")
                    addActionListener { store.toggleCheckin(routine.id, todayEpoch, now) }
                }
                row.add(box, BorderLayout.WEST)
                val texts = vBox()
                texts.add(bodyLabel(routine.name).apply { font = uiFont(13f, true) })
                val category = routine.categoryId?.let { categories[it] }
                val details = buildString {
                    append(formatTimeMinute(routine.startMinute))
                    append(" · ").append(tr("${routine.durationMinutes} Min", "${routine.durationMinutes} min"))
                    if (category != null) append(" · ").append(category.icon).append(' ').append(category.name)
                }
                texts.add(mutedLabel(details))
                row.add(texts, BorderLayout.CENTER)
                if (routine.id in checkedRoutineIds) {
                    row.add(badge(tr("Erledigt", "Done"), GREEN_BG, GREEN_FG), BorderLayout.EAST)
                }
                routineList.add(row)
            }
        }
        routinesCard.add(routineList, BorderLayout.CENTER)
        columns.add(routinesCard)
        content.add(columns)
        content.add(Box.createVerticalStrut(12))

        // Mail card
        val mailCard = CardPanel()
        val mailHeader = JPanel(BorderLayout()).apply { isOpaque = false }
        mailHeader.add(headingLabel(tr("Post fällig", "Mail due")), BorderLayout.WEST)
        mailHeader.add(linkButton(tr("Alle anzeigen", "Show all")) { openTab(5) }, BorderLayout.EAST)
        mailCard.add(mailHeader, BorderLayout.NORTH)
        val mailList = vBox().apply { border = javax.swing.border.EmptyBorder(8, 0, 0, 0) }
        val actionableDocs = data.documents
            .filter { DocumentDueRules.isActionable(it.dueDateEpochDay, it.status, todayEpoch) }
            .sortedWith(compareBy({ it.dueDateEpochDay ?: Long.MAX_VALUE }, { it.title.lowercase() }))
        if (actionableDocs.isEmpty()) {
            mailList.add(mutedLabel(tr("Keine Dokumente fällig oder überfällig.", "No documents due or overdue.")))
        } else {
            actionableDocs.take(8).forEach { doc ->
                val row = JPanel(BorderLayout(8, 0)).apply {
                    isOpaque = false
                    border = javax.swing.border.EmptyBorder(4, 0, 4, 0)
                }
                val overdue = DocumentDueRules.isOverdue(doc.dueDateEpochDay, doc.status, todayEpoch)
                val title = bodyLabel("${doc.type.emoji()} ${doc.title}").apply { font = uiFont(13f, true) }
                row.add(title, BorderLayout.CENTER)
                val dueText = when {
                    overdue -> tr("Überfällig seit ${formatEpochDay(doc.dueDateEpochDay!!)}", "Overdue since ${formatEpochDay(doc.dueDateEpochDay!!)}")
                    else -> tr("Heute fällig", "Due today")
                }
                row.add(badge(dueText, if (overdue) RED_BG else YELLOW_BG, if (overdue) RED_FG else YELLOW_FG), BorderLayout.EAST)
                mailList.add(row)
            }
            if (actionableDocs.size > 8) {
                mailList.add(Box.createVerticalStrut(4))
                mailList.add(mutedLabel(tr("… und ${actionableDocs.size - 8} weitere", "… and ${actionableDocs.size - 8} more")))
            }
        }
        mailCard.add(mailList, BorderLayout.CENTER)
        content.add(mailCard)
        content.add(Box.createVerticalStrut(16))

        content.revalidate()
        content.repaint()
    }

    private fun summaryTile(title: String, value: String, subtitle: String, accent: Color, onClick: () -> Unit): JPanel {
        val tile = CardPanel(14)
        tile.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        val inner = vBox()
        inner.add(mutedLabel(title))
        inner.add(Box.createVerticalStrut(4))
        inner.add(JLabel(value).apply {
            font = uiFont(24f, true)
            foreground = accent
        })
        inner.add(Box.createVerticalStrut(2))
        val subtitleLabel = mutedLabel(subtitle)
        inner.add(subtitleLabel)
        tile.add(inner, BorderLayout.CENTER)
        val listener = object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                onClick()
            }
        }
        fun attach(component: java.awt.Component) {
            component.addMouseListener(listener)
            if (component is java.awt.Container) component.components.forEach { attach(it) }
        }
        attach(tile)
        return tile
    }
}
