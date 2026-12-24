package de.zeitplaner.app.domain.reminder

import de.zeitplaner.app.domain.model.AppSettings
import de.zeitplaner.app.domain.model.QuietHoursMode
import java.time.ZonedDateTime

data class QuietWindow(
    val enabled: Boolean,
    val startMinute: Int,
    val endMinute: Int,
)

object QuietHours {
    fun resolve(
        mode: QuietHoursMode,
        customStartMinute: Int,
        customEndMinute: Int,
        settings: AppSettings,
    ): QuietWindow = when (mode) {
        QuietHoursMode.GLOBAL -> QuietWindow(
            enabled = settings.quietHoursEnabled,
            startMinute = settings.quietStartMinute,
            endMinute = settings.quietEndMinute,
        )

        QuietHoursMode.CUSTOM -> QuietWindow(
            enabled = true,
            startMinute = customStartMinute,
            endMinute = customEndMinute,
        )

        QuietHoursMode.OFF -> QuietWindow(enabled = false, startMinute = 0, endMinute = 0)
    }

    /**
     * Quiet windows may wrap around midnight (22:00 to 07:00). start == end means "no quiet window".
     */
    fun isQuiet(minuteOfDay: Int, startMinute: Int, endMinute: Int): Boolean {
        val minute = Math.floorMod(minuteOfDay, 1440)
        val start = Math.floorMod(startMinute, 1440)
        val end = Math.floorMod(endMinute, 1440)
        if (start == end) return false
        return if (start < end) {
            minute in start until end
        } else {
            minute >= start || minute < end
        }
    }

    /**
     * If [now] falls into the quiet window, returns the next quiet end (seconds/nanos zeroed).
     * Otherwise returns null.
     */
    fun nextQuietEnd(now: ZonedDateTime, startMinute: Int, endMinute: Int): ZonedDateTime? {
        val minute = now.hour * 60 + now.minute
        if (!isQuiet(minute, startMinute, endMinute)) return null
        val end = Math.floorMod(endMinute, 1440)
        var delta = Math.floorMod(end - minute, 1440)
        if (delta == 0) delta = 1440
        return now.plusMinutes(delta.toLong()).withSecond(0).withNano(0)
    }
}
