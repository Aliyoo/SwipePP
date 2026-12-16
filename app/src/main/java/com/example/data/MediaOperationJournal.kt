package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Write-ahead evidence for operations spanning MediaStore and Room. The first
 * supported operation is safe compression. Unknown states are never permission
 * to delete an original or a possibly unrelated file.
 */
enum class MediaOperationStage {
    CREATED,
    TARGET_CREATED,
    FILE_VERIFIED,
    COMPLETED,
    FAILED,
    NEEDS_RECONCILIATION,
    ACKNOWLEDGED
}

@Entity(tableName = "media_operation_journal")
data class MediaOperationJournalEntity(
    @PrimaryKey val operationId: String,
    val operationType: String,
    val sourcePhotoId: Long,
    val sourceContentUri: String,
    val targetDisplayName: String,
    val targetContentUri: String?,
    val stage: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val lastError: String?
)

/** File mutations stay outside the database transaction; stages are persisted before and after them. */
class MediaOperationJournal(private val dao: FlipYearDao) {
    suspend fun beginCompression(operationId: String, photo: PhotoItemEntity, targetDisplayName: String, operationType: String = "COMPRESSION") {
        val now = System.currentTimeMillis()
        dao.insertMediaOperation(MediaOperationJournalEntity(
            operationId = operationId,
            operationType = operationType,
            sourcePhotoId = photo.id,
            sourceContentUri = requireNotNull(photo.contentUri),
            targetDisplayName = targetDisplayName,
            targetContentUri = null,
            stage = MediaOperationStage.CREATED.name,
            createdAtMillis = now,
            updatedAtMillis = now,
            lastError = null
        ))
    }

    suspend fun targetCreated(operationId: String, uri: String) {
        check(dao.transitionMediaOperation(
            operationId, MediaOperationStage.CREATED.name, MediaOperationStage.TARGET_CREATED.name,
            uri, System.currentTimeMillis(), null
        ) == 1) { "Compression journal target transition failed" }
    }

    suspend fun fileVerified(operationId: String, uri: String) {
        check(dao.transitionMediaOperation(
            operationId, MediaOperationStage.TARGET_CREATED.name, MediaOperationStage.FILE_VERIFIED.name,
            uri, System.currentTimeMillis(), null
        ) == 1) { "Compression journal verification transition failed" }
    }

    suspend fun targetRemoved(operationId: String, uri: String, error: String) {
        check(dao.transitionMediaOperation(
            operationId, MediaOperationStage.TARGET_CREATED.name, MediaOperationStage.FAILED.name,
            uri, System.currentTimeMillis(), error
        ) == 1) { "Compression journal cleanup transition failed" }
    }

    suspend fun needsReconciliation(operationId: String, error: String) {
        dao.markMediaOperationNeedsReconciliation(operationId, System.currentTimeMillis(), error)
    }

    suspend fun pendingCount(): Int = dao.countUnresolvedMediaOperations()
}
