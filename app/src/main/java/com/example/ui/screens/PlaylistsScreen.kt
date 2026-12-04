package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.OnlineMusicRepository
import com.example.audio.AmbientPalette
import com.example.data.model.AppLanguage
import com.example.data.model.AppSettings
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.data.repository.LikedTracksStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import com.example.data.model.PlaybackState
import com.example.ui.components.AppleDragHandleIcon
import com.example.ui.components.AppleEditMinusBadgeIcon
import com.example.ui.components.AppleMoreEllipsisIcon
import com.example.ui.components.ApplePlaylistsIcon
import com.example.ui.components.AppleSearchMagnifierIcon
import com.example.ui.components.AppleStarFavoriteIcon
import com.example.ui.components.AppleUploadCoverIcon
import com.example.ui.components.GlassSheetAction
import com.example.ui.components.LiquidGlassActionSheet
import com.example.ui.components.PlaylistCoverStore
import com.example.ui.components.PlaylistDetailSheet
import com.example.ui.components.TrackArtworkThumbnail
import com.example.ui.components.TrackPickerSheet
import com.example.ui.theme.AppleMusicCrimson
import com.example.ui.theme.AuraSpotifyGreen
import com.example.ui.theme.AuraSurface
import com.example.ui.theme.AuraSurfaceElevated
import com.example.ui.theme.GlassThickness
import com.example.ui.theme.LiquidMotion
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.iosTouchFlex
import com.example.ui.theme.liquidGlass
import com.example.util.Localization
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(
    playlists: List<Playlist>,
    allTracks: List<Track>,
    favoriteTracks: List<Track> = emptyList(),
    mostPlayedTracks: List<Track> = emptyList(),
    recentlyAddedTracks: List<Track> = emptyList(),
    palette: AmbientPalette,
    settings: AppSettings = AppSettings(),
    onCreatePlaylist: (String) -> Unit,
    onCreatePlaylistWithTracks: (String, List<String>) -> Unit = { name, _ -> onCreatePlaylist(name) },
    onAddTracksToPlaylist: (String, List<String>) -> Unit = { _, _ -> },
    onRenamePlaylist: (String, String) -> Unit = { _, _ -> },
    onDeletePlaylist: (String) -> Unit,
    onRemoveTrackFromPlaylist: (String, String) -> Unit = { _, _ -> },
    onPlayTrack: (Track, List<Track>) -> Unit = { _, _ -> },
    onPlayTrackList: (List<Track>) -> Unit,
    playbackState: PlaybackState = PlaybackState(),
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    onToggleFavorite: (Track) -> Unit = {},
    onEditTrackMetadata: (Track) -> Unit = {},
    onUpdateTrackArtwork: (Track, String) -> Unit = { _, _ -> },
    onShareLyricsCard: (Track) -> Unit = {},
    bottomPadding: Dp = 120.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { PlaylistCoverStore.init(context) }
    val customCoversMap by PlaylistCoverStore.coversFlow.collectAsState()
    val storedLikedTracks by LikedTracksStore.likedTracksFlow.collectAsState()
    var playlistForMoreSheet by remember { mutableStateOf<Playlist?>(null) }
    var playlistIdForCoverUpload by remember { mutableStateOf<String?>(null) }
    val rowCoverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val plId = playlistIdForCoverUpload
        if (uri != null && plId != null) {
            scope.launch { PlaylistCoverStore.saveCustomCover(context, plId, uri) }
        }
        playlistIdForCoverUpload = null
    }

    var showNameDialog by remember { mutableStateOf(false) }
    var showSongPickerForNewPlaylist by remember { mutableStateOf(false) }
    var pendingPlaylistName by remember { mutableStateOf("") }
    var targetPlaylistForAdding by remember { mutableStateOf<Playlist?>(null) }
    var playlistToRename by remember { mutableStateOf<Playlist?>(null) }
    var renamePlaylistNewName by remember { mutableStateOf("") }
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    var playlistSearchQuery by remember { mutableStateOf("") }
    var isEditMode by remember { mutableStateOf(false) }
    val lang = settings.language
    val isFa = lang == AppLanguage.PERSIAN

    BackHandler(
        enabled = playlistForMoreSheet != null ||
            showNameDialog ||
            showSongPickerForNewPlaylist ||
            targetPlaylistForAdding != null ||
            playlistToRename != null ||
            isEditMode ||
            playlistSearchQuery.isNotBlank()
    ) {
        when {
            playlistForMoreSheet != null -> playlistForMoreSheet = null
            showNameDialog -> showNameDialog = false
            showSongPickerForNewPlaylist -> showSongPickerForNewPlaylist = false
            targetPlaylistForAdding != null -> targetPlaylistForAdding = null
            playlistToRename != null -> playlistToRename = null
            isEditMode -> isEditMode = false
            playlistSearchQuery.isNotBlank() -> playlistSearchQuery = ""
        }
    }

    val selectedPlaylist = remember(selectedPlaylistId, playlists) {
        playlists.firstOrNull { it.id == selectedPlaylistId }
    }

    val sortedPlaylists = remember(playlists) {
        playlists.sortedWith(
            compareByDescending<Playlist> {
                it.id == LikedTracksStore.MY_LIKED_PLAYLIST_ID ||
                    it.name.equals(LikedTracksStore.MY_LIKED_PLAYLIST_NAME, ignoreCase = true)
            }.thenByDescending { it.createdAt }
        )
    }

    val filteredPlaylists = remember(sortedPlaylists, playlistSearchQuery) {
        if (playlistSearchQuery.isBlank()) sortedPlaylists
        else {
            val q = playlistSearchQuery.trim().lowercase()
            sortedPlaylists.filter { it.name.lowercase().contains(q) }
        }
    }

    if (selectedPlaylist != null) {
        PlaylistDetailSheet(
            playlist = selectedPlaylist,
            allTracks = allTracks,
            favoriteTracks = favoriteTracks,
            settings = settings,
            palette = palette,
            onDismiss = { selectedPlaylistId = null },
            onPlayTrack = { trk, list -> onPlayTrack(trk, list) },
            onPlayAll = { list -> onPlayTrackList(list) },
            onShuffleAll = { list -> onPlayTrackList(list) },
            onAddTracksToPlaylist = { plId, trackIds -> onAddTracksToPlaylist(plId, trackIds) },
            onRemoveTrackFromPlaylist = { plId, trkId -> onRemoveTrackFromPlaylist(plId, trkId) },
            onRenamePlaylist = { plId, newName -> onRenamePlaylist(plId, newName) },
            onDeletePlaylist = { plId ->
                onDeletePlaylist(plId)
                selectedPlaylistId = null
            },
            playlists = playlists,
            playbackState = playbackState,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onToggleFavorite = onToggleFavorite,
            onAddTrackToOtherPlaylist = { targetPl, trk ->
                onAddTracksToPlaylist(targetPl.id, (targetPl.trackIds + trk.id).distinct())
            },
            onEditTrackMetadata = onEditTrackMetadata,
            onUpdateTrackArtwork = onUpdateTrackArtwork,
            onShareLyricsCard = onShareLyricsCard,
            bottomPadding = bottomPadding
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        // 1. Spotify Playlists Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Localization.getString("playlists", lang),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    fontSize = 23.sp
                )
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (playlists.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (isEditMode) AppleMusicCrimson.copy(alpha = 0.20f) else Color.Transparent)
                            .clickable { isEditMode = !isEditMode }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        AnimatedContent(
                            targetState = isEditMode,
                            transitionSpec = {
                                (scaleIn(initialScale = 0.85f, animationSpec = LiquidMotion.bouncy()) + fadeIn()) togetherWith
                                    (scaleOut(targetScale = 0.85f) + fadeOut())
                            },
                            label = "plEditMorph"
                        ) { editing ->
                            Text(
                                text = if (editing) (if (isFa) "انجام شد" else "Done") else (if (isFa) "ویرایش" else "Edit"),
                                color = AppleMusicCrimson,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .height(36.dp)
                        .liquidGlass(
                            shape = RoundedCornerShape(50),
                            thickness = GlassThickness.THICK,
                            tintColor = AppleMusicCrimson,
                            tintAlpha = 0.30f,
                            borderWidth = 1.dp,
                            accentColor = AppleMusicCrimson
                        )
                        .clickable {
                            pendingPlaylistName = ""
                            showNameDialog = true
                        }
                        .padding(horizontal = 14.dp)
                        .testTag("create_playlist_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = Localization.getString("new_playlist", lang),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 12.5.sp
                    )
                }
            }
        }

        // 2. Optical Liquid Glass Search in Playlists (Zero Emojis)
        if (playlists.size > 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .liquidGlass(
                        shape = RoundedCornerShape(16.dp),
                        thickness = GlassThickness.REGULAR,
                        tintColor = Color.White,
                        tintAlpha = 0.06f,
                        borderWidth = 0.9.dp
                    )
            ) {
                OutlinedTextField(
                    value = playlistSearchQuery,
                    onValueChange = { playlistSearchQuery = it },
                    placeholder = {
                        Text(
                            text = if (isFa) "جستجوی پلی‌لیست..." else "Find in playlists...",
                            color = Color.White.copy(alpha = 0.50f),
                            fontSize = 14.sp
                        )
                    },
                    leadingIcon = {
                        AppleSearchMagnifierIcon(tint = Color.White.copy(alpha = 0.55f), size = 18.dp)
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

        // 3. Playlists List
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(bottom = maxOf(bottomPadding + 24.dp, 128.dp)),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (playlists.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AuraSurface)
                            .padding(28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .background(AuraSurfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QueueMusic,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Text(
                                text = if (isFa) "اولین پلی‌لیست خود را بسازید" else "Create your first playlist",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            )
                            Text(
                                text = if (isFa)
                                    "آهنگ‌های مورد علاقه‌تان را در مجموعه‌های دلخواه دسته‌بندی کنید."
                                else
                                    "It's easy, we'll help you organize your favorite songs.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = {
                                    pendingPlaylistName = ""
                                    showNameDialog = true
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color.Black
                                ),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.height(42.dp)
                            ) {
                                Text(
                                    text = Localization.getString("create_playlist", lang),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            } else {
                items(filteredPlaylists, key = { it.id }) { pl ->
                    val isLikedPlaylist = pl.id == LikedTracksStore.MY_LIKED_PLAYLIST_ID ||
                        pl.name.equals(LikedTracksStore.MY_LIKED_PLAYLIST_NAME, ignoreCase = true)

                    val plTracks = remember(pl.trackIds, allTracks, favoriteTracks, storedLikedTracks, isLikedPlaylist) {
                        val combinedPool = LinkedHashMap<String, Track>()
                        allTracks.forEach { combinedPool[it.id] = it; combinedPool[it.id.removePrefix("online_")] = it }
                        favoriteTracks.forEach { combinedPool.putIfAbsent(it.id, it); combinedPool.putIfAbsent(it.id.removePrefix("online_"), it) }
                        storedLikedTracks.forEach { combinedPool.putIfAbsent(it.id, it); combinedPool.putIfAbsent(it.id.removePrefix("online_"), it) }
                        try {
                            OnlineMusicRepository.getMemoryCachedAppTracks().forEach {
                                combinedPool.putIfAbsent(it.id, it)
                                combinedPool.putIfAbsent(it.id.removePrefix("online_"), it)
                            }
                        } catch (_: Exception) {}

                        val resolved = pl.trackIds.mapNotNull { id ->
                            combinedPool[id]
                                ?: combinedPool[id.removePrefix("online_")]
                                ?: try { OnlineMusicRepository.findTrackById(id) } catch (_: Exception) { null }
                        }.distinctBy { it.id }

                        if (isLikedPlaylist && resolved.isEmpty() && storedLikedTracks.isNotEmpty()) {
                            storedLikedTracks.distinctBy { it.id }
                        } else {
                            resolved
                        }
                    }
                    val firstArt = customCoversMap[pl.id] ?: plTracks.firstOrNull()?.artworkUri

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(
                                shape = RoundedCornerShape(16.dp),
                                thickness = if (isLikedPlaylist) GlassThickness.THICK else GlassThickness.REGULAR,
                                tintColor = if (isLikedPlaylist) AppleMusicCrimson else Color.White,
                                tintAlpha = if (isLikedPlaylist) 0.22f else 0.05f,
                                borderWidth = 0.9.dp,
                                accentColor = if (isLikedPlaylist) AppleMusicCrimson else Color.White.copy(alpha = 0.25f)
                            )
                            .clickable { if (!isEditMode) selectedPlaylistId = pl.id }
                            .padding(vertical = 10.dp, horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AnimatedVisibility(
                            visible = isEditMode && !isLikedPlaylist,
                            enter = expandHorizontally(animationSpec = LiquidMotion.fluid()) + fadeIn(),
                            exit = shrinkHorizontally(animationSpec = LiquidMotion.fluid()) + fadeOut()
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(end = 10.dp)
                                    .clickable { onDeletePlaylist(pl.id) }
                            ) {
                                AppleEditMinusBadgeIcon(size = 20.dp)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isLikedPlaylist) {
                                        Brush.linearGradient(
                                            listOf(
                                                Color(0xFF4F46E5),
                                                Color(0xFF7C3AED),
                                                AuraSpotifyGreen
                                            )
                                        )
                                    } else {
                                        Brush.linearGradient(listOf(AuraSurfaceElevated, AuraSurfaceElevated))
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLikedPlaylist) {
                                Icon(
                                    imageVector = Icons.Default.Favorite,
                                    contentDescription = "My Liked Music",
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            } else if (firstArt != null) {
                                TrackArtworkThumbnail(
                                    artworkUri = firstArt,
                                    accentColor = palette.primary,
                                    size = 56.dp,
                                    shape = RoundedCornerShape(10.dp),
                                    iconSize = 26.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.QueueMusic,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = pl.name,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        fontSize = 15.5.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isLikedPlaylist) {
                                    Icon(
                                        imageVector = Icons.Default.PushPin,
                                        contentDescription = null,
                                        tint = AuraSpotifyGreen,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "${maxOf(plTracks.size, pl.trackIds.size)} ${Localization.getString("tracks", lang)}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = TextSecondary,
                                    fontSize = 12.5.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (plTracks.isNotEmpty()) {
                                IconButton(
                                    onClick = { onPlayTrackList(plTracks) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayCircleFilled,
                                        contentDescription = "Play",
                                        tint = AuraSpotifyGreen,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = { playlistForMoreSheet = pl },
                                modifier = Modifier
                                    .size(36.dp)
                                    .iosTouchFlex(pressedScale = 0.86f)
                            ) {
                                AppleMoreEllipsisIcon(
                                    tint = Color.White.copy(alpha = 0.72f),
                                    size = 18.dp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Unified iOS 26 Liquid Glass Action Sheet for Playlist Row (...)
    playlistForMoreSheet?.let { pl ->
        val isLiked = pl.id == LikedTracksStore.MY_LIKED_PLAYLIST_ID ||
            pl.name.equals(LikedTracksStore.MY_LIKED_PLAYLIST_NAME, ignoreCase = true)
        val plCover = customCoversMap[pl.id] ?: allTracks.firstOrNull { it.id in pl.trackIds }?.artworkUri
        val rowActions = buildList {
            add(
                GlassSheetAction(
                    id = "row_pl_add",
                    title = if (isFa) "افزودن آهنگ" else "Add Songs",
                    icon = { tint -> Icon(Icons.Default.PlaylistAdd, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp)) },
                    onClick = {
                        playlistForMoreSheet = null
                        targetPlaylistForAdding = pl
                    }
                )
            )
            add(
                GlassSheetAction(
                    id = "row_pl_cover",
                    title = if (isFa) "بارگذاری کاور دلخواه" else "Upload Custom Cover",
                    icon = { tint -> AppleUploadCoverIcon(tint = tint, size = 21.dp) },
                    onClick = {
                        playlistForMoreSheet = null
                        playlistIdForCoverUpload = pl.id
                        rowCoverPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )
            )
            if (!isLiked) {
                add(
                    GlassSheetAction(
                        id = "row_pl_rename",
                        title = if (isFa) "تغییر نام" else "Rename",
                        icon = { tint -> Icon(Icons.Default.Edit, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) },
                        onClick = {
                            playlistForMoreSheet = null
                            renamePlaylistNewName = pl.name
                            playlistToRename = pl
                        }
                    )
                )
                add(
                    GlassSheetAction(
                        id = "row_pl_delete",
                        title = if (isFa) "حذف پلی‌لیست" else "Delete Playlist",
                        icon = { tint -> Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp)) },
                        isDestructive = true,
                        isDividerBefore = true,
                        onClick = {
                            playlistForMoreSheet = null
                            onDeletePlaylist(pl.id)
                        }
                    )
                )
            }
        }
        LiquidGlassActionSheet(
            title = pl.name,
            subtitle = "${pl.trackIds.size} ${Localization.getString("tracks", lang)}",
            artworkUri = plCover,
            accentColor = if (palette.isMonochrome) AppleMusicCrimson else palette.primary,
            actions = rowActions,
            onDismiss = { playlistForMoreSheet = null },
            trackIdForArtwork = pl.id
        )
    }

    if (showNameDialog) {
        LiquidGlassPlaylistNameDialog(
            title = Localization.getString("create_playlist", lang),
            subtitle = if (isFa)
                "نام پلی‌لیست جدید را وارد کنید و سپس آهنگ‌های دلخواه را انتخاب نمایید."
            else
                "Name your playlist, then choose the tracks to include.",
            placeholder = Localization.getString("playlist_name", lang),
            value = pendingPlaylistName,
            onValueChange = { pendingPlaylistName = it },
            confirmLabel = if (isFa) "انتخاب آهنگ‌ها" else "Select Songs",
            cancelLabel = Localization.getString("cancel", lang),
            accentColor = if (palette.isMonochrome) AppleMusicCrimson else palette.primary,
            onDismiss = { showNameDialog = false },
            onConfirm = {
                if (pendingPlaylistName.isNotBlank()) {
                    showNameDialog = false
                    showSongPickerForNewPlaylist = true
                }
            }
        )
    }

    if (showSongPickerForNewPlaylist) {
        TrackPickerSheet(
            allTracks = allTracks,
            favoriteTracks = favoriteTracks,
            initialSelectedTrackIds = emptySet(),
            playlistTitle = pendingPlaylistName,
            titleText = if (isFa) "افزودن آهنگ به «$pendingPlaylistName»" else "Add Songs to \"$pendingPlaylistName\"",
            confirmButtonText = if (isFa) "ایجاد پلی‌لیست" else "Create Playlist",
            settings = settings,
            palette = palette,
            onDismiss = { showSongPickerForNewPlaylist = false },
            onConfirm = { selectedIds ->
                if (pendingPlaylistName.isNotBlank()) {
                    onCreatePlaylistWithTracks(pendingPlaylistName.trim(), selectedIds)
                }
                showSongPickerForNewPlaylist = false
                pendingPlaylistName = ""
            }
        )
    }

    targetPlaylistForAdding?.let { pl ->
        TrackPickerSheet(
            allTracks = allTracks,
            favoriteTracks = favoriteTracks,
            initialSelectedTrackIds = pl.trackIds.toSet(),
            playlistTitle = pl.name,
            titleText = if (isFa) "افزودن آهنگ به «${pl.name}»" else "Add Songs to \"${pl.name}\"",
            confirmButtonText = if (isFa) "ذخیره تغییرات" else "Save Changes",
            settings = settings,
            palette = palette,
            onDismiss = { targetPlaylistForAdding = null },
            onConfirm = { selectedIds ->
                onAddTracksToPlaylist(pl.id, selectedIds)
                targetPlaylistForAdding = null
            }
        )
    }

    playlistToRename?.let { pl ->
        LiquidGlassPlaylistNameDialog(
            title = if (isFa) "تغییر نام پلی‌لیست" else "Rename Playlist",
            subtitle = if (isFa)
                "نام جدیدی برای این پلی‌لیست انتخاب کنید."
            else
                "Enter a new title for this playlist.",
            placeholder = Localization.getString("playlist_name", lang),
            value = renamePlaylistNewName,
            onValueChange = { renamePlaylistNewName = it },
            confirmLabel = Localization.getString("save", lang),
            cancelLabel = Localization.getString("cancel", lang),
            accentColor = if (palette.isMonochrome) AppleMusicCrimson else palette.primary,
            onDismiss = { playlistToRename = null },
            onConfirm = {
                val trimmed = renamePlaylistNewName.trim()
                if (trimmed.isNotBlank()) {
                    onRenamePlaylist(pl.id, trimmed)
                }
                playlistToRename = null
            }
        )
    }
}

@Composable
private fun LiquidGlassPlaylistNameDialog(
    title: String,
    subtitle: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    confirmLabel: String,
    cancelLabel: String,
    accentColor: Color,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val canConfirm = value.isNotBlank()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .widthIn(max = 420.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xF01C1D24),
                            Color(0xF5111217)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.28f),
                            Color.White.copy(alpha = 0.08f)
                        )
                    ),
                    shape = RoundedCornerShape(30.dp)
                )
        ) {
            // Subtle ambient top glass tint
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                accentColor.copy(alpha = 0.18f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Frosted Glass Emblem
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.16f),
                                    Color.White.copy(alpha = 0.06f)
                                )
                            )
                        )
                        .border(
                            0.8.dp,
                            Color.White.copy(alpha = 0.24f),
                            RoundedCornerShape(18.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    ApplePlaylistsIcon(
                        tint = Color.White,
                        size = 24.dp
                    )
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(18.dp))

                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    placeholder = {
                        Text(
                            text = placeholder,
                            color = Color.White.copy(alpha = 0.42f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Color.White,
                        focusedContainerColor = Color.White.copy(alpha = 0.09f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.06f),
                        focusedBorderColor = Color.White.copy(alpha = 0.46f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.14f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playlist_name_input")
                )

                Spacer(Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .iosTouchFlex()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                            .clickable(onClick = onDismiss)
                            .testTag("playlist_dialog_cancel"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = cancelLabel,
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1.25f)
                            .height(48.dp)
                            .iosTouchFlex()
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                if (canConfirm) Color.White else Color.White.copy(alpha = 0.14f)
                            )
                            .clickable(enabled = canConfirm, onClick = onConfirm)
                            .testTag("playlist_dialog_confirm"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = confirmLabel,
                            color = if (canConfirm) Color(0xFF0A0A0D) else Color.White.copy(alpha = 0.36f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

