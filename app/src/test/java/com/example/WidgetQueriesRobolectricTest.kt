package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.FlipYearDatabase
import com.example.data.MediaVisibility
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.ui.CalendarDay
import com.example.ui.MemoryReviewExclusions
import com.example.ui.TodayCurator
import com.example.ui.TodayEditionKind
import com.example.widget.WidgetCurator
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WidgetQueriesRobolectricTest {
    private lateinit var db: FlipYearDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            FlipYearDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun memoryQueryCountsEligibleRowsAndPrefersDeviceMedia() = runTest {
        val dao = db.flipYearDao()
        val device = photo(1L).copy(year = 2024, month = 6, day = 5, isSample = false)
        val sample = photo(2L).copy(year = 2023, month = 6, day = 5, isSample = true, drawableName = "img_photo_cafe", isFavorite = true)
        val trashed = photo(3L).copy(year = 2022, month = 6, day = 5, isSample = false, status = PhotoStatus.TRASHED.name)
        val otherDay = photo(4L).copy(year = 2021, month = 6, day = 6, isSample = false)
        val currentYear = photo(5L).copy(year = 2026, month = 6, day = 5, isSample = false)
        val hidden = photo(6L).copy(year = 2020, month = 6, day = 5, isSample = false, mediaVisibility = MediaVisibility.CONFIRMED_REMOVED.name)
        dao.insertPhotos(listOf(device, sample, trashed, otherDay, currentYear, hidden))

        assertEquals(2, dao.countOnThisDayPhotos(month = 6, day = 5, currentYear = 2026))
        assertEquals(device.id, dao.getOnThisDayWidgetPhoto(month = 6, day = 5, currentYear = 2026)?.id)
        assertEquals(currentYear.id, dao.getLatestWidgetPhoto()?.id)
    }

    @Test
    fun nearWidgetPoolUsesTodayCuratorPicksForMemoryCandidates() = runTest {
        val dao = db.flipYearDao()
        val yesterday = photo(10L).copy(year = 2024, month = 6, day = 14)
        val tomorrow = photo(11L).copy(year = 2024, month = 6, day = 16)
        val adjacentMonth = photo(12L).copy(year = 2024, month = 7, day = 15)
        val outsideMonths = photo(13L).copy(year = 2024, month = 8, day = 15)
        val currentYearPhoto = photo(14L).copy(year = 2026, month = 6, day = 14)
        val hidden = photo(15L).copy(year = 2024, month = 6, day = 14, isPrivate = true)
        dao.insertPhotos(listOf(yesterday, tomorrow, adjacentMonth, outsideMonths, currentYearPhoto, hidden))

        val pool = dao.getTodayNearWidgetPool(currentYear = 2026, months = listOf(5, 6, 7))
        assertEquals(setOf(10L, 11L, 12L), pool.map { it.id }.toSet())

        val edition = TodayCurator.curate(
            pool,
            CalendarDay(2026, 6, 15),
            MemoryReviewExclusions()
        )!!
        assertEquals(TodayEditionKind.NEAR_DAYS, edition.kind)
        val widgetMemoryCandidates = WidgetCurator.todayNearMemoryCandidates(edition)!!
        assertEquals(edition.picks.map { it.photo }, widgetMemoryCandidates)
    }

    @Test
    fun nearWidgetPoolIncludesCurrentYearEarlyJanuaryOnLateDecember() = runTest {
        val dao = db.flipYearDao()
        val prevDec = photo(20L).copy(year = 2025, month = 12, day = 29)
        val currentJan1 = photo(21L).copy(year = 2026, month = 1, day = 1)
        val currentJan3 = photo(22L).copy(year = 2026, month = 1, day = 3)
        val currentJan4 = photo(23L).copy(year = 2026, month = 1, day = 4)
        val currentDec30 = photo(24L).copy(year = 2026, month = 12, day = 30)
        dao.insertPhotos(listOf(prevDec, currentJan1, currentJan3, currentJan4, currentDec30))

        val pool = dao.getTodayNearWidgetPool(
            currentYear = 2026,
            months = listOf(11, 12, 1),
            includeCurrentYearJan = true
        )
        assertEquals(setOf(20L, 21L, 22L), pool.map { it.id }.toSet())

        val edition = TodayCurator.curate(
            pool,
            CalendarDay(2026, 12, 30),
            MemoryReviewExclusions()
        )!!
        assertEquals(TodayEditionKind.NEAR_DAYS, edition.kind)
        assertEquals(listOf(21L), edition.picks.single().days[2]?.map { it.id })
    }

    private fun photo(id: Long) = PhotoItemEntity(
        id = id,
        mediaStoreKey = "img_$id",
        contentUri = "content://media/external/images/media/$id",
        year = 2026,
        month = 11,
        day = 30,
        takenAtMillis = 1_000L + id,
        fileSizeBytes = 1_000L,
        widthPx = 100,
        heightPx = 100,
        status = PhotoStatus.KEPT.name,
        isSample = false
    )
}
