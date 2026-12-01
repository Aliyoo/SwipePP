package com.example.data.smarttag

import android.util.Log
import com.example.data.FlipYearDao
import com.example.data.PhotoEmbeddingEntity
import com.example.data.SmartTagBatchUpdate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Incremental background indexer that walks every photo row whose stored
 * `contentLabelVersion` is older than the current taxonomy, decodes a small bitmap,
 * runs CN-CLIP analysis, and writes tags in batched Room transactions
 * (one Flow invalidation per batch instead of one per photo).
 */
class SmartTaggingPipeline(
    private val dao: FlipYearDao,
    private val analyzer: SmartTagAnalyzer,
    private val drawableResolver: (String?) -> Int?
) {

    data class Progress(
        val processed: Int = 0,
        val total: Int = 0,
        val tagged: Int = 0,
        val failed: Int = 0,
        val lastError: String? = null,
        val isRunning: Boolean = false
    )

    /**
     * Processes up to [maxItems] pending photos in batches. Cooperative cancellation friendly:
     * the caller owns the coroutine scope and may cancel at any time between items.
     *
     * @return number of photos successfully persisted (including confirmed low-information images)
     */
    suspend fun runPending(
        maxItems: Int = Int.MAX_VALUE,
        onProgress: (Progress) -> Unit = {}
    ): Int = withContext(Dispatchers.IO) {
        val version = SmartTagHeuristics.CONTENT_LABEL_VERSION
        val total = dao.countPhotosPendingSmartTagging(version).coerceAtMost(maxItems)
        if (total <= 0) {
            onProgress(Progress(0, 0, 0, isRunning = false))
            return@withContext 0
        }
        onProgress(Progress(0, total, 0, isRunning = true))

        var processed = 0
        var tagged = 0
        var failed = 0
        var lastError: String? = null
        var attempted = 0
        var afterId = 0L
        while (attempted < total) {
            currentCoroutineContext().ensureActive()
            val batchLimit = minOf(total - attempted, if (attempted == 0) FIRST_BATCH_SIZE else BATCH_SIZE)
            val batch = dao.getPendingSmartTaggingAfter(version, afterId, batchLimit)
            if (batch.isEmpty()) break

            val labelUpdates = ArrayList<SmartTagBatchUpdate>(batch.size)
            val embeddings = ArrayList<PhotoEmbeddingEntity>(batch.size)
            val staleEmbeddingIds = ArrayList<Long>()
            var modelUnavailable = false

            for (photo in batch) {
                currentCoroutineContext().ensureActive()
                afterId = photo.id
                attempted++
                val bitmap = analyzer.decodeBitmapFor(photo, drawableResolver)
                if (bitmap == null) {
                    failed++
                    lastError = "图片解码失败，保留待重试状态"
                    continue
                }
                val result = analyzer.analyze(bitmap)
                if (!result.usedClip) {
                    failed++
                    lastError = "智能分析暂不可用，保留待重试状态"
                    modelUnavailable = true
                    break
                }
                labelUpdates.add(
                    SmartTagBatchUpdate(
                        id = photo.id,
                        labelsCsv = result.categoryKeys.joinToString(","),
                        expectedSource = photo
                    )
                )
                val embBytes = result.embeddingFp16
                if (embBytes != null) {
                    embeddings.add(
                        PhotoEmbeddingEntity(
                            photoId = photo.id,
                            embeddingFp16 = embBytes,
                            updatedAtMillis = System.currentTimeMillis()
                        )
                    )
                } else {
                    staleEmbeddingIds.add(photo.id)
                }
                delay(INTER_ITEM_DELAY_MS)
            }

            currentCoroutineContext().ensureActive()
            try {
                if (labelUpdates.isNotEmpty()) {
                    val committed = dao.applySmartTagBatch(labelUpdates, embeddings, version, staleEmbeddingIds).toSet()
                    processed += committed.size
                    tagged += labelUpdates.count { it.id in committed && it.labelsCsv.isNotBlank() }
                    val rejected = labelUpdates.size - committed.size
                    if (rejected > 0) {
                        failed += rejected
                        lastError = "部分媒体在索引期间已变化，保留待重试状态"
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "batch write failed", e)
                lastError = e.message ?: "标签批量写入失败"
                failed += labelUpdates.size
                break
            }
            onProgress(Progress(processed, total, tagged, failed, lastError, isRunning = true))
            // A bad decode remains pending for another run, but the cursor moves forward.
            // A global model failure stops this pass instead of repeatedly invoking inference.
            if (modelUnavailable) break
        }

        onProgress(Progress(processed, total, tagged, failed, lastError, isRunning = false))
        processed
    }

    fun close() = analyzer.close()

    companion object {
        // NOTE: decoded bitmaps are never recycled here — resource drawables share a single
        // framework-cached Bitmap instance, and recycling it corrupts both later inference
        // and any UI currently rendering the same drawable. The small 512px decodes are
        // short-lived garbage the GC reclaims cheaply.
        private const val TAG = "SmartTaggingPipeline"
        private const val FIRST_BATCH_SIZE = 12
        private const val BATCH_SIZE = 24
        private const val INTER_ITEM_DELAY_MS = 24L
    }
}
