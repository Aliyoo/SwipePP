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
            tap(context.getString(R.string.nav_gallery))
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
            val keep = bottomAction(R.string.action_keep)
            val treasure = bottomAction(R.string.action_add_treasure)
            val trash = bottomAction(R.string.action_trash)
            val font = InstrumentationRegistry.getArguments().getString("expectedFontScale")!!.toFloat()
            check(keep.right <= treasure.left && kotlin.math.abs(keep.centerY() - treasure.centerY()) <= 2)
            if (font >= 1.25f) {
                check(trash.top >= maxOf(keep.bottom, treasure.bottom)) {
                    "Trash should be on its own row: ${keep} / ${treasure} / ${trash}"
                }
                check(trash.width() >= keep.width() + treasure.width() - 2)
            } else {
                check(treasure.right <= trash.left && kotlin.math.abs(keep.centerY() - trash.centerY()) <= 2)
            }
            shot("07-cleaner-actions")
            touch(keep)
            val remaining = await("keep persists one decision") {
                runBlocking { dao.getCleanupSessionCards(session.sessionId) }
                    .takeIf { queued -> queued.count { it.decisionRecorded } == 1 }
                    ?.count { !it.processed }
            }
            assertEquals(cards.count { !it.processed } - 1, remaining)
        }
    }

    private fun bottomAction(id: Int): Rect {
        val label = context.getString(id)
        return await("bottom action: $label") {
            nodes().filter { n -> n.clickable && label in n.labels &&
                n.bounds.top > 1300 && n.bounds.height() in 75..300
            }.maxByOrNull { it.bounds.width() }?.bounds
        }
    }

    private data class Target(val labels: List<String>, val resource: String?, val bounds: Rect, val clickable: Boolean)
    private fun nodes(): List<Target> {
        val result = mutableListOf<Target>()
        fun collect(current: AccessibilityNodeInfo) {
            for (i in 0 until current.childCount) current.getChild(i)?.let(::collect)
            if (current.isVisibleToUser && current.isEnabled) {
                val b = Rect().also(current::getBoundsInScreen)
                if (!b.isEmpty) result += Target((listOfNotNull(current.text?.toString(), current.contentDescription?.toString()) + current.actionList.mapNotNull { it.label?.toString() })
                    .map { it.replace(Regex("\\s+"), " ").trim() }, current.viewIdResourceName, b, current.isClickable)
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
        error("Not found: $label; visible=" + nodes().flatMap { it.labels }.take(28))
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
