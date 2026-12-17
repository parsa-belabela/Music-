package com.example.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.audio.AmbientPalette
import com.example.audio.AudioAnalysisData
import com.example.audio.ConnectedAudioDevice
import com.example.data.model.*
import com.example.data.model.RepeatMode as PlaybackRepeatMode
import com.example.data.repository.LikedTracksStore
import com.example.rememberAuraCoverRequest
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class NowPlayingCenterView {
    ARTWORK_AND_HALO,
    LYRICS
}

/**
 * Flagship Liquid Glass Now Playing Screen matching Reference Screenshot 3 & Aura Master Prompt:
 * - Living cover-derived aurora mesh backdrop with silk waves & bokeh
 * - Top bar: circular glass `<` Back button, centered "Aura / NOW PLAYING", circular glass DSP/Waveform button
 * - Large centered rounded square album art with 1px specular rim & soft shadow
 * - Track title + artist + 3 circular Liquid Glass actions: Favorite Star, Add to Liked (+ -> green ✓),
 *   and `...` More Menu STRICTLY limited to ONLY 3 items: Sleep Timer, Share Track, Add to Playlist
 * - Glowing Liquid Glass progress scrubber with orb thumb & elapsed/remaining timestamps
 * - Sculpted Liquid Glass Playback Control Deck with upward circular crown cradling Play/Pause orb
 *   + integrated real system Volume Slider row inside the same glass card
 * - Bottom Frosted Glass Dock split side-by-side:
 *   Left = Lyrics preview (2 live synced lines) + explicit Expand to Full-Screen Lyrics button + "Share Lyric Card" pill
 *   Right = "Next Up" header + compact frosted "Next:" preview card opening the rebuilt QueueSheet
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
    playlists: List<Playlist> = emptyList(),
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
    onAddTrackToPlaylist: (Playlist, Track) -> Unit = { _, _ -> },
    onCreatePlaylistWithTrack: (String, Track) -> Unit = { _, _ -> },
    onToggleLikedPlaylist: (Track) -> Unit = {}
) {
    val context = LocalContext.current
    val track = playbackState.currentTrack ?: return
    val isFa = appSettings.language == AppLanguage.PERSIAN
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { LikedTracksStore.ensureInitialized(context) }
    val likedPlaylistTracks by LikedTracksStore.likedTracksFlow.collectAsState()
    val isInLikedPlaylist = remember(likedPlaylistTracks, track.id) {
        val clean = track.id.removePrefix("online_")
        likedPlaylistTracks.any { it.id == track.id || it.id.removePrefix("online_") == clean }
    }

    var isFullScreenLyricsOpen by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showPlaylistPicker by remember { mutableStateOf(false) }

    // Live position synced at ~60ms for silky scrubber + live synced 2-line lyric preview
    val latestPosProvider by rememberUpdatedState(currentPositionProvider)
    var livePositionMs by remember(track.id) { mutableLongStateOf(latestPosProvider()) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(track.id, playbackState.status) {
        while (isActive) {
            if (!isScrubbing) {
                livePositionMs = latestPosProvider()
            }
            delay(80L)
        }
    }

    val effectiveDuration = (if (playbackState.durationMs > 1000L) playbackState.durationMs else track.durationMs)
        .coerceAtLeast(1000L)
    val displayPositionMs = if (isScrubbing) scrubPositionMs else livePositionMs.coerceIn(0L, effectiveDuration)
    val progressFraction = (displayPositionMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)

    // Real system Media Volume (AudioManager.STREAM_MUSIC) synced with hardware volume keys
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember(audioManager) { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volumeFraction by remember {
        mutableFloatStateOf(
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat()
        )
    }

    DisposableEffect(context, audioManager) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val vol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                volumeFraction = (vol.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
            }
        }
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        runCatching { context.registerReceiver(receiver, filter) }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    BackHandler(enabled = true) {
        when {
            showPlaylistPicker -> showPlaylistPicker = false
            showMoreMenu -> showMoreMenu = false
            isFullScreenLyricsOpen -> isFullScreenLyricsOpen = false
            else -> onCollapse()
        }
    }

    // Pull-to-dismiss vertical drag physics
    var rawDragOffsetY by remember { mutableFloatStateOf(0f) }
    var isDraggingDown by remember { mutableStateOf(false) }
    val sheetOffsetY by animateFloatAsState(
        targetValue = if (isDraggingDown) rawDragOffsetY else 0f,
        animationSpec = LiquidMotion.fluid(),
        label = "nowPlayingDragY"
    )
    val dismissProgress = (sheetOffsetY / 520f).coerceIn(0f, 1f)
    val sheetScale = 1f - (dismissProgress * 0.06f)
    val sheetCornerRadius = (dismissProgress * 30f).dp

    val triggerHaptic = {
        if (appSettings.hapticFeedbackEnabled) {
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }
    }

    val isPlaying = playbackState.isPlaying
    val artworkScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.94f,
        animationSpec = LiquidMotion.fluid(),
        label = "npArtworkScale"
    )

    // Determine Next Up track from active queue
    val nextUpTrack = remember(playbackState.queue, playbackState.queueIndex, track.id) {
        val q = playbackState.queue
        if (q.size <= 1) null
        else {
            val curIdx = q.indexOfFirst { it.id == track.id }.takeIf { it >= 0 } ?: playbackState.queueIndex
            val nextIdx = (curIdx + 1) % q.size
            q.getOrNull(nextIdx)?.takeIf { it.id != track.id }
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = sheetOffsetY.coerceAtLeast(0f)
                    scaleX = sheetScale
                    scaleY = sheetScale
                }
                .clip(RoundedCornerShape(topStart = sheetCornerRadius, topEnd = sheetCornerRadius))
                .pointerInput(isFullScreenLyricsOpen) {
                    if (!isFullScreenLyricsOpen) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                isDraggingDown = true
                                rawDragOffsetY = 0f
                            },
                            onVerticalDrag = { _, dragAmount ->
                                rawDragOffsetY = (rawDragOffsetY + dragAmount).coerceAtLeast(0f)
                            },
                            onDragEnd = {
                                if (rawDragOffsetY > 190f) {
                                    onCollapse()
                                }
                                isDraggingDown = false
                                rawDragOffsetY = 0f
                            },
                            onDragCancel = {
                                isDraggingDown = false
                                rawDragOffsetY = 0f
                            }
                        )
                    }
                }
        ) {
            // 1. Living Cover-Derived Ambient Aurora Mesh with silk ribbons & bokeh
            CinematicAtmosphereBackground(
                track = track,
                palette = palette,
                analysisDataProvider = analysisDataProvider,
                glowStrength = 1.0f,
                modifier = Modifier.fillMaxSize()
            )

            // 2. Main Now Playing Layout (Matches Screenshot 3 Proportions & Hierarchy)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                val availableHeight = maxHeight
                val artSize = (availableHeight * 0.34f).coerceIn(210.dp, 320.dp)

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // --- TOP BAR: Circular Glass Back | "Aura / NOW PLAYING" | Circular Glass DSP/EQ ---
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        LiquidGlassCircleButton(
                            onClick = {
                                triggerHaptic()
                                onCollapse()
                            },
                            contentDescription = if (isFa) "بازگشت" else "Back",
                            testTag = "np_back_button"
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Aura",
                                color = Color.White,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 21.sp,
                                letterSpacing = (-0.3).sp
                            )
                            Text(
                                text = if (isFa) "در حال پخش" else "NOW PLAYING",
                                color = Color.White.copy(alpha = 0.68f),
                                fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 10.5.sp,
                                letterSpacing = if (isFa) 0.sp else 1.8.sp
                            )
                        }

                        LiquidGlassCircleButton(
                            onClick = {
                                triggerHaptic()
                                onOpenEqualizer()
                            },
                            contentDescription = if (isFa) "اکولایزر" else "Equalizer",
                            testTag = "np_eq_button"
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(0.55f))

                    // --- LARGE CENTERED ROUNDED SQUARE ALBUM ARTWORK ---
                    val hasLocalArt = !track.artworkUri.isNullOrBlank() &&
                        !track.artworkUri.startsWith("http", ignoreCase = true)
                    val coverRequest = rememberAuraCoverRequest(
                        trackId = track.id,
                        coverUrl = track.artworkUri.orEmpty(),
                        isLarge = true,
                        targetWidthPx = 768,
                        targetHeightPx = 768
                    )
                    Box(
                        modifier = Modifier
                            .size(artSize)
                            .graphicsLayer {
                                scaleX = artworkScale
                                scaleY = artworkScale
                            }
                            .shadow(
                                elevation = 28.dp,
                                shape = RoundedCornerShape(22.dp),
                                ambientColor = Color.Black.copy(alpha = 0.65f),
                                spotColor = palette.vibrantAccent.copy(alpha = 0.42f)
                            )
                            .clip(RoundedCornerShape(22.dp))
                            .border(
                                width = 1.dp,
                                brush = Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.44f),
                                        Color.White.copy(alpha = 0.12f),
                                        Color.White.copy(alpha = 0.24f)
                                    )
                                ),
                                shape = RoundedCornerShape(22.dp)
                            )
                            .testTag("np_album_artwork"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (hasLocalArt) {
                            AsyncImage(
                                model = coverRequest,
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            com.example.ui.components.MusicArtworkPlaceholder(
                                title = track.title,
                                artist = track.artist,
                                trackId = track.id,
                                palette = palette,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(0.45f))

                    // --- TRACK METADATA + 3 CIRCULAR LIQUID GLASS ACTION BUTTONS (Star | + Liked | ...) ---
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = track.title,
                                color = Color.White,
                                fontFamily = dualScriptFontFamily(track.title),
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp,
                                maxLines = 1,
                                style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Content),
                                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = track.artist,
                                color = Color.White.copy(alpha = 0.74f),
                                fontFamily = dualScriptFontFamily(track.artist),
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content)
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 1. Favorite Star Button
                            val starScale by animateFloatAsState(
                                targetValue = if (track.isFavorite) 1.12f else 1f,
                                animationSpec = LiquidMotion.bouncy(),
                                label = "npStarScale"
                            )
                            LiquidGlassCircleButton(
                                size = 40.dp,
                                onClick = {
                                    triggerHaptic()
                                    onToggleFavorite(track)
                                },
                                contentDescription = if (isFa) "علاقه‌مندی" else "Favorite",
                                testTag = "np_favorite_button"
                            ) {
                                Icon(
                                    imageVector = if (track.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                    contentDescription = null,
                                    tint = if (track.isFavorite) Color(0xFFFFD60A) else Color.White,
                                    modifier = Modifier
                                        .size(21.dp)
                                        .graphicsLayer {
                                            scaleX = starScale
                                            scaleY = starScale
                                        }
                                )
                            }

                            // 2. Add to "My Liked Music" (+ morphing smoothly to Spotify Green Checkmark)
                            val likedBg by animateColorAsState(
                                targetValue = if (isInLikedPlaylist) Color(0xFF1DB954) else Color.Transparent,
                                animationSpec = tween(280),
                                label = "npLikedBg"
                            )
                            val likedScale by animateFloatAsState(
                                targetValue = if (isInLikedPlaylist) 1.08f else 1.0f,
                                animationSpec = LiquidMotion.bouncy(),
                                label = "npLikedScale"
                            )
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(40.dp)
                                    .graphicsLayer {
                                        scaleX = likedScale
                                        scaleY = likedScale
                                    }
                                    .iosTouchFlex(pressedScale = 0.92f)
                                    .then(
                                        if (isInLikedPlaylist) {
                                            Modifier
                                                .clip(CircleShape)
                                                .background(likedBg)
                                                .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                                        } else {
                                            Modifier.liquidGlass(
                                                shape = CircleShape,
                                                thickness = GlassThickness.THIN,
                                                borderWidth = 1.dp,
                                                accentColor = Color.White.copy(alpha = 0.35f)
                                            )
                                        }
                                    )
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        triggerHaptic()
                                        onToggleLikedPlaylist(track)
                                    }
                                    .testTag("np_liked_playlist_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                AnimatedContent(
                                    targetState = isInLikedPlaylist,
                                    transitionSpec = {
                                        (scaleIn(LiquidMotion.bouncy()) + fadeIn(tween(180)))
                                            .togetherWith(scaleOut(tween(140)) + fadeOut(tween(140)))
                                    },
                                    label = "npLikedIconMorph"
                                ) { liked ->
                                    Icon(
                                        imageVector = if (liked) Icons.Rounded.Check else Icons.Rounded.Add,
                                        contentDescription = if (liked) "In My Liked Music" else "Add to My Liked Music",
                                        tint = Color.White,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }

                            // 3. `...` More Menu (STRICTLY 3 Options Only: Sleep Timer, Share Track, Add to Playlist)
                            Box {
                                LiquidGlassCircleButton(
                                    size = 40.dp,
                                    onClick = {
                                        triggerHaptic()
                                        showMoreMenu = true
                                    },
                                    contentDescription = if (isFa) "گزینه‌های بیشتر" else "More options",
                                    testTag = "np_more_menu_button"
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreHoriz,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }

                                DropdownMenu(
                                    expanded = showMoreMenu,
                                    onDismissRequest = { showMoreMenu = false },
                                    modifier = Modifier
                                        .widthIn(min = 210.dp)
                                        .background(
                                            color = Color(0xE6101D22),
                                            shape = RoundedCornerShape(18.dp)
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = Color.White.copy(alpha = 0.22f),
                                            shape = RoundedCornerShape(18.dp)
                                        )
                                ) {
                                    // Option 1: Sleep Timer
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (isFa) "تایمر خواب" else "Sleep Timer",
                                                color = Color.White,
                                                fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                                                fontWeight = FontWeight.Medium
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Bedtime,
                                                contentDescription = null,
                                                tint = palette.vibrantAccent
                                            )
                                        },
                                        onClick = {
                                            showMoreMenu = false
                                            onOpenSleepTimer()
                                        },
                                        modifier = Modifier.testTag("np_menu_sleep_timer")
                                    )

                                    // Option 2: Share Track
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (isFa) "اشتراک‌گذاری آهنگ" else "Share Track",
                                                color = Color.White,
                                                fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                                                fontWeight = FontWeight.Medium
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.IosShare,
                                                contentDescription = null,
                                                tint = Color.White
                                            )
                                        },
                                        onClick = {
                                            showMoreMenu = false
                                            onShareSong(track)
                                        },
                                        modifier = Modifier.testTag("np_menu_share_track")
                                    )

                                    // Option 3: Add to Playlist
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (isFa) "افزودن به پلی‌لیست" else "Add to Playlist",
                                                color = Color.White,
                                                fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                                                fontWeight = FontWeight.Medium
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                                contentDescription = null,
                                                tint = Color.White
                                            )
                                        },
                                        onClick = {
                                            showMoreMenu = false
                                            showPlaylistPicker = true
                                        },
                                        modifier = Modifier.testTag("np_menu_add_to_playlist")
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // --- GLOWING LIQUID GLASS PROGRESS SCRUBBER ---
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp)
                    ) {
                        LiquidGlassOrbSlider(
                            value = progressFraction,
                            accentColor = palette.vibrantAccent,
                            onValueChange = { fraction ->
                                isScrubbing = true
                                scrubPositionMs = (fraction * effectiveDuration).toLong()
                            },
                            onValueChangeFinished = {
                                val target = scrubPositionMs
                                isScrubbing = false
                                livePositionMs = target
                                onSeekTo(target)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                                .testTag("np_progress_scrubber")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatClockTime(displayPositionMs),
                                color = Color.White.copy(alpha = 0.68f),
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            val remainingMs = (effectiveDuration - displayPositionMs).coerceAtLeast(0L)
                            Text(
                                text = "-${formatClockTime(remainingMs)}",
                                color = Color.White.copy(alpha = 0.68f),
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // --- SCULPTED LIQUID GLASS PLAYBACK CONTROL DECK WITH CROWN + INTEGRATED VOLUME SLIDER ---
                    val deckShape = remember {
                        SculptedCrownDeckShape(
                            cornerRadius = 26.dp,
                            crownRise = 18.dp,
                            crownHalfWidth = 54.dp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .shadow(
                                elevation = 22.dp,
                                shape = deckShape,
                                ambientColor = Color.Black.copy(alpha = 0.55f),
                                spotColor = palette.vibrantAccent.copy(alpha = 0.28f)
                            )
                            .liquidGlass(
                                shape = deckShape,
                                thickness = GlassThickness.REGULAR,
                                tintColor = palette.mutedMid,
                                tintAlpha = 0.30f,
                                borderWidth = 1.dp,
                                accentColor = Color.White.copy(alpha = 0.40f)
                            )
                            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp)
                            .testTag("np_sculpted_control_deck")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Top Transport Row: Shuffle | Prev | [Crown Play/Pause Orb] | Next | Repeat
                            // Dedicated crisp 120Hz Animatable micro-animations for every control
                            val shuffleScale = remember { Animatable(1f) }
                            val shuffleRotation = remember { Animatable(0f) }
                            val prevNudgeX = remember { Animatable(0f) }
                            val prevScale = remember { Animatable(1f) }
                            val playOrbScale = remember { Animatable(1f) }
                            val nextNudgeX = remember { Animatable(0f) }
                            val nextScale = remember { Animatable(1f) }
                            val repeatScale = remember { Animatable(1f) }
                            val repeatRotation = remember { Animatable(0f) }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                // 1. Shuffle (1-tap toggle ON/OFF with silky-soft tilt + active dot)
                                val shuffleActive = playbackState.shuffleMode != ShuffleMode.OFF
                                val shuffleTint by animateColorAsState(
                                    targetValue = if (shuffleActive) Color.White else Color.White.copy(alpha = 0.56f),
                                    animationSpec = tween(220),
                                    label = "npShuffleTint"
                                )
                                IconButton(
                                    onClick = {
                                        triggerHaptic()
                                        onToggleShuffle()
                                        scope.launch {
                                            launch {
                                                shuffleScale.animateTo(0.86f, tween(80))
                                                shuffleScale.animateTo(1f, LiquidMotion.bouncy())
                                            }
                                            shuffleRotation.animateTo(-10f, tween(80))
                                            shuffleRotation.animateTo(0f, LiquidMotion.fluid())
                                        }
                                    },
                                    modifier = Modifier.testTag("np_shuffle_button")
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Shuffle,
                                            contentDescription = "Shuffle",
                                            tint = shuffleTint,
                                            modifier = Modifier
                                                .size(22.dp)
                                                .graphicsLayer {
                                                    scaleX = shuffleScale.value
                                                    scaleY = shuffleScale.value
                                                    rotationZ = shuffleRotation.value
                                                }
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(4.5.dp)
                                                .graphicsLayer {
                                                    alpha = if (shuffleActive) 1f else 0f
                                                }
                                                .clip(CircleShape)
                                                .background(Color.White)
                                        )
                                    }
                                }

                                // 2. Previous (silky-soft glide left)
                                IconButton(
                                    onClick = {
                                        triggerHaptic()
                                        onPrevious()
                                        scope.launch {
                                            launch {
                                                prevNudgeX.animateTo(-7f, tween(80))
                                                prevNudgeX.animateTo(0f, LiquidMotion.fluid())
                                            }
                                            prevScale.animateTo(0.90f, tween(80))
                                            prevScale.animateTo(1f, LiquidMotion.fluid())
                                        }
                                    },
                                    modifier = Modifier.testTag("np_previous_button")
                                ) {
                                    Box(
                                        modifier = Modifier.graphicsLayer {
                                            translationX = prevNudgeX.value
                                            scaleX = prevScale.value
                                            scaleY = prevScale.value
                                        }
                                    ) {
                                        AppleRewindIcon(
                                            tint = Color.White,
                                            size = 28.dp
                                        )
                                    }
                                }

                                // 3. Crown Play / Pause Liquid Glass Orb (velvety organic press)
                                Box(
                                    modifier = Modifier
                                        .size(66.dp)
                                        .graphicsLayer {
                                            scaleX = playOrbScale.value
                                            scaleY = playOrbScale.value
                                        }
                                        .clip(CircleShape)
                                        .background(
                                            Brush.radialGradient(
                                                colors = listOf(
                                                    Color.White.copy(alpha = 0.28f),
                                                    Color.White.copy(alpha = 0.14f),
                                                    Color.White.copy(alpha = 0.08f)
                                                )
                                            )
                                        )
                                        .border(
                                            width = 1.dp,
                                            brush = Brush.verticalGradient(
                                                listOf(
                                                    Color.White.copy(alpha = 0.56f),
                                                    Color.White.copy(alpha = 0.16f)
                                                )
                                            ),
                                            shape = CircleShape
                                        )
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            triggerHaptic()
                                            onTogglePlay()
                                            scope.launch {
                                                playOrbScale.animateTo(0.89f, tween(85))
                                                playOrbScale.animateTo(1f, LiquidMotion.bouncy())
                                            }
                                        }
                                        .testTag("np_play_pause_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ApplePlayPauseMorphIcon(
                                        isPlaying = isPlaying,
                                        tint = Color.White,
                                        size = 30.dp
                                    )
                                }

                                // 4. Next (silky-soft glide right)
                                IconButton(
                                    onClick = {
                                        triggerHaptic()
                                        onNext()
                                        scope.launch {
                                            launch {
                                                nextNudgeX.animateTo(7f, tween(80))
                                                nextNudgeX.animateTo(0f, LiquidMotion.fluid())
                                            }
                                            nextScale.animateTo(0.90f, tween(80))
                                            nextScale.animateTo(1f, LiquidMotion.fluid())
                                        }
                                    },
                                    modifier = Modifier.testTag("np_next_button")
                                ) {
                                    Box(
                                        modifier = Modifier.graphicsLayer {
                                            translationX = nextNudgeX.value
                                            scaleX = nextScale.value
                                            scaleY = nextScale.value
                                        }
                                    ) {
                                        AppleFastForwardIcon(
                                            tint = Color.White,
                                            size = 28.dp
                                        )
                                    }
                                }

                                // 5. Repeat (smooth unhurried 360° spin + active dot)
                                val repeatActive = playbackState.repeatMode != PlaybackRepeatMode.OFF
                                val repeatTint by animateColorAsState(
                                    targetValue = if (repeatActive) Color.White else Color.White.copy(alpha = 0.56f),
                                    animationSpec = tween(220),
                                    label = "npRepeatTint"
                                )
                                IconButton(
                                    onClick = {
                                        triggerHaptic()
                                        onCycleRepeat()
                                        scope.launch {
                                            launch {
                                                repeatScale.animateTo(0.88f, tween(85))
                                                repeatScale.animateTo(1f, LiquidMotion.bouncy())
                                            }
                                            repeatRotation.snapTo(0f)
                                            repeatRotation.animateTo(360f, tween(380, easing = FastOutSlowInEasing))
                                            repeatRotation.snapTo(0f)
                                        }
                                    },
                                    modifier = Modifier.testTag("np_repeat_button")
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = if (playbackState.repeatMode == PlaybackRepeatMode.ONE) {
                                                Icons.Rounded.RepeatOne
                                            } else {
                                                Icons.Rounded.Repeat
                                            },
                                            contentDescription = "Repeat",
                                            tint = repeatTint,
                                            modifier = Modifier
                                                .size(22.dp)
                                                .graphicsLayer {
                                                    scaleX = repeatScale.value
                                                    scaleY = repeatScale.value
                                                    rotationZ = repeatRotation.value
                                                }
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(4.5.dp)
                                                .graphicsLayer {
                                                    alpha = if (repeatActive) 1f else 0f
                                                }
                                                .clip(CircleShape)
                                                .background(Color.White)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Integrated Real System Volume Slider Row inside the Sculpted Deck
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeDown,
                                    contentDescription = "Lower volume",
                                    tint = Color.White.copy(alpha = 0.70f),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                LiquidGlassOrbSlider(
                                    value = volumeFraction,
                                    accentColor = Color.White,
                                    onValueChange = { fraction ->
                                        volumeFraction = fraction
                                        val targetVol = (fraction * maxVolume).toInt().coerceIn(0, maxVolume)
                                        runCatching {
                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                        }
                                    },
                                    onValueChangeFinished = {},
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(22.dp)
                                        .testTag("np_volume_slider")
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = "Raise volume",
                                    tint = Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.weight(0.55f))

                    // --- BOTTOM FROSTED GLASS DOCK: Clean Separate Lyrics + Share Card (Left) & Queue + Instant-Skip Next Up (Right) ---
                    val bottomDockShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                    val nextCardNudgeX = remember { Animatable(0f) }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(
                                shape = bottomDockShape,
                                thickness = GlassThickness.REGULAR,
                                tintColor = palette.dominantDark,
                                tintAlpha = 0.50f,
                                borderWidth = 1.dp,
                                accentColor = Color.White.copy(alpha = 0.34f)
                            )
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("np_bottom_glass_dock")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Subtle top grab indicator
                            Box(
                                modifier = Modifier
                                    .width(36.dp)
                                    .height(3.5.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.28f))
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                // LEFT: Separate Lyrics Button Card + Share Card Pill (ZERO inline lyric text clutter!)
                                Column(
                                    modifier = Modifier.weight(0.48f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // Dedicated Lyrics Liquid Glass Card Button -> Opens Full-Screen Synced Lyrics
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .iosTouchFlex(pressedScale = 0.95f)
                                            .liquidGlass(
                                                shape = RoundedCornerShape(16.dp),
                                                thickness = GlassThickness.THIN,
                                                tintColor = palette.mutedMid,
                                                tintAlpha = 0.26f,
                                                borderWidth = 0.9.dp,
                                                accentColor = Color.White.copy(alpha = 0.34f)
                                            )
                                            .clickable {
                                                triggerHaptic()
                                                isFullScreenLyricsOpen = true
                                            }
                                            .padding(horizontal = 12.dp, vertical = 11.dp)
                                            .testTag("np_expand_lyrics_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(Color.White.copy(alpha = 0.14f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.FormatQuote,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                Column {
                                                    Text(
                                                        text = if (isFa) "متن آهنگ" else "Lyrics",
                                                        color = Color.White,
                                                        fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 14.sp,
                                                        maxLines = 1
                                                    )
                                                    Text(
                                                        text = if (currentLyrics.isNotEmpty()) {
                                                            if (isFa) "مشاهده همگام" else "Synced view"
                                                        } else {
                                                            if (isFa) "باز کردن متن" else "Open lyrics"
                                                        },
                                                        color = Color.White.copy(alpha = 0.62f),
                                                        fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                                                        fontSize = 10.5.sp,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                            Icon(
                                                imageVector = Icons.Rounded.OpenInFull,
                                                contentDescription = if (isFa) "نمایش تمام‌صفحه متن" else "Expand Lyrics",
                                                tint = Color.White.copy(alpha = 0.78f),
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }

                                    // Clean Share Card Pill Button
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .iosTouchFlex(pressedScale = 0.95f)
                                            .liquidGlass(
                                                shape = RoundedCornerShape(14.dp),
                                                thickness = GlassThickness.THIN,
                                                borderWidth = 0.9.dp,
                                                accentColor = Color.White.copy(alpha = 0.34f)
                                            )
                                            .clickable {
                                                triggerHaptic()
                                                onShareSong(track)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 9.dp)
                                            .testTag("np_share_lyric_card_button"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesomeMotion,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.92f),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isFa) "کارت اشتراک‌گذاری" else "Share Card",
                                            color = Color.White,
                                            fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                // RIGHT: Queue List Button directly ABOVE + Instant-Skip Next Up Card BELOW
                                Column(
                                    modifier = Modifier.weight(0.52f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    // Dedicated Queue List Button directly above the Next Up card -> Opens Queue Sheet
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .iosTouchFlex(pressedScale = 0.95f)
                                            .liquidGlass(
                                                shape = RoundedCornerShape(12.dp),
                                                thickness = GlassThickness.THIN,
                                                borderWidth = 0.85.dp,
                                                accentColor = Color.White.copy(alpha = 0.30f)
                                            )
                                            .clickable {
                                                triggerHaptic()
                                                onOpenQueue()
                                            }
                                            .padding(horizontal = 10.dp, vertical = 7.dp)
                                            .testTag("np_next_up_header"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                                contentDescription = null,
                                                tint = Color.White.copy(alpha = 0.92f),
                                                modifier = Modifier.size(17.dp)
                                            )
                                            Text(
                                                text = if (isFa) "لیست صف پخش" else "Queue List",
                                                color = Color.White,
                                                fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp,
                                                maxLines = 1
                                            )
                                        }
                                        Text(
                                            text = "${playbackState.queue.size}",
                                            color = Color.White.copy(alpha = 0.65f),
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.sp
                                        )
                                    }

                                    // Next Up Track Card -> Tapping IMMEDIATELY skips to & plays the next track!
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .graphicsLayer {
                                                translationX = nextCardNudgeX.value
                                            }
                                            .minimumInteractiveComponentSize()
                                            .iosTouchFlex(pressedScale = 0.95f)
                                            .liquidGlass(
                                                shape = RoundedCornerShape(16.dp),
                                                thickness = GlassThickness.THIN,
                                                tintColor = palette.mutedMid,
                                                tintAlpha = 0.28f,
                                                borderWidth = 0.9.dp,
                                                accentColor = Color.White.copy(alpha = 0.34f)
                                            )
                                            .clickable {
                                                triggerHaptic()
                                                if (nextUpTrack != null) {
                                                    scope.launch {
                                                        nextCardNudgeX.animateTo(6f, tween(80))
                                                        nextCardNudgeX.animateTo(0f, LiquidMotion.fluid())
                                                    }
                                                    onNext()
                                                } else {
                                                    onOpenQueue()
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 9.dp)
                                            .testTag("np_next_up_card")
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                                        ) {
                                            if (nextUpTrack != null) {
                                                TrackArtworkThumbnail(
                                                    artworkUri = nextUpTrack.artworkUri,
                                                    accentColor = palette.vibrantAccent,
                                                    size = 40.dp,
                                                    shape = RoundedCornerShape(10.dp),
                                                    iconSize = 16.dp,
                                                    title = nextUpTrack.title,
                                                    artist = nextUpTrack.artist,
                                                    trackId = nextUpTrack.id
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(Color.White.copy(alpha = 0.12f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                                        contentDescription = null,
                                                        tint = Color.White.copy(alpha = 0.78f),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }

                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = if (isFa) "آهنگ بعدی" else "Next Up",
                                                    color = Color.White.copy(alpha = 0.64f),
                                                    fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 10.sp,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    text = nextUpTrack?.title
                                                        ?: if (isFa) "صف خالی است" else "Open Queue",
                                                    color = Color.White,
                                                    fontFamily = dualScriptFontFamily(nextUpTrack?.title ?: "Queue"),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content)
                                                )
                                                if (nextUpTrack != null) {
                                                    Text(
                                                        text = nextUpTrack.artist,
                                                        color = Color.White.copy(alpha = 0.68f),
                                                        fontFamily = dualScriptFontFamily(nextUpTrack.artist),
                                                        fontSize = 10.5.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content)
                                                    )
                                                }
                                            }

                                            Icon(
                                                imageVector = Icons.Rounded.SkipNext,
                                                contentDescription = if (isFa) "پخش آهنگ بعدی" else "Play Next Track",
                                                tint = Color.White.copy(alpha = 0.88f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Full-Screen Apple Music Synced Lyrics Overlay (Silky-soft glide)
            AnimatedVisibility(
                visible = isFullScreenLyricsOpen,
                enter = fadeIn(tween(220)) + slideInVertically(initialOffsetY = { it / 5 }, animationSpec = LiquidMotion.iosSheet()),
                exit = fadeOut(tween(180)) + slideOutVertically(targetOffsetY = { it / 5 }, animationSpec = LiquidMotion.iosSheet())
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(palette.dominantDark.copy(alpha = 0.88f))
                ) {
                    CinematicAtmosphereBackground(
                        track = track,
                        palette = palette,
                        analysisDataProvider = analysisDataProvider,
                        glowStrength = 0.92f,
                        modifier = Modifier.fillMaxSize()
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        // Compact Apple Music Lyrics Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TrackArtworkThumbnail(
                                artworkUri = track.artworkUri,
                                accentColor = palette.vibrantAccent,
                                size = 46.dp,
                                shape = RoundedCornerShape(10.dp),
                                title = track.title,
                                artist = track.artist,
                                trackId = track.id
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    color = Color.White,
                                    fontFamily = dualScriptFontFamily(track.title),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track.artist,
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontFamily = dualScriptFontFamily(track.artist),
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            LiquidGlassCircleButton(
                                size = 38.dp,
                                onClick = {
                                    triggerHaptic()
                                    onOpenLyricsEditor()
                                },
                                contentDescription = if (isFa) "ویرایش متن" else "Edit Lyrics",
                                testTag = "lyrics_edit_button"
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            LiquidGlassCircleButton(
                                size = 38.dp,
                                onClick = {
                                    triggerHaptic()
                                    onShareSong(track)
                                },
                                contentDescription = if (isFa) "کارت متن" else "Share Lyric Card",
                                testTag = "lyrics_share_card_button"
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.IosShare,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            LiquidGlassCircleButton(
                                size = 38.dp,
                                onClick = {
                                    triggerHaptic()
                                    isFullScreenLyricsOpen = false
                                },
                                contentDescription = if (isFa) "بستن متن" else "Close Lyrics",
                                testTag = "lyrics_collapse_button"
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloseFullscreen,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Synced Apple Music Lyrics Engine
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            LyricsView(
                                lyrics = currentLyrics,
                                currentPositionMs = displayPositionMs,
                                displayMode = appSettings.lyricsDisplayMode,
                                palette = palette,
                                onSeekTo = onSeekTo,
                                onOpenEditor = onOpenLyricsEditor,
                                enableWordHighlight = true,
                                baseFontSize = appSettings.lyricsFontSize,
                                activeTrackId = track.id,
                                activeTrack = track,
                                onShareLyricsToStory = { onShareSong(track) },
                                isFullscreen = true,
                                onToggleFullscreen = { isFullScreenLyricsOpen = false }
                            )
                        }

                        // Compact Mini Transport Bar at Bottom of Full-Screen Lyrics
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 12.dp)
                                .liquidGlass(
                                    shape = RoundedCornerShape(24.dp),
                                    thickness = GlassThickness.REGULAR,
                                    tintColor = palette.mutedMid,
                                    tintAlpha = 0.28f
                                )
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            IconButton(onClick = { triggerHaptic(); onPrevious() }) {
                                AppleRewindIcon(tint = Color.White, size = 24.dp)
                            }
                            IconButton(onClick = { triggerHaptic(); onTogglePlay() }) {
                                ApplePlayPauseMorphIcon(isPlaying = isPlaying, tint = Color.White, size = 28.dp)
                            }
                            IconButton(onClick = { triggerHaptic(); onNext() }) {
                                AppleFastForwardIcon(tint = Color.White, size = 24.dp)
                            }
                        }
                    }
                }
            }

            // 4. Add-to-Playlist Picker Modal Sheet (Triggered by Option 3 in `...` Menu)
            if (showPlaylistPicker) {
                AddToPlaylistGlassDialog(
                    track = track,
                    playlists = playlists,
                    palette = palette,
                    isFa = isFa,
                    onSelectPlaylist = { pl ->
                        onAddTrackToPlaylist(pl, track)
                        showPlaylistPicker = false
                    },
                    onCreateNewPlaylist = { name ->
                        onCreatePlaylistWithTrack(name, track)
                        showPlaylistPicker = false
                    },
                    onDismiss = { showPlaylistPicker = false }
                )
            }
        }
    }
}

@Composable
private fun LiquidGlassCircleButton(
    onClick: () -> Unit,
    contentDescription: String,
    testTag: String,
    size: androidx.compose.ui.unit.Dp = 42.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(size)
            .iosTouchFlex(pressedScale = 0.92f)
            .liquidGlass(
                shape = CircleShape,
                thickness = GlassThickness.THIN,
                borderWidth = 1.dp,
                accentColor = Color.White.copy(alpha = 0.36f)
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * Glowing Liquid Glass Scrubber / Volume Slider with frosted glass orb thumb.
 */
@Composable
private fun LiquidGlassOrbSlider(
    value: Float,
    accentColor: Color,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    var localFraction by remember { mutableFloatStateOf(value.coerceIn(0f, 1f)) }
    var isDragging by remember { mutableStateOf(false) }

    val displayFraction = if (isDragging) localFraction else value.coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onValueChange(frac)
                    onValueChangeFinished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        localFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onValueChange(localFraction)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        localFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onValueChange(localFraction)
                    },
                    onDragEnd = {
                        isDragging = false
                        onValueChangeFinished()
                    },
                    onDragCancel = {
                        isDragging = false
                        onValueChangeFinished()
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val trackH = 5.5.dp.toPx()
            val cy = size.height / 2f
            val thumbR = (if (isDragging) 9.dp else 7.5.dp).toPx()
            val usableW = (size.width - thumbR * 2f).coerceAtLeast(1f)
            val thumbX = thumbR + usableW * displayFraction

            // Translucent frosted track rail
            drawRoundRect(
                color = Color.White.copy(alpha = 0.22f),
                topLeft = Offset(thumbR, cy - trackH / 2f),
                size = Size(usableW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )

            // Active luminous glass fill
            val fillW = (thumbX - thumbR).coerceAtLeast(0f)
            if (fillW > 0f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.78f),
                            accentColor.copy(alpha = 0.92f),
                            Color.White.copy(alpha = 0.95f)
                        ),
                        startX = thumbR,
                        endX = thumbX.coerceAtLeast(thumbR + 1f)
                    ),
                    topLeft = Offset(thumbR, cy - trackH / 2f),
                    size = Size(fillW, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )
            }

            // Soft outer halo behind glass orb
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.38f), Color.Transparent),
                    center = Offset(thumbX, cy),
                    radius = thumbR * 2.1f
                ),
                radius = thumbR * 2.1f,
                center = Offset(thumbX, cy)
            )

            // Frosted Glass Orb Thumb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.96f),
                        Color(0xFFD6EEF0).copy(alpha = 0.85f),
                        accentColor.copy(alpha = 0.45f)
                    ),
                    center = Offset(thumbX - thumbR * 0.25f, cy - thumbR * 0.25f),
                    radius = thumbR * 1.3f
                ),
                radius = thumbR,
                center = Offset(thumbX, cy)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.85f),
                radius = thumbR,
                center = Offset(thumbX, cy),
                style = Stroke(width = 1.dp.toPx())
            )
        }
    }
}

@Composable
private fun AddToPlaylistGlassDialog(
    track: Track,
    playlists: List<Playlist>,
    palette: AmbientPalette,
    isFa: Boolean,
    onSelectPlaylist: (Playlist) -> Unit,
    onCreateNewPlaylist: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newPlaylistName by remember { mutableStateOf("") }
    var showCreateField by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .widthIn(max = 420.dp)
                .liquidGlass(
                    shape = RoundedCornerShape(26.dp),
                    thickness = GlassThickness.THICK,
                    tintColor = palette.dominantDark,
                    tintAlpha = 0.46f,
                    borderWidth = 1.dp,
                    accentColor = Color.White.copy(alpha = 0.36f)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isFa) "افزودن به پلی‌لیست" else "Add to Playlist",
                    color = Color.White,
                    fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (showCreateField) {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    placeholder = {
                        Text(
                            if (isFa) "نام پلی‌لیست جدید..." else "New playlist name...",
                            color = Color.White.copy(alpha = 0.55f)
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = palette.vibrantAccent,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { showCreateField = false }) {
                        Text(if (isFa) "انصراف" else "Cancel", color = Color.White.copy(alpha = 0.72f))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val trimmed = newPlaylistName.trim()
                            if (trimmed.isNotEmpty()) {
                                onCreateNewPlaylist(trimmed)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.vibrantAccent)
                    ) {
                        Text(if (isFa) "ساخت و افزودن" else "Create & Add", color = Color.White)
                    }
                }
            } else {
                // Create New Playlist quick row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable { showCreateField = true }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.vibrantAccent)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (isFa) "ساخت پلی‌لیست جدید" else "New Playlist",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                val customPlaylists = playlists.filter { it.id != LikedTracksStore.MY_LIKED_PLAYLIST_ID }
                if (customPlaylists.isEmpty()) {
                    Text(
                        text = if (isFa) "هنوز پلی‌لیستی نساخته‌اید." else "No custom playlists yet.",
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(customPlaylists, key = { it.id }) { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .clickable { onSelectPlaylist(pl) }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.85f)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.name,
                                        color = Color.White,
                                        fontFamily = dualScriptFontFamily(pl.name),
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isFa) "${pl.trackIds.size} آهنگ" else "${pl.trackIds.size} songs",
                                        color = Color.White.copy(alpha = 0.58f),
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatClockTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "$mins:${secs.toString().padStart(2, '0')}"
}
