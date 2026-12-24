package de.zeitplaner.app.domain.diabetes

/**
 * Pure timing and permission rules for the native Health Connect bridge. Kept free of Android
 * imports so the rules are covered by plain unit tests.
 */
object HealthConnectSyncPolicy {
    /** Minimum time between automatic foreground syncs. */
    const val FOREGROUND_MIN_INTERVAL_MS = 30_000L

    /** Poll interval while the diabetes screen is visible. */
    const val SCREEN_POLL_INTERVAL_MS = 60_000L

    fun shouldSyncInForeground(
        autoSync: Boolean,
        available: Boolean,
        readGranted: Boolean,
        lastSyncAt: Long,
        now: Long,
        minIntervalMs: Long = FOREGROUND_MIN_INTERVAL_MS,
    ): Boolean {
        if (!autoSync || !available || !readGranted) return false
        if (lastSyncAt <= 0L) return true
        // A timestamp in the future means the clock moved back; sync instead of skipping forever.
        if (lastSyncAt > now) return true
        return now - lastSyncAt >= minIntervalMs
    }

    fun shouldRunBackgroundSync(
        autoSync: Boolean,
        available: Boolean,
        readGranted: Boolean,
        backgroundSupported: Boolean,
        backgroundGranted: Boolean,
    ): Boolean {
        if (!autoSync || !available || !readGranted) return false
        return !backgroundSupported || backgroundGranted
    }
}
