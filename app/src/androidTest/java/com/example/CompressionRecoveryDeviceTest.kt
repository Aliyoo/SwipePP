package com.example

import android.content.ContentResolver
import android.content.ContentValues
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.media.MediaMetadataRetriever
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.BatchMediaEditor
import com.example.data.CompressionPreset
import com.example.data.CompressionRecovery
import com.example.data.CompressionRecoveryOutcome
import com.example.data.FlipYearDatabase
import com.example.data.MediaOperationJournalEntity
import com.example.data.MediaOperationStage
import com.example.data.MediaStoreCompressionArtifacts
import com.example.data.MediaType
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.Q)
class CompressionRecoveryDeviceTest {

    @Test
    fun interruptedPendingCopyIsRemovedWithoutTouchingTheOriginal() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val opId = UUID.randomUUID().toString()
        val sourceName = "SwipePP-source-$opId.jpg"
        val targetName = "SwipePP-recovery_cmp_$opId.jpg"
        val sourceUri = syntheticImage(resolver, collection, sourceName, publish = true)
        var cleanupTarget: Uri? = null
        try {
            val targetUri = syntheticImage(resolver, collection, targetName, publish = false)
            cleanupTarget = targetUri
            val sourceBytes = requireNotNull(resolver.openInputStream(sourceUri)).use { it.readBytes() }
            val db = Room.inMemoryDatabaseBuilder(context, FlipYearDatabase::class.java).build()
            try {
                val recovery = CompressionRecovery(db.flipYearDao(), MediaStoreCompressionArtifacts(context))
                val now = System.currentTimeMillis()
                val entry = MediaOperationJournalEntity(
                    operationId = opId,
                    operationType = "COMPRESSION",
                    sourcePhotoId = 1L,
                    sourceContentUri = sourceUri.toString(),
                    targetDisplayName = targetName,
                    targetContentUri = targetUri.toString(),
                    stage = MediaOperationStage.TARGET_CREATED.name,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    lastError = null
                )
                assertEquals(CompressionRecoveryOutcome.UNVERIFIED, recovery.inspect(entry.copy(
                    targetContentUri = sourceUri.toString()
                )))
                assertEquals(CompressionRecoveryOutcome.REMOVED, recovery.inspect(entry))
                assertEquals(CompressionRecoveryOutcome.MISSING, recovery.inspect(entry))
            } finally {
                db.close()
            }
            val survivingBytes = requireNotNull(resolver.openInputStream(sourceUri)).use { it.readBytes() }
            assertTrue(sourceBytes.contentEquals(survivingBytes))
        } finally {
            cleanupTarget?.let { runCatching { resolver.delete(it, null, null) } }
            runCatching { resolver.delete(sourceUri, null, null) }
        }
        Unit
    }

    @Test
    fun interruptedPendingVideoCopyIsRemovedWithoutTouchingTheOriginal() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val opId = UUID.randomUUID().toString()
        val sourceName = "SwipePP-video-source-$opId.mp4"
        val targetName = "SwipePP-video_vcmp_$opId.mp4"
        val sourceUri = syntheticVideo(resolver, collection, sourceName)
        var cleanupTarget: Uri? = null
        try {
            val targetUri = syntheticVideo(resolver, collection, targetName, publish = false)
            cleanupTarget = targetUri
            val db = Room.inMemoryDatabaseBuilder(context, FlipYearDatabase::class.java).build()
            try {
                val recovery = CompressionRecovery(db.flipYearDao(), MediaStoreCompressionArtifacts(context))
                val now = System.currentTimeMillis()
                val entry = MediaOperationJournalEntity(
                    operationId = opId,
                    operationType = "VIDEO_COMPRESSION",
                    sourcePhotoId = 1L,
                    sourceContentUri = sourceUri.toString(),
                    targetDisplayName = targetName,
                    targetContentUri = targetUri.toString(),
                    stage = MediaOperationStage.TARGET_CREATED.name,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    lastError = null
                )
                assertEquals(CompressionRecoveryOutcome.REMOVED, recovery.inspect(entry))
                assertEquals(CompressionRecoveryOutcome.MISSING, recovery.inspect(entry))
            } finally {
                db.close()
            }
            assertTrue(probeVideo(resolver, sourceUri).durationMs > 0L)
        } finally {
            cleanupTarget?.let { runCatching { resolver.delete(it, null, null) } }
            runCatching { resolver.delete(sourceUri, null, null) }
        }
        Unit
    }

    @Test
    fun deviceVideoCompressesToVerifiedSmallerMp4Copy() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val opId = UUID.randomUUID().toString()
        val sourceName = "SwipePP-video-source-$opId.mp4"
        val sourceUri = syntheticVideo(resolver, collection, sourceName)
        var compressedUri: Uri? = null
        try {
            val info = probeVideo(resolver, sourceUri)
            val sourceBytes = requireNotNull(resolver.openInputStream(sourceUri)).use { it.readBytes().size.toLong() }
            val source = PhotoItemEntity(
                id = 91L,
                mediaStoreKey = "vid_91",
                mediaType = MediaType.VIDEO.name,
                durationMs = info.durationMs,
                mimeType = "video/mp4",
                year = 2026,
                month = 12,
                day = 6,
                takenAtMillis = System.currentTimeMillis(),
                fileSizeBytes = sourceBytes,
                widthPx = info.width,
                heightPx = info.height,
                contentUri = sourceUri.toString(),
                status = PhotoStatus.KEPT.name,
                bucketName = "SwipePPRegression",
                isSample = false
            )
            val result = BatchMediaEditor(context).compressPhotosWithJournal(
                listOf(source), CompressionPreset.BALANCED, null
            ) { _, _, _ -> }
            assertEquals(0, result.failedCount)
            assertEquals(0, result.skippedAlreadyOptimalCount)
            val update = result.compressedUpdates.single()
            val copy = requireNotNull(update.newCompressedPhoto)
            compressedUri = Uri.parse(copy.contentUri)
            assertTrue(copy.fileSizeBytes < sourceBytes * 96 / 100)
            assertEquals("video/mp4", copy.mimeType)
            assertTrue(copy.durationMs in 900L..1_600L)
            val outputBytes = requireNotNull(resolver.openInputStream(compressedUri!!)).use { it.readBytes() }
            assertEquals(copy.fileSizeBytes, outputBytes.size.toLong())
        } finally {
            compressedUri?.let { runCatching { resolver.delete(it, null, null) } }
            runCatching { resolver.delete(sourceUri, null, null) }
        }
        Unit
    }

    private fun syntheticImage(
        resolver: ContentResolver,
        collection: Uri,
        name: String,
        publish: Boolean
    ): Uri {
        val uri = requireNotNull(resolver.insert(collection, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/SwipePPRegression/")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }))
        try {
            val fixture = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            try {
                requireNotNull(resolver.openOutputStream(uri)).use {
                    check(fixture.compress(Bitmap.CompressFormat.JPEG, 90, it))
                }
            } finally {
                fixture.recycle()
            }
            if (publish) assertEquals(1, resolver.update(uri, ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }, null, null))
            return uri
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }
    private data class DeviceVideoInfo(val width: Int, val height: Int, val durationMs: Long)

    private fun probeVideo(resolver: ContentResolver, uri: Uri): DeviceVideoInfo {
        val retriever = MediaMetadataRetriever()
        try {
            val fd = requireNotNull(resolver.openFileDescriptor(uri, "r"))
            fd.use { retriever.setDataSource(it.fileDescriptor) }
            return DeviceVideoInfo(
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0,
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0,
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            )
        } finally {
            retriever.release()
        }
    }

    private fun syntheticVideo(resolver: ContentResolver, collection: Uri, name: String, publish: Boolean = true): Uri {
        val uri = requireNotNull(resolver.insert(collection, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/SwipePPRegression/")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }))
        try {
            InstrumentationRegistry.getInstrumentation().context.assets.open("video_compression_fixture.mp4").use { input ->
                requireNotNull(resolver.openOutputStream(uri)).use { output -> input.copyTo(output) }
            }
            if (publish) assertEquals(1, resolver.update(uri, ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }, null, null))
            return uri
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

}
