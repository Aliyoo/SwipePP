package com.example

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.FlipYearDatabase
import com.example.data.PhotoItemEntity
import com.example.data.subjectcluster.MobileFaceEmbedder
import com.example.data.subjectcluster.SubjectClusteringPipeline
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SubjectClusteringPipelineTest {
    private lateinit var database: FlipYearDatabase

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            FlipYearDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun similarPetSubjectsShareOneClusterAndCountUniquePhotos() = runTest {
        insertPetPhoto(1)
        insertPetPhoto(2)
        val pipeline = pipeline(redPhotoIds = setOf(1L, 2L))

        assertEquals(2, pipeline.runPending(includeDevice = false))

        val dao = database.flipYearDao()
        val clusters = dao.getSubjectClusters()
        assertEquals(1, clusters.size)
        assertEquals("PET", clusters.single().kind)
        assertEquals(2, clusters.single().itemCount)
        assertEquals(2, dao.getSubjectMembersForCluster(clusters.single().id).size)
    }

    @Test
    fun dissimilarPetSubjectsCreateSeparateClusters() = runTest {
        insertPetPhoto(1)
        insertPetPhoto(2)
        val pipeline = pipeline(redPhotoIds = setOf(1L))

        assertEquals(2, pipeline.runPending(includeDevice = false))

        val clusters = database.flipYearDao().getSubjectClusters()
        assertEquals(2, clusters.size)
        assertTrue(clusters.all { it.itemCount == 1 })
    }

    @Test
    fun nonSubjectPhotoIsOutsideIncrementalClusteringScope() = runTest {
        insertPetPhoto(1, labels = "FOOD")
        val pipeline = pipeline(redPhotoIds = setOf(1L))

        assertEquals(0, pipeline.runPending(includeDevice = false))

        val dao = database.flipYearDao()
        assertEquals(emptyList<Any>(), dao.getSubjectClusters())
        assertEquals(0, dao.countPendingSubjectPhotos(8, SubjectClusteringPipeline.SUBJECT_INDEX_VERSION, includeDevice = false))
    }

    @Test
    fun multipleMatchingFacesInOnePhotoCountAsOneClusterMember() = runTest {
        insertPetPhoto(1, labels = "PERSON")
        val embedding = FloatArray(MobileFaceEmbedder.EMBEDDING_DIM) { if (it == 0) 1f else 0f }
        val pipeline = SubjectClusteringPipeline(
            dao = database.flipYearDao(),
            decodeBitmap = { Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888) },
            embedSubject = { embedding },
            detectPersons = {
                listOf(
                    MobileFaceEmbedder.FaceEmbedding(embedding.copyOf(), 0.99f, RectF()),
                    MobileFaceEmbedder.FaceEmbedding(embedding.copyOf(), 0.98f, RectF())
                )
            }
        )

        assertEquals(1, pipeline.runPending(includeDevice = false))

        val dao = database.flipYearDao()
        val cluster = dao.getSubjectClusters().single()
        assertEquals("PERSON", cluster.kind)
        assertEquals(1, cluster.itemCount)
        assertEquals(1, dao.getSubjectMembersForCluster(cluster.id).size)
    }

    @Test
    fun clusterVectorKeepsEqualWeightEmbeddingSum() = runTest {
        insertPetPhoto(1)
        insertPetPhoto(2)
        val pipeline = pipeline(redPhotoIds = setOf(1L, 2L))

        assertEquals(2, pipeline.runPending(includeDevice = false))

        val vector = com.example.data.smarttag.decodeEmbeddingFp16(database.flipYearDao().getSubjectClusters().single().centroidFp16)
        assertTrue(vector[0] > 1.5f)
    }

    @Test
    fun purgedPhotoMembershipIsPrunedEvenWhenNoPhotosArePending() = runTest {
        insertPetPhoto(1)
        val pipeline = pipeline(redPhotoIds = setOf(1L))
        assertEquals(1, pipeline.runPending(includeDevice = false))
        assertEquals(1, database.flipYearDao().getSubjectClusters().size)

        database.openHelper.writableDatabase.execSQL("UPDATE photos SET status = 'PURGED' WHERE id = 1")

        assertEquals(0, pipeline.runPending(includeDevice = false))
        assertEquals(emptyList<Any>(), database.flipYearDao().getSubjectClusters())

        database.openHelper.writableDatabase.execSQL("UPDATE photos SET status = 'KEPT' WHERE id = 1")
        assertEquals(1, database.flipYearDao().countPendingSubjectPhotos(8, SubjectClusteringPipeline.SUBJECT_INDEX_VERSION, includeDevice = false))
        assertEquals(1, pipeline.runPending(includeDevice = false))
        assertEquals(1, database.flipYearDao().getSubjectClusters().size)
    }

    @Test
    fun securingPhotoIntoPrivateVaultClearsDerivedSubjectClusters() = runTest {
        insertPetPhoto(1)
        val pipeline = pipeline(redPhotoIds = setOf(1L))
        assertEquals(1, pipeline.runPending(includeDevice = false))
        val dao = database.flipYearDao()
        val originalUri = "content://media/external/images/media/1"
        dao.insertPhotos(
            listOf(
                PhotoItemEntity(
                    id = 99,
                    mediaStoreKey = "device|99",
                    year = 2024,
                    month = 1,
                    day = 1,
                    takenAtMillis = 99,
                    fileSizeBytes = 100,
                    widthPx = 200,
                    heightPx = 200,
                    contentUri = originalUri,
                    status = "KEPT",
                    isSample = false
                )
            )
        )

        dao.commitPrivateSecuredPhoto(99, originalUri, "privatevault://media/99")

        assertEquals(emptyList<Any>(), dao.getSubjectClusters())
        assertEquals(1, dao.countPendingSubjectPhotos(8, SubjectClusteringPipeline.SUBJECT_INDEX_VERSION, includeDevice = false))
    }


    @Test
    fun unavailableEmbeddingModelLeavesMixedSubjectPhotosPending() = runTest {
        insertPetPhoto(1, labels = "PERSON,PET")
        val pipeline = pipeline(redPhotoIds = setOf(1L), embeddingModelReady = false)

        assertEquals(0, pipeline.runPending(includeDevice = false))

        assertEquals(emptyList<Any>(), database.flipYearDao().getSubjectClusters())
        assertEquals(1, database.flipYearDao().countPendingSubjectPhotos(8, SubjectClusteringPipeline.SUBJECT_INDEX_VERSION, includeDevice = false))
    }


    @Test
    fun unavailableEmbeddingModelStillAllowsPersonOnlyClustering() = runTest {
        insertPetPhoto(1, labels = "PERSON")
        val embedding = FloatArray(MobileFaceEmbedder.EMBEDDING_DIM) { if (it == 0) 1f else 0f }
        val pipeline = SubjectClusteringPipeline(
            dao = database.flipYearDao(),
            decodeBitmap = { Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888) },
            embedSubject = { embedding },
            detectPersons = { listOf(MobileFaceEmbedder.FaceEmbedding(embedding.copyOf(), 0.99f, RectF())) },
            ensureEmbeddingModelReady = { false }
        )

        assertEquals(1, pipeline.runPending(includeDevice = false))

        val cluster = database.flipYearDao().getSubjectClusters().single()
        assertEquals("PERSON", cluster.kind)
        assertEquals(1, cluster.itemCount)
    }

    private suspend fun insertPetPhoto(id: Long, labels: String = "PET") {
        database.flipYearDao().insertPhotos(
            listOf(
                PhotoItemEntity(
                    id = id,
                    mediaStoreKey = "sample|$id",
                    year = 2024,
                    month = 1,
                    day = 1,
                    takenAtMillis = id,
                    fileSizeBytes = 100,
                    widthPx = 200,
                    heightPx = 200,
                    drawableName = "sample_pet_$id",
                    status = "KEPT",
                    isSample = true,
                    contentLabelVersion = 8,
                    contentLabels = labels
                )
            )
        )
    }

    private fun pipeline(redPhotoIds: Set<Long>, embeddingModelReady: Boolean = true): SubjectClusteringPipeline {
        val bitmaps = database.flipYearDao().let { _ ->
            mutableMapOf<Long, Bitmap>()
        }
        return SubjectClusteringPipeline(
            dao = database.flipYearDao(),
            decodeBitmap = { photo ->
                bitmaps.getOrPut(photo.id) {
                    val color = if (photo.id in redPhotoIds) Color.RED else Color.BLUE
                    Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
                }
            },
            embedSubject = { bitmap ->
                val pixel = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
                val vector = FloatArray(1024)
                if (Color.red(pixel) > Color.blue(pixel)) vector[0] = 1f else vector[1] = 1f
                vector
            },
            ensureEmbeddingModelReady = { embeddingModelReady }
        )
    }
}
