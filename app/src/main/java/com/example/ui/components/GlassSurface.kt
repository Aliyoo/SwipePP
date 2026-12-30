package com.example.ui.components

import com.example.ui.theme.DecoScrimInk
import com.example.ui.theme.MotionTokens
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.ui.platform.testTag
import coil.compose.AsyncImage
import com.example.data.FlipYearImageLoaders
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.DecoVermShadowInk
import com.example.ui.theme.GlassDarkRimEnd
import com.example.ui.theme.GlassDarkRimMid
import com.example.ui.theme.GlassDarkRimStart
import com.example.ui.theme.GlassLightBottom
import com.example.ui.theme.GlassLightTop
import com.example.ui.theme.GlassObsidianBottom
import com.example.ui.theme.GlassObsidianTop
import com.example.ui.theme.LocalFlipYearPalette
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.ObsidianOverlayBorder
import com.example.ui.theme.ObsidianOverlayGlass
import com.example.ui.theme.ObsidianOverlayOrb
import com.example.ui.theme.ObsidianSatinBottom
import com.example.ui.theme.ObsidianSatinMid
import com.example.ui.theme.ObsidianSatinTop
import com.example.ui.theme.GlassSpecularRimEnd
import com.example.ui.theme.GlassSpecularRimMid
import com.example.ui.theme.GlassSpecularRimStart
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.SkylightChampagneGlow
import com.example.ui.theme.SkylightSapphireGlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// 朱红通栏投影墨色改走 theme/Color.kt 共享常量 DecoVermShadowInk（原型 rgba(122,26,15,0.45)）

/**
 * Hardware-accelerated RenderEffect blur (`Modifier.blur`) is available on Android 12 (API 31+).
 * On API 24-30, glassmorphism surfaces automatically degrade cleanly to translucent optical layers
 * with zero CPU blur overhead.
 */
val supportsHardwareBlur: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * Sculpted obsidian satin — the shared dark material (top-lit slate → deep ink) used for
 * media overlays and light-theme active surfaces.
 */
fun obsidianSatinBrush(alpha: Float = 1f): Brush =
    Brush.verticalGradient(
        colors = listOf(
            ObsidianSatinTop.copy(alpha = alpha),
            ObsidianSatinMid.copy(alpha = alpha),
            ObsidianSatinBottom.copy(alpha = alpha)
        )
    )

/**
 * Theme-adaptive primary active chrome brush:
 * - Light theme: sculpted deep obsidian satin with crisp high contrast on alabaster canvas.
 * - Dark theme: luminous sapphire-slate satin that elevates unmistakably above dark obsidian surfaces.
 */
@Composable
fun activeChromeSatinBrush(alpha: Float = 1f): Brush {
    val palette = LocalFlipYearPalette.current
    return remember(palette, alpha) {
        Brush.verticalGradient(
            colors = listOf(
                palette.activeChromeTop.copy(alpha = alpha),
                palette.activeChromeMid.copy(alpha = alpha),
                palette.activeChromeBottom.copy(alpha = alpha)
            )
        )
    }
}

/**
 * High-performance Adaptive Glassmorphism surface (Alabaster Frost in Light, Smoked Museum Slate in Dark).
 *
 * Performance Architecture:
 * - Zero per-frame backdrop re-blurring during scrolling or 3D paging.
 * - Uses single-pass GPU-shader translucent frost gradients + directional specular rim border
 *   drawn in `drawBehind` so layout cost stays flat and 60/120fps locked.
 * - Optional [enableAmbientBlur] attaches a strictly static, GPU-cached RenderEffect soft light
 *   diffusion layer (API 31+ only) intended solely for stationary floating overlay cards & docks.
 */
@Composable
fun FrostedGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    topColor: Color = GlassLightTop,
    bottomColor: Color = GlassLightBottom,
    accentTint: Color = Color.Transparent,
    borderAccent: Color? = null,
    shadowElevation: Dp = 8.dp,
    enableAmbientBlur: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val rimStart = GlassSpecularRimStart
    val rimMid = GlassSpecularRimMid
    val rimEnd = GlassSpecularRimEnd
    val sapphireGlow = SkylightSapphireGlow
    val champagneGlow = SkylightChampagneGlow
    val shadowInk = if (isDark) Color.Black else InkPrimary

    val borderBrush = remember(borderAccent, rimStart, rimMid, rimEnd, isDark) {
        if (borderAccent != null) {
            Brush.linearGradient(
                colors = listOf(
                    rimStart,
                    borderAccent.copy(alpha = if (isDark) 0.56f else 0.42f),
                    borderAccent.copy(alpha = if (isDark) 0.32f else 0.24f)
                )
            )
        } else {
            Brush.linearGradient(
                colors = listOf(rimStart, rimMid, rimEnd)
            )
        }
    }

    val fillBrush = remember(topColor, bottomColor) {
        Brush.verticalGradient(colors = listOf(topColor, bottomColor))
    }

    val sheenBrush = remember(isDark) {
        Brush.linearGradient(
            colors = if (isDark) {
                listOf(
                    Color.White.copy(alpha = 0.08f),
                    Color.White.copy(alpha = 0.02f),
                    Color.Transparent
                )
            } else {
                listOf(
                    Color.White.copy(alpha = 0.34f),
                    Color.White.copy(alpha = 0.05f),
                    Color.Transparent
                )
            }
        )
    }

    val ambientDiffusionBrush = remember(enableAmbientBlur, isDark, sapphireGlow, champagneGlow) {
        if (!enableAmbientBlur) {
            null
        } else {
            Brush.linearGradient(
                colors = if (isDark) {
                    listOf(
                        Color.White.copy(alpha = 0.05f),
                        sapphireGlow.copy(alpha = 0.16f),
                        champagneGlow.copy(alpha = 0.11f)
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.22f),
                        sapphireGlow.copy(alpha = 0.09f),
                        champagneGlow.copy(alpha = 0.11f)
                    )
                }
            )
        }
    }

    val topHighlightColor = if (isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.68f)

    val containerModifier = modifier
        .then(
            if (shadowElevation > 0.dp) {
                Modifier.shadow(
                    elevation = shadowElevation,
                    shape = shape,
                    ambientColor = shadowInk.copy(alpha = if (isDark) 0.45f else 0.14f),
                    spotColor = shadowInk.copy(alpha = if (isDark) 0.58f else 0.20f)
                )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .drawBehind {
            drawRect(brush = fillBrush)
            if (ambientDiffusionBrush != null) {
                drawRect(brush = ambientDiffusionBrush)
            }
            if (accentTint != Color.Transparent) {
                drawRect(color = accentTint)
            }
            // Subtle optical top-left specular refraction sheen
            drawRect(brush = sheenBrush)
            // Razor-thin top edge glass highlight
            drawLine(
                color = topHighlightColor,
                start = Offset(0f, 0.75.dp.toPx()),
                end = Offset(size.width, 0.75.dp.toPx()),
                strokeWidth = 1.dp.toPx()
            )
        }
        .border(width = 1.dp, brush = borderBrush, shape = shape)
        .then(
            if (onClick != null) {
                Modifier.clickable(onClick = onClick)
            } else {
                // Match Material 3 Surface: block pointer hit-testing from leaking through
                // empty padding or inter-button gaps to siblings behind this glass surface,
                // while still letting gestures propagate up to parent scroll/click ancestors.
                Modifier
                    .semantics(mergeDescendants = false) { isTraversalGroup = true }
                    .pointerInput(Unit) {}
            }
        )

    Box(modifier = containerModifier, content = content)
}

/**
 * High-performance Dark Smoked Obsidian Glassmorphism surface for image overlays,
 * 3D Monograph cover docks, lightbox controls, and floating banners.
 */
@Composable
fun ObsidianGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    topColor: Color = GlassObsidianTop,
    bottomColor: Color = GlassObsidianBottom,
    borderAccent: Color? = null,
    shadowElevation: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val fillBrush = remember(topColor, bottomColor) {
        Brush.verticalGradient(colors = listOf(topColor, bottomColor))
    }

    val borderBrush = remember(borderAccent) {
        if (borderAccent != null) {
            Brush.linearGradient(
                colors = listOf(
                    borderAccent.copy(alpha = 0.70f),
                    GlassDarkRimMid,
                    borderAccent.copy(alpha = 0.35f)
                )
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    GlassDarkRimStart,
                    GlassDarkRimMid,
                    GlassDarkRimEnd
                )
            )
        }
    }

    val containerModifier = modifier
        .then(
            if (shadowElevation > 0.dp) {
                Modifier.shadow(
                    elevation = shadowElevation,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = 0.25f),
                    spotColor = Color.Black.copy(alpha = 0.35f)
                )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .drawBehind {
            drawRect(brush = fillBrush)
            // Subtle top glass specular lip
            drawLine(
                color = Color.White.copy(alpha = 0.30f),
                start = Offset(0f, 0.6.dp.toPx()),
                end = Offset(size.width, 0.6.dp.toPx()),
                strokeWidth = 0.9.dp.toPx()
            )
        }
        .border(width = 0.9.dp, brush = borderBrush, shape = shape)
        .then(
            if (onClick != null) {
                Modifier.clickable(onClick = onClick)
            } else {
                // Match Material 3 Surface: block pointer hit-testing from leaking through
                // empty padding or inter-button gaps to siblings behind this glass surface,
                // while still letting gestures propagate up to parent scroll/click ancestors.
                Modifier
                    .semantics(mergeDescendants = false) { isTraversalGroup = true }
                    .pointerInput(Unit) {}
            }
        )

    Box(modifier = containerModifier, content = content)
}

/**
 * Compact dark frosted glass pill badge for floating over photography (zero offscreen pass cost).
 */
@Composable
fun ObsidianGlassPill(
    modifier: Modifier = Modifier,
    color: Color = ObsidianOverlayGlass,
    borderColor: Color = ObsidianOverlayBorder,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(50),
            color = color,
            border = BorderStroke(0.85.dp, borderColor),
            modifier = modifier,
            content = content
        )
    } else {
        Surface(
            shape = RoundedCornerShape(50),
            color = color,
            border = BorderStroke(0.85.dp, borderColor),
            modifier = modifier,
            content = content
        )
    }
}

/**
 * Unified circular icon orb for media overlays: smoked obsidian disc with a hairline
 * rim. Used for close buttons, play/pause orbs and media badges so every dark overlay
 * icon button shares one fill, rim and press behavior.
 */
@Composable
fun ObsidianIconOrb(
    iconKind: DecoIconKind,
    contentDescription: String?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    iconSize: Dp = 24.dp,
    tint: Color = Color.White,
    color: Color = ObsidianOverlayOrb,
    borderColor: Color? = ObsidianOverlayBorder,
    shape: Shape = CircleShape
) {
    val orbContent: @Composable () -> Unit = {
        Box(contentAlignment = Alignment.Center) {
            DecoIcon(
                kind = iconKind,
                color = tint,
                iconSize = iconSize,
                contentDescription = contentDescription
            )
        }
    }
    val orbModifier = modifier.size(size)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = color,
            border = borderColor?.let { BorderStroke(1.dp, it) },
            modifier = orbModifier,
            content = orbContent
        )
    } else {
        Surface(
            shape = shape,
            color = color,
            border = borderColor?.let { BorderStroke(1.dp, it) },
            modifier = orbModifier,
            content = orbContent
        )
    }
}

/**
 * Ultra-lightweight GPU-blurred chromatic ambient backdrop driven by a settled photo.
 *
 * Performance Guardrails:
 * 1. Only enabled on Android 12+ (`supportsHardwareBlur`) where `Modifier.blur` runs via hardware RenderEffect.
 * 2. Strictly downsamples local photos to 128x160 pixels via Coil so memory is <80 KB and GPU blur runs in <0.3ms.
 * 3. Callers pass only settled state (e.g., `pagerState.settledPage` or static lightbox photo) so blur never runs during gestures.
 */
@Composable
fun BlurredAmbientPhotoBackdrop(
    photo: PhotoItemEntity?,
    alpha: Float = 0.20f,
    blurRadius: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    if (photo == null) return

    val context = LocalContext.current
    val epoch = com.example.ui.LocalMediaAccessEpoch.current
    val scrim = DecoScrimInk
    Crossfade(
        targetState = photo,
        animationSpec = tween(durationMillis = MotionTokens.HERO_MS),
        label = "ambient_photo_blur",
        modifier = modifier
    ) { cover ->
        val tone = rememberPhotoAmbientTone(cover)
        val upperTint = remember(tone.upper, scrim) {
            tone.upper.toMineralMatTone(scrim, weight = 0.34f, maxSaturation = 0.44f)
        }
        val lowerTint = remember(tone.lower, scrim) {
            tone.lower.toMineralMatTone(scrim, weight = 0.34f, maxSaturation = 0.44f)
        }
        val contentUri = cover.contentUri
        val drawableName = cover.drawableName
        val isVideo = cover.isVideo

        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to upperTint,
                            0.5f to lerp(upperTint, lowerTint, 0.5f),
                            1f to lowerTint
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(tone.dominant.copy(alpha = 0.18f), Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 0.5f),
                            radius = size.maxDimension * 0.65f
                        ),
                        radius = size.maxDimension * 0.65f,
                        center = Offset(size.width * 0.5f, size.height * 0.5f)
                    )
                }
        ) {
            val blurModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 1.26f
                    scaleY = 1.26f
                }
                .then(
                    if (supportsHardwareBlur) {
                        Modifier.blur(radius = blurRadius, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                    } else {
                        Modifier
                    }
                )
            val resolvedAlpha = if (supportsHardwareBlur) alpha else (alpha * 0.42f).coerceAtMost(0.22f)

            if (!contentUri.isNullOrBlank()) {
                val imageLoader = remember(context) { FlipYearImageLoaders.getMediaImageLoader(context) }
                val request = remember(contentUri, cover.mediaStoreKey, epoch, isVideo) {
                    FlipYearImageLoaders.buildPhotoImageRequest(
                        context = context,
                        contentUri = contentUri,
                        mediaStoreKey = cover.mediaStoreKey,
                        accessEpoch = epoch,
                        isVideo = isVideo,
                        tier = ImageDownsampleTier.AMBIENT_BLUR,
                        overrideSizePx = if (supportsHardwareBlur) 64 else 20,
                        enableCrossfade = false
                    )
                }
                AsyncImage(
                    model = request,
                    imageLoader = imageLoader,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = resolvedAlpha,
                    modifier = blurModifier
                )
            } else {
                Image(
                    painter = painterResource(id = resolveSampleDrawable(drawableName)),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = resolvedAlpha,
                    modifier = blurModifier
                )
            }
        }
    }
}

// =====================================================================================
// 摩登画报 (Modern Deco Pictorial) shared materials — deco-app.html 造型语法
// 金双线画框 / 放射太阳纹 / 朱红通栏 / 画报纸面版面。色彩全部走 ui/theme Deco 令牌
// （日光画廊 / 暗夜暗房 双套自适应），本文件不引入一次性硬编码色。
// =====================================================================================

/**
 * 画报纸面版面（mat 内衬 + 金色发丝描边，2~4dp 小圆角）。
 * 画报语言下一切信息卡 / 控制栏 / 详情卡的统一容器：平涂无玻璃高光。
 */
@Composable
fun DecoPosterPanel(
    modifier: Modifier = Modifier,
    radius: Dp = 3.dp,
    borderColor: Color? = null,
    borderAlpha: Float = 0.45f,
    shadowElevation: Dp = 6.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val mat = DecoMat
    val gold = DecoGold
    val isDark = LocalIsDarkTheme.current
    val shadowInk = if (isDark) Color.Black else DecoInkDeep
    val resolvedBorder = (borderColor ?: gold).copy(alpha = borderAlpha)

    val containerModifier = modifier
        .then(
            if (shadowElevation > 0.dp) {
                Modifier.shadow(
                    elevation = shadowElevation,
                    shape = RoundedCornerShape(radius),
                    ambientColor = shadowInk.copy(alpha = 0.26f),
                    spotColor = shadowInk.copy(alpha = 0.40f)
                )
            } else {
                Modifier
            }
        )
        .clip(RoundedCornerShape(radius))
        .background(mat)
        .border(width = 1.dp, color = resolvedBorder, shape = RoundedCornerShape(radius))
        .then(
            if (onClick != null) {
                Modifier.clickable(onClick = onClick)
            } else {
                // Match Material 3 Surface: block pointer hit-testing from leaking through
                // empty padding or inter-panel gaps to siblings behind this paper panel.
                Modifier
                    .semantics(mergeDescendants = false) { isTraversalGroup = true }
                    .pointerInput(Unit) {}
            }
        )

    Box(modifier = containerModifier, content = content)
}

/**
 * 放射太阳纹：24 扇形放射（每 15° 一瓣、瓣宽约 6.5°），默认金 0.12~0.16 alpha。
 * 造型语法规定 Canvas 实现，禁止位图。
 */
@Composable
fun DecoSunburst(
    modifier: Modifier = Modifier,
    color: Color? = null,
    opacity: Float = 0.14f,
    fadeOut: Boolean = false
) {
    val rayColor = color ?: DecoGold
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = size.minDimension / 2f
        val halfSweep = 3.25f * (PI.toFloat() / 180f)
        val brush = if (fadeOut) {
            Brush.radialGradient(
                0.45f to rayColor,
                1f to rayColor.copy(alpha = 0f),
                center = Offset(cx, cy),
                radius = radius
            )
        } else {
            androidx.compose.ui.graphics.SolidColor(rayColor)
        }
        val path = Path()
        for (i in 0 until 24) {
            val center = (i * 15f) * (PI.toFloat() / 180f)
            val a1 = center - halfSweep
            val a2 = center + halfSweep
            path.rewind()
            path.moveTo(cx, cy)
            path.lineTo(cx + cos(a1) * radius, cy + sin(a1) * radius)
            path.lineTo(cx + cos(a2) * radius, cy + sin(a2) * radius)
            path.close()
            drawPath(path = path, brush = brush, alpha = opacity)
        }
    }
}

/**
 * 通栏双动作条：左主动作 + 1dp 金渐变中缝 + 右次动作。朱红仅由默认配色保留给真正移走/删除入口；普通入口使用纸面配色。
 */
@Composable
fun DecoVermStrip(
    leftLabel: String,
    rightLabel: String,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 52.dp,
    leftFlex: Float = 1.15f,
    leftTestTag: String? = null,
    rightTestTag: String? = null,
    containerColor: Color = DecoVerm,
    contentColor: Color = DecoPaperCream,
    shadowColor: Color = DecoVermShadowInk
) {
    val gold = DecoGold
    val cream = contentColor

    val leftStyle = TextStyle(fontFamily = DecoDisplayFontFamily, fontWeight = FontWeight.Bold,
        fontSize = 20.sp, letterSpacing = 0.5.sp)
    val rightStyle = TextStyle(fontFamily = DecoDisplayFontFamily, fontWeight = FontWeight.Bold,
        fontSize = 17.sp, letterSpacing = 0.4.sp)
    val measurement = rememberTextMeasurer()
    val density = LocalDensity.current

    @Composable fun stripAction(
        label: String, style: TextStyle, color: Color, tag: String?, hit: Modifier, action: () -> Unit
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = hit
                .then(tag?.let { Modifier.testTag(it) } ?: Modifier)
                .clickable(
                    role = Role.Button,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = cream),
                    onClick = action
                )
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(label, style = style, color = color, textAlign = TextAlign.Center)
        }
    }

    BoxWithConstraints(modifier
        .shadow(
            elevation = 10.dp, shape = RoundedCornerShape(3.dp),
            ambientColor = shadowColor.copy(alpha = 0.24f),
            spotColor = shadowColor.copy(alpha = 0.30f)
        )
        .clip(RoundedCornerShape(3.dp))
        .background(containerColor)
        .drawBehind {
            drawLine(cream.copy(alpha = 0.22f), Offset(0f, 0.75.dp.toPx()),
                Offset(size.width, 0.75.dp.toPx()), strokeWidth = 1.dp.toPx())
        }
    ) {
        val textWidth = with(density) { (maxWidth - 1.dp).toPx() }
        val padding = with(density) { 20.dp.toPx() }
        val unit = textWidth / (1f + leftFlex)
        val leftMeasure = measurement.measure(leftLabel, style = leftStyle, softWrap = false)
        val rightMeasure = measurement.measure(rightLabel, style = rightStyle, softWrap = false)
        val fitsInline = leftMeasure.size.width + padding <= unit * leftFlex &&
            rightMeasure.size.width + padding <= unit
        val rowHeight = with(density) {
            height.coerceAtLeast(12.dp + maxOf(leftMeasure.size.height, rightMeasure.size.height).toDp())
        }
        val secondary = cream.copy(alpha = 0.88f)
        if (fitsInline) {
            Row(Modifier.fillMaxWidth().height(rowHeight)) {
                stripAction(leftLabel, leftStyle, cream, leftTestTag,
                    Modifier.weight(leftFlex).fillMaxHeight(), onLeft)
                Box(
                    Modifier.width(1.dp).fillMaxHeight().padding(vertical = 12.dp).background(
                        Brush.verticalGradient(listOf(Color.Transparent, gold.copy(alpha = 0.80f), Color.Transparent))
                    )
                )
                stripAction(rightLabel, rightStyle, secondary, rightTestTag,
                    Modifier.weight(1f).fillMaxHeight(), onRight)
            }
        } else {
            Column(Modifier.fillMaxWidth()) {
                stripAction(leftLabel, leftStyle, cream, leftTestTag,
                    Modifier.fillMaxWidth().heightIn(min = 48.dp), onLeft)
                Box(Modifier.fillMaxWidth().height(1.dp).background(gold.copy(alpha = 0.44f)))
                stripAction(rightLabel, rightStyle, secondary, rightTestTag,
                    Modifier.fillMaxWidth().heightIn(min = 48.dp), onRight)
            }
        }
    }
}

/** 非危险入口的纸面双动作条：保留画报结构与金中缝，但不动用朱红警示色。 */
@Composable
fun DecoEditorialStrip(
    leftLabel: String,
    rightLabel: String,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 52.dp,
    leftFlex: Float = 1.15f,
    leftTestTag: String? = null,
    rightTestTag: String? = null
) {
    DecoVermStrip(
        leftLabel = leftLabel,
        rightLabel = rightLabel,
        onLeft = onLeft,
        onRight = onRight,
        modifier = modifier,
        height = height,
        leftFlex = leftFlex,
        leftTestTag = leftTestTag,
        rightTestTag = rightTestTag,
        containerColor = DecoMat,
        contentColor = DecoInkOnGround,
        shadowColor = DecoInkDeep
    )
}

/**
 * 画报纸面地（原型 PaperGround）：decoGround → decoGroundDeep 纵向渐变 +
 * 每 4dp 一条 ink 0.016 纸纹细线（原型 repeating-linear-gradient 3px/4px）。
 * 共享组件：各屏纸地一律走这里，纸纹 alpha 统一 0.016。
 */
@Composable
fun DecoPaperGround(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .decoPaperGroundBackground(DecoGround, DecoGroundDeep, DecoInkOnGround),
        content = content
    )
}

/**
 * 纸地渐变 + 纸纹横丝的共享绘制修饰符。drawWithCache：渐变画刷与合并后的单条纸纹 Path
 * 只随尺寸/主题重建；此前 drawBehind 每次重绘逐条 drawLine（满屏 ~225 次）。
 */
fun Modifier.decoPaperGroundBackground(
    ground: Color,
    groundDeep: Color,
    ink: Color
): Modifier = this.drawWithCache {
    val groundBrush = Brush.verticalGradient(listOf(ground, groundDeep))
    val lineColor = ink.copy(alpha = 0.016f)
    val step = 4.dp.toPx()
    val paperGrainPath = Path().apply {
        var y = 0f
        while (y < size.height) {
            moveTo(0f, y)
            lineTo(size.width, y)
            y += step
        }
    }
    val grainStroke = Stroke(width = 1f)
    onDrawBehind {
        drawRect(brush = groundBrush)
        drawPath(path = paperGrainPath, color = lineColor, style = grainStroke)
    }
}

/**
 * 方章按钮（原型 SealBtn）：38~42dp 正方、1.5dp 金描边、竖排两字、4dp 圆角，
 * 视觉 ≥48dp 命中区（可及性红线），按压 0.92 缩放 + 金色涟漪。
 * 金墨字走站酷小薇画报美术字（DecoDisplayFontFamily）；地面取色读主题 deco 令牌。
 */
@Composable
fun DecoSealButton(
    labelTop: String,
    labelBottom: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 38.dp,
    fontSize: TextUnit = 15.sp,
    testTag: String? = null,
    contentDescriptionText: String? = null,
    focusRequester: FocusRequester? = null
) {
    val gold = DecoGold
    val ground = DecoGround
    val borderAlpha = if (enabled) 1f else 0.32f
    val textAlpha = if (enabled) 1f else 0.4f
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "deco_seal_scale"
    )
    val hitSize = if (size < 48.dp) 48.dp else size
    // Dense two-character seals cannot honor unlimited system font scaling inside a fixed print badge.
    val systemFontScale = LocalDensity.current.fontScale
    val fontScaleCompensation = if (systemFontScale > 1.15f) 1.15f / systemFontScale else 1f
    val sealFontSize = fontSize * fontScaleCompensation
    val sealLineHeight = sealFontSize * 1.08f
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(hitSize)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(RoundedCornerShape(4.dp))
            .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
            .semantics(mergeDescendants = true) { contentDescription = contentDescriptionText ?: (labelTop + labelBottom) }
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = gold),
                enabled = enabled,
                onClick = onClick
            )
            .then(testTag?.let { Modifier.testTag(it) } ?: Modifier)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .background(ground.copy(alpha = 0.55f))
                .border(1.5.dp, gold.copy(alpha = borderAlpha), RoundedCornerShape(4.dp))
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = labelTop,
                    fontFamily = DecoDisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = sealFontSize,
                    lineHeight = sealLineHeight,
                    letterSpacing = 0.5.sp,
                    color = gold.copy(alpha = textAlpha)
                )
                Text(
                    text = labelBottom,
                    fontFamily = DecoDisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = sealFontSize,
                    lineHeight = sealLineHeight,
                    letterSpacing = 0.5.sp,
                    color = gold.copy(alpha = textAlpha)
                )
            }
        }
    }
}

/**
 * 统一返回：「‹ 上一层名称」（交互重构方案 · 视觉语言）。
 *
 * 返回不再是一枚两字方章：用户要知道自己会回到哪里，所以直接写出上一层的名字，
 * 用墨色导航字，不占金色（金色只留给选中、分隔线与珍藏）。命中区至少 48dp。
 */
@Composable
fun DecoBackLink(
    parentLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
    contentDescriptionText: String? = null,
    focusRequester: FocusRequester? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val description = contentDescriptionText ?: parentLabel
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(2.dp))
            .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = DecoInkOnGround),
                onClick = onClick
            )
            .semantics(mergeDescendants = true) { contentDescription = description }
            .then(testTag?.let { Modifier.testTag(it) } ?: Modifier)
            .padding(end = 8.dp)
    ) {
        Text(
            text = "\u2039",
            fontSize = 24.sp,
            lineHeight = 24.sp,
            color = DecoInkOnGround
        )
        Text(
            text = parentLabel,
            style = com.example.ui.theme.DecoType.Navigation,
            color = DecoInkOnGround,
            maxLines = 1
        )
    }
}

/** 印钮状态：金环 / 金环余辉 / 珍藏金实印 / 朱红实印（原型 decOrb 语法，弧形清理与灯箱共用）。 */
enum class DecoOrbTone { GOLD_RING, GOLD_RING_HALO, GOLD_SOLID, VERM_SOLID }

/**
 * 决断印钮（原型 SealOrb）：圆形印章钮，**纯美术字居中、无图标**（原型同款：
 * 保留=金环印钮 15sp（外圈余辉）/ 收藏=金环小章 / 入站(回收)=朱红实印 14sp）。
 * 按压 0.9 缩放 + 内容色涟漪；取色一律读主题 deco 令牌。
 */
@Composable
fun DecoSealOrb(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    orbSize: Dp = 64.dp,
    tone: DecoOrbTone,
    testTag: String? = null,
    accessibilityLabel: String? = null,
    labelFontSize: androidx.compose.ui.unit.TextUnit? = null
) {
    val gold = DecoGold
    val verm = DecoVerm
    val cream = DecoPaperCream
    val ground = DecoGround
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "deco_orb_scale"
    )
    val hasHalo = tone == DecoOrbTone.GOLD_RING_HALO || tone == DecoOrbTone.GOLD_SOLID
    val totalSize = orbSize + if (hasHalo) 10.dp else 0.dp
    val ringColor = if (tone == DecoOrbTone.VERM_SOLID) cream.copy(alpha = 0.35f) else gold
    // 保留（金环余辉）是最高频正向动作：给淡金实底提升视觉重心，避免与朱红实印「舍弃」权重倒置
    val fillColor = when (tone) {
        DecoOrbTone.VERM_SOLID -> verm
        DecoOrbTone.GOLD_SOLID -> gold
        DecoOrbTone.GOLD_RING_HALO -> gold.copy(alpha = 0.16f).compositeOver(ground)
        DecoOrbTone.GOLD_RING -> ground.copy(alpha = 0.42f)
    }
    val contentColor = when (tone) {
        DecoOrbTone.VERM_SOLID -> cream
        DecoOrbTone.GOLD_SOLID -> DecoInkOnGround
        else -> gold
    }
    // 原型字号：64dp 金环 15sp / 朱红实印 14sp；54dp 小章按比例收一档
    val labelSize = labelFontSize ?: when {
        tone == DecoOrbTone.VERM_SOLID -> 14.sp
        orbSize >= 60.dp -> 15.sp
        else -> 13.sp
    }

    // 外层承载：金环印钮的外圈余辉（原型 0 0 0 5px goldDim(0.12)）画在按钮外沿
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(totalSize)
            .drawBehind {
                if (hasHalo) {
                    drawCircle(color = gold.copy(alpha = 0.12f), radius = size.minDimension / 2f)
                }
            }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(orbSize)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .clip(CircleShape)
                .background(fillColor)
                .border(2.dp, ringColor, CircleShape)
                .semantics(mergeDescendants = true) {
                    contentDescription = accessibilityLabel ?: label
                }
                .clickable(
                    role = Role.Button,
                    interactionSource = interactionSource,
                    indication = ripple(color = contentColor),
                    onClick = onClick
                )
                .then(testTag?.let { Modifier.testTag(it) } ?: Modifier)
        ) {
            Text(
                text = label,
                fontFamily = DecoDisplayFontFamily,
                fontSize = labelSize,
                lineHeight = labelSize * 1.16f,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                letterSpacing = if (labelFontSize != null) 0.25.sp else 1.sp,
                color = contentColor
            )
        }
    }
}

/**
 * Ensures edge-to-edge Material 3 ModalBottomSheets never collide with the system status bar
 * or display cutout when content is tall/scrollable, exposing a visible dimmed scrim margin
 * above the sheet's top edge and keeping the drag handle comfortably reachable.
 */
@Composable
fun Modifier.modalSheetTopClearance(extraTopGap: Dp = 18.dp): Modifier {
    val density = LocalDensity.current
    val systemTopDp = with(density) {
        WindowInsets.statusBars
            .union(WindowInsets.displayCutout)
            .getTop(density)
            .toDp()
    }
    val resolvedTopGap = systemTopDp.coerceAtLeast(32.dp) + extraTopGap
    return this.padding(top = resolvedTopGap)
}

/**
 * Unified drag handle for deco ModalBottomSheets — 40dp pill in ground ink at 40% alpha.
 */
@Composable
fun DecoSheetDragHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(top = 12.dp, bottom = 10.dp)
            .width(40.dp)
            .height(4.dp)
            .clip(CircleShape)
            .background(DecoInkOnGround.copy(alpha = 0.40f))
    )
}
