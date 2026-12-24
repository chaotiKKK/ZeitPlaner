package de.zeitplaner.app.ui.diabetes

import androidx.compose.ui.graphics.Color
import de.zeitplaner.app.domain.diabetes.GlucoseCalculator
import de.zeitplaner.app.domain.diabetes.GlucoseStatus
import de.zeitplaner.app.domain.diabetes.GlucoseTrend
import de.zeitplaner.app.domain.diabetes.GlucoseTrendInfo
import de.zeitplaner.app.domain.diabetes.GlucoseUnit
import de.zeitplaner.app.ui.theme.TrafficGreenAccent
import de.zeitplaner.app.ui.theme.TrafficGreenContainer
import de.zeitplaner.app.ui.theme.TrafficGreenContent
import de.zeitplaner.app.ui.theme.TrafficRedAccent
import de.zeitplaner.app.ui.theme.TrafficRedContainer
import de.zeitplaner.app.ui.theme.TrafficRedContent
import de.zeitplaner.app.ui.theme.TrafficYellowAccent
import de.zeitplaner.app.ui.theme.TrafficYellowContainer
import de.zeitplaner.app.ui.theme.TrafficYellowContent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal val GlucoseLowContainer = Color(0xFFFFE0B2)
internal val GlucoseLowContent = Color(0xFF5A2D00)
internal val GlucoseLowAccent = Color(0xFFC25E00)
private val GlucoseNeutralContainer = Color(0xFFE1EFEA)

internal fun glucoseStatusContainer(status: GlucoseStatus?): Color = when (status) {
    GlucoseStatus.URGENT_LOW, GlucoseStatus.URGENT_HIGH -> TrafficRedContainer
    GlucoseStatus.LOW -> GlucoseLowContainer
    GlucoseStatus.HIGH -> TrafficYellowContainer
    GlucoseStatus.IN_RANGE -> TrafficGreenContainer
    null -> GlucoseNeutralContainer
}

internal fun glucoseStatusContent(status: GlucoseStatus?): Color = when (status) {
    GlucoseStatus.URGENT_LOW, GlucoseStatus.URGENT_HIGH -> TrafficRedContent
    GlucoseStatus.LOW -> GlucoseLowContent
    GlucoseStatus.HIGH -> TrafficYellowContent
    GlucoseStatus.IN_RANGE -> TrafficGreenContent
    null -> Color(0xFF10201C)
}

internal fun glucoseStatusAccent(status: GlucoseStatus?): Color = when (status) {
    GlucoseStatus.URGENT_LOW, GlucoseStatus.URGENT_HIGH -> TrafficRedAccent
    GlucoseStatus.LOW -> GlucoseLowAccent
    GlucoseStatus.HIGH -> TrafficYellowAccent
    GlucoseStatus.IN_RANGE -> TrafficGreenAccent
    null -> Color(0xFF8AA59D)
}

internal fun trendArrow(trend: GlucoseTrend): String = when (trend) {
    GlucoseTrend.RISING_FAST -> "↑↑"
    GlucoseTrend.RISING -> "↗"
    GlucoseTrend.STABLE -> "→"
    GlucoseTrend.FALLING -> "↘"
    GlucoseTrend.FALLING_FAST -> "↓↓"
}

internal fun trendText(info: GlucoseTrendInfo, unit: GlucoseUnit, english: Boolean): String {
    val displayed = if (unit == GlucoseUnit.MG_DL) info.deltaMgDl else GlucoseCalculator.toMmolPerLiter(info.deltaMgDl)
    val rounded = if (unit == GlucoseUnit.MG_DL) displayed.roundToInt().toDouble() else (displayed * 10).roundToInt() / 10.0
    val sign = when {
        rounded > 0.0 -> "+"
        rounded < 0.0 -> "−"
        else -> "±"
    }
    val amount = when (unit) {
        GlucoseUnit.MG_DL -> abs(rounded).roundToInt().toString()
        GlucoseUnit.MMOL_L -> String.format(Locale.GERMANY, "%.1f", abs(rounded))
    }
    val direction = when (info.trend) {
        GlucoseTrend.RISING_FAST -> if (english) "rising fast" else "steigt stark"
        GlucoseTrend.RISING -> if (english) "rising" else "steigt"
        GlucoseTrend.STABLE -> if (english) "stable" else "stabil"
        GlucoseTrend.FALLING -> if (english) "falling" else "fällt"
        GlucoseTrend.FALLING_FAST -> if (english) "falling fast" else "fällt stark"
    }
    val minutesLabel = if (english) "min" else "Min"
    return "$sign$amount ${unit.symbol} · ${info.minutes} $minutesLabel · $direction"
}

internal fun percentText(value: Double?): String =
    if (value == null) "–" else String.format(Locale.GERMANY, "%.0f %%", value)

internal fun gmiText(value: Double?): String =
    if (value == null) "–" else String.format(Locale.GERMANY, "%.1f %%", value)

internal fun clockLabel(timestamp: Long, includeDate: Boolean, zone: ZoneId = ZoneId.systemDefault()): String {
    val zdt = Instant.ofEpochMilli(timestamp).atZone(zone)
    val pattern = if (includeDate) "dd.MM. HH:mm" else "HH:mm"
    return zdt.format(DateTimeFormatter.ofPattern(pattern, Locale.GERMANY))
}

internal fun localDate(timestamp: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
