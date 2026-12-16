package com.example

import com.example.data.MediaSubtype
import com.example.data.PhotoItemEntity
import com.example.data.SimilarityGroupEntity
import com.example.ui.GalleryEntry
import com.example.ui.components.GallerySmartFilter
import com.example.ui.domain.LibraryDerivationEngine
import com.example.ui.screens.filterGalleryEntriesBySmartAndAlbum
import com.example.ui.screens.galleryCleanupPhotoIds
import com.example.ui.screens.galleryGridColumnsForLayout
import com.example.ui.screens.gallery.similarityGroupSignature
import com.example.ui.screens.isBlurryOrLowQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryP0FiltersAndSimilarityTest {

    private fun photo(
        id: Long,
        visualVariant: String = "CRISP",
        qualityScore: Int = 82,
        isVideo: Boolean = false,
        fileSizeBytes: Long = 1_500_000L,
        mediaSubtype: String = MediaSubtype.STANDARD.name,
        burstGroupId: String? = null,
        isBestInStack: Boolean = false,
        bestInStackUserPinned: Boolean = false
    ) = PhotoItemEntity(
        id = id,
        year = 2026,
        month = 5,
        day = 12,
        takenAtMillis = 1_778_544_000_000L + id * 1_000L,
        fileSizeBytes = fileSizeBytes,
        widthPx = 3000,
        heightPx = 4000,
        qualityScore = qualityScore,
        visualVariant = visualVariant,
        mediaType = if (isVideo) "VIDEO" else "IMAGE",
        mediaSubtype = mediaSubtype,
        burstGroupId = burstGroupId,
        isBestInStack = isBestInStack,
        bestInStackUserPinned = bestInStackUserPinned
    )

    @Test
    fun isBlurryOrLowQualityMatchesVariantsAndLowScoresOnlyForPhotos() {
        assertTrue(photo(1, visualVariant = "BLURRY", qualityScore = 70).isBlurryOrLowQuality())
        assertTrue(photo(2, visualVariant = "DARK", qualityScore = 70).isBlurryOrLowQuality())
        assertTrue(photo(3, visualVariant = "OVEREXPOSED", qualityScore = 70).isBlurryOrLowQuality())
        assertTrue(photo(4, visualVariant = "CRISP", qualityScore = 45).isBlurryOrLowQuality())
        assertFalse(photo(5, visualVariant = "CRISP", qualityScore = 72).isBlurryOrLowQuality())
        assertFalse(photo(6, visualVariant = "BLURRY", qualityScore = 30, isVideo = true).isBlurryOrLowQuality())
    }

    @Test
    fun similarityGroupSignatureNormalizesOrderAndChangesWhenMemberAdded() {
        val g1 = SimilarityGroupEntity(
            groupId = "g1",
            algorithmVersion = 1,
            representativePhotoId = 20L,
            photoIdsCsv = "30, 10, 20, 10",
            photoCount = 3,
            totalBytes = 100L,
            updatedAtMillis = 0L
        )
        val g2 = g1.copy(groupId = "g2", photoIdsCsv = "10,20,30")
        val g3 = g1.copy(groupId = "g3", photoIdsCsv = "10,20,30,40", photoCount = 4)

        assertEquals("10,20,30", similarityGroupSignature(g1))
        assertEquals(similarityGroupSignature(g1), similarityGroupSignature(g2))
        assertNotEquals(similarityGroupSignature(g1), similarityGroupSignature(g3))
    }

    @Test
    fun blurryBurstFilterKeepsCleanupScopeToMatchedFramesOnly() {
        val blurry = photo(1, visualVariant = "BLURRY", qualityScore = 42, burstGroupId = "b1")
        val clear = photo(2, visualVariant = "CRISP", qualityScore = 92, burstGroupId = "b1", isBestInStack = true)
        val burst = GalleryEntry.Burst(groupId = "b1", photos = listOf(blurry, clear), bestPhoto = clear)

        val filtered = filterGalleryEntriesBySmartAndAlbum(
            allEntries = listOf(burst),
            smartFilter = GallerySmartFilter.BLURRY_LOW_QUALITY,
            selectedAlbum = null
        )

        val filteredBurst = filtered.single() as GalleryEntry.Burst
        assertEquals(setOf(1L), filteredBurst.searchMatchedPhotoIds)
        assertEquals(setOf(1L), galleryCleanupPhotoIds(filtered, inaccessibleBurstIds = emptySet()))
    }

    @Test
    fun burstBestSelectionIgnoresStaleAutoFlagButPreservesUserPin() {
        val staleAutoBest = photo(1, qualityScore = 48, burstGroupId = "b1", isBestInStack = true)
        val sharp = photo(2, qualityScore = 91, burstGroupId = "b1")
        assertEquals(2L, LibraryDerivationEngine.selectBurstBestPhoto(listOf(staleAutoBest, sharp)).id)

        val userPinned = staleAutoBest.copy(bestInStackUserPinned = true)
        assertEquals(1L, LibraryDerivationEngine.selectBurstBestPhoto(listOf(userPinned, sharp)).id)
    }

    @Test
    fun galleryGridReducesColumnsForNarrowScreensAndLargeText() {
        assertEquals(2, galleryGridColumnsForLayout(preferredColumns = 4, availableWidthDp = 359f, fontScale = 1f))
        assertEquals(2, galleryGridColumnsForLayout(preferredColumns = 4, availableWidthDp = 600f, fontScale = 1.3f))
        assertEquals(3, galleryGridColumnsForLayout(preferredColumns = 4, availableWidthDp = 390f, fontScale = 1f))
        assertEquals(4, galleryGridColumnsForLayout(preferredColumns = 4, availableWidthDp = 600f, fontScale = 1f))
    }
}
