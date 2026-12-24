package de.zeitplaner.app.data.repository

import de.zeitplaner.app.data.local.CategoryDao
import de.zeitplaner.app.data.local.RoutineCheckinEntity
import de.zeitplaner.app.data.local.RoutineDao
import de.zeitplaner.app.data.local.RoutineEntity
import de.zeitplaner.app.domain.model.QuietHoursMode
import de.zeitplaner.app.domain.model.ReminderChannels
import de.zeitplaner.app.domain.reminder.EscalationPolicy
import de.zeitplaner.app.domain.reminder.QuietHours
import de.zeitplaner.app.domain.rhythm.RhythmCalculator
import de.zeitplaner.app.domain.rhythm.RoutineReminderCalculator
import de.zeitplaner.app.reminders.RoutineReminderDelivery
import de.zeitplaner.app.reminders.RoutineReminderScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

sealed interface RoutineSaveResult {
    data class Success(val id: Long) : RoutineSaveResult
    data class Failure(val reason: RoutineError) : RoutineSaveResult
}

enum class RoutineError {
    EMPTY_NAME,
    INVALID_DAYS,
    INVALID_VALUES,
    NOT_FOUND,
}

/**
 * Stores freely definable routines and their daily check-ins, plus optional routine reminders.
 * All data stays local. Reminder state changes run under one Mutex so alarm broadcasts, watchdog
 * work and UI actions cannot interleave.
 */
@Singleton
class RoutineRepository @Inject constructor(
    private val routineDao: RoutineDao,
    private val categoryDao: CategoryDao,
    private val settingsRepository: SettingsRepository,
    private val scheduler: RoutineReminderScheduler,
    private val delivery: RoutineReminderDelivery,
) {
    private val mutex = Mutex()

    val routines: Flow<List<RoutineEntity>> = routineDao.observeRoutines()
    val checkins: Flow<List<RoutineCheckinEntity>> = routineDao.observeCheckins()

    suspend fun getRoutine(id: Long): RoutineEntity? = routineDao.getById(id)

    // ---------------------------------------------------------------------------------------------
    // Save / delete
    // ---------------------------------------------------------------------------------------------

    suspend fun saveRoutine(
        id: Long?,
        name: String,
        daysMask: Int,
        startMinute: Int,
        durationMinutes: Int,
        categoryId: Long?,
        notes: String,
        reminderEnabled: Boolean = false,
        reminderLeadMinutes: Int = 0,
        channels: Int = ReminderChannels.NOTIFICATION,
        maxEscalation: Int = 3,
        now: Long = System.currentTimeMillis(),
    ): RoutineSaveResult = mutex.withLock {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return@withLock RoutineSaveResult.Failure(RoutineError.EMPTY_NAME)
        val mask = RhythmCalculator.normalizeMask(daysMask)
        if (mask == 0) return@withLock RoutineSaveResult.Failure(RoutineError.INVALID_DAYS)
        if (startMinute !in 0..1439 || durationMinutes !in 5..600 ||
            reminderLeadMinutes !in RoutineReminderCalculator.MIN_LEAD_MINUTES..RoutineReminderCalculator.MAX_LEAD_MINUTES
        ) {
            return@withLock RoutineSaveResult.Failure(RoutineError.INVALID_VALUES)
        }
        val validCategoryId = categoryId?.takeIf { it > 0L && categoryDao.getById(it) != null }
        val cleanNotes = notes.trim().take(600)
        val normalizedChannels = ReminderChannels.normalizeRoutine(channels)
        val effectiveEnabled = reminderEnabled && normalizedChannels != 0
        val lead = RoutineReminderCalculator.normalizeLead(reminderLeadMinutes)
        val clampedEscalation = maxEscalation.coerceIn(0, 5)
        val truncatedName = cleanName.take(80)
        val zone = ZoneId.systemDefault()

        val existing = if (id == null) null else routineDao.getById(id)
        if (id != null && existing == null) {
            return@withLock RoutineSaveResult.Failure(RoutineError.NOT_FOUND)
        }

        if (existing == null) {
            val scheduled = if (effectiveEnabled) {
                RoutineReminderCalculator.nextAfter(mask, startMinute, lead, now, zone)
            } else {
                null
            }
            val newId = routineDao.insert(
                RoutineEntity(
                    name = truncatedName,
                    daysMask = mask,
                    startMinute = startMinute,
                    durationMinutes = durationMinutes,
                    categoryId = validCategoryId,
                    notes = cleanNotes,
                    reminderEnabled = effectiveEnabled,
                    reminderLeadMinutes = lead,
                    channels = normalizedChannels,
                    maxEscalation = clampedEscalation,
                    reminderAt = scheduled?.triggerAt,
                    reminderDay = scheduled?.epochDay,
                    isReminderActive = false,
                    escalationLevel = 0,
                ),
            )
            if (scheduled != null) {
                scheduler.schedule(newId, scheduled.triggerAt)
            }
            return@withLock RoutineSaveResult.Success(newId)
        }
        val routineId = id ?: return@withLock RoutineSaveResult.Failure(RoutineError.NOT_FOUND)

        val scheduleChanged = existing.reminderEnabled != effectiveEnabled ||
            existing.daysMask != mask ||
            existing.startMinute != startMinute ||
            existing.reminderLeadMinutes != lead
        val updatedBase = existing.copy(
            name = truncatedName,
            daysMask = mask,
            startMinute = startMinute,
            durationMinutes = durationMinutes,
            categoryId = validCategoryId,
            notes = cleanNotes,
            reminderEnabled = effectiveEnabled,
            reminderLeadMinutes = lead,
            channels = normalizedChannels,
            maxEscalation = clampedEscalation,
        )

        when {
            scheduleChanged -> {
                scheduler.cancel(routineId)
                delivery.cancel(routineId)
                val scheduled = if (effectiveEnabled) {
                    RoutineReminderCalculator.nextAfter(mask, startMinute, lead, now, zone)
                } else {
                    null
                }
                val updated = updatedBase.copy(
                    reminderAt = scheduled?.triggerAt,
                    reminderDay = scheduled?.epochDay,
                    isReminderActive = false,
                    escalationLevel = 0,
                )
                routineDao.update(updated)
                if (scheduled != null) {
                    scheduler.schedule(routineId, scheduled.triggerAt)
                }
            }

            effectiveEnabled && !existing.isReminderActive && existing.reminderAt == null -> {
                // Defensive recovery: enabled but unscheduled.
                val scheduled = RoutineReminderCalculator.nextAfter(mask, startMinute, lead, now, zone)
                val updated = updatedBase.copy(
                    reminderAt = scheduled?.triggerAt,
                    reminderDay = scheduled?.epochDay,
                    isReminderActive = false,
                    escalationLevel = 0,
                )
                routineDao.update(updated)
                if (scheduled != null) {
                    scheduler.schedule(routineId, scheduled.triggerAt)
                }
            }

            else -> {
                val updated = updatedBase.copy(
                    escalationLevel = existing.escalationLevel.coerceAtMost(clampedEscalation),
                )
                routineDao.update(updated)
                val deliveryChanged = existing.name != truncatedName ||
                    existing.channels != normalizedChannels ||
                    existing.maxEscalation != clampedEscalation ||
                    existing.categoryId != validCategoryId
                if (existing.isReminderActive && deliveryChanged) {
                    val settings = settingsRepository.current()
                    val category = updated.categoryId?.let { categoryDao.getById(it) }
                    delivery.deliver(updated, category, settings.ttsEnabled)
                }
            }
        }
        RoutineSaveResult.Success(routineId)
    }

    suspend fun deleteRoutine(id: Long) = mutex.withLock {
        val existing = routineDao.getById(id) ?: return@withLock
        scheduler.cancel(id)
        delivery.cancel(id)
        routineDao.delete(existing)
    }

    // ---------------------------------------------------------------------------------------------
    // Check-ins
    // ---------------------------------------------------------------------------------------------

    /** Toggles the check-in for one routine on one day (today or a past day). */
    suspend fun toggleCheckin(routineId: Long, epochDay: Long, now: Long = System.currentTimeMillis()) =
        mutex.withLock {
            val routine = routineDao.getById(routineId) ?: return@withLock
            val zone = ZoneId.systemDefault()
            val todayEpoch = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()
            if (epochDay > todayEpoch) return@withLock
            val existing = routineDao.getCheckin(routineId, epochDay)
            if (existing != null) {
                routineDao.deleteCheckin(routineId, epochDay)
                restoreEarlierReminderAfterUncheckLocked(routine, epochDay, now)
            } else {
                routineDao.insertCheckin(
                    RoutineCheckinEntity(routineId = routineId, epochDay = epochDay, completedAt = now),
                )
                if (routine.reminderDay == epochDay) {
                    scheduler.cancel(routineId)
                    delivery.cancel(routineId)
                    val next = if (routine.reminderEnabled && routine.channels != 0) {
                        RoutineReminderCalculator.nextAfter(
                            daysMask = routine.daysMask,
                            startMinute = routine.startMinute,
                            leadMinutes = routine.reminderLeadMinutes,
                            nowMillis = now,
                            zone = zone,
                            afterEpochDayExclusive = epochDay,
                        )
                    } else {
                        null
                    }
                    routineDao.update(
                        routine.copy(
                            isReminderActive = false,
                            escalationLevel = 0,
                            reminderAt = next?.triggerAt,
                            reminderDay = next?.epochDay,
                        ),
                    )
                    if (next != null) scheduler.schedule(routineId, next.triggerAt)
                }
            }
        }

    // ---------------------------------------------------------------------------------------------
    // Reminder state machine
    // ---------------------------------------------------------------------------------------------

    /** Fires a due pending routine reminder; called by the alarm receiver. */
    suspend fun fireRoutineReminder(routineId: Long, now: Long = System.currentTimeMillis()) =
        mutex.withLock {
            fireLocked(routineId, now)
        }

    /**
     * Called by the periodic WorkManager watchdog as a safety net for missed alarms. Also re-arms
     * future pending alarms in case the OS dropped them (e.g. after an app update or force-stop).
     */
    suspend fun fireDueRoutineReminders(now: Long = System.currentTimeMillis()) = mutex.withLock {
        for (routine in routineDao.getPendingReminders()) {
            val triggerAt = routine.reminderAt ?: continue
            if (triggerAt <= now) {
                fireLocked(routine.id, now)
            } else {
                scheduler.schedule(routine.id, triggerAt)
            }
        }
    }

    /**
     * "Done" action of a routine reminder: marks the routine's reminder day as checked in, clears
     * the alert and schedules the next upcoming reminder.
     */
    suspend fun completeRoutineReminder(routineId: Long, now: Long = System.currentTimeMillis()) =
        mutex.withLock {
            val zone = ZoneId.systemDefault()
            val routine = routineDao.getById(routineId) ?: return@withLock
            // Only an actually active alert may be completed; this makes duplicate Done taps or
            // stale Done actions after snoozing/check-in a no-op instead of consuming a later day.
            if (!routine.isReminderActive) return@withLock
            val todayEpoch = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()
            // Mark the routine's reminder day, even when a large lead time delivers it before midnight.
            val day = routine.reminderDay ?: todayEpoch
            routineDao.insertCheckin(
                RoutineCheckinEntity(routineId = routineId, epochDay = day, completedAt = now),
            )
            scheduler.cancel(routineId)
            delivery.cancel(routineId)
            val next = if (routine.reminderEnabled && routine.channels != 0) {
                RoutineReminderCalculator.nextAfter(
                    daysMask = routine.daysMask,
                    startMinute = routine.startMinute,
                    leadMinutes = routine.reminderLeadMinutes,
                    nowMillis = now,
                    zone = zone,
                    afterEpochDayExclusive = day,
                )
            } else {
                null
            }
            routineDao.update(
                routine.copy(
                    isReminderActive = false,
                    escalationLevel = 0,
                    reminderAt = next?.triggerAt,
                    reminderDay = next?.epochDay,
                ),
            )
            if (next != null) scheduler.schedule(routineId, next.triggerAt)
        }

    /** "Later" action: raises the escalation level (capped) and reschedules using the policy table. */
    suspend fun snoozeRoutineReminder(routineId: Long, now: Long = System.currentTimeMillis()) =
        mutex.withLock {
            val routine = routineDao.getById(routineId) ?: return@withLock
            if (!routine.reminderEnabled || routine.channels == 0 || !routine.isReminderActive) return@withLock
            val effective = EscalationPolicy.effectiveLevel(routine.escalationLevel, routine.maxEscalation)
            val decision = EscalationPolicy.snooze(effective, routine.maxEscalation)
            val nextAt = now + decision.delayMinutes * 60_000L
            val updated = routine.copy(
                escalationLevel = decision.nextLevel,
                isReminderActive = false,
                reminderAt = nextAt,
            )
            routineDao.update(updated)
            scheduler.cancel(routineId)
            delivery.cancel(routineId)
            scheduler.schedule(routineId, nextAt)
        }

    /**
     * Restores routine reminders after reboot/update/time change: active alerts are redelivered
     * (or deferred through quiet hours), due pending reminders fire or roll forward, and future
     * reminders are scheduled again.
     */
    suspend fun restoreAfterBoot(now: Long = System.currentTimeMillis()) = mutex.withLock {
        val settings = settingsRepository.current()
        val zone = ZoneId.systemDefault()
        val nowZdt = Instant.ofEpochMilli(now).atZone(zone)

        for (routine in routineDao.getActiveReminders()) {
            if (!routine.reminderEnabled || routine.channels == 0) {
                delivery.cancel(routine.id)
                clearReminderStateLocked(routine)
                continue
            }
            // App-start restore must not re-alert an already visible reminder.
            if (delivery.isNotificationActive(routine.id)) continue
            val quiet = QuietHours.resolve(
                QuietHoursMode.GLOBAL,
                settings.quietStartMinute,
                settings.quietEndMinute,
                settings,
            )
            val quietEnd = if (quiet.enabled) {
                QuietHours.nextQuietEnd(nowZdt, quiet.startMinute, quiet.endMinute)
            } else {
                null
            }
            if (quietEnd != null) {
                val target = quietEnd.toInstant().toEpochMilli()
                val updated = routine.copy(isReminderActive = false, reminderAt = target)
                routineDao.update(updated)
                scheduler.schedule(routine.id, target)
            } else {
                val category = routine.categoryId?.let { categoryDao.getById(it) }
                delivery.deliver(routine, category, settings.ttsEnabled)
            }
        }

        for (routine in routineDao.getPendingReminders()) {
            val storedAt = routine.reminderAt ?: continue
            // Recompute local-time triggers under the current time zone (e.g. after a timezone
            // change). Snoozed reminders keep their absolute "now + delay" timestamp.
            val triggerAt = if (routine.escalationLevel == 0 && routine.reminderDay != null) {
                val recomputed = RoutineReminderCalculator.triggerForEpochDay(
                    epochDay = routine.reminderDay,
                    startMinute = routine.startMinute,
                    leadMinutes = routine.reminderLeadMinutes,
                    zone = zone,
                )
                if (recomputed != storedAt) routineDao.update(routine.copy(reminderAt = recomputed))
                recomputed
            } else {
                storedAt
            }
            if (triggerAt <= now) {
                fireLocked(routine.id, now)
            } else {
                scheduler.schedule(routine.id, triggerAt)
            }
        }

        // Defensive recovery for enabled routines that lost their pending state.
        for (routine in routineDao.getAll()) {
            if (!routine.reminderEnabled || routine.channels == 0) continue
            if (routine.isReminderActive || routine.reminderAt != null) continue
            rescheduleNextLocked(routine, now)
        }
    }

    private suspend fun fireLocked(routineId: Long, now: Long) {
        val routine = routineDao.getById(routineId) ?: return
        if (!routine.reminderEnabled || routine.channels == 0) {
            scheduler.cancel(routineId)
            delivery.cancel(routineId)
            clearReminderStateLocked(routine)
            return
        }
        if (routine.isReminderActive) return
        val scheduled = routine.reminderAt ?: return
        if (RoutineReminderCalculator.isEarly(scheduled, now)) {
            scheduler.schedule(routineId, scheduled)
            return
        }
        val zone = ZoneId.systemDefault()
        val reminderDay = routine.reminderDay
            ?: Instant.ofEpochMilli(scheduled).atZone(zone).toLocalDate().toEpochDay()

        if (routineDao.getCheckin(routineId, reminderDay) != null) {
            // Already checked in for that day: no alert; move to the next scheduled day.
            rescheduleNextLocked(
                routine = routine.copy(reminderDay = reminderDay),
                now = now,
                afterEpochDayExclusive = reminderDay,
            )
            return
        }
        if (RoutineReminderCalculator.isMissedBeyondGrace(scheduled, now)) {
            rescheduleNextLocked(routine, now)
            return
        }

        val settings = settingsRepository.current()
        val quiet = QuietHours.resolve(
            QuietHoursMode.GLOBAL,
            settings.quietStartMinute,
            settings.quietEndMinute,
            settings,
        )
        if (quiet.enabled) {
            val quietEnd = QuietHours.nextQuietEnd(Instant.ofEpochMilli(now).atZone(zone), quiet.startMinute, quiet.endMinute)
            if (quietEnd != null) {
                val target = quietEnd.toInstant().toEpochMilli()
                if (target > now) {
                    val updated = routine.copy(
                        reminderAt = target,
                        reminderDay = reminderDay,
                        isReminderActive = false,
                    )
                    routineDao.update(updated)
                    scheduler.cancel(routineId)
                    scheduler.schedule(routineId, target)
                    return
                }
            }
        }

        val active = routine.copy(
            isReminderActive = true,
            reminderAt = null,
            reminderDay = reminderDay,
        )
        routineDao.update(active)
        val category = active.categoryId?.let { categoryDao.getById(it) }
        delivery.deliver(active, category, settings.ttsEnabled)
    }

    /**
     * Unchecking a day only affects reminder scheduling when its trigger is still ahead and is
     * earlier than the currently pending occurrence (for example undoing today's check-in);
     * unrelated historical edits never cancel an active alert or a snoozed reminder.
     */
    private suspend fun restoreEarlierReminderAfterUncheckLocked(
        routine: RoutineEntity,
        epochDay: Long,
        now: Long,
    ) {
        if (!routine.reminderEnabled || routine.channels == 0 || routine.isReminderActive) return
        val day = LocalDate.ofEpochDay(epochDay)
        if (!RhythmCalculator.isScheduled(routine.daysMask, day)) return
        val candidate = RoutineReminderCalculator.triggerForEpochDay(
            epochDay = epochDay,
            startMinute = routine.startMinute,
            leadMinutes = routine.reminderLeadMinutes,
            zone = ZoneId.systemDefault(),
        )
        if (candidate <= now) return
        val pendingAt = routine.reminderAt
        if (pendingAt != null && pendingAt <= candidate) return
        scheduler.cancel(routine.id)
        delivery.cancel(routine.id)
        routineDao.update(
            routine.copy(
                reminderAt = candidate,
                reminderDay = epochDay,
                isReminderActive = false,
                escalationLevel = 0,
            ),
        )
        scheduler.schedule(routine.id, candidate)
    }

    /** Cancels any current alert and schedules the next upcoming reminder (or clears state). */
    private suspend fun rescheduleNextLocked(
        routine: RoutineEntity,
        now: Long,
        afterEpochDayExclusive: Long? = null,
    ) {
        scheduler.cancel(routine.id)
        delivery.cancel(routine.id)
        val next = if (routine.reminderEnabled && routine.channels != 0) {
            RoutineReminderCalculator.nextAfter(
                daysMask = routine.daysMask,
                startMinute = routine.startMinute,
                leadMinutes = routine.reminderLeadMinutes,
                nowMillis = now,
                zone = ZoneId.systemDefault(),
                afterEpochDayExclusive = afterEpochDayExclusive,
            )
        } else {
            null
        }
        routineDao.update(
            routine.copy(
                isReminderActive = false,
                escalationLevel = 0,
                reminderAt = next?.triggerAt,
                reminderDay = next?.epochDay,
            ),
        )
        if (next != null) {
            scheduler.schedule(routine.id, next.triggerAt)
        }
    }

    private suspend fun clearReminderStateLocked(routine: RoutineEntity) {
        if (routine.reminderAt != null || routine.reminderDay != null ||
            routine.isReminderActive || routine.escalationLevel != 0
        ) {
            routineDao.update(
                routine.copy(
                    isReminderActive = false,
                    reminderAt = null,
                    reminderDay = null,
                    escalationLevel = 0,
                ),
            )
        }
    }
}
