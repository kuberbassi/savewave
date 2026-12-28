package com.kuberbassi.savewave.updater

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.kuberbassi.savewave.bridge.SavewaveRustBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Base64

data class AndroidUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val updateAvailable: Boolean,
    val releaseUrl: String,
    val downloadUrl: String?,
    val assetName: String?,
    val assetSize: Long,
    val sha256Digest: String?,
    val checksumsUrl: String? = null,
    val checksumsSigUrl: String? = null,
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
    internal const val UPDATE_SIGNING_PUBLIC_KEY_B64 =
        "MCowBQYDK2VwAyEASdO9y0w4N66P58C2CGnsgov3EvK5/cUUpYkQpHUP26Q="
    // RFC 8410 DER SPKI prefix for a 32-byte raw Ed25519 public key.
    internal val ED25519_SPKI_PREFIX = byteArrayOf(
        0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00,
    )
    private const val MAX_MANIFEST_BYTES = 1024 * 1024
    private const val MAX_SIGNATURE_BYTES = 4096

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
            val parts = line.trim().split(Regex("\\s+"), limit = 2)
            if (parts.size < 2) continue
            val hash = parts[0]
            val name = parts[1].trimStart('*').substringAfterLast('/')
            if (hash.length == 64 && hash.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' } &&
                name.equals(assetName, ignoreCase = true)
            ) {
                return hash.lowercase()
            }
        }
        return null
    }

    internal fun decodeSpkiPublicKey(spkiPubB64: String): ByteArray {
        val spki = try {
            Base64.getDecoder().decode(spkiPubB64.trim())
        } catch (_: IllegalArgumentException) {
            error("Embedded Ed25519 public key is invalid base64.")
        }
        check(spki.size == 44 && spki.copyOfRange(0, 12).contentEquals(ED25519_SPKI_PREFIX)) {
            "Embedded Ed25519 public key has unexpected DER SPKI header."
        }
        return spki
    }

    internal fun verifyEd25519Signature(
        manifest: ByteArray,
        sigB64: String,
        spkiPubB64: String = UPDATE_SIGNING_PUBLIC_KEY_B64,
        verifier: (message: ByteArray, signature: ByteArray, spkiDer: ByteArray) -> Boolean =
            SavewaveRustBridge::verifyEd25519Spki,
    ) {
        val spki = decodeSpkiPublicKey(spkiPubB64)
        val sig = try {
            Base64.getDecoder().decode(sigB64.trim())
        } catch (_: IllegalArgumentException) {
            error("Update manifest signature is invalid base64.")
        }
        check(sig.size == 64 && verifier(manifest, sig, spki)) {
            "Ed25519 signature verification failed for release checksums."
        }
    }

    internal fun resolveExpectedSha256(
        manifestBytes: ByteArray,
        sigText: String,
        assetName: String,
        spkiPubB64: String = UPDATE_SIGNING_PUBLIC_KEY_B64,
        verifier: (message: ByteArray, signature: ByteArray, spkiDer: ByteArray) -> Boolean =
            SavewaveRustBridge::verifyEd25519Spki,
    ): String {
        // Verify Ed25519 signature FIRST before parsing or trusting any hash in the manifest.
        verifyEd25519Signature(manifestBytes, sigText, spkiPubB64, verifier)
        val manifestText = manifestBytes.toString(Charsets.UTF_8)
        return findChecksumInManifest(manifestText, assetName)
            ?: error("Signed manifest does not contain a checksum for $assetName.")
    }

    private fun fetchTrustedBytes(url: String, maxBytes: Int, label: String, currentVersion: String): ByteArray {
        check(isAllowedDownloadUrl(url)) { "$label URL points outside the official Savewave repository." }
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Savewave/$currentVersion")
        }
        return try {
            val code = conn.responseCode
            val finalUrl = conn.url.toString()
            check(isAllowedDownloadUrl(finalUrl)) { "$label download redirected to an untrusted host." }
            check(code in 200..299) { "$label fetch returned HTTP $code." }
            conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    check(total <= maxBytes) { "$label exceeded size limit." }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchVerifiedManifestHash(
        checksumsUrl: String,
        sigUrl: String,
        assetName: String,
        currentVersion: String,
    ): String {
        val manifestBytes = fetchTrustedBytes(checksumsUrl, MAX_MANIFEST_BYTES, "Checksums", currentVersion)
        val sigBytes = fetchTrustedBytes(sigUrl, MAX_SIGNATURE_BYTES, "Signature", currentVersion)
        return resolveExpectedSha256(manifestBytes, sigBytes.toString(Charsets.UTF_8), assetName)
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

                var checksumsUrl: String? = null
                var checksumsSigUrl: String? = null
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    val url = asset.optString("browser_download_url", "")
                    if (name.equals("checksums-sha256.txt", ignoreCase = true) && isAllowedDownloadUrl(url)) {
                        checksumsUrl = url
                    }
                    if (name.equals("checksums-sha256.txt.sig", ignoreCase = true) && isAllowedDownloadUrl(url)) {
                        checksumsSigUrl = url
                    }
                }

                AndroidUpdateInfo(
                    currentVersion = currentVersion,
                    latestVersion = latestVersion,
                    updateAvailable = isNewerVersion(currentVersion, latestVersion),
                    releaseUrl = releaseUrl,
                    downloadUrl = chosen?.downloadUrl,
                    assetName = chosen?.name,
                    assetSize = chosen?.size ?: 0L,
                    sha256Digest = chosen?.sha256Digest,
                    checksumsUrl = checksumsUrl,
                    checksumsSigUrl = checksumsSigUrl,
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

            val expectedSha256 = if (info.checksumsUrl != null && info.checksumsSigUrl != null) {
                fetchVerifiedManifestHash(info.checksumsUrl, info.checksumsSigUrl, rawName, info.currentVersion)
            } else {
                info.sha256Digest
            } ?: error("Release is missing both a signed checksum manifest and SHA-256 digest; refusing unverified install.")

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
                val finalUrl = conn.url.toString()
                check(isAllowedDownloadUrl(finalUrl)) { "APK download redirected to an untrusted host." }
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

                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actual.equals(expectedSha256, ignoreCase = true)) {
                    part.delete()
                    error("APK SHA-256 verification failed.")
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
