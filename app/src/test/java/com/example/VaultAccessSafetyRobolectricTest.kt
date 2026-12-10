package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.MediaAccessLevel
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.ui.FlipYearUiState
import com.example.ui.screens.TrashVaultScreen
import com.example.ui.theme.FlipYearTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rCN-w411dp-h891dp-420dpi")
class VaultAccessSafetyRobolectricTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun partialAccessBlocksPermanentDeviceDeletionWithoutBlockingRestore() {
        var access by mutableStateOf(MediaAccessLevel.PARTIAL)
        var restored = false
        var submitted = false
        val staged = PhotoItemEntity(
            id = 123L, year = 2026, month = 12, day = 10, takenAtMillis = 1796864812000L,
            fileSizeBytes = 2_048L, widthPx = 480, heightPx = 320, status = PhotoStatus.TRASHED.name,
            isSample = false, contentUri = "content://media/external_primary/images/media/123"
        )
        compose.setContent {
            FlipYearTheme {
                TrashVaultScreen(
                    uiState = FlipYearUiState(isLoading = false, trashedPhotos = listOf(staged), mediaAccessLevel = access),
                    onRestorePhoto = { restored = it.id == staged.id },
                    onRestoreAll = {},
                    onConfirmPurgeTargets = { submitted = it.map { row -> row.id } == listOf(staged.id) }
                )
            }
        }
        compose.onNodeWithTag("restore_photo_123").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(true, restored) }
        compose.onNodeWithTag("vault_purge_button").performClick()
        compose.onNodeWithTag("vault_purge_full_access_required", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("vault_dialog_confirm_purge").assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(false, submitted)
            access = MediaAccessLevel.FULL
        }
        compose.onNodeWithTag("vault_dialog_confirm_purge").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(true, submitted) }
    }
}
