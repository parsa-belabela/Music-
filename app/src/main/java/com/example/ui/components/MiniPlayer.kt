package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AmbientPalette
import com.example.audio.AudioAnalysisData
import com.example.audio.ConnectedAudioDevice
import com.example.data.model.PlaybackState
import com.example.data.model.PlayerStatus
import com.example.ui.theme.AppleMusicCrimson
import com.example.ui.theme.GlassThickness
import com.example.ui.theme.LiquidMotion
import com.example.ui.theme.iosTouchFlex
import com.example.ui.theme.liquidGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Apple Music "Pure Liquid" (iOS 26) Floating Squircle Mini-Player:
 * - Exact Squircle geometry (18.dp radius, 10.dp horizontal margin) floating above the 6-tab bar
 * - Dynamic Cover-Art Prismatic Rim Glow (smooth 700ms crossfade of dominant album colors)
 * - 3 Apple Transport Controls with spring kick & Touch-Flex optical illumination:
 *   Previous (<<), Play/Pause Morph, Next (>>)
 * - Horizontal swipe skips Next/Previous with elastic spring snap-back; tap/swipe-up expands
 * - Zero Unicode emojis
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MiniPlayer(
    playbackState: PlaybackState,
    palette: AmbientPalette,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpandNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
    connectedDevice: ConnectedAudioDevice? = null,
    analysisDataProvider: () -> AudioAnalysisData = { AudioAnalysisData() },
    currentPositionProvider: () -> Long = { playbackState.currentPositionMs },
    onSeekTo: ((Long) -> Unit)? = null
) {
    val track = playbackState.currentTrack ?: return
    val isPlaying = playbackState.status == PlayerStatus.PLAYING
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val latestPositionProvider by rememberUpdatedState(currentPositionProvider)
    var livePositionMs by remember(track.id) { mutableLongStateOf(latestPositionProvider()) }

    LaunchedEffect(track.id, playbackState.status) {
        while (isActive) {
            livePositionMs = latestPositionProvider()
            delay(200L)
        }
    }

    val effectiveDuration = if (playbackState.durationMs > 1000L) {
        playbackState.durationMs
    } else {
        track.durationMs.coerceAtLeast(1L)
    }
    val progress = (livePositionMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)

    // Smooth 700ms Cover-Art Prismatic Rim Glow crossfade
    val targetPrimary = if (palette.isMonochrome) AppleMusicCrimson else palette.primary
    val targetSecondary = if (palette.isMonochrome) Color(0xFF818CF8) else palette.secondary
    val targetAccent = if (palette.isMonochrome) Color(0xFFF472B6) else palette.accent

    val glowPrimary by animateColorAsState(
        targetValue = targetPrimary,
        animationSpec = tween(700, easing = LiquidMotion.iosGlowEasing),
        label = "miniGlowPrimary"
    )
    val glowSecondary by animateColorAsState(
        targetValue = targetSecondary,
        animationSpec = tween(700, easing = LiquidMotion.iosGlowEasing),
        label = "miniGlowSecondary"
    )
    val glowAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(700, easing = LiquidMotion.iosGlowEasing),
        label = "miniGlowAccent"
    )

    // Horizontal swipe-to-skip with elastic spring snap-back
    var rawDragX by remember { mutableFloatStateOf(0f) }
    var isDraggingX by remember { mutableStateOf(false) }
    val animatedOffsetX by animateFloatAsState(
        targetValue = if (isDraggingX) rawDragX.coerceIn(-96f, 96f) else 0f,
        animationSpec = LiquidMotion.iosPill(),
        label = "miniPlayerSwipeX"
    )

    // Spring kick offsets for Previous & Next transport buttons
    var prevKickTarget by remember { mutableFloatStateOf(0f) }
    val prevKickX by animateFloatAsState(
        targetValue = prevKickTarget,
        animationSpec = LiquidMotion.iosTap(),
        label = "miniPrevKick"
    )
    var nextKickTarget by remember { mutableFloatStateOf(0f) }
    val nextKickX by animateFloatAsState(
        targetValue = nextKickTarget,
        animationSpec = LiquidMotion.iosTap(),
        label = "miniNextKick"
    )

    val squircleShape = RoundedCornerShape(18.dp)

    // Keep media player strip in clean LTR direction (artwork left, controls right)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .graphicsLayer {
                    translationX = animatedOffsetX
                }
                .shadow(
                    elevation = 22.dp,
                    shape = squircleShape,
                    ambientColor = glowPrimary.copy(alpha = 0.52f),
                    spotColor = glowSecondary.copy(alpha = 0.44f)
                )
                .iosTouchFlex(
                    pressedScale = 0.975f,
                    glowColor = Color.White,
                    glowAlpha = 0.20f
                )
                .liquidGlass(
                    shape = squircleShape,
                    thickness = GlassThickness.THICK,
                    tintColor = glowPrimary,
                    tintAlpha = 0.28f,
                    borderWidth = 1.dp,
                    accentColor = glowAccent
                )
                // Dynamic Cover-Art Prismatic Iridescent Perimeter Sheen (Image 2 signature)
                .drawWithContent {
                    drawContent()
                    val r = 18.dp.toPx()
                    // Luminous outer prismatic rim
                    drawRoundRect(
                        brush = Brush.sweepGradient(
                            colorStops = arrayOf(
                                0.00f to Color.White.copy(alpha = 0.65f),
                                0.22f to glowPrimary.copy(alpha = 0.72f),
                                0.48f to glowSecondary.copy(alpha = 0.62f),
                                0.74f to glowAccent.copy(alpha = 0.70f),
                                1.00f to Color.White.copy(alpha = 0.65f)
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.5f)
                        ),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = 1.4.dp.toPx())
                    )
                    // Subtle top luminous specular band
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                glowPrimary.copy(alpha = 0.16f),
                                Color.Transparent,
                                glowAccent.copy(alpha = 0.12f)
                            )
                        ),
                        cornerRadius = CornerRadius(r, r)
                    )
                }
                .pointerInput(track.id) {
                    detectHorizontalDragGestures(
                        onDragStart = { isDraggingX = true },
                        onHorizontalDrag = { _, dragAmount ->
                            rawDragX = (rawDragX + dragAmount).coerceIn(-120f, 120f)
                        },
                        onDragEnd = {
                            val threshold = 64f
                            if (rawDragX < -threshold) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onNext()
                            } else if (rawDragX > threshold) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPrevious()
                            }
                            isDraggingX = false
                            rawDragX = 0f
                        },
                        onDragCancel = {
                            isDraggingX = false
                            rawDragX = 0f
                        }
                    )
                }
                .pointerInput(track.id) {
                    var verticalAcc = 0f
                    detectVerticalDragGestures(
                        onDragStart = { verticalAcc = 0f },
                        onVerticalDrag = { _, dragAmount -> verticalAcc += dragAmount },
                        onDragEnd = {
                            if (verticalAcc < -42f) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onExpandNowPlaying()
                            }
                            verticalAcc = 0f
                        }
                    )
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onExpandNowPlaying()
                    }
                )
                .testTag("mini_player_container")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Rounded 42.dp Squircle Artwork Thumbnail with colored drop shadow
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .shadow(
                                elevation = 10.dp,
                                shape = RoundedCornerShape(10.dp),
                                ambientColor = glowPrimary,
                                spotColor = glowPrimary
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        TrackArtworkThumbnail(
                            artworkUri = track.artworkUri,
                            accentColor = glowPrimary,
                            size = 42.dp,
                            shape = RoundedCornerShape(10.dp),
                            iconSize = 19.dp,
                            title = track.title,
                            artist = track.artist,
                            trackId = track.id
                        )
                        if (isPlaying) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black.copy(alpha = 0.26f)),
                                contentAlignment = Alignment.Center
                            ) {
                                LiveEqualizerBars(
                                    isPlaying = true,
                                    color = Color.White,
                                    modifier = Modifier.size(width = 14.dp, height = 12.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    // Track Title + Artist with BiDi Auto Direction & Marquee
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 13.8.sp,
                                textDirection = TextDirection.Content
                            ),
                            maxLines = 1,
                            modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = Color.White.copy(alpha = 0.66f),
                                fontSize = 11.5.sp,
                                textDirection = TextDirection.Content
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    // 1. Previous Track Button (<< with crisp leftward spring kick + Touch-Flex)
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .iosTouchFlex(pressedScale = 0.86f, glowColor = Color.White, glowAlpha = 0.32f)
                            .graphicsLayer { translationX = prevKickX }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch {
                                    prevKickTarget = -9f
                                    delay(95L)
                                    prevKickTarget = 0f
                                }
                                onPrevious()
                            }
                            .testTag("mini_player_previous"),
                        contentAlignment = Alignment.Center
                    ) {
                        AppleRewindIcon(
                            tint = Color.White.copy(alpha = 0.88f),
                            size = 20.dp
                        )
                    }

                    // 2. Play / Pause Morph Button (elastic squish-bounce + Touch-Flex)
                    val playInteraction = remember { MutableInteractionSource() }
                    val playPressed by playInteraction.collectIsPressedAsState()
                    val playScale by animateFloatAsState(
                        targetValue = if (playPressed) 0.84f else 1f,
                        animationSpec = LiquidMotion.iosTap(),
                        label = "miniPlayScale"
                    )
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .iosTouchFlex(pressedScale = 0.88f, glowColor = Color.White, glowAlpha = 0.34f)
                            .graphicsLayer {
                                scaleX = playScale
                                scaleY = playScale
                            }
                            .clickable(
                                interactionSource = playInteraction,
                                indication = null
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onTogglePlay()
                            }
                            .testTag("mini_player_play_pause"),
                        contentAlignment = Alignment.Center
                    ) {
                        ApplePlayPauseMorphIcon(
                            isPlaying = isPlaying,
                            tint = Color.White,
                            size = 23.dp
                        )
                    }

                    // 3. Next Track Button (>> with crisp rightward spring kick + Touch-Flex)
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .iosTouchFlex(pressedScale = 0.86f, glowColor = Color.White, glowAlpha = 0.32f)
                            .graphicsLayer { translationX = nextKickX }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch {
                                    nextKickTarget = 9f
                                    delay(95L)
                                    nextKickTarget = 0f
                                }
                                onNext()
                            }
                            .testTag("mini_player_next"),
                        contentAlignment = Alignment.Center
                    ) {
                        AppleFastForwardIcon(
                            tint = Color.White.copy(alpha = 0.92f),
                            size = 20.dp
                        )
                    }
                }

                // Subtle Luminous Bottom Progress Hairline
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(Color.White.copy(alpha = 0.08f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .fillMaxHeight()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        glowPrimary.copy(alpha = 0.88f),
                                        glowAccent.copy(alpha = 0.92f),
                                        Color.White.copy(alpha = 0.96f)
                                    )
                                )
                            )
                    )
                }
            }
        }
    }
}
