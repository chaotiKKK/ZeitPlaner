package de.zeitplaner.app.ui.documents

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import de.zeitplaner.app.ui.util.tr
import java.io.File

/**
 * Returns a lambda that starts the on-device ML Kit Document Scanner (camera capture with edge
 * detection, perspective correction, rotation and filters). If Google Play services or the
 * scanner module is unavailable, the system camera app is used as a fallback for single photos.
 *
 * No CAMERA permission is required in the app manifest: the scanner UI runs in Google Play
 * services and the fallback uses the system camera intent with a FileProvider URI.
 */
@Composable
fun rememberDocumentScanStarter(
    onImages: (List<Uri>) -> Unit,
    onError: (String) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    val errorCamera = tr(
        "Die Kamera konnte nicht geöffnet werden.",
        "The camera could not be opened.",
    )
    val errorEmpty = tr(
        "Es wurden keine Seiten aufgenommen.",
        "No pages were captured.",
    )
    val errorFailed = tr(
        "Der Scan ist fehlgeschlagen. Bitte versuche es erneut.",
        "The scan failed. Please try again.",
    )

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (success && file != null && file.exists() && file.length() > 0L) {
            onImages(listOf(Uri.fromFile(file)))
        } else {
            file?.delete()
        }
    }

    val scannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val scanResult: GmsDocumentScanningResult? = result.data?.let { data ->
                GmsDocumentScanningResult.fromActivityResultIntent(data)
            }
            val uris = scanResult?.pages?.mapNotNull { page -> page.imageUri } ?: emptyList()
            if (uris.isNotEmpty()) onImages(uris) else onError(errorEmpty)
        } else if (result.resultCode != Activity.RESULT_CANCELED) {
            onError(errorFailed)
        }
    }

    val launchCameraFallback: () -> Unit = {
        try {
            val dir = File(context.cacheDir, "scanner").apply { mkdirs() }
            val file = File(dir, "photo_${System.currentTimeMillis()}.jpg")
            pendingCameraFile = file
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            cameraLauncher.launch(uri)
        } catch (_: Throwable) {
            pendingCameraFile = null
            onError(errorCamera)
        }
    }

    return {
        val hostActivity = activity
        if (hostActivity == null) {
            launchCameraFallback()
        } else {
            try {
                val options = GmsDocumentScannerOptions.Builder()
                    .setGalleryImportAllowed(true)
                    .setPageLimit(20)
                    .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                    .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                    .build()
                GmsDocumentScanning.getClient(options)
                    .getStartScanIntent(hostActivity)
                    .addOnSuccessListener { intentSender ->
                        try {
                            scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                        } catch (_: Throwable) {
                            launchCameraFallback()
                        }
                    }
                    .addOnFailureListener {
                        launchCameraFallback()
                    }
            } catch (_: Throwable) {
                launchCameraFallback()
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
