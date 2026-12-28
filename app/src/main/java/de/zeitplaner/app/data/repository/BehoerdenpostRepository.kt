package de.zeitplaner.app.data.repository

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import de.zeitplaner.app.domain.behoerdenpost.ApplicationCatalog
import de.zeitplaner.app.domain.behoerdenpost.ApplicantProfile
import de.zeitplaner.app.domain.behoerdenpost.BankStatementParser
import de.zeitplaner.app.domain.behoerdenpost.ContactChannel
import de.zeitplaner.app.domain.behoerdenpost.PackageAttachment
import de.zeitplaner.app.domain.behoerdenpost.PackageBuildResult
import de.zeitplaner.app.domain.behoerdenpost.PackageRequest
import de.zeitplaner.app.domain.behoerdenpost.SubmissionPackageBuilder
import de.zeitplaner.app.domain.behoerdenpost.formatBytes
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

data class AndroidBankStatement(
    val id: Long = 0,
    val fileName: String = "",
    val storedName: String = "",
    val sha256: String = "",
    val format: String = "OTHER",
    val bank: String = "",
    val account: String = "",
    val periodFromEpochDay: Long? = null,
    val periodToEpochDay: Long? = null,
    val transactionCount: Int = 0,
    val creditsCents: Long? = null,
    val debitsCents: Long? = null,
    val currency: String = "EUR",
    val source: String = "MANUAL",
    val importedAt: Long = 0,
    val sizeBytes: Long = 0,
    val warning: String = "",
)

data class AndroidSubmission(
    val id: Long = 0,
    val createdAt: Long = 0,
    val authorityId: String = "",
    val authorityName: String = "",
    val templateId: String = "",
    val subject: String = "",
    val channel: String = "",
    val officialUrl: String = "",
    val packageDir: String = "",
    val pdfPath: String = "",
    val fileNames: List<String> = emptyList(),
    val status: String = "PREPARED",
    val submittedAt: Long? = null,
    val reference: String = "",
)

data class BehoerdenpostState(
    val profile: ApplicantProfile = ApplicantProfile(),
    val statements: List<AndroidBankStatement> = emptyList(),
    val submissions: List<AndroidSubmission> = emptyList(),
    val autoImport: Boolean = false,
    val bankFolderUri: String = "",
    val bankFolderLabel: String = "",
    val lastScanAt: Long = 0,
    val lastScanImported: Int = 0,
)

data class AndroidImportSummary(
    val imported: Int = 0,
    val duplicates: Int = 0,
    val skipped: Int = 0,
    val errors: List<String> = emptyList(),
)

sealed interface AndroidPackageOutcome {
    data class Success(
        val log: AndroidSubmission,
        val packageDir: String,
        val pdfPath: String,
        val instructions: List<String>,
        val warnings: List<String>,
    ) : AndroidPackageOutcome

    data class Failure(val errors: List<String>) : AndroidPackageOutcome
}

/**
 * Local storage for authority mail on Android: SharedPreferences metadata and private files
 * under filesDir/behoerdenpost. No network access and no bank credentials. "Automatic" means
 * rescanning a user-selected SAF folder for new bank exports while the app is in use.
 */
@Singleton
class BehoerdenpostRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val rootDir: File get() = File(context.filesDir, "behoerdenpost")
    private val statementsDir: File get() = File(rootDir, "kontoauszuege")
    private val packagesDir: File get() = File(rootDir, "ausgang")

    @Synchronized
    fun load(): BehoerdenpostState {
        val profileJson = runCatching { JSONObject(prefs.getString(KEY_PROFILE, "{}") ?: "{}") }.getOrDefault(JSONObject())
        val profile = ApplicantProfile(
            fullName = profileJson.optString("fullName"),
            street = profileJson.optString("street"),
            postalCode = profileJson.optString("postalCode"),
            city = profileJson.optString("city").ifBlank { "Wiesbaden" },
            email = profileJson.optString("email"),
            phone = profileJson.optString("phone"),
            place = profileJson.optString("place").ifBlank { profileJson.optString("city").ifBlank { "Wiesbaden" } },
        )
        return BehoerdenpostState(
            profile = profile,
            statements = parseStatements(prefs.getString(KEY_STATEMENTS, "[]") ?: "[]"),
            submissions = parseSubmissions(prefs.getString(KEY_SUBMISSIONS, "[]") ?: "[]"),
            autoImport = prefs.getBoolean(KEY_AUTO_IMPORT, false),
            bankFolderUri = prefs.getString(KEY_FOLDER_URI, "") ?: "",
            bankFolderLabel = prefs.getString(KEY_FOLDER_LABEL, "") ?: "",
            lastScanAt = prefs.getLong(KEY_LAST_SCAN, 0L),
            lastScanImported = prefs.getInt(KEY_LAST_SCAN_IMPORTED, 0),
        )
    }

    @Synchronized
    fun saveProfile(profile: ApplicantProfile) {
        val json = JSONObject()
            .put("fullName", profile.fullName.trim().take(140))
            .put("street", profile.street.trim().take(140))
            .put("postalCode", profile.postalCode.trim().take(20))
            .put("city", profile.city.trim().take(80))
            .put("email", profile.email.trim().take(140))
            .put("phone", profile.phone.trim().take(60))
            .put("place", profile.place.trim().take(80))
        prefs.edit().putString(KEY_PROFILE, json.toString()).apply()
    }

    @Synchronized
    fun setAutoImport(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_IMPORT, enabled).apply()
    }

    @Synchronized
    fun setBankFolder(uri: String, label: String) {
        prefs.edit()
            .putString(KEY_FOLDER_URI, uri)
            .putString(KEY_FOLDER_LABEL, label.take(200))
            .putBoolean(KEY_AUTO_IMPORT, true)
            .apply()
    }

    @Synchronized
    fun importFromUris(
        uris: List<Uri>,
        resolver: ContentResolver,
        source: String = "MANUAL",
        now: Long = System.currentTimeMillis(),
    ): AndroidImportSummary {
        if (uris.isEmpty()) return AndroidImportSummary()
        val state = load()
        val statements = state.statements.toMutableList()
        val hashes = statements.mapTo(mutableSetOf()) { it.sha256 }
        var nextId = maxId(state)
        var imported = 0
        var duplicates = 0
        var skipped = 0
        val errors = mutableListOf<String>()
        for (uri in uris) {
            val rawName = displayName(resolver, uri)
            val name = withExtensionFromMime(rawName, resolver.getType(uri))
            try {
                if (!BankStatementParser.isSupported(name)) {
                    skipped++
                    errors += "$name: Dateityp wird nicht unterstützt."
                    continue
                }
                val bytes = readLimited(resolver, uri, SubmissionPackageBuilder.MAX_ATTACHMENT_BYTES)
                if (bytes == null || bytes.isEmpty()) {
                    skipped++
                    errors += "$name: Datei ist leer oder größer als 25 MB."
                    continue
                }
                val hash = sha256Hex(bytes)
                if (hash in hashes) {
                    duplicates++
                    continue
                }
                val safeName = SubmissionPackageBuilder.sanitizeFileName(name)
                val storedName = "${hash.take(16)}_$safeName"
                statementsDir.mkdirs()
                File(statementsDir, storedName).writeBytes(bytes)
                val parsed = BankStatementParser.parse(safeName, bytes)
                statements += AndroidBankStatement(
                    id = nextId++,
                    fileName = safeName,
                    storedName = storedName,
                    sha256 = hash,
                    format = parsed.format.name,
                    bank = parsed.bank,
                    account = parsed.account,
                    periodFromEpochDay = parsed.periodFromEpochDay,
                    periodToEpochDay = parsed.periodToEpochDay,
                    transactionCount = parsed.transactionCount,
                    creditsCents = parsed.creditsCents,
                    debitsCents = parsed.debitsCents,
                    currency = parsed.currency,
                    source = source,
                    importedAt = now,
                    sizeBytes = bytes.size.toLong(),
                    warning = parsed.warnings.joinToString(" "),
                )
                hashes += hash
                imported++
            } catch (error: Exception) {
                skipped++
                errors += "$name: ${error.message ?: error.javaClass.simpleName}"
            }
        }
        if (imported > 0) prefs.edit().putString(KEY_STATEMENTS, statementsToJson(statements)).apply()
        return AndroidImportSummary(imported, duplicates, skipped, errors)
    }

    @Synchronized
    fun scanBankFolder(
        resolver: ContentResolver,
        force: Boolean = true,
        now: Long = System.currentTimeMillis(),
    ): AndroidImportSummary {
        val state = load()
        if (!force && !state.autoImport) return AndroidImportSummary()
        if (state.bankFolderUri.isBlank()) return AndroidImportSummary()
        val treeUri = runCatching { Uri.parse(state.bankFolderUri) }.getOrNull()
            ?: return AndroidImportSummary(skipped = 1, errors = listOf("Bankordner ist ungültig."))
        val files = mutableListOf<Pair<String, Uri>>()
        try {
            collectDocuments(resolver, treeUri, DocumentsContract.getTreeDocumentId(treeUri), depth = 0, out = files, limit = 500)
        } catch (error: Exception) {
            return AndroidImportSummary(skipped = 1, errors = listOf("Bankordner konnte nicht gelesen werden: ${error.message ?: error.javaClass.simpleName}"))
        }
        val summary = importFromUris(files.map { it.second }, resolver, "FOLDER", now)
        prefs.edit()
            .putLong(KEY_LAST_SCAN, now)
            .putInt(KEY_LAST_SCAN_IMPORTED, summary.imported)
            .apply()
        return summary
    }

    /** Called when the app comes to the foreground; throttled to at most once per minute. */
    fun autoScanIfEnabled(now: Long = System.currentTimeMillis()): AndroidImportSummary =
        autoScanIfEnabled(context.contentResolver, now)

    @Synchronized
    fun autoScanIfEnabled(resolver: ContentResolver, now: Long = System.currentTimeMillis()): AndroidImportSummary {
        val state = load()
        if (!state.autoImport || state.bankFolderUri.isBlank()) return AndroidImportSummary()
        if (state.lastScanAt > 0 && now - state.lastScanAt < 60_000L) return AndroidImportSummary()
        return scanBankFolder(resolver, force = false, now = now)
    }

    @Synchronized
    fun deleteStatement(id: Long) {
        val state = load()
        val statement = state.statements.firstOrNull { it.id == id } ?: return
        runCatching { File(statementsDir, statement.storedName).delete() }
        val remaining = state.statements.filterNot { it.id == id }
        prefs.edit().putString(KEY_STATEMENTS, statementsToJson(remaining)).apply()
    }

    fun statementFile(statement: AndroidBankStatement): File = File(statementsDir, statement.storedName)

    @Synchronized
    fun createPackage(
        resolver: ContentResolver,
        templateId: String,
        authorityId: String,
        subject: String,
        body: String,
        reference: String,
        statementIds: Collection<Long>,
        extraUris: List<Uri> = emptyList(),
        customName: String = "",
        customAddress: String = "",
        customUrl: String = "",
        english: Boolean = false,
        now: Long = System.currentTimeMillis(),
        dateEpochDay: Long = LocalDate.now().toEpochDay(),
    ): AndroidPackageOutcome {
        val state = load()
        val template = ApplicationCatalog.template(templateId)
        val catalogAuthority = ApplicationCatalog.authority(authorityId)
        val isCustom = catalogAuthority.id == "custom"
        val authorityName = if (isCustom) customName.trim() else catalogAuthority.name
        val authorityAddress = if (isCustom) customAddress.trim() else catalogAuthority.address
        val channel = if (isCustom) ContactChannel.CUSTOM else catalogAuthority.channel
        val officialUrl = when {
            isCustom -> customUrl.trim()
            catalogAuthority.id == template.authorityId -> ApplicationCatalog.officialUrlFor(template, catalogAuthority)
            else -> catalogAuthority.url
        }
        val selected = statementIds.distinct().mapNotNull { id -> state.statements.firstOrNull { it.id == id } }
        val attachments = mutableListOf<PackageAttachment>()
        val metadata = mutableListOf<String>()
        val errors = mutableListOf<String>()
        for (statement in selected) {
            val file = statementFile(statement)
            if (!file.isFile) {
                errors += "${statement.fileName}: gespeicherte Datei fehlt."
                continue
            }
            val bytes = try {
                file.readBytes()
            } catch (e: Exception) {
                errors += "${statement.fileName}: ${e.message ?: "Datei nicht lesbar"}"
                continue
            }
            attachments += PackageAttachment(statement.fileName, bytes, if (english) "Bank statement" else "Kontoauszug")
            val period = periodText(statement)
            val details = buildList {
                if (statement.bank.isNotBlank()) add(statement.bank)
                if (statement.account.isNotBlank()) add(statement.account)
                if (period.isNotBlank()) add(period)
                if (statement.transactionCount > 0) add(if (english) "${statement.transactionCount} transactions" else "${statement.transactionCount} Buchungen")
                add(formatBytes(statement.sizeBytes))
            }.joinToString(" · ")
            metadata += "${statement.fileName}: $details"
        }
        val extras = mutableListOf<PackageAttachment>()
        for (uri in extraUris) {
            val rawName = displayName(resolver, uri)
            val name = withExtensionFromMime(rawName, resolver.getType(uri))
            try {
                val bytes = readLimited(resolver, uri, SubmissionPackageBuilder.MAX_ATTACHMENT_BYTES)
                if (bytes == null || bytes.isEmpty()) {
                    errors += "$name: Datei ist leer oder größer als 25 MB."
                } else {
                    extras += PackageAttachment(name, bytes, if (english) "Attachment" else "Anlage")
                }
            } catch (error: Exception) {
                errors += "$name: ${error.message ?: error.javaClass.simpleName}"
            }
        }
        if (errors.isNotEmpty()) return AndroidPackageOutcome.Failure(errors)
        val request = PackageRequest(
            profile = state.profile,
            authorityName = authorityName,
            authorityAddress = authorityAddress,
            channel = channel,
            officialUrl = officialUrl,
            templateTitle = if (english) template.titleEn else template.titleDe,
            subject = subject.trim(),
            reference = reference.trim(),
            body = body.trim(),
            place = state.profile.place.ifBlank { state.profile.city },
            dateEpochDay = dateEpochDay,
            statements = attachments,
            extraAttachments = extras,
            statementMetadata = metadata,
            english = english,
        )
        val built = when (val result = SubmissionPackageBuilder.build(request)) {
            is PackageBuildResult.Failure -> return AndroidPackageOutcome.Failure(result.errors)
            is PackageBuildResult.Success -> result.pkg
        }
        return try {
            val id = maxId(state) + 1
            val stamp = LocalDateTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
            val packageDir = File(packagesDir, "${stamp}_${template.id}_$id")
            if (!packageDir.exists() && !packageDir.mkdirs()) {
                return AndroidPackageOutcome.Failure(listOf("Paketordner konnte nicht angelegt werden."))
            }
            val pdfFile = File(packageDir, built.letterFileName)
            pdfFile.writeBytes(built.letterPdf)
            for (attachment in built.attachments) {
                File(packageDir, attachment.fileName).writeBytes(attachment.bytes)
            }
            File(packageDir, built.manifestFileName).writeText(built.manifestText, Charsets.UTF_8)
            val log = AndroidSubmission(
                id = id,
                createdAt = now,
                authorityId = catalogAuthority.id,
                authorityName = authorityName,
                templateId = template.id,
                subject = subject.trim(),
                channel = channel.name,
                officialUrl = built.officialUrl,
                packageDir = packageDir.absolutePath,
                pdfPath = pdfFile.absolutePath,
                fileNames = listOf(built.letterFileName) + built.attachments.map { it.fileName } + built.manifestFileName,
                status = "PREPARED",
            )
            prefs.edit().putString(KEY_SUBMISSIONS, submissionsToJson(state.submissions + log)).apply()
            AndroidPackageOutcome.Success(log, packageDir.absolutePath, pdfFile.absolutePath, built.instructions, built.warnings)
        } catch (error: Exception) {
            AndroidPackageOutcome.Failure(listOf("Paket konnte nicht gespeichert werden: ${error.message ?: error.javaClass.simpleName}"))
        }
    }

    @Synchronized
    fun markSubmitted(id: Long, submitted: Boolean, reference: String, now: Long = System.currentTimeMillis()) {
        val state = load()
        val existing = state.submissions.firstOrNull { it.id == id } ?: return
        val updated = existing.copy(
            status = if (submitted) "SUBMITTED" else "PREPARED",
            submittedAt = if (submitted) existing.submittedAt ?: now else null,
            reference = reference.trim().take(160),
        )
        prefs.edit().putString(KEY_SUBMISSIONS, submissionsToJson(state.submissions.map { if (it.id == id) updated else it })).apply()
    }

    fun packageFile(submission: AndroidSubmission, fileName: String): File = File(submission.packageDir, fileName)

    private fun displayName(resolver: ContentResolver, uri: Uri): String {
        val fromQuery = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        return fromQuery?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "kontoauszug"
    }

    private fun withExtensionFromMime(name: String, mime: String?): String {
        if (name.substringAfterLast('.', "").isNotBlank()) return name
        val ext = when (mime?.lowercase()) {
            "application/pdf" -> "pdf"
            "text/csv", "text/comma-separated-values" -> "csv"
            "application/xml", "text/xml" -> "xml"
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "application/msword" -> "doc"
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "docx"
            "text/plain" -> "txt"
            else -> return name
        }
        return "$name.$ext"
    }

    private fun readLimited(resolver: ContentResolver, uri: Uri, maxBytes: Long): ByteArray? {
        resolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) return null
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        } ?: return null
    }

    private fun collectDocuments(
        resolver: ContentResolver,
        treeUri: Uri,
        documentId: String,
        depth: Int,
        out: MutableList<Pair<String, Uri>>,
        limit: Int,
    ) {
        if (out.size >= limit || depth > 2) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext() && out.size < limit) {
                val childId = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: continue
                val mime = cursor.getString(2).orEmpty()
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    collectDocuments(resolver, treeUri, childId, depth + 1, out, limit)
                } else if (BankStatementParser.isSupported(withExtensionFromMime(name, mime))) {
                    out += name to DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                }
            }
        }
    }

    private fun maxId(state: BehoerdenpostState): Long =
        maxOf(
            state.statements.maxOfOrNull { it.id } ?: 0L,
            state.submissions.maxOfOrNull { it.id } ?: 0L,
        )

    private fun periodText(statement: AndroidBankStatement): String {
        val from = statement.periodFromEpochDay
        val to = statement.periodToEpochDay
        return when {
            from != null && to != null && from == to -> formatGermanDate(from)
            from != null && to != null -> "${formatGermanDate(from)} – ${formatGermanDate(to)}"
            from != null -> "ab ${formatGermanDate(from)}"
            to != null -> "bis ${formatGermanDate(to)}"
            else -> ""
        }
    }

    private fun formatGermanDate(epochDay: Long): String {
        val date = LocalDate.ofEpochDay(epochDay)
        return "%02d.%02d.%04d".format(date.dayOfMonth, date.monthValue, date.year)
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }

    // ---------------------------------------------------------------------------------------------
    // JSON persistence helpers
    // ---------------------------------------------------------------------------------------------

    private fun parseStatements(raw: String): List<AndroidBankStatement> {
        val array = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        val result = mutableListOf<AndroidBankStatement>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            result += AndroidBankStatement(
                id = obj.optLong("id"),
                fileName = obj.optString("fileName"),
                storedName = obj.optString("storedName"),
                sha256 = obj.optString("sha256"),
                format = obj.optString("format", "OTHER"),
                bank = obj.optString("bank"),
                account = obj.optString("account"),
                periodFromEpochDay = obj.optNullableLong("periodFromEpochDay"),
                periodToEpochDay = obj.optNullableLong("periodToEpochDay"),
                transactionCount = obj.optInt("transactionCount"),
                creditsCents = obj.optNullableLong("creditsCents"),
                debitsCents = obj.optNullableLong("debitsCents"),
                currency = obj.optString("currency", "EUR"),
                source = obj.optString("source", "MANUAL"),
                importedAt = obj.optLong("importedAt"),
                sizeBytes = obj.optLong("sizeBytes"),
                warning = obj.optString("warning"),
            )
        }
        return result
    }

    private fun statementsToJson(list: List<AndroidBankStatement>): String {
        val array = JSONArray()
        for (item in list) {
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("fileName", item.fileName)
                    .put("storedName", item.storedName)
                    .put("sha256", item.sha256)
                    .put("format", item.format)
                    .put("bank", item.bank)
                    .put("account", item.account)
                    .put("periodFromEpochDay", item.periodFromEpochDay ?: JSONObject.NULL)
                    .put("periodToEpochDay", item.periodToEpochDay ?: JSONObject.NULL)
                    .put("transactionCount", item.transactionCount)
                    .put("creditsCents", item.creditsCents ?: JSONObject.NULL)
                    .put("debitsCents", item.debitsCents ?: JSONObject.NULL)
                    .put("currency", item.currency)
                    .put("source", item.source)
                    .put("importedAt", item.importedAt)
                    .put("sizeBytes", item.sizeBytes)
                    .put("warning", item.warning),
            )
        }
        return array.toString()
    }

    private fun parseSubmissions(raw: String): List<AndroidSubmission> {
        val array = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        val result = mutableListOf<AndroidSubmission>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val files = mutableListOf<String>()
            obj.optJSONArray("fileNames")?.let { names ->
                for (j in 0 until names.length()) files += names.optString(j)
            }
            result += AndroidSubmission(
                id = obj.optLong("id"),
                createdAt = obj.optLong("createdAt"),
                authorityId = obj.optString("authorityId"),
                authorityName = obj.optString("authorityName"),
                templateId = obj.optString("templateId"),
                subject = obj.optString("subject"),
                channel = obj.optString("channel"),
                officialUrl = obj.optString("officialUrl"),
                packageDir = obj.optString("packageDir"),
                pdfPath = obj.optString("pdfPath"),
                fileNames = files,
                status = obj.optString("status", "PREPARED"),
                submittedAt = obj.optNullableLong("submittedAt"),
                reference = obj.optString("reference"),
            )
        }
        return result
    }

    private fun submissionsToJson(list: List<AndroidSubmission>): String {
        val array = JSONArray()
        for (item in list) {
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("createdAt", item.createdAt)
                    .put("authorityId", item.authorityId)
                    .put("authorityName", item.authorityName)
                    .put("templateId", item.templateId)
                    .put("subject", item.subject)
                    .put("channel", item.channel)
                    .put("officialUrl", item.officialUrl)
                    .put("packageDir", item.packageDir)
                    .put("pdfPath", item.pdfPath)
                    .put("fileNames", JSONArray(item.fileNames))
                    .put("status", item.status)
                    .put("submittedAt", item.submittedAt ?: JSONObject.NULL)
                    .put("reference", item.reference),
            )
        }
        return array.toString()
    }

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (!has(key) || isNull(key)) null else optLong(key)

    companion object {
        private const val PREFS_NAME = "zeitplaner_behoerdenpost"
        private const val KEY_PROFILE = "profile"
        private const val KEY_STATEMENTS = "statements"
        private const val KEY_SUBMISSIONS = "submissions"
        private const val KEY_AUTO_IMPORT = "auto_import"
        private const val KEY_FOLDER_URI = "bank_folder_uri"
        private const val KEY_FOLDER_LABEL = "bank_folder_label"
        private const val KEY_LAST_SCAN = "last_scan_at"
        private const val KEY_LAST_SCAN_IMPORTED = "last_scan_imported"
    }
}
