package de.zeitplaner.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.GeofencingEvent
import dagger.hilt.android.AndroidEntryPoint
import de.zeitplaner.app.data.repository.TaskRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class GeofenceReceiver : BroadcastReceiver() {
    @Inject
    lateinit var repository: TaskRepository

    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) return
        val taskIds = event.triggeringGeofences
            .orEmpty()
            .mapNotNull { GeofenceManager.parseTaskId(it.requestId) }
            .distinct()
        if (taskIds.isEmpty()) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val now = System.currentTimeMillis()
                for (taskId in taskIds) {
                    repository.handleGeofenceTrigger(taskId, now)
                }
            } catch (_: Throwable) {
                // ignore
            } finally {
                pendingResult.finish()
            }
        }
    }
}
