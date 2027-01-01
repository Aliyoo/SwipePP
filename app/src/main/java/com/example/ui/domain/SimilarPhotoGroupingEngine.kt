package com.example.ui.domain

import com.example.data.MediaSubtype
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.SimilarityEdgeEntity
import com.example.data.SimilarityEngineSource
import com.example.data.SimilarityGroupCategory
import com.example.data.SimilaritySensitivity
import com.example.data.smarttag.ImageQualityAnalyzer
import com.example.data.smarttag.VisualFingerprintExtractor
import com.example.data.smarttag.decodeEmbeddingFp16Into
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.random.Random

internal data class SimilarityPhotoInput(
    val photoId: Long,
    val embeddingFp16: ByteArray? = null,
    val burstGroupId: String? = null,
    val pairedMediaKeys: Set<String> = emptySet(),
    val qualityScore: Int = 85,
    val isBestInStack: Boolean = false,
    val isFavorite: Boolean = false,
    val dHash64: Long? = null,
    val aHash64: Long? = null,
    val colorSignature: ByteArray? = null,
    val aspectMilli: Int = 0,
    val takenAtMillis: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val hasLocation: Boolean = false,
    val isKept: Boolean = false,
    val visualVariant: String = ImageQualityAnalyzer.VARIANT_CRISP,
    val mediaSubtype: String = MediaSubtype.STANDARD.name
) {
    val hasEmbedding: Boolean
        get() = embeddingFp16 != null && embeddingFp16.size >= 2 && embeddingFp16.size % 2 == 0

    val hasFingerprint: Boolean
        get() = dHash64 != null && aHash64 != null
}

internal data class SimilarityEdge(
    val firstPhotoId: Long,
    val secondPhotoId: Long,
    val score: Float,
    val category: SimilarityGroupCategory = SimilarityGroupCategory.SAME_SCENE_RETAKE,
    val engineSource: SimilarityEngineSource = SimilarityEngineSource.CLIP_ONLY
)

internal data class SimilarityGroup(
    val photoIds: List<Long>,
    val edges: List<SimilarityEdge>,
    val category: SimilarityGroupCategory = SimilarityGroupCategory.SAME_SCENE_RETAKE,
    val engineSource: SimilarityEngineSource = SimilarityEngineSource.CLIP_ONLY,
    val bestReasons: List<String> = emptyList(),
    val bestReasonSummary: String = "",
    val reclaimableBytes: Long = 0L
) {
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
 * Explains in plain Chinese why [baseline] was selected over its [peers] in a similarity group.
 */
internal fun computeBestShotReasons(
    baseline: PhotoItemEntity,
    peers: List<PhotoItemEntity>
): List<String> {
    val others = peers.filter { it.id != baseline.id }
    val reasons = ArrayList<String>(3)
    if (baseline.isFavorite) {
        reasons += "已珍藏保护"
    }
    if (baseline.isBestInStack) {
        reasons += "连拍最佳帧"
    }
    if (others.isNotEmpty()) {
        val maxOtherQuality = others.maxOf { it.qualityScore }
        val anyOtherBlurry = others.any {
            it.visualVariant == ImageQualityAnalyzer.VARIANT_BLURRY ||
                it.visualVariant == ImageQualityAnalyzer.VARIANT_DARK ||
                it.visualVariant == ImageQualityAnalyzer.VARIANT_OVEREXPOSED
        }
        if (baseline.qualityScore >= maxOtherQuality + 4 ||
            (baseline.visualVariant == ImageQualityAnalyzer.VARIANT_CRISP && anyOtherBlurry)
        ) {
            reasons += "更清晰"
        }

        val basePixels = baseline.widthPx.toLong() * baseline.heightPx.toLong()
        val maxOtherPixels = others.maxOf { it.widthPx.toLong() * it.heightPx.toLong() }
        if (basePixels > 0L && maxOtherPixels > 0L && basePixels >= (maxOtherPixels * 1.18).toLong()) {
            reasons += "原图更高清"
        } else if (baseline.fileSizeBytes > 0L) {
            val maxOtherBytes = others.maxOf { it.fileSizeBytes }
            if (maxOtherBytes > 0L && baseline.fileSizeBytes >= (maxOtherBytes * 1.25).toLong()) {
                reasons += "画质更完整"
            }
        }

        val baseHasGps = !baseline.locationName.isNullOrBlank() || (baseline.latitude != null && baseline.longitude != null)
        val allOthersHaveGps = others.all { !it.locationName.isNullOrBlank() || (it.latitude != null && it.longitude != null) }
        if (baseHasGps && !allOthersHaveGps) {
            reasons += "含拍摄定位"
        }

        if (baseline.mediaSubtypeKind == MediaSubtype.CAMERA &&
            others.any { it.mediaSubtypeKind == MediaSubtype.CHAT_SAVE || it.mediaSubtypeKind == MediaSubtype.DOWNLOAD }
        ) {
            reasons += "相机原片"
        }
    }
    if (reasons.isEmpty()) {
        if (baseline.photoStatus == PhotoStatus.KEPT) {
            reasons += "已审阅留下"
        } else {
            reasons += "综合画质最优"
        }
    }
    return reasons.distinct().take(3)
}

/**
 * Dual-engine smart similarity grouping engine (strictly decoupled from burst stacks):
 *
 * 1. Zero-model perceptual fingerprint channel (dHash64 + aHash64 + 3x3 spatial RGB color) via
 *    4x16-bit multi-index hashing + 4-hour temporal sliding window for multi-angle retakes.
 * 2. Optional CN-CLIP semantic embedding channel (64-bit random-projection LSH + exact cosine)
 *    automatically fused when embeddings are present.
 * 3. Compact anchor-constrained clustering (eliminates Union-Find transitive snowball chaining).
 * 4. Automatic category tagging (EXACT_DUPLICATE / SAME_SCENE_RETAKE / VISUAL_LOOKALIKE) and
 *    multi-dimensional best-shot ranking with human-readable retention reasons.
 */
internal object SimilarPhotoGroupingEngine {
    const val ALGORITHM_VERSION = 2
    const val DEFAULT_SIMILARITY_THRESHOLD = 0.94f

    private const val SIGNATURE_BITS = 64
    private const val BAND_BITS = 8
    private const val BAND_COUNT = SIGNATURE_BITS / BAND_BITS
    private const val MAX_SIGNATURE_HAMMING_DISTANCE = 12
    private const val NEIGHBOR_WINDOW_PER_BUCKET = 12
    private const val FP_BUCKET_NEIGHBOR_WINDOW = 16
    private const val RETAKE_WINDOW_MS = 4L * 3_600_000L
    private const val TEMPORAL_WINDOW_NEIGHBORS = 20
    private const val MAX_COMPACT_GROUP_SIZE = 24

    private data class ThresholdProfile(
        val clipRetakeThreshold: Float,
        val clipLookalikeThreshold: Float,
        val fpRetakeScoreThreshold: Float,
        val fpLookalikeScoreThreshold: Float,
        val hybridRetakeScoreThreshold: Float,
        val maxDuplicateDHashDist: Int,
        val minDuplicateColorSim: Float,
        val includeLookalikes: Boolean
    )

    private fun profileFor(
        sensitivity: SimilaritySensitivity,
        baseClipThreshold: Float
    ): ThresholdProfile = when (sensitivity) {
        SimilaritySensitivity.STRICT -> ThresholdProfile(
            clipRetakeThreshold = (baseClipThreshold + 0.015f).coerceAtMost(0.985f),
            clipLookalikeThreshold = (baseClipThreshold + 0.03f).coerceAtMost(0.99f),
            fpRetakeScoreThreshold = 0.86f,
            fpLookalikeScoreThreshold = 0.92f,
            hybridRetakeScoreThreshold = 0.87f,
            maxDuplicateDHashDist = 5,
            minDuplicateColorSim = 0.90f,
            includeLookalikes = false
        )
        SimilaritySensitivity.BALANCED -> ThresholdProfile(
            clipRetakeThreshold = (baseClipThreshold - 0.035f).coerceIn(0.84f, 0.97f),
            clipLookalikeThreshold = baseClipThreshold,
            fpRetakeScoreThreshold = 0.79f,
            fpLookalikeScoreThreshold = 0.89f,
            hybridRetakeScoreThreshold = 0.82f,
            maxDuplicateDHashDist = 7,
            minDuplicateColorSim = 0.88f,
            includeLookalikes = true
        )
        SimilaritySensitivity.RELAXED -> ThresholdProfile(
            clipRetakeThreshold = (baseClipThreshold - 0.065f).coerceIn(0.80f, 0.96f),
            clipLookalikeThreshold = (baseClipThreshold - 0.025f).coerceIn(0.86f, 0.97f),
            fpRetakeScoreThreshold = 0.73f,
            fpLookalikeScoreThreshold = 0.85f,
            hybridRetakeScoreThreshold = 0.77f,
            maxDuplicateDHashDist = 9,
            minDuplicateColorSim = 0.84f,
            includeLookalikes = true
        )
    }

    suspend fun buildGroups(
        inputs: List<SimilarityPhotoInput>,
        threshold: Float = DEFAULT_SIMILARITY_THRESHOLD,
        sensitivity: SimilaritySensitivity = SimilaritySensitivity.BALANCED,
        onProgress: (SimilarityPhase, Int, Int) -> Unit = { _, _, _ -> }
    ): List<SimilarityGroup> = coroutineScope {
        val usable = inputs.filter { it.hasEmbedding || it.hasFingerprint }
        if (usable.size < 2) return@coroutineScope emptyList()

        val embeddingRows = usable.filter { it.hasEmbedding }
        val dimension = embeddingRows.firstOrNull()?.embeddingFp16?.size?.div(2) ?: 0
        val validEmbeddingRows = if (dimension > 0) {
            embeddingRows.filter { (it.embeddingFp16?.size ?: 0) / 2 == dimension }
        } else {
            emptyList()
        }
        val fpRows = usable.filter { it.hasFingerprint }
        val rows = if (fpRows.isNotEmpty()) {
            usable.filter { it.hasFingerprint || (dimension > 0 && (it.embeddingFp16?.size ?: 0) / 2 == dimension) }
        } else {
            validEmbeddingRows
        }
        if (rows.size < 2) return@coroutineScope emptyList()

        val profile = profileFor(sensitivity, threshold)
        val workerCount = Runtime.getRuntime().availableProcessors().coerceAtMost(4).coerceAtLeast(1)

        // Phase 1: LSH signatures for rows with CLIP embeddings
        val signatures: Map<Long, Long> = if (validEmbeddingRows.size >= 2 && dimension > 0) {
            val projections = deterministicProjections(dimension)
            val signatureProgress = PhaseProgress(SimilarityPhase.SIGNATURES, validEmbeddingRows.size, onProgress)
            val rowChunkSize = ceil(validEmbeddingRows.size / workerCount.toFloat()).toInt().coerceAtLeast(1)
            validEmbeddingRows.chunked(rowChunkSize).map { chunk ->
                async(Dispatchers.Default) {
                    val context = currentCoroutineContext()
                    val vector = FloatArray(dimension)
                    chunk.mapIndexed { index, row ->
                        context.ensureActive()
                        decodeEmbeddingFp16Into(row.embeddingFp16!!, vector)
                        val signature = projectionSignature(vector, projections)
                        signatureProgress.advanceBatch(index + 1, chunk.size)
                        row.photoId to signature
                    }
                }
            }.awaitAll().flatten().toMap()
        } else {
            emptyMap()
        }

        // Phase 2: Multi-channel candidate recall
        val candidateTotalSteps = (if (signatures.isNotEmpty()) BAND_COUNT else 0) +
            (if (fpRows.size >= 2) 5 else 0) + 1
        val candidateProgress = PhaseProgress(SimilarityPhase.CANDIDATES, candidateTotalSteps, onProgress)
        val candidates = LinkedHashSet<Pair<Long, Long>>()

        // 2a. CN-CLIP LSH candidate bands
        if (signatures.isNotEmpty()) {
            val clipParts = (0 until BAND_COUNT).map { band ->
                async(Dispatchers.Default) {
                    val context = currentCoroutineContext()
                    val localCandidates = LinkedHashSet<Pair<Long, Long>>()
                    val buckets = validEmbeddingRows.groupBy {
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
                                localCandidates += orderedPair(a.photoId, b.photoId)
                            }
                        }
                    }
                    candidateProgress.advance()
                    localCandidates
                }
            }.awaitAll()
            for (part in clipParts) {
                for (c in part) {
                    ensureActive()
                    candidates.add(c)
                }
                part.clear()
            }
        }

        // 2b. Visual fingerprint 4x16-bit multi-index hash + temporal sliding window
        if (fpRows.size >= 2) {
            val fpBandParts = (0 until 4).map { band ->
                async(Dispatchers.Default) {
                    val context = currentCoroutineContext()
                    val local = LinkedHashSet<Pair<Long, Long>>()
                    val shift = band * 16
                    val dBuckets = fpRows.groupBy { ((it.dHash64 ?: 0L) ushr shift) and 0xFFFFL }
                    collectFingerprintBucketCandidates(dBuckets, local, context)
                    val aBuckets = fpRows.groupBy { ((it.aHash64 ?: 0L) ushr shift) and 0xFFFFL }
                    collectFingerprintBucketCandidates(aBuckets, local, context)
                    candidateProgress.advance()
                    local
                }
            }.awaitAll()
            for (part in fpBandParts) {
                for (c in part) {
                    ensureActive()
                    candidates.add(c)
                }
                part.clear()
            }

            // Temporal sliding window catches multi-angle retakes within 4 hours even when hash bands shift
            val timedRows = fpRows.filter { it.takenAtMillis > 0L }.sortedBy { it.takenAtMillis }
            if (timedRows.size >= 2) {
                for (i in timedRows.indices) {
                    ensureActive()
                    val a = timedRows[i]
                    val limit = minOf(timedRows.size, i + 1 + TEMPORAL_WINDOW_NEIGHBORS)
                    for (j in i + 1 until limit) {
                        val b = timedRows[j]
                        if (b.takenAtMillis - a.takenAtMillis > RETAKE_WINDOW_MS) break
                        if (isStructurallySameMedia(a, b)) continue
                        candidates.add(orderedPair(a.photoId, b.photoId))
                    }
                }
            }
            candidateProgress.advance()
        }
        candidateProgress.advance()

        if (candidates.isEmpty()) return@coroutineScope emptyList()

        // Phase 3: Exact dual-engine pairwise scoring & classification
        val byId = rows.associateBy { it.photoId }
        val candidateList = candidates.toList()
        candidates.clear()
        val scoringProgress = PhaseProgress(SimilarityPhase.SCORING, candidateList.size, onProgress)
        val candidateChunkSize = ceil(candidateList.size / workerCount.toFloat()).toInt().coerceAtLeast(1)

        val scoredEdges = candidateList.chunked(candidateChunkSize).map { chunk ->
            async(Dispatchers.Default) {
                val context = currentCoroutineContext()
                val firstVector = if (dimension > 0) FloatArray(dimension) else FloatArray(0)
                val secondVector = if (dimension > 0) FloatArray(dimension) else FloatArray(0)
                chunk.mapIndexedNotNull { index, (firstId, secondId) ->
                    context.ensureActive()
                    val first = byId[firstId] ?: return@mapIndexedNotNull null
                    val second = byId[secondId] ?: return@mapIndexedNotNull null
                    val edge = scorePair(first, second, dimension, firstVector, secondVector, profile)
                    scoringProgress.advanceBatch(index + 1, chunk.size)
                    edge
                }
            }
        }.awaitAll().flatten().toMutableList()

        if (scoredEdges.isEmpty()) return@coroutineScope emptyList()

        // Phase 4: Compact anchor-constrained clustering (anti-chaining + burst isolation)
        val groupingProgress = PhaseProgress(SimilarityPhase.GROUPING, scoredEdges.size * 3, onProgress)
        var comparisons = 0
        scoredEdges.sortWith { a, b ->
            if (++comparisons % 1024 == 0) ensureActive()
            b.score.compareTo(a.score)
        }

        // Adjacency map of all qualifying edges for diameter/anchor verification
        val edgeLookup = HashMap<Long, MutableMap<Long, SimilarityEdge>>()
        for (edge in scoredEdges) {
            ensureActive()
            edgeLookup.getOrPut(edge.firstPhotoId) { HashMap() }[edge.secondPhotoId] = edge
            edgeLookup.getOrPut(edge.secondPhotoId) { HashMap() }[edge.firstPhotoId] = edge
        }

        val clusterOf = HashMap<Long, Long>(rows.size)
        val membersOf = HashMap<Long, MutableSet<Long>>()
        val clusterBurstIds = HashMap<Long, MutableSet<String>>()
        val clusterPairedKeys = HashMap<Long, MutableSet<String>>()
        val clusterEdges = HashMap<Long, MutableList<SimilarityEdge>>()

        fun ensureSingleton(id: Long): Long {
            return clusterOf.getOrPut(id) {
                val item = byId.getValue(id)
                membersOf[id] = linkedSetOf(id)
                clusterBurstIds[id] = mutableSetOf<String>().apply {
                    item.burstGroupId?.takeIf { it.isNotBlank() }?.let(::add)
                }
                clusterPairedKeys[id] = item.pairedMediaKeys.toMutableSet()
                clusterEdges[id] = ArrayList()
                id
            }
        }

        fun canCompactMerge(rootA: Long, rootB: Long, connectingEdge: SimilarityEdge): Boolean {
            if (overlaps(clusterBurstIds.getValue(rootA), clusterBurstIds.getValue(rootB))) return false
            if (overlaps(clusterPairedKeys.getValue(rootA), clusterPairedKeys.getValue(rootB))) return false
            val memA = membersOf.getValue(rootA)
            val memB = membersOf.getValue(rootB)
            if (memA.size + memB.size > MAX_COMPACT_GROUP_SIZE) return false

            // Single-edge pair is always compact
            if (memA.size == 1 && memB.size == 1) return true

            // Anti-chaining guarantee:
            // When merging a smaller cluster into a larger cluster, every member of the smaller
            // cluster must have a verified edge to the larger cluster's anchor (or >=50% of its members).
            val (larger, smaller) = if (memA.size >= memB.size) memA to memB else memB to memA
            val anchor = larger.first()
            // Exact duplicates allow tight transitive merging; retakes & lookalikes enforce anchor cohesion.
            if (connectingEdge.category == SimilarityGroupCategory.EXACT_DUPLICATE) {
                return smaller.all { sId ->
                    val neighbors = edgeLookup[sId] ?: return@all false
                    neighbors.containsKey(anchor) || larger.any { lId -> neighbors[lId]?.category == SimilarityGroupCategory.EXACT_DUPLICATE }
                }
            }
            val minRequiredLinks = ((larger.size + 1) / 2).coerceAtLeast(1)
            return smaller.all { sId ->
                val neighbors = edgeLookup[sId] ?: return@all false
                val linkedToAnchor = neighbors.containsKey(anchor)
                val linkCount = larger.count { neighbors.containsKey(it) }
                linkedToAnchor && linkCount >= minRequiredLinks
            }
        }

        for (edge in scoredEdges) {
            ensureActive()
            val ra = ensureSingleton(edge.firstPhotoId)
            val rb = ensureSingleton(edge.secondPhotoId)
            if (ra == rb) {
                clusterEdges.getValue(ra).add(edge)
            } else if (canCompactMerge(ra, rb, edge)) {
                val (keepRoot, mergeRoot) = if (membersOf.getValue(ra).size >= membersOf.getValue(rb).size) {
                    ra to rb
                } else {
                    rb to ra
                }
                val mergedMembers = membersOf.remove(mergeRoot).orEmpty()
                membersOf.getValue(keepRoot).addAll(mergedMembers)
                for (id in mergedMembers) clusterOf[id] = keepRoot
                clusterBurstIds.getValue(keepRoot).addAll(clusterBurstIds.remove(mergeRoot).orEmpty())
                clusterPairedKeys.getValue(keepRoot).addAll(clusterPairedKeys.remove(mergeRoot).orEmpty())
                clusterEdges.getValue(keepRoot).addAll(clusterEdges.remove(mergeRoot).orEmpty())
                clusterEdges.getValue(keepRoot).add(edge)
            }
            groupingProgress.advance()
        }

        val groups = clusterEdges.values.mapNotNull { groupEdges ->
            if (groupEdges.isEmpty()) return@mapNotNull null
            val ids = LinkedHashSet<Long>()
            for (edge in groupEdges) {
                ensureActive()
                ids.add(edge.firstPhotoId)
                ids.add(edge.secondPhotoId)
                groupingProgress.advance()
            }
            if (ids.size < 2) return@mapNotNull null
            val sortedIds = ids.sortedWith { leftId, rightId ->
                ensureActive()
                compareRepresentativePriority(byId.getValue(leftId), byId.getValue(rightId))
            }
            val representative = byId.getValue(sortedIds.first())
            val members = sortedIds.map { byId.getValue(it) }
            val groupCategory = classifyGroupCategory(groupEdges, members)
            val engineSource = classifyGroupEngineSource(groupEdges)
            val bestReasons = computeInputBestReasons(representative, members)
            val reclaimableBytes = members.drop(1)
                .filter { !it.isFavorite && !it.isKept }
                .sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
            groupingProgress.advance(ids.size)
            SimilarityGroup(
                photoIds = sortedIds,
                edges = groupEdges,
                category = groupCategory,
                engineSource = engineSource,
                bestReasons = bestReasons,
                bestReasonSummary = bestReasons.joinToString(" · "),
                reclaimableBytes = reclaimableBytes
            )
        }.sortedWith(
            compareByDescending<SimilarityGroup> { it.reclaimableBytes }
                .thenByDescending { it.photoIds.size }
                .thenBy { it.photoIds.first() }
        )
        ensureActive()
        groupingProgress.finish()
        groups
    }

    private fun collectFingerprintBucketCandidates(
        buckets: Map<Long, List<SimilarityPhotoInput>>,
        output: MutableSet<Pair<Long, Long>>,
        context: kotlin.coroutines.CoroutineContext
    ) {
        for (bucket in buckets.values) {
            if (bucket.size < 2) continue
            val ordered = if (bucket.size > FP_BUCKET_NEIGHBOR_WINDOW + 1) {
                bucket.sortedBy { it.dHash64 ?: 0L }
            } else {
                bucket
            }
            for (i in ordered.indices) {
                context.ensureActive()
                val end = minOf(ordered.size, i + 1 + FP_BUCKET_NEIGHBOR_WINDOW)
                for (j in i + 1 until end) {
                    val a = ordered[i]
                    val b = ordered[j]
                    if (isStructurallySameMedia(a, b)) continue
                    val dDist = java.lang.Long.bitCount((a.dHash64 ?: 0L) xor (b.dHash64 ?: 0L))
                    val aDist = java.lang.Long.bitCount((a.aHash64 ?: 0L) xor (b.aHash64 ?: 0L))
                    if (dDist > 18 && aDist > 18) continue
                    output += orderedPair(a.photoId, b.photoId)
                }
            }
        }
    }

    private fun scorePair(
        first: SimilarityPhotoInput,
        second: SimilarityPhotoInput,
        dimension: Int,
        firstVector: FloatArray,
        secondVector: FloatArray,
        profile: ThresholdProfile
    ): SimilarityEdge? {
        if (isStructurallySameMedia(first, second)) return null

        val hasBothFp = first.hasFingerprint && second.hasFingerprint
        val hasBothClip = dimension > 0 &&
            first.embeddingFp16?.size == dimension * 2 &&
            second.embeddingFp16?.size == dimension * 2

        val fpMatch = if (hasBothFp) {
            VisualFingerprintExtractor.compare(
                dHashA = first.dHash64!!,
                aHashA = first.aHash64!!,
                colorA = first.colorSignature,
                aspectMilliA = first.aspectMilli,
                dHashB = second.dHash64!!,
                aHashB = second.aHash64!!,
                colorB = second.colorSignature,
                aspectMilliB = second.aspectMilli
            )
        } else {
            null
        }

        val clipScore = if (hasBothClip) {
            decodeEmbeddingFp16Into(first.embeddingFp16, firstVector)
            decodeEmbeddingFp16Into(second.embeddingFp16, secondVector)
            cosine(firstVector, secondVector)
        } else {
            null
        }

        val hasTimestamps = first.takenAtMillis > 0L && second.takenAtMillis > 0L
        val timeDeltaMs = if (hasTimestamps) abs(first.takenAtMillis - second.takenAtMillis) else Long.MAX_VALUE
        val withinRetakeWindow = hasTimestamps && timeDeltaMs <= RETAKE_WINDOW_MS

        // Case 1: Dual-engine fusion (both visual fingerprint and CN-CLIP available)
        if (fpMatch != null && clipScore != null) {
            val isDuplicate = fpMatch.aspectRatioCompatible &&
                fpMatch.dHashDistance <= profile.maxDuplicateDHashDist &&
                fpMatch.colorSimilarity >= profile.minDuplicateColorSim &&
                clipScore >= 0.88f
            if (isDuplicate) {
                val score = (0.55f * fpMatch.visualScore + 0.45f * clipScore).coerceIn(0f, 1f)
                return SimilarityEdge(
                    firstPhotoId = first.photoId,
                    secondPhotoId = second.photoId,
                    score = score,
                    category = SimilarityGroupCategory.EXACT_DUPLICATE,
                    engineSource = SimilarityEngineSource.HYBRID_CLIP
                )
            }

            val fused = (0.42f * fpMatch.visualScore + 0.58f * clipScore).coerceIn(0f, 1f)
            if (withinRetakeWindow &&
                fpMatch.aspectRatioCompatible &&
                fpMatch.visualScore >= 0.62f &&
                clipScore >= profile.clipRetakeThreshold - 0.04f &&
                fused >= profile.hybridRetakeScoreThreshold
            ) {
                return SimilarityEdge(
                    firstPhotoId = first.photoId,
                    secondPhotoId = second.photoId,
                    score = fused,
                    category = SimilarityGroupCategory.SAME_SCENE_RETAKE,
                    engineSource = SimilarityEngineSource.HYBRID_CLIP
                )
            }

            if (profile.includeLookalikes &&
                clipScore >= profile.clipLookalikeThreshold &&
                fpMatch.visualScore >= 0.72f
            ) {
                val category = if (withinRetakeWindow) {
                    SimilarityGroupCategory.SAME_SCENE_RETAKE
                } else {
                    SimilarityGroupCategory.VISUAL_LOOKALIKE
                }
                return SimilarityEdge(
                    firstPhotoId = first.photoId,
                    secondPhotoId = second.photoId,
                    score = fused,
                    category = category,
                    engineSource = SimilarityEngineSource.HYBRID_CLIP
                )
            }
            return null
        }

        // Case 2: Zero-model fingerprint-only mode
        if (fpMatch != null) {
            if (!fpMatch.aspectRatioCompatible) return null
            val isDuplicate = fpMatch.dHashDistance <= profile.maxDuplicateDHashDist &&
                fpMatch.aHashDistance <= profile.maxDuplicateDHashDist + 3 &&
                fpMatch.colorSimilarity >= profile.minDuplicateColorSim
            if (isDuplicate) {
                return SimilarityEdge(
                    firstPhotoId = first.photoId,
                    secondPhotoId = second.photoId,
                    score = fpMatch.visualScore,
                    category = SimilarityGroupCategory.EXACT_DUPLICATE,
                    engineSource = SimilarityEngineSource.FINGERPRINT_ONLY
                )
            }
            if (withinRetakeWindow &&
                fpMatch.visualScore >= profile.fpRetakeScoreThreshold &&
                fpMatch.colorSimilarity >= 0.72f
            ) {
                return SimilarityEdge(
                    firstPhotoId = first.photoId,
                    secondPhotoId = second.photoId,
                    score = fpMatch.visualScore,
                    category = SimilarityGroupCategory.SAME_SCENE_RETAKE,
                    engineSource = SimilarityEngineSource.FINGERPRINT_ONLY
                )
            }
            if (profile.includeLookalikes &&
                fpMatch.visualScore >= profile.fpLookalikeScoreThreshold &&
                fpMatch.colorSimilarity >= 0.84f
            ) {
                return SimilarityEdge(
                    firstPhotoId = first.photoId,
                    secondPhotoId = second.photoId,
                    score = fpMatch.visualScore,
                    category = SimilarityGroupCategory.VISUAL_LOOKALIKE,
                    engineSource = SimilarityEngineSource.FINGERPRINT_ONLY
                )
            }
            return null
        }

        // Case 3: CLIP-only fallback (e.g., when fingerprints haven't been extracted yet or in unit tests)
        if (clipScore != null && clipScore >= profile.clipLookalikeThreshold) {
            val category = when {
                clipScore >= 0.985f -> SimilarityGroupCategory.EXACT_DUPLICATE
                withinRetakeWindow || !hasTimestamps -> SimilarityGroupCategory.SAME_SCENE_RETAKE
                else -> SimilarityGroupCategory.VISUAL_LOOKALIKE
            }
            return SimilarityEdge(
                firstPhotoId = first.photoId,
                secondPhotoId = second.photoId,
                score = clipScore,
                category = category,
                engineSource = SimilarityEngineSource.CLIP_ONLY
            )
        }
        return null
    }

    private fun classifyGroupCategory(
        edges: List<SimilarityEdge>,
        members: List<SimilarityPhotoInput>
    ): SimilarityGroupCategory {
        if (edges.all { it.category == SimilarityGroupCategory.EXACT_DUPLICATE }) {
            return SimilarityGroupCategory.EXACT_DUPLICATE
        }
        val dupCount = edges.count { it.category == SimilarityGroupCategory.EXACT_DUPLICATE }
        if (dupCount * 2 >= edges.size) {
            return SimilarityGroupCategory.EXACT_DUPLICATE
        }
        val retakeCount = edges.count { it.category == SimilarityGroupCategory.SAME_SCENE_RETAKE }
        if (retakeCount > 0) return SimilarityGroupCategory.SAME_SCENE_RETAKE
        val timestamps = members.map { it.takenAtMillis }.filter { it > 0L }
        if (timestamps.size >= 2 && (timestamps.max() - timestamps.min()) <= RETAKE_WINDOW_MS) {
            return SimilarityGroupCategory.SAME_SCENE_RETAKE
        }
        return SimilarityGroupCategory.VISUAL_LOOKALIKE
    }

    private fun classifyGroupEngineSource(edges: List<SimilarityEdge>): SimilarityEngineSource {
        return when {
            edges.any { it.engineSource == SimilarityEngineSource.HYBRID_CLIP } -> SimilarityEngineSource.HYBRID_CLIP
            edges.all { it.engineSource == SimilarityEngineSource.FINGERPRINT_ONLY } -> SimilarityEngineSource.FINGERPRINT_ONLY
            edges.all { it.engineSource == SimilarityEngineSource.CLIP_ONLY } -> SimilarityEngineSource.CLIP_ONLY
            else -> SimilarityEngineSource.HYBRID_CLIP
        }
    }

    private fun computeInputBestReasons(
        baseline: SimilarityPhotoInput,
        members: List<SimilarityPhotoInput>
    ): List<String> {
        val others = members.filter { it.photoId != baseline.photoId }
        val reasons = ArrayList<String>(3)
        if (baseline.isFavorite) reasons += "已珍藏保护"
        if (baseline.isBestInStack) reasons += "连拍最佳帧"
        if (others.isNotEmpty()) {
            val maxOtherQ = others.maxOf { it.qualityScore }
            val anyOtherLowVariant = others.any { it.visualVariant != ImageQualityAnalyzer.VARIANT_CRISP }
            if (baseline.qualityScore >= maxOtherQ + 4 ||
                (baseline.visualVariant == ImageQualityAnalyzer.VARIANT_CRISP && anyOtherLowVariant)
            ) {
                reasons += "更清晰"
            }
            val basePx = baseline.widthPx.toLong() * baseline.heightPx.toLong()
            val maxOtherPx = others.maxOf { it.widthPx.toLong() * it.heightPx.toLong() }
            if (basePx > 0L && maxOtherPx > 0L && basePx >= (maxOtherPx * 1.18).toLong()) {
                reasons += "原图更高清"
            } else if (baseline.fileSizeBytes > 0L) {
                val maxOtherBytes = others.maxOf { it.fileSizeBytes }
                if (maxOtherBytes > 0L && baseline.fileSizeBytes >= (maxOtherBytes * 1.25).toLong()) {
                    reasons += "画质更完整"
                }
            }
            if (baseline.hasLocation && others.any { !it.hasLocation }) {
                reasons += "含拍摄定位"
            }
            if (baseline.mediaSubtype == MediaSubtype.CAMERA.name &&
                others.any { it.mediaSubtype == MediaSubtype.CHAT_SAVE.name || it.mediaSubtype == MediaSubtype.DOWNLOAD.name }
            ) {
                reasons += "相机原片"
            }
        }
        if (reasons.isEmpty()) {
            reasons += if (baseline.isKept) "已审阅留下" else "综合画质最优"
        }
        return reasons.distinct().take(3)
    }

    private fun orderedPair(a: Long, b: Long): Pair<Long, Long> = if (a < b) a to b else b to a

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

    internal fun representativeCompositeScore(item: SimilarityPhotoInput): Double {
        var score = item.qualityScore.toDouble() * 1.4
        if (item.visualVariant != ImageQualityAnalyzer.VARIANT_CRISP) {
            score -= 28.0
        }
        val pixels = item.widthPx.toLong() * item.heightPx.toLong()
        if (pixels > 0L) {
            // Log-scaled megapixel bonus (~0..28 pts across 0.3MP..48MP)
            score += (ln(pixels.toDouble().coerceAtLeast(1.0)) - 12.0).coerceIn(0.0, 6.0) * 4.5
        }
        if (item.fileSizeBytes > 0L) {
            score += (ln(item.fileSizeBytes.toDouble().coerceAtLeast(1.0)) - 11.0).coerceIn(0.0, 6.0) * 1.5
        }
        if (item.hasLocation) score += 8.0
        if (item.mediaSubtype == MediaSubtype.CAMERA.name) score += 5.0
        if (item.mediaSubtype == MediaSubtype.CHAT_SAVE.name || item.mediaSubtype == MediaSubtype.DOWNLOAD.name) {
            score -= 6.0
        }
        return score
    }

    private fun compareRepresentativePriority(a: SimilarityPhotoInput, b: SimilarityPhotoInput): Int {
        if (a.isFavorite != b.isFavorite) return if (a.isFavorite) -1 else 1
        if (a.isBestInStack != b.isBestInStack) return if (a.isBestInStack) -1 else 1
        if (a.isKept != b.isKept) return if (a.isKept) -1 else 1
        val scoreCmp = representativeCompositeScore(b).compareTo(representativeCompositeScore(a))
        if (scoreCmp != 0) return scoreCmp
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
