package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.YearbookCoverConfigEntity
import com.example.data.YearbookCoverMode
import com.example.ui.CalendarDay
import com.example.ui.MemoryReviewExclusions
import com.example.ui.MemoryReviewMode
import com.example.ui.TodayCurator
import com.example.ui.domain.LibraryDerivationEngine
import com.example.ui.screens.issue.buildIssueCover
import com.example.ui.TodayEditionKind
import com.example.ui.YearbookCoverCurator
import com.example.ui.FlipYearRoutes
import com.example.ui.components.formatEditorialPhotoTitle
import com.example.ui.screens.chineseYearCount
import com.example.ui.selectMemoryReviewCandidates
import com.example.ui.theme.DarkGround
import com.example.ui.theme.DefaultStartTab
import com.example.ui.theme.ThemePreferences
import com.example.ui.theme.YearbookCoverStyle
import com.example.ui.theme.darkPaletteFor
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QuietTodayTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val today = CalendarDay(2026, 12, 26)

    @Before
    fun clearPreferences() {
        context.getSharedPreferences("flipyear_theme_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun photo(id: Long, y: Int, m: Int, d: Int, quality: Int = 85) = PhotoItemEntity(
        id = id, year = y, month = m, day = d,
        takenAtMillis = LocalDateTime.of(y, m, d, 12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        fileSizeBytes = 1L, widthPx = 3000, heightPx = 4000, qualityScore = quality
    )

    @Test
    fun todayPicksOnePhotoPerYearOldestFirst() {
        val edition = TodayCurator.curate(
            listOf(photo(1, 2024, 12, 26), photo(2, 2019, 12, 26, 40), photo(3, 2019, 12, 26, 95), photo(4, 2026, 12, 26)),
            today
        )!!
        assertEquals(TodayEditionKind.NEAR_DAYS, edition.kind)
        assertEquals(listOf(3L, 1L), edition.photos.map { it.id })
        assertEquals(3, edition.totalCount)
    }

    @Test
    fun todayWidensToNearDaysThenMonthThenLatest() {
        assertEquals(TodayEditionKind.NEAR_DAYS, TodayCurator.curate(listOf(photo(1, 2022, 12, 24)), today)!!.kind)
        assertEquals(TodayEditionKind.SAME_MONTH, TodayCurator.curate(listOf(photo(1, 2022, 12, 2)), today)!!.kind)
        assertEquals(TodayEditionKind.LATEST, TodayCurator.curate(listOf(photo(1, 2022, 5, 2)), today)!!.kind)
        assertNull(TodayCurator.curate(emptyList(), today))
    }

    @Test
    fun sameWeekCrossesTheYearBoundary() {
        val newYear = CalendarDay(2026, 1, 1)
        assertEquals(TodayEditionKind.NEAR_DAYS, TodayCurator.curate(listOf(photo(1, 2024, 12, 30)), newYear)!!.kind)
    }

    @Test
    fun todayHonoursBlockedDatesAndTrash() {
        val blocked = MemoryReviewExclusions(blockedStartDateKey = 20190101, blockedEndDateKey = 20191231)
        val photos = listOf(photo(1, 2019, 12, 26), photo(2, 2024, 12, 26).copy(status = PhotoStatus.TRASHED.name))
        assertNull(TodayCurator.curate(photos, today, blocked))
    }

    @Test
    fun onThisDayReviewRunsByYearFromTheOpenedPhoto() {
        val now = Calendar.getInstance().apply { set(2026, 11, 26, 12, 0) }.timeInMillis
        val photos = listOf(photo(1, 2024, 12, 26), photo(2, 2019, 12, 26), photo(3, 2022, 12, 26))
        fun ids(focus: Long?) = selectMemoryReviewCandidates(
            photos, MemoryReviewMode.ON_THIS_DAY, nowMillis = now, priorityPhotoId = focus
        ).map { it.id }
        assertEquals(listOf(2L, 3L, 1L), ids(null))
        assertEquals(listOf(3L, 1L, 2L), ids(3L))
    }

    @Test
    fun freshInstallOpensOnTodayWithSingleCovers() {
        val prefs = ThemePreferences(context).userPreferences.value
        assertEquals(DefaultStartTab.TODAY, prefs.defaultStartTab)
        assertEquals(DarkGround.INK_GREEN, prefs.darkGround)
        assertEquals(YearbookCoverStyle.SINGLE, prefs.yearbookCoverStyle)
        assertEquals(FlipYearRoutes.TODAY, DefaultStartTab.TODAY.route)
        assertEquals(FlipYearRoutes.MAP, DefaultStartTab.MAP.route)
    }

    @Test
    fun darkGroundPersistsAndEveryPresetIsDistinct() {
        ThemePreferences(context).setDarkGround(DarkGround.MIRROR_BLACK)
        assertEquals(DarkGround.MIRROR_BLACK, ThemePreferences(context).userPreferences.value.darkGround)
        assertEquals(DarkGround.entries.size, DarkGround.entries.map { darkPaletteFor(it).decoGround }.distinct().size)
        assertEquals(DarkGround.entries.size, DarkGround.entries.map { darkPaletteFor(it).decoScrim }.distinct().size)
    }

    @Test
    fun calendarDayFromEpochDayRoundTripsAcrossLeapAndCenturyBoundaries() {
        val days = listOf(
            CalendarDay(1900, 3, 1),
            CalendarDay(1970, 1, 1),
            CalendarDay(1999, 12, 31),
            CalendarDay(2000, 2, 29),
            CalendarDay(2024, 2, 29),
            CalendarDay(2025, 12, 31),
            CalendarDay(2026, 1, 1)
        )
        days.forEach { day ->
            assertEquals(day, CalendarDay.fromEpochDay(day.epochDay()))
        }
    }

    @Test
    fun singleDefaultLeavesCustomCollageUntouched() {
        val photos = (1L..4L).map { photo(it, 2024, it.toInt(), 3) }
        assertEquals(1, YearbookCoverCurator.resolveCoverPresentation(photos, null).slides.size)
        val custom = YearbookCoverConfigEntity(
            year = 2024, mode = YearbookCoverMode.CUSTOM_COLLAGE.name, selectedPhotoIdsCsv = "1,2,3"
        )
        val resolved = YearbookCoverCurator.resolveCoverPresentation(photos, custom)
        assertTrue(resolved.effectiveIsCollage)
        assertEquals(YearbookCoverCurator.resolveCoverPresentation(photos, custom, YearbookCoverStyle.COLLAGE), resolved)
    }

    @Test
    fun missingCaptionIsNotReplacedWithInventedProse() {
        assertEquals("12月26日", formatEditorialPhotoTitle(photo(1, 2024, 12, 26)))
        assertEquals("", formatEditorialPhotoTitle(photo(1, 2024, 12, 26), includeDateFallback = false))
    }

    @Test
    fun yearCountsReadNaturally() {
        val numerals = context.getString(R.string.today_numerals)
        assertEquals(listOf("一", "两", "七", "十", "十二", "二十", "二十一"),
            listOf(1, 2, 7, 10, 12, 20, 21).map { chineseYearCount(it, numerals) })
    }

    @Test
    fun coverSealAndBarcodeReflectLivePhotosOnly() {
        val photos = listOf(
            photo(1, 2026, 1, 3).copy(isFavorite = true),
            photo(2, 2026, 1, 4),
            photo(3, 2026, 10, 4),
            photo(4, 2026, 10, 5).copy(isFavorite = true, status = PhotoStatus.TRASHED.name)
        )
        val summary = LibraryDerivationEngine.buildYearbooksLinear(photos, emptyMap(), emptyMap()).single()
        val cover = buildIssueCover(summary, photos)
        assertEquals(listOf(2, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0), cover.monthlyCounts)
        assertEquals(1, cover.treasuredCount)
    }
}
