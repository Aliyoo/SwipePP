package com.example

import com.example.data.SimilarityEdgeEntity
import com.example.ui.domain.SimilarPhotoGroupingEngine
import com.example.ui.domain.defaultSimilarityCleanupTargets
import com.example.ui.domain.isDirectSimilarityEdge
import com.example.data.smarttag.encodeEmbeddingFp16
import com.example.ui.domain.SimilarityPhotoInput
import com.example.ui.domain.SimilarityPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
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
    fun groupEdgeIndexPreservesRepresentativeAndEdgeOrderingAcrossOneThousandVectors() = runBlocking {
        val runs = (0 until 200).map { group ->
            val repeated = embedding(group)
            (1..5).map { offset ->
                SimilarityPhotoInput(
                    photoId = (group * 5 + offset).toLong(),
                    embeddingFp16 = repeated,
                    isFavorite = offset == 5
                )
            }
        }
        val reports = mutableListOf<Triple<SimilarityPhase, Int, Int>>()
        val groups = SimilarPhotoGroupingEngine.buildGroups(runs.flatten()) { phase, done, total ->
            reports.add(Triple(phase, done, total))
        }
        assertEquals(200, groups.size)
        for ((inputs, group) in runs.zip(groups)) {
            val ids = inputs.map { it.photoId }
            assertEquals(listOf(ids.last()) + ids.dropLast(1), group.photoIds)
            val expectedEdges = ids.flatMapIndexed { index, id -> ids.drop(index + 1).map { id to it } }
            assertEquals(expectedEdges, group.edges.map { it.firstPhotoId to it.secondPhotoId })
        }

        assertEquals(SimilarityPhase.entries, reports.map { it.first }.distinct())
        for (phaseReports in reports.groupBy { it.first }.values) {
            assertEquals(0, phaseReports.first().second)
            assertEquals(phaseReports.last().third, phaseReports.last().second)
            assertTrue(phaseReports.zipWithNext().all { (a, b) -> a.second <= b.second && a.third == b.third })
        }
    }


    @Test
    fun directAndIndirectRelationsDetermineDefaultCleanupTargets() {
        val edges = listOf(
            SimilarityEdgeEntity("g", 1L, 2L, 0.97f),
            SimilarityEdgeEntity("g", 2L, 3L, 0.96f)
        )
        assertTrue(isDirectSimilarityEdge(1L, 2L, edges))
        assertTrue(isDirectSimilarityEdge(3L, 2L, edges))
        assertFalse(isDirectSimilarityEdge(1L, 3L, edges))

        assertEquals(
            setOf(1L, 3L),
            defaultSimilarityCleanupTargets(setOf(1L, 2L, 3L), baselinePhotoId = 2L, edges = edges, protectedPhotoIds = emptySet())
        )
        assertEquals(
            setOf(2L),
            defaultSimilarityCleanupTargets(setOf(1L, 2L, 3L), baselinePhotoId = 1L, edges = edges, protectedPhotoIds = emptySet())
        )
        assertEquals(
            emptySet<Long>(),
            defaultSimilarityCleanupTargets(setOf(1L, 2L, 3L), baselinePhotoId = 1L, edges = edges, protectedPhotoIds = setOf(2L))
        )
    }

    @Test
    fun cancellationDuringCpuProjectionDoesNotPublishGroups() = runBlocking {
        val shared = embedding(1, 1024)
        val inputs = (1L..1_000L).map { SimilarityPhotoInput(it, shared) }
        var published = false
        val job = launch {
            val buildJob = currentCoroutineContext().job
            SimilarPhotoGroupingEngine.buildGroups(inputs) { phase, done, _ ->
                if (phase == SimilarityPhase.SIGNATURES && done > 0) buildJob.cancel()
            }
            published = true
        }
        job.join()
        assertTrue(job.isCancelled)
        assertFalse(published)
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
