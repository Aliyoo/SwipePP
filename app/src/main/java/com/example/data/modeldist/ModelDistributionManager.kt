package com.example.data.modeldist

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.FilterInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Versioned downloadable model artifact. [id] must change whenever bytes or compatibility change. */
data class ModelAsset(
    val id: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256Hex: String,
    val downloadUrls: List<String>
)

enum class ModelDownloadPhase { DOWNLOADING, VERIFYING, READY, FAILED }

data class ModelDownloadStatus(
    val modelId: String,
    val phase: ModelDownloadPhase,
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    val error: String? = null
) {
    val progress: Float
        get() = if (totalBytes <= 0L) 0f else downloadedBytes.toFloat() / totalBytes.toFloat()
}

data class ModelTransferResponse(
    val statusCode: Int,
    val contentLength: Long,
    val inputStream: InputStream,
    val redirectLocation: String? = null
)

/**
 * Small replaceable transport/manifest layer for on-demand AI models. The current mirror is a
 * public GitHub Release, but assets are addressed through [ModelAsset.downloadUrls] so a CDN or
 * store-native distribution can be inserted without changing inference code.
 */
class ModelDistributionManager(
    context: Context,
    private val openTransfer: (url: String, resumeFrom: Long) -> ModelTransferResponse = ::openHttpTransfer
) {
    private val noBackupDir = context.applicationContext.noBackupFilesDir
    private val rootDir = File(noBackupDir, "model_store")

    fun fileFor(asset: ModelAsset): File = File(File(rootDir, asset.id), asset.fileName)

    /** Fast local presence check; integrity is verified when the file is installed. */
    fun installedFileOrNull(asset: ModelAsset): File? {
        val file = fileFor(asset)
        return file.takeIf { it.isFile && it.length() == asset.sizeBytes }
    }

    suspend fun ensureInstalled(asset: ModelAsset): File {
        val mutex = modelLocks.computeIfAbsent(asset.id) { Mutex() }
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                installedVerifiedFile(asset)?.let { return@withContext it }
                migrateLegacyInstall(asset)?.let { return@withContext it }
                downloadVerified(asset)
            }
        }
    }

    suspend fun delete(asset: ModelAsset) {
        val mutex = modelLocks.computeIfAbsent(asset.id) { Mutex() }
        mutex.withLock {
            withContext(Dispatchers.IO) {
                val file = fileFor(asset)
                file.delete()
                File(file.parentFile, file.name + ".part").delete()
                mutableStatuses.value = mutableStatuses.value - asset.id
            }
        }
    }

    suspend fun deleteCnClipModels() {
        delete(CN_CLIP_VISION)
        delete(CN_CLIP_TEXT)
        withContext(Dispatchers.IO) {
            val legacyDir = File(noBackupDir, "onnx_models")
            File(legacyDir, CN_CLIP_VISION.fileName).delete()
            File(legacyDir, CN_CLIP_TEXT.fileName).delete()
            legacyDir.takeIf { it.isDirectory && it.listFiles()?.isEmpty() == true }?.delete()
        }
    }

    private fun migrateLegacyInstall(asset: ModelAsset): File? {
        val legacy = File(File(noBackupDir, "onnx_models"), asset.fileName)
        if (!legacy.isFile || legacy.length() != asset.sizeBytes) return null
        if (!sha256Hex(legacy).equals(asset.sha256Hex, ignoreCase = true)) {
            legacy.delete()
            return null
        }
        val out = fileFor(asset)
        out.parentFile?.mkdirs()
        if (legacy.renameTo(out)) {
            legacy.parentFile?.takeIf { it.listFiles()?.isEmpty() == true }?.delete()
            updateStatus(asset, ModelDownloadPhase.READY, asset.sizeBytes, null)
            return out
        }
        return null
    }

    private fun installedVerifiedFile(asset: ModelAsset): File? {
        val file = installedFileOrNull(asset) ?: return null
        if (!sha256Hex(file).equals(asset.sha256Hex, ignoreCase = true)) {
            file.delete()
            return null
        }
        updateStatus(asset, ModelDownloadPhase.READY, asset.sizeBytes, null)
        return file
    }

    private suspend fun downloadVerified(asset: ModelAsset): File {
        val out = fileFor(asset)
        val dir = out.parentFile ?: throw IOException("Invalid model directory")
        dir.mkdirs()
        val part = File(dir, out.name + ".part")
        if (part.isFile && part.length() > asset.sizeBytes) part.delete()
        if (out.isFile && out.length() != asset.sizeBytes) out.delete()

        var lastFailure: Exception? = null
        for (url in asset.downloadUrls) {
            try {
                downloadFrom(url, asset, part)
                updateStatus(asset, ModelDownloadPhase.VERIFYING, asset.sizeBytes, null)
                val actualHash = sha256Hex(part)
                if (!actualHash.equals(asset.sha256Hex, ignoreCase = true)) {
                    throw IOException("Model checksum mismatch")
                }
                if (out.exists() && !out.delete()) throw IOException("Unable to replace stale model file")
                if (!part.renameTo(out)) throw IOException("Unable to publish downloaded model")
                updateStatus(asset, ModelDownloadPhase.READY, asset.sizeBytes, null)
                return out
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastFailure = e as? IOException ?: IOException(e)
                if (part.isFile && part.length() >= asset.sizeBytes) part.delete()
            }
        }
        val message = lastFailure?.message ?: "Model download failed"
        updateStatus(asset, ModelDownloadPhase.FAILED, part.takeIf { it.isFile }?.length() ?: 0L, message)
        throw IOException(message, lastFailure)
    }

    private suspend fun downloadFrom(url: String, asset: ModelAsset, part: File) {
        while (true) {
            currentCoroutineContext().ensureActive()
            val resumeFrom = if (part.isFile) part.length() else 0L
            if (resumeFrom == asset.sizeBytes) return
            if (resumeFrom > asset.sizeBytes) {
                part.delete()
                continue
            }
            val response = openTransfer(url, resumeFrom)
            response.inputStream.use { input ->
                val append = resumeFrom > 0L && response.statusCode == HttpURLConnection.HTTP_PARTIAL
                if (resumeFrom > 0L && response.statusCode == HttpURLConnection.HTTP_OK) {
                    // The mirror ignored Range; restart this attempt rather than corrupting the file.
                    part.delete()
                }
                FileOutputStream(part, append).use { output ->
                    val buffer = ByteArray(256 * 1024)
                    var downloaded = if (append) resumeFrom else 0L
                    var lastReported = -1L
                    updateStatus(asset, ModelDownloadPhase.DOWNLOADING, downloaded, null)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read > 0) {
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (downloaded - lastReported >= 1024 * 1024 || downloaded == asset.sizeBytes) {
                                updateStatus(asset, ModelDownloadPhase.DOWNLOADING, downloaded, null)
                                lastReported = downloaded
                            }
                            if (downloaded > asset.sizeBytes) throw IOException("Model larger than manifest")
                        }
                    }
                    output.fd.sync()
                    if (downloaded != asset.sizeBytes) throw IOException("Model download truncated")
                }
            }
            return
        }
    }

    private fun updateStatus(asset: ModelAsset, phase: ModelDownloadPhase, bytes: Long, error: String?) {
        mutableStatuses.value = mutableStatuses.value + (asset.id to ModelDownloadStatus(
            modelId = asset.id,
            phase = phase,
            downloadedBytes = bytes.coerceAtMost(asset.sizeBytes),
            totalBytes = asset.sizeBytes,
            error = error
        ))
    }

    companion object {
        private const val RELEASE_BASE = "https://github.com/Aliyoo/SwipePP/releases/download/models-v1"

        val CN_CLIP_VISION = ModelAsset(
            id = "cnclip-vision-rn50-w8-v1",
            fileName = "cnclip_vision_w8.onnx",
            sizeBytes = 51_466_107L,
            sha256Hex = "ab4a9f8eb772ae8f4505ee4e7f5171b46ae54d3ce08555a765b1745a7b867dd0",
            downloadUrls = listOf("$RELEASE_BASE/cnclip_vision_w8.onnx")
        )

        val CN_CLIP_TEXT = ModelAsset(
            id = "cnclip-text-int8-v1",
            fileName = "cnclip_text_int8.onnx",
            sizeBytes = 39_178_749L,
            sha256Hex = "c9f329954145e33c0046439efa3dd04824feeea2c0330429e4470b33734d0cb4",
            downloadUrls = listOf("$RELEASE_BASE/cnclip_text_int8.onnx")
        )

        private val modelLocks = ConcurrentHashMap<String, Mutex>()
        private val mutableStatuses = MutableStateFlow<Map<String, ModelDownloadStatus>>(emptyMap())
        val downloadStatuses: StateFlow<Map<String, ModelDownloadStatus>> = mutableStatuses

        private fun sha256Hex(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered(256 * 1024).use { input ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read > 0) digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        private fun openHttpTransfer(initialUrl: String, resumeFrom: Long): ModelTransferResponse {
            var current = initialUrl
            repeat(6) {
                val connection = (URL(current).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = false
                    setRequestProperty("Accept-Encoding", "identity")
                    setRequestProperty("User-Agent", "SwipePP-model-downloader")
                    if (resumeFrom > 0L) setRequestProperty("Range", "bytes=$resumeFrom-")
                }
                try {
                    val code = connection.responseCode
                    if (code in 300..399) {
                        val location = connection.getHeaderField("Location")
                            ?: throw IOException("Model redirect missing location")
                        current = URL(URL(current), location).toString()
                        connection.disconnect()
                        return@repeat
                    }
                    if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                        throw IOException("Model download HTTP $code")
                    }
                    val stream = connection.inputStream
                    return ModelTransferResponse(
                        statusCode = code,
                        contentLength = connection.getHeaderFieldLong("Content-Length", -1L),
                        inputStream = object : FilterInputStream(stream) {
                            override fun close() {
                                try {
                                    super.close()
                                } finally {
                                    connection.disconnect()
                                }
                            }
                        }
                    )
                } catch (e: Exception) {
                    connection.disconnect()
                    throw e
                }
            }
            throw IOException("Model download redirected too many times")
        }
    }
}
