package com.example

import com.example.ui.components.FootprintMapStyle
import com.example.ui.components.LoadedMapTile
import com.example.ui.components.MapTileCache
import com.example.ui.components.MapTileCoordinate
import com.example.ui.components.MapTileStatus
import com.example.ui.components.MapTileViewport
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapTileViewportTest {
    private val first = MapTileCoordinate(3, 1, 2)
    private val second = MapTileCoordinate(3, 2, 2)
    private val third = MapTileCoordinate(3, 3, 2)
    private val style = FootprintMapStyle.GLOBAL

    @Test
    fun partialFailureRetriesOnlyFailedTilesWhileSlowTilesKeepTheirBatch() = runBlocking {
        val viewport = MapTileViewport(style, setOf(first, second, third), MapTileCache<String>())
        val requested = mutableListOf<MapTileCoordinate>()
        val slow = CompletableDeferred<Unit>()
        val slowJob = launch {
            viewport.load(third, 0) { _, tile ->
                requested += tile
                slow.await()
                LoadedMapTile("slow", false)
            }
        }
        yield()
        viewport.load(first, 0) { _, tile -> requested += tile; LoadedMapTile("first", false) }
        viewport.load(second, 0) { _, tile -> requested += tile; null }
        assertEquals(MapTileStatus(1, 1, 1), viewport.status())

        viewport.retryFailures()
        assertNull(viewport.pendingBatch(first))
        assertEquals(0, viewport.pendingBatch(third))
        // A duplicate callback from the previous batch must not take the retry's place.
        viewport.load(second, 0) { _, _ -> error("stale batch ran") }
        viewport.load(second, 1) { _, tile -> requested += tile; LoadedMapTile("retry", false) }
        slow.complete(Unit)
        slowJob.join()
        assertEquals(MapTileStatus(3, 0, 0), viewport.status())
        assertEquals(listOf(third, first, second, second), requested)
        assertEquals("first", viewport.image(first))
    }

    @Test
    fun offlineFallbackRetainsRasterCacheAndSourcesStayIndependent() = runBlocking {
        val cache = MapTileCache<String>()
        val viewport = MapTileViewport(style, setOf(first, second), cache)
        viewport.load(first, 0) { _, _ -> LoadedMapTile("cached", false) }
        viewport.load(second, 0) { _, _ -> throw java.io.IOException("offline") }
        val switched = MapTileViewport(FootprintMapStyle.OSM, setOf(first, second), cache)
        switched.load(first, 0) { _, _ -> null }
        switched.load(second, 0) { _, _ -> null }
        assertEquals(MapTileStatus(0, 2, 0), switched.status())
        val vector = MapTileViewport(FootprintMapStyle.VECTOR, emptySet(), cache)
        assertEquals(MapTileStatus(), vector.status())
        val back = MapTileViewport(style, setOf(first, second), cache)
        assertEquals("cached", back.image(first))
        assertEquals(MapTileStatus(1, 0, 1), back.status())
    }

    @Test
    fun lateNonCooperativeFetchCannotPopulateCacheAfterPanOrSourceChange() = runBlocking {
        val cache = MapTileCache<String>()
        val old = MapTileViewport(style, setOf(first), cache)
        val ready = CompletableDeferred<Unit>()
        val slow = launch {
            old.load(first, 0) { _, _ ->
                withContext(NonCancellable) { ready.await(); LoadedMapTile("stale", true) }
            }
        }
        yield()
        slow.cancel()
        val panned = MapTileViewport(style, setOf(second), cache)
        panned.load(second, 0) { _, _ -> LoadedMapTile("current", false) }
        val changed = MapTileViewport(FootprintMapStyle.OSM, setOf(first), cache)
        ready.complete(Unit)
        slow.join()
        assertEquals(MapTileStatus(1, 0, 0), panned.status())
        assertEquals(MapTileStatus(0, 0, 1), changed.status())
        assertNull(MapTileViewport(style, setOf(first), cache).image(first))
    }
}
