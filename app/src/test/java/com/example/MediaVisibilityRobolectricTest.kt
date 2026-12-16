package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.BatchMediaEditor
import com.example.data.DeviceMediaCatalog
import com.example.data.MediaAccessLevel
import com.example.data.MediaAccessSnapshot
import com.example.data.SystemMediaState
import com.example.data.CleanupSessionEntity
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
import kotlinx.coroutines.flow.first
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
        contentUri = "content://media/external/images/media/$id",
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
    fun cleanerBurstDecisionMarksProtectedFrameKeptAndTargetFrameTrashed() = runTest {
        val dao = db.flipYearDao()
        val best = photo(11L).copy(status = PhotoStatus.UNREVIEWED.name, isFavorite = false)
        val target = photo(12L).copy(status = PhotoStatus.UNREVIEWED.name, isFavorite = false)
        val treasured = photo(13L).copy(status = PhotoStatus.UNREVIEWED.name, isFavorite = true)
        dao.insertPhotos(listOf(best, target, treasured))
        dao.createCleanupSession(
            CleanupSessionEntity(
                sessionId = "session-burst",
                title = "整理测试",
                source = "flipbook",
                year = 2026,
                month = 11,
                day = null,
                locationKey = null,
                includeReviewed = false,
                isCustom = false,
                customPhotoIdsCsv = "",
                createdAtMillis = 1L,
                updatedAtMillis = 1L
            ),
            listOf("burst_test")
        )
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = PhotoRepository(dao, LocalMediaScanner(context), BatchMediaEditor(context))

        repository.keepBestAndTrashOthersWithCleanerDecision(
            bestPhoto = best,
            others = listOf(target),
            sessionId = "session-burst",
            cardKey = "burst_test",
            action = null,
            additionalKeptCount = 1,
            additionalTreasuredKeptCount = 1,
            additionalKeptPhotoIds = listOf(treasured.id)
        )

        val rows = dao.getPhotosByIds(listOf(best.id, target.id, treasured.id)).associateBy { it.id }
        assertEquals(PhotoStatus.KEPT.name, rows[best.id]?.status)
        assertEquals(PhotoStatus.TRASHED.name, rows[target.id]?.status)
        assertEquals(PhotoStatus.KEPT.name, rows[treasured.id]?.status)
    }


    @Test
    fun cleanerTrashDecisionMarksProtectedFrameKeptInSameDecision() = runTest {
        val dao = db.flipYearDao()
        val first = photo(21L).copy(status = PhotoStatus.UNREVIEWED.name, isFavorite = false)
        val second = photo(22L).copy(status = PhotoStatus.UNREVIEWED.name, isFavorite = false)
        val treasured = photo(23L).copy(status = PhotoStatus.UNREVIEWED.name, isFavorite = true)
        dao.insertPhotos(listOf(first, second, treasured))
        dao.createCleanupSession(
            CleanupSessionEntity(
                sessionId = "session-trash-stack",
                title = "整理测试",
                source = "flipbook",
                year = 2026,
                month = 11,
                day = null,
                locationKey = null,
                includeReviewed = false,
                isCustom = false,
                customPhotoIdsCsv = "",
                createdAtMillis = 1L,
                updatedAtMillis = 1L
            ),
            listOf("burst_quick_trash")
        )
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = PhotoRepository(dao, LocalMediaScanner(context), BatchMediaEditor(context))

        repository.markPhotosStatusWithCleanerDecision(
            ids = listOf(first.id, second.id),
            status = PhotoStatus.TRASHED,
            affectedMonths = setOf(2026 to 11),
            sessionId = "session-trash-stack",
            cardKey = "burst_quick_trash",
            keptDelta = 1,
            favoritedDelta = 1,
            trashedDelta = 2,
            trashedBytesDelta = 2_000L,
            trashedPhotoIds = setOf(first.id, second.id),
            action = null,
            keptPhotoIds = listOf(treasured.id)
        )

        val rows = dao.getPhotosByIds(listOf(first.id, second.id, treasured.id)).associateBy { it.id }
        assertEquals(PhotoStatus.TRASHED.name, rows[first.id]?.status)
        assertEquals(PhotoStatus.TRASHED.name, rows[second.id]?.status)
        assertEquals(PhotoStatus.KEPT.name, rows[treasured.id]?.status)
    }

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
            scannedAtMillis = 10_000L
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
            scannedAtMillis = 10_000L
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
        val dao = db.flipYearDao()
        val target = photo(1L)
        dao.insertPhotos(listOf(target))
        dao.updatePhotosStatus(listOf(1L), PhotoStatus.TRASHED.name, 5_000L)

        val expectedBytes = dao.commitVaultPurge(listOf(target.id), false, 6_000L)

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
        val dao = db.flipYearDao()
        val sample = photo(1L).copy(status = "TRASHED", isSample = true, mediaStoreKey = null, contentUri = null)
        dao.insertPhotos(listOf(sample))

        val countedBytes = dao.commitVaultPurge(listOf(sample.id), false, 6_000L)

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
                listOf(conflictingCopy), listOf(1L), 5_000L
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
        dao.applySafeCompressedPhotosBatch(listOf(copy), listOf(1L), 5_000L)
        assertEquals(PhotoStatus.TRASHED, dao.getPhotosByIds(listOf(1L)).single().photoStatus)
        assertEquals(500L, dao.observeCompressionEstimate().first().bytes)
        assertEquals(0L, dao.getCleanupStatsSync()?.totalPurgedBytes ?: 0L)
        dao.commitVaultPurge(listOf(1L), false, 6_000L)
        assertEquals(1_000L, dao.getCleanupStatsSync()!!.pendingSystemTrashBytes)
        dao.commitConfirmedSystemReleases(listOf(1L), emptyList(), 7_000L)
        dao.commitConfirmedSystemReleases(listOf(1L), emptyList(), 8_000L)
        assertEquals(500L, dao.getCleanupStatsSync()!!.totalPurgedBytes)
        assertEquals(0L, dao.observeCompressionEstimate().first().bytes)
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
        dao.applySafeCompressedPhotosBatch(listOf(copy), listOf(source.id), 5_000L, listOf("op-1"))
        assertEquals("COMPLETED", dao.getMediaOperation("op-1")!!.stage)
        assertEquals(0, journal.pendingCount())
        assertEquals(PhotoStatus.TRASHED, dao.getPhotosByIds(listOf(source.id)).single().photoStatus)
    }

    @Test
    fun videoCompressionJournalCompletesAtomicallyWithSourceStaging() = runTest {
        val dao = db.flipYearDao()
        val source = photo(1L).copy(
            mediaStoreKey = "vid_1",
            contentUri = "content://media/external/video/media/1",
            mimeType = "video/mp4",
            mediaType = com.example.data.MediaType.VIDEO.name,
            durationMs = 4_000L
        )
        val copy = source.copy(
            id = 2L,
            mediaStoreKey = "vid_2",
            contentUri = "content://media/external/video/media/2",
            fileSizeBytes = 500L
        )
        dao.insertPhotos(listOf(source))
        val journal = com.example.data.MediaOperationJournal(dao)
        journal.beginCompression("op-video-1", source, "copy_vcmp.mp4", "VIDEO_COMPRESSION")
        journal.targetCreated("op-video-1", copy.contentUri!!)
        journal.fileVerified("op-video-1", copy.contentUri!!)
        dao.applySafeCompressedPhotosBatch(listOf(copy), listOf(source.id), 5_000L, listOf("op-video-1"))
        assertEquals("COMPLETED", dao.getMediaOperation("op-video-1")!!.stage)
        assertEquals(0, journal.pendingCount())
        assertEquals(PhotoStatus.TRASHED, dao.getPhotosByIds(listOf(source.id)).single().photoStatus)
        assertEquals(500L, dao.observeCompressionEstimate().first().bytes)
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
            photo(4L).copy(contentUri = "", contentLabelVersion = version)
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
        val source = photo(1L).copy(status = PhotoStatus.TRASHED.name)
        dao.insertPhotos(listOf(source))
        dao.beginVaultSelection("op", listOf(source))
        dao.recordVaultResult("op", "GRANTED")
        val outcome = repository.confirmSystemTrash("op")
        assertEquals(0, outcome.confirmedIds.size)
        assertEquals(1, outcome.unconfirmedCount)
        assertEquals(0L, outcome.confirmedBytes)
        assertEquals(PhotoStatus.TRASHED, dao.getPhotosByIds(listOf(source.id)).single().photoStatus)
    }

    @Test
    fun permanentDeleteDoesNotCreateConsentRequestWithoutFullMediaAccess() {
        val catalog = Catalog()
        val staged = photo(1L).copy(status = PhotoStatus.TRASHED.name)
        for (level in listOf(MediaAccessLevel.NONE, MediaAccessLevel.PARTIAL)) {
            catalog.access = level
            assertNull(repository(catalog).buildSystemDeleteIntent(listOf(staged)))
        }
    }

    @Test
    fun permanentVaultDeletionCountsOnlyVerifiedAbsentMediaAndActualBytes() = runTest {
        val dao = db.flipYearDao()
        val rows = listOf(1L, 2L, 3L).map { id ->
            photo(id).copy(status = PhotoStatus.TRASHED.name, trashedAtMillis = 10L)
        }
        dao.insertPhotos(rows)
        assertEquals(true, dao.beginVaultSelection("delete", rows))
        assertEquals(3, dao.recordVaultResult("delete", "GRANTED"))
        val catalog = Catalog().apply {
            statesById[1L] = SystemMediaState.ABSENT
            statesById[2L] = SystemMediaState.TRASHED
            statesById[3L] = SystemMediaState.UNKNOWN
        }

        val result = repository(catalog).confirmVaultDeletion("delete")

        assertEquals(setOf(1L), result.confirmedIds)
        assertEquals(1_000L, result.confirmedBytes)
        assertEquals(2, result.unconfirmedCount)
        assertEquals(ReclaimStage.FREED_CONFIRMED, dao.getPhotosByIds(listOf(1L)).single().reclaimStageKind)
        val remaining = dao.getPhotosByIds(listOf(2L, 3L)).associateBy { it.id }
        assertEquals(PhotoStatus.TRASHED, remaining.getValue(2L).photoStatus)
        assertEquals(PhotoStatus.TRASHED, remaining.getValue(3L).photoStatus)
        assertEquals(1_000L, dao.getCleanupStatsSync()!!.totalPurgedBytes)
        assertEquals(0L, dao.getCleanupStatsSync()!!.pendingSystemTrashBytes)
    }

    @Test
    fun declinedThenRetriedBatchOnlyCommitsProvenStagedIdentities() = runTest {
        val dao = db.flipYearDao()
        val rows = listOf(photo(1), photo(2)).map { it.copy(status = "TRASHED", trashedAtMillis = 1) }
        dao.insertPhotos(rows)
        assertEquals(true, dao.beginVaultSelection("cancelled", rows))
        dao.recordVaultResult("cancelled", "DENIED")
        assertEquals(0, dao.recordVaultResult("cancelled", "GRANTED"))
        assertEquals(emptySet<Long>(), dao.commitVaultEvidence("cancelled", setOf(1, 2), false, 2).confirmedIds)
        assertEquals(listOf(1L, 2L), dao.openVaultSelection("cancelled").map { it.photoId })
        dao.beginVaultSelection("retry", rows)
        dao.recordVaultResult("retry", "GRANTED")
        // Reload by persisted operation ID as after process death.
        assertEquals(listOf("retry"), dao.grantedVaultOperations())
        assertEquals(setOf(1L), dao.commitVaultEvidence("retry", setOf(1), false, 3).confirmedIds)
        assertEquals(listOf(2L), dao.openVaultSelection("retry").map { it.photoId })
        dao.updatePhotoStatus(2, "KEPT", null)
        dao.updatePhotoStatus(2, "TRASHED", 5)
        assertEquals(emptySet<Long>(), dao.commitVaultEvidence("retry", setOf(1, 2), false, 6).confirmedIds)
        assertEquals(1_000L, dao.getCleanupStatsSync()!!.pendingSystemTrashBytes)
    }

    @Test
    fun demoDoesNotSeedOrChangeRealLedger() = runTest {
        val dao = db.flipYearDao()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = PhotoRepository(dao, LocalMediaScanner(context), BatchMediaEditor(context))
        repo.loadDemoArchive()
        assertEquals(0, repo.cleanupStats.first().totalPurgedBytes)
        dao.upsertCleanupStats(CleanupStatsEntity(totalPurgedBytes = 37))
        repo.removeSamplePhotos()
        assertEquals(37, repo.cleanupStats.first().totalPurgedBytes)
    }

    @Test
    fun accessEpochFreezesFullPartialNarrowerNoneAndRegrant() {
        val photo = photo(1).copy(mediaStoreKey = "external_primary|img_1|version|g1")
        val sample = photo.copy(isSample = true)
        val full = MediaAccessSnapshot().refreshing(MediaAccessLevel.FULL)
            .copy(keys = setOf(photo.mediaStoreKey!!))
        val partial = full.refreshing(MediaAccessLevel.PARTIAL)
        val narrowed = partial.copy(keys = full.keys).refreshing(MediaAccessLevel.PARTIAL)
        val revoked = narrowed.refreshing(MediaAccessLevel.NONE)
        assertEquals(true, full.allows(photo))
        for (snapshot in listOf(partial, narrowed, revoked)) {
            assertEquals(false, snapshot.allows(photo))
            assertEquals(true, snapshot.allows(sample))
        }
        val granted = revoked.refreshing(MediaAccessLevel.FULL).copy(keys = full.keys)
        assertEquals(true, granted.allows(photo))
        assertEquals(false, granted.allows(photo.copy(mediaStoreKey = "sdcard|img_1|version|g1")))
        assertEquals(false, granted.allows(photo.copy(mediaStoreKey = "external_primary|img_1|version|g2")))
    }

    private class Catalog : DeviceMediaCatalog {
        var access = MediaAccessLevel.FULL
        var volumes = setOf("primary")
        var discovered = emptyList<PhotoItemEntity>()
        var failure = false
        var state = SystemMediaState.ACTIVE
        val statesById = mutableMapOf<Long, SystemMediaState>()
        override fun checkMediaAccess() = access
        override fun mountedVolumes() = volumes
        override suspend fun scanAllLocalPhotosAndVideos(includeImage: (String?, String, String?) -> Boolean): List<PhotoItemEntity> {
            if (failure) error("Provider unavailable")
            return discovered
        }
        override fun querySystemMediaState(photo: PhotoItemEntity, reportQueryFailure: Boolean) = statesById[photo.id] ?: state
    }

    private fun repository(catalog: Catalog): PhotoRepository {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        return PhotoRepository(db.flipYearDao(), LocalMediaScanner(context), BatchMediaEditor(context), catalog = catalog)
    }

    @Test
    fun scanKeepsAmbiguousLegacyDecisionSeparateFromBothVolumesAndReusedId() = runTest {
        val dao = db.flipYearDao()
        val old = photo(1).copy(status = "TRASHED", trashedAtMillis = 100)
        dao.insertPhotos(listOf(old))
        val catalog = Catalog()
        val repo = repository(catalog)
        catalog.volumes = setOf("primary", "sdcard")
        val discovered = catalog.volumes.map { volume ->
            old.copy(id = 0, mediaStoreKey = "$volume|img_1|v1|g1", status = "UNREVIEWED", isFavorite = false,
                contentUri = "content://media/$volume/images/media/1", trashedAtMillis = null)
        }
        catalog.discovered = discovered
        assertEquals(2, repo.syncLocalDeviceMedia().visibleKeys.size)
        val saved = dao.getPhotosByIds(listOf(old.id)).single()
        assertEquals("TRASHED", saved.status)
        assertEquals(true, saved.isFavorite)
        assertEquals(MediaVisibility.TEMPORARILY_INACCESSIBLE, saved.mediaVisibilityKind)
        assertEquals(2, dao.getAllDeviceMediaSyncRowsSync().count { !it.isFavorite && it.status == "UNREVIEWED" })

        val primary = dao.getAllDeviceMediaSyncRowsSync().single { it.mediaStoreKey == discovered.first().mediaStoreKey }
        dao.updatePhotoStatus(primary.id, "TRASHED", 200)
        catalog.discovered = listOf(discovered.first().copy(mediaStoreKey = "primary|img_1|v1|g2"))
        assertEquals(setOf("primary|img_1|v1|g2"), repo.syncLocalDeviceMedia().visibleKeys)
        assertEquals("TRASHED", dao.getPhotosByIds(listOf(primary.id)).single().status)
        assertEquals("UNREVIEWED", dao.getAllDeviceMediaSyncRowsSync().single { it.mediaStoreKey == "primary|img_1|v1|g2" }.status)
    }

    @Test
    fun narrowedScanProviderFailureAndLateTransactionPreserveDecision() = runTest {
        val catalog = Catalog()
        val repo = repository(catalog)
        val dao = db.flipYearDao()
        val item = photo(1).copy(mediaStoreKey = "primary|img_1|v1|g1")
        dao.insertPhotos(listOf(item))
        catalog.access = MediaAccessLevel.PARTIAL
        assertEquals(emptySet<String>(), repo.syncLocalDeviceMedia().visibleKeys)
        val hidden = dao.getPhotosByIds(listOf(1)).single()
        assertEquals(MediaVisibility.TEMPORARILY_INACCESSIBLE, hidden.mediaVisibilityKind)
        catalog.failure = true
        assertEquals(true, runCatching { repo.syncLocalDeviceMedia() }.isFailure)
        catalog.failure = false
        val failed = runCatching {
            dao.syncDeviceMediaBatch(emptyList(), emptyList(), emptyList(), false,
                scannedMediaKeys = listOf(item.mediaStoreKey!!), isCurrent = { false })
        }
        assertEquals(true, failed.isFailure)
        assertEquals(hidden, dao.getPhotosByIds(listOf(1)).single())
        catalog.access = MediaAccessLevel.NONE
        assertEquals(true, runCatching { repo.syncLocalDeviceMedia() }.isFailure)
        catalog.access = MediaAccessLevel.FULL
        catalog.discovered = listOf(item)
        assertEquals(setOf(item.mediaStoreKey), repo.syncLocalDeviceMedia().visibleKeys)
        val restored = dao.getPhotosByIds(listOf(1)).single()
        assertEquals(MediaVisibility.VISIBLE, restored.mediaVisibilityKind)
        assertEquals(item.status, restored.status)
        assertEquals(item.favoritedAtMillis, restored.favoritedAtMillis)
    }

    @Test
    fun releaseRequiresPositiveFullAccessEvidenceEvenPastRetention() = runTest {
        val catalog = Catalog()
        val repo = repository(catalog)
        val dao = db.flipYearDao()
        val target = photo(1).copy(status = "TRASHED")
        dao.insertPhotos(listOf(target))
        dao.commitVaultPurge(listOf(1L), false, 1)
        catalog.state = SystemMediaState.ABSENT
        catalog.access = MediaAccessLevel.PARTIAL
        assertEquals(0, repo.reconcileSystemTrashReleases(Long.MAX_VALUE))
        catalog.access = MediaAccessLevel.FULL
        catalog.state = SystemMediaState.UNKNOWN
        assertEquals(0, repo.reconcileSystemTrashReleases(Long.MAX_VALUE))
        catalog.state = SystemMediaState.TRASHED
        assertEquals(0, repo.reconcileSystemTrashReleases(Long.MAX_VALUE))
        catalog.state = SystemMediaState.ABSENT
        assertEquals(1, repo.reconcileSystemTrashReleases(2))
        assertEquals(0, repo.reconcileSystemTrashReleases(3))
    }

    @Test
    fun partialScanOfOneSideOfKnownPairCannotExposeEitherForPurge() = runTest {
        val dao = db.flipYearDao()
        val image = photo(1).copy(mediaStoreKey = "primary|img_1|v1|g1", status = "TRASHED",
            pairedMediaStoreKey = "primary|vid_2|v1|g2", motionPhotoType = "PAIRED")
        dao.insertPhotos(listOf(image))
        val catalog = Catalog().apply { access = MediaAccessLevel.PARTIAL }
        val repo = repository(catalog)
        catalog.discovered = listOf(image.copy(motionPhotoType = "NONE", pairedMediaStoreKey = null))
        assertEquals(emptySet<String>(), repo.syncLocalDeviceMedia().visibleKeys)
        catalog.discovered = listOf(photo(2).copy(mediaStoreKey = image.pairedMediaStoreKey, mediaType = "VIDEO"))
        assertEquals(emptySet<String>(), repo.syncLocalDeviceMedia().visibleKeys)
        assertEquals("PAIRED", dao.getPhotosByIds(listOf(1)).single().motionPhotoType)
        catalog.discovered = listOf(image)
        assertEquals(setOf(image.mediaStoreKey), repo.syncLocalDeviceMedia().visibleKeys)
    }

    @Test
    fun legacyConsentOnlyRetriesThePromptedItemOnce() = runTest {
        val dao = db.flipYearDao()
        val rows = listOf(photo(1), photo(2)).map { it.copy(status = "TRASHED", trashedAtMillis = 10) }
        dao.insertPhotos(rows)
        dao.beginVaultSelection("legacy", rows)
        assertEquals(1, dao.transitionLegacyConsent("legacy", 2, "AWAITING", "PROMPT"))
        assertEquals(setOf(1L), dao.commitVaultEvidence("legacy", setOf(1, 2), true, 20).confirmedIds)
        assertEquals(1, dao.transitionLegacyConsent("legacy", 2, "PROMPT", "GRANTED"))
        assertEquals(0, dao.transitionLegacyConsent("legacy", 2, "PROMPT", "DENIED"))
        assertEquals(setOf(2L), dao.commitVaultEvidence("legacy", setOf(2), true, 30).confirmedIds)
        assertEquals(emptySet<Long>(), dao.commitVaultEvidence("legacy", setOf(2), true, 40).confirmedIds)
        assertEquals(2000L, dao.getCleanupStatsSync()!!.totalPurgedBytes)
    }

    @Test
    fun protectedPairCannotEnterAnOperationOrBePurged() = runTest {
        val dao = db.flipYearDao()
        val protected = photo(1).copy(status = "TRASHED", motionPhotoType = "PAIRED")
        val ordinary = photo(2).copy(status = "TRASHED")
        dao.insertPhotos(listOf(protected, ordinary))
        assertEquals(false, dao.beginVaultSelection("bad", listOf(protected)))
        assertEquals(true, dao.beginVaultSelection("valid", listOf(ordinary)))
        dao.recordVaultResult("valid", "GRANTED")
        assertEquals(setOf(2L), dao.commitVaultEvidence("valid", setOf(1, 2), false, 22).confirmedIds)
        assertEquals("TRASHED", dao.getPhotosByIds(listOf(1)).single().status)
    }
}
