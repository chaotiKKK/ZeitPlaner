package de.zeitplaner.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import de.zeitplaner.app.ui.behoerdenpost.BehoerdenpostScreen
import de.zeitplaner.app.ui.diabetes.DiabetesScreen
import de.zeitplaner.app.ui.documents.DocumentEditScreen
import de.zeitplaner.app.ui.documents.DocumentListScreen
import de.zeitplaner.app.ui.plan.PlanScreen
import de.zeitplaner.app.ui.planner.YearPlannerScreen
import de.zeitplaner.app.ui.rhythm.DailyRhythmScreen
import de.zeitplaner.app.ui.settings.SettingsScreen
import de.zeitplaner.app.ui.tasks.TaskEditScreen
import de.zeitplaner.app.ui.tasks.TaskListScreen
import de.zeitplaner.app.ui.util.tr

private const val ROUTE_PLANNER = "planner"
private const val ROUTE_TASKS = "tasks"
private const val ROUTE_RHYTHM = "alltag"
private const val ROUTE_PLAN = "plan"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_TASK_EDIT = "task_edit?taskId={taskId}&source={source}"
private const val ROUTE_DOCUMENTS = "documents?due={due}"
private const val ROUTE_DOCUMENT_EDIT = "document_edit?documentId={documentId}"
private const val ROUTE_BEHOERDENPOST = "behoerdenpost"

private fun documentsRoute(dueOnly: Boolean = false): String = "documents?due=${if (dueOnly) 1 else 0}"
private const val ROUTE_DIABETES = "diabetes"

private data class TopLevelDestination(
    val route: String,
    val labelDe: String,
    val labelEn: String,
    val icon: ImageVector,
)

private val TOP_LEVEL_DESTINATIONS = listOf(
    TopLevelDestination(ROUTE_PLANNER, "Planer", "Planner", Icons.Rounded.DateRange),
    TopLevelDestination(ROUTE_TASKS, "Aufgaben", "Tasks", Icons.AutoMirrored.Rounded.List),
    TopLevelDestination(ROUTE_RHYTHM, "Alltag", "Daily", Icons.Rounded.Refresh),
    TopLevelDestination(ROUTE_PLAN, "Planen", "Plan", Icons.Rounded.CheckCircle),
    TopLevelDestination(ROUTE_SETTINGS, "Einstellungen", "Settings", Icons.Rounded.Settings),
)

private val TOP_LEVEL_ROUTES = TOP_LEVEL_DESTINATIONS.map { it.route }.toSet()

@Composable
fun App(
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute == null || currentRoute in TOP_LEVEL_ROUTES || currentRoute == ROUTE_DOCUMENTS
    val pendingOpenTaskId by appViewModel.pendingOpenTaskId.collectAsStateWithLifecycle()
    val pendingOpenDiabetes by appViewModel.pendingOpenDiabetes.collectAsStateWithLifecycle()
    val pendingOpenRhythm by appViewModel.pendingOpenRhythm.collectAsStateWithLifecycle()

    // Foreground Health Connect sync on every app resume (any tab).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) appViewModel.onAppForeground()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Ask for notification permission once on Android 13+ so reminders can be delivered.
    val context = LocalContext.current
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }
    LaunchedEffect(Unit) {
        appViewModel.onAppForeground()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Notification taps and full-screen reminder "Open task" navigate to the editor.
    LaunchedEffect(pendingOpenTaskId) {
        val taskId = pendingOpenTaskId
        if (taskId != null && taskId > 0L) {
            appViewModel.consumeOpenTask()
            navController.navigate("task_edit?taskId=$taskId&source=notification") {
                launchSingleTop = true
            }
        }
    }

    // Tapping a glucose alarm notification opens the diabetes screen.
    LaunchedEffect(pendingOpenDiabetes) {
        if (pendingOpenDiabetes) {
            appViewModel.consumeOpenDiabetes()
            navController.navigate(ROUTE_DIABETES) { launchSingleTop = true }
        }
    }

    // Tapping a routine reminder opens the Alltag screen.
    LaunchedEffect(pendingOpenRhythm) {
        if (pendingOpenRhythm) {
            appViewModel.consumeOpenRhythm()
            navController.navigate(ROUTE_RHYTHM) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                ) {
                    TOP_LEVEL_DESTINATIONS.forEach { destination ->
                        val selected = currentRoute == destination.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateToTab(navController, destination.route) },
                            icon = { Icon(destination.icon, contentDescription = null) },
                            label = {
                                Text(
                                    text = tr(destination.labelDe, destination.labelEn),
                                    maxLines = 1,
                                    fontSize = 10.sp,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = ROUTE_PLANNER,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(ROUTE_PLANNER) {
                YearPlannerScreen(
                    onOpenPlanTab = { navigateToTab(navController, ROUTE_PLAN) },
                    onOpenTasksTab = { navigateToTab(navController, ROUTE_TASKS) },
                    onOpenRhythmTab = { navigateToTab(navController, ROUTE_RHYTHM) },
                    onOpenDocumentsTab = { dueOnly ->
                        navController.navigate(documentsRoute(dueOnly)) { launchSingleTop = true }
                    },
                    onOpenTask = { taskId ->
                        navController.navigate("task_edit?taskId=$taskId&source=planner") {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(ROUTE_TASKS) {
                TaskListScreen(
                    onAddTask = {
                        navController.navigate("task_edit?taskId=-1&source=add")
                    },
                    onEditTask = { taskId ->
                        navController.navigate("task_edit?taskId=$taskId&source=list")
                    },
                    onVoiceEditor = {
                        navController.navigate("task_edit?taskId=-1&source=voice")
                    },
                    onOpenDocuments = {
                        navController.navigate(documentsRoute()) { launchSingleTop = true }
                    },
                )
            }
            composable(ROUTE_RHYTHM) {
                DailyRhythmScreen(
                    onOpenDiabetes = {
                        navController.navigate(ROUTE_DIABETES) { launchSingleTop = true }
                    },
                )
            }
            composable(ROUTE_DIABETES) {
                DiabetesScreen(
                    onBack = {
                        if (!navController.popBackStack()) {
                            navigateToTab(navController, ROUTE_RHYTHM)
                        }
                    },
                )
            }
            composable(ROUTE_PLAN) {
                PlanScreen(
                    onOpenPlanner = { navigateToTab(navController, ROUTE_PLANNER) },
                )
            }
            composable(ROUTE_SETTINGS) {
                SettingsScreen()
            }
            composable(
                route = ROUTE_TASK_EDIT,
                arguments = listOf(
                    navArgument("taskId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                    navArgument("source") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) {
                TaskEditScreen(
                    onDone = {
                        if (!navController.popBackStack()) {
                            navigateToTab(navController, ROUTE_TASKS)
                        }
                    },
                )
            }
            composable(
                route = ROUTE_DOCUMENTS,
                arguments = listOf(
                    navArgument("due") {
                        type = NavType.IntType
                        defaultValue = 0
                    },
                ),
            ) {
                DocumentListScreen(
                    onOpenDocument = { documentId ->
                        navController.navigate("document_edit?documentId=$documentId")
                    },
                    onBack = {
                        if (!navController.popBackStack()) {
                            navigateToTab(navController, ROUTE_TASKS)
                        }
                    },
                    onOpenBehoerdenpost = {
                        navController.navigate(ROUTE_BEHOERDENPOST) { launchSingleTop = true }
                    },
                )
            }
            composable(route = ROUTE_BEHOERDENPOST) {
                BehoerdenpostScreen(
                    onBack = {
                        if (!navController.popBackStack()) {
                            navigateToTab(navController, ROUTE_TASKS)
                        }
                    },
                )
            }
            composable(
                route = ROUTE_DOCUMENT_EDIT,
                arguments = listOf(
                    navArgument("documentId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                ),
            ) {
                DocumentEditScreen(
                    onDone = {
                        if (!navController.popBackStack()) {
                            navController.navigate(documentsRoute()) { launchSingleTop = true }
                        }
                    },
                )
            }
        }
    }
}

private fun navigateToTab(navController: NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
