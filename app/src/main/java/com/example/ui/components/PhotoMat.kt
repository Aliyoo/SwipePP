package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.theme.DecoScrimInk

/** Fills a card's unused aspect ratio with a soft wash from the photo itself. */
@androidx.compose.runtime.Composable
internal fun PhotoMat(photo: PhotoItemEntity, modifier: Modifier = Modifier, testTag: String? = null) {
    val cardAspect = 0.75f
    if (photo.widthPx > 0 && photo.heightPx > 0 &&
        kotlin.math.abs(photo.widthPx.toFloat() / photo.heightPx - cardAspect) < 0.02f
    ) return
    Box(
        modifier.fillMaxSize().clipToBounds().then(
            if (testTag == null) Modifier else Modifier.testTag(testTag)
        )
    ) {
        PhotoArtwork(
            photo = photo,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            showVideoBadge = false,
            showFormatBadge = false,
            downsampleTier = ImageDownsampleTier.AMBIENT_BLUR,
            targetSizePx = 32,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.2f; scaleY = 1.2f }.blur(28.dp)
        )
        Box(Modifier.fillMaxSize().background(DecoScrimInk.copy(alpha = 0.30f)))
    }
}
