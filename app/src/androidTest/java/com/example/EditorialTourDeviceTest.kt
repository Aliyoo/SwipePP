package com.example

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 画报版交互重构的真机走查：从首次启动的演示档案出发，走一遍年鉴（刊期封面、目录、月特写、捏合退回）、
 * 印样和暗房工具、审稿台（点开、长按、双击珍藏、撤销、上滑移出、下滑留下）、山河图和撤稿，每一站截一张图。
 *
 * 只用应用自带的演示样本，不读写系统相册。每一站单独记结果，一站失败不拦后面的站，
 * 最后一起报告；结果写在 files/editorial-tour/results.txt，截图在同一目录。
 */
@RunWith(AndroidJUnit4::class)
class EditorialTourDeviceTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val outDir by lazy { File(context.filesDir, "editorial-tour").apply { deleteRecursively(); mkdirs() } }
    private val results = mutableListOf<String>()

    @Test fun walkThroughTheEditorialRedesign() {
        outDir
        step("01-issue-shelf") {
            node("onboarding_demo_button").performClick()
            node("yearbook_card_2026")
            node("issue_number_label")
            ui.waitUntil(15_000) { !exists("bottom_feedback_snackbar") }
        }
        step("02-issue-contents") {
            node("yearbook_card_2026").performClick()
            node("issue_contents_cover")
            node("flipbook_back_button")
            node("flipbook_yearbook_header")
            // 共享元素过渡结束、书架那一页离开之后再截图。
            ui.waitUntil(10_000) { !exists("yearbook_card_2026") }
            settle()
        }
        step("03-contents-list") {
            node("issue_contents").performScrollToNode(hasTestTag("issue_month_10"))
            node("issue_month_10")
            // 读到页脚，再往回推一点：细报头从顶上落下，带返回钮。
            repeat(2) {
                node("issue_contents").performTouchInput { swipeUp(startY = bottom * 0.85f, endY = bottom * 0.2f, durationMillis = 260L) }
                ui.waitForIdle()
            }
            node("issue_contents").performTouchInput { swipeDown(startY = centerY - 120f, endY = centerY + 60f, durationMillis = 400L) }
            ui.waitUntil(5_000) { exists("quick_return_masthead") }
            node("quick_return_back")
            settle()
        }
        step("04-month-feature") {
            node("issue_contents").performScrollToNode(hasTestTag("issue_month_10"))
            node("issue_month_10").performClick()
            node("month_feature")
            node("feature_opener")
            node("feature_cleanup_seal")
            node("feature_running_head")
            val plate = SemanticsMatcher("feature plate") {
                it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("feature_photo_") == true
            }
            node("month_feature").performScrollToNode(plate)
            ui.waitUntil(10_000) { ui.onAllNodes(plate).fetchSemanticsNodes().isNotEmpty() }
            ui.onAllNodes(plate)[0].performTouchInput { longClick() }
            node("feature_selection_bar")
            node("feature_selection_keep")
            node("feature_selection_favorite")
            node("feature_selection_trash")
            settle()
            node("feature_selection_cancel").performSemanticsAction(SemanticsActions.OnClick)
            ui.waitUntil(5_000) { !exists("feature_selection_bar") }
            ui.waitUntil(10_000) { !exists("issue_contents") }
            settle()
        }
        step("05-pinch-back-to-contents") {
            node("month_feature").performTouchInput {
                pinch(
                    start0 = center - Offset(width * 0.32f, 0f), end0 = center - Offset(width * 0.06f, 0f),
                    start1 = center + Offset(width * 0.32f, 0f), end1 = center + Offset(width * 0.06f, 0f),
                    durationMillis = 420L
                )
            }
            node("issue_contents")
            ui.waitUntil(8_000) { !exists("month_feature") }
        }
        step("06-contact-sheet") {
            // 目录已滚过刊头，返回钮不在屏上；用系统返回回到年鉴。
            Espresso.pressBack()
            node("yearbook_card_2026")
            node("nav_tab_gallery").performClick()
            node("contact_sheet_kicker")
            node("contact_sheet_meta")
            node("contact_sheet")
            node("gallery_tools_button")
            settle()
        }
        step("07-darkroom-tools") {
            ui.onNodeWithTag("contact_sheet").performScrollToNode(hasTestTag("darkroom_tools"))
            node("darkroom_trash")
            node("darkroom_similar")
        }
        step("08-review-desk", shotAfter = true) {
            runCatching { ui.onNodeWithTag("contact_sheet").performScrollToIndex(0) }
            node("gallery_tools_button").performClick()
            node("gallery_swipe_clean_button").performClick()
            node("cleanup_scope_review_drawer")
            enabled("cleanup_scope_review_confirm").performScrollTo().performClick()
            node("cleaner_header_title")
            node("cleaner_desk_kicker")
            node("cleaner_tick_ruler")
            node("cleaner_gesture_hint")
            node("cleaner_back_button")
            check(!exists("arc_time_scale_scrubber")) { "时间刻度尺还在" }
            settle()
        }
        step("09-long-press-more") {
            focusedCard().performTouchInput { longClick() }
            node("cleaner_more_sheet")
        }
        step("10-tap-expands-in-place") {
            Espresso.pressBack()
            ui.waitUntil(10_000) { !exists("cleaner_more_sheet") }
            settle()
            focusedCard().performTouchInput { click() }
            // 单张原地展开；连拍会打开逐帧面板，两者都不是全屏查看器。
            val burstSheet = SemanticsMatcher("burst sheet") {
                it.config.getOrNull(SemanticsProperties.TestTag)?.endsWith("_inspect_selected_button") == true
            }
            ui.waitUntil(10_000) {
                exists("cleaner_inplace_view") || ui.onAllNodes(burstSheet).fetchSemanticsNodes().isNotEmpty()
            }
            check(!exists("photo_detail_lightbox")) { "单击打开了全屏查看器" }
        }
        step("11-double-tap-treasure") {
            if (exists("cleaner_inplace_collapse")) node("cleaner_inplace_collapse").performClick() else Espresso.pressBack()
            ui.waitUntil(10_000) { !exists("cleaner_inplace_view") }
            settle()
            focusedCard().performTouchInput { doubleClick() }
            node("cleaner_undo_chip")
            node("cleaner_undo_button")
        }
        step("12-undo-from-chip") {
            node("cleaner_undo_button").performClick()
            ui.waitUntil(10_000) { !exists("cleaner_undo_chip") }
            // 小条已经交代了撤销，系统提示不应再弹一条。
            Thread.sleep(1_500)
            ui.waitForIdle()
            check(ui.onAllNodes(hasText("已撤回", substring = true), useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()) { "撤销后又弹出了一条系统提示" }
            settle()
            focusedCard()
        }
        step("13-swipe-up-removes") {
            focusedCard().performTouchInput {
                swipe(center, center - Offset(0f, height * 0.75f), durationMillis = 320L)
            }
            node("cleaner_undo_chip")
        }
        step("14-swipe-down-keeps") {
            ui.waitUntil(8_000) { !exists("cleaner_undo_chip") }
            settle()
            focusedCard().performTouchInput {
                swipe(center, center + Offset(0f, height * 0.75f), durationMillis = 320L)
            }
            node("cleaner_undo_chip")
        }
        step("15-seal-orbs") {
            ui.waitUntil(8_000) { !exists("cleaner_undo_chip") }
            // 过了撤销窗口，撤销浮层完全离场，不再留常驻圆钮压住照片。
            check(!exists("cleaner_undo_quiet")) { "撤销窗口后仍留有常驻撤销钮" }
            check(!exists("cleaner_undo_button")) { "撤销窗口后仍可点击撤销" }
            settle()
            check(exists("arc_trash_button") || exists("trash_burst_button")) { "缺少移出印钮" }
            check(exists("arc_favorite_button") || exists("favorite_burst_button")) { "缺少珍藏印钮" }
        }
        step("16-atlas") {
            node("cleaner_back_button").performClick()
            node("nav_tab_map").performClick()
            node("footprint_compact_toolbar")
            ui.waitUntil(15_000) { exists("map_stats_pill") }
            settle()
        }
        step("17-outtakes") {
            node("nav_tab_gallery").performClick()
            ui.onNodeWithTag("contact_sheet").performScrollToNode(hasTestTag("darkroom_tools"))
            node("darkroom_trash").performClick()
            node("vault_title")
            node("vault_back_button")
            val row = SemanticsMatcher("outtake row") {
                it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("vault_row_") == true
            }
            ui.waitUntil(10_000) { ui.onAllNodes(row).fetchSemanticsNodes().isNotEmpty() }
        }

        File(outDir, "results.txt").writeText(results.joinToString("\n") + "\n")
        val failed = results.filter { it.startsWith("FAIL") }
        check(failed.isEmpty()) { "走查有 ${failed.size} 站失败：\n" + failed.joinToString("\n") }
    }

    /** 每一站：做完动作后截图；失败只记下原因并截一张诊断图，继续下一站。 */
    private fun step(name: String, shotAfter: Boolean = true, body: () -> Unit) {
        try {
            body()
            if (shotAfter) shot(name)
            results += "PASS $name"
        } catch (t: Throwable) {
            Log.e("EditorialTour", "step $name failed", t)
            results += "FAIL $name ${t.javaClass.simpleName}: ${t.message?.lineSequence()?.firstOrNull().orEmpty()}"
            runCatching { shot("$name-failed") }
        }
    }

    private fun exists(tag: String) = ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun node(tag: String): SemanticsNodeInteraction {
        ui.waitUntil(25_000) { exists(tag) }
        return ui.onNodeWithTag(tag).assertIsDisplayed()
    }

    private fun enabled(tag: String): SemanticsNodeInteraction {
        ui.waitUntil(20_000) { ui.onAllNodes(hasTestTag(tag) and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        return ui.onNodeWithTag(tag)
    }

    private fun settle() {
        ui.waitForIdle()
        SystemClock.sleep(600)
    }

    /** 当前待整理的卡：卡片标签以 arc_card_ 开头，取水平方向最靠屏幕中线的那一张。 */
    private fun focusedCard(): SemanticsNodeInteraction {
        val isCard = SemanticsMatcher("arc card") {
            it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("arc_card_") == true
        }
        var tag: String? = null
        ui.waitUntil(20_000) {
            val nodes = ui.onAllNodes(isCard).fetchSemanticsNodes()
            if (nodes.isEmpty()) return@waitUntil false
            val mid = ui.onNodeWithTag("arc_timeline_pager").fetchSemanticsNode().boundsInRoot.center.x
            tag = nodes.minByOrNull { kotlin.math.abs(it.boundsInRoot.center.x - mid) }
                ?.config?.getOrNull(SemanticsProperties.TestTag)
            tag != null
        }
        return ui.onNodeWithTag(requireNotNull(tag))
    }


    private fun shot(stem: String) {
        repeat(5) {
            ui.waitForIdle()
            SystemClock.sleep(350)
            val first = instrumentation.uiAutomation.takeScreenshot() ?: return@repeat
            try {
                SystemClock.sleep(250)
                val second = instrumentation.uiAutomation.takeScreenshot() ?: return@repeat
                try {
                    if (first.sameAs(second) || it == 4) {
                        File(outDir, "$stem.png").outputStream().use { out ->
                            check(second.compress(Bitmap.CompressFormat.PNG, 100, out))
                        }
                        return
                    }
                } finally { second.recycle() }
            } finally { first.recycle() }
        }
    }
}
