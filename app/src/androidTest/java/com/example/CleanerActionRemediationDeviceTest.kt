package com.example

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.FlipYearDatabase
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Physical Android input without installing a Compose test frame clock or dispatcher. */
@RunWith(AndroidJUnit4::class)
class CleanerActionRemediationDeviceTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = inst.targetContext
    private val dao get() = FlipYearDatabase.getInstance(context).flipYearDao()
    private val dir get() = File(context.filesDir, "vault-review-validation").apply { mkdirs() }

    @Test fun cleanerActionsFitWithoutSplitting() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val font = InstrumentationRegistry.getArguments().getString("expectedFontScale")!!.toFloat()
                assertEquals(font, activity.resources.configuration.fontScale, 0.01f)
                val dark = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
                assertEquals(InstrumentationRegistry.getArguments().getString("expectedNight") == "yes", dark)
            }
            tap(context.getString(R.string.action_load_demo_first))
            // 页签改名为「全部」后，页面上还有同名的筛选项；底部导航里那一个才是页签，取最靠下的。
            val galleryTab = context.getString(R.string.nav_gallery)
            touch(await("$galleryTab tab") {
                nodes().filter { galleryTab in it.labels }.maxByOrNull { it.bounds.top }?.takeIf { it.bounds.top > 1800 }?.bounds
            })
            tap(context.getString(R.string.timeline_filter_label))
            tap("2026年")
            tap("京都 · 祇园", prefix = true)
            tap("应用筛选", prefix = true)
            tap(context.getString(R.string.gallery_tools))
            tap(context.getString(R.string.gallery_cleanup_current), prefix = true)
            tap(context.getString(R.string.gallery_cleanup_start_scope), prefix = true)
            val session = await("saved scoped session") { runBlocking { dao.getActiveCleanupSession() } }
            val cards = await("at least two queued cards") {
                runBlocking { dao.getCleanupSessionCards(session.sessionId) }.takeIf { it.count { p -> !p.processed } >= 2 }
            }
            val expected = runBlocking { dao.getPhotosForMonth(2026, 10) }
                .filter { it.isSample && it.locationName == "京都 · 祇园" }.map { it.id }.toSet()
            assertEquals(expected, session.customPhotoIds)
            val keep = bottomAction("arc_keep_button")
            val treasure = bottomAction("arc_favorite_button")
            val trash = bottomAction("arc_trash_button")
            shot("07-cleaner-actions")
            val font = InstrumentationRegistry.getArguments().getString("expectedFontScale")!!.toFloat()
            // 审稿台三枚印一行排开：移出 · 留下（主印最大）· 珍藏；字号放大也不换行。
            check(trash.right <= keep.left && keep.right <= treasure.left) {
                "Seals should sit in one row: ${trash} / ${keep} / ${treasure}"
            }
            check(kotlin.math.abs(keep.centerY() - treasure.centerY()) <= 2 && kotlin.math.abs(keep.centerY() - trash.centerY()) <= 2)
            check(keep.width() > treasure.width() && keep.width() > trash.width())
            if (font >= 1.25f) check(trash.width() >= 48)
            touch(keep)
            val remaining = await("keep persists one decision") {
                runBlocking { dao.getCleanupSessionCards(session.sessionId) }
                    .takeIf { queued -> queued.count { it.decisionRecorded } == 1 }
                    ?.count { !it.processed }
            }
            assertEquals(cards.count { !it.processed } - 1, remaining)
        }
    }

    private fun bottomAction(tag: String): Rect = await("bottom action: $tag") {
        nodes().singleOrNull { it.resource?.substringAfterLast('/') == tag }?.bounds
    }.also { check(it.top > 1200 && it.height() in 100..420) { "Invalid $tag bounds: $it" } }

    private data class Target(val labels: List<String>, val resource: String?, val bounds: Rect)
    private fun nodes(): List<Target> {
        val result = mutableListOf<Target>()
        fun collect(current: AccessibilityNodeInfo) {
            for (i in 0 until current.childCount) current.getChild(i)?.let(::collect)
            if (current.isVisibleToUser && current.isEnabled) {
                val b = Rect().also(current::getBoundsInScreen)
                if (!b.isEmpty) result += Target((listOfNotNull(current.text?.toString(), current.contentDescription?.toString()) + current.actionList.mapNotNull { it.label?.toString() })
                    .map { it.replace(Regex("\\s+"), " ").trim() }, current.viewIdResourceName, b)
            }
        }
        inst.uiAutomation.rootInActiveWindow?.let(::collect)
        return result
    }
    private fun find(label: String, prefix: Boolean = false) = nodes().firstOrNull { n ->
        n.labels.any { if (prefix) it.startsWith(label) else it == label }
    }
    private fun tap(label: String, prefix: Boolean = false) = touch(await(label) { find(label, prefix) }.bounds)
    private fun touch(rect: Rect) = shell("input tap ${rect.centerX()} ${rect.centerY()}")
    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(inst.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
        SystemClock.sleep(450)
    }
    private fun <T : Any> await(label: String, block: () -> T?): T {
        val deadline = SystemClock.elapsedRealtime() + 20_000
        while (SystemClock.elapsedRealtime() < deadline) {
            block()?.let { return it }
            SystemClock.sleep(200)
        }
        error("Not found: $label; visible=" + nodes().filter { it.bounds.top > 1000 }.joinToString { "${it.resource} ${it.labels} ${it.bounds}" }.take(3000))
    }
    private fun shot(stem: String) {
        repeat(5) {
            val a = requireNotNull(inst.uiAutomation.takeScreenshot())
            SystemClock.sleep(300)
            val b = requireNotNull(inst.uiAutomation.takeScreenshot())
            try {
                check(b.width == 1080 && b.height == 2340)
                if (a.sameAs(b)) {
                    File(dir, "$stem.png").outputStream().use { check(b.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                    return
                }
            } finally { a.recycle(); b.recycle() }
            SystemClock.sleep(250)
        }
        error("No stable frame: $stem")
    }
}
