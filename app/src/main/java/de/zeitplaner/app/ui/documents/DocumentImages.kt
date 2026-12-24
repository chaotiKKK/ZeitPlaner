package de.zeitplaner.app.ui.documents

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Loads a stored scan page as a downsampled [ImageBitmap] off the main thread. The original
 * full-resolution JPEG stays untouched on disk; [maxDimension] only limits preview memory use.
 */
@Composable
fun rememberScanImage(fileName: String?, maxDimension: Int = 1200): ImageBitmap? {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(
        initialValue = null,
        fileName,
        maxDimension,
    ) {
        value = if (fileName.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                decodeScanBitmap(
                    file = File(File(context.filesDir, "scans"), fileName),
                    maxDimension = maxDimension,
                )
            }
        }
    }
    return bitmap
}

private fun decodeScanBitmap(file: File, maxDimension: Int): ImageBitmap? {
    if (!file.exists()) return null
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        BitmapFactory.decodeFile(file.absolutePath, options)?.asImageBitmap()
    } catch (_: Throwable) {
        null
    }
}
