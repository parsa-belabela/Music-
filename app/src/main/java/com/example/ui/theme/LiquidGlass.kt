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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.model.AppTheme

/**
 * macOS / iOS Liquid Glass Spring Motion Language:
 * Natural organic springs (stiffness 320–400, damping ~0.80) for fluid tactile feedback
 * and silky sheet/pill transitions without mechanical snapping.
 */
object LiquidMotion {
    val iosGlowEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    fun <T> iosTap(): SpringSpec<T> = spring(
        dampingRatio = 0.78f,
        stiffness = 400f
    )

    fun <T> iosSheet(): SpringSpec<T> = spring(
        dampingRatio = 0.84f,
        stiffness = 340f
    )

    fun <T> iosPill(): SpringSpec<T> = spring(
        dampingRatio = 0.80f,
        stiffness = 380f
    )

    fun <T> snappy(): SpringSpec<T> = spring(
        dampingRatio = 0.78f,
        stiffness = 400f
    )

    fun <T> fluid(): SpringSpec<T> = spring(
        dampingRatio = 0.82f,
        stiffness = 340f
    )

    fun <T> bouncy(): SpringSpec<T> = spring(
        dampingRatio = 0.72f,
        stiffness = 380f
    )

    fun <T> gentle(): SpringSpec<T> = spring(
        dampingRatio = 0.88f,
        stiffness = 240f
    )
}

/**
 * Hardware tilt observer (uses standard TYPE_ACCELEROMETER, zero permissions required)
 * for subtle specular light shifts.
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
 * Tactile macOS/iOS Press-Down Scale (0.95..0.97) + Pointer-Anchored Specular Bloom.
 */
fun Modifier.iosTouchFlex(
    pressedScale: Float = 0.96f,
    glowColor: Color = Color.White,
    glowAlpha: Float = 0.22f,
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
                            glowColor.copy(alpha = bloom * 0.30f),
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
    val specularReflectionAlpha: Float = 0.32f
)

object LiquidGlassDesign {
    fun getSpec(
        thickness: GlassThickness,
        accentColor: Color = Color.White,
        theme: AppTheme = AppTheme.PURE_LIQUID_GLASS
    ): LiquidGlassSpec {
        return when (thickness) {
            GlassThickness.THIN -> LiquidGlassSpec(
                surfaceGradient = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color(0x3D0B1418)
                    )
                ),
                borderGradient = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.34f),
                        Color.White.copy(alpha = 0.10f)
                    )
                ),
                shadowElevation = 8.dp,
                shadowColor = Color.Black.copy(alpha = 0.32f),
                specularReflectionAlpha = 0.24f
            )
            GlassThickness.REGULAR -> LiquidGlassSpec(
                surfaceGradient = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.18f),
                        Color(0x520A141A)
                    )
                ),
                borderGradient = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.42f),
                        Color.White.copy(alpha = 0.16f),
                        accentColor.copy(alpha = 0.18f),
                        Color.White.copy(alpha = 0.12f)
                    )
                ),
                shadowElevation = 14.dp,
                shadowColor = Color.Black.copy(alpha = 0.42f),
                specularReflectionAlpha = 0.32f
            )
            GlassThickness.THICK -> LiquidGlassSpec(
                surfaceGradient = Brush.linearGradient(
                    listOf(
                        Color(0x7A18262C),
                        Color(0x8F091116)
                    )
                ),
                borderGradient = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.48f),
                        Color.White.copy(alpha = 0.18f),
                        accentColor.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0.14f)
                    )
                ),
                shadowElevation = 20.dp,
                shadowColor = Color.Black.copy(alpha = 0.55f),
                specularReflectionAlpha = 0.38f
            )
        }
    }
}

/**
 * Unified Liquid Glass Optical Surface Modifier:
 * - Translucent frosted milky-glass layer that lets the living Cover-Derived Aurora glow through
 * - Crisp 1px specular white inner rim highlight (top catch-light + soft bottom bounce)
 * - Zero per-frame allocations via drawWithCache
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
        GlassThickness.THIN -> 0.20f
        GlassThickness.REGULAR -> 0.28f
        GlassThickness.THICK -> 0.46f
    }
    val bottomAlpha = when (thickness) {
        GlassThickness.THIN -> 0.14f
        GlassThickness.REGULAR -> 0.24f
        GlassThickness.THICK -> 0.52f
    }

    val baseTop = Color(0xFFD6E4E8)
    val baseBottom = Color(0xFF0A141A)

    val resolvedTop = remember(tintColor, tintAlpha, topAlpha) {
        val mixed = if (tintColor != Color.Transparent && tintColor != Color.Unspecified && tintAlpha > 0.01f) {
            lerp(baseTop, tintColor.copy(alpha = 1f), (tintAlpha * 0.60f).coerceIn(0.06f, 0.38f))
        } else {
            baseTop
        }
        mixed.copy(alpha = topAlpha)
    }

    val resolvedBottom = remember(tintColor, tintAlpha, bottomAlpha) {
        val mixed = if (tintColor != Color.Transparent && tintColor != Color.Unspecified && tintAlpha > 0.01f) {
            lerp(baseBottom, tintColor.copy(alpha = 1f), (tintAlpha * 0.35f).coerceIn(0.04f, 0.24f))
        } else {
            baseBottom
        }
        mixed.copy(alpha = bottomAlpha)
    }

    val specularStrength = when (thickness) {
        GlassThickness.THIN -> 0.30f
        GlassThickness.REGULAR -> 0.40f
        GlassThickness.THICK -> 0.48f
    }

    val chromaticEdge = remember(accentColor) {
        if (accentColor != Color.Transparent && accentColor != Color.Unspecified) {
            accentColor.copy(alpha = 0.26f)
        } else {
            Color.White.copy(alpha = 0.22f)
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
                    0.46f to lerp(resolvedTop, resolvedBottom, 0.52f),
                    1.0f to resolvedBottom
                ),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height)
            )
            // Soft overhead frosted glass sheen
            val sheenBrush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = specularStrength * 0.32f),
                    0.22f to Color.White.copy(alpha = specularStrength * 0.08f),
                    0.78f to Color.Transparent,
                    1.0f to Color.White.copy(alpha = 0.06f)
                ),
                startY = 0f,
                endY = size.height.coerceAtLeast(1f)
            )
            // Ultra-thin 1px specular white inner rim
            val rimBrush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = specularStrength),
                    0.35f to Color.White.copy(alpha = 0.20f),
                    0.70f to chromaticEdge,
                    1.0f to Color.White.copy(alpha = 0.18f)
                ),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height)
            )
            val strokePx = borderWidth.coerceIn(0.6.dp, 1.5.dp).toPx()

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

/**
 * Custom Sculpted Crown Deck Shape matching the flagship Now Playing control container:
 * A sleek rounded Liquid Glass card whose top center curves smoothly upward into a circular
 * crown cradling the floating Play/Pause glass orb.
 */
class SculptedCrownDeckShape(
    private val cornerRadius: Dp = 26.dp,
    private val crownRise: Dp = 18.dp,
    private val crownHalfWidth: Dp = 54.dp
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val w = size.width
        val h = size.height
        val r = with(density) { cornerRadius.toPx() }.coerceAtMost(h * 0.32f)
        val topY = with(density) { crownRise.toPx() }.coerceAtMost(h * 0.25f)
        val cx = w / 2f
        val hw = with(density) { crownHalfWidth.toPx() }.coerceAtMost(w * 0.28f)

        val path = Path().apply {
            // Start at left edge below top-left corner
            moveTo(0f, topY + r)
            // Top-left rounded corner
            quadraticTo(0f, topY, r, topY)
            // Straight top edge until crown left foot
            lineTo((cx - hw).coerceAtLeast(r), topY)
            // Smooth upward S-curve into crown apex
            cubicTo(
                cx - hw * 0.56f, topY,
                cx - hw * 0.44f, 0f,
                cx, 0f
            )
            // Smooth downward S-curve from crown apex to right foot
            cubicTo(
                cx + hw * 0.44f, 0f,
                cx + hw * 0.56f, topY,
                (cx + hw).coerceAtMost(w - r), topY
            )
            // Straight top edge to top-right corner
            lineTo(w - r, topY)
            // Top-right rounded corner
            quadraticTo(w, topY, w, topY + r)
            // Right edge down to bottom-right corner
            lineTo(w, h - r)
            quadraticTo(w, h, w - r, h)
            // Bottom edge to bottom-left corner
            lineTo(r, h)
            quadraticTo(0f, h, 0f, h - r)
            close()
        }
        return Outline.Generic(path)
    }
}

@Composable
fun Modifier.premiumTrackGlowingBorder(
    primaryColor: Color = Color.White,
    secondaryColor: Color = Color.White,
    isPlaying: Boolean = false,
    cornerRadius: Dp = 18.dp,
    borderWidth: Dp = if (isPlaying) 1.1.dp else 0.85.dp
): Modifier = composed {
    this.liquidGlass(
        shape = RoundedCornerShape(cornerRadius),
        thickness = if (isPlaying) GlassThickness.REGULAR else GlassThickness.THIN,
        tintColor = if (isPlaying) primaryColor else Color.Transparent,
        tintAlpha = if (isPlaying) 0.22f else 0.06f,
        borderWidth = borderWidth,
        accentColor = if (isPlaying) primaryColor else Color.White.copy(alpha = 0.24f),
        secondaryAccent = secondaryColor
    )
}
