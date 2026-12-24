package de.zeitplaner.app.domain.diabetes

import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

data class GlucoseExportRow(
    val timestamp: Long,
    val valueMgDl: Double,
    val note: String,
)

data class ParsedGlucoseCsvRow(
    val timestamp: Long,
    val valueMgDl: Double,
    val note: String,
    val externalId: String,
)

data class GlucoseCsvParseResult(
    val rows: List<ParsedGlucoseCsvRow>,
    val skipped: Int,
    val errors: List<String>,
)

/**
 * CSV export/import for glucose readings.
 *
 * Export format (UTF-8, semicolon separated): `Zeitpunkt;Glukose;Einheit;Notiz`.
 * Import accepts comma, semicolon or tab delimiters, optional header, ISO/German timestamps,
 * separate date/time columns and mg/dL or mmol/L (unit column, value suffix or header unit).
 * Rows without an identifiable unit are skipped instead of guessing, to avoid wrong values.
 */
object GlucoseCsv {
    private const val DELIMITER = ';'
    private const val MAX_ERRORS = 6
    private val EXPORT_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
    private val LOCAL_FORMATS = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE_TIME,
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT),
        DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss", Locale.GERMANY),
        DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale.GERMANY),
        DateTimeFormatter.ofPattern("dd.MM.yyyy'T'HH:mm:ss", Locale.GERMANY),
        DateTimeFormatter.ofPattern("dd.MM.yyyy'T'HH:mm", Locale.GERMANY),
    )
    private val DATE_FORMATS = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.GERMANY),
    )
    private val HEADER_HINTS = listOf(
        "timestamp", "zeitpunkt", "datetime", "datum", "date", "zeit", "time", "glukose", "glucose",
        "blutzucker", "wert", "value", "einheit", "unit", "notiz", "note", "kommentar", "comment",
    )

    fun export(
        rows: List<GlucoseExportRow>,
        unit: GlucoseUnit,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val builder = StringBuilder()
        builder.append("Zeitpunkt;Glukose;Einheit;Notiz\n")
        rows.sortedBy { it.timestamp }.forEach { row ->
            val time = Instant.ofEpochMilli(row.timestamp).atZone(zone).format(EXPORT_TIME_FORMAT)
            val value = when (unit) {
                GlucoseUnit.MG_DL -> row.valueMgDl.roundToLong().toString()
                GlucoseUnit.MMOL_L -> String.format(Locale.US, "%.1f", GlucoseCalculator.toMmolPerLiter(row.valueMgDl))
            }
            builder.append(escape(time)).append(DELIMITER)
                .append(escape(value)).append(DELIMITER)
                .append(unit.symbol).append(DELIMITER)
                .append(escape(row.note.replace('\n', ' ').replace('\r', ' ')))
                .append('\n')
        }
        return builder.toString()
    }

    fun parse(content: String, zone: ZoneId = ZoneId.systemDefault()): GlucoseCsvParseResult {
        val text = content.removePrefix("\uFEFF")
        if (text.isBlank()) return GlucoseCsvParseResult(emptyList(), 0, emptyList())
        val delimiter = detectDelimiter(text)
        val table = splitCsv(text, delimiter).filter { row -> row.any { it.isNotBlank() } }
        if (table.isEmpty()) return GlucoseCsvParseResult(emptyList(), 0, emptyList())

        val hasHeader = looksLikeHeader(table.first(), zone)
        val header = if (hasHeader) table.first() else emptyList()
        val columns = if (hasHeader) mapColumns(header) else Columns()

        val rows = mutableListOf<ParsedGlucoseCsvRow>()
        val errors = mutableListOf<String>()
        var skipped = 0
        var lineNumber = if (hasHeader) 1 else 0

        if (hasHeader && columns.valueCol < 0) {
            return GlucoseCsvParseResult(
                rows = emptyList(),
                skipped = (table.size - 1).coerceAtLeast(0),
                errors = listOf("Spalte für den Glukosewert wurde nicht gefunden."),
            )
        }

        val startIndex = if (hasHeader) 1 else 0
        for (index in startIndex until table.size) {
            lineNumber++
            val row = table[index]
            fun cell(col: Int): String = if (col in row.indices) row[col].trim() else ""

            val valueText = cell(columns.valueCol)
            if (valueText.isBlank()) {
                skipped++
                addError(errors, "Zeile $lineNumber: Glukosewert fehlt.")
                continue
            }
            val numeric = parseNumericValue(valueText)
            if (numeric == null) {
                skipped++
                addError(errors, "Zeile $lineNumber: Glukosewert „$valueText“ ist keine Zahl.")
                continue
            }

            val unit = resolveUnit(
                suffixUnit = detectUnit(valueText),
                columnUnit = if (columns.unitCol >= 0) cell(columns.unitCol) else "",
                headerUnit = columns.headerUnit,
            )
            if (unit == null) {
                skipped++
                addError(errors, "Zeile $lineNumber: Einheit fehlt oder ist unbekannt (mg/dL oder mmol/L).")
                continue
            }

            val timestamp = parseRowTimestamp(columns, ::cell, zone)
            if (timestamp == null) {
                skipped++
                addError(errors, "Zeile $lineNumber: Zeitpunkt konnte nicht gelesen werden.")
                continue
            }

            val mgDl = if (unit == GlucoseUnit.MG_DL) numeric else GlucoseCalculator.toMgDl(numeric)
            if (mgDl !in GlucoseCalculator.MIN_MG_DL..GlucoseCalculator.MAX_MG_DL) {
                skipped++
                addError(errors, "Zeile $lineNumber: Wert liegt außerhalb von 20–600 mg/dL.")
                continue
            }

            val note = if (columns.noteCol >= 0) {
                cell(columns.noteCol).replace('\n', ' ').replace('\r', ' ').take(500)
            } else {
                ""
            }
            rows += ParsedGlucoseCsvRow(
                timestamp = timestamp,
                valueMgDl = mgDl,
                note = note,
                externalId = csvExternalId(timestamp, mgDl, note),
            )
        }
        return GlucoseCsvParseResult(rows, skipped, errors.take(MAX_ERRORS))
    }

    private data class Columns(
        val timestampCol: Int = 0,
        val dateCol: Int = -1,
        val timeCol: Int = -1,
        val valueCol: Int = 1,
        val unitCol: Int = 2,
        val noteCol: Int = 3,
        val headerUnit: GlucoseUnit? = null,
    )

    private fun mapColumns(header: List<String>): Columns {
        var timestampCol = -1
        var dateCol = -1
        var timeCol = -1
        var valueCol = -1
        var unitCol = -1
        var noteCol = -1
        var headerUnit: GlucoseUnit? = null

        header.forEachIndexed { index, raw ->
            val h = raw.trim().lowercase(Locale.ROOT)
            if (h.isEmpty()) return@forEachIndexed
            val hasDateWord = h.contains("datum") || h == "date" || h.startsWith("date ")
            val hasTimeWord = h == "zeit" || h == "time" || h.contains("uhrzeit") || h.contains(" time")
            when {
                h.contains("timestamp") || h.contains("zeitpunkt") || h.contains("datetime") ||
                    (hasDateWord && (h.contains("uhrzeit") || h.contains("zeit") || h.contains("time"))) ->
                    if (timestampCol < 0) timestampCol = index

                hasDateWord -> if (dateCol < 0) dateCol = index
                hasTimeWord || (h.contains("zeit") && !h.contains("zeitpunkt")) -> if (timeCol < 0) timeCol = index
                h.contains("glukose") || h.contains("glucose") || h.contains("blutzucker") ||
                    h == "wert" || h == "value" || h.contains("messwert") || h.contains("reading") ||
                    h.contains("mg/dl") || h.contains("mmol") -> {
                    if (valueCol < 0) {
                        valueCol = index
                        headerUnit = unitFromText(h)
                    }
                }

                h.contains("einheit") || h == "unit" || h.startsWith("unit") || h.contains("einheiten") -> {
                    if (unitCol < 0) unitCol = index
                    headerUnit = headerUnit ?: unitFromText(h)
                }

                h.contains("notiz") || h.contains("note") || h.contains("kommentar") ||
                    h.contains("comment") || h.contains("bemerkung") -> if (noteCol < 0) noteCol = index
            }
        }
        // Header units can also live in the unit column caption like "Einheit (mmol/L)".
        headerUnit = headerUnit ?: unitFromText(header.joinToString(" "))
        if (valueCol < 0) return Columns(timestampCol, dateCol, timeCol, -1, unitCol, noteCol, headerUnit)
        return Columns(timestampCol, dateCol, timeCol, valueCol, unitCol, noteCol, headerUnit)
    }

    private fun resolveUnit(suffixUnit: GlucoseUnit?, columnUnit: String, headerUnit: GlucoseUnit?): GlucoseUnit? {
        if (suffixUnit != null) return suffixUnit
        if (columnUnit.isNotBlank()) return unitFromText(columnUnit)
        return headerUnit
    }

    private fun unitFromText(text: String): GlucoseUnit? {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            lower.contains("mmol") -> GlucoseUnit.MMOL_L
            lower.contains("mg/dl") || lower.contains("mg / dl") || lower.contains("mgdl") -> GlucoseUnit.MG_DL
            else -> null
        }
    }

    private fun detectUnit(text: String): GlucoseUnit? = unitFromText(text)

    private fun parseNumericValue(text: String): Double? {
        val cleaned = buildString {
            for (ch in text) {
                if (ch.isDigit() || ch == '.' || ch == ',' || ch == '-' || ch == '+') append(ch)
            }
        }.replace(',', '.')
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    private fun parseRowTimestamp(columns: Columns, cell: (Int) -> String, zone: ZoneId): Long? {
        val single = if (columns.timestampCol >= 0) cell(columns.timestampCol) else ""
        if (single.isNotBlank()) {
            return parseTimestamp(single, zone)
        }
        val date = if (columns.dateCol >= 0) cell(columns.dateCol) else ""
        val time = if (columns.timeCol >= 0) cell(columns.timeCol) else ""
        if (date.isBlank()) return null
        if (time.isBlank()) return parseTimestamp(date, zone)
        return parseTimestamp("$date $time", zone) ?: parseTimestamp("${date}T$time", zone)
    }

    private fun parseTimestamp(raw: String, zone: ZoneId): Long? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        runCatching { Instant.parse(value) }.getOrNull()?.let { return it.toEpochMilli() }
        runCatching { Instant.parse(value.replace(' ', 'T')) }.getOrNull()?.let { return it.toEpochMilli() }
        runCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }.getOrNull()?.let { return it }
        for (format in LOCAL_FORMATS) {
            runCatching {
                LocalDateTime.parse(value, format).atZone(zone).toInstant().toEpochMilli()
            }.getOrNull()?.let { return it }
        }
        for (format in DATE_FORMATS) {
            runCatching {
                LocalDate.parse(value, format).atStartOfDay(zone).toInstant().toEpochMilli()
            }.getOrNull()?.let { return it }
        }
        return null
    }

    private fun looksLikeHeader(row: List<String>, zone: ZoneId): Boolean {
        val first = row.firstOrNull()?.trim().orEmpty()
        val second = row.getOrNull(1)?.trim().orEmpty()
        // A parseable timestamp in column 0 or a numeric glucose in column 1 proves this is data,
        // even when a note column contains words like "Wert" or "Notiz".
        if (first.isNotEmpty() && parseTimestamp(first, zone) != null) return false
        if (second.isNotEmpty() && parseNumericValue(second) != null) return false
        return row.any { cell ->
            val lower = cell.trim().lowercase(Locale.ROOT)
            lower.isNotEmpty() && HEADER_HINTS.any { hint -> lower.contains(hint) }
        }
    }

    /**
     * Chooses the delimiter by column consistency across several lines. Ties prefer
     * semicolon, then tab, then comma so a TSV with decimal commas is not misread as CSV.
     */
    private fun detectDelimiter(text: String): Char {
        val lines = text.lineSequence().filter { it.isNotBlank() }.take(20).toList()
        if (lines.isEmpty()) return DELIMITER
        val candidates = listOf(';', '\t', ',')
        var best = DELIMITER
        var bestScore = Int.MIN_VALUE
        candidates.forEachIndexed { priority, delimiter ->
            val counts = lines.map { countDelimiterOutsideQuotes(it, delimiter) }
            val hits = counts.count { it > 0 }
            if (hits == 0) return@forEachIndexed
            val consistentHits = counts.filter { it > 0 }.groupingBy { it }.eachCount().values.maxOrNull() ?: 0
            val score = consistentHits * 1000 + hits * 10 + (candidates.size - priority)
            if (score > bestScore) {
                bestScore = score
                best = delimiter
            }
        }
        return best
    }

    private fun countDelimiterOutsideQuotes(line: String, delimiter: Char): Int {
        var count = 0
        var inQuotes = false
        for (ch in line) {
            if (ch == '"') inQuotes = !inQuotes
            else if (!inQuotes && ch == delimiter) count++
        }
        return count
    }

    private fun splitCsv(text: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var index = 0
        while (index < text.length) {
            val ch = text[index]
            when {
                ch == '"' -> {
                    if (inQuotes && index + 1 < text.length && text[index + 1] == '"') {
                        field.append('"')
                        index++
                    } else {
                        inQuotes = !inQuotes
                    }
                }

                ch == delimiter && !inQuotes -> {
                    row.add(field.toString())
                    field.clear()
                }

                (ch == '\n' || ch == '\r') && !inQuotes -> {
                    if (ch == '\r' && index + 1 < text.length && text[index + 1] == '\n') index++
                    row.add(field.toString())
                    field.clear()
                    rows.add(row)
                    row = mutableListOf()
                }

                else -> field.append(ch)
            }
            index++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString())
            rows.add(row)
        }
        return rows
    }

    private fun escape(value: String): String {
        val needsQuotes = value.any { it == DELIMITER || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    private fun addError(errors: MutableList<String>, message: String) {
        if (errors.size < MAX_ERRORS) errors += message
    }

    private fun csvExternalId(timestamp: Long, valueMgDl: Double, note: String): String {
        val payload = "$timestamp|${String.format(Locale.US, "%.3f", valueMgDl)}|$note"
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        return "csv:" + digest.joinToString("") { "%02x".format(it) }
    }
}
