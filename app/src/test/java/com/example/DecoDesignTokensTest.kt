package com.example

import androidx.compose.ui.text.font.FontFamily
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoIconSize
import com.example.ui.components.decoOpticalStroke
import com.example.ui.components.mirrorsInRtl
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoType
import com.example.ui.theme.FlipYearTypography
import com.example.ui.theme.DecoDataFontFamily
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DecoDesignTokensTest {
    @Test fun editorialTitlesUseXiaoweiWhileActionsSerifReadingAndDataStayLegible() {
        listOf(DecoType.Hero, DecoType.Sheet, DecoType.Page, DecoType.Heading,
            DecoType.Section, DecoType.Place, DecoType.Stamp, DecoType.Navigation, FlipYearTypography.titleLarge).forEach {
            assertEquals(DecoDisplayFontFamily, it.fontFamily)
            assertTrue(it.lineHeight.value > it.fontSize.value)
        }
        assertEquals(FontFamily.SansSerif, DecoType.Action.fontFamily)
        assertEquals(FontFamily.SansSerif, DecoType.ActionCompact.fontFamily)
        assertEquals(FontFamily.SansSerif, DecoType.Control.fontFamily)
        assertEquals(FontFamily.Serif, DecoType.Reading.fontFamily)
        assertEquals(DecoDataFontFamily, DecoType.Data.fontFamily)
        assertEquals("tnum", DecoType.Data.fontFeatureSettings)
    }

    @Test fun smallIconsKeepTheirInkAndControlsKeepTheirTouchTarget() {
        assertTrue(decoOpticalStroke(DecoIconSize.Inline.value) > decoOpticalStroke(DecoIconSize.Control.value))
        assertTrue(decoOpticalStroke(DecoIconSize.Control.value) > decoOpticalStroke(32f))
        assertTrue(DecoIconSize.TouchTarget.value >= 48f)
        assertTrue(DecoIconKind.ARROW_BACK.mirrorsInRtl())
        assertTrue(DecoIconKind.UNDO.mirrorsInRtl())
        assertTrue(DecoIconKind.SWIPE_CLEANUP.mirrorsInRtl())
        assertFalse(DecoIconKind.DELETE_FOREVER.mirrorsInRtl())
        assertFalse(DecoIconKind.RESTORE.mirrorsInRtl())
        assertFalse(DecoIconKind.PLAY.mirrorsInRtl())
    }
}
