package com.example

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.swipeLeft
import androidx.test.espresso.Espresso
import com.example.data.SimilarityGroupEntity
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.FlipYearDatabase
import com.example.data.PhotoStatus
import java.io.File
import java.util.Calendar
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CalendarMonthCleanupDeviceTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val dao get() = FlipYearDatabase.getInstance(context).flipYearDao()

    @Test fun tappingADatePositionsAnUnfilteredMonthAndNoScopeDrawer() {
        seedOctober(allReviewed = false)
        openOctober()
        node("calendar_day_10_12").performTouchInput { click() }
        checkDate(12, 1, 4)
        val session = requireNotNull(runBlocking { dao.getActiveCleanupSession() })
        assertEquals(2026, session.year)
        assertEquals(10, session.month)
        assertEquals(null, session.day)
        assertEquals(false, session.includeReviewed)
        val originalOrder = runBlocking { dao.getCleanupSessionCards(session.sessionId) }.map { it.cardKey }
        assertEquals(4, originalOrder.size)
        val expectedIds = runBlocking { dao.getPhotosForMonth(2026, 10) }
            .filter { it.isSample && it.photoStatus == PhotoStatus.UNREVIEWED }
            .sortedByDescending { it.day }
        val start = expectedIds.indexOfFirst { it.day == 12 }
        assertEquals(
            (expectedIds.drop(start) + expectedIds.take(start)).map { "single_${it.id}" },
            originalOrder
        )
        shot("30-day-anchor-full-month")

        node("arc_keep_button").performClick()
        ui.waitUntil(15_000) { runBlocking { dao.getCleanupSessionCards(session.sessionId).count { it.processed } } == 1 }
        checkDate(3, 1, 3)
        node("cleaner_back_button").performClick()

        // The explicit month button and the calendar day share the same saved round.
        val monthButton = node("clean_month_button_10")
        ui.onNodeWithTag("cleanup_resume_hint").assertDoesNotExist()
        monthButton.performTouchInput { click() }
        checkDate(3, 1, 3)
        assertEquals(session.sessionId, runBlocking { dao.getActiveCleanupSession()?.sessionId })
        node("cleaner_back_button").performClick()

        // The 18th has already been reviewed. Keep the same pending scope and
        // start at the closest pending day, the 21st, rather than opening a new round.
        node("calendar_day_10_18").performTouchInput { click() }
        checkDate(21, 1, 3)
        assertEquals(session.sessionId, runBlocking { dao.getActiveCleanupSession()?.sessionId })
        assertEquals(originalOrder, runBlocking { dao.getCleanupSessionCards(session.sessionId) }.map { it.cardKey })
        assertEquals(1, runBlocking { dao.getCleanupSessionCards(session.sessionId).count { it.processed } })
        shot("31-same-month-closest-pending")
    }

    @Test fun reviewedMonthDayShowsInlineNoticeWithoutRestarting() {
        seedOctober(allReviewed = true)
        openOctober()
        node("calendar_day_10_18").performClick()
        node("flipbook_month_cleanup_notice")
        ui.onNodeWithTag("cleanup_scope_review_drawer").assertDoesNotExist()
        ui.onNodeWithTag("cleaner_header_title").assertDoesNotExist()
        assertEquals(null, runBlocking { dao.getActiveCleanupSession() })
        shot("32-month-already-finished")
    }

    /** Real MainActivity entry, bundled samples only. The out-of-month representative is deliberate. */
    @Test fun captionReviewReturnsToTheLastPhotoAndRestoresUndoAcrossVisits() {
        seedOctober(allReviewed = false)
        val samples = runBlocking { dao.getPhotosForMonth(2026, 10) }.filter { it.isSample }.sortedBy { it.id }
        val fixture = samples.take(5).mapIndexed { i, p ->
            val month = if (i == 4) 9 else 10
            val day = listOf(25, 12, 11, 10, 30)[i]
            p.copy(day = day, month = month, mediaType = "IMAGE", durationMs = 0L,
                takenAtMillis = Calendar.getInstance().apply { set(2026, month - 1, day, 16, 42, 0) }.timeInMillis,
                status = PhotoStatus.UNREVIEWED.name, burstGroupId = null, isFavorite = false,
                locationName = if (i == 0) null else "京都 · 祇园",
                latitude = if (i == 0) null else 35.0037, longitude = if (i == 0) null else 135.7786)
        }
        val expected = fixture.slice(1..3).map { it.id }.toSet()
        val a = "gallery_single_" + fixture[0].id
        val b = "gallery_single_" + fixture[1].id
        runBlocking {
            dao.insertPhotos(fixture)
            dao.replaceSimilarityIndex(listOf(SimilarityGroupEntity("rain", 1, fixture[4].id,
                fixture.drop(1).joinToString(",") { it.id.toString() }, 4, 100, 1)), emptyList())
        }
        fun exists(tag: String) = ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        fun enabled(tag: String): SemanticsNodeInteraction {
            ui.waitUntil(20_000) { ui.onAllNodes(hasTestTag(tag) and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            return ui.onNodeWithTag(tag)
        }
        fun openReview() {
            node("caption_compare").assertTextContains(context.getString(R.string.caption_similar, 3)).performClick()
            node("gallery_similarity_compare_sheet")
            ui.onNodeWithTag("similarity_open_cleanup_button").performScrollTo().performClick()
            node("cleanup_scope_review_drawer")
            ui.onNode(hasText(context.getString(R.string.caption_review_count, 3, 3))).assertExists()
            ui.onNodeWithTag("gallery_cleanup_scope_drawer").assertDoesNotExist()
        }

        ui.waitUntil(12_000) { !exists("bottom_feedback_snackbar") }
        node("nav_tab_gallery").performClick()
        node(b)
        node(a).performClick()
        node("caption_chapter")
        ui.onNodeWithTag("caption_place").assertDoesNotExist()
        ui.onNodeWithTag("caption_compare").assertDoesNotExist()
        node("lightbox_pager").performTouchInput { swipeLeft() }
        node("caption_place")
        node("caption_compare").assertTextContains(context.getString(R.string.caption_similar, 3))
        ui.onNodeWithTag("lightbox_bottom_dock").assertDoesNotExist()
        ui.onNodeWithTag("lightbox_keep_button").assertDoesNotExist()
        ui.onNodeWithTag("lightbox_favorite_button").assertDoesNotExist()
        ui.onNodeWithTag("lightbox_trash_button").assertDoesNotExist()
        shot("40-caption")
        node("lightbox_reader_actions_button").performClick()
        node("lightbox_reader_actions_drawer")
        node("lightbox_keep_button")
        node("lightbox_favorite_button")
        node("lightbox_trash_button")
        shot("43-reader-actions")
        Espresso.pressBack()
        ui.waitUntil(10_000) { !exists("lightbox_reader_actions_drawer") }
        node("caption_compare")
        check(runBlocking { dao.getPhotosByIds(expected.toList()) }.all { it.photoStatus == PhotoStatus.UNREVIEWED })
        node("lightbox_close_button").performClick()
        ui.waitUntil(15_000) { !exists("photo_detail_lightbox") }
        node(b).performClick()
        node("caption_chapter").performClick()
        node("calendar_day_10_12")
        node("flipbook_back_button").performClick()
        node(b).performClick()
        node("caption_place").performClick()
        node("footprint_location_expand").assertTextContains("京都 · 祇园")
        Espresso.pressBack()
        node(b).performClick()
        openReview()
        shot("41-exact-scope")
        ui.onNodeWithTag("cleanup_scope_review_cancel").performScrollTo().performClick()
        assertEquals(null, runBlocking { dao.getActiveCleanupSession() })
        node(b).performClick()
        openReview()
        enabled("cleanup_scope_review_confirm").performScrollTo().performClick()
        node("cleaner_header_title")
        val session = requireNotNull(runBlocking { dao.getActiveCleanupSession() })
        assertEquals(expected, session.customPhotoIds)
        fun cards() = runBlocking { dao.getCleanupSessionCards(session.sessionId) }
        assertEquals(3, cards().size)
        checkDate(12, 1, 3)
        val dp = context.resources.displayMetrics.density
        node("single_swipe_gesture_pad").performTouchInput {
            down(center)
            moveBy(Offset(0f, -75f * dp))
            moveBy(Offset(0f, -75f * dp))
            moveBy(Offset(0f, 38f * dp))
            up()
        }
        ui.waitForIdle()
        SystemClock.sleep(650)
        assertEquals(0, cards().count { it.processed })
        node("arc_keep_button").performClick()
        ui.waitUntil(15_000) { cards().count { it.processed } == 1 }
        enabled("cleaner_undo_button")
        node("cleaner_back_button").performClick()
        node(b)
        node("nav_tab_bookshelf").performClick()
        repeat(2) { visit ->
            ui.waitUntil(20_000) { exists("continue_cleanup_entry") || exists("continue_cleanup_icon") }
            node(if (exists("continue_cleanup_icon")) "continue_cleanup_icon" else "continue_cleanup_entry").performClick()
            node("cleaner_header_title")
            assertEquals(session.sessionId, runBlocking { dao.getActiveCleanupSession()?.sessionId })
            val undo = enabled("cleaner_undo_button")
            if (visit == 1) {
                undo.performClick()
                ui.waitUntil(20_000) {
                    cards().none { it.processed } && runBlocking { dao.getActiveCleanupSessionActions(session.sessionId) }.isEmpty()
                }
                assertEquals(0, runBlocking { dao.getActiveCleanupSession()?.keptCount })
                check(runBlocking { dao.getPhotosByIds(expected.toList()) }.all { it.photoStatus == PhotoStatus.UNREVIEWED })
                checkDate(12, 1, 3)
                node("arc_keep_button")
                shot("42-restored")
            }
            node("cleaner_back_button").performClick()
        }
        node("nav_tab_gallery").performClick()
        node(b)
    }

    private fun seedOctober(allReviewed: Boolean) {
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
        val originals = runBlocking { dao.getPhotosForMonth(2026, 10) }.filter { it.isSample }.sortedBy { it.id }
        check(originals.size >= 5)
        val days = listOf(3, 12, 18, 21, 25)
        // Bundled samples only: no personal/system media changes.
        runBlocking {
            dao.insertPhotos(originals.mapIndexed { index, photo ->
                val day = days.getOrElse(index) { 27 }
                photo.copy(
                    day = day,
                    takenAtMillis = Calendar.getInstance().apply { set(2026, Calendar.OCTOBER, day, 12, 0, 0) }.timeInMillis,
                    burstGroupId = null,
                    status = if (allReviewed || index == 2 || index >= days.size) PhotoStatus.KEPT.name
                        else PhotoStatus.UNREVIEWED.name
                )
            })
        }
    }

    private fun openOctober() {
        node("yearbook_card_2026").performClick()
        node("month_pill_10").performClick()
        val readyDay = hasTestTag("calendar_day_10_12") and hasClickAction()
        ui.waitUntil(20_000) { ui.onAllNodes(readyDay).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun checkDate(day: Int, index: Int, total: Int) {
        val wanted = context.getString(R.string.cleaner_active_date_progress, 10, day, index, total)
        val pill = hasTestTag("cleaner_active_date_pill") and hasText(wanted)
        try {
            node("cleaner_header_title")
            ui.waitUntil(12_000) { ui.onAllNodes(pill).fetchSemanticsNodes().isNotEmpty() }
        } catch (failure: Throwable) {
            val actual = runCatching {
                ui.onAllNodesWithTag("cleaner_active_date_pill").fetchSemanticsNodes()
                    .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
            }.getOrNull()
            Log.e("CalendarMonthAcceptance", "Expected $wanted; actual $actual", failure)
            runCatching { shot("diagnostic-day-$day") }
            throw failure
        }
        ui.onNodeWithTag("cleanup_scope_review_drawer").assertDoesNotExist()
        ui.onNodeWithTag("cleaner_conflict_drawer").assertDoesNotExist()
        ui.onNodeWithTag("cleaner_day_filter_toggle").assertDoesNotExist()
    }

    private fun node(tag: String): SemanticsNodeInteraction {
        ui.waitUntil(25_000) { ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        return ui.onNodeWithTag(tag).assertIsDisplayed()
    }

    private fun shot(stem: String) {
        val dir = File(context.filesDir, "calendar-month-validation").apply { mkdirs() }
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
