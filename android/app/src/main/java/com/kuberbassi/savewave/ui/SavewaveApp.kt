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
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.kuberbassi.savewave.updater.AndroidUpdateInfo
import com.kuberbassi.savewave.updater.AppUpdater
import com.kuberbassi.savewave.updater.UpdateInstallResult
import com.kuberbassi.savewave.ui.components.BrutalistModal
import com.kuberbassi.savewave.ui.components.PlatformVectorIcon
import com.kuberbassi.savewave.ui.components.RigButton
import com.kuberbassi.savewave.ui.components.RigButtonVariant
import com.kuberbassi.savewave.ui.components.RigCard
import com.kuberbassi.savewave.ui.components.RigSpinner
import com.kuberbassi.savewave.ui.components.SlimProgressBar
import com.kuberbassi.savewave.ui.components.paperDarkTexture
import com.kuberbassi.savewave.ui.theme.BorderStrong
import com.kuberbassi.savewave.ui.theme.BorderSubtle
import com.kuberbassi.savewave.ui.theme.BrandRed
import com.kuberbassi.savewave.ui.theme.ChamferCardShape
import com.kuberbassi.savewave.ui.theme.EmeraldReady
import com.kuberbassi.savewave.ui.theme.PanelDark
import com.kuberbassi.savewave.ui.theme.PanelSoft
import com.kuberbassi.savewave.ui.theme.SpaceGrotesk
import com.kuberbassi.savewave.ui.theme.SquircleShape
import com.kuberbassi.savewave.ui.theme.TextDim
import com.kuberbassi.savewave.ui.theme.TextMuted
import com.kuberbassi.savewave.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private const val APP_VERSION = "2.0.17"
private const val HISTORY_PAGE_SIZE = 8

private enum class AppTab(val label: String) {
    DOWNLOADER("DOWNLOADER"),
    HISTORY("HISTORY"),
    PRIVACY("PRIVACY"),
}

private val PRIVACY_CARDS = listOf(
    "On your device" to "Processing and download history stay on your device.",
    "No account" to "Savewave does not require an account or upload media to our servers.",
    "Your connections" to "Source sites receive your device's network requests.",
    "You're in control" to "Clear your local history whenever you want.",
)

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
    var installingAppUpdate by remember { mutableStateOf(false) }
    var appUpdateProgress by remember { mutableIntStateOf(0) }
    var pendingRetryAfterAuth by remember { mutableStateOf(false) }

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
                        title = "INSTALLING UPDATE ${info.latestVersion}",
                        message = "Savewave is installing v${info.latestVersion} in the background. The app will refresh once complete.",
                    )
                }
                UpdateInstallResult.NeedsInstallPermission -> {
                    notice = NoticeModal(
                        title = "ALLOW APP UPDATES",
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
                        title = "UPDATE FAILED",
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
                        val checked = runCatching { engine.updateEngineBinary(force = false) }
                        engineState = engineState.copy(version = if (checked.isSuccess) engine.currentVersion() else "unknown")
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
                    title = "UPDATE ${updateInfo.latestVersion} AVAILABLE",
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

    fun triggerResolve() {
        val target = urlInput.trim()
        if (target.isEmpty() || resolving || updatingEngine || autoUpdatingEngine) return
        if (detection?.unavailable == true) {
            notice = NoticeModal(
                title = "SOURCE UNAVAILABLE",
                message = "This source is not currently supported by Savewave.",
            )
            return
        }
        if (!engineState.ready) {
            notice = NoticeModal(
                title = "ENGINE NOT READY",
                message = engineState.error ?: "The local media engine is still initializing.",
            )
            return
        }
        focusManager.clearFocus()
        scope.launch {
            resolving = true
            resolvedMedia = null
            val result = engine.resolveMedia(target, mode)
            resolving = false
            result.onSuccess { media ->
                if (media.selectionRequired && media.matchOptions.size >= 2) {
                    val opt1 = media.matchOptions[0]
                    val opt2 = media.matchOptions[1]
                    val desc = { idx: Int, o: MatchOption ->
                        val dur = o.duration?.let { " (${it / 60}:${(it % 60).toString().padStart(2, '0')})" }.orEmpty()
                        "$idx. ${o.title} - ${o.creator}$dur"
                    }
                    notice = NoticeModal(
                        title = "CHOOSE THE CORRECT RECORDING",
                        message = "Savewave found two equally strong matches and will not guess.\n\n${desc(1, opt1)}\n${desc(2, opt2)}",
                        primaryLabel = "USE OPTION 1",
                        onPrimary = {
                            resolvedMedia = media.copy(
                                sourceUrl = opt1.sourceUrl,
                                selectionRequired = false,
                                matchOptions = emptyList(),
                                qualityLabel = "Explicitly selected match",
                            )
                            notice = null
                        },
                        secondaryLabel = "USE OPTION 2",
                        onSecondary = {
                            resolvedMedia = media.copy(
                                sourceUrl = opt2.sourceUrl,
                                selectionRequired = false,
                                matchOptions = emptyList(),
                                qualityLabel = "Explicitly selected match",
                            )
                            notice = null
                        },
                    )
                } else {
                    resolvedMedia = media
                }
            }.onFailure { err ->
                val raw = err.message ?: "Extraction failed."
                val code = raw.substringBefore(':', "")
                val msg = raw.substringAfter(':', raw)
                if (code == "AUTH_REQUIRED") {
                    notice = NoticeModal(
                        title = "INSTAGRAM LOGIN REQUIRED",
                        message = "Instagram blocked anonymous access to this Reel. Log in once; your session stays strictly on your device.",
                        primaryLabel = "LOG IN TO INSTAGRAM",
                        onPrimary = {
                            notice = null
                            pendingRetryAfterAuth = true
                            showInstagramLogin = true
                        },
                    )
                } else {
                    notice = NoticeModal(
                        title = if (code == "MATCH_CONFIDENCE_LOW") "MATCH NOT CONFIDENT" else "EXTRACTION ERROR",
                        message = msg,
                    )
                }
            }
        }
    }

    fun triggerDownload() {
        val media = resolvedMedia ?: return
        if (downloading || updatingEngine || autoUpdatingEngine) return
        scope.launch {
            downloading = true
            downloadProgress = 8f
            downloadEtaSec = -1L
            val res = engine.downloadMedia(
                media = media,
                mode = mode,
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
                        title = media.title,
                        creator = media.creator,
                        platform = media.platform,
                        mediaType = media.mediaType,
                        timestamp = System.currentTimeMillis(),
                        filename = savedName,
                    )
                )
                notice = NoticeModal(
                    title = "DOWNLOAD COMPLETE",
                    message = "$savedName was saved to Downloads/Savewave.",
                )
            }.onFailure { err ->
                val raw = err.message ?: "Download failed."
                val code = raw.substringBefore(':', "")
                val msg = raw.substringAfter(':', raw)
                if (code == "AUTH_REQUIRED") {
                    notice = NoticeModal(
                        title = "INSTAGRAM LOGIN REQUIRED",
                        message = "Instagram blocked anonymous access to this Reel. Log in once; your session stays strictly on your device.",
                        primaryLabel = "LOG IN TO INSTAGRAM",
                        onPrimary = {
                            notice = null
                            pendingRetryAfterAuth = true
                            showInstagramLogin = true
                        },
                    )
                } else {
                    notice = NoticeModal(title = "DOWNLOAD ERROR", message = msg)
                }
            }
            downloadProgress = 0f
        }
    }

    if (showInstagramLogin) {
        InstagramAuthDialog(
            cookieFile = engine.instagramCookieFile(),
            onSuccess = {
                showInstagramLogin = false
                if (pendingRetryAfterAuth) {
                    pendingRetryAfterAuth = false
                    triggerResolve()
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
            .background(PanelDark)
            .imePadding()
    ) {
        // 1. TOP NAVBAR (#E03D27 with squircle logo, brand title, and Rust Core pill)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PanelDark)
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
                        .size(34.dp)
                        .clip(SquircleShape)
                        .border(1.dp, Color.Black.copy(alpha = 0.25f), SquircleShape),
                )
                Text(
                    text = "SAVEWAVE",
                    color = Color.White,
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    letterSpacing = (-0.6).sp,
                )
            }

            Box(
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.14f))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "v$APP_VERSION",
                    color = TextMuted,
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 1.sp,
                )
            }
        }

        // Header divider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(BorderSubtle)
        )

        // 2. SIGNATURE MOBILE TABS (.mobile-tabs in public/style.css)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PanelDark),
        ) {
            AppTab.entries.forEach { tab ->
                val selected = activeTab == tab
                val tabColor by animateColorAsState(
                    targetValue = if (selected) Color.White else TextMuted,
                    animationSpec = tween(220),
                    label = "tabColor",
                )
                val indicatorColor by animateColorAsState(
                    targetValue = if (selected) BrandRed else BorderSubtle,
                    animationSpec = tween(220),
                    label = "tabIndicatorColor",
                )
                val label = if (tab == AppTab.HISTORY && history.isNotEmpty()) {
                    "${tab.label} (${history.size})"
                } else {
                    tab.label
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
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
                    Text(
                        text = label,
                        color = tabColor,
                        fontFamily = SpaceGrotesk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 13.dp, horizontal = 4.dp),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(if (selected) 3.dp else 1.dp)
                            .background(indicatorColor)
                    )
                }
            }
        }

        // 3. TAB CONTENT + FOOTER
        AnimatedContent(
            targetState = activeTab,
            modifier = Modifier.weight(1f),
            transitionSpec = {
                (fadeIn(animationSpec = tween(240)) + slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 40 }) togetherWith
                    (fadeOut(animationSpec = tween(160)) + slideOutVertically(tween(180)) { -it / 60 })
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
                        detection = detection,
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
                                    title = "CLIPBOARD",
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
                        onResolveClick = ::triggerResolve,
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
                                title = "SAVED ON DEVICE",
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
                        onToggleAutoUpdate = { enabled ->
                            autoUpdateEnabled = enabled
                            AppUpdater.setAutoUpdateEnabled(context, enabled)
                        },
                        canUpdate = !resolving && !downloading,
                        onCheckUpdates = {
                            scope.launch {
                                if (updatingEngine || autoUpdatingEngine || installingAppUpdate || resolving || downloading || notice != null) return@launch
                                val now = android.os.SystemClock.elapsedRealtime()
                                if (now - lastUpdateCheckAtMs < 2_500L) return@launch
                                lastUpdateCheckAtMs = now
                                updatingEngine = true
                                try {
                                    val appResult = AppUpdater.checkForUpdate(context)
                                    val engineResult = if (engineState.ready) runCatching { engine.updateEngineBinary() }
                                        else Result.failure(IllegalStateException("Engine is unavailable."))
                                    if (engineResult.isSuccess) engineState = engineState.copy(version = engine.currentVersion())
                                    val release = appResult.getOrNull()
                                    if (release != null && release.updateAvailable && release.downloadUrl != null && autoUpdateEnabled) {
                                        updatingEngine = false
                                        performAppUpdateInstall(release)
                                        return@launch
                                    }
                                    val details = buildList {
                                        add(when {
                                            release == null -> "Could not check for a Savewave update."
                                            release.updateAvailable -> "Savewave ${release.latestVersion} is available."
                                            else -> "Savewave is up to date."
                                        })
                                        add(if (engineResult.isSuccess) "yt-dlp is up to date." else "Could not update yt-dlp. Check your connection and try again.")
                                    }.joinToString("\n")
                                    notice = NoticeModal(
                                        title = "UPDATE CHECK",
                                        message = details,
                                        primaryLabel = if (release?.updateAvailable == true && release.downloadUrl != null) "INSTALL UPDATE" else null,
                                        onPrimary = if (release?.updateAvailable == true && release.downloadUrl != null) ({
                                            notice = null
                                            scope.launch { performAppUpdateInstall(release) }
                                        }) else null,
                                    )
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
    detection: SourceDetection?,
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
    onResolveClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onCancelDownload: () -> Unit,
) {
    val isAudioOnlySource = detection?.source == "spotify" || detection?.source == "soundcloud"
    val isOriginalPost = detection?.source == "threads"
    val isUnavailable = detection?.unavailable == true

    Column(modifier = Modifier.fillMaxWidth()) {
        // Keep the task prominent and the supporting copy brief.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(PanelDark)
                .padding(horizontal = 18.dp, vertical = 20.dp),
        ) {
            Text(
                text = buildAnnotatedString {
                    append("Keep the ")
                    withStyle(SpanStyle(color = BrandRed, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)) {
                        append("good stuff.")
                    }
                },
                color = Color.White,
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp,
                lineHeight = 36.sp,
            )
            Spacer(Modifier.height(5.dp))

            Text(
                text = "Paste a link. Preview it. Save it to your device.",
                color = TextMuted,
                fontFamily = SpaceGrotesk,
                fontSize = 16.sp,
                lineHeight = 23.sp,
            )
        }

        // Focus the workspace on the input and its current state.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .paperDarkTexture(PanelDark)
                .padding(horizontal = 14.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RigCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Resolver Card Header
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "MEDIA LINK",
                            color = TextMuted,
                            fontFamily = SpaceGrotesk,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            letterSpacing = 1.2.sp,
                        )
                        if (detection != null) Text(
                            text = sourceStatusBadge(detection),
                            color = BrandRed,
                            fontFamily = SpaceGrotesk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            letterSpacing = 0.8.sp,
                        )
                    }

                    // Helper Status Strip (.helper-status)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PanelSoft.copy(alpha = 0.78f))
                            .border(1.dp, BorderSubtle)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "ENGINE",
                                color = TextSecondary,
                                fontFamily = SpaceGrotesk,
                                fontSize = 12.sp,
                                letterSpacing = 0.8.sp,
                            )
                            Text(
                                text = when {
                                    engineUpdating -> "UPDATING"
                                    engineState.ready -> "CONNECTED"
                                    engineState.initializing -> "CHECKING"
                                    else -> "UNAVAILABLE"
                                },
                                color = when {
                                    engineUpdating -> TextMuted
                                    engineState.ready -> EmeraldReady
                                    engineState.initializing -> TextMuted
                                    else -> BrandRed
                                },
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = 0.6.sp,
                            )
                        }
                        if (!engineState.ready && !engineState.initializing && !engineState.error.isNullOrBlank()) {
                            Text(
                                text = engineState.error,
                                color = TextMuted,
                                fontFamily = SpaceGrotesk,
                                fontSize = 12.sp,
                            )
                        }
                    }

                    // One clearly editable field with its action alongside it.
                    var inputFocused by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PanelDark)
                            .border(1.dp, if (inputFocused) BrandRed else BorderStrong, RoundedCornerShape(12.dp))
                            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BasicTextField(
                            value = urlInput,
                            onValueChange = onUrlChange,
                            singleLine = true,
                            cursorBrush = SolidColor(BrandRed),
                            textStyle = TextStyle(color = Color.White, fontFamily = SpaceGrotesk, fontSize = 16.sp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { onResolveClick() }),
                            modifier = Modifier.weight(1f).onFocusChanged { inputFocused = it.isFocused },
                            decorationBox = { innerTextField ->
                                Box(modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 44.dp), contentAlignment = Alignment.CenterStart) {
                                    if (urlInput.isEmpty()) Text(
                                        text = "Paste a media link",
                                        color = TextDim,
                                        fontFamily = SpaceGrotesk,
                                        fontSize = 16.sp,
                                        maxLines = 1,
                                    )
                                    innerTextField()
                                }
                            },
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.10f))
                                .clickable { if (urlInput.isEmpty()) onPasteClick() else onClearClick() }
                                .defaultMinSize(minHeight = 44.dp)
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (urlInput.isEmpty()) "Paste" else "Clear",
                                color = TextSecondary,
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                            )
                        }
                    }

                    // Resolve Button
                    RigButton(
                        onClick = onResolveClick,
                        variant = RigButtonVariant.RED,
                        enabled = !resolving && !engineUpdating && engineState.ready && urlInput.isNotBlank() && !isUnavailable,
                        height = 48.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (resolving) {
                            RigSpinner(size = 16.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "RESOLVING",
                                color = Color.White,
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = 1.2.sp,
                            )
                        } else {
                            Text(
                                text = "RESOLVE",
                                color = Color.White,
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = 1.4.sp,
                            )
                        }
                    }

                    if (resolving) {
                        SlimProgressBar(progress = null)
                    }

                    // Format Mode Toggle / Source Notice
                    when {
                        isUnavailable -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(PanelDark)
                                    .border(1.dp, BorderSubtle)
                                    .padding(vertical = 12.dp, horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "THIS SOURCE IS NOT CURRENTLY SUPPORTED BY SAVEWAVE.",
                                    color = BrandRed,
                                    fontFamily = SpaceGrotesk,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }

                        detection?.source == "direct" || resolvedMedia?.mediaType == "image" -> Unit

                        isAudioOnlySource -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(PanelDark)
                                    .border(1.dp, BorderSubtle)
                                    .padding(vertical = 12.dp, horizontal = 14.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PlatformVectorIcon(platform = detection!!.source, size = 15.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "AUDIO ONLY SOURCE DETECTED",
                                    color = BrandRed,
                                    fontFamily = SpaceGrotesk,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    letterSpacing = 0.8.sp,
                                )
                            }
                        }

                        isOriginalPost -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(PanelDark)
                                    .border(1.dp, BorderSubtle)
                                    .padding(vertical = 12.dp, horizontal = 14.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PlatformVectorIcon(platform = detection!!.source, size = 15.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "ORIGINAL POST MEDIA",
                                    color = BrandRed,
                                    fontFamily = SpaceGrotesk,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    letterSpacing = 0.8.sp,
                                )
                            }
                        }

                        else -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(PanelDark)
                                    .border(1.dp, BorderSubtle)
                                    .padding(5.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf("video" to "VIDEO", "audio" to "AUDIO").forEach { (value, label) ->
                                    val selected = mode == value
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .background(if (selected) BrandRed else Color.Transparent)
                                            .clickable { onModeChange(value) }
                                            .padding(vertical = 11.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (selected) Color.White else TextMuted,
                                            fontFamily = SpaceGrotesk,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            letterSpacing = 1.2.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // RESOLVED MEDIA PREVIEW CARD
                    AnimatedVisibility(
                        visible = resolvedMedia != null,
                        enter = fadeIn(tween(260)) + expandVertically(tween(260)),
                        exit = fadeOut(tween(150)) + shrinkVertically(tween(150)),
                    ) {
                        resolvedMedia?.let { media ->
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(BorderSubtle)
                                )
                                Text(
                                    text = "READY TO SAVE",
                                    color = EmeraldReady,
                                    fontFamily = SpaceGrotesk,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    letterSpacing = 1.6.sp,
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(PanelDark)
                                        .border(1.dp, BorderSubtle)
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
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
                                                    .border(1.dp, BorderStrong, SquircleShape),
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(72.dp)
                                                    .clip(SquircleShape)
                                                    .background(PanelSoft)
                                                    .border(1.dp, BorderStrong, SquircleShape),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = "MEDIA",
                                                    color = TextMuted,
                                                    fontFamily = SpaceGrotesk,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                )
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
                                            Spacer(Modifier.height(3.dp))
                                            Text(
                                                text = media.creator,
                                                color = TextMuted,
                                                fontFamily = SpaceGrotesk,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Spacer(Modifier.height(5.dp))
                                            val durText = media.duration
                                                ?.takeIf { it > 0 }
                                                ?.let { " • ${it / 60}:${(it % 60).toString().padStart(2, '0')}" }
                                                .orEmpty()
                                            Text(
                                                text = "${media.platform.uppercase()} • ${media.mediaType.uppercase()}$durText • ${media.qualityLabel}",
                                                color = BrandRed,
                                                fontFamily = SpaceGrotesk,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 12.sp,
                                                lineHeight = 14.sp,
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
                                            Text(
                                                text = if (downloading) "SAVING ${downloadProgress.toInt()}%" else "SAVE",
                                                color = Color.White,
                                                fontFamily = SpaceGrotesk,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                letterSpacing = 1.4.sp,
                                            )
                                        }

                                        if (downloading) {
                                            SlimProgressBar(progress = downloadProgress / 100f)
                                            if (downloadEtaSec > 0L) {
                                                Text(
                                                    text = "ETA ${downloadEtaSec / 60}:${(downloadEtaSec % 60).toString().padStart(2, '0')}",
                                                    color = TextMuted,
                                                    fontFamily = SpaceGrotesk,
                                                    fontSize = 12.sp,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                            }
                                            Text(
                                                text = "CANCEL",
                                                color = TextMuted,
                                                fontFamily = SpaceGrotesk,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                letterSpacing = 1.sp,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { onCancelDownload() }
                                                    .padding(vertical = 4.dp),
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
            .paperDarkTexture(PanelDark)
            .padding(horizontal = 14.dp, vertical = 20.dp),
    ) {
        RigCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ON-DEVICE DOWNLOAD HISTORY",
                            color = TextMuted,
                            fontFamily = SpaceGrotesk,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            letterSpacing = 1.1.sp,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Stored locally by this app • Never synced",
                            color = TextDim,
                            fontFamily = SpaceGrotesk,
                            fontSize = 12.sp,
                        )
                    }
                    if (history.isNotEmpty()) {
                        RigButton(
                            onClick = onClearHistory,
                            variant = RigButtonVariant.OUTLINE,
                            height = 34.dp,
                        ) {
                            Text(
                                text = "CLEAR",
                                color = Color.White,
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = 0.8.sp,
                            )
                        }
                    }
                }

                if (history.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PanelDark)
                            .border(1.dp, BorderSubtle)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "No downloads yet.",
                            color = TextSecondary,
                            fontFamily = SpaceGrotesk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                        )
                        Text(
                            text = "Resolved media you save appears here and stays strictly on your phone.",
                            color = TextDim,
                            fontFamily = SpaceGrotesk,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(4.dp))
                        RigButton(
                            onClick = onGoToDownloader,
                            variant = RigButtonVariant.RED,
                            height = 40.dp,
                        ) {
                            Text(
                                text = "OPEN DOWNLOADER",
                                color = Color.White,
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = 1.sp,
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        history.take(visibleCount).forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(PanelDark)
                                    .border(1.dp, BorderSubtle)
                                    .clickable { onItemClick(item) }
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(PanelSoft)
                                        .border(1.dp, BorderSubtle),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    PlatformVectorIcon(platform = item.platform, size = 18.dp)
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        color = Color.White,
                                        fontFamily = SpaceGrotesk,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    val sourceLabel = item.creator.ifBlank { item.platform.uppercase() }
                                    Text(
                                        text = "$sourceLabel • ${item.mediaType.uppercase()} • ${fmt.format(Date(item.timestamp))}",
                                        color = TextDim,
                                        fontFamily = SpaceGrotesk,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                Text(
                                    text = "SAVED",
                                    color = EmeraldReady,
                                    fontFamily = SpaceGrotesk,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    letterSpacing = 0.8.sp,
                                )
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
                                Text(
                                    text = "LOAD MORE (${history.size - visibleCount})",
                                    color = Color.White,
                                    fontFamily = SpaceGrotesk,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    letterSpacing = 1.sp,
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
    onToggleAutoUpdate: (Boolean) -> Unit,
    canUpdate: Boolean,
    onCheckUpdates: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().paperDarkTexture(PanelDark).padding(horizontal = 14.dp, vertical = 20.dp),
    ) {
        RigCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = buildAnnotatedString {
                        append("Your space. ")
                        withStyle(SpanStyle(color = BrandRed, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)) { append("Your media.") }
                    },
                    color = Color.White, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold,
                    fontSize = 26.sp, lineHeight = 32.sp,
                )
                Text("Simple, private by design.", color = TextMuted, fontFamily = SpaceGrotesk, fontSize = 15.sp)
                PRIVACY_CARDS.forEach { (title, copy) ->
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(ChamferCardShape).background(PanelDark)
                            .border(1.dp, BorderSubtle, ChamferCardShape).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(title, color = Color.White, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(copy, color = TextMuted, fontFamily = SpaceGrotesk, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                }
                Column(
                    modifier = Modifier.fillMaxWidth().clip(ChamferCardShape).background(PanelDark)
                        .border(1.dp, BorderSubtle, ChamferCardShape).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Updates", color = Color.White, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Savewave v$APP_VERSION  /  yt-dlp ${engineState.version}", color = TextMuted, fontFamily = SpaceGrotesk, fontSize = 14.sp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleAutoUpdate(!autoUpdateEnabled) }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Automatic updates (every 6h)",
                            color = TextSecondary,
                            fontFamily = SpaceGrotesk,
                            fontSize = 14.sp,
                        )
                        Text(
                            text = if (autoUpdateEnabled) "ON" else "OFF",
                            color = if (autoUpdateEnabled) EmeraldReady else TextMuted,
                            fontFamily = SpaceGrotesk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                    }
                    RigButton(
                        onClick = onCheckUpdates, enabled = !updatingEngine && canUpdate,
                        variant = RigButtonVariant.RED, height = 48.dp, modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            when {
                                installingAppUpdate -> "INSTALLING $appUpdateProgress%"
                                updatingEngine -> "CHECKING"
                                else -> "CHECK FOR UPDATES"
                            },
                            color = Color.White,
                            fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        )
                    }
                    val creditsContext = LocalContext.current
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.clickable {
                                runCatching {
                                    creditsContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://kuberbassi.com")))
                                }
                            },
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.foundation.Image(
                                imageVector = androidx.compose.ui.graphics.vector.ImageVector.Builder(
                                    name = "Copyright",
                                    defaultWidth = 14.dp,
                                    defaultHeight = 14.dp,
                                    viewportWidth = 256f,
                                    viewportHeight = 256f,
                                ).addPath(
                                    pathData = androidx.compose.ui.graphics.vector.PathParser().parsePathString(
                                        "M128,24A104,104,0,1,0,232,128,104.11,104.11,0,0,0,128,24Zm0,192a88,88,0,1,1,88-88A88.1,88.1,0,0,1,128,216ZM96,128a32,32,0,0,0,57.6,19.2,8,8,0,0,1,12.8,9.61,48,48,0,1,1,0-57.62,8,8,0,0,1-12.8,9.61A32,32,0,0,0,96,128Z"
                                    ).toNodes(),
                                    fill = androidx.compose.ui.graphics.SolidColor(TextMuted),
                                ).build(),
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                            Text("Kuber Bassi", color = TextSecondary, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            listOf(
                                Triple("Website", "https://savewave.kuberbassi.com/", "M128,24h0A104,104,0,1,0,232,128,104.12,104.12,0,0,0,128,24Zm88,104a87.61,87.61,0,0,1-3.33,24H174.16a157.44,157.44,0,0,0,0-48h38.51A87.61,87.61,0,0,1,216,128ZM102,168H154a115.11,115.11,0,0,1-26,45A115.27,115.27,0,0,1,102,168Zm-3.9-16a140.84,140.84,0,0,1,0-48h59.88a140.84,140.84,0,0,1,0,48ZM40,128a87.61,87.61,0,0,1,3.33-24H81.84a157.44,157.44,0,0,0,0,48H43.33A87.61,87.61,0,0,1,40,128ZM154,88H102a115.11,115.11,0,0,1,26-45A115.27,115.27,0,0,1,154,88Zm52.33,0H170.71a135.28,135.28,0,0,0-22.3-45.6A88.29,88.29,0,0,1,206.37,88ZM107.59,42.4A135.28,135.28,0,0,0,85.29,88H49.63A88.29,88.29,0,0,1,107.59,42.4ZM49.63,168H85.29a135.28,135.28,0,0,0,22.3,45.6A88.29,88.29,0,0,1,49.63,168Zm98.78,45.6a135.28,135.28,0,0,0,22.3-45.6h35.66A88.29,88.29,0,0,1,148.41,213.6Z"),
                                Triple("GitHub", "https://github.com/kuberbassi/savewave", "M208.31,75.68A59.78,59.78,0,0,0,202.93,28,8,8,0,0,0,196,24a59.75,59.75,0,0,0-48,24H124A59.75,59.75,0,0,0,76,24a8,8,0,0,0-6.93,4,59.78,59.78,0,0,0-5.38,47.68A58.14,58.14,0,0,0,56,104v8a56.06,56.06,0,0,0,48.44,55.47A39.8,39.8,0,0,0,96,192v8H72a24,24,0,0,1-24-24A40,40,0,0,0,8,136a8,8,0,0,0,0,16,24,24,0,0,1,24,24,40,40,0,0,0,40,40H96v16a8,8,0,0,0,16,0V192a24,24,0,0,1,48,0v40a8,8,0,0,0,16,0V192a39.8,39.8,0,0,0-8.44-24.53A56.06,56.06,0,0,0,216,112v-8A58.14,58.14,0,0,0,208.31,75.68ZM200,112a40,40,0,0,1-40,40H112a40,40,0,0,1-40-40v-8a41.74,41.74,0,0,1,6.9-22.48A8,8,0,0,0,80,73.83a43.81,43.81,0,0,1,.79-33.58,43.88,43.88,0,0,1,32.32,20.06A8,8,0,0,0,119.82,64h32.35a8,8,0,0,0,6.74-3.69,43.87,43.87,0,0,1,32.32-20.06A43.81,43.81,0,0,1,192,73.83a8.09,8.09,0,0,0,1,7.65A41.72,41.72,0,0,1,200,104Z"),
                                Triple("Email", "mailto:me@kuberbassi.com", "M224,48H32a8,8,0,0,0-8,8V192a16,16,0,0,0,16,16H216a16,16,0,0,0,16-16V56A8,8,0,0,0,224,48ZM203.43,64,128,133.15,52.57,64ZM216,192H40V74.19l82.59,75.71a8,8,0,0,0,10.82,0L216,74.19V192Z"),
                            ).forEach { (desc, url, pathData) ->
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.05f))
                                        .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                                        .clickable {
                                            runCatching {
                                                creditsContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    androidx.compose.foundation.Image(
                                        imageVector = androidx.compose.ui.graphics.vector.ImageVector.Builder(
                                            name = desc,
                                            defaultWidth = 17.dp,
                                            defaultHeight = 17.dp,
                                            viewportWidth = 256f,
                                            viewportHeight = 256f,
                                        ).addPath(
                                            pathData = androidx.compose.ui.graphics.vector.PathParser().parsePathString(pathData).toNodes(),
                                            fill = androidx.compose.ui.graphics.SolidColor(Color.White),
                                        ).build(),
                                        contentDescription = desc,
                                        modifier = Modifier.size(17.dp),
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

@Composable
private fun SavewaveWordmark(onOpenWebsite: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().height(65.dp).clipToBounds()
            .clickable(onClickLabel = "Open Savewave website", onClick = onOpenWebsite),
        contentAlignment = Alignment.TopCenter,
    ) {
        Text("SAVEWAVE", color = Color.White.copy(alpha = 0.10f), fontFamily = SpaceGrotesk,
            fontWeight = FontWeight.Bold, fontSize = 68.sp, lineHeight = 76.sp,
            maxLines = 1, softWrap = false)
    }
}

private fun sourceStatusBadge(detection: SourceDetection?): String {
    if (detection == null) return "PASTE MEDIA LINK"
    if (detection.unavailable) {
        val label = when (detection.source) {
            "instagram" -> "INSTAGRAM POST"
            "facebook" -> "FACEBOOK"
            "twitter" -> "X / TWITTER"
            else -> detection.source.uppercase()
        }
        return "$label UNAVAILABLE"
    }
    return when (detection.source) {
        "spotify" -> "SPOTIFY MATCH"
        "soundcloud" -> "SOUNDCLOUD"
        "youtube" -> "YOUTUBE"
        "instagram" -> "INSTAGRAM REEL"
        "threads" -> "THREADS"
        "direct" -> "DIRECT MEDIA"
        else -> detection.source.uppercase()
    }
}
