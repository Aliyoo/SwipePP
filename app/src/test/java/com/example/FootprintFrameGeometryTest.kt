package com.example

import com.example.ui.domain.FootprintFrameInsets
import com.example.ui.domain.footprintFrameInsets
import org.junit.Assert.assertEquals
import org.junit.Test

class FootprintFrameGeometryTest {
    @Test
    fun statusAndPaintedDockEdgesDetermineTheSameViewport() {
        val bounds = footprintFrameInsets(0f, 2340, 62, 32, 2150f, 13, 18)
        assertEquals(FootprintFrameInsets(75, 208), bounds)
        assertEquals(2132, 2340 - bounds.bottomPx)
    }

    @Test
    fun embeddedMapDoesNotDoubleCountTopInsetAndTranslatesDockCoordinates() {
        val bounds = footprintFrameInsets(70f, 2270, 62, 32, 2150f, 13, 18)
        assertEquals(FootprintFrameInsets(13, 208), bounds)
    }

    @Test
    fun fallbackUsesNavigationInsetsAndRejectsAnInvalidDockEdge() {
        assertEquals(FootprintFrameInsets(75, 50),
            footprintFrameInsets(0f, 2340, 62, 32, Float.NaN, 13, 18))
        assertEquals(FootprintFrameInsets(75, 50),
            footprintFrameInsets(0f, 2340, 62, 32, 2900f, 13, 18))
    }

    @Test
    fun shortWindowNeverMakesTheFrameNegative() {
        assertEquals(FootprintFrameInsets(24, 0),
            footprintFrameInsets(0f, 25, 62, 32, 22f, 13, 18))
    }
}
