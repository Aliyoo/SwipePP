package com.example.ui.screens.issue

import com.example.R
import com.example.ui.theme.TimelineSortOrder
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.example.data.CollageBackdropStyle
import com.example.data.CollageSlotTransform
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.YearbookSummary
import com.example.ui.components.DecoSunburst
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.YearbookCollageCanvas
import com.example.ui.components.YearbookCollageTemplates
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGoldOnPhoto
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.LocalMotion
import com.example.ui.theme.isReducedMotionEnabled
import kotlinx.coroutines.delay
import kotlin.math.absoluteValue

/** 一期年刊封面需要的全部字段（由年份照片推出，渲染时不再遍历照片）。 */
@Immutable
data class IssueCoverModel(
    val year: Int,
    val cover: PhotoItemEntity?,
    val total: Int,
    val lines: List<Pair<String, String>>,
    val code: String,
    val slides: List<PhotoItemEntity> = listOfNotNull(cover),
    val coverIntervalSeconds: Int = 5,
    val effectiveIsCollage: Boolean = false,
    val collageTemplateId: String = "",
    val collageSpacingDp: Float = 4f,
    val collageBackdrop: CollageBackdropStyle = CollageBackdropStyle.EDITION,
    val collageSlotTransforms: List<CollageSlotTransform> = emptyList()
)

fun buildIssueCover(
    summary: YearbookSummary,
    yearPhotos: List<PhotoItemEntity>,
    order: TimelineSortOrder = TimelineSortOrder.NEWEST_FIRST
): IssueCoverModel {
    val live = yearPhotos.filter { it.isLive() }
    val months = live.map { it.month }.distinct().sortedDescending()
    val shown = if (order == TimelineSortOrder.NEWEST_FIRST) months.take(3) else months.sorted().take(3)
    val lines = shown.map { m ->
        val inMonth = live.filter { it.month == m }
        val place = inMonth.placesLine(limit = 1).ifBlank { monthCn(m) }
        place to "${monthCn(m)} · ${inMonth.size} 张"
    }
    val total = if (live.isNotEmpty()) live.size else summary.totalPhotos
    val code = "${summary.year} · ${pad2(total)}"
    val cover = summary.coverPhoto ?: live.firstOrNull()
    val slides = summary.coverSlides.ifEmpty { listOfNotNull(cover) }
    return IssueCoverModel(
        year = summary.year,
        cover = cover,
        total = total,
        lines = lines,
        code = code,
        slides = slides,
        coverIntervalSeconds = summary.coverIntervalSeconds,
        effectiveIsCollage = summary.effectiveIsCollage && slides.size >= 2,
        collageTemplateId = summary.collageTemplateId,
        collageSpacingDp = summary.collageSpacingDp,
        collageBackdrop = summary.collageBackdrop,
        collageSlotTransforms = summary.collageSlotTransforms
    )
}

/**
 * 紧凑画报刊头：左侧「翻年画报」大字移上与右侧两行（动作方章行 + 总信息行）齐平，
 * 释放上方空白并去掉静态操作提示，下方以双金线收束。
 */
@Composable
fun IssueShelfHeader(
    issueCount: Int,
    meta: String,
    onMetaClick: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            FittedArtText(
                text = "翻年画报",
                baseStyle = EditorialText.disp(42.sp, spacing = 4.sp),
                maxFontSize = 42.sp,
                minFontSize = 26.sp,
                lineHeightRatio = 1.14f,
                color = DecoInkOnGround,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp)
                    .testTag("bookshelf_brand_title")
            )
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(2.dp))
                        .clickable(role = Role.Button, onClick = onMetaClick)
                        .testTag("bookshelf_storage_summary")
                        .padding(start = 6.dp, top = 2.dp, bottom = 3.dp)
                ) {
                    MonoLine("VOL.${pad2(issueCount)} · $meta", DecoGold, size = 10.5.sp)
                }
            }
        }
        DoubleRule(Modifier.padding(top = 6.dp))
    }
}

/**
 * 画报竖向长卷：大封面流式竖向滚动（底部隐约露出下一期年刊顶檐），
 * 配右侧极简竖向年份索引尺，支持点按与沿标尺连续拖动快跳。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VerticalIssueShelf(
    covers: List<IssueCoverModel>,
    listState: LazyListState,
    onFocusedIndexChanged: (Int) -> Unit,
    onOpen: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
    onSelectIndex: (Int) -> Unit,
    onScrubIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusedIndex by remember(listState, covers.size) {
        derivedStateOf {
            if (covers.isEmpty()) 0
            else {
                val info = listState.layoutInfo
                val focusY = info.viewportStartOffset + ((info.viewportEndOffset - info.viewportStartOffset) * 0.42f)
                info.visibleItemsInfo
                    .filter { it.index in covers.indices }
                    .minByOrNull { ((it.offset + it.size / 2f) - focusY).absoluteValue }
                    ?.index
                    ?: listState.firstVisibleItemIndex.coerceIn(0, covers.lastIndex)
            }
        }
    }
    LaunchedEffect(focusedIndex) {
        onFocusedIndexChanged(focusedIndex)
    }

    val firstYear = covers.firstOrNull()?.year
    var previousFirstYear by remember { mutableStateOf(firstYear) }
    LaunchedEffect(firstYear, covers.size) {
        val prev = previousFirstYear
        previousFirstYear = firstYear
        if (prev != null && firstYear != null && firstYear != prev && !listState.isScrollInProgress) {
            val prevNewIndex = covers.indexOfFirst { it.year == prev }
            if (prevNewIndex > 0 && listState.firstVisibleItemIndex <= prevNewIndex) {
                listState.scrollToItem(0)
            }
        }
    }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubbedIndex by remember { mutableIntStateOf(0) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val motion = LocalMotion.current
        val density = LocalDensity.current
        val showIndexRail = covers.size >= 2
        val railWidth = if (showIndexRail) 48.dp else 0.dp
        val startPad = 20.dp
        val endPad = if (showIndexRail) 46.dp else 20.dp
        val availableWidth = (maxWidth - startPad - endPad).coerceAtLeast(210.dp)
        // 封面高度取视口可用高度约 76%，确保当期完整精装呈现的同时，底部自然露出一截下期顶檐
        val coverHeight = min(476.dp, (maxHeight * 0.76f)).coerceAtLeast(280.dp)
        val coverWidth = min(availableWidth, coverHeight * 0.74f)
        val viewportHeightDp = maxHeight

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = startPad,
                end = endPad,
                top = 6.dp,
                bottom = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .testTag("bookshelf_3d_pager")
        ) {
            itemsIndexed(
                items = covers,
                key = { _, item -> item.year }
            ) { index, model ->
                IssueCover(
                    model = model,
                    isFocused = index == focusedIndex && !listState.isScrollInProgress,
                    modifier = Modifier
                        .size(width = coverWidth, height = coverHeight)
                        .graphicsLayer {
                            if (!motion.reduced) {
                                val info = listState.layoutInfo
                                val itemInfo = info.visibleItemsInfo.firstOrNull { it.index == index }
                                if (itemInfo != null) {
                                    val vpHeight = (info.viewportEndOffset - info.viewportStartOffset).coerceAtLeast(1)
                                    val focusY = info.viewportStartOffset + vpHeight * 0.42f
                                    val itemCenterY = itemInfo.offset + itemInfo.size / 2f
                                    val absDist = ((itemCenterY - focusY) / (vpHeight * 0.78f)).absoluteValue.coerceIn(0f, 1f)
                                    val depthScale = 1f - absDist * 0.055f
                                    scaleX = depthScale
                                    scaleY = depthScale
                                    alpha = 1f - absDist * 0.16f
                                }
                            }
                        }
                        .testTag("yearbook_card_${model.year}"),
                    onClick = { onOpen(model.year) },
                    onLongClick = { onLongPress(model.year) }
                )
            }
            item(key = "shelf_folio_end") {
                FolioNote(
                    text = stringResource(R.string.issue_shelf_folio_end, covers.size),
                    modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
                )
            }
        }

        if (showIndexRail) {
            val activeRailIdx = if (isScrubbing) scrubbedIndex.coerceIn(0, covers.lastIndex) else focusedIndex.coerceIn(0, covers.lastIndex)
            VerticalYearIndexRail(
                covers = covers,
                activeIndex = activeRailIdx,
                maxRailHeight = (viewportHeightDp - 44.dp).coerceAtLeast(140.dp),
                onTapIndex = { idx ->
                    isScrubbing = false
                    onSelectIndex(idx)
                },
                onScrubStart = { idx, frac ->
                    isScrubbing = true
                    scrubbedIndex = idx
                    scrubFraction = frac
                    onScrubIndex(idx)
                },
                onScrubMove = { idx, frac ->
                    scrubFraction = frac
                    if (idx != scrubbedIndex) {
                        scrubbedIndex = idx
                        onScrubIndex(idx)
                    }
                },
                onScrubEnd = { isScrubbing = false },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
            )

            val scrubbedCover = covers.getOrNull(scrubbedIndex.coerceIn(0, covers.lastIndex))
            val calloutOffsetY = with(density) {
                val railSpan = ((viewportHeightDp - 96.dp).coerceAtLeast(80.dp)).toPx()
                ((scrubFraction - 0.5f) * railSpan).roundToInt()
            }
            AnimatedVisibility(
                visible = isScrubbing && scrubbedCover != null,
                enter = if (motion.reduced) {
                    fadeIn(motion.fadeInSpec())
                } else {
                    fadeIn(motion.tapSpec()) + scaleIn(initialScale = 0.92f, animationSpec = motion.tapSpec())
                },
                exit = if (motion.reduced) {
                    fadeOut(motion.fadeOutSpec())
                } else {
                    fadeOut(motion.fadeOutSpec()) + scaleOut(targetScale = 0.94f, animationSpec = motion.fadeOutSpec())
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = railWidth + 8.dp)
                    .offset { IntOffset(0, calloutOffsetY) }
            ) {
                scrubbedCover?.let { target ->
                    FloatingYearScrubCallout(model = target)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IssueCover(
    model: IssueCoverModel,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFocused: Boolean = true
) {
    val gz = ganzhiOf(model.year)
    val label = "${model.year} 年刊，${model.total} 张照片"
    val fontScale = LocalConfiguration.current.fontScale
    val context = LocalContext.current
    val motion = LocalMotion.current
    val reducedMotion = motion.reduced || remember(context) { isReducedMotionEnabled(context) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 0.98f else 1f,
        animationSpec = motion.tapSpec(),
        label = "issue_cover_press_${model.year}"
    )
    // 年份是封面美术字而不是正文：系统大字体下仍允许适度放大，但封面上限约 1.15x，
    // 避免装饰字挤压地点、计数和条形码这些真实信息。
    val displayFontScale = fontScale.coerceAtMost(1.15f) / fontScale
    val showCollage = model.effectiveIsCollage && model.slides.size >= 2
    val slideKeys = remember(model.slides) { model.slides.map { it.id } }
    var activeSlideIndex by remember(model.year, slideKeys) { mutableIntStateOf(0) }
    val isCarouselActive = !showCollage && isFocused && !reducedMotion && model.slides.size >= 2
    LaunchedEffect(model.year, slideKeys, model.coverIntervalSeconds, isCarouselActive) {
        if (!isCarouselActive) return@LaunchedEffect
        val intervalMs = model.coverIntervalSeconds.coerceIn(3, 12) * 1000L
        while (true) {
            delay(intervalMs)
            activeSlideIndex = (activeSlideIndex + 1) % model.slides.size
        }
    }
    val collageTemplate = remember(model.collageTemplateId, model.year, model.slides.size) {
        YearbookCollageTemplates.resolveTemplate(
            templateId = model.collageTemplateId.ifBlank { null },
            year = model.year,
            availablePhotoCount = model.slides.size
        )
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .shadow(if (pressed) 12.dp else 18.dp, RoundedCornerShape(3.dp), clip = false)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFF143029))
            .border(1.5.dp, DecoGoldOnPhoto, RoundedCornerShape(3.dp))
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .semantics(mergeDescendants = true) {
                contentDescription = label
            }
            .padding(3.dp)
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .border(1.dp, DecoGoldOnPhoto.copy(alpha = 0.55f))
                .background(Color(0xFF0B1714))
        ) {
            val innerWidth = maxWidth
            val innerHeight = maxHeight
            if (showCollage) {
                val sharedCoverId = model.cover?.id ?: model.slides.firstOrNull()?.id
                YearbookCollageCanvas(
                    photos = model.slides,
                    template = collageTemplate,
                    spacingDp = model.collageSpacingDp,
                    backdrop = model.collageBackdrop,
                    editionColor = DecoMat,
                    slotTransforms = model.collageSlotTransforms,
                    interactive = false,
                    downsampleTier = ImageDownsampleTier.HERO_CARD,
                    targetSizePx = 560,
                    modifier = (if (sharedCoverId != null) {
                        Modifier.editorialShared(issueCoverKey(model.year, sharedCoverId))
                    } else {
                        Modifier
                    })
                        .fillMaxSize()
                        .testTag("yearbook_collage_cover_${model.year}")
                )
            } else {
                val displayedPhoto = model.slides.getOrNull(
                    if (model.slides.isEmpty()) 0 else activeSlideIndex.coerceIn(0, model.slides.lastIndex)
                ) ?: model.cover
                Crossfade(
                    targetState = displayedPhoto,
                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 420),
                    label = "issue_cover_carousel_${model.year}"
                ) { photo ->
                    photo?.let {
                        PhotoArtwork(
                            photo = it,
                            contentDescription = null,
                            modifier = (if (it.id == model.cover?.id) {
                                Modifier.editorialShared(issueCoverKey(model.year, it.id))
                            } else {
                                Modifier
                            }).fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            showVideoBadge = false,
                            showFormatBadge = false,
                            downsampleTier = ImageDownsampleTier.HERO_CARD,
                            containerColor = Color(0xFF0B1714)
                        )
                    }
                }
            }
            // 多段暗角压底：中段照片保持通透呼吸，上下刊头与年份铭文稳定可读。
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(min(150.dp, innerHeight * 0.36f))
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0xBF091210),
                            0.38f to Color(0x4D091210),
                            1f to Color.Transparent
                        )
                    )
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(min(248.dp, innerHeight * 0.56f))
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.36f to Color(0x52091210),
                            0.74f to Color(0xCF091210),
                            1f to Color(0xF208110E)
                        )
                    )
            )
            DecoSunburst(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = (-145).dp, y = 148.dp)
                    .size(320.dp),
                color = Color(0xFFE2C47A),
                opacity = if (showCollage) 0.07f else 0.14f
            )
            // 精装画报四角回纹金线，勾勒书衣边界而不侵入画面中心。
            DecoCornerBrackets(
                color = DecoGoldOnPhoto.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxSize()
            )
            // 顶部刊号与轮播刻痕
            Column(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(start = 14.dp, top = 13.dp, end = 52.dp)
            ) {
                Text(
                    "NO.${model.year} · ${gz}年刊",
                    style = EditorialText.data(10.sp, DecoPaperCream.copy(alpha = 0.94f)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        Modifier
                            .width(22.dp)
                            .height(1.dp)
                            .background(DecoGoldOnPhoto.copy(alpha = 0.85f))
                    )
                    if (!showCollage && model.slides.size >= 2) {
                        val shownSlides = model.slides.size.coerceAtMost(5)
                        val activeDot = activeSlideIndex % shownSlides
                        repeat(shownSlides) { idx ->
                            Box(
                                Modifier
                                    .width(if (idx == activeDot) 10.dp else 4.dp)
                                    .height(1.5.dp)
                                    .background(
                                        if (idx == activeDot) DecoGoldOnPhoto
                                        else DecoPaperCream.copy(alpha = 0.36f)
                                    )
                            )
                        }
                    }
                }
            }
            VerticalSeal(
                "年鉴",
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp)
            )
            // 拼图封面本身已经承担多地点/多月份叙事；单图封面保留带左侧金线的画报目录摘要。
            if (!showCollage && model.lines.isNotEmpty() && innerHeight >= 280.dp) {
                val maxLinesToShow = when {
                    innerHeight < 340.dp || fontScale >= 1.2f -> 2
                    else -> 3
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                    modifier = Modifier.padding(start = 14.dp, top = 46.dp, end = 52.dp)
                ) {
                    model.lines.take(maxLinesToShow).forEach { (place, whenText) ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier
                                    .width(1.5.dp)
                                    .height(26.dp)
                                    .background(DecoGoldOnPhoto.copy(alpha = 0.72f))
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    place,
                                    style = EditorialText.disp(18.sp * displayFontScale, DecoPaperCream).copy(
                                        lineHeight = 21.sp * displayFontScale,
                                        shadow = androidx.compose.ui.graphics.Shadow(Color(0x99000000), blurRadius = 12f)
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(whenText, style = EditorialText.data(10.sp, Color(0xFFE6CA82)))
                            }
                        }
                    }
                }
            }
            // 双层编排底栏：第一层让年份大字独占完整版心宽度并按真实测量缩放（杜绝末位裁切）；
            // 金线菱形分隔符下方为版权页脚行（干支张数 + 条码签），层次稳健舒展。
            Column(
                verticalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
            ) {
                FittedArtText(
                    text = model.year.toString(),
                    baseStyle = EditorialText.serif(80.sp),
                    maxFontSize = 80.sp,
                    minFontSize = 24.sp,
                    lineHeightRatio = 0.9f,
                    color = DecoPaperCream,
                    modifier = Modifier.testTag("yearbook_cover_year_${model.year}")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        Modifier
                            .size(4.5.dp)
                            .rotate(45f)
                            .background(DecoGoldOnPhoto.copy(alpha = 0.9f))
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .height(0.8.dp)
                            .background(DecoGoldOnPhoto.copy(alpha = 0.48f))
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Text(
                            "$gz · ${model.total} 张",
                            style = EditorialText.data(13.sp, Color(0xFFE6CA82)).copy(lineHeight = 18.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val leadPlace = model.lines.firstOrNull()?.first
                        if (showCollage && !leadPlace.isNullOrBlank()) {
                            Text(
                                leadPlace,
                                style = EditorialText.disp(11.sp, DecoPaperCream.copy(alpha = 0.78f)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (fontScale < 1.3f && innerWidth >= 196.dp) {
                        BarcodeTag(model.code)
                    }
                }
            }
        }
    }
}

/** 封面四角 Art Deco 金线回纹：极细线条点睛，不抢照片主体。 */
@Composable
private fun DecoCornerBrackets(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val inset = 6.dp.toPx()
        val arm = 10.dp.toPx()
        val stroke = 1.dp.toPx()
        val w = size.width
        val h = size.height
        // Top-left
        drawLine(color, Offset(inset, inset), Offset(inset + arm, inset), stroke)
        drawLine(color, Offset(inset, inset), Offset(inset, inset + arm), stroke)
        // Top-right
        drawLine(color, Offset(w - inset - arm, inset), Offset(w - inset, inset), stroke)
        drawLine(color, Offset(w - inset, inset), Offset(w - inset, inset + arm), stroke)
        // Bottom-left
        drawLine(color, Offset(inset, h - inset), Offset(inset + arm, h - inset), stroke)
        drawLine(color, Offset(inset, h - inset - arm), Offset(inset, h - inset), stroke)
        // Bottom-right
        drawLine(color, Offset(w - inset - arm, h - inset), Offset(w - inset, h - inset), stroke)
        drawLine(color, Offset(w - inset, h - inset - arm), Offset(w - inset, h - inset), stroke)
    }
}

/** 竖排朱红小章（封面「年鉴」）。 */
@Composable
fun VerticalSeal(text: String, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .shadow(4.dp, RoundedCornerShape(2.dp))
            .width(26.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(DecoVerm)
            .border(1.5.dp, DecoPaperCream.copy(alpha = 0.78f), RoundedCornerShape(2.dp))
            .padding(vertical = 5.dp)
    ) {
        text.forEach { c ->
            Text(c.toString(), style = EditorialText.disp(13.sp, DecoPaperCream).copy(lineHeight = 15.sp))
        }
    }
}

/** 右侧极简竖向年份索引尺：支持点击跳转与垂直滑动快速定位。 */
@Composable
private fun VerticalYearIndexRail(
    covers: List<IssueCoverModel>,
    activeIndex: Int,
    maxRailHeight: androidx.compose.ui.unit.Dp,
    onTapIndex: (Int) -> Unit,
    onScrubStart: (Int, Float) -> Unit,
    onScrubMove: (Int, Float) -> Unit,
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = LocalMotion.current
    val gold = DecoGold
    val ink = DecoInkOnGround
    val railCd = stringResource(R.string.issue_shelf_year_index_cd)
    val count = covers.size
    val slotHeight = (maxRailHeight / count.coerceAtLeast(1)).coerceIn(22.dp, 48.dp)
    val labelStride = when {
        count <= 6 -> 1
        count <= 10 -> 2
        else -> ((count - 1) / 4).coerceAtLeast(2)
    }
    var railHeightPx by remember { mutableIntStateOf(1) }

    fun indexAndFraction(yPx: Float): Pair<Int, Float> {
        val frac = (yPx / railHeightPx.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        val idx = (frac * (count - 1)).roundToInt().coerceIn(0, (count - 1).coerceAtLeast(0))
        return idx to frac
    }

    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .width(48.dp)
            .onSizeChanged { railHeightPx = it.height.coerceAtLeast(1) }
            .pointerInput(count) {
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        val (idx, frac) = indexAndFraction(offset.y)
                        onScrubStart(idx, frac)
                    },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        val (idx, frac) = indexAndFraction(change.position.y)
                        onScrubMove(idx, frac)
                    },
                    onDragEnd = onScrubEnd,
                    onDragCancel = onScrubEnd
                )
            }
            .semantics { contentDescription = railCd }
            .testTag("vertical_year_index_rail")
    ) {
        covers.forEachIndexed { index, cover ->
            val isActive = index == activeIndex
            val isEdge = index == 0 || index == count - 1
            val isStride = index % labelStride == 0
            val showLabel = isActive ||
                count <= 6 ||
                ((isEdge || isStride) && (index - activeIndex).absoluteValue > 1)
            val tickWidth by animateDpAsState(
                targetValue = if (isActive) 15.dp else if (showLabel) 8.dp else 5.dp,
                animationSpec = motion.settleSpec(),
                label = "year_rail_tick_w_${cover.year}"
            )
            val tickColor by animateColorAsState(
                targetValue = if (isActive) gold else ink.copy(alpha = if (showLabel) 0.42f else 0.24f),
                animationSpec = motion.tapSpec(),
                label = "year_rail_tick_c_${cover.year}"
            )
            val labelColor by animateColorAsState(
                targetValue = if (isActive) gold else ink.copy(alpha = 0.50f),
                animationSpec = motion.tapSpec(),
                label = "year_rail_label_c_${cover.year}"
            )
            val itemCd = stringResource(R.string.issue_shelf_year_item_cd, cover.year)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.End),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(slotHeight)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = { onTapIndex(index) }
                    )
                    .semantics(mergeDescendants = true) { contentDescription = itemCd }
                    .testTag("year_wheel_${cover.year}")
                    .padding(end = 8.dp)
            ) {
                if (showLabel) {
                    Text(
                        text = (cover.year % 100).toString().padStart(2, '0'),
                        style = EditorialText.data(
                            size = if (isActive) 10.sp else 8.5.sp,
                            color = labelColor
                        ).copy(fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium),
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .width(tickWidth)
                        .height(if (isActive) 2.dp else 1.2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(tickColor)
                )
            }
        }
    }
}

/** 拖动年份索引尺时在左侧浮现的宣纸金框指示签。 */
@Composable
private fun FloatingYearScrubCallout(
    model: IssueCoverModel,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(3.dp),
        color = DecoMat.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, DecoGold),
        shadowElevation = 10.dp,
        modifier = modifier.testTag("year_scrub_callout")
    ) {
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(1.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Text(
                text = "${model.year} · ${ganzhiOf(model.year)}",
                style = EditorialText.disp(16.sp, DecoInkOnGround).copy(fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            MonoLine("${model.total} 张", DecoGold, size = 10.sp)
        }
    }
}

/** 地点数：全部照片里不同的地名。 */
fun distinctPlaceCount(photos: List<PhotoItemEntity>): Int =
    photos.asSequence().mapNotNull { it.locationName?.takeIf(String::isNotBlank) }.distinct().count()
