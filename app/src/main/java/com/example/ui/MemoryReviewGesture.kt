package com.example.ui

import kotlin.math.abs

internal enum class ReviewDragAxis { HORIZONTAL, VERTICAL }

internal fun reviewDragAxis(x: Float, y: Float): ReviewDragAxis? = when {
    abs(x) > abs(y) * 1.2f -> ReviewDragAxis.HORIZONTAL
    abs(y) > abs(x) * 1.2f -> ReviewDragAxis.VERTICAL
    else -> null
}

// A quick horizontal flick can browse; a destructive vertical action always
// requires deliberate travel. Ambiguous diagonal gestures do neither.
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
