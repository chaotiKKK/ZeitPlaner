@file:Suppress("unused")

package de.zeitplaner.desktop.ui

import de.zeitplaner.app.domain.model.CategorySpec
import de.zeitplaner.app.domain.model.PlanMode
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.planner.EarliestInfeasibleReason
import de.zeitplaner.app.domain.planner.EarliestPeriodOutcome
import de.zeitplaner.app.domain.planner.IsoWeeks
import de.zeitplaner.app.domain.planner.PeriodResolver
import de.zeitplaner.app.domain.planner.PlanningAnalysis
import de.zeitplaner.app.domain.planner.PlanningEngine
import de.zeitplaner.app.domain.planner.TrafficLight
import de.zeitplaner.app.domain.planner.WeekRef
import de.zeitplaner.app.domain.planner.WeekSpan
import de.zeitplaner.desktop.data.DesktopStore
import de.zeitplaner.desktop.model.DPlan
import de.zeitplaner.desktop.model.DTask
import de.zeitplaner.desktop.model.toSpec
import java.awt.BorderLayout
import java.awt.CardLayout
import java.awt.Color
import java.awt.Cursor
import java.awt.Dimension
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GridLayout
import java.awt.RenderingHints
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.JComboBox
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JSpinner
import javax.swing.JTable
import javax.swing.JTextArea
import javax.swing.border.EmptyBorder
import javax.swing.event.ListSelectionEvent

/** Planner tab: year planner with saved plans and the two planning modes. */
class PlannerPanel(private val store: DesktopStore) : JPanel(BorderLayout()) {

    private val tabs = javax.swing.JTabbedPane().apply { font = uiFont(13f, true) }
    private val yearView = YearPlannerView(store)
    private val planView = PlanenView(store) { year ->
        yearView.selectYear(year)
        yearView.clearSelectionAndRefresh()
        tabs.selectedIndex = 0
    }

    init {
        background = BG_COLOR
        val page = pagePanel(
            tr("Planer", "Planner"),
            tr(
                "Jahresplaner mit KW 1–53, Realismus-Check für einen Zeitraum (Modus A) und Berechnung des frühesten realistischen Zeitraums (Modus B).",
                "Year planner with CW 1–53, realism check for a period (Mode A), and calculation of the earliest realistic period (Mode B).",
            ),
        )
        tabs.addTab(tr("Jahresplaner", "Year planner"), yearView)
        tabs.addTab(tr("Planen", "Plan"), planView)
        page.add(tabs, BorderLayout.CENTER)
        add(page, BorderLayout.CENTER)
    }

    fun refreshData() {
        yearView.refreshData()
        planView.refreshData()
    }
}

// ---------------------------------------------------------------------------------------------
// Year planner
// ---------------------------------------------------------------------------------------------

private data class PlanInfo(
    val plan: DPlan,
    val span: WeekSpan,
    val analysis: PlanningAnalysis?,
    val light: TrafficLight,
    val hoursLabel: String,
)

private class YearPlannerView(private val store: DesktopStore) : JPanel(BorderLayout(0, 12)) {

    private var selectedYear: Int = LocalDate.now().year
    private var selectedPlanId: Long? = null
    private var planInfos: List<PlanInfo> = emptyList()
    private var rowPlanIds: List<Long> = emptyList()
    private var rowLights: List<TrafficLight?> = emptyList()
    private var updatingSelection = false

    private val yearLabel = headingLabel("")
    private val quartersPanel = JPanel(GridLayout(2, 2, 12, 12)).apply { isOpaque = false }
    private val planColumns = listOf(
        tr("Name", "Name"),
        tr("Zeitraum", "Period"),
        tr("Modus", "Mode"),
        tr("Ampel", "Rating"),
        tr("Auslastung", "Utilization"),
        tr("Aufgaben", "Tasks"),
    )
    private val planModel = SimpleTableModel(planColumns)
    private val planTable = JTable(planModel)
    private val detailsArea = textArea(9, 36).apply {
        isEditable = false
        background = SURFACE
        foreground = TEXT_PRIMARY
        font = uiFont(12.5f)
        border = EmptyBorder(4, 4, 4, 4)
    }
    private val detailsCardTitle = headingLabel(tr("Plandetails", "Plan details"))
    private val plansHeader = headingLabel(tr("Gespeicherte Pläne", "Saved plans"))
    private val topPanel = vBox()

    init {
        isOpaque = false

        val yearControls = hBox(6)
        yearControls.add(secondaryButton("‹") { changeYear(-1) })
        yearControls.add(yearLabel)
        yearControls.add(secondaryButton("›") { changeYear(1) })
        yearControls.add(secondaryButton(tr("Heute", "Today")) {
            selectedYear = LocalDate.now().year
            selectedPlanId = null
            refreshData()
        })
        yearControls.add(Box.createHorizontalStrut(14))
        yearControls.add(badge("🟢 ${tr("Realistisch", "Realistic")}", GREEN_BG, GREEN_FG))
        yearControls.add(badge("🟡 ${tr("Knapp", "Tight")}", YELLOW_BG, YELLOW_FG))
        yearControls.add(badge("🔴 ${tr("Überlastet", "Overloaded")}", RED_BG, RED_FG))
        yearControls.add(Box.createHorizontalStrut(10))
        yearControls.add(mutedLabel(tr("Zellen zeigen die Ampel des neuesten Plans; anklicken für Details.", "Cells show the rating of the newest plan; click for details.")))

        topPanel.add(yearControls)
        topPanel.add(Box.createVerticalStrut(10))
        topPanel.add(quartersPanel)

        // Saved plans table
        styleTable(planTable)
        planTable.setDefaultRenderer(Any::class.java, paddedRenderer())
        planTable.columnModel.getColumn(0).apply {
            preferredWidth = 150
            cellRenderer = paddedRenderer(bold = true)
        }
        planTable.columnModel.getColumn(1).preferredWidth = 130
        planTable.columnModel.getColumn(2).preferredWidth = 140
        planTable.columnModel.getColumn(3).apply {
            preferredWidth = 150
            cellRenderer = paddedRenderer(bold = true, foregroundForRow = { rowLights.getOrNull(it)?.contentColor() })
        }
        planTable.columnModel.getColumn(4).preferredWidth = 90
        planTable.columnModel.getColumn(5).preferredWidth = 70
        planTable.selectionModel.addListSelectionListener { event: ListSelectionEvent ->
            if (event.valueIsAdjusting || updatingSelection) return@addListSelectionListener
            val row = planTable.selectedRow
            val id = rowPlanIds.getOrNull(row) ?: return@addListSelectionListener
            val plan = store.data.plans.firstOrNull { it.id == id } ?: return@addListSelectionListener
            selectedPlanId = id
            val span = store.planSpan(plan)
            if (span != null && selectedYear !in span.start.year..span.end.year) {
                selectedYear = span.start.year
            }
            refreshData()
        }

        val plansCard = CardPanel(12)
        plansCard.add(plansHeader, BorderLayout.NORTH)
        plansCard.add(scroll(planTable), BorderLayout.CENTER)

        val deleteRow = hBox(8)
        deleteRow.add(secondaryButton(tr("Plan löschen", "Delete plan")) { deleteSelectedPlan() })
        deleteRow.add(mutedLabel(tr("Pläne werden nur lokal gespeichert.", "Plans are stored locally only.")))
        plansCard.add(deleteRow, BorderLayout.SOUTH)

        val detailsCard = CardPanel(12)
        detailsCard.add(detailsCardTitle, BorderLayout.NORTH)
        detailsCard.add(scroll(detailsArea), BorderLayout.CENTER)

        val bottom = JPanel(GridLayout(1, 2, 12, 0)).apply {
            isOpaque = false
            preferredSize = Dimension(0, 230)
        }
        bottom.add(plansCard)
        bottom.add(detailsCard)

        add(topPanel, BorderLayout.NORTH)
        add(bottom, BorderLayout.CENTER)
    }

    fun selectYear(year: Int) {
        selectedYear = year.coerceIn(2000, 2100)
    }

    fun clearSelectionAndRefresh() {
        selectedPlanId = null
        refreshData()
    }

    private fun changeYear(delta: Int) {
        selectedYear = (selectedYear + delta).coerceIn(2000, 2100)
        refreshData()
    }

    fun refreshData() {
        selectedPlanId = selectedPlanId?.takeIf { id -> store.data.plans.any { it.id == id } }
        val data = store.data
        planInfos = data.plans.mapNotNull { plan ->
            val span = store.planSpan(plan) ?: return@mapNotNull null
            val analysis = store.planAnalysis(plan)
            PlanInfo(
                plan = plan,
                span = span,
                analysis = analysis,
                light = analysis?.trafficLight ?: TrafficLight.GREEN,
                hoursLabel = analysis?.let { "${formatPercent(it.utilization)} · ${formatHours(it.totalDemandMinutes)}" } ?: "–",
            )
        }
        yearLabel.text = selectedYear.toString()
        buildQuarters()

        val sortedPlans = data.plans.sortedWith(compareByDescending<DPlan> { it.createdAt }.thenByDescending { it.id })
        rowPlanIds = sortedPlans.map { it.id }
        rowLights = sortedPlans.map { plan -> planInfos.firstOrNull { it.plan.id == plan.id }?.light }
        val rows = sortedPlans.map { plan ->
            val info = planInfos.firstOrNull { it.plan.id == plan.id }
            val span = info?.span
            val spanText = if (span == null) "–" else spanLabel(span)
            val analysis = info?.analysis
            listOf(
                plan.name,
                spanText,
                plan.mode.label(),
                info?.let { "${it.light.emoji()} ${it.light.label()}" } ?: "–",
                if (analysis == null || !analysis.hasTasks) "–" else formatPercent(analysis.utilization),
                "${plan.taskIds.size}",
            )
        }
        updatingSelection = true
        planModel.setRows(rows)
        planTable.clearSelection()
        val selectedRow = rowPlanIds.indexOf(selectedPlanId)
        if (selectedRow >= 0) {
            planTable.setRowSelectionInterval(selectedRow, selectedRow)
            planTable.scrollRectToVisible(planTable.getCellRect(selectedRow, 0, true))
        }
        updatingSelection = false
        plansHeader.text = tr("Gespeicherte Pläne (${data.plans.size})", "Saved plans (${data.plans.size})")
        updateDetails()
    }

    private fun planInfosForYear(year: Int): List<PlanInfo> =
        planInfos.filter { year in it.span.start.year..it.span.end.year }

    private fun weeksOfSpanInYear(info: PlanInfo, year: Int): List<WeekRef> =
        info.span.weeksInYear(year)

    private fun buildQuarters() {
        quartersPanel.removeAll()
        val todayRef = IsoWeeks.weekRef(LocalDate.now())
        for (quarter in 1..4) {
            val span = runCatching { PeriodResolver.quarter(selectedYear, quarter) }.getOrNull()
            val card = CardPanel(10)
            if (span == null) {
                card.add(mutedLabel("–"), BorderLayout.CENTER)
                quartersPanel.add(card)
                continue
            }
            val header = JPanel(BorderLayout()).apply { isOpaque = false }
            header.add(headingLabel("Q$quarter · ${spanLabel(span)}"), BorderLayout.WEST)
            val dates = "${span.startDate.format(DateTimeFormatter.ofPattern("dd.MM.yyyy", uiLocale))} – ${span.endDateInclusive.format(DateTimeFormatter.ofPattern("dd.MM.yyyy", uiLocale))}"
            header.add(mutedLabel(dates), BorderLayout.EAST)
            card.add(header, BorderLayout.NORTH)

            val refs = span.weekRefs().toList()
            val columns = 7
            val rows = (refs.size + columns - 1) / columns
            val grid = JPanel(GridLayout(rows, columns, 5, 5)).apply {
                isOpaque = false
                border = EmptyBorder(8, 0, 0, 0)
            }
            for (ref in refs) {
                val infosInWeek = planInfosForYear(selectedYear)
                    .filter { info -> weeksOfSpanInYear(info, selectedYear).any { it.week == ref.week } }
                    .sortedWith(compareByDescending<PlanInfo> { it.plan.createdAt }.thenByDescending { it.plan.id })
                val isToday = todayRef.year == selectedYear && todayRef.week == ref.week
                val containsSelected = selectedPlanId != null && infosInWeek.any { it.plan.id == selectedPlanId }
                grid.add(
                    weekCell(
                        week = ref.week,
                        infos = infosInWeek,
                        isToday = isToday,
                        selected = containsSelected,
                        onClick = {
                            val newest = infosInWeek.firstOrNull()?.plan?.id
                            if (newest != null) {
                                selectedPlanId = newest
                                refreshData()
                            }
                        },
                    ),
                )
            }
            repeat(rows * columns - refs.size) {
                grid.add(JPanel().apply { isOpaque = false })
            }
            card.add(grid, BorderLayout.CENTER)
            quartersPanel.add(card)
        }
        quartersPanel.revalidate()
        quartersPanel.repaint()
    }

    private fun weekCell(
        week: Int,
        infos: List<PlanInfo>,
        isToday: Boolean,
        selected: Boolean,
        onClick: () -> Unit,
    ): JPanel {
        val newest = infos.firstOrNull()
        val background = newest?.light?.containerColor() ?: SURFACE_VARIANT
        val foreground = newest?.light?.contentColor() ?: TEXT_PRIMARY
        val cell = object : JPanel(BorderLayout()) {
            override fun paintComponent(g: Graphics) {
                val g2 = g.create() as Graphics2D
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g2.color = background
                g2.fillRoundRect(0, 0, width - 1, height - 1, 10, 10)
                g2.dispose()
                super.paintComponent(g)
            }
        }
        cell.isOpaque = false
        cell.border = EmptyBorder(5, 6, 5, 6)
        val topLabel = JLabel("KW $week").apply {
            font = uiFont(11f, true)
            this.foreground = foreground
        }
        cell.add(topLabel, BorderLayout.NORTH)
        if (infos.isNotEmpty()) {
            val text = if (infos.size == 1) {
                tr("1 Plan", "1 plan")
            } else {
                tr("${infos.size} Pläne", "${infos.size} plans")
            }
            val sub = JLabel(text).apply {
                font = uiFont(10f)
                this.foreground = foreground
            }
            cell.add(sub, BorderLayout.SOUTH)
        }
        cell.toolTipText = if (infos.isEmpty()) {
            tr("KW $week · kein Plan", "CW $week · no plan")
        } else {
            buildString {
                append("<html><b>KW $week</b><br>")
                infos.forEach { info ->
                    append(escapeHtml(info.plan.name))
                    append(" — ").append(info.light.label())
                    append(" (").append(formatPercent(info.analysis?.utilization ?: 0.0)).append(")<br>")
                }
                append("</html>")
            }
        }
        if (infos.isNotEmpty()) {
            cell.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            cell.addMouseListener(object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent) {
                    onClick()
                }
            })
        }
        // Border is painted in a wrapper so rounded background stays visible.
        val wrapper = object : JPanel(BorderLayout()) {
            override fun paintComponent(g: Graphics) {
                super.paintComponent(g)
                val g2 = g.create() as Graphics2D
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                when {
                    selected -> {
                        g2.color = PRIMARY
                        g2.stroke = java.awt.BasicStroke(2.4f)
                        g2.drawRoundRect(1, 1, width - 3, height - 3, 10, 10)
                    }

                    isToday -> {
                        g2.color = PRIMARY
                        g2.stroke = java.awt.BasicStroke(1.4f)
                        g2.drawRoundRect(1, 1, width - 3, height - 3, 10, 10)
                    }
                }
                g2.dispose()
            }
        }.apply {
            isOpaque = false
        }
        wrapper.add(cell, BorderLayout.CENTER)
        // Forward clicks from the wrapper area to the cell.
        if (infos.isNotEmpty()) {
            wrapper.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            wrapper.addMouseListener(object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent) {
                    onClick()
                }
            })
        }
        return wrapper
    }

    private fun updateDetails() {
        val plan = selectedPlanId?.let { id -> store.data.plans.firstOrNull { it.id == id } }
        if (plan == null) {
            detailsCardTitle.text = tr("Plandetails", "Plan details")
            detailsArea.text = tr(
                "Wähle einen Plan aus der Liste oder klicke auf eine KW-Zelle, um Details zu sehen.\n\n" +
                    "Plane neue Zeiträume im Reiter „Planen“. Gespeicherte Pläne färben die KW-Zellen nach Ampel: grün = realistisch, gelb = machbar, aber knapp, rot = überlastet.",
                "Select a plan from the list or click a CW cell to see details.\n\n" +
                    "Plan new periods in the “Plan” tab. Saved plans color the CW cells by rating: green = realistic, yellow = feasible but tight, red = overloaded.",
            )
            return
        }
        detailsCardTitle.text = tr("Plandetails · ${plan.name}", "Plan details · ${plan.name}")
        val info = planInfos.firstOrNull { it.plan.id == plan.id }
        detailsArea.text = analysisSummaryText(plan, info?.span, info?.analysis)
        detailsArea.caretPosition = 0
    }

    private fun deleteSelectedPlan() {
        val id = selectedPlanId
        if (id == null) {
            infoDialog(this, tr("Bitte zuerst einen Plan in der Liste auswählen.", "Please select a plan in the list first."))
            return
        }
        val plan = store.data.plans.firstOrNull { it.id == id } ?: return
        if (!confirmDialog(this, tr("Plan „${plan.name}“ wirklich löschen?", "Really delete plan “${plan.name}”?"), tr("Plan löschen", "Delete plan"))) return
        store.deletePlan(id)
    }
}

private fun spanLabel(span: WeekSpan): String =
    if (span.start.year == span.end.year) {
        if (span.start.week == span.end.week) "KW ${span.start.week}/${span.start.year}"
        else "KW ${span.start.week}–${span.end.week}/${span.start.year}"
    } else {
        "KW ${span.start.week}/${span.start.year} – KW ${span.end.week}/${span.end.year}"
    }

private fun escapeHtml(value: String): String = value
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")

private fun analysisSummaryText(plan: DPlan, span: WeekSpan?, analysis: PlanningAnalysis?): String {
    val builder = StringBuilder()
    builder.appendLine(plan.name)
    if (span != null) builder.appendLine(tr("Zeitraum: ${spanLabel(span)} (${span.weeks} Wochen)", "Period: ${spanLabel(span)} (${span.weeks} weeks)"))
    builder.appendLine(tr("Modus: ${plan.mode.label()}", "Mode: ${plan.mode.label()}"))
    builder.appendLine(tr("Erstellt: ${formatDateTime(plan.createdAt)}", "Created: ${formatDateTime(plan.createdAt)}"))
    builder.appendLine(tr("Aufgaben im Plan: ${plan.taskIds.size}", "Tasks in plan: ${plan.taskIds.size}"))
    if (analysis == null) {
        builder.appendLine(tr("Analyse nicht verfügbar.", "Analysis not available."))
        return builder.toString()
    }
    val light = analysis.trafficLight
    builder.appendLine()
    builder.appendLine(tr("Bewertung: ${light.emoji()} ${light.label()} (${light.shortHint()})", "Rating: ${light.emoji()} ${light.label()} (${light.shortHint()})"))
    builder.appendLine(
        tr(
            "Auslastung gesamt: ${formatPercent(analysis.utilization)} · Bedarf ${formatHours(analysis.totalDemandMinutes)} von Kapazität ${formatHours(analysis.totalCapacityMinutes)}",
            "Overall utilization: ${formatPercent(analysis.utilization)} · demand ${formatHours(analysis.totalDemandMinutes)} of capacity ${formatHours(analysis.totalCapacityMinutes)}",
        ),
    )
    val usedLoads = analysis.categoryLoads.filter { it.taskCount > 0 || it.demandMinutes > 0 }
    if (usedLoads.isNotEmpty()) {
        builder.appendLine()
        builder.appendLine(tr("Kategorien:", "Categories:"))
        usedLoads.forEach { load ->
            val deficit = if (load.deficitMinutes > 0) tr(" · +${formatHours(load.deficitMinutes)} nötig", " · +${formatHours(load.deficitMinutes)} needed") else ""
            builder.appendLine(
                "  ${load.category.icon} ${load.category.name}: ${formatPercent(load.utilization)} · " +
                    "${formatHours(load.demandMinutes)} / ${formatHours(load.capacityMinutes)}$deficit",
            )
        }
    }
    if (analysis.warnings.isNotEmpty()) {
        builder.appendLine()
        builder.appendLine(tr("Hinweise:", "Notes:"))
        analysis.warnings.forEach { warning ->
            builder.appendLine("  • ${warning.text()}")
        }
    }
    val suggestion = analysis.suggestion
    if (light == TrafficLight.RED && suggestion != null) {
        builder.appendLine()
        builder.appendLine(tr("Vorschlag bei Überlast:", "Suggestion for overload:"))
        builder.appendLine(tr("  • Zusätzliche Zeit: +${formatHours(suggestion.extraMinutes)}", "  • Extra time: +${formatHours(suggestion.extraMinutes)}"))
        suggestion.extensionWeeks?.let {
            builder.appendLine(tr("  • Verlängern um: $it Wochen", "  • Extend by: $it weeks"))
        }
        if (suggestion.tasksToMove.isNotEmpty()) {
            builder.appendLine(
                tr(
                    "  • Aufgaben verschieben: ${suggestion.tasksToMove.joinToString(", ") { it.task.name }}",
                    "  • Move tasks: ${suggestion.tasksToMove.joinToString(", ") { it.task.name }}",
                ),
            )
        }
        if (suggestion.splitCandidates.isNotEmpty()) {
            builder.appendLine(
                tr(
                    "  • Aufgaben teilen: ${suggestion.splitCandidates.joinToString(", ") { it.task.name }}",
                    "  • Split tasks: ${suggestion.splitCandidates.joinToString(", ") { it.task.name }}",
                ),
            )
        }
        if (suggestion.overloadedCategories.isNotEmpty()) {
            builder.appendLine(
                tr(
                    "  • Überlastete Kategorien: ${suggestion.overloadedCategories.joinToString(", ") { it.category.name }}",
                    "  • Overloaded categories: ${suggestion.overloadedCategories.joinToString(", ") { it.category.name }}",
                ),
            )
        }
    }
    return builder.toString().trimEnd()
}

// ---------------------------------------------------------------------------------------------
// Planning mode A/B
// ---------------------------------------------------------------------------------------------

private enum class PeriodKind { QUARTER, MONTH, CUSTOM }

private fun periodKindLabel(kind: PeriodKind): String = when (kind) {
    PeriodKind.QUARTER -> tr("Quartal", "Quarter")
    PeriodKind.MONTH -> tr("Monat", "Month")
    PeriodKind.CUSTOM -> tr("KW-Spanne", "CW range")
}

private class PlanenView(
    private val store: DesktopStore,
    private val onPlanSaved: (Int) -> Unit,
) : JPanel(BorderLayout()) {

    private var mode = PlanMode.PERIOD
    private val selectedTaskIds = mutableSetOf<Long>()
    private val tasksPanel = vBox()
    private val tasksTitle = headingLabel("")
    private val resultPanel = vBox()
    private val modeButtons = linkedMapOf<PlanMode, javax.swing.JButton>()
    private val modeCards = CardLayout()
    private val modePanel = JPanel(modeCards)

    // Mode A controls
    private val periodCombo = labeledCombo(PeriodKind.entries) { periodKindLabel(it) }.apply { selectedItem = PeriodKind.QUARTER }
    private val yearSpinner = intSpinner(2000, 2100, LocalDate.now().year)
    private val quarterCombo = labeledCombo(listOf(1, 2, 3, 4)) { "Q$it" }
    private val monthCombo = labeledCombo(Month.entries) { month ->
        val name = month.getDisplayName(TextStyle.FULL, uiLocale)
        name.replaceFirstChar { if (it.isLowerCase()) it.titlecase(uiLocale) else it.toString() }
    }
    private val startWeekSpinner = intSpinner(1, 53, IsoWeeks.weekRef(LocalDate.now()).week)
    private val endWeekSpinner = intSpinner(1, 53, minOf(53, IsoWeeks.weekRef(LocalDate.now()).week + 3))
    private val periodCards = CardLayout()
    private val periodPanel = JPanel(periodCards)

    // Mode B controls
    private val startYearSpinner = intSpinner(2000, 2100, IsoWeeks.weekRef(LocalDate.now()).year)
    private val startKwSpinner = intSpinner(1, 53, IsoWeeks.weekRef(LocalDate.now()).week)

    private var lastAnalysis: PlanningAnalysis? = null
    private var lastSpan: WeekSpan? = null
    private var lastMode: PlanMode = PlanMode.PERIOD
    private var lastTaskIds: List<Long> = emptyList()

    init {
        isOpaque = false
        val content = vBox()

        // Task selection card
        val tasksCard = CardPanel(14)
        val tasksHeader = JPanel(BorderLayout()).apply { isOpaque = false }
        tasksHeader.add(tasksTitle, BorderLayout.WEST)
        val selectButtons = hBox(6)
        selectButtons.add(secondaryButton(tr("Alle auswählen", "Select all")) {
            selectedTaskIds.clear()
            selectedTaskIds.addAll(openTasks().map { it.id })
            rebuildTaskList()
        })
        selectButtons.add(secondaryButton(tr("Keine auswählen", "Select none")) {
            selectedTaskIds.clear()
            rebuildTaskList()
        })
        tasksHeader.add(selectButtons, BorderLayout.EAST)
        tasksCard.add(tasksHeader, BorderLayout.NORTH)
        val tasksScroll = scroll(tasksPanel)
        tasksScroll.preferredSize = Dimension(600, 150)
        tasksScroll.border = EmptyBorder(8, 0, 0, 0)
        tasksCard.add(tasksScroll, BorderLayout.CENTER)
        content.add(tasksCard)
        content.add(Box.createVerticalStrut(12))

        // Mode card
        val modeCard = CardPanel(14)
        val modeInner = vBox()
        modeInner.add(headingLabel(tr("Planen", "Plan")))
        modeInner.add(Box.createVerticalStrut(8))
        val modeRow = hBox(8)
        PlanMode.entries.forEach { entry ->
            val button = secondaryButton(
                if (entry == PlanMode.PERIOD) {
                    tr("Modus A: Zeitraum vorgeben → Realismus-Check", "Mode A: specify period → realism check")
                } else {
                    tr("Modus B: Aufgaben vorgeben → Zeitraum berechnen", "Mode B: specify tasks → calculate period")
                },
            ) {
                mode = entry
                modeCards.show(modePanel, entry.name)
                updateModeButtons()
            }
            modeButtons[entry] = button
            modeRow.add(button)
        }
        modeInner.add(modeRow)
        modeInner.add(Box.createVerticalStrut(10))

        periodCombo.addActionListener {
            val kind = periodCombo.selectedItem as PeriodKind
            periodCards.show(periodPanel, kind.name)
        }

        val periodOptions = JPanel(periodCards).apply { isOpaque = false }
        periodOptions.add(
            hBox(8, bodyLabel(tr("Quartal", "Quarter")), quarterCombo).apply { isOpaque = false },
            PeriodKind.QUARTER.name,
        )
        periodOptions.add(
            hBox(8, bodyLabel(tr("Monat", "Month")), monthCombo).apply { isOpaque = false },
            PeriodKind.MONTH.name,
        )
        periodOptions.add(
            hBox(8, bodyLabel(tr("von KW", "from CW")), startWeekSpinner, bodyLabel(tr("bis KW", "to CW")), endWeekSpinner),
            PeriodKind.CUSTOM.name,
        )
        periodCards.show(periodOptions, PeriodKind.QUARTER.name)

        val modeAContent = vBox()
        modeAContent.add(
            hBox(
                8,
                bodyLabel(tr("Zeitraum", "Period")),
                periodCombo,
                bodyLabel(tr("Jahr", "Year")),
                yearSpinner,
            ),
        )
        modeAContent.add(Box.createVerticalStrut(6))
        modeAContent.add(periodOptions)
        modeAContent.add(Box.createVerticalStrut(10))
        modeAContent.add(
            hBox(
                10,
                primaryButton(tr("Realismus-Check starten", "Run realism check")) { runModeA() },
                mutedLabel(tr("Prüft alle gewählten Aufgaben im Zeitraum gegen die Wochenstunden ihrer Kategorien.", "Checks all selected tasks in the period against their categories' weekly hours.")),
            ),
        )
        modePanel.add(modeAContent, PlanMode.PERIOD.name)

        val modeBContent = vBox()
        modeBContent.add(
            hBox(
                8,
                bodyLabel(tr("Startjahr", "Start year")),
                startYearSpinner,
                bodyLabel(tr("Start-KW", "Start CW")),
                startKwSpinner,
                primaryButton(tr("Frühesten Zeitraum berechnen", "Calculate earliest period")) { runModeB() },
            ),
        )
        modeBContent.add(Box.createVerticalStrut(8))
        modeBContent.add(
            mutedLabel(
                tr(
                    "Sucht ab der Start-KW bis zu 53 Wochen nach dem ersten Zeitraum, in dem keine Kategorie über 100 % ausgelastet ist.",
                    "Searches up to 53 weeks from the start CW for the first period in which no category exceeds 100% utilization.",
                ),
            ),
        )
        modePanel.add(modeBContent, PlanMode.EARLIEST.name)
        modePanel.isOpaque = false
        modeInner.add(modePanel)
        modeCard.add(modeInner, BorderLayout.NORTH)
        content.add(modeCard)
        content.add(Box.createVerticalStrut(12))

        // Result card
        val resultCard = CardPanel(14)
        resultCard.add(headingLabel(tr("Ergebnis", "Result")), BorderLayout.NORTH)
        resultPanel.border = EmptyBorder(8, 0, 0, 0)
        resultCard.add(resultPanel, BorderLayout.CENTER)
        content.add(resultCard)
        content.add(Box.createVerticalStrut(16))

        val wrapper = JPanel(BorderLayout()).apply {
            background = BG_COLOR
            add(content, BorderLayout.NORTH)
        }
        background = BG_COLOR
        add(scroll(wrapper), BorderLayout.CENTER)

        updateModeButtons()
        renderHint()
    }

    private fun openTasks(): List<DTask> = store.data.tasks
        .filter { PlanningEngine.isOpenForPlanning(it.toSpec()) }
        .sortedWith(
            compareBy<DTask> { it.recurrence == RecurrenceType.ONCE && it.isCompleted }
                .thenByDescending { it.priority.ordinal }
                .thenBy { it.name.lowercase() },
        )

    private fun updateModeButtons() {
        modeButtons.forEach { (entry, button) ->
            val selected = entry == mode
            button.background = if (selected) PRIMARY else null
            button.foreground = if (selected) Color.WHITE else (javax.swing.UIManager.getColor("Button.foreground") ?: TEXT_PRIMARY)
            button.isOpaque = selected
            button.putClientProperty("JButton.buttonType", if (selected) "roundRect" else "outlined")
        }
    }

    fun refreshData() {
        // Only refresh the task selection; keep the last result visible across unrelated store changes.
        rebuildTaskList()
    }

    private fun rebuildTaskList() {
        val tasks = openTasks()
        val validIds = tasks.map { it.id }.toSet()
        selectedTaskIds.retainAll(validIds)
        tasksTitle.text = tr("Aufgaben auswählen (${selectedTaskIds.size} von ${tasks.size})", "Select tasks (${selectedTaskIds.size} of ${tasks.size})")
        tasksPanel.removeAll()
        if (tasks.isEmpty()) {
            tasksPanel.add(mutedLabel(tr("Keine offenen Aufgaben vorhanden. Lege zuerst im Tab „Aufgaben“ eine Aufgabe an.", "No open tasks available. Create a task in the “Tasks” tab first.")))
            tasksPanel.add(Box.createVerticalStrut(4))
        } else {
            val categories = store.data.categories.associateBy { it.id }
            tasks.forEach { task ->
                val category = categories[task.categoryId]
                val text = buildString {
                    append(task.name)
                    append("  ·  ")
                    append(category?.icon ?: "").append(' ').append(category?.name ?: "")
                    append(" · ").append(tr("${task.estimatedMinutes} Min", "${task.estimatedMinutes} min"))
                    if (task.recurrence != RecurrenceType.ONCE) {
                        append(" · ").append(recurrenceText(task.recurrence, task.recurrenceNWeeks))
                    }
                    if (task.allowedWeeks.isNotEmpty()) {
                        append(" · ").append(tr("nur KW ${task.allowedWeeks.joinToString(", ")}", "only CW ${task.allowedWeeks.joinToString(", ")}"))
                    }
                }
                val box = checkBox(text, task.id in selectedTaskIds)
                box.border = EmptyBorder(3, 4, 3, 4)
                box.addActionListener {
                    if (box.isSelected) selectedTaskIds += task.id else selectedTaskIds -= task.id
                    tasksTitle.text = tr(
                        "Aufgaben auswählen (${selectedTaskIds.size} von ${tasks.size})",
                        "Select tasks (${selectedTaskIds.size} of ${tasks.size})",
                    )
                }
                tasksPanel.add(box)
            }
        }
        tasksPanel.revalidate()
        tasksPanel.repaint()
    }

    private fun categorySpecs(): List<CategorySpec> = store.data.categories.map { it.toSpec() }

    private fun runModeA() {
        val chosenTasks = openTasks().filter { it.id in selectedTaskIds }
        val specs = chosenTasks.map { it.toSpec() }
        if (specs.isEmpty()) {
            infoDialog(this, tr("Bitte mindestens eine offene Aufgabe auswählen.", "Please select at least one open task."))
            return
        }
        val year = spinnerIntValue(yearSpinner)
        val kind = periodCombo.selectedItem as PeriodKind
        val span = try {
            when (kind) {
                PeriodKind.QUARTER -> PeriodResolver.quarter(year, quarterCombo.selectedIndex + 1)
                PeriodKind.MONTH -> PeriodResolver.month(year, monthCombo.selectedIndex + 1)
                PeriodKind.CUSTOM -> {
                    val start = spinnerIntValue(startWeekSpinner)
                    val end = spinnerIntValue(endWeekSpinner)
                    val weeksInYear = IsoWeeks.weeksInYear(year)
                    if (start > end) throw IllegalArgumentException(tr("Start-KW muss vor oder gleich End-KW sein.", "Start CW must be before or equal to end CW."))
                    if (start > weeksInYear || end > weeksInYear) {
                        throw IllegalArgumentException(tr("Das Jahr $year hat nur $weeksInYear Wochen.", "The year $year has only $weeksInYear weeks."))
                    }
                    PeriodResolver.custom(year, start, end)
                }
            }
        } catch (e: Exception) {
            errorDialog(this, e.message ?: tr("Ungültiger Zeitraum.", "Invalid period."))
            return
        }
        val analysis = PlanningEngine.analyzePeriod(specs, categorySpecs(), span)
        lastAnalysis = analysis
        lastSpan = span
        lastMode = PlanMode.PERIOD
        lastTaskIds = chosenTasks.map { it.id }
        renderAnalysis(analysis, span)
    }

    private fun runModeB() {
        val chosenTasks = openTasks().filter { it.id in selectedTaskIds }
        val specs = chosenTasks.map { it.toSpec() }
        if (specs.isEmpty()) {
            infoDialog(this, tr("Bitte mindestens eine offene Aufgabe auswählen.", "Please select at least one open task."))
            return
        }
        val year = spinnerIntValue(startYearSpinner)
        val kw = spinnerIntValue(startKwSpinner)
        val weeksInYear = IsoWeeks.weeksInYear(year)
        if (kw > weeksInYear) {
            errorDialog(this, tr("Das Jahr $year hat nur $weeksInYear Wochen.", "The year $year has only $weeksInYear weeks."))
            return
        }
        val start = WeekRef(year, kw)
        val outcome = PlanningEngine.calculateEarliestPeriod(
            specs,
            categorySpecs(),
            start,
            PlanningEngine.DEFAULT_MAX_HORIZON_WEEKS,
        )
        val span = outcome.span
        val analysis = outcome.analysis
        if (outcome.found && span != null && analysis != null) {
            lastAnalysis = analysis
            lastSpan = span
            lastMode = PlanMode.EARLIEST
            lastTaskIds = chosenTasks.map { it.id }
            renderAnalysis(analysis, span)
        } else {
            lastAnalysis = null
            lastSpan = null
            lastTaskIds = emptyList()
            renderInfeasible(outcome)
        }
    }

    private fun renderHint(message: String? = null) {
        resultPanel.removeAll()
        resultPanel.add(
            mutedLabel(
                message ?: tr(
                    "Wähle Aufgaben aus und starte den Realismus-Check (Modus A) oder die Zeitraumberechnung (Modus B). Ergebnisse bleiben lokal und können als Plan im Jahresplaner gespeichert werden.",
                    "Select tasks and run the realism check (Mode A) or the period calculation (Mode B). Results stay local and can be saved as a plan in the year planner.",
                ),
            ),
        )
        resultPanel.revalidate()
        resultPanel.repaint()
    }

    private fun renderInfeasible(outcome: EarliestPeriodOutcome) {
        resultPanel.removeAll()
        val header = hBox(8, badge(tr("Kein realistischer Zeitraum gefunden", "No realistic period found"), RED_BG, RED_FG))
        resultPanel.add(header)
        resultPanel.add(Box.createVerticalStrut(6))
        resultPanel.add(
            bodyLabel(
                tr(
                    "Ab KW ${outcome.start.week}/${outcome.start.year}, Suche über ${outcome.maxWeeks} Wochen: ${outcome.reason?.text().orEmpty()}",
                    "From CW ${outcome.start.week}/${outcome.start.year}, searching ${outcome.maxWeeks} weeks: ${outcome.reason?.text().orEmpty()}",
                ),
            ),
        )
        val last = outcome.analysis
        if (last != null) {
            resultPanel.add(Box.createVerticalStrut(6))
            resultPanel.add(
                mutedLabel(
                    tr(
                        "Zuletzt geprüfte Spanne: ${spanLabel(last.span)} · Auslastung ${formatPercent(last.utilization)} · Bedarf ${formatHours(last.totalDemandMinutes)} von ${formatHours(last.totalCapacityMinutes)}",
                        "Last checked period: ${spanLabel(last.span)} · utilization ${formatPercent(last.utilization)} · demand ${formatHours(last.totalDemandMinutes)} of ${formatHours(last.totalCapacityMinutes)}",
                    ),
                ),
            )
        }
        resultPanel.revalidate()
        resultPanel.repaint()
    }

    private fun renderAnalysis(analysis: PlanningAnalysis, span: WeekSpan) {
        resultPanel.removeAll()
        val light = analysis.trafficLight
        val header = hBox(8)
        header.add(badge("${light.emoji()} ${light.label()}", light.containerColor(), light.contentColor()))
        header.add(bodyLabel(spanLabel(span) + " · " + tr("${span.weeks} Wochen", "${span.weeks} weeks")))
        resultPanel.add(header)
        resultPanel.add(Box.createVerticalStrut(8))
        resultPanel.add(
            headingLabel(
                tr(
                    "Auslastung gesamt: ${formatPercent(analysis.utilization)} (${formatHours(analysis.totalDemandMinutes)} von ${formatHours(analysis.totalCapacityMinutes)})",
                    "Overall utilization: ${formatPercent(analysis.utilization)} (${formatHours(analysis.totalDemandMinutes)} of ${formatHours(analysis.totalCapacityMinutes)})",
                ),
            ),
        )
        resultPanel.add(Box.createVerticalStrut(6))
        resultPanel.add(LoadBar(analysis.utilization, light).also { it.preferredSize = Dimension(560, 14); it.maximumSize = Dimension(2000, 14) })
        resultPanel.add(Box.createVerticalStrut(4))
        resultPanel.add(mutedLabel(tr("Ampel: ${light.label()} · ${light.shortHint()}", "Rating: ${light.label()} · ${light.shortHint()}")))

        val usedLoads = analysis.categoryLoads.filter { it.taskCount > 0 || it.demandMinutes > 0 }
        if (usedLoads.isNotEmpty()) {
            resultPanel.add(Box.createVerticalStrut(12))
            resultPanel.add(headingLabel(tr("Kategorien", "Categories")))
            resultPanel.add(Box.createVerticalStrut(4))
            usedLoads.forEach { load ->
                val row = JPanel(BorderLayout(10, 0)).apply { isOpaque = false }
                val deficit = if (load.deficitMinutes > 0) tr(" · +${formatHours(load.deficitMinutes)} nötig", " · +${formatHours(load.deficitMinutes)} needed") else ""
                row.add(
                    bodyLabel(
                        "${load.category.icon} ${load.category.name} — ${formatPercent(load.utilization)} · " +
                            tr("${formatHours(load.demandMinutes)} von ${formatHours(load.capacityMinutes)}$deficit", "${formatHours(load.demandMinutes)} of ${formatHours(load.capacityMinutes)}$deficit"),
                    ),
                    BorderLayout.WEST,
                )
                val bar = LoadBar(load.utilization, load.trafficLight).apply {
                    preferredSize = Dimension(180, 12)
                }
                val barHolder = JPanel(BorderLayout()).apply {
                    isOpaque = false
                    border = EmptyBorder(4, 0, 4, 0)
                    preferredSize = Dimension(220, 20)
                    add(bar, BorderLayout.CENTER)
                }
                row.add(barHolder, BorderLayout.EAST)
                resultPanel.add(row)
            }
        }

        if (usedLoads.isNotEmpty()) {
            resultPanel.add(Box.createVerticalStrut(12))
            resultPanel.add(headingLabel(tr("Aufgaben im Zeitraum", "Tasks in the period")))
            resultPanel.add(Box.createVerticalStrut(4))
            analysis.taskDemands.forEach { demand ->
                val occurrenceText = if (demand.task.recurrence == RecurrenceType.ONCE) {
                    tr("1×", "1×")
                } else {
                    tr("${demand.occurrences}×", "${demand.occurrences}×")
                }
                val rowText = "• ${demand.task.name} — $occurrenceText · ${formatHours(demand.minutes)}"
                resultPanel.add(bodyLabel(rowText))
            }
        }

        if (analysis.warnings.isNotEmpty()) {
            resultPanel.add(Box.createVerticalStrut(12))
            resultPanel.add(headingLabel(tr("Hinweise", "Notes")))
            resultPanel.add(Box.createVerticalStrut(4))
            analysis.warnings.forEach { warning ->
                resultPanel.add(mutedLabel("• ${warning.text()}"))
            }
        }

        val suggestion = analysis.suggestion
        if (light == TrafficLight.RED && suggestion != null) {
            resultPanel.add(Box.createVerticalStrut(12))
            resultPanel.add(headingLabel(tr("Vorschlag bei Überlast", "Suggestion for overload")))
            resultPanel.add(Box.createVerticalStrut(6))
            val suggestionText = buildString {
                appendLine(tr("Zusätzliche Zeit: +${formatHours(suggestion.extraMinutes)}", "Extra time: +${formatHours(suggestion.extraMinutes)}"))
                suggestion.extensionWeeks?.let {
                    appendLine(tr("Verlängern um: $it Wochen", "Extend by: $it weeks"))
                }
                if (suggestion.tasksToMove.isNotEmpty()) {
                    appendLine(tr("Aufgaben verschieben: ${suggestion.tasksToMove.joinToString(", ") { it.task.name }}", "Move tasks: ${suggestion.tasksToMove.joinToString(", ") { it.task.name }}"))
                }
                if (suggestion.splitCandidates.isNotEmpty()) {
                    appendLine(tr("Aufgaben teilen: ${suggestion.splitCandidates.joinToString(", ") { it.task.name }}", "Split tasks: ${suggestion.splitCandidates.joinToString(", ") { it.task.name }}"))
                }
                if (suggestion.overloadedCategories.isNotEmpty()) {
                    appendLine(tr("Überlastete Kategorien: ${suggestion.overloadedCategories.joinToString(", ") { it.category.name }}", "Overloaded categories: ${suggestion.overloadedCategories.joinToString(", ") { it.category.name }}"))
                }
            }.trimEnd()
            val suggestionArea = JTextArea(suggestionText).apply {
                isEditable = false
                lineWrap = true
                wrapStyleWord = true
                font = uiFont(13f)
                background = RED_BG
                foreground = RED_FG
                border = EmptyBorder(8, 10, 8, 10)
            }
            resultPanel.add(suggestionArea)
        }

        resultPanel.add(Box.createVerticalStrut(14))
        val saveRow = hBox(10)
        saveRow.add(primaryButton(tr("Plan speichern", "Save plan")) { saveCurrentPlan() })
        saveRow.add(mutedLabel(tr("Speichert die Aufgaben aus dem Ergebnis und den Zeitraum im Jahresplaner.", "Stores the tasks from the result and the period in the year planner.")))
        resultPanel.add(saveRow)
        resultPanel.revalidate()
        resultPanel.repaint()
    }

    private fun saveCurrentPlan() {
        val span = lastSpan
        val analysis = lastAnalysis
        if (span == null || analysis == null || lastTaskIds.isEmpty()) {
            renderHint(tr("Bitte zuerst einen Realismus-Check oder eine Zeitraumberechnung ausführen.", "Please run a realism check or period calculation first."))
            return
        }
        val weeks = if (span.start.week == span.end.week) {
            "KW ${span.start.week}"
        } else {
            "KW ${span.start.week}–${span.end.week}"
        }
        val defaultName = if (lastMode == PlanMode.EARLIEST) {
            tr("Berechnet ab $weeks", "Calculated from $weeks")
        } else {
            tr("Plan $weeks", "Plan $weeks")
        }
        val input = JOptionPane.showInputDialog(this, tr("Name des Plans:", "Plan name:"), defaultName) as? String ?: return
        val id = store.savePlan(input, lastMode, span, lastTaskIds)
        if (id == null) {
            errorDialog(this, tr("Plan konnte nicht gespeichert werden (keine gültigen Aufgaben).", "Plan could not be saved (no valid tasks)."))
        } else {
            onPlanSaved(span.start.year)
        }
    }
}

/** Horizontal utilization bar; fills up to 100 %, overflow stays full in the traffic-light color. */
private class LoadBar(private val ratio: Double, private val light: TrafficLight) : JComponent() {
    init {
        preferredSize = Dimension(220, 12)
        minimumSize = Dimension(60, 12)
    }

    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val w = width
        val h = height
        g2.color = SURFACE_VARIANT
        g2.fillRoundRect(0, 0, w, h, h, h)
        val fraction = when {
            ratio.isNaN() -> 0.0
            ratio.isInfinite() -> 1.0
            else -> ratio.coerceIn(0.0, 1.0)
        }
        val fillWidth = (w * fraction).toInt().coerceAtLeast(if (fraction > 0.0) h.coerceAtMost(w) else 0)
        if (fillWidth > 0) {
            g2.color = light.accentColor()
            g2.fillRoundRect(0, 0, fillWidth, h, h, h)
        }
        g2.dispose()
    }
}
