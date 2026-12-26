package com.example.widget

import android.graphics.Color
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import com.example.R
import com.example.data.MediaSubtype
import com.example.data.PhotoItemEntity
import com.example.ui.TodayEdition
import com.example.ui.TodayEditionKind
import com.example.ui.MemoryReviewExclusions
import com.example.ui.isMemoryReviewBlocked
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.WidgetCornerStyle
import com.example.ui.theme.resolveIsDarkTheme

internal enum class WidgetSizeTier(
    val artworkWidthPx: Int,
    val artworkHeightPx: Int
) {
    /** 2x2 or narrow portrait card: full-bleed photographic poster with bottom scrim. */
    SQUARE_POSTER(artworkWidthPx = 420, artworkHeightPx = 420),

    /** 4x1 compact horizontal strip: square thumbnail + two concise lines + cycle control. */
    COMPACT_STRIP(artworkWidthPx = 220, artworkHeightPx = 220),

    /** 4x2 editorial magazine spread: framed left photograph + right typographic column. */
    EDITORIAL_WIDE(artworkWidthPx = 360, artworkHeightPx = 360),

    /** 4x3+ large editorial poster: dominant top photograph + paper-mat caption footer. */
    EDITORIAL_POSTER(artworkWidthPx = 560, artworkHeightPx = 380)
}

internal data class WidgetThemePalette(
    val isDark: Boolean,
    @DrawableRes val rootBackgroundRes: Int,
    @DrawableRes val squareBackgroundRes: Int,
    @DrawableRes val innerImageClipRes: Int,
    @DrawableRes val actionPillBackgroundRes: Int,
    @DrawableRes val nextPillBackgroundRes: Int,
    @ColorInt val kickerColor: Int,
    @ColorInt val primaryInk: Int,
    @ColorInt val secondaryInk: Int,
    @ColorInt val accentGold: Int,
    @ColorInt val dividerColor: Int,
    @ColorInt val actionInk: Int,
    @ColorInt val nextIconTint: Int
)

internal object WidgetCurator {

    private val utilitySubtypes = setOf(
        MediaSubtype.SCREENSHOT,
        MediaSubtype.LONG_SCREENSHOT,
        MediaSubtype.SCREEN_RECORD,
        MediaSubtype.DOCUMENT
    )

    private val secondarySubtypes = setOf(
        MediaSubtype.CHAT_SAVE,
        MediaSubtype.DOWNLOAD
    )

    /**
     * Maps the launcher's current widget bounds (in dp) to one of four responsive editorial layouts.
     */
    fun resolveSizeTier(widthDp: Int, heightDp: Int): WidgetSizeTier {
        if (widthDp <= 0 || heightDp <= 0) return WidgetSizeTier.EDITORIAL_WIDE
        return when {
            heightDp < 105 && widthDp >= 195 -> WidgetSizeTier.COMPACT_STRIP
            widthDp < 210 -> WidgetSizeTier.SQUARE_POSTER
            heightDp >= 185 -> WidgetSizeTier.EDITORIAL_POSTER
            else -> WidgetSizeTier.EDITORIAL_WIDE
        }
    }

    fun resolvePalette(
        themeMode: AppThemeMode,
        isSystemNightMode: Boolean,
        cornerStyle: WidgetCornerStyle = WidgetCornerStyle.SYSTEM
    ): WidgetThemePalette {
        val isDark = resolveIsDarkTheme(themeMode, isSystemNightMode)
        val dayBgRes = when (cornerStyle) {
            WidgetCornerStyle.SYSTEM -> R.drawable.widget_bg_day
            WidgetCornerStyle.SQUARE -> R.drawable.widget_bg_day_0
            WidgetCornerStyle.SMALL -> R.drawable.widget_bg_day_12
            WidgetCornerStyle.MEDIUM -> R.drawable.widget_bg_day_20
            WidgetCornerStyle.LARGE -> R.drawable.widget_bg_day_28
        }
        val darkBgRes = when (cornerStyle) {
            WidgetCornerStyle.SYSTEM -> R.drawable.widget_bg_dark
            WidgetCornerStyle.SQUARE -> R.drawable.widget_bg_dark_0
            WidgetCornerStyle.SMALL -> R.drawable.widget_bg_dark_12
            WidgetCornerStyle.MEDIUM -> R.drawable.widget_bg_dark_20
            WidgetCornerStyle.LARGE -> R.drawable.widget_bg_dark_28
        }
        val innerClipRes = when (cornerStyle) {
            WidgetCornerStyle.SYSTEM -> R.drawable.widget_image_clip
            WidgetCornerStyle.SQUARE -> R.drawable.widget_image_clip_0
            WidgetCornerStyle.SMALL -> R.drawable.widget_image_clip_12
            WidgetCornerStyle.MEDIUM -> R.drawable.widget_image_clip_20
            WidgetCornerStyle.LARGE -> R.drawable.widget_image_clip_28
        }
        return if (isDark) {
            WidgetThemePalette(
                isDark = true,
                rootBackgroundRes = darkBgRes,
                squareBackgroundRes = darkBgRes,
                innerImageClipRes = innerClipRes,
                actionPillBackgroundRes = R.drawable.widget_action_pill_dark,
                nextPillBackgroundRes = R.drawable.widget_next_pill_dark,
                kickerColor = Color.parseColor("#E07A68"),
                primaryInk = Color.parseColor("#F2E7CF"),
                secondaryInk = Color.parseColor("#B2C2B9"),
                accentGold = Color.parseColor("#D7B46A"),
                dividerColor = Color.parseColor("#38D7B46A"),
                actionInk = Color.parseColor("#E6C882"),
                nextIconTint = Color.parseColor("#D7B46A")
            )
        } else {
            WidgetThemePalette(
                isDark = false,
                rootBackgroundRes = dayBgRes,
                squareBackgroundRes = darkBgRes,
                innerImageClipRes = innerClipRes,
                actionPillBackgroundRes = R.drawable.widget_action_pill_day,
                nextPillBackgroundRes = R.drawable.widget_next_pill_day,
                kickerColor = Color.parseColor("#A33A2A"),
                primaryInk = Color.parseColor("#2A221A"),
                secondaryInk = Color.parseColor("#6D6252"),
                accentGold = Color.parseColor("#A67A2E"),
                dividerColor = Color.parseColor("#33A67A2E"),
                actionInk = Color.parseColor("#8F641D"),
                nextIconTint = Color.parseColor("#8F641D")
            )
        }
    }

    /**
     * Filters out photos blocked by Memory Review exclusions, ranks aesthetic photography ahead of
     * screenshots/documents/receipts/blurry frames, and spreads distinct years early in the cycle.
     */
    fun curateCandidates(
        rawCandidates: List<PhotoItemEntity>,
        exclusions: MemoryReviewExclusions
    ): List<PhotoItemEntity> {
        val allowed = rawCandidates.filterNot { it.isMemoryReviewBlocked(exclusions) }
        if (allowed.isEmpty()) return emptyList()

        val scored = allowed.map { photo -> photo to aestheticScore(photo) }
        val aesthetic = scored.filter { (photo, score) -> !isUtilityClutter(photo) && score >= 0 }
        val pool = if (aesthetic.isNotEmpty()) aesthetic else scored

        val sorted = pool
            .sortedWith(
                compareByDescending<Pair<PhotoItemEntity, Int>> { it.second }
                    .thenByDescending { it.first.takenAtMillis }
                    .thenBy { it.first.id }
            )
            .map { it.first }

        return interleaveDistinctYears(sorted)
    }

    fun todayNearMemoryCandidates(edition: TodayEdition?): List<PhotoItemEntity>? =
        edition?.takeIf {
            it.kind == TodayEditionKind.NEAR_DAYS || it.kind == TodayEditionKind.SAME_MONTH
        }?.picks?.map { it.photo }

    fun aestheticScore(photo: PhotoItemEntity): Int {
        var score = 0
        if (photo.isSample) score -= 1_000
        if (photo.isFavorite) score += 60
        score += when (photo.mediaSubtypeKind) {
            MediaSubtype.CAMERA -> 30
            MediaSubtype.STANDARD -> 16
            MediaSubtype.CHAT_SAVE, MediaSubtype.DOWNLOAD -> -35
            MediaSubtype.SCREENSHOT, MediaSubtype.LONG_SCREENSHOT, MediaSubtype.SCREEN_RECORD -> -120
            MediaSubtype.DOCUMENT -> -140
        }
        score += when {
            photo.ocrReceiptScore >= 40 -> -110
            photo.ocrReceiptScore >= 20 -> -55
            else -> 0
        }
        if (photo.isVideo) score -= 10
        if (!photo.locationName.isNullOrBlank()) score += 12
        if (photo.caption.isNotBlank()) score += 8
        score += photo.qualityScore.coerceIn(0, 100) / 2
        if (photo.visualVariant.equals("BLURRY", ignoreCase = true)) score -= 45

        val minSide = minOf(photo.widthPx, photo.heightPx)
        val maxSide = maxOf(photo.widthPx, photo.heightPx)
        if (minSide > 0 && minSide < 400) score -= 30
        if (minSide > 0 && maxSide.toFloat() / minSide.toFloat() > 2.6f) score -= 50
        return score
    }

    fun isUtilityClutter(photo: PhotoItemEntity): Boolean =
        photo.mediaSubtypeKind in utilitySubtypes ||
            photo.mediaSubtypeKind in secondarySubtypes && photo.ocrReceiptScore >= 20 ||
            photo.ocrReceiptScore >= 40

    /**
     * Spreads top candidates across distinct years so tapping "换一张" feels varied rather than
     * repeating burst-adjacent shots from the same afternoon.
     */
    private fun interleaveDistinctYears(sorted: List<PhotoItemEntity>): List<PhotoItemEntity> {
        if (sorted.size <= 2) return sorted
        val byYear = linkedMapOf<Int, ArrayDeque<PhotoItemEntity>>()
        for (photo in sorted) {
            byYear.getOrPut(photo.year) { ArrayDeque() }.addLast(photo)
        }
        if (byYear.size <= 1) return sorted
        val result = ArrayList<PhotoItemEntity>(sorted.size)
        while (result.size < sorted.size) {
            for (queue in byYear.values) {
                if (queue.isNotEmpty()) result.add(queue.removeFirst())
            }
        }
        return result
    }

    fun resolveCycledIndex(
        savedIndex: Int,
        savedDateKey: Int,
        todayDateKey: Int,
        candidateCount: Int,
        advance: Boolean
    ): Int {
        if (candidateCount <= 1) return 0
        if (savedDateKey != todayDateKey) return 0
        val base = savedIndex.coerceAtLeast(0) % candidateCount
        return if (advance) (base + 1) % candidateCount else base
    }
}
