package com.example

import com.example.data.smarttag.ClipEmbedder
import com.example.data.smarttag.encodeEmbeddingFp16
import com.example.ui.CachedEmbeddingRow
import com.example.ui.scoreSemanticCandidates
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.sqrt
import kotlin.system.measureTimeMillis

/**
 * Repeatable synthetic semantic-scan benchmark. It is intentionally opt-in so CI does not become
 * timing-flaky; run with:
 * `RUN_SEMANTIC_BENCHMARK=true gradle :app:testDebugUnitTest --tests com.example.SemanticSearchBenchmarkTest`
 */
class SemanticSearchBenchmarkTest {

    private fun normalizedVector(seed: Long): FloatArray {
        val random = Random(seed)
        val out = FloatArray(ClipEmbedder.EMBEDDING_DIM)
        var normSq = 0f
        for (i in out.indices) {
            val value = random.nextFloat() - 0.5f
            out[i] = value
            normSq += value * value
        }
        val invNorm = 1f / sqrt(normSq)
        for (i in out.indices) out[i] *= invNorm
        return out
    }

    private fun syntheticRows(count: Int): List<CachedEmbeddingRow> {
        val rows = ArrayList<CachedEmbeddingRow>(count)
        for (id in 1..count) {
            rows.add(
                CachedEmbeddingRow(
                    photoId = id.toLong(),
                    embeddingFp16 = encodeEmbeddingFp16(normalizedVector(id.toLong())),
                    imageBaseline = 0.43f
                )
            )
        }
        return rows
    }

    private fun usedMemoryMb(): Long {
        repeat(3) { System.gc() }
        val runtime = Runtime.getRuntime()
        return (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
    }

    @Test
    fun parallelSemanticScanMatchesSingleWorkerResults() = runBlocking {
        val rows = syntheticRows(3_000)
        val query = normalizedVector(99L)
        val expectedBytes = ClipEmbedder.EMBEDDING_DIM * 2

        val sequential = scoreSemanticCandidates(rows, query, expectedBytes, maxWorkers = 1)
        val parallel = scoreSemanticCandidates(rows, query, expectedBytes, maxWorkers = 4)

        assertEquals(sequential.size, parallel.size)
        assertEquals(sequential.map { it.photoId }, parallel.map { it.photoId })
        val maxLiftDelta = sequential.zip(parallel).maxOf { (a, b) -> kotlin.math.abs(a.lift - b.lift) }
        val maxRawDelta = sequential.zip(parallel).maxOf { (a, b) -> kotlin.math.abs(a.rawCosine - b.rawCosine) }
        assertTrue(maxLiftDelta < 0.00001f)
        assertTrue(maxRawDelta < 0.00001f)
    }

    @Test
    fun syntheticEmbeddingScanBenchmark() = runBlocking {
        if (System.getenv("RUN_SEMANTIC_BENCHMARK") != "true") return@runBlocking

        val query = normalizedVector(99L)
        val expectedBytes = ClipEmbedder.EMBEDDING_DIM * 2
        for (size in listOf(1_000, 10_000, 50_000)) {
            val beforeRowsMb = usedMemoryMb()
            val rows = syntheticRows(size)
            val rowsMemoryMb = usedMemoryMb() - beforeRowsMb
            val storageMb = (size.toLong() * expectedBytes) / (1024 * 1024)

            for (workers in listOf(1, 4)) {
                repeat(2) { scoreSemanticCandidates(rows, query, expectedBytes, workers) }
                val samples = ArrayList<Long>(7)
                var candidateCount = 0
                repeat(7) {
                    val elapsed = measureTimeMillis {
                        candidateCount = scoreSemanticCandidates(rows, query, expectedBytes, workers).size
                    }
                    samples.add(elapsed)
                }
                val sorted = samples.sorted()
                val p50 = sorted[sorted.size / 2]
                val p95 = sorted[(sorted.size * 0.95f).toInt().coerceAtMost(sorted.lastIndex)]
                println(
                    "SEMANTIC_BENCHMARK size=$size workers=$workers candidates=$candidateCount " +
                        "p50=${p50}ms p95=${p95}ms rowsMemory=${rowsMemoryMb}MB storage=$storageMb MB"
                )
                assertTrue(candidateCount > size * 0.99)
            }
        }
    }
}
