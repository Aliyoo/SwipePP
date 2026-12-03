package com.example.ui.domain

import kotlin.math.roundToInt

internal data class FootprintFrameInsets(val topPx: Int, val bottomPx: Int)

/** Translate the root-space status and dock edges into this map's local padding. */
internal fun footprintFrameInsets(
    mapTopInRootPx: Float,
    mapHeightPx: Int,
    safeTopInRootPx: Int,
    fallbackBottomInsetPx: Int,
    dockTopInRootPx: Float,
    topGapPx: Int,
    bottomGapPx: Int
): FootprintFrameInsets {
    val top = (safeTopInRootPx - mapTopInRootPx).roundToInt().coerceAtLeast(0) + topGapPx
    val localDockTop = dockTopInRootPx - mapTopInRootPx
    val bottom = if (dockTopInRootPx.isFinite() && localDockTop > top && localDockTop <= mapHeightPx) {
        val clearToDock = (mapHeightPx - localDockTop).roundToInt()
        maxOf(fallbackBottomInsetPx, clearToDock) + bottomGapPx
    } else {
        fallbackBottomInsetPx + bottomGapPx
    }

    if (mapHeightPx <= 0) return FootprintFrameInsets(top, bottom)
    val safeTop = top.coerceIn(0, mapHeightPx - 1)
    return FootprintFrameInsets(safeTop, bottom.coerceIn(0, mapHeightPx - safeTop - 1))
}
