package de.zeitplaner.app.ui.diabetes

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.zeitplaner.app.ui.theme.ZeitPlanerTheme
import de.zeitplaner.app.ui.util.tr

/**
 * Privacy rationale shown by Health Connect when the user taps the permission info of ZeitPlaner
 * (pre-Android 14 entry point and Android 14+ permission usage screen).
 */
class HealthConnectRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ZeitPlanerTheme {
                HealthConnectRationaleContent(onClose = { finish() })
            }
        }
    }
}

@Composable
private fun HealthConnectRationaleContent(onClose: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = tr(
                    "Health Connect – Datenschutz & Zweck",
                    "Health Connect – privacy & purpose",
                ),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Paragraph(
                tr(
                    "ZeitPlaner liest mit deiner Erlaubnis Blutzuckerwerte aus Health Connect, die deine Sensor- oder Glukose-App dort ablegt. " +
                        "So kannst du deine Werte lokal auswerten und optional Schwellenwert-Alarme erhalten.",
                    "With your permission, ZeitPlaner reads blood glucose values from Health Connect that your sensor or glucose app stores there. " +
                        "This lets you review your readings locally and optionally receive threshold alarms.",
                ),
            )
            Paragraph(
                tr(
                    "Gelesen wird ausschließlich der Datentyp Blutzucker (Blood Glucose). ZeitPlaner schreibt keine Daten in Health Connect und greift nicht direkt per Bluetooth auf Sensoren zu.",
                    "Only the blood glucose data type is read. ZeitPlaner does not write any data to Health Connect and does not access sensors directly via Bluetooth.",
                ),
            )
            Paragraph(
                tr(
                    "Alle gelesenen Werte bleiben lokal auf diesem Gerät. Es gibt keine Cloud, kein Konto und keine Internet-Berechtigung; nichts wird an ZeitPlaner-Server oder Dritte übertragen.",
                    "All read values stay local on this device. There is no cloud, no account and no internet permission; nothing is sent to ZeitPlaner servers or third parties.",
                ),
            )
            Paragraph(
                tr(
                    "Optional kannst du zusätzlich erlauben, dass Health Connect im Hintergrund gelesen wird. Dann prüft ZeitPlaner etwa alle 15 Minuten auf neue Werte, solange das System die Aufgabe ausführt. Du kannst die Berechtigungen jederzeit in Health Connect widerrufen.",
                    "Optionally, you can also allow background reads from Health Connect. ZeitPlaner then checks for new values about every 15 minutes while the system runs the job. You can revoke the permissions in Health Connect at any time.",
                ),
            )
            Paragraph(
                tr(
                    "ZeitPlaner ist kein Medizinprodukt. Alarme ersetzen kein zugelassenes CGM-/Sensor-Alarmsystem und keine ärztliche Beratung und hängen von verfügbaren, synchronisierten Daten ab.",
                    "ZeitPlaner is not a medical device. Alarms do not replace a certified CGM/sensor alarm system or medical advice and depend on available, synced data.",
                ),
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onClose,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(tr("Schließen", "Close"))
            }
        }
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
