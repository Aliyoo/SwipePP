package com.example

import com.example.ui.components.YearbookCollageTemplates
import org.junit.Assert.assertTrue
import org.junit.Test

class YearbookCollageEngineTest {
    @Test
    fun resolveTemplate_replacesExplicitTemplateThatNeedsMorePhotos() {
        val resolved = YearbookCollageTemplates.resolveTemplate(
            templateId = "bento_mosaic_6",
            year = 2025,
            availablePhotoCount = 2
        )

        assertTrue(resolved.slotCount <= 2)
        assertTrue(resolved.id != "bento_mosaic_6")
    }

    @Test
    fun defaultTemplate_neverExceedsAvailablePhotos() {
        for (count in 2..6) {
            val resolved = YearbookCollageTemplates.defaultTemplateFor(2025, count)
            assertTrue("${resolved.id} has ${resolved.slotCount} slots for $count photos", resolved.slotCount <= count)
        }
    }
}
