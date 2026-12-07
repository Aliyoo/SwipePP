package com.example

import com.example.data.PhotoItemEntity
import com.example.data.SubjectClusterPhotoRow
import com.example.ui.screens.groupSubjectClusterPhotos
import org.junit.Assert.assertEquals
import org.junit.Test

class SubjectAlbumsGroupingTest {
    @Test
    fun groupsRowsByClusterAndNumbersKindsIndependently() {
        val rows = listOf(
            row(clusterId = 10, kind = "PET", photoId = 2, coverPhotoId = 2),
            row(clusterId = 1, kind = "PERSON", photoId = 1, coverPhotoId = 99),
            row(clusterId = 11, kind = "PET", photoId = 3, coverPhotoId = 3),
            row(clusterId = 2, kind = "PERSON", photoId = 4, coverPhotoId = 4)
        )

        val albums = groupSubjectClusterPhotos(rows)

        assertEquals(listOf(10L, 1L, 11L, 2L), albums.map { it.clusterId })
        assertEquals(listOf(1, 1, 2, 2), albums.map { it.kindOrdinal })
        assertEquals(1L, albums[1].coverPhoto.id)
    }

    private fun row(clusterId: Long, kind: String, photoId: Long, coverPhotoId: Long) = SubjectClusterPhotoRow(
        clusterId = clusterId,
        clusterKind = kind,
        coverPhotoId = coverPhotoId,
        clusterItemCount = 1,
        photo = photo(photoId)
    )

    private fun photo(id: Long) = PhotoItemEntity(
        id = id,
        mediaStoreKey = "sample|$id",
        year = 2024,
        month = 1,
        day = 1,
        takenAtMillis = id,
        fileSizeBytes = 100,
        widthPx = 200,
        heightPx = 200,
        drawableName = "sample_$id",
        isSample = true
    )
}
