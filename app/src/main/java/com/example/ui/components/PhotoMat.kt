package com.example.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.theme.DecoThemeScrim
import kotlin.math.abs

/** Fills a card's unused aspect ratio with a soft wash from the photo itself. */
@Composable
internal fun PhotoMat(photo: PhotoItemEntity, modifier: Modifier = Modifier, testTag: String? = null) {
    val scrim = DecoThemeScrim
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
        if (photoAspect != null && abs(photoAspect - containerAspect) < 0.02f) return@BoxWithConstraints

        val supportsRenderBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val washModifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = 1.2f
                scaleY = 1.2f
                alpha = if (supportsRenderBlur) 1f else 0.36f
            }
            .then(if (supportsRenderBlur) Modifier.blur(28.dp) else Modifier)

        PhotoArtwork(
            photo = photo,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            showVideoBadge = false,
            showFormatBadge = false,
            downsampleTier = ImageDownsampleTier.AMBIENT_BLUR,
            targetSizePx = 32,
            modifier = washModifier
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(scrim.copy(alpha = if (supportsRenderBlur) 0.30f else 0.68f))
        )
    }
}
