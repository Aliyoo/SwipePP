package com.example.ui.screens.cleaner

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import com.example.ui.screens.issue.ArtText
import com.example.ui.screens.issue.DoubleRule
import com.example.ui.screens.issue.EditorialText
import com.example.ui.screens.issue.HairRule
import com.example.ui.screens.issue.MonoLine
import com.example.R
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.CleanerEntrySource
import com.example.ui.components.CleanedCompletionBadge
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.GalleryActionButton
import com.example.ui.components.GalleryButtonTone
import com.example.ui.components.formatStorageSize
import com.example.ui.components.monthChineseName
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoVermInk
import com.example.sensor.rememberHapticEngine
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.LocalFlipYearPalette
import com.example.ui.theme.LocalMotion
import com.example.ui.theme.MotionTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------
// 摩登画报 · 屏内一次性取色与共享助手（design-demos/deco-app.html 取材）
// ---------------------------------------------------------------------------

// 朱红警示字改走 theme/Color.kt 令牌 DecoVermInk（原型 THEMES.vermInk：暗夜暗房 #F0705F / 日光画廊 #A02A1E）。

/**
 * 朱红通栏动作条（原型 VermStrip 变体）：朱红实底 + 纸黄字（主 20sp / 徽记 13sp），
 * 画片圆角 3dp，顶部 1dp 纸黄弱光。决定性动作共用。
 */
@Composable
internal fun DecoVermStripButton(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    leadingIconKind: DecoIconKind? = null,
    height: Dp = 52.dp,
    enabled: Boolean = true,
    // 宽通栏（完成页/连拍主 CTA）保持 20sp/2sp 画报标题字；
    // 三等分次级底栏（连拍「整组舍弃」）需收窄字号避免 4 字截断并与邻钮字号齐平
    titleFontSize: TextUnit = 20.sp,
    titleLetterSpacing: TextUnit = 2.sp,
    horizontalPadding: Dp = 14.dp,
    centerTitle: Boolean = false
) {
    val palette = LocalFlipYearPalette.current
    val motion = LocalMotion.current
    val gold = palette.decoGold
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = motion.tapSpec(),
        label = "deco_verm_strip_scale"
    )

    Surface(
        shape = RoundedCornerShape(3.dp),
        color = palette.decoVerm,
        border = BorderStroke(1.dp, DecoPaperCream.copy(alpha = 0.22f)),
        shadowElevation = 8.dp,
        modifier = modifier
            .heightIn(min = height)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(RoundedCornerShape(3.dp))
            .semantics(mergeDescendants = true) {
                contentDescription = if (badgeText.isNullOrBlank()) title else "$title，$badgeText"
            }
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = DecoPaperCream),
                enabled = enabled,
                onClick = onClick
            )
            .drawBehind {
                drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.18f))))
                drawLine(
                    color = DecoPaperCream.copy(alpha = 0.22f),
                    start = Offset(0f, 0.8.dp.toPx()),
                    end = Offset(size.width, 0.8.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
            }
    ) {
        val stackBadgeBelowTitle = !badgeText.isNullOrBlank() && LocalConfiguration.current.fontScale >= 1.75f
        if (stackBadgeBelowTitle) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (leadingIconKind != null) {
                        DecoIcon(
                            kind = leadingIconKind,
                            color = DecoPaperCream,
                            iconSize = 24.dp
                        )
                    }
                    Text(
                        text = title,
                        fontSize = titleFontSize,
                        fontFamily = DecoDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = DecoPaperCream,
                        letterSpacing = titleLetterSpacing,
                        maxLines = 2,
                        overflow = TextOverflow.Clip,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(2.dp),
                    color = DecoPaperCream.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, gold.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = badgeText.orEmpty(),
                        fontFamily = if (badgeText.orEmpty().any { it.code in 0x4E00..0x9FFF }) DecoDisplayFontFamily else DecoDataFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = DecoPaperCream,
                        maxLines = 2,
                        overflow = TextOverflow.Clip,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (centerTitle) Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                else Arrangement.spacedBy(10.dp)
            ) {
                if (leadingIconKind != null) {
                    DecoIcon(
                        kind = leadingIconKind,
                        color = DecoPaperCream,
                        iconSize = 24.dp
                    )
                }
                Text(
                    text = title,
                    fontSize = titleFontSize,
                    fontFamily = DecoDisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = DecoPaperCream,
                    letterSpacing = titleLetterSpacing,
                    maxLines = 2,
                    overflow = TextOverflow.Clip,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(2.dp),
                        color = DecoPaperCream.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, gold.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = badgeText,
                            // 徽记含汉字（「34 项」）走画报美术字；纯数字体积（「1.2 GB」）保留 mono 遥测语法
                            fontFamily = if (badgeText.any { it.code in 0x4E00..0x9FFF }) DecoDisplayFontFamily else DecoDataFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = DecoPaperCream,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CleanupCompletedCelebration(
    title: String,
    monthNumber: Int?,
    completedDay: Int?,
    remainingInFullQueue: Int,
    sessionKeptCount: Int,
    sessionFavoritedCount: Int,
    sessionTrashedCount: Int,
    sessionTrashedBytes: Long,
    entrySource: CleanerEntrySource,
    onContinueFullMonth: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenMonthlyTreasures: (() -> Unit)? = null,
    onUndoLast: (() -> Unit)? = null,
    coverYear: Int? = null,
    yearCoverCandidates: List<PhotoItemEntity> = emptyList(),
    onSelectYearbookCover: ((PhotoItemEntity) -> Unit)? = null,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSingleDayFinishedWithMoreInMonth = completedDay != null && remainingInFullQueue > 0
    val ordinaryKeptCount = (sessionKeptCount - sessionFavoritedCount).coerceAtLeast(0)
    val palette = LocalFlipYearPalette.current
    val motion = LocalMotion.current
    val haptics = rememberHapticEngine()
    val decoGold = palette.decoGold
    val decoMat = palette.decoMat
    val inkOnGround = palette.decoInkOnGround
    val vermInk = DecoVermInk

    // 三组交错入场（间隔 MotionTokens.STAGGER_MS = 30ms）：
    // 1. 审毕朱印落章（stampSpec） 2. 三栏大数字账 3. 底部动作条
    val statsReveal = remember(motion.reduced) { Animatable(if (motion.reduced) 1f else 0f) }
    val actionsReveal = remember(motion.reduced) { Animatable(if (motion.reduced) 1f else 0f) }
    LaunchedEffect(motion.reduced) {
        if (motion.reduced) {
            statsReveal.snapTo(1f)
            actionsReveal.snapTo(1f)
            return@LaunchedEffect
        }
        launch {
            delay(MotionTokens.STAGGER_MS.toLong())
            statsReveal.animateTo(1f, animationSpec = motion.settleSpec())
        }
        launch {
            delay(MotionTokens.STAGGER_MS * 2L)
            actionsReveal.animateTo(1f, animationSpec = motion.fadeInSpec())
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp)
            .testTag("cleanup_completion_screen"),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 审毕页：等宽题签 + 大号展示体结语 + 朱红「审毕」印，三栏大数字账（留下 / 珍藏 / 移出）。
        MonoLine(
            text = "${title.uppercase()} · 审毕",
            color = decoGold,
            modifier = Modifier.testTag("completion_kicker")
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ArtText(
                text = when {
                    completedDay != null && monthNumber != null -> "${monthChineseName(monthNumber)}${completedDay}日\n看完了"
                    monthNumber != null -> "${monthChineseName(monthNumber)}\n看完了"
                    else -> "这一组\n看完了"
                },
                style = EditorialText.disp(44.sp, spacing = 2.sp).copy(lineHeight = 50.sp),
                color = inkOnGround,
                maxLines = 2,
                modifier = Modifier.testTag("completion_headline")
            )
            ReviewedSeal(onStampLanded = { haptics.swipeKeepConfirm() })
        }
        Spacer(modifier = Modifier.height(16.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val p = statsReveal.value
                    alpha = p
                    translationY = if (motion.reduced) 0f else (1f - p) * 12.dp.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            DoubleRule(color = decoGold)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {}
                    .testTag("completion_session_stats")
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.Top
            ) {
                CompletionCount(
                    label = stringResource(R.string.completion_metric_keep),
                    value = ordinaryKeptCount,
                    foot = null,
                    accent = inkOnGround,
                    modifier = Modifier.weight(1f)
                )
                CompletionCount(
                    label = stringResource(R.string.completion_metric_treasure),
                    value = sessionFavoritedCount,
                    foot = null,
                    accent = decoGold,
                    modifier = Modifier.weight(1f)
                )
                CompletionCount(
                    label = stringResource(R.string.cleaner_app_staged),
                    value = sessionTrashedCount,
                    foot = if (sessionTrashedBytes > 0L) formatStorageSize(sessionTrashedBytes) else null,
                    accent = vermInk,
                    modifier = Modifier.weight(1f)
                )
            }
            HairRule(modifier = Modifier.fillMaxWidth(), color = decoGold)

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = if (isSingleDayFinishedWithMoreInMonth) {
                    stringResource(R.string.completion_single_day_more, remainingInFullQueue)
                } else if (sessionTrashedCount > 0) {
                    stringResource(R.string.cleaner_staged_explanation)
                } else {
                    stringResource(R.string.completion_all_kept)
                },
                style = EditorialText.disp(14.sp),
                color = inkOnGround.copy(alpha = 0.72f),
                textAlign = TextAlign.Center
            )
        }

        if (coverYear != null && yearCoverCandidates.isNotEmpty() && onSelectYearbookCover != null) {
            Spacer(modifier = Modifier.height(16.dp))
            // 整理回流闭环：本月珍藏直接定格为年度封面，无需再进封面工坊找照片
            Surface(
                shape = RoundedCornerShape(3.dp),
                color = decoMat,
                border = BorderStroke(1.dp, decoGold.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("completion_cover_picker")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.completion_cover_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = DecoDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = inkOnGround
                    )
                    Text(
                        text = stringResource(R.string.completion_cover_section_subtitle, coverYear),
                        fontSize = 12.sp,
                        color = inkOnGround.copy(alpha = 0.66f)
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(yearCoverCandidates, key = { it.id }) { coverPhoto ->
                            PhotoArtwork(
                                photo = coverPhoto,
                                contentDescription = stringResource(R.string.completion_cover_photo_cd),
                                showVideoBadge = false,
                                downsampleTier = ImageDownsampleTier.GRID_THUMB,
                                targetSizePx = 192,
                                modifier = Modifier
                                    .size(width = 64.dp, height = 66.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .border(1.dp, decoGold.copy(alpha = 0.55f), RoundedCornerShape(3.dp))
                                    .clickable(role = Role.Button) { onSelectYearbookCover(coverPhoto) }
                                    .testTag("completion_cover_candidate_${coverPhoto.id}")
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val p = actionsReveal.value
                    alpha = p
                    translationY = if (motion.reduced) 0f else (1f - p) * 10.dp.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (onUndoLast != null) {
                GalleryActionButton(
                    text = stringResource(R.string.action_undo),
                    leadingIconKind = DecoIconKind.UNDO,
                    iconTint = decoGold,
                    onClick = onUndoLast,
                    tone = GalleryButtonTone.IMMERSIVE,
                    height = 48.dp,
                    shape = RoundedCornerShape(3.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("completion_undo_last_button")
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (sessionFavoritedCount > 0 && onOpenMonthlyTreasures != null) {
                GalleryActionButton(
                    text = stringResource(R.string.completion_open_month_treasures),
                    leadingIconKind = DecoIconKind.FAVORITE,
                    iconTint = decoGold,
                    onClick = onOpenMonthlyTreasures,
                    tone = GalleryButtonTone.IMMERSIVE,
                    height = 48.dp,
                    shape = RoundedCornerShape(3.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("completion_open_treasures_button")
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (isSingleDayFinishedWithMoreInMonth) {
                DecoVermStripButton(
                    title = stringResource(R.string.completion_continue_month_remaining),
                    badgeText = stringResource(R.string.completion_remaining_items, remainingInFullQueue),
                    leadingIconKind = DecoIconKind.SWIPE_CLEANUP,
                    onClick = onContinueFullMonth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("continue_full_month_button")
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (sessionTrashedCount > 0) {
                    GalleryActionButton(
                        text = stringResource(R.string.ledger_open_vault_with_size, formatStorageSize(sessionTrashedBytes)),
                        leadingIconKind = DecoIconKind.DELETE,
                        iconTint = vermInk,
                        onClick = onOpenVault,
                        tone = GalleryButtonTone.IMMERSIVE,
                        height = 48.dp,
                        shape = RoundedCornerShape(3.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("completion_open_vault_button")
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    DecoGoldTextLink(
                        text = stringResource(entrySource.backLabelRes),
                        gold = decoGold,
                        onClick = onDone,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("cleanup_done_button")
                    )
                } else {
                    GalleryActionButton(
                        text = stringResource(entrySource.backLabelRes),
                        onClick = onDone,
                        tone = GalleryButtonTone.IMMERSIVE,
                        height = 48.dp,
                        shape = RoundedCornerShape(3.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cleanup_done_button")
                    )
                }
            } else {
                if (sessionTrashedCount > 0) {
                    DecoVermStripButton(
                        title = stringResource(R.string.cleaner_open_vault),
                        badgeText = formatStorageSize(sessionTrashedBytes),
                        leadingIconKind = DecoIconKind.DELETE,
                        onClick = onOpenVault,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("completion_open_vault_button")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    GalleryActionButton(
                        text = stringResource(entrySource.backLabelRes),
                        onClick = onDone,
                        tone = GalleryButtonTone.IMMERSIVE,
                        height = 48.dp,
                        shape = RoundedCornerShape(3.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cleanup_done_button")
                    )
                } else {
                    DecoVermStripButton(
                        title = stringResource(entrySource.backLabelRes),
                        onClick = onDone,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cleanup_done_button")
                    )
                }
            }
        }
    }
}

/** 金色下划线文字入口（画报弱动作，呼应原型「撤销上一步」金下划线） */
@Composable
private fun DecoGoldTextLink(
    text: String,
    gold: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TextButton(
        onClick = onClick,
        modifier = modifier
    ) {
        Text(
            text = text,
            style = DecoType.Control.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
            color = gold,
            textDecoration = TextDecoration.Underline
        )
    }
}

@Composable
private fun CompletionMetricSlot(
    label: String,
    value: String,
    subLabel: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val inkOnGround = DecoInkOnGround
    Column(
        modifier = modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            style = DecoType.Meta,
            color = inkOnGround.copy(alpha = 0.55f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            fontFamily = DecoDataFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subLabel,
            style = DecoType.Meta,
            color = inkOnGround.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 审毕朱印：朱红方印内衬纸黄细框，「审毕」两字竖排，入场以 stampSpec 盖印落章。 */
@Composable
private fun ReviewedSeal(
    modifier: Modifier = Modifier,
    onStampLanded: () -> Unit = {}
) {
    val verm = LocalFlipYearPalette.current.decoVerm
    val motion = LocalMotion.current
    val stampScale = remember(motion.reduced) { Animatable(if (motion.reduced) 1f else 1.32f) }
    val stampRotation = remember(motion.reduced) { Animatable(if (motion.reduced) -6f else -16f) }
    val stampAlpha = remember(motion.reduced) { Animatable(if (motion.reduced) 1f else 0f) }

    LaunchedEffect(motion.reduced) {
        if (motion.reduced) {
            stampScale.snapTo(1f)
            stampRotation.snapTo(-6f)
            stampAlpha.snapTo(1f)
            return@LaunchedEffect
        }
        launch { stampAlpha.animateTo(1f, animationSpec = motion.tapSpec()) }
        launch { stampRotation.animateTo(-6f, animationSpec = motion.stampSpec()) }
        stampScale.animateTo(1f, animationSpec = motion.stampSpec())
        onStampLanded()
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer {
                scaleX = stampScale.value
                scaleY = stampScale.value
                rotationZ = stampRotation.value
                alpha = stampAlpha.value
            }
            .size(width = 46.dp, height = 58.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(verm)
            .padding(3.dp)
            .border(1.dp, DecoPaperCream.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
            .testTag("completion_reviewed_seal")
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            "审毕".forEach { c ->
                Text(c.toString(), style = EditorialText.disp(17.sp, DecoPaperCream).copy(lineHeight = 19.sp))
            }
        }
    }
}

/** 审毕账：等宽小标 + 衬线大数字 + 可选脚注。 */
@Composable
private fun CompletionCount(
    label: String,
    value: Int,
    foot: String?,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val inkOnGround = DecoInkOnGround
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        MonoLine(text = label, color = inkOnGround.copy(alpha = 0.6f))
        Text(
            text = value.toString(),
            style = EditorialText.serif(46.sp, accent),
            maxLines = 1
        )
        MonoLine(text = foot ?: "\u00a0", color = accent.copy(alpha = 0.85f))
    }
}
