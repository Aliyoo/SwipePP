package com.example

import android.graphics.Bitmap
import android.os.SystemClock
import android.content.res.Configuration
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.FlipYearDatabase
import com.example.data.PhotoStatus
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Only bundled sample items are mutated on the disposable test AVD. */
@RunWith(AndroidJUnit4::class)
class VaultReviewRemediationDeviceTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val results get() = File(context.filesDir, "vault-review-validation").apply { mkdirs() }

    @Test fun vaultDockFitsAndUndoDoesNotCoverActions() {
        openDemo()
        node("nav_tab_vault").performClick()
        node("vault_empty_organize_button")
        val dao = FlipYearDatabase.getInstance(context).flipYearDao()
        val ids = runBlocking {
            dao.getSamplePhotoIds().take(2).also {
                check(it.size == 2)
                dao.updatePhotosStatus(it, PhotoStatus.TRASHED.name, System.currentTimeMillis())
            }
        }
        shot("01-vault-dock")
        val restore = node("vault_restore_all_button").fetchSemanticsNode().boundsInRoot
        val review = node("vault_purge_button").fetchSemanticsNode().boundsInRoot
        val large = InstrumentationRegistry.getArguments().getString("expectedFontScale")!!.toFloat() > 1.2f
        if (large) {
            check(restore.bottom <= review.top) { "Large text actions not stacked: $restore / $review" }
            check(kotlin.math.abs(restore.width - review.width) <= 2f) { "Stacked actions not full width" }
        } else {
            check(restore.right <= review.left) { "Default text actions not side by side: $restore / $review" }
        }
        node("restore_photo_${ids.first()}").performClick()
        node("banner_undo_button")
        ui.waitForIdle()
        val undo = node("bottom_feedback_snackbar").fetchSemanticsNode().boundsInRoot
        val dock = node("vault_action_dock").fetchSemanticsNode().boundsInRoot
        check(undo.bottom <= dock.top) { "Undo feedback overlaps action dock: $undo / $dock" }
        shot("02-vault-undo-clear")
        node("banner_undo_button").performClick()
        node("restore_photo_${ids.first()}")
        assertEquals(2, runBlocking { dao.getPhotosByIds(ids).count { it.photoStatus == PhotoStatus.TRASHED } })
        shot("03-vault-undo-restored-selection")
    }

    @Test fun reviewRulesSheetUsesCurrentTheme() {
        openDemo()
        node("yearbook_card_2026").performClick()
        node("annual_memory_review_button").performClick()
        node("memory_review_settings_button").performClick()
        node("memory_review_exclusion_panel")
        node("memory_review_exclude_videos")
        shot("04-review-exclusion-sheet")
        node("memory_review_exclude_videos").performClick()
        shot("05-review-exclusion-video-selected")
    }

    @Test fun coverSequenceHintHasItsOwnLine() {
        openDemo()
        node("customize_cover_button_2026").performClick()
        node("yearbook_cover_studio_sheet")
        ui.waitUntil(timeoutMillis = 25_000) {
            ui.onAllNodesWithTag("cover_smart_sequence_hint").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithTag("cover_smart_sequence_hint").performScrollTo().assertIsDisplayed()
        val title = node("cover_smart_sequence_title").fetchSemanticsNode().boundsInRoot
        val hint = node("cover_smart_sequence_hint").fetchSemanticsNode().boundsInRoot
        check(hint.top >= title.bottom && kotlin.math.abs(hint.left - title.left) <= 2f) {
            "Expected left-aligned hint below header: $title / $hint"
        }
        shot("06-cover-suggestion-header")
        node("cover_smart_sequence_hint").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { readLayout ->
            val result = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            check(readLayout(result))
            val layout = result.single()
            check(layout.lineCount == 1 && !layout.isLineEllipsized(0) &&
                layout.getLineEnd(0, visibleEnd = true) == layout.layoutInput.text.length
            ) { "Hint incomplete: ${layout.lineCount} lines, ${layout.size}, ${layout.layoutInput.text}" }
        }
    }

    private fun openDemo() {
        val args = InstrumentationRegistry.getArguments()
        node("onboarding_demo_button")
        ui.runOnIdle {
            val config = ui.activity.resources.configuration
            assertEquals(args.getString("expectedFontScale")!!.toFloat(), config.fontScale, 0.01f)
            val isDark = config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            assertEquals(args.getString("expectedNight") == "yes", isDark)
        }
        node("onboarding_demo_button").performClick()
        node("yearbook_card_2026")
    }

    private fun node(tag: String): SemanticsNodeInteraction {
        ui.waitUntil(timeoutMillis = 25_000) { ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        return ui.onNodeWithTag(tag).assertIsDisplayed()
    }

    private fun shot(stem: String) {
        repeat(4) {
            ui.waitForIdle()
            SystemClock.sleep(350)
            val first = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
            try {
                SystemClock.sleep(200)
                val second = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
                try {
                    check(second.width == 1080 && second.height == 2340)
                    if (first.sameAs(second)) {
                        File(results, "$stem.png").outputStream().use {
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
