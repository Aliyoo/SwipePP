package com.example

import com.example.data.MediaAccessLevel
import com.example.data.MediaVisibility
import com.example.data.PhotoRepository
import com.example.data.classifyMissingDeviceMediaVisibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaVisibilityReconcileTest {
    @Test
    fun partialAccessNeverConfirmsRemoval() {
        val result = classifyMissingDeviceMediaVisibility(
            accessLevel = MediaAccessLevel.PARTIAL,
            missingScanCount = 20,
            missingSinceMillis = 0L,
            scannedAtMillis = PhotoRepository.FULL_SCAN_MISSING_GRACE_MS * 2
        )

        assertEquals(MediaVisibility.TEMPORARILY_INACCESSIBLE, result)
    }

    @Test
    fun fullAccessFirstMissStaysInGrace() {
        val result = classifyMissingDeviceMediaVisibility(
            accessLevel = MediaAccessLevel.FULL,
            missingScanCount = 0,
            missingSinceMillis = null,
            scannedAtMillis = 100_000L
        )

        assertEquals(MediaVisibility.MISSING_GRACE, result)
    }

    @Test
    fun fullAccessConfirmsOnlyAfterRepeatedScansAndGracePeriod() {
        val result = classifyMissingDeviceMediaVisibility(
            accessLevel = MediaAccessLevel.FULL,
            missingScanCount = 1,
            missingSinceMillis = 0L,
            scannedAtMillis = PhotoRepository.FULL_SCAN_MISSING_GRACE_MS + 1L
        )

        assertEquals(MediaVisibility.CONFIRMED_REMOVED, result)
    }

    @Test
    fun noAccessDoesNotReconcileVisibility() {
        val result = classifyMissingDeviceMediaVisibility(
            accessLevel = MediaAccessLevel.NONE,
            missingScanCount = 99,
            missingSinceMillis = 0L,
            scannedAtMillis = Long.MAX_VALUE / 2
        )

        assertNull(result)
    }
}
