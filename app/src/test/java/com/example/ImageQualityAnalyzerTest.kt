package com.example

import com.example.data.smarttag.ImageQualityAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageQualityAnalyzerTest {

    @Test
    fun crispHighContrastPatternScoresHighAndCrisp() {
        val width = 48
        val height = 48
        val luma = DoubleArray(width * height) { idx ->
            val x = idx % width
            val y = idx / width
            if (((x / 2) + (y / 2)) % 2 == 0) 210.0 else 45.0
        }
        val result = ImageQualityAnalyzer.analyzeLuminanceGrid(luma, width, height)
        assertNotNull(result)
        assertEquals(ImageQualityAnalyzer.VARIANT_CRISP, result!!.visualVariant)
        assertTrue("Expected crisp score >= 65, got ${result.qualityScore}", result.qualityScore >= 65)
    }

    @Test
    fun smoothBlurryGradientClassifiesAsBlurry() {
        val width = 48
        val height = 48
        val luma = DoubleArray(width * height) { idx ->
            val x = idx % width
            110.0 + (x.toDouble() / width) * 20.0
        }
        val result = ImageQualityAnalyzer.analyzeLuminanceGrid(luma, width, height)
        assertNotNull(result)
        assertEquals(ImageQualityAnalyzer.VARIANT_BLURRY, result!!.visualVariant)
        assertTrue("Expected blurry score < 58, got ${result.qualityScore}", result.qualityScore < 58)
    }

    @Test
    fun underexposedDarkImageClassifiesAsDark() {
        val width = 48
        val height = 48
        val luma = DoubleArray(width * height) { idx ->
            val x = idx % width
            val y = idx / width
            if ((x + y) % 5 == 0) 20.0 else 8.0
        }
        val result = ImageQualityAnalyzer.analyzeLuminanceGrid(luma, width, height)
        assertNotNull(result)
        assertEquals(ImageQualityAnalyzer.VARIANT_DARK, result!!.visualVariant)
        assertTrue("Expected dark score < 58, got ${result.qualityScore}", result.qualityScore < 58)
    }

    @Test
    fun overexposedWhiteoutImageClassifiesAsOverexposed() {
        val width = 48
        val height = 48
        val luma = DoubleArray(width * height) { idx ->
            val x = idx % width
            val y = idx / width
            if ((x + y) % 5 == 0) 235.0 else 250.0
        }
        val result = ImageQualityAnalyzer.analyzeLuminanceGrid(luma, width, height)
        assertNotNull(result)
        assertEquals(ImageQualityAnalyzer.VARIANT_OVEREXPOSED, result!!.visualVariant)
        assertTrue("Expected overexposed score < 58, got ${result.qualityScore}", result.qualityScore < 58)
    }

    @Test
    fun tinyGridReturnsNullSafely() {
        val luma = DoubleArray(9) { 128.0 }
        assertNull(ImageQualityAnalyzer.analyzeLuminanceGrid(luma, 3, 3))
    }
}
