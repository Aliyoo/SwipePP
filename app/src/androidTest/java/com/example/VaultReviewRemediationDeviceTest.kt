package com.example

import android.graphics.Bitmap
import android.os.SystemClock
import android.os.ParcelFileDescriptor
import android.provider.MediaStore.MediaColumns
import android.content.res.Configuration
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.FlipYearDatabase
import com.example.data.PhotoStatus
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Only bundled samples and explicitly seeded disposable media are touched. */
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

    @Test fun vaultDeviceScopeDoesNotSqueezeActionTitle() {
        val args = InstrumentationRegistry.getArguments()
        fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand(command)
        ).use { it.readBytes().decodeToString() }
        org.junit.Assume.assumeTrue(
            args.getString("disposableAuditEmulator") == "true" &&
                (shell("getprop ro.kernel.qemu").trim() == "1" || shell("getprop ro.boot.qemu").trim() == "1")
        )
        verifyAppearance()
        val resolver = context.contentResolver
        val uri = requireNotNull(resolver.insert(
            android.provider.MediaStore.Images.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY),
            android.content.ContentValues().apply {
                put(MediaColumns.DISPLAY_NAME, "SwipePP-QA-${java.util.UUID.randomUUID()}.jpg")
                put(MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaColumns.RELATIVE_PATH, "Pictures/SwipePPAudit/")
                put(MediaColumns.IS_PENDING, 1)
            }
        ))
        val dao = FlipYearDatabase.getInstance(context).flipYearDao()
        try {
            val bmp = Bitmap.createBitmap(480, 320, Bitmap.Config.ARGB_8888)
            try {
                bmp.eraseColor(android.graphics.Color.rgb(114, 36, 40))
                requireNotNull(resolver.openOutputStream(uri)).use { check(bmp.compress(Bitmap.CompressFormat.JPEG, 93, it)) }
            } finally { bmp.recycle() }
            assertEquals(1, resolver.update(uri, android.content.ContentValues().apply { put(MediaColumns.IS_PENDING, 0) }, null, null))
            node("onboarding_grant_media_button").performClick()
            fun allowButton(): android.view.accessibility.AccessibilityNodeInfo? {
                val root = instrumentation.uiAutomation.rootInActiveWindow ?: return null
                if (root.packageName?.toString()?.contains("permissioncontroller") != true) return null
                fun visit(n: android.view.accessibility.AccessibilityNodeInfo): android.view.accessibility.AccessibilityNodeInfo? {
                    if (n.isVisibleToUser && n.isEnabled &&
                        (n.viewIdResourceName?.substringAfterLast('/') == "permission_allow_all_button" ||
                            n.text?.toString() == "Allow all")) return n
                    for (i in 0 until n.childCount) n.getChild(i)?.let { visit(it) }?.let { return it }
                    return null
                }
                return visit(root)
            }
            ui.waitUntil(20_000) { allowButton() != null }
            val target = checkNotNull(allowButton())
            val bounds = android.graphics.Rect().also(target::getBoundsInScreen)
            shell("input tap ${bounds.centerX()} ${bounds.centerY()}")
            // The system dialog can briefly leave no resumed Compose root.
            ui.waitUntil(25_000) {
                runCatching {
                    ui.onAllNodesWithTag("bookshelf_brand_title", useUnmergedTree = true)
                        .fetchSemanticsNodes().isNotEmpty()
                }.getOrDefault(false)
            }
            fun indexed() = runBlocking {
                dao.observeAllActivePhotos().first().firstOrNull {
                    !it.isSample && it.contentUri?.substringAfterLast('/') == uri.lastPathSegment
                }
            }
            ui.waitUntil(25_000) { indexed() != null }
            val id = checkNotNull(indexed()).id
            runBlocking { dao.updatePhotosStatus(listOf(id), PhotoStatus.TRASHED.name, System.currentTimeMillis()) }
            node("nav_tab_vault").performClick()
            val restore = node("restore_photo_$id").fetchSemanticsNode()
            check(restore.size.width >= (48 * context.resources.displayMetrics.density).toInt())
            nodeUnmerged("vault_restore_icon_$id")
            node("vault_purge_button")
            shot("11-vault-full-action-title")
            val title = nodeUnmerged("vault_review_action_title")
            val scope = nodeUnmerged("vault_review_action_scope")
            verifyText(title, oneLine = true)
            verifyText(scope)
            check(title.fetchSemanticsNode().boundsInRoot.bottom <= scope.fetchSemanticsNode().boundsInRoot.top)
            val restoreDock = node("vault_restore_all_button").fetchSemanticsNode().boundsInRoot
            val reviewDock = node("vault_purge_button").fetchSemanticsNode().boundsInRoot
            check(restoreDock.right <= reviewDock.left || restoreDock.bottom <= reviewDock.top)
            node("vault_purge_button").performClick()
            node("vault_purge_confirmation_sheet")
            node("vault_purge_sheet_cancel").performClick()
            node("restore_photo_$id")
            assertEquals(PhotoStatus.TRASHED, runBlocking { dao.getPhotosByIds(listOf(id)).single().photoStatus })
        } finally { resolver.delete(uri, null, null) }
    }

    @Test fun galleryBatchDescriptionsShowCompleteText() {
        openDemo()
        node("nav_tab_gallery").performClick()
        node("gallery_tools_button").performClick()
        node("gallery_enter_multiselect_button").performClick()
        node("gallery_selection_toggle_all").performClick()
        node("bulk_more_button").performClick()
        node("gallery_more_actions_sheet")
        ui.waitForIdle()
        shot("12-gallery-full-batch-descriptions")
        for (text in listOf(
            "另存压缩新图，原图安全暂存回收站",
            "按同日足迹推断或手动搜索地点补全定位",
            "归类到自定义相册或重新指定年度月份"
        )) {
            val description = ui.onNodeWithText(text, useUnmergedTree = true)
            description.assertIsDisplayed()
            verifyText(description)
        }
        node("bulk_move_button").performClick()
        node("bulk_move_sheet")
    }

    private fun nodeUnmerged(tag: String): SemanticsNodeInteraction =
        ui.onNodeWithTag(tag, useUnmergedTree = true).assertIsDisplayed()

    private fun verifyText(interaction: SemanticsNodeInteraction, oneLine: Boolean = false) {
        interaction.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { readLayout ->
            val result = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            check(readLayout(result))
            val layout = result.single()
            val last = layout.lineCount - 1
            check(last >= 0)
            val end = layout.getLineEnd(last)
            val ellipsized = (0..last).any(layout::isLineEllipsized)
            // Centered paragraphs may retain a horizontal origin from their
            // original constraints even when the text node measures narrower.
            // Test the line span, not that absolute origin, with 1px rounding tolerance.
            val fits = (0..last).all { line ->
                val width = layout.getLineRight(line) - layout.getLineLeft(line)
                width in 0f..(layout.size.width + 1f) &&
                    layout.getLineBottom(line) <= layout.size.height + 1f
            }
            check((!oneLine || last == 0) && !ellipsized && fits &&
                end == layout.layoutInput.text.length
            ) {
                "Text incomplete: ${layout.lineCount} lines, size=${layout.size}, " +
                    "end=$end/${layout.layoutInput.text.length}, fits=$fits, ellipsized=$ellipsized, " +
                    "last bounds=${layout.getLineLeft(last)}/${layout.getLineRight(last)}/${layout.getLineBottom(last)}: " +
                    layout.layoutInput.text
            }
        }
    }

    private fun verifyAppearance() {
        val args = InstrumentationRegistry.getArguments()
        ui.runOnIdle {
            val config = ui.activity.resources.configuration
            assertEquals(args.getString("expectedFontScale")!!.toFloat(), config.fontScale, 0.01f)
            val isDark = config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            assertEquals(args.getString("expectedNight") == "yes", isDark)
        }
    }

    private fun openDemo() {
        node("onboarding_demo_button")
        verifyAppearance()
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
