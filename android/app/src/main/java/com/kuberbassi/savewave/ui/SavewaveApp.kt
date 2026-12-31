package com.kuberbassi.savewave.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.kuberbassi.savewave.R
import com.kuberbassi.savewave.bridge.MatchOption
import com.kuberbassi.savewave.bridge.ResolvedMedia
import com.kuberbassi.savewave.bridge.SavewaveRustBridge
import com.kuberbassi.savewave.bridge.SourceDetection
import com.kuberbassi.savewave.data.HistoryItem
import com.kuberbassi.savewave.data.HistoryStore
import com.kuberbassi.savewave.engine.AndroidDownloadEngine
import com.kuberbassi.savewave.engine.EngineInitState
import com.kuberbassi.savewave.engine.isDirectDownloadExtension
import com.kuberbassi.savewave.engine.isStreamManifestUrl
import com.kuberbassi.savewave.engine.isSupportedInstagramReelUrl
import com.kuberbassi.savewave.engine.resolveCloudDirectUrl
import com.kuberbassi.savewave.ui.components.BrutalistModal
import com.kuberbassi.savewave.ui.components.PhIcon
import com.kuberbassi.savewave.ui.components.PlatformVectorIcon
import com.kuberbassi.savewave.ui.components.RigButton
import com.kuberbassi.savewave.ui.components.RigButtonVariant
import com.kuberbassi.savewave.ui.components.RigCard
import com.kuberbassi.savewave.ui.components.RigSpinner
import com.kuberbassi.savewave.ui.components.SlimProgressBar
import com.kuberbassi.savewave.ui.components.savewaveBackdrop
import com.kuberbassi.savewave.ui.theme.BorderStrong
import com.kuberbassi.savewave.ui.theme.BorderSubtle
import com.kuberbassi.savewave.ui.theme.BrandRed
import com.kuberbassi.savewave.ui.theme.EmeraldReady
import com.kuberbassi.savewave.ui.theme.PanelDark
import com.kuberbassi.savewave.ui.theme.SpaceGrotesk
import com.kuberbassi.savewave.ui.theme.SquircleShape
import com.kuberbassi.savewave.ui.theme.TextDim
import com.kuberbassi.savewave.ui.theme.TextMuted
import com.kuberbassi.savewave.ui.theme.TextSecondary
import com.kuberbassi.savewave.updater.AndroidUpdateInfo
import com.kuberbassi.savewave.updater.AppUpdater
import com.kuberbassi.savewave.updater.UpdateInstallResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private const val APP_VERSION = "2.0.22"
private const val HISTORY_PAGE_SIZE = 8

private enum class AppTab(val label: String, val icon: String) {
    DOWNLOADER("Save", "download"),
    HISTORY("History", "history"),
    PRIVACY("Settings", "settings"),
}

private data class SupportedPlatformTile(
    val key: String,
    val label: String,
    val tag: String,
)

// Exact Android supported set matching desktop SUPPORTED_PLATFORMS_BASE (no Torrents on mobile)
private val SUPPORTED_PLATFORMS_MOBILE = listOf(
    SupportedPlatformTile("YOUTUBE", "YouTube", "Video · Audio"),
    SupportedPlatformTile("SPOTIFY", "Spotify", "Auto Audio"),
    SupportedPlatformTile("SOUNDCLOUD", "SoundCloud", "Audio"),
    SupportedPlatformTile("REDDIT", "Reddit", "Video · Audio"),
    SupportedPlatformTile("INSTAGRAM", "Instagram", "Reels"),
    SupportedPlatformTile("TWITTER", "X", "Clips"),
    SupportedPlatformTile("FACEBOOK", "Facebook", "Videos"),
    SupportedPlatformTile("THREADS", "Threads", "Posts"),
    SupportedPlatformTile("DIRECT", "Files & Cloud", "Drive · Docs · Dropbox · ROMs"),
    SupportedPlatformTile("STREAM", "Streams", "M3U8 · MPD"),
)

private data class PrivacyCardInfo(
    val icon: String,
    val title: String,
    val copy: String,
)

private val PRIVACY_CARDS = listOf(
    PrivacyCardInfo("device", "On your device", "Processing and history stay local."),
    PrivacyCardInfo("noAccount", "No account", "No sign-up and no cloud uploads."),
    PrivacyCardInfo("wifi", "Direct connections", "Requests go straight to source sites."),
    PrivacyCardInfo("shield", "Verified updates", "Signed releases install safely in place."),
)

internal data class ClassifiedLink(
    val key: String,
    val name: String,
    val icon: String,
    val isDirect: Boolean = false,
    val isStream: Boolean = false,
    val isAudioOnly: Boolean = false,
    val isUnavailable: Boolean = false,
    val canChooseMode: Boolean = true,
)

private val REDDIT_HOST_RE = Regex("""(?:^|\.)(?:reddit\.com|redd\.it)$""", RegexOption.IGNORE_CASE)
private val TWITTER_HOST_RE = Regex("""(?:^|\.)(?:twitter\.com|x\.com)$""", RegexOption.IGNORE_CASE)
private val FACEBOOK_HOST_RE = Regex("""(?:^|\.)(?:facebook\.com|fb\.watch)$""", RegexOption.IGNORE_CASE)
private val THREADS_HOST_RE = Regex("""(?:^|\.)(?:threads\.net|threads\.com)$""", RegexOption.IGNORE_CASE)

private fun classifyAndroidLink(raw: String, detection: SourceDetection?): ClassifiedLink? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null

    val cloud = resolveCloudDirectUrl(trimmed)
    if (cloud != null) {
        return ClassifiedLink(
            key = "DIRECT",
            name = cloud.second,
            icon = "DIRECT",
            isDirect = true,
            canChooseMode = false,
        )
    }

    if (isStreamManifestUrl(trimmed) || detection?.isStreamManifest == true) {
        return ClassifiedLink(
            key = "STREAM",
            name = "Stream",
            icon = "STREAM",
            isStream = true,
            canChooseMode = true,
        )
    }

    val host = runCatching { URL(trimmed).host.lowercase().removePrefix("www.") }.getOrNull().orEmpty()
    val src = detection?.source.orEmpty()

    return when {
        src == "spotify" || trimmed.startsWith("spotify:track:") -> ClassifiedLink(
            key = "SPOTIFY", name = "Spotify", icon = "SPOTIFY",
            isAudioOnly = true, canChooseMode = false,
        )
        src == "soundcloud" -> ClassifiedLink(
            key = "SOUNDCLOUD", name = "SoundCloud", icon = "SOUNDCLOUD",
            isAudioOnly = true, canChooseMode = false,
        )
        src == "youtube" -> ClassifiedLink(
            key = "YOUTUBE", name = "YouTube", icon = "YOUTUBE",
            canChooseMode = true,
        )
        REDDIT_HOST_RE.containsMatchIn(host) -> ClassifiedLink(
            key = "REDDIT", name = "Reddit", icon = "REDDIT",
            canChooseMode = true,
        )
        src == "instagram" -> {
            val isReel = !detection?.unavailable.let { it == true } && isSupportedInstagramReelUrl(trimmed)
            ClassifiedLink(
                key = "INSTAGRAM",
                name = if (isReel) "Instagram Reel" else "Reels only",
                icon = "INSTAGRAM",
                isUnavailable = !isReel,
                canChooseMode = isReel,
            )
        }
        src == "facebook" || FACEBOOK_HOST_RE.containsMatchIn(host) -> ClassifiedLink(
            key = "FACEBOOK", name = "Facebook", icon = "FACEBOOK",
            canChooseMode = true,
        )
        src == "twitter" || TWITTER_HOST_RE.containsMatchIn(host) -> ClassifiedLink(
            key = "TWITTER", name = "X", icon = "TWITTER",
            canChooseMode = true,
        )
        src == "threads" || THREADS_HOST_RE.containsMatchIn(host) -> ClassifiedLink(
            key = "THREADS", name = "Threads", icon = "THREADS",
            canChooseMode = false,
        )
        src == "direct" || isDirectDownloadExtension(trimmed) -> ClassifiedLink(
            key = "DIRECT", name = "File", icon = "DIRECT",
            isDirect = true, canChooseMode = false,
        )
        else -> ClassifiedLink(
            key = "WEB", name = "Link", icon = "WEB",
            canChooseMode = true,
        )
    }
}

private data class NoticeModal(
    val title: String,
    val message: String,
    val primaryLabel: String? = null,
    val onPrimary: (() -> Unit)? = null,
    val secondaryLabel: String? = null,
    val onSecondary: (() -> Unit)? = null,
)

@Composable
fun SavewaveApp(sharedUrl: String? = null) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val engine = remember { AndroidDownloadEngine(context) }
    val historyStore = remember { HistoryStore(context) }

    var activeTab by remember { mutableStateOf(AppTab.DOWNLOADER) }
    var engineState by remember { mutableStateOf(EngineInitState()) }
    var urlInput by remember { mutableStateOf(sharedUrl.orEmpty()) }
    var detection by remember { mutableStateOf<SourceDetection?>(null) }
    var mode by remember { mutableStateOf("video") }
    var resolving by remember { mutableStateOf(false) }
    var resolvedMedia by remember { mutableStateOf<ResolvedMedia?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var downloadEtaSec by remember { mutableLongStateOf(-1L) }
    var history by remember { mutableStateOf(historyStore.list()) }
    var visibleHistoryCount by remember { mutableIntStateOf(HISTORY_PAGE_SIZE) }
    var notice by remember { mutableStateOf<NoticeModal?>(null) }
    var showInstagramLogin by remember { mutableStateOf(false) }
    var updatingEngine by remember { mutableStateOf(false) }
    var lastUpdateCheckAtMs by remember { mutableStateOf(0L) }
    var autoUpdatingEngine by remember { mutableStateOf(false) }
    var autoUpdateEnabled by remember { mutableStateOf(AppUpdater.isAutoUpdateEnabled(context)) }
    var updateStatusText by remember { mutableStateOf("") }
    var installingAppUpdate by remember { mutableStateOf(false) }
    var appUpdateProgress by remember { mutableIntStateOf(0) }
    var pendingRetryAfterAuth by remember { mutableStateOf(false) }
    var showSupported by remember { mutableStateOf(false) }

    val linkInfo = remember(urlInput, detection) { classifyAndroidLink(urlInput, detection) }

    fun openExternal(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    suspend fun performAppUpdateInstall(info: AndroidUpdateInfo) {
        if (installingAppUpdate) return
        installingAppUpdate = true
        appUpdateProgress = 0
        try {
            when (val result = AppUpdater.downloadAndInstall(context, info) { pct -> appUpdateProgress = pct }) {
                UpdateInstallResult.StartedUnattended -> {
                    notice = NoticeModal(
                        title = "Installing ${info.latestVersion}",
                        message = "Savewave is installing v${info.latestVersion} in the background. The app will refresh once complete.",
                    )
                }
                UpdateInstallResult.NeedsInstallPermission -> {
                    notice = NoticeModal(
                        title = "Allow app updates",
                        message = "Grant 'Install unknown apps' for Savewave once so updates can download and install automatically.",
                        primaryLabel = "OPEN SETTINGS",
                        onPrimary = {
                            AppUpdater.openInstallPermissionSettings(context)
                            notice = null
                        },
                        secondaryLabel = "RELEASE PAGE",
                        onSecondary = {
                            openExternal(info.releaseUrl)
                            notice = null
                        },
                    )
                }
                UpdateInstallResult.NeedsUserConfirmation -> Unit
                is UpdateInstallResult.Failed -> {
                    notice = NoticeModal(
                        title = "Update failed",
                        message = result.reason,
                        primaryLabel = "RELEASE PAGE",
                        onPrimary = {
                            openExternal(info.releaseUrl)
                            notice = null
                        },
                    )
                }
            }
        } finally {
            installingAppUpdate = false
            appUpdateProgress = 0
        }
    }

    fun updateUrl(next: String) {
        urlInput = next
        resolvedMedia = null
        if (next.isBlank()) {
            detection = null
        } else {
            val det = SavewaveRustBridge.detectSource(next)
            detection = det
            if (det.source == "spotify" || det.source == "soundcloud") {
                mode = "audio"
            } else if (det.source == "instagram" || det.source == "threads") {
                mode = "video"
            }
        }
    }

    LaunchedEffect(sharedUrl) {
        if (!sharedUrl.isNullOrBlank()) {
            activeTab = AppTab.DOWNLOADER
            updateUrl(sharedUrl)
        }
    }

    LaunchedEffect(Unit) {
        engineState = engine.initialize()
        if (engineState.ready) {
            scope.launch {
                while (isActive) {
                    autoUpdatingEngine = true
                    try {
                        runCatching { engine.updateEngineBinary(force = false) }
                        engineState = engineState.copy(version = engine.currentVersion())
                    } finally {
                        autoUpdatingEngine = false
                    }
                    delay(3_600_000L)
                }
            }
        }
        val updateInfo = AppUpdater.checkForUpdate(context).getOrNull()
        if (updateInfo != null && updateInfo.updateAvailable && updateInfo.downloadUrl != null) {
            if (autoUpdateEnabled) {
                performAppUpdateInstall(updateInfo)
            } else {
                notice = NoticeModal(
                    title = "Update ${updateInfo.latestVersion} available",
                    message = "${updateInfo.notes.ifBlank { "A new version of Savewave is available." }} Install over this app to preserve your downloads and history.",
                    primaryLabel = "INSTALL UPDATE",
                    onPrimary = {
                        notice = null
                        scope.launch { performAppUpdateInstall(updateInfo) }
                    },
                    secondaryLabel = "RELEASE NOTES",
                    onSecondary = {
                        openExternal(updateInfo.releaseUrl)
                        notice = null
                    },
                )
            }
        }
    }

    suspend fun runDownloadForMedia(media: ResolvedMedia) {
        if (downloading || updatingEngine || autoUpdatingEngine) return
        downloading = true
        downloadProgress = 6f
        downloadEtaSec = -1L
        val res = engine.downloadMedia(
            media = media,
            mode = if (linkInfo?.isAudioOnly == true) "audio" else mode,
            onEta = { eta -> downloadEtaSec = eta },
            onProgress = { pct -> downloadProgress = pct },
        )
        downloading = false
        downloadEtaSec = -1L
        res.onSuccess { savedName ->
            downloadProgress = 100f
            history = historyStore.add(
                HistoryItem(
                    id = UUID.randomUUID().toString(),
                    title = if (media.platform == "direct") savedName else media.title,
                    creator = media.creator,
                    platform = media.platform,
                    mediaType = media.mediaType,
                    timestamp = System.currentTimeMillis(),
                    filename = savedName,
                )
            )
            notice = NoticeModal(
                title = "Saved",
                message = "$savedName was saved to Downloads/Savewave.",
            )
        }.onFailure { err ->
            val raw = err.message ?: "Download failed."
            val code = raw.substringBefore(':', "")
            val msg = raw.substringAfter(':', raw)
            if (code == "AUTH_REQUIRED" && media.platform == "instagram") {
                notice = NoticeModal(
                    title = "Instagram login required",
                    message = "Instagram blocked anonymous access to this Reel. Sign in once; your session stays only on your device.",
                    primaryLabel = "SIGN IN",
                    onPrimary = {
                        notice = null
                        pendingRetryAfterAuth = true
                        showInstagramLogin = true
                    },
                )
            } else if (code == "AUTH_REQUIRED") {
                notice = NoticeModal(
                    title = "Verification required",
                    message = if (media.platform == "youtube") {
                        "YouTube asked to verify you're not a bot on this network. Try updating the engine in Settings or switching networks."
                    } else {
                        msg
                    },
                )
            } else {
                notice = NoticeModal(title = "Download error", message = msg)
            }
        }
        downloadProgress = 0f
    }

    fun triggerSubmit() {
        val target = urlInput.trim()
        if (target.isEmpty() || resolving || downloading || updatingEngine || autoUpdatingEngine) return
        val currentInfo = classifyAndroidLink(target, detection)
        if (currentInfo?.isUnavailable == true) {
            notice = NoticeModal(
                title = "Unavailable",
                message = "Only Instagram Reels are supported right now.",
            )
            return
        }
        // Direct files & cloud links don't need yt-dlp — download straight away!
        if (currentInfo?.isDirect != true && !engineState.ready) {
            notice = NoticeModal(
                title = "Engine not ready",
                message = engineState.error ?: "The local media engine is still starting.",
            )
            return
        }
        focusManager.clearFocus()
        scope.launch {
            resolving = true
            resolvedMedia = null
            val effectiveMode = if (currentInfo?.isAudioOnly == true) "audio" else mode
            val result = engine.resolveMedia(target, effectiveMode)
            resolving = false
            result.onSuccess { media ->
                if (currentInfo?.isDirect == true && media.platform == "direct") {
                    runDownloadForMedia(media)
                } else if (media.selectionRequired && media.matchOptions.size >= 2) {
                    val opt1 = media.matchOptions[0]
                    val opt2 = media.matchOptions[1]
                    val desc = { idx: Int, o: MatchOption ->
                        val dur = o.duration?.let { " (${it / 60}:${(it % 60).toString().padStart(2, '0')})" }.orEmpty()
                        "$idx. ${o.title} - ${o.creator}$dur"
                    }
                    notice = NoticeModal(
                        title = "Pick match",
                        message = "Two equally strong matches were found.\n\n${desc(1, opt1)}\n${desc(2, opt2)}",
                        primaryLabel = "OPTION 1",
                        onPrimary = {
                            resolvedMedia = media.copy(
                                sourceUrl = opt1.sourceUrl,
                                selectionRequired = false,
                                matchOptions = emptyList(),
                                qualityLabel = "Selected match",
                            )
                            notice = null
                        },
                        secondaryLabel = "OPTION 2",
                        onSecondary = {
                            resolvedMedia = media.copy(
                                sourceUrl = opt2.sourceUrl,
                                selectionRequired = false,
                                matchOptions = emptyList(),
                                qualityLabel = "Selected match",
                            )
                            notice = null
                        },
                    )
                } else {
                    resolvedMedia = media
                }
            }.onFailure { err ->
                val raw = err.message ?: "Could not load link."
                val code = raw.substringBefore(':', "")
                val msg = raw.substringAfter(':', raw)
                if (code == "AUTH_REQUIRED" && currentInfo?.key == "INSTAGRAM") {
                    notice = NoticeModal(
                        title = "Instagram login required",
                        message = "Instagram blocked anonymous access to this Reel. Sign in once; your session stays only on your device.",
                        primaryLabel = "SIGN IN",
                        onPrimary = {
                            notice = null
                            pendingRetryAfterAuth = true
                            showInstagramLogin = true
                        },
                    )
                } else if (code == "AUTH_REQUIRED") {
                    notice = NoticeModal(
                        title = "Verification required",
                        message = if (currentInfo?.key == "YOUTUBE") {
                            "YouTube asked to verify you're not a bot on this network. Try updating the engine in Settings or switching networks."
                        } else {
                            msg
                        },
                    )
                } else {
                    notice = NoticeModal(
                        title = if (code == "MATCH_CONFIDENCE_LOW") "Match unclear" else "Could not load",
                        message = msg,
                    )
                }
            }
        }
    }

    fun triggerDownload() {
        val media = resolvedMedia ?: return
        scope.launch { runDownloadForMedia(media) }
    }

    if (showInstagramLogin) {
        InstagramAuthDialog(
            cookieFile = engine.instagramCookieFile(),
            onSuccess = {
                showInstagramLogin = false
                if (pendingRetryAfterAuth) {
                    pendingRetryAfterAuth = false
                    triggerSubmit()
                }
            },
            onDismiss = {
                showInstagramLogin = false
                pendingRetryAfterAuth = false
            },
        )
    }

    notice?.let { modal ->
        BrutalistModal(
            title = modal.title,
            message = modal.message,
            onDismiss = { notice = null },
            primaryLabel = modal.primaryLabel,
            onPrimary = modal.onPrimary,
            secondaryLabel = modal.secondaryLabel,
            onSecondary = modal.onSecondary,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .savewaveBackdrop()
            .imePadding(),
    ) {
        // 1. TOP NAVBAR — matching desktop translucent bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xE8191413))
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.savewave_logo),
                    contentDescription = "Savewave logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(SquircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.14f), SquircleShape),
                )
                Text(
                    text = "SAVEWAVE",
                    color = Color.White,
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    letterSpacing = (-0.5).sp,
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "v$APP_VERSION",
                    color = TextMuted,
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color(0x1AFFF0E4)),
        )

        // 2. ICON + LABEL TABS — matching desktop mobile-tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xEB191413)),
        ) {
            AppTab.entries.forEach { tab ->
                val selected = activeTab == tab
                val tabColor by animateColorAsState(
                    targetValue = if (selected) Color.White else Color(0xFFB9ABA1),
                    animationSpec = tween(200),
                    label = "tabColor",
                )
                val indicatorColor by animateColorAsState(
                    targetValue = if (selected) BrandRed else Color(0x1AFFF0E4),
                    animationSpec = tween(200),
                    label = "tabIndicatorColor",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable {
                            if (activeTab != tab) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activeTab = tab
                                if (tab == AppTab.HISTORY) {
                                    visibleHistoryCount = HISTORY_PAGE_SIZE
                                }
                            }
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 13.dp, horizontal = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PhIcon(
                            name = tab.icon,
                            tint = if (selected) BrandRed else tabColor,
                            size = 16.dp,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = tab.label,
                            color = tabColor,
                            fontFamily = SpaceGrotesk,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (tab == AppTab.HISTORY && history.isNotEmpty()) {
                            Spacer(Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) BrandRed.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.09f))
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = history.size.toString(),
                                    color = if (selected) Color(0xFFF8B4A6) else TextMuted,
                                    fontFamily = SpaceGrotesk,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(if (selected) 2.5.dp else 1.dp)
                            .background(indicatorColor),
                    )
                }
            }
        }

        // 3. TAB CONTENT + WORDMARK
        AnimatedContent(
            targetState = activeTab,
            modifier = Modifier.weight(1f),
            transitionSpec = {
                (fadeIn(animationSpec = tween(220)) + slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 40 }) togetherWith
                    (fadeOut(animationSpec = tween(150)) + slideOutVertically(tween(160)) { -it / 60 })
            },
            label = "tabTransition",
        ) { tab ->
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val viewportMinHeight = maxHeight
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = viewportMinHeight)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    when (tab) {
                        AppTab.DOWNLOADER -> DownloaderPage(
                            engineState = engineState,
                            engineUpdating = updatingEngine || autoUpdatingEngine,
                            urlInput = urlInput,
                            linkInfo = linkInfo,
                            showSupported = showSupported,
                            onToggleSupported = { showSupported = !showSupported },
                            mode = mode,
                            resolving = resolving,
                            resolvedMedia = resolvedMedia,
                            downloading = downloading,
                            downloadProgress = downloadProgress,
                            downloadEtaSec = downloadEtaSec,
                            onUrlChange = ::updateUrl,
                            onPasteClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = cm.primaryClip?.getItemAt(0)?.text?.toString()?.trim()
                                if (!clip.isNullOrEmpty()) {
                                    updateUrl(clip)
                                } else {
                                    notice = NoticeModal(
                                        title = "Clipboard",
                                        message = "Clipboard is empty or does not contain a text link.",
                                    )
                                }
                            },
                            onClearClick = { updateUrl("") },
                            onModeChange = { next ->
                                if (mode != next) {
                                    mode = next
                                    resolvedMedia = null
                                }
                            },
                            onSubmitClick = ::triggerSubmit,
                            onDownloadClick = ::triggerDownload,
                            onCancelDownload = { engine.cancelActiveDownload() },
                        )

                        AppTab.HISTORY -> HistoryPage(
                            history = history,
                            visibleCount = visibleHistoryCount,
                            onLoadMore = {
                                visibleHistoryCount = (visibleHistoryCount + HISTORY_PAGE_SIZE).coerceAtMost(history.size)
                            },
                            onClearHistory = {
                                historyStore.clear()
                                history = emptyList()
                                visibleHistoryCount = HISTORY_PAGE_SIZE
                            },
                            onItemClick = { item ->
                                val fileLabel = item.filename ?: item.title
                                notice = NoticeModal(
                                    title = "Saved on device",
                                    message = "$fileLabel\n\nLocation: Downloads/Savewave",
                                )
                            },
                            onGoToDownloader = { activeTab = AppTab.DOWNLOADER },
                        )

                        AppTab.PRIVACY -> PrivacyPage(
                            engineState = engineState,
                            updatingEngine = updatingEngine || autoUpdatingEngine || installingAppUpdate,
                            installingAppUpdate = installingAppUpdate,
                            appUpdateProgress = appUpdateProgress,
                            autoUpdateEnabled = autoUpdateEnabled,
                            updateStatusText = updateStatusText,
                            onToggleAutoUpdate = { enabled ->
                                autoUpdateEnabled = enabled
                                AppUpdater.setAutoUpdateEnabled(context, enabled)
                            },
                            canUpdate = !resolving && !downloading,
                            onOpenExternal = ::openExternal,
                            onCheckUpdates = {
                                scope.launch {
                                    if (updatingEngine || autoUpdatingEngine || installingAppUpdate || resolving || downloading || notice != null) return@launch
                                    val now = android.os.SystemClock.elapsedRealtime()
                                    if (now - lastUpdateCheckAtMs < 2_500L) return@launch
                                    lastUpdateCheckAtMs = now
                                    updatingEngine = true
                                    updateStatusText = ""
                                    try {
                                        val appResult = AppUpdater.checkForUpdate(context)
                                        val engineResult = if (engineState.ready) {
                                            runCatching { engine.updateEngineBinary() }
                                        } else {
                                            Result.failure(IllegalStateException("Engine is unavailable."))
                                        }
                                        if (engineResult.isSuccess) engineState = engineState.copy(version = engine.currentVersion())
                                        val release = appResult.getOrNull()
                                        if (release != null && release.updateAvailable && release.downloadUrl != null && autoUpdateEnabled) {
                                            updatingEngine = false
                                            performAppUpdateInstall(release)
                                            return@launch
                                        }
                                        if (release != null && release.updateAvailable && release.downloadUrl != null) {
                                            notice = NoticeModal(
                                                title = "Savewave ${release.latestVersion}",
                                                message = release.notes.ifBlank { "A new version of Savewave is available." },
                                                primaryLabel = "INSTALL UPDATE",
                                                onPrimary = {
                                                    notice = null
                                                    scope.launch { performAppUpdateInstall(release) }
                                                },
                                            )
                                        } else if (release != null) {
                                            updateStatusText = "Up to date"
                                        } else {
                                            updateStatusText = "Could not check right now"
                                        }
                                    } finally {
                                        updatingEngine = false
                                    }
                                }
                            },
                        )
                    }

                    SavewaveWordmark(onOpenWebsite = { openExternal("https://savewave.kuberbassi.com/") })
                }
            }
        }
    }
}

@Composable
private fun DownloaderPage(
    engineState: EngineInitState,
    engineUpdating: Boolean,
    urlInput: String,
    linkInfo: ClassifiedLink?,
    showSupported: Boolean,
    onToggleSupported: () -> Unit,
    mode: String,
    resolving: Boolean,
    resolvedMedia: ResolvedMedia?,
    downloading: Boolean,
    downloadProgress: Float,
    downloadEtaSec: Long,
    onUrlChange: (String) -> Unit,
    onPasteClick: () -> Unit,
    onClearClick: () -> Unit,
    onModeChange: (String) -> Unit,
    onSubmitClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onCancelDownload: () -> Unit,
) {
    val isUnavailable = linkInfo?.isUnavailable == true
    val isDirectFile = linkInfo?.isDirect == true
    val showModeToggle = linkInfo != null &&
        linkInfo.canChooseMode &&
        !linkInfo.isUnavailable &&
        !linkInfo.isAudioOnly &&
        !linkInfo.isDirect &&
        resolvedMedia?.mediaType != "image"

    val statusColor: Color
    val statusText: String
    val statusBg: Color
    val statusBorder: Color
    when {
        engineUpdating -> {
            statusColor = Color(0xFFFBBF24)
            statusText = "Updating"
            statusBg = Color(0xB30D0D0E)
            statusBorder = Color(0x33FFFFFF)
        }
        engineState.ready -> {
            statusColor = EmeraldReady
            statusText = "Ready"
            statusBg = Color(0xB30D0D0E)
            statusBorder = Color(0x4734D399)
        }
        engineState.initializing -> {
            statusColor = Color(0xFFFBBF24)
            statusText = "Starting"
            statusBg = Color(0xB30D0D0E)
            statusBorder = Color(0x33FFFFFF)
        }
        else -> {
            statusColor = Color(0xFFF87171)
            statusText = "Offline"
            statusBg = Color(0xB30D0D0E)
            statusBorder = Color(0x4DF87171)
        }
    }

    val submitEnabled = !resolving &&
        !downloading &&
        !engineUpdating &&
        urlInput.isNotBlank() &&
        !isUnavailable &&
        (isDirectFile || engineState.ready)

    Column(modifier = Modifier.fillMaxWidth()) {
        // Hero — matching desktop .app-hero
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 22.dp),
        ) {
            Text(
                text = buildAnnotatedString {
                    append("Keep the ")
                    withStyle(SpanStyle(color = Color(0xFFF28B74), fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)) {
                        append("good stuff.")
                    }
                },
                color = Color.White,
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                lineHeight = 36.sp,
                letterSpacing = (-0.8).sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Paste a link. Preview it. Save straight to your device.",
                color = Color(0xFFC1B4AA),
                fontFamily = SpaceGrotesk,
                fontSize = 15.sp,
                lineHeight = 22.sp,
            )
        }

        // Main unified Save card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RigCard(accentBar = true, borderColor = Color(0x1FFFF0E4)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Top Strip: Status pill + Supported toggle + Detected platform badge
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(statusBg)
                                    .border(1.dp, statusBorder, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(statusColor),
                                )
                                Text(
                                    text = statusText,
                                    color = if (engineState.ready && !engineUpdating) Color(0xFFA7F3D0) else TextSecondary,
                                    fontFamily = SpaceGrotesk,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (showSupported) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.05f))
                                    .border(
                                        1.dp,
                                        if (showSupported) Color.White.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.13f),
                                        RoundedCornerShape(999.dp),
                                    )
                                    .clickable { onToggleSupported() }
                                    .defaultMinSize(minHeight = 32.dp)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                PhIcon(name = "info", tint = if (showSupported) Color.White else Color(0xFFD6C8BE), size = 13.dp)
                                Text(
                                    text = "Supported",
                                    color = if (showSupported) Color.White else Color(0xFFD6C8BE),
                                    fontFamily = SpaceGrotesk,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                )
                                PhIcon(
                                    name = if (showSupported) "caretUp" else "caretDown",
                                    tint = if (showSupported) Color.White else Color(0xFFD6C8BE),
                                    size = 11.dp,
                                )
                            }
                        }

                        if (linkInfo != null) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (isUnavailable) Color(0x1AF87171) else Color(0xB80D0D0E))
                                    .border(
                                        1.dp,
                                        if (isUnavailable) Color(0x66F87171) else Color.White.copy(alpha = 0.14f),
                                        RoundedCornerShape(999.dp),
                                    )
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                PlatformVectorIcon(platform = linkInfo.icon, size = 13.dp)
                                Text(
                                    text = if (linkInfo.isAudioOnly) "${linkInfo.name} · Audio" else linkInfo.name,
                                    color = if (isUnavailable) Color(0xFFFCA5A5) else Color(0xFFF4EBE4),
                                    fontFamily = SpaceGrotesk,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // Engine error banner only when actually offline
                    if (!engineState.ready && !engineState.initializing && !engineState.error.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x2E7F1D1D))
                                .border(1.dp, Color(0x59F87171), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PhIcon(name = "warning", tint = Color(0xFFF87171), size = 16.dp)
                            Text(
                                text = engineState.error,
                                color = Color(0xFFFECACA),
                                fontFamily = SpaceGrotesk,
                                fontSize = 13.sp,
                            )
                        }
                    }

                    // Toggleable Visual Logo Grid — matches desktop .sw-supported-grid (NO Torrents on Android)
                    AnimatedVisibility(
                        visible = showSupported,
                        enter = fadeIn(tween(200)) + expandVertically(tween(220)),
                        exit = fadeOut(tween(140)) + shrinkVertically(tween(160)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xBF0D0D0E))
                                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SUPPORTED_PLATFORMS_MOBILE.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    pair.forEach { tile ->
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color.White.copy(alpha = 0.03f))
                                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                                                .padding(horizontal = 9.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color.White.copy(alpha = 0.05f)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                PlatformVectorIcon(platform = tile.key, size = 18.dp)
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = tile.label,
                                                    color = Color(0xFFF5EEE8),
                                                    fontFamily = SpaceGrotesk,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = tile.tag,
                                                    color = Color(0xFFA8998E),
                                                    fontFamily = SpaceGrotesk,
                                                    fontSize = 10.sp,
                                                    lineHeight = 12.sp,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Unified Smart Input — matching desktop .sw-smart-input
                    var inputFocused by remember { mutableStateOf(false) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xEB0C0A0A))
                            .border(
                                width = if (inputFocused) 1.5.dp else 1.dp,
                                color = if (inputFocused) BrandRed else Color(0x38FFF0E4),
                                shape = RoundedCornerShape(12.dp),
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier.size(26.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (linkInfo != null) {
                                    PlatformVectorIcon(platform = linkInfo.icon, size = 19.dp)
                                } else {
                                    PhIcon(name = "link", tint = Color(0xFF71717A), size = 18.dp)
                                }
                            }

                            BasicTextField(
                                value = urlInput,
                                onValueChange = onUrlChange,
                                singleLine = true,
                                cursorBrush = SolidColor(BrandRed),
                                textStyle = TextStyle(color = Color.White, fontFamily = SpaceGrotesk, fontSize = 15.sp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(onGo = { onSubmitClick() }),
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { inputFocused = it.isFocused },
                                decorationBox = { innerTextField ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 44.dp),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (urlInput.isEmpty()) {
                                            Text(
                                                text = "Paste a link",
                                                color = Color(0xFF8F8279),
                                                fontFamily = SpaceGrotesk,
                                                fontSize = 15.sp,
                                                maxLines = 1,
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(Color.White.copy(alpha = 0.06f))
                                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(9.dp))
                                    .clickable { if (urlInput.isEmpty()) onPasteClick() else onClearClick() },
                                contentAlignment = Alignment.Center,
                            ) {
                                PhIcon(
                                    name = if (urlInput.isEmpty()) "paste" else "x",
                                    tint = Color(0xFFE8DFD8),
                                    size = 18.dp,
                                    contentDescription = if (urlInput.isEmpty()) "Paste link" else "Clear input",
                                )
                            }

                            RigButton(
                                onClick = onSubmitClick,
                                variant = RigButtonVariant.RED,
                                enabled = submitEnabled,
                                height = 44.dp,
                                modifier = Modifier.weight(1f),
                            ) {
                                if (resolving || (isDirectFile && downloading)) {
                                    RigSpinner(size = 16.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (isDirectFile && downloading) "${downloadProgress.toInt()}%" else "Loading",
                                        color = Color.White,
                                        fontFamily = SpaceGrotesk,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                    )
                                } else {
                                    PhIcon(
                                        name = if (isDirectFile) "download" else "search",
                                        tint = Color.White,
                                        size = 16.dp,
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        text = if (isDirectFile) "Download" else "Preview",
                                        color = Color.White,
                                        fontFamily = SpaceGrotesk,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                    )
                                }
                            }
                        }
                    }

                    // Progress indicator during resolving or direct one-tap download
                    if (resolving || (isDirectFile && downloading && resolvedMedia == null)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SlimProgressBar(
                                progress = if (downloading && downloadProgress > 0f) downloadProgress / 100f else null,
                            )
                            if (isDirectFile && downloading && resolvedMedia == null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Downloading ${downloadProgress.toInt()}%",
                                        color = TextMuted,
                                        fontFamily = SpaceGrotesk,
                                        fontSize = 12.sp,
                                    )
                                    Text(
                                        text = "Cancel",
                                        color = Color(0xFFF28B74),
                                        fontFamily = SpaceGrotesk,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        modifier = Modifier
                                            .clickable { onCancelDownload() }
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Contextual Format Toggle — ONLY for single media links supporting both Video & Audio
                    if (showModeToggle) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xCC0D0D0E))
                                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf("video" to "Video", "audio" to "Audio").forEach { (value, label) ->
                                val selected = mode == value
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (selected) BrandRed else Color.Transparent)
                                        .clickable { onModeChange(value) }
                                        .defaultMinSize(minHeight = 40.dp)
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    PhIcon(
                                        name = value,
                                        tint = if (selected) Color.White else Color(0xFFA8998E),
                                        size = 15.dp,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = label,
                                        color = if (selected) Color.White else Color(0xFFA8998E),
                                        fontFamily = SpaceGrotesk,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                    )
                                }
                            }
                        }
                    }

                    // Unavailable source note (matches desktop)
                    if (isUnavailable) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x2E7F1D1D))
                                .border(1.dp, Color(0x59F87171), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PhIcon(name = "warning", tint = Color(0xFFF28B74), size = 16.dp)
                            Text(
                                text = "Only Instagram Reels are supported right now.",
                                color = Color(0xFFFECACA),
                                fontFamily = SpaceGrotesk,
                                fontSize = 13.sp,
                            )
                        }
                    }

                    // Single-Link Preview Card — matching desktop .media-preview-card
                    AnimatedVisibility(
                        visible = resolvedMedia != null,
                        enter = fadeIn(tween(240)) + expandVertically(tween(240)),
                        exit = fadeOut(tween(140)) + shrinkVertically(tween(140)),
                    ) {
                        resolvedMedia?.let { media ->
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(Color.White.copy(alpha = 0.10f)),
                                )

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF0D0D0E))
                                        .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (media.thumbnail != null) {
                                            AsyncImage(
                                                model = media.thumbnail,
                                                contentDescription = media.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(72.dp)
                                                    .clip(SquircleShape)
                                                    .border(1.dp, Color.White.copy(alpha = 0.15f), SquircleShape),
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(72.dp)
                                                    .clip(SquircleShape)
                                                    .background(Color.White.copy(alpha = 0.04f))
                                                    .border(1.dp, Color.White.copy(alpha = 0.10f), SquircleShape),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                PlatformVectorIcon(platform = media.platform, size = 28.dp)
                                            }
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = media.title,
                                                color = Color.White,
                                                fontFamily = SpaceGrotesk,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                lineHeight = 20.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = media.creator.ifBlank { "Savewave" },
                                                color = TextMuted,
                                                fontFamily = SpaceGrotesk,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Spacer(Modifier.height(7.dp))
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                MetaTag {
                                                    PlatformVectorIcon(platform = media.platform, size = 12.dp)
                                                    Text(
                                                        text = media.platform.uppercase(),
                                                        color = Color(0xFFD6C8BE),
                                                        fontFamily = SpaceGrotesk,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 10.sp,
                                                    )
                                                }
                                                MetaTag {
                                                    PhIcon(
                                                        name = when (media.mediaType) {
                                                            "audio" -> "audio"
                                                            "file" -> "file"
                                                            else -> "video"
                                                        },
                                                        tint = Color(0xFFD6C8BE),
                                                        size = 11.dp,
                                                    )
                                                    Text(
                                                        text = media.mediaType.uppercase(),
                                                        color = Color(0xFFD6C8BE),
                                                        fontFamily = SpaceGrotesk,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 10.sp,
                                                    )
                                                }
                                                media.duration?.takeIf { it > 0 }?.let { dur ->
                                                    MetaTag {
                                                        Text(
                                                            text = "${dur / 60}:${(dur % 60).toString().padStart(2, '0')}",
                                                            color = Color(0xFFD6C8BE),
                                                            fontFamily = SpaceGrotesk,
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 10.sp,
                                                        )
                                                    }
                                                }
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = media.qualityLabel,
                                                color = Color(0xFFF28B74),
                                                fontFamily = SpaceGrotesk,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 12.sp,
                                            )
                                        }
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        RigButton(
                                            onClick = onDownloadClick,
                                            variant = RigButtonVariant.RED,
                                            enabled = !downloading && !engineUpdating,
                                            height = 46.dp,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            PhIcon(name = "download", tint = Color.White, size = 16.dp)
                                            Spacer(Modifier.width(7.dp))
                                            Text(
                                                text = if (downloading) "${downloadProgress.toInt()}%" else "Save",
                                                color = Color.White,
                                                fontFamily = SpaceGrotesk,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                            )
                                        }

                                        if (downloading) {
                                            SlimProgressBar(progress = downloadProgress / 100f)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = if (downloadEtaSec > 0L) {
                                                        "ETA ${downloadEtaSec / 60}:${(downloadEtaSec % 60).toString().padStart(2, '0')}"
                                                    } else {
                                                        "Saving to Downloads/Savewave"
                                                    },
                                                    color = TextMuted,
                                                    fontFamily = SpaceGrotesk,
                                                    fontSize = 12.sp,
                                                )
                                                Text(
                                                    text = "Cancel",
                                                    color = Color(0xFFF28B74),
                                                    fontFamily = SpaceGrotesk,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 12.sp,
                                                    modifier = Modifier
                                                        .clickable { onCancelDownload() }
                                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaTag(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

@Composable
private fun HistoryPage(
    history: List<HistoryItem>,
    visibleCount: Int,
    onLoadMore: () -> Unit,
    onClearHistory: () -> Unit,
    onItemClick: (HistoryItem) -> Unit,
    onGoToDownloader: () -> Unit,
) {
    val fmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 20.dp),
    ) {
        RigCard(accentBar = true, borderColor = Color(0x1FFFF0E4)) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PhIcon(name = "history", tint = Color(0xFFF28B74), size = 18.dp)
                        Column {
                            Text(
                                text = "History",
                                color = Color.White,
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            )
                            Text(
                                text = "Stored locally · Never synced",
                                color = TextDim,
                                fontFamily = SpaceGrotesk,
                                fontSize = 12.sp,
                            )
                        }
                    }
                    if (history.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .border(1.dp, Color.White.copy(alpha = 0.13f), RoundedCornerShape(999.dp))
                                .clickable { onClearHistory() }
                                .defaultMinSize(minHeight = 36.dp)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            PhIcon(name = "trash", tint = Color(0xFFD6C8BE), size = 14.dp)
                            Text(
                                text = "Clear",
                                color = Color(0xFFD6C8BE),
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }

                if (history.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0D0D0E))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PhIcon(name = "history", tint = Color(0xFF52525B), size = 28.dp)
                        Text(
                            text = "Nothing saved yet.",
                            color = Color(0xFF8F8279),
                            fontFamily = SpaceGrotesk,
                            fontSize = 14.sp,
                        )
                        Spacer(Modifier.height(2.dp))
                        RigButton(
                            onClick = onGoToDownloader,
                            variant = RigButtonVariant.RED,
                            height = 42.dp,
                        ) {
                            PhIcon(name = "download", tint = Color.White, size = 15.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Open Save",
                                color = Color.White,
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        history.take(visibleCount).forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xD10D0D0E))
                                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
                                    .clickable { onItemClick(item) }
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.White.copy(alpha = 0.05f))
                                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    PlatformVectorIcon(platform = item.platform, size = 19.dp)
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        color = Color(0xFFF8F1E8),
                                        fontFamily = SpaceGrotesk,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Text(
                                            text = item.creator.ifBlank { item.platform.replaceFirstChar(Char::titlecase) },
                                            color = Color(0xFFA8998E),
                                            fontFamily = SpaceGrotesk,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        Text("·", color = Color(0xFF71717A), fontSize = 12.sp)
                                        PhIcon(
                                            name = when (item.mediaType) {
                                                "audio" -> "audio"
                                                "file" -> "file"
                                                else -> "video"
                                            },
                                            tint = Color(0xFFA8998E),
                                            size = 12.dp,
                                        )
                                        Text("·", color = Color(0xFF71717A), fontSize = 12.sp)
                                        Text(
                                            text = fmt.format(Date(item.timestamp)),
                                            color = Color(0xFFA8998E),
                                            fontFamily = SpaceGrotesk,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                        )
                                    }
                                }

                                PhIcon(name = "checkCircle", tint = EmeraldReady, size = 18.dp, contentDescription = "Saved")
                            }
                        }

                        if (visibleCount < history.size) {
                            Spacer(Modifier.height(4.dp))
                            RigButton(
                                onClick = onLoadMore,
                                variant = RigButtonVariant.OUTLINE,
                                height = 42.dp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                PhIcon(name = "arrowDown", tint = Color.White, size = 15.dp)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "More (${history.size - visibleCount})",
                                    color = Color.White,
                                    fontFamily = SpaceGrotesk,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyPage(
    engineState: EngineInitState,
    updatingEngine: Boolean,
    installingAppUpdate: Boolean,
    appUpdateProgress: Int,
    autoUpdateEnabled: Boolean,
    updateStatusText: String,
    onToggleAutoUpdate: (Boolean) -> Unit,
    canUpdate: Boolean,
    onOpenExternal: (String) -> Unit,
    onCheckUpdates: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 20.dp),
    ) {
        RigCard(accentBar = true, borderColor = Color(0x1FFFF0E4)) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = buildAnnotatedString {
                            append("Your space. ")
                            withStyle(SpanStyle(color = Color(0xFFF28B74), fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)) {
                                append("Your media.")
                            }
                        },
                        color = Color.White,
                        fontFamily = SpaceGrotesk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 26.sp,
                        lineHeight = 31.sp,
                    )
                    Text(
                        text = "Private by design.",
                        color = Color(0xFFC1B4AA),
                        fontFamily = SpaceGrotesk,
                        fontSize = 15.sp,
                    )
                }

                // 4 privacy cards matching desktop
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PRIVACY_CARDS.forEach { card ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xC70D0D0E))
                                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PhIcon(name = card.icon, tint = Color(0xFFF28B74), size = 16.dp)
                                Text(
                                    text = card.title,
                                    color = Color.White,
                                    fontFamily = SpaceGrotesk,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                )
                            }
                            Text(
                                text = card.copy,
                                color = Color(0xFFC1B4AA),
                                fontFamily = SpaceGrotesk,
                                fontSize = 13.5.sp,
                                lineHeight = 19.sp,
                            )
                        }
                    }
                }

                // Updates & Credits card matching desktop .app-maintenance
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PanelDark)
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PhIcon(name = "refresh", tint = Color(0xFFF28B74), size = 16.dp)
                            Text(
                                text = "Updates",
                                color = Color(0xFFFFF4E9),
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                            )
                        }
                        Text(
                            text = if (updateStatusText.isNotBlank()) {
                                "Savewave v$APP_VERSION · $updateStatusText"
                            } else {
                                "Savewave v$APP_VERSION · Engine ${engineState.version}"
                            },
                            color = if (updateStatusText == "Up to date") Color(0xFF8EE3B1) else Color(0xFFC2B3A8),
                            fontFamily = SpaceGrotesk,
                            fontSize = 13.sp,
                        )
                        Text(
                            text = "Checks quietly in the background — only notifies when an update is ready",
                            color = Color(0xFF8F8279),
                            fontFamily = SpaceGrotesk,
                            fontSize = 12.sp,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.03f))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                            .clickable { onToggleAutoUpdate(!autoUpdateEnabled) }
                            .defaultMinSize(minHeight = 46.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Automatic updates (every 6h)",
                            color = TextSecondary,
                            fontFamily = SpaceGrotesk,
                            fontSize = 13.5.sp,
                        )
                        Box(
                            modifier = Modifier
                                .width(42.dp)
                                .height(24.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (autoUpdateEnabled) BrandRed else Color.White.copy(alpha = 0.16f))
                                .padding(3.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .align(if (autoUpdateEnabled) Alignment.CenterEnd else Alignment.CenterStart)
                                    .clip(CircleShape)
                                    .background(Color.White),
                            )
                        }
                    }

                    RigButton(
                        onClick = onCheckUpdates,
                        enabled = !updatingEngine && canUpdate,
                        variant = RigButtonVariant.RED,
                        height = 46.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (updatingEngine && !installingAppUpdate) {
                            RigSpinner(size = 16.dp)
                            Spacer(Modifier.width(8.dp))
                        } else {
                            PhIcon(
                                name = if (installingAppUpdate) "download" else "refresh",
                                tint = Color.White,
                                size = 16.dp,
                            )
                            Spacer(Modifier.width(7.dp))
                        }
                        Text(
                            text = when {
                                installingAppUpdate -> "Installing $appUpdateProgress%"
                                updatingEngine -> "Checking"
                                else -> "Check updates"
                            },
                            color = Color.White,
                            fontFamily = SpaceGrotesk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.09f)),
                    )

                    // Credits & Website bar matching desktop verbatim
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onOpenExternal("https://kuberbassi.com") }
                                .defaultMinSize(minHeight = 40.dp)
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PhIcon(name = "copyright", tint = TextMuted, size = 14.dp)
                            Text(
                                text = "Kuber Bassi",
                                color = TextSecondary,
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            listOf(
                                Triple("Website", "https://savewave.kuberbassi.com/", "globe"),
                                Triple("GitHub", "https://github.com/kuberbassi/savewave", "github"),
                                Triple("Email", "mailto:me@kuberbassi.com", "mail"),
                            ).forEach { (desc, url, iconName) ->
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.05f))
                                        .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                                        .clickable { onOpenExternal(url) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    PhIcon(name = iconName, tint = Color.White, size = 17.dp, contentDescription = desc)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavewaveWordmark(onOpenWebsite: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(65.dp)
            .clipToBounds()
            .clickable(onClickLabel = "Open Savewave website", onClick = onOpenWebsite),
        contentAlignment = Alignment.TopCenter,
    ) {
        Text(
            text = "SAVEWAVE",
            color = Color(0x1AF3EEE5),
            fontFamily = SpaceGrotesk,
            fontWeight = FontWeight.Bold,
            fontSize = 68.sp,
            lineHeight = 76.sp,
            maxLines = 1,
            softWrap = false,
        )
    }
}
