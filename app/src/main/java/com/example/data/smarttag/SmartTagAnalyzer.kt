package com.example.data.smarttag

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Log
import android.util.Size
import androidx.core.graphics.drawable.toBitmap
import com.example.data.PhotoItemEntity
import com.example.data.modeldist.ModelDistributionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * On-device Chinese-CLIP zero-shot tagging and free-text query encoding. Vision and text
 * sessions are guarded by independent mutexes so interactive semantic search never queues
 * behind background vision indexing.
 */
class SmartTagAnalyzer(context: Context) {

    private val appContext = context.applicationContext
    private val clipEmbedder = ClipEmbedder(appContext)
    private val modelDistribution = ModelDistributionManager(appContext)
    @Volatile private var visionModelReady = false
    @Volatile private var textModelReady = false
    private val visionMutex = Mutex()
    private val textMutex = Mutex()

    data class SmartTagResult(
        val categoryKeys: List<String>,
        val embeddingFp16: ByteArray?,
        val mlKitLabels: List<String>,
        val usedClip: Boolean,
        val qualityAssessment: ImageQualityAssessment? = null
    )

    suspend fun analyze(input: Bitmap, includeClip: Boolean = true): SmartTagResult {
        val bitmap = if (input.config != Bitmap.Config.ARGB_8888) {
            input.copy(Bitmap.Config.ARGB_8888, false) ?: input
        } else {
            input
        }
        val qualityAssessment = withContext(Dispatchers.Default) {
            runCatching { ImageQualityAnalyzer.analyze(bitmap) }.getOrNull()
        }
        var embeddingBytes: ByteArray? = null
        var usedClip = false
        val clipCategories = mutableListOf<SmartCategory>()
        if (includeClip) {
            val analysis = runClip(bitmap)
            if (analysis != null) {
                if (analysis.isLowInfo) {
                    usedClip = true
                } else if (analysis.embedding.size == ClipEmbedder.EMBEDDING_DIM &&
                    analysis.embedding.all { it.isFinite() } &&
                    analysis.embedding.any { it != 0f }) {
                    embeddingBytes = encodeEmbeddingFp16(analysis.embedding)
                    clipCategories.addAll(analysis.categories)
                    usedClip = true
                }
            }
        }

        val capped = clipCategories.take(SmartTagHeuristics.MAX_TAGS_PER_PHOTO)
        return SmartTagResult(
            categoryKeys = capped.map { it.key },
            embeddingFp16 = embeddingBytes,
            mlKitLabels = emptyList(),
            usedClip = usedClip,
            qualityAssessment = qualityAssessment
        )
    }

    /** Returns the shared vision embedding for a tightly cropped subject candidate. */
    suspend fun embedSubject(input: Bitmap): FloatArray? {
        val bitmap = if (input.config != Bitmap.Config.ARGB_8888) {
            input.copy(Bitmap.Config.ARGB_8888, false) ?: input
        } else input
        val analysis = runClip(bitmap) ?: return null
        return analysis.embedding.takeIf { !analysis.isLowInfo && it.size == ClipEmbedder.EMBEDDING_DIM }
    }

    private suspend fun runClip(bitmap: Bitmap): ClipEmbedder.ClipAnalysis? {
        if (!ensureVisionModel()) return null
        return withContext(Dispatchers.Default) {
            visionMutex.withLock {
                try {
                    clipEmbedder.analyze(bitmap).also { if (it == null) clipEmbedder.closeVision() }
                } catch (t: Throwable) {
                    if (t is kotlinx.coroutines.CancellationException) throw t
                    Log.w(TAG, "CLIP inference failed", t)
                    null
                }
            }
        }
    }

    /** Ensures the downloadable vision model exists before subject clustering scans photos. */
    suspend fun ensureVisionModelReady(): Boolean = ensureVisionModel()

    private suspend fun ensureVisionModel(): Boolean {
        if (visionModelReady && modelDistribution.installedFileOrNull(ModelDistributionManager.CN_CLIP_VISION) != null) return true
        return try {
            modelDistribution.ensureInstalled(ModelDistributionManager.CN_CLIP_VISION)
            visionModelReady = true
            true
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            Log.w(TAG, "CLIP vision model unavailable", t)
            false
        }
    }

    private suspend fun ensureTextModel(allowDownload: Boolean = true): Boolean {
        if (textModelReady && modelDistribution.installedFileOrNull(ModelDistributionManager.CN_CLIP_TEXT) != null) return true
        if (!allowDownload && modelDistribution.installedFileOrNull(ModelDistributionManager.CN_CLIP_TEXT) == null) return false
        return try {
            modelDistribution.ensureInstalled(ModelDistributionManager.CN_CLIP_TEXT)
            textModelReady = true
            true
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            Log.w(TAG, "CLIP text model unavailable", t)
            false
        }
    }

    /**
     * Encodes a free-text query into the shared embedding space for semantic search,
     * independent of any in-flight vision indexing work.
     */
    fun isTextModelInstalled(): Boolean =
        modelDistribution.installedFileOrNull(ModelDistributionManager.CN_CLIP_TEXT) != null

    suspend fun ensureTextModelReady(): Boolean = ensureTextModel()

    suspend fun encodeText(query: String, allowDownload: Boolean = true): FloatArray? {
        if (query.isBlank() || !ensureTextModel(allowDownload)) return null
        return withContext(Dispatchers.Default) {
            textMutex.withLock {
                try {
                    clipEmbedder.encodeText(query).also {
                        if (it == null && query.isNotBlank()) clipEmbedder.closeText()
                    }
                } catch (t: Throwable) {
                    if (t is kotlinx.coroutines.CancellationException) throw t
                    Log.w(TAG, "CLIP text encoding failed", t)
                    null
                }
            }
        }
    }

    /**
     * Returns the unnormalized mean vector of 60 neutral Chinese concepts used to cancel
     * per-image Hubness during semantic search. Fast and does not load the vision model.
     */
    suspend fun neutralConceptBaseline(): FloatArray? =
        withContext(Dispatchers.IO) {
            clipEmbedder.getNeutralConceptBaseline()
        }

    /**
     * Decodes a downsampled bitmap for any photo row: device media (content Uri),
     * bundled sample drawables, or the first frame for videos.
     */
    suspend fun decodeBitmapFor(
        photo: PhotoItemEntity,
        drawableResolver: (String?) -> Int?,
        targetMaxDim: Int = DECODE_TARGET_MAX_DIM
    ): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                if (photo.isVideo) {
                    // Demo videos carry no playable content Uri; fall back to their bundled artwork.
                    decodeVideoFrame(photo) ?: decodeDrawableArtwork(photo, drawableResolver)
                } else if (!photo.contentUri.isNullOrBlank()) {
                    decodeSampledImage(photo.contentUri, targetMaxDim)
                } else {
                    decodeDrawableArtwork(photo, drawableResolver)
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                Log.w(TAG, "decode failed for photo ${photo.id}", t)
                null
            }
        }

    private fun decodeDrawableArtwork(photo: PhotoItemEntity, drawableResolver: (String?) -> Int?): Bitmap? {
        if (photo.drawableName.isNullOrBlank()) return null
        val resId = drawableResolver(photo.drawableName)
        if (resId == null || resId == 0) return null
        val drawable = appContext.resources.getDrawable(resId, null)
        return if (drawable is BitmapDrawable) {
            drawable.bitmap
        } else {
            @Suppress("UseKtx")
            drawable.toBitmap(width = 512, height = 512)
        }
    }

    private fun decodeVideoFrame(photo: PhotoItemEntity): Bitmap? {
        val uriStr = photo.contentUri ?: return null
        if (!uriStr.startsWith("content://")) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, Uri.parse(uriStr))
            val timeUs = (photo.durationMs.coerceAtLeast(1000L) / 2) * 1000L
            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } catch (_: Throwable) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun decodeSampledImage(uriStr: String, targetMaxDim: Int): Bitmap? {
        val uri = Uri.parse(uriStr)
        return firstDecodable(
            {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) null
                else {
                    val source = ImageDecoder.createSource(appContext.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val w = info.size.width
                        val h = info.size.height
                        val maxDim = maxOf(w, h)
                        if (maxDim > targetMaxDim) {
                            val scale = targetMaxDim.toFloat() / maxDim
                            decoder.setTargetSize(
                                (w * scale).toInt().coerceAtLeast(1),
                                (h * scale).toInt().coerceAtLeast(1)
                            )
                        }
                    }
                }
            },
            { decodeSampledImageLegacy(uri, targetMaxDim) },
            {
                // MediaStore may be able to render an oriented thumbnail even when the
                // original codec or streamed asset cannot be opened by this process.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    uri.scheme == "content" && uri.authority == "media"
                ) {
                    appContext.contentResolver.loadThumbnail(
                        uri, Size(targetMaxDim, targetMaxDim), null
                    )
                } else null
            }
        )
    }

    private fun decodeSampledImageLegacy(uri: Uri, targetMaxDim: Int): Bitmap? {
        val resolver = appContext.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = resolver.openInputStream(uri) ?: return null
        // decodeStream always returns null in inJustDecodeBounds mode even on success;
        // the dimensions land in `bounds`, so the null result must not be treated as failure.
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxDim / (sample * 2) >= targetMaxDim) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: return null
        // BitmapFactory ignores EXIF orientation; camera photos would otherwise be embedded sideways.
        return applyExifRotation(uri, decoded)
    }

    private fun applyExifRotation(uri: Uri, bitmap: Bitmap): Bitmap {
        val rotation = try {
            val exif = openExif(uri) ?: return bitmap
            when (exif.getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL)) {
                androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> return bitmap
            }
        } catch (_: Throwable) {
            return bitmap
        }
        val matrix = android.graphics.Matrix().apply { postRotate(rotation) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        return if (rotated === bitmap) bitmap else rotated
    }

    private fun openExif(uri: Uri): androidx.exifinterface.media.ExifInterface? {
        val stream = appContext.contentResolver.openInputStream(uri) ?: return null
        return stream.use { androidx.exifinterface.media.ExifInterface(it) }
    }

    /**
     * Releases the ONNX session serialized behind any in-flight inference. Cancellation of the
     * tagging coroutine cannot interrupt native inference, so closing eagerly from `onCleared`
     * would free the session while it is still in use and crash the process; instead the close
     * is queued on the same mutex the inference path holds.
     */
    fun close() {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
            visionMutex.withLock {
                try {
                    clipEmbedder.closeVision()
                } catch (_: Throwable) {
                }
            }
            textMutex.withLock {
                try {
                    clipEmbedder.closeText()
                } catch (_: Throwable) {
                }
            }
        }
    }

    companion object {
        private const val TAG = "SmartTagAnalyzer"
        private const val DECODE_TARGET_MAX_DIM = 512
    }
}

/** A failure in one decoder need not stop the next; cancellation is not a decode failure. */
internal fun <T : Any> firstDecodable(vararg decoders: () -> T?): T? {
    for (decode in decoders) {
        val result = try {
            decode()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (result != null) return result
    }
    return null
}
