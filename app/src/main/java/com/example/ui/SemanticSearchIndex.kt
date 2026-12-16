package com.example.ui

import com.example.data.PhotoEmbeddingEntity
import com.example.data.smarttag.ClipEmbedder
import com.example.data.smarttag.decodeEmbeddingFp16Into
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

data class SemanticIndexScope(
    val revision: Long = 0,
    val includeDevice: Boolean = false,
    val refreshingAccess: Boolean = false,
    val partialDeviceIds: Set<Long>? = null
)

/**
 * Reuses a bounded prefix of the library. Uncached rows are fetched and scored a page at a
 * time, in the same id order as cached rows. Scores alone are retained for the global median
 * and match ranking. Query cancellation and invalidation are checked before caching or returning.
 */
internal class SemanticSearchIndex(
    private val countEligible: suspend (Boolean) -> Int,
    private val countPending: suspend (Int, Boolean) -> Int,
    private val loadPage: suspend (version: Int, afterId: Long, limit: Int, includeDevice: Boolean) -> List<PhotoEmbeddingEntity>,
    private val loadNeutralBaseline: suspend () -> FloatArray?,
    private val maxCacheBytes: Long = 8L * 1024 * 1024
) {
    private data class Cache(
        val version: Int,
        val rows: List<CachedEmbeddingRow>,
        val afterId: Long,
        val complete: Boolean,
        val bytes: Long
    )

    private data class EncodedQuery(val version: Int, val keyword: String, val vector: FloatArray)

    private val lock = Any()
    private val mutableScope = MutableStateFlow(SemanticIndexScope())
    val scope = mutableScope.asStateFlow()
    private val mutableRowsRevision = MutableStateFlow(0L)
    val rowsRevision = mutableRowsRevision.asStateFlow()
    private var cache: Cache? = null
    private var lastQuery: EncodedQuery? = null
    internal val retainedBytes: Long get() = synchronized(lock) { cache?.bytes ?: 0L }

    fun invalidate() = updateScope { it }

    fun onRowsChanged() {
        synchronized(lock) {
            cache = null
            mutableRowsRevision.value++
        }
    }

    fun setAccess(includeDevice: Boolean, refreshingAccess: Boolean, partialDeviceIds: Set<Long>? = null) =
        updateScope { it.copy(includeDevice = includeDevice, refreshingAccess = refreshingAccess, partialDeviceIds = partialDeviceIds) }

    private fun updateScope(update: (SemanticIndexScope) -> SemanticIndexScope) {
        synchronized(lock) {
            cache = null
            lastQuery = null
            val previous = scope.value
            mutableScope.value = update(previous).copy(revision = previous.revision + 1)
        }
    }

    fun checkCurrent(request: SemanticIndexScope) {
        if (scope.value != request) throw CancellationException("Semantic index scope changed")
    }

    suspend fun search(
        request: SemanticIndexScope,
        version: Int,
        keyword: String,
        encodeText: suspend (String) -> FloatArray?
    ): SemanticSearchResult {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return SemanticSearchResult()
        val cached = synchronized(lock) {
            checkCurrent(request)
            val matching = lastQuery?.takeIf { it.version == version && it.keyword == trimmed }
            lastQuery = matching
            matching?.vector
        }
        val vector = cached ?: encodeText(trimmed)?.takeIf {
            it.size == ClipEmbedder.EMBEDDING_DIM && it.all(Float::isFinite) && it.any { component -> component != 0f }
        }?.also {
            val context = currentCoroutineContext()
            synchronized(lock) {
                context.ensureActive()
                checkCurrent(request)
                lastQuery = EncodedQuery(version, trimmed, it)
            }
        }
        val result = query(request, version, vector)
        checkCurrent(request)
        return result.copy(textModelUnavailable = vector == null)
    }

    suspend fun query(
        request: SemanticIndexScope,
        version: Int,
        query: FloatArray?
    ): SemanticSearchResult = withContext(Dispatchers.Default) {
        checkCurrent(request)
        val (revision, previous) = synchronized(lock) {
            checkCurrent(request)
            if (cache?.version != version) cache = null
            rowsRevision.value to cache
        }
        val total = countEligible(request.includeDevice)
        val pending = countPending(version, request.includeDevice)
        val retained = previous?.rows?.toMutableList() ?: ArrayList()
        var retainedBytes = previous?.bytes ?: 0L
        var retainedCursor = previous?.afterId ?: 0L
        var afterId = retainedCursor
        var prefixOpen = true
        var indexed = retained.size
        val candidates = ArrayList<ScoredSemanticCandidate>()
        suspend fun score(rows: List<CachedEmbeddingRow>) {
            if (query != null) candidates.addAll(scoreSemanticCandidates(rows, query, EMBEDDING_BYTES))
        }
        // Use the same fixed-size scoring batches for cached and uncached vectors.
        retained.chunked(PAGE_SIZE).forEach {
            currentCoroutineContext().ensureActive()
            checkCurrent(request)
            score(it)
        }

        if (previous?.complete != true) {
            val baseline = loadNeutralBaseline()?.takeIf {
                it.size == ClipEmbedder.EMBEDDING_DIM && it.all(Float::isFinite)
            }
            val scratch = FloatArray(ClipEmbedder.EMBEDDING_DIM)
            val context = currentCoroutineContext()
            while (true) {
                context.ensureActive()
                checkCurrent(request)
                val page = loadPage(version, afterId, PAGE_SIZE, request.includeDevice)
                if (page.isEmpty()) break
                for (row in page) {
                    context.ensureActive()
                    checkCurrent(request)
                    afterId = row.photoId
                    val imageBaseline = scoreUncachedRow(row, scratch, baseline, query, candidates)
                    if (imageBaseline != null) {
                        indexed++
                        val bytes = retainedBytes + EMBEDDING_BYTES + CACHE_ROW_OVERHEAD_BYTES
                        if (prefixOpen && bytes <= maxCacheBytes) {
                            retained.add(CachedEmbeddingRow(row.photoId, row.embeddingFp16, imageBaseline))
                            retainedBytes = bytes
                        } else {
                            prefixOpen = false
                        }
                    }
                    if (prefixOpen) retainedCursor = afterId
                }
            }
        }
        currentCoroutineContext().ensureActive()
        val matches = selectSemanticMatchesByLift(candidates)
        currentCoroutineContext().ensureActive()
        synchronized(lock) {
            checkCurrent(request)
            if (rowsRevision.value == revision) {
                cache = Cache(version, retained, retainedCursor, previous?.complete == true || prefixOpen, retainedBytes)
            }
        }
        SemanticSearchResult(
            status = when {
                request.refreshingAccess -> SemanticSearchStatus.CHECKING_ACCESS
                indexed == 0 -> SemanticSearchStatus.NO_INDEX
                matches.isEmpty() -> SemanticSearchStatus.EMPTY_NO_MATCH
                else -> SemanticSearchStatus.READY
            },
            matches = matches,
            indexedCount = indexed,
            totalCount = total,
            pendingCount = pending
        )
    }

    // Validate, compute the neutral baseline and score with the same decoded FP16 row.
    // The dot products keep the same accumulation order as the cached scorer.
    private fun scoreUncachedRow(
        row: PhotoEmbeddingEntity,
        scratch: FloatArray,
        neutral: FloatArray?,
        query: FloatArray?,
        candidates: MutableList<ScoredSemanticCandidate>
    ): Float? {
        if (row.embeddingFp16.size != EMBEDDING_BYTES) return null
        decodeEmbeddingFp16Into(row.embeddingFp16, scratch)
        var neutralDot = 0f
        var queryDot = 0f
        var normSq = 0f
        for (i in scratch.indices) {
            val component = scratch[i]
            normSq += component * component
            if (neutral != null) neutralDot += component * neutral[i]
            if (query != null) queryDot += query[i] * component
        }
        if (!normSq.isFinite() || normSq <= 0f) return null
        val norm = if (normSq in 0.99f..1.01f) 1f else sqrt(normSq)
        val baseline = if (neutral == null) 0.43f else neutralDot / norm
        if (query != null) {
            val cosine = queryDot / norm
            candidates.add(ScoredSemanticCandidate(row.photoId, cosine - baseline, cosine))
        }
        return baseline
    }

    private companion object {
        const val PAGE_SIZE = 512
        const val EMBEDDING_BYTES = ClipEmbedder.EMBEDDING_DIM * 2
        // Covers the row, byte-array header and reference in the retained list.
        const val CACHE_ROW_OVERHEAD_BYTES = 64L
    }
}
