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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import com.kuberbassi.savewave.ui.theme.JetBrainsMono
import com.kuberbassi.savewave.ui.theme.PanelDark
import com.kuberbassi.savewave.ui.theme.PanelCard
import com.kuberbassi.savewave.ui.theme.SoundCloudOrange
import com.kuberbassi.savewave.ui.theme.SpaceGrotesk
import com.kuberbassi.savewave.ui.theme.SpotifyGreen
import com.kuberbassi.savewave.ui.theme.TextSecondary
import com.kuberbassi.savewave.ui.theme.YouTubeRed
import kotlin.math.roundToInt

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
    chamfered: Boolean = false,
    borderColor: Color = BorderSubtle,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = if (chamfered) ChamferCardShape else com.kuberbassi.savewave.ui.theme.SharpShape
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(PanelCard)
            .border(1.dp, borderColor, shape)
            .padding(18.dp),
        content = content,
    )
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
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp,
                                letterSpacing = 1.6.sp,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Text(
                                text = "•",
                                color = TextSecondary,
                                fontFamily = JetBrainsMono,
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
 * Crisp Canvas-rendered official platform & utility icons matching app.jsx / landing.jsx.
 */
@Composable
fun PlatformVectorIcon(
    platform: String,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tintOverride: Color? = null,
) {
    val key = platform.lowercase()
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
                // Vertical sound bars on the left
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
                // Cloud right body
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

            else -> {
                // Direct media / document icon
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
                    .background(PanelDark)
                    .border(1.dp, BorderStrong, ChamferCardShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PulsingDot(color = BrandRed, size = 9.dp)
                    Text(
                        text = title.uppercase(),
                        color = BrandRed,
                        fontFamily = JetBrainsMono,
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
                                fontFamily = JetBrainsMono,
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
                                fontFamily = JetBrainsMono,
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
                            fontFamily = JetBrainsMono,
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
