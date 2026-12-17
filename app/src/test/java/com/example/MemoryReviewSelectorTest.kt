package com.example

import com.example.data.MediaSubtype
import com.example.data.MediaType
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.ui.DateRangeFilter
import com.example.ui.MemoryReviewExclusions
import com.example.ui.MemoryReviewMode
import com.example.ui.memoryReviewNeighbor
import com.example.ui.memoryReviewSessionPreferenceName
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
    @Test
    fun yearScopeNeverPadsWithAnotherYear() {
        val library = listOf(photo(1L, year = 2025), photo(2L, year = 2026))
        val selected = selectMemoryReviewCandidates(library, MemoryReviewMode.RANDOM, reviewYear = 2025)
        assertEquals(listOf(1L), selected.map { it.id })
        assertTrue(selectMemoryReviewCandidates(library, MemoryReviewMode.RANDOM, reviewYear = 2024).isEmpty())
        assertEquals(2, selectMemoryReviewCandidates(library, MemoryReviewMode.RANDOM).size)
    }

    @Test
    fun yearQueueStorageCannotRestoreTheGlobalOrAnotherYearQueue() {
        assertEquals("memory_review", memoryReviewSessionPreferenceName(null))
        assertEquals(3, listOf(null, 2025, 2026).map(::memoryReviewSessionPreferenceName).toSet().size)
    }

    @Test
    fun browseSkipsMissingAndActedItemsWithoutChangingTheQueue() {
        val ids = listOf(10L, 20L, 30L, 40L, 50L)
        val visible = setOf(10L, 20L, 40L, 50L)
        val acted = setOf(20L)
        assertEquals(3, memoryReviewNeighbor(ids, 0, 1, visible, acted))
        assertEquals(0, memoryReviewNeighbor(ids, 3, -1, visible, acted))
        assertEquals(null, memoryReviewNeighbor(ids, 4, 1, visible, acted))
        assertEquals(listOf(10L, 20L, 30L, 40L, 50L), ids)
        assertEquals(setOf(20L), acted)
    }

    @Test
    fun sampledAnnualRoundPutsTheSameDatedItemsInReadingOrder() {
        val library = listOf(
            photo(1, month = 12),
            photo(2, month = 1, day = 10),
            photo(3, month = 1, day = 2),
            photo(4, month = 2),
            photo(9, year = 2025)
        )
        val global = selectMemoryReviewCandidates(library.dropLast(1), MemoryReviewMode.RANDOM, targetCount = 3, randomSeed = 5L)
        val annual = selectMemoryReviewCandidates(library, MemoryReviewMode.RANDOM, targetCount = 3, randomSeed = 5L, reviewYear = 2024)
        assertEquals(global.map { it.id }.toSet(), annual.map { it.id }.toSet())
        assertEquals(annual.sortedWith(compareBy({ it.month }, { it.day })).map { it.id }, annual.map { it.id })
        assertEquals(
            listOf(3L, 2L, 4L, 1L),
            selectMemoryReviewCandidates(library, MemoryReviewMode.RANDOM, randomSeed = 5L, reviewYear = 2024).map { it.id }
        )
    }
}
