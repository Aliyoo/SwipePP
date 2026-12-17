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
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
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
import com.example.data.FlipYearImageLoaders
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.LocalMediaAccessEpoch
import com.example.ui.YearbookSummary
import com.example.ui.components.DecoSunburst
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.YearbookCollageCanvas
import com.example.ui.components.YearbookCollageTemplates
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGoldOnPhoto
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.LocalIsDarkTheme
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
    val issueNumber: Int = 1,
    val monthCount: Int = 0,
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
    order: TimelineSortOrder = TimelineSortOrder.NEWEST_FIRST,
    issueNumber: Int = 1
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
    val monthCount = months.size.takeIf { it > 0 } ?: summary.totalMonthsCount
    val code = "${summary.year} · ${pad2(total)}"
    val cover = summary.coverPhoto ?: live.firstOrNull()
    val slides = summary.coverSlides.ifEmpty { listOfNotNull(cover) }
    return IssueCoverModel(
        year = summary.year,
        cover = cover,
        total = total,
        lines = lines,
        code = code,
        issueNumber = issueNumber,
        monthCount = monthCount,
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
 * 紧凑画报刊头：左侧「翻年画报」基线与右侧总信息行齐平，字高呼应右侧方章，
 * 深色模式下收轻文字重影，下方以轻盈双金线收束。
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
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            FittedArtText(
                text = "翻年画报",
                baseStyle = EditorialText.disp(40.sp, spacing = 4.sp),
                maxFontSize = 40.sp,
                minFontSize = 26.sp,
                lineHeightRatio = 1.06f,
                color = DecoInkOnGround,
                subtleOnDark = true,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp, bottom = 1.dp)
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
                    MonoLine("VOL.${pad2(issueCount)} · $meta", DecoGold.copy(alpha = 0.90f), size = 10.5.sp)
                }
            }
        }
        DoubleRule(Modifier.padding(top = 6.dp))
    }
}

/**
 * 画报竖向长卷：左右严格居中构图、松手轻吸附稳停当期、顶部与底部柔光羽化消除硬切，
 * 背后配微弱展陈暖光晕，右侧悬浮极简竖向年份索引尺（静止隐退、滑动点亮）。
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
        val isDark = LocalIsDarkTheme.current
        val groundTop = DecoGround
        val groundBottom = DecoGroundDeep
        val gold = DecoGold
        val showIndexRail = covers.size >= 2
        val railWidth = if (showIndexRail) 38.dp else 0.dp
        // 左右对称 42dp 呼吸留白：封面严格居中，且与右侧极简刻度条保持 ≥16dp 清晰间隔
        val horizontalPad = if (showIndexRail) 42.dp else 20.dp
        val availableWidth = (maxWidth - horizontalPad * 2).coerceAtLeast(210.dp)
        // 封面占视口约 77%，松手吸附停于顶部安全留白处，底部恰到好处露出下期顶檐
        val topPad = 12.dp
        val coverHeight = min(492.dp, (maxHeight * 0.77f)).coerceAtLeast(280.dp)
        val coverWidth = min(availableWidth, coverHeight * 0.72f)
        val bottomPad = (maxHeight - coverHeight - topPad).coerceAtLeast(36.dp)
        val viewportHeightDp = maxHeight
        val topPadPx = with(density) { topPad.toPx() }
        val coverHeightPx = with(density) { coverHeight.toPx() }.coerceAtLeast(1f)

        val focusedIndex by remember(listState, covers.size, topPadPx, coverHeightPx) {
            derivedStateOf {
                if (covers.isEmpty()) 0
                else {
                    val info = listState.layoutInfo
                    val focusY = info.viewportStartOffset + topPadPx + coverHeightPx * 0.44f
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

        val snapFling = rememberSnapFlingBehavior(
            lazyListState = listState,
            snapPosition = SnapPosition.Start
        )

        // 展陈柔光晕：在当前聚焦封面背后投下一抹极克制的暖金射灯光晕，拉开画册与纸底的景深层次
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colorStops = arrayOf(
                            0f to gold.copy(alpha = if (isDark) 0.11f else 0.06f),
                            0.52f to gold.copy(alpha = if (isDark) 0.035f else 0.015f),
                            1f to Color.Transparent
                        ),
                        center = Offset(
                            x = with(density) { (maxWidth / 2f).toPx() },
                            y = topPadPx + coverHeightPx * 0.46f
                        ),
                        radius = coverHeightPx * 0.82f
                    )
                )
        )

        LazyColumn(
            state = listState,
            flingBehavior = snapFling,
            contentPadding = PaddingValues(
                start = horizontalPad,
                end = horizontalPad,
                top = topPad,
                bottom = bottomPad
            ),
            verticalArrangement = Arrangement.spacedBy(22.dp),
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
                                    val anchorTop = info.viewportStartOffset + topPadPx
                                    val absDist = ((itemInfo.offset - anchorTop) / (coverHeightPx * 0.92f))
                                        .absoluteValue
                                        .coerceIn(0f, 1f)
                                    val depthScale = 1f - absDist * 0.06f
                                    scaleX = depthScale
                                    scaleY = depthScale
                                    alpha = 1f - absDist * 0.28f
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
                    modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)
                )
            }
        }

        // 顶部柔和渐隐遮罩：滚动时上一期封面平滑隐入刊头下方，杜绝硬切截断感
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(20.dp)
                .background(
                    Brush.verticalGradient(
                        0f to groundTop,
                        0.45f to groundTop.copy(alpha = 0.58f),
                        1f to Color.Transparent
                    )
                )
        )

        // 底部柔和渐隐遮罩：下一期探头顶檐轻盈融进底栏上方，告别生硬切边
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(64.dp)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.55f to groundBottom.copy(alpha = 0.72f),
                        1f to groundBottom
                    )
                )
        )

        if (showIndexRail) {
            val activeRailIdx = if (isScrubbing) scrubbedIndex.coerceIn(0, covers.lastIndex) else focusedIndex.coerceIn(0, covers.lastIndex)
            val railAlpha by animateFloatAsState(
                targetValue = if (isScrubbing) 1f else 0.74f,
                animationSpec = motion.tapSpec(),
                label = "year_index_rail_alpha"
            )
            VerticalYearIndexRail(
                covers = covers,
                activeIndex = activeRailIdx,
                maxRailHeight = (viewportHeightDp - 64.dp).coerceAtLeast(140.dp),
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
                    .graphicsLayer { alpha = railAlpha }
            )

            val scrubbedCover = covers.getOrNull(scrubbedIndex.coerceIn(0, covers.lastIndex))
            val calloutOffsetY = with(density) {
                val railSpan = ((viewportHeightDp - 104.dp).coerceAtLeast(80.dp)).toPx()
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
    val accessEpoch = LocalMediaAccessEpoch.current
    val coverHandoff = LocalEditorialCoverHandoff.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    var isLaunching by remember(model.year) { mutableStateOf(false) }
    LaunchedEffect(isLaunching) {
        if (isLaunching) {
            delay(360L)
            isLaunching = false
        }
    }
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !isLaunching && !reducedMotion) 0.985f else 1f,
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
    val displayedPhoto = if (showCollage) {
        val visibleSlides = model.slides.take(collageTemplate.slotCount)
        model.cover?.takeIf { c -> visibleSlides.any { it.id == c.id } } ?: visibleSlides.firstOrNull()
    } else {
        model.slides.getOrNull(
            if (model.slides.isEmpty()) 0 else activeSlideIndex.coerceIn(0, model.slides.lastIndex)
        ) ?: model.cover
    }
    val isDarkTheme = LocalIsDarkTheme.current
    val isLightCollageSurface = showCollage && when (model.collageBackdrop) {
        CollageBackdropStyle.WARM_PAPER -> true
        CollageBackdropStyle.OBSIDIAN -> false
        CollageBackdropStyle.EDITION -> !isDarkTheme
    }
    val useDarkOverlay = !isLightCollageSurface
    val collageEditionColor = if (isDarkTheme) Color(0xFF0E211D) else Color(0xFFEDE6D6)
    val surfaceBg = if (useDarkOverlay) Color(0xFF0E211D) else Color(0xFFEDE6D6)
    val outerBorderColor = if (useDarkOverlay) {
        DecoGoldOnPhoto.copy(alpha = 0.56f)
    } else {
        DecoGold.copy(alpha = 0.56f)
    }
    val innerRimColor = if (useDarkOverlay) {
        DecoPaperCream.copy(alpha = 0.13f)
    } else {
        DecoGold.copy(alpha = 0.22f)
    }
    val mastheadColor = if (useDarkOverlay) {
        DecoPaperCream.copy(alpha = 0.92f)
    } else {
        Color(0xFF1A2E28).copy(alpha = 0.86f)
    }
    val accentGold = if (useDarkOverlay) DecoGoldOnPhoto else DecoGold
    val yearInkColor = if (useDarkOverlay) DecoPaperCream else Color(0xFF172B25)
    val primaryMetaColor = if (useDarkOverlay) DecoPaperCream.copy(alpha = 0.94f) else Color(0xFF1A2E28)
    val secondaryMetaColor = if (useDarkOverlay) Color(0xFFE6CA82) else DecoGold

    val coverShape = RoundedCornerShape(4.dp)
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .shadow(
                elevation = if (pressed && !isLaunching) 12.dp else if (useDarkOverlay) 24.dp else 16.dp,
                shape = coverShape,
                ambientColor = if (useDarkOverlay) Color(0xCC020806) else Color(0x2E2C2418),
                spotColor = if (useDarkOverlay) Color(0xE6020806) else Color(0x422C2418),
                clip = false
            )
            .clip(coverShape)
            .background(surfaceBg)
            .border(1.dp, outerBorderColor, coverShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    isLaunching = true
                    coverHandoff?.record(model.year, displayedPhoto?.id)
                    FlipYearImageLoaders.prefetchPhoto(
                        context = context,
                        photo = displayedPhoto,
                        accessEpoch = accessEpoch,
                        tier = ImageDownsampleTier.HERO_CARD
                    )
                    onClick()
                },
                onLongClick = onLongClick
            )
            .semantics(mergeDescendants = true) {
                contentDescription = label
            }
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val innerWidth = maxWidth
            val innerHeight = maxHeight
            if (showCollage) {
                YearbookCollageCanvas(
                    photos = model.slides,
                    template = collageTemplate,
                    spacingDp = model.collageSpacingDp,
                    backdrop = model.collageBackdrop,
                    editionColor = collageEditionColor,
                    slotTransforms = model.collageSlotTransforms,
                    interactive = false,
                    downsampleTier = ImageDownsampleTier.HERO_CARD,
                    targetSizePx = 560,
                    sharedPhotoId = displayedPhoto?.id,
                    sharedPhotoModifier = { photo ->
                        Modifier.editorialShared(
                            key = issueCoverKey(model.year, photo.id),
                            clipShape = RoundedCornerShape(2.dp)
                        )
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("yearbook_collage_cover_${model.year}")
                )
            } else {
                Crossfade(
                    targetState = displayedPhoto,
                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 420),
                    label = "issue_cover_carousel_${model.year}"
                ) { photo ->
                    photo?.let {
                        PhotoArtwork(
                            photo = it,
                            contentDescription = null,
                            modifier = Modifier
                                .editorialShared(
                                    key = issueCoverKey(model.year, it.id),
                                    clipShape = coverShape
                                )
                                .fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            showVideoBadge = false,
                            showFormatBadge = false,
                            downsampleTier = ImageDownsampleTier.HERO_CARD,
                            containerColor = Color(0xFF0B1714)
                        )
                    }
                }
            }
            // 双主题承托渐层：深色/单图用柔润丝绒暗角，浅色宣纸拼图用温润宣纸雾面渐层
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(min(134.dp, innerHeight * 0.30f))
                    .background(
                        if (useDarkOverlay) {
                            Brush.verticalGradient(
                                0f to Color(0xAD07110F),
                                0.44f to Color(0x3607110F),
                                1f to Color.Transparent
                            )
                        } else {
                            Brush.verticalGradient(
                                0f to Color(0xCCEDE6D6),
                                0.46f to Color(0x4DEDE6D6),
                                1f to Color.Transparent
                            )
                        }
                    )
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(min(258.dp, innerHeight * 0.56f))
                    .background(
                        if (useDarkOverlay) {
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.30f to Color(0x3807110F),
                                0.64f to Color(0xBA07110F),
                                0.86f to Color(0xE8060F0D),
                                1f to Color(0xF7050C0A)
                            )
                        } else {
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.28f to Color(0x4AEDE6D6),
                                0.62f to Color(0xD4EDE6D6),
                                0.84f to Color(0xF0EDE6D6),
                                1f to Color(0xFAEDE6D6)
                            )
                        }
                    )
            )
            DecoSunburst(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = (-145).dp, y = 148.dp)
                    .size(320.dp),
                color = if (useDarkOverlay) Color(0xFFE2C47A) else DecoGold,
                opacity = if (showCollage) 0.045f else 0.10f
            )
            // 极微弱内沿纸光描边；仅单图封面保留淡雅回纹，拼图封面去繁就简不再“框套框”
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(5.dp)
                    .border(0.5.dp, innerRimColor, RoundedCornerShape(2.dp))
            )
            if (!showCollage) {
                DecoCornerBrackets(
                    color = DecoGoldOnPhoto.copy(alpha = 0.42f),
                    modifier = Modifier.fillMaxSize()
                )
            }
            // 顶部刊号与轮播刻痕：去重年份，改为期号 + 干支年刊
            Column(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(start = 15.dp, top = 14.dp, end = 52.dp)
            ) {
                Text(
                    stringResource(R.string.issue_cover_masthead, pad2(model.issueNumber), gz),
                    style = EditorialText.data(10.sp, mastheadColor),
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
                            .background(accentGold.copy(alpha = 0.82f))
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
                    modifier = Modifier.padding(start = 15.dp, top = 46.dp, end = 52.dp)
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
            // 双层编排底栏：大年份独占视觉锚点，底栏主行为记忆地标/岁记，副行为收录帧数与月度跨度
            Column(
                verticalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 15.dp, end = 15.dp, bottom = 15.dp)
            ) {
                FittedArtText(
                    text = model.year.toString(),
                    baseStyle = EditorialText.serif(76.sp),
                    maxFontSize = 76.sp,
                    minFontSize = 24.sp,
                    lineHeightRatio = 0.88f,
                    color = yearInkColor,
                    depth = 2,
                    subtleOnDark = useDarkOverlay,
                    modifier = Modifier.testTag("yearbook_cover_year_${model.year}")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        Modifier
                            .size(4.dp)
                            .rotate(45f)
                            .background(accentGold.copy(alpha = 0.80f))
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .height(0.6.dp)
                            .background(accentGold.copy(alpha = 0.36f))
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val leadPlace = model.lines.firstOrNull()?.first?.takeIf { it.isNotBlank() }
                    val editorialTitle = leadPlace ?: stringResource(R.string.issue_cover_fallback_title, gz)
                    val archiveMeta = if (model.monthCount >= 2) {
                        stringResource(R.string.issue_cover_archive_meta_months, model.total, model.monthCount)
                    } else {
                        stringResource(R.string.issue_cover_archive_meta, model.total)
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Text(
                            editorialTitle,
                            style = EditorialText.disp(13.sp, primaryMetaColor).copy(lineHeight = 17.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            archiveMeta,
                            style = EditorialText.data(10.5.sp, secondaryMetaColor).copy(lineHeight = 15.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (fontScale < 1.3f && innerWidth >= 196.dp) {
                        BarcodeTag(model.code, darkSurface = useDarkOverlay)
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
            .width(38.dp)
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
            // 静止态仅当前激活年份带微缩两位年份，其余均为极细短刻线，为封面留出充裕呼吸带
            val tickWidth by animateDpAsState(
                targetValue = if (isActive) 10.dp else if (isEdge || isStride) 5.5.dp else 3.5.dp,
                animationSpec = motion.settleSpec(),
                label = "year_rail_tick_w_${cover.year}"
            )
            val tickColor by animateColorAsState(
                targetValue = if (isActive) gold else ink.copy(alpha = if (isEdge || isStride) 0.30f else 0.18f),
                animationSpec = motion.tapSpec(),
                label = "year_rail_tick_c_${cover.year}"
            )
            val itemCd = stringResource(R.string.issue_shelf_year_item_cd, cover.year)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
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
                    .padding(end = 5.dp)
            ) {
                if (isActive) {
                    Text(
                        text = (cover.year % 100).toString().padStart(2, '0'),
                        style = EditorialText.data(
                            size = 8.5.sp,
                            color = gold
                        ).copy(fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .width(tickWidth)
                        .height(if (isActive) 1.8.dp else 1.dp)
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
            MonoLine(stringResource(R.string.issue_cover_archive_meta, model.total), DecoGold, size = 10.sp)
        }
    }
}

/** 地点数：全部照片里不同的地名。 */
fun distinctPlaceCount(photos: List<PhotoItemEntity>): Int =
    photos.asSequence().mapNotNull { it.locationName?.takeIf(String::isNotBlank) }.distinct().count()
