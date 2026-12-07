package com.example.data.textindex

import android.content.Context
import com.example.data.PhotoItemEntity
import com.example.data.ocrSourceSignature
import java.security.MessageDigest

/** Durable per-media OCR retry counts, keyed by media identity so edits naturally restart them. */
internal interface PhotoTextFailureStore {
    fun failureAttempts(photo: PhotoItemEntity): Int
    fun recordFailure(photo: PhotoItemEntity)
    fun clear(photo: PhotoItemEntity)
    fun clearAll()

    object Disabled : PhotoTextFailureStore {
        override fun failureAttempts(photo: PhotoItemEntity): Int = 0
        override fun recordFailure(photo: PhotoItemEntity) = Unit
        override fun clear(photo: PhotoItemEntity) = Unit
        override fun clearAll() = Unit
    }
}

internal class SharedPreferencesPhotoTextFailureStore(context: Context) : PhotoTextFailureStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    override fun failureAttempts(photo: PhotoItemEntity): Int = prefs.getInt(key(photo), 0)

    @Synchronized
    override fun recordFailure(photo: PhotoItemEntity) {
        val key = key(photo)
        prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
    }

    @Synchronized
    override fun clear(photo: PhotoItemEntity) {
        prefs.edit().remove(key(photo)).apply()
    }

    @Synchronized
    override fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun key(photo: PhotoItemEntity): String {
        val source = "${PhotoTextSearchProcessor.OCR_TEXT_VERSION}|${photo.ocrSourceSignature()}"
        val digest = MessageDigest.getInstance("SHA-256").digest(source.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val PREFS_NAME = "photo_text_failures"
    }
}
