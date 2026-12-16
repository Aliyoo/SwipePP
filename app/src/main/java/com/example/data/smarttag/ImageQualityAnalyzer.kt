package com.example.data.smarttag

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * On-device perceptual image quality assessment (sharpness, exposure, dynamic range).
 *
 * Uses central-region Laplacian variance for blur detection and luminance distribution
 * statistics for underexposure/overexposure detection. Runs in ~1–2 ms on a downsampled
 * working grid without native or ML dependencies.
 */
data class ImageQualityAssessment(
    val qualityScore: Int,
    val visualVariant: String,
    val sharpnessVariance: Double,
    val meanLuminance: Double,
    val contrastStdDev: Double
)

object ImageQualityAnalyzer {

    const val VARIANT_CRISP = "CRISP"
    const val VARIANT_BLURRY = "BLURRY"
    const val VARIANT_DARK = "DARK"
    const val VARIANT_OVEREXPOSED = "OVEREXPOSED"

    private const val TARGET_MAX_DIM = 160
    private const val BLUR_LAPLACIAN_THRESHOLD = 18.0
    private const val DARK_MEAN_THRESHOLD = 32.0
    private const val DARK_PIXEL_RATIO_THRESHOLD = 0.72
    private const val OVEREXPOSED_MEAN_THRESHOLD = 228.0
    private const val OVEREXPOSED_PIXEL_RATIO_THRESHOLD = 0.72

    fun analyze(bitmap: Bitmap): ImageQualityAssessment? {
        val srcW = bitmap.width
        val srcH = bitmap.height
        if (srcW < 8 || srcH < 8) return null

        val step = (maxOf(srcW, srcH) / TARGET_MAX_DIM).coerceAtLeast(1)
        val gridW = (srcW / step).coerceAtLeast(4)
        val gridH = (srcH / step).coerceAtLeast(4)

        val rowPixels = IntArray(srcW)
        val luma = DoubleArray(gridW * gridH)
        for (gy in 0 until gridH) {
            val sy = (gy * step).coerceAtMost(srcH - 1)
            bitmap.getPixels(rowPixels, 0, srcW, 0, sy, srcW, 1)
            val rowOffset = gy * gridW
            for (gx in 0 until gridW) {
                val sx = (gx * step).coerceAtMost(srcW - 1)
                val argb = rowPixels[sx]
                val r = (argb ushr 16) and 0xFF
                val g = (argb ushr 8) and 0xFF
                val b = argb and 0xFF
                luma[rowOffset + gx] = 0.299 * r + 0.587 * g + 0.114 * b
            }
        }
        return analyzeLuminanceGrid(luma, gridW, gridH)
    }

    /**
     * Pure JVM entry point over a [0..255] luminance grid of size [width] x [height].
     */
    internal fun analyzeLuminanceGrid(
        luma: DoubleArray,
        width: Int,
        height: Int
    ): ImageQualityAssessment? {
        if (width < 4 || height < 4 || luma.size < width * height) return null

        val total = width * height
        var sum = 0.0
        var sumSq = 0.0
        var darkCount = 0
        var brightCount = 0
        for (i in 0 until total) {
            val v = luma[i].coerceIn(0.0, 255.0)
            sum += v
            sumSq += v * v
            if (v < 24.0) darkCount++
            if (v > 236.0) brightCount++
        }
        val meanLuma = sum / total
        val varianceLuma = (sumSq / total - meanLuma * meanLuma).coerceAtLeast(0.0)
        val stdLuma = sqrt(varianceLuma)
        val darkRatio = darkCount.toDouble() / total
        val brightRatio = brightCount.toDouble() / total

        // Evaluate 4-neighbor Laplacian on the central 80% region to ignore borders/letterboxing.
        val xStart = (width / 10).coerceAtLeast(1)
        val xEnd = (width - width / 10).coerceAtMost(width - 1)
        val yStart = (height / 10).coerceAtLeast(1)
        val yEnd = (height - height / 10).coerceAtMost(height - 1)

        var lapSum = 0.0
        var lapSumSq = 0.0
        var lapCount = 0
        for (y in yStart until yEnd) {
            val row = y * width
            for (x in xStart until xEnd) {
                val center = luma[row + x]
                val lap = -4.0 * center +
                    luma[row + x - 1] +
                    luma[row + x + 1] +
                    luma[row - width + x] +
                    luma[row + width + x]
                lapSum += lap
                lapSumSq += lap * lap
                lapCount++
            }
        }
        val lapMean = if (lapCount > 0) lapSum / lapCount else 0.0
        val lapVariance = if (lapCount > 0) {
            (lapSumSq / lapCount - lapMean * lapMean).coerceAtLeast(0.0)
        } else {
            0.0
        }

        val isDark = meanLuma < DARK_MEAN_THRESHOLD && darkRatio > DARK_PIXEL_RATIO_THRESHOLD
        val isOverexposed = meanLuma > OVEREXPOSED_MEAN_THRESHOLD && brightRatio > OVEREXPOSED_PIXEL_RATIO_THRESHOLD
        val isBlurry = !isDark && !isOverexposed && lapVariance < BLUR_LAPLACIAN_THRESHOLD

        val variant = when {
            isDark -> VARIANT_DARK
            isOverexposed -> VARIANT_OVEREXPOSED
            isBlurry -> VARIANT_BLURRY
            else -> VARIANT_CRISP
        }

        // Sharpness score: log-scaled from Laplacian variance [1..800+] -> [0..55]
        val sharpnessNorm = (ln(lapVariance + 1.0) / ln(500.0)).coerceIn(0.0, 1.0)
        val sharpnessPts = sharpnessNorm * 55.0

        // Exposure score: ideal mean luminance around 115..140 -> [0..25]
        val exposureDist = abs(meanLuma - 125.0) / 125.0
        val exposurePts = (1.0 - exposureDist.coerceIn(0.0, 1.0)) * 25.0

        // Contrast score: healthy std dev around 45..70 -> [0..18]
        val contrastNorm = (stdLuma / 60.0).coerceIn(0.0, 1.0)
        val contrastPts = contrastNorm * 18.0

        var rawScore = (sharpnessPts + exposurePts + contrastPts).roundToInt()
        rawScore = when (variant) {
            VARIANT_DARK -> rawScore.coerceIn(22, 48)
            VARIANT_OVEREXPOSED -> rawScore.coerceIn(24, 50)
            VARIANT_BLURRY -> rawScore.coerceIn(26, 54)
            else -> rawScore.coerceIn(58, 98)
        }

        return ImageQualityAssessment(
            qualityScore = rawScore,
            visualVariant = variant,
            sharpnessVariance = lapVariance,
            meanLuminance = meanLuma,
            contrastStdDev = stdLuma
        )
    }
}
