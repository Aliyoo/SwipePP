package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import com.example.data.MediaType
import com.example.data.PhotoItemEntity
import com.example.ui.FlipYearUiState
import com.example.ui.screens.MemoryReviewScreen
import com.example.ui.theme.FlipYearTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h890dp-xxhdpi")
class AnnualMemoryReviewRobolectricTest {
    @get:Rule
    val compose = createComposeRule()

    private fun fixture(id: Long, year: Int) = PhotoItemEntity(
        id = id,
        year = year,
        month = 5,
        day = 10,
        takenAtMillis = id,
        fileSizeBytes = 1024,
        widthPx = 1080,
        heightPx = 1440,
        drawableName = "img_photo_kyoto",
        caption = "annual-fixture-$id",
        status = "UNREVIEWED"
    )

    @Test
    fun annualIgnoresLegacyGlobalQueueAndBrowseDoesNotWriteStatus() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val libraryPrefs = context.getSharedPreferences("memory_review", Context.MODE_PRIVATE)
        val yearPrefs = context.getSharedPreferences("memory_review_year_2025", Context.MODE_PRIVATE)
        libraryPrefs.edit().clear().putString("mode", "random").putString("ids", "9").commit()
        yearPrefs.edit().clear().commit()
        try {
            val photos = listOf(fixture(1L, 2025), fixture(2L, 2025), fixture(3L, 2025), fixture(9L, 2026))
            var accessiblePhotos by mutableStateOf(photos)
            var writes = 0
            var undoRounds by mutableStateOf(emptySet<String>())
            var lastWritten: Long? = null
            var lastUndone: Long? = null
            compose.setContent {
                FlipYearTheme {
                    MemoryReviewScreen(
                        uiState = FlipYearUiState(isLoading = false, allAccessiblePhotos = accessiblePhotos),
                        reviewYear = 2025,
                        onKeepPhoto = { photo, _, round, done ->
                            writes++
                            lastWritten = photo.id
                            undoRounds = setOf(round)
                            done(true)
                        },
                        onTrashPhoto = { _, _, done -> writes++; done(true) },
                        onUndoLastAction = { _, id, done -> lastUndone = id; undoRounds = emptySet(); done(true) },
                        undoableRoundIds = undoRounds,
                        onOpenVault = {},
                        onBack = {}
                    )
                }
            }

            compose.onNodeWithTag("memory_review_on_this_day_button").assertDoesNotExist()
            compose.onNodeWithTag("memory_review_random_button").performClick()
            compose.onNodeWithTag("memory_review_photo_card").assertIsDisplayed()
            val queue = checkNotNull(yearPrefs.getString("ids", null)).split(',').map(String::toLong)
            assertEquals(setOf(1L, 2L, 3L), queue.toSet())

            // Drag vertically and diagonally through the card without invoking any action.
            compose.onNodeWithTag("memory_review_deck").performTouchInput {
                swipe(center + Offset(0f, height * 0.26f), center - Offset(0f, height * 0.26f), durationMillis = 420)
                swipe(center, center + Offset(width * 0.25f, -width * 0.25f), durationMillis = 420)
            }
            assertEquals(0, yearPrefs.getInt("index", -1))
            compose.onNodeWithTag("memory_review_timeline").performSemanticsAction(SemanticsActions.SetProgress) { set ->
                assertTrue(set(1f))
            }
            compose.waitForIdle()
            assertEquals(1, yearPrefs.getInt("index", -1))
            assertEquals(0, writes)
            val keep = compose.onNodeWithTag("memory_review_keep_button")
            val treasure = compose.onNodeWithTag("memory_review_treasure_button")
            val trash = compose.onNodeWithTag("memory_review_trash_button")
            assertTrue(keep.fetchSemanticsNode().boundsInRoot.left < treasure.fetchSemanticsNode().boundsInRoot.left)
            assertTrue(treasure.fetchSemanticsNode().boundsInRoot.left < trash.fetchSemanticsNode().boundsInRoot.left)
            keep.performClick()
            assertEquals(queue[1], lastWritten)
            compose.onNodeWithTag("memory_review_previous_button").performClick()
            compose.waitForIdle()
            assertEquals(0, yearPrefs.getInt("index", -1))
            compose.onNodeWithTag("memory_review_undo_button").performClick()
            assertEquals(queue[1], lastUndone)
            val restored = queue[1]
            compose.onNodeWithContentDescription("annual-fixture-$restored").assertIsDisplayed()
            // A queued trash snapshot can arrive after the database undo callback.
            // The cursor remains on this item without rendering inaccessible media.
            compose.runOnIdle { accessiblePhotos = photos.filterNot { it.id == restored } }
            compose.onNodeWithTag("memory_review_media_$restored", useUnmergedTree = true).assertDoesNotExist()
            assertEquals(restored, yearPrefs.getLong("current_id", -1L))
            compose.runOnIdle { accessiblePhotos = photos }
            compose.onNodeWithContentDescription("annual-fixture-$restored").assertIsDisplayed()
            assertEquals(restored, yearPrefs.getLong("current_id", -1L))
            assertEquals("9", libraryPrefs.getString("ids", null))
        } finally {
            libraryPrefs.edit().clear().commit()
            yearPrefs.edit().clear().commit()
        }
    }

    @Test
    fun reviewVideoPlaysAndPausesOnCardAndHorizontalSwipePagesWithoutWriting() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("memory_review_year_2025", Context.MODE_PRIVATE)
        prefs.edit().clear().putString("mode", "random").putString("ids", "1,2").commit()
        val clip = fixture(1L, 2025).copy(mediaType = MediaType.VIDEO.name, durationMs = 30_000L)
        val other = fixture(2L, 2025)
        var writes = 0
        try {
            compose.setContent {
                FlipYearTheme {
                    MemoryReviewScreen(
                        uiState = FlipYearUiState(isLoading = false, allAccessiblePhotos = listOf(clip, other)),
                        reviewYear = 2025,
                        onKeepPhoto = { _, _, _, done -> writes++; done(true) },
                        onTrashPhoto = { _, _, done -> writes++; done(true) },
                        onUndoLastAction = { _, _, done -> done(false) },
                        undoableRoundIds = emptySet(),
                        onOpenVault = {},
                        onBack = {}
                    )
                }
            }
            compose.onNodeWithTag("memory_review_playback_button").assertDoesNotExist()
            compose.onNodeWithTag("memory_review_card_playback").performTouchInput {
                click(Offset(width * 0.28f, height * 0.36f))
            }
            compose.onNodeWithTag("memory_review_inline_pause").assertIsDisplayed().performTouchInput {
                click(Offset(width * 0.72f, height * 0.66f))
            }
            val paused = compose.onNodeWithTag("memory_review_inline_play").assertIsDisplayed()
            paused.performTouchInput {
                swipe(center, center - Offset(width * 0.07f, 0f), durationMillis = 420L)
            }
            compose.waitForIdle()
            assertEquals(0, prefs.getInt("index", 0))
            paused.assertIsDisplayed().performTouchInput {
                swipe(centerRight - Offset(width * 0.15f, 0f), centerLeft + Offset(width * 0.15f, 0f))
            }
            compose.onNodeWithContentDescription(other.caption.orEmpty()).assertIsDisplayed()
            compose.onNodeWithTag("memory_review_inline_pause").assertDoesNotExist()
            assertEquals(1, prefs.getInt("index", -1))
            assertEquals(0, writes)
        } finally {
            prefs.edit().clear().commit()
        }
    }

}
