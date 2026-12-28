package de.zeitplaner.app.ui.behoerdenpost

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import de.zeitplaner.app.data.repository.AndroidImportSummary
import de.zeitplaner.app.data.repository.AndroidPackageOutcome
import de.zeitplaner.app.data.repository.AndroidSubmission
import de.zeitplaner.app.data.repository.AndroidBankStatement
import de.zeitplaner.app.data.repository.BehoerdenpostRepository
import de.zeitplaner.app.data.repository.BehoerdenpostState
import de.zeitplaner.app.domain.behoerdenpost.ApplicantProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BehoerdenpostUiState(
    val loaded: Boolean = false,
    val profile: ApplicantProfile = ApplicantProfile(),
    val statements: List<AndroidBankStatement> = emptyList(),
    val submissions: List<AndroidSubmission> = emptyList(),
    val autoImport: Boolean = false,
    val bankFolderUri: String = "",
    val bankFolderLabel: String = "",
    val lastScanAt: Long = 0,
    val lastScanImported: Int = 0,
    val busy: Boolean = false,
    val message: String? = null,
    val lastPackage: AndroidPackageOutcome.Success? = null,
)

@HiltViewModel
class BehoerdenpostViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: BehoerdenpostRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(BehoerdenpostUiState())
    val state: StateFlow<BehoerdenpostUiState> = _state.asStateFlow()

    private val english: Boolean
        get() = context.resources.configuration.locales[0].language == "en"

    private fun pick(de: String, en: String): String = if (english) en else de

    init {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repository.autoScanIfEnabled() }
            reload()
            _state.update { it.copy(loaded = true) }
        }
    }

    private fun reload() {
        val loaded: BehoerdenpostState = repository.load()
        _state.update { current ->
            current.copy(
                profile = loaded.profile,
                statements = loaded.statements.sortedByDescending { it.importedAt },
                submissions = loaded.submissions.sortedByDescending { it.createdAt },
                autoImport = loaded.autoImport,
                bankFolderUri = loaded.bankFolderUri,
                bankFolderLabel = loaded.bankFolderLabel,
                lastScanAt = loaded.lastScanAt,
                lastScanImported = loaded.lastScanImported,
            )
        }
    }

    /** Reloads local state and picks up background folder imports (throttled by the repository). */
    fun refreshFromStore() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repository.autoScanIfEnabled() }
            reload()
        }
    }

    fun saveProfile(profile: ApplicantProfile) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveProfile(profile)
            reload()
            _state.update { it.copy(message = pick("Profil gespeichert.", "Profile saved.")) }
        }
    }

    fun setAutoImport(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (enabled && repository.load().bankFolderUri.isBlank()) {
                _state.update { it.copy(message = pick("Bitte zuerst einen Bankordner wählen.", "Please choose a bank folder first.")) }
                return@launch
            }
            repository.setAutoImport(enabled)
            if (enabled) {
                val summary = repository.scanBankFolder(context.contentResolver, force = false)
                reload()
                _state.update {
                    it.copy(
                        message = if (summary.errors.isNotEmpty()) summary.errors.first()
                        else pick(
                            "Automatischer Import aktiv. ${summary.imported} neu importiert.",
                            "Automatic import active. ${summary.imported} newly imported.",
                        ),
                    )
                }
            } else {
                reload()
                _state.update { it.copy(message = pick("Automatischer Import aus.", "Automatic import off.")) }
            }
        }
    }

    fun onFolderPicked(uri: Uri, label: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setBankFolder(uri.toString(), label)
            val summary = repository.scanBankFolder(context.contentResolver, force = true)
            reload()
            _state.update { it.copy(message = summaryMessage(summary, pick("Bankordner gespeichert", "Bank folder saved"))) }
        }
    }

    fun importUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(busy = true) }
            val summary = repository.importFromUris(uris, context.contentResolver)
            reload()
            _state.update { it.copy(busy = false, message = summaryMessage(summary, pick("Import", "Import"))) }
        }
    }

    fun scanNow() {
        viewModelScope.launch(Dispatchers.IO) {
            if (repository.load().bankFolderUri.isBlank()) {
                _state.update { it.copy(message = pick("Bitte zuerst einen Bankordner wählen.", "Please choose a bank folder first.")) }
                return@launch
            }
            _state.update { it.copy(busy = true) }
            val summary = repository.scanBankFolder(context.contentResolver, force = true)
            reload()
            _state.update { it.copy(busy = false, message = summaryMessage(summary, pick("Bankordner geprüft", "Bank folder checked"))) }
        }
    }

    fun deleteStatement(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteStatement(id)
            reload()
            _state.update { it.copy(message = pick("Kontoauszug gelöscht.", "Bank statement deleted.")) }
        }
    }

    fun createPackage(
        profile: ApplicantProfile,
        templateId: String,
        authorityId: String,
        subject: String,
        body: String,
        reference: String,
        statementIds: Collection<Long>,
        extraUris: List<Uri>,
        customName: String,
        customAddress: String,
        customUrl: String,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            if (_state.value.busy) return@launch
            _state.update { it.copy(busy = true) }
            repository.saveProfile(profile)
            val outcome = repository.createPackage(
                resolver = context.contentResolver,
                templateId = templateId,
                authorityId = authorityId,
                subject = subject,
                body = body,
                reference = reference,
                statementIds = statementIds,
                extraUris = extraUris,
                customName = customName,
                customAddress = customAddress,
                customUrl = customUrl,
                english = english,
            )
            reload()
            when (outcome) {
                is AndroidPackageOutcome.Success -> _state.update {
                    it.copy(
                        busy = false,
                        lastPackage = outcome,
                        message = pick("Paket erstellt – Übergabe im offiziellen Kanal ausstehend.", "Package created – handover in the official channel pending."),
                    )
                }
                is AndroidPackageOutcome.Failure -> _state.update {
                    it.copy(busy = false, message = outcome.errors.joinToString(" • "))
                }
            }
        }
    }

    fun markSubmitted(id: Long, submitted: Boolean, reference: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.markSubmitted(id, submitted, reference)
            reload()
            _state.update {
                it.copy(
                    message = if (submitted) pick("Als übermittelt gespeichert.", "Saved as submitted.")
                    else pick("Status auf vorbereitet zurückgesetzt.", "Status reset to prepared."),
                )
            }
        }
    }

    fun clearLastPackage() {
        _state.update { it.copy(lastPackage = null) }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    private fun summaryMessage(summary: AndroidImportSummary, prefix: String): String {
        val parts = buildList {
            add(pick("${summary.imported} neu importiert", "${summary.imported} newly imported"))
            if (summary.duplicates > 0) add(pick("${summary.duplicates} bereits vorhanden", "${summary.duplicates} already present"))
            if (summary.skipped > 0) add(pick("${summary.skipped} übersprungen", "${summary.skipped} skipped"))
        }
        val base = "$prefix: " + parts.joinToString(" · ")
        return if (summary.errors.isNotEmpty()) "$base – ${summary.errors.first()}" else base
    }
}
