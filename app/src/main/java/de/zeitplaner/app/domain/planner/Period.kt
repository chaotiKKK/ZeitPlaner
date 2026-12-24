package de.zeitplaner.app.domain.planner

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Year
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters

/**
 * ISO calendar week utilities. Week 1 is the week that contains January 4.
 * A year has 53 weeks if January 1 is a Thursday, or if it is a leap year that starts on a Wednesday.
 */
object IsoWeeks {
    fun weeksInYear(year: Int): Int {
        val jan1 = LocalDate.of(year, 1, 1).dayOfWeek
        return if (jan1 == DayOfWeek.THURSDAY || (Year.isLeap(year.toLong()) && jan1 == DayOfWeek.WEDNESDAY)) {
            53
        } else {
            52
        }
    }

    fun weekOneMonday(year: Int): LocalDate =
        LocalDate.of(year, 1, 4).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun weekStart(year: Int, week: Int): LocalDate {
        require(week in 1..weeksInYear(year)) { "KW $week existiert im Jahr $year nicht" }
        return weekOneMonday(year).plusWeeks((week - 1).toLong())
    }

    fun weekRef(date: LocalDate): WeekRef {
        val year = date.get(IsoFields.WEEK_BASED_YEAR)
        val week = date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
        return WeekRef(year, week)
    }

    fun weekRefOf(date: LocalDate): WeekRef = weekRef(date)
}

data class WeekRef(val year: Int, val week: Int) : Comparable<WeekRef> {
    init {
        require(week in 1..IsoWeeks.weeksInYear(year)) { "KW $week existiert im Jahr $year nicht" }
    }

    fun startDate(): LocalDate = IsoWeeks.weekStart(year, week)

    fun plusWeeks(weeks: Long): WeekRef {
        if (weeks == 0L) return this
        return IsoWeeks.weekRef(startDate().plusWeeks(weeks))
    }

    fun next(): WeekRef = plusWeeks(1)

    operator fun plus(weeks: Int): WeekRef = plusWeeks(weeks.toLong())

    override fun compareTo(other: WeekRef): Int = startDate().compareTo(other.startDate())

    override fun toString(): String = "KW $week/$year"
}

data class WeekSpan(val start: WeekRef, val end: WeekRef) {
    init {
        require(start <= end) { "Start-KW muss vor oder gleich End-KW liegen" }
    }

    val weeks: Int
        get() = (ChronoUnit.DAYS.between(start.startDate(), end.startDate()) / 7).toInt() + 1

    val startDate: LocalDate get() = start.startDate()
    val endDateInclusive: LocalDate get() = end.startDate().plusDays(6)
    val endDateExclusive: LocalDate get() = end.startDate().plusDays(7)

    operator fun contains(week: WeekRef): Boolean = week >= start && week <= end

    fun weekRefs(): Sequence<WeekRef> = generateSequence(start) { current ->
        if (current < end) current.next() else null
    }

    /** Week numbers of this span that belong to [year]. Week numbers are compared across years for task constraints. */
    fun weekNumbers(): Set<Int> = weekRefs().map { it.week }.toSet()

    fun weeksInYear(year: Int): List<WeekRef> = weekRefs().filter { it.year == year }.toList()
}

enum class PeriodType {
    QUARTER,
    MONTH,
    CUSTOM,
}

object PeriodResolver {
    fun weeksInQuarter(quarter: Int): Int = if (quarter == 4) 0 else 13

    fun quarter(year: Int, quarter: Int): WeekSpan {
        require(quarter in 1..4) { "Quartal muss 1..4 sein" }
        val startWeek = (quarter - 1) * 13 + 1
        val endWeek = if (quarter == 4) IsoWeeks.weeksInYear(year) else quarter * 13
        return WeekSpan(WeekRef(year, startWeek), WeekRef(year, endWeek))
    }

    /**
     * A month contains all ISO weeks whose Thursday falls into that month.
     * This is the usual "ISO week ownership" rule and gives 4 or 5 weeks per month.
     */
    fun month(year: Int, month: Int): WeekSpan {
        require(month in 1..12) { "Monat muss 1..12 sein" }
        val weeks = (1..IsoWeeks.weeksInYear(year)).filter { week ->
            val thursday = IsoWeeks.weekStart(year, week).plusDays(3)
            thursday.year == year && thursday.monthValue == month
        }
        require(weeks.isNotEmpty()) { "Kein KW-Fenster für Monat $month/$year" }
        return WeekSpan(WeekRef(year, weeks.first()), WeekRef(year, weeks.last()))
    }

    fun allWeeks(year: Int): WeekSpan = WeekSpan(WeekRef(year, 1), WeekRef(year, IsoWeeks.weeksInYear(year)))

    fun quarterOfWeek(week: Int): Int = when {
        week <= 13 -> 1
        week <= 26 -> 2
        week <= 39 -> 3
        else -> 4
    }

    fun quarterOf(date: LocalDate): Int = quarterOfWeek(IsoWeeks.weekRef(date).week)

    fun custom(year: Int, startWeek: Int, endWeek: Int): WeekSpan =
        WeekSpan(WeekRef(year, startWeek), WeekRef(year, endWeek))
}

/** Parses and formats comma separated ISO week lists like "10, 12-14". */
object WeekListParser {
    private val rangeRegex = Regex("^(?:kw\\s*)?(\\d{1,2})\\s*(?:-|bis)\\s*(?:kw\\s*)?(\\d{1,2})$", RegexOption.IGNORE_CASE)
    private val singleRegex = Regex("^(?:kw\\s*)?(\\d{1,2})$", RegexOption.IGNORE_CASE)

    /** Returns null when the input is invalid. Empty input means "no restriction" (empty list). */
    fun parse(text: String): List<Int>? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        val normalized = trimmed.replace('–', '-').replace('—', '-')
        val parts = normalized.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val result = sortedSetOf<Int>()
        for (part in parts) {
            val range = rangeRegex.matchEntire(part)
            if (range != null) {
                val from = range.groupValues[1].toIntOrNull() ?: return null
                val to = range.groupValues[2].toIntOrNull() ?: return null
                if (from !in 1..53 || to !in 1..53 || from > to) return null
                for (week in from..to) result.add(week)
            } else {
                val single = singleRegex.matchEntire(part) ?: return null
                val week = single.groupValues[1].toIntOrNull() ?: return null
                if (week !in 1..53) return null
                result.add(week)
            }
        }
        return result.toList()
    }

    fun format(weeks: Collection<Int>): String {
        val sorted = weeks.filter { it in 1..53 }.distinct().sorted()
        if (sorted.isEmpty()) return ""
        val parts = mutableListOf<String>()
        var rangeStart = sorted.first()
        var previous = sorted.first()
        for (i in 1 until sorted.size) {
            val current = sorted[i]
            if (current == previous + 1) {
                previous = current
            } else {
                parts.add(if (rangeStart == previous) "$rangeStart" else "$rangeStart–$previous")
                rangeStart = current
                previous = current
            }
        }
        parts.add(if (rangeStart == previous) "$rangeStart" else "$rangeStart–$previous")
        return parts.joinToString(", ")
    }
}
