package com.example.ui.theme

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.AppTheme

/**
 * Apple iOS 26 Precision Liquid Glass Spring Motion Language
 * Calibrated directly to UISpringTimingParameters presets:
 * - iosTap / snappy: instant tactile response with micro-elastic settle (stiffness 580)
 * - iosSheet / fluid: silky Apple Action Sheet & Modal rise with zero ugly overshoot (stiffness 360)
 * - iosPill / bouncy: sliding glass pills, segmented toggles, switches, water-drop thumb (stiffness 460)
 * - gentle / iosGlowEasing: ambient color crossfades & optical backdrop ramps
 */
object LiquidMotion {
    val iosGlowEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    fun <T> iosTap(): SpringSpec<T> = spring(
        dampingRatio = 0.72f,
        stiffness = 580f
    )

    fun <T> iosSheet(): SpringSpec<T> = spring(
        dampingRatio = 0.88f,
        stiffness = 360f
    )

    fun <T> iosPill(): SpringSpec<T> = spring(
        dampingRatio = 0.74f,
        stiffness = 460f
    )

    fun <T> snappy(): SpringSpec<T> = spring(
        dampingRatio = 0.75f,
        stiffness = 560f
    )

    fun <T> fluid(): SpringSpec<T> = spring(
        dampingRatio = 0.86f,
        stiffness = 350f
    )

    fun <T> bouncy(): SpringSpec<T> = spring(
        dampingRatio = 0.64f,
        stiffness = 440f
    )

    fun <T> gentle(): SpringSpec<T> = spring(
        dampingRatio = 0.90f,
        stiffness = 210f
    )
}

/**
 * Hardware tilt observer (uses standard TYPE_ACCELEROMETER, zero permissions required)
 * for live 3D holographic foil shimmer and zero-gravity levitation parallax.
 */
object HardwareGyroscopeManager : SensorEventListener {
    var roll by mutableFloatStateOf(0f)
        private set
    var pitch by mutableFloatStateOf(0f)
        private set

    private var sensorManager: SensorManager? = null
    private var refCount = 0

    fun acquire(context: Context) {
        refCount++
        if (refCount == 1) {
            try {
                val sm = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
                sensorManager = sm
                val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                if (accel != null) {
                    sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI)
                }
            } catch (_: Exception) {
            }
        }
    }

    fun release() {
        refCount = (refCount - 1).coerceAtLeast(0)
        if (refCount == 0) {
            try {
                sensorManager?.unregisterListener(this)
            } catch (_: Exception) {
            }
            sensorManager = null
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val values = event?.values ?: return
        if (values.size >= 3) {
            // Smooth low-pass normalized roll (-1..1) and pitch (-1..1)
            val targetRoll = (-values[0] / 9.81f).coerceIn(-1f, 1f)
            val targetPitch = ((values[1] - 4.5f) / 9.81f).coerceIn(-1f, 1f)
            roll = roll * 0.82f + targetRoll * 0.18f
            pitch = pitch * 0.82f + targetPitch * 0.18f
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

@Composable
fun rememberGyroscopeSensorActive() {
    val context = LocalContext.current
    DisposableEffect(context) {
        HardwareGyroscopeManager.acquire(context)
        onDispose { HardwareGyroscopeManager.release() }
    }
}

@Composable
fun rememberGyroscopeTilt(): Pair<Float, Float> {
    rememberGyroscopeSensorActive()
    return HardwareGyroscopeManager.roll to HardwareGyroscopeManager.pitch
}

/**
 * Signature iOS 26 "Touch-Flex & Optical Illumination" Modifier:
 * - Soft elastic flex on pointer down (`scale: 0.965` for cards/buttons, `0.90` for small orbs)
 * - Radial touch-point specular bloom anchored directly at pointer coordinates (opacity 0 -> 0.30)
 * - Rim catch-light brightens smoothly on press with interruptible `IOS_TAP_SPRING` rebound
 */
fun Modifier.iosTouchFlex(
    pressedScale: Float = 0.965f,
    glowColor: Color = Color.White,
    glowAlpha: Float = 0.28f,
    enabled: Boolean = true
): Modifier = composed {
    if (!enabled) return@composed this
    var isPressed by remember { mutableStateOf(false) }
    var touchOffset by remember { mutableStateOf(Offset.Unspecified) }

    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = LiquidMotion.iosTap(),
        label = "iosTouchFlexScale"
    )
    val bloom by animateFloatAsState(
        targetValue = if (isPressed) glowAlpha else 0f,
        animationSpec = LiquidMotion.iosTap(),
        label = "iosTouchFlexBloom"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled) {
            awaitPointerEventScope {
                while (true) {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    touchOffset = down.position
                    waitForUpOrCancellation()
                    isPressed = false
                }
            }
        }
        .drawWithContent {
            drawContent()
            if (bloom > 0.008f) {
                val center = if (touchOffset != Offset.Unspecified) {
                    touchOffset
                } else {
                    Offset(size.width / 2f, size.height / 2f)
                }
                val radius = (size.maxDimension * 0.72f).coerceAtLeast(36f)
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = bloom),
                            glowColor.copy(alpha = bloom * 0.32f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    )
                )
            }
        }
}

val LocalAppTheme = compositionLocalOf { AppTheme.PURE_LIQUID_GLASS }

enum class GlassThickness {
    THIN,
    REGULAR,
    THICK
}

data class LiquidGlassSpec(
    val surfaceGradient: Brush,
    val borderGradient: Brush,
    val shadowElevation: Dp,
    val shadowColor: Color,
    val specularReflectionAlpha: Float = 0.34f
)

object LiquidGlassDesign {
    fun getSpec(
        thickness: GlassThickness,
        accentColor: Color = AppleMusicCrimson,
        theme: AppTheme = AppTheme.PURE_LIQUID_GLASS
    ): LiquidGlassSpec {
        return when (thickness) {
            GlassThickness.THIN -> LiquidGlassSpec(
                surfaceGradient = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.11f),
                        Color(0xA60D0D10)
                    )
                ),
                borderGradient = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.38f),
                        Color.White.copy(alpha = 0.10f)
                    )
                ),
                shadowElevation = 6.dp,
                shadowColor = Color.Black.copy(alpha = 0.45f),
                specularReflectionAlpha = 0.28f
            )
            GlassThickness.REGULAR -> LiquidGlassSpec(
                surfaceGradient = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color(0xC8101014)
                    )
                ),
                borderGradient = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.50f),
                        Color.White.copy(alpha = 0.16f),
                        accentColor.copy(alpha = 0.18f),
                        Color.White.copy(alpha = 0.10f)
                    )
                ),
                shadowElevation = 12.dp,
                shadowColor = Color.Black.copy(alpha = 0.55f),
                specularReflectionAlpha = 0.36f
            )
            GlassThickness.THICK -> LiquidGlassSpec(
                surfaceGradient = Brush.linearGradient(
                    listOf(
                        Color(0xE01A1A20),
                        Color(0xEB0B0B0F)
                    )
                ),
                borderGradient = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.54f),
                        Color.White.copy(alpha = 0.18f),
                        accentColor.copy(alpha = 0.22f),
                        Color.White.copy(alpha = 0.12f)
                    )
                ),
                shadowElevation = 20.dp,
                shadowColor = Color.Black.copy(alpha = 0.65f),
                specularReflectionAlpha = 0.42f
            )
        }
    }
}

/**
 * Apple Music "Pure Liquid" (iOS 26) Optical Glass Modifier:
 * - Translucent diagonal liquid gradient over deep OLED obsidian base
 * - Top 1px bright specular catch-light (0.52 alpha) + soft bottom bounce rim (0.10 alpha)
 * - Subtle refractive chromatic hairline border — zero allocations per frame via drawWithCache
 */
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(18.dp),
    thickness: GlassThickness = GlassThickness.REGULAR,
    tintColor: Color = Color.Transparent,
    tintAlpha: Float = 0.14f,
    borderWidth: Dp = 1.dp,
    appTheme: AppTheme? = null,
    accentColor: Color = tintColor,
    secondaryAccent: Color = Color.White
): Modifier = composed {
    val topAlpha = when (thickness) {
        GlassThickness.THIN -> 0.52f
        GlassThickness.REGULAR -> 0.68f
        GlassThickness.THICK -> 0.84f
    }
    val bottomAlpha = when (thickness) {
        GlassThickness.THIN -> 0.44f
        GlassThickness.REGULAR -> 0.62f
        GlassThickness.THICK -> 0.88f
    }

    val baseTop = Color(0xFF1D1D23)
    val baseBottom = Color(0xFF0A0A0D)

    val resolvedTop = remember(tintColor, tintAlpha, topAlpha) {
        val mixed = if (tintColor != Color.Transparent && tintColor != Color.Unspecified && tintAlpha > 0.01f) {
            lerp(baseTop, tintColor.copy(alpha = 1f), (tintAlpha * 0.44f).coerceIn(0.04f, 0.28f))
        } else {
            baseTop
        }
        mixed.copy(alpha = topAlpha)
    }

    val resolvedBottom = remember(tintColor, tintAlpha, bottomAlpha) {
        val mixed = if (tintColor != Color.Transparent && tintColor != Color.Unspecified && tintAlpha > 0.01f) {
            lerp(baseBottom, tintColor.copy(alpha = 1f), (tintAlpha * 0.20f).coerceIn(0.02f, 0.14f))
        } else {
            baseBottom
        }
        mixed.copy(alpha = bottomAlpha)
    }

    val specularStrength = when (thickness) {
        GlassThickness.THIN -> 0.36f
        GlassThickness.REGULAR -> 0.48f
        GlassThickness.THICK -> 0.58f
    }

    val chromaticEdge = remember(accentColor) {
        if (accentColor != Color.Transparent && accentColor != Color.Unspecified) {
            accentColor.copy(alpha = 0.30f)
        } else {
            Color.White.copy(alpha = 0.20f)
        }
    }

    this
        .clip(shape)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val outlinePath = Path().apply {
                when (outline) {
                    is Outline.Generic -> addPath(outline.path)
                    is Outline.Rounded -> addRoundRect(outline.roundRect)
                    is Outline.Rectangle -> addRect(outline.rect)
                }
            }
            val surfaceBrush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to resolvedTop,
                    0.50f to lerp(resolvedTop, resolvedBottom, 0.55f),
                    1.0f to resolvedBottom
                ),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height)
            )
            // Layer 1 overhead liquid specular sheen
            val sheenBrush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = specularStrength * 0.34f),
                    0.18f to Color.White.copy(alpha = specularStrength * 0.09f),
                    0.75f to Color.Transparent,
                    1.0f to Color.White.copy(alpha = 0.06f)
                ),
                startY = 0f,
                endY = size.height.coerceAtLeast(1f)
            )
            // Crisp specular rim catch-light (bright top-left edge, chromatic mid, delicate bottom edge)
            val rimBrush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = specularStrength),
                    0.35f to Color.White.copy(alpha = 0.20f),
                    0.70f to chromaticEdge,
                    1.0f to Color.White.copy(alpha = 0.14f)
                ),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height)
            )
            val strokePx = borderWidth.coerceIn(0.6.dp, 1.6.dp).toPx()

            onDrawWithContent {
                drawPath(path = outlinePath, brush = surfaceBrush)
                drawPath(path = outlinePath, brush = sheenBrush)
                drawContent()
                if (strokePx > 0f) {
                    drawPath(
                        path = outlinePath,
                        brush = rimBrush,
                        style = Stroke(width = strokePx)
                    )
                }
            }
        }
}

@Composable
fun Modifier.premiumTrackGlowingBorder(
    primaryColor: Color = AppleMusicCrimson,
    secondaryColor: Color = AppleMusicRose,
    isPlaying: Boolean = false,
    cornerRadius: Dp = 16.dp,
    borderWidth: Dp = if (isPlaying) 1.dp else 0.75.dp
): Modifier = composed {
    this.liquidGlass(
        shape = RoundedCornerShape(cornerRadius),
        thickness = if (isPlaying) GlassThickness.REGULAR else GlassThickness.THIN,
        tintColor = if (isPlaying) primaryColor else Color.Transparent,
        tintAlpha = if (isPlaying) 0.24f else 0.05f,
        borderWidth = borderWidth,
        accentColor = if (isPlaying) primaryColor else Color.White.copy(alpha = 0.20f),
        secondaryAccent = secondaryColor
    )
}
