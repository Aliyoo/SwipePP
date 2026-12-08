package com.example

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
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
import com.example.data.SimilarityGroupEntity
import com.example.data.MediaOperationJournalEntity
import com.example.data.MediaOperationStage
import java.io.File
import kotlinx.coroutines.flow.first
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
        try {
            visible("gallery_cleanup_confirm_scope").performTouchInput { click() }
            println("AUDIT_STAGE gallery cleanup physical tap returned")
            gone("gallery_cleanup_scope_drawer")
            println("AUDIT_STAGE gallery cleanup drawer dismissed")
            shot("15-cleaner", "cleaner_header_title")
        } catch (failure: Throwable) {
            android.util.Log.e("NativeUiAudit", "Primary gallery failure before ActivityScenario closes", failure)
            runCatching {
                instrumentation.uiAutomation.takeScreenshot()?.let { diagnostic ->
                    File(screenshots, "15-entry-diagnostic.png").outputStream().use {
                        diagnostic.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                    diagnostic.recycle()
                }
            }
            throw failure
        }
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
        tap("vault_toggle_select_all")
        val unselect = context.getString(R.string.vault_unselect_all)
        ui.onNodeWithText(unselect).assertIsDisplayed()
        tap("vault_toggle_select_all")
        ui.onNodeWithText(context.getString(R.string.vault_select_all)).assertIsDisplayed()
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

    @Test fun mixedVaultSystemTrashCancelThenConfirm() {
        org.junit.Assume.assumeTrue(
            "Only the isolated audit AVD may create and trash these fixtures",
            InstrumentationRegistry.getArguments().getString("disposableAuditEmulator") == "true" &&
                (auditShell("getprop ro.kernel.qemu").trim() == "1" ||
                    auditShell("getprop ro.boot.qemu").trim() == "1")
        )
        val resolver = context.contentResolver
        val images = android.provider.MediaStore.Images.Media.getContentUri(
            android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY
        )
        val title = "SwipePP-QA-${java.util.UUID.randomUUID()}.jpg"
        val uri = requireNotNull(resolver.insert(images, android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, title)
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/SwipePPAudit/")
            put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
        }))
        val dao = FlipYearDatabase.getInstance(context).flipYearDao()
        val scanner = LocalMediaScanner(context)
        try {
            val fixture = Bitmap.createBitmap(480, 320, Bitmap.Config.ARGB_8888)
            try {
                fixture.eraseColor(android.graphics.Color.rgb(114, 36, 40))
                requireNotNull(resolver.openOutputStream(uri)).use {
                    check(fixture.compress(Bitmap.CompressFormat.JPEG, 93, it))
                }
            } finally { fixture.recycle() }
            assertEquals(1, resolver.update(uri, android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
            }, null, null))

            fun findPlatformButton(
                packageFragment: String,
                id: String,
                labels: Set<String>
            ): android.view.accessibility.AccessibilityNodeInfo? {
                val root = instrumentation.uiAutomation.rootInActiveWindow ?: return null
                if (root.packageName?.toString()?.contains(packageFragment) != true) return null
                fun visit(node: android.view.accessibility.AccessibilityNodeInfo): android.view.accessibility.AccessibilityNodeInfo? {
                    if (node.isEnabled && node.isVisibleToUser &&
                        (node.viewIdResourceName?.substringAfterLast('/') == id ||
                            node.text?.toString()?.let(labels::contains) == true)
                    ) return node
                    for (i in 0 until node.childCount) node.getChild(i)?.let {
                        visit(it)?.let { found -> return found }
                    }
                    return null
                }
                return visit(root)
            }
            fun hitPlatformButton(node: android.view.accessibility.AccessibilityNodeInfo) {
                val bounds = android.graphics.Rect().also(node::getBoundsInScreen)
                check(!bounds.isEmpty)
                auditShell("input tap ${bounds.centerX()} ${bounds.centerY()}")
            }

            tap("onboarding_grant_media_button")
            fun allowAll() = findPlatformButton("permissioncontroller", "permission_allow_all_button", setOf("Allow all"))
            ui.waitUntil(timeoutMillis = 20_000) { allowAll() != null }
            hitPlatformButton(checkNotNull(allowAll()))
            visible("bookshelf_brand_title")
            fun scanned() = runBlocking {
                dao.observeAllActivePhotos().first().firstOrNull {
                    !it.isSample && it.contentUri?.substringAfterLast('/') == uri.lastPathSegment
                }
            }
            ui.waitUntil(timeoutMillis = 25_000) { scanned() != null }
            val local = checkNotNull(scanned())
            check(!local.mediaStoreKey.isNullOrBlank())
            assertEquals(com.example.data.SystemMediaState.ACTIVE, scanner.querySystemMediaState(local))
            assertEquals(MediaAccessLevel.FULL, scanner.checkMediaAccess())

            val stamp = System.currentTimeMillis()
            val demo = com.example.data.SampleArchiveSeeder.buildSamplePhotos().first()
                .copy(status = PhotoStatus.TRASHED.name, trashedAtMillis = stamp)
            runBlocking {
                dao.updatePhotosStatus(listOf(local.id), PhotoStatus.TRASHED.name, stamp)
                dao.insertPhotos(listOf(demo))
            }
            val sample = runBlocking { dao.getSamplePhotoIds().single() }
            val fixtureIds = setOf(local.id, sample)
            tap("nav_tab_vault")
            visible("restore_photo_${local.id}")
            visible("restore_photo_$sample")

            fun chooseBothAndOpenSystem() {
                tap("vault_purge_button")
                visible("vault_purge_row_${local.id}")
                visible("vault_purge_row_$sample")
                ui.onNodeWithText(context.getString(R.string.vault_mixed_title)).assertIsDisplayed()
                bringIntoView("vault_dialog_confirm_purge").performClick()
            }
            fun cancelButton() = findPlatformButton("providers.media", "button2", setOf("Cancel", "Don't allow", "Don’t allow"))
            fun confirmButton() = findPlatformButton("providers.media", "button1", setOf("Move to trash", "Allow", "Trash"))
            chooseBothAndOpenSystem()
            ui.waitUntil(timeoutMillis = 20_000) { cancelButton() != null && confirmButton() != null }
            stableScreen("120-vault-mixed-system-consent", "android-media-trash-confirmation") {
                check(cancelButton() != null && confirmButton() != null)
            }
            hitPlatformButton(checkNotNull(cancelButton()))
            ui.waitUntil(timeoutMillis = 20_000) {
                val selection = runBlocking { dao.observeOpenVaultSelection().first() }
                selection.map { it.photoId }.toSet() == fixtureIds && selection.all { it.consent == "DENIED" }
            }
            visible("restore_photo_${local.id}")
            visible("restore_photo_$sample")
            assertEquals(com.example.data.SystemMediaState.ACTIVE, scanner.querySystemMediaState(local))
            shot("121-vault-after-system-cancel", "vault_photo_grid")

            chooseBothAndOpenSystem()
            ui.waitUntil(timeoutMillis = 20_000) { cancelButton() != null && confirmButton() != null }
            val staged = runBlocking { dao.observeOpenVaultSelection().first() }
            check(staged.map { it.photoId }.toSet() == fixtureIds && staged.all { it.consent == "AWAITING" })
            hitPlatformButton(checkNotNull(confirmButton()))
            ui.waitUntil(timeoutMillis = 25_000) {
                val rows = runBlocking { dao.getPhotosByIds(fixtureIds.toList()) }
                rows.size == 2 && rows.all { it.photoStatus == PhotoStatus.PURGED } &&
                    rows.first { it.id == local.id }.reclaimStageKind == com.example.data.ReclaimStage.SYSTEM_TRASH_PENDING
            }
            assertEquals(com.example.data.SystemMediaState.TRASHED, scanner.querySystemMediaState(local))
            shot("122-vault-after-system-confirm", "vault_empty_organize_button")
        } finally {
            resolver.delete(uri, null, null)
        }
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

    @Test fun privateAlbumCredentialUnlockAndRelock() {
        org.junit.Assume.assumeTrue(
            "Only the isolated GitHub Actions audit emulator may set a test credential",
            InstrumentationRegistry.getArguments().getString("disposableAuditEmulator") == "true" &&
                (auditShell("getprop ro.kernel.qemu").trim() == "1" ||
                    auditShell("getprop ro.boot.qemu").trim() == "1")
        )
        requireFreshDemo()
        val pin = "942816"
        check(auditShell("locksettings set-pin $pin").contains("set", ignoreCase = true))
        try {
            tap("bookshelf_settings_button")
            scroll("privacy_open_private_album").performClick()
            shot("106-private-locked", "private_album_unlock_button")
            tap("private_album_unlock_button")
            fun credentialNode(
                n: android.view.accessibility.AccessibilityNodeInfo
            ): android.view.accessibility.AccessibilityNodeInfo? {
                if (n.isVisibleToUser && n.isEditable) return n
                for (index in 0 until n.childCount) {
                    n.getChild(index)?.let { credentialNode(it) }?.let { return it }
                }
                return null
            }
            ui.waitUntil(timeoutMillis = 20_000) {
                instrumentation.uiAutomation.rootInActiveWindow?.let { credentialNode(it) } != null
            }
            auditShell("input text $pin")
            auditShell("input keyevent KEYCODE_ENTER")
            ui.waitUntil(timeoutMillis = 25_000) {
                ui.onAllNodes(hasText(context.getString(R.string.private_album_empty_title)))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            val scenario = ui.activityRule.scenario
            scenario.onActivity { a ->
                check(a.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE != 0)
            }
            // Never screenshot the unlocked window. Test automatic relock on background/foreground.
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            shot("107-private-relocked", "private_album_unlock_button")
        } finally {
            check(auditShell("locksettings clear --old $pin").contains("cleared", ignoreCase = true))
        }
    }

    private fun auditShell(command: String): String =
        android.os.ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand(command)
        ).use { it.readBytes().decodeToString() }

    @Test fun annualReviewWalkThroughAndYearScope() {
        requireFreshDemo()
        tap("yearbook_card_2026")
        tap("annual_memory_review_button")
        tap("memory_review_random_button")
        shot("61-annual-review-card", "memory_review_photo_card")
        for (index in 0 until 18) {
            if (exists("memory_review_summary")) break
            visible("memory_review_card_date").assertTextContains("2026年", substring = true)
            tap("memory_review_next_button")
            SystemClock.sleep(650)
        }
        shot("62-annual-review-complete", "memory_review_summary")
        tap("memory_review_done_back_button")
        visible("flipbook_yearbook_header")
    }

    @Test fun annualReviewVideoTapPlayPause() {
        requireFreshDemo()
        tap("yearbook_card_2026")
        tap("annual_memory_review_button")
        tap("memory_review_random_button")
        visible("memory_review_photo_card")
        for (attempt in 0 until 16) {
            if (exists("memory_review_card_playback") || exists("memory_review_summary")) break
            tap("memory_review_next_button")
            SystemClock.sleep(650)
        }
        shot("97-review-video-poster", "memory_review_card_playback")
        visible("memory_review_card_playback").performTouchInput { click() }
        visible("memory_review_inline_pause").performTouchInput { click() }
        shot("98-review-video-paused", "memory_review_inline_play")
        visible("memory_review_inline_play").performTouchInput { click() }
        visible("memory_review_inline_pause")
    }

    @Test fun galleryHorizontalTabsAndComparison() {
        requireFreshDemo()
        val dao = FlipYearDatabase.getInstance(context).flipYearDao()
        runBlocking {
            val photos = dao.getPhotosForMonth(2026, 10).filter { it.isSample }.take(2)
            check(photos.size == 2)
            dao.upsertSimilarityGroups(listOf(SimilarityGroupEntity(
                groupId = "ui-audit-demo-similarity", algorithmVersion = 1,
                representativePhotoId = photos.first().id,
                photoIdsCsv = photos.joinToString(",") { it.id.toString() },
                photoCount = photos.size, totalBytes = photos.sumOf { it.fileSizeBytes },
                updatedAtMillis = System.currentTimeMillis()
            )))
        }
        tap("nav_tab_gallery")
        tap("gallery_zoom_tier_toggle")
        shot("71-gallery-alternate-layout", "main_gallery_grid")
        visible("gallery_quick_smart_strip").performScrollToIndex(12)
        shot("72-gallery-horizontal-tail", "gallery_quick_special_formats")
        visible("gallery_quick_smart_strip").performScrollToIndex(1)
        tap("gallery_quick_similar_photos")
        shot("73-gallery-similarity-index", "gallery_similarity_counts")
        ui.onNodeWithText(context.getString(R.string.gallery_similarity_compare)).assertIsDisplayed().performClick()
        shot("74-gallery-compare-drawer", "gallery_similarity_compare_sheet")
        Espresso.pressBack()
        gone("gallery_similarity_compare_sheet")
        visible("gallery_similarity_counts")
    }

    @Test fun trashMediaRecoveryRecord() {
        requireFreshDemo()
        val dao = FlipYearDatabase.getInstance(context).flipYearDao()
        runBlocking {
            val id = dao.getSamplePhotoIds().first()
            val now = System.currentTimeMillis()
            dao.insertMediaOperation(MediaOperationJournalEntity(
                operationId = "native-audit-fixture", operationType = "COMPRESSION", sourcePhotoId = id,
                sourceContentUri = "fixture://native-audit", targetDisplayName = "SwipePP UI audit sample.jpg",
                targetContentUri = null, stage = MediaOperationStage.NEEDS_RECONCILIATION.name,
                createdAtMillis = now, updatedAtMillis = now, lastError = "MISSING"
            ))
        }
        tap("nav_tab_vault")
        tap("vault_open_recovery")
        shot("81-vault-recovery-record", "recovery_acknowledge")
        ui.onNodeWithText(context.getString(R.string.media_recovery_original)).assertIsDisplayed().performClick()
        ui.onNodeWithText(context.getString(R.string.media_recovery_path_unavailable)).assertIsDisplayed()
        tap("recovery_acknowledge")
        gone("recovery_acknowledge")
        Espresso.pressBack()
        gone("vault_open_recovery")
        visible("vault_empty_organize_button")
    }

    @Test fun yearbookCoverWorkshopAndCollagePreview() {
        requireFreshDemo()
        tap("customize_cover_button_2026")
        shot("101-yearbook-cover-workshop", "yearbook_cover_studio_sheet")
        tap("cover_mode_collage")
        bringIntoView("collage_studio_canvas")
        shot("102-yearbook-collage-canvas", "collage_studio_canvas")
        bringIntoView("collage_shuffle_button").performClick()
        bringIntoView("collage_studio_canvas")
        shot("103-yearbook-collage-randomize", "collage_studio_canvas")
        Espresso.pressBack()
        gone("yearbook_cover_studio_sheet")
        visible("yearbook_card_2026")
    }

    @Test fun footprintLayerRecenterAndPhotoMetadata() {
        requireFreshDemo()
        tap("nav_tab_map")
        tap("map_layer_toggle")
        val offline = ui.onNodeWithText("矢量", useUnmergedTree = true).assertIsDisplayed()
        // The menu overload uses a dedicated Android popup; capture it before changing layers.
        stableScreen("111-map-layer-picker", "map-layer-menu") { offline.assertIsDisplayed() }
        offline.performClick()
        visible("map_layer_toggle").assertContentDescriptionContains(
            context.getString(R.string.footprint_map_layer_label, "矢量")
        )
        tap("map_fit_all_button")
        shot("112-footprint-vector-fit", "footprint_map_frame")
        tap("map_stats_pill")
        visible("footprint_place_search").performTextInput("祇园")
        visible("footprint_place_search").performImeAction()
        Espresso.closeSoftKeyboard()
        tap("footprint_browse_media_京都 · 祇园")
        val photos = runBlocking {
            FlipYearDatabase.getInstance(context).flipYearDao().getPhotosForMonth(2026, 10)
        }
        val photo = photos.first { it.isSample && !it.isVideo && it.locationName == "京都 · 祇园" }
        tap("footprint_grid_media_${photo.id}")
        tap("lightbox_exif_button")
        shot("113-lightbox-photo-metadata", "lightbox_exif_drawer")
        ui.onNodeWithText(context.getString(R.string.lightbox_exif_section_file)).assertIsDisplayed()
        ui.onNodeWithText("${photo.widthPx} × ${photo.heightPx}").assertIsDisplayed()
        Espresso.pressBack()
        gone("lightbox_exif_drawer")
        shot("114-metadata-back-to-lightbox", "photo_detail_lightbox")
    }

    @Test fun galleryBulkMoveEditAndCancel() {
        requireFreshDemo()
        val dao = FlipYearDatabase.getInstance(context).flipYearDao()
        val before = runBlocking { dao.getPhotosByIds(dao.getSamplePhotoIds()) }
            .associate { it.id to Triple(it.bucketName, it.year, it.month) }
        check(before.isNotEmpty())
        tap("nav_tab_gallery")
        tap("gallery_tools_button")
        bringIntoView("gallery_enter_multiselect_button").performClick()
        tap("gallery_selection_toggle_all")
        shot("115-gallery-bulk-toolbar", "gallery_bulk_action_bar")
        tap("bulk_more_button")
        shot("116-gallery-more-batch-actions", "gallery_more_actions_sheet")
        tap("bulk_move_button")
        shot("117-gallery-move-destination", "bulk_move_sheet")
        bringIntoView("bulk_move_album_input").performTextInput("审核临时相册")
        Espresso.closeSoftKeyboard()
        bringIntoView("bulk_move_cancel_button").performClick()
        gone("bulk_move_sheet")
        visible("gallery_selection_top_bar")
        val after = runBlocking { dao.getPhotosByIds(before.keys.toList()) }
            .associate { it.id to Triple(it.bucketName, it.year, it.month) }
        assertEquals(before, after)
        tap("gallery_selection_cancel")
        gone("gallery_selection_top_bar")
        shot("118-gallery-selection-exit", "main_gallery_grid")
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

    private fun bringIntoView(tag: String): SemanticsNodeInteraction {
        ui.waitUntil(timeoutMillis = 25_000) { exists(tag) }
        val node = ui.onNodeWithTag(tag)
        return try { node.assertIsDisplayed() } catch (_: AssertionError) { scroll(tag) }
    }

    private fun gone(tag: String) = ui.waitUntil(timeoutMillis = 25_000) { !exists(tag) }

    private fun waitAny(vararg tags: String): SemanticsNodeInteraction {
        ui.waitUntil(timeoutMillis = 25_000) { tags.any { exists(it) } }
        return visible(tags.first { exists(it) })
    }

    private fun shot(name: String, tag: String, differentFrom: String? = null) {
        stableScreen(name, tag, differentFrom) { visible(tag) }
    }

    private fun stableScreen(
        name: String,
        state: String,
        differentFrom: String? = null,
        assertState: () -> Unit
    ) {
        val previous = differentFrom?.let {
            requireNotNull(android.graphics.BitmapFactory.decodeFile(File(screenshots, "$it.png").path))
        }
        try {
            // An assertion on semantics alone does not prove the displayed frame switched.
            repeat(6) {
                ui.waitForIdle()
                instrumentation.waitForIdleSync()
                SystemClock.sleep(550)
                assertState()
                val first = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
                try {
                    SystemClock.sleep(300)
                    val second = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
                    try {
                        check(second.width == 1080 && second.height == 2340)
                        if (first.sameAs(second) && (previous == null || !previous.sameAs(second))) {
                            assertState()
                            File(screenshots, "$name.png").outputStream().use {
                                check(second.compress(Bitmap.CompressFormat.PNG, 100, it))
                            }
                            println("AUDIT_CAPTURE $name 1080x2340 $state")
                            return
                        }
                    } finally {
                        second.recycle()
                    }
                } finally {
                    first.recycle()
                }
            }
            error("No stable native frame for $name ($state)")
        } finally {
            previous?.recycle()
        }
    }
}
