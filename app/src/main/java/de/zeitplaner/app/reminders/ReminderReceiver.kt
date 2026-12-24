package de.zeitplaner.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import de.zeitplaner.app.data.repository.TaskRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {
    @Inject
    lateinit var repository: TaskRepository

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
        val action = intent.action
        if (taskId <= 0L || action == null) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val now = System.currentTimeMillis()
                when (action) {
                    ACTION_FIRE -> repository.fireReminder(taskId, now)
                    ACTION_DONE -> repository.completeOccurrence(taskId, now)
                    ACTION_SNOOZE -> repository.snoozeTask(taskId, now)
                }
            } catch (_: Throwable) {
                // Do not crash the receiver; watchdog or the next alarm will recover.
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "de.zeitplaner.app.action.FIRE_REMINDER"
        const val ACTION_DONE = "de.zeitplaner.app.action.DONE_REMINDER"
        const val ACTION_SNOOZE = "de.zeitplaner.app.action.SNOOZE_REMINDER"
        const val EXTRA_TASK_ID = "task_id"
    }
}
