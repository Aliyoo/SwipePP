package com.example

import android.Manifest
import android.app.Application
import android.database.MatrixCursor
import android.database.sqlite.SQLiteException
import android.provider.MediaStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.BatchMediaEditor
import com.example.data.FlipYearDatabase
import com.example.data.LocalMediaScanner
import com.example.data.MediaAccessLevel
import com.example.data.MediaCollection
import com.example.data.MediaCollectionQuery
import com.example.data.MediaScanAccess
import com.example.data.MediaScanAccessException
import com.example.data.MediaScanQueryException
import com.example.data.MediaVisibility
import com.example.data.PhotoItemEntity
import com.example.data.PhotoRepository
import com.example.data.PhotoStatus
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaScanRecoveryRobolectricTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var db: FlipYearDatabase

    private val cached = PhotoItemEntity(
        id = 1,
        mediaStoreKey = "img_7",
        year = 2026,
        month = 4,
        day = 21,
        takenAtMillis = 1_776_729_600_000L,
        fileSizeBytes = 1000L,
        widthPx = 800,
        heightPx = 600,
        isSample = false,
        status = PhotoStatus.KEPT.name,
        isFavorite = true,
        favoritedAtMillis = 1_800_000_000_000L
    )

    @Before
    fun setup() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        db = Room.inMemoryDatabaseBuilder(app, FlipYearDatabase::class.java).build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun videoProviderFailureAndNullCursorKeepLastVerifiedRowsAndRetryCanFindTrulyEmptyLibrary() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(listOf(cached))
        var failure = 1
        val repository = repository(MediaCollectionQuery { uri, projection, _ ->
            if (uri.toString().contains("/video/media") && failure == 1) {
                throw SQLiteException("test provider unavailable")
            }
            if (uri.toString().contains("/images/media") && failure == 2) {
                null
            } else {
                MatrixCursor(projection)
            }
        })
        for ((mode, step) in listOf(1 to MediaCollection.VIDEOS, 2 to MediaCollection.IMAGES)) {
            failure = mode
            val thrown = runCatching { repository.syncLocalDeviceMedia() }.exceptionOrNull()
            assertTrue("unexpected $thrown", thrown is MediaScanQueryException)
            assertEquals(step, (thrown as MediaScanQueryException).collection)
            assertEquals(cached, dao.getPhotosByIds(listOf(cached.id)).single())
        }

        failure = 0
        val result = repository.syncLocalDeviceMedia()
        assertEquals(0, result.totalFound)
        val missing = dao.getPhotosByIds(listOf(cached.id)).single()
        assertEquals(MediaVisibility.MISSING_GRACE, missing.mediaVisibilityKind)
        assertEquals(PhotoStatus.KEPT, missing.photoStatus)
        assertTrue(missing.isFavorite)
        assertEquals(cached.favoritedAtMillis, missing.favoritedAtMillis)
    }

    @Test
    fun staleScopeCannotCommitSuccessfulEmptyQuery() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(listOf(cached))
        var current = true
        val repository = repository(MediaCollectionQuery { uri, projection, _ ->
            if (uri.toString().contains("/video/media")) current = false
            MatrixCursor(projection)
        })
        val failure = runCatching { repository.syncLocalDeviceMedia(isCurrent = { current }) }.exceptionOrNull()
        assertTrue("unexpected $failure", failure is MediaScanAccessException)
        assertEquals(cached, dao.getPhotosByIds(listOf(cached.id)).single())
    }

    @Test
    fun scanTransactionRollsBackIfScopeChangesWhileApplyingDelta() = runTest {
        val dao = db.flipYearDao()
        dao.insertPhotos(listOf(cached))
        var checks = 0
        val failure = runCatching {
            dao.syncDeviceMediaBatch(
                vanishedIds = listOf(cached.id),
                newItems = emptyList(),
                invalidateMonthKeys = emptyList(),
                deleteSamples = false,
                temporarilyInaccessibleIds = listOf(cached.id),
                isCurrent = { if (++checks == 2) throw MediaScanAccessException() else true }
            )
        }.exceptionOrNull()
        assertTrue(failure is MediaScanAccessException)
        assertEquals(cached, dao.getPhotosByIds(listOf(cached.id)).single())
    }

    @Test
    fun sameLevelReselectionFreezesActionsUntilNewPartialScopeIsVerified() {
        val guard = MediaScanAccess(MediaAccessLevel.PARTIAL)
        val original = guard.scope
        assertFalse(guard.allows(cached, MediaAccessLevel.PARTIAL))
        guard.verify(original, setOf("img_7"))
        assertTrue(guard.allows(cached, MediaAccessLevel.PARTIAL))
        guard.refresh(MediaAccessLevel.PARTIAL, recheckPartialSelection = true)
        guard.verify(original, setOf("img_7"))
        assertFalse(guard.allows(cached, MediaAccessLevel.PARTIAL))
        guard.verify(guard.scope, setOf("img_8"))
        assertFalse(guard.allows(cached, MediaAccessLevel.PARTIAL))
        guard.refresh(MediaAccessLevel.FULL)
        guard.verify(guard.scope, setOf("img_7"))
        assertTrue(guard.allows(cached, MediaAccessLevel.FULL))
        assertFalse(guard.allows(cached, MediaAccessLevel.NONE))
        assertTrue(guard.allows(cached.copy(isSample = true), MediaAccessLevel.NONE))
    }

    private fun repository(query: MediaCollectionQuery) =
        PhotoRepository(db.flipYearDao(), LocalMediaScanner(app, query), BatchMediaEditor(app))
}
