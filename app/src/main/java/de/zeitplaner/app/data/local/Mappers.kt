package de.zeitplaner.app.data.local

import de.zeitplaner.app.domain.model.CategorySpec
import de.zeitplaner.app.domain.model.TaskSpec

fun CategoryEntity.toSpec(): CategorySpec = CategorySpec(
    id = id,
    name = name,
    icon = icon,
    colorHex = colorHex,
    weeklyMinutes = weeklyMinutes,
    defaultMinutes = defaultMinutes,
    isDefault = isDefault,
    sortOrder = sortOrder,
)

fun TaskEntity.toSpec(): TaskSpec = TaskSpec(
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
