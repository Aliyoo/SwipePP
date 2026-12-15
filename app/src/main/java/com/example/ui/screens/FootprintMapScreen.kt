package com.example.ui.screens

import com.example.ui.components.AtlasGold
import com.example.ui.components.AtlasGround
import com.example.ui.components.AtlasGroundDeep
import com.example.ui.screens.issue.ArtText
import com.example.ui.screens.issue.EditorialText
import com.example.ui.screens.issue.MonoLine
import com.example.ui.screens.issue.DoubleRule
import com.example.ui.theme.MotionTokens
import com.example.ui.components.DecoIconSize
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.MediaAccessLevel
import com.example.data.ResolvedGeoLocation
import com.example.ui.components.FootprintFitViewport
import com.example.data.SameDayLocationMatch
import com.example.data.inferSameDayLocations
import com.example.sensor.rememberHapticEngine
import com.example.ui.CleanerSessionSpec
import com.example.ui.domain.LibraryDerivationEngine
import com.example.ui.domain.footprintFrameInsets
import com.example.ui.domain.footprintCleanerSpec
import com.example.ui.FlipYearUiState
import com.example.ui.BackgroundWorkKind
import com.example.ui.LocalDockTopYPx
import com.example.ui.LocalFloatingDockInset
import com.example.ui.LocalMemoryContinuityController
import com.example.ui.MediaFilter
import com.example.ui.OnlineMapRecovery
import com.example.ui.onlineMapRecovery
import com.example.ui.UNLOCATED_LOCATION_KEY
import com.example.ui.components.BatchLocationEditorSheet
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoPosterPanel
import com.example.ui.components.DecoSunburst
import com.example.ui.components.FootprintLocationScrubRail
import com.example.ui.components.FootprintMapStyle
import com.example.ui.components.FootprintScrubStop
import com.example.ui.components.GalleryActionButton
import com.example.ui.components.GalleryButtonTone
import com.example.ui.components.InteractiveSlippyMap
import com.example.ui.components.MapTileStatus
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.photoTransitionSource
import com.example.ui.components.PhotoDetailLightbox
import com.example.ui.components.computeChinaFocusTarget
import com.example.ui.components.formatStorageSize
import com.example.ui.components.formatVideoDuration
import com.example.ui.components.isInsideChinaMainland
import com.example.ui.components.rememberSlippyMapCameraState
import com.example.ui.theme.TimelineSortOrder
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoDataFontFamily
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.example.ui.theme.LocalFlipYearPalette
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

/**
 * 足迹地图 · 摩登画报（山河图）
 * 单线金框裁切山河图，框外沿用页面底色；金线经纬网格底 + 画片式地点照片印记；
 * 底部地点卡 + 朱红通栏双动作条（查看此地/整理此地）。磨砂 → 画报纸面 mat。
 * 功能基线（87a2cd3）：Web Mercator 瓦片 + 离线矢量、图源切换、瓦片重试、GPS 解析进度、
 * ACCESS_MEDIA_LOCATION 授权、地点快速跳转 chips、右侧控制栏、可拖拽展开详情卡、
 * 批量补全定位（同日推断）——入口、testTag、回调全部保留。
 */
@Composable
fun FootprintMapScreen(
    uiState: FlipYearUiState,
    onCleanLocation: (CleanerSessionSpec) -> Unit,
    onKeepPhoto: (PhotoItemEntity, Boolean) -> Unit,
    onTrashPhoto: (PhotoItemEntity) -> Unit,
    onRequestMediaLocationPermission: () -> Unit,
    onRetryScanDeviceMedia: () -> Unit = {},
    onTriggerGpsBackfill: (forceRescan: Boolean) -> Unit,
    onBatchManualLocation: (List<PhotoItemEntity>, String, Double, Double, Boolean) -> Unit = { _, _, _, _, _ -> },
    onBatchSameDayLocation: (List<SameDayLocationMatch>, Boolean) -> Unit = { _, _ -> },
    onGeocodeLocation: suspend (String) -> ResolvedGeoLocation? = { null },
    onToggleFavorite: (PhotoItemEntity, Boolean) -> Unit = { p, f -> onKeepPhoto(p, f) },
    onMediaFilterChanged: (MediaFilter) -> Unit = {},
    focusPhotoId: Long? = null,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val palette = LocalFlipYearPalette.current
    val ink = palette.decoInkOnGround
    val gold = palette.decoGold
    val verm = palette.decoVerm
    val mat = palette.decoMat
    // 纸黄 #EFE3C8 只压照片暗部与朱红底（可读性红线）
    val cream = DecoPaperCream
    val haptics = rememberHapticEngine()
    val floatingDockInset = LocalFloatingDockInset.current
    val memoryContinuityController = LocalMemoryContinuityController.current
    val memoryScope = memoryContinuityController?.current
    // 回忆范围下从筛选后的照片重新派生分组：同名地点跨月坐标不同时，
    // 仅过滤照片而保留整组平均坐标会让图钉落在回忆之外的位置。
    val scopedFootprint = remember(uiState.locationClusters, uiState.unlocatedPhotos, memoryScope) {
        if (memoryScope == null) {
            null
        } else {
            val allFootprintPhotos = uiState.locationClusters.flatMap { it.photos } + uiState.unlocatedPhotos
            LibraryDerivationEngine.buildLocationClustersAndUnlocatedLinear(
                allFootprintPhotos.filter(memoryScope::matches)
            )
        }
    }
    val clusters = scopedFootprint?.first ?: uiState.locationClusters
    val unlocatedPhotos = scopedFootprint?.second ?: uiState.unlocatedPhotos
    val locatedCount = remember(clusters) { clusters.sumOf { it.photos.size } }
    val totalVisibleCount = locatedCount + unlocatedPhotos.size

    var selectedLocationName by rememberSaveable { mutableStateOf<String?>(null) }
    var lightboxPhoto by remember { mutableStateOf<PhotoItemEntity?>(null) }
    var lightboxPhotos by remember { mutableStateOf<List<PhotoItemEntity>>(emptyList()) }
    var showBatchLocationSheet by remember { mutableStateOf(false) }
    var browseLocationKey by rememberSaveable { mutableStateOf<String?>(null) }
    var showMapLayerMenu by remember { mutableStateOf(false) }
    var showMediaFilterMenu by remember { mutableStateOf(false) }
    var showLocationOverview by rememberSaveable { mutableStateOf(false) }
    var groupedPlaceKeys by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    val groupedPlaces = remember(clusters, groupedPlaceKeys) {
        val byKey = clusters.associateBy { it.locationName }
        groupedPlaceKeys.mapNotNull(byKey::get)
    }
    var locationBookQuery by rememberSaveable { mutableStateOf("") }
    val locationBookListState = rememberLazyListState()
    var gridOpenedFromBook by rememberSaveable { mutableStateOf(false) }
    var overlayHeightPx by remember { mutableIntStateOf(0) }
    var entryHeightPx by remember { mutableIntStateOf(0) }
    var cardHeightPx by remember { mutableIntStateOf(0) }
    var mapHeightPx by remember { mutableIntStateOf(0) }
    var mapViewportSize by remember { mutableStateOf(IntSize.Zero) }
    var mapTopInRootPx by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current

    var mapStyleName by rememberSaveable { mutableStateOf(FootprintMapStyle.AMAP_ZH.name) }
    val mapStyle = remember(mapStyleName) {
        runCatching { FootprintMapStyle.valueOf(mapStyleName) }.getOrDefault(FootprintMapStyle.AMAP_ZH)
    }
    val context = LocalContext.current
    val networkAvailable = rememberMapNetworkAvailable(context)
    var tileRetryTrigger by remember { mutableIntStateOf(0) }
    var tileStatus by remember(mapStyle) { mutableStateOf(MapTileStatus()) }

    val scopeLabel = stringResource(when (uiState.mediaFilter) {
        MediaFilter.ALL -> R.string.footprint_media_all
        MediaFilter.PHOTOS -> R.string.media_filter_photos
        MediaFilter.VIDEOS -> R.string.media_filter_videos
    })
    val cleanerTitleTemplate = stringResource(R.string.footprint_clean_title)
    fun organize(locationKey: String, displayName: String, media: List<PhotoItemEntity>) {
        footprintCleanerSpec(
            String.format(cleanerTitleTemplate, displayName, scopeLabel),
            locationKey, media, uiState.mediaFilter
        )?.let(onCleanLocation)
    }

    val showingUnlocated = selectedLocationName == UNLOCATED_LOCATION_KEY && unlocatedPhotos.isNotEmpty()
    // Pin taps open a compact print. The card can then lift into a place detail.
    var isCardExpanded by rememberSaveable { mutableStateOf(false) }
    val selectedCluster = remember(clusters, selectedLocationName) {
        clusters.firstOrNull { it.locationName == selectedLocationName }
    }

    fun clearLocationSelection() {
        selectedLocationName = null
        isCardExpanded = false
    }

    // A filter can remove a previously selected place. Never select another
    // place on its behalf, or resurrect the old card when changing back.
    LaunchedEffect(clusters, unlocatedPhotos, selectedLocationName, uiState.isLoading) {
        if (!uiState.isLoading && selectedLocationName != null && !showingUnlocated && selectedCluster == null) {
            clearLocationSelection()
        }
    }

    val scrubStops = remember(clusters) {
        buildList(clusters.size) {
            clusters.forEach { cluster ->
                add(
                    FootprintScrubStop(
                        id = cluster.locationName,
                        displayName = cluster.locationName,
                        mediaCount = cluster.photos.size,
                        unreviewedCount = cluster.unreviewedCount,
                        totalBytes = cluster.totalBytes,
                        latitude = cluster.latitude,
                        longitude = cluster.longitude,
                        isUnlocated = false
                    )
                )
            }

        }
    }

    val activeStopIndex = remember(scrubStops, showingUnlocated, selectedCluster) {
        val idx = when {
            showingUnlocated -> scrubStops.indexOfFirst { it.isUnlocated }
            selectedCluster != null -> scrubStops.indexOfFirst { !it.isUnlocated && it.id == selectedCluster.locationName }
            else -> 0
        }
        idx.coerceAtLeast(0)
    }

    // Only indexes rows with gpsScanned = false (instant no-op once initial scan completes)
    LaunchedEffect(uiState.hasDeviceMedia, uiState.hasMediaLocationPermission) {
        if (uiState.hasDeviceMedia && !uiState.isIndexingGps) {
            onTriggerGpsBackfill(false)
        }
    }

    val initialTarget = remember(mapStyle) {
        if (mapStyle == FootprintMapStyle.AMAP_ZH) {
            computeChinaFocusTarget(clusters)
        } else {
            val first = clusters.firstOrNull()
            com.example.ui.components.MapCameraTarget(
                lat = first?.latitude ?: 35.4,
                lon = first?.longitude ?: 104.8,
                zoom = if (clusters.size > 1) 3.2f else 5.4f
            )
        }
    }
    val cameraState = rememberSlippyMapCameraState(
        initialLat = initialTarget.lat,
        initialLon = initialTarget.lon,
        initialZoom = initialTarget.zoom
    )

    // Tracks horizontal transition direction (+1 = forward/swipe-left, -1 = backward/swipe-right)
    var cardSlideDirection by remember { mutableIntStateOf(1) }

    val sheetReservePx = if (selectedCluster != null || showingUnlocated) maxOf(cardHeightPx, entryHeightPx) else entryHeightPx
    val navInsetPx = WindowInsets.navigationBars.getBottom(density)
    val dockReservePx = navInsetPx + with(density) { (floatingDockInset + 12.dp).toPx() }
    val safeDrawing = WindowInsets.safeDrawing
    val measuredDockTop = LocalDockTopYPx.current
    val frame = with(density) {
        footprintFrameInsets(
            mapTopInRootPx = mapTopInRootPx,
            mapHeightPx = mapHeightPx,
            safeTopInRootPx = safeDrawing.getTop(this),
            fallbackBottomInsetPx = safeDrawing.getBottom(this),
            dockTopInRootPx = measuredDockTop,
            topGapPx = 5.dp.roundToPx(),
            bottomGapPx = 7.dp.roundToPx()
        )
    }
    val overviewBottomOcclusion = maxOf(
        entryHeightPx + dockReservePx,
        navInsetPx + with(density) { (floatingDockInset + 112.dp).toPx() }
    )
    val fitViewport = FootprintFitViewport(
        widthPx = mapViewportSize.width.toFloat(),
        heightPx = mapViewportSize.height.toFloat(),
        insetTopPx = (overlayHeightPx - frame.topPx).coerceAtLeast(0).toFloat(),
        insetBottomPx = (overviewBottomOcclusion - frame.bottomPx).coerceAtLeast(0f),
        units = density
    )
    val focusCluster = remember(clusters, focusPhotoId) {
        focusPhotoId?.let { id -> clusters.firstOrNull { place -> place.photos.any { it.id == id && it.canReadCaption() } } }
    }
    var hasAutoFitted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(clusters.size, mapViewportSize, overlayHeightPx, focusCluster, uiState.isLoading) {
        if (clusters.isNotEmpty() && !hasAutoFitted && mapViewportSize != IntSize.Zero && overlayHeightPx > 0) {
            if (focusPhotoId != null && focusCluster == null && uiState.isLoading) return@LaunchedEffect
            hasAutoFitted = true
            if (focusCluster != null) {
                selectedLocationName = focusCluster.locationName
                cameraState.animateToLatLng(scope = scope, lat = focusCluster.latitude,
                    lon = focusCluster.longitude, targetZoom = 11f,
                    durationMs = if (com.example.ui.theme.isReducedMotionEnabled(context)) 0 else 350,
                    verticalOffsetPx = 0f, tileSizePx = with(density) { 256.dp.toPx() })
            } else if (mapStyle == FootprintMapStyle.AMAP_ZH) {
                cameraState.focusChinaRegion(scope, clusters, viewport = fitViewport, durationMs = 450)
            } else {
                cameraState.fitClusters(scope, clusters, fitViewport, durationMs = 450)
            }
        }
    }

    val cameraOffsetPx = if (mapHeightPx > 0) {
        val usableTop = maxOf(frame.topPx, overlayHeightPx)
        val usableBottom = maxOf(frame.bottomPx.toFloat(), sheetReservePx + dockReservePx)
        val lowerOcclusion = usableBottom - frame.bottomPx
        val upperOcclusion = usableTop - frame.topPx
        ((lowerOcclusion - upperOcclusion) * 0.5f)
            .coerceIn(-mapHeightPx * 0.18f, mapHeightPx * 0.24f)
    } else 0f
    val commitFootprintStop: (FootprintScrubStop, Int?) -> Unit = { stop, directionOverride ->
        val targetIdx = scrubStops.indexOfFirst { it.id == stop.id }
        cardSlideDirection = directionOverride ?: when {
            targetIdx >= 0 && targetIdx != activeStopIndex -> if (targetIdx > activeStopIndex) 1 else -1
            else -> cardSlideDirection
        }
        if (selectedLocationName != stop.id) isCardExpanded = false
        selectedLocationName = stop.id
        if (!stop.isUnlocated) {
            cameraState.animateToLatLng(
                scope = scope,
                lat = stop.latitude,
                lon = stop.longitude,
                targetZoom = 6.8f,
                verticalOffsetPx = cameraOffsetPx,
                tileSizePx = with(density) { 256.dp.toPx() }
            )
        }
    }

    val stepFootprintStop: (Int) -> Unit = { delta ->
        if (activeStopIndex in scrubStops.indices) {
            val nextIdx = (activeStopIndex + delta).coerceIn(0, scrubStops.lastIndex)
            haptics.bookshelfDetent()
            if (nextIdx != activeStopIndex) commitFootprintStop(scrubStops[nextIdx], delta)
        }
    }

    fun openPlaceMedia(key: String, fromBook: Boolean = false) {
        cameraState.cancelAnimation()
        gridOpenedFromBook = fromBook
        showLocationOverview = false
        browseLocationKey = key
    }
    val openUnlocated = {
        cameraState.cancelAnimation()
        showLocationOverview = false
        selectedLocationName = UNLOCATED_LOCATION_KEY
        isCardExpanded = true
    }
    val fitFootprints = {
        showLocationOverview = false
        clearLocationSelection()
        if (mapStyle == FootprintMapStyle.AMAP_ZH &&
            (!clusters.any { !isInsideChinaMainland(it.latitude, it.longitude) } || !cameraState.isFramingChinaOverview())
        ) cameraState.focusChinaRegion(scope, clusters, viewport = fitViewport)
        else cameraState.fitClusters(scope, clusters, fitViewport)
        Unit
    }
    val filterOptions = listOf(
        MediaFilter.ALL to R.string.gallery_filter_all,
        MediaFilter.PHOTOS to R.string.media_filter_photos,
        MediaFilter.VIDEOS to R.string.media_filter_videos
    )
    val changeFilter: (MediaFilter) -> Unit = { filter ->
        if (filter != uiState.mediaFilter) {
            groupedPlaceKeys = arrayListOf()
            clearLocationSelection()
            onMediaFilterChanged(filter)
        }
        showMediaFilterMenu = false
    }

    BackHandler(
        enabled = selectedLocationName != null && browseLocationKey == null && lightboxPhoto == null &&
            !showLocationOverview && groupedPlaceKeys.isEmpty() && !showBatchLocationSheet
    ) {
        if (isCardExpanded) isCardExpanded = false else clearLocationSelection()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned {
                mapHeightPx = it.size.height
                mapTopInRootPx = it.positionInRoot().y
            }
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    colors = listOf(AtlasGround, AtlasGroundDeep)
                )
            )
    ) {
        // The map viewport, rounded clip, and border share one box. Outside it,
        // the screen's single paper background reaches the system bars and dock.
        val frameShape = RoundedCornerShape(2.dp)
        Box(
            Modifier.fillMaxSize()
                .padding(
                    start = 7.dp,
                    end = 7.dp,
                    top = with(density) { frame.topPx.toDp() },
                    bottom = with(density) { frame.bottomPx.toDp() }
                )
                .clip(frameShape)
                .border(1.dp, AtlasGold.copy(alpha = 0.6f), frameShape)
                .testTag("footprint_map_frame")
        ) {
            InteractiveSlippyMap(
                clusters = clusters,
                selectedCluster = selectedCluster,
                cameraState = cameraState,
                mapStyle = mapStyle,
                onSelectCluster = { cluster ->
                    if (selectedLocationName != cluster.locationName) isCardExpanded = false
                    selectedLocationName = cluster.locationName
                },
                onSelectGroup = { places ->
                    groupedPlaceKeys = ArrayList(places.map { it.locationName })
                },
                onBlankMapTap = ::clearLocationSelection,
                tileRetryTrigger = tileRetryTrigger,
                onTileStatusChanged = { tileStatus = it },
                modifier = Modifier.fillMaxSize().onSizeChanged { mapViewportSize = it }
            )
        }

        // Editorial map title and directly actionable media scope.
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .onSizeChanged { overlayHeightPx = it.height }
                .statusBarsPadding()
                .padding(top = 11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier.padding(start = 12.dp, end = 16.dp).fillMaxWidth()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(AtlasGround.copy(alpha = 0.72f), Color.Transparent)
                        )
                    )
                    .testTag("footprint_compact_toolbar")
            ) {
                BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                    val showSegments = maxWidth >= 316.dp && density.fontScale < 1.30f
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 58.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(
                            Modifier.weight(1f).padding(vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            MonoLine("山河图 · ATLAS", AtlasGold)
                            ArtText(
                                text = "足迹",
                                style = EditorialText.disp(42.sp, cream, spacing = 8.sp).copy(lineHeight = 50.sp),
                                color = cream
                            )
                            MonoLine(
                                "${clusters.size} 处 · $locatedCount 张",
                                cream.copy(alpha = 0.7f)
                            )
                        }
                        if (showSegments) {
                            Row(
                                modifier = Modifier.selectableGroup(),
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                filterOptions.forEach { (filter, label) ->
                                    val active = filter == uiState.mediaFilter
                                    val segmentShape = RoundedCornerShape(3.dp)
                                    Box(
                                        Modifier.sizeIn(minWidth = 52.dp, minHeight = 48.dp)
                                            .clip(segmentShape)
                                            .selectable(active, role = Role.Tab) { changeFilter(filter) }
                                            .testTag("map_filter_${filter.name.lowercase(Locale.ROOT)}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            Modifier.matchParentSize().padding(vertical = 7.dp)
                                                .clip(segmentShape)
                                                .background(if (active) AtlasGold.copy(alpha = 0.22f) else Color.Transparent)
                                                .border(1.dp, AtlasGold.copy(alpha = if (active) 0.70f else 0.32f), segmentShape)
                                        )
                                        Text(stringResource(label), color = cream, style = DecoType.Action,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                                    }
                                }
                            }
                        } else {
                            Box {
                                val filterLabel = stringResource(when (uiState.mediaFilter) {
                                    MediaFilter.ALL -> R.string.footprint_atlas_filter_all
                                    MediaFilter.PHOTOS -> R.string.footprint_filter_photos_active
                                    MediaFilter.VIDEOS -> R.string.footprint_filter_videos_active
                                })
                                Row(
                                    Modifier.heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(AtlasGold.copy(alpha = 0.16f))
                                        .border(1.dp, AtlasGold.copy(alpha = 0.56f), RoundedCornerShape(3.dp))
                                        .clickable(role = Role.Button) { showMediaFilterMenu = true }
                                        .padding(horizontal = 9.dp).testTag("footprint_filter_menu"),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(filterLabel, style = DecoType.Action, color = cream)
                                    DecoIcon(DecoIconKind.CHEVRON_DOWN, cream, iconSize = 16.dp)
                                }
                                DropdownMenu(expanded = showMediaFilterMenu, onDismissRequest = { showMediaFilterMenu = false }) {
                                    filterOptions.forEach { (filter, label) ->
                                        val active = filter == uiState.mediaFilter
                                        DropdownMenuItem(
                                            text = { Text(stringResource(label), style = DecoType.Action) },
                                            trailingIcon = if (active) {{ DecoIcon(DecoIconKind.CHECK, AtlasGold, iconSize = 16.dp) }} else null,
                                            onClick = { changeFilter(filter) },
                                            modifier = Modifier.semantics { selected = active }
                                                .testTag("map_filter_${filter.name.lowercase(Locale.ROOT)}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (memoryScope != null) {
                DecoPosterPanel(
                    radius = 3.dp,
                    borderAlpha = 0.34f,
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .testTag("map_memory_context_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 40.dp)
                            .padding(start = 11.dp, end = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        DecoIcon(DecoIconKind.ALBUM, gold, iconSize = 15.dp)
                        Text(
                            text = stringResource(R.string.memory_context_banner, memoryScope.title),
                            style = DecoType.Action,
                            color = ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { memoryContinuityController?.clear() },
                            modifier = Modifier.heightIn(min = 40.dp).testTag("map_clear_memory_context")
                        ) {
                            Text(stringResource(R.string.memory_context_clear), style = DecoType.Action, color = verm)
                        }
                    }
                }
            }

            val gpsIndexFailure = uiState.backgroundWorkFailures[BackgroundWorkKind.GPS]
            val showMediaStateCard = uiState.mediaAccessLevel != MediaAccessLevel.FULL ||
                uiState.isLoading || uiState.isScanningDevice || uiState.scanError != null ||
                (uiState.hasDeviceMedia && !uiState.hasMediaLocationPermission) ||
                (gpsIndexFailure != null && uiState.hasMediaLocationPermission)
            if (showMediaStateCard) {
                DecoPosterPanel(
                    borderAlpha = 0.70f,
                    shadowElevation = 6.dp,
                    modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("footprint_media_index_state")
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val mediaStateText = when {
                            uiState.mediaAccessLevel == MediaAccessLevel.NONE && uiState.hasSamplePhotos ->
                                stringResource(R.string.map_media_permission_sample)
                            uiState.mediaAccessLevel == MediaAccessLevel.NONE ->
                                stringResource(R.string.map_media_permission_needed)
                            uiState.mediaAccessLevel == MediaAccessLevel.PARTIAL ->
                                stringResource(R.string.map_media_partial_access, uiState.inaccessibleMediaCount)
                            uiState.isLoading || uiState.isScanningDevice ->
                                stringResource(R.string.map_media_scanning)
                            else -> null
                        }
                        mediaStateText?.let {
                            Text(it, style = DecoType.Meta, color = ink)
                        }
                        uiState.scanError?.let { error ->
                            val errorText = when (error.kind) {
                                com.example.ui.ScanErrorKind.PERMISSION_NONE -> R.string.scan_error_permission_none
                                com.example.ui.ScanErrorKind.PERMISSION_PARTIAL -> R.string.scan_error_permission_partial
                                com.example.ui.ScanErrorKind.IMAGE_QUERY_FAILED -> R.string.scan_error_images
                                com.example.ui.ScanErrorKind.VIDEO_QUERY_FAILED -> R.string.scan_error_videos
                                com.example.ui.ScanErrorKind.QUERY_FAILED -> R.string.scan_error_query_failed
                                com.example.ui.ScanErrorKind.IO_FAILED -> R.string.scan_error_io_failed
                                com.example.ui.ScanErrorKind.COMPRESSION_RECOVERY_FAILED -> R.string.scan_error_compression_recovery
                                com.example.ui.ScanErrorKind.TRASH_RECONCILIATION_FAILED -> R.string.scan_error_trash_reconciliation
                                com.example.ui.ScanErrorKind.UNKNOWN -> R.string.scan_error_unknown
                            }
                            Text(stringResource(errorText), style = DecoType.Meta, color = verm)
                        }
                        if (uiState.hasDeviceMedia && !uiState.hasMediaLocationPermission &&
                            uiState.mediaAccessLevel == MediaAccessLevel.FULL
                        ) {
                            Text(
                                stringResource(R.string.map_location_permission_title), style = DecoType.Meta,
                                color = ink, modifier = Modifier.testTag("footprint_location_permission_card")
                            )
                            Text(stringResource(R.string.map_location_permission_subtitle), style = DecoType.Meta, color = ink.copy(alpha = 0.78f))
                            TextButton(
                                onClick = onRequestMediaLocationPermission,
                                modifier = Modifier.testTag("footprint_grant_location_button")
                            ) {
                                Text(stringResource(R.string.action_authorize), style = DecoType.Action, color = verm)
                            }
                        }
                        if (uiState.mediaAccessLevel != MediaAccessLevel.FULL) {
                            GalleryActionButton(
                                text = stringResource(if (uiState.mediaAccessLevel == MediaAccessLevel.PARTIAL)
                                    R.string.action_grant_access_short else R.string.action_grant_media),
                                onClick = onRequestMediaLocationPermission,
                                tone = GalleryButtonTone.IMMERSIVE,
                                height = 42.dp,
                                shape = RoundedCornerShape(3.dp),
                                modifier = Modifier.testTag("map_request_media_access")
                            )
                        }
                        if (gpsIndexFailure != null && uiState.hasMediaLocationPermission) {
                            Text(
                                stringResource(R.string.map_gps_index_failed),
                                style = DecoType.Meta,
                                color = verm
                            )
                            TextButton(
                                onClick = { onTriggerGpsBackfill(true) },
                                modifier = Modifier.testTag("map_retry_gps_index")
                            ) {
                                Text(stringResource(R.string.action_reparse_location), style = DecoType.Action, color = verm)
                            }
                        }
                        if (uiState.scanError != null) {
                            TextButton(onClick = onRetryScanDeviceMedia, modifier = Modifier.testTag("map_retry_media_scan")) {
                                Text(stringResource(R.string.action_retry_scan), style = DecoType.Action, color = verm)
                            }
                        }
                    }
                }
            }

            if (uiState.isIndexingGps && uiState.gpsTotalCount > 0) {
                val progress = (uiState.gpsIndexedCount.toFloat() / uiState.gpsTotalCount.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                        .testTag("map_gps_progress"),
                    color = gold,
                    trackColor = mat
                )
            }

            val tileRecovery = onlineMapRecovery(
                usesOnlineTiles = mapStyle != FootprintMapStyle.VECTOR,
                networkAvailable = networkAvailable,
                loaded = tileStatus.loaded,
                failed = tileStatus.failed,
                pending = tileStatus.pending
            )
            val tileIssue = when (tileRecovery) {
                OnlineMapRecovery.NONE -> null
                OnlineMapRecovery.OFFLINE -> stringResource(R.string.map_tile_network_unavailable)
                OnlineMapRecovery.ALL_FAILED -> stringResource(R.string.map_tile_all_failed)
            }
            if (tileIssue != null) {
                DecoPosterPanel(
                    borderAlpha = 0.70f,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .testTag("map_tile_recovery_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tileIssue,
                                style = DecoType.Section,
                                color = ink
                            )
                            Text(
                                text = stringResource(if (!networkAvailable) R.string.map_tile_network_hint else R.string.map_tile_source_hint),
                                style = DecoType.Meta,
                                color = ink.copy(alpha = 0.82f)
                            )
                        }
                        if (tileRecovery == OnlineMapRecovery.ALL_FAILED) {
                            TextButton(
                                onClick = { tileRetryTrigger++ },
                                modifier = Modifier.testTag("map_tile_reload_button")
                            ) {
                                Text(stringResource(R.string.action_reload_short), style = DecoType.Action)
                            }
                        }
                        TextButton(
                            onClick = { mapStyleName = FootprintMapStyle.VECTOR.name },
                            modifier = Modifier.testTag("map_tile_switch_layer_button")
                        ) {
                            Text(stringResource(R.string.action_offline_vector), style = DecoType.Action, color = gold)
                        }
                    }
                }
            }

            if (!uiState.isIndexingGps && uiState.hasMediaLocationPermission && uiState.hasDeviceMedia && totalVisibleCount > 0 && locatedCount == 0) {
                DecoPosterPanel(
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .testTag("map_no_location_data_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.map_no_location_data),
                            style = DecoType.Section,
                            color = ink,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { onTriggerGpsBackfill(true) },
                            modifier = Modifier.testTag("map_reparse_location_button")
                        ) {
                            Text(stringResource(R.string.action_reparse_location), style = DecoType.Action, color = verm)
                        }
                    }
                }
            }
        }

        // Right-edge One-Handed Footprint Location Scrub Rail + Bottom-Left Map Zoom/Fit Controls
        val hasBottomCard = selectedCluster != null || showingUnlocated
        val controlsShiftYState = animateFloatAsState(
            targetValue = -sheetReservePx.toFloat(),
            animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
            label = "map_controls_clearance"
        )
        val topClearance = with(density) { overlayHeightPx.toDp() } + 8.dp
        val railBottomClearance = with(density) { (sheetReservePx + navInsetPx).toDp() } + floatingDockInset + 118.dp
        val railAvailablePx = mapHeightPx - with(density) { (topClearance + railBottomClearance).toPx() }
        if (scrubStops.size >= 2 && !showingUnlocated &&
            railAvailablePx >= with(density) { 72.dp.toPx() }
        ) {
            FootprintLocationScrubRail(
                stops = scrubStops,
                activeIndex = activeStopIndex,
                onCommitStop = { stop -> commitFootprintStop(stop, null) },
                topPadding = topClearance,
                bottomPadding = railBottomClearance,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }

        // Map utilities stay separate from the media filter and above the bottom surface.
        DecoPosterPanel(
            radius = 3.dp, borderAlpha = 0.32f, shadowElevation = 2.dp,
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding()
                .padding(end = 16.dp, bottom = 14.dp + floatingDockInset)
                .graphicsLayer { translationY = controlsShiftYState.value }
        ) {
            Column {
                Box {
                    IconButton(onClick = { showMapLayerMenu = true }, modifier = Modifier.size(48.dp).testTag("map_layer_toggle")) {
                        DecoIcon(DecoIconKind.LAYERS, ink, contentDescription =
                            stringResource(R.string.footprint_map_layer_label, mapStyle.label))
                    }
                    DropdownMenu(expanded = showMapLayerMenu, onDismissRequest = { showMapLayerMenu = false }) {
                        FootprintMapStyle.entries.forEach { style ->
                            val active = mapStyle == style
                            DropdownMenuItem(
                                text = { Text(style.label, style = DecoType.Action) },
                                trailingIcon = if (active) {{ DecoIcon(DecoIconKind.CHECK, gold, iconSize = 16.dp) }} else null,
                                onClick = { mapStyleName = style.name; showMapLayerMenu = false },
                                modifier = Modifier.semantics { selected = active }
                            )
                        }
                    }
                }
                if (clusters.isNotEmpty()) {
                    Box(Modifier.align(Alignment.CenterHorizontally).width(26.dp).height(1.dp).background(gold.copy(alpha = 0.28f)))
                    IconButton(onClick = fitFootprints, modifier = Modifier.size(48.dp).testTag("map_fit_all_button")) {
                        DecoIcon(DecoIconKind.CENTER_FOCUS, ink, contentDescription = stringResource(R.string.cd_map_fit_all))
                    }
                }
            }
        }

        if (clusters.isEmpty() && !showingUnlocated &&
            uiState.mediaAccessLevel == MediaAccessLevel.FULL &&
            uiState.hasMediaLocationPermission &&
            !uiState.isLoading && !uiState.isScanningDevice
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 36.dp)
            ) {
                // 放射太阳纹衬底（24 扇形 · 金 0.14）
                DecoSunburst(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 0.dp)
                        .size(230.dp),
                    opacity = 0.14f
                )
                DecoPosterPanel(
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(top = 26.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.LOCATION,
                            color = gold,
                            iconSize = 38.dp
                        )
                        Text(
                            text = if (unlocatedPhotos.isNotEmpty()) {
                                stringResource(R.string.footprint_unlocated_empty_count, unlocatedPhotos.size)
                            } else {
                                stringResource(R.string.footprint_no_located_media)
                            },
                            style = DecoType.Heading,
                            color = ink,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (unlocatedPhotos.isNotEmpty()) {
                                stringResource(R.string.footprint_unlocated_explanation)
                            } else {
                                stringResource(R.string.footprint_empty_explanation)
                            },
                            style = DecoType.Reading,
                            color = ink.copy(alpha = 0.82f),
                            textAlign = TextAlign.Center
                        )
                        if (unlocatedPhotos.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                GalleryActionButton(
                                    text = stringResource(R.string.footprint_batch_fill_location),
                                    leadingIconKind = DecoIconKind.EDIT_LOCATION,
                                    onClick = { showBatchLocationSheet = true },
                                    tone = GalleryButtonTone.IMMERSIVE,
                                    height = 46.dp,
                                    shape = RoundedCornerShape(3.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("empty_map_batch_location_button")
                                )
                                DecoGhostButton(
                                    text = stringResource(R.string.footprint_view_count, unlocatedPhotos.size),
                                    onClick = {
                                        selectedLocationName = UNLOCATED_LOCATION_KEY
                                    },
                                    modifier = Modifier.weight(0.85f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 底部可折叠画报详情卡（点击卡头或纵向拖拽展开/收起；选中有定位地点 或 无定位媒体清单）
        val activeStopKey = when {
            showingUnlocated -> UNLOCATED_LOCATION_KEY
            selectedCluster != null -> selectedCluster.locationName
            else -> null
        }
        val cardSwipeNudgeX = remember { Animatable(0f) }
        val maxSwipeNudgePx = with(density) { 20.dp.toPx() }
        val swipeTriggerThresholdPx = with(density) { 42.dp.toPx() }
        val expandThresholdPx = with(density) { 36.dp.toPx() }

        if (!hasBottomCard) {
            // 山河图底单（收起态）：纸黄底单露出把手和「所有地方」，点开是全部地点。
            Column(
                modifier = Modifier.align(Alignment.BottomCenter)
                    .widthIn(max = 600.dp).fillMaxWidth()
                    .padding(bottom = floatingDockInset)
                    .onSizeChanged { entryHeightPx = it.height }
                    .shadow(16.dp, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                    .background(DecoPaperCream)
                    .navigationBarsPadding()
                    .testTag("footprint_place_dock")
            ) {
                Box(
                    Modifier.align(Alignment.CenterHorizontally).padding(top = 9.dp)
                        .size(width = 36.dp, height = 4.dp).clip(RoundedCornerShape(2.dp))
                        .background(AtlasPaperInk.copy(alpha = 0.25f))
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).heightIn(min = 56.dp)
                            .clickable(role = Role.Button) {
                                cameraState.cancelAnimation()
                                showLocationOverview = true
                            }
                            .padding(horizontal = 4.dp, vertical = 4.dp).testTag("map_stats_pill"),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            stringResource(R.string.footprint_atlas_browse),
                            color = AtlasPaperInk,
                            style = EditorialText.disp(24.sp, AtlasPaperInk).copy(lineHeight = 32.sp),
                            maxLines = 1
                        )
                        MonoLine(
                            "${clusters.size} 处 · $locatedCount 张",
                            AtlasPaperGold,
                            Modifier.padding(bottom = 6.dp)
                        )
                    }
                    if (unlocatedPhotos.isNotEmpty()) {
                        Row(
                            Modifier.heightIn(min = 52.dp)
                                .clickable(role = Role.Button, onClick = openUnlocated)
                                .padding(horizontal = 6.dp, vertical = 5.dp).testTag("map_unlocated_direct"),
                            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.footprint_atlas_unlocated, unlocatedPhotos.size),
                                color = AtlasPaperInk, style = DecoType.Action)
                            DecoIcon(DecoIconKind.CHEVRON_RIGHT, AtlasPaperInk, iconSize = 16.dp)
                        }
                    }
                }
                DoubleRule(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp), color = AtlasPaperGold)
            }
        }

        AnimatedVisibility(
            visible = hasBottomCard && activeStopKey != null,
            enter = fadeIn(tween(MotionTokens.FADE_IN_MS, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(MotionTokens.PAGE_OUT_MS, easing = FastOutSlowInEasing)) { it / 3 },
            exit = fadeOut(tween(MotionTokens.FADE_OUT_MS)) +
                slideOutVertically(tween(MotionTokens.FADE_IN_MS)) { it / 3 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp + floatingDockInset)
        ) {
            val currentKey = activeStopKey ?: return@AnimatedVisibility
            val cardLiftY = remember(currentKey) { mutableFloatStateOf(0f) }
            var cardLiftSettleJob by remember(currentKey) { mutableStateOf<Job?>(null) }
            val expanded by rememberUpdatedState(isCardExpanded)
            val activeKey by rememberUpdatedState(currentKey)
            val goToPlaceMedia by rememberUpdatedState<(String) -> Unit>({ openPlaceMedia(it) })
            val cardStateLabel = stringResource(
                if (isCardExpanded) R.string.footprint_card_expanded else R.string.footprint_card_compact
            )
            val horizontalSwipeModifier = Modifier.pointerInput(scrubStops.size, activeStopIndex) {
                if (scrubStops.size < 2) return@pointerInput
                var totalDx = 0f
                detectHorizontalDragGestures(
                    onDragStart = {
                        totalDx = 0f
                        scope.launch { cardSwipeNudgeX.stop() }
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        totalDx += dragAmount
                        val damped = (totalDx * 0.24f).coerceIn(-maxSwipeNudgePx, maxSwipeNudgePx)
                        scope.launch { cardSwipeNudgeX.snapTo(damped) }
                    },
                    onDragCancel = {
                        scope.launch {
                            cardSwipeNudgeX.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 560f)
                            )
                        }
                    },
                    onDragEnd = {
                        val delta = when {
                            totalDx < -swipeTriggerThresholdPx -> +1
                            totalDx > swipeTriggerThresholdPx -> -1
                            else -> 0
                        }
                        if (delta != 0) {
                            stepFootprintStop(delta)
                        }
                        scope.launch {
                            cardSwipeNudgeX.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 560f)
                            )
                        }
                    }
                )
            }

            DecoPosterPanel(
                radius = 3.dp, borderAlpha = 0.30f, shadowElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { cardHeightPx = it.height }
                    .graphicsLayer {
                        translationX = cardSwipeNudgeX.value
                        translationY = cardLiftY.floatValue
                    }
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                    .pointerInput(currentKey, expandThresholdPx) {
                        var totalDrag = 0f
                        var beganExpanded = false
                        fun settleCardLift() {
                            cardLiftSettleJob?.cancel()
                            cardLiftSettleJob = scope.launch {
                                animate(
                                    initialValue = cardLiftY.floatValue,
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
                                ) { value, _ -> cardLiftY.floatValue = value }
                                cardLiftSettleJob = null
                            }
                        }
                        detectVerticalDragGestures(
                            onDragStart = {
                                cardLiftSettleJob?.cancel()
                                cardLiftSettleJob = null
                                totalDrag = 0f
                                beganExpanded = expanded
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                totalDrag += dragAmount
                                // 拖动过程先跟手抬升/压回；越过半程时卡片已开始连续展开，
                                // 拖回中线再松手仍可取消这次状态切换。
                                cardLiftY.floatValue = if (totalDrag < 0f) {
                                    (totalDrag * 0.24f).coerceIn(-30f, 0f)
                                } else {
                                    (totalDrag * 0.18f).coerceIn(0f, 18f)
                                }
                                if (!beganExpanded && totalDrag < -expandThresholdPx * 0.72f) {
                                    isCardExpanded = true
                                } else if (beganExpanded && totalDrag > expandThresholdPx * 0.72f) {
                                    isCardExpanded = false
                                }
                            },
                            onDragEnd = {
                                // 三段目的地：短拉停在展开卡，一次长拉直接进照片网格；下拉回到紧凑态。
                                val gridThresholdPx = expandThresholdPx * 4f
                                if (totalDrag < -gridThresholdPx) {
                                    goToPlaceMedia(activeKey)
                                } else if (totalDrag < -expandThresholdPx) {
                                    if (beganExpanded) goToPlaceMedia(activeKey)
                                    else isCardExpanded = true
                                } else if (totalDrag > expandThresholdPx) {
                                    isCardExpanded = false
                                } else {
                                    isCardExpanded = beganExpanded
                                }
                                settleCardLift()
                            },
                            onDragCancel = {
                                isCardExpanded = beganExpanded
                                settleCardLift()
                            }
                        )
                    }
                    .testTag(if (showingUnlocated) "unlocated_detail_card" else "location_detail_card")
            ) {
                AnimatedContent(
                    targetState = currentKey,
                    transitionSpec = {
                        val dir = if (cardSlideDirection >= 0) 1 else -1
                        (slideInHorizontally(
                            animationSpec = tween(MotionTokens.PAGE_OUT_MS, easing = FastOutSlowInEasing),
                            initialOffsetX = { fullWidth -> dir * (fullWidth * 0.36f).toInt() }
                        ) + fadeIn(tween(MotionTokens.FADE_IN_MS, easing = FastOutSlowInEasing))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(MotionTokens.FADE_IN_MS, easing = FastOutSlowInEasing),
                                targetOffsetX = { fullWidth -> -dir * (fullWidth * 0.32f).toInt() }
                            ) + fadeOut(tween(MotionTokens.FADE_OUT_MS))) using SizeTransform(clip = true)
                    },
                    label = "map_stop_card_horizontal_switch"
                ) { stopKey ->
                    if (stopKey == UNLOCATED_LOCATION_KEY) {
                        val unlocatedTitle = stringResource(R.string.timeline_no_location)
                        val unreviewedUnlocated = remember(unlocatedPhotos) {
                            unlocatedPhotos.count { it.photoStatus == PhotoStatus.UNREVIEWED }
                        }
                        val totalBytes = remember(unlocatedPhotos) { unlocatedPhotos.sumOf { it.fileSizeBytes } }
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = if (isCardExpanded) 8.dp else 2.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(horizontalSwipeModifier)
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button) { isCardExpanded = !isCardExpanded }
                            .semantics { stateDescription = cardStateLabel }
                            .testTag("footprint_location_expand"),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = unlocatedTitle,
                                style = DecoType.Heading,
                                color = ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isCardExpanded) Text(
                                text = stringResource(R.string.footprint_unlocated_summary, unlocatedPhotos.size, formatStorageSize(totalBytes)),
                                style = DecoType.Meta,
                                color = ink.copy(alpha = 0.82f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (!isCardExpanded) FootprintCompactPending(unreviewedUnlocated)
                        FootprintExpandCue(isCardExpanded, ink)
                    }

                    AnimatedVisibility(visible = isCardExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val orderedUnlocated = remember(unlocatedPhotos, uiState.timelineSortOrder) {
                                when (uiState.timelineSortOrder) {
                                    TimelineSortOrder.NEWEST_FIRST -> unlocatedPhotos.sortedByDescending { it.takenAtMillis }
                                    TimelineSortOrder.OLDEST_FIRST -> unlocatedPhotos.sortedBy { it.takenAtMillis }
                                }
                            }
                            DecoThumbRail(
                                photos = orderedUnlocated,
                                onPhotoClick = { photo ->
                                    lightboxPhotos = orderedUnlocated
                                    lightboxPhoto = photo
                                },
                                showAllLabel = if (unlocatedPhotos.size > 6) stringResource(R.string.action_view_all) else null,
                                onShowAllClick = { openPlaceMedia(UNLOCATED_LOCATION_KEY) },
                                keyPrefix = "unlocated"
                            )

                            FootprintCardActions(
                                pending = unreviewedUnlocated,
                                scopeLabel = scopeLabel,
                                onBrowse = { openPlaceMedia(UNLOCATED_LOCATION_KEY) },
                                onOrganize = { organize(UNLOCATED_LOCATION_KEY, unlocatedTitle, orderedUnlocated) },
                                cleanerTag = "clean_unlocated_button"
                            )
                            TextButton(
                                onClick = { showBatchLocationSheet = true },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("batch_tag_unlocated_button")
                            ) {
                                DecoIcon(DecoIconKind.EDIT_LOCATION, ink, iconSize = 16.dp)
                                Text(stringResource(R.string.footprint_batch_fill_location), color = ink,
                                    style = DecoType.Action, modifier = Modifier.padding(start = 5.dp))
                            }
                        }
                    }
                }
                    } else {
                        val cluster = remember(clusters, stopKey) {
                            clusters.firstOrNull { it.locationName == stopKey }
                        } ?: selectedCluster
                        if (cluster != null) {
                            val videos = remember(cluster.photos) { cluster.photos.count { it.isVideo } }
                            val photos = cluster.photos.size - videos
                            val mediaSummary = when {
                                videos == 0 -> stringResource(R.string.footprint_atlas_photo_count, photos)
                                photos == 0 -> stringResource(R.string.footprint_atlas_video_count, videos)
                                else -> stringResource(R.string.footprint_atlas_mixed_count, photos, videos)
                            }
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().then(horizontalSwipeModifier).heightIn(min = 48.dp)
                                        .clickable(role = Role.Button) { isCardExpanded = !isCardExpanded }
                                        .semantics { stateDescription = cardStateLabel }
                                        .testTag("footprint_location_expand"),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!isCardExpanded) {
                                        PhotoArtwork(
                                            photo = cluster.coverPhoto, contentDescription = null,
                                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(3.dp))
                                                .border(1.dp, gold.copy(alpha = 0.42f), RoundedCornerShape(3.dp))
                                                .padding(1.dp).testTag("footprint_place_cover"),
                                            showVideoBadge = false, showFormatBadge = false,
                                            downsampleTier = ImageDownsampleTier.MICRO_THUMB, targetSizePx = 144
                                        )
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            cluster.locationName, style = DecoType.Place, color = ink,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("footprint_selected_location_name")
                                        )
                                        Text(
                                            if (isCardExpanded) stringResource(
                                                R.string.footprint_atlas_expanded_count, mediaSummary, formatStorageSize(cluster.totalBytes)
                                            ) else mediaSummary,
                                            style = DecoType.Meta, color = ink.copy(alpha = 0.82f)
                                        )
                                    }
                                    if (isCardExpanded) FootprintCompactPending(cluster.unreviewedCount)
                                    FootprintExpandCue(isCardExpanded, ink)
                                }

                    AnimatedVisibility(visible = isCardExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val orderedClusterPhotos = remember(cluster.photos, uiState.timelineSortOrder) {
                                when (uiState.timelineSortOrder) {
                                    TimelineSortOrder.NEWEST_FIRST -> cluster.photos.sortedByDescending { it.takenAtMillis }
                                    TimelineSortOrder.OLDEST_FIRST -> cluster.photos.sortedBy { it.takenAtMillis }
                                }
                            }
                            DecoThumbRail(
                                photos = orderedClusterPhotos,
                                onPhotoClick = { photo ->
                                    lightboxPhotos = orderedClusterPhotos
                                    lightboxPhoto = photo
                                },
                                showAllLabel = if (cluster.photos.size > 6) stringResource(R.string.action_view_all) else null,
                                onShowAllClick = { openPlaceMedia(cluster.locationName) },
                                keyPrefix = "cluster_${cluster.locationName}"
                            )

                            FootprintCardActions(
                                pending = cluster.unreviewedCount,
                                scopeLabel = scopeLabel,
                                onBrowse = { openPlaceMedia(cluster.locationName) },
                                onOrganize = { organize(cluster.locationName, cluster.locationName, orderedClusterPhotos) },
                                browseLabelRes = R.string.footprint_book_view_media_short,
                                organizeLabelRes = R.string.footprint_book_organize_place
                            )
                        }
                    }
                            }
                        }
                    }
                }
            }
        }
    }

    if (groupedPlaceKeys.isNotEmpty()) {
        FootprintGroupedPlaces(
            places = groupedPlaces,
            onDismiss = { groupedPlaceKeys = arrayListOf() },
            onChoose = { place ->
                groupedPlaceKeys = arrayListOf()
                selectedLocationName = place.locationName
                isCardExpanded = false
            }
        )
    }

    if (showLocationOverview && browseLocationKey == null) {
        FootprintLocationOverview(
            query = locationBookQuery,
            onQueryChange = { locationBookQuery = it },
            listState = locationBookListState,
            locatedCount = locatedCount,
            unlocatedCount = unlocatedPhotos.size,
            scopeLabel = scopeLabel,
            canRescan = uiState.hasDeviceMedia && !uiState.isIndexingGps,
            indexingCount = uiState.gpsIndexedCount,
            indexingTotal = if (uiState.isIndexingGps) uiState.gpsTotalCount else 0,
            onDismiss = { showLocationOverview = false },
            locations = scrubStops,
            covers = remember(clusters) { clusters.associate { it.locationName to it.coverPhoto } },
            onFitMap = fitFootprints,
            onOpenUnlocated = openUnlocated,
            onOpenPlace = {
                showLocationOverview = false
                commitFootprintStop(it, null)
            },
            onOpenPlaceMedia = { stop -> openPlaceMedia(stop.id, fromBook = true) },
            onOrganizePlace = { stop ->
                val cluster = clusters.firstOrNull { it.locationName == stop.id }
                if (cluster != null) {
                    val ordered = when (uiState.timelineSortOrder) {
                        TimelineSortOrder.NEWEST_FIRST -> cluster.photos.sortedByDescending { it.takenAtMillis }
                        TimelineSortOrder.OLDEST_FIRST -> cluster.photos.sortedBy { it.takenAtMillis }
                    }
                    organize(cluster.locationName, cluster.locationName, ordered)
                }
            },
            onRescan = { onTriggerGpsBackfill(true) }
        )
    }

    if (showBatchLocationSheet && unlocatedPhotos.isNotEmpty()) {
        val sameDayMatches = remember(unlocatedPhotos, uiState.allPhotos) {
            inferSameDayLocations(unlocatedPhotos, uiState.allPhotos)
        }
        BatchLocationEditorSheet(
            targetPhotos = unlocatedPhotos,
            existingClusters = clusters,
            sameDayMatches = sameDayMatches,
            onResolveQuery = onGeocodeLocation,
            onApplySameDayInference = { matches, writeExif ->
                onBatchSameDayLocation(matches, writeExif)
                showBatchLocationSheet = false
            },
            onConfirmManualLocation = { locName, lat, lon, writeExif ->
                onBatchManualLocation(unlocatedPhotos, locName, lat, lon, writeExif)
                showBatchLocationSheet = false
            },
            onDismiss = { showBatchLocationSheet = false }
        )
    }

    browseLocationKey?.let { key ->
        val cluster = clusters.firstOrNull { it.locationName == key }
        val title = if (key == UNLOCATED_LOCATION_KEY) stringResource(R.string.timeline_no_location)
        else cluster?.locationName ?: key
        val gridPhotos = remember(cluster, unlocatedPhotos, key, uiState.timelineSortOrder) {
            val source = if (key == UNLOCATED_LOCATION_KEY) unlocatedPhotos else cluster?.photos.orEmpty()
            if (uiState.timelineSortOrder == TimelineSortOrder.OLDEST_FIRST) source.sortedBy { it.takenAtMillis }
            else source.sortedByDescending { it.takenAtMillis }
        }
        FootprintMediaGrid(
            title = title,
            photos = gridPhotos,
            scopeLabel = scopeLabel,
            coordinates = cluster?.let {
                listOf(
                    String.format(Locale.US, "%.2f° %s", abs(it.latitude), if (it.latitude >= 0) "N" else "S"),
                    String.format(Locale.US, "%.2f° %s", abs(it.longitude), if (it.longitude >= 0) "E" else "W")
                )
            },
            previewOpen = lightboxPhoto != null,
            onDismiss = {
                browseLocationKey = null
                if (gridOpenedFromBook) showLocationOverview = true
                gridOpenedFromBook = false
            },
            onOpen = { photo -> lightboxPhotos = gridPhotos; lightboxPhoto = photo }
        )
    }

    lightboxPhoto?.let { photo ->
        val list = lightboxPhotos.ifEmpty { listOf(photo) }
        val startIdx = list.indexOfFirst { it.id == photo.id }.coerceAtLeast(0)
        val liveLightboxPhotos = remember(clusters, unlocatedPhotos) {
            clusters.flatMap { it.photos } + unlocatedPhotos
        }
        PhotoDetailLightbox(
            photo = photo,
            photos = list,
            initialIndex = startIdx,
            onDismiss = { lightboxPhoto = null },
            onKeep = onKeepPhoto,
            onTrash = onTrashPhoto,
            onToggleFavorite = onToggleFavorite,
            livePhotoSource = liveLightboxPhotos,
            nestedNavigation = true
        )
    }
}

@Composable
private fun FootprintCompactPending(count: Int) {
    val palette = LocalFlipYearPalette.current
    Text(
        text = if (count > 0) stringResource(R.string.footprint_pending_count, count)
        else stringResource(R.string.footprint_cleaned_label),
        color = if (count > 0) palette.decoGold else palette.decoInkOnGround.copy(alpha = 0.62f),
        style = DecoType.Meta,
        maxLines = 1
    )
}

@Composable
private fun FootprintExpandCue(expanded: Boolean, tint: Color) {
    DecoIcon(
        if (expanded) DecoIconKind.CHEVRON_DOWN else DecoIconKind.CHEVRON_UP,
        tint,
        iconSize = 16.dp,
        contentDescription = stringResource(if (expanded) R.string.footprint_collapse_card else R.string.footprint_expand_card)
    )
}

@Composable
internal fun FootprintCardActions(
    pending: Int,
    scopeLabel: String,
    onBrowse: () -> Unit,
    onOrganize: () -> Unit,
    cleanerTag: String = "clean_location_button",
    browseLabelRes: Int = R.string.action_view_all,
    organizeLabelRes: Int = R.string.footprint_organize_action
) {
    val palette = LocalFlipYearPalette.current
    val ink = palette.decoInkOnGround
    val gold = palette.decoGold
    val shape = RoundedCornerShape(3.dp)
    val density = LocalDensity.current
    val lineBudget = with(density) { DecoType.Action.lineHeight.toDp() + DecoType.Meta.lineHeight.toDp() }
    val rowHeight = (lineBudget + 24.dp).coerceAtLeast(52.dp)
    val contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
    @Composable fun browse(modifier: Modifier) {
        TextButton(onClick = onBrowse, shape = shape, contentPadding = contentPadding,
            modifier = modifier.heightIn(min = 48.dp).testTag("view_location_media_button")) {
            DecoIcon(DecoIconKind.PHOTO_LIBRARY, ink, iconSize = 16.dp)
            Text(stringResource(browseLabelRes), color = ink, style = DecoType.Action,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(start = 5.dp)
                    .testTag("footprint_browse_label"))
        }
    }
    @Composable fun organize(modifier: Modifier) {
        TextButton(onClick = onOrganize, shape = shape, contentPadding = contentPadding,
            modifier = modifier.heightIn(min = 48.dp).clip(shape)
                .background(AtlasVermilion)
                .border(1.5.dp, DecoPaperCream.copy(alpha = 0.5f), shape)
                .testTag(cleanerTag)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    DecoIcon(DecoIconKind.SWIPE_CLEANUP, DecoPaperCream, iconSize = 16.dp)
                    Text(stringResource(organizeLabelRes), style = DecoType.Action,
                        color = DecoPaperCream, textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).testTag("footprint_organize_label"))
                }
                val amount = NumberFormat.getIntegerInstance().format(pending.toLong())
                Text(stringResource(R.string.footprint_organize_quantity, amount, scopeLabel),
                    color = DecoPaperCream.copy(alpha = 0.86f), style = DecoType.Meta,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().testTag("footprint_organize_quantity"))
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val minPairWidth = if (density.fontScale >= 1.3f) 360.dp else 290.dp
        if (pending > 0 && (maxWidth < minPairWidth || density.fontScale >= 1.8f)) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                browse(Modifier.fillMaxWidth().height(rowHeight))
                organize(Modifier.fillMaxWidth().height(rowHeight))
            }
        } else {
            Row(Modifier.fillMaxWidth().height(rowHeight),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                browse(Modifier.weight(1f).fillMaxHeight())
                if (pending > 0) organize(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

// =====================================================================================
// 屏内画报一次性组件（色彩全部从主题 Deco 令牌派生，不引入硬编码色值）
// =====================================================================================

/** 待理/已整理 方章小签：待理朱红底纸黄字（纸黄压朱红底红线），已整理弱金底墨字 */
@Composable
private fun DecoSealTag(
    pendingCount: Int,
    ink: Color,
    verm: Color,
    gold: Color
) {
    val hasPending = pendingCount > 0
    androidx.compose.material3.Surface(
        shape = RoundedCornerShape(3.dp),
        color = if (hasPending) verm else gold.copy(alpha = 0.16f),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (hasPending) DecoPaperCream.copy(alpha = 0.45f) else gold.copy(alpha = 0.55f)
        )
    ) {
        Text(
            text = if (hasPending) stringResource(R.string.footprint_pending_count, pendingCount) else stringResource(R.string.footprint_cleaned_label),
            style = DecoType.Stamp,
            color = if (hasPending) DecoPaperCream else ink,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

/** 24 张缩略画片横排 + 可选「查看全部」画片（金发丝框 · 2~4dp 小圆角） */
@Composable
private fun DecoThumbRail(
    photos: List<PhotoItemEntity>,
    onPhotoClick: (PhotoItemEntity) -> Unit,
    showAllLabel: String?,
    onShowAllClick: () -> Unit,
    keyPrefix: String
) {
    val palette = LocalFlipYearPalette.current
    val gold = palette.decoGold
    val ink = palette.decoInkOnGround
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(photos.take(6), key = { it.id }) { photo ->
            Box(
                modifier = Modifier
                    .size(width = 64.dp, height = 66.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .border(1.dp, gold.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
                    .photoTransitionSource(photo.id)
                    .clickable { onPhotoClick(photo) }
            ) {
                PhotoArtwork(
                    photo = photo,
                    contentDescription = photo.caption,
                    downsampleTier = ImageDownsampleTier.MICRO_THUMB,
                    targetSizePx = 192,
                    showVideoBadge = false,
                    modifier = Modifier.fillMaxSize()
                )
                if (photo.isVideo) {
                    Text(
                        text = formatVideoDuration(photo.durationMs),
                        color = Color.White,
                        fontSize = 8.sp,
                        lineHeight = 10.sp,
                        fontFamily = DecoDataFontFamily,
                        maxLines = 1,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(3.dp)
                            .clip(RoundedCornerShape(2.dp)).background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 3.dp, vertical = 1.dp)
                    )
                }
            }
        }
        if (showAllLabel != null) {
            item(key = "${keyPrefix}_more") {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = 64.dp, height = 66.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(ink.copy(alpha = 0.06f))
                        .border(1.dp, gold.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
                        .clickable(onClick = onShowAllClick)
                ) {
                    Text(
                        text = showAllLabel,
                        style = DecoType.Action,
                        color = gold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/** 金描边幽灵按钮（画报透明纸面 + 1.5dp 金框 + 金字） */
@Composable
private fun DecoGhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalFlipYearPalette.current
    val gold = palette.decoGold
    val ink = palette.decoInkOnGround
    val shape = RoundedCornerShape(3.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(ink.copy(alpha = 0.05f))
            .border(1.5.dp, gold, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            style = DecoType.Action,
            color = ink,
            textAlign = TextAlign.Center
        )
    }
}



@Composable
private fun rememberMapNetworkAvailable(context: android.content.Context): Boolean {
    val connectivityManager = remember(context) {
        context.getSystemService(ConnectivityManager::class.java)
    }
    var available by remember(connectivityManager) {
        mutableStateOf(
            connectivityManager?.activeNetwork?.let { network ->
                connectivityManager.getNetworkCapabilities(network)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            } == true
        )
    }
    DisposableEffect(connectivityManager) {
        val manager = connectivityManager ?: return@DisposableEffect onDispose {}
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                available = true
            }

            override fun onLost(network: Network) {
                available = manager.activeNetwork?.let {
                    manager.getNetworkCapabilities(it)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
                } == true
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                available = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
        }
        manager.registerDefaultNetworkCallback(callback)
        onDispose { manager.unregisterNetworkCallback(callback) }
    }
    return available
}
