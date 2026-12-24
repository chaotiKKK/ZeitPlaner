package de.zeitplaner.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.zeitplaner.app.ui.util.formatDate
import de.zeitplaner.app.ui.util.formatTimeOfDay
import de.zeitplaner.app.ui.util.tr
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerField(
    label: String,
    minuteOfDay: Int,
    onMinuteChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var showDialog by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = { showDialog = true },
        enabled = enabled,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Icon(Icons.Outlined.Schedule, contentDescription = null)
        Text(
            text = "$label: ${formatTimeOfDay(minuteOfDay)}",
            modifier = Modifier.padding(start = 8.dp),
        )
    }
    if (showDialog) {
        val state = rememberTimePickerState(
            initialHour = (minuteOfDay / 60).coerceIn(0, 23),
            initialMinute = (minuteOfDay % 60).coerceIn(0, 59),
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(label) },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = state)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onMinuteChange(state.hour * 60 + state.minute)
                    showDialog = false
                }) { Text(tr("Übernehmen", "Apply")) }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text(tr("Abbrechen", "Cancel")) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerField(
    label: String,
    epochDay: Long,
    onEpochDayChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var showDialog by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = { showDialog = true },
        enabled = enabled,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
        Text(
            text = "$label: ${formatDate(LocalDate.ofEpochDay(epochDay))}",
            modifier = Modifier.padding(start = 8.dp),
        )
    }
    if (showDialog) {
        val state = rememberDatePickerState(initialSelectedDateMillis = epochDay * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { showDialog = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        val day = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                        onEpochDayChange(day)
                    }
                    showDialog = false
                }) { Text(tr("Übernehmen", "Apply")) }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text(tr("Abbrechen", "Cancel")) }
            },
        ) {
            DatePicker(state = state)
        }
    }
}

/** Date field that can be empty; a tap adds today's date and an X clears it again. */
@Composable
fun OptionalDatePickerField(
    label: String,
    epochDay: Long?,
    onEpochDayChange: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (epochDay == null) {
        OutlinedButton(
            onClick = { onEpochDayChange(LocalDate.now().toEpochDay()) },
            enabled = enabled,
            modifier = modifier,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
            Text(
                text = "$label: ${tr("hinzufügen", "add")}",
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    } else {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DatePickerField(
                label = label,
                epochDay = epochDay,
                onEpochDayChange = { onEpochDayChange(it) },
                enabled = enabled,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { onEpochDayChange(null) },
                enabled = enabled,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = tr("$label entfernen", "Remove $label"))
            }
        }
    }
}
