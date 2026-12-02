package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.BatchMediaEditor
import com.example.data.CleanupStatsEntity
import com.example.data.FlipYearDatabase
import com.example.data.LocalMediaScanner
import com.example.data.MediaVisibility
import com.example.data.PhotoItemEntity
import com.example.data.PhotoEmbeddingEntity
import com.example.data.PhotoStatus
import com.example.data.ReclaimStage
import com.example.data.TrashSource
import com.example.data.PhotoRepository
import com.example.data.smarttag.ClipEmbedder
import com.example.data.smarttag.SmartTagAnalyzer
import com.example.data.smarttag.SmartTagHeuristics
import com.example.data.smarttag.SmartTaggingPipeline
import com.example.data.smarttag.encodeEmbeddingFp16
import com.example.ui.SemanticSearchIndex
import com.example.ui.SemanticSearchStatus
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaVisibilityRobolectricTest {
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

    private fun photo(id: Long): PhotoItemEntity = PhotoItemEntity(
        id = id,
        mediaStoreKey = "img_$id",
        year = 2026,
        month = 11,
        day = 30,
        takenAtMillis = 1_000L + id,
        fileSizeBytes = 1_000L,
        widthPx = 100,
        heightPx = 100,
        status = PhotoStatus.KEPT.name,
        isFavorite = true,
        favoritedAtMillis = 123L,
        isSample = false
    )

    private fun indexablePhoto(id: Long): PhotoItemEntity =
        photo(id).copy(contentUri = "content://media/external/images/media/$id")

    private fun indexedVector(): ByteArray =
        encodeEmbeddingFp16(FloatArray(ClipEmbedder.EMBEDDING_DIM).apply { this[0] = 1f })

    @Test
    fun partialAccessMarksMissingRowInaccessibleWithoutLosingDecisions() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(listOf(photo(1L)))

        dao.syncDeviceMediaBatch(
            vanishedIds = listOf(1L),
            newItems = emptyList(),
            invalidateMonthKeys = emptyList(),
            deleteSamples = false,
            temporarilyInaccessibleIds = listOf(1L),
            scannedAtMillis = 10_000L
        )

        val row = dao.getPhotosByIds(listOf(1L)).single()
        assertEquals(PhotoStatus.KEPT, row.photoStatus)
        assertEquals(true, row.isFavorite)
        assertEquals(123L, row.favoritedAtMillis)
        assertEquals(MediaVisibility.TEMPORARILY_INACCESSIBLE, row.mediaVisibilityKind)
    }

    @Test
    fun reappearingMediaBecomesVisibleAndClearsMissingEvidence() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(listOf(photo(1L)))
        dao.syncDeviceMediaBatch(
            vanishedIds = listOf(1L),
            newItems = emptyList(),
            invalidateMonthKeys = emptyList(),
            deleteSamples = false,
            missingGraceIds = listOf(1L),
            scannedAtMillis = 10_000L
        )

        dao.syncDeviceMediaBatch(
            vanishedIds = emptyList(),
            newItems = emptyList(),
            invalidateMonthKeys = emptyList(),
            deleteSamples = false,
            scannedMediaKeys = listOf("img_1"),
            scannedAtMillis = 20_000L
        )

        val row = dao.getPhotosByIds(listOf(1L)).single()
        assertEquals(MediaVisibility.VISIBLE, row.mediaVisibilityKind)
        assertEquals(20_000L, row.lastSeenAtMillis)
        assertNull(row.missingSinceMillis)
        assertEquals(0, row.missingScanCount)
    }

    @Test
    fun trashAndSystemPurgeUseSeparateReclaimStages() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(listOf(photo(1L)))

        dao.updatePhotosStatus(listOf(1L), PhotoStatus.TRASHED.name, 5_000L)
        dao.getPhotosByIds(listOf(1L)).single().let {
            assertEquals(ReclaimStage.APP_STAGED, it.reclaimStageKind)
            assertNull(it.systemTrashedAtMillis)
        }

        dao.markPhotosPurgedPendingRelease(listOf(1L), ReclaimStage.SYSTEM_TRASH_PENDING.name, 6_000L)
        dao.getPhotosByIds(listOf(1L)).single().let {
            assertEquals(PhotoStatus.PURGED, it.photoStatus)
            assertEquals(ReclaimStage.SYSTEM_TRASH_PENDING, it.reclaimStageKind)
            assertEquals(6_000L, it.systemTrashedAtMillis)
        }
    }

    @Test
    fun externallyDeletedTrashedMediaLeavesVaultAndCountsAsFreed() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(listOf(photo(1L)))
        dao.updatePhotosStatus(listOf(1L), PhotoStatus.TRASHED.name, 5_000L)

        dao.syncDeviceMediaBatch(
            vanishedIds = listOf(1L),
            newItems = emptyList(),
            invalidateMonthKeys = emptyList(),
            deleteSamples = false,
            confirmedRemovedIds = listOf(1L),
            externallyDeletedTrashedIds = listOf(1L),
            scannedAtMillis = 10_000L,
            externallyDeletedBytes = 1_000L
        )

        dao.getPhotosByIds(listOf(1L)).single().let {
            assertEquals(PhotoStatus.PURGED, it.photoStatus)
            assertEquals(ReclaimStage.FREED_CONFIRMED, it.reclaimStageKind)
        }
        val stats = dao.getCleanupStatsSync()!!
        assertEquals(1_000L, stats.totalPurgedBytes)
        assertEquals(1, stats.totalPurgedCount)
    }

    @Test
    fun systemTrashRestoreReturnsToAppTrashAndDeductsPendingBytes() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(listOf(photo(1L)))
        dao.markPhotosPurgedPendingRelease(listOf(1L), ReclaimStage.SYSTEM_TRASH_PENDING.name, 5_000L)
        dao.upsertCleanupStats(CleanupStatsEntity(pendingSystemTrashBytes = 1_000L, pendingSystemTrashCount = 1))

        dao.syncDeviceMediaBatch(
            vanishedIds = emptyList(),
            newItems = emptyList(),
            invalidateMonthKeys = emptyList(),
            deleteSamples = false,
            scannedMediaKeys = listOf("img_1"),
            restoredSystemTrashIds = listOf(1L),
            scannedAtMillis = 10_000L,
            restoredSystemTrashBytes = 1_000L
        )

        dao.getPhotosByIds(listOf(1L)).single().let {
            assertEquals(PhotoStatus.TRASHED, it.photoStatus)
            assertEquals(ReclaimStage.APP_STAGED, it.reclaimStageKind)
            assertEquals(MediaVisibility.VISIBLE, it.mediaVisibilityKind)
        }
        val stats = dao.getCleanupStatsSync()!!
        assertEquals(0L, stats.pendingSystemTrashBytes)
        assertEquals(0, stats.pendingSystemTrashCount)
    }

    @Test
    fun systemTrashPurgeCountsPendingRatherThanReleasedSpace() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dao = db.flipYearDao()
        val repository = PhotoRepository(dao, LocalMediaScanner(context), BatchMediaEditor(context))
        val target = photo(1L)
        dao.insertPhotos(listOf(target))
        dao.updatePhotosStatus(listOf(1L), PhotoStatus.TRASHED.name, 5_000L)

        val expectedBytes = repository.purgeTrashedPhotos(listOf(target))

        assertEquals(1_000L, expectedBytes)
        val stats = dao.getCleanupStatsSync()!!
        assertEquals(0L, stats.totalPurgedBytes)
        assertEquals(0, stats.totalPurgedCount)
        assertEquals(1_000L, stats.pendingSystemTrashBytes)
        assertEquals(1, stats.pendingSystemTrashCount)
        dao.getPhotosByIds(listOf(1L)).single().let {
            assertEquals(PhotoStatus.PURGED, it.photoStatus)
            assertEquals(ReclaimStage.SYSTEM_TRASH_PENDING, it.reclaimStageKind)
        }
    }

    @Test
    fun compressionOriginalsAreTaggedAndManualRetrashResetsSource() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(listOf(photo(1L)))
        val compressedCopy = photo(2L).copy(
            mediaStoreKey = "img_compressed_2",
            fileSizeBytes = 500L,
            caption = "照片 · 已压缩"
        )

        dao.applySafeCompressedPhotosBatch(
            newCompressedPhotos = listOf(compressedCopy),
            originalPhotoIdsToTrash = listOf(1L),
            trashedAtMillis = 5_000L
        )

        dao.getPhotosByIds(listOf(1L)).single().let {
            assertEquals(PhotoStatus.TRASHED, it.photoStatus)
            assertEquals(TrashSource.COMPRESSION_ORIGINAL, it.trashSourceKind)
        }

        dao.updatePhotosStatus(listOf(1L), PhotoStatus.UNREVIEWED.name, null)
        dao.updatePhotosStatus(listOf(1L), PhotoStatus.TRASHED.name, 6_000L)
        assertEquals(TrashSource.USER, dao.getPhotosByIds(listOf(1L)).single().trashSourceKind)
    }

    @Test
    fun sampleMediaPurgeDoesNotEnterSystemTrashLedger() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dao = db.flipYearDao()
        val repository = PhotoRepository(dao, LocalMediaScanner(context), BatchMediaEditor(context))
        val sample = photo(1L).copy(isSample = true, mediaStoreKey = null, contentUri = null)
        dao.insertPhotos(listOf(sample))

        val countedBytes = repository.purgeTrashedPhotos(listOf(sample))

        assertEquals(0L, countedBytes)
        val stats = dao.getCleanupStatsSync() ?: CleanupStatsEntity()
        assertEquals(0L, stats.pendingSystemTrashBytes)
        assertEquals(0, stats.pendingSystemTrashCount)
        assertEquals(0L, stats.totalPurgedBytes)
        dao.getPhotosByIds(listOf(1L)).single().let {
            assertEquals(PhotoStatus.PURGED, it.photoStatus)
            assertEquals(ReclaimStage.FREED_CONFIRMED, it.reclaimStageKind)
        }
    }
    @Test
    fun duplicatePurgeCallbacksDoNotDoubleCountAndIgnoreRestoredDeviceItems() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(listOf(photo(1L), photo(2L)))
        dao.updatePhotosStatus(listOf(1L), PhotoStatus.TRASHED.name, 5_000L)
        assertEquals(1_000L, dao.commitVaultPurge(listOf(1L, 1L, 2L), false, 6_000L))
        assertEquals(0L, dao.commitVaultPurge(listOf(1L), false, 7_000L))
        val stats = dao.getCleanupStatsSync()!!
        assertEquals(1_000L, stats.pendingSystemTrashBytes)
        assertEquals(1, stats.pendingSystemTrashCount)
        assertEquals(photo(2L).photoStatus, dao.getPhotosByIds(listOf(2L)).single().photoStatus)
    }

    @Test
    fun repeatedReleaseConfirmationMovesPendingBytesExactlyOnce() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(listOf(photo(1L)))
        dao.updatePhotosStatus(listOf(1L), PhotoStatus.TRASHED.name, 5_000L)
        dao.commitVaultPurge(listOf(1L), false, 6_000L)
        assertEquals(1, dao.commitConfirmedSystemReleases(listOf(1L, 1L), emptyList(), 7_000L))
        assertEquals(0, dao.commitConfirmedSystemReleases(listOf(1L), emptyList(), 8_000L))
        val stats = dao.getCleanupStatsSync()!!
        assertEquals(1_000L, stats.totalPurgedBytes)
        assertEquals(1, stats.totalPurgedCount)
        assertEquals(0L, stats.pendingSystemTrashBytes)
        assertEquals(0, stats.pendingSystemTrashCount)
    }

    @Test
    fun keysetIndexTraversalSkipsEarlierPendingRowsAndInvisibleMedia() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(listOf(
            indexablePhoto(1L),
            indexablePhoto(2L).copy(mediaVisibility = MediaVisibility.TEMPORARILY_INACCESSIBLE.name),
            indexablePhoto(3L)
        ))
        assertEquals(listOf(1L), dao.getPendingSmartTaggingAfter(999, 0L, 1).map { it.id })
        assertEquals(listOf(3L), dao.getPendingSmartTaggingAfter(999, 1L, 10).map { it.id })
        assertEquals(2, dao.countPhotosPendingSmartTagging(999))
    }
    @Test
    fun compressionCopyConflictRollsBackOriginalAndLedger() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(listOf(photo(1L), photo(2L)))
        val conflictingCopy = photo(2L).copy(fileSizeBytes = 500L)
        val error = runCatching {
            dao.applySafeCompressedPhotosBatch(
                listOf(conflictingCopy), listOf(1L), 5_000L, savedBytes = 500L
            )
        }.exceptionOrNull()
        org.junit.Assert.assertNotNull(error)
        assertEquals(PhotoStatus.KEPT, dao.getPhotosByIds(listOf(1L)).single().photoStatus)
        assertEquals(0L, dao.getCleanupStatsSync()?.totalCompressedSavedBytes ?: 0L)
    }

    @Test
    fun compressionCommitRecordsSavingsWithOriginalStaging() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(listOf(photo(1L)))
        val copy = photo(2L).copy(fileSizeBytes = 500L)
        dao.applySafeCompressedPhotosBatch(listOf(copy), listOf(1L), 5_000L, savedBytes = 500L)
        assertEquals(PhotoStatus.TRASHED, dao.getPhotosByIds(listOf(1L)).single().photoStatus)
        assertEquals(500L, dao.getCleanupStatsSync()!!.totalCompressedSavedBytes)
        assertEquals(1, dao.getCleanupStatsSync()!!.totalCompressedCount)
    }
    @Test
    fun compressionJournalCompletesAtomicallyWithSourceStaging() = runTest {
        val dao = db.flipYearDao()
        val source = photo(1L).copy(contentUri = "content://media/images/1")
        val copy = photo(2L).copy(contentUri = "content://media/images/2", fileSizeBytes = 500L)
        dao.insertPhotos(listOf(source))
        val journal = com.example.data.MediaOperationJournal(dao)
        journal.beginCompression("op-1", source, "copy.jpg")
        journal.targetCreated("op-1", copy.contentUri!!)
        journal.fileVerified("op-1", copy.contentUri!!)
        dao.applySafeCompressedPhotosBatch(listOf(copy), listOf(source.id), 5_000L, 500L, listOf("op-1"))
        assertEquals("COMPLETED", dao.getMediaOperation("op-1")!!.stage)
        assertEquals(0, journal.pendingCount())
        assertEquals(PhotoStatus.TRASHED, dao.getPhotosByIds(listOf(source.id)).single().photoStatus)
    }

    @Test
    fun interruptedCompressionJournalDoesNotStageOriginal() = runTest {
        val dao = db.flipYearDao()
        val source = photo(1L).copy(contentUri = "content://media/images/1")
        dao.insertPhotos(listOf(source))
        val journal = com.example.data.MediaOperationJournal(dao)
        journal.beginCompression("op-2", source, "copy.jpg")
        journal.targetCreated("op-2", "content://media/images/2")
        journal.needsReconciliation("op-2", "simulated interruption")
        assertEquals("NEEDS_RECONCILIATION", dao.getMediaOperation("op-2")!!.stage)
        assertEquals(1, journal.pendingCount())
        assertEquals(PhotoStatus.KEPT, dao.getPhotosByIds(listOf(source.id)).single().photoStatus)
    }
    @Test
    fun acknowledgingRecoveryIsIdempotentAndDoesNotChangeMedia() = runTest {
        val dao = db.flipYearDao()
        val source = photo(1L).copy(contentUri = "content://media/images/1")
        dao.insertPhotos(listOf(source))
        val journal = com.example.data.MediaOperationJournal(dao)
        journal.beginCompression("review", source, "copy.jpg")
        journal.needsReconciliation("review", "interrupted")
        assertEquals(1, dao.acknowledgeRecoveryOperation("review", 10_000L))
        assertEquals(0, dao.acknowledgeRecoveryOperation("review", 11_000L))
        assertEquals(0, journal.pendingCount())
        assertEquals("ACKNOWLEDGED", dao.getMediaOperation("review")!!.stage)
        assertEquals(PhotoStatus.KEPT, dao.getPhotosByIds(listOf(1L)).single().photoStatus)
        assertNull(dao.getCleanupStatsSync())
    }

    @Test
    fun smartIndexRejectsChangedRemovedAndInvisibleSources() = runTest {
        val dao = db.flipYearDao()
        val first = indexablePhoto(1L)
        val second = indexablePhoto(2L)
        val third = indexablePhoto(3L)
        val fourth = indexablePhoto(4L)
        dao.insertPhotos(listOf(first, second.copy(fileSizeBytes = 900L),
            third.copy(mediaVisibility = MediaVisibility.TEMPORARILY_INACCESSIBLE.name)))
        val updates = listOf(first, second, third, fourth).map {
            com.example.data.SmartTagBatchUpdate(it.id, "test", it)
        }
        val embeddings = updates.map {
            com.example.data.PhotoEmbeddingEntity(it.id, byteArrayOf(1, 2), 100L)
        }
        assertEquals(listOf(1L), dao.applySmartTagBatch(updates, embeddings, 6))
        assertEquals(listOf(1L), dao.getVisibleEmbeddingsPage(6, 0L, 10).map { it.photoId })
        assertEquals(emptyList<Long>(), dao.applySmartTagBatch(updates, embeddings, 6))
    }

    @Test
    fun embeddingPagesExcludeOldVersionsAndOrphanedRows() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(listOf(
            indexablePhoto(1L).copy(contentLabelVersion = 5),
            indexablePhoto(2L).copy(contentLabelVersion = 6),
            indexablePhoto(3L).copy(contentLabelVersion = 6)
        ))
        dao.upsertEmbeddings((1L..4L).map {
            com.example.data.PhotoEmbeddingEntity(it, byteArrayOf(1, 2), 100L)
        })
        assertEquals(listOf(2L), dao.getVisibleEmbeddingsPage(6, 0L, 1).map { it.photoId })
        assertEquals(listOf(3L), dao.getVisibleEmbeddingsPage(6, 2L, 10).map { it.photoId })
        assertEquals(1, dao.deleteOrphanedEmbeddings())
        assertEquals(emptyList<Long>(), dao.getEmbeddingsForIds(listOf(4L)).map { it.photoId })
    }

    @Test
    fun semanticCoverageUsesCurrentAccessibleMediaAndModelVersion() = runTest {
        val dao = db.flipYearDao()
        val version = SmartTagHeuristics.CONTENT_LABEL_VERSION
        val device = indexablePhoto(1L).copy(contentLabelVersion = version)
        val sample = photo(2L).copy(isSample = true, drawableName = "sample", contentLabelVersion = version)
        dao.insertPhotos(listOf(
            device,
            sample,
            indexablePhoto(3L).copy(status = PhotoStatus.TRASHED.name, contentLabelVersion = version),
            photo(4L).copy(contentLabelVersion = version)
        ))
        dao.upsertEmbeddings((1L..4L).map { PhotoEmbeddingEntity(it, indexedVector(), 1L) })
        val index = SemanticSearchIndex(
            countEligible = dao::countSemanticEligibleMedia,
            countPending = dao::countPhotosPendingSmartTagging,
            loadPage = dao::getVisibleEmbeddingsPage,
            loadNeutralBaseline = { null }
        )
        index.setAccess(includeDevice = true, refreshingAccess = false)
        val vector = FloatArray(ClipEmbedder.EMBEDDING_DIM).apply { this[0] = 1f }
        val initial = index.query(index.scope.value, version, vector)
        assertEquals(2, initial.totalCount)
        assertEquals(2, initial.indexedCount)
        assertEquals(listOf(1L, 2L), initial.matches.keys.toList())

        dao.insertPhotos(listOf(indexablePhoto(5L)))
        index.onRowsChanged()
        val added = index.query(index.scope.value, version, vector)
        assertEquals(3, added.totalCount)
        assertEquals(2, added.indexedCount)
        assertEquals(1, added.pendingCount)

        dao.insertPhotos(listOf(device.copy(mediaVisibility = MediaVisibility.TEMPORARILY_INACCESSIBLE.name)))
        index.setAccess(includeDevice = false, refreshingAccess = true)
        assertEquals(1, index.query(index.scope.value, version, vector).indexedCount)
        index.setAccess(includeDevice = true, refreshingAccess = false, partialDeviceIds = setOf(5L))
        val partial = index.query(index.scope.value, version, vector)
        assertEquals(2, partial.totalCount)
        assertEquals(listOf(2L), partial.matches.keys.toList())

        val newModel = index.query(index.scope.value, version + 1, vector)
        assertEquals(2, newModel.totalCount)
        assertEquals(0, newModel.indexedCount)
        assertEquals(2, newModel.pendingCount)
        assertEquals(SemanticSearchStatus.NO_INDEX, newModel.status)
    }

    @Test
    fun visionRetryTargetsOnlyEligibleFailuresFromTheCurrentModelPass() = runTest {
        val dao = db.flipYearDao()
        val version = SmartTagHeuristics.CONTENT_LABEL_VERSION
        val photos = (1L..5L).map(::indexablePhoto)
        dao.insertPhotos(photos)
        val attempts = mutableListOf<Long>()
        var retry = false
        val pipeline = SmartTaggingPipeline(dao) { media ->
            attempts.add(media.id)
            when {
                retry -> SmartTagAnalyzer.SmartTagResult(emptyList(), indexedVector(), emptyList(), true)
                media.id <= 2L -> null
                media.id == 3L -> SmartTagAnalyzer.SmartTagResult(emptyList(), null, emptyList(), true)
                else -> SmartTagAnalyzer.SmartTagResult(emptyList(), null, emptyList(), false)
            }
        }
        var progress = SmartTaggingPipeline.Progress()
        assertEquals(1, pipeline.runPending(includeDevice = true) { progress = it })
        assertEquals(listOf(1L, 2L, 3L, 4L), attempts)
        assertEquals(4, progress.attempted)
        assertEquals(5, progress.total)
        assertEquals(3, progress.failed)
        assertTrue(dao.getVisibleEmbeddingsPage(version, 0L, 10).isEmpty())

        dao.insertPhotos(listOf(
            photos[0].copy(mediaVisibility = MediaVisibility.TEMPORARILY_INACCESSIBLE.name),
            photos[1].copy(fileSizeBytes = 2000L)
        ))
        attempts.clear()
        retry = true
        assertEquals(1, pipeline.runPending(includeDevice = true, retryFailuresOnly = true) { progress = it })
        assertEquals(listOf(4L), attempts)
        assertEquals(0, progress.failed)
        assertEquals(listOf(4L), dao.getVisibleEmbeddingsPage(version, 0L, 10).map { it.photoId })
        assertEquals(listOf(2L, 5L), dao.getPendingSmartTaggingAfter(version, 0L, 10).map { it.id })
    }

    @Test
    fun systemTrashConfirmationDoesNotAcceptUnverifiedMedia() = runTest {
        val dao = db.flipYearDao()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = PhotoRepository(dao, LocalMediaScanner(context), BatchMediaEditor(context))
        val source = photo(1L).copy(status = PhotoStatus.TRASHED.name, contentUri = null)
        dao.insertPhotos(listOf(source))
        val outcome = repository.confirmSystemTrash(listOf(source.id))
        assertEquals(0, outcome.confirmedIds.size)
        assertEquals(1, outcome.unconfirmedCount)
        assertEquals(0L, outcome.pendingBytes)
        assertEquals(PhotoStatus.TRASHED, dao.getPhotosByIds(listOf(source.id)).single().photoStatus)
    }
}
