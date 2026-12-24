package de.zeitplaner.desktop.ui

import de.zeitplaner.app.domain.diabetes.DiabetesSettings
import de.zeitplaner.app.domain.diabetes.GlucoseAlarmDecision
import de.zeitplaner.app.domain.diabetes.GlucoseCalculator
import de.zeitplaner.app.domain.diabetes.GlucosePoint
import de.zeitplaner.app.domain.diabetes.GlucoseStatus
import de.zeitplaner.app.domain.diabetes.GlucoseTrendInfo
import de.zeitplaner.app.domain.diabetes.GlucoseUnit
import de.zeitplaner.desktop.data.AddReadingOutcome
import de.zeitplaner.desktop.data.DesktopStore
import de.zeitplaner.desktop.model.DReading
import de.zeitplaner.desktop.model.toDomain
import java.awt.BasicStroke
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GridLayout
import java.awt.RenderingHints
import java.awt.Window
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.JComboBox
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JProgressBar
import javax.swing.JSpinner
import javax.swing.JTable
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.SwingConstants
import javax.swing.SwingUtilities
import javax.swing.border.EmptyBorder
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** Diabetes diary: manual entry, CSV import/export, 24 h curve, statistics and alarm evaluation. */
class DiabetesPanel(
    private val store: DesktopStore,
    private val onAlarmDecision: (GlucoseAlarmDecision) -> Unit,
) : JPanel(BorderLayout()) {

    private var selectedRangeDays = 7
    private val wrapper = vBox()
    private val unitLabel = bodyLabel("mg/dL")
    private val valueField = textField(8)
    private val noteField = textField(22)
    private val latestValueLabel = JLabel("–").apply { font = uiFont(32f, true) }
    private val latestStatusLabel = JLabel("").apply { font = uiFont(12f, true) }
    private val latestTrendLabel = bodyLabel("")
    private val latestDetailsLabel = mutedLabel("")
    private val latestSourceLabel = mutedLabel("")
    private val chartPanel = GlucoseChartPanel()
    private val statsPanel = vBox()
    private val rangeButtons = linkedMapOf<Int, javax.swing.JButton>()
    private val readingsTitle = headingLabel("")
    private val columns = listOf(
        tr("Zeitpunkt", "Time"),
        tr("Wert", "Value"),
        tr("Status", "Status"),
        tr("Quelle", "Source"),
        tr("Notiz", "Note"),
    )
    private val readingsModel = SimpleTableModel(columns)
    private val readingsTable = JTable(readingsModel)
    private var rowReadingIds: List<Long> = emptyList()
    private var rowStatusColors: List<Color?> = emptyList()
    private val unitNote = mutedLabel("")

    init {
        background = BG_COLOR
        val page = pagePanel(
            tr("Diabetes & Glukose", "Diabetes & glucose"),
            tr("Lokales Glukose-Tagebuch mit manueller Eingabe, CSV-Import/-Export, Auswertung und Schwellenwert-Alarmen.", "Local glucose diary with manual entry, CSV import/export, evaluation, and threshold alarms."),
        )
        wrapper.border = EmptyBorder(0, 0, 16, 0)

        // Safety note
        val safety = JTextArea(
            tr(
                "Sicherheit: ZeitPlaner ist kein Medizinprodukt und kein zugelassenes CGM-Alarmsystem. Es gibt keine Dosierungsempfehlung. " +
                    "Alarme hängen von verfügbaren Daten ab und können verspätet oder gar nicht auslösen. Die Windows-Version hat keine Health-Connect-Anbindung; " +
                    "Werte kommen per Handeingabe oder CSV-Import (z. B. Export aus deiner Sensor-App). Alarme werden nur angezeigt, solange ZeitPlaner läuft.",
                "Safety: ZeitPlaner is not a medical device and not an approved CGM alarm system. It gives no dosing recommendations. " +
                    "Alarms depend on available data and may be delayed or may not fire at all. The Windows version has no Health Connect integration; " +
                    "readings come from manual entry or CSV import (for example an export from your sensor app). Alarms are shown only while ZeitPlaner is running.",
            ),
        ).apply {
            isEditable = false
            lineWrap = true
            wrapStyleWord = true
            font = uiFont(12.5f)
            background = YELLOW_BG
            foreground = YELLOW_FG
            border = EmptyBorder(9, 12, 9, 12)
        }
        wrapper.add(safety)
        wrapper.add(Box.createVerticalStrut(12))

        // Latest value and entry card
        val topCard = CardPanel(14)
        val topGrid = JPanel(GridLayout(1, 2, 18, 0)).apply { isOpaque = false }

        val latestBox = vBox()
        latestBox.add(mutedLabel(tr("Letzter Wert", "Latest value")))
        val latestRow = hBox(10, latestValueLabel, latestStatusLabel)
        latestBox.add(latestRow)
        latestBox.add(Box.createVerticalStrut(2))
        latestBox.add(latestTrendLabel)
        latestBox.add(Box.createVerticalStrut(2))
        latestBox.add(latestDetailsLabel)
        latestBox.add(Box.createVerticalStrut(2))
        latestBox.add(latestSourceLabel)
        topGrid.add(latestBox)

        val entryBox = vBox()
        entryBox.add(headingLabel(tr("Neuer Wert", "New reading")))
        entryBox.add(Box.createVerticalStrut(8))
        valueField.toolTipText = tr("Wert in der gewählten Einheit, z. B. 120 oder 6,7", "Value in the selected unit, e.g. 120 or 6.7")
        val inputRow = hBox(8, bodyLabel(tr("Wert", "Value")), valueField, unitLabel)
        entryBox.add(inputRow)
        entryBox.add(Box.createVerticalStrut(6))
        entryBox.add(hBox(8, bodyLabel(tr("Notiz", "Note")), noteField))
        entryBox.add(Box.createVerticalStrut(8))
        entryBox.add(
            hBox(
                10,
                primaryButton(tr("Eintragen", "Add reading")) { addReading() },
                mutedLabel(tr("Der Zeitpunkt ist jetzt.", "The timestamp is now.")),
            ),
        )
        entryBox.add(Box.createVerticalStrut(4))
        unitNote.font = uiFont(11.5f)
        entryBox.add(unitNote)
        topGrid.add(entryBox)
        topCard.add(topGrid, BorderLayout.CENTER)
        wrapper.add(topCard)
        wrapper.add(Box.createVerticalStrut(10))

        // Toolbar
        val toolbar = hBox(8)
        toolbar.add(secondaryButton(tr("CSV importieren…", "Import CSV…")) { importCsv() })
        toolbar.add(secondaryButton(tr("CSV exportieren…", "Export CSV…")) { exportCsv() })
        toolbar.add(secondaryButton(tr("Einstellungen…", "Settings…")) {
            GlucoseSettingsDialog(SwingUtilities.getWindowAncestor(this), store).apply {
                afterSave = { decision -> onAlarmDecision(decision) }
            }.showDialog()
        })
        toolbar.add(Box.createHorizontalStrut(8))
        toolbar.add(dangerButton(tr("Alle Werte löschen", "Delete all readings")) { deleteAll() })
        wrapper.add(toolbar)
        wrapper.add(Box.createVerticalStrut(12))

        // Chart card
        val chartCard = CardPanel(14)
        chartCard.add(headingLabel(tr("24-Stunden-Verlauf", "24-hour curve")), BorderLayout.NORTH)
        chartPanel.preferredSize = Dimension(600, 220)
        chartPanel.border = EmptyBorder(8, 0, 0, 0)
        chartCard.add(chartPanel, BorderLayout.CENTER)
        wrapper.add(chartCard)
        wrapper.add(Box.createVerticalStrut(12))

        // Statistics card
        val statsCard = CardPanel(14)
        val statsInner = vBox()
        val statsHeader = JPanel(BorderLayout()).apply { isOpaque = false }
        statsHeader.add(headingLabel(tr("Auswertung", "Evaluation")), BorderLayout.WEST)
        val rangeRow = hBox(6)
        listOf(7, 14, 30).forEach { days ->
            val button = secondaryButton(tr("$days Tage", "$days days")) {
                selectedRangeDays = days
                refreshData()
            }
            rangeButtons[days] = button
            rangeRow.add(button)
        }
        statsHeader.add(rangeRow, BorderLayout.EAST)
        statsInner.add(statsHeader)
        statsInner.add(Box.createVerticalStrut(8))
        statsInner.add(statsPanel)
        statsCard.add(statsInner, BorderLayout.NORTH)
        wrapper.add(statsCard)
        wrapper.add(Box.createVerticalStrut(12))

        // Readings card
        val readingsCard = CardPanel(14)
        val readingsInner = vBox()
        val readingsHeader = JPanel(BorderLayout()).apply { isOpaque = false }
        readingsHeader.add(readingsTitle, BorderLayout.WEST)
        val readingActions = hBox(8)
        readingActions.add(secondaryButton(tr("Ausgewählten Wert löschen", "Delete selected reading")) { deleteSelected() })
        readingsHeader.add(readingActions, BorderLayout.EAST)
        readingsInner.add(readingsHeader)
        readingsInner.add(Box.createVerticalStrut(8))
        styleTable(readingsTable)
        readingsTable.setDefaultRenderer(Any::class.java, paddedRenderer())
        readingsTable.columnModel.getColumn(0).preferredWidth = 150
        readingsTable.columnModel.getColumn(1).apply {
            preferredWidth = 100
            cellRenderer = paddedRenderer(SwingConstants.RIGHT, bold = true, foregroundForRow = { rowStatusColors.getOrNull(it) })
        }
        readingsTable.columnModel.getColumn(2).apply {
            preferredWidth = 130
            cellRenderer = paddedRenderer(bold = true, foregroundForRow = { rowStatusColors.getOrNull(it) })
        }
        readingsTable.columnModel.getColumn(3).preferredWidth = 80
        readingsTable.columnModel.getColumn(4).preferredWidth = 240
        val tableScroll = scroll(readingsTable)
        tableScroll.preferredSize = Dimension(600, 220)
        readingsInner.add(tableScroll)
        readingsCard.add(readingsInner, BorderLayout.NORTH)
        wrapper.add(readingsCard)
        wrapper.add(Box.createVerticalStrut(12))

        val scrollWrapper = JPanel(BorderLayout()).apply {
            background = BG_COLOR
            add(wrapper, BorderLayout.NORTH)
        }
        page.add(scroll(scrollWrapper), BorderLayout.CENTER)
        add(page, BorderLayout.CENTER)
    }

    private fun addReading() {
        val text = valueField.text.trim()
        if (text.isEmpty()) {
            infoDialog(this, tr("Bitte einen Glukosewert eingeben.", "Please enter a glucose value."))
            return
        }
        when (store.addManualReading(text, noteField.text)) {
            is AddReadingOutcome.Added -> {
                valueField.text = ""
                noteField.text = ""
                onAlarmDecision(store.evaluateGlucoseAlarm())
            }

            AddReadingOutcome.Invalid -> {
                val settings = store.data.glucoseSettings.toDomain()
                errorDialog(
                    this,
                    tr(
                        "Ungültiger Wert „$text“. Erlaubt sind Werte im Bereich 20–600 mg/dL (Eingabe in ${settings.unit.symbol}).",
                        "Invalid value “$text”. Allowed are values in the range 20–600 mg/dL (entered in ${settings.unit.symbol}).",
                    ),
                )
            }
        }
    }

    private fun deleteSelected() {
        val row = readingsTable.selectedRow
        val id = rowReadingIds.getOrNull(row)
        if (id == null) {
            infoDialog(this, tr("Bitte zuerst einen Wert in der Tabelle auswählen.", "Please select a reading in the table first."))
            return
        }
        if (confirmDialog(this, tr("Diesen Wert wirklich löschen?", "Really delete this reading?"), tr("Wert löschen", "Delete reading"))) {
            store.deleteReading(id)
        }
    }

    private fun deleteAll() {
        if (store.data.readings.isEmpty()) return
        if (!confirmDialog(
                this,
                tr("Wirklich alle ${store.data.readings.size} Glukosewerte löschen? Das kann nicht rückgängig gemacht werden.", "Really delete all ${store.data.readings.size} glucose readings? This cannot be undone."),
                tr("Alle Werte löschen", "Delete all readings"),
            )
        ) {
            return
        }
        store.deleteAllReadings()
    }

    private fun importCsv() {
        val file = chooseOpenFile(this, tr("CSV-Datei importieren", "Import CSV file"), "csv") ?: return
        val content = runCatching { Files.readString(file.toPath(), StandardCharsets.UTF_8) }.getOrElse { error ->
            errorDialog(this, tr("Datei konnte nicht gelesen werden: ${error.message}", "File could not be read: ${error.message}"))
            return
        }
        val summary = runCatching { store.importCsv(content) }.getOrElse { error ->
            errorDialog(this, tr("CSV-Import fehlgeschlagen: ${error.message}", "CSV import failed: ${error.message}"))
            return
        }
        val message = buildString {
            appendLine(tr("CSV-Import abgeschlossen.", "CSV import finished."))
            appendLine(tr("Neu: ${summary.imported} · Duplikate: ${summary.duplicates} · Übersprungen: ${summary.skipped}", "New: ${summary.imported} · Duplicates: ${summary.duplicates} · Skipped: ${summary.skipped}"))
            if (summary.errors.isNotEmpty()) {
                appendLine()
                appendLine(tr("Hinweise:", "Notes:"))
                summary.errors.forEach { appendLine("• $it") }
            }
        }.trimEnd()
        infoDialog(this, message, tr("CSV-Import", "CSV import"))
        onAlarmDecision(store.evaluateGlucoseAlarm())
    }

    private fun exportCsv() {
        if (store.data.readings.isEmpty()) {
            infoDialog(this, tr("Es gibt noch keine Werte zum Exportieren.", "There are no readings to export yet."))
            return
        }
        val chosen = chooseSaveFile(this, tr("CSV-Datei exportieren", "Export CSV file"), "glukose.csv") ?: return
        val target = if (chosen.name.contains('.')) chosen else java.io.File(chosen.parentFile, chosen.name + ".csv")
        val result = runCatching {
            Files.writeString(target.toPath(), "\uFEFF" + store.exportCsv(), StandardCharsets.UTF_8)
        }
        if (result.isSuccess) {
            infoDialog(
                this,
                tr(
                    "${store.data.readings.size} Werte exportiert nach:\n${target.absolutePath}",
                    "${store.data.readings.size} readings exported to:\n${target.absolutePath}",
                ),
                tr("CSV-Export", "CSV export"),
            )
        } else {
            errorDialog(this, tr("Export fehlgeschlagen: ${result.exceptionOrNull()?.message}", "Export failed: ${result.exceptionOrNull()?.message}"))
        }
    }

    fun refreshData() {
        val now = System.currentTimeMillis()
        val data = store.data
        val settings = data.glucoseSettings.toDomain()
        val unit = settings.unit
        unitLabel.text = unit.symbol
        unitNote.text = tr(
            "Einheit: ${unit.symbol} (änderbar in den Einstellungen).",
            "Unit: ${unit.symbol} (changeable in settings).",
        )
        valueField.toolTipText = tr(
            "Wert in ${unit.symbol}, z. B. ${if (unit == GlucoseUnit.MG_DL) "120" else "6,7"}",
            "Value in ${unit.symbol}, e.g. ${if (unit == GlucoseUnit.MG_DL) "120" else "6.7"}",
        )

        // Latest value, trend and source
        val descending = store.readingsDescending()
        val latest = descending.firstOrNull()
        val previous = descending.getOrNull(1)
        if (latest == null) {
            latestValueLabel.text = "–"
            latestValueLabel.foreground = TEXT_PRIMARY
            latestStatusLabel.text = tr("Keine Werte", "No readings")
            latestStatusLabel.isOpaque = true
            latestStatusLabel.background = SURFACE_VARIANT
            latestStatusLabel.foreground = TEXT_SECONDARY
            latestStatusLabel.border = EmptyBorder(3, 8, 3, 8)
            latestTrendLabel.text = ""
            latestDetailsLabel.text = tr("Trage einen Wert ein oder importiere eine CSV-Datei.", "Add a reading or import a CSV file.")
            latestSourceLabel.text = ""
        } else {
            val status = GlucoseCalculator.statusFor(latest.valueMgDl, settings)
            latestValueLabel.text = "${formatGlucoseValue(latest.valueMgDl, unit)} ${unit.symbol}"
            latestValueLabel.foreground = status.color()
            latestStatusLabel.text = status.label()
            latestStatusLabel.isOpaque = true
            latestStatusLabel.background = status.containerColor()
            latestStatusLabel.foreground = status.color()
            latestStatusLabel.border = EmptyBorder(3, 8, 3, 8)
            val trend = GlucoseCalculator.computeTrend(
                previous?.let { GlucosePoint(it.timestamp, it.valueMgDl) },
                GlucosePoint(latest.timestamp, latest.valueMgDl),
            )
            latestTrendLabel.text = trendText(trend, unit)
            latestDetailsLabel.text = "${ageText(latest.timestamp, now)} · ${formatDateTimeSeconds(latest.timestamp)}"
            latestSourceLabel.text = buildString {
                append(tr("Quelle: ${latest.source.label()}", "Source: ${latest.source.label()}"))
                if (latest.note.isNotBlank()) append(" · ").append(latest.note)
            }
        }

        // 24 hour chart
        val windowEnd = now
        val windowStart = now - 24L * 60L * 60L * 1000L
        val chartPoints = data.readings
            .filter { it.timestamp in windowStart..windowEnd }
            .sortedBy { it.timestamp }
            .map { GlucosePoint(it.timestamp, it.valueMgDl) }
        chartPanel.setData(chartPoints, settings, windowStart, windowEnd)

        // Statistics
        rangeButtons.forEach { (days, button) ->
            val selected = days == selectedRangeDays
            button.background = if (selected) PRIMARY else null
            button.foreground = if (selected) Color.WHITE else (javax.swing.UIManager.getColor("Button.foreground") ?: TEXT_PRIMARY)
            button.isOpaque = selected
            button.putClientProperty("JButton.buttonType", if (selected) "roundRect" else "outlined")
        }
        buildStats(now, settings)

        // Readings table
        readingsTitle.text = tr("Werte (${data.readings.size})", "Readings (${data.readings.size})")
        rowReadingIds = descending.map { it.id }
        rowStatusColors = descending.map { reading ->
            val status = GlucoseCalculator.statusFor(reading.valueMgDl, settings)
            when (status) {
                GlucoseStatus.URGENT_LOW, GlucoseStatus.URGENT_HIGH -> RED_ACCENT
                GlucoseStatus.LOW, GlucoseStatus.HIGH -> YELLOW_ACCENT
                GlucoseStatus.IN_RANGE -> null
            }
        }
        readingsModel.setRows(
            descending.map { reading ->
                val status = GlucoseCalculator.statusFor(reading.valueMgDl, settings)
                listOf(
                    formatDateTimeSeconds(reading.timestamp),
                    "${formatGlucoseValue(reading.valueMgDl, unit)} ${unit.symbol}",
                    status.label(),
                    reading.source.label(),
                    reading.note,
                )
            },
        )
        wrapper.revalidate()
        wrapper.repaint()
    }

    private fun trendText(trend: GlucoseTrendInfo?, unit: GlucoseUnit): String {
        if (trend == null) return tr("Trend: noch zu wenige Werte im Abstand von höchstens 90 Minuten.", "Trend: not enough readings within 90 minutes yet.")
        val delta = GlucoseCalculator.format(kotlin.math.abs(trend.deltaMgDl), unit, withUnit = false)
        return "${trend.trend.arrow()} ${trend.trend.label()} · ±$delta ${unit.symbol} in ${trend.minutes} Min"
    }

    private fun buildStats(now: Long, settings: DiabetesSettings) {
        statsPanel.removeAll()
        val unit = settings.unit
        val stats = store.glucoseStats(selectedRangeDays, now)
        if (stats.count == 0) {
            statsPanel.add(mutedLabel(tr("Keine Werte in den letzten $selectedRangeDays Tagen.", "No readings in the last $selectedRangeDays days.")))
        } else {
            val tir = stats.timeInRangePercent ?: 0.0
            val tirRow = JPanel(BorderLayout(10, 0)).apply { isOpaque = false }
            tirRow.add(
                headingLabel(
                    tr(
                        "Im Zielbereich: ${String.format(Locale.ROOT, "%.0f", tir)} % · ${stats.count} Werte in $selectedRangeDays Tagen",
                        "In target range: ${String.format(Locale.ROOT, "%.0f", tir)} % · ${stats.count} readings in $selectedRangeDays days",
                    ),
                ),
                BorderLayout.WEST,
            )
            val bar = JProgressBar(0, 100).apply {
                value = tir.roundToInt().coerceIn(0, 100)
                foreground = GREEN_ACCENT
                background = SURFACE_VARIANT
                isStringPainted = false
                preferredSize = Dimension(220, 12)
                border = BorderFactory.createEmptyBorder()
            }
            val barHolder = JPanel(BorderLayout()).apply {
                isOpaque = false
                border = EmptyBorder(5, 0, 0, 0)
                preferredSize = Dimension(230, 22)
                add(bar, BorderLayout.CENTER)
            }
            tirRow.add(barHolder, BorderLayout.EAST)
            statsPanel.add(tirRow)
            statsPanel.add(Box.createVerticalStrut(8))

            val below = stats.belowRangePercent ?: 0.0
            val above = stats.aboveRangePercent ?: 0.0
            statsPanel.add(
                bodyLabel(
                    tr(
                        "Unter Ziel: ${String.format(Locale.ROOT, "%.0f", below)} % · Über Ziel: ${String.format(Locale.ROOT, "%.0f", above)} %",
                        "Below range: ${String.format(Locale.ROOT, "%.0f", below)} % · Above range: ${String.format(Locale.ROOT, "%.0f", above)} %",
                    ),
                ),
            )
            statsPanel.add(Box.createVerticalStrut(2))
            val mean = stats.meanMgDl
            val min = stats.minMgDl
            val max = stats.maxMgDl
            if (mean != null && min != null && max != null) {
                statsPanel.add(
                    bodyLabel(
                        tr(
                            "Durchschnitt: ${GlucoseCalculator.format(mean, unit)} · Min–Max: ${GlucoseCalculator.format(min, unit, withUnit = false)}–${GlucoseCalculator.format(max, unit)}",
                            "Average: ${GlucoseCalculator.format(mean, unit)} · Min–Max: ${GlucoseCalculator.format(min, unit, withUnit = false)}–${GlucoseCalculator.format(max, unit)}",
                        ),
                    ),
                )
            }
            statsPanel.add(Box.createVerticalStrut(2))
            val gmi = stats.gmiPercent
            statsPanel.add(
                mutedLabel(
                    if (gmi != null) {
                        tr(
                            "GMI-Schätzwert: ${String.format(uiLocale, "%.1f", gmi)} % (aus ${stats.count} Werten)",
                            "Estimated GMI: ${String.format(uiLocale, "%.1f", gmi)} % (from ${stats.count} readings)",
                        )
                    } else {
                        tr("GMI-Schätzwert: erst ab 12 Werten in diesem Zeitraum.", "Estimated GMI: only from 12 readings in this period.")
                    },
                ),
            )
        }
        statsPanel.revalidate()
        statsPanel.repaint()
    }
}

/** Custom painted 24-hour glucose curve with target band and urgent lines. */
private class GlucoseChartPanel : JComponent() {
    private var points: List<GlucosePoint> = emptyList()
    private var settings: DiabetesSettings = DiabetesSettings()
    private var windowStart: Long = 0L
    private var windowEnd: Long = 0L

    fun setData(points: List<GlucosePoint>, settings: DiabetesSettings, windowStart: Long, windowEnd: Long) {
        this.points = points
        this.settings = settings
        this.windowStart = windowStart
        this.windowEnd = windowEnd
        repaint()
    }

    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = SURFACE
        g2.fillRect(0, 0, width, height)

        val left = 60
        val right = 14
        val top = 12
        val bottom = 26
        val plotW = (width - left - right).coerceAtLeast(10)
        val plotH = (height - top - bottom).coerceAtLeast(10)

        if (points.isEmpty()) {
            g2.color = TEXT_SECONDARY
            g2.font = uiFont(13f)
            val text = tr("Keine Werte in den letzten 24 Stunden.", "No readings in the last 24 hours.")
            val metrics = g2.fontMetrics
            g2.drawString(text, (width - metrics.stringWidth(text)) / 2, height / 2)
            g2.dispose()
            return
        }

        val minValue = 40.0
        var maxValue = 300.0
        val highest = points.maxOf { it.valueMgDl }
        val urgentHigh = settings.urgentHighMgDl
        if (highest > maxValue - 10.0) maxValue = ceil((highest + 20.0) / 50.0) * 50.0
        if (urgentHigh > maxValue - 10.0) maxValue = ceil((urgentHigh + 20.0) / 50.0) * 50.0
        val valueSpan = maxValue - minValue

        fun yFor(valueMgDl: Double): Int {
            val clamped = valueMgDl.coerceIn(minValue, maxValue)
            return top + (plotH * (1.0 - (clamped - minValue) / valueSpan)).roundToInt()
        }

        fun xFor(millis: Long): Int {
            val fraction = if (windowEnd > windowStart) (millis - windowStart).toDouble() / (windowEnd - windowStart).toDouble() else 0.0
            return left + (plotW * fraction.coerceIn(0.0, 1.0)).roundToInt()
        }

        // Target band
        val bandTop = yFor(settings.targetHighMgDl)
        val bandBottom = yFor(settings.targetLowMgDl)
        g2.color = GREEN_BG
        g2.fillRect(left, bandTop, plotW, (bandBottom - bandTop).coerceAtLeast(1))

        // Grid and Y labels
        val unit = settings.unit
        val ticks = listOf(minValue, settings.targetLowMgDl, settings.targetHighMgDl, urgentHigh, maxValue).distinct().sorted()
        g2.font = uiFont(10.5f)
        val metrics = g2.fontMetrics
        ticks.forEach { tick ->
            val y = yFor(tick)
            g2.color = Color(0xD7E8E2)
            g2.stroke = BasicStroke(1f)
            g2.drawLine(left, y, left + plotW, y)
            g2.color = TEXT_SECONDARY
            val label = GlucoseCalculator.format(tick, unit, withUnit = false)
            g2.drawString(label, left - metrics.stringWidth(label) - 6, y + metrics.ascent / 2 - 1)
        }

        // Urgent lines
        g2.stroke = BasicStroke(1.4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(4f, 4f), 0f)
        g2.color = RED_ACCENT
        listOf(settings.urgentLowMgDl, settings.urgentHighMgDl).forEach { line ->
            val y = yFor(line)
            g2.drawLine(left, y, left + plotW, y)
        }

        // X labels
        g2.stroke = BasicStroke(1f)
        val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
        val zone = ZoneId.systemDefault()
        for (i in 0..4) {
            val x = left + (plotW * i / 4.0).roundToInt()
            val millis = windowStart + ((windowEnd - windowStart) * i / 4L)
            val label = Instant.ofEpochMilli(millis).atZone(zone).format(timeFormat)
            g2.color = TEXT_SECONDARY
            val labelWidth = metrics.stringWidth(label)
            val labelX = (x - labelWidth / 2).coerceIn(0, (width - labelWidth).coerceAtLeast(0))
            g2.drawString(label, labelX, height - 8)
            g2.color = Color(0xD7E8E2)
            g2.drawLine(x, top, x, top + plotH)
        }

        // Curve clipped to plot area
        val previousClip = g2.clip
        g2.clipRect(left, top, plotW, plotH)
        if (points.size >= 2) {
            g2.color = PRIMARY
            g2.stroke = BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            for (i in 0 until points.size - 1) {
                val a = points[i]
                val b = points[i + 1]
                g2.drawLine(xFor(a.timestamp), yFor(a.valueMgDl), xFor(b.timestamp), yFor(b.valueMgDl))
            }
        }
        points.forEach { point ->
            val status = GlucoseCalculator.statusFor(point.valueMgDl, settings)
            val radius = 4
            g2.color = status.containerColor()
            g2.fillOval(xFor(point.timestamp) - radius, yFor(point.valueMgDl) - radius, radius * 2, radius * 2)
            g2.color = status.color()
            g2.stroke = BasicStroke(1.8f)
            g2.drawOval(xFor(point.timestamp) - radius, yFor(point.valueMgDl) - radius, radius * 2, radius * 2)
        }
        g2.clip = previousClip
        g2.dispose()
    }
}

/** Dialog for diabetes unit, thresholds and alarm behaviour. */
class GlucoseSettingsDialog(
    owner: Window?,
    private val store: DesktopStore,
) : FormDialog(owner, tr("Glukose-Einstellungen", "Glucose settings")) {

    var afterSave: ((GlucoseAlarmDecision) -> Unit)? = null

    private val settings = store.data.glucoseSettings.toDomain()
    private var currentUnit: GlucoseUnit = settings.unit
    private val unitCombo = labeledCombo(GlucoseUnit.entries) { it.symbol }.apply { selectedItem = settings.unit }
    private val urgentLowField = thresholdField(settings.urgentLowMgDl, settings.unit)
    private val targetLowField = thresholdField(settings.targetLowMgDl, settings.unit)
    private val targetHighField = thresholdField(settings.targetHighMgDl, settings.unit)
    private val urgentHighField = thresholdField(settings.urgentHighMgDl, settings.unit)
    private val alarmsCheck = checkBox(
        tr("Schwellenwert-Alarme aktivieren (nur solange ZeitPlaner läuft)", "Enable threshold alarms (only while ZeitPlaner is running)"),
        settings.alarmsEnabled,
    )
    private val repeatSpinner = intSpinner(5, 240, settings.repeatMinutes, 5)

    init {
        unitCombo.addActionListener {
            val newUnit = unitCombo.selectedItem as? GlucoseUnit ?: return@addActionListener
            if (newUnit == currentUnit) return@addActionListener
            val fields = listOf(urgentLowField, targetLowField, targetHighField, urgentHighField)
            val parsed = fields.map { GlucoseCalculator.parseInputToMgDl(it.text, currentUnit) }
            if (parsed.all { it != null }) {
                fields.forEachIndexed { index, field ->
                    field.text = GlucoseCalculator.format(parsed[index]!!, newUnit, withUnit = false)
                }
            }
            currentUnit = newUnit
        }
        addRow(tr("Einheit", "Unit"), unitCombo)
        addRow(tr("Kritisch niedrig", "Urgently low"), urgentLowField)
        addRow(tr("Zielbereich von", "Target low"), targetLowField)
        addRow(tr("Zielbereich bis", "Target high"), targetHighField)
        addRow(tr("Kritisch hoch", "Urgently high"), urgentHighField)
        addBlock(mutedLabel(tr("Grenzen gelten in der gewählten Einheit. Standard: 54 / 70 / 180 / 250 mg/dL.", "Thresholds apply in the selected unit. Defaults: 54 / 70 / 180 / 250 mg/dL.")), 0, 8)
        addRow(tr("Alarme", "Alarms"), alarmsCheck)
        addRow(tr("Wiederholung (Minuten)", "Repeat (minutes)"), repeatSpinner)

        onSave {
            val unit = unitCombo.selectedItem as? GlucoseUnit ?: currentUnit
            val urgentLow = GlucoseCalculator.parseInputToMgDl(urgentLowField.text, unit)
            val targetLow = GlucoseCalculator.parseInputToMgDl(targetLowField.text, unit)
            val targetHigh = GlucoseCalculator.parseInputToMgDl(targetHighField.text, unit)
            val urgentHigh = GlucoseCalculator.parseInputToMgDl(urgentHighField.text, unit)
            if (urgentLow == null || targetLow == null || targetHigh == null || urgentHigh == null) {
                errorDialog(this, tr("Bitte alle Grenzen als gültige Zahlen in der gewählten Einheit eingeben.", "Please enter all thresholds as valid numbers in the selected unit."))
                return@onSave false
            }
            val updated = DiabetesSettings(
                unit = unit,
                targetLowMgDl = targetLow,
                targetHighMgDl = targetHigh,
                urgentLowMgDl = urgentLow,
                urgentHighMgDl = urgentHigh,
                alarmsEnabled = alarmsCheck.isSelected,
                repeatMinutes = spinnerIntValue(repeatSpinner),
                autoSync = false,
            )
            val error = store.saveGlucoseSettings(updated)
            if (error != null) {
                errorDialog(this, diabetesSettingsErrorText(error))
                false
            } else {
                val decision = store.evaluateGlucoseAlarm()
                // Run after this modal dialog has closed so an alarm dialog is not blocked by it.
                SwingUtilities.invokeLater { afterSave?.invoke(decision) }
                true
            }
        }
    }

    private fun thresholdField(mgDl: Double, unit: GlucoseUnit): JTextField =
        textField(9).apply { text = GlucoseCalculator.format(mgDl, unit, withUnit = false) }
}
