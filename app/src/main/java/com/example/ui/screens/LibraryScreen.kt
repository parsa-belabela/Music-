package com.example.ui.screens

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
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
import com.example.ui.theme.*
import com.example.util.Localization
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
 * Liquid Glass Library Screen matching Reference Screenshot 4 + Bespoke Track Deletion Animation:
 * - Bold "Library" header + circular glass Rescan button + "Edit" / "Done" action
 * - Frosted Liquid Glass capsule search bar
 * - 2x2 Liquid Glass Stat Cards (Playlists, Songs, Artists, Favorites) with top-right counts & bottom-right coral icons
 * - "Playlists" + "See All" with featured "My Liked Music" Liquid Glass row
 * - "Recently Added" + frosted "Play All" pill + sort filter pills
 * - Individual frosted Liquid Glass track cards with bespoke deletion animation (scale-down + left slide with
 *   directional horizontal motion blur + opacity fade + smooth height collapse)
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
    val scope = rememberCoroutineScope()
    var selectedSort by remember { mutableStateOf(SortOption.DATE_ADDED) }
    var activeSection by remember { mutableStateOf(LibraryQuickSection.ALL_SONGS) }
    var isEditMode by remember { mutableStateOf(false) }
    var filterQuery by remember { mutableStateOf("") }
    var selectedTrackMenu by remember { mutableStateOf<Track?>(null) }
    var trackForPlaylistPicker by remember { mutableStateOf<Track?>(null) }
    var selectedArtistFilter by remember { mutableStateOf<String?>(null) }
    var selectedPlaylistForDetail by remember { mutableStateOf<Playlist?>(null) }

    // Track IDs currently executing the bespoke deletion animation (slide left + motion blur + height collapse)
    val deletingTrackIds = remember { mutableStateListOf<String>() }
    val hiddenAfterAnimIds = remember { mutableStateListOf<String>() }

    val triggerAnimatedTrackDelete: (Track) -> Unit = { track ->
        if (track.id !in deletingTrackIds) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            deletingTrackIds.add(track.id)
            scope.launch {
                // Phase 1: Scale down + directional horizontal blur slide left (280ms)
                delay(290L)
                // Phase 2: Smooth height collapse (220ms)
                hiddenAfterAnimIds.add(track.id)
                delay(230L)
                // Phase 3: Commit genuine permanent deletion (Room + DeletedTracksStore + Queue + Playlists)
                onDeleteTrack(track)
                deletingTrackIds.remove(track.id)
                hiddenAfterAnimIds.remove(track.id)
            }
        }
    }

    BackHandler(
        enabled = selectedPlaylistForDetail != null ||
            trackForPlaylistPicker != null ||
            selectedTrackMenu != null ||
            selectedArtistFilter != null ||
            filterQuery.isNotBlank() ||
            isEditMode ||
            activeSection != LibraryQuickSection.ALL_SONGS
    ) {
        when {
            selectedPlaylistForDetail != null -> selectedPlaylistForDetail = null
            trackForPlaylistPicker != null -> trackForPlaylistPicker = null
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
    val coralAccent = Color(0xFFFF4D67)

    val likedPlaylistTracks by LikedTracksStore.likedTracksFlow.collectAsState()
    val favoriteTracks = remember(tracks) { tracks.filter { it.isFavorite } }
    val uniqueArtists = remember(tracks) {
        tracks.groupBy { it.artist.ifBlank { if (isFa) "ناشناس" else "Unknown Artist" } }
            .entries
            .sortedByDescending { it.value.size }
    }

    val myLikedPlaylist = remember(playlists, likedPlaylistTracks) {
        playlists.firstOrNull {
            it.id == LikedTracksStore.MY_LIKED_PLAYLIST_ID ||
                it.name.equals(LikedTracksStore.MY_LIKED_PLAYLIST_NAME, ignoreCase = true)
        } ?: Playlist(
            id = LikedTracksStore.MY_LIKED_PLAYLIST_ID,
            name = LikedTracksStore.MY_LIKED_PLAYLIST_NAME,
            description = if (isFa) "آهنگ‌های لایک شده شما" else "Your liked songs",
            trackIds = likedPlaylistTracks.map { it.id }
        )
    }

    val sortedTracks = remember(tracks, selectedSort, filterQuery, activeSection, selectedArtistFilter) {
        val base = when {
            selectedArtistFilter != null -> tracks.filter { it.artist == selectedArtistFilter }
            activeSection == LibraryQuickSection.FAVORITES -> tracks.filter { it.isFavorite }
            else -> tracks
        }
        val filtered = if (filterQuery.isBlank()) base else {
            val q = filterQuery.trim().lowercase()
            base.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q)
            }
        }
        when (selectedSort) {
            SortOption.DATE_ADDED -> filtered.sortedByDescending { it.dateAdded }
            SortOption.TITLE -> filtered.sortedBy { it.title.lowercase() }
            SortOption.ARTIST -> filtered.sortedBy { it.artist.lowercase() }
            SortOption.DURATION -> filtered.sortedByDescending { it.durationMs }
        }
    }

    // If viewing a playlist detail inside Library
    selectedPlaylistForDetail?.let { pl ->
        val latestPl = playlists.firstOrNull { it.id == pl.id } ?: pl
        PlaylistDetailSheet(
            playlist = latestPl,
            allTracks = tracks,
            favoriteTracks = favoriteTracks,
            settings = settings,
            palette = palette,
            onDismiss = { selectedPlaylistForDetail = null },
            onPlayTrack = { trk, list -> onPlayTrack(trk, list) },
            onPlayAll = { list -> list.firstOrNull()?.let { onPlayTrack(it, list) } },
            onShuffleAll = { list ->
                val shuffled = list.shuffled()
                shuffled.firstOrNull()?.let { onPlayTrack(it, shuffled) }
            },
            onAddTracksToPlaylist = { _, _ -> },
            onRemoveTrackFromPlaylist = { plId, trkId -> onRemoveTrackFromPlaylist(plId, trkId) },
            onRenamePlaylist = { _, _ -> },
            onDeletePlaylist = { plId ->
                onDeletePlaylist(plId)
                selectedPlaylistForDetail = null
            },
            playlists = playlists,
            playbackState = playbackState,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onToggleFavorite = onToggleFavorite,
            onAddTrackToOtherPlaylist = onAddToPlaylist,
            onEditTrackMetadata = onEditMetadata,
            onShareLyricsCard = onShareTrack,
            bottomPadding = bottomPadding
        )
        return
    }

    // Rescan rotation animation
    val spinTransition = rememberInfiniteTransition(label = "libRescanSpin")
    val spinAngle by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "libRescanAngle"
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("library_screen_list"),
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = maxOf(bottomPadding + 28.dp, 152.dp)
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Header: Bold "Library" + Circular Glass Rescan + "Edit" / "Done"
        item(key = "lib_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (selectedArtistFilter != null) selectedArtistFilter!!
                    else Localization.getString("library", lang),
                    color = Color.White,
                    fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 30.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedArtistFilter != null) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .liquidGlass(shape = CircleShape, thickness = GlassThickness.THIN)
                                .clickable { selectedArtistFilter = null }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = if (isFa) "بازگشت" else "Back",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Circular Frosted Rescan Button
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .iosTouchFlex(pressedScale = 0.92f)
                            .liquidGlass(
                                shape = CircleShape,
                                thickness = GlassThickness.THIN,
                                borderWidth = 1.dp,
                                accentColor = Color.White.copy(alpha = 0.36f)
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRescanMedia()
                            }
                            .testTag("library_rescan_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = if (isFa) "اسکن مجدد" else "Rescan Library",
                            tint = Color.White,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer {
                                    rotationZ = if (isScanningMedia) spinAngle else 0f
                                }
                        )
                    }

                    // "Edit" / "Done" text button
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isEditMode = !isEditMode
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("library_edit_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isEditMode) (if (isFa) "انجام شد" else "Done")
                            else (if (isFa) "ویرایش" else "Edit"),
                            color = if (isEditMode) coralAccent else Color.White,
                            fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        )
                    }
                }
            }
        }

        // 2. Frosted Liquid Glass Capsule Search Bar
        item(key = "lib_search_bar") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(50.dp)
                    .liquidGlass(
                        shape = RoundedCornerShape(25.dp),
                        thickness = GlassThickness.THIN,
                        tintColor = palette.mutedMid,
                        tintAlpha = 0.16f,
                        borderWidth = 1.dp,
                        accentColor = Color.White.copy(alpha = 0.32f)
                    )
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (filterQuery.isEmpty()) {
                            Text(
                                text = if (isFa) "جستجو در آهنگ‌ها، هنرمندان، آلبوم‌ها..." else "Search tracks, artists, albums...",
                                color = Color.White.copy(alpha = 0.56f),
                                fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                                fontSize = 14.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = filterQuery,
                            onValueChange = { filterQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Color.White,
                                fontFamily = dualScriptFontFamily(filterQuery),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(Color.White),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("library_search_input")
                        )
                    }
                    if (filterQuery.isNotEmpty()) {
                        IconButton(onClick = { filterQuery = "" }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // 3. 2x2 Liquid Glass Stat Cards (Playlists, Songs, Artists, Favorites — Exact Screenshot 4 Style)
        if (filterQuery.isBlank() && selectedArtistFilter == null) {
            item(key = "lib_stat_grid") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LibraryStatGlassCard(
                            title = if (isFa) "پلی‌لیست‌ها" else "Playlists",
                            count = playlists.size.coerceAtLeast(1),
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            iconColor = coralAccent,
                            selected = activeSection == LibraryQuickSection.PLAYLISTS,
                            palette = palette,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activeSection = if (activeSection == LibraryQuickSection.PLAYLISTS) LibraryQuickSection.ALL_SONGS else LibraryQuickSection.PLAYLISTS
                            },
                            modifier = Modifier.weight(1f)
                        )
                        LibraryStatGlassCard(
                            title = if (isFa) "آهنگ‌ها" else "Songs",
                            count = tracks.size,
                            icon = Icons.Rounded.MusicNote,
                            iconColor = coralAccent,
                            selected = activeSection == LibraryQuickSection.ALL_SONGS,
                            palette = palette,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activeSection = LibraryQuickSection.ALL_SONGS
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LibraryStatGlassCard(
                            title = if (isFa) "هنرمندان" else "Artists",
                            count = uniqueArtists.size,
                            icon = Icons.Rounded.PersonSearch,
                            iconColor = coralAccent,
                            selected = activeSection == LibraryQuickSection.ARTISTS,
                            palette = palette,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activeSection = if (activeSection == LibraryQuickSection.ARTISTS) LibraryQuickSection.ALL_SONGS else LibraryQuickSection.ARTISTS
                            },
                            modifier = Modifier.weight(1f)
                        )
                        LibraryStatGlassCard(
                            title = if (isFa) "علاقه‌مندی‌ها" else "Favorites",
                            count = favoriteTracks.size,
                            icon = Icons.Rounded.Star,
                            iconColor = coralAccent,
                            selected = activeSection == LibraryQuickSection.FAVORITES,
                            palette = palette,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activeSection = if (activeSection == LibraryQuickSection.FAVORITES) LibraryQuickSection.ALL_SONGS else LibraryQuickSection.FAVORITES
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 4. Featured "Playlists" Section + "My Liked Music" Glass Row (Matches Screenshot 4)
            if (activeSection == LibraryQuickSection.ALL_SONGS || activeSection == LibraryQuickSection.PLAYLISTS) {
                item(key = "lib_playlists_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isFa) "پلی‌لیست‌ها" else "Playlists",
                            color = Color.White,
                            fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                        Text(
                            text = if (isFa) "مشاهده همه" else "See All",
                            color = Color.White.copy(alpha = 0.78f),
                            fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    activeSection = if (activeSection == LibraryQuickSection.PLAYLISTS) LibraryQuickSection.ALL_SONGS else LibraryQuickSection.PLAYLISTS
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                item(key = "lib_my_liked_row") {
                    val likedCount = maxOf(myLikedPlaylist.trackIds.size, likedPlaylistTracks.size)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .iosTouchFlex(pressedScale = 0.97f)
                            .liquidGlass(
                                shape = RoundedCornerShape(20.dp),
                                thickness = GlassThickness.THIN,
                                tintColor = palette.mutedMid,
                                tintAlpha = 0.22f,
                                borderWidth = 1.dp,
                                accentColor = Color.White.copy(alpha = 0.30f)
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedPlaylistForDetail = myLikedPlaylist
                            }
                            .padding(horizontal = 12.dp, vertical = 11.dp)
                            .testTag("library_liked_playlist_card"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Coral-Crimson Star Badge matching Screenshot 4
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFFFF5C77), Color(0xFFE11D48))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = myLikedPlaylist.name,
                                color = Color.White,
                                fontFamily = dualScriptFontFamily(myLikedPlaylist.name),
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isFa) "$likedCount آهنگ" else "$likedCount songs",
                                color = Color.White.copy(alpha = 0.66f),
                                fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                                fontSize = 13.sp
                            )
                        }

                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                            contentDescription = "Open Playlist",
                            tint = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                // Show additional custom playlists when Playlists section is expanded
                if (activeSection == LibraryQuickSection.PLAYLISTS) {
                    val otherPlaylists = playlists.filter { it.id != myLikedPlaylist.id }
                    items(otherPlaylists, key = { "lib_pl_${it.id}" }) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .iosTouchFlex(pressedScale = 0.97f)
                                .liquidGlass(
                                    shape = RoundedCornerShape(18.dp),
                                    thickness = GlassThickness.THIN,
                                    tintColor = palette.mutedMid,
                                    tintAlpha = 0.16f
                                )
                                .clickable { selectedPlaylistForDetail = pl }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.vibrantAccent.copy(alpha = 0.28f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                    contentDescription = null,
                                    tint = Color.White
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pl.name,
                                    color = Color.White,
                                    fontFamily = dualScriptFontFamily(pl.name),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.5.sp
                                )
                                Text(
                                    text = if (isFa) "${pl.trackIds.size} آهنگ" else "${pl.trackIds.size} songs",
                                    color = Color.White.copy(alpha = 0.64f),
                                    fontSize = 12.5.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Artists Section View
        if (activeSection == LibraryQuickSection.ARTISTS && selectedArtistFilter == null) {
            items(uniqueArtists, key = { "lib_artist_${it.key}" }) { (artistName, artistTracks) ->
                val sampleArt = artistTracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .iosTouchFlex(pressedScale = 0.97f)
                        .liquidGlass(
                            shape = RoundedCornerShape(18.dp),
                            thickness = GlassThickness.THIN,
                            tintColor = palette.mutedMid,
                            tintAlpha = 0.18f
                        )
                        .clickable {
                            selectedArtistFilter = artistName
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtistAvatar(
                        artistName = artistName,
                        fallbackArtworkUri = sampleArt,
                        accentColor = palette.vibrantAccent,
                        size = 48.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = artistName,
                            color = Color.White,
                            fontFamily = dualScriptFontFamily(artistName),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isFa) "${artistTracks.size} آهنگ" else "${artistTracks.size} songs",
                            color = Color.White.copy(alpha = 0.64f),
                            fontSize = 12.5.sp
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.55f)
                    )
                }
            }
        } else {
            // 5. "Recently Added" Header + Frosted "Play All" Pill + Sort Filter Pills
            item(key = "lib_tracks_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                selectedArtistFilter != null -> if (isFa) "آهنگ‌ها" else "Songs"
                                activeSection == LibraryQuickSection.FAVORITES -> if (isFa) "علاقه‌مندی‌ها" else "Favorites"
                                else -> selectedSort.getLabel(lang)
                            },
                            color = Color.White,
                            fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 21.sp
                        )

                        if (sortedTracks.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .iosTouchFlex(pressedScale = 0.94f)
                                    .liquidGlass(
                                        shape = RoundedCornerShape(20.dp),
                                        thickness = GlassThickness.THIN,
                                        tintColor = palette.mutedMid,
                                        tintAlpha = 0.24f,
                                        borderWidth = 1.dp,
                                        accentColor = Color.White.copy(alpha = 0.36f)
                                    )
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onPlayTrack(sortedTracks.first(), sortedTracks)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                    .testTag("library_play_all_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isFa) "پخش همه" else "Play All",
                                    color = Color.White,
                                    fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    // Sort Filter Pills Row
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(SortOption.entries) { option ->
                            val isSelected = selectedSort == option
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .iosTouchFlex(pressedScale = 0.95f)
                                    .liquidGlass(
                                        shape = RoundedCornerShape(18.dp),
                                        thickness = if (isSelected) GlassThickness.REGULAR else GlassThickness.THIN,
                                        tintColor = if (isSelected) Color.White else palette.mutedMid,
                                        tintAlpha = if (isSelected) 0.26f else 0.12f,
                                        borderWidth = if (isSelected) 1.dp else 0.8.dp,
                                        accentColor = if (isSelected) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.24f)
                                    )
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedSort = option
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                    .testTag("sort_pill_${option.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = option.getLabel(lang),
                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.72f),
                                    fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }

            // 6. Individual Frosted Liquid Glass Track Cards with Bespoke Deletion Animation
            items(sortedTracks, key = { it.id }) { track ->
                val isDeleting = track.id in deletingTrackIds
                val isCollapsed = track.id in hiddenAfterAnimIds
                val isCurrent = track.id == currentTrackId

                AnimatedVisibility(
                    visible = !isCollapsed,
                    exit = shrinkVertically(
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = 340f),
                        shrinkTowards = Alignment.Top
                    ) + fadeOut(tween(180))
                ) {
                    val slideProgress by animateFloatAsState(
                        targetValue = if (isDeleting) 1f else 0f,
                        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                        label = "trackDeleteSlide_${track.id}"
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .graphicsLayer {
                                val p = slideProgress
                                translationX = -p * size.width * 1.15f
                                scaleX = 1f - (p * 0.08f)
                                scaleY = 1f - (p * 0.08f)
                                alpha = (1f - p * 1.05f).coerceIn(0f, 1f)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && p > 0.02f) {
                                    val blurX = (p * 34f).coerceAtLeast(0.1f)
                                    renderEffect = RenderEffect
                                        .createBlurEffect(blurX, 0.5f, Shader.TileMode.DECAL)
                                        .asComposeRenderEffect()
                                }
                            }
                            .iosTouchFlex(pressedScale = 0.97f)
                            .liquidGlass(
                                shape = RoundedCornerShape(18.dp),
                                thickness = if (isCurrent) GlassThickness.REGULAR else GlassThickness.THIN,
                                tintColor = if (isCurrent) palette.vibrantAccent else palette.mutedMid,
                                tintAlpha = if (isCurrent) 0.26f else 0.16f,
                                borderWidth = if (isCurrent) 1.1.dp else 0.9.dp,
                                accentColor = if (isCurrent) Color.White.copy(alpha = 0.50f) else Color.White.copy(alpha = 0.28f)
                            )
                            .clickable(enabled = !isDeleting) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPlayTrack(track, sortedTracks)
                            }
                            .padding(horizontal = 11.dp, vertical = 9.dp)
                            .testTag("library_track_card_${track.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Edit Mode Delete Badge
                        AnimatedVisibility(
                            visible = isEditMode,
                            enter = expandHorizontally(LiquidMotion.fluid()) + fadeIn(),
                            exit = shrinkHorizontally(LiquidMotion.fluid()) + fadeOut()
                        ) {
                            IconButton(
                                onClick = { triggerAnimatedTrackDelete(track) },
                                modifier = Modifier.testTag("library_delete_badge_${track.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(coralAccent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Remove,
                                        contentDescription = if (isFa) "حذف آهنگ" else "Delete track",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        // Rounded Square Artwork Thumbnail
                        Box(
                            modifier = Modifier.size(50.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            TrackArtworkThumbnail(
                                artworkUri = track.artworkUri,
                                accentColor = palette.vibrantAccent,
                                size = 50.dp,
                                shape = RoundedCornerShape(12.dp),
                                iconSize = 22.dp,
                                title = track.title,
                                artist = track.artist,
                                trackId = track.id
                            )
                            if (isCurrent && isPlaying) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.Black.copy(alpha = 0.34f)),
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

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = Color.White,
                                fontFamily = dualScriptFontFamily(track.title),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = track.artist,
                                color = Color.White.copy(alpha = 0.66f),
                                fontFamily = dualScriptFontFamily(track.artist),
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = formatDurationMs(track.durationMs),
                            color = Color.White.copy(alpha = 0.62f),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )

                        IconButton(
                            onClick = { selectedTrackMenu = track },
                            modifier = Modifier.testTag("library_track_more_${track.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreHoriz,
                                contentDescription = if (isFa) "گزینه‌های آهنگ" else "Track options",
                                tint = Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Track Action Sheet (including working animated Delete Track!)
    selectedTrackMenu?.let { trk ->
        ModalBottomSheet(
            onDismissRequest = { selectedTrackMenu = null },
            containerColor = Color(0xF00E1B20),
            contentColor = Color.White,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 10.dp)
                ) {
                    TrackArtworkThumbnail(
                        artworkUri = trk.artworkUri,
                        accentColor = palette.vibrantAccent,
                        size = 48.dp,
                        shape = RoundedCornerShape(10.dp),
                        title = trk.title,
                        artist = trk.artist,
                        trackId = trk.id
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = trk.title,
                            color = Color.White,
                            fontFamily = dualScriptFontFamily(trk.title),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = trk.artist,
                            color = Color.White.copy(alpha = 0.66f),
                            fontFamily = dualScriptFontFamily(trk.artist),
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                }

                LibrarySheetActionRow(
                    icon = Icons.Rounded.SkipNext,
                    label = if (isFa) "پخش بعدی" else "Play Next"
                ) {
                    selectedTrackMenu = null
                    onPlayNext(trk)
                }
                LibrarySheetActionRow(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    label = if (isFa) "افزودن به صف پخش" else "Add to Queue"
                ) {
                    selectedTrackMenu = null
                    onAddToQueue(trk)
                }
                LibrarySheetActionRow(
                    icon = if (trk.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    label = if (trk.isFavorite) (if (isFa) "حذف از علاقه‌مندی‌ها" else "Remove Favorite")
                    else (if (isFa) "افزودن به علاقه‌مندی‌ها" else "Add to Favorites"),
                    tint = if (trk.isFavorite) Color(0xFFFFD60A) else Color.White
                ) {
                    selectedTrackMenu = null
                    onToggleFavorite(trk)
                }
                LibrarySheetActionRow(
                    icon = Icons.Rounded.PlaylistAdd,
                    label = if (isFa) "افزودن به پلی‌لیست" else "Add to Playlist"
                ) {
                    selectedTrackMenu = null
                    trackForPlaylistPicker = trk
                }
                LibrarySheetActionRow(
                    icon = Icons.Rounded.IosShare,
                    label = if (isFa) "اشتراک‌گذاری کارت آهنگ" else "Share Lyric Card"
                ) {
                    selectedTrackMenu = null
                    onShareTrack(trk)
                }
                LibrarySheetActionRow(
                    icon = Icons.Rounded.Edit,
                    label = if (isFa) "ویرایش اطلاعات" else "Edit Metadata"
                ) {
                    selectedTrackMenu = null
                    onEditMetadata(trk)
                }
                LibrarySheetActionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    label = if (isFa) "حذف آهنگ" else "Delete Track",
                    tint = coralAccent
                ) {
                    selectedTrackMenu = null
                    triggerAnimatedTrackDelete(trk)
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    // Add to Playlist Picker Modal inside Library
    trackForPlaylistPicker?.let { trk ->
        ModalBottomSheet(
            onDismissRequest = { trackForPlaylistPicker = null },
            containerColor = Color(0xF00E1B20),
            contentColor = Color.White,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (isFa) "انتخاب پلی‌لیست" else "Choose Playlist",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                playlists.forEach { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable {
                                onAddToPlaylist(pl, trk)
                                trackForPlaylistPicker = null
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(pl.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun LibraryStatGlassCard(
    title: String,
    count: Int,
    icon: ImageVector,
    iconColor: Color,
    selected: Boolean,
    palette: AmbientPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(96.dp)
            .iosTouchFlex(pressedScale = 0.96f)
            .liquidGlass(
                shape = RoundedCornerShape(22.dp),
                thickness = if (selected) GlassThickness.REGULAR else GlassThickness.THIN,
                tintColor = if (selected) palette.vibrantAccent else palette.mutedMid,
                tintAlpha = if (selected) 0.28f else 0.18f,
                borderWidth = if (selected) 1.2.dp else 1.dp,
                accentColor = if (selected) Color.White.copy(alpha = 0.52f) else Color.White.copy(alpha = 0.30f)
            )
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Text(
            text = title,
            color = Color.White,
            fontFamily = dualScriptFontFamily(title),
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            modifier = Modifier.align(Alignment.TopStart)
        )
        Text(
            text = count.toString(),
            color = Color.White.copy(alpha = 0.72f),
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            modifier = Modifier.align(Alignment.TopEnd)
        )
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = iconColor,
            modifier = Modifier
                .size(28.dp)
                .align(Alignment.BottomEnd)
        )
    }
}

@Composable
private fun LibrarySheetActionRow(
    icon: ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            color = tint,
            fontFamily = dualScriptFontFamily(label),
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp
        )
    }
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "$min:${sec.toString().padStart(2, '0')}"
}
