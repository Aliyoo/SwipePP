package com.example.ui.screens.gallery

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PhotoItemEntity
import com.example.data.SimilarityEngineSource
import com.example.data.SimilarityGroupCategory
import com.example.data.SimilarityGroupEntity
import com.example.data.SimilaritySensitivity
import com.example.ui.FlipYearUiState
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconControl
import com.example.ui.components.DecoIconKind
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.formatStorageSize
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoScrimInk
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.DecoVermInk
import java.text.NumberFormat

private val previewCorner = RoundedCornerShape(3.dp)

private const val IGNORED_SIMILARITY_PREFS = "swipepp_ignored_similarity"
private const val KEY_IGNORED_SIGNATURES = "ignored_signatures"

internal fun similarityGroupSignature(group: SimilarityGroupEntity): String =
    group.photoIdsCsv.splitToSequence(',')
        .mapNotNull { it.trim().toLongOrNull() }
        .distinct()
        .sorted()
        .joinToString(",")

internal fun loadIgnoredSimilaritySignatures(context: android.content.Context): Set<String> =
    context.getSharedPreferences(IGNORED_SIMILARITY_PREFS, android.content.Context.MODE_PRIVATE)
        .getStringSet(KEY_IGNORED_SIGNATURES, emptySet())
        ?.toSet()
        ?: emptySet()

internal fun saveIgnoredSimilaritySignatures(context: android.content.Context, signatures: Set<String>) {
    context.getSharedPreferences(IGNORED_SIMILARITY_PREFS, android.content.Context.MODE_PRIVATE)
        .edit()
        .putStringSet(KEY_IGNORED_SIGNATURES, signatures)
        .apply()
}

internal fun similarityPreviewPhotos(
    group: SimilarityGroupEntity,
    photosById: Map<Long, PhotoItemEntity>
): List<PhotoItemEntity> = sequenceOf(group.representativePhotoId)
    .plus(group.photoIdsCsv.splitToSequence(',').mapNotNull { it.toLongOrNull() })
    .distinct()
    .mapNotNull { photosById[it] }
    .take(3)
    .toList()

internal fun similarityCategoryLabelRes(category: SimilarityGroupCategory): Int = when (category) {
    SimilarityGroupCategory.EXACT_DUPLICATE -> R.string.gallery_similarity_cat_duplicate
    SimilarityGroupCategory.SAME_SCENE_RETAKE -> R.string.gallery_similarity_cat_retake
    SimilarityGroupCategory.VISUAL_LOOKALIKE -> R.string.gallery_similarity_cat_lookalike
}

private fun similarityEngineLabelRes(source: SimilarityEngineSource): Int = when (source) {
    SimilarityEngineSource.HYBRID_CLIP -> R.string.gallery_similarity_engine_hybrid
    SimilarityEngineSource.FINGERPRINT_ONLY -> R.string.gallery_similarity_engine_fingerprint
    SimilarityEngineSource.CLIP_ONLY -> R.string.gallery_similarity_engine_clip
}

private fun similaritySensitivityLabelRes(sensitivity: SimilaritySensitivity): Int = when (sensitivity) {
    SimilaritySensitivity.STRICT -> R.string.gallery_similarity_sensitivity_strict
    SimilaritySensitivity.BALANCED -> R.string.gallery_similarity_sensitivity_balanced
    SimilaritySensitivity.RELAXED -> R.string.gallery_similarity_sensitivity_relaxed
}

private enum class SimilarityOrder(val labelRes: Int) {
    SIZE(R.string.gallery_similarity_by_size),
    RECENT(R.string.gallery_similarity_recent)
}

private enum class SimilarityCategoryFilter(val key: String, val labelRes: Int, val category: SimilarityGroupCategory?) {
    ALL("all", R.string.gallery_similarity_cat_all, null),
    DUPLICATE("duplicate", R.string.gallery_similarity_cat_duplicate, SimilarityGroupCategory.EXACT_DUPLICATE),
    RETAKE("retake", R.string.gallery_similarity_cat_retake, SimilarityGroupCategory.SAME_SCENE_RETAKE),
    LOOKALIKE("lookalike", R.string.gallery_similarity_cat_lookalike, SimilarityGroupCategory.VISUAL_LOOKALIKE)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SimilarityGalleryIndex(
    uiState: FlipYearUiState,
    groups: List<SimilarityGroupEntity>,
    photosById: Map<Long, PhotoItemEntity>,
    bottomInset: Dp,
    hasConditions: Boolean,
    videosOnly: Boolean,
    onShowPhotos: () -> Unit,
    onClearConditions: () -> Unit,
    onOpenGroup: (SimilarityGroupEntity) -> Unit,
    onStartSequentialReview: (List<SimilarityGroupEntity>) -> Unit = { list -> list.firstOrNull()?.let(onOpenGroup) },
    onRebuildIndex: () -> Unit,
    onCancelIndex: () -> Unit,
    onClearIndex: () -> Unit,
    onSelectSensitivity: (SimilaritySensitivity) -> Unit = {},
    ignoredGroupCount: Int = 0,
    onRestoreIgnoredGroups: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var order by rememberSaveable { mutableStateOf(SimilarityOrder.SIZE) }
    var selectedCategoryName by rememberSaveable { mutableStateOf(SimilarityCategoryFilter.ALL.name) }
    val selectedCategory = remember(selectedCategoryName) {
        SimilarityCategoryFilter.entries.firstOrNull { it.name == selectedCategoryName }
            ?: SimilarityCategoryFilter.ALL
    }

    val categoryCounts = remember(groups) {
        val dup = groups.count { it.categoryKind == SimilarityGroupCategory.EXACT_DUPLICATE }
        val retake = groups.count { it.categoryKind == SimilarityGroupCategory.SAME_SCENE_RETAKE }
        val lookalike = groups.count { it.categoryKind == SimilarityGroupCategory.VISUAL_LOOKALIKE }
        mapOf(
            SimilarityCategoryFilter.ALL to groups.size,
            SimilarityCategoryFilter.DUPLICATE to dup,
            SimilarityCategoryFilter.RETAKE to retake,
            SimilarityCategoryFilter.LOOKALIKE to lookalike
        )
    }

    val filteredGroups = remember(groups, selectedCategory) {
        val targetCat = selectedCategory.category ?: return@remember groups
        groups.filter { it.categoryKind == targetCat }
    }

    val sorted = remember(filteredGroups, photosById, order) {
        when (order) {
            SimilarityOrder.RECENT -> filteredGroups.map { group ->
                group to (group.photoIdsCsv.splitToSequence(',').mapNotNull { it.toLongOrNull() }
                    .mapNotNull { photosById[it]?.takenAtMillis }.maxOrNull() ?: 0L)
            }.sortedByDescending { it.second }.map { it.first }
            SimilarityOrder.SIZE -> filteredGroups.sortedByDescending {
                if (it.reclaimableBytes > 0L) it.reclaimableBytes else it.totalBytes
            }
        }
    }

    val listState = rememberLazyListState()
    val photoCount = remember(sorted) { sorted.sumOf { it.photoCount } }
    val totalReclaimableBytes = remember(sorted) {
        sorted.sumOf { if (it.reclaimableBytes > 0L) it.reclaimableBytes else (it.totalBytes * (it.photoCount - 1) / it.photoCount.coerceAtLeast(1)) }
    }
    val numbers = NumberFormat.getIntegerInstance()

    LazyColumn(
        state = listState,
        modifier = modifier.testTag("similarity_gallery_index"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 18.dp + bottomInset),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        item(key = "similarity_status") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (groups.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(
                                    R.string.gallery_similarity_counts,
                                    numbers.format(sorted.size),
                                    numbers.format(photoCount)
                                ),
                                style = DecoType.Section,
                                color = DecoInkOnGround,
                                modifier = Modifier.testTag("gallery_similarity_counts")
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(similarityEngineLabelRes(uiState.similarityEngineSource)),
                                    style = DecoType.Meta,
                                    color = DecoGold
                                )
                                if (totalReclaimableBytes > 0L) {
                                    Text(
                                        text = stringResource(
                                            R.string.gallery_similarity_reclaimable,
                                            formatStorageSize(totalReclaimableBytes)
                                        ),
                                        style = DecoType.Data,
                                        color = DecoInkOnGround.copy(alpha = 0.78f)
                                    )
                                }
                            }
                        }

                        Box {
                            var showSort by remember { mutableStateOf(false) }
                            TextButton(
                                onClick = { showSort = true },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("gallery_similarity_sort")
                            ) {
                                Text(stringResource(order.labelRes), style = DecoType.Stamp, color = DecoGold)
                                DecoIcon(DecoIconKind.CHEVRON_DOWN, DecoGold, iconSize = 12.dp)
                            }
                            if (showSort) GalleryActionsDrawer(
                                title = stringResource(R.string.gallery_similarity_sort_title),
                                onDismiss = { showSort = false },
                                modifier = Modifier.testTag("similarity_sort_drawer")
                            ) {
                                SimilarityOrder.entries.forEach { value ->
                                    GalleryDrawerAction(
                                        text = {
                                            Text(stringResource(value.labelRes), style = DecoType.Action, color = DecoInkOnGround)
                                        },
                                        trailingIcon = if (order == value) {
                                            { DecoIcon(DecoIconKind.CHECK, DecoGold) }
                                        } else null,
                                        onClick = { order = value; showSort = false }
                                    )
                                }
                            }
                        }

                        Box {
                            var showIndexMenu by remember { mutableStateOf(false) }
                            DecoIconControl(
                                DecoIconKind.MORE_HORIZ,
                                stringResource(R.string.gallery_similarity_index_tools),
                                DecoGold,
                                { showIndexMenu = true },
                                Modifier.testTag("gallery_similarity_index_tools")
                            )
                            if (showIndexMenu) GalleryActionsDrawer(
                                title = stringResource(R.string.gallery_similarity_index_tools),
                                onDismiss = { showIndexMenu = false },
                                modifier = Modifier.testTag("similarity_index_drawer")
                            ) {
                                if (!uiState.isIndexingSimilarity) {
                                    Text(
                                        text = stringResource(R.string.gallery_similarity_sensitivity_title),
                                        style = DecoType.Meta,
                                        color = DecoInkOnGround.copy(alpha = 0.66f),
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                                    )
                                    SimilaritySensitivity.entries.forEach { level ->
                                        GalleryDrawerAction(
                                            text = {
                                                Text(
                                                    stringResource(similaritySensitivityLabelRes(level)),
                                                    style = DecoType.Action,
                                                    color = DecoInkOnGround
                                                )
                                            },
                                            trailingIcon = if (uiState.similaritySensitivity == level) {
                                                { DecoIcon(DecoIconKind.CHECK, DecoGold) }
                                            } else null,
                                            modifier = Modifier.testTag("similarity_sensitivity_${level.storageKey.lowercase()}"),
                                            onClick = {
                                                showIndexMenu = false
                                                onSelectSensitivity(level)
                                            }
                                        )
                                    }
                                    HorizontalDivider(
                                        thickness = 0.75.dp,
                                        color = DecoGold.copy(alpha = 0.24f),
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                    GalleryDrawerAction(
                                        text = {
                                            Text(
                                                stringResource(R.string.similarity_rebuild_index),
                                                style = DecoType.Action,
                                                color = DecoInkOnGround
                                            )
                                        },
                                        modifier = Modifier.testTag("similarity_rebuild_button"),
                                        onClick = { showIndexMenu = false; onRebuildIndex() }
                                    )
                                    GalleryDrawerAction(
                                        text = {
                                            Text(
                                                stringResource(R.string.similarity_clear_index),
                                                style = DecoType.Action,
                                                color = DecoInkOnGround
                                            )
                                        },
                                        modifier = Modifier.testTag("similarity_clear_button"),
                                        onClick = { showIndexMenu = false; onClearIndex() }
                                    )
                                    if (ignoredGroupCount > 0) {
                                        GalleryDrawerAction(
                                            text = {
                                                Text(
                                                    stringResource(R.string.gallery_similarity_restore_ignored),
                                                    style = DecoType.Action,
                                                    color = DecoGold
                                                )
                                            },
                                            modifier = Modifier.testTag("similarity_restore_ignored_menu_button"),
                                            onClick = { showIndexMenu = false; onRestoreIgnoredGroups() }
                                        )
                                    }
                                } else {
                                    GalleryDrawerAction(
                                        text = {
                                            Text(
                                                stringResource(R.string.gallery_similarity_cancel),
                                                style = DecoType.Action,
                                                color = DecoInkOnGround
                                            )
                                        },
                                        modifier = Modifier.testTag("similarity_cancel_menu_button"),
                                        onClick = { showIndexMenu = false; onCancelIndex() }
                                    )
                                }
                            }
                        }
                    }

                    // Category filter bar (Duplicates vs Same-Scene Retakes vs Lookalikes)
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(SimilarityCategoryFilter.entries, key = { it.key }) { filter ->
                            val count = categoryCounts[filter] ?: 0
                            val isSelected = filter == selectedCategory
                            if (filter == SimilarityCategoryFilter.ALL || count > 0 || isSelected) {
                                Surface(
                                    onClick = { selectedCategoryName = filter.name },
                                    shape = previewCorner,
                                    color = if (isSelected) DecoGold else DecoMat,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.25.dp else 0.75.dp,
                                        color = DecoGold.copy(alpha = if (isSelected) 1f else 0.36f)
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .semantics { selected = isSelected }
                                        .testTag("similarity_cat_${filter.key}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = stringResource(filter.labelRes),
                                            style = DecoType.Control,
                                            color = if (isSelected) DecoMat else DecoInkOnGround
                                        )
                                        Text(
                                            text = count.toString(),
                                            style = DecoType.Data,
                                            color = if (isSelected) DecoMat.copy(alpha = 0.85f) else DecoGold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // One-tap Sequential Review Launch Bar
                    if (sorted.isNotEmpty() && !uiState.isIndexingSimilarity) {
                        Surface(
                            onClick = { onStartSequentialReview(sorted) },
                            shape = previewCorner,
                            color = DecoVerm,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("similarity_start_sequential_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                DecoIcon(DecoIconKind.SWIPE_CLEANUP, DecoPaperCream, iconSize = 16.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${stringResource(R.string.gallery_similarity_start_sequential)} · ${sorted.size} 组",
                                    style = DecoType.Action,
                                    color = DecoPaperCream
                                )
                                if (totalReclaimableBytes > 0L) {
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "· ${stringResource(R.string.gallery_similarity_reclaimable, formatStorageSize(totalReclaimableBytes))}",
                                        style = DecoType.Data,
                                        color = DecoPaperCream.copy(alpha = 0.88f)
                                    )
                                }
                            }
                        }
                    }
                }

                if (ignoredGroupCount > 0 && !uiState.isIndexingSimilarity) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .testTag("similarity_ignored_banner"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.gallery_similarity_ignored_banner, ignoredGroupCount),
                            style = DecoType.Meta,
                            color = DecoInkOnGround.copy(alpha = 0.72f),
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onRestoreIgnoredGroups,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("similarity_restore_ignored_button")
                        ) {
                            Text(
                                text = stringResource(R.string.gallery_similarity_restore_ignored),
                                style = DecoType.Action,
                                color = DecoGold
                            )
                        }
                    }
                }

                if (uiState.isIndexingSimilarity) {
                    val msg = uiState.similarityIndexMessage.orEmpty()
                    val progress = if (uiState.similarityIndexTotal > 0) stringResource(
                        R.string.gallery_similarity_progress, msg, uiState.similarityIndexProcessed,
                        uiState.similarityIndexTotal
                    ) else msg
                    Surface(
                        shape = previewCorner,
                        color = DecoMat,
                        border = BorderStroke(0.75.dp, DecoGold.copy(alpha = 0.42f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(progress, style = DecoType.Reading, color = DecoInkOnGround)
                            if (uiState.similarityIndexTotal > 0) {
                                LinearProgressIndicator(
                                    progress = {
                                        (uiState.similarityIndexProcessed.toFloat() / uiState.similarityIndexTotal.toFloat())
                                            .coerceIn(0f, 1f)
                                    },
                                    color = DecoGold,
                                    trackColor = DecoGold.copy(alpha = 0.16f),
                                    modifier = Modifier.fillMaxWidth().height(3.dp)
                                )
                            } else {
                                LinearProgressIndicator(
                                    color = DecoGold,
                                    trackColor = DecoGold.copy(alpha = 0.16f),
                                    modifier = Modifier.fillMaxWidth().height(3.dp)
                                )
                            }
                            TextButton(
                                onClick = onCancelIndex,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("similarity_cancel_button")
                            ) {
                                Text(stringResource(R.string.gallery_similarity_cancel), style = DecoType.Action, color = DecoGold)
                            }
                        }
                    }
                } else if (sorted.isEmpty()) {
                    Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val hasIndex = uiState.similarityGroups.isNotEmpty() || uiState.similarityScanCompleted
                        val title = when {
                            videosOnly -> R.string.gallery_similarity_videos_only
                            groups.isNotEmpty() && selectedCategory != SimilarityCategoryFilter.ALL -> R.string.gallery_similarity_no_matches
                            hasIndex && hasConditions -> R.string.gallery_similarity_no_matches
                            hasIndex -> R.string.gallery_similarity_no_groups
                            else -> R.string.gallery_similarity_not_indexed
                        }
                        Text(stringResource(title), style = DecoType.Heading, color = DecoInkOnGround)
                        if (!hasIndex && !videosOnly) {
                            Text(
                                stringResource(R.string.gallery_similarity_fingerprint_tip),
                                style = DecoType.Reading,
                                color = DecoInkOnGround.copy(alpha = 0.74f)
                            )
                        }
                        val action = when {
                            videosOnly -> R.string.gallery_show_all_media_types
                            groups.isNotEmpty() && selectedCategory != SimilarityCategoryFilter.ALL -> R.string.gallery_similarity_cat_all
                            hasIndex && hasConditions -> R.string.gallery_clear_conditions
                            hasIndex -> R.string.similarity_rebuild_index
                            else -> R.string.similarity_start_index
                        }
                        TextButton(
                            onClick = when {
                                videosOnly -> onShowPhotos
                                groups.isNotEmpty() && selectedCategory != SimilarityCategoryFilter.ALL -> {
                                    { selectedCategoryName = SimilarityCategoryFilter.ALL.name }
                                }
                                hasIndex && hasConditions -> onClearConditions
                                else -> onRebuildIndex
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag(
                                    if (hasIndex && hasConditions) "similarity_clear_conditions_button"
                                    else "similarity_rebuild_button"
                                )
                        ) {
                            Text(stringResource(action), style = DecoType.Action, color = DecoGold)
                        }
                    }
                }
            }
        }

        items(sorted, key = { it.groupId }) { group ->
            val preview = remember(group, photosById) { similarityPreviewPhotos(group, photosById) }
            val category = group.categoryKind
            val categoryColor = when (category) {
                SimilarityGroupCategory.EXACT_DUPLICATE -> DecoVermInk
                SimilarityGroupCategory.SAME_SCENE_RETAKE -> DecoGold
                SimilarityGroupCategory.VISUAL_LOOKALIKE -> DecoInkOnGround.copy(alpha = 0.78f)
            }
            val reclaimBytes = if (group.reclaimableBytes > 0L) {
                group.reclaimableBytes
            } else {
                group.totalBytes - (preview.firstOrNull()?.fileSizeBytes ?: 0L)
            }.coerceAtLeast(0L)

            Surface(
                onClick = { onOpenGroup(group) },
                color = Color.Transparent,
                shape = previewCorner,
                modifier = Modifier.fillMaxWidth().testTag("similarity_group_${group.groupId}")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth().height(114.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        preview.forEachIndexed { index, photo ->
                            Box(
                                Modifier
                                    .weight(if (index == 0) 2.25f else 1f)
                                    .fillMaxSize()
                                    .clip(previewCorner)
                                    .background(DecoGroundDeep)
                                    .testTag("similarity_preview_${group.groupId}_$index")
                            ) {
                                PhotoArtwork(
                                    photo = photo,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    showFormatBadge = false
                                )
                                if (index == 0) {
                                    Text(
                                        text = stringResource(R.string.gallery_similarity_best_badge),
                                        style = DecoType.Stamp,
                                        color = DecoGold,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(5.dp)
                                            .clip(previewCorner)
                                            .background(DecoScrimInk)
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = stringResource(similarityCategoryLabelRes(category)),
                                    style = DecoType.Stamp,
                                    color = categoryColor
                                )
                                Text(
                                    text = stringResource(R.string.similarity_group_count, group.photoCount),
                                    style = DecoType.Section,
                                    color = DecoInkOnGround
                                )
                                preview.firstOrNull()?.let {
                                    Text(
                                        text = stringResource(R.string.gallery_day_header_month_day, it.month, it.day),
                                        style = DecoType.Meta,
                                        color = DecoInkOnGround.copy(alpha = 0.74f)
                                    )
                                }
                                Text(
                                    text = if (reclaimBytes > 0L) {
                                        stringResource(R.string.gallery_similarity_reclaimable, formatStorageSize(reclaimBytes))
                                    } else {
                                        formatStorageSize(group.totalBytes)
                                    },
                                    style = DecoType.Data,
                                    color = DecoInkOnGround.copy(alpha = 0.74f)
                                )
                            }
                            if (group.bestReasonSummary.isNotBlank()) {
                                Text(
                                    text = group.bestReasonSummary,
                                    style = DecoType.Meta,
                                    color = DecoGold.copy(alpha = 0.90f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(stringResource(R.string.gallery_similarity_compare), style = DecoType.Action, color = DecoGold)
                        DecoIcon(DecoIconKind.CHEVRON_RIGHT, DecoGold, iconSize = 13.dp)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(DecoGold.copy(alpha = 0.22f)))
                }
            }
        }
    }
}
