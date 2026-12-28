package com.example.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.data.PhotoItemEntity

/**
 * The memory slice the person is currently inhabiting across bookshelf, gallery,
 * footprint map, lightbox and cleanup. It is intentionally lightweight: the exact
 * cleanup session remains frozen in Room, while this browsing scope stays elastic
 * so newly indexed candidates from the same time/place can still appear.
 */
@Immutable
enum class MemoryContextOrigin {
    TODAY
}

@Immutable
data class MemoryContinuityScope(
    val title: String,
    val year: Int? = null,
    val month: Int? = null,
    val day: Int? = null,
    /** Anchor for opening the same photo; it does not narrow the surrounding memory slice. */
    val focusPhotoId: Long? = null,
    val origin: MemoryContextOrigin? = null,
    val locationKey: String? = null
) {
    fun matches(photo: PhotoItemEntity): Boolean {
        if (year != null && photo.year != year) return false
        if (month != null && photo.month != month) return false
        if (day != null && photo.day != day) return false
        if (locationKey != null) {
            val photoLocation = photo.locationName?.trim().orEmpty()
            val matchesLocation = if (locationKey == UNLOCATED_LOCATION_KEY) {
                photoLocation.isEmpty() || photo.latitude == null || photo.longitude == null
            } else {
                photoLocation == locationKey
            }
            if (!matchesLocation) return false
        }
        return true
    }
}

@Stable
class MemoryContinuityController {
    var current by mutableStateOf<MemoryContinuityScope?>(null)
        private set

    fun show(scope: MemoryContinuityScope) {
        if (current != scope) current = scope
    }

    fun clear() {
        current = null
    }
}

val LocalMemoryContinuityController = staticCompositionLocalOf<MemoryContinuityController?> { null }
