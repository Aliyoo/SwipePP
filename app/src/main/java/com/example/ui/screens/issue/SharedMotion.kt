package com.example.ui.screens.issue

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalMotion
import com.example.ui.theme.MotionTokens
import kotlinx.coroutines.delay

/*
 * 画报的「同一张照片」转场：年刊封面 → 本期目录的大封面，目录里的月小样 → 月特写的开篇大图。
 * 宿主（FlipYearApp 的 NavHost）提供共享转场作用域、当前路由的动画作用域以及封面交接记录；
 * 单屏预览或测试里没有这些作用域时，修饰符原样返回，不影响布局。
 */

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalEditorialSharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

val LocalEditorialRouteScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * 记录用户在书架点击某年封面时当下正在展示的照片 ID（覆盖轮播中任意一帧或拼图主格），
 * 让「本期目录」头版优先以同一张照片承接，避免共享键错配。
 */
@Stable
class EditorialCoverHandoff {
    private val activeCoverIds = mutableStateMapOf<Int, Long>()

    fun record(year: Int, photoId: Long?) {
        if (photoId != null) {
            activeCoverIds[year] = photoId
        } else {
            activeCoverIds.remove(year)
        }
    }

    fun photoIdFor(year: Int): Long? = activeCoverIds[year]
}

val LocalEditorialCoverHandoff = staticCompositionLocalOf<EditorialCoverHandoff?> { null }

/** 在某个路由的内容外面包一层，把该路由的动画作用域交给画报零件。 */
@Composable
fun EditorialRoute(scope: AnimatedVisibilityScope, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalEditorialRouteScope provides scope, content = content)
}

/** 年刊封面照片的共享键：年份 + 照片 id，换了封面就不会错配。 */
fun issueCoverKey(year: Int, photoId: Long): String = "issue-cover-$year-$photoId"

/** 某月开篇照片的共享键：年月 + 照片 id。 */
fun monthOpenerKey(year: Int, month: Int, photoId: Long): String = "month-opener-$year-$month-$photoId"

/**
 * GPU 级共享照片形变：使用 sharedBounds + ScaleToBounds(Crop) 避免飞行中逐帧重新布局，
 * 搭配近临界阻尼弹簧与圆角裁剪，实现丝滑缩放与利落落位。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.editorialShared(
    key: String,
    clipShape: Shape = RoundedCornerShape(0.dp),
    zIndexInOverlay: Float = 1f
): Modifier {
    val shared = LocalEditorialSharedScope.current ?: return this
    val route = LocalEditorialRouteScope.current ?: return this
    val motion = LocalMotion.current
    return with(shared) {
        this@editorialShared.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = route,
            enter = EnterTransition.None,
            exit = ExitTransition.None,
            boundsTransform = { _, _ -> motion.heroBoundsSpec() },
            resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds(
                contentScale = ContentScale.Crop,
                alignment = Alignment.Center
            ),
            clipInOverlayDuringTransition = OverlayClip(clipShape),
            zIndexInOverlay = zIndexInOverlay
        )
    }
}

/**
 * 共享照片上方的刊头文字、渐变暗角与按钮错峰入场：
 * 等待照片起飞约 65ms 后再柔和浮现，避免飞行初期文字与暗幕糊在移动中的照片上。
 * 若没有共享作用域（单屏预览/测试）或开启减弱动态效果，则直接为 1f。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun rememberEditorialOverlayAlpha(key: Any): State<Float> {
    val hasSharedScope = LocalEditorialSharedScope.current != null && LocalEditorialRouteScope.current != null
    val motion = LocalMotion.current
    val animateEntrance = hasSharedScope && !motion.reduced
    val alpha = remember(key, animateEntrance) { Animatable(if (animateEntrance) 0f else 1f) }
    LaunchedEffect(key, animateEntrance) {
        if (!animateEntrance) {
            alpha.snapTo(1f)
            return@LaunchedEffect
        }
        delay(65L)
        alpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 190, easing = MotionTokens.Decelerate)
        )
    }
    return alpha.asState()
}
