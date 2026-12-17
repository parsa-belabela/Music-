package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppLanguage
import com.example.data.model.PlayerStatus
import com.example.ui.components.*
import com.example.ui.theme.AppleMusicCrimson
import com.example.ui.theme.GlassThickness
import com.example.ui.theme.LiquidMotion
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.liquidGlass
import com.example.ui.viewmodel.MusicPlayerViewModel
import com.example.util.Localization
import kotlinx.coroutines.launch

enum class MainTab {
    HOME,
    SEARCH,
    LIBRARY,
    WRAPPED,
    PLAYLISTS,
    SETTINGS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MusicPlayerViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val palette by viewModel.activePalette.collectAsStateWithLifecycle()
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val favoriteTracks by viewModel.favoriteTracks.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val mostPlayed by viewModel.mostPlayed.collectAsStateWithLifecycle()
    val recentlyAdded by viewModel.recentlyAdded.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val currentLyrics by viewModel.currentLyrics.collectAsStateWithLifecycle()
    val currentAudioProfile by viewModel.currentTrackAudioProfile.collectAsStateWithLifecycle()

    val timeSlotTracks by viewModel.timeSlotTracks.collectAsStateWithLifecycle()
    val onlineTrendingTracks by viewModel.onlineTrendingTracks.collectAsStateWithLifecycle()
    val selectedTrendingMode by viewModel.selectedTrendingMode.collectAsStateWithLifecycle()
    val isLoadingOnlineRecommendations by viewModel.isLoadingOnlineRecommendations.collectAsStateWithLifecycle()
    val userTopArtists by viewModel.userTopArtists.collectAsStateWithLifecycle()
    val onlineRecentTracks by viewModel.onlineRecentTracks.collectAsStateWithLifecycle()
    val onThisDayHighlight by viewModel.onThisDayHighlight.collectAsStateWithLifecycle()
    val weeklyRecapStats by viewModel.weeklyRecapStats.collectAsStateWithLifecycle()
    val duplicateGroups by viewModel.duplicateGroups.collectAsStateWithLifecycle()
    val unlockedStyles by viewModel.unlockedStyles.collectAsStateWithLifecycle()
    val didRestoreSession by viewModel.didRestoreSession.collectAsStateWithLifecycle()
    val isScanningMedia by viewModel.isScanningMedia.collectAsStateWithLifecycle()

    val wrappedPeriods by viewModel.wrappedPeriods.collectAsStateWithLifecycle()
    val selectedWrappedPeriod by viewModel.selectedWrappedPeriod.collectAsStateWithLifecycle()
    val wrappedStats by viewModel.wrappedStats.collectAsStateWithLifecycle()

    val isNowPlayingExpanded by viewModel.isNowPlayingExpanded.collectAsStateWithLifecycle()
    val showLyricsEditor by viewModel.showLyricsEditor.collectAsStateWithLifecycle()
    val showEqualizer by viewModel.showEqualizer.collectAsStateWithLifecycle()
    val showQueue by viewModel.showQueue.collectAsStateWithLifecycle()
    val showSleepTimer by viewModel.showSleepTimer.collectAsStateWithLifecycle()
    val editingTrackMetadata by viewModel.editingTrackMetadata.collectAsStateWithLifecycle()
    val connectedDevice by viewModel.connectedAudioDevice.collectAsStateWithLifecycle()
    val availableOutputDevices by viewModel.availableOutputDevices.collectAsStateWithLifecycle()
    val autoMixEnabled by viewModel.autoMixEnabled.collectAsStateWithLifecycle()
    val dynamicToast by viewModel.dynamicToast.collectAsStateWithLifecycle()
    val loopStartMs by viewModel.loopStartMs.collectAsStateWithLifecycle()
    val loopEndMs by viewModel.loopEndMs.collectAsStateWithLifecycle()
    val showShareCard by viewModel.showShareCard.collectAsStateWithLifecycle()
    val showHearingProfileTest by viewModel.showHearingProfileTest.collectAsStateWithLifecycle()
    val showDuplicatesReview by viewModel.showDuplicatesReview.collectAsStateWithLifecycle()

    var showVipPaywallForFeature by remember { mutableStateOf<String?>(null) }
    var showAchievementsDialog by remember { mutableStateOf(false) }
    var showAudioOutputSheet by remember { mutableStateOf(false) }
    var achievementItems by remember { mutableStateOf<List<com.example.monetization.AchievementItem>>(emptyList()) }
    val coroutineScope = rememberCoroutineScope()

    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    val tabBackStack = remember { mutableStateListOf<MainTab>() }
    val navigateToTab: (MainTab) -> Unit = { target ->
        if (target != currentTab) {
            tabBackStack.remove(target)
            tabBackStack.add(currentTab)
            if (tabBackStack.size > 12) tabBackStack.removeAt(0)
            currentTab = target
        }
    }
    val lang = appSettings.language
    val isFa = lang == AppLanguage.PERSIAN
    val accentColor = palette.vibrantAccent

    val openAchievementsAction: () -> Unit = {
        coroutineScope.launch {
            val stats = viewModel.getListeningStatsForAchievements()
            achievementItems = com.example.monetization.AchievementManager.getAchievements(
                context = context,
                totalListenedMs = stats.first,
                uniqueTracksCount = stats.second,
                activeStreakDays = stats.third
            )
            showAchievementsDialog = true
        }
    }

    BackHandler(
        enabled = showAudioOutputSheet || showVipPaywallForFeature != null || showAchievementsDialog || isNowPlayingExpanded || showLyricsEditor || showEqualizer || showQueue || showSleepTimer || showHearingProfileTest || showDuplicatesReview || editingTrackMetadata != null || showShareCard != null || tabBackStack.isNotEmpty() || currentTab != MainTab.HOME
    ) {
        when {
            showAudioOutputSheet -> showAudioOutputSheet = false
            showVipPaywallForFeature != null -> showVipPaywallForFeature = null
            showAchievementsDialog -> showAchievementsDialog = false
            showShareCard != null -> viewModel.dismissShareCard()
            showHearingProfileTest -> viewModel.showHearingProfileTest.value = false
            showDuplicatesReview -> viewModel.showDuplicatesReview.value = false
            showLyricsEditor -> viewModel.showLyricsEditor.value = false
            showEqualizer -> viewModel.showEqualizer.value = false
            showQueue -> viewModel.showQueue.value = false
            showSleepTimer -> viewModel.showSleepTimer.value = false
            editingTrackMetadata != null -> viewModel.editingTrackMetadata.value = null
            isNowPlayingExpanded -> viewModel.isNowPlayingExpanded.value = false
            tabBackStack.isNotEmpty() -> {
                currentTab = tabBackStack.removeAt(tabBackStack.lastIndex)
            }
            currentTab != MainTab.HOME -> currentTab = MainTab.HOME
        }
    }

    CompositionLocalProvider(
        LocalAppTheme provides appSettings.theme,
        LocalLayoutDirection provides if (isFa) LayoutDirection.Rtl else LayoutDirection.Ltr
    ) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            val isExpandedScreen = maxWidth >= 720.dp

            // Pure clean OLED black background across all main screens
            AuraAmbientBackground(
                palette = palette,
                isActive = false,
                intensity = 0f,
                showSilkWaves = false,
                modifier = Modifier.fillMaxSize()
            )

            Row(modifier = Modifier.fillMaxSize()) {
                // Adaptive Floating Liquid Glass Sidebar Rail on Tablets/Foldables
                if (isExpandedScreen && !isNowPlayingExpanded) {
                    LiquidGlassSideRail(
                        currentTab = currentTab,
                        lang = lang,
                        accentColor = accentColor,
                        onSelectTab = { tab ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            navigateToTab(tab)
                        },
                        modifier = Modifier
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
                    )
                }

                Scaffold(
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        if (!isNowPlayingExpanded) {
                            Box(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                // Smooth pure-black atmospheric dissolve behind Mini-Player & Bottom Dock
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colorStops = arrayOf(
                                                    0.00f to Color.Transparent,
                                                    0.24f to Color.Black.copy(alpha = 0.62f),
                                                    0.56f to Color.Black.copy(alpha = 0.88f),
                                                    1.00f to Color.Black
                                                )
                                            )
                                        )
                                )

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .navigationBarsPadding()
                                        .padding(top = 12.dp, bottom = 8.dp)
                                ) {
                                    // Floating iOS Frosted Liquid Glass Mini-Player Pill
                                    if (playbackState.currentTrack != null) {
                                        MiniPlayer(
                                            playbackState = playbackState,
                                            palette = palette,
                                            onTogglePlay = { viewModel.togglePlayPause() },
                                            onNext = { viewModel.nextTrack() },
                                            onPrevious = { viewModel.previousTrack() },
                                            onExpandNowPlaying = { viewModel.isNowPlayingExpanded.value = true },
                                            connectedDevice = connectedDevice,
                                            analysisDataProvider = { viewModel.analysisData.value },
                                            currentPositionProvider = { viewModel.currentPositionMs.value },
                                            onSeekTo = { viewModel.seekTo(it) }
                                        )
                                    }

                                    // 6-Tab Floating iOS Frosted Liquid Glass Bottom Dock
                                    if (!isExpandedScreen) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        LiquidGlassFloatingBottomChrome(
                                            currentTab = currentTab,
                                            lang = lang,
                                            palette = palette,
                                            hasActiveTrack = playbackState.currentTrack != null,
                                            onSelectTab = { tab ->
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                navigateToTab(tab)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    },
                    containerColor = Color.Transparent,
                    modifier = Modifier.weight(1f)
                ) { paddingValues ->
                    val bottomBarPadding = paddingValues.calculateBottomPadding()

                    when (currentTab) {
                        MainTab.HOME -> {
                            HomeScreen(
                                playbackState = playbackState,
                                allTracks = allTracks,
                                recentlyPlayed = recentlyPlayed,
                                favoriteTracks = favoriteTracks,
                                palette = palette,
                                appSettings = appSettings,
                                onPlayTrack = { track, list ->
                                    viewModel.playTrack(track, list)
                                },
                                onTogglePlay = { viewModel.togglePlayPause() },
                                onOpenLibrary = { navigateToTab(MainTab.LIBRARY) },
                                onOpenWrapped = { navigateToTab(MainTab.WRAPPED) },
                                onExpandNowPlaying = { viewModel.isNowPlayingExpanded.value = true },
                                timeSlotTracks = timeSlotTracks,
                                onThisDayHighlight = onThisDayHighlight,
                                weeklyRecapStats = weeklyRecapStats,
                                didRestoreSession = didRestoreSession,
                                duplicateCount = duplicateGroups.sumOf { it.losers.size },
                                onOpenDuplicatesReview = { viewModel.showDuplicatesReview.value = true },
                                currentPositionProvider = { viewModel.currentPositionMs.value },
                                onSeekTo = { viewModel.seekTo(it) },
                                onToggleGymMode = { viewModel.toggleGymMode() },
                                onlineTrendingTracks = onlineTrendingTracks,
                                selectedTrendingMode = selectedTrendingMode,
                                isLoadingOnlineRecommendations = isLoadingOnlineRecommendations,
                                userTopArtists = userTopArtists,
                                onlineRecentTracks = onlineRecentTracks,
                                onSelectTrendingMode = { viewModel.selectTrendingMode(it) },
                                onRefreshOnlineRecommendations = { viewModel.refreshLocalRecommendations() },
                                onDownloadTrack = {},
                                bottomPadding = bottomBarPadding,
                                modifier = Modifier.statusBarsPadding()
                            )
                        }
                        MainTab.SEARCH -> {
                            SearchScreen(
                                tracks = allTracks,
                                playlists = playlists,
                                playbackState = playbackState,
                                palette = palette,
                                appSettings = appSettings,
                                onPlayTrack = { track, list ->
                                    viewModel.playTrack(track, list)
                                },
                                onPlayNext = { viewModel.playNextInQueue(it) },
                                onAddToQueue = { viewModel.addToQueue(it) },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onDownloadTrack = {},
                                onPauseOfflinePlayer = { viewModel.pause() },
                                bottomPadding = bottomBarPadding,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        MainTab.LIBRARY -> {
                            LibraryScreen(
                                tracks = allTracks,
                                playlists = playlists,
                                playbackState = playbackState,
                                palette = palette,
                                settings = appSettings,
                                onPlayTrack = { track, list ->
                                    viewModel.playTrack(track, list)
                                },
                                onPlayNext = { viewModel.playNextInQueue(it) },
                                onAddToQueue = { viewModel.addToQueue(it) },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onAddToPlaylist = { pl, trk ->
                                    viewModel.addTrackToPlaylist(pl.id, trk.id)
                                    viewModel.showDynamicToast(
                                        title = if (isFa) "به پلی‌لیست اضافه شد" else "Added to Playlist",
                                        subtitle = "${trk.title} • ${pl.name}",
                                        emoji = "queue",
                                        isAccent = true
                                    )
                                },
                                onEditMetadata = { viewModel.editingTrackMetadata.value = it },
                                onDeleteTrack = { viewModel.deleteTrack(it) },
                                onRescanMedia = {
                                    viewModel.scanDeviceLibrary { count ->
                                        viewModel.showDynamicToast(
                                            title = if (isFa) "آرشیو بروزرسانی شد" else "Library Updated",
                                            subtitle = if (isFa) "$count آهنگ شناسایی شد" else "Scanned $count tracks",
                                            emoji = "spark",
                                            isAccent = true
                                        )
                                    }
                                },
                                onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
                                onCreatePlaylistWithTracks = { name, trackList -> viewModel.createPlaylistWithTracks(name, trackList) },
                                onDeletePlaylist = { id -> viewModel.deletePlaylist(id) },
                                onRemoveTrackFromPlaylist = { plId, trkId -> viewModel.removeTrackFromPlaylist(plId, trkId) },
                                onShareTrack = { track -> viewModel.showShareCard(track) },
                                isScanningMedia = isScanningMedia,
                                bottomPadding = bottomBarPadding,
                                modifier = Modifier.statusBarsPadding()
                            )
                        }
                        MainTab.WRAPPED -> {
                            LaunchedEffect(Unit) {
                                viewModel.refreshWrappedPeriods()
                            }
                            WrappedScreen(
                                appSettings = appSettings,
                                palette = palette,
                                periods = wrappedPeriods,
                                selectedPeriod = selectedWrappedPeriod,
                                wrappedStats = wrappedStats,
                                onSelectPeriod = { viewModel.selectWrappedPeriod(it) },
                                onPlayTrackById = { trackId ->
                                    allTracks.firstOrNull { it.id == trackId }?.let { target ->
                                        viewModel.playTrack(target, allTracks)
                                    }
                                },
                                currentPlayingTrackId = playbackState.currentTrack?.id,
                                isAudioPlaying = playbackState.status == PlayerStatus.PLAYING,
                                onPauseAudio = { viewModel.pause() },
                                onPlayTrackIds = { trackIds ->
                                    val queueTracks = trackIds.mapNotNull { id -> allTracks.firstOrNull { it.id == id } }
                                    queueTracks.firstOrNull()?.let { first ->
                                        viewModel.playTrack(first, queueTracks)
                                    }
                                },
                                bottomPadding = bottomBarPadding,
                                modifier = Modifier.statusBarsPadding()
                            )
                        }
                        MainTab.PLAYLISTS -> {
                            PlaylistsScreen(
                                playlists = playlists,
                                allTracks = allTracks,
                                favoriteTracks = favoriteTracks,
                                mostPlayedTracks = mostPlayed,
                                recentlyAddedTracks = recentlyAdded,
                                palette = palette,
                                settings = appSettings,
                                onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
                                onCreatePlaylistWithTracks = { name, trackIds -> viewModel.createPlaylistWithTracks(name, trackIds) },
                                onAddTracksToPlaylist = { plId, trackIds -> viewModel.addTracksToPlaylist(plId, trackIds) },
                                onRenamePlaylist = { plId, newName -> viewModel.renamePlaylist(plId, newName) },
                                onDeletePlaylist = { id -> viewModel.deletePlaylist(id) },
                                onRemoveTrackFromPlaylist = { plId, trkId -> viewModel.removeTrackFromPlaylist(plId, trkId) },
                                onPlayTrack = { trk, list -> viewModel.playTrack(trk, list) },
                                onPlayTrackList = { list ->
                                    list.firstOrNull()?.let { viewModel.playTrack(it, list) }
                                },
                                playbackState = playbackState,
                                onPlayNext = { viewModel.playNextInQueue(it) },
                                onAddToQueue = { viewModel.addToQueue(it) },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onEditTrackMetadata = { viewModel.editingTrackMetadata.value = it },
                                onUpdateTrackArtwork = { trk, uri -> viewModel.updateTrackArtwork(trk, uri) },
                                onShareLyricsCard = { trk -> viewModel.showShareCard(trk) },
                                bottomPadding = bottomBarPadding,
                                modifier = Modifier.statusBarsPadding()
                            )
                        }
                        MainTab.SETTINGS -> {
                            SettingsScreen(
                                settings = appSettings,
                                palette = palette,
                                onUpdateSettings = { viewModel.updateSettings(it) },
                                onSetPreset = { viewModel.setVisualizerPreset(it) },
                                onExportBackup = { viewModel.exportBackupJson() },
                                onImportBackup = { viewModel.importBackupJson(it) },
                                onRescanLibrary = {
                                    viewModel.scanDeviceLibrary { count ->
                                        Toast.makeText(context, "Rescanned $count tracks", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onClearPlaybackHistory = { viewModel.clearPlaybackHistory() },
                                onOpenEqualizer = { viewModel.showEqualizer.value = true },
                                unlockedStyles = unlockedStyles,
                                onOpenHearingProfileTest = { viewModel.showHearingProfileTest.value = true },
                                onOpenDuplicatesReview = {
                                    viewModel.checkDuplicates()
                                },
                                onSelectNowPlayingStyle = { styleId -> viewModel.selectNowPlayingStyle(styleId) },
                                onOpenVipPaywall = { featureId -> showVipPaywallForFeature = featureId ?: "vip_general" },
                                onOpenAchievements = openAchievementsAction,
                                currentPlayingTrack = playbackState.currentTrack,
                                onPlayTrack = { track ->
                                    viewModel.playTrack(track, allTracks.ifEmpty { listOf(track) })
                                },
                                bottomPadding = bottomBarPadding,
                                modifier = Modifier.statusBarsPadding()
                            )
                        }
                    }

                    // Silky-Soft iOS Sheet Expand/Collapse Transition for Full NowPlayingScreen
                    AnimatedVisibility(
                        visible = isNowPlayingExpanded && playbackState.currentTrack != null,
                        enter = slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = LiquidMotion.iosSheet()
                        ) + fadeIn(tween(220)),
                        exit = slideOutVertically(
                            targetOffsetY = { it },
                            animationSpec = LiquidMotion.iosSheet()
                        ) + fadeOut(tween(180))
                    ) {
                        NowPlayingScreen(
                            playbackState = playbackState,
                            palette = palette,
                            currentLyrics = currentLyrics,
                            appSettings = appSettings,
                            playlists = playlists,
                            analysisDataProvider = { viewModel.analysisData.value },
                            currentPositionProvider = { viewModel.currentPositionMs.value },
                            audioProfile = currentAudioProfile,
                            onCollapse = { viewModel.isNowPlayingExpanded.value = false },
                            onTogglePlay = { viewModel.togglePlayPause() },
                            onNext = { viewModel.nextTrack() },
                            onPrevious = { viewModel.previousTrack() },
                            onSeekTo = { viewModel.seekTo(it) },
                            onToggleFavorite = { trk ->
                                val willLike = !trk.isFavorite
                                viewModel.toggleFavorite(trk)
                                viewModel.showDynamicToast(
                                    title = if (isFa) {
                                        if (willLike) "به علاقه‌مندی‌ها اضافه شد" else "از علاقه‌مندی‌ها حذف شد"
                                    } else {
                                        if (willLike) "Added to Favorites" else "Removed from Favorites"
                                    },
                                    subtitle = trk.title,
                                    emoji = "star",
                                    isAccent = willLike
                                )
                            },
                            onToggleShuffle = { viewModel.toggleShuffle() },
                            onCycleShuffleMode = { viewModel.toggleShuffle() },
                            onCycleRepeat = { viewModel.cycleRepeatMode() },
                            onOpenLyricsEditor = { viewModel.showLyricsEditor.value = true },
                            onOpenEqualizer = { viewModel.showEqualizer.value = true },
                            onOpenQueue = { viewModel.showQueue.value = true },
                            onSelectVisualizerMode = { viewModel.setVisualizerMode(it) },
                            onOpenSleepTimer = { viewModel.showSleepTimer.value = true },
                            onOpenMetadataEditor = { viewModel.editingTrackMetadata.value = it },
                            onOpenHearingCalibration = { viewModel.showHearingProfileTest.value = true },
                            onOpenVipPaywall = { featureId -> showVipPaywallForFeature = featureId ?: "vip_general" },
                            onSelectNowPlayingStyle = { styleId ->
                                viewModel.updateSettings(appSettings.copy(selectedNowPlayingStyle = styleId))
                            },
                            onUpdateTrackArtwork = { trk, artworkUri ->
                                viewModel.updateTrackArtwork(trk, artworkUri)
                            },
                            connectedDevice = connectedDevice,
                            onOpenAudioOutput = {
                                viewModel.refreshOutputDevices()
                                showAudioOutputSheet = true
                            },
                            autoMixEnabled = autoMixEnabled,
                            onToggleAutoMix = { viewModel.toggleAutoMix() },
                            onShareSong = { trk -> viewModel.showShareCard(trk) },
                            onPlaybackSpeedChange = { speed -> viewModel.setPlaybackSpeed(speed) },
                            loopStartMs = loopStartMs,
                            loopEndMs = loopEndMs,
                            onSetAbLoop = { a, b -> viewModel.setAbLoop(a, b) },
                            onClearAbLoop = { viewModel.clearAbLoop() },
                            onAddTrackToPlaylist = { playlist, trk ->
                                viewModel.addTrackToPlaylist(playlist.id, trk.id)
                                viewModel.showDynamicToast(
                                    title = if (isFa) "به پلی‌لیست اضافه شد" else "Added to Playlist",
                                    subtitle = "${trk.title} • ${playlist.name}",
                                    emoji = "queue",
                                    isAccent = true
                                )
                            },
                            onCreatePlaylistWithTrack = { name, trk ->
                                viewModel.createPlaylistWithTracks(name, listOf(trk.id))
                                viewModel.showDynamicToast(
                                    title = if (isFa) "پلی‌لیست ساخته شد" else "Playlist Created",
                                    subtitle = name,
                                    emoji = "spark",
                                    isAccent = true
                                )
                            },
                            onToggleLikedPlaylist = { trk ->
                                viewModel.toggleLikedPlaylist(trk) { added ->
                                    viewModel.showDynamicToast(
                                        title = if (isFa) {
                                            if (added) "به My Liked Music اضافه شد" else "از My Liked Music حذف شد"
                                        } else {
                                            if (added) "Added to My Liked Music" else "Removed from My Liked Music"
                                        },
                                        subtitle = trk.title,
                                        emoji = "heart",
                                        isAccent = added
                                    )
                                }
                            }
                        )
                    }
                }
            }

            // Dynamic Island Top-Center Floating Glass Notification Host
            DynamicIslandToastHost(
                toast = dynamicToast,
                accentColor = accentColor,
                onDismiss = { viewModel.dismissDynamicToast() },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }

        // Audio Output & Bluetooth Routing Sheet
        if (showAudioOutputSheet) {
            AudioOutputRoutingSheet(
                devices = availableOutputDevices,
                isPlaying = playbackState.status == PlayerStatus.PLAYING,
                palette = palette,
                lang = lang,
                onRefreshDevices = { viewModel.refreshOutputDevices() },
                onSelectDevice = { dev ->
                    viewModel.showDynamicToast(
                        title = dev.name,
                        subtitle = if (isFa) "خروجی صدا فعال است" else "Active audio output",
                        emoji = "audio",
                        isAccent = true
                    )
                    showAudioOutputSheet = false
                },
                onDismiss = { showAudioOutputSheet = false }
            )
        }

        // Modal Sheets & Dialogs
        showShareCard?.let { trk ->
            ShareSongDialog(
                track = trk,
                palette = palette,
                language = lang,
                lyrics = currentLyrics,
                onDismiss = { viewModel.dismissShareCard() }
            )
        }

        if (showHearingProfileTest) {
            HearingProfileTestSheet(
                palette = palette,
                lang = lang,
                onApplyCalibratedProfile = { calibratedBands ->
                    viewModel.applyHearingCalibration(calibratedBands)
                    viewModel.showHearingProfileTest.value = false
                    viewModel.showDynamicToast(
                        title = if (isFa) "پروفایل شنوایی اعمال شد" else "Hearing Profile Applied",
                        emoji = "audio",
                        isAccent = true
                    )
                },
                onDismiss = { viewModel.showHearingProfileTest.value = false }
            )
        }

        if (showDuplicatesReview && duplicateGroups.isNotEmpty()) {
            DuplicatesReviewDialog(
                groups = duplicateGroups,
                palette = palette,
                lang = lang,
                onKeepAllHigherQuality = {
                    viewModel.applyDuplicateGroupWinners(duplicateGroups)
                    viewModel.showDuplicatesReview.value = false
                    viewModel.showDynamicToast(
                        title = if (isFa) "فایل‌های تکراری پاکسازی شدند" else "Duplicates Optimized",
                        emoji = "spark",
                        isAccent = true
                    )
                },
                onDismiss = { viewModel.showDuplicatesReview.value = false }
            )
        }

        if (showLyricsEditor) {
            LyricsEditorSheet(
                track = playbackState.currentTrack,
                currentLyrics = currentLyrics,
                currentPositionMs = viewModel.currentPositionMs.value,
                palette = palette,
                lang = appSettings.language,
                onSave = { rawLrc, offsetMs ->
                    playbackState.currentTrack?.let {
                        viewModel.saveLyrics(it.id, rawLrc, offsetMs)
                    }
                },
                onClose = { viewModel.showLyricsEditor.value = false }
            )
        }

        if (showEqualizer) {
            EqualizerSheet(
                settings = appSettings,
                palette = palette,
                onUpdateSettings = { viewModel.updateSettings(it) },
                onClose = { viewModel.showEqualizer.value = false }
            )
        }

        if (showQueue) {
            QueueSheet(
                playbackState = playbackState,
                palette = palette,
                lang = appSettings.language,
                autoMixEnabled = autoMixEnabled,
                onToggleAutoMix = { viewModel.toggleAutoMix() },
                onToggleShuffle = { viewModel.toggleShuffle() },
                onCycleRepeat = { viewModel.cycleRepeatMode() },
                onPlayTrack = { viewModel.playTrack(it) },
                onRemoveFromQueue = { viewModel.removeFromQueue(it) },
                onClearQueue = { viewModel.clearQueue() },
                onReorder = { from, to -> viewModel.reorderQueue(from, to) },
                onSaveAsPlaylist = { name -> viewModel.createPlaylist(name) },
                onClose = { viewModel.showQueue.value = false }
            )
        }

        if (showSleepTimer) {
            SleepTimerDialog(
                currentMinutes = appSettings.sleepTimerMinutes,
                lang = appSettings.language,
                onSelectMinutes = { viewModel.setSleepTimer(it) },
                onDismiss = { viewModel.showSleepTimer.value = false }
            )
        }

        editingTrackMetadata?.let { trk ->
            MetadataEditorDialog(
                track = trk,
                lang = appSettings.language,
                onSave = { title, artist, album, genre, year, artworkUri ->
                    viewModel.updateTrackMetadata(trk, title, artist, album, genre, year, artworkUri)
                    viewModel.editingTrackMetadata.value = null
                },
                onDismiss = { viewModel.editingTrackMetadata.value = null }
            )
        }

        if (showVipPaywallForFeature != null) {
            VipPaywallSheet(
                onDismiss = { showVipPaywallForFeature = null },
                onUnlockedSuccess = {
                    showVipPaywallForFeature = null
                    viewModel.refreshUnlockedStyles()
                }
            )
        }

        if (showAchievementsDialog) {
            AchievementsDialog(
                achievements = achievementItems,
                palette = palette,
                lang = lang,
                onDismiss = { showAchievementsDialog = false },
                onRewardClaimed = { _ ->
                    viewModel.refreshUnlockedStyles()
                    viewModel.updateSettings(appSettings.copy())
                    coroutineScope.launch {
                        val stats = viewModel.getListeningStatsForAchievements()
                        achievementItems = com.example.monetization.AchievementManager.getAchievements(
                            context = context,
                            totalListenedMs = stats.first,
                            uniqueTracksCount = stats.second,
                            activeStreakDays = stats.third
                        )
                    }
                }
            )
        }
    }
}

private data class LiquidNavItemDef(
    val tab: MainTab,
    val labelKey: String
)

private val primaryGlassTabs = listOf(
    LiquidNavItemDef(MainTab.HOME, "home"),
    LiquidNavItemDef(MainTab.SEARCH, "search"),
    LiquidNavItemDef(MainTab.LIBRARY, "library"),
    LiquidNavItemDef(MainTab.PLAYLISTS, "playlists"),
    LiquidNavItemDef(MainTab.WRAPPED, "wrapped"),
    LiquidNavItemDef(MainTab.SETTINGS, "settings")
)

@Composable
private fun NavTabVectorIcon(
    tab: MainTab,
    selected: Boolean,
    tint: Color,
    size: androidx.compose.ui.unit.Dp = 20.dp
) {
    when (tab) {
        MainTab.HOME -> AppleListenNowIcon(filled = selected, tint = tint, size = size)
        MainTab.SEARCH -> AppleSearchMagnifierIcon(tint = tint, size = size)
        MainTab.LIBRARY -> AppleLibraryStackIcon(filled = selected, tint = tint, size = size)
        MainTab.PLAYLISTS -> ApplePlaylistsIcon(tint = tint, size = size)
        MainTab.WRAPPED -> AppleWrappedSparkIcon(filled = selected, tint = tint, size = size)
        MainTab.SETTINGS -> AppleSettingsSlidersIcon(tint = tint, size = size)
    }
}

/**
 * 6-Tab Floating Liquid Glass Bottom Dock matching Reference Screenshots 2 & 4:
 * Home | Search | Library | Playlists | Wrapped | Settings
 * Features the translucent frosted glass capsule and sliding glowing circular glass lens on the active tab.
 */
@Composable
private fun LiquidGlassFloatingBottomChrome(
    currentTab: MainTab,
    lang: AppLanguage,
    palette: com.example.audio.AmbientPalette,
    hasActiveTrack: Boolean = false,
    onSelectTab: (MainTab) -> Unit
) {
    val selectedPillIndex = primaryGlassTabs.indexOfFirst { it.tab == currentTab }.coerceAtLeast(0)
    val dockShape = RoundedCornerShape(31.dp)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(62.dp)
            .clip(dockShape)
            // Clean neutral dark iOS frosted acrylic capsule
            .background(Color(0xFF13151A).copy(alpha = 0.92f))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.11f),
                        Color.White.copy(alpha = 0.03f),
                        Color.Black.copy(alpha = 0.14f)
                    )
                )
            )
            .border(
                width = 0.9.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.30f),
                        Color.White.copy(alpha = 0.10f)
                    )
                ),
                shape = dockShape
            )
            .padding(horizontal = 4.dp, vertical = 3.dp)
            .testTag("main_navigation_bar")
    ) {
        val tabCount = primaryGlassTabs.size
        val slotWidth = maxWidth / tabCount
        val indicatorOffset by animateDpAsState(
            targetValue = slotWidth * selectedPillIndex,
            animationSpec = LiquidMotion.iosPill(),
            label = "sixTabGlassOffset"
        )

        // Clean Neutral Frosted Glass Lens on the active tab
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(slotWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.10f)
                        )
                    )
                )
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.42f),
                            Color.White.copy(alpha = 0.14f)
                        )
                    ),
                    shape = RoundedCornerShape(28.dp)
                )
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            primaryGlassTabs.forEach { item ->
                val selected = currentTab == item.tab
                val itemInteraction = remember { MutableInteractionSource() }
                val itemPressed by itemInteraction.collectIsPressedAsState()
                var bounceTick by remember { mutableIntStateOf(0) }
                val bounceScale = remember { androidx.compose.animation.core.Animatable(1f) }

                LaunchedEffect(selected, bounceTick) {
                    if (selected) {
                        bounceScale.animateTo(0.92f, animationSpec = tween(70))
                        bounceScale.animateTo(1.0f, animationSpec = LiquidMotion.iosPill())
                    } else {
                        bounceScale.animateTo(1.0f, animationSpec = LiquidMotion.iosTap())
                    }
                }

                val pressScale by animateFloatAsState(
                    targetValue = if (itemPressed) 0.92f else 1f,
                    animationSpec = LiquidMotion.iosTap(),
                    label = "tabPressScale_${item.tab}"
                )
                val iconTint = if (selected) Color.White else Color.White.copy(alpha = 0.64f)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .scale(pressScale)
                        .clickable(
                            interactionSource = itemInteraction,
                            indication = null,
                            onClick = {
                                bounceTick++
                                onSelectTab(item.tab)
                            }
                        )
                        .testTag("nav_tab_${item.tab.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(modifier = Modifier.scale(bounceScale.value)) {
                        NavTabVectorIcon(
                            tab = item.tab,
                            selected = selected,
                            tint = iconTint,
                            size = 19.dp
                        )
                    }
                    Spacer(modifier = Modifier.height(2.5.dp))
                    Text(
                        text = Localization.getString(item.labelKey, lang),
                        color = if (selected) Color.White else Color.White.copy(alpha = 0.62f),
                        fontSize = 8.8.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Floating Liquid Glass Sidebar Rail for wide screens (>= 720dp).
 */
@Composable
private fun LiquidGlassSideRail(
    currentTab: MainTab,
    lang: AppLanguage,
    accentColor: Color,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val allItems = primaryGlassTabs

    Column(
        modifier = modifier
            .width(84.dp)
            .fillMaxHeight()
            .liquidGlass(
                shape = RoundedCornerShape(28.dp),
                thickness = GlassThickness.REGULAR,
                tintColor = Color(0xFF0E1A1E),
                tintAlpha = 0.24f,
                borderWidth = 1.dp,
                accentColor = accentColor
            )
            .padding(vertical = 14.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        allItems.forEach { item ->
            val selected = currentTab == item.tab
            val tint = if (selected) Color.White else Color.White.copy(alpha = 0.65f)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (selected) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                    .border(
                        width = if (selected) 0.9.dp else 0.dp,
                        color = if (selected) Color.White.copy(alpha = 0.42f) else Color.Transparent,
                        shape = RoundedCornerShape(18.dp)
                    )
                    .clickable { onSelectTab(item.tab) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                NavTabVectorIcon(tab = item.tab, selected = selected, tint = tint, size = 21.dp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = Localization.getString(item.labelKey, lang),
                    color = if (selected) Color.White else TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
