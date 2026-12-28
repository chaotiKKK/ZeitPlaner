package de.zeitplaner.desktop.ui

import de.zeitplaner.app.domain.diabetes.GlucoseAlarmDecision
import de.zeitplaner.desktop.AppInfo
import de.zeitplaner.desktop.data.DesktopStore
import de.zeitplaner.desktop.model.DTask
import de.zeitplaner.desktop.model.toDomain
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dialog
import java.awt.Dimension
import java.awt.Font
import java.awt.GraphicsEnvironment
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.Window
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.time.LocalDate
import java.time.ZoneId
import javax.swing.Box
import javax.swing.JDialog
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JMenu
import javax.swing.JMenuBar
import javax.swing.JMenuItem
import javax.swing.JPanel
import javax.swing.JTabbedPane
import javax.swing.SwingUtilities
import javax.swing.Timer
import javax.swing.border.EmptyBorder

/** Main window with eight tabs, tray icon, task reminders, and glucose alarm dialogs. */
class MainFrame(
    private val store: DesktopStore,
    private val restartArguments: List<String> = emptyList(),
) : JFrame(baseTitle()) {

    private lateinit var tabs: JTabbedPane
    private lateinit var todayPanel: TodayPanel
    private lateinit var tasksPanel: TasksPanel
    private lateinit var plannerPanel: PlannerPanel
    private lateinit var routinesPanel: RoutinesPanel
    private lateinit var diabetesPanel: DiabetesPanel
    private lateinit var documentsPanel: DocumentsPanel
    private lateinit var behoerdenpostPanel: BehoerdenpostPanel
    private lateinit var settingsPanel: SettingsPanel

    private var trayIcon: TrayIcon? = null
    private var trayHintShown = false
    private var alarmDialogOpen = false
    private var reminderDialogOpen = false
    private var activeReminderDialog: JDialog? = null
    private var activeReminderTaskId: Long? = null
    private var activeGlucoseDialog: JDialog? = null
    private var activeGlucoseDecision: GlucoseAlarmDecision? = null
    private var refreshing = false
    private var lastDay: LocalDate = LocalDate.now()
    private val tickTimer = Timer(15_000) { tick() }

    init {
        defaultCloseOperation = DO_NOTHING_ON_CLOSE
        minimumSize = Dimension(1024, 700)
        setSize(1280, 820)
        setLocationRelativeTo(null)
        iconImage = appIconImage(64)

        buildTabs()
        setupTray()
        setupMenuBar()

        store.addListener {
            SwingUtilities.invokeLater { refreshAll() }
        }
        addWindowListener(object : WindowAdapter() {
            override fun windowClosing(e: WindowEvent?) {
                if (trayIcon != null) hideToTray() else exitApp()
            }
        })

        refreshAll()
        settingsPanel.maybeAutoCheck()
        tickTimer.start()
    }

    private fun buildTabs() {
        tabs = JTabbedPane().apply {
            font = uiFont(13f, true)
            border = EmptyBorder(8, 10, 8, 10)
            background = BG_COLOR
        }
        todayPanel = TodayPanel(store) { index -> tabs.selectedIndex = index }
        tasksPanel = TasksPanel(store)
        plannerPanel = PlannerPanel(store)
        routinesPanel = RoutinesPanel(store)
        diabetesPanel = DiabetesPanel(store) { decision -> handleAlarmDecision(decision) }
        documentsPanel = DocumentsPanel(store)
        behoerdenpostPanel = BehoerdenpostPanel(store)
        settingsPanel = SettingsPanel(
            store = store,
            onThemeChange = { dark -> applyTheme(dark) },
            onUpdateAvailable = { version ->
                runCatching {
                    trayIcon?.displayMessage(
                        tr("Update verfügbar", "Update available"),
                        tr(
                            "ZeitPlaner $version ist verfügbar. In den Einstellungen herunterladen und installieren.",
                            "ZeitPlaner $version is available. Download and install it in Settings.",
                        ),
                        TrayIcon.MessageType.INFO,
                    )
                }
            },
            onExitForUpdate = { exitApp() },
            restartArguments = restartArguments,
        )
        tabs.addTab(tr("Heute", "Today"), todayPanel)
        tabs.addTab(tr("Aufgaben", "Tasks"), tasksPanel)
        tabs.addTab(tr("Planer", "Planner"), plannerPanel)
        tabs.addTab(tr("Alltag", "Routines"), routinesPanel)
        tabs.addTab(tr("Diabetes", "Diabetes"), diabetesPanel)
        tabs.addTab(tr("Post", "Mail"), documentsPanel)
        tabs.addTab(tr("Amtspost", "Authorities"), behoerdenpostPanel)
        tabs.addTab(tr("Einstellungen", "Settings"), settingsPanel)
        contentPane.removeAll()
        contentPane.background = BG_COLOR
        contentPane.add(tabs, BorderLayout.CENTER)
        contentPane.revalidate()
        contentPane.repaint()
    }

    /** Switches FlatLaf light/dark, rebuilds all panels, and reopens modeless alert dialogs. */
    private fun applyTheme(dark: Boolean) {
        val selected = if (::tabs.isInitialized) tabs.selectedIndex else 7
        val reminderTaskId = activeReminderTaskId
        val glucoseDecision = activeGlucoseDecision
        activeReminderDialog?.let { dialog ->
            activeReminderDialog = null
            activeReminderTaskId = null
            reminderDialogOpen = false
            dialog.dispose()
        }
        activeGlucoseDialog?.let { dialog ->
            activeGlucoseDialog = null
            activeGlucoseDecision = null
            alarmDialogOpen = false
            dialog.dispose()
        }
        applyLookAndFeel(dark)
        buildTabs()
        tabs.selectedIndex = selected.coerceIn(0, tabs.tabCount - 1)
        setupMenuBar()
        refreshAll()
        if (glucoseDecision != null && glucoseDecision.shouldNotify) {
            showGlucoseAlarmDialog(glucoseDecision)
        }
        if (reminderTaskId != null) {
            store.data.tasks.firstOrNull { it.id == reminderTaskId && it.isReminderActive }?.let { showTaskReminderDialog(it) }
        }
    }

    private fun setupMenuBar() {
        val menuBar = JMenuBar()
        val fileMenu = JMenu(tr("Datei", "File"))
        val hideItem = JMenuItem(tr("In den Infobereich ausblenden", "Hide to notification area"))
        hideItem.isEnabled = trayIcon != null
        hideItem.addActionListener { hideToTray() }
        fileMenu.add(hideItem)
        fileMenu.addSeparator()
        val exitItem = JMenuItem(tr("Beenden", "Exit"))
        exitItem.addActionListener { exitApp() }
        fileMenu.add(exitItem)
        menuBar.add(fileMenu)
        jMenuBar = menuBar
    }

    private fun setupTray() {
        if (GraphicsEnvironment.isHeadless() || !SystemTray.isSupported()) return
        try {
            val popup = PopupMenu()
            val openItem = MenuItem(tr("Öffnen", "Open"))
            openItem.addActionListener { SwingUtilities.invokeLater { showMainWindow() } }
            popup.add(openItem)
            popup.addSeparator()
            val exitItem = MenuItem(tr("Beenden", "Exit"))
            exitItem.addActionListener { SwingUtilities.invokeLater { exitApp() } }
            popup.add(exitItem)

            val icon = TrayIcon(appIconImage(64), "ZeitPlaner ${AppInfo.VERSION}", popup)
            icon.isImageAutoSize = true
            icon.addActionListener { SwingUtilities.invokeLater { showMainWindow() } }
            SystemTray.getSystemTray().add(icon)
            trayIcon = icon
        } catch (_: Exception) {
            trayIcon = null
        }
    }

    private fun showMainWindow() {
        isVisible = true
        extendedState = extendedState and NORMAL.inv()
        toFront()
        requestFocus()
        refreshAll()
    }

    private fun hideToTray() {
        val tray = trayIcon
        if (tray == null) {
            exitApp()
            return
        }
        isVisible = false
        if (!trayHintShown) {
            trayHintShown = true
            runCatching {
                tray.displayMessage(
                    tr("ZeitPlaner läuft weiter", "ZeitPlaner keeps running"),
                    tr(
                        "Die App ist jetzt im Infobereich. Erinnerungen und Glukose-Alarme bleiben aktiv, solange sie läuft. Beenden über das Symbol im Infobereich.",
                        "The app is now in the notification area. Reminders and glucose alarms stay active while it runs. Exit via the notification area icon.",
                    ),
                    TrayIcon.MessageType.INFO,
                )
            }
        }
    }

    private fun exitApp() {
        tickTimer.stop()
        trayIcon?.let { tray -> runCatching { SystemTray.getSystemTray().remove(tray) } }
        trayIcon = null
        dispose()
        System.exit(0)
    }

    fun refreshAll() {
        if (refreshing) return
        refreshing = true
        try {
            todayPanel.refreshData()
            tasksPanel.refreshData()
            plannerPanel.refreshData()
            routinesPanel.refreshData()
            diabetesPanel.refreshData()
            documentsPanel.refreshData()
            behoerdenpostPanel.refreshData()
            settingsPanel.refreshData()
        } finally {
            refreshing = false
        }
    }

    private fun tick() {
        if (refreshing) return
        runCatching { settingsPanel.maybeAutoCheck() }
        val today = LocalDate.now()
        if (today != lastDay) {
            lastDay = today
            refreshAll()
        }
        if (alarmDialogOpen || reminderDialogOpen) return
        val now = System.currentTimeMillis()
        val decision = runCatching { store.evaluateGlucoseAlarm(now) }.getOrNull()
        if (decision != null) {
            if (decision.shouldNotify) {
                showGlucoseAlarmDialog(decision)
                return
            }
        }
        val due = runCatching { store.dueTaskReminders(now) }.getOrNull().orEmpty()
        for (task in due) {
            val fired = runCatching { store.fireTaskReminder(task.id, now) }.getOrNull() ?: continue
            showTaskReminderDialog(fired)
            break
        }
    }

    private fun handleAlarmDecision(decision: GlucoseAlarmDecision) {
        if (decision.shouldNotify && !alarmDialogOpen) {
            showGlucoseAlarmDialog(decision)
        }
    }

    private fun showGlucoseAlarmDialog(decision: GlucoseAlarmDecision) {
        val status = decision.alertLevel ?: return
        if (alarmDialogOpen) return
        alarmDialogOpen = true
        val settings = store.data.glucoseSettings.toDomain()
        val latest = store.latestReading()
        val color = status.color()

        val dialog = JDialog(this, tr("Glukose-Alarm", "Glucose alarm"), false)
        dialog.isAlwaysOnTop = true
        dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
        val root = JPanel(BorderLayout(0, 12)).apply {
            background = SURFACE
            border = EmptyBorder(18, 20, 14, 20)
        }
        val header = JLabel(
            when (status) {
                de.zeitplaner.app.domain.diabetes.GlucoseStatus.URGENT_LOW ->
                    tr("DRINGEND: Glukose zu niedrig", "URGENT: glucose too low")
                de.zeitplaner.app.domain.diabetes.GlucoseStatus.LOW ->
                    tr("Glukose niedrig", "Glucose low")
                de.zeitplaner.app.domain.diabetes.GlucoseStatus.URGENT_HIGH ->
                    tr("DRINGEND: Glukose zu hoch", "URGENT: glucose too high")
                de.zeitplaner.app.domain.diabetes.GlucoseStatus.HIGH ->
                    tr("Glukose hoch", "Glucose high")
                else -> status.label()
            },
        ).apply {
            font = uiFont(20f, true)
            foreground = color
        }
        root.add(header, BorderLayout.NORTH)
        val body = JPanel().apply {
            layout = javax.swing.BoxLayout(this, javax.swing.BoxLayout.Y_AXIS)
            isOpaque = false
        }
        val valueLabel = JLabel(
            if (latest != null) {
                "${formatGlucoseValue(latest.valueMgDl, settings.unit)} ${settings.unit.symbol} · ${status.label()}"
            } else {
                status.label()
            },
        ).apply {
            font = uiFont(30f, true)
            foreground = color
            alignmentX = LEFT_ALIGNMENT
        }
        body.add(valueLabel)
        body.add(Box.createVerticalStrut(6))
        if (latest != null) {
            body.add(
                JLabel(
                    tr(
                        "Gemessen: ${formatDateTimeSeconds(latest.timestamp)} · Quelle: ${latest.source.label()}",
                        "Measured: ${formatDateTimeSeconds(latest.timestamp)} · Source: ${latest.source.label()}",
                    ),
                ).apply {
                    font = uiFont(12.5f)
                    foreground = TEXT_SECONDARY
                    alignmentX = LEFT_ALIGNMENT
                },
            )
            if (latest.note.isNotBlank()) {
                body.add(
                    JLabel(tr("Notiz: ${latest.note}", "Note: ${latest.note}")).apply {
                        font = uiFont(12.5f)
                        foreground = TEXT_SECONDARY
                        alignmentX = LEFT_ALIGNMENT
                    },
                )
            }
        }
        body.add(Box.createVerticalStrut(8))
        val warning = JLabel(
            "<html><body style='width:380px'>" + tr(
                "Kein Medizinprodukt. Prüfe den Wert mit deinem Blutzuckermessgerät und handle nach deinem persönlichen Plan. " +
                    "Der Alarm wiederholt sich nach ${settings.repeatMinutes} Minuten, solange der Wert im Alarmbereich bleibt.",
                "Not a medical device. Verify the value with your blood glucose meter and act according to your personal plan. " +
                    "The alarm repeats after ${settings.repeatMinutes} minutes while the value stays in the alarm range.",
            ) + "</body></html>",
        ).apply {
            font = uiFont(12f)
            foreground = TEXT_SECONDARY
            alignmentX = LEFT_ALIGNMENT
        }
        body.add(warning)
        root.add(body, BorderLayout.CENTER)

        val buttons = JPanel(java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 8, 0)).apply { isOpaque = false }
        buttons.add(secondaryButton(tr("Später", "Later")) { dialog.dispose() })
        buttons.add(primaryButton(tr("Bestätigen", "Acknowledge")) {
            store.acknowledgeGlucoseAlarm()
            dialog.dispose()
        })
        root.add(buttons, BorderLayout.SOUTH)
        dialog.contentPane = root
        activeGlucoseDialog = dialog
        activeGlucoseDecision = decision
        dialog.addWindowListener(object : WindowAdapter() {
            override fun windowClosed(e: WindowEvent?) {
                if (activeGlucoseDialog === dialog) {
                    activeGlucoseDialog = null
                    activeGlucoseDecision = null
                    alarmDialogOpen = false
                }
            }
        })
        dialog.pack()
        dialog.setSize(maxOf(dialog.width, 460), dialog.height)
        dialog.setLocationRelativeTo(this)
        dialog.isVisible = true

        runCatching {
            trayIcon?.displayMessage(
                tr("Glukose-Alarm: ${status.label()}", "Glucose alarm: ${status.label()}"),
                if (latest != null) {
                    "${formatGlucoseValue(latest.valueMgDl, settings.unit)} ${settings.unit.symbol} · ${formatDateTimeSeconds(latest.timestamp)}"
                } else {
                    status.label()
                },
                TrayIcon.MessageType.WARNING,
            )
        }
    }

    private fun showTaskReminderDialog(task: DTask) {
        if (reminderDialogOpen) return
        reminderDialogOpen = true
        val category = store.data.categories.firstOrNull { it.id == task.categoryId }

        val dialog = JDialog(this, tr("Erinnerung", "Reminder"), false)
        dialog.isAlwaysOnTop = true
        dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
        val root = JPanel(BorderLayout(0, 12)).apply {
            background = SURFACE
            border = EmptyBorder(18, 20, 14, 20)
        }
        val top = JPanel().apply {
            layout = javax.swing.BoxLayout(this, javax.swing.BoxLayout.Y_AXIS)
            isOpaque = false
        }
        val badgeLabel = JLabel(tr("Erinnerung fällig", "Reminder due")).apply {
            isOpaque = true
            background = YELLOW_BG
            foreground = YELLOW_FG
            font = uiFont(12f, true)
            border = EmptyBorder(3, 8, 3, 8)
            alignmentX = LEFT_ALIGNMENT
        }
        top.add(badgeLabel)
        top.add(Box.createVerticalStrut(8))
        top.add(
            JLabel(task.name).apply {
                font = uiFont(19f, true)
                foreground = TEXT_PRIMARY
                alignmentX = LEFT_ALIGNMENT
            },
        )
        top.add(Box.createVerticalStrut(4))
        val details = buildString {
            if (category != null) append("${category.icon} ${category.name} · ")
            append(tr("${task.estimatedMinutes} Min", "${task.estimatedMinutes} min"))
            append(" · ").append(task.priority.label())
            if (task.recurrence != de.zeitplaner.app.domain.model.RecurrenceType.ONCE) {
                append(" · ").append(recurrenceText(task.recurrence, task.recurrenceNWeeks))
            }
            append(tr(" · Stufe ${task.escalationLevel}", " · level ${task.escalationLevel}"))
        }
        top.add(
            JLabel(details).apply {
                font = uiFont(12.5f)
                foreground = TEXT_SECONDARY
                alignmentX = LEFT_ALIGNMENT
            },
        )
        if (task.description.isNotBlank()) {
            top.add(Box.createVerticalStrut(8))
            top.add(
                JLabel("<html><body style='width:380px'>${escapeHtml(task.description.take(400))}</body></html>").apply {
                    font = uiFont(13f)
                    foreground = TEXT_PRIMARY
                    alignmentX = LEFT_ALIGNMENT
                },
            )
        }
        if (task.tags.isNotEmpty()) {
            top.add(Box.createVerticalStrut(6))
            top.add(
                JLabel(task.tags.joinToString(" ") { "#$it" }).apply {
                    font = uiFont(12f)
                    foreground = PRIMARY
                    alignmentX = LEFT_ALIGNMENT
                },
            )
        }
        root.add(top, BorderLayout.CENTER)

        val buttons = JPanel(java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 8, 0)).apply { isOpaque = false }
        buttons.add(secondaryButton(tr("Schließen", "Close")) { dialog.dispose() })
        buttons.add(secondaryButton(tr("Später erinnern", "Remind later")) {
            store.snoozeTaskReminder(task.id)
            dialog.dispose()
        })
        buttons.add(primaryButton(tr("Erledigt", "Done")) {
            if (task.recurrence == de.zeitplaner.app.domain.model.RecurrenceType.ONCE) {
                store.setTaskCompleted(task.id, true)
            } else {
                store.completeTask(task.id)
            }
            dialog.dispose()
        })
        root.add(buttons, BorderLayout.SOUTH)
        dialog.contentPane = root
        activeReminderDialog = dialog
        activeReminderTaskId = task.id
        dialog.addWindowListener(object : WindowAdapter() {
            override fun windowClosed(e: WindowEvent?) {
                if (activeReminderDialog === dialog) {
                    activeReminderDialog = null
                    activeReminderTaskId = null
                    reminderDialogOpen = false
                }
            }
        })
        dialog.pack()
        dialog.setSize(maxOf(dialog.width, 460), dialog.height)
        dialog.setLocationRelativeTo(this)
        dialog.isVisible = true

        runCatching {
            trayIcon?.displayMessage(
                tr("Erinnerung: ${task.name}", "Reminder: ${task.name}"),
                tr("Jetzt fällig – ZeitPlaner öffnen.", "Due now – open ZeitPlaner."),
                TrayIcon.MessageType.INFO,
            )
        }
    }

    private fun escapeHtml(text: String): String =
        text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>")

    companion object {
        fun baseTitle(): String = tr("ZeitPlaner ${AppInfo.VERSION} (Windows)", "ZeitPlaner ${AppInfo.VERSION} (Windows)")
    }
}
