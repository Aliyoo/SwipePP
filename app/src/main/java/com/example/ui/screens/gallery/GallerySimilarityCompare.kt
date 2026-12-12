package com.example.ui.screens.gallery

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.SimilarityEdgeEntity
import com.example.ui.components.DecoBottomDrawer
import com.example.ui.components.DecoSheetHeading
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.formatShortTime
import com.example.ui.components.formatStorageSize
import com.example.ui.domain.defaultSimilarityCleanupTargets
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoScrimInk
import com.example.ui.theme.DecoType

internal data class SimilarityDraft(
    val baselineId: Long? = null,
    val comparisonId: Long? = null,
    val overrides: Map<Long, Boolean> = emptyMap()
)

internal fun similarityComparisonTargets(
    photoIds: List<Long>,
    baselineId: Long,
    edges: List<SimilarityEdgeEntity>,
    protectedIds: Set<Long>,
    overrides: Map<Long, Boolean>
): Set<Long> {
    val defaults = defaultSimilarityCleanupTargets(photoIds, baselineId, edges, protectedIds)
    return photoIds.filterTo(linkedSetOf()) { id ->
        id != baselineId && id !in protectedIds && (overrides[id] ?: (id in defaults))
    }
}

private val compareCorner = RoundedCornerShape(3.dp)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GallerySimilarityCompare(
    photos: List<PhotoItemEntity>,
    representativeId: Long,
    edges: List<SimilarityEdgeEntity>,
    draft: SimilarityDraft,
    onDraftChange: (SimilarityDraft) -> Unit,
    onDismiss: () -> Unit,
    onInspect: (PhotoItemEntity) -> Unit,
    onKeepGroup: () -> Unit,
    onIgnoreGroup: (() -> Unit)? = null,
    onReviewIndividually: () -> Unit,
    onMove: (PhotoItemEntity, Set<Long>) -> Unit
) {
    val baseline = photos.firstOrNull { it.id == draft.baselineId }
        ?: photos.firstOrNull { it.id == representativeId } ?: photos.first()
    val protectedIds = remember(photos) {
        photos.filter { it.isFavorite || it.photoStatus == PhotoStatus.KEPT }.mapTo(hashSetOf()) { it.id }
    }
    val targetIds = remember(photos, baseline.id, edges, protectedIds, draft.overrides) {
        similarityComparisonTargets(photos.map { it.id }, baseline.id, edges, protectedIds, draft.overrides)
    }
    val candidate = photos.firstOrNull { it.id == draft.comparisonId && it.id != baseline.id }
        ?: photos.firstOrNull { it.id in targetIds } ?: photos.first { it.id != baseline.id }
    val selectedSize = remember(photos, targetIds) {
        photos.filter { it.id in targetIds }.sumOf { it.fileSizeBytes }
    }
    val candidateProtected = candidate.id in protectedIds
    val candidateTargeted = candidate.id in targetIds
    val candidateLabel = when {
        candidateProtected -> R.string.gallery_similarity_protected
        candidateTargeted -> R.string.gallery_similarity_to_move
        else -> R.string.gallery_similarity_stays
    }
    val stacked = LocalDensity.current.fontScale >= 1.3f
    DecoBottomDrawer(
        onDismiss = onDismiss,
        modifier = Modifier.testTag("gallery_similarity_compare_sheet")
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                DecoSheetHeading(stringResource(R.string.gallery_similarity_compare_title), DecoInkOnGround, onDismiss)
                Text(stringResource(R.string.similarity_group_count, photos.size),
                    style = DecoType.Meta, color = DecoInkOnGround.copy(alpha = 0.74f))
            }

            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    CompareArtwork(baseline, stringResource(R.string.gallery_similarity_baseline),
                        { onInspect(baseline) }, Modifier.weight(1f).testTag("similar_inspect_selected_button"), true)
                    CompareArtwork(candidate, stringResource(candidateLabel),
                        { onInspect(candidate) }, Modifier.weight(1f).testTag("similarity_compare_candidate"))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        onDraftChange(SimilarityDraft(baselineId = candidate.id, comparisonId = baseline.id))
                    }, modifier = Modifier.heightIn(min = 48.dp).testTag("similarity_make_baseline")) {
                        Text(stringResource(R.string.gallery_similarity_make_baseline), style = DecoType.Control, color = DecoGold)
                    }
                    if (!candidateProtected) {
                        TextButton(onClick = {
                            onDraftChange(draft.copy(comparisonId = candidate.id,
                                overrides = draft.overrides + (candidate.id to !candidateTargeted)))
                        }, modifier = Modifier.heightIn(min = 48.dp).testTag("similarity_toggle_target")) {
                            Text(stringResource(if (candidateTargeted) R.string.gallery_similarity_unmark
                                else R.string.gallery_similarity_mark), style = DecoType.Control,
                                color = DecoInkOnGround)
                        }
                    }
                }
                Text(stringResource(R.string.gallery_similarity_choose_comparison), style = DecoType.Section, color = DecoInkOnGround)
                LazyRow(contentPadding = PaddingValues(end = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(photos, key = { _, photo -> photo.id }) { index, photo ->
                        val isBaseline = photo.id == baseline.id
                        val compared = photo.id == candidate.id
                        val icon = when {
                            isBaseline -> DecoIconKind.CHECK
                            photo.id in protectedIds -> DecoIconKind.LOCK
                            photo.id in targetIds -> DecoIconKind.MINUS
                            else -> null
                        }
                        val state = when {
                            isBaseline -> R.string.gallery_similarity_baseline
                            photo.id in protectedIds -> R.string.gallery_similarity_protected
                            photo.id in targetIds -> R.string.gallery_similarity_to_move
                            else -> R.string.gallery_similarity_stays
                        }
                        Surface(
                            onClick = {
                                if (isBaseline) onInspect(photo)
                                else onDraftChange(draft.copy(comparisonId = photo.id))
                            },
                            shape = compareCorner, color = DecoGroundDeep,
                            border = BorderStroke(if (compared || isBaseline) 1.5.dp else 0.5.dp,
                                DecoGold.copy(alpha = if (compared || isBaseline) 0.9f else 0.3f)),
                            modifier = Modifier.width(74.dp).height(66.dp)
                                .semantics { selected = compared || isBaseline }.testTag("similar_photo_$index")
                        ) {
                            Box(Modifier.padding(2.dp)) {
                                PhotoArtwork(photo, stringResource(R.string.gallery_similarity_thumbnail,
                                    index + 1, stringResource(state)), Modifier.fillMaxSize())
                                if (icon != null) {
                                    Box(Modifier.align(Alignment.TopEnd).padding(4.dp).clip(compareCorner)
                                        .background(DecoScrimInk).padding(3.dp)) {
                                        DecoIcon(icon, if (isBaseline) DecoGold else DecoPaperCream, iconSize = 12.dp)
                                    }
                                }
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    DecoIcon(DecoIconKind.LOCK, DecoGold, iconSize = 15.dp)
                    Text(stringResource(R.string.gallery_similarity_protected_count, protectedIds.size), style = DecoType.Meta,
                        color = DecoInkOnGround.copy(alpha = 0.76f))
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(onClick = onReviewIndividually, modifier = Modifier.heightIn(min = 48.dp)
                        .testTag("similarity_open_cleanup_button")) {
                        DecoIcon(DecoIconKind.SWIPE_CLEANUP, DecoGold, iconSize = 16.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.similarity_review_individually), style = DecoType.Control, color = DecoGold)
                    }
                    if (onIgnoreGroup != null) {
                        TextButton(onClick = onIgnoreGroup, modifier = Modifier.heightIn(min = 48.dp)
                            .testTag("similarity_ignore_group_button")) {
                            Text(
                                stringResource(R.string.gallery_similarity_ignore_group),
                                style = DecoType.Control,
                                color = DecoInkOnGround.copy(alpha = 0.72f)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.75.dp, color = DecoGold.copy(alpha = 0.26f))
            Column(Modifier.fillMaxWidth().background(DecoMat).padding(horizontal = 20.dp)
                .padding(top = 10.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.gallery_similarity_kept_count, photos.size - targetIds.size),
                        style = DecoType.Meta, color = DecoInkOnGround)
                    Text(stringResource(R.string.gallery_similarity_selected_count, targetIds.size),
                        style = DecoType.Meta, color = DecoInkOnGround)
                    if (targetIds.isNotEmpty()) {
                        Text(formatStorageSize(selectedSize), style = DecoType.Meta, color = DecoInkOnGround.copy(alpha = 0.75f))
                    }
                }
                if (targetIds.isEmpty()) {
                    Text(stringResource(R.string.gallery_similarity_no_targets_hint),
                        style = DecoType.Meta, color = DecoInkOnGround.copy(alpha = 0.76f))
                }
                BoxWithConstraints {
                    if (stacked || maxWidth < 306.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MoveSimilarityButton(targetIds.size, { onMove(baseline, targetIds) }, Modifier.fillMaxWidth())
                            KeepSimilarityGroupButton(onKeepGroup, Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            KeepSimilarityGroupButton(onKeepGroup, Modifier.weight(0.86f))
                            MoveSimilarityButton(targetIds.size, { onMove(baseline, targetIds) }, Modifier.weight(1.42f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareArtwork(
    photo: PhotoItemEntity, label: String, onInspect: () -> Unit, modifier: Modifier, baseline: Boolean = false
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(onClick = onInspect, shape = compareCorner, color = DecoGroundDeep,
            border = BorderStroke(if (baseline) 1.5.dp else 0.8.dp, DecoGold.copy(alpha = if (baseline) 0.85f else 0.35f)),
            modifier = Modifier.fillMaxWidth().height(207.dp)) {
            Box(Modifier.padding(2.dp)) {
                PhotoArtwork(photo, stringResource(R.string.gallery_similarity_inspect, label), Modifier.fillMaxSize())
                Text(label, style = DecoType.Stamp, color = if (baseline) DecoGold else DecoPaperCream,
                    modifier = Modifier.align(Alignment.TopStart).padding(5.dp).clip(compareCorner)
                        .background(DecoScrimInk).padding(horizontal = 6.dp, vertical = 4.dp))
            }
        }
        if (photo.takenAtMillis > 0) {
            Text(remember(photo.takenAtMillis) { formatShortTime(photo.takenAtMillis) },
                style = DecoType.Data, color = DecoInkOnGround.copy(alpha = 0.75f))
        }
    }
}

@Composable
private fun KeepSimilarityGroupButton(onClick: () -> Unit, modifier: Modifier) {
    Surface(onClick = onClick, shape = compareCorner, color = Color.Transparent,
        border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.38f)),
        modifier = modifier.heightIn(min = 48.dp).testTag("similarity_keep_group_button")) {
        Box(Modifier.padding(horizontal = 8.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.similarity_keep_group), style = DecoType.Control, color = DecoInkOnGround)
        }
    }
}

@Composable
private fun MoveSimilarityButton(count: Int, onClick: () -> Unit, modifier: Modifier) {
    Surface(onClick = onClick, enabled = count > 0, shape = compareCorner,
        color = if (count > 0) DecoGold else DecoInkOnGround.copy(alpha = 0.10f),
        modifier = modifier.heightIn(min = 48.dp).testTag("confirm_similar_selection_button")) {
        Box(Modifier.padding(horizontal = 8.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
            Text(if (count > 0) stringResource(R.string.gallery_similarity_move_count, count)
                else stringResource(R.string.gallery_similarity_no_moves),
                style = DecoType.Control, color = if (count > 0) DecoMat else DecoInkOnGround)
        }
    }
}
