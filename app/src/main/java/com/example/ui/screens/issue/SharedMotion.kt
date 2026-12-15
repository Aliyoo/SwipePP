package com.example.ui.screens.issue

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.example.ui.theme.MotionTokens

/*
 * 画报的「同一张照片」转场：年刊封面 → 本期目录的大封面，目录里的月小样 → 月特写的开篇大图。
 * 宿主（FlipYearApp 的 NavHost）提供共享转场作用域和当前路由的动画作用域；
 * 单屏预览或测试里没有这两个作用域时，修饰符原样返回，不影响布局。
 */

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalEditorialSharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

val LocalEditorialRouteScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** 在某个路由的内容外面包一层，把该路由的动画作用域交给画报零件。 */
@Composable
fun EditorialRoute(scope: AnimatedVisibilityScope, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalEditorialRouteScope provides scope, content = content)
}

/** 年刊封面照片的共享键：年份 + 照片 id，换了封面就不会错配。 */
fun issueCoverKey(year: Int, photoId: Long): String = "issue-cover-$year-$photoId"

/** 某月开篇照片的共享键：年月 + 照片 id。 */
fun monthOpenerKey(year: Int, month: Int, photoId: Long): String = "month-opener-$year-$month-$photoId"

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.editorialShared(key: String): Modifier {
    val shared = LocalEditorialSharedScope.current ?: return this
    val route = LocalEditorialRouteScope.current ?: return this
    return with(shared) {
        this@editorialShared.sharedElement(
            state = rememberSharedContentState(key),
            animatedVisibilityScope = route,
            boundsTransform = { _, _ -> tween(MotionTokens.HERO_MS, easing = MotionTokens.EmphasizedDecelerate) }
        )
    }
}
