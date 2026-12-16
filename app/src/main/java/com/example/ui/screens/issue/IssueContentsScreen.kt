package com.example.ui.screens.issue

import com.example.R
import com.example.ui.theme.TimelineSortOrder
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.LocalFloatingDockInset
import com.example.ui.components.DecoSunburst
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.decoPaperGroundBackground
import com.example.ui.components.photoTransitionSource
import com.example.ui.theme.LocalFlipYearPalette
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoPaperCream

@Immutable
data class ContentsMonth(
    val month: Int,
    val page: String,
    val sub: String,
    val photos: List<PhotoItemEntity>
)

@Immutable
data class IssueContentsModel(
    val year: Int,
    val cover: PhotoItemEntity?,
    val total: Int,
    val favorites: List<PhotoItemEntity>,
    val months: List<ContentsMonth>
)

/** 月份序号：不虚构页数，只标记该月在本期目录中的真实次序。 */
fun issuePageOf(index: Int): String = pad2(index + 1)

fun buildIssueContents(
    year: Int,
    yearPhotos: List<PhotoItemEntity>,
    preferredCover: PhotoItemEntity?,
    order: TimelineSortOrder = TimelineSortOrder.NEWEST_FIRST
): IssueContentsModel {
    // 月份、月内照片都跟随设置里的「最新优先 / 最早优先」；页码按显示顺序编。
    val live = yearPhotos.filter { it.isLive() && it.year == year }.inTimelineOrder(order)
    val months = live.map { it.month }.distinct().let { if (order == TimelineSortOrder.NEWEST_FIRST) it.sortedDescending() else it.sorted() }
    return IssueContentsModel(
        year = year,
        // 封面与开篇图不随排序变：总取最新的一张竖图，书架、目录、特写看到的是同一张。
        cover = preferredCover?.takeIf { c -> live.any { it.id == c.id } } ?: featureOpenerOf(live),
        total = live.size,
        favorites = live.filter { it.isFavorite },
        months = months.mapIndexed { idx, m ->
            val inMonth = live.filter { it.month == m }
            // 与月特写同一张开篇图排在最前，点进去时这张小样会长成开篇大图。
            val opener = featureOpenerOf(inMonth)
            val places = inMonth.placesLine()
            val days = dayRange(inMonth.map { it.day }.distinct())
            ContentsMonth(
                month = m,
                page = issuePageOf(idx),
                sub = listOfNotNull(places.ifBlank { null }, "${inMonth.size} 张", "$days 日").joinToString(" · "),
                photos = listOfNotNull(opener) + inMonth.filter { it.id != opener?.id }
            )
        }
    )
}

/**
 * 本期目录：封面头版（金圈返回 + 整理章 + 年份大字）→ 目录 Contents → 本期特辑 · 年度珍藏
 * → 各月条目（大号月数字、点线页码、三张歪贴小样）→ 页脚。双指捏合回到年鉴。
 */
@Composable
fun IssueContentsScreen(
    model: IssueContentsModel,
    onBack: () -> Unit,
    onOpenMonth: (Int) -> Unit,
    onOpenPhoto: (PhotoItemEntity, List<PhotoItemEntity>) -> Unit,
    onStartYearCleanup: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenMemoryReview: (() -> Unit)? = null
) {
    val palette = LocalFlipYearPalette.current
    val dockInset = LocalFloatingDockInset.current
    val ground = DecoGround
    val listState = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = dockInset + 40.dp),
        modifier = modifier
            .fillMaxSize()
            .decoPaperGroundBackground(palette.decoGround, palette.decoGroundDeep, DecoInkOnGround)
            .pinchToGoBack(onPinched = onBack)
            .testTag("issue_contents")
    ) {
        item(key = "cover") {
            IssueContentsCover(model = model, ground = ground, onBack = onBack, onStartYearCleanup = onStartYearCleanup)
        }
        item(key = "contents_title") {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 26.dp)) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ArtText(
                        "目录",
                        style = EditorialText.disp(40.sp, spacing = 16.sp).copy(lineHeight = 48.sp),
                        color = DecoInkOnGround,
                        depth = 2,
                        modifier = Modifier.testTag("flipbook_yearbook_header")
                    )
                    Text(
                        "Contents",
                        style = EditorialText.serif(16.sp, DecoGold, italic = true),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                DoubleRule(Modifier.padding(top = 6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 20.dp)
                ) {
                    BoxedGlyph("珍")
                    Text(stringResource(R.string.issue_annual_treasures), style = EditorialText.disp(19.sp, DecoInkOnGround), modifier = Modifier.weight(1f))
                    if (model.favorites.isNotEmpty()) MonoLine("${model.favorites.size} 张", DecoGold, size = 11.sp)
                }
            }
        }
        item(key = "favorites") {
            if (model.favorites.isEmpty()) {
                Text(
                    "本期还没有珍藏。整理时双击照片，就会收进这里。",
                    style = EditorialText.disp(14.sp, DecoInkOnGround.copy(alpha = 0.7f)).copy(lineHeight = 22.sp),
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 10.dp).testTag("issue_favorites_empty")
                )
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 14.dp).testTag("issue_favorites_strip")
                ) {
                    items(model.favorites, key = { it.id }) { photo ->
                        Box(
                            Modifier
                                .size(100.dp)
                                .photoTransitionSource(photo.id)
                                .clip(RoundedCornerShape(2.dp))
                                .clickable { onOpenPhoto(photo, model.favorites) }
                                .semantics { contentDescription = "珍藏照片" }
                        ) {
                            PhotoArtwork(
                                photo = photo,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                downsampleTier = ImageDownsampleTier.GRID_THUMB,
                                showFormatBadge = false
                            )
                            Box(
                                Modifier.fillMaxSize()
                                    .border(2.dp, DecoGold)
                                    .padding(2.dp)
                                    .border(2.dp, Color(0xB30F231F))
                            )
                        }
                    }
                }
            }
        }
        if (onOpenMemoryReview != null) {
            item(key = "memory_review") {
                // 本期第二栏：回看这一年（随机翻回已留下的照片，再决定一次）。
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp)
                        .clickable(onClick = onOpenMemoryReview)
                        .semantics(mergeDescendants = true) { contentDescription = "回看这一年" }
                        .testTag("annual_memory_review_button")
                        .padding(horizontal = 24.dp, vertical = 8.dp)
                ) {
                    BoxedGlyph("回")
                    Text(stringResource(R.string.issue_year_review), style = EditorialText.disp(19.sp, DecoInkOnGround), modifier = Modifier.weight(1f))
                    MonoLine("›", DecoGold, size = 16.sp)
                }
            }
        }
        item(key = "months_gap") { SpacerH(20.dp) }
        items(model.months, key = { "m${it.month}" }) { month ->
            ContentsMonthRow(year = model.year, month = month, onClick = { onOpenMonth(month.month) })
        }
        item(key = "folio") {
            FolioNote("— 本期完 · 双指捏合回到年鉴 —", Modifier.padding(top = 26.dp, start = 24.dp, end = 24.dp))
        }
    }
    val pastCover by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    QuickReturnMasthead(
        visible = rememberQuickReturnVisible(listState),
        pastHead = pastCover,
        runningHead = "NO.${model.year} · 目录",
        backDescription = "返回年鉴",
        onBack = onBack,
        ground = palette.decoGround
    )
    }
}

@Composable
private fun IssueContentsCover(
    model: IssueContentsModel,
    ground: Color,
    onBack: () -> Unit,
    onStartYearCleanup: () -> Unit
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(420.dp)
            .background(Color(0xFF0B1714))
            .testTag("issue_contents_cover")
    ) {
        model.cover?.let {
            PhotoArtwork(
                photo = it,
                contentDescription = null,
                modifier = Modifier.editorialShared(issueCoverKey(model.year, it.id)).fillMaxSize(),
                contentScale = ContentScale.Crop,
                showVideoBadge = false,
                showFormatBadge = false,
                downsampleTier = ImageDownsampleTier.HERO_CARD,
                containerColor = Color(0xFF0B1714)
            )
        }
        Box(Modifier.fillMaxWidth().height(130.dp).background(Brush.verticalGradient(listOf(Color(0x990A1411), Color.Transparent))))
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(260.dp)
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.4f to ground.copy(alpha = 0.62f), 1f to ground))
        )
        DecoSunburst(
            modifier = Modifier.align(Alignment.BottomEnd).offset(x = 170.dp, y = 170.dp).size(360.dp),
            color = Color(0xFFE2C47A),
            opacity = 0.14f
        )
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 10.dp, end = 14.dp, top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            GoldCircleButton(onClick = onBack, contentDescription = "返回年鉴", onPhoto = true, modifier = Modifier.testTag("flipbook_back_button"))
            CleanupSeal(onClick = onStartYearCleanup, contentDescription = "整理这一年", modifier = Modifier.testTag("issue_cleanup_seal"))
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 22.dp)
        ) {
            // 刊头下半截已经渐变成纸面，字色跟随主题：浅色用墨和暗金，深色用纸黄和金。
            MonoLine("NO.${model.year} · 年刊 · ${pad2(model.total)} FRAMES", DecoGold)
            FittedArtText(
                text = model.year.toString(),
                baseStyle = EditorialText.serif(92.sp),
                maxFontSize = 92.sp,
                minFontSize = 48.sp,
                lineHeightRatio = 0.91f,
                color = DecoInkOnGround
            )
            Text(
                "${ganzhiOf(model.year)}年 · ${model.total} 张 · ${model.months.size} 个月",
                style = EditorialText.disp(18.sp, DecoGold).copy(lineHeight = 24.sp)
            )
        }
    }
}

private data class CollageSlot(val x: Int, val y: Int, val r: Float)

private val COLLAGE = listOf(CollageSlot(0, 10, -4f), CollageSlot(80, 2, 2.5f), CollageSlot(160, 12, -1.5f))

@Composable
private fun ContentsMonthRow(year: Int, month: ContentsMonth, onClick: () -> Unit) {
    val label = "${monthCn(month.month)}，${month.sub}，第 ${month.page} 页"
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .testTag("issue_month_${month.month}")
            .padding(horizontal = 24.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 18.dp)) {
            ArtText(
                pad2(month.month),
                style = EditorialText.serif(58.sp).copy(lineHeight = 56.sp),
                color = DecoInkOnGround,
                modifier = Modifier.width(84.dp)
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(monthCn(month.month), style = EditorialText.disp(23.sp, DecoInkOnGround).copy(lineHeight = 28.sp))
                    DottedLeader(Modifier.weight(1f))
                    MonoLine("NO.${month.page}", DecoGold, size = 12.sp)
                }
                Text(
                    month.sub,
                    style = EditorialText.disp(13.sp, DecoInkOnGround.copy(alpha = 0.7f)).copy(lineHeight = 18.sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                BoxWithConstraints(Modifier.fillMaxWidth().height(100.dp).padding(top = 4.dp)) {
                    val cardWidth = 92.dp // 86dp photo + 3dp cream mat on each side
                    val step = ((maxWidth - cardWidth) / 2).coerceIn(0.dp, 80.dp)
                    month.photos.take(3).forEachIndexed { i, photo ->
                        val slot = COLLAGE[i]
                        Box(
                            Modifier
                                .offset(x = step * i, y = slot.y.dp)
                                .rotate(slot.r)
                                .shadow(8.dp, RoundedCornerShape(1.dp))
                                .background(DecoPaperCream, RoundedCornerShape(1.dp))
                                .padding(3.dp)
                                .size(width = 86.dp, height = 70.dp)
                        ) {
                            PhotoArtwork(
                                photo = photo,
                                contentDescription = null,
                                modifier = (if (i == 0) Modifier.editorialShared(monthOpenerKey(year, month.month, photo.id)) else Modifier)
                                    .fillMaxSize(),
                                downsampleTier = ImageDownsampleTier.MICRO_THUMB,
                                showVideoBadge = false,
                                showFormatBadge = false
                            )
                        }
                    }
                }
            }
        }
        HairRule(Modifier.fillMaxWidth(), DecoGold.copy(alpha = 0.74f))
    }
}
