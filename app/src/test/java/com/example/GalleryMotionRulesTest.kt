package com.example

import androidx.compose.ui.geometry.Rect
import com.example.ui.components.GalleryScrollCheckpoint
import com.example.ui.components.resolveGalleryCheckpoint
import com.example.ui.screens.cleaner.GallerySwipeDecision
import com.example.ui.screens.cleaner.gallerySwipeDecision
import com.example.ui.screens.gallery.isGalleryPrintVisible
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryMotionRulesTest {
    @Test fun releasesAtCurrentPositionAndNotAtTheFarthestPoint() {
        fun release(y: Float, cancelled: Boolean = false) = gallerySwipeDecision(y, 78f, 76f, cancelled)
        assertEquals(GallerySwipeDecision.RECYCLE, release(-120f))
        assertEquals(GallerySwipeDecision.KEEP, release(120f))
        assertEquals(GallerySwipeDecision.RETURN, release(-35f))
        assertEquals(GallerySwipeDecision.RETURN, release(-78f))
        assertEquals(GallerySwipeDecision.RETURN, release(76f))
        assertEquals(GallerySwipeDecision.RETURN, release(-120f, cancelled = true))
        assertEquals(GallerySwipeDecision.RETURN, release(Float.NaN))
    }

    @Test fun croppedOrOffscreenThumbnailsDoNotStartTheSharedPrintTransition() {
        val viewport = Rect(30f, 400f, 1050f, 2050f)
        assertTrue(isGalleryPrintVisible(Rect(100f, 420f, 340f, 760f), viewport))
        assertFalse(isGalleryPrintVisible(Rect(100f, 225f, 340f, 540f), viewport))
        assertFalse(isGalleryPrintVisible(Rect(100f, 100f, 340f, 200f), viewport))
        assertFalse(isGalleryPrintVisible(Rect.Zero, viewport))
    }

    @Test fun scrollRestoreUsesTheSamePrintWhenItsIndexChanges() {
        val before = GalleryScrollCheckpoint("c", "d", 3, 23)
        val after = listOf("header", "b", "c", "d")
        assertEquals(2 to 23, resolveGalleryCheckpoint(before, after.size, after::getOrNull))
        val afterAnchorRemoved = listOf("header", "b", "d")
        assertEquals(2 to 0, resolveGalleryCheckpoint(before, afterAnchorRemoved.size, afterAnchorRemoved::getOrNull))
        assertEquals(0 to 23, resolveGalleryCheckpoint(before, 0) { null })
    }
}
