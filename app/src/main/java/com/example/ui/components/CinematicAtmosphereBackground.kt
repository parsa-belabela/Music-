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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import com.example.audio.AmbientPalette
import com.example.audio.AudioAnalysisData
import com.example.data.model.Track
import kotlin.math.cos
import kotlin.math.sin

/**
 * Living Cover-Derived Ambient Aurora Background used across Home, Library, Search,
 * Playlists, Wrapped, Settings, and Now Playing.
 * - Cross-fades smoothly over ~600ms whenever the active track's artwork palette changes.
 * - Uses strict clamped dominantDark / mutedMid / vibrantAccent fields so white typography
 *   always remains crystal-clear and AAA-legible on every album cover.
 */
@Composable
fun AuraAmbientBackground(
    palette: AmbientPalette,
    modifier: Modifier = Modifier,
    intensity: Float = 0.85f,
    showSilkWaves: Boolean = false
) {
    val dominantDark by animateColorAsState(
        targetValue = palette.dominantDark,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "ambientDominantDark"
    )
    val mutedMid by animateColorAsState(
        targetValue = palette.mutedMid,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "ambientMutedMid"
    )
    val vibrantAccent by animateColorAsState(
        targetValue = palette.vibrantAccent,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "ambientVibrantAccent"
    )
    val accentHighlight by animateColorAsState(
        targetValue = palette.accent,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "ambientAccentHighlight"
    )
    val richBase by animateColorAsState(
        targetValue = palette.richBlack,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "ambientRichBase"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "auraAmbientBreath")
    val drift1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ambientDrift1"
    )
    val drift2 by infiniteTransition.animateFloat(
        initialValue = (2f * Math.PI).toFloat(),
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 22000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ambientDrift2"
    )
    val breath by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ambientBreath"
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
        val clampedIntensity = intensity.coerceIn(0.45f, 1.1f)

        // Base atmospheric gradient anchored by dominantDark & richBase
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to lerp(richBase, dominantDark, 0.92f),
                    0.45f to lerp(richBase, mutedMid, 0.45f),
                    1.0f to lerp(Color(0xFF04080D), dominantDark, 0.58f)
                )
            )
        )

        // Aurora Field 1 — Upper-left / center-top lush glow
        val orb1X = w * (0.28f + 0.16f * cos(drift1))
        val orb1Y = h * (0.20f + 0.08f * sin(drift1))
        val orb1R = (minDim * 1.10f * breath).coerceAtLeast(180f)
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to vibrantAccent.copy(alpha = (0.46f * clampedIntensity).coerceIn(0f, 0.62f)),
                    0.48f to mutedMid.copy(alpha = (0.28f * clampedIntensity).coerceIn(0f, 0.42f)),
                    1.0f to Color.Transparent
                ),
                center = Offset(orb1X, orb1Y),
                radius = orb1R
            ),
            center = Offset(orb1X, orb1Y),
            radius = orb1R
        )

        // Aurora Field 2 — Mid-right luminous sweep
        val orb2X = w * (0.82f + 0.14f * sin(drift2))
        val orb2Y = h * (0.44f + 0.10f * cos(drift2))
        val orb2R = (minDim * 0.96f * (2.0f - breath)).coerceAtLeast(160f)
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to accentHighlight.copy(alpha = (0.34f * clampedIntensity).coerceIn(0f, 0.52f)),
                    0.52f to mutedMid.copy(alpha = (0.20f * clampedIntensity).coerceIn(0f, 0.34f)),
                    1.0f to Color.Transparent
                ),
                center = Offset(orb2X, orb2Y),
                radius = orb2R
            ),
            center = Offset(orb2X, orb2Y),
            radius = orb2R
        )

        // Aurora Field 3 — Lower ambient depth behind mini-player & bottom dock
        val orb3X = w * (0.45f + 0.20f * cos(drift2 + 1.4f))
        val orb3Y = h * (0.82f + 0.07f * sin(drift1 + 1.1f))
        val orb3R = (minDim * 0.92f).coerceAtLeast(150f)
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to mutedMid.copy(alpha = (0.42f * clampedIntensity).coerceIn(0f, 0.55f)),
                    0.6f to dominantDark.copy(alpha = 0.24f),
                    1.0f to Color.Transparent
                ),
                center = Offset(orb3X, orb3Y),
                radius = orb3R
            ),
            center = Offset(orb3X, orb3Y),
            radius = orb3R
        )

        // Optional flowing silk aurora ribbons & micro-bokeh for Now Playing
        if (showSilkWaves) {
            val wave1 = Path().apply {
                moveTo(-w * 0.15f, h * (0.58f + 0.04f * sin(drift1)))
                cubicTo(
                    w * 0.28f, h * (0.32f + 0.05f * cos(drift1)),
                    w * 0.66f, h * (0.46f - 0.04f * sin(drift2)),
                    w * 1.15f, h * (0.14f + 0.04f * cos(drift2))
                )
            }
            drawPath(
                path = wave1,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        vibrantAccent.copy(alpha = 0.28f),
                        accentHighlight.copy(alpha = 0.24f),
                        Color.Transparent
                    )
                ),
                style = Stroke(width = minDim * 0.20f)
            )

            val wave2 = Path().apply {
                moveTo(-w * 0.10f, h * (0.38f + 0.03f * cos(drift2)))
                cubicTo(
                    w * 0.35f, h * (0.64f + 0.04f * sin(drift1)),
                    w * 0.72f, h * (0.28f + 0.05f * cos(drift1)),
                    w * 1.12f, h * (0.54f - 0.03f * sin(drift2))
                )
            }
            drawPath(
                path = wave2,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        accentHighlight.copy(alpha = 0.20f),
                        vibrantAccent.copy(alpha = 0.22f),
                        Color.Transparent
                    )
                ),
                style = Stroke(width = minDim * 0.13f)
            )

            // Subtle atmospheric bokeh specks
            val specks = listOf(
                Triple(0.16f, 0.26f, 3.5f),
                Triple(0.84f, 0.22f, 2.8f),
                Triple(0.32f, 0.15f, 2.2f),
                Triple(0.76f, 0.60f, 3.2f),
                Triple(0.14f, 0.64f, 2.5f)
            )
            specks.forEachIndexed { idx, (px, py, radiusPx) ->
                val sx = w * (px + 0.018f * cos(drift1 + idx * 1.3f))
                val sy = h * (py + 0.015f * sin(drift2 + idx * 0.9f))
                drawCircle(
                    color = Color.White.copy(alpha = 0.22f),
                    radius = radiusPx * density,
                    center = Offset(sx, sy)
                )
            }
        }

        // Subtle readability scrim so white typography & glass specular rims stay crisp everywhere
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.Black.copy(alpha = 0.14f),
                    0.45f to Color.Transparent,
                    0.82f to Color.Black.copy(alpha = 0.22f),
                    1.0f to Color.Black.copy(alpha = 0.42f)
                )
            )
        )
    }
}

/**
 * Full-screen Cover-Derived Aurora Mesh Background for Now Playing,
 * enhanced with gentle audio-reactive breathing and flowing silk aurora ribbons.
 */
@Composable
fun CinematicAtmosphereBackground(
    track: Track?,
    palette: AmbientPalette,
    analysisDataProvider: () -> AudioAnalysisData = { AudioAnalysisData() },
    glowStrength: Float = 1.0f,
    modifier: Modifier = Modifier
) {
    val analysis = analysisDataProvider()
    val reactiveBoost = (analysis.haloExpansion * 0.18f).coerceIn(0f, 0.22f)
    AuraAmbientBackground(
        palette = palette,
        modifier = modifier,
        intensity = (0.92f * glowStrength + reactiveBoost).coerceIn(0.55f, 1.10f),
        showSilkWaves = true
    )
}
