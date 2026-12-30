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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
     * the photograph's upper/lower tones, fine rag-paper grain, Art Deco registration corner ticks,
     * and optional head/foot editorial margin typography + 3-chip pigment swatches.
     */
    EDITORIAL_PASSE_PARTOUT,

    /**
     * Soft Lithograph Darkroom Mist for fullscreen inspection & panoramas: low-saturation mineral
     * gradient, whisper-soft veiled atmospheric radiance, film grain, and darkroom vignette.
     */
    DARKROOM_MIST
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
 *   optional head `PLATE · YYYY` eyebrow and foot 3-chip pigment swatches).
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
        val widthPx = constraints.maxWidth
        val heightPx = constraints.maxHeight
        val containerAspect = if (widthPx > 0 && heightPx > 0) widthPx.toFloat() / heightPx.toFloat() else 0.75f
        val photoAspect = if (photo.widthPx > 0 && photo.heightPx > 0) {
            photo.widthPx.toFloat() / photo.heightPx.toFloat()
        } else {
            null
        }
        if (!alwaysRender && photoAspect != null && abs(photoAspect - containerAspect) < 0.015f) {
            return@BoxWithConstraints
        }

        val animSpec = tween<Color>(durationMillis = if (reducedMotion) 0 else 280)

        when (style) {
            PhotoMatStyle.EDITORIAL_PASSE_PARTOUT -> {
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

                // Layer 1 & 2: Mineral-dyed cotton paper wash + fine archival paper grain + Art Deco corner ticks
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
                            val inset = 10.dp.toPx()
                            val arm = 10.dp.toPx()
                            val stroke = 0.85.dp.toPx()
                            val dotRadius = 1.25.dp.toPx()

                            onDrawBehind {
                                drawRect(brush = verticalWash)
                                drawCircle(
                                    brush = centerHalo,
                                    radius = size.maxDimension * 0.62f,
                                    center = Offset(size.width * 0.5f, size.height * 0.5f)
                                )
                                // Fine cotton-paper grain specks
                                ArchivalPaperGrain.forEach { speck ->
                                    drawCircle(
                                        color = if (speck.isLight) lightSpeckColor else darkSpeckColor,
                                        radius = speck.radiusDp.dp.toPx(),
                                        center = Offset(size.width * speck.xFraction, size.height * speck.yFraction)
                                    )
                                }
                                drawRect(brush = perimeterVignette)

                                // Art Deco hairline registration brackets at all 4 mat corners
                                if (size.width > inset * 4f && size.height > inset * 4f) {
                                    // Top-left
                                    drawLine(cornerColor, Offset(inset, inset), Offset(inset + arm, inset), stroke)
                                    drawLine(cornerColor, Offset(inset, inset), Offset(inset, inset + arm), stroke)
                                    // Top-right
                                    drawLine(cornerColor, Offset(size.width - inset, inset), Offset(size.width - inset - arm, inset), stroke)
                                    drawLine(cornerColor, Offset(size.width - inset, inset), Offset(size.width - inset, inset + arm), stroke)
                                    // Bottom-left
                                    drawLine(cornerColor, Offset(inset, size.height - inset), Offset(inset + arm, size.height - inset), stroke)
                                    drawLine(cornerColor, Offset(inset, size.height - inset), Offset(inset, size.height - inset - arm), stroke)
                                    // Bottom-right
                                    drawLine(cornerColor, Offset(size.width - inset, size.height - inset), Offset(size.width - inset - arm, size.height - inset), stroke)
                                    drawLine(cornerColor, Offset(size.width - inset, size.height - inset), Offset(size.width - inset, size.height - inset - arm), stroke)
                                    // Subtle corner registration dots
                                    val dotOffset = inset + 3.5.dp.toPx()
                                    drawCircle(cornerColor, dotRadius, Offset(dotOffset, dotOffset))
                                    drawCircle(cornerColor, dotRadius, Offset(size.width - dotOffset, dotOffset))
                                    drawCircle(cornerColor, dotRadius, Offset(dotOffset, size.height - dotOffset))
                                    drawCircle(cornerColor, dotRadius, Offset(size.width - dotOffset, size.height - dotOffset))
                                }
                            }
                        }
                )

                // Layer 3: Editorial Head Margin (天头 PLATE · YYYY) & Foot Margin (地脚 3-Chip Palette)
                // Only rendered when vertical letterbox headroom exists; sits behind the foreground photo.
                val hasVerticalHeadroom = showEditorialMargins &&
                    maxHeight >= 320.dp &&
                    containerAspect < 0.88f &&
                    (photoAspect == null || photoAspect > containerAspect * 1.15f)

                if (hasVerticalHeadroom) {
                    if (photo.year > 0) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 14.dp)
                                .then(if (testTag != null) Modifier.testTag("photo_mat_head_margin") else Modifier)
                        ) {
                            DecoSunburst(
                                modifier = Modifier.size(width = 112.dp, height = 56.dp),
                                opacity = if (isDark) 0.08f else 0.09f,
                                fadeOut = true
                            )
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

                    if (tone.chips.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 18.dp)
                                .then(if (testTag != null) Modifier.testTag("photo_mat_foot_palette") else Modifier)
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
