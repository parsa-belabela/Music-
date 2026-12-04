package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AmbientPalette
import com.example.data.model.AppLanguage
import com.example.data.model.Track
import com.example.data.repository.FunMusicInsight
import com.example.ui.theme.GlassThickness
import com.example.ui.theme.LiquidMotion
import com.example.ui.theme.iosTouchFlex
import com.example.ui.theme.liquidGlass
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Strips any legacy Unicode emoji characters from dynamic repository insight strings
 * so the Liquid Glass banner strictly follows the zero-emoji SF-vector aesthetic.
 */
private fun stripLeadingSymbols(raw: String): String {
    return raw.filter { ch ->
        val type = Character.getType(ch)
        type != Character.OTHER_SYMBOL.toInt() && type != Character.SURROGATE.toInt()
    }.trim()
}

/**
 * iOS 26 Pull-Down Floating Liquid Glass Notification Banner ("Music Memory Flashback"):
 * - Drops down smoothly from top edge with optical curved glass refraction rim
 * - Dark obsidian squircle icon box containing crisp Heart-Pulse vector icon
 * - Swipe-up elastic dismiss with spring bounce-back if released early
 * - Tap to play featured memory track or trigger insight action
 */
@Composable
fun MusicMemoryFlashbackBanner(
    visible: Boolean,
    currentTrack: Track?,
    language: AppLanguage,
    customInsight: FunMusicInsight? = null,
    onTapPlay: () -> Unit = {},
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isFa = language == AppLanguage.PERSIAN
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val dragOffsetY = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            dragOffsetY.snapTo(0f)
        }
    }

    val messageText = remember(currentTrack, customInsight, isFa) {
        when {
            customInsight != null && customInsight.trackTitle.isNotBlank() -> {
                val raw = if (isFa) customInsight.messageFa else customInsight.messageEn
                stripLeadingSymbols(raw)
            }
            currentTrack != null -> {
                if (isFa) {
                    "شما در حال گوش دادن به «${currentTrack.title}» از ${currentTrack.artist} هستید. برای پخش ضربه بزنید."
                } else {
                    "You're tuning into \"${currentTrack.title}\" by ${currentTrack.artist}. Tap to jump right in."
                }
            }
            else -> {
                if (isFa) {
                    "با گوش دادن به قطعات موردعلاقه‌تان، خاطرات شنیداری واقعی شما اینجا نمایش داده می‌شود."
                } else {
                    "Play your favorite tracks to unlock real listening memories and playback flashbacks."
                }
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { -it - 40 },
            animationSpec = LiquidMotion.iosSheet()
        ) + fadeIn(),
        exit = slideOutVertically(
            targetOffsetY = { -it - 40 },
            animationSpec = LiquidMotion.iosSheet()
        ) + fadeOut(),
        modifier = modifier
    ) {
        val shape = RoundedCornerShape(26.dp)
        val dismissAlpha = (1f - ((-dragOffsetY.value) / 220f).coerceIn(0f, 0.75f))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
                .graphicsLayer { alpha = dismissAlpha }
                .shadow(
                    elevation = 24.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = 0.85f),
                    spotColor = Color.Black.copy(alpha = 0.90f)
                )
                .liquidGlass(
                    shape = shape,
                    thickness = GlassThickness.THICK,
                    tintColor = Color(0xFF14151A),
                    tintAlpha = 0.36f,
                    borderWidth = 1.1.dp,
                    accentColor = Color.White.copy(alpha = 0.42f)
                )
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onVerticalDrag = { _, dragAmount ->
                            scope.launch {
                                val next = (dragOffsetY.value + dragAmount).coerceIn(-260f, 22f)
                                dragOffsetY.snapTo(next)
                            }
                        },
                        onDragEnd = {
                            scope.launch {
                                if (dragOffsetY.value < -72f) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onDismiss()
                                } else {
                                    dragOffsetY.animateTo(0f, animationSpec = LiquidMotion.iosPill())
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                dragOffsetY.animateTo(0f, animationSpec = LiquidMotion.iosPill())
                            }
                        }
                    )
                }
                .iosTouchFlex(pressedScale = 0.97f, glowColor = Color.White, glowAlpha = 0.24f)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onTapPlay()
                }
                .testTag("music_memory_flashback_banner")
        ) {
            // Curved Optical Glass Specular Highlight Arc
            Canvas(modifier = Modifier.matchParentSize()) {
                val radiusPx = 26.dp.toPx()
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.White.copy(alpha = 0.34f),
                            0.24f to Color.White.copy(alpha = 0.06f),
                            0.78f to Color.Transparent,
                            1.0f to Color.White.copy(alpha = 0.14f)
                        )
                    ),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = 1.2.dp.toPx())
                )
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.38f),
                            Color.Transparent
                        )
                    ),
                    start = Offset(size.width * 0.16f, 1.dp.toPx()),
                    end = Offset(size.width * 0.84f, 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Dark Obsidian Rounded Icon Box with Heart-Pulse Vector
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF20222A),
                                    Color(0xFF0E0F13)
                                )
                            )
                        )
                        .border(
                            width = 0.85.dp,
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.32f),
                                    Color.White.copy(alpha = 0.08f)
                                )
                            ),
                            shape = RoundedCornerShape(13.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    AppleHeartPulseIcon(
                        tint = Color.White,
                        size = 24.dp
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isFa) "خاطره شنیداری موسیقی" else "Music Memory Flashback",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isFa) "الان" else "now",
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Text(
                        text = messageText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                            textDirection = TextDirection.Content
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Backwards-compatible inline card wrapper (zero Unicode emojis, Liquid Glass aesthetic).
 */
@Composable
fun MusicFlashbackCard(
    currentTrack: Track?,
    palette: AmbientPalette,
    language: AppLanguage,
    customInsight: FunMusicInsight? = null,
    onShareInsight: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    MusicMemoryFlashbackBanner(
        visible = true,
        currentTrack = currentTrack,
        language = language,
        customInsight = customInsight,
        onTapPlay = {
            val isFa = language == AppLanguage.PERSIAN
            val raw = if (customInsight != null) {
                if (isFa) customInsight.messageFa else customInsight.messageEn
            } else {
                currentTrack?.title ?: ""
            }
            if (raw.isNotBlank()) onShareInsight(stripLeadingSymbols(raw))
        },
        modifier = modifier
    )
}
