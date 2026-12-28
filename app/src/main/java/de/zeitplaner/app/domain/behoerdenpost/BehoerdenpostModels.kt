package de.zeitplaner.app.domain.behoerdenpost

/**
 * Shared domain model for the authority mail ("Amtspost") feature. It stays free of Android
 * dependencies so the Android app and the Windows app use the same catalog, parsers and PDF
 * generation. No class in this package sends data over the network.
 */

enum class ContactChannel {
    WIESBADEN_DIGITAL_MAILBOX,
    ONLINE_SERVICE,
    MEIN_JUSTIZPOSTFACH,
    EBO,
    BUNDID_POSTFACH,
    OFFICIAL_WEBSITE,
    CUSTOM,
}

fun ContactChannel.labelDe(): String = when (this) {
    ContactChannel.WIESBADEN_DIGITAL_MAILBOX -> "Digitaler Briefkasten Wiesbaden"
    ContactChannel.ONLINE_SERVICE -> "Offizieller Online-Dienst"
    ContactChannel.MEIN_JUSTIZPOSTFACH -> "Mein Justizpostfach (MJP)"
    ContactChannel.EBO -> "Eigenes eBO-Postfach"
    ContactChannel.BUNDID_POSTFACH -> "BundID-Postfach"
    ContactChannel.OFFICIAL_WEBSITE -> "Offizielle Behörden-Website"
    ContactChannel.CUSTOM -> "Eigener offizieller Kanal"
}

fun ContactChannel.labelEn(): String = when (this) {
    ContactChannel.WIESBADEN_DIGITAL_MAILBOX -> "Wiesbaden digital mailbox"
    ContactChannel.ONLINE_SERVICE -> "Official online service"
    ContactChannel.MEIN_JUSTIZPOSTFACH -> "Mein Justizpostfach (MJP)"
    ContactChannel.EBO -> "Own eBO mailbox"
    ContactChannel.BUNDID_POSTFACH -> "BundID mailbox"
    ContactChannel.OFFICIAL_WEBSITE -> "Official authority website"
    ContactChannel.CUSTOM -> "Own official channel"
}

fun ContactChannel.instructionDe(): String = when (this) {
    ContactChannel.WIESBADEN_DIGITAL_MAILBOX ->
        "Automatischer Versand nicht möglich: Der Digitale Briefkasten Wiesbaden ist ein Webformular ohne öffentliche Schnittstelle. " +
            "1) PDF und Anlagen prüfen. 2) Digitalen Briefkasten öffnen und Amt/Bereich auswählen. " +
            "3) Absenderdaten eingeben, Datenschutzhinweis bestätigen und Dateien hochladen. 4) Im Portal absenden. " +
            "5) Den Versand hier mit Datum und Referenz als übermittelt eintragen."
    ContactChannel.ONLINE_SERVICE ->
        "Automatischer Versand nicht möglich: Der Online-Dienst ist ein Behördenformular. " +
            "1) Offiziellen Online-Dienst öffnen. 2) Angaben übertragen und dort absenden (oft mit BundID/Online-Ausweis). " +
            "3) Erzeugtes Schreiben und Anlagen nur hochladen, wenn der Dienst es vorsieht. " +
            "4) Den Versand hier als übermittelt eintragen."
    ContactChannel.MEIN_JUSTIZPOSTFACH ->
        "Automatischer Versand nicht möglich: Mein Justizpostfach (MJP) ist ein persönliches Postfach mit BundID. " +
            "1) Paket speichern. 2) In Mein Justizpostfach anmelden, Empfänger auswählen, Schreiben und Anlagen anhängen und absenden. " +
            "3) Den Versand hier als übermittelt eintragen. Eine qualifizierte Signatur ist nicht erforderlich; der volle Name am Ende des Schreibens bleibt nötig."
    ContactChannel.EBO ->
        "Automatischer Versand nicht möglich: Das besondere elektronische Bürger- und Organisationenpostfach (eBO) braucht eine kostenpflichtige Sende- und Empfangssoftware. " +
            "Paket in dieser Software an den passenden Empfänger senden und hier als übermittelt eintragen."
    ContactChannel.BUNDID_POSTFACH ->
        "Automatischer Versand nicht möglich: Das BundID-Postfach dient vor allem dem Empfang von Bescheiden und Antworten in laufenden Verfahren. " +
            "Paket nur hochladen, wenn die Behörde es in deinem Verfahren anbietet; danach hier als übermittelt eintragen."
    ContactChannel.OFFICIAL_WEBSITE, ContactChannel.CUSTOM ->
        "Automatischer Versand nicht möglich: ZeitPlaner kennt keinen offenen Uploadweg zu dieser Stelle. " +
            "Nutze den offiziellen sicheren Kanal der Behörde (Online-Dienst, Digitaler Briefkasten, MJP/eBO oder Post). " +
            "Kontoauszüge nicht unverschlüsselt per E-Mail senden, außer die Behörde erlaubt es ausdrücklich. Danach hier als übermittelt eintragen."
}

fun ContactChannel.instructionEn(): String = when (this) {
    ContactChannel.WIESBADEN_DIGITAL_MAILBOX ->
        "Automatic sending is not possible: the Wiesbaden digital mailbox is a web form without a public interface. " +
            "1) Review the PDF and attachments. 2) Open the digital mailbox and choose office/area. " +
            "3) Enter sender data, confirm the privacy notice and upload files. 4) Submit in the portal. " +
            "5) Record the submission here with date and reference."
    ContactChannel.ONLINE_SERVICE ->
        "Automatic sending is not possible: the online service is an authority form. " +
            "1) Open the official online service. 2) Copy the details and submit there (often BundID/online ID required). " +
            "3) Upload the generated letter and attachments only if the service asks for them. " +
            "4) Record the submission here as submitted."
    ContactChannel.MEIN_JUSTIZPOSTFACH ->
        "Automatic sending is not possible: Mein Justizpostfach (MJP) is a personal mailbox with BundID. " +
            "1) Save the package. 2) Sign in to MJP, choose the recipient, attach letter and files and send. " +
            "3) Record the submission here. No qualified signature is required; the full name at the end of the letter is still needed."
    ContactChannel.EBO ->
        "Automatic sending is not possible: the special electronic citizen mailbox (eBO) needs paid sending software. " +
            "Send the package from that software and record the submission here."
    ContactChannel.BUNDID_POSTFACH ->
        "Automatic sending is not possible: the BundID mailbox mainly receives decisions and replies in running procedures. " +
            "Upload the package only if the authority offers it in your procedure, then record it here."
    ContactChannel.OFFICIAL_WEBSITE, ContactChannel.CUSTOM ->
        "Automatic sending is not possible: ZeitPlaner has no open upload route to this office. " +
            "Use the official secure channel (online service, digital mailbox, MJP/eBO or post). " +
            "Do not send bank statements by unencrypted email unless the authority explicitly allows it. Record the submission here."
}

const val BEHOERDENPOST_DISCLAIMER_DE =
    "ZeitPlaner übermittelt Anträge und Kontoauszüge nicht automatisch an Behörden. Der Digitale Briefkasten Wiesbaden und die übrigen amtlichen Kanäle sind Webportale ohne öffentliche Upload-Schnittstelle für Dritte. ZeitPlaner erstellt das Schreiben und das Übergabepaket und öffnet den offiziellen Kanal; prüfen, absenden und als übermittelt markieren musst du selbst."

const val BEHOERDENPOST_DISCLAIMER_EN =
    "ZeitPlaner does not send applications or bank statements to authorities automatically. The Wiesbaden digital mailbox and the other official channels are web portals without a public upload interface for third parties. ZeitPlaner creates the letter and handover package and opens the official channel; you must review, submit and mark it as submitted yourself."

const val WIESBADEN_DIGITAL_MAILBOX_URL =
    "https://stadtverwaltung.wiesbaden.de:8443/civ.public/start.html?oe=00.00.WI&mode=cc&cc_key=DigitalerBriefkasten"

data class Authority(
    val id: String,
    val name: String,
    val nameEn: String,
    val category: String,
    val channel: ContactChannel,
    val url: String,
    val address: String = "",
    val notesDe: String = "",
    val notesEn: String = "",
)

data class ApplicationTemplate(
    val id: String,
    val titleDe: String,
    val titleEn: String,
    val descriptionDe: String,
    val descriptionEn: String,
    val authorityId: String,
    val subjectDe: String,
    val subjectEn: String,
    val bodyDe: String,
    val bodyEn: String,
    val requiredDocumentsDe: List<String> = emptyList(),
    val requiredDocumentsEn: List<String> = emptyList(),
    val officialUrl: String = "",
    val legalNoteDe: String = "",
    val legalNoteEn: String = "",
)

data class ApplicantProfile(
    val fullName: String = "",
    val street: String = "",
    val postalCode: String = "",
    val city: String = "Wiesbaden",
    val email: String = "",
    val phone: String = "",
    val place: String = "Wiesbaden",
) {
    val addressLine: String get() = listOf(postalCode.trim(), city.trim()).filter { it.isNotEmpty() }.joinToString(" ")
    val isComplete: Boolean get() = fullName.isNotBlank() && street.isNotBlank() && postalCode.isNotBlank() && city.isNotBlank()
}

enum class StatementFormat(val labelDe: String, val labelEn: String) {
    PDF("PDF", "PDF"),
    CAMT_053("CAMT.053 (XML)", "CAMT.053 (XML)"),
    MT940("MT940", "MT940"),
    CSV("CSV", "CSV"),
    IMAGE("Bild", "Image"),
    DOCUMENT("Dokument", "Document"),
    OTHER("Datei", "File"),
}

data class StatementSummary(
    val format: StatementFormat = StatementFormat.OTHER,
    val bank: String = "",
    val account: String = "",
    val periodFromEpochDay: Long? = null,
    val periodToEpochDay: Long? = null,
    val transactionCount: Int = 0,
    val creditsCents: Long? = null,
    val debitsCents: Long? = null,
    val currency: String = "EUR",
    val warnings: List<String> = emptyList(),
) {
    val periodText: String
        get() {
            val from = periodFromEpochDay
            val to = periodToEpochDay
            return when {
                from != null && to != null && from == to -> de.zeitplaner.app.domain.behoerdenpost.formatGermanDate(from)
                from != null && to != null -> "${formatGermanDate(from)} – ${formatGermanDate(to)}"
                from != null -> "ab ${formatGermanDate(from)}"
                to != null -> "bis ${formatGermanDate(to)}"
                else -> ""
            }
        }
}

data class PackageAttachment(
    val fileName: String,
    val bytes: ByteArray,
    val label: String = "",
)

data class PackageRequest(
    val profile: ApplicantProfile,
    val authorityName: String,
    val authorityAddress: String,
    val channel: ContactChannel,
    val officialUrl: String,
    val templateTitle: String,
    val subject: String,
    val reference: String,
    val body: String,
    val place: String,
    val dateEpochDay: Long,
    val statements: List<PackageAttachment> = emptyList(),
    val extraAttachments: List<PackageAttachment> = emptyList(),
    val statementMetadata: List<String> = emptyList(),
    val english: Boolean = false,
)

data class GeneratedPackage(
    val letterFileName: String,
    val letterPdf: ByteArray,
    val attachments: List<PackageAttachment>,
    val manifestFileName: String,
    val manifestText: String,
    val instructions: List<String>,
    val warnings: List<String>,
    val officialUrl: String,
    val totalBytes: Long,
)

sealed interface PackageBuildResult {
    data class Success(val pkg: GeneratedPackage) : PackageBuildResult
    data class Failure(val errors: List<String>) : PackageBuildResult
}

internal fun formatGermanDate(epochDay: Long): String {
    val date = java.time.LocalDate.ofEpochDay(epochDay)
    return "%02d.%02d.%04d".format(date.dayOfMonth, date.monthValue, date.year)
}

internal fun formatIsoDate(epochDay: Long): String = java.time.LocalDate.ofEpochDay(epochDay).toString()

internal fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(java.util.Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(java.util.Locale.ROOT, "%.1f KB", bytes / 1024.0)
    else -> "$bytes Bytes"
}

internal fun formatAmount(cents: Long, currency: String): String {
    val value = cents / 100.0
    return String.format(java.util.Locale.GERMANY, "%.2f %s", value, currency)
}
