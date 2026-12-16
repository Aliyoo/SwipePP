package com.example.data

/** A partial grant can change its selected media without changing the permission level. */
internal class MediaScanAccess(initialLevel: MediaAccessLevel) {
    data class Scope(val level: MediaAccessLevel, val generation: Long, val verifiedKeys: Set<String>? = null)

    @Volatile
    var scope = Scope(initialLevel, generation = 0)
        private set

    fun refresh(level: MediaAccessLevel, recheckPartialSelection: Boolean = false): Boolean {
        if (scope.level == level && !(recheckPartialSelection && level == MediaAccessLevel.PARTIAL)) return false
        invalidate(level)
        return true
    }

    fun invalidate(level: MediaAccessLevel) {
        scope = Scope(level, scope.generation + 1)
    }

    fun isCurrent(request: Scope): Boolean = scope.generation == request.generation

    fun verify(request: Scope, keys: Set<String>) {
        if (isCurrent(request)) scope = request.copy(verifiedKeys = keys)
    }

    fun addVerifiedKeys(request: Scope, keys: List<String>) {
        val current = scope
        if (current.generation == request.generation && current.verifiedKeys != null && keys.isNotEmpty()) {
            scope = current.copy(verifiedKeys = current.verifiedKeys + keys)
        }
    }

    fun allows(photo: PhotoItemEntity, actualLevel: MediaAccessLevel): Boolean {
        if (photo.isSample) return true
        val current = scope
        val keys = current.verifiedKeys ?: return false
        return actualLevel != MediaAccessLevel.NONE && actualLevel == current.level &&
            photo.mediaVisibilityKind == MediaVisibility.VISIBLE && photo.mediaStoreKey in keys
    }
}
