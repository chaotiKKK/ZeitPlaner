package de.zeitplaner.app.domain.diabetes

/** Display unit for glucose values. All stored values stay canonical in mg/dL. */
enum class GlucoseUnit(val symbol: String) {
    MG_DL("mg/dL"),
    MMOL_L("mmol/L"),
}

/** Where a locally stored reading came from. */
enum class GlucoseSource {
    MANUAL,
    HEALTH_CONNECT,
    CSV,
}

/** Glucose classification against the user's target range. */
enum class GlucoseStatus(val severity: Int) {
    URGENT_LOW(3),
    LOW(1),
    IN_RANGE(0),
    HIGH(1),
    URGENT_HIGH(3);

    val isAbnormal: Boolean get() = this != IN_RANGE
    val isUrgent: Boolean get() = this == URGENT_LOW || this == URGENT_HIGH
}

/** User-configurable diabetes preferences. Thresholds are always stored in mg/dL. */
data class DiabetesSettings(
    val unit: GlucoseUnit = GlucoseUnit.MG_DL,
    val targetLowMgDl: Double = 70.0,
    val targetHighMgDl: Double = 180.0,
    val urgentLowMgDl: Double = 54.0,
    val urgentHighMgDl: Double = 250.0,
    val alarmsEnabled: Boolean = false,
    val repeatMinutes: Int = 15,
    val autoSync: Boolean = true,
)

enum class DiabetesSettingsError {
    URGENT_LOW_RANGE,
    LOW_RANGE,
    HIGH_RANGE,
    URGENT_HIGH_RANGE,
    ORDER,
    REPEAT_RANGE,
}

/** Minimal glucose sample used by pure stats, trend and alarm calculations. */
data class GlucosePoint(
    val timestamp: Long,
    val valueMgDl: Double,
)

/** Persisted hysteresis/cooldown state so repeated syncs do not create alarm spam. */
data class GlucoseAlarmState(
    val lastAlertLevel: GlucoseStatus? = null,
    val lastAlertAt: Long? = null,
)

enum class GlucoseTrend {
    RISING_FAST,
    RISING,
    STABLE,
    FALLING,
    FALLING_FAST,
}

data class GlucoseTrendInfo(
    val trend: GlucoseTrend,
    val deltaMgDl: Double,
    val minutes: Long,
    val ratePerMinute: Double,
)
