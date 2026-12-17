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
        // One-step direct card: thumbnails & primary actions are shown immediately upon selecting a place.
        compose.onNodeWithTag("view_location_media_button").assertIsDisplayed()
        compose.onNodeWithTag("footprint_location_expand").performClick()
        compose.onNodeWithTag("view_location_media_button").assertDoesNotExist()
        compose.onNodeWithTag("footprint_location_expand").performClick()
        compose.onNodeWithTag("view_location_media_button").assertIsDisplayed()
        compose.onNodeWithTag("footprint_close_card_button").assertIsDisplayed().performClick()
        compose.onNodeWithTag("location_detail_card").assertDoesNotExist()
        compose.onNodeWithTag("footprint_place_dock").assertIsDisplayed()

        // Re-select via directory and verify filter switch resets card cleanly.
        compose.onNodeWithTag("map_stats_pill").performClick()
        compose.onNodeWithTag("footprint_browse_place_fixture place").assertIsDisplayed().performClick()
        compose.onNodeWithTag("location_detail_card").assertIsDisplayed()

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

    @Test
    fun directorySortTabsAndGridTreasureFilterAndCleanupSealWork() {
        var cleanedLocation: String? = null
        val treasured = fixture(11L).copy(
            locationName = "北京市 · 东城区",
            latitude = 39.92,
            longitude = 116.41,
            year = 2025,
            month = 10,
            isFavorite = true,
            status = "KEPT"
        )
        val pending = fixture(12L).copy(
            locationName = "北京市 · 东城区",
            latitude = 39.92,
            longitude = 116.41,
            year = 2024,
            month = 5,
            isFavorite = false,
            status = "UNREVIEWED"
        )
        val shanghaiPhoto = fixture(13L).copy(
            locationName = "上海市 · 黄浦区",
            latitude = 31.23,
            longitude = 121.47,
            year = 2026,
            month = 1,
            takenAtMillis = 99L,
            isFavorite = false,
            status = "KEPT"
        )
        val cluster = LocationCluster(
            locationName = "北京市 · 东城区",
            latitude = 39.92,
            longitude = 116.41,
            photos = listOf(treasured, pending),
            coverPhoto = treasured,
            unreviewedCount = 1,
            totalBytes = 2048
        )
        val secondCluster = LocationCluster(
            locationName = "上海市 · 黄浦区",
            latitude = 31.23,
            longitude = 121.47,
            photos = listOf(shanghaiPhoto),
            coverPhoto = shanghaiPhoto,
            unreviewedCount = 0,
            totalBytes = 1024
        )
        compose.setContent {
            FlipYearTheme {
                val overlayHost = remember { FullScreenOverlayHost() }
                CompositionLocalProvider(LocalFullScreenOverlayHost provides overlayHost) {
                    Box {
                        FootprintMapScreen(
                            uiState = FlipYearUiState(
                                isLoading = false,
                                mediaFilter = MediaFilter.ALL,
                                locationClusters = listOf(cluster, secondCluster),
                                unlocatedPhotos = emptyList()
                            ),
                            onCleanLocation = { cleanedLocation = it.locationKey },
                            onKeepPhoto = { _, _ -> },
                            onTrashPhoto = {},
                            onRequestMediaLocationPermission = {},
                            onTriggerGpsBackfill = {},
                            onMediaFilterChanged = {}
                        )
                        FullScreenOverlayLayer(overlayHost)
                    }
                }
            }
        }

        // Open place directory and toggle sort tabs
        compose.onNodeWithTag("map_stats_pill").performClick()
        compose.onNodeWithTag("footprint_sort_most").assertIsDisplayed()
        compose.onNodeWithTag("footprint_sort_recent").assertIsDisplayed().performClick()
        compose.onNodeWithTag("footprint_sort_pending").assertIsDisplayed().performClick()
        compose.onNodeWithTag("footprint_browse_media_北京市 · 东城区").assertIsDisplayed().performClick()

        // In-grid treasure filter & cleanup seal
        compose.onNodeWithTag("footprint_media_grid").assertIsDisplayed()
        compose.onNodeWithTag("footprint_grid_media_11").assertIsDisplayed()
        compose.onNodeWithTag("footprint_grid_media_12").assertIsDisplayed()
        compose.onNodeWithTag("footprint_grid_filter_treasured").assertIsDisplayed().performClick()
        compose.onNodeWithTag("footprint_grid_media_11").assertIsDisplayed()
        compose.onNodeWithTag("footprint_grid_media_12").assertDoesNotExist()
        compose.onNodeWithTag("footprint_grid_filter_all").assertIsDisplayed().performClick()
        compose.onNodeWithTag("footprint_grid_media_12").assertIsDisplayed()

        compose.onNodeWithTag("footprint_grid_organize_button").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("北京市 · 东城区", cleanedLocation) }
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
