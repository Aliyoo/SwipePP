package com.example

import com.example.data.PhotoItemEntity
import com.example.ui.MemoryContinuityScope
import com.example.ui.MemoryContextOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryContinuityTest {
    private fun photo(id: Long, year: Int, month: Int, day: Int) = PhotoItemEntity(
        id = id,
        year = year,
        month = month,
        day = day,
        takenAtMillis = 0L,
        fileSizeBytes = 1L,
        widthPx = 1,
        heightPx = 1
    )

    @Test
    fun dayScopeKeepsTheSurroundingDayAndCarriesItsPhotoAnchorAndOrigin() {
        val anchor = photo(id = 21L, year = 2024, month = 7, day = 14)
        val sameDay = photo(id = 22L, year = 2024, month = 7, day = 14)
        val differentDay = photo(id = 23L, year = 2024, month = 7, day = 15)
        val scope = MemoryContinuityScope(
            title = "2024年7月14日",
            year = anchor.year,
            month = anchor.month,
            day = anchor.day,
            focusPhotoId = anchor.id,
            origin = MemoryContextOrigin.TODAY
        )

        assertTrue(scope.matches(anchor))
        assertTrue(scope.matches(sameDay))
        assertFalse(scope.matches(differentDay))
        assertEquals(anchor.id, scope.focusPhotoId)
        assertEquals(MemoryContextOrigin.TODAY, scope.origin)
    }
}
