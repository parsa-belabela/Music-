package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Size as CoilSize
import com.example.OnlineMusicRepository
import com.example.audio.AmbientPalette
import com.example.data.model.AppLanguage
import com.example.data.model.AppSettings
import com.example.data.model.PlaybackState
import com.example.data.model.PlayerStatus
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.data.repository.LikedTracksStore
import com.example.ui.theme.AppleMusicCrimson
import com.example.ui.theme.GlassThickness
import com.example.ui.theme.LiquidMotion
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.iosTouchFlex
import com.example.ui.theme.liquidGlass
import com.example.util.Localization
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Zero-permission persistent custom playlist cover store (uses internal app storage + SharedPreferences).
 */
object PlaylistCoverStore {
    private const val PREFS_NAME = "aura_playlist_custom_covers"
    private val _covers = MutableStateFlow<Map<String, String>>(emptyMap())
    val coversFlow: StateFlow<Map<String, String>> = _covers.asStateFlow()
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val loaded = prefs.all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()
        _covers.value = loaded
    }

    fun getCoverUri(context: Context, playlistId: String): String? {
        init(context)
        return _covers.value[playlistId]
    }

    suspend fun saveCustomCover(context: Context, playlistId: String, sourceUri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            init(context)
            val dir = File(context.applicationContext.filesDir, "playlist_covers").apply { mkdirs() }
            val dest = File(dir, "pl_${playlistId.hashCode()}_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null

            val savedUri = Uri.fromFile(dest).toString()
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(playlistId, savedUri).apply()
            _covers.value = _covers.value.toMutableMap().apply { put(playlistId, savedUri) }
            savedUri
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Extracts dominant warm/vibrant top gradient colors from any local or remote cover art URI.
 */
suspend fun extractCoverGradientColors(
    context: Context,
    artworkUri: String?,
    fallbackPrimary: Color,
    fallbackSecondary: Color
): Pair<Color, Color> = withContext(Dispatchers.IO) {
    if (artworkUri.isNullOrBlank()) return@withContext fallbackPrimary to fallbackSecondary
    try {
        val bitmap: Bitmap? = when {
            artworkUri.startsWith("file://") -> {
                val path = Uri.parse(artworkUri).path
                if (path != null) {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    BitmapFactory.decodeFile(path, opts)
                } else null
            }
            artworkUri.startsWith("content://") -> {
                context.contentResolver.openInputStream(Uri.parse(artworkUri))?.use { stream ->
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            }
            else -> {
                val loader = ImageLoader(context)
                val req = ImageRequest.Builder(context)
                    .data(artworkUri)
                    .size(CoilSize(128, 128))
                    .allowHardware(false)
                    .build()
                val res = loader.execute(req)
                if (res is SuccessResult) {
                    (res.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                } else null
            }
        }
        if (bitmap == null) return@withContext fallbackPrimary to fallbackSecondary
        val scaled = Bitmap.createScaledBitmap(bitmap, 24, 24, true)
        val hsv = FloatArray(3)
        var bestVibrant = 0
        var bestVibrantScore = -1f
        var bestDeep = 0
        var bestDeepScore = -1f
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0

        for (y in 0 until scaled.height) {
            for (x in 0 until scaled.width) {
                val px = scaled.getPixel(x, y)
                val alpha = android.graphics.Color.alpha(px)
                if (alpha < 128) continue
                val r = android.graphics.Color.red(px)
                val g = android.graphics.Color.green(px)
                val b = android.graphics.Color.blue(px)
                rSum += r
                gSum += g
                bSum += b
                count++

                android.graphics.Color.colorToHSV(px, hsv)
                val sat = hsv[1]
                val v = hsv[2]
                // Score rich vibrant tones (avoiding pure white/black extremes)
                val vibrantScore = sat * 1.4f + (1f - kotlin.math.abs(v - 0.58f)) * 0.7f
                if (v in 0.20f..0.90f && vibrantScore > bestVibrantScore) {
                    bestVibrantScore = vibrantScore
                    bestVibrant = px
                }
                // Score deep rich secondary tones
                val deepScore = sat * 1.1f + (1f - kotlin.math.abs(v - 0.34f)) * 0.9f
                if (v in 0.12f..0.62f && deepScore > bestDeepScore) {
                    bestDeepScore = deepScore
                    bestDeep = px
                }
            }
        }
        if (scaled != bitmap) {
            try { scaled.recycle() } catch (_: Exception) {}
        }

        val avgColor = if (count > 0) {
            android.graphics.Color.rgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
        } else null

        val col1 = when {
            bestVibrantScore > 0.25f -> Color(bestVibrant)
            avgColor != null -> Color(avgColor)
            else -> fallbackPrimary
        }
        val col2 = when {
            bestDeepScore > 0.20f -> Color(bestDeep)
            avgColor != null -> Color(avgColor)
            else -> fallbackSecondary
        }
        col1 to col2
    } catch (_: Exception) {
        fallbackPrimary to fallbackSecondary
    }
}

/**
 * Full-Screen iOS 26 Pure Liquid Glass Playlist Detail Page (Exact match to Visual Reference Image 1):
 * - Full-bleed dynamic cover-art top ambient gradient melting seamlessly into OLED black (#000000)
 * - Floating circular Liquid Glass Back (<) & More (...) orbs + sticky parallax header title on scroll
 * - Interactive 210dp rounded artwork with luminous rim; tapping or selecting Upload Custom Cover updates cover & smoothly crossfades gradient!
 * - Equal-width Play & Shuffle Liquid Glass buttons + clean track rows with 3-dot unified Action Sheet
 * - Keeps Mini-Player and 6-tab Bottom Navigation Bar cleanly docked underneath!
 */
@Composable
fun PlaylistDetailSheet(
    playlist: Playlist,
    allTracks: List<Track>,
    favoriteTracks: List<Track> = emptyList(),
    settings: AppSettings,
    palette: AmbientPalette,
    onDismiss: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onPlayAll: (List<Track>) -> Unit,
    onShuffleAll: (List<Track>) -> Unit,
    onAddTracksToPlaylist: (String, List<String>) -> Unit = { _, _ -> },
    onRemoveTrackFromPlaylist: (String, String) -> Unit,
    onRenamePlaylist: (String, String) -> Unit = { _, _ -> },
    onDeletePlaylist: (String) -> Unit,
    playlists: List<Playlist> = emptyList(),
    playbackState: PlaybackState = PlaybackState(),
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    onToggleFavorite: (Track) -> Unit = {},
    onAddTrackToOtherPlaylist: (Playlist, Track) -> Unit = { _, _ -> },
    onEditTrackMetadata: (Track) -> Unit = {},
    onUpdateTrackArtwork: (Track, String) -> Unit = { _, _ -> },
    onShareLyricsCard: (Track) -> Unit = {},
    bottomPadding: Dp = 132.dp
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val lang = settings.language
    val isFa = lang == AppLanguage.PERSIAN

    BackHandler(onBack = onDismiss)

    LaunchedEffect(Unit) { PlaylistCoverStore.init(context) }
    val customCoversMap by PlaylistCoverStore.coversFlow.collectAsState()
    val storedLikedTracks by LikedTracksStore.likedTracksFlow.collectAsState()

    var showTrackPicker by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember(playlist.name) { mutableStateOf(playlist.name) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showPlaylistMoreSheet by remember { mutableStateOf(false) }
    var selectedTrackForMenu by remember { mutableStateOf<Track?>(null) }

    val isLikedPlaylist = playlist.id == LikedTracksStore.MY_LIKED_PLAYLIST_ID ||
        playlist.name.equals(LikedTracksStore.MY_LIKED_PLAYLIST_NAME, ignoreCase = true)

    val playlistTracks = remember(playlist.trackIds, allTracks, favoriteTracks, storedLikedTracks, isLikedPlaylist) {
        val trackMap = LinkedHashMap<String, Track>()
        allTracks.forEach { trackMap[it.id] = it; trackMap[it.id.removePrefix("online_")] = it }
        favoriteTracks.forEach { trackMap.putIfAbsent(it.id, it); trackMap.putIfAbsent(it.id.removePrefix("online_"), it) }
        storedLikedTracks.forEach { trackMap.putIfAbsent(it.id, it); trackMap.putIfAbsent(it.id.removePrefix("online_"), it) }
        try {
            OnlineMusicRepository.getMemoryCachedAppTracks().forEach {
                trackMap.putIfAbsent(it.id, it)
                trackMap.putIfAbsent(it.id.removePrefix("online_"), it)
            }
        } catch (_: Exception) {}

        val resolved = playlist.trackIds.mapNotNull { id ->
            trackMap[id]
                ?: trackMap[id.removePrefix("online_")]
                ?: try { OnlineMusicRepository.findTrackById(id) } catch (_: Exception) { null }
        }.distinctBy { it.id }

        if (isLikedPlaylist && resolved.isEmpty() && storedLikedTracks.isNotEmpty()) {
            storedLikedTracks.distinctBy { it.id }
        } else {
            resolved
        }
    }

    val effectiveCoverUri = customCoversMap[playlist.id] ?: playlistTracks.firstOrNull()?.artworkUri

    // Dynamic Cover-Art Top Gradient Palette (crossfades smoothly over 750ms when cover changes!)
    val defaultWarm = if (isLikedPlaylist) Color(0xFF9333EA) else Color(0xFFB45309)
    val defaultDeep = if (isLikedPlaylist) Color(0xFF4C1D95) else Color(0xFF581C87)
    var extractedPrimary by remember(playlist.id) { mutableStateOf(defaultWarm) }
    var extractedSecondary by remember(playlist.id) { mutableStateOf(defaultDeep) }

    LaunchedEffect(effectiveCoverUri) {
        val (c1, c2) = extractCoverGradientColors(
            context = context,
            artworkUri = effectiveCoverUri,
            fallbackPrimary = defaultWarm,
            fallbackSecondary = defaultDeep
        )
        extractedPrimary = c1
        extractedSecondary = c2
    }

    val topGlowPrimary by animateColorAsState(
        targetValue = extractedPrimary,
        animationSpec = tween(750, easing = LiquidMotion.iosGlowEasing),
        label = "playlistTopPrimary"
    )
    val topGlowSecondary by animateColorAsState(
        targetValue = extractedSecondary,
        animationSpec = tween(750, easing = LiquidMotion.iosGlowEasing),
        label = "playlistTopSecondary"
    )

    // Zero-permission Android Photo Picker for Custom Cover Upload
    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                PlaylistCoverStore.saveCustomCover(context, playlist.id, uri)
            }
        }
    }

    val listState = rememberLazyListState()
    val collapseFraction by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 460f).coerceIn(0f, 1f)
        }
    }
    val stickyHeaderAlpha by animateFloatAsState(
        targetValue = if (collapseFraction > 0.58f) 1f else 0f,
        animationSpec = tween(220),
        label = "stickyHeaderAlpha"
    )

    val metadataSubtitle = remember(playlistTracks.size, isFa) {
        if (isFa) "${playlistTracks.size} آهنگ • بروزرسانی امروز"
        else "${playlistTracks.size} Songs • Updated Today"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("playlist_detail_screen")
    ) {
        // 1. Dynamic Full-Bleed Cover-Art Top Ambient Gradient melting into pure OLED #000000
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(480.dp)
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to topGlowPrimary.copy(alpha = 0.72f),
                            0.42f to topGlowSecondary.copy(alpha = 0.44f),
                            0.78f to topGlowSecondary.copy(alpha = 0.14f),
                            1.00f to Color.Black
                        )
                    )
                )
        )

        // 2. Scrollable Hero + Action Buttons + Clean Track List
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = 62.dp,
                bottom = maxOf(bottomPadding + 28.dp, 152.dp)
            )
        ) {
            // Centered Parallax Cover Artwork + Title + Play/Shuffle Liquid Glass Buttons
            item(key = "playlist_hero") {
                val artScale = (1f - collapseFraction * 0.16f).coerceIn(0.84f, 1f)
                val artAlpha = (1f - collapseFraction * 0.55f).coerceIn(0.45f, 1f)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Centered 210dp Rounded Square Artwork with Luminous Rim & Custom Upload Tap
                    Box(
                        modifier = Modifier
                            .size(214.dp)
                            .graphicsLayer {
                                scaleX = artScale
                                scaleY = artScale
                                alpha = artAlpha
                            }
                            .shadow(
                                elevation = 28.dp,
                                shape = RoundedCornerShape(24.dp),
                                ambientColor = topGlowPrimary.copy(alpha = 0.72f),
                                spotColor = Color.Black.copy(alpha = 0.85f)
                            )
                            .iosTouchFlex(pressedScale = 0.96f, glowColor = Color.White, glowAlpha = 0.24f)
                            .clip(RoundedCornerShape(24.dp))
                            .border(
                                width = 1.6.dp,
                                brush = Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.44f),
                                        Color.White.copy(alpha = 0.14f)
                                    )
                                ),
                                shape = RoundedCornerShape(24.dp)
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                coverPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .testTag("playlist_hero_artwork"),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = effectiveCoverUri,
                            transitionSpec = {
                                (fadeIn(tween(420)) + scaleIn(initialScale = 1.07f, animationSpec = tween(460))) togetherWith
                                    fadeOut(tween(260))
                            },
                            label = "playlistCoverCrossfade"
                        ) { coverUri ->
                            if (coverUri != null) {
                                TrackArtworkThumbnail(
                                    artworkUri = coverUri,
                                    accentColor = topGlowPrimary,
                                    size = 214.dp,
                                    shape = RoundedCornerShape(24.dp),
                                    iconSize = 68.dp,
                                    title = playlist.name
                                )
                            } else if (isLikedPlaylist) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFF4F46E5), Color(0xFF9333EA), AppleMusicCrimson)
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Favorite,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(72.dp)
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color(0xFF1A1A22)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.QueueMusic,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.55f),
                                        modifier = Modifier.size(68.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    // Bold Playlist Title
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            fontSize = 26.sp,
                            letterSpacing = (-0.3).sp,
                            textDirection = TextDirection.Content
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(5.dp))

                    // Metadata Line ("42 Songs • Updated Today")
                    Text(
                        text = metadataSubtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = Color.White.copy(alpha = 0.64f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // Equal-Width Liquid Glass Play & Shuffle Buttons (Exact Image 1)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .iosTouchFlex(pressedScale = 0.96f, glowColor = Color.White, glowAlpha = 0.30f)
                                .liquidGlass(
                                    shape = RoundedCornerShape(14.dp),
                                    thickness = GlassThickness.REGULAR,
                                    tintColor = Color.White,
                                    tintAlpha = 0.14f,
                                    borderWidth = 1.dp,
                                    accentColor = Color.White.copy(alpha = 0.45f)
                                )
                                .clickable(enabled = playlistTracks.isNotEmpty()) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onPlayAll(playlistTracks)
                                }
                                .testTag("playlist_detail_play_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(21.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isFa) "پخش" else "Play",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.5.sp
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .iosTouchFlex(pressedScale = 0.96f, glowColor = Color.White, glowAlpha = 0.30f)
                                .liquidGlass(
                                    shape = RoundedCornerShape(14.dp),
                                    thickness = GlassThickness.REGULAR,
                                    tintColor = Color.White,
                                    tintAlpha = 0.14f,
                                    borderWidth = 1.dp,
                                    accentColor = Color.White.copy(alpha = 0.45f)
                                )
                                .clickable(enabled = playlistTracks.isNotEmpty()) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onShuffleAll(playlistTracks.shuffled())
                                }
                                .testTag("playlist_detail_shuffle_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Shuffle,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(modifier = Modifier.width(7.dp))
                                Text(
                                    text = if (isFa) "تصادفی" else "Shuffle",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.5.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))
                }
            }

            // Empty State vs Clean Track List
            if (playlistTracks.isEmpty()) {
                item(key = "playlist_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.45f),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = Localization.getString("empty_playlist", lang),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = if (isFa) "آهنگ‌های دلخواهتان را به این پلی‌لیست اضافه کنید." else "Add your favorite songs to this playlist.",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .height(42.dp)
                                .iosTouchFlex(pressedScale = 0.96f)
                                .liquidGlass(
                                    shape = RoundedCornerShape(50),
                                    thickness = GlassThickness.REGULAR,
                                    tintColor = AppleMusicCrimson,
                                    tintAlpha = 0.28f,
                                    borderWidth = 1.dp,
                                    accentColor = AppleMusicCrimson
                                )
                                .clickable { showTrackPicker = true }
                                .padding(horizontal = 20.dp)
                                .testTag("add_tracks_to_playlist_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isFa) "افزودن آهنگ" else "Add Songs",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp
                                )
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(playlistTracks, key = { _, trk -> trk.id }) { idx, track ->
                    val isCurrent = playbackState.currentTrack?.id == track.id
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (idx == 0) {
                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.08f),
                                thickness = 0.6.dp,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .iosTouchFlex(pressedScale = 0.985f, glowColor = Color.White, glowAlpha = 0.16f)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onPlayTrack(track, playlistTracks)
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                TrackArtworkThumbnail(
                                    artworkUri = track.artworkUri,
                                    accentColor = topGlowPrimary,
                                    size = 46.dp,
                                    shape = RoundedCornerShape(8.dp),
                                    iconSize = 22.dp,
                                    title = track.title,
                                    artist = track.artist,
                                    trackId = track.id
                                )
                                if (isCurrent) {
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color.Black.copy(alpha = 0.48f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        LiveEqualizerBars(
                                            isPlaying = playbackState.status == PlayerStatus.PLAYING,
                                            color = AppleMusicCrimson,
                                            modifier = Modifier.size(width = 16.dp, height = 13.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(13.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isCurrent) AppleMusicCrimson else Color.White,
                                        fontSize = 15.5.sp,
                                        textDirection = TextDirection.Content
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = Color.White.copy(alpha = 0.56f),
                                        fontSize = 13.sp,
                                        textDirection = TextDirection.Content
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Unified 3-Dot Action Sheet Trigger
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .iosTouchFlex(pressedScale = 0.86f)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedTrackForMenu = track
                                    }
                                    .testTag("playlist_track_more_${track.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                AppleMoreEllipsisIcon(
                                    tint = Color.White.copy(alpha = 0.78f),
                                    size = 18.dp
                                )
                            }
                        }

                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.08f),
                            thickness = 0.6.dp,
                            modifier = Modifier.padding(start = 75.dp, end = 16.dp)
                        )
                    }
                }
            }
        }

        // 3. Sticky Frosted Top Navigation Bar (Back Orb + Fade-in Title + More ... Orb)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(Color.Black.copy(alpha = 0.72f * stickyHeaderAlpha))
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Circular Liquid Glass Back Button (<)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .iosTouchFlex(pressedScale = 0.88f, glowColor = Color.White, glowAlpha = 0.34f)
                        .liquidGlass(
                            shape = CircleShape,
                            thickness = GlassThickness.REGULAR,
                            tintColor = Color.White,
                            tintAlpha = 0.14f,
                            borderWidth = 0.9.dp,
                            accentColor = Color.White.copy(alpha = 0.38f)
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                        }
                        .testTag("playlist_detail_back_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = if (isFa) "بازگشت" else "Back",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }

                // Sticky Title fades in cleanly as user scrolls past artwork
                Text(
                    text = playlist.name,
                    color = Color.White.copy(alpha = stickyHeaderAlpha),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                    textAlign = TextAlign.Center
                )

                // Circular Liquid Glass More (...) Button
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .iosTouchFlex(pressedScale = 0.88f, glowColor = Color.White, glowAlpha = 0.34f)
                        .liquidGlass(
                            shape = CircleShape,
                            thickness = GlassThickness.REGULAR,
                            tintColor = Color.White,
                            tintAlpha = 0.14f,
                            borderWidth = 0.9.dp,
                            accentColor = Color.White.copy(alpha = 0.38f)
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showPlaylistMoreSheet = true
                        }
                        .testTag("playlist_detail_more_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    AppleMoreEllipsisIcon(tint = Color.White, size = 18.dp)
                }
            }
        }
    }

    // Unified 3-Dot Action Sheet for Playlist Header (...)
    if (showPlaylistMoreSheet) {
        val headerActions = buildList {
            add(
                GlassSheetAction(
                    id = "pl_add_songs",
                    title = if (isFa) "افزودن آهنگ به پلی‌لیست" else "Add Songs to Playlist",
                    icon = { tint -> Icon(Icons.Default.PlaylistAdd, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp)) },
                    onClick = {
                        showPlaylistMoreSheet = false
                        showTrackPicker = true
                    }
                )
            )
            add(
                GlassSheetAction(
                    id = "pl_upload_cover",
                    title = if (isFa) "بارگذاری کاور دلخواه" else "Upload Custom Cover",
                    icon = { tint -> AppleUploadCoverIcon(tint = tint, size = 21.dp) },
                    onClick = {
                        showPlaylistMoreSheet = false
                        coverPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )
            )
            if (!isLikedPlaylist) {
                add(
                    GlassSheetAction(
                        id = "pl_rename",
                        title = if (isFa) "تغییر نام پلی‌لیست" else "Rename Playlist",
                        icon = { tint -> Icon(Icons.Default.Edit, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) },
                        onClick = {
                            showPlaylistMoreSheet = false
                            renameText = playlist.name
                            showRenameDialog = true
                        }
                    )
                )
                add(
                    GlassSheetAction(
                        id = "pl_delete",
                        title = if (isFa) "حذف پلی‌لیست" else "Delete Playlist",
                        icon = { tint -> Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp)) },
                        isDestructive = true,
                        isDividerBefore = true,
                        onClick = {
                            showPlaylistMoreSheet = false
                            showDeleteConfirm = true
                        }
                    )
                )
            }
        }

        LiquidGlassActionSheet(
            title = playlist.name,
            subtitle = metadataSubtitle,
            artworkUri = effectiveCoverUri,
            accentColor = topGlowPrimary,
            actions = headerActions,
            onDismiss = { showPlaylistMoreSheet = false },
            trackIdForArtwork = playlist.id
        )
    }

    // Unified 3-Dot Action Sheet for Song Rows inside Playlist
    selectedTrackForMenu?.let { trk ->
        TrackActionSheet(
            track = trk,
            playlists = playlists,
            settings = settings,
            palette = palette,
            onDismiss = { selectedTrackForMenu = null },
            onPlayNow = { onPlayTrack(it, playlistTracks) },
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onToggleFavorite = onToggleFavorite,
            onAddToPlaylist = onAddTrackToOtherPlaylist,
            onEditMetadata = onEditTrackMetadata,
            onDeleteTrack = { onRemoveTrackFromPlaylist(playlist.id, it.id) },
            onUploadCustomCover = onUpdateTrackArtwork,
            onShareLyricsCard = onShareLyricsCard,
            destructiveLabelOverride = if (isFa) "حذف از این پلی‌لیست" else "Remove from Playlist"
        )
    }

    // Modal Track Picker Sheet
    if (showTrackPicker) {
        TrackPickerSheet(
            allTracks = allTracks,
            favoriteTracks = favoriteTracks,
            initialSelectedTrackIds = playlist.trackIds.toSet(),
            playlistTitle = playlist.name,
            settings = settings,
            palette = palette,
            onDismiss = { showTrackPicker = false },
            onConfirm = { selectedIds ->
                onAddTracksToPlaylist(playlist.id, selectedIds)
                showTrackPicker = false
            }
        )
    }

    // Rename Dialog
    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = {
                Text(
                    text = if (isFa) "تغییر نام پلی‌لیست" else "Rename Playlist",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = AppleMusicCrimson
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameText.isNotBlank()) {
                            onRenamePlaylist(playlist.id, renameText.trim())
                            showRenameDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppleMusicCrimson, contentColor = Color.White),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(if (isFa) "ذخیره" else "Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text(Localization.getString("cancel", lang), color = Color.White)
                }
            },
            containerColor = Color(0xFF141419),
            shape = RoundedCornerShape(24.dp)
        )
    }

    // Delete Confirmation Dialog
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = {
                Text(
                    text = Localization.getString("delete_playlist_title", lang),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = Color.White)
                )
            },
            text = {
                Text(
                    text = Localization.getString("delete_playlist_confirm", lang),
                    style = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFFD1D1E0))
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeletePlaylist(playlist.id)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF453A)),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(Localization.getString("delete", lang), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(Localization.getString("cancel", lang), color = Color.White)
                }
            },
            containerColor = Color(0xFF141419),
            shape = RoundedCornerShape(24.dp)
        )
    }
}
