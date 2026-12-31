package com.example.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoThemeScrim
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalMotion
import kotlin.math.abs

internal enum class PhotoMatStyle {
    /**
     * Archival Tinted Passe-Partout for editorial cards: mineral-dyed cotton paper derived from
     * the photograph's upper/lower tones, fine rag-paper grain, dynamically bounded Art Deco
     * corner registration ticks, and headroom-aware head/foot editorial margins.
     */
    EDITORIAL_PASSE_PARTOUT,

    /**
     * Soft Lithograph Darkroom Mist for fullscreen inspection & panoramas: low-saturation mineral
     * gradient, whisper-soft veiled atmospheric radiance, film grain, and darkroom vignette.
     */
    DARKROOM_MIST
}

/**
 * Exact, collision-free geometry plan for every ornament inside [PhotoMatStyle.EDITORIAL_PASSE_PARTOUT].
 * Guarantees every corner tick, sunburst, eyebrow rule, and palette chip stays strictly inside
 * the exposed mat margin with generous breathing space away from the photo edge.
 */
@Immutable
internal data class PhotoMatLayout(
    val marginTopBottomDp: Float,
    val marginLeftRightDp: Float,
    val showCorners: Boolean,
    val cornerInsetDp: Float,
    val cornerArmHorizontalDp: Float,
    val cornerArmVerticalDp: Float,
    val showHeadLabel: Boolean,
    val showHeadSunburst: Boolean,
    val sunburstHeightDp: Float,
    val showFootPalette: Boolean,
    val showSideHairlines: Boolean
)

internal fun computePhotoMatLayout(
    containerWidthDp: Float,
    containerHeightDp: Float,
    photoAspect: Float?,
    showEditorialMargins: Boolean
): PhotoMatLayout {
    if (containerWidthDp <= 0f || containerHeightDp <= 0f || photoAspect == null || photoAspect <= 0f) {
        return PhotoMatLayout(
            marginTopBottomDp = 0f,
            marginLeftRightDp = 0f,
            showCorners = false,
            cornerInsetDp = 0f,
            cornerArmHorizontalDp = 0f,
            cornerArmVerticalDp = 0f,
            showHeadLabel = false,
            showHeadSunburst = false,
            sunburstHeightDp = 0f,
            showFootPalette = false,
            showSideHairlines = false
        )
    }

    val containerAspect = containerWidthDp / containerHeightDp
    val marginTopBottomDp: Float
    val marginLeftRightDp: Float
    if (photoAspect > containerAspect) {
        val renderedHeightDp = containerWidthDp / photoAspect
        marginTopBottomDp = ((containerHeightDp - renderedHeightDp) / 2f).coerceAtLeast(0f)
        marginLeftRightDp = 0f
    } else {
        val renderedWidthDp = containerHeightDp * photoAspect
        marginTopBottomDp = 0f
        marginLeftRightDp = ((containerWidthDp - renderedWidthDp) / 2f).coerceAtLeast(0f)
    }

    // Corner registration ticks require at least 26dp of clear exposed margin along either axis
    // (9dp inset + >=9dp arm + >=8dp breathing gap before the photograph edge).
    val cornerInsetDp = 9f
    val clearanceGapDp = 8f
    val maxArmDp = 10f
    val minCornerMarginDp = 26f
    val hasVerticalCornerRoom = marginTopBottomDp >= minCornerMarginDp && containerWidthDp >= 96f
    val hasHorizontalCornerRoom = marginLeftRightDp >= minCornerMarginDp && containerHeightDp >= 96f
    val showCorners = hasVerticalCornerRoom || hasHorizontalCornerRoom
    val cornerArmVerticalDp = when {
        hasVerticalCornerRoom -> (marginTopBottomDp - cornerInsetDp - clearanceGapDp).coerceIn(6f, maxArmDp)
        hasHorizontalCornerRoom -> maxArmDp
        else -> 0f
    }
    val cornerArmHorizontalDp = when {
        hasHorizontalCornerRoom -> (marginLeftRightDp - cornerInsetDp - clearanceGapDp).coerceIn(6f, maxArmDp)
        hasVerticalCornerRoom -> maxArmDp
        else -> 0f
    }

    // Editorial Head & Foot margins:
    // - < 40dp: clean mineral cotton paper only (prevents cramped/clipped typography on 3:4 portraits)
    // - 40dp..75dp: centered single-line `PLATE · YYYY` & 3-chip palette mark, NO sunburst
    // - >= 76dp: full dynamically scaled DecoSunburst + `PLATE · YYYY` + 3-chip palette mark
    val allowMargins = showEditorialMargins && containerWidthDp >= 180f
    val showHeadLabel = allowMargins && marginTopBottomDp >= 40f
    val showHeadSunburst = allowMargins && marginTopBottomDp >= 76f
    val sunburstHeightDp = if (showHeadSunburst) {
        (marginTopBottomDp - 24f).coerceIn(36f, 52f)
    } else {
        0f
    }
    val showFootPalette = allowMargins && marginTopBottomDp >= 40f

    // Delicate vertical side hairlines only for narrow tall pillarboxed images (e.g. 9:20 / 9:21)
    val showSideHairlines = marginLeftRightDp >= 32f && containerHeightDp >= 180f

    return PhotoMatLayout(
        marginTopBottomDp = marginTopBottomDp,
        marginLeftRightDp = marginLeftRightDp,
        showCorners = showCorners,
        cornerInsetDp = cornerInsetDp,
        cornerArmHorizontalDp = cornerArmHorizontalDp,
        cornerArmVerticalDp = cornerArmVerticalDp,
        showHeadLabel = showHeadLabel,
        showHeadSunburst = showHeadSunburst,
        sunburstHeightDp = sunburstHeightDp,
        showFootPalette = showFootPalette,
        showSideHairlines = showSideHairlines
    )
}

private data class PaperGrainSpec(
    val xFraction: Float,
    val yFraction: Float,
    val radiusDp: Float,
    val isLight: Boolean
)

/** Deterministic lightweight archival paper grain (precomputed once, zero per-frame allocs). */
private val ArchivalPaperGrain: List<PaperGrainSpec> = List(140) { index ->
    var seed = (index + 1) * 747796405L + 2891336453L
    seed = ((seed ushr ((seed ushr 28) + 4).toInt()) xor seed) * 277803737L
    val h1 = (seed xor (seed ushr 22)).toInt() and 0xFFFF
    val h2 = ((seed * 31L) xor (seed ushr 17)).toInt() and 0xFFFF
    PaperGrainSpec(
        xFraction = h1 / 65535f,
        yFraction = h2 / 65535f,
        radiusDp = 0.55f + (index % 3) * 0.28f,
        isLight = index % 2 == 0
    )
}

/**
 * Fills a letterboxed frame's unused aspect ratio in the app's Modern Art Deco Pictorial language:
 * - Card frames use [PhotoMatStyle.EDITORIAL_PASSE_PARTOUT] (tinted mineral cotton paper + grain +
 *   headroom-aware corner ticks, head `PLATE · YYYY` eyebrow, and foot 3-chip pigment swatches).
 * - Fullscreen darkroom frames use [PhotoMatStyle.DARKROOM_MIST] (silky lithograph color mist).
 */
@Composable
internal fun PhotoMat(
    photo: PhotoItemEntity,
    modifier: Modifier = Modifier,
    testTag: String? = null,
    style: PhotoMatStyle = PhotoMatStyle.EDITORIAL_PASSE_PARTOUT,
    showEditorialMargins: Boolean = false,
    alwaysRender: Boolean = false
) {
    val scrim = DecoThemeScrim
    val groundDeep = DecoGroundDeep
    val cardMat = DecoMat
    val gold = DecoGold
    val isDark = LocalIsDarkTheme.current
    val reducedMotion = LocalMotion.current.reduced
    val tone = rememberPhotoAmbientTone(photo)

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .then(if (testTag == null) Modifier else Modifier.testTag(testTag))
    ) {
        val containerWidthDp = maxWidth.value
        val containerHeightDp = maxHeight.value
        val containerAspect = if (containerWidthDp > 0f && containerHeightDp > 0f) {
            containerWidthDp / containerHeightDp
        } else {
            0.75f
        }
        val fallbackAspect = if (photo.widthPx > 0 && photo.heightPx > 0) {
            photo.widthPx.toFloat() / photo.heightPx.toFloat()
        } else {
            null
        }
        val effectivePhotoAspect = tone.displayAspect ?: fallbackAspect
        if (!alwaysRender && effectivePhotoAspect != null && abs(effectivePhotoAspect - containerAspect) < 0.015f) {
            return@BoxWithConstraints
        }

        val animSpec = tween<Color>(durationMillis = if (reducedMotion) 0 else 280)

        when (style) {
            PhotoMatStyle.EDITORIAL_PASSE_PARTOUT -> {
                val layout = remember(containerWidthDp, containerHeightDp, effectivePhotoAspect, showEditorialMargins) {
                    computePhotoMatLayout(
                        containerWidthDp = containerWidthDp,
                        containerHeightDp = containerHeightDp,
                        photoAspect = effectivePhotoAspect,
                        showEditorialMargins = showEditorialMargins
                    )
                }
                val basePaper = if (isDark) groundDeep else cardMat
                val tintWeight = if (isDark) 0.36f else 0.20f
                val maxSat = if (isDark) 0.38f else 0.30f

                val upperPaper by animateColorAsState(
                    targetValue = remember(tone.upper, basePaper, tintWeight, maxSat) {
                        tone.upper.toMineralMatTone(basePaper, weight = tintWeight, maxSaturation = maxSat)
                    },
                    animationSpec = animSpec,
                    label = "passe_partout_upper"
                )
                val lowerPaper by animateColorAsState(
                    targetValue = remember(tone.lower, basePaper, tintWeight, maxSat) {
                        tone.lower.toMineralMatTone(basePaper, weight = tintWeight, maxSaturation = maxSat)
                    },
                    animationSpec = animSpec,
                    label = "passe_partout_lower"
                )
                val coreGlow by animateColorAsState(
                    targetValue = remember(tone.dominant, basePaper, maxSat) {
                        tone.dominant.toMineralMatTone(basePaper, weight = 0.52f, maxSaturation = maxSat)
                    },
                    animationSpec = animSpec,
                    label = "passe_partout_glow"
                )

                // Layer 1 & 2: Mineral-dyed cotton paper wash + fine archival paper grain +
                // mathematically clearance-checked Art Deco corner ticks / side hairlines
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val verticalWash = Brush.verticalGradient(
                                0f to upperPaper,
                                0.5f to lerp(upperPaper, lowerPaper, 0.5f),
                                1f to lowerPaper
                            )
                            val centerHalo = Brush.radialGradient(
                                colors = listOf(
                                    coreGlow.copy(alpha = if (isDark) 0.22f else 0.14f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.5f, size.height * 0.5f),
                                radius = size.maxDimension * 0.62f
                            )
                            val perimeterVignette = Brush.radialGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    scrim.copy(alpha = if (isDark) 0.24f else 0.06f)
                                ),
                                center = Offset(size.width * 0.5f, size.height * 0.5f),
                                radius = size.maxDimension * 0.78f
                            )
                            val lightSpeckColor = DecoPaperCream.copy(alpha = if (isDark) 0.028f else 0.16f)
                            val darkSpeckColor = scrim.copy(alpha = if (isDark) 0.075f else 0.032f)
                            val cornerColor = gold.copy(alpha = if (isDark) 0.34f else 0.42f)
                            val sideLineColor = gold.copy(alpha = if (isDark) 0.24f else 0.30f)
                            val inset = layout.cornerInsetDp.dp.toPx()
                            val armH = layout.cornerArmHorizontalDp.dp.toPx()
                            val armV = layout.cornerArmVerticalDp.dp.toPx()
                            val stroke = 0.85.dp.toPx()
                            val dotRadius = 1.2.dp.toPx()
                            val sideMarginPx = layout.marginLeftRightDp.dp.toPx()

                            onDrawBehind {
                                drawRect(brush = verticalWash)
                                drawCircle(
                                    brush = centerHalo,
                                    radius = size.maxDimension * 0.62f,
                                    center = Offset(size.width * 0.5f, size.height * 0.5f)
                                )
                                ArchivalPaperGrain.forEach { speck ->
                                    drawCircle(
                                        color = if (speck.isLight) lightSpeckColor else darkSpeckColor,
                                        radius = speck.radiusDp.dp.toPx(),
                                        center = Offset(size.width * speck.xFraction, size.height * speck.yFraction)
                                    )
                                }
                                drawRect(brush = perimeterVignette)

                                if (layout.showCorners && armH > 0f && armV > 0f) {
                                    // Top-left
                                    drawLine(cornerColor, Offset(inset, inset), Offset(inset + armH, inset), stroke)
                                    drawLine(cornerColor, Offset(inset, inset), Offset(inset, inset + armV), stroke)
                                    // Top-right
                                    drawLine(cornerColor, Offset(size.width - inset, inset), Offset(size.width - inset - armH, inset), stroke)
                                    drawLine(cornerColor, Offset(size.width - inset, inset), Offset(size.width - inset, inset + armV), stroke)
                                    // Bottom-left
                                    drawLine(cornerColor, Offset(inset, size.height - inset), Offset(inset + armH, size.height - inset), stroke)
                                    drawLine(cornerColor, Offset(inset, size.height - inset), Offset(inset, size.height - inset - armV), stroke)
                                    // Bottom-right
                                    drawLine(cornerColor, Offset(size.width - inset, size.height - inset), Offset(size.width - inset - armH, size.height - inset), stroke)
                                    drawLine(cornerColor, Offset(size.width - inset, size.height - inset), Offset(size.width - inset, size.height - inset - armV), stroke)
                                    // Subtle corner registration dots safely inside the bracket angle
                                    val dotOffsetX = inset + (armH * 0.36f).coerceAtMost(3.5.dp.toPx())
                                    val dotOffsetY = inset + (armV * 0.36f).coerceAtMost(3.5.dp.toPx())
                                    drawCircle(cornerColor, dotRadius, Offset(dotOffsetX, dotOffsetY))
                                    drawCircle(cornerColor, dotRadius, Offset(size.width - dotOffsetX, dotOffsetY))
                                    drawCircle(cornerColor, dotRadius, Offset(dotOffsetX, size.height - dotOffsetY))
                                    drawCircle(cornerColor, dotRadius, Offset(size.width - dotOffsetX, size.height - dotOffsetY))
                                }

                                if (layout.showSideHairlines && sideMarginPx > 0f) {
                                    val leftX = sideMarginPx * 0.5f
                                    val rightX = size.width - sideMarginPx * 0.5f
                                    val lineTop = size.height * 0.36f
                                    val lineBottom = size.height * 0.64f
                                    drawLine(sideLineColor, Offset(leftX, lineTop), Offset(leftX, lineBottom), stroke)
                                    drawLine(sideLineColor, Offset(rightX, lineTop), Offset(rightX, lineBottom), stroke)
                                }
                            }
                        }
                )

                // Layer 3: Headroom-centered Editorial Head Margin (天头) & Foot Margin (地脚)
                // Strictly bounded to [0, marginTopBottomDp] and [H - marginTopBottomDp, H] so no
                // element can ever touch or be truncated by the photograph edge.
                if (layout.showHeadLabel && photo.year > 0) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(layout.marginTopBottomDp.dp)
                            .then(if (testTag != null) Modifier.testTag("photo_mat_head_margin") else Modifier)
                    ) {
                        if (layout.showHeadSunburst && layout.sunburstHeightDp > 0f) {
                            DecoSunburst(
                                modifier = Modifier
                                    .size(
                                        width = (layout.sunburstHeightDp * 2f).dp,
                                        height = layout.sunburstHeightDp.dp
                                    )
                                    .then(if (testTag != null) Modifier.testTag("photo_mat_head_sunburst") else Modifier),
                                opacity = if (isDark) 0.08f else 0.09f,
                                fadeOut = true
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                Modifier
                                    .width(16.dp)
                                    .height(0.75.dp)
                                    .background(gold.copy(alpha = 0.44f))
                            )
                            Text(
                                text = stringResource(R.string.photo_mat_plate_header, photo.year),
                                fontFamily = DecoDataFontFamily,
                                fontSize = 9.5.sp,
                                letterSpacing = 2.0.sp,
                                color = gold.copy(alpha = if (isDark) 0.66f else 0.78f),
                                maxLines = 1
                            )
                            Box(
                                Modifier
                                    .width(16.dp)
                                    .height(0.75.dp)
                                    .background(gold.copy(alpha = 0.44f))
                            )
                        }
                    }
                }

                if (layout.showFootPalette && tone.chips.isNotEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(layout.marginTopBottomDp.dp)
                            .then(if (testTag != null) Modifier.testTag("photo_mat_foot_palette") else Modifier)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                Modifier
                                    .width(18.dp)
                                    .height(0.75.dp)
                                    .background(gold.copy(alpha = 0.36f))
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                tone.chips.take(3).forEach { chip ->
                                    Box(
                                        Modifier
                                            .size(width = 15.dp, height = 6.5.dp)
                                            .clip(RoundedCornerShape(1.5.dp))
                                            .background(chip.copy(alpha = 0.88f))
                                            .border(0.5.dp, gold.copy(alpha = 0.42f), RoundedCornerShape(1.5.dp))
                                    )
                                }
                            }
                            Box(
                                Modifier
                                    .width(18.dp)
                                    .height(0.75.dp)
                                    .background(gold.copy(alpha = 0.36f))
                            )
                        }
                    }
                }
            }

            PhotoMatStyle.DARKROOM_MIST -> {
                val supportsRenderBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                val upperMist by animateColorAsState(
                    targetValue = remember(tone.upper, scrim) {
                        tone.upper.toMineralMatTone(scrim, weight = 0.34f, maxSaturation = 0.44f)
                    },
                    animationSpec = animSpec,
                    label = "darkroom_mist_upper"
                )
                val lowerMist by animateColorAsState(
                    targetValue = remember(tone.lower, scrim) {
                        tone.lower.toMineralMatTone(scrim, weight = 0.34f, maxSaturation = 0.44f)
                    },
                    animationSpec = animSpec,
                    label = "darkroom_mist_lower"
                )
                val mistCore by animateColorAsState(
                    targetValue = tone.dominant,
                    animationSpec = animSpec,
                    label = "darkroom_mist_core"
                )

                // Layer 1: Dual-zone mineral darkroom mist gradient
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to upperMist,
                            0.5f to lerp(upperMist, lowerMist, 0.5f),
                            1f to lowerMist
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(mistCore.copy(alpha = 0.18f), Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 0.5f),
                            radius = size.maxDimension * 0.65f
                        ),
                        radius = size.maxDimension * 0.65f,
                        center = Offset(size.width * 0.5f, size.height * 0.5f)
                    )
                }

                // Layer 2: Whisper-soft veiled atmospheric photo radiance (never distracting sharp shapes)
                val washModifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.26f
                        scaleY = 1.26f
                        alpha = if (supportsRenderBlur) 0.36f else 0.18f
                    }
                    .then(
                        if (supportsRenderBlur) {
                            Modifier.blur(radius = 44.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                        } else {
                            Modifier
                        }
                    )

                PhotoArtwork(
                    photo = photo,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    showVideoBadge = false,
                    showFormatBadge = false,
                    downsampleTier = ImageDownsampleTier.AMBIENT_BLUR,
                    targetSizePx = if (supportsRenderBlur) 64 else 20,
                    containerColor = Color.Transparent,
                    modifier = washModifier
                )

                // Layer 3: Sculpted darkroom vignette + subtle film grain
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val verticalVeil = Brush.verticalGradient(
                                0f to scrim.copy(alpha = 0.52f),
                                0.35f to scrim.copy(alpha = 0.34f),
                                0.65f to scrim.copy(alpha = 0.34f),
                                1f to scrim.copy(alpha = 0.54f)
                            )
                            val grainColor = DecoPaperCream.copy(alpha = 0.020f)
                            onDrawBehind {
                                drawRect(brush = verticalVeil)
                                ArchivalPaperGrain.forEach { speck ->
                                    if (speck.isLight) {
                                        drawCircle(
                                            color = grainColor,
                                            radius = speck.radiusDp.dp.toPx(),
                                            center = Offset(size.width * speck.xFraction, size.height * speck.yFraction)
                                        )
                                    }
                                }
                            }
                        }
                )
            }
        }
    }
}
