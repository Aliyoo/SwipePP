package com.example.ui.screens.cleaner

import com.example.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.CleanupCardItem
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.formatShortTime
import com.example.ui.components.formatStorageSize
import com.example.ui.components.isMachineGeneratedFilename
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoType
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFlipYearPalette

// 摩登画报 · 屏内一次性色彩（design-demos/deco-app.html 取材）
private val DecoSheetGoldBrush = { gold: Color ->
    Brush.horizontalGradient(
        0f to Color.Transparent,
        0.15f to gold.copy(alpha = 0.67f),
        0.85f to gold.copy(alpha = 0.67f),
        1f to Color.Transparent
    )
}

// 摩登画报 · 压图深墨签底与纸黄细边（同 BurstGalleryGrid 序号签语法）
private val DecoInspectOrbBg = Color(0x8C000000)
private val DecoInspectOrbBorder = Color(0x40EFE3C8)

@Composable
internal fun BurstComparisonSheet(
    stack: CleanupCardItem.BurstStack,
    selectedPhotoId: Long? = null,
    onConfirmKeepSelection: (PhotoItemEntity, Set<Long>) -> Unit,
    onPhotoSelected: (PhotoItemEntity) -> Unit = {},
    initialTargetOverrides: Map<Long, Boolean> = emptyMap(),
    onTargetOverrideChanged: (Long, Boolean) -> Unit = { _, _ -> },
    onInspectPhoto: (PhotoItemEntity) -> Unit = {}
) {
    val confirmBadgeTemplate = stringResource(R.string.burst_confirm_badge)
    val frameCaptionTemplate = stringResource(R.string.burst_frame_caption)
    val selectedPhoto = stack.photos.firstOrNull { it.id == selectedPhotoId } ?: stack.bestPhoto
    PhotoComparisonSheet(
        photos = stack.photos,
        initialSelectedPhoto = selectedPhoto,
        title = stringResource(R.string.burst_compare_title, stack.photos.size),
        subtitle = stringResource(R.string.burst_compare_subtitle),
        confirmBadgeText = { movedCount, freedBytes ->
            confirmBadgeTemplate.replace("%1\$d", movedCount.toString()).replace("%2\$s", formatStorageSize(freedBytes))
        },
        captionFallback = { _, index -> frameCaptionTemplate.replace("%1\$d", (index + 1).toString()) },
        testTagPrefix = "burst",
        onConfirmKeepPhoto = {},
        onInspectPhoto = onInspectPhoto,
        onPhotoSelected = onPhotoSelected,
        initialTargetOverrides = initialTargetOverrides,
        onTargetOverrideChanged = onTargetOverrideChanged,
        initiallyUntargetedPhotoIds = stack.photos
            .filter { it.isFavorite }
            .mapTo(HashSet()) { it.id },
        onConfirmSelection = onConfirmKeepSelection
    )
}

@Composable
internal fun PhotoComparisonSheet(
    photos: List<PhotoItemEntity>,
    initialSelectedPhoto: PhotoItemEntity,
    title: String,
    subtitle: String,
    confirmBadgeText: (movedCount: Int, freedBytes: Long) -> String,
    captionFallback: (PhotoItemEntity, Int) -> String,
    testTagPrefix: String,
    onConfirmKeepPhoto: (PhotoItemEntity) -> Unit,
    onInspectPhoto: (PhotoItemEntity) -> Unit = {},
    onPhotoSelected: (PhotoItemEntity) -> Unit = {},
    initialTargetOverrides: Map<Long, Boolean> = emptyMap(),
    onTargetOverrideChanged: (Long, Boolean) -> Unit = { _, _ -> },
    protectedPhotoIds: Set<Long> = emptySet(),
    initiallyUntargetedPhotoIds: Set<Long> = emptySet(),
    isDefaultTarget: (photo: PhotoItemEntity, selected: PhotoItemEntity) -> Boolean = { photo, selected ->
        photo.id != selected.id && photo.id !in protectedPhotoIds && photo.id !in initiallyUntargetedPhotoIds
    },
    relationLabel: (photo: PhotoItemEntity, selected: PhotoItemEntity) -> String? = { _, _ -> null },
    onConfirmSelection: ((PhotoItemEntity, Set<Long>) -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val palette = LocalFlipYearPalette.current
    val decoGold = palette.decoGold
    val decoMat = palette.decoMat
    val decoVerm = palette.decoVerm
    val inkOnGround = palette.decoInkOnGround
    var selectedPhoto by remember(photos, initialSelectedPhoto) { mutableStateOf(initialSelectedPhoto) }
    var viewingPhoto by remember(photos, initialSelectedPhoto) { mutableStateOf(initialSelectedPhoto) }
    var targetOverrides by remember(photos) { mutableStateOf(initialTargetOverrides) }
    fun isTargeted(photo: PhotoItemEntity): Boolean =
        photo.id != selectedPhoto.id && photo.id !in protectedPhotoIds &&
            (targetOverrides[photo.id] ?: isDefaultTarget(photo, selectedPhoto))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    fontSize = 20.sp,
                    fontFamily = DecoDisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = inkOnGround
                )
                // 金色分隔细线（画报小节标尺）
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(DecoSheetGoldBrush(decoGold))
                )
                Text(
                    text = subtitle,
                    fontSize = 14.sp,
                    color = inkOnGround.copy(alpha = 0.66f)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            // 金边跳签放大钮（未选中金描边透明底，同画廊跳签语法）
            Surface(
                onClick = { onInspectPhoto(viewingPhoto) },
                shape = RoundedCornerShape(3.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, decoGold.copy(alpha = 0.55f)),
                modifier = Modifier.testTag("${testTagPrefix}_inspect_selected_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DecoIcon(
                        kind = DecoIconKind.EXPAND,
                        color = decoGold,
                        iconSize = 13.dp,
                        contentDescription = stringResource(R.string.burst_inspect_cd)
                    )
                    Text(
                        text = stringResource(R.string.burst_inspect_label),
                        style = DecoType.ActionCompact,
                        color = decoGold
                    )
                }
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(photos, key = { _, p -> p.id }) { idx, photo ->
                val isSelected = photo.id == selectedPhoto.id
                val isViewing = photo.id == viewingPhoto.id
                // 金框只表达最终保留；正在查看用墨色细框，避免把浏览误读为选择。
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = decoMat,
                    border = BorderStroke(
                        if (isSelected) 2.5.dp else if (isViewing) 1.5.dp else 1.dp,
                        if (isSelected) decoGold else if (isViewing) inkOnGround.copy(alpha = 0.72f) else decoGold.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .width(166.dp)
                        .clickable {
                            viewingPhoto = photo
                        }
                        .testTag("${testTagPrefix}_choice_${idx}")
                ) {
                    Column(
                        modifier = Modifier
                            .padding(5.dp)
                            .then(
                                if (isSelected) {
                                    Modifier.background(decoGold.copy(alpha = 0.08f))
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.82f)
                                .clip(RoundedCornerShape(2.dp))
                                .border(1.dp, decoGold.copy(alpha = 0.35f), RoundedCornerShape(2.dp))
                        ) {
                            PhotoArtwork(
                                photo = photo,
                                contentDescription = photo.caption,
                                downsampleTier = ImageDownsampleTier.PREVIEW_CARD,
                                targetSizePx = 384,
                                modifier = Modifier.fillMaxSize()
                            )

                            // One-tap full-screen detail inspect orb on every burst frame
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .size(36.dp)
                                    .clickable {
                                        viewingPhoto = photo
                                        onInspectPhoto(photo)
                                    }
                                    .padding(6.dp)
                                    .testTag("${testTagPrefix}_inspect_detail_${idx}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .background(DecoInspectOrbBg)
                                        .border(0.8.dp, DecoInspectOrbBorder, CircleShape)
                                ) {
                                    DecoIcon(
                                        kind = DecoIconKind.EXPAND,
                                        color = DecoPaperCream,
                                        iconSize = 13.dp,
                                        contentDescription = stringResource(R.string.burst_frame_detail_cd, idx + 1)
                                    )
                                }
                            }

                            if (isSelected) {
                                // 安静的金色勾选：保留是确认状态，不使用危险朱红。
                                Surface(
                                    shape = RoundedCornerShape(2.dp),
                                    color = Color(0xD91E2B24),
                                    border = BorderStroke(1.dp, decoGold.copy(alpha = 0.68f)),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        DecoIcon(
                                            kind = DecoIconKind.CHECK_CIRCLE,
                                            color = DecoPaperCream,
                                            iconSize = 12.dp
                                        )
                                        Text(
                                            text = stringResource(R.string.comparison_keep_label),
                                            fontSize = 12.sp,
                                            fontFamily = DecoDisplayFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = DecoPaperCream
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.comparison_quality_label, photo.qualityScore),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (photo.qualityScore >= 90) decoGold else inkOnGround.copy(alpha = 0.66f)
                            )
                            Text(
                                text = formatShortTime(photo.takenAtMillis),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = inkOnGround.copy(alpha = 0.55f)
                            )
                        }
                        Text(
                            text = photo.caption.ifBlank { captionFallback(photo, idx) },
                            // 机器文件名走 mono（latin 保留），用户题注/中文兜底走画报美术字
                            fontFamily = if (photo.caption.isNotBlank() && isMachineGeneratedFilename(photo.caption)) {
                                JetBrainsMonoFontFamily
                            } else {
                                DecoDisplayFontFamily
                            },
                            fontSize = 12.sp,
                            color = inkOnGround,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val protectionText = when {
                            photo.id in protectedPhotoIds -> stringResource(R.string.comparison_protected_label)
                            photo.id in initiallyUntargetedPhotoIds && !isSelected -> stringResource(R.string.comparison_favorite_protected_label)
                            else -> null
                        }
                        val relationText = if (!isSelected && protectionText == null) relationLabel(photo, selectedPhoto) else null
                        if (protectionText != null || relationText != null) {
                            Text(
                                text = protectionText ?: relationText.orEmpty(),
                                fontSize = 11.sp,
                                color = inkOnGround.copy(alpha = 0.62f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!isSelected && isViewing) {
                            Text(
                                text = stringResource(R.string.comparison_choose_label),
                                style = DecoType.ActionCompact,
                                color = decoGold,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 36.dp)
                                    .clickable {
                                        selectedPhoto = photo
                                        viewingPhoto = photo
                                        onPhotoSelected(photo)
                                    }
                                    .padding(vertical = 8.dp)
                                    .testTag("${testTagPrefix}_choose_${idx}")
                            )
                        } else if (isViewing) {
                            Text(
                                text = stringResource(R.string.comparison_viewing_label),
                                fontSize = 11.sp,
                                color = inkOnGround.copy(alpha = 0.56f),
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                        if (!isSelected && photo.id !in protectedPhotoIds &&
                            (protectedPhotoIds.isNotEmpty() || initiallyUntargetedPhotoIds.isNotEmpty() || onConfirmSelection != null)
                        ) {
                            val targeted = isTargeted(photo)
                            Text(
                                text = if (targeted) stringResource(R.string.comparison_targeted_label) else stringResource(R.string.comparison_untargeted_label),
                                style = DecoType.ActionCompact,
                                color = if (targeted) decoVerm else decoGold,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 36.dp)
                                    .clickable {
                                        val nextTargeted = !targeted
                                        targetOverrides = targetOverrides + (photo.id to nextTargeted)
                                        onTargetOverrideChanged(photo.id, nextTargeted)
                                    }
                                    .padding(vertical = 8.dp)
                                    .testTag("${testTagPrefix}_toggle_target_${idx}")
                            )
                        }
                    }
                }
            }
        }

        val targetIds = if (onConfirmSelection == null) {
            photos.filter { it.id != selectedPhoto.id }.mapTo(HashSet()) { it.id }
        } else {
            photos.filter(::isTargeted).mapTo(HashSet()) { it.id }
        }
        val remainingPhotos = photos.filter { it.id in targetIds }
        val freedIfConfirmed = remainingPhotos.sumOf { it.fileSizeBytes }
        val selectedFrameNumber = photos.indexOfFirst { it.id == selectedPhoto.id }.takeIf { it >= 0 }?.plus(1) ?: 1
        // 朱红只留给会发生移入回收站动作的确认条。
        DecoVermStripButton(
            title = stringResource(R.string.comparison_confirm_title, selectedFrameNumber),
            badgeText = confirmBadgeText(remainingPhotos.size, freedIfConfirmed),
            leadingIconKind = DecoIconKind.CHECK_CIRCLE,
            onClick = {
                if (onConfirmSelection != null) onConfirmSelection(selectedPhoto, targetIds)
                else onConfirmKeepPhoto(selectedPhoto)
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("confirm_${testTagPrefix}_selection_button")
        )
        trailingContent?.invoke()
    }
}
