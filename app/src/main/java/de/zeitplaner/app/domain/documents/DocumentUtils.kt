package de.zeitplaner.app.domain.documents

/** Pure helpers for scanned documents: title suggestion, tag parsing and OCR text merging. */
object DocumentUtils {
    const val MAX_TITLE_LENGTH = 80
    private val whitespace = Regex("\\s+")

    /**
     * Suggests a readable title from the first line of recognised text that contains at least
     * three letters or digits. Returns [fallbackTitle] when the OCR text has no usable line.
     */
    fun guessDocumentTitle(ocrText: String, fallbackTitle: String): String {
        val line = ocrText.lineSequence()
            .map { it.replace(whitespace, " ").trim() }
            .firstOrNull { candidate ->
                candidate.length >= 3 && candidate.count { it.isLetterOrDigit() } >= 3
            }
            ?: return fallbackTitle
        return line.take(MAX_TITLE_LENGTH).trim().ifEmpty { fallbackTitle }
    }

    /** Parses comma, semicolon or line separated tags, removes leading # and de-duplicates. */
    fun parseTags(raw: String): List<String> {
        return raw.split(',', ';', '\n')
            .map { it.trim().removePrefix("#").trim() }
            .filter { it.isNotEmpty() }
            .map { it.take(40) }
            .distinctBy { it.lowercase() }
            .take(20)
    }

    /** Appends newly recognised text to existing OCR text without adding empty blocks. */
    fun appendOcrText(existing: String, addition: String): String {
        val add = addition.trim()
        if (add.isEmpty()) return existing
        val base = existing.trim()
        return if (base.isEmpty()) add else "$base\n\n$add"
    }

    fun buildOcrText(texts: List<String>): String =
        texts.fold("") { accumulated, text -> appendOcrText(accumulated, text) }
}
