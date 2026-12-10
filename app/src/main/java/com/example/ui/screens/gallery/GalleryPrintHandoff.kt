package com.example.ui.screens.gallery

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.example.data.PhotoItemEntity

/** Geometry and decode readiness are only sampled when confirming; scrolling doesn't publish UI state. */
internal class GalleryPrintOrigins {
    var viewport: LayoutCoordinates? = null
    private val tiles = mutableMapOf<Long, MutableMap<Any, PrintTile>>()

    fun position(id: Long, token: Any, coords: LayoutCoordinates) {
        tile(id, token).coordinates = coords
    }

    fun register(id: Long, token: Any) {
        tile(id, token)
    }

    fun ready(id: Long, token: Any) {
        tiles[id]?.get(token)?.ready = true
    }

    fun forget(id: Long, token: Any) {
        tiles[id]?.let { matching ->
            matching.remove(token)
            if (matching.isEmpty()) tiles.remove(id)
        }
    }

    fun hasUsablePrint(id: Long): Boolean {
        val viewportBounds = viewport?.takeIf { it.isAttached }?.boundsInWindow() ?: return false
        val source = tiles[id]?.values?.singleOrNull()?.takeIf { it.ready } ?: return false
        val coordinates = source.coordinates?.takeIf { it.isAttached } ?: return false
        return isGalleryPrintVisible(coordinates.boundsInWindow(), viewportBounds)
    }

    private fun tile(id: Long, token: Any) =
        tiles.getOrPut(id) { mutableMapOf() }.getOrPut(token) { PrintTile() }

    private class PrintTile(var coordinates: LayoutCoordinates? = null, var ready: Boolean = false)
}

internal fun isGalleryPrintVisible(tile: Rect, viewport: Rect): Boolean {
    if (tile.width <= 0f || tile.height <= 0f || viewport.width <= 0f || viewport.height <= 0f) return false
    return viewport.contains(tile.center) &&
        minOf(tile.right, viewport.right) - maxOf(tile.left, viewport.left) >= tile.width * 0.75f &&
        minOf(tile.bottom, viewport.bottom) - maxOf(tile.top, viewport.top) >= tile.height * 0.75f
}

internal fun PhotoItemEntity.canShareGalleryPrint(): Boolean = !isVideo && !isLivePhoto && !isAnimated

internal val LocalGalleryPrintOrigins = compositionLocalOf<GalleryPrintOrigins?> { null }
internal val LocalGalleryPrintElement = compositionLocalOf<(@Composable (Long) -> Modifier)?> { null }

/** Used only by plain single-photo thumbnails, in both grid and waterfall. */
@Composable
internal fun GalleryHandoffArtwork(
    photo: PhotoItemEntity,
    artwork: @Composable (Modifier, (() -> Unit)?) -> Unit
) {
    val origins = LocalGalleryPrintOrigins.current
    if (origins == null || !photo.canShareGalleryPrint()) {
        artwork(Modifier, null)
        return
    }
    val token = remember(photo.id, photo.contentUri, photo.mediaStoreKey) { Any() }
    DisposableEffect(origins, token) {
        origins.register(photo.id, token)
        onDispose { origins.forget(photo.id, token) }
    }
    val element = LocalGalleryPrintElement.current?.invoke(photo.id) ?: Modifier
    val onReady = remember(origins, token) { { origins.ready(photo.id, token) } }
    artwork(
        Modifier.onGloballyPositioned { origins.position(photo.id, token, it) }.then(element),
        onReady
    )
}
