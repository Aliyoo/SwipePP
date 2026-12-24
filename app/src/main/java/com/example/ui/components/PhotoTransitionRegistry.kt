package com.example.ui.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.lifecycle.compose.LocalLifecycleOwner

@Stable
class PhotoTransitionRegistry {
    private class SourceEntry(
        val owner: Any,
        var coordinates: LayoutCoordinates
    )

    // Plain HashMap + lazy window-bounds evaluation: scrolling touches zero SnapshotState
    // and runs zero matrix transforms per frame; bounds are computed on demand only when
    // opening/closing a lightbox or resolving a reading anchor.
    private val entries = HashMap<Any, SourceEntry>(64)

    fun boundsFor(key: Any): Rect? {
        val entry = entries[key] ?: return null
        val coordinates = entry.coordinates
        if (!coordinates.isAttached) {
            entries.remove(key)
            return null
        }
        val size = coordinates.size
        val clipped = coordinates.boundsInWindow()
        if (clipped.width < size.width - 1f || clipped.height < size.height - 1f ||
            clipped.width <= 1f || clipped.height <= 1f
        ) {
            return null
        }
        val position = coordinates.positionInWindow()
        return Rect(
            left = position.x,
            top = position.y,
            right = position.x + size.width,
            bottom = position.y + size.height
        )
    }

    internal fun register(owner: Any, key: Any, coordinates: LayoutCoordinates) {
        val existing = entries[key]
        if (existing != null && existing.owner === owner) {
            if (existing.coordinates !== coordinates) {
                existing.coordinates = coordinates
            }
            return
        }
        entries[key] = SourceEntry(owner, coordinates)
    }

    internal fun remove(owner: Any, key: Any) {
        if (entries[key]?.owner === owner) {
            entries.remove(key)
        }
    }
}

val LocalPhotoTransitionRegistry = staticCompositionLocalOf<PhotoTransitionRegistry?> { null }

/** Registry key for the yearbook cover a flipbook chapter opens from. */
fun yearbookCoverTransitionKey(year: Int): Any = "yearbook_cover_$year"

/**
 * Marks an element as the spatial source for a flying transition into an overlay
 * or destination screen. Implemented as a zero-allocation [ModifierNodeElement] so
 * scrolling never triggers `composed {}`, `DisposableEffect`, or per-pixel bounds math.
 */
fun Modifier.transitionSource(key: Any?): Modifier =
    if (key == null) this else this then TransitionSourceElement(explicitKey = key, photoId = null)

/** Marks a thumbnail as the spatial source for opening the darkroom viewer. */
fun Modifier.photoTransitionSource(photoId: Long?): Modifier =
    if (photoId == null) this else this then TransitionSourceElement(explicitKey = null, photoId = photoId)

/** Different destinations may show the same ID during navigation. Only return to the caller. */
internal data class PhotoSource(val owner: Any, val id: Long)

private data class TransitionSourceElement(
    val explicitKey: Any?,
    val photoId: Long?
) : ModifierNodeElement<TransitionSourceNode>() {
    override fun create(): TransitionSourceNode = TransitionSourceNode(explicitKey, photoId)

    override fun update(node: TransitionSourceNode) {
        node.updateTarget(explicitKey, photoId)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "transitionSource"
        properties["explicitKey"] = explicitKey
        properties["photoId"] = photoId
    }
}

private class TransitionSourceNode(
    private var explicitKey: Any?,
    private var photoId: Long?
) : Modifier.Node(), CompositionLocalConsumerModifierNode, GlobalPositionAwareModifierNode {
    private var registeredRegistry: PhotoTransitionRegistry? = null
    private var registeredKey: Any? = null
    private var lastCoordinates: LayoutCoordinates? = null

    fun updateTarget(newExplicitKey: Any?, newPhotoId: Long?) {
        if (explicitKey == newExplicitKey && photoId == newPhotoId) return
        unregister()
        explicitKey = newExplicitKey
        photoId = newPhotoId
        val coords = lastCoordinates
        if (isAttached && coords != null && coords.isAttached) {
            registerCoordinates(coords)
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (!coordinates.isAttached) {
            lastCoordinates = null
            unregister()
            return
        }
        lastCoordinates = coordinates
        registerCoordinates(coordinates)
    }

    override fun onDetach() {
        lastCoordinates = null
        unregister()
    }

    private fun registerCoordinates(coordinates: LayoutCoordinates) {
        val registry = currentValueOf(LocalPhotoTransitionRegistry) ?: return
        val key = explicitKey ?: photoId?.let { PhotoSource(currentValueOf(LocalLifecycleOwner), it) } ?: return
        if (registeredRegistry !== registry || registeredKey != key) {
            unregister()
            registeredRegistry = registry
            registeredKey = key
        }
        registry.register(this, key, coordinates)
    }

    private fun unregister() {
        val registry = registeredRegistry
        val key = registeredKey
        if (registry != null && key != null) {
            registry.remove(this, key)
        }
        registeredRegistry = null
        registeredKey = null
    }
}
