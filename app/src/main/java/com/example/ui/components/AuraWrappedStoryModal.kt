package com.example.ui.components

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.TextPaint
import android.text.TextUtils
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import com.example.audio.AmbientPalette
import com.example.data.model.AppLanguage
import com.example.data.model.ListeningTimeSlot
import com.example.data.model.TopStatItem
import com.example.data.model.WrappedStats
import com.example.data.model.WrappedTimeframe
import com.example.ui.theme.GlassThickness
import com.example.ui.theme.LiquidMotion
import com.example.ui.theme.iosTouchFlex
import com.example.ui.theme.liquidGlass
import com.example.ui.theme.rememberGyroscopeTilt
import com.example.util.WrappedEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class SoundStatusType(
    val titleEn: String,
    val titleFa: String
) {
    MARRIED("Married", "وفادار مطلق"),
    NIGHT_OWL("Night Owl", "شب‌زنده‌دار"),
    EXPLORER("Explorer", "کاشف صدا"),
    ON_REPEAT("On Repeat", "روی تکرار")
}

private data class ComputedSoundStatus(
    val type: SoundStatusType,
    val captionEn: String,
    val captionFa: String,
    val topArtistName: String,
    val topSharePercent: Int
)

private fun computeSoundStatus(stats: WrappedStats): ComputedSoundStatus {
    val topArtist = stats.topArtists.firstOrNull()
    val topSong = stats.topSongs.firstOrNull()
    val totalPlays = stats.totalTracksPlayed.coerceAtLeast(1)
    val topArtistShare = if (topArtist != null) {
        ((topArtist.count.toFloat() / totalPlays.toFloat()) * 100f).roundToInt().coerceIn(8, 98)
    } else 42
    val artistName = topArtist?.name ?: topSong?.artist ?: "Aura"
    val mins = stats.totalListeningMinutes.coerceAtLeast(1L)

    val type = when {
        topArtistShare >= 32 || stats.completionRate >= 0.78f -> SoundStatusType.MARRIED
        stats.favoriteTimeSlot == ListeningTimeSlot.NIGHT -> SoundStatusType.NIGHT_OWL
        stats.uniqueArtistsCount >= 6 -> SoundStatusType.EXPLORER
        else -> SoundStatusType.ON_REPEAT
    }

    val captionEn = when (type) {
        SoundStatusType.MARRIED ->
            "You spent $mins minutes devoted to $artistName ($topArtistShare% of your plays). True sonic loyalty."
        SoundStatusType.NIGHT_OWL ->
            "After midnight is your stage — $mins minutes of late-night sessions led by $artistName."
        SoundStatusType.EXPLORER ->
            "You journeyed across ${stats.uniqueArtistsCount.coerceAtLeast(stats.topArtists.size)} artists in $mins minutes without slowing down."
        SoundStatusType.ON_REPEAT ->
            "When a track hits right, you keep it spinning — \"${topSong?.title ?: artistName}\" led your rotation."
    }

    val captionFa = when (type) {
        SoundStatusType.MARRIED ->
            "شما $mins دقیقه را با وفاداری کامل پای آثار $artistName گذراندید ($topArtistShare٪ از کل پخش‌ها)."
        SoundStatusType.NIGHT_OWL ->
            "نیمه‌شب اوج دنیای موسیقی شماست — $mins دقیقه شنیداری شبانه با پیشتازی $artistName."
        SoundStatusType.EXPLORER ->
            "در $mins دقیقه سراغ ${stats.uniqueArtistsCount.coerceAtLeast(stats.topArtists.size)} خواننده متفاوت رفتید و مرزها را کشف کردید."
        SoundStatusType.ON_REPEAT ->
            "وقتی آهنگی به دل بنشیند رهایش نمی‌کنید — «${topSong?.title ?: artistName}» صدرنشین تکرارهای شماست."
    }

    return ComputedSoundStatus(
        type = type,
        captionEn = captionEn,
        captionFa = captionFa,
        topArtistName = artistName,
        topSharePercent = topArtistShare
    )
}

/**
 * Full-Screen Interactive Aura Wrapped 2026 Story Experience (Wrapped Images 2, 3, 4):
 * - Slide 0: "My Sound Status" (Metallic Chrome-Glass Centerpiece + Zero-Gravity Levitation)
 * - Slide 1: "My Top Artist" (3D Holographic Foil Pass with Gyro + Drag Tilt ±12°)
 * - Slide 2: "My Top Artists" (Interactive 5-Card Fanned Deck with Tap-to-Inspect & Audio Preview)
 */
@Composable
fun AuraWrappedStoryModal(
    stats: WrappedStats,
    palette: AmbientPalette,
    isFa: Boolean,
    onPlayTrack: (String) -> Unit,
    onPauseAudio: () -> Unit,
    onDismiss: () -> Unit
) {
    // Hard security gate: NEVER render Wrapped Story when locked or non-Friday for Weekly Wrapped
    val isHardLocked = stats.period.isLocked ||
        (stats.period.timeframe == WrappedTimeframe.WEEKLY && !WrappedEngine.isWeeklyWrappedUnlocked())
    if (isHardLocked) {
        LaunchedEffect(Unit) {
            onDismiss()
        }
        return
    }

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val totalSlides = 3
    var currentSlide by remember { mutableIntStateOf(0) }
    var isHoldingPause by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var inspectedArtistIndex by remember { mutableStateOf<Int?>(null) }

    val slideProgress = remember { Animatable(0f) }
    val dismissOffsetY = remember { Animatable(0f) }
    val soundStatus = remember(stats) { computeSoundStatus(stats) }

    // Auto-start #1 track preview when entering story if not muted
    LaunchedEffect(Unit) {
        val leadTrackId = stats.topSongs.firstOrNull()?.trackId
        if (!isMuted && leadTrackId != null) {
            onPlayTrack(leadTrackId)
        }
    }

    // Story timer loop (8 seconds per slide, paused while holding or inspecting a card)
    LaunchedEffect(currentSlide, isHoldingPause, inspectedArtistIndex) {
        if (!isHoldingPause && inspectedArtistIndex == null) {
            val remaining = (1f - slideProgress.value).coerceIn(0.01f, 1f)
            val durationMs = (8000f * remaining).toInt().coerceAtLeast(200)
            slideProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
            )
            if (slideProgress.value >= 0.995f) {
                if (currentSlide < totalSlides - 1) {
                    slideProgress.snapTo(0f)
                    currentSlide++
                } else {
                    onDismiss()
                }
            }
        }
    }

    fun goNextSlide() {
        inspectedArtistIndex = null
        scope.launch {
            slideProgress.snapTo(0f)
            if (currentSlide < totalSlides - 1) {
                currentSlide++
            } else {
                onDismiss()
            }
        }
    }

    fun goPrevSlide() {
        inspectedArtistIndex = null
        scope.launch {
            slideProgress.snapTo(0f)
            if (currentSlide > 0) {
                currentSlide--
            }
        }
    }

    fun exportAndShareSlide(slideIdx: Int, saveToGallery: Boolean = false) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                WrappedSlideBitmapExporter.renderSlidePng(
                    context = context,
                    slideIndex = slideIdx,
                    stats = stats,
                    status = soundStatus,
                    isFa = isFa,
                    saveToGallery = saveToGallery
                )
            }
            if (saveToGallery) {
                Toast.makeText(
                    context,
                    if (result != null) {
                        if (isFa) "کارت در گالری ذخیره شد" else "Pass saved to Gallery"
                    } else {
                        if (isFa) "ذخیره تصویر ناموفق بود" else "Could not save pass"
                    },
                    Toast.LENGTH_SHORT
                ).show()
            } else if (result != null) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, result)
                    putExtra(
                        Intent.EXTRA_TEXT,
                        if (isFa) "Aura Wrapped 2026 • ${stats.totalListeningMinutes} دقیقه موسیقی"
                        else "Aura Wrapped 2026 • ${stats.totalListeningMinutes} minutes listened"
                    )
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(
                        shareIntent,
                        if (isFa) "اشتراک‌گذاری Aura Wrapped" else "Share Aura Wrapped"
                    )
                )
            }
        }
    }

    val hudAlpha by animateFloatAsState(
        targetValue = if (isHoldingPause) 0.20f else 1f,
        animationSpec = tween(200),
        label = "storyHudAlpha"
    )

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

        val dismissScale = (1f - (dismissOffsetY.value / 1400f).coerceIn(0f, 0.14f))

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .offset { IntOffset(0, dismissOffsetY.value.roundToInt()) }
                .scale(dismissScale)
                .pointerInput(currentSlide, inspectedArtistIndex) {
                    detectVerticalDragGestures(
                        onVerticalDrag = { _, dragAmount ->
                            if (inspectedArtistIndex == null && (dragAmount > 0 || dismissOffsetY.value > 0f)) {
                                scope.launch {
                                    dismissOffsetY.snapTo((dismissOffsetY.value + dragAmount).coerceAtLeast(0f))
                                }
                            }
                        },
                        onDragEnd = {
                            scope.launch {
                                if (dismissOffsetY.value > 180f) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onDismiss()
                                } else {
                                    dismissOffsetY.animateTo(0f, animationSpec = LiquidMotion.iosSheet())
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                dismissOffsetY.animateTo(0f, animationSpec = LiquidMotion.iosSheet())
                            }
                        }
                    )
                }
                .pointerInput(currentSlide, inspectedArtistIndex) {
                    detectTapGestures(
                        onPress = {
                            isHoldingPause = true
                            tryAwaitRelease()
                            isHoldingPause = false
                        },
                        onTap = { offset ->
                            if (inspectedArtistIndex != null) {
                                inspectedArtistIndex = null
                            } else {
                                val width = size.width.toFloat().coerceAtLeast(1f)
                                if (offset.x < width * 0.35f) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    goPrevSlide()
                                } else {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    goNextSlide()
                                }
                            }
                        }
                    )
                }
                .testTag("aura_wrapped_story_modal")
        ) {
            // Subtle Pure OLED Ambient Aurora Backdrop per Slide (edge-to-edge behind system bars)
            val auraColors = when (currentSlide) {
                0 -> listOf(Color(0x36A78BFA), Color(0x20F472B6), Color.Black)
                1 -> listOf(Color(0x3660A5FA), Color(0x24C084FC), Color.Black)
                else -> listOf(Color(0x3234D399), Color(0x20818CF8), Color.Black)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = auraColors,
                            center = Offset(520f, 380f),
                            radius = 1200f
                        )
                    )
            )

            // Foreground 3-Zone Edge-to-Edge Container (strictly inset by status + navigation bars)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
            ) {
                // Zone 1: Top Segmented Liquid Glass Progress Bars + Floating Mute & Close Orbs
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .alpha(hudAlpha),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (i in 0 until totalSlides) {
                            val barFill = when {
                                i < currentSlide -> 1f
                                i == currentSlide -> slideProgress.value
                                else -> 0f
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.2.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.22f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(barFill)
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.White)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            AppleAuraEmblemIcon(tint = Color.White, size = 18.dp)
                            Text(
                                text = "AURA WRAPPED • 2026",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.1.sp
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .liquidGlass(
                                        shape = CircleShape,
                                        thickness = GlassThickness.THIN,
                                        tintColor = Color(0xFF14151B),
                                        tintAlpha = 0.42f,
                                        borderWidth = 0.85.dp,
                                        accentColor = Color.White.copy(alpha = 0.30f)
                                    )
                                    .iosTouchFlex(pressedScale = 0.88f)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        isMuted = !isMuted
                                        if (isMuted) {
                                            onPauseAudio()
                                        } else {
                                            stats.topSongs.firstOrNull()?.trackId?.let { onPlayTrack(it) }
                                        }
                                    }
                                    .testTag("story_mute_orb"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Toggle Audio",
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .liquidGlass(
                                        shape = CircleShape,
                                        thickness = GlassThickness.THIN,
                                        tintColor = Color(0xFF14151B),
                                        tintAlpha = 0.42f,
                                        borderWidth = 0.85.dp,
                                        accentColor = Color.White.copy(alpha = 0.30f)
                                    )
                                    .iosTouchFlex(pressedScale = 0.88f)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onDismiss()
                                    }
                                    .testTag("story_close_orb"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close Story",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Zone 2 + 3: Main Slide Stage (weight(1f) guarantees bottom Share/Save buttons never clip)
                AnimatedContent(
                    targetState = currentSlide,
                    transitionSpec = {
                        (fadeIn(tween(340)) + scaleIn(initialScale = 0.96f, animationSpec = LiquidMotion.iosSheet()))
                            .togetherWith(fadeOut(tween(220)) + scaleOut(targetScale = 1.03f, animationSpec = tween(220)))
                    },
                    label = "wrappedStorySlideTransition",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) { slideIdx ->
                    when (slideIdx) {
                        0 -> SoundStatusStorySlide(
                            status = soundStatus,
                            isFa = isFa,
                            onShareCard = { exportAndShareSlide(0, saveToGallery = false) }
                        )
                        1 -> TopArtistHolographicPassSlide(
                            stats = stats,
                            status = soundStatus,
                            isFa = isFa,
                            onSavePass = { exportAndShareSlide(1, saveToGallery = true) },
                            onSharePass = { exportAndShareSlide(1, saveToGallery = false) }
                        )
                        else -> TopArtistsFannedDeckSlide(
                            stats = stats,
                            isFa = isFa,
                            inspectedIndex = inspectedArtistIndex,
                            onToggleInspect = { idx ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (inspectedArtistIndex == idx) {
                                    inspectedArtistIndex = null
                                } else {
                                    inspectedArtistIndex = idx
                                    val artistName = stats.topArtists.getOrNull(idx)?.name
                                    val previewTrack = stats.topSongs.firstOrNull {
                                        artistName != null && it.artist.contains(artistName, ignoreCase = true)
                                    } ?: stats.topSongs.getOrNull(idx) ?: stats.topSongs.firstOrNull()
                                    if (!isMuted && previewTrack != null) {
                                        onPlayTrack(previewTrack.trackId)
                                    }
                                }
                            },
                            onShareStory = { exportAndShareSlide(2, saveToGallery = false) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * SLIDE 1 — "My Sound Status" (Exact Wrapped Image 2):
 * Metallic Chrome-Glass Centerpiece with continuous Zero-Gravity Levitation + Tilt Parallax
 * + Specular Liquid Glass Caption Card + Share Card Export.
 */
@Composable
private fun SoundStatusStorySlide(
    status: ComputedSoundStatus,
    isFa: Boolean,
    onShareCard: () -> Unit
) {
    val (gyroRoll, gyroPitch) = rememberGyroscopeTilt()
    val infinite = rememberInfiniteTransition(label = "zeroGravFloat")
    val floatPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "floatSine"
    )
    val bobY = sin(floatPhase) * 11f
    val swayRot = cos(floatPhase) * 3.5f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
            .padding(top = 6.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.wrapContentHeight(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isFa) "وضعیت صوتی من" else "My Sound Status",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isFa) status.type.titleFa else status.type.titleEn,
                style = MaterialTheme.typography.displaySmall.copy(
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 36.sp,
                    letterSpacing = (-0.8).sp
                ),
                textAlign = TextAlign.Center
            )
        }

        // Floating Metallic Chrome-Glass Centerpiece — scales fluidly inside weight(1f)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f, matchHeightConstraintsFirst = true)
                    .sizeIn(maxWidth = 230.dp, maxHeight = 230.dp)
                    .graphicsLayer {
                        translationY = bobY + gyroPitch * 12f
                        translationX = gyroRoll * 14f
                        rotationZ = swayRot + gyroRoll * 5f
                    },
                contentAlignment = Alignment.Center
            ) {
                MetallicChromeStatusArtwork(
                    type = status.type,
                    shimmerOffset = sin(floatPhase),
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Bottom Specular Liquid Glass Caption Card + Share Footer
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(
                        shape = RoundedCornerShape(26.dp),
                        thickness = GlassThickness.REGULAR,
                        tintColor = Color(0xFF15161D),
                        tintAlpha = 0.34f,
                        borderWidth = 1.dp,
                        accentColor = Color.White.copy(alpha = 0.38f)
                    )
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Text(
                    text = if (isFa) status.captionFa else status.captionEn,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = Color.White.copy(alpha = 0.94f),
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Medium,
                        textDirection = TextDirection.Content
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            StoryActionPillButton(
                icon = Icons.Default.IosShare,
                label = if (isFa) "اشتراک‌گذاری کارت" else "Share Card",
                onClick = onShareCard,
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .testTag("story_slide1_share_btn")
            )
        }
    }
}

@Composable
private fun MetallicChromeStatusArtwork(
    type: SoundStatusType,
    shimmerOffset: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f

        // Soft holographic ambient halo behind chrome sculpture
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x55C4B5FD),
                    Color(0x30F9A8D4),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = w * 0.56f
            ),
            radius = w * 0.56f,
            center = Offset(cx, cy)
        )

        val chromeBrush = Brush.linearGradient(
            colors = listOf(
                Color(0xFFFFFFFF),
                Color(0xFFD8DDF0),
                Color(0xFF7B8199),
                Color(0xFFF6E7FF),
                Color(0xFF3E4252),
                Color(0xFFFFFFFF)
            ),
            start = Offset(w * (0.1f + shimmerOffset * 0.12f), 0f),
            end = Offset(w * (0.9f + shimmerOffset * 0.12f), h)
        )

        when (type) {
            SoundStatusType.MARRIED -> {
                // Twin Metallic Chrome Cherries (Wrapped Image 2 Hero Centerpiece)
                val stemPath = Path().apply {
                    moveTo(cx - w * 0.19f, cy + h * 0.06f)
                    cubicTo(cx - w * 0.14f, cy - h * 0.24f, cx - w * 0.02f, cy - h * 0.34f, cx + w * 0.04f, cy - h * 0.36f)
                    cubicTo(cx + w * 0.06f, cy - h * 0.22f, cx + w * 0.16f, cy - h * 0.10f, cx + w * 0.18f, cy + h * 0.10f)
                }
                drawPath(
                    path = stemPath,
                    brush = chromeBrush,
                    style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                )
                // Glossy chrome leaf
                val leafPath = Path().apply {
                    moveTo(cx + w * 0.03f, cy - h * 0.34f)
                    quadraticTo(cx + w * 0.24f, cy - h * 0.42f, cx + w * 0.26f, cy - h * 0.22f)
                    quadraticTo(cx + w * 0.12f, cy - h * 0.20f, cx + w * 0.03f, cy - h * 0.34f)
                    close()
                }
                drawPath(leafPath, brush = chromeBrush)

                // Left & Right Chrome Spheres
                val leftCenter = Offset(cx - w * 0.19f, cy + h * 0.18f)
                val rightCenter = Offset(cx + w * 0.18f, cy + h * 0.22f)
                val sphereR = w * 0.195f

                listOf(leftCenter, rightCenter).forEach { center ->
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White,
                                Color(0xFFE3E7F7),
                                Color(0xFF7B829D),
                                Color(0xFF282B36),
                                Color(0xFFBFC8E8)
                            ),
                            center = Offset(center.x - sphereR * 0.34f, center.y - sphereR * 0.34f),
                            radius = sphereR * 1.35f
                        ),
                        radius = sphereR,
                        center = center
                    )
                    drawCircle(
                        brush = Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.92f), Color.White.copy(alpha = 0.22f))
                        ),
                        radius = sphereR,
                        center = center,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                    // Specular mirror glint
                    drawCircle(
                        color = Color.White.copy(alpha = 0.92f),
                        radius = sphereR * 0.22f,
                        center = Offset(center.x - sphereR * 0.34f, center.y - sphereR * 0.34f)
                    )
                }
            }

            SoundStatusType.NIGHT_OWL -> {
                // Luminous Chrome Crescent Moon + Orbital Spark
                val moonR = w * 0.30f
                drawCircle(
                    brush = chromeBrush,
                    radius = moonR,
                    center = Offset(cx - w * 0.04f, cy)
                )
                drawCircle(
                    color = Color(0xFF0A0A10),
                    radius = moonR * 0.80f,
                    center = Offset(cx + w * 0.11f, cy - h * 0.06f)
                )
                drawCircle(
                    brush = chromeBrush,
                    radius = w * 0.055f,
                    center = Offset(cx + w * 0.24f, cy - h * 0.20f)
                )
            }

            SoundStatusType.EXPLORER -> {
                // Holographic Chrome Prism Compass
                val diamond = Path().apply {
                    moveTo(cx, cy - h * 0.36f)
                    lineTo(cx + w * 0.24f, cy)
                    lineTo(cx, cy + h * 0.36f)
                    lineTo(cx - w * 0.24f, cy)
                    close()
                }
                drawPath(diamond, brush = chromeBrush)
                drawPath(diamond, color = Color.White.copy(alpha = 0.85f), style = Stroke(2.dp.toPx()))
                drawCircle(
                    brush = chromeBrush,
                    radius = w * 0.36f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }

            SoundStatusType.ON_REPEAT -> {
                // Liquid Chrome Infinity Loops
                val loopR = w * 0.18f
                drawCircle(
                    brush = chromeBrush,
                    radius = loopR,
                    center = Offset(cx - loopR * 0.85f, cy),
                    style = Stroke(width = 14.dp.toPx())
                )
                drawCircle(
                    brush = chromeBrush,
                    radius = loopR,
                    center = Offset(cx + loopR * 0.85f, cy),
                    style = Stroke(width = 14.dp.toPx())
                )
            }
        }
    }
}

/**
 * SLIDE 2 — 3D Holographic "My Top Artist" Pass (Exact Wrapped Image 3):
 * Asymmetric top-left arch + right iridescent Aura foil strip + circular monochrome portrait
 * + real-time 3D tilt (±12° via pointer drag + accelerometer) + shifting rainbow holographic sheen.
 */
@Composable
private fun TopArtistHolographicPassSlide(
    stats: WrappedStats,
    status: ComputedSoundStatus,
    isFa: Boolean,
    onSavePass: () -> Unit,
    onSharePass: () -> Unit
) {
    val density = LocalDensity.current.density
    val (gyroRoll, gyroPitch) = rememberGyroscopeTilt()
    var dragTiltX by remember { mutableFloatStateOf(0f) }
    var dragTiltY by remember { mutableFloatStateOf(0f) }

    val targetRotY = ((gyroRoll * 9f) + dragTiltY).coerceIn(-12f, 12f)
    val targetRotX = ((-gyroPitch * 9f) + dragTiltX).coerceIn(-12f, 12f)

    val animRotY by animateFloatAsState(
        targetValue = targetRotY,
        animationSpec = LiquidMotion.iosPill(),
        label = "passRotY"
    )
    val animRotX by animateFloatAsState(
        targetValue = targetRotX,
        animationSpec = LiquidMotion.iosPill(),
        label = "passRotX"
    )

    val topArtist = stats.topArtists.firstOrNull()
    val artistName = topArtist?.name ?: status.topArtistName
    val artistArtwork = topArtist?.artworkUri
        ?: stats.topSongs.firstOrNull { it.artist.equals(artistName, ignoreCase = true) }?.artworkUri
        ?: stats.topSongs.firstOrNull()?.artworkUri
    val topFanPct = (100 - status.topSharePercent).coerceIn(1, 15)
    val artistDuration = topArtist?.formattedDuration ?: "${stats.totalListeningMinutes}m"

    val passShape = RoundedCornerShape(
        topStart = 112.dp,
        topEnd = 24.dp,
        bottomStart = 24.dp,
        bottomEnd = 24.dp
    )

    val monoColorFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp)
            .padding(top = 6.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.wrapContentHeight(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isFa) "برترین خواننده من" else "My Top Artist",
                style = MaterialTheme.typography.headlineMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 28.sp,
                    letterSpacing = (-0.5).sp
                )
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = if (isFa) "برای درخشش هولوگرافیک کارت را تکان دهید" else "Tilt or drag pass to refract holographic foil",
                color = Color.White.copy(alpha = 0.56f),
                fontSize = 12.sp
            )
        }

        // 3D Interactive Holographic Collectible Pass — fluid weight(1f) guarantees buttons never clip
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .heightIn(max = 410.dp)
                    .fillMaxWidth()
                .graphicsLayer {
                    rotationX = animRotX
                    rotationY = animRotY
                    cameraDistance = 14f * density
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = {
                            dragTiltX = 0f
                            dragTiltY = 0f
                        },
                        onDragCancel = {
                            dragTiltX = 0f
                            dragTiltY = 0f
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragTiltY = (dragTiltY + dragAmount.x * 0.08f).coerceIn(-12f, 12f)
                            dragTiltX = (dragTiltX - dragAmount.y * 0.08f).coerceIn(-12f, 12f)
                        }
                    )
                }
                .clip(passShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF1A1B24),
                            Color(0xFF101117),
                            Color(0xFF191822)
                        )
                    )
                )
                .border(
                    width = 1.25.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.65f),
                            Color(0xFFC4B5FD).copy(alpha = 0.45f),
                            Color(0xFF67E8F9).copy(alpha = 0.40f),
                            Color.White.copy(alpha = 0.25f)
                        )
                    ),
                    shape = passShape
                )
                .testTag("story_holographic_pass")
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                // Main Pass Face (Left 78%)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(start = 22.dp, end = 16.dp, top = 30.dp, bottom = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Circular High-Contrast Monochrome Artist Portrait
                    Box(
                        modifier = Modifier
                            .size(164.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF22242E))
                            .border(
                                width = 2.dp,
                                brush = Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.85f),
                                        Color(0xFFA78BFA).copy(alpha = 0.55f),
                                        Color(0xFF67E8F9).copy(alpha = 0.55f)
                                    )
                                ),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!artistArtwork.isNullOrBlank()) {
                            AsyncImage(
                                model = artistArtwork,
                                contentDescription = artistName,
                                contentScale = ContentScale.Crop,
                                colorFilter = monoColorFilter,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            AppleAuraEmblemIcon(tint = Color.White.copy(alpha = 0.85f), size = 56.dp)
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = artistName,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 23.sp,
                                textDirection = TextDirection.Content
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Color.White.copy(alpha = 0.16f))
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (isFa) "طرفدار برتر" else "TOP FAN",
                                    color = Color.White.copy(alpha = 0.52f),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.9.sp
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "Top $topFanPct%",
                                    color = Color(0xFF5EEAD4),
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(34.dp)
                                    .background(Color.White.copy(alpha = 0.14f))
                            )

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (isFa) "مجموع زمان" else "TOTAL TIME",
                                    color = Color.White.copy(alpha = 0.52f),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.9.sp
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = artistDuration,
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }

                // Right Vertical Iridescent Holographic Foil Strip (Aura Emblem — Zero 3P Logos)
                Box(
                    modifier = Modifier
                        .width(62.dp)
                        .fillMaxHeight()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFFC4B5FD),
                                    Color(0xFF67E8F9),
                                    Color(0xFFF9A8D4),
                                    Color(0xFFFDE68A),
                                    Color(0xFF818CF8)
                                )
                            )
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        AppleAuraEmblemIcon(
                            tint = Color(0xFF0E0F14),
                            size = 24.dp
                        )

                        Text(
                            text = "2026 WRAPPED",
                            color = Color(0xFF0E0F14),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.4.sp,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.rotate(-90f)
                        )

                        Text(
                            text = "#001",
                            color = Color(0xFF0E0F14).copy(alpha = 0.80f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // Dynamic Tilt-Shifting Rainbow Foil Shimmer Overlay
            Canvas(modifier = Modifier.matchParentSize()) {
                val shiftX = (animRotY / 12f) * size.width * 0.45f
                val shiftY = (animRotX / 12f) * size.height * 0.35f
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0x22FFFFFF),
                            Color(0x28C4B5FD),
                            Color(0x2867E8F9),
                            Color(0x24F9A8D4),
                            Color.Transparent
                        ),
                        start = Offset(-size.width * 0.25f + shiftX, shiftY),
                        end = Offset(size.width * 1.15f + shiftX, size.height + shiftY)
                    )
                )
            }
        }
        }

        // Footer Action Pills: Save Pass & Share (100% visible above nav bar)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StoryActionPillButton(
                icon = Icons.Default.Download,
                label = if (isFa) "ذخیره کارت" else "Save Pass",
                onClick = onSavePass,
                modifier = Modifier
                    .weight(1f)
                    .testTag("story_slide2_save_btn")
            )
            StoryActionPillButton(
                icon = Icons.Default.IosShare,
                label = if (isFa) "اشتراک‌گذاری" else "Share",
                onClick = onSharePass,
                modifier = Modifier
                    .weight(1f)
                    .testTag("story_slide2_share_btn")
            )
        }
    }
}

/**
 * SLIDE 3 — Fanned 5-Card "My Top Artists" Deck (Exact Wrapped Image 4):
 * 5 tilted smoked-glass collectible cards with staggered spring deal-in + Interactive Tap-to-Inspect
 * + bottom frosted 1–5 ranking list + Share Story PNG export.
 */
@Composable
private fun TopArtistsFannedDeckSlide(
    stats: WrappedStats,
    isFa: Boolean,
    inspectedIndex: Int?,
    onToggleInspect: (Int) -> Unit,
    onShareStory: () -> Unit
) {
    val topFive = remember(stats) {
        val raw = stats.topArtists.take(5)
        if (raw.isNotEmpty()) raw
        else listOf(TopStatItem(name = "Aura", count = 1, formattedDuration = "1m"))
    }
    val totalPlays = stats.totalTracksPlayed.coerceAtLeast(1)

    var dealt by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(60)
        dealt = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp)
            .padding(top = 6.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.wrapContentHeight(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isFa) "۵ خواننده برتر من" else "My Top Artists",
                style = MaterialTheme.typography.headlineMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 26.sp,
                    letterSpacing = (-0.5).sp
                )
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (inspectedIndex != null) {
                    if (isFa) "در حال پیش‌نمایش صدا • برای بازگشت ضربه بزنید" else "Previewing top track • Tap to return to deck"
                } else {
                    if (isFa) "روی هر کارت ضربه بزنید تا بزرگنمایی و پخش شود" else "Tap any collectible card to inspect & preview"
                },
                color = Color.White.copy(alpha = 0.56f),
                fontSize = 11.5.sp
            )
        }

        // Fanned 5-Card 2-Row Collectible Deck — fluid weight(1f) so ranking + Share button never clip
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            val baseAngles = listOf(-7f, 7f, -10f, 0f, 10f)
            val baseOffsets = listOf(
                Pair(-66.dp, -62.dp),
                Pair(66.dp, -62.dp),
                Pair(-104.dp, 68.dp),
                Pair(0.dp, 74.dp),
                Pair(104.dp, 68.dp)
            )

            topFive.forEachIndexed { idx, artist ->
                val isInspected = inspectedIndex == idx
                val isAnyInspected = inspectedIndex != null
                val dealScale by animateFloatAsState(
                    targetValue = when {
                        isInspected -> 1.26f
                        dealt -> 1f
                        else -> 0.55f
                    },
                    animationSpec = LiquidMotion.iosPill(),
                    label = "deckCardScale_$idx"
                )
                val targetAngle = if (isInspected) 0f else baseAngles.getOrElse(idx) { 0f }
                val animAngle by animateFloatAsState(
                    targetValue = targetAngle,
                    animationSpec = LiquidMotion.iosPill(),
                    label = "deckCardAngle_$idx"
                )
                val targetX = if (isInspected) 0f else baseOffsets.getOrElse(idx) { 0.dp to 0.dp }.first.value
                val targetY = if (isInspected) 0f else baseOffsets.getOrElse(idx) { 0.dp to 0.dp }.second.value
                val animX by animateFloatAsState(
                    targetValue = if (dealt) targetX else 0f,
                    animationSpec = LiquidMotion.iosSheet(),
                    label = "deckCardX_$idx"
                )
                val animY by animateFloatAsState(
                    targetValue = if (dealt) targetY else 140f,
                    animationSpec = LiquidMotion.iosSheet(),
                    label = "deckCardY_$idx"
                )
                val cardAlpha by animateFloatAsState(
                    targetValue = when {
                        !dealt -> 0f
                        isInspected -> 1f
                        isAnyInspected -> 0.22f
                        else -> 1f
                    },
                    animationSpec = tween(260),
                    label = "deckCardAlpha_$idx"
                )

                val sharePct = ((artist.count.toFloat() / totalPlays.toFloat()) * 100f)
                    .roundToInt().coerceIn(5, 99)

                MiniCollectibleArtistCard(
                    rank = idx + 1,
                    artist = artist,
                    sharePct = sharePct,
                    isHighlighted = isInspected,
                    onClick = { onToggleInspect(idx) },
                    modifier = Modifier
                        .zIndex(if (isInspected) 30f else (5 - idx).toFloat())
                        .offset(x = animX.dp, y = animY.dp)
                        .scale(dealScale)
                        .rotate(animAngle)
                        .alpha(cardAlpha)
                        .testTag("story_deck_card_${idx + 1}")
                )
            }
        }

        // Bottom Frosted Liquid Glass 1–5 Ranking Panel
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(
                    shape = RoundedCornerShape(22.dp),
                    thickness = GlassThickness.REGULAR,
                    tintColor = Color(0xFF13141B),
                    tintAlpha = 0.36f,
                    borderWidth = 0.9.dp,
                    accentColor = Color.White.copy(alpha = 0.28f)
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                topFive.forEachIndexed { idx, artist ->
                    val active = inspectedIndex == idx
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                            .clickable { onToggleInspect(idx) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${idx + 1}",
                            color = if (idx == 0) Color(0xFF5EEAD4) else Color.White.copy(alpha = 0.62f),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            modifier = Modifier.width(16.dp)
                        )
                        Text(
                            text = artist.name,
                            color = Color.White,
                            fontWeight = if (idx == 0 || active) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${artist.count}x • ${artist.formattedDuration}",
                            color = Color.White.copy(alpha = 0.60f),
                            fontSize = 11.5.sp
                        )
                    }
                }
            }
        }

        // Footer Share Story Button
        StoryActionPillButton(
            icon = Icons.Default.IosShare,
            label = if (isFa) "اشتراک‌گذاری استوری" else "Share Story",
            onClick = onShareStory,
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .testTag("story_slide3_share_btn")
        )
    }
}

@Composable
private fun MiniCollectibleArtistCard(
    rank: Int,
    artist: TopStatItem,
    sharePct: Int,
    isHighlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 14.dp, bottomStart = 14.dp, bottomEnd = 14.dp)
    Box(
        modifier = modifier
            .width(114.dp)
            .height(142.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF1E202B),
                        Color(0xFF101118)
                    )
                )
            )
            .border(
                width = if (isHighlighted) 1.5.dp else 0.9.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = if (isHighlighted) 0.90f else 0.42f),
                        Color(0xFF67E8F9).copy(alpha = 0.35f),
                        Color.White.copy(alpha = 0.16f)
                    )
                ),
                shape = shape
            )
            .clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "#$rank",
                    color = if (rank == 1) Color(0xFF5EEAD4) else Color.White.copy(alpha = 0.70f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.Start)
                )

                TrackArtworkThumbnail(
                    artworkUri = artist.artworkUri,
                    accentColor = Color(0xFF5EEAD4),
                    size = 54.dp,
                    shape = CircleShape,
                    title = artist.name
                )

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = artist.name,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "$sharePct% • ${artist.formattedDuration}",
                        color = Color.White.copy(alpha = 0.58f),
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Miniature Holographic Edge Foil Strip
            Box(
                modifier = Modifier
                    .width(16.dp)
                    .fillMaxHeight()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFFC4B5FD),
                                Color(0xFF67E8F9),
                                Color(0xFFF9A8D4),
                                Color(0xFFFDE68A)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "2026",
                    color = Color(0xFF0E0F14),
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.rotate(-90f)
                )
            }
        }
    }
}

@Composable
private fun StoryActionPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .liquidGlass(
                shape = RoundedCornerShape(24.dp),
                thickness = GlassThickness.THIN,
                tintColor = Color.White,
                tintAlpha = 0.14f,
                borderWidth = 1.dp,
                accentColor = Color.White.copy(alpha = 0.45f)
            )
            .iosTouchFlex(pressedScale = 0.95f, glowColor = Color.White, glowAlpha = 0.30f)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
    }
}

/**
 * High-Resolution 9:16 (1080x1920) PNG Slide Exporter for Share Card / Save Pass / Share Story.
 */
private object WrappedSlideBitmapExporter {

    fun renderSlidePng(
        context: Context,
        slideIndex: Int,
        stats: WrappedStats,
        status: ComputedSoundStatus,
        isFa: Boolean,
        saveToGallery: Boolean
    ): Uri? {
        return try {
            val w = 1080
            val h = 1920
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = AndroidCanvas(bmp)

            // Deep OLED Background
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    intArrayOf(
                        android.graphics.Color.rgb(16, 17, 24),
                        android.graphics.Color.rgb(7, 8, 12),
                        android.graphics.Color.BLACK
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

            // Ambient Aurora Glow
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w * 0.5f, h * 0.30f, 760f,
                    intArrayOf(
                        android.graphics.Color.argb(95, 167, 139, 250),
                        android.graphics.Color.argb(55, 103, 232, 249),
                        android.graphics.Color.TRANSPARENT
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(w * 0.5f, h * 0.30f, 760f, glowPaint)

            // Top Brand Pill
            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(210, 255, 255, 255)
                textSize = 30f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                letterSpacing = 0.14f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("AURA WRAPPED • 2026", w * 0.5f, 150f, brandPaint)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = 86f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(220, 230, 234, 245)
                textSize = 38f
                textAlign = Paint.Align.CENTER
            }

            when (slideIndex) {
                0 -> {
                    canvas.drawText(
                        if (isFa) "وضعیت صوتی من" else "My Sound Status",
                        w * 0.5f, 290f, subPaint
                    )
                    canvas.drawText(
                        if (isFa) status.type.titleFa else status.type.titleEn,
                        w * 0.5f, 405f, titlePaint
                    )

                    // Metallic Emblem Medallion
                    val medPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(
                            w * 0.44f, 770f, 260f,
                            intArrayOf(
                                android.graphics.Color.WHITE,
                                android.graphics.Color.rgb(200, 206, 230),
                                android.graphics.Color.rgb(80, 86, 110),
                                android.graphics.Color.rgb(180, 190, 225)
                            ),
                            null,
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawCircle(w * 0.41f, 830f, 125f, medPaint)
                    canvas.drawCircle(w * 0.59f, 860f, 125f, medPaint)

                    // Caption Glass Card
                    val capRect = RectF(96f, 1140f, w - 96f, 1480f)
                    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.argb(180, 24, 26, 36)
                    }
                    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.argb(110, 255, 255, 255)
                        style = Paint.Style.STROKE
                        strokeWidth = 3f
                    }
                    canvas.drawRoundRect(capRect, 52f, 52f, cardPaint)
                    canvas.drawRoundRect(capRect, 52f, 52f, borderPaint)

                    val caption = if (isFa) status.captionFa else status.captionEn
                    val lines = caption.chunked(38).take(4)
                    var cy = 1250f
                    lines.forEach { line ->
                        canvas.drawText(line.trim(), w * 0.5f, cy, subPaint)
                        cy += 58f
                    }
                }

                1 -> {
                    val topArtist = stats.topArtists.firstOrNull()
                    val name = topArtist?.name ?: status.topArtistName
                    canvas.drawText(if (isFa) "برترین خواننده من" else "My Top Artist", w * 0.5f, 290f, titlePaint)

                    val passRect = RectF(96f, 380f, w - 96f, 1520f)
                    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.rgb(22, 23, 32)
                    }
                    canvas.drawRoundRect(passRect, 72f, 72f, cardPaint)

                    // Right Holographic Foil Strip
                    val foilRect = RectF(w - 230f, 380f, w - 96f, 1520f)
                    val foilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            foilRect.left, foilRect.top, foilRect.right, foilRect.bottom,
                            intArrayOf(
                                android.graphics.Color.rgb(196, 181, 253),
                                android.graphics.Color.rgb(103, 232, 249),
                                android.graphics.Color.rgb(249, 168, 212),
                                android.graphics.Color.rgb(253, 230, 138)
                            ),
                            null,
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRoundRect(foilRect, 36f, 36f, foilPaint)

                    // Artist Portrait if cached
                    val artUri = topArtist?.artworkUri ?: stats.topSongs.firstOrNull()?.artworkUri
                    val artBmp = artUri?.takeIf { it.isNotBlank() && !it.startsWith("http", ignoreCase = true) }?.let { uriStr ->
                        try {
                            val parsed = android.net.Uri.parse(uriStr)
                            if (parsed.scheme == "content" || parsed.scheme == "file") {
                                context.contentResolver.openInputStream(parsed)?.use { stream ->
                                    android.graphics.BitmapFactory.decodeStream(stream)
                                }
                            } else {
                                android.graphics.BitmapFactory.decodeFile(uriStr)
                            }
                        } catch (_: Exception) {
                            null
                        }
                    }
                    val cx = 480f
                    val cy = 760f
                    val r = 210f
                    if (artBmp != null) {
                        val clipPath = AndroidPath().apply { addCircle(cx, cy, r, AndroidPath.Direction.CW) }
                        canvas.save()
                        canvas.clipPath(clipPath)
                        canvas.drawBitmap(artBmp, null, RectF(cx - r, cy - r, cx + r, cy + r), Paint(Paint.FILTER_BITMAP_FLAG))
                        canvas.restore()
                    } else {
                        canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.rgb(42, 45, 58)
                        })
                    }

                    val artistNamePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.WHITE
                        textSize = 64f
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        textAlign = Paint.Align.CENTER
                    }
                    val ellipsized = TextUtils.ellipsize(name, artistNamePaint, 640f, TextUtils.TruncateAt.END).toString()
                    canvas.drawText(ellipsized, cx, 1110f, artistNamePaint)

                    val mintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.rgb(94, 234, 212)
                        textSize = 46f
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        textAlign = Paint.Align.CENTER
                    }
                    val topFan = (100 - status.topSharePercent).coerceIn(1, 15)
                    canvas.drawText("TOP $topFan% FAN  •  ${topArtist?.formattedDuration ?: "${stats.totalListeningMinutes}m"}", cx, 1230f, mintPaint)
                }

                else -> {
                    canvas.drawText(if (isFa) "۵ خواننده برتر من" else "My Top Artists", w * 0.5f, 300f, titlePaint)
                    val listRect = RectF(88f, 410f, w - 88f, 1520f)
                    canvas.drawRoundRect(
                        listRect, 54f, 54f,
                        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(190, 22, 24, 33) }
                    )

                    val rankPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.rgb(94, 234, 212)
                        textSize = 54f
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                    val rowNamePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.WHITE
                        textSize = 48f
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                    val rowMetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.argb(180, 210, 214, 228)
                        textSize = 34f
                        textAlign = Paint.Align.RIGHT
                    }

                    var y = 560f
                    stats.topArtists.take(5).forEachIndexed { idx, artist ->
                        canvas.drawText("${idx + 1}", 148f, y, rankPaint)
                        val cleanName = TextUtils.ellipsize(artist.name, rowNamePaint, 520f, TextUtils.TruncateAt.END).toString()
                        canvas.drawText(cleanName, 230f, y, rowNamePaint)
                        canvas.drawText("${artist.count}x • ${artist.formattedDuration}", w - 140f, y, rowMetaPaint)
                        y += 190f
                    }
                }
            }

            // Footer Stamp
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(160, 255, 255, 255)
                textSize = 28f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val fmtMins = if (isFa) WrappedEngine.toPersianDigits(stats.totalListeningMinutes.toString()) else stats.totalListeningMinutes.toString()
            canvas.drawText("AURA MUSIC  •  $fmtMins MIN", w * 0.5f, h - 140f, footerPaint)

            if (saveToGallery && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "Aura_Wrapped_2026_${System.currentTimeMillis()}.png")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/AuraMusic")
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                }
                uri
            } else {
                val cacheDir = File(context.cacheDir, "images").apply { mkdirs() }
                val outFile = File(cacheDir, "aura_wrapped_slide_${slideIndex}_${System.currentTimeMillis()}.png")
                FileOutputStream(outFile).use { stream ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, stream)
                }
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            }
        } catch (_: Exception) {
            null
        }
    }
}
