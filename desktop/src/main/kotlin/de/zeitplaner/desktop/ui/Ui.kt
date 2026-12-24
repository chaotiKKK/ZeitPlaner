package de.zeitplaner.desktop.ui

import com.formdev.flatlaf.FlatDarkLaf
import com.formdev.flatlaf.FlatLightLaf
import de.zeitplaner.app.domain.diabetes.DiabetesSettingsError
import de.zeitplaner.app.domain.diabetes.GlucoseSource
import de.zeitplaner.app.domain.diabetes.GlucoseStatus
import de.zeitplaner.app.domain.diabetes.GlucoseTrend
import de.zeitplaner.app.domain.diabetes.GlucoseUnit
import de.zeitplaner.app.domain.model.DocumentStatus
import de.zeitplaner.app.domain.model.DocumentType
import de.zeitplaner.app.domain.model.PlanMode
import de.zeitplaner.app.domain.model.Priority
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.planner.EarliestInfeasibleReason
import de.zeitplaner.app.domain.planner.PlanningWarning
import de.zeitplaner.app.domain.planner.TrafficLight
import de.zeitplaner.desktop.data.CategoryError
import de.zeitplaner.desktop.data.DocumentError
import de.zeitplaner.desktop.data.RoutineError
import de.zeitplaner.desktop.data.TaskError
import de.zeitplaner.desktop.data.TaskFilter
import de.zeitplaner.desktop.data.DueFilter
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Cursor
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.Insets
import java.awt.RenderingHints
import java.awt.Window
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JComboBox
import javax.swing.JComponent
import javax.swing.JDialog
import javax.swing.JLabel
import javax.swing.JList
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JSpinner
import javax.swing.JTable
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.ListCellRenderer
import javax.swing.SpinnerDateModel
import javax.swing.SpinnerNumberModel
import javax.swing.SwingConstants
import javax.swing.UIManager
import javax.swing.border.EmptyBorder
import javax.swing.table.AbstractTableModel
import javax.swing.table.DefaultTableCellRenderer
import java.util.Calendar
import java.util.Date
import javax.swing.DefaultListCellRenderer
import javax.swing.JFileChooser
import java.io.File

/** Inline bilingual text: German is primary, English is the fallback for English system locales. */
var englishUi: Boolean = Locale.getDefault().language == "en"

fun tr(de: String, en: String): String = if (englishUi) en else de

val uiLocale: Locale get() = if (englishUi) Locale.ENGLISH else Locale.GERMANY

/** True while the dark palette is active. Rebuild UI components after changing it. */
var darkUi: Boolean = false

/** Applies FlatLaf light or dark together with the shared rounded component properties. */
fun applyLookAndFeel(dark: Boolean) {
    darkUi = dark
    try {
        if (dark) FlatDarkLaf.setup() else FlatLightLaf.setup()
        UIManager.put("defaultFont", Font("Segoe UI", Font.PLAIN, 13))
        UIManager.put("Component.arc", 10)
        UIManager.put("Button.arc", 10)
        UIManager.put("TextComponent.arc", 8)
        UIManager.put("ProgressBar.arc", 8)
        UIManager.put("TabbedPane.showTabSeparators", true)
        UIManager.put("ScrollBar.width", 12)
    } catch (error: Throwable) {
        System.err.println("Look and feel could not be initialised: ${error.message}")
    }
}

// Brand colors from the Android app (light and dark palettes).
val PRIMARY: Color get() = if (darkUi) Color(0x7FD1C1) else Color(0x00695C)
val PRIMARY_DARK: Color get() = if (darkUi) Color(0xB9F3EA) else Color(0x003B34)
val PRIMARY_PASTEL: Color get() = if (darkUi) Color(0x005047) else Color(0xB9F3EA)
val BG_COLOR: Color get() = if (darkUi) Color(0x071A16) else Color(0xF3FAF7)
val SURFACE: Color get() = if (darkUi) Color(0x0B211C) else Color(0xFAFFFD)
val SURFACE_VARIANT: Color get() = if (darkUi) Color(0x1F3A33) else Color(0xDCEFE8)
val TEXT_PRIMARY: Color get() = if (darkUi) Color(0xE4F7F0) else Color(0x0E1F1A)
val TEXT_SECONDARY: Color get() = if (darkUi) Color(0xB8D4CC) else Color(0x3B4F48)
val OUTLINE: Color get() = if (darkUi) Color(0x829E96) else Color(0x5C756D)
val ERROR_RED: Color get() = if (darkUi) Color(0xFFB4AB) else Color(0x9E1B1B)
val ERROR_BG: Color get() = if (darkUi) Color(0x5C1A17) else Color(0xFFDAD6)
val GREEN_BG: Color get() = if (darkUi) Color(0x1B4D36) else Color(0xC8F2DC)
val GREEN_FG: Color get() = if (darkUi) Color(0xC8F2DC) else Color(0x0B3D24)
val GREEN_ACCENT: Color get() = if (darkUi) Color(0xA8E6C1) else Color(0x1E7A4C)
val YELLOW_BG: Color get() = if (darkUi) Color(0x4D3A0D) else Color(0xFFF0B8)
val YELLOW_FG: Color get() = if (darkUi) Color(0xFFE39A) else Color(0x4E3A00)
val YELLOW_ACCENT: Color get() = if (darkUi) Color(0xF0C24B) else Color(0x9A6B00)
val RED_BG: Color get() = if (darkUi) Color(0x5C1A17) else Color(0xFFDAD6)
val RED_FG: Color get() = if (darkUi) Color(0xFFDAD6) else Color(0x6B1212)
val RED_ACCENT: Color get() = if (darkUi) Color(0xFFB4AB) else Color(0xB3261E)
val ON_PRIMARY: Color get() = if (darkUi) Color(0x00332D) else Color.WHITE
val ON_DANGER: Color get() = if (darkUi) Color(0x450A0A) else Color.WHITE
val DIVIDER: Color get() = if (darkUi) Color(0x3E5A52) else Color(0xD7E8E2)

fun uiFont(size: Float = 13f, bold: Boolean = false): Font {
    val base = UIManager.getFont("Label.font") ?: Font(Font.SANS_SERIF, Font.PLAIN, 13)
    return base.deriveFont(if (bold) Font.BOLD else Font.PLAIN, size)
}

fun titleLabel(text: String): JLabel = JLabel(text).apply {
    font = uiFont(22f, true)
    foreground = TEXT_PRIMARY
}

fun headingLabel(text: String): JLabel = JLabel(text).apply {
    font = uiFont(15f, true)
    foreground = TEXT_PRIMARY
}

fun bodyLabel(text: String): JLabel = JLabel(text).apply {
    font = uiFont(13f)
    foreground = TEXT_PRIMARY
}

fun mutedLabel(text: String): JLabel = JLabel(text).apply {
    font = uiFont(12f)
    foreground = TEXT_SECONDARY
}

fun primaryButton(text: String, onClick: () -> Unit): JButton = JButton(text).apply {
    putClientProperty("JButton.buttonType", "roundRect")
    background = PRIMARY
    foreground = ON_PRIMARY
    font = uiFont(13f, true)
    isFocusPainted = false
    border = EmptyBorder(8, 14, 8, 14)
    cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
    addActionListener { onClick() }
}

fun secondaryButton(text: String, onClick: () -> Unit): JButton = JButton(text).apply {
    putClientProperty("JButton.buttonType", "roundRect")
    font = uiFont(13f)
    isFocusPainted = false
    border = EmptyBorder(8, 12, 8, 12)
    cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
    addActionListener { onClick() }
}

fun dangerButton(text: String, onClick: () -> Unit): JButton = JButton(text).apply {
    putClientProperty("JButton.buttonType", "roundRect")
    background = RED_ACCENT
    foreground = ON_DANGER
    font = uiFont(13f, true)
    isFocusPainted = false
    border = EmptyBorder(8, 12, 8, 12)
    cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
    addActionListener { onClick() }
}

fun linkButton(text: String, onClick: () -> Unit): JButton = JButton(text).apply {
    putClientProperty("JButton.buttonType", "borderless")
    foreground = PRIMARY
    font = uiFont(13f, true)
    isFocusPainted = false
    cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
    addActionListener { onClick() }
}

fun badge(text: String, background: Color, foreground: Color = TEXT_PRIMARY): JLabel = JLabel(text).apply {
    isOpaque = true
    this.background = background
    this.foreground = foreground
    font = uiFont(12f, true)
    border = EmptyBorder(3, 8, 3, 8)
}

/** Rounded white card used to group content on the light background. */
open class CardPanel(padding: Int = 16) : JPanel(BorderLayout()) {
    init {
        isOpaque = false
        border = EmptyBorder(padding, padding, padding, padding)
    }

    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = SURFACE
        g2.fillRoundRect(0, 0, width - 1, height - 1, 16, 16)
        g2.color = DIVIDER
        g2.drawRoundRect(0, 0, width - 1, height - 1, 16, 16)
        g2.dispose()
        super.paintComponent(g)
    }
}

fun hBox(gap: Int = 8, vararg components: Component): JPanel = JPanel(FlowLayout(FlowLayout.LEFT, gap, 0)).apply {
    isOpaque = false
    components.forEach { add(it) }
}

fun vBox(): JPanel = JPanel().apply {
    layout = BoxLayout(this, BoxLayout.Y_AXIS)
    isOpaque = false
}

fun scroll(component: Component): JScrollPane = JScrollPane(component).apply {
    border = null
    viewport.background = SURFACE
    verticalScrollBar.unitIncrement = 16
    horizontalScrollBar.unitIncrement = 16
}

fun pagePanel(title: String, subtitle: String? = null): JPanel {
    val panel = JPanel(BorderLayout())
    panel.background = BG_COLOR
    val header = JPanel().apply {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        isOpaque = false
        border = EmptyBorder(4, 2, 12, 2)
    }
    header.add(titleLabel(title))
    if (subtitle != null) {
        header.add(Box.createVerticalStrut(4))
        header.add(mutedLabel(subtitle))
    }
    panel.add(header, BorderLayout.NORTH)
    return panel
}

fun textField(columns: Int = 20): JTextField = JTextField(columns).apply { font = uiFont(13f) }

fun textArea(rows: Int = 4, columns: Int = 30): JTextArea = JTextArea(rows, columns).apply {
    font = uiFont(13f)
    lineWrap = true
    wrapStyleWord = true
    border = EmptyBorder(6, 6, 6, 6)
}

fun checkBox(text: String, selected: Boolean = false): JCheckBox = JCheckBox(text, selected).apply {
    font = uiFont(13f)
    isOpaque = false
    isFocusPainted = false
}

fun <T> comboBox(items: List<T>, selected: T? = null): JComboBox<T> = JComboBox<T>().apply {
    font = uiFont(13f)
    items.forEach { addItem(it) }
    if (selected != null) selectedItem = selected
}

@Suppress("UNCHECKED_CAST")
fun <T> labeledCombo(items: List<T>, label: (T) -> String): JComboBox<T> = JComboBox<T>().apply {
    font = uiFont(13f)
    items.forEach { addItem(it) }
    renderer = object : DefaultListCellRenderer() {
        override fun getListCellRendererComponent(
            list: JList<*>?,
            value: Any?,
            index: Int,
            isSelected: Boolean,
            cellHasFocus: Boolean,
        ): Component {
            val component = super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus)
            if (component is JLabel) {
                // Nullable option lists (e.g. "All statuses", "No category") use a leading null item.
                // Non-nullable lists never call the label lambda with null; the catch returns "".
                component.text = try {
                    if (value == null) label(null as T) else label(value as T)
                } catch (_: Exception) {
                    ""
                }
            }
            return component
        }
    }
}

fun intSpinner(min: Int, max: Int, value: Int, step: Int = 1): JSpinner =
    JSpinner(SpinnerNumberModel(value.coerceIn(min, max), min, max, step)).apply {
        font = uiFont(13f)
        (editor as? JSpinner.NumberEditor)?.let { editor ->
            editor.textField.font = uiFont(13f)
            editor.textField.columns = 6
        }
    }

fun doubleSpinner(min: Double, max: Double, value: Double, step: Double): JSpinner =
    JSpinner(SpinnerNumberModel(value.coerceIn(min, max), min, max, step)).apply {
        font = uiFont(13f)
        (editor as? JSpinner.NumberEditor)?.let { editor ->
            editor.textField.font = uiFont(13f)
            editor.textField.columns = 7
        }
    }

fun spinnerIntValue(spinner: JSpinner): Int = (spinner.value as Number).toInt()

fun spinnerDoubleValue(spinner: JSpinner): Double = (spinner.value as Number).toDouble()

/** Two spinners (HH:mm) for a time of day in minutes since midnight. */
class TimeField(initialMinute: Int, minuteStep: Int = 5) : JPanel(FlowLayout(FlowLayout.LEFT, 4, 0)) {
    private val hours = intSpinner(0, 23, initialMinute.coerceIn(0, 1439) / 60)
    private val minutes = intSpinner(0, 59, initialMinute.coerceIn(0, 1439) % 60, minuteStep)

    init {
        isOpaque = false
        add(hours)
        add(JLabel(":").apply { font = uiFont(13f, true) })
        add(minutes)
    }

    var minutesOfDay: Int
        get() = spinnerIntValue(hours) * 60 + spinnerIntValue(minutes)
        set(value) {
            val clamped = value.coerceIn(0, 1439)
            hours.value = clamped / 60
            minutes.value = clamped % 60
        }
}

fun dateSpinner(epochDay: Long): JSpinner {
    val millis = LocalDate.ofEpochDay(epochDay).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val model = SpinnerDateModel(Date(millis), null, null, Calendar.DAY_OF_MONTH)
    return JSpinner(model).apply {
        editor = JSpinner.DateEditor(this, "dd.MM.yyyy")
        (editor as JSpinner.DateEditor).textField.font = uiFont(13f)
        (editor as JSpinner.DateEditor).textField.columns = 10
    }
}

fun dateSpinnerEpochDay(spinner: JSpinner): Long {
    val date = spinner.value as Date
    return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
}

fun setDateSpinner(spinner: JSpinner, epochDay: Long) {
    val millis = LocalDate.ofEpochDay(epochDay).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    spinner.value = Date(millis)
}

/** Optional date: a checkbox enables a date spinner. */
class OptionalDateField(initialEpochDay: Long?, startEpochDay: Long = LocalDate.now().toEpochDay()) : JPanel(FlowLayout(FlowLayout.LEFT, 6, 0)) {
    private val enabledBox = checkBox(tr("Datum setzen", "Set date"), initialEpochDay != null)
    private val spinner = dateSpinner(initialEpochDay ?: startEpochDay)

    init {
        isOpaque = false
        spinner.isEnabled = initialEpochDay != null
        enabledBox.addActionListener { spinner.isEnabled = enabledBox.isSelected }
        add(enabledBox)
        add(spinner)
    }

    fun epochDayOrNull(): Long? = if (enabledBox.isSelected) dateSpinnerEpochDay(spinner) else null

    fun setEpochDay(value: Long?) {
        enabledBox.isSelected = value != null
        spinner.isEnabled = value != null
        if (value != null) setDateSpinner(spinner, value)
    }
}

/** Modal form dialog with two-column GridBag rows, scrolling and Save/Cancel buttons. */
open class FormDialog(
    owner: Window?,
    title: String,
    saveText: String = tr("Speichern", "Save"),
) : JDialog(owner, title, ModalityType.APPLICATION_MODAL) {
    protected val form = JPanel(GridBagLayout()).apply {
        background = SURFACE
        border = EmptyBorder(18, 18, 10, 18)
    }
    private var row = 0
    private var saveAction: (() -> Boolean)? = null

    init {
        defaultCloseOperation = DISPOSE_ON_CLOSE
        val root = JPanel(BorderLayout()).apply { background = SURFACE }
        root.add(JScrollPane(form).apply {
            border = null
            viewport.background = SURFACE
            verticalScrollBar.unitIncrement = 16
        }, BorderLayout.CENTER)
        val buttons = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 10)).apply {
            background = SURFACE
            border = EmptyBorder(0, 14, 10, 14)
        }
        buttons.add(secondaryButton(tr("Abbrechen", "Cancel")) { dispose() })
        buttons.add(primaryButton(saveText) { if (saveAction?.invoke() == true) dispose() })
        root.add(buttons, BorderLayout.SOUTH)
        contentPane = root
    }

    protected fun onSave(action: () -> Boolean) {
        saveAction = action
    }

    protected fun addRow(labelText: String, field: JComponent) {
        val constraints = GridBagConstraints()
        constraints.gridx = 0
        constraints.gridy = row
        constraints.weightx = 0.0
        constraints.weighty = 0.0
        constraints.anchor = GridBagConstraints.NORTHWEST
        constraints.insets = Insets(6, 0, 6, 12)
        constraints.fill = GridBagConstraints.NONE
        form.add(JLabel(labelText).apply {
            font = uiFont(13f)
            foreground = TEXT_SECONDARY
        }, constraints)

        constraints.gridx = 1
        constraints.weightx = 1.0
        constraints.fill = GridBagConstraints.HORIZONTAL
        constraints.insets = Insets(4, 0, 4, 0)
        form.add(field, constraints)
        row++
    }

    protected fun addFullRow(component: JComponent, top: Int = 10, bottom: Int = 4) {
        val constraints = GridBagConstraints()
        constraints.gridx = 0
        constraints.gridy = row
        constraints.gridwidth = 2
        constraints.weightx = 1.0
        constraints.fill = GridBagConstraints.HORIZONTAL
        constraints.insets = Insets(top, 0, bottom, 0)
        form.add(component, constraints)
        row++
    }

    /** Adds a left-aligned block (checkbox groups, multi-line text) directly below another row. */
    protected fun addBlock(component: JComponent, top: Int = 2, bottom: Int = 6) {
        val constraints = GridBagConstraints()
        constraints.gridx = 0
        constraints.gridy = row
        constraints.gridwidth = 2
        constraints.weightx = 1.0
        constraints.fill = GridBagConstraints.HORIZONTAL
        constraints.insets = Insets(top, 0, bottom, 0)
        form.add(component, constraints)
        row++
    }

    fun showDialog(minWidth: Int = 540, maxHeight: Int = 760) {
        pack()
        val width = maxOf(width, minWidth)
        val height = minOf(height, maxHeight)
        setSize(width, height)
        setLocationRelativeTo(owner)
        isVisible = true
    }
}

fun infoDialog(owner: Component?, message: String, title: String = "ZeitPlaner") {
    JOptionPane.showMessageDialog(owner, message, title, JOptionPane.INFORMATION_MESSAGE)
}

fun errorDialog(owner: Component?, message: String, title: String = tr("Fehler", "Error")) {
    JOptionPane.showMessageDialog(owner, message, title, JOptionPane.ERROR_MESSAGE)
}

fun confirmDialog(owner: Component?, message: String, title: String = tr("Bestätigen", "Confirm")): Boolean =
    JOptionPane.showConfirmDialog(owner, message, title, JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION

fun chooseOpenFile(owner: Component?, title: String, extension: String? = null): File? {
    val chooser = JFileChooser()
    chooser.dialogTitle = title
    if (extension != null) {
        chooser.fileFilter = object : javax.swing.filechooser.FileFilter() {
            override fun accept(file: File): Boolean =
                file.isDirectory || file.name.lowercase().endsWith(".$extension")

            override fun getDescription(): String = "*.${extension}"
        }
    }
    return if (chooser.showOpenDialog(owner) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}

fun chooseSaveFile(owner: Component?, title: String, defaultName: String): File? {
    val chooser = JFileChooser()
    chooser.dialogTitle = title
    chooser.selectedFile = File(defaultName)
    return if (chooser.showSaveDialog(owner) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}

// ---------------------------------------------------------------------------------------------
// Generic table model and renderers
// ---------------------------------------------------------------------------------------------

class SimpleTableModel(
    private val columns: List<String>,
    private var rows: List<List<Any?>> = emptyList(),
    private val booleanColumns: Set<Int> = emptySet(),
) : AbstractTableModel() {
    override fun getRowCount(): Int = rows.size

    override fun getColumnCount(): Int = columns.size

    override fun getColumnName(column: Int): String = columns[column]

    override fun getValueAt(rowIndex: Int, columnIndex: Int): Any? = rows[rowIndex].getOrNull(columnIndex)

    override fun isCellEditable(rowIndex: Int, columnIndex: Int): Boolean = false

    override fun getColumnClass(columnIndex: Int): Class<*> =
        if (columnIndex in booleanColumns) java.lang.Boolean::class.java else Any::class.java

    fun setRows(newRows: List<List<Any?>>) {
        rows = newRows
        fireTableDataChanged()
    }
}

fun styleTable(table: JTable) {
    table.font = uiFont(13f)
    table.background = SURFACE
    table.foreground = TEXT_PRIMARY
    table.gridColor = DIVIDER
    table.rowHeight = 30
    table.showHorizontalLines = false
    table.showVerticalLines = false
    table.intercellSpacing = Dimension(0, 2)
    table.fillsViewportHeight = true
    table.autoCreateRowSorter = false
    table.selectionBackground = PRIMARY_PASTEL
    table.selectionForeground = TEXT_PRIMARY
    table.tableHeader.font = uiFont(12f, true)
    table.tableHeader.reorderingAllowed = false
    table.columnSelectionAllowed = false
}

fun paddedRenderer(
    alignment: Int = SwingConstants.LEADING,
    foregroundForRow: ((Int) -> Color?)? = null,
    bold: Boolean = false,
    tooltipForRow: ((Int) -> String?)? = null,
): DefaultTableCellRenderer = object : DefaultTableCellRenderer() {
    override fun getTableCellRendererComponent(
        table: JTable,
        value: Any?,
        isSelected: Boolean,
        hasFocus: Boolean,
        row: Int,
        column: Int,
    ): Component {
        val component = super.getTableCellRendererComponent(table, value, isSelected, false, row, column)
        if (component is JLabel) {
            component.horizontalAlignment = alignment
            component.border = EmptyBorder(0, 8, 0, 8)
            component.font = uiFont(13f, bold)
            if (!isSelected) {
                component.foreground = foregroundForRow?.invoke(row) ?: table.foreground
            }
            component.toolTipText = tooltipForRow?.invoke(row)
        }
        return component
    }
}

// ---------------------------------------------------------------------------------------------
// Labels and formatting
// ---------------------------------------------------------------------------------------------

fun Priority.label(): String = when (this) {
    Priority.LOW -> tr("Niedrig", "Low")
    Priority.MEDIUM -> tr("Mittel", "Medium")
    Priority.HIGH -> tr("Hoch", "High")
    Priority.CRITICAL -> tr("Kritisch", "Critical")
}

fun RecurrenceType.label(): String = when (this) {
    RecurrenceType.ONCE -> tr("Einmalig", "Once")
    RecurrenceType.DAILY -> tr("Täglich", "Daily")
    RecurrenceType.WEEKLY -> tr("Wöchentlich", "Weekly")
    RecurrenceType.EVERY_N_WEEKS -> tr("Alle N Wochen", "Every N weeks")
    RecurrenceType.MONTHLY -> tr("Monatlich", "Monthly")
    RecurrenceType.QUARTERLY -> tr("Quartalsweise", "Quarterly")
    RecurrenceType.YEARLY -> tr("Jährlich", "Yearly")
}

fun recurrenceText(type: RecurrenceType, nWeeks: Int): String =
    if (type == RecurrenceType.EVERY_N_WEEKS) tr("Alle $nWeeks Wochen", "Every $nWeeks weeks") else type.label()

fun PlanMode.label(): String = when (this) {
    PlanMode.PERIOD -> tr("Zeitraum prüfen", "Check period")
    PlanMode.EARLIEST -> tr("Zeitraum berechnen", "Calculate period")
}

fun TrafficLight.label(): String = when (this) {
    TrafficLight.GREEN -> tr("Realistisch", "Realistic")
    TrafficLight.YELLOW -> tr("Machbar, aber knapp", "Feasible, but tight")
    TrafficLight.RED -> tr("Unrealistisch", "Unrealistic")
}

fun TrafficLight.shortHint(): String = when (this) {
    TrafficLight.GREEN -> tr("unter 80 % Auslastung", "below 80% utilization")
    TrafficLight.YELLOW -> tr("80–100 % Auslastung", "80–100% utilization")
    TrafficLight.RED -> tr("über 100 % Auslastung", "over 100% utilization")
}

fun TrafficLight.containerColor(): Color = when (this) {
    TrafficLight.GREEN -> GREEN_BG
    TrafficLight.YELLOW -> YELLOW_BG
    TrafficLight.RED -> RED_BG
}

fun TrafficLight.contentColor(): Color = when (this) {
    TrafficLight.GREEN -> GREEN_FG
    TrafficLight.YELLOW -> YELLOW_FG
    TrafficLight.RED -> RED_FG
}

fun TrafficLight.accentColor(): Color = when (this) {
    TrafficLight.GREEN -> GREEN_ACCENT
    TrafficLight.YELLOW -> YELLOW_ACCENT
    TrafficLight.RED -> RED_ACCENT
}

fun TrafficLight.emoji(): String = when (this) {
    TrafficLight.GREEN -> "🟢"
    TrafficLight.YELLOW -> "🟡"
    TrafficLight.RED -> "🔴"
}

fun DocumentType.label(): String = when (this) {
    DocumentType.LETTER -> tr("Brief", "Letter")
    DocumentType.INVOICE -> tr("Rechnung", "Invoice")
    DocumentType.OFFICIAL -> tr("Behörde", "Official")
    DocumentType.CONTRACT -> tr("Vertrag", "Contract")
    DocumentType.NOTICE -> tr("Mitteilung", "Notice")
    DocumentType.OTHER -> tr("Sonstiges", "Other")
}

fun DocumentType.emoji(): String = when (this) {
    DocumentType.LETTER -> "✉️"
    DocumentType.INVOICE -> "🧾"
    DocumentType.OFFICIAL -> "🏛️"
    DocumentType.CONTRACT -> "📑"
    DocumentType.NOTICE -> "📢"
    DocumentType.OTHER -> "📄"
}

fun DocumentStatus.label(): String = when (this) {
    DocumentStatus.NEW -> tr("Neu", "New")
    DocumentStatus.TO_DO -> tr("Zu erledigen", "To do")
    DocumentStatus.WAITING -> tr("Wartet", "Waiting")
    DocumentStatus.DONE -> tr("Erledigt", "Done")
    DocumentStatus.ARCHIVED -> tr("Archiviert", "Archived")
}

fun GlucoseStatus.label(): String = when (this) {
    GlucoseStatus.URGENT_LOW -> tr("Kritisch niedrig", "Critically low")
    GlucoseStatus.LOW -> tr("Niedrig", "Low")
    GlucoseStatus.IN_RANGE -> tr("Im Zielbereich", "In target range")
    GlucoseStatus.HIGH -> tr("Hoch", "High")
    GlucoseStatus.URGENT_HIGH -> tr("Kritisch hoch", "Critically high")
}

fun GlucoseStatus.color(): Color = when (this) {
    GlucoseStatus.URGENT_LOW, GlucoseStatus.URGENT_HIGH -> RED_ACCENT
    GlucoseStatus.LOW, GlucoseStatus.HIGH -> YELLOW_ACCENT
    GlucoseStatus.IN_RANGE -> GREEN_ACCENT
}

fun GlucoseStatus.containerColor(): Color = when (this) {
    GlucoseStatus.URGENT_LOW, GlucoseStatus.URGENT_HIGH -> RED_BG
    GlucoseStatus.LOW, GlucoseStatus.HIGH -> YELLOW_BG
    GlucoseStatus.IN_RANGE -> GREEN_BG
}

fun GlucoseSource.label(): String = when (this) {
    GlucoseSource.MANUAL -> tr("Manuell", "Manual")
    GlucoseSource.HEALTH_CONNECT -> "Health Connect"
    GlucoseSource.CSV -> "CSV"
}

fun GlucoseTrend.arrow(): String = when (this) {
    GlucoseTrend.RISING_FAST -> "↑↑"
    GlucoseTrend.RISING -> "↗"
    GlucoseTrend.STABLE -> "→"
    GlucoseTrend.FALLING -> "↘"
    GlucoseTrend.FALLING_FAST -> "↓↓"
}

fun GlucoseTrend.label(): String = when (this) {
    GlucoseTrend.RISING_FAST -> tr("steigt stark", "rising fast")
    GlucoseTrend.RISING -> tr("steigt", "rising")
    GlucoseTrend.STABLE -> tr("stabil", "stable")
    GlucoseTrend.FALLING -> tr("fällt", "falling")
    GlucoseTrend.FALLING_FAST -> tr("fällt stark", "falling fast")
}

fun diabetesSettingsErrorText(error: DiabetesSettingsError): String = when (error) {
    DiabetesSettingsError.URGENT_LOW_RANGE ->
        tr("Die Grenze für kritisch niedrig muss zwischen 35 und 100 mg/dL liegen.", "Urgent-low threshold must be between 35 and 100 mg/dL.")
    DiabetesSettingsError.LOW_RANGE ->
        tr("Die Untergrenze des Zielbereichs muss zwischen 45 und 150 mg/dL liegen.", "Target low threshold must be between 45 and 150 mg/dL.")
    DiabetesSettingsError.HIGH_RANGE ->
        tr("Die Obergrenze des Zielbereichs muss zwischen 120 und 350 mg/dL liegen.", "Target high threshold must be between 120 and 350 mg/dL.")
    DiabetesSettingsError.URGENT_HIGH_RANGE ->
        tr("Die Grenze für kritisch hoch muss zwischen 180 und 450 mg/dL liegen.", "Urgent-high threshold must be between 180 and 450 mg/dL.")
    DiabetesSettingsError.ORDER ->
        tr("Die Grenzen müssen aufsteigend sein: kritisch niedrig < Ziel von < Ziel bis < kritisch hoch.", "Thresholds must increase: urgent low < target low < target high < urgent high.")
    DiabetesSettingsError.REPEAT_RANGE ->
        tr("Die Wiederholung muss zwischen 5 und 240 Minuten liegen.", "Repeat interval must be between 5 and 240 minutes.")
}

fun categoryErrorText(error: CategoryError): String = when (error) {
    CategoryError.EMPTY_NAME -> tr("Bitte einen Namen eingeben.", "Please enter a name.")
    CategoryError.INVALID_VALUES -> tr("Bitte Farbe (#RRGGBB), Wochenstunden und Standarddauer prüfen.", "Please check color (#RRGGBB), weekly hours, and default duration.")
    CategoryError.NOT_FOUND -> tr("Kategorie nicht gefunden.", "Category not found.")
    CategoryError.CANNOT_DELETE_DEFAULT -> tr("Standardkategorien können bearbeitet, aber nicht gelöscht werden.", "Default categories can be edited but not deleted.")
    CategoryError.CATEGORY_IN_USE -> tr("Die Kategorie wird noch von Aufgaben verwendet und kann nicht gelöscht werden.", "The category is still used by tasks and cannot be deleted.")
}

fun taskErrorText(error: TaskError): String = when (error) {
    TaskError.EMPTY_NAME -> tr("Bitte einen Aufgabennamen eingeben.", "Please enter a task name.")
    TaskError.INVALID_VALUES -> tr("Bitte Aufwand, Wiederholung, Zeitfenster und Schritte prüfen (Dauer je 5–600 Min, max. 30 Schritte).", "Please check effort, recurrence, time window, and steps (5–600 min each, max. 30 steps).")
    TaskError.CATEGORY_MISSING -> tr("Bitte eine vorhandene Kategorie wählen.", "Please choose an existing category.")
    TaskError.INVALID_WEEK_LIST -> tr("KW-Liste ist ungültig. Beispiel: 10, 12–14 (nur 1–53).", "CW list is invalid. Example: 10, 12–14 (1–53 only).")
    TaskError.NOT_FOUND -> tr("Aufgabe nicht gefunden.", "Task not found.")
    TaskError.DEPENDENCY_CYCLE -> tr("Diese Voraussetzung würde einen Kreis erzeugen. Bitte eine andere Auswahl treffen.", "This prerequisite would create a cycle. Please choose a different selection.")
}

fun routineErrorText(error: RoutineError): String = when (error) {
    RoutineError.EMPTY_NAME -> tr("Bitte einen Namen eingeben.", "Please enter a name.")
    RoutineError.INVALID_DAYS -> tr("Bitte mindestens einen Wochentag wählen.", "Please choose at least one weekday.")
    RoutineError.INVALID_VALUES -> tr("Bitte Startzeit und Dauer prüfen (Dauer 5–600 Minuten).", "Please check start time and duration (5–600 minutes).")
    RoutineError.NOT_FOUND -> tr("Routine nicht gefunden.", "Routine not found.")
}

fun documentErrorText(error: DocumentError): String = when (error) {
    DocumentError.EMPTY_TITLE -> tr("Bitte einen Titel eingeben.", "Please enter a title.")
    DocumentError.NOT_FOUND -> tr("Dokument nicht gefunden.", "Document not found.")
}

fun PlanningWarning.text(): String = when (this) {
    is PlanningWarning.NoOccurrence ->
        tr("„$taskName“ hat im Zeitraum keine Ausführung.", "“$taskName” has no occurrence in this period.")
    is PlanningWarning.AllowedWeeksOutside ->
        tr("„$taskName“ ist auf KW ${allowedWeeks.joinToString(", ")} beschränkt; keine davon liegt im Zeitraum.", "“$taskName” is limited to CW ${allowedWeeks.joinToString(", ")}; none are inside the period.")
    is PlanningWarning.TimeWindowShorterThanTask ->
        tr("„$taskName“ braucht $estimatedMinutes Min, das Zeitfenster hat nur $windowMinutes Min.", "“$taskName” needs $estimatedMinutes min, but its time window is only $windowMinutes min.")
    is PlanningWarning.ZeroCategoryCapacity ->
        tr("Kategorie „$categoryName“ hat 0 Wochenstunden und kann nichts aufnehmen.", "Category “$categoryName” has 0 weekly hours and cannot take any work.")
}

fun EarliestInfeasibleReason.text(): String = when (this) {
    EarliestInfeasibleReason.NO_TASKS -> tr("Keine offenen Aufgaben ausgewählt.", "No open tasks selected.")
    EarliestInfeasibleReason.ZERO_CAPACITY -> tr("Mindestens eine genutzte Kategorie hat 0 Wochenstunden.", "At least one used category has 0 weekly hours.")
    EarliestInfeasibleReason.WEEK_CONSTRAINTS -> tr("Die KW-Beschränkungen passen nicht in den Suchhorizont.", "The CW constraints do not fit into the search horizon.")
    EarliestInfeasibleReason.NOT_ENOUGH_CAPACITY -> tr("Auch im maximalen Zeitraum reicht die Kapazität nicht.", "Even the maximum period does not provide enough capacity.")
}

fun taskFilterLabel(filter: TaskFilter): String = when (filter) {
    TaskFilter.ALL -> tr("Alle", "All")
    TaskFilter.OPEN -> tr("Offen", "Open")
    TaskFilter.TODAY -> tr("Heute", "Today")
    TaskFilter.OVERDUE -> tr("Überfällig", "Overdue")
    TaskFilter.DONE -> tr("Erledigt", "Done")
}

fun weekdayShort(day: DayOfWeek): String = when (day) {
    DayOfWeek.MONDAY -> tr("Mo", "Mon")
    DayOfWeek.TUESDAY -> tr("Di", "Tue")
    DayOfWeek.WEDNESDAY -> tr("Mi", "Wed")
    DayOfWeek.THURSDAY -> tr("Do", "Thu")
    DayOfWeek.FRIDAY -> tr("Fr", "Fri")
    DayOfWeek.SATURDAY -> tr("Sa", "Sat")
    DayOfWeek.SUNDAY -> tr("So", "Sun")
}

fun daysMaskLabel(mask: Int): String {
    val days = DayOfWeek.entries.filter { (mask and (1 shl (it.value - 1))) != 0 }
    return if (days.isEmpty()) "–" else days.joinToString(", ") { weekdayShort(it) }
}

fun formatTimeMinute(minuteOfDay: Int): String = String.format(Locale.ROOT, "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60)

fun formatEpochDay(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("dd.MM.yyyy", uiLocale))

fun formatDateLong(date: LocalDate): String {
    val text = date.format(DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", uiLocale))
    return text.replaceFirstChar { if (it.isLowerCase()) it.titlecase(uiLocale) else it.toString() }
}

fun formatDateTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", uiLocale))

fun formatDateTimeSeconds(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss", uiLocale))

/** Relative day label for reminders and due dates ("Heute 14:00", "Morgen 09:00", else date). */
fun formatReminder(millis: Long?, now: Long = System.currentTimeMillis()): String {
    if (millis == null) return "—"
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val date = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val time = Instant.ofEpochMilli(millis).atZone(zone)
        .format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))
    return when (date) {
        today -> tr("Heute $time", "Today $time")
        today.plusDays(1) -> tr("Morgen $time", "Tomorrow $time")
        today.minusDays(1) -> tr("Gestern $time", "Yesterday $time")
        else -> "${date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy", uiLocale))} $time"
    }
}

fun formatHours(minutes: Int): String {
    val hours = minutes / 60.0
    return if (kotlin.math.abs(hours - kotlin.math.round(hours)) < 0.005) {
        "${kotlin.math.round(hours).toInt()} h"
    } else {
        String.format(uiLocale, "%.1f h", hours)
    }
}

fun formatPercent(ratio: Double): String = when {
    ratio.isInfinite() -> "∞ %"
    ratio.isNaN() -> "0 %"
    else -> String.format(Locale.ROOT, "%.0f %%", ratio * 100.0)
}

fun formatGlucoseValue(mgDl: Double, unit: GlucoseUnit): String =
    de.zeitplaner.app.domain.diabetes.GlucoseCalculator.format(mgDl, unit, withUnit = false)

fun ageText(timestamp: Long, now: Long = System.currentTimeMillis()): String {
    val minutes = ((now - timestamp) / 60_000L).coerceAtLeast(0L)
    return when {
        minutes < 1 -> tr("gerade eben", "just now")
        minutes < 60 -> tr("vor $minutes Min", "$minutes min ago")
        minutes < 1440 -> tr("vor ${minutes / 60} Std", "${minutes / 60} h ago")
        else -> tr("vor ${minutes / 1440} Tagen", "${minutes / 1440} days ago")
    }
}
