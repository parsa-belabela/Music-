package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.example.audio.AmbientPalette
import com.example.audio.AudioAnalysisData
import com.example.data.model.Track

/**
 * Clean, distraction-free pure OLED black app background:
 * - Zero colorful orbs, zero radial blobs, zero neon streaks or silk waves.
 * - Keeps Home, Library, Playlists, Search, Wrapped, and Settings crisp, minimal, and fast (120FPS).
 */
@Composable
fun AuraAmbientBackground(
    palette: AmbientPalette,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    intensity: Float = 0f,
    showSilkWaves: Boolean = false
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                onDrawBehind {
                    drawRect(Color.Black)
                }
            }
    )
}

/**
 * Refined, calm dark atmospheric backdrop for Now Playing:
 * - No colorful radial blobs or curved ribbon strokes.
 * - Softly blends a whisper of the track's deepest dark tone into pure obsidian black (#000000)
 *   for effortless legibility and premium Apple-style minimalism.
 */
@Composable
fun CinematicAtmosphereBackground(
    track: Track?,
    palette: AmbientPalette,
    analysisDataProvider: () -> AudioAnalysisData = { AudioAnalysisData() },
    glowStrength: Float = 1.0f,
    modifier: Modifier = Modifier
) {
    val hasTrack = track != null
    val subtleTopTone by animateColorAsState(
        targetValue = if (hasTrack) {
            lerp(Color(0xFF0A0B0E), palette.dominantDark, 0.34f * glowStrength.coerceIn(0f, 1f))
        } else {
            Color.Black
        },
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "npSubtleTopTone"
    )
    val subtleMidTone by animateColorAsState(
        targetValue = if (hasTrack) {
            lerp(Color(0xFF060709), palette.dominantDark, 0.14f * glowStrength.coerceIn(0f, 1f))
        } else {
            Color.Black
        },
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "npSubtleMidTone"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val cleanVerticalBackdrop = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.00f to subtleTopTone,
                        0.45f to subtleMidTone,
                        1.00f to Color.Black
                    )
                )
                onDrawBehind {
                    drawRect(brush = cleanVerticalBackdrop)
                }
            }
    )
}
