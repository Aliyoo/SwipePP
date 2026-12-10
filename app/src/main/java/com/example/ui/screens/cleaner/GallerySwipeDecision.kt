package com.example.ui.screens.cleaner

internal enum class GallerySwipeDecision { RETURN, RECYCLE, KEEP }

/** This route commits the visible position at release, never a reversal or system cancellation. */
internal fun gallerySwipeDecision(
    offsetY: Float,
    recycleThreshold: Float,
    keepThreshold: Float,
    cancelled: Boolean = false
): GallerySwipeDecision = when {
    cancelled -> GallerySwipeDecision.RETURN
    offsetY < -recycleThreshold -> GallerySwipeDecision.RECYCLE
    offsetY > keepThreshold -> GallerySwipeDecision.KEEP
    else -> GallerySwipeDecision.RETURN
}
