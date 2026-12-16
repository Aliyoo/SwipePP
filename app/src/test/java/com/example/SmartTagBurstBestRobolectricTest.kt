package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.FlipYearDatabase
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.SmartTagBatchUpdate
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartTagBurstBestRobolectricTest {
    private lateinit var db: FlipYearDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            FlipYearDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun photo(
        id: Long,
        groupId: String,
        qualityScore: Int,
        isBestInStack: Boolean = false,
        bestInStackUserPinned: Boolean = false
    ) = PhotoItemEntity(
        id = id,
        mediaStoreKey = "m$id",
        year = 2026,
        month = 5,
        day = 12,
        takenAtMillis = 1_778_544_000_000L + id * 1_000L,
        fileSizeBytes = 2_000_000L,
        widthPx = 3000,
        heightPx = 4000,
        contentUri = "content://media/external/images/media/$id",
        isSample = false,
        burstGroupId = groupId,
        qualityScore = qualityScore,
        isBestInStack = isBestInStack,
        bestInStackUserPinned = bestInStackUserPinned
    )

    @Test
    fun smartTagBatchRefreshesUnpinnedBurstBestFromRealQualityScores() = runTest {
        val dao = db.flipYearDao()
        val staleBest = photo(1, "auto", qualityScore = 68, isBestInStack = true)
        val sharper = photo(2, "auto", qualityScore = 64)
        dao.insertPhotos(listOf(staleBest, sharper))

        dao.applySmartTagBatch(
            updates = listOf(
                SmartTagBatchUpdate(id = 1, labelsCsv = "", qualityScore = 42, visualVariant = "BLURRY"),
                SmartTagBatchUpdate(id = 2, labelsCsv = "", qualityScore = 91, visualVariant = "CRISP")
            ),
            embeddings = emptyList(),
            version = 7
        )

        val members = dao.getBurstMembers("auto").associateBy { it.id }
        assertFalse(members.getValue(1).isBestInStack)
        assertTrue(members.getValue(2).isBestInStack)
        assertFalse(members.getValue(2).bestInStackUserPinned)
    }

    @Test
    fun smartTagBatchPreservesTrashedUserPinnedBurstBest() = runTest {
        val dao = db.flipYearDao()
        val pinnedTrashed = photo(21, "trashed-pinned", qualityScore = 68, isBestInStack = true, bestInStackUserPinned = true)
            .copy(status = PhotoStatus.TRASHED.name)
        val firstActive = photo(22, "trashed-pinned", qualityScore = 64)
        val secondActive = photo(23, "trashed-pinned", qualityScore = 65)
        dao.insertPhotos(listOf(pinnedTrashed, firstActive, secondActive))

        dao.applySmartTagBatch(
            updates = listOf(
                SmartTagBatchUpdate(id = 22, labelsCsv = "", qualityScore = 91, visualVariant = "CRISP"),
                SmartTagBatchUpdate(id = 23, labelsCsv = "", qualityScore = 90, visualVariant = "CRISP")
            ),
            embeddings = emptyList(),
            version = 7
        )

        val members = dao.getBurstMembers("trashed-pinned").associateBy { it.id }
        assertTrue(members.getValue(21).isBestInStack)
        assertTrue(members.getValue(21).bestInStackUserPinned)
        assertFalse(members.getValue(22).isBestInStack)
        assertFalse(members.getValue(23).isBestInStack)
    }

    @Test
    fun smartTagBatchPreservesUserPinnedBurstBest() = runTest {
        val dao = db.flipYearDao()
        val pinned = photo(11, "pinned", qualityScore = 68, isBestInStack = true, bestInStackUserPinned = true)
        val sharper = photo(12, "pinned", qualityScore = 64)
        dao.insertPhotos(listOf(pinned, sharper))

        dao.applySmartTagBatch(
            updates = listOf(
                SmartTagBatchUpdate(id = 11, labelsCsv = "", qualityScore = 42, visualVariant = "BLURRY"),
                SmartTagBatchUpdate(id = 12, labelsCsv = "", qualityScore = 91, visualVariant = "CRISP")
            ),
            embeddings = emptyList(),
            version = 7
        )

        val members = dao.getBurstMembers("pinned").associateBy { it.id }
        assertTrue(members.getValue(11).isBestInStack)
        assertTrue(members.getValue(11).bestInStackUserPinned)
        assertFalse(members.getValue(12).isBestInStack)
    }
}
