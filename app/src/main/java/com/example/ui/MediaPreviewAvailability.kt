package com.example.ui

import android.graphics.ImageDecoder
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.data.PhotoItemEntity

/** UI-only quarantine; never marks media reviewed/deleted or alters MediaStore. */
internal class MediaPreviewAvailability {
    var failures: Set<PreviewIdentity> by mutableStateOf(emptySet())
        private set

    fun report(photo: PhotoItemEntity, failure: Throwable) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !isBrokenImageSource(failure)) return
        val key = photo.previewIdentity() ?: return
        // Old results cannot hide an updated version of the same MediaStore item.
        if (key !in failures) failures = (failures + key).takeLastFailures()
    }

    fun reset() { failures = emptySet() }

    private fun Set<PreviewIdentity>.takeLastFailures(): Set<PreviewIdentity> =
        if (size <= 1024) this else toList().takeLast(1024).toSet()
}

internal data class PreviewIdentity(val id: Long, val key: String, val size: Long, val takenAt: Long)

internal fun PhotoItemEntity.previewIdentity(): PreviewIdentity? {
    if (isSample || isVideo) return null
    return (mediaStoreKey ?: contentUri)?.takeIf(String::isNotBlank)?.let {
        PreviewIdentity(id, it, fileSizeBytes, takenAtMillis)
    }
}

@RequiresApi(Build.VERSION_CODES.P)
private fun isBrokenImageSource(failure: Throwable): Boolean {
    var cause: Throwable? = failure
    repeat(6) {
        val current = cause ?: return false
        if (current is SecurityException || current is java.io.FileNotFoundException) return false
        if (current is ImageDecoder.DecodeException) {
            return current.error == ImageDecoder.DecodeException.SOURCE_MALFORMED_DATA ||
                current.error == ImageDecoder.DecodeException.SOURCE_INCOMPLETE
        }
        cause = current.cause
    }
    return false
}

internal val LocalMediaPreviewAvailability = compositionLocalOf<MediaPreviewAvailability?> { null }
