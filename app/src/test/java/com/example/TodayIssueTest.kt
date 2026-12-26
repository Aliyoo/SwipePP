package com.example

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.example.data.MediaAccessLevel
import com.example.data.MediaSubtype
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.smarttag.SmartCategory
import com.example.ui.CalendarDay
import com.example.ui.FlipYearUiState
import com.example.ui.MemoryReviewExclusions
import com.example.ui.ReunionKind
import com.example.ui.TodayCurator
import com.example.ui.TodayEditionKind
import com.example.ui.TodayPreferences
import com.example.ui.TidyKind
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.FlipYearTheme
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class TodayIssueTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val exclusions = MemoryReviewExclusions()

    private fun at(year: Int, month: Int, day: Int): Long =
        LocalDate.of(year, month, day).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun photo(
        id: Long,
        year: Int,
        month: Int,
        day: Int,
        quality: Int = 85,
        status: PhotoStatus = PhotoStatus.UNREVIEWED,
        favorite: Boolean = false,
        subtype: MediaSubtype = MediaSubtype.STANDARD,
        labels: String = "",
        burst: String? = null,
        best: Boolean = false,
        pinned: Boolean = false,
        bytes: Long = id * 100L,
        ocrScore: Int = 0,
        widthPx: Int = 3000,
        heightPx: Int = 4000
    ) = PhotoItemEntity(
        id = id,
        year = year,
        month = month,
        day = day,
        takenAtMillis = at(year, month, day) + id,
        fileSizeBytes = bytes,
        widthPx = widthPx,
        heightPx = heightPx,
        qualityScore = quality,
        status = status.name,
        isFavorite = favorite,
        mediaSubtype = subtype.name,
        contentLabels = labels,
        burstGroupId = burst,
        isBestInStack = best,
        bestInStackUserPinned = pinned,
        ocrReceiptScore = ocrScore
    )

    private fun datePhoto(
        id: Long,
        date: LocalDate,
        labels: String = "",
        subtype: MediaSubtype = MediaSubtype.STANDARD,
        burst: String? = null,
        best: Boolean = false,
        favorite: Boolean = false,
        widthPx: Int = 3000,
        heightPx: Int = 4000
    ) = photo(
        id = id,
        year = date.year,
        month = date.monthValue,
        day = date.dayOfMonth,
        labels = labels,
        subtype = subtype,
        burst = burst,
        best = best,
        favorite = favorite,
        widthPx = widthPx,
        heightPx = heightPx
    )

    private fun nearAnniversary(today: CalendarDay, yearsAgo: Int) =
        LocalDate.of(today.year, today.month, today.day).minusYears(yearsAgo.toLong())

    private fun showToday(library: List<PhotoItemEntity>, onTrash: (List<PhotoItemEntity>) -> Unit = {}) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("today_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        composeRule.setContent {
            FlipYearTheme(themeMode = AppThemeMode.LIGHT) {
                TodayScreen(
                    uiState = FlipYearUiState(
                        isLoading = false,
                        mediaAccessLevel = MediaAccessLevel.FULL,
                        allPhotos = library,
                        allAccessiblePhotos = library
                    ),
                    onOpenMemory = {},
                    onOpenReunionPhoto = {},
                    onOpenMonth = { _, _ -> },
                    onOpenYearbook = {},
                    onTrash = onTrash,
                    onKeep = {},
                    onRequestMediaPermission = {}
                )
            }
        }
    }

    private fun nearAndReunionLibrary(today: CalendarDay): List<PhotoItemEntity> {
        val nearYear = nearAnniversary(today, 3)
        val secondNearYear = nearAnniversary(today, 2)
        val reunionYearA = today.year - 5
        val reunionYearB = today.year - 4
        return listOf(
            datePhoto(101, nearYear.minusDays(2)),
            datePhoto(102, nearYear.plusDays(2)),
            datePhoto(103, nearYear.plusDays(3)),
            datePhoto(104, secondNearYear),
            datePhoto(201, LocalDate.of(reunionYearA, 5, 1), labels = "FOOD"),
            datePhoto(202, LocalDate.of(reunionYearA, 7, 3), labels = "FOOD"),
            datePhoto(203, LocalDate.of(reunionYearB, 6, 2), labels = "FOOD")
        )
    }

    @Test
    fun nearDaysPreferExactAndResolveDefaultOffsetTiesTowardYesterday() {
        val exact = TodayCurator.curate(
            listOf(
                photo(1, 2024, 12, 25, 90),
                photo(2, 2024, 12, 26, 60),
                photo(3, 2024, 12, 27, 99)
            ),
            CalendarDay(2026, 12, 26)
        )!!
        assertEquals(TodayEditionKind.NEAR_DAYS, exact.kind)
        assertEquals(0, exact.picks.single().defaultOffset)
        assertEquals(2L, exact.picks.single().photo.id)

        val tie = TodayCurator.curate(
            listOf(photo(4, 2024, 12, 25), photo(5, 2024, 12, 27)),
            CalendarDay(2026, 12, 26)
        )!!
        assertEquals(-1, tie.picks.single().defaultOffset)
        assertEquals(4L, tie.picks.single().photo.id)
    }

    @Test
    fun nearDaysIncludeThreeDayEdgeButExcludeFourDayPhotos() {
        val edition = TodayCurator.curate(
            listOf(
                photo(1, 2021, 12, 29),
                photo(2, 2020, 12, 22),
                photo(3, 2019, 12, 26)
            ),
            CalendarDay(2026, 12, 26)
        )!!
        assertEquals(TodayEditionKind.NEAR_DAYS, edition.kind)
        assertEquals(3, edition.picks.single { it.year == 2021 }.defaultOffset)
        assertFalse(edition.picks.flatMap { it.days.values.flatten() }.any { it.id == 2L })
        assertTrue(edition.picks.flatMap { it.days.values.flatten() }.any { it.id == 1L })
    }

    @Test
    fun nearDaysHandleDecemberToJanuaryRollover() {
        val edition = TodayCurator.curate(
            listOf(photo(1, 2024, 12, 30)),
            CalendarDay(2026, 1, 1)
        )!!
        assertEquals(TodayEditionKind.NEAR_DAYS, edition.kind)
        assertEquals(2025, edition.picks.single().year)
        assertEquals(-2, edition.picks.single().defaultOffset)
    }

    @Test
    fun nearFallsBackToSameMonthThenLatest() {
        assertEquals(
            TodayEditionKind.SAME_MONTH,
            TodayCurator.curate(listOf(photo(1, 2022, 12, 2)), CalendarDay(2026, 12, 26))!!.kind
        )
        val latest = TodayCurator.curate(
            listOf(photo(1, 2024, 5, 2), photo(2, 2023, 4, 2)),
            CalendarDay(2026, 12, 26)
        )!!
        assertEquals(TodayEditionKind.LATEST, latest.kind)
        assertEquals(1L, latest.photos.single().id)
    }

    private fun reunionPhotos() = listOf(
        photo(1, 2022, 5, 1, labels = "FOOD"),
        photo(2, 2024, 6, 2, labels = "FOOD"),
        photo(3, 2022, 7, 3, labels = "FOOD"),
        photo(4, 2024, 8, 4, labels = "FOOD")
    )

    @Test
    fun reunionPicksSceneAcrossYearsWithUniqueDaysAndAscendingTime() {
        val result = TodayCurator.reunion(
            reunionPhotos(),
            CalendarDay(2026, 12, 26),
            at(2026, 12, 26),
            exclusions,
            emptySet(),
            shuffle = 1,
            mutedThemes = emptySet()
        )!!
        assertEquals(ReunionKind.SCENE, result.kind)
        assertEquals("scene:FOOD", result.themeKey)
        assertTrue(result.photos.size in 3..5)
        assertTrue(result.photos.map { it.takenAtMillis }.zipWithNext().all { it.first <= it.second })
        assertEquals(
            result.photos.size,
            result.photos.map { "${it.year}-${it.month}-${it.day}" }.distinct().size
        )
        assertTrue(result.photos.map { it.year }.distinct().size >= 2)
    }

    @Test
    fun reunionSelectionIsDeterministicForTodayAndShuffle() {
        val data = reunionPhotos()
        val first = TodayCurator.reunion(data, CalendarDay(2026, 12, 26), at(2026, 12, 26), exclusions, emptySet(), 19, emptySet())
        val second = TodayCurator.reunion(data.reversed(), CalendarDay(2026, 12, 26), at(2026, 12, 26), exclusions, emptySet(), 19, emptySet())
        assertEquals(first?.themeKey, second?.themeKey)
        assertEquals(first?.photos?.map { it.id }, second?.photos?.map { it.id })
    }

    @Test
    fun reunionExcludesRecentPhotosButAllowsCurrentYearPhotosOlderThanThirtyDays() {
        val now = at(2026, 12, 26)
        val photos = reunionPhotos() +
            photo(5, 2026, 10, 27, labels = "FOOD") +
            photo(6, 2026, 12, 6, labels = "FOOD")
        val result = TodayCurator.reunion(
            photos,
            CalendarDay(2026, 12, 26),
            now,
            exclusions,
            emptySet(),
            shuffle = 0,
            mutedThemes = emptySet()
        )!!
        assertTrue(result.photos.any { it.id == 5L })
        assertFalse(result.photos.any { it.id == 6L })
    }

    @Test
    fun mutedThemesAreSkippedAndExcludeIdsAndScreenshotsNeverAppear() {
        val muted = TodayCurator.reunion(
            reunionPhotos(), CalendarDay(2026, 12, 26), at(2026, 12, 26), exclusions,
            emptySet(), 0, setOf("scene:FOOD")
        )!!
        assertEquals(ReunionKind.CHANCE, muted.kind)

        val photos = reunionPhotos() +
            photo(5, 2023, 9, 9, labels = "FOOD", subtype = MediaSubtype.SCREENSHOT) +
            photo(6, 2026, 12, 26, labels = "FOOD")
        val result = TodayCurator.reunion(
            photos,
            CalendarDay(2026, 12, 26),
            at(2026, 12, 26),
            exclusions,
            excludeIds = setOf(1L),
            shuffle = 2,
            mutedThemes = emptySet()
        )!!
        assertEquals(ReunionKind.SCENE, result.kind)
        assertFalse(result.photos.any { it.id == 1L || it.id == 5L || it.id == 6L })
    }

    @Test
    fun reunionFallsBackToChanceAndRequiresThreeDistinctDays() {
        val sameYear = listOf(
            photo(1, 2024, 1, 1, labels = "FOOD"),
            photo(2, 2024, 2, 2, labels = "FOOD"),
            photo(3, 2024, 3, 3, labels = "FOOD")
        )
        assertEquals(
            ReunionKind.CHANCE,
            TodayCurator.reunion(
                sameYear, CalendarDay(2026, 12, 26), at(2026, 12, 26), exclusions, emptySet(), 0, emptySet()
            )!!.kind
        )
        assertNull(
            TodayCurator.reunion(
                sameYear.take(2), CalendarDay(2026, 12, 26), at(2026, 12, 26), exclusions, emptySet(), 0, emptySet()
            )
        )
    }

    @Test
    fun tidyPrefersUserPinnedKeepAndExcludesFavoritesAndKeptMembers() {
        val now = at(2026, 12, 1)
        val tidy = TodayCurator.tidy(
            listOf(
                photo(1, 2024, 3, 4, quality = 99, burst = "same", best = true),
                photo(2, 2024, 3, 4, quality = 40, burst = "same", pinned = true),
                photo(3, 2024, 3, 4, burst = "same"),
                photo(4, 2024, 3, 4, burst = "same", favorite = true),
                photo(5, 2024, 3, 4, burst = "same", status = PhotoStatus.KEPT)
            ),
            now
        )!!
        assertEquals(TidyKind.BURST, tidy.kind)
        assertEquals(2L, tidy.keep?.id)
        assertEquals(setOf(1L, 3L), tidy.candidates.map { it.id }.toSet())
    }

    @Test
    fun tidyScreenshotsApplyAgeReceiptDocumentAndMonthRules() {
        val nowDate = LocalDate.of(2026, 1, 30)
        val now = nowDate.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        fun dated(id: Long, date: LocalDate, score: Int = 0, labels: String = "") =
            photo(
                id, date.year, date.monthValue, date.dayOfMonth,
                subtype = MediaSubtype.SCREENSHOT, ocrScore = score, labels = labels
            )
        val october = (1L..15L).map { id ->
            dated(id, LocalDate.of(2025, 10, 1).plusDays(id - 1))
        }
        val photos = october + listOf(
            dated(20, LocalDate.of(2025, 4, 1)),
            dated(21, LocalDate.of(2025, 4, 2)),
            dated(22, LocalDate.of(2025, 4, 3)),
            dated(30, nowDate.minusDays(89)),
            dated(31, LocalDate.of(2025, 8, 1), score = 50),
            dated(32, LocalDate.of(2025, 7, 1), labels = SmartCategory.DOCUMENT.key)
        )
        val tidy = TodayCurator.tidy(photos, now)!!
        assertEquals(TidyKind.OLD_SCREENSHOTS, tidy.kind)
        assertEquals(2025, tidy.year)
        assertEquals(10, tidy.month)
        assertEquals(12, tidy.candidates.size)
        assertEquals((1L..12L).toList(), tidy.candidates.map { it.id })
        assertNull(TodayCurator.tidy(photos.filter { it.id >= 30L }, now))
    }

    @Test
    fun burstSuggestionWinsOverScreenshotSuggestionAndNothingQualifiedReturnsNull() {
        val now = at(2026, 12, 1)
        val burst = TodayCurator.tidy(
            listOf(
                photo(1, 2025, 1, 1, burst = "b", best = true),
                photo(2, 2025, 1, 1, burst = "b", subtype = MediaSubtype.SCREENSHOT),
                photo(3, 2025, 1, 1, subtype = MediaSubtype.SCREENSHOT)
            ),
            now
        )!!
        assertEquals(TidyKind.BURST, burst.kind)
        assertNull(
            TodayCurator.tidy(
                listOf(
                    photo(10, 2025, 1, 1, subtype = MediaSubtype.SCREENSHOT, status = PhotoStatus.KEPT),
                    photo(11, 2025, 1, 2, subtype = MediaSubtype.SCREENSHOT, favorite = true)
                ),
                now
            )
        )
    }

    @Test
    fun mutedThemePreferencesExpireAfterNinetyDaysAndSkipChance() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("today_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val prefs = TodayPreferences(context)
        val now = at(2026, 12, 1)
        prefs.mute("scene:FOOD", now)
        prefs.mute("chance", now)
        assertEquals(setOf("scene:FOOD"), prefs.mutedThemes(now + 30L * 86_400_000L))
        assertTrue(prefs.mutedThemes(now + 91L * 86_400_000L).isEmpty())
    }

    @Test
    fun tidyActionPassesOnlyUnreviewedNonFavoriteNonKeepPhotos() {
        val today = CalendarDay.today()
        val near = photo(1, today.year - 1, today.month, today.day)
        val members = listOf(
            photo(2, today.year, 5, 8, burst = "group", best = true),
            photo(3, today.year, 5, 8, burst = "group"),
            photo(4, today.year, 5, 8, burst = "group", favorite = true),
            photo(5, today.year, 5, 8, burst = "group", status = PhotoStatus.KEPT),
            photo(6, today.year, 5, 8, burst = "group")
        )
        val library = listOf(near) + members
        var trashed: List<PhotoItemEntity> = emptyList()
        composeRule.setContent {
            FlipYearTheme(themeMode = AppThemeMode.LIGHT) {
                TodayScreen(
                    uiState = FlipYearUiState(
                        isLoading = false,
                        mediaAccessLevel = MediaAccessLevel.FULL,
                        allPhotos = library,
                        allAccessiblePhotos = library
                    ),
                    onOpenMemory = {},
                    onOpenReunionPhoto = {},
                    onOpenMonth = { _, _ -> },
                    onOpenYearbook = {},
                    onTrash = { trashed = it },
                    onKeep = {},
                    onRequestMediaPermission = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_page_tidy").assertIsDisplayed()
        composeRule.onNodeWithTag("today_tidy_trash").performClick()
        composeRule.runOnIdle {
            assertEquals(setOf(3L, 6L), trashed.map { it.id }.toSet())
        }
    }

    @Test
    fun verticalSwipeUpOnTodayPagerShowsReunion() {
        val today = CalendarDay.today()
        val library = listOf(
            photo(1, today.year - 1, today.month, today.day),
            photo(10, today.year - 2, 4, 1, labels = "FOOD"),
            photo(11, today.year - 3, 5, 2, labels = "FOOD"),
            photo(12, today.year - 2, 6, 3, labels = "FOOD")
        )
        composeRule.setContent {
            FlipYearTheme(themeMode = AppThemeMode.LIGHT) {
                TodayScreen(
                    uiState = FlipYearUiState(
                        isLoading = false,
                        mediaAccessLevel = MediaAccessLevel.FULL,
                        allPhotos = library,
                        allAccessiblePhotos = library
                    ),
                    onOpenMemory = {},
                    onOpenReunionPhoto = {},
                    onOpenMonth = { _, _ -> },
                    onOpenYearbook = {},
                    onTrash = {},
                    onKeep = {},
                    onRequestMediaPermission = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_page_reunion").assertIsDisplayed()
    }

    @Test
    fun nearTitlesUseOffsetDatesAndExposeYearTicksAndPagePosition() {
        val today = CalendarDay.today()
        val library = nearAndReunionLibrary(today)
        showToday(library)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("today_year_ticks").assertExists()
        composeRule.onNodeWithText("1 / 2").assertIsDisplayed()

        composeRule.onNodeWithTag("today_day_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("三年前的后天").assertIsDisplayed()

        composeRule.onNodeWithTag("today_day_-2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("三年前的前天").assertIsDisplayed()

        val date = nearAnniversary(today, 3).plusDays(3)
        composeRule.onNodeWithTag("today_day_3").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("三年前的 ${date.monthValue} 月 ${date.dayOfMonth} 日").assertIsDisplayed()
    }

    @Test
    fun nearMultiPhotoDetailKeepsCommaWithDateText() {
        val today = CalendarDay.today()
        val date = nearAnniversary(today, 1)
        showToday(listOf(datePhoto(51, date), datePhoto(52, date)))
        composeRule.waitForIdle()

        composeRule.onNodeWithText(
            "${date.year} 年 ${date.monthValue} 月 ${date.dayOfMonth} 日，",
            useUnmergedTree = true
        ).assertIsDisplayed()
        composeRule.onNodeWithText("这天有 2 张").assertIsDisplayed()
    }

    @Test
    fun burstRemovalMarksFollowKeepSelectionAndFrameKeepsPhotoAspectRatio() {
        val today = CalendarDay.today()
        val burstDate = LocalDate.now().minusDays(180)
        val library = listOf(
            datePhoto(1, nearAnniversary(today, 1)),
            datePhoto(2, burstDate, burst = "burst", widthPx = 4000, heightPx = 3000),
            datePhoto(3, burstDate, burst = "burst"),
            datePhoto(4, burstDate, burst = "burst", best = true, widthPx = 4000, heightPx = 3000)
        )
        showToday(library)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_page_tidy").assertIsDisplayed()

        composeRule.onNodeWithTag("today_tidy_remove_mark_2", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("today_tidy_remove_mark_3", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("today_tidy_remove_mark_4", useUnmergedTree = true).assertDoesNotExist()
        val bounds = composeRule.onNodeWithTag("today_tidy_frame").fetchSemanticsNode().boundsInRoot
        assertEquals(4f / 3f, bounds.width / bounds.height, (4f / 3f) * 0.02f)

        composeRule.onNodeWithTag("today_tidy_thumb_3", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_tidy_remove_mark_2", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("today_tidy_remove_mark_3", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("today_tidy_remove_mark_4", useUnmergedTree = true).assertExists()
    }

    @Test
    fun selectedScreenshotHasRemovalMarkAndDeselectingRemovesIt() {
        val today = CalendarDay.today()
        val screenshotDate = LocalDate.now().minusDays(120)
        val library = listOf(
            datePhoto(1, nearAnniversary(today, 1)),
            datePhoto(20, screenshotDate, subtype = MediaSubtype.SCREENSHOT),
            datePhoto(21, screenshotDate.minusDays(1), subtype = MediaSubtype.SCREENSHOT)
        )
        showToday(library)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_page_tidy").assertIsDisplayed()
        composeRule.onNodeWithTag("today_tidy_remove_mark_20", useUnmergedTree = true).assertExists()

        composeRule.onNodeWithTag("today_tidy_thumb_20", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_tidy_remove_mark_20", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun everyReunionTileExposesItsYearTag() {
        val today = CalendarDay.today()
        val library = nearAndReunionLibrary(today)
        val expectedPhotos = TodayCurator.issue(
            photos = library,
            today = today,
            nowMillis = System.currentTimeMillis(),
            exclusions = exclusions,
            shuffle = 0,
            mutedThemes = emptySet()
        ).reunion!!.photos
        showToday(library)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_page_reunion").assertIsDisplayed()

        expectedPhotos.forEach { photo ->
            composeRule.onNodeWithTag("today_reunion_year_${photo.id}", useUnmergedTree = true).assertExists()
        }
    }
}
