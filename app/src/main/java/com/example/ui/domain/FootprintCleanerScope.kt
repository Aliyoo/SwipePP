package com.example.ui.domain

import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.ui.CleanerEntrySource
import com.example.ui.CleanerSessionSpec
import com.example.ui.MediaFilter

/** Persist the set visible on the map so a queue can never silently widen on resume. */
internal fun footprintCleanerSpec(
    title: String,
    locationKey: String,
    visible: List<PhotoItemEntity>,
    filter: MediaFilter
): CleanerSessionSpec? {
    val scoped = visible.filter { photo ->
        photo.photoStatus == PhotoStatus.UNREVIEWED && when (filter) {
            MediaFilter.ALL -> true
            MediaFilter.PHOTOS -> !photo.isVideo
            MediaFilter.VIDEOS -> photo.isVideo
        }
    }
    if (scoped.none { it.photoStatus == PhotoStatus.UNREVIEWED }) return null
    return CleanerSessionSpec(
        title = title,
        source = CleanerEntrySource.MAP,
        locationKey = locationKey,
        includeReviewed = false,
        isCustom = true,
        customPhotoIds = scoped.mapTo(HashSet()) { it.id }
    )
}
