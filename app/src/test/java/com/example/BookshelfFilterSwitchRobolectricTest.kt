package com.example

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.MediaAccessLevel
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.ui.BackgroundWorkFailure
import com.example.ui.BackgroundWorkKind
import com.example.ui.FlipYearUiState
import com.example.ui.MediaFilter
import com.example.ui.YearbookCoverCurator
import com.example.ui.YearbookSummary
import com.example.ui.screens.BookshelfScreen
import com.example.ui.screens.issue.IssueCover
import com.example.ui.screens.issue.buildIssueCover
import com.example.ui.theme.FlipYearTheme
import com.example.ui.theme.AppThemeMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class BookshelfFilterSwitchRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleItem(
        id: Long,
        year: Int,
        month: Int,
        isVideo: Boolean
    ): PhotoItemEntity = PhotoItemEntity(
        id = id,
        year = year,
        month = month,
        day = 10,
        takenAtMillis = year * 10_000L + month * 100L + id,
        mediaType = if (isVideo) "VIDEO" else "IMAGE",
        durationMs = if (isVideo) 12_000L else 0L,
        drawableName = "img_photo_kyoto",
        caption = if (isVideo) "Video $id" else "Photo $id",
        locationName = "Tokyo",
        fileSizeBytes = 2_000_000L,
        widthPx = 3000,
        heightPx = 4000,
        qualityScore = 88,
        status = PhotoStatus.UNREVIEWED.name
    )

    private fun buildState(
        allItems: List<PhotoItemEntity>,
        filter: MediaFilter,
        coverStyle: com.example.ui.theme.YearbookCoverStyle = com.example.ui.theme.YearbookCoverStyle.SINGLE
    ): FlipYearUiState {
        val filtered = when (filter) {
            MediaFilter.ALL -> allItems
            MediaFilter.PHOTOS -> allItems.filter { !it.isVideo }
            MediaFilter.VIDEOS -> allItems.filter { it.isVideo }
        }
        val books = filtered
            .groupBy { it.year }
            .entries
            .sortedByDescending { it.key }
            .mapIndexed { idx, (year, yearPhotos) ->
                val resolved = YearbookCoverCurator.resolveCoverPresentation(yearPhotos, null, coverStyle)
                YearbookSummary(
                    year = year,
                    coverPhoto = resolved.coverPhoto,
                    coverSlides = resolved.slides,
                    coverMode = resolved.mode,
                    coverIntervalSeconds = resolved.intervalSeconds,
                    customCoverPhotoIds = resolved.customPhotoIds,
                    effectiveIsCollage = resolved.effectiveIsCollage,
                    collageTemplateId = resolved.collageTemplateId,
                    collageSpacingDp = resolved.collageSpacingDp,
                    collageBackdrop = resolved.collageBackdrop,
                    collageSlotTransforms = resolved.collageSlotTransforms,
                    totalPhotos = yearPhotos.size,
                    videoCount = yearPhotos.count { it.isVideo },
                    unreviewedCount = yearPhotos.size,
                    keptCount = 0,
                    trashedCount = 0,
                    cleanedMonthsCount = 0,
                    totalMonthsCount = yearPhotos.map { it.month }.distinct().size,
                    reclaimableBytes = yearPhotos.sumOf { it.fileSizeBytes },
                    editionIndex = idx % 4
                )
            }
        return FlipYearUiState(
            isLoading = false,
            mediaAccessLevel = MediaAccessLevel.FULL,
            mediaFilter = filter,
            allPhotos = filtered,
            yearbooks = books,
            totalImageCount = allItems.count { !it.isVideo },
            totalVideoCount = allItems.count { it.isVideo }
        )
    }

    private fun pumpFrames() {
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
    }

    private fun renderIndexFailure(failures: Map<BackgroundWorkKind, BackgroundWorkFailure> = emptyMap(), onRetry: () -> Unit = {}) {
        composeRule.mainClock.autoAdvance = false
        val state = buildState(listOf(sampleItem(1, 2026, 5, false)), MediaFilter.ALL).copy(
            smartTagFailedCount = 1,
            smartTagLastError = "Synthetic image decode failure",
            backgroundWorkFailures = failures
        )
        composeRule.setContent {
            FlipYearTheme(themeMode = AppThemeMode.LIGHT) {
                BookshelfScreen(
                    uiState = state,
                    onOpenYearbook = {},
                    onRequestMediaPermission = {},
                    onRescanDeviceMedia = {},
                    onSelectFilter = {},
                    onLoadDemoArchive = {},
                    onRetryBackgroundWork = onRetry
                )
            }
        }
        pumpFrames()
        composeRule.onNodeWithTag("bookshelf_storage_summary").assertIsDisplayed()
    }

    @Test
    fun smartIndexFailureAloneDoesNotShowRecovery() {
        renderIndexFailure()
        composeRule.onNodeWithTag("background_work_recovery_card", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("background_work_retry_button", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun gpsFailureStillAllowsRetryWhenSmartIndexAlsoFailed() {
        var retried = false
        renderIndexFailure(
            mapOf(BackgroundWorkKind.GPS to BackgroundWorkFailure(BackgroundWorkKind.GPS, 1, "Synthetic GPS error", 0L)),
            onRetry = { retried = true }
        )
        composeRule.onNodeWithTag("background_work_recovery_card", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Synthetic GPS error", substring = true, useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Synthetic image decode failure", substring = true, useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("background_work_retry_button").performClick()
        composeRule.runOnIdle { assertTrue(retried) }
    }

    @Test
    fun switchAllToVideosSingleYearThenBackToPhotosMultiYear_inDarkTheme_doesNotCrash() {
        // Mirrors real Samsung library: 10 photos across 2026/2025/2024 + 3 videos only in 2025 (Dark Theme)
        // Manual clock avoids waiting forever on the intentional infinite Ken Burns cover slideshow loop.
        composeRule.mainClock.autoAdvance = false

        val allItems = listOf(
            sampleItem(1, 2026, 5, isVideo = false),
            sampleItem(2, 2026, 4, isVideo = false),
            sampleItem(3, 2026, 3, isVideo = false),
            sampleItem(4, 2025, 11, isVideo = false),
            sampleItem(5, 2025, 9, isVideo = false),
            sampleItem(6, 2025, 7, isVideo = false),
            sampleItem(7, 2025, 6, isVideo = true),
            sampleItem(8, 2025, 5, isVideo = true),
            sampleItem(9, 2025, 4, isVideo = true),
            sampleItem(10, 2024, 10, isVideo = false),
            sampleItem(11, 2024, 8, isVideo = false),
            sampleItem(12, 2024, 6, isVideo = false),
            sampleItem(13, 2024, 2, isVideo = false)
        )

        var filter by mutableStateOf(MediaFilter.ALL)

        composeRule.setContent {
            FlipYearTheme(themeMode = AppThemeMode.DARK) {
                BookshelfScreen(
                    uiState = buildState(allItems, filter),
                    onOpenYearbook = {},
                    onRequestMediaPermission = {},
                    onRescanDeviceMedia = {},
                    onSelectFilter = { filter = it },
                    onLoadDemoArchive = {}
                )
            }
        }

        pumpFrames()
        composeRule.onNodeWithTag("yearbook_card_2026").assertIsDisplayed()

        // Tap Videos (shrinks from 3 years to 1 year: 2025)
        composeRule.onNodeWithTag("filter_videos").performClick()
        pumpFrames()
        composeRule.onNodeWithTag("yearbook_card_2025").assertIsDisplayed()

        // Tap Photos (grows from 1 year to 3 years: 2026, 2025, 2024) — previously crashed with IndexOutOfBoundsException!
        composeRule.onNodeWithTag("filter_photos").performClick()
        pumpFrames()
        composeRule.onNodeWithTag("yearbook_card_2026").assertIsDisplayed()

        // Rapid toggle back and forth
        composeRule.onNodeWithTag("filter_videos").performClick()
        pumpFrames()
        composeRule.onNodeWithTag("filter_photos").performClick()
        pumpFrames()
        composeRule.onNodeWithTag("filter_all").performClick()
        pumpFrames()
        composeRule.onNodeWithTag("yearbook_card_2026").assertIsDisplayed()
    }

    @Test
    fun switchAllToVideosDisjointYearsThenPhotos_doesNotCrash() {
        composeRule.mainClock.autoAdvance = false

        // Disjoint years: videos in 2026 only, photos in 2025 & 2024 only
        val allItems = listOf(
            sampleItem(1, 2026, 5, isVideo = true),
            sampleItem(2, 2026, 4, isVideo = true),
            sampleItem(3, 2026, 3, isVideo = true),
            sampleItem(4, 2025, 11, isVideo = false),
            sampleItem(5, 2025, 9, isVideo = false),
            sampleItem(6, 2024, 8, isVideo = false),
            sampleItem(7, 2024, 2, isVideo = false)
        )

        var filter by mutableStateOf(MediaFilter.ALL)

        composeRule.setContent {
            FlipYearTheme(themeMode = AppThemeMode.LIGHT) {
                BookshelfScreen(
                    uiState = buildState(allItems, filter),
                    onOpenYearbook = {},
                    onRequestMediaPermission = {},
                    onRescanDeviceMedia = {},
                    onSelectFilter = { filter = it },
                    onLoadDemoArchive = {}
                )
            }
        }

        pumpFrames()
        composeRule.onNodeWithTag("filter_videos").performClick()
        pumpFrames()
        composeRule.onNodeWithTag("yearbook_card_2026").assertIsDisplayed()

        composeRule.onNodeWithTag("filter_photos").performClick()
        pumpFrames()
        composeRule.onNodeWithTag("yearbook_card_2025").assertIsDisplayed()
    }

    @Test
    fun switchFromNonZeroPageToFewerVideosThenPhotos_doesNotCrash() {
        val allItems = listOf(
            sampleItem(1, 2026, 5, isVideo = false),
            sampleItem(2, 2025, 8, isVideo = false),
            sampleItem(3, 2024, 6, isVideo = false),
            sampleItem(4, 2024, 5, isVideo = true),
            sampleItem(5, 2023, 3, isVideo = false)
        )

        var filter by mutableStateOf(MediaFilter.ALL)

        composeRule.setContent {
            FlipYearTheme {
                BookshelfScreen(
                    uiState = buildState(allItems, filter),
                    onOpenYearbook = {},
                    onRequestMediaPermission = {},
                    onRescanDeviceMedia = {},
                    onSelectFilter = { filter = it },
                    onLoadDemoArchive = {}
                )
            }
        }

        composeRule.waitForIdle()
        // Scroll to 2023 (page index 3) first
        composeRule.onNodeWithTag("year_wheel_2023").performClick()
        composeRule.waitForIdle()
        // Switch to Videos (only 1 year: 2024)
        composeRule.onNodeWithTag("filter_videos").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("yearbook_card_2024").assertIsDisplayed()
        // Switch to Photos (4 years: 2026, 2025, 2024, 2023)
        composeRule.onNodeWithTag("filter_photos").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("yearbook_card_2026").assertIsDisplayed()
    }

    @Test
    fun switchToEmptyVideosThenBackToPhotos_doesNotCrash() {
        composeRule.mainClock.autoAdvance = false

        val allItems = listOf(
            sampleItem(1, 2026, 5, isVideo = false),
            sampleItem(2, 2025, 8, isVideo = false)
        )

        var filter by mutableStateOf(MediaFilter.ALL)

        composeRule.setContent {
            FlipYearTheme(themeMode = AppThemeMode.DARK) {
                BookshelfScreen(
                    uiState = buildState(allItems, filter),
                    onOpenYearbook = {},
                    onRequestMediaPermission = {},
                    onRescanDeviceMedia = {},
                    onSelectFilter = { filter = it },
                    onLoadDemoArchive = {}
                )
            }
        }

        pumpFrames()
        // 没有视频时画报不再显示「视频」筛选，这里直接切状态，验证空视频档 → 照片档不崩、封面回来。
        composeRule.onNodeWithTag("filter_videos").assertDoesNotExist()
        composeRule.runOnIdle { filter = MediaFilter.VIDEOS }
        pumpFrames()
        composeRule.runOnIdle { filter = MediaFilter.PHOTOS }
        pumpFrames()
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("yearbook_card_2026").assertIsDisplayed()
    }

    @Test
    fun sameFilterDynamicBooksGrowth_fromOneYearToThreeYears_doesNotCrash() {
        var items by mutableStateOf(
            listOf(sampleItem(1, 2025, 6, isVideo = false))
        )

        composeRule.setContent {
            FlipYearTheme(themeMode = AppThemeMode.DARK) {
                BookshelfScreen(
                    uiState = buildState(items, MediaFilter.ALL),
                    onOpenYearbook = {},
                    onRequestMediaPermission = {},
                    onRescanDeviceMedia = {},
                    onSelectFilter = {},
                    onLoadDemoArchive = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("yearbook_card_2025").assertIsDisplayed()

        // Background scan finishes and adds 2026 & 2024 within the SAME MediaFilter
        composeRule.runOnIdle {
            items = listOf(
                sampleItem(10, 2026, 8, isVideo = false),
                sampleItem(1, 2025, 6, isVideo = false),
                sampleItem(20, 2024, 3, isVideo = false)
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("yearbook_card_2026").assertIsDisplayed()
    }

    @Test
    fun smartCollageCover_isRenderedOnEditorialShelf() {
        composeRule.mainClock.autoAdvance = false

        val allItems = listOf(
            sampleItem(1, 2026, 5, isVideo = false),
            sampleItem(2, 2026, 4, isVideo = false),
            sampleItem(3, 2026, 3, isVideo = false)
        )

        composeRule.setContent {
            FlipYearTheme(themeMode = AppThemeMode.LIGHT) {
                BookshelfScreen(
                    uiState = buildState(allItems, MediaFilter.ALL, com.example.ui.theme.YearbookCoverStyle.COLLAGE),
                    onOpenYearbook = {},
                    onRequestMediaPermission = {},
                    onRescanDeviceMedia = {},
                    onSelectFilter = {},
                    onLoadDemoArchive = {}
                )
            }
        }

        pumpFrames()
        composeRule.onNodeWithTag("yearbook_card_2026").assertIsDisplayed()
        composeRule.onNodeWithTag("yearbook_collage_cover_2026", useUnmergedTree = true).assertExists()
    }

    @Test
    fun redesignedBookshelfHero_declutteredCoverAndOnDemandLedger_works() {
        composeRule.mainClock.autoAdvance = false

        val allItems = listOf(
            sampleItem(1, 2026, 5, isVideo = false),
            sampleItem(2, 2026, 4, isVideo = true),
            sampleItem(3, 2025, 11, isVideo = false)
        )
        var openedFlipbookYear: Int? = null
        var startedCleanupYear: Int? = null

        composeRule.setContent {
            FlipYearTheme(themeMode = AppThemeMode.LIGHT) {
                BookshelfScreen(
                    uiState = buildState(allItems, MediaFilter.ALL).copy(
                        pendingTrashBytes = 12_000_000L
                    ),
                    onOpenYearbook = { openedFlipbookYear = it },
                    onStartYearCleanup = { year, _ -> startedCleanupYear = year },
                    onRequestMediaPermission = {},
                    onRescanDeviceMedia = {},
                    onSelectFilter = {},
                    onLoadDemoArchive = {}
                )
            }
        }

        pumpFrames()
        // Cover tap opens flipbook directly; redundant flipbook button is removed
        composeRule.onNodeWithTag("open_flipbook_button").assertDoesNotExist()
        composeRule.onNodeWithTag("yearbook_card_2026").assertIsDisplayed().performClick()
        pumpFrames()
        assert(openedFlipbookYear == 2026)

        // 整年整理移到了本期目录的「整理」印章，书架上不再有整理入口
        composeRule.onNodeWithTag("open_yearbook_button").assertDoesNotExist()
        assert(startedCleanupYear == null)

        // Tapping header storage summary opens on-demand ledger sheet
        composeRule.onNodeWithTag("bookshelf_storage_summary").assertIsDisplayed().performClick()
        pumpFrames()
        composeRule.onNodeWithTag("bookshelf_storage_ledger_sheet").assertIsDisplayed()
    }

    @Test
    fun coverYearText_fitsWithoutHorizontalClipping_onNarrowCardAndLargeFontScale() {
        composeRule.mainClock.autoAdvance = false
        val photo = sampleItem(1, 2026, 5, isVideo = false)
        val state = buildState(listOf(photo), MediaFilter.ALL)
        val model = buildIssueCover(state.yearbooks.first(), listOf(photo))

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.35f)) {
                FlipYearTheme(themeMode = AppThemeMode.DARK) {
                    IssueCover(
                        model = model,
                        onClick = {},
                        onLongClick = {},
                        modifier = Modifier.size(width = 236.dp, height = 372.dp)
                    )
                }
            }
        }

        pumpFrames()
        val cardNode = composeRule.onNodeWithTag("yearbook_cover_year_2026", useUnmergedTree = true).fetchSemanticsNode()
        val yearNode = composeRule.onNodeWithText("2026", useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        yearNode.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        assertTrue("Expected TextLayoutResult for cover year", layouts.isNotEmpty())
        val layout = layouts.first()
        val diag = "fontSize=${layout.layoutInput.style.fontSize}, " +
            "size=${layout.size}, " +
            "maxW=${layout.layoutInput.constraints.maxWidth}, " +
            "lineCount=${layout.lineCount}, lineEnd=${layout.getLineEnd(0)}, " +
            "lineRight=${layout.getLineRight(0)}, overflowH=${layout.didOverflowHeight}"
        assertTrue(
            "Expected cover year fontSize to adapt down on narrow 236dp card at 1.35x fontScale ($diag)",
            layout.layoutInput.style.fontSize.value < 65f
        )
        assertTrue("All 4 digits of '2026' must stay on line 0 ($diag)", layout.lineCount == 1 && layout.getLineEnd(0) == 4)
        assertFalse("Cover year '2026' must not overflow vertically ($diag)", layout.didOverflowHeight)
        assertTrue(
            "Cover year right edge must stay within available container width ($diag)",
            layout.getLineRight(0) <= layout.layoutInput.constraints.maxWidth
        )
        assertTrue(
            "Cover year bounds must fit strictly inside cover year slot",
            yearNode.boundsInRoot.right <= cardNode.boundsInRoot.right + 1f
        )
    }

    @Test
    fun verticalEditorialShelf_compactHeaderAndYearIndexRail_jumpsToTargetYear() {
        val allItems = listOf(
            sampleItem(1, 2026, 5, isVideo = false),
            sampleItem(2, 2025, 8, isVideo = false),
            sampleItem(3, 2024, 6, isVideo = false),
            sampleItem(4, 2023, 3, isVideo = false),
            sampleItem(5, 2022, 9, isVideo = false)
        )

        composeRule.setContent {
            FlipYearTheme(themeMode = AppThemeMode.LIGHT) {
                BookshelfScreen(
                    uiState = buildState(allItems, MediaFilter.ALL),
                    onOpenYearbook = {},
                    onRequestMediaPermission = {},
                    onRescanDeviceMedia = {},
                    onSelectFilter = {},
                    onLoadDemoArchive = {}
                )
            }
        }

        composeRule.waitForIdle()
        // 独立主题按钮与静态提示语已移除，刊头左大字与右侧设置+总信息两行齐平
        composeRule.onNodeWithTag("bookshelf_theme_button").assertDoesNotExist()
        composeRule.onNodeWithText("左右翻阅各期").assertDoesNotExist()
        composeRule.onNodeWithText("点封面看本期目录").assertDoesNotExist()

        val brand = composeRule.onNodeWithTag("bookshelf_brand_title").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val settings = composeRule.onNodeWithTag("bookshelf_settings_button").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val summary = composeRule.onNodeWithTag("bookshelf_storage_summary").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertTrue("Brand title should sit left of settings button", brand.right <= settings.left + 2f)
        assertTrue("Settings button should sit above summary row", settings.bottom <= summary.top + 2f)
        assertTrue(
            "Brand title should vertically overlap the right two-row block",
            brand.top < summary.bottom && brand.bottom > settings.top
        )

        // 去冗余：不再在双金线下重复显示当期年份标签；封面严格相对屏幕水平居中
        composeRule.onNodeWithTag("issue_number_label").assertDoesNotExist()
        val pagerBounds = composeRule.onNodeWithTag("bookshelf_3d_pager").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val cardBounds = composeRule.onNodeWithTag("yearbook_card_2026").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Cover should be optically centered horizontally (pagerCenter=${pagerBounds.center.x}, cardCenter=${cardBounds.center.x})",
            kotlin.math.abs(cardBounds.center.x - pagerBounds.center.x) <= 3f
        )

        // 右侧竖向年份索引尺与封面互不重叠且留有清晰间隔，封面刊号改为期号去重排版
        val railBounds = composeRule.onNodeWithTag("vertical_year_index_rail").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Right index rail should not overlap the cover card (cardRight=${cardBounds.right}, railLeft=${railBounds.left})",
            railBounds.left >= cardBounds.right - 1f
        )
        composeRule.onNodeWithText("ISSUE 01 · 丙午年刊", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("year_wheel_2023").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("yearbook_card_2023").assertIsDisplayed()
    }
}
