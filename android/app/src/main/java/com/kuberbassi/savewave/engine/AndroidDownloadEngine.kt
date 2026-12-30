package com.kuberbassi.savewave.engine

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import com.kuberbassi.savewave.bridge.ResolvedMedia
import com.kuberbassi.savewave.bridge.SavewaveRustBridge
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.UUID

data class EngineInitState(
    val ready: Boolean = false,
    val initializing: Boolean = true,
    val version: String = "bundled",
    val error: String? = null,
)

internal fun ytdlpCheckDue(lastCheck: Long, now: Long, force: Boolean): Boolean =
    force || lastCheck <= 0L || now < lastCheck || now - lastCheck >= 86_400_000L

private val DIRECT_EXT_RE = Regex(
    """\.(mp4|webm|mkv|mov|avi|mp3|m4a|aac|ogg|opus|wav|flac|mid|midi|jpg|jpeg|png|webp|gif|svg|avif|heic|heif|tiff|tif|bmp|ico|psd|m3u8|mpd|srt|vtt|ass|otf|ttf|woff2|zip|7z|rar|tar|gz|tgz|xz|bz2|zst|iso|bin|cue|chd|img|dmg|nes|sfc|smc|gba|gb|gbc|nds|3ds|cia|n64|z64|rvz|wbfs|wua|wad|pbp|cso|nsp|xci|gen|sms|pce|ngp|ws|wsc|vpk|rom|ips|bps|sav|srm|pdf|doc|docx|xls|xlsx|ppt|pptx|csv|txt|epub|mobi|azw3|cbz|cbr|djvu|exe|msi|apk|aab|deb|rpm|appimage|pkg|jar|vsix|whl|wasm|blend|stl|glb|gltf)(?:$|[?#])""",
    RegexOption.IGNORE_CASE,
)

private val STREAM_MANIFEST_RE = Regex("""\.(m3u8|mpd)(?:$|[?#])""", RegexOption.IGNORE_CASE)
private val GDRIVE_FILE_ID_RE = Regex("""^/file/d/([A-Za-z0-9_-]{10,})(?:/|$)""")
private val GDOCS_ID_RE = Regex("""^/(document|spreadsheets|presentation)/d/([A-Za-z0-9_-]{10,})(?:/|$)""")
private val IG_REEL_RE = Regex("""^/reels?/[A-Za-z0-9_-]{5,}/?$""")

internal fun isStreamManifestUrl(raw: String): Boolean {
    val path = runCatching { URL(raw.trim()).path }.getOrNull() ?: return false
    return STREAM_MANIFEST_RE.containsMatchIn(path)
}

internal fun extractJsonPayload(raw: String): String? =
    raw.lineSequence()
        .map { it.trim() }
        .lastOrNull { it.startsWith('{') && it.endsWith('}') }

internal fun isSupportedInstagramReelUrl(raw: String): Boolean {
    val parsed = runCatching { URL(raw.trim()) }.getOrNull() ?: return false
    val host = parsed.host.lowercase().removePrefix("www.")
    return (host == "instagram.com" || host.endsWith(".instagram.com")) && IG_REEL_RE.matches(parsed.path)
}

internal fun isDirectDownloadExtension(raw: String): Boolean {
    val parsed = runCatching { URL(raw.trim()) }.getOrNull() ?: return false
    if (parsed.protocol != "http" && parsed.protocol != "https") return false
    return DIRECT_EXT_RE.containsMatchIn(parsed.path)
}

internal fun resolveCloudDirectUrl(raw: String): Pair<String, String>? {
    val trimmed = raw.trim()
    val url = runCatching { URL(trimmed) }.getOrNull() ?: return null
    if (url.protocol != "http" && url.protocol != "https") return null
    val host = url.host.lowercase().removePrefix("www.")
    val path = url.path
    val query = url.query.orEmpty()
    val params = query.split('&').mapNotNull { pair ->
        val idx = pair.indexOf('=')
        if (idx <= 0) null else pair.substring(0, idx) to pair.substring(idx + 1)
    }

    if (host == "drive.google.com") {
        GDRIVE_FILE_ID_RE.find(path)?.let { m ->
            val id = m.groupValues[1]
            return "https://drive.usercontent.google.com/download?id=$id&export=download&confirm=t" to "Google Drive"
        }
        if (path == "/open" || path == "/uc") {
            val id = params.firstOrNull { it.first == "id" && it.second.length >= 10 }?.second
            if (id != null) {
                return "https://drive.usercontent.google.com/download?id=$id&export=download&confirm=t" to "Google Drive"
            }
        }
    }

    if (host == "drive.usercontent.google.com" && path == "/download") {
        if (params.any { it.first == "id" && it.second.length >= 10 }) {
            return trimmed to "Google Drive"
        }
    }

    if (host == "docs.google.com") {
        GDOCS_ID_RE.find(path)?.let { m ->
            val kind = m.groupValues[1]
            val id = m.groupValues[2]
            val (fmt, label) = when (kind) {
                "spreadsheets" -> "xlsx" to "Google Sheet"
                "presentation" -> "pptx" to "Google Slides"
                else -> "docx" to "Google Doc"
            }
            if (path.endsWith("/export")) return trimmed to label
            return "https://docs.google.com/$kind/d/$id/export?format=$fmt" to label
        }
    }

    if (host == "dropbox.com" && (path.startsWith("/s/") || path.startsWith("/scl/fi/"))) {
        val kept = params.filter { it.first != "dl" }.map { "${it.first}=${it.second}" }
        val newQuery = (kept + "dl=1").joinToString("&")
        val rebuilt = buildString {
            append(url.protocol).append("://").append(url.authority).append(path)
            if (newQuery.isNotEmpty()) append('?').append(newQuery)
        }
        return rebuilt to "Dropbox"
    }

    if (host == "github.com") {
        val segs = path.trimStart('/').split('/', limit = 5)
        if (segs.size == 5 && segs[2] == "blob" && segs[0].isNotEmpty() && segs[1].isNotEmpty() && segs[3].isNotEmpty()) {
            if (DIRECT_EXT_RE.containsMatchIn(segs[4])) {
                return "https://raw.githubusercontent.com/${segs[0]}/${segs[1]}/${segs[3]}/${segs[4]}" to "GitHub file"
            }
        }
    }

    return null
}

internal fun isCloudHtmlBlock(finalUrl: String, contentType: String?): Boolean {
    val ct = contentType.orEmpty().lowercase()
    if (!ct.startsWith("text/html") && !ct.startsWith("application/xhtml+xml")) return false
    val host = runCatching { URL(finalUrl).host.lowercase().removePrefix("www.") }.getOrNull().orEmpty()
    return host == "drive.google.com" ||
        host == "drive.usercontent.google.com" ||
        host == "docs.google.com" ||
        host == "dropbox.com" ||
        host.endsWith(".dropbox.com")
}

internal fun parseContentDispositionFilename(headerValue: String?): String? {
    if (headerValue.isNullOrBlank()) return null
    var plain: String? = null
    var extUtf8: String? = null
    for (rawPart in headerValue.split(';')) {
        val part = rawPart.trim()
        val idx = part.indexOf('=')
        if (idx <= 0) continue
        val key = part.substring(0, idx).trim().lowercase()
        val value = part.substring(idx + 1).trim()
        if (key == "filename*") {
            val cleaned = value.trim('"').substringAfter("''", value.trim('"'))
            val decoded = runCatching { URLDecoder.decode(cleaned, "UTF-8") }.getOrDefault(cleaned)
            val base = decoded.substringAfterLast('/').substringAfterLast('\\').trim()
            if (base.isNotEmpty() && base != "." && base != "..") extUtf8 = base
        } else if (key == "filename") {
            val unquoted = value.trim('"', '\'')
            val base = unquoted.substringAfterLast('/').substringAfterLast('\\').trim()
            if (base.isNotEmpty() && base != "." && base != "..") plain = base
        }
    }
    return extUtf8 ?: plain
}

internal fun cloudFallbackFilename(rawUrl: String): String {
    val url = runCatching { URL(rawUrl) }.getOrNull() ?: return "download.bin"
    val host = url.host.lowercase().removePrefix("www.")
    val path = url.path.lowercase()
    if (host == "docs.google.com") {
        return when {
            path.startsWith("/spreadsheets/") -> "google-sheet.xlsx"
            path.startsWith("/presentation/") -> "google-slides.pptx"
            else -> "google-doc.docx"
        }
    }
    if (host == "drive.google.com" || host == "drive.usercontent.google.com") {
        return "google-drive-file.bin"
    }
    val tail = url.path.substringAfterLast('/').substringBefore('?').trim()
    return if (tail.isNotEmpty() && tail != "download" && tail != "export") tail else "download.bin"
}

class AndroidDownloadEngine(private val context: Context) {
    private val updateMutex = Mutex()
    @Volatile
    private var activeProcessId: String? = null
    @Volatile
    private var directCancelRequested: Boolean = false

    fun instagramCookieFile(): File = File(context.filesDir, "instagram-session.txt")

    suspend fun initialize(): EngineInitState = withContext(Dispatchers.IO) {
        try {
            YoutubeDL.getInstance().init(context.applicationContext)
            runCatching { FFmpeg.getInstance().init(context.applicationContext) }
            val ver = runCatching {
                YoutubeDL.getInstance().version(context.applicationContext) ?: "bundled"
            }.getOrDefault("bundled")
            EngineInitState(ready = true, initializing = false, version = ver)
        } catch (e: Exception) {
            EngineInitState(
                ready = false,
                initializing = false,
                error = e.message ?: "Engine initialization failed",
            )
        }
    }

    suspend fun currentVersion(): String = withContext(Dispatchers.IO) {
        runCatching { YoutubeDL.getInstance().version(context.applicationContext) ?: "bundled" }.getOrDefault("bundled")
    }

    suspend fun updateEngineBinary(force: Boolean = true): String = withContext(Dispatchers.IO) {
        updateMutex.withLock {
            val prefs = context.getSharedPreferences("savewave_engine", Context.MODE_PRIVATE)
            val lastCheck = prefs.getLong("last_ytdlp_update_ms", 0L)
            if (!ytdlpCheckDue(lastCheck, System.currentTimeMillis(), force)) return@withLock "CHECKED_RECENTLY"
            prefs.edit().remove("last_ytdlp_update_ms").apply()
            val status = try {
                YoutubeDL.getInstance().updateYoutubeDL(context.applicationContext)
                    ?: throw IllegalStateException("yt-dlp did not return an update status.")
            } catch (error: Exception) {
                // The library can restore its bundled binary after an install failure while
                // retaining the previous version tag. Clear it so the next check repairs it.
                context.getSharedPreferences("youtubedl-android", Context.MODE_PRIVATE).edit()
                    .remove("dlpVersion").remove("dlpVersionName").apply()
                throw error
            }
            prefs.edit().putLong("last_ytdlp_update_ms", System.currentTimeMillis()).apply()
            status.name
        }
    }

    suspend fun resolveMedia(rawUrl: String, mode: String): Result<ResolvedMedia> =
        withContext(Dispatchers.IO) {
            val detected = SavewaveRustBridge.detectSource(rawUrl)
            val cloudDirect = resolveCloudDirectUrl(rawUrl)
            val isDirectExt = isDirectDownloadExtension(rawUrl)
            val isStream = detected.isStreamManifest || isStreamManifestUrl(rawUrl)
            val isDirectFile = (detected.source == "direct" || cloudDirect != null || isDirectExt) && !isStream

            if (detected.unavailable && cloudDirect == null) {
                return@withContext Result.failure(IllegalStateException("UNSUPPORTED_SOURCE:This source is not currently supported by Savewave."))
            }
            val validated = SavewaveRustBridge.validateUrl(rawUrl)
            if (validated.isFailure) {
                return@withContext Result.failure(validated.exceptionOrNull()!!)
            }
            val url = cloudDirect?.first ?: detected.canonicalUrl

            // Spotify is resolved natively in Rust (savewave-core), with yt-dlp ytsearch5 fallback
            // when Innertube/web search are throttled on mobile carrier CGNAT IPs.
            if (detected.source == "spotify") {
                val primary = SavewaveRustBridge.resolveSpotify(url)
                if (primary.isSuccess) return@withContext primary
                val errMsg = primary.exceptionOrNull()?.message.orEmpty()
                if (!errMsg.startsWith("MATCH_CONFIDENCE_LOW:")) return@withContext primary

                val trackJson = SavewaveRustBridge.fetchSpotifyTrackJson(url) ?: return@withContext primary
                val title = trackJson.optString("title").trim()
                val primaryArtist = trackJson.optString("primaryArtist").trim()
                if (title.isEmpty() || primaryArtist.isEmpty()) return@withContext primary

                val collected = org.json.JSONArray()
                var bestChoice: Result<ResolvedMedia>? = null
                val queries = listOf(
                    "ytsearch5:$primaryArtist $title official audio",
                    "ytsearch5:$primaryArtist $title",
                )
                for (q in queries) {
                    val out = runCatching {
                        val req = YoutubeDLRequest(q).apply {
                            addOption("--flat-playlist")
                            addOption("--dump-single-json")
                            addOption("--no-warnings")
                            addOption("--socket-timeout", "12")
                        }
                        updateMutex.withLock { YoutubeDL.getInstance().execute(req) }.out
                    }.getOrNull() ?: continue
                    val payloadStr = extractJsonPayload(out) ?: continue
                    val entries = runCatching { JSONObject(payloadStr).optJSONArray("entries") }.getOrNull() ?: continue
                    for (i in 0 until entries.length()) {
                        val e = entries.optJSONObject(i) ?: continue
                        val id = e.optString("id").takeIf { it.length == 11 } ?: continue
                        val candTitle = e.optString("title").trim()
                        val uploader = e.optString("channel").ifBlank { e.optString("uploader") }.trim()
                        if (candTitle.isEmpty() || uploader.isEmpty()) continue
                        val isTopic = uploader.lowercase().endsWith(" - topic")
                        val cleanArtist = if (isTopic) uploader.dropLast(" - topic".length).trim() else uploader
                        val dur = if (e.has("duration") && !e.isNull("duration")) Math.round(e.optDouble("duration")) else null
                        collected.put(
                            JSONObject().apply {
                                put("videoId", id)
                                put("url", "https://www.youtube.com/watch?v=$id")
                                put("resultType", if (isTopic) "song" else "video")
                                put("title", candTitle)
                                put("artists", org.json.JSONArray().put(cleanArtist))
                                put("artist", cleanArtist)
                                put("uploader", uploader)
                                if (dur != null && dur > 0L) put("duration", dur)
                                put("verified", isTopic)
                                put("odesliLinked", false)
                                put("searchStage", "ytdlp-ytsearch")
                            }
                        )
                    }
                    if (collected.length() > 0) {
                        val matched = SavewaveRustBridge.matchSpotifyCandidates(trackJson, collected.toString())
                        if (matched.isSuccess) {
                            if (matched.getOrNull()?.selectionRequired != true) return@withContext matched
                            bestChoice = matched
                        }
                    }
                }
                return@withContext bestChoice ?: primary
            }

            if (isDirectFile) {
                val filename = if (cloudDirect != null) {
                    cloudFallbackFilename(url)
                } else {
                    url.substringAfterLast('/').substringBefore('?').ifBlank { "direct-file.bin" }
                }
                val lower = filename.lowercase()
                val type = when {
                    lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
                        lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".avif") -> "image"
                    lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".wav") ||
                        lower.endsWith(".flac") || lower.endsWith(".aac") || lower.endsWith(".opus") || lower.endsWith(".ogg") -> "audio"
                    lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".webm") ||
                        lower.endsWith(".mov") || lower.endsWith(".avi") -> "video"
                    else -> "file"
                }
                return@withContext Result.success(
                    ResolvedMedia(
                        platform = "direct",
                        title = SavewaveRustBridge.sanitizeFilename(filename),
                        creator = cloudDirect?.second ?: "Direct file",
                        thumbnail = if (type == "image") url else null,
                        duration = null,
                        mediaType = type,
                        qualityLabel = cloudDirect?.second ?: "Original file",
                        sourceUrl = url,
                    )
                )
            }

            try {
                val req = YoutubeDLRequest(url).apply {
                    addOption("--dump-single-json")
                    addOption("--no-warnings")
                    addOption("--no-playlist")
                    addOption("--skip-download")
                    addOption("--socket-timeout", "15")
                    if (detected.source == "instagram" && instagramCookieFile().exists()) {
                        addOption("--cookies", instagramCookieFile().absolutePath)
                    }
                }
                val resp = updateMutex.withLock { YoutubeDL.getInstance().execute(req) }
                val jsonPayload = extractJsonPayload(resp.out)
                    ?: return@withContext Result.failure(
                        IllegalStateException("NO_MEDIA_FOUND:No readable media metadata was returned for this link.")
                    )
                val info = JSONObject(jsonPayload)
                val title = info.optString("title", "Untitled media").trim()
                val creator = info.optString("uploader")
                    .ifBlank { info.optString("channel") }
                    .ifBlank { info.optString("artist") }
                    .ifBlank { detected.source }
                val thumbnail = info.optString("thumbnail").takeIf { it.isNotBlank() && it != "null" }
                val duration = if (info.has("duration") && !info.isNull("duration")) info.optDouble("duration").toLong() else null
                val height = info.optInt("height", 0)
                val quality = if (mode == "audio") {
                    "Best available audio"
                } else if (height > 0) {
                    "Up to ${height}p (Auto Best)"
                } else {
                    "Best available quality"
                }

                Result.success(
                    ResolvedMedia(
                        platform = detected.source,
                        title = title,
                        creator = creator,
                        thumbnail = thumbnail,
                        duration = duration,
                        mediaType = mode,
                        qualityLabel = quality,
                        sourceUrl = url,
                    )
                )
            } catch (e: Exception) {
                val classified = SavewaveRustBridge.classifyError(e.message ?: "")
                // Only clear saved cookies when Instagram explicitly rejects the session as unauthenticated.
                if (detected.source == "instagram" && classified.code == "AUTH_REQUIRED") {
                    instagramCookieFile().delete()
                }
                Result.failure(IllegalStateException("${classified.code}:${classified.message}"))
            }
        }

    suspend fun downloadMedia(
        media: ResolvedMedia,
        mode: String,
        onEta: (Long) -> Unit = {},
        onProgress: (Float) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        val jobId = UUID.randomUUID().toString()
        activeProcessId = jobId
        directCancelRequested = false
        val tempDir = File(context.cacheDir, "savewave/$jobId").apply { mkdirs() }
        try {
            val isStreamManifest = SavewaveRustBridge.detectSource(media.sourceUrl).isStreamManifest || isStreamManifestUrl(media.sourceUrl)
            if (media.platform == "direct" && !isStreamManifest) {
                val targetUrl = resolveCloudDirectUrl(media.sourceUrl)?.first ?: media.sourceUrl
                val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 60_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Savewave/2.0")
                }
                val outFile: File
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        return@withContext Result.failure(IllegalStateException("DOWNLOAD_FAILED:Server returned HTTP $code."))
                    }
                    val finalUrl = conn.url?.toString() ?: targetUrl
                    if (isCloudHtmlBlock(finalUrl, conn.contentType)) {
                        return@withContext Result.failure(
                            IllegalStateException(
                                "DOWNLOAD_FAILED:This link is private or requires sign-in in a browser. Make sure sharing is set to 'Anyone with the link'."
                            )
                        )
                    }
                    val headerName = parseContentDispositionFilename(conn.getHeaderField("Content-Disposition"))
                    val fallbackName = cloudFallbackFilename(finalUrl)
                    val safeName = SavewaveRustBridge.sanitizeFilename(headerName ?: fallbackName)
                    outFile = File(tempDir, safeName)

                    val total = conn.contentLengthLong
                    conn.inputStream.use { input ->
                        outFile.outputStream().use { output ->
                            val buf = ByteArray(32 * 1024)
                            var copied = 0L
                            var read: Int
                            while (input.read(buf).also { read = it } != -1) {
                                if (directCancelRequested || activeProcessId != jobId) {
                                    return@withContext Result.failure(IllegalStateException("CANCELLED:Download cancelled."))
                                }
                                output.write(buf, 0, read)
                                copied += read
                                if (total > 0) {
                                    onProgress(((copied * 100f) / total).coerceIn(0f, 99f))
                                }
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }
                onProgress(100f)
                val publishedName = publishToDownloads(outFile)
                return@withContext Result.success(publishedName)
            }

            val safeTitle = SavewaveRustBridge.sanitizeFilename(media.title)
            val isSocial = media.platform == "instagram" || media.platform == "threads"
            val req = YoutubeDLRequest(media.sourceUrl).apply {
                addOption("--no-playlist")
                addOption("--newline")
                addOption("--continue")
                addOption("--socket-timeout", "20")
                addOption("--retries", "5")
                addOption("--fragment-retries", "5")
                if (isStreamManifest) {
                    addOption("--concurrent-fragments", "4")
                }
                addOption("-o", File(tempDir, "$safeTitle-%(id)s.%(ext)s").absolutePath)
                if (media.platform == "instagram" && instagramCookieFile().exists()) {
                    addOption("--cookies", instagramCookieFile().absolutePath)
                }
                if (mode == "audio" || media.mediaType == "audio") {
                    addOption("-f", "bestaudio/best")
                    addOption("--extract-audio")
                    addOption("--audio-format", "best")
                } else if (isSocial) {
                    addOption("-f", "best")
                } else {
                    addOption("-f", "bestvideo+bestaudio/best")
                    addOption("--merge-output-format", "mp4/mkv")
                }
            }

            updateMutex.withLock {
                if (activeProcessId != jobId) {
                    return@withContext Result.failure(IllegalStateException("CANCELLED:Download cancelled."))
                }
                YoutubeDL.getInstance().execute(req, jobId) { progress, etaInSeconds, _ ->
                    if (progress >= 0f) {
                        onProgress(progress.coerceIn(0f, 100f))
                    }
                    if (etaInSeconds > 0L) {
                        onEta(etaInSeconds)
                    }
                }
            }

            val outputFile = tempDir.listFiles()
                ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
                ?.maxByOrNull { it.length() }
                ?: return@withContext Result.failure(IllegalStateException("DOWNLOAD_FAILED:No output file produced."))

            val publishedName = publishToDownloads(outputFile)
            Result.success(publishedName)
        } catch (e: Exception) {
            val classified = SavewaveRustBridge.classifyError(e.message ?: "")
            Result.failure(IllegalStateException("${classified.code}:${classified.message}"))
        } finally {
            activeProcessId = null
            tempDir.deleteRecursively()
        }
    }

    fun cancelActiveDownload() {
        directCancelRequested = true
        val pid = activeProcessId ?: return
        runCatching { YoutubeDL.getInstance().destroyProcessById(pid) }
        activeProcessId = null
    }

    private fun publishToDownloads(file: File): String {
        val resolver = context.contentResolver
        val mime = when (file.extension.lowercase()) {
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "avi" -> "video/x-msvideo"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "aac" -> "audio/aac"
            "wav" -> "audio/wav"
            "flac" -> "audio/flac"
            "opus", "ogg" -> "audio/ogg"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "svg" -> "image/svg+xml"
            "avif" -> "image/avif"
            "heic", "heif" -> "image/heif"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "7z" -> "application/x-7z-compressed"
            "rar" -> "application/vnd.rar"
            "tar" -> "application/x-tar"
            "gz", "tgz" -> "application/gzip"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "csv" -> "text/csv"
            "txt" -> "text/plain"
            "epub" -> "application/epub+zip"
            "apk" -> "application/vnd.android.package-archive"
            "iso" -> "application/x-iso9660-image"
            else -> "application/octet-stream"
        }
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, file.name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Savewave")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Could not create MediaStore entry.")
        resolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { input -> input.copyTo(out) }
        }
        values.clear()
        values.put(MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return file.name
    }
}
