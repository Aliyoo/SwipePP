package com.example.ui.screens

import com.example.ui.theme.LocalMotion
import com.example.ui.theme.MotionTokens
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import android.os.Bundle
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import com.example.ui.screens.issue.DoubleRule
import com.example.ui.screens.issue.EditorialText
import com.example.ui.screens.issue.FittedArtText
import com.example.ui.screens.issue.MonoLine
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
import com.example.data.modeldist.ModelDistributionManager
import com.example.data.modeldist.ModelDownloadPhase
import com.example.data.CompressionPreset
import com.example.data.ImageFormat
import com.example.data.MediaSubtype
import com.example.data.MediaAccessLevel
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.ResolvedGeoLocation
import com.example.data.SameDayLocationMatch
import com.example.data.SimilarityGroupEntity
import com.example.data.SimilaritySensitivity
import com.example.data.inferSameDayLocations
import com.example.data.isSafelyCompressibleImage
import com.example.data.isSafelyCompressibleVideo
import com.example.sensor.rememberHapticEngine
import com.example.ui.domain.SmartLocationInferenceResult
import com.example.ui.DateRangeFilter
import com.example.ui.DescriptiveTag
import com.example.ui.FlipYearUiState
import com.example.ui.GalleryEntry
import com.example.ui.LocalFloatingDockInset
import com.example.ui.LocalMediaPreviewAvailability
import com.example.ui.LocalMemoryContinuityController
import com.example.ui.MemoryContinuityScope
import com.example.ui.MemoryContextOrigin
import com.example.ui.previewIdentity
import com.example.ui.MediaFilter
import com.example.ui.SemanticSearchResult
import com.example.ui.ActiveCleanerSession
import com.example.ui.SemanticIndexScope
import com.example.ui.SemanticSearchStatus
import com.example.ui.TimelineSearchQuery
import com.example.ui.components.BatchCompressBottomSheet
import com.example.ui.components.BatchLocationEditorSheet
import com.example.ui.components.BurstGalleryGrid
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoIconControl
import com.example.ui.components.DecoPaperGround
import com.example.ui.components.GalleryActionButton
import com.example.ui.components.GalleryButtonTone
import com.example.ui.components.GallerySmartFilter
import com.example.ui.components.displayLabel
import com.example.ui.components.GalleryZoomTier
import com.example.ui.components.GalleryZoomTierIconButton
import com.example.ui.components.formatStorageSize
import com.example.ui.components.monthChineseName
import com.example.ui.components.MonthlyClusterSummary
import com.example.ui.components.TimelineDateRangePickerDialog
import com.example.ui.components.TimelineGlobalSearchBar
import com.example.ui.components.TimelineSearchFilterSheet
import com.example.ui.components.defaultGalleryZoomTier
import com.example.ui.GallerySearchNotice
import com.example.ui.gallerySearchNotice
import com.example.ui.buildSearchHitExplanation
import com.example.ui.countDescriptiveTagMatches
import com.example.ui.extractDescriptiveKeywordTags
import com.example.ui.filterGalleryEntriesBySearch
import com.example.ui.filterTreasuredGalleryEntries
import com.example.ui.parseTimelineKeywordForEntries
import com.example.ui.splitWeakSemanticOnlyEntries
import com.example.ui.screens.gallery.BulkMoveDestinationSheet
import com.example.ui.screens.gallery.FloatingBulkActionBar
import com.example.ui.screens.gallery.GalleryActiveSearchSummaryStrip
import com.example.ui.screens.gallery.GalleryCollapsedStickyBar
import com.example.ui.screens.gallery.GalleryCoreFilterBar
import com.example.ui.screens.gallery.GalleryMoreBatchActionsSheet
import com.example.ui.screens.gallery.GallerySelectionTopBar
import com.example.ui.screens.gallery.GallerySpecialFilterDrawer
import com.example.ui.screens.gallery.GalleryTreasureCuratedHeader
import com.example.ui.screens.gallery.GalleryTreasureTeaserBanner
import com.example.ui.screens.gallery.GalleryActionsDrawer
import com.example.ui.screens.gallery.GalleryAccessStatusDrawer
import com.example.ui.screens.gallery.GalleryDrawerAction
import com.example.ui.screens.gallery.GalleryStatusRetry
import com.example.ui.screens.gallery.GallerySimilarityCompare
import com.example.ui.screens.gallery.SimilarityDraft
import com.example.ui.screens.gallery.SimilarityGalleryIndex
import com.example.ui.screens.gallery.computeGallerySpecialFilterCounts
import com.example.ui.screens.gallery.loadIgnoredSimilaritySignatures
import com.example.ui.screens.gallery.saveIgnoredSimilaritySignatures
import com.example.ui.screens.gallery.similarityGroupSignature
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.DecoVermInk
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar

private const val LARGE_PHOTO_THRESHOLD_BYTES = 3_000_000L
private const val LARGE_VIDEO_THRESHOLD_BYTES = 25L * 1024L * 1024L

internal fun PhotoItemEntity.isBlurryOrLowQuality(): Boolean {
    if (isVideo) return false
    val variant = visualVariant.uppercase()
    return variant == "BLURRY" || variant == "DARK" || variant == "OVEREXPOSED" || qualityScore < 58
}

internal val GalleryTileOutline = RoundedCornerShape(3.dp)
private const val DECO_FULL_ART_SHADOW_MIN_SP = 36f

/** 展示标题：DecoDisplay Bold，不叠投影。 */
@Composable
internal fun DecoArtTitle(
    text: String,
    fontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        color = DecoInkOnGround,
        style = TextStyle(
            fontFamily = DecoDisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            letterSpacing = 0.8.sp
        ),
        modifier = modifier
    )
}

/** 金边跳签（选中金底 + 内衬字，未选中金描边透明底） */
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
        GallerySmartFilter.BLURRY_LOW_QUALITY -> allEntries.mapNotNull { entry ->
            when (entry) {
                is GalleryEntry.Single -> entry.takeIf { it.photo.isBlurryOrLowQuality() }
                is GalleryEntry.Burst -> {
                    val matchedPhotos = entry.photos.filter { it.isBlurryOrLowQuality() }
                    if (matchedPhotos.isEmpty()) {
                        null
                    } else {
                        val matchedIds = matchedPhotos.mapTo(hashSetOf()) { it.id }
                        entry.copy(
                            searchMatchedPhotoIds = matchedIds,
                            preferredRepresentativePhotoId = entry.representativePhoto.id
                                .takeIf { it in matchedIds }
                                ?: matchedPhotos.first().id
                        )
                    }
                }
            }
        }
        GallerySmartFilter.LARGE_PHOTOS -> largePhotoEntries ?: allEntries.filter { entry ->
            when (entry) {
                is GalleryEntry.Single -> !entry.photo.isVideo && entry.photo.fileSizeBytes >= LARGE_PHOTO_THRESHOLD_BYTES
                is GalleryEntry.Burst -> entry.photos.any { !it.isVideo && it.fileSizeBytes >= LARGE_PHOTO_THRESHOLD_BYTES }
            }
        }
        GallerySmartFilter.LARGE_VIDEOS -> allEntries.filter { entry ->
            entry.anyPhoto { it.isVideo && it.fileSizeBytes >= LARGE_VIDEO_THRESHOLD_BYTES }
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
        GallerySmartFilter.CHAT_SAVES -> allEntries.filter { entry ->
            entry.anyPhoto {
                it.mediaSubtypeKind in setOf(MediaSubtype.CHAT_SAVE, MediaSubtype.DOWNLOAD)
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
        base.mapNotNull { entry ->
            when (entry) {
                is GalleryEntry.Single -> entry.takeIf { it.photo.bucketName == selectedAlbum }
                is GalleryEntry.Burst -> {
                    val photos = entry.photos.filter { it.bucketName == selectedAlbum }
                    when (photos.size) {
                        0 -> null
                        1 -> GalleryEntry.Single(photos.single())
                        else -> entry.copy(photos = photos,
                            bestPhoto = entry.bestPhoto.takeIf { it in photos } ?: photos.first())
                    }
                }
            }
        }
    }
}

internal fun galleryGridColumnsForLayout(preferredColumns: Int, availableWidthDp: Float, fontScale: Float): Int = when {
    availableWidthDp < 360f || fontScale >= 1.3f -> 2
    availableWidthDp < 420f -> 3
    else -> preferredColumns.coerceIn(3, 4)
}

data class GalleryLaunchRequest(
    val token: Long,
    val smartFilter: GallerySmartFilter,
    val autoStartSequentialSimilar: Boolean = false
)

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
    onInferSmartLocations: (suspend (List<PhotoItemEntity>) -> SmartLocationInferenceResult)? = null,
    onReverseGeocodeLocation: (suspend (Double, Double) -> ResolvedGeoLocation)? = null,
    semanticIndexScope: SemanticIndexScope = SemanticIndexScope(includeDevice = true),
    semanticIndexRowsRevision: Flow<Long> = flowOf(0L),
    resumableGalleryCleanup: ActiveCleanerSession? = null,
    onResumeGalleryCleanup: (ActiveCleanerSession) -> Unit = {},
    onRequestMediaPermission: () -> Unit = {},
    onRetryScanDeviceMedia: () -> Unit = {},
    onRetryFailedBackgroundWork: () -> Unit = {},
    onTriggerGpsBackfill: (Boolean) -> Unit = {},
    isGalleryActive: Boolean = true,
    onComputeSemanticSearchResult: suspend (String, SemanticIndexScope) -> SemanticSearchResult = { _, _ -> SemanticSearchResult() },
    onContinuePictureIndex: () -> Unit = {},
    onGalleryExit: () -> Unit = {},
    onSelectionModeChanged: (Boolean) -> Unit = {},
    onToggleFavorite: (PhotoItemEntity, Boolean) -> Unit = { p, f -> onKeepPhoto(p, f) },
    onSecurePrivatePhoto: (PhotoItemEntity) -> Unit = {},
    onStartCustomCleanup: (title: String, photoIds: Set<Long>, includeReviewed: Boolean) -> Unit = { _, _, _ -> },
    onStartMemoryReview: () -> Unit = {},
    onStartSimilarityIndex: () -> Unit = {},
    onCancelSimilarityIndex: () -> Unit = {},
    onClearSimilarityIndex: () -> Unit = {},
    onSelectSimilaritySensitivity: (SimilaritySensitivity) -> Unit = {},
    onKeepOnlySimilarPhoto: (List<PhotoItemEntity>, PhotoItemEntity) -> Unit = { _, _ -> },
    onStartMonthCleanup: (year: Int, month: Int, includeReviewed: Boolean) -> Unit = { _, _, _ -> },
    onResetGlobalMediaFilter: () -> Unit = {},
    onConsumeTreasureGalleryRequest: () -> Unit = {},
    onOpenVault: () -> Unit = {},
    onReturnToToday: () -> Unit = {},
    onOpenPrivateAlbum: () -> Unit = {},
    onOpenWorkbench: (() -> Unit)? = null,
    launchRequest: GalleryLaunchRequest? = null,
    onConsumeLaunchRequest: () -> Unit = {},
    galleryColumns: Int = 3,
    editorial: EditorialNavigation? = null,
    modifier: Modifier = Modifier
) {
    val hapticEngine = rememberHapticEngine()
    var expandedBurstIds by rememberSaveable(stateSaver = galleryExpandedBurstsSaver) { mutableStateOf(emptySet<String>()) }
    var smartFilter by rememberSaveable { mutableStateOf(GallerySmartFilter.ALL) }
    var selectedAlbumFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedSimilarityGroup by remember { mutableStateOf<SimilarityGroupEntity?>(null) }
    var similarityGroupToReopen by remember { mutableStateOf<SimilarityGroupEntity?>(null) }
    var similarityLightboxPhotos by remember { mutableStateOf<List<PhotoItemEntity>?>(null) }
    var sequentialGroupQueue by remember { mutableStateOf<List<String>>(emptyList()) }
    var sequentialCursor by remember { mutableIntStateOf(0) }
    var sequentialReviewedCount by remember { mutableIntStateOf(0) }
    var sequentialCleanedCount by remember { mutableIntStateOf(0) }
    var sequentialCleanedBytes by remember { mutableStateOf(0L) }
    var sequentialDoneSummary by remember { mutableStateOf<Triple<Int, Int, Long>?>(null) }
    var pendingAutoSequential by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var similarityDraft by remember { mutableStateOf(SimilarityDraft()) }
    var ignoredSimilaritySignatures by remember(context) {
        mutableStateOf(loadIgnoredSimilaritySignatures(context))
    }
    var lightboxPhoto by remember { mutableStateOf<PhotoItemEntity?>(null) }
    var galleryZoomTier by rememberSaveable { mutableStateOf(defaultGalleryZoomTier(galleryColumns)) }
    var treasureZoomTier by rememberSaveable { mutableStateOf(GalleryZoomTier.WATERFALL_2) }
    LaunchedEffect(galleryColumns) {
        if (!galleryZoomTier.isWaterfall) {
            galleryZoomTier = defaultGalleryZoomTier(galleryColumns)
        }
    }

    var explicitSelectionMode by remember { mutableStateOf(false) }
    var selectedPhotoIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showMoreActionsSheet by remember { mutableStateOf(false) }
    var showGalleryStatusPanel by remember { mutableStateOf(false) }
    var showSpecialFilterDrawer by remember { mutableStateOf(false) }
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    val isHeaderCollapsedState = remember { mutableStateOf(false) }
    val activeMonthClusterState = remember { mutableStateOf<MonthlyClusterSummary?>(null) }
    var dismissedPartialAccessHint by rememberSaveable { mutableStateOf(false) }
    var lastPermissionScopeKey by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingStatusRetry by remember { mutableStateOf<GalleryStatusRetry?>(null) }
    var statusRetryResult by remember { mutableStateOf<String?>(null) }
    var showMoveSheet by remember { mutableStateOf(false) }
    var showCompressSheet by remember { mutableStateOf(false) }
    var showLocationSheet by remember { mutableStateOf(false) }

    var rawSearchKeyword by rememberSaveable { mutableStateOf("") }
    var searchQuery by rememberSaveable(stateSaver = galleryQuerySaver) { mutableStateOf(TimelineSearchQuery()) }
    var showSearchFilterSheet by remember { mutableStateOf(false) }
    var readingAnchor by rememberSaveable { mutableStateOf<Long?>(null) }
    var showDateRangePicker by remember { mutableStateOf(false) }
    var pendingPickerInitialRange by remember { mutableStateOf<DateRangeFilter?>(null) }
    val permissionScopeKey = remember(uiState.mediaAccessLevel, uiState.inaccessibleMediaIds) {
        uiState.mediaAccessLevel.ordinal.toLong() * 1_000_003L +
            uiState.inaccessibleMediaIds.hashCode().toLong() * 31L + uiState.inaccessibleMediaIds.size
    }
    LaunchedEffect(uiState.isLoading, permissionScopeKey) {
        if (!uiState.isLoading && lastPermissionScopeKey != permissionScopeKey) {
            lastPermissionScopeKey = permissionScopeKey
            dismissedPartialAccessHint = false
        }
    }
    val latestUiState by rememberUpdatedState(uiState)
    LaunchedEffect(pendingStatusRetry) {
        val retry = pendingStatusRetry ?: return@LaunchedEffect
        fun isRunning(state: FlipYearUiState): Boolean = when (retry) {
            GalleryStatusRetry.SCAN -> state.isScanningDevice
            GalleryStatusRetry.GPS -> state.isIndexingGps
            GalleryStatusRetry.BACKGROUND -> state.isRetryingBackgroundWork
        }
        val started = withTimeoutOrNull(1_500L) {
            snapshotFlow { isRunning(latestUiState) }.first { it }
        } != null
        if (started) {
            snapshotFlow { isRunning(latestUiState) }.first { !it }
        } else {
            // Zero-work retries can finish without ever publishing a progress state.
            delay(220L)
        }
        val completedState = latestUiState
        statusRetryResult = when (retry) {
            GalleryStatusRetry.SCAN -> context.getString(
                if (completedState.scanError == null) R.string.gallery_status_retry_scan_success
                else R.string.gallery_status_retry_scan_failure
            )
            GalleryStatusRetry.GPS -> context.getString(
                if (com.example.ui.BackgroundWorkKind.GPS !in completedState.backgroundWorkFailures)
                    R.string.gallery_status_retry_gps_success
                else R.string.gallery_status_retry_gps_failure
            )
            GalleryStatusRetry.BACKGROUND -> {
                val failedCount = completedState.backgroundWorkFailures.values.sumOf { it.failedCount } +
                    if (com.example.ui.BackgroundWorkKind.SMART_TAGS !in completedState.backgroundWorkFailures) {
                        completedState.smartTagFailedCount
                    } else 0
                context.getString(
                    if (failedCount == 0) R.string.gallery_status_retry_index_success
                    else R.string.gallery_status_retry_index_failure,
                    failedCount
                )
            }
        }
        pendingStatusRetry = null
    }
    LaunchedEffect(statusRetryResult) {
        val result = statusRetryResult ?: return@LaunchedEffect
        delay(3_000L)
        if (statusRetryResult == result) statusRetryResult = null
    }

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

    val memoryContinuityController = LocalMemoryContinuityController.current
    val treasureMemoryScopeTitleTemplate = stringResource(R.string.memory_scope_month_title)

    LaunchedEffect(uiState.pendingTreasureGalleryRequest) {
        val request = uiState.pendingTreasureGalleryRequest ?: return@LaunchedEffect
        explicitSelectionMode = false
        selectedPhotoIds = emptySet()
        smartFilter = GallerySmartFilter.TREASURED
        selectedAlbumFilter = null
        rawSearchKeyword = ""
        if (request.year != null && request.month != null) {
            // 明确的「查看本月珍藏」请求决定当前回忆：旧回忆月份若不跟着切换，
            // 刚珍藏的当月照片会被交叉过滤成空集。
            memoryContinuityController?.show(
                MemoryContinuityScope(
                    title = treasureMemoryScopeTitleTemplate.format(request.year, monthChineseName(request.month)),
                    year = request.year,
                    month = request.month
                )
            )
        }
        // A shared chapter is already a date constraint. Do not create a second,
        // indistinguishable user date that would survive "all months" on either tab.
        searchQuery = if (memoryContinuityController == null && request.year != null && request.month != null) {
            TimelineSearchQuery(
                dateRange = DateRangeFilter.monthPreset(request.year, request.month)
            )
        } else {
            TimelineSearchQuery()
        }
        onResetGlobalMediaFilter()
        onConsumeTreasureGalleryRequest()
    }

    val clearConditions = remember {
        {
            rawSearchKeyword = ""
            searchQuery = TimelineSearchQuery()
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
            isSearchExpanded ||
                rawSearchKeyword.isNotBlank() ||
                searchQuery.isActive ||
                smartFilter != GallerySmartFilter.ALL ||
                selectedAlbumFilter != null
            )
    ) {
        when {
            isSearchExpanded -> isSearchExpanded = false
            rawSearchKeyword.isNotBlank() || searchQuery.isActive || selectedAlbumFilter != null -> {
                clearConditions()
            }
            else -> smartFilter = GallerySmartFilter.ALL
        }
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
    val previewFailures = LocalMediaPreviewAvailability.current?.failures.orEmpty()
    val accessibleEntries = remember(uiState.galleryEntries, includeDevice, partialIds) {
        if (includeDevice && partialIds == null) uiState.galleryEntries
        else uiState.galleryEntries.restrictGalleryPhotos(semanticIndexScope::canShowPhoto)
    }
    val memoryScope = memoryContinuityController?.current
    val memoryScopedEntries = remember(accessibleEntries, memoryScope) {
        if (memoryScope == null) accessibleEntries
        else accessibleEntries.restrictGalleryPhotos(memoryScope::matches)
    }
    val allEntries = remember(memoryScopedEntries, previewFailures) {
        if (previewFailures.isEmpty()) memoryScopedEntries else memoryScopedEntries.restrictGalleryPhotos {
            it.previewIdentity() !in previewFailures
        }
    }
    LaunchedEffect(memoryScope?.focusPhotoId, allEntries) {
        val focusId = memoryScope?.focusPhotoId ?: return@LaunchedEffect
        val isInScope = allEntries.any { entry ->
            when (entry) {
                is GalleryEntry.Single -> entry.photo.id == focusId
                is GalleryEntry.Burst -> entry.photos.any { it.id == focusId }
            }
        }
        if (isInScope) readingAnchor = focusId
    }
    val hiddenPreviewCount = remember(memoryScopedEntries, previewFailures) {
        if (previewFailures.isEmpty()) 0 else memoryScopedEntries.sumOf { entry ->
            when (entry) {
                is GalleryEntry.Single -> if (entry.photo.previewIdentity() in previewFailures) 1 else 0
                is GalleryEntry.Burst -> entry.photos.count { it.previewIdentity() in previewFailures }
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

    LaunchedEffect(existingAlbums, selectedAlbumFilter, uiState.isLoading, semanticIndexScope.refreshingAccess) {
        if (!uiState.isLoading && !semanticIndexScope.refreshingAccess &&
            selectedAlbumFilter != null && selectedAlbumFilter !in existingAlbums) {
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
    val modelStatuses by ModelDistributionManager.downloadStatuses.collectAsState()
    val textModelReady = modelStatuses[ModelDistributionManager.CN_CLIP_TEXT.id]?.phase == ModelDownloadPhase.READY
    val semanticResultState = remember(visualQuery, semanticIndexScope, semanticRetryNonce, textModelReady) {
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
    // 相似组同样按当前回忆过滤：否则「逐张整理」会把其他月份的照片带进整理队列。
    // 忽略状态仍用未过滤的原始组签名，避免回忆切换后误恢复。
    val similarityPhotosById = remember(uiState.allAccessiblePhotos, includeDevice, partialIds, memoryScope) {
        uiState.allAccessiblePhotos
            .filter(semanticIndexScope::canShowPhoto)
            .filter { memoryScope == null || memoryScope.matches(it) }
            .associateBy { it.id }
    }
    val similarScopePhotos = remember(similarityPhotosById, uiState.mediaFilter) {
        if (uiState.mediaFilter == MediaFilter.VIDEOS) emptyMap()
        else similarityPhotosById
    }
    val allFilteredSimilarityGroups = remember(
        uiState.similarityGroups,
        similarScopePhotos,
        searchQuery,
        semanticScores,
        selectedAlbumFilter
    ) {
        filterSimilarityGroupsForGallery(
            groups = uiState.similarityGroups,
            photosById = similarScopePhotos,
            query = searchQuery,
            semanticScores = semanticScores,
            selectedAlbum = selectedAlbumFilter
        )
    }
    val sourceSimilaritySignatures = remember(uiState.similarityGroups) {
        uiState.similarityGroups.associate { it.groupId to similarityGroupSignature(it) }
    }
    val visibleSimilarityGroups = remember(allFilteredSimilarityGroups, ignoredSimilaritySignatures, sourceSimilaritySignatures) {
        if (ignoredSimilaritySignatures.isEmpty()) allFilteredSimilarityGroups
        else allFilteredSimilarityGroups.filterNot { group ->
            (sourceSimilaritySignatures[group.groupId] ?: similarityGroupSignature(group)) in ignoredSimilaritySignatures
        }
    }
    val ignoredSimilarityGroupCount = allFilteredSimilarityGroups.size - visibleSimilarityGroups.size

    fun startSequentialSimilarityReview(orderedGroups: List<SimilarityGroupEntity>) {
        if (orderedGroups.isEmpty()) return
        sequentialDoneSummary = null
        sequentialGroupQueue = orderedGroups.map { it.groupId }
        sequentialCursor = 0
        sequentialReviewedCount = 0
        sequentialCleanedCount = 0
        sequentialCleanedBytes = 0L
        similarityDraft = SimilarityDraft()
        selectedSimilarityGroup = orderedGroups.first()
    }

    LaunchedEffect(launchRequest?.token) {
        val req = launchRequest ?: return@LaunchedEffect
        explicitSelectionMode = false
        selectedPhotoIds = emptySet()
        rawSearchKeyword = ""
        searchQuery = TimelineSearchQuery()
        selectedAlbumFilter = null
        smartFilter = req.smartFilter
        if (req.smartFilter == GallerySmartFilter.SIMILAR_PHOTOS && req.autoStartSequentialSimilar) {
            pendingAutoSequential = true
        }
        if (uiState.mediaFilter != MediaFilter.ALL) {
            onResetGlobalMediaFilter()
        }
        onConsumeLaunchRequest()
    }

    LaunchedEffect(pendingAutoSequential, visibleSimilarityGroups, uiState.isIndexingSimilarity) {
        if (!pendingAutoSequential) return@LaunchedEffect
        if (visibleSimilarityGroups.isNotEmpty()) {
            pendingAutoSequential = false
            startSequentialSimilarityReview(visibleSimilarityGroups)
        } else if (!uiState.isIndexingSimilarity) {
            pendingAutoSequential = false
        }
    }

    LaunchedEffect(sequentialDoneSummary) {
        val summary = sequentialDoneSummary ?: return@LaunchedEffect
        delay(5_000L)
        if (sequentialDoneSummary == summary) sequentialDoneSummary = null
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
    val searchHitExplanation = remember(displayedEntries, parsedSearchKeyword, semanticScores) {
        buildSearchHitExplanation(displayedEntries, parsedSearchKeyword, semanticScores)
    }

    val isRelevanceRanked = searchQuery.keyword.isNotBlank() &&
        (parsedSearchKeyword.visualTokens.isNotEmpty() || parsedSearchKeyword.locationOrAlbumTokens.isNotEmpty())

    val cleanupPhotoIds = remember(displayedEntries, uiState.inaccessibleBurstGroupIds) {
        galleryCleanupPhotoIds(displayedEntries, uiState.inaccessibleBurstGroupIds)
    }
    val displayedPhotos = remember(displayedEntries, isSelectionMode) {
        if (!isSelectionMode) {
            emptyList()
        } else {
            val result = ArrayList<PhotoItemEntity>(displayedEntries.size)
            for (entry in displayedEntries) {
                when (entry) {
                    is GalleryEntry.Single -> result.add(entry.photo)
                    is GalleryEntry.Burst -> result.addAll(entry.photos.filter { entry.searchMatchedPhotoIds?.contains(it.id) != false })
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
        selectedPhotos.count { if (it.isVideo) isSafelyCompressibleVideo(it) else isSafelyCompressibleImage(it) }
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
    val effectiveBottomInset = if (isSelectionMode) 96.dp else floatingDockInset
    val similarityMode = smartFilter == GallerySmartFilter.SIMILAR_PHOTOS
    val isTreasureMode = smartFilter == GallerySmartFilter.TREASURED
    val effectiveZoomTier = if (isTreasureMode) treasureZoomTier else galleryZoomTier
    val updateEffectiveZoomTier = remember(isTreasureMode) {
        { next: GalleryZoomTier ->
            if (isTreasureMode) {
                treasureZoomTier = next
            } else {
                galleryZoomTier = next
            }
        }
    }
    val unlocatedCountInFilter = uiState.unlocatedPhotos.count { photo ->
        when (uiState.mediaFilter) {
            MediaFilter.ALL -> true
            MediaFilter.PHOTOS -> !photo.isVideo
            MediaFilter.VIDEOS -> photo.isVideo
        }
    }
    val hasActiveSearchConditions = rawSearchKeyword.isNotBlank() ||
        searchQuery.isActive || selectedAlbumFilter != null
    val activeSearchSummaryText = remember(rawSearchKeyword, searchQuery, selectedAlbumFilter) {
        buildList {
            rawSearchKeyword.trim().takeIf { it.isNotEmpty() }?.let(::add)
            searchQuery.dateRange?.takeIf { it.isActive }?.let { add(it.formatDisplayLabel()) }
            addAll(searchQuery.selectedLocations)
            addAll(searchQuery.selectedTags.map { it.label })
            addAll(searchQuery.selectedKeywordTags)
            selectedAlbumFilter?.let(::add)
        }.joinToString(" · ")
    }
    val hasSpecialFilterActive = smartFilter != GallerySmartFilter.ALL && smartFilter != GallerySmartFilter.TREASURED
    val hasActiveFilterBadge = hasSpecialFilterActive || hasActiveSearchConditions

    val treasuredPreviewPhotos = remember(treasuredEntries) {
        treasuredEntries.take(3).map { it.primaryPhoto }
    }
    val treasuredRollCount = remember(treasuredEntries) {
        treasuredEntries.mapTo(HashSet()) { it.primaryPhoto.year * 100 + it.primaryPhoto.month }.size
    }
    val specialFilterCounts = remember(allEntries, visibleSimilarityGroups.size, showSpecialFilterDrawer) {
        if (showSpecialFilterDrawer) {
            computeGallerySpecialFilterCounts(allEntries, visibleSimilarityGroups.size)
        } else {
            emptyMap()
        }
    }

    LaunchedEffect(isSelectionMode, isSearchExpanded, similarityMode, displayedEntries.isEmpty(), smartFilter) {
        if (isSelectionMode || isSearchExpanded || similarityMode || displayedEntries.isEmpty()) {
            isHeaderCollapsedState.value = false
        }
    }
    LaunchedEffect(isRelevanceRanked, displayedEntries.isEmpty(), similarityMode) {
        if (isRelevanceRanked || displayedEntries.isEmpty() || similarityMode) {
            activeMonthClusterState.value = null
        }
    }

    val density = LocalDensity.current
    // Plain primitive box instead of MutableFloatState so every touch-move pixel
    // does zero Compose Snapshot writes during scrolling.
    val headerScrollAccumPx = remember { FloatArray(1) }
    val collapseThresholdPx = remember(density) { with(density) { 52.dp.toPx() } }
    val expandThresholdPx = remember(density) { with(density) { 26.dp.toPx() } }
    val latestCollapseBlocked by rememberUpdatedState(
        isSelectionMode || isSearchExpanded || similarityMode || displayedEntries.isEmpty()
    )
    val headerCollapseConnection = remember(collapseThresholdPx, expandThresholdPx) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (latestCollapseBlocked) {
                    headerScrollAccumPx[0] = 0f
                    return Offset.Zero
                }
                val dy = consumed.y
                val collapsed = isHeaderCollapsedState.value
                if (dy < -1f) {
                    if (!collapsed) {
                        val next = (headerScrollAccumPx[0] - dy).coerceAtLeast(0f)
                        if (next >= collapseThresholdPx) {
                            isHeaderCollapsedState.value = true
                            headerScrollAccumPx[0] = 0f
                        } else {
                            headerScrollAccumPx[0] = next
                        }
                    } else {
                        headerScrollAccumPx[0] = 0f
                    }
                } else if (dy > 1f) {
                    if (collapsed) {
                        val next = (headerScrollAccumPx[0] + dy).coerceAtLeast(0f)
                        if (next >= expandThresholdPx) {
                            isHeaderCollapsedState.value = false
                            headerScrollAccumPx[0] = 0f
                        } else {
                            headerScrollAccumPx[0] = next
                        }
                    } else {
                        headerScrollAccumPx[0] = 0f
                    }
                }
                return Offset.Zero
            }
        }
    }

    val layoutControl: (@Composable () -> Unit)? =
        if (!similarityMode && displayedEntries.isNotEmpty()) {
            {
                GalleryZoomTierIconButton(
                    currentTier = effectiveZoomTier,
                    onClick = {
                        hapticEngine.pageFlipLift()
                        updateEffectiveZoomTier(effectiveZoomTier.nextByTap(galleryColumns))
                    },
                    modifier = Modifier.testTag("gallery_zoom_tier_toggle"),
                    visualSize = 30.dp
                )
            }
        } else null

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
                val motion = LocalMotion.current
                AnimatedContent(
                    targetState = isSelectionMode,
                    transitionSpec = {
                        if (motion.reduced) {
                            motion.fadeThroughEnter() togetherWith motion.fadeThroughExit()
                        } else {
                            (fadeIn(motion.fadeInSpec()) + slideInVertically(motion.fadeInSpec()) { -it / 4 }) togetherWith
                                (fadeOut(motion.fadeOutSpec()) + slideOutVertically(motion.fadeOutSpec()) { -it / 4 })
                        }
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
                        val sheetCounts = remember(displayedEntries) {
                            var n = 0
                            val rolls = HashSet<Int>()
                            for (e in displayedEntries) {
                                n += when (e) {
                                    is GalleryEntry.Single -> 1
                                    is GalleryEntry.Burst -> e.photos.size
                                }
                                rolls += e.primaryPhoto.year * 100 + e.primaryPhoto.month
                            }
                            n to rolls.size
                        }
                        GalleryCollapsibleHeaderHost(
                            isHeaderCollapsedState = isHeaderCollapsedState,
                            activeMonthClusterState = activeMonthClusterState,
                            isTreasureMode = isTreasureMode,
                            hasSpecialFilterActive = hasSpecialFilterActive,
                            smartFilter = smartFilter,
                            reducedMotion = motion.reduced,
                            collapsedContent = { stickyTitleLabel ->
                                GalleryCollapsedStickyBar(
                                    titleLabel = stickyTitleLabel,
                                    isTreasureMode = isTreasureMode,
                                    hasActiveFilterBadge = hasActiveFilterBadge,
                                    showLayoutToggle = !similarityMode && displayedEntries.isNotEmpty(),
                                    currentZoomTier = effectiveZoomTier,
                                    onExpandHeader = {
                                        hapticEngine.pageFlipLift()
                                        isHeaderCollapsedState.value = false
                                    },
                                    onOpenSearch = {
                                        hapticEngine.pageFlipLift()
                                        isHeaderCollapsedState.value = false
                                        isSearchExpanded = true
                                    },
                                    onOpenSpecialFilters = {
                                        hapticEngine.pageFlipLift()
                                        showSpecialFilterDrawer = true
                                    },
                                    onToggleLayout = {
                                        hapticEngine.pageFlipLift()
                                        updateEffectiveZoomTier(effectiveZoomTier.nextByTap(galleryColumns))
                                    }
                                )
                            },
                            expandedContent = {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    var showTools by remember { mutableStateOf(false) }
                                    val cleanupLabel = stringResource(if (selectedAlbumFilter != null ||
                                        searchQuery.isActive || smartFilter != GallerySmartFilter.ALL
                                    ) R.string.gallery_cleanup_current else R.string.gallery_cleanup_start_scope)
                                    val fallbackCleanupTitle = when {
                                        selectedAlbumFilter != null -> stringResource(R.string.gallery_cleanup_album_title, selectedAlbumFilter.orEmpty())
                                        smartFilter != GallerySmartFilter.ALL -> stringResource(R.string.gallery_cleanup_filter_title, smartFilter.displayLabel())
                                        searchQuery.keyword.isNotBlank() -> stringResource(R.string.gallery_cleanup_search_title, searchQuery.keyword.trim())
                                        searchQuery.isActive -> stringResource(R.string.gallery_cleanup_filtered_title)
                                        else -> stringResource(R.string.gallery_cleanup_all_title)
                                    }
                                    val scopeLabels = buildList {
                                        memoryScope?.title?.let(::add)
                                        selectedAlbumFilter?.let(::add)
                                        if (smartFilter != GallerySmartFilter.ALL) add(smartFilter.displayLabel())
                                        if (uiState.mediaFilter != MediaFilter.ALL) add(uiState.mediaFilter.label)
                                        searchQuery.dateRange?.takeIf { it.isActive }?.let { add(it.formatDisplayLabel()) }
                                        addAll(searchQuery.selectedLocations)
                                        addAll(searchQuery.selectedTags.map { it.label })
                                        addAll(searchQuery.selectedKeywordTags)
                                        searchQuery.keyword.trim().takeIf { it.isNotEmpty() }?.let(::add)
                                    }
                                    val scopeText = scopeLabels.joinToString(" · ")
                                    val cleanupTitle = if (scopeText.isEmpty() || (!searchQuery.isActive && memoryScope == null)) fallbackCleanupTitle else
                                        stringResource(R.string.gallery_cleanup_exact_title, scopeText)
                                    val canCleanCurrentScope = !similarityMode && cleanupPhotoIds.isNotEmpty() &&
                                        rawSearchKeyword == searchQuery.keyword &&
                                        semanticSearchResult.status != SemanticSearchStatus.SEARCHING

                                    // 紧凑刊头：左侧「画廊」+ 精简统计，右侧核心动作 + 按需搜索按钮
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 20.dp, end = 10.dp, top = 6.dp)
                                            .testTag("gallery_header_actions"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("gallery_header_identity"),
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            FittedArtText(
                                                text = stringResource(R.string.nav_gallery),
                                                baseStyle = EditorialText.disp(32.sp, DecoInkOnGround, spacing = 4.sp),
                                                color = DecoInkOnGround,
                                                maxFontSize = 32.sp,
                                                minFontSize = 20.sp,
                                            )
                                            MonoLine(
                                                text = stringResource(R.string.gallery_contact_sheet_meta, sheetCounts.first, sheetCounts.second),
                                                color = DecoInkOnGround.copy(alpha = 0.68f),
                                                modifier = Modifier.testTag("contact_sheet_meta"),
                                                size = 10.sp
                                            )
                                        }
                                        if (allEntries.isNotEmpty() || similarityMode) {
                                            DecoIconControl(
                                                kind = if (isSearchExpanded) DecoIconKind.CLOSE else DecoIconKind.SEARCH,
                                                contentDescription = stringResource(
                                                    if (isSearchExpanded) R.string.gallery_search_close_cd else R.string.gallery_search_open_cd
                                                ),
                                                tint = if (isSearchExpanded || hasActiveSearchConditions) DecoInkOnGround else DecoGold,
                                                onClick = {
                                                    hapticEngine.pageFlipLift()
                                                    isSearchExpanded = !isSearchExpanded
                                                },
                                                modifier = Modifier.testTag("gallery_search_toggle_button"),
                                                iconSize = 19.dp
                                            )
                                        }
                                        if (allEntries.isNotEmpty()) DecoIconControl(
                                            DecoIconKind.PHOTO_LIBRARY,
                                            stringResource(R.string.gallery_easy_review),
                                            DecoGold,
                                            {
                                                hapticEngine.pageFlipLift()
                                                onStartMemoryReview()
                                            },
                                            Modifier.testTag("gallery_memory_review_button"),
                                            iconSize = 19.dp
                                        )
                                        if (!similarityMode && displayedEntries.isNotEmpty()) DecoIconControl(
                                            DecoIconKind.SELECT_ALL,
                                            stringResource(R.string.gallery_multiselect),
                                            DecoGold,
                                            {
                                                hapticEngine.bookshelfDetent()
                                                explicitSelectionMode = true
                                            },
                                            Modifier.testTag("gallery_enter_multiselect_button"),
                                            iconSize = 19.dp
                                        )
                                        if (onOpenWorkbench != null) DecoIconControl(
                                            DecoIconKind.DASHBOARD,
                                            stringResource(R.string.workbench_entry_cd),
                                            DecoGold,
                                            {
                                                hapticEngine.pageFlipLift()
                                                onOpenWorkbench()
                                            },
                                            Modifier.testTag("gallery_open_workbench_button"),
                                            iconSize = 19.dp
                                        )
                                        Box {
                                            DecoIconControl(
                                                DecoIconKind.MORE_HORIZ,
                                                stringResource(R.string.gallery_tools),
                                                DecoGold,
                                                { showTools = true },
                                                Modifier.testTag("gallery_tools_button"),
                                                iconSize = 19.dp
                                            )
                                            if (showTools) GalleryActionsDrawer(
                                                title = stringResource(R.string.gallery_tools),
                                                onDismiss = { showTools = false },
                                                modifier = Modifier.testTag("gallery_tools_drawer")
                                            ) {
                                                GalleryDrawerAction(
                                                    text = {
                                                        Text(stringResource(R.string.gallery_access_status_action),
                                                            style = DecoType.Action, color = DecoInkOnGround)
                                                    },
                                                    leadingIcon = { DecoIcon(DecoIconKind.INFO, DecoGold) },
                                                    modifier = Modifier.testTag("gallery_access_status_action"),
                                                    onClick = {
                                                        showTools = false
                                                        showGalleryStatusPanel = true
                                                    }
                                                )
                                                if (canCleanCurrentScope) GalleryDrawerAction(
                                                    text = {
                                                        Text(cleanupLabel, style = DecoType.Action, color = DecoInkOnGround)
                                                    },
                                                    leadingIcon = { DecoIcon(DecoIconKind.SWIPE_CLEANUP, DecoGold) },
                                                    modifier = Modifier.testTag("gallery_swipe_clean_button"),
                                                    onClick = {
                                                        showTools = false
                                                        hapticEngine.pageFlipLift()
                                                        onStartCustomCleanup(cleanupTitle, cleanupPhotoIds, true)
                                                    }
                                                )
                                                if (resumableGalleryCleanup != null) GalleryDrawerAction(
                                                    text = {
                                                        Column {
                                                            Text(stringResource(R.string.cleanup_resume_action),
                                                                style = DecoType.Action, color = DecoInkOnGround)
                                                            Text(resumableGalleryCleanup.spec.title, style = DecoType.Meta,
                                                                color = DecoInkOnGround.copy(alpha = 0.74f))
                                                        }
                                                    },
                                                    leadingIcon = { DecoIcon(DecoIconKind.SWIPE_CLEANUP, DecoGold) },
                                                    modifier = Modifier.testTag("gallery_context_resume"),
                                                    onClick = {
                                                        showTools = false
                                                        hapticEngine.pageFlipLift()
                                                        onResumeGalleryCleanup(resumableGalleryCleanup)
                                                    }
                                                )
                                                val similarCount = visibleSimilarityGroups.size
                                                GalleryDrawerAction(
                                                    text = {
                                                        Column {
                                                            Text(stringResource(R.string.gallery_tools_similar),
                                                                style = DecoType.Action, color = DecoInkOnGround)
                                                            Text(
                                                                if (similarCount > 0)
                                                                    stringResource(R.string.gallery_tools_similar_count, similarCount)
                                                                else stringResource(R.string.gallery_tools_similar_empty),
                                                                style = DecoType.Meta,
                                                                color = DecoInkOnGround.copy(alpha = 0.74f)
                                                            )
                                                        }
                                                    },
                                                    leadingIcon = { DecoIcon(DecoIconKind.LAYERS, DecoGold) },
                                                    modifier = Modifier.testTag("gallery_tools_similar"),
                                                    onClick = {
                                                        showTools = false
                                                        hapticEngine.pageFlipLift()
                                                        smartFilter = GallerySmartFilter.SIMILAR_PHOTOS
                                                    }
                                                )
                                                val vaultPendingCount = uiState.trashedPhotos.count { !it.isSample }
                                                GalleryDrawerAction(
                                                    text = {
                                                        Column {
                                                            Text(stringResource(R.string.gallery_tools_vault),
                                                                style = DecoType.Action, color = DecoInkOnGround)
                                                            Text(
                                                                if (vaultPendingCount > 0)
                                                                    stringResource(R.string.gallery_tools_vault_pending, vaultPendingCount)
                                                                else stringResource(R.string.gallery_tools_vault_empty),
                                                                style = DecoType.Meta,
                                                                color = DecoInkOnGround.copy(alpha = 0.74f)
                                                            )
                                                        }
                                                    },
                                                    leadingIcon = { DecoIcon(DecoIconKind.VAULT, DecoInkOnGround) },
                                                    modifier = Modifier.testTag("gallery_tools_vault"),
                                                    onClick = {
                                                        showTools = false
                                                        onOpenVault()
                                                    }
                                                )
                                                GalleryDrawerAction(
                                                    text = {
                                                        Text(stringResource(R.string.gallery_tools_private),
                                                            style = DecoType.Action, color = DecoInkOnGround)
                                                    },
                                                    leadingIcon = { DecoIcon(DecoIconKind.LOCK, DecoInkOnGround) },
                                                    modifier = Modifier.testTag("gallery_tools_private"),
                                                    onClick = {
                                                        showTools = false
                                                        onOpenPrivateAlbum()
                                                    }
                                                )
                                                if (!similarityMode && burstEntries.isNotEmpty()) {
                                                    GalleryDrawerAction(
                                                        text = { Text(stringResource(if (allBurstsExpanded)
                                                            R.string.burst_collapse_all else R.string.burst_expand_all),
                                                            style = DecoType.Action, color = DecoInkOnGround) },
                                                        leadingIcon = { DecoIcon(if (allBurstsExpanded)
                                                            DecoIconKind.UNFOLD_LESS else DecoIconKind.UNFOLD_MORE, DecoGold) },
                                                        modifier = Modifier.testTag("gallery_toggle_all_bursts"),
                                                        onClick = {
                                                            showTools = false
                                                            expandedBurstIds = if (allBurstsExpanded) emptySet()
                                                                else burstEntries.mapTo(hashSetOf()) { it.groupId }
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    DoubleRule(Modifier.padding(horizontal = 20.dp).padding(top = 4.dp))

                                    // 方案 A · 顶层 3 格核心入口：全部印样 / ✦ 珍藏 N / 专项筛查 ▾ + 布局切换
                                    GalleryCoreFilterBar(
                                        selection = smartFilter,
                                        treasuredCount = treasuredMediaCount,
                                        onSelectAll = {
                                            hapticEngine.pageFlipLift()
                                            smartFilter = GallerySmartFilter.ALL
                                        },
                                        onSelectTreasured = {
                                            hapticEngine.pageFlipLift()
                                            smartFilter = GallerySmartFilter.TREASURED
                                        },
                                        onOpenSpecialFilters = {
                                            hapticEngine.pageFlipLift()
                                            showSpecialFilterDrawer = true
                                        },
                                        onClearSpecialFilter = {
                                            hapticEngine.pageFlipLift()
                                            smartFilter = GallerySmartFilter.ALL
                                        },
                                        trailingAction = layoutControl
                                    )

                                    if (memoryScope != null) {
                                        Surface(
                                            shape = GalleryTileOutline,
                                            color = DecoGold.copy(alpha = 0.075f),
                                            border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.34f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 20.dp)
                                                .padding(top = 8.dp, bottom = 8.dp)
                                                .testTag("gallery_memory_context_banner")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 42.dp)
                                                    .padding(start = 10.dp, end = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                                            ) {
                                                DecoIcon(DecoIconKind.ALBUM, DecoGold, iconSize = 16.dp)
                                                Text(
                                                    text = stringResource(R.string.memory_context_banner, memoryScope.title),
                                                    style = DecoType.Action,
                                                    color = DecoInkOnGround,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                                )
                                                if (memoryScope.origin == MemoryContextOrigin.TODAY) {
                                                    TextButton(
                                                        onClick = onReturnToToday,
                                                        modifier = Modifier
                                                            .heightIn(min = 48.dp)
                                                            .testTag("gallery_return_to_today")
                                                    ) {
                                                        Text(
                                                            text = stringResource(R.string.memory_context_return_today),
                                                            style = DecoType.Action,
                                                            color = DecoGold
                                                        )
                                                    }
                                                }
                                                TextButton(
                                                    onClick = { memoryContinuityController.clear() },
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("gallery_clear_memory_context")
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.memory_context_clear),
                                                        style = DecoType.Action,
                                                        color = DecoVermInk
                                                    )
                                                }
                                            }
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
                                                .padding(top = 8.dp, bottom = 8.dp)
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
                                                        style = DecoType.Action,
                                                        color = DecoInkOnGround
                                                    )
                                                }
                                                TextButton(
                                                    onClick = onResetGlobalMediaFilter,
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("gallery_reset_global_filter_button")
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.gallery_show_all),
                                                        style = DecoType.Action,
                                                        color = DecoVermInk
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (hiddenPreviewCount > 0) {
                                        Text(
                                            stringResource(R.string.gallery_hidden_decode_previews, hiddenPreviewCount),
                                            style = DecoType.Meta,
                                            color = DecoInkOnGround.copy(alpha = 0.76f),
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
                                                .testTag("gallery_hidden_decode_previews")
                                        )
                                    }

                                    // 搜索栏折叠但存在生效条件时，展示单行紧凑摘要条，不影响画廊滚动折叠
                                    if (!isSearchExpanded && hasActiveSearchConditions && (allEntries.isNotEmpty() || similarityMode)) {
                                        GalleryActiveSearchSummaryStrip(
                                            summaryText = activeSearchSummaryText.ifEmpty {
                                                stringResource(R.string.gallery_search_open_cd)
                                            },
                                            resultCount = if (similarityMode) visibleSimilarityGroups.size else cleanupPhotoIds.size,
                                            onExpandSearch = {
                                                hapticEngine.pageFlipLift()
                                                isSearchExpanded = true
                                            },
                                            onClearAll = {
                                                hapticEngine.pageFlipLift()
                                                clearConditions()
                                            }
                                        )
                                    }

                                    // 按需展开的搜索栏与条件筛选芯片
                                    AnimatedVisibility(
                                        visible = isSearchExpanded && (allEntries.isNotEmpty() || similarityMode),
                                        enter = if (motion.reduced) fadeIn() else fadeIn() + expandVertically(expandFrom = Alignment.Top),
                                        exit = if (motion.reduced) fadeOut() else fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 10.dp)
                                        ) {
                                            TimelineGlobalSearchBar(
                                                rawKeyword = rawSearchKeyword,
                                                searchQuery = searchQuery,
                                                resultCount = cleanupPhotoIds.size,
                                                resultCountIsCurrent = rawSearchKeyword.trim() == searchQuery.keyword.trim() &&
                                                    semanticSearchResult.status != SemanticSearchStatus.SEARCHING,
                                                showResultCount = !similarityMode,
                                                belowSearch = {},
                                                trailingSearchAction = null,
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
                                                onResetAll = {
                                                    clearConditions()
                                                    isSearchExpanded = false
                                                },
                                                selectedAlbum = selectedAlbumFilter,
                                                onClearAlbum = { selectedAlbumFilter = null },
                                                isIndexingSmartTags = visualQuery.isNotBlank() && uiState.isIndexingSmartTags,
                                                smartTagAttemptedCount = if (visualQuery.isNotBlank()) uiState.smartTagAttemptedCount else 0,
                                                smartTagRunTotalCount = if (visualQuery.isNotBlank()) uiState.smartTagRunTotalCount else 0,
                                                showBackgroundProgress = visualQuery.isNotBlank()
                                            )

                                            if (visualQuery.isNotBlank()) {
                                                SemanticSearchFeedback(
                                                    result = semanticSearchResult,
                                                    isIndexing = uiState.isIndexingSmartTags,
                                                    failedPictureCount = uiState.smartTagFailedCount,
                                                    onRetryQuery = { semanticRetryNonce++ },
                                                    onContinuePictureIndex = onContinuePictureIndex
                                                )
                                            }

                                            if (!similarityMode && searchHitExplanation != null) {
                                                Text(
                                                    text = stringResource(R.string.gallery_search_hit_prefix, searchHitExplanation),
                                                    style = DecoType.Meta,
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

                                            if (!similarityMode && searchResultSplit.weakSemantic.isNotEmpty()) {
                                                Surface(
                                                    onClick = { showWeakSemanticResults = !showWeakSemanticResults },
                                                    shape = GalleryTileOutline,
                                                    color = DecoGold.copy(alpha = 0.09f),
                                                    border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.34f)),
                                                    modifier = Modifier
                                                        .padding(horizontal = 20.dp)
                                                        .padding(bottom = 8.dp)
                                                        .heightIn(min = 48.dp)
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
                                                            style = DecoType.Action,
                                                            color = DecoInkOnGround
                                                        )
                                                    }
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                                com.example.ui.components.DecoEditorialTabDivider()
                                            }
                                        }
                                    }
                                }
                            }
                        )
                    }
                }

                val showPartialAccessHint = uiState.mediaAccessLevel == MediaAccessLevel.PARTIAL
                if (showPartialAccessHint && !dismissedPartialAccessHint) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                            .testTag("gallery_partial_access_hint"),
                        shape = GalleryTileOutline,
                        color = DecoGold.copy(alpha = 0.055f),
                        contentColor = DecoInkOnGround,
                        border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.24f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DecoIcon(DecoIconKind.INFO, DecoGold, iconSize = 17.dp)
                            Text(
                                if (uiState.inaccessibleMediaCount > 0) {
                                    stringResource(R.string.gallery_partial_access_compact, uiState.inaccessibleMediaCount)
                                } else {
                                    stringResource(R.string.gallery_status_access_partial)
                                },
                                style = DecoType.Meta,
                                color = DecoInkOnGround.copy(alpha = 0.86f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                onClick = onRequestMediaPermission,
                                shape = GalleryTileOutline,
                                color = Color.Transparent,
                                modifier = Modifier.heightIn(min = 48.dp)
                                    .testTag("gallery_expand_partial_access")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        stringResource(R.string.gallery_partial_access_expand),
                                        style = DecoType.Action,
                                        color = DecoGold,
                                        maxLines = 1
                                    )
                                }
                            }
                            DecoIconControl(
                                DecoIconKind.CLOSE,
                                stringResource(R.string.gallery_partial_access_dismiss),
                                DecoGold,
                                { dismissedPartialAccessHint = true },
                                Modifier.testTag("gallery_dismiss_partial_access_hint"),
                                iconSize = 18.dp
                            )
                        }
                    }
                }

                if (smartFilter == GallerySmartFilter.SIMILAR_PHOTOS) {
                    sequentialDoneSummary?.let { (reviewedGroups, cleanedPhotos, cleanedBytes) ->
                        Surface(
                            shape = GalleryTileOutline,
                            color = DecoGold.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 6.dp)
                                .testTag("similarity_sequential_done_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DecoIcon(DecoIconKind.CHECK_CIRCLE, DecoGold, iconSize = 18.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.gallery_similarity_seq_done_title),
                                        style = DecoType.Action,
                                        color = DecoInkOnGround
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.gallery_similarity_seq_done_summary,
                                            reviewedGroups,
                                            cleanedPhotos,
                                            formatStorageSize(cleanedBytes)
                                        ),
                                        style = DecoType.Meta,
                                        color = DecoInkOnGround.copy(alpha = 0.76f)
                                    )
                                }
                                DecoIconControl(
                                    DecoIconKind.CLOSE,
                                    stringResource(R.string.cd_close_sheet),
                                    DecoGold,
                                    { sequentialDoneSummary = null },
                                    iconSize = 16.dp
                                )
                            }
                        }
                    }
                    SimilarityGalleryIndex(
                        uiState = uiState,
                        groups = visibleSimilarityGroups,
                        photosById = similarScopePhotos,
                        bottomInset = effectiveBottomInset + navBarBottom,
                        hasConditions = searchQuery.isActive || selectedAlbumFilter != null,
                        videosOnly = uiState.mediaFilter == MediaFilter.VIDEOS,
                        onShowPhotos = onResetGlobalMediaFilter,
                        onClearConditions = clearConditions,
                        onOpenGroup = { group ->
                            sequentialGroupQueue = emptyList()
                            similarityDraft = SimilarityDraft()
                            selectedSimilarityGroup = group
                        },
                        onStartSequentialReview = { orderedGroups ->
                            startSequentialSimilarityReview(orderedGroups)
                        },
                        onRebuildIndex = onStartSimilarityIndex,
                        onCancelIndex = onCancelSimilarityIndex,
                        onClearIndex = onClearSimilarityIndex,
                        onSelectSensitivity = onSelectSimilaritySensitivity,
                        ignoredGroupCount = ignoredSimilarityGroupCount,
                        onRestoreIgnoredGroups = {
                            ignoredSimilaritySignatures = emptySet()
                            saveIgnoredSimilaritySignatures(context, emptySet())
                        },
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    )
                } else if (displayedEntries.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .testTag(if (allEntries.isEmpty() && uiState.mediaAccessLevel == MediaAccessLevel.NONE)
                                "gallery_no_access_empty_state" else "gallery_filtered_empty_state")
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
                                        smartFilter == GallerySmartFilter.BLURRY_LOW_QUALITY -> DecoIconKind.CENTER_FOCUS
                                        smartFilter == GallerySmartFilter.LARGE_PHOTOS -> DecoIconKind.COMPRESS
                                        smartFilter == GallerySmartFilter.LARGE_VIDEOS -> DecoIconKind.VIDEOCAM
                                        smartFilter == GallerySmartFilter.MISSING_LOCATION -> DecoIconKind.LOCATION_OFF
                                        smartFilter == GallerySmartFilter.LIVE_PHOTOS -> DecoIconKind.LIVE
                                        smartFilter == GallerySmartFilter.ANIMATED_IMAGES -> DecoIconKind.BOLT
                                        smartFilter == GallerySmartFilter.SCREENSHOTS -> DecoIconKind.PHONE
                                        smartFilter == GallerySmartFilter.CHAT_SAVES -> DecoIconKind.SEND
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
                                allEntries.isEmpty() && uiState.mediaAccessLevel == MediaAccessLevel.NONE ->
                                    stringResource(R.string.gallery_no_access_empty_title)
                                allEntries.isEmpty() && uiState.mediaAccessLevel == MediaAccessLevel.FULL &&
                                    !uiState.hasDeviceMedia && !uiState.isScanningDevice -> stringResource(R.string.gallery_empty_device_library_title)
                                searchQuery.isActive && searchResultSplit.weakSemantic.isNotEmpty() && !showWeakSemanticResults ->
                                    stringResource(R.string.gallery_weak_results_collapsed, searchResultSplit.weakSemantic.size)
                                searchQuery.isActive -> stringResource(R.string.gallery_search_filtered_empty)
                                selectedAlbumFilter != null -> stringResource(R.string.gallery_empty_album, selectedAlbumFilter.orEmpty())
                                smartFilter == GallerySmartFilter.TREASURED -> stringResource(R.string.gallery_empty_treasured)
                                smartFilter == GallerySmartFilter.BURSTS -> stringResource(R.string.gallery_empty_bursts)
                                smartFilter == GallerySmartFilter.BLURRY_LOW_QUALITY -> stringResource(R.string.gallery_empty_blurry_low_quality)
                                smartFilter == GallerySmartFilter.LARGE_PHOTOS -> stringResource(R.string.gallery_empty_large_photos)
                                smartFilter == GallerySmartFilter.LARGE_VIDEOS -> stringResource(R.string.gallery_empty_large_videos)
                                smartFilter == GallerySmartFilter.MISSING_LOCATION -> stringResource(R.string.gallery_empty_missing_location)
                                smartFilter == GallerySmartFilter.LIVE_PHOTOS -> stringResource(R.string.gallery_empty_live_photos)
                                smartFilter == GallerySmartFilter.ANIMATED_IMAGES -> stringResource(R.string.gallery_empty_animated_images)
                                smartFilter == GallerySmartFilter.SCREENSHOTS -> stringResource(R.string.gallery_empty_screenshots)
                                smartFilter == GallerySmartFilter.CHAT_SAVES -> stringResource(R.string.gallery_empty_chat_saves)
                                smartFilter == GallerySmartFilter.SPECIAL_FORMATS -> stringResource(R.string.gallery_empty_special_formats)
                                else -> stringResource(R.string.gallery_empty_all)
                            },
                            style = DecoType.Heading,
                            color = DecoInkOnGround,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = when {
                                allEntries.isEmpty() && uiState.mediaAccessLevel == MediaAccessLevel.NONE ->
                                    stringResource(R.string.gallery_no_access_empty_hint)
                                allEntries.isEmpty() && uiState.mediaAccessLevel == MediaAccessLevel.FULL &&
                                    !uiState.hasDeviceMedia && !uiState.isScanningDevice -> stringResource(R.string.gallery_empty_device_library_hint)
                                searchQuery.isActive && searchResultSplit.weakSemantic.isNotEmpty() && !showWeakSemanticResults ->
                                    stringResource(R.string.gallery_search_weak_hint)
                                searchQuery.isActive -> stringResource(R.string.gallery_empty_search_hint)
                                selectedAlbumFilter != null -> stringResource(R.string.gallery_empty_album_hint)
                                smartFilter == GallerySmartFilter.TREASURED -> stringResource(R.string.gallery_empty_treasured_hint)
                                smartFilter == GallerySmartFilter.BURSTS -> stringResource(R.string.gallery_empty_bursts_hint)
                                smartFilter == GallerySmartFilter.BLURRY_LOW_QUALITY -> stringResource(R.string.gallery_empty_blurry_low_quality_hint)
                                smartFilter == GallerySmartFilter.LARGE_PHOTOS -> stringResource(R.string.gallery_empty_large_photos_hint)
                                smartFilter == GallerySmartFilter.LARGE_VIDEOS -> stringResource(R.string.gallery_empty_large_videos_hint)
                                smartFilter == GallerySmartFilter.CHAT_SAVES -> stringResource(R.string.gallery_empty_chat_saves_hint)
                                smartFilter == GallerySmartFilter.MISSING_LOCATION -> stringResource(R.string.gallery_empty_missing_location_hint)
                                else -> stringResource(R.string.gallery_empty_all_hint)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 14.sp,
                            color = DecoInkOnGround.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center
                        )
                        val hasEditableFilters = searchQuery.dateRange?.isActive == true ||
                            searchQuery.selectedLocations.isNotEmpty() || searchQuery.selectedTags.isNotEmpty() ||
                            searchQuery.selectedKeywordTags.isNotEmpty()
                        if (allEntries.isNotEmpty() && hasEditableFilters) {
                            TextButton(
                                onClick = { showSearchFilterSheet = true },
                                modifier = Modifier
                                    .padding(top = 8.dp)
                                    .heightIn(min = 48.dp)
                                    .testTag("gallery_empty_edit_conditions")
                            ) {
                                Text(
                                    stringResource(R.string.gallery_empty_edit_conditions),
                                    style = DecoType.Action,
                                    color = DecoGold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(18.dp))
                        if (allEntries.isEmpty() && uiState.mediaAccessLevel == MediaAccessLevel.NONE) {
                            GalleryActionButton(
                                text = stringResource(R.string.action_grant_media),
                                tone = GalleryButtonTone.IMMERSIVE,
                                onClick = onRequestMediaPermission,
                                modifier = Modifier.testTag("gallery_request_media_permission")
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        if (allEntries.isEmpty() && uiState.mediaAccessLevel != MediaAccessLevel.NONE && !uiState.isScanningDevice) {
                            GalleryActionButton(
                                text = stringResource(R.string.action_retry_scan),
                                tone = GalleryButtonTone.IMMERSIVE,
                                onClick = onRetryScanDeviceMedia,
                                modifier = Modifier.testTag("gallery_retry_empty_library_scan")
                            )
                            Spacer(Modifier.height(8.dp))
                        }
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
                                    clearConditions()
                                    smartFilter = GallerySmartFilter.ALL
                                    if (uiState.mediaFilter != MediaFilter.ALL) onResetGlobalMediaFilter()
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
                    val bannerHorizontalInset = if (!isTreasureMode && !effectiveZoomTier.isWaterfall) 20.dp else 0.dp
                    val gridLeadingContent: (@Composable () -> Unit)? = when {
                        smartFilter == GallerySmartFilter.ALL &&
                            !isSelectionMode &&
                            !searchQuery.isActive &&
                            selectedAlbumFilter == null &&
                            treasuredMediaCount > 0 -> {
                            {
                                GalleryTreasureTeaserBanner(
                                    previewPhotos = treasuredPreviewPhotos,
                                    treasuredCount = treasuredMediaCount,
                                    horizontalInset = bannerHorizontalInset,
                                    onOpenTreasures = {
                                        hapticEngine.pageFlipLift()
                                        smartFilter = GallerySmartFilter.TREASURED
                                    }
                                )
                            }
                        }
                        isTreasureMode && !isSelectionMode && treasuredMediaCount > 0 -> {
                            {
                                GalleryTreasureCuratedHeader(
                                    treasuredCount = treasuredMediaCount,
                                    rollCount = treasuredRollCount,
                                    horizontalInset = 0.dp,
                                    onReviewTreasures = {
                                        hapticEngine.pageFlipLift()
                                        treasuredPreviewPhotos.firstOrNull()?.let { onPhotoClickStable(it) }
                                    }
                                )
                            }
                        }
                        else -> null
                    }
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .nestedScroll(headerCollapseConnection)
                            .testTag("main_gallery_grid")
                    ) {
                        val onActiveClusterChangedStable = remember {
                            { cluster: MonthlyClusterSummary? ->
                                activeMonthClusterState.value = cluster
                            }
                        }
                        val onAtTopChangedStable = remember {
                            { atTop: Boolean ->
                                if (atTop && isHeaderCollapsedState.value) {
                                    isHeaderCollapsedState.value = false
                                }
                            }
                        }
                        BurstGalleryGrid(
                            entries = displayedEntries,
                            readingAnchor = readingAnchor,
                            expandedBurstIds = expandedBurstIds,
                            onToggleBurst = onToggleBurstStable,
                            onSelectBestInBurst = onSelectBestInBurst,
                            onKeepBestInBurst = onKeepBestInBurstStable,
                            onTrashSinglePhoto = onTrashPhoto,
                            onPhotoClick = onPhotoClickStable,
                            columns = galleryGridColumnsForLayout(galleryColumns, maxWidth.value, LocalDensity.current.fontScale),
                            contentPadding = PaddingValues(
                                start = 20.dp,
                                end = 20.dp,
                                top = 8.dp,
                                bottom = 20.dp + effectiveBottomInset + navBarBottom
                            ),
                            isSelectionMode = isSelectionMode,
                            selectedPhotoIds = selectedPhotoIds,
                            onToggleSelectPhotos = toggleSelectPhotos,
                            onLongPressSelectPhotos = longPressSelectPhotos,
                            monthStamps = uiState.monthStamps,
                            showMonthStampOverlay = !isRelevanceRanked,
                            precomputedClusterLayout = if (!isRelevanceRanked && precomputed != null && displayedEntries === allEntries) {
                                precomputed.defaultClusterLayout
                            } else {
                                null
                            },
                            zoomTier = effectiveZoomTier,
                            onZoomTierChanged = updateEffectiveZoomTier,
                            leadingContent = gridLeadingContent,
                            contactSheet = !isTreasureMode,
                            trailingContent = null,
                            showTopFloatingMonthStamp = false,
                            onActiveClusterChanged = onActiveClusterChangedStable,
                            galleryRouteIsActive = isGalleryActive,
                            onAtTopChanged = onAtTopChangedStable,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Floating 4-Action Obsidian Glass Bulk Action Capsule
            val bulkBarMotion = LocalMotion.current
            AnimatedVisibility(
                visible = isSelectionMode,
                enter = if (bulkBarMotion.reduced) {
                    fadeIn(bulkBarMotion.fadeInSpec())
                } else {
                    fadeIn(bulkBarMotion.fadeInSpec()) + slideInVertically(
                        initialOffsetY = { it / 2 },
                        animationSpec = bulkBarMotion.settleSpec()
                    )
                },
                exit = if (bulkBarMotion.reduced) {
                    fadeOut(bulkBarMotion.fadeOutSpec())
                } else {
                    fadeOut(bulkBarMotion.fadeOutSpec()) + slideOutVertically(
                        targetOffsetY = { it / 2 },
                        animationSpec = bulkBarMotion.fadeOutSpec()
                    )
                },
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
    if (showSpecialFilterDrawer) {
        GallerySpecialFilterDrawer(
            currentSelection = smartFilter,
            filterCounts = specialFilterCounts,
            vaultPendingCount = uiState.trashedPhotos.count { !it.isSample },
            onSelectFilter = { next ->
                hapticEngine.pageFlipLift()
                smartFilter = next
            },
            onOpenVault = onOpenVault,
            onDismiss = { showSpecialFilterDrawer = false }
        )
    }

    if (showGalleryStatusPanel) {
        GalleryAccessStatusDrawer(
            uiState = uiState,
            unlocatedCountInFilter = unlocatedCountInFilter,
            retryInProgress = pendingStatusRetry,
            retryResult = statusRetryResult,
            onRequestMediaPermission = onRequestMediaPermission,
            onRetryScanDeviceMedia = onRetryScanDeviceMedia,
            onRetryFailedBackgroundWork = onRetryFailedBackgroundWork,
            onTriggerGpsBackfill = onTriggerGpsBackfill,
            onRetryRequested = { retry ->
                statusRetryResult = null
                pendingStatusRetry = retry
            },
            onDismiss = { showGalleryStatusPanel = false }
        )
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
            onDismiss = { showLocationSheet = false },
            smartInferenceLoader = onInferSmartLocations?.let { loader -> { loader(selectedPhotos) } },
            onReverseGeocode = onReverseGeocodeLocation
        )
    }

    selectedSimilarityGroup?.let { group ->
        val currentGroup = visibleSimilarityGroups.firstOrNull { it.groupId == group.groupId }
        val groupPhotos = remember(currentGroup, similarityPhotosById) {
            currentGroup?.photoIdsCsv.orEmpty().split(',').mapNotNull { it.toLongOrNull() }
                .mapNotNull { similarityPhotosById[it] }
                .filter { it.photoStatus != PhotoStatus.TRASHED && it.photoStatus != PhotoStatus.PURGED }
        }
        val inSequentialMode = sequentialGroupQueue.isNotEmpty()
        val closeComparison = {
            selectedSimilarityGroup = null
            similarityDraft = SimilarityDraft()
            sequentialGroupQueue = emptyList()
        }
        fun advanceSequentialOrClose(
            cleanedDelta: Int = 0,
            cleanedBytesDelta: Long = 0L,
            newlyIgnoredSig: String? = null
        ) {
            if (!inSequentialMode) {
                closeComparison()
                return
            }
            val nextReviewed = sequentialReviewedCount + 1
            val nextCleaned = sequentialCleanedCount + cleanedDelta
            val nextBytes = sequentialCleanedBytes + cleanedBytesDelta
            sequentialReviewedCount = nextReviewed
            sequentialCleanedCount = nextCleaned
            sequentialCleanedBytes = nextBytes

            val groupsById = visibleSimilarityGroups.associateBy { it.groupId }
            var foundIdx = -1
            var foundGroup: SimilarityGroupEntity? = null
            for (idx in (sequentialCursor + 1) until sequentialGroupQueue.size) {
                val candidateId = sequentialGroupQueue[idx]
                val candidateGroup = groupsById[candidateId] ?: continue
                if (newlyIgnoredSig != null) {
                    val sig = sourceSimilaritySignatures[candidateId] ?: similarityGroupSignature(candidateGroup)
                    if (sig == newlyIgnoredSig) continue
                }
                val activeCount = candidateGroup.photoIdsCsv.split(',')
                    .mapNotNull { it.toLongOrNull() }
                    .count { id ->
                        val p = similarityPhotosById[id]
                        p != null && p.photoStatus != PhotoStatus.TRASHED && p.photoStatus != PhotoStatus.PURGED
                    }
                if (activeCount >= 2) {
                    foundIdx = idx
                    foundGroup = candidateGroup
                    break
                }
            }
            if (foundGroup != null) {
                sequentialCursor = foundIdx
                similarityDraft = SimilarityDraft()
                selectedSimilarityGroup = foundGroup
            } else {
                selectedSimilarityGroup = null
                similarityDraft = SimilarityDraft()
                sequentialGroupQueue = emptyList()
                sequentialDoneSummary = Triple(nextReviewed, nextCleaned, nextBytes)
            }
        }
        if (groupPhotos.size < 2) {
            LaunchedEffect(group.groupId, groupPhotos.size) {
                if (inSequentialMode) advanceSequentialOrClose() else closeComparison()
            }
        } else {
            val groupEdges = remember(uiState.similarityEdges, group.groupId) {
                uiState.similarityEdges.filter { it.groupId == group.groupId }
            }
            val similarityCleanupTitle = stringResource(R.string.similarity_cleanup_title, groupPhotos.size)
            GallerySimilarityCompare(
                photos = groupPhotos,
                representativeId = currentGroup?.representativePhotoId ?: group.representativePhotoId,
                edges = groupEdges,
                draft = similarityDraft,
                onDraftChange = { similarityDraft = it },
                onDismiss = closeComparison,
                onInspect = {
                    similarityGroupToReopen = group
                    similarityLightboxPhotos = groupPhotos
                    selectedSimilarityGroup = null
                    lightboxPhoto = it
                },
                onKeepGroup = {
                    onBulkKeepPhotos(groupPhotos, false)
                    advanceSequentialOrClose()
                },
                onIgnoreGroup = {
                    val originalGroup = uiState.similarityGroups.firstOrNull { it.groupId == group.groupId }
                    val sig = similarityGroupSignature(originalGroup ?: currentGroup ?: group)
                    val updated = ignoredSimilaritySignatures + sig
                    ignoredSimilaritySignatures = updated
                    saveIgnoredSimilaritySignatures(context, updated)
                    advanceSequentialOrClose(newlyIgnoredSig = sig)
                },
                onReviewIndividually = {
                    val ids = groupPhotos.mapTo(linkedSetOf()) { it.id }
                    if (editorial == null) onStartCustomCleanup(similarityCleanupTitle, ids, true)
                    else editorial.review(similarityCleanupTitle, ids)
                    closeComparison()
                },
                onMove = { chosen, targetIds ->
                    val targets = groupPhotos.filter { it.id == chosen.id || it.id in targetIds }
                    val removedPhotos = groupPhotos.filter { it.id in targetIds && it.id != chosen.id }
                    val removedBytes = removedPhotos.sumOf { it.fileSizeBytes }
                    if (targets.size > 1) onKeepOnlySimilarPhoto(targets, chosen)
                    advanceSequentialOrClose(
                        cleanedDelta = removedPhotos.size,
                        cleanedBytesDelta = removedBytes
                    )
                },
                groupCategory = currentGroup?.categoryKind ?: group.categoryKind,
                sequentialIndex = if (inSequentialMode) (sequentialCursor + 1).coerceAtMost(sequentialGroupQueue.size) else null,
                sequentialTotal = if (inSequentialMode) sequentialGroupQueue.size else null,
                sequentialCleanedCount = sequentialCleanedCount,
                sequentialCleanedBytes = sequentialCleanedBytes
            )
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
                        photosById = similarScopePhotos,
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
            onSelectAlbum = { selectedAlbumFilter = it },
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
            similarityGroupToReopen?.let { selectedSimilarityGroup = it }
            similarityGroupToReopen = null
        }
    }
    visibleLightboxPhoto?.let { photo ->
        val flatPhotos = remember(displayedEntries, similarityLightboxPhotos, similarityPhotosById) {
            similarityLightboxPhotos?.mapNotNull { similarityPhotosById[it.id] } ?: displayedEntries.flatMap { entry ->
                when (entry) {
                    is GalleryEntry.Single -> listOf(entry.photo)
                    is GalleryEntry.Burst -> entry.photos.filter { entry.searchMatchedPhotoIds?.contains(it.id) != false }
                }
            }
        }
        // Burst trays can show a context frame outside the active search. Let the
        // user inspect that frame without extending the set eligible for review.
        val outsideResult = remember(photo.id, flatPhotos, displayedEntries) {
            flatPhotos.none { it.id == photo.id } && displayedEntries.any { entry ->
                entry is GalleryEntry.Burst && entry.photos.any { it.id == photo.id }
            }
        }
        EditorialPhotoReader(
            photo = photo,
            photos = if (outsideResult) listOf(photo) else flatPhotos,
            state = uiState,
            groups = visibleSimilarityGroups,
            navigation = if (similarityLightboxPhotos == null) editorial else null,
            onSettled = { if (similarityLightboxPhotos == null) readingAnchor = it },
            onDismiss = {
                lightboxPhoto = null
                similarityLightboxPhotos = null
                similarityGroupToReopen?.let { selectedSimilarityGroup = it }
                similarityGroupToReopen = null
            },
            onKeep = onKeepPhoto,
            onTrash = onTrashPhoto,
            onToggleFavorite = onToggleFavorite,
            onSecurePrivate = onSecurePrivatePhoto
        )
    }
}

private val galleryExpandedBurstsSaver = listSaver<Set<String>, String>(
    save = { it.toList() },
    restore = { it.toSet() }
)

/**
 * Isolated recomposition boundary for header collapse/expand and sticky month title updates.
 * Keeping both states inside this small composable ensures scrolling across months or toggling
 * the compact sticky bar never recomposes the full GalleryScreen or BurstGalleryGrid.
 */
@Composable
private fun GalleryCollapsibleHeaderHost(
    isHeaderCollapsedState: androidx.compose.runtime.State<Boolean>,
    activeMonthClusterState: androidx.compose.runtime.State<MonthlyClusterSummary?>,
    isTreasureMode: Boolean,
    hasSpecialFilterActive: Boolean,
    smartFilter: GallerySmartFilter,
    reducedMotion: Boolean,
    collapsedContent: @Composable (stickyTitleLabel: String) -> Unit,
    expandedContent: @Composable () -> Unit
) {
    val isHeaderCollapsed = isHeaderCollapsedState.value
    val motion = LocalMotion.current
    AnimatedContent(
        targetState = isHeaderCollapsed,
        transitionSpec = {
            if (reducedMotion) {
                motion.fadeThroughEnter() togetherWith motion.fadeThroughExit()
            } else {
                val sizeSpec = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntSize>(
                    durationMillis = 160,
                    easing = androidx.compose.animation.core.FastOutSlowInEasing
                )
                val fadeSpec = androidx.compose.animation.core.tween<Float>(
                    durationMillis = 130,
                    easing = androidx.compose.animation.core.FastOutSlowInEasing
                )
                ((fadeIn(fadeSpec) + expandVertically(animationSpec = sizeSpec, expandFrom = Alignment.Top)) togetherWith
                    (fadeOut(fadeSpec) + shrinkVertically(animationSpec = sizeSpec, shrinkTowards = Alignment.Top)))
                    .using(androidx.compose.animation.SizeTransform(clip = true) { _, _ -> sizeSpec })
            }
        },
        label = "gallery_header_collapse"
    ) { collapsed ->
        if (collapsed) {
            val activeMonthCluster = activeMonthClusterState.value
            val stickyTitleLabel = when {
                isTreasureMode -> activeMonthCluster?.let {
                    "${stringResource(R.string.gallery_tab_treasure_label)} · ${it.year} · ${monthChineseName(it.month)}"
                } ?: stringResource(R.string.gallery_tab_treasure_label)
                hasSpecialFilterActive -> activeMonthCluster?.let {
                    "${smartFilter.displayLabel()} · ${it.year} · ${monthChineseName(it.month)}"
                } ?: smartFilter.displayLabel()
                else -> activeMonthCluster?.let {
                    "${it.year} · ${monthChineseName(it.month)}"
                } ?: stringResource(R.string.nav_gallery)
            }
            collapsedContent(stickyTitleLabel)
        } else {
            expandedContent()
        }
    }
}
