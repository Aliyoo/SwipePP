package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.modeldist.ModelDistributionManager
import com.example.data.modeldist.ModelDownloadPhase
import com.example.ui.DateRangeFilter
import com.example.ui.DescriptiveTag
import com.example.ui.LocationCluster
import com.example.ui.SEARCH_UNLOCATED_TOKEN
import com.example.ui.TimelineSearchQuery
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.DecoVermInk
import com.example.ui.theme.DecoDataFontFamily

enum class GallerySmartFilter {
    ALL,
    TREASURED,
    BURSTS,
    BLURRY_LOW_QUALITY,
    LARGE_PHOTOS,
    LARGE_VIDEOS,
    MISSING_LOCATION,
    LIVE_PHOTOS,
    ANIMATED_IMAGES,
    SCREENSHOTS,
    CHAT_SAVES,
    SPECIAL_FORMATS,
    SIMILAR_PHOTOS
}

@Composable
fun GallerySmartFilter.displayLabel(): String = stringResource(
    when (this) {
        GallerySmartFilter.ALL -> R.string.gallery_filter_all
        GallerySmartFilter.TREASURED -> R.string.gallery_filter_treasured
        GallerySmartFilter.BURSTS -> R.string.gallery_filter_bursts
        GallerySmartFilter.BLURRY_LOW_QUALITY -> R.string.gallery_filter_blurry_low_quality
        GallerySmartFilter.LARGE_PHOTOS -> R.string.gallery_filter_large_photos
        GallerySmartFilter.LARGE_VIDEOS -> R.string.gallery_filter_large_videos
        GallerySmartFilter.MISSING_LOCATION -> R.string.gallery_filter_missing_location
        GallerySmartFilter.LIVE_PHOTOS -> R.string.gallery_filter_live_photos
        GallerySmartFilter.ANIMATED_IMAGES -> R.string.gallery_filter_animated_images
        GallerySmartFilter.SCREENSHOTS -> R.string.gallery_filter_screenshots
        GallerySmartFilter.CHAT_SAVES -> R.string.gallery_filter_chat_saves
        GallerySmartFilter.SPECIAL_FORMATS -> R.string.gallery_filter_special_formats
        GallerySmartFilter.SIMILAR_PHOTOS -> R.string.gallery_filter_similar_photos
    }
)

/* ---- 摩登画报 · 搜索与筛选装饰（design-demos/deco-app.html 金边跳签 / 金双线画框） ---- */
private val SearchRowShape = RoundedCornerShape(3.dp)
private val SearchTagShape = RoundedCornerShape(3.dp)

/** 金边跳签：选中金底 + 内衬字，未选中金描边透明底；外框保留 48dp 最小触控热区 */
@Composable
private fun DecoSearchJumpTag(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    unselectedAccent: Color = DecoGold,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(SearchTagShape)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Surface(
            shape = SearchTagShape,
            color = if (selected) unselectedAccent else Color.Transparent,
            border = BorderStroke(
                width = 1.dp,
                color = if (selected) unselectedAccent else unselectedAccent.copy(alpha = 0.5f)
            )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                content = content
            )
        }
    }
}

@Composable
private fun decoTagContentColor(selected: Boolean, accent: Color = DecoGold): Color =
    if (selected) {
        if (accent == DecoVerm) DecoPaperCream else DecoMat
    } else {
        DecoInkOnGround.copy(alpha = 0.78f)
    }



/**
 * Tactile Frosted-Glass Global Search Bar for the photo timeline.
 * Converges search + a single unified Filter button (housing smart views, albums, date range,
 * locations, and descriptive tags) plus accessible 48dp removable active-filter pills.
 */
@Composable
fun TimelineGlobalSearchBar(
    rawKeyword: String,
    searchQuery: TimelineSearchQuery,
    resultCount: Int,
    resultCountIsCurrent: Boolean = true,
    onKeywordChange: (String) -> Unit,
    onOpenDateRangePicker: () -> Unit,
    onOpenFilterSheet: () -> Unit,
    onClearDateRange: () -> Unit,
    onRemoveLocation: (String) -> Unit,
    onRemoveTag: (DescriptiveTag) -> Unit,
    onRemoveKeywordTag: (String) -> Unit,
    onResetAll: () -> Unit,
    selectedAlbum: String? = null,
    onClearAlbum: () -> Unit = {},
    isIndexingSmartTags: Boolean = false,
    smartTagAttemptedCount: Int = 0,
    smartTagRunTotalCount: Int = 0,
    showResultCount: Boolean = true,
    showBackgroundProgress: Boolean = true,
    belowSearch: @Composable () -> Unit = {},
    trailingSearchAction: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }
    val filterCount = searchQuery.structuredFilterCount + (if (selectedAlbum != null) 1 else 0)
    val hasAnyActiveFilter = searchQuery.isActive || selectedAlbum != null
    val searchAccent = isFocused || searchQuery.isActive

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // 金边搜索行（deco-app.html 画廊屏：42dp 金描边地槽 + 金色放大镜）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(SearchRowShape)
                .background(DecoMat.copy(alpha = 0.72f))
                .border(
                    width = 1.dp,
                    color = if (searchAccent) DecoGold.copy(alpha = 0.72f) else DecoGold.copy(alpha = 0.22f),
                    shape = SearchRowShape
                )
                .testTag("timeline_search_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .padding(start = 14.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DecoIcon(
                    kind = DecoIconKind.SEARCH,
                    color = DecoGold,
                    iconSize = 20.dp
                )

                Spacer(modifier = Modifier.width(10.dp))

                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.weight(1f)
                ) {
                    if (rawKeyword.isEmpty()) {
                        Text(
                            text = stringResource(R.string.timeline_search_placeholder),
                            style = DecoType.Control,
                            color = DecoInkOnGround.copy(alpha = 0.55f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = rawKeyword,
                        onValueChange = onKeywordChange,
                        singleLine = true,
                        textStyle = DecoType.Control.copy(
                            color = DecoInkOnGround,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(DecoGold),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                            .onFocusChanged { isFocused = it.isFocused }
                            .testTag("timeline_search_input")
                    )
                }

                if (rawKeyword.isNotEmpty()) {
                    IconButton(
                        onClick = { onKeywordChange("") },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("timeline_search_clear_button")
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.CLOSE,
                            color = DecoInkOnGround.copy(alpha = 0.66f),
                            iconSize = 18.dp,
                            contentDescription = stringResource(R.string.cd_timeline_search_clear)
                        )
                    }
                }

                Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(20.dp)
                    .background(DecoGold.copy(alpha = 0.27f)))
                Surface(
                    onClick = {
                        focusManager.clearFocus()
                        onOpenFilterSheet()
                    },
                    shape = SearchRowShape,
                    color = if (filterCount > 0) DecoGold.copy(alpha = 0.10f) else Color.Transparent,
                    border = if (filterCount > 0) BorderStroke(1.dp, DecoGold.copy(alpha = 0.42f)) else null,
                    modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
                        .testTag("timeline_search_filter_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        val tint = if (filterCount > 0) DecoGold else DecoInkOnGround
                        DecoIcon(DecoIconKind.FILTER, tint, iconSize = 17.dp)
                        Text(
                            text = if (filterCount > 0) stringResource(R.string.timeline_filter_count, filterCount)
                                else stringResource(R.string.timeline_filter_label),
                            style = DecoType.Action,
                            color = tint
                        )
                    }
                }
                trailingSearchAction?.invoke()
            }
        }

        belowSearch()

        // 首屏信息层级：模型下载与智能索引同属后台索引状态，合并为单行弱 meta，
        // 只在用户主动使用视觉检索时展示，不让后台维护抢占普通浏览。
        if (showBackgroundProgress) {
            val modelStatuses by ModelDistributionManager.downloadStatuses.collectAsState()
            val downloadingModels = modelStatuses.values.filter { it.phase == ModelDownloadPhase.DOWNLOADING }
            val showIndexingLine = downloadingModels.isNotEmpty() || (isIndexingSmartTags && smartTagRunTotalCount > 0)
            AnimatedVisibility(
                visible = showIndexingLine,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                val statusParts = buildList {
                    if (downloadingModels.isNotEmpty()) {
                        val downloaded = downloadingModels.sumOf { it.downloadedBytes }
                        val total = downloadingModels.sumOf { it.totalBytes }.coerceAtLeast(1L)
                        add(stringResource(R.string.privacy_model_downloading, (downloaded * 100 / total).toInt()))
                    }
                    if (isIndexingSmartTags && smartTagRunTotalCount > 0) {
                        add(stringResource(R.string.gallery_semantic_run_progress, smartTagAttemptedCount, smartTagRunTotalCount))
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp)
                        .testTag("timeline_smart_tag_indexing_indicator"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DecoIcon(
                        kind = DecoIconKind.LABEL,
                        color = DecoGold.copy(alpha = 0.85f),
                        iconSize = 13.dp
                    )
                    Text(
                        text = statusParts.joinToString(" · "),
                        style = DecoType.Meta,
                        color = DecoInkOnGround.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("timeline_model_download_indicator")
                    )
                }
            }
        }

        // Active Search & Unified Filter Summary Strip
        AnimatedVisibility(
            visible = hasAnyActiveFilter,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("timeline_active_filters_row")
            ) {
                selectedAlbum?.let { album ->
                    item(key = "active_album_filter") {
                        RemovableFilterPill(
                            iconKind = DecoIconKind.FOLDER,
                            iconTint = DecoGold,
                            label = album,
                            onClick = onOpenFilterSheet,
                            onRemove = onClearAlbum,
                            testTag = "active_filter_album"
                        )
                    }
                }

                searchQuery.dateRange?.takeIf { it.isActive }?.let { range ->
                    item(key = "active_date_range") {
                        RemovableFilterPill(
                            iconKind = DecoIconKind.CALENDAR,
                            iconTint = DecoGold,
                            label = range.formatDisplayLabel(),
                            onClick = onOpenDateRangePicker,
                            onRemove = onClearDateRange,
                            testTag = "active_filter_date"
                        )
                    }
                }

                items(searchQuery.selectedLocations.toList(), key = { "loc_$it" }) { loc ->
                    val isUnlocated = loc == SEARCH_UNLOCATED_TOKEN
                    RemovableFilterPill(
                        iconKind = if (isUnlocated) DecoIconKind.LOCATION_OFF else DecoIconKind.LOCATION,
                        iconTint = if (isUnlocated) DecoVerm else DecoGold,
                        label = if (isUnlocated) stringResource(R.string.timeline_no_location) else loc,
                        onClick = onOpenFilterSheet,
                        onRemove = { onRemoveLocation(loc) },
                        testTag = "active_filter_loc_$loc"
                    )
                }

                items(searchQuery.selectedTags.toList(), key = { "tag_${it.name}" }) { tag ->
                    RemovableFilterPill(
                        iconKind = DecoIconKind.LABEL,
                        iconTint = DecoGold,
                        label = tag.label,
                        onClick = onOpenFilterSheet,
                        onRemove = { onRemoveTag(tag) },
                        testTag = "active_filter_tag_${tag.name.lowercase()}"
                    )
                }

                items(searchQuery.selectedKeywordTags.toList(), key = { "kw_$it" }) { kw ->
                    RemovableFilterPill(
                        iconKind = DecoIconKind.LABEL,
                        iconTint = DecoGold,
                        label = "#$kw",
                        onClick = onOpenFilterSheet,
                        onRemove = { onRemoveKeywordTag(kw) },
                        testTag = "active_filter_kw_$kw"
                    )
                }

                item(key = "reset_all") {
                    Surface(
                        onClick = onResetAll,
                        shape = SearchTagShape,
                        color = Color.Transparent,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("timeline_search_reset_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.gallery_clear_conditions),
                                style = DecoType.Action,
                                color = DecoGold
                            )
                        }
                    }
                }
                if (showResultCount) {
                    item(key = "search_result_count") {
                        Text(
                            text = if (resultCountIsCurrent) {
                                stringResource(R.string.timeline_match_count, resultCount)
                            } else {
                                stringResource(R.string.timeline_search_results_updating)
                            },
                            style = DecoType.Meta,
                            color = DecoInkOnGround.copy(alpha = 0.75f),
                            modifier = Modifier.testTag("timeline_search_result_count")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RemovableFilterPill(
    iconKind: DecoIconKind,
    iconTint: Color,
    label: String,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    testTag: String
) {
    Surface(
        shape = SearchTagShape,
        color = DecoMat.copy(alpha = 0.72f),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(start = 8.dp, end = 0.dp)
        ) {
            DecoIcon(
                kind = iconKind,
                color = iconTint,
                iconSize = 14.dp
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = DecoType.Stamp,
                color = DecoInkOnGround,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(
                onClick = onRemove,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("${testTag}_remove")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(DecoGold.copy(alpha = 0.16f))
                ) {
                    DecoIcon(
                        kind = DecoIconKind.CLOSE,
                        color = DecoInkOnGround.copy(alpha = 0.66f),
                        iconSize = 13.dp,
                        contentDescription = stringResource(R.string.timeline_remove_filter, label)
                    )
                }
            }
        }
    }
}

/**
 * Structured multi-dimensional filter sheet covering:
 * 1. Date Range (quick presets + Material 3 DateRangePickerDialog)
 * 2. Shooting Locations (from real GPS clusters + Unlocated)
 * 3. Descriptive Tags (curated photo attributes + extracted scene keywords)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TimelineSearchFilterSheet(
    currentQuery: TimelineSearchQuery,
    availableYears: List<Int>,
    locationClusters: List<LocationCluster>,
    hasUnlocatedMedia: Boolean,
    extractedKeywordTags: List<String>,
    previewResultCount: (TimelineSearchQuery, GallerySmartFilter, String?) -> Int,
    onApplyQuery: (TimelineSearchQuery) -> Unit,
    onOpenCustomDatePicker: (TimelineSearchQuery, GallerySmartFilter, String?) -> Unit,
    onDismiss: () -> Unit,
    currentSmartFilter: GallerySmartFilter = GallerySmartFilter.ALL,
    currentAlbum: String? = null,
    existingAlbums: List<String> = emptyList(),
    onSelectAlbum: (String?) -> Unit = {},
    availableTagCounts: Map<DescriptiveTag, Int>? = null
) {
    val scrollState = rememberScrollState()
    var draft by remember(currentQuery) { mutableStateOf(currentQuery) }
    var draftAlbum by remember(currentAlbum) { mutableStateOf(currentAlbum) }
    val liveMatchCount = remember(draft, currentSmartFilter, draftAlbum, previewResultCount) {
        previewResultCount(draft, currentSmartFilter, draftAlbum)
    }

    val last30DaysLabel = stringResource(R.string.timeline_last_30_days)
    val last3MonthsLabel = stringResource(R.string.timeline_last_3_months)
    val datePresets = remember(availableYears, last30DaysLabel, last3MonthsLabel) {
        buildList {
            add(DateRangeFilter.lastDaysPreset(30, last30DaysLabel))
            add(DateRangeFilter.lastDaysPreset(90, last3MonthsLabel))
            availableYears.take(4).forEach { y ->
                add(DateRangeFilter.yearPreset(y))
            }
        }
    }

    DecoBottomDrawer(
        onDismiss = onDismiss,
        modifier = Modifier.testTag("timeline_filter_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
        ) {
            // Pinned Sheet Header so title and Reset remain accessible while scrolling
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.timeline_search_filter_title),
                        style = DecoType.Sheet,
                        color = DecoInkOnGround
                    )
                    Text(
                        text = stringResource(R.string.timeline_advanced_search_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = DecoInkOnGround.copy(alpha = 0.7f)
                    )
                }

                if (draft.hasStructuredFilters || draftAlbum != null) {
                    TextButton(
                        onClick = {
                            draft = draft.copy(
                                dateRange = null,
                                selectedLocations = emptySet(),
                                selectedTags = emptySet(),
                                selectedKeywordTags = emptySet()
                            )
                            draftAlbum = null
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("filter_sheet_reset_button")
                    ) {
                        Text(
                            text = stringResource(R.string.timeline_reset_filters),
                            style = DecoType.Action,
                            color = DecoVermInk
                        )
                    }
                }
            }

            if (scrollState.canScrollBackward) {
                HorizontalDivider(
                    color = DecoGold.copy(alpha = 0.3f),
                    thickness = 0.8.dp
                )
            }

            // Scrollable filter sections with floating bottom Apply Filter action bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 22.dp)
                        .padding(top = 10.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {

            // Section 0.5: Albums
            if (existingAlbums.isNotEmpty()) {
                var showAllAlbums by remember(existingAlbums.size) { mutableStateOf(false) }
                val visibleAlbums = if (showAllAlbums) existingAlbums else existingAlbums.take(16)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.FOLDER,
                            color = DecoGold,
                            iconSize = 18.dp
                        )
                        Text(
                            text = stringResource(R.string.timeline_album_category),
                            style = DecoType.Section,
                            color = DecoInkOnGround
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        visibleAlbums.forEach { albumName ->
                            val selected = draftAlbum == albumName
                            DecoSearchJumpTag(
                                selected = selected,
                                onClick = {
                                    draftAlbum = if (selected) null else albumName
                                },
                                modifier = Modifier.testTag("gallery_album_chip_$albumName")
                            ) {
                                DecoIcon(
                                    kind = DecoIconKind.FOLDER,
                                    color = if (selected) DecoMat else DecoGold.copy(alpha = 0.85f),
                                    iconSize = 13.dp
                                )
                                Text(
                                    text = albumName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = DecoDisplayFontFamily,
                                    fontSize = 12.sp,
                                    color = decoTagContentColor(selected)
                                )
                            }
                        }
                        if (existingAlbums.size > 16) {
                            DecoSearchJumpTag(
                                selected = false,
                                onClick = { showAllAlbums = !showAllAlbums },
                                modifier = Modifier.testTag("filter_albums_expand_toggle")
                            ) {
                                Text(
                                    text = if (showAllAlbums) {
                                        stringResource(R.string.timeline_filter_collapse)
                                    } else {
                                        stringResource(R.string.timeline_filter_show_more, existingAlbums.size - 16)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = DecoDisplayFontFamily,
                                    fontSize = 12.sp,
                                    color = DecoGold
                                )
                            }
                        }
                    }
                }
            }

            // Section 1: Date Range
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.CALENDAR,
                            color = DecoGold,
                            iconSize = 18.dp
                        )
                        Text(
                            text = stringResource(R.string.timeline_search_date_range),
                            style = DecoType.Section,
                            color = DecoInkOnGround
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(SearchTagShape)
                            .clickable(role = Role.Button) {
                                onOpenCustomDatePicker(draft, currentSmartFilter, draftAlbum)
                            }
                            .testTag("filter_sheet_custom_date_button")
                    ) {
                        Surface(
                            shape = SearchTagShape,
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                DecoIcon(
                                    kind = DecoIconKind.CALENDAR,
                                    color = DecoGold,
                                    iconSize = 14.dp
                                )
                                Text(
                                    text = draft.dateRange?.formatDisplayLabel() ?: stringResource(R.string.timeline_custom_date_range),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = DecoDisplayFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DecoGold
                                )
                            }
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    datePresets.forEach { preset ->
                        val selected = draft.dateRange?.startDateKey == preset.startDateKey &&
                            draft.dateRange?.endDateKey == preset.endDateKey
                        DecoSearchJumpTag(
                            selected = selected,
                            onClick = {
                                draft = draft.copy(dateRange = if (selected) null else preset)
                            },
                            modifier = Modifier.testTag("filter_date_preset_${preset.presetLabel}")
                        ) {
                            Text(
                                text = preset.formatDisplayLabel(),
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = DecoDisplayFontFamily,
                                fontSize = 12.sp,
                                color = decoTagContentColor(selected)
                            )
                        }
                    }
                }
            }

            // Section 2: Shooting Locations
            if (locationClusters.isNotEmpty() || hasUnlocatedMedia) {
                var showAllLocations by remember(locationClusters.size) { mutableStateOf(false) }
                val visibleLocations = if (showAllLocations) locationClusters else locationClusters.take(14)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.LOCATION,
                            color = DecoGold,
                            iconSize = 18.dp
                        )
                        Text(
                            text = stringResource(R.string.timeline_search_locations),
                            style = DecoType.Section,
                            color = DecoInkOnGround
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        visibleLocations.forEach { cluster ->
                            val selected = cluster.locationName in draft.selectedLocations
                            DecoSearchJumpTag(
                                selected = selected,
                                onClick = {
                                    val next = if (selected) {
                                        draft.selectedLocations - cluster.locationName
                                    } else {
                                        draft.selectedLocations + cluster.locationName
                                    }
                                    draft = draft.copy(selectedLocations = next)
                                },
                                modifier = Modifier.testTag("filter_location_${cluster.locationName}")
                            ) {
                                DecoIcon(
                                    kind = DecoIconKind.LOCATION,
                                    color = if (selected) DecoMat else DecoGold.copy(alpha = 0.85f),
                                    iconSize = 13.dp
                                )
                                Text(
                                    text = "${cluster.locationName} (${cluster.photos.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = DecoDisplayFontFamily,
                                    fontSize = 12.sp,
                                    color = decoTagContentColor(selected)
                                )
                            }
                        }
                        if (locationClusters.size > 14) {
                            DecoSearchJumpTag(
                                selected = false,
                                onClick = { showAllLocations = !showAllLocations },
                                modifier = Modifier.testTag("filter_locations_expand_toggle")
                            ) {
                                Text(
                                    text = if (showAllLocations) {
                                        stringResource(R.string.timeline_filter_collapse)
                                    } else {
                                        stringResource(R.string.timeline_filter_show_more, locationClusters.size - 14)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = DecoDisplayFontFamily,
                                    fontSize = 12.sp,
                                    color = DecoGold
                                )
                            }
                        }

                        if (hasUnlocatedMedia) {
                            val selected = SEARCH_UNLOCATED_TOKEN in draft.selectedLocations
                            DecoSearchJumpTag(
                                selected = selected,
                                onClick = {
                                    val next = if (selected) {
                                        draft.selectedLocations - SEARCH_UNLOCATED_TOKEN
                                    } else {
                                        draft.selectedLocations + SEARCH_UNLOCATED_TOKEN
                                    }
                                    draft = draft.copy(selectedLocations = next)
                                },
                                unselectedAccent = DecoVerm,
                                modifier = Modifier.testTag("filter_location_unlocated")
                            ) {
                                DecoIcon(
                                    kind = DecoIconKind.LOCATION_OFF,
                                    color = if (selected) DecoPaperCream else DecoVerm,
                                    iconSize = 13.dp
                                )
                                Text(
                                    text = stringResource(R.string.timeline_no_location),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = DecoDisplayFontFamily,
                                    fontSize = 12.sp,
                                    color = decoTagContentColor(selected, DecoVerm)
                                )
                            }
                        }
                    }
                }
            }

            // Section 3: Descriptive Tags (Attributes + Extracted Scene Keywords)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DecoIcon(
                        kind = DecoIconKind.LABEL,
                        color = DecoGold,
                        iconSize = 18.dp
                    )
                    Text(
                        text = stringResource(R.string.timeline_search_tags),
                        style = DecoType.Section,
                        color = DecoInkOnGround
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val visibleDescriptiveTags = if (availableTagCounts == null) {
                        DescriptiveTag.entries
                    } else {
                        DescriptiveTag.entries.filter { tag ->
                            tag in draft.selectedTags || (availableTagCounts[tag] ?: 0) > 0
                        }
                    }
                    visibleDescriptiveTags.forEach { tag ->
                        val selected = tag in draft.selectedTags
                        DecoSearchJumpTag(
                            selected = selected,
                            onClick = {
                                val next = if (selected) draft.selectedTags - tag else draft.selectedTags + tag
                                draft = draft.copy(selectedTags = next)
                            },
                            modifier = Modifier.testTag("filter_tag_${tag.name.lowercase()}")
                        ) {
                            Text(
                                text = tag.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = DecoDisplayFontFamily,
                                fontSize = 12.sp,
                                color = decoTagContentColor(selected)
                            )
                        }
                    }

                    extractedKeywordTags.forEach { kw ->
                        val selected = kw in draft.selectedKeywordTags
                        DecoSearchJumpTag(
                            selected = selected,
                            onClick = {
                                val next = if (selected) {
                                    draft.selectedKeywordTags - kw
                                } else {
                                    draft.selectedKeywordTags + kw
                                }
                                draft = draft.copy(selectedKeywordTags = next)
                            },
                            modifier = Modifier.testTag("filter_kw_tag_$kw")
                        ) {
                            Text(
                                text = "#$kw",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = DecoDisplayFontFamily,
                                fontSize = 12.sp,
                                color = decoTagContentColor(selected)
                            )
                        }
                    }
                }
                }
                }

                // Floating Bottom Apply Filter Dock with soft fade scrim and click-through shield
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to DecoMat.copy(alpha = 0f),
                                    0.30f to DecoMat.copy(alpha = 0.90f),
                                    1.0f to DecoMat
                                )
                            )
                        )
                        .pointerInput(Unit) {}
                        .navigationBarsPadding()
                        .padding(horizontal = 22.dp)
                        .padding(top = 22.dp, bottom = 14.dp)
                        .testTag("filter_sheet_floating_footer")
                ) {
                    GalleryActionButton(
                        text = stringResource(
                            if (currentSmartFilter == GallerySmartFilter.SIMILAR_PHOTOS) R.string.gallery_apply_filter_photos
                            else R.string.timeline_apply_filter_count, liveMatchCount),
                        leadingIconKind = DecoIconKind.SEARCH,
                        tone = if (liveMatchCount > 0) GalleryButtonTone.IMMERSIVE else GalleryButtonTone.GLASS,
                        height = 52.dp,
                        onClick = {
                            onSelectAlbum(draftAlbum)
                            onApplyQuery(draft)
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("filter_sheet_apply_button")
                    )
                }
            }
        }
    }
}

/**
 * Official Material 3 DateRangePickerDialog configured for picking any custom start/end date
 * range on the photo timeline.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineDateRangePickerDialog(
    initialRange: DateRangeFilter?,
    onConfirm: (DateRangeFilter?) -> Unit,
    onDismiss: () -> Unit,
    titleText: String
) {
    val pickerState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialRange?.startDateKey?.let(DateRangeFilter::dateKeyToUtcMillis),
        initialSelectedEndDateMillis = initialRange?.endDateKey?.let(DateRangeFilter::dateKeyToUtcMillis)
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val range = DateRangeFilter.fromUtcMillisRange(
                        startUtcMillis = pickerState.selectedStartDateMillis,
                        endUtcMillis = pickerState.selectedEndDateMillis
                    )
                    onConfirm(range)
                },
                modifier = Modifier.testTag("date_range_confirm_button")
            ) {
                Text(
                    text = stringResource(R.string.action_confirm),
                    style = DecoType.Action,
                    color = DecoGold
                )
            }
        },
        dismissButton = {
            Row {
                if (initialRange?.isActive == true || pickerState.selectedStartDateMillis != null) {
                    TextButton(
                        onClick = { onConfirm(null) },
                        modifier = Modifier.testTag("date_range_clear_button")
                    ) {
                        Text(
                            text = stringResource(R.string.action_clear),
                            style = DecoType.Action,
                            color = DecoVermInk
                        )
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = DecoType.Action,
                        color = DecoInkOnGround.copy(alpha = 0.66f)
                    )
                }
            }
        },
        colors = DatePickerDefaults.colors(containerColor = DecoMat),
        modifier = Modifier.testTag("timeline_date_range_dialog")
    ) {
        DateRangePicker(
            state = pickerState,
            title = {
                Text(
                    text = titleText,
                    style = DecoType.Heading,
                    color = DecoInkOnGround,
                    modifier = Modifier.padding(start = 24.dp, top = 16.dp, end = 24.dp)
                )
            },
            headline = {
                val preview = DateRangeFilter.fromUtcMillisRange(
                    pickerState.selectedStartDateMillis,
                    pickerState.selectedEndDateMillis
                )?.formatDisplayLabel() ?: stringResource(R.string.timeline_tap_start_end)
                // 预览可能为纯数字区间或带汉字（「全部日期」「… 起」），按内容择族
                Text(
                    text = preview,
                    fontFamily = if (preview.any { it.code in 0x4E00..0x9FFF }) {
                        DecoDisplayFontFamily
                    } else {
                        DecoDataFontFamily
                    },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = DecoGold,
                    modifier = Modifier.padding(start = 24.dp, bottom = 12.dp, end = 24.dp)
                )
            },
            showModeToggle = true,
            colors = DatePickerDefaults.colors(
                containerColor = DecoMat,
                selectedDayContainerColor = DecoVerm,
                todayContentColor = DecoGold,
                todayDateBorderColor = DecoGold,
                dayInSelectionRangeContainerColor = DecoVerm.copy(alpha = 0.2f),
                dayInSelectionRangeContentColor = DecoInkOnGround
            ),
            modifier = Modifier.heightIn(max = 500.dp)
        )
    }
}
