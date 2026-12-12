package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.MediaAccessLevel
import com.example.data.PhotoItemEntity
import com.example.ui.FlipYearUiState
import com.example.ui.GalleryEntry
import com.example.ui.components.BurstGalleryGrid
import com.example.ui.ScanErrorKind
import com.example.ui.ScanErrorState
import com.example.ui.domain.LibraryDerivationEngine
import com.example.ui.screens.GalleryScreen
import com.example.ui.theme.FlipYearTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rCN-w411dp-h891dp-420dpi")
class GalleryAccessStatusRobolectricTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun render(state: FlipYearUiState) {
        composeRule.setContent {
            FlipYearTheme {
                GalleryScreen(
                    uiState = state,
                    onSelectBestInBurst = { _, _ -> },
                    onKeepBestInBurst = { _, _ -> },
                    onKeepPhoto = { _, _ -> },
                    onTrashPhoto = {},
                    onLoadDemoArchive = {}
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun partialAccessHintDismissesUntilPermissionScopeChanges() {
        var state by mutableStateOf(
            FlipYearUiState(
                isLoading = false,
                accessEpoch = 10,
                mediaAccessLevel = MediaAccessLevel.PARTIAL,
                inaccessibleMediaCount = 4,
                inaccessibleMediaIds = setOf(9L, 10L)
            )
        )
        composeRule.setContent {
            FlipYearTheme {
                GalleryScreen(
                    uiState = state,
                    onSelectBestInBurst = { _, _ -> },
                    onKeepBestInBurst = { _, _ -> },
                    onKeepPhoto = { _, _ -> },
                    onTrashPhoto = {},
                    onLoadDemoArchive = {}
                )
            }
        }
        composeRule.onNodeWithTag("gallery_partial_access_hint").assertIsDisplayed()
        composeRule.onNodeWithTag("gallery_dismiss_partial_access_hint").performClick()
        composeRule.onNodeWithTag("gallery_partial_access_hint").assertDoesNotExist()

        composeRule.runOnIdle { state = state.copy(accessEpoch = 11) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_partial_access_hint").assertDoesNotExist()

        composeRule.runOnIdle { state = state.copy(inaccessibleMediaIds = setOf(10L)) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_partial_access_hint").assertIsDisplayed()
        composeRule.onNodeWithTag("gallery_access_index_status").assertDoesNotExist()

        composeRule.runOnIdle { state = state.copy(mediaAccessLevel = MediaAccessLevel.NONE) }
        composeRule.onNodeWithTag("gallery_partial_access_hint").assertDoesNotExist()
        composeRule.onNodeWithTag("gallery_request_media_permission").assertIsDisplayed()
    }

    @Test
    fun noAccessUsesPageEmptyStateAndOverflowOpensStatusPanel() {
        render(
            FlipYearUiState(
                isLoading = false,
                accessEpoch = 1,
                mediaAccessLevel = MediaAccessLevel.NONE,
                inaccessibleMediaCount = 2,
                inaccessibleMediaIds = setOf(9L, 10L),
                scanError = ScanErrorState(ScanErrorKind.PERMISSION_NONE)
            )
        )
        composeRule.onNodeWithTag("gallery_no_access_empty_state").assertIsDisplayed()
        composeRule.onNodeWithText("尚未授权访问设备媒体").assertIsDisplayed()
        composeRule.onNodeWithTag("gallery_request_media_permission").assertIsDisplayed()
        composeRule.onNodeWithTag("gallery_partial_access_hint").assertDoesNotExist()
        composeRule.onNodeWithTag("gallery_access_index_status").assertDoesNotExist()
        val titleBounds = composeRule.onNodeWithTag("gallery_header_identity").fetchSemanticsNode().boundsInRoot
        val overflowBounds = composeRule.onNodeWithTag("gallery_tools_button").fetchSemanticsNode().boundsInRoot
        val headerBounds = composeRule.onNodeWithTag("gallery_header_actions").fetchSemanticsNode().boundsInRoot
        assertTrue("title should remain before the right-side actions", titleBounds.left < overflowBounds.left)
        assertTrue("overflow should remain at the far right", headerBounds.right - overflowBounds.right < 20f)

        composeRule.onNodeWithTag("gallery_tools_button").performClick()
        composeRule.onNodeWithTag("gallery_access_status_action").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("gallery_access_status_panel").assertIsDisplayed()
        composeRule.onNodeWithText("设备媒体访问：未授权").assertIsDisplayed()
        composeRule.onNodeWithText("无法访问本地相册").assertIsDisplayed()
        composeRule.onNodeWithText("设备媒体访问：部分授权").assertDoesNotExist()
        composeRule.onNodeWithTag("gallery_status_retry_scan").assertDoesNotExist()
    }

    @Test
    fun inaccessibleIndexedRowsDoNotChangeFullPermissionIntoPartial() {
        render(
            FlipYearUiState(
                isLoading = false,
                mediaAccessLevel = MediaAccessLevel.FULL,
                inaccessibleMediaCount = 2,
                inaccessibleMediaIds = setOf(9L, 10L)
            )
        )
        composeRule.onNodeWithTag("gallery_partial_access_hint").assertDoesNotExist()
        composeRule.onNodeWithTag("gallery_tools_button").performClick()
        composeRule.onNodeWithTag("gallery_access_status_action").performClick()
        composeRule.onNodeWithText("设备媒体访问：完整").assertIsDisplayed()
        composeRule.onNodeWithText("有 2 项已索引媒体暂不可访问。").assertIsDisplayed()
        composeRule.onNodeWithTag("gallery_status_expand_access").assertDoesNotExist()
    }

    @Test
    fun settlingOnAnOffscreenPhotoRevealsItAndAnUnknownIdDoesNotJumpToTheTop() {
        val entries = (1L..60L).map { id ->
            GalleryEntry.Single(PhotoItemEntity(
                id = id, year = 2026, month = 10, day = 12, takenAtMillis = id,
                widthPx = 1200, heightPx = 1800, fileSizeBytes = 64, drawableName = "img_photo_alps"
            ))
        }
        var anchor by mutableStateOf<Long?>(null)
        composeRule.setContent {
            FlipYearTheme {
                BurstGalleryGrid(
                    entries = entries, expandedBurstIds = emptySet(), readingAnchor = anchor,
                    onToggleBurst = {}, onSelectBestInBurst = { _, _ -> }, onKeepBestInBurst = { _, _ -> },
                    onTrashSinglePhoto = {}, onPhotoClick = {}
                )
            }
        }
        composeRule.onNodeWithTag("gallery_single_1").assertIsDisplayed()
        composeRule.onNodeWithTag("gallery_single_57").assertDoesNotExist()
        composeRule.runOnIdle { anchor = 57L }
        composeRule.onNodeWithTag("gallery_single_57").assertIsDisplayed()
        composeRule.runOnIdle { anchor = 404L }
        composeRule.onNodeWithTag("gallery_single_57").assertIsDisplayed()
        composeRule.onNodeWithTag("gallery_single_1").assertDoesNotExist()
    }

    @Test
    fun primaryCleanupAndMultiSelectAreDirectHeaderActions() {
        val photo = PhotoItemEntity(
            id = 1, year = 2024, month = 1, day = 2, takenAtMillis = 1704153600000,
            fileSizeBytes = 2_000_000, widthPx = 4000, heightPx = 3000, drawableName = "img_photo_alps"
        )
        val entries = LibraryDerivationEngine.buildGalleryEntries(listOf(photo))
        var startedCleanupIds: Set<Long>? = null
        composeRule.setContent {
            FlipYearTheme {
                GalleryScreen(
                    uiState = FlipYearUiState(
                        isLoading = false,
                        mediaAccessLevel = MediaAccessLevel.FULL,
                        allPhotos = listOf(photo),
                        allAccessiblePhotos = listOf(photo),
                        galleryEntries = entries
                    ),
                    onSelectBestInBurst = { _, _ -> },
                    onKeepBestInBurst = { _, _ -> },
                    onKeepPhoto = { _, _ -> },
                    onTrashPhoto = {},
                    onLoadDemoArchive = {},
                    onStartCustomCleanup = { _, ids, _ -> startedCleanupIds = ids }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_swipe_clean_button")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("开始整理")
        composeRule.onNodeWithText("继续整理").assertDoesNotExist()
        composeRule.onNodeWithTag("gallery_memory_review_button").assertIsDisplayed()
        val cleanupBounds = composeRule.onNodeWithTag("gallery_swipe_clean_button").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val selectionBounds = composeRule.onNodeWithTag("gallery_enter_multiselect_button").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val overflowBounds = composeRule.onNodeWithTag("gallery_tools_button").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertTrue("clean action should precede multi-select", cleanupBounds.left < selectionBounds.left)
        assertTrue("multi-select should precede the overflow menu", selectionBounds.right <= overflowBounds.left)

        composeRule.onNodeWithTag("gallery_swipe_clean_button").performClick()
        composeRule.onNodeWithTag("gallery_cleanup_scope_drawer").assertDoesNotExist()
        composeRule.waitForIdle()
        assertTrue("cleanup should still launch for the displayed photo", startedCleanupIds == setOf(photo.id))

        composeRule.onNodeWithTag("gallery_enter_multiselect_button").performClick()
        composeRule.onNodeWithTag("gallery_selection_top_bar").assertIsDisplayed()
    }
}
