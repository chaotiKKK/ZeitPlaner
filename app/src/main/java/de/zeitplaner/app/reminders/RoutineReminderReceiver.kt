package de.zeitplaner.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import de.zeitplaner.app.data.repository.RoutineRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class RoutineReminderReceiver : BroadcastReceiver() {
    @Inject
    lateinit var repository: RoutineRepository

    override fun onReceive(context: Context, intent: Intent) {
        val routineId = intent.getLongExtra(EXTRA_ROUTINE_ID, -1L)
        val action = intent.action
        if (routineId <= 0L || action == null) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val now = System.currentTimeMillis()
                when (action) {
                    ACTION_FIRE -> repository.fireRoutineReminder(routineId, now)
                    ACTION_DONE -> repository.completeRoutineReminder(routineId, now)
                    ACTION_SNOOZE -> repository.snoozeRoutineReminder(routineId, now)
                }
            } catch (_: Throwable) {
                // Do not crash the receiver; watchdog or the next alarm will recover.
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "de.zeitplaner.app.action.FIRE_ROUTINE_REMINDER"
        const val ACTION_DONE = "de.zeitplaner.app.action.DONE_ROUTINE_REMINDER"
        const val ACTION_SNOOZE = "de.zeitplaner.app.action.SNOOZE_ROUTINE_REMINDER"
        const val EXTRA_ROUTINE_ID = "routine_id"
    }
}
