package com.example.ui.screens.today

import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.data.smarttag.SmartCategory
import com.example.ui.FlipYearUiState
import com.example.ui.ReunionKind
import com.example.ui.TodayReunion
import com.example.ui.TodayTidy
import com.example.ui.TidyKind
import com.example.ui.components.DecoSunburst
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.PhotoMat
import com.example.ui.components.formatEditorialPhotoTitle
import com.example.ui.screens.issue.EditorialText
import com.example.ui.screens.issue.FittedArtText
import com.example.ui.screens.issue.TreasureSeal
import com.example.ui.screens.IssueLip
import com.example.ui.screens.chineseYearCount
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoInkDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoType
import com.example.ui.theme.LocalIsDarkTheme

private val OnPhoto = Color(0xFFF8F5EE)

@Composable
internal fun ReunionIssuePage(
    reunion: TodayReunion,
    onOpenPhoto: (PhotoItemEntity) -> Unit,
    onShuffle: () -> Unit,
    onMute: (String) -> Unit,
    nextTitle: Int,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val years = reunion.photos.map { it.year }.distinct().sorted()
    val numerals = stringResource(R.string.today_numerals)
    val title = when (reunion.kind) {
        ReunionKind.CHANCE -> stringResource(R.string.today_reunion_chance_title)
        ReunionKind.SCENE -> stringResource(
            R.string.today_reunion_theme_title,
            chineseYearCount(reunion.photos.size, numerals),
            reunion.category?.let { sceneNoun(it) }.orEmpty()
        )
        ReunionKind.PLACE -> stringResource(
            R.string.today_reunion_theme_title,
            chineseYearCount(reunion.photos.size, numerals),
            reunion.place.orEmpty()
        )
    }
    val subtitle = stringResource(R.string.today_reunion_subtitle, years.size, years.first(), years.last())
    Column(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().statusBarsPadding()
                .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 4.dp)
        ) {
            Text(
                text = title,
                fontFamily = DecoDisplayFontFamily,
                fontSize = 38.sp,
                lineHeight = 46.sp,
                color = DecoInkOnGround,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 48.dp).testTag("today_reunion_title")
            )
            Text(
                text = subtitle,
                style = DecoType.Reading.copy(fontSize = 14.sp, lineHeight = 20.sp),
                color = DecoInkOnGround.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
            )
            ReunionMosaic(reunion.photos, onOpenPhoto, Modifier.weight(1f).fillMaxWidth())
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 3.dp)
            ) {
                OutlinedButton(
                    onClick = onShuffle,
                    border = BorderStroke(1.dp, DecoInkOnGround.copy(alpha = 0.62f)),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("today_reunion_shuffle")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        tint = DecoInkOnGround,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.today_reunion_shuffle), style = DecoType.Action, color = DecoInkOnGround)
                }
                if (reunion.kind != ReunionKind.CHANCE) {
                    TextButton(
                        onClick = { onMute(reunion.themeKey) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("today_reunion_mute"),
                        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                            contentColor = DecoInkOnGround.copy(alpha = 0.72f)
                        )
                    ) {
                        Text(stringResource(R.string.today_reunion_mute), style = DecoType.Action)
                    }
                }
            }
        }
        IssueLip(nextTitle, onNext)
    }
}

@Composable
private fun ReunionMosaic(
    photos: List<PhotoItemEntity>,
    onOpenPhoto: (PhotoItemEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val smallRows = photos.drop(1).take(4).chunked(2)
        val heightRatio = 0.625f + 0.375f * smallRows.size
        val availableWidth = (maxHeight - 5.dp * smallRows.size.toFloat()) / heightRatio
        val mosaicWidth = minOf(maxWidth, availableWidth.coerceAtLeast(0.dp))
        Column(
            verticalArrangement = Arrangement.spacedBy(5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(mosaicWidth).align(Alignment.Center)
        ) {
            photos.firstOrNull()?.let { photo ->
                ReunionTile(photo, onOpenPhoto, Modifier.fillMaxWidth().aspectRatio(16f / 10f))
            }
            smallRows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { photo ->
                        ReunionTile(photo, onOpenPhoto, Modifier.weight(1f).aspectRatio(4f / 3f))
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ReunionTile(photo: PhotoItemEntity, onOpenPhoto: (PhotoItemEntity) -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(2.dp))
            .clickable(role = Role.Button, onClick = { onOpenPhoto(photo) })
    ) {
        PhotoArtwork(
            photo = photo,
            contentDescription = formatEditorialPhotoTitle(photo),
            contentScale = ContentScale.Crop,
            showFormatBadge = false,
            showVideoBadge = false,
            downsampleTier = ImageDownsampleTier.PREVIEW_CARD,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().height(30.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, DecoInkDeep.copy(alpha = 0.72f))
                    )
                )
        )
        Text(
            stringResource(R.string.today_reunion_tile_year, photo.year),
            fontFamily = DecoDataFontFamily,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            color = OnPhoto,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 7.dp, bottom = 5.dp)
                .testTag("today_reunion_year_${photo.id}")
        )
    }
}

@Composable
internal fun TidyIssuePage(
    tidy: TodayTidy,
    selectedIds: Set<Long>,
    currentKeepId: Long?,
    doneAction: String?,
    doneCount: Int,
    doneBytes: Long,
    onSelectIds: (Set<Long>) -> Unit,
    onSelectKeep: (Long) -> Unit,
    onTrash: (List<PhotoItemEntity>) -> Unit,
    onKeep: (List<PhotoItemEntity>) -> Unit,
    nextTitle: Int,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val keep = tidy.keep
    val selectedPhotos = tidy.candidates.filter { it.id in selectedIds }
    val selectedBytes = selectedPhotos.sumOf { it.fileSizeBytes }
    val line = stringResource(
        R.string.today_tidy_selection_line,
        selectedPhotos.size,
        Formatter.formatShortFileSize(context, selectedBytes)
    )
    Column(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().statusBarsPadding()
                .padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 2.dp)
        ) {
            if (doneAction != null) {
                TidyDone(doneAction, doneCount, doneBytes)
            } else {
                Text(
                    text = if (tidy.kind == TidyKind.BURST) {
                        stringResource(R.string.today_tidy_burst_title)
                    } else {
                        stringResource(R.string.today_tidy_screenshots_title, tidy.year, tidy.month, tidy.candidates.size)
                    },
                    fontFamily = DecoDisplayFontFamily,
                    fontSize = 30.sp,
                    lineHeight = 38.sp,
                    color = DecoInkOnGround,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (tidy.kind == TidyKind.BURST && keep != null) {
                        val placeDate = stringResource(R.string.today_burst_date, keep.month, keep.day)
                        val dateAndPlace = keep.locationName?.trim()?.takeIf(String::isNotEmpty)?.let {
                            stringResource(R.string.today_burst_date_place, placeDate, it)
                        } ?: placeDate
                        val times = tidy.candidates + keep
                        val seconds = ((times.maxOfOrNull { it.takenAtMillis } ?: keep.takenAtMillis) -
                            (times.minOfOrNull { it.takenAtMillis } ?: keep.takenAtMillis))
                            .div(1000L).coerceAtLeast(1L).toInt()
                        stringResource(R.string.today_tidy_burst_subtitle, dateAndPlace, seconds, times.size)
                    } else {
                        stringResource(R.string.today_tidy_screenshots_subtitle)
                    },
                    style = DecoType.Reading.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    color = DecoInkOnGround.copy(alpha = 0.72f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp, bottom = 5.dp)
                )
                if (tidy.kind == TidyKind.BURST && keep != null) {
                    BurstTidyContent(
                        tidy = tidy,
                        keep = keep,
                        currentKeepId = currentKeepId ?: keep.id,
                        onSelectKeep = onSelectKeep,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                } else {
                    ScreenshotTidyGrid(
                        candidates = tidy.candidates,
                        selectedIds = selectedIds,
                        onSelectIds = onSelectIds,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }
                Text(line, style = DecoType.Reading.copy(fontSize = 13.sp), color = DecoInkOnGround)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 3.dp)
                ) {
                    Button(
                        onClick = { onTrash(selectedPhotos) },
                        enabled = selectedPhotos.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DecoInkOnGround,
                            contentColor = DecoGround,
                            disabledContainerColor = DecoInkOnGround.copy(alpha = 0.24f),
                            disabledContentColor = DecoInkOnGround.copy(alpha = 0.48f)
                        ),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("today_tidy_trash")
                    ) {
                        Text(
                            stringResource(R.string.today_tidy_trash, selectedPhotos.size),
                            style = DecoType.Action,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = { onKeep(tidy.candidates + listOfNotNull(keep)) },
                        border = BorderStroke(1.dp, DecoInkOnGround.copy(alpha = 0.62f)),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("today_tidy_keep_all")
                    ) {
                        Text(stringResource(R.string.today_tidy_keep_all), style = DecoType.Action, color = DecoInkOnGround)
                    }
                }
                Text(
                    stringResource(R.string.today_tidy_undo_note),
                    style = DecoType.Meta.copy(fontSize = 11.sp),
                    color = DecoInkOnGround.copy(alpha = 0.64f),
                    modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                )
            }
        }
        IssueLip(nextTitle, onNext)
    }
}

@Composable
private fun BurstTidyContent(
    tidy: TodayTidy,
    keep: PhotoItemEntity,
    currentKeepId: Long,
    onSelectKeep: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val members = (tidy.candidates + keep).distinctBy { it.id }
    val chosen = members.firstOrNull { it.id == currentKeepId } ?: keep
    BoxWithConstraints(modifier.fillMaxSize()) {
        val aspectRatio = chosen.widthPx.takeIf { it > 0 }?.let { width ->
            chosen.heightPx.takeIf { it > 0 }?.let { height -> width.toFloat() / height }
        }
        val maxFrameHeight = (maxHeight - 104.dp).coerceAtLeast(1.dp)
        val frameHeight = aspectRatio?.let { minOf(maxFrameHeight, maxWidth / it) } ?: maxFrameHeight
        val frameWidth = aspectRatio?.let { frameHeight * it } ?: maxWidth
        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                Modifier.align(Alignment.CenterHorizontally)
                    .width(frameWidth)
                    .height(frameHeight)
                    .clip(RoundedCornerShape(2.dp))
                    .background(DecoGround)
                    .testTag("today_tidy_frame")
            ) {
                if (aspectRatio == null) PhotoMat(chosen, Modifier.fillMaxSize())
                PhotoArtwork(
                    photo = chosen,
                    contentDescription = formatEditorialPhotoTitle(chosen),
                    contentScale = ContentScale.Fit,
                    showFormatBadge = false,
                    showVideoBadge = false,
                    downsampleTier = ImageDownsampleTier.LIGHTBOX_FULL,
                    containerColor = Color.Transparent,
                    modifier = Modifier.fillMaxSize().then(
                        if (aspectRatio == null) Modifier.padding(5.dp) else Modifier
                    )
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().height(28.dp)
            ) {
                Text(
                    stringResource(R.string.today_tidy_keep_label),
                    style = DecoType.Action,
                    fontWeight = FontWeight.Bold,
                    color = DecoInkOnGround
                )
                Text(
                    stringResource(
                        if (chosen.bestInStackUserPinned || chosen.id != keep.id) {
                            R.string.today_tidy_reason_pinned
                        } else {
                            R.string.today_tidy_reason_quality
                        }
                    ),
                    style = DecoType.Meta,
                    color = DecoInkOnGround.copy(alpha = 0.68f)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.fillMaxWidth().height(76.dp)
                    .horizontalScroll(rememberScrollState())
            ) {
                members.forEach { photo ->
                    val selected = photo.id == chosen.id
                    val description = stringResource(
                        if (selected) R.string.today_tidy_thumb_keep_cd else R.string.today_tidy_thumb_candidate_cd,
                        formatEditorialPhotoTitle(photo)
                    )
                    Box(
                        Modifier.size(72.dp).clip(RoundedCornerShape(2.dp))
                            .clickable(role = Role.Button, onClick = { onSelectKeep(photo.id) })
                            .semantics { contentDescription = description }
                            .then(if (selected) Modifier.border(2.dp, DecoGold, RoundedCornerShape(2.dp)) else Modifier)
                            .testTag("today_tidy_thumb_${photo.id}")
                    ) {
                        PhotoArtwork(
                            photo = photo,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            showFormatBadge = false,
                            showVideoBadge = false,
                            downsampleTier = ImageDownsampleTier.PREVIEW_CARD,
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                alpha = if (selected) 1f else 0.62f
                            }
                        )
                        if (!selected) {
                            TidyRemoveMark(photo.id, Modifier.align(Alignment.BottomStart).padding(3.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreenshotTidyGrid(
    candidates: List<PhotoItemEntity>,
    selectedIds: Set<Long>,
    onSelectIds: (Set<Long>) -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = candidates.take(12)
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.padding(vertical = 2.dp)
    ) {
        visible.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f).fillMaxWidth()) {
                row.forEach { photo ->
                    val selected = photo.id in selectedIds
                    val state = stringResource(if (selected) R.string.today_selected else R.string.today_not_selected)
                    val description = stringResource(
                        R.string.today_tidy_thumb_screenshot_cd,
                        formatEditorialPhotoTitle(photo),
                        state
                    )
                    Box(
                        Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(2.dp))
                            .clickable(role = Role.Button, onClick = {
                                onSelectIds(if (selected) selectedIds - photo.id else selectedIds + photo.id)
                            })
                            .semantics { contentDescription = description }
                            .testTag("today_tidy_thumb_${photo.id}")
                    ) {
                        PhotoArtwork(
                            photo = photo,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            showFormatBadge = false,
                            showVideoBadge = false,
                            downsampleTier = ImageDownsampleTier.PREVIEW_CARD,
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                alpha = if (selected) 0.62f else 1f
                            }
                        )
                        if (selected) {
                            TidyRemoveMark(photo.id, Modifier.align(Alignment.BottomStart).padding(3.dp))
                        }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun TidyRemoveMark(photoId: Long, modifier: Modifier = Modifier) {
    Box(
        modifier.background(DecoInkOnGround.copy(alpha = 0.78f), RoundedCornerShape(2.dp))
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag("today_tidy_remove_mark_$photoId")
    ) {
        Text(
            stringResource(R.string.today_tidy_remove_mark),
            style = DecoType.Meta.copy(fontSize = 10.sp, lineHeight = 12.sp),
            color = DecoGround,
            maxLines = 1
        )
    }
}

@Composable
private fun TidyDone(action: String, count: Int, bytes: Long) {
    val context = LocalContext.current
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp)
    ) {
        Text(
            stringResource(if (action == "trash") R.string.today_tidy_done_title else R.string.today_tidy_done_kept_title),
            fontFamily = DecoDisplayFontFamily,
            fontSize = 34.sp,
            lineHeight = 44.sp,
            color = DecoInkOnGround
        )
        if (action == "trash") {
            Text(
                stringResource(R.string.today_tidy_done_moved, count, Formatter.formatShortFileSize(context, bytes)),
                style = DecoType.Reading,
                color = DecoInkOnGround.copy(alpha = 0.76f),
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
internal fun EndIssuePage(
    uiState: FlipYearUiState,
    viewedCount: Int,
    movedCount: Int,
    onOpenYearbook: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val newest = uiState.yearbooks.maxByOrNull { it.year }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.fillMaxSize().background(DecoGround).testTag("today_page_end_content")
    ) {
        Box(contentAlignment = Alignment.Center) {
            DecoSunburst(
                modifier = Modifier.size(width = 340.dp, height = 340.dp),
                opacity = if (isDark) 0.16f else 0.12f,
                fadeOut = true
            )
            if (newest != null) {
                Box(
                    Modifier.size(width = 196.dp, height = 272.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(DecoInkDeep)
                ) {
                    newest.coverPhoto?.let { cover ->
                        PhotoArtwork(
                            photo = cover,
                            contentDescription = stringResource(R.string.today_yearbook_cover_cd, newest.year),
                            contentScale = ContentScale.Crop,
                            showFormatBadge = false,
                            showVideoBadge = false,
                            downsampleTier = ImageDownsampleTier.PREVIEW_CARD,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Transparent, DecoInkDeep.copy(alpha = 0.88f))
                            )
                        )
                    )
                    FittedArtText(
                        text = newest.year.toString(),
                        baseStyle = EditorialText.serif(50.sp),
                        maxFontSize = 50.sp,
                        minFontSize = 24.sp,
                        color = Color.White,
                        plateInk = DecoGold,
                        modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                    )
                    if (newest.favoriteCount > 0) {
                        TreasureSeal(newest.favoriteCount, Modifier.align(Alignment.TopEnd).padding(9.dp))
                    }
                }
            }
        }
        Text(
            stringResource(R.string.today_end_title),
            fontFamily = DecoDisplayFontFamily,
            fontSize = 32.sp,
            color = DecoInkOnGround,
            modifier = Modifier.padding(top = 20.dp)
        )
        Text(
            stringResource(R.string.today_end_stats, viewedCount) +
                if (movedCount > 0) stringResource(R.string.today_end_moved, movedCount) else "",
            style = DecoType.Reading,
            color = DecoInkOnGround.copy(alpha = 0.76f),
            modifier = Modifier.padding(top = 6.dp, bottom = 18.dp)
        )
        Button(
            onClick = onOpenYearbook,
            colors = ButtonDefaults.buttonColors(containerColor = DecoInkOnGround, contentColor = DecoGround),
            modifier = Modifier.heightIn(min = 48.dp).testTag("today_end_open_yearbook")
        ) {
            Text(stringResource(R.string.today_end_open_yearbook, newest?.year ?: 0), style = DecoType.Action)
        }
    }
}

@Composable
private fun sceneNoun(category: SmartCategory): String = stringResource(
    when (category) {
        SmartCategory.FOOD -> R.string.today_scene_food
        SmartCategory.DRINK -> R.string.today_scene_drink
        SmartCategory.PET -> R.string.today_scene_pet
        SmartCategory.ANIMAL -> R.string.today_scene_animal
        SmartCategory.NATURE -> R.string.today_scene_nature
        SmartCategory.WATER -> R.string.today_scene_water
        SmartCategory.SNOW -> R.string.today_scene_snow
        SmartCategory.SUNSET -> R.string.today_scene_sunset
        SmartCategory.SKY -> R.string.today_scene_sky
        SmartCategory.CITY -> R.string.today_scene_city
        SmartCategory.NIGHT -> R.string.today_scene_night
        SmartCategory.FLOWER -> R.string.today_scene_flower
        SmartCategory.LANDMARK -> R.string.today_scene_landmark
        SmartCategory.SPORT -> R.string.today_scene_sport
        SmartCategory.ART -> R.string.today_scene_art
        SmartCategory.VEHICLE -> R.string.today_scene_vehicle
        else -> R.string.today_title_reunion
    }
)
