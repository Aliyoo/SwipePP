package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import com.example.data.PhotoItemEntity
import com.example.data.SimilarityEdgeEntity
import com.example.data.SimilarityGroupEntity
import com.example.ui.FlipYearUiState
import com.example.ui.domain.LibraryDerivationEngine
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.gallery.similarityComparisonTargets
import com.example.ui.screens.gallery.similarityPreviewPhotos
import com.example.ui.theme.FlipYearTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rCN-w411dp-h891dp-420dpi")
class GallerySimilarityEditorialTest {
    @get:Rule val composeRule = createComposeRule()

    private fun sample(id: Long, favorite: Boolean = false) = PhotoItemEntity(
        id = id, year = 2023, month = 12, day = 18, takenAtMillis = 1702871670000L + id * 1000,
        fileSizeBytes = 2000000L + id, widthPx = 4000, heightPx = 3000,
        drawableName = "img_photo_alps", isFavorite = favorite
    )
    private val group = SimilarityGroupEntity("synthetic", 1, 2, "1,2,3,4", 4, 8000010, 0)
    private val direct = listOf(SimilarityEdgeEntity(group.groupId, 2, 1, 0.99f),
        SimilarityEdgeEntity(group.groupId, 2, 4, 0.99f))

    @Test
    fun previewUsesRepresentativeThenDistinctAccessibleGroupMembers() {
        val photos = listOf(sample(1), sample(2), sample(3), sample(4))
        assertEquals(listOf(2L, 1L, 3L), similarityPreviewPhotos(group, photos.associateBy { it.id }).map { it.id })
        assertEquals(listOf(1L, 4L),
            similarityPreviewPhotos(group.copy(photoIdsCsv = "1,1,2,4,garbage"), photos
                .filter { it.id in setOf(1L, 4L) }.associateBy { it.id }).map { it.id })
    }

    @Test
    fun onlyDirectUnprotectedItemsAreDefaultTargetsEvenAfterExplicitOverrides() {
        val ids = listOf(1L, 2L, 3L, 4L)
        assertEquals(setOf(1L), similarityComparisonTargets(ids, 2L, direct, setOf(4L), emptyMap()))
        assertEquals(setOf(3L), similarityComparisonTargets(ids, 2L, direct, setOf(4L),
            mapOf(1L to false, 2L to true, 3L to true, 4L to true, 99L to true)))
    }

    @Test
    fun galleryShowsCompareMontageNotGridAndHonorsComparisonTargetsAt150Percent() {
        val photos = listOf(sample(1), sample(2), sample(3), sample(4, favorite = true))
        val state = FlipYearUiState(
            isLoading = false, allPhotos = photos, allAccessiblePhotos = photos,
            similarityGroups = listOf(group), similarityEdges = direct,
            galleryEntries = LibraryDerivationEngine.buildGalleryEntries(photos)
        )
        var submitted: Pair<Long, Set<Long>>? = null
        composeRule.setContent {
            FlipYearTheme {
                val density = LocalDensity.current.density
                CompositionLocalProvider(LocalDensity provides Density(density, 1.5f)) {
                    GalleryScreen(
                        uiState = state, onSelectBestInBurst = { _, _ -> }, onKeepBestInBurst = { _, _ -> },
                        onKeepPhoto = { _, _ -> }, onTrashPhoto = {}, onLoadDemoArchive = {},
                        onKeepOnlySimilarPhoto = { members, keep -> submitted = keep.id to members.mapTo(hashSetOf()) { it.id } }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("gallery_special_filter_button").performClick()
        composeRule.onNodeWithTag("gallery_quick_similar_photos").performClick()
        composeRule.onNodeWithTag("gallery_similarity_counts").assertTextEquals("1 组 / 4 张")
        composeRule.onNodeWithTag("gallery_zoom_tier_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("active_filter_smart").assertDoesNotExist()
        composeRule.onNodeWithTag("similarity_preview_synthetic_2", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("similarity_group_synthetic").performClick()
        composeRule.onNodeWithTag("gallery_similarity_compare_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("deco_drawer_drag_handle", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_similar_selection_button").assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertEquals(2L to setOf(1L, 2L), submitted) }
    }
}
