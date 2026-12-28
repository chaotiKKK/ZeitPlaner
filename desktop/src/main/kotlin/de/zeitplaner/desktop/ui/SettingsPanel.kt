package de.zeitplaner.desktop.ui

import de.zeitplaner.desktop.AppInfo
import de.zeitplaner.desktop.data.CategoryError
import de.zeitplaner.desktop.data.DesktopStore
import de.zeitplaner.desktop.model.DCategory
import de.zeitplaner.desktop.update.AvailableUpdate
import de.zeitplaner.desktop.update.DownloadResult
import de.zeitplaner.desktop.update.StagedUpdate
import de.zeitplaner.desktop.update.UpdateCheckResult
import de.zeitplaner.desktop.update.UpdateService
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Desktop
import java.awt.Dimension
import java.awt.Window
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.nio.file.Files
import java.nio.file.Path
import javax.swing.Box
import javax.swing.JFileChooser
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JTable
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.SwingConstants
import javax.swing.SwingUtilities
import javax.swing.SwingWorker
import javax.swing.border.EmptyBorder
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener
import kotlin.math.roundToInt

/** Settings: categories, quiet hours, data folder/backup and info about the Windows version. */
class SettingsPanel(
    private val store: DesktopStore,
    private val onThemeChange: (Boolean) -> Unit = {},
    private val onUpdateAvailable: (String) -> Unit = {},
    private val onExitForUpdate: () -> Unit = {},
    private val restartArguments: List<String> = emptyList(),
) : JPanel(BorderLayout()) {

    private val columns = listOf(
        tr("Kategorie", "Category"),
        tr("Farbe", "Color"),
        tr("Wochenstunden", "Weekly hours"),
        tr("Standarddauer", "Default duration"),
        tr("Art", "Kind"),
    )
    private val categoryModel = SimpleTableModel(columns)
    private val categoryTable = JTable(categoryModel)
    private var categoryRowIds: List<Long> = emptyList()
    private val quietBox = checkBox(tr("Ruhezeiten für Aufgaben-Erinnerungen aktiv", "Enable quiet hours for task reminders"))
    private val quietStart = TimeField(22 * 60)
    private val quietEnd = TimeField(7 * 60)
    private val quietStatus = mutedLabel(" ")
    private val darkModeBox = checkBox(tr("Dunkelmodus aktivieren", "Enable dark mode"))
    private val appearanceStatus = mutedLabel(" ")
    private val dataPathLabel = bodyLabel("")
    private val backupStatus = mutedLabel(" ")
    private val autoUpdateBox = checkBox(tr("Automatisch nach Updates suchen (höchstens einmal täglich)", "Check for updates automatically (at most once a day)"))
    private val updateStatus = mutedLabel(" ")
    private val checkUpdateButton = secondaryButton(tr("Jetzt nach Updates suchen", "Check for updates now")) { checkForUpdates(manual = true) }
    private val installUpdateButton = primaryButton(tr("Update herunterladen und installieren", "Download and install update")) { installUpdate() }.apply { isEnabled = false }
    private var availableUpdate: AvailableUpdate? = null
    private var stagedUpdate: StagedUpdate? = null
    private var updateBusy = false
    private val wrapper = vBox()

    init {
        background = BG_COLOR
        val page = pagePanel(
            tr("Einstellungen", "Settings"),
            tr("Kategorien, Darstellung, Ruhezeiten, Updates, lokale Daten und Hinweise zur Windows-Version.", "Categories, appearance, quiet hours, updates, local data, and notes about the Windows version."),
        )
        wrapper.border = EmptyBorder(0, 0, 16, 0)

        // Categories card
        val categoriesCard = CardPanel(14)
        val catInner = vBox()
        val catHeader = JPanel(BorderLayout()).apply { isOpaque = false }
        catHeader.add(headingLabel(tr("Kategorien", "Categories")), BorderLayout.WEST)
        val catActions = hBox(8)
        catActions.add(primaryButton(tr("Neue Kategorie", "New category")) { openCategoryEditor(null) })
        catActions.add(secondaryButton(tr("Bearbeiten", "Edit")) { withSelectedCategory { openCategoryEditor(it) } })
        catActions.add(dangerButton(tr("Löschen", "Delete")) { withSelectedCategory { deleteCategory(it) } })
        catHeader.add(catActions, BorderLayout.EAST)
        catInner.add(catHeader)
        catInner.add(Box.createVerticalStrut(8))
        styleTable(categoryTable)
        categoryTable.setDefaultRenderer(Any::class.java, paddedRenderer())
        categoryTable.columnModel.getColumn(0).apply {
            preferredWidth = 210
            cellRenderer = paddedRenderer(bold = true)
        }
        categoryTable.columnModel.getColumn(1).preferredWidth = 90
        categoryTable.columnModel.getColumn(2).apply {
            preferredWidth = 110
            cellRenderer = paddedRenderer(SwingConstants.RIGHT)
        }
        categoryTable.columnModel.getColumn(3).apply {
            preferredWidth = 120
            cellRenderer = paddedRenderer(SwingConstants.RIGHT)
        }
        categoryTable.columnModel.getColumn(4).preferredWidth = 90
        categoryTable.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (!SwingUtilities.isLeftMouseButton(e) || e.clickCount != 2) return
                val row = categoryTable.rowAtPoint(e.point)
                val id = categoryRowIds.getOrNull(row) ?: return
                store.data.categories.firstOrNull { it.id == id }?.let { openCategoryEditor(it) }
            }
        })
        val catScroll = scroll(categoryTable)
        catScroll.preferredSize = Dimension(600, 210)
        catInner.add(catScroll)
        catInner.add(Box.createVerticalStrut(6))
        catInner.add(
            mutedLabel(
                tr(
                    "Wochenstunden = Kapazität pro Woche für den Planer. Standardkategorien sind editierbar, aber nicht löschbar; eigene Kategorien nur löschbar, wenn keine Aufgabe sie nutzt.",
                    "Weekly hours = capacity per week for the planner. Default categories are editable but not deletable; custom categories can be deleted only when no task uses them.",
                ),
            ),
        )
        categoriesCard.add(catInner, BorderLayout.NORTH)
        wrapper.add(categoriesCard)
        wrapper.add(Box.createVerticalStrut(12))

        // Quiet hours card
        val quietCard = CardPanel(14)
        val quietInner = vBox()
        quietInner.add(headingLabel(tr("Ruhezeiten", "Quiet hours")))
        quietInner.add(Box.createVerticalStrut(8))
        quietInner.add(quietBox)
        quietInner.add(Box.createVerticalStrut(6))
        quietInner.add(hBox(8, bodyLabel(tr("Von", "From")), quietStart, bodyLabel(tr("bis", "to")), quietEnd))
        quietInner.add(Box.createVerticalStrut(4))
        quietInner.add(
            mutedLabel(
                tr(
                    "Fällige Aufgaben-Erinnerungen werden während der Ruhezeit nicht angezeigt; sie bleiben offen und erscheinen danach. Glukose-Alarme sind davon nicht betroffen.",
                    "Due task reminders are not shown during quiet hours; they stay pending and appear afterwards. Glucose alarms are not affected.",
                ),
            ),
        )
        quietInner.add(Box.createVerticalStrut(8))
        quietInner.add(
            hBox(
                10,
                primaryButton(tr("Ruhezeiten speichern", "Save quiet hours")) { saveQuietHours() },
                quietStatus,
            ),
        )
        quietCard.add(quietInner, BorderLayout.NORTH)
        wrapper.add(quietCard)
        wrapper.add(Box.createVerticalStrut(12))

        // Appearance card
        val appearanceCard = CardPanel(14)
        val appearanceInner = vBox()
        appearanceInner.add(headingLabel(tr("Darstellung", "Appearance")))
        appearanceInner.add(Box.createVerticalStrut(8))
        appearanceInner.add(darkModeBox)
        appearanceInner.add(Box.createVerticalStrut(4))
        appearanceInner.add(
            mutedLabel(
                tr(
                    "Dunkle Oberfläche für alle Bereiche der Windows-App. Die Einstellung wird in der lokalen JSON-Datei gespeichert und beim nächsten Start wieder angewendet.",
                    "Dark interface for all areas of the Windows app. The setting is stored in the local JSON file and applied again on the next start.",
                ),
            ),
        )
        appearanceInner.add(Box.createVerticalStrut(8))
        appearanceInner.add(
            hBox(
                10,
                primaryButton(tr("Darstellung speichern", "Save appearance")) { saveAppearance() },
                appearanceStatus,
            ),
        )
        appearanceCard.add(appearanceInner, BorderLayout.NORTH)
        wrapper.add(appearanceCard)
        wrapper.add(Box.createVerticalStrut(12))

        // Updates card
        val updateCard = CardPanel(14)
        val updateInner = vBox()
        updateInner.add(headingLabel(tr("Updates", "Updates")))
        updateInner.add(Box.createVerticalStrut(6))
        updateInner.add(
            mutedLabel(
                tr(
                    "Die Windows-App prüft höchstens einmal täglich über die öffentliche GitHub-API, ob eine neue Version verfügbar ist. Dabei werden keine ZeitPlaner-Daten, sondern nur übliche Verbindungsdaten (z. B. IP-Adresse) an GitHub übertragen. Nur der Download des Update-Pakets von GitHub nutzt das Internet; alle ZeitPlaner-Daten bleiben lokal. Android-Updates werden automatisch über Google Play installiert.",
                    "The Windows app checks the public GitHub API at most once a day for a newer version. No ZeitPlaner data is sent; only standard connection data (for example IP address) reaches GitHub. Only downloading the update package from GitHub uses the internet; all ZeitPlaner data stays local. Android updates are installed automatically by Google Play.",
                ),
            ),
        )
        updateInner.add(Box.createVerticalStrut(8))
        updateInner.add(autoUpdateBox)
        autoUpdateBox.addActionListener {
            val enabled = autoUpdateBox.isSelected
            if (store.data.settings.autoUpdateCheck != enabled) {
                store.saveAppSettings(store.data.settings.copy(autoUpdateCheck = enabled))
            }
        }
        updateInner.add(Box.createVerticalStrut(8))
        updateInner.add(hBox(10, checkUpdateButton, installUpdateButton))
        updateInner.add(Box.createVerticalStrut(4))
        updateInner.add(updateStatus)
        updateCard.add(updateInner, BorderLayout.NORTH)
        wrapper.add(updateCard)
        wrapper.add(Box.createVerticalStrut(12))

        // Data card
        val dataCard = CardPanel(14)
        val dataInner = vBox()
        dataInner.add(headingLabel(tr("Daten & Sicherung", "Data & backup")))
        dataInner.add(Box.createVerticalStrut(6))
        dataInner.add(mutedLabel(tr("Datenordner", "Data folder")))
        dataPathLabel.font = uiFont(12.5f, true)
        dataPathLabel.foreground = TEXT_PRIMARY
        dataInner.add(dataPathLabel)
        dataInner.add(Box.createVerticalStrut(4))
        dataInner.add(
            mutedLabel(
                tr(
                    "Alle Daten bleiben lokal auf diesem PC (JSON-Datei, keine Cloud, kein Konto). Nur die optionale Update-Prüfung und der Update-Download nutzen GitHub; die Android-Datenbank wird nicht übernommen.",
                    "All data stays local on this PC (JSON file, no cloud, no account). Only the optional update check and update download use GitHub; the Android database is not imported.",
                ),
            ),
        )
        dataInner.add(Box.createVerticalStrut(8))
        val dataButtons = hBox(8)
        dataButtons.add(secondaryButton(tr("Datenordner öffnen", "Open data folder")) { openDataFolder() })
        dataButtons.add(secondaryButton(tr("Sicherung exportieren…", "Export backup…")) { exportBackup() })
        dataButtons.add(secondaryButton(tr("Sicherung importieren…", "Import backup…")) { importBackup() })
        dataInner.add(dataButtons)
        dataInner.add(Box.createVerticalStrut(4))
        dataInner.add(backupStatus)
        dataCard.add(dataInner, BorderLayout.NORTH)
        wrapper.add(dataCard)
        wrapper.add(Box.createVerticalStrut(12))

        // About card
        val aboutCard = CardPanel(14)
        val aboutInner = vBox()
        aboutInner.add(headingLabel(tr("Über ZeitPlaner (Windows)", "About ZeitPlaner (Windows)")))
        aboutInner.add(Box.createVerticalStrut(6))
        val aboutText = JTextArea(
            tr(
                "ZeitPlaner ${AppInfo.VERSION} für Windows – lokale Zeit- und Selbstmanagement-App.\n\n" +
                    "Enthalten: Heute-Übersicht, Aufgaben mit Wiederholung, Filtern, Erinnerungen (nur solange ZeitPlaner läuft oder im Infobereich bleibt), Aufgabenschritten und Abhängigkeiten, " +
                    "Jahresplaner, Planen Modus A/B, Alltag/Routinen mit Check-ins, Diabetes-Tagebuch mit manueller Eingabe, CSV-Import/-Export, Auswertung und Schwellenwert-Alarmen, " +
                    "Post/Dokumente mit Fälligkeiten und lokaler Dateiverknüpfung, Kategorien, Ruhezeiten, Dunkelmodus, JSON-Sicherung und Updates über GitHub.\n\n" +
                    "Nur in der Android-App enthalten: Health-Connect-Anbindung, Kamera-Scan und OCR, Standort-Geofence, Sprachsteuerung, Vollbild-/Overlay-Erinnerungen und Sprachansage (TTS). " +
                    "Die Windows-Version ist kein Medizinprodukt und kein zugelassenes CGM-Alarmsystem.\n\n" +
                    "Lizenz: MIT (Code). Verwendete Bibliotheken: Kotlin, kotlinx.serialization (Apache 2.0), FlatLaf (Apache 2.0), OpenJDK-Laufzeit (GPLv2 mit Classpath Exception).",
                "ZeitPlaner ${AppInfo.VERSION} for Windows – local time and self-management app.\n\n" +
                    "Included: Today overview, tasks with recurrence, filters, reminders (only while ZeitPlaner is running or stays in the notification area), task steps, and dependencies, " +
                    "year planner, planning Mode A/B, routines with check-ins, diabetes diary with manual entry, CSV import/export, evaluation, and threshold alarms, " +
                    "mail/documents with due dates and local file links, categories, quiet hours, dark mode, JSON backup, and updates via GitHub.\n\n" +
                    "Android app only: Health Connect integration, camera scan and OCR, location geofence, voice control, full-screen/overlay reminders, and voice output (TTS). " +
                    "The Windows version is not a medical device and not an approved CGM alarm system.\n\n" +
                    "License: MIT (code). Libraries used: Kotlin, kotlinx.serialization (Apache 2.0), FlatLaf (Apache 2.0), OpenJDK runtime (GPLv2 with Classpath Exception).",
            ),
        ).apply {
            isEditable = false
            lineWrap = true
            wrapStyleWord = true
            font = uiFont(12.5f)
            foreground = TEXT_SECONDARY
            background = SURFACE
            border = EmptyBorder(0, 0, 0, 0)
            preferredSize = Dimension(600, 170)
        }
        aboutInner.add(aboutText)
        aboutCard.add(aboutInner, BorderLayout.NORTH)
        wrapper.add(aboutCard)
        wrapper.add(Box.createVerticalStrut(12))

        val scrollWrapper = JPanel(BorderLayout()).apply {
            background = BG_COLOR
            add(wrapper, BorderLayout.NORTH)
        }
        page.add(scroll(scrollWrapper), BorderLayout.CENTER)
        add(page, BorderLayout.CENTER)
    }

    private fun selectedCategory(): DCategory? {
        val row = categoryTable.selectedRow
        if (row < 0) return null
        val id = categoryRowIds.getOrNull(row) ?: return null
        return store.data.categories.firstOrNull { it.id == id }
    }

    private fun withSelectedCategory(action: (DCategory) -> Unit) {
        val category = selectedCategory()
        if (category == null) {
            infoDialog(this, tr("Bitte zuerst eine Kategorie in der Tabelle auswählen.", "Please select a category in the table first."))
        } else {
            action(category)
        }
    }

    private fun openCategoryEditor(category: DCategory?) {
        CategoryEditDialog(SwingUtilities.getWindowAncestor(this), store, category).showDialog()
    }

    private fun deleteCategory(category: DCategory) {
        if (!confirmDialog(this, tr("Kategorie „${category.name}“ wirklich löschen?", "Really delete category “${category.name}”?"), tr("Kategorie löschen", "Delete category"))) return
        val error = store.deleteCategory(category.id)
        if (error != null) {
            errorDialog(this, categoryErrorText(error))
        }
    }

    private fun saveQuietHours() {
        val start = quietStart.minutesOfDay
        val end = quietEnd.minutesOfDay
        if (quietBox.isSelected && start == end) {
            errorDialog(this, tr("Beginn und Ende der Ruhezeit dürfen nicht gleich sein (oder Ruhezeit ausschalten).", "Start and end of quiet hours must differ (or disable quiet hours)."))
            return
        }
        val current = store.data.settings
        store.saveAppSettings(
            current.copy(
                quietHoursEnabled = quietBox.isSelected,
                quietStartMinute = start,
                quietEndMinute = end,
            ),
        )
        quietStatus.text = tr("Gespeichert.", "Saved.")
    }

    private fun saveAppearance() {
        val dark = darkModeBox.isSelected
        store.saveAppSettings(store.data.settings.copy(darkMode = dark))
        appearanceStatus.text = tr("Gespeichert.", "Saved.")
        onThemeChange(dark)
    }

    /** Runs a quiet update check on startup if enabled and not checked within the last 24 hours. */
    fun maybeAutoCheck() {
        val settings = store.data.settings
        if (!settings.autoUpdateCheck) return
        val now = System.currentTimeMillis()
        val last = settings.lastUpdateCheckAt
        if (last > 0 && now >= last && now - last < AppInfo.UPDATE_CHECK_INTERVAL_MS) return
        checkForUpdates(manual = false)
    }

    private fun checkForUpdates(manual: Boolean) {
        if (updateBusy) return
        updateBusy = true
        checkUpdateButton.isEnabled = false
        installUpdateButton.isEnabled = false
        updateStatus.text = tr("Suche nach Updates…", "Checking for updates…")
        object : SwingWorker<UpdateCheckResult, Unit>() {
            override fun doInBackground(): UpdateCheckResult = UpdateService.checkForUpdates(AppInfo.VERSION)

            override fun done() {
                updateBusy = false
                checkUpdateButton.isEnabled = true
                val result = runCatching { get() }.getOrElse { UpdateCheckResult.Failure(it.message ?: it.javaClass.simpleName) }
                store.saveAppSettings(store.data.settings.copy(lastUpdateCheckAt = System.currentTimeMillis()))
                when (result) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        val update = result.update
                        availableUpdate = update
                        stagedUpdate = null
                        val installDir = UpdateService.detectInstallDir()
                        installUpdateButton.isEnabled = installDir != null
                        updateStatus.text = if (installDir != null) {
                            tr("Neue Version ${update.version} verfügbar.", "New version ${update.version} is available.")
                        } else {
                            tr(
                                "Neue Version ${update.version} verfügbar. Die automatische Installation ist nur im entpackten Windows-Paket möglich.",
                                "New version ${update.version} is available. Automatic installation works only in the extracted Windows package.",
                            )
                        }
                        if (!manual) onUpdateAvailable(update.version.toString())
                        if (manual) {
                            infoDialog(
                                this@SettingsPanel,
                                tr(
                                    "ZeitPlaner ${update.version} ist verfügbar.\n\nDas Update-Paket wird von GitHub geladen, mit SHA-256 geprüft und nach dem Beenden installiert.",
                                    "ZeitPlaner ${update.version} is available.\n\nThe update package is downloaded from GitHub, verified with SHA-256, and installed after ZeitPlaner exits.",
                                ),
                                tr("Update verfügbar", "Update available"),
                            )
                        }
                    }
                    is UpdateCheckResult.UpToDate -> {
                        availableUpdate = null
                        stagedUpdate = null
                        installUpdateButton.isEnabled = false
                        updateStatus.text = tr("ZeitPlaner ${AppInfo.VERSION} ist aktuell.", "ZeitPlaner ${AppInfo.VERSION} is up to date.")
                        if (manual) {
                            infoDialog(
                                this@SettingsPanel,
                                tr("ZeitPlaner ${AppInfo.VERSION} ist aktuell.", "ZeitPlaner ${AppInfo.VERSION} is up to date."),
                                tr("Updates", "Updates"),
                            )
                        }
                    }
                    is UpdateCheckResult.Failure -> {
                        updateStatus.text = tr("Update-Prüfung fehlgeschlagen: ${result.message}", "Update check failed: ${result.message}")
                        installUpdateButton.isEnabled = availableUpdate != null && UpdateService.detectInstallDir() != null
                        if (manual) {
                            errorDialog(
                                this@SettingsPanel,
                                tr("Update-Prüfung fehlgeschlagen: ${result.message}", "Update check failed: ${result.message}"),
                            )
                        }
                    }
                }
            }
        }.execute()
    }

    private fun installUpdate() {
        if (updateBusy) return
        val update = availableUpdate ?: return
        val installDir = UpdateService.detectInstallDir()
        if (installDir == null) {
            errorDialog(
                this,
                tr(
                    "Die automatische Installation ist nur im entpackten Windows-Paket mit ZeitPlaner.exe, app/ und runtime/ möglich.",
                    "Automatic installation works only in the extracted Windows package with ZeitPlaner.exe, app/, and runtime/.",
                ),
            )
            return
        }
        val alreadyStaged = stagedUpdate
        if (alreadyStaged != null && alreadyStaged.version == update.version) {
            confirmAndApply(alreadyStaged, installDir)
            return
        }
        updateBusy = true
        checkUpdateButton.isEnabled = false
        installUpdateButton.isEnabled = false
        updateStatus.text = tr("Lade Update ${update.version} herunter und prüfe SHA-256…", "Downloading update ${update.version} and verifying SHA-256…")
        object : SwingWorker<DownloadResult, Unit>() {
            override fun doInBackground(): DownloadResult = UpdateService.downloadAndStage(update)

            override fun done() {
                updateBusy = false
                checkUpdateButton.isEnabled = true
                val result = runCatching { get() }.getOrElse { DownloadResult.Failure(it.message ?: it.javaClass.simpleName) }
                when (result) {
                    is DownloadResult.Ready -> {
                        stagedUpdate = result.staged
                        updateStatus.text = tr("Update ${update.version} ist heruntergeladen und geprüft.", "Update ${update.version} is downloaded and verified.")
                        confirmAndApply(result.staged, installDir)
                    }
                    is DownloadResult.Failure -> {
                        installUpdateButton.isEnabled = availableUpdate != null
                        updateStatus.text = tr("Update fehlgeschlagen: ${result.message}", "Update failed: ${result.message}")
                        errorDialog(this@SettingsPanel, tr("Update fehlgeschlagen: ${result.message}", "Update failed: ${result.message}"))
                    }
                }
            }
        }.execute()
    }

    private fun confirmAndApply(staged: StagedUpdate, installDir: Path) {
        val confirmed = confirmDialog(
            this,
            tr(
                "Update auf Version ${staged.version} ist heruntergeladen und mit SHA-256 geprüft. ZeitPlaner wird jetzt beendet, aktualisiert und neu gestartet. Fortfahren?",
                "Update to version ${staged.version} is downloaded and verified with SHA-256. ZeitPlaner will now exit, update itself, and restart. Continue?",
            ),
            tr("Update installieren", "Install update"),
        )
        if (!confirmed) {
            installUpdateButton.isEnabled = true
            updateStatus.text = tr("Update ${staged.version} ist bereit zur Installation.", "Update ${staged.version} is ready to install.")
            return
        }
        val launched = UpdateService.launchApplyScript(ProcessHandle.current().pid(), installDir, staged, restartArguments)
        if (launched.isFailure) {
            installUpdateButton.isEnabled = true
            val reason = launched.exceptionOrNull()?.message ?: launched.exceptionOrNull()?.javaClass?.simpleName ?: "unbekannt"
            updateStatus.text = tr("Update konnte nicht gestartet werden: $reason", "Update could not be started: $reason")
            errorDialog(this, tr("Update konnte nicht gestartet werden: $reason", "Update could not be started: $reason"))
            return
        }
        updateStatus.text = tr("Update wird installiert… ZeitPlaner startet neu.", "Installing update… ZeitPlaner will restart.")
        onExitForUpdate()
    }

    private fun openDataFolder() {
        val dir = store.dataDirectory()
        runCatching { Files.createDirectories(dir) }
        val result = runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(dir.toFile())
            } else {
                throw IllegalStateException(tr("Öffnen im Explorer wird nicht unterstützt.", "Opening in the file manager is not supported."))
            }
        }
        if (result.isFailure) {
            infoDialog(this, tr("Datenordner:\n${dir}", "Data folder:\n${dir}"))
        }
    }

    private fun exportBackup() {
        val chosen = chooseSaveFile(this, tr("Sicherung exportieren", "Export backup"), "zeitplaner-backup.json") ?: return
        val target = if (chosen.name.contains('.')) chosen else java.io.File(chosen.parentFile, chosen.name + ".json")
        val ok = store.exportBackup(target.toPath())
        if (ok) {
            backupStatus.text = tr("Sicherung gespeichert: ${target.absolutePath}", "Backup saved: ${target.absolutePath}")
            infoDialog(this, tr("Sicherung gespeichert:\n${target.absolutePath}", "Backup saved:\n${target.absolutePath}"), tr("Sicherung", "Backup"))
        } else {
            errorDialog(this, tr("Sicherung konnte nicht geschrieben werden.", "Backup could not be written."))
        }
    }

    private fun importBackup() {
        val file = chooseOpenFile(this, tr("Sicherung importieren", "Import backup"), "json") ?: return
        if (!confirmDialog(
                this,
                tr("Die Sicherung „${file.name}“ ersetzt alle aktuellen Daten der Windows-App. Fortfahren?", "Backup “${file.name}” replaces all current data of the Windows app. Continue?"),
                tr("Sicherung importieren", "Import backup"),
            )
        ) {
            return
        }
        val error = store.importBackup(file.toPath())
        if (error != null) {
            errorDialog(this, tr("Sicherung konnte nicht importiert werden: $error", "Backup could not be imported: $error"))
        } else {
            backupStatus.text = tr("Sicherung importiert: ${file.name}", "Backup imported: ${file.name}")
            infoDialog(this, tr("Sicherung wurde importiert.", "Backup was imported."), tr("Sicherung", "Backup"))
            val importedDark = store.data.settings.darkMode
            if (importedDark != darkUi) onThemeChange(importedDark)
        }
    }

    fun refreshData() {
        val data = store.data
        dataPathLabel.text = store.dataFile.toAbsolutePath().toString()
        val sorted = data.categories.sortedWith(compareBy({ it.sortOrder }, { it.id }))
        val selectedId = selectedCategory()?.id
        categoryRowIds = sorted.map { it.id }
        categoryModel.setRows(
            sorted.map { category ->
                listOf(
                    "${category.icon} ${category.name}",
                    category.colorHex,
                    formatHours(category.weeklyMinutes),
                    tr("${category.defaultMinutes} Min", "${category.defaultMinutes} min"),
                    if (category.isDefault) tr("Standard", "Default") else tr("Eigene", "Custom"),
                )
            },
        )
        if (selectedId != null) {
            val row = categoryRowIds.indexOf(selectedId)
            if (row >= 0) categoryTable.setRowSelectionInterval(row, row)
        }
        val settings = data.settings
        quietBox.isSelected = settings.quietHoursEnabled
        quietStart.minutesOfDay = settings.quietStartMinute
        quietEnd.minutesOfDay = settings.quietEndMinute
        darkModeBox.isSelected = settings.darkMode
        autoUpdateBox.isSelected = settings.autoUpdateCheck
        wrapper.revalidate()
        wrapper.repaint()
    }
}

/** Editor for a default or custom category. */
class CategoryEditDialog(
    owner: Window?,
    private val store: DesktopStore,
    private val existing: DCategory?,
) : FormDialog(owner, if (existing == null) tr("Neue Kategorie", "New category") else tr("Kategorie bearbeiten", "Edit category")) {

    private val nameField = textField(24).apply { text = existing?.name.orEmpty() }
    private val iconField = textField(6).apply { text = existing?.icon ?: "📌" }
    private val colorField = textField(10).apply { text = existing?.colorHex ?: "#7FD1C1" }
    private val weeklySpinner = doubleSpinner(0.0, 168.0, (existing?.weeklyMinutes ?: 120) / 60.0, 0.5)
    private val defaultSpinner = intSpinner(5, 600, existing?.defaultMinutes ?: 30, 5)
    private val colorPreview = JLabel("  ").apply {
        isOpaque = true
        preferredSize = Dimension(28, 22)
        border = EmptyBorder(2, 2, 2, 2)
    }

    init {
        fun updatePreview() {
            val hex = colorField.text.trim().removePrefix("#")
            colorPreview.background = runCatching { Color(hex.toInt(16)) }.getOrNull() ?: SURFACE_VARIANT
        }
        colorField.document.addDocumentListener(object : DocumentListener {
            override fun insertUpdate(e: DocumentEvent?) = updatePreview()
            override fun removeUpdate(e: DocumentEvent?) = updatePreview()
            override fun changedUpdate(e: DocumentEvent?) = updatePreview()
        })
        updatePreview()

        addRow(tr("Name", "Name"), nameField)
        addRow(tr("Icon (Emoji)", "Icon (emoji)"), iconField)
        addRow(tr("Farbe (#RRGGBB)", "Color (#RRGGBB)"), hBox(8, colorField, colorPreview))
        addRow(tr("Wochenstunden (0–168)", "Weekly hours (0–168)"), weeklySpinner)
        addRow(tr("Standarddauer in Min", "Default duration in min"), defaultSpinner)
        if (existing?.isDefault == true) {
            addBlock(mutedLabel(tr("Standardkategorie: Name, Farbe, Stunden und Dauer sind änderbar; Löschen ist nicht möglich.", "Default category: name, color, hours, and duration are editable; deletion is not possible.")))
        }

        onSave {
            val weeklyMinutes = (spinnerDoubleValue(weeklySpinner) * 60.0).roundToInt()
            val error = store.saveCategory(
                id = existing?.id,
                name = nameField.text,
                icon = iconField.text,
                colorHex = colorField.text,
                weeklyMinutes = weeklyMinutes,
                defaultMinutes = spinnerIntValue(defaultSpinner),
            )
            if (error != null) {
                errorDialog(this, categoryErrorText(error))
                false
            } else {
                true
            }
        }
    }
}
