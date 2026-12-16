package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Serializes library scans and compression publication across repository instances in this process.
 * External MediaStore I/O remains outside Room transactions.
 */
internal class MediaMutationCoordinator(
    private val dao: FlipYearDao,
    private val batchEditor: BatchMediaEditor,
    artifacts: CompressionArtifactStore = batchEditor.compressionArtifacts
) {
    private val operationJournal = MediaOperationJournal(dao)
    private val compressionRecovery = CompressionRecovery(dao, artifacts)
    private val mutationMutex = sharedMutationMutex

    suspend fun <T> withLibraryMutation(block: suspend () -> T): T =
        mutationMutex.withLock { block() }

    suspend fun compressPhotosNearLossless(
        photos: List<PhotoItemEntity>,
        preset: CompressionPreset,
        isCurrent: () -> Boolean,
        validate: suspend (List<PhotoItemEntity>) -> Boolean,
        onProgress: (processed: Int, total: Int, savedBytesSoFar: Long) -> Unit
    ): BatchCompressionResult = withContext(Dispatchers.IO) {
        mutationMutex.withLock {
            val requested = photos.distinctBy { it.id }
            val current = requested.map { it.id }.chunked(FlipYearDao.SQLITE_BIND_CHUNK)
                .flatMap { dao.getPhotosByIds(it) }.associateBy { it.id }
            val eligible = requested.mapNotNull { expected ->
                current[expected.id]?.takeIf {
                    it.sameIndexSource(expected) &&
                        it.status in listOf(PhotoStatus.UNREVIEWED.name, PhotoStatus.KEPT.name) &&
                        it.mediaVisibility == MediaVisibility.VISIBLE.name
                }
            }
            if (!isCurrent()) throw MediaScanAccessException()
            check(validate(eligible)) { "Compression selection changed" }
            val result = batchEditor.compressPhotosWithJournal(eligible, preset, operationJournal, onProgress)
            if (result.compressedUpdates.isNotEmpty()) {
                if (!isCurrent()) throw MediaScanAccessException()
                val newCopies = result.compressedUpdates.mapNotNull { it.newCompressedPhoto }
                val originalIds = result.compressedUpdates.map { it.id }
                val journalIds = result.compressedUpdates.mapNotNull { it.journalOperationId }
                check(newCopies.size == originalIds.size) { "Compressed copy not registered" }
                check(journalIds.size == newCopies.count { !it.isSample }) { "Missing compression journal evidence" }
                val sources = eligible.filter { it.id in originalIds }
                check(isCurrent() && validate(sources)) { "Compression source access changed" }
                dao.applySafeCompressedPhotosBatch(
                    newCompressedPhotos = newCopies,
                    originalPhotoIdsToTrash = originalIds,
                    trashedAtMillis = System.currentTimeMillis(),
                    isCurrent = isCurrent,
                    journalOperationIds = journalIds,
                    expectedSources = sources
                )
            }
            result.copy(failedCount = result.failedCount + requested.size - eligible.size)
        }
    }

    suspend fun reconcileInterruptedCompressionOperations(): CompressionRecoveryReport = withContext(Dispatchers.IO) {
        mutationMutex.withLock {
            val entries = dao.getUnresolvedMediaOperations()
            var failedChecks = 0
            for (entry in entries) {
                if (entry.lastError == CompressionRecoveryOutcome.REMOVED.name) continue
                val outcome = try {
                    compressionRecovery.inspect(entry)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    android.util.Log.w("MediaMutationCoordinator", "Could not check compression artifact", error)
                    CompressionRecoveryOutcome.CHECK_FAILED
                }
                if (outcome == CompressionRecoveryOutcome.CHECK_FAILED) failedChecks++
                if (entry.stage != MediaOperationStage.NEEDS_RECONCILIATION.name || entry.lastError != outcome.name) {
                    // Persist the result even if a permission refresh has cancelled this scan.
                    withContext(NonCancellable) {
                        operationJournal.needsReconciliation(entry.operationId, outcome.name)
                    }
                }
            }
            CompressionRecoveryReport(entries.size, failedChecks)
        }
    }

    suspend fun acknowledgeRecoveryOperation(operationId: String): Int = withContext(Dispatchers.IO) {
        mutationMutex.withLock {
            dao.acknowledgeRecoveryOperation(operationId, System.currentTimeMillis())
        }
    }

    private companion object {
        private val sharedMutationMutex = Mutex()
    }
}
