package de.zeitplaner.desktop.model

import de.zeitplaner.app.domain.diabetes.DiabetesSettings
import de.zeitplaner.app.domain.diabetes.GlucoseAlarmState
import de.zeitplaner.app.domain.diabetes.GlucosePoint
import de.zeitplaner.app.domain.diabetes.GlucoseSource
import de.zeitplaner.app.domain.diabetes.GlucoseStatus
import de.zeitplaner.app.domain.diabetes.GlucoseUnit
import de.zeitplaner.app.domain.model.AppSettings
import de.zeitplaner.app.domain.model.CategorySpec
import de.zeitplaner.app.domain.model.DocumentStatus
import de.zeitplaner.app.domain.model.DocumentType
import de.zeitplaner.app.domain.model.PlanMode
import de.zeitplaner.app.domain.model.Priority
import de.zeitplaner.app.domain.model.QuietHoursMode
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.model.ReminderChannels
import de.zeitplaner.app.domain.model.TaskSpec
import de.zeitplaner.app.domain.tasks.TaskRules
import kotlinx.serialization.Serializable
import java.time.LocalDate

/**
 * Local JSON persistence model for the Windows app. Field names follow the Android entities so
 * both apps describe the same data, but these classes stay free of Room/Android annotations.
 */
@Serializable
data class DesktopData(
    val schemaVersion: Int = 1,
    val categories: List<DCategory> = emptyList(),
    val tasks: List<DTask> = emptyList(),
    val routines: List<DRoutine> = emptyList(),
    val checkins: List<DCheckIn> = emptyList(),
    val documents: List<DDocument> = emptyList(),
    val readings: List<DReading> = emptyList(),
    val plans: List<DPlan> = emptyList(),
    val settings: DSettings = DSettings(),
    val glucoseSettings: DGlucoseSettings = DGlucoseSettings(),
    val alarmState: DAlarmState = DAlarmState(),
    val applicantProfile: DApplicantProfile = DApplicantProfile(),
    val bankStatements: List<DBankStatement> = emptyList(),
    val behoerdenpostSettings: DBehoerdenpostSettings = DBehoerdenpostSettings(),
    val submissions: List<DSubmissionLog> = emptyList(),
)

@Serializable
data class DCategory(
    val id: Long = 0,
    val name: String = "",
    val icon: String = "📌",
    val colorHex: String = "#7FD1C1",
    val weeklyMinutes: Int = 120,
    val defaultMinutes: Int = 30,
    val isDefault: Boolean = false,
    val sortOrder: Int = 0,
)

@Serializable
data class DTaskStep(
    val id: Long = 0,
    val title: String = "",
    val estimatedMinutes: Int = 10,
    val sortOrder: Int = 0,
    val isDone: Boolean = false,
    val doneAt: Long? = null,
)

@Serializable
data class DTask(
    val id: Long = 0,
    val name: String = "",
    val categoryId: Long = 0,
    val description: String = "",
    val estimatedMinutes: Int = 30,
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
    val tags: List<String> = emptyList(),
    val createdAt: Long = 0,
    val startDateEpochDay: Long = LocalDate.now().toEpochDay(),
    val reminderEnabled: Boolean = false,
    val reminderAt: Long? = null,
    val reminderTimeMinute: Int? = null,
    val isReminderActive: Boolean = false,
    val escalationLevel: Int = 0,
    val isCompleted: Boolean = false,
    val lastCompletedAt: Long? = null,
    val steps: List<DTaskStep> = emptyList(),
    val dependsOnTaskIds: List<Long> = emptyList(),
)

@Serializable
data class DRoutine(
    val id: Long = 0,
    val name: String = "",
    val daysMask: Int = 0,
    val startMinute: Int = 8 * 60,
    val durationMinutes: Int = 15,
    val categoryId: Long? = null,
    val notes: String = "",
    val createdAt: Long = 0,
    // Reminder fields exist for schema compatibility with the Android data model.
    // The Windows app schedules check-ins; it does not fire routine reminders.
    val reminderEnabled: Boolean = false,
    val reminderLeadMinutes: Int = 0,
    val channels: Int = ReminderChannels.NOTIFICATION,
    val maxEscalation: Int = 3,
    val reminderAt: Long? = null,
    val reminderDay: Long? = null,
    val isReminderActive: Boolean = false,
    val escalationLevel: Int = 0,
)

@Serializable
data class DCheckIn(
    val routineId: Long,
    val epochDay: Long,
    val completedAt: Long,
)

@Serializable
data class DDocument(
    val id: Long = 0,
    val title: String = "",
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
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    /** Optional link to a local file (PDF, image, ...) that can be opened with the system viewer. */
    val filePath: String? = null,
)

@Serializable
data class DReading(
    val id: Long = 0,
    val valueMgDl: Double = 0.0,
    val timestamp: Long = 0,
    val source: GlucoseSource = GlucoseSource.MANUAL,
    val externalId: String? = null,
    val note: String = "",
    val createdAt: Long = 0,
)

@Serializable
data class DPlan(
    val id: Long = 0,
    val name: String = "",
    val mode: PlanMode = PlanMode.PERIOD,
    val startYear: Int = 0,
    val startWeek: Int = 1,
    val endYear: Int = 0,
    val endWeek: Int = 1,
    val createdAt: Long = 0,
    val taskIds: List<Long> = emptyList(),
)

@Serializable
data class DApplicantProfile(
    val fullName: String = "",
    val street: String = "",
    val postalCode: String = "",
    val city: String = "Wiesbaden",
    val email: String = "",
    val phone: String = "",
    val place: String = "Wiesbaden",
)

@Serializable
data class DBankStatement(
    val id: Long = 0,
    val fileName: String = "",
    val storedName: String = "",
    val sha256: String = "",
    val format: String = "OTHER",
    val bank: String = "",
    val account: String = "",
    val periodFromEpochDay: Long? = null,
    val periodToEpochDay: Long? = null,
    val transactionCount: Int = 0,
    val creditsCents: Long? = null,
    val debitsCents: Long? = null,
    val currency: String = "EUR",
    val source: String = "MANUAL",
    val importedAt: Long = 0,
    val sizeBytes: Long = 0,
    val warning: String = "",
)

@Serializable
data class DBehoerdenpostSettings(
    val inboxFolder: String = "",
    val autoImport: Boolean = false,
    val lastScanAt: Long = 0,
    val lastScanImported: Int = 0,
)

@Serializable
data class DSubmissionLog(
    val id: Long = 0,
    val createdAt: Long = 0,
    val authorityId: String = "",
    val authorityName: String = "",
    val templateId: String = "",
    val subject: String = "",
    val channel: String = "",
    val officialUrl: String = "",
    val packageDir: String = "",
    val pdfPath: String = "",
    val fileNames: List<String> = emptyList(),
    val status: String = "PREPARED",
    val submittedAt: Long? = null,
    val reference: String = "",
)

@Serializable
data class DSettings(
    val quietHoursEnabled: Boolean = true,
    val quietStartMinute: Int = 22 * 60,
    val quietEndMinute: Int = 7 * 60,
    val defaultMaxEscalation: Int = 3,
    val ttsEnabled: Boolean = true,
    val darkMode: Boolean = false,
    val autoUpdateCheck: Boolean = true,
    val lastUpdateCheckAt: Long = 0,
)

@Serializable
data class DGlucoseSettings(
    val unit: GlucoseUnit = GlucoseUnit.MG_DL,
    val targetLowMgDl: Double = 70.0,
    val targetHighMgDl: Double = 180.0,
    val urgentLowMgDl: Double = 54.0,
    val urgentHighMgDl: Double = 250.0,
    val alarmsEnabled: Boolean = false,
    val repeatMinutes: Int = 15,
)

@Serializable
data class DAlarmState(
    val lastAlertLevel: GlucoseStatus? = null,
    val lastAlertAt: Long? = null,
)

// ---------------------------------------------------------------------------------------------
// Mappings to the shared domain layer
// ---------------------------------------------------------------------------------------------

fun DCategory.toSpec(): CategorySpec = CategorySpec(
    id = id,
    name = name,
    icon = icon,
    colorHex = colorHex,
    weeklyMinutes = weeklyMinutes,
    defaultMinutes = defaultMinutes,
    isDefault = isDefault,
    sortOrder = sortOrder,
)

fun DTask.toSpec(): TaskSpec = TaskSpec(
    id = id,
    name = name,
    categoryId = categoryId,
    estimatedMinutes = estimatedMinutes,
    recurrence = recurrence,
    recurrenceNWeeks = recurrenceNWeeks,
    priority = priority,
    weekdaysOnly = weekdaysOnly,
    weekendOnly = weekendOnly,
    allowedWeeks = allowedWeeks,
    timeWindowStartMinute = timeWindowStartMinute,
    timeWindowEndMinute = timeWindowEndMinute,
    maxEscalation = maxEscalation,
    channels = channels,
    quietHoursMode = quietHoursMode,
    quietStartMinute = quietStartMinute,
    quietEndMinute = quietEndMinute,
    anchorEpochDay = startDateEpochDay,
    tags = tags,
    isCompleted = isCompleted,
    lastCompletedAt = lastCompletedAt,
)

fun DTask.isOnceDone(): Boolean = TaskRules.isOnceDone(isCompleted, recurrence)

fun DSettings.toDomain(): AppSettings = AppSettings(
    quietHoursEnabled = quietHoursEnabled,
    quietStartMinute = quietStartMinute,
    quietEndMinute = quietEndMinute,
    defaultMaxEscalation = defaultMaxEscalation,
    ttsEnabled = ttsEnabled,
)

fun DGlucoseSettings.toDomain(): DiabetesSettings = DiabetesSettings(
    unit = unit,
    targetLowMgDl = targetLowMgDl,
    targetHighMgDl = targetHighMgDl,
    urgentLowMgDl = urgentLowMgDl,
    urgentHighMgDl = urgentHighMgDl,
    alarmsEnabled = alarmsEnabled,
    repeatMinutes = repeatMinutes,
    // Health Connect auto-sync does not exist on Windows; the flag stays for the shared model.
    autoSync = false,
)

fun DiabetesSettings.toDto(): DGlucoseSettings = DGlucoseSettings(
    unit = unit,
    targetLowMgDl = targetLowMgDl,
    targetHighMgDl = targetHighMgDl,
    urgentLowMgDl = urgentLowMgDl,
    urgentHighMgDl = urgentHighMgDl,
    alarmsEnabled = alarmsEnabled,
    repeatMinutes = repeatMinutes,
)

fun DAlarmState.toDomain(): GlucoseAlarmState = GlucoseAlarmState(
    lastAlertLevel = lastAlertLevel,
    lastAlertAt = lastAlertAt,
)

fun DReading.toPoint(): GlucosePoint = GlucosePoint(timestamp = timestamp, valueMgDl = valueMgDl)
