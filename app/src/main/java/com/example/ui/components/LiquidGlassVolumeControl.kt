package com.example.ui.components

import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.audio.AmbientPalette
import com.example.ui.theme.LiquidMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Apple Music iOS 26 "Water-Drop" Volume Slider with Reactive SF Speaker Icons (ZERO EMOJIS):
 * - Track height expands smoothly from 6dp -> 14dp on touch/drag with SPRING_BOUNCY
 * - Left muted speaker does a playful horizontal shake when hitting 0%
 * - Right max speaker pulses outward with animated soundwave arcs when hitting 100%
 */
@Composable
fun LiquidGlassVolumeControl(
    palette: AmbientPalette,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

    var volumeFraction by remember {
        mutableFloatStateOf(
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat()
        )
    }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(isDragging) {
        while (isActive) {
            if (!isDragging) {
                volumeFraction = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat()
            }
            delay(350L)
        }
    }

    val barHeight by animateDpAsState(
        targetValue = if (isDragging) 14.dp else 6.dp,
        animationSpec = LiquidMotion.bouncy(),
        label = "volumeBarHeight"
    )

    val isAtMin = volumeFraction <= 0.02f
    val isAtMax = volumeFraction >= 0.98f

    fun applyVolume(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val prevStep = (volumeFraction * maxVolume).toInt()
        val targetStep = (clamped * maxVolume).toInt().coerceIn(0, maxVolume)
        volumeFraction = clamped
        if (targetStep != prevStep) {
            try {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
            } catch (_: Exception) {}
            if (targetStep == 0 || targetStep == maxVolume) {
                try {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                } catch (_: Exception) {}
            }
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(34.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppleSpeakerVolumeIcon(
                waveCount = 0,
                isMutedShake = isAtMin && isDragging,
                tint = Color.White.copy(alpha = if (isAtMin) 0.95f else 0.56f),
                size = 18.dp
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(30.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            applyVolume(offset.x / size.width.toFloat().coerceAtLeast(1f))
                        }
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                applyVolume(offset.x / size.width.toFloat().coerceAtLeast(1f))
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                applyVolume(change.position.x / size.width.toFloat().coerceAtLeast(1f))
                            },
                            onDragEnd = { isDragging = false },
                            onDragCancel = { isDragging = false }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                ) {
                    val h = size.height
                    val cr = CornerRadius(h / 2f, h / 2f)

                    // Translucent liquid glass track trough
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.20f),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = cr
                    )

                    // Pure white luminous volume fill
                    val fillW = (size.width * volumeFraction).coerceIn(0f, size.width)
                    if (fillW > 1f) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.78f),
                                    Color.White
                                )
                            ),
                            topLeft = Offset.Zero,
                            size = Size(fillW, h),
                            cornerRadius = cr
                        )
                    }

                    // Subtle glass specular rim
                    drawRoundRect(
                        color = Color.White.copy(alpha = if (isDragging) 0.45f else 0.14f),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = cr,
                        style = Stroke(width = 0.8.dp.toPx())
                    )
                }
            }

            AppleSpeakerVolumeIcon(
                waveCount = 3,
                isMaxPulse = isAtMax && isDragging,
                tint = Color.White.copy(alpha = if (isAtMax) 1.0f else 0.62f),
                size = 18.dp
            )
        }
    }
}
