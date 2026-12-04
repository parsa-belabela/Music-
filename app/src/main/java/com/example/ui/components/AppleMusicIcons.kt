package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppleMusicCrimson
import com.example.ui.theme.LiquidMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Custom Apple SF Symbols-Style Vector Icon Library (ZERO EMOJIS).
 * Every icon uses crisp geometric Canvas paths with rounded caps/joins and Apple Spring morphs.
 */

/**
 * Animated Play <-> Pause Morph Icon:
 * Never swaps icons abruptly — smoothly morphs between a rounded Play triangle
 * and two rounded Pause bars with tactile spring squish-and-bounce.
 */
@Composable
fun ApplePlayPauseMorphIcon(
    isPlaying: Boolean,
    tint: Color = Color.White,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    val morph by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = LiquidMotion.bouncy(),
        label = "playPauseMorph"
    )
    val popScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.96f,
        animationSpec = LiquidMotion.snappy(),
        label = "playPausePop"
    )

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val pad = w * 0.14f

        scale(scale = popScale, pivot = center) {
            if (morph < 0.45f) {
                // Rounded Play triangle morphing toward bars
                val t = (morph / 0.45f).coerceIn(0f, 1f)
                val leftX = pad + w * 0.08f
                val rightX = w - pad - (w * 0.12f * t)
                val topY = pad
                val botY = h - pad
                val midY = h / 2f

                val path = Path().apply {
                    moveTo(leftX, topY)
                    lineTo(rightX, midY - (midY - topY) * t * 0.5f)
                    lineTo(rightX, midY + (botY - midY) * t * 0.5f)
                    lineTo(leftX, botY)
                    close()
                }
                drawPath(path = path, color = tint)
            } else {
                // Two crisp rounded Apple Music pause bars springing into place
                val t = ((morph - 0.45f) / 0.55f).coerceIn(0f, 1f)
                val barWidth = w * (0.21f + 0.03f * t)
                val barHeight = h - pad * 2f
                val gap = w * (0.06f + 0.14f * t)
                val totalW = barWidth * 2f + gap
                val startX = (w - totalW) / 2f
                val cr = barWidth * 0.34f

                drawRoundRect(
                    color = tint,
                    topLeft = Offset(startX, pad),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(cr, cr)
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(startX + barWidth + gap, pad),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(cr, cr)
                )
            }
        }
    }
}

/**
 * Exact Apple Music Double-Triangle Fast-Forward / Next Icon.
 */
@Composable
fun AppleFastForwardIcon(
    tint: Color = Color.White,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val padY = h * 0.22f
        val midY = h * 0.5f
        val leftX = w * 0.10f
        val midX = w * 0.50f
        val rightX = w * 0.90f

        val p1 = Path().apply {
            moveTo(leftX, padY)
            lineTo(midX, midY)
            lineTo(leftX, h - padY)
            close()
        }
        val p2 = Path().apply {
            moveTo(midX, padY)
            lineTo(rightX, midY)
            lineTo(midX, h - padY)
            close()
        }
        drawPath(p1, color = tint)
        drawPath(p2, color = tint)
    }
}

/**
 * Exact Apple Music Double-Triangle Rewind / Previous Icon.
 */
@Composable
fun AppleRewindIcon(
    tint: Color = Color.White,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val padY = h * 0.22f
        val midY = h * 0.5f
        val leftX = w * 0.10f
        val midX = w * 0.50f
        val rightX = w * 0.90f

        val p1 = Path().apply {
            moveTo(midX, padY)
            lineTo(leftX, midY)
            lineTo(midX, h - padY)
            close()
        }
        val p2 = Path().apply {
            moveTo(rightX, padY)
            lineTo(midX, midY)
            lineTo(rightX, h - padY)
            close()
        }
        drawPath(p1, color = tint)
        drawPath(p2, color = tint)
    }
}

/**
 * Apple SF Symbol "quote.bubble" Lyrics Icon (bottom-left of Apple Music Now Playing).
 */
@Composable
fun AppleLyricsQuoteIcon(
    isActive: Boolean = false,
    tint: Color = Color.White,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.8.dp.toPx()

        val bubbleRectH = h * 0.72f
        val bubbleW = w * 0.84f
        val left = (w - bubbleW) / 2f
        val top = h * 0.10f
        val cr = w * 0.22f

        if (isActive) {
            drawRoundRect(
                color = tint,
                topLeft = Offset(left, top),
                size = Size(bubbleW, bubbleRectH),
                cornerRadius = CornerRadius(cr, cr)
            )
            // Tail
            val tail = Path().apply {
                moveTo(left + bubbleW * 0.24f, top + bubbleRectH - 1f)
                lineTo(left + bubbleW * 0.12f, h * 0.92f)
                lineTo(left + bubbleW * 0.44f, top + bubbleRectH - 1f)
                close()
            }
            drawPath(tail, color = tint)
            // Quote marks carved in dark
            val qColor = Color(0xFF101014)
            drawCircle(color = qColor, radius = w * 0.065f, center = Offset(w * 0.39f, top + bubbleRectH * 0.44f))
            drawCircle(color = qColor, radius = w * 0.065f, center = Offset(w * 0.61f, top + bubbleRectH * 0.44f))
            drawLine(
                color = qColor,
                start = Offset(w * 0.43f, top + bubbleRectH * 0.48f),
                end = Offset(w * 0.37f, top + bubbleRectH * 0.66f),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = qColor,
                start = Offset(w * 0.65f, top + bubbleRectH * 0.48f),
                end = Offset(w * 0.59f, top + bubbleRectH * 0.66f),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round
            )
        } else {
            drawRoundRect(
                color = tint,
                topLeft = Offset(left, top),
                size = Size(bubbleW, bubbleRectH),
                cornerRadius = CornerRadius(cr, cr),
                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Quote marks inside bubble
            drawCircle(color = tint, radius = w * 0.055f, center = Offset(w * 0.40f, top + bubbleRectH * 0.44f))
            drawCircle(color = tint, radius = w * 0.055f, center = Offset(w * 0.60f, top + bubbleRectH * 0.44f))
            drawLine(
                color = tint,
                start = Offset(w * 0.43f, top + bubbleRectH * 0.48f),
                end = Offset(w * 0.38f, top + bubbleRectH * 0.64f),
                strokeWidth = 1.4.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = tint,
                start = Offset(w * 0.63f, top + bubbleRectH * 0.48f),
                end = Offset(w * 0.58f, top + bubbleRectH * 0.64f),
                strokeWidth = 1.4.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * Apple SF Symbol "airplayaudio" Concentric Acoustic Wave Icon (bottom-center of Now Playing).
 * Pulses gently with concentric glass acoustic rings when active/playing.
 */
@Composable
fun AppleAirPlayOutputIcon(
    isActive: Boolean = false,
    isPlaying: Boolean = false,
    tint: Color = Color.White,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "airplayPulse")
    val wavePulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "airplayWavePulse"
    )

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.7.dp.toPx()
        val cx = w / 2f
        val cy = h * 0.48f

        // Expanding pulse halo when connected & playing
        if (isActive && isPlaying) {
            val pulseRadius = w * (0.28f + 0.24f * wavePulse)
            drawCircle(
                color = tint.copy(alpha = (1f - wavePulse) * 0.38f),
                radius = pulseRadius,
                center = Offset(cx, cy),
                style = Stroke(width = 1.2.dp.toPx())
            )
        }

        // 3 concentric open arcs (225 deg sweep from bottom-left to bottom-right)
        listOf(0.16f, 0.29f, 0.42f).forEachIndexed { idx, frac ->
            val r = w * frac
            val arcAlpha = if (isActive) 1f else (0.92f - idx * 0.08f)
            drawArc(
                color = tint.copy(alpha = arcAlpha),
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = Offset(cx - r, cy - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }

        // Crisp bottom AirPlay triangle
        val triPath = Path().apply {
            moveTo(cx, cy + h * 0.14f)
            lineTo(cx - w * 0.20f, h * 0.88f)
            lineTo(cx + w * 0.20f, h * 0.88f)
            close()
        }
        drawPath(triPath, color = tint)
    }
}

/**
 * Apple SF Symbol "list.bullet" Up Next / Queue Icon with optional AutoMix infinity dot.
 */
@Composable
fun AppleUpNextQueueIcon(
    autoMixEnabled: Boolean = false,
    tint: Color = Color.White,
    accentColor: Color = AppleMusicCrimson,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.8.dp.toPx()
        val yPositions = listOf(h * 0.28f, h * 0.52f, h * 0.76f)

        yPositions.forEach { y ->
            drawCircle(
                color = tint,
                radius = 1.5.dp.toPx(),
                center = Offset(w * 0.16f, y)
            )
            drawLine(
                color = tint,
                start = Offset(w * 0.34f, y),
                end = Offset(w * 0.86f, y),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        }

        if (autoMixEnabled) {
            drawCircle(
                color = accentColor,
                radius = 3.2.dp.toPx(),
                center = Offset(w * 0.86f, h * 0.18f)
            )
        }
    }
}

/**
 * Apple Music Favorite Star Icon with Spring Pop + 6 Radiating Vector Spark Particles!
 * Matches the exact Star circular glass button in the reference iOS 26 mockup.
 */
@Composable
fun AppleStarFavoriteIcon(
    isFavorite: Boolean,
    burstTrigger: Int = 0,
    activeTint: Color = Color.White,
    inactiveTint: Color = Color.White.copy(alpha = 0.85f),
    sparkColor: Color = AppleMusicCrimson,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    val burstProgress = remember { Animatable(1f) }
    LaunchedEffect(burstTrigger) {
        if (burstTrigger > 0) {
            burstProgress.snapTo(0f)
            burstProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
            )
        }
    }
    val starScale by animateFloatAsState(
        targetValue = if (isFavorite) 1.08f else 0.96f,
        animationSpec = LiquidMotion.bouncy(),
        label = "starScale"
    )

    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val outerR = this.size.minDimension * 0.42f
        val innerR = outerR * 0.44f

        // 6 Vector Spark Particles on burst
        if (burstProgress.value < 0.99f) {
            val p = burstProgress.value
            val alpha = (1f - p).coerceIn(0f, 1f)
            for (i in 0 until 6) {
                val angle = i * (2.0 * PI / 6.0) - PI / 2.0
                val innerDist = outerR * (0.85f + 0.55f * p)
                val outerDist = outerR * (1.05f + 0.95f * p)
                drawLine(
                    color = if (i % 2 == 0) sparkColor.copy(alpha = alpha) else Color.White.copy(alpha = alpha),
                    start = Offset(cx + (cos(angle) * innerDist).toFloat(), cy + (sin(angle) * innerDist).toFloat()),
                    end = Offset(cx + (cos(angle) * outerDist).toFloat(), cy + (sin(angle) * outerDist).toFloat()),
                    strokeWidth = (2.dp.toPx() * (1f - p * 0.5f)).coerceAtLeast(0.8f),
                    cap = StrokeCap.Round
                )
            }
        }

        scale(scale = starScale, pivot = Offset(cx, cy)) {
            val starPath = Path().apply {
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) outerR else innerR
                    val angle = -PI / 2.0 + i * (PI / 5.0)
                    val x = cx + (cos(angle) * r).toFloat()
                    val y = cy + (sin(angle) * r).toFloat()
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            if (isFavorite) {
                drawPath(path = starPath, color = activeTint)
            } else {
                drawPath(
                    path = starPath,
                    color = inactiveTint,
                    style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}

/**
 * Crisp 3-dot horizontal More Ellipsis ("•••") icon.
 */
@Composable
fun AppleMoreEllipsisIcon(
    tint: Color = Color.White,
    size: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val cy = this.size.height / 2f
        val r = this.size.width * 0.085f
        drawCircle(color = tint, radius = r, center = Offset(this.size.width * 0.22f, cy))
        drawCircle(color = tint, radius = r, center = Offset(this.size.width * 0.50f, cy))
        drawCircle(color = tint, radius = r, center = Offset(this.size.width * 0.78f, cy))
    }
}

/**
 * Reactive Apple Speaker Icon with animated soundwave arcs:
 * - Playful horizontal shake when muted at 0%
 * - Animated expanding soundwave pulse when hitting 100%
 */
@Composable
fun AppleSpeakerVolumeIcon(
    waveCount: Int, // 0 = muted/low, 1 = low, 2 = med, 3 = high
    isMutedShake: Boolean = false,
    isMaxPulse: Boolean = false,
    tint: Color = Color.White.copy(alpha = 0.72f),
    size: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    val shakeOffset = remember { Animatable(0f) }
    LaunchedEffect(isMutedShake) {
        if (isMutedShake) {
            shakeOffset.animateTo(-3f, tween(45))
            shakeOffset.animateTo(3f, tween(45))
            shakeOffset.animateTo(-2f, tween(45))
            shakeOffset.animateTo(0f, LiquidMotion.snappy())
        }
    }
    val maxScale by animateFloatAsState(
        targetValue = if (isMaxPulse) 1.18f else 1.0f,
        animationSpec = LiquidMotion.bouncy(),
        label = "speakerMaxPulse"
    )

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.5.dp.toPx()

        translate(left = shakeOffset.value) {
            scale(scale = maxScale, pivot = center) {
                // Speaker cone silhouette
                val cone = Path().apply {
                    moveTo(w * 0.10f, h * 0.38f)
                    lineTo(w * 0.28f, h * 0.38f)
                    lineTo(w * 0.48f, h * 0.20f)
                    lineTo(w * 0.48f, h * 0.80f)
                    lineTo(w * 0.28f, h * 0.62f)
                    lineTo(w * 0.10f, h * 0.62f)
                    close()
                }
                drawPath(cone, color = tint)

                // Soundwave arcs
                val arcOriginX = w * 0.52f
                val cy = h * 0.50f
                for (i in 1..waveCount.coerceIn(0, 3)) {
                    val r = w * (0.12f * i)
                    drawArc(
                        color = tint.copy(alpha = if (isMaxPulse) 1f else 0.85f),
                        startAngle = -42f,
                        sweepAngle = 84f,
                        useCenter = false,
                        topLeft = Offset(arcOriginX - r * 0.4f, cy - r),
                        size = Size(r * 1.4f, r * 2f),
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}

/**
 * Apple SF Symbol "music.note.list" Playlists Icon (crimson icon in Library Quick Cards & Tab Bar).
 */
@Composable
fun ApplePlaylistsIcon(
    tint: Color = AppleMusicCrimson,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.8.dp.toPx()
        // 3 horizontal playlist lines on left
        drawLine(tint, Offset(w * 0.12f, h * 0.26f), Offset(w * 0.56f, h * 0.26f), strokePx, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.12f, h * 0.48f), Offset(w * 0.48f, h * 0.48f), strokePx, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.12f, h * 0.70f), Offset(w * 0.40f, h * 0.70f), strokePx, StrokeCap.Round)
        // Music note on right
        drawLine(tint, Offset(w * 0.74f, h * 0.24f), Offset(w * 0.74f, h * 0.72f), strokePx, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.74f, h * 0.24f), Offset(w * 0.90f, h * 0.30f), strokePx, StrokeCap.Round)
        drawCircle(tint, radius = w * 0.11f, center = Offset(w * 0.65f, h * 0.74f))
    }
}

/**
 * Apple SF Symbol "music.note" Single Musical Note Icon.
 */
@Composable
fun AppleSongsNoteIcon(
    tint: Color = AppleMusicCrimson,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.9.dp.toPx()
        // Stem
        drawLine(tint, Offset(w * 0.56f, h * 0.18f), Offset(w * 0.56f, h * 0.74f), strokePx, StrokeCap.Round)
        // Flag
        val flag = Path().apply {
            moveTo(w * 0.56f, h * 0.18f)
            lineTo(w * 0.82f, h * 0.26f)
            lineTo(w * 0.82f, h * 0.38f)
            lineTo(w * 0.56f, h * 0.30f)
            close()
        }
        drawPath(flag, color = tint)
        // Note head
        drawCircle(tint, radius = w * 0.16f, center = Offset(w * 0.42f, h * 0.74f))
    }
}

/**
 * Apple SF Symbol "music.mic" Artists Microphone Icon.
 */
@Composable
fun AppleArtistsMicIcon(
    tint: Color = AppleMusicCrimson,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.8.dp.toPx()
        // Mic head
        drawCircle(
            color = tint,
            radius = w * 0.20f,
            center = Offset(w * 0.64f, h * 0.34f),
            style = Stroke(width = strokePx)
        )
        // Diagonal handle
        drawLine(
            color = tint,
            start = Offset(w * 0.50f, h * 0.48f),
            end = Offset(w * 0.22f, h * 0.78f),
            strokeWidth = strokePx * 1.15f,
            cap = StrokeCap.Round
        )
        // Sound arc
        drawArc(
            color = tint.copy(alpha = 0.75f),
            startAngle = -65f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(w * 0.38f, h * 0.08f),
            size = Size(w * 0.52f, h * 0.52f),
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/**
 * Apple SF Symbol "rectangle.stack.fill" Library Icon.
 */
@Composable
fun AppleLibraryStackIcon(
    filled: Boolean = false,
    tint: Color = Color.White,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.7.dp.toPx()
        // Top stack lines
        drawLine(tint.copy(alpha = 0.55f), Offset(w * 0.26f, h * 0.14f), Offset(w * 0.74f, h * 0.14f), strokePx, StrokeCap.Round)
        drawLine(tint.copy(alpha = 0.78f), Offset(w * 0.20f, h * 0.26f), Offset(w * 0.80f, h * 0.26f), strokePx, StrokeCap.Round)
        // Main card
        val cardTop = h * 0.38f
        val cardH = h * 0.50f
        if (filled) {
            drawRoundRect(
                color = tint,
                topLeft = Offset(w * 0.14f, cardTop),
                size = Size(w * 0.72f, cardH),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            // Tiny carved note inside
            drawCircle(Color(0xFF0A0A0D), radius = w * 0.07f, center = Offset(w * 0.45f, cardTop + cardH * 0.66f))
            drawLine(
                Color(0xFF0A0A0D),
                Offset(w * 0.51f, cardTop + cardH * 0.28f),
                Offset(w * 0.51f, cardTop + cardH * 0.66f),
                1.6.dp.toPx(),
                StrokeCap.Round
            )
        } else {
            drawRoundRect(
                color = tint,
                topLeft = Offset(w * 0.14f, cardTop),
                size = Size(w * 0.72f, cardH),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                style = Stroke(width = strokePx)
            )
        }
    }
}

/**
 * Apple SF Symbol "play.circle" / Home Listen Now Icon.
 */
@Composable
fun AppleListenNowIcon(
    filled: Boolean = false,
    tint: Color = Color.White,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val r = w * 0.40f
        val strokePx = 1.7.dp.toPx()

        if (filled) {
            drawCircle(color = tint, radius = r, center = center)
            val tri = Path().apply {
                moveTo(w * 0.43f, h * 0.34f)
                lineTo(w * 0.66f, h * 0.50f)
                lineTo(w * 0.43f, h * 0.66f)
                close()
            }
            drawPath(tri, color = Color(0xFF0A0A0D))
        } else {
            drawCircle(color = tint, radius = r, center = center, style = Stroke(width = strokePx))
            val tri = Path().apply {
                moveTo(w * 0.44f, h * 0.36f)
                lineTo(w * 0.64f, h * 0.50f)
                lineTo(w * 0.44f, h * 0.64f)
                close()
            }
            drawPath(tri, color = tint)
        }
    }
}

/**
 * Apple SF Symbol "sparkles" / Replay / Wrapped Icon (crisp 4-point star vector).
 */
@Composable
fun AppleWrappedSparkIcon(
    filled: Boolean = false,
    tint: Color = Color.White,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.46f
        val cy = h * 0.52f
        val r = w * 0.34f
        val star = Path().apply {
            moveTo(cx, cy - r)
            quadraticTo(cx, cy, cx + r, cy)
            quadraticTo(cx, cy, cx, cy + r)
            quadraticTo(cx, cy, cx - r, cy)
            quadraticTo(cx, cy, cx, cy - r)
            close()
        }
        if (filled) {
            drawPath(star, color = tint)
        } else {
            drawPath(star, color = tint, style = Stroke(width = 1.7.dp.toPx(), join = StrokeJoin.Round))
        }
        // Small secondary spark top-right
        val sx = w * 0.78f
        val sy = h * 0.24f
        val sr = w * 0.13f
        val smallStar = Path().apply {
            moveTo(sx, sy - sr)
            quadraticTo(sx, sy, sx + sr, sy)
            quadraticTo(sx, sy, sx, sy + sr)
            quadraticTo(sx, sy, sx - sr, sy)
            quadraticTo(sx, sy, sx, sy - sr)
            close()
        }
        drawPath(smallStar, color = tint)
    }
}

/**
 * Apple SF Symbol "magnifyingglass" Search Icon.
 */
@Composable
fun AppleSearchMagnifierIcon(
    tint: Color = Color.White,
    strokeWidth: Dp = 2.dp,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = strokeWidth.toPx()
        val r = w * 0.29f
        val cx = w * 0.44f
        val cy = h * 0.44f
        drawCircle(color = tint, radius = r, center = Offset(cx, cy), style = Stroke(width = s))
        drawLine(
            color = tint,
            start = Offset(cx + r * 0.72f, cy + r * 0.72f),
            end = Offset(w * 0.84f, h * 0.84f),
            strokeWidth = s * 1.15f,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Apple SF Symbol "slider.horizontal.3" Settings Icon.
 */
@Composable
fun AppleSettingsSlidersIcon(
    tint: Color = Color.White,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.7.dp.toPx()
        val rows = listOf(0.28f to 0.34f, 0.52f to 0.66f, 0.76f to 0.44f)
        rows.forEach { (yFrac, knobFrac) ->
            val y = h * yFrac
            drawLine(tint, Offset(w * 0.14f, y), Offset(w * 0.86f, y), strokePx, StrokeCap.Round)
            drawCircle(Color(0xFF0A0A0D), radius = 3.2.dp.toPx(), center = Offset(w * knobFrac, y))
            drawCircle(tint, radius = 3.2.dp.toPx(), center = Offset(w * knobFrac, y), style = Stroke(width = strokePx))
        }
    }
}

/**
 * Apple SF Symbol "infinity" AutoMix Icon.
 */
@Composable
fun AppleAutoMixInfinityIcon(
    tint: Color = Color.White,
    size: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val r = h * 0.22f
        val strokePx = 1.8.dp.toPx()
        drawCircle(tint, radius = r, center = Offset(w * 0.31f, h * 0.50f), style = Stroke(width = strokePx))
        drawCircle(tint, radius = r, center = Offset(w * 0.69f, h * 0.50f), style = Stroke(width = strokePx))
    }
}

/**
 * Apple SF Symbol "line.3.horizontal" Drag Handle for Edit Mode.
 */
@Composable
fun AppleDragHandleIcon(
    tint: Color = Color.White.copy(alpha = 0.45f),
    size: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.6.dp.toPx()
        listOf(0.30f, 0.50f, 0.70f).forEach { y ->
            drawLine(tint, Offset(w * 0.16f, h * y), Offset(w * 0.84f, h * y), strokePx, StrokeCap.Round)
        }
    }
}

/**
 * Apple iOS Circular Red Minus Delete Badge for Animated Edit Mode.
 */
@Composable
fun AppleEditMinusBadgeIcon(
    tint: Color = AppleMusicCrimson,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawCircle(color = tint, radius = w * 0.45f, center = center)
        drawLine(
            color = Color.White,
            start = Offset(w * 0.28f, h * 0.50f),
            end = Offset(w * 0.72f, h * 0.50f),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

/**
 * Apple SF Symbol "arrow.down.circle" Download Icon.
 */
@Composable
fun AppleDownloadArrowIcon(
    isDownloaded: Boolean,
    tint: Color = Color.White,
    accentColor: Color = AppleMusicCrimson,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.7.dp.toPx()
        if (isDownloaded) {
            drawCircle(color = accentColor.copy(alpha = 0.22f), radius = w * 0.44f, center = center)
            drawCircle(color = accentColor, radius = w * 0.44f, center = center, style = Stroke(width = 1.4.dp.toPx()))
            val check = Path().apply {
                moveTo(w * 0.30f, h * 0.52f)
                lineTo(w * 0.44f, h * 0.66f)
                lineTo(w * 0.72f, h * 0.36f)
            }
            drawPath(check, color = accentColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        } else {
            drawCircle(color = tint.copy(alpha = 0.75f), radius = w * 0.42f, center = center, style = Stroke(width = strokePx))
            drawLine(tint, Offset(w * 0.50f, h * 0.28f), Offset(w * 0.50f, h * 0.68f), strokePx, StrokeCap.Round)
            val arrow = Path().apply {
                moveTo(w * 0.35f, h * 0.54f)
                lineTo(w * 0.50f, h * 0.70f)
                lineTo(w * 0.65f, h * 0.54f)
            }
            drawPath(arrow, color = tint, style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/**
 * Apple SF Symbol "moon.zzz" Sleep Timer Icon.
 */
@Composable
fun AppleSleepMoonIcon(
    tint: Color = Color.White,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.7.dp.toPx()
        drawArc(
            color = tint,
            startAngle = 40f,
            sweepAngle = 250f,
            useCenter = false,
            topLeft = Offset(w * 0.16f, h * 0.16f),
            size = Size(w * 0.68f, h * 0.68f),
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
        drawArc(
            color = tint,
            startAngle = 110f,
            sweepAngle = 120f,
            useCenter = false,
            topLeft = Offset(w * 0.36f, h * 0.12f),
            size = Size(w * 0.48f, h * 0.48f),
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
    }
}

/**
 * Apple SF Symbol "waveform" Equalizer Icon.
 */
@Composable
fun AppleWaveformIcon(
    tint: Color = Color.White,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 2.dp.toPx()
        val bars = listOf(0.18f to 0.32f, 0.34f to 0.68f, 0.50f to 0.86f, 0.66f to 0.58f, 0.82f to 0.36f)
        bars.forEach { (xFrac, heightFrac) ->
            val half = h * heightFrac * 0.44f
            drawLine(
                color = tint,
                start = Offset(w * xFrac, h * 0.5f - half),
                end = Offset(w * xFrac, h * 0.5f + half),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * Apple SF Symbol "square.and.arrow.up" Share Icon.
 */
@Composable
fun AppleShareIcon(
    tint: Color = Color.White,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.7.dp.toPx()
        // Up arrow
        drawLine(tint, Offset(w * 0.50f, h * 0.14f), Offset(w * 0.50f, h * 0.62f), strokePx, StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.34f, h * 0.30f)
            lineTo(w * 0.50f, h * 0.14f)
            lineTo(w * 0.66f, h * 0.30f)
        }
        drawPath(head, color = tint, style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round))
        // Open box
        val box = Path().apply {
            moveTo(w * 0.34f, h * 0.42f)
            lineTo(w * 0.22f, h * 0.42f)
            lineTo(w * 0.22f, h * 0.84f)
            lineTo(w * 0.78f, h * 0.84f)
            lineTo(w * 0.78f, h * 0.42f)
            lineTo(w * 0.66f, h * 0.42f)
        }
        drawPath(box, color = tint, style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * Apple SF Symbol "headphones" / Bluetooth Audio Device Icon.
 */
@Composable
fun AppleHeadphonesIcon(
    tint: Color = Color.White,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.8.dp.toPx()
        drawArc(
            color = tint,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.16f, h * 0.16f),
            size = Size(w * 0.68f, h * 0.68f),
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.14f, h * 0.52f),
            size = Size(w * 0.18f, h * 0.32f),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.68f, h * 0.52f),
            size = Size(w * 0.18f, h * 0.32f),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )
    }
}

/**
 * Crisp White Heart with ECG Waveform Pulse (Music Memory Flashback Notification — Image 2).
 */
@Composable
fun AppleHeartPulseIcon(
    tint: Color = Color.White,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.75.dp.toPx()

        val heart = Path().apply {
            moveTo(w * 0.50f, h * 0.86f)
            cubicTo(w * 0.14f, h * 0.62f, w * 0.08f, h * 0.34f, w * 0.25f, h * 0.20f)
            cubicTo(w * 0.37f, h * 0.10f, w * 0.47f, h * 0.19f, w * 0.50f, h * 0.29f)
            cubicTo(w * 0.53f, h * 0.19f, w * 0.63f, h * 0.10f, w * 0.75f, h * 0.20f)
            cubicTo(w * 0.92f, h * 0.34f, w * 0.86f, h * 0.62f, w * 0.50f, h * 0.86f)
            close()
        }
        drawPath(
            path = heart,
            color = tint,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val pulse = Path().apply {
            moveTo(w * 0.16f, h * 0.50f)
            lineTo(w * 0.34f, h * 0.50f)
            lineTo(w * 0.42f, h * 0.34f)
            lineTo(w * 0.50f, h * 0.65f)
            lineTo(w * 0.58f, h * 0.43f)
            lineTo(w * 0.65f, h * 0.50f)
            lineTo(w * 0.84f, h * 0.50f)
        }
        drawPath(
            path = pulse,
            color = tint,
            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * Minimalist Geometric Aura Emblem Vector (for Holographic Wrapped Pass Strip).
 */
@Composable
fun AppleAuraEmblemIcon(
    tint: Color = Color.White,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.7.dp.toPx()
        // Outer luminous ring
        drawCircle(
            color = tint.copy(alpha = 0.88f),
            radius = w * 0.44f,
            center = Offset(w * 0.50f, h * 0.50f),
            style = Stroke(width = strokePx)
        )
        // Crisp geometric "A" prism peak inside
        val peak = Path().apply {
            moveTo(w * 0.28f, h * 0.72f)
            lineTo(w * 0.50f, h * 0.24f)
            lineTo(w * 0.72f, h * 0.72f)
        }
        drawPath(
            path = peak,
            color = tint,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawArc(
            color = tint,
            startAngle = 210f,
            sweepAngle = 120f,
            useCenter = false,
            topLeft = Offset(w * 0.34f, h * 0.50f),
            size = Size(w * 0.32f, h * 0.16f),
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/**
 * SF-style Photo with Up-Arrow Upload Custom Cover Icon (Action Sheet — Image 4).
 */
@Composable
fun AppleUploadCoverIcon(
    tint: Color = Color.White,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.65.dp.toPx()

        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.10f, h * 0.16f),
            size = Size(w * 0.66f, h * 0.58f),
            cornerRadius = CornerRadius(3.5.dp.toPx(), 3.5.dp.toPx()),
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        // Mountain inside frame
        val mtn = Path().apply {
            moveTo(w * 0.16f, h * 0.66f)
            lineTo(w * 0.34f, h * 0.44f)
            lineTo(w * 0.48f, h * 0.58f)
            lineTo(w * 0.58f, h * 0.48f)
            lineTo(w * 0.68f, h * 0.60f)
        }
        drawPath(mtn, color = tint, style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color = tint, radius = w * 0.055f, center = Offset(w * 0.28f, h * 0.32f))

        // Circular up-arrow badge at bottom-right
        val badgeCenter = Offset(w * 0.74f, h * 0.72f)
        val badgeR = w * 0.19f
        drawCircle(color = tint, radius = badgeR, center = badgeCenter)
        val arrow = Path().apply {
            moveTo(badgeCenter.x, badgeCenter.y + badgeR * 0.48f)
            lineTo(badgeCenter.x, badgeCenter.y - badgeR * 0.44f)
            moveTo(badgeCenter.x - badgeR * 0.38f, badgeCenter.y - badgeR * 0.08f)
            lineTo(badgeCenter.x, badgeCenter.y - badgeR * 0.46f)
            lineTo(badgeCenter.x + badgeR * 0.38f, badgeCenter.y - badgeR * 0.08f)
        }
        drawPath(arrow, color = Color(0xFF121216), style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * SF-style Speech-Bubble-Share Icon (Share Lyrics Card — Image 4).
 */
@Composable
fun AppleShareLyricsCardIcon(
    tint: Color = Color.White,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.65.dp.toPx()

        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.12f, h * 0.16f),
            size = Size(w * 0.76f, h * 0.56f),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        // Speech bubble tail
        val tail = Path().apply {
            moveTo(w * 0.28f, h * 0.72f)
            lineTo(w * 0.22f, h * 0.88f)
            lineTo(w * 0.42f, h * 0.72f)
        }
        drawPath(tail, color = tint, style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round))
        // Diagonal arrow inside
        val diag = Path().apply {
            moveTo(w * 0.36f, h * 0.52f)
            lineTo(w * 0.64f, h * 0.34f)
            moveTo(w * 0.48f, h * 0.34f)
            lineTo(w * 0.64f, h * 0.34f)
            lineTo(w * 0.64f, h * 0.49f)
        }
        drawPath(diag, color = tint, style = Stroke(width = 1.55.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * SF-style Add-to-Queue List-Plus Icon (Action Sheet — Image 4).
 */
@Composable
fun AppleAddToQueueIcon(
    tint: Color = Color.White,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.7.dp.toPx()
        // Plus top-left
        drawLine(tint, Offset(w * 0.22f, h * 0.20f), Offset(w * 0.22f, h * 0.42f), strokePx, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.11f, h * 0.31f), Offset(w * 0.33f, h * 0.31f), strokePx, StrokeCap.Round)
        // 3 crisp queue lines
        drawLine(tint, Offset(w * 0.44f, h * 0.31f), Offset(w * 0.86f, h * 0.31f), strokePx, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.18f, h * 0.56f), Offset(w * 0.86f, h * 0.56f), strokePx, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.18f, h * 0.78f), Offset(w * 0.86f, h * 0.78f), strokePx, StrokeCap.Round)
    }
}

