package com.example.ui.components

import com.example.ui.theme.MotionTokens
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.MonthStampEntity
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.ui.GalleryEntry
import kotlinx.coroutines.launch
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.LocalFlipYearPalette
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.monoNumericDataAnnotatedString

// Hoisted static shapes & invariant overlay colors to guarantee zero per-tile allocations during high-FPS scrolling
// 摩登画报造型语法：画片圆角 2~4dp（弃 10~22dp 大圆角）
internal val TileShape = RoundedCornerShape(3.dp)
internal val FrameCardShape = RoundedCornerShape(4.dp)
internal val FrameImageShape = RoundedCornerShape(2.dp)
internal val TrayShape = RoundedCornerShape(4.dp)
internal val SmallButtonShape = RoundedCornerShape(3.dp)
internal val PillShape = RoundedCornerShape(50)

internal val LocalReadingAnchor = compositionLocalOf<Long?> { null }

internal val BurstBottomScrimBrush = Brush.verticalGradient(
    colors = listOf(Color.Transparent, Color(0xAD000000))
)
// 朱红小签边（纸黄 25%）与深墨序号签底：纸黄只压照片暗部 / 朱红底（可读性红线）
internal val DecoBadgeBorder = Color(0x40EFE3C8)
internal val SequencePillBg = Color(0x8C000000)
internal val UnselectedCheckBg = Color(0x47000000)
internal val UnselectedCheckBorder = Color(0xEBEFE3C8)
// 最优签边框：主题金高置信描边，避免选中态在深绿纸面上发灰
internal val BestActiveBorder: Color
    @Composable get() = DecoGold.copy(alpha = 0.78f)

// 干支纪年（2026 丙午 / 2025 乙巳 / 2024 甲辰 / 2023 癸卯 / 2022 壬寅 —— 通式推算）
internal val DecoStems = listOf("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸")
internal val DecoBranches = listOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")

internal fun decoGanZhi(year: Int): String =
    DecoStems[(year - 4).mod(10)] + DecoBranches[(year - 4).mod(12)]

internal fun decoChineseMonth(month: Int): String = when (month) {
    1 -> "一月"
    2 -> "二月"
    3 -> "三月"
    4 -> "四月"
    5 -> "五月"
    6 -> "六月"
    7 -> "七月"
    8 -> "八月"
    9 -> "九月"
    10 -> "十月"
    11 -> "十一月"
    else -> "十二月"
}

/**
 * High-FPS interactive Gallery Grid supporting collapsible/expandable Burst Stacks.
 *
 * Rendering & Scroll Architecture:
 * - Zero per-scroll `isScrolling` recomposition toggles or per-tile `LaunchedEffect` animations.
 * - Collapsed burst stacks render their signature 3D fanned print edges in a single GPU-cheap
 *   `drawBehind` canvas pass (1 image decode per burst instead of 3, 0 RenderNode hardware shadows).
 * - Expanded burst trays disable offscreen RenderEffect blur so scrolling past expanded groups
 *   stays locked at 60/120fps.
 */
@Composable
fun BurstGalleryGrid(
    entries: List<GalleryEntry>,
    expandedBurstIds: Set<String>,
    onToggleBurst: (String) -> Unit,
    onSelectBestInBurst: (groupId: String, photoId: Long) -> Unit,
    onKeepBestInBurst: (GalleryEntry.Burst, PhotoItemEntity) -> Unit,
    onTrashSinglePhoto: (PhotoItemEntity) -> Unit,
    onPhotoClick: (PhotoItemEntity) -> Unit,
    columns: Int = 3,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    isSelectionMode: Boolean = false,
    selectedPhotoIds: Set<Long> = emptySet(),
    onToggleSelectPhotos: (List<PhotoItemEntity>) -> Unit = {},
    onLongPressSelectPhotos: (List<PhotoItemEntity>) -> Unit = {},
    onCleanMonth: ((year: Int, month: Int, isCleaned: Boolean) -> Unit)? = null,
    monthStamps: Map<String, MonthStampEntity> = emptyMap(),
    showMonthStampOverlay: Boolean = false,
    precomputedClusterLayout: TimelineClusterLayout? = null,
    zoomTier: GalleryZoomTier? = null,
    onZoomTierChanged: ((GalleryZoomTier) -> Unit)? = null,
    enablePinchZoom: Boolean = true,
    leadingContent: (@Composable () -> Unit)? = null,
    readingAnchor: Long? = null,
    contactSheet: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null,
    showTopFloatingMonthStamp: Boolean = true,
    onActiveClusterChanged: ((MonthlyClusterSummary?) -> Unit)? = null,
    onAtTopChanged: ((Boolean) -> Unit)? = null,
    galleryRouteIsActive: Boolean? = null,
    modifier: Modifier = Modifier
) {
    val tileAccessibilityStrings = rememberTileAccessibilityStrings()
    CompositionLocalProvider(
        LocalReadingAnchor provides readingAnchor,
        LocalTileAccessibilityStrings provides tileAccessibilityStrings
    ) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val leadingCount = if (leadingContent == null) 0 else 1
    val scrubRailBottomInset = contentPadding.calculateBottomPadding().coerceAtLeast(16.dp)

    var internalZoomTier by rememberSaveable(columns) {
        mutableStateOf(defaultGalleryZoomTier(columns))
    }
    val activeZoomTier = zoomTier ?: internalZoomTier
    val effectiveGridColumns = if (activeZoomTier.isWaterfall) columns else activeZoomTier.gridColumns()

    var zoomHudPulseToken by remember { mutableIntStateOf(0) }
    var showZoomHud by remember { mutableStateOf(false) }
    var pendingAnchorEntryKey by remember { mutableStateOf<String?>(null) }
    val pinchScaleAnim = remember { Animatable(1f) }

    LaunchedEffect(zoomHudPulseToken) {
        if (zoomHudPulseToken > 0) {
            showZoomHud = true
            delay(1300L)
            showZoomHud = false
        }
    }

    val clusterLayout = if (showMonthStampOverlay) {
        precomputedClusterLayout ?: remember(entries, monthStamps) {
            buildTimelineClusterLayout(entries, monthStamps)
        }
    } else {
        null
    }

    val sheetItems = if (contactSheet && clusterLayout != null && !activeZoomTier.isWaterfall) {
        remember(clusterLayout, effectiveGridColumns, expandedBurstIds) {
            buildContactSheet(clusterLayout.gridItems, effectiveGridColumns, expandedBurstIds)
        }
    } else {
        null
    }

    val sheetClusterLayout = remember(clusterLayout, sheetItems) {
        if (clusterLayout == null || sheetItems == null) {
            null
        } else {
            val remappedClusters = ArrayList<MonthlyClusterSummary>(clusterLayout.clusters.size)
            for (index in sheetItems.indices) {
                val item = sheetItems[index]
                if (item is SheetItem.Roll) {
                    remappedClusters.add(item.divider.cluster.copy(firstGridIndex = index))
                }
            }
            TimelineClusterLayout(
                gridItems = clusterLayout.gridItems,
                clusters = remappedClusters
            )
        }
    }

    val waterfallLayout = remember(
        entries,
        expandedBurstIds,
        monthStamps,
        showMonthStampOverlay,
        activeZoomTier
    ) {
        if (activeZoomTier.isWaterfall) {
            buildWaterfallLayout(
                entries = entries,
                expandedBurstIds = expandedBurstIds,
                monthStamps = monthStamps,
                showMonthHeaders = showMonthStampOverlay,
                singleColumnImmersive = activeZoomTier == GalleryZoomTier.WATERFALL_1
            )
        } else {
            null
        }
    }

    // Navigation's default saver only keeps index/offset; removing a photo above the
    // viewport can put a different print at that index. Keep a small logical anchor
    // in a non-State holder so scroll updates never trigger full-grid recompositions.
    val gridCheckpointHolder = rememberSaveable(saver = galleryCheckpointHolderSaver) {
        GalleryScrollCheckpointHolder()
    }
    val waterfallCheckpointHolder = rememberSaveable(saver = galleryCheckpointHolderSaver) {
        GalleryScrollCheckpointHolder()
    }
    val trailingCount = if (trailingContent == null) 0 else 1

    fun gridKeyAt(index: Int): String? {
        if (leadingCount > 0 && index == 0) return "gallery_leading_content"
        val itemIndex = index - leadingCount
        val itemCount = when {
            sheetItems != null -> sheetItems.size
            clusterLayout != null -> clusterLayout.gridItems.size
            else -> entries.size
        }
        if (trailingCount > 0 && itemIndex == itemCount) return "gallery_trailing_content"
        return when {
            sheetItems != null -> sheetItems.getOrNull(itemIndex)?.key
            clusterLayout != null -> clusterLayout.gridItems.getOrNull(itemIndex)?.stableKey
            else -> entries.getOrNull(itemIndex)?.stableKey
        }
    }

    fun waterfallKeyAt(index: Int): String? {
        if (leadingCount > 0 && index == 0) return "gallery_leading_content"
        val rowIndex = index - leadingCount
        val rowCount = waterfallLayout?.rows?.size ?: 0
        if (trailingCount > 0 && rowIndex == rowCount) return "gallery_trailing_content"
        return when (val row = waterfallLayout?.rows?.getOrNull(rowIndex)) {
            is WaterfallRowItem.JustifiedPhotos -> row.cells.firstOrNull()?.entry?.stableKey ?: row.stableKey
            is WaterfallRowItem.ExpandedBurst -> row.burst.stableKey
            is WaterfallRowItem.MonthHeader -> row.stableKey
            is WaterfallRowItem.DayHeader -> row.stableKey
            null -> null
        }
    }

    val gridItemCount = when {
        sheetItems != null -> sheetItems.size
        clusterLayout != null -> clusterLayout.gridItems.size
        else -> entries.size
    } + leadingCount + trailingCount
    val waterfallRows = waterfallLayout?.rows.orEmpty()
    val waterfallItemCount = waterfallRows.size + leadingCount + trailingCount

    fun resolveWaterfallCheckpoint(checkpoint: GalleryScrollCheckpoint): Pair<Int, Int> {
        if (waterfallItemCount <= 0) return 0 to 0
        fun waterfallIndex(key: String): Int = when {
            leadingCount > 0 && key == "gallery_leading_content" -> 0
            trailingCount > 0 && key == "gallery_trailing_content" -> leadingCount + waterfallRows.size
            key.isEmpty() -> -1
            else -> waterfallRows.indices.firstOrNull { rowIndex ->
                when (val row = waterfallRows[rowIndex]) {
                    is WaterfallRowItem.JustifiedPhotos -> row.cells.any { it.entry.stableKey == key }
                    else -> waterfallKeyAt(rowIndex + leadingCount) == key
                }
            }?.plus(leadingCount) ?: -1
        }
        val anchorIndex = waterfallIndex(checkpoint.anchor)
        if (anchorIndex >= 0) return anchorIndex to checkpoint.offset
        val neighborIndex = waterfallIndex(checkpoint.next)
        if (neighborIndex >= 0) return neighborIndex to 0
        return checkpoint.index.coerceIn(0, waterfallItemCount - 1) to 0
    }

    val initialGridCheckpoint = gridCheckpointHolder.value
    val hasPendingGridCheckpoint = initialGridCheckpoint.anchor.isNotEmpty() ||
        initialGridCheckpoint.index > 0 || initialGridCheckpoint.offset > 0
    var restoredGridCheckpoint by remember { mutableStateOf(gridItemCount > 0 || !hasPendingGridCheckpoint) }
    val gridState = if (galleryRouteIsActive != null) {
        remember {
            val initial = resolveGalleryCheckpoint(initialGridCheckpoint, gridItemCount, ::gridKeyAt)
            LazyGridState(initial.first, initial.second)
        }
    } else {
        rememberLazyGridState()
    }
    val initialWaterfallCheckpoint = waterfallCheckpointHolder.value
    val hasPendingWaterfallCheckpoint = initialWaterfallCheckpoint.anchor.isNotEmpty() ||
        initialWaterfallCheckpoint.index > 0 || initialWaterfallCheckpoint.offset > 0
    var restoredWaterfallCheckpoint by remember { mutableStateOf(waterfallItemCount > 0 || !hasPendingWaterfallCheckpoint) }
    val waterfallListState = if (galleryRouteIsActive != null) {
        remember {
            val initial = resolveWaterfallCheckpoint(initialWaterfallCheckpoint)
            LazyListState(initial.first, initial.second)
        }
    } else {
        rememberLazyListState()
    }

    LaunchedEffect(galleryRouteIsActive, restoredGridCheckpoint, gridItemCount, sheetItems, clusterLayout, entries) {
        if (galleryRouteIsActive != null && !restoredGridCheckpoint && gridItemCount > 0) {
            val target = resolveGalleryCheckpoint(gridCheckpointHolder.value, gridItemCount, ::gridKeyAt)
            gridState.scrollToItem(target.first, target.second)
            restoredGridCheckpoint = true
        }
    }
    LaunchedEffect(galleryRouteIsActive, restoredWaterfallCheckpoint, waterfallItemCount, waterfallLayout) {
        if (galleryRouteIsActive != null && !restoredWaterfallCheckpoint && waterfallItemCount > 0) {
            val target = resolveWaterfallCheckpoint(waterfallCheckpointHolder.value)
            waterfallListState.scrollToItem(target.first, target.second)
            restoredWaterfallCheckpoint = true
        }
    }

    val captureCurrentCheckpoint by rememberUpdatedState {
        if (activeZoomTier.isWaterfall) {
            if (restoredWaterfallCheckpoint && waterfallListState.layoutInfo.visibleItemsInfo.isNotEmpty()) {
                val index = waterfallListState.firstVisibleItemIndex
                waterfallCheckpointHolder.value = GalleryScrollCheckpoint(
                    anchor = waterfallKeyAt(index).orEmpty(),
                    next = waterfallKeyAt(index + 1).orEmpty(),
                    index = index,
                    offset = waterfallListState.firstVisibleItemScrollOffset
                )
            }
        } else {
            if (restoredGridCheckpoint && gridState.layoutInfo.visibleItemsInfo.isNotEmpty()) {
                val index = gridState.firstVisibleItemIndex
                gridCheckpointHolder.value = GalleryScrollCheckpoint(
                    anchor = gridKeyAt(index).orEmpty(),
                    next = gridKeyAt(index + 1).orEmpty(),
                    index = index,
                    offset = gridState.firstVisibleItemScrollOffset
                )
            }
        }
    }

    // Capture checkpoints only when scrolling settles or when leaving the route/composition,
    // instead of allocating and recomposing on every scroll pixel at 60-120Hz.
    LaunchedEffect(galleryRouteIsActive, activeZoomTier.isWaterfall) {
        if (galleryRouteIsActive == false) {
            captureCurrentCheckpoint()
            return@LaunchedEffect
        }
        if (galleryRouteIsActive != true) return@LaunchedEffect
        if (activeZoomTier.isWaterfall) {
            snapshotFlow { !waterfallListState.isScrollInProgress }
                .distinctUntilChanged()
                .collect { settled -> if (settled) captureCurrentCheckpoint() }
        } else {
            snapshotFlow { !gridState.isScrollInProgress }
                .distinctUntilChanged()
                .collect { settled -> if (settled) captureCurrentCheckpoint() }
        }
    }
    DisposableEffect(galleryRouteIsActive) {
        onDispose {
            if (galleryRouteIsActive != null) {
                captureCurrentCheckpoint()
            }
        }
    }

    if (onAtTopChanged != null) {
        val latestOnAtTopChanged by rememberUpdatedState(onAtTopChanged)
        LaunchedEffect(activeZoomTier.isWaterfall) {
            snapshotFlow {
                if (activeZoomTier.isWaterfall) {
                    waterfallListState.firstVisibleItemIndex == 0 &&
                        waterfallListState.firstVisibleItemScrollOffset == 0
                } else {
                    gridState.firstVisibleItemIndex == 0 &&
                        gridState.firstVisibleItemScrollOffset == 0
                }
            }
                .distinctUntilChanged()
                .collect { atTop -> latestOnAtTopChanged(atTop) }
        }
    }

    fun captureCurrentAnchorKey(): String? {
        return if (activeZoomTier.isWaterfall) {
            val rows = waterfallLayout?.rows.orEmpty()
            val startIdx = (waterfallListState.firstVisibleItemIndex - leadingCount).coerceIn(0, (rows.lastIndex).coerceAtLeast(0))
            for (i in startIdx until rows.size) {
                when (val r = rows[i]) {
                    is WaterfallRowItem.JustifiedPhotos -> return r.cells.firstOrNull()?.entry?.stableKey
                    is WaterfallRowItem.ExpandedBurst -> return r.burst.stableKey
                    else -> Unit
                }
            }
            null
        } else if (sheetItems != null) {
            val startIdx = (gridState.firstVisibleItemIndex - leadingCount).coerceIn(0, (sheetItems.lastIndex).coerceAtLeast(0))
            for (i in startIdx until sheetItems.size) {
                val it = sheetItems[i]
                if (it is SheetItem.Frame) return it.item.entry.stableKey
            }
            null
        } else if (clusterLayout != null) {
            val items = clusterLayout.gridItems
            val startIdx = (gridState.firstVisibleItemIndex - leadingCount).coerceIn(0, (items.lastIndex).coerceAtLeast(0))
            for (i in startIdx until items.size) {
                val it = items[i]
                if (it is TimelineGridItem.MediaEntry) return it.entry.stableKey
            }
            null
        } else {
            entries.getOrNull((gridState.firstVisibleItemIndex - leadingCount).coerceAtLeast(0))?.stableKey
        }
    }

    fun updateZoomTier(next: GalleryZoomTier) {
        if (next == activeZoomTier) return
        pendingAnchorEntryKey = captureCurrentAnchorKey()
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (onZoomTierChanged != null) {
            onZoomTierChanged(next)
        } else {
            internalZoomTier = next
        }
        zoomHudPulseToken++
    }

    // Drive the existing layout-aware anchor only for a real item. A visible source
    // keeps its exact offset. Missing IDs must never jump to the first row.
    val sources = LocalPhotoTransitionRegistry.current
    val sourceOwner = LocalLifecycleOwner.current
    LaunchedEffect(readingAnchor) {
        val id = readingAnchor ?: return@LaunchedEffect
        if (sources?.boundsFor(PhotoSource(sourceOwner, id)) != null) return@LaunchedEffect
        val entry = entries.firstOrNull { item ->
            when (item) {
                is GalleryEntry.Single -> item.photo.id == id
                is GalleryEntry.Burst -> item.photos.any { it.id == id }
            }
        } ?: return@LaunchedEffect
        if (entry is GalleryEntry.Burst && entry.groupId !in expandedBurstIds) onToggleBurst(entry.groupId)
        pendingAnchorEntryKey = entry.stableKey
    }

    // Preserve visual scroll anchor cleanly across Grid <-> Waterfall transitions
    LaunchedEffect(activeZoomTier.isWaterfall, pendingAnchorEntryKey) {
        val anchorKey = pendingAnchorEntryKey ?: return@LaunchedEffect
        if (activeZoomTier.isWaterfall) {
            val rows = waterfallLayout?.rows.orEmpty()
            val targetRowIdx = rows.indexOfFirst { row ->
                when (row) {
                    is WaterfallRowItem.JustifiedPhotos -> row.cells.any { it.entry.stableKey == anchorKey }
                    is WaterfallRowItem.ExpandedBurst -> row.burst.stableKey == anchorKey
                    else -> false
                }
            }
            if (targetRowIdx >= 0) {
                runCatching { waterfallListState.scrollToItem(targetRowIdx + leadingCount) }
            }
        } else {
            val targetGridIdx = if (sheetItems != null) {
                sheetItems.indexOfFirst { it is SheetItem.Frame && it.item.entry.stableKey == anchorKey }
            } else if (clusterLayout != null) {
                clusterLayout.gridItems.indexOfFirst { it is TimelineGridItem.MediaEntry && it.entry.stableKey == anchorKey }
            } else {
                entries.indexOfFirst { it.stableKey == anchorKey }
            }
            if (targetGridIdx >= 0) {
                runCatching { gridState.scrollToItem(targetGridIdx + leadingCount) }
            }
        }
        pendingAnchorEntryKey = null
    }

    val monthPhotosMap = remember(entries, isSelectionMode, showMonthStampOverlay) {
        if (!isSelectionMode || !showMonthStampOverlay) {
            emptyMap()
        } else {
            val map = HashMap<String, ArrayList<PhotoItemEntity>>()
            for (entry in entries) {
                val key = "${entry.primaryPhoto.year}-${entry.primaryPhoto.month.toString().padStart(2, '0')}"
                val list = map.getOrPut(key) { ArrayList() }
                when (entry) {
                    is GalleryEntry.Single -> list.add(entry.photo)
                    is GalleryEntry.Burst -> list.addAll(entry.photos)
                }
            }
            map
        }
    }

    // Density-calibrated thumbnail decode size capped tightly to keep memory & texture upload fast
    val gridThumbPx = remember(density, effectiveGridColumns) {
        val approxTileDp = (360f / effectiveGridColumns.coerceAtLeast(1))
        with(density) { (approxTileDp * 0.88f).dp.toPx().toInt() }
            .coerceIn(180, ImageDownsampleTier.GRID_THUMB.maxSizePx)
    }

    val pinchModifier = if (enablePinchZoom) {
        Modifier.galleryPinchZoomGesture(
            scope = coroutineScope,
            pinchScaleAnim = pinchScaleAnim,
            onZoomIn = { updateZoomTier(activeZoomTier.zoomIn()) },
            onZoomOut = { updateZoomTier(activeZoomTier.zoomOut()) }
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(pinchModifier)
            .graphicsLayer {
                val s = pinchScaleAnim.value
                scaleX = s
                scaleY = s
            }
    ) {
        AnimatedContent(
            targetState = activeZoomTier.isWaterfall,
            transitionSpec = {
                (fadeIn(tween(MotionTokens.FADE_IN_MS, easing = FastOutSlowInEasing)) +
                    scaleIn(initialScale = 0.97f, animationSpec = tween(MotionTokens.FADE_IN_MS, easing = FastOutSlowInEasing))) togetherWith
                    fadeOut(tween(MotionTokens.FADE_OUT_MS))
            },
            label = "gallery_grid_waterfall_mode",
            modifier = Modifier.fillMaxSize()
        ) { isWaterfall ->
            if (isWaterfall && waterfallLayout != null) {
                Box(modifier = Modifier.fillMaxSize()) {
                    GalleryJustifiedWaterfallList(
                        layoutResult = waterfallLayout,
                        listState = waterfallListState,
                        singleColumnImmersive = activeZoomTier == GalleryZoomTier.WATERFALL_1,
                        showMonthHeaders = showMonthStampOverlay,
                        contentPadding = contentPadding,
                        isSelectionMode = isSelectionMode,
                        selectedPhotoIds = selectedPhotoIds,
                        monthPhotosMap = monthPhotosMap,
                        haptic = haptic,
                        onToggleBurst = onToggleBurst,
                        onSelectBestInBurst = onSelectBestInBurst,
                        onKeepBestInBurst = onKeepBestInBurst,
                        onTrashSinglePhoto = onTrashSinglePhoto,
                        onPhotoClick = onPhotoClick,
                        onToggleSelectPhotos = onToggleSelectPhotos,
                        onLongPressSelectPhotos = onLongPressSelectPhotos,
                        onCleanMonth = onCleanMonth,
                        leadingContent = leadingContent,
                        trailingContent = trailingContent
                    )

                    if (showMonthStampOverlay) {
                        TimelineMonthStampOverlay(
                            listState = waterfallListState,
                            clusterLayout = waterfallLayout.clusterLayout,
                            leadingItemCount = leadingCount,
                            totalScrollableItemCount = waterfallLayout.rows.size,
                            showTopFloatingStamp = showTopFloatingMonthStamp,
                            bottomRailInset = scrubRailBottomInset,
                            onActiveClusterChanged = onActiveClusterChanged,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            } else if (sheetItems != null) {
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(effectiveGridColumns),
                        contentPadding = PaddingValues(
                            top = contentPadding.calculateTopPadding(),
                            bottom = contentPadding.calculateBottomPadding()
                        ),
                        modifier = Modifier.fillMaxSize().testTag("contact_sheet")
                    ) {
                    if (leadingContent != null) {
                        item(key = "gallery_leading_content", span = { GridItemSpan(maxLineSpan) }) {
                            leadingContent()
                        }
                    }
                    items(
                        items = sheetItems,
                        key = { it.key },
                        contentType = { item ->
                            when (item) {
                                is SheetItem.Roll -> "roll"
                                is SheetItem.Frame -> if (item.fullSpan) "frame_full" else "frame"
                                is SheetItem.Blank -> "blank"
                                is SheetItem.Tail -> "tail"
                            }
                        },
                        span = { item ->
                            val full = when (item) {
                                is SheetItem.Roll, is SheetItem.Tail -> true
                                is SheetItem.Frame -> item.fullSpan
                                is SheetItem.Blank -> false
                            }
                            GridItemSpan(if (full) maxLineSpan else 1)
                        }
                    ) { item ->
                        when (item) {
                            is SheetItem.Roll -> {
                                val cluster = item.divider.cluster
                                val monthPhotos = monthPhotosMap[cluster.yearMonthKey].orEmpty()
                                ContactRollHeader(
                                    roll = item,
                                    trailing = when {
                                        isSelectionMode && monthPhotos.isNotEmpty() -> {
                                            {
                                                val all = monthPhotos.all { it.id in selectedPhotoIds }
                                                ContactRollAction(
                                                    label = stringResource(
                                                        if (all) R.string.gallery_contact_deselect_all else R.string.gallery_contact_select_all
                                                    ),
                                                    filled = all,
                                                    tag = "gallery_select_month_${cluster.yearMonthKey}",
                                                    onClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onToggleSelectPhotos(monthPhotos)
                                                    }
                                                )
                                            }
                                        }
                                        !isSelectionMode && onCleanMonth != null -> {
                                            {
                                                ContactRollAction(
                                                    label = stringResource(
                                                        if (cluster.isCleaned) R.string.gallery_contact_revisit else R.string.gallery_contact_clean
                                                    ),
                                                    filled = cluster.isCleaned,
                                                    tag = "timeline_clean_month_${cluster.yearMonthKey}",
                                                    onClick = { onCleanMonth(cluster.year, cluster.month, cluster.isCleaned) }
                                                )
                                            }
                                        }
                                        else -> null
                                    }
                                )
                            }
                            is SheetItem.Frame -> FilmFrame(label = item.label) {
                                GalleryEntryGridCell(
                                    entry = item.item.entry,
                                    thumbSizePx = gridThumbPx,
                                    expandedBurstIds = expandedBurstIds,
                                    isSelectionMode = isSelectionMode,
                                    selectedPhotoIds = selectedPhotoIds,
                                    haptic = haptic,
                                    onToggleBurst = onToggleBurst,
                                    onSelectBestInBurst = onSelectBestInBurst,
                                    onKeepBestInBurst = onKeepBestInBurst,
                                    onTrashSinglePhoto = onTrashSinglePhoto,
                                    onPhotoClick = onPhotoClick,
                                    onToggleSelectPhotos = onToggleSelectPhotos,
                                    onLongPressSelectPhotos = onLongPressSelectPhotos
                                )
                            }
                            is SheetItem.Blank -> FilmBlank()
                            is SheetItem.Tail -> FilmSprockets(top = false)
                        }
                    }
                    if (trailingContent != null) {
                        item(key = "gallery_trailing_content", span = { GridItemSpan(maxLineSpan) }) {
                            trailingContent()
                        }
                    }
                }
                if (showMonthStampOverlay && sheetClusterLayout != null) {
                    TimelineMonthStampOverlay(
                        gridState = gridState,
                        clusterLayout = sheetClusterLayout,
                        leadingItemCount = leadingCount,
                        totalScrollableItemCount = sheetItems.size,
                        showTopFloatingStamp = showTopFloatingMonthStamp,
                        bottomRailInset = scrubRailBottomInset,
                        onActiveClusterChanged = onActiveClusterChanged,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            } else if (showMonthStampOverlay && clusterLayout != null) {
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(effectiveGridColumns),
                        contentPadding = contentPadding,
                        horizontalArrangement = Arrangement.spacedBy(if (effectiveGridColumns >= 4) 7.dp else 10.dp),
                        verticalArrangement = Arrangement.spacedBy(if (effectiveGridColumns >= 4) 8.dp else 12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (leadingContent != null) {
                            item(key = "gallery_leading_content", span = { GridItemSpan(maxLineSpan) }) {
                                leadingContent()
                            }
                        }
                        items(
                            items = clusterLayout.gridItems,
                            key = { it.stableKey },
                            contentType = { item ->
                                when (item) {
                                    is TimelineGridItem.MonthDivider -> "month_divider"
                                    is TimelineGridItem.MediaEntry -> when (val entry = item.entry) {
                                        is GalleryEntry.Single -> "single"
                                        is GalleryEntry.Burst -> if (entry.groupId in expandedBurstIds) "burst_expanded" else "burst_collapsed"
                                    }
                                }
                            },
                            span = { item ->
                                val fullSpan = when (item) {
                                    is TimelineGridItem.MonthDivider -> true
                                    is TimelineGridItem.MediaEntry ->
                                        item.entry is GalleryEntry.Burst && item.entry.groupId in expandedBurstIds
                                }
                                GridItemSpan(if (fullSpan) maxLineSpan else 1)
                            }
                        ) { item ->
                            when (item) {
                                is TimelineGridItem.MonthDivider -> {
                                    val monthPhotos = monthPhotosMap[item.cluster.yearMonthKey].orEmpty()
                                    val isMonthAllSelected = isSelectionMode && monthPhotos.isNotEmpty() &&
                                        monthPhotos.all { it.id in selectedPhotoIds }
                                    DecoMonthClusterHeader(
                                        cluster = item.cluster,
                                        isSelectionMode = isSelectionMode,
                                        isMonthAllSelected = isMonthAllSelected,
                                        onToggleSelectMonth = if (isSelectionMode && monthPhotos.isNotEmpty()) {
                                            {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onToggleSelectPhotos(monthPhotos)
                                            }
                                        } else null,
                                        onCleanMonth = onCleanMonth?.let { cb ->
                                            { cb(item.cluster.year, item.cluster.month, item.cluster.isCleaned) }
                                        }
                                    )
                                }

                                is TimelineGridItem.MediaEntry -> {
                                    GalleryEntryGridCell(
                                        entry = item.entry,
                                        thumbSizePx = gridThumbPx,
                                        expandedBurstIds = expandedBurstIds,
                                        isSelectionMode = isSelectionMode,
                                        selectedPhotoIds = selectedPhotoIds,
                                        haptic = haptic,
                                        onToggleBurst = onToggleBurst,
                                        onSelectBestInBurst = onSelectBestInBurst,
                                        onKeepBestInBurst = onKeepBestInBurst,
                                        onTrashSinglePhoto = onTrashSinglePhoto,
                                        onPhotoClick = onPhotoClick,
                                        onToggleSelectPhotos = onToggleSelectPhotos,
                                        onLongPressSelectPhotos = onLongPressSelectPhotos
                                    )
                                }
                            }
                        }
                        if (trailingContent != null) {
                            item(key = "gallery_trailing_content", span = { GridItemSpan(maxLineSpan) }) {
                                trailingContent()
                            }
                        }
                    }

                    TimelineMonthStampOverlay(
                        gridState = gridState,
                        clusterLayout = clusterLayout,
                        leadingItemCount = leadingCount,
                        showTopFloatingStamp = showTopFloatingMonthStamp,
                        bottomRailInset = scrubRailBottomInset,
                        onActiveClusterChanged = onActiveClusterChanged,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(effectiveGridColumns),
                    contentPadding = contentPadding,
                    horizontalArrangement = Arrangement.spacedBy(if (effectiveGridColumns >= 4) 7.dp else 10.dp),
                    verticalArrangement = Arrangement.spacedBy(if (effectiveGridColumns >= 4) 8.dp else 12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (leadingContent != null) {
                        item(key = "gallery_leading_content", span = { GridItemSpan(maxLineSpan) }) {
                            leadingContent()
                        }
                    }
                    items(
                        items = entries,
                        key = { it.stableKey },
                        contentType = { entry ->
                            when (entry) {
                                is GalleryEntry.Single -> "single"
                                is GalleryEntry.Burst -> if (entry.groupId in expandedBurstIds) "burst_expanded" else "burst_collapsed"
                            }
                        },
                        span = { entry ->
                            val isExpandedBurst = entry is GalleryEntry.Burst && entry.groupId in expandedBurstIds
                            GridItemSpan(if (isExpandedBurst) maxLineSpan else 1)
                        }
                    ) { entry ->
                        GalleryEntryGridCell(
                            entry = entry,
                            thumbSizePx = gridThumbPx,
                            expandedBurstIds = expandedBurstIds,
                            isSelectionMode = isSelectionMode,
                            selectedPhotoIds = selectedPhotoIds,
                            haptic = haptic,
                            onToggleBurst = onToggleBurst,
                            onSelectBestInBurst = onSelectBestInBurst,
                            onKeepBestInBurst = onKeepBestInBurst,
                            onTrashSinglePhoto = onTrashSinglePhoto,
                            onPhotoClick = onPhotoClick,
                            onToggleSelectPhotos = onToggleSelectPhotos,
                            onLongPressSelectPhotos = onLongPressSelectPhotos
                        )
                    }
                    if (trailingContent != null) {
                        item(key = "gallery_trailing_content", span = { GridItemSpan(maxLineSpan) }) {
                            trailingContent()
                        }
                    }
                }
            }
        }

        // Ephemeral floating zoom-tier HUD pill when pinch-zooming（摩登画报：深墨签底 + 纸黄字 + 金点）
        AnimatedVisibility(
            visible = showZoomHud,
            enter = fadeIn(tween(MotionTokens.FADE_OUT_MS)) + slideInVertically(tween(MotionTokens.FADE_IN_MS)) { -it / 2 },
            exit = fadeOut(tween(MotionTokens.PAGE_OUT_MS)) + slideOutVertically(tween(MotionTokens.FADE_IN_MS)) { -it / 3 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(PillShape)
                    .background(SequencePillBg)
                    .border(0.9.dp, DecoBadgeBorder, PillShape)
                    .padding(horizontal = 13.dp, vertical = 6.dp)
                    .testTag("gallery_zoom_tier_hud")
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(DecoGold)
                )
                Text(
                    text = activeZoomTier.displayLabel(),
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = DecoDisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = DecoPaperCream
                )

            }
        }
    }
    }
}

internal data class GalleryScrollCheckpoint(
    val anchor: String = "",
    val next: String = "",
    val index: Int = 0,
    val offset: Int = 0
)

private class GalleryScrollCheckpointHolder(
    var value: GalleryScrollCheckpoint = GalleryScrollCheckpoint()
)

private val galleryCheckpointHolderSaver = listSaver<GalleryScrollCheckpointHolder, Any>(
    save = { listOf(it.value.anchor, it.value.next, it.value.index, it.value.offset) },
    restore = {
        GalleryScrollCheckpointHolder(
            GalleryScrollCheckpoint(it[0] as String, it[1] as String, it[2] as Int, it[3] as Int)
        )
    }
)

internal fun resolveGalleryCheckpoint(
    checkpoint: GalleryScrollCheckpoint,
    itemCount: Int,
    keyAt: (Int) -> String?
): Pair<Int, Int> {
    if (itemCount <= 0) return 0 to 0
    fun position(key: String) = if (key.isEmpty()) null else (0 until itemCount).firstOrNull { keyAt(it) == key }
    val anchor = position(checkpoint.anchor)
    if (anchor != null) return anchor to checkpoint.offset
    val next = position(checkpoint.next)
    if (next != null) return next to 0
    return checkpoint.index.coerceIn(0, itemCount - 1) to 0
}
