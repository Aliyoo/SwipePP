package com.example.data

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

@OptIn(markerClass = [UnstableApi::class])
internal class VideoCompressionEngine(private val context: Context) {
    suspend fun transcodeToCache(
        sourceUri: Uri,
        outputFile: File,
        targetVideoBitrate: Int
    ): Boolean = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { continuation ->
            val encoderSettings = VideoEncoderSettings.Builder()
                .setBitrate(targetVideoBitrate)
                .build()
            val encoderFactory = DefaultEncoderFactory.Builder(context)
                .setRequestedVideoEncoderSettings(encoderSettings)
                .build()
            lateinit var transformer: Transformer
            try {
                transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(encoderFactory)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (continuation.isActive) continuation.resume(true)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            if (continuation.isActive) continuation.resume(false)
                        }
                    })
                    .build()
                val mainHandler = Handler(Looper.getMainLooper())
                continuation.invokeOnCancellation {
                    mainHandler.post { runCatching { transformer.cancel() } }
                }
                val editedItem = EditedMediaItem.Builder(MediaItem.fromUri(sourceUri)).build()
                transformer.start(editedItem, outputFile.absolutePath)
            } catch (t: Throwable) {
                if (continuation.isActive) continuation.resume(false)
            }
        }
    }
}
