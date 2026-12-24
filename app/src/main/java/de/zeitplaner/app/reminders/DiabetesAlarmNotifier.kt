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
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import de.zeitplaner.app.R
import de.zeitplaner.app.data.local.GlucoseReadingEntity
import de.zeitplaner.app.domain.diabetes.DiabetesSettings
import de.zeitplaner.app.domain.diabetes.GlucoseCalculator
import de.zeitplaner.app.domain.diabetes.GlucoseSource
import de.zeitplaner.app.domain.diabetes.GlucoseStatus
import de.zeitplaner.app.domain.diabetes.GlucoseUnit
import de.zeitplaner.app.ui.MainActivity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Posts high-priority glucose threshold alarms with an "Acknowledge" action.
 * Alerts depend on synced data and are explicitly not a certified CGM alarm system.
 */
@Singleton
class DiabetesAlarmNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val notificationManagerCompat = NotificationManagerCompat.from(context)

    fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val channel = NotificationChannel(
            CHANNEL_GLUCOSE,
            context.getString(R.string.notification_channel_glucose_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_glucose_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 500, 250, 500, 250, 800)
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), attributes)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun notifyGlucoseAlarm(
        reading: GlucoseReadingEntity,
        level: GlucoseStatus,
        settings: DiabetesSettings,
    ) {
        if (!level.isAbnormal) return
        createChannels()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        if (!notificationManagerCompat.areNotificationsEnabled()) return

        val english = Locale.getDefault().language == "en"
        val title = when (level) {
            GlucoseStatus.URGENT_LOW -> if (english) "Glucose critically low" else "Glukose kritisch niedrig"
            GlucoseStatus.LOW -> if (english) "Glucose low" else "Glukose niedrig"
            GlucoseStatus.HIGH -> if (english) "Glucose high" else "Glukose hoch"
            GlucoseStatus.URGENT_HIGH -> if (english) "Glucose critically high" else "Glukose kritisch hoch"
            GlucoseStatus.IN_RANGE -> return
        }
        val valueText = GlucoseCalculator.format(reading.valueMgDl, GlucoseUnit.MG_DL) +
            " (" + GlucoseCalculator.format(reading.valueMgDl, GlucoseUnit.MMOL_L) + ")"
        val time = Instant.ofEpochMilli(reading.timestamp).atZone(ZoneId.systemDefault())
        val date = time.toLocalDate()
        val timeText = if (date == LocalDate.now()) {
            time.format(DateTimeFormatter.ofPattern("HH:mm", Locale.GERMANY))
        } else {
            time.format(DateTimeFormatter.ofPattern("dd.MM., HH:mm", Locale.GERMANY))
        }
        val sourceText = when (reading.source) {
            GlucoseSource.HEALTH_CONNECT -> if (english) "Health Connect" else "Health Connect"
            GlucoseSource.MANUAL -> if (english) "manual entry" else "manuelle Eingabe"
            GlucoseSource.CSV -> "CSV"
        }
        val body = if (english) {
            "$valueText · measured at $timeText · $sourceText\n" +
                "This alert depends on synced data and does not replace a certified CGM alarm system or medical advice."
        } else {
            "$valueText · gemessen um $timeText · $sourceText\n" +
                "Dieser Alarm hängt von synchronisierten Daten ab und ersetzt kein zugelassenes CGM-Alarmsystem und keine ärztliche Beratung."
        }

        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_DIABETES, true)
        }
        val contentPending = PendingIntent.getActivity(
            context,
            REQUEST_CONTENT,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val ackIntent = Intent(context, DiabetesAlarmReceiver::class.java).setAction(DiabetesAlarmReceiver.ACTION_ACK)
        val ackPending = PendingIntent.getBroadcast(
            context,
            REQUEST_ACK,
            ackIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_GLUCOSE)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setColor(ContextCompat.getColor(context, R.color.teal_primary))
            .setContentTitle(title)
            .setContentText(body.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(false)
            .setOnlyAlertOnce(false)
            .setWhen(reading.timestamp)
            .setContentIntent(contentPending)
            .addAction(0, if (english) "Acknowledge" else "Bestätigen", ackPending)

        try {
            notificationManagerCompat.notify(NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
            // Notification permission was revoked between check and notify.
        }
    }

    fun cancel() {
        try {
            notificationManagerCompat.cancel(NOTIFICATION_ID)
        } catch (_: SecurityException) {
            // Nothing to cancel without notification permission.
        }
    }

    companion object {
        const val CHANNEL_GLUCOSE = "glucose_alarms"
        const val NOTIFICATION_ID = 2_100_000_001
        private const val REQUEST_CONTENT = 8_101
        private const val REQUEST_ACK = 8_102
    }
}
