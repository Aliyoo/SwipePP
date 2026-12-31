package com.example

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.MediaAccessLevel
import com.example.ui.CalendarDay
import com.example.ui.FlipYearRoutes
import com.example.ui.FlipYearUiState
import com.example.ui.TOP_LEVEL_ROUTE_ORDER
import com.example.ui.TodayPreferences
import com.example.ui.components.TodayAnchorState
import com.example.ui.components.computeTodayMorphGeometry
import com.example.ui.screens.BookshelfScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.DefaultStartTab
import com.example.ui.theme.FlipYearTheme
import kotlin.math.max
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TodayYearbookMorphTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun topLevelTabsExcludeTodayWhilePreservingDefaultStartPreference() {
        assertEquals(
            listOf(
                FlipYearRoutes.BOOKSHELF,
                FlipYearRoutes.GALLERY,
                FlipYearRoutes.MAP
            ),
            TOP_LEVEL_ROUTE_ORDER
        )
        assertFalse(FlipYearRoutes.TODAY in TOP_LEVEL_ROUTE_ORDER)
        assertEquals(FlipYearRoutes.TODAY, DefaultStartTab.TODAY.route)
    }

    @Test
    fun morphGeometryMatchesFullScreenAtOneAndAnchorSealAtZero() {
        val container = Size(1080f, 2400f)
        val anchor = Rect(left = 804f, top = 128f, right = 912f, bottom = 236f)
        val arcLift = 72f
        val sealCorner = 9f

        val open = computeTodayMorphGeometry(
            progress = 1f,
            containerSize = container,
            anchorRectInContainer = anchor,
            arcLiftPx = arcLift,
            sealCornerRadiusPx = sealCorner
        )
        assertEquals(0f, open.cardLeftPx, 0.5f)
        assertEquals(0f, open.cardTopPx, 0.5f)
        assertEquals(container.width, open.cardWidthPx, 0.5f)
        assertEquals(container.height, open.cardHeightPx, 0.5f)
        assertEquals(1f, open.contentScale, 0.001f)
        assertEquals(1f, open.contentAlpha, 0.001f)
        assertEquals(0f, open.sealFaceAlpha, 0.001f)
        assertEquals(0f, open.cornerRadiusPx, 0.01f)
        assertEquals(0f, open.goldBorderAlpha, 0.01f)

        val docked = computeTodayMorphGeometry(
            progress = 0f,
            containerSize = container,
            anchorRectInContainer = anchor,
            arcLiftPx = arcLift,
            sealCornerRadiusPx = sealCorner
        )
        assertEquals(anchor.left, docked.cardLeftPx, 0.5f)
        assertEquals(anchor.top, docked.cardTopPx, 0.5f)
        assertEquals(anchor.width, docked.cardWidthPx, 0.5f)
        assertEquals(anchor.height, docked.cardHeightPx, 0.5f)
        assertEquals(0f, docked.contentAlpha, 0.001f)
        assertEquals(1f, docked.sealFaceAlpha, 0.001f)
        assertEquals(sealCorner, docked.cornerRadiusPx, 0.01f)
        assertTrue(docked.goldBorderAlpha > 0.8f)

        val mid = computeTodayMorphGeometry(
            progress = 0.5f,
            containerSize = container,
            anchorRectInContainer = anchor,
            arcLiftPx = arcLift,
            sealCornerRadiusPx = sealCorner
        )
        val expectedUniformScale = max(mid.cardWidthPx / container.width, mid.cardHeightPx / container.height)
        assertEquals(expectedUniformScale, mid.contentScale, 0.001f)
        val linearMidCenterY = (anchor.center.y + container.height / 2f) / 2f
        val actualMidCenterY = mid.cardTopPx + mid.cardHeightPx / 2f
        assertTrue("Expected upward arc lift at mid-flight", actualMidCenterY < linearMidCenterY - 20f)
        assertTrue(mid.goldBorderAlpha > 0.5f)
    }

    @Test
    fun morphGeometryFallsBackSafelyWhenAnchorIsUnmeasured() {
        val container = Size(1080f, 2400f)
        val docked = computeTodayMorphGeometry(
            progress = 0f,
            containerSize = container,
            anchorRectInContainer = null,
            arcLiftPx = 72f,
            sealCornerRadiusPx = 9f,
            fallbackSealSizePx = 108f,
            fallbackRightInsetPx = 180f,
            fallbackTopInsetPx = 120f
        )
        assertEquals(108f, docked.cardWidthPx, 0.5f)
        assertEquals(108f, docked.cardHeightPx, 0.5f)
        assertTrue(docked.cardLeftPx > container.width / 2f)
        assertTrue(docked.cardTopPx in 0f..400f)
    }

    @Test
    fun todayPreferencesTracksUnreadStatusPerDay() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = TodayPreferences(context)
        val day = CalendarDay(2026, 12, 30)
        assertFalse(prefs.hasReadIssue(day))
        prefs.recordIssueRead(day)
        assertTrue(prefs.hasReadIssue(day))
    }

    @Test
    fun bookshelfHeaderShowsTodaySealBesideSettingsAndMeasuresAnchorRect() {
        var openedToday = false
        val anchorState = TodayAnchorState()

        composeRule.setContent {
            FlipYearTheme {
                BookshelfScreen(
                    uiState = FlipYearUiState(
                        isLoading = false,
                        mediaAccessLevel = MediaAccessLevel.FULL
                    ),
                    onOpenYearbook = {},
                    onRequestMediaPermission = {},
                    onRescanDeviceMedia = {},
                    onSelectFilter = {},
                    onLoadDemoArchive = {},
                    onOpenToday = { openedToday = true },
                    todayAnchorState = anchorState,
                    todayHasUnread = true,
                    todayDayOfMonth = 30
                )
            }
        }

        composeRule.onNodeWithTag("bookshelf_today_button").assertIsDisplayed()
        composeRule.onNodeWithTag("bookshelf_settings_button").assertIsDisplayed()
        assertNotNull(anchorState.anchorVisualRectInRoot)
        assertTrue((anchorState.anchorVisualRectInRoot?.width ?: 0f) > 0f)

        composeRule.onNodeWithTag("bookshelf_today_button").performClick()
        assertTrue(openedToday)
    }

    @Test
    fun todayEmptyStateExposesCloseToYearbookButton() {
        var closedToYearbook = false

        composeRule.setContent {
            FlipYearTheme {
                TodayScreen(
                    uiState = FlipYearUiState(
                        isLoading = false,
                        mediaAccessLevel = MediaAccessLevel.FULL
                    ),
                    onOpenMemory = {},
                    onOpenReunionPhoto = {},
                    onOpenMonth = { _, _ -> },
                    onOpenYearbook = {},
                    onCloseToYearbook = { closedToYearbook = true },
                    onTrash = {},
                    onKeep = {},
                    onRequestMediaPermission = {}
                )
            }
        }

        composeRule.onNodeWithTag("today_close_to_yearbook").assertIsDisplayed().performClick()
        assertTrue(closedToYearbook)
    }
}
