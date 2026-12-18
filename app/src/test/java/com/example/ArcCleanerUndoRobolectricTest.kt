package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.longClick
import com.example.data.MediaType
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.ui.CleanupCardItem
import com.example.ui.screens.ArcCleanerScreen
import com.example.ui.theme.FlipYearTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class ArcCleanerUndoRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun samplePhoto(
        id: Long,
        ts: Long,
        day: Int = 15,
        burstGroupId: String? = null
    ): PhotoItemEntity {
        return PhotoItemEntity(
            id = id,
            year = 2025,
            month = 6,
            day = day,
            takenAtMillis = ts,
            fileSizeBytes = 2_000_000L,
            widthPx = 4000,
            heightPx = 3000,
            drawableName = "img_photo_kyoto",
            status = PhotoStatus.UNREVIEWED.name,
            burstGroupId = burstGroupId,
            caption = "Photo $id",
            bucketName = "Camera"
        )
    }

    private fun swipeCardUpToDelete(tag: String) {
        composeRule.onNodeWithTag(tag).performTouchInput {
            down(center)
            moveBy(Offset(0f, -100f))
            moveBy(Offset(0f, -150f))
            moveBy(Offset(0f, -180f))
            up()
        }
        composeRule.mainClock.advanceTimeBy(1200L)
        composeRule.waitForIdle()
    }

    @Test
    fun swipeUpDeleteThenUndo_firstItem_doesNotCrashAndRestoresCard() {
        val p1 = samplePhoto(1L, 1_000L)
        val p2 = samplePhoto(2L, 2_000L)
        val p3 = samplePhoto(3L, 3_000L)
        val initial = listOf(
            CleanupCardItem.SinglePhoto(p1),
            CleanupCardItem.SinglePhoto(p2),
            CleanupCardItem.SinglePhoto(p3)
        )

        var queue by mutableStateOf<List<CleanupCardItem>>(initial)
        val deletedHistory = mutableListOf<Pair<Int, CleanupCardItem>>()
        var undoDepth by mutableStateOf(0)

        composeRule.setContent {
            FlipYearTheme {
                ArcCleanerScreen(
                    title = "整理 2025年6月",
                    monthNumber = 6,
                    queue = queue,
                    undoStackDepth = undoDepth,
                    onBack = {},
                    onKeepPhoto = { _, _, done -> done(true) },
                    onTrashPhoto = { photo, done ->
                        val idx = queue.indexOfFirst { it.primaryPhoto.id == photo.id }
                        if (idx >= 0) {
                            deletedHistory.add(idx to queue[idx])
                            queue = queue.filterNot { it.primaryPhoto.id == photo.id }
                            undoDepth = deletedHistory.size
                        }
                        done(true)
                    },
                    onKeepEntireStack = { _, _, done -> done(true) },
                    onKeepBestInStack = { _, _, done -> done(true) },
                    onTrashEntireStack = { _, done -> done(true) },
                    onSelectBestInStack = { _, _ -> },
                    onUndoSession = { _ ->
                        if (deletedHistory.isEmpty()) {
                            null
                        } else {
                            val (idx, item) = deletedHistory.removeAt(deletedHistory.lastIndex)
                            val mutable = queue.toMutableList()
                            mutable.add(idx.coerceIn(0, mutable.size), item)
                            queue = mutable
                            undoDepth = deletedHistory.size
                            item.stableKey
                        }
                    }
                )
            }
        }

        composeRule.waitForIdle()
        swipeCardUpToDelete("arc_card_single_1")
        assertEquals(2, queue.size)

        // Tap Undo immediately after swipe-up delete
        composeRule.onNodeWithTag("cleaner_undo_button").performClick()
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        assertEquals(3, queue.size)

        // Swipe up again on the restored card to verify dragOffsetY was reset cleanly & visible
        swipeCardUpToDelete("arc_card_single_1")
        assertEquals(2, queue.size)
    }

    private fun setTwoCardCleaner(
        onKeep: (PhotoItemEntity, Boolean) -> Unit = { _, _ -> },
        onTrash: (PhotoItemEntity) -> Unit = {}
    ): () -> List<Long> {
        val p1 = samplePhoto(41L, 1_000L)
        val p2 = samplePhoto(42L, 2_000L)
        var queue by mutableStateOf<List<CleanupCardItem>>(listOf(
            CleanupCardItem.SinglePhoto(p1),
            CleanupCardItem.SinglePhoto(p2)
        ))
        composeRule.setContent {
            FlipYearTheme {
                ArcCleanerScreen(
                    title = "整理 2025年6月",
                    monthNumber = 6,
                    queue = queue,
                    undoStackDepth = 0,
                    onBack = {},
                    onKeepPhoto = { photo, favorite, done ->
                        onKeep(photo, favorite)
                        queue = queue.filterNot { it.primaryPhoto.id == photo.id }
                        done(true)
                    },
                    onTrashPhoto = { photo, done ->
                        onTrash(photo)
                        queue = queue.filterNot { it.primaryPhoto.id == photo.id }
                        done(true)
                    },
                    onKeepEntireStack = { _, _, done -> done(true) },
                    onKeepBestInStack = { _, _, done -> done(true) },
                    onTrashEntireStack = { _, done -> done(true) },
                    onSelectBestInStack = { _, _ -> },
                    onUndoSession = { null }
                )
            }
        }
        composeRule.waitForIdle()
        return { queue.map { it.primaryPhoto.id } }
    }

    @Test
    fun singleTapExpandsInPlaceAndNeverOpensViewer() {
        var decided = false
        val ids = setTwoCardCleaner(onKeep = { _, _ -> decided = true }, onTrash = { decided = true })

        composeRule.onNodeWithTag("arc_card_single_41").performClick()
        // combinedClickable waits out the double-tap window before a single tap lands.
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("cleaner_inplace_view").assertExists()
        assertEquals(0, composeRule.onAllNodesWithTag("photo_detail_lightbox").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("cleaner_inplace_collapse").performClick()
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()

        assertEquals(0, composeRule.onAllNodesWithTag("cleaner_inplace_view").fetchSemanticsNodes().size)
        assertEquals(listOf(41L, 42L), ids())
        assertEquals(false, decided)
    }

    @Test
    fun doubleTapTreasuresCardAndOffersUndoChip() {
        var treasured: Pair<Long, Boolean>? = null
        val ids = setTwoCardCleaner(onKeep = { photo, favorite -> treasured = photo.id to favorite })

        composeRule.onNodeWithTag("arc_card_single_41").performTouchInput { doubleClick() }
        composeRule.mainClock.advanceTimeBy(1200L)
        composeRule.waitForIdle()

        assertEquals(41L to true, treasured)
        assertEquals(listOf(42L), ids())
        composeRule.onNodeWithTag("cleaner_undo_chip").assertTextContains("已收入珍藏", substring = true)

        // 撤销条 4 秒后自行收起，且不留下常驻撤销圆钮。
        composeRule.mainClock.advanceTimeBy(5_000L)
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("cleaner_undo_chip").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("cleaner_undo_quiet").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("cleaner_undo_button").fetchSemanticsNodes().size)
    }

    @Test
    fun longPressOpensMoreSheetWithoutDeciding() {
        var decided = false
        val ids = setTwoCardCleaner(onKeep = { _, _ -> decided = true }, onTrash = { decided = true })

        composeRule.onNodeWithTag("arc_card_single_41").performTouchInput { longClick() }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("arc_assign_album_button").assertExists()
        composeRule.onNodeWithTag("arc_skip_button").assertExists()
        assertEquals(listOf(41L, 42L), ids())
        assertEquals(false, decided)
    }

    @Test
    fun deckOrbsTrashKeepAndTreasureTheFocusedCard() {
        val decisions = mutableListOf<String>()
        val ids = setTwoCardCleaner(
            onKeep = { photo, favorite -> decisions += if (favorite) "treasure_${photo.id}" else "keep_${photo.id}" },
            onTrash = { photo -> decisions += "trash_${photo.id}" }
        )

        composeRule.onNodeWithTag("arc_trash_button").performClick()
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cleaner_undo_chip").assertTextContains("已移出 1 项", substring = true)

        composeRule.onNodeWithTag("arc_favorite_button").performClick()
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()

        assertEquals(listOf("trash_41", "treasure_42"), decisions)
        assertEquals(emptyList<Long>(), ids())
    }

    @Test
    fun swipeUpDeleteLastOnlyItem_thenUndo_doesNotCrash() {
        val p1 = samplePhoto(10L, 1_000L)
        var queue by mutableStateOf<List<CleanupCardItem>>(listOf(CleanupCardItem.SinglePhoto(p1)))
        val deletedHistory = mutableListOf<CleanupCardItem>()
        var undoDepth by mutableStateOf(0)

        composeRule.setContent {
            FlipYearTheme {
                ArcCleanerScreen(
                    title = "整理 2025年6月",
                    monthNumber = 6,
                    queue = queue,
                    undoStackDepth = undoDepth,
                    onBack = {},
                    onKeepPhoto = { _, _, done -> done(true) },
                    onTrashPhoto = { photo, done ->
                        val item = queue.firstOrNull { it.primaryPhoto.id == photo.id } ?: return@ArcCleanerScreen
                        deletedHistory.add(item)
                        queue = emptyList()
                        undoDepth = deletedHistory.size
                        done(true)
                    },
                    onKeepEntireStack = { _, _, done -> done(true) },
                    onKeepBestInStack = { _, _, done -> done(true) },
                    onTrashEntireStack = { _, done -> done(true) },
                    onSelectBestInStack = { _, _ -> },
                    onUndoSession = { _ ->
                        if (deletedHistory.isEmpty()) null else {
                            val restored = deletedHistory.removeAt(deletedHistory.lastIndex)
                            queue = listOf(restored)
                            undoDepth = deletedHistory.size
                            restored.stableKey
                        }
                    }
                )
            }
        }

        composeRule.waitForIdle()
        swipeCardUpToDelete("arc_card_single_10")
        assertEquals(0, queue.size)

        // 最后一张处理完就到了收尾页；页头不再有撤销印章，撤销在收尾页上。
        composeRule.onNodeWithTag("completion_undo_last_button").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        assertEquals(1, queue.size)
    }

    @Test
    fun swipeUpDeleteLastPageInMultiItemQueue_thenUndo_doesNotCrash() {
        val p1 = samplePhoto(21L, 1_000L)
        val p2 = samplePhoto(22L, 2_000L)
        var queue by mutableStateOf<List<CleanupCardItem>>(
            listOf(CleanupCardItem.SinglePhoto(p1), CleanupCardItem.SinglePhoto(p2))
        )
        val deletedHistory = mutableListOf<Pair<Int, CleanupCardItem>>()
        var undoDepth by mutableStateOf(0)

        composeRule.setContent {
            FlipYearTheme {
                ArcCleanerScreen(
                    title = "整理 2025年6月",
                    monthNumber = 6,
                    queue = queue,
                    undoStackDepth = undoDepth,
                    onBack = {},
                    onKeepPhoto = { _, _, done -> done(true) },
                    onTrashPhoto = { photo, done ->
                        val idx = queue.indexOfFirst { it.primaryPhoto.id == photo.id }
                        if (idx >= 0) {
                            deletedHistory.add(idx to queue[idx])
                            queue = queue.filterNot { it.primaryPhoto.id == photo.id }
                            undoDepth = deletedHistory.size
                        }
                        done(true)
                    },
                    onKeepEntireStack = { _, _, done -> done(true) },
                    onKeepBestInStack = { _, _, done -> done(true) },
                    onTrashEntireStack = { _, done -> done(true) },
                    onSelectBestInStack = { _, _ -> },
                    onUndoSession = { _ ->
                        if (deletedHistory.isEmpty()) null else {
                            val (idx, item) = deletedHistory.removeAt(deletedHistory.lastIndex)
                            val mutable = queue.toMutableList()
                            mutable.add(idx.coerceIn(0, mutable.size), item)
                            queue = mutable
                            undoDepth = deletedHistory.size
                            item.stableKey
                        }
                    }
                )
            }
        }

        composeRule.waitForIdle()
        // Scroll horizontally to last page (p2)
        composeRule.onNodeWithTag("arc_timeline_pager").performTouchInput {
            down(centerRight - Offset(20f, 0f))
            moveBy(Offset(-600f, 0f))
            up()
        }
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()

        // Delete last page
        swipeCardUpToDelete("arc_card_single_22")
        assertEquals(1, queue.size)

        // Undo
        composeRule.onNodeWithTag("cleaner_undo_button").performClick()
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        assertEquals(2, queue.size)
    }

    @Test
    fun deleteBurstAndUndo_doesNotCrash() {
        val b1 = samplePhoto(101L, 1_000L, burstGroupId = "g1")
        val b2 = samplePhoto(102L, 1_100L, burstGroupId = "g1")
        val p3 = samplePhoto(103L, 2_000L)
        val burstItem = CleanupCardItem.BurstStack("g1", listOf(b1, b2), b1)

        var queue by mutableStateOf<List<CleanupCardItem>>(listOf(burstItem, CleanupCardItem.SinglePhoto(p3)))
        var undoDepth by mutableStateOf(0)

        composeRule.setContent {
            FlipYearTheme {
                ArcCleanerScreen(
                    title = "整理 2025年6月",
                    monthNumber = 6,
                    queue = queue,
                    undoStackDepth = undoDepth,
                    onBack = {},
                    onKeepPhoto = { _, _, done -> done(true) },
                    onTrashPhoto = { _, done -> done(true) },
                    onKeepEntireStack = { _, _, done -> done(true) },
                    onKeepBestInStack = { _, _, done -> done(true) },
                    onTrashEntireStack = { _, done ->
                        queue = listOf(CleanupCardItem.SinglePhoto(p3))
                        undoDepth = 1
                        done(true)
                    },
                    onSelectBestInStack = { _, _ -> },
                    onUndoSession = { _ ->
                        queue = listOf(burstItem, CleanupCardItem.SinglePhoto(p3))
                        undoDepth = 0
                        burstItem.stableKey
                    }
                )
            }
        }

        composeRule.waitForIdle()
        swipeCardUpToDelete("arc_card_burst_g1")
        assertEquals(1, queue.size)

        composeRule.onNodeWithTag("cleaner_undo_button").performClick()
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        assertEquals(2, queue.size)
    }

    @Test
    fun singleAndBurstCardsKeepMediaAndActionSlotsAtSamePositions() {
        val singlePhoto = samplePhoto(201L, 1_000L)
        val b1 = samplePhoto(202L, 2_000L, burstGroupId = "stable_layout")
        val b2 = samplePhoto(203L, 2_100L, burstGroupId = "stable_layout")
        val burstItem = CleanupCardItem.BurstStack("stable_layout", listOf(b1, b2), b1)
        var useBurst by mutableStateOf(false)

        composeRule.setContent {
            FlipYearTheme {
                val item: CleanupCardItem = if (useBurst) {
                    burstItem
                } else {
                    CleanupCardItem.SinglePhoto(singlePhoto)
                }
                ArcCleanerScreen(
                    title = "整理 2025年6月",
                    monthNumber = 6,
                    queue = listOf(item),
                    undoStackDepth = 0,
                    onBack = {},
                    onKeepPhoto = { _, _, done -> done(true) },
                    onTrashPhoto = { _, done -> done(true) },
                    onKeepEntireStack = { _, _, done -> done(true) },
                    onKeepBestInStack = { _, _, done -> done(true) },
                    onTrashEntireStack = { _, done -> done(true) },
                    onSelectBestInStack = { _, _ -> },
                    onUndoSession = { null }
                )
            }
        }

        composeRule.waitForIdle()
        val singlePager = composeRule.onNodeWithTag("arc_timeline_pager").fetchSemanticsNode().boundsInRoot
        val singleAccessory = composeRule.onNodeWithTag("cleaner_accessory_slot").fetchSemanticsNode().boundsInRoot
        val singleSecondary = composeRule.onNodeWithTag("cleaner_secondary_slot").fetchSemanticsNode().boundsInRoot
        val singleKeep = composeRule.onNodeWithTag("arc_keep_button").fetchSemanticsNode().boundsInRoot
        composeRule.onNodeWithTag("cleaner_gesture_hint").fetchSemanticsNode()
        composeRule.onNodeWithTag("cleaner_gesture_hint_more").fetchSemanticsNode()

        useBurst = true
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1000L)
        composeRule.waitForIdle()

        val burstPager = composeRule.onNodeWithTag("arc_timeline_pager").fetchSemanticsNode().boundsInRoot
        val burstAccessory = composeRule.onNodeWithTag("cleaner_accessory_slot").fetchSemanticsNode().boundsInRoot
        val burstSecondary = composeRule.onNodeWithTag("cleaner_secondary_slot").fetchSemanticsNode().boundsInRoot
        val burstKeep = composeRule.onNodeWithTag("keep_all_burst_button").fetchSemanticsNode().boundsInRoot
        composeRule.onNodeWithTag("keep_best_burst_button").fetchSemanticsNode()
        composeRule.onNodeWithTag("compare_burst_button").fetchSemanticsNode()

        assertEquals(singlePager.top, burstPager.top, 1f)
        assertEquals(singlePager.bottom, burstPager.bottom, 1f)
        assertEquals(singleAccessory.top, burstAccessory.top, 1f)
        assertEquals(singleAccessory.height, burstAccessory.height, 1f)
        assertEquals(singleSecondary.top, burstSecondary.top, 1f)
        assertEquals(singleSecondary.height, burstSecondary.height, 1f)
        assertEquals(singleKeep.center.y, burstKeep.center.y, 1f)
    }

    @Test
    fun initialFocusDay_landsDirectlyOnTappedDayAndTogglesDayFilter() {
        val d3 = samplePhoto(id = 301L, ts = 1_000L, day = 3)
        val d9 = samplePhoto(id = 302L, ts = 2_000L, day = 9)
        val d15a = samplePhoto(id = 303L, ts = 3_000L, day = 15)
        val d15b = samplePhoto(id = 304L, ts = 4_000L, day = 15)
        val d22 = samplePhoto(id = 305L, ts = 5_000L, day = 22)

        val queue = listOf(
            CleanupCardItem.SinglePhoto(d3),
            CleanupCardItem.SinglePhoto(d9),
            CleanupCardItem.SinglePhoto(d15a),
            CleanupCardItem.SinglePhoto(d15b),
            CleanupCardItem.SinglePhoto(d22)
        )

        composeRule.setContent {
            FlipYearTheme {
                ArcCleanerScreen(
                    title = "整理 2025年6月",
                    monthNumber = 6,
                    initialFocusDay = 15,
                    queue = queue,
                    undoStackDepth = 0,
                    onBack = {},
                    onKeepPhoto = { _, _, done -> done(true) },
                    onTrashPhoto = { _, done -> done(true) },
                    onKeepEntireStack = { _, _, done -> done(true) },
                    onKeepBestInStack = { _, _, done -> done(true) },
                    onTrashEntireStack = { _, done -> done(true) },
                    onSelectBestInStack = { _, _ -> },
                    onUndoSession = { _ -> null }
                )
            }
        }

        composeRule.waitForIdle()
        // Must land directly on day 15 (3rd card of 5), NOT index 0 (day 3)
        composeRule.onNodeWithTag("cleaner_active_date_pill")
            .assertTextContains("6月15日 · 第 3 项 / 共 5 项", substring = true)

        // Tap day filter pill to isolate only day 15 (2 items)
        composeRule.onNodeWithTag("cleaner_day_filter_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cleaner_active_date_pill")
            .assertTextContains("6月15日 · 第 1 项 / 共 2 项", substring = true)

        // Tap again to return to full-month timeline while staying on day 15
        composeRule.onNodeWithTag("cleaner_day_filter_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cleaner_active_date_pill")
            .assertTextContains("6月15日 · 第 3 项 / 共 5 项", substring = true)
    }
    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun compactLargeTextReflowsActionsAndKeepsTitleReadable() {
        val video = samplePhoto(11L, 1_000L).copy(
            mediaType = MediaType.VIDEO.name,
            durationMs = 24_000,
            isSample = true,
            locationName = "Very long location for the compact cleaner layout regression",
            fileSizeBytes = 48_549_069L
        )
        composeRule.setContent {
            val existing = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(existing.density, 1.5f)) {
                FlipYearTheme {
                    ArcCleanerScreen(
                        title = "整理 2026年影集",
                        monthNumber = 6,
                        queue = listOf(CleanupCardItem.SinglePhoto(video)),
                        undoStackDepth = 0,
                        onBack = {},
                        onKeepPhoto = { _, _, done -> done(true) },
                        onTrashPhoto = { _, done -> done(true) },
                        onKeepEntireStack = { _, _, done -> done(true) },
                        onKeepBestInStack = { _, _, done -> done(true) },
                        onTrashEntireStack = { _, done -> done(true) },
                        onSelectBestInStack = { _, _ -> },
                        onUndoSession = { null }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val titleLayout = mutableListOf<TextLayoutResult>()
        val titleNode = composeRule.onNodeWithTag("cleaner_header_title", useUnmergedTree = true)
        titleNode.assertTextEquals("整理 2026年影集")
        titleNode.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
            check(getLayout(titleLayout))
        }
        assertEveryCharacterLaidOut(titleLayout.single(), "整理 2026年影集")
        val storageBounds = composeRule.onNodeWithTag("dynamic_storage_counter")
            .fetchSemanticsNode().boundsInRoot
        check(storageBounds.bottom <= titleNode.fetchSemanticsNode().boundsInRoot.top)
        val sizeNode = composeRule.onNodeWithTag("cleaner_metadata_size", useUnmergedTree = true)
        sizeNode.assertTextContains("46.3\u00a0MB")
        val sizeBounds = sizeNode.fetchSemanticsNode().boundsInRoot
        val dateBounds = composeRule.onNodeWithTag("cleaner_metadata_datetime", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        check(dateBounds.right <= sizeBounds.left)
        val keep = composeRule.onNodeWithTag("arc_keep_button").fetchSemanticsNode().boundsInRoot
        val favorite = composeRule.onNodeWithTag("arc_favorite_button").fetchSemanticsNode().boundsInRoot
        val trash = composeRule.onNodeWithTag("arc_trash_button").fetchSemanticsNode().boundsInRoot
        // 审稿台三枚印同一行：移出 · 留下（主印最大）· 珍藏，彼此不重叠。
        assertEquals(keep.center.y, favorite.center.y, 1f)
        assertEquals(keep.center.y, trash.center.y, 1f)
        check(trash.right <= keep.left && keep.right <= favorite.left)
        check(keep.width > favorite.width && keep.width > trash.width)
        assertEquals(favorite.width, trash.width, 1f)
        composeRule.onNodeWithTag("cleaner_media_type_badge", useUnmergedTree = true)
            .assertTextEquals("视频")
        for (label in listOf("留下", "珍藏", "移出")) {
            val actionLayout = mutableListOf<TextLayoutResult>()
            composeRule.onNodeWithText(label, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                    check(getLayout(actionLayout))
                }
            val layout = actionLayout.single()
            assertEquals(label, layout.layoutInput.text.text)
            assertEquals("Action should fit its seal: $label", 1, layout.lineCount)
            check(!layout.isLineEllipsized(0) && layout.getLineEnd(0, visibleEnd = true) == label.length)
            val orbWidth = when (label) {
                "留下" -> keep.width
                "珍藏" -> favorite.width
                else -> trash.width
            }
            val lineWidth = layout.getLineRight(0) - layout.getLineLeft(0)
            check(lineWidth > 0f && lineWidth <= orbWidth + 1f) {
                "Action wider than its seal: $label, line=$lineWidth, seal=$orbWidth"
            }
        }
    }

    @Test
    fun assignAlbumActionOpensSheetAndConfirmHidesCard() {
        val p1 = samplePhoto(31L, 1_000L)
        val p2 = samplePhoto(32L, 2_000L)
        var assignedAlbum: String? = null
        var assignedCardKey: String? = null

        composeRule.setContent {
            FlipYearTheme {
                ArcCleanerScreen(
                    title = "整理 2025年6月",
                    monthNumber = 6,
                    queue = listOf(CleanupCardItem.SinglePhoto(p1), CleanupCardItem.SinglePhoto(p2)),
                    undoStackDepth = 0,
                    onBack = {},
                    onKeepPhoto = { _, _, done -> done(true) },
                    onTrashPhoto = { _, done -> done(true) },
                    onKeepEntireStack = { _, _, done -> done(true) },
                    onKeepBestInStack = { _, _, done -> done(true) },
                    onTrashEntireStack = { _, done -> done(true) },
                    onAssignPhotosToAlbum = { _, cardKey, albumName, _, _, done ->
                        assignedCardKey = cardKey
                        assignedAlbum = albumName
                        done(true)
                    },
                    existingAlbums = listOf("旅行日记"),
                    onSelectBestInStack = { _, _ -> },
                    onUndoSession = { null }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("arc_card_single_31").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("arc_assign_album_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bulk_move_sheet").fetchSemanticsNode()
        composeRule.onNodeWithTag("bulk_move_preset_旅行日记").performClick()
        composeRule.onNodeWithTag("bulk_move_confirm_button").performClick()
        composeRule.waitForIdle()

        assertEquals("single_31", assignedCardKey)
        assertEquals("旅行日记", assignedAlbum)
        assertEquals(0, composeRule.onAllNodesWithTag("arc_card_single_31").fetchSemanticsNodes().size)
    }

    private fun assertEveryCharacterLaidOut(layout: TextLayoutResult, expected: String) {
        val diagnostic = "text=$expected size=${layout.size} constraints=${layout.layoutInput.constraints}"
        assertEquals(expected, layout.layoutInput.text.text)
        val lastLine = layout.lineCount - 1
        check(lastLine >= 0 && layout.getLineEnd(lastLine, visibleEnd = true) == expected.length) {
            "The final characters were not laid out: $diagnostic"
        }
        for (line in 0..lastLine) {
            check(!layout.isLineEllipsized(line)) { "Ellipsized line $line: $diagnostic" }
        }
        // The native paragraph retains fractional coordinates; the measured slot uses
        // integer pixels. Do not treat <1px of rounding as a missing glyph.
        expected.indices.filterNot { expected[it].isWhitespace() }.forEach { index ->
            val bounds = layout.getBoundingBox(index)
            check(
                bounds.left >= -1f && bounds.top >= -1f &&
                    bounds.right <= layout.size.width + 1f && bounds.bottom <= layout.size.height + 1f
            ) { "Glyph ${expected[index]} falls outside the measured title/action: $bounds $diagnostic" }
        }
    }

}
