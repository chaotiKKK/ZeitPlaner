package de.zeitplaner.app.data.repository

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.room.withTransaction
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import de.zeitplaner.app.data.local.AppDatabase
import de.zeitplaner.app.data.local.DocumentDao
import de.zeitplaner.app.data.local.DocumentEntity
import de.zeitplaner.app.data.local.DocumentPageEntity
import de.zeitplaner.app.domain.documents.DocumentUtils
import de.zeitplaner.app.domain.model.DocumentStatus
import de.zeitplaner.app.domain.model.DocumentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local document archive. Scanned pages are copied byte-for-byte into filesDir/scans, OCR runs
 * on-device with ML Kit Text Recognition (bundled Latin model) and metadata lives in Room.
 */
@Singleton
class DocumentRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val documentDao: DocumentDao,
) {
    val documents: Flow<List<DocumentEntity>> = documentDao.observeDocuments()
    val pages: Flow<List<DocumentPageEntity>> = documentDao.observePages()

    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun getDocument(id: Long): DocumentEntity? = documentDao.getDocument(id)

    suspend fun getPages(documentId: Long): List<DocumentPageEntity> = documentDao.getPages(documentId)

    fun scanFile(fileName: String): File = File(scansDirectory(), fileName)

    /**
     * Copies the scanner/camera images into app-private storage. Each file receives a unique
     * name and keeps its original bytes. Returns the imported page drafts in input order.
     */
    suspend fun importPagesFromUris(uris: List<Uri>): List<DocumentPageEntity> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext emptyList()
        val dir = scansDirectory()
        uris.mapNotNull { uri -> copyUriToScan(uri, dir) }
    }

    /** Recognises Latin text on-device from a stored page. Returns "" when nothing is found. */
    suspend fun recognizeText(fileName: String): String = withContext(Dispatchers.IO) {
        val file = scanFile(fileName)
        if (!file.exists()) return@withContext ""
        try {
            val image = InputImage.fromFilePath(context, Uri.fromFile(file))
            textRecognizer.process(image).await().text
        } catch (_: Throwable) {
            ""
        }
    }

    /**
     * Imports scanned pages, runs OCR, creates a new document with a suggested title and stores
     * document plus pages. Returns the new document id, or null if nothing usable was imported.
     */
    suspend fun createScannedDocument(uris: List<Uri>, now: Long = System.currentTimeMillis()): Long? {
        if (uris.isEmpty()) return null
        val imported = importPagesFromUris(uris)
        if (imported.isEmpty()) return null
        return try {
            val ocrText = DocumentUtils.buildOcrText(imported.map { recognizeText(it.fileName) })
            val stamp = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDateTime()
                .format(DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm", Locale.GERMANY))
            val title = DocumentUtils.guessDocumentTitle(ocrText, "Scan vom $stamp")
            val document = DocumentEntity(
                title = title,
                type = DocumentType.OTHER,
                status = DocumentStatus.NEW,
                ocrText = ocrText,
                createdAt = now,
                updatedAt = now,
            )
            withContext(Dispatchers.IO) {
                database.withTransaction {
                    val id = documentDao.insertDocument(document)
                    imported.forEachIndexed { index, page ->
                        documentDao.insertPage(page.copy(id = 0L, documentId = id, pageIndex = index))
                    }
                    id
                }
            }
        } catch (_: Throwable) {
            imported.forEach { deletePageFile(it.fileName) }
            null
        }
    }

    /**
     * Updates document metadata and synchronises its page list: existing pages keep their ids,
     * new pages (id 0) are inserted, removed pages are deleted from the database and disk.
     */
    suspend fun updateDocumentWithPages(
        document: DocumentEntity,
        pages: List<DocumentPageEntity>,
    ): Boolean = withContext(Dispatchers.IO) {
        val existing = documentDao.getDocument(document.id) ?: return@withContext false
        val existingPages = documentDao.getPages(document.id)
        val keepIds = pages.filter { it.id > 0L }.map { it.id }.toSet()
        val removed = existingPages.filter { it.id !in keepIds }
        try {
            database.withTransaction {
                documentDao.updateDocument(
                    document.copy(createdAt = existing.createdAt, updatedAt = System.currentTimeMillis()),
                )
                pages.forEachIndexed { index, page ->
                    if (page.id > 0L) {
                        documentDao.updatePage(page.copy(documentId = document.id, pageIndex = index))
                    } else {
                        documentDao.insertPage(
                            page.copy(
                                id = 0L,
                                documentId = document.id,
                                pageIndex = index,
                                createdAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                }
                removed.forEach { documentDao.deletePage(it.id) }
            }
        } catch (_: Throwable) {
            return@withContext false
        }
        removed.forEach { deletePageFile(it.fileName) }
        true
    }

    /** Deletes a document, its page rows (cascade) and the stored image files. */
    suspend fun deleteDocument(documentId: Long): Boolean = withContext(Dispatchers.IO) {
        val existing = documentDao.getDocument(documentId) ?: return@withContext false
        val pages = documentDao.getPages(existing.id)
        try {
            database.withTransaction {
                documentDao.deleteDocument(documentId)
            }
        } catch (_: Throwable) {
            return@withContext false
        }
        pages.forEach { deletePageFile(it.fileName) }
        true
    }

    fun deletePageFile(fileName: String) {
        runCatching { scanFile(fileName).delete() }
    }

    private fun scansDirectory(): File =
        File(context.filesDir, "scans").also { if (!it.exists()) it.mkdirs() }

    private fun copyUriToScan(uri: Uri, dir: File): DocumentPageEntity? {
        val fileName = "scan_${UUID.randomUUID()}.jpg"
        val target = File(dir, fileName)
        return try {
            val input = when (uri.scheme?.lowercase(Locale.ROOT)) {
                "file" -> FileInputStream(File(uri.path ?: return null))
                else -> context.contentResolver.openInputStream(uri) ?: return null
            }
            input.use { source ->
                target.outputStream().use { output -> source.copyTo(output) }
            }
            if (target.length() <= 0L) {
                target.delete()
                return null
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(target.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                target.delete()
                return null
            }
            DocumentPageEntity(
                documentId = 0L,
                pageIndex = 0,
                fileName = fileName,
                width = bounds.outWidth,
                height = bounds.outHeight,
            )
        } catch (_: Throwable) {
            target.delete()
            null
        }
    }
}
