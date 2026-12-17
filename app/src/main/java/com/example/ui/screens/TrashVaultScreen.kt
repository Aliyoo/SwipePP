package com.example.ui.screens

import com.example.ui.screens.issue.ArtText
import com.example.ui.screens.issue.DoubleRule
import com.example.ui.screens.issue.EditorialText
import com.example.ui.screens.issue.MonoLine
import com.example.ui.screens.issue.HairRule
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import com.example.ui.screens.issue.pad2
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.ui.components.DecoBackLink
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconControl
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
import com.example.ui.theme.LocalMotion

// ------------------------------------------------------------------
// 回收站 · 摩登画报 屏内一次性色彩与常数
// 地面文字一律从主题 deco 令牌（ink/gold）派生；以下硬色仅允许出现在
// 照片暗部压底 / 朱红底 / 画报错位阴影上（可读性红线）。
// ------------------------------------------------------------------

// 压照片暗 scrim：线性 0.62 → 透明 → 0.94（deco-app.html 可读性红线）
internal val VaultPhotoScrimTop = Color.Black.copy(alpha = 0.62f)
internal val VaultPhotoScrimBottom = Color.Black.copy(alpha = 0.94f)
// 照片暗部上的深底签（原型 rgba(19,41,31,0.88)）
internal val VaultSignDarkBg = Color(0xFF13291F).copy(alpha = 0.88f)
// 美术字错位阴影（原型 artShadow 2/4/6dp）
internal val VaultArtShadowBlack = Color.Black.copy(alpha = 0.55f)
internal val VaultArtShadowBlur = Color.Black.copy(alpha = 0.35f)

// 临期示警阈值：暂存 ≥14 天以朱红签示警。
// 回收站保留期无倒计时（见 vault_retention_note：确认后才清理），
// 故以「暂存愈久」替代原型「剩 N 天」的临期语义。
internal const val VaultUrgentStagedDays = 14

// 放射太阳纹 24 扇形（deco 造型语法）
internal const val VaultSunburstWedges = 24

// 金描边上的字色：主题派生（dark onGold=ground，light onGold=mat）
internal val VaultOnGold: Color
    @Composable get() = if (LocalIsDarkTheme.current) DecoGround else DecoMat

internal val VaultDecoShape = RoundedCornerShape(3.dp)
internal val VaultTileShape = RoundedCornerShape(2.dp)

@Composable
fun TrashVaultScreen(
    uiState: FlipYearUiState,
    onRestorePhoto: (PhotoItemEntity) -> Unit,
    onRestoreAll: (List<PhotoItemEntity>) -> Unit,
    onConfirmPurgeTargets: (List<PhotoItemEntity>) -> Unit,
    canActOnMedia: (List<PhotoItemEntity>) -> Boolean = { true },
    onClearSessionFilter: () -> Unit = {},
    onBrowseToOrganize: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    backLabel: String? = null,
    modifier: Modifier = Modifier,
    pendingSelectionIds: Set<Long> = emptySet(),
    recoveryCount: Int = 0,
    onOpenRecovery: () -> Unit = {},
    onActionDockHeightChanged: (Dp) -> Unit = {}
) {
    var showPurgeDialog by remember { mutableStateOf(false) }
    var savedPurgeSelectionIds by remember { mutableStateOf<Set<Long>?>(null) }
    var savedPurgeTargetIds by remember { mutableStateOf<Set<Long>?>(null) }
    var resumePurgeSheetAfterPreview by remember { mutableStateOf(false) }
    var lightboxPhoto by remember { mutableStateOf<PhotoItemEntity?>(null) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var gridMode by rememberSaveable { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val scrolledPastMasthead by remember { derivedStateOf { gridState.firstVisibleItemIndex > 0 } }
    val haptics = rememberHapticEngine()
    val motion = LocalMotion.current

    val sessionFilterIds = uiState.vaultSessionFilterIds
    val displayedTrashed = remember(uiState.trashedPhotos, sessionFilterIds) {
        if (sessionFilterIds == null) uiState.trashedPhotos
        else uiState.trashedPhotos.filter { it.id in sessionFilterIds }
    }
    LaunchedEffect(displayedTrashed) {
        val validIds = displayedTrashed.map { it.id }.toSet()
        selectedIds = selectedIds.intersect(validIds)
    }

    val targets = remember(displayedTrashed, selectedIds) {
        if (selectedIds.isNotEmpty()) displayedTrashed.filter { it.id in selectedIds } else displayedTrashed
    }
    val purgeSheetTargets = remember(targets, savedPurgeTargetIds) {
        savedPurgeTargetIds?.let { ids -> targets.filter { it.id in ids } } ?: targets
    }
    val targetBytes = remember(targets) { targets.filterNot { it.isSample }.sumOf { it.fileSizeBytes } }
    val targetSampleCount = remember(targets) { targets.count { it.isSample } }
    val isPartialSelection = selectedIds.isNotEmpty()
    val allSelected = displayedTrashed.isNotEmpty() && selectedIds.size == displayedTrashed.size

    val floatingDockInset = LocalFloatingDockInset.current
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val density = LocalDensity.current
    var actionDockHeightPx by remember { mutableStateOf(0) }
    val actionDockHeight = if (displayedTrashed.isEmpty()) 0.dp else with(density) { actionDockHeightPx.toDp() }
    LaunchedEffect(actionDockHeight) { onActionDockHeightChanged(actionDockHeight) }

    VaultDecoGround(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
        ) {
            // Slim pinned utility bar: back link + compact running title when scrolled + list/grid view toggle
            val showTopUtilityRow = onBack != null || displayedTrashed.isNotEmpty() || scrolledPastMasthead
            if (showTopUtilityRow) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (onBack != null) {
                        val parent = backLabel ?: stringResource(R.string.cd_back)
                        DecoBackLink(
                            parentLabel = parent,
                            onClick = onBack,
                            testTag = "vault_back_button",
                            contentDescriptionText = stringResource(R.string.back_to_cd, parent)
                        )
                    }
                    if (scrolledPastMasthead && displayedTrashed.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.vault_title),
                            style = EditorialText.disp(17.sp, DecoInkOnGround),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (displayedTrashed.isNotEmpty()) {
                        DecoIconControl(
                            kind = if (gridMode) DecoIconKind.VIEW_AGENDA else DecoIconKind.GRID,
                            contentDescription = stringResource(
                                if (gridMode) R.string.vault_view_list_cd else R.string.vault_view_grid_cd
                            ),
                            tint = DecoGold,
                            onClick = { gridMode = !gridMode },
                            modifier = Modifier.testTag("vault_view_mode_toggle")
                        )
                    }
                }
            }

            if (pendingSelectionIds.isNotEmpty()) {
                val available = displayedTrashed.filter { it.id in pendingSelectionIds }.mapTo(mutableSetOf()) { it.id }
                Surface(
                    onClick = {
                        selectedIds = available
                        savedPurgeTargetIds = available
                        savedPurgeSelectionIds = available
                        showPurgeDialog = true
                    },
                    enabled = available.isNotEmpty(),
                    shape = VaultDecoShape,
                    color = DecoGold.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .heightIn(min = 48.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DecoIcon(DecoIconKind.INFO, DecoGold, iconSize = 16.dp)
                        Text(
                            text = stringResource(R.string.vault_edit_pending, pendingSelectionIds.size),
                            style = DecoType.ActionCompact,
                            color = DecoGold,
                            modifier = Modifier.weight(1f)
                        )
                        MonoLine("›", DecoGold, size = 14.sp)
                    }
                }
            }
            if (recoveryCount > 0) {
                Surface(
                    onClick = onOpenRecovery,
                    shape = VaultDecoShape,
                    color = DecoVerm.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, DecoVerm.copy(alpha = 0.58f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .heightIn(min = 48.dp)
                        .testTag("vault_open_recovery")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DecoIcon(DecoIconKind.SHIELD, DecoVerm, iconSize = 16.dp)
                        Text(
                            text = stringResource(R.string.vault_recovery_pending, recoveryCount),
                            style = DecoType.ActionCompact,
                            color = DecoVerm,
                            modifier = Modifier.weight(1f)
                        )
                        MonoLine("›", DecoVerm, size = 14.sp)
                    }
                }
            }

            // Session filter banner when arriving from Cleaner completion page
            if (sessionFilterIds != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 10.dp)
                        .clip(VaultDecoShape)
                        .background(DecoMat.copy(alpha = 0.92f))
                        .border(1.dp, DecoGold.copy(alpha = 0.45f), VaultDecoShape)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.vault_session_filter_only, displayedTrashed.size),
                            style = DecoType.Control.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                            color = DecoInkOnGround,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onClearSessionFilter,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("vault_clear_session_filter")
                        ) {
                            Text(
                                text = stringResource(R.string.vault_view_all_count, uiState.trashedPhotos.size),
                                style = DecoType.ActionCompact,
                                color = DecoGold
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = displayedTrashed.isEmpty(),
                transitionSpec = {
                    (fadeIn(animationSpec = motion.fadeInSpec()) +
                        scaleIn(initialScale = 0.98f, animationSpec = motion.settleSpec())) togetherWith
                        fadeOut(animationSpec = motion.fadeOutSpec())
                },
                label = "vault_empty_content_switch",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { isVaultEmpty ->
                if (isVaultEmpty) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val emptyViewportHeight = maxHeight
                        val filterHasHistory = sessionFilterIds != null && uiState.trashedPhotos.isNotEmpty()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .heightIn(min = emptyViewportHeight)
                                .padding(
                                    start = 24.dp,
                                    end = 24.dp,
                                    top = 6.dp,
                                    bottom = 24.dp + floatingDockInset + navBarBottom
                                ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                MonoLine("OUTTAKES · 撤稿", DecoGold)
                                ArtText(
                                    text = stringResource(R.string.vault_title),
                                    style = EditorialText.disp(34.sp, DecoInkOnGround, spacing = 4.sp).copy(lineHeight = 42.sp),
                                    color = DecoInkOnGround,
                                    modifier = Modifier.testTag("vault_title")
                                )
                                DoubleRule(Modifier.padding(top = 6.dp))
                                Text(
                                    text = stringResource(R.string.vault_retention_note),
                                    style = EditorialText.disp(13.sp, DecoInkOnGround.copy(alpha = 0.72f)).copy(lineHeight = 19.sp),
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                            Spacer(Modifier.height(28.dp))
                            DecoIcon(kind = DecoIconKind.SHIELD, color = DecoGold, iconSize = 48.dp)
                            VaultArtText(
                                text = stringResource(
                                    if (filterHasHistory) R.string.vault_session_filter_empty_title
                                    else R.string.vault_empty_title
                                ),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (filterHasHistory) {
                                    stringResource(R.string.vault_session_filter_empty_body, uiState.trashedPhotos.size)
                                } else {
                                    stringResource(R.string.vault_empty_body)
                                },
                                fontSize = 13.sp,
                                color = DecoInkOnGround.copy(alpha = 0.66f),
                                textAlign = TextAlign.Center
                            )
                            if (onBrowseToOrganize != null && !filterHasHistory) {
                                VaultDecoOutlineButton(
                                    text = stringResource(R.string.vault_empty_organize_cta),
                                    onClick = onBrowseToOrganize,
                                    modifier = Modifier.testTag("vault_empty_organize_button")
                                )
                            }
                            VaultHistoryNote(
                                totalPurgedBytes = uiState.stats.totalPurgedBytes,
                                totalCompressedSavedBytes = uiState.stats.totalCompressedSavedBytes,
                                pendingSystemTrashBytes = uiState.stats.pendingSystemTrashBytes,
                                pendingSystemTrashCount = uiState.stats.pendingSystemTrashCount,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(if (gridMode) 3 else 1),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 2.dp,
                            bottom = actionDockHeight.coerceAtLeast(68.dp) + 24.dp + floatingDockInset + navBarBottom
                        ),
                        horizontalArrangement = Arrangement.spacedBy(if (gridMode) 6.dp else 0.dp),
                        verticalArrangement = Arrangement.spacedBy(if (gridMode) 6.dp else 0.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("vault_photo_grid")
                    ) {
                    // Scrollable editorial masthead — rolls away cleanly to maximize review viewport
                    item(key = "vault_editorial_masthead", span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 6.dp)
                        ) {
                            MonoLine("OUTTAKES · 撤稿", DecoGold)
                            ArtText(
                                text = stringResource(R.string.vault_title),
                                style = EditorialText.disp(34.sp, DecoInkOnGround, spacing = 4.sp).copy(lineHeight = 42.sp),
                                color = DecoInkOnGround,
                                modifier = Modifier.testTag("vault_title")
                            )
                            DoubleRule(Modifier.padding(top = 6.dp))
                            Text(
                                text = stringResource(R.string.vault_retention_note),
                                style = EditorialText.disp(12.5.sp, DecoInkOnGround.copy(alpha = 0.72f)).copy(lineHeight = 18.sp),
                                modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
                            )
                        }
                    }

                    // Framed summary panel: art-figure pending space + history metrics
                    item(key = "vault_summary_header", span = { GridItemSpan(maxLineSpan) }) {
                        VaultGoldFrame(modifier = Modifier.fillMaxWidth()) {
                            VaultCompactSummaryContent(
                                deviceBytes = targetBytes,
                                targetsCount = targets.size,
                                sampleCount = targetSampleCount,
                                totalPurgedBytes = uiState.stats.totalPurgedBytes,
                                totalCompressedSavedBytes = uiState.stats.totalCompressedSavedBytes,
                                pendingSystemTrashBytes = uiState.stats.pendingSystemTrashBytes,
                                pendingSystemTrashCount = uiState.stats.pendingSystemTrashCount
                            )
                        }
                    }

                    item(key = "vault_select_bar", span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isPartialSelection) {
                                    stringResource(R.string.vault_selection_count, selectedIds.size, displayedTrashed.size)
                                } else {
                                    stringResource(R.string.vault_selection_hint)
                                },
                                fontSize = 12.sp,
                                color = DecoInkOnGround.copy(alpha = 0.62f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    selectedIds = if (allSelected) {
                                        emptySet()
                                    } else {
                                        displayedTrashed.map { it.id }.toSet()
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("vault_toggle_select_all")
                            ) {
                                Text(
                                    text = stringResource(if (allSelected) R.string.vault_unselect_all else R.string.vault_select_all),
                                    style = DecoType.Action,
                                    color = DecoGold
                                )
                            }
                        }
                    }

                    itemsIndexed(displayedTrashed, key = { _, p -> p.id }) { index, photo ->
                        val isSelected = photo.id in selectedIds
                        if (gridMode) {
                            OuttakeGridTile(
                                photo = photo,
                                isSelected = isSelected,
                                onToggleSelect = {
                                    haptics.bookshelfDetent()
                                    selectedIds = if (isSelected) selectedIds - photo.id else selectedIds + photo.id
                                },
                                onPreview = {
                                    if (isPartialSelection) {
                                        haptics.bookshelfDetent()
                                        selectedIds = if (isSelected) selectedIds - photo.id else selectedIds + photo.id
                                    } else {
                                        lightboxPhoto = photo
                                    }
                                },
                                modifier = Modifier.animateItem(placementSpec = motion.settleSpec())
                            )
                        } else {
                            OuttakeRow(
                                index = index,
                                photo = photo,
                                isSelected = isSelected,
                                onToggleSelect = {
                                    haptics.bookshelfDetent()
                                    selectedIds = if (isSelected) selectedIds - photo.id else selectedIds + photo.id
                                },
                                onPreview = {
                                    if (isPartialSelection) {
                                        haptics.bookshelfDetent()
                                        selectedIds = if (isSelected) selectedIds - photo.id else selectedIds + photo.id
                                    } else {
                                        lightboxPhoto = photo
                                    }
                                },
                                onRestore = {
                                    haptics.undoPulse()
                                    selectedIds = selectedIds - photo.id
                                    onRestorePhoto(photo)
                                },
                                modifier = Modifier.animateItem(placementSpec = motion.settleSpec())
                            )
                        }
                    }
                    }
                }
            }
        }

        // Thumb-friendly Floating Bottom Action Dock (画报金线坞：还原金边 + 确认清理朱红)
        AnimatedVisibility(
            visible = displayedTrashed.isNotEmpty(),
            enter = fadeIn(animationSpec = motion.fadeInSpec()) +
                slideInVertically(animationSpec = motion.settleSpec()) { it / 2 },
            exit = fadeOut(animationSpec = motion.fadeOutSpec()) +
                slideOutVertically(animationSpec = motion.fadeOutSpec()) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = floatingDockInset + navBarBottom + 10.dp
                )
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { actionDockHeightPx = it.height }
                    .shadow(
                        elevation = 12.dp,
                        shape = VaultDecoShape,
                        ambientColor = Color.Black.copy(alpha = 0.38f),
                        spotColor = Color.Black.copy(alpha = 0.38f)
                    )
                    .clip(VaultDecoShape)
                    .background(DecoMat.copy(alpha = 0.97f))
                    .border(1.dp, DecoGold.copy(alpha = 0.5f), VaultDecoShape)
                    .padding(8.dp)
                    .testTag("vault_action_dock")
            ) {
                val stackActions = maxWidth < 328.dp || (density.fontScale >= 1.25f && maxWidth < 470.dp)
                val restoreAction: @Composable (Modifier) -> Unit = { actionModifier ->
                    VaultDecoOutlineButton(
                        text = if (isPartialSelection) stringResource(R.string.vault_restore_selected_count, targets.size)
                            else stringResource(R.string.action_restore_all),
                        leadingIconKind = DecoIconKind.RESTORE,
                        onClick = {
                            if (canActOnMedia(targets)) {
                                haptics.undoPulse()
                                onRestoreAll(targets)
                                selectedIds = emptySet()
                            }
                        },
                        modifier = actionModifier.testTag("vault_restore_all_button")
                    )
                }
                val reviewAction: @Composable (Modifier) -> Unit = { actionModifier ->
                    VaultDecoVermilionButton(
                        title = if (isPartialSelection) stringResource(R.string.vault_review_purge_selected, targets.size) else stringResource(R.string.vault_review_purge_all),
                        badgeText = vaultTargetBadge(targets.size, targetSampleCount, targetBytes),
                        leadingIconKind = DecoIconKind.VAULT,
                        danger = false,
                        wrapTitle = true,
                        onClick = {
                            savedPurgeSelectionIds = null
                            savedPurgeTargetIds = null
                            showPurgeDialog = true
                        },
                        modifier = actionModifier.testTag("vault_purge_button")
                    )
                }
                if (stackActions) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        restoreAction(Modifier.fillMaxWidth())
                        reviewAction(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        restoreAction(Modifier.weight(0.92f))
                        reviewAction(Modifier.weight(1.45f))
                    }
                }
            }
        }
    }

    lightboxPhoto?.let { photo ->
        val lightboxPhotos = savedPurgeTargetIds
            ?.takeIf { resumePurgeSheetAfterPreview }
            ?.let { ids -> displayedTrashed.filter { it.id in ids } }
            ?: displayedTrashed
        val startIdx = lightboxPhotos.indexOfFirst { it.id == photo.id }.coerceAtLeast(0)
        PhotoDetailLightbox(
            photo = photo,
            photos = lightboxPhotos,
            initialIndex = startIdx,
            onDismiss = {
                lightboxPhoto = null
                if (resumePurgeSheetAfterPreview) {
                    resumePurgeSheetAfterPreview = false
                    showPurgeDialog = true
                }
            },
            onRestore = onRestorePhoto
        )
    }

    if (showPurgeDialog && purgeSheetTargets.isNotEmpty()) {
        VaultPurgeConfirmationSheet(
            initialTargets = purgeSheetTargets,
            initialSelectedIds = savedPurgeSelectionIds,
            mediaAccess = uiState.mediaAccessLevel,
            onDismiss = {
                savedPurgeSelectionIds = null
                savedPurgeTargetIds = null
                showPurgeDialog = false
            },
            onPreview = { photo, currentTargetIds, currentSelection ->
                savedPurgeTargetIds = currentTargetIds
                savedPurgeSelectionIds = currentSelection
                resumePurgeSheetAfterPreview = true
                showPurgeDialog = false
                lightboxPhoto = photo
            },
            onConfirm = { confirmedTargets ->
                if (!canActOnMedia(confirmedTargets)) return@VaultPurgeConfirmationSheet
                haptics.swipeDeleteConfirm()
                savedPurgeSelectionIds = null
                savedPurgeTargetIds = null
                showPurgeDialog = false
                onConfirmPurgeTargets(confirmedTargets)
                selectedIds = confirmedTargets.mapTo(mutableSetOf()) { it.id }
            }
        )
    }
}
