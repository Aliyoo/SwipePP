package com.example.ui.screens.today

import android.text.format.Formatter
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.sensor.rememberHapticEngine
import com.example.ui.LocalFloatingDockInset
import com.example.ui.TodayTidy
import com.example.ui.TidyKind
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.PhotoMat
import com.example.ui.components.formatEditorialPhotoTitle
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGoldOnPhoto
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoThemeScrim
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.LocalMotion

private val LoupeActionShape = RoundedCornerShape(3.dp)
private val OnLoupePhoto = Color(0xFFF8F5EE)

/**
 * Darkroom Light-Table & Sync-Zoom Loupe: reframes burst cleanup into a pro photographer's
 * contact-sheet loupe where zoom scale and pan coordinates stay synchronized across candidates.
 */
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
    onActivePhotoChanged: ((PhotoItemEntity) -> Unit)? = null,
    nextTitle: String? = null,
    onNext: (() -> Unit)? = null,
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
            val compactLayout = maxHeight <= 660.dp || LocalDensity.current.fontScale >= 1.15f
            val scrollState = rememberScrollState()
            var consumedInnerScrollInGesture by remember { mutableStateOf(false) }
            val compactNestedScroll = remember(scrollState) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if ((available.y < 0f && scrollState.value < scrollState.maxValue) ||
                            (available.y > 0f && scrollState.value > 0)
                        ) {
                            consumedInnerScrollInGesture = true
                        }
                        return Offset.Zero
                    }

                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource
                    ): Offset {
                        if (consumed.y != 0f) consumedInnerScrollInGesture = true
                        return if (consumedInnerScrollInGesture && available.y != 0f) {
                            Offset(0f, available.y)
                        } else {
                            Offset.Zero
                        }
                    }

                    override suspend fun onPreFling(available: Velocity): Velocity {
                        val shouldAbsorb = consumedInnerScrollInGesture
                        consumedInnerScrollInGesture = false
                        return if (shouldAbsorb) Velocity(0f, available.y) else Velocity.Zero
                    }

                    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                        consumedInnerScrollInGesture = false
                        return Velocity.Zero
                    }
                }
            }
            val bodyModifier = if (compactLayout) {
                Modifier.fillMaxWidth().nestedScroll(compactNestedScroll).verticalScroll(scrollState)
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
                        onOpenVault = onOpenVault,
                        modifier = if (compactLayout) {
                            Modifier.fillMaxWidth().padding(vertical = 32.dp)
                        } else {
                            Modifier.weight(1f).fillMaxWidth()
                        }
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
                        BurstDarkroomLoupe(
                            tidy = tidy,
                            keep = keep,
                            currentKeepId = currentKeepId ?: keep.id,
                            selectedIds = selectedIds,
                            onSelectKeep = onSelectKeep,
                            onInspectPhoto = { photo -> onInspectPhoto(members, photo) },
                            onActivePhotoChanged = onActivePhotoChanged,
                            modifier = if (compactLayout) {
                                Modifier.fillMaxWidth().height(360.dp)
                            } else {
                                Modifier.weight(1f).fillMaxWidth()
                            }
                        )
                    } else {
                        val visibleCandidates = tidy.candidates.take(12)
                        LaunchedEffect(visibleCandidates.firstOrNull()?.id) {
                            visibleCandidates.firstOrNull()?.let { onActivePhotoChanged?.invoke(it) }
                        }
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
                                shape = LoupeActionShape,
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
                            shape = LoupeActionShape,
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
                            shape = LoupeActionShape,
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
                if (nextTitle != null && onNext != null) {
                    TodayNextChapterCue(
                        nextTitle = nextTitle,
                        ink = DecoInkOnGround,
                        gold = DecoGold,
                        onClick = onNext
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BurstDarkroomLoupe(
    tidy: TodayTidy,
    keep: PhotoItemEntity,
    currentKeepId: Long,
    selectedIds: Set<Long>,
    onSelectKeep: (Long) -> Unit,
    onInspectPhoto: (PhotoItemEntity) -> Unit,
    onActivePhotoChanged: ((PhotoItemEntity) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalMotion.current.reduced
    val haptic = rememberHapticEngine()
    val members = (tidy.candidates + keep).distinctBy { it.id }
    val chosen = members.firstOrNull { it.id == currentKeepId } ?: keep
    LaunchedEffect(chosen.id) { onActivePhotoChanged?.invoke(chosen) }

    // Synchronized loupe zoom & normalized pan offset preserved across burst frames!
    var targetLoupeScale by remember { mutableFloatStateOf(1f) }
    var panFractionX by remember { mutableFloatStateOf(0f) }
    var panFractionY by remember { mutableFloatStateOf(0f) }
    val animatedScale by animateFloatAsState(
        targetValue = targetLoupeScale,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 220),
        label = "darkroom_loupe_scale"
    )
    val isZoomed = targetLoupeScale > 1.05f

    fun toggleLoupeZoom() {
        haptic.bookshelfDetent()
        if (isZoomed) {
            targetLoupeScale = 1f
            panFractionX = 0f
            panFractionY = 0f
        } else {
            targetLoupeScale = 2.4f
        }
    }

    val inspectLabel = stringResource(R.string.today_tidy_inspect_cd)
    val inspectButtonCd = stringResource(R.string.today_tidy_inspect_button_cd)
    val zoomButtonCd = stringResource(
        if (isZoomed) R.string.today_loupe_zoom_out_cd else R.string.today_loupe_zoom_in_cd
    )
    val frameShape = RoundedCornerShape(2.5.dp)

    BoxWithConstraints(modifier.fillMaxSize()) {
        val aspectRatio = chosen.widthPx.takeIf { it > 0 }?.let { width ->
            chosen.heightPx.takeIf { it > 0 }?.let { height -> width.toFloat() / height }
        }
        val maxFrameHeight = (maxHeight - 106.dp).coerceAtLeast(1.dp)
        val frameHeight = aspectRatio?.let { minOf(maxFrameHeight, maxWidth / it) } ?: maxFrameHeight
        val frameWidth = aspectRatio?.let { frameHeight * it } ?: maxWidth
        val density = LocalDensity.current
        val frameWidthPx = with(density) { frameWidth.toPx() }.coerceAtLeast(1f)
        val frameHeightPx = with(density) { frameHeight.toPx() }.coerceAtLeast(1f)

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
                    .clipToBounds()
                    .background(DecoMat)
                    .border(
                        width = if (isZoomed) 1.25.dp else 0.75.dp,
                        color = DecoGold.copy(alpha = if (isZoomed) 0.78f else 0.36f),
                        shape = frameShape
                    )
                    .combinedClickable(
                        role = Role.Button,
                        onClickLabel = inspectLabel,
                        onClick = { onInspectPhoto(chosen) },
                        onDoubleClick = ::toggleLoupeZoom
                    )
                    .then(
                        if (isZoomed) {
                            Modifier.pointerInput(frameWidthPx, frameHeightPx, targetLoupeScale) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val maxOffsetX = (frameWidthPx * (targetLoupeScale - 1f)) / 2f
                                    val maxOffsetY = (frameHeightPx * (targetLoupeScale - 1f)) / 2f
                                    if (maxOffsetX > 0f) {
                                        panFractionX = (panFractionX + dragAmount.x / maxOffsetX).coerceIn(-1f, 1f)
                                    }
                                    if (maxOffsetY > 0f) {
                                        panFractionY = (panFractionY + dragAmount.y / maxOffsetY).coerceIn(-1f, 1f)
                                    }
                                }
                            }
                        } else {
                            Modifier
                        }
                    )
                    .testTag("today_tidy_frame")
            ) {
                PhotoMat(
                    photo = chosen,
                    modifier = Modifier.fillMaxSize(),
                    testTag = "today_tidy_photo_mat"
                )
                Crossfade(
                    targetState = chosen,
                    animationSpec = tween(durationMillis = if (reducedMotion || isZoomed) 0 else 160),
                    label = "today_tidy_burst_hero"
                ) { activeChosen ->
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = animatedScale
                                scaleY = animatedScale
                                val maxTx = (size.width * (animatedScale - 1f)) / 2f
                                val maxTy = (size.height * (animatedScale - 1f)) / 2f
                                translationX = panFractionX * maxTx
                                translationY = panFractionY * maxTy
                            }
                    ) {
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

                // Sync-Zoom Loupe HUD pill (top-left)
                if (isZoomed) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button, onClick = ::toggleLoupeZoom)
                            .padding(start = 8.dp)
                            .testTag("today_loupe_sync_badge")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(LoupeActionShape)
                                .background(DecoThemeScrim.copy(alpha = 0.78f))
                                .border(0.85.dp, DecoGoldOnPhoto.copy(alpha = 0.75f), LoupeActionShape)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.today_loupe_sync_badge, targetLoupeScale),
                                fontFamily = DecoDataFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = DecoGoldOnPhoto
                            )
                            Text(
                                text = stringResource(R.string.today_loupe_reset),
                                fontFamily = DecoDataFontFamily,
                                fontSize = 10.sp,
                                color = OnLoupePhoto.copy(alpha = 0.84f)
                            )
                        }
                    }
                }

                // Loupe Zoom toggle + Fullscreen compare controls (top-right)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clickable(role = Role.Button, onClick = ::toggleLoupeZoom)
                            .semantics { contentDescription = zoomButtonCd }
                            .testTag("today_loupe_zoom_toggle")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(LoupeActionShape)
                                .background(
                                    if (isZoomed) DecoGold else DecoThemeScrim.copy(alpha = 0.56f)
                                )
                                .border(0.75.dp, DecoGoldOnPhoto.copy(alpha = 0.60f), LoupeActionShape)
                        ) {
                            DecoIcon(
                                kind = if (isZoomed) DecoIconKind.ZOOM_OUT else DecoIconKind.ZOOM_IN,
                                color = if (isZoomed) DecoThemeScrim else OnLoupePhoto,
                                iconSize = 14.dp
                            )
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clickable(role = Role.Button, onClick = { onInspectPhoto(chosen) })
                            .semantics { contentDescription = inspectButtonCd }
                            .testTag("today_tidy_inspect_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(LoupeActionShape)
                                .background(DecoThemeScrim.copy(alpha = 0.56f))
                                .border(0.75.dp, DecoGoldOnPhoto.copy(alpha = 0.50f), LoupeActionShape)
                        ) {
                            DecoIcon(
                                kind = DecoIconKind.FULLSCREEN,
                                color = OnLoupePhoto,
                                iconSize = 14.dp
                            )
                        }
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

            // Darkroom Contact-Sheet Filmstrip
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(76.dp)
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
                        Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(2.5.dp))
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
    onOpenVault: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = modifier.padding(horizontal = 4.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(bottom = 16.dp)
                .size(44.dp)
                .clip(LoupeActionShape)
                .background(DecoMat)
                .border(1.dp, DecoGold.copy(alpha = 0.55f), LoupeActionShape)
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
                        shape = LoupeActionShape,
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
                        shape = LoupeActionShape,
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
