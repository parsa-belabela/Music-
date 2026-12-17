package com.example.ui.components

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AmbientPalette
import com.example.data.model.AppLanguage
import com.example.data.model.PlaybackState
import com.example.data.model.PlayerStatus
import com.example.data.model.RepeatMode
import com.example.data.model.Track
import com.example.ui.theme.AppleMusicCrimson
import com.example.ui.theme.GlassThickness
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.dualScriptFontFamily
import com.example.ui.theme.iosTouchFlex
import com.example.ui.theme.liquidGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Aura Liquid Glass Up Next Queue Sheet:
 * - Zero overlapping icons: eliminated SwipeToDismissBox background bleed completely.
 * - Spacious frosted Liquid Glass track rows with accessible 48dp touch targets for reorder & remove.
 * - Bespoke Removal Animation: rapid left-slide with directional horizontal motion blur
 *   (RenderEffect horizontal blur on API 31+), smooth opacity fade, and spring upward collapse
 *   of rows below.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(
    playbackState: PlaybackState,
    palette: AmbientPalette,
    lang: AppLanguage = AppLanguage.PERSIAN,
    autoMixEnabled: Boolean = false,
    onToggleAutoMix: () -> Unit = {},
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    onPlayTrack: (Track) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onReorder: (Int, Int) -> Unit,
    onSaveAsPlaylist: (String) -> Unit,
    onClose: () -> Unit
) {
    val isFa = lang == AppLanguage.PERSIAN
    val haptic = LocalHapticFeedback.current
    val accent = if (palette.isMonochrome) AppleMusicCrimson else palette.accent

    var showSaveDialog by remember { mutableStateOf(false) }
    var playlistName by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onClose,
        containerColor = Color.Transparent,
        scrimColor = Color.Black.copy(alpha = 0.78f),
        dragHandle = null,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .liquidGlass(
                    shape = RoundedCornerShape(30.dp),
                    thickness = GlassThickness.THICK,
                    tintColor = palette.dominantDark,
                    tintAlpha = 0.62f,
                    borderWidth = 1.dp,
                    accentColor = Color.White.copy(alpha = 0.28f)
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Drag Handle Pill
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.36f))
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val headerTitle = if (isFa) "صف پخش" else "Playing Next"
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = dualScriptFontFamily(headerTitle),
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 21.sp
                            )
                        )
                        val countLabel = if (isFa) {
                            "${playbackState.queue.size} آهنگ در صف"
                        } else {
                            "${playbackState.queue.size} tracks in queue"
                        }
                        Text(
                            text = countLabel,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = dualScriptFontFamily(countLabel),
                                color = Color.White.copy(alpha = 0.66f),
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showSaveDialog = true
                                }
                                .testTag("queue_save_playlist_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .iosTouchFlex(pressedScale = 0.92f)
                                    .liquidGlass(
                                        shape = CircleShape,
                                        thickness = GlassThickness.THIN,
                                        tintColor = Color.White,
                                        tintAlpha = 0.14f,
                                        borderWidth = 0.9.dp,
                                        accentColor = Color.White.copy(alpha = 0.34f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.BookmarkAdd,
                                    contentDescription = if (isFa) "ذخیره صف" else "Save Queue",
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onClearQueue()
                                }
                                .testTag("queue_clear_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .iosTouchFlex(pressedScale = 0.92f)
                                    .liquidGlass(
                                        shape = CircleShape,
                                        thickness = GlassThickness.THIN,
                                        tintColor = AppleMusicCrimson,
                                        tintAlpha = 0.24f,
                                        borderWidth = 0.9.dp,
                                        accentColor = AppleMusicCrimson.copy(alpha = 0.60f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = if (isFa) "پاک کردن صف" else "Clear Queue",
                                    tint = Color(0xFFFF6B81),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Liquid Glass Mode Pill Row: Shuffle • Repeat • AutoMix
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QueueModeGlassPill(
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Shuffle,
                                contentDescription = null,
                                tint = if (playbackState.isShuffle) Color.White else Color.White.copy(alpha = 0.66f),
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = if (isFa) "تصادفی" else "Shuffle",
                        active = playbackState.isShuffle,
                        accent = accent,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleShuffle()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("queue_shuffle_pill")
                    )

                    val repeatActive = playbackState.repeatMode != RepeatMode.OFF
                    QueueModeGlassPill(
                        icon = {
                            Icon(
                                imageVector = if (playbackState.repeatMode == RepeatMode.ONE) {
                                    Icons.Default.RepeatOne
                                } else {
                                    Icons.Default.Repeat
                                },
                                contentDescription = null,
                                tint = if (repeatActive) Color.White else Color.White.copy(alpha = 0.66f),
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = when (playbackState.repeatMode) {
                            RepeatMode.ONE -> if (isFa) "تکرار ۱" else "Repeat 1"
                            RepeatMode.ALL -> if (isFa) "تکرار همه" else "Repeat"
                            RepeatMode.OFF -> if (isFa) "تکرار" else "Repeat"
                        },
                        active = repeatActive,
                        accent = accent,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCycleRepeat()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("queue_repeat_pill")
                    )

                    QueueModeGlassPill(
                        icon = {
                            AppleAutoMixInfinityIcon(
                                tint = if (autoMixEnabled) Color.White else Color.White.copy(alpha = 0.66f),
                                size = 18.dp
                            )
                        },
                        label = if (isFa) "اتومیکس" else "AutoMix",
                        active = autoMixEnabled,
                        accent = accent,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleAutoMix()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("queue_automix_pill")
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("queue_track_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    itemsIndexed(
                        items = playbackState.queue,
                        key = { idx, track -> "${track.id}_$idx" }
                    ) { index, track ->
                        val isCurrent = index == playbackState.queueIndex
                        QueueLiquidGlassRow(
                            track = track,
                            index = index,
                            totalCount = playbackState.queue.size,
                            isCurrent = isCurrent,
                            isPlaying = playbackState.status == PlayerStatus.PLAYING,
                            accent = accent,
                            palette = palette,
                            isFa = isFa,
                            onPlay = { onPlayTrack(track) },
                            onMoveUp = { onReorder(index, index - 1) },
                            onMoveDown = { onReorder(index, index + 1) },
                            onRemoveConfirmed = { onRemoveFromQueue(index) }
                        )
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = Color(0xFF141822),
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = if (isFa) "ذخیره صف به عنوان پلی‌لیست" else "Save Queue as Playlist",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    label = { Text(if (isFa) "نام پلی‌لیست" else "Playlist Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (playlistName.isNotBlank()) {
                            onSaveAsPlaylist(playlistName)
                            playlistName = ""
                            showSaveDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(if (isFa) "ذخیره" else "Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text(if (isFa) "انصراف" else "Cancel", color = TextSecondary)
                }
            }
        )
    }
}

/**
 * Individual Queue Row with ZERO icon overlap and bespoke removal animation:
 * - Rapid left-slide + directional horizontal motion blur (API 31+ RenderEffect horizontal streak)
 * - Opacity fade + smooth vertical spring collapse so rows below glide upward seamlessly.
 */
@Composable
private fun QueueLiquidGlassRow(
    track: Track,
    index: Int,
    totalCount: Int,
    isCurrent: Boolean,
    isPlaying: Boolean,
    accent: Color,
    palette: AmbientPalette,
    isFa: Boolean,
    onPlay: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemoveConfirmed: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var rowWidthPx by remember { mutableFloatStateOf(900f) }
    var isVisible by remember(track.id, index) { mutableStateOf(true) }
    var isRemoving by remember(track.id, index) { mutableStateOf(false) }

    val dragOffsetPx = remember(track.id, index) { Animatable(0f) }
    val removeSlideProgress = remember(track.id, index) { Animatable(0f) }
    val swipeThresholdPx = with(density) { 104.dp.toPx() }

    fun triggerMotionBlurRemoval() {
        if (isRemoving || isCurrent) return
        isRemoving = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            removeSlideProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 270, easing = FastOutLinearInEasing)
            )
            isVisible = false
            delay(210L)
            onRemoveConfirmed()
        }
    }

    AnimatedVisibility(
        visible = isVisible,
        exit = shrinkVertically(
            animationSpec = spring(
                dampingRatio = 0.85f,
                stiffness = 340f
            ),
            shrinkTowards = Alignment.Top
        ) + fadeOut(animationSpec = tween(140))
    ) {
        val slideP = removeSlideProgress.value
        val activeTranslationX = if (isRemoving) {
            dragOffsetPx.value - slideP * rowWidthPx * 1.18f
        } else {
            dragOffsetPx.value
        }

        // Directional horizontal motion blur ramps sharply during slide-left removal or fast swipe
        val dragFraction = (abs(dragOffsetPx.value) / swipeThresholdPx).coerceIn(0f, 1f)
        val horizontalBlurPx = when {
            isRemoving -> (slideP * 42f).coerceIn(0f, 42f)
            dragOffsetPx.value < -10f -> (dragFraction * 16f).coerceIn(0f, 16f)
            else -> 0f
        }
        val rowAlpha = when {
            isRemoving -> (1f - slideP * 1.08f).coerceIn(0f, 1f)
            dragOffsetPx.value < -10f -> (1f - dragFraction * 0.25f).coerceIn(0.6f, 1f)
            else -> 1f
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { if (it.width > 0) rowWidthPx = it.width.toFloat() }
                .then(
                    if (!isCurrent && !isRemoving) {
                        Modifier.pointerInput(track.id, index) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (dragOffsetPx.value < -swipeThresholdPx) {
                                        triggerMotionBlurRemoval()
                                    } else {
                                        scope.launch {
                                            dragOffsetPx.animateTo(
                                                0f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                                    stiffness = 380f
                                                )
                                            )
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        dragOffsetPx.animateTo(
                                            0f,
                                            animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f)
                                        )
                                    }
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    val next = (dragOffsetPx.value + dragAmount).coerceAtMost(0f)
                                    scope.launch { dragOffsetPx.snapTo(next) }
                                }
                            )
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            // Clean foreground Liquid Glass row (zero background icon bleed!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationX = activeTranslationX
                        alpha = rowAlpha
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            renderEffect = if (horizontalBlurPx >= 1.2f) {
                                RenderEffect.createBlurEffect(
                                    horizontalBlurPx,
                                    0.6f,
                                    Shader.TileMode.DECAL
                                ).asComposeRenderEffect()
                            } else {
                                null
                            }
                        }
                    }
                    .liquidGlass(
                        shape = RoundedCornerShape(18.dp),
                        thickness = if (isCurrent) GlassThickness.REGULAR else GlassThickness.THIN,
                        tintColor = if (isCurrent) accent else Color.White,
                        tintAlpha = if (isCurrent) 0.24f else 0.08f,
                        borderWidth = if (isCurrent) 1.1.dp else 0.8.dp,
                        accentColor = if (isCurrent) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.22f)
                    )
                    .clickable(enabled = !isRemoving) { onPlay() }
                    .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                    .testTag("queue_row_${track.id}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(contentAlignment = Alignment.Center) {
                    TrackArtworkThumbnail(
                        artworkUri = track.artworkUri,
                        accentColor = if (isCurrent) accent else palette.primary,
                        size = 46.dp,
                        shape = RoundedCornerShape(11.dp),
                        iconSize = 20.dp,
                        title = track.title,
                        artist = track.artist,
                        trackId = track.id
                    )
                    if (isCurrent) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clip(RoundedCornerShape(11.dp))
                                .background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center
                        ) {
                            LiveEqualizerBars(
                                isPlaying = isPlaying,
                                color = Color.White,
                                modifier = Modifier.size(width = 16.dp, height = 14.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = dualScriptFontFamily(track.title),
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                            color = Color.White,
                            fontSize = 14.5.sp,
                            textDirection = TextDirection.Content
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${track.artist} • ${track.durationFormatted}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = dualScriptFontFamily(track.artist),
                            color = Color.White.copy(alpha = 0.62f),
                            fontSize = 11.5.sp,
                            textDirection = TextDirection.Content
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Spacious, strictly non-overlapping trailing controls
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (isCurrent) {
                        Box(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(accent.copy(alpha = 0.32f), Color.White.copy(alpha = 0.14f))
                                    )
                                )
                                .border(0.8.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (isFa) "در حال پخش" else "Now",
                                color = Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        if (index > 0) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable(enabled = !isRemoving) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onMoveUp()
                                    }
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .testTag("queue_move_up_$index"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowUp,
                                    contentDescription = if (isFa) "بالا بردن" else "Move Up",
                                    tint = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (index < totalCount - 1) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable(enabled = !isRemoving) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onMoveDown()
                                    }
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .testTag("queue_move_down_$index"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = if (isFa) "پایین بردن" else "Move Down",
                                    tint = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Single crisp circular frosted Remove (X) button — ZERO overlap!
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable(enabled = !isRemoving) {
                                    triggerMotionBlurRemoval()
                                }
                                .padding(horizontal = 2.dp)
                                .testTag("queue_remove_$index"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .border(0.8.dp, Color.White.copy(alpha = 0.24f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = if (isFa) "حذف از صف" else "Remove from Queue",
                                    tint = Color.White.copy(alpha = 0.88f),
                                    modifier = Modifier.size(16.dp)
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
private fun QueueModeGlassPill(
    icon: @Composable () -> Unit,
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(44.dp)
            .iosTouchFlex(pressedScale = 0.96f)
            .clip(RoundedCornerShape(22.dp))
            .background(
                if (active) accent.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.09f)
            )
            .border(
                width = if (active) 1.1.dp else 0.8.dp,
                color = if (active) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.18f),
                shape = RoundedCornerShape(22.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        icon()
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontFamily = dualScriptFontFamily(label),
            color = if (active) Color.White else Color.White.copy(alpha = 0.72f),
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
