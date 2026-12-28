package com.example.ui.screens.today

import android.text.format.Formatter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import com.example.ui.CalendarDay
import com.example.ui.FlipYearUiState
import com.example.ui.LocalFloatingDockInset
import com.example.ui.ReunionKind
import com.example.ui.TodayReunion
import com.example.ui.TodayTidy
import com.example.ui.TidyKind
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoSunburst
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.PhotoMat
import com.example.ui.components.formatEditorialPhotoTitle
import com.example.ui.screens.chineseYearCount
import com.example.ui.screens.issue.EditorialText
import com.example.ui.screens.issue.FittedArtText
import com.example.ui.screens.issue.TreasureSeal
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGoldOnPhoto
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoThemeScrim
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalMotion

private val OnPhoto = Color(0xFFF8F5EE)
private val DecoActionShape = RoundedCornerShape(3.dp)

@Composable
internal fun ReunionIssuePage(
    reunion: TodayReunion,
    onOpenPhoto: (PhotoItemEntity) -> Unit,
    onShuffle: () -> Unit,
    onMute: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalMotion.current.reduced
    val floatingDockInset = LocalFloatingDockInset.current
    val numerals = stringResource(R.string.today_numerals)
    Column(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 56.dp, bottom = 4.dp + floatingDockInset)
        ) {
            AnimatedContent(
                targetState = reunion,
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        (fadeIn(tween(240)) + scaleIn(initialScale = 0.985f, animationSpec = tween(240)))
                            .togetherWith(fadeOut(tween(150)))
                    }
                },
                contentKey = { "${it.themeKey}:${it.photos.joinToString(",") { p -> p.id.toString() }}" },
                label = "today_reunion_shuffle_transition",
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) { activeReunion ->
                val years = activeReunion.photos.map { it.year }.distinct().sorted()
                val kicker = when (activeReunion.kind) {
                    ReunionKind.PLACE -> stringResource(R.string.today_reunion_kicker_place)
                    ReunionKind.SCENE -> stringResource(R.string.today_reunion_kicker_scene)
                    ReunionKind.CHANCE -> stringResource(R.string.today_reunion_kicker_chance)
                }
                val title = when (activeReunion.kind) {
                    ReunionKind.CHANCE -> stringResource(R.string.today_reunion_chance_title)
                    ReunionKind.SCENE -> stringResource(
                        R.string.today_reunion_theme_title,
                        chineseYearCount(activeReunion.photos.size, numerals),
                        activeReunion.category?.let { sceneNoun(it) }.orEmpty()
                    )
                    ReunionKind.PLACE -> stringResource(
                        R.string.today_reunion_theme_title,
                        chineseYearCount(activeReunion.photos.size, numerals),
                        activeReunion.place.orEmpty()
                    )
                }
                val subtitle = stringResource(
                    R.string.today_reunion_subtitle,
                    years.size,
                    years.first(),
                    years.last()
                )
                Column(Modifier.fillMaxSize()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 4.dp)
                    ) {
                        Box(
                            Modifier
                                .width(14.dp)
                                .height(0.75.dp)
                                .background(DecoGold.copy(alpha = 0.72f))
                        )
                        Text(
                            text = kicker,
                            fontFamily = DecoDataFontFamily,
                            fontSize = 11.sp,
                            letterSpacing = 1.4.sp,
                            color = DecoGold
                        )
                    }
                    Text(
                        text = title,
                        fontFamily = DecoDisplayFontFamily,
                        fontSize = 36.sp,
                        lineHeight = 44.sp,
                        color = DecoInkOnGround,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("today_reunion_title")
                    )
                    Text(
                        text = subtitle,
                        style = DecoType.Reading.copy(fontSize = 14.sp, lineHeight = 20.sp),
                        color = DecoInkOnGround.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
                    )
                    ReunionMosaic(activeReunion.photos, onOpenPhoto, Modifier.weight(1f).fillMaxWidth())
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                OutlinedButton(
                    onClick = onShuffle,
                    shape = DecoActionShape,
                    border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.65f)),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("today_reunion_shuffle")
                ) {
                    DecoIcon(
                        kind = DecoIconKind.REFRESH,
                        color = DecoGold,
                        iconSize = 16.dp
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(stringResource(R.string.today_reunion_shuffle), style = DecoType.Action, color = DecoInkOnGround)
                }
                if (reunion.kind != ReunionKind.CHANCE) {
                    TextButton(
                        onClick = { onMute(reunion.themeKey) },
                        shape = DecoActionShape,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("today_reunion_mute"),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = DecoInkOnGround.copy(alpha = 0.72f)
                        )
                    ) {
                        Text(stringResource(R.string.today_reunion_mute), style = DecoType.Action)
                    }
                }
            }
        }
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
        val availableWidth = (maxHeight - 6.dp * smallRows.size.toFloat()) / heightRatio
        val mosaicWidth = minOf(maxWidth, availableWidth.coerceAtLeast(0.dp))
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(mosaicWidth).align(Alignment.Center)
        ) {
            photos.firstOrNull()?.let { photo ->
                ReunionTile(photo, onOpenPhoto, Modifier.fillMaxWidth().aspectRatio(16f / 10f))
            }
            smallRows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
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
    val scrim = DecoThemeScrim
    val tileShape = RoundedCornerShape(2.5.dp)
    Box(
        modifier
            .clip(tileShape)
            .border(0.75.dp, DecoGold.copy(alpha = 0.24f), tileShape)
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
            Modifier.align(Alignment.BottomStart).fillMaxWidth().height(32.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, scrim.copy(alpha = 0.80f))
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
        if (photo.isFavorite) {
            val favCd = stringResource(R.string.today_reunion_favorited_cd)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(20.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(DecoVerm.copy(alpha = 0.90f))
                    .semantics { contentDescription = favCd }
                    .testTag("today_reunion_fav_${photo.id}")
            ) {
                DecoIcon(
                    kind = DecoIconKind.FAVORITE,
                    color = DecoPaperCream,
                    selected = true,
                    iconSize = 11.dp
                )
            }
        }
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
    onInspectPhoto: (List<PhotoItemEntity>, PhotoItemEntity) -> Unit = { _, _ -> },
    onUndo: (() -> Unit)? = null,
    onOpenVault: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val floatingDockInset = LocalFloatingDockInset.current
    val keep = tidy.keep
    val selectedPhotos = tidy.candidates.filter { it.id in selectedIds }
    val selectedBytes = selectedPhotos.sumOf { it.fileSizeBytes }
    val line = stringResource(
        R.string.today_tidy_selection_line,
        selectedPhotos.size,
        Formatter.formatShortFileSize(context, selectedBytes)
    )
    Column(modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val compactLayout = maxHeight < 640.dp || LocalDensity.current.fontScale >= 1.15f
            val bodyModifier = if (compactLayout) {
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            } else {
                Modifier.fillMaxSize()
            }
            Column(
                modifier = bodyModifier
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 56.dp, bottom = 4.dp + floatingDockInset)
                    .testTag("today_tidy_scroll")
            ) {
            if (doneAction != null) {
                TidyDone(
                    action = doneAction,
                    count = doneCount,
                    bytes = doneBytes,
                    onUndo = onUndo,
                    onOpenVault = onOpenVault
                )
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
                    modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                )
                if (tidy.kind == TidyKind.BURST && keep != null) {
                    val members = (tidy.candidates + keep).distinctBy { it.id }
                    BurstTidyContent(
                        tidy = tidy,
                        keep = keep,
                        currentKeepId = currentKeepId ?: keep.id,
                        selectedIds = selectedIds,
                        onSelectKeep = onSelectKeep,
                        onInspectPhoto = { photo -> onInspectPhoto(members, photo) },
                        modifier = if (compactLayout) {
                            Modifier.fillMaxWidth().height(360.dp)
                        } else {
                            Modifier.weight(1f).fillMaxWidth()
                        }
                    )
                } else {
                    val visibleCandidates = tidy.candidates.take(12)
                    val gridRows = ((visibleCandidates.size + 3) / 4).coerceAtLeast(1)
                    val compactGridHeight = 96.dp * gridRows + 4.dp
                    val allVisibleSelected = visibleCandidates.isNotEmpty() &&
                        visibleCandidates.all { it.id in selectedIds }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.today_tidy_screenshot_inspect_hint),
                            style = DecoType.Meta.copy(fontSize = 11.sp),
                            color = DecoInkOnGround.copy(alpha = 0.62f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                if (allVisibleSelected) {
                                    onSelectIds(emptySet())
                                } else {
                                    onSelectIds(visibleCandidates.map { it.id }.toSet())
                                }
                            },
                            shape = DecoActionShape,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("today_tidy_select_all_toggle")
                        ) {
                            Text(
                                text = stringResource(
                                    if (allVisibleSelected) R.string.today_tidy_deselect_all
                                    else R.string.today_tidy_select_all
                                ),
                                style = DecoType.Meta.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                color = DecoGold
                            )
                        }
                    }
                    ScreenshotTidyGrid(
                        candidates = visibleCandidates,
                        selectedIds = selectedIds,
                        onSelectIds = onSelectIds,
                        onInspectPhoto = { photo -> onInspectPhoto(visibleCandidates, photo) },
                        modifier = if (compactLayout) {
                            Modifier.fillMaxWidth().height(compactGridHeight)
                        } else {
                            Modifier.weight(1f).fillMaxWidth()
                        }
                    )
                }
                Text(
                    text = line,
                    style = DecoType.Reading.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                    color = DecoInkOnGround,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                ) {
                    Button(
                        onClick = { onTrash(selectedPhotos) },
                        enabled = selectedPhotos.isNotEmpty(),
                        shape = DecoActionShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DecoVerm,
                            contentColor = DecoPaperCream,
                            disabledContainerColor = DecoVerm.copy(alpha = 0.24f),
                            disabledContentColor = DecoInkOnGround.copy(alpha = 0.45f)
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
                        shape = DecoActionShape,
                        border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.65f)),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("today_tidy_keep_all")
                    ) {
                        Text(stringResource(R.string.today_tidy_keep_all), style = DecoType.Action, color = DecoInkOnGround)
                    }
                }
                Text(
                    stringResource(R.string.today_tidy_undo_note),
                    style = DecoType.Meta.copy(fontSize = 11.sp),
                    color = DecoInkOnGround.copy(alpha = 0.64f),
                    modifier = Modifier.padding(top = 3.dp, bottom = 2.dp)
                )
            }
        }
        }
    }
}

@Composable
private fun BurstTidyContent(
    tidy: TodayTidy,
    keep: PhotoItemEntity,
    currentKeepId: Long,
    selectedIds: Set<Long>,
    onSelectKeep: (Long) -> Unit,
    onInspectPhoto: (PhotoItemEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalMotion.current.reduced
    val members = (tidy.candidates + keep).distinctBy { it.id }
    val chosen = members.firstOrNull { it.id == currentKeepId } ?: keep
    val inspectLabel = stringResource(R.string.today_tidy_inspect_cd)
    val inspectButtonCd = stringResource(R.string.today_tidy_inspect_button_cd)
    val frameShape = RoundedCornerShape(2.5.dp)
    BoxWithConstraints(modifier.fillMaxSize()) {
        val aspectRatio = chosen.widthPx.takeIf { it > 0 }?.let { width ->
            chosen.heightPx.takeIf { it > 0 }?.let { height -> width.toFloat() / height }
        }
        val maxFrameHeight = (maxHeight - 106.dp).coerceAtLeast(1.dp)
        val frameHeight = aspectRatio?.let { minOf(maxFrameHeight, maxWidth / it) } ?: maxFrameHeight
        val frameWidth = aspectRatio?.let { frameHeight * it } ?: maxWidth
        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(frameWidth)
                    .height(frameHeight)
                    .clip(frameShape)
                    .background(DecoMat)
                    .border(0.75.dp, DecoGold.copy(alpha = 0.34f), frameShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = inspectLabel,
                        onClick = { onInspectPhoto(chosen) }
                    )
                    .testTag("today_tidy_frame")
            ) {
                Crossfade(
                    targetState = chosen,
                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180),
                    label = "today_tidy_burst_hero"
                ) { activeChosen ->
                    Box(Modifier.fillMaxSize()) {
                        if (aspectRatio == null) PhotoMat(activeChosen, Modifier.fillMaxSize())
                        PhotoArtwork(
                            photo = activeChosen,
                            contentDescription = formatEditorialPhotoTitle(activeChosen),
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
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(48.dp)
                        .clickable(role = Role.Button, onClick = { onInspectPhoto(chosen) })
                        .semantics { contentDescription = inspectButtonCd }
                        .testTag("today_tidy_inspect_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(DecoThemeScrim.copy(alpha = 0.56f))
                            .border(0.75.dp, DecoGoldOnPhoto.copy(alpha = 0.50f), RoundedCornerShape(3.dp))
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.FULLSCREEN,
                            color = OnPhoto,
                            iconSize = 14.dp
                        )
                    }
                }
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
                    color = DecoGold
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.fillMaxWidth().height(76.dp)
                    .horizontalScroll(rememberScrollState())
            ) {
                members.forEach { photo ->
                    val isKeep = photo.id == chosen.id
                    val markedForRemoval = !isKeep && photo.id in selectedIds
                    val isProtected = !isKeep && !markedForRemoval
                    val description = stringResource(
                        if (isKeep) R.string.today_tidy_thumb_keep_cd else R.string.today_tidy_thumb_candidate_cd,
                        formatEditorialPhotoTitle(photo)
                    )
                    Box(
                        Modifier.size(72.dp).clip(RoundedCornerShape(2.5.dp))
                            .clickable(role = Role.Button, onClick = { onSelectKeep(photo.id) })
                            .semantics { contentDescription = description }
                            .then(if (isKeep) Modifier.border(2.dp, DecoGold, RoundedCornerShape(2.5.dp)) else Modifier)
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
                                alpha = if (markedForRemoval) 0.60f else 1f
                            }
                        )
                        if (isKeep) {
                            Box(
                                Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(3.dp)
                                    .background(DecoGold, RoundedCornerShape(2.dp))
                                    .padding(horizontal = 4.dp, vertical = 1.5.dp)
                            ) {
                                Text(
                                    stringResource(R.string.today_tidy_keep_badge),
                                    style = DecoType.Meta.copy(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold),
                                    color = DecoThemeScrim,
                                    maxLines = 1
                                )
                            }
                        } else if (markedForRemoval) {
                            TidyRemoveMark(photo.id, Modifier.align(Alignment.BottomStart).padding(3.dp))
                        } else if (isProtected) {
                            TidyProtectedMark(photo.id, Modifier.align(Alignment.BottomStart).padding(3.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ScreenshotTidyGrid(
    candidates: List<PhotoItemEntity>,
    selectedIds: Set<Long>,
    onSelectIds: (Set<Long>) -> Unit,
    onInspectPhoto: (PhotoItemEntity) -> Unit,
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
                        Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(2.5.dp))
                            .border(
                                width = if (selected) 1.dp else 0.5.dp,
                                color = if (selected) DecoVerm.copy(alpha = 0.72f) else DecoGold.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(2.5.dp)
                            )
                            .combinedClickable(
                                role = Role.Button,
                                onClick = {
                                    onSelectIds(if (selected) selectedIds - photo.id else selectedIds + photo.id)
                                },
                                onLongClick = { onInspectPhoto(photo) }
                            )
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
                                alpha = if (selected) 0.60f else 1f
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
        modifier.background(DecoVerm.copy(alpha = 0.90f), RoundedCornerShape(2.dp))
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag("today_tidy_remove_mark_$photoId")
    ) {
        Text(
            stringResource(R.string.today_tidy_remove_mark),
            style = DecoType.Meta.copy(fontSize = 10.sp, lineHeight = 12.sp),
            color = DecoPaperCream,
            maxLines = 1
        )
    }
}

@Composable
private fun TidyProtectedMark(photoId: Long, modifier: Modifier = Modifier) {
    Box(
        modifier.background(DecoThemeScrim.copy(alpha = 0.80f), RoundedCornerShape(2.dp))
            .border(0.75.dp, DecoGoldOnPhoto.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag("today_tidy_protected_mark_$photoId")
    ) {
        Text(
            stringResource(R.string.today_tidy_protected_label),
            style = DecoType.Meta.copy(fontSize = 10.sp, lineHeight = 12.sp),
            color = DecoGoldOnPhoto,
            maxLines = 1
        )
    }
}

@Composable
private fun TidyDone(
    action: String,
    count: Int,
    bytes: Long,
    onUndo: (() -> Unit)? = null,
    onOpenVault: (() -> Unit)? = null
) {
    val context = LocalContext.current
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(bottom = 16.dp)
                .size(44.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(DecoMat)
                .border(1.dp, DecoGold.copy(alpha = 0.55f), RoundedCornerShape(3.dp))
        ) {
            DecoIcon(
                kind = DecoIconKind.CHECK_CIRCLE,
                color = DecoGold,
                iconSize = 22.dp
            )
        }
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
                color = DecoInkOnGround.copy(alpha = 0.78f),
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        if (onUndo != null || (action == "trash" && onOpenVault != null)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 20.dp)
            ) {
                if (onUndo != null) {
                    OutlinedButton(
                        onClick = onUndo,
                        shape = DecoActionShape,
                        border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.65f)),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("today_tidy_undo_button")
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.UNDO,
                            color = DecoGold,
                            iconSize = 15.dp
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.today_tidy_undo),
                            style = DecoType.Action,
                            color = DecoInkOnGround
                        )
                    }
                }
                if (action == "trash" && onOpenVault != null) {
                    TextButton(
                        onClick = onOpenVault,
                        shape = DecoActionShape,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("today_tidy_open_vault_button"),
                        colors = ButtonDefaults.textButtonColors(contentColor = DecoGold)
                    ) {
                        Text(stringResource(R.string.today_tidy_open_vault), style = DecoType.Action)
                    }
                }
            }
        }
        Text(
            text = stringResource(R.string.today_tidy_done_next_hint),
            style = DecoType.Meta.copy(fontSize = 11.sp),
            color = DecoInkOnGround.copy(alpha = 0.54f),
            modifier = Modifier.padding(top = 18.dp)
        )
    }
}

@Composable
internal fun EndIssuePage(
    uiState: FlipYearUiState,
    viewedCount: Int,
    movedCount: Int,
    onOpenYearbook: () -> Unit,
    favoritedCount: Int = 0,
    savedBytes: Long = 0L,
    today: CalendarDay = CalendarDay.today(),
    onBackToCover: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val floatingDockInset = LocalFloatingDockInset.current
    val scrim = DecoThemeScrim
    val newest = uiState.yearbooks.maxByOrNull { it.year }
    val statsLine = buildString {
        append(stringResource(R.string.today_end_stats, viewedCount))
        if (favoritedCount > 0) {
            append(stringResource(R.string.today_end_favorited, favoritedCount))
        }
        if (movedCount > 0) {
            append(stringResource(R.string.today_end_moved, movedCount))
            if (savedBytes > 0L) {
                append(stringResource(R.string.today_end_saved, Formatter.formatShortFileSize(context, savedBytes)))
            }
        }
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxSize()
            .background(DecoGround)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = floatingDockInset)
            .testTag("today_page_end_content")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 12.dp)
        ) {
            Box(
                Modifier
                    .size(4.5.dp)
                    .rotate(45f)
                    .background(DecoGold.copy(alpha = 0.72f))
            )
            Text(
                text = stringResource(R.string.today_end_colophon_date, today.year, today.month, today.day),
                fontFamily = DecoDataFontFamily,
                fontSize = 11.sp,
                letterSpacing = 1.6.sp,
                color = DecoGold.copy(alpha = 0.86f)
            )
            Box(
                Modifier
                    .size(4.5.dp)
                    .rotate(45f)
                    .background(DecoGold.copy(alpha = 0.72f))
            )
        }
        Box(contentAlignment = Alignment.Center) {
            DecoSunburst(
                modifier = Modifier.size(width = 320.dp, height = 320.dp),
                opacity = if (isDark) 0.16f else 0.12f,
                fadeOut = true
            )
            if (newest != null) {
                val coverShape = RoundedCornerShape(3.dp)
                Box(
                    Modifier
                        .size(width = 192.dp, height = 266.dp)
                        .graphicsLayer { rotationZ = -1.6f }
                        .shadow(
                            elevation = if (isDark) 12.dp else 8.dp,
                            shape = coverShape,
                            ambientColor = scrim.copy(alpha = 0.40f),
                            spotColor = scrim.copy(alpha = 0.45f)
                        )
                        .clip(coverShape)
                        .background(DecoGroundDeep)
                        .border(1.dp, DecoGold.copy(alpha = 0.48f), coverShape)
                        .clickable(role = Role.Button, onClick = onOpenYearbook)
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
                                listOf(Color.Transparent, Color.Transparent, scrim.copy(alpha = 0.88f))
                            )
                        )
                    )
                    FittedArtText(
                        text = newest.year.toString(),
                        baseStyle = EditorialText.serif(50.sp),
                        maxFontSize = 50.sp,
                        minFontSize = 24.sp,
                        color = DecoPaperCream,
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
            modifier = Modifier.padding(top = 16.dp)
        )
        Text(
            text = statsLine,
            style = DecoType.Reading,
            color = DecoInkOnGround.copy(alpha = 0.78f),
            modifier = Modifier.padding(top = 6.dp, bottom = 18.dp)
        )
        Button(
            onClick = onOpenYearbook,
            shape = DecoActionShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier.heightIn(min = 48.dp).testTag("today_end_open_yearbook")
        ) {
            Text(
                if (newest != null) {
                    stringResource(R.string.today_end_open_yearbook, newest.year)
                } else {
                    stringResource(R.string.today_end_open_yearbooks)
                },
                style = DecoType.Action
            )
        }
        if (onBackToCover != null) {
            TextButton(
                onClick = onBackToCover,
                shape = DecoActionShape,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .heightIn(min = 48.dp)
                    .testTag("today_end_back_to_cover"),
                colors = ButtonDefaults.textButtonColors(contentColor = DecoInkOnGround.copy(alpha = 0.72f))
            ) {
                DecoIcon(
                    kind = DecoIconKind.ARROW_UP,
                    color = DecoGold,
                    iconSize = 14.dp
                )
                Spacer(Modifier.width(5.dp))
                Text(stringResource(R.string.today_end_back_to_cover), style = DecoType.Action)
            }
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
