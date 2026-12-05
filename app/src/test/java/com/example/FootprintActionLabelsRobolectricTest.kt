package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.ui.screens.FootprintCardActions
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.FlipYearTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "zh-rCN-w411dp-h890dp-xxhdpi")
class FootprintActionLabelsRobolectricTest {
    @get:Rule val compose = createComposeRule()

    @Test fun largeTextWithThousandsOfItemsKeepsBothEditorialActionsAligned() {
        var clicks = 0
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 1.5f)) {
                FlipYearTheme {
                    Box(Modifier.width(340.dp)) {
                        FootprintCardActions(
                            pending = 6678,
                            scopeLabel = stringResource(R.string.footprint_media_all),
                            onBrowse = {},
                            onOrganize = { clicks++ }
                        )
                    }
                }
            }
        }
        val browse = compose.onNodeWithTag("view_location_media_button").assertIsDisplayed()
        val organize = compose.onNodeWithTag("clean_location_button").assertIsDisplayed()
        assertEquals(browse.fetchSemanticsNode().boundsInRoot.height,
            organize.fetchSemanticsNode().boundsInRoot.height, 1f)
        for (tag in listOf("footprint_browse_label", "footprint_organize_label", "footprint_organize_quantity")) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithTag(tag, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            assertEquals(tag, 1, layout.lineCount)
            val rendered = layout.layoutInput.text.text
            if (tag == "footprint_organize_quantity") assertEquals("6678", rendered.filter(Char::isDigit))
            assertEquals(tag, rendered.length, layout.getLineEnd(0, visibleEnd = true))
            check(!layout.isLineEllipsized(0)) { "$tag unexpectedly ellipsized: $rendered" }
            // Native text bounds can exceed integer layout bounds by subpixel rounding.
            rendered.indices.filterNot { rendered[it].isWhitespace() }.forEach { index ->
                val rect = layout.getBoundingBox(index)
                check(rect.left >= -1f && rect.top >= -1f &&
                    rect.right <= layout.size.width + 1f && rect.bottom <= layout.size.height + 1f
                ) { "$tag clipped ${rendered[index]}: $rect, measured=${layout.size}" }
            }
            if (tag != "footprint_organize_quantity") {
                assertEquals(tag, DecoDisplayFontFamily, layout.layoutInput.style.fontFamily)
            }
        }
        organize.performClick()
        compose.runOnIdle { assertEquals(1, clicks) }
    }
}
