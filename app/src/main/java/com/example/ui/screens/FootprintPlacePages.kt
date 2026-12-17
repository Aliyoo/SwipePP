package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.LocationCluster
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconControl
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoIconSize
import com.example.ui.components.DecoSheetDragHandle
import com.example.ui.components.FootprintScrubStop
import com.example.ui.components.LocalFullScreenOverlayHost
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.atlasColors
import com.example.ui.components.modalSheetTopClearance
import com.example.ui.components.monthChineseName
import com.example.ui.components.photoTransitionSource
import com.example.ui.screens.issue.CleanupSeal
import com.example.ui.screens.issue.DoubleRule
import com.example.ui.screens.issue.EditorialText
import com.example.ui.screens.issue.MonoLine
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoType
import com.example.ui.theme.LocalFlipYearPalette

private val PhotoPrint = RoundedCornerShape(3.dp)

internal enum class FootprintBookSortMode {
    MOST_MEDIA,
    RECENT,
    PENDING_FIRST
}

/** 山河图纸面上的墨、暗金、朱红（原型固定色）。 */
internal val AtlasPaperInk: Color @Composable @ReadOnlyComposable get() = atlasColors.sheetInk
internal val AtlasPaperGold: Color @Composable @ReadOnlyComposable get() = atlasColors.sheetGold
internal val AtlasVermilion: Color @Composable @ReadOnlyComposable get() = atlasColors.verm

@OptIn(ExperimentalMaterial3Api::class)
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
    var sortMode by rememberSaveable { mutableStateOf(FootprintBookSortMode.MOST_MEDIA) }

    val sortedLocations = remember(locations, query, sortMode) {
        val term = query.trim()
        val filtered = if (term.isEmpty()) locations else locations.filter { it.displayName.contains(term, ignoreCase = true) }
        when (sortMode) {
            FootprintBookSortMode.MOST_MEDIA -> filtered.sortedByDescending { it.mediaCount }
            FootprintBookSortMode.RECENT -> filtered.sortedWith(
                compareByDescending<FootprintScrubStop> { it.latestTakenAtMillis }
                    .thenByDescending { it.mediaCount }
            )
            FootprintBookSortMode.PENDING_FIRST -> filtered.sortedWith(
                compareByDescending<FootprintScrubStop> { it.unreviewedCount }
                    .thenByDescending { it.mediaCount }
            )
        }
    }

    val groups = remember(sortedLocations, otherPlaces) {
        sortedLocations.groupBy {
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
        shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
        dragHandle = {
            Box(
                Modifier.padding(top = 9.dp, bottom = 6.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(ink.copy(alpha = 0.25f))
            )
        },
        modifier = Modifier.modalSheetTopClearance().testTag("footprint_location_overview")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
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
                        stringResource(R.string.footprint_book_title),
                        color = ink,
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
                            DecoIconControl(
                                DecoIconKind.CLOSE,
                                stringResource(R.string.footprint_book_clear_search),
                                ink,
                                onClick = { onQueryChange("") },
                                iconSize = DecoIconSize.Field
                            )
                        }
                    } else null,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = gold,
                        unfocusedBorderColor = gold.copy(alpha = 0.44f),
                        focusedLabelColor = ink,
                        unfocusedLabelColor = ink.copy(alpha = 0.78f)
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("footprint_place_search")
                )
            }

            if (locations.size >= 2) {
                val sortEntries = listOf(
                    Triple(FootprintBookSortMode.MOST_MEDIA, R.string.footprint_sort_most, "footprint_sort_most"),
                    Triple(FootprintBookSortMode.RECENT, R.string.footprint_sort_recent, "footprint_sort_recent"),
                    Triple(FootprintBookSortMode.PENDING_FIRST, R.string.footprint_sort_pending, "footprint_sort_pending")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    sortEntries.forEach { (mode, labelRes, tag) ->
                        val active = sortMode == mode
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .selectable(selected = active, role = Role.Tab) { sortMode = mode }
                                .testTag(tag)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(PhotoPrint)
                                    .background(if (active) gold.copy(alpha = 0.18f) else Color.Transparent)
                                    .border(
                                        width = 1.dp,
                                        color = if (active) gold else gold.copy(alpha = 0.34f),
                                        shape = PhotoPrint
                                    )
                                    .padding(horizontal = 11.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = stringResource(labelRes),
                                    style = DecoType.ActionCompact,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) gold else ink.copy(alpha = 0.78f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            LazyColumn(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(min = 200.dp, max = 560.dp)
                    .testTag("footprint_places_list"),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (unlocatedCount > 0 && query.isBlank()) {
                    item(key = "book.unlocated") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .clip(PhotoPrint)
                                .background(AtlasVermilion.copy(alpha = 0.10f))
                                .border(1.dp, AtlasVermilion.copy(alpha = 0.35f), PhotoPrint)
                                .clickable(role = Role.Button, onClick = onOpenUnlocated)
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("map_unlocated_entry"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DecoIcon(DecoIconKind.LOCATION_OFF, AtlasVermilion, iconSize = 18.dp)
                            Text(
                                stringResource(R.string.footprint_unlocated_access, unlocatedCount),
                                modifier = Modifier.weight(1f),
                                color = ink,
                                style = DecoType.Place
                            )
                            DecoIcon(DecoIconKind.CHEVRON_RIGHT, AtlasVermilion, iconSize = 16.dp)
                        }
                    }
                }
                if (groups.isEmpty()) {
                    item(key = "book.empty") {
                        Text(
                            stringResource(if (query.isBlank()) R.string.footprint_book_empty else R.string.footprint_book_no_match),
                            color = ink.copy(alpha = 0.82f),
                            modifier = Modifier.padding(vertical = 10.dp),
                            style = DecoType.Reading
                        )
                    }
                }
                groups.forEach { (city, places) ->
                    val cityPhotoCount = places.sumOf { it.mediaCount }
                    item(key = "city:$city") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                city,
                                color = ink,
                                style = DecoType.Section,
                                modifier = Modifier.semantics { heading() }
                            )
                            MonoLine(
                                text = stringResource(R.string.footprint_city_summary, places.size, cityPhotoCount),
                                color = gold
                            )
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(1.dp)
                                    .background(gold.copy(alpha = 0.28f))
                            )
                        }
                    }
                    items(places, key = { "place:${it.id}" }) { place ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                Modifier
                                    .weight(1f)
                                    .heightIn(min = 58.dp)
                                    .clip(PhotoPrint)
                                    .clickable(role = Role.Button) { onOpenPlace(place) }
                                    .padding(horizontal = 2.dp, vertical = 4.dp)
                                    .testTag("footprint_browse_place_${place.id}"),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val cover = covers[place.id]
                                if (cover != null) {
                                    PhotoArtwork(
                                        cover,
                                        null,
                                        Modifier
                                            .size(48.dp)
                                            .border(3.dp, AtlasVermilion, RoundedCornerShape(2.dp))
                                            .padding(1.5.dp)
                                            .border(1.5.dp, DecoPaperCream, RoundedCornerShape(1.dp))
                                            .clip(RoundedCornerShape(1.dp)),
                                        showVideoBadge = false,
                                        showFormatBadge = false,
                                        downsampleTier = ImageDownsampleTier.MICRO_THUMB,
                                        targetSizePx = 120
                                    )
                                } else {
                                    Box(
                                        Modifier
                                            .size(48.dp)
                                            .clip(PhotoPrint)
                                            .background(gold.copy(alpha = 0.10f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        DecoIcon(DecoIconKind.LOCATION, ink, iconSize = DecoIconSize.Field)
                                    }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        place.displayName,
                                        color = ink,
                                        style = EditorialText.disp(17.sp, ink).copy(lineHeight = 21.sp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val metaLine = buildString {
                                        append("${place.mediaCount} 张")
                                        if (place.favoriteCount > 0) append(" · ✦ ${place.favoriteCount}")
                                        if (place.unreviewedCount > 0) append(" · 待理 ${place.unreviewedCount}")
                                    }
                                    MonoLine(metaLine, atlasColors.sheetMeta, size = 10.sp)
                                }
                            }

                            val viewMediaLabel = stringResource(R.string.footprint_book_view_media, place.displayName)
                            DecoIconControl(
                                kind = DecoIconKind.PHOTO_LIBRARY,
                                contentDescription = viewMediaLabel,
                                tint = gold,
                                onClick = {
                                    keyboard?.hide()
                                    onOpenPlaceMedia(place)
                                },
                                modifier = Modifier.testTag("footprint_browse_media_${place.id}"),
                                iconSize = 18.dp
                            )

                            if (place.unreviewedCount > 0) {
                                val organizeLabel = stringResource(
                                    R.string.footprint_book_organize_place_cd,
                                    place.displayName,
                                    place.unreviewedCount,
                                    scopeLabel
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .widthIn(min = 48.dp)
                                        .clickable(role = Role.Button) {
                                            keyboard?.hide()
                                            onOrganizePlace(place)
                                        }
                                        .semantics { contentDescription = organizeLabel }
                                        .testTag("footprint_organize_place_${place.id}")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(PhotoPrint)
                                            .background(AtlasVermilion.copy(alpha = 0.14f))
                                            .border(1.dp, AtlasVermilion.copy(alpha = 0.55f), PhotoPrint)
                                            .padding(horizontal = 8.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.footprint_book_organize_place_short, place.unreviewedCount),
                                            style = DecoType.ActionCompact,
                                            color = AtlasVermilion,
                                            maxLines = 1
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
                Text(
                    stringResource(R.string.footprint_gps_progress, indexingCount, indexingTotal),
                    style = DecoType.Meta,
                    color = ink,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onFitMap, modifier = Modifier.weight(1f).testTag("map_overview_fit_button")) {
                    DecoIcon(DecoIconKind.CENTER_FOCUS, ink, iconSize = 16.dp)
                    Text(
                        stringResource(R.string.cd_map_fit_all),
                        color = ink,
                        style = DecoType.Action,
                        modifier = Modifier.padding(start = 5.dp)
                    )
                }
                if (canRescan && indexingTotal == 0) {
                    TextButton(onClick = onRescan, modifier = Modifier.weight(1f).testTag("map_rescan_gps_button")) {
                        DecoIcon(DecoIconKind.GPS, ink, iconSize = 16.dp)
                        Text(
                            stringResource(R.string.action_reparse_location),
                            color = ink,
                            style = DecoType.Action,
                            modifier = Modifier.padding(start = 5.dp)
                        )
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
                        stringResource(R.string.footprint_group_sheet_title),
                        style = DecoType.Sheet,
                        color = ink,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        stringResource(R.string.footprint_group_sheet_subtitle, places.size),
                        style = DecoType.Meta,
                        color = ink.copy(alpha = 0.82f)
                    )
                }
                DecoIconControl(
                    DecoIconKind.CLOSE,
                    stringResource(R.string.cd_back),
                    ink,
                    onDismiss,
                    modifier = Modifier.testTag("footprint_group_close")
                )
            }
            Box(Modifier.fillMaxWidth().padding(vertical = 9.dp).height(1.dp).background(gold.copy(alpha = 0.32f)))
            if (places.isEmpty()) {
                Text(
                    stringResource(R.string.footprint_book_empty),
                    style = DecoType.Reading,
                    color = ink,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).testTag("footprint_group_places"),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    items(places, key = { it.locationName }) { place ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 58.dp)
                                .clip(PhotoPrint)
                                .background(gold.copy(alpha = 0.08f))
                                .clickable(role = Role.Button) { onChoose(place) }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("footprint_group_place_${place.locationName}"),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PhotoArtwork(
                                place.coverPhoto,
                                null,
                                Modifier.size(40.dp).clip(PhotoPrint).border(1.dp, gold.copy(alpha = 0.40f), PhotoPrint),
                                showVideoBadge = false,
                                showFormatBadge = false,
                                downsampleTier = ImageDownsampleTier.MICRO_THUMB,
                                targetSizePx = 128
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(place.locationName, style = DecoType.Place, color = ink)
                                Text(
                                    stringResource(R.string.footprint_atlas_media_count, place.photos.size),
                                    style = DecoType.Meta,
                                    color = ink.copy(alpha = 0.82f)
                                )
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
    unreviewedCount: Int = 0,
    onOrganize: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onOpen: (PhotoItemEntity) -> Unit
) {
    val overlayHost = LocalFullScreenOverlayHost.current
    val body: @Composable () -> Unit = {
        FootprintMediaGridBody(
            title = title,
            photos = photos,
            scopeLabel = scopeLabel,
            coordinates = coordinates,
            unreviewedCount = unreviewedCount,
            onOrganize = onOrganize,
            onDismiss = onDismiss,
            onOpen = onOpen
        )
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
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnClickOutside = false,
                decorFitsSystemWindows = false
            )
        ) { body() }
    }
}

private sealed interface FootprintGridRowItem {
    val stableKey: String

    data class MonthDivider(val year: Int, val month: Int, val count: Int) : FootprintGridRowItem {
        override val stableKey: String = "fp_month_${year}_${month}"
    }

    data class PhotoTile(val photo: PhotoItemEntity) : FootprintGridRowItem {
        override val stableKey: String = "fp_photo_${photo.id}"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FootprintMediaGridBody(
    title: String,
    photos: List<PhotoItemEntity>,
    scopeLabel: String,
    coordinates: List<String>?,
    unreviewedCount: Int,
    onOrganize: (() -> Unit)?,
    onDismiss: () -> Unit,
    onOpen: (PhotoItemEntity) -> Unit
) {
    val palette = LocalFlipYearPalette.current
    val ink = palette.decoInkOnGround
    val gold = palette.decoGold
    val verm = palette.decoVerm
    val favoriteCount = remember(photos) { photos.count { it.isFavorite } }
    var treasureOnly by rememberSaveable(title) { mutableStateOf(false) }
    val activePhotos = remember(photos, treasureOnly) {
        if (treasureOnly) photos.filter { it.isFavorite } else photos
    }
    val gridItemsList: List<FootprintGridRowItem> = remember(activePhotos) {
        val distinctMonths = activePhotos.mapTo(HashSet()) { it.year * 100 + it.month }
        if (distinctMonths.size < 2) {
            activePhotos.map { FootprintGridRowItem.PhotoTile(it) }
        } else {
            buildList<FootprintGridRowItem> {
                var i = 0
                while (i < activePhotos.size) {
                    val y = activePhotos[i].year
                    val m = activePhotos[i].month
                    val start = i
                    while (i < activePhotos.size && activePhotos[i].year == y && activePhotos[i].month == m) {
                        i++
                    }
                    add(FootprintGridRowItem.MonthDivider(year = y, month = m, count = i - start))
                    for (j in start until i) {
                        add(FootprintGridRowItem.PhotoTile(activePhotos[j]))
                    }
                }
            }
        }
    }
    val indexes = remember(activePhotos.size) {
        if (activePhotos.size <= 3) GridCells.Fixed(if (activePhotos.size <= 1) 1 else 2) else GridCells.Adaptive(102.dp)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(palette.decoGround, palette.decoGroundDeep)))
            .safeDrawingPadding()
            .testTag("footprint_media_grid"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(Modifier.widthIn(max = 740.dp).fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DecoIconControl(
                    DecoIconKind.ARROW_BACK,
                    stringResource(R.string.cd_back),
                    ink,
                    onDismiss,
                    modifier = Modifier.testTag("footprint_grid_back")
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        title,
                        color = ink,
                        style = DecoType.Page,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        stringResource(R.string.footprint_grid_summary, photos.size, scopeLabel),
                        style = DecoType.Meta,
                        color = ink.copy(alpha = 0.82f)
                    )
                    coordinates?.let { values ->
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 2.dp).testTag("footprint_grid_coordinates")
                        ) {
                            values.forEachIndexed { index, coordinate ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (index == 0) DecoIcon(DecoIconKind.LOCATION, gold, iconSize = 14.dp)
                                    Text(coordinate, style = DecoType.Data, color = ink.copy(alpha = 0.82f))
                                }
                            }
                        }
                    }
                }
                if (unreviewedCount > 0 && onOrganize != null) {
                    CleanupSeal(
                        onClick = onOrganize,
                        contentDescription = stringResource(R.string.footprint_organize_action),
                        modifier = Modifier.testTag("footprint_grid_organize_button")
                    )
                }
            }

            if (favoriteCount > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val allSelected = !treasureOnly
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .selectable(selected = allSelected, role = Role.Tab) { treasureOnly = false }
                            .testTag("footprint_grid_filter_all")
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(PhotoPrint)
                                .background(if (allSelected) gold.copy(alpha = 0.16f) else Color.Transparent)
                                .border(1.dp, if (allSelected) gold else gold.copy(alpha = 0.32f), PhotoPrint)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.footprint_grid_all_media, photos.size),
                                style = DecoType.ActionCompact,
                                fontWeight = if (allSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (allSelected) gold else ink.copy(alpha = 0.78f)
                            )
                        }
                    }
                    val treasureSelected = treasureOnly
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .selectable(selected = treasureSelected, role = Role.Tab) { treasureOnly = true }
                            .testTag("footprint_grid_filter_treasured")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(PhotoPrint)
                                .background(if (treasureSelected) verm else gold.copy(alpha = 0.08f))
                                .border(
                                    1.dp,
                                    if (treasureSelected) DecoPaperCream.copy(alpha = 0.42f) else gold.copy(alpha = 0.42f),
                                    PhotoPrint
                                )
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            DecoIcon(
                                kind = DecoIconKind.FAVORITE,
                                color = if (treasureSelected) DecoPaperCream else verm,
                                iconSize = 12.dp
                            )
                            Text(
                                text = stringResource(R.string.footprint_grid_treasure_only, favoriteCount),
                                style = DecoType.ActionCompact,
                                fontWeight = FontWeight.Bold,
                                color = if (treasureSelected) DecoPaperCream else ink
                            )
                        }
                    }
                }
            }

            DoubleRule(Modifier.padding(horizontal = 16.dp, vertical = 2.dp), color = gold)

            if (activePhotos.isEmpty()) {
                Row(
                    Modifier.padding(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DecoIcon(DecoIconKind.PHOTO_LIBRARY, ink, iconSize = DecoIconSize.Field)
                    Text(
                        stringResource(
                            if (treasureOnly) R.string.footprint_grid_treasure_empty
                            else R.string.footprint_grid_empty
                        ),
                        color = ink,
                        style = DecoType.Reading
                    )
                }
            }
            LazyVerticalGrid(
                columns = indexes,
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("footprint_grid_tiles"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                gridItems(
                    items = gridItemsList,
                    key = { it.stableKey },
                    span = { item ->
                        GridItemSpan(if (item is FootprintGridRowItem.MonthDivider) maxLineSpan else 1)
                    }
                ) { item ->
                    when (item) {
                        is FootprintGridRowItem.MonthDivider -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${item.year}年 · ${monthChineseName(item.month)}",
                                    fontFamily = DecoDisplayFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = ink
                                )
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(1.dp)
                                        .background(gold.copy(alpha = 0.28f))
                                )
                                MonoLine("${item.count} 张", gold)
                            }
                        }

                        is FootprintGridRowItem.PhotoTile -> {
                            val photo = item.photo
                            val solo = activePhotos.size == 1
                            val fallback = stringResource(
                                if (photo.isVideo) R.string.footprint_book_open_video
                                else R.string.footprint_book_open_photo
                            )
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopStart) {
                                Box(
                                    modifier = (if (solo) Modifier.widthIn(max = 290.dp).fillMaxWidth().aspectRatio(0.88f)
                                    else Modifier.fillMaxWidth().aspectRatio(0.92f))
                                        .clip(PhotoPrint)
                                        .border(1.dp, gold.copy(alpha = 0.27f), PhotoPrint)
                                        .photoTransitionSource(photo.id)
                                        .clickable(role = Role.Button) { onOpen(photo) }
                                        .testTag("footprint_grid_media_${photo.id}")
                                ) {
                                    PhotoArtwork(
                                        photo,
                                        photo.caption?.takeIf { it.isNotBlank() } ?: fallback,
                                        modifier = Modifier.fillMaxSize(),
                                        downsampleTier = if (solo) ImageDownsampleTier.PREVIEW_CARD else ImageDownsampleTier.GRID_THUMB
                                    )
                                    if (photo.isFavorite) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(5.dp)
                                                .size(20.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(verm.copy(alpha = 0.90f))
                                                .border(0.8.dp, DecoPaperCream.copy(alpha = 0.45f), RoundedCornerShape(2.dp))
                                        ) {
                                            DecoIcon(
                                                kind = DecoIconKind.FAVORITE,
                                                color = DecoPaperCream,
                                                iconSize = 11.dp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
