package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PhotoItemEntity
import com.example.data.SubjectClusterPhotoRow
import com.example.data.SubjectKind
import com.example.ui.LocalFloatingDockInset
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconControl
import com.example.ui.components.DecoIconKind
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.PhotoDetailLightbox
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoType

internal data class SubjectAlbumUiModel(
    val clusterId: Long,
    val kind: SubjectKind,
    val kindOrdinal: Int,
    val itemCount: Int,
    val coverPhoto: PhotoItemEntity,
    val photos: List<PhotoItemEntity>
)

internal fun groupSubjectClusterPhotos(rows: List<SubjectClusterPhotoRow>): List<SubjectAlbumUiModel> {
    val personCounts = mutableMapOf<Long, Int>()
    val petCounts = mutableMapOf<Long, Int>()
    return rows.groupBy { it.clusterId }.mapNotNull { (clusterId, clusterRows) ->
        val first = clusterRows.firstOrNull() ?: return@mapNotNull null
        val kind = runCatching { SubjectKind.valueOf(first.clusterKind) }.getOrNull() ?: return@mapNotNull null
        val photos = clusterRows.map { it.photo }.distinctBy { it.id }
        if (photos.isEmpty()) return@mapNotNull null
        val ordinal = when (kind) {
            SubjectKind.PERSON -> personCounts.size + 1
            SubjectKind.PET -> petCounts.size + 1
        }
        when (kind) {
            SubjectKind.PERSON -> personCounts[clusterId] = ordinal
            SubjectKind.PET -> petCounts[clusterId] = ordinal
        }
        SubjectAlbumUiModel(
            clusterId = clusterId,
            kind = kind,
            kindOrdinal = ordinal,
            itemCount = first.clusterItemCount,
            coverPhoto = photos.firstOrNull { it.id == first.coverPhotoId } ?: photos.first(),
            photos = photos
        )
    }
}

@Composable
fun SubjectAlbumsScreen(
    rows: List<SubjectClusterPhotoRow>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val albums = remember(rows) { groupSubjectClusterPhotos(rows) }
    var selectedClusterId by rememberSaveable { mutableStateOf<Long?>(null) }
    val selectedAlbum = albums.firstOrNull { it.clusterId == selectedClusterId }
    var previewPhoto by remember { mutableStateOf<PhotoItemEntity?>(null) }

    BackHandler(enabled = selectedAlbum != null) {
        selectedClusterId = null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DecoGround)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(bottom = LocalFloatingDockInset.current)
        ) {
            SubjectAlbumsHeader(
                title = if (selectedAlbum == null) stringResource(R.string.subject_albums_title) else subjectAlbumTitle(selectedAlbum),
                subtitle = if (selectedAlbum == null) {
                    stringResource(R.string.subject_albums_subtitle, albums.size)
                } else {
                    stringResource(R.string.subject_albums_photo_count, selectedAlbum.photos.size)
                },
                onBack = {
                    if (selectedAlbum != null) selectedClusterId = null else onBack()
                }
            )

            when {
                albums.isEmpty() -> SubjectAlbumsEmptyState()
                selectedAlbum == null -> SubjectAlbumOverview(
                    albums = albums,
                    onOpenAlbum = { selectedClusterId = it.clusterId }
                )
                else -> SubjectAlbumDetail(
                    album = selectedAlbum,
                    onOpenPhoto = { previewPhoto = it }
                )
            }
        }
    }

    previewPhoto?.let { photo ->
        val photos = selectedAlbum?.photos.orEmpty()
        val current = photos.firstOrNull { it.id == photo.id }
        if (current == null) {
            previewPhoto = null
        } else {
            PhotoDetailLightbox(
                photo = current,
                photos = photos,
                initialIndex = photos.indexOfFirst { it.id == current.id }.coerceAtLeast(0),
                onDismiss = { previewPhoto = null }
            )
        }
    }
}

@Composable
private fun subjectAlbumTitle(album: SubjectAlbumUiModel): String = when (album.kind) {
    SubjectKind.PERSON -> stringResource(R.string.subject_albums_person_label, album.kindOrdinal)
    SubjectKind.PET -> stringResource(R.string.subject_albums_pet_label, album.kindOrdinal)
}

@Composable
private fun SubjectAlbumsHeader(title: String, subtitle: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DecoIconControl(
            kind = DecoIconKind.ARROW_BACK,
            contentDescription = stringResource(R.string.action_back),
            tint = DecoInkOnGround,
            onClick = onBack,
            modifier = Modifier.testTag("subject_albums_back_button")
        )
        Column(Modifier.weight(1f)) {
            Text(title, style = DecoType.Heading, color = DecoInkOnGround)
            Text(subtitle, style = DecoType.Meta, color = DecoInkOnGround.copy(alpha = 0.68f))
        }
        DecoIcon(kind = DecoIconKind.ALBUM, color = DecoGold)
    }
}

@Composable
private fun SubjectAlbumOverview(
    albums: List<SubjectAlbumUiModel>,
    onOpenAlbum: (SubjectAlbumUiModel) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().testTag("subject_albums_overview_grid")
    ) {
        items(albums, key = { it.clusterId }) { album ->
            Surface(
                shape = RoundedCornerShape(3.dp),
                color = DecoMat.copy(alpha = 0.66f),
                border = androidx.compose.foundation.BorderStroke(1.dp, DecoGold.copy(alpha = 0.42f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(3.dp))
                    .clickable { onOpenAlbum(album) }
                    .testTag("subject_album_card_${album.clusterId}")
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .background(DecoGroundDeep)
                    ) {
                        PhotoArtwork(
                            photo = album.coverPhoto,
                            contentDescription = subjectAlbumTitle(album),
                            modifier = Modifier.fillMaxSize(),
                            showVideoBadge = true,
                            showFormatBadge = false
                        )
                        Surface(
                            color = DecoMat.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(2.dp),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(7.dp)
                        ) {
                            Text(
                                text = if (album.kind == SubjectKind.PERSON) {
                                    stringResource(R.string.subject_albums_kind_person)
                                } else {
                                    stringResource(R.string.subject_albums_kind_pet)
                                },
                                style = DecoType.Meta,
                                color = DecoGold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(subjectAlbumTitle(album), style = DecoType.Action, color = DecoInkOnGround)
                        Text(
                            stringResource(R.string.subject_albums_photo_count, album.itemCount),
                            style = DecoType.Meta,
                            color = DecoInkOnGround.copy(alpha = 0.66f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectAlbumDetail(
    album: SubjectAlbumUiModel,
    onOpenPhoto: (PhotoItemEntity) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxSize().testTag("subject_album_detail_grid")
    ) {
        items(album.photos, key = { it.id }) { photo ->
            Box(
                modifier = Modifier
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(3.dp))
                    .background(DecoGroundDeep)
                    .clickable { onOpenPhoto(photo) }
                    .testTag("subject_album_photo_${photo.id}")
            ) {
                PhotoArtwork(
                    photo = photo,
                    contentDescription = photo.caption,
                    modifier = Modifier.fillMaxSize(),
                    showVideoBadge = true,
                    showFormatBadge = false
                )
            }
        }
    }
}

@Composable
private fun SubjectAlbumsEmptyState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DecoIcon(kind = DecoIconKind.ALBUM, color = DecoGold, iconSize = 38.dp)
        Text(
            stringResource(R.string.subject_albums_empty_title),
            style = DecoType.Heading,
            color = DecoInkOnGround,
            textAlign = TextAlign.Center
        )
        Text(
            stringResource(R.string.subject_albums_empty_body),
            style = DecoType.Reading,
            color = DecoInkOnGround.copy(alpha = 0.68f),
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("subject_albums_empty_body")
        )
    }
}
