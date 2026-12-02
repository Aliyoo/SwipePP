package com.example.ui.domain

import com.example.data.SimilarityEdgeEntity
import com.example.data.smarttag.decodeEmbeddingFp16Into
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.ceil
import kotlin.math.sqrt
import kotlin.random.Random

internal data class SimilarityPhotoInput(
    val photoId: Long,
    val embeddingFp16: ByteArray,
    val burstGroupId: String? = null,
    val pairedMediaKeys: Set<String> = emptySet(),
    val qualityScore: Int = 85,
    val isBestInStack: Boolean = false,
    val isFavorite: Boolean = false
)

internal data class SimilarityEdge(val firstPhotoId: Long, val secondPhotoId: Long, val score: Float)

internal data class SimilarityGroup(val photoIds: List<Long>, val edges: List<SimilarityEdge>) {
    val representativePhotoId: Long get() = photoIds.first()
}


internal fun isDirectSimilarityEdge(photoId: Long, baselinePhotoId: Long, edges: List<SimilarityEdgeEntity>): Boolean =
    edges.any { edge ->
        (edge.firstPhotoId == photoId && edge.secondPhotoId == baselinePhotoId) ||
            (edge.firstPhotoId == baselinePhotoId && edge.secondPhotoId == photoId)
    }

internal fun defaultSimilarityCleanupTargets(
    photoIds: Collection<Long>,
    baselinePhotoId: Long,
    edges: List<SimilarityEdgeEntity>,
    protectedPhotoIds: Set<Long>
): Set<Long> = photoIds.filterTo(HashSet()) { photoId ->
    photoId != baselinePhotoId && photoId !in protectedPhotoIds &&
        isDirectSimilarityEdge(photoId, baselinePhotoId, edges)
}

internal enum class SimilarityPhase { SIGNATURES, CANDIDATES, SCORING, GROUPING }

/**
 * Deterministic approximate candidate generation plus exact cosine re-ranking.
 * Random-projection LSH avoids O(N²) scans on large libraries; fp16 rows are decoded only
 * while generating signatures or re-ranking collisions, so the scan does not materialize a
 * second full-resolution embedding index in memory.
 */
internal object SimilarPhotoGroupingEngine {
    const val ALGORITHM_VERSION = 1
    const val DEFAULT_SIMILARITY_THRESHOLD = 0.94f

    private const val SIGNATURE_BITS = 64
    private const val BAND_BITS = 8
    private const val BAND_COUNT = SIGNATURE_BITS / BAND_BITS
    private const val MAX_SIGNATURE_HAMMING_DISTANCE = 12
    private const val NEIGHBOR_WINDOW_PER_BUCKET = 12

    suspend fun buildGroups(
        inputs: List<SimilarityPhotoInput>,
        threshold: Float = DEFAULT_SIMILARITY_THRESHOLD,
        onProgress: (SimilarityPhase, Int, Int) -> Unit = { _, _, _ -> }
    ): List<SimilarityGroup> = coroutineScope {
        val usable = inputs.filter { it.embeddingFp16.size >= 2 && it.embeddingFp16.size % 2 == 0 }
        if (usable.size < 2) return@coroutineScope emptyList()
        val dimension = usable.first().embeddingFp16.size / 2
        val rows = usable.filter { it.embeddingFp16.size / 2 == dimension }
        if (rows.size < 2) return@coroutineScope emptyList()

        val projections = deterministicProjections(dimension)
        val signatureProgress = PhaseProgress(SimilarityPhase.SIGNATURES, rows.size, onProgress)
        val workerCount = Runtime.getRuntime().availableProcessors().coerceAtMost(4).coerceAtLeast(1)
        val rowChunkSize = ceil(rows.size / workerCount.toFloat()).toInt().coerceAtLeast(1)
        val signatures = rows.chunked(rowChunkSize).map { chunk ->
            async(Dispatchers.Default) {
                val context = currentCoroutineContext()
                val vector = FloatArray(dimension)
                chunk.mapIndexed { index, row ->
                    context.ensureActive()
                    decodeEmbeddingFp16Into(row.embeddingFp16, vector)
                    val signature = projectionSignature(vector, projections)
                    signatureProgress.advanceBatch(index + 1, chunk.size)
                    row.photoId to signature
                }
            }
        }.awaitAll().flatten().toMap()
        val candidateProgress = PhaseProgress(SimilarityPhase.CANDIDATES, BAND_COUNT + 1, onProgress)
        val candidateParts = (0 until BAND_COUNT).map { band ->
            async(Dispatchers.Default) {
                val context = currentCoroutineContext()
                val localCandidates = LinkedHashSet<Pair<Long, Long>>()
                val buckets = rows.groupBy {
                    context.ensureActive()
                    bandSignature(signatures.getValue(it.photoId), band)
                }
                for (bucket in buckets.values) {
                    if (bucket.size < 2) continue
                    val orderedBucket = bucket.sortedBy { signatures.getValue(it.photoId) }
                    for (i in orderedBucket.indices) {
                        context.ensureActive()
                        val end = minOf(orderedBucket.size, i + 1 + NEIGHBOR_WINDOW_PER_BUCKET)
                        for (j in i + 1 until end) {
                            val a = orderedBucket[i]
                            val b = orderedBucket[j]
                            if (isStructurallySameMedia(a, b)) continue
                            val signatureDistance = java.lang.Long.bitCount(
                                signatures.getValue(a.photoId) xor signatures.getValue(b.photoId)
                            )
                            if (signatureDistance > MAX_SIGNATURE_HAMMING_DISTANCE) continue
                            localCandidates += if (a.photoId < b.photoId) a.photoId to b.photoId else b.photoId to a.photoId
                        }
                    }
                }
                candidateProgress.advance()
                localCandidates
            }
        }.awaitAll()
        val candidates = LinkedHashSet<Pair<Long, Long>>()
        for (part in candidateParts) {
            for (candidate in part) {
                ensureActive()
                candidates.add(candidate)
            }
            part.clear()
        }
        candidateProgress.advance()

        val byId = rows.associateBy { it.photoId }
        val parent = rows.map { it.photoId }.associateWith { it }.toMutableMap()
        fun find(id: Long): Long {
            var cur = id
            while (parent.getValue(cur) != cur) cur = parent.getValue(cur)
            var root = id
            while (parent.getValue(root) != cur) {
                val next = parent.getValue(root)
                parent[root] = cur
                root = next
            }
            return cur
        }
        val componentBurstIds = rows.associate { row ->
            row.photoId to mutableSetOf<String>().apply {
                row.burstGroupId?.takeIf { it.isNotBlank() }?.let(::add)
            }
        }.toMutableMap()
        val componentPairedKeys = rows.associate { row ->
            row.photoId to row.pairedMediaKeys.toMutableSet()
        }.toMutableMap()
        fun canMerge(firstRoot: Long, secondRoot: Long): Boolean {
            val burstsOverlap = overlaps(componentBurstIds.getValue(firstRoot), componentBurstIds.getValue(secondRoot))
            val pairedOverlap = overlaps(componentPairedKeys.getValue(firstRoot), componentPairedKeys.getValue(secondRoot))
            return !burstsOverlap && !pairedOverlap
        }
        fun union(a: Long, b: Long): Boolean {
            val ra = find(a)
            val rb = find(b)
            if (ra == rb) return true
            if (!canMerge(ra, rb)) return false
            parent[rb] = ra
            componentBurstIds.getValue(ra).addAll(componentBurstIds.remove(rb).orEmpty())
            componentPairedKeys.getValue(ra).addAll(componentPairedKeys.remove(rb).orEmpty())
            return true
        }

        val candidateList = candidates.toList()
        candidates.clear()
        val scoringProgress = PhaseProgress(SimilarityPhase.SCORING, candidateList.size, onProgress)
        val candidateChunkSize = ceil(candidateList.size / workerCount.toFloat()).toInt().coerceAtLeast(1)
        val scoredCandidates = candidateList.chunked(candidateChunkSize).map { chunk ->
            async(Dispatchers.Default) {
                val context = currentCoroutineContext()
                val firstVector = FloatArray(dimension)
                val secondVector = FloatArray(dimension)
                chunk.mapIndexedNotNull { index, (firstId, secondId) ->
                    context.ensureActive()
                    val first = byId.getValue(firstId)
                    val second = byId.getValue(secondId)
                    decodeEmbeddingFp16Into(first.embeddingFp16, firstVector)
                    decodeEmbeddingFp16Into(second.embeddingFp16, secondVector)
                    val score = cosine(firstVector, secondVector)
                    scoringProgress.advanceBatch(index + 1, chunk.size)
                    if (score >= threshold) SimilarityEdge(firstId, secondId, score) else null
                }
            }
        }.awaitAll().flatten().toMutableList()
        if (scoredCandidates.isEmpty()) return@coroutineScope emptyList()
        val groupingProgress = PhaseProgress(SimilarityPhase.GROUPING, scoredCandidates.size * 3, onProgress)
        var comparisons = 0
        scoredCandidates.sortWith { a, b ->
            if (++comparisons % 1024 == 0) ensureActive()
            b.score.compareTo(a.score)
        }
        val edges = ArrayList<SimilarityEdge>()
        for (edge in scoredCandidates) {
            ensureActive()
            if (union(edge.firstPhotoId, edge.secondPhotoId)) edges += edge
            groupingProgress.advance()
        }
        val edgesByRoot = LinkedHashMap<Long, MutableList<SimilarityEdge>>()
        for (edge in edges) {
            ensureActive()
            edgesByRoot.getOrPut(find(edge.firstPhotoId)) { ArrayList() }.add(edge)
            groupingProgress.advance()
        }
        val groups = edgesByRoot.values.map { groupEdges ->
            val ids = HashSet<Long>()
            for (edge in groupEdges) {
                ensureActive()
                ids.add(edge.firstPhotoId)
                ids.add(edge.secondPhotoId)
                groupingProgress.advance()
            }
            val sortedIds = ids.sortedWith { leftId, rightId ->
                ensureActive()
                compareRepresentativePriority(byId.getValue(leftId), byId.getValue(rightId))
            }
            SimilarityGroup(photoIds = sortedIds, edges = groupEdges)
        }.sortedWith(compareByDescending<SimilarityGroup> { it.photoIds.size }.thenBy { it.photoIds.first() })
        ensureActive()
        groupingProgress.finish()
        groups
    }

    private class PhaseProgress(
        private val phase: SimilarityPhase,
        private val total: Int,
        private val report: (SimilarityPhase, Int, Int) -> Unit
    ) {
        private var done = 0
        private val reportEvery = (total / 100).coerceAtLeast(1)

        init { report(phase, 0, total) }

        @Synchronized
        fun advance(amount: Int = 1) {
            val previous = done
            done += amount
            if (done / reportEvery > previous / reportEvery || done == total) report(phase, done, total)
        }

        fun advanceBatch(processed: Int, chunkSize: Int) {
            val remainder = processed % 32
            if (remainder == 0) advance(32)
            else if (processed == chunkSize) advance(remainder)
        }

        fun finish() {
            if (done < total) report(phase, total, total)
        }
    }

    private fun overlaps(first: Set<String>, second: Set<String>): Boolean =
        if (first.size < second.size) first.any(second::contains) else second.any(first::contains)

    private fun compareRepresentativePriority(a: SimilarityPhotoInput, b: SimilarityPhotoInput): Int {
        if (a.isFavorite != b.isFavorite) return if (a.isFavorite) -1 else 1
        if (a.isBestInStack != b.isBestInStack) return if (a.isBestInStack) -1 else 1
        if (a.qualityScore != b.qualityScore) return b.qualityScore.compareTo(a.qualityScore)
        return a.photoId.compareTo(b.photoId)
    }

    private fun isStructurallySameMedia(a: SimilarityPhotoInput, b: SimilarityPhotoInput): Boolean {
        if (!a.burstGroupId.isNullOrBlank() && a.burstGroupId == b.burstGroupId) return true
        return overlaps(a.pairedMediaKeys, b.pairedMediaKeys)
    }

    private fun deterministicProjections(dimension: Int): Array<FloatArray> {
        val random = Random(20261201)
        return Array(SIGNATURE_BITS) {
            FloatArray(dimension) { random.nextFloat() * 2f - 1f }
        }
    }

    private fun projectionSignature(embedding: FloatArray, projections: Array<FloatArray>): Long {
        var signature = 0L
        for (bit in 0 until SIGNATURE_BITS) {
            val projection = projections[bit]
            var dot = 0f
            for (i in embedding.indices) dot += embedding[i] * projection[i]
            if (dot >= 0f) signature = signature or (1L shl bit)
        }
        return signature
    }

    private fun bandSignature(signature: Long, band: Int): Long =
        (signature ushr (band * BAND_BITS)) and ((1L shl BAND_BITS) - 1L)

    private fun cosine(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        var aNorm = 0f
        var bNorm = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
            aNorm += a[i] * a[i]
            bNorm += b[i] * b[i]
        }
        val denom = sqrt(aNorm) * sqrt(bNorm)
        return if (denom > 0f) dot / denom else 0f
    }
}
