package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AmbientPalette
import com.example.data.model.*
import com.example.ui.components.ArtistAvatar
import com.example.ui.components.LiveEqualizerBars
import com.example.ui.components.TrackArtworkThumbnail
import com.example.ui.theme.*

/**
 * 100% Local-First Search & Discovery Hub (Zero Cloudflare / Online Audio Streaming):
 * - Frosted Liquid Glass capsule search bar filtering local tracks, artists, and albums instantly
 * - Featured Local Artists horizontal showcase + full Local Artist Detail View
 * - Randomized "Discover From Your Library" track mixes with one-tap refresh
 */
@Composable
fun SearchScreen(
    tracks: List<Track>,
    playlists: List<Playlist>,
    playbackState: PlaybackState,
    palette: AmbientPalette,
    appSettings: AppSettings = AppSettings(),
    onPlayTrack: (Track, List<Track>) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit = {},
    onPauseOfflinePlayer: () -> Unit = {},
    bottomPadding: Dp = 120.dp,
    modifier: Modifier = Modifier
) {
    val isFa = appSettings.language == AppLanguage.PERSIAN
    val haptic = LocalHapticFeedback.current

    var query by remember { mutableStateOf("") }
    var selectedArtist by remember { mutableStateOf<String?>(null) }
    var shuffleSeed by remember { mutableIntStateOf(1) }

    BackHandler(enabled = selectedArtist != null || query.isNotBlank()) {
        when {
            selectedArtist != null -> selectedArtist = null
            query.isNotBlank() -> query = ""
        }
    }

    val artistGroups = remember(tracks) {
        tracks.groupBy { it.artist.ifBlank { if (isFa) "ناشناس" else "Unknown Artist" } }
            .entries
            .sortedByDescending { it.value.size }
    }

    val discoveryTracks = remember(tracks, shuffleSeed) {
        tracks.shuffled(java.util.Random(shuffleSeed.toLong() * 31L + tracks.size)).take(14)
    }

    val matchingTracks = remember(tracks, query) {
        if (query.isBlank()) emptyList()
        else {
            val q = query.trim().lowercase()
            tracks.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q)
            }
        }
    }

    val matchingArtists = remember(artistGroups, query) {
        if (query.isBlank()) emptyList()
        else {
            val q = query.trim().lowercase()
            artistGroups.filter { it.key.lowercase().contains(q) }.take(10)
        }
    }

    // Local Artist Detail View
    if (selectedArtist != null) {
        val artistName = selectedArtist!!
        val artistTracks = remember(tracks, artistName) {
            tracks.filter { it.artist.equals(artistName, ignoreCase = true) }
        }
        val sampleArt = artistTracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri

        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(top = 12.dp, bottom = maxOf(bottomPadding + 28.dp, 152.dp)),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "artist_detail_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .liquidGlass(shape = CircleShape, thickness = GlassThickness.THIN)
                                .clickable { selectedArtist = null }
                                .testTag("search_artist_back"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    ArtistAvatar(
                        artistName = artistName,
                        fallbackArtworkUri = sampleArt,
                        accentColor = palette.vibrantAccent,
                        size = 112.dp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = artistName,
                        color = Color.White,
                        fontFamily = dualScriptFontFamily(artistName),
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = if (isFa) "${artistTracks.size} آهنگ محلی" else "${artistTracks.size} local songs",
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 13.5.sp
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .iosTouchFlex(pressedScale = 0.95f)
                                .liquidGlass(
                                    shape = RoundedCornerShape(22.dp),
                                    thickness = GlassThickness.REGULAR,
                                    tintColor = palette.vibrantAccent,
                                    tintAlpha = 0.34f
                                )
                                .clickable {
                                    artistTracks.firstOrNull()?.let { onPlayTrack(it, artistTracks) }
                                }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White)
                            Text(
                                text = if (isFa) "پخش" else "Play",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }

                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .iosTouchFlex(pressedScale = 0.95f)
                                .liquidGlass(
                                    shape = RoundedCornerShape(22.dp),
                                    thickness = GlassThickness.THIN
                                )
                                .clickable {
                                    val shuffled = artistTracks.shuffled()
                                    shuffled.firstOrNull()?.let { onPlayTrack(it, shuffled) }
                                }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = Color.White)
                            Text(
                                text = if (isFa) "تصادفی" else "Shuffle",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            items(artistTracks, key = { "art_trk_${it.id}" }) { trk ->
                LocalSearchTrackCard(
                    track = trk,
                    isCurrent = playbackState.currentTrack?.id == trk.id,
                    isPlaying = playbackState.isPlaying,
                    palette = palette,
                    onClick = { onPlayTrack(trk, artistTracks) },
                    onPlayNext = { onPlayNext(trk) }
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("local_search_screen"),
        contentPadding = PaddingValues(top = 14.dp, bottom = maxOf(bottomPadding + 28.dp, 152.dp)),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Header
        item(key = "search_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isFa) "جستجو و کشف" else "Search",
                    color = Color.White,
                    fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 30.sp
                )

                // Frosted Liquid Glass Capsule Search Bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .liquidGlass(
                            shape = RoundedCornerShape(26.dp),
                            thickness = GlassThickness.THIN,
                            tintColor = palette.mutedMid,
                            tintAlpha = 0.20f,
                            borderWidth = 1.dp,
                            accentColor = Color.White.copy(alpha = 0.36f)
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
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text(
                                    text = if (isFa) "جستجوی آهنگ، خواننده یا آلبوم در گوشی..." else "Search local tracks, artists, albums...",
                                    color = Color.White.copy(alpha = 0.56f),
                                    fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                                    fontSize = 14.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = Color.White,
                                    fontFamily = dualScriptFontFamily(query),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                cursorBrush = SolidColor(Color.White),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("search_input_field")
                            )
                        }
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear",
                                    tint = Color.White.copy(alpha = 0.75f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (query.isBlank()) {
            // 2. Featured Local Artists Horizontal Cards
            if (artistGroups.isNotEmpty()) {
                item(key = "featured_local_artists") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = if (isFa) "هنرمندان کتابخانه شما" else "Featured Local Artists",
                            color = Color.White,
                            fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            modifier = Modifier.padding(horizontal = 18.dp)
                        )

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(artistGroups.take(15), key = { "feat_art_${it.key}" }) { (artistName, artistTracks) ->
                                val sampleArt = artistTracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
                                Column(
                                    modifier = Modifier
                                        .width(122.dp)
                                        .iosTouchFlex(pressedScale = 0.95f)
                                        .liquidGlass(
                                            shape = RoundedCornerShape(22.dp),
                                            thickness = GlassThickness.THIN,
                                            tintColor = palette.mutedMid,
                                            tintAlpha = 0.18f
                                        )
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedArtist = artistName
                                        }
                                        .padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    ArtistAvatar(
                                        artistName = artistName,
                                        fallbackArtworkUri = sampleArt,
                                        accentColor = palette.vibrantAccent,
                                        size = 76.dp
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = artistName,
                                        color = Color.White,
                                        fontFamily = dualScriptFontFamily(artistName),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = if (isFa) "${artistTracks.size} آهنگ" else "${artistTracks.size} songs",
                                        color = Color.White.copy(alpha = 0.62f),
                                        fontSize = 11.5.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Randomized Local Track Recommendations ("Discover From Your Library")
            if (discoveryTracks.isNotEmpty()) {
                item(key = "local_discover_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isFa) "کشف از آرشیو شما" else "Discover From Your Library",
                            color = Color.White,
                            fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )

                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .iosTouchFlex(pressedScale = 0.94f)
                                .liquidGlass(shape = RoundedCornerShape(18.dp), thickness = GlassThickness.THIN)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    shuffleSeed++
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("search_refresh_mix"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (isFa) "میکس جدید" else "Shuffle Mix",
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                items(discoveryTracks, key = { "disc_${it.id}" }) { trk ->
                    LocalSearchTrackCard(
                        track = trk,
                        isCurrent = playbackState.currentTrack?.id == trk.id,
                        isPlaying = playbackState.isPlaying,
                        palette = palette,
                        onClick = { onPlayTrack(trk, discoveryTracks) },
                        onPlayNext = { onPlayNext(trk) }
                    )
                }
            }
        } else {
            // Instant Local Search Results
            if (matchingArtists.isNotEmpty()) {
                item(key = "search_matching_artists") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isFa) "هنرمندان" else "Artists",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            modifier = Modifier.padding(horizontal = 18.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(matchingArtists, key = { "m_art_${it.key}" }) { (artistName, artistTracks) ->
                                Row(
                                    modifier = Modifier
                                        .iosTouchFlex(pressedScale = 0.96f)
                                        .liquidGlass(shape = RoundedCornerShape(20.dp), thickness = GlassThickness.THIN)
                                        .clickable { selectedArtist = artistName }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ArtistAvatar(
                                        artistName = artistName,
                                        fallbackArtworkUri = artistTracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                                        accentColor = palette.vibrantAccent,
                                        size = 38.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = artistName,
                                            color = Color.White,
                                            fontFamily = dualScriptFontFamily(artistName),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            text = if (isFa) "${artistTracks.size} آهنگ" else "${artistTracks.size} songs",
                                            color = Color.White.copy(alpha = 0.65f),
                                            fontSize = 11.5.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (matchingTracks.isNotEmpty()) {
                item(key = "search_tracks_heading") {
                    Text(
                        text = if (isFa) "آهنگ‌ها (${matchingTracks.size})" else "Songs (${matchingTracks.size})",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )
                }

                items(matchingTracks, key = { "res_${it.id}" }) { trk ->
                    LocalSearchTrackCard(
                        track = trk,
                        isCurrent = playbackState.currentTrack?.id == trk.id,
                        isPlaying = playbackState.isPlaying,
                        palette = palette,
                        onClick = { onPlayTrack(trk, matchingTracks) },
                        onPlayNext = { onPlayNext(trk) }
                    )
                }
            } else if (matchingArtists.isEmpty()) {
                item(key = "search_no_results") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 24.dp)
                            .liquidGlass(shape = RoundedCornerShape(22.dp), thickness = GlassThickness.THIN)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isFa) "آهنگی با این عبارت در گوشی یافت نشد." else "No local tracks matched your search.",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalSearchTrackCard(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    palette: AmbientPalette,
    onClick: () -> Unit,
    onPlayNext: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .iosTouchFlex(pressedScale = 0.97f)
            .liquidGlass(
                shape = RoundedCornerShape(18.dp),
                thickness = if (isCurrent) GlassThickness.REGULAR else GlassThickness.THIN,
                tintColor = if (isCurrent) palette.vibrantAccent else palette.mutedMid,
                tintAlpha = if (isCurrent) 0.26f else 0.16f
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            TrackArtworkThumbnail(
                artworkUri = track.artworkUri,
                accentColor = palette.vibrantAccent,
                size = 48.dp,
                shape = RoundedCornerShape(12.dp),
                iconSize = 20.dp,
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
            Text(
                text = track.artist,
                color = Color.White.copy(alpha = 0.66f),
                fontFamily = dualScriptFontFamily(track.artist),
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(onClick = onPlayNext) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "Play Next",
                tint = Color.White.copy(alpha = 0.80f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
