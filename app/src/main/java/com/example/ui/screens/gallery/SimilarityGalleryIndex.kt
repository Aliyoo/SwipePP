package com.example.ui.screens.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PhotoItemEntity
import com.example.data.SimilarityGroupEntity
import com.example.ui.FlipYearUiState
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconControl
import com.example.ui.components.DecoIconKind
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.formatStorageSize
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoType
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

private enum class SimilarityOrder(val labelRes: Int) {
    RECENT(R.string.gallery_similarity_recent), SIZE(R.string.gallery_similarity_by_size)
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
    onRebuildIndex: () -> Unit,
    onCancelIndex: () -> Unit,
    onClearIndex: () -> Unit,
    ignoredGroupCount: Int = 0,
    onRestoreIgnoredGroups: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var order by rememberSaveable { mutableStateOf(SimilarityOrder.RECENT) }
    val sorted = remember(groups, photosById, order) {
        when (order) {
            SimilarityOrder.RECENT -> groups.map { group ->
                group to (group.photoIdsCsv.splitToSequence(',').mapNotNull { it.toLongOrNull() }
                    .mapNotNull { photosById[it]?.takenAtMillis }.maxOrNull() ?: 0L)
            }.sortedByDescending { it.second }.map { it.first }
            SimilarityOrder.SIZE -> groups.sortedByDescending { it.totalBytes }
        }
    }
    val listState = rememberLazyListState()
    val photoCount = remember(groups) { groups.sumOf { it.photoCount } }
    val numbers = NumberFormat.getIntegerInstance()
    LazyColumn(
        state = listState, modifier = modifier.testTag("similarity_gallery_index"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 18.dp + bottomInset),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        item(key = "similarity_status") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (groups.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.gallery_similarity_counts, numbers.format(groups.size),
                            numbers.format(photoCount)), style = DecoType.Section, color = DecoInkOnGround,
                            modifier = Modifier.weight(1f).testTag("gallery_similarity_counts"))
                        Box {
                            var showSort by remember { mutableStateOf(false) }
                            TextButton(onClick = { showSort = true }, modifier = Modifier.heightIn(min = 48.dp)
                                .testTag("gallery_similarity_sort")) {
                                Text(stringResource(order.labelRes), style = DecoType.Stamp, color = DecoGold)
                                DecoIcon(DecoIconKind.CHEVRON_DOWN, DecoGold, iconSize = 12.dp)
                            }
                            if (showSort) GalleryActionsDrawer(
                                title = stringResource(R.string.gallery_similarity_sort_title),
                                onDismiss = { showSort = false },
                                modifier = Modifier.testTag("similarity_sort_drawer")
                            ) {
                                SimilarityOrder.entries.forEach { value ->
                                    GalleryDrawerAction(text = {
                                        Text(stringResource(value.labelRes), style = DecoType.Action, color = DecoInkOnGround)
                                    }, trailingIcon = if (order == value) {
                                        { DecoIcon(DecoIconKind.CHECK, DecoGold) }
                                    } else null, onClick = { order = value; showSort = false })
                                }
                            }
                        }
                        Box {
                            var showIndexMenu by remember { mutableStateOf(false) }
                            DecoIconControl(DecoIconKind.MORE_HORIZ,
                                stringResource(R.string.gallery_similarity_index_tools), DecoGold,
                                { showIndexMenu = true }, Modifier.testTag("gallery_similarity_index_tools"))
                            if (showIndexMenu) GalleryActionsDrawer(
                                title = stringResource(R.string.gallery_similarity_index_tools),
                                onDismiss = { showIndexMenu = false },
                                modifier = Modifier.testTag("similarity_index_drawer")
                            ) {
                                if (!uiState.isIndexingSimilarity) {
                                    GalleryDrawerAction(
                                        text = { Text(stringResource(R.string.similarity_rebuild_index),
                                            style = DecoType.Action, color = DecoInkOnGround) },
                                        modifier = Modifier.testTag("similarity_rebuild_button"),
                                        onClick = { showIndexMenu = false; onRebuildIndex() })
                                    GalleryDrawerAction(
                                        text = { Text(stringResource(R.string.similarity_clear_index),
                                            style = DecoType.Action, color = DecoInkOnGround) },
                                        modifier = Modifier.testTag("similarity_clear_button"),
                                        onClick = { showIndexMenu = false; onClearIndex() })
                                    if (ignoredGroupCount > 0) {
                                        GalleryDrawerAction(
                                            text = { Text(stringResource(R.string.gallery_similarity_restore_ignored),
                                                style = DecoType.Action, color = DecoGold) },
                                            modifier = Modifier.testTag("similarity_restore_ignored_menu_button"),
                                            onClick = { showIndexMenu = false; onRestoreIgnoredGroups() })
                                    }
                                } else {
                                    GalleryDrawerAction(
                                        text = { Text(stringResource(R.string.gallery_similarity_cancel),
                                            style = DecoType.Action, color = DecoInkOnGround) },
                                        modifier = Modifier.testTag("similarity_cancel_menu_button"),
                                        onClick = { showIndexMenu = false; onCancelIndex() })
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
                    Text(progress, style = DecoType.Reading, color = DecoInkOnGround)
                    TextButton(onClick = onCancelIndex, modifier = Modifier.testTag("similarity_cancel_button")) {
                        Text(stringResource(R.string.gallery_similarity_cancel), style = DecoType.Action, color = DecoGold)
                    }
                } else if (groups.isEmpty()) {
                    Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val hasIndex = uiState.similarityGroups.isNotEmpty() || uiState.similarityScanCompleted
                        val title = when {
                            videosOnly -> R.string.gallery_similarity_videos_only
                            hasIndex && hasConditions -> R.string.gallery_similarity_no_matches
                            hasIndex -> R.string.gallery_similarity_no_groups
                            else -> R.string.gallery_similarity_not_indexed
                        }
                        Text(stringResource(title), style = DecoType.Heading, color = DecoInkOnGround)
                        if (!hasIndex && !videosOnly) {
                            Text(stringResource(R.string.similarity_empty_explanation),
                                style = DecoType.Reading, color = DecoInkOnGround.copy(alpha = 0.74f))
                        }
                        val action = when {
                            videosOnly -> R.string.gallery_show_all_media_types
                            hasIndex && hasConditions -> R.string.gallery_clear_conditions
                            hasIndex -> R.string.similarity_rebuild_index
                            else -> R.string.similarity_start_index
                        }
                        TextButton(
                            onClick = when {
                                videosOnly -> onShowPhotos
                                hasIndex && hasConditions -> onClearConditions
                                else -> onRebuildIndex
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag(if (hasIndex && hasConditions)
                                "similarity_clear_conditions_button" else "similarity_rebuild_button")
                        ) { Text(stringResource(action), style = DecoType.Action, color = DecoGold) }
                    }
                }
            }
        }
        items(sorted, key = { it.groupId }) { group ->
            val preview = remember(group, photosById) { similarityPreviewPhotos(group, photosById) }
            Surface(onClick = { onOpenGroup(group) }, color = Color.Transparent, shape = previewCorner,
                modifier = Modifier.fillMaxWidth().testTag("similarity_group_${group.groupId}")) {
                Column {
                    Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        preview.forEachIndexed { index, photo ->
                            Box(Modifier.weight(if (index == 0) 2.25f else 1f).fillMaxSize()
                                .clip(previewCorner).background(DecoGroundDeep)
                                .testTag("similarity_preview_${group.groupId}_$index")) {
                                PhotoArtwork(photo = photo, contentDescription = null, modifier = Modifier.fillMaxSize(),
                                    showFormatBadge = false)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(stringResource(R.string.similarity_group_count, group.photoCount),
                                style = DecoType.Section, color = DecoInkOnGround)
                            preview.firstOrNull()?.let {
                                Text(stringResource(R.string.gallery_day_header_month_day, it.month, it.day),
                                    style = DecoType.Meta, color = DecoInkOnGround.copy(alpha = 0.74f))
                            }
                            Text(formatStorageSize(group.totalBytes), style = DecoType.Meta,
                                color = DecoInkOnGround.copy(alpha = 0.74f))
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
