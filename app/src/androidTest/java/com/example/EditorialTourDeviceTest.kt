package com.example

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.test.performScrollTo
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
 * 画报版交互重构的真机走查：从首次启动的演示档案出发，走一遍年鉴、全部、整理台
 * （点开、长按、双击珍藏、撤销、上滑移出、下滑留下）、足迹和最近移出，每一站截一张图。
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
        step("01-yearbook-shelf") {
            node("onboarding_demo_button").performClick()
            node("yearbook_card_2026")
            ui.waitUntil(15_000) { !exists("bottom_feedback_snackbar") }
        }
        step("02-yearbook-header") {
            node("yearbook_card_2026").performClick()
            node("flipbook_yearbook_header")
            node("flipbook_back_button")
            node("annual_treasure_button")
        }
        step("03-gallery") {
            node("flipbook_back_button").performClick()
            node("nav_tab_gallery").performClick()
            node("gallery_swipe_clean_button")
        }
        step("04-gallery-tools") {
            node("gallery_tools_button").performClick()
            node("gallery_tools_drawer")
            node("gallery_tools_vault")
            node("gallery_tools_private")
        }
        step("05-cleaner", shotAfter = true) {
            Espresso.pressBack()
            ui.waitUntil(10_000) { !exists("gallery_tools_drawer") }
            node("gallery_swipe_clean_button").performClick()
            node("cleanup_scope_review_drawer")
            enabled("cleanup_scope_review_confirm").performScrollTo().performClick()
            node("cleaner_header_title")
            node("cleaner_gesture_hint")
            node("cleaner_back_button")
            settle()
        }
        step("06-long-press-more") {
            focusedCard().performTouchInput { longClick() }
            node("cleaner_more_sheet")
        }
        step("07-tap-expands-in-place") {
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
        step("08-double-tap-treasure") {
            if (exists("cleaner_inplace_collapse")) node("cleaner_inplace_collapse").performClick() else Espresso.pressBack()
            ui.waitUntil(10_000) { !exists("cleaner_inplace_view") }
            settle()
            focusedCard().performTouchInput { doubleClick() }
            node("cleaner_undo_chip")
            node("cleaner_undo_button")
        }
        step("09-undo-from-chip") {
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
        step("10-swipe-up-removes") {
            focusedCard().performTouchInput {
                swipe(center, center - Offset(0f, height * 0.75f), durationMillis = 320L)
            }
            node("cleaner_undo_chip")
        }
        step("11-swipe-down-keeps") {
            ui.waitUntil(8_000) { !exists("cleaner_undo_chip") }
            settle()
            focusedCard().performTouchInput {
                swipe(center, center + Offset(0f, height * 0.75f), durationMillis = 320L)
            }
            node("cleaner_undo_chip")
        }
        step("12-seal-orbs") {
            ui.waitUntil(8_000) { !exists("cleaner_undo_chip") }
            // 过了撤销窗口，小条收成一枚安静的「撤销」，整理台页头不再有撤销印章。
            node("cleaner_undo_quiet")
            settle()
            check(exists("arc_trash_button") || exists("trash_burst_button")) { "缺少移出印钮" }
            check(exists("arc_favorite_button") || exists("favorite_burst_button")) { "缺少珍藏印钮" }
        }
        step("13-footprint") {
            node("cleaner_back_button").performClick()
            node("nav_tab_map").performClick()
            ui.waitUntil(15_000) { exists("map_stats_pill") }
        }
        step("14-recent-removed") {
            node("nav_tab_gallery").performClick()
            node("gallery_tools_button").performClick()
            node("gallery_tools_vault").performClick()
            node("vault_back_button")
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
