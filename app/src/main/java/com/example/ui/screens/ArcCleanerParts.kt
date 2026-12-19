package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.CleanupCardItem
import com.example.ui.components.DecoOrbTone
import com.example.ui.components.DecoSealOrb
import com.example.ui.components.DecoSheetDragHandle
import com.example.ui.components.formatPhotoDateTime
import com.example.ui.components.modalSheetTopClearance
import com.example.ui.theme.DecoInkDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoVermInk
import com.example.ui.theme.LocalMotion

/*
 * 审稿台的零件：撤销条、三枚决定印、更多操作单。从 ArcCleanerScreen.kt 拆出。
 */

internal enum class CleanerUndoChipKind { TRASH, KEEP, TREASURE, GENERIC }

internal data class CleanerUndoChip(
    val kind: CleanerUndoChipKind,
    val count: Int,
    val serial: Long
)

/**
 * 每次决断后浮出的撤销条：奶油纸底、墨色字，右侧一个「撤销」，4 秒后自行收起。
 * 撤销窗口结束后完全离场，不再在照片上保留常驻圆钮。
 */
@Composable
internal fun CleanerUndoChipBar(
    chip: CleanerUndoChip?,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = LocalMotion.current
    // 退场时保留最后一条的文字，避免淡出过程中文字先消失。
    var lastChip by remember { mutableStateOf(chip) }
    if (chip != null) lastChip = chip
    AnimatedVisibility(
        visible = chip != null,
        enter = motion.chipEnter(),
        exit = motion.chipExit(),
        modifier = modifier
    ) {
        val shown = chip ?: lastChip ?: return@AnimatedVisibility
        val message = when (shown.kind) {
            CleanerUndoChipKind.TRASH -> stringResource(R.string.cleaner_undo_chip_trash, shown.count)
            CleanerUndoChipKind.KEEP -> stringResource(R.string.cleaner_undo_chip_keep, shown.count)
            CleanerUndoChipKind.TREASURE -> stringResource(R.string.cleaner_undo_chip_treasure)
            CleanerUndoChipKind.GENERIC -> stringResource(R.string.cleaner_undo_chip_generic)
        }
        Surface(
            shape = RoundedCornerShape(50),
            color = DecoPaperCream,
            shadowElevation = 6.dp,
            modifier = Modifier
                .animateContentSize(motion.settleSpec())
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                .testTag("cleaner_undo_chip")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 4.dp)
            ) {
                Text(
                    text = message,
                    style = DecoType.Control,
                    color = DecoInkDeep
                )
                TextButton(
                    onClick = onUndo,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cleaner_undo_button")
                ) {
                    Text(
                        text = stringResource(R.string.cleaner_undo_chip_action),
                        style = DecoType.Control.copy(fontWeight = FontWeight.SemiBold),
                        color = DecoVermInk
                    )
                }
            }
        }
    }
}

/**
 * 三枚决断印：移出（朱红实印）· 留下（金环主印，最大，居中）· 珍藏（金环小章）。
 * 印面只写两个字；无障碍朗读用完整说法。
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun CleanerDecisionOrbs(
    sideOrbSize: Dp,
    mainOrbSize: Dp,
    trashTag: String,
    keepTag: String,
    treasureTag: String,
    trashLabel: String,
    keepLabel: String,
    onTrash: () -> Unit,
    onKeep: () -> Unit,
    onTreasure: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { testTagsAsResourceId = true }
    ) {
        DecoSealOrb(
            label = stringResource(R.string.cleaner_deck_trash),
            onClick = onTrash,
            orbSize = sideOrbSize,
            tone = DecoOrbTone.VERM_SOLID,
            testTag = trashTag,
            accessibilityLabel = trashLabel
        )
        DecoSealOrb(
            label = stringResource(R.string.cleaner_deck_keep),
            onClick = onKeep,
            orbSize = mainOrbSize,
            tone = DecoOrbTone.GOLD_RING_HALO,
            testTag = keepTag,
            accessibilityLabel = keepLabel
        )
        DecoSealOrb(
            label = stringResource(R.string.cleaner_deck_treasure),
            onClick = onTreasure,
            orbSize = sideOrbSize,
            tone = DecoOrbTone.GOLD_RING,
            testTag = treasureTag,
            accessibilityLabel = stringResource(R.string.cleaner_deck_treasure_cd)
        )
    }
}

private data class CleanerMoreActionItem(
    val label: String,
    val description: String,
    val tag: String,
    val labelColor: Color,
    val onClick: () -> Unit
)

/** 长按卡片弹出的「更多」：归入相册、先跳过、（连拍）逐帧对比、（可撤销时）撤销上一步。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CleanerMoreSheet(
    target: CleanupCardItem,
    canSkip: Boolean,
    onDismiss: () -> Unit,
    onAssignAlbum: () -> Unit,
    onSkip: () -> Unit,
    onCompare: (() -> Unit)?,
    onUndo: (() -> Unit)? = null
) {
    val actions = buildList {
        add(
            CleanerMoreActionItem(
                label = stringResource(R.string.cleaner_action_assign_album),
                description = stringResource(R.string.cleaner_action_assign_album_cd),
                tag = "arc_assign_album_button",
                labelColor = DecoInkOnGround,
                onClick = onAssignAlbum
            )
        )
        if (onCompare != null) {
            add(
                CleanerMoreActionItem(
                    label = stringResource(R.string.cleaner_more_compare),
                    description = stringResource(R.string.cleaner_more_compare),
                    tag = "more_compare_button",
                    labelColor = DecoInkOnGround,
                    onClick = onCompare
                )
            )
        }
        if (canSkip) {
            add(
                CleanerMoreActionItem(
                    label = stringResource(R.string.cleaner_action_skip),
                    description = stringResource(R.string.cleaner_more_skip_cd),
                    tag = "arc_skip_button",
                    labelColor = DecoInkOnGround,
                    onClick = onSkip
                )
            )
        }
        if (onUndo != null) {
            add(
                CleanerMoreActionItem(
                    label = stringResource(R.string.cleaner_more_undo),
                    description = stringResource(R.string.cleaner_more_undo_cd),
                    tag = "more_undo_button",
                    labelColor = DecoVermInk,
                    onClick = onUndo
                )
            )
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DecoMat,
        shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
        dragHandle = { DecoSheetDragHandle() },
        modifier = Modifier
            .modalSheetTopClearance()
            .testTag("cleaner_more_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 20.dp)
        ) {
            Text(
                text = stringResource(R.string.cleaner_more_title),
                style = DecoType.Sheet,
                color = DecoInkOnGround,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Text(
                text = buildString {
                    append(formatPhotoDateTime(target.primaryPhoto.takenAtMillis))
                    target.primaryPhoto.locationName?.takeIf { it.isNotBlank() }?.let {
                        append(" · ")
                        append(it)
                    }
                },
                style = DecoType.Meta,
                color = DecoInkOnGround.copy(alpha = 0.62f),
                modifier = Modifier.padding(bottom = 12.dp)
            )
            actions.forEachIndexed { index, action ->
                CleanerMoreRow(
                    label = action.label,
                    description = action.description,
                    tag = action.tag,
                    labelColor = action.labelColor,
                    showDivider = index < actions.lastIndex,
                    onClick = action.onClick
                )
            }
        }
    }
}

@Composable
internal fun CleanerMoreRow(
    label: String,
    description: String,
    tag: String,
    labelColor: Color = DecoInkOnGround,
    showDivider: Boolean = true,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .testTag(tag),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = label,
            style = DecoType.RowTitle,
            color = labelColor
        )
    }
    if (showDivider) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DecoInkOnGround.copy(alpha = 0.12f))
        )
    }
}
