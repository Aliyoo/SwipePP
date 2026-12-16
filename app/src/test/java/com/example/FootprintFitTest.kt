package com.example

import androidx.compose.ui.unit.Density
import com.example.ui.components.FootprintFitViewport
import com.example.ui.components.calculateFootprintFit
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

class FootprintFitTest {
    private val viewport = FootprintFitViewport(1044f, 2000f, 150f, 270f, Density(2.625f, 1.5f))

    @Test fun widelySeparatedStopsFitBelowOldZoomFloorWithPinClearance() {
        val stops = listOf(0.522 to 0.35, 0.888 to 0.41)
        val target = calculateFootprintFit(stops, viewport)
        assertTrue(target.zoom < 2f)
        val world = 256 * viewport.units.density * 2.0.pow(target.zoom.toDouble())
        for ((x, y) in stops) {
            val screenX = viewport.widthPx / 2 + (x - target.x) * world
            val screenY = viewport.heightPx / 2 + (y - target.y) * world
            assertTrue(screenX >= 86.0 && screenX <= viewport.widthPx - 86.0)
            assertTrue(screenY >= viewport.insetTopPx + 160.0 && screenY <= viewport.heightPx - viewport.insetBottomPx - 28.0)
        }
    }

    @Test fun stopsAcrossDateLineUseTheShortArc() {
        val target = calculateFootprintFit(listOf(0.99 to 0.45, 0.01 to 0.455), viewport)
        assertTrue(target.x <= 0.001 || target.x >= 0.999)
        assertTrue(target.zoom > 5)
    }
}
