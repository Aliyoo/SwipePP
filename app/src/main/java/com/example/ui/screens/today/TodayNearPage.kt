package com.example.ui.screens.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
import com.example.ui.theme.LocalMotion
import kotlinx.coroutines.launch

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
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val motion = LocalMotion.current
    val pagerState = rememberPagerState(pageCount = { edition.picks.size })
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
                title = todayTitle(edition.kind, pick, offset, today),
                detail = todayDetail(photo, pick.days[offset].orEmpty().size),
                ink = if (fullBleed) OnPhoto else DecoInkOnGround,
                modifier = Modifier.align(Alignment.BottomStart)
            ) {
                if (edition.picks.size > 1) {
                    YearRow(
                        years = edition.picks.map { it.year },
                        selectedIndex = pickIndex,
                        ink = if (fullBleed) OnPhoto else DecoInkOnGround,
                        onSelect = { index ->
                            scope.launch {
                                if (motion.reduced) pagerState.scrollToPage(index)
                                else pagerState.animateScrollToPage(index)
                            }
                        }
                    )
                }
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
    ink: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 6.dp)) {
        Text(
            text = title,
            fontFamily = DecoDisplayFontFamily,
            fontSize = 36.sp,
            lineHeight = 44.sp,
            letterSpacing = 1.sp,
            color = ink,
            modifier = Modifier.semantics { heading() }.testTag("today_title")
        )
        Text(
            text = detail,
            style = DecoType.Reading.copy(fontSize = 15.sp, lineHeight = 22.sp),
            color = ink.copy(alpha = 0.86f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, bottom = 5.dp)
        )
        content()
    }
}

@Composable
private fun YearRow(years: List<Int>, selectedIndex: Int, ink: Color, onSelect: (Int) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState()).selectableGroup()
    ) {
        years.forEachIndexed { index, year ->
            val selected = index == selectedIndex
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.heightIn(min = 48.dp)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(index) })
                    .padding(end = 14.dp)
                    .testTag("today_year_$year")
            ) {
                Text(
                    text = year.toString(),
                    fontFamily = DecoDataFontFamily,
                    fontSize = 13.sp,
                    color = if (selected) ink else ink.copy(alpha = 0.72f),
                    modifier = Modifier.drawBehind {
                        if (selected) drawLine(
                            color = ink,
                            start = Offset(0f, size.height),
                            end = Offset(size.width, size.height),
                            strokeWidth = 1.5.dp.toPx()
                        )
                    }.padding(vertical = 5.dp)
                )
            }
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
        Box(Modifier.fillMaxWidth().height(1.dp).background(ink.copy(alpha = 0.25f)))
        Text(
            text = stringResource(R.string.today_day_ruler_label),
            style = DecoType.Meta.copy(fontSize = 12.sp),
            color = ink.copy(alpha = 0.70f),
            modifier = Modifier.padding(top = 2.dp)
        )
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
                            !available -> ink.copy(alpha = 0.38f)
                            selected -> ink
                            else -> ink.copy(alpha = 0.70f)
                        },
                        modifier = Modifier.drawBehind {
                            if (selected) drawLine(
                                ink,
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

@Composable
private fun todayTitle(
    kind: TodayEditionKind,
    pick: TodayPick,
    offset: Int,
    today: CalendarDay
): String {
    val yearsAgo = chineseYearCount(today.year - pick.year, stringResource(R.string.today_numerals))
    return when (kind) {
        TodayEditionKind.NEAR_DAYS -> stringResource(
            when (offset) {
                0 -> R.string.today_title_day
                -1 -> R.string.today_title_yesterday
                1 -> R.string.today_title_tomorrow
                else -> R.string.today_title_week
            },
            yearsAgo
        )
        TodayEditionKind.SAME_MONTH -> stringResource(R.string.today_title_month, yearsAgo)
        TodayEditionKind.LATEST -> stringResource(R.string.today_title_latest)
    }
}

@Composable
private fun todayDetail(photo: PhotoItemEntity, count: Int): String {
    val place = photo.locationName?.trim().orEmpty()
    val detail = if (place.isEmpty()) {
        stringResource(R.string.today_detail_date, photo.year, photo.month, photo.day)
    } else {
        stringResource(R.string.today_detail_place, photo.year, photo.month, photo.day, place)
    }
    return if (count > 1) stringResource(R.string.today_detail_with_count, detail, count) else detail
}
