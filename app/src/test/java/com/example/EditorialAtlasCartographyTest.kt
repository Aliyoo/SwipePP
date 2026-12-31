package com.example

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.luminance
import com.example.data.PhotoItemEntity
import com.example.ui.LocationCluster
import com.example.ui.components.FootprintAtlasFinish
import com.example.ui.components.ProjectedClusterMeta
import com.example.ui.components.atlasColorsFor
import com.example.ui.components.buildAtlasTileColorMatrix
import com.example.ui.components.buildChronologicalJourneyEdges
import com.example.ui.components.computeAtlasScaleBar
import com.example.ui.components.formatDegreeLabel
import com.example.ui.components.latToNormY
import com.example.ui.components.lonToNormX
import com.example.ui.components.normYToLat
import com.example.ui.theme.DarkGround
import com.example.ui.theme.LightFlipYearPalette
import com.example.ui.theme.darkPaletteFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorialAtlasCartographyTest {

    private fun applyMatrix(matrix: ColorMatrix, r: Float, g: Float, b: Float): Color {
        val m = matrix.values
        val r255 = r * 255f
        val g255 = g * 255f
        val b255 = b * 255f
        val outR = ((m[0] * r255 + m[1] * g255 + m[2] * b255 + m[4]) / 255f).coerceIn(0f, 1f)
        val outG = ((m[5] * r255 + m[6] * g255 + m[7] * b255 + m[9]) / 255f).coerceIn(0f, 1f)
        val outB = ((m[10] * r255 + m[11] * g255 + m[12] * b255 + m[14]) / 255f).coerceIn(0f, 1f)
        return Color(outR, outG, outB, 1f)
    }

    @Test
    fun allFourDarkGroundThemesProduceDistinctSyncedAtlasColors() {
        val inkGreen = atlasColorsFor(darkPaletteFor(DarkGround.INK_GREEN), isDark = true)
        val mirrorBlack = atlasColorsFor(darkPaletteFor(DarkGround.MIRROR_BLACK), isDark = true)
        val warmCharcoal = atlasColorsFor(darkPaletteFor(DarkGround.WARM_CHARCOAL), isDark = true)
        val deepIndigo = atlasColorsFor(darkPaletteFor(DarkGround.DEEP_INDIGO), isDark = true)

        assertEquals(darkPaletteFor(DarkGround.MIRROR_BLACK).decoGround, mirrorBlack.ground)
        assertEquals(darkPaletteFor(DarkGround.MIRROR_BLACK).decoMat, mirrorBlack.sheet)
        assertEquals(darkPaletteFor(DarkGround.WARM_CHARCOAL).decoGround, warmCharcoal.ground)
        assertEquals(darkPaletteFor(DarkGround.DEEP_INDIGO).decoGround, deepIndigo.ground)

        // None of the other dark grounds should remain locked to ink-green
        assertNotEquals(inkGreen.ground, mirrorBlack.ground)
        assertNotEquals(inkGreen.sheet, mirrorBlack.sheet)
        assertNotEquals(inkGreen.land, deepIndigo.land)
        assertNotEquals(mirrorBlack.ground, warmCharcoal.ground)
        assertNotEquals(warmCharcoal.ground, deepIndigo.ground)
    }

    @Test
    fun darkEditorialMatrixSinksOceanDarkerThanLandAndKeepsLabelsReadable() {
        for (ground in DarkGround.entries) {
            val palette = darkPaletteFor(ground)
            for (finish in listOf(FootprintAtlasFinish.EDITORIAL, FootprintAtlasFinish.ENGRAVING)) {
                val matrix = buildAtlasTileColorMatrix(palette, isDark = true, finish = finish)
                val landOut = applyMatrix(matrix, 0.96f, 0.96f, 0.96f)
                val oceanOut = applyMatrix(matrix, 0.68f, 0.82f, 0.95f)
                val textOut = applyMatrix(matrix, 0.20f, 0.20f, 0.20f)

                assertTrue(
                    "$ground/$finish ocean (${oceanOut.luminance()}) should be darker than land (${landOut.luminance()})",
                    oceanOut.luminance() < landOut.luminance()
                )
                assertTrue(
                    "$ground/$finish text (${textOut.luminance()}) should be clearly brighter than land (${landOut.luminance()})",
                    textOut.luminance() > landOut.luminance() + 0.12f
                )
            }
        }
    }

    @Test
    fun lightEditorialMatrixSeparatesLandOceanAndSepiaInk() {
        val matrix = buildAtlasTileColorMatrix(LightFlipYearPalette, isDark = false, finish = FootprintAtlasFinish.EDITORIAL)
        val landOut = applyMatrix(matrix, 0.96f, 0.96f, 0.96f)
        val oceanOut = applyMatrix(matrix, 0.68f, 0.82f, 0.95f)
        val textOut = applyMatrix(matrix, 0.18f, 0.18f, 0.18f)

        assertTrue("Light land should stay bright parchment", landOut.luminance() > 0.78f)
        assertTrue("Light ocean should be softer/darker than land", oceanOut.luminance() < landOut.luminance())
        assertTrue("Light text should stay dark legible ink", textOut.luminance() < 0.20f)
    }

    @Test
    fun scaleBarRespondsMonotonicallyToZoomAndRoundTripsLat() {
        val wide = computeAtlasScaleBar(zoom = 3.5f, centerLatDeg = 35.0)
        val mid = computeAtlasScaleBar(zoom = 8.0f, centerLatDeg = 35.0)
        val street = computeAtlasScaleBar(zoom = 13.5f, centerLatDeg = 35.0)

        assertTrue(wide.meters > mid.meters)
        assertTrue(mid.meters > street.meters)
        assertTrue(wide.barWidthDp in 40f..104f)
        assertTrue(street.barWidthDp in 40f..104f)
        assertEquals("30°N", formatDegreeLabel(30, isLatitude = true))
        assertEquals("105°E", formatDegreeLabel(105, isLatitude = false))
        assertEquals("0°", formatDegreeLabel(0, isLatitude = true))

        val backLat = normYToLat(latToNormY(35.4))
        assertEquals(35.4, backLat, 0.01)
    }

    @Test
    fun journeyEdgesConnectStopsInChronologicalOrder() {
        fun dummyMeta(name: String, takenAt: Long, lat: Double, lon: Double): ProjectedClusterMeta {
            val photo = PhotoItemEntity(
                id = takenAt,
                year = 2024,
                month = 6,
                day = 1,
                takenAtMillis = takenAt,
                fileSizeBytes = 1024L,
                widthPx = 1080,
                heightPx = 1440,
                locationName = name,
                latitude = lat,
                longitude = lon
            )
            return ProjectedClusterMeta(
                cluster = LocationCluster(
                    locationName = name,
                    latitude = lat,
                    longitude = lon,
                    photos = listOf(photo),
                    coverPhoto = photo,
                    unreviewedCount = 1,
                    totalBytes = 1024L
                ),
                normX = lonToNormX(lon),
                normY = latToNormY(lat)
            )
        }

        val metas = listOf(
            dummyMeta("第三站", 3000L, 31.2, 121.5),
            dummyMeta("第一站", 1000L, 39.9, 116.4),
            dummyMeta("第二站", 2000L, 30.6, 104.0)
        )
        val edges = buildChronologicalJourneyEdges(metas)
        assertEquals(listOf(1 to 2, 2 to 0), edges)
    }
}
