package com.kuberbassi.savewave.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.Image
import com.kuberbassi.savewave.ui.theme.BorderOnRed
import com.kuberbassi.savewave.ui.theme.BorderStrong
import com.kuberbassi.savewave.ui.theme.BorderSubtle
import com.kuberbassi.savewave.ui.theme.BrandRed
import com.kuberbassi.savewave.ui.theme.BrandRedDark
import com.kuberbassi.savewave.ui.theme.ButtonMuted
import com.kuberbassi.savewave.ui.theme.ChamferButtonShape
import com.kuberbassi.savewave.ui.theme.ChamferCardShape
import com.kuberbassi.savewave.ui.theme.DirectSilver
import com.kuberbassi.savewave.ui.theme.FacebookBlue
import com.kuberbassi.savewave.ui.theme.InkBlack
import com.kuberbassi.savewave.ui.theme.InstagramPink
import com.kuberbassi.savewave.ui.theme.PanelDark
import com.kuberbassi.savewave.ui.theme.PanelCard
import com.kuberbassi.savewave.ui.theme.SoundCloudOrange
import com.kuberbassi.savewave.ui.theme.SpaceGrotesk
import com.kuberbassi.savewave.ui.theme.SpotifyGreen
import com.kuberbassi.savewave.ui.theme.TextSecondary
import com.kuberbassi.savewave.ui.theme.YouTubeRed
import kotlin.math.roundToInt

/**
 * Warm static noisy-gradient-inspired backdrop matching `.native-client` in public/style.css.
 * Zero animation, zero runtime blur overhead on mobile.
 */
fun Modifier.savewaveBackdrop(): Modifier = this
    .background(Color(0xFF141110))
    .drawBehind {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@drawBehind
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF171312), Color(0xFF12100F), Color(0xFF141110)),
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x36E65439), Color.Transparent),
                center = Offset(w * 0.88f, h * 0.04f),
                radius = maxOf(w, h) * 0.62f,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x20D6763E), Color.Transparent),
                center = Offset(w * 0.08f, h * 0.24f),
                radius = maxOf(w, h) * 0.48f,
            ),
        )
    }

// Official Phosphor Icons (Regular weight) — exact parity with PH_PATHS in public/app.jsx
private val PH_PATHS = mapOf(
    "download" to "M224,144v64a8,8,0,0,1-8,8H40a8,8,0,0,1-8-8V144a8,8,0,0,1,16,0v56H208V144a8,8,0,0,1,16,0Zm-101.66,5.66a8,8,0,0,0,11.32,0l40-40a8,8,0,0,0-11.32-11.32L136,124.69V32a8,8,0,0,0-16,0v92.69L93.66,98.34a8,8,0,0,0-11.32,11.32Z",
    "history" to "M136,80v43.47l36.12,21.67a8,8,0,0,1-8.24,13.72l-40-24A8,8,0,0,1,120,128V80a8,8,0,0,1,16,0Zm-8-48A95.44,95.44,0,0,0,60.08,60.15C52.81,67.51,46.35,74.59,40,82V64a8,8,0,0,0-16,0v40a8,8,0,0,0,8,8H72a8,8,0,0,0,0-16H49c7.15-8.42,14.27-16.35,22.39-24.57a80,80,0,1,1,1.66,114.75,8,8,0,1,0-11,11.64A96,96,0,1,0,128,32Z",
    "settings" to "M128,80a48,48,0,1,0,48,48A48.05,48.05,0,0,0,128,80Zm0,80a32,32,0,1,1,32-32A32,32,0,0,1,128,160Zm109.94-52.79a8,8,0,0,0-3.89-5.4l-29.83-17-.12-33.62a8,8,0,0,0-2.83-6.08,111.91,111.91,0,0,0-36.72-20.67,8,8,0,0,0-6.46.59L128,41.85,97.88,25a8,8,0,0,0-6.47-.6A112.1,112.1,0,0,0,54.73,45.15a8,8,0,0,0-2.83,6.07l-.15,33.65-29.83,17a8,8,0,0,0-3.89,5.4,106.47,106.47,0,0,0,0,41.56,8,8,0,0,0,3.89,5.4l29.83,17,.12,33.62a8,8,0,0,0,2.83,6.08,111.91,111.91,0,0,0,36.72,20.67,8,8,0,0,0,6.46-.59L128,214.15,158.12,231a7.91,7.91,0,0,0,3.9,1,8.09,8.09,0,0,0,2.57-.42,112.1,112.1,0,0,0,36.68-20.73,8,8,0,0,0,2.83-6.07l.15-33.65,29.83-17a8,8,0,0,0,3.89-5.4A106.47,106.47,0,0,0,237.94,107.21Zm-15,34.91-28.57,16.25a8,8,0,0,0-3,3c-.58,1-1.19,2.06-1.81,3.06a7.94,7.94,0,0,0-1.22,4.21l-.15,32.25a95.89,95.89,0,0,1-25.37,14.3L134,199.13a8,8,0,0,0-3.91-1h-.19c-1.21,0-2.43,0-3.64,0a8.08,8.08,0,0,0-4.1,1l-28.84,16.1A96,96,0,0,1,67.88,201l-.11-32.2a8,8,0,0,0-1.22-4.22c-.62-1-1.23-2-1.8-3.06a8.09,8.09,0,0,0-3-3.06l-28.6-16.29a90.49,90.49,0,0,1,0-28.26L61.67,97.63a8,8,0,0,0,3-3c.58-1,1.19-2.06,1.81-3.06a7.94,7.94,0,0,0,1.22-4.21l.15-32.25a95.89,95.89,0,0,1,25.37-14.3L122,56.87a8,8,0,0,0,4.1,1c1.21,0,2.43,0,3.64,0a8.08,8.08,0,0,0,4.1-1l28.84-16.1A96,96,0,0,1,188.12,55l.11,32.2a8,8,0,0,0,1.22,4.22c.62,1,1.23,2,1.8,3.06a8.09,8.09,0,0,0,3,3.06l28.6,16.29A90.49,90.49,0,0,1,222.9,142.12Z",
    "paste" to "M168,152a8,8,0,0,1-8,8H96a8,8,0,0,1,0-16h64A8,8,0,0,1,168,152Zm-8-40H96a8,8,0,0,0,0,16h64a8,8,0,0,0,0-16Zm56-64V216a16,16,0,0,1-16,16H56a16,16,0,0,1-16-16V48A16,16,0,0,1,56,32H92.26a47.92,47.92,0,0,1,71.48,0H200A16,16,0,0,1,216,48ZM96,64h64a32,32,0,0,0-64,0ZM200,48H173.25A47.93,47.93,0,0,1,176,64v8a8,8,0,0,1-8,8H88a8,8,0,0,1-8-8V64a47.93,47.93,0,0,1,2.75-16H56V216H200Z",
    "x" to "M205.66,194.34a8,8,0,0,1-11.32,11.32L128,139.31,61.66,205.66a8,8,0,0,1-11.32-11.32L116.69,128,50.34,61.66A8,8,0,0,1,61.66,50.34L128,116.69l66.34-66.35a8,8,0,0,1,11.32,11.32L139.31,128Z",
    "trash" to "M216,48H176V40a24,24,0,0,0-24-24H104A24,24,0,0,0,80,40v8H40a8,8,0,0,0,0,16h8V208a16,16,0,0,0,16,16H192a16,16,0,0,0,16-16V64h8a8,8,0,0,0,0-16ZM96,40a8,8,0,0,1,8-8h48a8,8,0,0,1,8,8v8H96Zm96,168H64V64H192ZM112,104v64a8,8,0,0,1-16,0V104a8,8,0,0,1,16,0Zm48,0v64a8,8,0,0,1-16,0V104a8,8,0,0,1,16,0Z",
    "video" to "M251.77,73a8,8,0,0,0-8.21.39L208,97.05V72a16,16,0,0,0-16-16H32A16,16,0,0,0,16,72V184a16,16,0,0,0,16,16H192a16,16,0,0,0,16-16V159l35.56,23.71A8,8,0,0,0,248,184a8,8,0,0,0,8-8V80A8,8,0,0,0,251.77,73ZM192,184H32V72H192V184Zm48-22.95-32-21.33V116.28L240,95Z",
    "audio" to "M210.3,56.34l-80-24A8,8,0,0,0,120,40V148.26A48,48,0,1,0,136,184V98.75l69.7,20.91A8,8,0,0,0,216,112V64A8,8,0,0,0,210.3,56.34ZM88,216a32,32,0,1,1,32-32A32,32,0,0,1,88,216ZM200,101.25l-64-19.2V50.75L200,70Z",
    "file" to "M213.66,82.34l-56-56A8,8,0,0,0,152,24H56A16,16,0,0,0,40,40V216a16,16,0,0,0,16,16H200a16,16,0,0,0,16-16V88A8,8,0,0,0,213.66,82.34ZM160,51.31,188.69,80H160ZM200,216H56V40h88V88a8,8,0,0,0,8,8h48V216Zm-42.34-61.66a8,8,0,0,1,0,11.32l-24,24a8,8,0,0,1-11.32,0l-24-24a8,8,0,0,1,11.32-11.32L120,164.69V120a8,8,0,0,1,16,0v44.69l10.34-10.35A8,8,0,0,1,157.66,154.34Z",
    "checkCircle" to "M173.66,98.34a8,8,0,0,1,0,11.32l-56,56a8,8,0,0,1-11.32,0l-24-24a8,8,0,0,1,11.32-11.32L112,148.69l50.34-50.35A8,8,0,0,1,173.66,98.34ZM232,128A104,104,0,1,1,128,24,104.11,104.11,0,0,1,232,128Zm-16,0a88,88,0,1,0-88,88A88.1,88.1,0,0,0,216,128Z",
    "warning" to "M128,24A104,104,0,1,0,232,128,104.11,104.11,0,0,0,128,24Zm0,192a88,88,0,1,1,88-88A88.1,88.1,0,0,1,128,216Zm-8-80V80a8,8,0,0,1,16,0v56a8,8,0,0,1-16,0Zm20,36a12,12,0,1,1-12-12A12,12,0,0,1,140,172Z",
    "info" to "M128,24A104,104,0,1,0,232,128,104.11,104.11,0,0,0,128,24Zm0,192a88,88,0,1,1,88-88A88.1,88.1,0,0,1,128,216Zm16-40a8,8,0,0,1-8,8,16,16,0,0,1-16-16V128a8,8,0,0,1,0-16,16,16,0,0,1,16,16v40A8,8,0,0,1,144,176ZM112,84a12,12,0,1,1,12,12A12,12,0,0,1,112,84Z",
    "link" to "M240,88.23a54.43,54.43,0,0,1-16,37L189.25,160a54.27,54.27,0,0,1-38.63,16h-.05A54.63,54.63,0,0,1,96,119.84a8,8,0,0,1,16,.45A38.62,38.62,0,0,0,150.58,160h0a38.39,38.39,0,0,0,27.31-11.31l34.75-34.75a38.63,38.63,0,0,0-54.63-54.63l-11,11A8,8,0,0,1,135.7,59l11-11A54.65,54.65,0,0,1,224,48,54.86,54.86,0,0,1,240,88.23ZM109,185.66l-11,11A38.41,38.41,0,0,1,70.6,208h0a38.63,38.63,0,0,1-27.29-65.94L78,107.31A38.63,38.63,0,0,1,144,135.71a8,8,0,0,0,16,.45A54.86,54.86,0,0,0,144,96a54.65,54.65,0,0,0-77.27,0L32,130.75A54.62,54.62,0,0,0,70.56,224h0a54.28,54.28,0,0,0,38.64-16l11-11A8,8,0,0,0,109,185.66Z",
    "shield" to "M208,40H48A16,16,0,0,0,32,56v56c0,52.72,25.52,84.67,46.93,102.19,23.06,18.86,46,25.26,47,25.53a8,8,0,0,0,4.2,0c1-.27,23.91-6.67,47-25.53C198.48,196.67,224,164.72,224,112V56A16,16,0,0,0,208,40Zm0,72c0,37.07-13.66,67.16-40.6,89.42A129.3,129.3,0,0,1,128,223.62a128.25,128.25,0,0,1-38.92-21.81C61.82,179.51,48,149.3,48,112l0-56,160,0ZM82.34,141.66a8,8,0,0,1,11.32-11.32L112,148.69l50.34-50.35a8,8,0,0,1,11.32,11.32l-56,56a8,8,0,0,1-11.32,0Z",
    "device" to "M176,16H80A24,24,0,0,0,56,40V216a24,24,0,0,0,24,24h96a24,24,0,0,0,24-24V40A24,24,0,0,0,176,16ZM72,64H184V192H72Zm8-32h96a8,8,0,0,1,8,8v8H72V40A8,8,0,0,1,80,32Zm96,192H80a8,8,0,0,1-8-8v-8H184v8A8,8,0,0,1,176,224Z",
    "noAccount" to "M168,56a8,8,0,0,1,8-8h48a8,8,0,0,1,0,16H176A8,8,0,0,1,168,56Zm58.08,37.33a103.93,103.93,0,1,1-80.76-67.89,8,8,0,0,1-2.64,15.78A88.07,88.07,0,0,0,40,128a87.62,87.62,0,0,0,22.24,58.41A79.66,79.66,0,0,1,98.3,157.66a48,48,0,1,1,59.4,0,79.66,79.66,0,0,1,36.06,28.75A88,88,0,0,0,211,98.67a8,8,0,0,1,15.09-5.34ZM128,152a32,32,0,1,0-32-32A32,32,0,0,0,128,152Zm0,64a87.57,87.57,0,0,0,53.92-18.5,64,64,0,0,0-107.84,0A87.57,87.57,0,0,0,128,216Z",
    "globe" to "M128,24h0A104,104,0,1,0,232,128,104.12,104.12,0,0,0,128,24Zm88,104a87.61,87.61,0,0,1-3.33,24H174.16a157.44,157.44,0,0,0,0-48h38.51A87.61,87.61,0,0,1,216,128ZM102,168H154a115.11,115.11,0,0,1-26,45A115.27,115.27,0,0,1,102,168Zm-3.9-16a140.84,140.84,0,0,1,0-48h59.88a140.84,140.84,0,0,1,0,48ZM40,128a87.61,87.61,0,0,1,3.33-24H81.84a157.44,157.44,0,0,0,0,48H43.33A87.61,87.61,0,0,1,40,128ZM154,88H102a115.11,115.11,0,0,1,26-45A115.27,115.27,0,0,1,154,88Zm52.33,0H170.71a135.28,135.28,0,0,0-22.3-45.6A88.29,88.29,0,0,1,206.37,88ZM107.59,42.4A135.28,135.28,0,0,0,85.29,88H49.63A88.29,88.29,0,0,1,107.59,42.4ZM49.63,168H85.29a135.28,135.28,0,0,0,22.3,45.6A88.29,88.29,0,0,1,49.63,168Zm98.78,45.6a135.28,135.28,0,0,0,22.3-45.6h35.66A88.29,88.29,0,0,1,148.41,213.6Z",
    "refresh" to "M224,48V96a8,8,0,0,1-8,8H168a8,8,0,0,1,0-16h28.69L182.06,73.37a79.56,79.56,0,0,0-56.13-23.43h-.45A79.52,79.52,0,0,0,69.59,72.71,8,8,0,0,1,58.41,61.27a96,96,0,0,1,135,.79L208,76.69V48a8,8,0,0,1,16,0ZM186.41,183.29a80,80,0,0,1-112.47-.66L59.31,168H88a8,8,0,0,0,0-16H40a8,8,0,0,0-8,8v48a8,8,0,0,0,16,0V179.31l14.63,14.63A95.43,95.43,0,0,0,130,222.06h.53a95.36,95.36,0,0,0,67.07-27.33,8,8,0,0,0-11.18-11.44Z",
    "wifi" to "M140,204a12,12,0,1,1-12-12A12,12,0,0,1,140,204ZM237.08,87A172,172,0,0,0,18.92,87,8,8,0,0,0,29.08,99.37a156,156,0,0,1,197.84,0A8,8,0,0,0,237.08,87ZM205,122.77a124,124,0,0,0-153.94,0A8,8,0,0,0,61,135.31a108,108,0,0,1,134.06,0,8,8,0,0,0,11.24-1.3A8,8,0,0,0,205,122.77Zm-32.26,35.76a76.05,76.05,0,0,0-89.42,0,8,8,0,0,0,9.42,12.94,60,60,0,0,1,70.58,0,8,8,0,1,0,9.42-12.94Z",
    "copyright" to "M128,24A104,104,0,1,0,232,128,104.11,104.11,0,0,0,128,24Zm0,192a88,88,0,1,1,88-88A88.1,88.1,0,0,1,128,216ZM96,128a32,32,0,0,0,57.6,19.2,8,8,0,0,1,12.8,9.61,48,48,0,1,1,0-57.62,8,8,0,0,1-12.8,9.61A32,32,0,0,0,96,128Z",
    "github" to "M208.31,75.68A59.78,59.78,0,0,0,202.93,28,8,8,0,0,0,196,24a59.75,59.75,0,0,0-48,24H124A59.75,59.75,0,0,0,76,24a8,8,0,0,0-6.93,4,59.78,59.78,0,0,0-5.38,47.68A58.14,58.14,0,0,0,56,104v8a56.06,56.06,0,0,0,48.44,55.47A39.8,39.8,0,0,0,96,192v8H72a24,24,0,0,1-24-24A40,40,0,0,0,8,136a8,8,0,0,0,0,16,24,24,0,0,1,24,24,40,40,0,0,0,40,40H96v16a8,8,0,0,0,16,0V192a24,24,0,0,1,48,0v40a8,8,0,0,0,16,0V192a39.8,39.8,0,0,0-8.44-24.53A56.06,56.06,0,0,0,216,112v-8A58.14,58.14,0,0,0,208.31,75.68ZM200,112a40,40,0,0,1-40,40H112a40,40,0,0,1-40-40v-8a41.74,41.74,0,0,1,6.9-22.48A8,8,0,0,0,80,73.83a43.81,43.81,0,0,1,.79-33.58,43.88,43.88,0,0,1,32.32,20.06A8,8,0,0,0,119.82,64h32.35a8,8,0,0,0,6.74-3.69,43.87,43.87,0,0,1,32.32-20.06A43.81,43.81,0,0,1,192,73.83a8.09,8.09,0,0,0,1,7.65A41.72,41.72,0,0,1,200,104Z",
    "mail" to "M224,48H32a8,8,0,0,0-8,8V192a16,16,0,0,0,16,16H216a16,16,0,0,0,16-16V56A8,8,0,0,0,224,48ZM203.43,64,128,133.15,52.57,64ZM216,192H40V74.19l82.59,75.71a8,8,0,0,0,10.82,0L216,74.19V192Z",
    "search" to "M229.66,218.34l-50.07-50.06a88.11,88.11,0,1,0-11.31,11.31l50.06,50.07a8,8,0,0,0,11.32-11.32ZM40,112a72,72,0,1,1,72,72A72.08,72.08,0,0,1,40,112Z",
    "broadcast" to "M128,88a40,40,0,1,0,40,40A40,40,0,0,0,128,88Zm0,64a24,24,0,1,1,24-24A24,24,0,0,1,128,152Zm73.71,7.14a80,80,0,0,1-14.08,22.2,8,8,0,0,1-11.92-10.67,63.95,63.95,0,0,0,0-85.33,8,8,0,1,1,11.92-10.67,80.08,80.08,0,0,1,14.08,84.47ZM69,103.09a64,64,0,0,0,11.26,67.58,8,8,0,0,1-11.92,10.67,79.93,79.93,0,0,1,0-106.67A8,8,0,1,1,80.29,85.34,63.77,63.77,0,0,0,69,103.09ZM248,128a119.58,119.58,0,0,1-34.29,84,8,8,0,1,1-11.42-11.2,103.9,103.9,0,0,0,0-145.56A8,8,0,1,1,213.71,44,119.58,119.58,0,0,1,248,128ZM53.71,200.78A8,8,0,1,1,42.29,212a119.87,119.87,0,0,1,0-168,8,8,0,1,1,11.42,11.2,103.9,103.9,0,0,0,0,145.56Z",
    "reddit" to "M248,104a32,32,0,0,0-52.94-24.19c-16.75-8.9-36.76-14.28-57.66-15.53l5.19-31.17,17.72,2.72a24,24,0,1,0,2.87-15.74l-26-4a8,8,0,0,0-9.11,6.59L121.2,64.16c-21.84.94-42.82,6.38-60.26,15.65a32,32,0,0,0-42.59,47.74A59,59,0,0,0,16,144c0,21.93,12,42.35,33.91,57.49C70.88,216,98.61,224,128,224s57.12-8,78.09-22.51C228,186.35,240,165.93,240,144a59,59,0,0,0-2.35-16.45A32.16,32.16,0,0,0,248,104ZM184,24a8,8,0,1,1-8,8A8,8,0,0,1,184,24Zm40.13,93.78a8,8,0,0,0-3.29,10A43.58,43.58,0,0,1,224,144c0,16.53-9.59,32.27-27,44.33C178.67,201,154.17,208,128,208s-50.67-7-69-19.67C41.59,176.27,32,160.53,32,144a43.75,43.75,0,0,1,3.14-16.17,8,8,0,0,0-3.27-10A16,16,0,1,1,52.94,94.59a8,8,0,0,0,10.45,2.23l.36-.22C81.45,85.9,104.25,80,128,80h0c23.73,0,46.53,5.9,64.23,16.6l.42.25a8,8,0,0,0,10.39-2.26,16,16,0,1,1,21.07,23.19ZM88,144a16,16,0,1,1,16-16A16,16,0,0,1,88,144Zm96-16a16,16,0,1,1-16-16A16,16,0,0,1,184,128Zm-16.93,44.25a8,8,0,0,1-3.32,10.82,76.18,76.18,0,0,1-71.5,0,8,8,0,1,1,7.5-14.14,60.18,60.18,0,0,0,56.5,0A8,8,0,0,1,167.07,172.25Z",
    "arrowDown" to "M205.66,149.66l-72,72a8,8,0,0,1-11.32,0l-72-72a8,8,0,0,1,11.32-11.32L120,196.69V40a8,8,0,0,1,16,0V196.69l58.34-58.35a8,8,0,0,1,11.32,11.32Z",
    "caretDown" to "M213.66,101.66l-80,80a8,8,0,0,1-11.32,0l-80-80A8,8,0,0,1,53.66,90.34L128,164.69l74.34-74.35a8,8,0,0,1,11.32,11.32Z",
    "caretUp" to "M213.66,165.66a8,8,0,0,1-11.32,0L128,91.31,53.66,165.66a8,8,0,0,1-11.32-11.32l80-80a8,8,0,0,1,11.32,0l80,80A8,8,0,0,1,213.66,165.66Z",
)

@Composable
fun PhIcon(
    name: String,
    tint: Color = Color.White,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    contentDescription: String? = null,
) {
    val pathData = PH_PATHS[name] ?: return
    val vector = remember(name, tint) {
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 256f,
            viewportHeight = 256f,
        ).addPath(
            pathData = PathParser().parsePathString(pathData).toNodes(),
            fill = SolidColor(tint),
        ).build()
    }
    Image(
        imageVector = vector,
        contentDescription = contentDescription,
        modifier = modifier.size(size),
    )
}

/**
 * Analog micro-dot texture matching `.paper-dark-texture` from public/style.css.
 */
fun Modifier.paperDarkTexture(
    baseColor: Color = PanelDark,
    dotAlpha: Float = 0.032f,
    spacingDp: Dp = 9.dp,
): Modifier = this
    .background(baseColor)
    .drawBehind {
        val step = spacingDp.toPx()
        if (step <= 1f) return@drawBehind
        val radius = 0.75.dp.toPx()
        val dotColor = Color.White.copy(alpha = dotAlpha)
        var y = step * 0.5f
        while (y < size.height) {
            var x = step * 0.5f
            while (x < size.width) {
                drawCircle(color = dotColor, radius = radius, center = Offset(x, y))
                x += step
            }
            y += step
        }
    }

enum class RigButtonVariant {
    PRIMARY,
    RED,
    OUTLINE,
    OUTLINE_ON_RED,
    MUTED,
}

@Composable
fun RigButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: RigButtonVariant = RigButtonVariant.RED,
    enabled: Boolean = true,
    height: Dp = 48.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "rigButtonScale",
    )

    val targetBg = when (variant) {
        RigButtonVariant.PRIMARY -> InkBlack
        RigButtonVariant.RED -> if (pressed) BrandRedDark else BrandRed
        RigButtonVariant.OUTLINE -> Color.Transparent
        RigButtonVariant.OUTLINE_ON_RED -> Color.Transparent
        RigButtonVariant.MUTED -> ButtonMuted
    }
    val bg by animateColorAsState(targetBg, animationSpec = tween(160), label = "buttonColor")
    val borderColor = when (variant) {
        RigButtonVariant.PRIMARY -> BorderOnRed
        RigButtonVariant.RED -> BorderStrong
        RigButtonVariant.OUTLINE -> Color.White.copy(alpha = 0.35f)
        RigButtonVariant.OUTLINE_ON_RED -> Color.Black.copy(alpha = 0.35f)
        RigButtonVariant.MUTED -> BorderStrong
    }

    Row(
        modifier = modifier
            .scale(scale)
            .alpha(if (enabled) 1f else 0.45f)
            .height(height)
            .clip(ChamferButtonShape)
            .background(bg, ChamferButtonShape)
            .border(1.dp, borderColor, ChamferButtonShape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
fun RigCard(
    modifier: Modifier = Modifier,
    chamfered: Boolean = true,
    accentBar: Boolean = false,
    borderColor: Color = BorderSubtle,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = if (chamfered) ChamferCardShape else com.kuberbassi.savewave.ui.theme.SharpShape
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xD91B1614))
            .border(1.dp, borderColor, shape)
            .padding(18.dp),
    ) {
        if (accentBar) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(BrandRed),
                )
                Spacer(Modifier.height(16.dp))
                Box(modifier = Modifier.fillMaxWidth(), content = content)
            }
        } else {
            content()
        }
    }
}

@Composable
fun RigSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    color: Color = Color.White,
) {
    val transition = rememberInfiniteTransition(label = "rigSpinner")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = LinearEasing),
        ),
        label = "rigSpinnerAngle",
    )
    Canvas(modifier = modifier.size(size)) {
        val stroke = 2.dp.toPx()
        drawCircle(
            color = color.copy(alpha = 0.28f),
            style = Stroke(width = stroke),
        )
        drawArc(
            color = color,
            startAngle = angle,
            sweepAngle = 95f,
            useCenter = false,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

@Composable
fun SlimProgressBar(
    progress: Float?,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "slimSweep")
    val sweep by transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
        ),
        label = "slimSweepFraction",
    )
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp)
            .clipToBounds()
            .background(Color.White.copy(alpha = 0.09f))
    ) {
        if (progress != null) {
            val clamped = progress.coerceIn(0f, 1f)
            drawRect(
                color = BrandRed,
                topLeft = Offset.Zero,
                size = Size(width = size.width * clamped, height = size.height),
            )
        } else {
            val barWidth = size.width * 0.36f
            val startX = size.width * sweep
            drawRect(
                color = BrandRed,
                topLeft = Offset(startX, 0f),
                size = Size(width = barWidth, height = size.height),
            )
        }
    }
}

@Composable
fun PulsingDot(
    color: Color,
    size: Dp = 8.dp,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "pulsingDot")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulsingDotAlpha",
    )
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(color.copy(alpha = alpha))
    )
}

/**
 * Infinite seamless marquee ticker bar matching landing.jsx & app.jsx.
 */
@Composable
fun RigMarqueeBar(
    items: List<String>,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "marquee")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 24000, easing = LinearEasing),
        ),
        label = "marqueePhase",
    )
    var groupWidthPx by remember { mutableIntStateOf(1) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black)
            .border(1.dp, BorderSubtle)
            .clipToBounds()
            .padding(vertical = 10.dp),
    ) {
        Layout(
            content = {
                @Composable
                fun MarqueeGroup() {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        items.forEach { label ->
                            Text(
                                text = label,
                                color = Color.White,
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp,
                                letterSpacing = 1.6.sp,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Text(
                                text = "•",
                                color = TextSecondary,
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                        }
                    }
                }
                MarqueeGroup()
                MarqueeGroup()
            },
            modifier = Modifier.graphicsLayer {
                translationX = -(phase * groupWidthPx)
            },
        ) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, maxWidth = Int.MAX_VALUE)
            val first = measurables[0].measure(loose)
            val second = measurables[1].measure(loose)
            groupWidthPx = first.width.coerceAtLeast(1)
            val height = maxOf(first.height, second.height)
            layout(constraints.maxWidth, height) {
                first.placeRelative(0, 0)
                second.placeRelative(first.width, 0)
            }
        }
    }
}

/**
 * Crisp official platform & utility icons matching app.jsx / landing.jsx.
 */
@Composable
fun PlatformVectorIcon(
    platform: String,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tintOverride: Color? = null,
) {
    val key = platform.lowercase()
    when {
        key.contains("reddit") -> {
            PhIcon(
                name = "reddit",
                tint = tintOverride ?: Color(0xFFFF5722),
                size = size,
                modifier = modifier,
            )
            return
        }
        key.contains("stream") || key.contains("m3u8") || key.contains("mpd") -> {
            PhIcon(
                name = "broadcast",
                tint = tintOverride ?: Color(0xFF38BDF8),
                size = size,
                modifier = modifier,
            )
            return
        }
        key.contains("direct") || key.contains("file") || key.contains("drive") || key.contains("doc") || key.contains("dropbox") || key.contains("github") -> {
            PhIcon(
                name = "file",
                tint = tintOverride ?: DirectSilver,
                size = size,
                modifier = modifier,
            )
            return
        }
        key == "web" || key == "link" -> {
            PhIcon(
                name = "globe",
                tint = tintOverride ?: Color(0xFFA1A1AA),
                size = size,
                modifier = modifier,
            )
            return
        }
    }

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        when {
            key.contains("youtube") -> {
                val c = tintOverride ?: YouTubeRed
                drawRoundRect(
                    color = c,
                    topLeft = Offset(0f, h * 0.14f),
                    size = Size(w, h * 0.72f),
                    cornerRadius = CornerRadius(w * 0.22f, w * 0.22f),
                )
                val tri = Path().apply {
                    moveTo(w * 0.40f, h * 0.34f)
                    lineTo(w * 0.68f, h * 0.50f)
                    lineTo(w * 0.40f, h * 0.66f)
                    close()
                }
                drawPath(tri, color = Color.White)
            }

            key.contains("spotify") -> {
                val c = tintOverride ?: SpotifyGreen
                drawCircle(color = c, radius = w * 0.48f, center = Offset(w * 0.5f, h * 0.5f))
                val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round)
                val arc1 = Path().apply {
                    moveTo(w * 0.24f, h * 0.38f)
                    quadraticTo(w * 0.52f, h * 0.29f, w * 0.76f, h * 0.41f)
                }
                val arc2 = Path().apply {
                    moveTo(w * 0.27f, h * 0.52f)
                    quadraticTo(w * 0.51f, h * 0.44f, w * 0.72f, h * 0.55f)
                }
                val arc3 = Path().apply {
                    moveTo(w * 0.30f, h * 0.65f)
                    quadraticTo(w * 0.50f, h * 0.59f, w * 0.67f, h * 0.68f)
                }
                drawPath(arc1, color = PanelDark, style = stroke)
                drawPath(arc2, color = PanelDark, style = stroke)
                drawPath(arc3, color = PanelDark, style = stroke)
            }

            key.contains("instagram") -> {
                val c = tintOverride ?: InstagramPink
                val stroke = Stroke(width = w * 0.095f)
                drawRoundRect(
                    color = c,
                    topLeft = Offset(w * 0.10f, h * 0.10f),
                    size = Size(w * 0.80f, h * 0.80f),
                    cornerRadius = CornerRadius(w * 0.24f, w * 0.24f),
                    style = stroke,
                )
                drawCircle(
                    color = c,
                    radius = w * 0.20f,
                    center = Offset(w * 0.50f, h * 0.50f),
                    style = stroke,
                )
                drawCircle(
                    color = c,
                    radius = w * 0.06f,
                    center = Offset(w * 0.72f, h * 0.28f),
                )
            }

            key.contains("soundcloud") -> {
                val c = tintOverride ?: SoundCloudOrange
                val barWidths = w * 0.055f
                val bars = listOf(0.10f to 0.30f, 0.20f to 0.42f, 0.30f to 0.54f, 0.40f to 0.46f)
                bars.forEach { (xRatio, hRatio) ->
                    val top = h * (0.76f - hRatio)
                    drawRoundRect(
                        color = c,
                        topLeft = Offset(w * xRatio, top),
                        size = Size(barWidths, h * hRatio),
                        cornerRadius = CornerRadius(barWidths / 2f, barWidths / 2f),
                    )
                }
                drawRoundRect(
                    color = c,
                    topLeft = Offset(w * 0.50f, h * 0.44f),
                    size = Size(w * 0.44f, h * 0.32f),
                    cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
                )
                drawCircle(
                    color = c,
                    radius = w * 0.18f,
                    center = Offset(w * 0.64f, h * 0.44f),
                )
            }

            key.contains("facebook") -> {
                val c = tintOverride ?: FacebookBlue
                drawCircle(color = c, radius = w * 0.46f)
                drawRect(
                    color = Color.White,
                    topLeft = Offset(w * 0.45f, h * 0.32f),
                    size = Size(w * 0.12f, h * 0.48f),
                )
                drawRect(
                    color = Color.White,
                    topLeft = Offset(w * 0.36f, h * 0.48f),
                    size = Size(w * 0.30f, h * 0.10f),
                )
            }

            key.contains("twitter") || key == "x" -> {
                val c = tintOverride ?: Color.White
                val stroke = Stroke(width = w * 0.13f, cap = StrokeCap.Round)
                drawLine(c, Offset(w * 0.22f, h * 0.18f), Offset(w * 0.78f, h * 0.82f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(c, Offset(w * 0.78f, h * 0.18f), Offset(w * 0.22f, h * 0.82f), strokeWidth = stroke.width * 0.75f, cap = StrokeCap.Round)
            }

            key.contains("threads") -> {
                val c = tintOverride ?: Color(0xFFF4F4F5)
                val stroke = Stroke(width = w * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                drawArc(
                    color = c,
                    startAngle = 35f,
                    sweepAngle = 290f,
                    useCenter = false,
                    topLeft = Offset(w * 0.12f, h * 0.12f),
                    size = Size(w * 0.76f, h * 0.76f),
                    style = stroke,
                )
                drawCircle(
                    color = c,
                    radius = w * 0.15f,
                    center = Offset(w * 0.50f, h * 0.52f),
                    style = Stroke(width = w * 0.09f),
                )
            }

            else -> {
                val c = tintOverride ?: DirectSilver
                val stroke = Stroke(width = w * 0.085f, join = StrokeJoin.Round, cap = StrokeCap.Round)
                val doc = Path().apply {
                    moveTo(w * 0.56f, h * 0.10f)
                    lineTo(w * 0.22f, h * 0.10f)
                    lineTo(w * 0.22f, h * 0.90f)
                    lineTo(w * 0.78f, h * 0.90f)
                    lineTo(w * 0.78f, h * 0.34f)
                    close()
                }
                drawPath(doc, color = c, style = stroke)
                val fold = Path().apply {
                    moveTo(w * 0.56f, h * 0.10f)
                    lineTo(w * 0.56f, h * 0.34f)
                    lineTo(w * 0.78f, h * 0.34f)
                }
                drawPath(fold, color = c, style = stroke)
            }
        }
    }
}

/**
 * Brutalist chamfered modal matching BrutalistModal in public/app.jsx.
 */
@Composable
fun BrutalistModal(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    primaryLabel: String? = null,
    onPrimary: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = true),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeight * 0.88f)
                    .clip(ChamferCardShape)
                    .background(Color(0xFF241F1D))
                    .border(1.dp, BorderStrong, ChamferCardShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(BrandRed),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PhIcon(name = "info", tint = BrandRed, size = 16.dp)
                        Text(
                            text = title.uppercase(),
                            color = BrandRed,
                            fontFamily = SpaceGrotesk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            letterSpacing = 0.8.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = message,
                    color = TextSecondary,
                    fontFamily = SpaceGrotesk,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                )

                Spacer(Modifier.height(22.dp))

                val hasPrimary = primaryLabel != null && onPrimary != null
                val hasSecondary = secondaryLabel != null && onSecondary != null

                if (hasPrimary && hasSecondary) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        RigButton(
                            onClick = onPrimary!!,
                            variant = RigButtonVariant.RED,
                            height = 48.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = primaryLabel!!,
                                color = Color.White,
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = 0.2.sp,
                                maxLines = 2,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                        RigButton(
                            onClick = onSecondary!!,
                            variant = RigButtonVariant.OUTLINE,
                            height = 48.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = secondaryLabel!!,
                                color = Color.White,
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = 0.2.sp,
                                maxLines = 2,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                } else if (hasPrimary) {
                    RigButton(
                        onClick = onPrimary!!,
                        variant = RigButtonVariant.RED,
                        height = 44.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = primaryLabel!!,
                            color = Color.White,
                            fontFamily = SpaceGrotesk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 0.8.sp,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }

                RigButton(
                    onClick = onDismiss,
                    variant = RigButtonVariant.MUTED,
                    height = 48.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (hasPrimary) "LATER" else "OK",
                        color = Color.White,
                        fontFamily = SpaceGrotesk,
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
