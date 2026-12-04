package com.example.ui.components

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AmbientPalette
import com.example.audio.AudioOutputCategory
import com.example.audio.AudioOutputDeviceOption
import com.example.data.model.AppLanguage
import com.example.ui.theme.AppleMusicCrimson
import com.example.ui.theme.GlassThickness
import com.example.ui.theme.LiquidMotion
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.liquidGlass
import com.example.ui.viewmodel.MusicPlayerViewModel

/**
 * iOS 26 Dynamic Island Live Activity HUD (Top Center, ZERO EMOJIS):
 * Springs out from the top center status area with bouncy physics, pure OLED glass rim,
 * and crisp Apple SF-style vector glyphs.
 */
@Composable
fun DynamicIslandToastHost(
    toast: MusicPlayerViewModel.DynamicIslandToast?,
    accentColor: Color,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 8.dp, start = 20.dp, end = 20.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedVisibility(
            visible = toast != null,
            enter = slideInVertically(
                initialOffsetY = { -it * 2 },
                animationSpec = LiquidMotion.bouncy()
            ) + scaleIn(
                initialScale = 0.72f,
                animationSpec = LiquidMotion.bouncy()
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                targetOffsetY = { -it * 2 },
                animationSpec = LiquidMotion.snappy()
            ) + scaleOut(
                targetScale = 0.80f,
                animationSpec = tween(180)
            ) + fadeOut(tween(160))
        ) {
            val current = toast ?: return@AnimatedVisibility
            val resolvedAccent = if (current.isAccent) accentColor else AppleMusicCrimson

            Row(
                modifier = Modifier
                    .widthIn(min = 190.dp, max = 340.dp)
                    .shadow(
                        elevation = 22.dp,
                        shape = RoundedCornerShape(50),
                        ambientColor = resolvedAccent.copy(alpha = 0.35f),
                        spotColor = Color.Black.copy(alpha = 0.85f)
                    )
                    .liquidGlass(
                        shape = RoundedCornerShape(50),
                        thickness = GlassThickness.THICK,
                        tintColor = if (current.isAccent) resolvedAccent else Color(0xFF0D0D10),
                        tintAlpha = if (current.isAccent) 0.22f else 0.08f,
                        borderWidth = 1.dp,
                        accentColor = if (current.isAccent) resolvedAccent else Color.White.copy(alpha = 0.35f)
                    )
                    .clickable { onDismiss() }
                    .padding(horizontal = 14.dp, vertical = 9.dp)
                    .testTag("dynamic_island_toast"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(resolvedAccent.copy(alpha = 0.20f)),
                    contentAlignment = Alignment.Center
                ) {
                    DynamicIslandVectorGlyph(
                        hint = current.emoji,
                        tint = if (current.isAccent) Color.White else resolvedAccent
                    )
                }

                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = current.title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!current.subtitle.isNullOrBlank()) {
                        Text(
                            text = current.subtitle,
                            color = Color.White.copy(alpha = 0.70f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DynamicIslandVectorGlyph(hint: String, tint: Color) {
    when {
        hint.contains("🎧") || hint.contains("🔊") || hint.equals("audio", true) -> {
            AppleAirPlayOutputIcon(isActive = true, isPlaying = true, tint = tint, size = 16.dp)
        }
        hint.contains("❤️") || hint.contains("🤍") || hint.equals("star", true) -> {
            AppleStarFavoriteIcon(isFavorite = !hint.contains("🤍"), activeTint = tint, inactiveTint = tint, size = 15.dp)
        }
        hint.contains("♾") || hint.equals("automix", true) -> {
            AppleAutoMixInfinityIcon(tint = tint, size = 16.dp)
        }
        hint.contains("📑") || hint.contains("💿") || hint.equals("queue", true) -> {
            AppleUpNextQueueIcon(tint = tint, size = 15.dp)
        }
        hint.contains("🌙") || hint.equals("sleep", true) -> {
            AppleSleepMoonIcon(tint = tint, size = 15.dp)
        }
        else -> {
            AppleSongsNoteIcon(tint = tint, size = 15.dp)
        }
    }
}

/**
 * Live 3-bar organic animated equalizer indicator for active track thumbnails & audio outputs.
 * Smoothly collapses to low resting bars when paused.
 */
@Composable
fun LiveEqualizerBars(
    isPlaying: Boolean,
    color: Color = AppleMusicCrimson,
    modifier: Modifier = Modifier.size(width = 16.dp, height = 14.dp)
) {
    val infinite = rememberInfiniteTransition(label = "liveEqBars")
    val bar1Raw by infinite.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eqBar1"
    )
    val bar2Raw by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 310, delayMillis = 90, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eqBar2"
    )
    val bar3Raw by infinite.animateFloat(
        initialValue = 0.20f,
        targetValue = 0.90f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 370, delayMillis = 160, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eqBar3"
    )

    val activeFactor by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.12f,
        animationSpec = LiquidMotion.snappy(),
        label = "eqActiveFactor"
    )

    Canvas(modifier = modifier) {
        val barCount = 3
        val gap = size.width * 0.16f
        val barWidth = (size.width - gap * (barCount - 1)) / barCount
        val heights = listOf(bar1Raw, bar2Raw, bar3Raw)
        heights.forEachIndexed { idx, rawH ->
            val effectiveH = (size.height * (0.20f + rawH * 0.80f * activeFactor)).coerceIn(2.dp.toPx(), size.height)
            val x = idx * (barWidth + gap)
            val y = size.height - effectiveH
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barWidth, effectiveH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

/**
 * Tactile Apple Spring Press Button with scale 0.86 press-down + specular glass flash.
 */
@Composable
fun LiquidGlassSpringIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tintColor: Color = Color.Transparent,
    isActive: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.86f else 1.0f,
        animationSpec = LiquidMotion.snappy(),
        label = "liquidBtnScale"
    )

    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .clip(CircleShape)
            .background(
                when {
                    isPressed -> Color.White.copy(alpha = 0.22f)
                    isActive && tintColor != Color.Transparent -> tintColor.copy(alpha = 0.24f)
                    else -> Color.White.copy(alpha = 0.10f)
                }
            )
            .border(
                width = 0.85.dp,
                color = if (isActive && tintColor != Color.Transparent) {
                    tintColor.copy(alpha = 0.55f)
                } else {
                    Color.White.copy(alpha = 0.18f)
                },
                shape = CircleShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * Authentic iOS 26 Spring Toggle Switch:
 * Thumb stretches horizontally slightly while transitioning and snaps smoothly with SPRING_SNAPPY.
 */
@Composable
fun AppleIosSpringSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accentColor: Color = Color(0xFF30D158),
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val trackColor by animateColorAsState(
        targetValue = if (checked) accentColor else Color.White.copy(alpha = 0.16f),
        animationSpec = tween(220),
        label = "iosSwitchTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 21.dp else 3.dp,
        animationSpec = LiquidMotion.snappy(),
        label = "iosSwitchOffset"
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (isPressed) 29.dp else 24.dp,
        animationSpec = LiquidMotion.snappy(),
        label = "iosSwitchStretch"
    )

    Box(
        modifier = modifier
            .width(50.dp)
            .height(30.dp)
            .clip(RoundedCornerShape(50))
            .background(trackColor)
            .border(
                width = 0.7.dp,
                color = if (checked) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(50)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = if (isPressed && checked) thumbOffset - 5.dp else thumbOffset)
                .width(thumbWidth)
                .height(24.dp)
                .shadow(4.dp, RoundedCornerShape(50))
                .clip(RoundedCornerShape(50))
                .background(Color.White)
        )
    }
}

/**
 * iOS 26 Pure Liquid Audio Output & Bluetooth Routing Sheet (ZERO EMOJIS):
 * - Real Android AudioManager output devices
 * - Concentric pulsing acoustic soundwave rings around active AirPlay/Audio header
 * - Live 3-bar equalizer next to active output + direct Bluetooth Settings shortcut
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioOutputRoutingSheet(
    devices: List<AudioOutputDeviceOption>,
    isPlaying: Boolean,
    palette: AmbientPalette,
    lang: AppLanguage,
    onRefreshDevices: () -> Unit,
    onSelectDevice: (AudioOutputDeviceOption) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isFa = lang == AppLanguage.PERSIAN
    val accent = AppleMusicCrimson

    LaunchedEffect(Unit) {
        onRefreshDevices()
    }

    val waveTransition = rememberInfiniteTransition(label = "acousticWaves")
    val wavePhase by waveTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.Transparent,
        scrimColor = Color.Black.copy(alpha = 0.78f),
        dragHandle = null,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .navigationBarsPadding()
                .liquidGlass(
                    shape = RoundedCornerShape(28.dp),
                    thickness = GlassThickness.THICK,
                    tintColor = if (palette.isMonochrome) accent else palette.primary,
                    tintAlpha = 0.20f,
                    borderWidth = 1.dp,
                    accentColor = accent
                )
                .padding(20.dp)
                .testTag("audio_output_routing_sheet")
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.35f))
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Concentric Acoustic Wave Ring Header
                Box(
                    modifier = Modifier.size(92.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val maxR = size.minDimension / 2f
                        for (ring in 0..2) {
                            val p = (wavePhase + ring * 0.33f) % 1f
                            val radius = maxR * (0.34f + p * 0.66f)
                            val alpha = ((1f - p) * if (isPlaying) 0.55f else 0.22f).coerceIn(0f, 1f)
                            drawCircle(
                                color = accent.copy(alpha = alpha),
                                radius = radius,
                                center = Offset(cx, cy),
                                style = Stroke(width = 1.4.dp.toPx())
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        accent.copy(alpha = 0.35f),
                                        Color(0xFF14141A)
                                    )
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.32f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        AppleAirPlayOutputIcon(
                            isActive = true,
                            isPlaying = isPlaying,
                            tint = Color.White,
                            size = 26.dp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = if (isFa) "خروجی صدا و بلوتوث" else "Audio Output & AirPlay",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = if (isFa) "اسپیکرها و هدفون‌های متصل به گوشی" else "Connected speakers & wireless audio",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                )

                Spacer(modifier = Modifier.height(16.dp))

                val activeList = devices.ifEmpty {
                    listOf(
                        AudioOutputDeviceOption(
                            id = -1,
                            name = if (isFa) "اسپیکر گوشی" else "Phone Speaker",
                            category = AudioOutputCategory.SPEAKER,
                            isActive = true
                        )
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeList.forEach { device ->
                        val deviceIcon = when (device.category) {
                            AudioOutputCategory.AIRPODS -> Icons.Default.Headphones
                            AudioOutputCategory.BLUETOOTH -> Icons.Default.Bluetooth
                            AudioOutputCategory.WIRED_HEADPHONES -> Icons.Default.Headphones
                            AudioOutputCategory.USB_AUDIO -> Icons.Default.Usb
                            AudioOutputCategory.SPEAKER -> Icons.Default.PhoneAndroid
                        }
                        val categoryLabel = when (device.category) {
                            AudioOutputCategory.AIRPODS -> if (isFa) "ایرپاد / هدفون بی‌سیم" else "AirPods / Wireless"
                            AudioOutputCategory.BLUETOOTH -> if (isFa) "بلوتوث بی‌سیم" else "Wireless Bluetooth"
                            AudioOutputCategory.WIRED_HEADPHONES -> if (isFa) "هدفون سیمی" else "Wired Headphones"
                            AudioOutputCategory.USB_AUDIO -> if (isFa) "صدای USB-C" else "USB-C DAC Audio"
                            AudioOutputCategory.SPEAKER -> if (isFa) "بلندگوی دستگاه" else "Device Speaker"
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(
                                    shape = RoundedCornerShape(16.dp),
                                    thickness = if (device.isActive) GlassThickness.REGULAR else GlassThickness.THIN,
                                    tintColor = if (device.isActive) accent else Color.Transparent,
                                    tintAlpha = if (device.isActive) 0.26f else 0.04f,
                                    borderWidth = if (device.isActive) 1.dp else 0.7.dp,
                                    accentColor = if (device.isActive) accent else Color.White.copy(alpha = 0.2f)
                                )
                                .clickable { onSelectDevice(device) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (device.isActive) accent.copy(alpha = 0.22f)
                                        else Color.White.copy(alpha = 0.08f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = deviceIcon,
                                    contentDescription = categoryLabel,
                                    tint = if (device.isActive) accent else Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = device.name,
                                    color = Color.White,
                                    fontWeight = if (device.isActive) FontWeight.Bold else FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = categoryLabel,
                                    color = Color.White.copy(alpha = 0.62f),
                                    fontSize = 11.5.sp
                                )
                            }

                            if (device.isActive) {
                                LiveEqualizerBars(
                                    isPlaying = isPlaying,
                                    color = accent,
                                    modifier = Modifier
                                        .padding(end = 10.dp)
                                        .size(width = 16.dp, height = 14.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Active",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = onRefreshDevices,
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isFa) "بروزرسانی" else "Refresh",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            try {
                                val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            } catch (_: Exception) {}
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = accent.copy(alpha = 0.22f),
                        modifier = Modifier
                            .weight(1.4f)
                            .height(44.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bluetooth,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isFa) "تنظیمات بلوتوث" else "Bluetooth Settings",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
