package com.example

import com.example.data.MediaType
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.ui.MediaFilter
import com.example.ui.domain.LibraryDerivationEngine
import com.example.ui.domain.footprintCleanerSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FootprintCleanerScopeTest {
    private fun item(id: Long, video: Boolean, status: PhotoStatus = PhotoStatus.UNREVIEWED) =
        PhotoItemEntity(
            id = id,
            year = 2025, month = 8, day = 1,
            takenAtMillis = id, fileSizeBytes = 10, widthPx = 1080, heightPx = 1920,
            drawableName = null, caption = "fixture-$id", status = status.name,
            locationName = "fixture place", latitude = 30.1, longitude = 122.7,
            mediaType = if (video) MediaType.VIDEO.name else MediaType.IMAGE.name
        )

    @Test
    fun videoMapCleanupPersistsVisibleIdsAndDoesNotPullPhotosOrReviewedItems() {
        val image = item(1L, false)
        val video = item(2L, true)
        val reviewed = item(3L, true, PhotoStatus.KEPT)
        val otherVideoNotVisible = item(4L, true)
        val spec = checkNotNull(footprintCleanerSpec("test", "fixture place", listOf(image, video, reviewed), MediaFilter.VIDEOS))
        assertTrue(spec.isCustom)
        assertFalse(spec.includeReviewed)
        val persisted = spec.toEntity("fixture", 1L)
        assertEquals(setOf(2L, 3L), persisted.customPhotoIds)
        val queue = LibraryDerivationEngine.buildArcQueue(
            allPhotos = listOf(image, video, reviewed, otherVideoNotVisible),
            locationName = persisted.locationKey,
            includeReviewed = persisted.includeReviewed,
            customPhotoIds = persisted.customPhotoIds
        )
        assertEquals(listOf(2L), queue.map { it.primaryPhoto.id })
    }

    @Test
    fun zeroPendingDoesNotWidenTheScopeToReviewedItemsOrTheOtherType() {
        assertNull(footprintCleanerSpec("test", "fixture place",
            listOf(item(1L, false), item(2L, true, PhotoStatus.KEPT)), MediaFilter.VIDEOS))
        assertEquals(setOf(1L), footprintCleanerSpec("test", "fixture place",
            listOf(item(1L, false), item(2L, true)), MediaFilter.PHOTOS)?.customPhotoIds)
    }
}
