@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package de.zeitplaner.app.ui.diabetes

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import de.zeitplaner.app.data.healthconnect.HealthConnectAvailability
import de.zeitplaner.app.data.healthconnect.HealthConnectStatus
import de.zeitplaner.app.data.local.GlucoseReadingEntity
import de.zeitplaner.app.data.repository.HealthSyncFailure
import de.zeitplaner.app.data.repository.HealthSyncResult
import de.zeitplaner.app.domain.diabetes.DiabetesSettings
import de.zeitplaner.app.domain.diabetes.GlucoseCalculator
import de.zeitplaner.app.domain.diabetes.GlucosePoint
import de.zeitplaner.app.domain.diabetes.HealthConnectSyncPolicy
import de.zeitplaner.app.ui.components.InfoBanner
import de.zeitplaner.app.ui.components.MetaChip
import de.zeitplaner.app.ui.components.ScreenHeader
import de.zeitplaner.app.ui.components.SectionCard
import de.zeitplaner.app.ui.theme.TrafficGreenAccent
import de.zeitplaner.app.ui.theme.TrafficGreenContainer
import de.zeitplaner.app.ui.theme.TrafficGreenContent
import de.zeitplaner.app.ui.theme.TrafficRedAccent
import de.zeitplaner.app.ui.theme.TrafficRedContainer
import de.zeitplaner.app.ui.theme.TrafficRedContent
import de.zeitplaner.app.ui.theme.TrafficYellowAccent
import de.zeitplaner.app.ui.theme.TrafficYellowContainer
import de.zeitplaner.app.ui.theme.TrafficYellowContent
import de.zeitplaner.app.ui.util.diabetesSettingsErrorText
import de.zeitplaner.app.ui.util.formatDateTime
import de.zeitplaner.app.ui.util.glucoseStatusLabel
import de.zeitplaner.app.ui.util.isEnglishUi
import de.zeitplaner.app.ui.util.label
import de.zeitplaner.app.ui.util.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

private const val DAY_MS = 24L * 60L * 60L * 1000L
private const val HEALTH_CONNECT_PACKAGE = "com.google.android.apps.healthdata"

@Composable
fun DiabetesScreen(
    onBack: () -> Unit,
    viewModel: DiabetesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val english = isEnglishUi()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSettings by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<GlucoseReadingEntity?>(null) }
    var showDeleteAll by remember { mutableStateOf(false) }

    fun msg(de: String, en: String): String = if (english) en else de

    fun syncMessage(result: HealthSyncResult): String = when (result) {
        is HealthSyncResult.Success -> when {
            result.imported > 0 -> msg("${result.imported} neue Werte übernommen.", "${result.imported} new readings imported.")
            result.fetched > 0 -> msg("Keine neuen Werte (${result.fetched} bereits vorhanden).", "No new readings (${result.fetched} already present).")
            else -> msg("Keine neuen Werte in Health Connect gefunden.", "No new readings found in Health Connect.")
        }

        is HealthSyncResult.Failure -> when (result.reason) {
            HealthSyncFailure.UNAVAILABLE -> msg("Health Connect ist auf diesem Gerät nicht verfügbar.", "Health Connect is not available on this device.")
            HealthSyncFailure.UPDATE_REQUIRED -> msg("Health Connect muss aktualisiert werden.", "Health Connect needs an update.")
            HealthSyncFailure.PERMISSION_REQUIRED -> msg("Berechtigung zum Lesen von Blutzuckerwerten fehlt.", "Permission to read blood glucose is missing.")
            HealthSyncFailure.ERROR -> msg("Synchronisierung fehlgeschlagen. Bitte später erneut versuchen.", "Sync failed. Please try again later.")
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.onScreenResumed()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.onScreenResumed()
        }
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Poll silently while the screen is visible so fresh sensor values appear without a tap.
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(HealthConnectSyncPolicy.SCREEN_POLL_INTERVAL_MS)
                viewModel.onScreenTick()
            }
        }
    }

    // Health Connect permissions (read glucose, optionally background reads).
    val healthPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        viewModel.refreshSystemStatus()
        scope.launch {
            if (granted.isNotEmpty()) {
                val result = viewModel.syncNow()
                snackbarHostState.showSnackbar(syncMessage(result))
            } else {
                snackbarHostState.showSnackbar(
                    msg(
                        "Kein Zugriff erteilt. Du kannst die Berechtigung jederzeit in Health Connect ändern.",
                        "Access not granted. You can change the permission in Health Connect at any time.",
                    ),
                )
            }
        }
    }
    val backgroundPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        viewModel.refreshSystemStatus()
        val grantedBackground = viewModel.backgroundPermission in granted
        scope.launch {
            snackbarHostState.showSnackbar(
                if (grantedBackground) {
                    msg(
                        "Hintergrundzugriff erlaubt. ZeitPlaner prüft etwa alle 15 Minuten, solange das System die Aufgabe ausführt.",
                        "Background access granted. ZeitPlaner checks about every 15 minutes while the system runs the job.",
                    )
                } else {
                    msg(
                        "Hintergrundzugriff nicht erteilt. Automatische Abgleiche laufen dann nur, solange ZeitPlaner geöffnet ist.",
                        "Background access not granted. Automatic syncs then only run while ZeitPlaner is open.",
                    )
                },
            )
        }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshSystemStatus()
        scope.launch {
            snackbarHostState.showSnackbar(
                if (granted) {
                    msg("Benachrichtigungen erlaubt.", "Notifications allowed.")
                } else {
                    msg(
                        "Benachrichtigungen nicht erlaubt. Glukose-Alarme können nicht angezeigt werden.",
                        "Notifications not allowed. Glucose alarms cannot be shown.",
                    )
                },
            )
        }
    }
    val openNotificationSettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        if (runCatching { context.startActivity(intent) }.isFailure) {
            Toast.makeText(
                context,
                msg("Einstellungen konnten nicht geöffnet werden.", "Settings could not be opened."),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    val requestNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openNotificationSettings()
        }
    }
    val openPlayStore: () -> Unit = {
        val market = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=$HEALTH_CONNECT_PACKAGE"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(market) }.isFailure) {
            val web = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$HEALTH_CONNECT_PACKAGE"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(web) }.isFailure) {
                Toast.makeText(
                    context,
                    msg("Store konnte nicht geöffnet werden.", "Store could not be opened."),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val summary = viewModel.importCsv(uri)
                val message = if (summary.imported == 0 && summary.errors.isNotEmpty()) {
                    msg("Keine Werte importiert: ${summary.errors.first()}", "No readings imported: ${summary.errors.first()}")
                } else {
                    val base = msg(
                        "Importiert: ${summary.imported} · Duplikate: ${summary.duplicates} · Übersprungen: ${summary.skipped}",
                        "Imported: ${summary.imported} · duplicates: ${summary.duplicates} · skipped: ${summary.skipped}",
                    )
                    val hint = summary.errors.firstOrNull()
                    if (hint != null) "$base\n$hint" else base
                }
                snackbarHostState.showSnackbar(message)
            }
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val count = viewModel.exportCsv(uri)
                snackbarHostState.showSnackbar(
                    if (count >= 0) {
                        msg("CSV exportiert ($count Werte).", "CSV exported ($count readings).")
                    } else {
                        msg("CSV-Export fehlgeschlagen.", "CSV export failed.")
                    },
                )
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            item {
                ScreenHeader(
                    title = tr("Diabetes", "Diabetes"),
                    subtitle = tr(
                        "Glukosewerte & Alarme – lokal auf dem Gerät",
                        "Glucose readings & alarms – local on device",
                    ),
                    leading = {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = tr("Zurück", "Back"),
                            )
                        }
                    },
                    trailing = {
                        IconButton(onClick = { showSettings = true }) {
                            Icon(
                                Icons.Rounded.Tune,
                                contentDescription = tr("Diabetes-Einstellungen", "Diabetes settings"),
                            )
                        }
                    },
                )
            }

            if (state.settings.alarmsEnabled && state.healthConnectChecked && !state.notificationsGranted) {
                item {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        InfoBanner(
                            text = tr(
                                "Alarme sind aktiv, aber Benachrichtigungen sind nicht erlaubt. Glukose-Alarme können so nicht angezeigt werden.",
                                "Alarms are on, but notifications are not allowed. Glucose alarms cannot be shown this way.",
                            ),
                            icon = Icons.Rounded.WarningAmber,
                            containerColor = TrafficRedContainer,
                            contentColor = TrafficRedContent,
                        )
                        OutlinedButton(
                            onClick = requestNotifications,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(tr("Benachrichtigungen erlauben", "Allow notifications"))
                        }
                        TextButton(
                            onClick = openNotificationSettings,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(tr("App-Einstellungen öffnen", "Open app settings"))
                        }
                    }
                }
            }

            item {
                InfoBanner(
                    text = tr(
                        "Kein Medizinprodukt: ZeitPlaner ersetzt weder ein zugelassenes CGM-/Sensor-Alarmsystem noch ärztliche Beratung. " +
                            "Alarme hängen von verfügbaren, synchronisierten Daten ab und können verspätet oder gar nicht ausgelöst werden. " +
                            "Bei Beschwerden oder Verdacht auf Unter-/Überzuckerung ärztliche Hilfe suchen; im Notfall 112.",
                        "Not a medical device: ZeitPlaner does not replace a certified CGM/sensor alarm system or medical advice. " +
                            "Alarms depend on available, synced data and may be delayed or fail to fire. " +
                            "If you feel unwell or suspect low/high glucose, seek medical help; in an emergency call your local emergency number (112 in Europe).",
                    ),
                    icon = Icons.Rounded.WarningAmber,
                    containerColor = TrafficYellowContainer,
                    contentColor = TrafficYellowContent,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                )
            }

            item {
                LatestReadingCard(
                    state = state,
                    english = english,
                    onAdd = { showAddDialog = true },
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                )
            }

            item {
                ChartCard(
                    state = state,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                )
            }

            item {
                StatsCard(
                    state = state,
                    english = english,
                    onSelectPeriod = viewModel::setStatsPeriod,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                )
            }

            item {
                HealthConnectCard(
                    status = state.healthConnect,
                    checked = state.healthConnectChecked,
                    isSyncing = state.isSyncing,
                    lastSyncAt = state.lastSyncAt,
                    onConnect = { healthPermissionLauncher.launch(setOf(viewModel.readPermission)) },
                    onSync = {
                        scope.launch {
                            val result = viewModel.syncNow()
                            snackbarHostState.showSnackbar(syncMessage(result))
                        }
                    },
                    onChangePermissions = { healthPermissionLauncher.launch(setOf(viewModel.readPermission)) },
                    onGrantBackground = { backgroundPermissionLauncher.launch(setOf(viewModel.backgroundPermission)) },
                    onOpenStore = openPlayStore,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                )
            }

            item {
                CsvCard(
                    isBusy = state.isBusy,
                    readingsCount = state.readings.size,
                    onImport = {
                        importLauncher.launch(
                            arrayOf(
                                "text/*",
                                "application/csv",
                                "application/vnd.ms-excel",
                                "application/octet-stream",
                            ),
                        )
                    },
                    onExport = {
                        exportLauncher.launch("zeitplaner-glukose-${LocalDate.now()}.csv")
                    },
                    onDeleteAll = { showDeleteAll = true },
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                )
            }

            item {
                ReadingsCard(
                    readings = state.readings,
                    settings = state.settings,
                    english = english,
                    onDelete = { reading -> deleteCandidate = reading },
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                )
            }

            item {
                Text(
                    text = tr(
                        "Alle Glukosewerte, Einstellungen und Alarme bleiben lokal auf diesem Gerät. Health Connect wird nur gelesen, nie beschrieben. " +
                            "ZeitPlaner hat keine Internet-Berechtigung und keine Cloud-Anbindung.",
                        "All glucose readings, settings and alarms stay local on this device. Health Connect is only read, never written. " +
                            "ZeitPlaner has no internet permission and no cloud connection.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }

    if (showAddDialog) {
        AddReadingDialog(
            unit = state.settings.unit,
            english = english,
            onDismiss = { showAddDialog = false },
            onSave = { input, note ->
                showAddDialog = false
                scope.launch {
                    val outcome = viewModel.addManualReading(input, note)
                    val message = when (outcome) {
                        ManualReadingOutcome.Added -> msg("Wert gespeichert.", "Reading saved.")
                        ManualReadingOutcome.Invalid -> msg(
                            "Ungültiger Wert – bitte Eingabe und Einheit prüfen.",
                            "Invalid value – please check input and unit.",
                        )
                        ManualReadingOutcome.Failed -> msg(
                            "Wert konnte nicht gespeichert werden.",
                            "Reading could not be saved.",
                        )
                    }
                    snackbarHostState.showSnackbar(message)
                }
            },
        )
    }

    if (showSettings) {
        DiabetesSettingsDialog(
            initial = state.settings,
            english = english,
            onDismiss = { showSettings = false },
            onSave = { updated ->
                showSettings = false
                scope.launch {
                    val error = viewModel.saveSettings(updated)
                    snackbarHostState.showSnackbar(
                        if (error == null) {
                            msg("Einstellungen gespeichert.", "Settings saved.")
                        } else {
                            diabetesSettingsErrorText(error, english)
                        },
                    )
                }
            },
        )
    }

    val pendingDelete = deleteCandidate
    if (pendingDelete != null) {
        val readingText = GlucoseCalculator.format(pendingDelete.valueMgDl, state.settings.unit)
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(tr("Wert löschen?", "Delete reading?")) },
            text = {
                Text(
                    tr(
                        "Der Wert $readingText vom ${formatDateTime(pendingDelete.timestamp)} wird nur aus ZeitPlaner gelöscht. " +
                            "Health-Connect-Daten und CSV-Dateien bleiben unverändert.",
                        "The reading $readingText from ${formatDateTime(pendingDelete.timestamp)} is only deleted from ZeitPlaner. " +
                            "Health Connect data and CSV files stay unchanged.",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = pendingDelete.id
                        deleteCandidate = null
                        scope.launch {
                            viewModel.deleteReading(id)
                            snackbarHostState.showSnackbar(msg("Wert gelöscht.", "Reading deleted."))
                        }
                    },
                ) {
                    Text(tr("Löschen", "Delete"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text(tr("Abbrechen", "Cancel")) }
            },
        )
    }

    if (showDeleteAll) {
        AlertDialog(
            onDismissRequest = { showDeleteAll = false },
            title = { Text(tr("Alle lokalen Werte löschen?", "Delete all local readings?")) },
            text = {
                Text(
                    tr(
                        "Alle in ZeitPlaner gespeicherten Glukosewerte werden gelöscht. Health-Connect-Daten bleiben unberührt; " +
                            "neue oder kürzlich synchronisierte Werte können bei einem späteren Abgleich wieder erscheinen.",
                        "All glucose readings stored in ZeitPlaner will be deleted. Health Connect data stays untouched; " +
                            "new or recently synced readings may appear again on a later sync.",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteAll = false
                        scope.launch {
                            viewModel.deleteAllReadings()
                            snackbarHostState.showSnackbar(msg("Alle lokalen Werte gelöscht.", "All local readings deleted."))
                        }
                    },
                ) {
                    Text(tr("Alle löschen", "Delete all"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAll = false }) { Text(tr("Abbrechen", "Cancel")) }
            },
        )
    }
}

@Composable
private fun LatestReadingCard(
    state: DiabetesUiState,
    english: Boolean,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latest = state.latest
    val status = state.latestStatus
    val settings = state.settings
    val ageText = if (latest != null) {
        val ageMinutes = GlucoseCalculator.ageMinutes(latest.timestamp, System.currentTimeMillis())
        if (ageMinutes < 1L) tr("gerade eben", "just now") else tr("vor $ageMinutes Min.", "$ageMinutes min ago")
    } else {
        ""
    }
    SectionCard(
        title = tr("Aktueller Wert", "Latest reading"),
        subtitle = when {
            latest == null -> null
            state.latestFresh -> tr("Frisch – für Alarme verwendbar", "Fresh – usable for alarms")
            else -> tr(
                "Älter als 30 Minuten – löst keine neuen Alarme aus",
                "Older than 30 minutes – does not trigger new alarms",
            )
        },
        modifier = modifier,
    ) {
        if (latest == null || status == null) {
            Text(
                text = tr(
                    "Noch keine Glukosewerte gespeichert. Trage einen Wert manuell ein, verbinde Health Connect oder importiere eine CSV-Datei.",
                    "No glucose readings stored yet. Add a reading manually, connect Health Connect or import a CSV file.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(tr("Wert eintragen", "Add reading"))
            }
            return@SectionCard
        }

        val statusLabel = glucoseStatusLabel(status, english)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = glucoseStatusContainer(status),
            contentColor = glucoseStatusContent(status),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = GlucoseCalculator.format(latest.valueMgDl, settings.unit, withUnit = false),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = settings.unit.symbol,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = if (status.isUrgent) "!!!" else if (status.isAbnormal) "!" else "✓",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        val sourceLabel = latest.source.label()
        Text(
            text = "$sourceLabel · ${formatDateTime(latest.timestamp)} · $ageText",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.latestFresh && state.trend != null) {
            Spacer(Modifier.height(2.dp))
            val trend = state.trend
            Text(
                text = "${trendArrow(trend.trend)} ${trendText(trend, settings.unit, english)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (latest.note.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = tr("Notiz: ${latest.note}", "Note: ${latest.note}"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (settings.alarmsEnabled) {
                tr(
                    "Alarme aktiv · Wiederholung alle ${settings.repeatMinutes} Min.",
                    "Alarms on · repeats every ${settings.repeatMinutes} min",
                )
            } else {
                tr("Alarme aus – in den Einstellungen aktivierbar", "Alarms off – enable in settings")
            },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (settings.alarmsEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(tr("Wert eintragen", "Add reading"))
        }
    }
}

@Composable
private fun ChartCard(
    state: DiabetesUiState,
    modifier: Modifier = Modifier,
) {
    val settings = state.settings
    val unit = settings.unit
    val now = System.currentTimeMillis()
    val windowStart = now - DAY_MS
    val points = state.readings.asReversed()
        .filter { it.timestamp in windowStart..(windowStart + DAY_MS + 5 * 60_000L) }
        .map { GlucosePoint(it.timestamp, it.valueMgDl) }
    val targetText = "${GlucoseCalculator.format(settings.targetLowMgDl, unit, withUnit = false)}–${GlucoseCalculator.format(settings.targetHighMgDl, unit)}"
    SectionCard(
        title = tr("24-Stunden-Verlauf", "24-hour curve"),
        subtitle = tr("Zielbereich $targetText · letzte 24 Stunden", "Target range $targetText · last 24 hours"),
        modifier = modifier,
    ) {
        if (points.isEmpty()) {
            Text(
                text = tr(
                    "Noch keine Werte in den letzten 24 Stunden.",
                    "No readings in the last 24 hours yet.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            GlucoseChart(
                points = points,
                settings = settings,
                unit = unit,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = tr(
                    "Grün hinterlegt = Zielbereich, rote Linien = kritisch niedrig/hoch, Punkte farbig nach Status.",
                    "Green band = target range, red lines = urgent low/high, dots coloured by status.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatsCard(
    state: DiabetesUiState,
    english: Boolean,
    onSelectPeriod: (StatsPeriod) -> Unit,
    modifier: Modifier = Modifier,
) {
    val stats = state.stats
    val settings = state.settings
    val unit = settings.unit
    SectionCard(
        title = tr("Auswertung", "Statistics"),
        subtitle = tr(
            "Zeit im Zielbereich, Durchschnitt & GMI (Schätzwert)",
            "Time in range, average & GMI (estimate)",
        ),
        modifier = modifier,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatsPeriod.values().forEach { period ->
                FilterChip(
                    selected = state.statsPeriod == period,
                    onClick = { onSelectPeriod(period) },
                    label = { Text(if (english) "${period.days} days" else "${period.days} Tage") },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        if (stats.count == 0) {
            Text(
                text = tr(
                    "Keine Werte im gewählten Zeitraum.",
                    "No readings in the selected period.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@SectionCard
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            StatTile(
                label = tr("Im Ziel", "In range"),
                value = percentText(stats.timeInRangePercent),
                valueColor = TrafficGreenContent,
                modifier = Modifier.weight(1f),
            )
            StatTile(
                label = tr("Unter Ziel", "Below range"),
                value = percentText(stats.belowRangePercent),
                valueColor = TrafficRedContent,
                modifier = Modifier.weight(1f),
            )
            StatTile(
                label = tr("Über Ziel", "Above range"),
                value = percentText(stats.aboveRangePercent),
                valueColor = TrafficYellowContent,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(8.dp))
        val below = stats.belowRangePercent ?: 0.0
        val inRange = stats.timeInRangePercent ?: 0.0
        val above = stats.aboveRangePercent ?: 0.0
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp)),
        ) {
            if (below > 0.0) {
                Box(
                    modifier = Modifier
                        .weight(below.toFloat())
                        .fillMaxHeight()
                        .background(TrafficRedAccent),
                )
            }
            if (inRange > 0.0) {
                Box(
                    modifier = Modifier
                        .weight(inRange.toFloat())
                        .fillMaxHeight()
                        .background(TrafficGreenAccent),
                )
            }
            if (above > 0.0) {
                Box(
                    modifier = Modifier
                        .weight(above.toFloat())
                        .fillMaxHeight()
                        .background(TrafficYellowAccent),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            StatTile(
                label = tr("Ø (${unit.symbol})", "Avg (${unit.symbol})"),
                value = stats.meanMgDl?.let { GlucoseCalculator.format(it, unit, withUnit = false) } ?: "–",
                modifier = Modifier.weight(1f),
            )
            StatTile(
                label = tr("GMI (Schätzwert)", "GMI (estimate)"),
                value = gmiText(stats.gmiPercent),
                modifier = Modifier.weight(1f),
            )
            StatTile(
                label = tr("Messwerte", "Readings"),
                value = stats.count.toString(),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        val minValue = GlucoseCalculator.format(stats.minMgDl ?: 0.0, unit, withUnit = false)
        val maxValue = GlucoseCalculator.format(stats.maxMgDl ?: 0.0, unit)
        Text(
            text = tr("Min–Max: $minValue–$maxValue", "Min–max: $minValue–$maxValue"),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = tr(
                "GMI = 3.31 + 0.02392 × mittlerer Glukose (mg/dL), Schätzwert ab ${GlucoseCalculator.MIN_READINGS_FOR_GMI} Messwerten – kein Labor-HbA1c. " +
                    "Alle Werte beziehen sich nur auf die lokal gespeicherten Messungen.",
                "GMI = 3.31 + 0.02392 × mean glucose (mg/dL), estimate from ${GlucoseCalculator.MIN_READINGS_FOR_GMI} readings – not a lab HbA1c. " +
                    "All figures refer only to locally stored readings.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun HealthConnectCard(
    status: HealthConnectStatus,
    checked: Boolean,
    isSyncing: Boolean,
    lastSyncAt: Long,
    onConnect: () -> Unit,
    onSync: () -> Unit,
    onChangePermissions: () -> Unit,
    onGrantBackground: () -> Unit,
    onOpenStore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(
        title = tr("Health Connect", "Health Connect"),
        subtitle = tr(
            "Blutzuckerwerte aus Sensor- und Glukose-Apps übernehmen",
            "Import glucose readings from sensor and glucose apps",
        ),
        modifier = modifier,
    ) {
        if (!checked) {
            Text(
                text = tr("Health-Connect-Status wird geprüft …", "Checking Health Connect status …"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@SectionCard
        }
        when (status.availability) {
            HealthConnectAvailability.UNAVAILABLE -> {
                Text(
                    text = tr(
                        "Health Connect ist auf diesem Gerät nicht verfügbar. Du kannst Werte manuell eintragen oder per CSV importieren. " +
                            "Health Connect benötigt Android 9 oder neuer; auf Android 14+ ist es Teil des Systems, auf älteren Geräten wird die Health-Connect-App benötigt.",
                        "Health Connect is not available on this device. You can add readings manually or import them via CSV. " +
                            "Health Connect requires Android 9 or newer; on Android 14+ it is part of the system, on older devices the Health Connect app is required.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (Build.VERSION.SDK_INT in Build.VERSION_CODES.P until Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onOpenStore, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("Health Connect im Play Store öffnen", "Open Health Connect in the Play Store"))
                    }
                }
            }

            HealthConnectAvailability.UPDATE_REQUIRED -> {
                Text(
                    text = tr(
                        "Health Connect ist installiert, muss aber aktualisiert werden, bevor ZeitPlaner Werte lesen kann.",
                        "Health Connect is installed but needs an update before ZeitPlaner can read readings.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = onOpenStore, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Health Connect aktualisieren", "Update Health Connect"))
                }
            }

            HealthConnectAvailability.AVAILABLE -> {
                PermissionLine(
                    title = tr("Blutzuckerwerte lesen", "Read blood glucose"),
                    granted = status.readGranted,
                )
                if (!status.readGranted) {
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onConnect, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("Mit Health Connect verbinden", "Connect to Health Connect"))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = tr(
                            "Beim ersten Abgleich liest ZeitPlaner die letzten 29 Tage (Health-Connect-Grenze: 30 Tage). " +
                                "Es wird nur Blutzucker gelesen und lokal gespeichert; nichts wird an Health Connect geschrieben.",
                            "On the first sync ZeitPlaner reads the last 29 days (Health Connect limit: 30 days). " +
                                "Only blood glucose is read and stored locally; nothing is written to Health Connect.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Spacer(Modifier.height(8.dp))
                    if (status.backgroundSupported) {
                        PermissionLine(
                            title = tr("Im Hintergrund lesen", "Read in background"),
                            granted = status.backgroundGranted,
                        )
                        if (!status.backgroundGranted) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = tr(
                                    "Für automatische Abgleiche im Hintergrund zusätzlich erlauben. Ohne diese Berechtigung synchronisiert ZeitPlaner automatisch, solange die App geöffnet ist, oder wenn du „Jetzt synchronisieren“ tippst.",
                                    "Also allow background reads for automatic sync. Without this permission ZeitPlaner syncs automatically while the app is open or when you tap “Sync now”.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(onClick = onGrantBackground, modifier = Modifier.fillMaxWidth()) {
                                Text(tr("Hintergrundzugriff erlauben", "Allow background access"))
                            }
                        }
                    } else {
                        Text(
                            text = tr(
                                "Die installierte Health-Connect-Version unterstützt kein Lesen im Hintergrund. Automatische Abgleiche laufen deshalb nur, solange die App geöffnet ist; nutze „Jetzt synchronisieren“ für einen sofortigen Abgleich.",
                                "The installed Health Connect version does not support background reads. Automatic sync therefore runs only while the app is open; use “Sync now” for an immediate sync.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    if (isSyncing) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = tr("Synchronisiere …", "Syncing …"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    Button(
                        onClick = onSync,
                        enabled = !isSyncing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(tr("Jetzt synchronisieren", "Sync now"))
                    }
                    Spacer(Modifier.height(2.dp))
                    TextButton(
                        onClick = onChangePermissions,
                        enabled = !isSyncing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(tr("Berechtigungen ändern", "Change permissions"))
                    }
                    Text(
                        text = if (lastSyncAt > 0L) {
                            tr("Zuletzt synchronisiert: ${formatDateTime(lastSyncAt)}", "Last synced: ${formatDateTime(lastSyncAt)}")
                        } else {
                            tr("Noch nicht synchronisiert.", "Not synced yet.")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Text(
                    text = tr(
                        "ZeitPlaner verbindet sich nicht direkt per Bluetooth mit Sensoren. Es liest nur Werte, die deine Sensor-/Glukose-App in Health Connect ablegt. " +
                            "Solange ZeitPlaner geöffnet ist, gleicht es automatisch ab; mit Hintergrundzugriff etwa alle 15 Minuten, wobei das System Läufe verzögern kann. " +
                            "Health-Connect-Daten bleiben unberührt, wenn du lokale Werte löschst.",
                        "ZeitPlaner does not connect to sensors directly via Bluetooth. It only reads readings that your sensor/glucose app writes to Health Connect. " +
                            "While ZeitPlaner is open it syncs automatically; with background access about every 15 minutes, and the system may delay runs. " +
                            "Health Connect data stays untouched when you delete local readings.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PermissionLine(title: String, granted: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        MetaChip(
            text = if (granted) tr("Erteilt", "Granted") else tr("Nicht erteilt", "Not granted"),
            containerColor = if (granted) TrafficGreenContainer else TrafficYellowContainer,
            contentColor = if (granted) TrafficGreenContent else TrafficYellowContent,
        )
    }
}

@Composable
private fun CsvCard(
    isBusy: Boolean,
    readingsCount: Int,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onDeleteAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(
        title = tr("CSV & Daten", "CSV & data"),
        subtitle = tr("Import, Export und lokale Verwaltung", "Import, export and local management"),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onImport,
                enabled = !isBusy,
                modifier = Modifier.weight(1f),
            ) {
                Text(tr("Importieren", "Import"), maxLines = 1)
            }
            OutlinedButton(
                onClick = onExport,
                enabled = !isBusy && readingsCount > 0,
                modifier = Modifier.weight(1f),
            ) {
                Text(tr("Exportieren", "Export"), maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = tr(
                "Export: Semikolon-getrennte UTF-8-CSV (Zeitpunkt;Glukose;Einheit;Notiz) in der gewählten Einheit. " +
                    "Import: CSV mit Zeitpunkt, Wert und Einheit (Spalte „Einheit“ oder mmol/L bzw. mg/dL im Header/Wert). " +
                    "Werte ohne erkennbare Einheit werden übersprungen. Max. 2 MB; Duplikate werden erkannt.",
                "Export: semicolon-separated UTF-8 CSV (timestamp;glucose;unit;note) in the selected unit. " +
                    "Import: CSV with timestamp, value and unit (unit column or mmol/L resp. mg/dL in the header/value). " +
                    "Rows without a recognisable unit are skipped. Max. 2 MB; duplicates are detected.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (readingsCount > 0) {
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = onDeleteAll,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = tr("Alle lokalen Werte löschen", "Delete all local readings"),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun ReadingsCard(
    readings: List<GlucoseReadingEntity>,
    settings: DiabetesSettings,
    english: Boolean,
    onDelete: (GlucoseReadingEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(
        title = tr("Letzte Werte", "Recent readings"),
        subtitle = if (readings.isEmpty()) null else tr(
            "${readings.size} lokal gespeichert",
            "${readings.size} stored locally",
        ),
        modifier = modifier,
    ) {
        var visibleCount by rememberSaveable { mutableStateOf(30) }
        if (readings.isEmpty()) {
            Text(
                text = tr(
                    "Noch keine Werte gespeichert. Manuell eingetragene, aus Health Connect gelesene und importierte Werte erscheinen hier.",
                    "No readings stored yet. Manually added, Health Connect and imported readings appear here.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@SectionCard
        }
        val shownCount = minOf(visibleCount, readings.size)
        readings.take(shownCount).forEachIndexed { index, reading ->
            if (index > 0) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            }
            ReadingRow(
                reading = reading,
                settings = settings,
                english = english,
                onDelete = { onDelete(reading) },
            )
        }
        if (readings.size > shownCount) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = tr(
                    "Es werden $shownCount von ${readings.size} Werten angezeigt. Ältere Werte bleiben in Statistik und CSV erhalten.",
                    "Showing $shownCount of ${readings.size} readings. Older readings remain in statistics and CSV.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(
                onClick = { visibleCount += 30 },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(tr("Weitere 30 anzeigen", "Show 30 more"))
            }
        } else if (readings.size > 30) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = tr(
                    "Alle ${readings.size} Werte werden angezeigt.",
                    "All ${readings.size} readings are shown.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ReadingRow(
    reading: GlucoseReadingEntity,
    settings: DiabetesSettings,
    english: Boolean,
    onDelete: () -> Unit,
) {
    val status = GlucoseCalculator.statusFor(reading.valueMgDl, settings)
    val sourceLabel = reading.source.label()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(glucoseStatusAccent(status)),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = GlucoseCalculator.format(reading.valueMgDl, settings.unit),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "${formatDateTime(reading.timestamp)} · $sourceLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (reading.note.isNotBlank()) {
                Text(
                    text = reading.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Rounded.Delete, contentDescription = tr("Wert löschen", "Delete reading"))
        }
    }
}
