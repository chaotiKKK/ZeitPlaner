package de.zeitplaner.app.domain.voice

import de.zeitplaner.app.domain.model.Priority
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.model.ReminderChannels
import de.zeitplaner.app.domain.planner.IsoWeeks
import de.zeitplaner.app.domain.rhythm.RhythmCalculator
import de.zeitplaner.app.domain.planner.PeriodResolver
import de.zeitplaner.app.domain.planner.WeekRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class VoiceParserTest {

    private val now = LocalDateTime.of(2026, 3, 10, 10, 0) // Tuesday, 10:00
    private val today = LocalDate.of(2026, 3, 10)

    private fun epochDay(date: LocalDate): Long = date.toEpochDay()

    // ---------------------------------------------------------------------------------------------
    // Task commands
    // ---------------------------------------------------------------------------------------------

    @Test
    fun parseTask_fullSentenceWithDurationDateCategoryAndPriority() {
        val draft = VoiceParser.parseTask(
            "Wäsche waschen 45 Minuten morgen 18 Uhr Kategorie Wäsche Priorität hoch",
            now,
            listOf("Wäsche", "Kind"),
        )
        assertEquals("Wäsche waschen", draft.name)
        assertEquals(45, draft.estimatedMinutes)
        assertEquals("Wäsche", draft.categoryName)
        assertEquals(Priority.HIGH, draft.priority)
        assertEquals(epochDay(LocalDate.of(2026, 3, 11)), draft.reminderDateEpochDay)
        assertEquals(18 * 60, draft.reminderMinuteOfDay)
    }

    @Test
    fun parseTask_weeklyOnSpecificWeekdaySetsAnchorAndRecurrence() {
        val draft = VoiceParser.parseTask("Aufräumen jeden Samstag 30 Minuten", now)
        assertEquals("Aufräumen", draft.name)
        assertEquals(30, draft.estimatedMinutes)
        assertEquals(RecurrenceType.WEEKLY, draft.recurrence)
        assertEquals(epochDay(LocalDate.of(2026, 3, 14)), draft.startDateEpochDay)
    }

    @Test
    fun parseTask_everyNWeeksWithWeekdaysOnly() {
        val draft = VoiceParser.parseTask("Steuerunterlagen alle 3 Wochen 2 Stunden nur werktags", now)
        assertEquals("Steuerunterlagen", draft.name)
        assertEquals(RecurrenceType.EVERY_N_WEEKS, draft.recurrence)
        assertEquals(3, draft.recurrenceNWeeks)
        assertEquals(120, draft.estimatedMinutes)
        assertTrue(draft.weekdaysOnly)
        assertFalse(draft.weekendOnly)
    }

    @Test
    fun parseTask_dailyWithTimeWindow() {
        val draft = VoiceParser.parseTask("Zimmer aufräumen täglich 20 Minuten zwischen 16 und 18 Uhr", now)
        assertEquals("Zimmer aufräumen", draft.name)
        assertEquals(RecurrenceType.DAILY, draft.recurrence)
        assertEquals(20, draft.estimatedMinutes)
        assertEquals(16 * 60, draft.timeWindowStartMinute)
        assertEquals(18 * 60, draft.timeWindowEndMinute)
        assertEquals(epochDay(today), draft.startDateEpochDay)
    }

    @Test
    fun parseTask_durationsInWordsAndDecimals() {
        assertEquals(30, VoiceParser.parseTask("Tisch decken halbe Stunde", now).estimatedMinutes)
        assertEquals(60, VoiceParser.parseTask("Wäsche waschen eine Stunde", now).estimatedMinutes)
        assertEquals(90, VoiceParser.parseTask("Großputz 1 Stunde 30 Minuten", now).estimatedMinutes)
        assertEquals(150, VoiceParser.parseTask("Kochen 2,5 Stunden", now).estimatedMinutes)
        assertEquals(45, VoiceParser.parseTask("Boden wischen dreiviertel Stunde", now).estimatedMinutes)
        assertEquals(90, VoiceParser.parseTask("Umzug eineinhalb Stunden", now).estimatedMinutes)
        assertEquals(30, VoiceParser.parseTask("Fenster putzen eine halbe Stunde", now).estimatedMinutes)
    }

    @Test
    fun parseTask_durationIsClampedToFiveThroughSixHundred() {
        val tooLong = VoiceParser.parseTask("Riesig 20 Stunden", now)
        assertEquals(600, tooLong.estimatedMinutes)
        assertEquals("Riesig", tooLong.name)

        val tooShort = VoiceParser.parseTask("Winzig 2 Minuten", now)
        assertEquals(5, tooShort.estimatedMinutes)
        assertEquals("Winzig", tooShort.name)
    }

    @Test
    fun parseTask_tagsAreExtractedWithoutChangingTitle() {
        val draft = VoiceParser.parseTask("Bericht schreiben #arbeit #steuer 90 Minuten", now)
        assertEquals("Bericht schreiben", draft.name)
        assertEquals(listOf("arbeit", "steuer"), draft.tags)
        assertEquals(90, draft.estimatedMinutes)
    }

    @Test
    fun parseTask_colonTimeAndTomorrow() {
        val draft = VoiceParser.parseTask("Müll rausbringen morgen 18:30 Uhr", now)
        assertEquals("Müll rausbringen", draft.name)
        assertEquals(epochDay(LocalDate.of(2026, 3, 11)), draft.reminderDateEpochDay)
        assertEquals(18 * 60 + 30, draft.reminderMinuteOfDay)
        assertNull(draft.estimatedMinutes)
    }

    @Test
    fun parseTask_timeWithoutDateUsesTodayIfStillAheadElseTomorrow() {
        val morning = VoiceParser.parseTask("Anrufen um 18 Uhr", now)
        assertEquals(epochDay(today), morning.reminderDateEpochDay)
        assertEquals(18 * 60, morning.reminderMinuteOfDay)

        val evening = VoiceParser.parseTask("Anrufen um 18 Uhr", LocalDateTime.of(2026, 3, 10, 19, 0))
        assertEquals(epochDay(LocalDate.of(2026, 3, 11)), evening.reminderDateEpochDay)
        assertEquals(18 * 60, evening.reminderMinuteOfDay)
    }

    @Test
    fun parseTask_explicitPriorities() {
        assertEquals(Priority.CRITICAL, VoiceParser.parseTask("Papierkram ordnen Priorität kritisch", now).priority)
        assertEquals(Priority.LOW, VoiceParser.parseTask("Papierkram ordnen Priorität niedrig", now).priority)
        assertEquals(Priority.MEDIUM, VoiceParser.parseTask("Papierkram ordnen Priorität mittel", now).priority)
        assertEquals(Priority.HIGH, VoiceParser.parseTask("Papierkram ordnen Priorität hoch", now).priority)
        assertEquals(Priority.CRITICAL, VoiceParser.parseTask("Papierkram ordnen sehr dringend", now).priority)
        assertEquals("Papierkram ordnen", VoiceParser.parseTask("Papierkram ordnen Priorität kritisch", now).name)
    }

    @Test
    fun parseTask_recurrenceKeywords() {
        assertEquals(RecurrenceType.DAILY, VoiceParser.parseTask("Zähne putzen täglich", now).recurrence)
        assertEquals(RecurrenceType.WEEKLY, VoiceParser.parseTask("Staubsaugen wöchentlich", now).recurrence)
        assertEquals(RecurrenceType.MONTHLY, VoiceParser.parseTask("Filter wechseln monatlich", now).recurrence)
        assertEquals(RecurrenceType.QUARTERLY, VoiceParser.parseTask("Rauchmelder prüfen quartalsweise", now).recurrence)
        assertEquals(RecurrenceType.YEARLY, VoiceParser.parseTask("Versicherung prüfen jährlich", now).recurrence)
        assertEquals(RecurrenceType.ONCE, VoiceParser.parseTask("Umzug einmalig", now).recurrence)
        assertEquals(RecurrenceType.QUARTERLY, VoiceParser.parseTask("Wartung alle drei Monate", now).recurrence)
    }

    @Test
    fun parseTask_allowedWeeksAndWeekendConstraint() {
        val kw = VoiceParser.parseTask("Hecke schneiden KW 10 bis 14", now)
        assertEquals("Hecke schneiden", kw.name)
        assertEquals(listOf(10, 11, 12, 13, 14), kw.allowedWeeks)

        val list = VoiceParser.parseTask("Hecke schneiden nur KW 12 und 14", now)
        assertEquals(listOf(12, 14), list.allowedWeeks)

        val weekend = VoiceParser.parseTask("Fenster putzen nur am Wochenende 60 Minuten", now)
        assertEquals("Fenster putzen", weekend.name)
        assertEquals(60, weekend.estimatedMinutes)
        assertTrue(weekend.weekendOnly)
        assertFalse(weekend.weekdaysOnly)
    }

    @Test
    fun parseTask_bareCategoryNameMatchesWithoutRemovingItFromTitle() {
        val draft = VoiceParser.parseTask("Wäsche sortieren 20 Minuten", now, listOf("Wäsche", "Kind"))
        assertEquals("Wäsche sortieren", draft.name)
        assertEquals("Wäsche", draft.categoryName)
        assertEquals(20, draft.estimatedMinutes)
    }

    @Test
    fun parseTask_emptyOrNoiseInputFallsBackToDefaultTitle() {
        val draft = VoiceParser.parseTask("   ", now)
        assertEquals("Neue Aufgabe", draft.name)
        assertNull(draft.estimatedMinutes)
        assertNull(draft.recurrence)
        assertNull(draft.reminderMinuteOfDay)
    }

    // ---------------------------------------------------------------------------------------------
    // Period commands
    // ---------------------------------------------------------------------------------------------

    @Test
    fun parsePeriod_monthWithYear() {
        val parsed = VoiceParser.parsePeriod("März 2026", today, 2026)
        assertNotNull(parsed)
        parsed!!
        assertEquals(2026, parsed.year)
        assertEquals(10, parsed.startWeek)
        assertEquals(13, parsed.endWeek)
        val span = PeriodResolver.month(2026, 3)
        assertEquals(span.start.week, parsed.startWeek)
        assertEquals(span.end.week, parsed.endWeek)
    }

    @Test
    fun parsePeriod_quartersInDifferentNotations() {
        val q2 = VoiceParser.parsePeriod("Q2 2026", today, 2026)!!
        assertEquals(2026, q2.year)
        assertEquals(14, q2.startWeek)
        assertEquals(26, q2.endWeek)
        assertEquals("Q2 2026", q2.label)

        val second = VoiceParser.parsePeriod("im 2. Quartal", today, 2026)!!
        assertEquals(2026, second.year)
        assertEquals(14, second.startWeek)
        assertEquals(26, second.endWeek)

        val fourth = VoiceParser.parsePeriod("4. Quartal 2026", today, 2026)!!
        assertEquals(40, fourth.startWeek)
        assertEquals(53, fourth.endWeek)

        val worded = VoiceParser.parsePeriod("drittes Quartal 2025", today, 2026)!!
        assertEquals(2025, worded.year)
        assertEquals(27, worded.startWeek)
        assertEquals(39, worded.endWeek)
    }

    @Test
    fun parsePeriod_calendarWeekRanges() {
        val parsed = VoiceParser.parsePeriod("KW 10 bis 20", today, 2026)!!
        assertEquals(2026, parsed.year)
        assertEquals(10, parsed.startWeek)
        assertEquals(20, parsed.endWeek)

        val single = VoiceParser.parsePeriod("Kalenderwoche 5", today, 2026)!!
        assertEquals(5, single.startWeek)
        assertEquals(5, single.endWeek)
    }

    @Test
    fun parsePeriod_relativeWeeks() {
        val next = VoiceParser.parsePeriod("nächste Woche", today, 2026)!!
        assertEquals(2026, next.year)
        assertEquals(12, next.startWeek)
        assertEquals(12, next.endWeek)

        val current = VoiceParser.parsePeriod("diese Woche", today, 2026)!!
        assertEquals(11, current.startWeek)
        assertEquals(11, current.endWeek)

        val overnext = VoiceParser.parsePeriod("übernächste Woche", today, 2026)!!
        assertEquals(13, overnext.startWeek)
        assertEquals(13, overnext.endWeek)
    }

    @Test
    fun parsePeriod_relativeWeekCrossesIntoNextYear() {
        val parsed = VoiceParser.parsePeriod("nächste Woche", LocalDate.of(2026, 12, 29), 2026)!!
        assertEquals(2027, parsed.year)
        assertEquals(1, parsed.startWeek)
        assertEquals(1, parsed.endWeek)
    }

    @Test
    fun parsePeriod_nextYearAndWholeYear() {
        val nextYear = VoiceParser.parsePeriod("nächstes Jahr", today, 2026)!!
        assertEquals(2027, nextYear.year)
        assertEquals(1, nextYear.startWeek)
        assertEquals(IsoWeeks.weeksInYear(2027), nextYear.endWeek)

        val whole = VoiceParser.parsePeriod("ganzes Jahr", today, 2026)!!
        assertEquals(2026, whole.year)
        assertEquals(1, whole.startWeek)
        assertEquals(53, whole.endWeek)
    }

    @Test
    fun parsePeriod_monthWithoutYearUsesDefaultYear() {
        val parsed = VoiceParser.parsePeriod("Dezember", today, 2026)!!
        val expected = PeriodResolver.month(2026, 12)
        assertEquals(2026, parsed.year)
        assertEquals(expected.start.week, parsed.startWeek)
        assertEquals(expected.end.week, parsed.endWeek)
    }

    @Test
    fun parsePeriod_relativeMonths() {
        val nextMonth = VoiceParser.parsePeriod("nächsten Monat", today, 2026)!!
        val expected = PeriodResolver.month(2026, 4)
        assertEquals(2026, nextMonth.year)
        assertEquals(expected.start.week, nextMonth.startWeek)
        assertEquals(expected.end.week, nextMonth.endWeek)

        val thisMonth = VoiceParser.parsePeriod("diesen Monat", today, 2026)!!
        val march = PeriodResolver.month(2026, 3)
        assertEquals(march.start.week, thisMonth.startWeek)
        assertEquals(march.end.week, thisMonth.endWeek)
    }

    @Test
    fun parsePeriod_rejectsUnknownOrInvalidInput() {
        assertNull(VoiceParser.parsePeriod("", today, 2026))
        assertNull(VoiceParser.parsePeriod("irgendwann", today, 2026))
        assertNull(VoiceParser.parsePeriod("KW 60", today, 2026))
        assertNull(VoiceParser.parsePeriod("KW 20 bis 10", today, 2026))
        assertNull(VoiceParser.parsePeriod("KW 0", today, 2026))
    }

    @Test
    fun parseStartWeek_returnsFirstWeekOfParsedPeriod() {
        assertEquals(WeekRef(2026, 40), VoiceParser.parseStartWeek("ab KW 40", today, 2026))
        assertEquals(WeekRef(2026, 12), VoiceParser.parseStartWeek("nächste Woche", today, 2026))

        val march = VoiceParser.parsePeriod("im März 2027", today, 2026)!!
        assertEquals(WeekRef(2027, march.startWeek), VoiceParser.parseStartWeek("im März 2027", today, 2026))
        assertNull(VoiceParser.parseStartWeek("quatsch", today, 2026))
    }

    // ---------------------------------------------------------------------------------------------
    // Routine commands
    // ---------------------------------------------------------------------------------------------

    @Test
    fun parseRoutine_dailyWithTimeDurationAndReminderLead() {
        val draft = VoiceParser.parseRoutine(
            "Zähne putzen täglich 7 Uhr 5 Minuten Erinnerung 10 Minuten vorher",
            now,
        )
        assertEquals("Zähne putzen", draft.name)
        assertEquals(RhythmCalculator.ALL_DAYS_MASK, draft.daysMask)
        assertEquals(7 * 60, draft.startMinute)
        assertEquals(5, draft.durationMinutes)
        assertEquals(true, draft.reminderEnabled)
        assertEquals(10, draft.reminderLeadMinutes)
        assertNull(draft.channels)
        assertNull(draft.maxEscalation)
    }

    @Test
    fun parseRoutine_weekdayListWithCategoryAndColonTime() {
        val draft = VoiceParser.parseRoutine(
            "Wäsche waschen montags und donnerstags 8:30 Uhr 45 Minuten Kategorie Wäsche",
            now,
            listOf("Wäsche", "Kind"),
        )
        assertEquals("Wäsche waschen", draft.name)
        val expectedMask = RhythmCalculator.dayBit(java.time.DayOfWeek.MONDAY) or
            RhythmCalculator.dayBit(java.time.DayOfWeek.THURSDAY)
        assertEquals(expectedMask, draft.daysMask)
        assertEquals(8 * 60 + 30, draft.startMinute)
        assertEquals(45, draft.durationMinutes)
        assertEquals("Wäsche", draft.categoryName)
        assertNull(draft.reminderEnabled)
    }

    @Test
    fun parseRoutine_channelsAndEscalationKeywords() {
        val draft = VoiceParser.parseRoutine(
            "Aufräumen werktags 17:30 Uhr 15 Minuten mit Sprachansage und Vollbild Eskalation 4",
            now,
        )
        assertEquals("Aufräumen", draft.name)
        assertEquals(RhythmCalculator.WEEKDAYS_MASK, draft.daysMask)
        assertEquals(17 * 60 + 30, draft.startMinute)
        assertEquals(15, draft.durationMinutes)
        assertEquals(
            ReminderChannels.NOTIFICATION or ReminderChannels.TTS or ReminderChannels.FULLSCREEN,
            draft.channels,
        )
        assertEquals(4, draft.maxEscalation)
        assertEquals(true, draft.reminderEnabled)
    }

    @Test
    fun parseRoutine_halfHourLeadAndVibrationKeyword() {
        val draft = VoiceParser.parseRoutine(
            "Meditieren täglich 20 Minuten mit Vibration Erinnerung halbe Stunde vorher",
            now,
        )
        assertEquals("Meditieren", draft.name)
        assertEquals(RhythmCalculator.ALL_DAYS_MASK, draft.daysMask)
        assertEquals(20, draft.durationMinutes)
        assertEquals(true, draft.reminderEnabled)
        assertEquals(30, draft.reminderLeadMinutes)
        assertEquals(
            ReminderChannels.NOTIFICATION or ReminderChannels.VIBRATION,
            draft.channels,
        )
    }

    @Test
    fun parseRoutine_hourLeadIsClampedToSupportedMaximum() {
        val twoHours = VoiceParser.parseRoutine("Lesen jeden Tag 30 Minuten Erinnerung 2 Stunden vorher", now)
        assertEquals("Lesen", twoHours.name)
        assertEquals(120, twoHours.reminderLeadMinutes)

        val clamped = VoiceParser.parseRoutine("Lesen jeden Tag 30 Minuten Erinnerung 9 Stunden vorher", now)
        assertEquals(240, clamped.reminderLeadMinutes)

        val snapped = VoiceParser.parseRoutine("Lesen jeden Tag 30 Minuten Erinnerung 7 Minuten vorher", now)
        assertEquals(5, snapped.reminderLeadMinutes)
        val snappedUp = VoiceParser.parseRoutine("Lesen jeden Tag 30 Minuten Erinnerung 8 Minuten vorher", now)
        assertEquals(10, snappedUp.reminderLeadMinutes)
    }

    @Test
    fun parseRoutine_disabledReminderAndSingleWeekday() {
        val draft = VoiceParser.parseRoutine("Müll rausbringen jeden Dienstag 18 Uhr ohne Erinnerung", now)
        assertEquals("Müll rausbringen", draft.name)
        assertEquals(RhythmCalculator.dayBit(java.time.DayOfWeek.TUESDAY), draft.daysMask)
        assertEquals(18 * 60, draft.startMinute)
        assertEquals(false, draft.reminderEnabled)
        assertNull(draft.reminderLeadMinutes)
    }

    @Test
    fun parseRoutine_emptyInputUsesRoutineFallbackTitle() {
        val draft = VoiceParser.parseRoutine("   ", now)
        assertEquals("Neue Routine", draft.name)
        assertNull(draft.daysMask)
        assertNull(draft.startMinute)
        assertNull(draft.durationMinutes)
        assertNull(draft.reminderEnabled)
    }
}
