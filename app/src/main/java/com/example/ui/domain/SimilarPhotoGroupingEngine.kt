package com.example.ui.domain

import kotlin.math.sqrt
import kotlin.random.Random

internal data class SimilarityPhotoInput(
    val photoId: Long,
    val embedding: FloatArray,
    val burstGroupId: String? = null,
    val pairedMediaKeys: Set<String> = emptySet()
)

internal data class SimilarityEdge(val firstPhotoId: Long, val secondPhotoId: Long, val score: Float)

internal data class SimilarityGroup(val photoIds: List<Long>, val edges: List<SimilarityEdge>) {
    val representativePhotoId: Long get() = photoIds.first()
}

/**
 * Deterministic approximate candidate generation plus exact cosine re-ranking.
 * Random-projection LSH avoids O(N²) scans on large libraries; only bucket collisions are
 * decoded/compared exactly. The projection is seeded, so repeated scans are stable.
 */
internal object SimilarPhotoGroupingEngine {
    const val ALGORITHM_VERSION = 1
    const val DEFAULT_SIMILARITY_THRESHOLD = 0.94f

    private const val SIGNATURE_BITS = 64
    private const val BAND_BITS = 8
    private const val BAND_COUNT = SIGNATURE_BITS / BAND_BITS
    private const val MAX_BUCKET_SIZE = 96

    fun buildGroups(
        inputs: List<SimilarityPhotoInput>,
        threshold: Float = DEFAULT_SIMILARITY_THRESHOLD
    ): List<SimilarityGroup> {
        val usable = inputs.filter { it.embedding.isNotEmpty() }
        if (usable.size < 2) return emptyList()
        val dimension = usable.first().embedding.size
        val rows = usable.filter { it.embedding.size == dimension }
        if (rows.size < 2) return emptyList()

        val projections = deterministicProjections(dimension)
        val signatures = rows.associate { row ->
            row.photoId to projectionSignature(row.embedding, projections)
        }
        val candidates = LinkedHashSet<Pair<Long, Long>>()
        repeat(BAND_COUNT) { band ->
            val buckets = rows.groupBy { bandSignature(signatures.getValue(it.photoId), band) }
            for (bucket in buckets.values) {
                if (bucket.size < 2 || bucket.size > MAX_BUCKET_SIZE) continue
                for (i in bucket.indices) {
                    for (j in i + 1 until bucket.size) {
                        val a = bucket[i]
                        val b = bucket[j]
                        if (isStructurallySameMedia(a, b)) continue
                        candidates += if (a.photoId < b.photoId) a.photoId to b.photoId else b.photoId to a.photoId
                    }
                }
            }
        }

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
        fun union(a: Long, b: Long) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[rb] = ra
        }

        val edges = ArrayList<SimilarityEdge>()
        for ((firstId, secondId) in candidates) {
            val first = byId[firstId] ?: continue
            val second = byId[secondId] ?: continue
            val score = cosine(first.embedding, second.embedding)
            if (score >= threshold) {
                union(firstId, secondId)
                edges += SimilarityEdge(firstId, secondId, score)
            }
        }
        if (edges.isEmpty()) return emptyList()

        val groupedIds = rows.map { it.photoId }
            .filter { id -> edges.any { it.firstPhotoId == id || it.secondPhotoId == id } }
            .groupBy { find(it) }
            .values
            .filter { it.size >= 2 }
        return groupedIds.map { ids ->
            val sortedIds = ids.sorted()
            val idSet = sortedIds.toSet()
            SimilarityGroup(
                photoIds = sortedIds,
                edges = edges.filter { it.firstPhotoId in idSet && it.secondPhotoId in idSet }
                    .sortedByDescending { it.score }
            )
        }.sortedByDescending { it.photoIds.size }
    }

    private fun isStructurallySameMedia(a: SimilarityPhotoInput, b: SimilarityPhotoInput): Boolean {
        if (!a.burstGroupId.isNullOrBlank() && a.burstGroupId == b.burstGroupId) return true
        return a.pairedMediaKeys.intersect(b.pairedMediaKeys).isNotEmpty()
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
