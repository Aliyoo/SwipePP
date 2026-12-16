package com.example.ui.screens

import com.example.ui.theme.MotionTokens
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import android.os.Bundle
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import com.example.ui.screens.issue.ArtText
import com.example.ui.components.DarkroomTools
import com.example.ui.screens.issue.CleanupSeal
import com.example.ui.screens.issue.DoubleRule
import com.example.ui.screens.issue.EditorialText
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
import com.example.data.inferSameDayLocations
import com.example.sensor.rememberHapticEngine
import com.example.ui.DateRangeFilter
import com.example.ui.DescriptiveTag
import com.example.ui.FlipYearUiState
import com.example.ui.GalleryEntry
import com.example.ui.LocalFloatingDockInset
import com.example.ui.LocalMediaPreviewAvailability
import com.example.ui.LocalMemoryContinuityController
import com.example.ui.MemoryContinuityScope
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
import com.example.ui.screens.gallery.GalleryMoreBatchActionsSheet
import com.example.ui.screens.gallery.GallerySelectionTopBar
import com.example.ui.screens.gallery.GalleryEditorialTabs
import com.example.ui.screens.gallery.GalleryActionsDrawer
import com.example.ui.screens.gallery.GalleryAccessStatusDrawer
import com.example.ui.screens.gallery.GalleryDrawerAction
import com.example.ui.screens.gallery.GalleryStatusRetry
import com.example.ui.screens.gallery.GallerySimilarityCompare
import com.example.ui.screens.gallery.SimilarityDraft
import com.example.ui.screens.gallery.SimilarityGalleryIndex
import com.example.ui.screens.gallery.loadIgnoredSimilaritySignatures
import com.example.ui.screens.gallery.saveIgnoredSimilaritySignatures
import com.example.ui.screens.gallery.similarityGroupSignature
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar

/*
 * 印样页的检索零件：相似组筛选、语义检索提示、整理范围、检索词保存。从 GalleryScreen.kt 拆出。
 */

internal fun filterSimilarityGroupsForGallery(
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
            representativePhotoId = group.representativePhotoId.takeIf { id -> searchedPhotos.any { it.id == id } }
                ?: searchedPhotos.first().id,
            photoIdsCsv = searchedPhotos.joinToString(",") { it.id.toString() },
            photoCount = searchedPhotos.size,
            totalBytes = searchedPhotos.sumOf { it.fileSizeBytes }
        )
    }
}

internal fun SemanticIndexScope.canShowPhoto(photo: PhotoItemEntity): Boolean =
    photo.isSample || (includeDevice && (partialDeviceIds == null || photo.id in partialDeviceIds))

@Composable
internal fun SemanticSearchFeedback(
    result: SemanticSearchResult,
    isIndexing: Boolean,
    failedPictureCount: Int,
    onRetryQuery: () -> Unit,
    onContinuePictureIndex: () -> Unit
) {
    val notice = gallerySearchNotice(result)
    if (notice == GallerySearchNotice.NONE) return

    val label = when (notice) {
        GallerySearchNotice.NONE -> return
        GallerySearchNotice.SEARCHING -> R.string.gallery_semantic_searching
        GallerySearchNotice.CHECKING_ACCESS -> R.string.gallery_semantic_checking_access
        GallerySearchNotice.PARTIAL_NO_MATCH -> R.string.gallery_semantic_partial_no_match
        GallerySearchNotice.NO_INDEX -> R.string.gallery_semantic_no_index
        GallerySearchNotice.QUERY_UNAVAILABLE ->
            if (result.status == SemanticSearchStatus.INDEX_FAILED) R.string.gallery_semantic_index_read_failed
            else R.string.gallery_semantic_text_unavailable
    }
    val canRetryQuery = notice == GallerySearchNotice.QUERY_UNAVAILABLE
    // Pending includes failures. Never offer to repeat a pass with only known failed items.
    val canStartIndex = notice == GallerySearchNotice.NO_INDEX &&
        !isIndexing && result.pendingCount > failedPictureCount
    if (!canRetryQuery && !canStartIndex) {
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 7.dp)
                .testTag("semantic_search_inline_status")
        ) {
            SemanticSearchFeedbackText(stringResource(label))
        }
        return
    }

    val accent = if (canRetryQuery) DecoVerm else DecoGold
    Surface(
        shape = GalleryTileOutline,
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.34f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 8.dp)
            .testTag("semantic_search_state_banner")
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            SemanticSearchFeedbackText(stringResource(label))
            if (canRetryQuery) {
                TextButton(onClick = onRetryQuery, modifier = Modifier.testTag("semantic_search_retry_button")) {
                    Text(stringResource(R.string.gallery_semantic_retry_query), color = DecoVerm)
                }
            } else {
                TextButton(onClick = onContinuePictureIndex) {
                    Text(stringResource(R.string.gallery_semantic_continue_index), color = DecoInkOnGround)
                }
            }
        }
    }
}

@Composable
internal fun SemanticSearchFeedbackText(text: String) {
    Text(
        text,
        style = DecoType.Meta,
        color = DecoInkOnGround.copy(alpha = 0.72f)
    )
}

/** Snapshot only the photos represented by the current search, never unmatched burst siblings. */
internal fun galleryCleanupPhotoIds(
    entries: List<GalleryEntry>,
    inaccessibleBurstIds: Set<String>
): Set<Long> = buildSet {
    entries.forEach { entry ->
        val photos = when (entry) {
            is GalleryEntry.Single -> listOf(entry.photo)
            is GalleryEntry.Burst -> entry.photos.filter { entry.searchMatchedPhotoIds?.contains(it.id) != false }
        }
        photos.filterToCleanupIds(this, inaccessibleBurstIds)
    }
}

internal fun List<PhotoItemEntity>.filterToCleanupIds(ids: MutableSet<Long>, inaccessibleBurstIds: Set<String>) {
    for (photo in this) {
        if (photo.photoStatus != PhotoStatus.TRASHED && photo.photoStatus != PhotoStatus.PURGED &&
            photo.burstGroupId !in inaccessibleBurstIds) ids.add(photo.id)
    }
}

internal val galleryQuerySaver = Saver<TimelineSearchQuery, Bundle>(
    save = { query ->
        Bundle().apply {
            putString("keyword", query.keyword)
            putInt("start", query.dateRange?.startDateKey ?: 0)
            putInt("end", query.dateRange?.endDateKey ?: 0)
            putString("preset", query.dateRange?.presetLabel)
            putStringArrayList("locations", ArrayList(query.selectedLocations))
            putStringArrayList("tags", ArrayList(query.selectedTags.map { it.name }))
            putStringArrayList("terms", ArrayList(query.selectedKeywordTags))
        }
    },
    restore = { bundle ->
        val start = bundle.getInt("start").takeUnless { it == 0 }
        val end = bundle.getInt("end").takeUnless { it == 0 }
        TimelineSearchQuery(
            keyword = bundle.getString("keyword").orEmpty(),
            dateRange = if (start != null || end != null) DateRangeFilter(start, end, bundle.getString("preset")) else null,
            selectedLocations = bundle.getStringArrayList("locations").orEmpty().toSet(),
            selectedTags = bundle.getStringArrayList("tags").orEmpty().mapNotNull { name ->
                DescriptiveTag.entries.firstOrNull { it.name == name }
            }.toSet(),
            selectedKeywordTags = bundle.getStringArrayList("terms").orEmpty().toSet()
        )
    }
)

internal fun List<GalleryEntry>.restrictGalleryPhotos(
    visible: (PhotoItemEntity) -> Boolean
): List<GalleryEntry> = mapNotNull { entry ->
    when (entry) {
        is GalleryEntry.Single -> entry.takeIf { visible(it.photo) }
        is GalleryEntry.Burst -> {
            val photos = entry.photos.filter(visible)
            when (photos.size) {
                0 -> null
                1 -> GalleryEntry.Single(photos.first())
                else -> entry.copy(photos = photos,
                    bestPhoto = entry.bestPhoto.takeIf { it in photos } ?: photos.first())
            }
        }
    }
}
