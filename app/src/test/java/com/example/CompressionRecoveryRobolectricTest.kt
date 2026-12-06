package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.BatchMediaEditor
import com.example.data.CompressionArtifact
import com.example.data.CompressionArtifactStore
import com.example.data.CompressionRecoveryOutcome
import com.example.data.FlipYearDatabase
import com.example.data.MediaMutationCoordinator
import com.example.data.MediaOperationJournalEntity
import com.example.data.MediaOperationStage
import com.example.data.MediaStoreCompressionArtifacts
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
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
import java.io.IOException
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CompressionRecoveryRobolectricTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: FlipYearDatabase
    private lateinit var store: FakeArtifacts
    private lateinit var coordinator: MediaMutationCoordinator
    private val originalUri = "content://media/external/images/media/17"
    private val targetUri = "content://media/external_primary/images/media/23"

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(context, FlipYearDatabase::class.java).build()
        store = FakeArtifacts()
        coordinator = MediaMutationCoordinator(db.flipYearDao(), BatchMediaEditor(context), store)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun ownedOrphanCanBeCleanedEvenIfInterruptedBeforeTargetUriWasRecorded() = runTest {
        val dao = db.flipYearDao()
        val entry = operation(target = null, stage = MediaOperationStage.CREATED)
        val original = photo(id = 1, key = "img_17", uri = originalUri)
        dao.insertPhotos(listOf(original))
        dao.insertMediaOperation(entry)
        store.rows[entry.operationId] = listOf(CompressionArtifact(targetUri, isOwnedOutput = true))

        val report = coordinator.reconcileInterruptedCompressionOperations()
        assertEquals(1, report.unresolvedCount)
        assertEquals(0, report.failedChecks)
        assertEquals(listOf(targetUri), store.deleted)
        val recovered = dao.getMediaOperation(entry.operationId)!!
        assertEquals(MediaOperationStage.NEEDS_RECONCILIATION.name, recovered.stage)
        assertEquals(CompressionRecoveryOutcome.REMOVED.name, recovered.lastError)
        assertEquals(original, dao.getPhotosByIds(listOf(original.id)).single())

        coordinator.reconcileInterruptedCompressionOperations()
        assertEquals(listOf(targetUri), store.deleted)
        coordinator.acknowledgeRecoveryOperation(entry.operationId)
        assertEquals(MediaOperationStage.ACKNOWLEDGED.name, dao.getMediaOperation(entry.operationId)!!.stage)
    }

    @Test
    fun unownedAmbiguousOriginalAndIndexedArtifactsAreNeverDeleted() = runTest {
        val dao = db.flipYearDao()
        val unowned = operation(targetUri)
        val ambiguous = operation(null)
        val originalAlias = operation("content://media/external_primary/images/media/17")
        val indexed = operation("content://media/external/images/media/30")
        val completed = operation(targetUri, MediaOperationStage.COMPLETED)
        for (entry in listOf(unowned, ambiguous, originalAlias, indexed, completed)) dao.insertMediaOperation(entry)
        store.rows[unowned.operationId] = listOf(CompressionArtifact(targetUri, isOwnedOutput = false))
        store.rows[ambiguous.operationId] = listOf(
            CompressionArtifact(targetUri, isOwnedOutput = true),
            CompressionArtifact("content://media/external_primary/images/media/24", isOwnedOutput = true)
        )
        store.rows[originalAlias.operationId] = listOf(CompressionArtifact(originalAlias.targetContentUri!!, isOwnedOutput = true))
        store.rows[indexed.operationId] = listOf(CompressionArtifact("content://media/external_primary/images/media/30", isOwnedOutput = true))
        dao.insertPhotos(listOf(photo(id = 2, key = "external|img_30|volume-version|identity", uri = indexed.targetContentUri!!)))

        coordinator.reconcileInterruptedCompressionOperations()
        assertTrue(store.deleted.isEmpty())
        for (entry in listOf(unowned, ambiguous, originalAlias)) {
            assertEquals(CompressionRecoveryOutcome.UNVERIFIED.name, dao.getMediaOperation(entry.operationId)!!.lastError)
        }
        assertEquals(CompressionRecoveryOutcome.INDEXED.name, dao.getMediaOperation(indexed.operationId)!!.lastError)
        assertEquals(completed, dao.getMediaOperation(completed.operationId))
    }

    @Test
    fun providerFailureCanBeRetriedAndMissingTargetKeepsItsRecord() = runTest {
        val dao = db.flipYearDao()
        val entry = operation(targetUri)
        dao.insertMediaOperation(entry)
        store.failure = true
        val failed = coordinator.reconcileInterruptedCompressionOperations()
        assertEquals(1, failed.failedChecks)
        assertEquals(CompressionRecoveryOutcome.CHECK_FAILED.name, dao.getMediaOperation(entry.operationId)!!.lastError)
        assertTrue(store.deleted.isEmpty())

        store.failure = false
        val afterRetry = coordinator.reconcileInterruptedCompressionOperations()
        assertEquals(0, afterRetry.failedChecks)
        assertEquals(1, afterRetry.unresolvedCount)
        assertEquals(CompressionRecoveryOutcome.MISSING.name, dao.getMediaOperation(entry.operationId)!!.lastError)
        assertTrue(store.deleted.isEmpty())
    }

    @Test
    @Config(sdk = [28])
    fun preAndroid10KeepsUnverifiedArtifactAndRefusesDeletion() {
        val artifacts = MediaStoreCompressionArtifacts(context)
        val entry = operation(targetUri)
        assertEquals(listOf(CompressionArtifact(targetUri, isOwnedOutput = false)), artifacts.find(entry))
        assertFalse(artifacts.deleteOwned(targetUri, entry.targetDisplayName))
    }

    private fun operation(target: String?, stage: MediaOperationStage = MediaOperationStage.TARGET_CREATED): MediaOperationJournalEntity {
        val id = UUID.randomUUID().toString()
        return MediaOperationJournalEntity(
            operationId = id,
            operationType = "COMPRESSION",
            sourcePhotoId = 1,
            sourceContentUri = originalUri,
            targetDisplayName = "IMG_17_cmp_$id.jpg",
            targetContentUri = target,
            stage = stage.name,
            createdAtMillis = 100,
            updatedAtMillis = 100,
            lastError = null
        )
    }

    private fun photo(id: Long, key: String, uri: String) = PhotoItemEntity(
        id = id, mediaStoreKey = key, contentUri = uri, year = 2026, month = 4, day = 21,
        takenAtMillis = 100, fileSizeBytes = 1000, widthPx = 800, heightPx = 600,
        status = PhotoStatus.KEPT.name, isSample = false
    )

    private class FakeArtifacts : CompressionArtifactStore {
        var failure = false
        val rows = mutableMapOf<String, List<CompressionArtifact>>()
        val deleted = mutableListOf<String>()
        override fun find(entry: MediaOperationJournalEntity): List<CompressionArtifact> {
            if (failure) throw IOException("fake provider unavailable")
            return rows[entry.operationId].orEmpty()
        }

        override fun deleteOwned(uri: String, displayName: String): Boolean {
            deleted += uri
            return true
        }
    }
}
