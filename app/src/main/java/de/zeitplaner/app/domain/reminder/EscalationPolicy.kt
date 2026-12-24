package de.zeitplaner.app.domain.reminder

import de.zeitplaner.app.domain.model.ReminderChannels

enum class NotificationTier {
    NONE,
    CALM,
    HIGH,
}

data class EscalationProfile(
    val level: Int,
    val snoozeMinutes: Int,
    val tier: NotificationTier,
    val showNotification: Boolean,
    val speak: Boolean,
    /** 0 = no vibration, 1..5 = increasing vibration intensity. */
    val vibrationIntensity: Int,
    val fullScreen: Boolean,
    val overlay: Boolean,
) {
    val isEscalated: Boolean get() = level > 0
}

data class SnoozeDecision(
    val nextLevel: Int,
    val delayMinutes: Int,
)

/**
 * Escalating reminder rules.
 *
 * Snooze delays by *current* level (minutes until the next reminder):
 * level 0 -> 10, 1 -> 5, 2 -> 3, 3 -> 2, 4 -> 1, 5 -> 1.
 * Each snooze raises the level by 1, capped at the task's maxEscalation.
 */
object EscalationPolicy {
    val SNOOZE_DELAY_MINUTES = intArrayOf(10, 5, 3, 2, 1, 1)
    const val FULLSCREEN_MIN_LEVEL = 3
    const val OVERLAY_MIN_LEVEL = 4
    const val MAX_LEVEL = 5

    fun effectiveLevel(level: Int, maxLevel: Int): Int =
        level.coerceIn(0, MAX_LEVEL).coerceAtMost(maxLevel.coerceIn(0, MAX_LEVEL))

    fun snoozeMinutes(level: Int, maxLevel: Int): Int =
        SNOOZE_DELAY_MINUTES[effectiveLevel(level, maxLevel)]

    fun nextAfterSnooze(currentLevel: Int, maxLevel: Int): Int =
        minOf(effectiveLevel(currentLevel, maxLevel) + 1, maxLevel.coerceIn(0, MAX_LEVEL))

    fun snooze(currentLevel: Int, maxLevel: Int): SnoozeDecision =
        SnoozeDecision(
            nextLevel = nextAfterSnooze(currentLevel, maxLevel),
            delayMinutes = snoozeMinutes(currentLevel, maxLevel),
        )

    fun profile(
        level: Int,
        maxLevel: Int,
        channelsMask: Int,
        ttsMasterEnabled: Boolean,
        canUseFullScreenIntent: Boolean,
        canDrawOverlays: Boolean,
    ): EscalationProfile {
        val effective = effectiveLevel(level, maxLevel)
        val snooze = SNOOZE_DELAY_MINUTES[effective]
        val channels = ReminderChannels.normalize(channelsMask)
        if (channels == 0) {
            return EscalationProfile(
                level = effective,
                snoozeMinutes = snooze,
                tier = NotificationTier.NONE,
                showNotification = false,
                speak = false,
                vibrationIntensity = 0,
                fullScreen = false,
                overlay = false,
            )
        }
        val tier = if (effective == 0) NotificationTier.CALM else NotificationTier.HIGH
        return EscalationProfile(
            level = effective,
            snoozeMinutes = snooze,
            tier = tier,
            showNotification = true,
            speak = ReminderChannels.has(channels, ReminderChannels.TTS) && ttsMasterEnabled,
            vibrationIntensity = if (ReminderChannels.has(channels, ReminderChannels.VIBRATION)) {
                maxOf(1, effective)
            } else {
                0
            },
            fullScreen = ReminderChannels.has(channels, ReminderChannels.FULLSCREEN) &&
                effective >= FULLSCREEN_MIN_LEVEL && canUseFullScreenIntent,
            overlay = ReminderChannels.has(channels, ReminderChannels.OVERLAY) &&
                effective >= OVERLAY_MIN_LEVEL && canDrawOverlays,
        )
    }
}
