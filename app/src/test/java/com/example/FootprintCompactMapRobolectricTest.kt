package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.PhotoItemEntity
import com.example.data.MediaType
import com.example.ui.FlipYearUiState
import com.example.ui.LocationCluster
import com.example.ui.MediaFilter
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
    fun mapStartsClearAndOverviewKeepsUnlocatedMediaReachable() {
        val located = fixture(1L).copy(locationName = "fixture place", latitude = 32.0, longitude = 118.0)
        val unlocated = fixture(2L)
        val cluster = LocationCluster("fixture place", 32.0, 118.0, listOf(located), located, 1, 1024)
        var filter by mutableStateOf(MediaFilter.ALL)
        compose.setContent {
            FlipYearTheme {
                FootprintMapScreen(
                    uiState = FlipYearUiState(
                        isLoading = false, mediaFilter = filter,
                        locationClusters = listOf(cluster), unlocatedPhotos = listOf(unlocated)
                    ),
                    onCleanLocation = { error("Browsing and filtering must not start cleanup") },
                    onKeepPhoto = { _, _ -> },
                    onTrashPhoto = {},
                    onRequestMediaLocationPermission = {},
                    onTriggerGpsBackfill = {},
                    onMediaFilterChanged = { filter = it }
                )
            }
        }

        compose.onNodeWithTag("footprint_compact_toolbar").assertIsDisplayed()
        compose.onNodeWithTag("location_detail_card").assertDoesNotExist()
        compose.onNodeWithTag("map_unlocated_entry").assertDoesNotExist()

        compose.onNodeWithTag("footprint_filter_menu").performClick()
        compose.onNodeWithTag("map_filter_videos").performClick()
        compose.waitForIdle()
        assertEquals(MediaFilter.VIDEOS, filter)
        compose.onNodeWithTag("location_detail_card").assertDoesNotExist()

        compose.onNodeWithTag("map_stats_pill").performClick()
        compose.onNodeWithTag("map_unlocated_entry").assertIsDisplayed().performClick()
        compose.onNodeWithTag("unlocated_detail_card").assertIsDisplayed()
        compose.onNodeWithTag("view_location_media_button").assertIsDisplayed().performClick()
        compose.onNodeWithTag("footprint_media_grid").assertIsDisplayed()
    }

    private fun fixture(id: Long) = PhotoItemEntity(
        id = id, year = 2025, month = 8, day = 1, takenAtMillis = id,
        fileSizeBytes = 1024, widthPx = 1080, heightPx = 1440,
        drawableName = "img_photo_kyoto", mediaType = MediaType.VIDEO.name, caption = "fixture-$id"
    )
}
