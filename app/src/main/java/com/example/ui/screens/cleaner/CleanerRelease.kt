package com.example.ui.screens.cleaner

import kotlin.math.abs
import kotlin.math.sign

/** Shared by the photo and its accessible gesture pad. Pixel distances, pixels/second. */
internal class CleanerRelease {
    private var peak = 0f

    fun track(offset: Float) {
        if (offset.sign != peak.sign || abs(offset) > abs(peak)) peak = offset
    }

    fun decide(
        offset: Float,
        velocity: Float,
        trashDistance: Float,
        keepDistance: Float,
        flickDistance: Float,
        flickSpeed: Float,
        cancelled: Boolean = false
    ): Int {
        if (cancelled || !offset.isFinite() || !velocity.isFinite()) return 0
        // Ignore sub-slop tremors. Pulling back deliberately can cancel even when
        // the finger releases beyond the original threshold or pauses before up.
        val reversed = offset * velocity < 0f && abs(velocity) >= flickSpeed * 0.4f
        val retracted = abs(peak) - abs(offset) >= flickDistance * 0.4f
        if (reversed || retracted) return 0
        val flick = abs(offset) > flickDistance && abs(velocity) > flickSpeed && offset * velocity > 0f
        return when {
            offset < -trashDistance || (flick && offset < 0f) -> -1
            offset > keepDistance || (flick && offset > 0f) -> 1
            else -> 0
        }
    }
}
