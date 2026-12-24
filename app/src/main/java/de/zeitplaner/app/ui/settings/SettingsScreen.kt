@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package de.zeitplaner.app.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.zeitplaner.app.data.local.CategoryEntity
import de.zeitplaner.app.data.repository.CategoryError
import de.zeitplaner.app.data.repository.CategoryResult
import de.zeitplaner.app.ui.components.DarkOnPastel
import de.zeitplaner.app.ui.components.LabelValueRow
import de.zeitplaner.app.ui.components.ScreenHeader
import de.zeitplaner.app.ui.components.SectionCard
import de.zeitplaner.app.ui.components.TimePickerField
import de.zeitplaner.app.ui.components.parseCategoryColor
import de.zeitplaner.app.ui.theme.TrafficGreenContainer
import de.zeitplaner.app.ui.theme.TrafficGreenContent
import de.zeitplaner.app.ui.theme.TrafficYellowContainer
import de.zeitplaner.app.ui.theme.TrafficYellowContent
import de.zeitplaner.app.ui.util.formatTimeOfDay
import de.zeitplaner.app.ui.util.formatWeeklyHours
import de.zeitplaner.app.ui.util.tr
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private val COLOR_PRESETS = listOf(
    "#7FD1C1", "#A8E6C1", "#B8E0F2", "#F2D8A8", "#D9C8F2", "#F2C8D9", "#C8F2DC",
    "#FFD6A5", "#BDE0FE", "#FFC8DD", "#CAFFBF", "#E4C1F9",
)

private val ICON_PRESETS = listOf(
    "🏠", "🍽️", "🧺", "📦", "📄", "👶", "🎉", "📌", "🧹", "🛒", "💼", "🏋️", "📚", "🌱", "💡", "🩺", "🚗", "🎨",
)

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var showCategoryDialog by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var deleteCandidate by remember { mutableStateOf<CategoryEntity?>(null) }
    var showFormulaDialog by remember { mutableStateOf(false) }

    // Precomputed texts so coroutines can show them after an async result.
    val categorySavedText = tr("Kategorie gespeichert", "Category saved")
    val categoryDeletedText = tr("Kategorie gelöscht", "Category deleted")
    val categoryNotFoundText = tr("Kategorie nicht gefunden", "Category not found")
    val categoryDefaultDeleteText = tr("Standardkategorien können nicht gelöscht werden", "Default categories cannot be deleted")
    val categoryInUseText = tr("Die Kategorie wird noch von Aufgaben verwendet und kann nicht gelöscht werden", "The category is still used by tasks and cannot be deleted")
    val categoryInvalidText = tr("Ungültige Eingaben. Bitte Werte prüfen.", "Invalid input. Please check the values.")
    val categoryErrorText: (CategoryError) -> String = { reason ->
        when (reason) {
            CategoryError.EMPTY_NAME -> categoryInvalidText
            CategoryError.INVALID_VALUES -> categoryInvalidText
            CategoryError.NOT_FOUND -> categoryNotFoundText
            CategoryError.CANNOT_DELETE_DEFAULT -> categoryDefaultDeleteText
            CategoryError.CATEGORY_IN_USE -> categoryInUseText
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { viewModel.refreshPermissions() }
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { viewModel.refreshPermissions() }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val settingsErrorText = tr("Einstellungen konnten nicht geöffnet werden", "Settings could not be opened")
    val packageUri = Uri.parse("package:${context.packageName}")
    val openNotificationSettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        if (runCatching { context.startActivity(intent) }.isFailure) {
            Toast.makeText(context, settingsErrorText, Toast.LENGTH_SHORT).show()
        }
    }
    val openExactAlarmSettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri)
        if (runCatching { context.startActivity(intent) }.isFailure) {
            Toast.makeText(context, settingsErrorText, Toast.LENGTH_SHORT).show()
        }
    }
    val openFullScreenSettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri)
        if (runCatching { context.startActivity(intent) }.isFailure) {
            Toast.makeText(context, settingsErrorText, Toast.LENGTH_SHORT).show()
        }
    }
    val openOverlaySettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri)
        if (runCatching { context.startActivity(intent) }.isFailure) {
            Toast.makeText(context, settingsErrorText, Toast.LENGTH_SHORT).show()
        }
    }
    val openAppDetailsSettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
        if (runCatching { context.startActivity(intent) }.isFailure) {
            Toast.makeText(context, settingsErrorText, Toast.LENGTH_SHORT).show()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            item {
                ScreenHeader(
                    title = tr("Einstellungen", "Settings"),
                    subtitle = tr(
                        "Ruhezeiten, Erinnerungen, Kategorien & Rechte",
                        "Quiet hours, reminders, categories & permissions",
                    ),
                )
            }

            // -------------------------------------------------------------------------------------
            // Quiet hours
            // -------------------------------------------------------------------------------------
            item {
                SectionCard(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    title = tr("Ruhezeiten", "Quiet hours"),
                    subtitle = tr(
                        "Global gültig für Aufgaben und Routinen, pro Aufgabe überschreibbar. Erinnerungen werden bis zum Ende der Ruhezeit verschoben.",
                        "Applies globally to tasks and routines, overridable per task. Reminders are postponed until the quiet time ends.",
                    ),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("Ruhezeiten aktiv", "Quiet hours active"),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (state.settings.quietHoursEnabled) {
                                    tr(
                                        "Aktuell: ${formatTimeOfDay(state.settings.quietStartMinute)} bis ${formatTimeOfDay(state.settings.quietEndMinute)} Uhr",
                                        "Current: ${formatTimeOfDay(state.settings.quietStartMinute)} to ${formatTimeOfDay(state.settings.quietEndMinute)}",
                                    )
                                } else {
                                    tr("Ausgeschaltet", "Switched off")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.settings.quietHoursEnabled,
                            onCheckedChange = viewModel::setQuietHoursEnabled,
                        )
                    }
                    if (state.settings.quietHoursEnabled) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TimePickerField(
                                label = tr("Von", "From"),
                                minuteOfDay = state.settings.quietStartMinute,
                                onMinuteChange = viewModel::setQuietStartMinute,
                                modifier = Modifier.weight(1f),
                            )
                            TimePickerField(
                                label = tr("Bis", "To"),
                                minuteOfDay = state.settings.quietEndMinute,
                                onMinuteChange = viewModel::setQuietEndMinute,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = tr(
                                "Über Mitternacht (z. B. 22:00–07:00) ist erlaubt. Gleiche Start- und Endzeit bedeutet keine Ruhezeit.",
                                "Crossing midnight (e.g. 22:00–07:00) is allowed. Same start and end time means no quiet time.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // -------------------------------------------------------------------------------------
            // Reminders & escalation
            // -------------------------------------------------------------------------------------
            item {
                SectionCard(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    title = tr("Erinnerungen & Eskalation", "Reminders & escalation"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("Sprachansage (TTS)", "Voice output (TTS)"),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = tr(
                                    "Globale Sprachansage. Aufgaben und Routinen mit Kanal „Sprachansage“ sprechen nur, wenn dieser Schalter aktiv ist.",
                                    "Global voice output. Tasks and routines with the “Voice announcement” channel only speak when this switch is on.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.settings.ttsEnabled,
                            onCheckedChange = viewModel::setTtsEnabled,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = tr(
                            "Standard-Eskalationsstufe neuer Aufgaben und Routinen: ${state.settings.defaultMaxEscalation} von 5",
                            "Default escalation level for new tasks and routines: ${state.settings.defaultMaxEscalation} of 5",
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Slider(
                        value = state.settings.defaultMaxEscalation.toFloat(),
                        onValueChange = { viewModel.setDefaultMaxEscalation(it.roundToInt()) },
                        valueRange = 0f..5f,
                        steps = 4,
                    )
                    Text(
                        text = tr(
                            "Gilt nur als Vorbelegung beim Anlegen neuer Aufgaben und Routinen. Jede Aufgabe und Routine kann ihre maximale Stufe selbst festlegen (0–5, Standard 3).",
                            "Only used as the default when creating new tasks and routines. Each task and routine can set its own maximum level (0–5, default 3).",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // -------------------------------------------------------------------------------------
            // Permissions
            // -------------------------------------------------------------------------------------
            item {
                val permissions = state.permissions
                SectionCard(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    title = tr("Berechtigungen & Zuverlässigkeit", "Permissions & reliability"),
                    subtitle = tr(
                        "Ohne diese Rechte funktionieren einzelne Erinnerungskanäle nicht. Tippe auf eine Aktion, um sie zu erteilen.",
                        "Without these permissions individual reminder channels do not work. Tap an action to grant them.",
                    ),
                ) {
                    val grantedText = tr("Erteilt", "Granted")
                    val missingText = tr("Nicht erteilt", "Not granted")
                    val partialText = tr("Teilweise", "Partial")

                    // Notifications
                    PermissionRow(
                        title = tr("Benachrichtigungen", "Notifications"),
                        statusText = if (permissions.notificationsGranted) grantedText else missingText,
                        good = permissions.notificationsGranted,
                        description = tr(
                            "Basis für alle Erinnerungen an Aufgaben und Routinen inklusive „Erledigt“ und „Später“. Ab Android 13 musst du sie beim ersten Start erlauben.",
                            "Base for all task and routine reminders including “Done” and “Later”. From Android 13 you must allow it on first launch.",
                        ),
                        actionLabel = when {
                            permissions.notificationsGranted -> null
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> tr("Erlauben", "Allow")
                            else -> tr("Einstellungen öffnen", "Open settings")
                        },
                        onAction = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permissions.notificationsGranted) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                openNotificationSettings()
                            }
                        },
                        secondaryLabel = if (!permissions.notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            tr("App-Einstellungen", "App settings")
                        } else {
                            null
                        },
                        onSecondary = openNotificationSettings,
                    )
                    Spacer(Modifier.height(8.dp))

                    // Exact alarms
                    PermissionRow(
                        title = tr("Exakte Alarme", "Exact alarms"),
                        statusText = if (permissions.exactAlarmsGranted) grantedText else missingText,
                        good = permissions.exactAlarmsGranted,
                        description = tr(
                            "Nötig, damit Erinnerungen punktgenau ausgelöst werden (ab Android 12). Ersatzweise prüft ein Watchdog fällige Erinnerungen.",
                            "Needed so reminders fire at the exact time (from Android 12). A watchdog checks due reminders as a fallback.",
                        ),
                        actionLabel = if (permissions.exactAlarmsGranted || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) null else tr("Erlauben", "Allow"),
                        onAction = openExactAlarmSettings,
                    )
                    Spacer(Modifier.height(8.dp))

                    // Full-screen
                    PermissionRow(
                        title = tr("Vollbild-Erinnerungen", "Full-screen reminders"),
                        statusText = if (permissions.fullScreenGranted) grantedText else missingText,
                        good = permissions.fullScreenGranted,
                        description = tr(
                            "Erlaubt das Vollbild ab Eskalationsstufe 3 für Aufgaben und Routinen (ab Android 14). Darunter ist keine Freigabe nötig.",
                            "Allows the full-screen alert from escalation level 3 for tasks and routines (from Android 14). Below that no grant is needed.",
                        ),
                        actionLabel = if (permissions.fullScreenGranted || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) null else tr("Erlauben", "Allow"),
                        onAction = openFullScreenSettings,
                    )
                    Spacer(Modifier.height(8.dp))

                    // Overlay
                    PermissionRow(
                        title = tr("Overlay über anderen Apps", "Overlay over other apps"),
                        statusText = if (permissions.overlayGranted) grantedText else missingText,
                        good = permissions.overlayGranted,
                        description = tr(
                            "Zeigt ab Eskalationsstufe 4 eine schwebende Erinnerungskarte für Aufgaben oder Routinen über anderen Apps.",
                            "Shows a floating reminder card for tasks or routines over other apps from escalation level 4.",
                        ),
                        actionLabel = if (permissions.overlayGranted) null else tr("Erlauben", "Allow"),
                        onAction = openOverlaySettings,
                    )
                    Spacer(Modifier.height(8.dp))

                    // Location / geofence
                    val locationStatus = when {
                        !permissions.locationPrimaryGranted -> missingText
                        !permissions.locationFullyGranted && permissions.locationBackgroundSupported -> partialText
                        else -> grantedText
                    }
                    PermissionRow(
                        title = tr("Standort (Geofence)", "Location (geofence)"),
                        statusText = locationStatus,
                        good = permissions.locationFullyGranted,
                        description = tr(
                            "Für Geofence-Erinnerungen beim Betreten eines Ortes. Der Standort bleibt lokal auf dem Gerät. Für zuverlässige Auslösung im Hintergrund ist „Standort immer erlauben“ nötig.",
                            "For geofence reminders when entering a place. The location stays local on the device. For reliable background triggers “Allow all the time” is needed.",
                        ),
                        actionLabel = when {
                            permissions.locationFullyGranted -> null
                            !permissions.locationPrimaryGranted -> tr("Standort erlauben", "Allow location")
                            !permissions.locationBackgroundSupported -> null
                            else -> tr("Hintergrundstandort erlauben", "Allow background location")
                        },
                        onAction = {
                            if (!permissions.locationPrimaryGranted) {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                    ),
                                )
                            } else {
                                openAppDetailsSettings()
                            }
                        },
                        secondaryLabel = if (!permissions.locationFullyGranted) {
                            tr("App-Einstellungen", "App settings")
                        } else {
                            null
                        },
                        onSecondary = openAppDetailsSettings,
                    )
                }
            }

            // -------------------------------------------------------------------------------------
            // Categories
            // -------------------------------------------------------------------------------------
            item {
                SectionCard(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    title = tr("Kategorien", "Categories"),
                    subtitle = tr(
                        "Farbcodiert und erweiterbar. Tippe auf eine Kategorie, um Name, Icon, Farbe, Wochenstunden oder Standarddauer zu ändern.",
                        "Colour-coded and extensible. Tap a category to change name, icon, colour, weekly hours or default duration.",
                    ),
                ) {
                    if (!state.isLoaded) {
                        Text(
                            text = tr("Kategorien werden geladen …", "Loading categories …"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        state.categories.forEachIndexed { index, category ->
                            if (index > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 2.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                )
                            }
                            CategoryRow(
                                category = category,
                                taskCount = state.taskCounts[category.id] ?: 0,
                                onClick = {
                                    editingCategory = category
                                    showCategoryDialog = true
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            editingCategory = null
                            showCategoryDialog = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Neue Kategorie", "New category"))
                    }
                }
            }

            // -------------------------------------------------------------------------------------
            // Formula
            // -------------------------------------------------------------------------------------
            item {
                SectionCard(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    title = tr("Berechnung", "Calculation"),
                ) {
                    Text(
                        text = tr(
                            "ZeitPlaner rechnet deterministisch: Auslastung pro Kategorie, Ampelgrenzen und die Suche nach dem frühesten Zeitraum sind fest definiert und durch Unit-Tests abgesichert.",
                            "ZeitPlaner calculates deterministically: utilization per category, traffic thresholds and the earliest-period search are fixed and covered by unit tests.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { showFormulaDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(tr("Berechnungsformel anzeigen", "Show calculation formula"))
                    }
                }
            }

            // -------------------------------------------------------------------------------------
            // About
            // -------------------------------------------------------------------------------------
            item {
                SectionCard(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    title = tr("Über ZeitPlaner", "About ZeitPlaner"),
                ) {
                    LabelValueRow(label = tr("App", "App"), value = "ZeitPlaner")
                    LabelValueRow(label = tr("Version", "Version"), value = "1.4.1 (Build 6)")
                    LabelValueRow(
                        label = tr("Lizenz Code", "Code license"),
                        value = "MIT",
                    )
                    LabelValueRow(
                        label = tr("Lizenz Icons", "Icon license"),
                        value = "CC-BY",
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = tr(
                            "Ganzheitliche Zeit- und Selbstmanagement-App mit Heute-Übersicht (inkl. direktem Abhaken), Jahresplaner (KW 1–53), Realismus-Check, Spracheingabe, eskalierenden Erinnerungen, frei definierbaren Aufgabenschritten, Alltagsroutinen mit Serie und optionalen Erinnerungen, Post-Scanner mit lokalem OCR-Text und Fälligkeitsfiltern sowie lokalem Diabetes-Modul (Glukose-Tagebuch, Health-Connect-Import, Auswertung, Schwellenwert-Alarme, kein Medizinprodukt). Alle Daten bleiben lokal auf diesem Gerät: keine Internet-Berechtigung, kein Konto, keine Cloud.",
                            "Holistic time and self-management app with a Today overview (including direct check-off), a year planner (CW 1–53), realism check, voice input, escalating reminders, freely definable task steps, everyday routines with streaks and optional reminders, a mail scanner with local OCR text and due-date filters, and a local diabetes module (glucose diary, Health Connect import, statistics, threshold alarms, not a medical device). All data stays local on this device: no internet permission, no account, no cloud.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        )
    }

    if (showCategoryDialog) {
        CategoryDialog(
            initial = editingCategory,
            onDismiss = { showCategoryDialog = false },
            onDelete = if (editingCategory != null && editingCategory?.isDefault == false) {
                {
                    deleteCandidate = editingCategory
                    showCategoryDialog = false
                }
            } else {
                null
            },
            onSave = { name, icon, colorHex, weeklyMinutes, defaultMinutes ->
                val editingId = editingCategory?.id
                showCategoryDialog = false
                scope.launch {
                    val result = viewModel.saveCategory(editingId, name, icon, colorHex, weeklyMinutes, defaultMinutes)
                    val message = when (result) {
                        is CategoryResult.Success -> categorySavedText
                        is CategoryResult.Failure -> categoryErrorText(result.reason)
                    }
                    snackbarHostState.showSnackbar(message)
                }
            },
        )
    }

    val pendingDelete = deleteCandidate
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(tr("Kategorie löschen?", "Delete category?")) },
            text = {
                Text(
                    tr(
                        "Möchtest du „${pendingDelete.name}“ wirklich löschen? Kategorien mit zugeordneten Aufgaben können nicht gelöscht werden.",
                        "Do you really want to delete “${pendingDelete.name}”? Categories with assigned tasks cannot be deleted.",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteCandidate = null
                        val id = pendingDelete.id
                        scope.launch {
                            val result = viewModel.deleteCategory(id)
                            val message = when (result) {
                                is CategoryResult.Success -> categoryDeletedText
                                is CategoryResult.Failure -> categoryErrorText(result.reason)
                            }
                            snackbarHostState.showSnackbar(message)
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

    if (showFormulaDialog) {
        AlertDialog(
            onDismissRequest = { showFormulaDialog = false },
            title = { Text(tr("Berechnungsformel", "Calculation formula")) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 440.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = formulaText(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showFormulaDialog = false }) { Text(tr("Schließen", "Close")) }
            },
        )
    }
}

@Composable
private fun CategoryRow(
    category: CategoryEntity,
    taskCount: Int,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(42.dp),
            shape = CircleShape,
            color = parseCategoryColor(category.colorHex),
            contentColor = DarkOnPastel,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(text = category.icon, fontSize = 20.sp)
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = category.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = tr(
                    "${formatWeeklyHours(category.weeklyMinutes)}/Woche · Standard ${category.defaultMinutes} Min · $taskCount ${if (taskCount == 1) "Aufgabe" else "Aufgaben"}",
                    "${formatWeeklyHours(category.weeklyMinutes)}/week · default ${category.defaultMinutes} min · $taskCount ${if (taskCount == 1) "task" else "tasks"}",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onClick) {
            Icon(
                Icons.Rounded.Edit,
                contentDescription = tr("Kategorie bearbeiten", "Edit category"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    statusText: String,
    good: Boolean,
    description: String,
    actionLabel: String?,
    onAction: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (good) TrafficGreenContainer else TrafficYellowContainer,
                    contentColor = if (good) TrafficGreenContent else TrafficYellowContent,
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actionLabel != null) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(
                        onClick = onAction,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(actionLabel)
                    }
                    if (secondaryLabel != null && onSecondary != null) {
                        Spacer(Modifier.width(4.dp))
                        TextButton(
                            onClick = onSecondary,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Text(secondaryLabel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryDialog(
    initial: CategoryEntity?,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (name: String, icon: String, colorHex: String, weeklyMinutes: Int, defaultMinutes: Int) -> Unit,
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var icon by remember(initial?.id) { mutableStateOf(initial?.icon ?: "📌") }
    var colorText by remember(initial?.id) { mutableStateOf(initial?.colorHex ?: "#7FD1C1") }
    var weeklyHoursText by remember(initial?.id) { mutableStateOf(minutesToHoursInput(initial?.weeklyMinutes ?: 120)) }
    var defaultMinutesText by remember(initial?.id) { mutableStateOf((initial?.defaultMinutes ?: 30).toString()) }
    var errorText by remember(initial?.id) { mutableStateOf<String?>(null) }

    val normalizedColor = (if (colorText.trim().startsWith("#")) colorText.trim() else "#${colorText.trim()}").uppercase(Locale.ROOT)
    val colorValid = Regex("^#[0-9A-F]{6}$").matches(normalizedColor)
    val previewColor = if (colorValid) parseCategoryColor(normalizedColor) else parseCategoryColor("#7FD1C1")
    val previewWeekly = parseHoursToMinutes(weeklyHoursText)
    val nameErrorText = tr("Bitte einen Namen eingeben.", "Please enter a name.")
    val colorErrorText = tr("Bitte eine Farbe im Format #RRGGBB wählen.", "Please choose a colour in #RRGGBB format.")
    val weeklyErrorText = tr("Bitte 0 bis 168 Stunden pro Woche eingeben.", "Please enter 0 to 168 hours per week.")
    val defaultErrorText = tr("Bitte eine Standarddauer von 5 bis 600 Minuten eingeben.", "Please enter a default duration of 5 to 600 minutes.")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial == null) tr("Neue Kategorie", "New category") else tr("Kategorie bearbeiten", "Edit category"),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = previewColor,
                    contentColor = DarkOnPastel,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(text = icon.ifBlank { "📌" }, fontSize = 24.sp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = name.ifBlank { tr("Neue Kategorie", "New category") },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = tr(
                                    "${formatWeeklyHours(previewWeekly ?: 0)}/Woche · Standard ${defaultMinutesText.ifBlank { "?" }} Min",
                                    "${formatWeeklyHours(previewWeekly ?: 0)}/week · default ${defaultMinutesText.ifBlank { "?" }} min",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = { Text(tr("Name", "Name")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = icon,
                    onValueChange = { icon = it.take(8); errorText = null },
                    label = { Text(tr("Icon (Emoji)", "Icon (emoji)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ICON_PRESETS.forEach { preset ->
                        val selected = icon == preset
                        Surface(
                            onClick = { icon = preset; errorText = null },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                        ) {
                            Text(
                                text = preset,
                                fontSize = 19.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = colorText,
                    onValueChange = { colorText = it.take(9); errorText = null },
                    label = { Text(tr("Farbe (#RRGGBB)", "Colour (#RRGGBB)")) },
                    singleLine = true,
                    isError = !colorValid,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    COLOR_PRESETS.forEach { preset ->
                        val selected = normalizedColor == preset
                        Surface(
                            onClick = { colorText = preset; errorText = null },
                            shape = CircleShape,
                            color = parseCategoryColor(preset),
                            border = BorderStroke(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier.size(36.dp),
                        ) {}
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = weeklyHoursText,
                        onValueChange = { weeklyHoursText = it; errorText = null },
                        label = { Text(tr("Stunden/Woche", "Hours/week")) },
                        suffix = { Text("h") },
                        singleLine = true,
                        isError = previewWeekly == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = defaultMinutesText,
                        onValueChange = { defaultMinutesText = it.filter { ch -> ch.isDigit() }; errorText = null },
                        label = { Text(tr("Standarddauer", "Default duration")) },
                        suffix = { Text("Min") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = tr(
                        "0–168 Stunden pro Woche verfügbar, Standarddauer 5–600 Minuten. 0 Stunden bedeuten: keine Planungskapazität in dieser Kategorie.",
                        "0–168 hours available per week, default duration 5–600 minutes. 0 hours means no planning capacity in this category.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (errorText != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val cleanName = name.trim()
                    val parsedWeekly = parseHoursToMinutes(weeklyHoursText)
                    val parsedDefault = defaultMinutesText.toIntOrNull()
                    errorText = when {
                        cleanName.isEmpty() -> nameErrorText
                        !colorValid -> colorErrorText
                        parsedWeekly == null -> weeklyErrorText
                        parsedDefault == null || parsedDefault !in 5..600 -> defaultErrorText
                        else -> null
                    }
                    if (errorText == null) {
                        onSave(cleanName.take(40), icon.trim().ifEmpty { "📌" }.take(8), normalizedColor, parsedWeekly!!, parsedDefault!!)
                    }
                },
            ) {
                Text(tr("Speichern", "Save"))
            }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(tr("Löschen", "Delete"), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) }
            }
        },
    )
}

@Composable
private fun formulaText(): String = tr(
    "Modus A – Zeitraum vorgeben → Realismus-Check\n" +
        "• Auslastung je Kategorie = Σ (Minuten je Aufgabe × Ausführungen im Zeitraum) ÷ (Wochenstunden der Kategorie × 60 × Anzahl Wochen).\n" +
        "• Gesamtauslastung = Σ Bedarf aller gewählten Aufgaben ÷ Σ verfügbare Zeit der genutzten Kategorien.\n" +
        "• Ampel: 🟢 unter 80 % · 🟡 80–100 % · 🔴 über 100 %. Die Gesamtampel ist die schlechteste Kategorie bzw. die Gesamtauslastung.\n" +
        "• Ausführungen: einmalige Aufgaben zählen 1× (auch wenn ihre erlaubten KW nicht in den Zeitraum fallen – mit Hinweis). Wiederholungen werden über die Kalenderwochen gezählt: täglich = alle erlaubten Tage; wöchentlich/alle N Wochen = Startwoche plus Vielfache des Abstands; monatlich/quartalsweise/jährlich = Rhythmus ab Startdatum. Jede Ausführung wird auf den nächsten erlaubten Wochentag bzw. das Wochenende verschoben (max. 6 Tage).\n\n" +
        "Modus B – Aufgaben vorgeben → Zeitraum berechnen\n" +
        "• Getestet werden Zeiträume ab Start-KW mit Längen 1, 2, 3, … bis 53 Wochen.\n" +
        "• Der erste Zeitraum, in dem jede genutzte Kategorie ≤ 100 % ausgelastet ist und jede einmalige Aufgabe mit KW-Constraint mindestens eine erlaubte KW im Zeitraum hat, ist der früheste realistische Zeitraum.\n" +
        "• Wird keiner gefunden, nennt die App den Grund: 0-Stunden-Kategorie, nicht erfüllbare KW-Constraints oder dauerhafte Überlast durch wiederkehrende Aufgaben.\n\n" +
        "Rot-Vorschlag\n" +
        "• Zusatzbedarf = Σ Fehlbeträge überlasteter Kategorien.\n" +
        "• Verschieben = größte Aufgaben der überlasteten Kategorien, bis der Fehlbetrag gedeckt ist.\n" +
        "• Verlängern = kleinste Zahl zusätzlicher Wochen (1–52), bei der keine Kategorie mehr über 100 % liegt; bei 0-Stunden-Kategorien oder dauerhafter Überlast nicht möglich.\n" +
        "• Zerlegen = Aufgaben ab 120 Minuten.\n\n" +
        "Kalender\n" +
        "• ISO 8601: KW 1 enthält den 4. Januar; Jahre haben 52 oder 53 Wochen. Jahr = 1–52/53, Quartal Q1 = KW 1–13, Q2 = 14–26, Q3 = 27–39, Q4 = 40–Jahresende. Monat = Wochen, deren Donnerstag im Monat liegt.\n\n" +
        "Alltagsroutinen & Erinnerungen\n" +
        "• Standardkategorien (Wochenstunden / Standarddauer): Aufräumen 4 h/30 Min, Spülen 3 h/20 Min, Wäsche 3 h/45 Min, Sortieren & Aussortieren 2 h/60 Min, Papierkram 2 h/30 Min, Kind 20 h/120 Min, Freizeit 10 h/60 Min (Summe 44 h pro Woche); frei änderbar.\n" +
        "• Erinnerungszeitpunkt = Startzeit der Routine am geplanten Tag − Vorlauf (0, 5, 10, 15, 30, 60, 120 oder 240 Minuten; andere Angaben werden auf den nächstliegenden unterstützten Wert gerundet; der Vorlauf kann über Mitternacht in den Vortag reichen).\n" +
        "• Nächste Erinnerung = erster geplanter Tag, dessen Zeitpunkt strikt nach „jetzt“ liegt; nach dem Abhaken wird der nächste geplante Tag nach dem abgehakten Tag gesucht (Suche max. 370 Tage).\n" +
        "• Kulanz: höchstens 5 Sekunden zu früh; verpasste Erinnerungen über 4 Stunden werden übersprungen und neu geplant. Globale Ruhezeiten verschieben die Zustellung bis zu ihrem Ende, ohne die Stufe zu erhöhen.\n" +
        "• Kanäle: Benachrichtigung (immer aktiv) plus optional Sprachansage (nur bei globalem TTS-Schalter), Vibration, Vollbild (ab Stufe 3, wenn erlaubt) und Overlay (ab Stufe 4, wenn erlaubt); Geofence ist für Routinen ausgeschlossen.\n" +
        "• Eskalation: „Später“ wartet je nach aktueller Stufe 10, 5, 3, 2, 1 bzw. 1 Minuten und erhöht die Stufe um 1 bis zur eingestellten maximalen Stufe (0–5, Standard 3); Vibration = max(1, Stufe); nur ein aktiver Alarm kann per „Erledigt“ abgeschlossen werden (doppelte oder veraltete Aktionen sind wirkungslos); „Erledigt“ setzt ein Check-in für den Routinentag, beendet den Alarm und plant die nächste Erinnerung.\n" +
        "• Abhak-Regel: nur heute oder Vergangenheit; ein Check-in für den Erinnerungstag beendet einen laufenden oder wartenden Alarm; Abwählen plant ab jetzt neu.\n\n" +
        "Spracheingabe (Umfang)\n" +
        "• Aufgaben: Name, Dauer, Kategorie, Priorität, Wiederholung, Zeitfenster, Erinnerungsdatum/-zeit, Startdatum und Schlagwörter.\n" +
        "• Routinen: Name, Tage (täglich, werktags, Wochenende oder einzelne Wochentage), Startzeit („um 7“, „7 Uhr“, „7:30“), Dauer, Kategorie, Erinnerung an/aus, Vorlauf (Minuten, „halbe/viertel Stunde“, Stunden bis max. 240 Minuten), Kanäle (Vibration, Sprachansage, Vollbild, Overlay; „ohne Vibration“) und maximale Eskalationsstufe 0–5.\n" +
        "• Planung: Zeitraum und Startpunkt. Die Spracherkennung nutzt den System-Dienst (de-DE) und fällt auf Tastatureingabe zurück, wenn er fehlt; es wird kein Audio gespeichert oder übertragen.\n\n" +
        "Backup- & Signierregeln\n" +
        "• Android-Auto-Backup (nur bei aktiviertem Geräte-Backup): Room-Datenbank (inkl. Routinen, Check-ins und Erinnerungsfeldern), DataStore-Einstellungen und SharedPreferences; ausgeschlossen sind Post-Scan-Bilder. Es gibt keine eigene Cloud.\n" +
        "• Release-APKs werden nur mit dem Release-Keystore signiert (Zertifikat CN=ZeitPlaner, OU=Mobile, O=ZeitPlaner, C=DE); das Build-Skript bricht ab, wenn der Debug-Schlüssel verwendet wird. Keystore und Passwörter sind aus Git ausgeschlossen.\n" +
        "• Release-Builds enthalten keine INTERNET- und keine KAMERA-Berechtigung.",
    "Mode A – specify period → realism check\n" +
        "• Utilization per category = Σ (minutes per task × occurrences in the period) ÷ (weekly hours of the category × 60 × number of weeks).\n" +
        "• Overall utilization = Σ demand of all selected tasks ÷ Σ available time of used categories.\n" +
        "• Traffic light: 🟢 below 80% · 🟡 80–100% · 🔴 above 100%. The overall light is the worst category or the overall utilization.\n" +
        "• Occurrences: one-time tasks count 1× (even when their allowed weeks fall outside the period – with a note). Recurrences are counted across calendar weeks: daily = all allowed days; weekly/every N weeks = start week plus multiples of the interval; monthly/quarterly/yearly = rhythm from the start date. Each occurrence is shifted forward to the next allowed weekday or weekend day (max. 6 days).\n\n" +
        "Mode B – specify tasks → calculate period\n" +
        "• Periods starting at the start week with lengths 1, 2, 3, … up to 53 weeks are tested.\n" +
        "• The first period in which every used category is at most 100% utilized and every one-time task with week constraints has at least one allowed week inside the period is the earliest realistic period.\n" +
        "• If none is found, the app names the reason: 0-hour category, unsatisfiable week constraints or permanent overload from recurring tasks.\n\n" +
        "Red suggestion\n" +
        "• Extra demand = Σ deficits of overloaded categories.\n" +
        "• Move = largest tasks of the overloaded categories until the deficit is covered.\n" +
        "• Extend = smallest number of additional weeks (1–52) after which no category exceeds 100%; not possible with 0-hour categories or permanent overload.\n" +
        "• Split = tasks from 120 minutes.\n\n" +
        "Calendar\n" +
        "• ISO 8601: week 1 contains January 4; years have 52 or 53 weeks. Year = 1–52/53, quarter Q1 = weeks 1–13, Q2 = 14–26, Q3 = 27–39, Q4 = 40–end of year. Month = weeks whose Thursday falls in that month.\n\n" +
        "Everyday routines & reminders\n" +
        "• Default categories (weekly hours / default duration): Tidying 4 h/30 min, Dishes 3 h/20 min, Laundry 3 h/45 min, Sorting & Decluttering 2 h/60 min, Paperwork 2 h/30 min, Child 20 h/120 min, Leisure 10 h/60 min (total 44 h per week); editable.\n" +
        "• Reminder time = routine start time on the scheduled day − lead time (0, 5, 10, 15, 30, 60, 120 or 240 minutes; other input values are rounded to the nearest supported value; the lead can cross midnight into the previous day).\n" +
        "• Next reminder = first scheduled day whose reminder time is strictly after “now”; after checking in, the next scheduled day after the checked day is searched (max. 370 days).\n" +
        "• Tolerance: at most 5 seconds early; missed reminders more than 4 hours overdue are skipped and rescheduled. Global quiet hours postpone delivery until they end without raising the level.\n" +
        "• Channels: notification (always on) plus optional voice announcement (only with the global TTS switch), vibration, full-screen (from level 3, if allowed) and overlay (from level 4, if allowed); geofence is excluded for routines.\n" +
        "• Escalation: “Later” waits 10, 5, 3, 2, 1 or 1 minutes depending on the current level and raises the level by 1 up to the configured maximum (0–5, default 3); vibration = max(1, level); only an active alert can be completed with “Done” (duplicate or stale actions are no-ops); “Done” adds a check-in for the routine day, stops the alert and schedules the next reminder.\n" +
        "• Check-in rule: today or past only; a check-in for the reminder day stops an active or pending alert; unchecking reschedules from now.\n\n" +
        "Voice input (scope)\n" +
        "• Tasks: name, duration, category, priority, recurrence, time window, reminder date/time, start date and tags.\n" +
        "• Routines: name, days (daily, weekdays, weekend or single weekdays), start time (“at 7”, “7 o’clock”, “7:30”), duration, category, reminder on/off, lead time (minutes, “half/quarter hour”, hours up to max. 240 minutes), channels (vibration, voice announcement, full-screen, overlay; “no vibration”) and maximum escalation level 0–5.\n" +
        "• Planning: period and start point. Speech recognition uses the system service (de-DE) and falls back to keyboard input when unavailable; no audio is stored or transmitted.\n\n" +
        "Backup & signing rules\n" +
        "• Android auto backup (only when device backup is enabled): Room database (including routines, check-ins and reminder fields), DataStore settings and SharedPreferences; post-scan images are excluded. There is no own cloud.\n" +
        "• Release APKs are signed only with the release keystore (certificate CN=ZeitPlaner, OU=Mobile, O=ZeitPlaner, C=DE); the build script aborts if the debug key is used. Keystore and passwords are excluded from Git.\n" +
        "• Release builds contain neither INTERNET nor CAMERA permission.",
)

private fun minutesToHoursInput(minutes: Int): String {
    if (minutes <= 0) return "0"
    if (minutes % 60 == 0) return (minutes / 60).toString()
    val formatted = String.format(Locale.GERMANY, "%.2f", minutes / 60.0)
    return formatted.trimEnd('0').trimEnd(',')
}

private fun parseHoursToMinutes(text: String): Int? {
    val hours = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
    if (hours.isNaN() || hours < 0.0 || hours > 168.0) return null
    return (hours * 60.0).roundToInt()
}
