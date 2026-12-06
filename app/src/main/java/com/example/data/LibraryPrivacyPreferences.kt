package com.example.data

import android.content.Context

/** Shared privacy switches read by both interactive indexing and WorkManager maintenance. */
class LibraryPrivacyPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isSmartTagIndexingEnabled(): Boolean =
        prefs.getBoolean(KEY_SMART_TAG_INDEXING_ENABLED, true)

    fun setSmartTagIndexingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SMART_TAG_INDEXING_ENABLED, enabled).apply()
    }

    fun isOcrTextIndexingEnabled(): Boolean =
        prefs.getBoolean(KEY_OCR_TEXT_INDEXING_ENABLED, true)

    fun setOcrTextIndexingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OCR_TEXT_INDEXING_ENABLED, enabled).apply()
    }

    private companion object {
        const val PREFS_NAME = "flipyear_privacy_prefs"
        const val KEY_SMART_TAG_INDEXING_ENABLED = "smart_tag_indexing_enabled"
        const val KEY_OCR_TEXT_INDEXING_ENABLED = "ocr_text_indexing_enabled"
    }
}
