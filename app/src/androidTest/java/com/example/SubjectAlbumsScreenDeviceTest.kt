package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.PhotoItemEntity
import com.example.data.SubjectClusterPhotoRow
import com.example.ui.screens.SubjectAlbumsScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SubjectAlbumsScreenDeviceTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun opensClusterDetailAndReadOnlyLightbox() {
        compose.setContent {
            SubjectAlbumsScreen(rows = fakeRows(), onBack = {})
        }

        await("subject_album_card_11").performClick()
        await("subject_album_detail_grid")
        await("subject_album_photo_1").performClick()
        await("photo_detail_lightbox")
        await("lightbox_close_button").performClick()
        await("subject_album_detail_grid")
    }

    private fun await(tag: String): androidx.compose.ui.test.SemanticsNodeInteraction {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
        return compose.onNodeWithTag(tag).assertIsDisplayed()
    }

    private fun fakeRows(): List<SubjectClusterPhotoRow> = listOf(
        row(11, "PERSON", 1, "img_photo_kyoto"),
        row(11, "PERSON", 2, "img_photo_alps"),
        row(12, "PET", 3, "img_photo_cafe")
    )

    private fun row(clusterId: Long, kind: String, photoId: Long, drawable: String) = SubjectClusterPhotoRow(
        clusterId = clusterId,
        clusterKind = kind,
        coverPhotoId = photoId,
        clusterItemCount = 2,
        photo = PhotoItemEntity(
            id = photoId,
            mediaStoreKey = "sample|$photoId",
            year = 2024,
            month = 1,
            day = 1,
            takenAtMillis = photoId,
            fileSizeBytes = 100,
            widthPx = 200,
            heightPx = 200,
            drawableName = drawable,
            status = "KEPT",
            isSample = true
        )
    )
}
