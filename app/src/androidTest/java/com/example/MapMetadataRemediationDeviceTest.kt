package com.example

import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.assertTextContains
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

    @Test fun stackedPhotoPinsOpenAllMembersAndReturnToTheSameMap() {
        openDemo()
        val dao = FlipYearDatabase.getInstance(context).flipYearDao()
        // Only this cleared emulator's bundled samples are rewritten, never device media.
        val demo = runBlocking { dao.getPhotosByIds(dao.getSamplePhotoIds()) }.filter { it.isSample }.sortedBy { it.isVideo }
        check(demo.size >= 3)
        val north = "QA · North Gate"
        val south = "QA · South Gate"
        val river = "QA · River Walk"
        val clusteredPhotos = demo.mapIndexed { index, photo ->
            val label = listOf(north, south, river).getOrNull(index)
            photo.copy(
                locationName = label,
                latitude = if (label == null) null else if (index == 2) 43.0 else 31.0,
                longitude = if (label == null) null else if (index == 2) 127.0 else 112.0,
                gpsScanned = true
            )
        }
        runBlocking { dao.insertPhotos(clusteredPhotos) }
        openVectorMap()
        node("map_fit_all_button").performClick()
        fun riverAnchor(): Offset = node("map_pin_$river").fetchSemanticsNode().positionInRoot
        node("map_pin_$river")
        shot("24-map-two-independent-prints")
        val original = riverAnchor()

        node("map_pin_$north").performClick()
        node("footprint_group_sheet")
        node("footprint_group_place_$north")
        node("footprint_group_place_$south")
        shot("25-nearby-place-sheet")
        Espresso.pressBack()
        ui.waitUntil(10_000) { ui.onAllNodesWithTag("footprint_group_sheet").fetchSemanticsNodes().isEmpty() }
        assertEquals(original.x, riverAnchor().x, 1f)
        assertEquals(original.y, riverAnchor().y, 1f)
        node("map_pin_$north").performClick()
        node("footprint_group_place_$south").performClick()
        // The label is intentionally merged into its clickable header for TalkBack.
        node("footprint_selected_location_name", unmerged = true).assertTextContains(south)
        assertEquals(original.x, riverAnchor().x, 1f)
        assertEquals(original.y, riverAnchor().y, 1f)

        fun liftCard() {
            node("footprint_location_expand").performTouchInput {
                swipe(center + Offset(0f, height * 0.30f), center - Offset(0f, height * 1.20f), durationMillis = 430L)
            }
        }
        liftCard()
        node("view_location_media_button")
        shot("26-expanded-place-card")
        liftCard()
        node("footprint_media_grid")
        val tile = "footprint_grid_media_${clusteredPhotos[1].id}"
        node(tile)
        shot("27-place-media")
        node(tile).performClick()
        node("lightbox_exif_button")
        Espresso.pressBack()
        node("footprint_media_grid")
        node("footprint_grid_back").performClick()
        node("footprint_selected_location_name", unmerged = true).assertTextContains(south)
        assertEquals(original.x, riverAnchor().x, 1f)
        assertEquals(original.y, riverAnchor().y, 1f)

        Espresso.pressBack() // expanded -> compact
        ui.waitUntil(10_000) { ui.onAllNodesWithTag("view_location_media_button").fetchSemanticsNodes().isEmpty() }
        Espresso.pressBack() // compact -> map
        // Demo indexing can briefly cover the place dock with a completion snackbar.
        ui.waitUntil(15_000) { ui.onAllNodesWithTag("bottom_feedback_snackbar").fetchSemanticsNodes().isEmpty() }
        node("map_stats_pill").performClick()
        node("footprint_place_search").performTextInput("South Gate")
        node("footprint_place_search").performImeAction()
        Espresso.closeSoftKeyboard()
        node("footprint_browse_media_$south").performClick()
        node(tile)
        node("footprint_grid_back").performClick()
        node("footprint_place_search").assertTextContains("South Gate")
        node("footprint_browse_media_$south")
        shot("28-place-book-return")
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

    private fun node(tag: String, unmerged: Boolean = false): SemanticsNodeInteraction {
        try {
            ui.waitUntil(25_000) {
                ui.onAllNodesWithTag(tag, useUnmergedTree = unmerged).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (failure: androidx.compose.ui.test.ComposeTimeoutException) {
            throw AssertionError("Control $tag not found (unmerged=$unmerged)", failure)
        }
        return ui.onNodeWithTag(tag, useUnmergedTree = unmerged).assertIsDisplayed()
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
