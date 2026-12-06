package com.example

import android.Manifest
import android.content.ContentValues
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.FlipYearDatabase
import com.example.data.ImageFormat
import com.example.data.LocalMediaScanner
import com.example.data.MediaType
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.PrivateVaultOperationState
import com.example.data.privatevault.PrivateVaultManager
import com.example.data.privatevault.PrivateVaultSecureOutcome
import com.example.data.privatevault.PrivateVaultRestoreOutcome
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.Q)
class PrivateVaultDeviceTest {
    @Test
    fun securesAndRestoresOwnedImageBytes() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            for (permission in listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)) {
                instrumentation.uiAutomation.grantRuntimePermission(context.packageName, permission)
            }
        } else {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        val scanner = LocalMediaScanner(context)
        val db = Room.inMemoryDatabaseBuilder(context, FlipYearDatabase::class.java).build()
        val dao = db.flipYearDao()
        val manager = PrivateVaultManager(context, dao, scanner)
        val resolver = context.contentResolver
        val imageBytes = ByteArrayOutputStream().use { output ->
            val bitmap = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(0xff3f7fbf.toInt())
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output))
            bitmap.recycle()
            output.toByteArray()
        }
        val originalHash = sha256(imageBytes)
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val uri = requireNotNull(resolver.insert(collection, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "SwipePP-private-${UUID.randomUUID()}.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) put(MediaStore.MediaColumns.IS_PENDING, 1)
        }))
        var encryptedFileName: String? = null
        var restoredUri: String? = null
        try {
            requireNotNull(resolver.openOutputStream(uri, "w")).use { it.write(imageBytes) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                assertEquals(1, resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null))
            }
            val mediaKey = requireNotNull(scanner.publishedImageKey(uri))
            val now = System.currentTimeMillis()
            val instant = Instant.ofEpochMilli(now)
            val utc = java.time.ZoneOffset.UTC
            val photoId = 9_700_000_001L
            dao.insertPhotos(listOf(PhotoItemEntity(
                id = photoId,
                mediaStoreKey = mediaKey,
                mediaType = MediaType.IMAGE.name,
                mimeType = "image/jpeg",
                imageFormat = ImageFormat.JPEG.name,
                year = instant.atZone(utc).year,
                month = instant.atZone(utc).monthValue,
                day = instant.atZone(utc).dayOfMonth,
                takenAtMillis = now,
                fileSizeBytes = imageBytes.size.toLong(),
                widthPx = 24,
                heightPx = 24,
                contentUri = uri.toString(),
                status = PhotoStatus.UNREVIEWED.name,
                isSample = false
            )))
            val inserted = dao.getPhotosByIds(listOf(photoId)).single()

            val secureOutcome = manager.securePhoto(inserted)
            assertTrue(secureOutcome.toString(), secureOutcome is PrivateVaultSecureOutcome.Secured)
            val item = dao.getPrivateVaultItem(photoId)
            assertNotNull(item)
            assertEquals(PrivateVaultOperationState.SECURED.name, item!!.state)
            encryptedFileName = item.encryptedFileName
            val securedPhoto = dao.getPhotosByIds(listOf(photoId)).single()
            assertTrue(securedPhoto.isPrivate)
            assertEquals("privatevault://media/$photoId", securedPhoto.contentUri)
            assertNull(securedPhoto.mediaStoreKey)
            assertEquals(originalHash, item.plainSha256)
            assertEquals(originalHash, manager.fileStore.openInputStream(item.encryptedFileName).use { sha256(it) })

            val restoreOutcome = manager.restorePhoto(securedPhoto)
            assertTrue(restoreOutcome.toString(), restoreOutcome is PrivateVaultRestoreOutcome.Restored)
            assertNull(dao.getPrivateVaultItem(photoId))
            val restored = dao.getPhotosByIds(listOf(photoId)).single()
            assertTrue(!restored.isPrivate)
            assertTrue(restored.contentUri?.startsWith("content://media/") == true)
            assertNotNull(restored.mediaStoreKey)
            restoredUri = restored.contentUri
            assertEquals(originalHash, resolver.openInputStream(android.net.Uri.parse(restoredUri))!!.use { sha256(it) })
        } finally {
            encryptedFileName?.let { manager.fileStore.delete(it) }
            restoredUri?.let { runCatching { resolver.delete(android.net.Uri.parse(it), null, null) } }
            runCatching { resolver.delete(uri, null, null) }
            db.close()
        }
        Unit
    }

    private fun sha256(input: java.io.InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        input.copyTo(object : java.io.OutputStream() {
            override fun write(byte: Int) = digest.update(byte.toByte())
            override fun write(bytes: ByteArray, offset: Int, length: Int) = digest.update(bytes, offset, length)
        })
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
