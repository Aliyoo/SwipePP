package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.CleanupSessionCardEntity
import com.example.data.CleanupSessionState
import com.example.data.PhotoItemEntity
import com.example.ui.ActiveCleanerSession
import com.example.ui.CleanerEntrySource
import com.example.ui.CleanerSessionSpec
import com.example.ui.FlipYearUiState
import com.example.ui.domain.LibraryDerivationEngine
import com.example.ui.cleanupPausedAfter
import com.example.ui.cleanupPreviewDeadline
import com.example.ui.resumableCleanup
import com.example.ui.screens.BookshelfScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.FlipYearTheme
import com.example.ui.theme.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rCN-w411dp-h891dp-420dpi")
class CleanupResumeTest {
    @get:Rule val compose = createComposeRule()

    private val pending = CleanupSessionCardEntity("resume", "single_1", 0)
    private val decided = CleanupSessionCardEntity("resume", "single_2", 1, true, 200, true)
    private val spec = CleanerSessionSpec(title = "Sample", source = CleanerEntrySource.GALLERY, year = 2024)
    private val session = ActiveCleanerSession(spec.toEntity("resume", 100), listOf(pending, decided))

    @Test fun onlyActualNewUnfinishedWorkQualifiesForAnOffHomeHint() {
        assertEquals(session, session.cleanupPausedAfter("resume", 199))
        assertNull(session.cleanupPausedAfter("resume", 201)) // old activity and then viewing only
        assertNull(session.cleanupPausedAfter("other", 199))
        assertNull(session.copy(cards = listOf(pending, decided.copy(decisionRecorded = false))).cleanupPausedAfter("resume", 199))
        assertNull(session.copy(cards = listOf(pending, decided.copy(processed = false))).cleanupPausedAfter("resume", 199))
        assertNull(session.copy(cards = listOf(decided)).resumableCleanup())
        assertNull(session.copy(entity = session.entity.copy(state = CleanupSessionState.ABANDONED.name)).resumableCleanup())
    }

    @Test fun previewStartsOnlyOnHomeAndKeepsTheOriginalFiveSecondDeadline() {
        assertEquals(0L, cleanupPreviewDeadline("resume", false, null, 0L, 6_000L))
        assertEquals(11_000L, cleanupPreviewDeadline("resume", true, null, 0L, 6_000L))
        assertEquals(11_000L, cleanupPreviewDeadline("resume", false, "resume", 11_000L, 8_000L))
        assertEquals(11_000L, cleanupPreviewDeadline("resume", true, "resume", 11_000L, 12_000L))
        assertEquals(17_000L, cleanupPreviewDeadline("new-session", true, "resume", 11_000L, 12_000L))
    }

    @Test fun compactEntrySitsBesideSettingsInCompactHeaderAndOpensTheSameCleanup() {
        var clicks = 0
        compose.setContent {
            FlipYearTheme {
                BookshelfScreen(
                    uiState = FlipYearUiState(activeCleanerSession = session),
                    themeMode = AppThemeMode.LIGHT,
                    userPreferences = UserPreferences(),
                    onSelectThemeMode = {},
                    onOpenYearbook = {},
                    onRequestMediaPermission = {},
                    onRescanDeviceMedia = {},
                    onSelectFilter = {},
                    onLoadDemoArchive = {},
                    onContinueCleanup = { clicks++ },
                    expandContinueCleanup = false
                )
            }
        }
        compose.onNodeWithTag("continue_cleanup_entry").assertDoesNotExist()
        compose.onNodeWithTag("bookshelf_theme_button").assertDoesNotExist()
        val icon = compose.onNodeWithTag("continue_cleanup_icon").assertIsDisplayed()
        val brand = compose.onNodeWithTag("bookshelf_brand_title").fetchSemanticsNode().boundsInRoot
        val settings = compose.onNodeWithTag("bookshelf_settings_button").fetchSemanticsNode().boundsInRoot
        val summary = compose.onNodeWithTag("bookshelf_storage_summary").fetchSemanticsNode().boundsInRoot
        val bounds = icon.fetchSemanticsNode().boundsInRoot
        // 紧凑刊头：左侧「翻年画报」与右侧两行（设置/续整理方章行 + 总信息行）齐平，已移除独立主题按钮。
        assertTrue(bounds.left >= brand.right - 2f)
        assertTrue(bounds.right <= settings.left + 1f)
        assertEquals(settings.center.y, bounds.center.y, 1f)
        assertTrue(bounds.bottom <= summary.top + 2f)
        icon.performClick()
        assertEquals(1, clicks)
    }

    @Test fun galleryLayoutIsBesideFilterAndResumeIsContextualInTools() {
        var resumed: ActiveCleanerSession? = null
        val photo = PhotoItemEntity(
            id = 1, year = 2024, month = 1, day = 2, takenAtMillis = 1704153600000,
            fileSizeBytes = 2000000, widthPx = 4000, heightPx = 3000, drawableName = "img_photo_alps"
        )
        compose.setContent {
            FlipYearTheme {
                GalleryScreen(
                    uiState = FlipYearUiState(
                        isLoading = false, allPhotos = listOf(photo), allAccessiblePhotos = listOf(photo),
                        activeCleanerSession = session, galleryEntries = LibraryDerivationEngine.buildGalleryEntries(listOf(photo))
                    ),
                    resumableGalleryCleanup = session,
                    onResumeGalleryCleanup = { resumed = it },
                    onSelectBestInBurst = { _, _ -> }, onKeepBestInBurst = { _, _ -> },
                    onKeepPhoto = { _, _ -> }, onTrashPhoto = {}, onLoadDemoArchive = {}
                )
            }
        }
        val toggle = compose.onNodeWithTag("gallery_zoom_tier_toggle").assertIsDisplayed()
        val specialFilter = compose.onNodeWithTag("gallery_special_filter_button").assertIsDisplayed()
        val layout = toggle.fetchSemanticsNode().boundsInRoot
        assertTrue(layout.center.x > specialFilter.fetchSemanticsNode().boundsInRoot.center.x)
        compose.onNodeWithTag("gallery_search_toggle_button").assertIsDisplayed().performClick()
        compose.onNodeWithTag("timeline_search_filter_button").assertIsDisplayed()
        compose.onNodeWithTag("continue_cleanup_entry").assertDoesNotExist()
        compose.onNodeWithTag("continue_cleanup_icon").assertDoesNotExist()
        toggle.performClick()
        toggle.assertIsDisplayed()
        compose.onNodeWithTag("gallery_context_resume").assertDoesNotExist()
        compose.onNodeWithTag("gallery_swipe_clean_button").assertContentDescriptionEquals("开始整理")
        compose.onNodeWithTag("gallery_tools_button").performClick()
        compose.onNodeWithTag("gallery_context_resume").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(session, resumed) }
    }
}
