package com.example

import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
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
import com.example.ui.rememberCleanupResumeExpanded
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

    @Test fun previewStartsOnlyOnHomeAndDoesNotRestartAfterTabSwitch() {
        val home = mutableStateOf(false)
        val id = mutableStateOf("resume")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val expanded = rememberCleanupResumeExpanded(id.value, home.value)
            if (home.value) Text("Resume", Modifier.testTag(if (expanded) "expanded" else "compact"))
        }
        compose.mainClock.advanceTimeBy(6_000L)
        compose.runOnIdle { home.value = true }
        compose.mainClock.advanceTimeBy(100L)
        compose.onNodeWithTag("expanded").assertExists()
        compose.mainClock.advanceTimeBy(4_800L)
        compose.onNodeWithTag("expanded").assertExists()
        compose.mainClock.advanceTimeBy(400L)
        compose.onNodeWithTag("compact").assertExists()
        compose.runOnIdle { home.value = false }
        compose.mainClock.advanceTimeBy(100L)
        compose.runOnIdle { home.value = true }
        compose.mainClock.advanceTimeBy(100L)
        compose.onNodeWithTag("compact").assertExists()
        compose.runOnIdle { id.value = "new-session" }
        compose.mainClock.advanceTimeBy(100L)
        compose.onNodeWithTag("expanded").assertExists()
    }

    @Test fun compactEntryLivesAtStartOfBookshelfHeaderAndOpensTheSameCleanup() {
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
        val icon = compose.onNodeWithTag("continue_cleanup_icon").assertIsDisplayed()
        val theme = compose.onNodeWithTag("bookshelf_theme_button").fetchSemanticsNode().boundsInRoot
        assertTrue(icon.fetchSemanticsNode().boundsInRoot.right < theme.left)
        icon.performClick()
        assertEquals(1, clicks)
    }

    @Test fun galleryLayoutIsBesideFilterAndGalleryNeverShowsPersistentResumeEntry() {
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
                    onSelectBestInBurst = { _, _ -> }, onKeepBestInBurst = { _, _ -> },
                    onKeepPhoto = { _, _ -> }, onTrashPhoto = {}, onLoadDemoArchive = {}
                )
            }
        }
        val filter = compose.onNodeWithTag("timeline_search_filter_button").fetchSemanticsNode().boundsInRoot
        val toggle = compose.onNodeWithTag("gallery_zoom_tier_toggle").assertIsDisplayed()
        val layout = toggle.fetchSemanticsNode().boundsInRoot
        assertTrue(layout.center.x > filter.center.x)
        assertEquals(filter.center.y, layout.center.y, 2f)
        compose.onNodeWithTag("continue_cleanup_entry").assertDoesNotExist()
        compose.onNodeWithTag("continue_cleanup_icon").assertDoesNotExist()
        toggle.performClick()
        toggle.assertIsDisplayed()
    }
}
