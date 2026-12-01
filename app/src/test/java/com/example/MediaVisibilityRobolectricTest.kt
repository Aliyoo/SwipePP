package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.BatchMediaEditor
import com.example.data.CleanupStatsEntity
import com.example.data.FlipYearDatabase
import com.example.data.LocalMediaScanner
import com.example.data.MediaVisibility
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.ReclaimStage
import com.example.data.TrashSource
import com.example.data.PhotoRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
            photo(1L),
            photo(2L).copy(mediaVisibility = com.example.data.MediaVisibility.TEMPORARILY_INACCESSIBLE.name),
            photo(3L)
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
        val first = photo(1L)
        val second = photo(2L)
        val third = photo(3L)
        val fourth = photo(4L)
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
            photo(1L).copy(contentLabelVersion = 5),
            photo(2L).copy(contentLabelVersion = 6),
            photo(3L).copy(contentLabelVersion = 6)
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
