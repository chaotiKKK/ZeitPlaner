package de.zeitplaner.app.domain.model

import java.time.LocalDate

enum class RecurrenceType {
    ONCE,
    DAILY,
    WEEKLY,
    EVERY_N_WEEKS,
    MONTHLY,
    QUARTERLY,
    YEARLY,
}

enum class Priority {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL,
}

enum class QuietHoursMode {
    GLOBAL,
    CUSTOM,
    OFF,
}

enum class PlanMode {
    PERIOD,
    EARLIEST,
}

/**
 * Bit mask of reminder channels.
 *
 * Notification is the base channel: every non-zero channel selection is normalized to include it,
 * because Android notifications carry the actions "Erledigt" and "Später". TTS, vibration,
 * full-screen and overlay are opt-in add-ons. Geofence is an additional trigger.
 */
object ReminderChannels {
    const val NOTIFICATION = 1 shl 0
    const val TTS = 1 shl 1
    const val VIBRATION = 1 shl 2
    const val FULLSCREEN = 1 shl 3
    const val GEOFENCE = 1 shl 4
    const val OVERLAY = 1 shl 5
    const val ALL = NOTIFICATION or TTS or VIBRATION or FULLSCREEN or GEOFENCE or OVERLAY

    /**
     * Routine reminders support time-based channels only. Geofence has no place/location on a
     * routine and is deliberately excluded.
     */
    const val ROUTINE_MASK = NOTIFICATION or TTS or VIBRATION or FULLSCREEN or OVERLAY

    fun has(mask: Int, channel: Int): Boolean = (mask and channel) != 0

    /** Returns 0 for 0, otherwise always includes NOTIFICATION. */
    fun normalize(mask: Int): Int {
        val cleaned = mask and ALL
        if (cleaned == 0) return 0
        return cleaned or NOTIFICATION
    }

    /** Removes unsupported channels (geofence), then normalizes like [normalize]. */
    fun normalizeRoutine(mask: Int): Int = normalize(mask and ROUTINE_MASK)

    val selectable: List<Int> = listOf(NOTIFICATION, TTS, VIBRATION, FULLSCREEN, OVERLAY, GEOFENCE)
}

data class CategorySpec(
    val id: Long,
    val name: String,
    val icon: String,
    val colorHex: String,
    val weeklyMinutes: Int,
    val defaultMinutes: Int = 30,
    val isDefault: Boolean = false,
    val sortOrder: Int = 0,
)

data class TaskSpec(
    val id: Long,
    val name: String,
    val categoryId: Long,
    val estimatedMinutes: Int,
    val recurrence: RecurrenceType = RecurrenceType.ONCE,
    val recurrenceNWeeks: Int = 2,
    val priority: Priority = Priority.MEDIUM,
    val weekdaysOnly: Boolean = false,
    val weekendOnly: Boolean = false,
    val allowedWeeks: List<Int> = emptyList(),
    val timeWindowStartMinute: Int? = null,
    val timeWindowEndMinute: Int? = null,
    val maxEscalation: Int = 3,
    val channels: Int = ReminderChannels.NOTIFICATION,
    val quietHoursMode: QuietHoursMode = QuietHoursMode.GLOBAL,
    val quietStartMinute: Int = 22 * 60,
    val quietEndMinute: Int = 7 * 60,
    val anchorEpochDay: Long = LocalDate.now().toEpochDay(),
    val tags: List<String> = emptyList(),
    val isCompleted: Boolean = false,
    val lastCompletedAt: Long? = null,
) {
    val isRecurring: Boolean get() = recurrence != RecurrenceType.ONCE
}

data class AppSettings(
    val quietHoursEnabled: Boolean = true,
    val quietStartMinute: Int = 22 * 60,
    val quietEndMinute: Int = 7 * 60,
    val defaultMaxEscalation: Int = 3,
    val ttsEnabled: Boolean = true,
)

enum class DocumentType {
    LETTER,
    INVOICE,
    OFFICIAL,
    CONTRACT,
    NOTICE,
    OTHER,
}

enum class DocumentStatus {
    NEW,
    TO_DO,
    WAITING,
    DONE,
    ARCHIVED,
}

object DefaultCategories {
    val ALL: List<CategorySpec> = listOf(
        CategorySpec(1, "Aufräumen", "🏠", "#7FD1C1", weeklyMinutes = 240, defaultMinutes = 30, isDefault = true, sortOrder = 1),
        CategorySpec(2, "Spülen", "🍽️", "#A8E6C1", weeklyMinutes = 180, defaultMinutes = 20, isDefault = true, sortOrder = 2),
        CategorySpec(3, "Wäsche", "🧺", "#B8E0F2", weeklyMinutes = 180, defaultMinutes = 45, isDefault = true, sortOrder = 3),
        CategorySpec(4, "Sortieren & Aussortieren", "📦", "#F2D8A8", weeklyMinutes = 120, defaultMinutes = 60, isDefault = true, sortOrder = 4),
        CategorySpec(5, "Papierkram", "📄", "#D9C8F2", weeklyMinutes = 120, defaultMinutes = 30, isDefault = true, sortOrder = 5),
        CategorySpec(6, "Kind", "👶", "#F2C8D9", weeklyMinutes = 1200, defaultMinutes = 120, isDefault = true, sortOrder = 6),
        CategorySpec(7, "Freizeit", "🎉", "#C8F2DC", weeklyMinutes = 600, defaultMinutes = 60, isDefault = true, sortOrder = 7),
    )
}
