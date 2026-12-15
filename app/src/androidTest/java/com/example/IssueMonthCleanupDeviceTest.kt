package com.example

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.performScrollToNode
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
import androidx.compose.ui.test.swipe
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
class IssueMonthCleanupDeviceTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val dao get() = FlipYearDatabase.getInstance(context).flipYearDao()

    /** 月特写里点照片只是阅读：打开查看器，不开整理会话；下拉关掉回到特写。 */
    @Test fun tappingAFeaturePhotoOpensReaderWithoutStartingCleanup() {
        seedOctober(allReviewed = false)
        openOctober()
        node("feature_opener").performTouchInput { click() }
        node("photo_detail_lightbox")
        assertEquals(null, runBlocking { dao.getActiveCleanupSession() })
        shot("30-feature-photo-reader")
        node("lightbox_pager").performTouchInput {
            swipe(center, center + Offset(0f, height * 0.34f), durationMillis = 620L)
        }
        ui.waitUntil(15_000) { ui.onAllNodesWithTag("photo_detail_lightbox").fetchSemanticsNodes().isEmpty() }
        node("month_feature")
    }

    /** 特写页眉的朱红「整理」章：整月待整理的照片全部进审稿台，不按日期筛。 */
    @Test fun featureSealStartsUnfilteredMonthCleanup() {
        seedOctober(allReviewed = false)
        openOctober()
        node("feature_cleanup_seal").performTouchInput { click() }
        checkDate(25, 1, 4)
        val session = requireNotNull(runBlocking { dao.getActiveCleanupSession() })
        assertEquals(2026, session.year)
        assertEquals(10, session.month)
        assertEquals(null, session.day)
        assertEquals(false, session.includeReviewed)
        assertEquals(4, runBlocking { dao.getCleanupSessionCards(session.sessionId) }.size)
        node("cleaner_desk_kicker")
        node("cleaner_tick_ruler")
        shot("31-feature-month-cleanup")
    }

    /** 已整理完的月份，点照片同样只是阅读，不弹整理范围。 */
    @Test fun reviewedMonthPhotoOpensWithoutStartingCleanup() {
        seedOctober(allReviewed = true)
        openOctober()
        node("feature_opener").performClick()
        node("photo_detail_lightbox")
        ui.onNodeWithTag("cleanup_scope_review_drawer").assertDoesNotExist()
        ui.onNodeWithTag("cleaner_header_title").assertDoesNotExist()
        assertEquals(null, runBlocking { dao.getActiveCleanupSession() })
        shot("32-reviewed-month-reader")
    }

    /** 双指捏合：特写退回目录，目录再捏回年鉴。 */
    @Test fun pinchClosesFeatureThenContents() {
        seedOctober(allReviewed = false)
        openOctober()
        fun pinchIn(tag: String) = node(tag).performTouchInput {
            val c = center
            pinch(
                start0 = c - Offset(width * 0.32f, 0f), end0 = c - Offset(width * 0.06f, 0f),
                start1 = c + Offset(width * 0.32f, 0f), end1 = c + Offset(width * 0.06f, 0f),
                durationMillis = 420L
            )
        }
        pinchIn("month_feature")
        node("issue_contents")
        shot("33-pinch-back-to-contents")
        pinchIn("issue_contents")
        node("yearbook_card_2026")
        assertEquals(null, runBlocking { dao.getActiveCleanupSession() })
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
        node("month_feature")
        Espresso.pressBack()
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
        // 审稿台下方只剩一行手势说明，说明本身不可拖动、不会决断。
        node("cleaner_gesture_hint")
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
        node("issue_contents").performScrollToNode(hasTestTag("issue_month_10"))
        node("issue_month_10").performClick()
        node("month_feature")
        node("feature_opener")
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
            Log.e("IssueMonthAcceptance", "Expected $wanted; actual $actual", failure)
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
        val dir = File(context.filesDir, "issue-month-validation").apply { mkdirs() }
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
