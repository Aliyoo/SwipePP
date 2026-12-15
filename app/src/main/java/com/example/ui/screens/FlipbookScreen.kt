package com.example.ui.screens

import com.example.ui.theme.MotionTokens
import com.example.ui.FlipYearUiState
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.CompressionPreset
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.data.PhotoRepository
import com.example.data.PhotoStatus
import com.example.data.RecommendationFeedbackEntity
import com.example.data.ResolvedGeoLocation
import com.example.data.SameDayLocationMatch
import com.example.data.inferSameDayLocations
import com.example.sensor.rememberHapticEngine
import com.example.ui.AnnualTreasureMonthGroup
import com.example.ui.TreasureRecommendation
import com.example.ui.GalleryEntry
import com.example.ui.LocationCluster
import com.example.ui.LocalMemoryContinuityController
import com.example.ui.MemoryContinuityScope
import com.example.ui.MonthPageModel
import com.example.ui.components.BatchCompressBottomSheet
import com.example.ui.components.BatchLocationEditorSheet
import com.example.ui.components.BurstGalleryGrid
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoPaperGround
import com.example.ui.components.DecoBackLink
import com.example.ui.components.DecoEditorialStrip
import com.example.ui.components.GalleryZoomTier
import com.example.ui.components.GalleryZoomTierIconButton
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.PhotoDetailLightbox
import com.example.ui.components.LocalPhotoTransitionRegistry
import com.example.ui.components.yearbookCoverTransitionKey
import com.example.ui.components.defaultGalleryZoomTier
import com.example.ui.components.formatStorageSize
import com.example.ui.components.monthChineseName
import com.example.ui.components.monthEnglishName
import com.example.ui.screens.gallery.BulkMoveDestinationSheet
import com.example.ui.screens.gallery.FloatingBulkActionBar
import com.example.ui.screens.gallery.GalleryMoreBatchActionsSheet
import com.example.ui.screens.gallery.GallerySelectionTopBar
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkDeep
import com.example.ui.theme.DecoScrimInk
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.EditorialSerifFontFamily
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.TimelineSortOrder
import com.example.ui.theme.isReducedMotionEnabled
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.absoluteValue

/* ============================================================
 * 摩登画报 · 翻书月历（design-demos/deco-app.html FlipScreen）
 * 屏内一次性画报材料（地基令牌之外的本屏私有值，不进 theme 层）
 * ============================================================ */

// 压照片深墨 scrim 改走 theme/Color.kt 共享常量 DecoScrimInk（原型 rgba(13,24,20,*)，浅暗主题同值）；
// 朱红通栏投影改走共享常量 DecoVermShadowInk（原型 rgba(122,26,15,0.45)）

// 干支纪年副标（2026 丙午 / 2025 乙巳 / 2024 甲辰 / 2023 癸卯 / 2022 壬寅，公式覆盖其余年份）
private const val DECO_GAN = "甲乙丙丁戊己庚辛壬癸"
private const val DECO_ZHI = "子丑寅卯辰巳午未申酉戌亥"
private fun ganzhiOfYear(year: Int): String {
    val g = ((year - 4) % 10 + 10) % 10
    val z = ((year - 4) % 12 + 12) % 12
    return "${DECO_GAN[g]}${DECO_ZHI[z]}"
}


@Composable
fun FlipbookScreen(
    year: Int,
    monthPages: List<MonthPageModel>,
    recentlyStampedMonthKey: String?,
    timelineSortOrder: TimelineSortOrder = TimelineSortOrder.NEWEST_FIRST,
    showEmptyMonths: Boolean = false,
    defaultShowGalleryMode: Boolean = false,
    galleryColumns: Int = 3,
    existingAlbums: List<String> = emptyList(),
    availableYears: List<Int> = emptyList(),
    locationClusters: List<LocationCluster> = emptyList(),
    allPhotos: List<PhotoItemEntity> = emptyList(),
    recommendationFeedback: List<RecommendationFeedbackEntity> = emptyList(),
    recommendationsGenerating: Boolean = false,
    onBack: () -> Unit,
    onStartMonthCleanup: (year: Int, month: Int, includeReviewed: Boolean, focusDay: Int?) -> Unit,
    onSelectBestInBurst: (groupId: String, photoId: Long) -> Unit,
    onKeepBestInBurst: (GalleryEntry.Burst, PhotoItemEntity) -> Unit,
    onKeepPhoto: (PhotoItemEntity, Boolean) -> Unit,
    onTrashPhoto: (PhotoItemEntity) -> Unit,
    onToggleFavorite: (PhotoItemEntity, Boolean) -> Unit = { p, f -> onKeepPhoto(p, f) },
    onAcceptTreasureRecommendation: (PhotoItemEntity) -> Unit = { onToggleFavorite(it, true) },
    onRecommendationNotInterested: (PhotoItemEntity) -> Unit = {},
    onUndoRecommendationNotInterested: (Long) -> Unit = {},
    onBulkTrashPhotos: (List<PhotoItemEntity>) -> Unit = {},
    canActOnSelection: (List<PhotoItemEntity>, Int) -> Boolean = { _, _ -> true },
    inaccessibleMediaIds: Set<Long> = emptySet(),
    onBulkKeepPhotos: (List<PhotoItemEntity>, Boolean) -> Unit = { _, _ -> },
    onBulkMovePhotos: (List<PhotoItemEntity>, String?, Int?, Int?) -> Unit = { _, _, _, _ -> },
    onBatchCompress: (List<PhotoItemEntity>, CompressionPreset) -> Unit = { _, _ -> },
    onBatchManualLocation: (List<PhotoItemEntity>, String, Double, Double, Boolean) -> Unit = { _, _, _, _, _ -> },
    onBatchSameDayLocation: (List<SameDayLocationMatch>, Boolean) -> Unit = { _, _ -> },
    onGeocodeLocation: suspend (String) -> ResolvedGeoLocation? = { null },
    onStartMemoryReview: () -> Unit = {},
    onOpenMemoryInMap: () -> Unit = {},
    monthCleanupNotice: Pair<Int, Int>? = null,
    initialMonth: Int? = null,
    editorial: EditorialNavigation? = null,
    readerState: FlipYearUiState? = null,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHapticEngine()
    val focusManager = LocalFocusManager.current
    var readingAnchor by rememberSaveable(year) { mutableStateOf<Long?>(null) }
    var showGalleryMode by rememberSaveable(year, defaultShowGalleryMode) { mutableStateOf(defaultShowGalleryMode) }
    var expandedBurstIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var lightboxPhoto by remember { mutableStateOf<PhotoItemEntity?>(null) }
    var lightboxContextPhotos by remember { mutableStateOf<List<PhotoItemEntity>>(emptyList()) }
    var showAnnualTreasure by rememberSaveable(year) { mutableStateOf(false) }

    var galleryZoomTier by rememberSaveable(year) { mutableStateOf(defaultGalleryZoomTier(galleryColumns)) }
    LaunchedEffect(galleryColumns) {
        if (!galleryZoomTier.isWaterfall) {
            galleryZoomTier = defaultGalleryZoomTier(galleryColumns)
        }
    }

    // Unified Multi-Select & Bulk Action state for Flipbook Month Gallery View
    var explicitSelectionMode by remember { mutableStateOf(false) }
    var selectedPhotoIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showMoreActionsSheet by remember { mutableStateOf(false) }
    var showMoveSheet by remember { mutableStateOf(false) }
    var showCompressSheet by remember { mutableStateOf(false) }
    var showLocationSheet by remember { mutableStateOf(false) }

    val isSelectionMode = showGalleryMode && (explicitSelectionMode || selectedPhotoIds.isNotEmpty())
    val exitSelectionMode = remember {
        {
            explicitSelectionMode = false
            selectedPhotoIds = emptySet()
            showMoreActionsSheet = false
            showMoveSheet = false
            showCompressSheet = false
            showLocationSheet = false
        }
    }

    BackHandler(enabled = isSelectionMode) {
        exitSelectionMode()
    }

    LaunchedEffect(showGalleryMode) {
        if (!showGalleryMode) {
            exitSelectionMode()
        }
    }

    val defaultPage = remember(year, initialMonth, timelineSortOrder, showEmptyMonths, monthPages.size) {
        monthPages.indexOfFirst { it.month == initialMonth }.takeIf { it >= 0 } ?:
        monthPages.indexOfFirst { it.totalPhotos > 0 }.takeIf { it >= 0 } ?: 0
    }
    var activePageIndex by remember(year, timelineSortOrder, showEmptyMonths) {
        mutableIntStateOf(defaultPage)
    }

    val activeMonthPage = monthPages.getOrNull(activePageIndex)
    val activeMonthPhotos = remember(activeMonthPage) {
        activeMonthPage?.photos?.filter { it.photoStatus != PhotoStatus.TRASHED }.orEmpty()
    }

    // Browsing a chapter makes that year/month the "current memory" shared with
    // gallery and footprint map. The scope persists after leaving this screen;
    // the user clears it explicitly from those screens' context banners.
    val memoryContinuityController = LocalMemoryContinuityController.current
    val memoryScopeTitleTemplate = stringResource(R.string.memory_scope_month_title)
    LaunchedEffect(memoryContinuityController, activeMonthPage?.year, activeMonthPage?.month) {
        val page = activeMonthPage ?: return@LaunchedEffect
        if (page.totalPhotos > 0 && initialMonth == null) {
            memoryContinuityController?.show(
                MemoryContinuityScope(
                    title = memoryScopeTitleTemplate.format(page.year, monthChineseName(page.month)),
                    year = page.year,
                    month = page.month
                )
            )
        }
    }
    val allYearVisiblePhotoMap = remember(monthPages, isSelectionMode) {
        if (!isSelectionMode) {
            emptyMap()
        } else {
            val map = LinkedHashMap<Long, PhotoItemEntity>()
            for (page in monthPages) {
                for (photo in page.photos) {
                    if (photo.photoStatus != PhotoStatus.TRASHED) {
                        map[photo.id] = photo
                    }
                }
            }
            map
        }
    }

    LaunchedEffect(allYearVisiblePhotoMap, isSelectionMode, inaccessibleMediaIds) {
        if (isSelectionMode && selectedPhotoIds.isNotEmpty()) {
            val valid = selectedPhotoIds.filterTo(mutableSetOf()) {
                it in allYearVisiblePhotoMap || it in inaccessibleMediaIds
            }
            if (valid.size != selectedPhotoIds.size) {
                selectedPhotoIds = valid
            }
        }
    }

    val selectedPhotos = remember(selectedPhotoIds, allYearVisiblePhotoMap) {
        if (selectedPhotoIds.isEmpty()) emptyList() else selectedPhotoIds.mapNotNull { allYearVisiblePhotoMap[it] }
    }
    val selectedBytes = remember(selectedPhotos) {
        selectedPhotos.sumOf { it.fileSizeBytes }
    }
    val selectedCompressibleCount = remember(selectedPhotos) {
        selectedPhotos.count { !it.isVideo }
    }
    val selectedMissingLocationCount = remember(selectedPhotos) {
        selectedPhotos.count { it.locationName.isNullOrBlank() || it.latitude == null || it.longitude == null }
    }
    val allActiveMonthSelected = isSelectionMode &&
        activeMonthPhotos.isNotEmpty() &&
        activeMonthPhotos.all { it.id in selectedPhotoIds }

    val toggleSelectPhotos = remember {
        { photos: List<PhotoItemEntity> ->
            val ids = photos.map { it.id }
            val allAlreadySelected = ids.isNotEmpty() && ids.all { it in selectedPhotoIds }
            selectedPhotoIds = if (allAlreadySelected) {
                selectedPhotoIds - ids.toSet()
            } else {
                selectedPhotoIds + ids
            }
        }
    }

    val longPressSelectPhotos = remember(haptics) {
        { photos: List<PhotoItemEntity> ->
            haptics.bookshelfDetent()
            explicitSelectionMode = true
            selectedPhotoIds = selectedPhotoIds + photos.map { it.id }
        }
    }

    val annualTreasureGroups = remember(year, allPhotos, timelineSortOrder) {
        com.example.ui.domain.LibraryDerivationEngine.buildAnnualTreasureGroups(
            year = year,
            allPhotos = allPhotos,
            sortOrder = timelineSortOrder
        )
    }
    val recommendationCopy = com.example.ui.domain.TreasureRecommendationCopy(
        sharedLabelTemplate = stringResource(R.string.recommendation_reason_shared_label),
        burstBest = stringResource(R.string.recommendation_reason_burst_best),
        highQuality = stringResource(R.string.recommendation_reason_high_quality),
        yearHighlight = stringResource(R.string.recommendation_reason_year_highlight)
    )
    val annualTreasureRecommendations = remember(year, allPhotos, timelineSortOrder, recommendationFeedback, recommendationCopy) {
        com.example.ui.domain.TreasureRecommendationEngine.recommend(
            year = year,
            allPhotos = allPhotos,
            sortOrder = timelineSortOrder,
            recommendationFeedback = recommendationFeedback,
            copy = recommendationCopy
        )
    }
    BackHandler(enabled = showAnnualTreasure) {
        showAnnualTreasure = false
    }

    // Object-origin entry flight: the chapter grows out of the yearbook cover's
    // measured window rect instead of scaling from the screen center. When the
    // cover is not the entry source (deep links, process restore) or reduced
    // motion is on, this degrades to a plain fade-through-alpha.
    val coverTransitionRegistry = LocalPhotoTransitionRegistry.current
    val flipbookReducedMotion = run {
        val context = LocalContext.current
        remember(context) { isReducedMotionEnabled(context) }
    }
    val coverEnterAnim = remember { Animatable(0f) }
    var chapterWindowRect by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(Unit) {
        coverEnterAnim.animateTo(1f, animationSpec = tween(MotionTokens.PAGE_OUT_MS, easing = FastOutSlowInEasing))
    }

    DecoPaperGround(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
                .onGloballyPositioned { coordinates ->
                    val position = coordinates.positionInWindow()
                    val size = coordinates.size
                    chapterWindowRect = Rect(
                        left = position.x,
                        top = position.y,
                        right = position.x + size.width,
                        bottom = position.y + size.height
                    )
                }
                .graphicsLayer {
                    val reveal = coverEnterAnim.value.coerceIn(0f, 1f)
                    val destination = chapterWindowRect
                    val source = if (flipbookReducedMotion) null else {
                        coverTransitionRegistry?.boundsFor(yearbookCoverTransitionKey(year))
                    }
                    if (
                        reveal < 0.999f &&
                        source != null && destination != null &&
                        destination.width > 1f && destination.height > 1f &&
                        source.width > 1f && source.height > 1f
                    ) {
                        val left = lerp(source.left, destination.left, reveal)
                        val top = lerp(source.top, destination.top, reveal)
                        val right = lerp(source.right, destination.right, reveal)
                        val bottom = lerp(source.bottom, destination.bottom, reveal)
                        val width = (right - left).coerceAtLeast(1f)
                        val height = (bottom - top).coerceAtLeast(1f)
                        scaleX = width / destination.width
                        scaleY = height / destination.height
                        translationX = (left + width / 2f) - (destination.left + destination.width / 2f)
                        translationY = (top + height / 2f) - (destination.top + destination.height / 2f)
                        alpha = lerp(0.35f, 1f, reveal)
                        clip = true
                    } else {
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = 0f
                        alpha = reveal
                        clip = false
                    }
                }
                .then(
                    if (showAnnualTreasure) {
                        Modifier
                            .focusProperties { canFocus = false }
                            .focusGroup()
                    } else {
                        Modifier
                    }
                )
        ) {
            // 画报顶栏：方章返回 + 干支纪年副标 + 『月历/画廊』跳签（多选态整栏切换为选择顶栏）
            val cleanedMonthCount = remember(monthPages) { monthPages.count { it.isCleaned } }
            val populatedMonthCount = remember(monthPages) { monthPages.count { it.totalPhotos > 0 } }
            val topSubtitle = if (showGalleryMode) {
                stringResource(R.string.flipbook_subtitle_gallery, year, populatedMonthCount)
            } else {
                stringResource(R.string.flipbook_subtitle_calendar, year, cleanedMonthCount, populatedMonthCount)
            }

            AnimatedContent(
                targetState = isSelectionMode,
                transitionSpec = {
                    (fadeIn(tween(MotionTokens.FADE_IN_MS)) + slideInVertically(tween(MotionTokens.FADE_IN_MS)) { -it / 4 }) togetherWith
                        (fadeOut(tween(MotionTokens.FADE_OUT_MS)) + slideOutVertically(tween(MotionTokens.FADE_IN_MS)) { -it / 4 })
                },
                label = "flipbook_header_mode"
            ) { selecting ->
                if (selecting) {
                    GallerySelectionTopBar(
                        selectedCount = selectedPhotos.size,
                        selectedBytes = selectedBytes,
                        allSelected = allActiveMonthSelected,
                        onCancel = {
                            haptics.pageFlipLift()
                            exitSelectionMode()
                        },
                        onToggleSelectAll = {
                            haptics.bookshelfDetent()
                            val monthIds = activeMonthPhotos.map { it.id }.toSet()
                            selectedPhotoIds = if (allActiveMonthSelected) {
                                selectedPhotoIds - monthIds
                            } else {
                                selectedPhotoIds + monthIds
                            }
                        }
                    )
                } else {
                    // 月历 / 画廊仅从页底切换，顶部保留一行标题和工具。
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 5.dp)
                            .testTag("flipbook_yearbook_header"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DecoBackLink(
                            parentLabel = stringResource(R.string.back_parent_yearbook),
                            onClick = onBack,
                            testTag = "flipbook_back_button",
                            contentDescriptionText = stringResource(
                                R.string.back_to_cd,
                                stringResource(R.string.back_parent_yearbook)
                            )
                        )
                        Column(modifier = Modifier.weight(1f).testTag("flipbook_header_identity")) {
                            Text(
                                text = stringResource(R.string.flipbook_yearbook_title, ganzhiOfYear(year)),
                                style = DecoType.Page,
                                color = DecoInkOnGround,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = topSubtitle,
                                style = DecoType.Meta,
                                color = DecoInkOnGround.copy(alpha = 0.74f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // 多选入口（仅画廊态、当月有媒体时出现）：画报方章造型 + 基线进入多选逻辑
                        AnimatedVisibility(
                            visible = showGalleryMode && activeMonthPhotos.isNotEmpty(),
                            enter = fadeIn(tween(MotionTokens.FADE_IN_MS)),
                            exit = fadeOut(tween(MotionTokens.FADE_OUT_MS))
                        ) {
                            FlipbookHeaderAction(
                                label = stringResource(R.string.flipbook_action_multiselect),
                                onClick = {
                                    haptics.bookshelfDetent()
                                    explicitSelectionMode = true
                                },
                                testTag = "flipbook_enter_multiselect_button",
                                contentDescriptionText = stringResource(R.string.action_enter_multiselect)
                            )
                        }

                        FlipbookHeaderAction(
                            label = stringResource(R.string.flipbook_action_review),
                            onClick = {
                                haptics.pageFlipLift()
                                focusManager.clearFocus(force = true)
                                onStartMemoryReview()
                            },
                            testTag = "annual_memory_review_button",
                            contentDescriptionText = stringResource(R.string.flipbook_start_memory_review)
                        )

                        FlipbookHeaderAction(
                            label = stringResource(R.string.flipbook_action_treasure),
                            onClick = {
                                haptics.pageFlipLift()
                                focusManager.clearFocus(force = true)
                                showAnnualTreasure = true
                            },
                            testTag = "annual_treasure_button",
                            contentDescriptionText = stringResource(R.string.flipbook_open_treasures),
                            accent = true
                        )
                    }
                }
            }

            if (monthPages.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.flipbook_empty_year),
                        fontSize = 14.sp,
                        color = DecoInkOnGround.copy(alpha = 0.62f)
                    )
                }
            } else {
                key(year, timelineSortOrder, showEmptyMonths) {
                    val pagerState = rememberPagerState(initialPage = defaultPage, pageCount = { monthPages.size })
                    val monthPillListState = rememberLazyListState()

                    LaunchedEffect(pagerState.currentPage, monthPages.size) {
                        activePageIndex = pagerState.currentPage
                        if (pagerState.currentPage in monthPages.indices) {
                            monthPillListState.animateScrollToItem(
                                index = (pagerState.currentPage - 1).coerceAtLeast(0)
                            )
                        }
                    }

                    // 翻页触感（基线保留）：过中点 0.42 纸页提起
                    LaunchedEffect(pagerState) {
                        var midpointTriggered = false
                        snapshotFlow { pagerState.currentPageOffsetFraction.absoluteValue }
                            .collect { absOffset ->
                                if (absOffset >= 0.42f && !midpointTriggered) {
                                    midpointTriggered = true
                                    haptics.pageFlipLift()
                                } else if (absOffset < 0.12f) {
                                    midpointTriggered = false
                                }
                            }
                    }

                    // 翻页触感（基线保留）：落页双拍
                    LaunchedEffect(pagerState) {
                        snapshotFlow { pagerState.currentPage }
                            .drop(1)
                            .distinctUntilChanged()
                            .collect {
                                haptics.pageFlipSettle()
                            }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        // 页堆纸叠厚度（静止可见，滑动时退场；alpha 绘制期求值 0 重组）
                        if (monthPages.size > 1) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 22.dp, end = 12.dp, top = 14.dp, bottom = 6.dp)
                                    .graphicsLayer {
                                        val scrollFraction = pagerState.currentPageOffsetFraction
                                            .let { if (it.isFinite()) it.absoluteValue else 0f }
                                        alpha = (1f - scrollFraction * 4.2f).coerceIn(0f, 1f)
                                    }
                                    .clip(DecoPageShape)
                                    .background(DecoGroundDeep)
                                    .border(0.8.dp, DecoGold.copy(alpha = 0.35f), DecoPageShape)
                            )
                        }

                        HorizontalPager(
                            state = pagerState,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            pageSpacing = 14.dp,
                            beyondViewportPageCount = (monthPages.size - 1).coerceIn(0, 1),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("flipbook_3d_pager")
                        ) { index ->
                            val pageModel = monthPages.getOrNull(index) ?: return@HorizontalPager
                            val isCurrentPage by remember(index, pagerState) {
                                derivedStateOf { pagerState.currentPage == index }
                            }
                            val isRecentStamp = recentlyStampedMonthKey == PhotoRepository.yearMonthKey(pageModel.year, pageModel.month)

                            DecoMonthPosterPage(
                                page = pageModel,
                                readingAnchor = if (isCurrentPage) readingAnchor else null,
                                isCurrentPage = isCurrentPage,
                                pageOffsetProvider = {
                                    val rawOffset = pagerState.currentPageOffsetFraction
                                    val safeOffset = if (rawOffset.isFinite()) rawOffset else 0f
                                    ((pagerState.currentPage - index) + safeOffset).coerceIn(-1f, 1f)
                                },
                                animateBadge = isRecentStamp,
                                showGalleryMode = showGalleryMode,
                                onSwitchViewMode = { target ->
                                    if (target != showGalleryMode) {
                                        haptics.pageFlipLift()
                                        showGalleryMode = target
                                    }
                                },
                                timelineSortOrder = timelineSortOrder,
                                galleryColumns = galleryColumns,
                                galleryZoomTier = galleryZoomTier,
                                onGalleryZoomTierChanged = { galleryZoomTier = it },
                                isSelectionMode = isSelectionMode,
                                selectedPhotoIds = selectedPhotoIds,
                                onToggleSelectPhotos = toggleSelectPhotos,
                                onLongPressSelectPhotos = longPressSelectPhotos,
                                expandedBurstIds = expandedBurstIds,
                                onToggleBurst = { gid ->
                                    expandedBurstIds = if (gid in expandedBurstIds) {
                                        expandedBurstIds - gid
                                    } else {
                                        expandedBurstIds + gid
                                    }
                                },
                                onSelectBestInBurst = onSelectBestInBurst,
                                onKeepBestInBurst = { burst, chosen ->
                                    haptics.swipeDeleteConfirm()
                                    expandedBurstIds = expandedBurstIds - burst.groupId
                                    onKeepBestInBurst(burst, chosen)
                                },
                                onTrashPhoto = { photo ->
                                    haptics.swipeDeleteConfirm()
                                    onTrashPhoto(photo)
                                },
                                onPhotoClick = { photo ->
                                    val visible = pageModel.photos.filter { it.photoStatus != PhotoStatus.TRASHED }
                                    lightboxContextPhotos = if (timelineSortOrder == TimelineSortOrder.NEWEST_FIRST) {
                                        visible.sortedByDescending { it.takenAtMillis }
                                    } else {
                                        visible.sortedBy { it.takenAtMillis }
                                    }
                                    lightboxPhoto = photo
                                },
                                onDayClick = { dayNum ->
                                    val dayPhotos = pageModel.photosByDay[dayNum].orEmpty()
                                        .filter { it.photoStatus != PhotoStatus.TRASHED }
                                        .let { photos ->
                                            if (timelineSortOrder == TimelineSortOrder.NEWEST_FIRST) {
                                                photos.sortedByDescending { it.takenAtMillis }
                                            } else {
                                                photos.sortedBy { it.takenAtMillis }
                                            }
                                        }
                                    if (dayPhotos.isNotEmpty()) {
                                        lightboxContextPhotos = dayPhotos
                                        lightboxPhoto = dayPhotos.first()
                                    }
                                }
                            )
                        }
                    }

                    // 月份跳签（表冠刻度画报化：金框跳签 + 已清朱红印点 + 选中金下划线；多选时隐藏给批量栏让位）
                    AnimatedVisibility(
                        visible = !isSelectionMode,
                        enter = fadeIn(tween(MotionTokens.FADE_IN_MS)),
                        exit = fadeOut(tween(MotionTokens.FADE_OUT_MS))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            LazyRow(
                                state = monthPillListState,
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                itemsIndexed(monthPages) { index, monthModel ->
                                    val selected = pagerState.currentPage == index
                                    val hasMedia = monthModel.totalPhotos > 0
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .clickable {
                                                scope.launch { pagerState.animateScrollToPage(index) }
                                            }
                                            .padding(horizontal = 9.dp, vertical = 6.dp)
                                            .testTag("month_pill_${monthModel.month}")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(if (selected) 2.dp else 1.dp)
                                                .height(if (selected) 6.dp else 4.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        selected -> DecoGold
                                                        // 已清标记：画报色板内表达（朱红印泥，原型 deco-app.html:351 朱红星章）
                                                        monthModel.isCleaned -> DecoVerm
                                                        hasMedia -> DecoGold.copy(alpha = 0.40f)
                                                        else -> DecoGold.copy(alpha = 0.15f)
                                                    }
                                                )
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = monthChineseName(monthModel.month),
                                                fontFamily = DecoDisplayFontFamily,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                fontSize = if (selected) 13.sp else 12.sp,
                                                letterSpacing = 0.6.sp,
                                                color = when {
                                                    selected -> DecoInkOnGround
                                                    monthModel.isCleaned -> DecoInkOnGround.copy(alpha = 0.78f)
                                                    hasMedia -> DecoInkOnGround.copy(alpha = 0.66f)
                                                    else -> DecoInkOnGround.copy(alpha = 0.42f)
                                                }
                                            )
                                            if (monthModel.isCleaned) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        // 已清小圆点：朱红印泥（画报色板，弃绿/琥珀旧语义色）
                                                        .background(DecoVerm)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .width(if (selected) 18.dp else 0.dp)
                                                .height(2.dp)
                                                .clip(CircleShape)
                                                .background(if (selected) DecoGold else Color.Transparent)
                                        )
                                    }
                                }
                            }
                        }
                    }


                    // 本外底部：朱红通栏双动作条（整理当月/翻阅画廊；随当前页切换，多选时隐藏）
                    AnimatedVisibility(
                        visible = !isSelectionMode,
                        enter = fadeIn(tween(MotionTokens.FADE_IN_MS)),
                        exit = fadeOut(tween(MotionTokens.FADE_OUT_MS))
                    ) {
                        val currentPageModel = monthPages.getOrNull(pagerState.currentPage)
                        val viewSwitchLabel = stringResource(
                            if (showGalleryMode) R.string.flipbook_back_calendar else R.string.flipbook_open_gallery
                        )
                        val switchView = {
                            haptics.pageFlipLift()
                            showGalleryMode = !showGalleryMode
                        }
                        if (currentPageModel != null && currentPageModel.totalPhotos > 0) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                val monthName = monthChineseName(currentPageModel.month)
                                val isCleanup = currentPageModel.unreviewedCount > 0
                                val noticeRes = monthCleanupNotice?.takeIf { it.first == currentPageModel.month }?.second
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (noticeRes != null) {
                                            stringResource(noticeRes)
                                        } else if (isCleanup) {
                                            stringResource(R.string.flipbook_month_pending, currentPageModel.unreviewedCount, formatStorageSize(currentPageModel.reclaimableBytes))
                                        } else {
                                            stringResource(R.string.flipbook_month_archived, currentPageModel.keptCount)
                                        },
                                        style = DecoType.Meta,
                                        color = DecoInkOnGround.copy(alpha = 0.66f),
                                        textAlign = TextAlign.End,
                                        maxLines = if (noticeRes == null) 1 else 2,
                                        modifier = Modifier.weight(1f).then(
                                            if (noticeRes == null) Modifier else Modifier
                                                .semantics { liveRegion = LiveRegionMode.Polite }
                                                .testTag("flipbook_month_cleanup_notice")
                                        )
                                    )
                                    TextButton(
                                        onClick = {
                                            haptics.bookshelfDetent()
                                            onOpenMemoryInMap()
                                        },
                                        modifier = Modifier.testTag("flipbook_open_in_map")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.flipbook_open_in_map),
                                            style = DecoType.Meta,
                                            color = DecoGold,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                DecoEditorialStrip(
                                    leftLabel = if (isCleanup) stringResource(R.string.flipbook_clean_month, monthName) else stringResource(R.string.flipbook_revisit_month, monthName),
                                    rightLabel = viewSwitchLabel,
                                    onLeft = {
                                        onStartMonthCleanup(
                                            currentPageModel.year,
                                            currentPageModel.month,
                                            currentPageModel.unreviewedCount == 0,
                                            null
                                        )
                                    },
                                    onRight = switchView,
                                    leftFlex = 1.35f,
                                    leftTestTag = "clean_month_button_${currentPageModel.month}",
                                    rightTestTag = "flipbook_switch_view_button"
                                )
                            }
                        } else if (currentPageModel != null) {
                            // 空月份没有整理操作，仍须能从页底切换视图。
                            TextButton(
                                onClick = switchView,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                                    .testTag("flipbook_switch_view_button")
                            ) {
                                Text(viewSwitchLabel, color = DecoInkOnGround)
                            }
                        }
                    }                }
            }
        }

        // Floating 4-Action Bulk Action Capsule — unified with Main Gallery
        AnimatedVisibility(
            visible = isSelectionMode,
            enter = fadeIn(tween(MotionTokens.FADE_IN_MS)) + slideInVertically(
                initialOffsetY = { it / 2 },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
            exit = fadeOut(tween(MotionTokens.FADE_OUT_MS)) + slideOutVertically(
                targetOffsetY = { it / 2 },
                animationSpec = tween(MotionTokens.FADE_OUT_MS)
            ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .pointerInput(Unit) {}
            ) {
                FloatingBulkActionBar(
                    selectedCount = selectedPhotoIds.size,
                    onKeep = {
                        if (canActOnSelection(selectedPhotos, selectedPhotoIds.size) && selectedPhotos.isNotEmpty()) {
                            haptics.swipeKeepConfirm()
                            onBulkKeepPhotos(selectedPhotos, false)
                            exitSelectionMode()
                        }
                    },
                    onFavorite = {
                        if (canActOnSelection(selectedPhotos, selectedPhotoIds.size) && selectedPhotos.isNotEmpty()) {
                            haptics.swipeKeepConfirm()
                            onBulkKeepPhotos(selectedPhotos, true)
                            exitSelectionMode()
                        }
                    },
                    onTrash = {
                        if (canActOnSelection(selectedPhotos, selectedPhotoIds.size) && selectedPhotos.isNotEmpty()) {
                            haptics.swipeDeleteConfirm()
                            onBulkTrashPhotos(selectedPhotos)
                            exitSelectionMode()
                        }
                    },
                    onMore = {
                        if (canActOnSelection(selectedPhotos, selectedPhotoIds.size) && selectedPhotos.isNotEmpty()) {
                            haptics.pageFlipLift()
                            showMoreActionsSheet = true
                        }
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = showAnnualTreasure,
            enter = fadeIn(tween(MotionTokens.FADE_IN_MS)),
            exit = fadeOut(tween(MotionTokens.FADE_OUT_MS)),
            modifier = Modifier
                .fillMaxSize()
                .zIndex(6f)
        ) {
            AnnualTreasureOverview(
                year = year,
                groups = annualTreasureGroups,
                recommendations = annualTreasureRecommendations,
                recommendationsGenerating = recommendationsGenerating,
                onBack = { showAnnualTreasure = false },
                onTreasureRecommendation = { photo ->
                    haptics.swipeKeepConfirm()
                    onAcceptTreasureRecommendation(photo)
                },
                onRecommendationNotInterested = onRecommendationNotInterested,
                onUndoRecommendationNotInterested = onUndoRecommendationNotInterested,
                onPhotoClick = { photo, contextPhotos ->
                    lightboxContextPhotos = contextPhotos
                    lightboxPhoto = photo
                },
                onOrganize = (
                    activeMonthPage?.takeIf { it.unreviewedCount > 0 }
                        ?: monthPages.firstOrNull { it.unreviewedCount > 0 }
                        ?: activeMonthPage?.takeIf { it.totalPhotos > it.trashedCount }
                        ?: monthPages.firstOrNull { it.totalPhotos > it.trashedCount }
                    )?.let { page ->
                    {
                        showAnnualTreasure = false
                        onStartMonthCleanup(year, page.month, page.unreviewedCount == 0, null)
                    }
                }
            )
        }
    }

    if (showMoreActionsSheet && selectedPhotos.isNotEmpty()) {
        GalleryMoreBatchActionsSheet(
            selectedCount = selectedPhotos.size,
            compressibleCount = selectedCompressibleCount,
            missingLocationCount = selectedMissingLocationCount,
            onCompress = {
                showMoreActionsSheet = false
                showCompressSheet = true
            },
            onEditLocation = {
                showMoreActionsSheet = false
                showLocationSheet = true
            },
            onMove = {
                showMoreActionsSheet = false
                showMoveSheet = true
            },
            onDismiss = { showMoreActionsSheet = false }
        )
    }

    if (showMoveSheet && selectedPhotos.isNotEmpty()) {
        val yearsList = remember(availableYears, year) {
            availableYears.ifEmpty { listOf(year) }
        }
        BulkMoveDestinationSheet(
            selectedCount = selectedPhotos.size,
            selectedBytes = selectedBytes,
            existingAlbums = existingAlbums,
            availableYears = yearsList,
            defaultYear = selectedPhotos.firstOrNull()?.year ?: year,
            defaultMonth = selectedPhotos.firstOrNull()?.month ?: activeMonthPage?.month ?: 1,
            onDismiss = { showMoveSheet = false },
            onConfirmMove = { albumName, targetYear, targetMonth ->
                if (!canActOnSelection(selectedPhotos, selectedPhotoIds.size)) return@BulkMoveDestinationSheet
                haptics.swipeKeepConfirm()
                onBulkMovePhotos(selectedPhotos, albumName, targetYear, targetMonth)
                showMoveSheet = false
                exitSelectionMode()
            }
        )
    }

    if (showCompressSheet && selectedPhotos.isNotEmpty()) {
        BatchCompressBottomSheet(
            selectedPhotos = selectedPhotos,
            onDismiss = { showCompressSheet = false },
            onConfirmCompress = { preset ->
                if (!canActOnSelection(selectedPhotos, selectedPhotoIds.size)) return@BatchCompressBottomSheet
                haptics.swipeKeepConfirm()
                onBatchCompress(selectedPhotos, preset)
                showCompressSheet = false
                exitSelectionMode()
            }
        )
    }

    if (showLocationSheet && selectedPhotos.isNotEmpty()) {
        val referencePhotos = remember(allPhotos, monthPages) {
            allPhotos.ifEmpty { monthPages.flatMap { it.photos } }
        }
        val sameDayMatches = remember(selectedPhotos, referencePhotos) {
            inferSameDayLocations(selectedPhotos, referencePhotos)
        }
        BatchLocationEditorSheet(
            targetPhotos = selectedPhotos,
            existingClusters = locationClusters,
            sameDayMatches = sameDayMatches,
            onResolveQuery = onGeocodeLocation,
            onApplySameDayInference = { matches, writeExif ->
                if (!canActOnSelection(selectedPhotos, selectedPhotoIds.size)) return@BatchLocationEditorSheet
                haptics.swipeKeepConfirm()
                onBatchSameDayLocation(matches, writeExif)
                showLocationSheet = false
                exitSelectionMode()
            },
            onConfirmManualLocation = { locName, lat, lon, writeExif ->
                if (!canActOnSelection(selectedPhotos, selectedPhotoIds.size)) return@BatchLocationEditorSheet
                haptics.swipeKeepConfirm()
                onBatchManualLocation(selectedPhotos, locName, lat, lon, writeExif)
                showLocationSheet = false
                exitSelectionMode()
            },
            onDismiss = { showLocationSheet = false }
        )
    }

    lightboxPhoto?.let { photo ->
        val list = lightboxContextPhotos.ifEmpty { listOf(photo) }
        val startIdx = list.indexOfFirst { it.id == photo.id }.coerceAtLeast(0)
        if (readerState != null && editorial != null && !showAnnualTreasure) {
            val visible = remember(list, allPhotos) {
                val byId = allPhotos.associateBy { it.id }
                list.mapNotNull { byId[it.id] }
            }
            EditorialPhotoReader(
                photo = photo,
                photos = visible,
                state = readerState,
                groups = readerState.similarityGroups,
                navigation = editorial,
                onSettled = { readingAnchor = it },
                onDismiss = { lightboxPhoto = null },
                onKeep = onKeepPhoto,
                onTrash = onTrashPhoto,
                onToggleFavorite = onToggleFavorite
            )
        } else PhotoDetailLightbox(
            photo = photo,
            photos = list,
            initialIndex = startIdx,
            onDismiss = { lightboxPhoto = null },
            onKeep = onKeepPhoto,
            onTrash = onTrashPhoto,
            onToggleFavorite = onToggleFavorite,
            livePhotoSource = allPhotos
        )
    }
}

@Composable
private fun TreasureRecommendationActions(
    id: Long,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    @Composable fun accept(modifier: Modifier) {
        Box(
            modifier = modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(3.dp))
                .clickable(role = Role.Button, onClick = onAccept)
                .testTag("treasure_recommendation_accept_$id"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.action_add_treasure),
                style = DecoType.Action,
                color = DecoInkOnGround,
                textAlign = TextAlign.Center,
                modifier = Modifier.clip(RoundedCornerShape(3.dp))
                    .background(DecoGold.copy(alpha = 0.17f))
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            )
        }
    }
    @Composable fun decline(modifier: Modifier) {
        Box(
            modifier = modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(3.dp))
                .clickable(role = Role.Button, onClick = onDismiss)
                .testTag("treasure_recommendation_not_interested_$id"),
            contentAlignment = Alignment.Center
        ) {
            Text(stringResource(R.string.action_not_interested), style = DecoType.Action,
                color = DecoInkOnGround.copy(alpha = 0.76f), textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 4.dp))
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= (152f * LocalDensity.current.fontScale.coerceAtLeast(1f)).dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                accept(Modifier.weight(1.1f))
                decline(Modifier.weight(1f))
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                accept(Modifier.fillMaxWidth())
                decline(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun AnnualTreasureOverview(
    year: Int,
    groups: List<AnnualTreasureMonthGroup>,
    recommendations: List<TreasureRecommendation>,
    recommendationsGenerating: Boolean = false,
    onBack: () -> Unit,
    onTreasureRecommendation: (PhotoItemEntity) -> Unit,
    onRecommendationNotInterested: (PhotoItemEntity) -> Unit,
    onUndoRecommendationNotInterested: (Long) -> Unit,
    onPhotoClick: (PhotoItemEntity, List<PhotoItemEntity>) -> Unit,
    onOrganize: (() -> Unit)? = null
) {
    var showRecommendations by rememberSaveable(year) { mutableStateOf(false) }
    val recommendationsExpanded = groups.isEmpty() || showRecommendations
    val totalCount = groups.sumOf { it.photos.size }
    val continuousTreasurePhotos = remember(groups) { groups.flatMap { it.photos } }
    val monthAnchorIndices = remember(groups) {
        var nextIndex = 1
        buildMap {
            groups.forEach { group ->
                put(group.month, nextIndex)
                nextIndex += 1 + ((group.photos.size + 2) / 3)
            }
        }
    }
    val annualListState = rememberLazyListState()
    val activeMonth by remember(groups, monthAnchorIndices) {
        derivedStateOf {
            val firstVisible = annualListState.firstVisibleItemIndex
            groups.lastOrNull { (monthAnchorIndices[it.month] ?: Int.MAX_VALUE) <= firstVisible }?.month
                ?: groups.firstOrNull()?.month
        }
    }
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    var recentlyDismissedRecommendation by remember { mutableStateOf<PhotoItemEntity?>(null) }
    LaunchedEffect(recentlyDismissedRecommendation?.id) {
        if (recentlyDismissedRecommendation != null) {
            delay(4500)
            recentlyDismissedRecommendation = null
        }
    }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DecoGround)
            .pointerInput(Unit) { detectTapGestures {} }
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("annual_treasure_overview")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DecoBackLink(
                    parentLabel = stringResource(R.string.back_parent_year, year),
                    onClick = onBack,
                    testTag = "annual_treasure_back_button",
                    contentDescriptionText = stringResource(
                        R.string.back_to_cd,
                        stringResource(R.string.back_parent_year, year)
                    ),
                    focusRequester = focusRequester
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.annual_treasure_title, ganzhiOfYear(year)),
                        style = DecoType.Page,
                        color = DecoInkOnGround,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            totalCount == 1 -> stringResource(R.string.annual_treasure_single_summary)
                            totalCount > 1 -> stringResource(R.string.annual_treasure_summary, totalCount, groups.size)
                            recommendations.isNotEmpty() -> stringResource(R.string.annual_treasure_empty_with_recommendations)
                            else -> stringResource(R.string.annual_treasure_empty)
                        },
                        fontSize = 12.sp,
                        fontFamily = DecoDisplayFontFamily,
                        color = DecoInkOnGround.copy(alpha = 0.66f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (groups.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    groups.forEach { group ->
                        val selected = activeMonth == group.month
                        val chipShape = RoundedCornerShape(2.dp)
                        Box(
                            modifier = Modifier
                                .clip(chipShape)
                                .background(if (selected) DecoGold.copy(alpha = 0.16f) else Color.Transparent)
                                .border(
                                    0.8.dp,
                                    if (selected) DecoGold.copy(alpha = 0.78f) else DecoGold.copy(alpha = 0.30f),
                                    chipShape
                                )
                                .clickable {
                                    scope.launch {
                                        annualListState.animateScrollToItem(monthAnchorIndices[group.month] ?: 0)
                                    }
                                }
                                .testTag("annual_treasure_month_jump_${group.month}")
                        ) {
                            Text(
                                text = "${monthChineseName(group.month)} ${group.photos.size}",
                                fontFamily = DecoDataFontFamily,
                                fontSize = 11.sp,
                                letterSpacing = 0.6.sp,
                                color = if (selected) DecoGold else DecoInkOnGround.copy(alpha = 0.62f),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            LazyColumn(
                state = annualListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "annual_treasure_recommendations") {
                    if (recommendations.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (groups.isNotEmpty()) {
                                TextButton(
                                    onClick = { showRecommendations = !showRecommendations },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("annual_treasure_recommendations_toggle")
                                ) {
                                    Text(
                                        text = if (recommendationsExpanded) {
                                            stringResource(R.string.recommendations_collapse)
                                        } else {
                                            stringResource(R.string.recommendations_expand_count, recommendations.size)
                                        },
                                        color = DecoInkOnGround
                                    )
                                }
                            } else {
                                Text(
                                    text = stringResource(R.string.recommendations_title),
                                    style = DecoType.Section,
                                    color = DecoInkOnGround
                                )
                            }
                            if (recommendationsExpanded) {
                                if (recommendations.size == 1) {
                                    val recommendation = recommendations.first()
                                    val photo = recommendation.photo
                                    Surface(
                                        shape = RoundedCornerShape(3.dp),
                                        color = DecoMat.copy(alpha = 0.82f),
                                        border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.58f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("single_treasure_recommendation_card")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(104.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .border(0.9.dp, DecoGold.copy(alpha = 0.48f), RoundedCornerShape(2.dp))
                                                    .clickable { onPhotoClick(photo, listOf(photo)) }
                                                    .testTag("treasure_recommendation_${photo.id}")
                                            ) {
                                                PhotoArtwork(
                                                    photo = photo,
                                                    contentDescription = recommendation.reason,
                                                    showVideoBadge = true,
                                                    downsampleTier = ImageDownsampleTier.PREVIEW_CARD,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(7.dp)
                                            ) {
                                                Text(
                                                    text = recommendation.reason,
                                                    style = DecoType.Reading,
                                                    color = DecoInkOnGround,
                                                    maxLines = 3,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                TreasureRecommendationActions(
                                                    id = photo.id,
                                                    onAccept = { onTreasureRecommendation(photo) },
                                                    onDismiss = {
                                                        onRecommendationNotInterested(photo)
                                                        recentlyDismissedRecommendation = photo
                                                    }
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                                        val gap = 8.dp
                                        val actionCardWidth = 156f * LocalDensity.current.fontScale.coerceAtLeast(1f)
                                        val visibleCards = (maxWidth.value / actionCardWidth).toInt().coerceIn(1, 5)
                                        val cardWidth = ((maxWidth - gap * (visibleCards - 1)) / visibleCards)
                                            .coerceAtMost(260.dp)
                                        val recommendationListState = rememberLazyListState()
                                        LazyRow(
                                            modifier = Modifier.fillMaxWidth().testTag("treasure_recommendation_track"),
                                            state = recommendationListState,
                                            flingBehavior = rememberSnapFlingBehavior(recommendationListState, SnapPosition.Start),
                                            horizontalArrangement = Arrangement.spacedBy(gap)
                                        ) {
                                            itemsIndexed(recommendations, key = { _, item -> item.photo.id }) { _, recommendation ->
                                                val photo = recommendation.photo
                                                Column(
                                                    modifier = Modifier.width(cardWidth),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                                                            .clip(RoundedCornerShape(2.dp))
                                                            .border(0.9.dp, DecoGold.copy(alpha = 0.48f), RoundedCornerShape(2.dp))
                                                            .clickable(role = Role.Button) {
                                                                onPhotoClick(photo, recommendations.map { it.photo })
                                                            }
                                                            .testTag("treasure_recommendation_${photo.id}")
                                                    ) {
                                                        PhotoArtwork(
                                                            photo = photo,
                                                            contentDescription = recommendation.reason,
                                                            showVideoBadge = true,
                                                            downsampleTier = ImageDownsampleTier.PREVIEW_CARD,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    }
                                                    Text(
                                                        text = recommendation.reason,
                                                        style = DecoType.Reading,
                                                        color = DecoInkOnGround.copy(alpha = 0.72f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    TreasureRecommendationActions(
                                                        id = photo.id,
                                                        onAccept = { onTreasureRecommendation(photo) },
                                                        onDismiss = {
                                                            onRecommendationNotInterested(photo)
                                                            recentlyDismissedRecommendation = photo
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (groups.isEmpty()) {
                    item(key = "annual_treasure_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 56.dp, bottom = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(
                                when {
                                    recommendationsGenerating && recommendations.isEmpty() -> R.string.recommendations_generating
                                    recommendations.isNotEmpty() -> R.string.recommendations_empty_available
                                    else -> R.string.recommendations_empty_unavailable
                                }
                            ),
                                style = DecoType.Heading,
                                color = DecoInkOnGround,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(
                                    when {
                                        recommendationsGenerating && recommendations.isEmpty() -> R.string.recommendations_generating
                                        recommendations.isNotEmpty() -> R.string.recommendations_empty_hint_available
                                        else -> R.string.recommendations_empty_hint_unavailable
                                    }
                                ),
                                style = DecoType.Reading,
                                color = DecoInkOnGround.copy(alpha = 0.68f),
                                textAlign = TextAlign.Center
                            )
                            if (onOrganize != null) {
                                Spacer(modifier = Modifier.height(18.dp))
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .border(1.dp, DecoGold, RoundedCornerShape(3.dp))
                                        .clickable { onOrganize() }
                                        .padding(horizontal = 22.dp)
                                        .testTag("annual_treasure_empty_organize_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.annual_treasure_organize),
                                        style = DecoType.Action,
                                        color = DecoInkOnGround
                                    )
                                }
                            }
                        }
                    }
                }
                groups.forEach { group ->
                    item(key = "annual_treasure_month_${group.month}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = monthChineseName(group.month),
                                style = DecoType.Section,
                                color = DecoInkOnGround
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.annual_treasure_month_count, group.photos.size),
                                fontFamily = DecoDataFontFamily,
                                fontSize = 11.sp,
                                color = DecoGold,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Box(
                                modifier = Modifier
                                    .width(42.dp)
                                    .height(1.dp)
                                    .background(DecoGold.copy(alpha = 0.42f))
                            )
                        }
                    }

                    group.photos.chunked(3).forEachIndexed { rowIndex, rowPhotos ->
                        item(key = "annual_treasure_row_${group.month}_$rowIndex") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowPhotos.forEach { photo ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(2.dp))
                                            .border(0.8.dp, DecoGold.copy(alpha = 0.30f), RoundedCornerShape(2.dp))
                                            .clickable { onPhotoClick(photo, continuousTreasurePhotos) }
                                            .testTag("annual_treasure_photo_${photo.id}")
                                    ) {
                                        PhotoArtwork(
                                            photo = photo,
                                            contentDescription = stringResource(R.string.annual_treasure_month_cd, monthChineseName(group.month)),
                                            showVideoBadge = true,
                                            downsampleTier = ImageDownsampleTier.PREVIEW_CARD,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                repeat(3 - rowPhotos.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        recentlyDismissedRecommendation?.let { dismissed ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(2.dp))
                    .background(DecoGold.copy(alpha = 0.16f))
                    .border(0.8.dp, DecoGold.copy(alpha = 0.42f), RoundedCornerShape(2.dp))
                    .padding(start = 10.dp)
                    .testTag("treasure_recommendation_feedback_undo")
            ) {
                Text(
                    text = stringResource(R.string.recommendations_dismissed),
                    style = DecoType.Meta,
                    color = DecoInkOnGround.copy(alpha = 0.72f),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = stringResource(R.string.action_undo),
                    style = DecoType.Action,
                    color = DecoGold,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable {
                            onUndoRecommendationNotInterested(dismissed.id)
                            recentlyDismissedRecommendation = null
                        }
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .testTag("treasure_recommendation_undo_${dismissed.id}")
                )
            }
        }
    }
}

/* ============================================================
 * 画报书页 —— 左侧书脊铰链 3D 透视（基线参数原样保留）
 * ============================================================ */

private val DecoPageShape = RoundedCornerShape(3.dp)

@Composable
private fun DecoMonthPosterPage(
    page: MonthPageModel,
    readingAnchor: Long?,
    isCurrentPage: Boolean,
    pageOffsetProvider: () -> Float,
    animateBadge: Boolean,
    showGalleryMode: Boolean,
    onSwitchViewMode: (Boolean) -> Unit,
    timelineSortOrder: TimelineSortOrder,
    galleryColumns: Int,
    galleryZoomTier: GalleryZoomTier,
    onGalleryZoomTierChanged: (GalleryZoomTier) -> Unit,
    isSelectionMode: Boolean,
    selectedPhotoIds: Set<Long>,
    onToggleSelectPhotos: (List<PhotoItemEntity>) -> Unit,
    onLongPressSelectPhotos: (List<PhotoItemEntity>) -> Unit,
    expandedBurstIds: Set<String>,
    onToggleBurst: (String) -> Unit,
    onSelectBestInBurst: (String, Long) -> Unit,
    onKeepBestInBurst: (GalleryEntry.Burst, PhotoItemEntity) -> Unit,
    onTrashPhoto: (PhotoItemEntity) -> Unit,
    onPhotoClick: (PhotoItemEntity) -> Unit,
    onDayClick: (Int) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val useSparseEditorial = !showGalleryMode && page.totalPhotos in 1..3

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(if (isCurrentPage) 2f else 1f)
            .graphicsLayer {
                val pageOffset = pageOffsetProvider().coerceIn(-1f, 1f)
                val absOffset = pageOffset.absoluteValue.coerceIn(0f, 1f)
                // 左侧书脊硬装铰链：x=0.06f 销点、±20°、缩放/透明随偏移（基线原样，绘制期求值 0 重组）
                transformOrigin = TransformOrigin(0.06f, 0.5f)
                rotationY = (-pageOffset * 20f).coerceIn(-24f, 24f)
                val scale = lerp(1f, 0.92f, absOffset)
                scaleX = scale
                scaleY = scale
                alpha = lerp(1f, 0.76f, absOffset)
                cameraDistance = 26f * density
            }
            .shadow(
                elevation = 10.dp,
                shape = DecoPageShape,
                spotColor = if (isDark) Color.Black.copy(alpha = 0.55f) else DecoInkDeep.copy(alpha = 0.16f)
            )
            .clip(DecoPageShape)
            .background(DecoMat)
            .border(1.dp, DecoGold.copy(alpha = 0.55f), DecoPageShape)
    ) {
        // 书脊阴影
        Box(
            modifier = Modifier
                .width(14.dp)
                .fillMaxHeight()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Black.copy(alpha = if (isDark) 0.32f else 0.18f),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 月份牌：金双框月照片画片（外 1.5dp 金 + 3dp 内衬 + 1dp 弱金 + 9dp mat 呼吸边，原型 GoldFrame inset:9）
            // 画廊视图省略头部大图：网格直接从元信息行下开始（月历态保留画片）
            if (!showGalleryMode) {
                if (useSparseEditorial) {
                    SparseMonthEditorialHeader(page = page)
                } else DecoGoldFrame(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(188.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        // mat 衬边：照片不抵 1dp 弱金线（deco-app.html:312 inset:9 留白）
                        .padding(9.dp)
                ) {
                    val cover = page.coverPhoto
                    if (cover != null) {
                        PhotoArtwork(
                            photo = cover,
                            contentDescription = stringResource(R.string.flipbook_month_cover_cd, page.month),
                            showVideoBadge = false,
                            downsampleTier = ImageDownsampleTier.PREVIEW_CARD,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize().background(DecoGround))
                    }

                    // 压字暗 scrim（可读性红线）：左 0.62 → 中透明 → 底 0.94
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    0f to DecoScrimInk.copy(alpha = 0.62f),
                                    0.52f to DecoScrimInk.copy(alpha = 0f),
                                    1f to DecoScrimInk.copy(alpha = 0.16f)
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to DecoScrimInk.copy(alpha = 0f),
                                    0.45f to DecoScrimInk.copy(alpha = 0f),
                                    1f to DecoScrimInk.copy(alpha = 0.94f)
                                )
                            )
                    )
                    // 放射太阳纹（24 扇形 × 6.5°，alpha 0.13，压在左下角）
                    val rayGold = DecoGold
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithCache {
                                val rayRadius = 200.dp.toPx() / 2f
                                val sunCenter = Offset(70.dp.toPx(), size.height - 78.dp.toPx())
                                onDrawBehind {
                                    repeat(24) { i ->
                                        drawArc(
                                            color = rayGold.copy(alpha = 0.13f),
                                            startAngle = i * 15f,
                                            sweepAngle = 6.5f,
                                            useCenter = true,
                                            topLeft = Offset(sunCenter.x - rayRadius, sunCenter.y - rayRadius),
                                            size = Size(rayRadius * 2f, rayRadius * 2f)
                                        )
                                    }
                                }
                            }
                    )

                    // 美术字月份（错位阴影 2/4/6dp）+ 干支纪年副标；照片暗部用纸黄
                    val monthYearContentDescription = stringResource(R.string.flipbook_month_year_cd, page.year, page.month)
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 12.dp, bottom = 8.dp)
                            .semantics(mergeDescendants = true) {
                                contentDescription = monthYearContentDescription
                            }
                    ) {
                        DecoArtText(
                            text = monthEnglishName(page.month),
                            fontSize = 38.sp,
                            color = DecoPaperCream
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.flipbook_ganzhi_year, ganzhiOfYear(page.year)),
                            fontSize = 13.sp,
                            fontFamily = DecoDisplayFontFamily,
                            letterSpacing = 1.sp,
                            fontWeight = FontWeight.Medium,
                            color = DecoPaperCream.copy(alpha = 0.95f),
                            style = TextStyle(
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.55f),
                                    offset = Offset(1.5f, 1.5f),
                                    blurRadius = 2f
                                )
                            ),
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }

                    // 归档印记：朱红方章（基线 CleanedCompletionBadge 等价迁移）
                    if (page.isCleaned) {
                        DecoMonthArchiveSeal(
                            month = page.month,
                            freedBytes = page.stamp?.freedBytes ?: 0L,
                            animateEntry = animateBadge,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .testTag("month_cleaned_stamp_${page.month}")
                        )
                    }
                }
            }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 元信息行 + 归档释放量（画廊态附基线缩放档位切换）
            val metaTotalTemplate = stringResource(R.string.flipbook_meta_total)
            val metaVideosTemplate = stringResource(R.string.flipbook_meta_videos)
            val metaBurstsTemplate = stringResource(R.string.flipbook_meta_bursts)
            val editorialMetaLine = remember(page.totalPhotos, page.videoCount, page.burstGroupCount, metaTotalTemplate, metaVideosTemplate, metaBurstsTemplate) {
                buildString {
                    append(metaTotalTemplate.replace("%1\$d", page.totalPhotos.toString()))
                    if (page.videoCount > 0) append(metaVideosTemplate.replace("%1\$d", page.videoCount.toString()))
                    if (page.burstGroupCount > 0) append(metaBurstsTemplate.replace("%1\$d", page.burstGroupCount.toString()))
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = editorialMetaLine,
                    fontFamily = DecoDisplayFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = DecoInkOnGround.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (page.isCleaned) {
                    val freedBytes = page.stamp?.freedBytes ?: 0L
                    Text(
                        text = if (freedBytes > 0L) stringResource(R.string.stamp_staged_size, formatStorageSize(freedBytes)) else stringResource(R.string.stamp_cleaned),
                        fontFamily = DecoDisplayFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = DecoGold,
                        maxLines = 1
                    )
                }
                if (showGalleryMode && page.totalPhotos > 0) {
                    Spacer(modifier = Modifier.width(4.dp))
                    GalleryZoomTierIconButton(
                        currentTier = galleryZoomTier,
                        onClick = {
                            onGalleryZoomTierChanged(galleryZoomTier.nextByTap(galleryColumns))
                        },
                        visualSize = 34.dp,
                        modifier = Modifier.testTag("flipbook_waterfall_toggle_${page.month}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (page.totalPhotos == 0) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    DecoIcon(
                        kind = DecoIconKind.CALENDAR,
                        color = DecoGold.copy(alpha = 0.55f),
                        iconSize = 42.dp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.flipbook_empty_month, monthChineseName(page.month)),
                        fontSize = 15.sp,
                        fontFamily = DecoDisplayFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = DecoInkOnGround,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.flipbook_empty_month_hint),
                        fontSize = 14.sp,
                        color = DecoInkOnGround.copy(alpha = 0.64f),
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                // 月历 ↔ 画廊切换（基线滑动过渡逻辑原样保留）
                AnimatedContent(
                    targetState = showGalleryMode,
                    transitionSpec = {
                        val enter = fadeIn(tween(MotionTokens.FADE_IN_MS, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(MotionTokens.FADE_IN_MS, easing = FastOutSlowInEasing)) { width ->
                                if (targetState) width / 14 else -width / 14
                            }
                        val exit = fadeOut(tween(MotionTokens.FADE_OUT_MS)) +
                            slideOutHorizontally(tween(MotionTokens.FADE_OUT_MS, easing = FastOutSlowInEasing)) { width ->
                                if (targetState) -width / 16 else width / 16
                            }
                        enter togetherWith exit
                    },
                    label = "flipbook_calendar_gallery_switch",
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) { galleryActive ->
                    if (galleryActive) {
                        val monthGalleryEntries = remember(page.photos, timelineSortOrder) {
                            com.example.ui.domain.LibraryDerivationEngine.buildGalleryEntries(
                                photos = page.photos.filter { it.photoStatus != PhotoStatus.TRASHED },
                                sortOrder = timelineSortOrder
                            )
                        }

                        BurstGalleryGrid(
                            entries = monthGalleryEntries,
                            readingAnchor = readingAnchor,
                            expandedBurstIds = expandedBurstIds,
                            onToggleBurst = onToggleBurst,
                            onSelectBestInBurst = onSelectBestInBurst,
                            onKeepBestInBurst = onKeepBestInBurst,
                            onTrashSinglePhoto = onTrashPhoto,
                            onPhotoClick = onPhotoClick,
                            columns = galleryColumns.coerceIn(3, 4),
                            contentPadding = PaddingValues(
                                top = 4.dp,
                                bottom = if (isSelectionMode) 82.dp else 4.dp
                            ),
                            isSelectionMode = isSelectionMode,
                            selectedPhotoIds = selectedPhotoIds,
                            onToggleSelectPhotos = onToggleSelectPhotos,
                            onLongPressSelectPhotos = onLongPressSelectPhotos,
                            zoomTier = galleryZoomTier,
                            onZoomTierChanged = onGalleryZoomTierChanged,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("flipbook_month_gallery_${page.month}")
                        )
                    } else {
                        // 稀疏月份不再让两三张照片缩进月历角落：主照片承担版面重心，其余照片与日期在下方呼应。
                        if (useSparseEditorial) {
                            SparseMonthEditorialLayout(
                                page = page,
                                onPhotoClick = onPhotoClick,
                                onDayClick = onDayClick,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            // 月历格：周一开头，有媒体嵌封面缩略、已清盖朱红星章
                            MonthCalendarGrid(
                                page = page,
                                onDayClick = onDayClick,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }

        // 翻页暗角（绘制期求值 0 重组）
        val turnShadeColor = if (isDark) Color.Black else DecoInkDeep
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val absOffset = pageOffsetProvider().absoluteValue.coerceIn(0f, 1f)
                    alpha = if (absOffset > 0.02f) {
                        (absOffset * if (isDark) 0.24f else 0.12f).coerceIn(0f, 0.26f)
                    } else {
                        0f
                    }
                }
                .background(turnShadeColor)
        )
    }
}

/* ============================================================
 * 稀疏月份内页 —— 主照片承担版面重心，伴生照片与日期在下方呼应
 * ============================================================ */

@Composable
private fun SparseMonthEditorialHeader(page: MonthPageModel) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 4.dp)
            .testTag("sparse_month_header_${page.month}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom
        ) {
            DecoArtText(
                text = monthEnglishName(page.month),
                fontSize = 34.sp,
                color = DecoInkOnGround
            )
            Spacer(modifier = Modifier.width(9.dp))
            Text(
                text = monthChineseName(page.month),
                fontFamily = DecoDisplayFontFamily,
                fontSize = 18.sp,
                color = DecoGold,
                modifier = Modifier.padding(bottom = 4.dp),
                maxLines = 1
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = stringResource(R.string.flipbook_ganzhi_year, ganzhiOfYear(page.year)),
                style = DecoType.Data,
                color = DecoInkOnGround.copy(alpha = 0.58f),
                modifier = Modifier.padding(bottom = 5.dp),
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(DecoGold.copy(alpha = 0.62f), DecoGold.copy(alpha = 0.08f))
                    )
                )
        )
    }
}

@Composable
private fun SparseMonthEditorialLayout(
    page: MonthPageModel,
    onPhotoClick: (PhotoItemEntity) -> Unit,
    onDayClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val visiblePhotos = remember(page.photos) {
        page.photos
            .filter { it.photoStatus != PhotoStatus.TRASHED }
            .sortedBy { it.takenAtMillis }
    }
    val hero = page.coverPhoto?.takeIf { cover -> visiblePhotos.any { it.id == cover.id } }
        ?: visiblePhotos.firstOrNull()
        ?: return
    val companions = visiblePhotos.filter { it.id != hero.id }.take(2)

    BoxWithConstraints(modifier = modifier) {
        val landscape = maxWidth > maxHeight
        if (landscape) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SparseMonthHeroFrame(
                    page = page,
                    photo = hero,
                    onPhotoClick = onPhotoClick,
                    modifier = Modifier
                        .weight(if (companions.isEmpty()) 1f else 1.38f)
                        .fillMaxHeight()
                )
                if (companions.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        companions.forEach { photo ->
                            SparseMonthCompanionItem(
                                page = page,
                                photo = photo,
                                onPhotoClick = onPhotoClick,
                                onDayClick = onDayClick,
                                landscape = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            )
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SparseMonthHeroFrame(
                    page = page,
                    photo = hero,
                    onPhotoClick = onPhotoClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
                if (companions.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        companions.forEach { photo ->
                            SparseMonthCompanionItem(
                                page = page,
                                photo = photo,
                                onPhotoClick = onPhotoClick,
                                onDayClick = onDayClick,
                                landscape = false,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat((2 - companions.size).coerceAtLeast(0)) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SparseMonthHeroFrame(
    page: MonthPageModel,
    photo: PhotoItemEntity,
    onPhotoClick: (PhotoItemEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val frameShape = RoundedCornerShape(2.dp)
    Box(
        modifier = modifier
            .clip(frameShape)
            .border(1.dp, DecoGold.copy(alpha = 0.48f), frameShape)
            .clickable(role = Role.Button) { onPhotoClick(photo) }
            .testTag("sparse_month_hero_${page.month}")
    ) {
        PhotoArtwork(
            photo = photo,
            contentDescription = photo.caption,
            showVideoBadge = true,
            downsampleTier = ImageDownsampleTier.PREVIEW_CARD,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.58f to Color.Transparent,
                        1f to DecoScrimInk.copy(alpha = 0.78f)
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = photo.caption.ifBlank { photo.locationName ?: stringResource(R.string.caption_day, page.month, photo.day) },
                style = DecoType.Reading,
                color = DecoPaperCream,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.caption_day, page.month, photo.day),
                style = DecoType.Data,
                color = DecoGold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SparseMonthCompanionItem(
    page: MonthPageModel,
    photo: PhotoItemEntity,
    onPhotoClick: (PhotoItemEntity) -> Unit,
    onDayClick: (Int) -> Unit,
    landscape: Boolean,
    modifier: Modifier = Modifier
) {
    val frameShape = RoundedCornerShape(2.dp)
    val photoFrame: @Composable (Modifier) -> Unit = { frameModifier ->
        Box(
            modifier = frameModifier
                .clip(frameShape)
                .border(0.8.dp, DecoGold.copy(alpha = 0.34f), frameShape)
                .clickable(role = Role.Button) { onPhotoClick(photo) }
                .testTag("sparse_month_companion_${photo.id}")
        ) {
            PhotoArtwork(
                photo = photo,
                contentDescription = photo.caption,
                showVideoBadge = true,
                downsampleTier = ImageDownsampleTier.PREVIEW_CARD,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
    val dateText: @Composable (Modifier) -> Unit = { textModifier ->
        Text(
            text = stringResource(R.string.caption_day, page.month, photo.day),
            style = DecoType.Data,
            color = DecoGold,
            maxLines = 1,
            modifier = textModifier
                .heightIn(min = 32.dp)
                .clickable(role = Role.Button) { onDayClick(photo.day) }
                .padding(vertical = 6.dp)
                .testTag("sparse_month_day_${page.month}_${photo.day}")
        )
    }
    val locationText: @Composable (Modifier) -> Unit = { textModifier ->
        Text(
            text = photo.locationName ?: photo.caption,
            style = DecoType.Meta,
            color = DecoInkOnGround.copy(alpha = 0.62f),
            maxLines = if (landscape) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            modifier = textModifier
        )
    }

    if (landscape) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            photoFrame(
                Modifier
                    .fillMaxWidth(0.44f)
                    .aspectRatio(1f)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                dateText(Modifier)
                locationText(Modifier)
            }
        }
    } else {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            photoFrame(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                dateText(Modifier)
                locationText(Modifier.weight(1f))
            }
        }
    }
}

/* ============================================================
 * 月历格（周一开头 —— 基线布局逻辑原样，画报金框视觉）
 * ============================================================ */

@Composable
private fun MonthCalendarGrid(
    page: MonthPageModel,
    onDayClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val weekHeaders = listOf("一", "二", "三", "四", "五", "六", "日")
    val (leadingBlanks, daysInMonth) = remember(page.year, page.month) {
        val cal = Calendar.getInstance().apply { set(page.year, page.month - 1, 1) }
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val mondayBasedOffset = if (dayOfWeek == Calendar.SUNDAY) 6 else dayOfWeek - 2
        mondayBasedOffset to cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    val totalCells = leadingBlanks + daysInMonth
    val rows = (totalCells + 6) / 7

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(2.dp))
            .background(DecoGold.copy(alpha = 0.07f))
            .border(1.dp, DecoGold.copy(alpha = 0.40f), RoundedCornerShape(2.dp))
            .padding(horizontal = 7.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            weekHeaders.forEach { dayName ->
                Text(
                    text = dayName,
                    fontFamily = DecoDisplayFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = DecoInkOnGround.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        for (r in 0 until rows) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (c in 0 until 7) {
                    val cellIndex = r * 7 + c
                    val dayNum = cellIndex - leadingBlanks + 1
                    if (dayNum in 1..daysInMonth) {
                        val dayPhotos = page.photosByDay[dayNum].orEmpty()
                        val isDayCleaned = dayNum in page.cleanedDays
                        CalendarDaySlot(
                            month = page.month,
                            day = dayNum,
                            itemsCount = dayPhotos.size,
                            hasVideo = dayPhotos.any { it.isVideo },
                            coverPhoto = dayPhotos.firstOrNull(),
                            isCleanedStar = isDayCleaned,
                            onClick = { if (dayPhotos.isNotEmpty()) onDayClick(dayNum) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("calendar_day_${page.month}_$dayNum")
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDaySlot(
    month: Int,
    day: Int,
    itemsCount: Int,
    hasVideo: Boolean,
    coverPhoto: PhotoItemEntity?,
    isCleanedStar: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasPhoto = coverPhoto != null
    val dayDesc = if (hasPhoto) stringResource(R.string.calendar_day_with_media_cd, month, day, itemsCount) else stringResource(R.string.calendar_day_empty_cd, month, day)
    // Calendar numerals live inside fixed-density cells; keep their rendered size stable so
    // large system fonts do not make adjacent date/count badges collide.
    val calendarFontScale = LocalDensity.current.fontScale
    val denseLabelCompensation = if (calendarFontScale > 1f) 1f / calendarFontScale else 1f
    val denseLabelSize = 12.sp * denseLabelCompensation
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(2.dp))
            .then(
                when {
                    isCleanedStar -> Modifier.border(1.2.dp, DecoGold.copy(alpha = 0.90f), RoundedCornerShape(2.dp))
                    hasPhoto -> Modifier.border(1.dp, DecoGold.copy(alpha = 0.70f), RoundedCornerShape(2.dp))
                    else -> Modifier.border(0.8.dp, DecoGold.copy(alpha = 0.16f), RoundedCornerShape(2.dp))
                }
            )
            .semantics(mergeDescendants = true) { contentDescription = dayDesc }
            .clickable(enabled = hasPhoto, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (coverPhoto != null) {
            PhotoArtwork(
                photo = coverPhoto,
                contentDescription = stringResource(R.string.calendar_day_media_cd, day),
                showVideoBadge = false,
                downsampleTier = ImageDownsampleTier.MICRO_THUMB,
                targetSizePx = 144,
                modifier = Modifier.fillMaxSize()
            )
            // 压字暗 scrim（可读性红线）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(DecoScrimInk.copy(alpha = 0.30f))
            )
        }

        // 有照片时日号垫墨色小签（与右下计数签同语法），避免压在杂乱画面上不可读
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(3.dp)
                .then(
                    if (hasPhoto) {
                        Modifier
                            .clip(RoundedCornerShape(1.dp))
                            .background(DecoScrimInk.copy(alpha = 0.62f))
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = if (hasPhoto) 3.dp else 1.dp, vertical = 1.dp)
        ) {
            Text(
                text = day.toString(),
                fontFamily = DecoDataFontFamily,
                fontSize = denseLabelSize,
                fontWeight = if (hasPhoto) FontWeight.Bold else FontWeight.Normal,
                color = if (hasPhoto) DecoPaperCream else DecoInkOnGround.copy(alpha = 0.62f)
            )
        }

        if (hasVideo && !isCleanedStar) {
            DecoIcon(
                kind = DecoIconKind.PLAY,
                color = DecoPaperCream,
                iconSize = 12.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(3.dp)
            )
        }

        if (isCleanedStar) {
            // 朱红星章：方章朱红底 + 金描边 + 纸黄星（基线"已整理星标"语义保留）
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(2.dp)
                    .size(14.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(DecoVerm)
                    .border(0.8.dp, DecoGold.copy(alpha = 0.85f), RoundedCornerShape(1.dp)),
                contentAlignment = Alignment.Center
            ) {
                DecoIcon(
                    kind = DecoIconKind.STAR,
                    color = DecoPaperCream,
                    selected = true,
                    iconSize = 9.dp,
                    contentDescription = stringResource(R.string.cleaned_star_cd)
                )
            }
        } else if (itemsCount > 1) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(DecoScrimInk.copy(alpha = 0.88f))
                    .border(0.5.dp, DecoPaperCream.copy(alpha = 0.28f), RoundedCornerShape(1.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = "$itemsCount",
                    fontFamily = DecoDataFontFamily,
                    fontSize = denseLabelSize,
                    fontWeight = FontWeight.Bold,
                    color = DecoPaperCream,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/* ============================================================
 * 画报构件（屏内私有）：金双框 / 太阳纹 / 美术字
 * （纸面地 / 方章 / 朱红通栏收敛到 components/GlassSurface 共享版）
 * ============================================================ */

/** 金双线画框：外 1.5dp 金 + 3dp 内衬 + 1dp 弱金（原型 GoldFrame） */
@Composable
private fun DecoGoldFrame(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val gold = DecoGold
    Box(modifier = modifier.border(1.5.dp, gold, RoundedCornerShape(3.dp))) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(8.dp)
                .clip(RoundedCornerShape(2.dp))
                .border(1.dp, gold.copy(alpha = 0.40f), RoundedCornerShape(2.dp))
        ) {
            content()
        }
    }
}

/** 美术字：EditorialSerif Bold(700) + 2/4/6dp 错位阴影（原型 artShadow；家族无 900 字面，900 请求回落 Bold） */
@Composable
private fun DecoArtText(
    text: String,
    fontSize: TextUnit,
    color: Color,
    modifier: Modifier = Modifier
) {
    val verm = DecoVerm
    val baseStyle = TextStyle(
        fontFamily = EditorialSerifFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = fontSize,
        lineHeight = fontSize,
        letterSpacing = 0.5.sp
    )
    Box(modifier = modifier) {
        Text(
            text = text,
            style = baseStyle.copy(color = Color.Black.copy(alpha = 0.35f)),
            modifier = Modifier.offset(x = 6.dp, y = 6.dp)
        )
        Text(
            text = text,
            style = baseStyle.copy(color = verm.copy(alpha = 0.60f)),
            modifier = Modifier.offset(x = 4.dp, y = 4.dp)
        )
        Text(
            text = text,
            style = baseStyle.copy(color = Color.Black.copy(alpha = 0.55f)),
            modifier = Modifier.offset(x = 2.dp, y = 2.dp)
        )
        Text(text = text, style = baseStyle.copy(color = color))
    }
}

// 方章按钮收敛到共享组件 com.example.ui.components.DecoSealButton（衬线金墨字 + 48dp 命中区）

/** 朱红归档方章：朱红底 + 金描边 + 纸黄字（基线 CleanedCompletionBadge 语义等价迁移） */
@Composable
private fun DecoMonthArchiveSeal(
    month: Int,
    freedBytes: Long,
    animateEntry: Boolean,
    modifier: Modifier = Modifier
) {
    val verm = DecoVerm
    val gold = DecoGold
    val cream = DecoPaperCream
    val scale = remember(month, animateEntry) { Animatable(if (animateEntry) 1.6f else 1f) }
    val alpha = remember(month, animateEntry) { Animatable(if (animateEntry) 0f else 1f) }

    LaunchedEffect(month, animateEntry) {
        if (animateEntry) {
            alpha.animateTo(1f, spring(stiffness = Spring.StiffnessMedium))
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    val statusDesc = if (freedBytes > 0L) {
        stringResource(R.string.stamp_month_staged, month, formatStorageSize(freedBytes))
    } else {
        stringResource(R.string.month_cleaned_all_kept, month)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp),
        modifier = modifier
            .semantics(mergeDescendants = true) { contentDescription = statusDesc }
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
                rotationZ = -4f
            }
            .clip(RoundedCornerShape(2.dp))
            .background(verm)
            .border(1.dp, gold.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
            .padding(horizontal = 7.dp, vertical = 5.dp)
    ) {
        DecoIcon(
            kind = DecoIconKind.STAR,
            color = cream,
            selected = true,
            iconSize = 11.dp
        )
        Text(
            text = stringResource(R.string.month_cleaned_label),
            fontSize = 12.sp,
            fontFamily = DecoDisplayFontFamily,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = cream
        )
    }
}

/**
 * 年鉴顶栏的文字动作：多选 / 回顾 / 珍藏。原来是三枚两字方章，和返回章挤成一排印章，
 * 读不出哪个是导航、哪个是工具。方章只留作状态标记，这里改成墨色导航字；
 * 只有「珍藏」用金色，因为金色在全应用只代表珍藏与选中。
 */
@Composable
private fun FlipbookHeaderAction(
    label: String,
    onClick: () -> Unit,
    testTag: String,
    contentDescriptionText: String,
    accent: Boolean = false
) {
    androidx.compose.material3.TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 8.dp),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .semantics { contentDescription = contentDescriptionText }
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = DecoType.Navigation,
            color = if (accent) DecoGold else DecoInkOnGround
        )
    }
}
