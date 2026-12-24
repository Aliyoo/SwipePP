package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.data.MediaAccessLevel
import com.example.data.PhotoItemEntity
import com.example.ui.DateRangeFilter
import com.example.ui.FlipYearUiState
import com.example.ui.MemoryReviewMode
import com.example.ui.screens.MemoryReviewScreen
import com.example.ui.theme.FlipYearTheme
import java.util.Calendar
import org.junit.Assert.assertEquals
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
    fun widgetLaunchReplacesStaleOnThisDaySessionAndAlignsToWidgetPhoto() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("memory_review", Context.MODE_PRIVATE)
        val now = Calendar.getInstance()
        val todayYear = now.get(Calendar.YEAR)
        val todayMonth = now.get(Calendar.MONTH) + 1
        val todayDay = now.get(Calendar.DAY_OF_MONTH)
        val todayKey = DateRangeFilter.encodeDateKey(todayYear, todayMonth, todayDay)

        val staleDate = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -3) }
        val stalePhoto = fixture(
            id = 10L,
            year = staleDate.get(Calendar.YEAR) - 2,
            month = staleDate.get(Calendar.MONTH) + 1,
            day = staleDate.get(Calendar.DAY_OF_MONTH)
        )
        val todayPhotoA = fixture(id = 20L, year = todayYear - 2, month = todayMonth, day = todayDay)
        val todayPhotoB = fixture(id = 21L, year = todayYear - 1, month = todayMonth, day = todayDay)

        // Simulate a legacy persisted ON_THIS_DAY session stuck on the day the widget was first added.
        prefs.edit().clear()
            .putString("mode", MemoryReviewMode.ON_THIS_DAY.prefKey)
            .putString("ids", "10")
            .putInt("index", 0)
            .putLong("current_id", 10L)
            .commit()

        var focusId by mutableStateOf<Long?>(21L)
        var launchToken by mutableLongStateOf(1L)

        try {
            compose.setContent {
                FlipYearTheme {
                    MemoryReviewScreen(
                        uiState = FlipYearUiState(
                            isLoading = false,
                            allAccessiblePhotos = listOf(stalePhoto, todayPhotoA, todayPhotoB)
                        ),
                        autoStartMode = MemoryReviewMode.ON_THIS_DAY,
                        autoStartFocusPhotoId = focusId,
                        autoStartLaunchToken = launchToken,
                        onKeepPhoto = { _, _, _, done -> done(true) },
                        onTrashPhoto = { _, _, done -> done(true) },
                        onUndoLastAction = { _, _, done -> done(true) },
                        undoableRoundIds = emptySet(),
                        onOpenVault = {},
                        onBack = {}
                    )
                }
            }

            compose.waitForIdle()
            compose.onNodeWithContentDescription("widget-sync-21").assertIsDisplayed()
            assertEquals(todayKey, prefs.getInt("session_date_key", -1))
            assertEquals(21L, prefs.getLong("current_id", -1L))

            // Simulates user cycling the widget to another photo today and tapping in again.
            compose.runOnIdle {
                focusId = 20L
                launchToken = 2L
            }
            compose.waitForIdle()
            compose.onNodeWithContentDescription("widget-sync-20").assertIsDisplayed()
            assertEquals(20L, prefs.getLong("current_id", -1L))
        } finally {
            prefs.edit().clear().commit()
        }
    }

    @Test
    fun coldStartMediaScanWaitsAndEntersOnThisDayDirectlyWithoutModePicker() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("memory_review", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val now = Calendar.getInstance()
        val todayYear = now.get(Calendar.YEAR)
        val todayMonth = now.get(Calendar.MONTH) + 1
        val todayDay = now.get(Calendar.DAY_OF_MONTH)
        val todayPhotoA = fixture(id = 30L, year = todayYear - 2, month = todayMonth, day = todayDay)
        val todayPhotoB = fixture(id = 31L, year = todayYear - 1, month = todayMonth, day = todayDay)

        // Mirrors cold-start window right after access.refreshing(FULL): isLoading=false,
        // device photos are temporarily inaccessible until MediaStore scan completes.
        var uiState by mutableStateOf(
            FlipYearUiState(
                isLoading = false,
                isScanningDevice = false,
                mediaAccessLevel = MediaAccessLevel.FULL,
                hasDeviceMedia = true,
                allAccessiblePhotos = emptyList(),
                inaccessibleMediaIds = setOf(30L, 31L)
            )
        )

        try {
            compose.setContent {
                FlipYearTheme {
                    MemoryReviewScreen(
                        uiState = uiState,
                        autoStartMode = MemoryReviewMode.ON_THIS_DAY,
                        autoStartFocusPhotoId = 31L,
                        autoStartLaunchToken = 99L,
                        onKeepPhoto = { _, _, _, done -> done(true) },
                        onTrashPhoto = { _, _, done -> done(true) },
                        onUndoLastAction = { _, _, done -> done(true) },
                        undoableRoundIds = emptySet(),
                        onOpenVault = {},
                        onBack = {}
                    )
                }
            }

            compose.waitForIdle()
            compose.onNodeWithTag("memory_review_auto_loading").assertIsDisplayed()
            compose.onNodeWithTag("memory_review_on_this_day_button").assertDoesNotExist()
            compose.onNodeWithTag("memory_review_random_button").assertDoesNotExist()

            // Active scan stage: still waits calmly without flashing mode picker.
            compose.runOnIdle {
                uiState = uiState.copy(isScanningDevice = true)
            }
            compose.waitForIdle()
            compose.onNodeWithTag("memory_review_auto_loading").assertIsDisplayed()
            compose.onNodeWithTag("memory_review_on_this_day_button").assertDoesNotExist()

            // Scan finishes and publishes accessible photos: enters On This Day deck immediately.
            compose.runOnIdle {
                uiState = uiState.copy(
                    isScanningDevice = false,
                    allAccessiblePhotos = listOf(todayPhotoA, todayPhotoB),
                    inaccessibleMediaIds = emptySet()
                )
            }
            compose.waitForIdle()
            compose.onNodeWithContentDescription("widget-sync-31").assertIsDisplayed()
            compose.onNodeWithTag("memory_review_on_this_day_button").assertDoesNotExist()
            assertEquals(31L, prefs.getLong("current_id", -1L))
        } finally {
            prefs.edit().clear().commit()
        }
    }
}
