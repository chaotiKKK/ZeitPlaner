package de.zeitplaner.desktop.update

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetSocketAddress
import java.net.http.HttpClient
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class UpdateServiceTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val assetUrl = "https://github.com/chaotiKKK/ZeitPlaner/releases/download/v1.6.0/ZeitPlaner-v1.6.0-windows-x64.zip"
    private val sha = "a".repeat(64)

    private fun releaseJson(
        tag: String = "v1.6.0",
        assetName: String = "ZeitPlaner-v1.6.0-windows-x64.zip",
        downloadUrl: String = assetUrl,
        digest: String? = "sha256:$sha",
        draft: Boolean = false,
        prerelease: Boolean = false,
        assetSize: Long = 12345,
    ): String = buildString {
        append("""{"tag_name":"$tag","name":"ZeitPlaner 1.6.0","body":"Hinweise","draft":$draft,"prerelease":$prerelease,""" )
        append(""""html_url":"https://github.com/chaotiKKK/ZeitPlaner/releases/tag/$tag","assets":[{""")
        append(""""name":"$assetName","browser_download_url":"$downloadUrl","size":$assetSize""")
        if (digest != null) append(""","digest":"$digest"""")
        append("}]}")
    }

    private fun update(version: String = "1.6.0", url: String = assetUrl, size: Long = 0, sha256: String = sha): AvailableUpdate =
        AvailableUpdate(
            version = UpdateService.parseVersion(version)!!,
            tagName = "v$version",
            releaseName = "ZeitPlaner $version",
            notes = "",
            releaseUrl = "https://github.com/chaotiKKK/ZeitPlaner/releases/tag/v$version",
            asset = UpdateAsset("ZeitPlaner-v$version-windows-x64.zip", url, size, sha256),
        )

    private fun zipEntries(version: String = "1.6.0", root: String = "ZeitPlaner-v$version-windows-x64"): Map<String, ByteArray> = mapOf(
        "$root/ZeitPlaner.exe" to byteArrayOf(1, 2, 3),
        "$root/app/ZeitPlaner.jar" to byteArrayOf(4, 5, 6),
        "$root/runtime/bin/javaw.exe" to byteArrayOf(7, 8, 9),
        "$root/ZeitPlaner.bat" to "echo test".toByteArray(),
        "$root/LIESMICH.txt" to "liesmich".toByteArray(),
        "$root/THIRD-PARTY-NOTICES.txt" to "notices".toByteArray(),
    )

    private fun createZip(name: String, entries: Map<String, ByteArray>): Path {
        val file = temp.newFile(name).toPath()
        ZipOutputStream(Files.newOutputStream(file)).use { zip ->
            entries.forEach { (entryName, bytes) ->
                zip.putNextEntry(ZipEntry(entryName))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return file
    }

    @Test
    fun parseVersionAcceptsPrefixAndRejectsInvalidValues() {
        assertEquals(SemanticVersion(1, 6, 0), UpdateService.parseVersion("v1.6.0"))
        assertEquals(SemanticVersion(12, 0, 3), UpdateService.parseVersion("12.0.3"))
        assertNull(UpdateService.parseVersion("1.6"))
        assertNull(UpdateService.parseVersion("1.6.0-beta"))
        assertNull(UpdateService.parseVersion("latest"))
        assertEquals(-1, UpdateService.compareVersions("1.5.0", "1.6.0"))
        assertEquals(1, UpdateService.compareVersions("1.10.0", "1.9.9"))
        assertEquals(0, UpdateService.compareVersions("v1.6.0", "1.6.0"))
        assertNull(UpdateService.compareVersions("bad", "1.0.0"))
    }

    @Test
    fun parseLatestReleaseReturnsAvailableWindowsUpdate() {
        val result = UpdateService.parseLatestRelease(releaseJson(), "1.5.0")
        val available = result as UpdateCheckResult.UpdateAvailable
        assertEquals(SemanticVersion(1, 6, 0), available.update.version)
        assertEquals("v1.6.0", available.update.tagName)
        assertEquals("ZeitPlaner 1.6.0", available.update.releaseName)
        assertEquals("Hinweise", available.update.notes)
        assertEquals(sha, available.update.asset.sha256)
        assertEquals(12345L, available.update.asset.size)
        assertEquals(assetUrl, available.update.asset.downloadUrl)
    }

    @Test
    fun parseLatestReleaseReportsUpToDateForSameOrOlderVersion() {
        val same = UpdateService.parseLatestRelease(releaseJson(tag = "v1.6.0"), "1.6.0")
        assertTrue(same is UpdateCheckResult.UpToDate)
        val older = UpdateService.parseLatestRelease(releaseJson(tag = "v1.5.0", assetName = "ZeitPlaner-v1.5.0-windows-x64.zip"), "1.6.0")
        assertTrue(older is UpdateCheckResult.UpToDate)
    }

    @Test
    fun parseLatestReleaseRejectsDraftAndPrerelease() {
        val draft = UpdateService.parseLatestRelease(releaseJson(draft = true), "1.5.0")
        assertTrue(draft is UpdateCheckResult.Failure)
        val prerelease = UpdateService.parseLatestRelease(releaseJson(prerelease = true), "1.5.0")
        assertTrue(prerelease is UpdateCheckResult.Failure)
    }

    @Test
    fun parseLatestReleaseRejectsMissingOrForeignWindowsAsset() {
        val missing = UpdateService.parseLatestRelease(releaseJson(assetName = "ZeitPlaner-v1.6.0-release.apk"), "1.5.0")
        assertTrue(missing is UpdateCheckResult.Failure)
        val foreign = UpdateService.parseLatestRelease(
            releaseJson(downloadUrl = "https://example.com/ZeitPlaner-v1.6.0-windows-x64.zip"),
            "1.5.0",
        )
        assertTrue(foreign is UpdateCheckResult.Failure)
    }

    @Test
    fun parseLatestReleaseRequiresValidSha256Digest() {
        val missing = UpdateService.parseLatestRelease(releaseJson(digest = null), "1.5.0")
        assertTrue(missing is UpdateCheckResult.Failure)
        val invalid = UpdateService.parseLatestRelease(releaseJson(digest = "sha256:not-a-hash"), "1.5.0")
        assertTrue(invalid is UpdateCheckResult.Failure)
        val md5 = UpdateService.parseLatestRelease(releaseJson(digest = "md5:" + "a".repeat(32)), "1.5.0")
        assertTrue(md5 is UpdateCheckResult.Failure)
    }

    @Test
    fun parseLatestReleaseHandlesInvalidJson() {
        val result = UpdateService.parseLatestRelease("not json", "1.5.0")
        assertTrue(result is UpdateCheckResult.Failure)
        val noTag = UpdateService.parseLatestRelease("""{"assets":[]}""", "1.5.0")
        assertTrue(noTag is UpdateCheckResult.Failure)
    }

    @Test
    fun stageArchiveExtractsCompletePackage() {
        val zip = createZip("valid.zip", zipEntries())
        val root = temp.newFolder("updates").toPath()
        val result = UpdateService.stageArchive(zip, root, SemanticVersion(1, 6, 0), sha)
        val ready = result as DownloadResult.Ready
        assertEquals("v1.6.0", ready.staged.stagingRoot.fileName.toString())
        assertTrue(Files.isRegularFile(ready.staged.packageDir.resolve("ZeitPlaner.exe")))
        assertTrue(Files.isRegularFile(ready.staged.packageDir.resolve("runtime/bin/javaw.exe")))
        assertEquals(sha, ready.staged.sha256)
        assertNotNull(UpdateService.detectInstallDir(ready.staged.packageDir, null))
    }

    @Test
    fun stageArchiveRejectsPathTraversalAndIncompletePackages() {
        val unsafe = zipEntries() + mapOf("../evil.txt" to byteArrayOf(1))
        val root = temp.newFolder("updates-unsafe").toPath()
        val traversal = UpdateService.stageArchive(createZip("unsafe.zip", unsafe), root, SemanticVersion(1, 6, 0), sha)
        assertTrue(traversal is DownloadResult.Failure)
        assertFalse(Files.exists(root.resolve("evil.txt")))

        val incomplete = zipEntries().filterKeys { !it.endsWith("runtime/bin/javaw.exe") }
        val root2 = temp.newFolder("updates-incomplete").toPath()
        val missing = UpdateService.stageArchive(createZip("incomplete.zip", incomplete), root2, SemanticVersion(1, 6, 0), sha)
        assertTrue(missing is DownloadResult.Failure)
        assertFalse(Files.exists(root2.resolve("v1.6.0")))
    }

    @Test
    fun downloadAndStageVerifiesChecksumAndSize() {
        val zipped = createZip("served.zip", zipEntries())
        val bytes = Files.readAllBytes(zipped)
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/asset.zip") { exchange ->
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val base = "http://127.0.0.1:${server.address.port}/"
            val url = base + "asset.zip"
            val root = temp.newFolder("download-ok").toPath()
            val ok = UpdateService.downloadAndStage(
                update(url = url, size = bytes.size.toLong(), sha256 = digest),
                root,
                HttpClient.newHttpClient(),
                downloadPrefix = base,
            )
            val ready = ok as DownloadResult.Ready
            assertTrue(Files.isRegularFile(ready.staged.packageDir.resolve("app/ZeitPlaner.jar")))
            assertFalse(Files.exists(root.resolve("v1.6.0.zip")))

            val wrongRoot = temp.newFolder("download-bad").toPath()
            val bad = UpdateService.downloadAndStage(
                update(url = url, size = bytes.size.toLong(), sha256 = "b".repeat(64)),
                wrongRoot,
                HttpClient.newHttpClient(),
                downloadPrefix = base,
            )
            assertTrue(bad is DownloadResult.Failure)
            assertFalse(Files.exists(wrongRoot.resolve("v1.6.0")))

            val wrongSize = UpdateService.downloadAndStage(
                update(url = url, size = bytes.size.toLong() + 1, sha256 = digest),
                temp.newFolder("download-size").toPath(),
                HttpClient.newHttpClient(),
                downloadPrefix = base,
            )
            assertTrue(wrongSize is DownloadResult.Failure)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun downloadAndStageRejectsForeignHostAndBadTag() {
        val foreign = UpdateService.downloadAndStage(update(url = "https://example.com/a.zip"), temp.newFolder("foreign").toPath())
        assertTrue(foreign is DownloadResult.Failure)
        val badTag = update().copy(tagName = "../../evil")
        val result = UpdateService.downloadAndStage(badTag, temp.newFolder("tag").toPath())
        assertTrue(result is DownloadResult.Failure)
    }

    @Test
    fun detectInstallDirOnlyAcceptsCompletePortableLayout() {
        val empty = temp.newFolder("dev").toPath()
        assertNull(UpdateService.detectInstallDir(empty, null))
        val install = temp.newFolder("portable").toPath()
        Files.write(install.resolve("ZeitPlaner.exe"), byteArrayOf(1))
        assertNull(UpdateService.detectInstallDir(install, null))
        Files.createDirectories(install.resolve("app"))
        Files.write(install.resolve("app/ZeitPlaner.jar"), byteArrayOf(1))
        Files.createDirectories(install.resolve("runtime/bin"))
        Files.write(install.resolve("runtime/bin/javaw.exe"), byteArrayOf(1))
        assertEquals(install.toAbsolutePath().normalize(), UpdateService.detectInstallDir(install, null)?.toAbsolutePath()?.normalize())
        assertEquals(
            install.toAbsolutePath().normalize(),
            UpdateService.detectInstallDir(empty, install.resolve("ZeitPlaner.exe").toString())?.toAbsolutePath()?.normalize(),
        )
    }

    @Test
    fun applyScriptWaitsCopiesRestartsAndEscapesQuotes() {
        val root = temp.newFolder("apply-root").toPath()
        val install = temp.newFolder("My 'ZeitPlaner'").toPath()
        val packageDir = root.resolve("v1.6.0/ZeitPlaner-v1.6.0-windows-x64")
        Files.createDirectories(packageDir)
        val staged = StagedUpdate(SemanticVersion(1, 6, 0), root.resolve("v1.6.0"), packageDir, sha)
        val script = UpdateService.buildApplyScript(
            4242L,
            install,
            staged,
            listOf("--data-dir=C:\\Users\\Max Mustermann\\Daten", "--english"),
        )
        assertTrue(script.contains("\$processId = 4242"))
        assertTrue(script.contains("Get-Process -Id \$processId"))
        assertTrue(script.contains("Start-Process -FilePath \$exe"))
        assertTrue(script.contains("-ArgumentList \$restartArgs"))
        assertTrue(script.contains("\"--data-dir=C:\\Users\\Max Mustermann\\Daten\" --english"))
        assertTrue(script.contains("robocopy"))
        assertTrue(script.contains("/E /IS /IT /COPY:DAT"))
        assertTrue(script.contains("My ''ZeitPlaner''"))
        assertTrue(script.contains("Remove-Item -LiteralPath \$stagingRoot"))
        assertTrue(script.contains("update-1.6.0.log"))
        assertFalse(script.contains("../"))
    }

    @Test
    fun windowsArgumentQuotingHandlesSpacesQuotesAndTrailingSlashes() {
        assertEquals("--english", UpdateService.quoteWindowsArgument("--english"))
        assertEquals("\"--data-dir=C:\\My Data\"", UpdateService.quoteWindowsArgument("--data-dir=C:\\My Data"))
        assertEquals("\"a\\\\\\\"b\"", UpdateService.quoteWindowsArgument("a\\\"b"))
        assertEquals("\"C:\\My Dir\\\\\"", UpdateService.quoteWindowsArgument("C:\\My Dir\\"))
        assertEquals("\"\"", UpdateService.quoteWindowsArgument(""))
    }
}
