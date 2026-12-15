package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.ui.components.FullScreenOverlayHost
import com.example.ui.components.FullScreenOverlayLayer
import com.example.ui.components.LocalFullScreenOverlayHost
import com.example.ui.components.PhotoDetailLightbox
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.FlipYearTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-420dpi")
class PhotoDetailLightboxLayoutRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleMedia(isVideo: Boolean): PhotoItemEntity = PhotoItemEntity(
        id = if (isVideo) 202L else 101L,
        year = 2026,
        month = 11,
        day = 9,
        takenAtMillis = 1_794_215_940_000L,
        mediaType = if (isVideo) "VIDEO" else "IMAGE",
        durationMs = if (isVideo) 18_000L else 0L,
        drawableName = "img_photo_kyoto",
        caption = if (isVideo) "20261109_091925_VIDEO" else "20261109_091925",
        locationName = "Camera",
        fileSizeBytes = 691_200L,
        widthPx = 2252,
        heightPx = 4000,
        qualityScore = 73,
        status = PhotoStatus.UNREVIEWED.name
    )

    @Test
    fun photoLightbox_inFullScreenOverlayHost_bottomDockAndActionsAreFullyUnclipped() {
        var visible by mutableStateOf(true)
        var kept = false

        composeRule.setContent {
            val host = remember { FullScreenOverlayHost() }
            FlipYearTheme(themeMode = AppThemeMode.DARK) {
                CompositionLocalProvider(LocalFullScreenOverlayHost provides host) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("root_viewport")
                    ) {
                        if (visible) {
                            PhotoDetailLightbox(
                                photo = sampleMedia(isVideo = false),
                                onDismiss = { visible = false },
                                onKeep = { _, _ -> kept = true },
                                onTrash = {}
                            )
                        }
                        FullScreenOverlayLayer(host = host)
                    }
                }
            }
        }

        composeRule.waitForIdle()

        val rootBounds = composeRule.onNodeWithTag("root_viewport").getUnclippedBoundsInRoot()
        val dockBounds = composeRule.onNodeWithTag("lightbox_bottom_dock").getUnclippedBoundsInRoot()
        val trashBounds = composeRule.onNodeWithTag("lightbox_trash_button").getUnclippedBoundsInRoot()
        val favBounds = composeRule.onNodeWithTag("lightbox_favorite_button").getUnclippedBoundsInRoot()
        val keepBounds = composeRule.onNodeWithTag("lightbox_keep_button").getUnclippedBoundsInRoot()

        val header = composeRule.onNodeWithTag("lightbox_header_metadata")
        val closeBounds = composeRule.onNodeWithTag("lightbox_close_button").getUnclippedBoundsInRoot()
        header.assertIsDisplayed()
        val headerBounds = header.getUnclippedBoundsInRoot()
        assertTrue(closeBounds.right <= headerBounds.left)
        assertTrue(headerBounds.right <= rootBounds.right)
        assertTrue(headerBounds.bottom < dockBounds.top)

        composeRule.onNodeWithTag("lightbox_reader_actions_button").assertDoesNotExist()
        composeRule.onNodeWithTag("lightbox_bottom_dock").assertIsDisplayed()
        composeRule.onNodeWithTag("lightbox_trash_button").assertIsDisplayed()
        composeRule.onNodeWithTag("lightbox_favorite_button").assertIsDisplayed()
        composeRule.onNodeWithTag("lightbox_keep_button").assertIsDisplayed()

        // Dock bottom must stay strictly inside root viewport with >= 12dp breathing room
        assertTrue(
            "Expected bottom dock (${dockBounds.bottom}) to be >= 12dp above viewport bottom (${rootBounds.bottom})",
            dockBounds.bottom <= rootBounds.bottom - 12.dp
        )
        assertTrue(trashBounds.bottom <= dockBounds.bottom)
        assertTrue(favBounds.bottom <= dockBounds.bottom)
        assertTrue(keepBounds.bottom <= dockBounds.bottom)
        assertTrue(
            "Expected full 48dp action pill height, got ${keepBounds.bottom - keepBounds.top}",
            (keepBounds.bottom - keepBounds.top) >= 47.dp
        )

        // Clicking Keep triggers callback and unmounts overlay cleanly
        composeRule.onNodeWithTag("lightbox_keep_button").performClick()
        composeRule.waitForIdle()
        assertTrue(kept)
        composeRule.onNodeWithTag("photo_detail_lightbox").assertDoesNotExist()
    }

    @Test
    fun editorialReading_keepsActionsOffThePhotoAndTargetsOnlyTheSettledPage() {
        val first = sampleMedia(isVideo = false)
        val second = first.copy(id = 102L, caption = "second")
        val selected = mutableListOf<Pair<Long, Boolean>>()
        composeRule.setContent {
            val host = remember { FullScreenOverlayHost() }
            FlipYearTheme(themeMode = AppThemeMode.DARK) {
                CompositionLocalProvider(LocalFullScreenOverlayHost provides host) {
                    Box(Modifier.fillMaxSize()) {
                        PhotoDetailLightbox(
                            photo = first,
                            photos = listOf(first, second),
                            editorialReading = true,
                            caption = { Text(it.id.toString(), Modifier.testTag("test_reader_caption")) },
                            onDismiss = {},
                            onKeep = { _, _ -> },
                            onTrash = {},
                            onToggleFavorite = { target, value -> selected += target.id to value }
                        )
                        FullScreenOverlayLayer(host)
                    }
                }
            }
        }

        composeRule.onNodeWithTag("test_reader_caption").assertIsDisplayed()
        val more = composeRule.onNodeWithTag("lightbox_reader_actions_button")
        more.assertIsDisplayed()
        val bounds = more.getUnclippedBoundsInRoot()
        assertTrue(bounds.bottom - bounds.top >= 47.dp && bounds.right - bounds.left >= 47.dp)
        composeRule.onNodeWithTag("lightbox_bottom_dock").assertDoesNotExist()
        composeRule.onNodeWithTag("lightbox_trash_button").assertDoesNotExist()
        more.performClick()
        composeRule.onNodeWithTag("lightbox_reader_actions_drawer").assertIsDisplayed()
        composeRule.onNodeWithTag("lightbox_trash_button").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(RuntimeEnvironment.getApplication().getString(R.string.cd_close_sheet))
            .performClick()
        composeRule.onNodeWithTag("lightbox_reader_actions_drawer").assertDoesNotExist()
        composeRule.runOnIdle { assertTrue(selected.isEmpty()) }

        // Use the pager, not by rebuilding the component with a new initial index.
        composeRule.onNodeWithTag("lightbox_pager").performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        more.performClick()
        composeRule.onNodeWithTag("lightbox_favorite_button").performClick()
        composeRule.onNodeWithTag("lightbox_reader_actions_drawer").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(listOf(second.id to true), selected) }
    }

    @Test
    fun photoLightbox_exposesPagingAndCloseAsCustomAccessibilityActions() {
        composeRule.setContent {
            val host = remember { FullScreenOverlayHost() }
            FlipYearTheme(themeMode = AppThemeMode.DARK) {
                CompositionLocalProvider(LocalFullScreenOverlayHost provides host) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PhotoDetailLightbox(
                            photo = sampleMedia(isVideo = false),
                            photos = listOf(
                                sampleMedia(isVideo = false),
                                sampleMedia(isVideo = false).copy(id = 102L, caption = "20261109_092000")
                            ),
                            initialIndex = 0,
                            onDismiss = {}
                        )
                        FullScreenOverlayLayer(host = host)
                    }
                }
            }
        }

        composeRule.waitForIdle()
        val actions = composeRule.onNodeWithTag("photo_detail_lightbox")
            .fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
        val labels = actions.map { it.label }

        assertTrue(labels.contains("下一张"))
        assertTrue(labels.contains("关闭预览"))
    }

    @Test
    fun photoLightbox_pullDownPastThreshold_dismisses() {
        var visible by mutableStateOf(true)
        composeRule.setContent {
            val host = remember { FullScreenOverlayHost() }
            FlipYearTheme(themeMode = AppThemeMode.DARK) {
                CompositionLocalProvider(LocalFullScreenOverlayHost provides host) {
                    Box(Modifier.fillMaxSize()) {
                        if (visible) {
                            PhotoDetailLightbox(
                                photo = sampleMedia(isVideo = false),
                                onDismiss = { visible = false }
                            )
                        }
                        FullScreenOverlayLayer(host = host)
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lightbox_pager").performTouchInput {
            swipe(center, center + Offset(0f, height * 0.34f), durationMillis = 620L)
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("photo_detail_lightbox").assertDoesNotExist()
    }

    @Test
    fun photoLightbox_fastShortPullDown_dismisses() {
        var visible by mutableStateOf(true)
        composeRule.setContent {
            val host = remember { FullScreenOverlayHost() }
            FlipYearTheme(themeMode = AppThemeMode.DARK) {
                CompositionLocalProvider(LocalFullScreenOverlayHost provides host) {
                    Box(Modifier.fillMaxSize()) {
                        if (visible) {
                            PhotoDetailLightbox(
                                photo = sampleMedia(isVideo = false),
                                onDismiss = { visible = false }
                            )
                        }
                        FullScreenOverlayLayer(host = host)
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lightbox_pager").performTouchInput {
            swipe(center, center + Offset(0f, height * 0.11f), durationMillis = 130L)
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("photo_detail_lightbox").assertDoesNotExist()
    }

    @Test
    fun photoLightbox_fastPullDownHeldBeforeRelease_cancelsDismissal() {
        var visible by mutableStateOf(true)
        composeRule.setContent {
            val host = remember { FullScreenOverlayHost() }
            FlipYearTheme(themeMode = AppThemeMode.DARK) {
                CompositionLocalProvider(LocalFullScreenOverlayHost provides host) {
                    Box(Modifier.fillMaxSize()) {
                        if (visible) {
                            PhotoDetailLightbox(
                                photo = sampleMedia(isVideo = false),
                                onDismiss = { visible = false }
                            )
                        }
                        FullScreenOverlayLayer(host = host)
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lightbox_pager").performTouchInput {
            down(center)
            moveTo(center + Offset(0f, height * 0.11f), delayMillis = 110L)
            advanceEventTime(220L)
            up()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("photo_detail_lightbox").assertIsDisplayed()
    }

    @Test
    fun photoLightbox_pullDownThenBack_cancelsDismissal() {
        var visible by mutableStateOf(true)
        composeRule.setContent {
            val host = remember { FullScreenOverlayHost() }
            FlipYearTheme(themeMode = AppThemeMode.DARK) {
                CompositionLocalProvider(LocalFullScreenOverlayHost provides host) {
                    Box(Modifier.fillMaxSize()) {
                        if (visible) {
                            PhotoDetailLightbox(
                                photo = sampleMedia(isVideo = false),
                                onDismiss = { visible = false }
                            )
                        }
                        FullScreenOverlayLayer(host = host)
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lightbox_pager").performTouchInput {
            down(center)
            moveTo(center + Offset(0f, height * 0.30f), delayMillis = 260L)
            moveTo(center + Offset(0f, height * 0.04f), delayMillis = 260L)
            up()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("photo_detail_lightbox").assertIsDisplayed()
    }

    @Test
    fun videoLightbox_inFullScreenOverlayHost_bottomDockAndActionsAreFullyUnclipped() {
        composeRule.mainClock.autoAdvance = false
        var visible by mutableStateOf(true)

        composeRule.setContent {
            val host = remember { FullScreenOverlayHost() }
            FlipYearTheme(themeMode = AppThemeMode.DARK) {
                CompositionLocalProvider(LocalFullScreenOverlayHost provides host) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("root_viewport")
                    ) {
                        if (visible) {
                            PhotoDetailLightbox(
                                photo = sampleMedia(isVideo = true),
                                onDismiss = { visible = false },
                                onKeep = { _, _ -> },
                                onTrash = {}
                            )
                        }
                        FullScreenOverlayLayer(host = host)
                    }
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("photo_detail_lightbox")
            .assertContentDescriptionEquals("视频预览，第 1 项，共 1 项")

        val rootBounds = composeRule.onNodeWithTag("root_viewport").getUnclippedBoundsInRoot()
        val dockBounds = composeRule.onNodeWithTag("lightbox_bottom_dock").getUnclippedBoundsInRoot()
        val keepBounds = composeRule.onNodeWithTag("lightbox_keep_button").getUnclippedBoundsInRoot()

        composeRule.onNodeWithTag("lightbox_reader_actions_button").assertDoesNotExist()
        composeRule.onNodeWithTag("lightbox_bottom_dock").assertIsDisplayed()
        composeRule.onNodeWithTag("lightbox_trash_button").assertIsDisplayed()
        composeRule.onNodeWithTag("lightbox_favorite_button").assertIsDisplayed()
        composeRule.onNodeWithTag("lightbox_keep_button").assertIsDisplayed()

        assertTrue(
            "Expected video bottom dock (${dockBounds.bottom}) to sit >= 12dp above viewport bottom (${rootBounds.bottom})",
            dockBounds.bottom <= rootBounds.bottom - 12.dp
        )
        assertTrue(keepBounds.bottom <= dockBounds.bottom)

        composeRule.onNodeWithTag("lightbox_close_button").performClick()
        // 收起动效 220ms，再加首帧与回调的两帧余量。
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_detail_lightbox").assertDoesNotExist()
    }
}
