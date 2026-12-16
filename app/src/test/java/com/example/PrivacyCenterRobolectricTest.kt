package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.FlipYearDatabase
import com.example.data.MediaSubtype
import com.example.data.PhotoEmbeddingEntity
import com.example.data.PhotoItemEntity
import com.example.data.PhotoTextBatchUpdate
import com.example.data.SmartTagBatchUpdate
import com.example.data.smarttag.ImageQualityAnalyzer
import com.example.data.smarttag.ImageQualityAssessment
import com.example.data.smarttag.SmartTagAnalyzer
import com.example.data.smarttag.SmartTagHeuristics
import com.example.data.smarttag.SmartTaggingPipeline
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
class PrivacyCenterRobolectricTest {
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

    private fun photo(id: Long) = PhotoItemEntity(
        id = id,
        mediaStoreKey = "m$id",
        year = 2026,
        month = 5,
        day = 12,
        takenAtMillis = 1_778_544_000_000L + id,
        fileSizeBytes = 2_000_000L,
        widthPx = 3000,
        heightPx = 4000,
        contentUri = "content://media/external/images/media/$id",
        latitude = 31.2,
        longitude = 121.5,
        isSample = false
    )

    @Test
    fun clearSmartTagIndexRemovesLabelsEmbeddingsAndVersion() = runTest {
        val dao = db.flipYearDao()
        val source = photo(1)
        dao.insertPhotos(listOf(source))
        dao.applySmartTagBatch(
            listOf(SmartTagBatchUpdate(id = 1, labelsCsv = "document", expectedSource = source, qualityScore = 88)),
            listOf(PhotoEmbeddingEntity(1, byteArrayOf(1, 2), 100L)),
            SmartTagHeuristics.CONTENT_LABEL_VERSION
        )
        assertEquals(1, dao.countSmartTaggedMedia())
        assertEquals(1, dao.countPhotoEmbeddings())

        dao.clearSmartTagIndexData()

        val cleared = dao.getPhotosByIds(listOf(1)).single()
        assertEquals(0, dao.countSmartTaggedMedia())
        assertEquals(0, dao.countPhotoEmbeddings())
        assertEquals("", cleared.contentLabels)
        assertEquals(0, cleared.contentLabelVersion)
        assertEquals(85, cleared.qualityScore)
        assertEquals("CRISP", cleared.visualVariant)
    }

    @Test
    fun screenshotMediaDoesNotReceiveCameraExposureQualityPenalty() = runTest {
        val dao = db.flipYearDao()
        val camera = photo(10).copy(mediaSubtype = MediaSubtype.CAMERA.name)
        val screenshot = photo(11).copy(mediaSubtype = MediaSubtype.SCREENSHOT.name)
        val chatPhoto = photo(12).copy(mediaSubtype = MediaSubtype.CHAT_SAVE.name)
        dao.insertPhotos(listOf(camera, screenshot, chatPhoto))
        val overexposed = ImageQualityAssessment(28, ImageQualityAnalyzer.VARIANT_OVEREXPOSED, 10.0, 245.0, 12.0)
        val pipeline = SmartTaggingPipeline(dao) {
            SmartTagAnalyzer.SmartTagResult(emptyList(), null, emptyList(), true, overexposed)
        }

        assertEquals(3, pipeline.runPending(includeDevice = true))

        val photos = dao.getPhotosByIds(listOf(10, 11, 12)).associateBy { it.id }
        assertEquals(28, photos.getValue(10).qualityScore)
        assertEquals(ImageQualityAnalyzer.VARIANT_OVEREXPOSED, photos.getValue(10).visualVariant)
        assertEquals(85, photos.getValue(11).qualityScore)
        assertEquals(ImageQualityAnalyzer.VARIANT_CRISP, photos.getValue(11).visualVariant)
        assertEquals(28, photos.getValue(12).qualityScore)
        assertEquals(ImageQualityAnalyzer.VARIANT_OVEREXPOSED, photos.getValue(12).visualVariant)
    }

    @Test
    fun smartDetectedDocumentResetsCameraQualityFalsePositive() = runTest {
        val dao = db.flipYearDao()
        val receipt = photo(13).copy(
            mediaSubtype = MediaSubtype.CHAT_SAVE.name,
            qualityScore = 28,
            visualVariant = ImageQualityAnalyzer.VARIANT_OVEREXPOSED
        )
        dao.insertPhotos(listOf(receipt))
        val overexposed = ImageQualityAssessment(28, ImageQualityAnalyzer.VARIANT_OVEREXPOSED, 10.0, 245.0, 12.0)
        val pipeline = SmartTaggingPipeline(dao) {
            SmartTagAnalyzer.SmartTagResult(listOf("DOCUMENT"), null, emptyList(), true, overexposed)
        }

        assertEquals(1, pipeline.runPending(includeDevice = true))

        val saved = dao.getPhotosByIds(listOf(13)).single()
        assertEquals(85, saved.qualityScore)
        assertEquals(ImageQualityAnalyzer.VARIANT_CRISP, saved.visualVariant)
    }

    @Test
    fun clearPhotoTextIndexRemovesFtsRowsAndReceiptScores() = runTest {
        val dao = db.flipYearDao()
        val source = photo(2)
        dao.insertPhotos(listOf(source))
        val text = "发票 合计金额 ￥36.50 税号 91310000"
        dao.applyPhotoTextBatch(
            listOf(PhotoTextBatchUpdate(source, text, PhotoTextSearchProcessor.receiptScore(text))),
            PhotoTextSearchProcessor.OCR_TEXT_VERSION
        )
        assertEquals(1, dao.countPhotoTextIndexRows())
        assertTrue(dao.searchPhotoTextIdsMatchingAll(PhotoTextSearchProcessor.ftsTerms("发票")).isNotEmpty())

        dao.clearPhotoTextIndexData()

        assertEquals(0, dao.countPhotoTextIndexRows())
        assertTrue(dao.searchPhotoTextIdsMatchingAll(PhotoTextSearchProcessor.ftsTerms("发票")).isEmpty())
        assertEquals(0, dao.getPhotosByIds(listOf(2)).single().ocrReceiptScore)
    }

    @Test
    fun privacySwitchStopsSmartAndOcrPipelinesBeforeWorkStarts() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(listOf(photo(3), photo(4)))
        var smartAttempts = 0
        val smartPipeline = SmartTaggingPipeline(dao) {
            smartAttempts++
            SmartTagAnalyzer.SmartTagResult(emptyList(), null, emptyList(), true)
        }
        var ocrAttempts = 0
        val ocrPipeline = PhotoTextIndexingPipeline(dao) {
            ocrAttempts++
            "文字"
        }

        assertEquals(0, smartPipeline.runPending(includeDevice = true, shouldContinue = { false }))
        assertEquals(0, ocrPipeline.runPending(includeDevice = true, shouldContinue = { false }))

        assertEquals(0, smartAttempts)
        assertEquals(0, ocrAttempts)
        assertEquals(2, dao.countPhotosPendingSmartTagging(SmartTagHeuristics.CONTENT_LABEL_VERSION, includeDevice = true))
        assertEquals(2, dao.countPhotosPendingPhotoText(PhotoTextSearchProcessor.OCR_TEXT_VERSION, includeDevice = true))
    }
}
