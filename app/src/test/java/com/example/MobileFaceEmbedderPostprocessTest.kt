package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.subjectcluster.MobileFaceEmbedder
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MobileFaceEmbedderPostprocessTest {
    @Test
    fun decodingUsesOriginalAnchorIndexAfterConfidenceSorting() {
        val anchorCount = 16800
        val anchorIndex = 100
        val locations = Array(anchorCount) { FloatArray(4) }
        val classifications = Array(anchorCount) { FloatArray(2) }
        val landmarks = Array(anchorCount) { FloatArray(10) }
        classifications[anchorIndex][1] = 0.99f

        val detections = MobileFaceEmbedder(ApplicationProvider.getApplicationContext())
            .postprocess(locations, classifications, landmarks, 640, 640)

        assertEquals(1, detections.size)
        val box = detections.single().box
        assertEquals(396f, box[0], 0.01f)
        assertEquals(-4f, box[1], 0.01f)
        assertEquals(412f, box[2], 0.01f)
        assertEquals(12f, box[3], 0.01f)
    }
}
