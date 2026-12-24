package de.zeitplaner.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import de.zeitplaner.app.core.AppCoordinator
import de.zeitplaner.app.ui.theme.ZeitPlanerTheme
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var appCoordinator: AppCoordinator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            ZeitPlanerTheme {
                App()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val taskId = intent?.getLongExtra(EXTRA_OPEN_TASK_ID, -1L) ?: -1L
        if (taskId > 0L) {
            appCoordinator.openTaskFromIntent(taskId)
        }
        if (intent?.getBooleanExtra(EXTRA_OPEN_RHYTHM, false) == true) {
            appCoordinator.openRhythmFromIntent()
        }
        if (intent?.getBooleanExtra(EXTRA_OPEN_DIABETES, false) == true) {
            appCoordinator.openDiabetesFromIntent()
        }
    }

    companion object {
        const val EXTRA_OPEN_TASK_ID = "open_task_id"
        const val EXTRA_OPEN_DIABETES = "open_diabetes"
        const val EXTRA_OPEN_RHYTHM = "open_rhythm"
    }
}
