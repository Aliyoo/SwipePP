package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CompressionPreset
import com.example.data.ImageFormat
import com.example.data.MediaSubtype
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.ResolvedGeoLocation
import com.example.data.SameDayLocationMatch
import com.example.data.SimilarityGroupEntity
import com.example.data.inferSameDayLocations
import com.example.sensor.rememberHapticEngine
import com.example.ui.DateRangeFilter
import com.example.ui.FlipYearUiState
import com.example.ui.GalleryEntry
import com.example.ui.LocalFloatingDockInset
import com.example.ui.MediaFilter
import com.example.ui.SemanticSearchResult
import com.example.ui.SemanticIndexScope
import com.example.ui.SemanticSearchStatus
import com.example.ui.TimelineSearchQuery
import com.example.ui.components.BatchCompressBottomSheet
import com.example.ui.components.BatchLocationEditorSheet
import com.example.ui.components.BurstGalleryGrid
import com.example.ui.components.ContinueCleanupCard
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoPaperGround
import com.example.ui.components.GalleryActionButton
import com.example.ui.components.GalleryButtonTone
import com.example.ui.components.GallerySmartFilter
import com.example.ui.components.displayLabel
import com.example.ui.components.GalleryZoomTier
import com.example.ui.components.GalleryZoomTierIconButton
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.PhotoDetailLightbox
import com.example.ui.components.formatStorageSize
import com.example.ui.components.TimelineDateRangePickerDialog
import com.example.ui.components.TimelineGlobalSearchBar
import com.example.ui.domain.defaultSimilarityCleanupTargets
import com.example.ui.components.TimelineSearchFilterSheet
import com.example.ui.components.defaultGalleryZoomTier
import com.example.ui.buildSearchHitExplanation
import com.example.ui.countDescriptiveTagMatches
import com.example.ui.extractDescriptiveKeywordTags
import com.example.ui.filterGalleryEntriesBySearch
import com.example.ui.filterTreasuredGalleryEntries
import com.example.ui.parseTimelineKeywordForEntries
import com.example.ui.splitWeakSemanticOnlyEntries
import com.example.ui.screens.cleaner.PhotoComparisonSheet
import com.example.ui.screens.gallery.BulkMoveDestinationSheet
import com.example.ui.screens.gallery.FloatingBulkActionBar
import com.example.ui.screens.gallery.GalleryMoreBatchActionsSheet
import com.example.ui.screens.gallery.GallerySelectionTopBar
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.DecoDisplayFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.util.Calendar

private const val LARGE_PHOTO_THRESHOLD_BYTES = 3_000_000L

/* ---- 摩登画报 · 画廊屏一次性装饰（design-demos/deco-app.html 画廊屏语言） ---- */
/** 栏目线金渐变（跟随主题金令牌，浅暗两套都成立） */
@Composable
private fun galleryMonthRuleBrush(): Brush = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to DecoGold.copy(alpha = 0f),
        0.15f to DecoGold.copy(alpha = 0.66f),
        0.85f to DecoGold.copy(alpha = 0.66f),
        1.0f to DecoGold.copy(alpha = 0f)
    )
)
private val GalleryTileOutline = RoundedCornerShape(3.dp)
private val GallerySealShape = RoundedCornerShape(3.dp)
private const val DECO_FULL_ART_SHADOW_MIN_SP = 36f

/**
 * 美术字标题：DecoDisplay Bold + artShadow 三层错位影（随字号等比：
 * 黑 0.024em → 朱红 0.049em → 软模糊 0.073em，同 VaultArtText，deco-app.html:140 artShadow）。
 */
@Composable
private fun DecoArtTitle(
    text: String,
    fontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier
) {
    val verm = DecoVerm
    val density = LocalDensity.current
    fun emOffset(ratio: Float): androidx.compose.ui.unit.Dp = with(fontSize) { value * ratio }.dp
    val blurShadow = remember(fontSize, density) {
        Shadow(
            color = Color.Black.copy(alpha = 0.35f),
            offset = with(density) { Offset(emOffset(0.073f).toPx(), emOffset(0.073f).toPx()) },
            blurRadius = with(density) { emOffset(0.17f).toPx() }
        )
    }
    val vermOffset = remember(fontSize, density) { emOffset(0.049f) }
    val inkOffset = remember(fontSize, density) { emOffset(0.024f) }
    val baseStyle = TextStyle(
        fontFamily = DecoDisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = fontSize,
        letterSpacing = 0.8.sp
    )
    // 三层错位影只给 ≥36sp 展示级大字；常规页眉仅保留一层清爽朱红错位（无黑影、无模糊），
    // 避免浅色纸地上中小字号叠影发虚发脏
    val fullArtShadow = fontSize.value >= DECO_FULL_ART_SHADOW_MIN_SP
    Box(modifier) {
        // 错位阴影层对无障碍隐藏，仅顶层正稿参与语义（同 VaultArtText）
        if (fullArtShadow) {
            Text(
                text = text,
                color = Color.Transparent,
                style = baseStyle.copy(shadow = blurShadow),
                modifier = Modifier.clearAndSetSemantics { }
            )
        }
        Text(
            text = text,
            color = verm.copy(alpha = if (fullArtShadow) 0.60f else 0.42f),
            style = baseStyle,
            modifier = Modifier
                .offset(x = vermOffset, y = vermOffset)
                .clearAndSetSemantics { }
        )
        if (fullArtShadow) {
            Text(
                text = text,
                color = Color.Black.copy(alpha = 0.55f),
                style = baseStyle,
                modifier = Modifier
                    .offset(x = inkOffset, y = inkOffset)
                    .clearAndSetSemantics { }
            )
        }
        Text(
            text = text,
            color = DecoInkOnGround,
            style = baseStyle
        )
    }
}

/** 金边跳签（选中金底 + 内衬字，未选中金描边透明底） */
@Composable
private fun GalleryDecoJumpTag(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(3.dp),
        color = if (selected) DecoGold else Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) DecoGold else DecoGold.copy(alpha = 0.5f)
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            content = content
        )
    }
}



private inline fun GalleryEntry.anyPhoto(predicate: (PhotoItemEntity) -> Boolean): Boolean {
    return when (this) {
        is GalleryEntry.Single -> predicate(photo)
        is GalleryEntry.Burst -> photos.any(predicate)
    }
}

internal fun filterGalleryEntriesBySmartAndAlbum(
    allEntries: List<GalleryEntry>,
    smartFilter: GallerySmartFilter,
    selectedAlbum: String?,
    burstEntries: List<GalleryEntry.Burst>? = null,
    treasuredEntries: List<GalleryEntry>? = null,
    largePhotoEntries: List<GalleryEntry>? = null,
    missingLocationEntries: List<GalleryEntry>? = null
): List<GalleryEntry> {
    val base = when (smartFilter) {
        GallerySmartFilter.ALL -> allEntries
        GallerySmartFilter.TREASURED -> treasuredEntries ?: filterTreasuredGalleryEntries(allEntries)
        GallerySmartFilter.BURSTS -> burstEntries ?: allEntries.filterIsInstance<GalleryEntry.Burst>()
        GallerySmartFilter.LARGE_PHOTOS -> largePhotoEntries ?: allEntries.filter { entry ->
            when (entry) {
                is GalleryEntry.Single -> !entry.photo.isVideo && entry.photo.fileSizeBytes >= LARGE_PHOTO_THRESHOLD_BYTES
                is GalleryEntry.Burst -> entry.photos.any { !it.isVideo && it.fileSizeBytes >= LARGE_PHOTO_THRESHOLD_BYTES }
            }
        }
        GallerySmartFilter.MISSING_LOCATION -> missingLocationEntries ?: allEntries.filter { entry ->
            when (entry) {
                is GalleryEntry.Single ->
                    entry.photo.locationName.isNullOrBlank() || entry.photo.latitude == null || entry.photo.longitude == null
                is GalleryEntry.Burst ->
                    entry.photos.any { it.locationName.isNullOrBlank() || it.latitude == null || it.longitude == null }
            }
        }
        GallerySmartFilter.LIVE_PHOTOS -> allEntries.filter { entry -> entry.anyPhoto { it.isLivePhoto } }
        GallerySmartFilter.ANIMATED_IMAGES -> allEntries.filter { entry -> entry.anyPhoto { it.isAnimated } }
        GallerySmartFilter.SCREENSHOTS -> allEntries.filter { entry ->
            entry.anyPhoto {
                it.mediaSubtypeKind in setOf(MediaSubtype.SCREENSHOT, MediaSubtype.LONG_SCREENSHOT, MediaSubtype.SCREEN_RECORD)
            }
        }
        GallerySmartFilter.SPECIAL_FORMATS -> allEntries.filter { entry ->
            entry.anyPhoto { it.imageFormatKind in setOf(ImageFormat.HEIC, ImageFormat.AVIF, ImageFormat.RAW) }
        }
        GallerySmartFilter.SIMILAR_PHOTOS -> emptyList()
    }
    return if (selectedAlbum == null) {
        base
    } else {
        base.filter { entry ->
            when (entry) {
                is GalleryEntry.Single -> entry.photo.bucketName == selectedAlbum
                is GalleryEntry.Burst -> entry.photos.any { it.bucketName == selectedAlbum }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
fun GalleryScreen(
    uiState: FlipYearUiState,
    onSelectBestInBurst: (groupId: String, photoId: Long) -> Unit,
    onKeepBestInBurst: (GalleryEntry.Burst, PhotoItemEntity) -> Unit,
    onKeepPhoto: (PhotoItemEntity, Boolean) -> Unit,
    onTrashPhoto: (PhotoItemEntity) -> Unit,
    onLoadDemoArchive: () -> Unit,
    onBulkTrashPhotos: (List<PhotoItemEntity>) -> Unit = {},
    canActOnSelection: (List<PhotoItemEntity>, Int) -> Boolean = { _, _ -> true },
    onBulkKeepPhotos: (List<PhotoItemEntity>, Boolean) -> Unit = { _, _ -> },
    onBulkMovePhotos: (List<PhotoItemEntity>, String?, Int?, Int?) -> Unit = { _, _, _, _ -> },
    onBatchCompress: (List<PhotoItemEntity>, CompressionPreset) -> Unit = { _, _ -> },
    onBatchManualLocation: (List<PhotoItemEntity>, String, Double, Double, Boolean) -> Unit = { _, _, _, _, _ -> },
    onBatchSameDayLocation: (List<SameDayLocationMatch>, Boolean) -> Unit = { _, _ -> },
    onGeocodeLocation: suspend (String) -> ResolvedGeoLocation? = { null },
    semanticIndexScope: SemanticIndexScope = SemanticIndexScope(includeDevice = true),
    semanticIndexRowsRevision: Flow<Long> = flowOf(0L),
    isGalleryActive: Boolean = true,
    onComputeSemanticSearchResult: suspend (String, SemanticIndexScope) -> SemanticSearchResult = { _, _ -> SemanticSearchResult() },
    onRetryPictureIndex: () -> Unit = {},
    onContinuePictureIndex: () -> Unit = {},
    onGalleryExit: () -> Unit = {},
    onSelectionModeChanged: (Boolean) -> Unit = {},
    onToggleFavorite: (PhotoItemEntity, Boolean) -> Unit = { p, f -> onKeepPhoto(p, f) },
    onStartCustomCleanup: (title: String, photoIds: Set<Long>, includeReviewed: Boolean) -> Unit = { _, _, _ -> },
    onStartMemoryReview: () -> Unit = {},
    onStartSimilarityIndex: () -> Unit = {},
    onCancelSimilarityIndex: () -> Unit = {},
    onClearSimilarityIndex: () -> Unit = {},
    onKeepOnlySimilarPhoto: (List<PhotoItemEntity>, PhotoItemEntity) -> Unit = { _, _ -> },
    onStartMonthCleanup: (year: Int, month: Int, includeReviewed: Boolean) -> Unit = { _, _, _ -> },
    onContinueCleanup: () -> Unit = {},
    onResetGlobalMediaFilter: () -> Unit = {},
    onConsumeTreasureGalleryRequest: () -> Unit = {},
    galleryColumns: Int = 3,
    modifier: Modifier = Modifier
) {
    val hapticEngine = rememberHapticEngine()
    var expandedBurstIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var smartFilter by remember { mutableStateOf(GallerySmartFilter.ALL) }
    var selectedAlbumFilter by remember { mutableStateOf<String?>(null) }
    var selectedSimilarityGroup by remember { mutableStateOf<SimilarityGroupEntity?>(null) }
    var similarityGroupToReopen by remember { mutableStateOf<SimilarityGroupEntity?>(null) }
    var similarityLightboxPhotos by remember { mutableStateOf<List<PhotoItemEntity>?>(null) }
    var similaritySelectedPhotoId by remember { mutableStateOf<Long?>(null) }
    var lightboxPhoto by remember { mutableStateOf<PhotoItemEntity?>(null) }
    var galleryZoomTier by rememberSaveable { mutableStateOf(defaultGalleryZoomTier(galleryColumns)) }
    LaunchedEffect(galleryColumns) {
        if (!galleryZoomTier.isWaterfall) {
            galleryZoomTier = defaultGalleryZoomTier(galleryColumns)
        }
    }

    var explicitSelectionMode by remember { mutableStateOf(false) }
    var selectedPhotoIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showMoreActionsSheet by remember { mutableStateOf(false) }
    var showMoveSheet by remember { mutableStateOf(false) }
    var showCompressSheet by remember { mutableStateOf(false) }
    var showLocationSheet by remember { mutableStateOf(false) }

    var rawSearchKeyword by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf(TimelineSearchQuery()) }
    var showSearchFilterSheet by remember { mutableStateOf(false) }
    var showDateRangePicker by remember { mutableStateOf(false) }
    var pendingPickerInitialRange by remember { mutableStateOf<DateRangeFilter?>(null) }

    LaunchedEffect(rawSearchKeyword) {
        if (rawSearchKeyword.isBlank()) {
            if (searchQuery.keyword.isNotEmpty()) {
                searchQuery = searchQuery.copy(keyword = "")
            }
        } else {
            delay(110L)
            searchQuery = searchQuery.copy(keyword = rawSearchKeyword)
        }
    }

    LaunchedEffect(uiState.pendingTreasureGalleryRequest) {
        val request = uiState.pendingTreasureGalleryRequest ?: return@LaunchedEffect
        explicitSelectionMode = false
        selectedPhotoIds = emptySet()
        smartFilter = GallerySmartFilter.TREASURED
        selectedAlbumFilter = null
        rawSearchKeyword = ""
        searchQuery = if (request.year != null && request.month != null) {
            TimelineSearchQuery(
                dateRange = DateRangeFilter.monthPreset(request.year, request.month)
            )
        } else {
            TimelineSearchQuery()
        }
        onResetGlobalMediaFilter()
        onConsumeTreasureGalleryRequest()
    }

    val resetSearchAndFilters = remember {
        {
            rawSearchKeyword = ""
            searchQuery = TimelineSearchQuery()
            smartFilter = GallerySmartFilter.ALL
            selectedAlbumFilter = null
        }
    }

    val isSelectionMode = explicitSelectionMode || selectedPhotoIds.isNotEmpty()

    val exitSelectionMode = remember {
        {
            explicitSelectionMode = false
            selectedPhotoIds = emptySet()
        }
    }

    BackHandler(enabled = isSelectionMode) {
        exitSelectionMode()
    }

    BackHandler(
        enabled = !isSelectionMode && (
            searchQuery.isActive ||
                smartFilter != GallerySmartFilter.ALL ||
                selectedAlbumFilter != null
            )
    ) {
        resetSearchAndFilters()
    }

    LaunchedEffect(isSelectionMode) {
        onSelectionModeChanged(isSelectionMode)
    }
    DisposableEffect(Unit) {
        onDispose { onSelectionModeChanged(false) }
    }

    DisposableEffect(isGalleryActive) {
        onDispose { if (isGalleryActive) onGalleryExit() }
    }
    val includeDevice = semanticIndexScope.includeDevice
    val partialIds = semanticIndexScope.partialDeviceIds
    val allEntries = remember(uiState.galleryEntries, includeDevice, partialIds) {
        if (includeDevice && partialIds == null) {
            uiState.galleryEntries
        } else {
            uiState.galleryEntries.mapNotNull { entry ->
                when (entry) {
                    is GalleryEntry.Single -> entry.takeIf { semanticIndexScope.canShowPhoto(it.photo) }
                    is GalleryEntry.Burst -> {
                        val visible = entry.photos.filter(semanticIndexScope::canShowPhoto)
                        when (visible.size) {
                            0 -> null
                            1 -> GalleryEntry.Single(visible.first())
                            else -> entry.copy(photos = visible, bestPhoto = entry.bestPhoto.takeIf { it in visible } ?: visible.first())
                        }
                    }
                }
            }
        }
    }
    val precomputed = uiState.galleryIndex.takeIf { it.matches(allEntries) }

    val existingAlbums = precomputed?.existingAlbums ?: remember(allEntries) {
        val counts = HashMap<String, Int>(16)
        for (entry in allEntries) {
            when (entry) {
                is GalleryEntry.Single -> {
                    val name = entry.photo.bucketName?.trim()
                    if (!name.isNullOrEmpty()) counts[name] = (counts[name] ?: 0) + 1
                }
                is GalleryEntry.Burst -> {
                    for (photo in entry.photos) {
                        val name = photo.bucketName?.trim()
                        if (!name.isNullOrEmpty()) counts[name] = (counts[name] ?: 0) + 1
                    }
                }
            }
        }
        counts.entries.sortedByDescending { it.value }.map { it.key }
    }

    LaunchedEffect(existingAlbums, selectedAlbumFilter) {
        if (selectedAlbumFilter != null && selectedAlbumFilter !in existingAlbums) {
            selectedAlbumFilter = null
        }
    }

    val burstEntries = precomputed?.burstEntries ?: remember(allEntries) {
        allEntries.filterIsInstance<GalleryEntry.Burst>()
    }
    val treasuredEntries = precomputed?.treasuredEntries ?: remember(allEntries) {
        filterTreasuredGalleryEntries(allEntries)
    }
    val treasuredMediaCount = remember(treasuredEntries) {
        treasuredEntries.sumOf { entry ->
            when (entry) {
                is GalleryEntry.Single -> 1
                is GalleryEntry.Burst -> entry.photos.size
            }
        }
    }
    val treasureOrganizeTarget = remember(allEntries) {
        fun GalleryEntry.mediaPhotos(): List<PhotoItemEntity> = when (this) {
            is GalleryEntry.Single -> listOf(photo)
            is GalleryEntry.Burst -> photos
        }
        allEntries.firstNotNullOfOrNull { entry ->
            entry.mediaPhotos().firstOrNull { it.photoStatus == PhotoStatus.UNREVIEWED }
        } ?: allEntries.firstNotNullOfOrNull { entry ->
            entry.mediaPhotos().firstOrNull { it.photoStatus != PhotoStatus.TRASHED }
        }
    }
    val largePhotoEntries = precomputed?.largePhotoEntries ?: remember(allEntries) {
        allEntries.filter { entry ->
            when (entry) {
                is GalleryEntry.Single -> !entry.photo.isVideo && entry.photo.fileSizeBytes >= LARGE_PHOTO_THRESHOLD_BYTES
                is GalleryEntry.Burst -> entry.photos.any { !it.isVideo && it.fileSizeBytes >= LARGE_PHOTO_THRESHOLD_BYTES }
            }
        }
    }
    val missingLocationEntries = precomputed?.missingLocationEntries ?: remember(allEntries) {
        allEntries.filter { entry ->
            when (entry) {
                is GalleryEntry.Single ->
                    entry.photo.locationName.isNullOrBlank() || entry.photo.latitude == null || entry.photo.longitude == null
                is GalleryEntry.Burst ->
                    entry.photos.any { it.locationName.isNullOrBlank() || it.latitude == null || it.longitude == null }
            }
        }
    }

    val livePhotoEntries = remember(allEntries) {
        allEntries.filter { entry -> entry.anyPhoto { it.isLivePhoto } }
    }
    val animatedImageEntries = remember(allEntries) {
        allEntries.filter { entry -> entry.anyPhoto { it.isAnimated } }
    }
    val screenshotEntries = remember(allEntries) {
        allEntries.filter { entry ->
            entry.anyPhoto {
                it.mediaSubtypeKind in setOf(MediaSubtype.SCREENSHOT, MediaSubtype.LONG_SCREENSHOT, MediaSubtype.SCREEN_RECORD)
            }
        }
    }
    val specialFormatEntries = remember(allEntries) {
        allEntries.filter { entry ->
            entry.anyPhoto { it.imageFormatKind in setOf(ImageFormat.HEIC, ImageFormat.AVIF, ImageFormat.RAW) }
        }
    }

    val extractedKeywordTags = precomputed?.extractedKeywordTags ?: remember(allEntries) {
        extractDescriptiveKeywordTags(allEntries)
    }

    val descriptiveTagCounts = remember(allEntries) {
        countDescriptiveTagMatches(allEntries)
    }

    val chipFilteredEntries = remember(
        allEntries,
        burstEntries,
        largePhotoEntries,
        missingLocationEntries,
        smartFilter,
        selectedAlbumFilter
    ) {
        filterGalleryEntriesBySmartAndAlbum(
            allEntries = allEntries,
            smartFilter = smartFilter,
            selectedAlbum = selectedAlbumFilter,
            burstEntries = burstEntries,
            treasuredEntries = treasuredEntries,
            largePhotoEntries = largePhotoEntries,
            missingLocationEntries = missingLocationEntries
        )
    }

    val parsedSearchKeyword = remember(searchQuery.keyword, chipFilteredEntries) {
        parseTimelineKeywordForEntries(searchQuery.keyword, chipFilteredEntries)
    }

    var semanticRetryNonce by remember { mutableIntStateOf(0) }
    val visualQuery = parsedSearchKeyword.semanticQuery.takeIf { isGalleryActive }.orEmpty()
    val semanticResultState = remember(visualQuery, semanticIndexScope, semanticRetryNonce) {
        mutableStateOf(
            SemanticSearchResult(
                status = when {
                    visualQuery.isBlank() -> SemanticSearchStatus.INACTIVE
                    semanticIndexScope.refreshingAccess -> SemanticSearchStatus.CHECKING_ACCESS
                    else -> SemanticSearchStatus.SEARCHING
                }
            )
        )
    }
    LaunchedEffect(semanticResultState) {
        if (visualQuery.isNotBlank()) {
            delay(200L)
            // StateFlow coalesces writes while a query is running. Changes to the keyword
            // or access scope replace this effect immediately.
            semanticIndexRowsRevision.collect {
                semanticResultState.value = onComputeSemanticSearchResult(visualQuery, semanticIndexScope)
            }
        }
    }
    val semanticSearchResult by semanticResultState
    val semanticScores = semanticSearchResult.matches
    val similarityPhotosById = remember(uiState.allAccessiblePhotos, includeDevice, partialIds) {
        uiState.allAccessiblePhotos.filter(semanticIndexScope::canShowPhoto).associateBy { it.id }
    }
    val visibleSimilarityGroups = remember(
        uiState.similarityGroups,
        similarityPhotosById,
        searchQuery,
        semanticScores,
        selectedAlbumFilter
    ) {
        filterSimilarityGroupsForGallery(
            groups = uiState.similarityGroups,
            photosById = similarityPhotosById,
            query = searchQuery,
            semanticScores = semanticScores,
            selectedAlbum = selectedAlbumFilter
        )
    }
    val visibleSimilarityPhotoCount = remember(visibleSimilarityGroups) {
        visibleSimilarityGroups.sumOf { it.photoCount }
    }

    val fullSearchEntries = remember(chipFilteredEntries, searchQuery, semanticScores) {
        filterGalleryEntriesBySearch(chipFilteredEntries, searchQuery, semanticScores)
    }
    val searchResultSplit = remember(fullSearchEntries, parsedSearchKeyword.visualTokens, semanticScores) {
        splitWeakSemanticOnlyEntries(fullSearchEntries, parsedSearchKeyword.visualTokens, semanticScores)
    }
    var showWeakSemanticResults by rememberSaveable(parsedSearchKeyword.semanticQuery) {
        mutableStateOf(false)
    }
    val displayedEntries = remember(searchResultSplit, showWeakSemanticResults) {
        if (showWeakSemanticResults) {
            searchResultSplit.primary + searchResultSplit.weakSemantic
        } else {
            searchResultSplit.primary
        }
    }
    val searchHitExplanation = remember(fullSearchEntries, parsedSearchKeyword, semanticScores) {
        buildSearchHitExplanation(fullSearchEntries, parsedSearchKeyword, semanticScores)
    }

    val isRelevanceRanked = searchQuery.keyword.isNotBlank() &&
        (parsedSearchKeyword.visualTokens.isNotEmpty() || parsedSearchKeyword.locationOrAlbumTokens.isNotEmpty())

    val displayedPhotos = remember(displayedEntries, isSelectionMode) {
        if (!isSelectionMode) {
            emptyList()
        } else {
            val result = ArrayList<PhotoItemEntity>(displayedEntries.size)
            for (entry in displayedEntries) {
                when (entry) {
                    is GalleryEntry.Single -> result.add(entry.photo)
                    is GalleryEntry.Burst -> result.addAll(entry.photos)
                }
            }
            result
        }
    }
    val displayedPhotoMap = remember(displayedPhotos) {
        if (displayedPhotos.isEmpty()) emptyMap() else displayedPhotos.associateBy { it.id }
    }

    LaunchedEffect(displayedPhotoMap, isSelectionMode, uiState.inaccessibleMediaIds) {
        if (isSelectionMode && selectedPhotoIds.isNotEmpty()) {
            val valid = selectedPhotoIds.filterTo(mutableSetOf()) {
                it in displayedPhotoMap || it in uiState.inaccessibleMediaIds
            }
            if (valid.size != selectedPhotoIds.size) {
                selectedPhotoIds = valid
            }
        }
    }

    val selectedPhotos = remember(selectedPhotoIds, displayedPhotoMap) {
        if (selectedPhotoIds.isEmpty()) emptyList() else selectedPhotoIds.mapNotNull { displayedPhotoMap[it] }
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
    val allDisplayedSelected = isSelectionMode && displayedPhotos.isNotEmpty() && selectedPhotos.size == displayedPhotos.size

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

    val longPressSelectPhotos = remember(hapticEngine) {
        { photos: List<PhotoItemEntity> ->
            hapticEngine.bookshelfDetent()
            explicitSelectionMode = true
            selectedPhotoIds = selectedPhotoIds + photos.map { it.id }
        }
    }

    val onToggleBurstStable = remember {
        { gid: String ->
            expandedBurstIds = if (gid in expandedBurstIds) {
                expandedBurstIds - gid
            } else {
                expandedBurstIds + gid
            }
        }
    }

    val onKeepBestInBurstStable = remember(onKeepBestInBurst) {
        { burst: GalleryEntry.Burst, chosen: PhotoItemEntity ->
            expandedBurstIds = expandedBurstIds - burst.groupId
            onKeepBestInBurst(burst, chosen)
        }
    }

    val onPhotoClickStable = remember {
        { photo: PhotoItemEntity ->
            similarityGroupToReopen = null
            similarityLightboxPhotos = null
            lightboxPhoto = photo
        }
    }

    val allBurstsExpanded = burstEntries.isNotEmpty() &&
        expandedBurstIds.size >= burstEntries.size &&
        burstEntries.all { it.groupId in expandedBurstIds }
    val floatingDockInset = LocalFloatingDockInset.current
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val configuration = LocalConfiguration.current
    val galleryHeaderStacked = configuration.screenWidthDp <= 360 || LocalDensity.current.fontScale >= 1.25f
    val effectiveBottomInset = if (isSelectionMode) 96.dp else floatingDockInset

    // 摩登画报 · 画报地面收敛到共享 DecoPaperGround（groundA→groundB 渐变 + 纸纹 alpha 0.016 统一）
    DecoPaperGround(modifier = modifier) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding()
                    .widthIn(max = 680.dp)
                    .align(Alignment.TopCenter)
            ) {
                AnimatedContent(
                    targetState = isSelectionMode,
                    transitionSpec = {
                        (fadeIn(tween(180)) + slideInVertically(tween(200)) { -it / 4 }) togetherWith
                            (fadeOut(tween(140)) + slideOutVertically(tween(160)) { -it / 4 })
                    },
                    label = "gallery_header_mode"
                ) { selecting ->
                    if (selecting) {
                        GallerySelectionTopBar(
                    selectedCount = selectedPhotoIds.size,
                            selectedBytes = selectedBytes,
                            allSelected = allDisplayedSelected,
                            onCancel = {
                                hapticEngine.pageFlipLift()
                                exitSelectionMode()
                            },
                            onToggleSelectAll = {
                                hapticEngine.bookshelfDetent()
                                selectedPhotoIds = if (allDisplayedSelected) {
                                    emptySet()
                                } else {
                                    displayedPhotos.map { it.id }.toSet()
                                }
                            }
                        )
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            @Composable fun galleryIdentity(modifier: Modifier) {
                                Column(modifier = modifier.testTag("gallery_header_identity")) {
                                    DecoArtTitle(
                                        text = stringResource(R.string.nav_gallery),
                                        fontSize = 30.sp
                                    )
                                    Text(
                                        text = if (burstEntries.isNotEmpty()) {
                                            stringResource(R.string.gallery_count_with_bursts, displayedEntries.size, burstEntries.size)
                                        } else {
                                            stringResource(R.string.gallery_count_plain, displayedEntries.size)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontSize = 12.sp,
                                        color = DecoInkOnGround.copy(alpha = 0.66f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            @Composable fun galleryActions() {
                                if (displayedEntries.isNotEmpty()) {
                                    val isFilteredView = selectedAlbumFilter != null ||
                                        smartFilter != GallerySmartFilter.ALL ||
                                        searchQuery.isActive
                                    val multiselectAccessibilityDesc = stringResource(R.string.action_enter_multiselect)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.testTag("gallery_header_actions")
                                    ) {
                                        Surface(
                                            onClick = {
                                                hapticEngine.pageFlipLift()
                                                onStartMemoryReview()
                                            },
                                            shape = GallerySealShape,
                                            color = Color.Transparent,
                                            border = BorderStroke(1.5.dp, DecoGold.copy(alpha = 0.72f)),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("gallery_memory_review_button")
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(horizontal = if (galleryHeaderStacked) 8.dp else 12.dp, vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.gallery_easy_review),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontFamily = DecoDisplayFontFamily,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = DecoGold
                                                )
                                            }
                                        }

                                        val cleanupAlbumTitleTemplate = stringResource(R.string.gallery_cleanup_album_title)
                                        val cleanupFilterTitleTemplate = stringResource(R.string.gallery_cleanup_filter_title)
                                        val cleanupSearchTitleTemplate = stringResource(R.string.gallery_cleanup_search_title)
                                        val cleanupFilteredTitle = stringResource(R.string.gallery_cleanup_filtered_title)
                                        val cleanupAllTitle = stringResource(R.string.gallery_cleanup_all_title)
                                        val smartFilterLabel = smartFilter.displayLabel()

                                        // One-tap Gallery -> ArcCleaner bridge with clear context-aware label
                                        Surface(
                                            onClick = {
                                                hapticEngine.pageFlipLift()
                                                val ids = LinkedHashSet<Long>(displayedEntries.size)
                                                for (entry in displayedEntries) {
                                                    when (entry) {
                                                        is GalleryEntry.Single -> ids.add(entry.photo.id)
                                                        is GalleryEntry.Burst -> entry.photos.forEach { ids.add(it.id) }
                                                    }
                                                }
                                                val sessionTitle = when {
                                                    selectedAlbumFilter != null -> cleanupAlbumTitleTemplate.replace("%1\$s", selectedAlbumFilter.orEmpty())
                                                    smartFilter != GallerySmartFilter.ALL -> cleanupFilterTitleTemplate.replace("%1\$s", smartFilterLabel)
                                                    searchQuery.keyword.isNotBlank() -> cleanupSearchTitleTemplate.replace("%1\$s", searchQuery.keyword.trim())
                                                    searchQuery.isActive -> cleanupFilteredTitle
                                                    else -> cleanupAllTitle
                                                }
                                                onStartCustomCleanup(sessionTitle, ids, true)
                                            },
                                            shape = GallerySealShape,
                                            color = Color.Transparent,
                                            border = BorderStroke(1.5.dp, DecoGold.copy(alpha = 0.85f)),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("gallery_swipe_clean_button")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = if (galleryHeaderStacked) 8.dp else 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                if (!galleryHeaderStacked) DecoIcon(
                                                    kind = DecoIconKind.CLEAN,
                                                    color = DecoGold,
                                                    iconSize = 14.dp
                                                )
                                                Text(
                                                    text = if (isFilteredView) stringResource(R.string.gallery_cleanup_current) else stringResource(R.string.gallery_cleanup_swipe),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontFamily = DecoDisplayFontFamily,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = DecoGold
                                                )
                                            }
                                        }

                                        Surface(
                                            onClick = {
                                                hapticEngine.bookshelfDetent()
                                                explicitSelectionMode = true
                                            },
                                            shape = GallerySealShape,
                                            color = Color.Transparent,
                                            border = BorderStroke(1.5.dp, DecoGold.copy(alpha = 0.72f)),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .semantics {
                                                    contentDescription = multiselectAccessibilityDesc
                                                }
                                                .testTag("gallery_enter_multiselect_button")
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(
                                                    horizontal = if (galleryHeaderStacked) 8.dp else 12.dp,
                                                    vertical = 8.dp
                                                ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.gallery_multiselect),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontFamily = DecoDisplayFontFamily,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = DecoGold
                                                )
                                            }
                                        }
                                    }
                                } else if (allEntries.isNotEmpty()) {
                                    TextButton(
                                        onClick = {
                                            hapticEngine.pageFlipLift()
                                            onStartMemoryReview()
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 40.dp)
                                            .testTag("gallery_memory_review_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.gallery_easy_review),
                                            fontFamily = DecoDisplayFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = DecoGold
                                        )
                                    }
                                }
                            }
                            @Composable fun galleryDensityControl() {
                                GalleryZoomTierIconButton(
                                    currentTier = galleryZoomTier,
                                    onClick = {
                                        hapticEngine.pageFlipLift()
                                        galleryZoomTier = galleryZoomTier.nextByTap(galleryColumns)
                                    },
                                    modifier = Modifier.testTag("gallery_zoom_tier_toggle")
                                )
                            }
                            val headerPadding = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)
                            if (galleryHeaderStacked) {
                                Column(headerPadding, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        galleryIdentity(Modifier.weight(1f))
                                        if (displayedEntries.isNotEmpty()) galleryDensityControl()
                                    }
                                    galleryActions()
                                }
                            } else {
                                Row(
                                    modifier = headerPadding,
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    galleryIdentity(Modifier.weight(1f))
                                    galleryActions()
                                }
                            }

                            // Explicit notice when Bookshelf global MediaFilter (Photos/Videos) is active
                            if (uiState.mediaFilter != MediaFilter.ALL) {
                                Surface(
                                    shape = GalleryTileOutline,
                                    color = DecoVerm.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, DecoVerm.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp)
                                        .padding(bottom = 8.dp)
                                        .testTag("gallery_global_filter_banner")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            DecoIcon(
                                                kind = DecoIconKind.FILTER,
                                                color = DecoVerm,
                                                iconSize = 15.dp
                                            )
                                            Text(
                                                text = stringResource(
                                                    R.string.gallery_global_filter_notice,
                                                    when (uiState.mediaFilter) {
                                                        MediaFilter.PHOTOS -> stringResource(R.string.media_filter_photos)
                                                        MediaFilter.VIDEOS -> stringResource(R.string.media_filter_videos)
                                                        MediaFilter.ALL -> stringResource(R.string.gallery_filter_all)
                                                    }
                                                ),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontFamily = DecoDisplayFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                color = DecoInkOnGround
                                            )
                                        }
                                        TextButton(
                                            onClick = onResetGlobalMediaFilter,
                                            modifier = Modifier
                                                .heightIn(min = 40.dp)
                                                .testTag("gallery_reset_global_filter_button")
                                        ) {
                                            Text(
                                                text = stringResource(R.string.gallery_show_all),
                                                fontFamily = DecoDisplayFontFamily,
                                                color = DecoVerm,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }

                            uiState.activeCleanerSession?.let { session ->
                                ContinueCleanupCard(
                                    session = session,
                                    onClick = onContinueCleanup,
                                    modifier = Modifier
                                        .padding(horizontal = 20.dp)
                                        .padding(bottom = 8.dp)
                                )
                            }

                            // Unified Search Bar + Filter Drawer trigger
                            if (allEntries.isNotEmpty()) {
                                TimelineGlobalSearchBar(
                                    rawKeyword = rawSearchKeyword,
                                    searchQuery = searchQuery,
                                    resultCount = if (smartFilter == GallerySmartFilter.SIMILAR_PHOTOS) visibleSimilarityPhotoCount else displayedEntries.size,
                                    onKeywordChange = { rawSearchKeyword = it },
                                    onOpenDateRangePicker = {
                                        pendingPickerInitialRange = searchQuery.dateRange
                                        showDateRangePicker = true
                                    },
                                    onOpenFilterSheet = { showSearchFilterSheet = true },
                                    onClearDateRange = {
                                        searchQuery = searchQuery.copy(dateRange = null)
                                    },
                                    onRemoveLocation = { loc ->
                                        searchQuery = searchQuery.copy(
                                            selectedLocations = searchQuery.selectedLocations - loc
                                        )
                                    },
                                    onRemoveTag = { tag ->
                                        searchQuery = searchQuery.copy(
                                            selectedTags = searchQuery.selectedTags - tag
                                        )
                                    },
                                    onRemoveKeywordTag = { kw ->
                                        searchQuery = searchQuery.copy(
                                            selectedKeywordTags = searchQuery.selectedKeywordTags - kw
                                        )
                                    },
                                    onResetAll = resetSearchAndFilters,
                                    activeSmartFilter = smartFilter,
                                    selectedAlbum = selectedAlbumFilter,
                                    onClearSmartFilter = { smartFilter = GallerySmartFilter.ALL },
                                    onClearAlbum = { selectedAlbumFilter = null },
                                    isIndexingSmartTags = uiState.isIndexingSmartTags,
                                    smartTagAttemptedCount = uiState.smartTagAttemptedCount,
                                    smartTagRunTotalCount = uiState.smartTagRunTotalCount
                                )

                                if (visualQuery.isNotBlank()) {
                                    SemanticSearchFeedback(
                                        result = semanticSearchResult,
                                        isIndexing = uiState.isIndexingSmartTags,
                                        failedPictureCount = uiState.smartTagFailedCount,
                                        pictureIndexError = uiState.smartTagLastError,
                                        onRetryQuery = { semanticRetryNonce++ },
                                        onRetryPictureIndex = onRetryPictureIndex,
                                        onContinuePictureIndex = onContinuePictureIndex
                                    )
                                }

                                if (searchHitExplanation != null) {
                                    Text(
                                        text = stringResource(R.string.gallery_search_hit_prefix, searchHitExplanation),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = DecoDisplayFontFamily,
                                        color = DecoInkOnGround.copy(alpha = 0.64f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 22.dp)
                                            .padding(bottom = 7.dp)
                                            .testTag("timeline_search_hit_explanation")
                                    )
                                }

                                if (searchResultSplit.weakSemantic.isNotEmpty()) {
                                    Surface(
                                        onClick = { showWeakSemanticResults = !showWeakSemanticResults },
                                        shape = GalleryTileOutline,
                                        color = DecoGold.copy(alpha = 0.09f),
                                        border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.34f)),
                                        modifier = Modifier
                                            .padding(horizontal = 20.dp)
                                            .padding(bottom = 8.dp)
                                            .heightIn(min = 40.dp)
                                            .testTag("semantic_weak_results_toggle")
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (showWeakSemanticResults) {
                                                    stringResource(R.string.gallery_weak_results_collapse, searchResultSplit.weakSemantic.size)
                                                } else {
                                                    stringResource(R.string.gallery_weak_results_expand, searchResultSplit.weakSemantic.size)
                                                },
                                                fontFamily = DecoDisplayFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = DecoInkOnGround
                                            )
                                        }
                                    }
                                }

                                // One-tap Quick Smart Filter Strip right below Search Bar
                                val allFilterLabel = GallerySmartFilter.ALL.displayLabel()
                                val similarFilterLabel = GallerySmartFilter.SIMILAR_PHOTOS.displayLabel()
                                val treasuredFilterLabel = GallerySmartFilter.TREASURED.displayLabel()
                                val burstsFilterLabel = GallerySmartFilter.BURSTS.displayLabel()
                                val largeFilterLabel = GallerySmartFilter.LARGE_PHOTOS.displayLabel()
                                val missingLocationFilterLabel = GallerySmartFilter.MISSING_LOCATION.displayLabel()
                                val liveFilterLabel = GallerySmartFilter.LIVE_PHOTOS.displayLabel()
                                val animatedFilterLabel = GallerySmartFilter.ANIMATED_IMAGES.displayLabel()
                                val screenshotsFilterLabel = GallerySmartFilter.SCREENSHOTS.displayLabel()
                                val specialFormatsFilterLabel = GallerySmartFilter.SPECIAL_FORMATS.displayLabel()
                                val filterCountTemplate = stringResource(R.string.gallery_filter_with_count)
                                fun countedFilterLabel(label: String, count: Int): String =
                                    filterCountTemplate.replace("%1\$s", label).replace("%2\$d", count.toString())
                                val quickSmartChoices = remember(
                                    burstEntries.size,
                                    treasuredMediaCount,
                                    largePhotoEntries.size,
                                    missingLocationEntries.size,
                                    livePhotoEntries.size,
                                    animatedImageEntries.size,
                                    screenshotEntries.size,
                                    specialFormatEntries.size,
                                    visibleSimilarityGroups.size
                                ) {
                                    buildList {
                                        add(GallerySmartFilter.ALL to allFilterLabel)
                                        add(GallerySmartFilter.SIMILAR_PHOTOS to if (visibleSimilarityGroups.isNotEmpty()) countedFilterLabel(similarFilterLabel, visibleSimilarityGroups.size) else similarFilterLabel)
                                        add(GallerySmartFilter.TREASURED to if (treasuredMediaCount > 0) countedFilterLabel(treasuredFilterLabel, treasuredMediaCount) else treasuredFilterLabel)
                                        if (burstEntries.isNotEmpty()) add(GallerySmartFilter.BURSTS to countedFilterLabel(burstsFilterLabel, burstEntries.size))
                                        if (largePhotoEntries.isNotEmpty()) add(GallerySmartFilter.LARGE_PHOTOS to countedFilterLabel(largeFilterLabel, largePhotoEntries.size))
                                        if (missingLocationEntries.isNotEmpty()) add(GallerySmartFilter.MISSING_LOCATION to countedFilterLabel(missingLocationFilterLabel, missingLocationEntries.size))
                                        if (livePhotoEntries.isNotEmpty()) add(GallerySmartFilter.LIVE_PHOTOS to countedFilterLabel(liveFilterLabel, livePhotoEntries.size))
                                        if (animatedImageEntries.isNotEmpty()) add(GallerySmartFilter.ANIMATED_IMAGES to countedFilterLabel(animatedFilterLabel, animatedImageEntries.size))
                                        if (screenshotEntries.isNotEmpty()) add(GallerySmartFilter.SCREENSHOTS to countedFilterLabel(screenshotsFilterLabel, screenshotEntries.size))
                                        if (specialFormatEntries.isNotEmpty()) add(GallerySmartFilter.SPECIAL_FORMATS to countedFilterLabel(specialFormatsFilterLabel, specialFormatEntries.size))
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(end = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (quickSmartChoices.size > 1) {
                                        val filterListState = rememberLazyListState()
                                        LazyRow(
                                            state = filterListState,
                                            flingBehavior = rememberSnapFlingBehavior(filterListState, SnapPosition.Start),
                                            contentPadding = PaddingValues(start = 20.dp, end = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("gallery_quick_smart_strip")
                                        ) {
                                            items(quickSmartChoices, key = { it.first.name }) { (filterOption, label) ->
                                                val isSel = smartFilter == filterOption
                                                GalleryDecoJumpTag(
                                                    selected = isSel,
                                                    onClick = {
                                                        hapticEngine.pageFlipLift()
                                                        smartFilter = filterOption
                                                    },
                                                    modifier = Modifier.heightIn(min = 48.dp).testTag("gallery_quick_${filterOption.name.lowercase()}")
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontFamily = DecoDisplayFontFamily,
                                                        fontSize = 12.sp,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        letterSpacing = 0.5.sp,
                                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (isSel) DecoMat else DecoInkOnGround.copy(alpha = 0.78f)
                                                    )
                                                }
                                            }
                                        }
                                        if (!galleryHeaderStacked) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(horizontal = 4.dp)
                                                    .width(1.dp)
                                                    .height(18.dp)
                                                    .background(DecoGold.copy(alpha = 0.45f))
                                            )
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }

                                    if (!galleryHeaderStacked) galleryDensityControl()
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                // 画报栏目线：通栏金渐变细线（deco-app.html 画廊屏 chips 与月头之间）
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp)
                                        .height(1.dp)
                                        .background(galleryMonthRuleBrush())
                                )
                            }
                        }
                    }
                }

                if (smartFilter == GallerySmartFilter.SIMILAR_PHOTOS) {
                    SimilarityGalleryIndex(
                        uiState = uiState,
                        groups = visibleSimilarityGroups,
                        photosById = similarityPhotosById,
                        onOpenGroup = { group ->
                            similaritySelectedPhotoId = null
                            selectedSimilarityGroup = group
                        },
                        onRebuildIndex = onStartSimilarityIndex,
                        onCancelIndex = onCancelSimilarityIndex,
                        onClearIndex = onClearSimilarityIndex,
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    )
                } else if (displayedEntries.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(
                                start = 32.dp,
                                end = 32.dp,
                                top = 32.dp,
                                bottom = 32.dp + effectiveBottomInset + navBarBottom
                            ),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = GalleryTileOutline,
                            color = DecoGroundDeep,
                            border = BorderStroke(1.5.dp, DecoGold.copy(alpha = 0.75f)),
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                DecoIcon(
                                    kind = when {
                                        searchQuery.isActive -> DecoIconKind.SEARCH
                                        smartFilter == GallerySmartFilter.TREASURED -> DecoIconKind.FAVORITE
                                        smartFilter == GallerySmartFilter.BURSTS -> DecoIconKind.BURST
                                        smartFilter == GallerySmartFilter.LARGE_PHOTOS -> DecoIconKind.COMPRESS
                                        smartFilter == GallerySmartFilter.MISSING_LOCATION -> DecoIconKind.LOCATION_OFF
                                        smartFilter == GallerySmartFilter.LIVE_PHOTOS -> DecoIconKind.LIVE
                                        smartFilter == GallerySmartFilter.ANIMATED_IMAGES -> DecoIconKind.BOLT
                                        smartFilter == GallerySmartFilter.SCREENSHOTS -> DecoIconKind.PHONE
                                        smartFilter == GallerySmartFilter.SPECIAL_FORMATS -> DecoIconKind.PHOTO
                                        smartFilter == GallerySmartFilter.SIMILAR_PHOTOS -> DecoIconKind.LAYERS
                                        else -> DecoIconKind.PHOTO_LIBRARY
                                    },
                                    color = DecoGold,
                                    iconSize = 30.dp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = when {
                                searchQuery.isActive && searchResultSplit.weakSemantic.isNotEmpty() && !showWeakSemanticResults ->
                                    stringResource(R.string.gallery_weak_results_collapsed, searchResultSplit.weakSemantic.size)
                                searchQuery.isActive -> stringResource(R.string.gallery_search_filtered_empty)
                                selectedAlbumFilter != null -> stringResource(R.string.gallery_empty_album, selectedAlbumFilter.orEmpty())
                                smartFilter == GallerySmartFilter.TREASURED -> stringResource(R.string.gallery_empty_treasured)
                                smartFilter == GallerySmartFilter.BURSTS -> stringResource(R.string.gallery_empty_bursts)
                                smartFilter == GallerySmartFilter.LARGE_PHOTOS -> stringResource(R.string.gallery_empty_large_photos)
                                smartFilter == GallerySmartFilter.MISSING_LOCATION -> stringResource(R.string.gallery_empty_missing_location)
                                smartFilter == GallerySmartFilter.LIVE_PHOTOS -> stringResource(R.string.gallery_empty_live_photos)
                                smartFilter == GallerySmartFilter.ANIMATED_IMAGES -> stringResource(R.string.gallery_empty_animated_images)
                                smartFilter == GallerySmartFilter.SCREENSHOTS -> stringResource(R.string.gallery_empty_screenshots)
                                smartFilter == GallerySmartFilter.SPECIAL_FORMATS -> stringResource(R.string.gallery_empty_special_formats)
                                else -> stringResource(R.string.gallery_empty_all)
                            },
                            style = MaterialTheme.typography.headlineMedium,
                            fontFamily = DecoDisplayFontFamily,
                            color = DecoInkOnGround,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = when {
                                searchQuery.isActive && searchResultSplit.weakSemantic.isNotEmpty() && !showWeakSemanticResults ->
                                    stringResource(R.string.gallery_search_weak_hint)
                                searchQuery.isActive -> stringResource(R.string.gallery_empty_search_hint)
                                selectedAlbumFilter != null -> stringResource(R.string.gallery_empty_album_hint)
                                smartFilter == GallerySmartFilter.TREASURED -> stringResource(R.string.gallery_empty_treasured_hint)
                                smartFilter == GallerySmartFilter.BURSTS -> stringResource(R.string.gallery_empty_bursts_hint)
                                smartFilter == GallerySmartFilter.LARGE_PHOTOS -> stringResource(R.string.gallery_empty_large_photos_hint)
                                smartFilter == GallerySmartFilter.MISSING_LOCATION -> stringResource(R.string.gallery_empty_missing_location_hint)
                                else -> stringResource(R.string.gallery_empty_all_hint)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 14.sp,
                            color = DecoInkOnGround.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        if (smartFilter == GallerySmartFilter.TREASURED && treasuredMediaCount == 0) {
                            treasureOrganizeTarget?.let { target ->
                                GalleryActionButton(
                                    text = stringResource(R.string.annual_treasure_organize),
                                    tone = GalleryButtonTone.IMMERSIVE,
                                    onClick = {
                                        onStartMonthCleanup(
                                            target.year,
                                            target.month,
                                            target.photoStatus != PhotoStatus.UNREVIEWED
                                        )
                                    },
                                    modifier = Modifier.testTag("gallery_empty_treasure_organize_button")
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                        }
                        if (searchQuery.isActive || smartFilter != GallerySmartFilter.ALL || selectedAlbumFilter != null) {
                            GalleryActionButton(
                                text = if (searchQuery.isActive) stringResource(R.string.gallery_clear_search_filters) else stringResource(R.string.gallery_view_all_media),
                                tone = GalleryButtonTone.IMMERSIVE,
                                onClick = {
                                    resetSearchAndFilters()
                                    smartFilter = GallerySmartFilter.ALL
                                    selectedAlbumFilter = null
                                },
                                modifier = Modifier.testTag("timeline_search_empty_reset_button")
                            )
                        } else if (uiState.mediaFilter != MediaFilter.ALL) {
                            GalleryActionButton(
                                text = stringResource(R.string.gallery_show_all_media_types),
                                tone = GalleryButtonTone.IMMERSIVE,
                                onClick = onResetGlobalMediaFilter
                            )
                        } else {
                            GalleryActionButton(
                                text = stringResource(R.string.action_load_demo),
                                tone = GalleryButtonTone.IMMERSIVE,
                                onClick = onLoadDemoArchive
                            )
                        }
                    }
                } else {
                    BurstGalleryGrid(
                        entries = displayedEntries,
                        expandedBurstIds = expandedBurstIds,
                        onToggleBurst = onToggleBurstStable,
                        onSelectBestInBurst = onSelectBestInBurst,
                        onKeepBestInBurst = onKeepBestInBurstStable,
                        onTrashSinglePhoto = onTrashPhoto,
                        onPhotoClick = onPhotoClickStable,
                        columns = galleryColumns.coerceIn(3, 4),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = 10.dp,
                            bottom = 20.dp + effectiveBottomInset + navBarBottom
                        ),
                        isSelectionMode = isSelectionMode,
                        selectedPhotoIds = selectedPhotoIds,
                        onToggleSelectPhotos = toggleSelectPhotos,
                        onLongPressSelectPhotos = longPressSelectPhotos,
                        onCleanMonth = { y, m, isCleaned ->
                            onStartMonthCleanup(y, m, isCleaned)
                        },
                        monthStamps = uiState.monthStamps,
                        showMonthStampOverlay = !isRelevanceRanked,
                        precomputedClusterLayout = if (!isRelevanceRanked && precomputed != null && displayedEntries === allEntries) {
                            precomputed.defaultClusterLayout
                        } else {
                            null
                        },
                        zoomTier = galleryZoomTier,
                        onZoomTierChanged = { galleryZoomTier = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("main_gallery_grid")
                    )
                }
            }

            // Floating 4-Action Obsidian Glass Bulk Action Capsule
            AnimatedVisibility(
                visible = isSelectionMode,
                enter = fadeIn(tween(200)) + slideInVertically(
                    initialOffsetY = { it / 2 },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ),
                exit = fadeOut(tween(150)) + slideOutVertically(
                    targetOffsetY = { it / 2 },
                    animationSpec = tween(150)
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
                                hapticEngine.swipeKeepConfirm()
                                onBulkKeepPhotos(selectedPhotos, false)
                                exitSelectionMode()
                            }
                        },
                        onFavorite = {
                            if (canActOnSelection(selectedPhotos, selectedPhotoIds.size) && selectedPhotos.isNotEmpty()) {
                                hapticEngine.swipeKeepConfirm()
                                onBulkKeepPhotos(selectedPhotos, true)
                                exitSelectionMode()
                            }
                        },
                        onTrash = {
                            if (canActOnSelection(selectedPhotos, selectedPhotoIds.size) && selectedPhotos.isNotEmpty()) {
                                hapticEngine.swipeDeleteConfirm()
                                onBulkTrashPhotos(selectedPhotos)
                                exitSelectionMode()
                            }
                        },
                        onMore = {
                            if (canActOnSelection(selectedPhotos, selectedPhotoIds.size) && selectedPhotos.isNotEmpty()) {
                                hapticEngine.pageFlipLift()
                                showMoreActionsSheet = true
                            }
                        }
                    )
                }
            }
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
        val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
        val availableYears = remember(uiState.yearbooks, currentYear) {
            uiState.yearbooks.map { it.year }
                .distinct()
                .sortedDescending()
                .ifEmpty { listOf(currentYear) }
        }
        BulkMoveDestinationSheet(
            selectedCount = selectedPhotos.size,
            selectedBytes = selectedBytes,
            existingAlbums = existingAlbums,
            availableYears = availableYears,
            defaultYear = selectedPhotos.firstOrNull()?.year ?: availableYears.firstOrNull() ?: currentYear,
            defaultMonth = selectedPhotos.firstOrNull()?.month ?: 1,
            onDismiss = { showMoveSheet = false },
            onConfirmMove = { albumName, targetYear, targetMonth ->
                if (!canActOnSelection(selectedPhotos, selectedPhotoIds.size)) return@BulkMoveDestinationSheet
                hapticEngine.swipeKeepConfirm()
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
                hapticEngine.swipeKeepConfirm()
                onBatchCompress(selectedPhotos, preset)
                showCompressSheet = false
                exitSelectionMode()
            }
        )
    }

    if (showLocationSheet && selectedPhotos.isNotEmpty()) {
        val sameDayMatches = remember(selectedPhotos, uiState.allPhotos) {
            inferSameDayLocations(selectedPhotos, uiState.allPhotos)
        }
        BatchLocationEditorSheet(
            targetPhotos = selectedPhotos,
            existingClusters = uiState.locationClusters,
            sameDayMatches = sameDayMatches,
            onResolveQuery = onGeocodeLocation,
            onApplySameDayInference = { matches, writeExif ->
                if (!canActOnSelection(selectedPhotos, selectedPhotoIds.size)) return@BatchLocationEditorSheet
                hapticEngine.swipeKeepConfirm()
                onBatchSameDayLocation(matches, writeExif)
                showLocationSheet = false
                exitSelectionMode()
            },
            onConfirmManualLocation = { locName, lat, lon, writeExif ->
                if (!canActOnSelection(selectedPhotos, selectedPhotoIds.size)) return@BatchLocationEditorSheet
                hapticEngine.swipeKeepConfirm()
                onBatchManualLocation(selectedPhotos, locName, lat, lon, writeExif)
                showLocationSheet = false
                exitSelectionMode()
            },
            onDismiss = { showLocationSheet = false }
        )
    }

    selectedSimilarityGroup?.let { group ->
        val groupPhotoIds = group.photoIdsCsv.split(',').mapNotNull { it.toLongOrNull() }
        val groupPhotos = groupPhotoIds.mapNotNull { similarityPhotosById[it] }
            .filter { it.status != PhotoStatus.TRASHED.name && it.status != PhotoStatus.PURGED.name }
        if (groupPhotos.size < 2) {
            LaunchedEffect(group.groupId, groupPhotos.size) {
                selectedSimilarityGroup = null
            }
        } else {
            ModalBottomSheet(
                onDismissRequest = { selectedSimilarityGroup = null },
                containerColor = DecoMat
            ) {
                Column {
                    val initialBaseline = groupPhotos.firstOrNull { it.id == similaritySelectedPhotoId }
                        ?: groupPhotos.firstOrNull { it.id == group.representativePhotoId }
                        ?: groupPhotos.first()
                    val groupEdges = uiState.similarityEdges.filter { it.groupId == group.groupId }
                    fun directlySimilar(left: PhotoItemEntity, right: PhotoItemEntity): Boolean = groupEdges.any { edge ->
                        (edge.firstPhotoId == left.id && edge.secondPhotoId == right.id) ||
                            (edge.firstPhotoId == right.id && edge.secondPhotoId == left.id)
                    }
                    val protectedPhotoIds = groupPhotos.filter { it.isFavorite || it.status == PhotoStatus.KEPT.name }
                        .mapTo(HashSet()) { it.id }
                    val initiallyIndirectIds = groupPhotos.filter { it.id != initialBaseline.id && !directlySimilar(it, initialBaseline) }
                        .mapTo(HashSet()) { it.id }
                    val similarityConfirmBadgeTemplate = stringResource(R.string.similarity_confirm_badge)
                    val similarityCaptionTemplate = stringResource(R.string.similarity_caption_fallback)
                    val directRelationLabel = stringResource(R.string.similarity_direct_relation)
                    val indirectRelationLabel = stringResource(R.string.similarity_indirect_relation)
                    val similarityCleanupTitleTemplate = stringResource(R.string.similarity_cleanup_title)
                    PhotoComparisonSheet(
                        photos = groupPhotos,
                        initialSelectedPhoto = initialBaseline,
                        title = stringResource(R.string.similarity_compare_title, groupPhotos.size),
                        subtitle = stringResource(R.string.similarity_compare_subtitle),
                        confirmBadgeText = { movedCount, freedBytes ->
                            similarityConfirmBadgeTemplate
                                .replace("%1\$d", movedCount.toString())
                                .replace("%2\$s", formatStorageSize(freedBytes))
                        },
                        captionFallback = { _, index -> similarityCaptionTemplate.replace("%1\$d", (index + 1).toString()) },
                        testTagPrefix = "similar",
                        onConfirmKeepPhoto = { },
                        protectedPhotoIds = protectedPhotoIds,
                        initiallyUntargetedPhotoIds = initiallyIndirectIds,
                        isDefaultTarget = { photo, selected ->
                            photo.id in defaultSimilarityCleanupTargets(
                                photoIds = groupPhotos.map { it.id },
                                baselinePhotoId = selected.id,
                                edges = groupEdges,
                                protectedPhotoIds = protectedPhotoIds
                            )
                        },
                        relationLabel = { photo, selected ->
                            if (directlySimilar(photo, selected)) directRelationLabel else indirectRelationLabel
                        },
                        onConfirmSelection = { chosen, targetIds ->
                            similaritySelectedPhotoId = null
                            val targets = groupPhotos.filter { it.id == chosen.id || it.id in targetIds }
                            if (targetIds.isNotEmpty()) onKeepOnlySimilarPhoto(targets, chosen)
                            selectedSimilarityGroup = null
                        },
                        onPhotoSelected = { similaritySelectedPhotoId = it.id },
                        onInspectPhoto = {
                            similarityGroupToReopen = group
                            similarityLightboxPhotos = groupPhotos
                            selectedSimilarityGroup = null
                            lightboxPhoto = it
                        },
                        trailingContent = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GalleryActionButton(
                                    text = stringResource(R.string.similarity_keep_group),
                                    tone = GalleryButtonTone.GLASS,
                                    onClick = {
                                        similaritySelectedPhotoId = null
                                        onBulkKeepPhotos(groupPhotos, false)
                                                selectedSimilarityGroup = null
                                    },
                                    modifier = Modifier.weight(1f).testTag("similarity_keep_group_button")
                                )
                                GalleryActionButton(
                                    text = stringResource(R.string.similarity_review_individually),
                                    tone = GalleryButtonTone.GLASS,
                                    onClick = {
                                        similaritySelectedPhotoId = null
                                        onStartCustomCleanup(
                                            similarityCleanupTitleTemplate.replace("%1\$d", groupPhotos.size.toString()),
                                            groupPhotos.map { it.id }.toSet(),
                                            true
                                        )
                                        selectedSimilarityGroup = null
                                    },
                                    modifier = Modifier.weight(1f).testTag("similarity_open_cleanup_button")
                                )
                            }
                        }
                    )
                }
            }
        }
    }

    if (showSearchFilterSheet) {
        val availableYears = remember(uiState.yearbooks) {
            uiState.yearbooks.map { it.year }.distinct().sortedDescending()
        }
        TimelineSearchFilterSheet(
            currentQuery = searchQuery,
            availableYears = availableYears,
            locationClusters = uiState.locationClusters,
            hasUnlocatedMedia = uiState.unlocatedPhotos.isNotEmpty(),
            extractedKeywordTags = extractedKeywordTags,
            previewResultCount = { draftQuery, draftSmart, draftAlbum ->
                if (draftSmart == GallerySmartFilter.SIMILAR_PHOTOS) {
                    val previewSemantic = if (draftQuery.keyword == searchQuery.keyword) semanticScores else emptyMap()
                    filterSimilarityGroupsForGallery(
                        groups = uiState.similarityGroups,
                        photosById = similarityPhotosById,
                        query = draftQuery,
                        semanticScores = previewSemantic,
                        selectedAlbum = draftAlbum
                    ).sumOf { it.photoCount }
                } else {
                    val smartAndAlbumEntries = filterGalleryEntriesBySmartAndAlbum(
                        allEntries = allEntries,
                        smartFilter = draftSmart,
                        selectedAlbum = draftAlbum,
                        burstEntries = burstEntries,
                        treasuredEntries = treasuredEntries,
                        largePhotoEntries = largePhotoEntries,
                        missingLocationEntries = missingLocationEntries
                    )
                    val previewSemantic = if (draftQuery.keyword == searchQuery.keyword) {
                        semanticScores
                    } else {
                        emptyMap()
                    }
                    filterGalleryEntriesBySearch(smartAndAlbumEntries, draftQuery, previewSemantic).size
                }
            },
            onApplyQuery = { nextQuery ->
                searchQuery = nextQuery
                rawSearchKeyword = nextQuery.keyword
            },
            onOpenCustomDatePicker = { draftQuery, draftSmart, draftAlbum ->
                searchQuery = draftQuery
                rawSearchKeyword = draftQuery.keyword
                smartFilter = draftSmart
                selectedAlbumFilter = draftAlbum
                pendingPickerInitialRange = draftQuery.dateRange
                showSearchFilterSheet = false
                showDateRangePicker = true
            },
            onDismiss = { showSearchFilterSheet = false },
            currentSmartFilter = smartFilter,
            currentAlbum = selectedAlbumFilter,
            existingAlbums = existingAlbums,
            burstCount = burstEntries.size,
            treasuredCount = treasuredMediaCount,
            largePhotoCount = largePhotoEntries.size,
            missingLocationCount = missingLocationEntries.size,
            livePhotoCount = livePhotoEntries.size,
            animatedImageCount = animatedImageEntries.size,
            screenshotCount = screenshotEntries.size,
            specialFormatCount = specialFormatEntries.size,
            similarityGroupCount = visibleSimilarityGroups.size,
            allBurstsExpanded = allBurstsExpanded,
            onSelectSmartFilter = { smartFilter = it },
            onSelectAlbum = { selectedAlbumFilter = it },
            onToggleExpandAllBursts = {
                expandedBurstIds = if (allBurstsExpanded) {
                    emptySet()
                } else {
                    burstEntries.map { it.groupId }.toSet()
                }
            },
            availableTagCounts = descriptiveTagCounts
        )
    }

    if (showDateRangePicker) {
        TimelineDateRangePickerDialog(
            initialRange = pendingPickerInitialRange ?: searchQuery.dateRange,
            titleText = stringResource(R.string.timeline_choose_date_range),
            onConfirm = { newRange ->
                searchQuery = searchQuery.copy(dateRange = newRange)
                showDateRangePicker = false
            },
            onDismiss = { showDateRangePicker = false }
        )
    }

    val visibleLightboxPhoto = lightboxPhoto?.let { similarityPhotosById[it.id] }
    LaunchedEffect(lightboxPhoto, visibleLightboxPhoto) {
        if (lightboxPhoto != null && visibleLightboxPhoto == null) {
            lightboxPhoto = null
            similarityLightboxPhotos = null
            similarityGroupToReopen = null
        }
    }
    visibleLightboxPhoto?.let { photo ->
        val flatPhotos = remember(displayedEntries, similarityLightboxPhotos, similarityPhotosById) {
            similarityLightboxPhotos?.mapNotNull { similarityPhotosById[it.id] } ?: displayedEntries.flatMap { entry ->
                when (entry) {
                    is GalleryEntry.Single -> listOf(entry.photo)
                    is GalleryEntry.Burst -> entry.photos
                }
            }
        }
        val startIdx = flatPhotos.indexOfFirst { it.id == photo.id }.coerceAtLeast(0)
        PhotoDetailLightbox(
            photo = photo,
            photos = flatPhotos.ifEmpty { listOf(photo) },
            initialIndex = startIdx,
            onDismiss = {
                lightboxPhoto = null
                similarityLightboxPhotos = null
                similarityGroupToReopen?.let { selectedSimilarityGroup = it }
                similarityGroupToReopen = null
            },
            onKeep = onKeepPhoto,
            onTrash = onTrashPhoto,
            onToggleFavorite = onToggleFavorite
        )
    }
}


private fun filterSimilarityGroupsForGallery(
    groups: List<SimilarityGroupEntity>,
    photosById: Map<Long, PhotoItemEntity>,
    query: TimelineSearchQuery,
    semanticScores: Map<Long, Float>,
    selectedAlbum: String?
): List<SimilarityGroupEntity> {
    return groups.mapNotNull { group ->
        val orderedPhotos = group.photoIdsCsv.split(',')
            .mapNotNull { it.toLongOrNull() }
            .mapNotNull { photosById[it] }
            .filter { it.status != PhotoStatus.TRASHED.name && it.status != PhotoStatus.PURGED.name }
        if (orderedPhotos.size < 2) return@mapNotNull null
        val albumFiltered = if (selectedAlbum == null) {
            orderedPhotos
        } else {
            orderedPhotos.filter { it.bucketName == selectedAlbum }
        }
        if (albumFiltered.size < 2) return@mapNotNull null
        val searchedPhotos = filterGalleryEntriesBySearch(
            albumFiltered.map { GalleryEntry.Single(it) },
            query,
            semanticScores
        ).map { it.primaryPhoto }
        if (searchedPhotos.size < 2) return@mapNotNull null
        group.copy(
            representativePhotoId = searchedPhotos.first().id,
            photoIdsCsv = searchedPhotos.joinToString(",") { it.id.toString() },
            photoCount = searchedPhotos.size,
            totalBytes = searchedPhotos.sumOf { it.fileSizeBytes }
        )
    }
}

private fun SemanticIndexScope.canShowPhoto(photo: PhotoItemEntity): Boolean =
    photo.isSample || (includeDevice && (partialDeviceIds == null || photo.id in partialDeviceIds))

@Composable
private fun SemanticSearchFeedback(
    result: SemanticSearchResult,
    isIndexing: Boolean,
    failedPictureCount: Int,
    pictureIndexError: String?,
    onRetryQuery: () -> Unit,
    onRetryPictureIndex: () -> Unit,
    onContinuePictureIndex: () -> Unit
) {
    val lookupFailed = result.status == SemanticSearchStatus.INDEX_FAILED
    val pictureFailed = !isIndexing && (failedPictureCount > 0 || pictureIndexError != null)
    val error = lookupFailed || result.textModelUnavailable || pictureFailed
    val accent = if (error) DecoVerm else DecoGold
    Surface(
        shape = GalleryTileOutline,
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.34f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 8.dp)
            .testTag("semantic_search_state_banner")
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val statusText = when (result.status) {
                SemanticSearchStatus.SEARCHING -> stringResource(R.string.gallery_semantic_searching)
                SemanticSearchStatus.CHECKING_ACCESS -> stringResource(R.string.gallery_semantic_checking_access)
                SemanticSearchStatus.INDEX_FAILED -> stringResource(R.string.gallery_semantic_index_read_failed)
                SemanticSearchStatus.NO_INDEX -> stringResource(R.string.gallery_semantic_no_index)
                SemanticSearchStatus.READY, SemanticSearchStatus.EMPTY_NO_MATCH ->
                    if (result.indexedCount < result.totalCount) {
                        stringResource(R.string.gallery_semantic_partial)
                    } else null
                SemanticSearchStatus.INACTIVE -> null
            }
            if (statusText != null) SemanticSearchFeedbackText(statusText)
            if (result.totalCount > 0) {
                SemanticSearchFeedbackText(
                    stringResource(R.string.gallery_semantic_coverage, result.indexedCount, result.totalCount)
                )
            }
            if (result.textModelUnavailable) {
                SemanticSearchFeedbackText(stringResource(R.string.gallery_semantic_text_unavailable))
            }
            if (pictureFailed) {
                SemanticSearchFeedbackText(
                    if (failedPictureCount > 0) stringResource(R.string.gallery_semantic_picture_failures, failedPictureCount)
                    else stringResource(R.string.gallery_semantic_picture_failure)
                )
            }
            if (result.textModelUnavailable || lookupFailed) {
                TextButton(onClick = onRetryQuery, modifier = Modifier.testTag("semantic_search_retry_button")) {
                    Text(stringResource(R.string.gallery_semantic_retry_query), color = DecoVerm)
                }
            }
            if (pictureFailed && failedPictureCount > 0) {
                TextButton(onClick = onRetryPictureIndex, modifier = Modifier.testTag("semantic_index_retry_button")) {
                    Text(stringResource(R.string.gallery_semantic_retry_pictures), color = DecoVerm)
                }
            } else if (!isIndexing && result.pendingCount > 0 && result.status != SemanticSearchStatus.CHECKING_ACCESS) {
                TextButton(onClick = onContinuePictureIndex) {
                    Text(stringResource(R.string.gallery_semantic_continue_index), color = DecoInkOnGround)
                }
            }
        }
    }
}

@Composable
private fun SemanticSearchFeedbackText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = DecoDisplayFontFamily,
        color = DecoInkOnGround.copy(alpha = 0.72f)
    )
}

@Composable
private fun SimilarityGalleryIndex(
    uiState: FlipYearUiState,
    groups: List<SimilarityGroupEntity>,
    photosById: Map<Long, PhotoItemEntity>,
    onOpenGroup: (SimilarityGroupEntity) -> Unit,
    onRebuildIndex: () -> Unit,
    onCancelIndex: () -> Unit,
    onClearIndex: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visibleGroups = groups
    LazyColumn(
        modifier = modifier.testTag("similarity_gallery_index"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "similarity_status") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = when {
                        uiState.isIndexingSimilarity -> {
                            val message = uiState.similarityIndexMessage.orEmpty()
                            if (uiState.similarityIndexTotal > 0) {
                                stringResource(
                                    R.string.gallery_similarity_progress,
                                    message, uiState.similarityIndexProcessed, uiState.similarityIndexTotal
                                )
                            } else message
                        }
                        visibleGroups.isEmpty() && uiState.similarityGroups.isNotEmpty() -> stringResource(R.string.similarity_empty_filtered_explanation)
                        visibleGroups.isEmpty() -> stringResource(R.string.similarity_empty_explanation)
                        else -> stringResource(R.string.similarity_found_summary, visibleGroups.size, visibleGroups.sumOf { it.photoCount })
                    },
                    fontFamily = DecoDisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = DecoInkOnGround
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (uiState.isIndexingSimilarity) {
                        GalleryActionButton(
                            text = stringResource(R.string.gallery_similarity_cancel),
                            tone = GalleryButtonTone.IMMERSIVE,
                            onClick = onCancelIndex,
                            modifier = Modifier.testTag("similarity_cancel_button")
                        )
                    } else {
                        GalleryActionButton(
                            text = if (visibleGroups.isEmpty()) stringResource(R.string.similarity_start_index) else stringResource(R.string.similarity_rebuild_index),
                            tone = GalleryButtonTone.IMMERSIVE,
                            onClick = onRebuildIndex,
                            modifier = Modifier.testTag("similarity_rebuild_button")
                        )
                        if (visibleGroups.isNotEmpty()) {
                            GalleryActionButton(
                                text = stringResource(R.string.similarity_clear_index),
                                tone = GalleryButtonTone.IMMERSIVE,
                                onClick = onClearIndex,
                                modifier = Modifier.testTag("similarity_clear_button")
                            )
                        }
                    }
                }
            }
        }
        items(visibleGroups, key = { it.groupId }) { group ->
            val ids = group.photoIdsCsv.split(',').mapNotNull { it.toLongOrNull() }
            val representative = photosById[group.representativePhotoId] ?: ids.firstNotNullOfOrNull { photosById[it] }
            Surface(
                onClick = { onOpenGroup(group) },
                shape = RoundedCornerShape(3.dp),
                color = DecoMat.copy(alpha = 0.44f),
                border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.36f)),
                modifier = Modifier.fillMaxWidth().testTag("similarity_group_${group.groupId}")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(DecoGroundDeep)
                    ) {
                        if (representative != null) {
                            PhotoArtwork(
                                photo = representative,
                                contentDescription = stringResource(R.string.similarity_group_representative_cd),
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.similarity_group_count, group.photoCount),
                            fontFamily = DecoDisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = DecoInkOnGround
                        )
                        Text(
                            text = stringResource(R.string.similarity_group_size_hint, "%.1f".format(group.totalBytes / 1024f / 1024f)),
                            fontSize = 12.sp,
                            color = DecoInkOnGround.copy(alpha = 0.64f)
                        )
                    }
                    Text(
                        text = stringResource(R.string.similarity_organize),
                        fontFamily = DecoDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = DecoGold
                    )
                }
            }
        }
    }
}
