package com.example.data.subjectcluster

import android.graphics.Bitmap
import com.example.data.FlipYearDao
import com.example.data.PhotoItemEntity
import com.example.data.SubjectClusterEntity
import com.example.data.SubjectClusterMemberEntity
import com.example.data.SubjectKind
import com.example.data.smarttag.SmartCategory
import com.example.data.smarttag.SmartTagHeuristics
import com.example.data.smarttag.smartCategories
import com.example.data.smarttag.decodeEmbeddingFp16
import com.example.data.smarttag.encodeEmbeddingFp16
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Incremental people/pet clustering over detected subject candidates.
 * People use the bundled MobileFaceNet recognition embedding; pets use the existing
 * CLIP crop embedding as a lower-precision visual-similarity approximation.
 */
internal object SubjectClusteringConcurrency {
    val mutationLock = Mutex()
}

class SubjectClusteringPipeline(
    private val dao: FlipYearDao,
    private val decodeBitmap: suspend (PhotoItemEntity) -> Bitmap?,
    private val embedSubject: suspend (Bitmap) -> FloatArray?,
    private val detectPersons: (Bitmap) -> List<MobileFaceEmbedder.FaceEmbedding> = { emptyList() },
    private val ensureEmbeddingModelReady: suspend () -> Boolean = { true },
    private val encodeCentroid: (ByteArray) -> ByteArray = { it },
    private val decodeCentroid: (ByteArray) -> ByteArray = { it }
) {
    private data class ClusterState(
        val row: SubjectClusterEntity,
        // Running sum of member embeddings. Cosine similarity is scale-invariant, and
        // keeping the sum preserves equal weighting as members are added.
        val centroid: FloatArray
    )

    private data class Candidate(
        val kind: SubjectKind,
        val faceIndex: Int,
        val bitmap: Bitmap?,
        val embedding: FloatArray? = null
    )

    data class Progress(val processed: Int = 0, val total: Int = 0, val isRunning: Boolean = false)

    suspend fun runPending(
        includeDevice: Boolean = true,
        shouldContinue: () -> Boolean = { true },
        onProgress: suspend (Progress) -> Unit = {}
    ): Int = withContext(Dispatchers.IO) {
        SubjectClusteringConcurrency.mutationLock.withLock {
            dao.pruneInvalidSubjectClusteringData()
            val storedClusters = dao.getSubjectClusters()
            val clusters = storedClusters.mapNotNull { row ->
                runCatching {
                    val centroid = decodeEmbeddingFp16(decodeCentroid(row.centroidFp16))
                    if (centroid.isNotEmpty()) ClusterState(row, centroid) else null
                }.getOrNull()
            }.toMutableList()
            if (clusters.size != storedClusters.size) {
                dao.clearSubjectClusteringData()
                clusters.clear()
            }
            val total = dao.countPendingSubjectPhotos(SmartTagHeuristics.CONTENT_LABEL_VERSION, SUBJECT_INDEX_VERSION, includeDevice)
            if (total == 0) {
                onProgress(Progress())
                return@withLock 0
            }
            if (!ensureEmbeddingModelReady()) {
                // Pet embeddings depend on the downloadable CLIP vision model. Do not mark mixed
                // person/pet photos as scanned while that model is unavailable.
                onProgress(Progress(total = total, isRunning = false))
                return@withLock 0
            }
            onProgress(Progress(total = total, isRunning = true))
            var processed = 0
            var afterId = 0L
            while (processed < total) {
                currentCoroutineContext().ensureActive()
                if (!shouldContinue()) break
                val batch = dao.getPendingSubjectPhotosAfter(
                    SmartTagHeuristics.CONTENT_LABEL_VERSION,
                    SUBJECT_INDEX_VERSION,
                    afterId,
                    BATCH_SIZE,
                    includeDevice
                )
                if (batch.isEmpty()) break
                for (photo in batch) {
                    currentCoroutineContext().ensureActive()
                    afterId = photo.id
                    if (!shouldContinue()) break
                    if (processPhoto(photo, clusters)) processed++
                    onProgress(Progress(processed, total, isRunning = true))
                }
            }
            dao.deleteEmptySubjectClusters()
            onProgress(Progress(processed, total, isRunning = false))
            processed
        }
    }

    private suspend fun processPhoto(photo: PhotoItemEntity, clusters: MutableList<ClusterState>): Boolean {
        val kinds = photoKinds(photo)
        val memberships = ArrayList<SubjectClusterMemberEntity>()
        val touched = LinkedHashMap<Long, SubjectClusterEntity>()
        if (kinds.isNotEmpty()) {
            val bitmap = decodeBitmap(photo) ?: return false
            val candidates = subjectCandidates(bitmap, kinds)
            var encodedCandidates = 0
            for ((index, candidate) in candidates.withIndex()) {
                val embedding = candidate.embedding ?: candidate.bitmap?.let { embedSubject(it) } ?: continue
                encodedCandidates++
                val state = assignCluster(candidate.kind, embedding, clusters, photo)
                val row = state.row
                val score = cosine(embedding, state.centroid)
                val alreadyCounted = memberships.any { it.clusterId == row.id }
                memberships.removeAll { it.clusterId == row.id }
                memberships.add(
                    SubjectClusterMemberEntity(
                        clusterId = row.id,
                        photoId = photo.id,
                        score = score,
                        faceIndex = candidate.faceIndex.takeIf { it >= 0 } ?: index,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
                if (!alreadyCounted) {
                    val newCount = row.itemCount + 1
                    for (i in embedding.indices) {
                        state.centroid[i] += embedding[i]
                    }
                    val updated = row.copy(
                        centroidFp16 = encodeCentroid(encodeEmbeddingFp16(state.centroid)),
                        coverPhotoId = row.coverPhotoId ?: photo.id,
                        itemCount = newCount,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                    clusters[clusters.indexOfFirst { it.row.id == row.id }] = ClusterState(updated, state.centroid)
                    touched[row.id] = updated
                }
            }
            if (candidates.isNotEmpty() && encodedCandidates == 0) return false
        }
        dao.commitSubjectPhotoIndexing(
            photoId = photo.id,
            subjectVersion = SUBJECT_INDEX_VERSION,
            scannedAtMillis = System.currentTimeMillis(),
            memberships = memberships,
            clusters = touched.values.toList()
        )
        return true
    }

    private suspend fun assignCluster(
        kind: SubjectKind,
        embedding: FloatArray,
        clusters: MutableList<ClusterState>,
        photo: PhotoItemEntity
    ): ClusterState {
        val threshold = if (kind == SubjectKind.PERSON) PERSON_THRESHOLD else PET_THRESHOLD
        var best: ClusterState? = null
        var bestScore = -1f
        for (cluster in clusters) {
            if (cluster.row.kind != kind.name) continue
            val score = cosine(embedding, cluster.centroid)
            if (score > bestScore) {
                bestScore = score
                best = cluster
            }
        }
        if (best != null && bestScore >= threshold) return best
        val now = System.currentTimeMillis()
        val initial = FloatArray(embedding.size)
        val row = SubjectClusterEntity(
            kind = kind.name,
            centroidFp16 = encodeCentroid(encodeEmbeddingFp16(initial)),
            coverPhotoId = photo.id,
            itemCount = 0,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        val id = dao.insertSubjectCluster(row)
        val state = ClusterState(row.copy(id = id), initial)
        clusters.add(state)
        return state
    }

    private fun photoKinds(photo: PhotoItemEntity): Set<SubjectKind> {
        val categories = photo.smartCategories().toSet()
        return buildSet {
            if (SmartCategory.PERSON in categories || SmartCategory.GROUP in categories) add(SubjectKind.PERSON)
            if (SmartCategory.PET in categories) add(SubjectKind.PET)
        }
    }

    private fun subjectCandidates(bitmap: Bitmap, kinds: Set<SubjectKind>): List<Candidate> {
        val result = ArrayList<Candidate>()
        if (SubjectKind.PERSON in kinds) {
            result += detectPersons(bitmap).mapIndexed { index, face ->
                Candidate(SubjectKind.PERSON, index, bitmap = null, embedding = face.embedding)
            }
        }
        if (SubjectKind.PET in kinds) {
            result += Candidate(SubjectKind.PET, -1, centerCrop(bitmap, 0.86f))
        }
        return result
    }

    private fun centerCrop(bitmap: Bitmap, fraction: Float): Bitmap {
        val width = max(1, (bitmap.width * fraction).toInt())
        val height = max(1, (bitmap.height * fraction).toInt())
        val left = ((bitmap.width - width) / 2).coerceAtLeast(0)
        val top = ((bitmap.height - height) / 2).coerceAtLeast(0)
        return Bitmap.createBitmap(bitmap, left, top, min(width, bitmap.width - left), min(height, bitmap.height - top))
    }

    companion object {
        const val SUBJECT_INDEX_VERSION = 1
        private const val BATCH_SIZE = 8
        private const val PERSON_THRESHOLD = 0.50f
        // CLIP crop similarity is scene-sensitive; keep this high so the first pet pass
        // favors precision over merging unrelated animals.
        private const val PET_THRESHOLD = 0.82f

        fun cosine(first: FloatArray, second: FloatArray): Float {
            var dot = 0f
            var firstNorm = 0f
            var secondNorm = 0f
            for (i in 0 until min(first.size, second.size)) {
                dot += first[i] * second[i]
                firstNorm += first[i] * first[i]
                secondNorm += second[i] * second[i]
            }
            val scale = sqrt(firstNorm) * sqrt(secondNorm)
            return if (scale <= 0f) 0f else dot / scale
        }

        fun normalize(value: FloatArray) {
            var norm = 0f
            for (item in value) norm += item * item
            norm = sqrt(norm)
            if (norm <= 0f) return
            for (i in value.indices) value[i] /= norm
        }
    }
}
