package de.zeitplaner.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import de.zeitplaner.app.reminders.DiabetesAlarmNotifier
import de.zeitplaner.app.reminders.DiabetesSyncWorker
import de.zeitplaner.app.reminders.ReminderDelivery
import de.zeitplaner.app.reminders.ReminderWatchdogWorker
import de.zeitplaner.app.reminders.RescheduleWorker
import javax.inject.Inject

@HiltAndroidApp
class ZeitPlanerApp : Application(), Configuration.Provider {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var reminderDelivery: ReminderDelivery

    @Inject
    lateinit var diabetesAlarmNotifier: DiabetesAlarmNotifier

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        reminderDelivery.createChannels()
        diabetesAlarmNotifier.createChannels()
        ReminderWatchdogWorker.enqueue(this)
        RescheduleWorker.enqueue(this)
        DiabetesSyncWorker.enqueue(this)
    }
}
