package com.example.ui.screens.today

import android.content.res.Resources
import androidx.compose.animation.Crossfade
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.sensor.rememberHapticEngine
import com.example.ui.CalendarDay
import com.example.ui.LocalFloatingDockInset
import com.example.ui.TodayEdition
import com.example.ui.TodayEditionKind
import com.example.ui.TodayPick
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoIconControl
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.PhotoMat
import com.example.ui.components.PhotoMatStyle
import com.example.ui.components.formatEditorialPhotoTitle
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
import com.example.ui.theme.LocalMotion
import kotlin.math.absoluteValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val OnPhoto = Color(0xFFF8F5EE)
private val DayOffsets = -3..3

/**
 * Only genuinely ultra-wide panoramas (> 2.2:1) preserve their full horizontal sweep over an
 * ambient darkroom mat wash; all normal portrait, square, landscape, and EXIF-rotated photos
 * render edge-to-edge full-bleed with center crop for a unified magazine poster rhythm.
 */
internal fun PhotoItemEntity.isUltraWidePanorama(): Boolean =
    widthPx > 0 && heightPx > 0 && widthPx.toFloat() / heightPx > 2.2f

internal fun PhotoItemEntity.fillsPortraitPage(): Boolean = !isUltraWidePanorama()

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

@OptIn(ExperimentalMaterial3Api::class)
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
    selectedPhotoInDayMap: Map<String, Long> = emptyMap(),
    onSelectPhotoInDay: (Int, Int, Long) -> Unit = { _, _, _ -> },
    onToggleFavorite: ((PhotoItemEntity, Boolean) -> Unit)? = null,
    focusYear: Int? = null,
    onFocusYearApplied: (Int) -> Unit = {},
    onOpenCuratedPhotos: (List<PhotoItemEntity>, PhotoItemEntity) -> Unit = { _, photo -> onOpenMemory(photo) },
    dateIndexOpen: Boolean = false,
    onDismissDateIndex: () -> Unit = {},
    zenMode: Boolean = false,
    onToggleZenMode: () -> Unit = {},
    nextTitle: String? = null,
    onNext: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(pageCount = { edition.picks.size })
    val scope = rememberCoroutineScope()
    val haptic = rememberHapticEngine()
    val resources = LocalContext.current.resources
    val reducedMotion = LocalMotion.current.reduced
    var heartPulseToken by remember { mutableIntStateOf(0) }
    var heartPulseVisible by remember { mutableStateOf(false) }

    LaunchedEffect(heartPulseToken) {
        if (heartPulseToken > 0) {
            heartPulseVisible = true
            delay(680L)
            heartPulseVisible = false
        }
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
    val chronoPlates = remember(edition.picks) {
        buildList {
            edition.picks.forEachIndexed { yearIdx, candidatePick ->
                var firstInYear = true
                candidatePick.days.keys.sorted().forEach { candidateOffset ->
                    orderedDayPool(candidatePick, candidateOffset).forEach { candidatePhoto ->
                        add(
                            ChronoPlate(
                                yearIndex = yearIdx,
                                year = candidatePick.year,
                                offset = candidateOffset,
                                photo = candidatePhoto,
                                isYearBoundary = firstInYear
                            )
                        )
                        firstInYear = false
                    }
                }
            }
        }
    }
    val showChronoDial = remember(chronoPlates) {
        chronoPlates.map { it.year to it.offset }.distinct().size > 1
    }
    val activeChronoIndex = remember(chronoPlates, pick.year, offset, photo.id) {
        chronoPlates.indexOfFirst {
            it.year == pick.year && it.offset == offset && it.photo.id == photo.id
        }.coerceAtLeast(0)
    }

    fun selectNextPhotoInDay() {
        if (dayPool.size < 2) return
        val currentIndex = dayPool.indexOfFirst { it.id == photo.id }.coerceAtLeast(0)
        val nextPhoto = dayPool[(currentIndex + 1) % dayPool.size]
        haptic.bookshelfDetent()
        onSelectPhotoInDay(pick.year, offset, nextPhoto.id)
    }

    fun scrubToChronoPlate(target: ChronoPlate) {
        haptic.bookshelfDetent()
        onSelectOffset(target.year, target.offset)
        onSelectPhotoInDay(target.year, target.offset, target.photo.id)
        if (target.yearIndex != pagerState.currentPage) {
            scope.launch { pagerState.scrollToPage(target.yearIndex) }
        }
    }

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
                val parallaxModifier = Modifier.graphicsLayer {
                    if (!reducedMotion) {
                        val distance = pagerState.getOffsetDistanceInPages(index).coerceIn(-1f, 1f)
                        translationX = -distance * size.width * 0.14f
                        val scale = 1f - 0.04f * distance.absoluteValue
                        scaleX = scale
                        scaleY = scale
                    }
                }
                Crossfade(
                    targetState = pagePhoto,
                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 220),
                    label = "today_near_plate_crossfade",
                    modifier = Modifier.fillMaxSize()
                ) { activePlatePhoto ->
                    TodayPlate(
                        photo = activePlatePhoto,
                        zenMode = zenMode,
                        onClick = {
                            if (zenMode) {
                                onToggleZenMode()
                            } else {
                                openNearPhoto(
                                    kind = edition.kind,
                                    dayPool = pagePool,
                                    offset = pageOffset,
                                    photo = activePlatePhoto,
                                    onOpenMemory = onOpenMemory,
                                    onOpenCuratedPhotos = onOpenCuratedPhotos
                                )
                            }
                        },
                        onLongClick = {
                            haptic.bookshelfDetent()
                            onToggleZenMode()
                        },
                        onDoubleTapFavorite = onToggleFavorite?.let { toggle ->
                            {
                                haptic.swipeKeepConfirm()
                                val targetFavorite = !activePlatePhoto.isFavorite
                                toggle(activePlatePhoto, targetFavorite)
                                if (targetFavorite) heartPulseToken += 1
                            }
                        },
                        imageModifier = parallaxModifier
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

            androidx.compose.animation.AnimatedVisibility(
                visible = !zenMode,
                enter = fadeIn(tween(if (reducedMotion) 0 else 220)) +
                    slideInVertically(tween(if (reducedMotion) 0 else 240)) { it / 4 },
                exit = fadeOut(tween(if (reducedMotion) 0 else 180)) +
                    slideOutVertically(tween(if (reducedMotion) 0 else 200)) { it / 4 },
                modifier = Modifier.align(Alignment.BottomStart)
            ) {
                TodayCaption(
                    title = todayNearTitle(resources, edition.kind, pick.year, offset, today, photo),
                    detail = todayDetail(photo),
                    dayPool = dayPool,
                    chronoPlates = if (showChronoDial) chronoPlates else emptyList(),
                    activeChronoIndex = activeChronoIndex,
                    ink = OnPhoto,
                    gold = DecoGoldOnPhoto,
                    photo = photo,
                    onOpenMonth = { onOpenMonth(photo.year, photo.month) },
                    onSelectPhotoInDay = { chosen ->
                        haptic.bookshelfDetent()
                        onSelectPhotoInDay(pick.year, offset, chosen.id)
                    },
                    onScrubToPlate = ::scrubToChronoPlate,
                    onToggleFavorite = onToggleFavorite?.let { toggle ->
                        {
                            haptic.swipeKeepConfirm()
                            val targetFavorite = !photo.isFavorite
                            toggle(photo, targetFavorite)
                            if (targetFavorite) heartPulseToken += 1
                        }
                    },
                    nextTitle = nextTitle,
                    onNext = onNext
                )
            }
        }
    }

    if (dateIndexOpen && isVisible) {
        ModalBottomSheet(
            onDismissRequest = onDismissDateIndex,
            containerColor = DecoGround,
            contentColor = DecoInkOnGround,
            modifier = Modifier.testTag("today_date_index_sheet")
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.today_date_index_title),
                        fontFamily = DecoDisplayFontFamily,
                        fontSize = 24.sp,
                        color = DecoInkOnGround,
                        modifier = Modifier.weight(1f).testTag("today_date_index_title")
                    )
                    DecoIconControl(
                        kind = DecoIconKind.CLOSE,
                        contentDescription = stringResource(R.string.cd_close_sheet),
                        tint = DecoInkOnGround,
                        onClick = onDismissDateIndex,
                        iconSize = 18.dp
                    )
                }
                if (edition.picks.size > 1) {
                    YearTicks(
                        years = edition.picks.map { it.year },
                        selectedIndex = pickIndex,
                        ink = DecoInkOnGround,
                        gold = DecoGold,
                        overPhoto = false,
                        onSelectYear = { targetIdx ->
                            haptic.bookshelfDetent()
                            scope.launch {
                                if (reducedMotion) pagerState.scrollToPage(targetIdx)
                                else pagerState.animateScrollToPage(targetIdx)
                            }
                        }
                    )
                }
                if (edition.kind == TodayEditionKind.NEAR_DAYS) {
                    DayRuler(
                        pick = pick,
                        today = today,
                        selectedOffset = offset,
                        ink = DecoInkOnGround,
                        gold = DecoGold,
                        enabled = true,
                        onSelect = { targetOffset ->
                            haptic.bookshelfDetent()
                            onSelectOffset(pick.year, targetOffset)
                        }
                    )
                }
                if (dayPool.size > 1) {
                    SameDayFilmstrip(
                        pool = dayPool,
                        activePhotoId = photo.id,
                        ink = DecoInkOnGround,
                        gold = DecoGold,
                        overPhoto = false,
                        onNextPhoto = { selectNextPhotoInDay() },
                        onSelectPhoto = { chosen ->
                            haptic.bookshelfDetent()
                            onSelectPhotoInDay(pick.year, offset, chosen.id)
                        }
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(DecoInkOnGround)
                        .clickable(role = Role.Button, onClick = onDismissDateIndex)
                        .testTag("today_date_index_done")
                ) {
                    Text(
                        text = stringResource(R.string.today_date_index_done),
                        style = DecoType.Action,
                        color = DecoGround
                    )
                }
            }
        }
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
    if (kind == TodayEditionKind.NEAR_DAYS && offset == 0) {
        onOpenMemory(photo)
    } else {
        onOpenCuratedPhotos(dayPool.ifEmpty { listOf(photo) }, photo)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TodayPlate(
    photo: PhotoItemEntity,
    zenMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDoubleTapFavorite: (() -> Unit)?,
    imageModifier: Modifier = Modifier
) {
    val description = formatEditorialPhotoTitle(photo)
    val scrim = DecoThemeScrim
    val reducedMotion = LocalMotion.current.reduced
    val openClickLabel = stringResource(if (zenMode) R.string.today_zen_exit_cd else R.string.today_open_photo)
    val scrimAlpha by animateFloatAsState(
        targetValue = if (zenMode) 0f else 1f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 240),
        label = "today_zen_scrim_alpha"
    )
    val interactionModifier = Modifier.combinedClickable(
        onClickLabel = openClickLabel,
        role = Role.Button,
        onClick = onClick,
        onLongClick = onLongClick,
        onDoubleClick = onDoubleTapFavorite
    )

    Box(Modifier.fillMaxSize().background(scrim)) {
        if (photo.isUltraWidePanorama()) {
            // Ultra-wide panorama: preserve full sweep over matching darkroom mist wash
            PhotoMat(
                photo = photo,
                style = PhotoMatStyle.DARKROOM_MIST,
                alwaysRender = true,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(top = if (zenMode) 12.dp else 56.dp, bottom = if (zenMode) 12.dp else 196.dp)
                    .then(interactionModifier)
                    .testTag("today_photo")
            ) {
                PhotoArtwork(
                    photo = photo,
                    contentDescription = description,
                    contentScale = ContentScale.FillWidth,
                    showFormatBadge = false,
                    showVideoBadge = false,
                    downsampleTier = ImageDownsampleTier.LIGHTBOX_FULL,
                    containerColor = Color.Transparent,
                    modifier = Modifier.fillMaxWidth().then(imageModifier)
                )
            }
        } else {
            // Unified full-bleed poster for portrait, square, standard landscape & EXIF-rotated photos
            PhotoArtwork(
                photo = photo,
                contentDescription = description,
                contentScale = ContentScale.Crop,
                showFormatBadge = false,
                showVideoBadge = false,
                downsampleTier = ImageDownsampleTier.LIGHTBOX_FULL,
                containerColor = DecoGround,
                modifier = Modifier.fillMaxSize().then(imageModifier).then(interactionModifier).testTag("today_photo")
            )
        }
        // Adaptive editorial top & bottom scrim — melts completely away in Zen Mode
        if (scrimAlpha > 0.01f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = scrimAlpha }
                    .background(
                        Brush.verticalGradient(
                            0f to scrim.copy(alpha = 0.46f),
                            0.17f to Color.Transparent,
                            0.42f to Color.Transparent,
                            0.70f to scrim.copy(alpha = 0.68f),
                            1f to scrim.copy(alpha = 0.94f)
                        )
                    )
            )
        }
    }
}

@Composable
private fun TodayCaption(
    title: String,
    detail: String,
    dayPool: List<PhotoItemEntity>,
    chronoPlates: List<ChronoPlate>,
    activeChronoIndex: Int,
    ink: Color,
    gold: Color,
    photo: PhotoItemEntity,
    onOpenMonth: () -> Unit,
    onSelectPhotoInDay: (PhotoItemEntity) -> Unit,
    onScrubToPlate: (ChronoPlate) -> Unit,
    onToggleFavorite: (() -> Unit)?,
    nextTitle: String?,
    onNext: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val floatingDockInset = LocalFloatingDockInset.current
    Column(
        modifier.fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, bottom = 4.dp + floatingDockInset)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            SingleLineEditorialTitle(
                text = title,
                color = ink,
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
                    onClick = onToggleFavorite
                )
            }
        }
        DetailLine(
            detail = detail,
            count = dayPool.size,
            ink = ink,
            gold = gold,
            year = photo.year,
            month = photo.month,
            onOpenMonth = onOpenMonth
        )
        if (dayPool.size > 1) {
            InlineSameDayStrip(
                pool = dayPool,
                activePhotoId = photo.id,
                ink = ink,
                gold = gold,
                onSelectPhoto = onSelectPhotoInDay
            )
        }
        if (chronoPlates.size > 1) {
            TodayChronoDial(
                plates = chronoPlates,
                activeIndex = activeChronoIndex,
                ink = ink,
                gold = gold,
                onSelectPlate = onScrubToPlate
            )
        }
        if (nextTitle != null && onNext != null) {
            TodayNextChapterCue(
                nextTitle = nextTitle,
                ink = ink,
                gold = gold,
                onClick = onNext
            )
        }
    }
}

@Composable
private fun SingleLineEditorialTitle(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    var fontSizeSp by remember(text) { mutableFloatStateOf(34f) }
    Text(
        text = text,
        fontFamily = DecoDisplayFontFamily,
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * 1.18f).sp,
        letterSpacing = 0.4.sp,
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { result ->
            if (result.hasVisualOverflow && fontSizeSp > 21f) {
                fontSizeSp = (fontSizeSp - 2f).coerceAtLeast(21f)
            }
        },
        modifier = modifier
    )
}

@Composable
private fun InlineSameDayStrip(
    pool: List<PhotoItemEntity>,
    activePhotoId: Long,
    ink: Color,
    gold: Color,
    onSelectPhoto: (PhotoItemEntity) -> Unit
) {
    val activeIdx = pool.indexOfFirst { it.id == activePhotoId }.coerceAtLeast(0)
    val thumbShape = RoundedCornerShape(2.5.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("today_inline_same_day_strip")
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
                        .testTag("today_inline_same_day_thumb_${item.id}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isCurrent) 34.dp else 28.dp)
                            .clip(thumbShape)
                            .border(
                                width = if (isCurrent) 1.5.dp else 0.75.dp,
                                color = if (isCurrent) gold else ink.copy(alpha = 0.36f),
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
                                alpha = if (isCurrent) 1f else 0.72f
                            }
                        )
                        if (item.isFavorite) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(2.dp)
                                    .size(5.dp)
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
                .background(DecoThemeScrim.copy(alpha = 0.46f))
                .border(0.75.dp, gold.copy(alpha = 0.42f), RoundedCornerShape(3.dp))
                .padding(horizontal = 7.dp, vertical = 3.dp)
                .testTag("today_inline_same_day_counter")
        ) {
            Text(
                text = stringResource(R.string.today_same_day_counter, activeIdx + 1, pool.size),
                fontFamily = DecoDataFontFamily,
                fontSize = 11.sp,
                color = ink.copy(alpha = 0.92f)
            )
        }
    }
}

@Composable
private fun TodayFavoriteSealButton(
    isFavorite: Boolean,
    ink: Color,
    gold: Color,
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
    val plateColor = if (isFavorite) DecoVerm else DecoThemeScrim.copy(alpha = 0.46f)
    val borderColor = if (isFavorite) DecoGoldOnPhoto.copy(alpha = 0.72f) else gold.copy(alpha = 0.50f)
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
    val reducedMotion = LocalMotion.current.reduced
    val listState = rememberLazyListState()
    LaunchedEffect(selectedIndex) {
        val target = (selectedIndex - 2).coerceAtLeast(0)
        if (reducedMotion) listState.scrollToItem(target)
        else listState.animateScrollToItem(target)
    }
    val description = stringResource(
        R.string.today_year_position_cd,
        years[selectedIndex],
        selectedIndex + 1,
        years.size
    )
    val pillShape = RoundedCornerShape(3.dp)
    val activeBackdrop = if (overPhoto) DecoThemeScrim.copy(alpha = 0.54f) else DecoMat
    val activeBorder = if (overPhoto) gold.copy(alpha = 0.65f) else gold.copy(alpha = 0.85f)
    val activeInk = if (overPhoto) gold else ink
    LazyRow(
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(end = 8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .semantics { contentDescription = description }
            .testTag("today_year_ticks")
    ) {
        itemsIndexed(years, key = { _, year -> year }) { index, year ->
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
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(pillShape)
                        .then(
                            if (isSelected) {
                                Modifier
                                    .background(activeBackdrop)
                                    .border(1.dp, activeBorder, pillShape)
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = year.toString(),
                        fontFamily = DecoDataFontFamily,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) activeInk else ink.copy(alpha = 0.68f)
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
    onNextPhoto: () -> Unit,
    onSelectPhoto: (PhotoItemEntity) -> Unit
) {
    val activeIdx = pool.indexOfFirst { it.id == activePhotoId }.coerceAtLeast(0)
    val thumbShape = RoundedCornerShape(2.5.dp)
    val counterBackdrop = if (overPhoto) DecoThemeScrim.copy(alpha = 0.48f) else DecoMat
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
                                color = if (isCurrent) gold else ink.copy(alpha = 0.36f),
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
                .border(0.75.dp, gold.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
                .padding(horizontal = 7.dp, vertical = 3.dp)
                .testTag("today_same_day_counter")
        ) {
            Text(
                text = stringResource(R.string.today_same_day_counter, activeIdx + 1, pool.size),
                fontFamily = DecoDataFontFamily,
                fontSize = 11.sp,
                color = ink.copy(alpha = 0.92f)
            )
        }
        DecoIconControl(
            kind = DecoIconKind.CHEVRON_RIGHT,
            contentDescription = stringResource(R.string.today_same_day_next_cd),
            tint = gold,
            onClick = onNextPhoto,
            modifier = Modifier.testTag("today_same_day_next"),
            iconSize = 16.dp
        )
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
                color = ink.copy(alpha = 0.90f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (count > 1) {
                Text(
                    text = stringResource(R.string.today_detail_count, count),
                    style = DecoType.Reading.copy(fontSize = 15.sp, lineHeight = 22.sp),
                    color = ink.copy(alpha = 0.90f),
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
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cellWidth = if (maxWidth >= 336.dp) maxWidth / DayOffsets.count() else 48.dp
            Row(
                Modifier.horizontalScroll(rememberScrollState())
                    .selectableGroup()
                    .testTag("today_day_ruler")
            ) {
                DayOffsets.forEach { offset ->
                    val day = anniversaryDay(pick.year, today, offset)
                    val selected = selectedOffset == offset
                    val available = enabled && !pick.days[offset].isNullOrEmpty()
                    val description = stringResource(R.string.today_day_cd, day)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.size(width = cellWidth, height = 48.dp)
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
                                !available -> ink.copy(alpha = 0.32f)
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
