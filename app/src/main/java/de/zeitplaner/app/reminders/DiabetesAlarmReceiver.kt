package de.zeitplaner.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import de.zeitplaner.app.data.repository.DiabetesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Handles the "Acknowledge" action of a glucose alarm notification. */
@AndroidEntryPoint
class DiabetesAlarmReceiver : BroadcastReceiver() {
    @Inject
    lateinit var repository: DiabetesRepository

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_ACK) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                repository.acknowledgeAlarm(System.currentTimeMillis())
            } catch (_: Throwable) {
                // Do not crash the receiver; the notification can still be dismissed manually.
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_ACK = "de.zeitplaner.app.action.ACK_GLUCOSE_ALARM"
    }
}
