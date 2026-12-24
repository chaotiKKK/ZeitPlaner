package de.zeitplaner.app.ui.util

import de.zeitplaner.app.domain.planner.IsoWeeks
import de.zeitplaner.app.domain.planner.WeekRef
import de.zeitplaner.app.domain.planner.WeekSpan
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

fun formatDuration(minutes: Int): String {
    if (minutes < 0) return "0 Min"
    if (minutes < 60) return "$minutes Min"
    val hours = minutes / 60
    val rest = minutes % 60
    return if (rest == 0) "$hours h" else "$hours h $rest Min"
}

fun formatDurationShort(minutes: Int): String {
    if (minutes < 60) return "$minutes Min"
    val hours = minutes / 60
    val rest = minutes % 60
    return if (rest == 0) "$hours h" else "$hours h ${rest.toString().padStart(2, '0')} Min"
}

fun formatWeeklyHours(weeklyMinutes: Int): String {
    val hours = weeklyMinutes / 60.0
    val formatter = NumberFormat.getNumberInstance(Locale.GERMANY).apply {
        minimumFractionDigits = if (weeklyMinutes % 60 == 0) 0 else 1
        maximumFractionDigits = 1
    }
    return "${formatter.format(hours)} h"
}

fun formatPercent(utilization: Double): String {
    if (utilization.isInfinite() || utilization > 9.99) return "> 999 %"
    if (utilization.isNaN()) return "0 %"
    return "${(utilization * 100.0).roundToInt()} %"
}

fun formatTimeOfDay(minuteOfDay: Int): String {
    val normalized = Math.floorMod(minuteOfDay, 24 * 60)
    return "%02d:%02d".format(normalized / 60, normalized % 60)
}

fun formatDate(date: LocalDate, pattern: String = "dd.MM.yyyy"): String =
    date.format(DateTimeFormatter.ofPattern(pattern, Locale.GERMANY))

fun formatDateRange(start: LocalDate, endInclusive: LocalDate): String {
    val startPattern = if (start.year == endInclusive.year) "dd.MM." else "dd.MM.yyyy"
    return "${formatDate(start, startPattern)} – ${formatDate(endInclusive)}"
}

fun formatDateTime(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val zdt = Instant.ofEpochMilli(millis).atZone(zone)
    return zdt.format(DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm", Locale.GERMANY))
}

fun formatReminderShort(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val zdt = Instant.ofEpochMilli(millis).atZone(zone)
    val today = LocalDate.now(zone)
    val date = zdt.toLocalDate()
    val day = when (date) {
        today -> "Heute"
        today.plusDays(1) -> "Morgen"
        today.minusDays(1) -> "Gestern"
        else -> formatDate(date, "dd.MM.")
    }
    return "$day, ${formatTimeOfDay(zdt.hour * 60 + zdt.minute)}"
}

fun formatWeekRef(ref: WeekRef): String = "KW ${ref.week}/${ref.year}"

fun formatWeekSpan(span: WeekSpan): String {
    val start = span.start
    val end = span.end
    return when {
        start.year == end.year && start.week == end.week -> "KW ${start.week} · ${start.year}"
        start.year == end.year -> "KW ${start.week} – ${end.week} · ${start.year}"
        else -> "KW ${start.week}/${start.year} – KW ${end.week}/${end.year}"
    }
}

fun formatWeekSpanShort(span: WeekSpan): String =
    if (span.start.year == span.end.year) {
        if (span.start.week == span.end.week) "KW ${span.start.week}/${span.start.year}"
        else "KW ${span.start.week}–${span.end.week}/${span.start.year}"
    } else {
        "KW ${span.start.week}/${span.start.year}–KW ${span.end.week}/${span.end.year}"
    }

fun weekSpanDateLine(span: WeekSpan): String =
    "${formatDateRange(span.startDate, span.endDateInclusive)} · ${span.weeks} ${if (span.weeks == 1) "Woche" else "Wochen"}"

fun weekLabel(week: Int, year: Int): String = "KW $week"

fun formatTimestamp(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale.GERMANY))

fun weeksInQuarterMonthSummary(year: Int, quarter: Int): String {
    val months = when (quarter) {
        1 -> listOf(1, 2, 3)
        2 -> listOf(4, 5, 6)
        3 -> listOf(7, 8, 9)
        else -> listOf(10, 11, 12)
    }
    val monthShort = listOf("Jan", "Feb", "Mär", "Apr", "Mai", "Jun", "Jul", "Aug", "Sep", "Okt", "Nov", "Dez")
    return months.joinToString(" · ") { month ->
        val span = de.zeitplaner.app.domain.planner.PeriodResolver.month(year, month)
        val weeks = if (span.start.week == span.end.week) "KW ${span.start.week}" else "KW ${span.start.week}–${span.end.week}"
        "${monthShort[month - 1]} $weeks"
    }
}

fun currentIsoWeek(date: LocalDate = LocalDate.now()): WeekRef = IsoWeeks.weekRef(date)
