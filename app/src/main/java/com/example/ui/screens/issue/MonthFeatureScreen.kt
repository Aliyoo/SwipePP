package com.example.ui.screens.issue

import com.example.R
import com.example.ui.theme.TimelineSortOrder
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.LocalFloatingDockInset
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.decoPaperGroundBackground
import com.example.ui.components.photoTransitionSource
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGoldOnPhoto
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.LocalFlipYearPalette
import com.example.ui.theme.LocalMotion

@Immutable
data class FeatureDay(val day: Int, val weekdayPlace: String, val count: Int, val photos: List<PhotoItemEntity>)

@Immutable
data class MonthFeatureModel(
    val year: Int,
    val month: Int,
    val page: String,
    val opener: PhotoItemEntity?,
    val places: String,
    val deck: String,
    val total: Int,
    val days: List<FeatureDay>,
    /** 阅读顺序：开篇图在前，其后按日。 */
    val ordered: List<PhotoItemEntity>,
    val previousMonth: Int? = null,
    val nextMonth: Int? = null
)

fun buildMonthFeature(
    year: Int,
    month: Int,
    yearPhotos: List<PhotoItemEntity>,
    order: TimelineSortOrder = TimelineSortOrder.NEWEST_FIRST
): MonthFeatureModel {
    val newestFirst = order == TimelineSortOrder.NEWEST_FIRST
    val live = yearPhotos.filter { it.isLive() && it.year == year }
    // 页码和目录用同一个顺序；日与日内照片跟随设置。
    val months = live.map { it.month }.distinct().let { if (newestFirst) it.sortedDescending() else it.sorted() }
    val inMonth = live.filter { it.month == month }.inTimelineOrder(order)
    val opener = featureOpenerOf(inMonth)
    val rest = inMonth.filter { it.id != opener?.id }
    val days = inMonth.map { it.day }.distinct()
    val featureDays = days.mapNotNull { d ->
        val items = rest.filter { it.day == d }
        if (items.isEmpty()) return@mapNotNull null
        val place = items.placesLine(limit = 1)
        FeatureDay(
            day = d,
            weekdayPlace = listOf("周${weekdayCn(year, month, d)}", place).filter { it.isNotBlank() && it != "周" }.joinToString(" · "),
            count = items.size,
            photos = items
        )
    }
    val idx = months.indexOf(month)
    return MonthFeatureModel(
        year = year,
        month = month,
        page = if (idx >= 0) issuePageOf(idx) else "01",
        opener = opener,
        // 每个地点各占一行，断行落在地点之间，不会出现以「·」开头的一行。
        places = inMonth.placesLine(separator = "\n", limit = 2).ifBlank { monthCn(month) },
        deck = "$month 月 ${dayRange(days)} 日 · ${days.size} 天 · ${inMonth.size} 张",
        total = inMonth.size,
        days = featureDays,
        ordered = listOfNotNull(opener) + featureDays.flatMap { it.photos },
        previousMonth = if (idx > 0) months.getOrNull(idx - 1) else null,
        nextMonth = if (idx >= 0) months.getOrNull(idx + 1) else null
    )
}

/**
 * 月 · 特写跨页：页眉（返回目录 / 栏目头 / 整理）→ 整幅开篇图，地名大字落在图下纸面 → 按日分栏的三列图版，
 * 每天第一张在当天 ≥3 张时占 2×2。长按进入多选，底部纸色条：取消 / 已选 N 张 / 移出。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MonthFeatureScreen(
    model: MonthFeatureModel,
    onBack: () -> Unit,
    onOpenPhoto: (PhotoItemEntity, List<PhotoItemEntity>) -> Unit,
    onStartMonthCleanup: () -> Unit,
    onTrashSelection: (List<PhotoItemEntity>) -> Unit,
    onKeepSelection: (List<PhotoItemEntity>) -> Unit,
    onFavoriteSelection: (List<PhotoItemEntity>) -> Unit,
    modifier: Modifier = Modifier,
    notice: String? = null,
    canActOnSelection: (List<PhotoItemEntity>) -> Boolean = { true },
    onSelectMonth: ((Int) -> Unit)? = null
) {
    val palette = LocalFlipYearPalette.current
    val dockInset = LocalFloatingDockInset.current
    var selected by rememberSaveable(model.year, model.month) { mutableStateOf(emptyList<Long>()) }
    var selecting by rememberSaveable(model.year, model.month) { mutableStateOf(false) }
    val byId = remember(model.ordered) { model.ordered.associateBy { it.id } }
    BackHandler(enabled = selecting) { selecting = false; selected = emptyList() }

    fun tap(photo: PhotoItemEntity) {
        if (selecting) {
            selected = if (photo.id in selected) selected - photo.id else selected + photo.id
        } else onOpenPhoto(photo, model.ordered)
    }
    fun press(photo: PhotoItemEntity) {
        if (!selecting) { selecting = true; selected = listOf(photo.id) }
        else if (photo.id !in selected) selected = selected + photo.id
    }

    Box(modifier.fillMaxSize().decoPaperGroundBackground(palette.decoGround, palette.decoGroundDeep, DecoInkOnGround)) {
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = dockInset + 96.dp),
            modifier = Modifier
                .fillMaxSize()
                .pinchToGoBack(enabled = !selecting, onPinched = onBack)
                .testTag("month_feature")
        ) {
            item(key = "head") {
                Column(Modifier.statusBarsPadding()) {
                    Row(
                        Modifier.fillMaxWidth().height(56.dp).padding(start = 10.dp, end = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        GoldCircleButton(onClick = onBack, contentDescription = "返回本期目录", modifier = Modifier.testTag("feature_back_button"))
                        MonoLine("${model.year} · ${ganzhiOf(model.year)} · ${monthCn(model.month)}", DecoGold, modifier = Modifier.testTag("feature_running_head"))
                        CleanupSeal(onClick = onStartMonthCleanup, contentDescription = "整理这个月", modifier = Modifier.testTag("feature_cleanup_seal"))
                    }
                    DoubleRule(Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp))
                    notice?.let {
                        Text(
                            it,
                            style = EditorialText.disp(13.sp, DecoGold),
                            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp).testTag("feature_notice")
                        )
                    }
                }
            }
            item(key = "opener") {
                FeatureOpener(model, selecting, model.opener?.id in selected, ::tap, ::press)
            }
            model.days.forEach { day ->
                item(key = "d${day.day}") {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("${day.day} 日", style = EditorialText.disp(22.sp, DecoInkOnGround).copy(lineHeight = 28.sp))
                        Text(day.weekdayPlace, style = EditorialText.disp(13.sp, DecoGold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        HairRule(Modifier.weight(1f))
                        MonoLine(stringResource(R.string.feature_day_count, day.count), DecoGold)
                    }
                }
                item(key = "g${day.day}") {
                    DayPlate(day, selecting, selected, ::tap, ::press)
                }
            }
            if (onSelectMonth != null && (model.previousMonth != null || model.nextMonth != null)) {
                item(key = "month_pager") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 24.dp, end = 24.dp, top = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (model.previousMonth != null) {
                            Surface(
                                onClick = { onSelectMonth(model.previousMonth) },
                                shape = RoundedCornerShape(3.dp),
                                color = DecoMat.copy(alpha = 0.78f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, DecoGold.copy(alpha = 0.56f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("month_feature_prev_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.Start)
                                ) {
                                    DecoIcon(DecoIconKind.CHEVRON_LEFT, DecoGold, iconSize = 16.dp)
                                    Text(
                                        text = stringResource(R.string.month_feature_prev_month, monthCn(model.previousMonth)),
                                        style = EditorialText.disp(14.sp, DecoInkOnGround),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            Box(Modifier.weight(1f))
                        }

                        if (model.nextMonth != null) {
                            Surface(
                                onClick = { onSelectMonth(model.nextMonth) },
                                shape = RoundedCornerShape(3.dp),
                                color = DecoMat.copy(alpha = 0.78f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, DecoGold.copy(alpha = 0.56f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("month_feature_next_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)
                                ) {
                                    Text(
                                        text = stringResource(R.string.month_feature_next_month, monthCn(model.nextMonth)),
                                        style = EditorialText.disp(14.sp, DecoInkOnGround),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    DecoIcon(DecoIconKind.CHEVRON_RIGHT, DecoGold, iconSize = 16.dp)
                                }
                            }
                        } else {
                            Box(Modifier.weight(1f))
                        }
                    }
                }
            }
            item(key = "folio") {
                FolioNote(
                    stringResource(R.string.feature_folio_hint, model.page),
                    Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp)
                )
            }
        }
        val pastHead by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
        QuickReturnMasthead(
            visible = rememberQuickReturnVisible(listState) && !selecting,
            pastHead = pastHead,
            runningHead = "${model.year} · ${monthCn(model.month)} · 特写",
            backDescription = "返回本期目录",
            onBack = onBack,
            ground = palette.decoGround
        )

        val motion = LocalMotion.current
        AnimatedVisibility(
            visible = selecting,
            enter = if (motion.reduced) {
                fadeIn(animationSpec = motion.fadeInSpec())
            } else {
                fadeIn(animationSpec = motion.fadeInSpec()) +
                    slideInVertically(animationSpec = motion.settleSpec()) { it / 4 }
            },
            exit = if (motion.reduced) {
                fadeOut(animationSpec = motion.fadeOutSpec())
            } else {
                fadeOut(animationSpec = motion.fadeOutSpec()) +
                    slideOutVertically(animationSpec = motion.fadeOutSpec()) { it / 4 }
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            fun selectionPhotos() = selected.mapNotNull(byId::get)
            fun finish() {
                selecting = false
                selected = emptyList()
            }
            val allMonthSelected = model.ordered.isNotEmpty() && selected.size >= model.ordered.size
            SelectionBar(
                count = selected.size,
                allSelected = allMonthSelected,
                onToggleSelectAll = {
                    selected = if (allMonthSelected) emptyList() else model.ordered.map { it.id }
                },
                onCancel = { finish() },
                onKeep = {
                    val photos = selectionPhotos()
                    if (photos.isNotEmpty() && canActOnSelection(photos)) {
                        onKeepSelection(photos)
                        finish()
                    }
                },
                onFavorite = {
                    val photos = selectionPhotos()
                    if (photos.isNotEmpty() && canActOnSelection(photos)) {
                        onFavoriteSelection(photos)
                        finish()
                    }
                },
                onTrash = {
                    val photos = selectionPhotos()
                    if (photos.isNotEmpty() && canActOnSelection(photos)) {
                        onTrashSelection(photos)
                        finish()
                    }
                },
                modifier = Modifier.padding(bottom = dockInset + 12.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeatureOpener(
    model: MonthFeatureModel,
    selecting: Boolean,
    isSelected: Boolean,
    onTap: (PhotoItemEntity) -> Unit,
    onPress: (PhotoItemEntity) -> Unit
) {
    val overlayAlpha by rememberEditorialOverlayAlpha("month_opener_${model.year}_${model.month}_${model.opener?.id}")
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        model.opener?.let { photo ->
            PlateCell(
                photo = photo,
                selecting = selecting,
                isSelected = isSelected,
                onTap = onTap,
                onPress = onPress,
                tier = ImageDownsampleTier.HERO_CARD,
                placeholderTier = ImageDownsampleTier.MICRO_THUMB,
                modifier = Modifier
                    .editorialShared(
                        key = monthOpenerKey(model.year, model.month, photo.id),
                        clipShape = RoundedCornerShape(0.dp)
                    )
                    .fillMaxWidth()
                    .aspectRatio(photo.openerAspect())
                    .testTag("feature_opener")
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 6.dp)
                .graphicsLayer { alpha = overlayAlpha }
        ) {
            ArtText(
                model.places,
                style = run {
                    val longest = model.places.lines().maxOfOrNull { it.length } ?: 0
                    val size = when { longest > 6 -> 40.sp; longest > 4 -> 48.sp; else -> 60.sp }
                    EditorialText.disp(size, spacing = 4.sp).copy(lineHeight = size * 1.18f)
                },
                color = DecoInkOnGround,
                maxLines = 2
            )
            Text(model.deck, style = EditorialText.disp(17.sp, DecoInkOnGround.copy(alpha = 0.86f)).copy(lineHeight = 24.sp))
        }
    }
}

/** The opener keeps its own shape within what one screen can hold; the title sits on paper below it. */
private fun PhotoItemEntity.openerAspect(): Float =
    if (widthPx > 0 && heightPx > 0) (widthPx.toFloat() / heightPx).coerceIn(0.86f, 1.9f) else 1.2f

/** 一天的图版：首张在当天 ≥3 张时占 2×2；末行不足三张时撑满整宽，不留空格。 */
@Composable
private fun DayPlate(
    day: FeatureDay,
    selecting: Boolean,
    selected: List<Long>,
    onTap: (PhotoItemEntity) -> Unit,
    onPress: (PhotoItemEntity) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 3.dp)) {
        val gap = 3.dp
        val fullWidth = maxWidth
        val cell = (fullWidth - gap * 2) / 3
        val photos = day.photos
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            var start = 0
            if (photos.size >= 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Cell(photos[0], cell * 2 + gap, selecting, selected, onTap, onPress)
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        Cell(photos[1], cell, selecting, selected, onTap, onPress)
                        Cell(photos[2], cell, selecting, selected, onTap, onPress)
                    }
                }
                start = 3
            }
            photos.drop(start).chunked(3).forEach { row ->
                when (row.size) {
                    1 -> {
                        val photo = row.first()
                        val ratio = if (photo.widthPx > 0 && photo.heightPx > 0) {
                            photo.widthPx.toFloat() / photo.heightPx
                        } else 1.5f
                        val height = fullWidth / ratio.coerceIn(0.8f, 2.4f)
                        Cell(photo, fullWidth, selecting, selected, onTap, onPress, height)
                    }
                    else -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        val width = (fullWidth - gap * (row.size - 1)) / row.size
                        row.forEach { Cell(it, width, selecting, selected, onTap, onPress) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Cell(
    photo: PhotoItemEntity,
    side: Dp,
    selecting: Boolean,
    selected: List<Long>,
    onTap: (PhotoItemEntity) -> Unit,
    onPress: (PhotoItemEntity) -> Unit,
    height: Dp = side
) {
    PlateCell(
        photo = photo,
        selecting = selecting,
        isSelected = photo.id in selected,
        onTap = onTap,
        onPress = onPress,
        tier = if (side > 200.dp) ImageDownsampleTier.PREVIEW_CARD else ImageDownsampleTier.GRID_THUMB,
        modifier = Modifier.size(side, height).clip(RoundedCornerShape(2.dp)).testTag("feature_photo_${photo.id}")
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlateCell(
    photo: PhotoItemEntity,
    selecting: Boolean,
    isSelected: Boolean,
    onTap: (PhotoItemEntity) -> Unit,
    onPress: (PhotoItemEntity) -> Unit,
    tier: ImageDownsampleTier,
    modifier: Modifier = Modifier,
    placeholderTier: ImageDownsampleTier? = null
) {
    val motion = LocalMotion.current
    val inset by animateFloatAsState(if (isSelected) 0.84f else 1f, animationSpec = motion.settleSpec(), label = "plateSelect")
    Box(
        modifier
            .photoTransitionSource(photo.id)
            .background(Color(0xFF0B1714))
            .combinedClickable(onClick = { onTap(photo) }, onLongClick = { onPress(photo) })
            .semantics {
                contentDescription = listOfNotNull(photo.locationName, "${photo.month}月${photo.day}日").joinToString("，")
                if (selecting) this.selected = isSelected
            }
    ) {
        PhotoArtwork(
            photo = photo,
            contentDescription = null,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = inset; scaleY = inset },
            contentScale = ContentScale.Crop,
            showFormatBadge = false,
            downsampleTier = tier,
            placeholderTier = placeholderTier,
            containerColor = Color(0xFF0B1714)
        )
        if (photo.isFavorite) {
            Box(Modifier.fillMaxSize().border(2.dp, DecoGold).padding(2.dp).border(2.dp, Color(0xB30F231F)))
        }
        if (selecting) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp)
                    .size(22.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (isSelected) DecoGoldOnPhoto else Color(0x660F231F))
                    .border(1.5.dp, if (isSelected) DecoGoldOnPhoto else DecoPaperCream.copy(alpha = 0.8f), RoundedCornerShape(2.dp))
            ) {
                if (isSelected) DecoIcon(kind = DecoIconKind.CHECK, color = Color(0xFF0F231F), iconSize = 14.dp)
            }
        }
    }
}

/** 纸色多选条：取消 / 已选 N 张 / 朱红移出。 */
@Composable
fun SelectionBar(
    count: Int,
    onCancel: () -> Unit,
    onKeep: () -> Unit,
    onFavorite: () -> Unit,
    onTrash: () -> Unit,
    modifier: Modifier = Modifier,
    allSelected: Boolean = false,
    onToggleSelectAll: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(3.dp),
        color = DecoMat,
        border = androidx.compose.foundation.BorderStroke(1.dp, DecoGold),
        shadowElevation = 10.dp,
        modifier = modifier.padding(horizontal = 16.dp).fillMaxWidth().testTag("feature_selection_bar")
    ) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("feature_selection_cancel")
                        .clip(RoundedCornerShape(2.dp))
                        .clickable(role = Role.Button, onClick = onCancel)
                        .padding(horizontal = 14.dp)
                ) {
                    Text(stringResource(R.string.action_cancel), style = EditorialText.disp(15.sp, DecoInkOnGround))
                }
                val motion = LocalMotion.current
                AnimatedContent(
                    targetState = count,
                    transitionSpec = {
                        if (motion.reduced) {
                            motion.fadeThroughEnter() togetherWith motion.fadeThroughExit()
                        } else {
                            val dir = if (targetState >= initialState) 1 else -1
                            (slideInVertically(animationSpec = motion.settleSpec()) { dir * (it / 2) } +
                                fadeIn(animationSpec = motion.fadeInSpec())) togetherWith
                                (slideOutVertically(animationSpec = motion.fadeOutSpec()) { -dir * (it / 2) } +
                                    fadeOut(animationSpec = motion.fadeOutSpec()))
                        }
                    },
                    contentAlignment = Alignment.Center,
                    label = "feature_selection_count_roll",
                    modifier = Modifier
                        .weight(1f)
                        .semantics(mergeDescendants = true) {}
                        .testTag("feature_selection_count")
                ) { animatedCount ->
                    Text(
                        stringResource(R.string.feature_selection_count, animatedCount),
                        style = EditorialText.disp(15.sp, DecoInkOnGround),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
                if (onToggleSelectAll != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("feature_selection_select_all")
                            .clip(RoundedCornerShape(2.dp))
                            .clickable(role = Role.Button, onClick = onToggleSelectAll)
                            .padding(horizontal = 14.dp)
                    ) {
                        Text(
                            text = stringResource(if (allSelected) R.string.month_selected_all else R.string.month_select_all),
                            style = EditorialText.disp(14.sp, DecoGold)
                        )
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SelectionAction(stringResource(R.string.action_keep), count > 0, onKeep, Modifier.weight(1f).testTag("feature_selection_keep"), filled = false)
                SelectionAction(stringResource(R.string.action_favorite), count > 0, onFavorite, Modifier.weight(1f).testTag("feature_selection_favorite"), filled = false)
                SelectionAction(stringResource(R.string.action_trash), count > 0, onTrash, Modifier.weight(1f).testTag("feature_selection_trash"), filled = true)
            }
        }
    }
}

@Composable
private fun SelectionAction(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    filled: Boolean
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(
                when {
                    filled && enabled -> DecoVerm
                    filled -> DecoVerm.copy(alpha = 0.4f)
                    else -> Color.Transparent
                }
            )
            .then(if (filled) Modifier else Modifier.border(1.dp, DecoGold.copy(alpha = if (enabled) 0.8f else 0.35f), RoundedCornerShape(2.dp)))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp)
    ) {
        Text(
            label,
            style = EditorialText.disp(14.sp, if (filled) DecoPaperCream else DecoGold.copy(alpha = if (enabled) 1f else 0.45f)),
            maxLines = 1
        )
    }
}
