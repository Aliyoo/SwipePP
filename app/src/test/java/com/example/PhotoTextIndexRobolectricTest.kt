package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.FlipYearDatabase
import com.example.data.PhotoItemEntity
import com.example.data.PhotoTextBatchUpdate
import com.example.data.textindex.PhotoTextIndexingPipeline
import com.example.data.textindex.PhotoTextSearchProcessor
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhotoTextIndexRobolectricTest {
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

    private fun photo(id: Long, fileSizeBytes: Long = 2_000_000L) = PhotoItemEntity(
        id = id,
        mediaStoreKey = "m$id",
        year = 2026,
        month = 5,
        day = 12,
        takenAtMillis = 1_778_544_000_000L + id * 1_000L,
        fileSizeBytes = fileSizeBytes,
        widthPx = 3000,
        heightPx = 4000,
        contentUri = "content://media/external/images/media/$id",
        isSample = false
    )

    @Test
    fun photoTextBatchBuildsChineseFtsIndexAndReceiptScore() = runTest {
        val dao = db.flipYearDao()
        val source = photo(1)
        dao.insertPhotos(listOf(source))
        val text = "发票\n抬头：示例商店 合计金额 ￥36.50 税号 91310000"

        dao.applyPhotoTextBatch(
            listOf(PhotoTextBatchUpdate(source, text, PhotoTextSearchProcessor.receiptScore(text))),
            PhotoTextSearchProcessor.OCR_TEXT_VERSION
        )

        val receiptHits = dao.searchPhotoTextIdsMatchingAll(PhotoTextSearchProcessor.ftsTerms("发票"))
        val merchantHits = dao.searchPhotoTextIdsMatchingAll(PhotoTextSearchProcessor.ftsTerms("示例商店"))
        assertEquals(listOf(1L), receiptHits)
        assertEquals(listOf(1L), merchantHits)
        assertEquals(listOf(1L), dao.searchPhotoTextIdsMatchingAll(PhotoTextSearchProcessor.ftsTerms("36.50")))
        assertTrue(dao.getPhotosByIds(listOf(1)).single().ocrReceiptScore >= PhotoTextSearchProcessor.RECEIPT_DOCUMENT_THRESHOLD)
        assertEquals(0, dao.countPhotosPendingPhotoText(PhotoTextSearchProcessor.OCR_TEXT_VERSION, includeDevice = true))
    }

    @Test
    fun emptyOcrResultCompletesWithoutCreatingSearchHit() = runTest {
        val dao = db.flipYearDao()
        val source = photo(2)
        dao.insertPhotos(listOf(source))

        dao.applyPhotoTextBatch(
            listOf(PhotoTextBatchUpdate(source, "", 0)),
            PhotoTextSearchProcessor.OCR_TEXT_VERSION
        )

        assertEquals(0, dao.countPhotosPendingPhotoText(PhotoTextSearchProcessor.OCR_TEXT_VERSION, includeDevice = true))
        assertTrue(dao.searchPhotoTextIdsMatchingAll(PhotoTextSearchProcessor.ftsTerms("发票")).isEmpty())
    }

    @Test
    fun changedMediaInvalidatesTextIndexAndReceiptClassification() = runTest {
        val dao = db.flipYearDao()
        val original = photo(3, fileSizeBytes = 2_000_000L)
        dao.insertPhotos(listOf(original))
        val text = "发票 合计金额 ￥36.50 税号 91310000"
        dao.applyPhotoTextBatch(
            listOf(PhotoTextBatchUpdate(original, text, PhotoTextSearchProcessor.receiptScore(text))),
            PhotoTextSearchProcessor.OCR_TEXT_VERSION
        )
        assertEquals(0, dao.countPhotosPendingPhotoText(PhotoTextSearchProcessor.OCR_TEXT_VERSION, includeDevice = true))
        assertEquals(listOf(3L), dao.searchPhotoTextIdsMatchingAll(PhotoTextSearchProcessor.ftsTerms("发票")))

        dao.updateDeviceMediaMetadataBatch(listOf(original))
        assertEquals(0, dao.countPhotosPendingPhotoText(PhotoTextSearchProcessor.OCR_TEXT_VERSION, includeDevice = true))
        assertEquals(listOf(3L), dao.searchPhotoTextIdsMatchingAll(PhotoTextSearchProcessor.ftsTerms("发票")))

        dao.updateDeviceMediaMetadataBatch(listOf(original.copy(fileSizeBytes = 2_500_000L)))

        assertEquals(1, dao.countPhotosPendingPhotoText(PhotoTextSearchProcessor.OCR_TEXT_VERSION, includeDevice = true))
        assertTrue(dao.searchPhotoTextIdsMatchingAll(PhotoTextSearchProcessor.ftsTerms("发票")).isEmpty())
        assertEquals(0, dao.getPhotosByIds(listOf(3)).single().ocrReceiptScore)
    }

    @Test
    fun replacingSampleArchiveClearsTextRowsBeforeIdsCanBeReused() = runTest {
        val dao = db.flipYearDao()
        val source = photo(5).copy(isSample = true, drawableName = "img_photo_cafe")
        dao.insertPhotos(listOf(source))
        dao.applyPhotoTextBatch(
            listOf(PhotoTextBatchUpdate(source, "发票 合计金额 ￥36.50", 60)),
            PhotoTextSearchProcessor.OCR_TEXT_VERSION
        )
        assertEquals(listOf(5L), dao.searchPhotoTextIdsMatchingAll(PhotoTextSearchProcessor.ftsTerms("发票")))

        dao.removeSampleArchive()

        assertTrue(dao.getPhotosByIds(listOf(5)).isEmpty())
        assertTrue(dao.searchPhotoTextIdsMatchingAll(PhotoTextSearchProcessor.ftsTerms("发票")).isEmpty())
    }

    @Test
    fun indexingPipelinePersistsEmptyTextAsCompletedWork() = runTest {
        val dao = db.flipYearDao()
        val source = photo(4)
        dao.insertPhotos(listOf(source))
        val pipeline = PhotoTextIndexingPipeline(dao) { "" }

        val processed = pipeline.runPending(includeDevice = true)

        assertEquals(1, processed)
        assertEquals(0, dao.countPhotosPendingPhotoText(PhotoTextSearchProcessor.OCR_TEXT_VERSION, includeDevice = true))
    }
}
