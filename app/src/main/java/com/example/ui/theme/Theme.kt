package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

// Material3 底层令牌全面映射到摩登画报（Modern Deco Pictorial）语法：
// primary=金（正向/激活）、error=朱红（决断/危险）、surface/background=纸地墨绿、onX=画片墨。
// 旧「克莱因蓝玻璃拟态」色板已淘汰——任何回落到 M3 默认着色的组件（对话框、焦点态、
// 水波纹、Snackbar）都必须呈现画报纸金语法而非蓝色。
private val FlipYearLightColorScheme = lightColorScheme(
    primary = LightFlipYearPalette.decoGold,
    onPrimary = DecoPaperCream,
    primaryContainer = LightFlipYearPalette.decoMat,
    onPrimaryContainer = LightFlipYearPalette.decoInkOnGround,
    secondary = LightFlipYearPalette.decoGold,
    onSecondary = DecoPaperCream,
    secondaryContainer = LightFlipYearPalette.decoGroundDeep,
    onSecondaryContainer = LightFlipYearPalette.decoInkOnGround,
    tertiary = LightFlipYearPalette.decoVerm,
    onTertiary = DecoPaperCream,
    tertiaryContainer = LightFlipYearPalette.decoMat,
    onTertiaryContainer = LightFlipYearPalette.decoVerm,
    error = LightFlipYearPalette.decoVerm,
    onError = DecoPaperCream,
    errorContainer = LightFlipYearPalette.decoMat,
    onErrorContainer = LightFlipYearPalette.decoVerm,
    background = LightFlipYearPalette.decoGround,
    onBackground = LightFlipYearPalette.decoInkOnGround,
    surface = LightFlipYearPalette.decoGround,
    onSurface = LightFlipYearPalette.decoInkOnGround,
    surfaceVariant = LightFlipYearPalette.decoGroundDeep,
    onSurfaceVariant = LightFlipYearPalette.inkSecondary,
    surfaceContainerLowest = LightFlipYearPalette.decoMat,
    surfaceContainerLow = LightFlipYearPalette.decoGround,
    surfaceContainer = LightFlipYearPalette.decoGroundDeep,
    surfaceContainerHigh = LightFlipYearPalette.decoMat,
    outline = LightFlipYearPalette.decoGold,
    outlineVariant = LightFlipYearPalette.decoGold.copy(alpha = 0.4f)
)

private fun flipYearDarkColorScheme(palette: FlipYearPalette) = darkColorScheme(
    primary = palette.decoGold,
    onPrimary = DecoInkDeep,
    primaryContainer = palette.decoGroundDeep,
    onPrimaryContainer = palette.decoInkOnGround,
    secondary = palette.decoGold,
    onSecondary = DecoInkDeep,
    secondaryContainer = palette.decoGroundDeep,
    onSecondaryContainer = palette.decoInkOnGround,
    tertiary = palette.decoVermInk,
    onTertiary = DecoInkDeep,
    tertiaryContainer = palette.decoGroundDeep,
    onTertiaryContainer = palette.decoVermInk,
    error = palette.decoVermInk,
    onError = DecoInkDeep,
    errorContainer = palette.decoVerm,
    onErrorContainer = DecoPaperCream,
    background = palette.decoGround,
    onBackground = palette.decoInkOnGround,
    surface = palette.decoGround,
    onSurface = palette.decoInkOnGround,
    surfaceVariant = palette.decoGroundDeep,
    onSurfaceVariant = palette.inkSecondary,
    surfaceContainerLowest = palette.decoGroundDeep,
    surfaceContainerLow = palette.decoGround,
    surfaceContainer = palette.decoGroundDeep,
    surfaceContainerHigh = palette.decoMat,
    outline = palette.decoGold,
    outlineVariant = palette.decoGold.copy(alpha = 0.4f)
)

// 画片方角语法：2~4dp 微圆角（design-demos/deco-app.html GoldFrame radius=2），
// 覆盖全部 M3 形状令牌，杜绝旧玻璃拟态时代 18~30dp 大圆角从默认槽位漏出
val FlipYearShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(3.dp),
    medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(6.dp),
    extraLarge = RoundedCornerShape(8.dp)
)

@Composable
fun FlipYearTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    darkGround: DarkGround = DarkGround.INK_GREEN,
    content: @Composable () -> Unit
) {
    val isDark = resolveIsDarkTheme(themeMode, isSystemInDarkTheme())
    val palette = remember(isDark, darkGround) { if (isDark) darkPaletteFor(darkGround) else LightFlipYearPalette }
    val colorScheme = remember(palette) {
        if (isDark) flipYearDarkColorScheme(palette) else FlipYearLightColorScheme
    }
    val context = LocalContext.current
    // 系统「移除动画」：全局动效降级为 150ms 淡入淡出（见 Motion.kt）。
    val motion = remember(context) { MotionScheme(reduced = isReducedMotionEnabled(context)) }

    CompositionLocalProvider(
        LocalIsDarkTheme provides isDark,
        LocalFlipYearPalette provides palette,
        LocalMotion provides motion
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FlipYearTypography,
            shapes = FlipYearShapes,
            content = content
        )
    }
}
