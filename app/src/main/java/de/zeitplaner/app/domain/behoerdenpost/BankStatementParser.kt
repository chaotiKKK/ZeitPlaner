package de.zeitplaner.app.domain.behoerdenpost

import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.w3c.dom.NodeList

/**
 * Local, read-only extraction of metadata from bank statement files. Original files are never
 * modified or uploaded. PDFs and images are kept as attachments; their period is inferred from
 * the file name because reliable text extraction needs OCR or bank-specific layouts.
 */
object BankStatementParser {

    val SUPPORTED_EXTENSIONS: Set<String> = setOf(
        "pdf", "jpg", "jpeg", "png", "doc", "docx", "csv", "xml", "mt940", "sta", "txt",
    )

    private val bankNames = listOf(
        "Taunus Sparkasse", "Berliner Sparkasse", "Sparkasse", "Volksbank", "Raiffeisenbank", "ING",
        "DKB", "Commerzbank", "Deutsche Bank", "Postbank", "HypoVereinsbank", "N26", "Santander",
        "Targobank", "Consorsbank", "Norisbank", "Naspa",
    )
    private val monthYearRegex = Regex("(?<!\\d)(20\\d{2})\\s*[-_./]?\\s*(0[1-9]|1[0-2])(?!\\d)")
    private val monthYearAltRegex = Regex("(?<!\\d)(0[1-9]|1[0-2])\\s*[-_.]\\s*(20\\d{2})(?!\\d)")

    fun extensionOf(fileName: String): String =
        fileName.substringAfterLast('.', "").lowercase().take(12)

    fun isSupported(fileName: String): Boolean = extensionOf(fileName) in SUPPORTED_EXTENSIONS

    fun parse(fileName: String, bytes: ByteArray): StatementSummary {
        val extension = extensionOf(fileName)
        val filePeriod = periodFromFileName(fileName)
        val fileBank = bankFromFileName(fileName)
        return try {
            when (extension) {
                "xml" -> parseCamt(fileName, bytes, filePeriod, fileBank)
                "mt940", "sta" -> parseMt940(fileName, bytes, filePeriod, fileBank)
                "csv" -> parseCsv(fileName, bytes, filePeriod, fileBank)
                "txt" -> if (looksLikeMt940(bytes)) parseMt940(fileName, bytes, filePeriod, fileBank) else fallback(fileName, extension, filePeriod, fileBank)
                else -> fallback(fileName, extension, filePeriod, fileBank)
            }
        } catch (error: Throwable) {
            fallback(fileName, extension, filePeriod, fileBank).copy(
                warnings = listOf("Datei konnte nicht automatisch gelesen werden: ${error.message ?: error.javaClass.simpleName}"),
            )
        }
    }

    fun periodFromFileName(fileName: String): Pair<Long, Long>? {
        val clean = fileName.substringBeforeLast('.', fileName)
        monthYearRegex.find(clean)?.let { match ->
            val year = match.groupValues[1].toIntOrNull() ?: return@let
            val month = match.groupValues[2].toIntOrNull() ?: return@let
            return monthPeriod(year, month)
        }
        monthYearAltRegex.find(clean)?.let { match ->
            val month = match.groupValues[1].toIntOrNull() ?: return@let
            val year = match.groupValues[2].toIntOrNull() ?: return@let
            return monthPeriod(year, month)
        }
        return null
    }

    private fun monthPeriod(year: Int, month: Int): Pair<Long, Long>? = runCatching {
        val ym = YearMonth.of(year, month)
        ym.atDay(1).toEpochDay() to ym.atEndOfMonth().toEpochDay()
    }.getOrNull()

    fun bankFromFileName(fileName: String): String {
        val lower = fileName.lowercase().replace('_', ' ').replace('-', ' ')
        return bankNames.firstOrNull { lower.contains(it.lowercase()) }.orEmpty()
    }

    private fun fallback(
        fileName: String,
        extension: String,
        filePeriod: Pair<Long, Long>?,
        fileBank: String,
    ): StatementSummary {
        val format = when (extension) {
            "pdf" -> StatementFormat.PDF
            "jpg", "jpeg", "png" -> StatementFormat.IMAGE
            "doc", "docx" -> StatementFormat.DOCUMENT
            "csv" -> StatementFormat.CSV
            "xml" -> StatementFormat.CAMT_053
            else -> StatementFormat.OTHER
        }
        val warnings = when (format) {
            StatementFormat.PDF, StatementFormat.IMAGE, StatementFormat.DOCUMENT ->
                if (filePeriod == null) listOf("Kein Zeitraum im Dateinamen erkannt (z. B. Kontoauszug_2026-05.pdf).") else emptyList()
            else -> listOf("Zeitraum aus Dateinamen übernommen.")
        }
        return StatementSummary(
            format = format,
            bank = fileBank,
            periodFromEpochDay = filePeriod?.first,
            periodToEpochDay = filePeriod?.second,
            warnings = warnings,
        )
    }

    // ---------------------------------------------------------------------------------------------
    // CAMT.053
    // ---------------------------------------------------------------------------------------------

    private fun parseCamt(fileName: String, bytes: ByteArray, filePeriod: Pair<Long, Long>?, fileBank: String): StatementSummary {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        runCatching { factory.setAttribute("http://javax.xml.XMLConstants/property/accessExternalDTD", "") }
        runCatching { factory.setAttribute("http://javax.xml.XMLConstants/property/accessExternalSchema", "") }
        factory.isExpandEntityReferences = false
        val document = factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        val statements = document.getElementsByTagNameNS("*", "Stmt").elements()
        if (statements.isEmpty()) {
            return fallback(fileName, "xml", filePeriod, fileBank).copy(
                format = StatementFormat.CAMT_053,
                warnings = listOf("Keine CAMT.053-Umsätze erkannt; Datei wird trotzdem als Anlage verwendet."),
            )
        }
        var account = ""
        var bank = ""
        var count = 0
        var credits = 0L
        var debits = 0L
        var currency = "EUR"
        val dates = mutableListOf<Long>()
        for (statement in statements) {
            val acct = statement.firstDescendant("Acct")
            if (acct != null) {
                if (account.isBlank()) {
                    account = acct.descendants("IBAN").firstOrNull()?.textContent?.trim().orEmpty().ifBlank {
                        acct.firstDescendant("Id")?.textContent?.trim().orEmpty()
                    }
                }
                if (bank.isBlank()) {
                    val fin = acct.firstDescendant("FinInstnId")
                    bank = fin?.firstDescendant("Nm")?.textContent?.trim().orEmpty()
                        .ifBlank { fin?.firstDescendant("BIC")?.textContent?.trim().orEmpty() }
                }
            }
            val entries = statement.descendants("Ntry")
            for (entry in entries) {
                val amountElement = entry.childElements("Amt").firstOrNull() ?: continue
                val amount = amountElement.textContent.trim().toBigDecimalOrNull() ?: continue
                val cents = amount.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
                val indicator = entry.childElements("CdtDbtInd").firstOrNull()?.textContent?.trim()?.uppercase().orEmpty()
                if (indicator == "DBIT") debits += cents else credits += cents
                count++
                val ccy = amountElement.getAttribute("Ccy").trim()
                if (ccy.length == 3) currency = ccy.uppercase()
                val date = entry.firstDescendant("BookgDt")?.let { booking ->
                    booking.firstDescendant("Dt")?.textContent?.trim()?.takeIf { it.isNotBlank() }
                        ?: booking.firstDescendant("DtTm")?.textContent?.trim()?.take(10)
                } ?: entry.firstDescendant("RltdDt")?.let { related ->
                    related.firstDescendant("Dt")?.textContent?.trim()?.takeIf { it.isNotBlank() }
                        ?: related.firstDescendant("DtTm")?.textContent?.trim()?.take(10)
                }
                parseIsoDate(date)?.let { dates += it.toEpochDay() }
            }
            if (dates.isEmpty()) {
                val created = statement.firstDescendant("CreDtTm")?.textContent?.trim()?.take(10)
                    ?: statement.firstDescendant("StmtDtTm")?.textContent?.trim()?.take(10)
                parseIsoDate(created)?.let { dates += it.toEpochDay() }
            }
        }
        val warnings = mutableListOf<String>()
        if (count == 0) warnings += "Keine Buchungen in der CAMT.053-Datei gefunden."
        if (bank.isBlank()) bank = fileBank
        if (dates.isEmpty() && filePeriod != null) {
            dates += filePeriod.first
            dates += filePeriod.second
        }
        return StatementSummary(
            format = StatementFormat.CAMT_053,
            bank = bank,
            account = account,
            periodFromEpochDay = dates.minOrNull(),
            periodToEpochDay = dates.maxOrNull(),
            transactionCount = count,
            creditsCents = credits,
            debitsCents = debits,
            currency = currency,
            warnings = warnings,
        )
    }

    // ---------------------------------------------------------------------------------------------
    // MT940
    // ---------------------------------------------------------------------------------------------

    private fun looksLikeMt940(bytes: ByteArray): Boolean {
        val text = decodeBankText(bytes).take(4000)
        return text.contains(":20:") && (text.contains(":60F:") || text.contains(":60M:") || text.contains(":61:"))
    }

    private fun parseMt940(fileName: String, bytes: ByteArray, filePeriod: Pair<Long, Long>?, fileBank: String): StatementSummary {
        val text = decodeBankText(bytes)
        if (!text.contains(":61:") && !text.contains(":60F:") && !text.contains(":60M:")) {
            return fallback(fileName, "txt", filePeriod, fileBank).copy(
                format = StatementFormat.MT940,
                warnings = listOf("Keine MT940-Felder erkannt; Datei wird als Anlage verwendet."),
            )
        }
        var account = ""
        var currency = "EUR"
        var count = 0
        var credits = 0L
        var debits = 0L
        val dates = mutableListOf<Long>()
        val tagRegex = Regex(":(\\d{2}[A-Z]?):(.*?)(?=:\\d{2}[A-Z]?:|\\z)", RegexOption.DOT_MATCHES_ALL)
        val tags = tagRegex.findAll(text).map { it.groupValues[1] to it.groupValues[2] }.toList()
        val dateRegex = Regex("^([CD])(\\d{6})([A-Z]{3})")
        val txRegex = Regex("^(\\d{6})(\\d{4})?(RC|RD|C|D)([0-9]+,[0-9]*)")
        for ((tag, rawValue) in tags) {
            val value = rawValue.trim()
            when (tag) {
                "25" -> if (account.isBlank()) {
                    account = Regex("[A-Z]{2}\\d{2}[A-Z0-9]{10,30}").find(value)?.value ?: value.lineSequence().firstOrNull().orEmpty().trim().take(60)
                }
                "60F", "60M", "62F", "62M" -> {
                    val match = dateRegex.find(value) ?: continue
                    currency = match.groupValues[3]
                    parseYyMmDd(match.groupValues[2])?.let { dates += it.toEpochDay() }
                }
                "61" -> {
                    val firstLine = value.lineSequence().firstOrNull().orEmpty().trim()
                    val match = txRegex.find(firstLine) ?: continue
                    parseYyMmDd(match.groupValues[1])?.let { dates += it.toEpochDay() }
                    val amount = match.groupValues[4].replace(',', '.').toBigDecimalOrNull() ?: continue
                    val cents = amount.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
                    // In :61:, C/RC means credit and D/RD means debit.
                    val marker = match.groupValues[3]
                    if (marker == "C" || marker == "RC") credits += cents else debits += cents
                    count++
                }
            }
        }
        val warnings = mutableListOf<String>()
        if (count == 0) warnings += "Keine Buchungen in der MT940-Datei gefunden."
        if (dates.isEmpty() && filePeriod != null) {
            dates += filePeriod.first
            dates += filePeriod.second
        }
        return StatementSummary(
            format = StatementFormat.MT940,
            bank = fileBank,
            account = account,
            periodFromEpochDay = dates.minOrNull(),
            periodToEpochDay = dates.maxOrNull(),
            transactionCount = count,
            creditsCents = credits,
            debitsCents = debits,
            currency = currency,
            warnings = warnings,
        )
    }

    private fun parseYyMmDd(value: String): LocalDate? = runCatching {
        val yy = value.substring(0, 2).toInt()
        val mm = value.substring(2, 4).toInt()
        val dd = value.substring(4, 6).toInt()
        val year = if (yy >= 70) 1900 + yy else 2000 + yy
        LocalDate.of(year, mm, dd)
    }.getOrNull()

    // ---------------------------------------------------------------------------------------------
    // CSV exports
    // ---------------------------------------------------------------------------------------------

    private fun parseCsv(fileName: String, bytes: ByteArray, filePeriod: Pair<Long, Long>?, fileBank: String): StatementSummary {
        val text = decodeBankText(bytes).removePrefix("\uFEFF")
        val lines = text.lineSequence().filter { it.isNotBlank() }.take(25000).toList()
        if (lines.isEmpty()) {
            return fallback(fileName, "csv", filePeriod, fileBank).copy(format = StatementFormat.CSV, warnings = listOf("CSV-Datei ist leer."))
        }
        val delimiter = listOf(';', '\t', ',').maxByOrNull { d -> lines.first().count { it == d } } ?: ';'
        val rows = lines.map { parseCsvLine(it, delimiter) }
        val headerIndex = rows.take(20).indexOfFirst { row ->
            val normalized = row.map { normalizeHeader(it) }
            normalized.any { it.contains("buchungstag") || it == "datum" || it == "date" || it.contains("buchungsdatum") } &&
                normalized.any { it.contains("betrag") || it.contains("umsatz") || it.contains("amount") }
        }
        if (headerIndex < 0) {
            return fallback(fileName, "csv", filePeriod, fileBank).copy(
                format = StatementFormat.CSV,
                warnings = listOf("CSV-Spalten (Datum/Betrag) nicht erkannt; Datei wird als Anlage verwendet."),
            )
        }
        val header = rows[headerIndex].map { normalizeHeader(it) }
        val dateIdx = header.indexOfFirst {
            it == "buchungstag" || it == "buchungsdatum" || it == "datum" || it == "valuta" || it == "date" || it == "bookingdate"
        }
        val amountIdx = header.indexOfFirst { it == "betrag" || it == "umsatz" || it == "amount" || it.startsWith("betrag") || it.startsWith("umsatz") }
        val currencyIdx = header.indexOfFirst { it == "währung" || it == "waehrung" || it == "currency" }
        var count = 0
        var credits = 0L
        var debits = 0L
        var currency = "EUR"
        val dates = mutableListOf<Long>()
        for (row in rows.drop(headerIndex + 1)) {
            val amountCents = row.getOrNull(amountIdx)?.let(::parseAmountToCents) ?: continue
            val date = row.getOrNull(dateIdx)?.let(::parseCsvDate)
            if (date != null) dates += date.toEpochDay()
            if (amountCents >= 0) credits += amountCents else debits += -amountCents
            row.getOrNull(currencyIdx)?.trim()?.takeIf { it.length == 3 && it.all(Char::isLetter) }?.let { currency = it.uppercase() }
            count++
        }
        val warnings = mutableListOf<String>()
        if (count == 0) warnings += "Keine Beträge in der CSV-Datei gefunden."
        if (dates.isEmpty() && filePeriod != null) {
            dates += filePeriod.first
            dates += filePeriod.second
        }
        return StatementSummary(
            format = StatementFormat.CSV,
            bank = fileBank,
            account = "",
            periodFromEpochDay = dates.minOrNull(),
            periodToEpochDay = dates.maxOrNull(),
            transactionCount = count,
            creditsCents = credits,
            debitsCents = debits,
            currency = currency,
            warnings = warnings,
        )
    }

    private fun parseCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '"') {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    current.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            } else if (c == delimiter && !inQuotes) {
                result += current.toString()
                current.clear()
            } else {
                current.append(c)
            }
            i++
        }
        result += current.toString()
        return result
    }

    private fun normalizeHeader(value: String): String =
        value.trim().lowercase().replace("\u00A0", " ").replace(" ", "").replace("_", "").replace("-", "")

    internal fun parseAmountToCents(raw: String): Long? {
        var s = raw.trim().replace("\u00A0", "").replace(" ", "").replace("€", "").replace("EUR", "", ignoreCase = true)
        if (s.isEmpty()) return null
        var negative = false
        if (s.startsWith("-")) {
            negative = true
            s = s.substring(1)
        } else if (s.startsWith("+")) {
            s = s.substring(1)
        }
        if (s.endsWith("S") || s.endsWith("H")) s = s.dropLast(1)
        if (s.isEmpty()) return null
        val lastComma = s.lastIndexOf(',')
        val lastDot = s.lastIndexOf('.')
        s = when {
            lastComma >= 0 && lastDot >= 0 -> if (lastComma > lastDot) s.replace(".", "").replace(',', '.') else s.replace(",", "")
            lastComma >= 0 -> {
                val digitsAfter = s.length - lastComma - 1
                if (digitsAfter in 1..2) s.replace(',', '.') else s.replace(",", "")
            }
            lastDot >= 0 -> {
                val digitsAfter = s.length - lastDot - 1
                if (digitsAfter == 3 && s.substringBefore('.').length in 1..3) s.replace(".", "") else s
            }
            else -> s
        }
        val value = s.toBigDecimalOrNull() ?: return null
        val cents = value.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
        return if (negative) -cents else cents
    }

    private fun parseCsvDate(raw: String): LocalDate? {
        val value = raw.trim().take(10)
        if (value.isEmpty()) return null
        val patterns = listOf(
            DateTimeFormatter.ofPattern("dd.MM.yyyy"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("dd.MM.yy"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd"),
        )
        for (pattern in patterns) {
            try {
                return LocalDate.parse(value, pattern)
            } catch (_: DateTimeParseException) {
                // try next
            }
        }
        return null
    }

    private fun parseIsoDate(raw: String?): LocalDate? {
        val value = raw?.trim()?.take(10).orEmpty()
        if (value.isEmpty()) return null
        return runCatching { LocalDate.parse(value) }.getOrNull()
    }

    private fun decodeBankText(bytes: ByteArray): String {
        val utf8 = String(bytes, StandardCharsets.UTF_8)
        if ('\uFFFD' !in utf8) return utf8
        return runCatching { String(bytes, StandardCharsets.ISO_8859_1) }.getOrDefault(utf8)
    }

    // ---------------------------------------------------------------------------------------------
    // DOM helpers
    // ---------------------------------------------------------------------------------------------

    private fun NodeList.elements(): List<Element> {
        val list = ArrayList<Element>(length)
        for (i in 0 until length) {
            val node = item(i)
            if (node is Element) list += node
        }
        return list
    }

    private fun Element.childElements(name: String): List<Element> {
        val list = mutableListOf<Element>()
        val children = childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node is Element && localNameOf(node).equals(name, ignoreCase = false)) list += node
        }
        return list
    }

    private fun Element.descendants(name: String): List<Element> {
        val list = mutableListOf<Element>()
        fun walk(node: Node) {
            val children = node.childNodes
            for (i in 0 until children.length) {
                val child = children.item(i)
                if (child is Element) {
                    if (localNameOf(child) == name) list += child
                    walk(child)
                }
            }
        }
        walk(this)
        return list
    }

    private fun Element.firstDescendant(name: String): Element? {
        fun walk(node: Node): Element? {
            val children = node.childNodes
            for (i in 0 until children.length) {
                val child = children.item(i)
                if (child is Element) {
                    if (localNameOf(child) == name) return child
                    val found = walk(child)
                    if (found != null) return found
                }
            }
            return null
        }
        return walk(this)
    }

    private fun localNameOf(element: Element): String = element.localName ?: element.nodeName.substringAfter(':')
}
