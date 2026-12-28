package de.zeitplaner.desktop.update

import de.zeitplaner.desktop.AppInfo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.Duration
import java.util.Locale
import java.util.zip.ZipInputStream

data class SemanticVersion(val major: Int, val minor: Int, val patch: Int) : Comparable<SemanticVersion> {
    override fun compareTo(other: SemanticVersion): Int =
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

    override fun toString(): String = "$major.$minor.$patch"
}

data class UpdateAsset(
    val name: String,
    val downloadUrl: String,
    val size: Long,
    val sha256: String,
)

data class AvailableUpdate(
    val version: SemanticVersion,
    val tagName: String,
    val releaseName: String,
    val notes: String,
    val releaseUrl: String,
    val asset: UpdateAsset,
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val update: AvailableUpdate) : UpdateCheckResult
    data class UpToDate(val currentVersion: SemanticVersion) : UpdateCheckResult
    data class Failure(val message: String) : UpdateCheckResult
}

data class StagedUpdate(
    val version: SemanticVersion,
    val stagingRoot: Path,
    val packageDir: Path,
    val sha256: String,
)

sealed interface DownloadResult {
    data class Ready(val staged: StagedUpdate) : DownloadResult
    data class Failure(val message: String) : DownloadResult
}

/**
 * Checks the public GitHub release feed, verifies the Windows ZIP by SHA-256, and stages it for
 * replacement after ZeitPlaner exits. Only release metadata and the update ZIP are requested;
 * no local data is sent.
 */
object UpdateService {
    const val DOWNLOAD_PREFIX = "https://github.com/${AppInfo.GITHUB_OWNER}/${AppInfo.GITHUB_REPO}/releases/download/"
    const val MAX_DOWNLOAD_BYTES = 200L * 1024 * 1024
    const val MAX_EXTRACTED_BYTES = 400L * 1024 * 1024
    const val MAX_ZIP_ENTRIES = 10_000

    private val VERSION_REGEX = Regex("^v?(\\d{1,6})\\.(\\d{1,6})\\.(\\d{1,6})$")
    private val DIGEST_REGEX = Regex("^sha256:([0-9a-f]{64})$")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private class UpdateException(message: String) : Exception(message)

    fun parseVersion(text: String): SemanticVersion? {
        val match = VERSION_REGEX.matchEntire(text.trim()) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: return null
        val patch = match.groupValues[3].toIntOrNull() ?: return null
        return SemanticVersion(major, minor, patch)
    }

    fun compareVersions(left: String, right: String): Int? {
        val a = parseVersion(left) ?: return null
        val b = parseVersion(right) ?: return null
        return a.compareTo(b)
    }

    fun parseLatestRelease(jsonText: String, currentVersion: String = AppInfo.VERSION): UpdateCheckResult {
        val current = parseVersion(currentVersion)
            ?: return UpdateCheckResult.Failure("Ungültige aktuelle Version: $currentVersion")
        val root = try {
            json.parseToJsonElement(jsonText) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: return UpdateCheckResult.Failure("GitHub-Antwort konnte nicht gelesen werden.")

        if (root.boolean("draft") == true || root.boolean("prerelease") == true) {
            return UpdateCheckResult.Failure("Das neueste Release ist ein Entwurf oder eine Vorabversion.")
        }
        val tag = root.string("tag_name") ?: return UpdateCheckResult.Failure("Release ohne Tag-Namen.")
        val version = parseVersion(tag)
            ?: return UpdateCheckResult.Failure("Release-Tag „$tag“ hat nicht das Format x.y.z.")
        if (version <= current) return UpdateCheckResult.UpToDate(current)

        val expectedAssetName = "ZeitPlaner-v${version}-windows-x64.zip"
        val assets = root["assets"] as? JsonArray ?: return UpdateCheckResult.Failure("Release enthält keine Dateien.")
        val assetObject = assets.mapNotNull { it as? JsonObject }.firstOrNull { it.string("name") == expectedAssetName }
            ?: return UpdateCheckResult.Failure("Release $tag enthält kein Windows-Paket ($expectedAssetName).")

        val downloadUrl = assetObject.string("browser_download_url")
            ?: return UpdateCheckResult.Failure("Windows-Paket hat keine Download-Adresse.")
        if (!downloadUrl.startsWith(DOWNLOAD_PREFIX)) {
            return UpdateCheckResult.Failure("Windows-Paket hat eine unerwartete Download-Adresse.")
        }
        val size = (assetObject["size"] as? JsonPrimitive)?.longOrNull ?: 0L
        val digest = assetObject.string("digest")?.lowercase(Locale.ROOT)
            ?: return UpdateCheckResult.Failure("Windows-Paket hat keine SHA-256-Prüfsumme.")
        val sha256 = DIGEST_REGEX.matchEntire(digest)?.groupValues?.get(1)
            ?: return UpdateCheckResult.Failure("Windows-Paket hat eine ungültige SHA-256-Prüfsumme.")

        return UpdateCheckResult.UpdateAvailable(
            AvailableUpdate(
                version = version,
                tagName = tag,
                releaseName = root.string("name") ?: tag,
                notes = root.string("body").orEmpty(),
                releaseUrl = root.string("html_url") ?: AppInfo.RELEASES_PAGE_URL,
                asset = UpdateAsset(expectedAssetName, downloadUrl, size, sha256),
            ),
        )
    }

    fun checkForUpdates(
        currentVersion: String = AppInfo.VERSION,
        apiUrl: String = AppInfo.RELEASES_API_URL,
        client: HttpClient = defaultClient(),
    ): UpdateCheckResult {
        val request = HttpRequest.newBuilder(URI.create(apiUrl))
            .timeout(Duration.ofSeconds(15))
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "ZeitPlaner/$currentVersion (Windows)")
            .GET()
            .build()
        return try {
            val response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            if (response.statusCode() != 200) {
                UpdateCheckResult.Failure("GitHub antwortet mit HTTP ${response.statusCode()}.")
            } else {
                parseLatestRelease(response.body(), currentVersion)
            }
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            UpdateCheckResult.Failure("Update-Prüfung abgebrochen.")
        } catch (error: Exception) {
            UpdateCheckResult.Failure("Keine Verbindung zu GitHub (${error.javaClass.simpleName}).")
        }
    }

    fun downloadAndStage(
        update: AvailableUpdate,
        updatesRoot: Path = defaultUpdatesRoot(),
        client: HttpClient = defaultClient(),
        downloadPrefix: String = DOWNLOAD_PREFIX,
    ): DownloadResult {
        if (!update.asset.downloadUrl.startsWith(downloadPrefix)) {
            return DownloadResult.Failure("Unerwartete Download-Adresse.")
        }
        val safeTag = update.tagName.filter { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' }
        if (safeTag.isEmpty()) return DownloadResult.Failure("Ungültiger Release-Tag.")
        val tagDir = updatesRoot.resolve("v${update.version}").toAbsolutePath().normalize()
        val zipFile = updatesRoot.resolve("$safeTag.zip").toAbsolutePath().normalize()
        return try {
            deleteRecursively(tagDir)
            Files.createDirectories(updatesRoot)
            val request = HttpRequest.newBuilder(URI.create(update.asset.downloadUrl))
                .timeout(Duration.ofSeconds(60))
                .header("User-Agent", "ZeitPlaner/${AppInfo.VERSION} (Windows)")
                .GET()
                .build()
            val response = client.send(request, HttpResponse.BodyHandlers.ofInputStream())
            if (response.statusCode() != 200) {
                response.body().close()
                return DownloadResult.Failure("Download fehlgeschlagen (HTTP ${response.statusCode()}).")
            }
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            response.body().use { input ->
                Files.newOutputStream(zipFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_DOWNLOAD_BYTES) {
                            return DownloadResult.Failure("Update-Paket ist zu groß.")
                        }
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                    }
                }
            }
            if (total == 0L) return DownloadResult.Failure("Update-Paket ist leer.")
            if (update.asset.size > 0 && total != update.asset.size) {
                return DownloadResult.Failure("Update-Paket hat die falsche Größe ($total Bytes).")
            }
            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualSha.equals(update.asset.sha256, ignoreCase = true)) {
                return DownloadResult.Failure("SHA-256-Prüfsumme stimmt nicht überein. Das Update wurde verworfen.")
            }
            stageArchive(zipFile, updatesRoot, update.version, actualSha)
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            DownloadResult.Failure("Download abgebrochen.")
        } catch (error: Exception) {
            DownloadResult.Failure("Download fehlgeschlagen: ${error.message ?: error.javaClass.simpleName}")
        } finally {
            runCatching { Files.deleteIfExists(zipFile) }
        }
    }

    /** Extracts a downloaded ZIP into an isolated staging folder and checks the portable layout. */
    fun stageArchive(zipFile: Path, updatesRoot: Path, version: SemanticVersion, sha256: String): DownloadResult {
        val safeTag = "v$version"
        val stagingRoot = updatesRoot.resolve(safeTag).toAbsolutePath().normalize()
        return try {
            deleteRecursively(stagingRoot)
            Files.createDirectories(stagingRoot)
            var totalBytes = 0L
            var entryCount = 0
            ZipInputStream(Files.newInputStream(zipFile)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entryCount += 1
                    if (entryCount > MAX_ZIP_ENTRIES) throw UpdateException("Update-Paket enthält zu viele Dateien.")
                    val relative = entry.name.replace('\\', '/')
                    if (relative.isBlank() || relative.startsWith("/") || Regex("^[A-Za-z]:").containsMatchIn(relative)) {
                        throw UpdateException("Update-Paket enthält einen unsicheren Pfad.")
                    }
                    val target = stagingRoot.resolve(relative).normalize()
                    if (!target.startsWith(stagingRoot)) {
                        throw UpdateException("Update-Paket enthält einen unsicheren Pfad.")
                    }
                    if (entry.isDirectory) {
                        Files.createDirectories(target)
                    } else {
                        target.parent?.let { Files.createDirectories(it) }
                        Files.newOutputStream(target).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val read = zip.read(buffer)
                                if (read < 0) break
                                totalBytes += read
                                if (totalBytes > MAX_EXTRACTED_BYTES) {
                                    throw UpdateException("Update-Paket ist entpackt zu groß.")
                                }
                                output.write(buffer, 0, read)
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
            val packageDir = stagingRoot.resolve("ZeitPlaner-v${version}-windows-x64").normalize()
            val required = listOf(
                "ZeitPlaner.exe",
                "app/ZeitPlaner.jar",
                "runtime/bin/javaw.exe",
                "ZeitPlaner.bat",
                "LIESMICH.txt",
                "THIRD-PARTY-NOTICES.txt",
            )
            if (!packageDir.startsWith(stagingRoot) || required.any { !Files.isRegularFile(packageDir.resolve(it)) }) {
                throw UpdateException("Update-Paket ist unvollständig oder hat eine unerwartete Ordnerstruktur.")
            }
            DownloadResult.Ready(StagedUpdate(version, stagingRoot, packageDir, sha256))
        } catch (error: Exception) {
            runCatching { deleteRecursively(stagingRoot) }
            DownloadResult.Failure(error.message ?: "Update-Paket konnte nicht entpackt werden.")
        }
    }

    fun defaultUpdatesRoot(): Path {
        val localAppData = System.getenv("LOCALAPPDATA")
        if (!localAppData.isNullOrBlank()) return Paths.get(localAppData, "ZeitPlaner", "updates")
        return Paths.get(System.getProperty("java.io.tmpdir"), "ZeitPlaner-updates")
    }

    /** Returns the extracted portable package folder, or null in development runs. */
    fun detectInstallDir(
        startDir: Path = Paths.get("").toAbsolutePath(),
        command: String? = ProcessHandle.current().info().command().orElse(null),
    ): Path? {
        val candidates = mutableListOf<Path>()
        System.getProperty("zeitplaner.installDir")?.takeIf { it.isNotBlank() }?.let { candidates.add(Paths.get(it)) }
        candidates.add(startDir)
        command?.let { runCatching { Paths.get(it).toAbsolutePath().normalize() }.getOrNull() }?.let { executable ->
            if (executable.fileName?.toString().equals("ZeitPlaner.exe", ignoreCase = true)) {
                executable.parent?.let { candidates.add(it) }
            }
        }
        runCatching {
            val location = UpdateService::class.java.protectionDomain?.codeSource?.location
            if (location != null) {
                val path = runCatching { Paths.get(location.toURI()) }.getOrNull()
                if (path != null) {
                    val normalized = path.toAbsolutePath().normalize()
                    normalized.parent?.let { candidates.add(it) }
                    normalized.parent?.parent?.let { candidates.add(it) }
                }
            }
        }
        return candidates.firstOrNull { isPackagedInstall(it) }
    }

    fun isPackagedInstall(dir: Path): Boolean {
        val root = dir.toAbsolutePath().normalize()
        return listOf("ZeitPlaner.exe", "app/ZeitPlaner.jar", "runtime/bin/javaw.exe").all { Files.isRegularFile(root.resolve(it)) }
    }

    /** Quotes one argument for the Windows CommandLineToArgvW rules used by Java/Launch4j. */
    fun quoteWindowsArgument(argument: String): String {
        if (argument.isNotEmpty() && argument.none { it.isWhitespace() || it == '"' }) return argument
        val out = StringBuilder("\"")
        var backslashes = 0
        for (char in argument) {
            if (char == '\\') {
                backslashes += 1
            } else if (char == '"') {
                repeat(backslashes * 2 + 1) { out.append('\\') }
                out.append('"')
                backslashes = 0
            } else {
                repeat(backslashes) { out.append('\\') }
                backslashes = 0
                out.append(char)
            }
        }
        repeat(backslashes * 2) { out.append('\\') }
        return out.append('"').toString()
    }

    /** PowerShell helper that waits for this process to exit, copies the staged package, restarts. */
    fun buildApplyScript(
        processId: Long,
        installDir: Path,
        staged: StagedUpdate,
        restartArguments: List<String> = emptyList(),
    ): String {
        val target = installDir.toAbsolutePath().normalize().toString()
        val source = staged.packageDir.toAbsolutePath().normalize().toString()
        val stagingRoot = staged.stagingRoot.toAbsolutePath().normalize().toString()
        val updatesRoot = staged.stagingRoot.toAbsolutePath().normalize().parent ?: Paths.get(".")
        val exe = Paths.get(target, "ZeitPlaner.exe").toString()
        val log = updatesRoot.resolve("update-${staged.version}.log").toString()
        val argumentLine = restartArguments.joinToString(" ") { quoteWindowsArgument(it) }
        fun ps(value: String) = value.replace("'", "''")
        return """
            |${'$'}ErrorActionPreference = 'Stop'
            |${'$'}processId = $processId
            |${'$'}source = '${ps(source)}'
            |${'$'}target = '${ps(target)}'
            |${'$'}exe = '${ps(exe)}'
            |${'$'}stagingRoot = '${ps(stagingRoot)}'
            |${'$'}log = '${ps(log)}'
            |${'$'}restartArgs = '${ps(argumentLine)}'
            |function Start-ZeitPlaner {
            |  if (Test-Path -LiteralPath ${'$'}exe) {
            |    if ([string]::IsNullOrEmpty(${'$'}restartArgs)) {
            |      Start-Process -FilePath ${'$'}exe -WorkingDirectory ${'$'}target
            |    } else {
            |      Start-Process -FilePath ${'$'}exe -WorkingDirectory ${'$'}target -ArgumentList ${'$'}restartArgs
            |    }
            |  }
            |}
            |try {
            |  ${'$'}deadline = (Get-Date).AddSeconds(120)
            |  while ((Get-Process -Id ${'$'}processId -ErrorAction SilentlyContinue) -and ((Get-Date) -lt ${'$'}deadline)) { Start-Sleep -Milliseconds 500 }
            |  if (Get-Process -Id ${'$'}processId -ErrorAction SilentlyContinue) { throw 'ZeitPlaner wurde nicht beendet.' }
            |  ${'$'}robocopy = Join-Path ${'$'}env:SystemRoot 'System32\robocopy.exe'
            |  & ${'$'}robocopy ${'$'}source ${'$'}target /E /IS /IT /COPY:DAT /R:10 /W:1 /NFL /NDL /NJH /NJS /NP | Out-Null
            |  if (${'$'}LASTEXITCODE -ge 8) { throw "Kopieren fehlgeschlagen (Robocopy-Code ${'$'}LASTEXITCODE)." }
            |  Start-ZeitPlaner
            |} catch {
            |  Add-Content -LiteralPath ${'$'}log -Value ((Get-Date -Format o) + ' ' + ${'$'}_.Exception.Message)
            |  Start-ZeitPlaner
            |} finally {
            |  Start-Sleep -Seconds 1
            |  if (Test-Path -LiteralPath ${'$'}stagingRoot) { Remove-Item -LiteralPath ${'$'}stagingRoot -Recurse -Force -ErrorAction SilentlyContinue }
            |}
            |""".trimMargin()
    }

    /** Starts the hidden PowerShell updater; the current process must exit afterwards. */
    fun launchApplyScript(
        processId: Long,
        installDir: Path,
        staged: StagedUpdate,
        restartArguments: List<String> = emptyList(),
    ): Result<Path> = runCatching {
        val updatesRoot = staged.stagingRoot.toAbsolutePath().normalize().parent
            ?: throw IllegalStateException("Update-Ordner nicht gefunden.")
        val script = updatesRoot.resolve("apply-${staged.version}.ps1")
        val content = buildApplyScript(processId, installDir, staged, restartArguments)
        val utf8Bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        Files.write(script, utf8Bom + content.toByteArray(StandardCharsets.UTF_8))
        ProcessBuilder(
            "powershell.exe",
            "-NoProfile",
            "-NonInteractive",
            "-ExecutionPolicy",
            "Bypass",
            "-WindowStyle",
            "Hidden",
            "-File",
            script.toAbsolutePath().toString(),
        ).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        script
    }

    private fun defaultClient(): HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    private fun deleteRecursively(path: Path) {
        if (!Files.exists(path)) return
        Files.walk(path).use { stream ->
            stream.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
        }
    }

    private fun JsonObject.string(name: String): String? =
        (this[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }

    private fun JsonObject.boolean(name: String): Boolean? =
        (this[name] as? JsonPrimitive)?.booleanOrNull
}
