package com.example.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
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

private enum class ShareStudioStep {
    SELECT_LYRICS,
    PREVIEW_SHARE
}

/**
 * 2-Step Liquid Glass Share Card Studio:
 * - Step 1 (SELECT_LYRICS): Shown FIRST whenever lyrics exist and none were pre-selected,
 *   letting the user manually choose 1–4 lyric lines (or continue with Cover Only).
 * - Step 2 (PREVIEW_SHARE): Exact 9:16 reference-template preview (full-bleed softly blurred cover art,
 *   compact floating frosted Liquid Glass header pill, and bold crisp unboxed white lyrics directly
 *   over the artwork underneath) strictly scaled to fit 100% cleanly on every screen with zero bottom cutoff.
 */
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
    val scope = rememberCoroutineScope()
    val isFa = language == AppLanguage.PERSIAN

    var isSharingStory by remember { mutableStateOf(false) }
    var isSavingGallery by remember { mutableStateOf(false) }
    var savedCheckmarkVisible by remember { mutableStateOf(false) }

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
            }
        }
    }

    // Start on Step 1 (Select Lyrics) FIRST when lyrics exist and caller didn't already pre-select lines
    var currentStep by remember(track.id) {
        mutableStateOf(
            if (initialSelectedLyrics.isEmpty() && validLyrics.isNotEmpty()) {
                ShareStudioStep.SELECT_LYRICS
            } else {
                ShareStudioStep.PREVIEW_SHARE
            }
        )
    }

    var useCoverOnly by remember(track.id) {
        mutableStateOf(initialSelectedLyrics.isEmpty() && validLyrics.isEmpty())
    }

    val activeLyricsForCard: List<String> = remember(
        useCoverOnly,
        selectedLyricIndices.toList(),
        validLyrics,
        initialSelectedLyrics
    ) {
        if (useCoverOnly) {
            emptyList()
        } else if (selectedLyricIndices.isNotEmpty()) {
            selectedLyricIndices.sorted().mapNotNull { validLyrics.getOrNull(it) }.take(4)
        } else if (initialSelectedLyrics.isNotEmpty()) {
            initialSelectedLyrics.map { it.trim() }.filter { it.isNotEmpty() }.take(4)
        } else {
            emptyList()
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
                // Soft, recognizable natural album-art blur matching all 4 reference templates
                SongShareCardGenerator.createHeavyBlurredBitmap(
                    source = loaded,
                    targetW = 240,
                    targetH = 426,
                    radius = 10
                )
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
                    theme = ShareStudioTheme.LIQUID_GLASS,
                    preloadedCover = softwareCoverBitmap
                )
                isSavingGallery = false
                if (ok) {
                    savedCheckmarkVisible = true
                    Toast.makeText(
                        context,
                        if (isFa) "در گالری ذخیره شد" else "Saved to Gallery",
                        Toast.LENGTH_SHORT
                    ).show()
                    delay(1600L)
                    savedCheckmarkVisible = false
                } else {
                    Toast.makeText(
                        context,
                        if (isFa) "خطا در ذخیره تصویر" else "Could not save image",
                        Toast.LENGTH_SHORT
                    ).show()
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
                    theme = ShareStudioTheme.LIQUID_GLASS,
                    preloadedCover = softwareCoverBitmap
                )
                isSharingStory = false
                if (uri != null) {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_TEXT, "${track.title} — ${track.artist}")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(
                        Intent.createChooser(intent, if (isFa) "اشتراک‌گذاری کارت" else "Share Card")
                    )
                } else {
                    Toast.makeText(
                        context,
                        if (isFa) "خطا در ساخت تصویر" else "Error generating image",
                        Toast.LENGTH_SHORT
                    ).show()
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

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                // Soft ambient backdrop behind the entire studio
                ShareStudioAmbientBackdrop(
                    blurredBitmap = blurredBackgroundBitmap,
                    coverBitmap = softwareCoverBitmap
                )

                AnimatedContent(
                    targetState = currentStep,
                    transitionSpec = {
                        if (targetState == ShareStudioStep.PREVIEW_SHARE) {
                            (fadeIn(tween(170)) + slideInHorizontally(LiquidMotion.fluid()) { it / 4 })
                                .togetherWith(fadeOut(tween(130)) + slideOutHorizontally(tween(150)) { -it / 5 })
                        } else {
                            (fadeIn(tween(170)) + slideInHorizontally(LiquidMotion.fluid()) { -it / 4 })
                                .togetherWith(fadeOut(tween(130)) + slideOutHorizontally(tween(150)) { it / 5 })
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "ShareStudioStepTransition"
                ) { step ->
                    when (step) {
                        ShareStudioStep.SELECT_LYRICS -> {
                            SelectLyricsStepScreen(
                                track = track,
                                palette = palette,
                                isFa = isFa,
                                validLyrics = validLyrics,
                                selectedIndices = selectedLyricIndices,
                                onToggleLine = { idx ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (selectedLyricIndices.contains(idx)) {
                                        selectedLyricIndices.remove(idx)
                                    } else if (selectedLyricIndices.size < 4) {
                                        selectedLyricIndices.add(idx)
                                        selectedLyricIndices.sort()
                                    } else {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        Toast.makeText(
                                            context,
                                            if (isFa) "حداکثر ۴ خط می‌توانید انتخاب کنید" else "Up to 4 lines max",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                onContinueWithLyrics = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    useCoverOnly = selectedLyricIndices.isEmpty()
                                    currentStep = ShareStudioStep.PREVIEW_SHARE
                                },
                                onContinueCoverOnly = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    useCoverOnly = true
                                    currentStep = ShareStudioStep.PREVIEW_SHARE
                                },
                                onDismiss = onDismiss
                            )
                        }

                        ShareStudioStep.PREVIEW_SHARE -> {
                            PreviewAndShareStepScreen(
                                track = track,
                                palette = palette,
                                isFa = isFa,
                                hasAvailableLyrics = validLyrics.isNotEmpty(),
                                activeLyrics = activeLyricsForCard,
                                coverBitmap = softwareCoverBitmap,
                                blurredBitmap = blurredBackgroundBitmap,
                                bigCoverUrl = bigCoverUrl,
                                isSavingGallery = isSavingGallery,
                                savedCheckmarkVisible = savedCheckmarkVisible,
                                isSharingStory = isSharingStory,
                                onBackToSelectLyrics = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    useCoverOnly = false
                                    currentStep = ShareStudioStep.SELECT_LYRICS
                                },
                                onDownloadClick = downloadToGallery,
                                onShareClick = shareToStory,
                                onDismiss = onDismiss
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareStudioAmbientBackdrop(
    blurredBitmap: Bitmap?,
    coverBitmap: Bitmap?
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
                    .graphicsLayer { alpha = 0.42f }
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.72f),
                            Color.Black.copy(alpha = 0.56f),
                            Color.Black.copy(alpha = 0.84f)
                        )
                    )
                )
        )
    }
}

/**
 * Step 1: Manual Lyric Line Selection Screen (guaranteed full viewport fit via systemBarsPadding).
 */
@Composable
private fun SelectLyricsStepScreen(
    track: Track,
    palette: AmbientPalette,
    isFa: Boolean,
    validLyrics: List<String>,
    selectedIndices: List<Int>,
    onToggleLine: (Int) -> Unit,
    onContinueWithLyrics: () -> Unit,
    onContinueCoverOnly: () -> Unit,
    onDismiss: () -> Unit
) {
    val selectedCount = selectedIndices.size
    val canContinue = selectedCount > 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        // Compact Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isFa) "انتخاب متن آهنگ" else "Select Lyrics",
                    color = Color.White,
                    fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 23.sp,
                    letterSpacing = (-0.4).sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isFa) {
                        "۱ تا ۴ خط انتخاب کنید ($selectedCount/۴)"
                    } else {
                        "Tap 1–4 lines for your card ($selectedCount/4)"
                    },
                    color = Color.White.copy(alpha = 0.66f),
                    fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            StudioGlassOrbButton(
                onClick = onDismiss,
                contentDescription = if (isFa) "بستن" else "Close",
                testTag = "share_select_close_button"
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Track mini context pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TrackArtworkThumbnail(
                artworkUri = track.artworkUri,
                accentColor = palette.vibrantAccent,
                size = 38.dp,
                shape = RoundedCornerShape(9.dp),
                title = track.title,
                artist = track.artist,
                trackId = track.id
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = Color.White,
                    fontFamily = if (isPersianStoryText(track.title)) StoryVazirmatnFontFamily else StoryIosSansFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    color = Color.White.copy(alpha = 0.64f),
                    fontFamily = if (isPersianStoryText(track.artist)) StoryVazirmatnFontFamily else StoryIosSansFontFamily,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Scrollable Lyrics List (weight(1f) guarantees bottom buttons NEVER get cut off)
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            itemsIndexed(validLyrics) { index, line ->
                val isSelected = selectedIndices.contains(index)
                val isLinePersian = isPersianStoryText(line)
                val rowBg by animateColorAsState(
                    targetValue = if (isSelected) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f),
                    animationSpec = tween(140),
                    label = "lyricRowBg"
                )
                val rowBorder by animateColorAsState(
                    targetValue = if (isSelected) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.12f),
                    animationSpec = tween(140),
                    label = "lyricRowBorder"
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .iosTouchFlex(pressedScale = 0.97f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(rowBg)
                        .border(if (isSelected) 1.2.dp else 0.8.dp, rowBorder, RoundedCornerShape(16.dp))
                        .clickable { onToggleLine(index) }
                        .padding(horizontal = 14.dp, vertical = 13.dp)
                        .testTag("share_select_lyric_line_$index"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = line,
                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.76f),
                        fontFamily = if (isLinePersian) StoryVazirmatnFontFamily else StoryIosSansFontFamily,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = if (isLinePersian) 15.5.sp else 15.sp,
                        lineHeight = if (isLinePersian) 24.sp else 21.sp,
                        textAlign = if (isLinePersian) TextAlign.Right else TextAlign.Left,
                        style = TextStyle(
                            textDirection = if (isLinePersian) TextDirection.Rtl else TextDirection.Ltr
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) Color.White else Color.Transparent)
                            .border(
                                width = 1.4.dp,
                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.34f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Bottom CTA Bar: Cover Only + Continue
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .height(50.dp)
                    .minimumInteractiveComponentSize()
                    .iosTouchFlex(pressedScale = 0.95f)
                    .clip(RoundedCornerShape(25.dp))
                    .background(Color.White.copy(alpha = 0.12f))
                    .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(25.dp))
                    .clickable(onClick = onContinueCoverOnly)
                    .padding(horizontal = 16.dp)
                    .testTag("share_cover_only_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isFa) "بدون متن" else "Cover Only",
                    color = Color.White,
                    fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp
                )
            }

            val continueBg by animateColorAsState(
                targetValue = if (canContinue) Color(0xFFF7F8FC) else Color.White.copy(alpha = 0.20f),
                animationSpec = tween(150),
                label = "shareContinueBg"
            )
            val continueText by animateColorAsState(
                targetValue = if (canContinue) Color(0xFF0A0B10) else Color.White.copy(alpha = 0.55f),
                animationSpec = tween(150),
                label = "shareContinueText"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .iosTouchFlex(pressedScale = 0.96f)
                    .clip(RoundedCornerShape(25.dp))
                    .background(continueBg)
                    .clickable(enabled = canContinue, onClick = onContinueWithLyrics)
                    .testTag("share_continue_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isFa) {
                        if (canContinue) "ادامه ($selectedCount خط)" else "خطی انتخاب کنید"
                    } else {
                        if (canContinue) "Continue ($selectedCount)" else "Select lines"
                    },
                    color = continueText,
                    fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        }
    }
}

/**
 * Step 2: Exact 9:16 Reference-Template Preview & Share Screen.
 * Fits 100% cleanly on every phone height via `weight(1f)` + `BoxWithConstraints` + `systemBarsPadding()`.
 */
@Composable
private fun PreviewAndShareStepScreen(
    track: Track,
    palette: AmbientPalette,
    isFa: Boolean,
    hasAvailableLyrics: Boolean,
    activeLyrics: List<String>,
    coverBitmap: Bitmap?,
    blurredBitmap: Bitmap?,
    bigCoverUrl: String,
    isSavingGallery: Boolean,
    savedCheckmarkVisible: Boolean,
    isSharingStory: Boolean,
    onBackToSelectLyrics: () -> Unit,
    onDownloadClick: () -> Unit,
    onShareClick: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Compact Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (hasAvailableLyrics) {
                StudioGlassOrbButton(
                    onClick = onBackToSelectLyrics,
                    contentDescription = if (isFa) "ویرایش متن" else "Edit Lyrics",
                    testTag = "share_edit_lyrics_back"
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(44.dp))
            }

            Text(
                text = if (isFa) "پیش‌نمایش کارت" else "Share Card",
                color = Color.White,
                fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )

            StudioGlassOrbButton(
                onClick = onDismiss,
                contentDescription = if (isFa) "بستن" else "Close",
                testTag = "share_close_button"
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Center 9:16 Card Stage (Strictly bounded inside weight(1f) -> NEVER clips or pushes bottom actions off!)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            val targetRatio = 9f / 16f
            val availableW = maxWidth
            val availableH = maxHeight
            val cardW: Dp
            val cardH: Dp
            if (availableW / availableH > targetRatio) {
                cardH = availableH
                cardW = availableH * targetRatio
            } else {
                cardW = availableW
                cardH = availableW / targetRatio
            }

            ReferenceTemplateStoryPreviewCard(
                track = track,
                palette = palette,
                activeLyrics = activeLyrics,
                coverBitmap = coverBitmap,
                blurredBitmap = blurredBitmap,
                bigCoverUrl = bigCoverUrl,
                cardWidth = cardW,
                cardHeight = cardH,
                modifier = Modifier
                    .size(cardW, cardH)
                    .testTag("share_story_preview_card")
            )
        }

        // Compact Bottom Action Row (100% visible above navigation bar on EVERY phone)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasAvailableLyrics) {
                StudioGlassOrbButton(
                    size = 50.dp,
                    onClick = onBackToSelectLyrics,
                    contentDescription = if (isFa) "تغییر خطوط متن" else "Edit Lyrics",
                    testTag = "share_edit_lyrics_button"
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Save to Gallery Orb
            StudioGlassOrbButton(
                size = 50.dp,
                onClick = onDownloadClick,
                contentDescription = if (isFa) "ذخیره در گالری" else "Save to Gallery",
                testTag = "share_download_button"
            ) {
                when {
                    isSavingGallery -> CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    savedCheckmarkVisible -> Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color(0xFF34C759),
                        modifier = Modifier.size(22.dp)
                    )
                    else -> Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Primary Frosted-White Share CTA
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .iosTouchFlex(pressedScale = 0.96f)
                    .clip(RoundedCornerShape(25.dp))
                    .background(Color(0xFFF7F8FC))
                    .clickable(enabled = !isSharingStory && !isSavingGallery, onClick = onShareClick)
                    .testTag("share_primary_cta_button"),
                contentAlignment = Alignment.Center
            ) {
                if (isSharingStory) {
                    CircularProgressIndicator(
                        color = Color(0xFF0A0B10),
                        strokeWidth = 2.2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.IosShare,
                            contentDescription = null,
                            tint = Color(0xFF0A0B10),
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = if (isFa) "اشتراک‌گذاری" else "Share",
                            color = Color(0xFF0A0B10),
                            fontFamily = if (isFa) VazirmatnFontFamily else PlusJakartaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Exact visual match for all 4 attached reference templates ("The Hills", "One Dance", "SAD!", "Circles"):
 * - Full-bleed softly blurred album art filling 9:16 frame (natural tones, no heavy muddy vignette)
 * - Compact horizontal floating frosted Liquid Glass header pill ONLY (cover + title + E/A badge + artist + Star + ...)
 * - Bold crisp white lyrics floating DIRECTLY over the blurred album art underneath with NO enclosing box!
 * - Zero bottom watermark clutter.
 */
@Composable
private fun ReferenceTemplateStoryPreviewCard(
    track: Track,
    palette: AmbientPalette,
    activeLyrics: List<String>,
    coverBitmap: Bitmap?,
    blurredBitmap: Bitmap?,
    bigCoverUrl: String,
    cardWidth: Dp,
    cardHeight: Dp,
    modifier: Modifier = Modifier
) {
    // Scale typography & geometry proportionally to preview width so 9:16 matches 1080x1920 export 1:1
    val scale = (cardWidth.value / 300f).coerceIn(0.68f, 1.30f)
    val frameRadius = (24f * scale).dp
    val frameShape = RoundedCornerShape(frameRadius)

    val isTitlePersian = remember(track.title) { isPersianStoryText(track.title) }
    val isArtistPersian = remember(track.artist) { isPersianStoryText(track.artist) }
    val hasLyrics = activeLyrics.isNotEmpty()

    Box(
        modifier = modifier
            .clip(frameShape)
            .background(Color(0xFF101216))
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.42f),
                        Color.White.copy(alpha = 0.14f),
                        Color.White.copy(alpha = 0.28f)
                    )
                ),
                shape = frameShape
            )
    ) {
        // 1. Full-bleed softly blurred album artwork (natural recognizable cover, zero heavy black scrim)
        val bgBmp = blurredBitmap ?: coverBitmap
        if (bgBmp != null) {
            Image(
                bitmap = bgBmp.asImageBitmap(),
                contentDescription = null,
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
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(12.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(palette.mutedMid, palette.dominantDark, Color.Black)
                        )
                    )
            )
        }

        // Ultra-subtle natural legibility veil (keeps artwork vivid & bright just like the 4 references)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.08f),
                            Color.Black.copy(alpha = 0.06f),
                            Color.Black.copy(alpha = 0.22f)
                        )
                    )
                )
        )

        if (hasLyrics) {
            // --- EXACT 4-REFERENCE LAYOUT: Compact Floating Glass Header Pill + Unboxed Floating Lyrics Below ---
            val topOffset = cardHeight * 0.26f
            val headerCorner = (18f * scale).dp
            val headerShape = RoundedCornerShape(headerCorner)
            val coverArtSize = (46f * scale).dp
            val coverCorner = (8f * scale).dp

            Column(
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .align(Alignment.TopCenter)
                    .padding(top = topOffset),
                horizontalAlignment = Alignment.Start
            ) {
                // Floating Horizontal Frosted Liquid Glass Header Pill ONLY
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(headerShape)
                        .background(Color(0xFF1A1E24).copy(alpha = 0.56f))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.16f),
                                    Color.White.copy(alpha = 0.04f),
                                    Color.White.copy(alpha = 0.09f)
                                )
                            )
                        )
                        .drawWithContent {
                            drawContent()
                            val cr = CornerRadius(headerCorner.toPx(), headerCorner.toPx())
                            drawRoundRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.52f),
                                        Color.White.copy(alpha = 0.18f),
                                        Color.White.copy(alpha = 0.34f)
                                    )
                                ),
                                cornerRadius = cr,
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                        .padding(horizontal = (12f * scale).dp, vertical = (11f * scale).dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy((10f * scale).dp)
                    ) {
                        // Left: Rounded Square Cover Art
                        StoryCoverArtwork(
                            track = track,
                            palette = palette,
                            coverBitmap = coverBitmap,
                            bigCoverUrl = bigCoverUrl,
                            cornerRadius = coverCorner,
                            modifier = Modifier.size(coverArtSize)
                        )

                        // Middle: Bold White Song Title + subtle badge + Muted Artist Name
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy((4f * scale).dp)
                            ) {
                                Text(
                                    text = track.title,
                                    color = Color.White,
                                    fontSize = (13.5f * scale).sp,
                                    fontFamily = if (isTitlePersian) StoryVazirmatnFontFamily else StoryIosSansFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Box(
                                    modifier = Modifier
                                        .size((12f * scale).dp)
                                        .clip(RoundedCornerShape((2.5f * scale).dp))
                                        .background(Color.White.copy(alpha = 0.56f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "A",
                                        color = Color(0xFF141820),
                                        fontSize = (7.5f * scale).sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height((1.5f * scale).dp))
                            Text(
                                text = track.artist,
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = (11f * scale).sp,
                                fontFamily = if (isArtistPersian) StoryVazirmatnFontFamily else StoryIosSansFontFamily,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Right: Two Frosted Circular Glass Accent Emblems (Star & ...)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy((6f * scale).dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val badgeOrbSize = (22f * scale).dp
                            Box(
                                modifier = Modifier
                                    .size(badgeOrbSize)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (track.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.92f),
                                    modifier = Modifier.size((12.5f * scale).dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(badgeOrbSize)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreHoriz,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.92f),
                                    modifier = Modifier.size((13f * scale).dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height((28f * scale).dp))

                // UNBOXED Bold High-Contrast White Lyrics Directly Over Blurred Album Artwork
                val formattedQuote = remember(activeLyrics) { activeLyrics.joinToString("\n") }
                val isQuotePersian = remember(formattedQuote) { isPersianStoryText(formattedQuote) }
                Text(
                    text = formattedQuote,
                    color = Color.White,
                    fontSize = ((if (isQuotePersian) 19f else 20.5f) * scale).sp,
                    fontFamily = if (isQuotePersian) StoryVazirmatnFontFamily else StoryIosSansFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = ((if (isQuotePersian) 30f else 26.5f) * scale).sp,
                    textAlign = if (isQuotePersian) TextAlign.Right else TextAlign.Left,
                    style = TextStyle(
                        textDirection = if (isQuotePersian) TextDirection.Rtl else TextDirection.Ltr,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.55f),
                            offset = Offset(0f, 2f),
                            blurRadius = 10f
                        )
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            // --- Cover Only Mode (Clean Floating Liquid Glass Cover Plaque Centered) ---
            val cardCorner = (20f * scale).dp
            val plaqueShape = RoundedCornerShape(cardCorner)
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .align(Alignment.Center)
                    .clip(plaqueShape)
                    .background(Color(0xFF1A1E24).copy(alpha = 0.56f))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.16f),
                                Color.White.copy(alpha = 0.05f),
                                Color.White.copy(alpha = 0.10f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.50f),
                                Color.White.copy(alpha = 0.18f),
                                Color.White.copy(alpha = 0.34f)
                            )
                        ),
                        shape = plaqueShape
                    )
                    .padding((14f * scale).dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    StoryCoverArtwork(
                        track = track,
                        palette = palette,
                        coverBitmap = coverBitmap,
                        bigCoverUrl = bigCoverUrl,
                        cornerRadius = (14f * scale).dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                    )
                    Spacer(modifier = Modifier.height((14f * scale).dp))
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = (16f * scale).sp,
                        fontFamily = if (isTitlePersian) StoryVazirmatnFontFamily else StoryIosSansFontFamily,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height((3f * scale).dp))
                    Text(
                        text = track.artist,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = (12.5f * scale).sp,
                        fontFamily = if (isArtistPersian) StoryVazirmatnFontFamily else StoryIosSansFontFamily,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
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
    cornerRadius: Dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(palette.primary.copy(alpha = 0.32f)),
        contentAlignment = Alignment.Center
    ) {
        when {
            coverBitmap != null -> {
                Image(
                    bitmap = coverBitmap.asImageBitmap(),
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            bigCoverUrl.isNotBlank() -> {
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
            }
            else -> {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun StudioGlassOrbButton(
    onClick: () -> Unit,
    contentDescription: String,
    testTag: String,
    size: Dp = 42.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(size)
            .iosTouchFlex(pressedScale = 0.92f)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.42f),
                        Color.White.copy(alpha = 0.12f)
                    )
                ),
                shape = CircleShape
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
