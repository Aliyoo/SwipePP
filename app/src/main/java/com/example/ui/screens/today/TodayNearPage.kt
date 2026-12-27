package com.example.ui.screens.today

import android.content.res.Resources
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.sensor.rememberHapticEngine
import com.example.ui.CalendarDay
import com.example.ui.TodayEdition
import com.example.ui.TodayEditionKind
import com.example.ui.TodayPick
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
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
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoThemeScrim
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val OnPhoto = Color(0xFFF8F5EE)
private val DayOffsets = -3..3

internal fun PhotoItemEntity.fillsPortraitPage(): Boolean =
    widthPx > 0 && heightPx > 0 && widthPx.toFloat() / heightPx <= 0.85f

private fun orderedDayPool(pick: TodayPick, offset: Int): List<PhotoItemEntity> {
    val raw = pick.days[offset].orEmpty()
        .ifEmpty { pick.days[pick.defaultOffset].orEmpty() }
        .ifEmpty { pick.days.values.flatten() }
    val lead = pick.photoAt(offset)
    return listOf(lead) + raw.filterNot { it.id == lead.id }
}

private fun resolveActiveDayPhoto(
    pick: TodayPick,
    offset: Int,
    selectedPhotoInDayMap: Map<String, Long>
): Pair<List<PhotoItemEntity>, PhotoItemEntity> {
    val pool = orderedDayPool(pick, offset)
    val wantedId = selectedPhotoInDayMap["${pick.year}:$offset"]
    val active = wantedId?.let { id -> pool.firstOrNull { it.id == id } } ?: pool.first()
    return pool to active
}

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
    selectedPhotoInDayMap: Map<String, Long> = emptyMap(),
    onSelectPhotoInDay: (Int, Int, Long) -> Unit = { _, _, _ -> },
    onToggleFavorite: ((PhotoItemEntity, Boolean) -> Unit)? = null,
    focusYear: Int? = null,
    onFocusYearApplied: (Int) -> Unit = {},
    onOpenCuratedPhotos: (List<PhotoItemEntity>, PhotoItemEntity) -> Unit = { _, photo -> onOpenMemory(photo) },
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(pageCount = { edition.picks.size })
    val scope = rememberCoroutineScope()
    val haptic = rememberHapticEngine()
    val resources = LocalContext.current.resources
    val density = LocalDensity.current
    val reducedMotion = LocalMotion.current.reduced
    var captionHeightPx by remember { mutableIntStateOf(0) }
    var heartPulseToken by remember { mutableIntStateOf(0) }
    var heartPulseVisible by remember { mutableStateOf(false) }

    LaunchedEffect(heartPulseToken) {
        if (heartPulseToken > 0) {
            heartPulseVisible = true
            delay(680L)
            heartPulseVisible = false
        }
    }

    val landscapeBottomClearance = if (captionHeightPx > 0) {
        with(density) { captionHeightPx.toDp() } + 10.dp
    } else {
        176.dp
    }

    LaunchedEffect(focusYear, edition.picks) {
        val year = focusYear ?: return@LaunchedEffect
        val targetIndex = edition.picks.indexOfFirst { it.year == year }.takeIf { it >= 0 }
            ?: return@LaunchedEffect
        if (pagerState.currentPage != targetIndex) {
            if (reducedMotion) pagerState.scrollToPage(targetIndex)
            else pagerState.animateScrollToPage(targetIndex)
        }
        onFocusYearApplied(year)
    }

    val pickIndex = pagerState.currentPage.coerceIn(edition.picks.indices)
    val pick = edition.picks[pickIndex]
    val offset = offsetMap[pick.year] ?: pick.defaultOffset
    val (dayPool, photo) = remember(pick, offset, selectedPhotoInDayMap) {
        resolveActiveDayPhoto(pick, offset, selectedPhotoInDayMap)
    }
    val fullBleed = photo.fillsPortraitPage()
    val captionInk by animateColorAsState(
        targetValue = if (fullBleed) OnPhoto else DecoInkOnGround,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 220),
        label = "today_near_caption_ink"
    )
    val captionGold by animateColorAsState(
        targetValue = if (fullBleed) DecoGoldOnPhoto else DecoGold,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 220),
        label = "today_near_caption_gold"
    )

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
                val pageOffset = offsetMap[pagePick.year] ?: pagePick.defaultOffset
                val (pagePool, pagePhoto) = remember(pagePick, pageOffset, selectedPhotoInDayMap) {
                    resolveActiveDayPhoto(pagePick, pageOffset, selectedPhotoInDayMap)
                }
                val plateIndex = pagePool.indexOfFirst { it.id == pagePhoto.id }.coerceAtLeast(0) + 1
                Crossfade(
                    targetState = pagePhoto,
                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 220),
                    label = "today_near_plate_crossfade"
                ) { activePlatePhoto ->
                    TodayPlate(
                        photo = activePlatePhoto,
                        plateNumber = plateIndex,
                        bottomClearance = landscapeBottomClearance,
                        onClick = {
                            openNearPhoto(
                                kind = edition.kind,
                                dayPool = pagePool,
                                offset = pageOffset,
                                photo = activePlatePhoto,
                                onOpenMemory = onOpenMemory,
                                onOpenCuratedPhotos = onOpenCuratedPhotos
                            )
                        },
                        onDoubleTapFavorite = onToggleFavorite?.let { toggle ->
                            {
                                haptic.swipeKeepConfirm()
                                val targetFavorite = !activePlatePhoto.isFavorite
                                toggle(activePlatePhoto, targetFavorite)
                                if (targetFavorite) heartPulseToken += 1
                            }
                        }
                    )
                }
            }

            // Transient Art Deco seal pulse on double-tap favorite
            androidx.compose.animation.AnimatedVisibility(
                visible = heartPulseVisible,
                enter = if (reducedMotion) fadeIn(tween(120)) else scaleIn(
                    initialScale = 0.72f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                ) + fadeIn(tween(140)),
                exit = fadeOut(tween(220)) + scaleOut(targetScale = 1.08f, animationSpec = tween(220)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(DecoVerm.copy(alpha = 0.92f))
                        .border(1.dp, DecoGoldOnPhoto.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                ) {
                    DecoIcon(
                        kind = DecoIconKind.FAVORITE,
                        color = DecoPaperCream,
                        selected = true,
                        iconSize = 32.dp
                    )
                }
            }

            TodayCaption(
                title = todayNearTitle(resources, edition.kind, pick.year, offset, today, photo),
                detail = todayDetail(photo),
                detailCount = dayPool.size,
                ink = captionInk,
                gold = captionGold,
                overPhoto = fullBleed,
                photo = photo,
                onOpenMonth = { onOpenMonth(photo.year, photo.month) },
                onToggleFavorite = onToggleFavorite?.let { toggle ->
                    {
                        haptic.swipeKeepConfirm()
                        toggle(photo, !photo.isFavorite)
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .onSizeChanged { captionHeightPx = it.height },
                beforeTitle = {
                    if (edition.picks.size > 1) {
                        YearTicks(
                            years = edition.picks.map { it.year },
                            selectedIndex = pickIndex,
                            ink = captionInk,
                            gold = captionGold,
                            overPhoto = fullBleed,
                            onSelectYear = { targetIdx ->
                                haptic.bookshelfDetent()
                                scope.launch {
                                    if (reducedMotion) pagerState.scrollToPage(targetIdx)
                                    else pagerState.animateScrollToPage(targetIdx)
                                }
                            }
                        )
                    }
                }
            ) {
                if (dayPool.size > 1) {
                    SameDayFilmstrip(
                        pool = dayPool,
                        activePhotoId = photo.id,
                        ink = captionInk,
                        gold = captionGold,
                        overPhoto = fullBleed,
                        onSelectPhoto = { chosen ->
                            haptic.bookshelfDetent()
                            onSelectPhotoInDay(pick.year, offset, chosen.id)
                        }
                    )
                }
                if (edition.kind == TodayEditionKind.NEAR_DAYS) {
                    DayRuler(
                        pick = pick,
                        today = today,
                        selectedOffset = offset,
                        ink = captionInk,
                        gold = captionGold,
                        enabled = true,
                        onSelect = { targetOffset ->
                            haptic.bookshelfDetent()
                            onSelectOffset(pick.year, targetOffset)
                        }
                    )
                }
            }
        }
        IssueLip(nextTitle, onNext)
    }
}

private fun openNearPhoto(
    kind: TodayEditionKind,
    dayPool: List<PhotoItemEntity>,
    offset: Int,
    photo: PhotoItemEntity,
    onOpenMemory: (PhotoItemEntity) -> Unit,
    onOpenCuratedPhotos: (List<PhotoItemEntity>, PhotoItemEntity) -> Unit
) {
    if (kind == TodayEditionKind.NEAR_DAYS && offset == 0 && dayPool.size <= 1) {
        onOpenMemory(photo)
    } else if (kind == TodayEditionKind.NEAR_DAYS && offset == 0) {
        onOpenMemory(photo)
    } else {
        onOpenCuratedPhotos(dayPool.ifEmpty { listOf(photo) }, photo)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TodayPlate(
    photo: PhotoItemEntity,
    plateNumber: Int,
    bottomClearance: Dp,
    onClick: () -> Unit,
    onDoubleTapFavorite: (() -> Unit)?
) {
    val description = formatEditorialPhotoTitle(photo)
    val scrim = DecoThemeScrim
    val isDark = LocalIsDarkTheme.current
    val openClickLabel = stringResource(R.string.today_open_photo)
    val interactionModifier = if (onDoubleTapFavorite != null) {
        Modifier.combinedClickable(
            onClickLabel = openClickLabel,
            role = Role.Button,
            onClick = onClick,
            onDoubleClick = onDoubleTapFavorite
        )
    } else {
        Modifier.clickable(
            onClickLabel = openClickLabel,
            role = Role.Button,
            onClick = onClick
        )
    }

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
                modifier = Modifier.fillMaxSize().then(interactionModifier).testTag("today_photo")
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to scrim.copy(alpha = 0.44f),
                        0.16f to Color.Transparent,
                        0.45f to Color.Transparent,
                        0.76f to scrim.copy(alpha = 0.66f),
                        1f to scrim.copy(alpha = 0.90f)
                    )
                )
            )
        }
    } else {
        // Gallery Museum-Mounted Archival Plate for landscape & square photography
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 58.dp, start = 18.dp, end = 18.dp, bottom = bottomClearance)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                Box(
                    Modifier
                        .width(18.dp)
                        .height(0.75.dp)
                        .background(DecoGold.copy(alpha = 0.45f))
                )
                Text(
                    text = stringResource(R.string.today_plate_edition, plateNumber, photo.year),
                    fontFamily = DecoDataFontFamily,
                    fontSize = 10.sp,
                    letterSpacing = 1.6.sp,
                    color = DecoGold.copy(alpha = 0.85f)
                )
                Box(
                    Modifier
                        .width(18.dp)
                        .height(0.75.dp)
                        .background(DecoGold.copy(alpha = 0.45f))
                )
            }
            BoxWithConstraints(
                contentAlignment = Alignment.Center,
                modifier = Modifier.weight(1f, fill = false).fillMaxWidth()
            ) {
                val aspect = if (photo.widthPx > 0 && photo.heightPx > 0) {
                    (photo.widthPx.toFloat() / photo.heightPx.toFloat()).coerceIn(0.55f, 3.0f)
                } else {
                    4f / 3f
                }
                val matPad = 8.dp
                val innerMaxW = (maxWidth - matPad * 2).coerceAtLeast(1.dp)
                val innerMaxH = (maxHeight - matPad * 2).coerceAtLeast(1.dp)
                val photoHeight = minOf(innerMaxH, innerMaxW / aspect).coerceAtLeast(1.dp)
                val photoWidth = (photoHeight * aspect).coerceAtMost(innerMaxW).coerceAtLeast(1.dp)
                val outerShape = RoundedCornerShape(3.dp)
                val innerShape = RoundedCornerShape(1.5.dp)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .shadow(
                            elevation = if (isDark) 10.dp else 6.dp,
                            shape = outerShape,
                            ambientColor = scrim.copy(alpha = 0.35f),
                            spotColor = scrim.copy(alpha = 0.42f)
                        )
                        .clip(outerShape)
                        .background(DecoMat)
                        .border(0.75.dp, DecoGold.copy(alpha = 0.36f), outerShape)
                        .padding(matPad)
                        .then(interactionModifier)
                        .testTag("today_photo")
                ) {
                    Box(
                        modifier = Modifier
                            .width(photoWidth)
                            .height(photoHeight)
                            .clip(innerShape)
                            .border(0.5.dp, DecoInkOnGround.copy(alpha = 0.16f), innerShape)
                    ) {
                        PhotoArtwork(
                            photo = photo,
                            contentDescription = description,
                            contentScale = ContentScale.Fit,
                            showFormatBadge = false,
                            showVideoBadge = false,
                            downsampleTier = ImageDownsampleTier.LIGHTBOX_FULL,
                            containerColor = Color.Transparent,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayCaption(
    title: String,
    detail: String,
    detailCount: Int,
    ink: Color,
    gold: Color,
    overPhoto: Boolean,
    photo: PhotoItemEntity,
    onOpenMonth: () -> Unit,
    onToggleFavorite: (() -> Unit)?,
    modifier: Modifier = Modifier,
    beforeTitle: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    Column(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 6.dp)) {
        beforeTitle()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = title,
                fontFamily = DecoDisplayFontFamily,
                fontSize = 34.sp,
                lineHeight = 42.sp,
                letterSpacing = 0.8.sp,
                color = ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
                    .testTag("today_title")
            )
            if (onToggleFavorite != null) {
                TodayFavoriteSealButton(
                    isFavorite = photo.isFavorite,
                    ink = ink,
                    gold = gold,
                    overPhoto = overPhoto,
                    onClick = onToggleFavorite
                )
            }
        }
        DetailLine(
            detail = detail,
            count = detailCount,
            ink = ink,
            gold = gold,
            year = photo.year,
            month = photo.month,
            onOpenMonth = onOpenMonth
        )
        content()
    }
}

@Composable
private fun TodayFavoriteSealButton(
    isFavorite: Boolean,
    ink: Color,
    gold: Color,
    overPhoto: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalMotion.current.reduced
    val scale by animateFloatAsState(
        targetValue = if (isFavorite) 1.04f else 1f,
        animationSpec = if (reducedMotion) tween(0) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "today_favorite_scale"
    )
    val sealShape = RoundedCornerShape(3.dp)
    val plateColor = when {
        isFavorite -> DecoVerm
        overPhoto -> DecoThemeScrim.copy(alpha = 0.44f)
        else -> DecoMat.copy(alpha = 0.90f)
    }
    val borderColor = if (isFavorite) DecoGoldOnPhoto.copy(alpha = 0.72f) else gold.copy(alpha = 0.48f)
    val iconColor = if (isFavorite) DecoPaperCream else ink
    val description = stringResource(if (isFavorite) R.string.today_unfavorite_cd else R.string.today_favorite_cd)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = description
                selected = isFavorite
            }
            .testTag("today_near_favorite")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(sealShape)
                .background(plateColor)
                .border(0.85.dp, borderColor, sealShape)
        ) {
            DecoIcon(
                kind = DecoIconKind.FAVORITE,
                color = iconColor,
                selected = isFavorite,
                iconSize = 18.dp
            )
        }
    }
}

@Composable
private fun YearTicks(
    years: List<Int>,
    selectedIndex: Int,
    ink: Color,
    gold: Color,
    overPhoto: Boolean,
    onSelectYear: (Int) -> Unit
) {
    val description = stringResource(
        R.string.today_year_position_cd,
        years[selectedIndex],
        selectedIndex + 1,
        years.size
    )
    val pillShape = RoundedCornerShape(3.dp)
    val activeBackdrop = if (overPhoto) DecoThemeScrim.copy(alpha = 0.50f) else DecoMat.copy(alpha = 0.90f)
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .selectableGroup()
            .semantics { contentDescription = description }
            .testTag("today_year_ticks")
    ) {
        years.forEachIndexed { index, year ->
            val isSelected = index == selectedIndex
            val yearCd = stringResource(R.string.today_year_select_cd, year)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .selectable(
                        selected = isSelected,
                        role = Role.Tab,
                        onClick = { onSelectYear(index) }
                    )
                    .semantics { contentDescription = yearCd }
                    .testTag("today_year_chip_$year")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(pillShape)
                        .then(
                            if (isSelected) {
                                Modifier
                                    .background(activeBackdrop)
                                    .border(0.75.dp, gold.copy(alpha = 0.55f), pillShape)
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = year.toString(),
                        fontFamily = DecoDataFontFamily,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) gold else ink.copy(alpha = 0.62f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SameDayFilmstrip(
    pool: List<PhotoItemEntity>,
    activePhotoId: Long,
    ink: Color,
    gold: Color,
    overPhoto: Boolean,
    onSelectPhoto: (PhotoItemEntity) -> Unit
) {
    val activeIdx = pool.indexOfFirst { it.id == activePhotoId }.coerceAtLeast(0)
    val thumbShape = RoundedCornerShape(2.5.dp)
    val counterBackdrop = if (overPhoto) DecoThemeScrim.copy(alpha = 0.44f) else DecoMat.copy(alpha = 0.85f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("today_same_day_strip")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
        ) {
            pool.take(12).forEachIndexed { idx, item ->
                val isCurrent = item.id == activePhotoId
                val cd = stringResource(R.string.today_same_day_thumb_cd, idx + 1)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(48.dp)
                        .clickable(role = Role.Button, onClick = { onSelectPhoto(item) })
                        .semantics {
                            contentDescription = cd
                            selected = isCurrent
                        }
                        .testTag("today_same_day_thumb_${item.id}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isCurrent) 38.dp else 32.dp)
                            .clip(thumbShape)
                            .border(
                                width = if (isCurrent) 1.75.dp else 0.75.dp,
                                color = if (isCurrent) gold else ink.copy(alpha = 0.32f),
                                shape = thumbShape
                            )
                    ) {
                        PhotoArtwork(
                            photo = item,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            showFormatBadge = false,
                            showVideoBadge = false,
                            downsampleTier = ImageDownsampleTier.GRID_THUMB,
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                alpha = if (isCurrent) 1f else 0.74f
                            }
                        )
                        if (item.isFavorite) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(2.dp)
                                    .size(6.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(DecoVerm)
                            )
                        }
                    }
                }
            }
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(3.dp))
                .background(counterBackdrop)
                .border(0.75.dp, gold.copy(alpha = 0.36f), RoundedCornerShape(3.dp))
                .padding(horizontal = 7.dp, vertical = 3.dp)
                .testTag("today_same_day_counter")
        ) {
            Text(
                text = stringResource(R.string.today_same_day_counter, activeIdx + 1, pool.size),
                fontFamily = DecoDataFontFamily,
                fontSize = 11.sp,
                color = ink.copy(alpha = 0.90f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailLine(
    detail: String,
    count: Int,
    ink: Color,
    gold: Color,
    year: Int,
    month: Int,
    onOpenMonth: () -> Unit
) {
    val displayedDetail = if (count > 1) {
        stringResource(R.string.today_detail_before_count, detail)
    } else {
        detail
    }
    val openMonthLabel = stringResource(R.string.today_open_month_cd, year, month)
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(
                role = Role.Button,
                onClickLabel = openMonthLabel,
                onClick = onOpenMonth
            )
            .testTag("today_detail_month_link")
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        ) {
            Text(
                text = displayedDetail,
                style = DecoType.Reading.copy(fontSize = 15.sp, lineHeight = 22.sp),
                color = ink.copy(alpha = 0.88f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (count > 1) {
                Text(
                    text = stringResource(R.string.today_detail_count, count),
                    style = DecoType.Reading.copy(fontSize = 15.sp, lineHeight = 22.sp),
                    color = ink.copy(alpha = 0.88f),
                    maxLines = 1,
                    softWrap = false
                )
            }
            Text(
                text = " ›",
                style = DecoType.Reading.copy(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
                color = gold,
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
    Column(Modifier.fillMaxWidth().padding(top = 2.dp)) {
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
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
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
    CalendarDay.fromEpochDay(CalendarDay(year, today.month, today.day).epochDay() + offset.toLong()).day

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
            -3, 3 -> if (photo.year != pickYear) {
                resources.getString(R.string.today_title_full_date, photo.year, photo.month, photo.day)
            } else {
                resources.getString(R.string.today_title_date, yearsAgo, photo.month, photo.day)
            }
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
