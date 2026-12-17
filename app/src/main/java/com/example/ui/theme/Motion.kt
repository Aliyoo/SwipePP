package com.example.ui.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 动效令牌（交互重构方案 · 动效语法）。
 *
 * 规则：
 * - 手势驱动的动画一律用弹簧并继承手指速度（[follow] / [settle] / [stamp]）。
 * - 不再在调用处写裸毫秒数；时长只取这里的六档。
 * - 退出比进入快约三成。
 * - 系统「移除动画」打开时（[reduced]），所有档位统一降级为 150ms 淡入淡出，弹簧改为同长补间。
 *
 * | 令牌 | 时长 | 曲线 |
 * |---|---|---|
 * | tap | 100ms | standard |
 * | fade 进/出 | 200 / 150ms | decelerate / accelerate |
 * | page 进/出 | 300 / 220ms | emphasized decelerate / accelerate |
 * | hero | 420ms | emphasized decelerate |
 * | spring.follow | 阻尼 1.0 · 刚度 500 | 跟手 |
 * | spring.settle | 阻尼 0.82 · 刚度 320 | 回位 |
 * | spring.stamp | 阻尼 0.55 · 刚度 700 | 只用于珍藏印章 |
 */
object MotionTokens {
    const val TAP_MS = 100
    const val FADE_IN_MS = 200
    const val FADE_OUT_MS = 150
    const val PAGE_IN_MS = 300
    const val PAGE_OUT_MS = 220
    const val EDITORIAL_ENTER_MS = 260
    const val EDITORIAL_EXIT_MS = 220
    const val HERO_MS = 420
    const val REDUCED_MS = 150

    /** 撤销条停留时长：每次决断后给 4 秒反悔。 */
    const val UNDO_WINDOW_MS = 4_000L

    /** 交错入场最多三组，组间 30ms。 */
    const val STAGGER_MS = 30
    const val STAGGER_MAX_GROUPS = 3

    val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val Decelerate: Easing = CubicBezierEasing(0f, 0f, 0f, 1f)
    val Accelerate: Easing = CubicBezierEasing(0.3f, 0f, 1f, 1f)
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    const val FOLLOW_DAMPING = 1f
    const val FOLLOW_STIFFNESS = 500f
    const val SETTLE_DAMPING = 0.82f
    const val SETTLE_STIFFNESS = 320f
    /** 共享照片缩放弹簧：近临界阻尼 + 中高刚度，落位丝滑利落且不回弹抖动。 */
    const val HERO_DAMPING = 0.88f
    const val HERO_STIFFNESS = 380f
    const val STAMP_DAMPING = 0.55f
    const val STAMP_STIFFNESS = 700f
}

/**
 * 当前生效的一套动效。通过 [LocalMotion] 取用；[FlipYearTheme] 依据系统动画设置提供 reduced 版本。
 */
@Immutable
class MotionScheme(val reduced: Boolean) {

    private fun <T> timed(durationMillis: Int, easing: Easing): FiniteAnimationSpec<T> =
        if (reduced) {
            tween(durationMillis = MotionTokens.REDUCED_MS, easing = MotionTokens.Standard)
        } else {
            tween(durationMillis = durationMillis, easing = easing)
        }

    fun <T> tapSpec(): FiniteAnimationSpec<T> = timed(MotionTokens.TAP_MS, MotionTokens.Standard)
    fun <T> fadeInSpec(): FiniteAnimationSpec<T> = timed(MotionTokens.FADE_IN_MS, MotionTokens.Decelerate)
    fun <T> fadeOutSpec(): FiniteAnimationSpec<T> = timed(MotionTokens.FADE_OUT_MS, MotionTokens.Accelerate)
    fun <T> pageInSpec(): FiniteAnimationSpec<T> = timed(MotionTokens.PAGE_IN_MS, MotionTokens.EmphasizedDecelerate)
    fun <T> pageOutSpec(): FiniteAnimationSpec<T> = timed(MotionTokens.PAGE_OUT_MS, MotionTokens.EmphasizedAccelerate)
    fun <T> heroSpec(): FiniteAnimationSpec<T> = timed(MotionTokens.HERO_MS, MotionTokens.EmphasizedDecelerate)

    /** 共享照片边界形变专用弹簧：具备自然速度曲线，告别机械等时补间。 */
    fun <T> heroBoundsSpec(): FiniteAnimationSpec<T> =
        if (reduced) timed(MotionTokens.REDUCED_MS, MotionTokens.Standard)
        else spring(dampingRatio = MotionTokens.HERO_DAMPING, stiffness = MotionTokens.HERO_STIFFNESS)

    fun <T> followSpec(): FiniteAnimationSpec<T> =
        if (reduced) timed(MotionTokens.REDUCED_MS, MotionTokens.Standard)
        else spring(dampingRatio = MotionTokens.FOLLOW_DAMPING, stiffness = MotionTokens.FOLLOW_STIFFNESS)

    fun <T> settleSpec(): FiniteAnimationSpec<T> =
        if (reduced) timed(MotionTokens.REDUCED_MS, MotionTokens.Standard)
        else spring(dampingRatio = MotionTokens.SETTLE_DAMPING, stiffness = MotionTokens.SETTLE_STIFFNESS)

    fun <T> stampSpec(): FiniteAnimationSpec<T> =
        if (reduced) timed(MotionTokens.REDUCED_MS, MotionTokens.Standard)
        else spring(dampingRatio = MotionTokens.STAMP_DAMPING, stiffness = MotionTokens.STAMP_STIFFNESS)

    // ---- 常用过渡 -------------------------------------------------------------------------

    /** 同层切换（标签、筛选、内容替换）：纯淡入淡出，不做任何位移。 */
    fun fadeThroughEnter(): EnterTransition = fadeIn(animationSpec = fadeInSpec())
    fun fadeThroughExit(): ExitTransition = fadeOut(animationSpec = fadeOutSpec())

    /** 含共享照片转场的画报页过渡：纯柔和淡入淡出，不施加冲突的页面缩放，让共享照片独占缩放焦点。 */
    fun editorialEnter(): EnterTransition =
        fadeIn(animationSpec = timed(MotionTokens.EDITORIAL_ENTER_MS, MotionTokens.Decelerate))

    fun editorialExit(): ExitTransition =
        fadeOut(animationSpec = timed(MotionTokens.EDITORIAL_EXIT_MS, MotionTokens.Standard))

    /** 进入更深一层：从略小处浮起。 */
    fun depthEnter(initialScale: Float = 0.96f): EnterTransition =
        if (reduced) fadeIn(animationSpec = fadeInSpec())
        else fadeIn(animationSpec = pageInSpec()) + scaleIn(animationSpec = pageInSpec(), initialScale = initialScale)

    /** 被更深一层盖住，或退回上一层时自己离场。 */
    fun depthExit(targetScale: Float): ExitTransition =
        if (reduced) fadeOut(animationSpec = fadeOutSpec())
        else fadeOut(animationSpec = pageOutSpec()) + scaleOut(animationSpec = pageOutSpec(), targetScale = targetScale)

    /** 底部升起的工作台（整理流程）。 */
    fun sheetEnter(): EnterTransition =
        if (reduced) fadeIn(animationSpec = fadeInSpec())
        else fadeIn(animationSpec = pageInSpec()) + slideInVertically(animationSpec = pageInSpec()) { height -> height / 14 }

    fun sheetExit(): ExitTransition =
        if (reduced) fadeOut(animationSpec = fadeOutSpec())
        else fadeOut(animationSpec = pageOutSpec()) + slideOutVertically(animationSpec = pageOutSpec()) { height -> height / 12 }

    /** 浮层小条（撤销条、提示）：从下方 1/2 高度处淡入。 */
    fun chipEnter(): EnterTransition =
        if (reduced) fadeIn(animationSpec = fadeInSpec())
        else fadeIn(animationSpec = fadeInSpec()) + slideInVertically(animationSpec = settleSpec()) { height -> height / 2 }

    fun chipExit(): ExitTransition =
        if (reduced) fadeOut(animationSpec = fadeOutSpec())
        else fadeOut(animationSpec = fadeOutSpec()) + slideOutVertically(animationSpec = fadeOutSpec()) { height -> height / 2 }
}

val LocalMotion = staticCompositionLocalOf { MotionScheme(reduced = false) }
