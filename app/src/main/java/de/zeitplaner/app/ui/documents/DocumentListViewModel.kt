package de.zeitplaner.app.ui.documents

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.zeitplaner.app.data.local.DocumentEntity
import de.zeitplaner.app.data.local.DocumentPageEntity
import de.zeitplaner.app.data.repository.DocumentRepository
import de.zeitplaner.app.domain.documents.DocumentDueRules
import de.zeitplaner.app.domain.model.DocumentStatus
import de.zeitplaner.app.ui.util.minuteTicker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

enum class DocumentDueFilter {
    ALL,
    DUE,
    OVERDUE,
}

data class DocumentRow(
    val document: DocumentEntity,
    val pageCount: Int,
    val firstPage: DocumentPageEntity?,
)

data class DocumentListUiState(
    val rows: List<DocumentRow> = emptyList(),
    val query: String = "",
    val statusFilter: DocumentStatus? = null,
    val dueFilter: DocumentDueFilter = DocumentDueFilter.ALL,
    val totalCount: Int = 0,
    val dueCount: Int = 0,
    val overdueCount: Int = 0,
    val todayEpoch: Long = LocalDate.now().toEpochDay(),
    val isProcessing: Boolean = false,
    val processingMessage: String? = null,
)

sealed interface DocumentListEvent {
    data class Message(val text: String) : DocumentListEvent
    data class OpenDocument(val documentId: Long) : DocumentListEvent
}

private data class DocumentFilters(
    val query: String = "",
    val status: DocumentStatus? = null,
    val due: DocumentDueFilter = DocumentDueFilter.ALL,
)

private data class ScanProcessing(
    val active: Boolean = false,
    val message: String? = null,
)

@HiltViewModel
class DocumentListViewModel @Inject constructor(
    private val repository: DocumentRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val filters = MutableStateFlow(
        DocumentFilters(
            due = if (savedStateHandle.get<Int>("due") == 1) DocumentDueFilter.DUE else DocumentDueFilter.ALL,
        ),
    )
    private val processing = MutableStateFlow(ScanProcessing())
    private val _events = MutableSharedFlow<DocumentListEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    val uiState: StateFlow<DocumentListUiState> = combine(
        filters,
        repository.documents,
        repository.pages,
        processing,
        minuteTicker(),
    ) { currentFilters, documents, pages, scan, nowMillis ->
        val pagesByDocument = pages.groupBy { it.documentId }
        val query = currentFilters.query.trim().lowercase()
        val todayEpoch = Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val dueCount = documents.count {
            DocumentDueRules.isActionable(it.dueDateEpochDay, it.status, todayEpoch)
        }
        val overdueCount = documents.count {
            DocumentDueRules.isOverdue(it.dueDateEpochDay, it.status, todayEpoch)
        }
        val rows = documents.asSequence()
            .filter { currentFilters.status == null || it.status == currentFilters.status }
            .filter { document ->
                when (currentFilters.due) {
                    DocumentDueFilter.ALL -> true
                    DocumentDueFilter.DUE ->
                        DocumentDueRules.isActionable(document.dueDateEpochDay, document.status, todayEpoch)

                    DocumentDueFilter.OVERDUE ->
                        DocumentDueRules.isOverdue(document.dueDateEpochDay, document.status, todayEpoch)
                }
            }
            .filter { document -> query.isEmpty() || matches(document, query) }
            .map { document ->
                val documentPages = pagesByDocument[document.id].orEmpty()
                DocumentRow(
                    document = document,
                    pageCount = documentPages.size,
                    firstPage = documentPages.firstOrNull(),
                )
            }
            .toList()
        DocumentListUiState(
            rows = rows,
            query = currentFilters.query,
            statusFilter = currentFilters.status,
            dueFilter = currentFilters.due,
            totalCount = documents.size,
            dueCount = dueCount,
            overdueCount = overdueCount,
            todayEpoch = todayEpoch,
            isProcessing = scan.active,
            processingMessage = scan.message,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DocumentListUiState(),
        )

    fun setQuery(query: String) {
        filters.value = filters.value.copy(query = query.take(120))
    }

    fun setStatusFilter(status: DocumentStatus?) {
        filters.value = filters.value.copy(status = status)
    }

    fun setDueFilter(due: DocumentDueFilter) {
        filters.value = filters.value.copy(due = due)
    }

    fun resetFilters() {
        filters.value = DocumentFilters()
    }

    fun onScanError(message: String) {
        _events.tryEmit(DocumentListEvent.Message(message))
    }

    fun onScanImages(uris: List<Uri>) {
        if (uris.isEmpty() || processing.value.active) return
        viewModelScope.launch {
            processing.value = ScanProcessing(active = true, message = "Scan wird gespeichert und Text erkannt …")
            try {
                val documentId = repository.createScannedDocument(uris)
                if (documentId == null) {
                    _events.tryEmit(
                        DocumentListEvent.Message(
                            "Der Scan konnte nicht gespeichert werden. Bitte versuche es erneut.",
                        ),
                    )
                } else {
                    _events.tryEmit(DocumentListEvent.OpenDocument(documentId))
                }
            } catch (_: Throwable) {
                _events.tryEmit(
                    DocumentListEvent.Message(
                        "Der Scan konnte nicht gespeichert werden. Bitte versuche es erneut.",
                    ),
                )
            } finally {
                processing.value = ScanProcessing()
            }
        }
    }

    private fun matches(document: DocumentEntity, query: String): Boolean {
        if (document.title.lowercase().contains(query)) return true
        if (document.sender.lowercase().contains(query)) return true
        if (document.recipient.lowercase().contains(query)) return true
        if (document.reference.lowercase().contains(query)) return true
        if (document.notes.lowercase().contains(query)) return true
        if (document.ocrText.lowercase().contains(query)) return true
        return document.tags.any { it.lowercase().contains(query) }
    }
}
