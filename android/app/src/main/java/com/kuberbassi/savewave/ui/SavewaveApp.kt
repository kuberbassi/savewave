package com.kuberbassi.savewave.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import com.kuberbassi.savewave.ui.components.BrutalistModal
import com.kuberbassi.savewave.ui.components.PlatformVectorIcon
import com.kuberbassi.savewave.ui.components.PulsingDot
import com.kuberbassi.savewave.ui.components.RigButton
import com.kuberbassi.savewave.ui.components.RigButtonVariant
import com.kuberbassi.savewave.ui.components.RigCard
import com.kuberbassi.savewave.ui.components.RigMarqueeBar
import com.kuberbassi.savewave.ui.components.RigSpinner
import com.kuberbassi.savewave.ui.components.SlimProgressBar
import com.kuberbassi.savewave.ui.components.paperDarkTexture
import com.kuberbassi.savewave.ui.theme.BorderOnRed
import com.kuberbassi.savewave.ui.theme.BorderRed
import com.kuberbassi.savewave.ui.theme.BorderStrong
import com.kuberbassi.savewave.ui.theme.BorderSubtle
import com.kuberbassi.savewave.ui.theme.BrandRed
import com.kuberbassi.savewave.ui.theme.ChamferCardShape
import com.kuberbassi.savewave.ui.theme.EmeraldReady
import com.kuberbassi.savewave.ui.theme.FooterDark
import com.kuberbassi.savewave.ui.theme.InkBlack
import com.kuberbassi.savewave.ui.theme.JetBrainsMono
import com.kuberbassi.savewave.ui.theme.PanelDark
import com.kuberbassi.savewave.ui.theme.PanelSoft
import com.kuberbassi.savewave.ui.theme.SpaceGrotesk
import com.kuberbassi.savewave.ui.theme.SquircleShape
import com.kuberbassi.savewave.ui.theme.TextDim
import com.kuberbassi.savewave.ui.theme.TextMuted
import com.kuberbassi.savewave.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private const val APP_VERSION = "2.0.1"
private const val HISTORY_PAGE_SIZE = 8

private enum class AppTab(val label: String) {
    DOWNLOADER("DOWNLOADER"),
    HISTORY("HISTORY"),
    PRIVACY("PRIVACY"),
}

private data class SupportedPlatformSpec(
    val key: String,
    val label: String,
    val capability: String,
)

private val SUPPORTED_PLATFORMS = listOf(
    SupportedPlatformSpec("youtube", "YouTube", "VIDEO + AUDIO"),
    SupportedPlatformSpec("instagram", "Instagram Reels", "PUBLIC REELS"),
    SupportedPlatformSpec("soundcloud", "SoundCloud", "AUDIO"),
    SupportedPlatformSpec("spotify", "Spotify", "SMART MATCH"),
    SupportedPlatformSpec("direct", "Direct Media", "MEDIA FILES"),
)

private val TICKER_ITEMS = listOf(
    "BEST AVAILABLE QUALITY",
    "LOCAL PROCESSING",
    "ZERO DATABASE",
    "NO MEDIA STORAGE",
    "ON-DEVICE HISTORY",
    "AUTOMATIC SOURCE DETECTION",
    "DIRECT DOWNLOADS",
)

private val PRIVACY_CARDS = listOf(
    "No Database" to "No accounts or persistent server-side download history.",
    "Local Processing" to "Source detection, Spotify Matcher v2, URL safety, and extraction run natively on your device.",
    "No Media Upload" to "Media is never uploaded to Savewave servers for processing or proxying.",
    "On-Device History" to "Bounded download history stays inside this app and can be cleared anytime.",
    "Scoped MediaStore" to "Completed downloads publish directly to Downloads/Savewave without broad storage permissions.",
    "On-Device Instagram Auth" to "If Instagram asks for login on a Reel, cookies stay strictly in private app storage.",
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
    var pendingRetryAfterAuth by remember { mutableStateOf(false) }

    fun openExternal(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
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
        val release = withContext(Dispatchers.IO) {
            runCatching { SavewaveRustBridge.fetchReleaseInfo() }.getOrNull()
        }
        if (release != null && release.updateAvailable) {
            notice = NoticeModal(
                title = "UPDATE ${release.version} AVAILABLE",
                message = "${release.summary} Install over this app to preserve your downloads and history.",
                primaryLabel = "GET ANDROID UPDATE",
                onPrimary = {
                    openExternal(release.downloadUrl)
                    notice = null
                },
                secondaryLabel = "RELEASE NOTES",
                onSecondary = {
                    openExternal(release.releaseUrl)
                    notice = null
                },
            )
        }
    }

    fun triggerResolve() {
        val target = urlInput.trim()
        if (target.isEmpty() || resolving) return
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
                        "$idx. ${o.title} — ${o.creator}$dur"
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
        if (downloading) return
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
                .background(BrandRed)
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
                    color = InkBlack,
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
                    text = "v$APP_VERSION · RUST CORE",
                    color = InkBlack,
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    letterSpacing = 1.sp,
                )
            }
        }

        // Hairline divider matching `border-b border-black/20`
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(BorderOnRed)
        )

        // 2. SIGNATURE MOBILE TABS (.mobile-tabs in public/style.css)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(BrandRed),
        ) {
            AppTab.entries.forEach { tab ->
                val selected = activeTab == tab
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
                        color = if (selected) InkBlack else InkBlack.copy(alpha = 0.62f),
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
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
                            .background(if (selected) InkBlack else Color.Black.copy(alpha = 0.22f))
                    )
                }
            }
        }

        // 3. TAB CONTENT + FOOTER
        AnimatedContent(
            targetState = activeTab,
            modifier = Modifier.weight(1f),
            transitionSpec = {
                fadeIn(animationSpec = tween(200)) togetherWith fadeOut(animationSpec = tween(140))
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
                        onUpdateYtDlp = {
                            scope.launch {
                                val result = runCatching { engine.updateEngineBinary() }.getOrDefault("FAILED")
                                notice = NoticeModal("ENGINE UPDATE", "yt-dlp update status: $result")
                            }
                        },
                        onCheckAppUpdate = {
                            scope.launch {
                                val rel = withContext(Dispatchers.IO) {
                                    runCatching { SavewaveRustBridge.fetchReleaseInfo() }.getOrNull()
                                }
                                if (rel != null && rel.updateAvailable) {
                                    notice = NoticeModal(
                                        title = "UPDATE ${rel.version} AVAILABLE",
                                        message = rel.summary,
                                        primaryLabel = "GET ANDROID UPDATE",
                                        onPrimary = {
                                            openExternal(rel.downloadUrl)
                                            notice = null
                                        },
                                        secondaryLabel = "RELEASE NOTES",
                                        onSecondary = {
                                            openExternal(rel.releaseUrl)
                                            notice = null
                                        },
                                    )
                                } else {
                                    notice = NoticeModal(
                                        title = "UP TO DATE",
                                        message = "Savewave v$APP_VERSION is already on the latest version.",
                                    )
                                }
                            }
                        },
                    )
                }

                SavewaveFooter(
                    onSelectTab = { nextTab ->
                        activeTab = nextTab
                        if (nextTab == AppTab.HISTORY) {
                            visibleHistoryCount = HISTORY_PAGE_SIZE
                        }
                    },
                    onOpenExternal = ::openExternal,
                )
                }
            }
        }
    }
}

@Composable
private fun DownloaderPage(
    engineState: EngineInitState,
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
        // RED HERO SECTION (matching landing.jsx & app.jsx)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(BrandRed)
                .padding(horizontal = 16.dp, vertical = 18.dp),
        ) {
            Row(
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.11f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(InkBlack)
                )
                Text(
                    text = "RUST CORE · NATIVE KOTLIN",
                    color = InkBlack,
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 1.2.sp,
                )
            }

            Spacer(Modifier.height(12.dp))

            Text(
                text = "Paste. Resolve. Save.",
                color = InkBlack,
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                lineHeight = 36.sp,
                letterSpacing = (-0.8).sp,
            )
            Text(
                text = "No accounts. No storage.",
                color = InkBlack.copy(alpha = 0.80f),
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
                lineHeight = 33.sp,
                letterSpacing = (-0.6).sp,
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "Paste or share any public media link. Savewave resolves it locally and saves the best available quality.",
                color = InkBlack.copy(alpha = 0.88f),
                fontFamily = SpaceGrotesk,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )

            Spacer(Modifier.height(16.dp))

            // SUPPORTED SOURCES PANEL (chamfered dark card on red canvas, horizontal snap cards on mobile)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ChamferCardShape)
                    .paperDarkTexture(PanelDark)
                    .border(1.dp, BorderStrong, ChamferCardShape)
                    .padding(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .background(BrandRed.copy(alpha = 0.12f))
                            .border(1.dp, BorderRed)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "SUPPORTED SOURCES",
                            color = BrandRed,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            letterSpacing = 1.2.sp,
                        )
                    }
                    Text(
                        text = "AUTO DETECT · LOCAL",
                        color = EmeraldReady,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        letterSpacing = 0.8.sp,
                    )
                }

                Spacer(Modifier.height(12.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 4.dp),
                ) {
                    items(SUPPORTED_PLATFORMS, key = { it.key }) { spec ->
                        Column(
                            modifier = Modifier
                                .width(114.dp)
                                .height(86.dp)
                                .background(PanelSoft)
                                .border(1.dp, BorderSubtle)
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            PlatformVectorIcon(platform = spec.key, size = 22.dp)
                            Spacer(Modifier.height(7.dp))
                            Text(
                                text = spec.label,
                                color = Color.White,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = spec.capability,
                                color = BrandRed,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Medium,
                                fontSize = 7.5.sp,
                                letterSpacing = 0.8.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // INFINITE MARQUEE BAR
        RigMarqueeBar(items = TICKER_ITEMS)

        // DARK OBSIDIAN TOOL WORKSPACE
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "UNIVERSAL MEDIA RESOLVER",
                            color = TextMuted,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            letterSpacing = 1.2.sp,
                        )
                        Text(
                            text = sourceStatusBadge(detection),
                            color = BrandRed,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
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
                                text = "LOCAL RUST ENGINE",
                                color = TextSecondary,
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                                letterSpacing = 0.8.sp,
                            )
                            Text(
                                text = when {
                                    engineState.ready -> "CONNECTED • yt-dlp ${engineState.version}"
                                    engineState.initializing -> "CHECKING"
                                    else -> "UNAVAILABLE"
                                },
                                color = when {
                                    engineState.ready -> EmeraldReady
                                    engineState.initializing -> TextMuted
                                    else -> BrandRed
                                },
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                letterSpacing = 0.6.sp,
                            )
                        }
                        if (!engineState.ready && !engineState.initializing && !engineState.error.isNullOrBlank()) {
                            Text(
                                text = engineState.error,
                                color = TextMuted,
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                            )
                        }
                    }

                    // Brutalist URL Input Field (.media-url-input)
                    var inputFocused by remember { mutableStateOf(false) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PanelDark)
                            .border(1.dp, if (inputFocused) BrandRed else BorderStrong)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BasicTextField(
                            value = urlInput,
                            onValueChange = onUrlChange,
                            singleLine = true,
                            cursorBrush = SolidColor(BrandRed),
                            textStyle = TextStyle(
                                color = Color.White,
                                fontFamily = JetBrainsMono,
                                fontSize = 13.sp,
                            ),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go,
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = { onResolveClick() },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { inputFocused = it.isFocused },
                            decorationBox = { innerTextField ->
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    if (urlInput.isEmpty()) {
                                        Text(
                                            text = "Paste a supported media link",
                                            color = TextDim,
                                            fontFamily = JetBrainsMono,
                                            fontSize = 13.sp,
                                        )
                                    }
                                    innerTextField()
                                }
                            },
                        )

                        // Inline detection badge + Paste/Clear chips
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (detection != null) {
                                Row(
                                    modifier = Modifier
                                        .background(BrandRed.copy(alpha = 0.16f))
                                        .border(1.dp, BorderRed)
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    PlatformVectorIcon(platform = detection.source, size = 13.dp)
                                    Text(
                                        text = sourceStatusBadge(detection),
                                        color = BrandRed,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        letterSpacing = 0.7.sp,
                                    )
                                }
                            } else {
                                Text(
                                    text = "READY FOR LINK",
                                    color = TextDim,
                                    fontFamily = JetBrainsMono,
                                    fontSize = 9.5.sp,
                                    letterSpacing = 0.8.sp,
                                )
                            }

                            if (urlInput.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .background(Color.White.copy(alpha = 0.10f))
                                        .clickable { onPasteClick() }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        text = "PASTE",
                                        color = TextSecondary,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        letterSpacing = 1.sp,
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .background(Color.White.copy(alpha = 0.10f))
                                        .clickable { onClearClick() }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        text = "✕ CLEAR",
                                        color = TextMuted,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        letterSpacing = 0.8.sp,
                                    )
                                }
                            }
                        }
                    }

                    // Resolve Button
                    RigButton(
                        onClick = onResolveClick,
                        variant = RigButtonVariant.RED,
                        enabled = !resolving && engineState.ready && urlInput.isNotBlank() && !isUnavailable,
                        height = 48.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (resolving) {
                            RigSpinner(size = 16.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "RESOLVING",
                                color = Color.White,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = 1.2.sp,
                            )
                        } else {
                            Text(
                                text = "RESOLVE",
                                color = Color.White,
                                fontFamily = JetBrainsMono,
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
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }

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
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.5.sp,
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
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.5.sp,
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
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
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
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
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
                                                    fontFamily = JetBrainsMono,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.sp,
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
                                                fontFamily = JetBrainsMono,
                                                fontSize = 11.sp,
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
                                                fontFamily = JetBrainsMono,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 10.sp,
                                                lineHeight = 14.sp,
                                            )
                                        }
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        RigButton(
                                            onClick = onDownloadClick,
                                            variant = RigButtonVariant.RED,
                                            enabled = !downloading,
                                            height = 46.dp,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                text = if (downloading) "SAVING ${downloadProgress.toInt()}%" else "SAVE",
                                                color = Color.White,
                                                fontFamily = JetBrainsMono,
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
                                                    fontFamily = JetBrainsMono,
                                                    fontSize = 10.sp,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                            }
                                            Text(
                                                text = "CANCEL",
                                                color = TextMuted,
                                                fontFamily = JetBrainsMono,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp,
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
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.5.sp,
                            letterSpacing = 1.1.sp,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Stored locally by this app • Never synced",
                            color = TextDim,
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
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
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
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
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                        )
                        Text(
                            text = "Resolved media you save appears here and stays strictly on your phone.",
                            color = TextDim,
                            fontFamily = JetBrainsMono,
                            fontSize = 10.5.sp,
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
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp,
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
                                        fontFamily = JetBrainsMono,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                Text(
                                    text = "SAVED",
                                    color = EmeraldReady,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.5.sp,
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
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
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
    onUpdateYtDlp: () -> Unit,
    onCheckAppUpdate: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .paperDarkTexture(PanelDark)
            .padding(horizontal = 14.dp, vertical = 20.dp),
    ) {
        RigCard {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "PRIVACY BY ARCHITECTURE",
                        color = BrandRed,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        letterSpacing = 1.4.sp,
                    )
                    Text(
                        text = "Your media never touches a server.",
                        color = Color.White,
                        fontFamily = SpaceGrotesk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp,
                        lineHeight = 26.sp,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PRIVACY_CARDS.forEach { (title, copy) ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(PanelDark)
                                .border(1.dp, BorderSubtle)
                                .padding(15.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = title,
                                color = Color.White,
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                            Text(
                                text = copy,
                                color = TextMuted,
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(BorderSubtle)
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "RUST CORE v$APP_VERSION",
                            color = Color.White,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                        )
                        Text(
                            text = "YT-DLP ${engineState.version}",
                            color = EmeraldReady,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                        )
                    }

                    RigButton(
                        onClick = onUpdateYtDlp,
                        variant = RigButtonVariant.RED,
                        height = 44.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "UPDATE LOCAL YT-DLP ENGINE",
                            color = Color.White,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                        )
                    }

                    RigButton(
                        onClick = onCheckAppUpdate,
                        variant = RigButtonVariant.OUTLINE,
                        height = 44.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "CHECK FOR APP UPDATES",
                            color = Color.White,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavewaveFooter(
    onSelectTab: (AppTab) -> Unit,
    onOpenExternal: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(FooterDark)
            .border(1.dp, BorderSubtle)
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.savewave_logo),
                contentDescription = "Savewave",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(22.dp)
                    .clip(SquircleShape),
            )
            Text(
                text = "SAVEWAVE",
                color = Color.White,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 1.4.sp,
            )
            Text(
                text = "v$APP_VERSION",
                color = TextDim,
                fontFamily = JetBrainsMono,
                fontSize = 11.sp,
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppTab.entries.forEach { tab ->
                Text(
                    text = tab.label,
                    color = TextMuted,
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelectTab(tab) }
                        .padding(vertical = 2.dp),
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "GITHUB",
                color = Color.White,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                modifier = Modifier.clickable { onOpenExternal("https://github.com/kuberbassi/savewave") },
            )
            Text(text = "•", color = TextDim, fontFamily = JetBrainsMono, fontSize = 10.sp)
            Text(
                text = "KUBERBASSI.COM",
                color = Color.White,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                modifier = Modifier.clickable { onOpenExternal("https://kuberbassi.com") },
            )
            Text(text = "•", color = TextDim, fontFamily = JetBrainsMono, fontSize = 10.sp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PulsingDot(color = EmeraldReady, size = 7.dp)
                Text(
                    text = "© 2026 SAVEWAVE",
                    color = TextMuted,
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                )
            }
        }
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
