package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.PlaylistAddCheck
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
import com.example.data.model.Track
import com.example.ui.theme.LiquidMotion
import com.example.ui.theme.iosTouchFlex

enum class TrackPickerFilter {
    ALL,
    FAVORITES,
    RECENT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackPickerSheet(
    allTracks: List<Track>,
    favoriteTracks: List<Track> = emptyList(),
    initialSelectedTrackIds: Set<String> = emptySet(),
    playlistTitle: String = "",
    titleText: String? = null,
    confirmButtonText: String? = null,
    settings: AppSettings,
    palette: AmbientPalette,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit
) {
    val lang = settings.language
    val isFa = lang == AppLanguage.PERSIAN
    val haptic = LocalHapticFeedback.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(TrackPickerFilter.ALL) }
    var selectedTrackIds by remember { mutableStateOf(initialSelectedTrackIds.toMutableSet()) }

    val filteredTracks = remember(allTracks, favoriteTracks, searchQuery, selectedFilter) {
        val baseList = when (selectedFilter) {
            TrackPickerFilter.ALL -> allTracks
            TrackPickerFilter.FAVORITES -> favoriteTracks.ifEmpty { allTracks.filter { it.isFavorite } }
            TrackPickerFilter.RECENT -> allTracks.takeLast(30).reversed()
        }

        if (searchQuery.isBlank()) {
            baseList
        } else {
            val q = searchQuery.trim().lowercase()
            baseList.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.Transparent,
        scrimColor = Color.Black.copy(alpha = 0.78f),
        dragHandle = null,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        val sheetShape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .shadow(28.dp, sheetShape, spotColor = Color.Black)
                .clip(sheetShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xF5131622),
                            Color(0xFA0B0D14),
                            Color(0xFF07080D)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.34f),
                            Color.White.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    ),
                    shape = sheetShape
                )
                .navigationBarsPadding()
                .padding(top = 12.dp, start = 18.dp, end = 18.dp, bottom = 14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Sleek iOS 26 Drag Pill
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.32f))
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Floating Liquid Glass Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = titleText ?: if (isFa) "انتخاب آهنگ‌ها" else "Select Songs",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.3).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (playlistTitle.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isFa) "پلی‌لیست: $playlistTitle" else "Playlist • $playlistTitle",
                                color = Color.White.copy(alpha = 0.58f),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val allInFilterSelected = filteredTracks.isNotEmpty() && filteredTracks.all { it.id in selectedTrackIds }
                        Box(
                            modifier = Modifier
                                .height(34.dp)
                                .iosTouchFlex()
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.10f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val currentIds = filteredTracks.map { it.id }
                                    val updated = selectedTrackIds.toMutableSet()
                                    if (allInFilterSelected) {
                                        updated.removeAll(currentIds.toSet())
                                    } else {
                                        updated.addAll(currentIds)
                                    }
                                    selectedTrackIds = updated
                                }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (allInFilterSelected) {
                                    if (isFa) "لغو همه" else "Clear All"
                                } else {
                                    if (isFa) "انتخاب همه" else "Select All"
                                },
                                color = Color.White.copy(alpha = 0.90f),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .iosTouchFlex()
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.11f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Smoked Liquid Glass Search Bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(
                            width = 0.9.dp,
                            brush = Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.08f))
                            ),
                            shape = RoundedCornerShape(16.dp)
                        )
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = if (isFa) "جستجوی آهنگ، خواننده یا آلبوم..." else "Search songs, artists, albums...",
                                color = Color.White.copy(alpha = 0.48f),
                                fontSize = 13.5.sp
                            )
                        },
                        leadingIcon = {
                            AppleSearchMagnifierIcon(
                                tint = Color.White.copy(alpha = 0.72f),
                                size = 18.dp
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .padding(end = 6.dp)
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .clickable { searchQuery = "" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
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
                            cursorColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("track_picker_search_input")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Sleek Liquid Glass Filter Pills
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        LiquidPickerFilterPill(
                            label = if (isFa) "همه (${allTracks.size})" else "All Songs (${allTracks.size})",
                            selected = selectedFilter == TrackPickerFilter.ALL,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedFilter = TrackPickerFilter.ALL
                            }
                        )
                    }
                    item {
                        LiquidPickerFilterPill(
                            label = if (isFa) "علاقه‌مندی‌ها" else "Favorites",
                            selected = selectedFilter == TrackPickerFilter.FAVORITES,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedFilter = TrackPickerFilter.FAVORITES
                            }
                        )
                    }
                    item {
                        LiquidPickerFilterPill(
                            label = if (isFa) "اخیراً اضافه شده" else "Recent",
                            selected = selectedFilter == TrackPickerFilter.RECENT,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedFilter = TrackPickerFilter.RECENT
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Track Count & Selection Counter
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isFa) "${filteredTracks.size} آهنگ" else "${filteredTracks.size} songs",
                        color = Color.White.copy(alpha = 0.50f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (isFa) "${selectedTrackIds.size} انتخاب شده" else "${selectedTrackIds.size} selected",
                        color = if (selectedTrackIds.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.50f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Track List
                if (filteredTracks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.MusicOff,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (isFa) "هیچ آهنگی یافت نشد" else "No matching tracks",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 8.dp)
                    ) {
                        items(filteredTracks, key = { it.id }) { track ->
                            val isSelected = track.id in selectedTrackIds
                            val rowBg by animateColorAsState(
                                targetValue = if (isSelected) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.05f),
                                animationSpec = tween(180),
                                label = "pickerRowBg"
                            )
                            val rowBorder by animateColorAsState(
                                targetValue = if (isSelected) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.10f),
                                animationSpec = tween(180),
                                label = "pickerRowBorder"
                            )
                            val checkScale by animateFloatAsState(
                                targetValue = if (isSelected) 1.0f else 0.92f,
                                animationSpec = LiquidMotion.iosTap(),
                                label = "pickerCheckScale"
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(rowBg)
                                    .border(0.9.dp, rowBorder, RoundedCornerShape(16.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val updated = selectedTrackIds.toMutableSet()
                                        if (isSelected) updated.remove(track.id) else updated.add(track.id)
                                        selectedTrackIds = updated
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Smooth Animated Selection Circle
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .scale(checkScale)
                                        .clip(CircleShape)
                                        .background(if (isSelected) Color.White else Color.White.copy(alpha = 0.10f))
                                        .border(
                                            width = 1.dp,
                                            color = if (isSelected) Color.White else Color.White.copy(alpha = 0.28f),
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AnimatedContent(
                                        targetState = isSelected,
                                        transitionSpec = {
                                            (fadeIn(tween(140)) + scaleIn(initialScale = 0.6f)) togetherWith
                                                (fadeOut(tween(120)) + scaleOut(targetScale = 0.6f))
                                        },
                                        label = "pickerCheckIcon"
                                    ) { checked ->
                                        if (checked) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Selected",
                                                tint = Color(0xFF0A0B10),
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                TrackArtworkThumbnail(
                                    artworkUri = track.artworkUri,
                                    accentColor = palette.secondary,
                                    size = 44.dp,
                                    shape = RoundedCornerShape(10.dp),
                                    iconSize = 20.dp
                                )

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                            color = Color.White,
                                            textDirection = TextDirection.Content
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${track.artist} • ${track.durationFormatted}",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = Color.White.copy(alpha = if (isSelected) 0.78f else 0.54f),
                                            textDirection = TextDirection.Content
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Luminous Frosted-White Liquid Glass Primary CTA Button
                val isEnabled = selectedTrackIds.isNotEmpty()
                val ctaShape = RoundedCornerShape(50)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .iosTouchFlex()
                        .clip(ctaShape)
                        .background(
                            if (isEnabled) {
                                Brush.horizontalGradient(
                                    listOf(Color(0xFFF6F2F8), Color.White, Color(0xFFEAF2FC))
                                )
                            } else {
                                Brush.horizontalGradient(
                                    listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.10f))
                                )
                            }
                        )
                        .border(
                            width = 1.dp,
                            color = if (isEnabled) Color.White else Color.White.copy(alpha = 0.16f),
                            shape = ctaShape
                        )
                        .clickable(enabled = isEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onConfirm(selectedTrackIds.toList())
                            onDismiss()
                        }
                        .testTag("confirm_add_tracks_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlaylistAddCheck,
                            contentDescription = null,
                            tint = if (isEnabled) Color(0xFF0A0B10) else Color.White.copy(alpha = 0.42f),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (confirmButtonText != null) {
                                if (isEnabled) "$confirmButtonText (${selectedTrackIds.size})" else confirmButtonText
                            } else if (isFa) {
                                "افزودن ${selectedTrackIds.size} آهنگ"
                            } else {
                                "Add ${selectedTrackIds.size} Songs"
                            },
                            color = if (isEnabled) Color(0xFF0A0B10) else Color.White.copy(alpha = 0.42f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidPickerFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.08f),
        animationSpec = LiquidMotion.iosPill(),
        label = "pickerFilterBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) Color(0xFF0A0B10) else Color.White.copy(alpha = 0.76f),
        animationSpec = LiquidMotion.iosPill(),
        label = "pickerFilterText"
    )

    Box(
        modifier = Modifier
            .height(34.dp)
            .iosTouchFlex()
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .border(
                width = 0.9.dp,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(50)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
