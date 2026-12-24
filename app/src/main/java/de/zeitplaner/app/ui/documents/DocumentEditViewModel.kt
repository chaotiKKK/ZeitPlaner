package de.zeitplaner.app.ui.documents

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.zeitplaner.app.data.local.DocumentEntity
import de.zeitplaner.app.data.local.DocumentPageEntity
import de.zeitplaner.app.data.repository.DocumentRepository
import de.zeitplaner.app.domain.documents.DocumentUtils
import de.zeitplaner.app.domain.model.DocumentStatus
import de.zeitplaner.app.domain.model.DocumentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DocumentEditUiState(
    val isLoading: Boolean = true,
    val notFound: Boolean = false,
    val documentId: Long = 0L,
    val title: String = "",
    val type: DocumentType = DocumentType.OTHER,
    val status: DocumentStatus = DocumentStatus.NEW,
    val sender: String = "",
    val recipient: String = "",
    val documentDateEpochDay: Long? = null,
    val dueDateEpochDay: Long? = null,
    val reference: String = "",
    val tagsText: String = "",
    val notes: String = "",
    val ocrText: String = "",
    val pages: List<DocumentPageEntity> = emptyList(),
    val createdAt: Long = 0L,
    val isProcessing: Boolean = false,
    val processingMessage: String? = null,
    val savedSuccessfully: Boolean = false,
    val deleted: Boolean = false,
    val message: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class DocumentEditViewModel @Inject constructor(
    private val repository: DocumentRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(DocumentEditUiState())
    val state: StateFlow<DocumentEditUiState> = _state.asStateFlow()

    private val documentId: Long = savedStateHandle.get<Long>("documentId") ?: -1L

    init {
        viewModelScope.launch {
            val document = if (documentId > 0L) repository.getDocument(documentId) else null
            if (document == null) {
                _state.value = DocumentEditUiState(isLoading = false, notFound = true)
                return@launch
            }
            val pages = repository.getPages(document.id)
            _state.value = DocumentEditUiState(
                isLoading = false,
                documentId = document.id,
                title = document.title,
                type = document.type,
                status = document.status,
                sender = document.sender,
                recipient = document.recipient,
                documentDateEpochDay = document.documentDateEpochDay,
                dueDateEpochDay = document.dueDateEpochDay,
                reference = document.reference,
                tagsText = document.tags.joinToString(", "),
                notes = document.notes,
                ocrText = document.ocrText,
                pages = pages,
                createdAt = document.createdAt,
            )
        }
    }

    private fun edit(transform: (DocumentEditUiState) -> DocumentEditUiState) {
        _state.update { old ->
            if (old.isLoading || old.notFound) old else transform(old).copy(errorMessage = null)
        }
    }

    fun onTitleChange(value: String) = edit { it.copy(title = value.take(140)) }
    fun onTypeChange(value: DocumentType) = edit { it.copy(type = value) }
    fun onStatusChange(value: DocumentStatus) = edit { it.copy(status = value) }
    fun onSenderChange(value: String) = edit { it.copy(sender = value.take(120)) }
    fun onRecipientChange(value: String) = edit { it.copy(recipient = value.take(120)) }
    fun onDocumentDateChange(epochDay: Long?) = edit { it.copy(documentDateEpochDay = epochDay) }
    fun onDueDateChange(epochDay: Long?) = edit { it.copy(dueDateEpochDay = epochDay) }
    fun onReferenceChange(value: String) = edit { it.copy(reference = value.take(120)) }
    fun onTagsChange(value: String) = edit { it.copy(tagsText = value.take(240)) }
    fun onNotesChange(value: String) = edit { it.copy(notes = value.take(4000)) }
    fun onOcrTextChange(value: String) = edit { it.copy(ocrText = value.take(20000)) }

    fun onScanError(message: String) {
        _state.update { it.copy(message = message) }
    }

    /** Adds further scanned pages to the draft, runs OCR and appends the recognised text. */
    fun onScanImages(uris: List<Uri>) {
        val current = _state.value
        if (uris.isEmpty() || current.isProcessing || current.isLoading || current.notFound) return
        viewModelScope.launch {
            var imported: List<DocumentPageEntity> = emptyList()
            _state.update {
                it.copy(
                    isProcessing = true,
                    processingMessage = "Seiten werden gespeichert …",
                    errorMessage = null,
                )
            }
            try {
                imported = repository.importPagesFromUris(uris)
                if (imported.isEmpty()) {
                    _state.update {
                        it.copy(
                            isProcessing = false,
                            processingMessage = null,
                            message = "Die Seiten konnten nicht gespeichert werden. Bitte versuche es erneut.",
                        )
                    }
                    return@launch
                }
                _state.update { it.copy(processingMessage = "Text wird erkannt …") }
                val recognized = DocumentUtils.buildOcrText(imported.map { repository.recognizeText(it.fileName) })
                _state.update { old ->
                    old.copy(
                        pages = old.pages + imported,
                        ocrText = DocumentUtils.appendOcrText(old.ocrText, recognized),
                        isProcessing = false,
                        processingMessage = null,
                        message = if (recognized.isBlank()) {
                            "Seite(n) hinzugefügt."
                        } else {
                            "Seite(n) hinzugefügt und Text erkannt."
                        },
                    )
                }
            } catch (cancelled: CancellationException) {
                imported.forEach { repository.deletePageFile(it.fileName) }
                throw cancelled
            } catch (_: Throwable) {
                imported.forEach { repository.deletePageFile(it.fileName) }
                _state.update {
                    it.copy(
                        isProcessing = false,
                        processingMessage = null,
                        message = "Die Seiten konnten nicht verarbeitet werden.",
                    )
                }
            }
        }
    }

    fun onRemovePage(index: Int) {
        val page = _state.value.pages.getOrNull(index) ?: return
        if (page.id == 0L) {
            // New page not saved yet: remove its file right away.
            repository.deletePageFile(page.fileName)
        }
        edit { old -> old.copy(pages = old.pages.filterIndexed { i, _ -> i != index }) }
    }

    fun onMovePage(index: Int, delta: Int) = edit { old ->
        val target = index + delta
        if (index !in old.pages.indices || target !in old.pages.indices) return@edit old
        val reordered = old.pages.toMutableList()
        val item = reordered.removeAt(index)
        reordered.add(target, item)
        old.copy(pages = reordered.mapIndexed { i, page -> page.copy(pageIndex = i) })
    }

    /** Runs OCR again over all pages currently in the draft and replaces the OCR text. */
    fun runOcrForAllPages() {
        val current = _state.value
        if (current.isProcessing) return
        if (current.pages.isEmpty()) {
            _state.update { it.copy(message = "Keine Seiten vorhanden.") }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isProcessing = true,
                    processingMessage = "Text wird erkannt …",
                    message = null,
                    errorMessage = null,
                )
            }
            try {
                val text = DocumentUtils.buildOcrText(current.pages.map { repository.recognizeText(it.fileName) })
                _state.update {
                    it.copy(
                        ocrText = text,
                        isProcessing = false,
                        processingMessage = null,
                        message = if (text.isBlank()) "Kein Text erkannt." else "Text neu erkannt.",
                    )
                }
            } catch (_: Throwable) {
                _state.update {
                    it.copy(
                        isProcessing = false,
                        processingMessage = null,
                        message = "Texterkennung fehlgeschlagen.",
                    )
                }
            }
        }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    fun save() {
        val s = _state.value
        if (s.isLoading || s.notFound || s.isProcessing) return
        val title = s.title.trim()
        if (title.isEmpty()) {
            setError("Bitte gib dem Dokument einen Titel.")
            return
        }
        val document = DocumentEntity(
            id = s.documentId,
            title = title.take(140),
            type = s.type,
            sender = s.sender.trim().take(120),
            recipient = s.recipient.trim().take(120),
            documentDateEpochDay = s.documentDateEpochDay,
            dueDateEpochDay = s.dueDateEpochDay,
            reference = s.reference.trim().take(120),
            notes = s.notes.trim().take(4000),
            tags = DocumentUtils.parseTags(s.tagsText),
            status = s.status,
            ocrText = s.ocrText.trim().take(20000),
            createdAt = s.createdAt,
            updatedAt = System.currentTimeMillis(),
        )
        val pagesSnapshot = s.pages
        viewModelScope.launch {
            val updated = repository.updateDocumentWithPages(document, pagesSnapshot)
            if (updated) {
                _state.update { it.copy(savedSuccessfully = true, errorMessage = null) }
            } else {
                setError("Das Dokument konnte nicht gespeichert werden.")
            }
        }
    }

    fun delete() {
        val id = _state.value.documentId
        if (id <= 0L) return
        viewModelScope.launch {
            val deleted = repository.deleteDocument(id)
            if (deleted) {
                _state.update { it.copy(deleted = true) }
            } else {
                setError("Das Dokument konnte nicht gelöscht werden.")
            }
        }
    }

    private fun setError(message: String) {
        _state.update { it.copy(errorMessage = message, message = null) }
    }

    override fun onCleared() {
        // Remove files of new pages that were added to the draft but never saved.
        val s = _state.value
        if (!s.savedSuccessfully && !s.deleted) {
            s.pages.filter { it.id == 0L }.forEach { repository.deletePageFile(it.fileName) }
        }
        super.onCleared()
    }
}
