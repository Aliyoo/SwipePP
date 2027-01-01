package com.example.data.smarttag

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.example.data.PhotoItemEntity
import com.example.data.PhotoVisualFingerprintEntity
import com.example.data.ocrSourceSignature
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Zero-model, on-device perceptual visual fingerprint extractor.
 *
 * Produces three compact, complementary signals (~40 bytes total per photo):
 * - 64-bit horizontal gradient hash (dHash): robust against exposure, gamma, and JPEG recompression.
 * - 64-bit structural mean hash (aHash): captures global layout & framing similarity.
 * - 27-byte 3x3 spatial RGB color signature: distinguishes different scenes that happen to share
 *   a luminance profile while staying tolerant to small framing shifts in retakes.
 */
data class VisualFingerprintData(
    val dHash64: Long,
    val aHash64: Long,
    val colorSignature: ByteArray,
    val aspectMilli: Int
)

data class VisualFingerprintSimilarity(
    val dHashDistance: Int,
    val aHashDistance: Int,
    val colorSimilarity: Float,
    val aspectRatioCompatible: Boolean,
    val visualScore: Float,
    val isExactOrNearDuplicate: Boolean
)

object VisualFingerprintExtractor {
    const val FINGERPRINT_VERSION = 1
    const val COLOR_SIGNATURE_BYTES = 27 // 3x3 grid * 3 channels (R, G, B)
    private const val DECODE_TARGET_PX = 96

    fun extract(context: Context, photo: PhotoItemEntity): PhotoVisualFingerprintEntity? {
        if (photo.isVideo) return null
        val bitmap = decodeSmallBitmap(context, photo) ?: return null
        return try {
            val data = extractFromBitmap(bitmap) ?: return null
            PhotoVisualFingerprintEntity(
                photoId = photo.id,
                sourceSignature = photo.ocrSourceSignature(),
                dHash64 = data.dHash64,
                aHash64 = data.aHash64,
                colorSignature = data.colorSignature,
                aspectMilli = data.aspectMilli,
                fingerprintVersion = FINGERPRINT_VERSION,
                updatedAtMillis = System.currentTimeMillis()
            )
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    fun extractFromBitmap(bitmap: Bitmap): VisualFingerprintData? {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 4 || h < 4) return null

        val gridW = 18
        val gridH = 16
        val scaled = if (w == gridW && h == gridH) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, gridW, gridH, true)
        }
        return try {
            val pixels = IntArray(gridW * gridH)
            scaled.getPixels(pixels, 0, gridW, 0, 0, gridW, gridH)
            val aspectMilli = ((w.toLong() * 1000L) / h.coerceAtLeast(1)).toInt().coerceIn(100, 10_000)
            extractFromArgbGrid(pixels, gridW, gridH, aspectMilli)
        } finally {
            if (scaled !== bitmap && !scaled.isRecycled) scaled.recycle()
        }
    }

    /**
     * Pure JVM extraction over an ARGB grid (recommended 18x16, supports any >=9x8 grid).
     */
    internal fun extractFromArgbGrid(
        argb: IntArray,
        width: Int,
        height: Int,
        aspectMilli: Int
    ): VisualFingerprintData? {
        if (width < 9 || height < 8 || argb.size < width * height) return null

        // 1. Sample 9x8 luminance grid for dHash64
        val luma9x8 = FloatArray(9 * 8)
        for (y in 0 until 8) {
            val sy = ((y + 0.5f) * height / 8f).toInt().coerceIn(0, height - 1)
            for (x in 0 until 9) {
                val sx = ((x + 0.5f) * width / 9f).toInt().coerceIn(0, width - 1)
                luma9x8[y * 9 + x] = argbToLuma(argb[sy * width + sx])
            }
        }
        var dHash = 0L
        var bit = 0
        for (y in 0 until 8) {
            val row = y * 9
            for (x in 0 until 8) {
                if (luma9x8[row + x] >= luma9x8[row + x + 1]) {
                    dHash = dHash or (1L shl bit)
                }
                bit++
            }
        }

        // 2. Sample 8x8 luminance grid for aHash64
        val luma8x8 = FloatArray(64)
        var lumaSum = 0f
        for (y in 0 until 8) {
            val sy = ((y + 0.5f) * height / 8f).toInt().coerceIn(0, height - 1)
            for (x in 0 until 8) {
                val sx = ((x + 0.5f) * width / 8f).toInt().coerceIn(0, width - 1)
                val l = argbToLuma(argb[sy * width + sx])
                luma8x8[y * 8 + x] = l
                lumaSum += l
            }
        }
        val meanLuma = lumaSum / 64f
        var aHash = 0L
        for (i in 0 until 64) {
            if (luma8x8[i] >= meanLuma) {
                aHash = aHash or (1L shl i)
            }
        }

        // 3. 3x3 spatial average RGB signature (27 bytes)
        val colorSig = ByteArray(COLOR_SIGNATURE_BYTES)
        for (cy in 0 until 3) {
            val yStart = (cy * height) / 3
            val yEnd = (((cy + 1) * height) / 3).coerceAtLeast(yStart + 1).coerceAtMost(height)
            for (cx in 0 until 3) {
                val xStart = (cx * width) / 3
                val xEnd = (((cx + 1) * width) / 3).coerceAtLeast(xStart + 1).coerceAtMost(width)
                var rSum = 0L
                var gSum = 0L
                var bSum = 0L
                var count = 0
                for (y in yStart until yEnd) {
                    val rowOffset = y * width
                    for (x in xStart until xEnd) {
                        val p = argb[rowOffset + x]
                        rSum += (p ushr 16) and 0xFF
                        gSum += (p ushr 8) and 0xFF
                        bSum += p and 0xFF
                        count++
                    }
                }
                val cellIdx = (cy * 3 + cx) * 3
                val denom = count.coerceAtLeast(1)
                colorSig[cellIdx] = (rSum / denom).toInt().coerceIn(0, 255).toByte()
                colorSig[cellIdx + 1] = (gSum / denom).toInt().coerceIn(0, 255).toByte()
                colorSig[cellIdx + 2] = (bSum / denom).toInt().coerceIn(0, 255).toByte()
            }
        }

        return VisualFingerprintData(
            dHash64 = dHash,
            aHash64 = aHash,
            colorSignature = colorSig,
            aspectMilli = aspectMilli
        )
    }

    fun compare(
        dHashA: Long,
        aHashA: Long,
        colorA: ByteArray?,
        aspectMilliA: Int,
        dHashB: Long,
        aHashB: Long,
        colorB: ByteArray?,
        aspectMilliB: Int
    ): VisualFingerprintSimilarity {
        val dDist = java.lang.Long.bitCount(dHashA xor dHashB)
        val aDist = java.lang.Long.bitCount(aHashA xor aHashB)
        val colorSim = spatialColorSimilarity(colorA, colorB)
        val aspectOk = isAspectCompatible(aspectMilliA, aspectMilliB)

        val dSim = (1f - dDist / 64f).coerceIn(0f, 1f)
        val aSim = (1f - aDist / 64f).coerceIn(0f, 1f)
        val combined = if (colorSim != null) {
            0.46f * dSim + 0.24f * aSim + 0.30f * colorSim
        } else {
            0.65f * dSim + 0.35f * aSim
        }
        val effectiveColor = colorSim ?: 1f
        val isNearDuplicate = aspectOk && (
            (dDist <= 4 && effectiveColor >= 0.86f) ||
                (dDist <= 7 && aDist <= 8 && effectiveColor >= 0.90f)
            )
        return VisualFingerprintSimilarity(
            dHashDistance = dDist,
            aHashDistance = aDist,
            colorSimilarity = effectiveColor,
            aspectRatioCompatible = aspectOk,
            visualScore = combined,
            isExactOrNearDuplicate = isNearDuplicate
        )
    }

    internal fun spatialColorSimilarity(a: ByteArray?, b: ByteArray?): Float? {
        if (a == null || b == null || a.size != COLOR_SIGNATURE_BYTES || b.size != COLOR_SIGNATURE_BYTES) {
            return null
        }
        var totalDiff = 0L
        for (i in 0 until COLOR_SIGNATURE_BYTES) {
            val va = a[i].toInt() and 0xFF
            val vb = b[i].toInt() and 0xFF
            totalDiff += abs(va - vb)
        }
        val meanDiff = totalDiff.toFloat() / (COLOR_SIGNATURE_BYTES * 255f)
        return (1f - meanDiff * 1.35f).coerceIn(0f, 1f)
    }

    internal fun isAspectCompatible(aspectMilliA: Int, aspectMilliB: Int, toleranceRatio: Float = 0.28f): Boolean {
        if (aspectMilliA <= 0 || aspectMilliB <= 0) return true
        val hi = max(aspectMilliA, aspectMilliB).toFloat()
        val lo = minOf(aspectMilliA, aspectMilliB).toFloat()
        return (hi - lo) / hi <= toleranceRatio
    }

    private fun argbToLuma(argb: Int): Float {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return 0.299f * r + 0.587f * g + 0.114f * b
    }

    private fun decodeSmallBitmap(context: Context, photo: PhotoItemEntity): Bitmap? {
        if (photo.isSample && !photo.drawableName.isNullOrBlank()) {
            val resId = context.resources.getIdentifier(photo.drawableName, "drawable", context.packageName)
            if (resId == 0) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, resId, bounds)
            val sampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            return runCatching { BitmapFactory.decodeResource(context.resources, resId, opts) }.getOrNull()
        }

        val uriStr = photo.contentUri?.takeIf { it.startsWith("content://") } ?: return null
        val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return null
        val resolver = context.contentResolver

        val orientation = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }.getOrNull() ?: return null

        return applyExifOrientation(decoded, orientation)
    }

    private fun computeSampleSize(width: Int, height: Int): Int {
        val longEdge = max(width, height)
        var sample = 1
        while (longEdge / (sample * 2) >= DECODE_TARGET_PX) {
            sample *= 2
        }
        return sample
    }

    private fun applyExifOrientation(source: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return source
        }
        val rotated = runCatching {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        }.getOrNull()
        if (rotated != null && rotated !== source) {
            source.recycle()
            return rotated
        }
        return source
    }
}
