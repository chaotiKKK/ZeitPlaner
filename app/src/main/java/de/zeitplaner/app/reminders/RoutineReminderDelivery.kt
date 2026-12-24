package de.zeitplaner.app.reminders

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import de.zeitplaner.app.R
import de.zeitplaner.app.data.local.CategoryEntity
import de.zeitplaner.app.data.local.RoutineEntity
import de.zeitplaner.app.domain.model.ReminderChannels
import de.zeitplaner.app.domain.reminder.EscalationPolicy
import de.zeitplaner.app.domain.reminder.EscalationProfile
import de.zeitplaner.app.domain.reminder.NotificationTier
import de.zeitplaner.app.ui.MainActivity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Delivers one routine reminder with the opt-in channels and escalation profile.
 * Notification channels are shared with task reminders ("reminders_default"/"reminders_high").
 */
@Singleton
class RoutineReminderDelivery @Inject constructor(
    @ApplicationContext private val context: Context,
    private val reminderDelivery: ReminderDelivery,
) {
    private val notificationManagerCompat = NotificationManagerCompat.from(context)

    fun isNotificationActive(routineId: Long): Boolean = try {
        notificationManagerCompat.activeNotifications.any { it.id == routineNotificationId(routineId) }
    } catch (_: Throwable) {
        false
    }

    fun profileFor(routine: RoutineEntity, ttsMasterEnabled: Boolean): EscalationProfile =
        EscalationPolicy.profile(
            level = routine.escalationLevel,
            maxLevel = routine.maxEscalation,
            channelsMask = ReminderChannels.normalizeRoutine(routine.channels),
            ttsMasterEnabled = ttsMasterEnabled,
            canUseFullScreenIntent = reminderDelivery.canUseFullScreenIntent(),
            canDrawOverlays = reminderDelivery.canDrawOverlays(),
        )

    fun deliver(routine: RoutineEntity, category: CategoryEntity?, ttsMasterEnabled: Boolean) {
        reminderDelivery.createChannels()
        val profile = profileFor(routine, ttsMasterEnabled)
        if (!profile.showNotification && profile.vibrationIntensity == 0 && !profile.speak && !profile.overlay) return

        if (profile.showNotification) {
            postNotification(routine, category, profile)
        }
        if (profile.vibrationIntensity > 0) {
            vibrate(profile.vibrationIntensity)
        }
        if (profile.speak) {
            ReminderTts.speak(context, ttsText(profile.level, routine.name))
        }
        if (profile.overlay) {
            startOverlay(routine, profile)
        }
    }

    fun cancel(routineId: Long) {
        try {
            notificationManagerCompat.cancel(routineNotificationId(routineId))
        } catch (_: SecurityException) {
            // Notification permission revoked; nothing to cancel.
        }
        cancelVibration()
        ReminderTts.stop()
        ReminderOverlayService.stopIfShowingRoutine(context, routineId)
    }

    private fun postNotification(routine: RoutineEntity, category: CategoryEntity?, profile: EscalationProfile) {
        val title = context.getString(titleRes(profile.level), routine.name)
        val categoryLabel = category?.let { "${it.icon} ${it.name}" }
            ?: context.getString(R.string.routine_notification_category)
        val maxLevel = routine.maxEscalation.coerceIn(0, 5)
        val text = context.getString(
            R.string.notification_body,
            categoryLabel,
            routine.durationMinutes,
            profile.level,
            maxLevel,
            profile.snoozeMinutes,
        )

        val doneIntent = Intent(context, RoutineReminderReceiver::class.java)
            .setAction(RoutineReminderReceiver.ACTION_DONE)
            .putExtra(RoutineReminderReceiver.EXTRA_ROUTINE_ID, routine.id)
        val snoozeIntent = Intent(context, RoutineReminderReceiver::class.java)
            .setAction(RoutineReminderReceiver.ACTION_SNOOZE)
            .putExtra(RoutineReminderReceiver.EXTRA_ROUTINE_ID, routine.id)
        val donePending = PendingIntent.getBroadcast(
            context,
            actionRequestCode(routine.id, 1),
            doneIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val snoozePending = PendingIntent.getBroadcast(
            context,
            actionRequestCode(routine.id, 2),
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val contentIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_ROUTINE
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_RHYTHM, true)
        }
        val contentPending = PendingIntent.getActivity(
            context,
            actionRequestCode(routine.id, 3),
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val channelId = if (profile.tier == NotificationTier.HIGH) {
            ReminderDelivery.CHANNEL_HIGH
        } else {
            ReminderDelivery.CHANNEL_DEFAULT
        }
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setColor(ContextCompat.getColor(context, R.color.teal_primary))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(
                if (profile.tier == NotificationTier.HIGH) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT,
            )
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(false)
            .setOngoing(profile.level >= 4)
            .setOnlyAlertOnce(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentPending)
            .addAction(0, context.getString(R.string.notification_action_done), donePending)
            .addAction(0, context.getString(R.string.notification_action_snooze, profile.snoozeMinutes), snoozePending)

        if (profile.fullScreen) {
            val fullScreenIntent = Intent(context, ReminderFullScreenActivity::class.java).apply {
                action = ACTION_ROUTINE_FULLSCREEN
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(ReminderFullScreenActivity.EXTRA_ROUTINE_ID, routine.id)
            }
            val fullScreenPending = PendingIntent.getActivity(
                context,
                actionRequestCode(routine.id, 4),
                fullScreenIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.setFullScreenIntent(fullScreenPending, true)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        try {
            notificationManagerCompat.notify(routineNotificationId(routine.id), builder.build())
        } catch (_: SecurityException) {
            // Permission revoked between check and notify.
        }
    }

    private fun startOverlay(routine: RoutineEntity, profile: EscalationProfile) {
        val intent = Intent(context, ReminderOverlayService::class.java).apply {
            action = ACTION_ROUTINE_OVERLAY
            putExtra(ReminderOverlayService.EXTRA_TARGET, ReminderOverlayService.TARGET_ROUTINE)
            putExtra(ReminderOverlayService.EXTRA_ROUTINE_ID, routine.id)
            putExtra(ReminderOverlayService.EXTRA_TASK_NAME, routine.name)
            putExtra(ReminderOverlayService.EXTRA_LEVEL, profile.level)
            putExtra(ReminderOverlayService.EXTRA_MAX_LEVEL, routine.maxEscalation.coerceIn(0, 5))
            putExtra(ReminderOverlayService.EXTRA_SNOOZE_MINUTES, profile.snoozeMinutes)
        }
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (_: Throwable) {
            // Background foreground-service start may be restricted by the OS; the notification remains.
        }
    }

    private fun vibrate(intensity: Int) {
        try {
            val vibrator = vibrator()
            if (!vibrator.hasVibrator()) return
            val pattern: LongArray
            var repeat = -1
            when {
                intensity <= 1 -> pattern = longArrayOf(0, 150)
                intensity == 2 -> pattern = longArrayOf(0, 250, 150, 250)
                intensity == 3 -> pattern = longArrayOf(0, 400, 150, 400)
                intensity == 4 -> pattern = longArrayOf(0, 500, 150, 500, 150, 500)
                else -> {
                    pattern = longArrayOf(0, 800, 150, 800, 150, 800, 150, 800)
                    repeat = 0
                }
            }
            val effect = VibrationEffect.createWaveform(pattern, repeat)
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect)
        } catch (_: Throwable) {
            // Device may not support vibration.
        }
    }

    private fun cancelVibration() {
        try {
            vibrator().cancel()
        } catch (_: Throwable) {
            // ignore
        }
    }

    private fun vibrator(): Vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(VibratorManager::class.java)
            manager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

    private fun ttsText(level: Int, routineName: String): String {
        val res = when (level) {
            0 -> R.string.tts_level_0
            1 -> R.string.tts_level_1
            2 -> R.string.tts_level_2
            3 -> R.string.routine_tts_level_3
            4 -> R.string.routine_tts_level_4
            else -> R.string.tts_level_5
        }
        return context.getString(res, routineName)
    }

    private fun titleRes(level: Int): Int = when (level) {
        0 -> R.string.notification_title_level_0
        1 -> R.string.notification_title_level_1
        2 -> R.string.notification_title_level_2
        3 -> R.string.notification_title_level_3
        4 -> R.string.notification_title_level_4
        else -> R.string.notification_title_level_5
    }

    companion object {
        const val ACTION_OPEN_ROUTINE = "de.zeitplaner.app.action.OPEN_ROUTINE"
        const val ACTION_ROUTINE_FULLSCREEN = "de.zeitplaner.app.action.ROUTINE_FULLSCREEN"
        const val ACTION_ROUTINE_OVERLAY = "de.zeitplaner.app.action.ROUTINE_OVERLAY"

        /** Separate notification ID range above task notifications (max 1,999,999,999). */
        fun routineNotificationId(routineId: Long): Int {
            val offset = (routineId % 1_000_000L).toInt().coerceAtLeast(1)
            return 2_000_000_000 + offset
        }

        private fun actionRequestCode(routineId: Long, slot: Int): Int =
            ((routineId % 1_000_000L) * 10L + slot).toInt()
    }
}
