package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.PlaylistAddCheck
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.data.model.AppSettings
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.ui.theme.AppleMusicCrimson
import com.example.ui.theme.GlassThickness
import com.example.ui.theme.LiquidMotion
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.iosTouchFlex
import com.example.ui.theme.liquidGlass
import com.example.util.Localization
import kotlinx.coroutines.delay

/**
 * Reusable row descriptor for the unified iOS 26 Liquid Glass Action Sheet (Reference: Image 4).
 */
data class GlassSheetAction(
    val id: String,
    val title: String,
    val icon: @Composable (Color) -> Unit,
    val isDestructive: Boolean = false,
    val isDividerBefore: Boolean = false,
    val accentTint: Color? = null,
    val onClick: () -> Unit
)

/**
 * Unified iOS 26 Pure Liquid Glass Action Sheet (Exact match to Visual Reference Image 4):
 * - Floating thick Liquid Glass card (`30.dp` radius) with bright specular rim catch-light
 * - Top drag handle pill supporting elastic pull-down to dismiss
 * - Header Row: Rounded `50.dp` cover art, bold Title, muted Artist/Subtitle, circular Favorite Star orb
 * - Staggered `25ms` entrance rows with Touch-Flex pill illumination + subtle icon/label boldening
 * - Zero Unicode emojis — 100% Apple SF Symbols-style vector icons
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiquidGlassActionSheet(
    title: String,
    subtitle: String,
    artworkUri: String?,
    accentColor: Color,
    isFavorite: Boolean? = null,
    onToggleFavorite: (() -> Unit)? = null,
    actions: List<GlassSheetAction>,
    onDismiss: () -> Unit,
    trackIdForArtwork: String = title,
    footerContent: (@Composable () -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    var visibleCount by remember(actions.size) { mutableIntStateOf(0) }

    LaunchedEffect(actions.size) {
        visibleCount = 0
        for (i in 1..actions.size) {
            delay(25L)
            visibleCount = i
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.Transparent,
        scrimColor = Color.Black.copy(alpha = 0.76f),
        dragHandle = null,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .shadow(
                    elevation = 28.dp,
                    shape = RoundedCornerShape(30.dp),
                    ambientColor = accentColor.copy(alpha = 0.30f),
                    spotColor = Color.Black.copy(alpha = 0.85f)
                )
                .liquidGlass(
                    shape = RoundedCornerShape(30.dp),
                    thickness = GlassThickness.THICK,
                    tintColor = accentColor,
                    tintAlpha = 0.18f,
                    borderWidth = 1.2.dp,
                    accentColor = Color.White.copy(alpha = 0.48f)
                )
                // Bright iOS 26 specular glass perimeter catch-light (Image 4 signature)
                .drawWithContent {
                    drawContent()
                    val r = 30.dp.toPx()
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to Color.White.copy(alpha = 0.72f),
                                0.16f to Color.White.copy(alpha = 0.24f),
                                0.84f to Color.White.copy(alpha = 0.14f),
                                1.00f to Color.White.copy(alpha = 0.42f)
                            )
                        ),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = 1.3.dp.toPx())
                    )
                }
                .testTag("liquid_glass_action_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Drag Handle Pill (38dp x 4dp)
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.36f))
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Header Row: Cover Thumbnail + Title/Subtitle + Favorite Star Orb
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TrackArtworkThumbnail(
                        artworkUri = artworkUri,
                        accentColor = accentColor,
                        size = 50.dp,
                        shape = RoundedCornerShape(12.dp),
                        iconSize = 24.dp,
                        title = title,
                        artist = subtitle,
                        trackId = trackIdForArtwork
                    )

                    Spacer(modifier = Modifier.width(13.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 16.5.sp,
                                textDirection = TextDirection.Content
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = Color.White.copy(alpha = 0.62f),
                                fontSize = 13.sp,
                                textDirection = TextDirection.Content
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (isFavorite != null && onToggleFavorite != null) {
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .iosTouchFlex(pressedScale = 0.88f, glowColor = Color.White, glowAlpha = 0.32f)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(0.9.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleFavorite()
                                }
                                .testTag("action_sheet_favorite_star"),
                            contentAlignment = Alignment.Center
                        ) {
                            AppleStarFavoriteIcon(
                                isFavorite = isFavorite,
                                activeTint = AppleMusicCrimson,
                                inactiveTint = Color.White.copy(alpha = 0.85f),
                                size = 19.dp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Hairline Glass Divider
                HorizontalDivider(
                    color = Color.White.copy(alpha = 0.12f),
                    thickness = 0.7.dp
                )

                Spacer(modifier = Modifier.height(6.dp))

                if (footerContent != null) {
                    footerContent()
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        actions.forEachIndexed { idx, action ->
                            if (action.isDividerBefore) {
                                HorizontalDivider(
                                    color = Color.White.copy(alpha = 0.11f),
                                    thickness = 0.7.dp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }

                            AnimatedVisibility(
                                visible = idx < visibleCount,
                                enter = fadeIn(tween(170)) + slideInVertically(
                                    initialOffsetY = { 18 },
                                    animationSpec = LiquidMotion.iosSheet()
                                )
                            ) {
                                LiquidGlassActionRow(action = action)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidGlassActionRow(action: GlassSheetAction) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val labelScale by animateFloatAsState(
        targetValue = if (isPressed) 1.025f else 1f,
        animationSpec = LiquidMotion.iosTap(),
        label = "actionRowLabelScale"
    )
    val pillAlpha by animateFloatAsState(
        targetValue = if (isPressed) 0.14f else 0f,
        animationSpec = LiquidMotion.iosTap(),
        label = "actionRowHighlight"
    )

    val destructiveRed = Color(0xFFFF453A)
    val rowTint = when {
        action.isDestructive -> destructiveRed
        action.accentTint != null -> action.accentTint
        else -> Color.White.copy(alpha = 0.86f)
    }
    val textColor = when {
        action.isDestructive -> destructiveRed
        action.accentTint != null -> action.accentTint
        else -> Color.White
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (action.isDestructive && pillAlpha > 0.01f) {
                    destructiveRed.copy(alpha = pillAlpha)
                } else {
                    Color.White.copy(alpha = pillAlpha)
                }
            )
            .iosTouchFlex(
                pressedScale = 0.975f,
                glowColor = if (action.isDestructive) destructiveRed else Color.White,
                glowAlpha = 0.24f
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                action.onClick()
            }
            .padding(horizontal = 14.dp, vertical = 13.dp)
            .testTag("action_row_${action.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .graphicsLayer {
                    scaleX = labelScale
                    scaleY = labelScale
                },
            contentAlignment = Alignment.Center
        ) {
            action.icon(rowTint)
        }

        Spacer(modifier = Modifier.width(16.dp))

        Text(
            text = action.title,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = textColor,
                fontSize = 15.5.sp,
                fontWeight = if (isPressed || action.isDestructive) FontWeight.SemiBold else FontWeight.Medium
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.graphicsLayer {
                scaleX = labelScale
                scaleY = labelScale
            }
        )
    }
}

/**
 * Unified Track 3-Dot (`...`) Context Menu Sheet (Image 4 Exact Structure):
 * Works across Library, Playlist Detail track rows, Search, and Now Playing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackActionSheet(
    track: Track,
    playlists: List<Playlist>,
    settings: AppSettings,
    palette: AmbientPalette,
    onDismiss: () -> Unit,
    onPlayNow: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylist: (Playlist, Track) -> Unit,
    onEditMetadata: (Track) -> Unit,
    onDeleteTrack: (Track) -> Unit,
    onUploadCustomCover: ((Track, String) -> Unit)? = null,
    onShareLyricsCard: ((Track) -> Unit)? = null,
    destructiveLabelOverride: String? = null
) {
    val lang = settings.language
    val isFa = lang == AppLanguage.PERSIAN
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var showAudioDetailsDialog by remember { mutableStateOf(false) }
    var localFavorite by remember(track.id, track.isFavorite) { mutableStateOf(track.isFavorite) }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUploadCustomCover?.invoke(track, uri.toString())
            onDismiss()
        }
    }

    val qualityLabel = remember(track.bitrate, isFa) {
        val label = if (track.bitrate >= 320 || track.bitrate == 0) "Lossless" else "${track.bitrate} kbps"
        if (isFa) "جزئیات صوتی • $label" else "Audio Details • $label"
    }

    val actions = remember(track.id, isFa, qualityLabel, onUploadCustomCover, onShareLyricsCard, destructiveLabelOverride) {
        buildList {
            add(
                GlassSheetAction(
                    id = "play_next",
                    title = if (isFa) "پخش بعدی" else "Play Next",
                    icon = { tint ->
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                    },
                    onClick = {
                        onPlayNext(track)
                        onDismiss()
                    }
                )
            )
            add(
                GlassSheetAction(
                    id = "add_to_queue",
                    title = if (isFa) "افزودن به صف پخش" else "Add to Queue",
                    icon = { tint -> AppleAddToQueueIcon(tint = tint, size = 21.dp) },
                    onClick = {
                        onAddToQueue(track)
                        onDismiss()
                    }
                )
            )
            add(
                GlassSheetAction(
                    id = "add_to_playlist",
                    title = if (isFa) "افزودن به پلی‌لیست" else "Add to Playlist",
                    icon = { tint ->
                        Icon(Icons.Default.PlaylistAdd, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                    },
                    onClick = { showPlaylistPicker = true }
                )
            )
            add(
                GlassSheetAction(
                    id = "upload_custom_cover",
                    title = if (isFa) "بارگذاری کاور دلخواه" else "Upload Custom Cover",
                    icon = { tint -> AppleUploadCoverIcon(tint = tint, size = 21.dp) },
                    onClick = {
                        if (onUploadCustomCover != null) {
                            coverPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        } else {
                            onEditMetadata(track)
                            onDismiss()
                        }
                    }
                )
            )
            add(
                GlassSheetAction(
                    id = "share_lyrics_card",
                    title = if (isFa) "اشتراک کارت متن آهنگ" else "Share Lyrics Card",
                    icon = { tint -> AppleShareLyricsCardIcon(tint = tint, size = 20.dp) },
                    onClick = {
                        if (onShareLyricsCard != null) {
                            onShareLyricsCard(track)
                        } else {
                            onPlayNow(track)
                        }
                        onDismiss()
                    }
                )
            )
            add(
                GlassSheetAction(
                    id = "audio_details",
                    title = qualityLabel,
                    icon = { tint -> AppleWaveformIcon(tint = tint, size = 21.dp) },
                    onClick = { showAudioDetailsDialog = true }
                )
            )
            add(
                GlassSheetAction(
                    id = "remove_track",
                    title = destructiveLabelOverride ?: (if (isFa) "حذف از کتابخانه" else "Remove from Library"),
                    icon = { tint ->
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                    },
                    isDestructive = true,
                    isDividerBefore = true,
                    onClick = { showDeleteConfirmDialog = true }
                )
            )
        }
    }

    LiquidGlassActionSheet(
        title = track.title,
        subtitle = track.artist,
        artworkUri = track.artworkUri,
        accentColor = if (palette.isMonochrome) AppleMusicCrimson else palette.primary,
        isFavorite = localFavorite,
        onToggleFavorite = {
            localFavorite = !localFavorite
            onToggleFavorite(track)
        },
        actions = actions,
        onDismiss = onDismiss,
        trackIdForArtwork = track.id,
        footerContent = if (showPlaylistPicker) {
            {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (isFa) "انتخاب پلی‌لیست" else "Choose Playlist",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (playlists.isEmpty()) {
                        Text(
                            text = Localization.getString("empty_playlist", lang),
                            color = TextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 230.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(playlists, key = { it.id }) { pl ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White.copy(alpha = 0.07f))
                                        .iosTouchFlex(pressedScale = 0.97f)
                                        .clickable {
                                            onAddToPlaylist(pl, track)
                                            showPlaylistPicker = false
                                            onDismiss()
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.PlaylistAddCheck,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = pl.name,
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp
                                        )
                                    }
                                    Text(
                                        text = "${pl.trackIds.size}",
                                        color = TextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        onClick = { showPlaylistPicker = false },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(Localization.getString("cancel", lang), color = Color.White.copy(alpha = 0.80f))
                    }
                }
            }
        } else null
    )

    if (showAudioDetailsDialog) {
        AlertDialog(
            onDismissRequest = { showAudioDetailsDialog = false },
            containerColor = Color(0xFF141419),
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = if (isFa) "جزئیات صوتی قطعه" else "Audio Details",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${if (isFa) "عنوان" else "Title"}: ${track.title}", color = Color.White, fontSize = 13.5.sp)
                    Text("${if (isFa) "هنرمند" else "Artist"}: ${track.artist}", color = TextSecondary, fontSize = 13.sp)
                    Text("${if (isFa) "آلبوم" else "Album"}: ${track.album}", color = TextSecondary, fontSize = 13.sp)
                    Text(
                        "${if (isFa) "کیفیت" else "Bitrate"}: ${if (track.bitrate > 0) "${track.bitrate} kbps" else "Lossless Stream"} • ${track.durationFormatted}",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showAudioDetailsDialog = false
                    onEditMetadata(track)
                    onDismiss()
                }) {
                    Icon(Icons.Default.Edit, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isFa) "ویرایش تگ‌ها" else "Edit Info", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAudioDetailsDialog = false }) {
                    Text(if (isFa) "بستن" else "Close", color = TextSecondary)
                }
            }
        )
    }

    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = Color(0xFFFF453A),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = destructiveLabelOverride ?: Localization.getString("delete_track_title", lang),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = Color.White)
                    )
                }
            },
            text = {
                Text(
                    text = Localization.getString("delete_track_confirm", lang),
                    style = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFFD1D1E0), lineHeight = 22.sp)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDeleteTrack(track)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF453A)),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(Localization.getString("delete", lang), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text(Localization.getString("cancel", lang), color = Color.White)
                }
            },
            containerColor = Color(0xFF141419),
            shape = RoundedCornerShape(24.dp)
        )
    }
}
