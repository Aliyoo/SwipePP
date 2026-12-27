package com.example.ui.components

import com.example.ui.theme.MotionTokens
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MediaAccessLevel
import com.example.data.PrivacyIndexSnapshot
import com.example.data.modeldist.ModelDistributionManager
import com.example.data.modeldist.ModelDownloadPhase
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.DarkGround
import com.example.ui.theme.darkPaletteFor
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.DecoVermInk
import com.example.ui.theme.DefaultStartTab
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoType
import com.example.ui.theme.GalleryGridDensity
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.LocalFlipYearPalette
import com.example.ui.theme.TimelineSortOrder
import com.example.ui.theme.UserPreferences
import com.example.ui.theme.WidgetCornerStyle
import com.example.ui.theme.YearbookCoverStyle
import com.example.ui.theme.resolveIsDarkTheme
import androidx.compose.foundation.isSystemInDarkTheme
import com.example.work.LibraryIndexingWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

private enum class PrivacyClearTarget { SMART_TAGS, OCR_TEXT }

/**
 * 摩登画报 editorial preferences drawer（deco-app.html 造型语法）：
 * 1. Global chronological sort order, empty-month visibility, default views, and gallery density
 * 2. Appearance theme switcher (shared preview artwork)
 * 3. Library maintenance (rescan, permissions, demo archive removal)
 *
 * 造型语法：纸地面（decoGround）+ 纸面分区卡（DecoMat + 1dp 金细线，3dp 小圆角）；
 * 分区标题 = 衬线小标 + 金发丝分隔线；分段控件 = 金描边跳签（选中金底）；
 * 开关 = 金底滑块；图标圆钮 = 金描边小方章。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsSheet(
    preferences: UserPreferences,
    mediaAccessLevel: MediaAccessLevel,
    totalImageCount: Int,
    totalVideoCount: Int,
    isScanningDevice: Boolean,
    hasSamplePhotos: Boolean,
    onSelectTimelineSortOrder: (TimelineSortOrder) -> Unit,
    onToggleShakeUndo: (Boolean) -> Unit = {},
    onToggleCleanupStreak: (Boolean) -> Unit = {},
    onToggleSmartTagIndexing: (Boolean) -> Unit = {},
    onToggleOcrTextIndexing: (Boolean) -> Unit = {},
    loadPrivacyIndexSnapshot: suspend () -> PrivacyIndexSnapshot = { PrivacyIndexSnapshot(0, 0, 0, 0, 0) },
    onClearSmartTagIndex: (onComplete: () -> Unit) -> Unit = { it() },
    onClearOcrTextIndex: (onComplete: () -> Unit) -> Unit = { it() },
    onOpenPrivateAlbum: () -> Unit = {},
    onSelectDefaultStartTab: (DefaultStartTab) -> Unit,
    onSelectGalleryGridDensity: (GalleryGridDensity) -> Unit,
    onSelectYearbookCoverStyle: (YearbookCoverStyle) -> Unit = {},
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectDarkGround: (DarkGround) -> Unit = {},
    onSelectWidgetCornerStyle: (WidgetCornerStyle) -> Unit = {},
    onRescanDeviceMedia: () -> Unit,
    onRequestMediaPermission: () -> Unit,
    onRemoveDemoArchive: () -> Unit,
    onDismiss: () -> Unit,
    onOpenSystemAppSettings: () -> Unit = {},
    onOpenRecovery: () -> Unit = {},
    onOpenVault: () -> Unit = {},
    recoveryCount: Int = 0,
    deviceImageCount: Int = totalImageCount,
    deviceVideoCount: Int = totalVideoCount
) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val modelStatuses by ModelDistributionManager.downloadStatuses.collectAsState()
    val workManager = remember(context) { WorkManager.getInstance(context) }
    val backstopWorkInfos by remember(workManager) {
        workManager.getWorkInfosForUniqueWorkFlow(LibraryIndexingWorker.BACKSTOP_WORK_NAME)
    }.collectAsState(initial = emptyList())
    val periodicWorkInfos by remember(workManager) {
        workManager.getWorkInfosForUniqueWorkFlow(LibraryIndexingWorker.PERIODIC_WORK_NAME)
    }.collectAsState(initial = emptyList())
    val settingsScope = rememberCoroutineScope()
    val modelManager = remember(context) { ModelDistributionManager(context) }
    var modelStateRefresh by remember { mutableStateOf(0) }
    val installedModels by produceState<Pair<Boolean, Boolean>?>(initialValue = null, modelStatuses, modelStateRefresh) {
        value = withContext(Dispatchers.IO) {
            (modelManager.installedFileOrNull(ModelDistributionManager.CN_CLIP_VISION) != null) to
                (modelManager.installedFileOrNull(ModelDistributionManager.CN_CLIP_TEXT) != null)
        }
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()
    var privacyRefreshKey by remember { mutableStateOf(0) }
    val privacySnapshot by produceState<PrivacyIndexSnapshot?>(initialValue = null, privacyRefreshKey) {
        value = loadPrivacyIndexSnapshot()
    }
    var pendingPrivacyClear by remember { mutableStateOf<PrivacyClearTarget?>(null) }
    var clearingPrivacyTarget by remember { mutableStateOf<PrivacyClearTarget?>(null) }
    var pendingDeleteModels by remember { mutableStateOf(false) }
    var deletingModels by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LocalFlipYearPalette.current.decoGround,
        shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
        dragHandle = { DecoSheetDragHandle() },
        modifier = Modifier.modalSheetTopClearance()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("app_settings_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DecoSheetHeading(stringResource(R.string.settings_sheet_title), InkPrimary, onDismiss)
                Text(
                    text = stringResource(R.string.settings_sheet_subtitle),
                    style = DecoType.Meta,
                    color = InkSecondary
                )
            }

            if (scrollState.canScrollBackward) {
                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = DecoGold.copy(alpha = 0.30f)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(scrollState)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(top = 10.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {

            // Section 1: Chronology & Default Views
            SettingsSectionGroup(title = stringResource(R.string.settings_section_browse_timeline)) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = stringResource(R.string.settings_timeline_order),
                            style = DecoType.Section,
                            color = InkPrimary
                        )
                        Text(
                            text = stringResource(R.string.settings_timeline_order_subtitle),
                            fontSize = 12.sp,
                            color = InkSecondary
                        )
                    }

                    val sortOptions = listOf(
                        SegmentedOption(
                            value = TimelineSortOrder.NEWEST_FIRST,
                            label = stringResource(R.string.settings_sort_latest_first_short),
                            iconKind = DecoIconKind.ARROW_DOWN,
                            testTag = "settings_sort_newest"
                        ),
                        SegmentedOption(
                            value = TimelineSortOrder.OLDEST_FIRST,
                            label = stringResource(R.string.settings_sort_earliest_first_short),
                            iconKind = DecoIconKind.ARROW_UP,
                            testTag = "settings_sort_oldest"
                        )
                    )
                    val selectOrder: (TimelineSortOrder) -> Unit = { order ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectTimelineSortOrder(order)
                    }
                    SettingsSegmentedCapsule(
                        items = sortOptions,
                        selectedValue = preferences.timelineSortOrder,
                        onSelect = selectOrder,
                        modifier = Modifier.testTag("settings_sort_order_toggle")
                    )

                    // Live directional preview slip（金染纸面小签）
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = DecoGold.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = preferences.timelineSortOrder.previewSummary,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = InkSecondary,
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                .testTag("settings_sort_preview")
                        )
                    }
                }

                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = DecoGold.copy(alpha = 0.30f),
                    modifier = Modifier.padding(horizontal = 14.dp)
                )

                // Global default yearbook cover style (Collage vs Carousel)
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (LocalDensity.current.fontScale >= 1.25f) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = stringResource(R.string.settings_cover_style_title),
                                style = DecoType.Section,
                                color = InkPrimary
                            )
                            Text(
                                text = stringResource(R.string.settings_cover_style_subtitle),
                                style = DecoType.Meta,
                                color = InkTertiary
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.settings_cover_style_title),
                                style = DecoType.Section,
                                color = InkPrimary
                            )
                            Text(
                                text = stringResource(R.string.settings_cover_style_subtitle),
                                style = DecoType.Meta,
                                color = InkTertiary
                            )
                        }
                    }

                    SettingsSegmentedCapsule(
                        items = listOf(
                            SegmentedOption(
                                value = YearbookCoverStyle.SINGLE,
                                label = stringResource(YearbookCoverStyle.SINGLE.labelRes),
                                testTag = "settings_cover_single"
                            ),
                            SegmentedOption(
                                value = YearbookCoverStyle.COLLAGE,
                                label = stringResource(YearbookCoverStyle.COLLAGE.labelRes),
                                iconKind = DecoIconKind.DASHBOARD,
                                testTag = "settings_cover_collage"
                            ),
                            SegmentedOption(
                                value = YearbookCoverStyle.CAROUSEL,
                                label = stringResource(YearbookCoverStyle.CAROUSEL.labelRes),
                                iconKind = DecoIconKind.PHOTO_LIBRARY,
                                testTag = "settings_cover_carousel"
                            )
                        ),
                        selectedValue = preferences.yearbookCoverStyle,
                        onSelect = { style ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectYearbookCoverStyle(style)
                        },
                        modifier = Modifier.testTag("settings_yearbook_cover_style")
                    )

                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = DecoMat,
                        border = BorderStroke(0.75.dp, DecoGold.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(preferences.yearbookCoverStyle.summaryRes),
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.sp,
                            color = InkSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }

                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = DecoGold.copy(alpha = 0.30f),
                    modifier = Modifier.padding(horizontal = 14.dp)
                )

                // Shake undo remains an optional shortcut; the visible undo chip is only shown briefly after each decision.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleShakeUndo(!preferences.shakeUndoEnabled)
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("settings_shake_undo_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_shake_undo_title),
                            style = DecoType.Section,
                            color = InkPrimary
                        )
                        Text(
                            text = stringResource(R.string.settings_shake_undo_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 12.sp,
                            letterSpacing = 1.sp,
                            color = InkSecondary
                        )
                    }
                    Switch(
                        checked = preferences.shakeUndoEnabled,
                        onCheckedChange = { enabled ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleShakeUndo(enabled)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = LocalFlipYearPalette.current.decoMat,
                            checkedTrackColor = DecoGold,
                            uncheckedThumbColor = DecoGold,
                            uncheckedTrackColor = InkPrimary.copy(alpha = 0.06f),
                            uncheckedBorderColor = DecoGold.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.testTag("settings_shake_undo_switch")
                    )
                }

                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = DecoGold.copy(alpha = 0.30f),
                    modifier = Modifier.padding(horizontal = 14.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleCleanupStreak(!preferences.showCleanupStreak)
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("settings_cleanup_streak_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_cleanup_streak_title),
                            style = DecoType.Section,
                            color = InkPrimary
                        )
                        Text(
                            text = stringResource(R.string.settings_cleanup_streak_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 12.sp,
                            letterSpacing = 1.sp,
                            color = InkSecondary
                        )
                    }
                    Switch(
                        checked = preferences.showCleanupStreak,
                        onCheckedChange = { enabled ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleCleanupStreak(enabled)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = LocalFlipYearPalette.current.decoMat,
                            checkedTrackColor = DecoGold,
                            uncheckedThumbColor = DecoGold,
                            uncheckedTrackColor = InkPrimary.copy(alpha = 0.06f),
                            uncheckedBorderColor = DecoGold.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.testTag("settings_cleanup_streak_switch")
                    )
                }


                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = DecoGold.copy(alpha = 0.30f),
                    modifier = Modifier.padding(horizontal = 14.dp)
                )

                // Default launch tab
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (LocalDensity.current.fontScale >= 1.25f) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = stringResource(R.string.settings_default_start_tab),
                                style = DecoType.Section,
                                color = InkPrimary
                            )
                            Text(
                                text = stringResource(R.string.settings_default_start_tab_subtitle),
                                style = DecoType.Meta,
                                color = InkTertiary
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.settings_default_start_tab),
                                style = DecoType.Section,
                                color = InkPrimary
                            )
                            Text(
                                text = stringResource(R.string.settings_default_start_tab_subtitle),
                                style = DecoType.Meta,
                                color = InkTertiary
                            )
                        }
                    }
                    SettingsSegmentedCapsule(
                        items = listOf(
                            SegmentedOption(
                                value = DefaultStartTab.TODAY,
                                label = stringResource(R.string.nav_today),
                                testTag = "settings_start_tab_today"
                            ),
                            SegmentedOption(
                                value = DefaultStartTab.BOOKSHELF,
                                label = stringResource(R.string.nav_bookshelf),
                                testTag = "settings_start_tab_bookshelf"
                            ),
                            SegmentedOption(
                                value = DefaultStartTab.GALLERY,
                                label = stringResource(R.string.nav_gallery),
                                testTag = "settings_start_tab_gallery"
                            ),
                            SegmentedOption(
                                value = DefaultStartTab.MAP,
                                label = stringResource(R.string.nav_map),
                                testTag = "settings_start_tab_map"
                            )
                        ),
                        selectedValue = preferences.defaultStartTab,
                        onSelect = { tab ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectDefaultStartTab(tab)
                        },
                        modifier = Modifier.testTag("settings_default_start_tab")
                    )
                }

                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = DecoGold.copy(alpha = 0.30f),
                    modifier = Modifier.padding(horizontal = 14.dp)
                )

                // Gallery grid density
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_gallery_density),
                        style = DecoType.Section,
                        color = InkPrimary
                    )
                    SettingsSegmentedCapsule(
                        items = listOf(
                            SegmentedOption(
                                value = GalleryGridDensity.STANDARD,
                                label = GalleryGridDensity.STANDARD.label,
                                testTag = "settings_density_standard"
                            ),
                            SegmentedOption(
                                value = GalleryGridDensity.COMPACT,
                                label = GalleryGridDensity.COMPACT.label,
                                testTag = "settings_density_compact"
                            )
                        ),
                        selectedValue = preferences.galleryGridDensity,
                        onSelect = { density ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectGalleryGridDensity(density)
                        },
                        modifier = Modifier.testTag("settings_gallery_density")
                    )
                }
            }

            // Section 2: Appearance Theme (shares preview artwork with standalone ThemeAppearanceSheet)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DecoSectionHeader(title = stringResource(R.string.settings_section_appearance))
                ThemePreviewCardsRow(
                    currentMode = preferences.themeMode,
                    onSelectMode = { mode ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectThemeMode(mode)
                    }
                )
                DarkGroundSettingsCard(
                    selected = preferences.darkGround,
                    isDarkActive = resolveIsDarkTheme(preferences.themeMode, isSystemInDarkTheme()),
                    onSelect = { ground ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectDarkGround(ground)
                    }
                )
                WidgetCornerSettingsCard(
                    themeMode = preferences.themeMode,
                    darkGround = preferences.darkGround,
                    selectedStyle = preferences.widgetCornerStyle,
                    onSelectStyle = { style ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectWidgetCornerStyle(style)
                    }
                )
            }

            // Section 3: Privacy Center
            SettingsSectionGroup(title = stringResource(R.string.privacy_center_title)) {
                PrivacyAssuranceCompactCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                )
                HorizontalDivider(thickness = 0.8.dp, color = DecoGold.copy(alpha = 0.30f), modifier = Modifier.padding(horizontal = 14.dp))
                SettingsActionRow(
                    iconKind = DecoIconKind.LOCK,
                    iconTint = DecoGold,
                    title = stringResource(R.string.private_album_entry_title),
                    subtitle = stringResource(R.string.private_album_entry_subtitle),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                        onOpenPrivateAlbum()
                    },
                    modifier = Modifier.testTag("privacy_open_private_album")
                )
                HorizontalDivider(thickness = 0.8.dp, color = DecoGold.copy(alpha = 0.30f), modifier = Modifier.padding(horizontal = 14.dp))
                Text(
                    text = privacySnapshot?.let {
                        stringResource(
                            R.string.privacy_index_inventory,
                            it.smartTaggedMediaCount,
                            it.embeddingCount,
                            it.subjectClusterCount,
                            it.ocrIndexedMediaCount,
                            it.locatedMediaCount
                        )
                    } ?: stringResource(R.string.privacy_index_loading),
                    fontFamily = DecoDataFontFamily,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                    color = InkSecondary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp).testTag("privacy_index_inventory")
                )
                HorizontalDivider(thickness = 0.8.dp, color = DecoGold.copy(alpha = 0.30f), modifier = Modifier.padding(horizontal = 14.dp))
                val allIndexingWork = backstopWorkInfos + periodicWorkInfos
                val indexingWork = allIndexingWork.firstOrNull { it.state == WorkInfo.State.RUNNING }
                    ?: allIndexingWork.firstOrNull { it.state == WorkInfo.State.FAILED }
                    ?: allIndexingWork.firstOrNull { it.state == WorkInfo.State.ENQUEUED }
                val indexingStatusText = when {
                    indexingWork == null -> stringResource(R.string.privacy_background_index_idle)
                    indexingWork.state == WorkInfo.State.FAILED -> stringResource(R.string.privacy_background_index_failed)
                    indexingWork.state != WorkInfo.State.RUNNING -> stringResource(R.string.privacy_background_index_waiting)
                    else -> {
                        val phaseLabel = when (indexingWork.progress.getString(LibraryIndexingWorker.KEY_PROGRESS_PHASE)) {
                            "MEDIA_SYNC" -> stringResource(R.string.index_phase_media_sync)
                            "MEDIA_PROBE" -> stringResource(R.string.index_phase_media_probe)
                            "GPS" -> stringResource(R.string.index_phase_gps)
                            "SMART_TAGS" -> stringResource(R.string.index_phase_smart_tags)
                            "SUBJECT_CLUSTERS" -> stringResource(R.string.index_phase_subject_clusters)
                            "OCR_TEXT" -> stringResource(R.string.index_phase_ocr_text)
                            else -> stringResource(R.string.index_phase_media_sync)
                        }
                        val processed = indexingWork.progress.getInt(LibraryIndexingWorker.KEY_PROGRESS_PROCESSED, 0)
                        val total = indexingWork.progress.getInt(LibraryIndexingWorker.KEY_PROGRESS_TOTAL, 0)
                        stringResource(R.string.privacy_background_index_running, phaseLabel, processed, total)
                    }
                }
                SettingsActionRow(
                    iconKind = DecoIconKind.REFRESH,
                    iconTint = DecoGold,
                    title = stringResource(R.string.privacy_background_index_retry),
                    subtitle = indexingStatusText,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        LibraryIndexingWorker.enqueueIndexingNow(context)
                    },
                    enabled = indexingWork?.state != WorkInfo.State.RUNNING,
                    modifier = Modifier.testTag("privacy_continue_background_index")
                )
                HorizontalDivider(thickness = 0.8.dp, color = DecoGold.copy(alpha = 0.30f), modifier = Modifier.padding(horizontal = 14.dp))
                SettingsSwitchRow(
                    title = stringResource(R.string.privacy_index_smart_title),
                    subtitle = stringResource(R.string.privacy_index_smart_subtitle),
                    checked = preferences.smartTagIndexingEnabled,
                    onCheckedChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleSmartTagIndexing(it)
                    },
                    modifier = Modifier.testTag("privacy_smart_index_switch")
                )
                HorizontalDivider(thickness = 0.8.dp, color = DecoGold.copy(alpha = 0.30f), modifier = Modifier.padding(horizontal = 14.dp))
                val visionStatus = modelStatuses[ModelDistributionManager.CN_CLIP_VISION.id]
                val textStatus = modelStatuses[ModelDistributionManager.CN_CLIP_TEXT.id]
                val activeStatuses = listOfNotNull(visionStatus, textStatus)
                val modelStatusText = when {
                    activeStatuses.any { it.phase == ModelDownloadPhase.DOWNLOADING } -> {
                        val downloading = activeStatuses.filter { it.phase == ModelDownloadPhase.DOWNLOADING }
                        val downloaded = downloading.sumOf { it.downloadedBytes }
                        val total = downloading.sumOf { it.totalBytes }.coerceAtLeast(1L)
                        stringResource(R.string.privacy_model_downloading, (downloaded * 100 / total).toInt())
                    }
                    activeStatuses.any { it.phase == ModelDownloadPhase.FAILED } ->
                        stringResource(R.string.privacy_model_download_failed)
                    (visionStatus?.phase == ModelDownloadPhase.READY || installedModels?.first == true) &&
                        (textStatus?.phase == ModelDownloadPhase.READY || installedModels?.second == true) ->
                        stringResource(R.string.privacy_model_download_ready)
                    else -> stringResource(R.string.privacy_model_download_on_demand)
                }
                Text(
                    text = modelStatusText,
                    style = DecoType.Meta,
                    color = InkSecondary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp).testTag("privacy_model_download_status")
                )
                SettingsActionRow(
                    iconKind = DecoIconKind.DELETE,
                    iconTint = DecoVermInk,
                    sealTint = DecoVerm,
                    titleColor = DecoVermInk,
                    title = stringResource(R.string.privacy_model_delete_title),
                    subtitle = if (deletingModels) {
                        stringResource(R.string.privacy_model_deleting)
                    } else {
                        stringResource(R.string.privacy_model_delete_subtitle)
                    },
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        pendingDeleteModels = true
                    },
                    enabled = !deletingModels,
                    modifier = Modifier.testTag("privacy_delete_semantic_models")
                )
                HorizontalDivider(thickness = 0.8.dp, color = DecoGold.copy(alpha = 0.30f), modifier = Modifier.padding(horizontal = 14.dp))

                SettingsActionRow(
                    iconKind = DecoIconKind.DELETE,
                    iconTint = DecoVermInk,
                    sealTint = DecoVerm,
                    titleColor = DecoVermInk,
                    title = stringResource(R.string.privacy_index_smart_clear),
                    subtitle = if (clearingPrivacyTarget == PrivacyClearTarget.SMART_TAGS) {
                        stringResource(R.string.privacy_index_clearing)
                    } else if (preferences.smartTagIndexingEnabled) {
                        stringResource(R.string.privacy_index_clear_rebuild_subtitle)
                    } else {
                        stringResource(R.string.privacy_index_clear_disabled_subtitle)
                    },
                    onClick = { pendingPrivacyClear = PrivacyClearTarget.SMART_TAGS },
                    enabled = clearingPrivacyTarget == null,
                    modifier = Modifier.testTag("privacy_clear_smart_index")
                )
                HorizontalDivider(thickness = 0.8.dp, color = DecoGold.copy(alpha = 0.30f), modifier = Modifier.padding(horizontal = 14.dp))
                SettingsSwitchRow(
                    title = stringResource(R.string.privacy_index_ocr_title),
                    subtitle = stringResource(R.string.privacy_index_ocr_subtitle),
                    checked = preferences.ocrTextIndexingEnabled,
                    onCheckedChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleOcrTextIndexing(it)
                    },
                    modifier = Modifier.testTag("privacy_ocr_index_switch")
                )
                HorizontalDivider(thickness = 0.8.dp, color = DecoGold.copy(alpha = 0.30f), modifier = Modifier.padding(horizontal = 14.dp))
                SettingsActionRow(
                    iconKind = DecoIconKind.DELETE,
                    iconTint = DecoVermInk,
                    sealTint = DecoVerm,
                    titleColor = DecoVermInk,
                    title = stringResource(R.string.privacy_index_ocr_clear),
                    subtitle = if (clearingPrivacyTarget == PrivacyClearTarget.OCR_TEXT) {
                        stringResource(R.string.privacy_index_clearing)
                    } else if (preferences.ocrTextIndexingEnabled) {
                        stringResource(R.string.privacy_index_clear_rebuild_subtitle)
                    } else {
                        stringResource(R.string.privacy_index_clear_disabled_subtitle)
                    },
                    onClick = { pendingPrivacyClear = PrivacyClearTarget.OCR_TEXT },
                    enabled = clearingPrivacyTarget == null,
                    modifier = Modifier.testTag("privacy_clear_ocr_index")
                )
            }

            // Section 4: Library & Maintenance
            SettingsSectionGroup(title = stringResource(R.string.settings_section_library)) {
                SettingsActionRow(
                    iconKind = DecoIconKind.VAULT,
                    iconTint = DecoGold,
                    title = stringResource(R.string.nav_vault),
                    subtitle = stringResource(R.string.settings_open_vault_subtitle),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                        onOpenVault()
                    },
                    modifier = Modifier.testTag("settings_open_vault")
                )

                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = DecoGold.copy(alpha = 0.30f),
                    modifier = Modifier.padding(horizontal = 14.dp)
                )

                val scanSubtitle = when {
                    isScanningDevice -> stringResource(R.string.settings_scanning_media)
                    deviceImageCount + deviceVideoCount > 0 ->
                        stringResource(R.string.settings_media_counts, deviceImageCount, deviceVideoCount)
                    else -> stringResource(R.string.settings_scan_empty_subtitle)
                }
                SettingsActionRow(
                    iconKind = DecoIconKind.REFRESH,
                    iconTint = DecoGold,
                    title = stringResource(R.string.action_scan_media),
                    subtitle = scanSubtitle,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                        if (mediaAccessLevel == MediaAccessLevel.NONE) {
                            onRequestMediaPermission()
                        } else {
                            onRescanDeviceMedia()
                        }
                    },
                    enabled = !isScanningDevice,
                    modifier = Modifier.testTag("scan_media_button")
                )

                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = DecoGold.copy(alpha = 0.30f),
                    modifier = Modifier.padding(horizontal = 14.dp)
                )

                val permissionStatus = when (mediaAccessLevel) {
                    MediaAccessLevel.FULL -> stringResource(R.string.settings_permission_full)
                    MediaAccessLevel.PARTIAL -> stringResource(R.string.settings_permission_partial)
                    MediaAccessLevel.NONE -> stringResource(R.string.settings_permission_none)
                }
                SettingsActionRow(
                    iconKind = DecoIconKind.FOLDER_OPEN,
                    iconTint = DecoGold,
                    title = stringResource(R.string.settings_manage_media_permission),
                    subtitle = permissionStatus,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                        if (mediaAccessLevel == MediaAccessLevel.FULL) onOpenSystemAppSettings()
                        else onRequestMediaPermission()
                    },
                    modifier = Modifier.testTag("settings_manage_permissions")
                )

                if (mediaAccessLevel != MediaAccessLevel.FULL) {
                    HorizontalDivider(thickness = 0.8.dp, color = DecoGold.copy(alpha = 0.30f),
                        modifier = Modifier.padding(horizontal = 14.dp))
                    SettingsActionRow(
                        iconKind = DecoIconKind.SETTINGS,
                        iconTint = DecoGold,
                        title = stringResource(R.string.settings_open_android),
                        subtitle = stringResource(R.string.settings_open_android_hint),
                        onClick = { onDismiss(); onOpenSystemAppSettings() },
                        modifier = Modifier.testTag("settings_android_app")
                    )
                }

                if (recoveryCount > 0) {
                    HorizontalDivider(thickness = 0.8.dp, color = DecoGold.copy(alpha = 0.30f),
                        modifier = Modifier.padding(horizontal = 14.dp))
                    SettingsActionRow(
                        iconKind = DecoIconKind.RESTORE,
                        iconTint = DecoGold,
                        title = stringResource(R.string.settings_recovery_title),
                        subtitle = stringResource(R.string.settings_recovery_pending, recoveryCount),
                        onClick = { onDismiss(); onOpenRecovery() },
                        modifier = Modifier.testTag("settings_recovery")
                    )
                }

                if (hasSamplePhotos) {
                    HorizontalDivider(
                        thickness = 0.8.dp,
                        color = DecoGold.copy(alpha = 0.30f),
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                    SettingsActionRow(
                        iconKind = DecoIconKind.RESTART,
                        iconTint = DecoVermInk,
                        sealTint = DecoVerm,
                        titleColor = DecoVermInk,
                        title = stringResource(R.string.settings_remove_demo_title),
                        subtitle = stringResource(R.string.settings_remove_demo_subtitle),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                            onRemoveDemoArchive()
                        },
                        modifier = Modifier.testTag("settings_remove_demo")
                    )
                }
            }
            }
        }

        pendingPrivacyClear?.let { target ->
            AlertDialog(
                onDismissRequest = { pendingPrivacyClear = null },
                containerColor = DecoMat,
                titleContentColor = InkPrimary,
                textContentColor = InkSecondary,
                shape = RoundedCornerShape(4.dp),
                title = {
                    Text(
                        text = stringResource(R.string.privacy_index_clear_confirm_title),
                        style = DecoType.Heading,
                        color = InkPrimary
                    )
                },
                text = {
                    Text(
                        text = stringResource(
                            if (target == PrivacyClearTarget.SMART_TAGS) {
                                R.string.privacy_index_clear_confirm_smart
                            } else {
                                R.string.privacy_index_clear_confirm_ocr
                            }
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSecondary
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pendingPrivacyClear = null
                            clearingPrivacyTarget = target
                            val complete = {
                                clearingPrivacyTarget = null
                                privacyRefreshKey = privacyRefreshKey + 1
                            }
                            if (target == PrivacyClearTarget.SMART_TAGS) onClearSmartTagIndex(complete) else onClearOcrTextIndex(complete)
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.privacy_index_clear_confirm_action),
                            style = DecoType.Action,
                            color = DecoVermInk
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingPrivacyClear = null }) {
                        Text(
                            text = stringResource(R.string.privacy_index_keep_action),
                            style = DecoType.Action,
                            color = InkSecondary
                        )
                    }
                }
            )
        }

        if (pendingDeleteModels) {
            AlertDialog(
                onDismissRequest = { pendingDeleteModels = false },
                containerColor = DecoMat,
                titleContentColor = InkPrimary,
                textContentColor = InkSecondary,
                shape = RoundedCornerShape(4.dp),
                title = {
                    Text(
                        text = stringResource(R.string.privacy_model_delete_confirm_title),
                        style = DecoType.Heading,
                        color = InkPrimary
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.privacy_model_delete_confirm_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSecondary
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pendingDeleteModels = false
                            deletingModels = true
                            onToggleSmartTagIndexing(false)
                            settingsScope.launch {
                                try {
                                    withContext(Dispatchers.IO) { modelManager.deleteCnClipModels() }
                                } finally {
                                    deletingModels = false
                                    modelStateRefresh++
                                }
                            }
                        },
                        modifier = Modifier.testTag("privacy_delete_semantic_models_confirm")
                    ) {
                        Text(
                            text = stringResource(R.string.privacy_model_delete_confirm_action),
                            style = DecoType.Action,
                            color = DecoVermInk
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDeleteModels = false }) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = DecoType.Action,
                            color = InkSecondary
                        )
                    }
                }
            )
        }
    }
}

/** 隐私承诺紧凑摘要卡：将 3 条静态声明合并为一张易扫读卡片，缩短滚动距离。 */
@Composable
private fun PrivacyAssuranceCompactCard(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(3.dp),
        color = DecoGold.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.34f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DecoIcon(kind = DecoIconKind.SHIELD, color = DecoGold, iconSize = 15.dp)
                Text(
                    text = stringResource(R.string.privacy_assurance_summary_title),
                    style = DecoType.Section,
                    color = InkPrimary
                )
            }
            PrivacyAssuranceBullet(
                iconKind = DecoIconKind.SHIELD,
                title = stringResource(R.string.privacy_local_processing_title),
                subtitle = stringResource(R.string.privacy_local_processing_subtitle)
            )
            PrivacyAssuranceBullet(
                iconKind = DecoIconKind.INFO,
                title = stringResource(R.string.privacy_network_exposure_title),
                subtitle = stringResource(R.string.privacy_network_exposure_subtitle)
            )
            PrivacyAssuranceBullet(
                iconKind = DecoIconKind.SHARE,
                title = stringResource(R.string.privacy_share_title),
                subtitle = stringResource(R.string.privacy_share_subtitle)
            )
        }
    }
}

@Composable
private fun PrivacyAssuranceBullet(
    iconKind: DecoIconKind,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.padding(top = 2.dp)) {
            DecoIcon(kind = iconKind, color = DecoGold.copy(alpha = 0.82f), iconSize = 13.dp)
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp), modifier = Modifier.weight(1f)) {
            Text(text = title, style = DecoType.Action, fontSize = 12.5.sp, color = InkPrimary)
            Text(text = subtitle, style = DecoType.Meta, color = InkSecondary)
        }
    }
}

/**
 * 摩登画报分区标题：衬线小标（金、加字距）+ 右侧金发丝分隔线（0.8dp gold 0.35）。
 */
@Composable
private fun DecoSectionHeader(title: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            fontFamily = DecoDisplayFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
            color = DecoGold
        )
        Spacer(
            modifier = Modifier
                .weight(1f)
                .height(0.8.dp)
                .background(DecoGold.copy(alpha = 0.35f))
        )
    }
}

@Composable
private fun SettingsSectionGroup(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DecoSectionHeader(title = title)
        // 纸面分区卡：DecoMat 内衬 + 1dp 金细线 + 3dp 小圆角
        Surface(
            shape = RoundedCornerShape(3.dp),
            color = DecoMat,
            border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.40f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun DarkGroundSettingsCard(
    selected: DarkGround,
    isDarkActive: Boolean,
    onSelect: (DarkGround) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(3.dp),
        color = DecoMat,
        border = BorderStroke(1.dp, DecoGold.copy(alpha = if (isDarkActive) 0.55f else 0.34f)),
        modifier = Modifier.fillMaxWidth().testTag("settings_dark_ground")
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.settings_dark_ground), style = DecoType.Section, color = InkPrimary)
                Text(
                    text = stringResource(
                        if (isDarkActive) R.string.settings_dark_ground_active_hint
                        else R.string.settings_dark_ground_light_hint
                    ),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = InkSecondary
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .alpha(if (isDarkActive) 1f else 0.72f)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DarkGround.entries.forEach { ground ->
                    val isSelected = ground == selected
                    val palette = darkPaletteFor(ground)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .selectable(
                                selected = isSelected,
                                role = Role.RadioButton,
                                onClick = { onSelect(ground) }
                            )
                            .testTag("settings_dark_ground_${ground.storageKey}")
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(palette.decoGround)
                                .border(
                                    if (isSelected) 2.dp else 1.dp,
                                    if (isSelected) DecoGold else InkTertiary.copy(alpha = 0.4f),
                                    RoundedCornerShape(3.dp)
                                )
                        )
                        Text(
                            stringResource(ground.labelRes),
                            style = DecoType.Control,
                            color = if (isSelected) InkPrimary else InkTertiary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetCornerSettingsCard(
    themeMode: AppThemeMode,
    darkGround: DarkGround,
    selectedStyle: WidgetCornerStyle,
    onSelectStyle: (WidgetCornerStyle) -> Unit
) {
    val isWidgetDark = resolveIsDarkTheme(themeMode, isSystemInDarkTheme())
    val previewOuterDp by animateDpAsState(
        targetValue = (selectedStyle.outerRadiusDp ?: 20).dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "widget_corner_preview_outer"
    )
    val previewInnerDp by animateDpAsState(
        targetValue = (selectedStyle.innerRadiusDp ?: 12).dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "widget_corner_preview_inner"
    )
    val badgeText = selectedStyle.outerRadiusDp?.let { dp ->
        stringResource(R.string.settings_widget_corner_badge_dp, dp)
    } ?: stringResource(R.string.settings_widget_corner_badge_system)

    val darkWidgetPalette = darkPaletteFor(darkGround)
    val widgetCardBg = if (isWidgetDark) darkWidgetPalette.decoGround else Color(0xFFF8F1E3)
    val widgetPrimaryInk = if (isWidgetDark) darkWidgetPalette.decoInkOnGround else Color(0xFF2A221A)
    val widgetSecondaryInk = if (isWidgetDark) darkWidgetPalette.inkSecondary else Color(0xFF6D6252)
    val widgetKicker = if (isWidgetDark) Color(0xFFE07A68) else Color(0xFFA33A2A)
    val widgetPhotoBg = if (isWidgetDark) darkWidgetPalette.decoMat else Color(0xFF2A4A3E)

    Surface(
        shape = RoundedCornerShape(3.dp),
        color = DecoMat,
        border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.40f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_widget_corner_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_widget_corner_title),
                        style = DecoType.Section,
                        color = InkPrimary
                    )
                    Text(
                        text = stringResource(R.string.settings_widget_corner_subtitle),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = InkSecondary
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(2.dp),
                    color = DecoGold.copy(alpha = 0.14f),
                    border = BorderStroke(0.8.dp, DecoGold.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = badgeText,
                        fontFamily = DecoDataFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = DecoGold,
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("settings_widget_corner_badge")
                    )
                }
            }

            // Live miniature widget preview showing concentric outer + inner corners
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(3.dp))
                    .background(InkPrimary.copy(alpha = 0.05f))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(78.dp)
                        .clip(RoundedCornerShape(previewOuterDp))
                        .background(widgetCardBg)
                        .border(0.8.dp, DecoGold.copy(alpha = 0.35f), RoundedCornerShape(previewOuterDp))
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(66.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(previewInnerDp))
                            .background(widgetPhotoBg)
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.Black.copy(alpha = 0.45f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "2024",
                                fontFamily = DecoDataFontFamily,
                                fontSize = 9.sp,
                                color = Color(0xFFF8F1E3)
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.widget_memory_title),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = widgetKicker,
                            maxLines = 1
                        )
                        Text(
                            text = stringResource(R.string.widget_fallback_line),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = widgetPrimaryInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.65f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(widgetSecondaryInk.copy(alpha = 0.30f))
                        )
                    }
                }
            }

            val cornerOptions = listOf(
                SegmentedOption(
                    value = WidgetCornerStyle.SYSTEM,
                    label = stringResource(R.string.settings_widget_corner_system),
                    testTag = "settings_widget_corner_system"
                ),
                SegmentedOption(
                    value = WidgetCornerStyle.SQUARE,
                    label = stringResource(R.string.settings_widget_corner_square),
                    testTag = "settings_widget_corner_square"
                ),
                SegmentedOption(
                    value = WidgetCornerStyle.SMALL,
                    label = stringResource(R.string.settings_widget_corner_small),
                    testTag = "settings_widget_corner_small"
                ),
                SegmentedOption(
                    value = WidgetCornerStyle.MEDIUM,
                    label = stringResource(R.string.settings_widget_corner_medium),
                    testTag = "settings_widget_corner_medium"
                ),
                SegmentedOption(
                    value = WidgetCornerStyle.LARGE,
                    label = stringResource(R.string.settings_widget_corner_large),
                    testTag = "settings_widget_corner_large"
                )
            )
            SettingsSegmentedCapsule(
                items = cornerOptions,
                selectedValue = selectedStyle,
                onSelect = onSelectStyle,
                modifier = Modifier.testTag("settings_widget_corner_selector")
            )

            Text(
                text = stringResource(R.string.settings_widget_corner_note),
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = InkTertiary
            )
        }
    }
}

private data class SegmentedOption<T>(
    val value: T,
    val label: String,
    val iconKind: DecoIconKind? = null,
    val testTag: String
)

@Composable
private fun <T> SettingsStackedChoices(
    options: List<SegmentedOption<T>>,
    current: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        options.forEach { option ->
            val active = option.value == current
            Surface(
                onClick = { onSelect(option.value) },
                color = if (active) DecoGold.copy(alpha = 0.16f) else Color.Transparent,
                shape = RoundedCornerShape(3.dp),
                border = BorderStroke(1.dp, DecoGold.copy(alpha = if (active) 0.82f else 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { role = Role.RadioButton; selected = active }
                    .testTag(option.testTag)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    option.iconKind?.let { DecoIcon(kind = it, color = DecoGold, iconSize = 16.dp) }
                    Text(
                        text = option.label,
                        fontSize = 14.sp,
                        color = InkPrimary,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

/**
 * 摩登画报跳签分段控件：大字号或窄屏下自动切换为纵向单选卡，其余形态保持 48dp 最小触控高度。
 */
@Composable
private fun <T> SettingsSegmentedCapsule(
    items: List<SegmentedOption<T>>,
    selectedValue: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val stackVertically = LocalDensity.current.fontScale >= 1.25f ||
        LocalConfiguration.current.screenWidthDp <= 360
    if (stackVertically) {
        SettingsStackedChoices(
            options = items,
            current = selectedValue,
            onSelect = onSelect,
            modifier = modifier
        )
        return
    }
    val selectedIndex = items.indexOfFirst { it.value == selectedValue }.coerceAtLeast(0)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(InkPrimary.copy(alpha = 0.05f))
            .border(1.dp, DecoGold.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
            .padding(3.dp)
    ) {
        val segmentWidth = maxWidth / items.size.coerceAtLeast(1)
        val thumbOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "settings_segmented_thumb"
        )

        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(DecoGold)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            items.forEach { option ->
                val isSelected = option.value == selectedValue
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) LocalFlipYearPalette.current.decoMat else InkSecondary,
                    animationSpec = tween(MotionTokens.FADE_IN_MS),
                    label = "seg_text_${option.testTag}"
                )
                val iconColor by animateColorAsState(
                    targetValue = if (isSelected) LocalFlipYearPalette.current.decoMat else DecoGold.copy(alpha = 0.72f),
                    animationSpec = tween(MotionTokens.FADE_IN_MS),
                    label = "seg_icon_${option.testTag}"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(2.dp))
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                        }
                        .clickable { onSelect(option.value) }
                        .testTag(option.testTag)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 6.dp)
                    ) {
                        if (option.iconKind != null) {
                            DecoIcon(
                                kind = option.iconKind,
                                color = iconColor,
                                iconSize = 14.dp
                            )
                        }
                        Text(
                            text = option.label,
                            style = DecoType.Control.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(text = title, style = DecoType.Section, color = InkPrimary)
            Text(text = subtitle, fontSize = 12.sp, lineHeight = 17.sp, color = InkSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LocalFlipYearPalette.current.decoMat,
                checkedTrackColor = DecoGold,
                uncheckedThumbColor = DecoGold,
                uncheckedTrackColor = InkPrimary.copy(alpha = 0.06f),
                uncheckedBorderColor = DecoGold.copy(alpha = 0.45f)
            )
        )
    }
}

/**
 * 维护动作行：图标圆钮方章化（金描边小方章 3dp；警示行朱红方章）。
 */
@Composable
private fun SettingsActionRow(
    iconKind: DecoIconKind,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)?,
    sealTint: Color = DecoGold,
    titleColor: Color = InkPrimary,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .alpha(if (enabled || onClick == null) 1f else 0.45f)
            .then(
                if (onClick == null) Modifier else Modifier.clickable(enabled = enabled, onClick = onClick)
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 金描边小方章（3dp 圆角，1dp 描边）
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(sealTint.copy(alpha = 0.10f))
                .border(1.dp, sealTint.copy(alpha = 0.55f), RoundedCornerShape(3.dp))
        ) {
            DecoIcon(
                kind = iconKind,
                color = iconTint,
                iconSize = 18.dp
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = DecoType.Action,
                color = titleColor
            )
            Text(
                text = subtitle,
                style = DecoType.Meta,
                color = InkSecondary
            )
        }
        if (onClick != null) {
            DecoIcon(
                kind = DecoIconKind.CHEVRON_RIGHT,
                color = InkTertiary,
                iconSize = 18.dp
            )
        }
    }
}
