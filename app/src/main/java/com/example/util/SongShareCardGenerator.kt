package com.example.util

import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.AuraApplication
import com.example.R
import com.example.audio.AmbientPalette
import com.example.buildAuraCoverImageRequest
import com.example.data.model.AppLanguage
import com.example.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Legacy enum preserved intact for LyricsView.kt backward compatibility.
 */
enum class StoryBackgroundStyle(val index: Int, val labelEn: String, val labelFa: String) {
    DYNAMIC_AMBIENT_BLUR(0, "Dynamic Ambient Blur", "بلور پویا از کاور"),
    MIDNIGHT_NEON_AURA(1, "Midnight Neon Aura", "نئون نیمه‌شب"),
    CRIMSON_AFTER_HOURS(2, "Crimson After-Hours", "سرخ نیمه‌شب");

    companion object {
        fun fromIndex(index: Int): StoryBackgroundStyle {
            val mod = ((index % entries.size) + entries.size) % entries.size
            return entries.firstOrNull { it.index == mod } ?: DYNAMIC_AMBIENT_BLUR
        }
    }
}

/**
 * iOS 26 Pure Liquid Glass Share Studio themes (4 flagship modes).
 */
enum class ShareStudioTheme(
    val index: Int,
    val musicLabel: String,
    val lyricsLabel: String
) {
    LIQUID_GLASS(0, "Liquid Glass", "Apple Lyrics"),
    AMBIENT_MESH(1, "Ambient Mesh", "Liquid Glass"),
    MIDNIGHT_VINYL(2, "Midnight Vinyl", "Ambient Mesh"),
    EDITORIAL(3, "Editorial", "Vinyl Dark");

    fun labelForMode(isLyricsMode: Boolean): String = if (isLyricsMode) lyricsLabel else musicLabel

    companion object {
        fun fromIndex(index: Int): ShareStudioTheme {
            val mod = ((index % entries.size) + entries.size) % entries.size
            return entries.firstOrNull { it.index == mod } ?: LIQUID_GLASS
        }
    }
}

object SongShareCardGenerator {

    private val PERSIAN_CHAR_REGEX =
        Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF\\uFB50-\\uFDFF\\uFE70-\\uFEFF]")

    private fun containsPersian(text: String): Boolean =
        PERSIAN_CHAR_REGEX.containsMatchIn(text)

    private fun loadStoryTypeface(context: Context, isPersian: Boolean, style: Int = Typeface.BOLD): Typeface {
        return try {
            val fontRes = when {
                isPersian && style == Typeface.BOLD -> R.font.vazirmatn_bold
                isPersian -> R.font.vazirmatn_semibold
                else -> R.font.plus_jakarta_sans
            }
            val base = ResourcesCompat.getFont(context, fontRes)
            if (base != null && !isPersian && style == Typeface.BOLD) {
                Typeface.create(base, Typeface.BOLD)
            } else {
                base ?: Typeface.create(Typeface.SANS_SERIF, style)
            }
        } catch (_: Exception) {
            Typeface.create(Typeface.SANS_SERIF, style)
        }
    }

    suspend fun loadSoftwareCoverBitmap(context: Context, track: Track): Bitmap? = withContext(Dispatchers.IO) {
        val localCoverUrl = track.artworkUri?.trim()?.takeIf {
            it.isNotBlank() && !it.startsWith("http", ignoreCase = true)
        }.orEmpty()

        if (localCoverUrl.isNotBlank()) {
            try {
                val request = buildAuraCoverImageRequest(
                    context = context,
                    trackId = track.id,
                    coverUrl = localCoverUrl,
                    isLarge = true,
                    allowHardware = false
                )
                val result = AuraApplication.instance.globalImageLoader.execute(request)
                val drawable = result.drawable
                if (drawable is BitmapDrawable && drawable.bitmap != null) {
                    val bmp = drawable.bitmap
                    if (bmp.config == Bitmap.Config.HARDWARE) {
                        return@withContext bmp.copy(Bitmap.Config.ARGB_8888, false)
                    }
                    return@withContext bmp
                }
            } catch (e: Exception) {
                Log.w("SongShareCard", "Coil software bitmap load fallback: ${e.message}")
            }

            try {
                val uri = Uri.parse(localCoverUrl)
                if (uri.scheme == "content" || uri.scheme == "file") {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val opts = BitmapFactory.Options().apply {
                            inPreferredConfig = Bitmap.Config.ARGB_8888
                        }
                        BitmapFactory.decodeStream(input, null, opts)?.let { return@withContext it }
                    }
                } else {
                    val f = File(localCoverUrl)
                    if (f.exists()) {
                        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                        BitmapFactory.decodeFile(f.absolutePath, opts)?.let { return@withContext it }
                    }
                }
            } catch (_: Exception) {}
        }

        // Fallback to embedded ID3 artwork inside the local audio file
        if (track.uri.isNotBlank() && !track.uri.startsWith("http", ignoreCase = true)) {
            val retriever = android.media.MediaMetadataRetriever()
            try {
                if (track.uri.startsWith("content://")) {
                    retriever.setDataSource(context, Uri.parse(track.uri))
                } else {
                    retriever.setDataSource(track.uri)
                }
                val bytes = retriever.embeddedPicture
                if (bytes != null && bytes.isNotEmpty()) {
                    val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.let { return@withContext it }
                }
            } catch (_: Exception) {
            } finally {
                try { retriever.release() } catch (_: Exception) {}
            }
        }

        null
    }

    fun saveStoryBitmapToCacheUri(
        context: Context,
        bitmap: Bitmap,
        trackId: String,
        asPng: Boolean = false
    ): Uri? {
        return try {
            val softBitmap = if (bitmap.config == Bitmap.Config.HARDWARE) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                bitmap
            }
            val finalBitmap = if (softBitmap.width != 1080 || softBitmap.height != 1920) {
                Bitmap.createScaledBitmap(softBitmap, 1080, 1920, true)
            } else {
                softBitmap
            }

            val storiesDir = File(context.cacheDir, "shared_stories")
            if (!storiesDir.exists()) {
                storiesDir.mkdirs()
            }
            storiesDir.listFiles()?.forEach { old ->
                if (System.currentTimeMillis() - old.lastModified() > 3600_000L) {
                    try { old.delete() } catch (_: Exception) {}
                }
            }

            val safeId = trackId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(40)
            val ext = if (asPng) "png" else "jpg"
            val file = File(storiesDir, "aura_story_${safeId}_${System.currentTimeMillis()}.$ext")
            FileOutputStream(file).use { fos ->
                if (asPng) {
                    finalBitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                } else {
                    finalBitmap.compress(Bitmap.CompressFormat.JPEG, 94, fos)
                }
                fos.flush()
            }

            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (e: Exception) {
            Log.e("SongShareCard", "Failed saving story image: ${e.message}", e)
            null
        }
    }

    /**
     * Renders a crisp 1080x1920 PNG for Share Studio and returns a FileProvider URI for Android Share.
     */
    suspend fun generateShareStudioPngUri(
        context: Context,
        track: Track,
        palette: AmbientPalette,
        selectedLyricLines: List<String> = emptyList(),
        theme: ShareStudioTheme = ShareStudioTheme.LIQUID_GLASS,
        preloadedCover: Bitmap? = null
    ): Uri? = withContext(Dispatchers.IO) {
        try {
            val bitmap = renderShareStudioBitmap(
                context = context,
                track = track,
                palette = palette,
                selectedLyricLines = selectedLyricLines,
                theme = theme,
                preloadedCover = preloadedCover
            )
            saveStoryBitmapToCacheUri(context, bitmap, track.id, asPng = true)
        } catch (e: Exception) {
            Log.e("SongShareCard", "Error generating Share Studio PNG: ${e.message}", e)
            null
        }
    }

    /**
     * Renders a crisp 1080x1920 PNG and saves it directly to the device Gallery via MediaStore
     * (zero storage permissions required on Android 10+).
     */
    suspend fun saveShareStudioPngToGallery(
        context: Context,
        track: Track,
        palette: AmbientPalette,
        selectedLyricLines: List<String> = emptyList(),
        theme: ShareStudioTheme = ShareStudioTheme.LIQUID_GLASS,
        preloadedCover: Bitmap? = null
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val bitmap = renderShareStudioBitmap(
                context = context,
                track = track,
                palette = palette,
                selectedLyricLines = selectedLyricLines,
                theme = theme,
                preloadedCover = preloadedCover
            )
            val safeTitle = track.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "track" }
            val fileName = "AuraMusic_${safeTitle}_${System.currentTimeMillis()}.png"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val contentValues = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/AuraMusic")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                    ?: return@withContext false
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                        out.flush()
                    } ?: return@withContext false
                    contentValues.clear()
                    contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, contentValues, null, null)
                    true
                } catch (e: Exception) {
                    try { resolver.delete(uri, null, null) } catch (_: Exception) {}
                    Log.e("SongShareCard", "MediaStore write failed: ${e.message}", e)
                    false
                }
            } else {
                val appPics = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.cacheDir
                val dir = File(appPics, "AuraMusic").apply { if (!exists()) mkdirs() }
                val file = File(dir, fileName)
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    out.flush()
                }
                true
            }
        } catch (e: Exception) {
            Log.e("SongShareCard", "Error saving Share Studio PNG to gallery: ${e.message}", e)
            false
        }
    }

    /**
     * Backward-compatible entrypoint used by LyricsView.kt.
     */
    suspend fun generateSongCardBitmap(
        context: Context,
        track: Track,
        palette: AmbientPalette,
        waveformEnvelope: FloatArray? = null,
        lyricSnippet: String? = null,
        selectedLyricLines: List<String> = emptyList(),
        lang: AppLanguage = AppLanguage.ENGLISH,
        styleIndex: Int = 0,
        preloadedCover: Bitmap? = null
    ): Uri? = withContext(Dispatchers.IO) {
        try {
            val cleanLyrics = rememberCleanLyrics(selectedLyricLines, lyricSnippet)
            val theme = ShareStudioTheme.fromIndex(styleIndex)
            val bitmap = renderShareStudioBitmap(
                context = context,
                track = track,
                palette = palette,
                selectedLyricLines = cleanLyrics,
                theme = theme,
                preloadedCover = preloadedCover
            )
            saveStoryBitmapToCacheUri(context, bitmap, track.id, asPng = false)
        } catch (e: Exception) {
            Log.e("SongShareCard", "Error generating 9:16 story card: ${e.message}", e)
            null
        }
    }

    private suspend fun renderShareStudioBitmap(
        context: Context,
        track: Track,
        palette: AmbientPalette,
        selectedLyricLines: List<String>,
        theme: ShareStudioTheme,
        preloadedCover: Bitmap?
    ): Bitmap {
        val width = 1080
        val height = 1920
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val loadedArtBmp = preloadedCover?.let {
            if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it
        } ?: loadSoftwareCoverBitmap(context, track)

        val cleanLyrics = rememberCleanLyrics(selectedLyricLines, null)

        drawShareStudioBackground(
            canvas = canvas,
            width = width,
            height = height,
            theme = theme,
            coverBitmap = loadedArtBmp,
            palette = palette
        )

        drawCenterpieceLiquidGlassPlaque(
            context = context,
            canvas = canvas,
            width = width,
            height = height,
            track = track,
            coverBitmap = loadedArtBmp,
            palette = palette,
            lyricLines = cleanLyrics,
            theme = theme
        )

        return bitmap
    }

    private fun rememberCleanLyrics(selectedLyricLines: List<String>, lyricSnippet: String?): List<String> {
        val fromList = selectedLyricLines.map { it.trim() }.filter { it.isNotEmpty() }
        if (fromList.isNotEmpty()) return fromList.take(4)
        if (!lyricSnippet.isNullOrBlank()) {
            return lyricSnippet.lines().map { it.trim() }.filter { it.isNotEmpty() }.take(4)
        }
        return emptyList()
    }

    private fun drawShareStudioBackground(
        canvas: Canvas,
        width: Int,
        height: Int,
        theme: ShareStudioTheme,
        coverBitmap: Bitmap?,
        palette: AmbientPalette
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val primaryColor = toAndroidColor(palette.primary, 1f)
        val secondaryColor = toAndroidColor(palette.secondary, 1f)

        when (theme) {
            ShareStudioTheme.LIQUID_GLASS -> {
                val domDark = toAndroidColor(palette.dominantDark, 1f)
                canvas.drawColor(domDark)
                if (coverBitmap != null) {
                    // Natural, softly blurred full-bleed album artwork matching all 4 reference templates
                    val blurred = createHeavyBlurredBitmap(coverBitmap, targetW = 240, targetH = 426, radius = 10)
                    val dstRect = RectF(0f, 0f, w, h)
                    val srcRatio = blurred.width.toFloat() / blurred.height.toFloat().coerceAtLeast(1f)
                    val dstRatio = w / h
                    val srcRect = if (srcRatio > dstRatio) {
                        val cropW = (blurred.height * dstRatio).toInt()
                        val xOff = (blurred.width - cropW) / 2
                        Rect(xOff, 0, xOff + cropW, blurred.height)
                    } else {
                        val cropH = (blurred.width / dstRatio).toInt()
                        val yOff = (blurred.height - cropH) / 2
                        Rect(0, yOff, blurred.width, yOff + cropH)
                    }
                    val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    canvas.drawBitmap(blurred, srcRect, dstRect, bmpPaint)
                }

                // Ultra-subtle natural legibility veil (preserves bright natural artwork tones)
                val subtleVeil = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, h,
                        intArrayOf(
                            Color.argb(20, 0, 0, 0),
                            Color.argb(16, 0, 0, 0),
                            Color.argb(56, 0, 0, 0)
                        ),
                        floatArrayOf(0f, 0.48f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, subtleVeil)
            }

            ShareStudioTheme.AMBIENT_MESH -> {
                val baseGrad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, w, h,
                        intArrayOf(Color.parseColor("#1B1028"), Color.parseColor("#0D132B"), Color.parseColor("#1D0B18")),
                        floatArrayOf(0f, 0.52f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, baseGrad)

                val orb1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w * 0.16f, h * 0.20f, w * 0.95f,
                        intArrayOf(Color.argb(185, 0xDF, 0x6F, 0x2B), Color.argb(72, 0xC8, 0x3E, 0x52), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, orb1)

                val orb2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w * 0.85f, h * 0.42f, w * 0.88f,
                        intArrayOf(Color.argb(170, 0x2B, 0x4E, 0xD8), Color.argb(65, 0x5A, 0x2F, 0xC4), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.58f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, orb2)

                val orb3 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w * 0.30f, h * 0.84f, w * 0.92f,
                        intArrayOf(
                            Color.argb(155, Color.red(primaryColor), Color.green(primaryColor), Color.blue(primaryColor)),
                            Color.argb(70, 0xA8, 0x22, 0x4A),
                            Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, orb3)
            }

            ShareStudioTheme.MIDNIGHT_VINYL -> {
                canvas.drawColor(Color.parseColor("#06070B"))

                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w * 0.5f, h * 0.46f, w * 0.92f,
                        intArrayOf(
                            Color.argb(95, Color.red(primaryColor), Color.green(primaryColor), Color.blue(primaryColor)),
                            Color.argb(46, 0x2C, 0x35, 0x58),
                            Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 0.48f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, glow)

                // Subtle architectural concentric vinyl grooves
                val groovePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2f
                    color = Color.argb(18, 255, 255, 255)
                }
                val cx = w * 0.5f
                val cy = h * 0.47f
                for (r in 360..1180 step 42) {
                    canvas.drawCircle(cx, cy, r.toFloat(), groovePaint)
                }
            }

            ShareStudioTheme.EDITORIAL -> {
                val base = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, h,
                        intArrayOf(
                            Color.parseColor("#1D161A"),
                            Color.parseColor("#121015"),
                            Color.parseColor("#0A090C")
                        ),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, base)

                val warmAccent = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w * 0.5f, h * 0.25f, w * 0.95f,
                        intArrayOf(
                            Color.argb(92, 0xC6, 0x8F, 0x62),
                            Color.argb(38, Color.red(primaryColor), Color.green(primaryColor), Color.blue(primaryColor)),
                            Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, warmAccent)
            }
        }
    }

    private fun drawCenterpieceLiquidGlassPlaque(
        context: Context,
        canvas: Canvas,
        width: Int,
        height: Int,
        track: Track,
        coverBitmap: Bitmap?,
        palette: AmbientPalette,
        lyricLines: List<String>,
        theme: ShareStudioTheme
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val hasLyrics = lyricLines.isNotEmpty()
        val isTitlePersian = containsPersian(track.title)
        val isArtistPersian = containsPersian(track.artist)

        if (hasLyrics) {
            // --- EXACT 4-REFERENCE-TEMPLATE LAYOUT ("The Hills", "One Dance", "SAD!", "Circles") ---
            // 1. Compact Floating Frosted Liquid Glass Header Pill ONLY
            val cardWidth = w * 0.86f
            val cardLeft = (w - cardWidth) / 2f
            val cardTop = h * 0.26f
            val innerPadH = 42f
            val innerPadV = 38f
            val coverSize = 158f
            val cardHeight = coverSize + innerPadV * 2f
            val cardRect = RectF(cardLeft, cardTop, cardLeft + cardWidth, cardTop + cardHeight)
            val cardCorner = 60f

            // Subtle ambient elevation shadow behind header pill
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(110, 0, 0, 0)
                maskFilter = BlurMaskFilter(52f, BlurMaskFilter.Blur.NORMAL)
            }
            canvas.drawRoundRect(
                RectF(cardRect.left + 6f, cardRect.top + 18f, cardRect.right - 6f, cardRect.bottom + 24f),
                cardCorner,
                cardCorner,
                shadowPaint
            )

            // Frosted translucent dark-grey Liquid Glass fill matching references
            val frostBase = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((0.56f * 255).toInt(), 26, 30, 36)
            }
            canvas.drawRoundRect(cardRect, cardCorner, cardCorner, frostBase)

            val glassHighlight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cardRect.left, cardRect.top, cardRect.left, cardRect.bottom,
                    intArrayOf(
                        Color.argb((0.16f * 255).toInt(), 255, 255, 255),
                        Color.argb((0.04f * 255).toInt(), 255, 255, 255),
                        Color.argb((0.09f * 255).toInt(), 255, 255, 255)
                    ),
                    floatArrayOf(0f, 0.50f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(cardRect, cardCorner, cardCorner, glassHighlight)

            // Crisp 1px Specular Liquid Glass Rim
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
                shader = LinearGradient(
                    cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                    intArrayOf(
                        Color.argb(136, 255, 255, 255),
                        Color.argb(46, 255, 255, 255),
                        Color.argb(88, 255, 255, 255)
                    ),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(cardRect, cardCorner, cardCorner, borderPaint)

            // Left: Rounded Square Cover Art
            val coverRect = RectF(
                cardRect.left + innerPadH,
                cardRect.top + innerPadV,
                cardRect.left + innerPadH + coverSize,
                cardRect.top + innerPadV + coverSize
            )
            drawRoundedBitmapOrPlaceholder(
                canvas = canvas,
                bmp = coverBitmap,
                rect = coverRect,
                cornerRadius = 26f,
                fallbackColor = toAndroidColor(palette.primary, 1f)
            )

            // Right: Two subtle frosted circular glass emblems (Star & ...)
            val circleRadius = 36f
            val moreCenterX = cardRect.right - innerPadH - circleRadius
            val starCenterX = moreCenterX - (circleRadius * 2f + 22f)
            val accentCenterY = coverRect.centerY()

            val accentFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(42, 255, 255, 255)
            }
            canvas.drawCircle(starCenterX, accentCenterY, circleRadius, accentFillPaint)
            canvas.drawCircle(moreCenterX, accentCenterY, circleRadius, accentFillPaint)

            // 3 dots inside right circle
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 255, 255, 255) }
            canvas.drawCircle(moreCenterX - 14f, accentCenterY, 4.2f, dotPaint)
            canvas.drawCircle(moreCenterX, accentCenterY, 4.2f, dotPaint)
            canvas.drawCircle(moreCenterX + 14f, accentCenterY, 4.2f, dotPaint)

            // Star inside left circle
            val starGlyphPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(235, 255, 255, 255)
                textSize = 40f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(if (track.isFavorite) "★" else "☆", starCenterX, accentCenterY + 14f, starGlyphPaint)

            // Middle: Bold White Song Title + subtle badge + Muted Artist
            val textLeft = coverRect.right + 32f
            val availableTextW = (starCenterX - circleRadius - 24f - textLeft).coerceAtLeast(120f)

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 46f
                typeface = loadStoryTypeface(context, isPersian = isTitlePersian, style = Typeface.BOLD)
            }
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((0.72f * 255).toInt(), 255, 255, 255)
                textSize = 37f
                typeface = loadStoryTypeface(context, isPersian = isArtistPersian, style = Typeface.NORMAL)
            }

            val cleanTitle = TextUtils.ellipsize(track.title, titlePaint, availableTextW - 44f, TextUtils.TruncateAt.END).toString()
            val cleanArtist = TextUtils.ellipsize(track.artist, artistPaint, availableTextW, TextUtils.TruncateAt.END).toString()

            canvas.drawText(cleanTitle, textLeft, coverRect.centerY() - 8f, titlePaint)
            canvas.drawText(cleanArtist, textLeft, coverRect.centerY() + 42f, artistPaint)

            // Tiny frosted badge next to title
            val titleW = titlePaint.measureText(cleanTitle)
            val badgeSize = 34f
            val badgeLeft = (textLeft + titleW + 14f).coerceAtMost(starCenterX - circleRadius - 48f)
            val badgeTop = coverRect.centerY() - 38f
            val badgeRect = RectF(badgeLeft, badgeTop, badgeLeft + badgeSize, badgeTop + badgeSize)
            canvas.drawRoundRect(badgeRect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(145, 255, 255, 255)
            })
            val badgeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(20, 24, 32)
                textSize = 22f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText("A", badgeRect.centerX(), badgeRect.centerY() + 8f, badgeTextPaint)

            // 2. UNBOXED Bold High-Contrast White Lyrics Directly Over Blurred Album Artwork Below Header Pill!
            val formattedQuote = lyricLines.joinToString("\n")
            val isPersianQuote = containsPersian(formattedQuote)

            val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = if (isPersianQuote) 68f else 72f
                typeface = loadStoryTypeface(context, isPersian = isPersianQuote, style = Typeface.BOLD)
                setShadowLayer(22f, 0f, 5f, Color.argb(148, 0, 0, 0))
            }

            val lyricLayout = StaticLayout.Builder
                .obtain(formattedQuote, 0, formattedQuote.length, lyricPaint, cardWidth.toInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(
                    if (isPersianQuote) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR
                )
                .setLineSpacing(24f, if (isPersianQuote) 1.24f else 1.14f)
                .setIncludePad(false)
                .build()

            val lyricsTopY = cardRect.bottom + 92f
            canvas.save()
            canvas.translate(cardLeft, lyricsTopY)
            lyricLayout.draw(canvas)
            canvas.restore()
        } else {
            // --- Cover Only Mode: Clean Floating Liquid Glass Card Centered ---
            val cardWidth = w * 0.76f
            val innerPad = 50f
            val contentWidth = cardWidth - innerPad * 2f
            val coverSize = contentWidth
            val cardHeight = innerPad + coverSize + 58f + 62f + 16f + 46f + innerPad
            val cardLeft = (w - cardWidth) / 2f
            val cardTop = (h - cardHeight) / 2f
            val cardRect = RectF(cardLeft, cardTop, cardLeft + cardWidth, cardTop + cardHeight)
            val cardCorner = 62f

            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(128, 0, 0, 0)
                maskFilter = BlurMaskFilter(62f, BlurMaskFilter.Blur.NORMAL)
            }
            canvas.drawRoundRect(
                RectF(cardRect.left + 8f, cardRect.top + 24f, cardRect.right - 8f, cardRect.bottom + 28f),
                cardCorner,
                cardCorner,
                shadowPaint
            )

            canvas.drawRoundRect(
                cardRect, cardCorner, cardCorner,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((0.56f * 255).toInt(), 26, 30, 36) }
            )
            canvas.drawRoundRect(
                cardRect, cardCorner, cardCorner,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        cardRect.left, cardRect.top, cardRect.left, cardRect.bottom,
                        intArrayOf(
                            Color.argb((0.16f * 255).toInt(), 255, 255, 255),
                            Color.argb((0.05f * 255).toInt(), 255, 255, 255),
                            Color.argb((0.10f * 255).toInt(), 255, 255, 255)
                        ),
                        floatArrayOf(0f, 0.52f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
            )
            canvas.drawRoundRect(
                cardRect, cardCorner, cardCorner,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 3f
                    shader = LinearGradient(
                        cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                        intArrayOf(
                            Color.argb(136, 255, 255, 255),
                            Color.argb(46, 255, 255, 255),
                            Color.argb(88, 255, 255, 255)
                        ),
                        floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
            )

            val coverRect = RectF(
                cardRect.left + innerPad,
                cardRect.top + innerPad,
                cardRect.left + innerPad + coverSize,
                cardRect.top + innerPad + coverSize
            )
            drawRoundedBitmapOrPlaceholder(
                canvas = canvas,
                bmp = coverBitmap,
                rect = coverRect,
                cornerRadius = 46f,
                fallbackColor = toAndroidColor(palette.primary, 1f)
            )

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 56f
                textAlign = Paint.Align.CENTER
                typeface = loadStoryTypeface(context, isPersian = isTitlePersian, style = Typeface.BOLD)
            }
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((0.72f * 255).toInt(), 255, 255, 255)
                textSize = 40f
                textAlign = Paint.Align.CENTER
                typeface = loadStoryTypeface(context, isPersian = isArtistPersian, style = Typeface.NORMAL)
            }

            val cleanTitle = TextUtils.ellipsize(track.title, titlePaint, coverSize, TextUtils.TruncateAt.END).toString()
            val cleanArtist = TextUtils.ellipsize(track.artist, artistPaint, coverSize, TextUtils.TruncateAt.END).toString()

            val titleBaselineY = coverRect.bottom + 88f
            canvas.drawText(cleanTitle, cardRect.centerX(), titleBaselineY, titlePaint)
            canvas.drawText(cleanArtist, cardRect.centerX(), titleBaselineY + 54f, artistPaint)
        }
    }

    private fun drawMinimalAuraBrandingPill(
        context: Context,
        canvas: Canvas,
        width: Int,
        height: Int,
        isLyricsMode: Boolean
    ) {
        val w = width.toFloat()
        val h = height.toFloat()

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 255, 255, 255)
            textSize = 31f
            typeface = loadStoryTypeface(context, isPersian = false, style = Typeface.BOLD)
            letterSpacing = 0.16f
        }
        val label = "AURA MUSIC"
        val textWidth = textPaint.measureText(label)
        val iconWidth = 42f
        val iconGap = 18f
        val padH = 38f
        val padV = 22f

        val pillWidth = padH * 2f + iconWidth + iconGap + textWidth
        val pillHeight = 40f + padV * 2f
        val pillLeft = (w - pillWidth) / 2f
        val pillBottom = h - 126f
        val pillTop = pillBottom - pillHeight
        val pillRect = RectF(pillLeft, pillTop, pillLeft + pillWidth, pillBottom)
        val pillRadius = pillHeight / 2f

        val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((0.15f * 255).toInt(), 255, 255, 255)
        }
        canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillBgPaint)

        val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb((0.30f * 255).toInt(), 255, 255, 255)
        }
        canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillBorderPaint)

        val fm = textPaint.fontMetrics
        val textBaseline = pillRect.centerY() - (fm.ascent + fm.descent) / 2f
        val eqCenterY = pillRect.centerY()
        val barHeights = floatArrayOf(12f, 24f, 34f, 20f, 28f, 14f)
        val eqBarW = 4.2f
        val eqBarGap = 3.0f
        val eqPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 255, 255, 255)
        }

        if (isLyricsMode) {
            val textX = pillRect.left + padH
            canvas.drawText(label, textX, textBaseline, textPaint)
            val eqStartX = textX + textWidth + iconGap
            for (i in barHeights.indices) {
                val bh = barHeights[i]
                val bx = eqStartX + i * (eqBarW + eqBarGap)
                canvas.drawRoundRect(
                    RectF(bx, eqCenterY - bh / 2f, bx + eqBarW, eqCenterY + bh / 2f),
                    eqBarW / 2f, eqBarW / 2f, eqPaint
                )
            }
        } else {
            val eqStartX = pillRect.left + padH
            for (i in barHeights.indices) {
                val bh = barHeights[i]
                val bx = eqStartX + i * (eqBarW + eqBarGap)
                canvas.drawRoundRect(
                    RectF(bx, eqCenterY - bh / 2f, bx + eqBarW, eqCenterY + bh / 2f),
                    eqBarW / 2f, eqBarW / 2f, eqPaint
                )
            }
            canvas.drawText(label, eqStartX + iconWidth + iconGap, textBaseline, textPaint)
        }
    }

    private fun toAndroidColor(composeColor: androidx.compose.ui.graphics.Color, alphaMultiplier: Float): Int {
        val a = ((composeColor.alpha * alphaMultiplier) * 255f).toInt().coerceIn(0, 255)
        val r = (composeColor.red * 255f).toInt().coerceIn(0, 255)
        val g = (composeColor.green * 255f).toInt().coerceIn(0, 255)
        val b = (composeColor.blue * 255f).toInt().coerceIn(0, 255)
        return Color.argb(a, r, g, b)
    }

    private fun drawRoundedBitmapOrPlaceholder(
        canvas: Canvas,
        bmp: Bitmap?,
        rect: RectF,
        cornerRadius: Float,
        fallbackColor: Int
    ) {
        if (bmp != null) {
            val path = Path().apply {
                addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(path)
            val srcRatio = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
            val dstRatio = rect.width() / rect.height().coerceAtLeast(1f)
            val srcRect = if (srcRatio > dstRatio) {
                val newW = (bmp.height * dstRatio).toInt()
                val xOff = (bmp.width - newW) / 2
                Rect(xOff, 0, xOff + newW, bmp.height)
            } else {
                val newH = (bmp.width / dstRatio).toInt()
                val yOff = (bmp.height - newH) / 2
                Rect(0, yOff, bmp.width, yOff + newH)
            }
            canvas.drawBitmap(bmp, srcRect, rect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            canvas.restore()
        } else {
            val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fallbackColor
            }
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, fallbackPaint)
            val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = rect.width() * 0.30f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("A", rect.centerX(), rect.centerY() + rect.width() * 0.1f, notePaint)
        }
    }

    fun createHeavyBlurredBitmap(source: Bitmap, targetW: Int = 180, targetH: Int = 320, radius: Int = 26): Bitmap {
        val safeSrc = if (source.config == Bitmap.Config.HARDWARE) {
            source.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            source
        }
        val scaled = Bitmap.createScaledBitmap(safeSrc, targetW, targetH, true)
        val bitmap = scaled.copy(Bitmap.Config.ARGB_8888, true)
        if (radius < 1) return bitmap

        val w = bitmap.width
        val h = bitmap.height
        val pix = IntArray(w * h)
        bitmap.getPixels(pix, 0, w, 0, 0, w, h)

        val wm = w - 1
        val hm = h - 1
        val wh = w * h
        val div = radius + radius + 1

        val r = IntArray(wh)
        val g = IntArray(wh)
        val b = IntArray(wh)
        var rsum: Int
        var gsum: Int
        var bsum: Int
        var x: Int
        var y: Int
        var i: Int
        var p: Int
        var yp: Int
        var yi: Int
        var yw: Int
        val vmin = IntArray(max(w, h))

        var divsum = (div + 1) shr 1
        divsum *= divsum
        val dv = IntArray(256 * divsum)
        for (idx in dv.indices) {
            dv[idx] = idx / divsum
        }

        yi = 0
        yw = 0

        val stack = Array(div) { IntArray(3) }
        var stackpointer: Int
        var stackstart: Int
        var sir: IntArray
        var rbs: Int
        val r1 = radius + 1
        var routsum: Int
        var goutsum: Int
        var boutsum: Int
        var rinsum: Int
        var ginsum: Int
        var binsum: Int

        y = 0
        while (y < h) {
            bsum = 0
            gsum = 0
            rsum = 0
            boutsum = 0
            goutsum = 0
            routsum = 0
            binsum = 0
            ginsum = 0
            rinsum = 0
            i = -radius
            while (i <= radius) {
                p = pix[yi + min(wm, max(i, 0))]
                sir = stack[i + radius]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff
                rbs = r1 - abs(i)
                rsum += sir[0] * rbs
                gsum += sir[1] * rbs
                bsum += sir[2] * rbs
                if (i > 0) {
                    rinsum += sir[0]
                    ginsum += sir[1]
                    binsum += sir[2]
                } else {
                    routsum += sir[0]
                    goutsum += sir[1]
                    boutsum += sir[2]
                }
                i++
            }
            stackpointer = radius

            x = 0
            while (x < w) {
                r[yi] = dv[rsum]
                g[yi] = dv[gsum]
                b[yi] = dv[bsum]

                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum

                stackstart = stackpointer - radius + div
                sir = stack[stackstart % div]

                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]

                if (y == 0) {
                    vmin[x] = min(x + radius + 1, wm)
                }
                p = pix[yw + vmin[x]]

                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff

                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]

                rsum += rinsum
                gsum += ginsum
                bsum += binsum

                stackpointer = (stackpointer + 1) % div
                sir = stack[stackpointer % div]

                routsum += sir[0]
                goutsum += sir[1]
                boutsum += sir[2]

                rinsum -= sir[0]
                ginsum -= sir[1]
                binsum -= sir[2]

                yi++
                x++
            }
            yw += w
            y++
        }
        x = 0
        while (x < w) {
            bsum = 0
            gsum = 0
            rsum = 0
            boutsum = 0
            goutsum = 0
            routsum = 0
            binsum = 0
            ginsum = 0
            rinsum = 0
            yp = -radius * w
            i = -radius
            while (i <= radius) {
                yi = max(0, yp) + x
                sir = stack[i + radius]
                sir[0] = r[yi]
                sir[1] = g[yi]
                sir[2] = b[yi]
                rbs = r1 - abs(i)
                rsum += r[yi] * rbs
                gsum += g[yi] * rbs
                bsum += b[yi] * rbs
                if (i > 0) {
                    rinsum += sir[0]
                    ginsum += sir[1]
                    binsum += sir[2]
                } else {
                    routsum += sir[0]
                    goutsum += sir[1]
                    boutsum += sir[2]
                }
                if (i < hm) {
                    yp += w
                }
                i++
            }
            yi = x
            stackpointer = radius
            y = 0
            while (y < h) {
                pix[yi] = (-0x1000000 and pix[yi]) or (dv[rsum] shl 16) or (dv[gsum] shl 8) or dv[bsum]

                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum

                stackstart = stackpointer - radius + div
                sir = stack[stackstart % div]

                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]

                if (x == 0) {
                    vmin[y] = min(y + r1, hm) * w
                }
                p = x + vmin[y]

                sir[0] = r[p]
                sir[1] = g[p]
                sir[2] = b[p]

                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]

                rsum += rinsum
                gsum += ginsum
                bsum += binsum

                stackpointer = (stackpointer + 1) % div
                sir = stack[stackpointer]

                routsum += sir[0]
                goutsum += sir[1]
                boutsum += sir[2]

                rinsum -= sir[0]
                ginsum -= sir[1]
                binsum -= sir[2]

                yi += w
                y++
            }
            x++
        }

        bitmap.setPixels(pix, 0, w, 0, 0, w, h)
        return bitmap
    }
}
