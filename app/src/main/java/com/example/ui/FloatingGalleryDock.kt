package com.example.ui

import com.example.ui.screens.EditorialNavigation
import com.example.ui.domain.monthCleanupStartCard
import com.example.ui.domain.rotateMonthCleanupAt
import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.State
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.data.MediaAccessLevel
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.YearbookCoverMode
import com.example.ui.components.DecoPosterPanel
import com.example.ui.components.DecoBottomDrawer
import com.example.ui.components.DecoSheetHeading
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconSize
import com.example.ui.components.DecoIconKind
import com.example.ui.components.FullScreenOverlayHost
import com.example.ui.components.FullScreenOverlayLayer
import com.example.ui.components.LocalFullScreenOverlayHost
import com.example.ui.components.OnboardingGestureGuideOverlay
import com.example.ui.components.PhotoTransitionRegistry
import com.example.ui.components.LocalPhotoTransitionRegistry
import com.example.ui.components.monthChineseName
import com.example.ui.screens.ArcCleanerScreen
import com.example.ui.screens.BookshelfScreen
import com.example.ui.screens.EditorialPhotoReader
import com.example.ui.screens.issue.IssueContentsScreen
import com.example.ui.screens.issue.MonthFeatureScreen
import com.example.ui.screens.issue.buildIssueContents
import com.example.ui.screens.issue.EditorialRoute
import com.example.ui.screens.issue.LocalEditorialSharedScope
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.ExperimentalSharedTransitionApi
import com.example.ui.screens.issue.buildMonthFeature
import com.example.ui.screens.FootprintMapScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.MemoryReviewScreen
import com.example.ui.screens.PrivateAlbumScreen
import com.example.ui.screens.TrashVaultScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.DefaultStartTab
import com.example.ui.theme.GalleryGridDensity
import com.example.ui.theme.TimelineSortOrder
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.example.ui.theme.UserPreferences
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.DecoVermInk
import com.example.ui.theme.EditorialSerifFontFamily
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.LocalMotion
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import com.example.ui.theme.ThemePreferences
import kotlin.math.roundToInt
import com.example.ui.theme.YearbookCoverStyle

/*
 * 底部悬浮标签栏和带角标的图标。从 FlipYearApp.kt 拆出。
 */

/**
 * 摩登画报底部导航（deco-app.html:126 DecoNav）：纸地渐变底 + 1dp 金细线，无玻璃胶囊、无缎面药丸。
 * 原型同款纯文字：无图标、等宽槽位，站酷小薇 13sp 字距 1.7sp，选中金下划线 + DecoGold 字标，
 * 未选中 DecoInkOnGround(0.72)。回收站待清理数以朱红计费小签随行。
 * 交互基线不变：乐观路由 visualRoute、LocalMotion 档位、tab.testTag / Role.Tab / selected 语义 / onSelectTab。
 */
@Composable
internal fun FloatingGalleryDock(
    tabs: List<TopLevelTab>,
    currentRoute: String?,
    stackLabel: Boolean,
    slotHeight: Dp,
    onSelectTab: (String) -> Unit,
    onTopEdgeMeasured: (Float) -> Unit = {}
) {
    if (tabs.isEmpty()) return
    val gold = DecoGold
    val ink = DecoInkOnGround
    val density = LocalDensity.current

    // Optimistic route responds on frame 0 when tapped, staying synced with NavController backstack
    var visualRoute by remember { mutableStateOf(currentRoute) }
    LaunchedEffect(currentRoute) {
        visualRoute = currentRoute
    }

    val motion = LocalMotion.current
    val dockSpringSpec = motion.settleSpec<Float>()

    val selectedIndex = remember(tabs, visualRoute) {
        tabs.indexOfFirst { it.route == visualRoute }.coerceAtLeast(0)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(listOf(DecoGround, DecoGroundDeep)),
            )
            // 仅顶部细金线：去掉底边冗余双线，圆角屏上更轻盈通透
            .drawBehind {
                drawLine(
                    color = gold.copy(alpha = 0.34f),
                    start = Offset(0f, 0.5.dp.toPx()),
                    end = Offset(size.width, 0.5.dp.toPx()),
                    strokeWidth = 0.8.dp.toPx()
                )
            }
            // Anchor the footprint frame to the painted surface, not the tab content.
            .onGloballyPositioned { onTopEdgeMeasured(it.positionInRoot().y) }
            .testTag("floating_gallery_dock")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            val gapDp = 4.dp
            val gapPxFloat = with(density) { gapDp.toPx() }
            val gapPxInt = gapPxFloat.roundToInt()
            val heightPxInt = with(density) { slotHeight.roundToPx() }
            val containerWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            // 原型 DecoNav：纯文字等宽槽位，金下划线滑到选中槽
            val totalWeight = tabs.size.toFloat()
            val availableWidthPx = (containerWidthPx - gapPxFloat * (tabs.size - 1)).coerceAtLeast(1f)
            val unitWidthPx = availableWidthPx / totalWeight
            val targetPillOffsetX = selectedIndex * (unitWidthPx + gapPxFloat)
            val targetPillWidth = unitWidthPx

            val pillOffsetXState = animateFloatAsState(
                targetValue = targetPillOffsetX,
                animationSpec = dockSpringSpec,
                label = "dock_gliding_pill_x"
            )
            val pillWidthState = animateFloatAsState(
                targetValue = targetPillWidth,
                animationSpec = dockSpringSpec,
                label = "dock_gliding_pill_w"
            )

            Layout(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(slotHeight)
                    .drawBehind {
                        // 画报选中态：居中精致短金杠随选中槽位平滑滑行，替代撑满整格的厚重横线
                        val y = size.height - 2.dp.toPx()
                        val currentX = pillOffsetXState.value
                        val currentW = pillWidthState.value
                        val barW = (currentW * 0.40f).coerceIn(28.dp.toPx(), 48.dp.toPx())
                        val barStart = currentX + (currentW - barW) / 2f
                        drawLine(
                            color = gold,
                            start = Offset(barStart, y),
                            end = Offset(barStart + barW, y),
                            strokeWidth = 1.8.dp.toPx(),
                            cap = androidx.compose.ui.graphics.StrokeCap.Round
                        )
                    },
                content = {
                    tabs.forEachIndexed { index, tab ->
                        val isSelected = index == selectedIndex
                        val tabLabel = stringResource(tab.labelRes)
                        val tabAccessibilityDesc = tabLabel

                        val interactionSource = remember { MutableInteractionSource() }
                        val pressed by interactionSource.collectIsPressedAsState()
                        val pressScaleState = animateFloatAsState(
                            targetValue = if (pressed) 0.92f else 1f,
                            animationSpec = motion.tapSpec(),
                            label = "dock_press_scale_${tab.route}"
                        )
                        val tabTint by animateColorAsState(
                            targetValue = if (isSelected) gold else ink.copy(alpha = 0.72f),
                            animationSpec = motion.tapSpec(),
                            label = "dock_tab_tint_${tab.route}"
                        )

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(3.dp))
                                .graphicsLayer {
                                    val s = pressScaleState.value
                                    scaleX = s
                                    scaleY = s
                                }
                                .semantics(mergeDescendants = true) {
                                    contentDescription = tabAccessibilityDesc
                                    role = Role.Tab
                                    this.selected = isSelected
                                }
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.Tab
                                ) {
                                    if (visualRoute != tab.route) {
                                        visualRoute = tab.route
                                    }
                                    onSelectTab(tab.route)
                                }
                                .padding(horizontal = if (stackLabel) 2.dp else 6.dp)
                                .testTag(tab.testTag)
                        ) {
                            @Composable fun tabIcon() {
                                Box(contentAlignment = Alignment.Center) {
                                    DecoIcon(
                                        kind = tab.iconKind,
                                        color = tabTint,
                                        selected = isSelected,
                                        iconSize = DecoIconSize.Navigation
                                    )
                                }
                            }
                            @Composable fun tabTitle() {
                                Text(
                                    text = tabLabel,
                                    style = DecoType.Navigation,
                                    color = tabTint,
                                    maxLines = if (stackLabel) 2 else 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                            if (stackLabel) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    tabIcon()
                                    tabTitle()
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    tabIcon()
                                    tabTitle()
                                }
                            }
                        }
                    }
                }
            ) { measurables, constraints ->
                val count = measurables.size
                if (count == 0) {
                    return@Layout layout(constraints.minWidth, heightPxInt) {}
                }
                val totalWidth = constraints.maxWidth
                val totalGaps = gapPxInt * (count - 1)
                val availWidth = (totalWidth - totalGaps).coerceAtLeast(count)

                // 原型等宽槽位：文字导航不再做选中槽扩张
                val slotWidth = (availWidth / count).coerceAtLeast(1)

                var usedWidth = 0
                val placeables = Array(count) { i ->
                    val slotW = if (i == count - 1) {
                        (availWidth - usedWidth).coerceAtLeast(1)
                    } else {
                        slotWidth
                    }
                    usedWidth += slotW
                    measurables[i].measure(Constraints.fixed(slotW, heightPxInt))
                }

                layout(totalWidth, heightPxInt) {
                    var x = 0
                    for (i in 0 until count) {
                        placeables[i].placeRelative(x, 0)
                        x += placeables[i].width + gapPxInt
                    }
                }
            }
        }
    }
}

/**
 * 宽屏 NavigationRail 图标（不属原型手机版范围，统一画报手绘细线图标）。
 * 回收站待清理数以朱红计数徽随行。
 */
@Composable
internal fun TabIconWithBadge(
    tab: TopLevelTab,
    selected: Boolean,
    tint: Color,
    decorative: Boolean = false
) {
    val iconDesc = if (decorative) null else stringResource(tab.labelRes)
    val iconModifier = if (iconDesc != null) {
        Modifier.semantics { contentDescription = iconDesc }
    } else {
        Modifier
    }
    DecoIcon(
        kind = tab.iconKind,
        color = tint,
        selected = selected,
        iconSize = DecoIconSize.Navigation,
        modifier = iconModifier
    )
}
