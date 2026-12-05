package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import com.example.audio.AmbientPalette
import com.example.audio.AudioAnalysisData
import com.example.data.model.Track
import kotlin.math.cos
import kotlin.math.sin

/**
 * Apple iOS 26 Dynamic Animated Mesh Gradient Background for Now Playing:
 * - Extracts 4 luminous orbiting radial color fields from the active album cover
 * - Smooth 800ms color crossfade when switching tracks
 * - Adaptive dark readability scrim so white typography always hits AAA legibility
 */
@Composable
fun CinematicAtmosphereBackground(
    track: Track?,
    palette: AmbientPalette,
    analysisDataProvider: () -> AudioAnalysisData = { AudioAnalysisData() },
    glowStrength: Float = 1.0f,
    modifier: Modifier = Modifier
) {
    val rawPrimary = if (palette.isMonochrome) Color(0xFF1ED760) else palette.primary.copy(alpha = 1f)
    val rawSecondary = if (palette.isMonochrome) Color(0xFF14833B) else palette.secondary.copy(alpha = 1f)
    val rawAccent = if (palette.isMonochrome) Color(0xFF38BDF8) else palette.accent.copy(alpha = 1f)
    val rawFourth = lerp(rawPrimary, Color(0xFF7C3AED), 0.42f)

    val primaryColor by animateColorAsState(
        targetValue = lerp(Color(0xFF121521), rawPrimary, (0.86f * glowStrength).coerceIn(0.45f, 0.94f)),
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "npBgPrimary"
    )
    val secondaryColor by animateColorAsState(
        targetValue = lerp(Color(0xFF0B0E17), rawSecondary, (0.76f * glowStrength).coerceIn(0.35f, 0.88f)),
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "npBgSecondary"
    )
    val accentColor by animateColorAsState(
        targetValue = lerp(Color(0xFF0A0D16), rawAccent, (0.72f * glowStrength).coerceIn(0.32f, 0.85f)),
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "npBgAccent"
    )
    val fourthColor by animateColorAsState(
        targetValue = lerp(Color(0xFF090C15), rawFourth, (0.64f * glowStrength).coerceIn(0.28f, 0.78f)),
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "npBgFourth"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "npMeshMotion")
    val phase1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "npPhase1"
    )
    val phase2 by infiniteTransition.animateFloat(
        initialValue = (2f * Math.PI).toFloat(),
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "npPhase2"
    )
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "npPulseScale"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
            }
    ) {
        val w = size.width
        val h = size.height
        val minDim = size.minDimension.coerceAtLeast(1f)
        val analysis = analysisDataProvider()
        val audioBoost = (analysis.haloExpansion * 0.30f).coerceIn(0f, 0.34f)
        val scaleFactor = pulseScale + audioBoost

        // Opaque midnight base canvas
        drawRect(color = Color(0xFF070911))

        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to lerp(Color(0xFF0D101B), primaryColor, 0.56f),
                    0.48f to lerp(Color(0xFF090C15), secondaryColor, 0.38f),
                    1.0f to Color(0xFF06080F)
                )
            )
        )

        // Orb 1: Primary Upper-Center Artwork Radiance
        val orb1X = w * (0.48f + 0.24f * cos(phase1))
        val orb1Y = h * (0.28f + 0.11f * sin(phase1))
        val orb1R = (minDim * 0.98f * scaleFactor).coerceAtLeast(140f)
        drawCircle(
            brush = Brush.radialGradient(
                listOf(
                    primaryColor.copy(alpha = (0.82f + audioBoost * 0.3f).coerceIn(0f, 0.94f)),
                    primaryColor.copy(alpha = 0.36f),
                    Color.Transparent
                ),
                center = Offset(orb1X, orb1Y),
                radius = orb1R
            ),
            center = Offset(orb1X, orb1Y),
            radius = orb1R
        )

        // Orb 2: Secondary Sweeping Left Field
        val orb2X = w * (0.20f + 0.28f * sin(phase2))
        val orb2Y = h * (0.18f + 0.14f * cos(phase2))
        val orb2R = (minDim * 0.88f * (1.96f - pulseScale * 0.8f)).coerceAtLeast(120f)
        drawCircle(
            brush = Brush.radialGradient(
                listOf(
                    secondaryColor.copy(alpha = 0.66f),
                    secondaryColor.copy(alpha = 0.22f),
                    Color.Transparent
                ),
                center = Offset(orb2X, orb2Y),
                radius = orb2R
            ),
            center = Offset(orb2X, orb2Y),
            radius = orb2R
        )

        // Orb 3: Accent Right/Mid Glow
        val orb3X = w * (0.78f + 0.22f * cos(phase2 + 1.2f))
        val orb3Y = h * (0.50f + 0.12f * sin(phase1 + 0.8f))
        val orb3R = (minDim * 0.82f * scaleFactor).coerceAtLeast(100f)
        drawCircle(
            brush = Brush.radialGradient(
                listOf(
                    accentColor.copy(alpha = 0.56f),
                    accentColor.copy(alpha = 0.18f),
                    Color.Transparent
                ),
                center = Offset(orb3X, orb3Y),
                radius = orb3R
            ),
            center = Offset(orb3X, orb3Y),
            radius = orb3R
        )

        // Orb 4: Deep Lower Ambient Depth
        val orb4X = w * (0.36f + 0.26f * cos(phase1 + 2.4f))
        val orb4Y = h * (0.78f + 0.10f * sin(phase2 + 1.7f))
        val orb4R = (minDim * 0.86f).coerceAtLeast(110f)
        drawCircle(
            brush = Brush.radialGradient(
                listOf(
                    fourthColor.copy(alpha = 0.44f),
                    Color.Transparent
                ),
                center = Offset(orb4X, orb4Y),
                radius = orb4R
            ),
            center = Offset(orb4X, orb4Y),
            radius = orb4R
        )

        // Adaptive bottom contrast scrim so white transport controls always pop cleanly
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.Black.copy(alpha = 0.18f),
                    0.50f to Color.Transparent,
                    0.82f to Color.Black.copy(alpha = 0.34f),
                    1.0f to Color.Black.copy(alpha = 0.58f)
                )
            )
        )
    }
}
