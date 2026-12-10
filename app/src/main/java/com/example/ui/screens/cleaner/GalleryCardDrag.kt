package com.example.ui.screens.cleaner

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import com.example.sensor.HapticPatternEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/** One offset, one spring and one commit owner for the photo and its lower gesture pad. */
internal class GalleryCardDrag {
    val offset = mutableFloatStateOf(0f)
    var active = false
    var committing = false
    var settle: Job? = null

    fun cancel() {
        settle?.cancel()
        settle = null
        offset.floatValue = 0f
        active = false
        committing = false
    }
}

internal suspend fun PointerInputScope.detectGalleryCardDrag(
    drag: GalleryCardDrag,
    scope: CoroutineScope,
    haptics: HapticPatternEngine,
    recycle: () -> Unit,
    keep: () -> Unit
) {
    val trashGate = 78.dp.toPx()
    val keepGate = 76.dp.toPx()
    val maxUp = 240.dp.toPx()
    val maxDown = 180.dp.toPx()
    val leaveUp = 420.dp.toPx()
    val leaveDown = 320.dp.toPx()
    val slop = viewConfiguration.touchSlop

    fun settle(intent: GallerySwipeDecision, velocity: Float) {
        drag.settle?.cancel()
        val commits = intent != GallerySwipeDecision.RETURN
        drag.committing = commits
        val from = drag.offset.floatValue
        drag.settle = scope.launch {
            try {
                val to = when (intent) {
                    GallerySwipeDecision.RECYCLE -> -leaveUp
                    GallerySwipeDecision.KEEP -> leaveDown
                    GallerySwipeDecision.RETURN -> 0f
                }
                animate(
                    initialValue = from, targetValue = to,
                    initialVelocity = if (commits) velocity.coerceIn(-4_000f, 4_000f) else 0f,
                    animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMedium)
                ) { value, _ -> drag.offset.floatValue = value }
                when (intent) {
                    GallerySwipeDecision.RECYCLE -> recycle()
                    GallerySwipeDecision.KEEP -> keep()
                    GallerySwipeDecision.RETURN -> Unit
                }
                if (commits) {
                    // If storage changed and the operation is rejected, bring the same print back.
                    // On a successful decision the removed card's controller is disposed instead.
                    delay(320L)
                    animate(
                        initialValue = drag.offset.floatValue, targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.9f)
                    ) { value, _ -> drag.offset.floatValue = value }
                }
            } finally {
                if (commits) drag.committing = false
            }
        }
    }

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (drag.committing || drag.active) return@awaitEachGesture
        val velocity = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
        var dx = 0f
        var dy = 0f
        var ownsDrag = false
        var detent = false
        var released = false
        try {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (change.isConsumed || event.changes.any { it.id != down.id && it.pressed }) break
                if (!change.pressed) {
                    if (ownsDrag) {
                        val intent = gallerySwipeDecision(drag.offset.floatValue, trashGate, keepGate)
                        val alongGesture = velocity.calculateVelocity().y.let {
                            when (intent) {
                                GallerySwipeDecision.RECYCLE -> it.coerceAtMost(0f)
                                GallerySwipeDecision.KEEP -> it.coerceAtLeast(0f)
                                GallerySwipeDecision.RETURN -> 0f
                            }
                        }
                        settle(intent, alongGesture)
                        released = true
                    }
                    break
                }

                val delta = change.positionChange()
                val increment = if (!ownsDrag) {
                    dx += delta.x
                    dy += delta.y
                    if (abs(dx) <= slop && abs(dy) <= slop) continue
                    if (abs(dy) <= abs(dx) * 1.25f || drag.active || drag.committing) break
                    ownsDrag = true
                    drag.active = true
                    drag.settle?.cancel()
                    if (dy < 0f) dy + slop else dy - slop
                } else delta.y

                change.consume()
                velocity.addPosition(change.uptimeMillis, change.position)
                val next = (drag.offset.floatValue + increment).coerceIn(-maxUp, maxDown)
                drag.offset.floatValue = next
                val intent = gallerySwipeDecision(next, trashGate, keepGate)
                if (!detent && intent != GallerySwipeDecision.RETURN) {
                    detent = true
                    haptics.swipeThresholdDetent(isTrash = intent == GallerySwipeDecision.RECYCLE)
                }
            }
        } finally {
            if (ownsDrag) {
                drag.active = false
                if (!released) settle(GallerySwipeDecision.RETURN, 0f)
            }
        }
    }
}
