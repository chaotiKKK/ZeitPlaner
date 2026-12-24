package de.zeitplaner.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import de.zeitplaner.app.domain.diabetes.GlucoseSource
import de.zeitplaner.app.domain.model.DocumentStatus
import de.zeitplaner.app.domain.model.DocumentType
import de.zeitplaner.app.domain.model.PlanMode
import de.zeitplaner.app.domain.model.Priority
import de.zeitplaner.app.domain.model.QuietHoursMode
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.model.ReminderChannels
import java.time.LocalDate

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val icon: String,
    val colorHex: String,
    val weeklyMinutes: Int,
    val defaultMinutes: Int,
    val isDefault: Boolean = false,
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "tasks",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index("categoryId"),
        Index("reminderAt"),
        Index("isReminderActive"),
    ],
)
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val categoryId: Long,
    val description: String = "",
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
    val quietHoursMode: QuietHoursMode = QuietHoursMode.GLOBAL,
    val quietStartMinute: Int = 22 * 60,
    val quietEndMinute: Int = 7 * 60,
    val channels: Int = ReminderChannels.NOTIFICATION,
    val geofenceLat: Double? = null,
    val geofenceLng: Double? = null,
    val geofenceRadiusM: Int? = null,
    val tags: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val startDateEpochDay: Long = LocalDate.now().toEpochDay(),
    val reminderEnabled: Boolean = true,
    /** Epoch millis of the next scheduled reminder while it is waiting, null while active or unscheduled. */
    val reminderAt: Long? = null,
    /** Time-of-day of the configured reminder; preserved across snoozes and reused for the next occurrence. */
    val reminderTimeMinute: Int? = null,
    val isReminderActive: Boolean = false,
    val escalationLevel: Int = 0,
    val isCompleted: Boolean = false,
    val lastCompletedAt: Long? = null,
)

@Entity(
    tableName = "task_dependencies",
    primaryKeys = ["taskId", "dependsOnTaskId"],
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["dependsOnTaskId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("dependsOnTaskId")],
)
data class TaskDependencyEntity(
    val taskId: Long,
    val dependsOnTaskId: Long,
)

@Entity(
    tableName = "plans",
    indices = [Index("startYear"), Index("endYear")],
)
data class PlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val mode: PlanMode,
    val startYear: Int,
    val startWeek: Int,
    val endYear: Int,
    val endWeek: Int,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "plan_tasks",
    primaryKeys = ["planId", "taskId"],
    foreignKeys = [
        ForeignKey(
            entity = PlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("taskId")],
)
data class PlanTaskEntity(
    val planId: Long,
    val taskId: Long,
)

@Entity(
    tableName = "task_steps",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("taskId")],
)
data class TaskStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val title: String,
    val estimatedMinutes: Int = 10,
    val sortOrder: Int = 0,
    val isDone: Boolean = false,
    val doneAt: Long? = null,
)

/** A freely definable daily/weekly rhythm. daysMask bit 0 = Monday ... bit 6 = Sunday. */
@Entity(
    tableName = "routines",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("categoryId")],
)
data class RoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val daysMask: Int,
    val startMinute: Int,
    val durationMinutes: Int = 15,
    val categoryId: Long? = null,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    /** Optional reminder; disabled by default so existing routines stay check-in only. */
    @ColumnInfo(defaultValue = "0") val reminderEnabled: Boolean = false,
    /** Remind this many minutes before [startMinute] (0–240). */
    @ColumnInfo(defaultValue = "0") val reminderLeadMinutes: Int = 0,
    /** Supported routine reminder channels (notification, TTS, vibration, fullscreen, overlay). */
    @ColumnInfo(defaultValue = "1") val channels: Int = ReminderChannels.NOTIFICATION,
    /** Maximum escalation level 0–5 for snoozing. */
    @ColumnInfo(defaultValue = "3") val maxEscalation: Int = 3,
    /** Epoch millis of the next scheduled reminder while waiting; null while active or disabled. */
    val reminderAt: Long? = null,
    /** Scheduled routine day (epochDay) the pending or active reminder belongs to. */
    val reminderDay: Long? = null,
    @ColumnInfo(defaultValue = "0") val isReminderActive: Boolean = false,
    @ColumnInfo(defaultValue = "0") val escalationLevel: Int = 0,
)

@Entity(
    tableName = "routine_checkins",
    primaryKeys = ["routineId", "epochDay"],
    foreignKeys = [
        ForeignKey(
            entity = RoutineEntity::class,
            parentColumns = ["id"],
            childColumns = ["routineId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("epochDay")],
)
data class RoutineCheckinEntity(
    val routineId: Long,
    val epochDay: Long,
    val completedAt: Long,
)

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val type: DocumentType = DocumentType.OTHER,
    val sender: String = "",
    val recipient: String = "",
    val documentDateEpochDay: Long? = null,
    val dueDateEpochDay: Long? = null,
    val reference: String = "",
    val notes: String = "",
    val tags: List<String> = emptyList(),
    val status: DocumentStatus = DocumentStatus.NEW,
    val ocrText: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "document_pages",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("documentId")],
)
data class DocumentPageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val pageIndex: Int,
    /** File name inside filesDir/scans. */
    val fileName: String,
    val width: Int = 0,
    val height: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Locally stored glucose reading; values stay canonical in mg/dL. */
@Entity(
    tableName = "glucose_readings",
    indices = [
        Index("timestamp"),
        Index(value = ["externalId"], unique = true),
    ],
)
data class GlucoseReadingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val valueMgDl: Double,
    val timestamp: Long,
    val source: GlucoseSource = GlucoseSource.MANUAL,
    /** Stable id for Health Connect / CSV deduplication; null for manual entries. */
    val externalId: String? = null,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)
