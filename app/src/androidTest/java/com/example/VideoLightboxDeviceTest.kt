package com.example

import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.FlipYearDatabase
import com.example.data.MediaType
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import java.io.File
import java.util.Calendar
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VideoLightboxDeviceTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val dao get() = FlipYearDatabase.getInstance(context).flipYearDao()

    @Test fun realVideoLightboxPullDownDismissesFromPlayerSurface() {
        node("onboarding_demo_button").performClick()
        node("yearbook_card_2026")

        val fixture = File(context.filesDir, "video-lightbox-fixture.mp4")
        instrumentation.context.assets.open("video_compression_fixture.mp4").use { input ->
            fixture.outputStream().use { output -> input.copyTo(output) }
        }
        val takenAt = Calendar.getInstance().apply { set(2026, Calendar.OCTOBER, 21, 14, 15, 0) }.timeInMillis
        val caption = "视频暗房下拉回归"
        runBlocking {
            dao.insertPhotos(listOf(
                PhotoItemEntity(
                    mediaStoreKey = "test-video-lightbox-pull",
                    mediaType = MediaType.VIDEO.name,
                    durationMs = 2_000L,
                    mimeType = "video/mp4",
                    year = 2026,
                    month = 10,
                    day = 21,
                    takenAtMillis = takenAt,
                    fileSizeBytes = fixture.length(),
                    widthPx = 1280,
                    heightPx = 720,
                    contentUri = Uri.fromFile(fixture).toString(),
                    status = PhotoStatus.UNREVIEWED.name,
                    caption = caption,
                    isSample = true
                )
            ))
        }
        val videoId = runBlocking {
            dao.getPhotosForMonth(2026, 10).first { it.caption == caption }.id
        }

        node("nav_tab_gallery").performClick()
        node("gallery_single_$videoId").performClick()
        node("inline_video_player")
        node("lightbox_pager").performTouchInput {
            swipe(center, center + Offset(0f, height * 0.34f), durationMillis = 620L)
        }
        ui.waitUntil(15_000) {
            ui.onAllNodesWithTag("photo_detail_lightbox").fetchSemanticsNodes().isEmpty()
        }
        node("gallery_single_$videoId")
    }

    private fun node(tag: String) = run {
        ui.waitUntil(25_000) { ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithTag(tag).assertIsDisplayed()
    }
}
