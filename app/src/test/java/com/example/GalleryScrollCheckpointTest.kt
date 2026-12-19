package com.example

import com.example.ui.components.GalleryScrollCheckpoint
import com.example.ui.components.resolveGalleryCheckpoint
import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryScrollCheckpointTest {
    @Test
    fun scrollRestoreUsesTheSamePrintWhenItsIndexChanges() {
        val before = GalleryScrollCheckpoint("c", "d", 3, 23)
        val after = listOf("header", "b", "c", "d")
        assertEquals(2 to 23, resolveGalleryCheckpoint(before, after.size, after::getOrNull))

        val afterAnchorRemoved = listOf("header", "b", "d")
        assertEquals(2 to 0, resolveGalleryCheckpoint(before, afterAnchorRemoved.size, afterAnchorRemoved::getOrNull))
        val afterBothRemoved = listOf("header", "x", "y")
        assertEquals(2 to 0, resolveGalleryCheckpoint(before, afterBothRemoved.size, afterBothRemoved::getOrNull))
        assertEquals(0 to 0, resolveGalleryCheckpoint(before, 0) { null })
    }
}
