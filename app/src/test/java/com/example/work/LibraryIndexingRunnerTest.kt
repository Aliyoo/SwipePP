package com.example.work

import com.example.data.MediaAccessLevel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LibraryIndexingRunnerTest {

    @Test
    fun fullMaintenanceRunsScanBeforeAllIndexPasses() = runTest {
        val operations = FakeOperations()
        val result = LibraryIndexingRunner(operations).run()

        assertEquals(LibraryIndexingRunStatus.SUCCESS, result.status)
        assertEquals(
            listOf("recover", "sync", "probe", "gps", "smart", "ocr"),
            operations.calls
        )
    }

    @Test
    fun noMediaAccessStillIndexesSamplesWithoutTouchingDeviceMedia() = runTest {
        val operations = FakeOperations(access = MediaAccessLevel.NONE)
        val result = LibraryIndexingRunner(operations).run()

        assertEquals(LibraryIndexingRunStatus.SUCCESS, result.status)
        assertEquals(listOf("smart", "ocr"), operations.calls)
    }

    @Test
    fun phaseFailureRequestsRetryAndDoesNotBlockLaterPasses() = runTest {
        val operations = FakeOperations(failSmartTags = true)
        val result = LibraryIndexingRunner(operations).run()

        assertEquals(LibraryIndexingRunStatus.RETRY, result.status)
        assertEquals(listOf(LibraryIndexingPhase.SMART_TAGS), result.failedPhases)
        assertEquals(listOf("recover", "sync", "probe", "gps", "smart", "ocr"), operations.calls)
    }

    @Test
    fun progressIsForwardedWithPhaseTotals() = runTest {
        val operations = FakeOperations()
        val progress = mutableListOf<LibraryIndexingProgress>()

        LibraryIndexingRunner(operations, onProgress = progress::add).run()

        assertEquals(
            listOf(
                LibraryIndexingProgress(LibraryIndexingPhase.MEDIA_PROBE, 2, 2),
                LibraryIndexingProgress(LibraryIndexingPhase.GPS, 3, 3),
                LibraryIndexingProgress(LibraryIndexingPhase.SMART_TAGS, 4, 4),
                LibraryIndexingProgress(LibraryIndexingPhase.OCR_TEXT, 5, 5)
            ),
            progress
        )
    }

    private class FakeOperations(
        private val access: MediaAccessLevel = MediaAccessLevel.FULL,
        private val failSmartTags: Boolean = false
    ) : LibraryIndexingOperations {
        val calls = mutableListOf<String>()

        override fun mediaAccessLevel(): MediaAccessLevel = access

        override suspend fun recoverInterruptedOperations() {
            calls += "recover"
        }

        override suspend fun syncMedia() {
            calls += "sync"
        }

        override suspend fun backfillMediaProbe(onProgress: (processed: Int, total: Int) -> Unit) {
            calls += "probe"
            onProgress(2, 2)
        }

        override suspend fun backfillGps(onProgress: (processed: Int, total: Int) -> Unit) {
            calls += "gps"
            onProgress(3, 3)
        }

        override suspend fun indexSmartTags(onProgress: (processed: Int, total: Int) -> Unit) {
            calls += "smart"
            if (failSmartTags) error("smart tags unavailable")
            onProgress(4, 4)
        }

        override suspend fun indexPhotoText(onProgress: (processed: Int, total: Int) -> Unit) {
            calls += "ocr"
            onProgress(5, 5)
        }
    }
}
