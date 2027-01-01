package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Size
import com.example.data.FlipYearImageLoaders
import com.example.data.ImageDownsampleTier
import com.example.ui.LocationCluster
import com.example.ui.theme.DecoInkDeep
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoType
import com.example.ui.theme.LocalFlipYearPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

enum class FootprintMapStyle(val label: String) {
    AMAP_ZH("中文"),
    GLOBAL("国际"),
    OSM("OSM"),
    VECTOR("矢量")
}

// World-level overview needs room for dispersed stops and the whole pin cards.
private const val MIN_ZOOM = 0.0f
private const val MAX_ZOOM = 15.5f
private const val BASE_TILE_DP = 256f
private const val MAX_RENDERED_TILES = 120

const val CHINA_DEFAULT_LAT = 35.4
const val CHINA_DEFAULT_LON = 104.8
const val CHINA_DEFAULT_ZOOM = 3.45f
private const val CHINA_MIN_FIT_ZOOM = 3.45f
private const val CHINA_MAX_FIT_ZOOM = 7.2f


// AtlasColors、动态主题染色矩阵、经纬刻度与罗盘比例尺由 EditorialAtlasCartography.kt 统一提供。


fun lonToNormX(lon: Double): Double {
    val safeLon = if (lon.isFinite()) lon.coerceIn(-180.0, 180.0) else 0.0
    return (safeLon + 180.0) / 360.0
}

fun normXToLon(normX: Double): Double {
    val safeX = if (normX.isFinite()) ((normX % 1.0) + 1.0) % 1.0 else 0.5
    return (safeX * 360.0 - 180.0).coerceIn(-180.0, 180.0)
}

fun latToNormY(lat: Double): Double {
    val safeLat = if (lat.isFinite()) lat.coerceIn(-85.0511, 85.0511) else 0.0
    val rad = Math.toRadians(safeLat)
    val merc = ln(tan(rad) + 1.0 / cos(rad))
    val ny = (1.0 - merc / PI) / 2.0
    return if (ny.isFinite()) ny.coerceIn(0.0, 1.0) else 0.5
}

fun isInsideChinaMainland(lat: Double, lon: Double): Boolean {
    return lat in 0.8293..55.8271 && lon in 72.004..137.8347
}

internal fun wgs84ToGcj02(lat: Double, lon: Double): Pair<Double, Double> {
    if (!isInsideChinaMainland(lat, lon)) return lat to lon
    val a = 6378245.0
    val ee = 0.00669342162296594323
    val x = lon - 105.0
    val y = lat - 35.0
    var dLat = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
    dLat += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
    dLat += (20.0 * sin(y * PI) + 40.0 * sin(y / 3.0 * PI)) * 2.0 / 3.0
    dLat += (160.0 * sin(y / 12.0 * PI) + 320.0 * sin(y * PI / 30.0)) * 2.0 / 3.0

    var dLon = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
    dLon += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
    dLon += (20.0 * sin(x * PI) + 40.0 * sin(x / 3.0 * PI)) * 2.0 / 3.0
    dLon += (150.0 * sin(x / 12.0 * PI) + 300.0 * sin(x / 30.0 * PI)) * 2.0 / 3.0

    val radLat = lat / 180.0 * PI
    var magic = sin(radLat)
    magic = 1.0 - ee * magic * magic
    val sqrtMagic = sqrt(magic)
    dLat = (dLat * 180.0) / ((a * (1.0 - ee)) / (magic * sqrtMagic) * PI)
    dLon = (dLon * 180.0) / (a / sqrtMagic * cos(radLat) * PI)
    return (lat + dLat) to (lon + dLon)
}

/**
 * Iterative exact inverse of [wgs84ToGcj02] (converges to <0.5 meter within 4 steps).
 * Used when the user picks a point on an AMAP_ZH (GCJ-02) map so EXIF & Room always store WGS-84.
 */
internal fun gcj02ToWgs84(gcjLat: Double, gcjLon: Double): Pair<Double, Double> {
    if (!isInsideChinaMainland(gcjLat, gcjLon)) return gcjLat to gcjLon
    var wgsLat = gcjLat
    var wgsLon = gcjLon
    repeat(5) {
        val (estLat, estLon) = wgs84ToGcj02(wgsLat, wgsLon)
        val dLat = estLat - gcjLat
        val dLon = estLon - gcjLon
        wgsLat -= dLat
        wgsLon -= dLon
        if (abs(dLat) < 1e-7 && abs(dLon) < 1e-7) return wgsLat to wgsLon
    }
    return wgsLat to wgsLon
}

private fun wrapNormX(x: Double): Double {
    if (!x.isFinite()) return 0.5
    val m = x % 1.0
    return if (m < 0.0) m + 1.0 else m
}

internal data class ProjectedClusterMeta(
    val cluster: LocationCluster,
    val normX: Double,
    val normY: Double
)

internal data class DisplayedMapPin(
    val stableKey: String,
    val primaryCluster: LocationCluster,
    val members: List<LocationCluster>,
    val mergedClustersCount: Int,
    val totalPhotosCount: Int,
    val totalUnreviewedCount: Int,
    val screenX: Float,
    val screenY: Float,
    val isSelected: Boolean
)

internal data class MapCameraTarget(
    val lat: Double,
    val lon: Double,
    val zoom: Float,
    val verticalBiasFraction: Float = 0.04f
)

internal fun computeChinaFocusTarget(clusters: List<LocationCluster>): MapCameraTarget {
    val chinaClusters = clusters.filter { isInsideChinaMainland(it.latitude, it.longitude) }
    if (chinaClusters.isEmpty()) {
        return MapCameraTarget(
            lat = CHINA_DEFAULT_LAT,
            lon = CHINA_DEFAULT_LON,
            zoom = CHINA_DEFAULT_ZOOM,
            verticalBiasFraction = 0.04f
        )
    }
    if (chinaClusters.size == 1) {
        val only = chinaClusters.first()
        return MapCameraTarget(
            lat = only.latitude,
            lon = only.longitude,
            zoom = 5.8f,
            verticalBiasFraction = 0.06f
        )
    }

    var minX = Double.POSITIVE_INFINITY
    var maxX = Double.NEGATIVE_INFINITY
    var minY = Double.POSITIVE_INFINITY
    var maxY = Double.NEGATIVE_INFINITY
    var sumLat = 0.0
    var sumLon = 0.0
    for (c in chinaClusters) {
        val x = lonToNormX(c.longitude)
        val y = latToNormY(c.latitude)
        if (x < minX) minX = x
        if (x > maxX) maxX = x
        if (y < minY) minY = y
        if (y > maxY) maxY = y
        sumLat += c.latitude
        sumLon += c.longitude
    }

    val spanX = (maxX - minX).coerceAtLeast(0.01)
    val spanY = (maxY - minY).coerceAtLeast(0.01)
    // The old overview used at most ~173 dp of horizontal map width at 256 dp/tile.
    // Give regional stops more room before screen-space collision grouping.
    val maxSpan = max(spanX * 1.08, spanY * 1.45)
    val computedZoom = (ln(1.0 / maxSpan) / ln(2.0)).toFloat().coerceIn(CHINA_MIN_FIT_ZOOM, CHINA_MAX_FIT_ZOOM)
    val centerLat = (chinaClusters.minOf { it.latitude } + chinaClusters.maxOf { it.latitude }) / 2.0
    val centerLon = (chinaClusters.minOf { it.longitude } + chinaClusters.maxOf { it.longitude }) / 2.0
    // Guard against degenerate coordinates
    val safeLat = if (centerLat.isFinite()) centerLat else sumLat / chinaClusters.size
    val safeLon = if (centerLon.isFinite()) centerLon else sumLon / chinaClusters.size
    return MapCameraTarget(
        lat = safeLat,
        lon = safeLon,
        zoom = computedZoom,
        verticalBiasFraction = 0.05f
    )
}

private data class TileCandidate(
    val url: String,
    val userAgent: String,
    val referer: String? = null,
    val isGcj02: Boolean = false,
    val overlayUrl: String? = null
)

internal data class FootprintFitViewport(
    val widthPx: Float,
    val heightPx: Float,
    val insetTopPx: Float,
    val insetBottomPx: Float,
    val units: Density
)

internal data class FootprintFitTarget(val x: Double, val y: Double, val zoom: Float)

/** Frame the entire pin affordance, not just its projected coordinate. */
internal fun calculateFootprintFit(
    positions: List<Pair<Double, Double>>,
    viewport: FootprintFitViewport,
    maxZoom: Float = 8.5f
): FootprintFitTarget {
    require(positions.isNotEmpty())
    // Cut the circle at its largest empty arc so stops across ±180° fit together.
    val xs = positions.map { wrapNormX(it.first) }.sorted()
    val gapEnd = xs.indices.maxBy { index ->
        (if (index == xs.lastIndex) xs.first() + 1.0 else xs[index + 1]) - xs[index]
    }
    val minX = xs[(gapEnd + 1) % xs.size]
    val maxX = xs[gapEnd] + if (gapEnd == xs.lastIndex) 0.0 else 1.0
    val minY = positions.minOf { it.second }
    val maxY = positions.maxOf { it.second }
    val topClearance = with(viewport.units) {
        (pinGroupHeightDp(fontScale).dp - PIN_ANCHOR_BOTTOM_OFFSET_DP.dp + 7.dp).toPx()
    }
    val bottomClearance = with(viewport.units) { (PIN_ANCHOR_BOTTOM_OFFSET_DP.dp + 7.dp).toPx() }
    val sideClearance = with(viewport.units) { (PIN_GROUP_WIDTH_DP.dp / 2 + 7.dp).toPx() }
    val tilePx = with(viewport.units) { BASE_TILE_DP.dp.toPx() }.coerceAtLeast(128f)
    val insetTop = viewport.insetTopPx.coerceIn(0f, viewport.heightPx / 3f)
    val insetBottom = viewport.insetBottomPx.coerceIn(0f, viewport.heightPx / 3f)
    val availableWidth = (viewport.widthPx - 2 * sideClearance).coerceAtLeast(1f)
    val top = insetTop + topClearance
    val bottom = viewport.heightPx - insetBottom - bottomClearance
    val availableHeight = (bottom - top).coerceAtLeast(1f)
    val scaleX = availableWidth / ((maxX - minX).coerceAtLeast(1e-7) * tilePx)
    val scaleY = availableHeight / ((maxY - minY).coerceAtLeast(1e-7) * tilePx)
    val zoom = if (positions.size == 1) 6.2f else
        (ln(min(scaleX, scaleY)) / ln(2.0)).toFloat().coerceIn(MIN_ZOOM, maxZoom)
    val worldPx = tilePx * 2.0.pow(zoom.toDouble())
    val visibleCenterY = (top + bottom) / 2f
    val centerY = (minY + maxY) / 2.0 + (viewport.heightPx / 2f - visibleCenterY) / worldPx
    return FootprintFitTarget(wrapNormX((minX + maxX) / 2.0), centerY.coerceIn(0.08, 0.92), zoom)
}

@Stable
class SlippyMapCameraState(
    initialLat: Double = CHINA_DEFAULT_LAT,
    initialLon: Double = CHINA_DEFAULT_LON,
    initialZoom: Float = CHINA_DEFAULT_ZOOM
) {
    var centerX by mutableDoubleStateOf(lonToNormX(initialLon))
    var centerY by mutableDoubleStateOf(latToNormY(initialLat).coerceIn(0.08, 0.92))
    var zoom by mutableFloatStateOf(initialZoom.coerceIn(MIN_ZOOM, MAX_ZOOM))

    private var animationJob: Job? = null

    fun cancelAnimation() {
        animationJob?.cancel()
        animationJob = null
    }

    fun panByPixels(dxPx: Float, dyPx: Float, tileSizePx: Float) {
        if (tileSizePx <= 1f || !dxPx.isFinite() || !dyPx.isFinite()) return
        val worldPx = tileSizePx * 2.0.pow(zoom.toDouble())
        if (worldPx <= 1.0) return
        centerX = wrapNormX(centerX - dxPx / worldPx)
        centerY = (centerY - dyPx / worldPx).coerceIn(0.06, 0.94)
    }

    fun zoomAroundScreenPoint(
        zoomFactor: Float,
        centroidX: Float,
        centroidY: Float,
        viewportWidthPx: Float,
        viewportHeightPx: Float,
        tileSizePx: Float
    ) {
        if (!zoomFactor.isFinite() || zoomFactor <= 0f || tileSizePx <= 1f) return
        val oldZoom = zoom
        val newZoom = (oldZoom + (ln(zoomFactor.toDouble()) / ln(2.0)).toFloat()).coerceIn(MIN_ZOOM, MAX_ZOOM)
        if (newZoom == oldZoom) return

        val oldWorldPx = tileSizePx * 2.0.pow(oldZoom.toDouble())
        val newWorldPx = tileSizePx * 2.0.pow(newZoom.toDouble())
        val dxFromCenter = centroidX - viewportWidthPx / 2f
        val dyFromCenter = centroidY - viewportHeightPx / 2f

        val focusWorldX = centerX + dxFromCenter / oldWorldPx
        val focusWorldY = centerY + dyFromCenter / oldWorldPx

        zoom = newZoom
        centerX = wrapNormX(focusWorldX - dxFromCenter / newWorldPx)
        centerY = (focusWorldY - dyFromCenter / newWorldPx).coerceIn(0.06, 0.94)
    }

    fun animateZoomBy(scope: CoroutineScope, deltaZoom: Float) {
        val targetZoom = (zoom + deltaZoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
        animateToNorm(scope, centerX, centerY, targetZoom, durationMs = 280)
    }

    fun animateToLatLng(
        scope: CoroutineScope,
        lat: Double,
        lon: Double,
        targetZoom: Float = 5.6f,
        verticalBiasFraction: Float = 0.08f,
        durationMs: Int = 550,
        verticalOffsetPx: Float? = null,
        tileSizePx: Float = 256f
    ) {
        val tx = lonToNormX(lon)
        // Bias target slightly south so the pin sits cleanly above the bottom detail card
        val clampedZoom = targetZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val zoomScale = 2.0.pow(clampedZoom.toDouble())
        val extraYOffset = if (verticalOffsetPx != null) verticalOffsetPx.toDouble() / (tileSizePx.coerceAtLeast(1f) * zoomScale)
        else (verticalBiasFraction / zoomScale) * 0.45
        val ty = (latToNormY(lat) + extraYOffset).coerceIn(0.08, 0.92)
        animateToNorm(scope, tx, ty, clampedZoom, durationMs)
    }

    internal fun fitClusters(
        scope: CoroutineScope,
        clusters: List<LocationCluster>,
        viewport: FootprintFitViewport,
        durationMs: Int = 580,
        maxZoom: Float = 8.5f
    ) {
        if (clusters.isEmpty() || viewport.widthPx <= 0 || viewport.heightPx <= 0) return
        val target = calculateFootprintFit(
            clusters.map { lonToNormX(it.longitude) to latToNormY(it.latitude) },
            viewport,
            maxZoom = maxZoom
        )
        animateToNorm(scope, target.x, target.y, target.zoom, durationMs)
    }

    internal fun focusChinaRegion(
        scope: CoroutineScope,
        clusters: List<LocationCluster>,
        viewport: FootprintFitViewport? = null,
        durationMs: Int = 520
    ) {
        if (viewport != null && viewport.widthPx > 0 && viewport.heightPx > 0) {
            fitClusters(scope, clusters, viewport, durationMs, maxZoom = CHINA_MAX_FIT_ZOOM)
            return
        }
        val target = computeChinaFocusTarget(clusters)
        animateToLatLng(
            scope = scope,
            lat = target.lat,
            lon = target.lon,
            targetZoom = target.zoom,
            verticalBiasFraction = target.verticalBiasFraction,
            durationMs = durationMs
        )
    }

    fun isFramingChinaOverview(): Boolean {
        val chinaX = lonToNormX(CHINA_DEFAULT_LON)
        val chinaY = latToNormY(CHINA_DEFAULT_LAT)
        val inChinaBounds = abs(centerX - chinaX) < 0.095 && abs(centerY - chinaY) < 0.085
        return inChinaBounds && zoom in (CHINA_DEFAULT_ZOOM - 0.35f)..(CHINA_DEFAULT_ZOOM + 1.2f)
    }

    private fun animateToNorm(
        scope: CoroutineScope,
        targetX: Double,
        targetY: Double,
        targetZoom: Float,
        durationMs: Int
    ) {
        animationJob?.cancel()
        val startX = centerX
        val startY = centerY
        val startZoom = zoom

        // Pick shortest longitudinal path across the antimeridian
        var deltaX = targetX - startX
        if (deltaX > 0.5) deltaX -= 1.0
        if (deltaX < -0.5) deltaX += 1.0

        val deltaY = targetY - startY
        val deltaZ = targetZoom - startZoom

        animationJob = scope.launch {
            val anim = Animatable(0f)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
            ) {
                val t = value.toDouble()
                centerX = wrapNormX(startX + deltaX * t)
                centerY = (startY + deltaY * t).coerceIn(0.06, 0.94)
                zoom = (startZoom + deltaZ * value).coerceIn(MIN_ZOOM, MAX_ZOOM)
            }
        }
    }
}

@Composable
fun rememberSlippyMapCameraState(
    initialLat: Double = CHINA_DEFAULT_LAT,
    initialLon: Double = CHINA_DEFAULT_LON,
    initialZoom: Float = CHINA_DEFAULT_ZOOM
): SlippyMapCameraState {
    return rememberSaveable(saver = listSaver(
        save = { listOf(it.centerX, it.centerY, it.zoom.toDouble()) },
        restore = { saved ->
            SlippyMapCameraState(initialZoom = saved[2].toFloat()).apply {
                centerX = saved[0]
                centerY = saved[1]
            }
        }
    )) {
        SlippyMapCameraState(
            initialLat = initialLat,
            initialLon = initialLon,
            initialZoom = initialZoom
        )
    }
}

private const val MOBILE_BROWSER_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
private const val OSM_APP_UA =
    "SwipePPAndroid/1.0 (PhotoFootprintMap; +https://swipepp.app)"

private fun buildTileCandidates(style: FootprintMapStyle, z: Int, x: Int, y: Int): List<TileCandidate> {
    val sub = ((x + y) and 3)
    val amapHost = (sub % 4) + 1
    // Esri Canvas Light Gray Base + Reference: ultra-clean minimal editorial cartography (no API key, no watermark)
    val esriMinimalCanvas = TileCandidate(
        url = "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Light_Gray_Base/MapServer/tile/$z/$y/$x",
        overlayUrl = "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Light_Gray_Reference/MapServer/tile/$z/$y/$x",
        userAgent = MOBILE_BROWSER_UA,
        isGcj02 = false
    )
    val esriNatGeo = TileCandidate(
        url = "https://server.arcgisonline.com/ArcGIS/rest/services/NatGeo_World_Map/MapServer/tile/$z/$y/$x",
        userAgent = MOBILE_BROWSER_UA,
        isGcj02 = false
    )
    val esriWorldStreet = TileCandidate(
        url = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$z/$y/$x",
        userAgent = MOBILE_BROWSER_UA,
        isGcj02 = false
    )
    return when (style) {
        FootprintMapStyle.AMAP_ZH -> listOf(
            // Primary: AMap standard Chinese road & city map (crisp Chinese labels, works globally & in China)
            TileCandidate(
                url = "https://wprd0$amapHost.is.autonavi.com/appmaptile?x=$x&y=$y&z=$z&lang=zh_cn&size=1&scl=1&style=7",
                userAgent = MOBILE_BROWSER_UA,
                referer = "https://www.amap.com/",
                isGcj02 = true
            ),
            // Secondary: AMap web road map (style=8, scale=1 standard 256px PNG)
            TileCandidate(
                url = "https://webrd0$amapHost.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8&x=$x&y=$y&z=$z",
                userAgent = MOBILE_BROWSER_UA,
                referer = "https://www.amap.com/",
                isGcj02 = true
            ),
            // Fallback 1: Esri Minimalist Canvas (clean low-clutter international editorial basemap)
            esriMinimalCanvas,
            // Fallback 2: Esri World Street Map
            esriWorldStreet
        )

        FootprintMapStyle.GLOBAL -> listOf(
            // Primary: Esri Light Gray Canvas + Reference labels (editorial minimal cartography)
            esriMinimalCanvas,
            // Secondary: National Geographic editorial shaded atlas
            esriNatGeo,
            // Fallback 1: Esri World Street Map
            esriWorldStreet,
            // Fallback 2: AMap English road map
            TileCandidate(
                url = "https://wprd0$amapHost.is.autonavi.com/appmaptile?x=$x&y=$y&z=$z&lang=en&size=1&scl=1&style=7",
                userAgent = MOBILE_BROWSER_UA,
                referer = "https://www.amap.com/",
                isGcj02 = true
            )
        )

        FootprintMapStyle.OSM -> listOf(
            TileCandidate(
                url = "https://tile.openstreetmap.org/$z/$x/$y.png",
                userAgent = OSM_APP_UA,
                isGcj02 = false
            ),
            esriMinimalCanvas,
            esriWorldStreet
        )

        FootprintMapStyle.VECTOR -> emptyList()
    }
}

@Composable
internal fun InteractiveSlippyMap(
    clusters: List<LocationCluster>,
    selectedCluster: LocationCluster?,
    cameraState: SlippyMapCameraState,
    mapStyle: FootprintMapStyle,
    onSelectCluster: (LocationCluster) -> Unit,
    tileRetryTrigger: Int = 0,
    onTileStatusChanged: (MapTileStatus) -> Unit,
    modifier: Modifier = Modifier,
    onSelectGroup: (List<LocationCluster>) -> Unit,
    onBlankMapTap: () -> Unit = {},
    atlasFinish: FootprintAtlasFinish = FootprintAtlasFinish.EDITORIAL,
    showJourneyArcs: Boolean = true,
    neatlineTopSafePx: Float = 0f,
    neatlineBottomSafePx: Float = 0f
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val tileImageLoader = remember(context) { FlipYearImageLoaders.getMapTileImageLoader(context) }

    val tileCache = remember { MapTileCache<ImageBitmap>(MAX_RENDERED_TILES) }
    val reportTileStatus by rememberUpdatedState(onTileStatusChanged)
    val handleBlankMapTap by rememberUpdatedState(onBlankMapTap)

    // 山河图 100% 动态跟随画报主题（日光画廊 + 墨绿/镜黑/暖炭/靛夜 4 套暗房）与印制质感。
    val atlas = rememberAtlasColors(atlasFinish)
    val isDark = atlas.isDark
    val goldAccent = atlas.gold
    val reusableContinentPath = remember { Path() }
    val reusableArcPath = remember { Path() }
    val oceanGradient = remember(atlas) {
        Brush.verticalGradient(colors = listOf(atlas.ground, atlas.water))
    }
    val landFillColor = atlas.land
    val landStrokeColor = atlas.landStroke
    val tileColorFilter = atlas.tileFilter

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(oceanGradient)
            .testTag("footprint_interactive_map")
    ) {
        val viewportWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val viewportHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val baseTilePx = with(density) { BASE_TILE_DP.dp.toPx() }.coerceAtLeast(128f)

        val zoom = cameraState.zoom
        val minPinSeparationPx = with(density) {
            footprintPinSpacing(zoom, fontScale).dp.toPx()
        }
        val selectedSeparationPx = with(density) { 48.dp.toPx() }
        val singlePrintHeightPx = with(density) { 52.dp.toPx() }
        val stackPrintWidthPx = with(density) { PIN_GROUP_WIDTH_DP.dp.toPx() }
        val stackPrintHeightPx = with(density) { (pinGroupHeightDp(fontScale) - 4).dp.toPx() }
        val maxVisiblePins = footprintPinBudget(zoom)
        val centerX = cameraState.centerX
        val centerY = cameraState.centerY
        val worldPx = baseTilePx * 2.0.pow(zoom.toDouble())

        val minTileZoom = if (mapStyle == FootprintMapStyle.AMAP_ZH) 3 else 0
        val tileZoom = floor(zoom).toInt().coerceIn(minTileZoom, 15)
        val tileCount = 1 shl tileZoom
        val renderedTilePx = (baseTilePx * 2.0.pow((zoom - tileZoom).toDouble())).toFloat()
        val centerTileX = centerX * tileCount
        val centerTileY = centerY * tileCount
        val halfCols = viewportWidthPx / (2f * renderedTilePx)
        val halfRows = viewportHeightPx / (2f * renderedTilePx)
        val visibleTiles = remember(mapStyle, tileZoom, centerTileX, centerTileY, halfCols, halfRows) {
            val columns = floor(centerTileX - halfCols).toInt() until ceil(centerTileX + halfCols).toInt()
            val rows = max(0, floor(centerTileY - halfRows).toInt()) until
                min(tileCount, ceil(centerTileY + halfRows).toInt())
            if (mapStyle == FootprintMapStyle.VECTOR || columns.count() * rows.count() > MAX_RENDERED_TILES) {
                emptyList()
            } else {
                rows.flatMap { y ->
                    columns.map { x -> x to MapTileCoordinate(tileZoom, Math.floorMod(x, tileCount), y) }
                }
            }
        }
        val coordinates = remember(visibleTiles) { visibleTiles.mapTo(mutableSetOf()) { it.second } }
        val viewport = remember(mapStyle, coordinates) { MapTileViewport(mapStyle, coordinates, tileCache) }
        val tileStatus = viewport.status()
        LaunchedEffect(viewport, tileStatus) { reportTileStatus(tileStatus) }
        LaunchedEffect(viewport, tileRetryTrigger) { viewport.retryFailures() }

        val projectedMeta = remember(clusters, tileStatus.useGcj02) {
            clusters.map { cluster ->
                val (lat, lon) = if (tileStatus.useGcj02) {
                    wgs84ToGcj02(cluster.latitude, cluster.longitude)
                } else {
                    cluster.latitude to cluster.longitude
                }
                ProjectedClusterMeta(cluster, lonToNormX(lon), latToNormY(lat))
            }
        }

        fun projectToScreen(normX: Double, normY: Double): Offset {
            var dxNorm = normX - centerX
            if (dxNorm > 0.5) dxNorm -= 1.0
            if (dxNorm < -0.5) dxNorm += 1.0
            val sx = (viewportWidthPx / 2.0 + dxNorm * worldPx).toFloat()
            val sy = (viewportHeightPx / 2.0 + (normY - centerY) * worldPx).toFloat()
            return Offset(
                x = if (sx.isFinite()) sx else -10000f,
                y = if (sy.isFinite()) sy else -10000f
            )
        }

        // Gesture Surface: Pinch-to-zoom, pan, and double-tap zoom
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(viewportWidthPx, viewportHeightPx, baseTilePx) {
                    detectTransformGestures { centroid, pan, gestureZoom, _ ->
                        cameraState.cancelAnimation()
                        if (gestureZoom != 1f) {
                            cameraState.zoomAroundScreenPoint(
                                zoomFactor = gestureZoom,
                                centroidX = centroid.x,
                                centroidY = centroid.y,
                                viewportWidthPx = viewportWidthPx,
                                viewportHeightPx = viewportHeightPx,
                                tileSizePx = baseTilePx
                            )
                        }
                        if (pan != Offset.Zero) {
                            cameraState.panByPixels(pan.x, pan.y, baseTilePx)
                        }
                    }
                }
                .pointerInput(viewportWidthPx, viewportHeightPx, baseTilePx) {
                    detectTapGestures(
                        onTap = { handleBlankMapTap() },
                        onDoubleTap = { tapOffset ->
                            cameraState.cancelAnimation()
                            cameraState.zoomAroundScreenPoint(
                                zoomFactor = 2.0f,
                                centroidX = tapOffset.x,
                                centroidY = tapOffset.y,
                                viewportWidthPx = viewportWidthPx,
                                viewportHeightPx = viewportHeightPx,
                                tileSizePx = baseTilePx
                            )
                        }
                    )
                }
        ) {
            // Layer 1: Always-ready Vector World Atlas (zero per-frame trig, reused Path)
            // 摩登画报 · 金线网格底：经纬网全部为主题金细线（呼应 deco-app.html 山河图 0.28 网格）
            Canvas(modifier = Modifier.fillMaxSize()) {
                val gridColor = goldAccent.copy(alpha = if (isDark) 0.16f else 0.24f)
                val stepDeg = when {
                    zoom < 3f -> 30
                    zoom < 5f -> 15
                    zoom < 8f -> 5
                    else -> 2
                }
                for (lon in -180..180 step stepDeg) {
                    val nx = (lon + 180.0) / 360.0
                    val pt = projectToScreen(nx, centerY)
                    if (pt.x in -20f..(size.width + 20f)) {
                        drawLine(
                            color = gridColor,
                            start = Offset(pt.x, 0f),
                            end = Offset(pt.x, size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }
                for (lat in -60..75 step stepDeg) {
                    val ny = latToNormY(lat.toDouble())
                    val pt = projectToScreen(centerX, ny)
                    if (pt.y in -20f..(size.height + 20f)) {
                        drawLine(
                            color = if (lat == 0) goldAccent.copy(alpha = if (isDark) 0.32f else 0.40f) else gridColor,
                            start = Offset(0f, pt.y),
                            end = Offset(size.width, pt.y),
                            strokeWidth = if (lat == 0) 1.3.dp.toPx() else 1.dp.toPx()
                        )
                    }
                }

                val landFill = landFillColor
                val landStroke = landStrokeColor
                val strokeStyle = Stroke(
                    width = 1.1.dp.toPx(),
                    join = StrokeJoin.Round,
                    cap = StrokeCap.Round
                )

                for (worldShift in -1..1) {
                    for (polygon in WORLD_CONTINENTS_NORM) {
                        reusableContinentPath.rewind()
                        var started = false
                        var minX = Float.POSITIVE_INFINITY
                        var maxX = Float.NEGATIVE_INFINITY
                        var minY = Float.POSITIVE_INFINITY
                        var maxY = Float.NEGATIVE_INFINITY

                        for (ptNorm in polygon) {
                            val rawNormX = ptNorm.first + worldShift
                            val sx = (viewportWidthPx / 2.0 + (rawNormX - centerX) * worldPx).toFloat()
                            val sy = (viewportHeightPx / 2.0 + (ptNorm.second - centerY) * worldPx).toFloat()
                            if (sx.isFinite() && sy.isFinite()) {
                                if (sx < minX) minX = sx
                                if (sx > maxX) maxX = sx
                                if (sy < minY) minY = sy
                                if (sy > maxY) maxY = sy
                                if (!started) {
                                    reusableContinentPath.moveTo(sx, sy)
                                    started = true
                                } else {
                                    reusableContinentPath.lineTo(sx, sy)
                                }
                            }
                        }
                        if (started && maxX >= -20f && minX <= size.width + 20f && maxY >= -20f && minY <= size.height + 20f) {
                            reusableContinentPath.close()
                            // Subtle coastal water halo for offline editorial vector map
                            drawPath(
                                path = reusableContinentPath,
                                color = goldAccent.copy(alpha = if (isDark) 0.12f else 0.14f),
                                style = Stroke(width = 4.5.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
                            )
                            drawPath(path = reusableContinentPath, color = landFill)
                            drawPath(path = reusableContinentPath, color = landStroke, style = strokeStyle)
                        }
                    }
                }
            }

            // The vector atlas remains visible under any pending or failed tiles.
            coordinates.forEach { coordinate ->
                val batch = viewport.pendingBatch(coordinate)
                if (batch != null) {
                    key(coordinate) {
                        LaunchedEffect(viewport, batch) {
                            viewport.load(coordinate, batch) { style, tile ->
                                val candidates = buildTileCandidates(style, tile.zoom, tile.x, tile.y)
                                candidates.firstNotNullOfOrNull { candidate ->
                                    val baseRequest = ImageRequest.Builder(context)
                                        .data(candidate.url)
                                        .size(Size.ORIGINAL)
                                        .allowHardware(false)
                                        .addHeader("User-Agent", candidate.userAgent)
                                        .addHeader("Accept", "image/webp,image/png,image/*;q=0.8")
                                        .apply { candidate.referer?.let { addHeader("Referer", it) } }
                                        .build()
                                    val overlayUrl = candidate.overlayUrl
                                    if (overlayUrl == null) {
                                        val result = tileImageLoader.execute(baseRequest) as? SuccessResult
                                        result?.let { LoadedMapTile(it.drawable.toBitmap().asImageBitmap(), candidate.isGcj02) }
                                    } else {
                                        coroutineScope {
                                            val baseJob = async { tileImageLoader.execute(baseRequest) as? SuccessResult }
                                            val overlayRequest = ImageRequest.Builder(context)
                                                .data(overlayUrl)
                                                .size(Size.ORIGINAL)
                                                .allowHardware(false)
                                                .addHeader("User-Agent", candidate.userAgent)
                                                .addHeader("Accept", "image/png,image/*;q=0.8")
                                                .build()
                                            val overlayJob = async { tileImageLoader.execute(overlayRequest) as? SuccessResult }
                                            val baseRes = baseJob.await() ?: return@coroutineScope null
                                            val overlayRes = overlayJob.await()
                                            val baseBmp = baseRes.drawable.toBitmap()
                                            val combined = if (overlayRes != null) {
                                                val overlayBmp = overlayRes.drawable.toBitmap()
                                                val mutable = baseBmp.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
                                                android.graphics.Canvas(mutable).drawBitmap(
                                                    overlayBmp,
                                                    null,
                                                    android.graphics.Rect(0, 0, mutable.width, mutable.height),
                                                    null
                                                )
                                                mutable
                                            } else {
                                                baseBmp
                                            }
                                            LoadedMapTile(combined.asImageBitmap(), candidate.isGcj02)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            visibleTiles.forEach { (rawX, coordinate) ->
                val image = viewport.image(coordinate)
                if (image != null) {
                    key(rawX, coordinate) {
                        Image(
                            bitmap = image,
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            colorFilter = tileColorFilter,
                            modifier = Modifier.layout { measurable, _ ->
                                val left = viewportWidthPx / 2f + ((rawX - centerTileX) * renderedTilePx).toFloat()
                                val top = viewportHeightPx / 2f + ((coordinate.y - centerTileY) * renderedTilePx).toFloat()
                                val dim = ceil(renderedTilePx + 1.5f).toInt().coerceAtLeast(1)
                                val placeable = measurable.measure(Constraints.fixed(dim, dim))
                                layout(0, 0) { placeable.place(left.roundToInt(), top.roundToInt()) }
                            }
                        )
                    }
                }
            }

            // Layer 2.5: Editorial Vignette + Chronological Journey Arcs + Atlas Neatline & Graticule Ticks
            val journeyEdges = remember(projectedMeta, selectedCluster?.locationName, showJourneyArcs) {
                if (showJourneyArcs && projectedMeta.size >= 2) {
                    buildChronologicalJourneyEdges(
                        metas = projectedMeta,
                        selectedLocationName = selectedCluster?.locationName
                    )
                } else {
                    emptyList()
                }
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawEditorialAtlasVignette(
                    groundColor = atlas.ground,
                    isDark = isDark
                )
                if (journeyEdges.isNotEmpty()) {
                    drawAtlasJourneyArcs(
                        metas = projectedMeta,
                        edges = journeyEdges,
                        selectedLocationName = selectedCluster?.locationName,
                        goldColor = atlas.gold,
                        vermColor = atlas.verm,
                        isDark = isDark,
                        reusablePath = reusableArcPath,
                        project = ::projectToScreen
                    )
                }
                drawAtlasNeatlineAndGraticuleTicks(
                    zoom = zoom,
                    centerX = centerX,
                    centerY = centerY,
                    goldColor = atlas.gold,
                    isDark = isDark,
                    topSafePx = neatlineTopSafePx,
                    bottomSafePx = neatlineBottomSafePx,
                    project = ::projectToScreen
                )
            }

            // The photo prints, not an arbitrary geographic radius, decide which pins collide.
            val anchorBelowPx = with(density) { PIN_ANCHOR_BOTTOM_OFFSET_DP.dp.toPx() }
            val visiblePins = buildVisibleAggregatedPins(
                metas = projectedMeta,
                selectedLocationName = selectedCluster?.locationName,
                viewportWidthPx = viewportWidthPx,
                viewportHeightPx = viewportHeightPx,
                minSeparationPx = minPinSeparationPx,
                selectedSeparationPx = selectedSeparationPx,
                maxVisiblePins = maxVisiblePins,
                singleHeightPx = singlePrintHeightPx,
                groupWidthPx = stackPrintWidthPx,
                groupHeightPx = stackPrintHeightPx,
                project = ::projectToScreen
            )

            for (pin in visiblePins) {
                key(pin.stableKey) {
                    val grouped = pin.members.size > 1
                    val hitWidthDp = if (grouped) PIN_GROUP_WIDTH_DP else PIN_HIT_WIDTH_DP
                    val hitHeightDp = if (grouped) pinGroupHeightDp(density.fontScale) else PIN_HIT_HEIGHT_DP
                    val offsets = with(density) {
                        Offset(hitWidthDp.dp.toPx() * 0.5f, hitHeightDp.dp.toPx() - anchorBelowPx)
                    }
                    val spoken = if (grouped) {
                        stringResource(com.example.R.string.footprint_group_marker_a11y, pin.members.size,
                            pin.members.take(2).joinToString(", ") { it.locationName })
                    } else {
                        stringResource(com.example.R.string.footprint_single_pin_a11y,
                            pin.primaryCluster.locationName, pin.totalPhotosCount)
                    }
                    Box(
                        contentAlignment = Alignment.BottomCenter,
                        modifier = Modifier
                            .zIndex(if (pin.isSelected) 10f else 1f)
                            .size(width = hitWidthDp.dp, height = hitHeightDp.dp)
                            .offset { IntOffset((pin.screenX - offsets.x).roundToInt(), (pin.screenY - offsets.y).roundToInt()) }
                            .clickable(role = Role.Button) {
                                cameraState.cancelAnimation()
                                if (grouped) onSelectGroup(pin.members) else onSelectCluster(pin.primaryCluster)
                            }
                            .semantics { contentDescription = spoken }
                            .testTag("map_pin_${pin.primaryCluster.locationName}")
                    ) {
                        FootprintPinMarker(
                            cluster = pin.primaryCluster,
                            totalPhotosCount = pin.totalPhotosCount,
                            members = pin.members,
                            isSelected = pin.isSelected
                        )
                    }
                }
            }
        }
    }
}

private const val PIN_HIT_WIDTH_DP = 52f
private const val PIN_HIT_HEIGHT_DP = 60f
private const val PIN_GROUP_WIDTH_DP = 64f
private const val PIN_ANCHOR_BOTTOM_OFFSET_DP = 4f

private fun pinGroupHeightDp(fontScale: Float) = if (fontScale >= 1.3f) 92f else 77f

internal fun footprintPinSpacing(zoom: Float, fontScale: Float): Float =
    if (fontScale >= 1.3f) {
        if (zoom < 4.5f) 39f else 38f
    } else {
        if (zoom < 4.5f) 36f else 35f
    }

internal fun footprintPinBudget(zoom: Float): Int = when {
    zoom < 4.5f -> 32
    zoom < 7.5f -> 44
    else -> 52
}

private data class MapPinCandidate(
    val cluster: LocationCluster,
    val screenX: Float,
    val screenY: Float,
    val selected: Boolean,
    val onScreen: Boolean,
    val members: MutableList<LocationCluster> = mutableListOf(cluster)
)

/**
 * Place each displayed print at its real projected anchor. Only intersecting prints
 * aggregate; when a stack first grows a wider caption, resolve any new collision with
 * the actual enlarged print, not with the invisible bounds of its former members.
 */
internal fun buildVisibleAggregatedPins(
    metas: List<ProjectedClusterMeta>,
    selectedLocationName: String?,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    minSeparationPx: Float,
    selectedSeparationPx: Float = minSeparationPx * 1.2f,
    maxVisiblePins: Int = 16,
    singleHeightPx: Float = minSeparationPx,
    groupWidthPx: Float = minSeparationPx,
    groupHeightPx: Float = singleHeightPx,
    project: (Double, Double) -> Offset
): List<DisplayedMapPin> {
    if (metas.isEmpty() || maxVisiblePins <= 0) return emptyList()

    val margin = maxOf(groupWidthPx * 0.5f, groupHeightPx, singleHeightPx)
    val candidates = metas.mapNotNull { meta ->
        val pos = project(meta.normX, meta.normY)
        if (!pos.x.isFinite() || !pos.y.isFinite() ||
            pos.x !in -margin..viewportWidthPx + margin || pos.y !in -margin..viewportHeightPx + margin
        ) return@mapNotNull null
        MapPinCandidate(meta.cluster, pos.x, pos.y,
            meta.cluster.locationName == selectedLocationName,
            pos.x in 0f..viewportWidthPx && pos.y in 0f..viewportHeightPx)
    }.sortedWith(
        compareByDescending<MapPinCandidate> { it.onScreen }
            .thenByDescending { it.selected }
            .thenByDescending { it.cluster.photos.size }
            .thenBy { it.cluster.locationName }
    )

    fun width(pin: MapPinCandidate): Float = when {
        pin.members.size > 1 -> maxOf(groupWidthPx, if (pin.selected) selectedSeparationPx else 0f)
        pin.selected -> selectedSeparationPx
        else -> minSeparationPx
    }
    fun height(pin: MapPinCandidate): Float = when {
        pin.members.size > 1 -> groupHeightPx
        pin.selected -> maxOf(singleHeightPx, selectedSeparationPx)
        else -> singleHeightPx
    }
    fun collides(a: MapPinCandidate, b: MapPinCandidate): Boolean =
        abs(a.screenX - b.screenX) < (width(a) + width(b)) / 2f &&
            // Both prints are bottom-anchored; use the height of the lower one.
            abs(a.screenY - b.screenY) < if (a.screenY >= b.screenY) height(a) else height(b)
    fun distance(a: MapPinCandidate, b: MapPinCandidate): Float {
        val dx = a.screenX - b.screenX
        val dy = a.screenY - b.screenY
        return dx * dx + dy * dy
    }
    val accepted = ArrayList<MapPinCandidate>(min(candidates.size, maxVisiblePins))
    for (candidate in candidates) {
        var hit: MapPinCandidate? = null
        var nearest = Float.POSITIVE_INFINITY
        for (pin in accepted) {
            if (!collides(pin, candidate)) continue
            val dist = distance(pin, candidate)
            val previous = hit
            if (previous == null || (pin.selected && !previous.selected) ||
                (pin.selected == previous.selected && dist < nearest)
            ) {
                hit = pin
                nearest = dist
            }
        }
        val hitPin = hit
        if (hitPin == null) {
            if (accepted.size < maxVisiblePins && candidate.onScreen) accepted.add(candidate)
            continue
        }
        val grown = hitPin.members.size == 1
        hitPin.members.addAll(candidate.members)
        if (grown && (groupWidthPx > minSeparationPx || groupHeightPx > singleHeightPx)) {
            // A selected print must keep its anchor. Otherwise the earlier priority
            // winner remains the stack center, keeping it stable while the map pans.
            val collisions = accepted.filter { it !== hitPin && collides(hitPin, it) }
            // If the larger print now touches the selected anchor, put the stack there
            // rather than obscuring the current selection.
            val owner = collisions.firstOrNull { it.selected } ?: hitPin
            if (owner !== hitPin) {
                owner.members.addAll(hitPin.members)
                accepted.remove(hitPin)
            }
            accepted.filter { it !== owner && collides(owner, it) }.forEach {
                owner.members.addAll(it.members)
                accepted.remove(it)
            }
        }
    }

    return accepted.map { pin ->
        DisplayedMapPin(
            stableKey = pin.cluster.locationName,
            primaryCluster = pin.cluster,
            members = pin.members.toList(),
            mergedClustersCount = pin.members.size,
            totalPhotosCount = pin.members.sumOf { it.photos.size },
            totalUnreviewedCount = pin.members.sumOf { it.unreviewedCount },
            screenX = pin.screenX,
            screenY = pin.screenY,
            isSelected = pin.members.any { it.locationName == selectedLocationName }
        )
    }
}

private fun formatCompactPinCount(count: Int): String {
    return when {
        count >= 10_000 -> String.format("%.1fw", count / 10_000.0)
        count >= 1_000 -> String.format("%.1fk", count / 1_000.0)
        else -> count.toString()
    }
}

@Composable
private fun FootprintPinMarker(
    cluster: LocationCluster,
    totalPhotosCount: Int,
    members: List<LocationCluster>,
    isSelected: Boolean
) {
    val palette = LocalFlipYearPalette.current
    val gold = palette.decoGold
    val verm = palette.decoVerm
    val mat = palette.decoMat
    val inkOnGround = palette.decoInkOnGround
    val cream = DecoPaperCream
    val isGroup = members.size > 1

    val thumbSize by animateDpAsState(
        targetValue = if (isSelected && !isGroup) 46.dp else 38.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "map_pin_thumb_size"
    )
    // 画片圆角 2~4dp（不用 22dp 大圆角）
    val cornerRadius = 3.dp
    val innerCornerRadius = 2.dp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(bottom = 1.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = PIN_HIT_WIDTH_DP.dp, height = thumbSize + 8.dp)
                .then(
                    if (isSelected) {
                        // 选中印记：金 0.30 晕圈（deco-app.html 0 0 0 4px goldDim(0.3)）
                        Modifier.border(
                            width = 3.5.dp,
                            color = gold.copy(alpha = 0.30f),
                            shape = RoundedCornerShape(cornerRadius + 2.dp)
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            // One offset paper edge says "stack" without loading a second image.
            if (isGroup) {
                val backPrint = RoundedCornerShape(cornerRadius)
                Box(
                    Modifier.size(thumbSize).offset(x = 3.dp, y = (-3).dp)
                        .clip(backPrint).background(mat)
                        .border(1.dp, gold.copy(alpha = 0.65f), backPrint)
                )
            }
            // 山河图印记：朱红底片框 + 纸黄细边照片（原型 52px 朱红画片）。
            Box(
                modifier = Modifier
                    .size(thumbSize)
                    .shadow(
                        elevation = if (isSelected) 9.dp else 4.dp,
                        shape = RoundedCornerShape(cornerRadius),
                        ambientColor = Color.Black.copy(alpha = 0.40f),
                        spotColor = Color.Black.copy(alpha = 0.55f)
                    )
                    .clip(RoundedCornerShape(cornerRadius))
                    .background(verm)
                    .then(
                        if (isSelected) Modifier.border(1.5.dp, gold, RoundedCornerShape(cornerRadius))
                        else Modifier
                    )
                    .padding(3.dp)
                    .border(1.5.dp, cream, RoundedCornerShape(1.dp))
                    .padding(1.5.dp)
            ) {
                PhotoArtwork(
                    photo = cluster.coverPhoto,
                    contentDescription = null,
                    showVideoBadge = false,
                    showFormatBadge = false,
                    downsampleTier = ImageDownsampleTier.MICRO_THUMB,
                    targetSizePx = 112,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(innerCornerRadius))
                )
            }

            // The group label counts places, never photos. TalkBack retains the exact counts.
            val countShape = RoundedCornerShape(2.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-2).dp, y = 1.dp)
                    .clip(countShape)
                    .background(cream)
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = if (isGroup) {
                        stringResource(com.example.R.string.footprint_cluster_pin_compact_count, formatCompactPinCount(members.size))
                    } else formatCompactPinCount(totalPhotosCount),
                    style = (if (isGroup) DecoType.Stamp else DecoType.Data)
                        .copy(fontSize = 9.5.sp, lineHeight = 11.sp),
                    maxLines = 1,
                    softWrap = false,
                    color = DecoInkDeep,
                    modifier = Modifier.clearAndSetSemantics { }
                )
            }
        }

        if (isGroup) {
            Column(
                Modifier.fillMaxWidth().padding(bottom = 2.dp).clip(RoundedCornerShape(2.dp))
                    .background(mat).border(1.dp, gold.copy(alpha = 0.62f), RoundedCornerShape(2.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp).clearAndSetSemantics { },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                members.take(2).forEach { place ->
                    Text(
                        text = place.locationName.substringAfterLast('·').substringAfterLast('・').trim(),
                        style = DecoType.Meta.copy(fontSize = 9.sp, lineHeight = 11.sp),
                        color = inkOnGround, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Delicate Pin Anchor Dot precisely aligned over lat/lon coordinate
        Box(
            modifier = Modifier
                .size(if (isSelected) 7.dp else 5.5.dp)
                .clip(CircleShape)
                .background(if (isSelected) gold else cream)
                .border(1.dp, verm, CircleShape)
        )
    }
}

// Simplified accurate world landmass polygons (latitude, longitude) for instant offline vector map rendering
private val WORLD_CONTINENTS: List<List<Pair<Double, Double>>> = listOf(
    // North America
    listOf(
        70.0 to -162.0, 71.0 to -135.0, 68.0 to -95.0, 60.0 to -64.0, 47.0 to -53.0,
        44.0 to -66.0, 39.0 to -74.0, 25.0 to -80.0, 29.0 to -85.0, 29.0 to -95.0,
        21.0 to -97.0, 21.0 to -87.0, 15.0 to -84.0, 9.0 to -78.0, 8.0 to -82.0,
        15.0 to -93.0, 23.0 to -106.0, 32.0 to -117.0, 41.0 to -124.0, 49.0 to -125.0,
        59.0 to -138.0, 60.0 to -152.0, 55.0 to -162.0, 63.0 to -165.0
    ),
    // Greenland
    listOf(
        82.0 to -35.0, 76.0 to -18.0, 66.0 to -35.0, 60.0 to -44.0,
        66.0 to -54.0, 76.0 to -68.0, 81.0 to -54.0
    ),
    // South America
    listOf(
        11.0 to -75.0, 10.0 to -62.0, 2.0 to -50.0, -5.0 to -35.0, -15.0 to -39.0,
        -23.0 to -42.0, -34.0 to -53.0, -42.0 to -64.0, -54.0 to -68.0, -52.0 to -74.0,
        -38.0 to -73.0, -18.0 to -71.0, -5.0 to -81.0, 5.0 to -77.0
    ),
    // Europe + Asia (Eurasia)
    listOf(
        36.0 to -9.0, 43.0 to -9.0, 48.0 to -4.0, 51.0 to 2.0, 54.0 to 9.0,
        58.0 to 6.0, 64.0 to 10.0, 71.0 to 26.0, 69.0 to 42.0, 71.0 to 68.0,
        74.0 to 105.0, 71.0 to 140.0, 66.0 to 176.0, 60.0 to 164.0, 51.0 to 156.0,
        54.0 to 140.0, 43.0 to 135.0, 35.0 to 129.0, 38.0 to 125.0, 40.0 to 121.0,
        35.0 to 120.0, 31.0 to 122.0, 23.0 to 117.0, 21.0 to 108.0, 12.0 to 109.0,
        10.0 to 105.0, 13.0 to 100.0, 2.0 to 103.0, 7.0 to 98.0, 16.0 to 96.0,
        22.0 to 89.0, 15.0 to 80.0, 8.0 to 77.0, 20.0 to 72.0, 25.0 to 66.0,
        25.0 to 57.0, 30.0 to 48.0, 22.0 to 59.0, 13.0 to 44.0, 29.0 to 35.0,
        31.0 to 34.0, 36.0 to 36.0, 36.0 to 27.0, 41.0 to 29.0, 38.0 to 23.0,
        45.0 to 14.0, 40.0 to 18.0, 38.0 to 15.0, 44.0 to 9.0, 43.0 to 3.0,
        36.0 to -5.0
    ),
    // Great Britain
    listOf(
        58.6 to -5.0, 57.7 to -1.8, 52.8 to 1.7, 50.8 to 0.3, 50.1 to -5.5, 54.5 to -3.5
    ),
    // Japan
    listOf(
        45.2 to 141.8, 43.2 to 145.4, 41.4 to 141.4, 38.3 to 141.5, 35.5 to 140.8,
        33.4 to 135.8, 31.2 to 130.6, 33.9 to 130.9, 36.8 to 137.0, 40.8 to 140.2
    ),
    // Taiwan
    listOf(
        25.3 to 121.6, 23.8 to 121.6, 21.9 to 120.8, 23.4 to 120.1, 25.1 to 121.2
    ),
    // Africa
    listOf(
        35.8 to -5.5, 37.0 to 10.5, 32.0 to 15.0, 31.5 to 25.0, 31.2 to 32.5,
        22.0 to 37.0, 11.8 to 43.5, 11.8 to 51.2, 2.0 to 45.0, -5.0 to 39.5,
        -15.0 to 40.5, -26.0 to 33.0, -34.5 to 20.0, -30.0 to 17.0, -17.0 to 11.8,
        -5.0 to 12.0, 4.0 to 9.5, 5.0 to -3.0, 5.0 to -10.5, 15.0 to -17.5,
        28.0 to -13.0
    ),
    // Madagascar
    listOf(
        -12.3 to 49.3, -15.5 to 50.3, -25.2 to 46.8, -24.5 to 43.7, -16.0 to 44.5
    ),
    // Australia
    listOf(
        -12.5 to 131.0, -11.0 to 142.5, -20.0 to 148.5, -28.0 to 153.5, -37.5 to 150.0,
        -38.5 to 141.0, -32.0 to 132.0, -34.5 to 115.0, -22.0 to 114.0, -16.0 to 123.0
    ),
    // New Zealand
    listOf(
        -34.5 to 173.0, -37.8 to 178.5, -41.5 to 175.3, -46.5 to 167.5, -42.5 to 171.2, -37.0 to 174.5
    ),
    // Borneo & Indonesia
    listOf(
        6.8 to 117.2, 1.0 to 118.8, -3.5 to 116.0, -2.5 to 110.2, 2.0 to 109.6
    ),
    listOf(
        5.5 to 95.3, 1.0 to 103.0, -5.8 to 105.8, -4.0 to 102.0, 1.5 to 98.0
    )
)

// Precomputed normalized Web Mercator vertices (zero trig overhead during map pan/zoom)
private val WORLD_CONTINENTS_NORM: List<List<Pair<Double, Double>>> = WORLD_CONTINENTS.map { poly ->
    poly.map { (lat, lon) -> lonToNormX(lon) to latToNormY(lat) }
}
