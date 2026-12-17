package com.example.ui.screens.gallery

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageFormat
import com.example.data.MediaSubtype
import com.example.data.PhotoItemEntity
import com.example.ui.GalleryEntry
import com.example.ui.components.DecoBottomDrawer
import com.example.ui.components.DecoEditorialTabDivider
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoSheetHeading
import com.example.ui.components.GallerySmartFilter
import com.example.ui.components.displayLabel
import com.example.ui.screens.isBlurryOrLowQuality
import com.example.ui.screens.issue.EditorialText
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.LocalIsDarkTheme

private val CoreTabShape = RoundedCornerShape(3.dp)

internal val CleanupSpecialFilters = listOf(
    GallerySmartFilter.SIMILAR_PHOTOS,
    GallerySmartFilter.BLURRY_LOW_QUALITY,
    GallerySmartFilter.LARGE_PHOTOS,
    GallerySmartFilter.LARGE_VIDEOS,
    GallerySmartFilter.SCREENSHOTS,
    GallerySmartFilter.CHAT_SAVES
)

internal val MediaTraitSpecialFilters = listOf(
    GallerySmartFilter.BURSTS,
    GallerySmartFilter.LIVE_PHOTOS,
    GallerySmartFilter.ANIMATED_IMAGES,
    GallerySmartFilter.MISSING_LOCATION,
    GallerySmartFilter.SPECIAL_FORMATS
)

private const val SPECIAL_LARGE_PHOTO_BYTES = 3_000_000L
private const val SPECIAL_LARGE_VIDEO_BYTES = 25L * 1024L * 1024L

/**
 * Single O(N) pass computing live item counts for all 11 special filters so the grouped drawer
 * stays instant even on 10,000+ photo libraries.
 */
internal fun computeGallerySpecialFilterCounts(
    allEntries: List<GalleryEntry>,
    similarityGroupCount: Int
): Map<GallerySmartFilter, Int> {
    var bursts = 0
    var blurry = 0
    var largePhotos = 0
    var largeVideos = 0
    var screenshots = 0
    var chatSaves = 0
    var livePhotos = 0
    var animated = 0
    var missingLocation = 0
    var specialFormats = 0

    fun scanPhoto(photo: PhotoItemEntity, flags: BooleanArray) {
        if (!flags[0] && photo.isBlurryOrLowQuality()) flags[0] = true
        if (!flags[1] && !photo.isVideo && photo.fileSizeBytes >= SPECIAL_LARGE_PHOTO_BYTES) flags[1] = true
        if (!flags[2] && photo.isVideo && photo.fileSizeBytes >= SPECIAL_LARGE_VIDEO_BYTES) flags[2] = true
        if (!flags[3] && photo.mediaSubtypeKind in setOf(
                MediaSubtype.SCREENSHOT, MediaSubtype.LONG_SCREENSHOT, MediaSubtype.SCREEN_RECORD
            )
        ) flags[3] = true
        if (!flags[4] && photo.mediaSubtypeKind in setOf(
                MediaSubtype.CHAT_SAVE, MediaSubtype.DOWNLOAD
            )
        ) flags[4] = true
        if (!flags[5] && photo.isLivePhoto) flags[5] = true
        if (!flags[6] && photo.isAnimated) flags[6] = true
        if (!flags[7] && (photo.locationName.isNullOrBlank() || photo.latitude == null || photo.longitude == null)) {
            flags[7] = true
        }
        if (!flags[8] && photo.imageFormatKind in setOf(
                ImageFormat.HEIC, ImageFormat.AVIF, ImageFormat.RAW
            )
        ) flags[8] = true
    }

    val flags = BooleanArray(9)
    for (entry in allEntries) {
        flags.fill(false)
        when (entry) {
            is GalleryEntry.Single -> scanPhoto(entry.photo, flags)
            is GalleryEntry.Burst -> {
                bursts++
                for (p in entry.photos) scanPhoto(p, flags)
            }
        }
        if (flags[0]) blurry++
        if (flags[1]) largePhotos++
        if (flags[2]) largeVideos++
        if (flags[3]) screenshots++
        if (flags[4]) chatSaves++
        if (flags[5]) livePhotos++
        if (flags[6]) animated++
        if (flags[7]) missingLocation++
        if (flags[8]) specialFormats++
    }

    return mapOf(
        GallerySmartFilter.SIMILAR_PHOTOS to similarityGroupCount,
        GallerySmartFilter.BLURRY_LOW_QUALITY to blurry,
        GallerySmartFilter.LARGE_PHOTOS to largePhotos,
        GallerySmartFilter.LARGE_VIDEOS to largeVideos,
        GallerySmartFilter.SCREENSHOTS to screenshots,
        GallerySmartFilter.CHAT_SAVES to chatSaves,
        GallerySmartFilter.BURSTS to bursts,
        GallerySmartFilter.LIVE_PHOTOS to livePhotos,
        GallerySmartFilter.ANIMATED_IMAGES to animated,
        GallerySmartFilter.MISSING_LOCATION to missingLocation,
        GallerySmartFilter.SPECIAL_FORMATS to specialFormats
    )
}

/**
 * 方案 A · 顶层 3 格核心分段条：
 * 1. 「全部印样」
 * 2. 「✦ 珍藏 N」（专属烫金 / 朱砂星印徽章，独立常驻核心位）
 * 3. 「专项筛查 ▾」（收拢 11 项清理/特征筛查；激活时显示当前筛查名与一键清除）
 */
@Composable
internal fun GalleryCoreFilterBar(
    selection: GallerySmartFilter,
    treasuredCount: Int,
    onSelectAll: () -> Unit,
    onSelectTreasured: () -> Unit,
    onOpenSpecialFilters: () -> Unit,
    onClearSpecialFilter: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val isAll = selection == GallerySmartFilter.ALL
    val isTreasured = selection == GallerySmartFilter.TREASURED
    val isSpecialActive = !isAll && !isTreasured
    val gold = DecoGold
    val verm = DecoVerm
    val ink = DecoInkOnGround

    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .selectableGroup()
                    .testTag("gallery_quick_smart_strip"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // 1. 全部印样
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .widthIn(min = 48.dp)
                        .clip(CoreTabShape)
                        .selectable(selected = isAll, role = Role.Tab, onClick = onSelectAll)
                        .padding(horizontal = 6.dp)
                        .testTag("gallery_quick_all")
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.gallery_tab_all_sheets),
                            fontFamily = DecoDisplayFontFamily,
                            fontWeight = if (isAll) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 15.sp,
                            letterSpacing = 0.3.sp,
                            color = if (isAll) ink else ink.copy(alpha = 0.62f),
                            maxLines = 1
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(24.dp)
                                .height(2.dp)
                                .clip(CircleShape)
                                .background(if (isAll) gold else Color.Transparent)
                        )
                    }
                }

                // 2. ✦ 珍藏 N（专属烫金 / 朱砂印记）
                val treasureBg = when {
                    isTreasured -> verm
                    isDark -> gold.copy(alpha = 0.12f)
                    else -> gold.copy(alpha = 0.10f)
                }
                val treasureBorder = if (isTreasured) verm else gold.copy(alpha = 0.62f)
                val treasureContentColor = if (isTreasured) DecoPaperCream else ink
                val treasureIconColor = if (isTreasured) DecoPaperCream else verm

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .selectable(selected = isTreasured, role = Role.Tab, onClick = onSelectTreasured)
                        .testTag("gallery_quick_treasured")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .clip(CoreTabShape)
                            .background(treasureBg)
                            .border(1.dp, treasureBorder, CoreTabShape)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.FAVORITE,
                            color = treasureIconColor,
                            iconSize = 13.dp
                        )
                        Text(
                            text = stringResource(R.string.gallery_tab_treasure_label),
                            fontFamily = DecoDisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            letterSpacing = 0.4.sp,
                            color = treasureContentColor,
                            maxLines = 1
                        )
                        if (treasuredCount > 0) {
                            Text(
                                text = treasuredCount.toString(),
                                style = EditorialText.mono(
                                    11.sp,
                                    if (isTreasured) DecoPaperCream.copy(alpha = 0.92f) else gold
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }

                // 3. 专项筛查 ▾（激活态显示当前专项名称 + 一键清除）
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button, onClick = onOpenSpecialFilters)
                        .testTag("gallery_special_filter_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .clip(CoreTabShape)
                            .background(if (isSpecialActive) gold.copy(alpha = 0.16f) else Color.Transparent)
                            .border(
                                width = 1.dp,
                                color = if (isSpecialActive) gold else gold.copy(alpha = 0.36f),
                                shape = CoreTabShape
                            )
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        if (isSpecialActive) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(verm)
                            )
                        }
                        Text(
                            text = if (isSpecialActive) selection.displayLabel()
                            else stringResource(R.string.gallery_tab_special_filters),
                            fontFamily = DecoDisplayFontFamily,
                            fontWeight = if (isSpecialActive) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.sp,
                            color = if (isSpecialActive) ink else ink.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        DecoIcon(
                            kind = DecoIconKind.CHEVRON_DOWN,
                            color = gold,
                            iconSize = 13.dp
                        )
                    }
                }

                if (isSpecialActive) {
                    val clearCd = stringResource(R.string.gallery_special_filter_clear_cd)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clickable(role = Role.Button, onClick = onClearSpecialFilter)
                            .semantics { contentDescription = clearCd }
                            .testTag("gallery_special_filter_clear")
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.CLOSE,
                            color = verm,
                            iconSize = 15.dp
                        )
                    }
                }
            }

            trailingAction?.invoke()
        }
        DecoEditorialTabDivider()
    }
}

/**
 * 分组「专项筛查」底部抽屉：
 * - 顶部暗房直达（相似照片 / 最近移出回收站，不再沉底万张照片之后）
 * - 空间清理组 + 媒体特征组（带实时计数，0 项弱化）
 */
@Composable
internal fun GallerySpecialFilterDrawer(
    currentSelection: GallerySmartFilter,
    filterCounts: Map<GallerySmartFilter, Int>,
    vaultPendingCount: Int,
    onSelectFilter: (GallerySmartFilter) -> Unit,
    onOpenVault: () -> Unit,
    onDismiss: () -> Unit
) {
    GalleryActionsDrawer(
        title = stringResource(R.string.gallery_special_filter_drawer_title),
        onDismiss = onDismiss,
        modifier = Modifier.testTag("gallery_special_filter_drawer")
    ) {
        if (currentSelection != GallerySmartFilter.ALL && currentSelection != GallerySmartFilter.TREASURED) {
            GalleryDrawerAction(
                text = {
                    Text(
                        text = stringResource(R.string.gallery_special_filter_reset_all),
                        style = DecoType.Action,
                        color = DecoVerm
                    )
                },
                leadingIcon = { DecoIcon(DecoIconKind.REFRESH, DecoVerm, iconSize = 18.dp) },
                modifier = Modifier.testTag("gallery_special_reset_all"),
                onClick = {
                    onSelectFilter(GallerySmartFilter.ALL)
                    onDismiss()
                }
            )
            Spacer(Modifier.height(4.dp))
        }

        // 暗房直达：最近移出（回收站）随时一触即达
        SpecialFilterGroupHeading(stringResource(R.string.gallery_special_group_darkroom))
        GalleryDrawerAction(
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.gallery_tools_vault),
                        style = DecoType.Action,
                        color = DecoInkOnGround
                    )
                    Text(
                        text = if (vaultPendingCount > 0) {
                            stringResource(R.string.gallery_tools_vault_pending, vaultPendingCount)
                        } else {
                            stringResource(R.string.gallery_tools_vault_empty)
                        },
                        style = DecoType.Meta,
                        color = DecoInkOnGround.copy(alpha = 0.72f)
                    )
                }
            },
            leadingIcon = { DecoIcon(DecoIconKind.RESTORE, DecoVerm, iconSize = 19.dp) },
            trailingIcon = {
                if (vaultPendingCount > 0) {
                    SpecialFilterCountPill(count = vaultPendingCount, highlight = true)
                } else {
                    DecoIcon(DecoIconKind.CHEVRON_RIGHT, DecoGold, iconSize = 16.dp)
                }
            },
            modifier = Modifier.testTag("gallery_special_vault_entry"),
            onClick = {
                onDismiss()
                onOpenVault()
            }
        )

        Spacer(Modifier.height(8.dp))
        SpecialFilterGroupHeading(stringResource(R.string.gallery_special_group_cleanup))
        CleanupSpecialFilters.forEach { filter ->
            SpecialFilterDrawerRow(
                filter = filter,
                count = filterCounts[filter] ?: 0,
                selected = currentSelection == filter,
                onClick = {
                    onSelectFilter(filter)
                    onDismiss()
                }
            )
        }

        Spacer(Modifier.height(8.dp))
        SpecialFilterGroupHeading(stringResource(R.string.gallery_special_group_traits))
        MediaTraitSpecialFilters.forEach { filter ->
            SpecialFilterDrawerRow(
                filter = filter,
                count = filterCounts[filter] ?: 0,
                selected = currentSelection == filter,
                onClick = {
                    onSelectFilter(filter)
                    onDismiss()
                }
            )
        }
    }
}

@Composable
private fun SpecialFilterGroupHeading(title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = EditorialText.mono(10.5.sp, DecoGold),
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(DecoGold.copy(alpha = 0.28f))
        )
    }
}

@Composable
private fun SpecialFilterDrawerRow(
    filter: GallerySmartFilter,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val mutedAlpha = if (count == 0 && !selected) 0.50f else 1f
    val iconKind = when (filter) {
        GallerySmartFilter.SIMILAR_PHOTOS -> DecoIconKind.LAYERS
        GallerySmartFilter.BLURRY_LOW_QUALITY -> DecoIconKind.CENTER_FOCUS
        GallerySmartFilter.LARGE_PHOTOS -> DecoIconKind.COMPRESS
        GallerySmartFilter.LARGE_VIDEOS -> DecoIconKind.VIDEOCAM
        GallerySmartFilter.SCREENSHOTS -> DecoIconKind.PHONE
        GallerySmartFilter.CHAT_SAVES -> DecoIconKind.SEND
        GallerySmartFilter.BURSTS -> DecoIconKind.BURST
        GallerySmartFilter.LIVE_PHOTOS -> DecoIconKind.LIVE
        GallerySmartFilter.ANIMATED_IMAGES -> DecoIconKind.BOLT
        GallerySmartFilter.MISSING_LOCATION -> DecoIconKind.LOCATION_OFF
        GallerySmartFilter.SPECIAL_FORMATS -> DecoIconKind.PHOTO
        else -> DecoIconKind.FILTER
    }

    Surface(
        onClick = onClick,
        shape = CoreTabShape,
        color = if (selected) DecoGold.copy(alpha = 0.14f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, DecoGold.copy(alpha = 0.65f)) else null,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .alpha(mutedAlpha)
            .selectable(selected = selected, onClick = onClick)
            .testTag("gallery_quick_${filter.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DecoIcon(
                kind = iconKind,
                color = if (selected) DecoGold else DecoInkOnGround.copy(alpha = 0.78f),
                iconSize = 18.dp
            )
            Text(
                text = filter.displayLabel(),
                style = DecoType.Action,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = DecoInkOnGround,
                modifier = Modifier.weight(1f)
            )
            SpecialFilterCountPill(count = count, highlight = selected)
            if (selected) {
                DecoIcon(DecoIconKind.CHECK, DecoGold, iconSize = 16.dp)
            }
        }
    }
}

@Composable
private fun SpecialFilterCountPill(count: Int, highlight: Boolean) {
    val label = count.toString()
    Text(
        text = label,
        style = EditorialText.mono(
            11.sp,
            if (highlight) DecoVerm else DecoInkOnGround.copy(alpha = if (count > 0) 0.74f else 0.45f)
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(
                if (highlight) DecoVerm.copy(alpha = 0.14f)
                else DecoGold.copy(alpha = if (count > 0) 0.12f else 0.05f)
            )
            .padding(horizontal = 7.dp, vertical = 2.dp)
    )
}

@Composable
internal fun GalleryActionsDrawer(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    DecoBottomDrawer(onDismiss = onDismiss, modifier = modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            DecoSheetHeading(title, DecoInkOnGround, onDismiss)
            content()
        }
    }
}

@Composable
internal fun GalleryDrawerAction(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(3.dp),
        color = Color.Transparent,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            leadingIcon?.invoke()
            Column(Modifier.weight(1f)) { text() }
            trailingIcon?.invoke()
        }
    }
}
