package com.example.ui.screens.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.PhotoItemEntity
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.DecoThemeScrim
import com.example.ui.theme.LocalMotion
import kotlin.math.roundToInt

internal data class ChronoPlate(
    val yearIndex: Int,
    val year: Int,
    val offset: Int,
    val photo: PhotoItemEntity,
    val isYearBoundary: Boolean
)

/**
 * Tactile Leica-inspired Chrono Film-Dial that unifies Years × Nearby Days (±3) × Same-Day Frames
 * into a single continuous horizontal scrubbing ruler directly in the thumb zone.
 */
@Composable
internal fun TodayChronoDial(
    plates: List<ChronoPlate>,
    activeIndex: Int,
    ink: Color,
    gold: Color,
    onSelectPlate: (ChronoPlate) -> Unit,
    modifier: Modifier = Modifier
) {
    if (plates.size < 2) return
    val reducedMotion = LocalMotion.current.reduced
    val clampedIndex = activeIndex.coerceIn(0, plates.lastIndex)
    val activePlate = plates[clampedIndex]
    val firstYear = plates.first().year
    val lastYear = plates.last().year
    var trackWidthPx by remember { mutableIntStateOf(1) }
    var isScrubbing by remember { mutableStateOf(false) }
    var lastEmittedIndex by remember { mutableIntStateOf(clampedIndex) }
    val latestPlates by rememberUpdatedState(plates)
    val latestOnSelect by rememberUpdatedState(onSelectPlate)

    val targetFraction = if (plates.size <= 1) 0f else clampedIndex.toFloat() / (plates.size - 1).toFloat()
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = if (reducedMotion || isScrubbing) 0 else 180),
        label = "chrono_dial_needle"
    )
    val dialCd = stringResource(R.string.today_chrono_dial_cd)

    fun resolvePlateIndex(xPx: Float): Int {
        val width = trackWidthPx.coerceAtLeast(1).toFloat()
        val fraction = (xPx / width).coerceIn(0f, 1f)
        return (fraction * (latestPlates.size - 1)).roundToInt().coerceIn(0, latestPlates.lastIndex)
    }

    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        AnimatedVisibility(
            visible = isScrubbing,
            enter = fadeIn(tween(if (reducedMotion) 0 else 120)),
            exit = fadeOut(tween(if (reducedMotion) 0 else 160)),
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            val hudShape = RoundedCornerShape(3.dp)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .clip(hudShape)
                    .background(DecoThemeScrim.copy(alpha = 0.82f))
                    .border(0.85.dp, gold.copy(alpha = 0.72f), hudShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("today_chrono_scrub_hud")
            ) {
                Text(
                    text = stringResource(
                        R.string.today_chrono_hud_plate,
                        activePlate.photo.year,
                        activePlate.photo.month,
                        activePlate.photo.day,
                        clampedIndex + 1,
                        plates.size
                    ),
                    fontFamily = DecoDataFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.9.sp,
                    color = ink
                )
            }
        }

        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
                .pointerInput(plates.size) {
                    detectTapGestures { offset ->
                        val index = resolvePlateIndex(offset.x)
                        lastEmittedIndex = index
                        latestOnSelect(latestPlates[index])
                    }
                }
                .pointerInput(plates.size) {
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            isScrubbing = true
                            val index = resolvePlateIndex(startOffset.x)
                            lastEmittedIndex = index
                            latestOnSelect(latestPlates[index])
                        },
                        onDragEnd = { isScrubbing = false },
                        onDragCancel = { isScrubbing = false },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val index = resolvePlateIndex(change.position.x)
                            if (index != lastEmittedIndex) {
                                lastEmittedIndex = index
                                latestOnSelect(latestPlates[index])
                            }
                        }
                    )
                }
                .semantics { contentDescription = dialCd }
                .testTag("today_chrono_dial")
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
            ) {
                val trackY = size.height * 0.62f
                val inset = 6.dp.toPx()
                val usableWidth = (size.width - inset * 2f).coerceAtLeast(1f)
                // Baseline gold hairline
                drawLine(
                    color = ink.copy(alpha = 0.24f),
                    start = Offset(inset, trackY),
                    end = Offset(size.width - inset, trackY),
                    strokeWidth = 0.85.dp.toPx(),
                    cap = StrokeCap.Round
                )
                // Precision rangefinder film ticks
                val count = plates.size
                val maxTicks = count.coerceAtMost(36)
                for (i in 0 until maxTicks) {
                    val plateIdx = if (maxTicks == 1) 0 else ((i.toFloat() / (maxTicks - 1)) * (count - 1)).roundToInt()
                    val fraction = if (maxTicks == 1) 0f else i.toFloat() / (maxTicks - 1)
                    val x = inset + usableWidth * fraction
                    val isMajor = plates[plateIdx].isYearBoundary || i == 0 || i == maxTicks - 1
                    val tickHalf = if (isMajor) 5.5.dp.toPx() else 2.8.dp.toPx()
                    drawLine(
                        color = if (isMajor) gold.copy(alpha = 0.78f) else ink.copy(alpha = 0.36f),
                        start = Offset(x, trackY - tickHalf),
                        end = Offset(x, trackY + tickHalf * 0.55f),
                        strokeWidth = if (isMajor) 1.25.dp.toPx() else 0.9.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                // Luminous vernier needle + Art Deco diamond reticle
                val needleX = inset + usableWidth * animatedFraction
                drawLine(
                    color = gold,
                    start = Offset(needleX, 1.dp.toPx()),
                    end = Offset(needleX, size.height - 1.dp.toPx()),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
                val diamondR = 3.6.dp.toPx()
                val diamondPath = Path().apply {
                    moveTo(needleX, trackY - diamondR)
                    lineTo(needleX + diamondR, trackY)
                    lineTo(needleX, trackY + diamondR)
                    lineTo(needleX - diamondR, trackY)
                    close()
                }
                drawPath(diamondPath, color = gold)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            ) {
                Text(
                    text = firstYear.toString(),
                    fontFamily = DecoDataFontFamily,
                    fontSize = 10.sp,
                    letterSpacing = 0.5.sp,
                    color = ink.copy(alpha = 0.62f)
                )
                Text(
                    text = if (isScrubbing) {
                        "${activePlate.year}"
                    } else {
                        "${activePlate.year} · ${stringResource(R.string.today_chrono_scrub_hint)}"
                    },
                    fontFamily = DecoDataFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.6.sp,
                    color = gold.copy(alpha = 0.92f)
                )
                Text(
                    text = if (lastYear != firstYear) lastYear.toString() else "${clampedIndex + 1}/${plates.size}",
                    fontFamily = DecoDataFontFamily,
                    fontSize = 10.sp,
                    letterSpacing = 0.5.sp,
                    color = ink.copy(alpha = 0.62f)
                )
            }
        }
    }
}
