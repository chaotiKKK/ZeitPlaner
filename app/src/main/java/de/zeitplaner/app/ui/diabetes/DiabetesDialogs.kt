@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package de.zeitplaner.app.ui.diabetes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.zeitplaner.app.domain.diabetes.DiabetesSettings
import de.zeitplaner.app.domain.diabetes.GlucoseCalculator
import de.zeitplaner.app.domain.diabetes.GlucoseUnit
import de.zeitplaner.app.ui.util.diabetesSettingsErrorText
import de.zeitplaner.app.ui.util.tr

@Composable
internal fun AddReadingDialog(
    unit: GlucoseUnit,
    english: Boolean,
    onDismiss: () -> Unit,
    onSave: (input: String, note: String) -> Unit,
) {
    var value by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val rangeHint = if (english) {
        if (unit == GlucoseUnit.MG_DL) "Range: 20–600 mg/dL" else "Range: 1.1–33.3 mmol/L"
    } else {
        if (unit == GlucoseUnit.MG_DL) "Bereich: 20–600 mg/dL" else "Bereich: 1,1–33,3 mmol/L"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (english) "Add reading" else "Wert eintragen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = value,
                    onValueChange = {
                        value = it.take(8)
                        error = null
                    },
                    label = { Text(if (english) "Glucose (${unit.symbol})" else "Glukose (${unit.symbol})") },
                    suffix = { Text(unit.symbol) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = rangeHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(500) },
                    label = { Text(if (english) "Note (optional)" else "Notiz (optional)") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (GlucoseCalculator.parseInputToMgDl(value, unit) == null) {
                        error = if (english) {
                            "Please enter a plausible value ($rangeHint)."
                        } else {
                            "Bitte einen plausiblen Wert eingeben ($rangeHint)."
                        }
                    } else {
                        onSave(value.trim(), note.trim())
                    }
                },
            ) {
                Text(if (english) "Save" else "Speichern")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (english) "Cancel" else "Abbrechen") }
        },
    )
}

@Composable
internal fun DiabetesSettingsDialog(
    initial: DiabetesSettings,
    english: Boolean,
    onDismiss: () -> Unit,
    onSave: (DiabetesSettings) -> Unit,
) {
    var unit by remember { mutableStateOf(initial.unit) }
    var urgentLowText by remember { mutableStateOf(GlucoseCalculator.format(initial.urgentLowMgDl, initial.unit, withUnit = false)) }
    var targetLowText by remember { mutableStateOf(GlucoseCalculator.format(initial.targetLowMgDl, initial.unit, withUnit = false)) }
    var targetHighText by remember { mutableStateOf(GlucoseCalculator.format(initial.targetHighMgDl, initial.unit, withUnit = false)) }
    var urgentHighText by remember { mutableStateOf(GlucoseCalculator.format(initial.urgentHighMgDl, initial.unit, withUnit = false)) }
    var repeatText by remember { mutableStateOf(initial.repeatMinutes.toString()) }
    var alarmsEnabled by remember { mutableStateOf(initial.alarmsEnabled) }
    var autoSync by remember { mutableStateOf(initial.autoSync) }
    var error by remember { mutableStateOf<String?>(null) }

    fun switchUnit(newUnit: GlucoseUnit) {
        if (newUnit == unit) return
        val oldUnit = unit
        fun converted(text: String, fallbackMgDl: Double): String {
            val mgDl = GlucoseCalculator.parseInputToMgDl(text, oldUnit) ?: fallbackMgDl
            return GlucoseCalculator.format(mgDl, newUnit, withUnit = false)
        }
        urgentLowText = converted(urgentLowText, initial.urgentLowMgDl)
        targetLowText = converted(targetLowText, initial.targetLowMgDl)
        targetHighText = converted(targetHighText, initial.targetHighMgDl)
        urgentHighText = converted(urgentHighText, initial.urgentHighMgDl)
        unit = newUnit
        error = null
    }

    fun resetDefaults() {
        val defaults = DiabetesSettings()
        urgentLowText = GlucoseCalculator.format(defaults.urgentLowMgDl, unit, withUnit = false)
        targetLowText = GlucoseCalculator.format(defaults.targetLowMgDl, unit, withUnit = false)
        targetHighText = GlucoseCalculator.format(defaults.targetHighMgDl, unit, withUnit = false)
        urgentHighText = GlucoseCalculator.format(defaults.urgentHighMgDl, unit, withUnit = false)
        repeatText = defaults.repeatMinutes.toString()
        error = null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (english) "Diabetes settings" else "Diabetes-Einstellungen") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (english) "Unit" else "Einheit",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlucoseUnit.values().forEach { option ->
                        FilterChip(
                            selected = unit == option,
                            onClick = { switchUnit(option) },
                            label = { Text(option.symbol) },
                        )
                    }
                }

                Text(
                    text = if (english) "Thresholds (${unit.symbol})" else "Grenzwerte (${unit.symbol})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThresholdField(
                        value = urgentLowText,
                        onValueChange = { urgentLowText = it; error = null },
                        label = if (english) "Urgent low" else "Kritisch niedrig",
                        unit = unit,
                        modifier = Modifier.weight(1f),
                    )
                    ThresholdField(
                        value = targetLowText,
                        onValueChange = { targetLowText = it; error = null },
                        label = if (english) "Target low" else "Ziel von",
                        unit = unit,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThresholdField(
                        value = targetHighText,
                        onValueChange = { targetHighText = it; error = null },
                        label = if (english) "Target high" else "Ziel bis",
                        unit = unit,
                        modifier = Modifier.weight(1f),
                    )
                    ThresholdField(
                        value = urgentHighText,
                        onValueChange = { urgentHighText = it; error = null },
                        label = if (english) "Urgent high" else "Kritisch hoch",
                        unit = unit,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    text = if (english) {
                        "Thresholds must increase: urgent low < target low < target high < urgent high."
                    } else {
                        "Grenzen aufsteigend: kritisch niedrig < Ziel von < Ziel bis < kritisch hoch."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = { resetDefaults() },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                ) {
                    Text(if (english) "Use default thresholds" else "Standardwerte einsetzen")
                }

                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (english) "Alarms active" else "Alarme aktiv",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (english) {
                                "High-priority notification for fresh readings outside the thresholds. Depends on synced data; not a certified CGM alarm system."
                            } else {
                                "Hochpriorisierte Benachrichtigung bei frischen Werten außerhalb der Grenzen. Hängt von synchronisierten Daten ab; kein zugelassenes CGM-Alarmsystem."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = alarmsEnabled, onCheckedChange = { alarmsEnabled = it })
                }

                OutlinedTextField(
                    value = repeatText,
                    onValueChange = { repeatText = it.filter { ch -> ch.isDigit() }.take(3); error = null },
                    label = { Text(if (english) "Repeat after (minutes)" else "Wiederholung nach (Minuten)") },
                    supportingText = { Text(if (english) "5–240 minutes" else "5–240 Minuten") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (english) "Automatic sync" else "Automatisch synchronisieren",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (english) {
                                "Check Health Connect about every 15 minutes when background access is granted. The system may delay runs."
                            } else {
                                "Health Connect etwa alle 15 Minuten abfragen, wenn Hintergrundzugriff erlaubt ist. Das System kann Läufe verzögern."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = autoSync, onCheckedChange = { autoSync = it })
                }

                if (error != null) {
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val urgentLow = GlucoseCalculator.parseInputToMgDl(urgentLowText, unit)
                    val targetLow = GlucoseCalculator.parseInputToMgDl(targetLowText, unit)
                    val targetHigh = GlucoseCalculator.parseInputToMgDl(targetHighText, unit)
                    val urgentHigh = GlucoseCalculator.parseInputToMgDl(urgentHighText, unit)
                    if (urgentLow == null || targetLow == null || targetHigh == null || urgentHigh == null) {
                        error = if (english) {
                            "Please enter valid numbers within the plausible range (20–600 mg/dL / 1.1–33.3 mmol/L)."
                        } else {
                            "Bitte gültige Zahlen im plausiblen Bereich eingeben (20–600 mg/dL / 1,1–33,3 mmol/L)."
                        }
                        return@TextButton
                    }
                    val repeat = repeatText.trim().toIntOrNull() ?: -1
                    val candidate = DiabetesSettings(
                        unit = unit,
                        targetLowMgDl = targetLow,
                        targetHighMgDl = targetHigh,
                        urgentLowMgDl = urgentLow,
                        urgentHighMgDl = urgentHigh,
                        alarmsEnabled = alarmsEnabled,
                        repeatMinutes = repeat,
                        autoSync = autoSync,
                    )
                    val validation = GlucoseCalculator.validateSettings(candidate)
                    if (validation != null) {
                        error = diabetesSettingsErrorText(validation, english)
                    } else {
                        onSave(candidate)
                    }
                },
            ) {
                Text(if (english) "Save" else "Speichern")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (english) "Cancel" else "Abbrechen") }
        },
    )
}

@Composable
private fun ThresholdField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    unit: GlucoseUnit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.take(8)) },
        label = { Text(label, maxLines = 1) },
        suffix = { Text(unit.symbol) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}
