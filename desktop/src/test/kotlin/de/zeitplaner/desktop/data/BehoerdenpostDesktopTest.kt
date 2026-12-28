package de.zeitplaner.desktop.data

import de.zeitplaner.app.domain.behoerdenpost.ApplicationCatalog
import de.zeitplaner.desktop.model.DApplicantProfile
import de.zeitplaner.desktop.model.DBehoerdenpostSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.time.LocalDate

class BehoerdenpostDesktopTest {

    private fun newStore(): Pair<DesktopStore, java.nio.file.Path> {
        val dir = Files.createTempDirectory("zeitplaner-behoerdenpost-test-")
        val file = dir.resolve("zeitplaner.json")
        val store = DesktopStore(file)
        store.load()
        return store to dir
    }

    @Test
    fun importsStatementsFromFolderDeduplicatesAndStoresMetadata() {
        val (store, dir) = newStore()
        val bankFolder = dir.resolve("bank-export")
        Files.createDirectories(bankFolder)
        val csv = bankFolder.resolve("Kontoauszug_2026-05.csv")
        Files.writeString(
            csv,
            "Buchungstag;Auftraggeber/Empfänger;Betrag;Währung\n05.05.2026;Arbeitgeber;1500,00;EUR\n10.05.2026;Vermieter;-250,50;EUR\n",
        )
        val pdf = bankFolder.resolve("Taunus_Sparkasse_Kontoauszug_2026-04.pdf")
        Files.write(pdf, "%PDF-1.4\nfake statement\n".toByteArray())
        Files.writeString(bankFolder.resolve("notiz.exe"), "skip me")

        store.saveBehoerdenpostSettings(DBehoerdenpostSettings(inboxFolder = bankFolder.toString(), autoImport = true))
        val first = store.scanBankInbox(now = 1_000L)
        assertEquals(2, first.imported)
        assertEquals(0, first.skipped)
        assertEquals(2, store.data.bankStatements.size)
        val csvEntry = store.data.bankStatements.first { it.fileName == "Kontoauszug_2026-05.csv" }
        assertEquals("CSV", csvEntry.format)
        assertEquals(2, csvEntry.transactionCount)
        assertEquals(150000L, csvEntry.creditsCents)
        assertEquals(25050L, csvEntry.debitsCents)
        assertEquals("FOLDER", csvEntry.source)
        assertEquals(LocalDate.of(2026, 5, 5).toEpochDay(), csvEntry.periodFromEpochDay)
        assertEquals(LocalDate.of(2026, 5, 10).toEpochDay(), csvEntry.periodToEpochDay)
        assertTrue(Files.isRegularFile(store.bankStatementDir().resolve(csvEntry.storedName)))
        val pdfEntry = store.data.bankStatements.first { it.fileName == "Taunus_Sparkasse_Kontoauszug_2026-04.pdf" }
        assertEquals("PDF", pdfEntry.format)
        assertEquals("Taunus Sparkasse", pdfEntry.bank)
        assertEquals(LocalDate.of(2026, 4, 1).toEpochDay(), pdfEntry.periodFromEpochDay)
        assertEquals(LocalDate.of(2026, 4, 30).toEpochDay(), pdfEntry.periodToEpochDay)
        assertEquals(1000L, store.data.behoerdenpostSettings.lastScanAt)
        assertEquals(2, store.data.behoerdenpostSettings.lastScanImported)

        val second = store.scanBankInbox(now = 2_000L)
        assertEquals(0, second.imported)
        assertEquals(2, second.duplicates)
        assertEquals(2, store.data.bankStatements.size)

        val manual = store.importBankStatements(listOf(csv, bankFolder.resolve("notiz.exe")), "MANUAL", now = 3_000L)
        assertEquals(0, manual.imported)
        assertEquals(1, manual.duplicates)
        assertEquals(1, manual.skipped)
        assertEquals(1, manual.errors.size)
        assertTrue(manual.errors.first().contains("notiz.exe"))

        val id = csvEntry.id
        store.deleteBankStatement(id)
        assertEquals(1, store.data.bankStatements.size)
        assertFalse(Files.exists(store.bankStatementDir().resolve(csvEntry.storedName)))
        assertTrue("source file in bank folder stays untouched", Files.exists(csv))
    }

    @Test
    fun createsHandoverPackageAndTracksManualSubmission() {
        val (store, dir) = newStore()
        store.saveApplicantProfile(
            DApplicantProfile(
                fullName = "Erika Mustermann",
                street = "Musterstraße 1",
                postalCode = "65183",
                city = "Wiesbaden",
                email = "erika@example.org",
                phone = "0611 123456",
                place = "Wiesbaden",
            ),
        )
        val statementFile = dir.resolve("Kontoauszug_2026-05.pdf")
        Files.write(statementFile, "%PDF-1.4\nstatement\n".toByteArray())
        assertEquals(1, store.importBankStatements(listOf(statementFile), now = 1_000L).imported)
        val statement = store.data.bankStatements.first()
        val extra = dir.resolve("Mietvertrag.pdf")
        Files.write(extra, "%PDF-1.4\nrent contract\n".toByteArray())

        val outcome = store.createSubmissionPackage(
            templateId = "wohngeld-erst",
            authorityId = "wohngeld",
            subject = "Antrag auf Wohngeld",
            body = "hiermit beantrage ich Wohngeld.",
            reference = "WG-1",
            statementIds = listOf(statement.id),
            extraFiles = listOf(extra),
            now = 1_700_000_000_000L,
            dateEpochDay = LocalDate.of(2026, 5, 12).toEpochDay(),
        )
        assertTrue(outcome is SubmissionPackageOutcome.Success)
        val success = outcome as SubmissionPackageOutcome.Success
        assertEquals(1, store.data.submissions.size)
        assertEquals("PREPARED", success.log.status)
        assertEquals("ONLINE_SERVICE", success.log.channel)
        assertTrue(success.log.officialUrl.startsWith("https://www.wiesbaden.de/"))
        val packageDir = java.nio.file.Path.of(success.packageDir)
        assertTrue(Files.isDirectory(packageDir))
        assertTrue(success.pdfPath.endsWith(".pdf"))
        assertTrue(Files.size(java.nio.file.Path.of(success.pdfPath)) > 800)
        val letterText = String(Files.readAllBytes(java.nio.file.Path.of(success.pdfPath)), Charsets.ISO_8859_1)
        assertTrue(letterText.contains("%PDF-1.4"))
        assertTrue(Files.isRegularFile(packageDir.resolve("Kontoauszug_2026-05.pdf")))
        assertTrue(Files.isRegularFile(packageDir.resolve("Mietvertrag.pdf")))
        val manifest = Files.readString(packageDir.resolve("UEBERGABE.txt"))
        assertTrue(manifest.contains("NICHT AUTOMATISCH ÜBERMITTELT"))
        assertTrue(manifest.contains("Wohngeld"))
        assertTrue(manifest.contains("Kontoauszug_2026-05.pdf"))
        assertEquals(listOf("Kontoauszug_2026-05.pdf", "Mietvertrag.pdf"), success.log.fileNames.drop(1))

        store.markSubmissionSubmitted(success.log.id, true, "Eingang-123", now = 1_700_000_100_000L)
        val submitted = store.data.submissions.first { it.id == success.log.id }
        assertEquals("SUBMITTED", submitted.status)
        assertEquals(1_700_000_100_000L, submitted.submittedAt)
        assertEquals("Eingang-123", submitted.reference)

        store.markSubmissionSubmitted(success.log.id, false, "Eingang-123")
        val reset = store.data.submissions.first { it.id == success.log.id }
        assertEquals("PREPARED", reset.status)
        assertEquals(null, reset.submittedAt)
    }

    @Test
    fun createsPackageForWiesbadenMailboxAndCustomRecipient() {
        val (store, dir) = newStore()
        store.saveApplicantProfile(DApplicantProfile("Erika Mustermann", "Musterstraße 1", "65183", "Wiesbaden"))
        val statement = dir.resolve("Kontoauszug_2026-05.pdf")
        Files.write(statement, "%PDF-1.4\nstatement\n".toByteArray())
        store.importBankStatements(listOf(statement))

        val mailbox = store.createSubmissionPackage(
            templateId = "buergergeld-neu",
            authorityId = "jobcenter",
            subject = "Antrag auf Bürgergeld",
            body = "hiermit beantrage ich Bürgergeld.",
            reference = "",
            statementIds = store.data.bankStatements.map { it.id },
            dateEpochDay = LocalDate.of(2026, 5, 12).toEpochDay(),
        )
        assertTrue(mailbox is SubmissionPackageOutcome.Success)
        val mailboxSuccess = mailbox as SubmissionPackageOutcome.Success
        assertEquals("WIESBADEN_DIGITAL_MAILBOX", mailboxSuccess.log.channel)
        assertEquals("https://stadtverwaltung.wiesbaden.de:8443/civ.public/start.html?oe=00.00.WI&mode=cc&cc_key=DigitalerBriefkasten", mailboxSuccess.log.officialUrl)
        assertTrue(mailboxSuccess.instructions.any { it.contains("Automatischer Versand nicht möglich") })
        assertTrue(mailboxSuccess.instructions.any { it.contains("Briefkasten") })

        val custom = store.createSubmissionPackage(
            templateId = "allgemein",
            authorityId = "custom",
            subject = "Anfrage",
            body = "hiermit frage ich an.",
            reference = "X-1",
            statementIds = emptyList(),
            customName = "Stadtentwässerung Musterstadt",
            customAddress = "Kanalstraße 2\n12345 Musterstadt",
            customUrl = "https://example.org/portal",
            dateEpochDay = LocalDate.of(2026, 5, 12).toEpochDay(),
        )
        assertTrue(custom is SubmissionPackageOutcome.Success)
        val customSuccess = custom as SubmissionPackageOutcome.Success
        assertEquals("Stadtentwässerung Musterstadt", customSuccess.log.authorityName)
        assertEquals("CUSTOM", customSuccess.log.channel)
        assertEquals("https://example.org/portal", customSuccess.log.officialUrl)

        val invalid = store.createSubmissionPackage(
            templateId = "allgemein",
            authorityId = "custom",
            subject = "",
            body = "",
            reference = "",
            statementIds = emptyList(),
            customName = "",
        )
        assertTrue(invalid is SubmissionPackageOutcome.Failure)
        assertTrue((invalid as SubmissionPackageOutcome.Failure).errors.isNotEmpty())
    }

    @Test
    fun oldDataFileWithoutAmtspostFieldsStillLoads() {
        val dir = Files.createTempDirectory("zeitplaner-old-data-")
        val file = dir.resolve("zeitplaner.json")
        Files.writeString(file, """{"schemaVersion":1,"categories":[],"tasks":[],"documents":[],"settings":{"darkMode":true}}""")
        val store = DesktopStore(file)
        store.load()
        assertTrue(store.data.categories.isNotEmpty())
        assertTrue(store.data.bankStatements.isEmpty())
        assertTrue(store.data.submissions.isEmpty())
        assertEquals("", store.data.applicantProfile.fullName)
        assertFalse(store.data.behoerdenpostSettings.autoImport)
        assertTrue(store.data.settings.darkMode)
        assertNotNull(ApplicationCatalog.authority("wiesbaden-briefkasten"))
    }
}
