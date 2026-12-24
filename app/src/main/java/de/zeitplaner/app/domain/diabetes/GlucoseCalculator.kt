package de.zeitplaner.app.domain.diabetes

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/** Pure glucose conversion, classification, statistics and trend logic. */
object GlucoseCalculator {
    const val MGDL_PER_MMOL = 18.0182
    const val MIN_MG_DL = 20.0
    const val MAX_MG_DL = 600.0
    const val FRESH_WINDOW_MINUTES = 30L
    const val FUTURE_TOLERANCE_MINUTES = 5L
    const val HYSTERESIS_MG_DL = 5.0
    const val MIN_READINGS_FOR_GMI = 12
    const val TREND_MAX_GAP_MINUTES = 90L

    fun toMmolPerLiter(mgDl: Double): Double = mgDl / MGDL_PER_MMOL

    fun toMgDl(mmolPerLiter: Double): Double = mmolPerLiter * MGDL_PER_MMOL

    /** Formats a canonical value in the selected display unit. */
    fun format(mgDl: Double, unit: GlucoseUnit, withUnit: Boolean = true): String {
        val number = when (unit) {
            GlucoseUnit.MG_DL -> mgDl.roundToInt().toString()
            GlucoseUnit.MMOL_L -> NumberFormat.getNumberInstance(Locale.GERMANY).apply {
                minimumFractionDigits = 1
                maximumFractionDigits = 1
                isGroupingUsed = false
            }.format(toMmolPerLiter(mgDl))
        }
        return if (withUnit) "$number ${unit.symbol}" else number
    }

    /**
     * Parses a user input in the selected unit and returns canonical mg/dL.
     * Accepts comma or dot decimals and returns null for non-numeric or implausible values.
     */
    fun parseInputToMgDl(text: String, unit: GlucoseUnit): Double? {
        val normalized = text.trim().replace(',', '.').replace(" ", "")
        if (normalized.isEmpty()) return null
        val value = normalized.toDoubleOrNull() ?: return null
        if (!value.isFinite() || value <= 0.0) return null
        val mgDl = if (unit == GlucoseUnit.MG_DL) value else toMgDl(value)
        return mgDl.takeIf { it in MIN_MG_DL..MAX_MG_DL }
    }

    fun validateSettings(settings: DiabetesSettings): DiabetesSettingsError? {
        if (settings.urgentLowMgDl !in 35.0..100.0) return DiabetesSettingsError.URGENT_LOW_RANGE
        if (settings.targetLowMgDl !in 45.0..150.0) return DiabetesSettingsError.LOW_RANGE
        if (settings.targetHighMgDl !in 120.0..350.0) return DiabetesSettingsError.HIGH_RANGE
        if (settings.urgentHighMgDl !in 180.0..450.0) return DiabetesSettingsError.URGENT_HIGH_RANGE
        if (!(settings.urgentLowMgDl < settings.targetLowMgDl &&
                settings.targetLowMgDl < settings.targetHighMgDl &&
                settings.targetHighMgDl < settings.urgentHighMgDl)
        ) {
            return DiabetesSettingsError.ORDER
        }
        if (settings.repeatMinutes !in 5..240) return DiabetesSettingsError.REPEAT_RANGE
        return null
    }

    /** Classifies a value in mg/dL: urgent low < low threshold; target boundaries are inclusive. */
    fun statusFor(valueMgDl: Double, settings: DiabetesSettings): GlucoseStatus = when {
        valueMgDl < settings.urgentLowMgDl -> GlucoseStatus.URGENT_LOW
        valueMgDl < settings.targetLowMgDl -> GlucoseStatus.LOW
        valueMgDl > settings.urgentHighMgDl -> GlucoseStatus.URGENT_HIGH
        valueMgDl > settings.targetHighMgDl -> GlucoseStatus.HIGH
        else -> GlucoseStatus.IN_RANGE
    }

    /** A reading is fresh when it is at most 30 minutes old (small clock skew tolerated). */
    fun isFresh(timestamp: Long, now: Long): Boolean {
        val age = now - timestamp
        return age in -(FUTURE_TOLERANCE_MINUTES * 60_000L)..(FRESH_WINDOW_MINUTES * 60_000L)
    }

    fun ageMinutes(timestamp: Long, now: Long): Long = ((now - timestamp) / 60_000L).coerceAtLeast(0L)

    /** Computes rate-of-change trend between two readings; returns null when too far apart. */
    fun computeTrend(previous: GlucosePoint?, latest: GlucosePoint): GlucoseTrendInfo? {
        if (previous == null) return null
        val gapMinutes = latest.timestamp - previous.timestamp
        if (gapMinutes <= 0L || gapMinutes > TREND_MAX_GAP_MINUTES * 60_000L) return null
        val delta = latest.valueMgDl - previous.valueMgDl
        val rate = delta / (gapMinutes / 60_000.0)
        val trend = when {
            rate >= 2.0 -> GlucoseTrend.RISING_FAST
            rate >= 1.0 -> GlucoseTrend.RISING
            rate <= -2.0 -> GlucoseTrend.FALLING_FAST
            rate <= -1.0 -> GlucoseTrend.FALLING
            else -> GlucoseTrend.STABLE
        }
        return GlucoseTrendInfo(
            trend = trend,
            deltaMgDl = delta,
            minutes = (gapMinutes / 60_000L).coerceAtLeast(1L),
            ratePerMinute = rate,
        )
    }

    /**
     * Summarises readings inside [startMillis, endMillis] (inclusive). Percentages are 0..100.
     * GMI is only reported from [MIN_READINGS_FOR_GMI] readings to avoid misleading estimates.
     */
    fun stats(
        readings: List<GlucosePoint>,
        startMillis: Long,
        endMillis: Long,
        settings: DiabetesSettings,
    ): GlucoseStats {
        val window = readings.filter { it.timestamp in startMillis..endMillis && it.valueMgDl in MIN_MG_DL..MAX_MG_DL }
        if (window.isEmpty()) return GlucoseStats()
        val count = window.size
        val total = count.toDouble()
        var urgentLow = 0
        var low = 0
        var inRange = 0
        var high = 0
        var urgentHigh = 0
        for (point in window) {
            when (statusFor(point.valueMgDl, settings)) {
                GlucoseStatus.URGENT_LOW -> urgentLow++
                GlucoseStatus.LOW -> low++
                GlucoseStatus.IN_RANGE -> inRange++
                GlucoseStatus.HIGH -> high++
                GlucoseStatus.URGENT_HIGH -> urgentHigh++
            }
        }
        val mean = window.sumOf { it.valueMgDl } / total
        return GlucoseStats(
            count = count,
            meanMgDl = mean,
            minMgDl = window.minOf { it.valueMgDl },
            maxMgDl = window.maxOf { it.valueMgDl },
            timeInRangePercent = inRange / total * 100.0,
            belowRangePercent = (urgentLow + low) / total * 100.0,
            aboveRangePercent = (high + urgentHigh) / total * 100.0,
            urgentLowPercent = urgentLow / total * 100.0,
            urgentHighPercent = urgentHigh / total * 100.0,
            gmiPercent = if (count >= MIN_READINGS_FOR_GMI) 3.31 + 0.02392 * mean else null,
        )
    }

}

data class GlucoseStats(
    val count: Int = 0,
    val meanMgDl: Double? = null,
    val minMgDl: Double? = null,
    val maxMgDl: Double? = null,
    val timeInRangePercent: Double? = null,
    val belowRangePercent: Double? = null,
    val aboveRangePercent: Double? = null,
    val urgentLowPercent: Double? = null,
    val urgentHighPercent: Double? = null,
    val gmiPercent: Double? = null,
)
