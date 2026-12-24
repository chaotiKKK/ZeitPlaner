package de.zeitplaner.app.ui.voice

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.zeitplaner.app.ui.util.tr

/**
 * Starts the system speech recognizer (de-DE) and falls back to a text dialog when speech
 * recognition is unavailable on the device. The recognized text goes to [onResult].
 */
@Composable
fun VoiceInputButton(
    prompt: String,
    fallbackHint: String,
    onResult: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    var showFallback by remember { mutableStateOf(false) }
    var fallbackInput by remember { mutableStateOf("") }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (result.resultCode == Activity.RESULT_OK && !text.isNullOrBlank()) {
            onResult(text)
        } else if (result.resultCode != Activity.RESULT_CANCELED) {
            fallbackInput = ""
            showFallback = true
        }
    }

    val startRecognition: () -> Unit = {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "de-DE")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "de-DE")
                putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            if (intent.resolveActivity(context.packageManager) == null) {
                fallbackInput = ""
                showFallback = true
            } else {
                launcher.launch(intent)
            }
        } catch (_: ActivityNotFoundException) {
            fallbackInput = ""
            showFallback = true
        } catch (_: Throwable) {
            fallbackInput = ""
            showFallback = true
        }
    }

    if (label != null) {
        FilledTonalButton(onClick = startRecognition, enabled = enabled, modifier = modifier) {
            Icon(Icons.Rounded.Mic, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(label)
        }
    } else {
        FilledTonalIconButton(onClick = startRecognition, enabled = enabled, modifier = modifier) {
            Icon(Icons.Rounded.Mic, contentDescription = prompt)
        }
    }

    if (showFallback) {
        AlertDialog(
            onDismissRequest = { showFallback = false },
            title = { Text(prompt) },
            text = {
                Column {
                    Text(
                        text = tr(
                            "Die Spracherkennung ist auf diesem Gerät nicht verfügbar. Tippe den Befehl stattdessen ein.",
                            "Speech recognition is not available on this device. Type the command instead.",
                        ),
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = fallbackInput,
                        onValueChange = { fallbackInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(fallbackHint) },
                        minLines = 2,
                        maxLines = 4,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val text = fallbackInput.trim()
                        if (text.isNotEmpty()) {
                            showFallback = false
                            onResult(text)
                        }
                    },
                    enabled = fallbackInput.isNotBlank(),
                ) { Text(tr("Übernehmen", "Apply")) }
            },
            dismissButton = {
                TextButton(onClick = { showFallback = false }) { Text(tr("Abbrechen", "Cancel")) }
            },
        )
    }
}

