package com.example.ui.screens.issue

import com.example.R
import com.example.ui.theme.TimelineSortOrder
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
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

/** 年鉴刊头：翻年画报 + VOL / 张数地数 + 双金线 + 两条手势提示。 */
@Composable
fun IssueShelfHeader(
    issueCount: Int,
    meta: String,
    onMetaClick: () -> Unit,
    modifier: Modifier = Modifier,
    showBrowsingHints: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
            content = actions
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ArtText(
                text = "翻年画报",
                style = EditorialText.disp(44.sp, spacing = 5.sp).copy(lineHeight = 52.sp),
                color = DecoInkOnGround,
                modifier = Modifier.testTag("bookshelf_brand_title")
            )
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .clickable(onClick = onMetaClick)
                    .testTag("bookshelf_storage_summary")
                    .padding(start = 8.dp, top = 4.dp)
            ) {
                MonoLine("VOL.${pad2(issueCount)}", DecoGold)
                MonoLine(meta, DecoGold)
            }
        }
        DoubleRule(Modifier.padding(top = 8.dp))
        if (showBrowsingHints) {
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.issue_shelf_swipe_hint), style = EditorialText.disp(11.sp, DecoInkOnGround.copy(alpha = 0.68f)))
                Text(stringResource(R.string.issue_shelf_open_hint), style = EditorialText.disp(11.sp, DecoInkOnGround.copy(alpha = 0.68f)))
            }
        }
    }
}

/** 横向吸附的年刊封面：中心最大，两侧按距离缩 8%。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IssueCoverCarousel(
    covers: List<IssueCoverModel>,
    pagerState: PagerState,
    onOpen: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
    onFocusPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val coverHeight = min(472.dp, maxHeight - 14.dp).coerceAtLeast(220.dp)
        val coverWidth = min(coverHeight * (300f / 472f), maxWidth - 90.dp)
        val side = ((maxWidth - coverWidth) / 2).coerceAtLeast(0.dp)
        val motion = LocalMotion.current
        HorizontalPager(
            state = pagerState,
            pageSize = PageSize.Fixed(coverWidth),
            pageSpacing = 16.dp,
            contentPadding = PaddingValues(horizontal = side),
            beyondViewportPageCount = 1,
            // 扫描中封面数会变：页数和 key 可能先后到达，越界时退回页号，避免 Pager 读空。
            key = { covers.getOrNull(it)?.year ?: -it - 1 },
            modifier = Modifier
                .fillMaxWidth()
                .height(coverHeight + 12.dp)
                .testTag("bookshelf_3d_pager")
        ) { page ->
            val model = covers.getOrNull(page) ?: return@HorizontalPager
            val offset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
            val absOffset = offset.absoluteValue.coerceIn(0f, 1f)
            val scale = coverScaleFor(offset)
            IssueCover(
                model = model,
                isFocused = pagerState.currentPage == page && !pagerState.isScrollInProgress,
                modifier = Modifier
                    .padding(vertical = 6.dp)
                    .size(width = coverWidth, height = coverHeight)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        if (!motion.reduced) {
                            alpha = 1f - absOffset * 0.20f
                            rotationY = (-offset * 4.5f).coerceIn(-6f, 6f)
                            cameraDistance = 14f * density
                        }
                    }
                    .testTag("yearbook_card_${model.year}"),
                onClick = {
                    if (pagerState.currentPage == page) onOpen(model.year) else onFocusPage(page)
                },
                onLongClick = { onLongPress(model.year) }
            )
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

/** 封面下的期号与页点：点任意一点跳到那一期。 */
@Composable
fun IssuePageDots(
    years: List<Int>,
    current: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val year = years.getOrNull(current)
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = if (year != null) "第 ${current + 1} 期 · $year ${ganzhiOf(year)}年刊" else "",
            style = EditorialText.disp(15.sp, DecoInkOnGround.copy(alpha = 0.82f)),
            modifier = Modifier.weight(1f).testTag("issue_number_label"),
            maxLines = 1
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.widthIn(max = 200.dp)
        ) {
            val motion = LocalMotion.current
            years.forEachIndexed { i, y ->
                val active = i == current
                val dotWidth by animateDpAsState(
                    targetValue = if (active) 22.dp else 8.dp,
                    animationSpec = motion.settleSpec(),
                    label = "issue_dot_width_$y"
                )
                val dotColor by animateColorAsState(
                    targetValue = if (active) DecoGold else DecoInkOnGround.copy(alpha = 0.3f),
                    animationSpec = motion.tapSpec(),
                    label = "issue_dot_color_$y"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(48.dp)
                        .clickable { onSelect(i) }
                        .semantics { contentDescription = "$y 年刊" }
                        .testTag("year_wheel_$y")
                        .padding(horizontal = 4.dp)
                ) {
                    Box(
                        Modifier
                            .width(dotWidth)
                            .height(2.dp)
                            .background(dotColor)
                    )
                }
            }
        }
    }
}

/** 地点数：全部照片里不同的地名。 */
fun distinctPlaceCount(photos: List<PhotoItemEntity>): Int =
    photos.asSequence().mapNotNull { it.locationName?.takeIf(String::isNotBlank) }.distinct().count()
