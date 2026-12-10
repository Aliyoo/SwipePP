package com.example.ui

import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class ReviewDragAxis { HORIZONTAL, VERTICAL }

internal fun reviewDragAxis(x: Float, y: Float): ReviewDragAxis? = when {
    abs(x) > abs(y) * 1.2f -> ReviewDragAxis.HORIZONTAL
    abs(y) > abs(x) * 1.2f -> ReviewDragAxis.VERTICAL
    else -> null
}

// A quick horizontal flick browses. Vertical and ambiguous drags never change photos.
internal fun reviewPageDirection(
    distance: Float,
    velocity: Float,
    distanceThreshold: Float,
    flickMinDistance: Float,
    flickVelocity: Float
): Int {
    val travelled = abs(distance) >= distanceThreshold
    val flicked = abs(distance) >= flickMinDistance && abs(velocity) >= flickVelocity &&
        distance * velocity > 0f
    return if (travelled || flicked) {
        if (distance < 0f) 1 else -1
    } else 0
}


internal fun reviewTimelinePosition(x: Float, width: Float, inset: Float, count: Int): Int {
    if (count < 2 || !x.isFinite()) return 0
    val safeInset = inset.coerceIn(0f, width.coerceAtLeast(0f) * 0.5f)
    val span = width - 2f * safeInset
    if (span <= 0f) return 0
    return (((x - safeInset) / span).coerceIn(0f, 1f) * (count - 1)).roundToInt()
}
