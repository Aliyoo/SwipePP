package com.example

import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.FlipYearDatabase
import com.example.data.ImageFormat
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MapMetadataRemediationDeviceTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    @Test fun fitAllKeepsCompletePinCardsInsideVectorMap() {
        openDemo()
        openVectorMap()
        node("map_fit_all_button").performClick()
        shot("08-vector-fit-full-cards")
        val frame = node("footprint_interactive_map").fetchSemanticsNode()
        val cards = ui.onAllNodes(
            SemanticsMatcher("Map photo pin") {
                it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("map_pin_") == true
            },
            useUnmergedTree = true
        ).fetchSemanticsNodes()
        check(cards.size >= 2) { "Needs distinct edge groups to exercise fit: ${cards.size}" }
        val margin = 6 * context.resources.displayMetrics.density
        val left = frame.positionInRoot.x
        val top = frame.positionInRoot.y
        val right = left + frame.size.width
        val bottom = top + frame.size.height
        for (card in cards) {
            // boundsInRoot is clipped by its ancestors and would hide this regression.
            val x = card.positionInRoot.x
            val y = card.positionInRoot.y
            check(x >= left + margin && x + card.size.width <= right - margin &&
                y >= top + margin && y + card.size.height <= bottom - margin) {
                "Pin extends into protected map margin: ${card.positionInRoot} ${card.size}; frame=${frame.size}"
            }
        }
    }

    @Test fun photoFormatIsLocalizedWithoutHidingKnownFormats() {
        openDemo()
        val dao = FlipYearDatabase.getInstance(context).flipYearDao()
        val items = runBlocking { dao.getPhotosForMonth(2026, 10) }
            .filter { it.isSample && !it.isVideo && it.locationName == "京都 · 祇园" }
        val unknown = items.first { it.imageFormatKind == ImageFormat.UNKNOWN }
        val known = items.first { it.id != unknown.id }.copy(imageFormat = ImageFormat.JPEG.name)
        // Use only a bundled demo item, on the cleared test app database.
        runBlocking { dao.insertPhotos(listOf(known)) }
        // Use the same settled, offline map route as the design audit. No online fallback overlay.
        openVectorMap()
        node("map_fit_all_button").performClick()
        shot("08b-map-before-format-check")
        node("map_stats_pill").performClick()
        node("footprint_place_search").performTextInput("祇园")
        node("footprint_place_search").performImeAction()
        Espresso.closeSoftKeyboard()
        node("footprint_browse_media_京都 · 祇园").performClick()
        node("footprint_grid_media_${unknown.id}").performClick()
        node("lightbox_exif_button").performClick()
        node("lightbox_exif_drawer")
        ui.onNodeWithText(context.getString(R.string.lightbox_exif_format_unrecognized)).assertIsDisplayed()
        ui.onNodeWithText("UNKNOWN").assertDoesNotExist()
        shot("09-format-unrecognized")
        Espresso.pressBack()
        ui.waitUntil(25_000) { ui.onAllNodesWithTag("lightbox_exif_drawer").fetchSemanticsNodes().isEmpty() }
        Espresso.pressBack()
        node("footprint_grid_media_${known.id}").performClick()
        node("lightbox_exif_button").performClick()
        node("lightbox_exif_drawer")
        ui.onNodeWithText("JPEG").assertIsDisplayed()
        shot("10-format-known-jpeg")
    }

    private fun openVectorMap() {
        node("nav_tab_map").performClick()
        node("map_layer_toggle").performClick()
        ui.onNodeWithText("矢量", useUnmergedTree = true).assertIsDisplayed().performClick()
        node("footprint_interactive_map")
    }

    private fun openDemo() {
        val args = InstrumentationRegistry.getArguments()
        node("onboarding_demo_button")
        ui.runOnIdle {
            val config = ui.activity.resources.configuration
            assertEquals(args.getString("expectedFontScale")!!.toFloat(), config.fontScale, 0.01f)
            assertEquals(args.getString("expectedNight") == "yes",
                config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES)
        }
        node("onboarding_demo_button").performClick()
        node("yearbook_card_2026")
    }

    private fun node(tag: String): SemanticsNodeInteraction {
        ui.waitUntil(25_000) { ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        return ui.onNodeWithTag(tag).assertIsDisplayed()
    }

    private fun shot(stem: String) {
        val dir = File(context.filesDir, "vault-review-validation").apply { mkdirs() }
        repeat(5) {
            ui.waitForIdle()
            SystemClock.sleep(350)
            val first = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
            try {
                SystemClock.sleep(230)
                val second = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
                try {
                    check(second.width == 1080 && second.height == 2340)
                    if (first.sameAs(second)) {
                        File(dir, "$stem.png").outputStream().use {
                            check(second.compress(Bitmap.CompressFormat.PNG, 100, it))
                        }
                        return
                    }
                } finally { second.recycle() }
            } finally { first.recycle() }
        }
        error("No stable frame: $stem")
    }
}
