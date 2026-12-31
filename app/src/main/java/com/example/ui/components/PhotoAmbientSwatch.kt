package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.example.data.PhotoItemEntity
import com.example.ui.theme.DecoGold
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Multi-zone editorial pigment extracted from a tiny 24×24 downsample of a photo, paired with its
 * EXIF-normalized [displayAspect] (`width / height`) so archival cotton-paper mats, corner ticks,
 * and head/foot margins adapt with pixel accuracy and never collide with rotated or portrait edges.
 */
@Immutable
internal data class PhotoAmbientTone(
    val dominant: Color,
    val upper: Color,
    val lower: Color,
    val chips: List<Color>,
    val displayAspect: Float? = null
)

private object PhotoAmbientToneCache {
    private const val MAX_ENTRIES = 96
    private val map = object : LinkedHashMap<Long, PhotoAmbientTone>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, PhotoAmbientTone>?): Boolean =
            size > MAX_ENTRIES
    }

    @Synchronized
    fun get(id: Long): PhotoAmbientTone? = map[id]

    @Synchronized
    fun put(id: Long, tone: PhotoAmbientTone) {
        map[id] = tone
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

/**
 * Tames raw photo colors into an archival mineral lithograph gamut before blending with paper or
 * darkroom grounds so neon subjects produce calm, museum-grade tinted mat boards.
 */
internal fun Color.toMineralMatTone(ground: Color, weight: Float, maxSaturation: Float = 0.42f): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(this.toArgb(), hsv)
    hsv[1] = hsv[1].coerceAtMost(maxSaturation)
    hsv[2] = hsv[2].coerceIn(0.22f, 0.78f)
    val mineral = Color(android.graphics.Color.HSVToColor(hsv))
    return lerp(ground, mineral, weight.coerceIn(0f, 1f))
}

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

internal fun fallbackEditorialTone(photo: PhotoItemEntity): PhotoAmbientTone {
    val primary = fallbackEditorialSwatch(photo)
    val baseIdx = SeasonalEditorialPigments.indexOf(primary).coerceAtLeast(0)
    val mid = SeasonalEditorialPigments[(baseIdx + 2) % SeasonalEditorialPigments.size]
    val lower = SeasonalEditorialPigments[(baseIdx + 4) % SeasonalEditorialPigments.size]
    return PhotoAmbientTone(
        dominant = primary,
        upper = primary,
        lower = lower,
        chips = listOf(primary, mid, lower),
        displayAspect = null
    )
}

private fun isExifTransposed(orientation: Int): Boolean =
    orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
        orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
        orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
        orientation == ExifInterface.ORIENTATION_TRANSVERSE

/** Extracts cached multi-zone pigment tone and EXIF-aware display aspect from [photo]. */
internal suspend fun extractPhotoAmbientTone(context: Context, photo: PhotoItemEntity): PhotoAmbientTone {
    PhotoAmbientToneCache.get(photo.id)?.let { return it }
    val extracted = withContext(Dispatchers.IO) {
        runCatching {
            val contentUri = photo.contentUri
            var resolvedAspect: Float? = null
            val bitmap: Bitmap? = if (!contentUri.isNullOrBlank()) {
                val uri = Uri.parse(contentUri)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    null
                } else {
                    val orientation = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { exifStream ->
                            ExifInterface(exifStream).getAttributeInt(
                                ExifInterface.TAG_ORIENTATION,
                                ExifInterface.ORIENTATION_NORMAL
                            )
                        } ?: ExifInterface.ORIENTATION_NORMAL
                    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                    val displayW = if (isExifTransposed(orientation)) bounds.outHeight else bounds.outWidth
                    val displayH = if (isExifTransposed(orientation)) bounds.outWidth else bounds.outHeight
                    if (displayW > 0 && displayH > 0) {
                        resolvedAspect = displayW.toFloat() / displayH.toFloat()
                    }
                    val minDim = min(bounds.outWidth, bounds.outHeight)
                    val sampleSize = max(1, minDim / 24)
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, opts)
                    }
                }
            } else {
                val resId = resolveSampleDrawable(photo.drawableName)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeResource(context.resources, resId, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    null
                } else {
                    resolvedAspect = bounds.outWidth.toFloat() / bounds.outHeight.toFloat()
                    val minDim = min(bounds.outWidth, bounds.outHeight)
                    val sampleSize = max(1, minDim / 24)
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    BitmapFactory.decodeResource(context.resources, resId, opts)
                }
            }
            if (bitmap == null) return@runCatching null
            try {
                sampleTriZoneTone(bitmap)?.copy(displayAspect = resolvedAspect)
            } finally {
                bitmap.recycle()
            }
        }.getOrNull()
    } ?: fallbackEditorialTone(photo)
    PhotoAmbientToneCache.put(photo.id, extracted)
    return extracted
}

/** Extracts a single balanced dominant pigment swatch (reusing the shared tone cache). */
internal suspend fun extractPhotoSwatch(context: Context, photo: PhotoItemEntity): Color =
    extractPhotoAmbientTone(context, photo).dominant

private fun sampleTriZoneTone(bitmap: Bitmap): PhotoAmbientTone? {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return null
    val stepX = max(1, width / 12)
    val stepY = max(1, height / 12)
    val thirdY = max(1, height / 3)
    val twoThirdY = max(2, (height * 2) / 3)

    var allR = 0f; var allG = 0f; var allB = 0f; var allW = 0f
    var topR = 0f; var topG = 0f; var topB = 0f; var topW = 0f
    var midR = 0f; var midG = 0f; var midB = 0f; var midW = 0f
    var botR = 0f; var botG = 0f; var botB = 0f; var botW = 0f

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
            if (value in 0.10f..0.94f) {
                val weight = 0.35f + sat * 1.45f
                allR += r * weight; allG += g * weight; allB += b * weight; allW += weight
                when {
                    y < thirdY -> {
                        topR += r * weight; topG += g * weight; topB += b * weight; topW += weight
                    }
                    y < twoThirdY -> {
                        midR += r * weight; midG += g * weight; midB += b * weight; midW += weight
                    }
                    else -> {
                        botR += r * weight; botG += g * weight; botB += b * weight; botW += weight
                    }
                }
            }
            x += stepX
        }
        y += stepY
    }
    if (allW <= 0f) return null

    fun pack(rSum: Float, gSum: Float, bSum: Float, w: Float, fallback: Color): Color {
        if (w <= 0f) return fallback
        val r = (rSum / w).toInt().coerceIn(0, 255)
        val g = (gSum / w).toInt().coerceIn(0, 255)
        val b = (bSum / w).toInt().coerceIn(0, 255)
        return Color(red = r / 255f, green = g / 255f, blue = b / 255f, alpha = 1f)
    }

    val dominant = pack(allR, allG, allB, allW, Color.Gray)
    val upper = pack(topR, topG, topB, topW, dominant)
    val middle = pack(midR, midG, midB, midW, dominant)
    val lower = pack(botR, botG, botB, botW, dominant)
    return PhotoAmbientTone(
        dominant = dominant,
        upper = upper,
        lower = lower,
        chips = listOf(upper, middle, lower)
    )
}

@Composable
internal fun rememberPhotoAmbientTone(photo: PhotoItemEntity?): PhotoAmbientTone {
    val context = LocalContext.current
    val fallbackGold = DecoGold
    val initial = remember(photo?.id, fallbackGold) {
        photo?.let { PhotoAmbientToneCache.get(it.id) ?: fallbackEditorialTone(it) }
            ?: PhotoAmbientTone(fallbackGold, fallbackGold, fallbackGold, listOf(fallbackGold))
    }
    var tone by remember(photo?.id) { mutableStateOf(initial) }
    LaunchedEffect(photo?.id) {
        if (photo != null) {
            tone = extractPhotoAmbientTone(context, photo)
        }
    }
    return tone
}

@Composable
internal fun rememberPhotoAmbientSwatch(photo: PhotoItemEntity?): Color =
    rememberPhotoAmbientTone(photo).dominant

@Composable
internal fun rememberIssuePaletteStrip(photos: List<PhotoItemEntity>): List<Color> {
    val context = LocalContext.current
    val samplePhotos = remember(photos) { photos.distinctBy { it.id }.take(7) }
    val initial = remember(samplePhotos) {
        samplePhotos.map { PhotoAmbientToneCache.get(it.id)?.dominant ?: fallbackEditorialSwatch(it) }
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
