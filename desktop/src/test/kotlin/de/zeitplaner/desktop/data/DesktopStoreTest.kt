package de.zeitplaner.desktop.data

import de.zeitplaner.app.domain.diabetes.DiabetesSettings
import de.zeitplaner.app.domain.diabetes.DiabetesSettingsError
import de.zeitplaner.app.domain.diabetes.GlucoseSource
import de.zeitplaner.app.domain.diabetes.GlucoseStatus
import de.zeitplaner.app.domain.diabetes.GlucoseUnit
import de.zeitplaner.app.domain.model.DocumentStatus
import de.zeitplaner.app.domain.model.DocumentType
import de.zeitplaner.app.domain.model.PlanMode
import de.zeitplaner.app.domain.model.Priority
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.planner.PeriodResolver
import de.zeitplaner.app.domain.planner.PlanningEngine
import de.zeitplaner.app.domain.planner.TrafficLight
import de.zeitplaner.app.domain.rhythm.RhythmCalculator
import de.zeitplaner.desktop.model.DDocument
import de.zeitplaner.desktop.model.DRoutine
import de.zeitplaner.desktop.model.DSettings
import de.zeitplaner.desktop.model.DTask
import de.zeitplaner.desktop.model.DTaskStep
import de.zeitplaner.desktop.model.toDomain
import de.zeitplaner.desktop.model.toSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class DesktopStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var store: DesktopStore
    private val zone: ZoneId get() = ZoneId.systemDefault()

    private fun millis(date: LocalDate, hour: Int, minute: Int = 0): Long =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private val day = LocalDate.of(2026, 3, 10) // Tuesday

    @Before
    fun setUp() {
        store = DesktopStore(temp.newFolder("data").toPath().resolve("zeitplaner.json"))
        store.load()
    }

    private fun addTask(task: DTask): Long {
        assertNull(store.saveTask(task))
        return store.data.tasks.maxByOrNull { it.id }!!.id
    }

    private fun newTask(
        name: String = "Testaufgabe",
        categoryId: Long = 1,
        recurrence: RecurrenceType = RecurrenceType.ONCE,
        reminderEnabled: Boolean = false,
        reminderAt: Long? = null,
        reminderTimeMinute: Int? = null,
        weekdaysOnly: Boolean = false,
        weekendOnly: Boolean = false,
        allowedWeeks: List<Int> = emptyList(),
        estimatedMinutes: Int = 30,
        priority: Priority = Priority.MEDIUM,
        anchor: LocalDate = day,
        steps: List<DTaskStep> = emptyList(),
        dependsOnTaskIds: List<Long> = emptyList(),
    ): DTask = DTask(
        name = name,
        categoryId = categoryId,
        estimatedMinutes = estimatedMinutes,
        recurrence = recurrence,
        priority = priority,
        weekdaysOnly = weekdaysOnly,
        weekendOnly = weekendOnly,
        allowedWeeks = allowedWeeks,
        startDateEpochDay = anchor.toEpochDay(),
        reminderEnabled = reminderEnabled,
        reminderAt = reminderAt,
        reminderTimeMinute = reminderTimeMinute,
        steps = steps,
        dependsOnTaskIds = dependsOnTaskIds,
    )

    @Test
    fun defaultDataAndPersistenceRoundtrip() {
        assertEquals(7, store.data.categories.size)
        assertEquals(44 * 60, store.data.categories.sumOf { it.weeklyMinutes })
        assertTrue(store.data.tasks.isEmpty())

        assertNull(store.saveCategory(null, "Sport", "🏃", "#112233", 180, 30))
        val task = newTask(name = "Steuer", estimatedMinutes = 45)
        assertNull(store.saveTask(task))
        assertNull(store.saveRoutine(DRoutine(name = "Dehnen", daysMask = RhythmCalculator.ALL_DAYS_MASK, startMinute = 7 * 60, durationMinutes = 10)))
        assertNull(store.saveDocument(DDocument(title = "Rechnung", type = DocumentType.INVOICE)))
        val csv = "Zeitpunkt;Glukose;Einheit;Notiz\n2026-03-10 08:00;110;mg/dL;nüchtern\n"
        assertEquals(1, store.importCsv(csv).imported)

        val reloaded = DesktopStore(store.dataFile).apply { load() }
        assertEquals(store.data, reloaded.data)
        assertEquals(8, reloaded.data.categories.size)
        assertEquals("Steuer", reloaded.data.tasks.single().name)
        assertEquals(1, reloaded.data.readings.size)
    }

    @Test
    fun categoryRulesMatchAndroidBehaviour() {
        val default = store.data.categories.first()
        assertEquals(CategoryError.EMPTY_NAME, store.saveCategory(null, "  ", "", "#112233", 60, 30))
        assertEquals(CategoryError.INVALID_VALUES, store.saveCategory(null, "X", "", "112233", 60, 30))
        assertEquals(CategoryError.INVALID_VALUES, store.saveCategory(null, "X", "", "#112233", 60, 1))
        assertNull(store.saveCategory(default.id, "Aufräumen neu", "🏠", "#AABBCC", 300, 40))
        assertEquals("Aufräumen neu", store.data.categories.first { it.id == default.id }.name)

        val customId = store.saveCategory(null, "Sport", "🏃", "#112233", 180, 30)
        assertNull(customId)
        val sport = store.data.categories.first { it.name == "Sport" }
        assertEquals(CategoryError.CANNOT_DELETE_DEFAULT, store.deleteCategory(default.id))
        assertNull(store.saveTask(newTask(name = "Laufen", categoryId = sport.id)))
        assertEquals(CategoryError.CATEGORY_IN_USE, store.deleteCategory(sport.id))
        store.deleteTask(store.data.tasks.single().id)
        assertNull(store.deleteCategory(sport.id))
    }

    @Test
    fun taskValidationAndOneTimeCompletion() {
        val taskId = store.saveTask(newTask(name = "  Arzttermin  ", estimatedMinutes = 40)).let { store.data.tasks.single().id }
        assertEquals("Arzttermin", store.data.tasks.single().name)
        assertEquals(TaskError.EMPTY_NAME, store.saveTask(newTask(name = " ")))
        assertEquals(TaskError.INVALID_VALUES, store.saveTask(newTask(estimatedMinutes = 2)))
        assertEquals(TaskError.CATEGORY_MISSING, store.saveTask(newTask(categoryId = 999)))
        assertEquals(TaskError.INVALID_VALUES, store.saveTask(newTask(weekdaysOnly = true, weekendOnly = true)))
        assertEquals(TaskError.INVALID_WEEK_LIST, store.saveTask(newTask(allowedWeeks = listOf(0, 54))))

        val now = millis(day, 10)
        store.completeTask(taskId, now)
        val done = store.data.tasks.single()
        assertTrue(done.isCompleted)
        assertFalse(done.reminderEnabled)
        assertNull(done.reminderAt)
        assertEquals(now, done.lastCompletedAt)
        // Completed one-time tasks are filtered as done and never fire reminders.
        assertEquals(1, store.filterTasks(TaskFilter.DONE, now = now).size)
        assertEquals(0, store.filterTasks(TaskFilter.OPEN, now = now).size)

        store.setTaskCompleted(taskId, false, now + 1_000)
        assertFalse(store.data.tasks.single().isCompleted)
        assertEquals(1, store.filterTasks(TaskFilter.OPEN, now = now).size)
    }

    @Test
    fun recurringTaskRollsToNextOccurrenceAndKeepsReminderTime() {
        val reminderAt = millis(day, 9)
        val id = addTask(
            newTask(
                name = "Wöchentlich",
                recurrence = RecurrenceType.WEEKLY,
                reminderEnabled = true,
                reminderAt = reminderAt,
                reminderTimeMinute = 9 * 60,
            ),
        )
        assertEquals(reminderAt, store.data.tasks.single().reminderAt)

        // Complete on Tuesday 10:00: next Tuesday (2026-03-17) at 09:00.
        store.completeTask(id, millis(day, 10))
        val updated = store.data.tasks.single()
        assertFalse(updated.isCompleted)
        assertTrue(updated.reminderEnabled)
        val next = LocalDate.of(2026, 3, 17)
        assertEquals(DayOfWeek.TUESDAY, next.dayOfWeek)
        assertEquals(millis(next, 9), updated.reminderAt)
        assertEquals(9 * 60, updated.reminderTimeMinute)
        assertEquals(millis(day, 10), updated.lastCompletedAt)

        // A second completion moves another week ahead and resets the escalation level.
        store.completeTask(id, millis(next, 11))
        assertEquals(millis(next.plusWeeks(1), 9), store.data.tasks.single().reminderAt)
    }

    @Test
    fun taskFiltersSearchAndDuplicate() {
        val now = millis(day, 12)
        assertNull(store.saveTask(newTask(name = "Heute fällig", reminderEnabled = true, reminderAt = millis(day, 14), reminderTimeMinute = 14 * 60)))
        assertNull(store.saveTask(newTask(name = "Überfällig", reminderEnabled = true, reminderAt = millis(day.minusDays(1), 9), reminderTimeMinute = 9 * 60, priority = Priority.HIGH)))
        assertNull(store.saveTask(newTask(name = "Erledigt", estimatedMinutes = 20).copy(isCompleted = true)))
        assertNull(store.saveTask(newTask(name = "Offen ohne Termin", categoryId = 5, estimatedMinutes = 15, priority = Priority.LOW)))

        val all = store.filterTasks(TaskFilter.ALL, now = now)
        assertEquals(4, all.size)
        // Open tasks first, then higher priority first.
        assertEquals("Überfällig", all.first().name)
        assertEquals(1, store.filterTasks(TaskFilter.TODAY, now = now).size)
        assertEquals(1, store.filterTasks(TaskFilter.OVERDUE, now = now).size)
        assertEquals(1, store.filterTasks(TaskFilter.DONE, now = now).size)
        assertEquals(3, store.filterTasks(TaskFilter.OPEN, now = now).size)
        assertEquals(1, store.filterTasks(TaskFilter.ALL, query = "überfäll", now = now).size)
        assertEquals(1, store.filterTasks(TaskFilter.ALL, query = "papierkram", now = now).size) // category name search

        val overdue = all.first { it.name == "Überfällig" }
        val copyId = store.duplicateTask(overdue.id, now)
        assertNotNull(copyId)
        val copy = store.data.tasks.first { it.id == copyId }
        assertEquals("Überfällig (Kopie)", copy.name)
        assertFalse(copy.isReminderActive)
        assertTrue(copy.reminderAt!! > now)
        assertFalse(copy.isCompleted)
        // Duplicating again does not append the suffix twice.
        val secondCopy = store.duplicateTask(copy.id, now)!!
        assertEquals("Überfällig (Kopie)", store.data.tasks.first { it.id == secondCopy }.name)
    }

    @Test
    fun taskReminderFlowRespectsQuietHoursAndSnoozes() {
        val quietTime = millis(day, 23)
        val quietId = addTask(
            newTask(name = "Nachts", reminderEnabled = true, reminderAt = quietTime, reminderTimeMinute = 23 * 60),
        )
        // 23:00 is inside the default quiet window 22:00-07:00.
        assertTrue(store.dueTaskReminders(quietTime).isEmpty())
        val morning = millis(day.plusDays(1), 7)
        assertEquals(listOf(quietId), store.dueTaskReminders(morning).map { it.id })

        val fired = store.fireTaskReminder(quietId, morning)
        assertNotNull(fired)
        assertTrue(store.data.tasks.first { it.id == quietId }.isReminderActive)
        assertNull(store.data.tasks.first { it.id == quietId }.reminderAt)
        assertTrue(store.dueTaskReminders(morning + 60_000).isEmpty())

        // Snooze uses the escalation table: level 0 -> 10 minutes, next level 1.
        store.snoozeTaskReminder(quietId, morning)
        val snoozed = store.data.tasks.first { it.id == quietId }
        assertFalse(snoozed.isReminderActive)
        assertEquals(1, snoozed.escalationLevel)
        assertEquals(morning + 10 * 60_000L, snoozed.reminderAt)
        assertTrue(store.dueTaskReminders(morning + 9 * 60_000L).isEmpty())
        assertEquals(listOf(quietId), store.dueTaskReminders(morning + 10 * 60_000L).map { it.id })

        // A second reminder at 23:30 stays pending during quiet hours and fires once they are off.
        val lateAt = millis(day, 23, 30)
        val lateId = addTask(newTask(name = "Spät", reminderEnabled = true, reminderAt = lateAt, reminderTimeMinute = 23 * 60 + 30))
        assertTrue(store.dueTaskReminders(lateAt).isEmpty())
        store.saveAppSettings(DSettings(quietHoursEnabled = false, quietStartMinute = 22 * 60, quietEndMinute = 7 * 60))
        assertEquals(
            setOf(quietId, lateId),
            store.dueTaskReminders(morning + 10 * 60_000L).map { it.id }.toSet(),
        )
        // Completing the once tasks closes them and removes them from the reminder flow.
        store.completeTask(quietId, morning)
        store.completeTask(lateId, morning)
        assertTrue(store.dueTaskReminders(morning + 20 * 60_000L).isEmpty())
    }

    @Test
    fun routinesAndCheckins() {
        assertEquals(RoutineError.EMPTY_NAME, store.saveRoutine(DRoutine(name = " ", daysMask = 1)))
        assertEquals(RoutineError.INVALID_DAYS, store.saveRoutine(DRoutine(name = "X", daysMask = 0)))
        val now = millis(day, 12)
        assertNull(
            store.saveRoutine(
                DRoutine(name = "Sport", daysMask = RhythmCalculator.WEEKDAYS_MASK, startMinute = 18 * 60, durationMinutes = 45, categoryId = 7),
            ),
        )
        val routine = store.data.routines.single()
        assertEquals(RhythmCalculator.WEEKDAYS_MASK, routine.daysMask)
        assertFalse(routine.reminderEnabled)

        // Future days cannot be checked in, today and past days can.
        store.toggleCheckin(routine.id, day.plusDays(1).toEpochDay(), now)
        assertTrue(store.checkedEpochDays(routine.id).isEmpty())
        store.toggleCheckin(routine.id, day.toEpochDay(), now)
        store.toggleCheckin(routine.id, day.minusDays(1).toEpochDay(), now)
        assertEquals(setOf(day.toEpochDay(), day.minusDays(1).toEpochDay()), store.checkedEpochDays(routine.id))
        assertEquals(setOf(routine.id), store.checkedRoutineIds(day.toEpochDay()))
        assertEquals(2, RhythmCalculator.currentStreak(routine.daysMask, store.checkedEpochDays(routine.id), day))

        store.toggleCheckin(routine.id, day.toEpochDay(), now)
        assertEquals(setOf(day.minusDays(1).toEpochDay()), store.checkedEpochDays(routine.id))

        // Deleting a routine removes its check-ins.
        store.deleteRoutine(routine.id)
        assertTrue(store.data.routines.isEmpty())
        assertTrue(store.data.checkins.isEmpty())
    }

    @Test
    fun documentsFilterByStatusDueStateAndQuery() {
        val todayEpoch = day.toEpochDay()
        assertEquals(DocumentError.EMPTY_TITLE, store.saveDocument(DDocument(title = "  ")))
        assertNull(
            store.saveDocument(
                DDocument(
                    title = "Stromrechnung",
                    type = DocumentType.INVOICE,
                    sender = "Stadtwerke",
                    dueDateEpochDay = todayEpoch - 1,
                    notes = "Abschlag prüfen",
                    tags = listOf("Energie", "2026"),
                    status = DocumentStatus.TO_DO,
                ),
            ),
        )
        assertNull(
            store.saveDocument(
                DDocument(
                    title = "Mietvertrag",
                    type = DocumentType.CONTRACT,
                    dueDateEpochDay = todayEpoch,
                    status = DocumentStatus.NEW,
                ),
            ),
        )
        assertNull(
            store.saveDocument(
                DDocument(
                    title = "Alte Rechnung",
                    dueDateEpochDay = todayEpoch - 10,
                    status = DocumentStatus.DONE,
                ),
            ),
        )

        assertEquals(3, store.filterDocuments(todayEpochDay = todayEpoch).size)
        assertEquals(1, store.filterDocuments(dueFilter = DueFilter.OVERDUE, todayEpochDay = todayEpoch).size)
        assertEquals(1, store.filterDocuments(dueFilter = DueFilter.DUE, todayEpochDay = todayEpoch).size)
        assertEquals(1, store.filterDocuments(query = "stadtwerke", todayEpochDay = todayEpoch).size)
        assertEquals(1, store.filterDocuments(query = "#energie", todayEpochDay = todayEpoch).size)
        assertEquals(1, store.filterDocuments(status = DocumentStatus.NEW, todayEpochDay = todayEpoch).size)
        assertEquals(1, store.filterDocuments(query = "abschlag", status = DocumentStatus.TO_DO, dueFilter = DueFilter.OVERDUE, todayEpochDay = todayEpoch).size)
        assertEquals(0, store.filterDocuments(query = "abschlag", dueFilter = DueFilter.DUE, todayEpochDay = todayEpoch).size)

        val doc = store.data.documents.first { it.title == "Stromrechnung" }
        assertNull(store.saveDocument(doc.copy(status = DocumentStatus.DONE)))
        assertTrue(store.filterDocuments(dueFilter = DueFilter.OVERDUE, todayEpochDay = todayEpoch).isEmpty())
        store.deleteDocument(doc.id)
        assertEquals(2, store.data.documents.size)
    }

    @Test
    fun plansUsePlanningEngineAndAreCleanedUpWithTasks() {
        val id1 = addTask(
            newTask(name = "Aufräumen", categoryId = 1, estimatedMinutes = 120, anchor = LocalDate.of(2026, 1, 5)),
        )
        val id2 = addTask(
            newTask(name = "Spülen", categoryId = 2, estimatedMinutes = 30, anchor = LocalDate.of(2026, 1, 5)),
        )
        val span = PeriodResolver.quarter(2026, 1)
        val tasks = store.data.tasks.map { it.toSpec() }
        val categories = store.data.categories.map { it.toSpec() }
        val analysis = PlanningEngine.analyzePeriod(tasks, categories, span)
        assertTrue(analysis.hasTasks)
        assertEquals(TrafficLight.GREEN, analysis.trafficLight)
        assertEquals(150, analysis.totalDemandMinutes)

        val planId = store.savePlan("", PlanMode.PERIOD, span, listOf(id1, id2), now = 1_000L)
        assertNotNull(planId)
        val plan = store.data.plans.single()
        assertEquals("Plan KW 1–13", plan.name)
        assertEquals(setOf(id1, id2), plan.taskIds.toSet())
        val planAnalysis = store.planAnalysis(plan)
        assertNotNull(planAnalysis)
        assertEquals(150, planAnalysis!!.totalDemandMinutes)

        // Deleting one task removes it from the plan; deleting all tasks deletes the empty plan.
        store.deleteTask(id1)
        assertEquals(listOf(id2), store.data.plans.single().taskIds)
        store.deleteTask(id2)
        assertTrue(store.data.plans.isEmpty())
        assertNull(store.savePlan("Leer", PlanMode.PERIOD, span, listOf(999L)))
        assertNull(store.savePlan("Leer", PlanMode.PERIOD, span, emptyList()))
        // Deleting an unknown plan is a no-op.
        store.deletePlan(12345)
        assertTrue(store.data.plans.isEmpty())
    }

    @Test
    fun glucoseDiaryCsvImportAndStats() {
        val t1 = millis(day, 8)
        assertEquals(AddReadingOutcome.Invalid, store.addManualReading("abc", "", t1))
        assertEquals(AddReadingOutcome.Invalid, store.addManualReading("10", "", t1))
        val added = store.addManualReading("120", "vor dem Essen", t1)
        assertTrue(added is AddReadingOutcome.Added)
        assertEquals(1, store.data.readings.size)
        assertEquals(GlucoseSource.MANUAL, store.data.readings.single().source)

        val csv = """
            Zeitpunkt;Glukose;Einheit;Notiz
            2026-03-10 07:30:00;110;mg/dL;nüchtern
            2026-03-10 07:45:00;5,5;mmol/L;
        """.trimIndent()
        val imported = store.importCsv(csv, now = t1)
        assertEquals(2, imported.imported)
        assertEquals(0, imported.duplicates)
        assertEquals(0, imported.skipped)
        assertEquals(3, store.data.readings.size)
        val second = store.importCsv(csv, now = t1)
        assertEquals(0, second.imported)
        assertEquals(2, second.duplicates)

        val exported = store.exportCsv()
        assertTrue(exported.startsWith("Zeitpunkt;Glukose;Einheit;Notiz\n"))
        assertTrue(exported.contains("120;mg/dL;vor dem Essen"))
        // Roundtrip: manual and CSV rows are all recognized as already known.
        val roundtrip = store.importCsv(exported, now = t1)
        assertEquals(0, roundtrip.imported)
        assertEquals(3, roundtrip.duplicates)

        val stats = store.glucoseStats(days = 7, now = t1 + 60_000)
        assertEquals(3, stats.count)
        assertEquals(120.0, stats.maxMgDl!!, 5.0) // 5.5 mmol/L = 99.1 mg/dL
        assertEquals(110.0, stats.minMgDl!!, 15.0)
        assertTrue(stats.timeInRangePercent!! > 0.0)

        val latest = store.latestReading()!!
        assertEquals(120.0, latest.valueMgDl, 0.01)
        store.deleteReading(latest.id)
        assertEquals(2, store.data.readings.size)
        store.deleteAllReadings()
        assertTrue(store.data.readings.isEmpty())
    }

    @Test
    fun glucoseSettingsUnitAndAlarmStateMachine() {
        val t = millis(day, 12)
        val defaults = store.data.glucoseSettings.toDomain()
        assertEquals(DiabetesSettingsError.LOW_RANGE, store.saveGlucoseSettings(defaults.copy(targetLowMgDl = 200.0)))
        assertEquals(
            DiabetesSettingsError.ORDER,
            store.saveGlucoseSettings(defaults.copy(urgentLowMgDl = 68.0, targetLowMgDl = 65.0)),
        )
        assertNull(store.saveGlucoseSettings(defaults.copy(unit = GlucoseUnit.MMOL_L, targetLowMgDl = 70.0)))
        // In mmol/L mode the input is interpreted as mmol/L.
        assertTrue(store.addManualReading("5.5", "", t) is AddReadingOutcome.Added)
        assertEquals(5.5 * 18.0182, store.data.readings.single().valueMgDl, 0.01)

        assertNull(store.saveGlucoseSettings(defaults.copy(alarmsEnabled = true)))
        store.deleteAllReadings()
        assertTrue(store.addManualReading("60", "niedrig", t) is AddReadingOutcome.Added)
        val first = store.evaluateGlucoseAlarm(t + 1_000)
        assertEquals(GlucoseStatus.LOW, first.alertLevel)
        assertTrue(first.shouldNotify)
        // Within the 15 minute cooldown the same episode does not notify again.
        val second = store.evaluateGlucoseAlarm(t + 2 * 60_000)
        assertFalse(second.shouldNotify)
        assertNotNull(second.state.lastAlertAt)
        // Acknowledging restarts the cooldown; after 15 minutes the fresh reading alerts again.
        store.acknowledgeGlucoseAlarm(t + 3 * 60_000)
        assertFalse(store.evaluateGlucoseAlarm(t + 10 * 60_000).shouldNotify)
        val repeated = store.evaluateGlucoseAlarm(t + 18 * 60_000)
        assertTrue(repeated.shouldNotify)
        // After the 30 minute freshness window a reading no longer triggers alarms.
        assertFalse(store.evaluateGlucoseAlarm(t + 40 * 60_000).shouldNotify)
    }

    @Test
    fun settingsAndBackupRoundtrip() {
        assertNull(store.saveTask(newTask(name = "Sicherung")))
        store.saveAppSettings(DSettings(quietHoursEnabled = false, quietStartMinute = 23 * 60, quietEndMinute = 6 * 60, defaultMaxEscalation = 4))
        assertEquals(23 * 60, store.data.settings.quietStartMinute)
        assertFalse(store.data.settings.toDomain().quietHoursEnabled)

        val backup = temp.newFolder("backup").toPath().resolve("backup.json")
        assertTrue(store.exportBackup(backup))
        assertTrue(Files.size(backup) > 0)

        val original = store.data
        store.deleteTask(original.tasks.single().id)
        assertTrue(store.data.tasks.isEmpty())
        assertNull(store.importBackup(backup))
        assertEquals("Sicherung", store.data.tasks.single().name)
        assertEquals(original.settings, store.data.settings)

        val bad = temp.newFile("bad.json").toPath()
        Files.writeString(bad, "{not json")
        assertNotNull(store.importBackup(bad))
        assertEquals("Sicherung", store.data.tasks.single().name)
    }

    @Test
    fun corruptDataFileIsPreservedOnLoad() {
        val folder = temp.newFolder("corrupt-data")
        val corrupt = folder.toPath().resolve("zeitplaner.json")
        val content = "{ this is not valid json"
        Files.writeString(corrupt, content)

        val loaded = DesktopStore(corrupt)
        loaded.load()
        assertTrue(loaded.data.tasks.isEmpty())
        assertEquals(7, loaded.data.categories.size)

        val preserved = folder.listFiles().orEmpty().filter { it.isFile && it.name.startsWith("zeitplaner.json.corrupt-") }
        assertEquals(1, preserved.size)
        assertEquals(content, Files.readString(preserved.single().toPath()))
    }

    @Test
    fun invalidBackupsAreRejectedWithoutChangingData() {
        assertTrue(store.addManualReading("120", "Bestand") is AddReadingOutcome.Added)
        assertEquals(1, store.data.readings.size)

        // An empty JSON object decodes with defaults but is not a real ZeitPlaner backup.
        val emptyObject = temp.newFile("empty-backup.json").toPath()
        Files.writeString(emptyObject, "{}")
        assertNotNull(store.importBackup(emptyObject))
        assertEquals(1, store.data.readings.size)

        val wrongVersion = temp.newFile("future-backup.json").toPath()
        Files.writeString(wrongVersion, "{\"schemaVersion\": 99, \"tasks\": []}")
        assertNotNull(store.importBackup(wrongVersion))
        assertEquals(1, store.data.readings.size)

        val valid = temp.newFile("valid-backup.json").toPath()
        assertTrue(store.exportBackup(valid))
        assertNull(store.importBackup(valid))
        assertEquals(1, store.data.readings.size)
    }

    @Test
    fun taskStepsValidationCompletionReopenAndDuplicate() {
        val now = millis(day, 10)
        val id = addTask(
            newTask(
                name = "Umzug",
                recurrence = RecurrenceType.ONCE,
                reminderEnabled = true,
                reminderAt = now + 3_600_000L,
                steps = listOf(
                    DTaskStep(title = "  Kisten packen  ", estimatedMinutes = 45),
                    DTaskStep(title = "Transporter", estimatedMinutes = 30),
                    DTaskStep(title = "Einräumen", estimatedMinutes = 60),
                ),
            ),
        )
        val saved = store.data.tasks.single { it.id == id }
        assertEquals(listOf("Kisten packen", "Transporter", "Einräumen"), saved.steps.map { it.title })
        assertEquals(listOf(0, 1, 2), saved.steps.map { it.sortOrder })
        assertEquals(listOf(1L, 2L, 3L), saved.steps.map { it.id })
        assertEquals(TaskError.INVALID_VALUES, store.saveTask(newTask(name = "Leer", steps = listOf(DTaskStep(title = " ")))))
        assertEquals(TaskError.INVALID_VALUES, store.saveTask(newTask(name = "Kurz", steps = listOf(DTaskStep(title = "X", estimatedMinutes = 4)))))
        assertEquals(
            TaskError.INVALID_VALUES,
            store.saveTask(newTask(name = "Viele", steps = List(31) { DTaskStep(title = "S$it", estimatedMinutes = 5) })),
        )

        assertFalse(store.completeNextStep(id, now))
        var task = store.data.tasks.single { it.id == id }
        assertTrue(task.steps[0].isDone)
        assertEquals(now, task.steps[0].doneAt)
        assertFalse(task.steps[1].isDone)
        assertFalse(task.isCompleted)

        assertFalse(store.completeNextStep(id, now + 1_000))
        task = store.data.tasks.single { it.id == id }
        assertEquals(2, task.steps.count { it.isDone })
        assertTrue(store.completeNextStep(id, now + 2_000))
        task = store.data.tasks.single { it.id == id }
        assertTrue(task.isCompleted)
        assertTrue(task.steps.all { it.isDone })
        assertFalse(task.reminderEnabled)
        assertNull(task.reminderAt)
        assertFalse(store.completeNextStep(id, now + 3_000))

        // Reopening resets the steps.
        store.setTaskCompleted(id, false, now + 4_000)
        task = store.data.tasks.single { it.id == id }
        assertFalse(task.isCompleted)
        assertTrue(task.steps.none { it.isDone || it.doneAt != null })

        // Duplicating a partially completed task creates open steps.
        store.completeNextStep(id, now + 5_000)
        val copyId = store.duplicateTask(id, now + 6_000)
        assertNotNull(copyId)
        val copy = store.data.tasks.single { it.id == copyId }
        assertEquals("Umzug (Kopie)", copy.name)
        assertEquals(3, copy.steps.size)
        assertTrue(copy.steps.none { it.isDone || it.doneAt != null })
        assertEquals(saved.steps.map { it.title }, copy.steps.map { it.title })

        // Recurring tasks restart their steps for the next occurrence.
        val recurringId = addTask(
            newTask(
                name = "Wöchentliche Wartung",
                recurrence = RecurrenceType.WEEKLY,
                reminderEnabled = true,
                reminderAt = millis(day, 9),
                reminderTimeMinute = 9 * 60,
                steps = listOf(
                    DTaskStep(title = "Prüfen", estimatedMinutes = 10),
                    DTaskStep(title = "Dokumentieren", estimatedMinutes = 15),
                ),
            ),
        )
        assertFalse(store.completeNextStep(recurringId, millis(day, 10)))
        assertTrue(store.completeNextStep(recurringId, millis(day, 10)))
        val recurring = store.data.tasks.single { it.id == recurringId }
        assertFalse(recurring.isCompleted)
        assertEquals(millis(day, 10), recurring.lastCompletedAt)
        assertTrue(recurring.steps.none { it.isDone })
        assertEquals(millis(day.plusWeeks(1), 9), recurring.reminderAt)
    }

    @Test
    fun taskDependencyValidationCyclesAndCleanup() {
        val aId = addTask(newTask(name = "A"))
        val bId = addTask(newTask(name = "B", dependsOnTaskIds = listOf(aId, 999L)))
        var b = store.data.tasks.single { it.id == bId }
        assertEquals(listOf(aId), b.dependsOnTaskIds)

        // Direct cycle, self-dependency and longer cycle are rejected without changing stored data.
        assertEquals(
            TaskError.DEPENDENCY_CYCLE,
            store.saveTask(store.data.tasks.single { it.id == aId }.copy(dependsOnTaskIds = listOf(aId))),
        )
        assertEquals(
            TaskError.DEPENDENCY_CYCLE,
            store.saveTask(store.data.tasks.single { it.id == aId }.copy(dependsOnTaskIds = listOf(bId))),
        )
        assertTrue(store.data.tasks.single { it.id == aId }.dependsOnTaskIds.isEmpty())
        val cId = addTask(newTask(name = "C", dependsOnTaskIds = listOf(bId)))
        assertEquals(
            TaskError.DEPENDENCY_CYCLE,
            store.saveTask(store.data.tasks.single { it.id == aId }.copy(dependsOnTaskIds = listOf(cId))),
        )
        assertTrue(store.data.tasks.single { it.id == aId }.dependsOnTaskIds.isEmpty())

        // Duplicating a dependent task keeps valid prerequisites.
        val copyId = store.duplicateTask(bId)
        assertNotNull(copyId)
        assertEquals(listOf(aId), store.data.tasks.single { it.id == copyId }.dependsOnTaskIds)

        // Deleting a prerequisite removes it from all dependent tasks.
        store.deleteTask(aId)
        assertTrue(store.data.tasks.none { it.id == aId })
        assertTrue(store.data.tasks.none { aId in it.dependsOnTaskIds })
        b = store.data.tasks.single { it.id == bId }
        assertTrue(b.dependsOnTaskIds.isEmpty())
    }

    @Test
    fun taskDependenciesGateRemindersAndTriggerDependents() {
        val now = millis(day, 10)
        val prerequisiteId = addTask(newTask(name = "Voraussetzung"))
        val dependentId = addTask(
            newTask(
                name = "Abhängig",
                reminderEnabled = true,
                reminderAt = now,
                reminderTimeMinute = 10 * 60,
                dependsOnTaskIds = listOf(prerequisiteId),
            ),
        )
        val dependent = store.data.tasks.single { it.id == dependentId }
        assertFalse(store.isDependencySatisfied(dependent))
        assertEquals(listOf(dependentId), store.dueTaskReminders(now).map { it.id })
        assertNull(store.fireTaskReminder(dependentId, now))
        val waiting = store.data.tasks.single { it.id == dependentId }
        assertFalse(waiting.isReminderActive)
        assertEquals(now + DesktopStore.DEPENDENCY_RETRY_MILLIS, waiting.reminderAt)

        // Completing the prerequisite moves the pending reminder to now.
        store.completeTask(prerequisiteId, now + 60_000)
        val triggered = store.data.tasks.single { it.id == dependentId }
        assertTrue(store.isDependencySatisfied(triggered))
        assertEquals(now + 60_000, triggered.reminderAt)
        assertNotNull(store.fireTaskReminder(dependentId, now + 60_000))
        assertTrue(store.data.tasks.single { it.id == dependentId }.isReminderActive)

        // A recurring prerequisite also satisfies after its first completion.
        val recurringId = addTask(
            newTask(name = "Wiederkehrend", recurrence = RecurrenceType.WEEKLY, anchor = day),
        )
        val dependent2Id = addTask(
            newTask(
                name = "Abhängig 2",
                reminderEnabled = true,
                reminderAt = now + 3_600_000L,
                dependsOnTaskIds = listOf(recurringId),
            ),
        )
        assertFalse(store.isDependencySatisfied(store.data.tasks.single { it.id == dependent2Id }))
        store.completeTask(recurringId, now)
        assertTrue(store.isDependencySatisfied(store.data.tasks.single { it.id == dependent2Id }))
        assertEquals(now, store.data.tasks.single { it.id == dependent2Id }.reminderAt)
    }

    @Test
    fun darkModeSettingPersistsAndLegacyJsonKeepsDefaults() {
        assertFalse(store.data.settings.darkMode)
        store.saveAppSettings(store.data.settings.copy(darkMode = true))
        assertTrue(store.data.settings.darkMode)

        val reloaded = DesktopStore(store.dataFile).apply { load() }
        assertTrue(reloaded.data.settings.darkMode)

        val backup = temp.newFile("dark-backup.json").toPath()
        assertTrue(store.exportBackup(backup))
        store.saveAppSettings(store.data.settings.copy(darkMode = false))
        assertNull(store.importBackup(backup))
        assertTrue(store.data.settings.darkMode)

        // Data files from before steps, dependencies and dark mode load with safe defaults.
        val legacyFile = temp.newFile("legacy.json").toPath()
        Files.writeString(
            legacyFile,
            """{"schemaVersion":1,"tasks":[{"id":1,"name":"Alt","categoryId":1}],"settings":{"quietHoursEnabled":true,"quietStartMinute":1320,"quietEndMinute":420,"defaultMaxEscalation":3,"ttsEnabled":true}}""",
        )
        val legacy = DesktopStore(legacyFile).apply { load() }
        val legacyTask = legacy.data.tasks.single()
        assertTrue(legacyTask.steps.isEmpty())
        assertTrue(legacyTask.dependsOnTaskIds.isEmpty())
        assertFalse(legacy.data.settings.darkMode)
        assertTrue(legacy.data.settings.autoUpdateCheck)
        assertEquals(0L, legacy.data.settings.lastUpdateCheckAt)
    }
}
