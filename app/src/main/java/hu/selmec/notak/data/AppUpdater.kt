package hu.selmec.notak.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import hu.selmec.notak.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val version: String,
    val tagName: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val apkUrl: String,
    val apkName: String,
    val apkSizeBytes: Long,
)

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val downloadUrl: String = "",
)

sealed interface CheckReleaseResult {
    data class UpdateAvailable(val release: ReleaseInfo) : CheckReleaseResult
    data object UpToDate : CheckReleaseResult
    data class Error(val message: String) : CheckReleaseResult
}

enum class InstallLaunchResult {
    LAUNCHED,
    NEEDS_PERMISSION,
    MISSING_FILE,
}

class AppUpdater(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val updatesDir: File
        get() = File(context.cacheDir, "updates").apply { mkdirs() }

    fun cachedApkFile(version: String): File {
        val safeVer = version.replace(Regex("[^0-9A-Za-z._-]"), "_")
        return File(updatesDir, "SelmeciNotak-v$safeVer.apk")
    }

    /** Régi vagy már telepített frissítési APK-k eltakarítása a gyorsítótárból. */
    fun cleanupOldApks(currentVersion: String = BuildConfig.VERSION_NAME) {
        val dir = File(context.cacheDir, "updates")
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".tmp")) {
                file.delete()
                return@forEach
            }
            val match = Regex("SelmeciNotak-v(.+)\\.apk$").find(file.name)
            val fileVer = match?.groupValues?.getOrNull(1)
            if (fileVer == null || !isNewerVersion(fileVer, currentVersion)) {
                file.delete()
            }
        }
    }

    suspend fun checkLatestRelease(
        currentVersion: String = BuildConfig.VERSION_NAME,
    ): CheckReleaseResult = withContext(Dispatchers.IO) {
        try {
            val conn = openConnection(LATEST_RELEASE_API, accept = "application/vnd.github+json")
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    return@withContext CheckReleaseResult.Error("Nem sikerült elérni a frissítési szervert (HTTP $code).")
                }
                val payload = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val dto = json.decodeFromString<GitHubReleaseDto>(payload)
                if (dto.draft || dto.prerelease || dto.tagName.isBlank()) {
                    return@withContext CheckReleaseResult.UpToDate
                }
                val remoteVersion = normalizeVersion(dto.tagName)
                if (!isNewerVersion(remoteVersion, currentVersion)) {
                    return@withContext CheckReleaseResult.UpToDate
                }
                val apkAsset = dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                    ?: return@withContext CheckReleaseResult.UpToDate
                val info = ReleaseInfo(
                    version = remoteVersion,
                    tagName = dto.tagName,
                    title = dto.name.ifBlank { "Selmeci Nóták ${dto.tagName}" },
                    notes = cleanMarkdownNotes(dto.body),
                    htmlUrl = dto.htmlUrl.ifBlank { RELEASES_PAGE_URL },
                    apkUrl = apkAsset.downloadUrl,
                    apkName = apkAsset.name,
                    apkSizeBytes = apkAsset.size,
                )
                CheckReleaseResult.UpdateAvailable(info)
            } finally {
                conn.disconnect()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            CheckReleaseResult.Error("Nincs internetkapcsolat vagy a GitHub jelenleg nem érhető el.")
        }
    }

    suspend fun downloadApk(
        release: ReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val targetFile = cachedApkFile(release.version)
        if (targetFile.exists() && release.apkSizeBytes > 0L && targetFile.length() == release.apkSizeBytes) {
            onProgress(release.apkSizeBytes, release.apkSizeBytes)
            return@withContext targetFile
        }
        val tmpFile = File(updatesDir, "${targetFile.name}.tmp")
        if (tmpFile.exists()) tmpFile.delete()

        val conn = openConnection(release.apkUrl, accept = "application/octet-stream", readTimeoutMs = 30_000)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Letöltési hiba (HTTP $code)")
            }
            val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
            var downloaded = 0L
            var lastReported = 0L
            val buf = ByteArray(32 * 1024)
            conn.inputStream.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buf)
                        if (read < 0) break
                        output.write(buf, 0, read)
                        downloaded += read
                        if (downloaded - lastReported >= 128 * 1024 || downloaded == totalBytes) {
                            onProgress(downloaded, totalBytes)
                            lastReported = downloaded
                        }
                    }
                    output.flush()
                }
            }
            onProgress(downloaded, totalBytes.coerceAtLeast(downloaded))
            if (targetFile.exists()) targetFile.delete()
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }
            targetFile
        } catch (e: Throwable) {
            tmpFile.delete()
            throw e
        } finally {
            conn.disconnect()
        }
    }

    fun canInstallPackages(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun launchApkInstaller(apkFile: File): InstallLaunchResult {
        if (!apkFile.exists() || apkFile.length() == 0L) return InstallLaunchResult.MISSING_FILE
        if (!canInstallPackages()) return InstallLaunchResult.NEEDS_PERMISSION

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return InstallLaunchResult.LAUNCHED
    }

    fun openInstallPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openInBrowser(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun openConnection(
        initialUrl: String,
        accept: String,
        connectTimeoutMs: Int = 8_000,
        readTimeoutMs: Int = 12_000,
    ): HttpURLConnection {
        var urlStr = initialUrl
        repeat(5) {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", "SelmeciNotak-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) {
                    throw IllegalStateException("Üres átirányítás (HTTP $code)")
                }
                urlStr = URL(URL(urlStr), loc).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Túl sok átirányítás")
    }

    companion object {
        private const val LATEST_RELEASE_API =
            "https://api.github.com/repos/DozsaImreMark04/SelmeciNotak/releases/latest"
        private const val RELEASES_PAGE_URL =
            "https://github.com/DozsaImreMark04/SelmeciNotak/releases/latest"

        fun normalizeVersion(raw: String): String =
            raw.trim().removePrefix("v").removePrefix("V")

        fun isNewerVersion(remote: String, current: String): Boolean {
            val r = parseSemVer(remote)
            val c = parseSemVer(current)
            val maxLen = maxOf(r.size, c.size)
            for (i in 0 until maxLen) {
                val rv = r.getOrElse(i) { 0 }
                val cv = c.getOrElse(i) { 0 }
                if (rv != cv) return rv > cv
            }
            return false
        }

        private fun parseSemVer(v: String): List<Int> =
            normalizeVersion(v)
                .substringBefore('-')
                .substringBefore('+')
                .split('.')
                .map { it.toIntOrNull() ?: 0 }

        private fun cleanMarkdownNotes(md: String): String =
            md.lineSequence()
                .map { line ->
                    val t = line.trim()
                    when {
                        t.startsWith("## ") -> ""
                        t.startsWith("### ") -> t.removePrefix("### ").trim()
                        t.startsWith("- ") -> "• " + t.removePrefix("- ").trim()
                        else -> t
                    }
                }
                .map { it.replace("**", "").replace("`", "") }
                .filterNot { it.startsWith("Selmeci Nóták v") }
                .joinToString("\n")
                .replace(Regex("\n{3,}"), "\n\n")
                .trim()
    }
}
