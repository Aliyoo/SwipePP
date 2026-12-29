package com.example.ui.screens.today

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.example.data.PhotoItemEntity
import com.example.ui.components.rememberPhotoAmbientTone
import com.example.ui.theme.DecoGround
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalMotion

/**
 * Full-bleed darkroom ambient canvas that bridges every Today chapter with a subtle, continuously
 * interpolated dual-zone wash derived from the active chapter's lead photograph.
 */
@Composable
internal fun TodayAmbientCanvas(
    activePhoto: PhotoItemEntity?,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val motion = LocalMotion.current
    val ground = DecoGround
    val tone = rememberPhotoAmbientTone(activePhoto)
    val upperWashTarget = remember(tone.upper, ground, isDark) {
        lerp(ground, tone.upper, if (isDark) 0.24f else 0.14f)
    }
    val lowerWashTarget = remember(tone.lower, ground, isDark) {
        lerp(ground, tone.lower, if (isDark) 0.20f else 0.11f)
    }
    val animSpec = tween<Color>(durationMillis = if (motion.reduced) 0 else 420)
    val animatedUpper by animateColorAsState(
        targetValue = upperWashTarget,
        animationSpec = animSpec,
        label = "today_ambient_upper"
    )
    val animatedLower by animateColorAsState(
        targetValue = lowerWashTarget,
        animationSpec = animSpec,
        label = "today_ambient_lower"
    )
    val animatedAccent by animateColorAsState(
        targetValue = tone.dominant,
        animationSpec = animSpec,
        label = "today_ambient_accent"
    )
    Box(modifier.fillMaxSize().background(ground)) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    0f to animatedUpper,
                    0.52f to ground,
                    1f to animatedLower
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animatedAccent.copy(alpha = if (isDark) 0.14f else 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.24f),
                    radius = size.maxDimension * 0.62f
                ),
                radius = size.maxDimension * 0.62f,
                center = Offset(size.width * 0.5f, size.height * 0.24f)
            )
        }
    }
}
