package com.example

import com.example.data.MediaSubtype
import com.example.data.MediaType
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.ui.DateRangeFilter
import com.example.ui.MemoryReviewExclusions
import com.example.ui.MemoryReviewMode
import com.example.ui.selectMemoryReviewCandidates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MemoryReviewSelectorTest {
    private fun photo(
        id: Long,
        year: Int = 2024,
        month: Int = 6,
        day: Int = 15,
        mediaType: String = MediaType.IMAGE.name,
        subtype: String = MediaSubtype.CAMERA.name,
        status: PhotoStatus = PhotoStatus.KEPT
    ) = PhotoItemEntity(
        id = id,
        mediaType = mediaType,
        year = year,
        month = month,
        day = day,
        takenAtMillis = id * 1000L,
        fileSizeBytes = 1000L,
        widthPx = 1000,
        heightPx = 800,
        status = status.name,
        mediaSubtype = subtype,
        caption = "photo $id"
    )

    @Test
    fun randomSelectionCapsQueueAndExcludesBlockedMedia() {
        val photos = (1L..40L).map { photo(it) } + listOf(
            photo(100L, mediaType = MediaType.VIDEO.name),
            photo(101L, subtype = MediaSubtype.SCREENSHOT.name),
            photo(102L, subtype = MediaSubtype.DOCUMENT.name),
            photo(103L, status = PhotoStatus.TRASHED)
        )
        val selected = selectMemoryReviewCandidates(
            photos = photos,
            mode = MemoryReviewMode.RANDOM,
            exclusions = MemoryReviewExclusions(
                excludeVideos = true,
                excludeScreenshots = true,
                excludeDocuments = true
            ),
            randomSeed = 7L
        )

        assertEquals(24, selected.size)
        assertTrue(selected.none { it.id >= 100L })
    }

    @Test
    fun blockedDateRangeExcludesMatchingPhotos() {
        val blocked = photo(1L, year = 2020, month = 5, day = 10)
        val allowed = photo(2L, year = 2020, month = 5, day = 11)
        val selected = selectMemoryReviewCandidates(
            photos = listOf(blocked, allowed),
            mode = MemoryReviewMode.RANDOM,
            exclusions = MemoryReviewExclusions(
                blockedStartDateKey = DateRangeFilter.encodeDateKey(2020, 5, 10),
                blockedEndDateKey = DateRangeFilter.encodeDateKey(2020, 5, 10)
            ),
            randomSeed = 3L
        )

        assertEquals(listOf(2L), selected.map { it.id })
    }

    @Test
    fun onThisDayOnlyUsesPriorYearsSameMonthDay() {
        val anchor = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 30, 12, 0) }.timeInMillis
        val matching = photo(1L, year = 2024, month = 11, day = 30)
        val currentYear = photo(2L, year = 2026, month = 11, day = 30)
        val wrongDay = photo(3L, year = 2024, month = 11, day = 29)
        val selected = selectMemoryReviewCandidates(
            photos = listOf(matching, currentYear, wrongDay),
            mode = MemoryReviewMode.ON_THIS_DAY,
            randomSeed = 1L,
            nowMillis = anchor
        )

        assertEquals(listOf(1L), selected.map { it.id })
    }
}
