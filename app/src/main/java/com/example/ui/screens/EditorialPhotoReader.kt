package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PhotoItemEntity
import com.example.data.SimilarityGroupEntity
import com.example.ui.FlipYearUiState
import com.example.ui.LocalMediaAccessEpoch
import com.example.ui.LocalMemoryContinuityController
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.PhotoDetailLightbox
import com.example.ui.domain.LibraryDerivationEngine
import com.example.ui.screens.gallery.GallerySimilarityCompare
import com.example.ui.screens.gallery.SimilarityDraft
import com.example.ui.theme.DecoGoldOnPhoto
import com.example.ui.theme.DecoType

/** Only public library destinations opt in. Never install navigation on the overlay host. */
class EditorialNavigation(
    val chapter: (PhotoItemEntity) -> Unit,
    val footprint: (Long) -> Unit,
    val review: (String, Set<Long>) -> Unit,
    val keep: (List<PhotoItemEntity>) -> Unit,
    val move: (List<PhotoItemEntity>, PhotoItemEntity) -> Unit
)

@Composable
internal fun EditorialPhotoReader(
    photo: PhotoItemEntity,
    photos: List<PhotoItemEntity>,
    state: FlipYearUiState,
    groups: List<SimilarityGroupEntity>,
    navigation: EditorialNavigation?,
    onSettled: (Long) -> Unit,
    onDismiss: () -> Unit,
    onKeep: (PhotoItemEntity, Boolean) -> Unit,
    onTrash: (PhotoItemEntity) -> Unit,
    onToggleFavorite: (PhotoItemEntity, Boolean) -> Unit,
    onSecurePrivate: ((PhotoItemEntity) -> Unit)? = null
) {
    val epoch = LocalMediaAccessEpoch.current
    val openedAt = remember { epoch }
    val index = remember(photos, groups, state.inaccessibleMediaIds) {
        CaptionIndex(photos.filterNot { it.id in state.inaccessibleMediaIds }, groups)
    }
    var readingId by remember { mutableStateOf(photo.id) }
    val accessible = remember(state.allPhotos) { state.allPhotos.mapTo(hashSetOf()) { it.id } }
    val memory = LocalMemoryContinuityController.current?.current
    val places = remember(state.locationClusters) {
        state.locationClusters.flatMap { it.photos }.mapTo(hashSetOf()) { it.id }
    }
    var selection by remember { mutableStateOf<CaptionSet?>(null) }
    var draft by remember { mutableStateOf(SimilarityDraft()) }
    var inspect by remember { mutableStateOf<Long?>(null) }
    val fixed = selection
    val members = fixed?.ids.orEmpty().mapNotNull(index.byId::get)
    if (epoch != openedAt || photo.id !in index.byId || readingId !in index.byId ||
        (fixed != null && members.size != fixed.ids.size)) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    if (fixed != null && navigation != null) {
        val inspecting = inspect?.let(index.byId::get)
        if (inspecting != null) {
            PhotoDetailLightbox(photo = inspecting, photos = members,
                initialIndex = members.indexOf(inspecting), onDismiss = { inspect = null })
            return
        }
        val title = stringResource(R.string.caption_review_title,
            members.first().year, members.first().month, members.size)
        val matchedCategory = remember(groups, fixed.groupId) {
            fixed.groupId?.let { gid -> groups.firstOrNull { it.groupId == gid }?.categoryKind }
        }
        GallerySimilarityCompare(
            photos = members,
            representativeId = draft.baselineId ?: members.first().id,
            edges = state.similarityEdges.filter { it.groupId == fixed.groupId &&
                it.firstPhotoId in fixed.ids && it.secondPhotoId in fixed.ids },
            draft = draft, onDraftChange = { draft = it },
            onDismiss = { selection = null },
            onInspect = { inspect = it.id },
            onKeepGroup = { onDismiss(); navigation.keep(members) },
            onReviewIndividually = { onDismiss(); navigation.review(title, fixed.ids.toSet()) },
            onMove = { chosen, ids ->
                val targets = members.filter { it.id == chosen.id || it.id in ids }
                if (targets.size > 1) navigation.move(targets, chosen)
                onDismiss()
            },
            groupCategory = matchedCategory
        )
        return
    }

    val readable = remember(index) { index.byId.values.toList() }
    val start = index.byId[readingId] ?: photo
    PhotoDetailLightbox(
        photo = start, photos = readable, initialIndex = readable.indexOfFirst { it.id == start.id },
        onDismiss = onDismiss, onKeep = onKeep, onTrash = onTrash, onToggleFavorite = onToggleFavorite,
        onSecurePrivate = onSecurePrivate, livePhotoSource = readable,
        onSettledPhoto = { readingId = it; onSettled(it) },
        editorialReading = navigation != null,
        caption = if (navigation == null) null else { current ->
            val target = index.byId[current.id]
            if (target != null && target.id in accessible) {
                val set = remember(index, current.id) { index.comparison(current.id) }
                CaptionLinks(target, target.id in places && memory?.matches(target) != false, set,
                    onChapter = { onDismiss(); navigation.chapter(target) },
                    onPlace = { onDismiss(); navigation.footprint(target.id) },
                    onCompare = {
                        draft = SimilarityDraft(baselineId = target.id)
                        selection = set
                    })
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CaptionLinks(
    photo: PhotoItemEntity, hasPin: Boolean, group: CaptionSet?,
    onChapter: () -> Unit, onPlace: () -> Unit, onCompare: () -> Unit
) {
    @Composable fun link(tag: String, label: String, intent: String, click: () -> Unit) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.testTag(tag)
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .clickable(role = Role.Button, onClickLabel = intent, onClick = click)
        ) {
            Text(
                label,
                color = DecoGoldOnPhoto,
                style = DecoType.Control,
                textDecoration = TextDecoration.Underline
            )
            DecoIcon(
                kind = DecoIconKind.CHEVRON_RIGHT,
                color = DecoGoldOnPhoto.copy(alpha = 0.82f),
                iconSize = 11.dp,
                contentDescription = null
            )
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (photo.hasCaptionDay()) {
            link("caption_chapter", stringResource(R.string.caption_day, photo.month, photo.day),
                stringResource(R.string.caption_chapter), onChapter)
        }
        if (hasPin && LibraryDerivationEngine.hasValidLocation(photo)) {
            link("caption_place", photo.locationName.orEmpty(), stringResource(R.string.caption_footprint), onPlace)
        }
        if (group != null) {
            link("caption_compare", stringResource(
                if (group.groupId == null) R.string.caption_burst else R.string.caption_similar, group.ids.size),
                stringResource(R.string.gallery_similarity_compare_title), onCompare)
        }
    }
}
