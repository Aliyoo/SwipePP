package com.example

import com.example.data.MediaSubtype
import com.example.data.MediaType
import com.example.data.PhotoItemEntity
import com.example.ui.DateRangeFilter
import com.example.ui.MemoryReviewExclusions
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.WidgetCornerStyle
import com.example.widget.WidgetCurator
import com.example.widget.WidgetSizeTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WidgetCuratorTest {

    private fun samplePhoto(
        id: Long,
        year: Int = 2023,
        month: Int = 12,
        day: Int = 19,
        isFavorite: Boolean = false,
        mediaSubtype: MediaSubtype = MediaSubtype.CAMERA,
        ocrReceiptScore: Int = 0,
        qualityScore: Int = 85,
        locationName: String? = null,
        mediaType: MediaType = MediaType.IMAGE,
        isSample: Boolean = false
    ) = PhotoItemEntity(
        id = id,
        year = year,
        month = month,
        day = day,
        takenAtMillis = id * 1_000L,
        fileSizeBytes = 2_000_000L,
        widthPx = 3000,
        heightPx = 4000,
        isFavorite = isFavorite,
        mediaSubtype = mediaSubtype.name,
        ocrReceiptScore = ocrReceiptScore,
        qualityScore = qualityScore,
        locationName = locationName,
        mediaType = mediaType.name,
        isSample = isSample
    )

    @Test
    fun curateCandidates_excludesScreenshotsDocumentsAndHighOcrReceiptsWhenRealPhotosExist() {
        val screenshot = samplePhoto(id = 1, mediaSubtype = MediaSubtype.SCREENSHOT, qualityScore = 99, isFavorite = true)
        val receipt = samplePhoto(id = 2, mediaSubtype = MediaSubtype.CAMERA, ocrReceiptScore = 65, qualityScore = 95)
        val document = samplePhoto(id = 3, mediaSubtype = MediaSubtype.DOCUMENT, qualityScore = 95)
        val realTravelPhoto = samplePhoto(id = 4, year = 2022, locationName = "大理", qualityScore = 82)
        val favoritePortrait = samplePhoto(id = 5, year = 2024, isFavorite = true, qualityScore = 90)

        val curated = WidgetCurator.curateCandidates(
            rawCandidates = listOf(screenshot, receipt, document, realTravelPhoto, favoritePortrait),
            exclusions = MemoryReviewExclusions()
        )

        assertEquals(listOf(5L, 4L), curated.map { it.id })
    }

    @Test
    fun curateCandidates_respectsMemoryReviewExclusionsWithoutLeakingBlockedDates() {
        val blockedDatePhoto = samplePhoto(id = 10, year = 2022, month = 12, day = 19, isFavorite = true)
        val allowedPhoto = samplePhoto(id = 11, year = 2024, month = 12, day = 19)
        val blockedVideo = samplePhoto(id = 12, year = 2023, mediaType = MediaType.VIDEO)

        val exclusions = MemoryReviewExclusions(
            blockedStartDateKey = DateRangeFilter.encodeDateKey(2022, 12, 1),
            blockedEndDateKey = DateRangeFilter.encodeDateKey(2022, 12, 31),
            excludeVideos = true
        )

        val curated = WidgetCurator.curateCandidates(
            rawCandidates = listOf(blockedDatePhoto, allowedPhoto, blockedVideo),
            exclusions = exclusions
        )

        assertEquals(listOf(11L), curated.map { it.id })
    }

    @Test
    fun curateCandidates_interleavesDistinctYearsForVariedCycling() {
        val y2024a = samplePhoto(id = 1, year = 2024, isFavorite = true, qualityScore = 95)
        val y2024b = samplePhoto(id = 2, year = 2024, isFavorite = true, qualityScore = 92)
        val y2022a = samplePhoto(id = 3, year = 2022, qualityScore = 85)
        val y2021a = samplePhoto(id = 4, year = 2021, qualityScore = 80)

        val curated = WidgetCurator.curateCandidates(
            rawCandidates = listOf(y2024a, y2024b, y2022a, y2021a),
            exclusions = MemoryReviewExclusions()
        )

        assertEquals(listOf(2024, 2022, 2021, 2024), curated.map { it.year })
    }

    @Test
    fun curateCandidates_fallsBackToUtilityPhotosOnlyWhenNoAestheticPhotosExist() {
        val screenshot = samplePhoto(id = 20, mediaSubtype = MediaSubtype.SCREENSHOT, qualityScore = 80)
        val curated = WidgetCurator.curateCandidates(
            rawCandidates = listOf(screenshot),
            exclusions = MemoryReviewExclusions()
        )
        assertEquals(listOf(20L), curated.map { it.id })
    }

    @Test
    fun resolveSizeTier_mapsLauncherBoundsToFourResponsiveTiers() {
        assertEquals(WidgetSizeTier.SQUARE_POSTER, WidgetCurator.resolveSizeTier(widthDp = 150, heightDp = 150))
        assertEquals(WidgetSizeTier.COMPACT_STRIP, WidgetCurator.resolveSizeTier(widthDp = 300, heightDp = 72))
        assertEquals(WidgetSizeTier.EDITORIAL_WIDE, WidgetCurator.resolveSizeTier(widthDp = 310, heightDp = 140))
        assertEquals(WidgetSizeTier.EDITORIAL_POSTER, WidgetCurator.resolveSizeTier(widthDp = 320, heightDp = 220))
        assertEquals(WidgetSizeTier.EDITORIAL_WIDE, WidgetCurator.resolveSizeTier(widthDp = 0, heightDp = 0))
    }

    @Test
    fun resolveCycledIndex_wrapsAndResetsOnNewCalendarDay() {
        assertEquals(1, WidgetCurator.resolveCycledIndex(0, 20261219, 20261219, 3, advance = true))
        assertEquals(0, WidgetCurator.resolveCycledIndex(2, 20261219, 20261219, 3, advance = true))
        assertEquals(0, WidgetCurator.resolveCycledIndex(2, 20261218, 20261219, 3, advance = false))
        assertEquals(0, WidgetCurator.resolveCycledIndex(2, 20261218, 20261219, 3, advance = true))
    }

    @Test
    fun resolvePalette_syncsWithAppThemeModeAndSystemNightMode() {
        assertFalse(WidgetCurator.resolvePalette(AppThemeMode.LIGHT, isSystemNightMode = true).isDark)
        assertTrue(WidgetCurator.resolvePalette(AppThemeMode.DARK, isSystemNightMode = false).isDark)
        assertTrue(WidgetCurator.resolvePalette(AppThemeMode.SYSTEM, isSystemNightMode = true).isDark)
        assertFalse(WidgetCurator.resolvePalette(AppThemeMode.SYSTEM, isSystemNightMode = false).isDark)
    }

    @Test
    fun resolvePalette_appliesConfiguredWidgetCornerStyleConcentricDrawables() {
        val squareDay = WidgetCurator.resolvePalette(AppThemeMode.LIGHT, false, WidgetCornerStyle.SQUARE)
        assertEquals(R.drawable.widget_bg_day_0, squareDay.rootBackgroundRes)
        assertEquals(R.drawable.widget_bg_dark_0, squareDay.squareBackgroundRes)
        assertEquals(R.drawable.widget_image_clip_0, squareDay.innerImageClipRes)

        val smallDark = WidgetCurator.resolvePalette(AppThemeMode.DARK, false, WidgetCornerStyle.SMALL)
        assertEquals(R.drawable.widget_bg_dark_12, smallDark.rootBackgroundRes)
        assertEquals(R.drawable.widget_image_clip_12, smallDark.innerImageClipRes)

        val mediumDay = WidgetCurator.resolvePalette(AppThemeMode.LIGHT, false, WidgetCornerStyle.MEDIUM)
        assertEquals(R.drawable.widget_bg_day_20, mediumDay.rootBackgroundRes)
        assertEquals(R.drawable.widget_image_clip_20, mediumDay.innerImageClipRes)

        val largeDark = WidgetCurator.resolvePalette(AppThemeMode.DARK, false, WidgetCornerStyle.LARGE)
        assertEquals(R.drawable.widget_bg_dark_28, largeDark.rootBackgroundRes)
        assertEquals(R.drawable.widget_image_clip_28, largeDark.innerImageClipRes)

        val systemDay = WidgetCurator.resolvePalette(AppThemeMode.LIGHT, false, WidgetCornerStyle.SYSTEM)
        assertEquals(R.drawable.widget_bg_day, systemDay.rootBackgroundRes)
        assertEquals(R.drawable.widget_image_clip, systemDay.innerImageClipRes)
    }
}
