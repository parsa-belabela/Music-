package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.rememberAuraCoverRequest
import kotlin.math.abs

/**
 * 100% Local-First Artist Avatar:
 * Renders the artist's local library cover art when available, or a sleek
 * Liquid Glass luxury monogram gradient with zero remote/Cloudflare calls.
 */
@Composable
fun ArtistAvatar(
    artistName: String,
    artworkUri: String? = null,
    fallbackArtworkUri: String? = null,
    accentColor: Color = Color.Unspecified,
    size: Dp = 96.dp,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    showVerifiedBadge: Boolean = false
) {
    SpotifyArtistAvatar(
        artistName = artistName,
        modifier = modifier,
        size = size,
        shape = shape,
        showVerifiedBadge = showVerifiedBadge,
        explicitArtistImageUrl = artworkUri?.takeIf { it.isNotBlank() } ?: fallbackArtworkUri
    )
}

@Composable
fun SpotifyArtistAvatar(
    artistName: String,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    shape: Shape = CircleShape,
    showVerifiedBadge: Boolean = false,
    explicitArtistImageUrl: String? = null,
    cloudflareWorkerBaseUrl: String? = null
) {
    val cleanName = remember(artistName) {
        artistName.trim().removePrefix("@").ifBlank { "Artist" }
    }
    val localCover = remember(explicitArtistImageUrl) {
        explicitArtistImageUrl?.trim()?.takeIf {
            it.isNotBlank() && !it.startsWith("http://", ignoreCase = true) && !it.startsWith("https://", ignoreCase = true)
        }.orEmpty()
    }
    val targetPx = with(LocalDensity.current) { size.roundToPx().coerceIn(96, 512) }

    val hash = remember(cleanName) { abs(cleanName.hashCode()) }
    val luxuryPalettes = remember {
        listOf(
            listOf(Color(0xFF0A2422), Color(0xFF165B54), Color(0xFF4ECDC4)),
            listOf(Color(0xFF141834), Color(0xFF2D3C7A), Color(0xFF7B9DFF)),
            listOf(Color(0xFF261224), Color(0xFF6B2657), Color(0xFFFF6B9D)),
            listOf(Color(0xFF0A1D2E), Color(0xFF174B6E), Color(0xFF48CAE4)),
            listOf(Color(0xFF23180A), Color(0xFF694218), Color(0xFFF4A261)),
            listOf(Color(0xFF132028), Color(0xFF2A4252), Color(0xFF94B5C8))
        )
    }
    val palette = luxuryPalettes[hash % luxuryPalettes.size]
    val accentColor = palette.last()

    val fontSize = when {
        size <= 50.dp -> if (cleanName.length > 12) 9.sp else 11.sp
        size <= 80.dp -> if (cleanName.length > 14) 11.sp else 13.sp
        size <= 110.dp -> if (cleanName.length > 14) 13.sp else 15.sp
        else -> if (cleanName.length > 14) 18.sp else 22.sp
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(
                    brush = Brush.linearGradient(
                        colors = palette,
                        start = Offset(0f, 0f),
                        end = Offset(300f, 300f)
                    )
                )
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.22f),
                    shape = shape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (localCover.isNotBlank()) {
                val req = rememberAuraCoverRequest(
                    trackId = "artist_${cleanName.lowercase()}",
                    coverUrl = localCover,
                    isLarge = size >= 110.dp,
                    targetWidthPx = targetPx,
                    targetHeightPx = targetPx
                )
                AsyncImage(
                    model = req,
                    contentDescription = cleanName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(shape)
                )
            } else {
                ArtistMotionTypographyFallback(
                    cleanName = cleanName,
                    accentColor = accentColor,
                    size = size,
                    fontSize = fontSize
                )
            }
        }

        if (showVerifiedBadge && size >= 72.dp) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(2.dp)
                    .size(if (size >= 110.dp) 26.dp else 20.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF090D12))
                    .padding(2.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Verified,
                    contentDescription = "Local Artist",
                    tint = Color(0xFF4ECDC4),
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun ArtistMotionTypographyFallback(
    cleanName: String,
    accentColor: Color,
    size: Dp,
    fontSize: TextUnit
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = this.size.minDimension / 2f
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = radius * 0.82f,
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = 0.28f), Color.Transparent)
                ),
                radius = radius * 0.72f
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = cleanName,
                color = Color.White,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                lineHeight = (fontSize.value + 3).sp,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}
