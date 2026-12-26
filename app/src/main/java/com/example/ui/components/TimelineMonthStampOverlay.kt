package com.example.ui.components

import com.example.ui.theme.MotionTokens
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MonthStampEntity
import com.example.data.PhotoRepository
import com.example.ui.GalleryEntry
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoScrimInk
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoType
import com.example.ui.theme.LocalFlipYearPalette
import com.example.ui.theme.monoNumericDataAnnotatedString
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// =====================================================================
// 摩登画报造型令牌（design-demos/deco-app.html：3~4dp 画片圆角、金双线画框、
// 朱红小签、金边跳签）。色彩一律走 ui/theme Deco 令牌（日光画廊/暗夜暗房双套），
// 仅朱红小签的纸黄受光边为浅暗同值不变量（纸黄只压照片暗部 / 朱红底 —— 可读性红线）。
// =====================================================================
private val StampOverlayShape = RoundedCornerShape(3.dp)
private val JumpChipShape = RoundedCornerShape(3.dp)
private val ScrollFlagShape = RoundedCornerShape(3.dp)

// 朱红小签的纸黄受光边（原型朱红徽语法 border 1px rgba(239,227,200,0.25)）
private val VermTagCreamRim = Color(0x40EFE3C8)
private val VermTagCreamRimActive = Color(0x70EFE3C8)

// 干支纪年（通式推算，同 BurstGalleryGrid 画报月头语法：2026 丙午 / 2025 乙巳 …）
private val StampGanZhiStems = listOf("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸")
private val StampGanZhiBranches = listOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")

private fun stampGanZhi(year: Int): String =
    StampGanZhiStems[(year - 4).mod(10)] + StampGanZhiBranches[(year - 4).mod(12)]

private fun stampChineseMonth(month: Int): String = when (month) {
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
 * Aggregated monthly cluster metadata used both for inline section stamps and the
 * scroll-responsive floating timeline overlay (e.g., "Jan 2026").
 */
@Immutable
data class MonthlyClusterSummary(
    val yearMonthKey: String,
    val year: Int,
    val month: Int,
    val stampLabel: String,
    val photoCount: Int,
    val videoCount: Int,
    val burstGroupCount: Int,
    val favoriteCount: Int = 0,
    val totalBytes: Long,
    val firstGridIndex: Int,
    val isCleaned: Boolean
) {
    val totalMediaCount: Int
        get() = photoCount + videoCount

    val compactSummaryText: String
        get() = buildString {
            append("${totalMediaCount} 项")
            if (burstGroupCount > 0) {
                append(" · ${burstGroupCount} 连拍")
            }
            if (videoCount > 0 && photoCount > 0) {
                append(" · ${videoCount} 视频")
            }
            if (favoriteCount > 0) {
                append(" · 珍藏 $favoriteCount")
            }
            append(" · ${formatStorageSize(totalBytes)}")
        }
}

/**
 * Unified grid item model for chronological timelines displaying monthly cluster dividers
 * interspersed with photo & burst entries.
 */
@Immutable
sealed interface TimelineGridItem {
    val stableKey: String

    @Immutable
    data class MonthDivider(val cluster: MonthlyClusterSummary) : TimelineGridItem {
        override val stableKey: String = "month_divider_${cluster.yearMonthKey}_${cluster.firstGridIndex}"
    }

    @Immutable
    data class MediaEntry(val entry: GalleryEntry) : TimelineGridItem {
        override val stableKey: String = entry.stableKey
    }
}

/**
 * Pre-computed O(N) timeline cluster index supporting O(log M) binary search from any
 * visible [LazyGridState.firstVisibleItemIndex] to its owning [MonthlyClusterSummary].
 */
@Immutable
data class TimelineClusterLayout(
    val gridItems: List<TimelineGridItem>,
    val clusters: List<MonthlyClusterSummary>
) {
    fun clusterForVisibleIndex(firstVisibleIndex: Int): MonthlyClusterSummary? {
        if (clusters.isEmpty()) return null
        if (firstVisibleIndex <= clusters.first().firstGridIndex) return clusters.first()
        var low = 0
        var high = clusters.lastIndex
        var result = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (clusters[mid].firstGridIndex <= firstVisibleIndex) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return clusters[result]
    }
}

/**
 * Groups chronologically ordered [GalleryEntry] items into monthly clusters in a single linear pass.
 */
fun buildTimelineClusterLayout(
    entries: List<GalleryEntry>,
    monthStamps: Map<String, MonthStampEntity> = emptyMap()
): TimelineClusterLayout {
    if (entries.isEmpty()) {
        return TimelineClusterLayout(emptyList(), emptyList())
    }

    val gridItems = ArrayList<TimelineGridItem>(entries.size + 16)
    val clusters = ArrayList<MonthlyClusterSummary>(16)

    var index = 0
    while (index < entries.size) {
        val anchorPhoto = entries[index].primaryPhoto
        val year = anchorPhoto.year
        val month = anchorPhoto.month
        val ymKey = PhotoRepository.yearMonthKey(year, month)

        var photoCount = 0
        var videoCount = 0
        var burstGroupCount = 0
        var favoriteCount = 0
        var totalBytes = 0L

        val startEntryIndex = index
        while (index < entries.size) {
            val p = entries[index].primaryPhoto
            if (p.year != year || p.month != month) break
            when (val e = entries[index]) {
                is GalleryEntry.Single -> {
                    if (e.photo.isVideo) videoCount++ else photoCount++
                    if (e.photo.isFavorite) favoriteCount++
                    totalBytes += e.photo.fileSizeBytes
                }
                is GalleryEntry.Burst -> {
                    burstGroupCount++
                    for (member in e.photos) {
                        if (member.isVideo) videoCount++ else photoCount++
                        if (member.isFavorite) favoriteCount++
                        totalBytes += member.fileSizeBytes
                    }
                }
            }
            index++
        }

        val firstGridIndex = gridItems.size
        val summary = MonthlyClusterSummary(
            yearMonthKey = ymKey,
            year = year,
            month = month,
            stampLabel = formatMonthSummaryStamp(year, month),
            photoCount = photoCount,
            videoCount = videoCount,
            burstGroupCount = burstGroupCount,
            favoriteCount = favoriteCount,
            totalBytes = totalBytes,
            firstGridIndex = firstGridIndex,
            isCleaned = monthStamps.containsKey(ymKey)
        )
        clusters.add(summary)
        gridItems.add(TimelineGridItem.MonthDivider(summary))

        for (i in startEntryIndex until index) {
            gridItems.add(TimelineGridItem.MediaEntry(entries[i]))
        }
    }

    return TimelineClusterLayout(gridItems = gridItems, clusters = clusters)
}

/**
 * 摩登画报 · 月头画报栏目线（deco-app.html 画廊屏月头语法，与 BurstGalleryGrid.DecoMonthClusterHeader
 * 同构）：衬线月名 20sp + 金色干支纪年副标 12sp + 弱金通栏细线 + 计数与金边动作跳签。
 * 供瀑布流模式（GalleryWaterfallLayout）使用；选本月 / 整理·重温 / 已整理标记与 testTag 原样保留。
 */
@Composable
fun MonthlyClusterHeaderStamp(
    cluster: MonthlyClusterSummary,
    isSelectionMode: Boolean = false,
    isMonthAllSelected: Boolean = false,
    onToggleSelectMonth: (() -> Unit)? = null,
    onCleanMonth: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val deco = LocalFlipYearPalette.current
    if (isSelectionMode && onToggleSelectMonth != null) {
        GalleryMonthSelectionHeader(
            monthLabel = stampChineseMonth(cluster.month),
            monthKey = cluster.yearMonthKey,
            isMonthAllSelected = isMonthAllSelected,
            onToggleSelectMonth = onToggleSelectMonth,
            modifier = modifier
        )
        return
    }
    val stackMetaForLargeText = LocalDensity.current.fontScale >= 1.25f
    val headerModifier = modifier
        .fillMaxWidth()
        .padding(top = 10.dp, bottom = 4.dp)
        .testTag("timeline_cluster_header_${cluster.yearMonthKey}")

    val monthTitle: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stampChineseMonth(cluster.month),
                fontFamily = DecoDisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                letterSpacing = 0.6.sp,
                color = deco.decoInkOnGround
            )
            Text(
                text = "${stampGanZhi(cluster.year)}年",
                fontSize = 12.sp,
                fontFamily = DecoDisplayFontFamily,
                letterSpacing = 1.2.sp,
                color = deco.decoGold
            )
        }
    }

    val metadata: @Composable (Modifier) -> Unit = { textModifier ->
        Text(
            text = monoNumericDataAnnotatedString(cluster.compactSummaryText),
            style = DecoType.Meta,
            color = deco.decoInkOnGround.copy(alpha = 0.62f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = textModifier
        )
    }

    val actionContent: @Composable () -> Unit = {
        if (!isSelectionMode && onCleanMonth != null) {
            Surface(
                onClick = onCleanMonth,
                shape = JumpChipShape,
                color = if (cluster.isCleaned) deco.decoGold else Color.Transparent,
                border = BorderStroke(1.dp, deco.decoGold.copy(alpha = 0.55f)),
                modifier = Modifier.testTag("timeline_clean_month_${cluster.yearMonthKey}")
            ) {
                Text(
                    text = stringResource(if (cluster.isCleaned) R.string.month_revisit_short else R.string.similarity_organize),
                    style = DecoType.ActionCompact,
                    color = if (cluster.isCleaned) deco.decoMat else deco.decoGold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    maxLines = 1
                )
            }
        } else if (cluster.isCleaned) {
            DecoIcon(
                kind = DecoIconKind.CHECK_CIRCLE,
                color = deco.decoGold,
                iconSize = 13.dp,
                contentDescription = stringResource(R.string.timeline_month_cleaned_tag)
            )
        }
    }

    if (stackMetaForLargeText) {
        Column(
            modifier = headerModifier,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                monthTitle()
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(1.dp)
                        .background(deco.decoGold.copy(alpha = 0.45f))
                )
                actionContent()
            }
            metadata(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = headerModifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            monthTitle()
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterEnd
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(deco.decoGold.copy(alpha = 0.45f))
                )
                metadata(
                    Modifier.background(deco.decoGround)
                )
            }
            actionContent()
        }
    }
}

/**
 * Scroll-responsive visual overlay component that floats above the photo timeline and stamps
 * the active monthly photo cluster (e.g., "Jan 2026" + photo/burst/storage summary) as the
 * user scrolls.
 *
 * 摩登画报重绘：浮动月戳 = DecoMat 纸面章 + 金双线画框（1.5dp 金描边 + 3dp 内衬弱金发丝线），
 * 左侧朱红小方章日历徽（纸黄字），衬线月名 + 金干支纪年副标；滚动快速签 = 朱红小签（纸黄字）。
 *
 * Performance Architecture:
 * - Reads [LazyGridState.firstVisibleItemIndex] and [LazyGridState.isScrollInProgress] strictly
 *   inside `derivedStateOf` in a sibling overlay layer — zero recomposition leaks into grid cells.
 * - Uses O(log M) binary search on pre-computed [TimelineClusterLayout].
 * - Draws the gold double-line frame in a single GPU-cheap `drawBehind` pass.
 */
@Composable
fun TimelineMonthStampOverlay(
    gridState: LazyGridState,
    clusterLayout: TimelineClusterLayout,
    modifier: Modifier = Modifier,
    leadingItemCount: Int = 0,
    totalScrollableItemCount: Int = clusterLayout.gridItems.size,
    showTopFloatingStamp: Boolean = true,
    bottomRailInset: Dp = 108.dp,
    onActiveClusterChanged: ((MonthlyClusterSummary?) -> Unit)? = null
) {
    TimelineMonthStampOverlayCore(
        firstVisibleIndexProvider = { (gridState.firstVisibleItemIndex - leadingItemCount).coerceAtLeast(0) },
        canScrollBackwardProvider = { gridState.canScrollBackward },
        canScrollForwardProvider = { gridState.canScrollForward },
        visibleItemCountProvider = { gridState.layoutInfo.visibleItemsInfo.size },
        isScrollingProvider = { gridState.isScrollInProgress },
        onScrollToIndex = { targetIndex -> gridState.scrollToItem(targetIndex + leadingItemCount) },
        clusterLayout = clusterLayout,
        totalScrollableItemCount = totalScrollableItemCount,
        showTopFloatingStamp = showTopFloatingStamp,
        bottomRailInset = bottomRailInset,
        onActiveClusterChanged = onActiveClusterChanged,
        modifier = modifier
    )
}

@Composable
fun TimelineMonthStampOverlay(
    listState: LazyListState,
    clusterLayout: TimelineClusterLayout,
    modifier: Modifier = Modifier,
    leadingItemCount: Int = 0,
    totalScrollableItemCount: Int = clusterLayout.gridItems.size,
    showTopFloatingStamp: Boolean = true,
    bottomRailInset: Dp = 108.dp,
    onActiveClusterChanged: ((MonthlyClusterSummary?) -> Unit)? = null
) {
    TimelineMonthStampOverlayCore(
        firstVisibleIndexProvider = { (listState.firstVisibleItemIndex - leadingItemCount).coerceAtLeast(0) },
        canScrollBackwardProvider = { listState.canScrollBackward },
        canScrollForwardProvider = { listState.canScrollForward },
        visibleItemCountProvider = { listState.layoutInfo.visibleItemsInfo.size },
        isScrollingProvider = { listState.isScrollInProgress },
        onScrollToIndex = { targetIndex -> listState.scrollToItem(targetIndex + leadingItemCount) },
        clusterLayout = clusterLayout,
        totalScrollableItemCount = totalScrollableItemCount,
        showTopFloatingStamp = showTopFloatingStamp,
        bottomRailInset = bottomRailInset,
        onActiveClusterChanged = onActiveClusterChanged,
        modifier = modifier
    )
}

@Composable
private fun TimelineMonthStampOverlayCore(
    firstVisibleIndexProvider: () -> Int,
    canScrollBackwardProvider: () -> Boolean,
    canScrollForwardProvider: () -> Boolean,
    visibleItemCountProvider: () -> Int,
    isScrollingProvider: () -> Boolean,
    onScrollToIndex: suspend (Int) -> Unit,
    clusterLayout: TimelineClusterLayout,
    totalScrollableItemCount: Int,
    showTopFloatingStamp: Boolean,
    bottomRailInset: Dp,
    onActiveClusterChanged: ((MonthlyClusterSummary?) -> Unit)?,
    modifier: Modifier = Modifier
) {
    if (clusterLayout.clusters.isEmpty()) {
        LaunchedEffect(onActiveClusterChanged) {
            onActiveClusterChanged?.invoke(null)
        }
        return
    }

    val gold = DecoGold
    val verm = DecoVerm
    val cream = DecoPaperCream
    val mat = DecoMat
    val ink = DecoInkOnGround
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val reducedMotion = com.example.ui.theme.LocalMotion.current.reduced
    val maxScrollIndex = (totalScrollableItemCount - 1).coerceAtLeast(1)

    val activeCluster by remember(clusterLayout) {
        derivedStateOf {
            clusterLayout.clusterForVisibleIndex(firstVisibleIndexProvider())
        }
    }
    val isScrolling by remember {
        derivedStateOf { isScrollingProvider() }
    }
    val scrollProgressFractionState = remember(clusterLayout, totalScrollableItemCount) {
        derivedStateOf {
            when {
                !canScrollBackwardProvider() -> 0f
                !canScrollForwardProvider() -> 1f
                else -> {
                    val visibleCount = visibleItemCountProvider().coerceAtLeast(1)
                    val maxFirstVisible = (totalScrollableItemCount - visibleCount).coerceAtLeast(1)
                    (firstVisibleIndexProvider().toFloat() / maxFirstVisible.toFloat()).coerceIn(0f, 1f)
                }
            }
        }
    }

    LaunchedEffect(activeCluster, onActiveClusterChanged) {
        onActiveClusterChanged?.invoke(activeCluster)
    }

    var lingerVisible by remember { mutableStateOf(false) }

    // Fast-scrub state: the rail flag doubles as a draggable scrollbar thumb.
    // Stored as State objects so drag/scroll fraction updates move the thumb in
    // Layout phase (offset {}) without recomposing the overlay on every row or drag pixel.
    val isDraggingFlagState = remember { mutableStateOf(false) }
    val isDraggingFlag = isDraggingFlagState.value
    val dragFractionState = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var lastHapticClusterKey by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // Keep the elevated active scroll stamp visible briefly after a fling or a
    // flag scrub settles — re-armed on drag end so the overlay lingers ~1.8s.
    LaunchedEffect(isScrolling, isDraggingFlag) {
        if (isScrolling || isDraggingFlag) {
            lingerVisible = true
        } else {
            delay(1800L)
            lingerVisible = false
        }
    }

    val currentCluster = activeCluster ?: return
    LaunchedEffect(isDraggingFlag, currentCluster.yearMonthKey) {
        if (isDraggingFlag) {
            if (lastHapticClusterKey != null && lastHapticClusterKey != currentCluster.yearMonthKey) {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            }
            lastHapticClusterKey = currentCluster.yearMonthKey
        } else {
            lastHapticClusterKey = null
        }
    }

    // Stamp visibility follows the scroll-rail flag: while scrolling/dragging +
    // a short post-fling linger — never parked at top.
    val showFloatingStamp = showTopFloatingStamp && (isScrolling || lingerVisible || isDraggingFlag)
    val stampAccessibilityDesc = "${currentCluster.stampLabel}，${currentCluster.compactSummaryText}"

    // Compute year boundary markers along the right-edge scrub rail so multi-year libraries
    // get subtle gilded anchors matching the Bookshelf vertical year rail.
    val yearTickFractions = remember(clusterLayout.clusters, maxScrollIndex) {
        val seenYears = HashSet<Int>()
        buildList {
            for (cluster in clusterLayout.clusters) {
                if (seenYears.add(cluster.year)) {
                    add(cluster.year to (cluster.firstGridIndex.toFloat() / maxScrollIndex.toFloat()).coerceIn(0f, 1f))
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (showTopFloatingStamp) {
            // Top-Center Floating Deco Monthly Summary Stamp + Tap-to-Jump Month Ribbon
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp, start = 16.dp, end = 16.dp)
            ) {
                AnimatedVisibility(
                    visible = showFloatingStamp,
                    enter = fadeIn(tween(MotionTokens.FADE_IN_MS)) +
                        slideInVertically(
                            initialOffsetY = { -it / 2 },
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) +
                        scaleIn(initialScale = 0.92f, animationSpec = tween(MotionTokens.FADE_IN_MS)),
                    exit = fadeOut(tween(MotionTokens.PAGE_OUT_MS)) +
                        slideOutVertically(targetOffsetY = { -it / 3 }, animationSpec = tween(MotionTokens.FADE_IN_MS)) +
                        scaleOut(targetScale = 0.95f, animationSpec = tween(MotionTokens.FADE_IN_MS))
                ) {
                    val stampScaleState = animateFloatAsState(
                        targetValue = if (isScrolling && !reducedMotion) 1.03f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "timeline_stamp_scale"
                    )

                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                val s = stampScaleState.value
                                scaleX = s
                                scaleY = s
                            }
                            .widthIn(max = 356.dp)
                            .heightIn(min = 48.dp)
                            .drawBehind {
                                drawRoundRect(
                                    color = DecoScrimInk.copy(alpha = 0.26f),
                                    topLeft = Offset(1.dp.toPx(), 3.dp.toPx()),
                                    size = Size(size.width - 2.dp.toPx(), size.height),
                                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                                )
                            }
                            .clip(StampOverlayShape)
                            .background(mat)
                            .drawBehind {
                                val inset = 3.dp.toPx()
                                drawRoundRect(
                                    color = gold.copy(alpha = 0.40f),
                                    topLeft = Offset(inset, inset),
                                    size = Size(size.width - inset * 2f, size.height - inset * 2f),
                                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                                    style = Stroke(width = 1.dp.toPx())
                                )
                            }
                            .border(width = 1.5.dp, color = gold, shape = StampOverlayShape)
                            .semantics { contentDescription = stampAccessibilityDesc }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .testTag("timeline_month_stamp_overlay")
                    ) {
                        AnimatedContent(
                            targetState = currentCluster,
                            transitionSpec = {
                                val movingOlder = (targetState.year * 12 + targetState.month) <
                                    (initialState.year * 12 + initialState.month)
                                if (movingOlder) {
                                    (slideInVertically(tween(MotionTokens.FADE_IN_MS)) { it / 2 } + fadeIn(tween(MotionTokens.FADE_OUT_MS))) togetherWith
                                        (slideOutVertically(tween(MotionTokens.FADE_OUT_MS)) { -it / 2 } + fadeOut(tween(MotionTokens.FADE_OUT_MS)))
                                } else {
                                    (slideInVertically(tween(MotionTokens.FADE_IN_MS)) { -it / 2 } + fadeIn(tween(MotionTokens.FADE_OUT_MS))) togetherWith
                                        (slideOutVertically(tween(MotionTokens.FADE_OUT_MS)) { it / 2 } + fadeOut(tween(MotionTokens.FADE_OUT_MS)))
                                }
                            },
                            contentKey = { it.yearMonthKey },
                            label = "timeline_month_stamp_roll"
                        ) { cluster ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(verm)
                                        .border(1.dp, VermTagCreamRim, RoundedCornerShape(3.dp))
                                ) {
                                    DecoIcon(
                                        kind = DecoIconKind.CALENDAR,
                                        color = cream,
                                        iconSize = 15.dp
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = cluster.stampLabel,
                                            fontFamily = DecoDisplayFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 17.sp,
                                            letterSpacing = 0.5.sp,
                                            color = ink,
                                            modifier = Modifier.testTag("timeline_month_stamp_label")
                                        )
                                        Text(
                                            text = "${stampGanZhi(cluster.year)}年",
                                            fontSize = 12.sp,
                                            fontFamily = DecoDisplayFontFamily,
                                            letterSpacing = 1.2.sp,
                                            color = gold
                                        )
                                        if (cluster.isCleaned) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                modifier = Modifier
                                                    .clip(JumpChipShape)
                                                    .background(gold.copy(alpha = 0.16f))
                                                    .border(1.dp, gold.copy(alpha = 0.45f), JumpChipShape)
                                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                                            ) {
                                                DecoIcon(
                                                    kind = DecoIconKind.CHECK_CIRCLE,
                                                    color = gold,
                                                    iconSize = 12.dp
                                                )
                                                Text(
                                                    text = stringResource(R.string.timeline_month_cleaned_tag),
                                                    fontSize = 12.sp,
                                                    fontFamily = DecoDisplayFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.8.sp,
                                                    color = gold
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (cluster.photoCount > 0) {
                                            StampMetricTag(
                                                iconKind = DecoIconKind.PHOTO_LIBRARY,
                                                text = "${cluster.photoCount}"
                                            )
                                        }
                                        if (cluster.videoCount > 0) {
                                            StampMetricTag(
                                                iconKind = DecoIconKind.VIDEOCAM,
                                                text = "${cluster.videoCount}"
                                            )
                                        }
                                        if (cluster.burstGroupCount > 0) {
                                            StampMetricTag(
                                                iconKind = DecoIconKind.BURST,
                                                text = "${cluster.burstGroupCount}组"
                                            )
                                        }
                                        Text(
                                            text = formatStorageSize(cluster.totalBytes),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 1.sp,
                                            color = ink.copy(alpha = 0.66f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Persistent Right-Edge Fast-Scrub Rail — always mounted when >= 2 month clusters exist so
        // users & TalkBack can grab/scrub directly across Contact Sheet, Waterfall, and Treasure views.
        if (clusterLayout.clusters.size >= 2) {
            val railActive = isScrolling || lingerVisible || isDraggingFlag
            val railAlphaState = animateFloatAsState(
                targetValue = if (railActive) 1f else 0.48f,
                animationSpec = tween(if (reducedMotion) 1 else MotionTokens.PAGE_OUT_MS),
                label = "timeline_rail_idle_alpha"
            )
            val flagScaleState = animateFloatAsState(
                targetValue = if (isDraggingFlag && !reducedMotion) 1.06f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "timeline_flag_drag_scale"
            )

            BoxWithConstraints(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(
                        top = if (showTopFloatingStamp) 74.dp else 18.dp,
                        bottom = bottomRailInset,
                        end = 4.dp
                    )
                    .graphicsLayer { alpha = railAlphaState.value },
                contentAlignment = Alignment.TopEnd
            ) {
                val trackHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val thumbReservePx = with(LocalDensity.current) { 52.dp.toPx() }
                val travelPx = (trackHeightPx - thumbReservePx).coerceAtLeast(1f)
                val displayFractionProvider = remember(scrollProgressFractionState) {
                    {
                        if (isDraggingFlagState.value) {
                            dragFractionState.floatValue
                        } else {
                            scrollProgressFractionState.value
                        }
                    }
                }

                // 轨道：压照片暗部的细线 + 年份刻度微点
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 3.dp)
                        .width(3.dp)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(DecoScrimInk.copy(alpha = if (isDraggingFlag) 0.46f else 0.28f))
                )
                if (railActive && yearTickFractions.size >= 2) {
                    yearTickFractions.forEach { (_, frac) ->
                        val tickY = (frac * travelPx + thumbReservePx * 0.5f).roundToInt()
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset { IntOffset(x = 0, y = tickY) }
                                .padding(end = 2.dp)
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(gold.copy(alpha = if (isDraggingFlag) 0.92f else 0.55f))
                        )
                    }
                }

                // Always-discoverable 48dp-high touch & TalkBack target
                Box(
                    contentAlignment = Alignment.CenterEnd,
                    modifier = Modifier
                        .offset { IntOffset(x = 0, y = (displayFractionProvider() * travelPx).roundToInt()) }
                        .heightIn(min = 48.dp)
                        .widthIn(min = 48.dp)
                        .semantics {
                            contentDescription = "时间轴快速滚动条，当前${currentCluster.stampLabel}"
                            progressBarRangeInfo = ProgressBarRangeInfo(displayFractionProvider(), 0f..1f)
                            setProgress { target ->
                                val clamped = target.coerceIn(0f, 1f)
                                dragFractionState.floatValue = clamped
                                val targetIndex = (clamped * maxScrollIndex)
                                    .roundToInt()
                                    .coerceIn(0, maxScrollIndex)
                                scope.launch { onScrollToIndex(targetIndex) }
                                true
                            }
                        }
                        .pointerInput(travelPx, clusterLayout, maxScrollIndex) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    isDraggingFlagState.value = true
                                    dragFractionState.floatValue = scrollProgressFractionState.value
                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                },
                                onDragEnd = { isDraggingFlagState.value = false },
                                onDragCancel = { isDraggingFlagState.value = false }
                            ) { change, dragAmount ->
                                change.consume()
                                val nextFrac = (dragFractionState.floatValue + dragAmount / travelPx).coerceIn(0f, 1f)
                                dragFractionState.floatValue = nextFrac
                                val targetIndex = (nextFrac * maxScrollIndex)
                                    .roundToInt()
                                    .coerceIn(0, maxScrollIndex)
                                scope.launch { onScrollToIndex(targetIndex) }
                            }
                        }
                        .testTag("timeline_scroll_rail_flag")
                ) {
                    if (railActive) {
                        // 滚动/拖拽月签：朱红小旗（拖拽时放大为高对比浮标并显示当月张数）
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .graphicsLayer {
                                    val s = flagScaleState.value
                                    scaleX = s
                                    scaleY = s
                                }
                                .heightIn(min = if (isDraggingFlag) 36.dp else 30.dp)
                                .clip(ScrollFlagShape)
                                .background(verm)
                                .border(
                                    width = if (isDraggingFlag) 1.2.dp else 0.9.dp,
                                    color = if (isDraggingFlag) VermTagCreamRimActive else VermTagCreamRim,
                                    shape = ScrollFlagShape
                                )
                                .padding(
                                    start = if (isDraggingFlag) 12.dp else 9.dp,
                                    end = if (isDraggingFlag) 9.dp else 7.dp,
                                    top = if (isDraggingFlag) 5.dp else 3.dp,
                                    bottom = if (isDraggingFlag) 5.dp else 3.dp
                                )
                        ) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${currentCluster.year} · ${stampChineseMonth(currentCluster.month)}",
                                    fontFamily = DecoDisplayFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (isDraggingFlag) 13.sp else 12.sp,
                                    letterSpacing = 0.4.sp,
                                    color = cream,
                                    maxLines = 1
                                )
                                if (isDraggingFlag) {
                                    Text(
                                        text = "${currentCluster.totalMediaCount} 张",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = cream.copy(alpha = 0.85f),
                                        maxLines = 1
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(if (isDraggingFlag) 6.dp else 5.dp)
                                    .clip(CircleShape)
                                    .background(if (currentCluster.isCleaned) cream else gold)
                            )
                        }
                    } else {
                        // Subtle resting thumb so users & TalkBack always have a visible anchor
                        Box(
                            modifier = Modifier
                                .padding(end = 1.dp)
                                .width(10.dp)
                                .height(34.dp)
                                .clip(ScrollFlagShape)
                                .background(DecoInkOnGround.copy(alpha = 0.6f))
                                .border(1.dp, VermTagCreamRim, ScrollFlagShape)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StampMetricTag(
    iconKind: DecoIconKind,
    text: String,
    tintOverride: Color? = null
) {
    val gold = DecoGold
    val ink = DecoInkOnGround
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        DecoIcon(
            kind = iconKind,
            color = tintOverride ?: gold,
            iconSize = 13.dp
        )
        Text(
            text = text,
            fontSize = 12.sp,
            fontFamily = DecoDisplayFontFamily,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            color = ink.copy(alpha = 0.66f)
        )
    }
}

@Composable
internal fun GalleryMonthSelectionHeader(
    monthLabel: String,
    monthKey: String,
    isMonthAllSelected: Boolean,
    onToggleSelectMonth: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deco = LocalFlipYearPalette.current
    Row(
        modifier = modifier.fillMaxWidth()
            .padding(top = 6.dp, bottom = 4.dp)
            .testTag("timeline_cluster_header_${monthKey}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = monthLabel,
            modifier = Modifier.weight(1f),
            fontFamily = DecoDisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = deco.decoInkOnGround
        )
        Surface(
            onClick = onToggleSelectMonth,
            shape = RoundedCornerShape(3.dp),
            color = if (isMonthAllSelected) deco.decoGold else Color.Transparent,
            border = BorderStroke(1.dp, deco.decoGold.copy(alpha = 0.55f)),
            modifier = Modifier.heightIn(min = 48.dp)
                .testTag("timeline_select_month_${monthKey}")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                Text(
                    text = stringResource(if (isMonthAllSelected) R.string.month_selected_all else R.string.month_select_all),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isMonthAllSelected) deco.decoMat else deco.decoInkOnGround,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
