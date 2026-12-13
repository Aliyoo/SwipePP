package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CollageBackdropStyle
import com.example.data.CollageExportResult
import com.example.data.CollageSlotTransform
import com.example.data.MediaAccessLevel
import com.example.data.PhotoItemEntity
import com.example.data.PrivacyIndexSnapshot
import com.example.data.YearbookCoverMode
import com.example.sensor.rememberHapticEngine
import com.example.ui.BackgroundWorkKind
import com.example.ui.FlipYearUiState
import com.example.ui.ScanErrorKind
import com.example.ui.ScanErrorState
import com.example.ui.LocalFloatingDockInset
import com.example.ui.MediaFilter
import com.example.ui.resumableCleanup
import com.example.ui.components.Adaptive3DBookshelfCarousel
import com.example.ui.components.AppSettingsSheet
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoVermStrip
import com.example.ui.components.ArtisticGalleryBackdrop
import com.example.ui.components.CollageTemplate
import com.example.ui.components.ContinueCleanupCard
import com.example.ui.components.DecoEditorialTab
import com.example.ui.components.DecoEditorialTabDivider
import com.example.ui.components.GalleryActionButton
import com.example.ui.components.GalleryButtonTone
import com.example.ui.components.formatStorageSize
import com.example.ui.components.ThemeAppearanceSheet
import com.example.ui.components.YearbookCoverStudioSheet
import com.example.ui.components.decoPaperGroundBackground
import com.example.ui.screens.bookshelf.BookshelfStorageLedgerSheet
import com.example.ui.screens.bookshelf.EmptyLibraryPermissionCard
import com.example.ui.screens.bookshelf.ModernYearbook3DCard
import com.example.ui.screens.bookshelf.decoGanzhiOfYear
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.DefaultStartTab
import com.example.ui.theme.EditorialSerifFontFamily
import com.example.ui.theme.FlipbookDefaultView
import com.example.ui.theme.GalleryGridDensity
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFlipYearPalette
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.TimelineSortOrder
import com.example.ui.theme.UserPreferences
import com.example.ui.theme.YearbookCoverStyle
import com.example.ui.theme.isReducedMotionEnabled
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * 摩登画报 · 影集首屏：画报纸纹地面 + 编辑式顶部（品牌字标/可点存储账本 pill/主题·设置圆钮）
 * + 全部·照片·视频文本 tab 条 + 沉浸画册（3D 年度影集轮播 × 金双框画片 × 美术字大年份）
 * + 底部年历格年份选择（5 格、选中朱点）+ 朱红通栏双动作条（翻阅月历 / 进入整理）。
 *
 * 功能基线与主分支 87a2cd3 对齐：扫描、授权、部分授权提示、示例加载/移除、换封面工作室、
 * 存储账本、主题与设置 sheets、翻页触感、中央卡点击进 Flipbook 全部保留。
 */
@Composable
fun BookshelfScreen(
    uiState: FlipYearUiState,
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    userPreferences: UserPreferences = UserPreferences(themeMode = themeMode),
    onSelectThemeMode: (AppThemeMode) -> Unit = {},
    onSelectTimelineSortOrder: (TimelineSortOrder) -> Unit = {},
    onToggleShowEmptyMonths: (Boolean) -> Unit = {},
    onSelectFlipbookDefaultView: (FlipbookDefaultView) -> Unit = {},
    onSelectDefaultStartTab: (DefaultStartTab) -> Unit = {},
    onSelectGalleryGridDensity: (GalleryGridDensity) -> Unit = {},
    onSelectYearbookCoverStyle: (YearbookCoverStyle) -> Unit = {},
    onToggleShakeUndo: (Boolean) -> Unit = {},
    onToggleCleanupStreak: (Boolean) -> Unit = {},
    onToggleSmartTagIndexing: (Boolean) -> Unit = {},
    onToggleOcrTextIndexing: (Boolean) -> Unit = {},
    loadPrivacyIndexSnapshot: suspend () -> PrivacyIndexSnapshot = { PrivacyIndexSnapshot(0, 0, 0, 0, 0) },
    onClearSmartTagIndex: (onComplete: () -> Unit) -> Unit = { it() },
    onClearOcrTextIndex: (onComplete: () -> Unit) -> Unit = { it() },
    onOpenPrivateAlbum: () -> Unit = {},
    onOpenYearbook: (Int) -> Unit,
    onStartYearCleanup: (year: Int, includeReviewed: Boolean) -> Unit = { _, _ -> },
    onReviewYear: ((Int) -> Unit)? = null,
    onContinueCleanup: () -> Unit = {},
    expandContinueCleanup: Boolean = true,
    onOpenVault: () -> Unit = {},
    onRequestMediaPermission: () -> Unit,
    onOpenSystemAppSettings: () -> Unit = {},
    recoveryCount: Int = 0,
    onOpenRecovery: () -> Unit = {},
    onRescanDeviceMedia: () -> Unit,
    onRetryBackgroundWork: () -> Unit = {},
    onSelectFilter: (MediaFilter) -> Unit,
    onLoadDemoArchive: () -> Unit,
    onRemoveDemoArchive: () -> Unit = {},
    onSaveYearbookCover: (
        year: Int,
        mode: YearbookCoverMode,
        selectedPhotoIds: List<Long>,
        intervalSeconds: Int,
        collageTemplateId: String,
        collageSpacingDp: Float,
        collageBackdrop: CollageBackdropStyle,
        slotTransforms: List<CollageSlotTransform>,
        onCompleted: (Boolean) -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _, completed -> completed(false) },
    onResetYearbookCover: (year: Int) -> Unit = {},
    onExportYearbookCollage: suspend (
        year: Int,
        photos: List<PhotoItemEntity>,
        template: CollageTemplate,
        spacingDp: Float,
        backdrop: CollageBackdropStyle,
        editionColorArgb: Int,
        slotTransforms: List<CollageSlotTransform>,
        includeYearWatermark: Boolean
    ) -> CollageExportResult = { _, _, _, _, _, _, _, _ ->
        CollageExportResult(false, "", "导出服务未就绪") // hardcoded-string-ok
    },
    modifier: Modifier = Modifier
) {
    val books = uiState.yearbooks
    val haptics = rememberHapticEngine()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val reducedMotion = remember(context) { isReducedMotionEnabled(context) }
    val palette = LocalFlipYearPalette.current
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var showStorageLedger by remember { mutableStateOf(false) }
    var customizingYear by remember { mutableStateOf<Int?>(null) }

    val resumableCleanup = uiState.activeCleanerSession.resumableCleanup()
    val floatingDockInset = LocalFloatingDockInset.current
    val totalMediaCount = uiState.totalImageCount + uiState.totalVideoCount
    val totalFreedBytes = uiState.stats.totalPurgedBytes
    val scanError = uiState.scanError?.takeUnless {
        it.kind == ScanErrorKind.PERMISSION_NONE || it.kind == ScanErrorKind.PERMISSION_PARTIAL
    }

    val groundInk = DecoInkOnGround
    val gold = DecoGold
    val verm = DecoVerm
    val mat = DecoMat

    // 摩登画报纸底：地面渐层（decoGround → decoGroundDeep）+ 极淡纸纹横丝
    Box(
        modifier = modifier
            .fillMaxSize()
            .decoPaperGroundBackground(palette.decoGround, palette.decoGroundDeep, groundInk)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(bottom = floatingDockInset)
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 编辑式顶部：品牌字标 + 可点存储账本 pill + 主题/设置玻璃圆钮（基线保留，画报重绘）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 14.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val summaryText = when {
                    uiState.pendingTrashBytes > 0L ->
                        stringResource(R.string.bookshelf_pending_release, formatStorageSize(uiState.pendingTrashBytes))
                    totalFreedBytes > 0L ->
                        stringResource(R.string.bookshelf_total_freed, formatStorageSize(totalFreedBytes))
                    totalMediaCount > 0 ->
                        stringResource(R.string.bookshelf_media_count_ledger, totalMediaCount)
                    else ->
                        stringResource(R.string.bookshelf_space_ledger)
                }
                val dotAccent = when {
                    uiState.pendingTrashBytes > 0L -> verm
                    totalFreedBytes > 0L -> gold
                    else -> gold.copy(alpha = 0.62f)
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        modifier = Modifier.testTag("bookshelf_brand_title"),
                        fontFamily = EditorialSerifFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 23.sp,
                        letterSpacing = 0.6.sp,
                        color = groundInk
                    )

                    // 画报金线账本 pill：内衬纸底 + 金描边 + 主题墨字（入口与 testTag 基线不变）
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .clickable { showStorageLedger = true }
                            .testTag("bookshelf_storage_summary"),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = mat.copy(alpha = 0.62f),
                            border = BorderStroke(1.dp, gold.copy(alpha = 0.55f)),
                            shadowElevation = 0.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(dotAccent)
                                )
                                Text(
                                    text = summaryText,
                                    style = DecoType.Meta,
                                    color = groundInk.copy(alpha = 0.82f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                DecoIcon(
                                    kind = DecoIconKind.CHEVRON_RIGHT,
                                    color = gold,
                                    iconSize = 13.dp
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.isScanningDevice) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = gold,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(18.dp)
                        )
                    }

                    if (resumableCleanup != null && !expandContinueCleanup) {
                        DecoHeaderSquareSeal(
                            onClick = onContinueCleanup,
                            modifier = Modifier.testTag("continue_cleanup_icon"),
                            targetSize = 48.dp
                        ) {
                            DecoIcon(
                                kind = DecoIconKind.SWIPE_CLEANUP,
                                color = groundInk,
                                iconSize = 20.dp,
                                contentDescription = stringResource(R.string.cleanup_resume_action)
                            )
                        }
                    }

                    // 画报方形双章：纸底墨字 + 1dp 金发线 + 3dp 方角（与封面 seal/sheet 圆角同语法），
                    // 替换旧磨砂玻璃圆钮，36dp 视觉 + 44dp 命中区
                    DecoHeaderSquareSeal(
                        onClick = { showThemeSheet = true },
                        modifier = Modifier.testTag("bookshelf_theme_button")
                    ) {
                        DecoIcon(
                            kind = when (themeMode) {
                                AppThemeMode.SYSTEM -> DecoIconKind.CONTRAST
                                AppThemeMode.LIGHT -> DecoIconKind.SUN
                                AppThemeMode.DARK -> DecoIconKind.MOON
                            },
                            color = groundInk,
                            iconSize = 18.dp,
                            contentDescription = stringResource(R.string.cd_theme_switcher)
                        )
                    }

                    DecoHeaderSquareSeal(
                        onClick = { showSettingsSheet = true },
                        modifier = Modifier.testTag("bookshelf_settings_button")
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.SETTINGS,
                            color = groundInk,
                            iconSize = 18.dp,
                            contentDescription = stringResource(R.string.cd_open_settings)
                        )
                    }
                }
            }

            // 示例影集提示的信息层级：当「仅有示例 + 未授权」两条提示同时成立时合并为单条横条，
            // 授权为主线动作（金），移除示例降级为文字链，封面不再被两条连续卡片压缩。
            val showSamplePermissionHint = books.isNotEmpty() && uiState.mediaAccessLevel == MediaAccessLevel.NONE
            if (uiState.hasSamplePhotos && showSamplePermissionHint) {
                Surface(
                    onClick = onRequestMediaPermission,
                    shape = RoundedCornerShape(3.dp),
                    color = gold.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, gold.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 4.dp, bottom = 2.dp)
                        .testTag("bookshelf_sample_only_permission_hint")
                ) {
                    val stackPermissionHint = LocalDensity.current.fontScale >= 1.25f
                    if (stackPermissionHint) {
                        Column(
                            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.bookshelf_sample_only_permission),
                                style = DecoType.Meta,
                                color = groundInk.copy(alpha = 0.88f),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.End
                            ) {
                                Text(
                                    text = stringResource(R.string.action_remove_sample),
                                    style = DecoType.Control,
                                    color = groundInk.copy(alpha = 0.62f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(3.dp))
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = ripple(color = verm)
                                        ) { onRemoveDemoArchive() }
                                        .testTag("bookshelf_remove_demo_button")
                                        .padding(horizontal = 8.dp, vertical = 10.dp)
                                )
                                Text(
                                    text = stringResource(R.string.action_grant_media),
                                    style = DecoType.Action,
                                    color = gold,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.bookshelf_sample_only_permission),
                                style = DecoType.Meta,
                                color = groundInk.copy(alpha = 0.88f),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = stringResource(R.string.action_remove_sample),
                                style = DecoType.Control,
                                color = groundInk.copy(alpha = 0.62f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(3.dp))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = ripple(color = verm)
                                    ) { onRemoveDemoArchive() }
                                    .testTag("bookshelf_remove_demo_button")
                                    .padding(horizontal = 8.dp, vertical = 10.dp)
                            )
                            Text(
                                text = stringResource(R.string.action_grant_media),
                                style = DecoType.Action,
                                color = gold,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                    }
                }
            } else if (uiState.hasSamplePhotos) {
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = mat.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, verm.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 4.dp, bottom = 2.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.bookshelf_sample_notice),
                            style = DecoType.Meta,
                            color = groundInk,
                            modifier = Modifier.weight(1f)
                        )
                        // 朱红实底方章：纸黄字压朱红底（可读性红线允许组合；此前漏画底色导致浅底隐形）
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(verm)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(color = DecoPaperCream)
                                ) { onRemoveDemoArchive() }
                                .testTag("bookshelf_remove_demo_button")
                                .padding(horizontal = 12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.action_remove_sample),
                                style = DecoType.Action,
                                color = DecoPaperCream
                            )
                        }
                    }
                }
            } else if (showSamplePermissionHint) {
                Surface(
                    onClick = onRequestMediaPermission,
                    shape = RoundedCornerShape(3.dp),
                    color = gold.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, gold.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 20.dp).padding(top = 4.dp)
                        .testTag("bookshelf_sample_only_permission_hint")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.bookshelf_sample_only_permission),
                            style = DecoType.Meta,
                            color = groundInk.copy(alpha = 0.88f),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.action_grant_media),
                            style = DecoType.Action,
                            color = gold
                        )
                    }
                }
            }

            // Partial access hint on Android 14+（入口基线不变，画报金线重绘）
            if (uiState.mediaAccessLevel == MediaAccessLevel.PARTIAL) {
                Surface(
                    onClick = onRequestMediaPermission,
                    shape = RoundedCornerShape(3.dp),
                    color = gold.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, gold.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (uiState.inaccessibleMediaCount > 0) {
                                stringResource(R.string.bookshelf_partial_access_hidden, uiState.inaccessibleMediaCount)
                            } else {
                                stringResource(R.string.bookshelf_partial_access)
                            },
                            fontSize = 12.sp,
                            letterSpacing = 0.2.sp,
                            color = groundInk.copy(alpha = 0.88f),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.action_grant_access_short),
                            fontSize = 12.sp,
                            fontFamily = DecoDisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.14.sp,
                            color = gold
                        )
                    }
                }
            }

            scanError?.let { scanError ->
                ScanRecoveryCard(
                    scanError = scanError,
                    onRetry = onRescanDeviceMedia,
                    onRequestPermission = onRequestMediaPermission,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 4.dp)
                )
            }

            val backgroundIssueLines = buildList {
                uiState.backgroundWorkFailures[BackgroundWorkKind.GPS]?.let {
                    add(stringResource(R.string.background_issue_gps, it.failedCount, it.lastError))
                }
                uiState.backgroundWorkFailures[BackgroundWorkKind.MEDIA_PROBE]?.let {
                    add(stringResource(R.string.background_issue_media_probe, it.failedCount, it.lastError))
                }
                uiState.backgroundWorkFailures[BackgroundWorkKind.OCR_TEXT]?.let {
                    add(stringResource(R.string.background_issue_ocr_text, it.failedCount, it.lastError))
                }
            }
            if (backgroundIssueLines.isNotEmpty()) {
                BackgroundWorkRecoveryCard(
                    lines = backgroundIssueLines,
                    onRetry = onRetryBackgroundWork,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 4.dp)
                )
            }

            if (totalMediaCount > 0) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().selectableGroup(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        MediaFilter.entries.forEach { filter ->
                            val count = when (filter) {
                                MediaFilter.ALL -> totalMediaCount
                                MediaFilter.PHOTOS -> uiState.totalImageCount
                                MediaFilter.VIDEOS -> uiState.totalVideoCount
                            }
                            DecoEditorialTab(
                                label = filter.label,
                                selected = uiState.mediaFilter == filter,
                                onClick = { onSelectFilter(filter) },
                                modifier = Modifier.weight(1f).testTag("filter_${filter.name.lowercase()}"),
                                count = count.toString()
                            )
                        }
                    }
                    DecoEditorialTabDivider()
                }
            }

            resumableCleanup?.let { session ->
                AnimatedVisibility(visible = expandContinueCleanup, exit = shrinkVertically() + fadeOut()) {
                    ContinueCleanupCard(
                        session = session,
                        onClick = onContinueCleanup,
                        modifier = Modifier.padding(horizontal = 20.dp).padding(top = 8.dp)
                    )
                }
            }

            if (books.isEmpty() && scanError == null) {
                EmptyLibraryPermissionCard(
                    accessLevel = uiState.mediaAccessLevel,
                    isScanning = uiState.isScanningDevice,
                    activeFilter = uiState.mediaFilter,
                    onRequestPermission = onRequestMediaPermission,
                    onRescan = onRescanDeviceMedia,
                    onResetFilter = { onSelectFilter(MediaFilter.ALL) },
                    onLoadDemo = onLoadDemoArchive,
                    onOpenSystemSettings = onOpenSystemAppSettings,
                    modifier = Modifier.weight(1f)
                )
            } else if (books.isNotEmpty()) {
                // Scope PagerState cleanly per MediaFilter and global TimelineSortOrder so switching
                // filters or reversing chronology cleanly anchors to index 0 without stale offsets.
                key(uiState.mediaFilter, uiState.timelineSortOrder) {
                    val pagerState = rememberPagerState(initialPage = 0, pageCount = { books.size })

                    LaunchedEffect(pagerState) {
                        snapshotFlow { pagerState.currentPage }
                            .drop(1)
                            .distinctUntilChanged()
                            .collect {
                                haptics.bookshelfDetent()
                            }
                    }

                    val safeSettledIndex = pagerState.settledPage.coerceIn(0, books.lastIndex)
                    val settledBook = books[safeSettledIndex]
                    val bookYears = remember(books) { books.map { it.year } }

                    Adaptive3DBookshelfCarousel(
                        items = books,
                        pagerState = pagerState,
                        settledCoverPhoto = settledBook.coverPhoto,
                        itemKey = { it.year },
                        pagerTestTag = "bookshelf_3d_pager",
                        modifier = Modifier.weight(1f)
                    ) { book, page, kinematics, cardModifier ->
                        val isBookSettledCenter = kinematics.isCentered && safeSettledIndex == page
                        ModernYearbook3DCard(
                            summary = book,
                            isFocused = isBookSettledCenter,
                            isCarouselPaused = pagerState.isScrollInProgress || customizingYear != null || reducedMotion,
                            onCustomizeCover = {
                                haptics.pageFlipLift()
                                customizingYear = book.year
                            },
                            onActiveSlideChanged = {},
                            onClick = {
                                if (pagerState.currentPage == page) {
                                    haptics.pageFlipLift()
                                    onOpenYearbook(book.year)
                                } else if (page in books.indices) {
                                    scope.launch { pagerState.animateScrollToPage(page) }
                                }
                            },
                            modifier = cardModifier.testTag("yearbook_card_${book.year}")
                        )
                    }

                    // 底部年历格年份选择 + 朱红通栏双动作条
                    val safeCurrentIndex = pagerState.currentPage.coerceIn(0, books.lastIndex)
                    val activeBook = books[safeCurrentIndex]
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(top = 2.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DecoYearGrid(
                            years = bookYears,
                            selectedIndex = safeCurrentIndex,
                            onSelectIndex = { idx ->
                                if (idx in books.indices) {
                                    scope.launch { pagerState.animateScrollToPage(idx) }
                                }
                            }
                        )

                        DecoVermilionActionStrip(
                            unreviewedCount = activeBook.unreviewedCount,
                            onBrowseMonths = {
                                haptics.pageFlipLift()
                                onOpenYearbook(activeBook.year)
                            },
                            onStartCleanup = {
                                haptics.pageFlipLift()
                                val review = onReviewYear
                                if (activeBook.unreviewedCount == 0 && review != null) review(activeBook.year)
                                else onStartYearCleanup(activeBook.year, activeBook.unreviewedCount == 0)
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    if (showStorageLedger) {
        BookshelfStorageLedgerSheet(
            purgedBytes = uiState.stats.totalPurgedBytes,
            purgedCount = uiState.stats.totalPurgedCount,
            compressedSavedBytes = uiState.stats.totalCompressedSavedBytes,
            compressedCount = uiState.stats.totalCompressedCount,
            pendingTrashBytes = uiState.pendingTrashBytes,
            pendingTrashCount = uiState.trashedPhotos.count { !it.isSample },
            systemPendingBytes = uiState.stats.pendingSystemTrashBytes,
            legacyUnverifiedBytes = uiState.stats.legacyUnverifiedBytes,
            hasSamples = uiState.hasSamplePhotos,
            cleanupStreakDays = uiState.stats.cleanedStreakDays,
            showCleanupStreak = userPreferences.showCleanupStreak,
            onOpenVault = onOpenVault,
            onDismiss = { showStorageLedger = false }
        )
    }

    val targetBook = customizingYear?.let { year -> books.find { it.year == year } }
    if (targetBook != null) {
        val yearPhotos = remember(uiState.allPhotos, targetBook.year) {
            uiState.allPhotos.filter { it.year == targetBook.year }
        }
        YearbookCoverStudioSheet(
            summary = targetBook,
            yearPhotos = yearPhotos,
            defaultCoverStyle = userPreferences.yearbookCoverStyle,
            onDismiss = { customizingYear = null },
            onSaveCover = { mode, ids, interval, templateId, spacingDp, backdrop, slotTransforms, onCompleted ->
                onSaveYearbookCover(
                    targetBook.year,
                    mode,
                    ids,
                    interval,
                    templateId,
                    spacingDp,
                    backdrop,
                    slotTransforms,
                    onCompleted
                )
            },
            onResetToSmart = {
                onResetYearbookCover(targetBook.year)
            },
            onExportCollage = { photos, template, spacingDp, backdrop, editionColorArgb, slotTransforms, includeWatermark ->
                onExportYearbookCollage(
                    targetBook.year,
                    photos,
                    template,
                    spacingDp,
                    backdrop,
                    editionColorArgb,
                    slotTransforms,
                    includeWatermark
                )
            }
        )
    }

    if (showThemeSheet) {
        ThemeAppearanceSheet(
            currentMode = themeMode,
            onSelectMode = onSelectThemeMode,
            onDismiss = { showThemeSheet = false }
        )
    }

    if (showSettingsSheet) {
        AppSettingsSheet(
            preferences = userPreferences,
            mediaAccessLevel = uiState.mediaAccessLevel,
            totalImageCount = uiState.totalImageCount,
            totalVideoCount = uiState.totalVideoCount,
            isScanningDevice = uiState.isScanningDevice,
            hasSamplePhotos = uiState.hasSamplePhotos,
            onSelectTimelineSortOrder = onSelectTimelineSortOrder,
            onToggleShowEmptyMonths = onToggleShowEmptyMonths,
            onToggleShakeUndo = onToggleShakeUndo,
            onToggleCleanupStreak = onToggleCleanupStreak,
            onToggleSmartTagIndexing = onToggleSmartTagIndexing,
            onToggleOcrTextIndexing = onToggleOcrTextIndexing,
            loadPrivacyIndexSnapshot = loadPrivacyIndexSnapshot,
            onClearSmartTagIndex = onClearSmartTagIndex,
            onClearOcrTextIndex = onClearOcrTextIndex,
            onOpenPrivateAlbum = onOpenPrivateAlbum,
            onSelectFlipbookDefaultView = onSelectFlipbookDefaultView,
            onSelectDefaultStartTab = onSelectDefaultStartTab,
            onSelectGalleryGridDensity = onSelectGalleryGridDensity,
            onSelectYearbookCoverStyle = onSelectYearbookCoverStyle,
            onSelectThemeMode = onSelectThemeMode,
            onRescanDeviceMedia = onRescanDeviceMedia,
            onRequestMediaPermission = onRequestMediaPermission,
            onRemoveDemoArchive = onRemoveDemoArchive,
            onOpenSystemAppSettings = onOpenSystemAppSettings,
            onOpenRecovery = onOpenRecovery,
            recoveryCount = recoveryCount,
            deviceImageCount = uiState.allAccessiblePhotos.count { !it.isSample && !it.isVideo },
            deviceVideoCount = uiState.allAccessiblePhotos.count { !it.isSample && it.isVideo },
            onDismiss = { showSettingsSheet = false }
        )
    }
}

@Composable
private fun ScanRecoveryCard(
    scanError: ScanErrorState,
    onRetry: () -> Unit,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalFlipYearPalette.current
    val ink = palette.decoInkOnGround
    val verm = palette.decoVerm
    val mat = palette.decoMat
    val title = when (scanError.kind) {
        ScanErrorKind.PERMISSION_NONE -> stringResource(R.string.scan_error_permission_none)
        ScanErrorKind.PERMISSION_PARTIAL -> stringResource(R.string.scan_error_permission_partial)
        ScanErrorKind.IMAGE_QUERY_FAILED -> stringResource(R.string.scan_error_images)
        ScanErrorKind.VIDEO_QUERY_FAILED -> stringResource(R.string.scan_error_videos)
        ScanErrorKind.QUERY_FAILED -> stringResource(R.string.scan_error_query_failed)
        ScanErrorKind.IO_FAILED -> stringResource(R.string.scan_error_io_failed)
        ScanErrorKind.COMPRESSION_RECOVERY_FAILED -> stringResource(R.string.scan_error_compression_recovery)
        ScanErrorKind.TRASH_RECONCILIATION_FAILED -> stringResource(R.string.scan_error_trash_reconciliation)
        ScanErrorKind.UNKNOWN -> stringResource(R.string.scan_error_unknown)
    }
    val detail = scanError.detail ?: when (scanError.kind) {
        ScanErrorKind.PERMISSION_PARTIAL, ScanErrorKind.PERMISSION_NONE ->
            stringResource(R.string.scan_recovery_detail_permission)
        else -> stringResource(R.string.scan_recovery_detail_generic)
    }
    val retryLabel = when (scanError.kind) {
        ScanErrorKind.COMPRESSION_RECOVERY_FAILED -> R.string.action_retry_compression_recovery
        ScanErrorKind.TRASH_RECONCILIATION_FAILED -> R.string.action_retry_trash_reconciliation
        else -> R.string.action_retry_scan
    }
    Surface(
        shape = RoundedCornerShape(3.dp),
        color = mat.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, verm.copy(alpha = 0.55f)),
        modifier = modifier.testTag("scan_recovery_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontFamily = DecoDisplayFontFamily,
                fontWeight = FontWeight.Bold,
                color = ink
            )
            Text(
                text = detail,
                fontSize = 12.sp,
                color = ink.copy(alpha = 0.72f)
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GalleryActionButton(
                    text = stringResource(retryLabel),
                    onClick = onRetry,
                    tone = GalleryButtonTone.IMMERSIVE,
                    height = 34.dp,
                    shape = RoundedCornerShape(3.dp),
                    modifier = Modifier.testTag("scan_retry_button")
                )
                if (scanError.kind == ScanErrorKind.PERMISSION_NONE || scanError.kind == ScanErrorKind.PERMISSION_PARTIAL) {
                    GalleryActionButton(
                        text = stringResource(R.string.action_reauthorize_media),
                        onClick = onRequestPermission,
                        tone = GalleryButtonTone.GLASS,
                        height = 34.dp,
                        shape = RoundedCornerShape(3.dp),
                        modifier = Modifier.testTag("scan_repermission_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun BackgroundWorkRecoveryCard(
    lines: List<String>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalFlipYearPalette.current
    val ink = palette.decoInkOnGround
    val mat = palette.decoMat
    Surface(
        shape = RoundedCornerShape(3.dp),
        color = mat.copy(alpha = 0.62f),
        border = BorderStroke(1.dp, palette.decoGold.copy(alpha = 0.48f)),
        modifier = modifier.testTag("background_work_recovery_card")
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(R.string.background_work_recovery_title),
                    fontSize = 13.sp,
                    fontFamily = DecoDisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = ink
                )
                lines.take(2).forEach { line ->
                    Text(
                        text = line,
                        fontSize = 11.5.sp,
                        color = ink.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            GalleryActionButton(
                text = stringResource(R.string.action_retry),
                onClick = onRetry,
                tone = GalleryButtonTone.IMMERSIVE,
                height = 34.dp,
                shape = RoundedCornerShape(3.dp),
                modifier = Modifier.testTag("background_work_retry_button")
            )
        }
    }
}

/**
 * 摩登画报年历格年份选择：5 格横排（年份 + 干支副标），选中格金框金晕 + 右上朱点。
 * 超过 5 年时自动转为可横滑格带并锚定选中项。testTag 沿用基线 year_wheel_$year。
 */
@Composable
private fun DecoYearGrid(
    years: List<Int>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit
) {
    val cellShape = RoundedCornerShape(3.dp)

    if (years.size <= 5) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            years.forEachIndexed { idx, year ->
                DecoYearCell(
                    year = year,
                    isSelected = idx == selectedIndex,
                    onSelect = { onSelectIndex(idx) },
                    shape = cellShape,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    } else {
        val listState = rememberLazyListState()
        LaunchedEffect(selectedIndex, years.size) {
            if (selectedIndex in years.indices) {
                listState.animateScrollToItem(index = (selectedIndex - 1).coerceAtLeast(0))
            }
        }
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(years) { idx, year ->
                DecoYearCell(
                    year = year,
                    isSelected = idx == selectedIndex,
                    onSelect = { onSelectIndex(idx) },
                    shape = cellShape,
                    modifier = Modifier.width(72.dp)
                )
            }
        }
    }
}

@Composable
private fun DecoYearCell(
    year: Int,
    isSelected: Boolean,
    onSelect: () -> Unit,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier
) {
    val gold = DecoGold
    val verm = DecoVerm
    val mat = DecoMat
    val groundInk = DecoInkOnGround

    Box(modifier = modifier) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .clip(shape)
                .background(if (isSelected) gold.copy(alpha = 0.16f) else mat.copy(alpha = 0.50f))
                .border(1.dp, if (isSelected) gold else gold.copy(alpha = 0.45f), shape)
                .clickable { onSelect() }
                .testTag("year_wheel_$year")
        ) {
            Text(
                text = year.toString(),
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                letterSpacing = 0.4.sp,
                color = if (isSelected) groundInk else groundInk.copy(alpha = 0.62f)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = decoGanzhiOfYear(year),
                fontSize = 12.sp,
                fontFamily = DecoDisplayFontFamily,
                letterSpacing = 0.2.sp,
                color = if (isSelected) groundInk.copy(alpha = 0.88f) else groundInk.copy(alpha = 0.55f)
            )
        }
        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(verm)
            )
        }
    }
}

/** 画报金线圆钮：38dp 正圆、地面透底、1.5dp 金描边 + 48dp 命中区（替换旧磨砂玻璃圆钮） */
@Composable
private fun DecoHeaderSquareSeal(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    targetSize: Dp = 44.dp,
    content: @Composable () -> Unit
) {
    val gold = DecoGold
    val mat = DecoMat
    val sealShape = RoundedCornerShape(3.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(targetSize)
            .clip(sealShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = gold),
                onClick = onClick
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(sealShape)
                .background(mat.copy(alpha = 0.72f))
                .border(1.dp, gold.copy(alpha = 0.75f), sealShape)
        ) {
            content()
        }
    }
}

/**
 * 摩登画报朱红通栏双动作条：主动作「翻阅月历」（20sp 纸黄，进 Flipbook）+
 * 中缝 1dp 金渐变 + 次动作（17sp，未清「进入整理」/已清「重温回忆」，启动年度清理）。
 * testTag open_yearbook_button 落在次动作上，与基线 CTA 的清理语义一致。
 */
@Composable
private fun DecoVermilionActionStrip(
    unreviewedCount: Int,
    onBrowseMonths: () -> Unit,
    onStartCleanup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isCleanupMode = unreviewedCount > 0
    // 统一走共享朱红通栏（顶缘纸黄受光边 + 朱红深影 + 金中缝），首页仅放大高度与主动作占比
    DecoVermStrip(
        leftLabel = stringResource(R.string.action_browse_calendar),
        rightLabel = stringResource(if (isCleanupMode) R.string.action_enter_cleanup else R.string.action_revisit_memories),
        onLeft = onBrowseMonths,
        onRight = onStartCleanup,
        modifier = modifier,
        height = 58.dp,
        leftFlex = 1.35f,
        rightTestTag = "open_yearbook_button"
    )
}
