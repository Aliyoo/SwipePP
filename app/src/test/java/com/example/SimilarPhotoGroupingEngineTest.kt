package com.example

import com.example.ui.domain.SimilarPhotoGroupingEngine
import com.example.ui.domain.SimilarityPhotoInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SimilarPhotoGroupingEngineTest {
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
        val groups = SimilarPhotoGroupingEngine.buildGroups(
            listOf(
                SimilarityPhotoInput(1, base),
                SimilarityPhotoInput(2, near),
                SimilarityPhotoInput(3, other)
            ),
            threshold = 0.90f
        )
        assertEquals(1, groups.size)
        assertEquals(listOf(1L, 2L), groups[0].photoIds)
    }

    @Test
    fun sameBurstAndPairedLiveMediaAreExcluded() {
        val burstVector = vector(3)
        val liveVector = vector(4)
        val groups = SimilarPhotoGroupingEngine.buildGroups(
            listOf(
                SimilarityPhotoInput(1, burstVector, burstGroupId = "burst", pairedMediaKeys = setOf("img_1")),
                SimilarityPhotoInput(2, burstVector, burstGroupId = "burst", pairedMediaKeys = setOf("img_2")),
                SimilarityPhotoInput(3, liveVector, pairedMediaKeys = setOf("live_video_1")),
                SimilarityPhotoInput(4, liveVector, pairedMediaKeys = setOf("live_video_1"))
            ),
            threshold = 0.90f
        )
        assertTrue(groups.isEmpty())
    }
}
