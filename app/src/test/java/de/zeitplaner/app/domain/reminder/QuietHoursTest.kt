package de.zeitplaner.app.domain.reminder

import de.zeitplaner.app.domain.model.AppSettings
import de.zeitplaner.app.domain.model.QuietHoursMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class QuietHoursTest {

    private val berlin = ZoneId.of("Europe/Berlin")

    @Test
    fun isQuiet_wrapsAroundMidnight() {
        assertTrue(QuietHours.isQuiet(22 * 60, 22 * 60, 7 * 60))
        assertTrue(QuietHours.isQuiet(23 * 60 + 30, 22 * 60, 7 * 60))
        assertTrue(QuietHours.isQuiet(0, 22 * 60, 7 * 60))
        assertTrue(QuietHours.isQuiet(6 * 60 + 59, 22 * 60, 7 * 60))
        assertFalse(QuietHours.isQuiet(7 * 60, 22 * 60, 7 * 60))
        assertFalse(QuietHours.isQuiet(12 * 60, 22 * 60, 7 * 60))
        assertFalse(QuietHours.isQuiet(21 * 60 + 59, 22 * 60, 7 * 60))
    }

    @Test
    fun isQuiet_daytimeWindowUsesHalfOpenInterval() {
        assertFalse(QuietHours.isQuiet(8 * 60 + 59, 9 * 60, 17 * 60))
        assertTrue(QuietHours.isQuiet(9 * 60, 9 * 60, 17 * 60))
        assertTrue(QuietHours.isQuiet(12 * 60, 9 * 60, 17 * 60))
        assertTrue(QuietHours.isQuiet(16 * 60 + 59, 9 * 60, 17 * 60))
        assertFalse(QuietHours.isQuiet(17 * 60, 9 * 60, 17 * 60))
    }

    @Test
    fun isQuiet_sameStartAndEndMeansNoQuietTime() {
        assertFalse(QuietHours.isQuiet(22 * 60, 22 * 60, 22 * 60))
        assertFalse(QuietHours.isQuiet(12 * 60, 0, 0))
        assertFalse(QuietHours.isQuiet(5 * 60, 7 * 60, 7 * 60))
    }

    @Test
    fun isQuiet_normalizesMinutesOutsideDay() {
        assertTrue(QuietHours.isQuiet(24 * 60 + 30, 22 * 60, 7 * 60))
        assertTrue(QuietHours.isQuiet(-60, 22 * 60, 7 * 60))
    }

    @Test
    fun nextQuietEnd_returnsSameDayEndBeforeMorning() {
        val now = ZonedDateTime.of(2026, 12, 25, 3, 15, 45, 123_000_000, berlin)
        val end = QuietHours.nextQuietEnd(now, 22 * 60, 7 * 60)
        assertEquals(ZonedDateTime.of(2026, 12, 25, 7, 0, 0, 0, berlin), end)
    }

    @Test
    fun nextQuietEnd_returnsNextDayEndInLateEvening() {
        val now = ZonedDateTime.of(2026, 12, 24, 23, 30, 0, 0, berlin)
        val end = QuietHours.nextQuietEnd(now, 22 * 60, 7 * 60)
        assertEquals(ZonedDateTime.of(2026, 12, 25, 7, 0, 0, 0, berlin), end)
    }

    @Test
    fun nextQuietEnd_returnsNullOutsideQuietWindow() {
        val noon = ZonedDateTime.of(2026, 12, 25, 12, 0, 0, 0, berlin)
        assertNull(QuietHours.nextQuietEnd(noon, 22 * 60, 7 * 60))

        val seven = ZonedDateTime.of(2026, 12, 25, 7, 0, 0, 0, berlin)
        assertNull(QuietHours.nextQuietEnd(seven, 22 * 60, 7 * 60))
    }

    @Test
    fun nextQuietEnd_worksForDaytimeWindowAndSecondPrecision() {
        val now = ZonedDateTime.of(2026, 6, 1, 13, 0, 0, 0, berlin)
        assertEquals(
            ZonedDateTime.of(2026, 6, 1, 17, 0, 0, 0, berlin),
            QuietHours.nextQuietEnd(now, 9 * 60, 17 * 60),
        )

        val atStart = ZonedDateTime.of(2026, 6, 1, 13, 15, 30, 500_000_000, berlin)
        assertEquals(
            ZonedDateTime.of(2026, 6, 1, 14, 0, 0, 0, berlin),
            QuietHours.nextQuietEnd(atStart, 13 * 60 + 15, 14 * 60),
        )
    }

    @Test
    fun resolve_globalCustomAndOff() {
        val settings = AppSettings(
            quietHoursEnabled = true,
            quietStartMinute = 22 * 60,
            quietEndMinute = 7 * 60,
        )
        assertEquals(
            QuietWindow(enabled = true, startMinute = 22 * 60, endMinute = 7 * 60),
            QuietHours.resolve(QuietHoursMode.GLOBAL, 0, 0, settings),
        )
        assertEquals(
            QuietWindow(enabled = false, startMinute = 22 * 60, endMinute = 7 * 60),
            QuietHours.resolve(QuietHoursMode.GLOBAL, 0, 0, settings.copy(quietHoursEnabled = false)),
        )
        assertEquals(
            QuietWindow(enabled = true, startMinute = 13 * 60, endMinute = 15 * 60),
            QuietHours.resolve(QuietHoursMode.CUSTOM, 13 * 60, 15 * 60, settings.copy(quietHoursEnabled = false)),
        )
        assertEquals(
            QuietWindow(enabled = false, startMinute = 0, endMinute = 0),
            QuietHours.resolve(QuietHoursMode.OFF, 13 * 60, 15 * 60, settings),
        )
    }

    @Test
    fun defaultSettings_useNightQuietHours() {
        val defaults = AppSettings()
        assertTrue(defaults.quietHoursEnabled)
        assertEquals(22 * 60, defaults.quietStartMinute)
        assertEquals(7 * 60, defaults.quietEndMinute)
        assertEquals(3, defaults.defaultMaxEscalation)
        assertTrue(defaults.ttsEnabled)
    }
}
