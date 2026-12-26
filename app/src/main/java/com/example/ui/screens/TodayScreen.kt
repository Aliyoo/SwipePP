package com.example.ui.screens

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.R
import com.example.data.MediaAccessLevel
import com.example.data.PhotoItemEntity
import com.example.ui.CalendarDay
import com.example.ui.FlipYearUiState
import com.example.ui.LocalFloatingDockInset
import com.example.ui.TodayCurator
import com.example.ui.TodayEditionKind
import com.example.data.ImageDownsampleTier
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.formatEditorialPhotoTitle
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoType
import com.example.ui.theme.EditorialSerifFontFamily
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalMotion
import kotlinx.coroutines.launch

private val ScrimInk = Color(0xFF0B0F0E)
private val OnPhoto = Color(0xFFF8F5EE)

@Composable
fun TodayScreen(
    uiState: FlipYearUiState,
    onOpenMemory: (PhotoItemEntity) -> Unit,
    onOpenMonth: (year: Int, month: Int) -> Unit,
    onOpenYearbook: () -> Unit,
    onRequestMediaPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var today by remember { mutableStateOf(CalendarDay.today()) }
    var exclusions by remember { mutableStateOf(loadMemoryReviewExclusions(context)) }
    LifecycleResumeEffect(Unit) {
        today = CalendarDay.today()
        exclusions = loadMemoryReviewExclusions(context)
        onPauseOrDispose {}
    }
    val photos = remember(
        uiState.allAccessiblePhotos,
        uiState.allPhotos,
        uiState.inaccessibleMediaIds,
        uiState.mediaAccessLevel,
        uiState.mediaFilter
    ) { uiState.activePhotosForCurrentFilter() }
    val edition = remember(photos, today, exclusions) { TodayCurator.curate(photos, today, exclusions) }

    var pull by remember { mutableFloatStateOf(0f) }
    val threshold = with(LocalDensity.current) { 88.dp.toPx() }
    Column(
        modifier
            .fillMaxSize()
            .background(DecoGround)
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { pull = (pull + it).coerceIn(-threshold * 2, 0f) },
                onDragStopped = { velocity ->
                    val opens = pull < -threshold || (pull < -threshold / 4 && velocity < -1400f)
                    pull = 0f
                    if (opens) onOpenYearbook()
                }
            )
            .testTag("today_screen")
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .graphicsLayer { translationY = pull * 0.5f }
        ) {
            if (edition == null) {
                if (!uiState.isLoading) {
                    TodayEmpty(
                        needsAccess = uiState.mediaAccessLevel == MediaAccessLevel.NONE,
                        onRequestMediaPermission = onRequestMediaPermission
                    )
                }
            } else {
                val scope = rememberCoroutineScope()
                val motion = LocalMotion.current
                val pagerState = rememberPagerState { edition.photos.size }
                val current = edition.photos[pagerState.currentPage.coerceIn(edition.photos.indices)]
                val fullBleed = current.fillsPortraitPage()
                LightStatusBarIcons(enabled = fullBleed)

                fun open(photo: PhotoItemEntity) {
                    if (edition.kind == TodayEditionKind.ON_THIS_DAY) onOpenMemory(photo)
                    else onOpenMonth(photo.year, photo.month)
                }

                HorizontalPager(
                    state = pagerState,
                    key = { edition.photos[it].id },
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val photo = edition.photos[page]
                    TodayPlate(photo = photo, onClick = { open(photo) })
                }
                TodayCaption(
                    title = todayTitle(edition.kind, current, today),
                    detail = todayDetail(current),
                    ink = if (fullBleed) OnPhoto else DecoInkOnGround,
                    modifier = Modifier.align(Alignment.BottomStart)
                ) {
                    if (edition.photos.size > 1) {
                        YearRow(
                            years = edition.photos.map { it.year },
                            selectedIndex = pagerState.currentPage,
                            ink = if (fullBleed) OnPhoto else DecoInkOnGround,
                            onSelect = { index ->
                                scope.launch {
                                    if (motion.reduced) pagerState.scrollToPage(index)
                                    else pagerState.animateScrollToPage(index)
                                }
                            }
                        )
                    }
                }
            }
        }
        YearbookLip(
            year = photos.maxOfOrNull { it.year } ?: today.year,
            isThisYear = (photos.maxOfOrNull { it.year } ?: today.year) == today.year,
            onClick = onOpenYearbook
        )
    }
}

private fun PhotoItemEntity.fillsPortraitPage(): Boolean =
    widthPx > 0 && heightPx > 0 && widthPx.toFloat() / heightPx <= 0.85f

/** Portraits fill the page; anything wider is shown whole so nobody at the edge is cut away. */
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
                Modifier
                    .fillMaxSize()
                    .background(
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
            modifier = Modifier.fillMaxSize().statusBarsPadding().padding(bottom = 190.dp)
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
    years: @Composable () -> Unit
) {
    Column(modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 12.dp)) {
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
            modifier = Modifier.padding(top = 6.dp, bottom = 8.dp)
        )
        years()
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
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(index) })
                    .padding(end = 14.dp)
                    .testTag("today_year_$year")
            ) {
                Text(
                    text = year.toString(),
                    fontFamily = DecoDataFontFamily,
                    fontSize = 13.sp,
                    color = if (selected) ink else ink.copy(alpha = 0.72f),
                    modifier = Modifier
                        .drawBehind {
                            if (selected) {
                                drawLine(
                                    color = ink,
                                    start = Offset(0f, size.height),
                                    end = Offset(size.width, size.height),
                                    strokeWidth = 1.5.dp.toPx()
                                )
                            }
                        }
                        .padding(vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun YearbookLip(year: Int, isThisYear: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(DecoGround)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("today_open_yearbook")
            .navigationBarsPadding()
            .padding(bottom = LocalFloatingDockInset.current)
            .heightIn(min = 56.dp)
            .padding(horizontal = 24.dp)
    ) {
        Text(
            text = year.toString(),
            fontFamily = EditorialSerifFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 26.sp,
            color = DecoInkOnGround
        )
        Text(
            text = stringResource(if (isThisYear) R.string.today_open_this_year else R.string.today_open_yearbook),
            style = DecoType.Reading,
            color = DecoInkOnGround.copy(alpha = 0.72f)
        )
    }
}

@Composable
private fun TodayEmpty(needsAccess: Boolean, onRequestMediaPermission: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp).testTag("today_empty")
    ) {
        Text(
            stringResource(if (needsAccess) R.string.today_empty_access_title else R.string.today_empty_title),
            fontFamily = DecoDisplayFontFamily,
            fontSize = 32.sp,
            lineHeight = 42.sp,
            color = DecoInkOnGround
        )
        Text(
            stringResource(if (needsAccess) R.string.today_empty_access_detail else R.string.today_empty_detail),
            style = DecoType.Reading,
            color = DecoInkOnGround.copy(alpha = 0.76f),
            modifier = Modifier.padding(top = 10.dp)
        )
        if (needsAccess) {
            TextButton(
                onClick = onRequestMediaPermission,
                modifier = Modifier.padding(top = 12.dp).heightIn(min = 48.dp).testTag("today_grant_media")
            ) {
                Text(stringResource(R.string.action_grant_media), style = DecoType.Action, color = DecoInkOnGround)
            }
        }
    }
}

@Composable
private fun LightStatusBarIcons(enabled: Boolean) {
    val view = LocalView.current
    val isDark = LocalIsDarkTheme.current
    DisposableEffect(view, enabled, isDark) {
        val controller = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = !enabled && !isDark
        onDispose { controller?.isAppearanceLightStatusBars = !isDark }
    }
}

@Composable
private fun todayTitle(kind: TodayEditionKind, photo: PhotoItemEntity, today: CalendarDay): String {
    val yearsAgo = chineseYearCount(today.year - photo.year, stringResource(R.string.today_numerals))
    return when (kind) {
        TodayEditionKind.ON_THIS_DAY -> stringResource(R.string.today_title_day, yearsAgo)
        TodayEditionKind.SAME_WEEK -> stringResource(R.string.today_title_week, yearsAgo)
        TodayEditionKind.SAME_MONTH -> stringResource(R.string.today_title_month, yearsAgo)
        TodayEditionKind.LATEST -> stringResource(R.string.today_title_latest)
    }
}

@Composable
private fun todayDetail(photo: PhotoItemEntity): String {
    val place = photo.locationName?.trim().orEmpty()
    return if (place.isEmpty()) stringResource(R.string.today_detail_date, photo.year, photo.month, photo.day)
    else stringResource(R.string.today_detail_place, photo.year, photo.month, photo.day, place)
}

/** [numerals] is indexed 0..10 with the counting form of two at the end. */
internal fun chineseYearCount(value: Int, numerals: String): String = when {
    value == 2 -> numerals[11].toString()
    value in 0..10 -> numerals[value].toString()
    value in 11..19 -> "${numerals[10]}${numerals[value - 10]}"
    value in 20..99 -> "${numerals[value / 10]}${numerals[10]}" +
        if (value % 10 == 0) "" else numerals[value % 10].toString()
    else -> value.toString()
}
