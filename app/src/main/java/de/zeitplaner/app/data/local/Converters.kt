package de.zeitplaner.app.data.local

import androidx.room.TypeConverter
import de.zeitplaner.app.domain.model.DocumentStatus
import de.zeitplaner.app.domain.model.DocumentType
import de.zeitplaner.app.domain.model.PlanMode
import de.zeitplaner.app.domain.model.Priority
import de.zeitplaner.app.domain.model.QuietHoursMode
import de.zeitplaner.app.domain.model.RecurrenceType

class Converters {
    @TypeConverter
    fun fromRecurrence(value: RecurrenceType): String = value.name

    @TypeConverter
    fun toRecurrence(value: String): RecurrenceType =
        runCatching { RecurrenceType.valueOf(value) }.getOrDefault(RecurrenceType.ONCE)

    @TypeConverter
    fun fromPriority(value: Priority): String = value.name

    @TypeConverter
    fun toPriority(value: String): Priority =
        runCatching { Priority.valueOf(value) }.getOrDefault(Priority.MEDIUM)

    @TypeConverter
    fun fromQuietHoursMode(value: QuietHoursMode): String = value.name

    @TypeConverter
    fun toQuietHoursMode(value: String): QuietHoursMode =
        runCatching { QuietHoursMode.valueOf(value) }.getOrDefault(QuietHoursMode.GLOBAL)

    @TypeConverter
    fun fromPlanMode(value: PlanMode): String = value.name

    @TypeConverter
    fun toPlanMode(value: String): PlanMode =
        runCatching { PlanMode.valueOf(value) }.getOrDefault(PlanMode.PERIOD)

    @TypeConverter
    fun fromDocumentType(value: DocumentType): String = value.name

    @TypeConverter
    fun toDocumentType(value: String): DocumentType =
        runCatching { DocumentType.valueOf(value) }.getOrDefault(DocumentType.OTHER)

    @TypeConverter
    fun fromDocumentStatus(value: DocumentStatus): String = value.name

    @TypeConverter
    fun toDocumentStatus(value: String): DocumentStatus =
        runCatching { DocumentStatus.valueOf(value) }.getOrDefault(DocumentStatus.NEW)

    @TypeConverter
    fun fromIntList(value: List<Int>): String = value.joinToString(",")

    @TypeConverter
    fun toIntList(value: String): List<Int> =
        if (value.isBlank()) emptyList() else value.split(',').mapNotNull { it.trim().toIntOrNull() }

    @TypeConverter
    fun fromStringList(value: List<String>): String = value.joinToString(UNIT_SEPARATOR)

    @TypeConverter
    fun toStringList(value: String): List<String> =
        if (value.isEmpty()) emptyList() else value.split(UNIT_SEPARATOR).filter { it.isNotBlank() }

    companion object {
        private const val UNIT_SEPARATOR = "\u001F"
    }
}
