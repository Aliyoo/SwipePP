package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.CleanupSessionEntity
import com.example.data.CleanupSessionState
import com.example.data.FlipYearDatabase
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.PhotoRestoreSpec
import com.example.data.LocationBatchUpdate
import com.example.data.CleanupSessionActionEntity
import com.example.data.CleanupSessionCardEntity
import com.example.ui.ActiveCleanerSession
import com.example.ui.CleanupCardItem
import com.example.ui.CleanerEntrySource
import com.example.ui.CleanerSessionSpec
import com.example.ui.MediaFilter
import com.example.ui.filterCleanupQueueByScope
import com.example.ui.freezeCleanerSessionSpec
import com.example.ui.restoreCleanerQueueOrder
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CleanupSessionPersistenceTest {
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

    private fun session(id: String, created: Long = 1_000L) = CleanupSessionEntity(
        sessionId = id,
        title = "整理 2026年11月",
        source = "bookshelf",
        year = 2026,
        month = 11,
        day = null,
        locationKey = null,
        includeReviewed = false,
        isCustom = false,
        customPhotoIdsCsv = "",
        createdAtMillis = created,
        updatedAtMillis = created
    )

    @Test
    fun unavailableQueuedCardsBlockCompletionAndKeepOriginalOrdinals() = runTest {
        val dao = db.flipYearDao()
        dao.createCleanupSession(session("access"), listOf("single_2", "single_1", "burst_a"))
        dao.syncCleanupSessionCards("access", listOf("single_1"), 2000)
        dao.completeCleanupSession("access", 2100)
        assertEquals("access", dao.getActiveCleanupSession()?.sessionId)
        dao.syncCleanupSessionCards("access", listOf("burst_a", "single_1", "single_2"), 3000)
        val cards = dao.getCleanupSessionCards("access")
        assertEquals(listOf("single_2", "single_1", "burst_a"), cards.map { it.cardKey })
        assertTrue(cards.none { it.processed })
    }

    @Test
    fun decisionAndRollbackPersistProgressAndSummary() = runTest {
        val dao = db.flipYearDao()
        dao.createCleanupSession(session("s1"), listOf("single_1", "single_2", "burst_a"))

        dao.recordCleanupSessionDecision(
            sessionId = "s1",
            cardKey = "single_1",
            keptDelta = 1,
            favoritedDelta = 1,
            trashedDelta = 0,
            trashedBytesDelta = 0L,
            processedAtMillis = 2_000L
        )

        var cards = dao.getCleanupSessionCards("s1")
        assertTrue(cards.single { it.cardKey == "single_1" }.processed)
        assertFalse(cards.single { it.cardKey == "single_2" }.processed)
        dao.getActiveCleanupSession()!!.let { active ->
            assertEquals(1, active.keptCount)
            assertEquals(1, active.favoritedCount)
        }

        dao.completeCleanupSession("s1", 3_000L)
        dao.rollbackCleanupSessionDecision(
            sessionId = "s1",
            cardKey = "single_1",
            keptDelta = 1,
            favoritedDelta = 1,
            trashedDelta = 0,
            trashedBytesDelta = 0L,
            updatedAtMillis = 4_000L
        )

        cards = dao.getCleanupSessionCards("s1")
        assertFalse(cards.single { it.cardKey == "single_1" }.processed)
        dao.getActiveCleanupSession()!!.let { active ->
            assertEquals(CleanupSessionState.ACTIVE.name, active.state)
            assertEquals(0, active.keptCount)
            assertEquals(0, active.favoritedCount)
        }
    }


    @Test
    fun trashedPhotoIdsPersistAndDecisionRollbackIsIdempotent() = runTest {
        val dao = db.flipYearDao()
        dao.createCleanupSession(session("s1"), listOf("single_1"))

        dao.recordCleanupSessionDecision(
            sessionId = "s1",
            cardKey = "single_1",
            keptDelta = 0,
            favoritedDelta = 0,
            trashedDelta = 1,
            trashedBytesDelta = 100L,
            trashedPhotoIds = setOf(1L),
            processedAtMillis = 2_000L
        )
        dao.recordCleanupSessionDecision(
            sessionId = "s1",
            cardKey = "single_1",
            keptDelta = 0,
            favoritedDelta = 0,
            trashedDelta = 1,
            trashedBytesDelta = 100L,
            trashedPhotoIds = setOf(1L),
            processedAtMillis = 2_100L
        )

        dao.getActiveCleanupSession()!!.let { active ->
            assertEquals(1, active.trashedCount)
            assertEquals(100L, active.trashedBytes)
            assertEquals(setOf(1L), active.trashedPhotoIds)
        }

        dao.rollbackCleanupSessionDecision(
            sessionId = "s1",
            cardKey = "single_1",
            keptDelta = 0,
            favoritedDelta = 0,
            trashedDelta = 1,
            trashedBytesDelta = 100L,
            trashedPhotoIds = setOf(1L),
            updatedAtMillis = 3_000L
        )
        dao.rollbackCleanupSessionDecision(
            sessionId = "s1",
            cardKey = "single_1",
            keptDelta = 0,
            favoritedDelta = 0,
            trashedDelta = 1,
            trashedBytesDelta = 100L,
            trashedPhotoIds = setOf(1L),
            updatedAtMillis = 3_100L
        )

        dao.getActiveCleanupSession()!!.let { active ->
            assertEquals(0, active.trashedCount)
            assertEquals(0L, active.trashedBytes)
            assertEquals(emptySet<Long>(), active.trashedPhotoIds)
        }
    }


    @Test
    fun decisionStillCountsWhenReconciliationSkippedCardFirst() = runTest {
        val dao = db.flipYearDao()
        dao.createCleanupSession(session("s1"), listOf("single_1"))
        dao.skipCleanupSessionCards("s1", listOf("single_1"), 1_500L)

        dao.recordCleanupSessionDecision(
            sessionId = "s1",
            cardKey = "single_1",
            keptDelta = 1,
            favoritedDelta = 0,
            trashedDelta = 0,
            trashedBytesDelta = 0L,
            processedAtMillis = 2_000L
        )

        dao.getActiveCleanupSession()!!.let { active ->
            assertEquals(1, active.keptCount)
        }
        assertTrue(dao.getCleanupSessionCards("s1").single().decisionRecorded)
    }


    @Test
    fun supersededDecisionCanBeRolledBackAndReplaced() = runTest {
        val dao = db.flipYearDao()
        dao.createCleanupSession(session("s1"), listOf("single_1"))
        dao.recordCleanupSessionDecision(
            sessionId = "s1",
            cardKey = "single_1",
            keptDelta = 1,
            favoritedDelta = 1,
            trashedDelta = 0,
            trashedBytesDelta = 0L,
            processedAtMillis = 2_000L
        )
        dao.rollbackCleanupSessionDecision(
            sessionId = "s1",
            cardKey = "single_1",
            keptDelta = 1,
            favoritedDelta = 1,
            trashedDelta = 0,
            trashedBytesDelta = 0L,
            updatedAtMillis = 2_100L
        )
        dao.recordCleanupSessionDecision(
            sessionId = "s1",
            cardKey = "single_1",
            keptDelta = 0,
            favoritedDelta = 0,
            trashedDelta = 1,
            trashedBytesDelta = 100L,
            trashedPhotoIds = setOf(1L),
            processedAtMillis = 2_200L
        )

        dao.getActiveCleanupSession()!!.let { active ->
            assertEquals(0, active.keptCount)
            assertEquals(0, active.favoritedCount)
            assertEquals(1, active.trashedCount)
            assertEquals(setOf(1L), active.trashedPhotoIds)
        }
    }

    @Test
    fun persistedUndoActionSurvivesRebindAndMarksUndoneIdempotently() = runTest {
        val dao = db.flipYearDao()
        dao.createCleanupSession(session("undo"), listOf("single_1"))
        val action = CleanupSessionActionEntity(
            sessionId = "undo",
            actionId = "action-1",
            snapshotId = 42L,
            cardKey = "single_1",
            operationId = "operation-1",
            photoStatesJson = "[]",
            description = "已撤回移入回收站",
            actionLabel = "撤销：移入回收站 1 项",
            createdAtMillis = 2_000L
        )
        dao.upsertCleanupSessionAction(action)

        assertEquals(listOf(action), dao.getActiveCleanupSessionActions("undo"))
        assertEquals(1, dao.markCleanupSessionActionUndone("undo", 42L, 3_000L))
        assertEquals(0, dao.markCleanupSessionActionUndone("undo", 42L, 3_100L))
        assertEquals(emptyList<CleanupSessionActionEntity>(), dao.getActiveCleanupSessionActions("undo"))
    }


    @Test
    fun creatingSecondSessionAbandonsFirstAndSyncAppendsOnlyMissingCards() = runTest {
        val dao = db.flipYearDao()
        dao.createCleanupSession(session("s1", 1_000L), listOf("single_1"))
        dao.createCleanupSession(session("s2", 2_000L), listOf("single_2"))

        assertEquals("s2", dao.getActiveCleanupSession()!!.sessionId)

        dao.syncCleanupSessionCards("s2", listOf("single_2", "single_3"), 3_000L)
        dao.syncCleanupSessionCards("s2", listOf("single_2", "single_3"), 4_000L)

        val cards = dao.getCleanupSessionCards("s2")
        assertEquals(listOf("single_2", "single_3"), cards.map { it.cardKey })
        assertEquals(listOf(0, 1), cards.map { it.ordinal })
    }

    @Test
    fun statusSessionAndUndoActionCommitTogether() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(
            listOf(
                PhotoItemEntity(
                    id = 7L,
                    year = 2026,
                    month = 11,
                    day = 30,
                    takenAtMillis = 7L,
                    fileSizeBytes = 500L,
                    widthPx = 10,
                    heightPx = 10,
                    status = PhotoStatus.UNREVIEWED.name
                )
            )
        )
        dao.createCleanupSession(session("atomic"), listOf("single_7"))
        val action = CleanupSessionActionEntity(
            sessionId = "atomic",
            actionId = "7",
            snapshotId = 7L,
            cardKey = "single_7",
            operationId = "7",
            photoStatesJson = "[]",
            description = "undo",
            actionLabel = "undo",
            createdAtMillis = 2_000L
        )

        dao.commitCleanupPhotoStatusDecision(
            ids = listOf(7L),
            status = PhotoStatus.TRASHED.name,
            trashedAtMillis = 2_000L,
            cleanupStreakDays = 3,
            sessionId = "atomic",
            cardKey = "single_7",
            keptDelta = 0,
            favoritedDelta = 0,
            trashedDelta = 1,
            trashedBytesDelta = 500L,
            trashedPhotoIds = setOf(7L),
            processedAtMillis = 2_000L,
            action = action
        )

        assertEquals(PhotoStatus.TRASHED.name, dao.getPhotosByIds(listOf(7L)).single().status)
        assertTrue(dao.getCleanupSessionCards("atomic").single { it.cardKey == "single_7" }.processed)
        assertEquals(listOf(action), dao.getActiveCleanupSessionActions("atomic"))
        assertEquals(3, dao.getCleanupStatsSync()?.cleanedStreakDays)
    }


    @Test
    fun undoRollbackRestoresMediaSessionAndActionTogether() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(
            listOf(
                PhotoItemEntity(
                    id = 8L,
                    year = 2026,
                    month = 11,
                    day = 30,
                    takenAtMillis = 8L,
                    fileSizeBytes = 600L,
                    widthPx = 10,
                    heightPx = 10,
                    status = PhotoStatus.UNREVIEWED.name
                )
            )
        )
        dao.createCleanupSession(session("atomic-undo"), listOf("single_8"))
        val action = CleanupSessionActionEntity(
            sessionId = "atomic-undo",
            actionId = "8",
            snapshotId = 8L,
            cardKey = "single_8",
            operationId = "8",
            photoStatesJson = "[]",
            description = "undo",
            actionLabel = "undo",
            createdAtMillis = 2_000L
        )
        dao.commitCleanupPhotoStatusDecision(
            ids = listOf(8L),
            status = PhotoStatus.TRASHED.name,
            trashedAtMillis = 2_000L,
            cleanupStreakDays = 3,
            sessionId = "atomic-undo",
            cardKey = "single_8",
            keptDelta = 0,
            favoritedDelta = 0,
            trashedDelta = 1,
            trashedBytesDelta = 600L,
            trashedPhotoIds = setOf(8L),
            processedAtMillis = 2_000L,
            action = action
        )

        dao.rollbackCleanupDecisionAndRestorePhotoStates(
            restores = listOf(
                PhotoRestoreSpec(
                    photoId = 8L,
                    status = PhotoStatus.UNREVIEWED.name,
                    trashedAtMillis = null,
                    isFavorite = false,
                    favoritedAtMillis = null,
                    bucketName = null,
                    year = 2026,
                    month = 11
                )
            ),
            sessionId = "atomic-undo",
            cardKey = "single_8",
            keptDelta = 0,
            favoritedDelta = 0,
            trashedDelta = 1,
            trashedBytesDelta = 600L,
            trashedPhotoIds = setOf(8L),
            snapshotId = 8L,
            updatedAtMillis = 3_000L
        )

        assertEquals(PhotoStatus.UNREVIEWED.name, dao.getPhotosByIds(listOf(8L)).single().status)
        assertFalse(dao.getCleanupSessionCards("atomic-undo").single { it.cardKey == "single_8" }.processed)
        assertEquals(0, dao.getActiveCleanupSession()!!.trashedCount)
        assertEquals(emptyList<CleanupSessionActionEntity>(), dao.getActiveCleanupSessionActions("atomic-undo"))
    }

    @Test
    fun albumAssignmentSessionAndUndoActionCommitTogether() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(
            listOf(
                PhotoItemEntity(
                    id = 9L,
                    year = 2026,
                    month = 11,
                    day = 30,
                    takenAtMillis = 9L,
                    fileSizeBytes = 700L,
                    widthPx = 10,
                    heightPx = 10,
                    status = PhotoStatus.UNREVIEWED.name,
                    bucketName = "旧相册"
                )
            )
        )
        dao.createCleanupSession(session("album-assign"), listOf("single_9"))
        val action = CleanupSessionActionEntity(
            sessionId = "album-assign",
            actionId = "9",
            snapshotId = 9L,
            cardKey = "single_9",
            operationId = "9",
            photoStatesJson = "[]",
            description = "undo",
            actionLabel = "undo",
            createdAtMillis = 2_000L
        )

        dao.commitCleanupPhotoAlbumDecision(
            ids = listOf(9L),
            status = PhotoStatus.KEPT.name,
            cleanupStreakDays = null,
            targetAlbumName = "旅行日记",
            targetYear = 2025,
            targetMonth = 3,
            sessionId = "album-assign",
            cardKey = "single_9",
            keptDelta = 1,
            favoritedDelta = 0,
            processedAtMillis = 2_000L,
            action = action
        )

        dao.getPhotosByIds(listOf(9L)).single().let { row ->
            assertEquals(PhotoStatus.KEPT.name, row.status)
            assertEquals("旅行日记", row.bucketName)
            assertEquals(2025, row.year)
            assertEquals(3, row.month)
        }
        assertTrue(dao.getCleanupSessionCards("album-assign").single { it.cardKey == "single_9" }.processed)
        assertEquals(listOf(action), dao.getActiveCleanupSessionActions("album-assign"))
        assertEquals(1, dao.getActiveCleanupSession()!!.keptCount)

        dao.rollbackCleanupDecisionAndRestorePhotoStates(
            restores = listOf(
                PhotoRestoreSpec(
                    photoId = 9L,
                    status = PhotoStatus.UNREVIEWED.name,
                    trashedAtMillis = null,
                    isFavorite = false,
                    favoritedAtMillis = null,
                    bucketName = "旧相册",
                    year = 2026,
                    month = 11
                )
            ),
            sessionId = "album-assign",
            cardKey = "single_9",
            keptDelta = 1,
            favoritedDelta = 0,
            trashedDelta = 0,
            trashedBytesDelta = 0L,
            trashedPhotoIds = emptySet(),
            snapshotId = 9L,
            updatedAtMillis = 3_000L
        )

        dao.getPhotosByIds(listOf(9L)).single().let { row ->
            assertEquals(PhotoStatus.UNREVIEWED.name, row.status)
            assertEquals("旧相册", row.bucketName)
            assertEquals(2026, row.year)
            assertEquals(11, row.month)
        }
        assertFalse(dao.getCleanupSessionCards("album-assign").single { it.cardKey == "single_9" }.processed)
        assertEquals(0, dao.getActiveCleanupSession()!!.keptCount)
        assertEquals(emptyList<CleanupSessionActionEntity>(), dao.getActiveCleanupSessionActions("album-assign"))
    }

    @Test
    fun restoreTrashedPhotosReturnsOnlyRowsActuallyRestored() = runTest {
        val dao = db.flipYearDao()
        fun photo(id: Long, status: PhotoStatus) = PhotoItemEntity(
            id = id,
            year = 2026,
            month = 11,
            day = 30,
            takenAtMillis = id,
            fileSizeBytes = 100L,
            widthPx = 10,
            heightPx = 10,
            status = status.name,
            trashedAtMillis = if (status == PhotoStatus.TRASHED) id * 10 else null
        )
        dao.insertPhotos(
            listOf(
                photo(21L, PhotoStatus.TRASHED),
                photo(22L, PhotoStatus.TRASHED),
                photo(23L, PhotoStatus.KEPT)
            )
        )

        val restoredIds = dao.restoreTrashedPhotos(listOf(21L, 22L, 23L, 99L, 21L))

        assertEquals(listOf(21L, 22L), restoredIds)
        val rows = dao.getPhotosByIds(listOf(21L, 22L, 23L)).associateBy { it.id }
        assertEquals(PhotoStatus.UNREVIEWED.name, rows.getValue(21L).status)
        assertEquals(null, rows.getValue(21L).trashedAtMillis)
        assertEquals(PhotoStatus.UNREVIEWED.name, rows.getValue(22L).status)
        assertEquals(PhotoStatus.KEPT.name, rows.getValue(23L).status)
    }

    @Test
    fun trashPhotosIfActionableReturnsOnlyChangedIds() = runTest {
        val dao = db.flipYearDao()
        fun photo(id: Long, status: PhotoStatus) = PhotoItemEntity(
            id = id,
            year = 2026,
            month = 11,
            day = 30,
            takenAtMillis = id,
            fileSizeBytes = 100L,
            widthPx = 10,
            heightPx = 10,
            status = status.name,
            trashedAtMillis = if (status == PhotoStatus.TRASHED) id * 10 else null
        )
        dao.insertPhotos(
            listOf(
                photo(31L, PhotoStatus.TRASHED),
                photo(32L, PhotoStatus.KEPT),
                photo(33L, PhotoStatus.PURGED)
            )
        )

        val changedIds = dao.trashPhotosIfActionable(listOf(31L, 32L, 33L, 99L, 32L), 9_999L, null)

        assertEquals(listOf(32L), changedIds)
        val rows = dao.getPhotosByIds(listOf(31L, 32L, 33L)).associateBy { it.id }
        assertEquals(310L, rows.getValue(31L).trashedAtMillis)
        assertEquals(PhotoStatus.TRASHED.name, rows.getValue(32L).status)
        assertEquals(PhotoStatus.PURGED.name, rows.getValue(33L).status)
    }

    @Test
    fun unchangedCleanerPhotoDoesNotRecordDecisionOrSummary() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(
            listOf(
                PhotoItemEntity(
                    id = 41L,
                    year = 2026,
                    month = 11,
                    day = 30,
                    takenAtMillis = 41L,
                    fileSizeBytes = 100L,
                    widthPx = 10,
                    heightPx = 10,
                    status = PhotoStatus.TRASHED.name,
                    trashedAtMillis = 410L,
                    reclaimStage = "APP_STAGED",
                    trashSource = "USER"
                )
            )
        )
        dao.createCleanupSession(session("unchanged"), listOf("single_41"))

        val failure = runCatching {
            dao.commitCleanupPhotoStatusDecision(
                ids = listOf(41L),
                status = PhotoStatus.TRASHED.name,
                trashedAtMillis = 410L,
                cleanupStreakDays = 4,
                sessionId = "unchanged",
                cardKey = "single_41",
                keptDelta = 0,
                favoritedDelta = 0,
                trashedDelta = 1,
                trashedBytesDelta = 100L,
                trashedPhotoIds = setOf(41L),
                processedAtMillis = 2_000L,
                action = null
            )
        }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        assertFalse(dao.getCleanupSessionCards("unchanged").single().processed)
        assertEquals(0, dao.getCleanupSession("unchanged")?.trashedCount)
        assertEquals(null, dao.getCleanupStatsSync())
    }

    @Test
    fun manualLocationBatchDoesNotCountIdenticalScannedValuesAsChanges() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(
            listOf(
                PhotoItemEntity(
                    id = 42L,
                    year = 2026,
                    month = 11,
                    day = 30,
                    takenAtMillis = 42L,
                    fileSizeBytes = 100L,
                    widthPx = 10,
                    heightPx = 10,
                    locationName = "京都",
                    latitude = 35.0116,
                    longitude = 135.7681,
                    gpsScanned = true
                )
            )
        )

        val unchanged = dao.applyManualLocationBatch(
            listOf(LocationBatchUpdate(42L, "京都", 35.0116, 135.7681))
        )
        val changed = dao.applyManualLocationBatch(
            listOf(LocationBatchUpdate(42L, "大阪", 34.6937, 135.5023))
        )

        assertTrue(unchanged.isEmpty())
        assertEquals(listOf(42L), changed)
    }

    @Test
    fun restoredQueueContainsOnlyPersistedUnprocessedCardsThatStillExist() {
        fun photo(id: Long) = PhotoItemEntity(
            id = id,
            year = 2026,
            month = 11,
            day = 30,
            takenAtMillis = id,
            fileSizeBytes = 100L,
            widthPx = 10,
            heightPx = 10,
            status = PhotoStatus.UNREVIEWED.name
        )
        val entity = session("s1")
        val active = ActiveCleanerSession(
            entity = entity,
            cards = listOf(
                CleanupSessionCardEntity("s1", "single_1", 0, processed = true),
                CleanupSessionCardEntity("s1", "single_3", 1),
                CleanupSessionCardEntity("s1", "single_2", 2)
            )
        )
        val currentQueue = listOf(
            CleanupCardItem.SinglePhoto(photo(99L)),
            CleanupCardItem.SinglePhoto(photo(2L)),
            CleanupCardItem.SinglePhoto(photo(1L))
        )

        val restored = restoreCleanerQueueOrder(active, currentQueue)

        assertEquals(listOf("single_2"), restored.map { it.stableKey })
        assertFalse(restored.any { it.stableKey == "single_99" })
        assertFalse(active.cards.single { it.cardKey == "single_3" }.processed)
    }

    @Test
    fun freezingCleanerSpecPersistsExactPhotoIdsFromConfirmedQueue() {
        fun photo(id: Long) = PhotoItemEntity(
            id = id,
            year = 2026,
            month = 11,
            day = 30,
            takenAtMillis = id,
            fileSizeBytes = 100L,
            widthPx = 10,
            heightPx = 10,
            status = PhotoStatus.UNREVIEWED.name
        )
        val spec = CleanerSessionSpec(
            title = "2026年",
            source = CleanerEntrySource.FLIPBOOK,
            year = 2026
        )
        val queue = listOf(
            CleanupCardItem.SinglePhoto(photo(1L)),
            CleanupCardItem.BurstStack("b", listOf(photo(2L), photo(3L)), photo(2L))
        )

        val frozen = freezeCleanerSessionSpec(spec, queue)

        assertTrue(frozen.isCustom)
        assertEquals(setOf(1L, 2L, 3L), frozen.customPhotoIds)
        assertEquals(CleanerEntrySource.FLIPBOOK, frozen.source)
    }

    @Test
    fun focusedDayScopeFiltersBurstMembersBeforeFreezingQueue() {
        fun photo(id: Long, day: Int) = PhotoItemEntity(
            id = id,
            year = 2026,
            month = 11,
            day = day,
            takenAtMillis = id,
            fileSizeBytes = 100L,
            widthPx = 10,
            heightPx = 10,
            status = PhotoStatus.UNREVIEWED.name
        )
        val day29 = photo(29L, 29)
        val day30 = photo(30L, 30)
        val queue = listOf(CleanupCardItem.BurstStack("burst", listOf(day29, day30), day30))

        val scoped = filterCleanupQueueByScope(queue, day = 29, mediaFilter = MediaFilter.ALL)

        assertEquals(listOf("single_29"), scoped.map { it.stableKey })
        assertEquals(setOf(29L), freezeCleanerSessionSpec(
            CleanerSessionSpec("2026年11月29日", CleanerEntrySource.FLIPBOOK, year = 2026, month = 11, day = 29),
            scoped
        ).customPhotoIds)
    }

    @Test
    fun cleanupSessionMatchIncludesOriginalSource() {
        val gallerySpec = CleanerSessionSpec("same range", CleanerEntrySource.GALLERY, year = 2026, month = 11)
        assertFalse(gallerySpec.matches(session("same-range", created = 1_000L)))
    }
}
