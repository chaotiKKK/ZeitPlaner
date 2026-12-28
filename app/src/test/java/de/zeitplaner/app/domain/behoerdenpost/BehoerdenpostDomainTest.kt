package de.zeitplaner.app.domain.behoerdenpost

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Paths
import java.time.LocalDate

class BehoerdenpostDomainTest {

    private val profile = ApplicantProfile(
        fullName = "Erika Mustermann",
        street = "Musterstraße 1",
        postalCode = "65183",
        city = "Wiesbaden",
        email = "erika@example.org",
        phone = "0611 123456",
        place = "Wiesbaden",
    )

    @Test
    fun catalogReferencesOnlyKnownAuthoritiesAndOfficialHttpsLinks() {
        val ids = ApplicationCatalog.authorities.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.contains("custom"))
        assertTrue(ApplicationCatalog.templates.map { it.id }.toSet().size == ApplicationCatalog.templates.size)
        for (template in ApplicationCatalog.templates) {
            val authority = ApplicationCatalog.authority(template.authorityId)
            assertTrue("unknown authority for ${template.id}", authority.id == template.authorityId)
            val url = ApplicationCatalog.officialUrlFor(template, authority)
            if (authority.id != "custom") {
                assertTrue("https link for ${template.id}: $url", url.startsWith("https://"))
            }
        }
        // All official Wiesbaden city channels and the digital mailbox must be present.
        val mailboxAuthorities = ApplicationCatalog.authorities.filter { it.channel == ContactChannel.WIESBADEN_DIGITAL_MAILBOX }
        assertTrue(mailboxAuthorities.any { it.url == WIESBADEN_DIGITAL_MAILBOX_URL })
        assertTrue(mailboxAuthorities.map { it.id }.containsAll(listOf("buergerbuero", "standesamt", "auslaenderbehoerde", "jobcenter")))
        assertTrue(ApplicationCatalog.templates.any { it.id == "allgemein" && it.authorityId == "custom" })
        assertTrue(ApplicationCatalog.templates.size >= 15)
        for (authority in ApplicationCatalog.authorities) {
            if (authority.id != "custom") assertTrue("https link for ${authority.id}", authority.url.startsWith("https://"))
        }
    }

    @Test
    fun camt053ExtractsAccountPeriodAndTotals() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:camt.053.001.02">
              <BkToCstmrStmt>
                <Stmt>
                  <Acct>
                    <Id><IBAN>DE89370400440532013000</IBAN></Id>
                    <Svcr><FinInstnId><Nm>Taunus Sparkasse</Nm></FinInstnId></Svcr>
                  </Acct>
                  <Ntry>
                    <Amt Ccy="EUR">1500.00</Amt><CdtDbtInd>CRDT</CdtDbtInd>
                    <BookgDt><Dt>2026-01-05</Dt></BookgDt>
                    <NtryDtls><TxDtls><RltdPties><Dbtr><Nm>Arbeitgeber GmbH</Nm></Dbtr></RltdPties></TxDtls></NtryDtls>
                  </Ntry>
                  <Ntry>
                    <Amt Ccy="EUR">250.50</Amt><CdtDbtInd>DBIT</CdtDbtInd>
                    <BookgDt><Dt>2026-01-10</Dt></BookgDt>
                    <NtryDtls><TxDtls><RltdPties><Cdtr><Nm>Vermieter</Nm></Cdtr></RltdPties></TxDtls></NtryDtls>
                  </Ntry>
                </Stmt>
              </BkToCstmrStmt>
            </Document>
        """.trimIndent()
        val summary = BankStatementParser.parse("kontoauszug.xml", xml.toByteArray())
        assertEquals(StatementFormat.CAMT_053, summary.format)
        assertEquals("DE89370400440532013000", summary.account)
        assertEquals("Taunus Sparkasse", summary.bank)
        assertEquals(2, summary.transactionCount)
        assertEquals(150000L, summary.creditsCents)
        assertEquals(25050L, summary.debitsCents)
        assertEquals(LocalDate.of(2026, 1, 5).toEpochDay(), summary.periodFromEpochDay)
        assertEquals(LocalDate.of(2026, 1, 10).toEpochDay(), summary.periodToEpochDay)
        assertTrue(summary.warnings.isEmpty())
    }

    @Test
    fun mt940ExtractsTransactionsAndPeriod() {
        val mt940 = """
            :20:STARTUMS
            :25:DE89370400440532013000
            :28C:1/1
            :60F:C260101EUR0,00
            :61:2601050105C1500,00N051NONREF
            :86:Gehalt Januar
            :61:2601100110D250,50N051NONREF
            :86:Miete
            :62F:C260131EUR1249,50
            -
        """.trimIndent()
        val summary = BankStatementParser.parse("Kontoauszug_2026-01.mt940", mt940.toByteArray())
        assertEquals(StatementFormat.MT940, summary.format)
        assertEquals("DE89370400440532013000", summary.account)
        assertEquals(2, summary.transactionCount)
        assertEquals(150000L, summary.creditsCents)
        assertEquals(25050L, summary.debitsCents)
        assertEquals("EUR", summary.currency)
        assertEquals(LocalDate.of(2026, 1, 1).toEpochDay(), summary.periodFromEpochDay)
        assertEquals(LocalDate.of(2026, 1, 31).toEpochDay(), summary.periodToEpochDay)
    }

    @Test
    fun csvParsesGermanAmountsAndDates() {
        val csv = """
            Buchungstag;Auftraggeber/Empfänger;Verwendungszweck;Betrag;Währung
            05.01.2026;Arbeitgeber;Gehalt;1.500,00;EUR
            10.01.2026;Vermieter;Miete;-250,50;EUR
            12.01.2026;Supermarkt;Einkauf;-45,10;EUR
        """.trimIndent()
        val summary = BankStatementParser.parse("Kontoauszug_2026-01.csv", csv.toByteArray(Charsets.UTF_8))
        assertEquals(StatementFormat.CSV, summary.format)
        assertEquals(3, summary.transactionCount)
        assertEquals(150000L, summary.creditsCents)
        assertEquals(29560L, summary.debitsCents)
        assertEquals(LocalDate.of(2026, 1, 5).toEpochDay(), summary.periodFromEpochDay)
        assertEquals(LocalDate.of(2026, 1, 12).toEpochDay(), summary.periodToEpochDay)
    }

    @Test
    fun amountParsingHandlesGermanAndEnglishFormats() {
        assertEquals(150000L, BankStatementParser.parseAmountToCents("1.500,00"))
        assertEquals(-25050L, BankStatementParser.parseAmountToCents("-250,50"))
        assertEquals(123456L, BankStatementParser.parseAmountToCents("1,234.56"))
        assertEquals(123400L, BankStatementParser.parseAmountToCents("1.234"))
        assertEquals(123L, BankStatementParser.parseAmountToCents("1,23"))
        assertEquals(123400L, BankStatementParser.parseAmountToCents("1,234"))
        assertEquals(null, BankStatementParser.parseAmountToCents("ABC"))
    }

    @Test
    fun pdfFallsBackToFileNamePeriodAndBank() {
        val summary = BankStatementParser.parse("Taunus_Sparkasse_Kontoauszug_2026-05.pdf", byteArrayOf(1, 2, 3))
        assertEquals(StatementFormat.PDF, summary.format)
        assertEquals("Taunus Sparkasse", summary.bank)
        assertEquals(LocalDate.of(2026, 5, 1).toEpochDay(), summary.periodFromEpochDay)
        assertEquals(LocalDate.of(2026, 5, 31).toEpochDay(), summary.periodToEpochDay)
        assertEquals(0, summary.transactionCount)
        assertTrue(BankStatementParser.isSupported("Kontoauszug.PDF"))
        assertFalse(BankStatementParser.isSupported("schadsoftware.exe"))
    }

    @Test
    fun packageBuilderCreatesPdfManifestAndValidatesInputs() {
        val statementBytes = "%PDF-1.4 sample".toByteArray()
        val request = PackageRequest(
            profile = profile,
            authorityName = "Digitaler Briefkasten Wiesbaden",
            authorityAddress = "Landeshauptstadt Wiesbaden\nPostfach 3920\n65029 Wiesbaden",
            channel = ContactChannel.WIESBADEN_DIGITAL_MAILBOX,
            officialUrl = WIESBADEN_DIGITAL_MAILBOX_URL,
            templateTitle = "Wohngeld – Erstantrag",
            subject = "Antrag auf Wohngeld (Erstantrag)",
            reference = "WG-2026-001",
            body = "hiermit beantrage ich Wohngeld.\n\nBitte bestätigen Sie den Eingang.",
            place = "Wiesbaden",
            dateEpochDay = LocalDate.of(2026, 5, 12).toEpochDay(),
            statements = listOf(PackageAttachment("Kontoauszug_2026-04.pdf", statementBytes, "Kontoauszug")),
            extraAttachments = listOf(PackageAttachment("../Mietvertrag.pdf", "%PDF-1.4 rent".toByteArray(), "Anlage")),
            statementMetadata = listOf("Kontoauszug_2026-04.pdf: 01.04.2026 – 30.04.2026"),
        )
        val result = SubmissionPackageBuilder.build(request)
        assertTrue(result is PackageBuildResult.Success)
        val pkg = (result as PackageBuildResult.Success).pkg
        assertTrue(pkg.letterFileName.startsWith("Antrag_Digitaler_Briefkasten_Wiesbaden_20260512"))
        assertTrue(pkg.letterFileName.endsWith(".pdf"))
        val pdfText = String(pkg.letterPdf, Charsets.ISO_8859_1)
        assertTrue(pdfText.startsWith("%PDF-1.4"))
        assertTrue(pdfText.trimEnd().endsWith("%%EOF"))
        assertTrue(pdfText.contains("/Type /Pages"))
        assertTrue(pkg.letterPdf.size > 800)
        assertEquals(listOf("Kontoauszug_2026-04.pdf", "Mietvertrag.pdf"), pkg.attachments.map { it.fileName })
        assertEquals("UEBERGABE.txt", pkg.manifestFileName)
        assertTrue(pkg.manifestText.contains("NICHT AUTOMATISCH ÜBERMITTELT"))
        assertTrue(pkg.manifestText.contains("Automatischer Versand nicht möglich"))
        assertTrue(pkg.manifestText.contains(WIESBADEN_DIGITAL_MAILBOX_URL))
        assertTrue(pkg.instructions.any { it.contains("Automatischer Versand nicht möglich") })
        assertTrue(pkg.totalBytes > pkg.letterPdf.size)

        // Duplicate names are made unique instead of overwriting files.
        val duplicate = SubmissionPackageBuilder.build(
            request.copy(
                extraAttachments = listOf(
                    PackageAttachment("Kontoauszug_2026-04.pdf", statementBytes, "Anlage"),
                    PackageAttachment("kontoauszug_2026-04.PDF", statementBytes, "Anlage"),
                ),
            ),
        )
        assertTrue(duplicate is PackageBuildResult.Success)
        val names = (duplicate as PackageBuildResult.Success).pkg.attachments.map { it.fileName }
        assertEquals(names.size, names.map { it.lowercase() }.toSet().size)
        assertEquals(3, names.size)
    }

    @Test
    fun packageBuilderRejectsMissingProfileAndUnsupportedAttachments() {
        val base = PackageRequest(
            profile = profile,
            authorityName = "Wohngeldbehörde Wiesbaden",
            authorityAddress = "Konradinerallee 11\n65189 Wiesbaden",
            channel = ContactChannel.ONLINE_SERVICE,
            officialUrl = "https://www.wiesbaden.de/",
            templateTitle = "Wohngeld",
            subject = "Antrag",
            reference = "",
            body = "Text",
            place = "Wiesbaden",
            dateEpochDay = LocalDate.of(2026, 5, 12).toEpochDay(),
        )
        val missing = SubmissionPackageBuilder.build(base.copy(profile = ApplicantProfile(), subject = " ", body = ""))
        assertTrue(missing is PackageBuildResult.Failure)
        val errors = (missing as PackageBuildResult.Failure).errors
        assertTrue(errors.any { it.contains("Namen") })
        assertTrue(errors.any { it.contains("Betreff") })

        val badFile = SubmissionPackageBuilder.build(
            base.copy(extraAttachments = listOf(PackageAttachment("virus.exe", byteArrayOf(1), "Anlage"))),
        )
        assertTrue(badFile is PackageBuildResult.Failure)
        assertTrue((badFile as PackageBuildResult.Failure).errors.any { it.contains("Nicht unterstützter") })

        val badUrl = SubmissionPackageBuilder.build(base.copy(officialUrl = "javascript:alert(1)"))
        assertTrue(badUrl is PackageBuildResult.Failure)
    }

    @Test
    fun longLetterSpansMultiplePagesAndWritesValidFile() {
        val longBody = (1..110).joinToString("\n\n") { "Absatz $it: " + "Bitte prüfen Sie diesen Antrag und die beigefügten Nachweise sorgfältig. ".repeat(2) }
        assertTrue(longBody.length <= 20_000)
        val result = SubmissionPackageBuilder.build(
            PackageRequest(
                profile = profile,
                authorityName = "Behörde",
                authorityAddress = "Anschrift",
                channel = ContactChannel.CUSTOM,
                officialUrl = "",
                templateTitle = "Allgemein",
                subject = "Umfangreicher Antrag",
                reference = "A-1",
                body = longBody,
                place = "Wiesbaden",
                dateEpochDay = LocalDate.of(2026, 5, 12).toEpochDay(),
                english = true,
            ),
        )
        assertTrue(result is PackageBuildResult.Success)
        val pkg = (result as PackageBuildResult.Success).pkg
        val pdfText = String(pkg.letterPdf, Charsets.ISO_8859_1)
        val pageCount = Regex("/Type /Page\\b").findAll(pdfText).count()
        assertTrue("expected multiple pages, got $pageCount", pageCount >= 2)
        assertTrue(pdfText.contains("/Count $pageCount"))
        assertTrue(pkg.warnings.any { it.contains("No official link") })
        assertEquals("HANDOVER.txt", pkg.manifestFileName)
        // Writes a sample file for optional external PDF validation; not part of the repository.
        runCatching { Files.write(Paths.get(System.getProperty("java.io.tmpdir"), "zeitplaner-behoerdenpost-test.pdf"), pkg.letterPdf) }
    }

    @Test
    fun packageBuilderReservesGeneratedNamesAndRejectsTooLongTextOrHttpLink() {
        val base = PackageRequest(
            profile = profile,
            authorityName = "Behörde",
            authorityAddress = "Anschrift",
            channel = ContactChannel.CUSTOM,
            officialUrl = "",
            templateTitle = "Allgemein",
            subject = "Antrag",
            reference = "",
            body = "Text",
            place = "Wiesbaden",
            dateEpochDay = LocalDate.of(2026, 5, 12).toEpochDay(),
        )
        val baseline = SubmissionPackageBuilder.build(base)
        assertTrue(baseline is PackageBuildResult.Success)
        val letterName = (baseline as PackageBuildResult.Success).pkg.letterFileName
        assertEquals("UEBERGABE.txt", baseline.pkg.manifestFileName)

        val clash = SubmissionPackageBuilder.build(
            base.copy(
                extraAttachments = listOf(
                    PackageAttachment(letterName, "%PDF-1.4 fake".toByteArray(), "Anlage"),
                    PackageAttachment("UEBERGABE.txt", "Notiz".toByteArray(), "Anlage"),
                ),
            ),
        )
        assertTrue(clash is PackageBuildResult.Success)
        val pkg = (clash as PackageBuildResult.Success).pkg
        assertEquals("UEBERGABE.txt", pkg.manifestFileName)
        assertEquals(letterName, pkg.letterFileName)
        assertEquals(2, pkg.attachments.size)
        assertTrue(pkg.attachments.none { it.fileName.equals(letterName, ignoreCase = true) })
        assertTrue(pkg.attachments.none { it.fileName.equals("UEBERGABE.txt", ignoreCase = true) })
        assertEquals(pkg.attachments.size, pkg.attachments.map { it.fileName.lowercase() }.toSet().size)
        assertTrue(String(pkg.letterPdf, Charsets.ISO_8859_1).startsWith("%PDF-1.4"))
        assertTrue(pkg.manifestText.contains("NICHT AUTOMATISCH ÜBERMITTELT"))

        val tooLong = SubmissionPackageBuilder.build(base.copy(body = "a".repeat(20_001)))
        assertTrue(tooLong is PackageBuildResult.Failure)
        assertTrue((tooLong as PackageBuildResult.Failure).errors.any { it.contains("zu lang") })
        val maxLength = SubmissionPackageBuilder.build(base.copy(body = "a".repeat(20_000)))
        assertTrue(maxLength is PackageBuildResult.Success)

        val http = SubmissionPackageBuilder.build(base.copy(officialUrl = "http://example.org/portal"))
        assertTrue(http is PackageBuildResult.Failure)
        assertTrue((http as PackageBuildResult.Failure).errors.any { it.contains("https://") })
    }

    @Test
    fun placeholderRenderingUsesProfileAndLeavesTemplateTextIntact() {
        val text = "Name: {{name}}, Anschrift: {{address}}, Stelle: {{authority}}, Zeichen: {{reference}}"
        val rendered = ApplicationCatalog.renderTemplateText(text, profile, "Wohngeldbehörde Wiesbaden", "WG-1")
        assertTrue(rendered.contains("Erika Mustermann"))
        assertTrue(rendered.contains("Musterstraße 1, 65183 Wiesbaden"))
        assertTrue(rendered.contains("Wohngeldbehörde Wiesbaden"))
        assertTrue(rendered.contains("WG-1"))
        assertNotNull(ApplicationCatalog.template("does-not-exist"))
    }
}
