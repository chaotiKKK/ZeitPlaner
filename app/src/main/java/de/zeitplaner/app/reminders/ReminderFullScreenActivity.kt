package de.zeitplaner.app.reminders

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import de.zeitplaner.app.data.local.CategoryEntity
import de.zeitplaner.app.data.local.RoutineEntity
import de.zeitplaner.app.data.local.TaskEntity
import de.zeitplaner.app.data.repository.RoutineRepository
import de.zeitplaner.app.data.repository.TaskRepository
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.reminder.EscalationPolicy
import de.zeitplaner.app.ui.MainActivity
import de.zeitplaner.app.ui.components.DarkOnPastel
import de.zeitplaner.app.ui.components.parseCategoryColor
import de.zeitplaner.app.ui.theme.TealDeep
import de.zeitplaner.app.ui.theme.TealPastel
import de.zeitplaner.app.ui.theme.ZeitPlanerTheme
import de.zeitplaner.app.ui.util.formatDuration
import de.zeitplaner.app.ui.util.label
import de.zeitplaner.app.ui.util.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Shown by the notification's full-screen intent from escalation level 3 upwards when the task or
 * routine opted into the full-screen channel and the system granted the permission.
 */
@AndroidEntryPoint
class ReminderFullScreenActivity : ComponentActivity() {

    @Inject
    lateinit var repository: TaskRepository

    @Inject
    lateinit var routineRepository: RoutineRepository

    private val currentTarget = MutableStateFlow<FullScreenTarget?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureWindow()
        val target = resolveTarget(intent)
        if (target == null) {
            finish()
            return
        }
        currentTarget.value = target
        setContent {
            ZeitPlanerTheme {
                val activeTarget by currentTarget.collectAsStateWithLifecycle()
                when (val current = activeTarget) {
                    is FullScreenTarget.TaskTarget -> FullScreenReminderHost(
                        taskIdFlow = remember(current.id) { MutableStateFlow(current.id) },
                        repository = repository,
                        onClose = { finish() },
                    )

                    is FullScreenTarget.RoutineTarget -> FullScreenRoutineHost(
                        routineIdFlow = remember(current.id) { MutableStateFlow(current.id) },
                        repository = routineRepository,
                        taskRepository = repository,
                        onClose = { finish() },
                    )

                    null -> Unit
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        resolveTarget(intent)?.let { currentTarget.value = it }
    }

    private fun resolveTarget(intent: Intent?): FullScreenTarget? {
        val routineId = intent?.getLongExtra(EXTRA_ROUTINE_ID, -1L) ?: -1L
        if (routineId > 0L) return FullScreenTarget.RoutineTarget(routineId)
        val taskId = intent?.getLongExtra(EXTRA_TASK_ID, -1L) ?: -1L
        return if (taskId > 0L) FullScreenTarget.TaskTarget(taskId) else null
    }

    private fun configureWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private sealed interface FullScreenTarget {
        data class TaskTarget(val id: Long) : FullScreenTarget
        data class RoutineTarget(val id: Long) : FullScreenTarget
    }

    companion object {
        const val EXTRA_TASK_ID = "fullscreen_task_id"
        const val EXTRA_ROUTINE_ID = "fullscreen_routine_id"
    }
}

@Composable
private fun FullScreenReminderHost(
    taskIdFlow: MutableStateFlow<Long>,
    repository: TaskRepository,
    onClose: () -> Unit,
) {
    val taskId by taskIdFlow.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var task by remember { mutableStateOf<TaskEntity?>(null) }
    var category by remember { mutableStateOf<CategoryEntity?>(null) }
    var loadedFor by remember { mutableStateOf(-1L) }

    LaunchedEffect(taskId) {
        loadedFor = -1L
        val loadedTask = repository.getTask(taskId)
        if (loadedTask == null || (loadedTask.isCompleted && loadedTask.recurrence == RecurrenceType.ONCE)) {
            onClose()
            return@LaunchedEffect
        }
        task = loadedTask
        category = repository.getCategories().firstOrNull { it.id == loadedTask.categoryId }
        loadedFor = taskId
    }

    val current = task
    if (current == null || loadedFor != taskId) {
        FullScreenLoading()
        return
    }

    val maxLevel = current.maxEscalation.coerceIn(0, 5)
    val level = EscalationPolicy.effectiveLevel(current.escalationLevel, maxLevel)
    val decision = EscalationPolicy.snooze(level, maxLevel)
    FullScreenReminderContent(
        category = category,
        title = current.name,
        description = current.description,
        infoLine = tr(
            "${formatDuration(current.estimatedMinutes)} Aufwand · Priorität ${current.priority.label()}",
            "${formatDuration(current.estimatedMinutes)} effort · priority ${current.priority.label()}",
        ),
        level = level,
        maxLevel = maxLevel,
        delayMinutes = decision.delayMinutes,
        escalationOffText = tr(
            "Eskalation ist für diese Aufgabe ausgeschaltet.",
            "Escalation is switched off for this task.",
        ),
        openLabel = tr("Aufgabe öffnen", "Open task"),
        onDone = {
            scope.launch {
                repository.completeOccurrence(taskId)
                onClose()
            }
        },
        onSnooze = {
            scope.launch {
                repository.snoozeTask(taskId)
                onClose()
            }
        },
        onOpen = {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_OPEN_TASK_ID, taskId)
            }
            runCatching { context.startActivity(intent) }
            onClose()
        },
    )
}

@Composable
private fun FullScreenRoutineHost(
    routineIdFlow: MutableStateFlow<Long>,
    repository: RoutineRepository,
    taskRepository: TaskRepository,
    onClose: () -> Unit,
) {
    val routineId by routineIdFlow.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var routine by remember { mutableStateOf<RoutineEntity?>(null) }
    var category by remember { mutableStateOf<CategoryEntity?>(null) }
    var loadedFor by remember { mutableStateOf(-1L) }

    LaunchedEffect(routineId) {
        loadedFor = -1L
        val loadedRoutine = repository.getRoutine(routineId)
        if (loadedRoutine == null || !loadedRoutine.reminderEnabled || loadedRoutine.channels == 0) {
            onClose()
            return@LaunchedEffect
        }
        routine = loadedRoutine
        category = taskRepository.getCategories().firstOrNull { it.id == loadedRoutine.categoryId }
        loadedFor = routineId
    }

    val current = routine
    if (current == null || loadedFor != routineId) {
        FullScreenLoading()
        return
    }

    val maxLevel = current.maxEscalation.coerceIn(0, 5)
    val level = EscalationPolicy.effectiveLevel(current.escalationLevel, maxLevel)
    val decision = EscalationPolicy.snooze(level, maxLevel)
    FullScreenReminderContent(
        category = category,
        title = current.name,
        description = current.notes,
        infoLine = tr(
            "Alltag · ${formatDuration(current.durationMinutes)} Dauer",
            "Routine · ${formatDuration(current.durationMinutes)} duration",
        ),
        level = level,
        maxLevel = maxLevel,
        delayMinutes = decision.delayMinutes,
        escalationOffText = tr(
            "Eskalation ist für diese Routine ausgeschaltet.",
            "Escalation is switched off for this routine.",
        ),
        openLabel = tr("Alltag öffnen", "Open routine"),
        onDone = {
            scope.launch {
                repository.completeRoutineReminder(routineId)
                onClose()
            }
        },
        onSnooze = {
            scope.launch {
                repository.snoozeRoutineReminder(routineId)
                onClose()
            }
        },
        onOpen = {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_OPEN_RHYTHM, true)
            }
            runCatching { context.startActivity(intent) }
            onClose()
        },
    )
}

@Composable
private fun FullScreenLoading() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TealDeep),
    )
}

@Composable
private fun FullScreenReminderContent(
    category: CategoryEntity?,
    title: String,
    description: String,
    infoLine: String,
    level: Int,
    maxLevel: Int,
    delayMinutes: Int,
    escalationOffText: String,
    openLabel: String,
    onDone: () -> Unit,
    onSnooze: () -> Unit,
    onOpen: () -> Unit,
) {
    val categoryColor = category?.let { parseCategoryColor(it.colorHex) } ?: TealPastel

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TealDeep)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = tr(
                    "ERINNERUNG · STUFE $level/$maxLevel",
                    "REMINDER · LEVEL $level/$maxLevel",
                ),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
                color = TealPastel,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            if (category != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = categoryColor,
                    contentColor = DarkOnPastel,
                ) {
                    Text(
                        text = "${category.icon} ${category.name}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            if (description.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.82f),
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = infoLine,
                style = MaterialTheme.typography.bodyMedium,
                color = TealPastel,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(26.dp))
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, TealPastel.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = tr(
                            "„Später“ erinnert in $delayMinutes Minuten erneut.",
                            "“Later” reminds you again in $delayMinutes minutes.",
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = when {
                            level < maxLevel -> tr(
                                "Jedes Aufschieben erhöht die Stufe – bis maximal $maxLevel/5.",
                                "Each snooze raises the level – up to a maximum of $maxLevel/5.",
                            )

                            maxLevel > 0 -> tr(
                                "Maximale Eskalationsstufe erreicht.",
                                "Maximum escalation level reached.",
                            )

                            else -> escalationOffText
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TealPastel,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onDone,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TealPastel,
                    contentColor = TealDeep,
                ),
            ) {
                Text(
                    text = tr("Erledigt", "Done"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onSnooze,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, TealPastel),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TealPastel),
            ) {
                Text(
                    text = tr(
                        "Später (${delayMinutes} Min)",
                        "Later (${delayMinutes} min)",
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onOpen) {
                Text(
                    text = openLabel,
                    color = TealPastel,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
