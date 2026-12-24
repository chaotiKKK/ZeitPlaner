package de.zeitplaner.app.domain.documents

import org.junit.Assert.assertEquals
import org.junit.Test

class DocumentUtilsTest {

    @Test
    fun guessTitleUsesFirstLineWithAtLeastThreeCharacters() {
        val ocr = "\n   \n  Stadtwerke   Musterstadt   \nRechnung Dezember\n12,50 EUR"
        assertEquals("Stadtwerke Musterstadt", DocumentUtils.guessDocumentTitle(ocr, "Scan vom 24.12.2026"))
    }

    @Test
    fun guessTitleSkipsLinesWithTooFewLettersOrDigits() {
        val ocr = "1\n--\nAB\nFinanzamt Bescheid 2026"
        assertEquals("Finanzamt Bescheid 2026", DocumentUtils.guessDocumentTitle(ocr, "Fallback"))
    }

    @Test
    fun guessTitleFallsBackWhenOcrIsEmptyOrPunctuationOnly() {
        assertEquals("Scan vom 24.12.2026", DocumentUtils.guessDocumentTitle("", "Scan vom 24.12.2026"))
        assertEquals("Fallback", DocumentUtils.guessDocumentTitle("   \n...\n12\n", "Fallback"))
    }

    @Test
    fun guessTitleTruncatesLongLinesToEightyCharacters() {
        val longLine = "A".repeat(120)
        val title = DocumentUtils.guessDocumentTitle(longLine, "Fallback")
        assertEquals(80, title.length)
        assertEquals("A".repeat(80), title)
    }

    @Test
    fun parseTagsSplitsRemovesHashesTrimsAndDeduplicates() {
        val tags = DocumentUtils.parseTags(" #Versicherung, steuer ; #Steuer\nMiete ,, versicherung ")
        assertEquals(listOf("Versicherung", "steuer", "Miete"), tags)
    }

    @Test
    fun parseTagsSkipsEmptyValuesAndLimitsLengthAndCount() {
        val raw = (1..25).joinToString(",") { "tag$it" }
        val tags = DocumentUtils.parseTags(raw)
        assertEquals(20, tags.size)
        assertEquals("tag1", tags.first())
        assertEquals("tag20", tags.last())
        val longTag = "x".repeat(80)
        assertEquals(40, DocumentUtils.parseTags(longTag).single().length)
        assertEquals(emptyList<String>(), DocumentUtils.parseTags(" , ; \n # "))
    }

    @Test
    fun appendOcrTextHandlesEmptyAndWhitespace() {
        assertEquals("Bestehend", DocumentUtils.appendOcrText("Bestehend", "   \n "))
        assertEquals("Neu", DocumentUtils.appendOcrText("", "  Neu  "))
        assertEquals("Alt\n\nNeu", DocumentUtils.appendOcrText("Alt\n", "Neu"))
        assertEquals("Alt\n\nNeu", DocumentUtils.appendOcrText("  Alt  ", " Neu "))
    }

    @Test
    fun buildOcrTextJoinsBlocksAndSkipsBlankPages() {
        assertEquals("", DocumentUtils.buildOcrText(emptyList()))
        assertEquals("Erste Seite", DocumentUtils.buildOcrText(listOf("Erste Seite", " ", "")))
        assertEquals("Seite 1\n\nSeite 2", DocumentUtils.buildOcrText(listOf("Seite 1", "Seite 2")))
    }
}
