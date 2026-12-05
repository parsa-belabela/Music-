package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AmbientPalette
import com.example.data.model.*
import com.example.data.repository.LikedTracksStore
import com.example.ui.components.*
import com.example.ui.theme.AppleMusicCrimson
import com.example.ui.theme.GlassThickness
import com.example.ui.theme.LiquidMotion
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.liquidGlass
import com.example.util.Localization

enum class SortOption(val labelEn: String, val labelFa: String) {
    DATE_ADDED("Recently Added", "اخیراً اضافه شده"),
    TITLE("Title", "نام آهنگ"),
    ARTIST("Artist", "نام هنرمند"),
    DURATION("Duration", "مدت زمان");

    fun getLabel(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) labelFa else labelEn
}

private enum class LibraryQuickSection {
    ALL_SONGS,
    PLAYLISTS,
    ARTISTS,
    FAVORITES
}

/**
 * Apple Music "Pure Liquid" (iOS 26) Library Screen («کتابخانه»):
 * - Exact RTL Header: Large bold «کتابخانه» on RIGHT, Crimson «ویرایش» (Edit) -> «انجام شد» (Done) on LEFT
 * - Full Animated Edit Mode: rows smoothly slide inward to reveal circular crimson delete badges & drag handles
 * - 2-Column Rounded Liquid Glass Quick-Access Grid (Playlists, Songs, Artists, Favorites) with crimson SF icons
 * - Playlists & Songs showcase with LiveEqualizerBars overlay and zero Unicode emojis
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    tracks: List<Track>,
    playlists: List<Playlist> = emptyList(),
    playbackState: PlaybackState,
    palette: AmbientPalette,
    settings: AppSettings = AppSettings(),
    onPlayTrack: (Track, List<Track>) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylist: (Playlist, Track) -> Unit = { _, _ -> },
    onEditMetadata: (Track) -> Unit,
    onDeleteTrack: (Track) -> Unit = {},
    onRescanMedia: () -> Unit = {},
    onCreatePlaylist: (String) -> Unit = {},
    onCreatePlaylistWithTracks: (String, List<String>) -> Unit = { _, _ -> },
    onDeletePlaylist: (String) -> Unit = {},
    onRemoveTrackFromPlaylist: (String, String) -> Unit = { _, _ -> },
    onShareTrack: (Track) -> Unit = {},
    isScanningMedia: Boolean = false,
    bottomPadding: Dp = 120.dp,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var selectedSort by remember { mutableStateOf(SortOption.DATE_ADDED) }
    var activeSection by remember { mutableStateOf(LibraryQuickSection.ALL_SONGS) }
    var isEditMode by remember { mutableStateOf(false) }
    var filterQuery by remember { mutableStateOf("") }
    var selectedTrackMenu by remember { mutableStateOf<Track?>(null) }
    var disintegratingTrackId by remember { mutableStateOf<String?>(null) }
    var selectedArtistFilter by remember { mutableStateOf<String?>(null) }

    BackHandler(
        enabled = selectedTrackMenu != null ||
            selectedArtistFilter != null ||
            filterQuery.isNotBlank() ||
            isEditMode ||
            activeSection != LibraryQuickSection.ALL_SONGS
    ) {
        when {
            selectedTrackMenu != null -> selectedTrackMenu = null
            selectedArtistFilter != null -> selectedArtistFilter = null
            filterQuery.isNotBlank() -> filterQuery = ""
            isEditMode -> isEditMode = false
            activeSection != LibraryQuickSection.ALL_SONGS -> activeSection = LibraryQuickSection.ALL_SONGS
        }
    }

    val lang = settings.language
    val isFa = lang == AppLanguage.PERSIAN
    val currentTrackId = playbackState.currentTrack?.id
    val isPlaying = playbackState.status == PlayerStatus.PLAYING

    val favoriteTracks = remember(tracks) { tracks.filter { it.isFavorite } }
    val uniqueArtists = remember(tracks) {
        tracks.groupBy { it.artist.ifBlank { if (isFa) "ناشناس" else "Unknown Artist" } }
            .entries
            .sortedByDescending { it.value.size }
    }

    val sortedTracks = remember(tracks, selectedSort, filterQuery, activeSection, selectedArtistFilter) {
        val base = when {
            selectedArtistFilter != null -> tracks.filter { it.artist == selectedArtistFilter }
            activeSection == LibraryQuickSection.FAVORITES -> tracks.filter { it.isFavorite }
            else -> tracks
        }
        val filtered = if (filterQuery.isBlank()) base else {
            base.filter {
                it.title.contains(filterQuery, ignoreCase = true) ||
                    it.artist.contains(filterQuery, ignoreCase = true) ||
                    it.album.contains(filterQuery, ignoreCase = true)
            }
        }
        when (selectedSort) {
            SortOption.TITLE -> filtered.sortedWith(compareBy<Track> { it.title.lowercase() }.thenBy { it.id })
            SortOption.ARTIST -> filtered.sortedWith(compareBy<Track> { it.artist.lowercase() }.thenBy { it.id })
            SortOption.DURATION -> filtered.sortedWith(compareByDescending<Track> { it.durationMs }.thenBy { it.id })
            SortOption.DATE_ADDED -> filtered.sortedWith(compareByDescending<Track> { it.dateAdded }.thenByDescending { it.id })
        }
    }

    val sortedPlaylists = remember(playlists) {
        playlists.sortedWith(
            compareByDescending<Playlist> {
                it.id == LikedTracksStore.MY_LIKED_PLAYLIST_ID ||
                    it.name.equals(LikedTracksStore.MY_LIKED_PLAYLIST_NAME, ignoreCase = true)
            }.thenByDescending { it.trackIds.size }
        )
    }

    val listState = rememberLazyListState()

    val editButtonScale by animateFloatAsState(
        targetValue = if (isEditMode) 1.06f else 1.0f,
        animationSpec = LiquidMotion.bouncy(),
        label = "editBtnPop"
    )

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = maxOf(bottomPadding + 28.dp, 136.dp)
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Exact Apple Music iOS 26 RTL Header: Large Bold «کتابخانه» on RIGHT, Crimson «ویرایش» on LEFT
        item(key = "library_header") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Localization.getString("library", lang),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            fontSize = 30.sp,
                            letterSpacing = (-0.5).sp
                        )
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Subtle Rescan Spin Button
                        val syncSpin = rememberInfiniteTransition(label = "libRescan")
                        val spinAngle by syncSpin.animateFloat(
                            initialValue = 0f,
                            targetValue = 360f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(900, easing = LinearEasing),
                                repeatMode = AnimRepeatMode.Restart
                            ),
                            label = "spin"
                        )
                        LiquidGlassSpringIconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRescanMedia()
                            },
                            size = 34.dp,
                            modifier = Modifier.testTag("rescan_library_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = "Rescan",
                                tint = if (isScanningMedia) AppleMusicCrimson else Color.White.copy(alpha = 0.8f),
                                modifier = Modifier
                                    .size(18.dp)
                                    .then(if (isScanningMedia) Modifier.graphicsLayer { rotationZ = spinAngle } else Modifier)
                            )
                        }

                        // Apple Music Crimson "ویرایش" / "انجام شد" Morphing Edit Button
                        Box(
                            modifier = Modifier
                                .scale(editButtonScale)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (isEditMode) AppleMusicCrimson.copy(alpha = 0.20f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    isEditMode = !isEditMode
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("library_edit_mode_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            AnimatedContent(
                                targetState = isEditMode,
                                transitionSpec = {
                                    (scaleIn(initialScale = 0.85f, animationSpec = LiquidMotion.bouncy()) + fadeIn()) togetherWith
                                        (scaleOut(targetScale = 0.85f) + fadeOut())
                                },
                                label = "editLabelMorph"
                            ) { editing ->
                                Text(
                                    text = if (editing) {
                                        if (isFa) "انجام شد" else "Done"
                                    } else {
                                        if (isFa) "ویرایش" else "Edit"
                                    },
                                    color = AppleMusicCrimson,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Optical Liquid Glass Search Capsule (Zero Emojis)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(
                            shape = RoundedCornerShape(16.dp),
                            thickness = GlassThickness.REGULAR,
                            tintColor = Color.White,
                            tintAlpha = 0.06f,
                            borderWidth = 0.85.dp
                        )
                ) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        placeholder = {
                            Text(
                                Localization.getString("search_hint", lang),
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 14.sp
                            )
                        },
                        leadingIcon = {
                            AppleSearchMagnifierIcon(
                                tint = Color.White.copy(alpha = 0.55f),
                                size = 18.dp
                            )
                        },
                        trailingIcon = {
                            if (filterQuery.isNotEmpty()) {
                                IconButton(onClick = { filterQuery = "" }) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Clear",
                                        tint = Color.White.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            cursorColor = AppleMusicCrimson
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // 2. Exact 2-Column Rounded Liquid Glass Quick-Access Grid (Matching Screen 1 Mockup!)
        item(key = "library_quick_cards") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LibraryQuickGlassCard(
                        title = if (isFa) "پلی‌لیست‌ها" else "Playlists",
                        countText = "${sortedPlaylists.size}",
                        isSelected = activeSection == LibraryQuickSection.PLAYLISTS,
                        isEditMode = isEditMode,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedArtistFilter = null
                            activeSection = LibraryQuickSection.PLAYLISTS
                        },
                        icon = { ApplePlaylistsIcon(tint = AppleMusicCrimson, size = 24.dp) },
                        modifier = Modifier.weight(1f)
                    )
                    LibraryQuickGlassCard(
                        title = if (isFa) "آهنگ‌ها" else "Songs",
                        countText = "${tracks.size}",
                        isSelected = activeSection == LibraryQuickSection.ALL_SONGS && selectedArtistFilter == null,
                        isEditMode = isEditMode,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedArtistFilter = null
                            activeSection = LibraryQuickSection.ALL_SONGS
                        },
                        icon = { AppleSongsNoteIcon(tint = AppleMusicCrimson, size = 24.dp) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LibraryQuickGlassCard(
                        title = if (isFa) "هنرمندان" else "Artists",
                        countText = "${uniqueArtists.size}",
                        isSelected = activeSection == LibraryQuickSection.ARTISTS,
                        isEditMode = isEditMode,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedArtistFilter = null
                            activeSection = LibraryQuickSection.ARTISTS
                        },
                        icon = { AppleArtistsMicIcon(tint = AppleMusicCrimson, size = 24.dp) },
                        modifier = Modifier.weight(1f)
                    )
                    LibraryQuickGlassCard(
                        title = if (isFa) "علاقه‌مندی‌ها" else "Favorites",
                        countText = "${favoriteTracks.size}",
                        isSelected = activeSection == LibraryQuickSection.FAVORITES,
                        isEditMode = isEditMode,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedArtistFilter = null
                            activeSection = LibraryQuickSection.FAVORITES
                        },
                        icon = {
                            AppleStarFavoriteIcon(
                                isFavorite = true,
                                activeTint = AppleMusicCrimson,
                                size = 23.dp
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 3. Playlists Section (Matching Screen 1 Mockup when viewing All or Playlists!)
        if (sortedPlaylists.isNotEmpty() && filterQuery.isBlank() &&
            (activeSection == LibraryQuickSection.PLAYLISTS || activeSection == LibraryQuickSection.ALL_SONGS)
        ) {
            item(key = "library_playlists_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isFa) "پلی‌لیست‌ها" else "Playlists",
                        style = MaterialTheme.typography.titleLarge.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp
                        )
                    )
                    Text(
                        text = if (activeSection == LibraryQuickSection.PLAYLISTS) {
                            if (isFa) "نمایش همه آهنگ‌ها" else "Show Songs"
                        } else {
                            if (isFa) "مشاهده همه" else "See All"
                        },
                        color = AppleMusicCrimson,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        modifier = Modifier.clickable {
                            activeSection = if (activeSection == LibraryQuickSection.PLAYLISTS) {
                                LibraryQuickSection.ALL_SONGS
                            } else {
                                LibraryQuickSection.PLAYLISTS
                            }
                        }
                    )
                }
            }

            val previewPlaylists = if (activeSection == LibraryQuickSection.PLAYLISTS) {
                sortedPlaylists
            } else {
                sortedPlaylists.take(3)
            }

            items(previewPlaylists, key = { "lib_pl_${it.id}" }) { pl ->
                val isLikedPl = pl.id == LikedTracksStore.MY_LIKED_PLAYLIST_ID ||
                    pl.name.equals(LikedTracksStore.MY_LIKED_PLAYLIST_NAME, ignoreCase = true)
                val matchedTracks = remember(pl.trackIds, tracks) {
                    val map = tracks.associateBy { it.id }
                    pl.trackIds.mapNotNull { map[it] }
                }
                val firstArt = matchedTracks.firstOrNull()?.artworkUri

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(
                            shape = RoundedCornerShape(14.dp),
                            thickness = GlassThickness.THIN,
                            tintColor = if (isLikedPl) AppleMusicCrimson else Color.White,
                            tintAlpha = if (isLikedPl) 0.14f else 0.04f,
                            borderWidth = 0.7.dp
                        )
                        .clickable {
                            matchedTracks.firstOrNull()?.let { first ->
                                onPlayTrack(first, matchedTracks)
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedVisibility(
                        visible = isEditMode && !isLikedPl,
                        enter = expandHorizontally(animationSpec = LiquidMotion.fluid()) + fadeIn(),
                        exit = shrinkHorizontally(animationSpec = LiquidMotion.fluid()) + fadeOut()
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onDeletePlaylist(pl.id)
                                }
                        ) {
                            AppleEditMinusBadgeIcon(size = 20.dp)
                        }
                    }

                    // Playlist Artwork Thumbnail
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isLikedPl) {
                                    Brush.linearGradient(listOf(AppleMusicCrimson, Color(0xFF9F1239)))
                                } else {
                                    Brush.linearGradient(listOf(Color(0xFF1D1D24), Color(0xFF121216)))
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLikedPl) {
                            AppleStarFavoriteIcon(isFavorite = true, activeTint = Color.White, size = 22.dp)
                        } else if (!firstArt.isNullOrBlank()) {
                            TrackArtworkThumbnail(
                                artworkUri = firstArt,
                                accentColor = AppleMusicCrimson,
                                size = 50.dp,
                                shape = RoundedCornerShape(10.dp),
                                iconSize = 20.dp
                            )
                        } else {
                            ApplePlaylistsIcon(tint = Color.White.copy(alpha = 0.65f), size = 22.dp)
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pl.name,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                textDirection = TextDirection.Content
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isFa) "${pl.trackIds.size} آهنگ" else "${pl.trackIds.size} songs",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }

                    if (isEditMode) {
                        AppleDragHandleIcon(size = 18.dp)
                    } else {
                        ApplePlaylistsIcon(tint = Color.White.copy(alpha = 0.45f), size = 18.dp)
                    }
                }
            }
        }

        // 4. Artists Section (when user selects Artists card)
        if (activeSection == LibraryQuickSection.ARTISTS && selectedArtistFilter == null) {
            items(uniqueArtists, key = { "artist_${it.key}" }) { (artistName, artistTracks) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(
                            shape = RoundedCornerShape(14.dp),
                            thickness = GlassThickness.THIN,
                            tintColor = Color.White,
                            tintAlpha = 0.04f,
                            borderWidth = 0.7.dp
                        )
                        .clickable {
                            selectedArtistFilter = artistName
                            activeSection = LibraryQuickSection.ALL_SONGS
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TrackArtworkThumbnail(
                        artworkUri = artistTracks.firstOrNull()?.artworkUri,
                        accentColor = AppleMusicCrimson,
                        size = 48.dp,
                        shape = CircleShape,
                        iconSize = 20.dp,
                        title = artistName,
                        artist = artistName,
                        trackId = artistTracks.firstOrNull()?.id ?: artistName
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = artistName,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isFa) "${artistTracks.size} آهنگ" else "${artistTracks.size} songs",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    AppleArtistsMicIcon(tint = AppleMusicCrimson.copy(alpha = 0.8f), size = 18.dp)
                }
            }
        }

        // 5. Songs Section Header + Sort Pills + Play All Button
        if (activeSection != LibraryQuickSection.PLAYLISTS && activeSection != LibraryQuickSection.ARTISTS) {
            item(key = "library_songs_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = when {
                                    selectedArtistFilter != null -> selectedArtistFilter!!
                                    activeSection == LibraryQuickSection.FAVORITES -> if (isFa) "علاقه‌مندی‌ها" else "Favorites"
                                    else -> if (isFa) "اخیراً اضافه شده" else "Recently Added"
                                },
                                style = MaterialTheme.typography.titleLarge.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 19.sp
                                )
                            )
                            if (selectedArtistFilter != null) {
                                Text(
                                    text = if (isFa) "نمایش همه آهنگ‌ها" else "Clear artist filter",
                                    color = AppleMusicCrimson,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable { selectedArtistFilter = null }
                                )
                            }
                        }

                        if (sortedTracks.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .height(34.dp)
                                    .liquidGlass(
                                        shape = RoundedCornerShape(50),
                                        thickness = GlassThickness.REGULAR,
                                        tintColor = AppleMusicCrimson,
                                        tintAlpha = 0.28f,
                                        borderWidth = 0.9.dp,
                                        accentColor = AppleMusicCrimson
                                    )
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onPlayTrack(sortedTracks.first(), sortedTracks)
                                    }
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Play All",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isFa) "پخش همه" else "Play All",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Sort Pills Row
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SortOption.values(), key = { it.name }, contentType = { "sort_pill" }) { option ->
                            val isSelected = selectedSort == option
                            Box(
                                modifier = Modifier
                                    .height(31.dp)
                                    .liquidGlass(
                                        shape = RoundedCornerShape(50),
                                        thickness = if (isSelected) GlassThickness.THICK else GlassThickness.THIN,
                                        tintColor = if (isSelected) AppleMusicCrimson else Color.White,
                                        tintAlpha = if (isSelected) 0.30f else 0.05f,
                                        borderWidth = 0.8.dp,
                                        accentColor = if (isSelected) AppleMusicCrimson else Color.White.copy(alpha = 0.2f)
                                    )
                                    .clickable { selectedSort = option }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = option.getLabel(lang),
                                    color = if (isSelected) Color.White else TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // 6. Track Rows with Animated Edit Mode Controls + LiveEqualizerBars
            items(sortedTracks, key = { it.id }, contentType = { "library_track_row" }) { track ->
                val isCurrent = currentTrackId == track.id
                val isDisintegrating = disintegratingTrackId == track.id

                Column(modifier = Modifier.fillMaxWidth()) {
                    AnimatedVisibility(
                        visible = !isDisintegrating,
                        exit = fadeOut(tween(380)) + shrinkVertically(tween(380))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isCurrent) AppleMusicCrimson.copy(alpha = 0.12f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    if (!isEditMode) onPlayTrack(track, sortedTracks)
                                }
                                .padding(horizontal = 6.dp, vertical = 7.dp)
                                .testTag("library_track_${track.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Animated Edit Mode Minus Delete Badge (Slides in smoothly with SPRING_FLUID)
                            AnimatedVisibility(
                                visible = isEditMode,
                                enter = expandHorizontally(animationSpec = LiquidMotion.fluid()) + fadeIn(),
                                exit = shrinkHorizontally(animationSpec = LiquidMotion.fluid()) + fadeOut()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(end = 10.dp)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            disintegratingTrackId = track.id
                                        }
                                ) {
                                    AppleEditMinusBadgeIcon(size = 20.dp)
                                }
                            }

                            Box(
                                modifier = Modifier.size(50.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                TrackArtworkThumbnail(
                                    artworkUri = track.artworkUri,
                                    accentColor = if (isCurrent) AppleMusicCrimson else palette.primary,
                                    size = 50.dp,
                                    shape = RoundedCornerShape(10.dp),
                                    iconSize = 22.dp,
                                    title = track.title,
                                    artist = track.artist,
                                    trackId = track.id
                                )
                                if (isCurrent) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.Black.copy(alpha = 0.56f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        LiveEqualizerBars(
                                            isPlaying = isPlaying,
                                            color = AppleMusicCrimson,
                                            modifier = Modifier.size(width = 18.dp, height = 16.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (isCurrent) AppleMusicCrimson else Color.White,
                                        fontSize = 15.sp,
                                        textDirection = TextDirection.Content
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = TextSecondary,
                                        fontSize = 12.5.sp,
                                        textDirection = TextDirection.Content
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            if (isEditMode) {
                                AppleDragHandleIcon(size = 20.dp)
                            } else {
                                Text(
                                    text = track.durationFormatted,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = TextSecondary,
                                        fontSize = 11.5.sp
                                    )
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                IconButton(
                                    onClick = { selectedTrackMenu = track },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    AppleMoreEllipsisIcon(tint = TextSecondary, size = 16.dp)
                                }
                            }
                        }
                    }

                    if (isDisintegrating) {
                        DisintegrationOverlay(
                            isDisintegrating = true,
                            primaryColor = palette.primary,
                            accentColor = AppleMusicCrimson,
                            onAnimationEnd = {
                                onDeleteTrack(track)
                                disintegratingTrackId = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp)
                        )
                    }
                }
            }
        }
    }

    selectedTrackMenu?.let { trk ->
        TrackActionSheet(
            track = trk,
            playlists = playlists,
            settings = settings,
            palette = palette,
            onDismiss = { selectedTrackMenu = null },
            onPlayNow = { onPlayTrack(it, tracks) },
            onPlayNext = { onPlayNext(it) },
            onAddToQueue = { onAddToQueue(it) },
            onToggleFavorite = { onToggleFavorite(it) },
            onAddToPlaylist = { pl, t -> onAddToPlaylist(pl, t) },
            onEditMetadata = { onEditMetadata(it) },
            onDeleteTrack = { t ->
                disintegratingTrackId = t.id
            }
        )
    }
}

/**
 * Exact 2-Column Rounded Liquid Glass Quick-Access Card matching Screen 1 Mockup:
 * - Bold white Persian/English label at top-start, Crimson SF icon at bottom-end, subtle count badge
 * - Tactile scale-down press animation (0.96) + subtle tilt wiggle in Edit Mode
 */
@Composable
private fun LibraryQuickGlassCard(
    title: String,
    countText: String,
    isSelected: Boolean,
    isEditMode: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1.0f,
        animationSpec = LiquidMotion.snappy(),
        label = "quickCardScale"
    )

    val wiggle = rememberInfiniteTransition(label = "editWiggle")
    val wiggleAngle by wiggle.animateFloat(
        initialValue = -0.9f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(160, easing = LinearEasing),
            repeatMode = AnimRepeatMode.Reverse
        ),
        label = "wiggleAngle"
    )

    Box(
        modifier = modifier
            .height(92.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = if (isEditMode) wiggleAngle else 0f
            }
            .liquidGlass(
                shape = RoundedCornerShape(16.dp),
                thickness = if (isSelected) GlassThickness.THICK else GlassThickness.REGULAR,
                tintColor = if (isSelected) AppleMusicCrimson else Color(0xFF1A1A20),
                tintAlpha = if (isSelected) 0.22f else 0.08f,
                borderWidth = if (isSelected) 1.1.dp else 0.85.dp,
                accentColor = if (isSelected) AppleMusicCrimson else Color.White.copy(alpha = 0.25f)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = countText,
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.BottomEnd
            ) {
                icon()
            }
        }
    }
}
