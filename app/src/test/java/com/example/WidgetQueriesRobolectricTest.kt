package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.FlipYearDatabase
import com.example.data.MediaVisibility
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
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
