package de.zeitplaner.app.domain.reminder

import de.zeitplaner.app.domain.model.ReminderChannels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EscalationPolicyTest {

    @Test
    fun snoozeDelays_followLevelTable() {
        assertEquals(listOf(10, 5, 3, 2, 1, 1), EscalationPolicy.SNOOZE_DELAY_MINUTES.toList())
        for (level in 0..5) {
            assertEquals(EscalationPolicy.SNOOZE_DELAY_MINUTES[level], EscalationPolicy.snooze(level, 5).delayMinutes)
        }
    }

    @Test
    fun snooze_raisesLevelUpToMaxEscalation() {
        assertEquals(SnoozeDecision(nextLevel = 1, delayMinutes = 10), EscalationPolicy.snooze(0, 3))
        assertEquals(SnoozeDecision(nextLevel = 2, delayMinutes = 5), EscalationPolicy.snooze(1, 3))
        assertEquals(SnoozeDecision(nextLevel = 3, delayMinutes = 3), EscalationPolicy.snooze(2, 3))
        assertEquals(SnoozeDecision(nextLevel = 3, delayMinutes = 2), EscalationPolicy.snooze(3, 3))
        assertEquals(SnoozeDecision(nextLevel = 4, delayMinutes = 2), EscalationPolicy.snooze(3, 5))
        assertEquals(SnoozeDecision(nextLevel = 5, delayMinutes = 1), EscalationPolicy.snooze(4, 5))
        assertEquals(SnoozeDecision(nextLevel = 5, delayMinutes = 1), EscalationPolicy.snooze(5, 5))
    }

    @Test
    fun maxEscalationZero_neverEscalates() {
        assertEquals(SnoozeDecision(nextLevel = 0, delayMinutes = 10), EscalationPolicy.snooze(0, 0))
        assertEquals(SnoozeDecision(nextLevel = 0, delayMinutes = 10), EscalationPolicy.snooze(4, 0))
        assertEquals(0, EscalationPolicy.effectiveLevel(5, 0))
    }

    @Test
    fun effectiveLevel_isClampedByMaxAndAbsoluteLimit() {
        assertEquals(2, EscalationPolicy.effectiveLevel(4, 2))
        assertEquals(5, EscalationPolicy.effectiveLevel(9, 9))
        assertEquals(0, EscalationPolicy.effectiveLevel(-3, 3))
        assertEquals(2, EscalationPolicy.effectiveLevel(2, 3))
        assertEquals(3, EscalationPolicy.effectiveLevel(4, 3))
    }

    @Test
    fun profile_withoutChannels_deliversNothing() {
        val profile = EscalationPolicy.profile(
            level = 4,
            maxLevel = 5,
            channelsMask = 0,
            ttsMasterEnabled = true,
            canUseFullScreenIntent = true,
            canDrawOverlays = true,
        )
        assertEquals(NotificationTier.NONE, profile.tier)
        assertFalse(profile.showNotification)
        assertFalse(profile.speak)
        assertEquals(0, profile.vibrationIntensity)
        assertFalse(profile.fullScreen)
        assertFalse(profile.overlay)
    }

    @Test
    fun profile_notificationOnly_isCalmAtLevelZeroAndHighAfterwards() {
        val calm = EscalationPolicy.profile(
            level = 0,
            maxLevel = 5,
            channelsMask = ReminderChannels.NOTIFICATION,
            ttsMasterEnabled = true,
            canUseFullScreenIntent = true,
            canDrawOverlays = true,
        )
        assertTrue(calm.showNotification)
        assertEquals(NotificationTier.CALM, calm.tier)
        assertFalse(calm.speak)
        assertEquals(0, calm.vibrationIntensity)
        assertFalse(calm.fullScreen)
        assertFalse(calm.overlay)
        assertEquals(10, calm.snoozeMinutes)
        assertFalse(calm.isEscalated)

        val escalated = EscalationPolicy.profile(
            level = 1,
            maxLevel = 5,
            channelsMask = ReminderChannels.NOTIFICATION,
            ttsMasterEnabled = true,
            canUseFullScreenIntent = true,
            canDrawOverlays = true,
        )
        assertEquals(NotificationTier.HIGH, escalated.tier)
        assertTrue(escalated.isEscalated)
        assertEquals(5, escalated.snoozeMinutes)
    }

    @Test
    fun profile_speakOnlyWithTtsChannelAndMasterSwitch() {
        val allowed = EscalationPolicy.profile(
            level = 0,
            maxLevel = 3,
            channelsMask = ReminderChannels.TTS,
            ttsMasterEnabled = true,
            canUseFullScreenIntent = true,
            canDrawOverlays = true,
        )
        assertTrue(allowed.speak)
        assertTrue(allowed.showNotification)

        val masterOff = EscalationPolicy.profile(
            level = 2,
            maxLevel = 3,
            channelsMask = ReminderChannels.TTS,
            ttsMasterEnabled = false,
            canUseFullScreenIntent = true,
            canDrawOverlays = true,
        )
        assertFalse(masterOff.speak)
        assertTrue(masterOff.showNotification)
    }

    @Test
    fun profile_vibrationStartsAtIntensityOneAndGrowsWithLevel() {
        fun intensity(level: Int, maxLevel: Int = 5, mask: Int = ReminderChannels.VIBRATION) =
            EscalationPolicy.profile(
                level = level,
                maxLevel = maxLevel,
                channelsMask = mask,
                ttsMasterEnabled = true,
                canUseFullScreenIntent = true,
                canDrawOverlays = true,
            ).vibrationIntensity

        assertEquals(1, intensity(0))
        assertEquals(1, intensity(1))
        assertEquals(2, intensity(2))
        assertEquals(3, intensity(3))
        assertEquals(5, intensity(5))
        assertEquals(2, intensity(5, maxLevel = 2))
        assertEquals(0, intensity(4, mask = ReminderChannels.NOTIFICATION))
    }

    @Test
    fun profile_fullScreenFromLevelThreeAndOnlyWithPermission() {
        fun fullScreen(level: Int, maxLevel: Int = 5, permission: Boolean = true) =
            EscalationPolicy.profile(
                level = level,
                maxLevel = maxLevel,
                channelsMask = ReminderChannels.FULLSCREEN,
                ttsMasterEnabled = true,
                canUseFullScreenIntent = permission,
                canDrawOverlays = true,
            ).fullScreen

        assertFalse(fullScreen(0))
        assertFalse(fullScreen(2))
        assertTrue(fullScreen(3))
        assertTrue(fullScreen(4))
        assertFalse(fullScreen(3, permission = false))
        assertFalse(fullScreen(5, maxLevel = 2))
    }

    @Test
    fun profile_overlayFromLevelFourAndOnlyWithPermission() {
        fun overlay(level: Int, maxLevel: Int = 5, permission: Boolean = true) =
            EscalationPolicy.profile(
                level = level,
                maxLevel = maxLevel,
                channelsMask = ReminderChannels.OVERLAY,
                ttsMasterEnabled = true,
                canUseFullScreenIntent = true,
                canDrawOverlays = permission,
            ).overlay

        assertFalse(overlay(0))
        assertFalse(overlay(3))
        assertTrue(overlay(4))
        assertTrue(overlay(5))
        assertFalse(overlay(4, permission = false))
        assertFalse(overlay(5, maxLevel = 3))
    }

    @Test
    fun reminderChannels_normalizeAlwaysIncludesNotificationWhenNonZero() {
        assertEquals(0, ReminderChannels.normalize(0))
        assertEquals(ReminderChannels.NOTIFICATION, ReminderChannels.normalize(ReminderChannels.NOTIFICATION))
        assertEquals(
            ReminderChannels.NOTIFICATION or ReminderChannels.TTS,
            ReminderChannels.normalize(ReminderChannels.TTS),
        )
        assertEquals(
            ReminderChannels.NOTIFICATION or ReminderChannels.GEOFENCE,
            ReminderChannels.normalize(ReminderChannels.GEOFENCE),
        )
        assertTrue(ReminderChannels.has(ReminderChannels.normalize(ReminderChannels.OVERLAY), ReminderChannels.NOTIFICATION))
        assertTrue(ReminderChannels.has(ReminderChannels.normalize(ReminderChannels.VIBRATION), ReminderChannels.VIBRATION))
    }

    @Test
    fun profile_geofenceChannelStillPostsNotification() {
        val profile = EscalationPolicy.profile(
            level = 0,
            maxLevel = 3,
            channelsMask = ReminderChannels.GEOFENCE,
            ttsMasterEnabled = true,
            canUseFullScreenIntent = true,
            canDrawOverlays = true,
        )
        assertTrue(profile.showNotification)
        assertEquals(NotificationTier.CALM, profile.tier)
    }
}
