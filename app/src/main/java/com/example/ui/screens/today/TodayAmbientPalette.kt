package com.example.ui.screens.today

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import com.example.data.PhotoItemEntity
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGround
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalMotion
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lightweight LRU cache of extracted dominant pigment swatches per photo ID so cross-chapter
 * ambient color transitions and the End Colophon palette strip never re-decode bitmaps.
 */
private object TodaySwatchCache {
    private const val MAX_ENTRIES = 64
    private val map = object : LinkedHashMap<Long, Color>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Color>?): Boolean =
            size > MAX_ENTRIES
    }

    @Synchronized
    fun get(id: Long): Color? = map[id]

    @Synchronized
    fun put(id: Long, color: Color) {
        map[id] = color
    }
}

private val SeasonalEditorialPigments = listOf(
    Color(0xFF8A4B38), // Warm terracotta
    Color(0xFF3E6359), // Cypress jade
    Color(0xFF96723B), // Ochre gold
    Color(0xFF3D526B), // Twilight slate
    Color(0xFF7A4E5D), // Plum rose
    Color(0xFF566B4E)  // Olive moss
)

/** Deterministic editorial film pigment used when a photo URI cannot be decoded into pixels. */
internal fun fallbackEditorialSwatch(photo: PhotoItemEntity): Color {
    val seasonSeed = when (photo.month) {
        3, 4, 5 -> 5
        6, 7, 8 -> 1
        9, 10, 11 -> 0
        else -> 3
    }
    val hash = abs((photo.id * 31L + photo.year * 17L + photo.day * 7L).toInt())
    val index = (seasonSeed + hash) % SeasonalEditorialPigments.size
    return SeasonalEditorialPigments[index]
}

/** Extracts a balanced editorial pigment swatch from a tiny 24×24 downsample of [photo]. */
internal suspend fun extractPhotoSwatch(context: Context, photo: PhotoItemEntity): Color {
    TodaySwatchCache.get(photo.id)?.let { return it }
    val extracted = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(photo.contentUri)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val minDim = min(bounds.outWidth, bounds.outHeight)
            val sampleSize = max(1, minDim / 24)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
            }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return@runCatching null
            try {
                sampleBalancedSwatch(bitmap)
            } finally {
                bitmap.recycle()
            }
        }.getOrNull()
    } ?: fallbackEditorialSwatch(photo)
    TodaySwatchCache.put(photo.id, extracted)
    return extracted
}

private fun sampleBalancedSwatch(bitmap: android.graphics.Bitmap): Color? {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return null
    val stepX = max(1, width / 12)
    val stepY = max(1, height / 12)
    var weightedR = 0f
    var weightedG = 0f
    var weightedB = 0f
    var totalWeight = 0f
    val hsv = FloatArray(3)
    var y = 0
    while (y < height) {
        var x = 0
        while (x < width) {
            val pixel = bitmap.getPixel(x, y)
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            android.graphics.Color.RGBToHSV(r, g, b, hsv)
            val sat = hsv[1]
            val value = hsv[2]
            if (value in 0.14f..0.90f) {
                val weight = 0.35f + sat * 1.4f
                weightedR += r * weight
                weightedG += g * weight
                weightedB += b * weight
                totalWeight += weight
            }
            x += stepX
        }
        y += stepY
    }
    if (totalWeight <= 0f) return null
    val avgR = (weightedR / totalWeight).toInt().coerceIn(0, 255)
    val avgG = (weightedG / totalWeight).toInt().coerceIn(0, 255)
    val avgB = (weightedB / totalWeight).toInt().coerceIn(0, 255)
    return Color(red = avgR / 255f, green = avgG / 255f, blue = avgB / 255f, alpha = 1f)
}

@Composable
internal fun rememberPhotoAmbientSwatch(photo: PhotoItemEntity?): Color {
    val context = LocalContext.current
    val fallbackGold = DecoGold
    val initial = remember(photo?.id, fallbackGold) {
        photo?.let { TodaySwatchCache.get(it.id) ?: fallbackEditorialSwatch(it) } ?: fallbackGold
    }
    var swatch by remember(photo?.id) { mutableStateOf(initial) }
    LaunchedEffect(photo?.id) {
        if (photo != null) {
            swatch = extractPhotoSwatch(context, photo)
        }
    }
    return swatch
}

@Composable
internal fun rememberIssuePaletteStrip(photos: List<PhotoItemEntity>): List<Color> {
    val context = LocalContext.current
    val samplePhotos = remember(photos) { photos.distinctBy { it.id }.take(7) }
    val initial = remember(samplePhotos) {
        samplePhotos.map { TodaySwatchCache.get(it.id) ?: fallbackEditorialSwatch(it) }
    }
    var colors by remember(samplePhotos) { mutableStateOf(initial) }
    LaunchedEffect(samplePhotos) {
        if (samplePhotos.isEmpty()) {
            colors = emptyList()
        } else {
            colors = samplePhotos.map { extractPhotoSwatch(context, it) }
        }
    }
    return colors
}

/**
 * Full-bleed darkroom ambient canvas that bridges every Today chapter with a subtle, continuously
 * interpolated wash derived from the active chapter's lead photograph.
 */
@Composable
internal fun TodayAmbientCanvas(
    activePhoto: PhotoItemEntity?,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val motion = LocalMotion.current
    val ground = DecoGround
    val rawSwatch = rememberPhotoAmbientSwatch(activePhoto)
    val targetWash = remember(rawSwatch, ground, isDark) {
        val blendFraction = if (isDark) 0.24f else 0.13f
        lerp(ground, rawSwatch, blendFraction)
    }
    val animatedWash by animateColorAsState(
        targetValue = targetWash,
        animationSpec = tween(durationMillis = if (motion.reduced) 0 else 420),
        label = "today_ambient_wash"
    )
    val animatedAccent by animateColorAsState(
        targetValue = rawSwatch,
        animationSpec = tween(durationMillis = if (motion.reduced) 0 else 420),
        label = "today_ambient_accent"
    )
    Box(modifier.fillMaxSize().background(ground)) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    0f to animatedWash,
                    0.52f to ground,
                    1f to lerp(ground, animatedWash, 0.72f)
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animatedAccent.copy(alpha = if (isDark) 0.14f else 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.24f),
                    radius = size.maxDimension * 0.62f
                ),
                radius = size.maxDimension * 0.62f,
                center = Offset(size.width * 0.5f, size.height * 0.24f)
            )
        }
    }
}
