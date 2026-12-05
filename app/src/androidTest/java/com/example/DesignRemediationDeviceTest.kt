package com.example

import android.os.SystemClock
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.LocalMediaScanner
import com.example.data.MediaAccessLevel
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Uses only the bundled demo archive. No system media is created or deleted. */
@RunWith(AndroidJUnit4::class)
class DesignRemediationDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun firstLaunchDemoThenVisitGalleryYearbookAndPlaceWithoutPermission() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val scanner = LocalMediaScanner(instrumentation.targetContext)
        assertEquals(MediaAccessLevel.NONE, scanner.checkMediaAccess())
        await("onboarding_grant_media_button")
        val targetPackage = instrumentation.targetContext.packageName
        // After pm clear or UI-mode changes, accessibility can briefly publish a null root.
        // Require the actual activity to be in front; a permission dialog cannot satisfy this.
        compose.waitUntil(timeoutMillis = 15_000) {
            instrumentation.uiAutomation.rootInActiveWindow?.packageName?.toString() == targetPackage &&
                compose.runOnIdle { compose.activity.hasWindowFocus() }
        }
        val arguments = InstrumentationRegistry.getArguments()
        compose.runOnIdle {
            val config = compose.activity.resources.configuration
            arguments.getString("expectedFontScale")?.toFloat()?.let {
                assertEquals(it, config.fontScale, 0.01f)
            }
            arguments.getString("expectedNight")?.let {
                val night = config.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
                val expected = if (it == "yes") android.content.res.Configuration.UI_MODE_NIGHT_YES
                    else android.content.res.Configuration.UI_MODE_NIGHT_NO
                assertEquals(expected, night)
            }
        }
        capture("01-onboarding")
        await("onboarding_demo_button").performClick()
        await("yearbook_card_2026")
        assertEquals(MediaAccessLevel.NONE, scanner.checkMediaAccess())
        // The feedback panel is intentionally transient; it is not part of either layout.
        compose.waitUntil(timeoutMillis = 12_000) {
            compose.onAllNodesWithTag("bottom_feedback_snackbar").fetchSemanticsNodes().isEmpty()
        }
        capture("02-library-demo")

        await("yearbook_card_2026").performClick()
        await("flipbook_yearbook_header")
        capture("03-yearbook")
        await("flipbook_back_button").performClick()
        await("nav_tab_gallery").performClick()
        await("gallery_tools_button").performClick()
        await("gallery_swipe_clean_button")
        compose.onNodeWithTag("gallery_context_resume").assertDoesNotExist()
        capture("04-gallery-scope")
        await("gallery_swipe_clean_button").performClick()
        await("gallery_cleanup_scope_drawer")
        capture("04b-cleanup-confirm")
        Espresso.pressBack()

        await("nav_tab_map").performClick()
        await("map_stats_pill").performClick()
        await("footprint_place_search").performTextInput("祇园")
        await("footprint_place_search").performImeAction()
        Espresso.closeSoftKeyboard()
        val media = "footprint_browse_media_京都 · 祇园"
        await(media)
        capture("05-place-book")
        await(media).performClick()
        await("footprint_media_grid")
        capture("06-place-media")
        Espresso.pressBack()
        await(media)
        capture("07-place-book-restored")
        assertEquals(MediaAccessLevel.NONE, scanner.checkMediaAccess())
    }

    private fun await(tag: String): androidx.compose.ui.test.SemanticsNodeInteraction {
        compose.waitUntil(timeoutMillis = 20_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
        return compose.onNodeWithTag(tag).assertIsDisplayed()
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // Compose idleness does not wait for the emulator compositor or IME animation.
        // Allow their final frame to be presented, then synchronize again before capture.
        instrumentation.waitForIdleSync()
        SystemClock.sleep(850)
        compose.waitForIdle()
        instrumentation.waitForIdleSync()
        val directory = File(instrumentation.targetContext.filesDir, "remediation-screens").apply { mkdirs() }
        val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            require(screenshot.width == 1080 && screenshot.height == 2340) {
                "Expected a native 1080x2340 panel; $name captured ${screenshot.width}x${screenshot.height}"
            }
            File(directory, "$name.png").outputStream().use {
                check(screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            screenshot.recycle()
        }
    }
}
