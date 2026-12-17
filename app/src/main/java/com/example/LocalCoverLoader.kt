package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import java.io.File

/**
 * 100% Local-First Cover Image Request Builder:
 * Resolves local MediaStore content:// URIs, file:// URIs, and absolute local paths
 * with exact pixel downsampling and zero remote/online network calls.
 */
fun buildAuraCoverImageRequest(
    context: Context,
    trackId: String,
    coverUrl: String,
    isLarge: Boolean = false,
    allowHardware: Boolean = true,
    targetWidthPx: Int = 0,
    targetHeightPx: Int = 0
): ImageRequest {
    val trimmed = coverUrl.trim()
    val dataModel: Any? = when {
        trimmed.isBlank() -> null
        trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true) -> null
        trimmed.startsWith("content://") || trimmed.startsWith("file://") -> Uri.parse(trimmed)
        trimmed.startsWith("/") -> File(trimmed)
        else -> Uri.parse(trimmed)
    }

    val defaultDim = if (isLarge) 900 else 280
    val w = if (targetWidthPx > 0) targetWidthPx else defaultDim
    val h = if (targetHeightPx > 0) targetHeightPx else defaultDim
    val sizeKey = "${trackId}_${if (isLarge) "big" else "small"}_${w}x${h}"

    return ImageRequest.Builder(context)
        .data(dataModel)
        .memoryCacheKey(sizeKey)
        .diskCacheKey(sizeKey)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .networkCachePolicy(CachePolicy.DISABLED)
        .allowHardware(allowHardware)
        .size(w, h)
        .precision(Precision.INEXACT)
        .crossfade(160)
        .build()
}

@Composable
fun rememberAuraCoverRequest(
    trackId: String,
    coverUrl: String,
    isLarge: Boolean = false,
    allowHardware: Boolean = true,
    targetWidthPx: Int = 0,
    targetHeightPx: Int = 0
): ImageRequest {
    val context = LocalContext.current
    return remember(trackId, coverUrl, isLarge, allowHardware, targetWidthPx, targetHeightPx) {
        buildAuraCoverImageRequest(
            context = context,
            trackId = trackId,
            coverUrl = coverUrl,
            isLarge = isLarge,
            allowHardware = allowHardware,
            targetWidthPx = targetWidthPx,
            targetHeightPx = targetHeightPx
        )
    }
}
