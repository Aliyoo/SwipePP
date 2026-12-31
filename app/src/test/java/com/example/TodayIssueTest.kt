package com.example

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.MediaAccessLevel
import com.example.data.MediaSubtype
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.TodayImpressionEntity
import com.example.data.smarttag.SmartCategory
import com.example.ui.CalendarDay
import com.example.ui.FlipYearUiState
import com.example.ui.LocalFloatingDockInset
import com.example.ui.MemoryReviewExclusions
import com.example.ui.ScanErrorKind
import com.example.ui.ScanErrorState
import com.example.ui.ReunionKind
import com.example.ui.TodayCurator
import com.example.ui.TodayEditionKind
import com.example.ui.TodayHistory
import com.example.ui.TodayLine
import com.example.ui.TodayPreferences
import com.example.ui.TidyKind
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.MemoryReviewMode
import com.example.ui.components.computePhotoMatLayout
import com.example.ui.screens.MemoryReviewScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.screens.today.EndIssuePage
import com.example.ui.screens.today.todayNearTitle
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.FlipYearTheme
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar
import java.util.TimeZone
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

    private fun showToday(
        library: List<PhotoItemEntity>,
        onTrash: (List<PhotoItemEntity>) -> Unit = {},
        focusPhotoId: Long? = null,
        onOpenYearbookForYear: (Int) -> Unit = {},
        onOpenGallery: (PhotoItemEntity) -> Unit = {},
        onOpenMap: (PhotoItemEntity) -> Unit = {},
        onZenModeChanged: (Boolean) -> Unit = {},
        floatingDockInsetDp: Int = 0
    ) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("today_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        composeRule.setContent {
            FlipYearTheme(themeMode = AppThemeMode.LIGHT) {
                CompositionLocalProvider(LocalFloatingDockInset provides floatingDockInsetDp.dp) {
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
                        onOpenYearbookForYear = onOpenYearbookForYear,
                        onOpenGallery = onOpenGallery,
                        onOpenMap = onOpenMap,
                        onTrash = onTrash,
                        onKeep = {},
                        onRequestMediaPermission = {},
                        focusPhotoId = focusPhotoId,
                        onOpenSettings = {},
                        onZenModeChanged = onZenModeChanged
                    )
                }
            }
        }
    }

    @Test
    fun nearPhotoContextLinksCarryTheSamePhotoAndDate() {
        val today = LocalDate.now()
        val photoDate = if (today.monthValue == 2 && today.dayOfMonth == 29) {
            LocalDate.of(today.year - 4, 2, 29)
        } else {
            today.minusYears(1)
        }
        val target = photo(
            id = 771,
            year = photoDate.year,
            month = photoDate.monthValue,
            day = photoDate.dayOfMonth
        ).copy(locationName = "Seattle", latitude = 47.6, longitude = -122.3)
        var openedYear: Int? = null
        var galleryPhoto: PhotoItemEntity? = null
        var footprintPhoto: PhotoItemEntity? = null

        showToday(
            library = listOf(target),
            focusPhotoId = target.id,
            onOpenYearbookForYear = { openedYear = it },
            onOpenGallery = { galleryPhoto = it },
            onOpenMap = { footprintPhoto = it }
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("today_story_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_story_yearbook").performClick()
        assertEquals(target.year, openedYear)

        composeRule.onNodeWithTag("today_story_more").performClick()
        composeRule.onNodeWithText("在画廊查看同日照片").performClick()
        assertEquals(target.id, galleryPhoto?.id)
        assertEquals(target.day, galleryPhoto?.day)

        composeRule.onNodeWithTag("today_story_more").performClick()
        composeRule.onNodeWithText("在足迹查看此地").performClick()
        assertEquals(target.id, footprintPhoto?.id)
        assertEquals(target.locationName, footprintPhoto?.locationName)
    }

    @Test
    fun todayCaptionAndDateStayAboveFloatingDockInset() {
        val today = CalendarDay.today()
        val target = datePhoto(881, nearAnniversary(today, 3))
        val dockInsetDp = 70
        showToday(
            library = listOf(target),
            focusPhotoId = target.id,
            floatingDockInsetDp = dockInsetDp
        )
        composeRule.waitForIdle()

        val screenBottom = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.bottom
        val dockTop = screenBottom - with(composeRule.density) { dockInsetDp.dp.toPx() }
        val titleBounds = composeRule.onNodeWithTag("today_title").fetchSemanticsNode().boundsInRoot
        val dateBounds = composeRule.onNodeWithTag("today_detail_month_link").fetchSemanticsNode().boundsInRoot

        composeRule.onNodeWithTag("today_title").assertIsDisplayed()
        composeRule.onNodeWithTag("today_detail_month_link").assertIsDisplayed()
        assertTrue("Today 标题应在 Dock 上方", titleBounds.bottom < dockTop)
        assertTrue("Today 日期行应在 Dock 上方", dateBounds.bottom < dockTop)
    }

    private fun showTodayState(
        uiState: FlipYearUiState,
        onRequestMediaPermission: () -> Unit = {},
        onRetryScan: () -> Unit = {}
    ) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("today_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        composeRule.setContent {
            FlipYearTheme(themeMode = AppThemeMode.LIGHT) {
                TodayScreen(
                    uiState = uiState,
                    onOpenMemory = {},
                    onOpenReunionPhoto = {},
                    onOpenMonth = { _, _ -> },
                    onOpenYearbook = {},
                    onTrash = {},
                    onKeep = {},
                    onRequestMediaPermission = onRequestMediaPermission,
                    onRetryScan = onRetryScan
                )
            }
        }
    }

    @Test
    fun todayEmptyWithFullAccessExplainsThereIsNoContent() {
        showTodayState(FlipYearUiState(isLoading = false, mediaAccessLevel = MediaAccessLevel.FULL))
        composeRule.waitForIdle()

        composeRule.onNodeWithText("这里还没有照片").assertIsDisplayed()
        composeRule.onNodeWithText("拍下第一张后，今日会从你的相册里挑一张给你看。").assertIsDisplayed()
    }

    @Test
    fun todayEmptyWithoutAccessOffersPermissionRequest() {
        var requested = 0
        showTodayState(
            FlipYearUiState(isLoading = false, mediaAccessLevel = MediaAccessLevel.NONE),
            onRequestMediaPermission = { requested++ }
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithText("从你的相册开始").assertIsDisplayed()
        composeRule.onNodeWithTag("today_grant_media").performClick()
        assertEquals(1, requested)
    }

    @Test
    fun todayEmptyWithPartialAccessOffersAccessExpansion() {
        var requested = 0
        showTodayState(
            FlipYearUiState(isLoading = false, mediaAccessLevel = MediaAccessLevel.PARTIAL),
            onRequestMediaPermission = { requested++ }
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithText("仍有照片尚未接入").assertIsDisplayed()
        composeRule.onNodeWithTag("today_expand_media_access").performClick()
        assertEquals(1, requested)
    }

    @Test
    fun todayEmptyScanFailureOffersRetry() {
        var retried = 0
        showTodayState(
            FlipYearUiState(
                isLoading = false,
                mediaAccessLevel = MediaAccessLevel.FULL,
                scanError = ScanErrorState(ScanErrorKind.QUERY_FAILED)
            ),
            onRetryScan = { retried++ }
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithText("暂时无法整理相册").assertIsDisplayed()
        composeRule.onNodeWithText("相册索引查询失败").assertIsDisplayed()
        composeRule.onNodeWithTag("today_retry_scan").performClick()
        assertEquals(1, retried)
    }

    @Test
    fun todayEmptyShowsScanningStateWhileDeviceMediaIsScanning() {
        showTodayState(
            FlipYearUiState(
                isLoading = false,
                isScanningDevice = true,
                mediaAccessLevel = MediaAccessLevel.FULL
            )
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithText("正在翻看本机相册").assertIsDisplayed()
        composeRule.onNodeWithText("扫描完成后，今日影集会更新。").assertIsDisplayed()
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
        composeRule.onNodeWithTag("today_issue_lip").assertDoesNotExist()
    }

    @Test
    fun nearPageKeepsDateIndexAndYearbookEntryWithoutShuffleOrBottomBar() {
        val today = CalendarDay.today()
        val date = nearAnniversary(today, 3)
        val earlierDate = nearAnniversary(today, 4)
        showToday(
            listOf(
                datePhoto(87, date).copy(qualityScore = 95),
                datePhoto(88, earlierDate).copy(qualityScore = 60, locationName = "Seattle")
            )
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("today_story_header").assertIsDisplayed()
        composeRule.onNodeWithTag("today_story_position").assertDoesNotExist()
        composeRule.onNodeWithTag("today_zen_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("today_story_more").assertIsDisplayed()
        composeRule.onNodeWithTag("today_next_chapter_cue").assertIsDisplayed()
        composeRule.onNodeWithTag("today_near_next_photo").assertDoesNotExist()
        composeRule.onNodeWithTag("today_issue_lip").assertDoesNotExist()
        composeRule.onNodeWithTag("today_open_date_index").assertIsDisplayed()
        composeRule.onNodeWithText("历年近日").assertIsDisplayed()
        assertEquals(1, composeRule.onAllNodesWithTag("today_open_date_index").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("today_year_ticks").assertDoesNotExist()

        composeRule.onNodeWithTag("today_story_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_actions_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("today_story_yearbook").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("关闭面板").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_actions_sheet").assertDoesNotExist()

        composeRule.onNodeWithTag("today_open_date_index").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_date_index_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("today_date_index_title").assertIsDisplayed()
        composeRule.onNodeWithTag("today_year_ticks").assertIsDisplayed()
        composeRule.onNodeWithTag("today_day_ruler").assertIsDisplayed()
        composeRule.onNodeWithTag("today_date_index_done").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_date_index_sheet").assertDoesNotExist()
    }

    @Test
    fun nearDateIndexSelectsOffsetsFromHeaderEntry() {
        val today = CalendarDay.today()
        showToday(nearAndReunionLibrary(today))
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("today_story_header").assertIsDisplayed()
        composeRule.onNodeWithTag("today_open_date_index").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_year_ticks").assertExists()

        composeRule.onNodeWithTag("today_day_2").performClick()
        composeRule.onNodeWithTag("today_date_index_done").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("三年前的后天").assertIsDisplayed()

        composeRule.onNodeWithTag("today_open_date_index").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_day_-2").performClick()
        composeRule.onNodeWithTag("today_date_index_done").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("三年前的前天").assertIsDisplayed()

        val baseDate = nearAnniversary(today, 3)
        val date = baseDate.plusDays(3)
        composeRule.onNodeWithTag("today_open_date_index").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_day_3").performClick()
        composeRule.onNodeWithTag("today_date_index_done").performClick()
        composeRule.waitForIdle()
        val expectedThreeDayTitle = if (date.year != baseDate.year) {
            "${date.year} 年 ${date.monthValue} 月 ${date.dayOfMonth} 日"
        } else {
            "三年前的 ${date.monthValue} 月 ${date.dayOfMonth} 日"
        }
        composeRule.onNodeWithTag("today_title").assertIsDisplayed().assertTextEquals(expectedThreeDayTitle)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h800dp-xxhdpi")
    fun nearPageHasNoShuffleActionOnNarrowScreens() {
        val today = CalendarDay.today()
        val date = nearAnniversary(today, 3)
        showToday(
            listOf(
                datePhoto(31, date).copy(qualityScore = 95),
                datePhoto(32, date).copy(qualityScore = 60, locationName = "Seattle")
            )
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("today_near_next_photo").assertDoesNotExist()
        composeRule.onNodeWithTag("today_issue_lip").assertDoesNotExist()
        composeRule.onNodeWithTag("today_near_favorite").assertDoesNotExist()
        composeRule.onNodeWithTag("today_open_date_index").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h800dp-xxhdpi")
    fun nearDayRulerFitsAndScrollsOnNarrowScreens() {
        val today = CalendarDay.today()
        val date = nearAnniversary(today, 3)
        val selectedDate = date.plusDays(3)
        showToday(listOf(datePhoto(31, date), datePhoto(32, selectedDate)))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_open_date_index").performClick()
        composeRule.waitForIdle()

        val screenBounds = composeRule.onNodeWithTag("today_screen").fetchSemanticsNode().boundsInRoot
        val rulerBounds = composeRule.onNodeWithTag("today_day_ruler").fetchSemanticsNode().boundsInRoot
        assertTrue(rulerBounds.width <= screenBounds.width + 1f)
        composeRule.onNodeWithTag("today_day_ruler").performTouchInput { swipeLeft() }
        composeRule.onNodeWithTag("today_day_3").performClick()
        composeRule.onNodeWithTag("today_date_index_done").performClick()
        composeRule.waitForIdle()
        val expectedSelectedTitle = if (selectedDate.year != date.year) {
            "${selectedDate.year} 年 ${selectedDate.monthValue} 月 ${selectedDate.dayOfMonth} 日"
        } else {
            "三年前的 ${selectedDate.monthValue} 月 ${selectedDate.dayOfMonth} 日"
        }
        composeRule.onNodeWithTag("today_title").assertIsDisplayed().assertTextEquals(expectedSelectedTitle)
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
    @Config(sdk = [36], qualifiers = "w360dp-h640dp-xxhdpi")
    fun compactTidyPageScrollsWithoutCollapsingBurstPreview() {
        val today = CalendarDay.today()
        val burstDate = LocalDate.now().minusDays(180)
        showToday(
            listOf(
                datePhoto(1, nearAnniversary(today, 1)),
                datePhoto(2, burstDate, burst = "compact", widthPx = 4000, heightPx = 3000),
                datePhoto(3, burstDate, burst = "compact"),
                datePhoto(4, burstDate, burst = "compact", best = true, widthPx = 4000, heightPx = 3000)
            ),
            floatingDockInsetDp = 70
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_page_tidy").assertIsDisplayed()

        val frame = composeRule.onNodeWithTag("today_tidy_frame")
        assertTrue(frame.fetchSemanticsNode().boundsInRoot.height > 200f)
        composeRule.onNodeWithTag("today_tidy_scroll").performTouchInput { swipeUp() }
        composeRule.onNodeWithTag("today_tidy_trash").assertIsDisplayed()
        assertTrue(frame.fetchSemanticsNode().boundsInRoot.height > 200f)
    }

    @Test
    fun selectedScreenshotHasRemovalMarkAndDeselectingRemovesIt() {
        val today = CalendarDay.today()
        val screenshotDate = LocalDate.now().minusMonths(4).withDayOfMonth(15)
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

    @Test
    fun calendarDayEpochDayMatchesLocalDateAndLenientFeb29Rollover() {
        val sampleDates = listOf(
            LocalDate.of(1900, 3, 1),
            LocalDate.of(1970, 1, 1),
            LocalDate.of(1999, 12, 31),
            LocalDate.of(2000, 2, 29),
            LocalDate.of(2000, 3, 1),
            LocalDate.of(2024, 2, 29),
            LocalDate.of(2025, 1, 1),
            LocalDate.of(2026, 12, 31)
        )
        sampleDates.forEach { date ->
            assertEquals(
                date.toEpochDay(),
                CalendarDay(date.year, date.monthValue, date.dayOfMonth).epochDay()
            )
        }
        val calendarFeb29NonLeap = Calendar.getInstance(TimeZone.getTimeZone("UTC")).run {
            clear()
            set(2025, Calendar.FEBRUARY, 29)
            timeInMillis.floorDiv(86_400_000L)
        }
        assertEquals(calendarFeb29NonLeap, CalendarDay(2025, 2, 29).epochDay())
        assertEquals(LocalDate.of(2025, 3, 1).toEpochDay(), CalendarDay(2025, 2, 29).epochDay())
    }

    @Test
    fun sameDayResumePreservesCurrentPageAndTidyDoneState() {
        val today = CalendarDay.today()
        val burstDate = LocalDate.now().minusDays(180)
        val library = listOf(
            datePhoto(1, nearAnniversary(today, 1)),
            datePhoto(2, burstDate, burst = "burst", best = true),
            datePhoto(3, burstDate, burst = "burst")
        )
        val owner = object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle get() = registry
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("today_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        composeRule.runOnIdle { owner.registry.currentState = Lifecycle.State.RESUMED }
        composeRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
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
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_page_tidy").assertIsDisplayed()
        composeRule.onNodeWithTag("today_tidy_trash").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("这一件理好了").assertIsDisplayed()

        // Simulate returning from a secondary screen on the same day.
        composeRule.runOnIdle {
            owner.registry.currentState = Lifecycle.State.STARTED
            owner.registry.currentState = Lifecycle.State.RESUMED
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_page_tidy").assertIsDisplayed()
        composeRule.onNodeWithText("这一件理好了").assertIsDisplayed()
    }

    @Test
    fun endIssuePageUsesGenericYearbookLabelWhenNoYearbooksExist() {
        composeRule.setContent {
            FlipYearTheme(themeMode = AppThemeMode.LIGHT) {
                EndIssuePage(
                    uiState = FlipYearUiState(isLoading = false, yearbooks = emptyList()),
                    viewedCount = 2,
                    movedCount = 0,
                    onOpenYearbook = {}
                )
            }
        }
        composeRule.onNodeWithText("翻开年鉴").assertIsDisplayed()
        composeRule.onNodeWithText("翻开 0").assertDoesNotExist()
    }

    @Test
    fun burstKeepSwitchNeverMarksOrTrashesFavoritedOriginalKeep() {
        val today = CalendarDay.today()
        val burstDate = LocalDate.now().minusDays(180)
        val library = listOf(
            datePhoto(1, nearAnniversary(today, 1)),
            datePhoto(2, burstDate, burst = "burst", best = true, favorite = true),
            datePhoto(3, burstDate, burst = "burst"),
            datePhoto(4, burstDate, burst = "burst")
        )
        var trashed: List<PhotoItemEntity> = emptyList()
        showToday(library, onTrash = { trashed = it })
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_page_tidy").assertIsDisplayed()

        // Switch keep from favorited photo 2 to photo 3: photo 2 must stay protected.
        composeRule.onNodeWithTag("today_tidy_thumb_3", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_tidy_remove_mark_2", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("today_tidy_protected_mark_2", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("today_tidy_remove_mark_4", useUnmergedTree = true).assertExists()

        composeRule.onNodeWithTag("today_tidy_trash").performClick()
        composeRule.runOnIdle {
            assertEquals(setOf(4L), trashed.map { it.id }.toSet())
        }
    }

    @Test
    fun dayRulerIsHiddenOnLatestFallbackEdition() {
        val today = CalendarDay.today()
        val otherMonth = if (today.month == 6) 1 else 6
        showToday(listOf(photo(1, today.year - 1, otherMonth, 10)))
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("today_page_near").assertIsDisplayed()
        composeRule.onNodeWithTag("today_day_0").assertDoesNotExist()
    }

    @Test
    fun todayNearTitleUsesExplicitYearWhenThreeDayOffsetCrossesYearBoundary() {
        val resources = ApplicationProvider.getApplicationContext<Context>().resources
        val crossYear = todayNearTitle(
            resources = resources,
            kind = TodayEditionKind.NEAR_DAYS,
            pickYear = 2025,
            offset = -3,
            today = CalendarDay(2026, 1, 1),
            photo = photo(1, 2024, 12, 29)
        )
        assertEquals("2024 年 12 月 29 日", crossYear)

        val sameYear = todayNearTitle(
            resources = resources,
            kind = TodayEditionKind.NEAR_DAYS,
            pickYear = 2023,
            offset = 3,
            today = CalendarDay(2026, 12, 26),
            photo = photo(2, 2023, 12, 29)
        )
        assertEquals("三年前的 12 月 29 日", sameYear)
    }

    @Test
    fun tidyDoneRestoresCardWhenPhotosRevertViaUndo() {
        val today = CalendarDay.today()
        val burstDate = LocalDate.now().minusDays(180)
        val initial = listOf(
            datePhoto(1, nearAnniversary(today, 1)),
            datePhoto(2, burstDate, burst = "burst", best = true),
            datePhoto(3, burstDate, burst = "burst")
        )
        var liveLibrary by mutableStateOf(initial)
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("today_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        composeRule.setContent {
            FlipYearTheme(themeMode = AppThemeMode.LIGHT) {
                TodayScreen(
                    uiState = FlipYearUiState(
                        isLoading = false,
                        mediaAccessLevel = MediaAccessLevel.FULL,
                        allPhotos = liveLibrary,
                        allAccessiblePhotos = liveLibrary
                    ),
                    onOpenMemory = {},
                    onOpenReunionPhoto = {},
                    onOpenMonth = { _, _ -> },
                    onOpenYearbook = {},
                    onTrash = { removed ->
                        val removedIds = removed.map { it.id }.toSet()
                        liveLibrary = liveLibrary.filterNot { it.id in removedIds }
                    },
                    onKeep = {},
                    onRequestMediaPermission = {},
                    onUndoTidy = { liveLibrary = initial }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_tidy_trash").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("这一件理好了").assertIsDisplayed()

        // Undo brings photo 3 back to UNREVIEWED and restores the tidy card automatically.
        composeRule.onNodeWithTag("today_tidy_undo_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_tidy_trash").assertIsDisplayed()
    }

    @Test
    fun curatedMemoryReviewOpensFocusedPhotoWithCuratedHeader() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("memory_review_curated", Context.MODE_PRIVATE).edit().clear().commit()
        val pool = listOf(
            photo(10, 2022, 5, 1),
            photo(11, 2023, 6, 2, widthPx = 4000, heightPx = 3000),
            photo(12, 2024, 7, 3)
        )
        composeRule.setContent {
            FlipYearTheme(themeMode = AppThemeMode.LIGHT) {
                MemoryReviewScreen(
                    uiState = FlipYearUiState(
                        isLoading = false,
                        mediaAccessLevel = MediaAccessLevel.FULL,
                        allPhotos = pool,
                        allAccessiblePhotos = pool
                    ),
                    autoStartMode = MemoryReviewMode.RANDOM,
                    autoStartFocusPhotoId = 11L,
                    autoStartLaunchToken = 100L,
                    curatedPhotoIds = listOf(10L, 11L, 12L),
                    onKeepPhoto = { _, _, _, done -> done(true) },
                    onTrashPhoto = { _, _, done -> done(true) },
                    onUndoLastAction = { _, _, done -> done(true) },
                    undoableRoundIds = emptySet(),
                    onOpenVault = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("今日精选回顾").assertIsDisplayed()
        composeRule.onNodeWithTag("memory_review_card_date", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("memory_review_photo_mat", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("photo_mat_head_margin", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("photo_mat_head_sunburst", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("photo_mat_foot_palette", useUnmergedTree = true).assertExists()
        val curatedPrefs = context.getSharedPreferences("memory_review_curated", Context.MODE_PRIVATE)
        assertEquals("10,11,12", curatedPrefs.getString("ids", null))
        assertEquals(1, curatedPrefs.getInt("index", -1))
        assertEquals(11L, curatedPrefs.getLong("current_id", -1L))
    }

    @Test
    fun nearPageSwitchesSameDayPhotosInPlaceViaFilmstrip() {
        val today = CalendarDay.today()
        val date = nearAnniversary(today, 2)
        val first = datePhoto(61, date).copy(qualityScore = 95)
        val second = datePhoto(62, date).copy(qualityScore = 60, locationName = "京都鸭川")
        showToday(listOf(first, second))
        composeRule.waitForIdle()

        // Direct in-place same-day switching without opening a sheet
        composeRule.onNodeWithTag("today_inline_same_day_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("today_inline_same_day_thumb_62", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(
            "${date.year} 年 ${date.monthValue} 月 ${date.dayOfMonth} 日，京都鸭川，",
            useUnmergedTree = true
        ).assertIsDisplayed()
        composeRule.onNodeWithTag("today_inline_same_day_thumb_61", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()

        // Same-day filmstrip inside the Date Index drawer also stays in sync
        composeRule.onNodeWithTag("today_open_date_index").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("today_same_day_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("today_same_day_counter", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("today_same_day_next").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("today_same_day_thumb_61", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_same_day_thumb_62", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("today_date_index_done").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(
            "${date.year} 年 ${date.monthValue} 月 ${date.dayOfMonth} 日，京都鸭川，",
            useUnmergedTree = true
        ).assertIsDisplayed()
    }

    @Test
    fun nearPageDoubleTapFavoriteTogglesPhotoAndReflectsInEndStats() {
        val today = CalendarDay.today()
        val date = nearAnniversary(today, 1)
        val initial = listOf(datePhoto(71, date, favorite = false))
        var liveLibrary by mutableStateOf(initial)
        val toggled = mutableListOf<Pair<Long, Boolean>>()
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("today_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        composeRule.setContent {
            FlipYearTheme(themeMode = AppThemeMode.LIGHT) {
                TodayScreen(
                    uiState = FlipYearUiState(
                        isLoading = false,
                        mediaAccessLevel = MediaAccessLevel.FULL,
                        allPhotos = liveLibrary,
                        allAccessiblePhotos = liveLibrary
                    ),
                    onOpenMemory = {},
                    onOpenReunionPhoto = {},
                    onOpenMonth = { _, _ -> },
                    onOpenYearbook = {},
                    onTrash = {},
                    onKeep = {},
                    onRequestMediaPermission = {},
                    onToggleFavorite = { target, fav ->
                        toggled += target.id to fav
                        liveLibrary = liveLibrary.map { if (it.id == target.id) it.copy(isFavorite = fav) else it }
                    }
                )
            }
        }
        composeRule.waitForIdle()

        // Direct visible favorite seal toggles favorite on and off, and double-tap toggles it back on
        composeRule.onNodeWithTag("today_near_favorite").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_near_favorite").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_photo", useUnmergedTree = true).performTouchInput { doubleClick() }
        composeRule.waitForIdle()
        assertEquals(listOf(71L to true, 71L to false, 71L to true), toggled)

        // Advance to End colophon via subtle cue and verify favorite count + back to cover
        composeRule.onNodeWithTag("today_issue_lip").assertDoesNotExist()
        composeRule.onNodeWithTag("today_next_chapter_cue").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_page_end").assertIsDisplayed()
        composeRule.onNodeWithText("看了 1 张，珍藏 1 张").assertIsDisplayed()

        composeRule.onNodeWithTag("today_end_back_to_cover").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_page_near").assertIsDisplayed()
    }

    @Test
    fun nearYearbookEntryUsesSelectedYearAndLandscapeRendersFullBleedPoster() {
        val today = CalendarDay.today()
        val olderDate = nearAnniversary(today, 3)
        val newerDate = nearAnniversary(today, 1)
        val library = listOf(
            datePhoto(81, olderDate, widthPx = 4000, heightPx = 3000),
            datePhoto(82, newerDate, widthPx = 4000, heightPx = 3000)
        )
        var openedYear: Int? = null
        showToday(library, onOpenYearbookForYear = { openedYear = it })
        composeRule.waitForIdle()

        val screenBounds = composeRule.onNodeWithTag("today_screen").fetchSemanticsNode().boundsInRoot
        val photoBounds = composeRule.onNodeWithTag("today_photo", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertEquals(screenBounds.width, photoBounds.width, 2f)

        composeRule.onNodeWithText("三年前的今天").assertIsDisplayed()
        composeRule.onNodeWithTag("today_story_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_actions_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("today_story_yearbook").performClick()
        assertEquals(olderDate.year, openedYear)
    }

    @Test
    fun nearDateIndexSwitchesYearAndLandscapeRendersFullBleedPoster() {
        val today = CalendarDay.today()
        val olderDate = nearAnniversary(today, 3)
        val newerDate = nearAnniversary(today, 1)
        showToday(
            listOf(
                datePhoto(81, olderDate, widthPx = 4000, heightPx = 3000),
                datePhoto(82, newerDate, widthPx = 4000, heightPx = 3000)
            )
        )
        composeRule.waitForIdle()

        val screenBounds = composeRule.onNodeWithTag("today_screen").fetchSemanticsNode().boundsInRoot
        val photoBounds = composeRule.onNodeWithTag("today_photo", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertEquals(screenBounds.width, photoBounds.width, 2f)
        composeRule.onNodeWithText("三年前的今天").assertIsDisplayed()

        composeRule.onNodeWithTag("today_open_date_index").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_year_chip_${newerDate.year}", useUnmergedTree = true).performClick()
        composeRule.onNodeWithTag("today_date_index_done").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("一年前的今天").assertIsDisplayed()
    }

    @Test
    fun screenshotTidySelectAllToggleClearsAndRestoresAllSelections() {
        val today = CalendarDay.today()
        val screenshotDate = LocalDate.now().minusMonths(4).withDayOfMonth(15)
        val library = listOf(
            datePhoto(1, nearAnniversary(today, 1)),
            datePhoto(90, screenshotDate, subtype = MediaSubtype.SCREENSHOT),
            datePhoto(91, screenshotDate.minusDays(1), subtype = MediaSubtype.SCREENSHOT)
        )
        showToday(library)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_page_tidy").assertIsDisplayed()

        composeRule.onNodeWithTag("today_tidy_select_all_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_tidy_remove_mark_90", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("today_tidy_remove_mark_91", useUnmergedTree = true).assertDoesNotExist()

        composeRule.onNodeWithTag("today_tidy_select_all_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_tidy_remove_mark_90", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("today_tidy_remove_mark_91", useUnmergedTree = true).assertExists()
    }

    @Test
    fun nearZenModeHidesChromeAndTapOnPhotoRestoresIt() {
        val today = CalendarDay.today()
        val library = listOf(datePhoto(201, nearAnniversary(today, 2)))
        val zenHistory = mutableListOf<Boolean>()
        showToday(library, onZenModeChanged = { zenHistory += it })
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("today_story_header").assertIsDisplayed()
        composeRule.onNodeWithTag("today_title").assertIsDisplayed()
        composeRule.onNodeWithTag("today_zen_toggle").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("today_story_header").assertDoesNotExist()
        composeRule.onNodeWithTag("today_title").assertDoesNotExist()
        assertEquals(true, zenHistory.lastOrNull())

        // Single-tap anywhere on the photograph exits Zen Mode cleanly without opening memory reader
        composeRule.onNodeWithTag("today_photo", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_story_header").assertIsDisplayed()
        composeRule.onNodeWithTag("today_title").assertIsDisplayed()
        assertEquals(false, zenHistory.lastOrNull())
    }

    @Test
    fun chronoFilmDialDisplaysForMultiYearNearEdition() {
        val today = CalendarDay.today()
        val older = nearAnniversary(today, 3)
        val newer = nearAnniversary(today, 1)
        val library = listOf(
            datePhoto(211, older),
            datePhoto(212, newer)
        )
        showToday(library)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("today_chrono_dial").assertIsDisplayed()
        composeRule.onNodeWithTag("today_year_ticks").assertDoesNotExist()
    }

    @Test
    fun reunionTimeBridgeDeckAndTimelineSwitchCardsAndOpenMap() {
        val today = CalendarDay.today()
        val library = nearAndReunionLibrary(today).map { item ->
            if (item.id >= 200L) item.copy(locationName = "东京涩谷", latitude = 35.6595, longitude = 139.7004)
            else item
        }
        var mappedPhoto: PhotoItemEntity? = null
        showToday(library, onOpenMap = { mappedPhoto = it })
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("today_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_page_reunion").assertIsDisplayed()
        composeRule.onNodeWithTag("today_reunion_deck").assertIsDisplayed()
        composeRule.onNodeWithTag("today_reunion_timeline").assertIsDisplayed()
        composeRule.onNodeWithTag("today_reunion_year_203", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()

        // Tap the map bridge action on a place/location reunion
        composeRule.onNodeWithTag("today_reunion_open_map").assertIsDisplayed().performClick()
        composeRule.runOnIdle {
            assertTrue(mappedPhoto != null)
        }
    }

    @Test
    fun burstDarkroomLoupePreservesSyncZoomAcrossCandidateSwitch() {
        val today = CalendarDay.today()
        val burstDate = LocalDate.now().minusDays(180)
        val library = listOf(
            datePhoto(231, nearAnniversary(today, 1)),
            datePhoto(232, burstDate, burst = "burst_loupe", best = true),
            datePhoto(233, burstDate, burst = "burst_loupe")
        )
        showToday(library)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_page_tidy").assertIsDisplayed()

        // Engage 2.4x sync-zoom loupe
        composeRule.onNodeWithTag("today_loupe_sync_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("today_loupe_zoom_toggle").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_loupe_sync_badge").assertIsDisplayed()

        // Switching candidate preserves the synchronized 2.4x zoom state
        composeRule.onNodeWithTag("today_tidy_thumb_233", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_loupe_sync_badge").assertIsDisplayed()

        // Tapping sync badge resets loupe cleanly
        composeRule.onNodeWithTag("today_loupe_sync_badge").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_loupe_sync_badge").assertDoesNotExist()
    }

    @Test
    fun endIssuePageDisplaysChromaticPaletteStripAndExLibrisSeal() {
        val today = CalendarDay.today()
        val sample = datePhoto(241, nearAnniversary(today, 1))
        composeRule.setContent {
            FlipYearTheme(themeMode = AppThemeMode.LIGHT) {
                EndIssuePage(
                    uiState = FlipYearUiState(isLoading = false, yearbooks = emptyList()),
                    viewedCount = 3,
                    movedCount = 0,
                    viewedPhotos = listOf(sample),
                    monthlyReadCount = 4,
                    onOpenYearbook = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_end_palette_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("today_end_ex_libris").assertIsDisplayed()
        composeRule.onNodeWithText("本月第 4 期 · 阅毕", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun photoMatLayoutDynamicallyAdaptsMarginsToPreventPhotoOverlap() {
        val wellW = 336f
        val wellH = 520f

        // 4:3 landscape: generous headroom -> full sunburst + head label + foot palette + corners
        val landscape = computePhotoMatLayout(wellW, wellH, 4f / 3f, showEditorialMargins = true)
        assertTrue(landscape.showCorners)
        assertTrue(landscape.showHeadLabel)
        assertTrue(landscape.showHeadSunburst)
        assertTrue(landscape.sunburstHeightDp <= landscape.marginTopBottomDp - 24f + 0.01f)
        assertTrue(landscape.showFootPalette)

        // 4:5 slightly tall: medium headroom (~50dp) -> compact head label & foot palette, NO sunburst
        val fourFive = computePhotoMatLayout(wellW, wellH, 4f / 5f, showEditorialMargins = true)
        assertTrue(fourFive.showCorners)
        assertTrue(fourFive.showHeadLabel)
        assertFalse(fourFive.showHeadSunburst)
        assertTrue(fourFive.showFootPalette)

        // 3:4 portrait (~36dp margin): corners fit with clearance, NO cramped head/foot typography
        val threeFour = computePhotoMatLayout(wellW, wellH, 3f / 4f, showEditorialMargins = true)
        assertTrue(threeFour.showCorners)
        assertTrue(threeFour.cornerInsetDp + threeFour.cornerArmVerticalDp <= threeFour.marginTopBottomDp - 7.9f)
        assertFalse(threeFour.showHeadLabel)
        assertFalse(threeFour.showHeadSunburst)
        assertFalse(threeFour.showFootPalette)

        // 9:16 portrait (~21.75dp side margin): suppress corners & ornaments so nothing gets half-chopped
        val nineSixteen = computePhotoMatLayout(wellW, wellH, 9f / 16f, showEditorialMargins = true)
        assertFalse(nineSixteen.showCorners)
        assertFalse(nineSixteen.showHeadLabel)
        assertFalse(nineSixteen.showFootPalette)
        assertFalse(nineSixteen.showSideHairlines)

        // 9:21 narrow long image (~56.6dp side margin): side-safe corners + subtle side hairlines, NO head/foot
        val nineTwentyOne = computePhotoMatLayout(wellW, wellH, 9f / 21f, showEditorialMargins = true)
        assertTrue(nineTwentyOne.showCorners)
        assertTrue(nineTwentyOne.cornerInsetDp + nineTwentyOne.cornerArmHorizontalDp <= nineTwentyOne.marginLeftRightDp - 7.9f)
        assertTrue(nineTwentyOne.showSideHairlines)
        assertFalse(nineTwentyOne.showHeadLabel)
        assertFalse(nineTwentyOne.showFootPalette)
    }
}
