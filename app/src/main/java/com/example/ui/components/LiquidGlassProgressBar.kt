package com.example.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AmbientPalette
import com.example.audio.AudioAnalysisData
import com.example.ui.theme.AppleMusicCrimson
import com.example.ui.theme.AuraSpotifyGreen
import com.example.ui.theme.LiquidMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Apple iOS 26 "Water-Drop" Liquid Glass Scrubber:
 * - Idle state: sleek 6dp translucent glass capsule track
 * - Active drag state: smoothly expands vertically (6dp -> 14dp) with bouncy spring physics
 *   and reveals a luminous Water-Drop specular glass thumb
 * - Always LTR timeline geometry (elapsed on left, remaining on right)
 * - Tabular numerals elapsed time, centered lossless/quality badge, and negative remaining time
 */
@Composable
fun LiquidGlassProgressBar(
    currentPositionProvider: () -> Long,
    durationMs: Long,
    palette: AmbientPalette,
    analysisDataProvider: () -> AudioAnalysisData = { AudioAnalysisData() },
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    waveformEnvelope: FloatArray? = null,
    loopStartMs: Long? = null,
    loopEndMs: Long? = null,
    qualityBadgeText: String? = null
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val haptic = LocalHapticFeedback.current
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var displayedPositionMs by remember { mutableLongStateOf(currentPositionProvider()) }

    val latestPositionProvider by rememberUpdatedState(currentPositionProvider)

    LaunchedEffect(isDragging, safeDuration) {
        while (isActive) {
            if (!isDragging) {
                displayedPositionMs = latestPositionProvider().coerceIn(0L, safeDuration)
            }
            delay(100L)
        }
    }

    val activeFraction = if (isDragging) {
        dragFraction.coerceIn(0f, 1f)
    } else {
        (displayedPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    }

    val effectiveTimeMs = if (isDragging) {
        (dragFraction * safeDuration).toLong().coerceIn(0L, safeDuration)
    } else {
        displayedPositionMs
    }

    val remainingMs = (safeDuration - effectiveTimeMs).coerceAtLeast(0L)

    // Bouncy vertical expansion on touch/drag: 6dp -> 14dp
    val animatedBarHeight by animateDpAsState(
        targetValue = if (isDragging) 14.dp else 6.dp,
        animationSpec = LiquidMotion.bouncy(),
        label = "waterDropBarHeight"
    )
    val thumbGlowAlpha by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = LiquidMotion.snappy(),
        label = "waterDropThumbAlpha"
    )
    val accent = if (palette.isMonochrome) AppleMusicCrimson else palette.primary

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .pointerInput(safeDuration) {
                    detectTapGestures { offset ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        val targetMs = (fraction * safeDuration).toLong()
                        displayedPositionMs = targetMs
                        onSeekTo(targetMs)
                    }
                }
                .pointerInput(safeDuration) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            isDragging = true
                            dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val delta = dragAmount / size.width.toFloat()
                            dragFraction = (dragFraction + delta).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            val targetMs = (dragFraction * safeDuration).toLong().coerceIn(0L, safeDuration)
                            displayedPositionMs = targetMs
                            isDragging = false
                            onSeekTo(targetMs)
                        },
                        onDragCancel = {
                            isDragging = false
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackH = animatedBarHeight.toPx()
                val centerY = size.height / 2f
                val topY = centerY - trackH / 2f
                val corner = CornerRadius(trackH / 2f, trackH / 2f)

                // 1. Translucent Liquid Glass Unplayed Track
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.24f),
                            Color.White.copy(alpha = 0.14f)
                        ),
                        startY = topY,
                        endY = topY + trackH
                    ),
                    topLeft = Offset(0f, topY),
                    size = Size(size.width, trackH),
                    cornerRadius = corner
                )

                // Specular rim around glass bar
                drawRoundRect(
                    color = Color.White.copy(alpha = if (isDragging) 0.34f else 0.16f),
                    topLeft = Offset(0f, topY),
                    size = Size(size.width, trackH),
                    cornerRadius = corner,
                    style = Stroke(width = 0.8.dp.toPx())
                )

                // 2. Optional A-B Loop Highlight Segment
                if (loopStartMs != null) {
                    val startFrac = (loopStartMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                    val endFrac = ((loopEndMs ?: safeDuration).toFloat() / safeDuration.toFloat()).coerceIn(startFrac, 1f)
                    val startX = size.width * startFrac
                    val endX = size.width * endFrac
                    drawRoundRect(
                        color = AuraSpotifyGreen.copy(alpha = 0.55f),
                        topLeft = Offset(startX, topY - 1.dp.toPx()),
                        size = Size((endX - startX).coerceAtLeast(6f), trackH + 2.dp.toPx()),
                        cornerRadius = corner
                    )
                }

                // 3. Active Luminous Liquid Glass Fill
                val fillWidth = (size.width * activeFraction).coerceIn(0f, size.width)
                if (fillWidth > 1f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = if (isDragging) {
                                listOf(accent.copy(alpha = 0.92f), Color.White)
                            } else {
                                listOf(Color.White.copy(alpha = 0.78f), Color.White)
                            },
                            startX = 0f,
                            endX = fillWidth.coerceAtLeast(1f)
                        ),
                        topLeft = Offset(0f, topY),
                        size = Size(fillWidth, trackH),
                        cornerRadius = corner
                    )
                }

                // 4. Water-Drop Luminous Specular Thumb (expands smoothly during drag)
                if (thumbGlowAlpha > 0.02f) {
                    val thumbRadius = (trackH * 0.68f).coerceAtLeast(8.dp.toPx())
                    val thumbX = fillWidth.coerceIn(thumbRadius, size.width - thumbRadius)
                    // Ambient halo
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(
                                Color.White.copy(alpha = 0.45f * thumbGlowAlpha),
                                accent.copy(alpha = 0.22f * thumbGlowAlpha),
                                Color.Transparent
                            ),
                            center = Offset(thumbX, centerY),
                            radius = thumbRadius * 2.2f
                        ),
                        radius = thumbRadius * 2.2f,
                        center = Offset(thumbX, centerY)
                    )
                    // Water-drop glass core
                    drawCircle(
                        color = Color.White.copy(alpha = thumbGlowAlpha),
                        radius = thumbRadius,
                        center = Offset(thumbX, centerY)
                    )
                    drawCircle(
                        color = accent.copy(alpha = 0.35f * thumbGlowAlpha),
                        radius = thumbRadius,
                        center = Offset(thumbX, centerY),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatSeekTimestamp(effectiveTimeMs),
                style = MaterialTheme.typography.labelSmall.copy(
                    color = Color.White.copy(alpha = if (isDragging) 1f else 0.72f),
                    fontSize = 11.5.sp,
                    fontWeight = if (isDragging) FontWeight.Bold else FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                )
            )

            if (!qualityBadgeText.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                        .padding(horizontal = 9.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = qualityBadgeText,
                        color = Color.White.copy(alpha = 0.80f),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp
                    )
                }
            }

            Text(
                text = "-${formatSeekTimestamp(remainingMs)}",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = Color.White.copy(alpha = if (isDragging) 1f else 0.72f),
                    fontSize = 11.5.sp,
                    fontWeight = if (isDragging) FontWeight.Bold else FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                )
            )
        }
    }
    }
}

private fun formatSeekTimestamp(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
