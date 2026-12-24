package de.zeitplaner.app.domain.diabetes

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthConnectSyncPolicyTest {

    private val now = 1_700_000_000_000L

    @Test
    fun `foreground syncs on first run when no sync timestamp exists`() {
        assertTrue(sync(lastSyncAt = 0L))
    }

    @Test
    fun `foreground syncs only after the minimum interval`() {
        val interval = HealthConnectSyncPolicy.FOREGROUND_MIN_INTERVAL_MS
        assertTrue(sync(lastSyncAt = now - interval))
        assertFalse(sync(lastSyncAt = now - interval + 1))
        assertFalse(sync(lastSyncAt = now))
    }

    @Test
    fun `foreground syncs when last sync lies in the future after a clock change`() {
        assertTrue(sync(lastSyncAt = now + 60_000L))
    }

    @Test
    fun `foreground sync is skipped when auto-sync is off`() {
        assertFalse(sync(autoSync = false, lastSyncAt = 0L))
        assertFalse(sync(autoSync = false, lastSyncAt = now - 60_000L))
    }

    @Test
    fun `foreground sync is skipped when Health Connect is unavailable`() {
        assertFalse(sync(available = false, lastSyncAt = 0L))
    }

    @Test
    fun `foreground sync is skipped without read permission`() {
        assertFalse(sync(readGranted = false, lastSyncAt = 0L))
    }

    @Test
    fun `foreground sync respects a custom minimum interval`() {
        assertFalse(sync(lastSyncAt = now - 5_000L, minIntervalMs = 10_000L))
        assertTrue(sync(lastSyncAt = now - 10_000L, minIntervalMs = 10_000L))
    }

    @Test
    fun `background sync runs without background support when auto-sync and read access are present`() {
        assertTrue(background(backgroundSupported = false, backgroundGranted = false))
    }

    @Test
    fun `background sync requires background permission only when the feature is supported`() {
        assertFalse(background(backgroundSupported = true, backgroundGranted = false))
        assertTrue(background(backgroundSupported = true, backgroundGranted = true))
    }

    @Test
    fun `background sync is skipped when auto-sync is off, Health Connect is unavailable, or read access is missing`() {
        assertFalse(background(autoSync = false))
        assertFalse(background(available = false))
        assertFalse(background(readGranted = false))
    }

    private fun sync(
        autoSync: Boolean = true,
        available: Boolean = true,
        readGranted: Boolean = true,
        lastSyncAt: Long,
        minIntervalMs: Long = HealthConnectSyncPolicy.FOREGROUND_MIN_INTERVAL_MS,
    ): Boolean = HealthConnectSyncPolicy.shouldSyncInForeground(
        autoSync = autoSync,
        available = available,
        readGranted = readGranted,
        lastSyncAt = lastSyncAt,
        now = now,
        minIntervalMs = minIntervalMs,
    )

    private fun background(
        autoSync: Boolean = true,
        available: Boolean = true,
        readGranted: Boolean = true,
        backgroundSupported: Boolean = false,
        backgroundGranted: Boolean = false,
    ): Boolean = HealthConnectSyncPolicy.shouldRunBackgroundSync(
        autoSync = autoSync,
        available = available,
        readGranted = readGranted,
        backgroundSupported = backgroundSupported,
        backgroundGranted = backgroundGranted,
    )
}
