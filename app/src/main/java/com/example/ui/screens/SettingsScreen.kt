package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AuraApplication
import com.example.audio.AmbientPalette
import com.example.data.model.*
import com.example.data.repository.UserProfileData
import com.example.data.repository.UserProfileManager
import com.example.ui.components.*
import com.example.ui.theme.GlassThickness
import com.example.ui.theme.LiquidMotion
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.iosTouchFlex
import com.example.ui.theme.liquidGlass
import com.example.util.Localization
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val MintGlassAccent = Color(0xFF5EEAD4)
private val MintGlassDeep = Color(0xFF34D399)
private val DestructiveIosRed = Color(0xFFFF453A)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    palette: AmbientPalette,
    onUpdateSettings: (AppSettings) -> Unit,
    onSetPreset: (VisualizerPreset) -> Unit,
    onExportBackup: suspend () -> String,
    onImportBackup: suspend (String) -> Boolean,
    onRescanLibrary: () -> Unit,
    onClearPlaybackHistory: () -> Unit,
    onOpenEqualizer: () -> Unit,
    bottomPadding: Dp = 120.dp,
    unlockedStyles: List<String> = listOf("default"),
    onOpenHearingProfileTest: () -> Unit = {},
    onOpenDuplicatesReview: () -> Unit = {},
    onSelectNowPlayingStyle: (String) -> Unit = {},
    onOpenVipPaywall: (String?) -> Unit = {},
    onOpenAchievements: () -> Unit = {},
    currentPlayingTrack: Track? = null,
    onPlayTrack: (Track) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val app = remember { try { AuraApplication.instance } catch (_: Exception) { null } }

    var showFeedbackDialog by remember { mutableStateOf(false) }
    var showFeaturesGuideDialog by remember { mutableStateOf(false) }
    var showAvatarPickerDialog by remember { mutableStateOf(false) }
    var showClearHistoryConfirm by remember { mutableStateOf(false) }
    var showFlashbackBanner by remember { mutableStateOf(false) }
    var isRescanningAnim by remember { mutableStateOf(false) }
    var devTapCount by remember { mutableIntStateOf(0) }

    val lang = settings.language
    val isFa = lang == AppLanguage.PERSIAN

    val allTracks by (app?.repository?.allTracks ?: kotlinx.coroutines.flow.flowOf(emptyList()))
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val favoriteTracks by (app?.repository?.favoriteTracks ?: kotlinx.coroutines.flow.flowOf(emptyList()))
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var hiddenCacheBytes by remember { mutableLongStateOf(0L) }

    val formattedHiddenCacheSize = remember(hiddenCacheBytes, isFa) {
        val mb = hiddenCacheBytes.toDouble() / (1024.0 * 1024.0)
        if (mb < 0.05) {
            if (isFa) "۰ مگابایت" else "0 MB"
        } else {
            val formatted = String.format(Locale.US, "%.1f", mb)
            if (isFa) "$formatted مگابایت" else "$formatted MB"
        }
    }

    LaunchedEffect(Unit) {
        UserProfileManager.init(context)
        withContext(Dispatchers.IO) {
            hiddenCacheBytes = context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            if (app != null) {
                UserProfileManager.refreshProfileWithDatabase(context, app.repository)
            }
        }
        delay(220)
        showFlashbackBanner = true
    }
    val userProfile by UserProfileManager.profileFlow.collectAsState()

    val exportJsonFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                try {
                    val jsonContent = onExportBackup()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            OutputStreamWriter(out, Charsets.UTF_8).use { writer ->
                                writer.write(jsonContent)
                                writer.flush()
                            }
                        }
                    }
                    Toast.makeText(
                        context,
                        if (isFa) "فایل پشتیبان (.json) با موفقیت ذخیره شد" else "Backup .json file saved successfully",
                        Toast.LENGTH_LONG
                    ).show()
                } catch (e: Exception) {
                    Toast.makeText(
                        context,
                        if (isFa) "خطا در ذخیره فایل: ${e.localizedMessage}" else "Export failed: ${e.localizedMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val importJsonFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                try {
                    val rawJson = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                            it.readText()
                        } ?: ""
                    }
                    val ok = if (rawJson.isNotBlank()) onImportBackup(rawJson) else false
                    Toast.makeText(
                        context,
                        if (ok) {
                            if (isFa) "اطلاعات از فایل JSON با موفقیت بازیابی شد" else "Backup restored from JSON file"
                        } else {
                            if (isFa) "ساختار فایل JSON معتبر نیست" else "Invalid JSON backup file"
                        },
                        Toast.LENGTH_LONG
                    ).show()
                } catch (e: Exception) {
                    Toast.makeText(
                        context,
                        if (isFa) "خطا در خواندن فایل: ${e.localizedMessage}" else "Import failed: ${e.localizedMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    if (showFeaturesGuideDialog) {
        FeaturesGuideDialog(
            settings = settings,
            palette = palette,
            onDismiss = { showFeaturesGuideDialog = false }
        )
    }

    if (showFeedbackDialog) {
        FeedbackDialog(
            appSettings = settings,
            palette = palette,
            onDismiss = { showFeedbackDialog = false }
        )
    }

    val rescanRotation = remember { Animatable(0f) }
    LaunchedEffect(isRescanningAnim) {
        if (isRescanningAnim) {
            rescanRotation.snapTo(0f)
            rescanRotation.animateTo(
                targetValue = 720f,
                animationSpec = tween(durationMillis = 1200, easing = LinearEasing)
            )
            isRescanningAnim = false
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .testTag("settings_screen_list"),
            contentPadding = PaddingValues(
                top = if (showFlashbackBanner) 96.dp else 14.dp,
                bottom = maxOf(bottomPadding + 28.dp, 132.dp)
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. iOS 26 Settings Top Header + Trophy & Help Orbs
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Localization.getString("settings", lang),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            fontSize = 31.sp,
                            letterSpacing = (-0.5).sp
                        )
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .liquidGlass(
                                    shape = CircleShape,
                                    thickness = GlassThickness.THIN,
                                    tintColor = Color(0xFF15161B),
                                    tintAlpha = 0.34f,
                                    borderWidth = 0.9.dp,
                                    accentColor = Color.White.copy(alpha = 0.28f)
                                )
                                .iosTouchFlex(pressedScale = 0.90f, glowColor = Color(0xFFFBBF24))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenAchievements()
                                }
                                .testTag("settings_achievements_orb"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = "Achievements",
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .liquidGlass(
                                    shape = CircleShape,
                                    thickness = GlassThickness.THIN,
                                    tintColor = Color(0xFF15161B),
                                    tintAlpha = 0.34f,
                                    borderWidth = 0.9.dp,
                                    accentColor = Color.White.copy(alpha = 0.28f)
                                )
                                .iosTouchFlex(pressedScale = 0.90f, glowColor = Color.White)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showFeaturesGuideDialog = true
                                }
                                .testTag("settings_guide_orb"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.HelpOutline,
                                contentDescription = "Guide",
                                tint = Color.White.copy(alpha = 0.90f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            // 2. Aura Listener Profile Card (Image 2)
            item {
                AudiophileProfileDashboardCard(
                    profile = userProfile,
                    totalLibraryTracks = allTracks.size,
                    totalFavorites = favoriteTracks.size,
                    isFa = isFa,
                    onEditAvatar = { showAvatarPickerDialog = true },
                    onReplayFlashback = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showFlashbackBanner = true
                    }
                )
            }

            // 3. Playback & Audio Quality Card (Image 2)
            item {
                SettingsGlassSection(
                    title = if (isFa) "کیفیت صدا و پخش" else "Playback & Audio Quality",
                    subtitle = if (isFa) "اکولایزر، پروفایل شنوایی و کراس‌فید" else "Equalizer, hearing profile & crossfade",
                    icon = Icons.Default.GraphicEq
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsActionTile(
                            icon = Icons.Default.Tune,
                            title = if (isFa) "اکولایزر" else "Equalizer",
                            subtitle = settings.eqPreset,
                            iconTint = MintGlassDeep,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenEqualizer()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_equalizer_tile")
                        )

                        SettingsActionTile(
                            icon = Icons.Default.Hearing,
                            title = if (isFa) "پروفایل شنوایی" else "Hearing Profile",
                            subtitle = if (isFa) "تست شخصی" else "Personal EQ",
                            iconTint = Color.White.copy(alpha = 0.88f),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenHearingProfileTest()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_hearing_tile")
                        )
                    }

                    // Water-Drop Crossfade Duration Slider (Image 2)
                    WaterDropCrossfadeSlider(
                        seconds = settings.crossfadeDurationSeconds,
                        label = Localization.getString("crossfade_duration", lang),
                        isFa = isFa,
                        onSecondsChange = { sec ->
                            if (sec != settings.crossfadeDurationSeconds) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdateSettings(settings.copy(crossfadeDurationSeconds = sec))
                            }
                        }
                    )

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    SettingsMintToggleRow(
                        title = Localization.getString("gapless_playback", lang),
                        subtitle = if (isFa) "پخش پیوسته بدون مکث بین قطعات" else "Allows gapless playback between songs",
                        checked = settings.gaplessEnabled,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdateSettings(settings.copy(gaplessEnabled = it))
                        },
                        testTag = "settings_gapless_toggle"
                    )

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    SettingsMintToggleRow(
                        title = if (isFa) "توقف هنگام جداسازی هدفون" else "Pause on Headphone Disconnect",
                        subtitle = if (isFa) "توقف خودکار پس از جدا شدن هدفون" else "Automatically pause when unplugged",
                        checked = settings.pauseOnHeadphoneDisconnect,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdateSettings(settings.copy(pauseOnHeadphoneDisconnect = it))
                        },
                        testTag = "settings_headphone_toggle"
                    )

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    SettingsMintToggleRow(
                        title = if (isFa) "بازخورد لمسی" else "Haptic Feedback",
                        subtitle = if (isFa) "لرزش ظریف هنگام لمس کنترل‌ها" else "Subtle tactile response on controls",
                        checked = settings.hapticFeedbackEnabled,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdateSettings(settings.copy(hapticFeedbackEnabled = it))
                        },
                        testTag = "settings_haptic_toggle"
                    )
                }
            }

            // 4. Storage & Backup Card (Exact Image 3 — Zero Cloudflare section, pure Liquid Glass)
            item {
                SettingsGlassSection(
                    title = if (isFa) "حافظه و پشتیبان" else "Storage & Backup",
                    subtitle = if (isFa) "فایل پشتیبان (.JSON) و نگهداری کتابخانه" else "Backup files (.JSON) & library maintenance",
                    icon = Icons.Default.FolderOpen
                ) {
                    // Two Equal-Width Liquid Glass Export / Import Buttons (NO flat green or crimson fill)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsGlassPillButton(
                            icon = Icons.Default.UploadFile,
                            label = if (isFa) "ذخیره JSON" else "Export JSON",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val dateTag = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                exportJsonFileLauncher.launch("AuraMusic_Backup_$dateTag.json")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_export_json_btn")
                        )

                        SettingsGlassPillButton(
                            icon = Icons.Default.Download,
                            label = if (isFa) "بازیابی JSON" else "Import JSON",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                importJsonFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_import_json_btn")
                        )
                    }

                    // Inset Grouped Maintenance Rows
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White.copy(alpha = 0.04f))
                            .border(0.7.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
                    ) {
                        SettingsGroupedChevronRow(
                            icon = Icons.Default.Sync,
                            iconRotation = rescanRotation.value,
                            title = if (isFa) "اسکن مجدد کتابخانه" else "Rescan Library",
                            subtitle = if (isFa) "${allTracks.size} آهنگ" else "${allTracks.size} tracks",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isRescanningAnim = true
                                onRescanLibrary()
                            },
                            modifier = Modifier.testTag("settings_rescan_row")
                        )

                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.08f),
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )

                        SettingsGroupedChevronRow(
                            icon = Icons.Default.CleaningServices,
                            title = if (isFa) "یافتن فایل‌های تکراری" else "Find Duplicates",
                            subtitle = if (isFa) "بهینه‌سازی کتابخانه" else "Optimize duplicate tracks",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenDuplicatesReview()
                            },
                            modifier = Modifier.testTag("settings_duplicates_row")
                        )

                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.08f),
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )

                        // Clear Hidden Cache with Frosted Size Pill
                        SettingsGroupedChevronRow(
                            icon = Icons.Default.AutoDelete,
                            title = if (isFa) "پاک کردن حافظه پنهان" else "Clear Hidden Cache",
                            subtitle = null,
                            trailingBadge = formattedHiddenCacheSize,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                coroutineScope.launch {
                                    val freedBytes = withContext(Dispatchers.IO) {
                                        var freed = 0L
                                        val artDir = java.io.File(context.cacheDir, "aura_local_art_cache")
                                        if (artDir.exists()) {
                                            freed += artDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                                            artDir.deleteRecursively()
                                        }
                                        hiddenCacheBytes = context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                                        freed
                                    }
                                    val freedMb = String.format(Locale.US, "%.1f", freedBytes.toDouble() / (1024.0 * 1024.0))
                                    Toast.makeText(
                                        context,
                                        if (freedBytes > 0L) {
                                            if (isFa) "حافظه پنهان پاک شد ($freedMb مگابایت آزاد شد)"
                                            else "Cache cleared ($freedMb MB freed)"
                                        } else {
                                            if (isFa) "حافظه پنهان خالی است" else "Cache is already empty"
                                        },
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier.testTag("clear_hidden_cache_button")
                        )

                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.08f),
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )

                        // Destructive Crimson Row
                        SettingsGroupedChevronRow(
                            icon = Icons.Default.DeleteOutline,
                            iconTint = DestructiveIosRed,
                            title = if (isFa) "پاک کردن تاریخچه پخش و آمار Wrapped" else "Clear Playback History & Wrapped Stats",
                            titleColor = DestructiveIosRed,
                            subtitle = null,
                            showChevron = false,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showClearHistoryConfirm = true
                            },
                            modifier = Modifier.testTag("settings_clear_history_row")
                        )
                    }
                }
            }

            // 5. Languages & Support Card (Exact Image 3)
            item {
                SettingsGlassSection(
                    title = if (isFa) "زبان و پشتیبانی" else "Languages & Support",
                    subtitle = if (isFa) "زبان برنامه و ارسال بازخورد" else "App language & user feedback",
                    icon = Icons.Default.Language
                ) {
                    // Sliding Liquid Glass Segmented Control (English | فارسی)
                    SlidingGlassLanguageSegmentedControl(
                        selectedLanguage = settings.language,
                        onSelectLanguage = { targetLang ->
                            if (targetLang != settings.language) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdateSettings(settings.copy(language = targetLang))
                            }
                        }
                    )

                    // Feedback & Bug Report Inset Row
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.04f))
                            .border(0.7.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                    ) {
                        SettingsGroupedChevronRow(
                            icon = Icons.Default.MailOutline,
                            title = if (isFa) "بازخورد و گزارش خطا" else "Feedback & Bug Report",
                            subtitle = null,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showFeedbackDialog = true
                            },
                            modifier = Modifier.testTag("open_feedback_dialog_button")
                        )
                    }
                }
            }

            // 6. Minimal Centered Footer (Image 3)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Aura Music • v2.0",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (settings.developerModeEnabled) MintGlassDeep else Color.White.copy(alpha = 0.62f),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                devTapCount++
                                if (devTapCount >= 7) {
                                    val nextState = !settings.developerModeEnabled
                                    onUpdateSettings(settings.copy(developerModeEnabled = nextState))
                                    Toast.makeText(
                                        context,
                                        if (nextState) "Developer Telemetry HUD Enabled" else "Developer Mode Disabled",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    devTapCount = 0
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Floating iOS 26 Pull-Down Notification Banner ("Music Memory Flashback")
        MusicMemoryFlashbackBanner(
            visible = showFlashbackBanner,
            currentTrack = currentPlayingTrack,
            language = lang,
            customInsight = userProfile?.currentInsight,
            onTapPlay = {
                val target = currentPlayingTrack
                    ?: userProfile?.currentInsight?.trackTitle?.let { insightTitle ->
                        allTracks.firstOrNull { it.title.equals(insightTitle, ignoreCase = true) }
                    }
                    ?: allTracks.firstOrNull()
                if (target != null) {
                    onPlayTrack(target)
                }
                showFlashbackBanner = false
            },
            onDismiss = { showFlashbackBanner = false },
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    // Profile Emblem Picker Dialog (100% SF-style vectors, zero emojis)
    if (showAvatarPickerDialog) {
        val avatarKeys = listOf(
            "headphones", "music", "spark", "crown",
            "equalizer", "album", "wave", "bolt",
            "diamond", "moon", "mic", "star"
        )
        AlertDialog(
            onDismissRequest = { showAvatarPickerDialog = false },
            containerColor = Color(0xFF14151A),
            shape = RoundedCornerShape(26.dp),
            title = {
                Text(
                    if (isFa) "انتخاب نماد پروفایل" else "Choose Profile Emblem",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    avatarKeys.chunked(4).forEach { rowKeys ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            rowKeys.forEach { key ->
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .liquidGlass(
                                            shape = CircleShape,
                                            thickness = GlassThickness.THIN,
                                            tintColor = Color.White,
                                            tintAlpha = 0.08f,
                                            borderWidth = 0.9.dp,
                                            accentColor = Color.White.copy(alpha = 0.28f)
                                        )
                                        .iosTouchFlex(pressedScale = 0.88f)
                                        .clickable {
                                            UserProfileManager.setAvatarEmoji(context, key)
                                            showAvatarPickerDialog = false
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    ProfileEmblemVector(avatarKey = key, tint = Color.White, size = 22.dp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAvatarPickerDialog = false }) {
                    Text(if (isFa) "بستن" else "Close", color = TextSecondary)
                }
            }
        )
    }

    // Clear Playback History Confirmation Dialog
    if (showClearHistoryConfirm) {
        AlertDialog(
            onDismissRequest = { showClearHistoryConfirm = false },
            containerColor = Color(0xFF14151A),
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    if (isFa) "پاک‌سازی تاریخچه پخش" else "Clear Listening History",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (isFa)
                        "آیا مطمئن هستید که می‌خواهید تاریخچه شنیداری و آمار Wrapped را پاک کنید؟ آهنگ‌ها و پلی‌لیست‌های شما حذف نمی‌شوند."
                    else
                        "Are you sure you want to clear your playback history and Wrapped stats? Your songs and playlists will remain untouched.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearPlaybackHistory()
                        showClearHistoryConfirm = false
                        Toast.makeText(
                            context,
                            if (isFa) "تاریخچه پاک شد" else "History cleared",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DestructiveIosRed),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(if (isFa) "پاک کردن" else "Clear", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryConfirm = false }) {
                    Text(if (isFa) "انصراف" else "Cancel", color = TextSecondary)
                }
            }
        )
    }
}

/**
 * Custom iOS 26 Water-Drop Crossfade Duration Slider:
 * Translucent luminous water-droplet glass thumb that expands (1.28x) with specular catch-light while dragging.
 */
@Composable
private fun WaterDropCrossfadeSlider(
    seconds: Int,
    label: String,
    isFa: Boolean,
    onSecondsChange: (Int) -> Unit
) {
    var isDragging by remember { mutableStateOf(false) }
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    val normalized = (seconds.coerceIn(0, 12) / 12f)
    val animatedNorm by animateFloatAsState(
        targetValue = normalized,
        animationSpec = LiquidMotion.iosPill(),
        label = "crossfadeThumbPos"
    )
    val thumbScale by animateFloatAsState(
        targetValue = if (isDragging) 1.28f else 1.0f,
        animationSpec = LiquidMotion.iosTap(),
        label = "waterDropScale"
    )

    fun updateFromX(x: Float) {
        val ratio = (x / trackWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        onSecondsChange((ratio * 12f).roundToInt().coerceIn(0, 12))
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (seconds > 0) MintGlassDeep.copy(alpha = 0.16f)
                        else Color.White.copy(alpha = 0.08f)
                    )
                    .border(
                        0.7.dp,
                        if (seconds > 0) MintGlassAccent.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.14f),
                        RoundedCornerShape(50)
                    )
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (seconds == 0) {
                        if (isFa) "خاموش" else "Off"
                    } else {
                        "${seconds}s"
                    },
                    color = if (seconds > 0) MintGlassAccent else Color.White.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        updateFromX(offset.x)
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            updateFromX(offset.x)
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            updateFromX(change.position.x)
                        }
                    )
                }
                .testTag("settings_crossfade_slider"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val padX = 14.dp.toPx()
                val usableWidth = (size.width - padX * 2f).coerceAtLeast(1f)
                val centerY = size.height / 2f
                val trackHeight = 6.dp.toPx()
                val thumbX = padX + usableWidth * animatedNorm

                // Inactive dark glass track
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.14f),
                    topLeft = Offset(padX, centerY - trackHeight / 2f),
                    size = Size(usableWidth, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                )

                // Active luminous mint/silver gradient track
                val activeWidth = (thumbX - padX).coerceAtLeast(0f)
                if (activeWidth > 1f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                MintGlassDeep.copy(alpha = 0.75f),
                                MintGlassAccent,
                                Color.White.copy(alpha = 0.92f)
                            ),
                            startX = padX,
                            endX = thumbX.coerceAtLeast(padX + 2f)
                        ),
                        topLeft = Offset(padX, centerY - trackHeight / 2f),
                        size = Size(activeWidth, trackHeight),
                        cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                    )
                }

                // Subtle discrete second tick dots
                for (step in 0..12) {
                    val tx = padX + usableWidth * (step / 12f)
                    drawCircle(
                        color = if (step <= seconds) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.22f),
                        radius = 1.4.dp.toPx(),
                        center = Offset(tx, centerY)
                    )
                }

                // 3D Luminous Translucent Water-Droplet Thumb
                val baseRadius = 11.dp.toPx() * thumbScale
                // Soft ambient refraction halo
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            MintGlassAccent.copy(alpha = if (isDragging) 0.42f else 0.22f),
                            Color.Transparent
                        ),
                        center = Offset(thumbX, centerY),
                        radius = baseRadius * 2.1f
                    ),
                    radius = baseRadius * 2.1f,
                    center = Offset(thumbX, centerY)
                )

                // Glass droplet body
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.95f),
                            Color(0xFFE2FFF8).copy(alpha = 0.78f),
                            Color(0xFF9DEAE0).copy(alpha = 0.45f)
                        ),
                        center = Offset(thumbX - baseRadius * 0.25f, centerY - baseRadius * 0.25f),
                        radius = baseRadius * 1.25f
                    ),
                    radius = baseRadius,
                    center = Offset(thumbX, centerY)
                )

                // Crisp optical rim stroke
                drawCircle(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White,
                            Color.White.copy(alpha = 0.35f)
                        )
                    ),
                    radius = baseRadius,
                    center = Offset(thumbX, centerY),
                    style = Stroke(width = 1.3.dp.toPx())
                )

                // Inner specular highlight bead
                drawCircle(
                    color = Color.White.copy(alpha = 0.92f),
                    radius = baseRadius * 0.28f,
                    center = Offset(thumbX - baseRadius * 0.30f, centerY - baseRadius * 0.30f)
                )
            }
        }
    }
}

/**
 * iOS 26 Glowing Mint-Glass Stretching Spring Switch (Image 2).
 */
@Composable
private fun MintGlassSpringSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val thumbProgress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = LiquidMotion.iosPill(),
        label = "mintSwitchProgress"
    )
    // Mid-flight pill stretch for liquid feel
    val midFlightStretch = (1f - kotlin.math.abs(thumbProgress - 0.5f) * 2f).coerceIn(0f, 1f)
    val knobWidth = (22f + midFlightStretch * 5.5f).dp

    Box(
        modifier = modifier
            .width(52.dp)
            .height(30.dp)
            .clip(RoundedCornerShape(50))
            .background(
                if (checked) {
                    Brush.horizontalGradient(
                        listOf(
                            MintGlassDeep.copy(alpha = 0.72f),
                            MintGlassAccent.copy(alpha = 0.85f)
                        )
                    )
                } else {
                    Brush.horizontalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.14f),
                            Color.White.copy(alpha = 0.08f)
                        )
                    )
                }
            )
            .border(
                width = 0.9.dp,
                color = if (checked) MintGlassAccent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.22f),
                shape = RoundedCornerShape(50)
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onCheckedChange(!checked) }
            )
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val travelDp = 46.dp - knobWidth
        Box(
            modifier = Modifier
                .offset(x = travelDp * thumbProgress)
                .width(knobWidth)
                .height(24.dp)
                .shadow(
                    elevation = 6.dp,
                    shape = RoundedCornerShape(50),
                    ambientColor = Color.Black.copy(alpha = 0.45f)
                )
                .clip(RoundedCornerShape(50))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White,
                            Color(0xFFEAF7F5)
                        )
                    )
                )
                .border(0.6.dp, Color.White, RoundedCornerShape(50))
        )
    }
}

@Composable
private fun SettingsMintToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = TextSecondary,
                fontSize = 12.sp
            )
        }
        MintGlassSpringSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

/**
 * Sliding Liquid Glass Segmented Control (English | فارسی) — Image 3.
 */
@Composable
private fun SlidingGlassLanguageSegmentedControl(
    selectedLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit
) {
    val selectedIndex = if (selectedLanguage == AppLanguage.ENGLISH) 0 else 1

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.85.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
            .padding(4.dp)
            .testTag("settings_language_segmented")
    ) {
        val slotWidth = maxWidth / 2
        val pillOffset by animateDpAsState(
            targetValue = slotWidth * selectedIndex,
            animationSpec = LiquidMotion.iosPill(),
            label = "langGlassPillOffset"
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
                            Color.White.copy(alpha = 0.55f),
                            Color.White.copy(alpha = 0.16f)
                        )
                    ),
                    shape = RoundedCornerShape(18.dp)
                )
        )

        Row(modifier = Modifier.fillMaxSize()) {
            val options = listOf(AppLanguage.ENGLISH to "English", AppLanguage.PERSIAN to "فارسی")
            options.forEach { (langOption, label) ->
                val active = selectedLanguage == langOption
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelectLanguage(langOption) }
                        )
                        .testTag("settings_lang_${langOption.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) Color.White else Color.White.copy(alpha = 0.58f),
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 13.5.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsGlassPillButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(46.dp)
            .liquidGlass(
                shape = RoundedCornerShape(16.dp),
                thickness = GlassThickness.THIN,
                tintColor = Color.White,
                tintAlpha = 0.08f,
                borderWidth = 0.9.dp,
                accentColor = Color.White.copy(alpha = 0.28f)
            )
            .iosTouchFlex(pressedScale = 0.96f, glowColor = Color.White, glowAlpha = 0.26f)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = label,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsGroupedChevronRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color = Color.White.copy(alpha = 0.84f),
    titleColor: Color = Color.White,
    iconRotation: Float = 0f,
    trailingBadge: String? = null,
    showChevron: Boolean = true
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .iosTouchFlex(pressedScale = 0.985f, glowColor = Color.White, glowAlpha = 0.16f)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier
                .size(20.dp)
                .rotate(iconRotation)
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = titleColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    color = TextSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (!trailingBadge.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = trailingBadge,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.42f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ProfileEmblemVector(
    avatarKey: String,
    tint: Color,
    size: Dp
) {
    val icon: ImageVector = when (avatarKey) {
        "headphones" -> Icons.Default.Headphones
        "music" -> Icons.Default.MusicNote
        "spark" -> Icons.Default.AutoAwesome
        "crown" -> Icons.Default.WorkspacePremium
        "equalizer" -> Icons.Default.GraphicEq
        "album" -> Icons.Default.Album
        "wave" -> Icons.Default.Waves
        "bolt" -> Icons.Default.Bolt
        "diamond" -> Icons.Default.Diamond
        "moon" -> Icons.Default.DarkMode
        "mic" -> Icons.Default.Mic
        "star" -> Icons.Default.Star
        else -> Icons.Default.Headphones
    }
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(size)
    )
}

@Composable
private fun AudiophileProfileDashboardCard(
    profile: UserProfileData?,
    totalLibraryTracks: Int,
    totalFavorites: Int,
    isFa: Boolean,
    onEditAvatar: () -> Unit,
    onReplayFlashback: () -> Unit
) {
    val joinDays = profile?.joinDays ?: 1
    val totalStreams = profile?.totalTracksPlayed ?: 0
    val totalHours = profile?.totalListeningHours ?: 0f

    val animSongs by animateIntAsState(
        targetValue = totalLibraryTracks,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "profileSongsCount"
    )
    val animLiked by animateIntAsState(
        targetValue = totalFavorites,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "profileLikedCount"
    )
    val animStreams by animateIntAsState(
        targetValue = totalStreams,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "profileStreamsCount"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                shape = RoundedCornerShape(24.dp),
                thickness = GlassThickness.REGULAR,
                tintColor = Color(0xFF0E0F14),
                tintAlpha = 0.28f,
                borderWidth = 0.95.dp,
                accentColor = Color.White.copy(alpha = 0.24f)
            )
            .padding(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .liquidGlass(
                            shape = CircleShape,
                            thickness = GlassThickness.THIN,
                            tintColor = Color.White,
                            tintAlpha = 0.10f,
                            borderWidth = 1.dp,
                            accentColor = Color.White.copy(alpha = 0.36f)
                        )
                        .iosTouchFlex(pressedScale = 0.90f)
                        .clickable { onEditAvatar() },
                    contentAlignment = Alignment.Center
                ) {
                    ProfileEmblemVector(
                        avatarKey = profile?.avatarEmoji ?: "headphones",
                        tint = Color.White,
                        size = 24.dp
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isFa) "شنونده آئورا" else "Aura Listener",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 17.5.sp
                        )
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isFa) "همراه از $joinDays روز پیش" else "$joinDays days with Aura",
                        color = TextSecondary,
                        fontSize = 12.5.sp
                    )
                }

                // Subtle Flashback Replay Orb
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.7.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .iosTouchFlex(pressedScale = 0.88f)
                        .clickable { onReplayFlashback() },
                    contentAlignment = Alignment.Center
                ) {
                    AppleHeartPulseIcon(
                        tint = Color.White.copy(alpha = 0.85f),
                        size = 17.dp
                    )
                }
            }

            // 4 Tabular Metrics with Subtle Vertical Hairlines (Image 2)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(0.65.dp, Color.White.copy(alpha = 0.11f), RoundedCornerShape(16.dp))
                    .padding(vertical = 12.dp, horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProfileStatColumn(
                    value = "$animSongs",
                    label = if (isFa) "آهنگ‌ها" else "Songs",
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                VerticalHairline()
                ProfileStatColumn(
                    value = "$animLiked",
                    label = if (isFa) "پسندها" else "Liked",
                    color = MintGlassAccent,
                    modifier = Modifier.weight(1f)
                )
                VerticalHairline()
                ProfileStatColumn(
                    value = "$animStreams",
                    label = if (isFa) "پخش‌ها" else "Streams",
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                VerticalHairline()
                ProfileStatColumn(
                    value = String.format(Locale.US, "%.1fh", totalHours),
                    label = if (isFa) "ساعت" else "Hours",
                    color = MintGlassAccent,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun VerticalHairline() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(26.dp)
            .background(Color.White.copy(alpha = 0.10f))
    )
}

@Composable
private fun ProfileStatColumn(
    value: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                color = color,
                fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp,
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
private fun SettingsGlassSection(
    title: String,
    subtitle: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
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
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color.White.copy(alpha = 0.09f))
                        .border(0.7.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 15.5.sp
                        )
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            content()
        }
    }
}

@Composable
private fun SettingsActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .liquidGlass(
                shape = RoundedCornerShape(16.dp),
                thickness = GlassThickness.THIN,
                tintColor = Color.White,
                tintAlpha = 0.06f,
                borderWidth = 0.8.dp,
                accentColor = Color.White.copy(alpha = 0.20f)
            )
            .iosTouchFlex(pressedScale = 0.96f, glowColor = Color.White, glowAlpha = 0.22f)
            .clickable(onClick = onClick)
            .padding(13.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = TextSecondary,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
