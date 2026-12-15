package com.example.ui.screens

import com.example.ui.components.AtlasGold
import com.example.ui.components.AtlasGround
import com.example.ui.components.AtlasGroundDeep
import com.example.ui.screens.issue.ArtText
import com.example.ui.screens.issue.EditorialText
import com.example.ui.screens.issue.MonoLine
import com.example.ui.screens.issue.DoubleRule
import com.example.ui.theme.MotionTokens
import com.example.ui.components.DecoIconSize
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.MediaAccessLevel
import com.example.data.ResolvedGeoLocation
import com.example.ui.components.FootprintFitViewport
import com.example.data.SameDayLocationMatch
import com.example.data.inferSameDayLocations
import com.example.sensor.rememberHapticEngine
import com.example.ui.CleanerSessionSpec
import com.example.ui.domain.LibraryDerivationEngine
import com.example.ui.domain.footprintFrameInsets
import com.example.ui.domain.footprintCleanerSpec
import com.example.ui.FlipYearUiState
import com.example.ui.BackgroundWorkKind
import com.example.ui.LocalDockTopYPx
import com.example.ui.LocalFloatingDockInset
import com.example.ui.LocalMemoryContinuityController
import com.example.ui.MediaFilter
import com.example.ui.OnlineMapRecovery
import com.example.ui.onlineMapRecovery
import com.example.ui.UNLOCATED_LOCATION_KEY
import com.example.ui.components.BatchLocationEditorSheet
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoPosterPanel
import com.example.ui.components.DecoSunburst
import com.example.ui.components.FootprintLocationScrubRail
import com.example.ui.components.FootprintMapStyle
import com.example.ui.components.FootprintScrubStop
import com.example.ui.components.GalleryActionButton
import com.example.ui.components.GalleryButtonTone
import com.example.ui.components.InteractiveSlippyMap
import com.example.ui.components.MapTileStatus
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.photoTransitionSource
import com.example.ui.components.PhotoDetailLightbox
import com.example.ui.components.computeChinaFocusTarget
import com.example.ui.components.formatStorageSize
import com.example.ui.components.formatVideoDuration
import com.example.ui.components.isInsideChinaMainland
import com.example.ui.components.rememberSlippyMapCameraState
import com.example.ui.theme.TimelineSortOrder
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoDataFontFamily
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.example.ui.theme.LocalFlipYearPalette
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

/*
 * 山河图的零件：待整理角标、地点卡动作、缩略图条、幽灵按钮和网络状态。从 FootprintMapScreen.kt 拆出。
 */

@Composable
internal fun FootprintCompactPending(count: Int) {
    val palette = LocalFlipYearPalette.current
    Text(
        text = if (count > 0) stringResource(R.string.footprint_pending_count, count)
        else stringResource(R.string.footprint_cleaned_label),
        color = if (count > 0) palette.decoGold else palette.decoInkOnGround.copy(alpha = 0.62f),
        style = DecoType.Meta,
        maxLines = 1
    )
}

@Composable
internal fun FootprintExpandCue(expanded: Boolean, tint: Color) {
    DecoIcon(
        if (expanded) DecoIconKind.CHEVRON_DOWN else DecoIconKind.CHEVRON_UP,
        tint,
        iconSize = 16.dp,
        contentDescription = stringResource(if (expanded) R.string.footprint_collapse_card else R.string.footprint_expand_card)
    )
}

@Composable
internal fun FootprintCardActions(
    pending: Int,
    scopeLabel: String,
    onBrowse: () -> Unit,
    onOrganize: () -> Unit,
    cleanerTag: String = "clean_location_button",
    browseLabelRes: Int = R.string.action_view_all,
    organizeLabelRes: Int = R.string.footprint_organize_action
) {
    val palette = LocalFlipYearPalette.current
    val ink = palette.decoInkOnGround
    val gold = palette.decoGold
    val shape = RoundedCornerShape(3.dp)
    val density = LocalDensity.current
    val lineBudget = with(density) { DecoType.Action.lineHeight.toDp() + DecoType.Meta.lineHeight.toDp() }
    val rowHeight = (lineBudget + 24.dp).coerceAtLeast(52.dp)
    val contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
    @Composable fun browse(modifier: Modifier) {
        TextButton(onClick = onBrowse, shape = shape, contentPadding = contentPadding,
            modifier = modifier.heightIn(min = 48.dp).testTag("view_location_media_button")) {
            DecoIcon(DecoIconKind.PHOTO_LIBRARY, ink, iconSize = 16.dp)
            Text(stringResource(browseLabelRes), color = ink, style = DecoType.Action,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(start = 5.dp)
                    .testTag("footprint_browse_label"))
        }
    }
    @Composable fun organize(modifier: Modifier) {
        TextButton(onClick = onOrganize, shape = shape, contentPadding = contentPadding,
            modifier = modifier.heightIn(min = 48.dp).clip(shape)
                .background(AtlasVermilion)
                .border(1.5.dp, DecoPaperCream.copy(alpha = 0.5f), shape)
                .testTag(cleanerTag)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    DecoIcon(DecoIconKind.SWIPE_CLEANUP, DecoPaperCream, iconSize = 16.dp)
                    Text(stringResource(organizeLabelRes), style = DecoType.Action,
                        color = DecoPaperCream, textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).testTag("footprint_organize_label"))
                }
                val amount = NumberFormat.getIntegerInstance().format(pending.toLong())
                Text(stringResource(R.string.footprint_organize_quantity, amount, scopeLabel),
                    color = DecoPaperCream.copy(alpha = 0.86f), style = DecoType.Meta,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().testTag("footprint_organize_quantity"))
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val minPairWidth = if (density.fontScale >= 1.3f) 360.dp else 290.dp
        if (pending > 0 && (maxWidth < minPairWidth || density.fontScale >= 1.8f)) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                browse(Modifier.fillMaxWidth().height(rowHeight))
                organize(Modifier.fillMaxWidth().height(rowHeight))
            }
        } else {
            Row(Modifier.fillMaxWidth().height(rowHeight),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                browse(Modifier.weight(1f).fillMaxHeight())
                if (pending > 0) organize(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

// =====================================================================================
// 屏内画报一次性组件（色彩全部从主题 Deco 令牌派生，不引入硬编码色值）
// =====================================================================================

/** 待理/已整理 方章小签：待理朱红底纸黄字（纸黄压朱红底红线），已整理弱金底墨字 */
@Composable
internal fun DecoSealTag(
    pendingCount: Int,
    ink: Color,
    verm: Color,
    gold: Color
) {
    val hasPending = pendingCount > 0
    androidx.compose.material3.Surface(
        shape = RoundedCornerShape(3.dp),
        color = if (hasPending) verm else gold.copy(alpha = 0.16f),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (hasPending) DecoPaperCream.copy(alpha = 0.45f) else gold.copy(alpha = 0.55f)
        )
    ) {
        Text(
            text = if (hasPending) stringResource(R.string.footprint_pending_count, pendingCount) else stringResource(R.string.footprint_cleaned_label),
            style = DecoType.Stamp,
            color = if (hasPending) DecoPaperCream else ink,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

/** 24 张缩略画片横排 + 可选「查看全部」画片（金发丝框 · 2~4dp 小圆角） */
@Composable
internal fun DecoThumbRail(
    photos: List<PhotoItemEntity>,
    onPhotoClick: (PhotoItemEntity) -> Unit,
    showAllLabel: String?,
    onShowAllClick: () -> Unit,
    keyPrefix: String
) {
    val palette = LocalFlipYearPalette.current
    val gold = palette.decoGold
    val ink = palette.decoInkOnGround
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(photos.take(6), key = { it.id }) { photo ->
            Box(
                modifier = Modifier
                    .size(width = 64.dp, height = 66.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .border(1.dp, gold.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
                    .photoTransitionSource(photo.id)
                    .clickable { onPhotoClick(photo) }
            ) {
                PhotoArtwork(
                    photo = photo,
                    contentDescription = photo.caption,
                    downsampleTier = ImageDownsampleTier.MICRO_THUMB,
                    targetSizePx = 192,
                    showVideoBadge = false,
                    modifier = Modifier.fillMaxSize()
                )
                if (photo.isVideo) {
                    Text(
                        text = formatVideoDuration(photo.durationMs),
                        color = Color.White,
                        fontSize = 8.sp,
                        lineHeight = 10.sp,
                        fontFamily = DecoDataFontFamily,
                        maxLines = 1,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(3.dp)
                            .clip(RoundedCornerShape(2.dp)).background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 3.dp, vertical = 1.dp)
                    )
                }
            }
        }
        if (showAllLabel != null) {
            item(key = "${keyPrefix}_more") {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = 64.dp, height = 66.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(ink.copy(alpha = 0.06f))
                        .border(1.dp, gold.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
                        .clickable(onClick = onShowAllClick)
                ) {
                    Text(
                        text = showAllLabel,
                        style = DecoType.Action,
                        color = gold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/** 金描边幽灵按钮（画报透明纸面 + 1.5dp 金框 + 金字） */
@Composable
internal fun DecoGhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalFlipYearPalette.current
    val gold = palette.decoGold
    val ink = palette.decoInkOnGround
    val shape = RoundedCornerShape(3.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(ink.copy(alpha = 0.05f))
            .border(1.5.dp, gold, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            style = DecoType.Action,
            color = ink,
            textAlign = TextAlign.Center
        )
    }
}



@Composable
internal fun rememberMapNetworkAvailable(context: android.content.Context): Boolean {
    val connectivityManager = remember(context) {
        context.getSystemService(ConnectivityManager::class.java)
    }
    var available by remember(connectivityManager) {
        mutableStateOf(
            connectivityManager?.activeNetwork?.let { network ->
                connectivityManager.getNetworkCapabilities(network)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            } == true
        )
    }
    DisposableEffect(connectivityManager) {
        val manager = connectivityManager ?: return@DisposableEffect onDispose {}
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                available = true
            }

            override fun onLost(network: Network) {
                available = manager.activeNetwork?.let {
                    manager.getNetworkCapabilities(it)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
                } == true
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                available = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
        }
        manager.registerDefaultNetworkCallback(callback)
        onDispose { manager.unregisterNetworkCallback(callback) }
    }
    return available
}
