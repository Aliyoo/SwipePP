package com.example.data

/** Only keys returned by this authorization epoch can back an action or preview. */
data class MediaAccessSnapshot(
    val epoch: Long = 0,
    val level: MediaAccessLevel = MediaAccessLevel.NONE,
    val keys: Set<String> = emptySet()
) {
    fun refreshing(level: MediaAccessLevel) = MediaAccessSnapshot(epoch + 1, level)
    fun allows(photo: PhotoItemEntity) = photo.isSample ||
        (level != MediaAccessLevel.NONE && photo.mediaVisibilityKind == MediaVisibility.VISIBLE && photo.mediaStoreKey in keys)
}
