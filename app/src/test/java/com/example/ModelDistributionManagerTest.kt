package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.modeldist.ModelAsset
import com.example.data.modeldist.ModelDistributionManager
import com.example.data.modeldist.ModelTransferResponse
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.security.MessageDigest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ModelDistributionManagerTest {

    @Test
    fun interruptedDownloadResumesAndPublishesOnlyAfterChecksum() = runTest {
        val bytes = ByteArray(128 * 1024) { (it * 31 % 251).toByte() }
        val half = bytes.size / 2
        val asset = asset(bytes)
        val ranges = mutableListOf<Long>()
        var calls = 0
        val manager = ModelDistributionManager(ApplicationProvider.getApplicationContext()) { _, resumeFrom ->
            calls++
            ranges += resumeFrom
            if (calls == 1) {
                ModelTransferResponse(
                    statusCode = HttpURLConnection.HTTP_OK,
                    contentLength = bytes.size.toLong(),
                    inputStream = ByteArrayInputStream(bytes, 0, half)
                )
            } else {
                ModelTransferResponse(
                    statusCode = HttpURLConnection.HTTP_PARTIAL,
                    contentLength = (bytes.size - resumeFrom).toLong(),
                    inputStream = ByteArrayInputStream(bytes, resumeFrom.toInt(), bytes.size - resumeFrom.toInt())
                )
            }
        }

        assertFails { manager.ensureInstalled(asset) }
        val installed = manager.ensureInstalled(asset)

        assertEquals(listOf(0L, half.toLong()), ranges)
        assertTrue(installed.isFile)
        assertArrayEquals(bytes, installed.readBytes())
    }

    @Test
    fun checksumMismatchDoesNotPublishModel() = runTest {
        val bytes = ByteArray(32 * 1024) { 7 }
        val asset = asset(bytes).copy(sha256Hex = "0".repeat(64))
        val manager = ModelDistributionManager(ApplicationProvider.getApplicationContext()) { _, _ ->
            ModelTransferResponse(
                statusCode = HttpURLConnection.HTTP_OK,
                contentLength = bytes.size.toLong(),
                inputStream = ByteArrayInputStream(bytes)
            )
        }

        assertFails { manager.ensureInstalled(asset) }
        assertEquals(null, manager.installedFileOrNull(asset))
    }


    @Test
    fun verifiedLegacyBundledCopyIsMigratedWithoutNetwork() = runTest {
        val bytes = ByteArray(24 * 1024) { (it * 17 % 253).toByte() }
        val asset = asset(bytes).copy(id = "test-legacy-model-v1", fileName = "legacy-model.bin")
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val legacyDir = java.io.File(context.noBackupFilesDir, "onnx_models").apply { mkdirs() }
        val legacy = java.io.File(legacyDir, asset.fileName)
        legacy.writeBytes(bytes)
        val manager = ModelDistributionManager(context) { _, _ ->
            throw AssertionError("network must not be used for a verified legacy copy")
        }

        val installed = manager.ensureInstalled(asset)

        assertArrayEquals(bytes, installed.readBytes())
        assertEquals(false, legacy.exists())
    }

    private suspend fun assertFails(block: suspend () -> Unit) {
        try {
            block()
        } catch (_: Exception) {
            return
        }
        throw AssertionError("Expected operation to fail")
    }

    private fun asset(bytes: ByteArray): ModelAsset {
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        return ModelAsset(
            id = "test-model-v1",
            fileName = "test-model.bin",
            sizeBytes = bytes.size.toLong(),
            sha256Hex = hash,
            downloadUrls = listOf("https://example.test/model.bin")
        )
    }
}
