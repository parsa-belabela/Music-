package com.example.audio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.collection.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.example.data.model.AppSettings
import com.example.data.model.AppTheme
import com.example.data.model.Track
import com.example.ui.components.GenerativeArtworkTheme
import java.io.File
import kotlin.math.sqrt

/**
 * Smart Cover-Derived Ambient Color Palette with strict anti-muddy & contrast clamping.
 * Exposes both semantic Liquid Glass roles (`dominantDark`, `vibrantAccent`, `mutedMid`)
 * and backward-compatible aliases (`primary`, `secondary`, `accent`, `haloGlow`, `deepAtmosphere`, `richBlack`).
 */
@Immutable
data class AmbientPalette(
    val primary: Color = Color(0xFF1E8E7A),
    val secondary: Color = Color(0xFF145E63),
    val haloGlow: Color = Color(0xFF22A08B),
    val accent: Color = Color(0xFF38BDF8),
    val deepAtmosphere: Color = Color(0xFF071A1C),
    val richBlack: Color = Color(0xFF050B0E),
    val dominantDark: Color = Color(0xFF082022),
    val vibrantAccent: Color = Color(0xFF28B59B),
    val mutedMid: Color = Color(0xFF154E54),
    val isLightLuminance: Boolean = false,
    val isMonochrome: Boolean = false
)

object ArtworkPaletteExtractor {

    private val paletteCache = LruCache<String, AmbientPalette>(120)

    fun extract(
        track: Track?,
        appSettings: AppSettings,
        context: Context? = null
    ): AmbientPalette {
        if (track == null) {
            return getDefaultPalette(appSettings.theme)
        }

        val cacheKey = "${track.id}_${track.artworkUri ?: "embedded"}_${track.uri.hashCode()}"
        paletteCache.get(cacheKey)?.let { return it }

        val bitmap = loadTrackBitmapLocalOnly(context, track)
        val palette = if (bitmap != null) {
            extractSmartClampedPalette(bitmap)
        } else {
            val gen = GenerativeArtworkTheme.getThemeForTrack(track.title, track.artist, track.id)
            buildClampedPalette(gen.primary, gen.secondary, gen.tertiary, isMonochrome = false)
        }

        paletteCache.put(cacheKey, palette)
        return palette
    }

    /**
     * 100% Local-First artwork loader: reads local ContentProvider URIs, local file paths,
     * or embedded ID3 album artwork bytes directly from the audio file. Never touches the network.
     */
    private fun loadTrackBitmapLocalOnly(context: Context?, track: Track): Bitmap? {
        if (context == null) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = 4
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val artworkUriStr = track.artworkUri
        if (!artworkUriStr.isNullOrBlank() && !artworkUriStr.startsWith("http://") && !artworkUriStr.startsWith("https://")) {
            try {
                val uri = Uri.parse(artworkUriStr)
                when (uri.scheme) {
                    "content" -> {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            BitmapFactory.decodeStream(stream, null, options)?.let {
                                return ensureSoftwareBitmap(it)
                            }
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            runCatching {
                                context.contentResolver.loadThumbnail(uri, Size(128, 128), null)
                            }.getOrNull()?.let {
                                return ensureSoftwareBitmap(it)
                            }
                        }
                    }
                    "file" -> {
                        val file = File(uri.path ?: artworkUriStr)
                        if (file.exists()) {
                            BitmapFactory.decodeFile(file.absolutePath, options)?.let {
                                return ensureSoftwareBitmap(it)
                            }
                        }
                    }
                    else -> {
                        if (artworkUriStr.startsWith("/")) {
                            val file = File(artworkUriStr)
                            if (file.exists()) {
                                BitmapFactory.decodeFile(file.absolutePath, options)?.let {
                                    return ensureSoftwareBitmap(it)
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        // Embedded ID3 artwork from the local audio file
        if (track.uri.isNotBlank() && !track.isDemo && !track.uri.startsWith("http")) {
            val retriever = MediaMetadataRetriever()
            try {
                val trackUri = Uri.parse(track.uri)
                if (track.uri.startsWith("content://")) {
                    retriever.setDataSource(context, trackUri)
                } else {
                    retriever.setDataSource(track.uri)
                }
                val embeddedBytes = retriever.embeddedPicture
                if (embeddedBytes != null && embeddedBytes.isNotEmpty()) {
                    BitmapFactory.decodeByteArray(embeddedBytes, 0, embeddedBytes.size, options)?.let {
                        return ensureSoftwareBitmap(it)
                    }
                }
            } catch (_: Exception) {
            } finally {
                try { retriever.release() } catch (_: Exception) {}
            }
        }

        return null
    }

    private fun ensureSoftwareBitmap(bmp: Bitmap): Bitmap {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bmp.config == Bitmap.Config.HARDWARE) {
            bmp.copy(Bitmap.Config.ARGB_8888, false) ?: bmp
        } else if (bmp.config != Bitmap.Config.ARGB_8888) {
            bmp.copy(Bitmap.Config.ARGB_8888, false) ?: bmp
        } else {
            bmp
        }
    }

    private fun extractSmartClampedPalette(rawBitmap: Bitmap): AmbientPalette {
        return try {
            val softwareBmp = ensureSoftwareBitmap(rawBitmap)
            val scaled = Bitmap.createScaledBitmap(softwareBmp, 64, 64, true)

            val width = scaled.width
            val height = scaled.height
            val pixels = IntArray(width * height)
            scaled.getPixels(pixels, 0, width, 0, 0, width, height)

            val hsv = FloatArray(3)
            val colorBuckets = HashMap<Int, Int>()
            val colorVibrancy = HashMap<Int, Float>()
            val bucketBestColor = HashMap<Int, Color>()
            val bucketBestScore = HashMap<Int, Float>()

            var colorfulPixels = 0
            var validPixels = 0
            var brightPixels = 0

            for (pixel in pixels) {
                val alpha = (pixel ushr 24) and 0xFF
                if (alpha < 128) continue

                android.graphics.Color.colorToHSV(pixel, hsv)
                val hue = hsv[0]
                val sat = hsv[1]
                val value = hsv[2]

                if (value > 0.84f) brightPixels++
                if (value < 0.09f) continue
                validPixels++
                if (sat >= 0.16f) colorfulPixels++

                // Skip washed-out white borders when chromatic content exists
                if (sat < 0.11f && value > 0.88f) continue

                val hueBin = (hue / 15f).toInt().coerceIn(0, 23)
                val satBin = (sat * 3.99f).toInt().coerceIn(0, 3)
                val valBin = (value * 3.99f).toInt().coerceIn(0, 3)
                val key = (hueBin shl 4) or (satBin shl 2) or valBin

                colorBuckets[key] = (colorBuckets[key] ?: 0) + 1
                // Penalize muddy brown/olive mid-desaturated ranges slightly, reward clean hues
                val muddyPenalty = if (hue in 24f..58f && sat in 0.18f..0.48f && value in 0.22f..0.52f) 0.55f else 1.0f
                val vibrancyWeight = (sat * 1.65f + 0.18f) * (value * 1.15f + 0.1f) * muddyPenalty
                colorVibrancy[key] = (colorVibrancy[key] ?: 0f) + vibrancyWeight

                if (vibrancyWeight > (bucketBestScore[key] ?: -1f)) {
                    bucketBestScore[key] = vibrancyWeight
                    bucketBestColor[key] = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)))
                }
            }

            // Pitch-black or pure monochrome cover -> refined deep midnight slate + emerald-cyan mist
            val isMonochrome = validPixels == 0 || (colorfulPixels.toFloat() / validPixels.toFloat() < 0.10f)
            if (isMonochrome || colorBuckets.isEmpty()) {
                return AmbientPalette(
                    primary = Color(0xFF2B6F77),
                    secondary = Color(0xFF1A3A4A),
                    haloGlow = Color(0xFF3FA0A8),
                    accent = Color(0xFF7DD3FC),
                    deepAtmosphere = Color(0xFF0A141A),
                    richBlack = Color(0xFF050A0E),
                    dominantDark = Color(0xFF0B1820),
                    vibrantAccent = Color(0xFF3698A2),
                    mutedMid = Color(0xFF193C47),
                    isLightLuminance = brightPixels > pixels.size * 0.6f,
                    isMonochrome = true
                )
            }

            val rankedKeys = colorBuckets.keys.sortedByDescending { key ->
                val count = colorBuckets[key] ?: 1
                val vib = colorVibrancy[key] ?: 0f
                count * 0.42f + vib * 2.35f
            }

            val pickedColors = mutableListOf<Color>()
            for (key in rankedKeys) {
                val candidate = bucketBestColor[key] ?: continue
                if (pickedColors.isEmpty() || pickedColors.none { colorDistance(it, candidate) < 46.0 }) {
                    pickedColors.add(candidate)
                    if (pickedColors.size >= 3) break
                }
            }

            val rawPrimary = pickedColors.getOrNull(0) ?: Color(0xFF1E8E7A)
            val rawSecondary = pickedColors.getOrNull(1) ?: shiftHue(rawPrimary, 32f)
            val rawAccent = pickedColors.getOrNull(2) ?: shiftHue(rawPrimary, -34f)

            buildClampedPalette(
                rawPrimary = rawPrimary,
                rawSecondary = rawSecondary,
                rawAccent = rawAccent,
                isMonochrome = false
            )
        } catch (_: Exception) {
            getDefaultPalette(AppTheme.PURE_LIQUID_GLASS)
        }
    }

    /**
     * Anti-Muddy & Strict Contrast Clamping:
     * - `dominantDark`: rich low-value anchor (V: 0.11..0.20, S: 0.45..0.78) so white text always passes AAA contrast.
     * - `mutedMid`: balanced glass-backing midtone (V: 0.28..0.44, S: 0.42..0.72) that never turns grey/muddy.
     * - `vibrantAccent`: controlled luminous accent (V: 0.62..0.82, S: 0.52..0.86) — never garish neon or washed-out white.
     */
    private fun buildClampedPalette(
        rawPrimary: Color,
        rawSecondary: Color,
        rawAccent: Color,
        isMonochrome: Boolean
    ): AmbientPalette {
        val pHsv = FloatArray(3).also { android.graphics.Color.colorToHSV(rawPrimary.toArgb(), it) }
        val sHsv = FloatArray(3).also { android.graphics.Color.colorToHSV(rawSecondary.toArgb(), it) }
        val aHsv = FloatArray(3).also { android.graphics.Color.colorToHSV(rawAccent.toArgb(), it) }

        // Avoid muddy brown/yellow washes by subtly cooling hue if low-val yellow/olive
        fun cleanHue(h: Float, s: Float): Float {
            return if (h in 34f..56f && s < 0.55f) (h - 10f).coerceAtLeast(18f) else h
        }

        val primaryHue = cleanHue(pHsv[0], pHsv[1])
        val secondaryHue = cleanHue(sHsv[0], sHsv[1])
        val accentHue = cleanHue(aHsv[0], aHsv[1])

        val dominantDark = Color(
            android.graphics.Color.HSVToColor(
                floatArrayOf(
                    primaryHue,
                    pHsv[1].coerceIn(0.46f, 0.78f),
                    pHsv[2].coerceIn(0.12f, 0.21f)
                )
            )
        )

        val mutedMid = Color(
            android.graphics.Color.HSVToColor(
                floatArrayOf(
                    secondaryHue,
                    sHsv[1].coerceIn(0.42f, 0.72f),
                    sHsv[2].coerceIn(0.28f, 0.44f)
                )
            )
        )

        val vibrantAccent = Color(
            android.graphics.Color.HSVToColor(
                floatArrayOf(
                    primaryHue,
                    pHsv[1].coerceIn(0.52f, 0.84f),
                    pHsv[2].coerceIn(0.62f, 0.82f)
                )
            )
        )

        val accentHighlight = Color(
            android.graphics.Color.HSVToColor(
                floatArrayOf(
                    accentHue,
                    aHsv[1].coerceIn(0.48f, 0.82f),
                    aHsv[2].coerceIn(0.66f, 0.86f)
                )
            )
        )

        val richBlack = Color(
            android.graphics.Color.HSVToColor(
                floatArrayOf(primaryHue, 0.52f, 0.07f)
            )
        )

        val luminance = 0.299f * vibrantAccent.red + 0.587f * vibrantAccent.green + 0.114f * vibrantAccent.blue

        return AmbientPalette(
            primary = vibrantAccent,
            secondary = mutedMid,
            haloGlow = vibrantAccent.copy(alpha = 0.85f),
            accent = accentHighlight,
            deepAtmosphere = dominantDark,
            richBlack = richBlack,
            dominantDark = dominantDark,
            vibrantAccent = vibrantAccent,
            mutedMid = mutedMid,
            isLightLuminance = luminance > 0.70f,
            isMonochrome = isMonochrome
        )
    }

    private fun shiftHue(color: Color, deltaDegrees: Float): Color {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color.toArgb(), hsv)
        hsv[0] = (hsv[0] + deltaDegrees + 360f) % 360f
        hsv[1] = hsv[1].coerceIn(0.55f, 0.85f)
        hsv[2] = hsv[2].coerceIn(0.55f, 0.82f)
        return Color(android.graphics.Color.HSVToColor(hsv))
    }

    private fun colorDistance(c1: Color, c2: Color): Double {
        val r = (c1.red - c2.red) * 255
        val g = (c1.green - c2.green) * 255
        val b = (c1.blue - c2.blue) * 255
        return sqrt((r * r + g * g + b * b).toDouble())
    }

    /**
     * Signature Aura Liquid Glass default palette (deep emerald-teal aurora matching reference aesthetic)
     */
    fun getDefaultPalette(theme: AppTheme = AppTheme.PURE_LIQUID_GLASS): AmbientPalette {
        return AmbientPalette(
            primary = Color(0xFF28B59B),
            secondary = Color(0xFF154E54),
            haloGlow = Color(0xCC28B59B),
            accent = Color(0xFF38BDF8),
            deepAtmosphere = Color(0xFF071D20),
            richBlack = Color(0xFF050E12),
            dominantDark = Color(0xFF082124),
            vibrantAccent = Color(0xFF28B59B),
            mutedMid = Color(0xFF154E54)
        )
    }
}
