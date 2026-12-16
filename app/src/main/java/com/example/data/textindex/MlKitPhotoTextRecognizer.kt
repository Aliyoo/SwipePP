package com.example.data.textindex

import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

internal const val OCR_MIN_BITMAP_DIMENSION = 32

/** Normalize decoder output before ML Kit; tiny images cannot carry recoverable text. */
internal fun ocrCompatibleBitmap(bitmap: Bitmap): Bitmap? {
    if (bitmap.width < OCR_MIN_BITMAP_DIMENSION || bitmap.height < OCR_MIN_BITMAP_DIMENSION) return null
    if (bitmap.config == Bitmap.Config.ARGB_8888) return bitmap
    return bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
}

/** Thin suspend wrapper around ML Kit's bundled on-device Chinese text recognizer. */
class MlKitPhotoTextRecognizer {
    private val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())

    suspend fun recognize(bitmap: Bitmap): String? = suspendCancellableCoroutine { continuation ->
        try {
            val inputBitmap = ocrCompatibleBitmap(bitmap)
            if (inputBitmap == null) {
                if (continuation.isActive) continuation.resume("")
                return@suspendCancellableCoroutine
            }
            val copiedInput = inputBitmap != bitmap
            fun releaseInput() {
                if (copiedInput) inputBitmap.recycle()
            }
            recognizer.process(InputImage.fromBitmap(inputBitmap, 0))
                .addOnSuccessListener { result ->
                    releaseInput()
                    if (continuation.isActive) continuation.resume(result.text.orEmpty())
                }
                .addOnFailureListener { error ->
                    releaseInput()
                    Log.w(TAG, "ML Kit text recognition failed", error)
                    if (continuation.isActive) continuation.resume(null)
                }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            Log.w(TAG, "ML Kit text recognition could not start", t)
            if (continuation.isActive) continuation.resume(null)
        }
    }

    fun close() {
        runCatching { recognizer.close() }
    }

    private companion object {
        const val TAG = "MlKitPhotoTextOcr"
    }
}
