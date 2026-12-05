package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AmbientPalette
import com.example.data.model.*
import com.example.ui.components.AuraWrappedStoryModal
import com.example.ui.components.LiveEqualizerBars
import com.example.ui.components.TrackArtworkThumbnail
import com.example.ui.theme.GlassThickness
import com.example.ui.theme.LiquidMotion
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.iosTouchFlex
import com.example.ui.theme.liquidGlass
import com.example.util.Localization
import com.example.util.WrappedCardGenerator
import com.example.util.WrappedEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private val WrappedMintHighlight = Color(0xFF34D399)
private val WrappedMintSoft = Color(0xFF5EEAD4)

/**
 * Listening Wrapped Dashboard (Exact Wrapped Image 1):
 * - Bold "Listening Wrapped" header + translucent Liquid Glass "Unlocked" pill
 * - Unified Sliding Liquid Glass Segmented Control (Weekly | Monthly | Yearly) with locked micro-shake
 * - Hero Liquid Glass Stats Card with count-up minutes, 4-column glass sub-card with vertical hairlines,
 *   and full-width Iridescent Liquid Glass "Watch Wrapped Story" CTA
 * - "Top 5 Anthems" section with Play glass pill & #1 mint rank highlight
 */
@Composable
fun WrappedScreen(
    periods: List<WrappedPeriod>,
    selectedPeriod: WrappedPeriod?,
    wrappedStats: WrappedStats?,
    palette: AmbientPalette,
    appSettings: AppSettings,
    onSelectPeriod: (WrappedPeriod) -> Unit,
    onPlayTrackById: (String) -> Unit,
    currentPlayingTrackId: String? = null,
    isAudioPlaying: Boolean = false,
    onPauseAudio: () -> Unit = {},
    onPlayTrackIds: (List<String>) -> Unit = { ids -> ids.firstOrNull()?.let(onPlayTrackById) },
    bottomPadding: Dp = 120.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val lang = appSettings.language
    val isFa = lang == AppLanguage.PERSIAN

    var showInteractiveStoryModal by remember { mutableStateOf(false) }
    var lockedToastText by remember { mutableStateOf<String?>(null) }
    val shakeOffsetX = remember { Animatable(0f) }
    val lockCardShakeX = remember { Animatable(0f) }

    // Live 1-second ticker so countdown updates smoothly and Friday 00:00 unlocks automatically
    var liveNowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            liveNowMillis = System.currentTimeMillis()
        }
    }

    val liveCalendar = remember(liveNowMillis) {
        java.util.Calendar.getInstance().apply { timeInMillis = liveNowMillis }
    }
    val isWeeklyUnlockedNow = remember(liveNowMillis) {
        WrappedEngine.isWeeklyWrappedUnlocked(liveCalendar)
    }

    val selectedTimeframe = selectedPeriod?.timeframe ?: WrappedTimeframe.WEEKLY
    val isPeriodLocked = when (selectedTimeframe) {
        WrappedTimeframe.WEEKLY -> !isWeeklyUnlockedNow
        else -> selectedPeriod?.isLocked == true
    }

    val liveCountdown = remember(liveNowMillis, selectedPeriod, selectedTimeframe) {
        if (selectedTimeframe == WrappedTimeframe.WEEKLY) {
            WrappedEngine.getTimeUntilNextFriday(liveCalendar)
        } else if (selectedPeriod != null) {
            WrappedEngine.getTimeUntilPeriodUnlock(selectedPeriod, liveCalendar)
        } else {
            WrappedEngine.getTimeUntilNextFriday(liveCalendar)
        }
    }

    // Hard safety guard: never allow story modal to remain open if period is locked
    LaunchedEffect(isPeriodLocked) {
        if (isPeriodLocked && showInteractiveStoryModal) {
            showInteractiveStoryModal = false
        }
    }

    LaunchedEffect(lockedToastText) {
        if (lockedToastText != null) {
            delay(2600)
            lockedToastText = null
        }
    }

    fun formatNum(value: Any): String {
        val raw = value.toString()
        return if (isFa) WrappedEngine.toPersianDigits(raw) else raw
    }

    fun formatListenedDuration(durationMs: Long): String {
        val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return if (isFa) {
            if (mins > 0L && secs > 0L) "${formatNum(mins)}د ${formatNum(secs)}ث"
            else if (mins > 0L) "${formatNum(mins)} دقیقه"
            else "${formatNum(secs)} ثانیه"
        } else {
            if (mins > 0L && secs > 0L) "${mins}m ${secs}s"
            else if (mins > 0L) "${mins}m"
            else "${secs}s"
        }
    }

    fun triggerLockedShake(period: WrappedPeriod) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        lockedToastText = if (period.timeframe == WrappedTimeframe.WEEKLY) {
            if (isFa) "باز شدن در روز جمعه" else "Unlocks Every Friday"
        } else {
            val days = period.daysRemainingUntilUnlock.coerceAtLeast(1)
            if (isFa) {
                "${period.displayNameFa} تا ${formatNum(days)} روز دیگر باز می‌شود"
            } else {
                "${period.displayNameEn} unlocks in $days day${if (days == 1) "" else "s"}"
            }
        }
        scope.launch {
            listOf(-11f, 11f, -7f, 7f, -3f, 0f).forEach { target ->
                shakeOffsetX.animateTo(target, animationSpec = tween(42))
            }
        }
    }

    fun triggerLockCardShake() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        lockedToastText = if (selectedTimeframe == WrappedTimeframe.WEEKLY) {
            if (isFa) "باز شدن در روز جمعه" else "Unlocks Every Friday"
        } else {
            if (isFa) "این دوره هنوز قفل است" else "This Wrapped period is still locked"
        }
        scope.launch {
            listOf(-14f, 14f, -10f, 10f, -5f, 5f, 0f).forEach { target ->
                lockCardShakeX.animateTo(target, animationSpec = tween(38))
            }
        }
    }

    fun shareRecap(stats: WrappedStats) {
        scope.launch {
            val uri = withContext(Dispatchers.IO) {
                WrappedCardGenerator.generateWrappedStoryBitmap(context, stats, palette, lang)
            }
            if (uri != null) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(
                        Intent.EXTRA_TEXT,
                        if (isFa)
                            "کارنامه شنیداری من در Aura Music (${stats.period.displayNameFa}) • ${formatNum(stats.totalListeningMinutes)} دقیقه موسیقی"
                        else
                            "My Aura Music Wrapped (${stats.period.displayNameEn}) • ${stats.totalListeningMinutes} mins of music"
                    )
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(
                        shareIntent,
                        Localization.getString("share_wrapped", lang)
                    )
                )
            }
        }
    }

    val effectiveStats = wrappedStats

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .testTag("wrapped_screen_list"),
            contentPadding = PaddingValues(top = 14.dp, bottom = maxOf(bottomPadding + 28.dp, 132.dp)),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Header: "Listening Wrapped" + Liquid Glass "Unlocked" Pill (Wrapped Image 1)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isFa) "کارنامه شنیداری" else "Listening Wrapped",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 30.sp,
                                letterSpacing = (-0.5).sp
                            )
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isFa) "آمار شنیداری و برترین‌های شما" else "Your listening stats & highlights",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = TextSecondary,
                                fontSize = 13.sp
                            )
                        )
                    }

                    Box(
                        modifier = Modifier
                            .liquidGlass(
                                shape = RoundedCornerShape(50),
                                thickness = GlassThickness.THIN,
                                tintColor = if (isPeriodLocked) Color.White else WrappedMintHighlight,
                                tintAlpha = if (isPeriodLocked) 0.08f else 0.16f,
                                borderWidth = 0.85.dp,
                                accentColor = if (isPeriodLocked) Color.White.copy(alpha = 0.22f) else WrappedMintSoft.copy(alpha = 0.55f)
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (isPeriodLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = null,
                                tint = if (isPeriodLocked) Color.White.copy(alpha = 0.72f) else WrappedMintSoft,
                                modifier = Modifier.size(13.5.dp)
                            )
                            Text(
                                text = if (isPeriodLocked) {
                                    if (isFa) "قفل" else "Locked"
                                } else {
                                    if (isFa) "باز" else "Unlocked"
                                },
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // 2. Unified Sliding Liquid Glass Segmented Control (Weekly | Monthly | Yearly)
            item {
                SlidingWrappedSegmentedControl(
                    selectedTimeframe = selectedTimeframe,
                    periods = periods,
                    isFa = isFa,
                    shakeOffsetX = shakeOffsetX.value,
                    onSelectTimeframe = { tf ->
                        val target = periods.firstOrNull { it.timeframe == tf }
                        if (target != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (target.isLocked) {
                                triggerLockedShake(target)
                            }
                            onSelectPeriod(target)
                        }
                    }
                )
            }

            // 3. Hard Lock Gate: NEVER render real stats, Top 5, or Story CTA while locked
            if (isPeriodLocked) {
                item(key = "wrapped_locked_state") {
                    WrappedLiquidGlassLockedState(
                        timeframe = selectedTimeframe,
                        countdown = liveCountdown,
                        isFa = isFa,
                        shakeOffsetX = lockCardShakeX.value,
                        onLockedCardTap = { triggerLockCardShake() }
                    )
                }
            } else if (effectiveStats != null) {
                item {
                    val hoursStr = "%.1f".format(Locale.US, effectiveStats.totalListeningHours)
                    val completionRatePct = (effectiveStats.completionRate.coerceIn(0f, 1f) * 100).toInt()
                    val animatedMinutes by animateIntAsState(
                        targetValue = effectiveStats.totalListeningMinutes.toInt().coerceAtLeast(0),
                        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
                        label = "wrappedHeroMinutes"
                    )
                    val animatedStreams by animateIntAsState(
                        targetValue = effectiveStats.totalTracksPlayed.coerceAtLeast(0),
                        animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing),
                        label = "wrappedHeroStreams"
                    )
                    val animatedArtists by animateIntAsState(
                        targetValue = effectiveStats.uniqueArtistsCount.coerceAtLeast(effectiveStats.topArtists.size),
                        animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing),
                        label = "wrappedHeroArtists"
                    )
                    val animatedStreak by animateIntAsState(
                        targetValue = effectiveStats.listeningStreakDays.coerceAtLeast(0),
                        animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing),
                        label = "wrappedHeroStreak"
                    )

                    val periodHeaderLabel = when (selectedTimeframe) {
                        WrappedTimeframe.WEEKLY -> if (isFa) "کارنامه هفتگی" else "WEEKLY WRAPPED"
                        WrappedTimeframe.MONTHLY -> if (isFa) "کارنامه ماهانه" else "MONTHLY WRAPPED"
                        WrappedTimeframe.YEARLY -> if (isFa) "کارنامه سالانه" else "YEARLY WRAPPED"
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(28.dp))
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        Color(0x36A78BFA),
                                        Color(0x22F59E0B),
                                        Color(0xFF0E0F14)
                                    ),
                                    center = Offset(380f, 90f),
                                    radius = 760f
                                )
                            )
                            .liquidGlass(
                                shape = RoundedCornerShape(28.dp),
                                thickness = GlassThickness.REGULAR,
                                tintColor = Color(0xFF14151C),
                                tintAlpha = 0.24f,
                                borderWidth = 1.dp,
                                accentColor = Color.White.copy(alpha = 0.34f)
                            )
                            .padding(20.dp)
                            .testTag("wrapped_card_total_time")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = periodHeaderLabel,
                                color = Color.White.copy(alpha = 0.68f),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.4.sp
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = formatNum(animatedMinutes),
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 60.sp,
                                    color = Color.White,
                                    fontFeatureSettings = "tnum",
                                    letterSpacing = (-1.2).sp
                                )
                            )

                            Text(
                                text = if (isFa) {
                                    "دقیقه شنیداری • ${formatNum(hoursStr)} ساعت"
                                } else {
                                    "Minutes Listened • $hoursStr Hours"
                                },
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            )

                            Spacer(modifier = Modifier.height(18.dp))

                            // 4-Column Frosted Glass Sub-Card with Vertical Hairlines
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color.White.copy(alpha = 0.06f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                                    .padding(vertical = 13.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                WrappedHeroMetric(
                                    value = formatNum(animatedStreams),
                                    label = if (isFa) "پخش‌ها" else "Streams",
                                    modifier = Modifier.weight(1f)
                                )
                                WrappedSubHairline()
                                WrappedHeroMetric(
                                    value = formatNum(animatedArtists),
                                    label = if (isFa) "خواننده" else "Artists",
                                    modifier = Modifier.weight(1f)
                                )
                                WrappedSubHairline()
                                WrappedHeroMetric(
                                    value = "${formatNum(completionRatePct)}%",
                                    label = if (isFa) "تکمیل" else "Completed",
                                    modifier = Modifier.weight(1f)
                                )
                                WrappedSubHairline()
                                WrappedHeroMetric(
                                    value = formatNum(animatedStreak),
                                    label = if (isFa) "استریک" else "Streak",
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Iridescent Liquid Glass CTA ("Watch Wrapped Story")
                            val hasSongs = effectiveStats.topSongs.isNotEmpty() || effectiveStats.topArtists.isNotEmpty()
                            IridescentStoryCtaButton(
                                label = if (hasSongs) {
                                    if (isFa) "تماشای استوری Wrapped" else "Watch Wrapped Story"
                                } else {
                                    if (isFa) "حداقل نیمی از یک آهنگ را گوش دهید" else "Listen to 50% of a song to unlock"
                                },
                                enabled = hasSongs,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showInteractiveStoryModal = true
                                }
                            )
                        }
                    }
                }

                // 4. Empty State if no qualified plays yet
                if (effectiveStats.topSongs.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(
                                    shape = RoundedCornerShape(22.dp),
                                    thickness = GlassThickness.REGULAR,
                                    tintColor = Color(0xFF12131A),
                                    tintAlpha = 0.28f,
                                    borderWidth = 0.9.dp,
                                    accentColor = Color.White.copy(alpha = 0.20f)
                                )
                                .padding(22.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.65f),
                                    modifier = Modifier.size(30.dp)
                                )
                                Text(
                                    text = if (isFa) "هنوز آهنگی ثبت نشده است" else "No qualified tracks yet",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = if (isFa) {
                                        "برای ثبت هر آهنگ در کارنامه شنیداری، حداقل نیمی از زمان آن را گوش دهید."
                                    } else {
                                        "Listen to at least 50% of a song for it to appear in your Top 5 Anthems."
                                    },
                                    color = TextSecondary,
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // 5. "Top 5 Anthems" Section with Play Glass Pill & #1 Mint Highlight (Wrapped Image 1)
                if (effectiveStats.topSongs.isNotEmpty()) {
                    item {
                        val topFiveSongs = effectiveStats.topSongs.take(5)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(
                                    shape = RoundedCornerShape(24.dp),
                                    thickness = GlassThickness.REGULAR,
                                    tintColor = Color(0xFF0E0F14),
                                    tintAlpha = 0.28f,
                                    borderWidth = 0.95.dp,
                                    accentColor = Color.White.copy(alpha = 0.22f)
                                )
                                .padding(16.dp)
                                .testTag("wrapped_card_top_songs")
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isFa) "۵ آهنگ برتر شما" else "Top 5 Anthems",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            fontSize = 18.sp
                                        )
                                    )

                                    Box(
                                        modifier = Modifier
                                            .liquidGlass(
                                                shape = RoundedCornerShape(50),
                                                thickness = GlassThickness.THIN,
                                                tintColor = Color.White,
                                                tintAlpha = 0.12f,
                                                borderWidth = 0.85.dp,
                                                accentColor = Color.White.copy(alpha = 0.32f)
                                            )
                                            .iosTouchFlex(pressedScale = 0.92f)
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onPlayTrackIds(topFiveSongs.map { it.trackId })
                                            }
                                            .padding(horizontal = 13.dp, vertical = 6.dp)
                                            .testTag("wrapped_play_top5_pill")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = if (isFa) "پخش" else "Play",
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }

                                topFiveSongs.forEachIndexed { index, song ->
                                    val isCurrent = currentPlayingTrackId == song.trackId
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (isCurrent) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                                            .iosTouchFlex(pressedScale = 0.98f, glowColor = Color.White, glowAlpha = 0.18f)
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onPlayTrackById(song.trackId)
                                            }
                                            .padding(vertical = 7.dp, horizontal = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = formatNum(index + 1),
                                            color = if (index == 0) WrappedMintHighlight else Color.White.copy(alpha = 0.56f),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 15.sp,
                                            modifier = Modifier.width(20.dp),
                                            textAlign = TextAlign.Center
                                        )

                                        Box(contentAlignment = Alignment.Center) {
                                            TrackArtworkThumbnail(
                                                artworkUri = song.artworkUri,
                                                accentColor = palette.primary,
                                                size = 48.dp,
                                                shape = RoundedCornerShape(11.dp),
                                                title = song.title,
                                                artist = song.artist,
                                                trackId = song.trackId
                                            )
                                            if (isCurrent && isAudioPlaying) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(RoundedCornerShape(11.dp))
                                                        .background(Color.Black.copy(alpha = 0.48f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    LiveEqualizerBars(
                                                        isPlaying = true,
                                                        color = WrappedMintHighlight
                                                    )
                                                }
                                            }
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = song.title,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    color = if (index == 0) Color.White else Color.White.copy(alpha = 0.94f),
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 14.5.sp,
                                                    textDirection = TextDirection.Content
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(1.dp))
                                            Text(
                                                text = song.artist,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    color = TextSecondary,
                                                    fontSize = 12.sp,
                                                    textDirection = TextDirection.Content
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "${formatNum(song.playCount)}x",
                                                color = if (index == 0) WrappedMintHighlight else Color.White.copy(alpha = 0.92f),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                            )
                                            Text(
                                                text = formatListenedDuration(song.totalDurationMs),
                                                color = TextSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. Top Artists Summary Glass Card
                if (effectiveStats.topArtists.isNotEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(
                                    shape = RoundedCornerShape(24.dp),
                                    thickness = GlassThickness.REGULAR,
                                    tintColor = Color(0xFF0E0F14),
                                    tintAlpha = 0.26f,
                                    borderWidth = 0.95.dp,
                                    accentColor = Color.White.copy(alpha = 0.22f)
                                )
                                .padding(16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = if (isFa) "خوانندگان برتر شما" else "Top Artists",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        fontSize = 17.sp
                                    )
                                )

                                effectiveStats.topArtists.take(5).forEachIndexed { idx, artist ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 5.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = formatNum(idx + 1),
                                            color = if (idx == 0) WrappedMintHighlight else Color.White.copy(alpha = 0.56f),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            modifier = Modifier.width(20.dp),
                                            textAlign = TextAlign.Center
                                        )
                                        TrackArtworkThumbnail(
                                            artworkUri = artist.artworkUri,
                                            accentColor = palette.primary,
                                            size = 44.dp,
                                            shape = CircleShape,
                                            title = artist.name
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = artist.name,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    color = Color.White,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 14.sp,
                                                    textDirection = TextDirection.Content
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = formatNum(artist.formattedDuration),
                                                color = TextSecondary,
                                                fontSize = 12.sp
                                            )
                                        }
                                        Text(
                                            text = "${formatNum(artist.count)}x",
                                            color = if (idx == 0) WrappedMintHighlight else Color.White.copy(alpha = 0.85f),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 7. Share Poster Liquid Glass Button
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .liquidGlass(
                                shape = RoundedCornerShape(25.dp),
                                thickness = GlassThickness.THIN,
                                tintColor = Color.White,
                                tintAlpha = 0.10f,
                                borderWidth = 0.95.dp,
                                accentColor = Color.White.copy(alpha = 0.34f)
                            )
                            .iosTouchFlex(pressedScale = 0.965f, glowColor = Color.White, glowAlpha = 0.26f)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                shareRecap(effectiveStats)
                            }
                            .testTag("wrapped_share_poster_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = Localization.getString("share_wrapped", lang),
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }

        // Subtle Floating Liquid Glass Toast when tapping a locked period
        AnimatedVisibility(
            visible = lockedToastText != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp, start = 20.dp, end = 20.dp)
        ) {
            Box(
                modifier = Modifier
                    .liquidGlass(
                        shape = RoundedCornerShape(50),
                        thickness = GlassThickness.THICK,
                        tintColor = Color(0xFF14151C),
                        tintAlpha = 0.55f,
                        borderWidth = 0.9.dp,
                        accentColor = Color.White.copy(alpha = 0.34f)
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = lockedToastText ?: "",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (!isPeriodLocked && showInteractiveStoryModal && effectiveStats != null) {
        AuraWrappedStoryModal(
            stats = effectiveStats,
            palette = palette,
            isFa = isFa,
            onPlayTrack = onPlayTrackById,
            onPauseAudio = onPauseAudio,
            onDismiss = { showInteractiveStoryModal = false }
        )
    }
}

/**
 * Unified Sliding Liquid Glass Segmented Control (Weekly | Monthly | Yearly) — Wrapped Image 1.
 */
@Composable
private fun SlidingWrappedSegmentedControl(
    selectedTimeframe: WrappedTimeframe,
    periods: List<WrappedPeriod>,
    isFa: Boolean,
    shakeOffsetX: Float,
    onSelectTimeframe: (WrappedTimeframe) -> Unit
) {
    val items = listOf(
        WrappedTimeframe.WEEKLY to (if (isFa) "هفتگی" else "Weekly"),
        WrappedTimeframe.MONTHLY to (if (isFa) "ماهانه" else "Monthly"),
        WrappedTimeframe.YEARLY to (if (isFa) "سالانه" else "Yearly")
    )
    val selectedIndex = items.indexOfFirst { it.first == selectedTimeframe }.coerceAtLeast(0)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .offset { IntOffset(shakeOffsetX.roundToInt(), 0) }
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.85.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
            .padding(4.dp)
            .testTag("wrapped_segmented_control")
    ) {
        val slotWidth = maxWidth / items.size
        val pillOffset by animateDpAsState(
            targetValue = slotWidth * selectedIndex,
            animationSpec = LiquidMotion.iosPill(),
            label = "wrappedPeriodPillOffset"
        )

        // Sliding Illuminated Liquid Glass Pill
        Box(
            modifier = Modifier
                .offset(x = pillOffset)
                .width(slotWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.28f),
                            Color.White.copy(alpha = 0.14f)
                        )
                    )
                )
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.56f),
                            Color.White.copy(alpha = 0.16f)
                        )
                    ),
                    shape = RoundedCornerShape(18.dp)
                )
        )

        Row(modifier = Modifier.fillMaxSize()) {
            items.forEach { (tf, label) ->
                val active = selectedTimeframe == tf
                val isTfLocked = if (tf == WrappedTimeframe.WEEKLY) {
                    !WrappedEngine.isWeeklyWrappedUnlocked()
                } else {
                    periods.firstOrNull { it.timeframe == tf }?.isLocked == true
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelectTimeframe(tf) }
                        )
                        .testTag("wrapped_tab_${tf.name.lowercase()}"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isTfLocked) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (active) Color.White else Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.size(12.5.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = label,
                        color = if (active) Color.White else Color.White.copy(alpha = 0.60f),
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Iridescent Liquid Glass CTA ("Watch Wrapped Story") with lavender/peach/blue prismatic rim glow.
 */
@Composable
private fun IridescentStoryCtaButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .background(
                if (enabled) {
                    Brush.horizontalGradient(
                        listOf(
                            Color(0x55A78BFA),
                            Color(0x4AFDBA74),
                            Color(0x5560A5FA)
                        )
                    )
                } else {
                    Brush.horizontalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.08f),
                            Color.White.copy(alpha = 0.06f)
                        )
                    )
                }
            )
            .iosTouchFlex(
                pressedScale = 0.965f,
                glowColor = Color(0xFFE9D5FF),
                glowAlpha = 0.34f,
                enabled = enabled
            )
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("wrapped_watch_story_cta"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val r = 26.dp.toPx()
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = if (enabled) {
                        listOf(
                            Color(0xFFE9D5FF),
                            Color(0xFFFED7AA),
                            Color(0xFFBAE6FD),
                            Color(0xFFE9D5FF)
                        )
                    } else {
                        listOf(
                            Color.White.copy(alpha = 0.16f),
                            Color.White.copy(alpha = 0.10f)
                        )
                    }
                ),
                cornerRadius = CornerRadius(r, r),
                style = Stroke(width = 1.25.dp.toPx())
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (enabled) Icons.Default.PlayArrow else Icons.Default.HourglassEmpty,
                contentDescription = null,
                tint = if (enabled) Color.White else TextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                color = if (enabled) Color.White else TextSecondary,
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp
            )
        }
    }
}

@Composable
private fun WrappedHeroMetric(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 11.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun WrappedSubHairline() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(26.dp)
            .background(Color.White.copy(alpha = 0.12f))
    )
}

/**
 * iOS 26 Liquid Glass Locked State for Wrapped:
 * - Renders a heavily blurred, redacted placeholder silhouette (zero real stats leaked)
 * - Overlays a luminous Liquid Glass Lock Card with animated padlock, Friday unlock title,
 *   live ticking tabular-nums countdown (`3d : 14h : 22m : 09s`), and micro-shake on tap.
 */
@Composable
private fun WrappedLiquidGlassLockedState(
    timeframe: WrappedTimeframe,
    countdown: WrappedEngine.CountdownDuration,
    isFa: Boolean,
    shakeOffsetX: Float,
    onLockedCardTap: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "wrappedLockPulse")
    val padlockPulse by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "padlockScale"
    )
    val haloAlpha by infinite.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.62f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "padlockHalo"
    )

    val titleText = when (timeframe) {
        WrappedTimeframe.WEEKLY -> if (isFa) "باز شدن در روز جمعه" else "Unlocks Every Friday"
        WrappedTimeframe.MONTHLY -> if (isFa) "باز شدن در پایان ماه" else "Unlocks End of Month"
        WrappedTimeframe.YEARLY -> if (isFa) "باز شدن در پایان سال" else "Unlocks End of Year"
    }
    val subtitleText = when (timeframe) {
        WrappedTimeframe.WEEKLY -> if (isFa)
            "کارنامه هفتگی و استوری تعاملی شما دقیقاً هر جمعه باز می‌شود."
        else
            "Your weekly listening recap & interactive story unlock every Friday."
        WrappedTimeframe.MONTHLY -> if (isFa)
            "گزارش ماهانه در روز پایانی ماه به مدت محدود باز می‌شود."
        else
            "Your monthly sonic highlights unlock on the final day of the month."
        WrappedTimeframe.YEARLY -> if (isFa)
            "کارنامه کامل سالانه در روز آخر سال آماده تماشا خواهد بود."
        else
            "Your annual music retrospective unlocks at the end of the year."
    }

    val countdownText = String.format(
        Locale.US,
        "%dd : %02dh : %02dm : %02ds",
        countdown.days,
        countdown.hours,
        countdown.minutes,
        countdown.seconds
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .testTag("wrapped_locked_state_container"),
        contentAlignment = Alignment.Center
    ) {
        // 1. Heavily Blurred Redacted Preview Silhouette (ZERO real stats or track names)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .blur(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0x33A78BFA),
                                Color(0x221E293B),
                                Color(0x2838BDF8)
                            )
                        )
                    )
                    .padding(22.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        modifier = Modifier
                            .width(120.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color.White.copy(alpha = 0.20f))
                    )
                    Box(
                        modifier = Modifier
                            .width(180.dp)
                            .height(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.24f))
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        repeat(4) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                            )
                        }
                    }
                }
            }

            // Redacted Top 5 Anthems silhouette rows
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                repeat(4) { idx ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.16f))
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.65f - idx * 0.08f)
                                    .height(13.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White.copy(alpha = 0.20f))
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.40f)
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                            )
                        }
                    }
                }
            }
        }

        // 2. Centered Luminous iOS 26 Liquid Glass Lock Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp)
                .offset { IntOffset(shakeOffsetX.roundToInt(), 0) }
                .liquidGlass(
                    shape = RoundedCornerShape(30.dp),
                    thickness = GlassThickness.THICK,
                    tintColor = Color(0xFF10121C),
                    tintAlpha = 0.72f,
                    borderWidth = 1.2.dp,
                    accentColor = Color(0xFFC4B5FD).copy(alpha = 0.45f)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onLockedCardTap
                )
                .padding(horizontal = 22.dp, vertical = 28.dp)
                .testTag("wrapped_locked_card"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Animated Prismatic Padlock Orb
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .scale(padlockPulse),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFA78BFA).copy(alpha = haloAlpha),
                                    Color(0xFF38BDF8).copy(alpha = haloAlpha * 0.45f),
                                    Color.Transparent
                                )
                            ),
                            radius = size.minDimension * 0.62f
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0x44A78BFA),
                                        Color(0x3360A5FA),
                                        Color(0x33F9A8D4)
                                    )
                                )
                            )
                            .border(
                                width = 1.2.dp,
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.72f),
                                        Color(0xFFC4B5FD).copy(alpha = 0.45f),
                                        Color.White.copy(alpha = 0.20f)
                                    )
                                ),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Locked",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                // Primary Lock Title ("Unlocks Every Friday" / "باز شدن در روز جمعه")
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp,
                        letterSpacing = (-0.3).sp
                    ),
                    textAlign = TextAlign.Center
                )

                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        textDirection = TextDirection.Content
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                // Live Ticking Tabular-Nums Countdown Capsule (`3d : 14h : 22m : 09s`)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(
                                width = 0.95.dp,
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0x99E9D5FF),
                                        Color(0x99BAE6FD),
                                        Color(0x99FED7AA)
                                    )
                                ),
                                shape = RoundedCornerShape(20.dp)
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("wrapped_friday_countdown"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = countdownText,
                            style = MaterialTheme.typography.titleLarge.copy(
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 21.sp,
                                letterSpacing = 0.6.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Disabled Frosted Hint Pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(0.7.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.HourglassEmpty,
                        contentDescription = null,
                        tint = WrappedMintSoft.copy(alpha = 0.85f),
                        modifier = Modifier.size(13.5.dp)
                    )
                    Text(
                        text = if (isFa) "به گوش دادن ادامه دهید تا جمعه آماده شود" else "Keep listening — stats reveal on Friday",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
