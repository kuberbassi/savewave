package com.kuberbassi.savewave.updater

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class AndroidUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val updateAvailable: Boolean,
    val releaseUrl: String,
    val downloadUrl: String?,
    val assetName: String?,
    val assetSize: Long,
    val sha256Digest: String?,
    val notes: String,
)

data class SelectedAsset(
    val name: String,
    val downloadUrl: String,
    val size: Long,
    val sha256Digest: String?,
)

sealed class UpdateInstallResult {
    data object StartedUnattended : UpdateInstallResult()
    data object NeedsInstallPermission : UpdateInstallResult()
    data object NeedsUserConfirmation : UpdateInstallResult()
    data class Failed(val reason: String) : UpdateInstallResult()
}

object AppUpdater {
    const val REPO_URL = "https://github.com/kuberbassi/savewave"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/kuberbassi/savewave/releases/latest"
    private const val PREFS_NAME = "savewave_updater"
    private const val KEY_AUTO_UPDATE = "auto_update_enabled"
    private const val UPDATES_SUBDIR = "updates"

    fun isAutoUpdateEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_UPDATE, true)

    fun setAutoUpdateEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_UPDATE, enabled)
            .apply()
    }

    fun installedVersion(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.0.0"
    }.getOrDefault("0.0.0")

    fun parseSemverTuple(raw: String): Triple<Long, Long, Long>? {
        val cleaned = raw.trim().trimStart('v', 'V')
        val core = cleaned.substringBefore('-').substringBefore('+')
        val parts = core.split('.')
        val major = parts.getOrNull(0)?.toLongOrNull() ?: return null
        val minor = parts.getOrNull(1)?.toLongOrNull() ?: 0L
        val patch = parts.getOrNull(2)?.toLongOrNull() ?: 0L
        return Triple(major, minor, patch)
    }

    fun isNewerVersion(current: String, latest: String): Boolean {
        val cur = parseSemverTuple(current) ?: return false
        val lat = parseSemverTuple(latest) ?: return false
        return when {
            lat.first != cur.first -> lat.first > cur.first
            lat.second != cur.second -> lat.second > cur.second
            else -> lat.third > cur.third
        }
    }

    fun isAllowedDownloadUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("https://github.com/kuberbassi/savewave/releases/download/") ||
            trimmed.startsWith("https://objects.githubusercontent.com/") ||
            trimmed.startsWith("https://release-assets.githubusercontent.com/")
    }

    fun selectApkAsset(assets: JSONArray): SelectedAsset? {
        fun pick(predicate: (String) -> Boolean): SelectedAsset? {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                if (!predicate(name.lowercase())) continue
                val url = asset.optString("browser_download_url", "")
                if (url.isBlank()) continue
                val size = asset.optLong("size", 0L)
                val rawDigest = asset.optString("digest", "")
                val digest = rawDigest
                    .takeIf { it.startsWith("sha256:", ignoreCase = true) }
                    ?.substringAfter(':')
                    ?.lowercase()
                return SelectedAsset(name = name, downloadUrl = url, size = size, sha256Digest = digest)
            }
            return null
        }

        // Standard name: Savewave-<version>-android-universal.apk
        return pick { it.endsWith("-android-universal.apk") }
            ?: pick { it.endsWith(".apk") }
    }

    fun findChecksumInManifest(manifest: String, assetName: String): String? {
        for (line in manifest.lineSequence()) {
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size < 2) continue
            val hash = parts[0]
            val name = parts[1].trimStart('*')
            if (hash.length == 64 && hash.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' } &&
                name.equals(assetName, ignoreCase = true)
            ) {
                return hash.lowercase()
            }
        }
        return null
    }

    private fun fetchFallbackChecksum(assets: JSONArray, assetName: String, currentVersion: String): String? {
        var checksumUrl: String? = null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name", "")
            val url = asset.optString("browser_download_url", "")
            if (name.equals("checksums-sha256.txt", ignoreCase = true) && isAllowedDownloadUrl(url)) {
                checksumUrl = url
                break
            }
        }
        val target = checksumUrl ?: return null
        return runCatching {
            val conn = (URL(target).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("User-Agent", "Savewave/$currentVersion")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                findChecksumInManifest(text, assetName)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    suspend fun checkForUpdate(context: Context): Result<AndroidUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val currentVersion = installedVersion(context)
            val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Savewave/$currentVersion")
            }
            try {
                val code = conn.responseCode
                if (code == 404) error("No public release found on GitHub yet.")
                if (code == 403 || code == 429) error("GitHub API rate limit reached; try again shortly.")
                if (code !in 200..299) error("GitHub returned HTTP $code")

                val payload = conn.inputStream.bufferedReader().use { it.readText() }
                val body = JSONObject(payload)
                val rawTag = body.optString("tag_name", currentVersion)
                val latestVersion = rawTag.trim().trimStart('v', 'V')
                val releaseUrl = body.optString("html_url", "$REPO_URL/releases/latest")
                val notes = body.optString("body", "")
                val assets = body.optJSONArray("assets") ?: JSONArray()
                val chosen = selectApkAsset(assets)
                val digest = chosen?.sha256Digest
                    ?: chosen?.let { fetchFallbackChecksum(assets, it.name, currentVersion) }

                AndroidUpdateInfo(
                    currentVersion = currentVersion,
                    latestVersion = latestVersion,
                    updateAvailable = isNewerVersion(currentVersion, latestVersion),
                    releaseUrl = releaseUrl,
                    downloadUrl = chosen?.downloadUrl,
                    assetName = chosen?.name,
                    assetSize = chosen?.size ?: 0L,
                    sha256Digest = digest,
                    notes = notes,
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    fun cleanupUpdatesDir(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, UPDATES_SUBDIR)
            if (dir.exists()) dir.deleteRecursively()
        }
    }

    suspend fun downloadApk(
        context: Context,
        info: AndroidUpdateInfo,
        onProgress: (Int) -> Unit = {},
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val url = info.downloadUrl?.takeIf { isAllowedDownloadUrl(it) }
                ?: error("Release download URL is missing or points outside the official Savewave GitHub repository.")

            val rawName = info.assetName ?: "Savewave-${info.latestVersion}-android-universal.apk"
            val safeName = rawName.map { ch ->
                if (ch.isLetterOrDigit() || ch == '.' || ch == '-' || ch == '_') ch else '_'
            }.joinToString("")

            val updatesDir = File(context.cacheDir, UPDATES_SUBDIR).apply { mkdirs() }
            val dest = File(updatesDir, safeName)
            val part = File(updatesDir, "$safeName.part")

            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 180_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Savewave/${info.currentVersion}")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) error("APK download returned HTTP $code")

                val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: info.assetSize
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                val firstTwo = ByteArray(2)
                var headerSeen = 0
                var lastPct = -1

                onProgress(0)
                conn.inputStream.use { input ->
                    FileOutputStream(part).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            if (headerSeen < 2) {
                                val take = minOf(2 - headerSeen, read)
                                System.arraycopy(buffer, 0, firstTwo, headerSeen, take)
                                headerSeen += take
                            }
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                val pct = ((downloaded.toDouble() / totalBytes.toDouble()) * 96.0)
                                    .toInt()
                                    .coerceIn(0, 96)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(pct)
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (downloaded == 0L || firstTwo[0] != 'P'.code.toByte() || firstTwo[1] != 'K'.code.toByte()) {
                    part.delete()
                    error("Downloaded file is not a valid Android APK.")
                }

                val expected = info.sha256Digest
                if (!expected.isNullOrBlank()) {
                    val actual = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!actual.equals(expected, ignoreCase = true)) {
                        part.delete()
                        error("APK SHA-256 verification failed.")
                    }
                }

                if (dest.exists()) dest.delete()
                if (!part.renameTo(dest)) {
                    part.copyTo(dest, overwrite = true)
                    part.delete()
                }
                onProgress(100)
                dest
            } finally {
                conn.disconnect()
            }
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun launchLegacyInstallPrompt(context: Context, apkFile: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun installApk(context: Context, apkFile: File): UpdateInstallResult {
        if (!context.packageManager.canRequestPackageInstalls()) {
            return UpdateInstallResult.NeedsInstallPermission
        }

        // Android 12+ uses PackageInstaller with USER_ACTION_NOT_REQUIRED for unattended self-updates.
        val sessionResult = runCatching {
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    setRequestUpdateOwnership(true)
                }
            }
            val sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                FileInputStream(apkFile).use { input ->
                    session.openWrite("base.apk", 0, apkFile.length()).use { output ->
                        input.copyTo(output)
                        session.fsync(output)
                    }
                }
                val intent = Intent(context, InstallResultReceiver::class.java).apply {
                    action = InstallResultReceiver.ACTION_INSTALL_STATUS
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val pendingIntent = PendingIntent.getBroadcast(context, sessionId, intent, flags)
                session.commit(pendingIntent.intentSender)
            }
        }

        if (sessionResult.isSuccess) {
            return UpdateInstallResult.StartedUnattended
        }

        // Fall back to system install prompt on older Android or restricted ROMs.
        if (launchLegacyInstallPrompt(context, apkFile)) {
            return UpdateInstallResult.NeedsUserConfirmation
        }

        return UpdateInstallResult.Failed(
            sessionResult.exceptionOrNull()?.message ?: "Could not launch APK installer."
        )
    }

    suspend fun downloadAndInstall(
        context: Context,
        info: AndroidUpdateInfo,
        onProgress: (Int) -> Unit = {},
    ): UpdateInstallResult {
        if (!context.packageManager.canRequestPackageInstalls()) {
            return UpdateInstallResult.NeedsInstallPermission
        }
        val apk = downloadApk(context, info, onProgress)
            .getOrElse { return UpdateInstallResult.Failed(it.message ?: "Download failed.") }
        return installApk(context, apk)
    }
}
