package com.kuberbassi.savewave.ui.theme

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuberbassi.savewave.R

// Exact Savewave / RIG design tokens from public/theme.css & public/style.css
val BrandRed = Color(0xFFE03D27)
val BrandRedDark = Color(0xFFB82A17)
val PanelDark = Color(0xFF0D0D0E)
val PanelSoft = Color(0xFF161618)
val PanelCard = Color(0xFF111113)
val FooterDark = Color(0xFF08080A)
val InkBlack = Color(0xFF0D0D0E)
val ButtonMuted = Color(0xFF202024)

val BorderSubtle = Color(0x1FFFFFFF)   // rgba(255, 255, 255, 0.12)
val BorderStrong = Color(0x33FFFFFF)   // rgba(255, 255, 255, 0.20)
val BorderRed = Color(0x66E03D27)      // rgba(224, 61, 39, 0.40)
val BorderOnRed = Color(0x33000000)    // rgba(0, 0, 0, 0.20)

val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFFD4D4D8)  // zinc-300
val TextMuted = Color(0xFFA1A1AA)      // zinc-400
val TextDim = Color(0xFF71717A)        // zinc-500
val EmeraldReady = Color(0xFF34D399)   // emerald-400

// Official platform accent colors from public/style.css & public/app.jsx
val YouTubeRed = Color(0xFFFF0033)
val InstagramPink = Color(0xFFFF3CA6)
val SpotifyGreen = Color(0xFF18C98B)
val SoundCloudOrange = Color(0xFFFF7800)
val DirectSilver = Color(0xFFD4D4D8)
val FacebookBlue = Color(0xFF2585F5)

// Signature RIG geometry
val ChamferButtonShape = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp)
val ChamferCardShape = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp)
val SquircleShape = RoundedCornerShape(percent = 24)
val SharpShape = RoundedCornerShape(0.dp)

val SpaceGrotesk = FontFamily(
    Font(R.font.space_grotesk_regular, FontWeight.Normal),
    Font(R.font.space_grotesk_medium, FontWeight.Medium),
    Font(R.font.space_grotesk_semibold, FontWeight.SemiBold),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)

val JetBrainsMono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

private val SavewaveTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = JetBrainsMono,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        letterSpacing = 1.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = JetBrainsMono,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 0.8.sp,
    ),
)

private val SavewaveDarkScheme = darkColorScheme(
    primary = BrandRed,
    onPrimary = Color.White,
    background = PanelDark,
    onBackground = Color.White,
    surface = PanelSoft,
    onSurface = Color.White,
    surfaceVariant = PanelCard,
    onSurfaceVariant = TextMuted,
    outline = BorderSubtle,
)

@Composable
fun SavewaveTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SavewaveDarkScheme,
        typography = SavewaveTypography,
        content = content,
    )
}
