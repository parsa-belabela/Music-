package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.OnlineCacheHolder
import com.example.OnlineMusicRepository
import com.example.audio.AmbientPalette
import com.example.audio.AudioAnalysisData
import com.example.audio.ConnectedAudioDevice
import com.example.data.model.*
import com.example.data.model.RepeatMode as PlaybackRepeatMode
import com.example.ui.components.*
import com.example.ui.theme.AppleMusicCrimson
import com.example.ui.theme.LiquidMotion

enum class NowPlayingCenterView {
    ARTWORK_AND_HALO,
    LYRICS
}

/**
 * Exact Apple Music "Pure Liquid" (iOS 26) Full-Screen Now Playing & Synced Lyrics Stage:
 * - Zero Unicode emojis — 100% custom Apple SF-style vector icons
 * - Pull-to-dismiss top drag pill with real-time scale & corner morphing
 * - Physical Play/Pause artwork scale physics (1.0x playing w/ ambient shadow <-> 0.84x paused)
 * - Compact Apple Music Lyrics Header ([48dp Art] [Title / Artist] [Star] [...]) when Lyrics is open
 * - Exact Apple Music transport cluster (Rewind <<, Morphing Play/Pause, Fast-Forward >>)
 * - Water-Drop Scrubber + Reactive Volume Bar + Bottom 3-Icon Row (Lyrics, AirPlay/Bluetooth, Up Next)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NowPlayingScreen(
    playbackState: PlaybackState,
    palette: AmbientPalette,
    currentLyrics: List<LyricsLine>,
    appSettings: AppSettings,
    onCollapse: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenLyricsEditor: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenQueue: () -> Unit,
    onSelectVisualizerMode: (VisualizerMode) -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenMetadataEditor: (Track) -> Unit,
    modifier: Modifier = Modifier,
    connectedDevice: ConnectedAudioDevice? = null,
    onOpenAudioOutput: () -> Unit = {},
    autoMixEnabled: Boolean = false,
    onToggleAutoMix: () -> Unit = {},
    onShareSong: (Track) -> Unit = {},
    onPlaybackSpeedChange: (Float) -> Unit = {},
    audioProfile: TrackAudioProfile? = null,
    onCycleShuffleMode: () -> Unit = onToggleShuffle,
    onOpenHearingCalibration: () -> Unit = {},
    onOpenVipPaywall: (String?) -> Unit = {},
    onSelectNowPlayingStyle: (String) -> Unit = {},
    onUpdateTrackArtwork: (Track, String?) -> Unit = { _, _ -> },
    analysisDataProvider: () -> AudioAnalysisData = { AudioAnalysisData() },
    currentPositionProvider: () -> Long = { playbackState.currentPositionMs },
    loopStartMs: Long? = null,
    loopEndMs: Long? = null,
    onSetAbLoop: (Long?, Long?) -> Unit = { _, _ -> },
    onClearAbLoop: () -> Unit = {},
    onDownloadTrack: (Track) -> Unit = {},
    onToggleLikedPlaylist: (Track) -> Unit = {}
) {
    val context = LocalContext.current
    val track = playbackState.currentTrack ?: return
    val isFa = appSettings.language == AppLanguage.PERSIAN

    LaunchedEffect(Unit) { com.example.data.repository.LikedTracksStore.ensureInitialized(context) }
    val likedPlaylistTracks by com.example.data.repository.LikedTracksStore.likedTracksFlow.collectAsState()
    val isInLikedPlaylist = remember(likedPlaylistTracks, track.id) {
        val clean = track.id.removePrefix("online_")
        likedPlaylistTracks.any { it.id == track.id || it.id.removePrefix("online_") == clean }
    }

    val downloadingIds by OnlineCacheHolder.downloadingTrackIds.collectAsState()
    val downloadedIds by OnlineCacheHolder.downloadedTrackIds.collectAsState()
    val downloadProgressMap by OnlineCacheHolder.downloadProgressMap.collectAsState()

    val isOnlineTrack = track.id.startsWith("online_") || track.uri.startsWith("http")
    val isDownloadedToPhone = downloadedIds.contains(track.id) ||
        downloadedIds.contains(track.id.removePrefix("online_")) ||
        OnlineCacheHolder.isTrackCached(context, track.id) ||
        (!isOnlineTrack && !track.uri.startsWith("http"))
    val isDownloadingNow = downloadingIds.contains(track.id) ||
        downloadingIds.contains(track.id.removePrefix("online_"))
    val currentDownloadProgress = downloadProgressMap[track.id]
        ?: downloadProgressMap[track.id.removePrefix("online_")]
        ?: 0

    var centerView by remember { mutableStateOf(NowPlayingCenterView.ARTWORK_AND_HALO) }
    var isLyricsFullscreen by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showRadialMenu by remember { mutableStateOf(false) }
    var starBurstTrigger by remember { mutableIntStateOf(0) }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(centerView) {
        if (centerView != NowPlayingCenterView.LYRICS) {
            isLyricsFullscreen = false
        }
    }

    BackHandler(enabled = true) {
        when {
            showMoreMenu -> showMoreMenu = false
            showRadialMenu -> showRadialMenu = false
            centerView == NowPlayingCenterView.LYRICS && isLyricsFullscreen -> isLyricsFullscreen = false
            centerView == NowPlayingCenterView.LYRICS -> centerView = NowPlayingCenterView.ARTWORK_AND_HALO
            else -> onCollapse()
        }
    }

    // Pull-to-dismiss vertical drag physics
    var rawDragOffsetY by remember { mutableFloatStateOf(0f) }
    var isDraggingDown by remember { mutableStateOf(false) }
    val sheetOffsetY by animateFloatAsState(
        targetValue = if (isDraggingDown) rawDragOffsetY else 0f,
        animationSpec = LiquidMotion.fluid(),
        label = "nowPlayingSheetDragY"
    )
    val dismissProgress = (sheetOffsetY / 520f).coerceIn(0f, 1f)
    val sheetScale = 1f - (dismissProgress * 0.08f)
    val sheetCornerRadius = (dismissProgress * 32f).dp

    val triggerHaptic = {
        if (appSettings.hapticFeedbackEnabled) {
            try {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            } catch (_: Exception) {}
        }
    }

    val isPlaying = playbackState.isPlaying
    val isLyricsOpen = centerView == NowPlayingCenterView.LYRICS

    // Smooth 800ms crossfade palette extracted from artwork
    val coverPrimary by animateColorAsState(
        targetValue = palette.primary,
        animationSpec = tween(800, easing = FastOutSlowInEasing),
        label = "coverPrimary"
    )
    val coverSecondary by animateColorAsState(
        targetValue = palette.secondary,
        animationSpec = tween(800, easing = FastOutSlowInEasing),
        label = "coverSecondary"
    )
    val coverAccent by animateColorAsState(
        targetValue = palette.accent,
        animationSpec = tween(800, easing = FastOutSlowInEasing),
        label = "coverAccent"
    )

    val dynamicCoverPalette = remember(coverPrimary, coverSecondary, coverAccent, palette) {
        palette.copy(
            primary = coverPrimary,
            secondary = coverSecondary,
            accent = coverAccent,
            haloGlow = coverPrimary.copy(alpha = 0.55f)
        )
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {}
            onUpdateTrackArtwork(track, uri.toString())
        }
    }

    val waveformFloats = remember(audioProfile?.waveformEnvelope) {
        audioProfile?.waveformEnvelope
            ?.split(",")
            ?.mapNotNull { it.trim().toFloatOrNull() }
            ?.toFloatArray()
    }

    // Physical Play/Pause artwork scale physics (1.0x playing <-> 0.84x paused)
    val artworkScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.84f,
        animationSpec = if (isPlaying) LiquidMotion.bouncy() else LiquidMotion.fluid(),
        label = "ios26ArtworkScale"
    )
    val artworkShadowElevation by animateDpAsState(
        targetValue = if (isPlaying) 32.dp else 10.dp,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "ios26ArtworkShadow"
    )

    val bigCoverUrl = remember(track.id, track.artworkUri, track.artist) {
        track.coverBig?.takeIf { it.isNotBlank() }
            ?: OnlineMusicRepository.getBigCoverUrlForTrack(
                trackId = track.id,
                fallbackUrl = track.artworkUri,
                artistName = track.artist
            )
    }

    val dur = if (playbackState.durationMs > 1000L) {
        playbackState.durationMs
    } else if (track.durationMs > 0) {
        track.durationMs
    } else {
        1L
    }

    // Unified iOS 26 Pure Liquid Glass 3-Dot Action Sheet (Image 4 exact architecture)
    @Composable
    fun MoreOptionsGlassDropdown() {
        if (!showMoreMenu) return
        val actions = buildList {
            if (isOnlineTrack) {
                add(
                    GlassSheetAction(
                        id = "np_download",
                        title = when {
                            isDownloadingNow -> if (isFa) "در حال دانلود ($currentDownloadProgress%)" else "Downloading ($currentDownloadProgress%)"
                            isDownloadedToPhone -> if (isFa) "ذخیره شده روی دستگاه" else "Downloaded"
                            else -> if (isFa) "دانلود آهنگ" else "Download Song"
                        },
                        icon = { tint ->
                            Icon(
                                imageVector = if (isDownloadedToPhone) Icons.Default.Check else Icons.Default.Download,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(21.dp)
                            )
                        },
                        accentTint = if (isDownloadedToPhone) AppleMusicCrimson else null,
                        onClick = {
                            showMoreMenu = false
                            onDownloadTrack(track)
                        }
                    )
                )
            }
            add(
                GlassSheetAction(
                    id = "np_shuffle",
                    title = if (isFa) "پخش تصادفی (${if (playbackState.isShuffle) "روشن" else "خاموش"})"
                    else "Shuffle (${if (playbackState.isShuffle) "On" else "Off"})",
                    icon = { tint -> Icon(Icons.Default.Shuffle, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp)) },
                    accentTint = if (playbackState.isShuffle) AppleMusicCrimson else null,
                    onClick = {
                        showMoreMenu = false
                        onToggleShuffle()
                    }
                )
            )
            add(
                GlassSheetAction(
                    id = "np_repeat",
                    title = when (playbackState.repeatMode) {
                        PlaybackRepeatMode.ONE -> if (isFa) "تکرار یک آهنگ" else "Repeat One"
                        PlaybackRepeatMode.ALL -> if (isFa) "تکرار همه" else "Repeat All"
                        PlaybackRepeatMode.OFF -> if (isFa) "تکرار خاموش" else "Repeat Off"
                    },
                    icon = { tint ->
                        Icon(
                            if (playbackState.repeatMode == PlaybackRepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(21.dp)
                        )
                    },
                    accentTint = if (playbackState.repeatMode != PlaybackRepeatMode.OFF) AppleMusicCrimson else null,
                    onClick = {
                        showMoreMenu = false
                        onCycleRepeat()
                    }
                )
            )
            add(
                GlassSheetAction(
                    id = "np_automix",
                    title = if (isFa) "میکس خودکار AutoMix (${if (autoMixEnabled) "فعال" else "خاموش"})"
                    else "AutoMix (${if (autoMixEnabled) "On" else "Off"})",
                    icon = { tint -> AppleAutoMixInfinityIcon(tint = tint, size = 21.dp) },
                    accentTint = if (autoMixEnabled) AppleMusicCrimson else null,
                    onClick = {
                        showMoreMenu = false
                        onToggleAutoMix()
                    }
                )
            )
            add(
                GlassSheetAction(
                    id = "np_upload_cover",
                    title = if (isFa) "بارگذاری کاور دلخواه" else "Upload Custom Cover",
                    icon = { tint -> AppleUploadCoverIcon(tint = tint, size = 21.dp) },
                    onClick = {
                        showMoreMenu = false
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )
            )
            add(
                GlassSheetAction(
                    id = "np_share_card",
                    title = if (isFa) "اشتراک کارت متن آهنگ" else "Share Lyrics Card",
                    icon = { tint -> AppleShareLyricsCardIcon(tint = tint, size = 20.dp) },
                    onClick = {
                        showMoreMenu = false
                        onShareSong(track)
                    }
                )
            )
            add(
                GlassSheetAction(
                    id = "np_eq",
                    title = if (isFa) "جزئیات صوتی • اکولایزر" else "Audio Details • Equalizer",
                    icon = { tint -> AppleWaveformIcon(tint = tint, size = 21.dp) },
                    onClick = {
                        showMoreMenu = false
                        onOpenEqualizer()
                    }
                )
            )
            add(
                GlassSheetAction(
                    id = "np_speed",
                    title = if (isFa) "سرعت پخش (${appSettings.playbackSpeed}x)" else "Playback Speed (${appSettings.playbackSpeed}x)",
                    icon = { tint -> Icon(Icons.Default.Speed, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp)) },
                    onClick = {
                        showMoreMenu = false
                        val nextSpeed = when (appSettings.playbackSpeed) {
                            1.0f -> 1.25f
                            1.25f -> 1.5f
                            1.5f -> 2.0f
                            else -> 1.0f
                        }
                        onPlaybackSpeedChange(nextSpeed)
                    }
                )
            )
            add(
                GlassSheetAction(
                    id = "np_sleep",
                    title = if (isFa) "تایمر خواب" else "Sleep Timer",
                    icon = { tint -> AppleSleepMoonIcon(tint = tint, size = 20.dp) },
                    onClick = {
                        showMoreMenu = false
                        onOpenSleepTimer()
                    }
                )
            )
            add(
                GlassSheetAction(
                    id = "np_edit_meta",
                    title = if (isFa) "ویرایش اطلاعات آهنگ" else "Edit Metadata",
                    icon = { tint -> Icon(Icons.Default.Edit, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) },
                    isDividerBefore = true,
                    onClick = {
                        showMoreMenu = false
                        onOpenMetadataEditor(track)
                    }
                )
            )
        }

        LiquidGlassActionSheet(
            title = track.title,
            subtitle = track.artist,
            artworkUri = track.artworkUri,
            accentColor = if (palette.isMonochrome) AppleMusicCrimson else palette.primary,
            isFavorite = track.isFavorite,
            onToggleFavorite = { onToggleFavorite(track) },
            actions = actions,
            onDismiss = { showMoreMenu = false },
            trackIdForArtwork = track.id
        )
    }

    // Keep Now Playing media player in canonical Apple Music LTR geometry (matching reference screens 2 & 3)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = sheetOffsetY
                    scaleX = sheetScale
                    scaleY = sheetScale
                }
                .clip(RoundedCornerShape(sheetCornerRadius))
                .background(Color.Black)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("now_playing_screen")
        ) {
            // 4-Orb Dynamic Apple Music Live Mesh Background
            CinematicAtmosphereBackground(
                track = track,
                palette = dynamicCoverPalette,
                analysisDataProvider = analysisDataProvider,
                glowStrength = 1.0f
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // 1. Top Pull-to-Dismiss Grabber Pill
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = { isDraggingDown = true },
                                onVerticalDrag = { _, dragAmount ->
                                    rawDragOffsetY = (rawDragOffsetY + dragAmount).coerceAtLeast(0f)
                                },
                                onDragEnd = {
                                    val shouldDismiss = rawDragOffsetY > 165f
                                    isDraggingDown = false
                                    rawDragOffsetY = 0f
                                    if (shouldDismiss) {
                                        triggerHaptic()
                                        onCollapse()
                                    }
                                },
                                onDragCancel = {
                                    isDraggingDown = false
                                    rawDragOffsetY = 0f
                                }
                            )
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            triggerHaptic()
                            onCollapse()
                        }
                        .padding(top = 6.dp, bottom = 10.dp)
                        .testTag("collapse_now_playing_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.36f))
                    )
                }

                // 2. Compact Lyrics Header Bar (EXACT Screen 3 of Reference Mockup when Lyrics is Open!)
                AnimatedVisibility(
                    visible = isLyricsOpen,
                    enter = fadeIn(tween(240)) + expandVertically(animationSpec = LiquidMotion.fluid()),
                    exit = fadeOut(tween(180)) + shrinkVertically(animationSpec = LiquidMotion.fluid())
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .shadow(10.dp, RoundedCornerShape(10.dp))
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    triggerHaptic()
                                    centerView = NowPlayingCenterView.ARTWORK_AND_HALO
                                }
                        ) {
                            if (bigCoverUrl.isNotBlank()) {
                                val req = com.example.rememberAuraCoverRequest(
                                    trackId = track.id,
                                    coverUrl = bigCoverUrl,
                                    isLarge = false
                                )
                                AsyncImage(
                                    model = req,
                                    contentDescription = track.title,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                MusicArtworkPlaceholder(
                                    title = track.title,
                                    artist = track.artist,
                                    trackId = track.id,
                                    palette = dynamicCoverPalette,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.5.sp,
                                    textDirection = TextDirection.Content
                                ),
                                maxLines = 1,
                                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                            )
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = Color.White.copy(alpha = 0.68f),
                                    fontSize = 13.sp,
                                    textDirection = TextDirection.Content
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        SpotifyAddLikedCircleButton(
                            isLiked = isInLikedPlaylist,
                            onClick = {
                                triggerHaptic()
                                onToggleLikedPlaylist(track)
                            },
                            size = 34.dp
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        LiquidGlassSpringIconButton(
                            onClick = {
                                triggerHaptic()
                                if (!track.isFavorite) starBurstTrigger++
                                onToggleFavorite(track)
                            },
                            size = 34.dp
                        ) {
                            AppleStarFavoriteIcon(
                                isFavorite = track.isFavorite,
                                burstTrigger = starBurstTrigger,
                                activeTint = Color.White,
                                size = 18.dp
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Box {
                            LiquidGlassSpringIconButton(
                                onClick = {
                                    triggerHaptic()
                                    showMoreMenu = true
                                },
                                size = 34.dp
                            ) {
                                AppleMoreEllipsisIcon(tint = Color.White, size = 16.dp)
                            }
                            MoreOptionsGlassDropdown()
                        }
                    }
                }

                // 3. Center Stage: Hero Artwork OR Progressive Depth-of-Field Time-Synced Lyrics
                Crossfade(
                    targetState = centerView,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    label = "nowPlayingStageCrossfade"
                ) { stage ->
                    when (stage) {
                        NowPlayingCenterView.LYRICS -> {
                            LyricsView(
                                lyrics = currentLyrics,
                                currentPositionProvider = currentPositionProvider,
                                displayMode = appSettings.lyricsDisplayMode,
                                palette = dynamicCoverPalette,
                                onSeekTo = onSeekTo,
                                onOpenEditor = onOpenLyricsEditor,
                                enableWordHighlight = appSettings.lyricsKaraokeWordHighlight,
                                baseFontSize = appSettings.lyricsFontSize,
                                activeTrackId = track.id,
                                activeTrack = track,
                                isFullscreen = isLyricsFullscreen,
                                onToggleFullscreen = { isLyricsFullscreen = !isLyricsFullscreen },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        NowPlayingCenterView.ARTWORK_AND_HALO -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                val artworkShape = RoundedCornerShape(16.dp)
                                val shadowTint = if (dynamicCoverPalette.isMonochrome) {
                                    Color.Black
                                } else {
                                    dynamicCoverPalette.primary
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .graphicsLayer {
                                            scaleX = artworkScale
                                            scaleY = artworkScale
                                        }
                                        .shadow(
                                            elevation = artworkShadowElevation,
                                            shape = artworkShape,
                                            spotColor = shadowTint.copy(alpha = 0.72f),
                                            ambientColor = Color.Black.copy(alpha = 0.85f)
                                        )
                                        .clip(artworkShape)
                                        .background(Color(0xFF141418))
                                        .border(
                                            width = 0.8.dp,
                                            brush = Brush.verticalGradient(
                                                listOf(
                                                    Color.White.copy(alpha = 0.30f),
                                                    Color.White.copy(alpha = 0.05f),
                                                    Color.Transparent
                                                )
                                            ),
                                            shape = artworkShape
                                        )
                                        .pointerInput(track.id) {
                                            detectTapGestures(
                                                onDoubleTap = {
                                                    triggerHaptic()
                                                    if (!track.isFavorite) starBurstTrigger++
                                                    onToggleFavorite(track)
                                                },
                                                onLongPress = {
                                                    triggerHaptic()
                                                    showRadialMenu = true
                                                }
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (bigCoverUrl.isNotBlank()) {
                                        val highResRequest = com.example.rememberAuraCoverRequest(
                                            trackId = track.id,
                                            coverUrl = bigCoverUrl,
                                            isLarge = true
                                        )
                                        AsyncImage(
                                            model = highResRequest,
                                            contentDescription = track.title,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        MusicArtworkPlaceholder(
                                            title = track.title,
                                            artist = track.artist,
                                            trackId = track.id,
                                            palette = dynamicCoverPalette,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Bottom Apple Music Controls Architecture (slides away completely in Fullscreen Lyrics!)
                AnimatedVisibility(
                    visible = !(isLyricsOpen && isLyricsFullscreen),
                    enter = fadeIn(tween(240)) + expandVertically(animationSpec = LiquidMotion.fluid()),
                    exit = fadeOut(tween(180)) + shrinkVertically(animationSpec = LiquidMotion.fluid())
                ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isLyricsOpen) 10.dp else 14.dp)
                ) {
                    // Metadata Row (Hidden when Lyrics is open because Compact Header displays it!)
                    AnimatedVisibility(
                        visible = !isLyricsOpen,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        fontSize = 21.sp,
                                        letterSpacing = (-0.3).sp,
                                        textDirection = TextDirection.Content
                                    ),
                                    maxLines = 1,
                                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        color = Color.White.copy(alpha = 0.66f),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Normal,
                                        textDirection = TextDirection.Content
                                    ),
                                    maxLines = 1,
                                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                                )
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            // Spotify-style Add to My Liked Music (+) -> Green Checkmark Circle
                            SpotifyAddLikedCircleButton(
                                isLiked = isInLikedPlaylist,
                                onClick = {
                                    triggerHaptic()
                                    onToggleLikedPlaylist(track)
                                },
                                size = 36.dp,
                                modifier = Modifier.testTag("spotify_i_liked_button")
                            )

                            Spacer(modifier = Modifier.width(8.dp))

                            // Circular Glass Favorite Star Button (Separate Favorites list)
                            LiquidGlassSpringIconButton(
                                onClick = {
                                    triggerHaptic()
                                    if (!track.isFavorite) starBurstTrigger++
                                    onToggleFavorite(track)
                                },
                                size = 36.dp,
                                tintColor = if (track.isFavorite) AppleMusicCrimson else Color.Transparent,
                                isActive = track.isFavorite,
                                modifier = Modifier.testTag("favorite_star_button")
                            ) {
                                AppleStarFavoriteIcon(
                                    isFavorite = track.isFavorite,
                                    burstTrigger = starBurstTrigger,
                                    activeTint = Color.White,
                                    inactiveTint = Color.White.copy(alpha = 0.85f),
                                    size = 19.dp
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            // Circular Glass "..." More Orb
                            Box {
                                LiquidGlassSpringIconButton(
                                    onClick = {
                                        triggerHaptic()
                                        showMoreMenu = true
                                    },
                                    size = 36.dp
                                ) {
                                    AppleMoreEllipsisIcon(tint = Color.White, size = 18.dp)
                                }
                                MoreOptionsGlassDropdown()
                            }
                        }
                    }

                    // Water-Drop Scrubber Bar (Clean elapsed left & -remaining right, NO bitrate badge)
                    LiquidGlassProgressBar(
                        currentPositionProvider = currentPositionProvider,
                        durationMs = dur,
                        palette = dynamicCoverPalette,
                        analysisDataProvider = analysisDataProvider,
                        onSeekTo = onSeekTo,
                        waveformEnvelope = waveformFloats,
                        loopStartMs = loopStartMs,
                        loopEndMs = loopEndMs,
                        qualityBadgeText = null,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Full Transport Cluster: Shuffle • Rewind << • Play/Pause • Fast-Forward >> • Repeat
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = if (isLyricsOpen) 0.dp else 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TactileTransportTouchButton(
                            onClick = {
                                triggerHaptic()
                                onToggleShuffle()
                            },
                            size = 44.dp,
                            highlightBackground = playbackState.isShuffle,
                            modifier = Modifier.testTag("now_playing_shuffle_button")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Shuffle,
                                    contentDescription = "Shuffle",
                                    tint = if (playbackState.isShuffle) Color.White else Color.White.copy(alpha = 0.56f),
                                    modifier = Modifier.size(22.dp)
                                )
                                if (playbackState.isShuffle) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(4.dp)
                                            .clip(CircleShape)
                                            .background(Color.White)
                                    )
                                }
                            }
                        }

                        TactileTransportTouchButton(
                            onClick = {
                                triggerHaptic()
                                onPrevious()
                            },
                            size = 54.dp
                        ) {
                            AppleRewindIcon(tint = Color.White, size = 32.dp)
                        }

                        TactileTransportTouchButton(
                            onClick = {
                                triggerHaptic()
                                onTogglePlay()
                            },
                            size = 66.dp,
                            modifier = Modifier.testTag("play_pause_button")
                        ) {
                            ApplePlayPauseMorphIcon(
                                isPlaying = isPlaying,
                                tint = Color.White,
                                size = 44.dp
                            )
                        }

                        TactileTransportTouchButton(
                            onClick = {
                                triggerHaptic()
                                onNext()
                            },
                            size = 54.dp
                        ) {
                            AppleFastForwardIcon(tint = Color.White, size = 32.dp)
                        }

                        val isRepeatActive = playbackState.repeatMode != PlaybackRepeatMode.OFF
                        TactileTransportTouchButton(
                            onClick = {
                                triggerHaptic()
                                onCycleRepeat()
                            },
                            size = 44.dp,
                            highlightBackground = isRepeatActive,
                            modifier = Modifier.testTag("now_playing_repeat_button")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (playbackState.repeatMode == PlaybackRepeatMode.ONE) {
                                        Icons.Default.RepeatOne
                                    } else {
                                        Icons.Default.Repeat
                                    },
                                    contentDescription = "Repeat",
                                    tint = if (isRepeatActive) Color.White else Color.White.copy(alpha = 0.56f),
                                    modifier = Modifier.size(22.dp)
                                )
                                if (isRepeatActive) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(4.dp)
                                            .clip(CircleShape)
                                            .background(Color.White)
                                    )
                                }
                            }
                        }
                    }

                    // Reactive Apple Volume Slider (hidden in Lyrics mode to maximize lyrics canvas, visible in Artwork mode)
                    AnimatedVisibility(
                        visible = !isLyricsOpen,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        LiquidGlassVolumeControl(
                            palette = dynamicCoverPalette,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Bottom 3-Icon Action Row: Lyrics (with tiny label) • Share Song • Up Next Queue
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left: Time-Synced Lyrics Toggle + tiny "Lyrics" label underneath
                        TactileTransportTouchButton(
                            onClick = {
                                triggerHaptic()
                                centerView = if (isLyricsOpen) {
                                    NowPlayingCenterView.ARTWORK_AND_HALO
                                } else {
                                    NowPlayingCenterView.LYRICS
                                }
                            },
                            size = 52.dp,
                            highlightBackground = isLyricsOpen,
                            modifier = Modifier.testTag("top_lyrics_toggle_button")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                AppleLyricsQuoteIcon(
                                    isActive = isLyricsOpen,
                                    tint = if (isLyricsOpen) Color.White else Color.White.copy(alpha = 0.68f),
                                    size = 21.dp
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (isFa) "لیریک" else "Lyrics",
                                    color = if (isLyricsOpen) Color.White else Color.White.copy(alpha = 0.62f),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    lineHeight = 10.sp
                                )
                            }
                        }

                        // Center: Share Current Song (replaces AirPlay/AirDrop)
                        TactileTransportTouchButton(
                            onClick = {
                                triggerHaptic()
                                onShareSong(track)
                            },
                            size = 48.dp,
                            modifier = Modifier.testTag("now_playing_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.IosShare,
                                contentDescription = if (isFa) "اشتراک‌گذاری آهنگ" else "Share Song",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(23.dp)
                            )
                        }

                        // Right: Up Next / Queue List (+ crimson AutoMix dot if enabled)
                        TactileTransportTouchButton(
                            onClick = {
                                triggerHaptic()
                                onOpenQueue()
                            },
                            size = 48.dp,
                            modifier = Modifier.testTag("open_queue_button")
                        ) {
                            AppleUpNextQueueIcon(
                                autoMixEnabled = autoMixEnabled,
                                tint = Color.White.copy(alpha = 0.68f),
                                accentColor = AppleMusicCrimson,
                                size = 23.dp
                            )
                        }
                    }
                }
                }
            }

            if (showRadialMenu) {
                RadialActionMenu(
                    track = track,
                    palette = dynamicCoverPalette,
                    hapticEnabled = appSettings.hapticFeedbackEnabled,
                    onDismiss = { showRadialMenu = false },
                    onPlayNext = { onNext() },
                    onAddToQueue = { onOpenQueue() },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onAddToPlaylist = { onOpenMetadataEditor(track) },
                    onShare = { onShareSong(track) }
                )
            }

            if (appSettings.developerModeEnabled) {
                DeveloperHud(
                    analysisDataProvider = analysisDataProvider,
                    playbackState = playbackState,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 80.dp, start = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun TactileTransportTouchButton(
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp = 52.dp,
    highlightBackground: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.84f else 1.0f,
        animationSpec = LiquidMotion.bouncy(),
        label = "transportScale"
    )
    val rippleAlpha by animateFloatAsState(
        targetValue = if (isPressed) 0.22f else if (highlightBackground) 0.16f else 0f,
        animationSpec = tween(140),
        label = "transportFlash"
    )

    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = rippleAlpha))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * Spotify-style circular Add-to-Liked-Songs (+) button:
 * - Unliked: circular frosted glass ring with crisp white '+' in center
 * - Liked: elastic spring bounce + smooth rotation morph into Spotify green (#1ED760)
 *   filled circle with a crisp dark checkmark (✓)
 */
@Composable
private fun SpotifyAddLikedCircleButton(
    isLiked: Boolean,
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val spotifyGreen = Color(0xFF1ED760)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val bounceScale = remember { Animatable(1f) }
    LaunchedEffect(isLiked) {
        if (isLiked) {
            bounceScale.snapTo(0.72f)
            bounceScale.animateTo(
                targetValue = 1.18f,
                animationSpec = spring(dampingRatio = 0.48f, stiffness = 620f)
            )
            bounceScale.animateTo(
                targetValue = 1.0f,
                animationSpec = LiquidMotion.iosPill()
            )
        } else {
            bounceScale.snapTo(0.86f)
            bounceScale.animateTo(1.0f, animationSpec = LiquidMotion.iosTap())
        }
    }

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.85f else 1.0f,
        animationSpec = LiquidMotion.iosTap(),
        label = "spotifyLikePress"
    )
    val bgColor by animateColorAsState(
        targetValue = if (isLiked) spotifyGreen else Color.White.copy(alpha = 0.12f),
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "spotifyLikeBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isLiked) spotifyGreen else Color.White.copy(alpha = 0.62f),
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "spotifyLikeBorder"
    )

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val combined = pressScale * bounceScale.value
                scaleX = combined
                scaleY = combined
            }
            .shadow(
                elevation = if (isLiked) 14.dp else 0.dp,
                shape = CircleShape,
                spotColor = spotifyGreen.copy(alpha = 0.65f),
                ambientColor = spotifyGreen.copy(alpha = 0.45f)
            )
            .clip(CircleShape)
            .background(bgColor)
            .border(
                width = if (isLiked) 0.dp else 1.5.dp,
                color = borderColor,
                shape = CircleShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = isLiked,
            transitionSpec = {
                (scaleIn(initialScale = 0.45f, animationSpec = LiquidMotion.bouncy()) + fadeIn(tween(150))) togetherWith
                    (scaleOut(targetScale = 0.45f, animationSpec = tween(120)) + fadeOut(tween(120)))
            },
            label = "spotifyLikeIconMorph"
        ) { liked ->
            Icon(
                imageVector = if (liked) Icons.Default.Check else Icons.Default.Add,
                contentDescription = if (liked) "In My Liked Music" else "Add to My Liked Music",
                tint = if (liked) Color(0xFF07120A) else Color.White,
                modifier = Modifier.size(if (liked) (size * 0.56f) else (size * 0.54f))
            )
        }
    }
}

