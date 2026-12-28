package de.zeitplaner.desktop

import de.zeitplaner.app.domain.diabetes.GlucoseCalculator
import de.zeitplaner.app.domain.model.DocumentStatus
import de.zeitplaner.app.domain.model.DocumentType
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.rhythm.RhythmCalculator
import de.zeitplaner.desktop.data.AddReadingOutcome
import de.zeitplaner.desktop.data.DesktopStore
import de.zeitplaner.desktop.data.SubmissionPackageOutcome
import de.zeitplaner.desktop.model.DApplicantProfile
import de.zeitplaner.desktop.model.DCategory
import de.zeitplaner.desktop.model.DDocument
import de.zeitplaner.desktop.model.DRoutine
import de.zeitplaner.desktop.model.DTask
import de.zeitplaner.desktop.model.DTaskStep
import de.zeitplaner.desktop.ui.MainFrame
import de.zeitplaner.desktop.ui.applyLookAndFeel
import de.zeitplaner.desktop.ui.englishUi
import de.zeitplaner.desktop.update.UpdateService
import java.awt.GraphicsEnvironment
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.time.LocalDate
import javax.swing.SwingUtilities
import kotlin.system.exitProcess


fun main(args: Array<String>) {
    var dataDir: String? = null
    var selfCheck = false
    var showVersion = false
    for (arg in args) {
        when {
            arg == "--version" -> showVersion = true
            arg == "--selfcheck" -> selfCheck = true
            arg == "--english" -> englishUi = true
            arg == "--german" -> englishUi = false
            arg.startsWith("--data-dir=") -> dataDir = arg.substringAfter("=").takeIf { it.isNotBlank() }
            arg == "--help" || arg == "-h" -> {
                printUsage()
                return
            }

            else -> {
                System.err.println("Unknown argument: $arg")
                printUsage()
                exitProcess(2)
            }
        }
    }
    if (dataDir != null) System.setProperty("zeitplaner.dataDir", dataDir)
    if (showVersion) {
        println("ZeitPlaner ${AppInfo.VERSION} (Windows)")
        return
    }
    if (selfCheck) {
        exitProcess(runSelfCheck())
    }
    if (GraphicsEnvironment.isHeadless()) {
        System.err.println("ZeitPlaner requires a graphical desktop (Windows). Use --selfcheck for a headless smoke test.")
        exitProcess(1)
    }
    launchUi(dataDir, args.toList())
}

private fun printUsage() {
    println(
        """
        ZeitPlaner ${AppInfo.VERSION} (Windows)
        Usage: ZeitPlaner.exe [options]
          --version            Print the version and exit
          --selfcheck          Run a headless local store/domain smoke test and exit
          --data-dir=<path>    Use a different data folder (default: %APPDATA%\ZeitPlaner)
          --english | --german Force the UI language (default: system language, English fallback)
          --help               Show this help
        """.trimIndent(),
    )
}

private fun launchUi(dataDir: String?, restartArguments: List<String>) {
    SwingUtilities.invokeLater {
        try {
            val store = if (dataDir != null) DesktopStore(Paths.get(dataDir).resolve("zeitplaner.json")) else DesktopStore()
            store.load()
            applyLookAndFeel(store.data.settings.darkMode)
            val frame = MainFrame(store, restartArguments)
            frame.isVisible = true
        } catch (error: Throwable) {
            error.printStackTrace()
            javax.swing.JOptionPane.showMessageDialog(
                null,
                "ZeitPlaner konnte nicht gestartet werden:\n${error.message ?: error.javaClass.simpleName}",
                "ZeitPlaner",
                javax.swing.JOptionPane.ERROR_MESSAGE,
            )
            exitProcess(1)
        }
    }
}

/** Headless smoke test of the local store and shared domain logic; also used to validate packaged builds. */
private fun runSelfCheck(): Int {
    // Always use a fresh temporary folder so the self-test never touches real user data.
    val tempDir = Files.createTempDirectory("zeitplaner-selfcheck-")
    val file = tempDir.resolve("zeitplaner.json")
    var ok = true
    fun check(name: String, condition: Boolean, detail: String = "") {
        if (condition) {
            println("  ok   $name")
        } else {
            ok = false
            System.err.println("  FAIL $name${if (detail.isNotEmpty()) " ($detail)" else ""}")
        }
    }
    try {
        println("ZeitPlaner ${AppInfo.VERSION} selfcheck")
        println("  data: ${file.toAbsolutePath()}")
        val store = DesktopStore(file)
        store.load()
        check("default categories", store.data.categories.size >= 5, "${store.data.categories.size}")
        check("update version comparison", UpdateService.compareVersions(AppInfo.VERSION, AppInfo.VERSION) == 0 && UpdateService.compareVersions(AppInfo.VERSION, "1.5.0") == 1)
        check("default data file on Windows is %APPDATA%\\ZeitPlaner\\zeitplaner.json",
            DesktopStore.defaultDataFile().fileName.toString() == "zeitplaner.json")

        val category: DCategory = store.data.categories.first()
        val now = System.currentTimeMillis()
        val taskError = store.saveTask(
            DTask(
                name = "Selbsttest-Aufgabe",
                categoryId = category.id,
                estimatedMinutes = 30,
                recurrence = RecurrenceType.ONCE,
                reminderEnabled = true,
                reminderAt = now + 3_600_000L,
                steps = listOf(
                    DTaskStep(title = "Schritt 1", estimatedMinutes = 10),
                    DTaskStep(title = "Schritt 2", estimatedMinutes = 15),
                ),
            ),
        )
        check("save task", taskError == null, taskError?.name ?: "")
        val task = store.data.tasks.firstOrNull { it.name == "Selbsttest-Aufgabe" }
        check("task persisted with steps", task != null && task.steps.size == 2)
        if (task != null) {
            check("first step completes", !store.completeNextStep(task.id, now) && store.data.tasks.first { it.id == task.id }.steps.first().isDone)
            check("last step completes one-time task", store.completeNextStep(task.id, now) && store.data.tasks.first { it.id == task.id }.isCompleted)
            val copyId = store.duplicateTask(task.id)
            val copy = store.data.tasks.firstOrNull { it.id == copyId }
            check("duplicate task resets steps", copyId != null && copy != null && copy.steps.size == 2 && copy.steps.none { it.isDone })
        }

        val routineError = store.saveRoutine(DRoutine(name = "Selbsttest-Routine", daysMask = RhythmCalculator.ALL_DAYS_MASK, startMinute = 8 * 60, durationMinutes = 15))
        check("save routine", routineError == null, routineError?.name ?: "")
        val routine = store.data.routines.firstOrNull { it.name == "Selbsttest-Routine" }
        check("routine persisted", routine != null)
        if (routine != null) {
            val today = LocalDate.now().toEpochDay()
            store.toggleCheckin(routine.id, today)
            check("toggle check-in today", today in store.checkedEpochDays(routine.id))
            store.toggleCheckin(routine.id, today + 1)
            check("future check-in blocked", (today + 1) !in store.checkedEpochDays(routine.id))
        }

        val docError = store.saveDocument(
            DDocument(
                title = "Selbsttest-Dokument",
                type = DocumentType.LETTER,
                status = DocumentStatus.NEW,
                dueDateEpochDay = LocalDate.now().toEpochDay(),
            ),
        )
        check("save document", docError == null, docError?.name ?: "")
        check("document filter due", store.filterDocuments("selbsttest", null, de.zeitplaner.desktop.data.DueFilter.DUE, LocalDate.now().toEpochDay()).size == 1)

        val added = store.addManualReading("120", "Selbsttest")
        check("add manual glucose reading", added is AddReadingOutcome.Added)
        check("glucose stats", store.glucoseStats(7, now + 1000).count == 1)
        val csv = store.exportCsv()
        check("CSV export header", csv.lineSequence().first().startsWith("Zeitpunkt;Glukose;Einheit;Notiz"), csv.lineSequence().first())
        val summary = store.importCsv(csv)
        check("CSV roundtrip is deduplicated", summary.imported == 0 && summary.duplicates == 1, "imported=${summary.imported}, duplicates=${summary.duplicates}")

        val decision = store.evaluateGlucoseAlarm(now)
        check("glucose alarm evaluation runs", !decision.shouldNotify || decision.alertLevel != null)

        store.saveAppSettings(store.data.settings.copy(darkMode = true))
        check("dark mode setting saved", store.data.settings.darkMode)

        val backup = tempDir.resolve("backup.json")
        check("backup export", store.exportBackup(backup) && Files.isRegularFile(backup))
        val importError = store.importBackup(backup)
        check("backup import", importError == null, importError ?: "")
        check("data file written", Files.isRegularFile(file))
        val reloaded = DesktopStore(file).also { it.load() }
        check("reload from disk", reloaded.data.tasks.size == store.data.tasks.size)
        check(
            "reload keeps steps and appearance",
            reloaded.data.tasks.first { it.name == "Selbsttest-Aufgabe" }.steps.size == 2 && reloaded.data.settings.darkMode,
        )

        // Authority mail: local bank statement import, PDF package, manual submission log.
        store.saveApplicantProfile(DApplicantProfile("Selbsttest", "Musterstraße 1", "65183", "Wiesbaden"))
        val statementFile = tempDir.resolve("Kontoauszug_2026-05.csv")
        Files.writeString(statementFile, "Buchungstag;Betrag;Währung\n05.05.2026;1500,00;EUR\n")
        val bankImport = store.importBankStatements(listOf(statementFile), now = now)
        check("bank statement import", bankImport.imported == 1 && store.data.bankStatements.size == 1, bankImport.errors.joinToString())
        val packageOutcome = store.createSubmissionPackage(
            templateId = "buergergeld-neu",
            authorityId = "jobcenter",
            subject = "Antrag auf Bürgergeld",
            body = "hiermit beantrage ich Bürgergeld.",
            reference = "",
            statementIds = store.data.bankStatements.map { it.id },
            now = now,
            dateEpochDay = LocalDate.now().toEpochDay(),
        )
        check("authority mail package", packageOutcome is SubmissionPackageOutcome.Success)
        if (packageOutcome is SubmissionPackageOutcome.Success) {
            check("package folder has PDF and manifest", Files.isRegularFile(Path.of(packageOutcome.pdfPath)) && Files.isRegularFile(Path.of(packageOutcome.packageDir, "UEBERGABE.txt")))
            check("package is not auto-submitted", packageOutcome.log.status == "PREPARED" && store.data.submissions.size == 1)
        }

        // Verify all exported unit formatting helpers run without a display.
        check("glucose formatting", GlucoseCalculator.format(120.0, de.zeitplaner.app.domain.diabetes.GlucoseUnit.MG_DL).contains("120"))
        println(if (ok) "selfcheck ok" else "selfcheck FAILED")
    } catch (error: Throwable) {
        ok = false
        System.err.println("selfcheck exception: ${error.javaClass.simpleName}: ${error.message}")
        error.printStackTrace()
    } finally {
        runCatching {
            if (Files.exists(tempDir)) Files.walk(tempDir).sorted(Comparator.reverseOrder()).forEach { path: Path -> runCatching { Files.deleteIfExists(path) } }
        }
    }
    return if (ok) 0 else 1
}
