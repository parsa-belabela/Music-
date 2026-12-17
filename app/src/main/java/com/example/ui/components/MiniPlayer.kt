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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.example.ui.theme.GlassThickness
import com.example.ui.theme.LiquidMotion
import com.example.ui.theme.dualScriptFontFamily
import com.example.ui.theme.iosTouchFlex
import com.example.ui.theme.liquidGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Floating Liquid Glass Mini-Player matching reference Screenshots 2 & 4:
 * - Translucent frosted glass pill floating directly above the 6-tab bottom dock
 * - Smooth 600ms cover-derived color tint with crisp 1px specular rim
 * - Prev | Play/Pause | Next transport controls with 48dp accessible touch targets
 * - Horizontal swipe skips Next/Previous; tap or swipe-up expands Now Playing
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

    val glowPrimary by animateColorAsState(
        targetValue = palette.vibrantAccent,
        animationSpec = tween(260, easing = LiquidMotion.iosGlowEasing),
        label = "miniGlowPrimary"
    )
    val glowMid by animateColorAsState(
        targetValue = palette.mutedMid,
        animationSpec = tween(260, easing = LiquidMotion.iosGlowEasing),
        label = "miniGlowMid"
    )
    val glowDark by animateColorAsState(
        targetValue = palette.dominantDark,
        animationSpec = tween(260, easing = LiquidMotion.iosGlowEasing),
        label = "miniGlowDark"
    )
    val glowAccent by animateColorAsState(
        targetValue = palette.accent,
        animationSpec = tween(260, easing = LiquidMotion.iosGlowEasing),
        label = "miniGlowAccent"
    )

    var rawDragX by remember { mutableFloatStateOf(0f) }
    var isDraggingX by remember { mutableStateOf(false) }
    val animatedOffsetX by animateFloatAsState(
        targetValue = if (isDraggingX) rawDragX.coerceIn(-96f, 96f) else 0f,
        animationSpec = LiquidMotion.iosPill(),
        label = "miniPlayerSwipeX"
    )

    val prevKickAnim = remember { androidx.compose.animation.core.Animatable(0f) }
    val nextKickAnim = remember { androidx.compose.animation.core.Animatable(0f) }
    val playBounceAnim = remember { androidx.compose.animation.core.Animatable(1f) }

    val pillShape = RoundedCornerShape(22.dp)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .graphicsLayer {
                    translationX = animatedOffsetX
                }
                .iosTouchFlex(
                    pressedScale = 0.97f,
                    glowColor = Color.White,
                    glowAlpha = 0.12f
                )
                .clip(pillShape)
                // Clean neutral dark iOS frosted acrylic pill (zero garish color smear)
                .background(Color(0xFF15171D).copy(alpha = 0.93f))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.10f),
                            Color.White.copy(alpha = 0.03f),
                            Color.Black.copy(alpha = 0.16f)
                        )
                    )
                )
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.30f),
                            Color.White.copy(alpha = 0.10f)
                        )
                    ),
                    shape = pillShape
                )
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
                        .padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Rounded Artwork Thumbnail
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .shadow(
                                elevation = 8.dp,
                                shape = RoundedCornerShape(12.dp),
                                ambientColor = Color.Black.copy(alpha = 0.55f),
                                spotColor = glowPrimary.copy(alpha = 0.35f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        TrackArtworkThumbnail(
                            artworkUri = track.artworkUri,
                            accentColor = glowPrimary,
                            size = 44.dp,
                            shape = RoundedCornerShape(12.dp),
                            iconSize = 20.dp,
                            title = track.title,
                            artist = track.artist,
                            trackId = track.id
                        )
                        if (isPlaying) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black.copy(alpha = 0.24f)),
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

                    Spacer(modifier = Modifier.width(11.dp))

                    // Title + Artist with dual-script typography
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = dualScriptFontFamily(track.title),
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 14.5.sp,
                                textDirection = TextDirection.Content
                            ),
                            maxLines = 1,
                            modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = dualScriptFontFamily(track.artist),
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 12.sp,
                                textDirection = TextDirection.Content
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Previous button with snappy kick-left animation (48dp touch target)
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(38.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .graphicsLayer { translationX = prevKickAnim.value }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch {
                                    prevKickAnim.animateTo(-6f, animationSpec = tween(75))
                                    prevKickAnim.animateTo(0f, animationSpec = LiquidMotion.fluid())
                                }
                                onPrevious()
                            }
                            .testTag("mini_player_previous"),
                        contentAlignment = Alignment.Center
                    ) {
                        AppleRewindIcon(
                            tint = Color.White.copy(alpha = 0.94f),
                            size = 20.dp
                        )
                    }

                    // Play / Pause button with silky-soft cushion animation (48dp touch target)
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .graphicsLayer {
                                scaleX = playBounceAnim.value
                                scaleY = playBounceAnim.value
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch {
                                    playBounceAnim.animateTo(0.88f, animationSpec = tween(75))
                                    playBounceAnim.animateTo(1f, animationSpec = LiquidMotion.bouncy())
                                }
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

                    // Next button with silky-soft glide animation (48dp touch target)
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(38.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .graphicsLayer { translationX = nextKickAnim.value }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch {
                                    nextKickAnim.animateTo(6f, animationSpec = tween(75))
                                    nextKickAnim.animateTo(0f, animationSpec = LiquidMotion.fluid())
                                }
                                onNext()
                            }
                            .testTag("mini_player_next"),
                        contentAlignment = Alignment.Center
                    ) {
                        AppleFastForwardIcon(
                            tint = Color.White.copy(alpha = 0.94f),
                            size = 20.dp
                        )
                    }
                }

                // Subtle Luminous Bottom Progress Hairline
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(Color.White.copy(alpha = 0.10f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .fillMaxHeight()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        glowPrimary.copy(alpha = 0.90f),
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
