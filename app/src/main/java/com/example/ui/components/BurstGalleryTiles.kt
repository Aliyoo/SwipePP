package com.example.ui.components

import com.example.ui.theme.MotionTokens
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.MonthStampEntity
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.ui.GalleryEntry
import kotlinx.coroutines.launch
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.LocalFlipYearPalette
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.monoNumericDataAnnotatedString

/** Shared by photo tiles and the blank frames that complete a contact-sheet row. */
internal const val GALLERY_TILE_ASPECT = 0.86f

/*
 * 印样网格的格子：单张、连拍叠片、展开的连拍托盘、帧卡和月份题头。从 BurstGalleryGrid.kt 拆出。
 */

@androidx.compose.runtime.Immutable
internal data class TileAccessibilityStrings(
    val photosLabel: String,
    val videosLabel: String,
    val noCaptionLabel: String,
    val selectHint: String,
    val openHint: String,
    val keptLabel: String,
    val favoriteLabel: String,
    val locationHintFormat: String,
    val tileCdFormat: String
)

internal val LocalTileAccessibilityStrings =
    androidx.compose.runtime.staticCompositionLocalOf<TileAccessibilityStrings?> { null }

@Composable
internal fun rememberTileAccessibilityStrings(): TileAccessibilityStrings {
    val res = androidx.compose.ui.platform.LocalContext.current.resources
    return remember(res) {
        TileAccessibilityStrings(
            photosLabel = res.getString(R.string.media_filter_photos),
            videosLabel = res.getString(R.string.media_filter_videos),
            noCaptionLabel = res.getString(R.string.gallery_media_no_caption),
            selectHint = res.getString(R.string.gallery_media_select_hint),
            openHint = res.getString(R.string.gallery_media_open_hint),
            keptLabel = res.getString(R.string.gallery_status_kept),
            favoriteLabel = res.getString(R.string.action_favorite),
            locationHintFormat = res.getString(R.string.gallery_media_location_hint),
            tileCdFormat = res.getString(R.string.gallery_media_tile_cd)
        )
    }
}

@Composable
internal fun GalleryEntryGridCell(
    entry: GalleryEntry,
    thumbSizePx: Int,
    expandedBurstIds: Set<String>,
    isSelectionMode: Boolean,
    selectedPhotoIds: Set<Long>,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    onToggleBurst: (String) -> Unit,
    onSelectBestInBurst: (groupId: String, photoId: Long) -> Unit,
    onKeepBestInBurst: (GalleryEntry.Burst, PhotoItemEntity) -> Unit,
    onTrashSinglePhoto: (PhotoItemEntity) -> Unit,
    onPhotoClick: (PhotoItemEntity) -> Unit,
    onToggleSelectPhotos: (List<PhotoItemEntity>) -> Unit,
    onLongPressSelectPhotos: (List<PhotoItemEntity>) -> Unit
) {
    when (entry) {
        is GalleryEntry.Single -> {
            val isSelected = isSelectionMode && (entry.photo.id in selectedPhotoIds)
            SingleGalleryTile(
                photo = entry.photo,
                thumbSizePx = thumbSizePx,
                isSelectionMode = isSelectionMode,
                isSelected = isSelected,
                onClick = {
                    if (isSelectionMode) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleSelectPhotos(listOf(entry.photo))
                    } else {
                        onPhotoClick(entry.photo)
                    }
                },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPressSelectPhotos(listOf(entry.photo))
                },
                modifier = Modifier.testTag("gallery_single_${entry.photo.id}")
            )
        }

        is GalleryEntry.Burst -> {
            val isExpanded = entry.groupId in expandedBurstIds
            AnimatedBurstGalleryItem(
                burst = entry,
                thumbSizePx = thumbSizePx,
                isExpanded = isExpanded,
                isSelectionMode = isSelectionMode,
                selectedPhotoIds = selectedPhotoIds,
                onToggleExpand = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleBurst(entry.groupId)
                },
                onSelectBest = { photo ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectBestInBurst(entry.groupId, photo.id)
                },
                onKeepBest = { chosen ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onKeepBestInBurst(entry, chosen)
                },
                onTrashPhoto = { photo ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onTrashSinglePhoto(photo)
                },
                onPhotoClick = onPhotoClick,
                onToggleSelectPhotos = { photos ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleSelectPhotos(photos)
                },
                onLongPressSelectPhotos = { photos ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPressSelectPhotos(photos)
                },
                modifier = Modifier.testTag("gallery_burst_${entry.groupId}")
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SingleGalleryTile(
    photo: PhotoItemEntity,
    thumbSizePx: Int,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Only allocate a RenderNode graphicsLayer when actually scaled down in selection mode
    val selectionScaleModifier = if (isSelected) {
        Modifier.graphicsLayer {
            scaleX = 0.92f
            scaleY = 0.92f
        }
    } else {
        Modifier
    }

    val tileStrings = LocalTileAccessibilityStrings.current ?: rememberTileAccessibilityStrings()
    val tileDescription = remember(
        tileStrings,
        photo.isVideo,
        photo.year,
        photo.month,
        photo.day,
        photo.caption,
        photo.locationName,
        isSelectionMode
    ) {
        val mediaTypeLabel = if (photo.isVideo) tileStrings.videosLabel else tileStrings.photosLabel
        val caption = photo.caption?.takeIf { it.isNotBlank() } ?: tileStrings.noCaptionLabel
        val locationHint = photo.locationName?.takeIf { it.isNotBlank() }
            ?.let { String.format(tileStrings.locationHintFormat, it) }.orEmpty()
        val actionHint = if (isSelectionMode) tileStrings.selectHint else tileStrings.openHint
        String.format(
            tileStrings.tileCdFormat,
            mediaTypeLabel,
            photo.year,
            photo.month,
            photo.day,
            caption,
            locationHint,
            actionHint
        )
    }
    val deco = LocalFlipYearPalette.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(GALLERY_TILE_ASPECT)
            .then(selectionScaleModifier)
            .clip(TileShape)
            .background(deco.decoMat)
            .border(
                width = if (isSelected) 2.5.dp else 1.dp,
                color = if (isSelected) deco.decoGold else deco.decoGold.copy(alpha = 0.45f),
                shape = TileShape
            )
            .photoTransitionSource(photo.id)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .semantics { contentDescription = tileDescription }
    ) {
        PhotoArtwork(
            photo = photo,
            contentDescription = null,
            showVideoBadge = false,
            downsampleTier = ImageDownsampleTier.GRID_THUMB,
            targetSizePx = thumbSizePx,
            modifier = Modifier.fillMaxSize()
        )

        // 深墨视频小签（压照片暗部 + 纸黄字，deco-app.html 画廊屏视频签）
        if (photo.isVideo) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(SequencePillBg)
                    .border(0.75.dp, DecoBadgeBorder, RoundedCornerShape(2.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                DecoIcon(
                    kind = DecoIconKind.VIDEOCAM,
                    color = DecoPaperCream,
                    iconSize = 11.dp
                )
                Text(
                    text = tileStrings.videosLabel,
                    fontSize = 12.sp,
                    fontFamily = DecoDisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = DecoPaperCream
                )
            }
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(deco.decoGold.copy(alpha = 0.16f))
            )
        }

        if (isSelectionMode) {
            SelectionCheckIndicator(
                isSelected = isSelected,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            )
        } else if (photo.photoStatus == PhotoStatus.KEPT) {
            // 已保留 = 金印章（金底 + 内衬字）
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(deco.decoGold),
                contentAlignment = Alignment.Center
            ) {
                DecoIcon(
                    kind = DecoIconKind.CHECK_CIRCLE,
                    color = deco.decoMat,
                    iconSize = 13.dp,
                    contentDescription = tileStrings.keptLabel
                )
            }
        }

        if (photo.isFavorite) {
            // 珍藏 = 安静的金色印记；朱红只保留给移走/删除。
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(deco.decoGold),
                contentAlignment = Alignment.Center
            ) {
                DecoIcon(
                    kind = DecoIconKind.STAR,
                    color = deco.decoMat,
                    selected = true,
                    iconSize = 12.dp,
                    contentDescription = tileStrings.favoriteLabel
                )
            }
        }
    }
}

@Composable
internal fun SelectionCheckIndicator(
    isSelected: Boolean,
    partialCountText: String? = null,
    modifier: Modifier = Modifier
) {
    when {
        isSelected -> {
            Box(
                modifier = modifier
                    .size(23.dp)
                    .clip(CircleShape)
                    .background(LocalFlipYearPalette.current.decoGold)
                    .border(1.8.dp, UnselectedCheckBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                DecoIcon(
                    kind = DecoIconKind.CHECK,
                    color = LocalFlipYearPalette.current.decoMat,
                    iconSize = 14.dp,
                    contentDescription = stringResource(R.string.gallery_selected_cd)
                )
            }
        }

        partialCountText != null -> {
            Box(
                modifier = modifier
                    .clip(PillShape)
                    .background(LocalFlipYearPalette.current.decoGold)
                    .border(1.5.dp, UnselectedCheckBorder, PillShape)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = partialCountText,
                    fontFamily = DecoDataFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 0.8.sp,
                    color = LocalFlipYearPalette.current.decoMat
                )
            }
        }

        else -> {
            Box(
                modifier = modifier
                    .size(23.dp)
                    .clip(CircleShape)
                    .background(UnselectedCheckBg)
                    .border(1.8.dp, UnselectedCheckBorder, CircleShape)
            )
        }
    }
}

@Composable
internal fun AnimatedBurstGalleryItem(
    burst: GalleryEntry.Burst,
    thumbSizePx: Int,
    isExpanded: Boolean,
    isSelectionMode: Boolean,
    selectedPhotoIds: Set<Long>,
    onToggleExpand: () -> Unit,
    onSelectBest: (PhotoItemEntity) -> Unit,
    onKeepBest: (PhotoItemEntity) -> Unit,
    onTrashPhoto: (PhotoItemEntity) -> Unit,
    onPhotoClick: (PhotoItemEntity) -> Unit,
    onToggleSelectPhotos: (List<PhotoItemEntity>) -> Unit,
    onLongPressSelectPhotos: (List<PhotoItemEntity>) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isExpanded) {
        CollapsedBurstStackTile(
            burst = burst,
            thumbSizePx = thumbSizePx,
            isSelectionMode = isSelectionMode,
            selectedPhotoIds = selectedPhotoIds,
            onClick = {
                if (isSelectionMode) {
                    onToggleSelectPhotos(burst.photos)
                } else {
                    onToggleExpand()
                }
            },
            onLongClick = {
                onLongPressSelectPhotos(burst.photos)
            },
            modifier = modifier
        )
    } else {
        ExpandedBurstStackTray(
            burst = burst,
            isSelectionMode = isSelectionMode,
            selectedPhotoIds = selectedPhotoIds,
            onCollapse = onToggleExpand,
            onSelectBest = onSelectBest,
            onKeepBest = onKeepBest,
            onTrashPhoto = onTrashPhoto,
            onPhotoClick = onPhotoClick,
            onToggleSelectPhoto = { photo -> onToggleSelectPhotos(listOf(photo)) },
            onLongPressSelectPhoto = { photo -> onLongPressSelectPhotos(listOf(photo)) },
            modifier = modifier
        )
    }
}

/**
 * High-FPS 3D Stacked Deck representation of a collapsed burst group in the gallery grid.
 * Draws the fanned peeking gallery-print edges in a single GPU-cheap `drawBehind` pass
 * (zero extra image decodes, zero offscreen layers, zero per-tile hardware shadows) while
 * rendering the crisp best-shot cover print on top.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CollapsedBurstStackTile(
    burst: GalleryEntry.Burst,
    thumbSizePx: Int,
    isSelectionMode: Boolean,
    selectedPhotoIds: Set<Long>,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedCount = if (!isSelectionMode) {
        0
    } else {
        burst.photos.count { it.id in selectedPhotoIds }
    }
    val allSelected = isSelectionMode && selectedCount == burst.photos.size && burst.photos.isNotEmpty()
    val anySelected = selectedCount > 0
    val hasThreePlus = burst.photos.size >= 3

    val selectionScaleModifier = if (anySelected) {
        Modifier.graphicsLayer {
            scaleX = 0.93f
            scaleY = 0.93f
        }
    } else {
        Modifier
    }

    val isDark = LocalIsDarkTheme.current
    val deco = LocalFlipYearPalette.current
    // 画报纸叠：纸面层色取内衬/地面系，纸边描弱金线
    val backCardDeepFill = if (isDark) Color(0xFF0F241F) else Color(0xFFDCD8CC)
    val backCardMidFill = if (isDark) Color(0xFF1B382F) else Color(0xFFE8E4D8)
    val backCardShadowTint = if (isDark) Color(0x45000000) else Color(0x1612141B)
    val frontCardShadowTint = if (isDark) Color(0x58000000) else Color(0x1C12141B)
    val backCardRimBorder = deco.decoGold.copy(alpha = 0.45f)
    val frontIdleBorder = deco.decoGold.copy(alpha = 0.60f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(GALLERY_TILE_ASPECT)
            .then(selectionScaleModifier)
            .drawBehind {
                val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                val rimStroke = Stroke(width = 1.6.dp.toPx())
                val padX3 = 6.dp.toPx()
                val padX2 = 3.5.dp.toPx()
                val topFront = 8.dp.toPx()

                // 3rd Layer: Deepest fanned gallery-print edge (drawn directly on canvas)
                if (hasThreePlus) {
                    val cardW3 = size.width - padX3 * 2f
                    val cardH3 = size.height - 10.dp.toPx()
                    val left3 = padX3 + 3.dp.toPx()
                    val top3 = 0.5.dp.toPx()
                    withTransform({
                        rotate(
                            degrees = 4.6f,
                            pivot = Offset(left3 + cardW3 * 0.5f, top3 + cardH3 * 0.55f)
                        )
                    }) {
                        drawRoundRect(
                            color = backCardShadowTint,
                            topLeft = Offset(left3, top3 + 1.5.dp.toPx()),
                            size = Size(cardW3, cardH3),
                            cornerRadius = corner
                        )
                        drawRoundRect(
                            color = backCardDeepFill,
                            topLeft = Offset(left3, top3),
                            size = Size(cardW3, cardH3),
                            cornerRadius = corner
                        )
                        drawRoundRect(
                            color = backCardRimBorder,
                            topLeft = Offset(left3, top3),
                            size = Size(cardW3, cardH3),
                            cornerRadius = corner,
                            style = rimStroke
                        )
                    }
                }

                // 2nd Layer: Mid fanned gallery-print edge
                val cardW2 = size.width - padX2 * 2f
                val cardH2 = size.height - 9.dp.toPx()
                val left2 = padX2 - 2.5.dp.toPx()
                val top2 = 3.dp.toPx()
                withTransform({
                    rotate(
                        degrees = -4.8f,
                        pivot = Offset(left2 + cardW2 * 0.5f, top2 + cardH2 * 0.55f)
                    )
                }) {
                    drawRoundRect(
                        color = backCardShadowTint,
                        topLeft = Offset(left2, top2 + 1.5.dp.toPx()),
                        size = Size(cardW2, cardH2),
                        cornerRadius = corner
                    )
                    drawRoundRect(
                        color = backCardMidFill,
                        topLeft = Offset(left2, top2),
                        size = Size(cardW2, cardH2),
                        cornerRadius = corner
                    )
                    drawRoundRect(
                        color = backCardRimBorder,
                        topLeft = Offset(left2, top2),
                        size = Size(cardW2, cardH2),
                        cornerRadius = corner,
                        style = rimStroke
                    )
                }

                // Soft grounded shadow halo behind front print (zero RenderNode elevation cost)
                drawRoundRect(
                    color = frontCardShadowTint,
                    topLeft = Offset(1.dp.toPx(), topFront + 2.5.dp.toPx()),
                    size = Size(size.width - 2.dp.toPx(), size.height - topFront),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                )
            }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("burst_collapsed_tile_${burst.groupId}")
    ) {
        // Front Top Card (Gallery Print Cover with Deco Gold Rim or Vermilion Selection Rim)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 8.dp)
                .clip(TileShape)
                .background(deco.decoMat)
                .border(
                    width = if (anySelected) 2.5.dp else 1.8.dp,
                    color = if (anySelected) deco.decoGold else frontIdleBorder,
                    shape = TileShape
                )
        ) {
            val representativePhoto = burst.representativePhoto
            PhotoArtwork(
                photo = representativePhoto,
                contentDescription = stringResource(R.string.burst_group_collapsed_cd, burst.photos.size),
                showVideoBadge = false,
                downsampleTier = ImageDownsampleTier.GRID_THUMB,
                targetSizePx = thumbSizePx,
                modifier = Modifier.fillMaxSize()
            )

            if (anySelected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(deco.decoGold.copy(alpha = 0.16f))
                )
            }

            // Bottom subtle gallery vignette for badge legibility (hoisted static Brush)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .align(Alignment.BottomCenter)
                    .background(BurstBottomScrimBrush)
            )

            // Top-Right: Selection Check Badge in multi-select mode, else Best Shot Gold Seal
            if (isSelectionMode) {
                SelectionCheckIndicator(
                    isSelected = allSelected,
                    partialCountText = if (anySelected && !allSelected) "$selectedCount/${burst.photos.size}" else null,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(19.dp)
                        .clip(CircleShape)
                        .background(deco.decoGold),
                    contentAlignment = Alignment.Center
                ) {
                    DecoIcon(
                        kind = DecoIconKind.STAR,
                        color = deco.decoMat,
                        selected = true,
                        iconSize = 12.dp,
                        contentDescription = stringResource(if (representativePhoto.isFavorite) R.string.burst_favorite_representative else R.string.burst_best_stack)
                    )
                }
            }

            // Bottom cue: 深墨连拍小签（金线金文，压照片暗部）+ 展开/选组提示
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 5.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(2.dp))
                        .background(SequencePillBg)
                        .border(0.75.dp, deco.decoGold.copy(alpha = 0.68f), RoundedCornerShape(2.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    DecoIcon(
                        kind = DecoIconKind.BURST,
                        color = deco.decoGold,
                        iconSize = 11.dp
                    )
                    Text(
                        text = stringResource(R.string.burst_count_short, burst.photos.size),
                        fontSize = 12.sp,
                        fontFamily = DecoDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = deco.decoGold
                    )
                }
                if (isSelectionMode) {
                    Text(
                        text = stringResource(if (allSelected) R.string.burst_selected_group else R.string.burst_select_group),
                        fontSize = 12.sp,
                        fontFamily = DecoDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = DecoPaperCream
                    )
                } else {
                    DecoIcon(
                        kind = DecoIconKind.CHEVRON_DOWN,
                        color = DecoPaperCream,
                        iconSize = 14.dp,
                        contentDescription = stringResource(R.string.burst_expand)
                    )
                }
            }
        }
    }
}

/**
 * Full-width inline Expanded Burst Tray optimized for zero-jank vertical & horizontal scrolling.
 */
@Composable
internal fun ExpandedBurstStackTray(
    burst: GalleryEntry.Burst,
    isSelectionMode: Boolean,
    selectedPhotoIds: Set<Long>,
    onCollapse: () -> Unit,
    onSelectBest: (PhotoItemEntity) -> Unit,
    onKeepBest: (PhotoItemEntity) -> Unit,
    onTrashPhoto: (PhotoItemEntity) -> Unit,
    onPhotoClick: (PhotoItemEntity) -> Unit,
    onToggleSelectPhoto: (PhotoItemEntity) -> Unit,
    onLongPressSelectPhoto: (PhotoItemEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val firstTimestamp = remember(burst.photos) { burst.photos.minOf { it.takenAtMillis } }
    val headerSubtitle = stringResource(
        R.string.burst_tray_subtitle,
        formatPhotoDateTime(firstTimestamp),
        burst.spanSeconds,
        formatStorageSize(burst.totalBytes)
    )
    val keepBestLabel = stringResource(
        R.string.burst_keep_best_label,
        burst.photos.size - 1,
        formatStorageSize(burst.nonBestBytes)
    )

    // 画片纸托盘：mat 纸面 + 1dp 金细线（替代旧玻璃拟态 FrostedGlassCard 的冷白霜面与高光描边，
    // 与灯箱底栏/选择 Sheet 同语法）；滚动列表项内保持零模糊、低阴影
    Surface(
        shape = TrayShape,
        color = LocalFlipYearPalette.current.decoMat,
        border = BorderStroke(1.dp, LocalFlipYearPalette.current.decoGold.copy(alpha = 0.6f)),
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("burst_expanded_tray_${burst.groupId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Row: Burst Group Indicator + Capture Span + Collapse Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(SmallButtonShape)
                            .background(LocalFlipYearPalette.current.decoGold.copy(alpha = 0.12f))
                            .padding(7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.BURST,
                            color = LocalFlipYearPalette.current.decoGold,
                            iconSize = 18.dp
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.burst_quick_group_title, burst.photos.size),
                            style = DecoType.Section,
                            color = LocalFlipYearPalette.current.decoInkOnGround
                        )
                        Text(
                            text = monoNumericDataAnnotatedString(headerSubtitle),
                            style = DecoType.Meta,
                            color = LocalFlipYearPalette.current.decoInkOnGround.copy(alpha = 0.65f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Prominent Collapse Action Pill
                Surface(
                    onClick = onCollapse,
                    shape = PillShape,
                    color = LocalFlipYearPalette.current.decoMat,
                    border = BorderStroke(1.dp, LocalFlipYearPalette.current.decoGold.copy(alpha = 0.40f)),
                    modifier = Modifier.testTag("burst_collapse_button_${burst.groupId}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.UNFOLD_LESS,
                            color = LocalFlipYearPalette.current.decoInkOnGround,
                            iconSize = 15.dp,
                            contentDescription = stringResource(R.string.burst_collapse)
                        )
                        Text(
                            text = stringResource(R.string.action_collapse_text),
                            style = DecoType.ActionCompact,
                            color = LocalFlipYearPalette.current.decoInkOnGround
                        )
                    }
                }
            }

            val strip = rememberLazyListState()
            val anchor = LocalReadingAnchor.current
            LaunchedEffect(anchor) {
                val index = burst.photos.indexOfFirst { it.id == anchor }
                if (index >= 0 && strip.layoutInfo.visibleItemsInfo.none { it.index == index &&
                        it.offset >= 0 && it.offset + it.size <= strip.layoutInfo.viewportEndOffset }) {
                    strip.scrollToItem(index)
                }
            }
            // Swallow only the horizontal overscroll left after the strip reaches an edge.
            // Otherwise that remainder continues into the outer month pager during the same gesture.
            val stripOverscrollGuard = remember {
                object : NestedScrollConnection {
                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource
                    ): Offset {
                        return if (source == NestedScrollSource.UserInput && available.x != 0f) {
                            Offset(available.x, 0f)
                        } else {
                            Offset.Zero
                        }
                    }

                    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                        return if (available.x != 0f) Velocity(available.x, 0f) else Velocity.Zero
                    }
                }
            }
            val stripCanScroll = strip.canScrollForward || strip.canScrollBackward
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (stripCanScroll) Modifier.nestedScroll(stripOverscrollGuard) else Modifier)
            ) {
                LazyRow(
                    state = strip,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(
                        items = burst.photos,
                        key = { _, p -> p.id },
                        contentType = { _, _ -> "burst_frame" }
                    ) { idx, photo ->
                        val isBest = photo.id == burst.bestPhoto.id
                        val isSelected = isSelectionMode && (photo.id in selectedPhotoIds)
                        val deltaSeconds = ((photo.takenAtMillis - firstTimestamp) / 1000L).coerceAtLeast(0L)

                        BurstFrameCard(
                            index = idx,
                            photo = photo,
                            isBest = isBest,
                            isSelectionMode = isSelectionMode,
                            isSelected = isSelected,
                            deltaSeconds = deltaSeconds,
                            onSelectBest = { onSelectBest(photo) },
                            onTrash = { onTrashPhoto(photo) },
                            onClick = {
                                if (isSelectionMode) onToggleSelectPhoto(photo) else onPhotoClick(photo)
                            },
                            onLongClick = { onLongPressSelectPhoto(photo) }
                        )
                    }
                }

                val stripDensity = LocalDensity.current
                val viewportEnd = strip.layoutInfo.viewportEndOffset
                val peekingNextWidth = strip.layoutInfo.visibleItemsInfo
                    .firstOrNull { it.offset + it.size > viewportEnd }
                    ?.let { (viewportEnd - it.offset).coerceAtLeast(0) }
                    ?: 0
                val enoughNextPeek = peekingNextWidth >= with(stripDensity) { 12.dp.toPx() }
                if (strip.canScrollForward && !enoughNextPeek) {
                    val trayScope = rememberCoroutineScope()
                    val deco = LocalFlipYearPalette.current
                    Surface(
                        onClick = {
                            val viewportEnd = strip.layoutInfo.viewportEndOffset
                            val peekingIndex = strip.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.offset + it.size > viewportEnd }
                                ?.index
                            val nextIndex = (peekingIndex ?: (strip.firstVisibleItemIndex + 1))
                                .coerceAtMost(burst.photos.lastIndex)
                            trayScope.launch { strip.animateScrollToItem(nextIndex) }
                        },
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.52f),
                        border = BorderStroke(1.dp, deco.decoGold.copy(alpha = 0.72f)),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 5.dp)
                            .size(32.dp)
                            .testTag("burst_scroll_next_button_${burst.groupId}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            DecoIcon(
                                kind = DecoIconKind.CHEVRON_RIGHT,
                                color = DecoPaperCream,
                                iconSize = 16.dp,
                                contentDescription = stringResource(R.string.burst_scroll_next_cd)
                            )
                        }
                    }
                }
            }

            // Bottom One-Tap Smart Cleanup Footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GalleryActionButton(
                    text = keepBestLabel,
                    leadingIconKind = DecoIconKind.SPARKLE,
                    tone = GalleryButtonTone.DECO_VERMILION,
                    height = 44.dp,
                    shape = TileShape,
                    onClick = { onKeepBest(burst.bestPhoto) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("burst_keep_best_inline_${burst.groupId}")
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BurstFrameCard(
    index: Int,
    photo: PhotoItemEntity,
    isBest: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    deltaSeconds: Long,
    onSelectBest: () -> Unit,
    onTrash: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val highlight = isSelected || isBest
    val deco = LocalFlipYearPalette.current
    val frameWidth = if (LocalDensity.current.fontScale >= 1.25f) 176.dp else 146.dp
    val containerColor = when {
        isSelected -> deco.decoGold.copy(alpha = 0.16f)
        isBest -> deco.decoGold.copy(alpha = 0.16f)
        else -> deco.decoGold.copy(alpha = 0.06f)
    }
    val highlightColor = deco.decoGold

    Column(
        modifier = Modifier
            .width(frameWidth)
            .clip(FrameCardShape)
            .background(containerColor)
            .border(
                width = if (highlight) 2.2.dp else 1.dp,
                color = if (highlight) highlightColor else deco.decoGold.copy(alpha = 0.45f),
                shape = FrameCardShape
            )
            .padding(6.dp)
            .testTag("burst_frame_card_${photo.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(GALLERY_TILE_ASPECT)
                .clip(FrameImageShape)
                .photoTransitionSource(photo.id)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                )
        ) {
            PhotoArtwork(
                photo = photo,
                contentDescription = photo.caption,
                showVideoBadge = false,
                downsampleTier = ImageDownsampleTier.PREVIEW_CARD,
                targetSizePx = 320,
                modifier = Modifier.fillMaxSize()
            )

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(deco.decoGold.copy(alpha = 0.16f))
                )
            }

            // Sequence + Time Delta Pill (Top-Left, 深墨底 + 纸黄字压照片暗部)
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .clip(PillShape)
                    .background(SequencePillBg)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "#${index + 1} +${deltaSeconds}s",
                    fontFamily = DecoDataFontFamily,
                    fontSize = 12.sp,
                    letterSpacing = 0.8.sp,
                    color = DecoPaperCream
                )
            }

            // Selection Indicator (Top-Right) in selection mode, else quiet best check tag
            if (isSelectionMode) {
                SelectionCheckIndicator(
                    isSelected = isSelected,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                )
            } else if (isBest) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xD91E2B24))
                        .border(0.75.dp, deco.decoGold.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    DecoIcon(
                        kind = DecoIconKind.CHECK,
                        color = deco.decoGold,
                        selected = true,
                        iconSize = 11.dp
                    )
                    Text(
                        text = stringResource(R.string.burst_best_label),
                        style = DecoType.Stamp,
                        color = deco.decoGold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.comparison_quality_word),
                    style = DecoType.Meta,
                    color = deco.decoInkOnGround.copy(alpha = if (isBest) 0.88f else 0.72f)
                )
                Text(
                    text = photo.qualityScore.toString(),
                    style = DecoType.Data.copy(fontWeight = FontWeight.Bold),
                    color = deco.decoInkOnGround.copy(alpha = if (isBest) 0.95f else 0.78f),
                    maxLines = 1
                )
            }
            Text(
                text = formatStorageSize(photo.fileSizeBytes),
                style = DecoType.Data,
                color = deco.decoInkOnGround.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        val bestActiveBrush = remember(deco) {
            Brush.verticalGradient(
                colors = listOf(
                    deco.decoGold.copy(alpha = 0.30f),
                    deco.decoGold.copy(alpha = 0.16f)
                )
            )
        }
        val bestIdleBrush = remember(deco) {
            Brush.verticalGradient(
                colors = listOf(
                    deco.decoGold.copy(alpha = 0.12f),
                    deco.decoGold.copy(alpha = 0.06f)
                )
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(SmallButtonShape)
                    .background(if (isBest) bestActiveBrush else bestIdleBrush)
                    .border(
                        1.dp,
                        if (isBest) BestActiveBorder else deco.decoGold.copy(alpha = 0.50f),
                        SmallButtonShape
                    )
                    .clickable(onClick = onSelectBest)
            ) {
                Text(
                    text = stringResource(if (isBest) R.string.burst_best_selected else R.string.burst_set_best),
                    style = DecoType.Action,
                    color = deco.decoInkOnGround
                )
            }

            if (!isBest && !isSelectionMode) {
                Surface(
                    onClick = onTrash,
                    shape = SmallButtonShape,
                    color = deco.decoVerm.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, deco.decoVerm.copy(alpha = 0.45f)),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        DecoIcon(
                            kind = DecoIconKind.DELETE,
                            color = deco.decoVerm,
                            iconSize = 18.dp,
                            contentDescription = stringResource(R.string.action_trash)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 摩登画报 · 月头画报栏目线（deco-app.html 画廊屏月头）：
 * 衬线月名 20sp + 金色干支纪年副标 12sp + 弱金通栏细线 + 计数与动作跳签。
 * 功能等价迁移自 MonthlyClusterHeaderStamp：选本月 / 整理本月 / 已整理标记与 testTag 原样保留。
 */
@Composable
internal fun DecoMonthClusterHeader(
    cluster: MonthlyClusterSummary,
    isSelectionMode: Boolean = false,
    isMonthAllSelected: Boolean = false,
    onToggleSelectMonth: (() -> Unit)? = null,
    onCleanMonth: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val deco = LocalFlipYearPalette.current
    if (isSelectionMode && onToggleSelectMonth != null) {
        GalleryMonthSelectionHeader(
            monthLabel = decoChineseMonth(cluster.month),
            monthKey = cluster.yearMonthKey,
            isMonthAllSelected = isMonthAllSelected,
            onToggleSelectMonth = onToggleSelectMonth,
            modifier = modifier
        )
        return
    }
    val stackMetaForLargeText = LocalDensity.current.fontScale >= 1.25f
    val headerModifier = modifier
        .fillMaxWidth()
        .padding(top = 10.dp, bottom = 4.dp)
        .testTag("timeline_cluster_header_${cluster.yearMonthKey}")

    val monthTitle: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = decoChineseMonth(cluster.month),
                fontFamily = DecoDisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                letterSpacing = 0.6.sp,
                color = deco.decoInkOnGround
            )
            Text(
                text = stringResource(R.string.gallery_year_ganzhi, decoGanZhi(cluster.year)),
                fontSize = 12.sp,
                fontFamily = DecoDisplayFontFamily,
                letterSpacing = 1.2.sp,
                color = deco.decoGold
            )
        }
    }

    val metadata: @Composable (Modifier) -> Unit = { textModifier ->
        Text(
            text = monoNumericDataAnnotatedString(cluster.compactSummaryText),
            style = DecoType.Meta,
            color = deco.decoInkOnGround.copy(alpha = 0.62f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = textModifier
        )
    }

    val actionContent: @Composable () -> Unit = {
        if (!isSelectionMode && onCleanMonth != null) {
            Surface(
                onClick = onCleanMonth,
                shape = PillShape,
                color = if (cluster.isCleaned) deco.decoGold else Color.Transparent,
                border = BorderStroke(1.dp, deco.decoGold.copy(alpha = 0.55f)),
                modifier = Modifier
                    .widthIn(min = 44.dp)
                    .testTag("timeline_clean_month_${cluster.yearMonthKey}")
            ) {
                Text(
                    text = stringResource(if (cluster.isCleaned) R.string.month_revisit_short else R.string.similarity_organize),
                    style = DecoType.ActionCompact,
                    color = if (cluster.isCleaned) deco.decoMat else deco.decoGold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    maxLines = 1
                )
            }
        } else if (cluster.isCleaned) {
            DecoIcon(
                kind = DecoIconKind.CHECK_CIRCLE,
                color = deco.decoGold,
                iconSize = 13.dp,
                contentDescription = stringResource(R.string.timeline_month_cleaned_tag)
            )
        }
    }

    if (stackMetaForLargeText) {
        Column(
            modifier = headerModifier,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                monthTitle()
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(1.dp)
                        .background(deco.decoGold.copy(alpha = 0.45f))
                )
                actionContent()
            }
            metadata(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = headerModifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            monthTitle()
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterEnd
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(deco.decoGold.copy(alpha = 0.45f))
                )
                metadata(
                    Modifier.background(deco.decoGround)
                )
            }
            actionContent()
        }
    }
}
