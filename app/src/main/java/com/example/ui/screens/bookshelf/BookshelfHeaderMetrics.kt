package com.example.ui.screens.bookshelf

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MediaAccessLevel
import com.example.ui.MediaFilter
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoSheetDragHandle
import com.example.ui.components.GalleryActionButton
import com.example.ui.components.GalleryButtonTone
import com.example.ui.components.formatStorageSize
import com.example.ui.components.modalSheetTopClearance
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.LocalFlipYearPalette

private val DecoPanelShape = RoundedCornerShape(3.dp)

/**
 * On-demand storage ledger sheet opened from the Bookshelf's compact header summary,
 * keeping the hero viewport calm while preserving full deletion vs compression accounting.
 * 摩登画报重绘：画报地面容器 + 金线内衬面板 + 墨金字排版，账目口径与入口完全不变。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookshelfStorageLedgerSheet(
    purgedBytes: Long,
    purgedCount: Int,
    compressedSavedBytes: Long,
    compressedCount: Int,
    pendingTrashBytes: Long,
    pendingTrashCount: Int,
    systemPendingBytes: Long = 0,
    legacyUnverifiedBytes: Long = 0,
    hasSamples: Boolean = false,
    cleanupStreakDays: Int = 0,
    showCleanupStreak: Boolean = true,
    onOpenVault: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalFlipYearPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.decoGround,
        shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
        dragHandle = { DecoSheetDragHandle() },
        modifier = Modifier
            .modalSheetTopClearance()
            .testTag("bookshelf_storage_ledger_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(R.string.ledger_title),
                    style = DecoType.Page,
                    color = DecoInkOnGround
                )
                Text(
                    text = stringResource(R.string.ledger_subtitle),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = DecoInkOnGround.copy(alpha = 0.72f)
                )
            }

            // 金线内衬账目面板
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(DecoPanelShape)
                    .background(DecoMat.copy(alpha = 0.55f))
                    .border(1.dp, DecoGold.copy(alpha = 0.45f), DecoPanelShape)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactMetricSlot(
                        label = stringResource(R.string.ledger_metric_purged),
                        value = formatStorageSize(purgedBytes),
                        subLabel = stringResource(R.string.ledger_count_items, purgedCount),
                        modifier = Modifier.weight(1f)
                    )
                    VerticalDivider(
                        modifier = Modifier.height(34.dp),
                        thickness = 1.dp,
                        color = DecoGold.copy(alpha = 0.35f)
                    )
                    CompactMetricSlot(
                        label = stringResource(R.string.ledger_metric_compressed),
                        value = formatStorageSize(compressedSavedBytes),
                        subLabel = stringResource(R.string.ledger_count_photos, compressedCount),
                        modifier = Modifier.weight(1f)
                    )
                    VerticalDivider(
                        modifier = Modifier.height(34.dp),
                        thickness = 1.dp,
                        color = DecoGold.copy(alpha = 0.35f)
                    )
                    CompactMetricSlot(
                        label = stringResource(R.string.ledger_metric_pending),
                        value = formatStorageSize(pendingTrashBytes),
                        subLabel = stringResource(R.string.ledger_count_items, pendingTrashCount),
                        dotAccent = DecoVerm,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("bookshelf_vault_metric")
                    )
                }
            }

            Text(stringResource(R.string.ledger_system_pending, formatStorageSize(systemPendingBytes)), color = DecoGold)
            if (legacyUnverifiedBytes > 0) {
                Text(stringResource(R.string.ledger_legacy_unverified, formatStorageSize(legacyUnverifiedBytes)), color = DecoGold)
            }
            if (hasSamples) Text(stringResource(R.string.ledger_samples_excluded), color = DecoGold)

            if (showCleanupStreak) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(DecoPanelShape)
                        .background(DecoMat.copy(alpha = 0.42f))
                        .border(1.dp, DecoGold.copy(alpha = 0.32f), DecoPanelShape)
                        .testTag("cleanup_streak_card")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.ledger_streak_title),
                                style = DecoType.Section,
                                color = DecoInkOnGround
                            )
                            Text(
                                text = stringResource(R.string.ledger_streak_value, cleanupStreakDays),
                                fontFamily = DecoDataFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = if (cleanupStreakDays > 0) DecoVerm else DecoInkOnGround.copy(alpha = 0.55f)
                            )
                        }
                        Text(
                            text = stringResource(R.string.ledger_streak_subtitle),
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = DecoInkOnGround.copy(alpha = 0.64f)
                        )
                    }
                }
            }

            if (pendingTrashCount > 0) {
                DecoVermButton(
                    text = stringResource(R.string.ledger_open_vault_with_size, formatStorageSize(pendingTrashBytes)),
                    onClick = {
                        onDismiss()
                        onOpenVault()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ledger_open_vault_button")
                )
            } else {
                GalleryActionButton(
                    text = stringResource(R.string.action_done),
                    tone = GalleryButtonTone.IMMERSIVE,
                    height = 48.dp,
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * 朱红画报按钮：朱红底 + 纸黄字（可读性红线允许的组合），用于账本内的回收站跳转。
 */
@Composable
private fun DecoVermButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(DecoVerm.copy(alpha = 0.94f), DecoVerm)
                )
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp)
    ) {
        Text(
            text = text,
            fontFamily = DecoDisplayFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.3.sp,
            color = DecoPaperCream,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CompactMetricSlot(
    label: String,
    value: String,
    subLabel: String,
    dotAccent: Color? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (dotAccent != null) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(dotAccent)
                )
            }
            Text(
                text = label,
                fontSize = 12.sp,
                letterSpacing = 0.2.sp,
                color = DecoInkOnGround.copy(alpha = 0.60f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = value,
            fontFamily = DecoDataFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = DecoInkOnGround,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subLabel,
            // 标签字号红线 ≥12sp：subLabel 11sp 升 12sp
            fontSize = 12.sp,
            color = DecoInkOnGround.copy(alpha = 0.62f),
            maxLines = 1
        )
    }
}


@Composable
private fun EditorialOutlineAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(DecoPanelShape)
            .border(1.dp, DecoGold.copy(alpha = 0.62f), DecoPanelShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp)
    ) {
        Text(
            text = text,
            style = DecoType.Action,
            color = DecoGold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * 摩登画报空态卡：金线内衬画框面板 + 墨金字排版。
 * 授权 / 重扫 / 加载示例 / 筛选复位 四条入口与全部 testTag 保持基线不变。
 */
@Composable
internal fun EmptyLibraryPermissionCard(
    accessLevel: MediaAccessLevel,
    isScanning: Boolean,
    activeFilter: MediaFilter,
    onRequestPermission: () -> Unit,
    onRescan: () -> Unit,
    onResetFilter: () -> Unit,
    onLoadDemo: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSystemSettings: () -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(DecoPanelShape)
                .background(DecoMat.copy(alpha = 0.72f))
                .border(1.dp, DecoGold.copy(alpha = 0.50f), DecoPanelShape)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(62.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(DecoGold.copy(alpha = 0.12f))
                        .border(1.dp, DecoGold.copy(alpha = 0.40f), RoundedCornerShape(4.dp))
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(
                            strokeWidth = 2.6.dp,
                            color = DecoGold,
                            modifier = Modifier.size(28.dp)
                        )
                    } else {
                        DecoIcon(
                            kind = if (activeFilter == MediaFilter.VIDEOS) DecoIconKind.VIDEOCAM else DecoIconKind.PHOTO_LIBRARY,
                            color = if (activeFilter == MediaFilter.VIDEOS) DecoVerm else DecoGold,
                            iconSize = 30.dp
                        )
                    }
                }

                val title = when {
                    isScanning -> stringResource(R.string.empty_library_scanning_title)
                    accessLevel == MediaAccessLevel.PARTIAL && activeFilter == MediaFilter.ALL ->
                        stringResource(R.string.empty_library_partial_title)
                    activeFilter != MediaFilter.ALL -> stringResource(R.string.empty_library_filtered_title)
                    accessLevel == MediaAccessLevel.NONE -> stringResource(R.string.empty_library_permission_title)
                    else -> stringResource(R.string.empty_library_none_title)
                }

                val desc = when {
                    isScanning -> stringResource(R.string.empty_library_scanning_desc)
                    accessLevel == MediaAccessLevel.PARTIAL && activeFilter == MediaFilter.ALL ->
                        stringResource(R.string.empty_library_partial_desc)
                    activeFilter != MediaFilter.ALL -> stringResource(R.string.empty_library_filtered_desc)
                    accessLevel == MediaAccessLevel.NONE -> stringResource(R.string.empty_library_permission_desc)
                    else -> stringResource(R.string.empty_library_none_desc)
                }

                Text(
                    text = title,
                    style = DecoType.Page,
                    color = DecoInkOnGround,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = desc,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = DecoInkOnGround.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(4.dp))

                when {
                    activeFilter != MediaFilter.ALL -> {
                        GalleryActionButton(
                            text = stringResource(R.string.action_view_all_media),
                            tone = GalleryButtonTone.IMMERSIVE,
                            onClick = onResetFilter,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    accessLevel != MediaAccessLevel.FULL -> {
                        GalleryActionButton(
                            text = stringResource(if (accessLevel == MediaAccessLevel.PARTIAL)
                                R.string.action_grant_access_short else R.string.action_grant_media),
                            leadingIconKind = DecoIconKind.FOLDER_OPEN,
                            tone = GalleryButtonTone.IMMERSIVE,
                            onClick = onRequestPermission,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("grant_media_permission_button")
                        )
                        EditorialOutlineAction(
                            text = stringResource(R.string.action_load_demo_first),
                            onClick = onLoadDemo,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("load_demo_archive_button")
                        )
                        TextButton(
                            onClick = onOpenSystemSettings,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("empty_library_system_settings")
                        ) {
                            Text(stringResource(R.string.settings_open_android), style = DecoType.Action, color = DecoGold)
                        }
                    }
                    else -> {
                        GalleryActionButton(
                            text = stringResource(R.string.action_rescan_local_library),
                            leadingIconKind = DecoIconKind.REFRESH,
                            tone = GalleryButtonTone.IMMERSIVE,
                            onClick = onRescan,
                            modifier = Modifier.fillMaxWidth()
                        )
                        EditorialOutlineAction(
                            text = stringResource(R.string.action_load_demo),
                            onClick = onLoadDemo,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("load_demo_archive_button")
                        )
                    }
                }
            }
        }
    }
}
