package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.PhotoItemEntity
import com.example.data.MediaType
import com.example.ui.FlipYearUiState
import com.example.ui.LocationCluster
import com.example.ui.MediaFilter
import com.example.ui.components.FullScreenOverlayHost
import com.example.ui.components.FullScreenOverlayLayer
import com.example.ui.components.LocalFullScreenOverlayHost
import com.example.ui.screens.FootprintMapScreen
import com.example.ui.theme.FlipYearTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h890dp-xxhdpi")
class FootprintCompactMapRobolectricTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun segmentsPlaceBrowseAndDirectUnlocatedHaveNoCleanupSideEffects() {
        val state = configure(fontScale = 1f)
        compose.onNodeWithTag("footprint_compact_toolbar").assertIsDisplayed()
        compose.onNodeWithTag("footprint_place_dock").assertIsDisplayed()
        compose.onNodeWithTag("location_detail_card").assertDoesNotExist()
        compose.onNodeWithTag("footprint_filter_menu").assertDoesNotExist()

        compose.onNodeWithTag("map_filter_videos").performClick()
        compose.runOnIdle { assertEquals(MediaFilter.VIDEOS, state.value) }

        compose.onNodeWithTag("map_stats_pill").performClick()
        compose.onNodeWithTag("footprint_browse_place_fixture place").assertIsDisplayed().performClick()
        compose.onNodeWithTag("location_detail_card").assertIsDisplayed()
        // Decorative artwork has no spoken description. Assert composition here; native capture checks rendering.
        compose.onNodeWithTag("footprint_place_cover", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("view_location_media_button").assertDoesNotExist()
        compose.onNodeWithTag("footprint_location_expand").performClick()
        compose.onNodeWithTag("view_location_media_button").assertIsDisplayed()

        compose.onNodeWithTag("map_filter_photos").performClick()
        compose.onNodeWithTag("location_detail_card").assertDoesNotExist()
        compose.onNodeWithTag("map_unlocated_direct").assertDoesNotExist()
        compose.onNodeWithTag("map_filter_all").performClick()
        compose.onNodeWithTag("map_unlocated_direct").assertIsDisplayed().performClick()
        compose.onNodeWithTag("unlocated_detail_card").assertIsDisplayed()
        compose.onNodeWithTag("view_location_media_button").assertIsDisplayed().performClick()
        compose.onNodeWithTag("footprint_media_grid").assertIsDisplayed()
        compose.onNodeWithTag("footprint_grid_media_2").performClick()
        compose.onNodeWithTag("photo_detail_lightbox").assertIsDisplayed()
        compose.onNodeWithTag("lightbox_close_button").performClick()
        compose.onNodeWithTag("photo_detail_lightbox").assertDoesNotExist()
        compose.onNodeWithTag("footprint_grid_media_2").assertIsDisplayed()
        compose.runOnIdle { assertEquals(MediaFilter.ALL, state.value) }
    }

    @Test
    fun largeFontKeepsTheFilterLabeledAndBothDockActionsReachable() {
        val state = configure(fontScale = 1.5f)
        compose.onNodeWithTag("map_stats_pill").assertIsDisplayed()
        compose.onNodeWithTag("map_unlocated_direct").assertIsDisplayed()
        compose.onNodeWithTag("map_filter_videos").assertDoesNotExist()
        compose.onNodeWithTag("footprint_filter_menu").assertIsDisplayed().performClick()
        compose.onNodeWithTag("map_filter_videos").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(MediaFilter.VIDEOS, state.value) }
    }

    private fun configure(fontScale: Float): androidx.compose.runtime.State<MediaFilter> {
        val located = fixture(1L).copy(locationName = "fixture place", latitude = 32.0, longitude = 118.0)
        val unlocated = fixture(2L).copy(mediaType = MediaType.IMAGE.name)
        val cluster = LocationCluster("fixture place", 32.0, 118.0, listOf(located), located, 1, 1024)
        val filter = mutableStateOf(MediaFilter.ALL)
        compose.setContent {
            FlipYearTheme {
                val baseDensity = LocalDensity.current.density
                val overlayHost = remember { FullScreenOverlayHost() }
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity, fontScale),
                    LocalFullScreenOverlayHost provides overlayHost
                ) {
                    Box {
                        val showVideos = filter.value != MediaFilter.PHOTOS
                        FootprintMapScreen(
                            uiState = FlipYearUiState(
                                isLoading = false, mediaFilter = filter.value,
                                locationClusters = if (showVideos) listOf(cluster) else emptyList(),
                                unlocatedPhotos = if (showVideos) listOf(unlocated) else emptyList()
                            ),
                            onCleanLocation = { error("Browsing and filtering must not start cleanup") },
                            onKeepPhoto = { _, _ -> },
                            onTrashPhoto = {},
                            onRequestMediaLocationPermission = {},
                            onTriggerGpsBackfill = {},
                            onMediaFilterChanged = { filter.value = it }
                        )
                        FullScreenOverlayLayer(overlayHost)
                    }
                }
            }
        }
        return filter
    }

    private fun fixture(id: Long) = PhotoItemEntity(
        id = id, year = 2025, month = 8, day = 1, takenAtMillis = id,
        fileSizeBytes = 1024, widthPx = 1080, heightPx = 1440,
        drawableName = "img_photo_kyoto", mediaType = MediaType.VIDEO.name, caption = "fixture-$id"
    )
}
