package com.example

import com.example.ui.domain.LibraryDerivationEngine
import com.example.data.MediaVisibility
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.SimilarityGroupEntity
import com.example.ui.screens.CaptionIndex
import com.example.ui.screens.hasCaptionDay
import com.example.ui.screens.canReadCaption
import com.example.ui.screens.cleaner.CleanerRelease
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class EditorialCaptionTest {
    private fun image(id: Long, month: Int = 10, burst: String? = null) = PhotoItemEntity(
        id = id, year = 2026, month = month, day = 12, takenAtMillis = id,
        widthPx = 1200, heightPx = 1800, fileSizeBytes = 42, burstGroupId = burst
    )
    private val group = SimilarityGroupEntity("rain", 1, 4, "4,3,2,1,2,99", 6, 0, 0)

    @Test fun invalidChapterCannotBecomeADateOrAComparison() {
        val invalid = image(1, 2).copy(day = 29)
        assertFalse(invalid.hasCaptionDay())
        assertFalse(image(1).copy(takenAtMillis = 0L).hasCaptionDay())
        assertEquals(true, invalid.copy(year = 2024).hasCaptionDay())
        assertNull(CaptionIndex(listOf(invalid, image(2, 2)), listOf(group)).comparison(1))
    }

    @Test fun noTargetDoesNotInventSimilarPhotosFromDateOrMissingMembers() {
        val photos = listOf(image(1), image(2))
        assertNull(CaptionIndex(photos, emptyList()).comparison(1))
        assertNull(CaptionIndex(photos.take(1), listOf(group)).comparison(1))
        assertNull(CaptionIndex(photos, listOf(group)).comparison(4))
    }

    @Test fun similarIdsIntersectChapterAndExplicitResultsEvenWhenRepresentativeIsOutside() {
        val photos = listOf(image(1), image(2), image(3), image(4, 11))
        val all = CaptionIndex(photos, listOf(group))
        assertEquals(listOf(3L, 2L, 1L), all.comparison(2)?.ids)
        assertNull(all.comparison(4))
        val filtered = CaptionIndex(photos.drop(1), listOf(group))
        assertEquals(listOf(3L, 2L), filtered.comparison(2)?.ids)
    }

    @Test fun aRealBurstTakesPrecedenceAndNeverCrossesMonths() {
        val photos = listOf(image(1, burst = "a"), image(2, burst = "a"),
            image(3), image(4, 11, "a"))
        val result = CaptionIndex(photos, listOf(group)).comparison(1)
        assertEquals(listOf(1L, 2L), result?.ids)
        assertNull(result?.groupId)
    }

    @Test fun privateMissingAndTrashedRowsNeverBecomePublicTargets() {
        val others = listOf(image(2).copy(isPrivate = true), image(3).copy(contentUri = "privatevault://sample"),
            image(4).copy(status = PhotoStatus.TRASHED.name),
            image(5).copy(mediaVisibility = MediaVisibility.TEMPORARILY_INACCESSIBLE.name))
        others.forEach { assertFalse(it.canReadCaption()) }
        assertNull(CaptionIndex(others + image(1), listOf(group)).comparison(1))
    }

    @Test fun perPhotoReviewNeverRegroupsTheThreeConfirmedFrames() {
        val photos = listOf(image(1, burst = "a"), image(2, burst = "a"),
            image(3, burst = "a"), image(4, 11, "a"))
        val confirmed = setOf(1L, 2L, 3L)
        val comparison = LibraryDerivationEngine.buildArcQueue(
            photos, customPhotoIds = confirmed, includeReviewed = true, perPhoto = true)
        assertEquals(listOf("single_3", "single_2", "single_1"), comparison.map { it.stableKey })
        val chapter = LibraryDerivationEngine.buildArcQueue(photos, year = 2026, month = 10)
        assertEquals(listOf("burst_a"), chapter.map { it.stableKey })
    }

    private fun release(start: Float, end: Float, speed: Float, cancelled: Boolean = false): Int =
        CleanerRelease().apply { track(start); track(end) }
            .decide(end, speed, 78f, 76f, 42f, 560f, cancelled)

    @Test fun reverseReleaseCancelsEvenOutsideTheThreshold() {
        assertEquals(0, release(-150f, -96f, 0f))
        assertEquals(0, release(150f, 132f, 580f))
        assertEquals(0, release(-98f, -96f, 550f))
        assertEquals(0, release(100f, 98f, -400f))
        assertEquals(0, release(130f, 130f, 700f, true))
    }

    @Test fun deliberateTravelAndAlignedFlickStillCommit() {
        assertEquals(-1, release(-94f, -93f, 0f))
        assertEquals(1, release(85f, 84f, 0f))
        assertEquals(1, release(44f, 55f, 650f))
        assertEquals(0, release(44f, 55f, -650f))
    }
}
