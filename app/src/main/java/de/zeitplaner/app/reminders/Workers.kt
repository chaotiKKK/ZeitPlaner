package de.zeitplaner.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import de.zeitplaner.app.data.healthconnect.HealthConnectAvailability
import de.zeitplaner.app.data.repository.DiabetesRepository
import de.zeitplaner.app.data.repository.DiabetesSettingsRepository
import de.zeitplaner.app.data.repository.HealthSyncFailure
import de.zeitplaner.app.data.repository.HealthSyncResult
import de.zeitplaner.app.data.repository.RoutineRepository
import de.zeitplaner.app.data.repository.TaskRepository
import java.util.concurrent.TimeUnit

/**
 * Restores alarms, active notifications and geofences after reboot, app update, time changes or
 * app start (for example after an Android backup restore or force-stop). Visible notifications
 * are not repeated.
 */
@HiltWorker
class RescheduleWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: TaskRepository,
    private val routineRepository: RoutineRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            val now = System.currentTimeMillis()
            repository.restoreAfterBoot(now)
            routineRepository.restoreAfterBoot(now)
            Result.success()
        } catch (_: Throwable) {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_NAME = "reschedule_reminders"

        fun enqueue(context: Context) {
            try {
                val request = OneTimeWorkRequestBuilder<RescheduleWorker>()
                    .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.REPLACE, request)
            } catch (_: Throwable) {
                // WorkManager not initialized yet; the app start watchdog/restore path covers this.
            }
        }
    }
}

/**
 * Periodic safety net (15 minutes, the WorkManager minimum) for missed or inexact alarms.
 * Exact timing comes from AlarmManager; this worker handles overdue pending reminders and re-arms
 * future pending alarms for tasks and routines.
 */
@HiltWorker
class ReminderWatchdogWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: TaskRepository,
    private val routineRepository: RoutineRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            val now = System.currentTimeMillis()
            repository.fireDueReminders(now)
            routineRepository.fireDueRoutineReminders(now)
            Result.success()
        } catch (_: Throwable) {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_NAME = "reminder_watchdog"

        fun enqueue(context: Context) {
            try {
                val request = PeriodicWorkRequestBuilder<ReminderWatchdogWorker>(15, TimeUnit.MINUTES)
                    .setBackoffCriteria(BackoffPolicy.LINEAR, 15, TimeUnit.MINUTES)
                    .build()
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    UNIQUE_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request,
                )
            } catch (_: Throwable) {
                // ignore
            }
        }
    }
}

/**
 * Periodic Health Connect sync (15 minutes, the WorkManager minimum) for threshold alarms.
 * Runs only when the user enabled automatic sync, granted Health Connect read access and,
 * when the installed Health Connect supports it, granted background read access.
 */
@HiltWorker
class DiabetesSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val diabetesRepository: DiabetesRepository,
    private val diabetesSettingsRepository: DiabetesSettingsRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            if (!diabetesSettingsRepository.currentSettings().autoSync) return Result.success()
            val status = diabetesRepository.healthConnectStatus()
            if (status.availability != HealthConnectAvailability.AVAILABLE || !status.readGranted) {
                return Result.success()
            }
            if (status.backgroundSupported && !status.backgroundGranted) {
                return Result.success()
            }
            return when (val result = diabetesRepository.syncHealthConnect()) {
                is HealthSyncResult.Success -> Result.success()
                is HealthSyncResult.Failure -> when (result.reason) {
                    HealthSyncFailure.ERROR -> Result.retry()
                    HealthSyncFailure.PERMISSION_REQUIRED,
                    HealthSyncFailure.UNAVAILABLE,
                    HealthSyncFailure.UPDATE_REQUIRED,
                    -> Result.success()
                }
            }
        } catch (_: Throwable) {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_NAME = "diabetes_health_connect_sync"

        fun enqueue(context: Context) {
            try {
                val request = PeriodicWorkRequestBuilder<DiabetesSyncWorker>(15, TimeUnit.MINUTES)
                    .setBackoffCriteria(BackoffPolicy.LINEAR, 15, TimeUnit.MINUTES)
                    .build()
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    UNIQUE_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request,
                )
            } catch (_: Throwable) {
                // WorkManager not initialized yet; the app start sync covers foreground use.
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (
            action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            RescheduleWorker.enqueue(context.applicationContext)
        }
    }
}
