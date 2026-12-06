package com.example.data.textindex

import android.graphics.Bitmap
import android.util.Log
import com.example.data.FlipYearDao
import com.example.data.PhotoItemEntity
import com.example.data.PhotoTextBatchUpdate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal const val OCR_ERROR_RECOGNIZER_UNAVAILABLE = "ocr_recognizer_unavailable"
internal const val OCR_ERROR_BATCH_WRITE_FAILED = "ocr_batch_write_failed"
internal const val OCR_DECODE_TARGET_MAX_DIM = 1600

/**
 * Incremental on-device OCR indexer. Empty OCR results are persisted as completed work, while
 * decode/model failures remain pending so a later scan can retry them without user intervention.
 */
class PhotoTextIndexingPipeline internal constructor(
    private val dao: FlipYearDao,
    private val analyzePhoto: suspend (PhotoItemEntity) -> String?
) {
    constructor(
        dao: FlipYearDao,
        decodeBitmap: suspend (PhotoItemEntity) -> Bitmap?,
        recognizeText: suspend (Bitmap) -> String?
    ) : this(
        dao = dao,
        analyzePhoto = { photo ->
            decodeBitmap(photo)?.let { bitmap -> recognizeText(bitmap) }
        }
    )

    private val runLock = sharedRunLock
    private val failures = mutableMapOf<Long, PhotoItemEntity>()

    data class Progress(
        val attempted: Int = 0,
        val total: Int = 0,
        val failed: Int = 0,
        val lastError: String? = null,
        val isRunning: Boolean = false
    )

    suspend fun runPending(
        includeDevice: Boolean,
        shouldContinue: () -> Boolean = { true },
        onProgress: suspend (Progress) -> Unit = {}
    ): Int = withContext(Dispatchers.IO) {
        runLock.withLock { runPendingLocked(includeDevice, shouldContinue, onProgress) }
    }

    private suspend fun runPendingLocked(
        includeDevice: Boolean,
        shouldContinue: () -> Boolean,
        onProgress: suspend (Progress) -> Unit
    ): Int {
        val version = PhotoTextSearchProcessor.OCR_TEXT_VERSION
        failures.clear()
        dao.deleteOrphanedPhotoTextStates()
        dao.deleteOrphanedPhotoTextFtsRows()
        val total = dao.countPhotosPendingPhotoText(version, includeDevice)
        if (total == 0) {
            onProgress(Progress())
            return 0
        }
        onProgress(Progress(total = total, isRunning = true))

        var processed = 0
        var attempted = 0
        var afterId = 0L
        var lastError: String? = null
        while (attempted < total) {
            currentCoroutineContext().ensureActive()
            if (!shouldContinue()) break
            val batchLimit = minOf(total - attempted, if (attempted == 0) FIRST_BATCH_SIZE else BATCH_SIZE)
            val batch = dao.getPendingPhotoTextAfter(version, afterId, batchLimit, includeDevice)
            if (batch.isEmpty()) break

            val updates = ArrayList<PhotoTextBatchUpdate>(batch.size)
            var consecutiveFailures = 0
            var recognizerUnavailable = false
            for (photo in batch) {
                currentCoroutineContext().ensureActive()
                if (!shouldContinue()) break
                afterId = photo.id
                attempted++
                val text = try {
                    analyzePhoto(photo)
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    Log.w(TAG, "OCR analysis failed", t)
                    null
                }
                if (text == null) {
                    failures[photo.id] = photo
                    lastError = OCR_ERROR_RECOGNIZER_UNAVAILABLE
                    consecutiveFailures++
                    if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                        recognizerUnavailable = true
                        break
                    }
                    continue
                }
                consecutiveFailures = 0
                updates.add(
                    PhotoTextBatchUpdate(
                        photo = photo,
                        ocrText = text,
                        receiptScore = PhotoTextSearchProcessor.receiptScore(text)
                    )
                )
                delay(INTER_ITEM_DELAY_MS)
            }

            currentCoroutineContext().ensureActive()
            if (!shouldContinue()) break
            try {
                if (updates.isNotEmpty()) {
                    val committed = dao.applyPhotoTextBatch(updates, version)
                    processed += committed.size
                    updates.forEach { failures.remove(it.photo.id) }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w(TAG, "OCR batch write failed", t)
                lastError = OCR_ERROR_BATCH_WRITE_FAILED
                updates.forEach { failures[it.photo.id] = it.photo }
                break
            }
            onProgress(Progress(attempted, total, failures.size, lastError, isRunning = true))
            if (recognizerUnavailable) break
        }

        val failed = failures.size
        onProgress(Progress(attempted, total, failed, lastError, isRunning = false))
        return processed
    }

    private companion object {
        const val TAG = "PhotoTextIndexing"
        const val FIRST_BATCH_SIZE = 8
        const val BATCH_SIZE = 16
        const val INTER_ITEM_DELAY_MS = 20L
        const val MAX_CONSECUTIVE_FAILURES = 4
        private val sharedRunLock = Mutex()
    }
}
