package de.zeitplaner.app.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import de.zeitplaner.app.R
import de.zeitplaner.app.data.local.CategoryEntity
import de.zeitplaner.app.data.local.TaskEntity
import de.zeitplaner.app.domain.reminder.EscalationPolicy
import de.zeitplaner.app.domain.reminder.EscalationProfile
import de.zeitplaner.app.domain.reminder.NotificationTier
import de.zeitplaner.app.ui.MainActivity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Delivers one reminder with the channels chosen by the user and the current escalation level.
 * Creates notification channels, posts the notification (with actions and optional full-screen
 * intent), vibrates, speaks via TTS and starts the optional overlay service.
 */
@Singleton
class ReminderDelivery @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val notificationManagerCompat = NotificationManagerCompat.from(context)

    fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val defaultChannel = NotificationChannel(
            CHANNEL_DEFAULT,
            context.getString(R.string.notification_channel_default_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notification_channel_default_desc)
            enableVibration(false)
            setShowBadge(true)
        }

        val highChannel = NotificationChannel(
            CHANNEL_HIGH,
            context.getString(R.string.notification_channel_high_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_high_desc)
            enableVibration(false)
            setShowBadge(true)
            val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            setSound(sound, attributes)
        }

        val serviceChannel = NotificationChannel(
            CHANNEL_SERVICE,
            context.getString(R.string.notification_channel_service_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notification_channel_service_desc)
            enableVibration(false)
            setSound(null, null)
            setShowBadge(false)
        }

        manager.createNotificationChannels(listOf(defaultChannel, highChannel, serviceChannel))
    }

    fun canUseFullScreenIntent(): Boolean {
        if (!notificationManagerCompat.areNotificationsEnabled()) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.canUseFullScreenIntent() ?: false
        } else {
            true
        }
    }

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun isNotificationActive(taskId: Long): Boolean = try {
        notificationManagerCompat.activeNotifications.any { it.id == notificationId(taskId) }
    } catch (_: Throwable) {
        false
    }

    fun profileFor(task: TaskEntity, ttsMasterEnabled: Boolean): EscalationProfile =
        EscalationPolicy.profile(
            level = task.escalationLevel,
            maxLevel = task.maxEscalation,
            channelsMask = task.channels,
            ttsMasterEnabled = ttsMasterEnabled,
            canUseFullScreenIntent = canUseFullScreenIntent(),
            canDrawOverlays = canDrawOverlays(),
        )

    fun deliver(task: TaskEntity, category: CategoryEntity?, ttsMasterEnabled: Boolean) {
        createChannels()
        val profile = profileFor(task, ttsMasterEnabled)
        if (!profile.showNotification && profile.vibrationIntensity == 0 && !profile.speak && !profile.overlay) return

        if (profile.showNotification) {
            postNotification(task, category, profile)
        }
        if (profile.vibrationIntensity > 0) {
            vibrate(profile.vibrationIntensity)
        }
        if (profile.speak) {
            ReminderTts.speak(context, ttsText(profile.level, task.name))
        }
        if (profile.overlay) {
            startOverlay(task, profile)
        }
    }

    fun cancel(taskId: Long) {
        try {
            notificationManagerCompat.cancel(notificationId(taskId))
        } catch (_: SecurityException) {
            // Notification permission revoked; nothing to cancel.
        }
        cancelVibration()
        ReminderTts.stop()
        ReminderOverlayService.stopIfShowing(context, taskId)
    }

    fun cancelVibration() {
        try {
            vibrator().cancel()
        } catch (_: Throwable) {
            // ignore
        }
    }

    private fun postNotification(task: TaskEntity, category: CategoryEntity?, profile: EscalationProfile) {
        val title = context.getString(titleRes(profile.level), task.name)
        val categoryLabel = category?.let { "${it.icon} ${it.name}" } ?: context.getString(R.string.app_name)
        val maxLevel = task.maxEscalation.coerceIn(0, 5)
        val text = context.getString(
            R.string.notification_body,
            categoryLabel,
            task.estimatedMinutes,
            profile.level,
            maxLevel,
            profile.snoozeMinutes,
        )

        val doneIntent = Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_DONE)
            .putExtra(ReminderReceiver.EXTRA_TASK_ID, task.id)
        val snoozeIntent = Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_SNOOZE)
            .putExtra(ReminderReceiver.EXTRA_TASK_ID, task.id)
        val donePending = PendingIntent.getBroadcast(
            context,
            actionRequestCode(task.id, 1),
            doneIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val snoozePending = PendingIntent.getBroadcast(
            context,
            actionRequestCode(task.id, 2),
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_TASK_ID, task.id)
        }
        val contentPending = PendingIntent.getActivity(
            context,
            actionRequestCode(task.id, 3),
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val channelId = if (profile.tier == NotificationTier.HIGH) CHANNEL_HIGH else CHANNEL_DEFAULT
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
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(ReminderFullScreenActivity.EXTRA_TASK_ID, task.id)
            }
            val fullScreenPending = PendingIntent.getActivity(
                context,
                actionRequestCode(task.id, 4),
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
            notificationManagerCompat.notify(notificationId(task.id), builder.build())
        } catch (_: SecurityException) {
            // Permission revoked between check and notify.
        }
    }

    private fun startOverlay(task: TaskEntity, profile: EscalationProfile) {
        val intent = Intent(context, ReminderOverlayService::class.java).apply {
            putExtra(ReminderOverlayService.EXTRA_TASK_ID, task.id)
            putExtra(ReminderOverlayService.EXTRA_TASK_NAME, task.name)
            putExtra(ReminderOverlayService.EXTRA_LEVEL, profile.level)
            putExtra(ReminderOverlayService.EXTRA_MAX_LEVEL, task.maxEscalation.coerceIn(0, 5))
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

    private fun vibrator(): Vibrator {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(VibratorManager::class.java)
            manager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    private fun ttsText(level: Int, taskName: String): String {
        val res = when (level) {
            0 -> R.string.tts_level_0
            1 -> R.string.tts_level_1
            2 -> R.string.tts_level_2
            3 -> R.string.tts_level_3
            4 -> R.string.tts_level_4
            else -> R.string.tts_level_5
        }
        return context.getString(res, taskName)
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
        const val CHANNEL_DEFAULT = "reminders_default"
        const val CHANNEL_HIGH = "reminders_high"
        const val CHANNEL_SERVICE = "reminders_service"

        fun notificationId(taskId: Long): Int {
            val id = (taskId % 2_000_000_000L).toInt()
            return if (id <= 0) 1 else id
        }

        private fun actionRequestCode(taskId: Long, slot: Int): Int =
            ((taskId % 1_000_000L) * 10L + slot).toInt()
    }
}
