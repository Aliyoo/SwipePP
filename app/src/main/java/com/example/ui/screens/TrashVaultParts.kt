package com.example.ui.screens

import com.example.ui.theme.MotionTokens
import com.example.ui.screens.issue.ArtText
import com.example.ui.screens.issue.DoubleRule
import com.example.ui.screens.issue.EditorialText
import com.example.ui.screens.issue.MonoLine
import com.example.ui.screens.issue.HairRule
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import com.example.ui.components.photoTransitionSource
import com.example.ui.screens.issue.pad2
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.MediaAccessLevel
import com.example.data.canPurge
import com.example.data.PhotoItemEntity
import com.example.data.TrashSource
import com.example.sensor.rememberHapticEngine
import com.example.ui.FlipYearUiState
import com.example.ui.domain.VaultPurgeOutcome
import com.example.ui.domain.vaultPurgeOutcome
import com.example.ui.LocalFloatingDockInset
import com.example.ui.components.DecoBackLink
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.PhotoDetailLightbox
import com.example.ui.components.daysStagedInVault
import com.example.ui.components.formatStorageSize
import com.example.ui.components.formatVaultStagedLabel
import com.example.ui.components.DecoSheetDragHandle
import com.example.ui.components.decoPaperGroundBackground
import com.example.ui.components.modalSheetTopClearance
import com.example.ui.components.isMachineGeneratedFilename
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.LocalIsDarkTheme

/*
 * 撤稿页的零件：永久删除确认单、撤稿行、按钮和底纹。从 TrashVaultScreen.kt 拆出。
 */

internal enum class VaultPurgeGroup {
    SAMPLE,
    COMPRESSION_ORIGINAL,
    LIVE_PHOTO,
    VIDEO,
    PHOTO
}

@Composable
internal fun VaultPurgeGroup.displayLabel(): String = stringResource(
    when (this) {
        VaultPurgeGroup.SAMPLE -> R.string.vault_group_sample
        VaultPurgeGroup.COMPRESSION_ORIGINAL -> R.string.vault_group_compression_original
        VaultPurgeGroup.LIVE_PHOTO -> R.string.vault_group_live_photo
        VaultPurgeGroup.VIDEO -> R.string.vault_group_video
        VaultPurgeGroup.PHOTO -> R.string.vault_group_photo
    }
)

internal fun PhotoItemEntity.vaultPurgeGroup(): VaultPurgeGroup = when {
    isSample -> VaultPurgeGroup.SAMPLE
    trashSourceKind == TrashSource.COMPRESSION_ORIGINAL -> VaultPurgeGroup.COMPRESSION_ORIGINAL
    isLivePhoto -> VaultPurgeGroup.LIVE_PHOTO
    isVideo -> VaultPurgeGroup.VIDEO
    else -> VaultPurgeGroup.PHOTO
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VaultPurgeConfirmationSheet(
    initialTargets: List<PhotoItemEntity>,
    initialSelectedIds: Set<Long>?,
    mediaAccess: MediaAccessLevel,
    onDismiss: () -> Unit,
    onPreview: (PhotoItemEntity, Set<Long>, Set<Long>) -> Unit,
    onConfirm: (List<PhotoItemEntity>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetTargetIds = remember { initialTargets.map { it.id }.toSet() }
    val eligibleIds = initialTargets.filter { it.canPurge }.mapTo(HashSet()) { it.id }
    var sheetSelectedIds by remember { mutableStateOf(initialSelectedIds?.intersect(eligibleIds) ?: eligibleIds) }
    val sheetTargets = initialTargets.filter { it.id in sheetTargetIds }

    val selectedTargets = sheetTargets.filter { it.canPurge && it.id in sheetSelectedIds }
    val selectedBytes = selectedTargets.filterNot { it.isSample }.sumOf { it.fileSizeBytes }
    val deviceTargetCount = selectedTargets.count { !it.isSample }
    val sampleTargetCount = selectedTargets.size - deviceTargetCount
    // A selected-only grant cannot prove a deleted file is absent from MediaStore.
    val requiresFullAccess = deviceTargetCount > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        mediaAccess != MediaAccessLevel.FULL
    val realPhotoCount = selectedTargets.count { !it.isSample && !it.isVideo }
    val realVideoCount = selectedTargets.count { !it.isSample && it.isVideo }
    val outcome = vaultPurgeOutcome(deviceTargetCount, sampleTargetCount, Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
    val isSampleOnly = outcome == VaultPurgeOutcome.DEMO_ONLY
    val isMixedSelection = outcome == VaultPurgeOutcome.MIXED_SYSTEM || outcome == VaultPurgeOutcome.MIXED_LEGACY
    val isPermanentDelete = outcome == VaultPurgeOutcome.SYSTEM || outcome == VaultPurgeOutcome.LEGACY ||
        outcome == VaultPurgeOutcome.MIXED_SYSTEM || outcome == VaultPurgeOutcome.MIXED_LEGACY
    val outcomeIcon = when {
        isPermanentDelete -> DecoIconKind.DELETE_FOREVER
        isSampleOnly -> DecoIconKind.PHOTO_LIBRARY
        deviceTargetCount > 0 -> DecoIconKind.VAULT
        else -> DecoIconKind.INFO
    }
    val outcomeTitle = when {
        selectedTargets.isEmpty() -> R.string.vault_purge_none_selected
        isMixedSelection -> R.string.vault_mixed_title
        isPermanentDelete -> R.string.vault_confirm_permanent_delete
        isSampleOnly -> R.string.vault_purge_remove_samples
        else -> R.string.vault_purge_move_to_system_trash
    }
    val outcomeAction = when {
        selectedTargets.isEmpty() -> R.string.vault_purge_none_selected
        isMixedSelection -> R.string.vault_mixed_system_action
        isPermanentDelete -> R.string.vault_purge_permanent_delete_action
        isSampleOnly -> R.string.vault_purge_remove_samples
        else -> R.string.vault_purge_move_to_system_trash
    }

    val groupedTargets = remember(sheetTargets) { sheetTargets.groupBy { it.vaultPurgeGroup() } }
    val orderedGroups = remember(groupedTargets) {
        listOf(
            VaultPurgeGroup.SAMPLE,
            VaultPurgeGroup.COMPRESSION_ORIGINAL,
            VaultPurgeGroup.LIVE_PHOTO,
            VaultPurgeGroup.VIDEO,
            VaultPurgeGroup.PHOTO
        ).mapNotNull { group -> groupedTargets[group]?.let { group to it } }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DecoMat,
        shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
        dragHandle = { DecoSheetDragHandle() },
        modifier = Modifier
            .modalSheetTopClearance()
            .testTag("vault_purge_confirmation_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DecoIcon(
                        kind = outcomeIcon,
                        color = if (isPermanentDelete) DecoVerm else DecoGold,
                        iconSize = 24.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(outcomeTitle),
                        style = DecoType.Sheet,
                        color = DecoInkOnGround
                    )
                }
                if (selectedTargets.isNotEmpty()) Text(
                    text = (if (isSampleOnly) {
                        stringResource(R.string.vault_sample_count_no_space, sampleTargetCount)
                    } else {
                        stringResource(R.string.vault_purge_selection_summary, selectedTargets.size, formatStorageSize(selectedBytes))
                    }) +
                        (if (realPhotoCount > 0) stringResource(R.string.vault_purge_photo_count_fragment, realPhotoCount) else "") +
                        (if (realVideoCount > 0) stringResource(R.string.vault_purge_video_count_fragment, realVideoCount) else "") +
                        (if (sampleTargetCount > 0 && !isSampleOnly) stringResource(R.string.vault_purge_sample_count_fragment, sampleTargetCount) else ""),
                    fontFamily = DecoDataFontFamily,
                    fontSize = 12.sp,
                    color = DecoInkOnGround.copy(alpha = 0.68f)
                )
                Text(
                    modifier = if (requiresFullAccess) Modifier.testTag("vault_purge_full_access_required") else Modifier,
                    text = when {
                        selectedTargets.isEmpty() -> stringResource(R.string.vault_purge_none_selected_explanation)
                        requiresFullAccess -> stringResource(R.string.vault_purge_full_access_required)
                        isPermanentDelete && isMixedSelection ->
                            stringResource(R.string.vault_purge_mixed_explanation, deviceTargetCount, sampleTargetCount)
                        isPermanentDelete && Build.VERSION.SDK_INT < Build.VERSION_CODES.R ->
                            stringResource(R.string.vault_purge_legacy_explanation)
                        isSampleOnly -> stringResource(R.string.vault_purge_sample_only_explanation)
                        else -> stringResource(R.string.vault_purge_system_trash_explanation)
                    },
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = DecoInkOnGround.copy(alpha = 0.76f)
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 380.dp)
                    .testTag("vault_purge_sheet_list"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                orderedGroups.forEach { (group, groupItems) ->
                    item(key = "purge_group_${group.name}") {
                        Text(
                            text = stringResource(R.string.vault_purge_group_count, group.displayLabel(), groupItems.size),
                            style = DecoType.Meta,
                            color = DecoGold,
                            modifier = Modifier.padding(top = 6.dp, bottom = 3.dp)
                        )
                    }
                    items(groupItems, key = { it.id }) { photo ->
                        val isSelected = photo.canPurge && photo.id in sheetSelectedIds
                        VaultPurgeConfirmationRow(
                            photo = photo,
                            groupLabel = group.displayLabel(),
                            isSelected = isSelected,
                            onToggle = {
                                sheetSelectedIds = if (isSelected) {
                                    sheetSelectedIds - photo.id
                                } else {
                                    sheetSelectedIds + photo.id
                                }
                            },
                            onPreview = { onPreview(photo, sheetTargets.map { it.id }.toSet(), sheetSelectedIds) }
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                VaultDecoVermilionButton(
                    title = if (isPermanentDelete && !isMixedSelection)
                        stringResource(R.string.vault_purge_permanent_count, deviceTargetCount) else stringResource(outcomeAction),
                    leadingIconKind = outcomeIcon,
                    enabled = selectedTargets.isNotEmpty() && !requiresFullAccess,
                    danger = isPermanentDelete,
                    wrapTitle = true,
                    onClick = { onConfirm(selectedTargets) },
                    modifier = Modifier.fillMaxWidth().testTag("vault_dialog_confirm_purge")
                )
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("vault_purge_sheet_cancel")
                ) {
                    Text(stringResource(R.string.action_cancel), style = DecoType.Action,
                        color = DecoInkOnGround.copy(alpha = 0.8f))
                }
            }
        }
    }
}

@Composable
internal fun VaultPurgeConfirmationRow(
    photo: PhotoItemEntity,
    groupLabel: String,
    isSelected: Boolean,
    onToggle: () -> Unit,
    onPreview: () -> Unit
) {
    val videoTitle = stringResource(R.string.vault_media_video_title, photo.year, photo.month, photo.day)
    val photoTitle = stringResource(R.string.vault_media_photo_title, photo.year, photo.month, photo.day)
    val title = photo.caption.ifBlank {
        if (photo.isVideo) videoTitle else photoTitle
    }
    val disabledReason = if (photo.motionPhotoKind == com.example.data.MotionPhotoType.PAIRED)
        stringResource(R.string.vault_pair_protected) else stringResource(R.string.vault_invalid_target)
    val stateLabel = if (!photo.canPurge) disabledReason else if (isSelected) stringResource(R.string.vault_selected) else stringResource(R.string.vault_unselected)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(VaultDecoShape)
            .background(if (isSelected) DecoGold.copy(alpha = 0.10f) else Color.Transparent)
            .clickable(enabled = photo.canPurge, role = Role.Checkbox, onClick = onToggle)
            .semantics(mergeDescendants = true) {
                contentDescription = "$stateLabel，$groupLabel，$title，${formatStorageSize(photo.fileSizeBytes)}"
            }
            .padding(horizontal = 6.dp, vertical = 5.dp)
            .testTag("vault_purge_row_${photo.id}")
    ) {
        PhotoArtwork(
            photo = photo,
            contentDescription = null,
            modifier = Modifier
                .size(54.dp)
                .clip(VaultTileShape),
            targetSizePx = 162
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = DecoType.Heading,
                color = DecoInkOnGround.copy(alpha = if (isSelected) 1f else 0.56f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (photo.canPurge) "$groupLabel · ${formatStorageSize(photo.fileSizeBytes)}" else disabledReason,
                fontFamily = DecoDataFontFamily,
                fontSize = 11.sp,
                color = DecoInkOnGround.copy(alpha = 0.58f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(
            onClick = onPreview,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("vault_purge_preview_${photo.id}")
        ) {
            Text(
                text = stringResource(R.string.action_preview),
                style = DecoType.Action,
                color = DecoGold)
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .clip(VaultTileShape)
                .background(if (isSelected) DecoVerm else Color.Transparent)
                .border(
                    width = 1.5.dp,
                    color = if (isSelected) DecoVerm else DecoInkOnGround.copy(alpha = 0.34f),
                    shape = VaultTileShape
                )
        ) {
            if (isSelected) {
                DecoIcon(
                    kind = DecoIconKind.CHECK,
                    color = DecoPaperCream,
                    iconSize = 16.dp
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
    }
}

@Composable
internal fun vaultTargetBadge(count: Int, samples: Int, deviceBytes: Long): String =
    if (count == samples) stringResource(R.string.vault_sample_count_short, samples)
    else stringResource(R.string.vault_items_size_badge, count, formatStorageSize(deviceBytes))

@Composable
internal fun VaultCompactSummaryContent(
    deviceBytes: Long,
    targetsCount: Int,
    sampleCount: Int,
    totalPurgedBytes: Long,
    totalCompressedSavedBytes: Long,
    pendingSystemTrashBytes: Long,
    pendingSystemTrashCount: Int
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.vault_pending_confirm_count, targetsCount),
            style = DecoType.Page,
            color = DecoInkOnGround
        )
        if (sampleCount > 0) {
            Text(
                text = stringResource(R.string.vault_sample_count_no_space, sampleCount),
                fontSize = 13.sp,
                color = DecoInkOnGround.copy(alpha = 0.78f)
            )
        }
        if (targetsCount > sampleCount) {
            Text(
                text = stringResource(R.string.vault_device_file_size, formatStorageSize(deviceBytes)),
                fontSize = 13.sp,
                color = DecoInkOnGround.copy(alpha = 0.78f)
            )
        }
        VaultHistoryNote(
            totalPurgedBytes = totalPurgedBytes,
            totalCompressedSavedBytes = totalCompressedSavedBytes,
            pendingSystemTrashBytes = pendingSystemTrashBytes,
            pendingSystemTrashCount = pendingSystemTrashCount
        )
    }
}

@Composable
internal fun VaultHistoryNote(
    totalPurgedBytes: Long,
    totalCompressedSavedBytes: Long,
    pendingSystemTrashBytes: Long,
    pendingSystemTrashCount: Int,
    textAlign: TextAlign = TextAlign.Start
) {
    if (totalPurgedBytes <= 0L && totalCompressedSavedBytes <= 0L && pendingSystemTrashCount == 0) return
    val facts = listOfNotNull(
        if (totalPurgedBytes > 0L) stringResource(R.string.vault_history_released, formatStorageSize(totalPurgedBytes)) else null,
        if (totalCompressedSavedBytes > 0L) stringResource(R.string.vault_history_compression, formatStorageSize(totalCompressedSavedBytes)) else null,
        if (pendingSystemTrashCount > 0) stringResource(R.string.vault_history_system_trash, formatStorageSize(pendingSystemTrashBytes)) else null
    )
    Text(
        text = facts.joinToString(" · "),
        fontSize = 12.sp,
        color = DecoInkOnGround.copy(alpha = 0.66f),
        textAlign = textAlign
    )
}

/** 金双线画框：外 1.5dp 金 + 3dp 内衬 + 1dp 弱金，画片圆角 3dp */
@Composable
internal fun VaultGoldFrame(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    content: @Composable () -> Unit
) {
    val gold = DecoGold
    val mat = DecoMat
    Box(
        modifier
            .shadow(
                elevation = 6.dp,
                shape = VaultDecoShape,
                ambientColor = Color.Black.copy(alpha = 0.30f),
                spotColor = Color.Black.copy(alpha = 0.30f)
            )
            .clip(VaultDecoShape)
            .background(mat.copy(alpha = 0.92f))
            .border(1.5.dp, gold, VaultDecoShape)
            .padding(3.dp)
            .border(1.dp, gold.copy(alpha = 0.45f), VaultTileShape)
            .padding(contentPadding)
    ) {
        content()
    }
}

private const val VAULT_FULL_ART_SHADOW_MIN_SP = 36f

/** 美术字（DecoDisplay 小薇 Bold）/错位阴影随字号等比：黑 0.024em · 朱 0.049em · 模糊 0.073em（原型 82px 大年份 2/4/6px 的同比例） */
@Composable
internal fun VaultArtText(
    text: String,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    color: Color = DecoInkOnGround,
    fontFamily: FontFamily = DecoDisplayFontFamily,
    fontWeight: FontWeight = FontWeight.Bold
) {
    val verm = DecoVerm
    val density = LocalDensity.current
    // 错位影偏移随字号等比（原型 artShadow 只用于 82px 大年份，固定 dp 在中小标题上会糊成叠影）
    fun emOffset(ratio: Float): androidx.compose.ui.unit.Dp = with(fontSize) { value * ratio }.dp
    val blurShadow = remember(fontSize, density) {
        Shadow(
            color = VaultArtShadowBlur,
            offset = with(density) { Offset(emOffset(0.073f).toPx(), emOffset(0.073f).toPx()) },
            blurRadius = with(density) { emOffset(0.17f).toPx() }
        )
    }
    val vermOffset = remember(fontSize, density) { emOffset(0.049f) }
    val inkOffset = remember(fontSize, density) { emOffset(0.024f) }
    val style = remember(fontSize, fontFamily, fontWeight) {
        TextStyle(
            fontFamily = fontFamily,
            fontWeight = fontWeight,
            fontSize = fontSize,
            lineHeight = fontSize
        )
    }
    // 三层错位影只给 ≥36sp 展示级大字（如释放空间大数字）；页眉/空态标题仅保留一层清爽朱红错位
    val fullArtShadow = fontSize.value >= VAULT_FULL_ART_SHADOW_MIN_SP
    Box(modifier) {
        // 错位阴影层对无障碍隐藏，仅顶层正稿参与语义
        if (fullArtShadow) {
            Text(
                text = text,
                color = Color.Transparent,
                style = style.copy(shadow = blurShadow),
                modifier = Modifier.clearAndSetSemantics { }
            )
        }
        Text(
            text = text,
            color = verm.copy(alpha = if (fullArtShadow) 0.60f else 0.42f),
            style = style,
            modifier = Modifier
                .offset(x = vermOffset, y = vermOffset)
                .clearAndSetSemantics { }
        )
        if (fullArtShadow) {
            Text(
                text = text,
                color = VaultArtShadowBlack,
                style = style,
                modifier = Modifier
                    .offset(x = inkOffset, y = inkOffset)
                    .clearAndSetSemantics { }
            )
        }
        Text(text = text, color = color, style = style)
    }
}

/** 放射太阳纹：24 扇形（金 alpha ≤0.16，画报地面纹样） */
@Composable
internal fun VaultSunburst(
    diameter: Dp,
    alpha: Float,
    modifier: Modifier = Modifier
) {
    val gold = DecoGold
    Canvas(modifier.size(diameter)) {
        val wedgeSweep = 360f / VaultSunburstWedges
        val raySweep = wedgeSweep / 2.4f
        repeat(VaultSunburstWedges) { i ->
            drawArc(
                color = gold.copy(alpha = alpha),
                startAngle = i * wedgeSweep,
                sweepAngle = raySweep,
                useCenter = true
            )
        }
    }
}

/** 纸纹地面：主题 deco 底渐变 + 横向纸纹线 + 右上太阳纹 */
@Composable
internal fun VaultDecoGround(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier
            .fillMaxSize()
            // 纸纹横线走共享缓存绘制（原型 repeating-linear-gradient 3px/4px，ink 0.016）
            .decoPaperGroundBackground(DecoGround, DecoGroundDeep, DecoInkOnGround)
    ) {
        // 太阳纹收进报头装饰带：缩小并上移右移，下缘止于标题区，不再横穿汇总卡与空态
        VaultSunburst(
            diameter = 176.dp,
            alpha = 0.12f,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 58.dp, y = (-64).dp)
        )
        content()
    }
}

/** 金边通栏按钮：1.5dp 金描边 + 金字（全部还原） */
@Composable
internal fun VaultDecoOutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIconKind: DecoIconKind? = null
) {
    val gold = DecoGold
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(VaultDecoShape)
            .background(gold.copy(alpha = 0.10f))
            .border(1.5.dp, gold, VaultDecoShape)
            .semantics(mergeDescendants = true) { contentDescription = text }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIconKind != null) {
                DecoIcon(
                    kind = leadingIconKind,
                    color = gold,
                    iconSize = 16.dp
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = DecoType.Action.copy(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold),
                color = gold,
                maxLines = 2,
                overflow = TextOverflow.Clip,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}

/** 朱红通栏按钮：朱红底 + 纸黄字 + 顶缘米金高光（确认清理） */
@Composable
internal fun VaultDecoVermilionButton(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    leadingIconKind: DecoIconKind? = null,
    enabled: Boolean = true,
    danger: Boolean = true,
    wrapTitle: Boolean = false
) {
    val base = if (danger) DecoVerm else DecoGold
    val ink = if (danger) DecoPaperCream else MaterialTheme.colorScheme.surface
    val verm = if (enabled) base else base.copy(alpha = 0.32f)
    val cream = if (enabled) ink else DecoInkOnGround.copy(alpha = 0.72f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 52.dp)
            .shadow(
                elevation = 10.dp,
                shape = VaultDecoShape,
                ambientColor = verm.copy(alpha = 0.45f),
                spotColor = verm.copy(alpha = 0.45f)
            )
            .clip(VaultDecoShape)
            .background(verm)
            .drawBehind {
                // 朱红通栏顶缘米金高光（原型 inset 0 1px 0 rgba(239,227,200,0.22)）
                drawLine(
                    color = cream.copy(alpha = 0.22f),
                    start = Offset(0f, 0.75.dp.toPx()),
                    end = Offset(size.width, 0.75.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .semantics(mergeDescendants = true) {
                contentDescription = if (badgeText.isNullOrBlank()) title else "$title，$badgeText"
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        // The scope/size can grow independently of the title. Give it its own line
        // even at default text size, where the action shares one row with Restore.
        if (!badgeText.isNullOrBlank()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (leadingIconKind != null) {
                        DecoIcon(
                            kind = leadingIconKind,
                            color = cream,
                            iconSize = 16.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = title,
                        style = DecoType.Heading,
                        color = cream,
                        maxLines = if (wrapTitle) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Clip,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("vault_review_action_title")
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    shape = VaultTileShape,
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, cream.copy(alpha = 0.32f))
                ) {
                    Text(
                        text = badgeText,
                        fontFamily = DecoDataFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = cream.copy(alpha = 0.92f),
                        maxLines = 2,
                        overflow = TextOverflow.Clip,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            .testTag("vault_review_action_scope")
                    )
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (leadingIconKind != null) {
                    DecoIcon(
                        kind = leadingIconKind,
                        color = cream,
                        iconSize = 16.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = title,
                    style = DecoType.Heading,
                    color = cream,
                    maxLines = if (wrapTitle) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Clip,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f, fill = false)
                )

            }
        }
    }
}


/**
 * 撤稿一行：灰阶、微斜的 64dp 小样 + 地点 + 「日期 · 移出 N 天」+ 金框「恢复」。
 * 点按看大图（已在多选时改为勾选），长按勾选。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OuttakeRow(
    index: Int,
    photo: PhotoItemEntity,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onPreview: () -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ink = DecoInkOnGround
    val gold = DecoGold
    val staged = daysStagedInVault(photo.trashedAtMillis)
    val urgent = staged >= VaultUrgentStagedDays
    val restoreLabel = stringResource(R.string.action_restore)
    val selectionContentDescription = stringResource(
        if (isSelected) R.string.vault_media_selected_cd else R.string.vault_media_unselected_cd
    )
    val pendingMediaLabel = stringResource(if (photo.isVideo) R.string.vault_pending_video else R.string.vault_pending_photo)
    val place = photo.locationName?.takeIf { it.isNotBlank() } ?: photo.caption.ifBlank { pendingMediaLabel }
    val dateLine = "${photo.year}.${pad2(photo.month)}.${pad2(photo.day)} · " +
        if (staged <= 0) "今天移出" else "移出 $staged 天"
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 92.dp)
                .background(if (isSelected) gold.copy(alpha = 0.10f) else Color.Transparent)
                .combinedClickable(onClick = onPreview, onLongClick = onToggleSelect)
                .padding(horizontal = 6.dp, vertical = 12.dp)
                .testTag("vault_row_${photo.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                Modifier
                    .size(64.dp)
                    .photoTransitionSource(photo.id)
                    .graphicsLayer { rotationZ = if (index % 2 == 0) -2.5f else 2f }
                    .shadow(4.dp, VaultTileShape)
                    .background(DecoPaperCream, VaultTileShape)
                    .padding(3.dp)
            ) {
                PhotoArtwork(
                    photo = photo,
                    contentDescription = photo.caption.ifBlank { pendingMediaLabel },
                    downsampleTier = ImageDownsampleTier.MICRO_THUMB,
                    targetSizePx = 192,
                    showVideoBadge = photo.isVideo,
                    showFormatBadge = false,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            // 灰阶：撤下的稿子不再有颜色
                            drawRect(Color.Gray, blendMode = BlendMode.Saturation)
                        }
                )
                Box(
                    contentAlignment = Alignment.TopEnd,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(40.dp)
                        .offset(x = 12.dp, y = (-12).dp)
                        .clickable(role = Role.Checkbox, onClick = onToggleSelect)
                        .semantics { contentDescription = selectionContentDescription }
                        .testTag("vault_select_${photo.id}")
                ) {
                    if (isSelected) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(8.dp).size(20.dp).clip(VaultTileShape).background(gold)
                        ) {
                            DecoIcon(kind = DecoIconKind.CHECK, color = VaultOnGold, iconSize = 14.dp)
                        }
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    place,
                    style = EditorialText.disp(17.sp, ink).copy(lineHeight = 22.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                MonoLine(dateLine, if (urgent) DecoVerm else ink.copy(alpha = 0.66f))
            }
            Row(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clip(VaultTileShape)
                    .border(1.dp, gold, VaultTileShape)
                    .clickable(role = Role.Button, onClick = onRestore)
                    .semantics(mergeDescendants = true) { contentDescription = restoreLabel }
                    .testTag("restore_photo_${photo.id}")
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                DecoIcon(
                    kind = DecoIconKind.RESTORE,
                    color = gold,
                    iconSize = 15.dp,
                    modifier = Modifier.testTag("vault_restore_icon_${photo.id}")
                )
                Text("恢复", style = EditorialText.disp(14.sp, gold).copy(lineHeight = 18.sp))
            }
        }
        HairRule(Modifier.padding(start = 84.dp).fillMaxWidth(), color = gold)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OuttakeGridTile(
    photo: PhotoItemEntity,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onPreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gold = DecoGold
    val urgent = daysStagedInVault(photo.trashedAtMillis) >= VaultUrgentStagedDays
    val selectionCd = stringResource(
        if (isSelected) R.string.vault_media_selected_cd else R.string.vault_media_unselected_cd
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .photoTransitionSource(photo.id)
            .clip(VaultTileShape)
            .background(DecoGroundDeep)
            .border(
                width = if (isSelected) 2.dp else 0.8.dp,
                color = if (isSelected) gold else gold.copy(alpha = 0.24f),
                shape = VaultTileShape
            )
            .combinedClickable(
                onClick = onPreview,
                onLongClick = onToggleSelect
            )
            .testTag("vault_grid_tile_${photo.id}")
    ) {
        PhotoArtwork(
            photo = photo,
            contentDescription = photo.caption,
            modifier = Modifier.fillMaxSize(),
            downsampleTier = ImageDownsampleTier.GRID_THUMB,
            showVideoBadge = true,
            showFormatBadge = false
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(32.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, VaultPhotoScrimBottom)))
        )
        Text(
            text = formatStorageSize(photo.fileSizeBytes),
            fontFamily = DecoDataFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (urgent) DecoVerm else DecoPaperCream,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 6.dp, vertical = 4.dp)
        )
        Box(
            contentAlignment = Alignment.TopStart,
            modifier = Modifier
                .align(Alignment.TopStart)
                .size(48.dp)
                .clickable(role = Role.Checkbox, onClick = onToggleSelect)
                .semantics { contentDescription = selectionCd }
                .testTag("vault_select_${photo.id}")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(VaultTileShape)
                    .background(if (isSelected) gold else VaultSignDarkBg)
                    .border(1.dp, if (isSelected) gold else DecoPaperCream.copy(alpha = 0.72f), VaultTileShape)
            ) {
                if (isSelected) {
                    DecoIcon(kind = DecoIconKind.CHECK, color = VaultOnGold, iconSize = 14.dp)
                }
            }
        }
    }
}

