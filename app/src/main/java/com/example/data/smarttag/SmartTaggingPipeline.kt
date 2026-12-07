package com.example.data.smarttag

import android.util.Log
import com.example.data.FlipYearDao
import com.example.data.PhotoEmbeddingEntity
import com.example.data.MediaSubtype
import com.example.data.PhotoItemEntity
import com.example.data.SmartTagBatchUpdate
import com.example.data.sameIndexSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Incremental background indexer that walks every photo row whose stored
 * `contentLabelVersion` is older than the current taxonomy, decodes a small bitmap,
 * runs CN-CLIP analysis, and writes tags in batched Room transactions
 * (one Flow invalidation per batch instead of one per photo).
 */
class SmartTaggingPipeline internal constructor(
    private val dao: FlipYearDao,
    private val analyzePhoto: suspend (PhotoItemEntity) -> SmartTagAnalyzer.SmartTagResult?
) {
    constructor(
        dao: FlipYearDao,
        analyzer: SmartTagAnalyzer,
        drawableResolver: (String?) -> Int?
    ) : this(dao, { photo ->
        analyzer.decodeBitmapFor(photo, drawableResolver)?.let { analyzer.analyze(it) }
    })

    private val runLock = sharedRunLock
    private val failures = mutableMapOf<Long, PhotoItemEntity>()

    data class Progress(
        val attempted: Int = 0,
        val total: Int = 0,
        val failed: Int = 0,
        val lastError: String? = null,
        val isRunning: Boolean = false
    )

    /**
     * Processes pending media in batches. Cooperative cancellation friendly:
     * the caller owns the coroutine scope and may cancel at any time between items.
     *
     * @return number of photos successfully persisted (including confirmed low-information images)
     */
    suspend fun runPending(
        includeDevice: Boolean,
        retryFailuresOnly: Boolean = false,
        shouldContinue: () -> Boolean = { true },
        onProgress: suspend (Progress) -> Unit = {}
    ): Int = withContext(Dispatchers.IO) {
        runLock.withLock { runPendingLocked(includeDevice, retryFailuresOnly, shouldContinue, onProgress) }
    }

    private suspend fun runPendingLocked(
        includeDevice: Boolean,
        retryFailuresOnly: Boolean,
        shouldContinue: () -> Boolean,
        onProgress: suspend (Progress) -> Unit
    ): Int {
        val version = SmartTagHeuristics.CONTENT_LABEL_VERSION
        suspend fun eligibleFailures(): List<PhotoItemEntity> {
            return failures.keys.sorted().chunked(FlipYearDao.SQLITE_BIND_CHUNK).flatMap { ids ->
                dao.getPendingSmartTaggingForIds(version, ids, includeDevice)
                    .filter { it.sameIndexSource(failures.getValue(it.id)) }
            }
        }

        val retryTargets = if (retryFailuresOnly) eligibleFailures() else null
        val total = retryTargets?.size ?: dao.countPhotosPendingSmartTagging(version, includeDevice)
        if (total == 0) {
            onProgress(Progress())
            return 0
        }
        onProgress(Progress(total = total, isRunning = true))

        var processed = 0
        var lastError: String? = null
        var attempted = 0
        var afterId = 0L
        while (attempted < total) {
            currentCoroutineContext().ensureActive()
            if (!shouldContinue()) break
            val batchLimit = minOf(total - attempted, if (attempted == 0) FIRST_BATCH_SIZE else BATCH_SIZE)
            val batch = retryTargets?.subList(attempted, attempted + batchLimit)
                ?: dao.getPendingSmartTaggingAfter(version, afterId, batchLimit, includeDevice)
            if (batch.isEmpty()) break

            val labelUpdates = ArrayList<SmartTagBatchUpdate>(batch.size)
            val embeddings = ArrayList<PhotoEmbeddingEntity>(batch.size)
            val staleEmbeddingIds = ArrayList<Long>()
            var modelUnavailable = false

            for (photo in batch) {
                currentCoroutineContext().ensureActive()
                if (!shouldContinue()) break
                afterId = photo.id
                attempted++
                val result = try {
                    analyzePhoto(photo)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    Log.w(TAG, "media analysis failed", e)
                    null
                }
                if (result == null) {
                    failures[photo.id] = photo
                    lastError = "图片解码失败，保留待重试状态"
                    continue
                }
                if (!result.usedClip) {
                    failures[photo.id] = photo
                    lastError = "智能分析暂不可用，保留待重试状态"
                    modelUnavailable = true
                    break
                }
                val isUnmanagedImage = !photo.isSample && !photo.isVideo
                val isCameraQualityEligible = isUnmanagedImage &&
                    photo.supportsVisualQualityAssessment() &&
                    SmartCategory.DOCUMENT.key !in result.categoryKeys
                val qualityScore: Int?
                val visualVariant: String?
                when {
                    isCameraQualityEligible -> {
                        qualityScore = result.qualityAssessment?.qualityScore
                        visualVariant = result.qualityAssessment?.visualVariant
                    }
                    isUnmanagedImage -> {
                        qualityScore = NEUTRAL_IMAGE_QUALITY_SCORE
                        visualVariant = ImageQualityAnalyzer.VARIANT_CRISP
                    }
                    else -> {
                        qualityScore = null
                        visualVariant = null
                    }
                }
                labelUpdates.add(
                    SmartTagBatchUpdate(
                        id = photo.id,
                        labelsCsv = result.categoryKeys.joinToString(","),
                        expectedSource = photo,
                        qualityScore = qualityScore,
                        visualVariant = visualVariant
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
            if (!shouldContinue()) break
            try {
                if (labelUpdates.isNotEmpty()) {
                    val committed = dao.applySmartTagBatch(labelUpdates, embeddings, version, staleEmbeddingIds)
                    processed += committed.size
                    labelUpdates.forEach { failures.remove(it.id) }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "batch write failed", e)
                lastError = e.message ?: "标签批量写入失败"
                labelUpdates.forEach { update ->
                    update.expectedSource?.let { failures[it.id] = it }
                }
                break
            }
            onProgress(Progress(attempted, total, isRunning = true))
            // A bad decode remains pending for another run, but the cursor moves forward.
            // A global model failure stops this pass instead of repeatedly invoking inference.
            if (modelUnavailable) break
        }

        val failed = eligibleFailures().size
        onProgress(Progress(attempted, total, failed, lastError, isRunning = false))
        return processed
    }

    companion object {
        internal fun PhotoItemEntity.supportsVisualQualityAssessment(): Boolean =
            mediaSubtypeKind !in CAMERA_QUALITY_EXCLUDED_SUBTYPES

        private val CAMERA_QUALITY_EXCLUDED_SUBTYPES = setOf(
            MediaSubtype.SCREENSHOT,
            MediaSubtype.LONG_SCREENSHOT,
            MediaSubtype.SCREEN_RECORD,
            MediaSubtype.DOCUMENT
        )

        // NOTE: decoded bitmaps are never recycled here — resource drawables share a single
        // framework-cached Bitmap instance, and recycling it corrupts both later inference
        // and any UI currently rendering the same drawable. The small 512px decodes are
        // short-lived garbage the GC reclaims cheaply.
        private const val TAG = "SmartTaggingPipeline"
        private const val FIRST_BATCH_SIZE = 12
        private const val BATCH_SIZE = 24
        private const val NEUTRAL_IMAGE_QUALITY_SCORE = 85
        private const val INTER_ITEM_DELAY_MS = 24L
        private val sharedRunLock = Mutex()
    }
}
