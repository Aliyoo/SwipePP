package com.example.ui.screens

import com.example.ui.components.DecoIconSize
import com.example.ui.components.DecoIconControl
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.LocationCluster
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoSheetDragHandle
import com.example.ui.components.FootprintScrubStop
import com.example.ui.components.LocalFullScreenOverlayHost
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.modalSheetTopClearance
import com.example.ui.components.photoTransitionSource
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.components.atlasColors
import androidx.compose.runtime.ReadOnlyComposable
import com.example.ui.screens.issue.DoubleRule
import com.example.ui.screens.issue.EditorialText
import com.example.ui.screens.issue.MonoLine
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalFlipYearPalette

private val PhotoPrint = RoundedCornerShape(3.dp)

/** 山河图纸面上的墨、暗金、朱红（原型固定色）。 */
internal val AtlasPaperInk: Color @Composable @ReadOnlyComposable get() = atlasColors.sheetInk
internal val AtlasPaperGold: Color @Composable @ReadOnlyComposable get() = atlasColors.sheetGold
internal val AtlasVermilion: Color @Composable @ReadOnlyComposable get() = atlasColors.verm

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun FootprintLocationOverview(
    query: String,
    onQueryChange: (String) -> Unit,
    listState: LazyListState,
    locatedCount: Int,
    unlocatedCount: Int,
    scopeLabel: String,
    canRescan: Boolean,
    indexingCount: Int,
    indexingTotal: Int,
    locations: List<FootprintScrubStop>,
    covers: Map<String, PhotoItemEntity>,
    onDismiss: () -> Unit,
    onFitMap: () -> Unit,
    onOpenUnlocated: () -> Unit,
    onOpenPlace: (FootprintScrubStop) -> Unit,
    onOpenPlaceMedia: (FootprintScrubStop) -> Unit,
    onOrganizePlace: (FootprintScrubStop) -> Unit,
    onRescan: () -> Unit
) {
    // 山河图的底单：跟随画报主题，浅色是纸面墨字，深色是暗房底米字。
    val ink = AtlasPaperInk
    val gold = AtlasPaperGold
    val keyboard = LocalSoftwareKeyboardController.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val otherPlaces = stringResource(R.string.footprint_book_other_places)
    val groups = remember(locations, query, otherPlaces) {
        val term = query.trim()
        locations.filter { it.displayName.contains(term, ignoreCase = true) }
            .groupBy {
                // The scanner stores display labels, not a city ID. Only use a known label prefix,
                // otherwise keep the place as-is rather than guessing its administrative area.
                val label = it.displayName
                val prefix = label.substringBefore('·').substringBefore('・').trim()
                prefix.takeIf { prefix.length < label.length && it.isNotEmpty() } ?: otherPlaces
            }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = atlasColors.sheet,
        contentColor = ink,
        shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
        dragHandle = {
            Box(Modifier.padding(top = 9.dp, bottom = 6.dp).size(width = 36.dp, height = 4.dp)
                .clip(RoundedCornerShape(2.dp)).background(ink.copy(alpha = 0.25f)))
        },
        modifier = Modifier.modalSheetTopClearance().testTag("footprint_location_overview")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().imePadding().navigationBarsPadding()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "所有地方", color = ink,
                        style = EditorialText.disp(24.sp, ink),
                        modifier = Modifier.semantics { heading() }
                    )
                    MonoLine(
                        "${locations.size} 处 · $locatedCount 张 · $scopeLabel",
                        gold,
                        Modifier.padding(bottom = 4.dp)
                    )
                }
                DecoIconControl(DecoIconKind.CLOSE, stringResource(R.string.footprint_book_close), ink, onDismiss)
            }
            DoubleRule(color = gold)
            if (locations.isNotEmpty()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    label = { Text(stringResource(R.string.footprint_book_search), style = DecoType.Stamp) },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    singleLine = true,
                    shape = PhotoPrint,
                    leadingIcon = { DecoIcon(DecoIconKind.SEARCH, ink, iconSize = 18.dp) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            DecoIconControl(DecoIconKind.CLOSE, stringResource(R.string.footprint_book_clear_search),
                                ink, onClick = { onQueryChange("") }, iconSize = DecoIconSize.Field)
                        }
                    } else null,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = gold, unfocusedBorderColor = gold.copy(alpha = 0.44f),
                        focusedLabelColor = ink, unfocusedLabelColor = ink.copy(alpha = 0.78f)
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("footprint_place_search")
                )
            }
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 344.dp)
                    .testTag("footprint_places_list"),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (unlocatedCount > 0 && query.isBlank()) {
                    item(key = "book.unlocated") {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(PhotoPrint)
                                .background(gold.copy(alpha = 0.12f))
                                .clickable(role = Role.Button, onClick = onOpenUnlocated)
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("map_unlocated_entry"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DecoIcon(DecoIconKind.LOCATION_OFF, ink, iconSize = 18.dp)
                            Text(stringResource(R.string.footprint_unlocated_access, unlocatedCount),
                                modifier = Modifier.weight(1f), color = ink, style = DecoType.Place)
                            DecoIcon(DecoIconKind.CHEVRON_RIGHT, ink, iconSize = 16.dp)
                        }
                    }
                }
                if (groups.isEmpty()) {
                    item(key = "book.empty") {
                        Text(
                            stringResource(if (query.isBlank()) R.string.footprint_book_empty else R.string.footprint_book_no_match),
                            color = ink.copy(alpha = 0.82f), modifier = Modifier.padding(vertical = 10.dp),
                            style = DecoType.Reading
                        )
                    }
                }
                groups.forEach { (city, places) ->
                    item(key = "city:$city") {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(city, color = ink, style = DecoType.Section,
                                modifier = Modifier.weight(1f, fill = false).semantics { heading() })
                            Box(Modifier.weight(0.6f).height(1.dp).background(gold.copy(alpha = 0.30f)))
                        }
                    }
                    items(places, key = { "place:${it.id}" }) { place ->
                        Column(Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(PhotoPrint)
                                        .clickable(role = Role.Button) { onOpenPlace(place) }
                                        .padding(horizontal = 2.dp, vertical = 5.dp)
                                        .testTag("footprint_browse_place_${place.id}"),
                                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val cover = covers[place.id]
                                    if (cover != null) {
                                        PhotoArtwork(
                                            cover, null,
                                            Modifier.size(52.dp)
                                                .border(3.5.dp, AtlasVermilion, RoundedCornerShape(2.dp))
                                                .padding(1.5.dp)
                                                .border(2.dp, DecoPaperCream, RoundedCornerShape(1.dp))
                                                .clip(RoundedCornerShape(1.dp)),
                                            showVideoBadge = false, showFormatBadge = false,
                                            downsampleTier = ImageDownsampleTier.MICRO_THUMB, targetSizePx = 120
                                        )
                                    } else {
                                        Box(Modifier.size(52.dp).clip(PhotoPrint).background(gold.copy(alpha = 0.10f)),
                                            contentAlignment = Alignment.Center) {
                                            DecoIcon(DecoIconKind.LOCATION, ink, iconSize = DecoIconSize.Field)
                                        }
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(place.displayName, color = ink,
                                            style = EditorialText.disp(19.sp, ink).copy(lineHeight = 24.sp),
                                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        MonoLine(
                                            if (place.unreviewedCount > 0) "${place.mediaCount} 张 · 待整理 ${place.unreviewedCount}"
                                            else "${place.mediaCount} 张",
                                            atlasColors.sheetMeta
                                        )
                                    }
                                    DecoIcon(DecoIconKind.CHEVRON_RIGHT, gold, iconSize = 18.dp)
                                }
                            }
                            FlowRow(
                                maxItemsInEachRow = 2,
                                modifier = Modifier.fillMaxWidth().padding(start = 58.dp),
                                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.Start),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                val viewMediaLabel = stringResource(R.string.footprint_book_view_media, place.displayName)
                                TextButton(
                                    onClick = { keyboard?.hide(); onOpenPlaceMedia(place) },
                                    modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
                                        .semantics { contentDescription = viewMediaLabel }
                                        .testTag("footprint_browse_media_${place.id}")
                                ) {
                                    Text(stringResource(R.string.footprint_book_view_media_short),
                                        style = DecoType.Action, color = gold)
                                }
                                if (place.unreviewedCount > 0) {
                                    val organizeLabel = stringResource(
                                        R.string.footprint_book_organize_place_cd,
                                        place.displayName,
                                        place.unreviewedCount,
                                        scopeLabel
                                    )
                                    TextButton(
                                        onClick = { keyboard?.hide(); onOrganizePlace(place) },
                                        modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
                                            .semantics { contentDescription = organizeLabel }
                                            .testTag("footprint_organize_place_${place.id}")
                                    ) {
                                        Text(
                                            stringResource(R.string.footprint_book_organize_place_short, place.unreviewedCount),
                                            style = DecoType.Action, color = ink
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(gold.copy(alpha = 0.25f)))
            if (indexingTotal > 0) {
                Text(stringResource(R.string.footprint_gps_progress, indexingCount, indexingTotal),
                    style = DecoType.Meta, color = ink, modifier = Modifier.padding(horizontal = 8.dp))
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onFitMap, modifier = Modifier.weight(1f).testTag("map_overview_fit_button")) {
                    DecoIcon(DecoIconKind.CENTER_FOCUS, ink, iconSize = 16.dp)
                    Text(stringResource(R.string.cd_map_fit_all), color = ink, style = DecoType.Action,
                        modifier = Modifier.padding(start = 5.dp))
                }
                if (canRescan && indexingTotal == 0) {
                    TextButton(onClick = onRescan, modifier = Modifier.weight(1f).testTag("map_rescan_gps_button")) {
                        DecoIcon(DecoIconKind.GPS, ink, iconSize = 16.dp)
                        Text(stringResource(R.string.action_reparse_location), color = ink, style = DecoType.Action,
                            modifier = Modifier.padding(start = 5.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FootprintGroupedPlaces(
    places: List<LocationCluster>,
    onDismiss: () -> Unit,
    onChoose: (LocationCluster) -> Unit
) {
    val palette = LocalFlipYearPalette.current
    val ink = palette.decoInkOnGround
    val gold = palette.decoGold
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DecoMat,
        contentColor = ink,
        shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
        dragHandle = { DecoSheetDragHandle() },
        modifier = Modifier.modalSheetTopClearance().testTag("footprint_group_sheet")
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp).padding(bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        stringResource(R.string.footprint_group_sheet_title), style = DecoType.Sheet,
                        color = ink, modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        stringResource(R.string.footprint_group_sheet_subtitle, places.size),
                        style = DecoType.Meta, color = ink.copy(alpha = 0.82f)
                    )
                }
                DecoIconControl(DecoIconKind.CLOSE, stringResource(R.string.cd_back), ink, onDismiss,
                    modifier = Modifier.testTag("footprint_group_close"))
            }
            Box(Modifier.fillMaxWidth().padding(vertical = 9.dp).height(1.dp).background(gold.copy(alpha = 0.32f)))
            if (places.isEmpty()) {
                Text(stringResource(R.string.footprint_book_empty), style = DecoType.Reading,
                    color = ink, modifier = Modifier.padding(bottom = 16.dp))
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).testTag("footprint_group_places"),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    items(places, key = { it.locationName }) { place ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(PhotoPrint)
                                .background(gold.copy(alpha = 0.08f))
                                .clickable(role = Role.Button) { onChoose(place) }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("footprint_group_place_${place.locationName}"),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PhotoArtwork(
                                place.coverPhoto, null,
                                Modifier.size(40.dp).clip(PhotoPrint).border(1.dp, gold.copy(alpha = 0.40f), PhotoPrint),
                                showVideoBadge = false, showFormatBadge = false,
                                downsampleTier = ImageDownsampleTier.MICRO_THUMB, targetSizePx = 128
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(place.locationName, style = DecoType.Place, color = ink)
                                Text(stringResource(R.string.footprint_atlas_media_count, place.photos.size),
                                    style = DecoType.Meta, color = ink.copy(alpha = 0.82f))
                            }
                            DecoIcon(DecoIconKind.CHEVRON_RIGHT, gold, iconSize = 18.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FootprintMediaGrid(
    title: String,
    photos: List<PhotoItemEntity>,
    scopeLabel: String,
    coordinates: List<String>?,
    previewOpen: Boolean,
    onDismiss: () -> Unit,
    onOpen: (PhotoItemEntity) -> Unit
) {
    val overlayHost = LocalFullScreenOverlayHost.current
    val body: @Composable () -> Unit = {
        FootprintMediaGridBody(title, photos, scopeLabel, coordinates, onDismiss, onOpen)
    }
    if (overlayHost != null) {
        val key = remember { Any() }
        val content by rememberUpdatedState(body)
        val isPreviewOpen by rememberUpdatedState(previewOpen)
        val close by rememberUpdatedState(onDismiss)
        // Sharing an Activity portal with the common viewer keeps the viewer above this grid.
        // Do not unmount the grid when the photo opens: the lazy scroll position stays intact.
        DisposableEffect(overlayHost, key) {
            overlayHost.upsert(key) {
                BackHandler(enabled = !isPreviewOpen, onBack = close)
                content()
            }
            onDispose { overlayHost.remove(key) }
        }
    } else {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false,
                dismissOnClickOutside = false, decorFitsSystemWindows = false)
        ) { body() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FootprintMediaGridBody(
    title: String,
    photos: List<PhotoItemEntity>,
    scopeLabel: String,
    coordinates: List<String>?,
    onDismiss: () -> Unit,
    onOpen: (PhotoItemEntity) -> Unit
) {
    val palette = LocalFlipYearPalette.current
    val ink = palette.decoInkOnGround
    val gold = palette.decoGold
    val indexes = remember(photos.size) { if (photos.size <= 3) GridCells.Fixed(if (photos.size <= 1) 1 else 2) else GridCells.Adaptive(102.dp) }
    Box(
        modifier = Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(palette.decoGround, palette.decoGroundDeep)))
            .safeDrawingPadding().testTag("footprint_media_grid"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(Modifier.widthIn(max = 740.dp).fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DecoIconControl(DecoIconKind.ARROW_BACK, stringResource(R.string.cd_back), ink, onDismiss,
                    modifier = Modifier.testTag("footprint_grid_back"))
                Column(Modifier.weight(1f).padding(top = 5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, color = ink, style = DecoType.Page, modifier = Modifier.semantics { heading() })
                    Text(stringResource(R.string.footprint_grid_summary, photos.size, scopeLabel),
                        style = DecoType.Meta, color = ink.copy(alpha = 0.82f))
                    coordinates?.let { values ->
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 3.dp).testTag("footprint_grid_coordinates")
                        ) {
                            values.forEachIndexed { index, coordinate ->
                                Row(verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    if (index == 0) DecoIcon(DecoIconKind.LOCATION, gold, iconSize = 14.dp)
                                    Text(coordinate, style = DecoType.Data, color = ink.copy(alpha = 0.82f))
                                }
                            }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(gold.copy(alpha = 0.35f)))
            if (photos.isEmpty()) {
                Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    DecoIcon(DecoIconKind.PHOTO_LIBRARY, ink, iconSize = DecoIconSize.Field)
                    Text(stringResource(R.string.footprint_grid_empty), color = ink, style = DecoType.Reading)
                }
            }
            LazyVerticalGrid(
                columns = indexes,
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("footprint_grid_tiles"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                gridItems(photos, key = { it.id }) { photo ->
                    val solo = photos.size == 1
                    val fallback = stringResource(if (photo.isVideo) R.string.footprint_book_open_video else R.string.footprint_book_open_photo)
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopStart) {
                        PhotoArtwork(
                            photo, photo.caption?.takeIf { it.isNotBlank() } ?: fallback,
                            modifier = (if (solo) Modifier.widthIn(max = 290.dp).fillMaxWidth().aspectRatio(0.88f)
                                else Modifier.fillMaxWidth().aspectRatio(0.92f))
                                .clip(PhotoPrint).border(1.dp, gold.copy(alpha = 0.27f), PhotoPrint)
                                .photoTransitionSource(photo.id)
                                .clickable(role = Role.Button) { onOpen(photo) }
                                .testTag("footprint_grid_media_${photo.id}"),
                            downsampleTier = if (solo) ImageDownsampleTier.PREVIEW_CARD else ImageDownsampleTier.GRID_THUMB
                        )
                    }
                }
            }
        }
    }
}
