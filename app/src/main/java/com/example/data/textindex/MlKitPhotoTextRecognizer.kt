package com.example.data.textindex

import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Thin suspend wrapper around ML Kit's bundled on-device Chinese text recognizer. */
class MlKitPhotoTextRecognizer {
    private val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())

    suspend fun recognize(bitmap: Bitmap): String? = suspendCancellableCoroutine { continuation ->
        try {
            recognizer.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { result ->
                    if (continuation.isActive) continuation.resume(result.text.orEmpty())
                }
                .addOnFailureListener { error ->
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
