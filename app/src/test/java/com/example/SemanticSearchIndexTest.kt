package com.example

import com.example.data.PhotoEmbeddingEntity
import com.example.data.smarttag.ClipEmbedder
import com.example.data.smarttag.decodeEmbeddingFp16Into
import com.example.data.smarttag.encodeEmbeddingFp16
import com.example.ui.CachedEmbeddingRow
import com.example.ui.SemanticSearchIndex
import com.example.ui.SemanticSearchStatus
import com.example.ui.scoreSemanticCandidates
import com.example.ui.selectSemanticMatchesByLift
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class SemanticSearchIndexTest {
    private val dimension = ClipEmbedder.EMBEDDING_DIM
    private val queryVector = FloatArray(dimension).apply { this[0] = 1f }

    private fun embedding(id: Long, cosine: Float): PhotoEmbeddingEntity =
        PhotoEmbeddingEntity(
            id,
            encodeEmbeddingFp16(FloatArray(dimension).apply {
                this[0] = cosine
                this[1] = sqrt(1f - cosine * cosine)
            }),
            1L
        )

    @Test
    fun coldAndWarmPagedQueriesMatchLegacyRankingAcrossCacheBoundary() = runBlocking {
        val rows = (1L..2_300L).map { id ->
            embedding(id, when (id) {
                1L, 513L, 1_028L, 2_300L -> 0.485f
                in 2L..260L -> 0.464f
                else -> 0.431f
            })
        }
        val limit = 548L * (dimension * 2 + 64)
        val pageStarts = mutableListOf<Long>()
        val index = SemanticSearchIndex(
            countEligible = { rows.size },
            countPending = { _, _ -> 0 },
            loadPage = { _, after, limit, _ ->
                pageStarts.add(after)
                rows.drop(after.toInt()).take(limit)
            },
            loadNeutralBaseline = { null },
            maxCacheBytes = limit
        )
        val legacy = selectSemanticMatchesByLift(
            scoreSemanticCandidates(
                rows.map { CachedEmbeddingRow(it.photoId, it.embeddingFp16, 0.43f) },
                queryVector,
                dimension * 2
            )
        ).entries.toList()
        val cold = index.query(index.scope.value, 6, queryVector)
        assertEquals(2_300, cold.indexedCount)
        assertEquals(200, cold.matches.size)
        assertEquals(listOf(1L, 513L, 1_028L, 2_300L), cold.matches.keys.take(4))
        assertEquals(legacy, cold.matches.entries.toList())
        assertEquals(limit, index.retainedBytes)

        pageStarts.clear()
        val warm = index.query(index.scope.value, 6, queryVector)
        assertEquals(cold, warm)
        assertEquals(548L, pageStarts.first())
        assertEquals(limit, index.retainedBytes)
    }

    @Test
    fun singleDecodeUsesTheLegacyNeutralBaselineAndNormalization() = runBlocking {
        val row = PhotoEmbeddingEntity(
            1L,
            encodeEmbeddingFp16(FloatArray(dimension).apply {
                this[0] = 1.207f
                this[1] = 0.782f
            }),
            1L
        )
        val neutral = FloatArray(dimension).apply {
            this[0] = 0.2f
            this[1] = -0.05f
        }
        val decoded = FloatArray(dimension)
        decodeEmbeddingFp16Into(row.embeddingFp16, decoded)
        val norm = sqrt(decoded.fold(0f) { sum, component -> sum + component * component })
        val baseline = decoded.indices.fold(0f) { dot, i -> dot + decoded[i] * neutral[i] } / norm
        val expected = selectSemanticMatchesByLift(
            scoreSemanticCandidates(
                listOf(CachedEmbeddingRow(row.photoId, row.embeddingFp16, baseline)),
                queryVector,
                dimension * 2
            )
        )
        val index = SemanticSearchIndex(
            countEligible = { 1 },
            countPending = { _, _ -> 0 },
            loadPage = { _, after, _, _ -> listOf(row).filter { after < it.photoId } },
            loadNeutralBaseline = { neutral }
        )
        assertTrue(expected.isNotEmpty())
        assertEquals(expected, index.query(index.scope.value, 6, queryVector).matches)
        assertEquals(expected, index.query(index.scope.value, 6, queryVector).matches)
    }

    @Test
    fun textFailureReportsActualCoverageAndRetryEncodesOnlyTheCurrentQuery() = runBlocking {
        val rows = listOf(
            embedding(1L, 0.52f),
            PhotoEmbeddingEntity(2L, ByteArray(dimension * 2), 1L),
            PhotoEmbeddingEntity(3L, byteArrayOf(0, 0), 1L),
            PhotoEmbeddingEntity(4L, encodeEmbeddingFp16(FloatArray(dimension) { Float.NaN }), 1L)
        )
        val index = SemanticSearchIndex(
            countEligible = { 5 },
            countPending = { _, _ -> 1 },
            loadPage = { _, after, _, _ -> rows.filter { it.photoId > after } },
            loadNeutralBaseline = { null }
        )
        val calls = mutableListOf<String>()
        val encode: suspend (String) -> FloatArray? = { word ->
            calls.add(word)
            queryVector.takeIf { calls.size == 2 }
        }
        val failed = index.search(index.scope.value, 6, "  mountain ", encode)
        assertTrue(failed.textModelUnavailable)
        assertTrue(failed.matches.isEmpty())
        assertEquals(1, failed.indexedCount)
        assertEquals(5, failed.totalCount)
        assertEquals(1, failed.pendingCount)

        val retried = index.search(index.scope.value, 6, "  mountain ", encode)
        assertFalse(retried.textModelUnavailable)
        assertEquals(SemanticSearchStatus.READY, retried.status)
        assertEquals(listOf(1L), retried.matches.keys.toList())
        assertEquals(listOf("mountain", "mountain"), calls)
    }

    @Test
    fun accessRefreshDropsCacheAndRejectsLatePageFromPreviousScope() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val row = embedding(1L, 0.57f)
        var blockLoad = false
        val index = SemanticSearchIndex(
            countEligible = { if (it) 1 else 0 },
            countPending = { _, _ -> 0 },
            loadPage = { _, after, _, includeDevice ->
                if (blockLoad && includeDevice && after == 0L) {
                    withContext(NonCancellable) {
                        entered.complete(Unit)
                        release.await()
                    }
                }
                listOf(row).filter { includeDevice && after < it.photoId }
            },
            loadNeutralBaseline = { null }
        )
        index.setAccess(includeDevice = true, refreshingAccess = false)
        index.query(index.scope.value, 6, queryVector)
        assertTrue(index.retainedBytes > 0L)

        blockLoad = true
        val previous = index.scope.value
        val obsolete = async { index.query(previous, 7, queryVector) }
        entered.await()
        index.setAccess(includeDevice = false, refreshingAccess = true)
        assertEquals(0L, index.retainedBytes)
        val current = index.query(index.scope.value, 7, queryVector)
        release.complete(Unit)
        obsolete.join()
        assertTrue(obsolete.isCancelled)
        assertEquals(0, current.totalCount)
        assertEquals(SemanticSearchStatus.CHECKING_ACCESS, current.status)
        assertEquals(0L, index.retainedBytes)
    }

    @Test
    fun replacementQueryCancelsAnInFlightLoadWithoutPublishingOrCachingIt() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val row = embedding(1L, 0.57f)
        var oldPublished = false
        var firstLoad = true
        val index = SemanticSearchIndex(
            countEligible = { 1 },
            countPending = { _, _ -> 0 },
            loadPage = { _, after, _, _ ->
                if (firstLoad) {
                    firstLoad = false
                    entered.complete(Unit)
                    release.await()
                }
                listOf(row).filter { after < it.photoId }
            },
            loadNeutralBaseline = { null }
        )
        val old = launch {
            index.query(index.scope.value, 6, queryVector)
            oldPublished = true
        }
        entered.await()
        old.cancelAndJoin()
        assertFalse(oldPublished)
        assertEquals(0L, index.retainedBytes)
        assertEquals(listOf(1L), index.query(index.scope.value, 6, queryVector).matches.keys.toList())
        assertTrue(index.retainedBytes > 0L)
        index.invalidate()
        assertEquals(0L, index.retainedBytes)
    }

    @Test
    fun newerRoomRowsAreNotOverwrittenByCacheFromAnInFlightQuery() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var rows = listOf(embedding(1L, 0.57f))
        val index = SemanticSearchIndex(
            countEligible = { rows.size },
            countPending = { _, _ -> 0 },
            loadPage = { _, after, _, _ ->
                val page = rows.filter { after < it.photoId }
                if (after == 0L && !entered.isCompleted) {
                    entered.complete(Unit)
                    release.await()
                }
                page
            },
            loadNeutralBaseline = { null }
        )
        val scope = index.scope.value
        val first = async { index.query(scope, 6, queryVector) }
        entered.await()
        rows = emptyList()
        index.onRowsChanged()
        release.complete(Unit)
        assertEquals(1, first.await().indexedCount)
        assertEquals(0L, index.retainedBytes)
        assertEquals(1L, index.rowsRevision.value)
        assertEquals(SemanticSearchStatus.NO_INDEX, index.query(scope, 6, queryVector).status)
    }
}
