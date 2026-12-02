package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Serializes library scans and compression publication within one repository.
 * External MediaStore I/O remains outside Room transactions.
 */
internal class MediaMutationCoordinator(
    private val dao: FlipYearDao,
    private val batchEditor: BatchMediaEditor
) {
    private val operationJournal = MediaOperationJournal(dao)
    private val mutationMutex = Mutex()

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
            check(isCurrent() && validate(eligible)) { "Compression selection changed" }
            val result = batchEditor.compressPhotosWithJournal(eligible, preset, operationJournal, onProgress)
            if (result.compressedUpdates.isNotEmpty()) {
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

    /**
     * Detect interrupted operations without guessing whether a missing/hidden file was deleted.
     * Recovery is deliberately non-destructive: unresolved entries are retained for inspection.
     */
    suspend fun reconcileInterruptedCompressionOperations(): Int = withContext(Dispatchers.IO) {
        if (!mutationMutex.tryLock()) return@withContext 0
        try {
            val entries = dao.getUnresolvedMediaOperations()
            for (entry in entries) {
                if (entry.stage != MediaOperationStage.NEEDS_RECONCILIATION.name) {
                    operationJournal.needsReconciliation(entry.operationId, "Interrupted before atomic database commit")
                }
            }
            entries.size
        } finally {
            mutationMutex.unlock()
        }
    }

}
