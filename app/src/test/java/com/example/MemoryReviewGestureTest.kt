package com.example

import com.example.ui.ReviewDragAxis
import com.example.ui.reviewDragAxis
import com.example.ui.reviewPageDirection
import com.example.ui.reviewTimelinePosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MemoryReviewGestureTest {
    @Test
    fun diagonalsDoNotSelectAnAxis() {
        assertNull(reviewDragAxis(40f, -38f))
        assertEquals(ReviewDragAxis.HORIZONTAL, reviewDragAxis(-80f, 8f))
        assertEquals(ReviewDragAxis.VERTICAL, reviewDragAxis(8f, -80f))
    }

    @Test
    fun browseSupportsIntentionalDistanceOrFlickButNotShortOrReversedFlick() {
        fun direction(distance: Float, velocity: Float) =
            reviewPageDirection(distance, velocity, 66f, 30f, 900f)
        assertEquals(1, direction(-70f, 0f))
        assertEquals(-1, direction(35f, 920f))
        assertEquals(0, direction(20f, 1_800f))
        assertEquals(0, direction(-35f, 920f))
        assertEquals(0, direction(62f, 130f))
    }

    @Test
    fun dateRailSnapsToExistingStopsAndClampsTheEdges() {
        fun stop(x: Float, width: Float = 116f, count: Int = 5) = reviewTimelinePosition(x, width, 8f, count)
        assertEquals(0, stop(-10f))
        assertEquals(1, stop(34f))
        assertEquals(2, stop(58f))
        assertEquals(4, stop(120f))
        assertEquals(0, stop(60f, width = 0f))
        assertEquals(0, stop(60f, count = 1))
        assertEquals(0, stop(Float.NaN))
    }
}
