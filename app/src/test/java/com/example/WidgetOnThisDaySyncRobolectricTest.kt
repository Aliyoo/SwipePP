package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.MediaAccessLevel
import com.example.data.PhotoItemEntity
import com.example.ui.CalendarDay
import com.example.ui.FlipYearUiState
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.FlipYearTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h890dp-xxhdpi")
class WidgetOnThisDaySyncRobolectricTest {

    @get:Rule
    val compose = createComposeRule()

    private fun fixture(id: Long, year: Int, month: Int, day: Int) = PhotoItemEntity(
        id = id,
        year = year,
        month = month,
        day = day,
        takenAtMillis = id * 1_000L,
        fileSizeBytes = 2048L,
        widthPx = 1080,
        heightPx = 1440,
        drawableName = "img_photo_kyoto",
        caption = "widget-sync-$id",
        status = "KEPT"
    )

    @Test
    fun widgetPhotoFocusOpensTodayOnTheRequestedNearYear() {
        val today = CalendarDay.today()
        val photos = listOf(
            fixture(20L, today.year - 2, today.month, today.day),
            fixture(21L, today.year - 1, today.month, today.day)
        )
        var consumed = false
        compose.setContent {
            FlipYearTheme {
                TodayScreen(
                    uiState = FlipYearUiState(
                        isLoading = false,
                        mediaAccessLevel = MediaAccessLevel.FULL,
                        allPhotos = photos,
                        allAccessiblePhotos = photos
                    ),
                    onOpenMemory = {},
                    onOpenReunionPhoto = {},
                    onOpenMonth = { _, _ -> },
                    onOpenYearbook = {},
                    onTrash = {},
                    onKeep = {},
                    onRequestMediaPermission = {},
                    focusPhotoId = 21L,
                    onFocusConsumed = { consumed = true }
                )
            }
        }

        compose.waitForIdle()
        compose.onNodeWithTag("today_page_near").assertIsDisplayed()
        compose.onNodeWithText("一年前的今天").assertIsDisplayed()
        compose.runOnIdle { assertTrue(consumed) }
    }

    @Test
    fun unavailableWidgetPhotoIsConsumedWithoutLeavingTodayNear() {
        val today = CalendarDay.today()
        val photos = listOf(fixture(20L, today.year - 1, today.month, today.day))
        var consumed = false
        compose.setContent {
            FlipYearTheme {
                TodayScreen(
                    uiState = FlipYearUiState(
                        isLoading = false,
                        mediaAccessLevel = MediaAccessLevel.FULL,
                        allPhotos = photos,
                        allAccessiblePhotos = photos
                    ),
                    onOpenMemory = {},
                    onOpenReunionPhoto = {},
                    onOpenMonth = { _, _ -> },
                    onOpenYearbook = {},
                    onTrash = {},
                    onKeep = {},
                    onRequestMediaPermission = {},
                    focusPhotoId = 999L,
                    onFocusConsumed = { consumed = true }
                )
            }
        }

        compose.waitForIdle()
        compose.onNodeWithTag("today_page_near").assertIsDisplayed()
        compose.runOnIdle { assertTrue(consumed) }
    }
}
