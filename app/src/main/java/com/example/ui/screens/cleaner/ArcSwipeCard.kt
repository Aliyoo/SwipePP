package com.example.ui.screens.cleaner

import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.blur
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.sensor.HapticPatternEngine
import com.example.ui.CleanupCardItem
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.InlineVideoPlayer
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.isMachineGeneratedFilename
import com.example.ui.components.formatStorageSize
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoInkDeep
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoScrimInk
import com.example.ui.theme.DecoType
import com.example.ui.theme.LocalFlipYearPalette
import com.example.ui.theme.LocalMotion
import com.example.ui.theme.MotionTokens
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue
import java.util.concurrent.atomic.AtomicReference

private const val COMMIT_UNMOUNT_GRACE_MS = 320L

private class CleanerVideoPlaybackMemory {
    var positionMs: Long = 0L
    var isMuted: Boolean = true
}


// 摩登画报 · 屏内一次性色彩（design-demos/deco-app.html 取材，浅暗主题同值）
// 照片压暗 scrim / 深色徽章芯片的取色，永远不用于地面文字
// 压照片 scrim 基墨收敛到 theme/Color.kt 共享常量 DecoScrimInk（原型 rgba(13,24,20,*)
private val DecoPhotoChipBase = Color(0xFF132920)    // 原型压照片徽章: rgba(19,41,31,0.8~0.88)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ModernArcSwipeCard(
    item: CleanupCardItem,
    pageOffsetProvider: () -> Float,
    isFocused: Boolean,
    isVideoPlaybackActive: Boolean,
    haptics: HapticPatternEngine,
    onSwipeUpTrash: () -> Unit,
    onSwipeDownKeep: () -> Unit,
    onFavoriteAction: () -> Unit,
    onTapCard: () -> Unit,
    onOpenFullscreen: (PhotoItemEntity) -> Unit,
    modifier: Modifier = Modifier,
    onLongPress: () -> Unit = {},
    externalDragOffsetY: MutableFloatState? = null
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // 拖拽位移：普通 MutableFloatState（仅 graphicsLayer/drawBehind 绘制期读取，拖拽帧零重组）。
    // 指针事件直接同步写入，不再每个 move 事件 launch 一个 snapTo 协程（120Hz 下每秒上百个）；
    // 松手回弹/飞出由可取消的 settleJob 用 animate() 驱动并继承手指速度
    val localDragOffsetY = remember(item.stableKey) { mutableFloatStateOf(0f) }
    val dragOffsetYState = externalDragOffsetY ?: localDragOffsetY
    val settleJobRef = remember(item.stableKey) { AtomicReference<Job?>(null) }
    var crossedDirection by remember(item.stableKey) { mutableIntStateOf(0) }
    var isCommitting by remember(item.stableKey) { mutableStateOf(false) }
    var showFavoriteHeartBurst by remember(item.stableKey) { mutableStateOf(false) }
    val videoPlaybackMemory = remember(item.stableKey) { CleanerVideoPlaybackMemory() }

    val arcDropBasePx = with(density) { 42.dp.toPx() }
    val trashThresholdPx = with(density) { 78.dp.toPx() }
    val keepThresholdPx = with(density) { 76.dp.toPx() }
    val flingMinDistancePx = with(density) { 42.dp.toPx() }
    val maxUpDragPx = with(density) { 260.dp.toPx() }
    val maxDownDragPx = with(density) { 180.dp.toPx() }
    val exitUpPx = with(density) { 420.dp.toPx() }
    val exitDownPx = with(density) { 320.dp.toPx() }
    val flingVelocityPxPerSec = with(density) { 560.dp.toPx() }

    LaunchedEffect(item.stableKey) {
        isCommitting = false
        crossedDirection = 0
        showFavoriteHeartBurst = false
        settleJobRef.getAndSet(null)?.cancel()
        dragOffsetYState.floatValue = 0f
    }

    suspend fun animateDragTo(target: Float, initialVelocity: Float, spec: AnimationSpec<Float>) {
        animate(
            initialValue = dragOffsetYState.floatValue,
            targetValue = target,
            initialVelocity = initialVelocity,
            animationSpec = spec
        ) { value, _ -> dragOffsetYState.floatValue = value }
    }

    val showTrashOverlay by remember(item.stableKey, trashThresholdPx) {
        derivedStateOf { (-dragOffsetYState.floatValue / trashThresholdPx) > 0.08f }
    }
    val showKeepOverlay by remember(item.stableKey, keepThresholdPx) {
        derivedStateOf { (dragOffsetYState.floatValue / keepThresholdPx) > 0.08f }
    }

    val palette = LocalFlipYearPalette.current
    val decoGold = palette.decoGold
    val decoVerm = palette.decoVerm
    val decoMat = palette.decoMat

    val keepActionLabel = stringResource(R.string.cleaner_deck_keep)
    val treasureActionLabel = stringResource(R.string.cleaner_deck_treasure)
    val trashActionLabel = stringResource(R.string.cleaner_deck_trash)
    val moreActionLabel = stringResource(R.string.cleaner_more_title)
    val expandActionLabel = stringResource(R.string.cleaner_inplace_expand_label)
    val motion = LocalMotion.current
    val primary = item.primaryPhoto
    val baseMediaDescription = stringResource(
        if (primary.isVideo) R.string.cleaner_card_video_cd else R.string.cleaner_card_photo_cd,
        primary.year,
        primary.month,
        primary.day
    )
    val cardContentDescription = when (item) {
        is CleanupCardItem.BurstStack -> stringResource(
            R.string.cleaner_card_burst_cd,
            item.photos.size,
            baseMediaDescription
        )
        is CleanupCardItem.SinglePhoto -> baseMediaDescription
    }
    val cardStateDescription = stringResource(
        if (isFocused) R.string.cleaner_card_state_focused else R.string.cleaner_card_state_unfocused
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .semantics {
                if (isFocused) {
                    customActions = listOf(
                        CustomAccessibilityAction(keepActionLabel) {
                            onSwipeDownKeep()
                            true
                        },
                        CustomAccessibilityAction(treasureActionLabel) {
                            onFavoriteAction()
                            true
                        },
                        CustomAccessibilityAction(trashActionLabel) {
                            onSwipeUpTrash()
                            true
                        },
                        CustomAccessibilityAction(moreActionLabel) {
                            onLongPress()
                            true
                        }
                    )
                }
            }
            .graphicsLayer {
                val pageOffset = pageOffsetProvider()
                val absOffset = pageOffset.absoluteValue.coerceIn(0f, 1.5f)
                val clampedAbs = absOffset.coerceIn(0f, 1f)
                val dragY = dragOffsetYState.floatValue
                val trashProgress = (-dragY / trashThresholdPx).coerceIn(0f, 1f)

                val arcDropPx = (pageOffset * pageOffset) * arcDropBasePx
                val arcTiltDeg = (-pageOffset * 10f).coerceIn(-15f, 15f)
                val arcScale = lerp(1f, 0.85f, clampedAbs)
                val arcAlpha = lerp(1f, 0.65f, clampedAbs)

                translationY = arcDropPx + dragY
                rotationZ = arcTiltDeg + (dragY * -0.014f)
                scaleX = arcScale * (1f - trashProgress * 0.08f)
                scaleY = arcScale * (1f - trashProgress * 0.08f)
                alpha = arcAlpha * (1f - trashProgress * 0.35f)
                cameraDistance = 12f * this.density
            }
            .pointerInput(item.stableKey, isFocused) {
                if (!isFocused) return@pointerInput
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (isCommitting) return@awaitEachGesture
                    val release = CleanerRelease()
                    var totalDx = 0f
                    var totalDy = 0f
                    var lockAxis = 0
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (lockAxis == 1 && !isCommitting) {
                                val velocityY = velocityTracker.calculateVelocity().y
                                val currentY = dragOffsetYState.floatValue
                                crossedDirection = 0
                                val intent = release.decide(currentY, velocityY, trashThresholdPx,
                                    keepThresholdPx, flingMinDistancePx, flingVelocityPxPerSec,
                                    cancelled = change.isConsumed)
                                val shouldTrash = intent < 0
                                val shouldKeep = intent > 0
                                val settle = scope.launch {
                                    when {
                                        shouldTrash -> {
                                            isCommitting = true
                                            try {
                                                animateDragTo(-exitUpPx, velocityY, spring(stiffness = Spring.StiffnessMediumLow))
                                                onSwipeUpTrash()
                                                // 卡片随队列移除卸载（scope 取消）；此前提交后立即 snapTo(0f)
                                                // 会在卸载前闪现 1 帧居中回弹。仅当宿主未移除该卡时才复位
                                                delay(COMMIT_UNMOUNT_GRACE_MS)
                                                dragOffsetYState.floatValue = 0f
                                            } finally {
                                                isCommitting = false
                                            }
                                        }
                                        shouldKeep -> {
                                            isCommitting = true
                                            try {
                                                animateDragTo(exitDownPx, velocityY, spring(stiffness = Spring.StiffnessMediumLow))
                                                onSwipeDownKeep()
                                                delay(COMMIT_UNMOUNT_GRACE_MS)
                                                dragOffsetYState.floatValue = 0f
                                            } finally {
                                                isCommitting = false
                                            }
                                        }
                                        else -> {
                                            animateDragTo(0f, velocityY, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                                        }
                                    }
                                }
                                settleJobRef.getAndSet(settle)?.cancel()
                            }
                            break
                        }

                        val delta = change.positionChange()
                        if (lockAxis == 0) {
                            totalDx += delta.x
                            totalDy += delta.y
                            val absX = totalDx.absoluteValue
                            val absY = totalDy.absoluteValue
                            if (absX > touchSlop || absY > touchSlop) {
                                if (absY > absX * 1.25f) {
                                    lockAxis = 1
                                } else {
                                    lockAxis = 2
                                    break
                                }
                            }
                        }

                        if (lockAxis == 1 && !isCommitting) {
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val next = (dragOffsetYState.floatValue + delta.y).coerceIn(-maxUpDragPx, maxDownDragPx)
                            release.track(next)
                            val nextDir = when {
                                next < -trashThresholdPx -> -1
                                next > keepThresholdPx -> 1
                                else -> 0
                            }
                            if (nextDir != 0 && nextDir != crossedDirection) {
                                haptics.swipeThresholdDetent(isTrash = nextDir == -1)
                            }
                            crossedDirection = nextDir
                            settleJobRef.getAndSet(null)?.cancel()
                            dragOffsetYState.floatValue = next
                        }
                    }
                }
            }
    ) {
        if (item is CleanupCardItem.BurstStack) {
            // 连拍底层画片：纸材薄板 + 金色弱描边（原型 2.6deg 弧叠的等价迁移）
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .aspectRatio(0.75f)
                    .offset(x = (-12).dp, y = 10.dp)
                    .graphicsLayer { rotationZ = -5.5f }
                    .clip(RoundedCornerShape(3.dp))
                    .background(decoMat.copy(alpha = 0.82f))
                    .border(1.dp, decoGold.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .aspectRatio(0.75f)
                    .offset(x = 12.dp, y = 6.dp)
                    .graphicsLayer { rotationZ = 5f }
                    .clip(RoundedCornerShape(3.dp))
                    .background(decoMat.copy(alpha = 0.94f))
                    .border(1.dp, decoGold.copy(alpha = 0.6f), RoundedCornerShape(3.dp))
            )
        }

        // 金双线画框卡片：外 1.5dp 金描边 → 3dp 纸材内衬 → 1dp 弱金内线，画片圆角 3dp
        Surface(
            shape = RoundedCornerShape(3.dp),
            color = decoMat,
            border = BorderStroke(1.5.dp, decoGold),
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f)
                .semantics(mergeDescendants = true) {
                    contentDescription = cardContentDescription
                    stateDescription = cardStateDescription
                }
                // 决断手势表：单击=原地展开，双击=珍藏（Ali 选定），长按=更多。
                .combinedClickable(
                    onClickLabel = expandActionLabel,
                    onClick = onTapCard,
                    onLongClickLabel = moreActionLabel,
                    onLongClick = {
                        if (isFocused && !isCommitting) {
                            haptics.pageFlipLift()
                            onLongPress()
                        }
                    },
                    onDoubleClick = {
                        if (isFocused && !isCommitting) {
                            isCommitting = true
                            scope.launch {
                                try {
                                    // 珍藏印落下的一拍（弹簧 stamp），随后卡片才离场；不是等待，是反馈。
                                    showFavoriteHeartBurst = true
                                    delay(MotionTokens.FADE_IN_MS.toLong())
                                    onFavoriteAction()
                                    delay(COMMIT_UNMOUNT_GRACE_MS)
                                    showFavoriteHeartBurst = false
                                } finally {
                                    isCommitting = false
                                }
                            }
                        }
                    }
                )
                .testTag("arc_card_${item.stableKey}")
        ) {
            // 3dp 纸材内衬 + 1dp 弱金内线
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .border(1.dp, decoGold.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
            ) {
                PhotoMat(item.primaryPhoto)
                if (item.primaryPhoto.isVideo && isFocused && isVideoPlaybackActive) {
                    InlineVideoPlayer(
                        photo = item.primaryPhoto,
                        playWhenReady = isVideoPlaybackActive,
                        initialMuted = videoPlaybackMemory.isMuted,
                        initialPositionMs = videoPlaybackMemory.positionMs,
                        fillCrop = false,
                        showFullControls = false,
                        onOpenFullscreen = { onOpenFullscreen(item.primaryPhoto) },
                        onFullscreenPlaybackState = { positionMs, muted ->
                            videoPlaybackMemory.positionMs = positionMs
                            videoPlaybackMemory.isMuted = muted
                        },
                        onPlaybackCheckpoint = { positionMs, muted ->
                            videoPlaybackMemory.positionMs = positionMs
                            videoPlaybackMemory.isMuted = muted
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    PhotoArtwork(
                        photo = item.primaryPhoto,
                        contentDescription = stringResource(R.string.cd_photo_card),
                        downsampleTier = ImageDownsampleTier.HERO_CARD,
                        targetSizePx = 960,
                        contentScale = ContentScale.Fit,
                        containerColor = Color.Transparent,
                        badgeBottomPadding = 42.dp,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (item.primaryPhoto.isVideo) {
                        // 金环播放印钮（压照片暗部）
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(DecoPhotoChipBase.copy(alpha = 0.72f))
                                .border(2.dp, decoGold, CircleShape)
                        ) {
                            DecoIcon(
                                kind = DecoIconKind.PLAY,
                                color = DecoPaperCream,
                                iconSize = 34.dp,
                                contentDescription = stringResource(R.string.cd_play_video)
                            )
                        }
                    }
                }

                // Top Deco Badge Chips（压照片暗部：纸黄文字 + 暗房芯片）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item is CleanupCardItem.BurstStack) {
                        DecoPhotoChip {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                DecoIcon(
                                    kind = DecoIconKind.BURST,
                                    color = DecoPaperCream,
                                    iconSize = 12.dp
                                )
                                Text(
                                    text = stringResource(R.string.cleaner_burst_chip, item.photos.size),
                                    fontSize = 12.sp,
                                    fontFamily = DecoDisplayFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = DecoPaperCream
                                )
                            }
                        }

                        // 安静金色质量标记：最佳是状态，不是危险动作。
                        Surface(
                            shape = RoundedCornerShape(2.dp),
                            color = Color(0xD91E2B24),
                            border = BorderStroke(1.dp, decoGold.copy(alpha = 0.68f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                DecoIcon(
                                    kind = DecoIconKind.CHECK_CIRCLE,
                                    color = decoGold,
                                    selected = true,
                                    iconSize = 12.dp
                                )
                                Text(
                                    text = stringResource(R.string.cleaner_best_chip, item.bestPhoto.qualityScore),
                                    fontSize = 12.sp,
                                    fontFamily = DecoDisplayFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = DecoPaperCream
                                )
                            }
                        }
                    } else {
                        DecoPhotoChip {
                            val photo = item.primaryPhoto
                            // The carousel scales and crops adjacent cards. Keep the
                            // media type readable instead of competing with resolution digits.
                            Text(
                                text = stringResource(
                                    if (photo.isVideo) R.string.cleaner_video_label else R.string.cleaner_single_label
                                ),
                                fontSize = 12.sp,
                                color = DecoPaperCream,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("cleaner_media_type_badge")
                            )
                        }
                    }
                }

                // 双击珍藏：金色圆印从大处砸下（spring.stamp，全应用只有这里用）
                AnimatedVisibility(
                    visible = showFavoriteHeartBurst,
                    enter = fadeIn(motion.fadeInSpec()) +
                        scaleIn(animationSpec = motion.stampSpec(), initialScale = 1.6f),
                    exit = fadeOut(motion.fadeOutSpec()),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(92.dp)
                            .graphicsLayer { rotationZ = -8f }
                            .clip(CircleShape)
                            .background(DecoScrimInk.copy(alpha = 0.55f))
                            .border(2.dp, decoGold, CircleShape)
                            .padding(5.dp)
                            .border(1.dp, decoGold.copy(alpha = 0.6f), CircleShape)
                            .testTag("cleaner_treasure_stamp")
                    ) {
                        Text(
                            text = stringResource(R.string.cleaner_deck_treasure),
                            fontFamily = DecoDisplayFontFamily,
                            fontSize = 22.sp,
                            color = decoGold
                        )
                    }
                }

                // Swipe-up 朱红回收站反馈（theirs draw 相期 alpha，拖拽帧零重组）× 画报纸章造型
                if (showTrashOverlay) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                val p = (-dragOffsetYState.floatValue / trashThresholdPx).coerceIn(0f, 1f)
                                drawRect(color = decoVerm.copy(alpha = p * 0.55f))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(3.dp),
                            color = DecoPaperCream,
                            border = BorderStroke(1.dp, decoGold.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DecoIcon(
                                    kind = DecoIconKind.DELETE,
                                    color = decoVerm,
                                    iconSize = 24.dp
                                )
                                Text(
                                    text = stringResource(R.string.cleaner_release_trash, formatStorageSize(item.totalBytes)),
                                    style = DecoType.Control.copy(fontWeight = FontWeight.SemiBold),
                                    color = DecoInkDeep
                                )
                            }
                        }
                    }
                }

                // Swipe-down 金色保留反馈（theirs draw 相期 alpha，拖拽帧零重组）× 画报纸章造型
                if (showKeepOverlay) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                val p = (dragOffsetYState.floatValue / keepThresholdPx).coerceIn(0f, 1f)
                                drawRect(color = decoGold.copy(alpha = p * 0.42f))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(3.dp),
                            color = DecoPaperCream,
                            border = BorderStroke(1.dp, decoGold)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DecoIcon(
                                    kind = DecoIconKind.CHECK,
                                    color = decoGold,
                                    iconSize = 24.dp
                                )
                                Text(
                                    text = if (item is CleanupCardItem.BurstStack) {
                                        stringResource(R.string.cleaner_release_keep_burst, item.photos.size)
                                    } else {
                                        stringResource(R.string.cleaner_release_keep)
                                    },
                                    style = DecoType.Control.copy(fontWeight = FontWeight.SemiBold),
                                    color = DecoInkDeep
                                )
                            }
                        }
                    }
                }

                // 卡片底部信息行（压照片暗部）：纸黄标题 + 金色提示
                // 聚焦视频走内嵌播放时隐藏——播放器紧凑控制条占用同一底缘，
                // 标题/日期在卡片下元数据行已可见
                if (!(item.primaryPhoto.isVideo && isFocused)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    val caption = item.primaryPhoto.caption.trim().takeUnless(::isMachineGeneratedFilename)
                    Box(Modifier.weight(1f)) {
                        if (caption != null) CardNote(caption)
                    }
                    if (item is CleanupCardItem.BurstStack) {
                        CardNote(stringResource(R.string.cleaner_expand_burst))
                    } else if (item.primaryPhoto.isVideo) {
                        CardNote(stringResource(R.string.cleaner_playing_tap_fullscreen))
                    }
                }
                }
            }
        }
    }
}

/**
 * Fills whatever the uncropped photo leaves open with the photo's own colours. The tiny decode is
 * already soft when enlarged, so Android 11 and older still get a wash without RenderEffect.
 */
@Composable
private fun PhotoMat(photo: PhotoItemEntity) {
    val cardAspect = 0.75f
    val fillsCard = photo.widthPx > 0 && photo.heightPx > 0 &&
        (photo.widthPx.toFloat() / photo.heightPx - cardAspect).absoluteValue < 0.02f
    if (fillsCard) return
    Box(Modifier.fillMaxSize().clipToBounds().testTag("cleaner_photo_mat")) {
        PhotoArtwork(
            photo = photo,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            showVideoBadge = false,
            showFormatBadge = false,
            downsampleTier = ImageDownsampleTier.AMBIENT_BLUR,
            targetSizePx = 32,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { scaleX = 1.2f; scaleY = 1.2f }
                .blur(28.dp)
        )
        Box(Modifier.fillMaxSize().background(DecoScrimInk.copy(alpha = 0.30f)))
    }
}

@Composable
private fun CardNote(text: String) {
    DecoPhotoChip {
        Text(
            text = text,
            style = DecoType.ActionCompact,
            color = DecoPaperCream,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

/** 暗房芯片（压照片）：深色底 + 纸黄字 + 纸黄弱描边，画片圆角 2dp */
@Composable
private fun DecoPhotoChip(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(2.dp),
        color = DecoPhotoChipBase.copy(alpha = 0.86f),
        border = BorderStroke(1.dp, DecoPaperCream.copy(alpha = 0.22f)),
        content = content
    )
}
