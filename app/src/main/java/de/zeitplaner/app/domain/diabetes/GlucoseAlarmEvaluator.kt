package de.zeitplaner.app.domain.diabetes

data class GlucoseAlarmDecision(
    val state: GlucoseAlarmState,
    val alertLevel: GlucoseStatus?,
    val shouldNotify: Boolean,
)

/**
 * Pure threshold alarm state machine with hysteresis and repeat cooldown.
 *
 * - Only fresh readings (<= 30 min old) can trigger an alarm.
 * - An episode stays active until the value crosses back beyond the threshold by 5 mg/dL;
 *   this prevents flapping around a threshold.
 * - A move to a more severe level inside the same episode alerts immediately.
 * - Otherwise the alert repeats after [DiabetesSettings.repeatMinutes].
 */
object GlucoseAlarmEvaluator {
    private const val HYSTERESIS = GlucoseCalculator.HYSTERESIS_MG_DL

    private enum class Group { NONE, LOW, HIGH }

    fun evaluate(
        valueMgDl: Double?,
        readingTimestamp: Long?,
        settings: DiabetesSettings,
        previous: GlucoseAlarmState,
        now: Long,
    ): GlucoseAlarmDecision {
        if (!settings.alarmsEnabled) return GlucoseAlarmDecision(previous, null, false)
        if (valueMgDl == null || readingTimestamp == null) return GlucoseAlarmDecision(previous, null, false)
        if (valueMgDl !in GlucoseCalculator.MIN_MG_DL..GlucoseCalculator.MAX_MG_DL) {
            return GlucoseAlarmDecision(previous, null, false)
        }
        if (!GlucoseCalculator.isFresh(readingTimestamp, now)) {
            return GlucoseAlarmDecision(previous, null, false)
        }

        val candidate = GlucoseCalculator.statusFor(valueMgDl, settings)
        val previousLevel = previous.lastAlertLevel
        val previousGroup = groupOf(previousLevel)
        val resolved = when (previousGroup) {
            Group.LOW -> valueMgDl >= settings.targetLowMgDl + HYSTERESIS
            Group.HIGH -> valueMgDl <= settings.targetHighMgDl - HYSTERESIS
            Group.NONE -> true
        }

        // No active episode (or the reading left the hysteresis band): start fresh.
        if (previousGroup == Group.NONE || resolved) {
            return if (candidate.isAbnormal) {
                GlucoseAlarmDecision(GlucoseAlarmState(candidate, now), candidate, true)
            } else {
                GlucoseAlarmDecision(GlucoseAlarmState(lastAlertLevel = null, lastAlertAt = null), null, false)
            }
        }

        val candidateGroup = groupOf(candidate)
        if (candidateGroup == Group.NONE) {
            // Still inside the hysteresis band; wait until the reading clearly recovers.
            return GlucoseAlarmDecision(previous, null, false)
        }
        if (candidateGroup != previousGroup) {
            // Opposite side: treat as a new episode.
            return GlucoseAlarmDecision(GlucoseAlarmState(candidate, now), candidate, true)
        }

        // Escalation inside the same episode (low -> urgent low, high -> urgent high).
        if (previousLevel != null && candidate.severity > previousLevel.severity) {
            return GlucoseAlarmDecision(GlucoseAlarmState(candidate, now), candidate, true)
        }

        val lastAlertAt = previous.lastAlertAt
        val repeatMillis = settings.repeatMinutes * 60_000L
        val due = lastAlertAt == null || now - lastAlertAt >= repeatMillis
        return if (due) {
            GlucoseAlarmDecision(GlucoseAlarmState(candidate, now), candidate, true)
        } else {
            GlucoseAlarmDecision(previous, null, false)
        }
    }

    private fun groupOf(status: GlucoseStatus?): Group = when (status) {
        GlucoseStatus.URGENT_LOW, GlucoseStatus.LOW -> Group.LOW
        GlucoseStatus.HIGH, GlucoseStatus.URGENT_HIGH -> Group.HIGH
        GlucoseStatus.IN_RANGE, null -> Group.NONE
    }
}
