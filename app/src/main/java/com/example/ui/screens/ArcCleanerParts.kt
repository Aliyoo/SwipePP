package com.example.ui.screens

import com.example.ui.theme.MotionTokens
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.sensor.ShakeDetector
import com.example.sensor.rememberHapticEngine
import com.example.ui.CleanerEntrySource
import com.example.ui.CleanerMutationRejection
import com.example.ui.CleanerSessionUndoNotice
import com.example.ui.ActiveCleanerSession
import com.example.ui.CleanupCardItem
import com.example.ui.screens.issue.EditorialText
import com.example.ui.screens.issue.MonoLine
import com.example.ui.screens.issue.pad2
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoOrbTone
import com.example.ui.components.DecoPaperGround
import com.example.ui.components.DecoBackLink
import com.example.ui.components.DecoSealOrb
import com.example.ui.components.DecoSheetDragHandle
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.formatPhotoDateTime
import com.example.ui.components.formatStorageSize
import com.example.ui.components.modalSheetTopClearance
import com.example.ui.components.formatVideoDuration
import com.example.ui.screens.cleaner.BurstComparisonSheet
import com.example.ui.screens.cleaner.CleanerInPlaceView
import com.example.ui.screens.cleaner.CleanupCompletedCelebration
import com.example.ui.screens.cleaner.ModernArcSwipeCard
import com.example.ui.screens.gallery.BulkMoveDestinationSheet
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.DecoVermInk
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.TimelineSortOrder
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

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
 * 头部的撤销仍在（可以连续撤多步），这里只负责「刚才那一下」。
 */
@Composable
internal fun CleanerUndoChipBar(
    chip: CleanerUndoChip?,
    canUndo: Boolean,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = com.example.ui.theme.LocalMotion.current
    // 撤销只有这一处：刚做完决定时是一条带说明的小条，过了撤销窗口收成一枚安静的「撤销」，
    // 栈空了才离场。退场时保留最后一条的文字，避免淡出过程中文字先消失。
    var lastChip by remember { mutableStateOf(chip) }
    if (chip != null) lastChip = chip
    AnimatedVisibility(
        visible = chip != null || canUndo,
        enter = motion.chipEnter(),
        exit = motion.chipExit(),
        modifier = modifier
    ) {
        val shown = chip ?: lastChip.takeIf { !canUndo }
        val message = when (shown?.kind) {
            CleanerUndoChipKind.TRASH -> stringResource(R.string.cleaner_undo_chip_trash, shown.count)
            CleanerUndoChipKind.KEEP -> stringResource(R.string.cleaner_undo_chip_keep, shown.count)
            CleanerUndoChipKind.TREASURE -> stringResource(R.string.cleaner_undo_chip_treasure)
            CleanerUndoChipKind.GENERIC -> stringResource(R.string.cleaner_undo_chip_generic)
            null -> null
        }
        Surface(
            shape = RoundedCornerShape(50),
            color = if (message != null) DecoPaperCream else DecoMat.copy(alpha = 0.88f),
            border = if (message != null) null else BorderStroke(1.dp, DecoGold.copy(alpha = 0.4f)),
            shadowElevation = if (message != null) 6.dp else 0.dp,
            modifier = Modifier
                .animateContentSize(motion.settleSpec())
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                .testTag(if (message != null) "cleaner_undo_chip" else "cleaner_undo_quiet")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = if (message != null) 16.dp else 4.dp, end = 4.dp)
            ) {
                if (message != null) Text(
                    text = message,
                    style = DecoType.Control,
                    color = com.example.ui.theme.DecoInkDeep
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
                        color = if (message != null) DecoVermInk else DecoInkOnGround.copy(alpha = 0.82f)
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
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun CleanerDecisionOrbs(
    sideOrbSize: androidx.compose.ui.unit.Dp,
    mainOrbSize: androidx.compose.ui.unit.Dp,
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

/** 长按卡片弹出的「更多」：归入相册、先跳过、（连拍）逐帧对比。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CleanerMoreSheet(
    target: CleanupCardItem,
    canSkip: Boolean,
    onDismiss: () -> Unit,
    onAssignAlbum: () -> Unit,
    onSkip: () -> Unit,
    onCompare: (() -> Unit)?
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DecoMat,
        shape = RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp),
        dragHandle = { DecoSheetDragHandle() },
        modifier = Modifier.testTag("cleaner_more_sheet")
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
            CleanerMoreRow(
                label = stringResource(R.string.cleaner_action_assign_album),
                description = stringResource(R.string.cleaner_action_assign_album_cd),
                tag = "arc_assign_album_button",
                onClick = onAssignAlbum
            )
            if (onCompare != null) {
                CleanerMoreRow(
                    label = stringResource(R.string.cleaner_more_compare),
                    description = stringResource(R.string.cleaner_more_compare),
                    tag = "more_compare_button",
                    onClick = onCompare
                )
            }
            if (canSkip) {
                CleanerMoreRow(
                    label = stringResource(R.string.cleaner_action_skip),
                    description = stringResource(R.string.cleaner_more_skip_cd),
                    tag = "arc_skip_button",
                    onClick = onSkip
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
            color = DecoInkOnGround
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(DecoInkOnGround.copy(alpha = 0.12f))
    )
}
