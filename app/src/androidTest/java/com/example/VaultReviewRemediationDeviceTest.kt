package com.example

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.ContentUris
import android.net.Uri
import android.view.accessibility.AccessibilityNodeInfo
import android.os.SystemClock
import android.os.ParcelFileDescriptor
import android.provider.MediaStore.MediaColumns
import android.content.res.Configuration
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.EmbeddedMotionPhotoDetector
import com.example.data.FlipYearDao
import com.example.data.FlipYearDatabase
import com.example.data.LocalMediaScanner
import com.example.data.MediaAccessLevel
import com.example.data.MotionPhotoType
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.ReclaimStage
import com.example.data.SystemMediaState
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

    @Test fun annualReviewOnlyBrowsesOnSwipeAndCommitsDateOnRelease() {
        openDemo()
        val year = 2026
        val dao = FlipYearDatabase.getInstance(context).flipYearDao()
        val prefs = context.getSharedPreferences("memory_review_year_$year", android.content.Context.MODE_PRIVATE)
        val originalStatuses = runBlocking { dao.getPhotosByIds(dao.getSamplePhotoIds()).associate { it.id to it.status } }
        node("yearbook_card_$year").performClick()
        node("annual_memory_review_button").performClick()
        node("memory_review_random_button").performClick()
        val deck = node("memory_review_deck")
        val date = node("memory_review_card_date")
        val rail = node("memory_review_timeline")
        val queue = requireNotNull(prefs.getString("ids", null)).split(',').map(String::toLong)
        check(queue.size >= 3)
        val queuePhotos = runBlocking { dao.getPhotosByIds(queue).associateBy { it.id } }
        val datesInOrder = queue.map { id ->
            queuePhotos.getValue(id).let {
                assertEquals(year, it.year)
                it.month * 100 + it.day
            }
        }
        assertEquals(datesInOrder.sorted(), datesInOrder)
        fun currentId() = prefs.getLong("current_id", -1)
        fun expectPhoto(index: Int) {
            ui.waitUntil(10_000) { currentId() == queue[index] }
            val expected = queuePhotos.getValue(queue[index])
            val expectedDate = context.getString(R.string.memory_review_photo_date, year, expected.month, expected.day)
            // Room commits before its accessible-media flow refreshes the visible deck.
            // The screenshot must show the exact restored item, not the old date or a toast.
            ui.waitUntil(10_000) {
                ui.onAllNodesWithTag("memory_review_media_${expected.id}", useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty() &&
                    ui.onAllNodes(hasText(expectedDate), useUnmergedTree = true)
                        .fetchSemanticsNodes().any {
                            it.config.getOrNull(SemanticsProperties.TestTag) == "memory_review_card_date"
                        }
            }
            date.assertTextContains(expectedDate)
        }
        val stage = deck.fetchSemanticsNode().boundsInRoot
        val timeline = rail.fetchSemanticsNode().boundsInRoot
        check(timeline.top >= stage.bottom && timeline.width > 55f)
        expectPhoto(0)
        shot("21-review-current")

        // An upward swipe, strong diagonal, and reversed turn must neither browse nor write.
        deck.performTouchInput {
            swipe(center + Offset(0f, height * 0.3f), center - Offset(0f, height * 0.3f), durationMillis = 400L)
            swipe(center, center + Offset(width * 0.24f, -width * 0.24f), durationMillis = 400L)
            down(center)
            moveTo(center - Offset(width * 0.28f, 0f), delayMillis = 110L)
            moveTo(center, delayMillis = 200L)
            up()
        }
        expectPhoto(0)
        assertEquals(originalStatuses, runBlocking { dao.getPhotosByIds(dao.getSamplePhotoIds()).associate { it.id to it.status } })

        // Split injection deliberately: observe preview while the finger is still held,
        // then inject Android ACTION_CANCEL and verify the persisted cursor did not move.
        rail.performTouchInput {
            down(Offset(width * 0.12f, center.y))
            moveTo(Offset(width - 1f, center.y), delayMillis = 140L)
        }
        node("memory_review_timeline_preview")
        assertEquals(queue.first(), currentId())
        rail.performTouchInput { cancel() }
        expectPhoto(0)
        ui.onNodeWithTag("memory_review_timeline_preview").assertDoesNotExist()

        rail.performTouchInput {
            down(Offset(width * 0.12f, center.y))
            moveTo(Offset(width - 1f, center.y), delayMillis = 140L)
            up()
        }
        expectPhoto(queue.lastIndex)
        shot("22-review-date-committed")

        deck.performTouchInput {
            swipe(centerLeft + Offset(width * 0.18f, 0f), centerRight - Offset(width * 0.18f, 0f), durationMillis = 400L)
        }
        expectPhoto(queue.lastIndex - 1)
        assertEquals(originalStatuses, runBlocking { dao.getPhotosByIds(dao.getSamplePhotoIds()).associate { it.id to it.status } })

        val beforeAction = currentId()
        node("memory_review_trash_button").performClick()
        ui.waitUntil(12_000) {
            runBlocking { dao.getPhotosByIds(listOf(beforeAction)).single().photoStatus == PhotoStatus.TRASHED }
        }
        enabledNode("memory_review_undo_button").performClick()
        expectPhoto(queue.lastIndex - 1)
        assertEquals(originalStatuses, runBlocking { dao.getPhotosByIds(dao.getSamplePhotoIds()).associate { it.id to it.status } })
        shot("23-review-undo-exact-card")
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

    @Test fun vaultDeviceScopeDoesNotSqueezeActionTitle() = withDeviceFixture { dao, _, photo ->
        val id = photo.id
        val restore = node("restore_photo_$id").fetchSemanticsNode()
        check(restore.size.width >= (48 * context.resources.displayMetrics.density).toInt())
        nodeUnmerged("vault_restore_icon_$id")
        val review = node("vault_purge_button")
        shot("11-vault-full-action-title")
        val title = nodeUnmerged("vault_review_action_title")
        val scope = nodeUnmerged("vault_review_action_scope")
        verifyText(title, oneLine = true)
        verifyText(scope)
        check(title.fetchSemanticsNode().boundsInRoot.bottom <= scope.fetchSemanticsNode().boundsInRoot.top)
        val restoreDock = node("vault_restore_all_button").fetchSemanticsNode().boundsInRoot
        val reviewDock = review.fetchSemanticsNode().boundsInRoot
        check(restoreDock.right <= reviewDock.left || restoreDock.bottom <= reviewDock.top)
        review.performClick()
        node("vault_purge_confirmation_sheet")
        node("vault_purge_sheet_cancel").performClick()
        node("restore_photo_$id")
        assertEquals(PhotoStatus.TRASHED, runBlocking { dao.getPhotosByIds(listOf(id)).single().photoStatus })
    }

    @Test fun vaultPermanentDeleteRequiresConsentAndReleasedBytesMatchFixture() = withDeviceFixture { dao, uri, photo ->
        val scanner = LocalMediaScanner(context)
        assertEquals(MediaAccessLevel.FULL, scanner.checkMediaAccess())
        assertEquals(SystemMediaState.ACTIVE, scanner.querySystemMediaState(photo))
        val before = runBlocking { dao.getCleanupStatsSync() }
        val allowance = setOf("Delete", "Allow", "Delete permanently")
        val denial = setOf("Cancel", "Don't allow", "Don’t allow")
        fun openConsent() {
            // Never launch an irreversible provider operation for a list we did not create.
            assertEquals(listOf(photo.id), runBlocking { dao.observeTrashedPhotos().first().map { it.id } })
            assertEquals(uri.toString(), photo.contentUri)
            node("vault_purge_button").performClick()
            node("vault_purge_row_${photo.id}")
            val confirm = node("vault_dialog_confirm_purge")
            confirm.assertTextContains(context.getString(R.string.vault_purge_permanent_count, 1))
            confirm.performClick()
            ui.waitUntil(20_000) {
                platformButton("providers.media", "button1", allowance) != null &&
                    platformButton("providers.media", "button2", denial) != null
            }
            val selection = runBlocking { dao.observeOpenVaultSelection().first() }
            check(selection.size == 1 && selection.single().photoId == photo.id && selection.single().consent == "AWAITING")
        }
        openConsent()
        shot("14-vault-system-permanent-consent", composeVisible = false)
        hitPlatformButton(requireNotNull(platformButton("providers.media", "button2", denial)))
        ui.waitUntil(20_000) {
            val selection = runBlocking { dao.observeOpenVaultSelection().first() }
            selection.size == 1 && selection.single().photoId == photo.id && selection.single().consent == "DENIED"
        }
        node("restore_photo_${photo.id}")
        assertEquals(SystemMediaState.ACTIVE, scanner.querySystemMediaState(photo))
        assertEquals(before?.totalPurgedBytes ?: 0L, runBlocking { dao.getCleanupStatsSync() }?.totalPurgedBytes ?: 0L)
        shot("15-vault-permanent-cancelled")

        openConsent()
        hitPlatformButton(requireNotNull(platformButton("providers.media", "button1", allowance)))
        ui.waitUntil(30_000) {
            val row = runBlocking { dao.getPhotosByIds(listOf(photo.id)).single() }
            row.photoStatus == PhotoStatus.PURGED && row.reclaimStageKind == ReclaimStage.FREED_CONFIRMED
        }
        assertEquals(SystemMediaState.ABSENT, scanner.querySystemMediaState(photo))
        val after = checkNotNull(runBlocking { dao.getCleanupStatsSync() })
        assertEquals((before?.totalPurgedBytes ?: 0L) + photo.fileSizeBytes, after.totalPurgedBytes)
        assertEquals((before?.totalPurgedCount ?: 0) + 1, after.totalPurgedCount)
        assertEquals(before?.pendingSystemTrashBytes ?: 0L, after.pendingSystemTrashBytes)
        node("vault_empty_organize_button")
        shot("16-vault-permanent-confirmed")
    }

    @Test fun gallerySeedBeforePermissionRevoke() = withDeviceFixture(stageInVault = false, keepForRevoke = true) { _, _, _ ->
        assertEquals(MediaAccessLevel.FULL, LocalMediaScanner(context).checkMediaAccess())
        node("nav_tab_gallery").performClick()
        node("main_gallery_grid")
    }

    @Test fun galleryShowsNoAccessAfterRealPermissionRevoke() {
        requireDisposableEmulator()
        verifyAppearance()
        val marker = File(context.filesDir, "gallery-revoke-fixture")
        val uri = Uri.parse(marker.readText())
        check(uri.authority == android.provider.MediaStore.AUTHORITY)
        val dao = FlipYearDatabase.getInstance(context).flipYearDao()
        val indexed = runBlocking { dao.observeAllActivePhotos().first().filter { it.contentUri == uri.toString() } }.single()
        check(!indexed.isSample && !indexed.mediaStoreKey.isNullOrBlank())
        try {
            assertEquals(MediaAccessLevel.NONE, LocalMediaScanner(context).checkMediaAccess())
            node("nav_tab_gallery").performClick()
            node("gallery_no_access_empty_state")
            ui.onNodeWithTag("gallery_partial_access_hint").assertDoesNotExist()
            node("gallery_tools_button").performClick()
            node("gallery_access_status_action").performClick()
            node("gallery_access_status_panel")
            ui.onNodeWithText(context.getString(R.string.gallery_status_access_none)).assertIsDisplayed()
            ui.onNodeWithText(context.getString(R.string.gallery_status_access_partial)).assertDoesNotExist()
            shot("17-gallery-access-after-real-revoke")
        } finally {
            runCatching { context.contentResolver.delete(uri, null, null) }
            marker.delete()
        }
    }

    @Test fun embeddedMotionPhotoPlaysPausesAndResumes() = withDeviceFixture(
        stageInVault = false, motion = true
    ) { dao, _, photo ->
        ui.waitUntil(45_000) {
            runBlocking { dao.getPhotosByIds(listOf(photo.id)).single().motionPhotoKind == MotionPhotoType.EMBEDDED }
        }
        node("yearbook_card_${photo.year}").performClick()
        node("annual_memory_review_button").performClick()
        node("memory_review_random_button").performClick()
        enabledNode("memory_review_card_playback").performTouchInput { click() }
        try {
            node("memory_review_inline_pause")
        } catch (failure: Throwable) {
            shot("18-motion-start-diagnostic")
            throw failure
        }
        val time = Regex("""(\d{1,2}):(\d{2})\s*/\s*\d{1,2}:\d{2}""")
        fun secondsElapsed(): Int? = ui.onAllNodes(
            hasText("/", substring = true), useUnmergedTree = true
        ).fetchSemanticsNodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
            .firstNotNullOfOrNull { text ->
                time.find(text.text)?.destructured?.let { (minutes, seconds) -> minutes.toInt() * 60 + seconds.toInt() }
            }
        ui.waitUntil(12_000) { (secondsElapsed() ?: 0) > 0 }
        node("memory_review_inline_pause").performTouchInput { click() }
        node("memory_review_inline_play")
        val pausedAt = requireNotNull(secondsElapsed())
        shot("18-motion-paused")
        SystemClock.sleep(1_100)
        assertEquals(pausedAt, secondsElapsed())
        node("memory_review_inline_play").performTouchInput { click() }
        ui.waitUntil(12_000) { (secondsElapsed() ?: 0) > pausedAt }
        node("memory_review_settings_button").performClick()
        node("memory_review_exclusion_panel")
        ui.onNodeWithTag("memory_review_inline_pause").assertDoesNotExist()
        androidx.test.espresso.Espresso.pressBack()
        enabledNode("memory_review_card_playback")
        ui.onNodeWithTag("memory_review_inline_pause").assertDoesNotExist()
    }

    @Test fun galleryCleanerDecisionCanBeUndone() {
        var stage = "open demo"
        try {
            openDemo()
            stage = "confirm Gallery scope"
            node("nav_tab_gallery").performClick()
            val dao = FlipYearDatabase.getInstance(context).flipYearDao()
            node("gallery_swipe_clean_button").performTouchInput { click() }
            stage = "confirm the single Gallery scope review"
            node("cleanup_scope_review_drawer")
            check(runBlocking { dao.getActiveCleanupSession() } == null)
            ui.onNodeWithTag("gallery_cleanup_scope_drawer").assertDoesNotExist()
            node("cleanup_scope_review_cancel").performClick()
            node("gallery_swipe_clean_button")
            check(runBlocking { dao.getActiveCleanupSession() } == null)
            node("gallery_swipe_clean_button").performClick()
            enabledNode("cleanup_scope_review_confirm").performClick()
            stage = "open cleaner and its persisted session"
            node("cleaner_header_title")
            ui.waitUntil(20_000) { runBlocking { dao.getActiveCleanupSession() } != null }
            val session = requireNotNull(runBlocking { dao.getActiveCleanupSession() })
            fun decisions() = runBlocking { dao.getCleanupSessionCards(session.sessionId).count { it.decisionRecorded } }
            val priorStates = runBlocking { dao.getPhotosByIds(session.customPhotoIds.toList()) }
                .associate { it.id to it.photoStatus }
            assertEquals(0, decisions())
            val firstKey = runBlocking { dao.getCleanupSessionCards(session.sessionId).first().cardKey }
            stage = "wait for a swipe pad or burst action"
            fun exists(tag: String) = ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
            ui.waitUntil(20_000) { exists("single_swipe_gesture_pad") || exists("trash_burst_button") }
            stage = "perform action and verify trash and session state"
            if (exists("single_swipe_gesture_pad")) {
                val step = -65f * context.resources.displayMetrics.density
                val still = node("single_swipe_gesture_pad")
                still.performTouchInput {
                    down(center)
                    moveBy(Offset(0f, step))
                    moveBy(Offset(0f, step))
                    moveBy(Offset(0f, -step * 1.5f))
                    up()
                }
                ui.waitForIdle()
                assertEquals(0, decisions())
                check(runBlocking { dao.observeTrashedPhotos().first() }.isEmpty())
                // The pad's reversal and the photo itself use the same decision rule.
                node("arc_card_$firstKey").performTouchInput {
                    down(center)
                    moveBy(Offset(0f, step))
                    moveBy(Offset(0f, step))
                    up()
                }
            } else {
                enabledNode("trash_burst_button").performTouchInput { click() }
            }
            ui.waitUntil(20_000) { decisions() == 1 }
            val affectedIds = checkNotNull(runBlocking { dao.getCleanupSession(session.sessionId) }).trashedPhotoIds
            check(affectedIds.isNotEmpty() && priorStates.keys.containsAll(affectedIds))
            val affectedStates = runBlocking { dao.getPhotosByIds(affectedIds.toList()) }.associate { it.id to it.photoStatus }
            assertEquals(affectedIds.associateWith { PhotoStatus.TRASHED }, affectedStates)
            stage = "wait for enabled undo"
            // Room can commit before the undo stack reaches Compose.
            val undo = enabledNode("cleaner_undo_button")
            stage = "tap undo and verify the Room rollback"
            undo.assertIsEnabled().performTouchInput { click() }
            ui.waitUntil(20_000) {
                decisions() == 0 && runBlocking { dao.getActiveCleanupSessionActions(session.sessionId) }.isEmpty()
            }
            assertEquals(session.sessionId, runBlocking { dao.getActiveCleanupSession() }?.sessionId)
            val restored = runBlocking { dao.getPhotosByIds(affectedIds.toList()) }.associate { it.id to it.photoStatus }
            assertEquals(priorStates.filterKeys { it in affectedIds }, restored)
            stage = "wait for the exact restored photo to regain visible focus"
            waitForCleanerFocus(firstKey)
            shot("19-gallery-cleaner-after-undo")
            println("Cleaner audit: verified undo and restored media before ActivityScenario closes")
        } catch (error: Throwable) {
            // An ActivityScenario teardown error can otherwise hide the primary failure.
            android.util.Log.e("SwipePPCleanerAudit", stage, error)
            println("Cleaner audit failed at ${stage}: ${error.stackTraceToString()}")
            runCatching { shot("19b-gallery-cleaner-diagnostic", composeVisible = false) }
            throw error
        }
    }

    @Test fun galleryRestoresViewportAndResumesTheSameCleanerSession() {
        requireDisposableEmulator()
        openDemo()
        val dao = FlipYearDatabase.getInstance(context).flipYearDao()
        val fixture = (0 until 30).map { i ->
            PhotoItemEntity(
                id = 72_000L + i, year = 2026, month = 12, day = i / 8 + 1,
                takenAtMillis = 1_796_012_800_000L + i * 300_000L,
                fileSizeBytes = 2048, widthPx = 480, heightPx = 320,
                drawableName = if (i % 2 == 0) "img_photo_amalfi" else "img_photo_alps",
                caption = "Gallery return fixture $i", isFavorite = true
            )
        }
        runBlocking {
            check(dao.getPhotosByIds(fixture.map { it.id }).isEmpty())
            dao.insertCompressedCopiesStrict(fixture)
        }
        val viewport = node("nav_tab_gallery").let {
            it.performClick()
            node("gallery_quick_treasured").performClick().assertIsSelected()
            node("main_gallery_grid")
        }
        var stage = "prepare a visible scroll anchor"
        try {
            val fixtureTags = fixture.mapTo(HashSet()) { "gallery_single_${it.id}" }
            fun visibleFixtures(): Map<String, Rect> {
                val grid = viewport.fetchSemanticsNode().boundsInRoot
                val match = SemanticsMatcher("synthetic Gallery tile") {
                    it.config.getOrNull(SemanticsProperties.TestTag) in fixtureTags
                }
                return ui.onAllNodes(match, useUnmergedTree = true).fetchSemanticsNodes()
                    .mapNotNull { tile ->
                        val tag = tile.config.getOrNull(SemanticsProperties.TestTag) ?: return@mapNotNull null
                        val bounds = tile.boundsInRoot
                        if (bounds.height >= 100f && bounds.top >= grid.top && bounds.bottom <= grid.bottom) {
                            tag to bounds
                        } else null
                    }.toMap()
            }
            ui.waitUntil(20_000) { visibleFixtures().isNotEmpty() }
            val beforeScroll = visibleFixtures()
            viewport.performTouchInput { swipeUp(startY = height * 0.84f, endY = height * 0.42f, durationMillis = 430L) }
            ui.waitForIdle()
            val before = visibleFixtures()
            check(before.isNotEmpty() && before.keys != beforeScroll.keys)
            shot("21-gallery-return-anchor-before")

            stage = "open Gallery cleanup from a scrolled, non-default tab"
            node("gallery_swipe_clean_button").performClick()
            enabledNode("cleanup_scope_review_confirm").performClick()
            node("cleaner_header_title")
            val initial = checkNotNull(runBlocking { dao.getActiveCleanupSession() })
            val first = runBlocking { dao.getCleanupSessionCards(initial.sessionId).first().cardKey }
            val firstId = first.removePrefix("single_").toLong()
            check(firstId in fixture.map { it.id } && "gallery_single_$firstId" !in before.keys)
            enabledNode("arc_trash_button").performClick()
            ui.waitUntil(20_000) {
                runBlocking { dao.getPhotosByIds(listOf(firstId)).single().photoStatus } == PhotoStatus.TRASHED
            }
            node("cleaner_back_button").performClick()
            node("gallery_quick_treasured").assertIsSelected()

            stage = "verify preserved scroll and open contextual resume"
            // A trashed item above the old viewport shouldn't jump the scroll anchor.
            val anchor = before.minBy { it.value.top }.key
            ui.waitUntil(20_000) { anchor in visibleFixtures() }
            val after = visibleFixtures().getValue(anchor)
            check(kotlin.math.abs(after.top - before.getValue(anchor).top) <= 48f) {
                "Gallery changed the scroll origin: ${before.getValue(anchor)} versus $after"
            }
            shot("22-gallery-return-anchor-after")
            node("gallery_tools_button").performClick()
            node("gallery_context_resume").performClick()
            node("cleaner_header_title")
            check(runBlocking { dao.getActiveCleanupSession() }?.sessionId == initial.sessionId)

            stage = "undo the persisted decision after re-entry"
            enabledNode("cleaner_undo_button").performClick()
            ui.waitUntil(20_000) {
                runBlocking { dao.getPhotosByIds(listOf(firstId)).single().photoStatus } == PhotoStatus.UNREVIEWED
            }
            waitForCleanerFocus(first)
            shot("23-gallery-resumed-exact-undo")
        } catch (error: Throwable) {
            android.util.Log.e("SwipePPCleanerAudit", stage, error)
            runCatching { shot("23b-gallery-return-diagnostic", composeVisible = false) }
            throw error
        } finally {
            runBlocking { dao.deletePhotosByIds(fixture.map { it.id }) }
        }
    }

    @Test fun yearbookCollageExportPublishesReadableJpeg() {
        requireDisposableEmulator()
        openDemo()
        val resolver = context.contentResolver
        val images = android.provider.MediaStore.Images.Media.getContentUri(
            android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY
        )
        fun ownedExports(): Set<Uri> = resolver.query(
            images, arrayOf(MediaColumns._ID),
            "${MediaColumns.DISPLAY_NAME} LIKE ? AND ${MediaColumns.RELATIVE_PATH} = ? AND ${MediaColumns.IS_PENDING} = 0",
            arrayOf("FlipYear_2026_Cover_%.jpg", "Pictures/FlipYear/"), null
        )?.use { rows ->
            buildSet { while (rows.moveToNext()) add(ContentUris.withAppendedId(images, rows.getLong(0))) }
        }.orEmpty()
        val before = ownedExports()
        try {
            node("customize_cover_button_2026").performClick()
            node("cover_mode_collage").performClick()
            val export = ui.onNodeWithTag("collage_export_hd_button").performScrollTo().assertIsDisplayed()
            fun exportLabel() = export.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text).orEmpty()
            val readyLabel = exportLabel()
            check(readyLabel.isNotEmpty())
            export.performTouchInput { click() }
            ui.waitUntil(40_000) { (ownedExports() - before).size == 1 }
            val uri = (ownedExports() - before).single()
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            requireNotNull(resolver.openInputStream(uri)).use { BitmapFactory.decodeStream(it, null, bounds) }
            check(bounds.outWidth == 1400 && bounds.outHeight == 2000 && bounds.outMimeType == "image/jpeg")
            requireNotNull(resolver.openInputStream(uri)).use {
                val decoded = requireNotNull(BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply {
                    inSampleSize = 8
                }))
                decoded.recycle()
            }
            ui.waitUntil(20_000) { exportLabel() == readyLabel }
            shot("20-yearbook-collage-export")
        } finally {
            (ownedExports() - before).forEach { resolver.delete(it, null, null) }
        }
    }

    private fun requireDisposableEmulator() {
        val args = InstrumentationRegistry.getArguments()
        org.junit.Assume.assumeTrue(
            "Only the disposable API 34+ emulator may modify these generated fixtures",
            android.os.Build.VERSION.SDK_INT >= 34 && args.getString("disposableAuditEmulator") == "true" &&
                (shell("getprop ro.kernel.qemu").trim() == "1" || shell("getprop ro.boot.qemu").trim() == "1")
        )
    }

    private fun withDeviceFixture(
        stageInVault: Boolean = true,
        keepForRevoke: Boolean = false,
        motion: Boolean = false,
        checkFixture: (FlipYearDao, Uri, PhotoItemEntity) -> Unit
    ) {
        requireDisposableEmulator()
        verifyAppearance()
        val resolver = context.contentResolver
        val title = "SwipePP-QA-${java.util.UUID.randomUUID()}" + if (motion) "_motionphoto.jpg" else ".jpg"
        val uri = requireNotNull(resolver.insert(
            android.provider.MediaStore.Images.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY),
            android.content.ContentValues().apply {
                put(MediaColumns.DISPLAY_NAME, title)
                put(MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaColumns.RELATIVE_PATH, "Pictures/SwipePPAudit/")
                put(MediaColumns.IS_PENDING, 1)
            }
        ))
        val dao = FlipYearDatabase.getInstance(context).flipYearDao()
        var kept = false
        try {
            val poster = java.io.ByteArrayOutputStream().use { out ->
                val bmp = Bitmap.createBitmap(480, 320, Bitmap.Config.ARGB_8888)
                try {
                    bmp.eraseColor(android.graphics.Color.rgb(114, 36, 40))
                    check(bmp.compress(Bitmap.CompressFormat.JPEG, 93, out))
                    out.toByteArray()
                } finally { bmp.recycle() }
            }
            var expectedOffset: Long? = null
            val embeddedVideo = if (motion) {
                instrumentation.context.assets.open("ui_audit_motion.mp4").use { it.readBytes() }
            } else null
            requireNotNull(resolver.openOutputStream(uri)).use { out ->
                if (embeddedVideo != null) {
                    val xmp = ("http://ns.adobe.com/xap/1.0/\u0000" +
                        """<x:xmpmeta xmlns:x="adobe:ns:meta/"><rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#"><rdf:Description xmlns:GCamera="http://ns.google.com/photos/1.0/camera/" GCamera:MotionPhoto="1"/></rdf:RDF></x:xmpmeta>""" +
                        " ".repeat(2300)).toByteArray()
                    val size = xmp.size + 2
                    out.write(poster, 0, 2)
                    out.write(byteArrayOf(0xff.toByte(), 0xe1.toByte(), (size shr 8).toByte(), size.toByte()))
                    out.write(xmp)
                    out.write(poster, 2, poster.size - 2)
                    out.write(embeddedVideo)
                    expectedOffset = (poster.size + xmp.size + 4).toLong()
                } else {
                    out.write(poster)
                    expectedOffset = null
                }
            }
            assertEquals(1, resolver.update(uri, android.content.ContentValues().apply {
                put(MediaColumns.IS_PENDING, 0)
            }, null, null))
            val offset = expectedOffset
            if (offset != null && embeddedVideo != null) {
                val info = requireNotNull(EmbeddedMotionPhotoDetector(context).detect(
                    uri.toString(), "image/jpeg", title, offset + embeddedVideo.size
                ))
                check(info.videoOffset == offset && info.videoLength == embeddedVideo.size.toLong())
            }
            node("onboarding_grant_media_button").performClick()
            fun allowAll() = platformButton("permissioncontroller", "permission_allow_all_button", emptySet())
            ui.waitUntil(20_000) { allowAll()?.isClickable == true }
            // At large font scales the permission window may still be moving when
            // accessibility first exposes the button. Click the actual view, not its coordinates.
            check(requireNotNull(allowAll()).performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                "Android's Allow all button did not accept the click"
            }
            ui.waitUntil(20_000) { LocalMediaScanner(context).checkMediaAccess() == MediaAccessLevel.FULL }
            node("bookshelf_brand_title")
            fun indexed() = runBlocking {
                dao.observeAllActivePhotos().first().firstOrNull { !it.isSample && it.contentUri == uri.toString() }
            }
            ui.waitUntil(25_000) { indexed() != null }
            val photo = checkNotNull(indexed())
            check(!photo.mediaStoreKey.isNullOrBlank())
            if (stageInVault) {
                check(runBlocking { dao.observeTrashedPhotos().first() }.isEmpty())
                runBlocking { dao.updatePhotosStatus(listOf(photo.id), PhotoStatus.TRASHED.name, System.currentTimeMillis()) }
                node("nav_tab_vault").performClick()
            }
            checkFixture(dao, uri, photo)
            if (keepForRevoke) {
                File(context.filesDir, "gallery-revoke-fixture").writeText(uri.toString())
                kept = true
            }
        } finally {
            if (!kept) runCatching { resolver.delete(uri, null, null) }
        }
    }

    private fun platformButton(packageFragment: String, id: String, labels: Set<String>): AccessibilityNodeInfo? {
        val root = instrumentation.uiAutomation.rootInActiveWindow ?: return null
        if (root.packageName?.toString()?.contains(packageFragment) != true) return null
        fun visit(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (node.isEnabled && node.isVisibleToUser &&
                (node.viewIdResourceName?.substringAfterLast('/') == id || node.text?.toString()?.let(labels::contains) == true)
            ) return node
            for (i in 0 until node.childCount) node.getChild(i)?.let { visit(it) }?.let { return it }
            return null
        }
        return visit(root)
    }

    private fun hitPlatformButton(node: AccessibilityNodeInfo) {
        val bounds = android.graphics.Rect().also(node::getBoundsInScreen)
        check(!bounds.isEmpty)
        shell("input tap ${bounds.centerX()} ${bounds.centerY()}")
    }

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)
    ).use { it.readBytes().decodeToString() }

    @Test fun galleryBatchDescriptionsShowCompleteText() {
        openDemo()
        node("nav_tab_gallery").performClick()
        node("gallery_swipe_clean_button")
        node("gallery_tools_button").performClick()
        node("gallery_access_status_action").performClick()
        node("gallery_access_status_panel")
        ui.onNodeWithText(context.getString(R.string.gallery_status_access_none)).assertIsDisplayed()
        shot("13-gallery-access-status")
        androidx.test.espresso.Espresso.pressBack()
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

    private fun enabledNode(tag: String): SemanticsNodeInteraction {
        val enabled = isEnabled()
        ui.waitUntil(25_000) {
            ui.onAllNodesWithTag(tag).fetchSemanticsNodes().any(enabled::matches)
        }
        return ui.onNodeWithTag(tag).assertIsDisplayed().assertIsEnabled()
    }

    private fun waitForCleanerFocus(cardKey: String) {
        val focused = context.getString(R.string.cleaner_card_state_focused)
        ui.waitUntil(20_000) {
            ui.onAllNodesWithTag("arc_card_$cardKey").fetchSemanticsNodes().any {
                it.config.getOrNull(SemanticsProperties.StateDescription) == focused
            }
        }
        node("arc_card_$cardKey")
    }

    private fun node(tag: String): SemanticsNodeInteraction {
        ui.waitUntil(timeoutMillis = 25_000) {
            // During a native permission dialog transition there may be no Compose root.
            runCatching { ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)
        }
        return ui.onNodeWithTag(tag).assertIsDisplayed()
    }

    private fun shot(stem: String, composeVisible: Boolean = true) {
        repeat(4) {
            if (composeVisible) ui.waitForIdle()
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
