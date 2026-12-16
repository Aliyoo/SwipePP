package com.example

import android.Manifest
import android.content.ContentValues
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.LocalMediaScanner
import com.example.data.MediaAccessLevel
import com.example.data.SystemMediaState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.TIRAMISU)
class MediaStoreIdentityTest {
    @Test
    fun verifiesPublishedImageTrashRestoreAndAbsenceAgainstTheSameVolume() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val resolver = context.contentResolver
        val scanner = LocalMediaScanner(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val accessBefore = scanner.checkMediaAccess()
            if (accessBefore == MediaAccessLevel.NONE) {
                instrumentation.uiAutomation.grantRuntimePermission(
                    context.packageName, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                )
                assertEquals(MediaAccessLevel.PARTIAL, scanner.checkMediaAccess())
            } else {
                // CI always installs into a clean emulator, so unexpected pre-grants must not mask this check.
                val cleanInstallRequired = InstrumentationRegistry.getArguments().getString("requireFreshMediaPermissions")
                if (cleanInstallRequired == "true") assertEquals(MediaAccessLevel.NONE, accessBefore)
            }
        }
        for (permission in listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, permission)
        }
        assertEquals(MediaAccessLevel.FULL, scanner.checkMediaAccess())
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = requireNotNull(resolver.insert(collection, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "SwipePP-test-${UUID.randomUUID()}.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }))
        var deleted = false
        try {
            val fixture = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            requireNotNull(resolver.openOutputStream(uri)).use { check(fixture.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
            fixture.recycle()
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            val row = scanner.scanAllLocalPhotosAndVideos().single { it.contentUri == uri.toString() }
            assertEquals(scanner.publishedImageKey(uri), row.mediaStoreKey)
            assertEquals(SystemMediaState.ACTIVE, scanner.querySystemMediaState(row))
            assertEquals(SystemMediaState.UNKNOWN, scanner.querySystemMediaState(row.copy(mediaStoreKey = row.mediaStoreKey + "-old")))
            for ((flag, state) in listOf(1 to SystemMediaState.TRASHED, 0 to SystemMediaState.ACTIVE)) {
                assertEquals(1, resolver.update(uri, ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_TRASHED, flag)
                }, null, null))
                assertEquals(state, scanner.querySystemMediaState(row))
            }
            deleted = resolver.delete(uri, null, null) == 1
            assertEquals(true, deleted)
            assertEquals(SystemMediaState.ABSENT, scanner.querySystemMediaState(row))
        } finally {
            if (!deleted) runCatching { resolver.delete(uri, null, null) }
        }
        Unit
    }
}
