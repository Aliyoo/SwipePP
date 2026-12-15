package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.CompressionPreset
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.ui.CleanerEntrySource
import com.example.ui.CleanerMutationRejection
import com.example.ui.CleanupCardItem
import com.example.ui.GalleryEntry
import com.example.ui.TimelineSearchQuery
import com.example.ui.components.GallerySmartFilter
import com.example.ui.components.TimelineSearchFilterSheet
import com.example.ui.components.daysStagedInVault
import com.example.ui.components.formatVaultStagedLabel
import com.example.ui.components.formatVideoDuration
import com.example.ui.components.monthEnglishName
import com.example.ui.filterGalleryEntriesBySearch
import com.example.ui.screens.ArcCleanerScreen
import com.example.ui.screens.filterGalleryEntriesBySmartAndAlbum
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.FlipYearTheme
import com.example.ui.theme.ThemePreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class OverhaulVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun samplePhoto(
        id: Long,
        ts: Long,
        status: PhotoStatus = PhotoStatus.UNREVIEWED,
        burstGroupId: String? = null
    ): PhotoItemEntity = PhotoItemEntity(
        id = id,
        year = 2025,
        month = 8,
        day = 12,
        takenAtMillis = ts,
        fileSizeBytes = 3_000_000L,
        widthPx = 4000,
        heightPx = 3000,
        drawableName = "img_photo_kyoto",
        status = status.name,
        burstGroupId = burstGroupId,
        caption = "Photo $id",
        bucketName = "Camera"
    )

    @Test
    fun stage1_vaultStagedLabel_replacesFakeCountdown() {
        val now = 1_750_000_000_000L
        assertEquals(0, daysStagedInVault(now - 3_600_000L, now))
        assertEquals("已暂存 <1 天", formatVaultStagedLabel(now - 3_600_000L, now))
        assertEquals(5, daysStagedInVault(now - 5 * 86_400_000L, now))
        assertEquals("已暂存 5 天", formatVaultStagedLabel(now - 5 * 86_400_000L, now))
        assertFalse(formatVaultStagedLabel(now - 2 * 86_400_000L, now).contains("剩"))
    }

    @Test
    fun stage1_and_stage4_compressionCopyAndChineseMonthsAndThemeNames() {
        assertTrue(CompressionPreset.COMPACT.subtitle.contains("1920px"))
        assertEquals("一月", monthEnglishName(1))
        assertEquals("十二月", monthEnglishName(12))
        assertEquals("00:00", formatVideoDuration(0L))
        assertEquals("00:01", formatVideoDuration(1_000L))
        assertEquals("日光画廊", AppThemeMode.LIGHT.label)
        assertEquals("暗夜暗房", AppThemeMode.DARK.label)

        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("flipyear_theme_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        val prefs = ThemePreferences(context)
        assertFalse(prefs.hasSeenOnboardingGuide.value)
        prefs.markOnboardingGuideSeen()
        assertTrue(prefs.hasSeenOnboardingGuide.value)
        assertTrue(ThemePreferences(context).hasSeenOnboardingGuide.value)
    }

    @Test
    fun stage2_and_stage3_revisitModeProgressesToSessionCompletionWithEntrySpecificBackLabel() {
        val p1 = samplePhoto(1L, 1_000L, status = PhotoStatus.KEPT)
        val p2 = samplePhoto(2L, 2_000L, status = PhotoStatus.KEPT)
        val queue = listOf(
            CleanupCardItem.SinglePhoto(p1),
            CleanupCardItem.SinglePhoto(p2)
        )
        var openedVaultIds by mutableStateOf<Set<Long>?>(null)

        composeRule.setContent {
            FlipYearTheme {
                ArcCleanerScreen(
                    title = "重温足迹 · 杭州",
                    monthNumber = 8,
                    queue = queue,
                    undoStackDepth = 0,
                    onBack = {},
                    onKeepPhoto = { _, _, done -> done(true) },
                    onTrashPhoto = { _, done -> done(true) },
                    onKeepEntireStack = { _, _, done -> done(true) },
                    onKeepBestInStack = { _, _, done -> done(true) },
                    onTrashEntireStack = { _, done -> done(true) },
                    onSelectBestInStack = { _, _ -> },
                    onUndoSession = { null },
                    onOpenVaultForSession = { openedVaultIds = it },
                    includeReviewed = true,
                    entrySource = CleanerEntrySource.MAP
                )
            }
        }

        composeRule.waitForIdle()
        // Keep first card via button
        composeRule.onNodeWithTag("arc_keep_button").performClick()
        composeRule.waitForIdle()
        // Trash second card via button -> should reach session completion peak
        composeRule.onNodeWithTag("arc_trash_button").performClick()
        composeRule.waitForIdle()

        // Completion screen displays 3-column session-scoped telemetry dashboard and Footprint-specific back label
        composeRule.onNodeWithTag("completion_session_stats")
            .assertTextContains("留下", substring = true)
            .assertTextContains("移出", substring = true)
            .assertTextContains("1", substring = true)
        composeRule.onNodeWithText("返回足迹", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("completion_open_vault_button").assertIsDisplayed()
        composeRule.onNodeWithTag("completion_open_vault_button").performClick()
        composeRule.waitForIdle()

        assertEquals(setOf(2L), openedVaultIds)
    }


    @Test
    fun completionStateSurvivesSaveableRecreation() {
        val p1 = samplePhoto(21L, 1_000L, status = PhotoStatus.UNREVIEWED)
        val p2 = samplePhoto(22L, 2_000L, status = PhotoStatus.UNREVIEWED)
        val queue = listOf(
            CleanupCardItem.SinglePhoto(p1),
            CleanupCardItem.SinglePhoto(p2)
        )
        var openedVaultIds by mutableStateOf<Set<Long>?>(null)
        val restorationTester = StateRestorationTester(composeRule)

        restorationTester.setContent {
            FlipYearTheme {
                ArcCleanerScreen(
                    title = "整理 2025年八月",
                    monthNumber = 8,
                    queue = queue,
                    undoStackDepth = 0,
                    onBack = {},
                    onKeepPhoto = { _, _, done -> done(true) },
                    onTrashPhoto = { _, done -> done(true) },
                    onKeepEntireStack = { _, _, done -> done(true) },
                    onKeepBestInStack = { _, _, done -> done(true) },
                    onTrashEntireStack = { _, done -> done(true) },
                    onSelectBestInStack = { _, _ -> },
                    onUndoSession = { null },
                    onOpenVaultForSession = { openedVaultIds = it },
                    includeReviewed = false
                )
            }
        }

        composeRule.onNodeWithTag("arc_keep_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("arc_trash_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("completion_open_vault_button").assertIsDisplayed()

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithTag("completion_session_stats")
            .assertTextContains("移出", substring = true)
            .assertTextContains("1", substring = true)
        composeRule.onNodeWithTag("completion_open_vault_button").performClick()
        composeRule.waitForIdle()
        assertEquals(setOf(22L), openedVaultIds)
    }

    @Test
    fun stage3_completionTreasureEntryOpensRequestedMonth() {
        val treasured = samplePhoto(3L, 3_000L, status = PhotoStatus.UNREVIEWED).copy(isFavorite = true)
        val queue = listOf(CleanupCardItem.SinglePhoto(treasured))
        var treasureTarget by mutableStateOf<Pair<Int, Int>?>(null)

        composeRule.setContent {
            FlipYearTheme {
                ArcCleanerScreen(
                    title = "整理 2025年八月",
                    monthNumber = 8,
                    yearNumber = 2025,
                    queue = queue,
                    undoStackDepth = 0,
                    onBack = {},
                    onKeepPhoto = { _, _, done -> done(true) },
                    onTrashPhoto = { _, done -> done(true) },
                    onKeepEntireStack = { _, _, done -> done(true) },
                    onKeepBestInStack = { _, _, done -> done(true) },
                    onTrashEntireStack = { _, done -> done(true) },
                    onSelectBestInStack = { _, _ -> },
                    onUndoSession = { null },
                    onOpenTreasureGallery = { year, month -> treasureTarget = year to month }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("arc_keep_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("completion_open_treasures_button").assertIsDisplayed()
        composeRule.onNodeWithTag("completion_open_treasures_button").performClick()
        composeRule.waitForIdle()
        assertEquals(2025 to 8, treasureTarget)
    }

    @Test
    fun stage3_rejectedFavoriteConsentRestoresCleanupCard() {
        val photo = samplePhoto(4L, 4_000L)
        val queue = listOf(CleanupCardItem.SinglePhoto(photo))
        var rejection by mutableStateOf<CleanerMutationRejection?>(null)

        composeRule.setContent {
            FlipYearTheme {
                ArcCleanerScreen(
                    title = "整理 2025年八月",
                    monthNumber = 8,
                    yearNumber = 2025,
                    queue = queue,
                    undoStackDepth = 0,
                    onBack = {},
                    onKeepPhoto = { _, _, done -> done(true) },
                    onTrashPhoto = { _, done -> done(true) },
                    onKeepEntireStack = { _, _, done -> done(true) },
                    onKeepBestInStack = { _, _, done -> done(true) },
                    onTrashEntireStack = { _, done -> done(true) },
                    onSelectBestInStack = { _, _ -> },
                    onUndoSession = { null },
                    cleanerMutationRejection = rejection,
                    onConsumeCleanerMutationRejection = { rejection = null }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("arc_favorite_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("completion_session_stats").assertIsDisplayed()

        rejection = CleanerMutationRejection(cardKey = "single_4", requestId = 1L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("arc_favorite_button").assertIsDisplayed()
        assertEquals(null, rejection)
    }

    @Test
    fun stage2_burstKeepAllAndKeepBestExplicitButtonSemantics() {
        val b1 = samplePhoto(11L, 1_000L, burstGroupId = "g1")
        val b2 = samplePhoto(12L, 1_200L, burstGroupId = "g1")
        val burst = CleanupCardItem.BurstStack("g1", listOf(b1, b2), b1)
        var keptEntireStack = false
        var keptBestOnly = false

        composeRule.setContent {
            FlipYearTheme {
                ArcCleanerScreen(
                    title = "整理 2025年8月",
                    monthNumber = 8,
                    queue = listOf(burst),
                    undoStackDepth = 0,
                    onBack = {},
                    onKeepPhoto = { _, _, done -> done(true) },
                    onTrashPhoto = { _, done -> done(true) },
                    onKeepEntireStack = { _, _, done ->
                        keptEntireStack = true
                        done(true)
                    },
                    onKeepBestInStack = { _, _, done ->
                        keptBestOnly = true
                        done(true)
                    },
                    onTrashEntireStack = { _, done -> done(true) },
                    onSelectBestInStack = { _, _ -> },
                    onUndoSession = { null }
                )
            }
        }

        composeRule.waitForIdle()
        // Explicit "全部留下" and dynamic frame-specific keep-best buttons exist for burst stacks
        composeRule.onNodeWithTag("keep_all_burst_button").assertIsDisplayed()
        composeRule.onNodeWithTag("keep_best_burst_button")
            .assertIsDisplayed()
            .assertTextContains("留下第 1 张", substring = true)
        composeRule.onNodeWithTag("keep_best_burst_button").performClick()
        composeRule.waitForIdle()
        assertTrue(keptBestOnly)
        assertFalse(keptEntireStack)
    }

    @Test
    fun burstComparison_keepsManualFrameAfterInspectRoundTrip() {
        val b1 = samplePhoto(11L, 1_000L, burstGroupId = "g1")
        val b2 = samplePhoto(12L, 1_200L, burstGroupId = "g1")
        val burst = CleanupCardItem.BurstStack("g1", listOf(b1, b2), b1)
        var confirmedSelection by mutableStateOf<Pair<Long, Set<Long>>?>(null)

        composeRule.setContent {
            FlipYearTheme {
                ArcCleanerScreen(
                    title = "整理 2025年8月",
                    monthNumber = 8,
                    queue = listOf(burst),
                    undoStackDepth = 0,
                    onBack = {},
                    onKeepPhoto = { _, _, done -> done(true) },
                    onTrashPhoto = { _, done -> done(true) },
                    onKeepEntireStack = { _, _, done -> done(true) },
                    onKeepBestInStack = { _, _, done -> done(true) },
                    onKeepBestInStackSelection = { _, chosen, targetIds, done ->
                        confirmedSelection = chosen.id to targetIds
                        done(true)
                    },
                    onTrashEntireStack = { _, done -> done(true) },
                    onSelectBestInStack = { _, _ -> },
                    onUndoSession = { null }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("compare_burst_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("burst_choice_1").performClick()
        composeRule.onNodeWithTag("confirm_burst_selection_button")
            .assertTextContains("留下第 1 张", substring = true)
        composeRule.onNodeWithTag("burst_choose_1").performClick()
        composeRule.onNodeWithTag("confirm_burst_selection_button")
            .assertTextContains("留下第 2 张", substring = true)
        composeRule.onNodeWithTag("burst_toggle_target_0").performClick()
        composeRule.onNodeWithTag("confirm_burst_selection_button")
            .assertTextContains("其余 0 张移出", substring = true)

        composeRule.onNodeWithTag("burst_inspect_detail_1").performClick()
        composeRule.waitForIdle()
        // 整理流程里看单帧是「原地展开」，不进入查看器；收起后回到对比单。
        composeRule.onNodeWithTag("cleaner_inplace_view").assertIsDisplayed()
        composeRule.onAllNodesWithTag("photo_detail_lightbox").assertCountEquals(0)
        composeRule.onNodeWithTag("cleaner_inplace_collapse").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("confirm_burst_selection_button")
            .assertTextContains("留下第 2 张", substring = true)
            .assertTextContains("其余 0 张移出", substring = true)
        composeRule.onNodeWithTag("burst_toggle_target_0").performClick()
        composeRule.onNodeWithTag("confirm_burst_selection_button")
            .assertTextContains("其余 1 张移出", substring = true)
            .performClick()
        composeRule.waitForIdle()
        assertEquals(12L to setOf(11L), confirmedSelection)
    }

    @Test
    fun burstComparison_keepsTreasuredFramesOutOfDefaultTrashTargets() {
        val best = samplePhoto(21L, 1_000L, burstGroupId = "g2")
        val ordinary = samplePhoto(22L, 1_100L, burstGroupId = "g2")
        val treasured = samplePhoto(23L, 1_200L, burstGroupId = "g2").copy(isFavorite = true)
        val burst = CleanupCardItem.BurstStack("g2", listOf(best, ordinary, treasured), best)
        var confirmedTargetIds by mutableStateOf<Set<Long>?>(null)

        composeRule.setContent {
            FlipYearTheme {
                ArcCleanerScreen(
                    title = "整理 2025年8月",
                    monthNumber = 8,
                    queue = listOf(burst),
                    undoStackDepth = 0,
                    onBack = {},
                    onKeepPhoto = { _, _, done -> done(true) },
                    onTrashPhoto = { _, done -> done(true) },
                    onKeepEntireStack = { _, _, done -> done(true) },
                    onKeepBestInStack = { _, _, done -> done(true) },
                    onKeepBestInStackSelection = { _, _, targetIds, done ->
                        confirmedTargetIds = targetIds
                        done(true)
                    },
                    onTrashEntireStack = { _, done -> done(true) },
                    onSelectBestInStack = { _, _ -> },
                    onUndoSession = { null }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("compare_burst_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("已珍藏 · 默认留在原处", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_burst_selection_button")
            .assertTextContains("其余 1 张移出", substring = true)
            .performClick()
        composeRule.waitForIdle()
        assertEquals(setOf(22L), confirmedTargetIds)
    }

    @Test
    fun galleryFilterSheet_keepsSelectedViewWhileAlbumChangesLiveCount() {
        val burstPhoto1 = samplePhoto(101L, 1_000L, burstGroupId = "b1").copy(
            bucketName = "旅行日记",
            fileSizeBytes = 5_000_000L,
            locationName = "杭州",
            latitude = 30.27,
            longitude = 120.15
        )
        val burstPhoto2 = samplePhoto(102L, 1_100L, burstGroupId = "b1").copy(
            bucketName = "旅行日记",
            fileSizeBytes = 4_500_000L,
            locationName = "杭州",
            latitude = 30.27,
            longitude = 120.15
        )
        val cameraPhoto = samplePhoto(103L, 2_000L).copy(
            bucketName = "Camera",
            fileSizeBytes = 1_500_000L,
            locationName = null,
            latitude = null,
            longitude = null
        )
        val travelSingle = samplePhoto(104L, 3_000L).copy(
            bucketName = "旅行日记",
            fileSizeBytes = 1_200_000L,
            locationName = "京都",
            latitude = 35.01,
            longitude = 135.76
        )

        val entries = listOf(
            GalleryEntry.Burst("b1", listOf(burstPhoto1, burstPhoto2), burstPhoto1),
            GalleryEntry.Single(cameraPhoto),
            GalleryEntry.Single(travelSingle)
        )

        var appliedAlbum by mutableStateOf<String?>(null)

        composeRule.setContent {
            FlipYearTheme {
                TimelineSearchFilterSheet(
                    currentQuery = TimelineSearchQuery(),
                    availableYears = listOf(2025),
                    locationClusters = emptyList(),
                    hasUnlocatedMedia = true,
                    extractedKeywordTags = emptyList(),
                    previewResultCount = { draftQuery, draftSmart, draftAlbum ->
                        val base = filterGalleryEntriesBySmartAndAlbum(
                            allEntries = entries,
                            smartFilter = draftSmart,
                            selectedAlbum = draftAlbum
                        )
                        filterGalleryEntriesBySearch(base, draftQuery).size
                    },
                    onApplyQuery = {},
                    onOpenCustomDatePicker = { _, _, _ -> },
                    onDismiss = {},
                    currentSmartFilter = GallerySmartFilter.BURSTS,
                    currentAlbum = null,
                    existingAlbums = listOf("旅行日记", "Camera"),
                    onSelectAlbum = { appliedAlbum = it }
                )
            }
        }

        composeRule.waitForIdle()
        // The drawer inherits Bursts; it can refine the view, but not silently change it.
        composeRule.onNodeWithTag("filter_sheet_floating_footer").assertIsDisplayed()
        composeRule.onNodeWithTag("gallery_filter_bursts").assertDoesNotExist()
        composeRule.onNodeWithTag("filter_sheet_apply_button")
            .assertIsDisplayed()
            .assertTextContains("应用筛选 (1 项)", substring = true)

        // Also select album "Camera" (has no bursts) -> live count updates from 1 to 0
        composeRule.onNodeWithTag("gallery_album_chip_Camera").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("filter_sheet_apply_button")
            .assertTextContains("应用筛选 (0 项)", substring = true)

        // Switch album to "旅行日记" (has 1 burst) -> live count updates from 0 to 1
        composeRule.onNodeWithTag("gallery_album_chip_旅行日记").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("filter_sheet_apply_button")
            .assertTextContains("应用筛选 (1 项)", substring = true)

        // Applying commits only the independent album condition.
        composeRule.onNodeWithTag("filter_sheet_apply_button").performClick()
        composeRule.waitForIdle()
        assertEquals("旅行日记", appliedAlbum)
    }
}
