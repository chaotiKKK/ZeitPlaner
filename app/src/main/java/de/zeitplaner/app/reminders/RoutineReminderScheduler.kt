package de.zeitplaner.app.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Schedules exact alarms for routine reminders with AlarmManager. When exact-alarm access is
 * missing, Android may delay the alarm; the periodic WorkManager watchdog still catches due
 * routine reminders.
 */
@Singleton
class RoutineReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val alarmManager: AlarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExactAlarms(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) alarmManager.canScheduleExactAlarms() else true

    fun schedule(routineId: Long, triggerAtMillis: Long) {
        val pendingIntent = firePendingIntent(routineId)
        val trigger = maxOf(triggerAtMillis, System.currentTimeMillis() + 500L)
        try {
            if (canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pendingIntent)
            }
        } catch (_: SecurityException) {
            try {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pendingIntent)
            } catch (_: Throwable) {
                // WorkManager watchdog handles due routine reminders as a fallback.
            }
        }
    }

    fun cancel(routineId: Long) {
        try {
            alarmManager.cancel(firePendingIntent(routineId))
        } catch (_: Throwable) {
            // ignore
        }
    }

    private fun firePendingIntent(routineId: Long): PendingIntent {
        val intent = Intent(context, RoutineReminderReceiver::class.java)
            .setAction(RoutineReminderReceiver.ACTION_FIRE)
            .putExtra(RoutineReminderReceiver.EXTRA_ROUTINE_ID, routineId)
        return PendingIntent.getBroadcast(
            context,
            requestCode(routineId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        private fun requestCode(routineId: Long): Int =
            (2_000_000L + (routineId % 1_000_000L)).toInt()
    }
}
