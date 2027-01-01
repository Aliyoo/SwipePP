package com.example

import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.PhotoVisualFingerprintEntity
import com.example.data.SimilarityEngineSource
import com.example.data.SimilarityGroupCategory
import com.example.data.SimilaritySensitivity
import com.example.data.smarttag.VisualFingerprintExtractor
import com.example.data.smarttag.encodeEmbeddingFp16
import com.example.ui.components.gcj02ToWgs84
import com.example.ui.components.wgs84ToGcj02
import com.example.ui.domain.LocationSignalSource
import com.example.ui.domain.LocationSuggestionConfidence
import com.example.ui.domain.SimilarPhotoGroupingEngine
import com.example.ui.domain.SimilarityPhotoInput
import com.example.ui.domain.SmartLocationInferenceEngine
import com.example.ui.domain.computeBestShotReasons
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class SmartCleanupCoreEnginesTest {

    // -------------------------------------------------------------------------
    // 1. Visual Fingerprint Extractor Tests
    // -------------------------------------------------------------------------

    private fun makeArgbGrid(
        width: Int = 18,
        height: Int = 16,
        pixelFn: (x: Int, y: Int) -> Int
    ): IntArray {
        val out = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                out[y * width + x] = pixelFn(x, y)
            }
        }
        return out
    }

    private fun argb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r.coerceIn(0, 255)) shl 16) or ((g.coerceIn(0, 255)) shl 8) or b.coerceIn(0, 255)

    @Test
    fun visualFingerprint_matchesIdenticalAndBrightnessShiftedDuplicates() {
        val gridA = makeArgbGrid { x, y -> argb(30 + x * 10, 40 + y * 11, 60 + x * 5) }
        val gridB = makeArgbGrid { x, y -> argb(36 + x * 10, 46 + y * 11, 66 + x * 5) }

        val fpA = VisualFingerprintExtractor.extractFromArgbGrid(gridA, 18, 16, 1333)
        val fpB = VisualFingerprintExtractor.extractFromArgbGrid(gridB, 18, 16, 1333)
        assertNotNull(fpA)
        assertNotNull(fpB)

        val cmp = VisualFingerprintExtractor.compare(
            dHashA = fpA!!.dHash64,
            aHashA = fpA.aHash64,
            colorA = fpA.colorSignature,
            aspectMilliA = fpA.aspectMilli,
            dHashB = fpB!!.dHash64,
            aHashB = fpB.aHash64,
            colorB = fpB.colorSignature,
            aspectMilliB = fpB.aspectMilli
        )
        assertTrue("Expected near-duplicate match, got $cmp", cmp.isExactOrNearDuplicate)
        assertTrue("Expected visual score >= 0.90, got ${cmp.visualScore}", cmp.visualScore >= 0.90f)
    }

    @Test
    fun visualFingerprint_rejectsDifferentScenesAndDifferentColors() {
        val sunsetGrid = makeArgbGrid { x, y -> argb(220 - y * 6, 100 + x * 6, 40) }
        val forestGrid = makeArgbGrid { x, y ->
            val v = if ((x + y) % 2 == 0) 20 else 200
            argb(30, v, 50 + y * 8)
        }
        val fpA = VisualFingerprintExtractor.extractFromArgbGrid(sunsetGrid, 18, 16, 1333)!!
        val fpB = VisualFingerprintExtractor.extractFromArgbGrid(forestGrid, 18, 16, 1333)!!

        val cmp = VisualFingerprintExtractor.compare(
            dHashA = fpA.dHash64,
            aHashA = fpA.aHash64,
            colorA = fpA.colorSignature,
            aspectMilliA = fpA.aspectMilli,
            dHashB = fpB.dHash64,
            aHashB = fpB.aHash64,
            colorB = fpB.colorSignature,
            aspectMilliB = fpB.aspectMilli
        )
        assertFalse(cmp.isExactOrNearDuplicate)
        assertTrue("Expected low visual score, got ${cmp.visualScore}", cmp.visualScore < 0.72f)
    }

    // -------------------------------------------------------------------------
    // 2. Hybrid Smart Similarity Grouping Engine Tests
    // -------------------------------------------------------------------------

    private fun makePhoto(
        id: Long,
        takenAtMillis: Long,
        burstGroupId: String? = null,
        qualityScore: Int = 80,
        widthPx: Int = 4000,
        heightPx: Int = 3000,
        fileSizeBytes: Long = 3_000_000L,
        isFavorite: Boolean = false,
        locationName: String? = null,
        latitude: Double? = null,
        longitude: Double? = null,
        bucketName: String? = "Camera",
        caption: String = "Photo $id"
    ) = PhotoItemEntity(
        id = id,
        year = 2025,
        month = 5,
        day = 10,
        takenAtMillis = takenAtMillis,
        caption = caption,
        locationName = locationName,
        latitude = latitude,
        longitude = longitude,
        drawableName = "sample_$id",
        qualityScore = qualityScore,
        fileSizeBytes = fileSizeBytes,
        widthPx = widthPx,
        heightPx = heightPx,
        burstGroupId = burstGroupId,
        isFavorite = isFavorite,
        status = PhotoStatus.UNREVIEWED.name,
        bucketName = bucketName
    )

    private fun unitVec(angleRad: Double, dim: Int = 16): FloatArray = FloatArray(dim) { idx ->
        when (idx) {
            0 -> cos(angleRad).toFloat()
            1 -> sin(angleRad).toFloat()
            else -> 0f
        }
    }

    @Test
    fun similarityEngine_worksZeroModelWithFingerprintsOnlyAndCategorizesExactDuplicates() = runBlocking {
        val t0 = 1_700_000_000_000L
        val colorSig = ByteArray(27) { (80 + it * 3).toByte() }

        val groups = SimilarPhotoGroupingEngine.buildGroups(
            inputs = listOf(
                SimilarityPhotoInput(
                    photoId = 1L,
                    qualityScore = 88,
                    dHash64 = 0x1234_5678_1ABC_DEF0L,
                    aHash64 = 0x0F0F_70F0_1111_2222L,
                    colorSignature = colorSig,
                    aspectMilli = 1333,
                    takenAtMillis = t0,
                    fileSizeBytes = 4_200_000L,
                    widthPx = 4032,
                    heightPx = 3024
                ),
                SimilarityPhotoInput(
                    photoId = 2L,
                    qualityScore = 82,
                    dHash64 = 0x1234_5678_1ABC_DEF1L, // 1 bit diff
                    aHash64 = 0x0F0F_70F0_1111_2222L,
                    colorSignature = colorSig.copyOf(),
                    aspectMilli = 1333,
                    takenAtMillis = t0 + 30_000L,
                    fileSizeBytes = 600_000L,
                    widthPx = 1440,
                    heightPx = 1080
                )
            ),
            sensitivity = SimilaritySensitivity.BALANCED
        )

        assertEquals(1, groups.size)
        val group = groups.single()
        assertEquals(SimilarityGroupCategory.EXACT_DUPLICATE, group.category)
        assertEquals(SimilarityEngineSource.FINGERPRINT_ONLY, group.engineSource)
        assertEquals(1L, group.representativePhotoId)
        assertEquals(600_000L, group.reclaimableBytes)
        assertTrue("Expected non-empty best reason summary", group.bestReasonSummary.isNotBlank())
    }

    @Test
    fun similarityEngine_strictlyIsolatesSameBurstGroupMembers() = runBlocking {
        val t0 = 1_700_000_000_000L
        val colorSig = ByteArray(27) { 100.toByte() }

        val groups = SimilarPhotoGroupingEngine.buildGroups(
            inputs = listOf(
                SimilarityPhotoInput(
                    photoId = 10L,
                    burstGroupId = "burst_A",
                    dHash64 = 0x2AAA_BBBB_CCCC_DDDDL,
                    aHash64 = 0x1111_2222_3333_4444L,
                    colorSignature = colorSig,
                    aspectMilli = 1333,
                    takenAtMillis = t0
                ),
                SimilarityPhotoInput(
                    photoId = 11L,
                    burstGroupId = "burst_A",
                    dHash64 = 0x2AAA_BBBB_CCCC_DDDDL,
                    aHash64 = 0x1111_2222_3333_4444L,
                    colorSignature = colorSig.copyOf(),
                    aspectMilli = 1333,
                    takenAtMillis = t0 + 500L
                )
            )
        )

        assertTrue("Same-burst frames must never be grouped as similar photos", groups.isEmpty())
    }

    @Test
    fun similarityEngine_preventsTransitiveChainingDrift() = runBlocking {
        // Chain: A ~ B ~ C ~ D where consecutive vectors are ~22 deg apart (~0.927 cosine),
        // so A and D are ~66 deg apart (cos ~ 0.41) and must NOT merge into one giant snowball group.
        val t0 = 1_700_000_000_000L
        val stepRad = Math.toRadians(22.0)
        val inputs = (0..3).map { idx ->
            SimilarityPhotoInput(
                photoId = 100L + idx,
                embeddingFp16 = encodeEmbeddingFp16(unitVec(idx * stepRad)),
                qualityScore = 90 - idx,
                takenAtMillis = t0 + idx * 60_000L
            )
        }

        val groups = SimilarPhotoGroupingEngine.buildGroups(inputs, sensitivity = SimilaritySensitivity.BALANCED)
        for (group in groups) {
            val memberIds = group.photoIds.toSet()
            assertFalse(
                "Anti-chaining failed: endpoints 100 and 103 merged into same group $memberIds",
                100L in memberIds && 103L in memberIds
            )
        }
    }

    @Test
    fun bestShotReasons_explainsSharpnessResolutionLocationAndFavoriteProtection() {
        val t0 = 1_700_000_000_000L
        val best = makePhoto(
            id = 1L,
            takenAtMillis = t0,
            qualityScore = 95,
            widthPx = 4032,
            heightPx = 3024,
            fileSizeBytes = 5_000_000L,
            isFavorite = true,
            locationName = "杭州",
            latitude = 30.2741,
            longitude = 120.1551
        )
        val weak = makePhoto(
            id = 2L,
            takenAtMillis = t0 + 10_000L,
            qualityScore = 70,
            widthPx = 1280,
            heightPx = 960,
            fileSizeBytes = 500_000L
        )
        val reasons = computeBestShotReasons(best, listOf(best, weak))
        assertTrue("Expected favorite reason in $reasons", reasons.any { it.contains("珍藏") })
        assertTrue("Expected sharpness reason in $reasons", reasons.any { it.contains("清晰") })
        assertTrue("Expected resolution reason in $reasons", reasons.any { it.contains("高清") })
    }

    // -------------------------------------------------------------------------
    // 3. Pure Local Multi-Signal Location Inference Engine Tests
    // -------------------------------------------------------------------------

    @Test
    fun smartLocation_bracketedSameSpotStayProducesHighConfidenceInterpolatedCoordinate() {
        val t0 = 1_700_000_000_000L
        val anchorBefore = makePhoto(
            id = 1L,
            takenAtMillis = t0,
            locationName = "杭州西湖",
            latitude = 30.2500,
            longitude = 120.1400
        )
        val target = makePhoto(id = 2L, takenAtMillis = t0 + 30 * 60_000L) // +30m
        val anchorAfter = makePhoto(
            id = 3L,
            takenAtMillis = t0 + 60 * 60_000L, // +60m, ~580m away
            locationName = "杭州西湖",
            latitude = 30.2540,
            longitude = 120.1440
        )

        val result = SmartLocationInferenceEngine.infer(
            targets = listOf(target),
            allPhotos = listOf(anchorBefore, target, anchorAfter)
        )

        assertEquals(1, result.highConfidence.size)
        assertEquals(0, result.transitConflictCount)
        val suggestion = result.highConfidence.single()
        assertEquals(LocationSignalSource.BRACKETED_STAY, suggestion.source)
        assertEquals(LocationSuggestionConfidence.HIGH, suggestion.confidence)
        assertEquals("杭州西湖", suggestion.suggestedLocationName)
        assertEquals(30.2520, suggestion.suggestedLatitude, 1e-4)
        assertEquals(120.1420, suggestion.suggestedLongitude, 1e-4)
    }

    @Test
    fun smartLocation_crossCityTransitCircuitBreakerBlocksSilentMislabeling() {
        val t0 = 1_700_000_000_000L
        val beijing = makePhoto(
            id = 1L,
            takenAtMillis = t0,
            locationName = "北京",
            latitude = 39.9042,
            longitude = 116.4074
        )
        val onTrain = makePhoto(id = 2L, takenAtMillis = t0 + 2 * 3_600_000L)
        val shanghai = makePhoto(
            id = 3L,
            takenAtMillis = t0 + 5 * 3_600_000L,
            locationName = "上海",
            latitude = 31.2304,
            longitude = 121.4737
        )

        val result = SmartLocationInferenceEngine.infer(
            targets = listOf(onTrain),
            allPhotos = listOf(beijing, onTrain, shanghai)
        )

        assertTrue("Cross-city transit photo must NOT be auto-applied as high confidence", result.highConfidence.isEmpty())
        assertEquals(1, result.transitConflictCount)
        assertEquals(1, result.reviewNeeded.size)
        assertEquals(LocationSignalSource.TRANSIT_CONFLICT, result.reviewNeeded.single().source)
        assertEquals(LocationSuggestionConfidence.REVIEW_NEEDED, result.reviewNeeded.single().confidence)
    }

    @Test
    fun smartLocation_visualFingerprintMatchInfersLocationAcrossDays() {
        val t0 = 1_700_000_000_000L
        val located = makePhoto(
            id = 10L,
            takenAtMillis = t0,
            locationName = "京都",
            latitude = 35.0116,
            longitude = 135.7681
        )
        val unlocated = makePhoto(id = 11L, takenAtMillis = t0 + 10L * 24 * 3_600_000L)
        val sig = ByteArray(27) { (60 + it * 4).toByte() }
        val fpLocated = PhotoVisualFingerprintEntity(
            photoId = 10L,
            sourceSignature = "sig-10",
            dHash64 = 0x1122_3344_5566_7788L,
            aHash64 = 0x1122_3344_5566_7788L,
            colorSignature = sig,
            aspectMilli = 1333,
            fingerprintVersion = 1,
            updatedAtMillis = t0
        )
        val fpTarget = PhotoVisualFingerprintEntity(
            photoId = 11L,
            sourceSignature = "sig-11",
            dHash64 = 0x1122_3344_5566_7788L,
            aHash64 = 0x1122_3344_5566_7788L,
            colorSignature = sig.copyOf(),
            aspectMilli = 1333,
            fingerprintVersion = 1,
            updatedAtMillis = t0
        )

        val result = SmartLocationInferenceEngine.infer(
            targets = listOf(unlocated),
            allPhotos = listOf(located, unlocated),
            fingerprintsByPhotoId = mapOf(10L to fpLocated, 11L to fpTarget)
        )

        assertEquals(1, result.highConfidence.size)
        val s = result.highConfidence.single()
        assertEquals(LocationSignalSource.VISUAL_MATCH, s.source)
        assertEquals("京都", s.suggestedLocationName)
    }

    @Test
    fun smartLocation_ocrAndAlbumCluesInferPlaceLocally() {
        val t0 = 1_700_000_000_000L
        val ocrPhoto = makePhoto(id = 20L, takenAtMillis = t0, bucketName = "Camera")
        val albumPhoto = makePhoto(id = 21L, takenAtMillis = t0 + 1000L, bucketName = "2025成都美食之旅")

        val result = SmartLocationInferenceEngine.infer(
            targets = listOf(ocrPhoto, albumPhoto),
            allPhotos = listOf(ocrPhoto, albumPhoto),
            ocrTextByPhotoId = mapOf(20L to "欢迎来到青岛栈桥景区 门票检票口")
        )

        val nonHigh = result.mediumConfidence + result.reviewNeeded
        val ocrMatch = nonHigh.firstOrNull { it.photo.id == 20L }
        assertNotNull(ocrMatch)
        assertEquals(LocationSignalSource.OCR_TEXT, ocrMatch!!.source)
        assertEquals("青岛", ocrMatch.suggestedLocationName)

        val albumMatch = nonHigh.firstOrNull { it.photo.id == 21L }
        assertNotNull(albumMatch)
        assertEquals(LocationSignalSource.ALBUM_CLUE, albumMatch!!.source)
        assertEquals("成都", albumMatch.suggestedLocationName)
    }

    @Test
    fun gcj02ToWgs84_roundTripAccuracyWithinOneMeter() {
        val testPoints = listOf(
            39.9042 to 116.4074, // Beijing
            31.2304 to 121.4737, // Shanghai
            30.2741 to 120.1551, // Hangzhou
            22.5431 to 114.0579  // Shenzhen
        )
        for ((wgsLat, wgsLon) in testPoints) {
            val (gcjLat, gcjLon) = wgs84ToGcj02(wgsLat, wgsLon)
            val (backLat, backLon) = gcj02ToWgs84(gcjLat, gcjLon)
            assertTrue("Latitude error too large: ${abs(backLat - wgsLat)}", abs(backLat - wgsLat) < 1e-5)
            assertTrue("Longitude error too large: ${abs(backLon - wgsLon)}", abs(backLon - wgsLon) < 1e-5)
        }
    }
}
