package com.example

import com.example.ui.domain.SimilarPhotoGroupingEngine
import com.example.data.smarttag.encodeEmbeddingFp16
import com.example.ui.domain.SimilarityPhotoInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test

class SimilarPhotoGroupingEngineTest {
    private fun embedding(seed: Int, dimension: Int = 128): ByteArray = encodeEmbeddingFp16(vector(seed, dimension))

    private fun vector(seed: Int, dimension: Int = 128): FloatArray {
        val random = kotlin.random.Random(seed)
        val raw = FloatArray(dimension) { random.nextFloat() * 2f - 1f }
        val norm = kotlin.math.sqrt(raw.sumOf { (it * it).toDouble() }).toFloat()
        return FloatArray(dimension) { raw[it] / norm }
    }

    @Test
    fun nearDuplicateVectorsFormOneConnectedGroup() {
        val base = vector(1)
        val near = FloatArray(base.size) { base[it] + if (it == 0) 0.002f else 0f }
        val other = vector(2)
        val groups = runBlocking { SimilarPhotoGroupingEngine.buildGroups(
            listOf(
                SimilarityPhotoInput(1, encodeEmbeddingFp16(base), qualityScore = 70),
                SimilarityPhotoInput(2, encodeEmbeddingFp16(near), qualityScore = 95),
                SimilarityPhotoInput(3, encodeEmbeddingFp16(other))
            ),
            threshold = 0.90f
        ) }
        assertEquals(1, groups.size)
        assertEquals(listOf(2L, 1L), groups[0].photoIds)
        assertEquals(2L, groups[0].representativePhotoId)
    }

    @Test
    fun sameBurstAndPairedLiveMediaAreExcluded() {
        val burstVector = vector(3)
        val liveVector = vector(4)
        val groups = runBlocking { SimilarPhotoGroupingEngine.buildGroups(
            listOf(
                SimilarityPhotoInput(1, encodeEmbeddingFp16(burstVector), burstGroupId = "burst", pairedMediaKeys = setOf("img_1")),
                SimilarityPhotoInput(2, encodeEmbeddingFp16(burstVector), burstGroupId = "burst", pairedMediaKeys = setOf("img_2")),
                SimilarityPhotoInput(3, encodeEmbeddingFp16(liveVector), pairedMediaKeys = setOf("live_video_1")),
                SimilarityPhotoInput(4, encodeEmbeddingFp16(liveVector), pairedMediaKeys = setOf("live_video_1"))
            ),
            threshold = 0.90f
        ) }
        assertTrue(groups.isEmpty())
    }
    @Test
    fun transitiveMatchesDoNotDuplicateBurstMembers() {
        val shared = encodeEmbeddingFp16(vector(5))
        val groups = runBlocking { SimilarPhotoGroupingEngine.buildGroups(
            listOf(
                SimilarityPhotoInput(1, shared, burstGroupId = "burst-a", qualityScore = 70),
                SimilarityPhotoInput(2, shared, burstGroupId = "burst-a", qualityScore = 95),
                SimilarityPhotoInput(3, shared, qualityScore = 80)
            ),
            threshold = 0.90f
        ) }
        assertEquals(1, groups.size)
        assertEquals(2, groups[0].photoIds.size)
        assertEquals(1, listOf(1L, 2L).count { it in groups[0].photoIds })
    }

    @Test
    fun syntheticSimilarityBenchmark() {
        if (System.getenv("RUN_SIMILARITY_BENCHMARK") != "true") return
        for (size in listOf(1_000, 10_000, 50_000)) {
            val inputs = (1..size).map { SimilarityPhotoInput(it.toLong(), embedding(it, 1024)) }
            repeat(1) { runBlocking { SimilarPhotoGroupingEngine.buildGroups(inputs) } }
            val samples = ArrayList<Long>(5)
            repeat(5) {
                val started = System.currentTimeMillis()
                runBlocking { SimilarPhotoGroupingEngine.buildGroups(inputs) }
                samples += System.currentTimeMillis() - started
            }
            val sorted = samples.sorted()
            println("SIMILARITY_BENCHMARK size=$size p50=${sorted[sorted.size / 2]}ms p95=${sorted[(sorted.size * 0.95f).toInt().coerceAtMost(sorted.lastIndex)]}ms")
        }
    }

}
