package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.example.R
import com.example.sensor.rememberHapticEngine
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoThemeScrim
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.LocalMotion
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

private val MorphCollapseEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
private val MorphExpandEasing = CubicBezierEasing(0.16f, 1.0f, 0.30f, 1.0f)

/**
 * Shared anchor coordinates and landing-pulse signal linking the full-screen Today editorial
 * issue to its miniature daily-issue square seal next to Settings in the Yearbook header.
 */
@Stable
class TodayAnchorState {
    /** Exact 36dp visual seal bounds in root window coordinates. */
    var anchorVisualRectInRoot by mutableStateOf<Rect?>(null)

    /** Incremented when Today finishes folding into the seal, triggering bounce + gold halo. */
    var landPulseTrigger by mutableIntStateOf(0)
        private set

    /** True while the morphing card overlaps the seal so there is never a double-button ghost. */
    var hideAnchorSeal by mutableStateOf(false)

    fun notifyLanded() {
        landPulseTrigger += 1
    }
}

/**
 * Deterministic frame geometry for the Today-to-Yearbook seal morph.
 *
 * `progress = 1f` represents the full-screen Today issue;
 * `progress = 0f` represents Today folded tightly inside the 36dp Art Deco seal.
 */
data class TodayMorphGeometry(
    val cardLeftPx: Float,
    val cardTopPx: Float,
    val cardWidthPx: Float,
    val cardHeightPx: Float,
    val contentScale: Float,
    val contentAlpha: Float,
    val sealFaceAlpha: Float,
    val goldBorderAlpha: Float,
    val cornerRadiusPx: Float,
    val backdropScrimAlpha: Float
)

internal fun computeTodayMorphGeometry(
    progress: Float,
    containerSize: Size,
    anchorRectInContainer: Rect?,
    arcLiftPx: Float,
    sealCornerRadiusPx: Float,
    fallbackSealSizePx: Float = 108f,
    fallbackRightInsetPx: Float = 180f,
    fallbackTopInsetPx: Float = 120f
): TodayMorphGeometry {
    val p = progress.coerceIn(0f, 1f)
    val safeW = containerSize.width.coerceAtLeast(1f)
    val safeH = containerSize.height.coerceAtLeast(1f)
    val targetRect = anchorRectInContainer?.takeIf { it.width > 1f && it.height > 1f }
        ?: Rect(
            left = (safeW - fallbackRightInsetPx - fallbackSealSizePx).coerceAtLeast(0f),
            top = fallbackTopInsetPx.coerceIn(0f, (safeH - fallbackSealSizePx).coerceAtLeast(0f)),
            right = (safeW - fallbackRightInsetPx).coerceAtLeast(fallbackSealSizePx),
            bottom = (fallbackTopInsetPx + fallbackSealSizePx).coerceAtMost(safeH)
        )

    val cardW = lerp(targetRect.width, safeW, p).coerceAtLeast(1f)
    val cardH = lerp(targetRect.height, safeH, p).coerceAtLeast(1f)
    val startCenterX = safeW / 2f
    val startCenterY = safeH / 2f
    val arcOffset = sin(p * PI).toFloat() * arcLiftPx
    val curCenterX = lerp(targetRect.center.x, startCenterX, p)
    val curCenterY = lerp(targetRect.center.y, startCenterY, p) - arcOffset
    val cardLeft = curCenterX - cardW / 2f
    val cardTop = curCenterY - cardH / 2f

    // Uniform scale keeps Today's aspect ratio intact inside the shrinking clipped viewport.
    val contentScale = max(cardW / safeW, cardH / safeH).coerceIn(0.01f, 1f)
    val contentAlpha = ((p - 0.14f) / 0.44f).coerceIn(0f, 1f)
    val sealFaceAlpha = (1f - p / 0.36f).coerceIn(0f, 1f)
    val borderFadeIn = (1f - ((p - 0.88f) / 0.12f).coerceIn(0f, 1f))
    val goldBorderAlpha = (borderFadeIn * 0.88f).coerceIn(0f, 0.88f)
    val cornerRadiusPx = lerp(
        sealCornerRadiusPx,
        0f,
        ((p - 0.78f) / 0.22f).coerceIn(0f, 1f)
    )
    val backdropScrimAlpha = (p * 0.40f).coerceIn(0f, 0.40f)

    return TodayMorphGeometry(
        cardLeftPx = cardLeft,
        cardTopPx = cardTop,
        cardWidthPx = cardW,
        cardHeightPx = cardH,
        contentScale = contentScale,
        contentAlpha = contentAlpha,
        sealFaceAlpha = sealFaceAlpha,
        goldBorderAlpha = goldBorderAlpha,
        cornerRadiusPx = cornerRadiusPx,
        backdropScrimAlpha = backdropScrimAlpha
    )
}

/**
 * Miniature 36dp Art Deco daily-issue calendar seal placed directly beside Settings in
 * the Yearbook header. Doubles as the tactile morph anchor where Today collapses and blooms.
 */
@Composable
fun TodayHeaderSquareSeal(
    dayOfMonth: Int,
    showUnreadDot: Boolean,
    anchorState: TodayAnchorState?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gold = DecoGold
    val motion = LocalMotion.current
    val sealShape = RoundedCornerShape(3.dp)
    val openTodayCd = stringResource(R.string.cd_open_today_issue)

    val bounceScale = remember { Animatable(1f) }
    val haloProgress = remember { Animatable(1f) }
    val landTrigger = anchorState?.landPulseTrigger ?: 0

    LaunchedEffect(landTrigger) {
        if (landTrigger > 0 && !motion.reduced) {
            launch {
                bounceScale.snapTo(1.18f)
                bounceScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
            launch {
                haloProgress.snapTo(0f)
                haloProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 380, easing = MorphCollapseEasing)
                )
            }
        }
    }

    val hideSeal = anchorState?.hideAnchorSeal == true

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .clip(sealShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = gold),
                role = Role.Button,
                onClickLabel = openTodayCd,
                onClick = onClick
            )
            .semantics { contentDescription = openTodayCd }
            .testTag("bookshelf_today_button")
    ) {
        val halo = haloProgress.value
        if (halo in 0.001f..0.999f) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .graphicsLayer {
                        val s = lerp(1f, 1.56f, halo)
                        scaleX = s
                        scaleY = s
                        alpha = (1f - halo) * 0.78f
                    }
                    .border(1.2.dp, gold, sealShape)
            )
        }

        TodayIssueSealFace(
            dayOfMonth = dayOfMonth,
            showUnreadDot = showUnreadDot,
            modifier = Modifier
                .size(36.dp)
                .onGloballyPositioned { coords ->
                    anchorState?.anchorVisualRectInRoot = coords.boundsInRoot()
                }
                .graphicsLayer {
                    val s = bounceScale.value
                    scaleX = s
                    scaleY = s
                    alpha = if (hideSeal) 0f else 1f
                }
        )
    }
}

/**
 * Printed daily-issue tear-sheet face rendered identically inside both the Yearbook header
 * button and the morphing overlay's final docked frame.
 */
@Composable
internal fun TodayIssueSealFace(
    dayOfMonth: Int,
    showUnreadDot: Boolean,
    modifier: Modifier = Modifier
) {
    val gold = DecoGold
    val mat = DecoMat
    val ink = DecoInkOnGround
    val verm = DecoVerm
    val sealShape = RoundedCornerShape(3.dp)

    Box(
        modifier = modifier
            .clip(sealShape)
            .background(mat.copy(alpha = 0.76f))
            .border(1.dp, gold.copy(alpha = 0.80f), sealShape)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top editorial header bar with twin binding notches
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .background(gold.copy(alpha = 0.22f))
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 2.dp, height = 4.dp)
                            .background(gold.copy(alpha = 0.85f))
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 2.dp, height = 4.dp)
                            .background(gold.copy(alpha = 0.85f))
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(0.75.dp)
                        .background(gold.copy(alpha = 0.65f))
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                Text(
                    text = dayOfMonth.coerceIn(1, 31).toString(),
                    fontFamily = DecoDataFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    lineHeight = 14.sp,
                    letterSpacing = 0.4.sp,
                    color = ink,
                    maxLines = 1
                )
            }
        }
        if (showUnreadDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(verm)
            )
        }
    }
}

/**
 * Full-screen host for Today layered over Yearbook (`BOOKSHELF`).
 *
 * - On cold start with `DefaultStartTab.TODAY`, starts immediately at `progress = 1f` (zero flash).
 * - Returning to Yearbook folds Today along a soft upward arc directly into [TodayHeaderSquareSeal]
 *   beside Settings, crossfading into the daily-issue monogram and pulsing the button on arrival.
 * - Tapping the seal blooms Today smoothly back to full screen.
 * - Navigating away to child routes (`MEMORY_REVIEW`, `FLIPBOOK`, `VAULT`) or sibling tabs
 *   (`GALLERY`, `MAP`) hides/restores Today cleanly without spurious fold animations.
 */
@Composable
fun TodayYearbookMorphOverlay(
    isOpen: Boolean,
    isHostRouteActive: Boolean,
    suppressNextTransition: Boolean,
    onTransitionSuppressedConsumed: () -> Unit,
    dayOfMonth: Int,
    showUnreadDot: Boolean,
    anchorState: TodayAnchorState,
    onMorphVisibilityChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val motion = LocalMotion.current
    val haptic = rememberHapticEngine()
    val density = LocalDensity.current

    val shouldShow = isOpen && isHostRouteActive
    val progress = remember { Animatable(if (shouldShow) 1f else 0f) }
    var lastIsOpen by remember { mutableStateOf(isOpen) }
    var lastHostActive by remember { mutableStateOf(isHostRouteActive) }
    var overlayOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(isOpen, isHostRouteActive, suppressNextTransition, motion.reduced) {
        val openChanged = isOpen != lastIsOpen
        val hostChanged = isHostRouteActive != lastHostActive
        lastIsOpen = isOpen
        lastHostActive = isHostRouteActive

        val target = if (shouldShow) 1f else 0f
        if (!isHostRouteActive) {
            if (suppressNextTransition) onTransitionSuppressedConsumed()
            progress.snapTo(0f)
            return@LaunchedEffect
        }

        val animateTransition = openChanged && !hostChanged && !suppressNextTransition
        if (suppressNextTransition) {
            onTransitionSuppressedConsumed()
        }

        if (!animateTransition) {
            progress.snapTo(target)
        } else if (motion.reduced) {
            progress.animateTo(
                targetValue = target,
                animationSpec = tween(durationMillis = 150)
            )
            if (target == 0f) {
                anchorState.notifyLanded()
            }
        } else if (target == 0f) {
            // Fold full-screen Today cleanly into the top-right daily-issue seal next to Settings
            progress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 360, easing = MorphCollapseEasing)
            )
            haptic.pageFlipSettle()
            anchorState.notifyLanded()
        } else {
            // Bloom Today smoothly from the seal to full-screen editorial issue
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 340, easing = MorphExpandEasing)
            )
        }
    }

    val p = progress.value
    val isMounted = shouldShow || p > 0.001f

    LaunchedEffect(isMounted) {
        onMorphVisibilityChanged(isMounted)
    }

    val shouldHideSeal = !motion.reduced && isHostRouteActive && p in 0.001f..0.42f
    LaunchedEffect(shouldHideSeal) {
        anchorState.hideAnchorSeal = shouldHideSeal
    }
    DisposableEffect(anchorState) {
        onDispose {
            anchorState.hideAnchorSeal = false
            onMorphVisibilityChanged(false)
        }
    }

    if (!isMounted) return

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { overlayOriginInRoot = it.positionInRoot() }
    ) {
        val fullWidthPx = constraints.maxWidth.coerceAtLeast(1)
        val fullHeightPx = constraints.maxHeight.coerceAtLeast(1)

        if (p >= 0.999f) {
            // Resting full-screen state: zero extra clip/scale overhead, while absorbing
            // any unhandled touches so Yearbook and the floating dock beneath never receive them.
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                )
                content()
            }
        } else if (motion.reduced) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = p }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
            ) {
                content()
            }
        } else {
            val anchorInOverlay = anchorState.anchorVisualRectInRoot?.let { rect ->
                Rect(
                    left = rect.left - overlayOriginInRoot.x,
                    top = rect.top - overlayOriginInRoot.y,
                    right = rect.right - overlayOriginInRoot.x,
                    bottom = rect.bottom - overlayOriginInRoot.y
                )
            }
            val arcLiftPx = with(density) { 26.dp.toPx() }
            val sealCornerPx = with(density) { 3.dp.toPx() }
            val fallbackSealPx = with(density) { 36.dp.toPx() }
            val fallbackRightPx = with(density) { 64.dp.toPx() }
            val fallbackTopPx = with(density) { 52.dp.toPx() }

            val geometry = computeTodayMorphGeometry(
                progress = p,
                containerSize = Size(fullWidthPx.toFloat(), fullHeightPx.toFloat()),
                anchorRectInContainer = anchorInOverlay,
                arcLiftPx = arcLiftPx,
                sealCornerRadiusPx = sealCornerPx,
                fallbackSealSizePx = fallbackSealPx,
                fallbackRightInsetPx = fallbackRightPx,
                fallbackTopInsetPx = fallbackTopPx
            )

            // Soft editorial backdrop scrim revealing Yearbook + dock underneath
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(DecoThemeScrim.copy(alpha = geometry.backdropScrimAlpha))
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
            )

            val cardWidthDp = with(density) { geometry.cardWidthPx.toDp() }
            val cardHeightDp = with(density) { geometry.cardHeightPx.toDp() }
            val cornerDp = with(density) { geometry.cornerRadiusPx.toDp() }
            val cardShape = RoundedCornerShape(cornerDp)

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            geometry.cardLeftPx.roundToInt(),
                            geometry.cardTopPx.roundToInt()
                        )
                    }
                    .size(width = cardWidthDp, height = cardHeightDp)
                    .clip(cardShape)
                    .background(DecoGround)
            ) {
                // Keep Today laid out at fixed full-screen dimensions and scale uniformly on GPU
                // so pages never re-measure or distort while folding into the 36dp square seal.
                if (geometry.contentAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .layout { measurable, _ ->
                                val placeable = measurable.measure(
                                    Constraints.fixed(fullWidthPx, fullHeightPx)
                                )
                                layout(fullWidthPx, fullHeightPx) {
                                    placeable.place(0, 0)
                                }
                            }
                            .graphicsLayer {
                                scaleX = geometry.contentScale
                                scaleY = geometry.contentScale
                                alpha = geometry.contentAlpha
                            }
                    ) {
                        content()
                    }
                }

                // Miniature printed daily-issue face fading in right as Today lands in the header
                if (geometry.sealFaceAlpha > 0.01f) {
                    TodayIssueSealFace(
                        dayOfMonth = dayOfMonth,
                        showUnreadDot = showUnreadDot,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = geometry.sealFaceAlpha }
                    )
                }

                // Crisp Art Deco gold border framing the flying editorial sheet
                if (geometry.goldBorderAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .border(
                                width = 1.dp,
                                color = DecoGold.copy(alpha = geometry.goldBorderAlpha),
                                shape = cardShape
                            )
                    )
                }
            }
        }
    }
}
