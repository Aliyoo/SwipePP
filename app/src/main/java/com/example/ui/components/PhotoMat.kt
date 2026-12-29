package com.example.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoThemeScrim
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalMotion
import kotlin.math.abs

/**
 * Fills a letterboxed frame's unused aspect ratio with a three-layer museum darkroom wash:
 * 1. Instant dual-zone extracted pigment gradient (upper/lower tones of the photo, zero load flash
 *    and silky harmony even on Android < 12).
 * 2. Softly blurred full-bleed photo continuation (64px GPU blur on Android 12+, 24px bilinear
 *    ambient glow on earlier APIs) with transparent container so no flat gray slab ever bleeds.
 * 3. Sculpted vertical-radial vignette veil that keeps the sharp foreground photograph crisp and
 *    luminous with unmistakable figure-ground separation.
 */
@Composable
internal fun PhotoMat(
    photo: PhotoItemEntity,
    modifier: Modifier = Modifier,
    testTag: String? = null,
    darkroom: Boolean = false,
    alwaysRender: Boolean = false
) {
    val scrim = DecoThemeScrim
    val groundDeep = DecoGroundDeep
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

        val supportsRenderBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val baseDark = if (darkroom || isDark) scrim else groundDeep
        val blendStrength = when {
            darkroom -> 0.42f
            isDark -> 0.46f
            else -> 0.38f
        }
        val animSpec = tween<Color>(durationMillis = if (reducedMotion) 0 else 280)
        val upperPigment by animateColorAsState(
            targetValue = remember(tone.upper, baseDark, blendStrength) {
                lerp(baseDark, tone.upper, blendStrength)
            },
            animationSpec = animSpec,
            label = "photo_mat_upper"
        )
        val lowerPigment by animateColorAsState(
            targetValue = remember(tone.lower, baseDark, blendStrength) {
                lerp(baseDark, tone.lower, blendStrength)
            },
            animationSpec = animSpec,
            label = "photo_mat_lower"
        )
        val coreGlow by animateColorAsState(
            targetValue = tone.dominant,
            animationSpec = animSpec,
            label = "photo_mat_core"
        )

        // Layer 1: Instant dual-zone extracted pigment gradient
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    0f to upperPigment,
                    0.5f to lerp(upperPigment, lowerPigment, 0.5f),
                    1f to lowerPigment
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreGlow.copy(alpha = if (darkroom) 0.24f else 0.30f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = size.maxDimension * 0.65f
                ),
                radius = size.maxDimension * 0.65f,
                center = Offset(size.width * 0.5f, size.height * 0.5f)
            )
        }

        // Layer 2: Softly blurred photo continuation (overscaled 1.24x to avoid blur edge seams)
        val washModifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = 1.24f
                scaleY = 1.24f
                alpha = if (supportsRenderBlur) {
                    if (darkroom) 0.72f else 0.84f
                } else {
                    if (darkroom) 0.34f else 0.44f
                }
            }
            .then(
                if (supportsRenderBlur) {
                    Modifier.blur(
                        radius = if (darkroom) 36.dp else 30.dp,
                        edgeTreatment = BlurredEdgeTreatment.Rectangle
                    )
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
            targetSizePx = if (supportsRenderBlur) 64 else 24,
            containerColor = Color.Transparent,
            modifier = washModifier
        )

        // Layer 3: Sculpted vertical vignette veil for crisp figure-ground separation
        val edgeVeilAlpha = when {
            darkroom && supportsRenderBlur -> 0.46f
            darkroom -> 0.54f
            isDark && supportsRenderBlur -> 0.34f
            isDark -> 0.42f
            supportsRenderBlur -> 0.26f
            else -> 0.34f
        }
        val midVeilAlpha = edgeVeilAlpha * 0.62f
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    0f to scrim.copy(alpha = edgeVeilAlpha),
                    0.35f to scrim.copy(alpha = midVeilAlpha),
                    0.65f to scrim.copy(alpha = midVeilAlpha),
                    1f to scrim.copy(alpha = edgeVeilAlpha)
                )
            )
        }
    }
}
