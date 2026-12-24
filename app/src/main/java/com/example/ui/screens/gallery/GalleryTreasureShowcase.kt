package com.example.ui.screens.gallery

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconControl
import com.example.ui.components.DecoIconKind
import com.example.ui.components.GalleryZoomTier
import com.example.ui.components.GalleryZoomTierIconButton
import com.example.ui.components.PhotoArtwork
import com.example.ui.screens.issue.EditorialText
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.LocalFlipYearPalette
import com.example.ui.theme.LocalIsDarkTheme

private val BannerShape = RoundedCornerShape(4.dp)
private val MiniPrintShape = RoundedCornerShape(2.dp)

/**
 * 方案 A · 「全部印样」顶部的可随滚动滑走的「珍藏特展横带」：
 * 左侧最多 3 张微倾叠影缩略图 + 中央烫金题签 + 右侧直达入口，不占固定屏幕高度。
 */
@Composable
internal fun GalleryTreasureTeaserBanner(
    previewPhotos: List<PhotoItemEntity>,
    treasuredCount: Int,
    onOpenTreasures: () -> Unit,
    horizontalInset: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    if (treasuredCount <= 0 || previewPhotos.isEmpty()) return
    val isDark = LocalIsDarkTheme.current
    val gold = DecoGold
    val verm = DecoVerm
    val ink = DecoInkOnGround
    val surfaceBg = if (isDark) DecoMat.copy(alpha = 0.88f) else DecoMat

    Surface(
        onClick = onOpenTreasures,
        shape = BannerShape,
        color = surfaceBg,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalInset)
            .padding(top = 6.dp, bottom = 4.dp)
            .heightIn(min = 66.dp)
            .drawBehind {
                val px = density
                drawRoundRect(
                    color = gold.copy(alpha = if (isDark) 0.56f else 0.72f),
                    size = size,
                    cornerRadius = CornerRadius(4 * px),
                    style = Stroke(1.2f * px)
                )
                val inset = 3.dp.toPx()
                drawRoundRect(
                    color = gold.copy(alpha = 0.28f),
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - inset * 2f, size.height - inset * 2f),
                    cornerRadius = CornerRadius(2.5f * px),
                    style = Stroke(0.8f * px)
                )
            }
            .testTag("gallery_treasure_teaser_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            gold.copy(alpha = if (isDark) 0.10f else 0.08f),
                            Color.Transparent,
                            verm.copy(alpha = if (isDark) 0.08f else 0.05f)
                        )
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TreasureThumbStack(photos = previewPhotos.take(3))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    DecoIcon(
                        kind = DecoIconKind.FAVORITE,
                        color = verm,
                        iconSize = 11.dp
                    )
                    Text(
                        text = stringResource(R.string.gallery_treasure_teaser_kicker),
                        style = EditorialText.mono(9.5.sp, gold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = stringResource(R.string.gallery_treasure_teaser_title, treasuredCount),
                    fontFamily = DecoDisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    letterSpacing = 0.4.sp,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(3.dp))
                    .background(gold.copy(alpha = if (isDark) 0.18f else 0.14f))
                    .border(0.9.dp, gold.copy(alpha = 0.52f), RoundedCornerShape(3.dp))
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text(
                    text = stringResource(R.string.gallery_treasure_teaser_action),
                    style = DecoType.ActionCompact,
                    color = gold,
                    maxLines = 1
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

@Composable
private fun TreasureThumbStack(photos: List<PhotoItemEntity>) {
    val frameBorder = if (LocalIsDarkTheme.current) DecoGold.copy(alpha = 0.65f) else DecoPaperCream
    val stackWidth = when (photos.size) {
        1 -> 40.dp
        2 -> 54.dp
        else -> 64.dp
    }
    Box(
        modifier = Modifier
            .width(stackWidth)
            .height(46.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        photos.forEachIndexed { idx, photo ->
            val xOffset = (idx * 12).dp
            val rot = when (photos.size) {
                1 -> 0f
                2 -> if (idx == 0) -6f else 5f
                else -> when (idx) {
                    0 -> -8f
                    1 -> 0f
                    else -> 7f
                }
            }
            Box(
                modifier = Modifier
                    .offset(x = xOffset)
                    .size(width = 36.dp, height = 42.dp)
                    .graphicsLayer { rotationZ = rot }
                    .clip(MiniPrintShape)
                    .background(DecoMat)
                    .border(1.2.dp, frameBorder, MiniPrintShape)
                    .padding(1.dp)
            ) {
                PhotoArtwork(
                    photo = photo,
                    contentDescription = null,
                    showVideoBadge = false,
                    downsampleTier = ImageDownsampleTier.GRID_THUMB,
                    targetSizePx = 128,
                    modifier = Modifier.fillMaxSize().clip(MiniPrintShape)
                )
            }
        }
    }
}

/**
 * 方案 A · 「珍藏」视图专属顶部策展题签（随画册一起滚动，附「重温珍藏」快捷入口）。
 */
@Composable
internal fun GalleryTreasureCuratedHeader(
    treasuredCount: Int,
    rollCount: Int,
    onReviewTreasures: () -> Unit,
    horizontalInset: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    if (treasuredCount <= 0) return
    val isDark = LocalIsDarkTheme.current
    val gold = DecoGold
    val verm = DecoVerm
    val ink = DecoInkOnGround

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalInset)
            .padding(top = 6.dp, bottom = 6.dp)
            .clip(BannerShape)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        DecoMat.copy(alpha = if (isDark) 0.85f else 0.96f),
                        gold.copy(alpha = if (isDark) 0.12f else 0.08f)
                    )
                )
            )
            .border(1.dp, gold.copy(alpha = 0.55f), BannerShape)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("gallery_treasure_curated_header")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(verm)
                    .border(1.dp, DecoPaperCream.copy(alpha = 0.36f), RoundedCornerShape(3.dp))
            ) {
                DecoIcon(
                    kind = DecoIconKind.FAVORITE,
                    color = DecoPaperCream,
                    iconSize = 18.dp
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.gallery_treasure_header_kicker),
                    style = EditorialText.mono(9.5.sp, gold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.gallery_treasure_header_title, treasuredCount, rollCount.coerceAtLeast(1)),
                    fontFamily = DecoDisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    letterSpacing = 0.4.sp,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                onClick = onReviewTreasures,
                shape = RoundedCornerShape(3.dp),
                color = gold,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("gallery_treasure_review_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DecoIcon(
                        kind = DecoIconKind.PLAY,
                        color = DecoMat,
                        iconSize = 14.dp
                    )
                    Text(
                        text = stringResource(R.string.gallery_treasure_review_cta),
                        style = DecoType.ActionCompact,
                        fontWeight = FontWeight.Bold,
                        color = DecoMat,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * 画廊上滑折叠后的超薄吸顶条（高度约 48dp）：
 * 左：当前滚动年月 / 珍藏模式签（点击展开完整顶栏）；
 * 右：按需搜索 + 专项筛查（激活带朱砂点）+ 布局切换。
 */
@Composable
internal fun GalleryCollapsedStickyBar(
    titleLabel: String,
    isTreasureMode: Boolean,
    hasActiveFilterBadge: Boolean,
    showLayoutToggle: Boolean,
    currentZoomTier: GalleryZoomTier,
    onExpandHeader: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSpecialFilters: () -> Unit,
    onToggleLayout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalFlipYearPalette.current
    val expandCd = stringResource(R.string.gallery_sticky_expand_cd)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.decoGround.copy(alpha = 0.96f))
            .testTag("gallery_collapsed_sticky_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(start = 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = onExpandHeader)
                    .semantics { contentDescription = "$titleLabel，$expandCd" }
                    .testTag("gallery_sticky_month_label")
            ) {
                if (isTreasureMode) {
                    DecoIcon(
                        kind = DecoIconKind.FAVORITE,
                        color = DecoVerm,
                        iconSize = 14.dp
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(DecoGold)
                    )
                }
                Text(
                    text = titleLabel,
                    fontFamily = DecoDisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    letterSpacing = 0.5.sp,
                    color = DecoInkOnGround,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                DecoIcon(
                    kind = DecoIconKind.CHEVRON_DOWN,
                    color = DecoGold.copy(alpha = 0.78f),
                    iconSize = 14.dp
                )
            }

            DecoIconControl(
                kind = DecoIconKind.SEARCH,
                contentDescription = stringResource(R.string.gallery_search_open_cd),
                tint = DecoGold,
                onClick = onOpenSearch,
                modifier = Modifier.testTag("gallery_sticky_search_button"),
                iconSize = 19.dp
            )

            Box(contentAlignment = Alignment.Center) {
                DecoIconControl(
                    kind = DecoIconKind.FILTER,
                    contentDescription = stringResource(R.string.gallery_tab_special_filters),
                    tint = if (hasActiveFilterBadge) DecoVerm else DecoGold,
                    onClick = onOpenSpecialFilters,
                    modifier = Modifier.testTag("gallery_sticky_filter_button"),
                    iconSize = 19.dp
                )
                if (hasActiveFilterBadge) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 11.dp, end = 11.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(DecoVerm)
                    )
                }
            }

            if (showLayoutToggle) {
                GalleryZoomTierIconButton(
                    currentTier = currentZoomTier,
                    onClick = onToggleLayout,
                    modifier = Modifier.testTag("gallery_sticky_layout_button"),
                    visualSize = 30.dp
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DecoGold.copy(alpha = 0.34f))
        )
    }
}

/**
 * 搜索栏收起但仍有生效条件（关键词 / 时间段 / 地点 / 相册）时的单行紧凑摘要条：
 * 点击展开编辑搜索，右侧一键清空，不影响滚动折叠与画廊视野。
 */
@Composable
internal fun GalleryActiveSearchSummaryStrip(
    summaryText: String,
    resultCount: Int,
    onExpandSearch: () -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Surface(
            onClick = onExpandSearch,
            shape = BannerShape,
            color = DecoGold.copy(alpha = 0.09f),
            border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.42f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 10.dp)
                .heightIn(min = 48.dp)
                .testTag("gallery_active_search_summary")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DecoIcon(
                    kind = DecoIconKind.SEARCH,
                    color = DecoGold,
                    iconSize = 15.dp
                )
                Text(
                    text = summaryText,
                    style = DecoType.Action,
                    color = DecoInkOnGround,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$resultCount 项",
                    style = EditorialText.mono(10.5.sp, DecoGold),
                    maxLines = 1
                )
                DecoIconControl(
                    kind = DecoIconKind.CLOSE,
                    contentDescription = stringResource(R.string.gallery_clear_conditions),
                    tint = DecoVerm,
                    onClick = onClearAll,
                    modifier = Modifier.testTag("gallery_active_search_clear"),
                    iconSize = 16.dp
                )
            }
        }
        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
            com.example.ui.components.DecoEditorialTabDivider()
        }
    }
}
