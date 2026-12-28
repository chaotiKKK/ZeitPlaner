package de.zeitplaner.app.domain.behoerdenpost

import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.Locale

/**
 * Generates a small, valid PDF 1.4 letter with the built-in Helvetica fonts and WinAnsi encoding.
 * No external library is needed, so the same code runs on Android and on Windows.
 */
internal object SimplePdf {

    private enum class Style(val font: String, val size: Float, val leading: Float, val gapBefore: Float, val maxChars: Int) {
        HEADING("/F2", 14f, 19f, 2f, 68),
        SUBJECT("/F2", 11.5f, 16f, 1f, 80),
        BODY("/F1", 10.5f, 15f, 0f, 86),
        SMALL("/F1", 8.5f, 11.5f, 0f, 106),
        SPACER("/F1", 10.5f, 8f, 0f, 1),
    }

    private data class Line(val text: String, val style: Style)

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 56
    private const val TOP_Y = 790
    private const val BOTTOM_Y = 58

    fun render(lines: List<PdfLine>): ByteArray {
        val wrapped = mutableListOf<Line>()
        for (line in lines) {
            wrapped += wrap(line.text, line.kind)
        }
        val pages = paginate(wrapped)
        val totalPages = pages.size
        val contentStreams = pages.mapIndexed { index, pageLines ->
            buildContent(pageLines, index + 1, totalPages)
        }
        return assemble(contentStreams)
    }

    data class PdfLine(val text: String, val kind: Kind)
    enum class Kind { HEADING, SUBJECT, BODY, SMALL, SPACER }

    private fun styleOf(kind: Kind): Style = when (kind) {
        Kind.HEADING -> Style.HEADING
        Kind.SUBJECT -> Style.SUBJECT
        Kind.BODY -> Style.BODY
        Kind.SMALL -> Style.SMALL
        Kind.SPACER -> Style.SPACER
    }

    private fun wrap(text: String, kind: Kind): List<Line> {
        val style = styleOf(kind)
        if (kind == Kind.SPACER || text.isEmpty()) return listOf(Line("", style))
        val result = mutableListOf<Line>()
        val paragraphs = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        for ((paragraphIndex, paragraph) in paragraphs.withIndex()) {
            if (paragraph.isBlank()) {
                result += Line("", style)
                continue
            }
            val words = paragraph.trim().split(Regex("\\s+"))
            var current = StringBuilder()
            for (word in words) {
                val chunks = if (word.length > style.maxChars) word.chunked(style.maxChars) else listOf(word)
                for (chunk in chunks) {
                    val candidateLength = if (current.isEmpty()) chunk.length else current.length + 1 + chunk.length
                    if (candidateLength > style.maxChars && current.isNotEmpty()) {
                        result += Line(current.toString(), style)
                        current = StringBuilder(chunk)
                    } else {
                        if (current.isNotEmpty()) current.append(' ')
                        current.append(chunk)
                    }
                }
            }
            if (current.isNotEmpty()) result += Line(current.toString(), style)
            if (paragraphIndex < paragraphs.lastIndex && kind != Kind.BODY) {
                result += Line("", style)
            }
        }
        return result
    }

    private fun paginate(lines: List<Line>): List<List<Line>> {
        val pages = mutableListOf<MutableList<Line>>()
        var page = mutableListOf<Line>()
        var y = TOP_Y.toFloat()
        for (line in lines) {
            val needed = line.style.leading + line.style.gapBefore
            if (y - needed < BOTTOM_Y && page.isNotEmpty()) {
                pages += page
                page = mutableListOf()
                y = TOP_Y.toFloat()
            }
            if (pages.size >= 24) {
                if (page.isNotEmpty()) {
                    page += Line("… (Text gekürzt)", styleOf(Kind.SMALL))
                    y -= Style.SMALL.leading
                }
                break
            }
            page += line
            y -= needed
            if (line.style == Style.BODY && line.text.isEmpty()) {
                // Empty body lines already consume their leading.
            }
        }
        if (page.isNotEmpty()) pages += page
        if (pages.isEmpty()) pages += mutableListOf(Line("", styleOf(Kind.BODY)))
        return pages
    }

    private fun buildContent(pageLines: List<Line>, pageNumber: Int, totalPages: Int): ByteArray {
        val stream = StringBuilder()
        var y = TOP_Y.toFloat()
        for (line in pageLines) {
            val style = line.style
            y -= style.gapBefore
            if (style == Style.SPACER) {
                y -= style.leading
                continue
            }
            if (line.text.isNotEmpty()) {
                stream.append("BT ")
                stream.append(style.font).append(' ')
                stream.append(formatNumber(style.size)).append(" Tf ")
                stream.append("1 0 0 1 ").append(MARGIN_X).append(' ').append(formatNumber(y)).append(" Tm ")
                stream.append('(').append(escapeText(line.text)).append(") Tj ET\n")
            }
            y -= style.leading
        }
        // Footer
        val footer = "ZeitPlaner · Antragspaket · Seite $pageNumber von $totalPages"
        stream.append("BT /F1 8 Tf 1 0 0 1 ").append(MARGIN_X).append(" 30 Tm (")
            .append(escapeText(footer)).append(") Tj ET\n")
        return stream.toString().toByteArray(Charsets.US_ASCII)
    }

    private fun formatNumber(value: Float): String = String.format(Locale.ROOT, "%.2f", value)

    private fun escapeText(text: String): String {
        val out = StringBuilder()
        for (ch in text) {
            val byte = winAnsiByte(ch)
            when {
                byte in 0x20..0x7E && byte != '('.code && byte != ')'.code && byte != '\\'.code -> out.append(byte.toChar())
                else -> out.append('\\').append(String.format(Locale.ROOT, "%03o", byte))
            }
        }
        return out.toString()
    }

    private fun winAnsiByte(ch: Char): Int {
        val code = ch.code
        return when {
            code in 0x00..0x7F -> code
            code in 0xA0..0xFF -> code
            code == 0x20AC -> 0x80
            code == 0x201A -> 0x82
            code == 0x0192 -> 0x83
            code == 0x201E -> 0x84
            code == 0x2026 -> 0x85
            code == 0x2020 -> 0x86
            code == 0x2021 -> 0x87
            code == 0x02C6 -> 0x88
            code == 0x2030 -> 0x89
            code == 0x0160 -> 0x8A
            code == 0x2039 -> 0x8B
            code == 0x0152 -> 0x8C
            code == 0x017D -> 0x8E
            code == 0x2018 -> 0x91
            code == 0x2019 -> 0x92
            code == 0x201C -> 0x93
            code == 0x201D -> 0x94
            code == 0x2022 -> 0x95
            code == 0x2013 -> 0x96
            code == 0x2014 -> 0x97
            code == 0x02DC -> 0x98
            code == 0x2122 -> 0x99
            code == 0x0161 -> 0x9A
            code == 0x203A -> 0x9B
            code == 0x0153 -> 0x9C
            code == 0x017E -> 0x9E
            code == 0x0178 -> 0x9F
            ch.isWhitespace() -> 0x20
            else -> '?'.code
        }
    }

    private fun assemble(contentStreams: List<ByteArray>): ByteArray {
        val pageCount = contentStreams.size
        val pageObjectIds = IntArray(pageCount) { 5 + it * 2 }
        val kids = pageObjectIds.joinToString(" ") { "$it 0 R" }
        val out = ByteArrayOutputStream()
        val offsets = mutableListOf<Int>()
        fun writeAscii(text: String) {
            out.write(text.toByteArray(Charsets.US_ASCII))
        }
        fun startObject(id: Int) {
            while (offsets.size < id) offsets += 0
            offsets[id - 1] = out.size()
            writeAscii("$id 0 obj\n")
        }
        writeAscii("%PDF-1.4\n")
        out.write(byteArrayOf(0x25, 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), 0x0A))
        startObject(1)
        writeAscii("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        startObject(2)
        writeAscii("<< /Type /Pages /Kids [$kids] /Count $pageCount >>\nendobj\n")
        startObject(3)
        writeAscii("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>\nendobj\n")
        startObject(4)
        writeAscii("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>\nendobj\n")
        for (index in 0 until pageCount) {
            val pageId = pageObjectIds[index]
            val contentId = pageId + 1
            startObject(pageId)
            writeAscii(
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $PAGE_WIDTH $PAGE_HEIGHT] " +
                    "/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents $contentId 0 R >>\nendobj\n",
            )
            startObject(contentId)
            val content = contentStreams[index]
            writeAscii("<< /Length ${content.size} >>\nstream\n")
            out.write(content)
            writeAscii("\nendstream\nendobj\n")
        }
        val maxId = 4 + pageCount * 2
        while (offsets.size < maxId) offsets += 0
        val xrefOffset = out.size()
        writeAscii("xref\n0 ${maxId + 1}\n")
        writeAscii("0000000000 65535 f \n")
        for (id in 1..maxId) {
            writeAscii(String.format(Locale.ROOT, "%010d 00000 n \n", offsets[id - 1]))
        }
        writeAscii("trailer\n<< /Size ${maxId + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
        return out.toByteArray()
    }
}

object SubmissionPackageBuilder {

    const val MAX_ATTACHMENTS = 30
    const val MAX_ATTACHMENT_BYTES = 25L * 1024L * 1024L
    const val MAX_TOTAL_ATTACHMENT_BYTES = 75L * 1024L * 1024L
    const val WARN_ATTACHMENT_BYTES = 10L * 1024L * 1024L
    const val WARN_TOTAL_BYTES = 40L * 1024L * 1024L
    private const val MAX_BODY_CHARS = 20000

    fun build(request: PackageRequest): PackageBuildResult {
        val errors = mutableListOf<String>()
        val english = request.english
        val profile = request.profile
        if (profile.fullName.isBlank()) errors += if (english) "Please enter your full name." else "Bitte den vollständigen Namen angeben."
        if (profile.street.isBlank()) errors += if (english) "Please enter your street and house number." else "Bitte Straße und Hausnummer angeben."
        if (profile.postalCode.isBlank() || profile.city.isBlank()) errors += if (english) "Please enter postal code and city." else "Bitte Postleitzahl und Ort angeben."
        if (request.authorityName.isBlank()) errors += if (english) "Please enter the authority or recipient." else "Bitte Behörde/Empfänger angeben."
        if (request.subject.isBlank()) errors += if (english) "Please enter a subject." else "Bitte einen Betreff angeben."
        if (request.body.isBlank()) errors += if (english) "Please enter the text of the application." else "Bitte den Text des Antrags/Schreibens angeben."
        if (request.body.trim().length > MAX_BODY_CHARS) {
            errors += if (english) "The text is too long (maximum $MAX_BODY_CHARS characters)." else "Der Text ist zu lang (höchstens $MAX_BODY_CHARS Zeichen)."
        }
        if (request.place.isBlank()) errors += if (english) "Please enter the place." else "Bitte den Ort angeben."
        val url = request.officialUrl.trim()
        if (url.isNotEmpty() && !url.startsWith("https://", ignoreCase = true)) {
            errors += if (english) "The official link must start with https://." else "Der offizielle Link muss mit https:// beginnen."
        }

        val date = LocalDate.ofEpochDay(request.dateEpochDay)
        val letterFileName = "Antrag_${safeFilePart(request.authorityName, 32)}_${date.toString().replace("-", "")}.pdf"
        val manifestFileName = if (english) "HANDOVER.txt" else "UEBERGABE.txt"
        val attachmentInput = buildList {
            addAll(request.statements.map { it to (it.label.ifBlank { if (english) "Bank statement" else "Kontoauszug" }) })
            addAll(request.extraAttachments.map { it to (it.label.ifBlank { if (english) "Attachment" else "Anlage" }) })
        }
        if (attachmentInput.size > MAX_ATTACHMENTS) {
            errors += if (english) "Too many attachments (maximum $MAX_ATTACHMENTS)." else "Zu viele Anlagen (höchstens $MAX_ATTACHMENTS)."
        }
        var totalAttachmentBytes = 0L
        // Reserve the generated letter and manifest names so attachments can never overwrite or hide them.
        val usedNames = mutableSetOf(
            letterFileName.lowercase(Locale.ROOT),
            manifestFileName.lowercase(Locale.ROOT),
        )
        val cleanAttachments = mutableListOf<PackageAttachment>()
        for ((attachment, label) in attachmentInput) {
            val cleanName = sanitizeFileName(attachment.fileName)
            if (cleanName.isBlank()) {
                errors += if (english) "An attachment has no valid file name." else "Eine Anlage hat keinen gültigen Dateinamen."
                continue
            }
            if (!isAllowedAttachment(cleanName)) {
                errors += if (english) "Unsupported attachment type: $cleanName" else "Nicht unterstützter Anlagentyp: $cleanName"
                continue
            }
            if (attachment.bytes.isEmpty()) {
                errors += if (english) "Attachment is empty: $cleanName" else "Anlage ist leer: $cleanName"
                continue
            }
            if (attachment.bytes.size > MAX_ATTACHMENT_BYTES) {
                errors += if (english) "Attachment is larger than 25 MB: $cleanName" else "Anlage ist größer als 25 MB: $cleanName"
                continue
            }
            totalAttachmentBytes += attachment.bytes.size
            val uniqueName = uniqueName(cleanName, usedNames)
            usedNames += uniqueName.lowercase(Locale.ROOT)
            cleanAttachments += PackageAttachment(uniqueName, attachment.bytes, label)
        }
        if (totalAttachmentBytes > MAX_TOTAL_ATTACHMENT_BYTES) {
            errors += if (english) "Attachments are larger than 75 MB in total." else "Die Anlagen sind zusammen größer als 75 MB."
        }
        if (errors.isNotEmpty()) return PackageBuildResult.Failure(errors)

        val warnings = mutableListOf<String>()
        if (url.isEmpty()) {
            warnings += if (english) "No official link is stored. Open the authority's official channel yourself." else "Kein offizieller Link hinterlegt. Öffne den offiziellen Kanal der Behörde selbst."
        }
        if (attachmentInput.any { it.first.bytes.size > WARN_ATTACHMENT_BYTES } || totalAttachmentBytes > WARN_TOTAL_BYTES || attachmentInput.size > 20) {
            warnings += if (english) {
                "Large package: some portals have file-size limits. Check the limits in the official portal before uploading."
            } else {
                "Großes Paket: Viele Portale haben Dateigrößen-Grenzen. Prüfe die Grenzen im offiziellen Portal vor dem Hochladen."
            }
        }
        if (request.channel == ContactChannel.WIESBADEN_DIGITAL_MAILBOX && cleanAttachments.any { !it.fileName.lowercase().endsWith(".pdf") }) {
            warnings += if (english) {
                "The digital mailbox has its own accepted file types. Convert or check attachments there if needed."
            } else {
                "Der Digitale Briefkasten hat eigene erlaubte Dateitypen. Prüfe oder konvertiere Anlagen dort bei Bedarf."
            }
        }

        val body = request.body.trim()
        val dateText = formatGermanDate(request.dateEpochDay)
        val pdfLines = buildLetterLines(request, body, dateText, cleanAttachments)
        val pdfBytes = SimplePdf.render(pdfLines)
        val instructions = channelInstructions(request.channel, url, english)
        val manifest = buildManifest(
            request = request,
            dateText = dateText,
            letterFileName = letterFileName,
            letterSize = pdfBytes.size.toLong(),
            attachments = cleanAttachments,
            instructions = instructions,
            warnings = warnings,
            english = english,
        )
        return PackageBuildResult.Success(
            GeneratedPackage(
                letterFileName = letterFileName,
                letterPdf = pdfBytes,
                attachments = cleanAttachments,
                manifestFileName = manifestFileName,
                manifestText = manifest,
                instructions = instructions,
                warnings = warnings,
                officialUrl = url,
                totalBytes = pdfBytes.size + cleanAttachments.sumOf { it.bytes.size.toLong() } + manifest.toByteArray(Charsets.UTF_8).size,
            ),
        )
    }

    fun sanitizeFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        if (base.isEmpty()) return ""
        val cleaned = buildString {
            for (c in base) {
                when {
                    c.code < 32 || c.code == 127 -> append('_')
                    c in "/\\:*?\"<>|" -> append('_')
                    else -> append(c)
                }
            }
        }
        val trimmed = cleaned.trim('.', ' ').take(120)
        return trimmed.ifBlank { "anlage" }
    }

    fun safeFilePart(raw: String, maxLength: Int = 40): String {
        val transliterated = buildString {
            for (c in raw.trim()) {
                when (c) {
                    'ä' -> append("ae"); 'ö' -> append("oe"); 'ü' -> append("ue")
                    'Ä' -> append("Ae"); 'Ö' -> append("Oe"); 'Ü' -> append("Ue")
                    'ß' -> append("ss")
                    else -> if (c.isLetterOrDigit() && c.code < 128) append(c) else if (c == ' ' || c == '-' || c == '_') append('_')
                }
            }
        }.trim('_').ifBlank { "Behoerde" }
        return transliterated.take(maxLength).trim('_').ifBlank { "Behoerde" }
    }

    fun isAllowedAttachment(fileName: String): Boolean = BankStatementParser.isSupported(fileName)

    private fun uniqueName(name: String, usedLower: Set<String>): String {
        if (name.lowercase(Locale.ROOT) !in usedLower) return name
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var counter = 2
        while (true) {
            val candidate = "${stem}_$counter$ext"
            if (candidate.lowercase(Locale.ROOT) !in usedLower) return candidate
            counter++
        }
    }

    private fun channelInstructions(channel: ContactChannel, url: String, english: Boolean): List<String> {
        val base = if (english) channel.instructionEn() else channel.instructionDe()
        val result = mutableListOf(base)
        if (url.isNotBlank()) {
            result += if (english) "Official channel: $url" else "Offizieller Kanal: $url"
        }
        result += if (english) {
            "ZeitPlaner does not log in to portals and does not upload anything. The package stays on this device until you submit it."
        } else {
            "ZeitPlaner meldet sich in keinem Portal an und lädt nichts hoch. Das Paket bleibt auf diesem Gerät, bis du es selbst einreichst."
        }
        return result
    }

    private fun buildLetterLines(
        request: PackageRequest,
        body: String,
        dateText: String,
        attachments: List<PackageAttachment>,
    ): List<SimplePdf.PdfLine> {
        val english = request.english
        val lines = mutableListOf<SimplePdf.PdfLine>()
        fun add(text: String, kind: SimplePdf.Kind = SimplePdf.Kind.BODY) {
            lines += SimplePdf.PdfLine(text, kind)
        }
        fun blank() = add("", SimplePdf.Kind.SPACER)

        val p = request.profile
        add(p.fullName, SimplePdf.Kind.BODY)
        if (p.street.isNotBlank()) add(p.street, SimplePdf.Kind.BODY)
        if (p.addressLine.isNotBlank()) add(p.addressLine, SimplePdf.Kind.BODY)
        if (p.email.isNotBlank()) add((if (english) "Email: " else "E-Mail: ") + p.email, SimplePdf.Kind.BODY)
        if (p.phone.isNotBlank()) add((if (english) "Phone: " else "Telefon: ") + p.phone, SimplePdf.Kind.BODY)
        blank()
        add(request.authorityName, SimplePdf.Kind.BODY)
        request.authorityAddress.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(it, SimplePdf.Kind.BODY) }
        blank()
        add("${request.place}, ${if (english) "date" else "den"} $dateText", SimplePdf.Kind.BODY)
        blank()
        add(if (english) "Subject: ${request.subject}" else "Betreff: ${request.subject}", SimplePdf.Kind.SUBJECT)
        if (request.reference.isNotBlank()) {
            add((if (english) "Reference: " else "Aktenzeichen / Referenz: ") + request.reference, SimplePdf.Kind.BODY)
        }
        blank()
        add(if (english) "Dear Sir or Madam," else "Sehr geehrte Damen und Herren,", SimplePdf.Kind.BODY)
        blank()
        for (paragraph in body.replace("\r\n", "\n").split(Regex("\\n\\s*\\n"))) {
            val text = paragraph.trim()
            if (text.isEmpty()) continue
            add(text, SimplePdf.Kind.BODY)
            blank()
        }
        if (attachments.isNotEmpty()) {
            add(if (english) "Attachments:" else "Anlagen:", SimplePdf.Kind.SUBJECT)
            attachments.forEachIndexed { index, attachment ->
                val size = formatBytes(attachment.bytes.size.toLong())
                add("${index + 1}. ${attachment.fileName} (${attachment.label}, $size)", SimplePdf.Kind.BODY)
            }
            blank()
        }
        add(if (english) "Yours faithfully," else "Mit freundlichen Grüßen", SimplePdf.Kind.BODY)
        blank()
        blank()
        add(p.fullName, SimplePdf.Kind.BODY)
        blank()
        add(
            if (english) {
                "Created with ZeitPlaner. Review before submission; sign if the authority requires a signature. Not submitted automatically."
            } else {
                "Mit ZeitPlaner erstellt. Vor der Einreichung prüfen; unterschreiben, falls die Behörde es verlangt. Nicht automatisch übermittelt."
            },
            SimplePdf.Kind.SMALL,
        )
        return lines
    }

    private fun buildManifest(
        request: PackageRequest,
        dateText: String,
        letterFileName: String,
        letterSize: Long,
        attachments: List<PackageAttachment>,
        instructions: List<String>,
        warnings: List<String>,
        english: Boolean,
    ): String {
        val sb = StringBuilder()
        fun line(text: String = "") { sb.append(text).append('\n') }
        line(if (english) "ZeitPlaner – authority mail handover package" else "ZeitPlaner – Übergabepaket Amtspost")
        line("==================================================")
        line((if (english) "Created: " else "Erstellt: ") + dateText)
        if (request.templateTitle.isNotBlank()) line((if (english) "Template: " else "Vorlage: ") + request.templateTitle)
        line((if (english) "Recipient: " else "Empfänger: ") + request.authorityName)
        line((if (english) "Channel: " else "Kanal: ") + if (english) request.channel.labelEn() else request.channel.labelDe())
        if (request.officialUrl.isNotBlank()) line((if (english) "Official link: " else "Offizieller Link: ") + request.officialUrl)
        line((if (english) "Subject: " else "Betreff: ") + request.subject)
        if (request.reference.isNotBlank()) line((if (english) "Reference: " else "Referenz: ") + request.reference)
        line((if (english) "Applicant: " else "Antragsteller: ") + request.profile.fullName + ", " + request.profile.street + ", " + request.profile.addressLine)
        line()
        line(if (english) "Status: PREPARED – NOT SUBMITTED AUTOMATICALLY" else "Status: VORBEREITET – NICHT AUTOMATISCH ÜBERMITTELT")
        line()
        line(if (english) "Files in this folder:" else "Dateien in diesem Ordner:")
        line("- $letterFileName  (${if (english) "application letter" else "Antragsschreiben"}, ${formatBytes(letterSize)})")
        attachments.forEachIndexed { index, attachment ->
            line("- ${attachment.fileName}  (${attachment.label}, ${formatBytes(attachment.bytes.size.toLong())})")
        }
        if (request.statementMetadata.isNotEmpty()) {
            line()
            line(if (english) "Bank statement summary:" else "Kontoauszüge (Übersicht):")
            request.statementMetadata.forEach { line("- $it") }
        }
        if (warnings.isNotEmpty()) {
            line()
            line(if (english) "Notes:" else "Hinweise:")
            warnings.forEach { line("- $it") }
        }
        line()
        line(if (english) "Steps in the official channel:" else "Schritte im offiziellen Kanal:")
        instructions.forEachIndexed { index, text -> line("${index + 1}. $text") }
        line()
        line(
            if (english) BEHOERDENPOST_DISCLAIMER_EN else BEHOERDENPOST_DISCLAIMER_DE,
        )
        return sb.toString()
    }
}
