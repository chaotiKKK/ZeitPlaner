package de.zeitplaner.app.domain.voice

import de.zeitplaner.app.domain.model.Priority
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.model.ReminderChannels
import de.zeitplaner.app.domain.planner.IsoWeeks
import de.zeitplaner.app.domain.planner.PeriodResolver
import de.zeitplaner.app.domain.planner.WeekRef
import de.zeitplaner.app.domain.rhythm.RhythmCalculator
import de.zeitplaner.app.domain.rhythm.RoutineReminderCalculator
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

data class ParsedTaskDraft(
    val name: String,
    val estimatedMinutes: Int? = null,
    val categoryName: String? = null,
    val priority: Priority? = null,
    val recurrence: RecurrenceType? = null,
    val recurrenceNWeeks: Int? = null,
    val weekdaysOnly: Boolean = false,
    val weekendOnly: Boolean = false,
    val allowedWeeks: List<Int> = emptyList(),
    val timeWindowStartMinute: Int? = null,
    val timeWindowEndMinute: Int? = null,
    val reminderDateEpochDay: Long? = null,
    val reminderMinuteOfDay: Int? = null,
    val startDateEpochDay: Long? = null,
    val tags: List<String> = emptyList(),
)

data class ParsedRoutineDraft(
    val name: String,
    val daysMask: Int? = null,
    val startMinute: Int? = null,
    val durationMinutes: Int? = null,
    val categoryName: String? = null,
    val reminderEnabled: Boolean? = null,
    val reminderLeadMinutes: Int? = null,
    val channels: Int? = null,
    val maxEscalation: Int? = null,
)

data class ParsedPeriod(
    val year: Int,
    val startWeek: Int,
    val endWeek: Int,
    val label: String? = null,
)

/**
 * Deterministic German voice/text command parser. It is pure JVM code and unit tested.
 *
 * Example task commands:
 *  - "Wäsche waschen 45 Minuten morgen 18 Uhr Kategorie Wäsche Priorität hoch"
 *  - "Aufräumen jeden Samstag 30 Minuten"
 *  - "Steuerunterlagen alle 3 Wochen 2 Stunden nur werktags"
 *  - "Zimmer aufräumen täglich 20 Minuten zwischen 16 und 18 Uhr"
 *
 * Example period commands:
 *  - "März 2026", "Q1 2026", "KW 10 bis 20", "nächste Woche", "im 2. Quartal"
 */
object VoiceParser {
    private val ignoreCase = RegexOption.IGNORE_CASE

    private val units = mapOf(
        "null" to 0, "ein" to 1, "eine" to 1, "einen" to 1, "einer" to 1, "eins" to 1,
        "zwei" to 2, "drei" to 3, "vier" to 4, "fünf" to 5, "sechs" to 6,
        "sieben" to 7, "acht" to 8, "neun" to 9,
    )
    private val teens = mapOf(
        "zehn" to 10, "elf" to 11, "zwölf" to 12, "dreizehn" to 13, "vierzehn" to 14,
        "fünfzehn" to 15, "sechzehn" to 16, "siebzehn" to 17, "achtzehn" to 18, "neunzehn" to 19,
    )
    private val tens = mapOf(
        "zwanzig" to 20, "dreißig" to 30, "dreissig" to 30, "vierzig" to 40,
        "fünfzig" to 50, "sechzig" to 60, "siebzig" to 70, "achtzig" to 80, "neunzig" to 90,
    )

    private val weekdayMap = mapOf(
        "montag" to DayOfWeek.MONDAY,
        "dienstag" to DayOfWeek.TUESDAY,
        "mittwoch" to DayOfWeek.WEDNESDAY,
        "donnerstag" to DayOfWeek.THURSDAY,
        "freitag" to DayOfWeek.FRIDAY,
        "samstag" to DayOfWeek.SATURDAY,
        "sonntag" to DayOfWeek.SUNDAY,
    )

    private val monthMap: Map<String, Int> = buildMap {
        val german = listOf(
            "januar", "februar", "märz", "april", "mai", "juni",
            "juli", "august", "september", "oktober", "november", "dezember",
        )
        german.forEachIndexed { index, name -> put(name, index + 1) }
        put("maerz", 3)
        put("jan", 1)
        put("feb", 2)
        put("mär", 3)
        put("mrz", 3)
        put("apr", 4)
        put("jun", 6)
        put("jul", 7)
        put("aug", 8)
        put("sep", 9)
        put("sept", 9)
        put("okt", 10)
        put("nov", 11)
        put("dez", 12)
        // English fallback
        put("january", 1)
        put("february", 2)
        put("march", 3)
        put("may", 5)
        put("june", 6)
        put("july", 7)
        put("october", 10)
        put("december", 12)
    }
    private val monthKeysSorted = monthMap.keys.sortedByDescending { it.length }
    private val monthAlternation = monthKeysSorted.joinToString("|") { Regex.escape(it) }

    // ---------------------------------------------------------------------------------------------
    // Task parsing
    // ---------------------------------------------------------------------------------------------

    fun parseTask(
        rawText: String,
        now: LocalDateTime = LocalDateTime.now(),
        categories: List<String> = emptyList(),
    ): ParsedTaskDraft {
        val today = now.toLocalDate()
        val nowMinute = now.hour * 60 + now.minute
        val work = Work(rawText)

        // Hashtags -> tags
        val tags = mutableListOf<String>()
        work.removeAll(Regex("""#([\p{L}\p{N}_-]+)""")) { match ->
            val tag = match.groupValues[1].trim()
            if (tag.isNotEmpty() && tags.none { it.equals(tag, ignoreCase = true) }) tags.add(tag)
        }

        // Explicit category: "Kategorie Wäsche"
        var categoryName: String? = null
        if (categories.isNotEmpty()) {
            for (name in categories.sortedByDescending { it.length }) {
                val regex = Regex(
                    """(?<![\p{L}\p{N}])kategorie\s+${Regex.escape(name)}(?![\p{L}\p{N}])""",
                    ignoreCase,
                )
                if (work.findAndRemove(regex) != null) {
                    categoryName = name
                    break
                }
            }
        }

        // Recurrence
        var recurrence: RecurrenceType? = null
        var recurrenceNWeeks: Int? = null
        var weekdaysOnly = false
        var weekendOnly = false
        var recurrenceAnchorDate: LocalDate? = null

        val everyNWeeks = Regex("""\balle\s+(\d{1,2}|[\p{L}]+)\s+wochen?\b""", ignoreCase)
        work.findAndRemove(everyNWeeks) { match ->
            val n = parseCountToken(match.groupValues[1])
            if (n != null) {
                val clamped = n.coerceIn(1, 12)
                if (clamped <= 1) {
                    recurrence = RecurrenceType.WEEKLY
                } else {
                    recurrence = RecurrenceType.EVERY_N_WEEKS
                    recurrenceNWeeks = clamped
                }
            }
        }?.let { match ->
            if (recurrence == null) {
                // Unparseable count (e.g. "alle vielen Wochen"): restore semantics by ignoring it.
                check(match.groupValues[1].isNotEmpty())
            }
        }

        if (recurrence == null) {
            val everyWeekend = Regex("""\b(?:jedes|an\s+jedem)\s+wochenende\b""", ignoreCase)
            if (work.findAndRemove(everyWeekend) != null) {
                recurrence = RecurrenceType.WEEKLY
                weekendOnly = true
                recurrenceAnchorDate = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY))
            }
        }

        if (recurrence == null) {
            val weekdayRecurring = Regex(
                """\b(?:jeden\s+(montag|dienstag|mittwoch|donnerstag|freitag|samstag|sonntag)|(montags|dienstags|mittwochs|donnerstags|freitags|samstags|sonntags))\b""",
                ignoreCase,
            )
            val weekdayMatch = work.findAndRemove(weekdayRecurring)
            if (weekdayMatch != null) {
                val weekdayWord = weekdayMatch.groupValues[1].ifEmpty { weekdayMatch.groupValues[2].removeSuffix("s") }
                val day = weekdayMap[weekdayWord.lowercase(Locale.GERMAN)]
                if (day != null) {
                    recurrence = RecurrenceType.WEEKLY
                    recurrenceAnchorDate = today.with(TemporalAdjusters.nextOrSame(day))
                }
            }
        }

        if (recurrence == null) {
            val singlePatterns = listOf(
                Regex("""\b(?:jeden\s+tag|täglich|taeglich|tägliche[n]?)\b""", ignoreCase) to RecurrenceType.DAILY,
                Regex("""\b(?:jede[n]?\s+woche|wöchentlich|woechentlich|wöchentliche[n]?)\b""", ignoreCase) to RecurrenceType.WEEKLY,
                Regex("""\b(?:alle\s+(?:3|drei)\s+monate|quartalsweise|jedes\s+quartal|vierteljährlich|vierteljaehrlich)\b""", ignoreCase) to RecurrenceType.QUARTERLY,
                Regex("""\b(?:jeden\s+monat|monatlich|monatliche[n]?)\b""", ignoreCase) to RecurrenceType.MONTHLY,
                Regex("""\b(?:jedes\s+jahr|jährlich|jaehrlich|jährliche[n]?|einmal\s+im\s+jahr)\b""", ignoreCase) to RecurrenceType.YEARLY,
                Regex("""\b(?:einmalig|einmal)\b""", ignoreCase) to RecurrenceType.ONCE,
            )
            for ((pattern, type) in singlePatterns) {
                if (work.findAndRemove(pattern) != null) {
                    recurrence = type
                    break
                }
            }
        }

        // Priority
        var priority: Priority? = null
        val explicitPriority = Regex(
            """\b(?:mit\s+)?priorität\s+(sehr\s+hoch|sehr\s+dringend|niedrige?|geringe?|niedrig|gering|mittlere?|normale?|mittel|normal|hohe?|hoch|kritische?|kritisch)\b""",
            ignoreCase,
        )
        work.findAndRemove(explicitPriority) { match ->
            priority = priorityFromWord(match.groupValues[1])
        }
        if (priority == null) {
            val critical = Regex("""\b(?:sehr\s+dringend|höchste\s+priorität|hoechste\s+prioritaet|kritisch)\b""", ignoreCase)
            if (work.findAndRemove(critical) != null) priority = Priority.CRITICAL
        }
        if (priority == null) {
            val high = Regex("""\b(?:dringend|dringende?|hohe\s+priorität|hohe\s+prioritaet)\b""", ignoreCase)
            if (work.findAndRemove(high) != null) priority = Priority.HIGH
        }
        if (priority == null) {
            val low = Regex("""\b(?:niedrige\s+priorität|niedrige\s+prioritaet|geringe\s+priorität|geringe\s+prioritaet)\b""", ignoreCase)
            if (work.findAndRemove(low) != null) priority = Priority.LOW
        }

        // Weekday / weekend constraints
        val weekdaysRegex = Regex(
            """\b(?:nur\s+)?(?:werktags?|unter\s+der\s+woche|montags\s+bis\s+freitags)\b""",
            ignoreCase,
        )
        if (work.findAndRemove(weekdaysRegex) != null) {
            weekdaysOnly = true
        }
        val weekendRegex = Regex(
            """\b(?:(?:nur\s+)?(?:am\s+|ans?\s+)?wochenende?|(?:nur\s+)?(?:samstags?\s+und\s+sonntags?|sonntags?\s+und\s+samstags?))\b""",
            ignoreCase,
        )
        if (work.findAndRemove(weekendRegex) != null) {
            weekendOnly = true
            weekdaysOnly = false
        }

        // Allowed calendar weeks (e.g. "nur KW 12", "KW 10 bis 14", "KW 10, 12 und 14")
        var allowedWeeks: List<Int> = emptyList()
        val kwListRegex = Regex(
            """\b(?:nur\s+)?(?:in\s+)?(?:den\s+)?(?:kalenderwochen?|kw)\s*(\d{1,2}(?:\s*(?:bis|[-–])\s*\d{1,2})?(?:\s*(?:,|und)\s*\d{1,2}(?:\s*(?:bis|[-–])\s*\d{1,2})?)*)""",
            ignoreCase,
        )
        work.findAndRemove(kwListRegex) { match ->
            val parsed = parseWeekList(match.groupValues[1])
            if (parsed.isNotEmpty()) allowedWeeks = parsed
        }

        // Time windows (must run before the reminder time regex)
        var timeWindowStart: Int? = null
        var timeWindowEnd: Int? = null
        var windowFound = false
        val betweenRegex = Regex(
            """\b(?:zwischen|von)\s+(\d{1,2})(?::(\d{2}))?\s*(?:uhr\s*)?(?:und|bis)\s+(\d{1,2})(?::(\d{2}))?\s*uhr\b""",
            ignoreCase,
        )
        work.findAndRemove(betweenRegex) { match ->
            val start = parseTime(match.groupValues[1], match.groupValues[2])
            val end = parseTime(match.groupValues[3], match.groupValues[4])
            if (start != null && end != null) {
                timeWindowStart = start
                timeWindowEnd = end
                windowFound = true
            }
        }
        if (!windowFound) {
            val fromRegex = Regex(
                """\b(?:ab|nach|frühestens|fruehestens|nicht\s+vor)\s+(\d{1,2})(?::(\d{2}))?\s*uhr\b""",
                ignoreCase,
            )
            work.findAndRemove(fromRegex) { match ->
                val start = parseTime(match.groupValues[1], match.groupValues[2])
                if (start != null) {
                    timeWindowStart = start
                    timeWindowEnd = 23 * 60 + 59
                    windowFound = true
                }
            }
        }
        if (!windowFound) {
            val untilRegex = Regex(
                """\b(?:bis|vor|spätestens|spaetestens)\s+(\d{1,2})(?::(\d{2}))?\s*uhr\b""",
                ignoreCase,
            )
            work.findAndRemove(untilRegex) { match ->
                val end = parseTime(match.groupValues[1], match.groupValues[2])
                if (end != null) {
                    timeWindowStart = 0
                    timeWindowEnd = end
                    windowFound = true
                }
            }
        }

        // Dates
        var explicitDate: LocalDate? = null
        val overmorrow = Regex("""\b(?:übermorgen|uebermorgen)\b""", ignoreCase)
        if (explicitDate == null && work.findAndRemove(overmorrow) != null) {
            explicitDate = today.plusDays(2)
        }
        val todayRegex = Regex("""\bheute\b""", ignoreCase)
        if (explicitDate == null && work.findAndRemove(todayRegex) != null) {
            explicitDate = today
        }
        val tomorrowRegex = Regex("""\bmorgen\b""", ignoreCase)
        if (explicitDate == null && work.findAndRemove(tomorrowRegex) != null) {
            explicitDate = today.plusDays(1)
        }

        if (explicitDate == null) {
            val numericDate = Regex(
                """\b(?:am\s+|den\s+)?(\d{1,2})\.\s*(\d{1,2})\.(?:\s*(\d{4}|\d{2}))?(?!\d)""",
                ignoreCase,
            )
            val match = numericDate.find(work.value)
            if (match != null) {
                val day = match.groupValues[1].toIntOrNull()
                val month = match.groupValues[2].toIntOrNull()
                val yearText = match.groupValues[3]
                val date = parseDateWithOptionalYear(day, month, yearText, today)
                if (date != null) {
                    explicitDate = date
                    work.removeRange(match.range)
                }
            }
        }

        if (explicitDate == null) {
            val monthDate = Regex(
                """\b(?:am\s+|den\s+)?(\d{1,2})\.?\s+($monthAlternation)(?:\s+(\d{4}))?\b""",
                ignoreCase,
            )
            val match = monthDate.find(work.value)
            if (match != null) {
                val day = match.groupValues[1].toIntOrNull()
                val month = monthMap[match.groupValues[2].lowercase(Locale.GERMAN)]
                val yearText = match.groupValues[3]
                val date = parseDateWithOptionalYear(day, month, yearText, today)
                if (date != null) {
                    explicitDate = date
                    work.removeRange(match.range)
                }
            }
        }

        if (explicitDate == null) {
            val weekdayDate = Regex(
                """\b(am\s+|nächsten\s+|naechsten\s+|kommenden\s+)(montag|dienstag|mittwoch|donnerstag|freitag|samstag|sonntag)\b""",
                ignoreCase,
            )
            val match = weekdayDate.find(work.value)
            if (match != null) {
                val day = weekdayMap[match.groupValues[2].lowercase(Locale.GERMAN)]
                if (day != null) {
                    val prefix = match.groupValues[1].lowercase(Locale.GERMAN).trim()
                    explicitDate = if (prefix == "am") {
                        today.with(TemporalAdjusters.nextOrSame(day))
                    } else {
                        today.with(TemporalAdjusters.next(day))
                    }
                    work.removeRange(match.range)
                }
            }
        }

        if (explicitDate == null) {
            val inDays = Regex("""\bin\s+(\d{1,2}|[\p{L}]+)\s+tagen?\b""", ignoreCase)
            work.findAndRemove(inDays) { match ->
                val n = parseCountToken(match.groupValues[1])
                if (explicitDate == null && n != null && n in 1..365) explicitDate = today.plusDays(n.toLong())
            }
            val inWeeks = Regex("""\bin\s+(\d{1,2}|[\p{L}]+)\s+wochen?\b""", ignoreCase)
            if (explicitDate == null) {
                work.findAndRemove(inWeeks) { match ->
                    val n = parseCountToken(match.groupValues[1])
                    if (explicitDate == null && n != null && n in 1..52) explicitDate = today.plusWeeks(n.toLong())
                }
            }
        }

        // Reminder time ("um 18 Uhr", "18:30 Uhr", "18 Uhr 30")
        var timeFound: Int? = null
        val colonTime = Regex("""\b(?:um\s+)?(\d{1,2}):(\d{2})(?:\s*uhr)?\b""", ignoreCase)
        work.findAndRemove(colonTime) { match ->
            val parsed = parseTime(match.groupValues[1], match.groupValues[2])
            if (parsed != null) timeFound = parsed
        }
        if (timeFound == null) {
            val uhrTime = Regex("""\b(?:um\s+)?(\d{1,2})\s*uhr(?:\s+(\d{2}))?\b""", ignoreCase)
            work.findAndRemove(uhrTime) { match ->
                val parsed = parseTime(match.groupValues[1], match.groupValues[2])
                if (parsed != null) timeFound = parsed
            }
        }

        // Duration
        val estimatedMinutes = extractDuration(work)

        // Bare category names (do not remove them from the title: "Wäsche waschen" stays intact)
        if (categoryName == null && categories.isNotEmpty()) {
            var bestIndex = Int.MAX_VALUE
            var bestName: String? = null
            for (name in categories.sortedByDescending { it.length }) {
                val regex = Regex("""(?<![\p{L}\p{N}])${Regex.escape(name)}(?![\p{L}\p{N}])""", ignoreCase)
                val match = regex.find(work.value) ?: continue
                if (match.range.first < bestIndex) {
                    bestIndex = match.range.first
                    bestName = name
                }
            }
            categoryName = bestName
        }

        val title = cleanTitle(work.value)

        // Resolve start date and reminder date/time
        val anchorForStart: LocalDate? = when {
            recurrenceAnchorDate != null -> recurrenceAnchorDate
            explicitDate != null -> explicitDate
            recurrence != null -> today
            else -> null
        }

        var reminderDate: LocalDate? = null
        var reminderMinute: Int? = null
        if (timeFound != null) {
            reminderMinute = timeFound
            reminderDate = when {
                explicitDate != null -> explicitDate
                recurrenceAnchorDate != null -> {
                    var date = recurrenceAnchorDate
                    if (date == today && timeFound <= nowMinute) date = date.plusWeeks(1)
                    date
                }
                timeFound > nowMinute -> today
                else -> today.plusDays(1)
            }
        } else if (explicitDate != null) {
            reminderDate = explicitDate
            reminderMinute = 9 * 60
        }

        return ParsedTaskDraft(
            name = title,
            estimatedMinutes = estimatedMinutes,
            categoryName = categoryName,
            priority = priority,
            recurrence = recurrence,
            recurrenceNWeeks = recurrenceNWeeks,
            weekdaysOnly = weekdaysOnly,
            weekendOnly = weekendOnly,
            allowedWeeks = allowedWeeks,
            timeWindowStartMinute = timeWindowStart,
            timeWindowEndMinute = timeWindowEnd,
            reminderDateEpochDay = reminderDate?.toEpochDay(),
            reminderMinuteOfDay = reminderMinute,
            startDateEpochDay = anchorForStart?.toEpochDay(),
            tags = tags,
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Routine parsing
    // ---------------------------------------------------------------------------------------------

    /**
     * Parses a German routine command, for example:
     *  - "Zähne putzen täglich 7 Uhr 5 Minuten Erinnerung 10 Minuten vorher"
     *  - "Wäsche waschen montags und donnerstags 8:30 Uhr 45 Minuten Kategorie Wäsche"
     *  - "Aufräumen werktags 17:30 Uhr 15 Minuten mit Sprachansage und Vollbild Eskalation 4"
     *  - "Müll rausbringen jeden Dienstag 18 Uhr ohne Erinnerung"
     *
     * Unspecified fields stay null so the editor can keep its defaults.
     */
    fun parseRoutine(
        rawText: String,
        now: LocalDateTime = LocalDateTime.now(),
        categories: List<String> = emptyList(),
    ): ParsedRoutineDraft {
        val work = Work(rawText)

        var categoryName: String? = null
        if (categories.isNotEmpty()) {
            for (name in categories.sortedByDescending { it.length }) {
                val regex = Regex(
                    """(?<![\p{L}\p{N}])kategorie\s+${Regex.escape(name)}(?![\p{L}\p{N}])""",
                    ignoreCase,
                )
                if (work.findAndRemove(regex) != null) {
                    categoryName = name
                    break
                }
            }
        }

        var reminderEnabled: Boolean? = null
        var reminderLead: Int? = null
        var channels: Int? = null
        var maxEscalation: Int? = null

        val noReminder = Regex(
            """\b(?:keine\s+erinnerung|ohne\s+erinnerung|erinnerung\s+(?:aus|ausgeschaltet|deaktiviert|abschalten)|nicht\s+erinnern)\b""",
            ignoreCase,
        )
        if (work.findAndRemove(noReminder) != null) {
            reminderEnabled = false
        }

        val leadWords = Regex(
            """\b(?:erinnerung\s+)?(?:eine[n]?\s+)?(halbe[n]?|viertel)\s+stunde\s+(?:vorher|früher|frueher|vor\s+beginn|vor\s+der\s+routine|vor\s+start)\b""",
            ignoreCase,
        )
        work.findAndRemove(leadWords) { match ->
            reminderLead = if (match.groupValues[1].lowercase(Locale.GERMAN).startsWith("halb")) 30 else 15
            reminderEnabled = true
        }
        val leadHoursRegex = Regex(
            """\b(?:erinnerung\s+)?(\d{1,2}|[\p{L}]+)\s*stunden?\s+(?:vorher|früher|frueher|vor\s+beginn|vor\s+der\s+routine|vor\s+start)\b""",
            ignoreCase,
        )
        leadHoursRegex.find(work.value)?.let { match ->
            val hours = parseCountToken(match.groupValues[1])
            if (hours != null) {
                work.removeRange(match.range)
                reminderLead = RoutineReminderCalculator.normalizeLead(hours * 60)
                reminderEnabled = true
            }
        }
        val leadMinutesRegex = Regex(
            """\b(?:erinnerung\s+)?(\d{1,3}|[\p{L}]+)\s*(?:minuten?|min\.?)\s+(?:vorher|früher|frueher|vor\s+beginn|vor\s+der\s+routine|vor\s+start)\b""",
            ignoreCase,
        )
        work.findAndRemove(leadMinutesRegex) { match ->
            val minutes = parseCountToken(match.groupValues[1])
            if (minutes != null) {
                reminderLead = RoutineReminderCalculator.normalizeLead(minutes)
                reminderEnabled = true
            }
        }
        val onTime = Regex(
            """\b(?:pünktlich|puenktlich|zur\s+startzeit|zur\s+gleichen\s+zeit|rechtzeitig)\b""",
            ignoreCase,
        )
        if (work.findAndRemove(onTime) != null) {
            if (reminderEnabled == null) reminderEnabled = true
            if (reminderLead == null) reminderLead = 0
        }
        val reminderOn = Regex(
            """\b(?:mit\s+erinnerung|erinnerung\s+(?:an|ein|aktiv)|erinnere\s+mich|erinnern)\b""",
            ignoreCase,
        )
        if (work.findAndRemove(reminderOn) != null && reminderEnabled == null) {
            reminderEnabled = true
        }

        // Negative channel phrase first, then positive channel words.
        val noVibration = Regex("""\b(?:ohne|keine)\s+vibration\b""", ignoreCase)
        work.findAndRemove(noVibration)
        var channelMask = 0
        var channelFound = false
        val channelPatterns = listOf(
            ReminderChannels.VIBRATION to Regex("""\b(?:mit\s+)?vibration\b|\bvibrieren\b""", ignoreCase),
            ReminderChannels.TTS to Regex("""\b(?:mit\s+)?(?:sprachansage|sprachausgabe|ansage|vorlesen|tts)\b""", ignoreCase),
            ReminderChannels.FULLSCREEN to Regex("""\b(?:mit\s+)?vollbild(?:-?erinnerung)?\b""", ignoreCase),
            ReminderChannels.OVERLAY to Regex("""\b(?:mit\s+)?overlay\b""", ignoreCase),
        )
        for ((bit, regex) in channelPatterns) {
            if (work.findAndRemove(regex) != null) {
                channelFound = true
                channelMask = channelMask or bit
            }
        }
        if (channelFound) {
            channels = ReminderChannels.normalizeRoutine(channelMask)
            if (reminderEnabled == null) reminderEnabled = true
        }

        val escalationRegex = Regex(
            """\b(?:eskalation(?:sstufe)?|maximal(?:e)?\s+stufe|bis\s+stufe|stufe)\s*(\d)\b""",
            ignoreCase,
        )
        work.findAndRemove(escalationRegex) { match ->
            val level = match.groupValues[1].toIntOrNull()
            if (level != null && level in 0..5) {
                maxEscalation = level
                if (reminderEnabled == null) reminderEnabled = true
            }
        }

        // Days
        var daysMask: Int? = null
        val dailyRegex = Regex("""\b(?:jeden\s+tag|täglich|taeglich|alle\s+tage|tägliche[n]?)\b""", ignoreCase)
        val weekdaysRegex = Regex("""\b(?:werktags?|unter\s+der\s+woche|montags?\s+bis\s+freitags?)\b""", ignoreCase)
        val weekendRegex = Regex("""\b(?:(?:am\s+)?wochenende?|samstags?\s+und\s+sonntags?|sonntags?\s+und\s+samstags?)\b""", ignoreCase)
        when {
            work.findAndRemove(dailyRegex) != null -> daysMask = RhythmCalculator.ALL_DAYS_MASK
            work.findAndRemove(weekdaysRegex) != null -> daysMask = RhythmCalculator.WEEKDAYS_MASK
            work.findAndRemove(weekendRegex) != null -> daysMask = RhythmCalculator.WEEKEND_MASK
            else -> {
                var mask = 0
                val weekdayList = Regex(
                    """\b(?:jeden\s+|jede\s+|am\s+|an\s+)?(montag|dienstag|mittwoch|donnerstag|freitag|samstag|sonntag)(?:s)?\b""",
                    ignoreCase,
                )
                work.removeAll(weekdayList) { match ->
                    val day = weekdayMap[match.groupValues[1].lowercase(Locale.GERMAN)]
                    if (day != null) mask = mask or RhythmCalculator.dayBit(day)
                }
                if (mask != 0) daysMask = mask
            }
        }

        // Start time
        var startMinute: Int? = null
        val colonTime = Regex("""\b(?:um\s+)?(\d{1,2}):(\d{2})(?:\s*uhr)?\b""", ignoreCase)
        work.findAndRemove(colonTime) { match ->
            val parsed = parseTime(match.groupValues[1], match.groupValues[2])
            if (parsed != null) startMinute = parsed
        }
        if (startMinute == null) {
            val uhrTime = Regex("""\b(?:um\s+)?(\d{1,2})\s*uhr(?:\s+(\d{2}))?\b""", ignoreCase)
            work.findAndRemove(uhrTime) { match ->
                val parsed = parseTime(match.groupValues[1], match.groupValues[2])
                if (parsed != null) startMinute = parsed
            }
        }
        if (startMinute == null) {
            val umTime = Regex("""\bum\s+(\d{1,2})\b""", ignoreCase)
            work.findAndRemove(umTime) { match ->
                val parsed = parseTime(match.groupValues[1], null)
                if (parsed != null) startMinute = parsed
            }
        }

        val durationMinutes = extractDuration(work)

        if (categoryName == null && categories.isNotEmpty()) {
            var bestIndex = Int.MAX_VALUE
            var bestName: String? = null
            for (name in categories.sortedByDescending { it.length }) {
                val regex = Regex("""(?<![\p{L}\p{N}])${Regex.escape(name)}(?![\p{L}\p{N}])""", ignoreCase)
                val match = regex.find(work.value) ?: continue
                if (match.range.first < bestIndex) {
                    bestIndex = match.range.first
                    bestName = name
                }
            }
            categoryName = bestName
        }

        val cleaned = if (work.value.isBlank()) "Neue Routine" else cleanTitle(work.value)
        val name = if (rawText.isBlank()) "Neue Routine" else cleaned

        return ParsedRoutineDraft(
            name = name,
            daysMask = daysMask?.let { RhythmCalculator.normalizeMask(it) }?.takeIf { it != 0 },
            startMinute = startMinute,
            durationMinutes = durationMinutes,
            categoryName = categoryName,
            reminderEnabled = reminderEnabled,
            reminderLeadMinutes = reminderLead,
            channels = channels,
            maxEscalation = maxEscalation,
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Period parsing
    // ---------------------------------------------------------------------------------------------

    fun parsePeriod(
        rawText: String,
        today: LocalDate = LocalDate.now(),
        defaultYear: Int = today.year,
    ): ParsedPeriod? {
        val text = rawText.lowercase(Locale.GERMAN).replace(Regex("\\s+"), " ").trim()
        if (text.isEmpty()) return null

        val explicitYear = Regex("""\b(19\d{2}|20\d{2}|21\d{2})\b""").find(text)?.groupValues?.get(1)?.toIntOrNull()
        val year = explicitYear ?: when {
            Regex("""\b(?:nächstes|naechstes|kommendes)\s+jahr\b""").containsMatchIn(text) -> today.year + 1
            Regex("""\b(?:dieses|aktuelles)\s+jahr\b""").containsMatchIn(text) -> today.year
            else -> defaultYear
        }

        parseQuarter(text)?.let { quarter ->
            val span = PeriodResolver.quarter(year, quarter)
            return ParsedPeriod(year, span.start.week, span.end.week, "Q$quarter $year")
        }

        parseMonth(text, today)?.let { (month, monthYear) ->
            val effectiveYear = if (explicitYear != null) year else monthYear ?: year
            val span = PeriodResolver.month(effectiveYear, month)
            return ParsedPeriod(effectiveYear, span.start.week, span.end.week)
        }

        val relativeWeekOffset: Int? = when {
            Regex("""\b(?:übernächste|uebernaechste)\s+woche\b""").containsMatchIn(text) -> 2
            Regex("""\b(?:nächste|naechste|kommende)\s+woche\b""").containsMatchIn(text) -> 1
            Regex("""\b(?:diese|aktuelle|laufende)\s+woche\b""").containsMatchIn(text) -> 0
            else -> null
        }
        if (relativeWeekOffset != null) {
            val ref = IsoWeeks.weekRef(today.plusWeeks(relativeWeekOffset.toLong()))
            return ParsedPeriod(ref.year, ref.week, ref.week)
        }

        if (Regex("""\b(?:ganze[snm]?\s+jahr|jahresplaner|(?:nächstes|naechstes|kommendes|dieses|aktuelles)\s+jahr)\b""").containsMatchIn(text)) {
            return ParsedPeriod(year, 1, IsoWeeks.weeksInYear(year))
        }

        val kwMatch = Regex(
            """\b(?:von\s+)?(?:kw|kalenderwoche[n]?)\s*(\d{1,2})(?:\s*(?:bis|[-–—]|und)\s*(?:kw\s*|kalenderwoche[n]?\s*)?(\d{1,2}))?\b""",
        ).find(text)
        if (kwMatch != null) {
            val start = kwMatch.groupValues[1].toIntOrNull() ?: return null
            val end = kwMatch.groupValues[2].toIntOrNull() ?: start
            val maxWeek = IsoWeeks.weeksInYear(year)
            if (start !in 1..maxWeek || end !in 1..maxWeek || start > end) return null
            return ParsedPeriod(year, start, end)
        }
        return null
    }

    /** Parses the start week for planning mode B ("ab KW 40", "nächste Woche", "im März 2027"). */
    fun parseStartWeek(
        rawText: String,
        today: LocalDate = LocalDate.now(),
        defaultYear: Int = today.year,
    ): WeekRef? {
        val period = parsePeriod(rawText, today, defaultYear) ?: return null
        return WeekRef(period.year, period.startWeek)
    }

    private fun parseQuarter(text: String): Int? {
        val patterns = listOf(
            Regex("""\b(?:q|quartal)\s*([1-4])\b""") to 1,
            Regex("""\b([1-4])\.?\s*quartal\b""") to 1,
            Regex("""\b(erstes?|zweites?|drittes?|viertes?)\s+quartal\b""") to 0,
        )
        val qMatch = patterns[0].first.find(text)
        if (qMatch != null) return qMatch.groupValues[1].toIntOrNull()
        val numbered = patterns[1].first.find(text)
        if (numbered != null) return numbered.groupValues[1].toIntOrNull()
        val wordMatch = patterns[2].first.find(text)
        if (wordMatch != null) {
            return when {
                wordMatch.groupValues[1].startsWith("erst") -> 1
                wordMatch.groupValues[1].startsWith("zweit") -> 2
                wordMatch.groupValues[1].startsWith("dritt") -> 3
                wordMatch.groupValues[1].startsWith("viert") -> 4
                else -> null
            }
        }
        return null
    }

    /** Returns month (1..12) and an optional year for relative month expressions. */
    private fun parseMonth(text: String, today: LocalDate): Pair<Int, Int?>? {
        if (Regex("""\b(?:nächsten|naechsten|kommenden)\s+monat\b""").containsMatchIn(text)) {
            val base = today.withDayOfMonth(1).plusMonths(1)
            return base.monthValue to base.year
        }
        if (Regex("""\b(?:diesen|aktuellen|laufenden)\s+monat\b""").containsMatchIn(text)) {
            return today.monthValue to today.year
        }
        if (Regex("""\bletzen\s+monat\b""").containsMatchIn(text)) {
            val base = today.withDayOfMonth(1).minusMonths(1)
            return base.monthValue to base.year
        }
        val monthRegex = Regex("""(?<![\p{L}])($monthAlternation)(?![\p{L}])""")
        val match = monthRegex.find(text) ?: return null
        val month = monthMap[match.groupValues[1]] ?: return null
        // Year resolution is handled by the caller (explicit year or next-year phrase).
        val nextYear = Regex("""\b(?:nächstes|naechstes|kommendes)\s+jahr\b""").containsMatchIn(text)
        return month to if (nextYear) today.year + 1 else null
    }

    // ---------------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------------

    private fun priorityFromWord(word: String): Priority {
        val normalized = word.lowercase(Locale.GERMAN).trim()
        return when {
            normalized.startsWith("sehr") || normalized.startsWith("kritisch") -> Priority.CRITICAL
            normalized.startsWith("hoch") || normalized.startsWith("hohe") -> Priority.HIGH
            normalized.startsWith("niedrig") || normalized.startsWith("gering") -> Priority.LOW
            else -> Priority.MEDIUM
        }
    }

    private fun extractDuration(work: Work): Int? {
        // "1 Stunde 30 Minuten"
        val combined = Regex(
            """\b(?:für\s+|fuer\s+)?(\d+)\s*(?:stunden?|std\.?|h)\s*(?:und\s+)?(\d{1,2})\s*(?:minuten?|min\.?)\b""",
            ignoreCase,
        )
        work.findAndRemoveMapped(combined) { match ->
            val hours = match.groupValues[1].toIntOrNull() ?: 0
            val minutes = match.groupValues[2].toIntOrNull() ?: 0
            clampDuration(hours * 60 + minutes)
        }?.let { return it }

        val numeric = Regex(
            """\b(?:für\s+|fuer\s+)?(\d+(?:[.,]\d+)?)\s*(stunden?|std\.?|h|minuten?|min\.?|m)\b""",
            ignoreCase,
        )
        work.findAndRemoveMapped(numeric) { match ->
            val value = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@findAndRemoveMapped null
            val unit = match.groupValues[2].lowercase(Locale.GERMAN)
            val minutes = if (unit.startsWith("st") || unit == "h") value * 60.0 else value
            clampDuration(minutes.roundToInt())
        }?.let { return it }

        val specialPhrases = listOf(
            Regex("""\b(?:für\s+)?(?:eine\s+)?halbe[n]?\s+stunde[n]?\b""", ignoreCase) to 30,
            Regex("""\b(?:für\s+)?(?:eine\s+)?viertel\s+stunde[n]?\b""", ignoreCase) to 15,
            Regex("""\b(?:für\s+)?(?:eine\s+)?dreiviertel\s+stunde[n]?\b""", ignoreCase) to 45,
            Regex("""\b(?:für\s+)?(?:eineinhalb|anderthalb)\s+stunde[n]?\b""", ignoreCase) to 90,
        )
        for ((pattern, minutes) in specialPhrases) {
            if (work.findAndRemove(pattern) != null) return minutes
        }

        val wordNumber = Regex(
            """\b(?:für\s+|fuer\s+)?([\p{L}]+)\s*(stunden?|std\.?|minuten?|min\.?)\b""",
            ignoreCase,
        )
        return work.findAndRemoveMapped(wordNumber) { match ->
            val count = parseGermanNumber(match.groupValues[1]) ?: return@findAndRemoveMapped null
            val unit = match.groupValues[2].lowercase(Locale.GERMAN)
            val minutes = if (unit.startsWith("st")) count * 60 else count
            clampDuration(minutes)
        }
    }

    private fun clampDuration(minutes: Int): Int = minutes.coerceIn(5, 600)

    private fun parseCountToken(token: String): Int? {
        val lower = token.lowercase(Locale.GERMAN)
        return lower.toIntOrNull() ?: parseGermanNumber(lower)
    }

    fun parseGermanNumber(token: String): Int? {
        val t = token.lowercase(Locale.GERMAN).trim()
        if (t.isEmpty()) return null
        if (t.contains("hundert")) {
            val parts = t.split("hundert", limit = 2)
            val hundreds = when (parts[0]) {
                "", "ein", "eine" -> 1
                else -> units[parts[0]] ?: return null
            }
            val rest = parts[1]
            if (rest.isEmpty()) return hundreds * 100
            val restValue = parseUnderHundred(rest) ?: return null
            return hundreds * 100 + restValue
        }
        return parseUnderHundred(t)
    }

    private fun parseUnderHundred(t: String): Int? {
        units[t]?.let { return it }
        teens[t]?.let { return it }
        tens[t]?.let { return it }
        val idx = t.indexOf("und")
        if (idx > 0) {
            val left = t.substring(0, idx)
            val right = t.substring(idx + 3)
            val unit = units[left] ?: return null
            val ten = tens[right] ?: return null
            if (unit in 1..9) return ten + unit
        }
        return null
    }

    private fun parseTime(hourText: String, minuteText: String?): Int? {
        val hour = hourText.toIntOrNull() ?: return null
        val minute = if (minuteText.isNullOrBlank()) 0 else (minuteText.toIntOrNull() ?: return null)
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    private fun parseDateWithOptionalYear(day: Int?, month: Int?, yearText: String, today: LocalDate): LocalDate? {
        if (day == null || month == null || month !in 1..12) return null
        val year: Int = when {
            yearText.isBlank() -> {
                val candidate = runCatching { LocalDate.of(today.year, month, day) }.getOrNull() ?: return null
                if (candidate < today) today.year + 1 else today.year
            }

            yearText.length == 2 -> 2000 + (yearText.toIntOrNull() ?: return null)
            else -> yearText.toIntOrNull() ?: return null
        }
        return runCatching { LocalDate.of(year, month, day) }.getOrNull()
    }

    private fun parseWeekList(text: String): List<Int> {
        val result = sortedSetOf<Int>()
        val segments = text.split(Regex("""\s*(?:,|und)\s*""", ignoreCase))
        val segmentRegex = Regex("""^(\d{1,2})(?:\s*(?:bis|[-–])\s*(\d{1,2}))?$""", ignoreCase)
        for (segment in segments) {
            val match = segmentRegex.matchEntire(segment.trim()) ?: continue
            val from = match.groupValues[1].toIntOrNull() ?: continue
            val to = match.groupValues[2].toIntOrNull() ?: from
            if (from !in 1..53 || to !in 1..53 || from > to) continue
            for (week in from..to) result.add(week)
        }
        return result.toList()
    }

    private fun cleanTitle(raw: String): String {
        var s = raw
        val leadPatterns = listOf(
            Regex(
                """^\s*(?:bitte\s+)?(?:erstell(?:e|en)?|erzeug(?:e|en)?|neue[n]?|neuer|füge|fuege|plane|einplanen|erinnere\s+mich\s+an|erinnere\s+mich|merk\s+dir|notiere|aufgabe|todo|to-do|ich\s+muss|ich\s+will|ich\s+möchte|ich\s+moechte)\b[\s:,-]*""",
                ignoreCase,
            ),
            Regex(
                """^\s*(?:für|fuer|mit|und|am|um|im|in|den|der|die|das|an|von|bis|zur|zum|beim|nur|bitte|bitte\s+um)\b[\s,:-]*""",
                ignoreCase,
            ),
        )
        var guard = 0
        var changed = true
        while (changed && guard < 16) {
            changed = false
            guard++
            for (pattern in leadPatterns) {
                val match = pattern.find(s)
                if (match != null) {
                    s = s.removeRange(match.range)
                    changed = true
                }
            }
        }
        val trailing = Regex(
            "[\\s,;:-]+(?:für|fuer|mit|und|am|um|im|in|den|der|die|das|an|von|bis|nur|bitte)\\s*$",
            ignoreCase,
        )
        guard = 0
        changed = true
        while (changed && guard < 8) {
            changed = false
            guard++
            val match = trailing.find(s)
            if (match != null) {
                s = s.removeRange(match.range)
                changed = true
            }
        }
        s = s.replace(Regex("\\s+"), " ")
        s = s.trim { it.isWhitespace() || it in ",;:-–—." }
        if (s.isBlank()) return "Neue Aufgabe"
        s = s.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.GERMAN) else it.toString() }
        if (s.length > 140) s = s.take(140).trimEnd()
        return s
    }

    private class Work(raw: String) {
        var value: String = raw.replace(Regex("\\s+"), " ").trim()

        fun findAndRemove(regex: Regex, onMatch: (MatchResult) -> Unit = {}): MatchResult? {
            val match = regex.find(value) ?: return null
            onMatch(match)
            value = value.removeRange(match.range).normalize()
            return match
        }

        /** Removes the first match only when [mapper] returns a non-null result, and returns that result. */
        fun <T : Any> findAndRemoveMapped(regex: Regex, mapper: (MatchResult) -> T?): T? {
            val match = regex.find(value) ?: return null
            val result = mapper(match) ?: return null
            value = value.removeRange(match.range).normalize()
            return result
        }

        fun removeAll(regex: Regex, onMatch: (MatchResult) -> Unit = {}) {
            val matches = regex.findAll(value).toList()
            if (matches.isEmpty()) return
            for (match in matches) onMatch(match)
            var result = value
            for (match in matches.asReversed()) {
                result = result.removeRange(match.range)
            }
            value = result.normalize()
        }

        fun removeRange(range: IntRange) {
            value = value.removeRange(range).normalize()
        }

        private fun String.normalize(): String = replace(Regex("\\s+"), " ").trim()
    }
}
