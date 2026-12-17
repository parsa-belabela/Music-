package com.example.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.StarOutline
import coil.compose.AsyncImage
import com.example.R
import com.example.audio.AmbientPalette
import com.example.data.model.AppLanguage
import com.example.data.model.LyricsLine
import com.example.data.model.Track
import com.example.rememberAuraCoverRequest
import com.example.ui.theme.LiquidMotion
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.VazirmatnFontFamily
import com.example.ui.theme.iosTouchFlex
import com.example.util.ShareStudioTheme
import com.example.util.SongShareCardGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val STORY_PERSIAN_CHAR_REGEX =
    Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF\\uFB50-\\uFDFF\\uFE70-\\uFEFF]")

internal val StoryVazirmatnFontFamily: FontFamily = VazirmatnFontFamily

internal val StoryIosSansFontFamily: FontFamily = PlusJakartaFontFamily

internal fun isPersianStoryText(text: String): Boolean =
    STORY_PERSIAN_CHAR_REGEX.containsMatchIn(text)

@Composable
fun ShareSongDialog(
    track: Track,
    palette: AmbientPalette,
    language: AppLanguage,
    lyrics: List<LyricsLine> = emptyList(),
    initialSelectedLyrics: List<String> = emptyList(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var isSharingStory by remember { mutableStateOf(false) }
    var isSavingGallery by remember { mutableStateOf(false) }
    var savedCheckmarkVisible by remember { mutableStateOf(false) }

    var selectedTheme by remember { mutableStateOf(ShareStudioTheme.LIQUID_GLASS) }

    val validLyrics = remember(lyrics) {
        lyrics.map { it.text.trim() }.filter { it.isNotEmpty() }
    }

    val selectedLyricIndices = remember(track.id, validLyrics) {
        mutableStateListOf<Int>().apply {
            if (initialSelectedLyrics.isNotEmpty() && validLyrics.isNotEmpty()) {
                initialSelectedLyrics.forEach { initLine ->
                    val foundIdx = validLyrics.indexOfFirst { it.equals(initLine.trim(), ignoreCase = true) }
                    if (foundIdx != -1 && !contains(foundIdx) && size < 4) {
                        add(foundIdx)
                    }
                }
                sort()
            } else if (validLyrics.isNotEmpty()) {
                val defaultCount = minOf(4, validLyrics.size)
                for (i in 0 until defaultCount) {
                    add(i)
                }
            }
        }
    }

    var isLyricsMode by remember(track.id) {
        mutableStateOf(initialSelectedLyrics.isNotEmpty() || validLyrics.isNotEmpty())
    }
    var isLyricsPickerOpen by remember { mutableStateOf(false) }

    val activeLyricsForCard: List<String> = remember(
        isLyricsMode,
        selectedLyricIndices.toList(),
        validLyrics,
        initialSelectedLyrics
    ) {
        if (!isLyricsMode) {
            emptyList()
        } else if (selectedLyricIndices.isNotEmpty()) {
            selectedLyricIndices.sorted().mapNotNull { validLyrics.getOrNull(it) }.take(4)
        } else if (initialSelectedLyrics.isNotEmpty()) {
            initialSelectedLyrics.map { it.trim() }.filter { it.isNotEmpty() }.take(4)
        } else {
            validLyrics.take(4)
        }
    }

    val bigCoverUrl = remember(track.id, track.artworkUri) {
        track.artworkUri?.takeIf { it.isNotBlank() && !it.startsWith("http", ignoreCase = true) }.orEmpty()
    }

    var softwareCoverBitmap by remember(track.id, bigCoverUrl) { mutableStateOf<Bitmap?>(null) }
    var blurredBackgroundBitmap by remember(track.id, bigCoverUrl) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(track.id, bigCoverUrl) {
        val loaded = SongShareCardGenerator.loadSoftwareCoverBitmap(context, track)
        if (loaded != null) {
            softwareCoverBitmap = loaded
            blurredBackgroundBitmap = withContext(Dispatchers.Default) {
                SongShareCardGenerator.createHeavyBlurredBitmap(
                    source = loaded,
                    targetW = 200,
                    targetH = 356,
                    radius = 16
                )
            }
        }
    }

    // Subtle 3D tilt parallax driven by pointer drag on the 9:16 card
    var rawTiltX by remember { mutableFloatStateOf(0f) }
    var rawTiltY by remember { mutableFloatStateOf(0f) }
    val tiltX by animateFloatAsState(
        targetValue = rawTiltX,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 320f),
        label = "ShareCardTiltX"
    )
    val tiltY by animateFloatAsState(
        targetValue = rawTiltY,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 320f),
        label = "ShareCardTiltY"
    )

    val cycleTheme: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        selectedTheme = ShareStudioTheme.fromIndex(selectedTheme.index + 1)
    }

    val toggleLyricsMode: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (isLyricsMode) {
            isLyricsMode = false
            isLyricsPickerOpen = false
        } else {
            if (validLyrics.isEmpty() && initialSelectedLyrics.isEmpty()) {
                Toast.makeText(context, "No lyrics available for this track", Toast.LENGTH_SHORT).show()
            } else {
                if (selectedLyricIndices.isEmpty() && validLyrics.isNotEmpty()) {
                    val defaultCount = minOf(2, validLyrics.size)
                    for (i in 0 until defaultCount) {
                        selectedLyricIndices.add(i)
                    }
                }
                isLyricsMode = true
            }
        }
    }

    val downloadToGallery: () -> Unit = {
        if (!isSavingGallery && !isSharingStory) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            isSavingGallery = true
            scope.launch {
                val ok = SongShareCardGenerator.saveShareStudioPngToGallery(
                    context = context,
                    track = track,
                    palette = palette,
                    selectedLyricLines = activeLyricsForCard,
                    theme = selectedTheme,
                    preloadedCover = softwareCoverBitmap
                )
                isSavingGallery = false
                if (ok) {
                    savedCheckmarkVisible = true
                    Toast.makeText(context, "Saved to Gallery", Toast.LENGTH_SHORT).show()
                    delay(1800L)
                    savedCheckmarkVisible = false
                } else {
                    Toast.makeText(context, "Could not save image", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val shareToStory: () -> Unit = {
        if (!isSharingStory && !isSavingGallery) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            isSharingStory = true
            scope.launch {
                val uri = SongShareCardGenerator.generateShareStudioPngUri(
                    context = context,
                    track = track,
                    palette = palette,
                    selectedLyricLines = activeLyricsForCard,
                    theme = selectedTheme,
                    preloadedCover = softwareCoverBitmap
                )
                isSharingStory = false
                if (uri != null) {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_TEXT, "${track.title} — ${track.artist}\n#AuraMusic")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share to Story"))
                } else {
                    Toast.makeText(context, "Error generating story PNG", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { win ->
                win.setLayout(
                    android.view.WindowManager.LayoutParams.MATCH_PARENT,
                    android.view.WindowManager.LayoutParams.MATCH_PARENT
                )
                win.setDimAmount(0f)
                win.setBackgroundDrawableResource(android.R.color.transparent)
                WindowCompat.setDecorFitsSystemWindows(win, false)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF06070B))
        ) {
            // 1. Ambient Full-Screen Blurred Cover-Art Mesh Background
            ShareStudioAmbientBackdrop(
                blurredBitmap = blurredBackgroundBitmap,
                coverBitmap = softwareCoverBitmap,
                palette = palette
            )

            // 2. Main Vertical Studio Layout — Strict 3-Zone Edge-to-Edge Proportional Fit
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .padding(horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Zone 1: Top Header (wrapContentHeight)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                        .padding(top = 8.dp)
                ) {
                    ShareStudioTopHeader(
                        isLyricsMode = isLyricsMode,
                        onToggleLyrics = toggleLyricsMode,
                        onDismiss = onDismiss
                    )
                }

                // Zone 2: Center Preview Stage (weight(1f) -> 9:16 card scales fluidly on every phone)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val frameShape = RoundedCornerShape(30.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(9f / 16f, matchHeightConstraintsFirst = true)
                            .graphicsLayer {
                                rotationX = tiltX
                                rotationY = tiltY
                                cameraDistance = 14f * density.density
                            }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragEnd = {
                                        rawTiltX = 0f
                                        rawTiltY = 0f
                                    },
                                    onDragCancel = {
                                        rawTiltX = 0f
                                        rawTiltY = 0f
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        rawTiltY = (rawTiltY + dragAmount.x * 0.08f).coerceIn(-9f, 9f)
                                        rawTiltX = (rawTiltX - dragAmount.y * 0.08f).coerceIn(-9f, 9f)
                                    }
                                )
                            }
                            .shadow(
                                elevation = 32.dp,
                                shape = frameShape,
                                spotColor = Color.Black.copy(alpha = 0.85f),
                                ambientColor = Color.Black.copy(alpha = 0.70f)
                            )
                            .clip(frameShape)
                            .border(
                                width = 1.6.dp,
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.50f),
                                        Color.White.copy(alpha = 0.22f),
                                        Color.White.copy(alpha = 0.36f)
                                    )
                                ),
                                shape = frameShape
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = cycleTheme
                            )
                            .testTag("share_story_preview_card"),
                        contentAlignment = Alignment.Center
                    ) {
                        // Theme Background Crossfade
                        Crossfade(
                            targetState = selectedTheme,
                            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                            modifier = Modifier.fillMaxSize(),
                            label = "ShareStudioThemeCrossfade"
                        ) { theme ->
                            StoryCardBackgroundCanvas(
                                theme = theme,
                                blurredBitmap = blurredBackgroundBitmap,
                                coverBitmap = softwareCoverBitmap,
                                bigCoverUrl = bigCoverUrl,
                                trackId = track.id,
                                palette = palette
                            )
                        }

                        // Centerpiece Liquid Glass Plaque (Music Card or Lyrics Card)
                        ShareStudioCenterPlaque(
                            track = track,
                            palette = palette,
                            theme = selectedTheme,
                            coverBitmap = softwareCoverBitmap,
                            bigCoverUrl = bigCoverUrl,
                            isLyricsMode = isLyricsMode,
                            selectedLyrics = activeLyricsForCard,
                            onTapLyricsToEdit = {
                                if (validLyrics.isNotEmpty()) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    isLyricsPickerOpen = !isLyricsPickerOpen
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.Center)
                                .offset(y = (-14).dp)
                        )

                        // Minimal Frosted "AURA MUSIC" Branding Pill near bottom
                        MinimalAuraStoryPill(
                            isLyricsMode = isLyricsMode,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 18.dp)
                        )
                    }
                }

                // Zone 3: Bottom Action Bar (wrapContentHeight, 100% above nav bar)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                        .padding(bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Horizontal Theme Selector Pills (Mode-Aware, Zero Neon Green)
                    ShareStudioThemeSelectorRow(
                        selectedTheme = selectedTheme,
                        isLyricsMode = isLyricsMode,
                        onSelectTheme = { theme ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedTheme = theme
                        }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Bottom Action Row: Circular Glass Download Button + Iridescent Frosted-White Share CTA
                    ShareStudioActionRow(
                        isSavingGallery = isSavingGallery,
                        savedCheckmarkVisible = savedCheckmarkVisible,
                        isSharingStory = isSharingStory,
                        onDownloadClick = downloadToGallery,
                        onShareClick = shareToStory
                    )
                }
            }

            // 3. Floating Liquid Glass Lyrics Line Picker Overlay (when tapping lyrics in Lyrics Mode)
            AnimatedVisibility(
                visible = isLyricsPickerOpen && isLyricsMode && validLyrics.isNotEmpty(),
                enter = fadeIn(tween(220)) + slideInVertically(
                    animationSpec = LiquidMotion.iosSheet(),
                    initialOffsetY = { it / 2 }
                ),
                exit = fadeOut(tween(180)) + slideOutVertically(
                    animationSpec = tween(200),
                    targetOffsetY = { it / 2 }
                ),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                LyricsLinePickerGlassSheet(
                    validLyrics = validLyrics,
                    selectedIndices = selectedLyricIndices,
                    onToggleLine = { idx ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (selectedLyricIndices.contains(idx)) {
                            if (selectedLyricIndices.size > 1) {
                                selectedLyricIndices.remove(idx)
                            }
                        } else if (selectedLyricIndices.size < 4) {
                            selectedLyricIndices.add(idx)
                            selectedLyricIndices.sort()
                        } else {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            Toast.makeText(context, "Up to 4 lines max", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onDone = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        isLyricsPickerOpen = false
                    }
                )
            }
        }
    }
}

@Composable
private fun ShareStudioAmbientBackdrop(
    blurredBitmap: Bitmap?,
    coverBitmap: Bitmap?,
    palette: AmbientPalette
) {
    Box(modifier = Modifier.fillMaxSize()) {
        val bgBmp = blurredBitmap ?: coverBitmap
        if (bgBmp != null) {
            Image(
                bitmap = bgBmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.56f }
            )
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(color = Color(0xFF06070B).copy(alpha = 0.58f))
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.primary.copy(alpha = 0.34f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.14f, size.height * 0.48f),
                    radius = size.width * 0.85f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.secondary.copy(alpha = 0.28f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.88f, size.height * 0.36f),
                    radius = size.width * 0.80f
                )
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF06070B).copy(alpha = 0.72f),
                        Color.Transparent,
                        Color(0xFF06070B).copy(alpha = 0.84f)
                    )
                )
            )
        }
    }
}

@Composable
private fun ShareStudioTopHeader(
    isLyricsMode: Boolean,
    onToggleLyrics: () -> Unit,
    onDismiss: () -> Unit
) {
    val pillBgColor by animateColorAsState(
        targetValue = if (isLyricsMode) Color(0xFFF6F7FB) else Color.White.copy(alpha = 0.12f),
        animationSpec = LiquidMotion.iosPill(),
        label = "LyricsPillBg"
    )
    val pillContentColor by animateColorAsState(
        targetValue = if (isLyricsMode) Color(0xFF0A0B10) else Color.White,
        animationSpec = LiquidMotion.iosPill(),
        label = "LyricsPillContent"
    )
    val pillBorderColor by animateColorAsState(
        targetValue = if (isLyricsMode) Color.White else Color.White.copy(alpha = 0.34f),
        animationSpec = LiquidMotion.iosPill(),
        label = "LyricsPillBorder"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Share Studio",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            AnimatedContent(
                targetState = isLyricsMode,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                label = "ShareStudioSubtitle"
            ) { lyricsOn ->
                Text(
                    text = if (lyricsOn) "Lyrics Card • Tap lines to edit" else "Tap card to switch style",
                    color = Color.White.copy(alpha = 0.56f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Luminous "+ Lyrics" / "Lyrics" Toggle Pill
            Box(
                modifier = Modifier
                    .height(38.dp)
                    .then(
                        if (isLyricsMode) {
                            Modifier.shadow(
                                elevation = 18.dp,
                                shape = RoundedCornerShape(50),
                                spotColor = Color.White.copy(alpha = 0.65f),
                                ambientColor = Color.White.copy(alpha = 0.50f)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .iosTouchFlex()
                    .clip(RoundedCornerShape(50))
                    .background(pillBgColor)
                    .border(
                        width = if (isLyricsMode) 1.4.dp else 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                pillBorderColor,
                                pillBorderColor.copy(alpha = if (isLyricsMode) 0.85f else 0.25f)
                            )
                        ),
                        shape = RoundedCornerShape(50)
                    )
                    .clickable(onClick = onToggleLyrics)
                    .padding(horizontal = 14.dp)
                    .testTag("share_lyrics_toggle"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FormatQuote,
                        contentDescription = null,
                        tint = pillContentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isLyricsMode) "Lyrics" else "+ Lyrics",
                        color = pillContentColor,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Circular Close (X) Liquid Glass Orb
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .iosTouchFlex()
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.36f),
                                Color.White.copy(alpha = 0.10f)
                            )
                        ),
                        shape = CircleShape
                    )
                    .clickable(onClick = onDismiss)
                    .testTag("share_close_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close Share Studio",
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun StoryCardBackgroundCanvas(
    theme: ShareStudioTheme,
    blurredBitmap: Bitmap?,
    coverBitmap: Bitmap?,
    bigCoverUrl: String,
    trackId: String,
    palette: AmbientPalette
) {
    when (theme) {
        ShareStudioTheme.LIQUID_GLASS -> {
            // Exact Snooze / SZA Reference: lush full-bleed softly blurred cover art backdrop
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.dominantDark)
            ) {
                val bmp = blurredBitmap ?: coverBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (bigCoverUrl.isNotBlank()) {
                    val req = rememberAuraCoverRequest(
                        trackId = trackId,
                        coverUrl = bigCoverUrl,
                        isLarge = true,
                        allowHardware = false
                    )
                    AsyncImage(
                        model = req,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(18.dp)
                    )
                }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                palette.dominantDark.copy(alpha = 0.22f),
                                Color.Transparent,
                                palette.dominantDark.copy(alpha = 0.34f)
                            )
                        )
                    )
                }
            }
        }

        ShareStudioTheme.AMBIENT_MESH -> {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF1B1028), Color(0xFF0D132B), Color(0xFF1D0B18))
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFDF6F2B).copy(alpha = 0.72f),
                            Color(0xFFC83E52).copy(alpha = 0.28f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.16f, size.height * 0.20f),
                        radius = size.width * 0.95f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF2B4ED8).copy(alpha = 0.66f),
                            Color(0xFF5A2FC4).copy(alpha = 0.26f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.85f, size.height * 0.42f),
                        radius = size.width * 0.88f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.primary.copy(alpha = 0.60f),
                            Color(0xFFA8224A).copy(alpha = 0.28f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.30f, size.height * 0.84f),
                        radius = size.width * 0.92f
                    )
                )
            }
        }

        ShareStudioTheme.MIDNIGHT_VINYL -> {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF06070B))
            ) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.primary.copy(alpha = 0.36f),
                            Color(0xFF2C3558).copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.46f),
                        radius = size.width * 0.92f
                    )
                )
                val cx = size.width * 0.5f
                val cy = size.height * 0.47f
                val maxR = size.height * 0.58f
                var r = size.width * 0.30f
                val step = size.width * 0.042f
                while (r < maxR) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.07f),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.dp.toPx())
                    )
                    r += step
                }
            }
        }

        ShareStudioTheme.EDITORIAL -> {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF1D161A), Color(0xFF121015), Color(0xFF0A090C))
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFC68F62).copy(alpha = 0.36f),
                            palette.primary.copy(alpha = 0.15f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.25f),
                        radius = size.width * 0.95f
                    )
                )
            }
        }
    }
}

@Composable
private fun ShareStudioCenterPlaque(
    track: Track,
    palette: AmbientPalette,
    theme: ShareStudioTheme,
    coverBitmap: Bitmap?,
    bigCoverUrl: String,
    isLyricsMode: Boolean,
    selectedLyrics: List<String>,
    onTapLyricsToEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val plaqueShape = RoundedCornerShape(22.dp)
    val isTitlePersian = remember(track.title) { isPersianStoryText(track.title) }
    val isArtistPersian = remember(track.artist) { isPersianStoryText(track.artist) }
    val darkTone = theme == ShareStudioTheme.MIDNIGHT_VINYL || theme == ShareStudioTheme.EDITORIAL

    Box(
        modifier = modifier
            .fillMaxWidth(if (isLyricsMode) 0.86f else 0.78f)
            .animateContentSize(animationSpec = LiquidMotion.iosSheet())
            .shadow(
                elevation = 24.dp,
                shape = plaqueShape,
                spotColor = Color.Black.copy(alpha = 0.70f),
                ambientColor = Color.Black.copy(alpha = 0.50f)
            )
            .clip(plaqueShape)
            .background(palette.dominantDark.copy(alpha = if (darkTone) 0.58f else 0.54f))
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (darkTone) 0.14f else 0.18f),
                        Color.White.copy(alpha = 0.05f),
                        Color.White.copy(alpha = if (darkTone) 0.09f else 0.13f)
                    )
                )
            )
            // Signature 1px crisp specular Liquid Glass rim
            .drawWithContent {
                drawContent()
                val cr = CornerRadius(22.dp.toPx(), 22.dp.toPx())
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.58f),
                            Color.White.copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.42f)
                        )
                    ),
                    cornerRadius = cr,
                    style = Stroke(width = 1.dp.toPx())
                )
            }
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        if (isLyricsMode && selectedLyrics.isNotEmpty()) {
            // Exact Reference Screenshot 1 ("Snooze / SZA") Liquid Glass Lyric Card
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StoryCoverArtwork(
                        track = track,
                        palette = palette,
                        coverBitmap = coverBitmap,
                        bigCoverUrl = bigCoverUrl,
                        cornerRadius = 10.dp,
                        modifier = Modifier.size(48.dp)
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = track.title,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontFamily = if (isTitlePersian) StoryVazirmatnFontFamily else StoryIosSansFontFamily,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            // Subtle frosted explicit/Aura badge matching Screenshot 1
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Color.White.copy(alpha = 0.58f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "A",
                                    color = Color(0xFF0E1622),
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = track.artist,
                            color = Color.White.copy(alpha = 0.66f),
                            fontSize = 11.5.sp,
                            fontFamily = if (isArtistPersian) StoryVazirmatnFontFamily else StoryIosSansFontFamily,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Two subtle frosted circular accent emblems matching Screenshot 1 (Star & More)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(0.7.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.StarOutline,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.88f),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(0.7.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreHoriz,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.88f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                val formattedQuote = remember(selectedLyrics) { selectedLyrics.joinToString("\n") }
                val isQuotePersian = remember(formattedQuote) { isPersianStoryText(formattedQuote) }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 128.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onTapLyricsToEdit)
                        .padding(vertical = 4.dp)
                        .testTag("share_lyrics_tap_edit"),
                    contentAlignment = if (isQuotePersian) Alignment.CenterEnd else Alignment.CenterStart
                ) {
                    Text(
                        text = formattedQuote,
                        color = Color.White,
                        fontSize = if (isQuotePersian) 17.sp else 18.sp,
                        fontFamily = if (isQuotePersian) StoryVazirmatnFontFamily else StoryIosSansFontFamily,
                        fontWeight = FontWeight.Bold,
                        lineHeight = if (isQuotePersian) 28.sp else 25.sp,
                        textAlign = if (isQuotePersian) TextAlign.Right else TextAlign.Left,
                        style = TextStyle(
                            textDirection = if (isQuotePersian) TextDirection.Rtl else TextDirection.Ltr,
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.35f),
                                offset = Offset(0f, 1.5f),
                                blurRadius = 6f
                            )
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            // Mode 1: Pure Liquid Glass Music Card (Image B, STRICTLY NO WAVEFORM BAR!)
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                StoryCoverArtwork(
                    track = track,
                    palette = palette,
                    coverBitmap = coverBitmap,
                    bigCoverUrl = bigCoverUrl,
                    cornerRadius = 18.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = track.title,
                    color = Color.White,
                    fontSize = 16.5.sp,
                    fontFamily = if (isTitlePersian) StoryVazirmatnFontFamily else StoryIosSansFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    style = TextStyle(textDirection = TextDirection.Content),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = track.artist,
                    color = Color.White.copy(alpha = 0.74f),
                    fontSize = 12.sp,
                    fontFamily = if (isArtistPersian) StoryVazirmatnFontFamily else StoryIosSansFontFamily,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    style = TextStyle(textDirection = TextDirection.Content),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun StoryCoverArtwork(
    track: Track,
    palette: AmbientPalette,
    coverBitmap: Bitmap?,
    bigCoverUrl: String,
    cornerRadius: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .shadow(elevation = 14.dp, shape = shape, spotColor = Color.Black.copy(alpha = 0.65f))
            .clip(shape)
            .background(Color(0xFF141724))
            .border(
                width = 0.8.dp,
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.05f))
                ),
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (coverBitmap != null) {
            Image(
                bitmap = coverBitmap.asImageBitmap(),
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (bigCoverUrl.isNotBlank()) {
            val req = rememberAuraCoverRequest(
                trackId = track.id,
                coverUrl = bigCoverUrl,
                isLarge = true,
                allowHardware = false
            )
            AsyncImage(
                model = req,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            MusicArtworkPlaceholder(
                title = track.title,
                artist = track.artist,
                trackId = track.id,
                palette = palette,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun MinimalAuraStoryPill(
    isLyricsMode: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.14f),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!isLyricsMode) {
                MiniAuraEqVector()
            }
            Text(
                text = "AURA MUSIC",
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp
            )
            if (isLyricsMode) {
                MiniAuraEqVector()
            }
        }
    }
}

@Composable
private fun MiniAuraEqVector() {
    Canvas(modifier = Modifier.size(width = 14.dp, height = 10.dp)) {
        val heights = floatArrayOf(0.40f, 0.78f, 1.0f, 0.62f, 0.85f, 0.45f)
        val barW = size.width / (heights.size * 1.65f)
        val gap = (size.width - barW * heights.size) / (heights.size - 1).coerceAtLeast(1)
        heights.forEachIndexed { idx, frac ->
            val bh = size.height * frac
            val left = idx * (barW + gap)
            drawRoundRect(
                color = Color.White.copy(alpha = 0.92f),
                topLeft = Offset(left, (size.height - bh) / 2f),
                size = Size(barW, bh),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }
    }
}

@Composable
private fun ShareStudioThemeSelectorRow(
    selectedTheme: ShareStudioTheme,
    isLyricsMode: Boolean,
    onSelectTheme: (ShareStudioTheme) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("share_theme_selector"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(ShareStudioTheme.entries, key = { it.index }) { theme ->
            val isSelected = theme == selectedTheme
            val bgColor by animateColorAsState(
                targetValue = if (isSelected) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.08f),
                animationSpec = LiquidMotion.iosPill(),
                label = "ThemePillBg"
            )
            val textColor by animateColorAsState(
                targetValue = if (isSelected) Color.White else Color.White.copy(alpha = 0.68f),
                animationSpec = LiquidMotion.iosPill(),
                label = "ThemePillText"
            )

            Box(
                modifier = Modifier
                    .height(38.dp)
                    .iosTouchFlex()
                    .then(
                        if (isSelected) {
                            Modifier.drawBehind {
                                // Subtle luminous white specular outer bloom + bottom rim highlight
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.24f),
                                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                                    style = Stroke(width = 4.dp.toPx())
                                )
                            }
                        } else {
                            Modifier
                        }
                    )
                    .clip(RoundedCornerShape(50))
                    .background(bgColor)
                    .border(
                        width = if (isSelected) 1.5.dp else 0.9.dp,
                        color = if (isSelected) Color.White.copy(alpha = 0.95f) else Color.White.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(50)
                    )
                    .clickable { onSelectTheme(theme) }
                    .padding(horizontal = 16.dp)
                    .testTag("share_theme_pill_${theme.index}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = theme.labelForMode(isLyricsMode),
                    color = textColor,
                    fontSize = 13.5.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ShareStudioActionRow(
    isSavingGallery: Boolean,
    savedCheckmarkVisible: Boolean,
    isSharingStory: Boolean,
    onDownloadClick: () -> Unit,
    onShareClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: Circular Liquid Glass Download Button
        Box(
            modifier = Modifier
                .size(52.dp)
                .iosTouchFlex()
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.40f),
                            Color.White.copy(alpha = 0.12f)
                        )
                    ),
                    shape = CircleShape
                )
                .clickable(enabled = !isSavingGallery && !isSharingStory, onClick = onDownloadClick)
                .testTag("share_download_button"),
            contentAlignment = Alignment.Center
        ) {
            if (isSavingGallery) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                AnimatedContent(
                    targetState = savedCheckmarkVisible,
                    transitionSpec = {
                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.7f)) togetherWith
                            (fadeOut(tween(140)) + scaleOut(targetScale = 0.7f))
                    },
                    label = "DownloadCheckAnim"
                ) { saved ->
                    Icon(
                        imageVector = if (saved) Icons.Default.Check else Icons.Default.Download,
                        contentDescription = if (saved) "Saved to Gallery" else "Download Story PNG",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Right: Full-Flex Luminous Iridescent Frosted-White Liquid Glass CTA Pill
        val ctaShape = RoundedCornerShape(50)
        Box(
            modifier = Modifier
                .weight(1f)
                .height(52.dp)
                .shadow(
                    elevation = 20.dp,
                    shape = ctaShape,
                    spotColor = Color.White.copy(alpha = 0.35f),
                    ambientColor = Color.White.copy(alpha = 0.25f)
                )
                .iosTouchFlex()
                .clip(ctaShape)
                .background(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFFF6F0F8),
                            Color(0xFFFFFFFF),
                            Color(0xFFEAF2FC),
                            Color(0xFFF5EEFA)
                        )
                    )
                )
                .border(
                    width = 1.2.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White,
                            Color.White.copy(alpha = 0.65f)
                        )
                    ),
                    shape = ctaShape
                )
                .clickable(enabled = !isSharingStory && !isSavingGallery, onClick = onShareClick)
                .testTag("share_to_story_button"),
            contentAlignment = Alignment.Center
        ) {
            if (isSharingStory) {
                CircularProgressIndicator(
                    color = Color(0xFF0A0B10),
                    strokeWidth = 2.2.dp,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.IosShare,
                        contentDescription = null,
                        tint = Color(0xFF0A0B10),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Share to Story",
                        color = Color(0xFF0A0B10),
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp
                    )
                }
            }
        }
    }
}

@Composable
private fun LyricsLinePickerGlassSheet(
    validLyrics: List<String>,
    selectedIndices: List<Int>,
    onToggleLine: (Int) -> Unit,
    onDone: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .heightIn(max = 320.dp),
        shape = RoundedCornerShape(26.dp),
        color = Color(0xFF10131F).copy(alpha = 0.94f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.10f))
            )
        ),
        shadowElevation = 28.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Select Lyric Lines",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${selectedIndices.size}/4 selected",
                        color = Color.White.copy(alpha = 0.56f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Surface(
                    onClick = onDone,
                    shape = RoundedCornerShape(50),
                    color = Color.White,
                    modifier = Modifier
                        .iosTouchFlex()
                        .testTag("share_lyrics_picker_done")
                ) {
                    Text(
                        text = "Done",
                        color = Color(0xFF0A0B10),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                itemsIndexed(validLyrics) { idx, lineText ->
                    val isSelected = selectedIndices.contains(idx)
                    val lineIsPersian = isPersianStoryText(lineText)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isSelected) Color.White.copy(alpha = 0.18f)
                                else Color.White.copy(alpha = 0.05f)
                            )
                            .border(
                                width = if (isSelected) 1.dp else 0.6.dp,
                                color = if (isSelected) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.10f),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { onToggleLine(idx) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) Color.White else Color.White.copy(alpha = 0.14f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color(0xFF0A0B10),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }

                        Text(
                            text = lineText,
                            color = if (isSelected) Color.White else Color.White.copy(alpha = 0.72f),
                            fontSize = 13.5.sp,
                            fontFamily = if (lineIsPersian) StoryVazirmatnFontFamily else StoryIosSansFontFamily,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                textDirection = if (lineIsPersian) TextDirection.Rtl else TextDirection.Ltr
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
