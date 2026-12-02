package com.example.ui.components

import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class MapTileCoordinate(val zoom: Int, val x: Int, val y: Int)

internal data class LoadedMapTile<T>(val image: T, val isGcj02: Boolean)

internal data class MapTileStatus(
    val loaded: Int = 0,
    val failed: Int = 0,
    val pending: Int = 0,
    val useGcj02: Boolean = false
)

/** Each instance owns one source and one set of visible tiles. */
internal class MapTileViewport<T>(
    val style: FootprintMapStyle,
    coordinates: Set<MapTileCoordinate>,
    private val cache: MapTileCache<T>
) {
    private sealed interface Tile<out T> {
        data class Pending(val batch: Int) : Tile<Nothing>
        data class Loaded<T>(val value: LoadedMapTile<T>) : Tile<T>
        data object Failed : Tile<Nothing>
    }

    private val tiles = mutableStateMapOf<MapTileCoordinate, Tile<T>>().apply {
        coordinates.forEach { coordinate ->
            this[coordinate] = cache[style, coordinate]?.let { Tile.Loaded(it) } ?: Tile.Pending(0)
        }
    }
    private var batch = 0

    fun pendingBatch(coordinate: MapTileCoordinate): Int? =
        (tiles[coordinate] as? Tile.Pending)?.batch

    fun image(coordinate: MapTileCoordinate): T? =
        (tiles[coordinate] as? Tile.Loaded)?.value?.image

    fun retryFailures() {
        val failed = tiles.filterValues { it == Tile.Failed }.keys
        if (failed.isEmpty()) return
        batch++
        failed.forEach { tiles[it] = Tile.Pending(batch) }
    }

    suspend fun load(
        coordinate: MapTileCoordinate,
        batch: Int,
        fetch: suspend (FootprintMapStyle, MapTileCoordinate) -> LoadedMapTile<T>?
    ) {
        if (pendingBatch(coordinate) != batch) return
        val result = try {
            fetch(style, coordinate)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        // A provider may finish even after Compose has cancelled the old viewport.
        currentCoroutineContext().ensureActive()
        if (pendingBatch(coordinate) != batch) return
        if (result == null) {
            tiles[coordinate] = Tile.Failed
        } else {
            cache.put(style, coordinate, result)
            tiles[coordinate] = Tile.Loaded(result)
        }
    }

    fun status(): MapTileStatus {
        val loaded = tiles.values.filterIsInstance<Tile.Loaded<T>>()
        val gcj02 = loaded.count { it.value.isGcj02 }
        return MapTileStatus(
            loaded = loaded.size,
            failed = tiles.values.count { it == Tile.Failed },
            pending = tiles.values.count { it is Tile.Pending },
            useGcj02 = if (loaded.isEmpty()) style == FootprintMapStyle.AMAP_ZH else gcj02 > loaded.size / 2
        )
    }
}

/** Retain the last raster tiles when the vector layer takes over. Coil supplies the larger cache. */
internal class MapTileCache<T>(maxTiles: Int = 48) {
    private val tiles = object : LinkedHashMap<Pair<FootprintMapStyle, MapTileCoordinate>, LoadedMapTile<T>>(16, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<Pair<FootprintMapStyle, MapTileCoordinate>, LoadedMapTile<T>>
        ): Boolean = size > maxTiles
    }

    operator fun get(style: FootprintMapStyle, coordinate: MapTileCoordinate): LoadedMapTile<T>? =
        tiles[style to coordinate]

    fun put(style: FootprintMapStyle, coordinate: MapTileCoordinate, tile: LoadedMapTile<T>) {
        tiles[style to coordinate] = tile
    }
}
