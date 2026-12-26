package com.example.ui.screens.today

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.CalendarDay
import com.example.ui.TodayEdition
import com.example.ui.TodayEditionKind
import com.example.ui.TodayPick
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.formatEditorialPhotoTitle
import com.example.ui.screens.IssueLip
import com.example.ui.screens.chineseYearCount
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGoldOnPhoto
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoType

private val ScrimInk = Color(0xFF0B0F0E)
private val OnPhoto = Color(0xFFF8F5EE)
private val DayOffsets = -3..3

internal fun PhotoItemEntity.fillsPortraitPage(): Boolean =
    widthPx > 0 && heightPx > 0 && widthPx.toFloat() / heightPx <= 0.85f

@Composable
internal fun NearIssuePage(
    edition: TodayEdition,
    today: CalendarDay,
    offsetMap: Map<Int, Int>,
    onSelectOffset: (Int, Int) -> Unit,
    onOpenMemory: (PhotoItemEntity) -> Unit,
    onOpenMonth: (Int, Int) -> Unit,
    isVisible: Boolean,
    onPhotoVisible: (PhotoItemEntity) -> Unit,
    nextTitle: Int,
    onNext: () -> Unit,
    focusYear: Int? = null,
    onFocusYearApplied: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(pageCount = { edition.picks.size })
    val resources = LocalContext.current.resources
    LaunchedEffect(focusYear, edition.picks) {
        val year = focusYear ?: return@LaunchedEffect
        val targetIndex = edition.picks.indexOfFirst { it.year == year }.takeIf { it >= 0 }
            ?: return@LaunchedEffect
        if (pagerState.currentPage != targetIndex) {
            pagerState.animateScrollToPage(targetIndex)
        }
        onFocusYearApplied(year)
    }
    val pickIndex = pagerState.currentPage.coerceIn(edition.picks.indices)
    val pick = edition.picks[pickIndex]
    val offset = offsetMap[pick.year] ?: pick.defaultOffset
    val photo = pick.photoAt(offset)
    val fullBleed = photo.fillsPortraitPage()
    LaunchedEffect(isVisible, photo.id) {
        if (isVisible) onPhotoVisible(photo)
    }
    Column(modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            HorizontalPager(
                state = pagerState,
                key = { edition.picks[it].year },
                modifier = Modifier.fillMaxSize()
            ) { index ->
                val pagePick = edition.picks[index]
                val pagePhoto = pagePick.photoAt(offsetMap[pagePick.year] ?: pagePick.defaultOffset)
                TodayPlate(photo = pagePhoto) {
                    val pageOffset = offsetMap[pagePick.year] ?: pagePick.defaultOffset
                    openNearPhoto(edition.kind, pagePick, pageOffset, pagePhoto, onOpenMemory, onOpenMonth)
                }
            }
            TodayCaption(
                title = todayNearTitle(resources, edition.kind, pick.year, offset, today, photo),
                detail = todayDetail(photo),
                detailCount = pick.days[offset].orEmpty().size,
                ink = if (fullBleed) OnPhoto else DecoInkOnGround,
                modifier = Modifier.align(Alignment.BottomStart),
                beforeTitle = {
                    if (edition.picks.size > 1) {
                        YearTicks(
                            years = edition.picks.map { it.year },
                            selectedIndex = pickIndex,
                            ink = if (fullBleed) OnPhoto else DecoInkOnGround
                        )
                    }
                }
            ) {
                DayRuler(
                    pick = pick,
                    today = today,
                    selectedOffset = offset,
                    ink = if (fullBleed) OnPhoto else DecoInkOnGround,
                    gold = if (fullBleed) DecoGoldOnPhoto else DecoGold,
                    enabled = true,
                    onSelect = { onSelectOffset(pick.year, it) }
                )
            }
        }
        IssueLip(nextTitle, onNext)
    }
}

private fun openNearPhoto(
    kind: TodayEditionKind,
    pick: TodayPick,
    offset: Int,
    photo: PhotoItemEntity,
    onOpenMemory: (PhotoItemEntity) -> Unit,
    onOpenMonth: (Int, Int) -> Unit
) {
    if (kind == TodayEditionKind.NEAR_DAYS && offset == 0) onOpenMemory(photo)
    else onOpenMonth(photo.year, photo.month)
}

@Composable
private fun TodayPlate(photo: PhotoItemEntity, onClick: () -> Unit) {
    val description = formatEditorialPhotoTitle(photo)
    val open = Modifier.clickable(
        onClickLabel = stringResource(R.string.today_open_photo),
        role = Role.Button,
        onClick = onClick
    )
    if (photo.fillsPortraitPage()) {
        Box(Modifier.fillMaxSize()) {
            PhotoArtwork(
                photo = photo,
                contentDescription = description,
                contentScale = ContentScale.Crop,
                showFormatBadge = false,
                showVideoBadge = false,
                downsampleTier = ImageDownsampleTier.LIGHTBOX_FULL,
                containerColor = DecoGround,
                modifier = Modifier.fillMaxSize().then(open).testTag("today_photo")
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to ScrimInk.copy(alpha = 0.34f),
                        0.16f to Color.Transparent,
                        0.48f to Color.Transparent,
                        0.80f to ScrimInk.copy(alpha = 0.64f),
                        1f to ScrimInk.copy(alpha = 0.84f)
                    )
                )
            )
        }
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize().statusBarsPadding().padding(bottom = 150.dp)
        ) {
            PhotoArtwork(
                photo = photo,
                contentDescription = description,
                contentScale = ContentScale.Fit,
                showFormatBadge = false,
                showVideoBadge = false,
                downsampleTier = ImageDownsampleTier.LIGHTBOX_FULL,
                containerColor = Color.Transparent,
                modifier = Modifier.fillMaxSize().then(open).testTag("today_photo")
            )
        }
    }
}

@Composable
private fun TodayCaption(
    title: String,
    detail: String,
    detailCount: Int,
    ink: Color,
    modifier: Modifier = Modifier,
    beforeTitle: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    Column(modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 6.dp)) {
        beforeTitle()
        Text(
            text = title,
            fontFamily = DecoDisplayFontFamily,
            fontSize = 36.sp,
            lineHeight = 44.sp,
            letterSpacing = 1.sp,
            color = ink,
            modifier = Modifier.semantics { heading() }.testTag("today_title")
        )
        DetailLine(detail = detail, count = detailCount, ink = ink)
        content()
    }
}

@Composable
private fun YearTicks(years: List<Int>, selectedIndex: Int, ink: Color) {
    val description = stringResource(
        R.string.today_year_position_cd,
        years[selectedIndex],
        selectedIndex + 1,
        years.size
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 8.dp)
            .semantics { contentDescription = description }
            .testTag("today_year_ticks")
    ) {
        years.indices.forEach { index ->
            val selected = index == selectedIndex
            Box(
                Modifier.width(if (selected) 22.dp else 12.dp)
                    .height(2.dp)
                    .background(if (selected) ink else ink.copy(alpha = 0.40f))
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailLine(detail: String, count: Int, ink: Color) {
    val displayedDetail = if (count > 1) {
        stringResource(R.string.today_detail_before_count, detail)
    } else {
        detail
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 5.dp)
    ) {
        Text(
            text = displayedDetail,
            style = DecoType.Reading.copy(fontSize = 15.sp, lineHeight = 22.sp),
            color = ink.copy(alpha = 0.86f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (count > 1) {
            Text(
                text = stringResource(R.string.today_detail_count, count),
                style = DecoType.Reading.copy(fontSize = 15.sp, lineHeight = 22.sp),
                color = ink.copy(alpha = 0.86f),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun DayRuler(
    pick: TodayPick,
    today: CalendarDay,
    selectedOffset: Int,
    ink: Color,
    gold: Color,
    enabled: Boolean,
    onSelect: (Int) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(top = 5.dp)) {
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween) {
            DayOffsets.forEach { offset ->
                val day = anniversaryDay(pick.year, today, offset)
                val selected = selectedOffset == offset
                val available = enabled && !pick.days[offset].isNullOrEmpty()
                val description = stringResource(R.string.today_day_cd, day)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.size(width = 48.dp, height = 48.dp)
                        .selectable(
                            selected = selected,
                            enabled = available,
                            role = Role.Tab,
                            onClick = { onSelect(offset) }
                        )
                        .semantics { contentDescription = description }
                        .testTag("today_day_$offset")
                ) {
                    Text(
                        text = day.toString(),
                        fontFamily = DecoDataFontFamily,
                        fontSize = 13.sp,
                        color = when {
                            !available -> ink.copy(alpha = 0.28f)
                            selected -> ink
                            else -> ink.copy(alpha = 0.92f)
                        },
                        modifier = Modifier.drawBehind {
                            if (selected) drawLine(
                                gold,
                                Offset(0f, size.height),
                                Offset(size.width, size.height),
                                1.5.dp.toPx()
                            )
                        }
                    )
                    Spacer(
                        Modifier.padding(top = 2.dp).size(4.dp)
                            .background(if (available) gold else Color.Transparent)
                    )
                }
            }
        }
    }
}

private fun anniversaryDay(year: Int, today: CalendarDay, offset: Int): Int =
    java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).run {
        clear()
        set(year, today.month - 1, today.day)
        add(java.util.Calendar.DAY_OF_MONTH, offset)
        get(java.util.Calendar.DAY_OF_MONTH)
    }

internal fun todayNearTitle(
    resources: Resources,
    kind: TodayEditionKind,
    pickYear: Int,
    offset: Int,
    today: CalendarDay,
    photo: PhotoItemEntity
): String {
    val yearsAgo = chineseYearCount(today.year - pickYear, resources.getString(R.string.today_numerals))
    return when (kind) {
        TodayEditionKind.NEAR_DAYS -> when (offset) {
            0 -> resources.getString(R.string.today_title_day, yearsAgo)
            -1 -> resources.getString(R.string.today_title_yesterday, yearsAgo)
            1 -> resources.getString(R.string.today_title_tomorrow, yearsAgo)
            -2 -> resources.getString(R.string.today_title_day_before, yearsAgo)
            2 -> resources.getString(R.string.today_title_day_after, yearsAgo)
            -3, 3 -> resources.getString(R.string.today_title_date, yearsAgo, photo.month, photo.day)
            else -> resources.getString(R.string.today_title_day, yearsAgo)
        }
        TodayEditionKind.SAME_MONTH -> resources.getString(R.string.today_title_month, yearsAgo)
        TodayEditionKind.LATEST -> resources.getString(R.string.today_title_latest)
    }
}

@Composable
private fun todayDetail(photo: PhotoItemEntity): String {
    val place = photo.locationName?.trim().orEmpty()
    return if (place.isEmpty()) {
        stringResource(R.string.today_detail_date, photo.year, photo.month, photo.day)
    } else {
        stringResource(R.string.today_detail_place, photo.year, photo.month, photo.day, place)
    }
}
