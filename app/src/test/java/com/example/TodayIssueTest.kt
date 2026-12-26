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
import com.example.data.TodayImpressionEntity
import com.example.data.smarttag.SmartCategory
import com.example.ui.CalendarDay
import com.example.ui.FlipYearUiState
import com.example.ui.MemoryReviewExclusions
import com.example.ui.ReunionKind
import com.example.ui.TodayCurator
import com.example.ui.TodayEditionKind
import com.example.ui.TodayHistory
import com.example.ui.TodayLine
import com.example.ui.TodayPreferences
import com.example.ui.TidyKind
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.FlipYearTheme
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

    @Test
    fun todayHistoryUsesNearAndTidyWindowsAndSeparatesReunionToday() {
        val todayEpochDay = CalendarDay(2026, 12, 26).epochDay()
        val history = TodayHistory.from(
            listOf(
                TodayImpressionEntity(1, TodayLine.NEAR.name, todayEpochDay - 7, todayEpochDay - 7, 1),
                TodayImpressionEntity(2, TodayLine.NEAR.name, todayEpochDay - 8, todayEpochDay - 8, 1),
                TodayImpressionEntity(3, TodayLine.NEAR.name, todayEpochDay, todayEpochDay, 1),
                TodayImpressionEntity(10, TodayLine.REUNION.name, todayEpochDay - 10, todayEpochDay - 10, 1),
                TodayImpressionEntity(11, TodayLine.REUNION.name, todayEpochDay, todayEpochDay, 1),
                TodayImpressionEntity(20, TodayLine.TIDY.name, todayEpochDay - 1, todayEpochDay - 1, 3),
                TodayImpressionEntity(21, TodayLine.TIDY.name, todayEpochDay, todayEpochDay, 3),
                TodayImpressionEntity(22, TodayLine.TIDY.name, todayEpochDay - 30, todayEpochDay - 30, 3)
            ),
            todayEpochDay,
            offerTidy = false
        )

        assertEquals(setOf(1L), history.nearSeen)
        assertEquals(mapOf(10L to todayEpochDay - 10), history.reunionLastShown)
        assertEquals(setOf(11L), history.reunionShownToday)
        assertEquals(setOf(20L), history.tidySnoozed)
        assertFalse(history.offerTidy)
    }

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
    fun nearDefaultsToNearestUnseenOffsetAndSelectsUnseenPhotoWithinDay() {
        val today = CalendarDay(2026, 12, 26)
        val yesterday = datePhoto(1, LocalDate.of(2024, 12, 25))
        val tomorrow = datePhoto(2, LocalDate.of(2024, 12, 27))
        val oneUnseenOffset = TodayCurator.curate(
            listOf(yesterday, tomorrow),
            today,
            seen = setOf(yesterday.id)
        )!!
        assertEquals(1, oneUnseenOffset.picks.single().defaultOffset)

        val allSeen = TodayCurator.curate(
            listOf(yesterday, tomorrow),
            today,
            seen = setOf(yesterday.id, tomorrow.id)
        )!!
        assertEquals(-1, allSeen.picks.single().defaultOffset)

        val bestSeen = photo(3, 2024, 12, 26, quality = 99)
        val secondUnseen = photo(4, 2024, 12, 26, quality = 40)
        val withinDay = TodayCurator.curate(
            listOf(bestSeen, secondUnseen),
            today,
            seen = setOf(bestSeen.id)
        )!!
        assertEquals(secondUnseen.id, withinDay.picks.single().photoAt(0).id)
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
    fun reunionHistoryRelaxesAndOnlyExcludesTodayShownPhotosWhenShuffling() {
        val today = CalendarDay(2026, 12, 26)
        val now = at(today.year, today.month, today.day)
        val photos = reunionPhotos() + photo(5, 2024, 9, 5, labels = "FOOD")
        val shownToday = TodayHistory(reunionShownToday = setOf(1L))

        val unshuffled = TodayCurator.issue(photos, today, now, history = shownToday).reunion!!
        assertTrue(unshuffled.photos.any { it.id == 1L })

        val directFiltered = TodayCurator.reunion(
            photos,
            today,
            now,
            exclusions,
            emptySet(),
            shuffle = 1,
            mutedThemes = emptySet(),
            extraBlockedIds = shownToday.reunionShownToday
        )!!
        assertFalse(directFiltered.photos.any { it.id == 1L })

        val shuffled = TodayCurator.issue(photos, today, now, shuffle = 1, history = shownToday).reunion!!
        assertFalse("shuffled ids=${shuffled.photos.map { it.id }}", shuffled.photos.any { it.id == 1L })

        val shownTenDaysAgo = TodayHistory(
            reunionLastShown = mapOf(1L to today.epochDay() - 10L)
        )
        val recentFiltered = TodayCurator.issue(photos, today, now, history = shownTenDaysAgo).reunion!!
        assertFalse(recentFiltered.photos.any { it.id == 1L })

        val tinyLibrary = photos.take(4)
        val allShownRecently = TodayHistory(
            reunionLastShown = tinyLibrary.associate { it.id to today.epochDay() - 10L }
        )
        assertNotNull(TodayCurator.issue(tinyLibrary, today, now, history = allShownRecently).reunion)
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
    fun tidySnoozesCandidatesAndSkipsAllSnoozedBursts() {
        val now = at(2026, 12, 1)
        val burst = listOf(
            photo(10, 2025, 1, 1, burst = "first", best = true, bytes = 10_000),
            photo(11, 2025, 1, 1, burst = "first", bytes = 9_000),
            photo(12, 2025, 1, 1, burst = "first", bytes = 8_000),
            photo(20, 2025, 2, 1, burst = "second", best = true, bytes = 2_000),
            photo(21, 2025, 2, 1, burst = "second", bytes = 1_000)
        )
        val nextBurst = TodayCurator.tidy(burst, now, snoozed = setOf(11L, 12L))!!
        assertEquals(TidyKind.BURST, nextBurst.kind)
        assertEquals(setOf(21L), nextBurst.candidates.map { it.id }.toSet())

        val screenshots = (30L..41L).map { id ->
            photo(id, 2025, 5, (id - 29).toInt(), subtype = MediaSubtype.SCREENSHOT)
        }
        val screenshotFallback = TodayCurator.tidy(
            burst + screenshots,
            now,
            snoozed = setOf(11L, 12L, 21L)
        )!!
        assertEquals(TidyKind.OLD_SCREENSHOTS, screenshotFallback.kind)
        assertEquals((30L..41L).toList(), screenshotFallback.candidates.map { it.id })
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
    fun tidyBackoffCountsIgnoredDaysAndActionResetsTheStreak() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("today_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val preferences = TodayPreferences(context)
        val day = CalendarDay(2026, 12, 1).epochDay()

        assertTrue(preferences.offerTidy(day))
        preferences.recordTidyShown(day)
        preferences.recordTidyShown(day)
        assertTrue(preferences.offerTidy(day + 1))
        preferences.recordTidyShown(day + 1)
        assertTrue(preferences.offerTidy(day + 2))
        preferences.recordTidyShown(day + 2)
        preferences.recordTidyShown(day + 3)

        assertTrue(preferences.offerTidy(day + 3))
        assertFalse(preferences.offerTidy(day + 4))
        assertTrue(preferences.offerTidy(day + 6))
        preferences.recordTidyAction(day + 6)
        assertEquals(0, context.getSharedPreferences("today_prefs", Context.MODE_PRIVATE).getInt("tidy_ignored_streak", -1))
        assertTrue(preferences.offerTidy(day + 7))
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
