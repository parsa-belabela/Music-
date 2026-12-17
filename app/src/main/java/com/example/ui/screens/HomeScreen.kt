package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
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
import com.example.ui.components.LiveEqualizerBars
import com.example.ui.components.TrackArtworkThumbnail
import com.example.ui.theme.*
import java.util.Calendar

private const val SPOTLIGHT_REFRESH_INTERVAL_MS = 30 * 60 * 1000L

/**
 * Liquid Glass Home Screen matching Reference Screenshot 2:
 * - Dynamic greeting + 2 frosted glass circular icon buttons top-right
 * - 2x3 frosted glass Quick-Access cards with flush left rounded cover art
 * - Tall frosted glass FEATURED TRACK spotlight card with shuffle + sculpted glass Play button
 * - "Made For You Today" horizontal shelf with square glass-framed album cards (100% local)
 * - "Recently Played" horizontal shelf with "Show all" and ZERO download icons
 */
@Composable
fun HomeScreen(
    playbackState: PlaybackState,
    allTracks: List<Track>,
    recentlyPlayed: List<Track>,
    favoriteTracks: List<Track>,
    palette: AmbientPalette,
    appSettings: AppSettings,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onTogglePlay: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenWrapped: () -> Unit,
    onExpandNowPlaying: () -> Unit = {},
    bottomPadding: Dp = 120.dp,
    timeSlotTracks: List<Track> = emptyList(),
    onThisDayHighlight: TopSongItem? = null,
    weeklyRecapStats: WrappedStats? = null,
    didRestoreSession: Boolean = false,
    duplicateCount: Int = 0,
    onOpenDuplicatesReview: () -> Unit = {},
    onToggleFocusMode: () -> Unit = {},
    onToggleGymMode: () -> Unit = {},
    currentPositionProvider: () -> Long = { playbackState.currentPositionMs },
    onSeekTo: (Long) -> Unit = {},
    onlineTrendingTracks: List<Track> = emptyList(),
    selectedTrendingMode: String = "FOR_YOU",
    isLoadingOnlineRecommendations: Boolean = false,
    userTopArtists: List<String> = emptyList(),
    onlineRecentTracks: List<Track> = emptyList(),
    onSelectTrendingMode: (String) -> Unit = {},
    onRefreshOnlineRecommendations: () -> Unit = {},
    onDownloadTrack: (Track) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val lang = appSettings.language
    val isFa = lang == AppLanguage.PERSIAN
    val haptic = LocalHapticFeedback.current

    val currentHour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greetingText = remember(currentHour, isFa) {
        when (currentHour) {
            in 5..11 -> if (isFa) "صبح بخیر" else "Good morning"
            in 12..16 -> if (isFa) "ظهر بخیر" else "Good afternoon"
            in 17..21 -> if (isFa) "عصر بخیر" else "Good evening"
            else -> if (isFa) "شب بخیر" else "Good night"
        }
    }

    // 2x3 Quick-Access Grid (prioritizes Favorites -> Recently Played -> Local Library)
    val quickGridTracks = remember(favoriteTracks, recentlyPlayed, allTracks) {
        (favoriteTracks + recentlyPlayed + allTracks)
            .distinctBy { it.id }
            .take(6)
    }

    var userShuffledHeroTrack by remember { mutableStateOf<Track?>(null) }
    val halfHourBucket = remember { System.currentTimeMillis() / SPOTLIGHT_REFRESH_INTERVAL_MS }
    val sessionRandomTrack = remember(allTracks.size, halfHourBucket) {
        allTracks.shuffled(java.util.Random(halfHourBucket)).firstOrNull()
    }
    val heroTrack = userShuffledHeroTrack
        ?: playbackState.currentTrack
        ?: recentlyPlayed.firstOrNull()
        ?: sessionRandomTrack
        ?: allTracks.firstOrNull()

    // 100% Local "Made For You Today" recommendations
    val madeForYouTracks = remember(timeSlotTracks, onlineTrendingTracks, allTracks, heroTrack?.id) {
        (timeSlotTracks + onlineTrendingTracks + allTracks.shuffled(java.util.Random(halfHourBucket + 7L)))
            .distinctBy { it.id }
            .filter { it.id != heroTrack?.id }
            .take(12)
    }

    // 100% Local "Recently Played" shelf
    val recentShelfTracks = remember(recentlyPlayed, allTracks) {
        (recentlyPlayed + allTracks.sortedByDescending { it.dateAdded })
            .distinctBy { it.id }
            .take(12)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen_list"),
        contentPadding = PaddingValues(
            top = 14.dp,
            bottom = maxOf(bottomPadding + 28.dp, 152.dp)
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 1. Dynamic Greeting Header + 2 Circular Frosted Glass Buttons
        item(key = "home_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = greetingText,
                    color = Color.White,
                    fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 27.sp,
                    letterSpacing = (-0.4).sp,
                    modifier = Modifier.weight(1f)
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HomeGlassActionOrb(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenWrapped()
                        },
                        testTag = "home_wrapped_button"
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = if (isFa) "کارنامه شنیداری" else "Wrapped",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    HomeGlassActionOrb(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenLibrary()
                        },
                        testTag = "home_library_button"
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = if (isFa) "کتابخانه" else "Library",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // 2. 2x3 Frosted Liquid Glass Quick-Access Grid (Exact Match to Screenshot 2)
        if (quickGridTracks.isNotEmpty()) {
            item(key = "home_quick_grid") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    quickGridTracks.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { track ->
                                val isActive = playbackState.currentTrack?.id == track.id
                                QuickAccessGlassTile(
                                    track = track,
                                    palette = palette,
                                    isActive = isActive,
                                    isPlaying = isActive && playbackState.isPlaying,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onPlayTrack(track, quickGridTracks)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // 3. Tall Frosted Liquid Glass FEATURED TRACK Spotlight Card
        if (heroTrack != null) {
            item(key = "home_featured_track") {
                val isHeroActive = playbackState.currentTrack?.id == heroTrack.id
                val isHeroPlaying = isHeroActive && playbackState.isPlaying

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .iosTouchFlex(pressedScale = 0.97f)
                        .shadow(
                            elevation = 18.dp,
                            shape = RoundedCornerShape(24.dp),
                            ambientColor = Color.Black.copy(alpha = 0.45f),
                            spotColor = palette.vibrantAccent.copy(alpha = 0.25f)
                        )
                        .liquidGlass(
                            shape = RoundedCornerShape(24.dp),
                            thickness = GlassThickness.REGULAR,
                            tintColor = palette.mutedMid,
                            tintAlpha = 0.30f,
                            borderWidth = 1.dp,
                            accentColor = Color.White.copy(alpha = 0.36f)
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (isHeroActive) onExpandNowPlaying()
                            else onPlayTrack(heroTrack, allTracks.ifEmpty { listOf(heroTrack) })
                        }
                        .padding(14.dp)
                        .testTag("home_featured_track_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TrackArtworkThumbnail(
                            artworkUri = heroTrack.artworkUri,
                            accentColor = palette.vibrantAccent,
                            size = 84.dp,
                            shape = RoundedCornerShape(16.dp),
                            iconSize = 30.dp,
                            title = heroTrack.title,
                            artist = heroTrack.artist,
                            trackId = heroTrack.id
                        )

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = if (isFa) "آهنگ برگزیده" else "FEATURED TRACK",
                                color = Color.White.copy(alpha = 0.68f),
                                fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.5.sp,
                                letterSpacing = if (isFa) 0.sp else 1.4.sp
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = heroTrack.title,
                                color = Color.White,
                                fontFamily = dualScriptFontFamily(heroTrack.title),
                                fontWeight = FontWeight.Bold,
                                fontSize = 19.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = heroTrack.artist,
                                color = Color.White.copy(alpha = 0.72f),
                                fontFamily = dualScriptFontFamily(heroTrack.artist),
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        // Shuffle Spotlight Button
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val candidate = allTracks.filter { it.id != heroTrack.id }.randomOrNull()
                                    if (candidate != null) {
                                        userShuffledHeroTrack = candidate
                                    }
                                }
                                .testTag("home_featured_shuffle"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = if (isFa) "پیشنهاد تصادفی" else "Shuffle Featured",
                                tint = Color.White.copy(alpha = 0.80f),
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        // Glowing Frosted Circular Play / Pause Orb
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .iosTouchFlex(pressedScale = 0.92f)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.34f),
                                            palette.vibrantAccent.copy(alpha = 0.28f),
                                            Color.White.copy(alpha = 0.14f)
                                        )
                                    )
                                )
                                .border(1.1.dp, Color.White.copy(alpha = 0.62f), CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (isHeroActive) onTogglePlay()
                                    else onPlayTrack(heroTrack, allTracks.ifEmpty { listOf(heroTrack) })
                                }
                                .testTag("home_featured_play_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isHeroPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isHeroPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
            }
        }

        // 4. "Made For You Today" Horizontal Glass-Framed Album Shelf
        if (madeForYouTracks.isNotEmpty()) {
            item(key = "home_made_for_you") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (isFa) "ساخته شده برای امروز شما" else "Made For You Today",
                        color = Color.White,
                        fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp,
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(madeForYouTracks, key = { "mfy_${it.id}" }) { track ->
                            LiquidGlassAlbumCard(
                                track = track,
                                palette = palette,
                                isPlaying = playbackState.currentTrack?.id == track.id && playbackState.isPlaying,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onPlayTrack(track, madeForYouTracks)
                                }
                            )
                        }
                    }
                }
            }
        }

        // 5. "Recently Played" Horizontal Shelf (NO Download Icons!)
        if (recentShelfTracks.isNotEmpty()) {
            item(key = "home_recently_played") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isFa) "اخیراً پخش شده" else "Recently Played",
                            color = Color.White,
                            fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 21.sp
                        )

                        Text(
                            text = if (isFa) "مشاهده همه" else "Show all",
                            color = Color.White.copy(alpha = 0.72f),
                            fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onOpenLibrary() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("home_show_all_recent")
                        )
                    }

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(recentShelfTracks, key = { "rec_${it.id}" }) { track ->
                            LiquidGlassAlbumCard(
                                track = track,
                                palette = palette,
                                isPlaying = playbackState.currentTrack?.id == track.id && playbackState.isPlaying,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onPlayTrack(track, recentShelfTracks)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Empty Local Library State
        if (allTracks.isEmpty()) {
            item(key = "home_empty_state") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .liquidGlass(
                            shape = RoundedCornerShape(24.dp),
                            thickness = GlassThickness.REGULAR
                        )
                        .clickable { onOpenLibrary() }
                        .padding(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (isFa) "کتابخانه موسیقی شما آماده است" else "Your Local Library Awaits",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (isFa) "برای اسکن آهنگ‌های دستگاه وارد بخش کتابخانه شوید." else "Open Library to scan audio files stored on your device.",
                            color = Color.White.copy(alpha = 0.70f),
                            fontSize = 13.5.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeGlassActionOrb(
    onClick: () -> Unit,
    testTag: String,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(42.dp)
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

@Composable
private fun QuickAccessGlassTile(
    track: Track,
    palette: AmbientPalette,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(58.dp)
            .iosTouchFlex(pressedScale = 0.96f)
            .liquidGlass(
                shape = RoundedCornerShape(16.dp),
                thickness = if (isActive) GlassThickness.REGULAR else GlassThickness.THIN,
                tintColor = if (isActive) palette.vibrantAccent else palette.mutedMid,
                tintAlpha = if (isActive) 0.28f else 0.16f,
                borderWidth = 0.9.dp,
                accentColor = if (isActive) Color.White.copy(alpha = 0.50f) else Color.White.copy(alpha = 0.28f)
            )
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(58.dp),
            contentAlignment = Alignment.Center
        ) {
            TrackArtworkThumbnail(
                artworkUri = track.artworkUri,
                accentColor = palette.vibrantAccent,
                size = 58.dp,
                shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp, topEnd = 6.dp, bottomEnd = 6.dp),
                iconSize = 22.dp,
                title = track.title,
                artist = track.artist,
                trackId = track.id
            )
            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp, topEnd = 6.dp, bottomEnd = 6.dp))
                        .background(Color.Black.copy(alpha = 0.32f)),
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

        Text(
            text = track.title,
            color = Color.White,
            fontFamily = dualScriptFontFamily(track.title),
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            maxLines = 2,
            lineHeight = 16.sp,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp)
        )
    }
}

@Composable
private fun LiquidGlassAlbumCard(
    track: Track,
    palette: AmbientPalette,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    val cardScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.02f else 1f,
        animationSpec = LiquidMotion.fluid(),
        label = "homeCardScale"
    )
    Column(
        modifier = Modifier
            .width(152.dp)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .iosTouchFlex(pressedScale = 0.96f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        // Square Glass-Framed Album Cover (Matching Screenshot 2)
        Box(
            modifier = Modifier
                .size(152.dp)
                .liquidGlass(
                    shape = RoundedCornerShape(20.dp),
                    thickness = GlassThickness.THIN,
                    tintColor = palette.mutedMid,
                    tintAlpha = 0.18f,
                    borderWidth = 1.dp,
                    accentColor = Color.White.copy(alpha = 0.32f)
                )
                .padding(7.dp),
            contentAlignment = Alignment.Center
        ) {
            TrackArtworkThumbnail(
                artworkUri = track.artworkUri,
                accentColor = palette.vibrantAccent,
                size = 138.dp,
                shape = RoundedCornerShape(14.dp),
                iconSize = 36.dp,
                title = track.title,
                artist = track.artist,
                trackId = track.id
            )
            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.56f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    LiveEqualizerBars(
                        isPlaying = true,
                        color = Color.White,
                        modifier = Modifier.size(width = 13.dp, height = 11.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = track.title,
            color = Color.White,
            fontFamily = dualScriptFontFamily(track.title),
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
            modifier = Modifier.padding(horizontal = 2.dp)
        )
        Text(
            text = track.artist,
            color = Color.White.copy(alpha = 0.68f),
            fontFamily = dualScriptFontFamily(track.artist),
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}
