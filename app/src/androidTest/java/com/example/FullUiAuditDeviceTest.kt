package com.example

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.FlipYearDatabase
import com.example.data.LocalMediaScanner
import com.example.data.MediaAccessLevel
import com.example.data.PhotoStatus
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Run each method after a fresh pm clear on a disposable Android 14 AVD. */
@RunWith(AndroidJUnit4::class)
class FullUiAuditDeviceTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val screenshots get() = File(context.filesDir, "full-ui-audit").apply { mkdirs() }

    @Test fun onboardingHomeYearbookAndTreasure() {
        requireFreshDemo(captureOnboarding = true)
        shot("02-home", "bookshelf_brand_title")
        tap("bookshelf_storage_summary")
        shot("03-storage-ledger", "bookshelf_storage_ledger_sheet")
        Espresso.pressBack()
        tap("yearbook_card_2026")
        gone("yearbook_card_2026")
        shot("04-yearbook", "flipbook_yearbook_header", differentFrom = "02-home")
        tap("flipbook_switch_view_button")
        shot("05-yearbook-month-gallery", "flipbook_month_gallery_10")
        tap("annual_treasure_button")
        shot("06-annual-treasure", "annual_treasure_overview")
    }

    @Test fun galleryFiltersCleanerAndSavedQueue() {
        requireFreshDemo()
        tap("nav_tab_gallery")
        shot("11-gallery", "main_gallery_grid")
        tap("timeline_search_filter_button")
        shot("12-gallery-filter", "timeline_filter_sheet")
        scroll("filter_date_preset_2026年").performClick()
        scroll("filter_location_京都 · 祇园").performClick()
        tap("filter_sheet_apply_button")
        tap("gallery_tools_button")
        shot("13-gallery-tools", "gallery_tools_drawer")
        tap("gallery_swipe_clean_button")
        shot("14-cleanup-scope", "gallery_cleanup_scope_drawer")
        tap("gallery_cleanup_confirm_scope")
        shot("15-cleaner", "cleaner_header_title")
        val dao = FlipYearDatabase.getInstance(context).flipYearDao()
        val original = requireNotNull(runBlocking { dao.getActiveCleanupSession() })
        val cardsBefore = runBlocking { dao.getCleanupSessionCards(original.sessionId) }
        check(cardsBefore.count { !it.processed } >= 2)
        val expectedIds = runBlocking { dao.getPhotosForMonth(2026, 10) }
            .filter { it.isSample && it.locationName == "京都 · 祇园" }.map { it.id }.toSet()
        assertEquals(expectedIds, original.customPhotoIds)
        waitAny("arc_keep_button", "keep_all_burst_button").performClick()
        ui.waitUntil(timeoutMillis = 20_000) {
            runBlocking { dao.getCleanupSessionCards(original.sessionId).count { it.decisionRecorded } } == 1
        }
        val afterKeep = runBlocking { dao.getCleanupSessionCards(original.sessionId) }
        assertEquals(cardsBefore.count { !it.processed } - 1, afterKeep.count { !it.processed })
        tap("cleaner_back_button")
        visible("main_gallery_grid")
        gone("cleanup_resume_hint_action")
        visible("gallery_tools_button").performTouchInput { click() }
        shot("16-gallery-resume-row", "gallery_context_resume")
        visible("gallery_context_resume").performTouchInput { click() }
        shot("17-gallery-resumed", "cleaner_header_title")
        val resumed = requireNotNull(runBlocking { dao.getActiveCleanupSession() })
        assertEquals(original.sessionId, resumed.sessionId)
        assertEquals(original.customPhotoIds, resumed.customPhotoIds)
        assertEquals(afterKeep.filterNot { it.processed }.map { it.cardKey },
            runBlocking { dao.getCleanupSessionCards(resumed.sessionId) }.filterNot { it.processed }.map { it.cardKey })
        ui.onNodeWithTag("photo_detail_lightbox").assertDoesNotExist()
    }

    @Test fun annualReviewAndSettings() {
        requireFreshDemo()
        tap("yearbook_card_2026")
        tap("annual_memory_review_button")
        shot("21-annual-memory-review", "memory_review_screen")
        tap("memory_review_settings_button")
        shot("22-review-settings", "memory_review_exclusion_panel")
    }

    @Test fun footprintLocationBookGridAndLightbox() {
        requireFreshDemo()
        tap("nav_tab_map")
        shot("31-footprint-map", "footprint_map_frame")
        tap("map_stats_pill")
        visible("footprint_place_search").performTextInput("祇园")
        visible("footprint_place_search").performImeAction()
        Espresso.closeSoftKeyboard()
        val browse = "footprint_browse_media_京都 · 祇园"
        shot("32-footprint-place-book", browse)
        tap(browse)
        shot("33-footprint-media-grid", "footprint_media_grid")
        val sample = runBlocking {
            FlipYearDatabase.getInstance(context).flipYearDao().getPhotosForMonth(2026, 10)
                .first { it.isSample && it.locationName == "京都 · 祇园" }
        }
        tap("footprint_grid_media_${sample.id}")
        shot("34-footprint-lightbox", "photo_detail_lightbox")
        tap("lightbox_close_button")
        tap("footprint_grid_back")
        shot("35-footprint-restored-query", browse)
    }

    @Test fun trashEmptyThenMultiselectPreviewCancelAndRestore() {
        requireFreshDemo()
        tap("nav_tab_vault")
        shot("41-vault-empty", "vault_empty_organize_button")
        val dao = FlipYearDatabase.getInstance(context).flipYearDao()
        // Seed only existing bundled items, never real or system media.
        val ids = runBlocking {
            dao.getSamplePhotoIds().take(2).also {
                check(it.size == 2)
                dao.updatePhotosStatus(it, PhotoStatus.TRASHED.name, System.currentTimeMillis())
            }
        }
        shot("42-vault-content", "vault_photo_grid")
        val id = ids.first()
        tap("vault_select_$id")
        shot("43-vault-selected", "vault_restore_all_button")
        tap("vault_purge_button")
        shot("44-vault-confirmation", "vault_purge_confirmation_sheet")
        tap("vault_purge_preview_$id")
        shot("45-vault-preview", "photo_detail_lightbox")
        tap("lightbox_close_button")
        shot("46-vault-selection-restored", "vault_purge_confirmation_sheet")
        visible("vault_purge_row_$id")
        tap("vault_purge_sheet_cancel")
        gone("vault_purge_confirmation_sheet")
        assertEquals(2, runBlocking { dao.getPhotosByIds(ids).count { it.photoStatus == PhotoStatus.TRASHED } })
        tap("restore_photo_$id")
        gone("restore_photo_$id")
        shot("47-vault-single-restored", "vault_photo_grid")
    }

    @Test fun settingsPrivacyAndPrivateAlbumLock() {
        requireFreshDemo()
        tap("bookshelf_settings_button")
        shot("51-settings", "app_settings_sheet")
        scroll("privacy_index_inventory")
        shot("52-privacy-index-and-models", "privacy_index_inventory")
        scroll("privacy_open_private_album").performClick()
        shot("53-private-album-lock", "private_album_unlock_button")
        tap("private_album_back_button")
        gone("private_album_unlock_button")
        visible("bookshelf_brand_title")
    }

    private fun requireFreshDemo(captureOnboarding: Boolean = false) {
        val args = InstrumentationRegistry.getArguments()
        ui.waitUntil(timeoutMillis = 20_000) {
            instrumentation.uiAutomation.rootInActiveWindow?.packageName?.toString() == context.packageName &&
                ui.onAllNodesWithTag("onboarding_demo_button").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(MediaAccessLevel.NONE, LocalMediaScanner(context).checkMediaAccess())
        ui.runOnIdle {
            args.getString("expectedFontScale")?.toFloat()?.let {
                assertEquals(it, ui.activity.resources.configuration.fontScale, 0.01f)
            }
            args.getString("expectedNight")?.let { expected ->
                val night = ui.activity.resources.configuration.uiMode and
                    android.content.res.Configuration.UI_MODE_NIGHT_MASK
                assertEquals(expected == "yes", night == android.content.res.Configuration.UI_MODE_NIGHT_YES)
            }
        }
        if (captureOnboarding) shot("01-onboarding", "onboarding_demo_button")
        tap("onboarding_demo_button")
        visible("yearbook_card_2026")
        gone("bottom_feedback_snackbar")
    }

    private fun exists(tag: String): Boolean =
        ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun visible(tag: String): SemanticsNodeInteraction {
        ui.waitUntil(timeoutMillis = 25_000) { exists(tag) }
        return ui.onNodeWithTag(tag).assertIsDisplayed()
    }

    private fun tap(tag: String) = visible(tag).performClick()

    private fun scroll(tag: String): SemanticsNodeInteraction {
        ui.waitUntil(timeoutMillis = 25_000) { exists(tag) }
        return ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
    }

    private fun gone(tag: String) = ui.waitUntil(timeoutMillis = 25_000) { !exists(tag) }

    private fun waitAny(vararg tags: String): SemanticsNodeInteraction {
        ui.waitUntil(timeoutMillis = 25_000) { tags.any { exists(it) } }
        return visible(tags.first { exists(it) })
    }

    private fun shot(name: String, tag: String, differentFrom: String? = null) {
        visible(tag)
        val previous = differentFrom?.let {
            requireNotNull(android.graphics.BitmapFactory.decodeFile(File(screenshots, "$it.png").path))
        }
        try {
            // An assertion on semantics alone does not prove the displayed frame switched.
            repeat(6) {
                ui.waitForIdle()
                instrumentation.waitForIdleSync()
                SystemClock.sleep(550)
                visible(tag)
                val first = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
                try {
                    SystemClock.sleep(300)
                    val second = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
                    try {
                        check(second.width == 1080 && second.height == 2340)
                        if (first.sameAs(second) && (previous == null || !previous.sameAs(second))) {
                            visible(tag)
                            File(screenshots, "$name.png").outputStream().use {
                                check(second.compress(Bitmap.CompressFormat.PNG, 100, it))
                            }
                            println("AUDIT_CAPTURE $name 1080x2340 $tag")
                            return
                        }
                    } finally {
                        second.recycle()
                    }
                } finally {
                    first.recycle()
                }
            }
            error("No stable native frame for $name ($tag)")
        } finally {
            previous?.recycle()
        }
    }
}
