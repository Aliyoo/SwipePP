package com.example.ui.components

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow

@Stable
class PhotoTransitionRegistry {
    private data class SourceBounds(val owner: Any, val rect: Rect)

    private val bounds = mutableStateMapOf<Any, SourceBounds>()

    fun boundsFor(key: Any): Rect? = bounds[key]?.rect

    internal fun update(owner: Any, key: Any, rect: Rect) {
        val existing = bounds[key]
        if (existing?.rect != rect) {
            bounds[key] = SourceBounds(owner, rect)
        }
    }

    internal fun remove(owner: Any, key: Any) {
        if (bounds[key]?.owner === owner) {
            bounds.remove(key)
        }
    }
}

val LocalPhotoTransitionRegistry = staticCompositionLocalOf<PhotoTransitionRegistry?> { null }

/** Registry key for the yearbook cover a flipbook chapter opens from. */
fun yearbookCoverTransitionKey(year: Int): Any = "yearbook_cover_$year"

/**
 * Marks an element as the spatial source for a flying transition into an overlay
 * or destination screen. The measurement is kept in window coordinates because
 * the viewer is hosted by the activity-level overlay rather than inside the
 * calling screen.
 */
fun Modifier.transitionSource(key: Any?): Modifier = composed {
    val registry = LocalPhotoTransitionRegistry.current
    if (registry == null || key == null) {
        Modifier
    } else {
        val owner = remember { Any() }
        DisposableEffect(registry, owner, key) {
            onDispose { registry.remove(owner, key) }
        }
        Modifier.onGloballyPositioned { coordinates ->
            if (coordinates.isAttached) {
                val position = coordinates.positionInWindow()
                val size = coordinates.size
                registry.update(
                    owner = owner,
                    key = key,
                    rect = Rect(
                        left = position.x,
                        top = position.y,
                        right = position.x + size.width,
                        bottom = position.y + size.height
                    )
                )
            }
        }
    }
}

/** Marks a thumbnail as the spatial source for opening the darkroom viewer. */
fun Modifier.photoTransitionSource(photoId: Long?): Modifier = transitionSource(photoId)
