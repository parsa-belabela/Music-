package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import com.example.ui.theme.liquidGlass

/**
 * Apple Music "Pure Liquid" (iOS 26) Up Next & AutoMix Sheet:
 * - Pure OLED Obsidian Liquid Glass surface with specular rim
 * - Zero-emoji SF-style vector pill controls: Shuffle, Repeat, AutoMix (Infinity)
 * - Swipe-to-remove track rows with crimson reveal, live equalizer, and reorder controls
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
    val accent = AppleMusicCrimson

    var showSaveDialog by remember { mutableStateOf(false) }
    var playlistName by remember { mutableStateOf("") }
    var disintegratingIndex by remember { mutableStateOf<Int?>(null) }

    ModalBottomSheet(
        onDismissRequest = onClose,
        containerColor = Color.Transparent,
        scrimColor = Color.Black.copy(alpha = 0.84f),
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
                    tintColor = if (palette.isMonochrome) Color(0xFF0D0D10) else palette.primary,
                    tintAlpha = 0.16f,
                    borderWidth = 1.1.dp,
                    accentColor = Color.White.copy(alpha = 0.24f)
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
                    Column {
                        Text(
                            text = if (isFa) "صف پخش و اتومیکس" else "Playing Next",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 20.sp
                            )
                        )
                        Text(
                            text = if (isFa) "${playbackState.queue.size} آهنگ در صف" else "${playbackState.queue.size} tracks in queue",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = accent,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LiquidGlassSpringIconButton(
                            onClick = { showSaveDialog = true },
                            size = 40.dp
                        ) {
                            Icon(
                                imageVector = Icons.Default.BookmarkAdd,
                                contentDescription = if (isFa) "ذخیره صف" else "Save Queue",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        LiquidGlassSpringIconButton(
                            onClick = onClearQueue,
                            size = 40.dp,
                            tintColor = AppleMusicCrimson
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = if (isFa) "پاک کردن صف" else "Clear Queue",
                                tint = AppleMusicCrimson,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // iOS 26 Liquid Glass Mode Pill Row: Shuffle • Repeat • AutoMix
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QueueModeGlassPill(
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Shuffle,
                                contentDescription = null,
                                tint = if (playbackState.isShuffle) Color.White else TextSecondary,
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
                                tint = if (repeatActive) Color.White else TextSecondary,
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
                                tint = if (autoMixEnabled) Color.White else TextSecondary,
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
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(playbackState.queue, key = { idx, track -> "${track.id}_$idx" }) { index, track ->
                        val isCurrent = index == playbackState.queueIndex
                        val isDisintegrating = disintegratingIndex == index

                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { value ->
                                if (value == SwipeToDismissBoxValue.EndToStart && !isCurrent) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onRemoveFromQueue(index)
                                    true
                                } else {
                                    false
                                }
                            }
                        )

                        SwipeToDismissBox(
                            state = dismissState,
                            enableDismissFromStartToEnd = false,
                            enableDismissFromEndToStart = !isCurrent,
                            backgroundContent = {
                                val bgColor by animateColorAsState(
                                    targetValue = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) {
                                        AppleMusicCrimson.copy(alpha = 0.85f)
                                    } else {
                                        AppleMusicCrimson.copy(alpha = 0.30f)
                                    },
                                    label = "swipeDeleteBg"
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(bgColor)
                                        .padding(horizontal = 20.dp),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = if (isFa) "حذف" else "Remove",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .liquidGlass(
                                            shape = RoundedCornerShape(16.dp),
                                            thickness = if (isCurrent) GlassThickness.REGULAR else GlassThickness.THIN,
                                            tintColor = if (isCurrent) accent else Color.Transparent,
                                            tintAlpha = if (isCurrent) 0.22f else 0.04f,
                                            borderWidth = if (isCurrent) 1.1.dp else 0.7.dp,
                                            accentColor = if (isCurrent) accent else Color.White.copy(alpha = 0.18f)
                                        )
                                        .clickable { onPlayTrack(track) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        TrackArtworkThumbnail(
                                            artworkUri = track.artworkUri,
                                            accentColor = if (isCurrent) accent else palette.primary,
                                            size = 44.dp,
                                            shape = RoundedCornerShape(10.dp),
                                            iconSize = 20.dp,
                                            title = track.title,
                                            artist = track.artist,
                                            trackId = track.id
                                        )
                                        if (isCurrent) {
                                            Box(
                                                modifier = Modifier
                                                    .matchParentSize()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color.Black.copy(alpha = 0.48f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                LiveEqualizerBars(
                                                    isPlaying = playbackState.status == PlayerStatus.PLAYING,
                                                    color = accent,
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
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                                color = if (isCurrent) accent else Color.White,
                                                fontSize = 14.sp,
                                                textDirection = TextDirection.Content
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${track.artist} • ${track.durationFormatted}",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = TextSecondary,
                                                fontSize = 11.5.sp,
                                                textDirection = TextDirection.Content
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (index > 0) {
                                        IconButton(
                                            onClick = { onReorder(index, index - 1) },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowUp,
                                                contentDescription = "Move Up",
                                                tint = Color.White.copy(alpha = 0.65f)
                                            )
                                        }
                                    }

                                    if (index < playbackState.queue.size - 1) {
                                        IconButton(
                                            onClick = { onReorder(index, index + 1) },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowDown,
                                                contentDescription = "Move Down",
                                                tint = Color.White.copy(alpha = 0.65f)
                                            )
                                        }
                                    }

                                    if (!isCurrent) {
                                        IconButton(
                                            onClick = { disintegratingIndex = index },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Remove",
                                                tint = Color.White.copy(alpha = 0.55f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        AppleDragHandleIcon(
                                            tint = Color.White.copy(alpha = 0.35f),
                                            size = 18.dp
                                        )
                                    }
                                }

                                if (isDisintegrating) {
                                    DisintegrationOverlay(
                                        isDisintegrating = true,
                                        primaryColor = accent,
                                        accentColor = palette.accent,
                                        onAnimationEnd = {
                                            disintegratingIndex = null
                                            onRemoveFromQueue(index)
                                        },
                                        modifier = Modifier.matchParentSize()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = Color(0xFF141418),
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
            .height(42.dp)
            .clip(RoundedCornerShape(21.dp))
            .background(
                if (active) accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f)
            )
            .border(
                width = if (active) 1.2.dp else 0.8.dp,
                color = if (active) accent.copy(alpha = 0.82f) else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(21.dp)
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
            color = if (active) Color.White else TextSecondary,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
