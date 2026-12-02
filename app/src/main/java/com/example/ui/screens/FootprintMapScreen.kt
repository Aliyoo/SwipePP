package com.example.ui.screens

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.ResolvedGeoLocation
import com.example.data.SameDayLocationMatch
import com.example.data.inferSameDayLocations
import com.example.sensor.rememberHapticEngine
import com.example.ui.FlipYearUiState
import com.example.ui.LocalDockTopYPx
import com.example.ui.LocalFloatingDockInset
import com.example.ui.MediaFilter
import com.example.ui.UNLOCATED_LOCATION_KEY
import com.example.ui.components.BatchLocationEditorSheet
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoPosterPanel
import com.example.ui.components.DecoSunburst
import com.example.ui.components.DecoVermStrip
import com.example.ui.components.FootprintLocationScrubRail
import com.example.ui.components.FootprintMapStyle
import com.example.ui.components.FootprintScrubStop
import com.example.ui.components.GalleryActionButton
import com.example.ui.components.GalleryButtonTone
import com.example.ui.components.InteractiveSlippyMap
import com.example.ui.components.MapTileStatus
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.PhotoDetailLightbox
import com.example.ui.components.computeChinaFocusTarget
import com.example.ui.components.formatStorageSize
import com.example.ui.components.isInsideChinaMainland
import com.example.ui.components.rememberSlippyMapCameraState
import com.example.ui.theme.TimelineSortOrder
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch
import com.example.ui.theme.LocalFlipYearPalette
import java.util.Locale
import kotlin.math.abs

/**
 * 足迹地图 · 摩登画报（山河图）
 * 金双线画框包住全屏自绘山河图（框外纸地填充、框内不铺内衬）：金线经纬网格底 + 画片式地点照片印记（朱红计数徽）；
 * 底部地点卡 + 朱红通栏双动作条（查看此地/整理此地）。磨砂 → 画报纸面 mat。
 * 功能基线（87a2cd3）：Web Mercator 瓦片 + 离线矢量、图源切换、瓦片重试、GPS 解析进度、
 * ACCESS_MEDIA_LOCATION 授权、地点快速跳转 chips、右侧控制栏、可拖拽展开详情卡、
 * 批量补全定位（同日推断）——入口、testTag、回调全部保留。
 */
@Composable
fun FootprintMapScreen(
    uiState: FlipYearUiState,
    onCleanLocation: (locationName: String, includeReviewed: Boolean) -> Unit,
    onKeepPhoto: (PhotoItemEntity, Boolean) -> Unit,
    onTrashPhoto: (PhotoItemEntity) -> Unit,
    onRequestMediaLocationPermission: () -> Unit,
    onTriggerGpsBackfill: (forceRescan: Boolean) -> Unit,
    onBatchManualLocation: (List<PhotoItemEntity>, String, Double, Double, Boolean) -> Unit = { _, _, _, _, _ -> },
    onBatchSameDayLocation: (List<SameDayLocationMatch>, Boolean) -> Unit = { _, _ -> },
    onGeocodeLocation: suspend (String) -> ResolvedGeoLocation? = { null },
    onToggleFavorite: (PhotoItemEntity, Boolean) -> Unit = { p, f -> onKeepPhoto(p, f) },
    onResetGlobalMediaFilter: () -> Unit = {},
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
    val clusters = uiState.locationClusters
    val unlocatedPhotos = uiState.unlocatedPhotos
    val locatedCount = remember(clusters) { clusters.sumOf { it.photos.size } }
    val totalVisibleCount = locatedCount + unlocatedPhotos.size

    var selectedLocationName by rememberSaveable { mutableStateOf<String?>(null) }
    var showMapZoomControls by rememberSaveable { mutableStateOf(false) }
    var lightboxPhoto by remember { mutableStateOf<PhotoItemEntity?>(null) }
    var lightboxPhotos by remember { mutableStateOf<List<PhotoItemEntity>>(emptyList()) }
    var showBatchLocationSheet by remember { mutableStateOf(false) }

    var mapStyleName by rememberSaveable { mutableStateOf(FootprintMapStyle.AMAP_ZH.name) }
    val mapStyle = remember(mapStyleName) {
        runCatching { FootprintMapStyle.valueOf(mapStyleName) }.getOrDefault(FootprintMapStyle.AMAP_ZH)
    }
    val context = LocalContext.current
    val networkAvailable = rememberMapNetworkAvailable(context)
    var tileRetryTrigger by remember { mutableIntStateOf(0) }
    var tileStatus by remember(mapStyle) { mutableStateOf(MapTileStatus()) }

    val showingUnlocated = selectedLocationName == UNLOCATED_LOCATION_KEY && unlocatedPhotos.isNotEmpty()
    // 详情卡展开态（默认展开；显式按钮已移除，由竖拖/卡头点按驱动）
    var isCardExpanded by rememberSaveable { mutableStateOf(true) }
    val selectedCluster = remember(clusters, selectedLocationName, showingUnlocated) {
        if (showingUnlocated) {
            null
        } else {
            clusters.firstOrNull { it.locationName == selectedLocationName }
                ?: clusters.firstOrNull { isInsideChinaMainland(it.latitude, it.longitude) }
                ?: clusters.firstOrNull()
        }
    }

    val unlocatedLabel = stringResource(R.string.timeline_no_location)
    val scrubStops = remember(clusters, unlocatedPhotos, unlocatedLabel) {
        buildList(clusters.size + 1) {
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
            if (unlocatedPhotos.isNotEmpty()) {
                add(
                    FootprintScrubStop(
                        id = UNLOCATED_LOCATION_KEY,
                        displayName = unlocatedLabel,
                        mediaCount = unlocatedPhotos.size,
                        unreviewedCount = unlocatedPhotos.count { it.photoStatus == PhotoStatus.UNREVIEWED },
                        totalBytes = unlocatedPhotos.sumOf { it.fileSizeBytes },
                        latitude = 0.0,
                        longitude = 0.0,
                        isUnlocated = true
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

    var hasAutoFitted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(clusters.size) {
        if (clusters.isNotEmpty() && !hasAutoFitted) {
            hasAutoFitted = true
            if (mapStyle == FootprintMapStyle.AMAP_ZH) {
                cameraState.focusChinaRegion(scope, clusters, durationMs = 450)
            } else {
                cameraState.fitClusters(scope, clusters, durationMs = 450)
            }
        }
    }

    // Tracks horizontal transition direction (+1 = forward/swipe-left, -1 = backward/swipe-right)
    var cardSlideDirection by remember { mutableIntStateOf(1) }

    val commitFootprintStop: (FootprintScrubStop, Boolean, Int?) -> Unit = { stop, shouldExpand, directionOverride ->
        val targetIdx = scrubStops.indexOfFirst { it.id == stop.id }
        cardSlideDirection = directionOverride ?: when {
            targetIdx >= 0 && targetIdx != activeStopIndex -> if (targetIdx > activeStopIndex) 1 else -1
            else -> cardSlideDirection
        }
        selectedLocationName = stop.id
        if (stop.isUnlocated) {
        } else {
            cameraState.animateToLatLng(
                scope = scope,
                lat = stop.latitude,
                lon = stop.longitude,
                targetZoom = 6.8f
            )
        }
    }

    val stepFootprintStop: (Int) -> Unit = { delta ->
        if (scrubStops.size >= 2) {
            val nextIdx = (activeStopIndex + delta).mod(scrubStops.size)
            haptics.bookshelfDetent()
            commitFootprintStop(scrubStops[nextIdx], false, delta)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    colors = listOf(palette.decoGround, palette.decoGroundDeep)
                )
            )
    ) {
        // Real interactive Web Mercator tile + offline vector world map (zero Play Services crash risk)
        InteractiveSlippyMap(
            clusters = clusters,
            selectedCluster = selectedCluster,
            cameraState = cameraState,
            mapStyle = mapStyle,
            onSelectCluster = { cluster ->
                selectedLocationName = cluster.locationName
            },
            tileRetryTrigger = tileRetryTrigger,
            onTileStatusChanged = { tileStatus = it },
            modifier = Modifier.fillMaxSize()
        )

        // 金双线画框：外 1.5dp 金 + 内 1dp 弱金，两线之间不铺内衬（框内保持地图原样）
        // 纯描边 Canvas，不注册 pointerInput，手势完全穿透到地图。
        // 顶线贴状态栏下缘（遥测卡下移入框内）；底线实测锚定 dock 顶缘上 11dp。
        // 框外区域（画框与屏幕边缘之间）填充首页纸地，遮住外溢的地图线
        var canvasTopYPx by remember { mutableFloatStateOf(0f) }
        val dockTopYPx = LocalDockTopYPx.current
        // 画布即全屏（不消费状态栏 inset）：顶带填充可上溯覆盖状态栏区域，
        // 框顶线位置 = 状态栏高度 + 2dp + frameInset，与原视觉一致
        val statusBarPx = WindowInsets.statusBars.getTop(LocalDensity.current)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 2.dp)
                .onGloballyPositioned { canvasTopYPx = it.positionInRoot().y }
        ) {
            val frameInset = 7.dp.toPx()
            val frameRadius = 2.dp.toPx()
            val marginPx = 11.dp.toPx()
            val frameTop = statusBarPx + 2.dp.toPx() + frameInset
            // 底线局部 Y = dock 顶缘实测 Y - 9dp 余量 - 画框窗口偏移；锚点未就绪时回落画布底缘
            val bottomLineY = if (dockTopYPx.isNaN()) size.height - frameInset
            else dockTopYPx - marginPx - canvasTopYPx
            val frameRadiusCorner = CornerRadius(frameRadius)

            // 框外填充：画框与屏幕边缘之间的全部区域（上/下/左/右四带）填首页纸地，
            // 地图只在框内可见；渐变按各带自身高度铺，纸纹 4dp 细线逐带绘制
            val fillTop = statusBarPx + 2.dp.toPx() + frameInset
            val fillLeft = frameInset
            val fillRight = size.width - frameInset
            val fillBottom = bottomLineY - frameInset
            // 顶带（全宽，上溯覆盖状态栏区域）
            drawRect(
                brush = Brush.verticalGradient(
                    0f to palette.decoGround, 1f to palette.decoGroundDeep,
                    startY = 0f, endY = fillTop
                ),
                topLeft = Offset(0f, 0f),
                size = Size(size.width, fillTop)
            )
            // 底带（全宽，含底线以下到屏幕底）
            drawRect(
                brush = Brush.verticalGradient(
                    0f to palette.decoGround, 1f to palette.decoGroundDeep,
                    startY = fillBottom, endY = size.height
                ),
                topLeft = Offset(0f, fillBottom),
                size = Size(size.width, size.height - fillBottom)
            )
            // 左带 / 右带（上下带之间）
            val sideTop = fillTop
            val sideHeight = fillBottom - fillTop
            drawRect(
                brush = Brush.verticalGradient(
                    0f to palette.decoGround, 1f to palette.decoGroundDeep,
                    startY = sideTop, endY = sideTop + sideHeight
                ),
                topLeft = Offset(0f, sideTop),
                size = Size(fillLeft, sideHeight)
            )
            drawRect(
                brush = Brush.verticalGradient(
                    0f to palette.decoGround, 1f to palette.decoGroundDeep,
                    startY = sideTop, endY = sideTop + sideHeight
                ),
                topLeft = Offset(fillRight, sideTop),
                size = Size(size.width - fillRight, sideHeight)
            )
            // 纸纹 4dp 细线：顶带全宽；左右带限宽；底带全宽
            val texStep = 4.dp.toPx()
            var ty = 0f
            while (ty < fillTop) {
                drawLine(
                    color = ink.copy(alpha = 0.016f),
                    start = Offset(0f, ty), end = Offset(size.width, ty),
                    strokeWidth = 1f
                )
                ty += texStep
            }
            ty = fillTop
            while (ty < fillBottom) {
                drawLine(
                    color = ink.copy(alpha = 0.016f),
                    start = Offset(0f, ty), end = Offset(fillLeft, ty),
                    strokeWidth = 1f
                )
                drawLine(
                    color = ink.copy(alpha = 0.016f),
                    start = Offset(fillRight, ty), end = Offset(size.width, ty),
                    strokeWidth = 1f
                )
                ty += texStep
            }
            ty = fillBottom
            while (ty < size.height) {
                drawLine(
                    color = ink.copy(alpha = 0.016f),
                    start = Offset(0f, ty), end = Offset(size.width, ty),
                    strokeWidth = 1f
                )
                ty += texStep
            }

            // 双金线画框：外线与内线之间不铺内衬带（框内保持地图原样），只留两条金线
            drawRoundRect(
                color = gold,
                topLeft = Offset(frameInset, frameTop),
                size = Size(size.width - frameInset * 2, bottomLineY - frameTop),
                cornerRadius = frameRadiusCorner,
                style = Stroke(width = 1.5.dp.toPx())
            )
            val innerInset = frameInset + 5.5.dp.toPx()
            drawRoundRect(
                color = gold.copy(alpha = 0.40f),
                topLeft = Offset(innerInset, frameTop + 5.5f),
                size = Size(size.width - innerInset * 2, bottomLineY - frameTop - 5.5.dp.toPx()),
                cornerRadius = frameRadiusCorner,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        // 足迹山河图 水印（deco-app.html MapScreen 左下题签）
        Text(
            text = stringResource(R.string.footprint_map_watermark),
            fontFamily = DecoDisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            letterSpacing = 2.1.sp,
            color = ink.copy(alpha = 0.62f),
            style = MaterialTheme.typography.labelMedium.copy(
                shadow = Shadow(color = Color.Black.copy(alpha = 0.45f), offset = Offset(1f, 1f), blurRadius = 4f)
            ),
            modifier = Modifier
                .align(Alignment.BottomStart)
                // 题签上抬：避开导航条 + 停靠栏 + 底部地点卡（与画框底线同源 clearance）
                .padding(
                    start = 24.dp,
                    bottom = 14.dp + floatingDockInset + if (selectedCluster != null || showingUnlocated) 132.dp else 0.dp
                )
        )

        // Top Compact Telemetry Pill + Map Layer Switcher
        // 下移入画框内：框线在状态栏下 ~15dp，卡片区再留 12dp 呼吸
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 26.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 顶部单行足迹遥测纸面药丸（点击回正/全览足迹，theirs 新交互）
                DecoPosterPanel(
                    onClick = {
                        haptics.pageFlipLift()
                        if (mapStyle == FootprintMapStyle.AMAP_ZH) {
                            val hasOverseas = clusters.any { !isInsideChinaMainland(it.latitude, it.longitude) }
                            if (hasOverseas && cameraState.isFramingChinaOverview()) {
                                cameraState.fitClusters(scope, clusters)
                            } else {
                                cameraState.focusChinaRegion(scope, clusters)
                            }
                        } else if (clusters.isNotEmpty()) {
                            cameraState.fitClusters(scope, clusters)
                        }
                    },
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .testTag("map_stats_pill")
                ) {
                    Column(
                        modifier = Modifier.padding(start = 12.dp, end = if (uiState.hasDeviceMedia) 4.dp else 12.dp, top = 7.dp, bottom = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DecoIcon(
                                kind = DecoIconKind.COMPASS,
                                color = gold,
                                iconSize = 16.dp,
                                contentDescription = stringResource(R.string.cd_map_fit_all)
                            )
                            val statsLabel = when {
                                uiState.isIndexingGps && uiState.gpsTotalCount > 0 ->
                                    stringResource(R.string.footprint_gps_progress, uiState.gpsIndexedCount, uiState.gpsTotalCount)
                                totalVisibleCount > 0 ->
                                    stringResource(R.string.footprint_stats, clusters.size, locatedCount, totalVisibleCount)
                                else -> stringResource(R.string.footprint_empty_no_gps)
                            }
                            Text(
                                text = statsLabel,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .padding(vertical = 5.dp)
                            )
                            if (uiState.hasDeviceMedia) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .clickable { onTriggerGpsBackfill(true) }
                                        .testTag("map_rescan_gps_button")
                                ) {
                                    DecoIcon(
                                        kind = DecoIconKind.REFRESH,
                                        color = ink.copy(alpha = 0.72f),
                                        iconSize = 16.dp,
                                        contentDescription = stringResource(R.string.footprint_rescan_gps_cd)
                                    )
                                }
                            }
                        }

                        if (uiState.isIndexingGps && uiState.gpsTotalCount > 0) {
                            val progress = (uiState.gpsIndexedCount.toFloat() / uiState.gpsTotalCount.toFloat()).coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { progress },
                                color = gold,
                                trackColor = gold.copy(alpha = 0.22f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = if (uiState.hasDeviceMedia) 8.dp else 0.dp)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                        }
                    }
                }

                // Map Layer Switcher Pill → 画报方章式图源切换
                DecoPosterPanel(
                    onClick = {
                        val entries = FootprintMapStyle.entries
                        val next = entries[(entries.indexOf(mapStyle) + 1) % entries.size]
                        mapStyleName = next.name
                    },
                    shadowElevation = 5.dp,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .testTag("map_layer_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.LAYERS,
                            color = gold,
                            iconSize = 16.dp,
                            contentDescription = stringResource(R.string.cd_map_layer)
                        )
                        Text(
                            text = mapStyle.label,
                            fontFamily = DecoDisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = ink
                        )
                    }
                }
            }

            // Explicit ACCESS_MEDIA_LOCATION authorization prompt when system redacts EXIF GPS
            if (uiState.hasDeviceMedia && !uiState.hasMediaLocationPermission) {
                DecoPosterPanel(
                    borderAlpha = 0.70f,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .testTag("footprint_location_permission_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.GPS,
                            color = verm,
                            iconSize = 20.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.map_location_permission_title),
                                fontFamily = DecoDisplayFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = ink
                            )
                            Text(
                                text = stringResource(R.string.map_location_permission_subtitle),
                                fontSize = 12.sp,
                                color = ink.copy(alpha = 0.72f)
                            )
                        }
                        GalleryActionButton(
                            text = stringResource(R.string.action_authorize),
                            onClick = onRequestMediaLocationPermission,
                            tone = GalleryButtonTone.IMMERSIVE,
                            height = 38.dp,
                            shape = RoundedCornerShape(3.dp),
                            modifier = Modifier.testTag("footprint_grant_location_button")
                        )
                    }
                }
            }

            // Top city chip row intentionally removed to liberate the map canvas;
            // one-handed location switching now lives on the right-edge FootprintLocationScrubRail
            // and bottom detail card quick-stepper.

            // Global MediaFilter active notice when user filtered to Photos/Videos on Bookshelf
            if (uiState.mediaFilter != MediaFilter.ALL) {
                DecoPosterPanel(
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .testTag("map_global_filter_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            DecoIcon(
                                kind = DecoIconKind.FILTER,
                                color = gold,
                                iconSize = 15.dp
                            )
                            Text(
                                text = stringResource(
                                    R.string.footprint_global_filter,
                                    when (uiState.mediaFilter) {
                                        MediaFilter.PHOTOS -> stringResource(R.string.media_filter_photos)
                                        MediaFilter.VIDEOS -> stringResource(R.string.media_filter_videos)
                                        MediaFilter.ALL -> stringResource(R.string.gallery_filter_all)
                                    }
                                ),
                                fontSize = 13.sp,
                                fontFamily = DecoDisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = ink
                            )
                        }
                        TextButton(onClick = onResetGlobalMediaFilter) {
                            Text(
                                stringResource(R.string.gallery_show_all),
                                fontFamily = DecoDisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = gold
                            )
                        }
                    }
                }
            }

            val tileIssue = when {
                mapStyle == FootprintMapStyle.VECTOR -> null
                !networkAvailable && (tileStatus.loaded == 0 || tileStatus.failed + tileStatus.pending > 0) ->
                    stringResource(R.string.map_tile_network_unavailable)
                tileStatus.failed > 0 && tileStatus.loaded == 0 && tileStatus.pending == 0 ->
                    stringResource(R.string.map_tile_all_failed)
                tileStatus.failed > 0 -> stringResource(R.string.map_tile_partial_failure, tileStatus.failed)
                else -> null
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
                                fontFamily = DecoDisplayFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = ink
                            )
                            Text(
                                text = stringResource(if (!networkAvailable) R.string.map_tile_network_hint else R.string.map_tile_source_hint),
                                fontSize = 11.5.sp,
                                color = ink.copy(alpha = 0.68f)
                            )
                        }
                        TextButton(
                            onClick = { tileRetryTrigger++ },
                            enabled = tileStatus.failed > 0 && networkAvailable,
                            modifier = Modifier.testTag("map_tile_reload_button")
                        ) {
                            Text(stringResource(R.string.action_reload_short), fontFamily = DecoDisplayFontFamily, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = { mapStyleName = FootprintMapStyle.VECTOR.name },
                            modifier = Modifier.testTag("map_tile_switch_layer_button")
                        ) {
                            Text(stringResource(R.string.action_offline_vector), fontFamily = DecoDisplayFontFamily, fontWeight = FontWeight.Bold, color = gold)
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
                            fontFamily = DecoDisplayFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = ink,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { onTriggerGpsBackfill(true) },
                            modifier = Modifier.testTag("map_reparse_location_button")
                        ) {
                            Text(stringResource(R.string.action_reparse_location), fontFamily = DecoDisplayFontFamily, fontWeight = FontWeight.Bold, color = verm)
                        }
                    }
                }
            }
        }

        // Right-edge One-Handed Footprint Location Scrub Rail + Bottom-Left Map Zoom/Fit Controls
        val hasBottomCard = selectedCluster != null || showingUnlocated
        val density = LocalDensity.current
        val targetControlsShiftPx = with(density) {
            when {
                hasBottomCard && isCardExpanded -> -244.dp.toPx()
                hasBottomCard -> -102.dp.toPx()
                else -> 0f
            }
        }
        val controlsShiftYState = animateFloatAsState(
            targetValue = targetControlsShiftPx,
            animationSpec = spring(
                dampingRatio = 0.84f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "map_controls_clearance"
        )

        val railBottomClearance = when {
            hasBottomCard && isCardExpanded -> 268.dp + floatingDockInset
            hasBottomCard -> 124.dp + floatingDockInset
            else -> 36.dp + floatingDockInset
        }

        // Signature Right-Edge 「足迹小旗快滑轨」: drag to live-preview locations, release to fly
        if (scrubStops.size >= 2) {
            FootprintLocationScrubRail(
                stops = scrubStops,
                activeIndex = activeStopIndex,
                onCommitStop = { stop -> commitFootprintStop(stop, false, null) },
                topPadding = if (uiState.hasDeviceMedia && !uiState.hasMediaLocationPermission) 144.dp else 68.dp,
                bottomPadding = railBottomClearance,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            )
        }

        // Bottom-Left Horizontal Map Zoom Capsule — hidden by default to preserve an uncluttered map canvas
        AnimatedVisibility(
            visible = showMapZoomControls,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 16.dp, bottom = 14.dp + floatingDockInset)
                .graphicsLayer {
                    translationY = controlsShiftYState.value
                }
                .pointerInput(Unit) {}
        ) {
            // 缩放胶囊画报纸面化：DecoPosterPanel 替换磨砂玻璃（theirs 交互骨架原样保留）
            DecoPosterPanel(shadowElevation = 5.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (clusters.isNotEmpty() || mapStyle == FootprintMapStyle.AMAP_ZH) {
                        IconButton(
                            onClick = {
                                if (mapStyle == FootprintMapStyle.AMAP_ZH) {
                                    val hasOverseas = clusters.any { !isInsideChinaMainland(it.latitude, it.longitude) }
                                    if (hasOverseas && cameraState.isFramingChinaOverview()) {
                                        cameraState.fitClusters(scope, clusters)
                                    } else {
                                        cameraState.focusChinaRegion(scope, clusters)
                                    }
                                } else {
                                    cameraState.fitClusters(scope, clusters)
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("map_fit_all_button")
                        ) {
                            DecoIcon(
                                kind = DecoIconKind.CENTER_FOCUS,
                                color = gold,
                                iconSize = 19.dp,
                                contentDescription = stringResource(R.string.cd_map_fit_all)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(0.8.dp)
                                .height(22.dp)
                                .background(gold.copy(alpha = 0.45f))
                        )
                    }
                    IconButton(
                        onClick = { cameraState.animateZoomBy(scope, -1.2f) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("map_zoom_out_button")
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.MINUS,
                            color = ink,
                            iconSize = 19.dp,
                            contentDescription = stringResource(R.string.cd_map_zoom_out)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(0.8.dp)
                            .height(22.dp)
                            .background(gold.copy(alpha = 0.45f))
                    )
                    IconButton(
                        onClick = { cameraState.animateZoomBy(scope, +1.2f) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("map_zoom_in_button")
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.ADD,
                            color = ink,
                            iconSize = 19.dp,
                            contentDescription = stringResource(R.string.cd_map_zoom_in)
                        )
                    }
                }
            }
        }

        if (clusters.isEmpty() && !showingUnlocated) {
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
                            fontFamily = DecoDisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = ink,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (unlocatedPhotos.isNotEmpty()) {
                                stringResource(R.string.footprint_unlocated_explanation)
                            } else {
                                stringResource(R.string.footprint_empty_explanation)
                            },
                            fontSize = 14.sp,
                            color = ink.copy(alpha = 0.75f),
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

        AnimatedVisibility(
            visible = hasBottomCard && activeStopKey != null,
            enter = fadeIn(tween(185, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 3 },
            exit = fadeOut(tween(135)) +
                slideOutVertically(tween(160)) { it / 3 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp + floatingDockInset)
        ) {
            val currentKey = activeStopKey ?: return@AnimatedVisibility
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
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationX = cardSwipeNudgeX.value }
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                    .pointerInput(Unit) {
                        var totalDrag = 0f
                        detectVerticalDragGestures(
                            onDragStart = { totalDrag = 0f },
                            onVerticalDrag = { _, dragAmount -> totalDrag += dragAmount },
                            onDragEnd = {
                                if (totalDrag < -36f) isCardExpanded = true
                                else if (totalDrag > 36f) isCardExpanded = false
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
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            initialOffsetX = { fullWidth -> dir * (fullWidth * 0.36f).toInt() }
                        ) + fadeIn(tween(180, easing = FastOutSlowInEasing))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(170, easing = FastOutSlowInEasing),
                                targetOffsetX = { fullWidth -> -dir * (fullWidth * 0.32f).toInt() }
                            ) + fadeOut(tween(130))) using SizeTransform(clip = true)
                    },
                    label = "map_stop_card_horizontal_switch"
                ) { stopKey ->
                    val stopIdx = remember(scrubStops, stopKey) {
                        scrubStops.indexOfFirst { it.id == stopKey }
                    }
                    if (stopKey == UNLOCATED_LOCATION_KEY) {
                        val unreviewedUnlocated = remember(unlocatedPhotos) {
                            unlocatedPhotos.count { it.photoStatus == PhotoStatus.UNREVIEWED }
                        }
                        val totalBytes = remember(unlocatedPhotos) { unlocatedPhotos.sumOf { it.fileSizeBytes } }
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(horizontalSwipeModifier)
                            .clickable { isCardExpanded = !isCardExpanded },
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.footprint_unlocated_title),
                                fontFamily = DecoDisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.footprint_unlocated_summary, unlocatedPhotos.size, formatStorageSize(totalBytes)),
                                fontFamily = DecoDisplayFontFamily,
                                fontSize = 12.sp,
                                color = ink.copy(alpha = 0.68f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (scrubStops.size >= 2 && stopIdx >= 0) {
                            Text(
                                text = "${stopIdx + 1}/${scrubStops.size}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = ink.copy(alpha = 0.55f)
                            )
                        }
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
                                showAllLabel = if (unlocatedPhotos.size > 24) stringResource(R.string.action_view_all) else null,
                                onShowAllClick = { onCleanLocation(UNLOCATED_LOCATION_KEY, unreviewedUnlocated == 0) },
                                keyPrefix = "unlocated"
                            )

                            // 朱红通栏双动作条
                            DecoVermStrip(
                                leftLabel = stringResource(R.string.footprint_batch_fill_location),
                                rightLabel = if (unreviewedUnlocated > 0) stringResource(R.string.footprint_organize_count, unreviewedUnlocated) else stringResource(R.string.footprint_browse_all),
                                onLeft = { showBatchLocationSheet = true },
                                onRight = {
                                    onCleanLocation(UNLOCATED_LOCATION_KEY, unreviewedUnlocated == 0)
                                },
                                leftTestTag = "batch_tag_unlocated_button",
                                rightTestTag = "clean_unlocated_button",
                                modifier = Modifier.fillMaxWidth().then(horizontalSwipeModifier)
                            )
                        }
                    }
                }
                    } else {
                        val cluster = remember(clusters, stopKey) {
                            clusters.firstOrNull { it.locationName == stopKey }
                        } ?: selectedCluster
                        if (cluster != null) {
                            val latLabel = if (cluster.latitude >= 0) "N" else "S"
                            val lonLabel = if (cluster.longitude >= 0) "E" else "W"
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(horizontalSwipeModifier)
                            .clickable { isCardExpanded = !isCardExpanded },
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 地点卡：52dp 金框封面印记 + 美术字地名 + 坐标元数据
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(mat)
                                    .border(1.5.dp, gold, RoundedCornerShape(3.dp))
                                    .padding(2.dp)
                            ) {
                                PhotoArtwork(
                                    photo = cluster.coverPhoto,
                                    contentDescription = cluster.locationName,
                                    showVideoBadge = false,
                                    downsampleTier = ImageDownsampleTier.MICRO_THUMB,
                                    targetSizePx = 160,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(2.dp))
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cluster.locationName,
                                    fontFamily = DecoDisplayFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp,
                                    color = ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                // 数量/体积与坐标同一行：数量体积优先完整显示，坐标作为低优先级
                                // 元数据占剩余宽度（窄屏省略）。地名已明确时坐标独占一行会抬高底卡、
                                // 压缩地图有效视窗
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.footprint_cluster_summary,
                                            cluster.photos.size,
                                            formatStorageSize(cluster.totalBytes)
                                        ),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        color = ink.copy(alpha = 0.68f),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "%.2f°%s %.2f°%s",
                                            abs(cluster.latitude),
                                            latLabel,
                                            abs(cluster.longitude),
                                            lonLabel
                                        ),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.5.sp,
                                        letterSpacing = 0.4.sp,
                                        color = gold.copy(alpha = 0.9f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (scrubStops.size >= 2 && stopIdx >= 0) {
                                Text(
                                    text = "${stopIdx + 1}/${scrubStops.size}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = ink.copy(alpha = 0.55f)
                                )
                            }
                            DecoSealTag(
                                pendingCount = cluster.unreviewedCount,
                                ink = ink,
                                verm = verm,
                                gold = gold
                            )
                        }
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
                                showAllLabel = if (cluster.photos.size > 24) stringResource(R.string.action_view_all) else null,
                                onShowAllClick = { onCleanLocation(cluster.locationName, cluster.unreviewedCount == 0) },
                                keyPrefix = "cluster_${cluster.locationName}"
                            )

                            // 朱红通栏：查看此地媒体 / 整理此地
                            DecoVermStrip(
                                leftLabel = stringResource(R.string.footprint_view_here),
                                rightLabel = stringResource(R.string.footprint_organize_here),
                                onLeft = {
                                    if (orderedClusterPhotos.isNotEmpty()) {
                                        lightboxPhotos = orderedClusterPhotos
                                        lightboxPhoto = orderedClusterPhotos.first()
                                    }
                                },
                                onRight = {
                                    onCleanLocation(cluster.locationName, cluster.unreviewedCount == 0)
                                },
                                leftFlex = 1.2f,
                                leftTestTag = "view_location_media_button",
                                rightTestTag = "clean_location_button",
                                modifier = Modifier.fillMaxWidth().then(horizontalSwipeModifier)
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
            livePhotoSource = liveLightboxPhotos
        )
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
            fontFamily = DecoDisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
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
        items(photos.take(24), key = { it.id }) { photo ->
            Box(
                modifier = Modifier
                    .size(width = 72.dp, height = 84.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .border(1.dp, gold.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
                    .clickable { onPhotoClick(photo) }
            ) {
                PhotoArtwork(
                    photo = photo,
                    contentDescription = photo.caption,
                    downsampleTier = ImageDownsampleTier.MICRO_THUMB,
                    targetSizePx = 192,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        if (showAllLabel != null) {
            item(key = "${keyPrefix}_more") {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = 76.dp, height = 84.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(ink.copy(alpha = 0.06f))
                        .border(1.dp, gold.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
                        .clickable(onClick = onShowAllClick)
                ) {
                    Text(
                        text = showAllLabel,
                        fontFamily = DecoDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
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
            .height(46.dp)
            .clip(shape)
            .background(ink.copy(alpha = 0.05f))
            .border(1.5.dp, gold, shape)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            fontFamily = DecoDisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            letterSpacing = 1.4.sp,
            color = gold,
            maxLines = 1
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
