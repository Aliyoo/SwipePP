package com.example

import com.example.ui.GallerySearchNotice
import com.example.ui.OnlineMapRecovery
import com.example.ui.SemanticSearchResult
import com.example.ui.SemanticSearchStatus
import com.example.ui.gallerySearchNotice
import com.example.ui.onlineMapRecovery
import org.junit.Assert.assertEquals
import org.junit.Test

class ContextualRecoveryTest {
    @Test fun usableSearchResultsStayQuietWithIncompleteCoverage() {
        val result = SemanticSearchResult(
            status = SemanticSearchStatus.READY,
            matches = mapOf(1L to 0.6f),
            indexedCount = 10872,
            totalCount = 10913,
            pendingCount = 41
        )
        assertEquals(GallerySearchNotice.NONE, gallerySearchNotice(result))
    }

    @Test fun partialNoMatchesUsesOnlyContext() {
        val result = SemanticSearchResult(SemanticSearchStatus.EMPTY_NO_MATCH, indexedCount = 7, totalCount = 9)
        assertEquals(GallerySearchNotice.PARTIAL_NO_MATCH, gallerySearchNotice(result))
        assertEquals(GallerySearchNotice.NONE, gallerySearchNotice(result.copy(indexedCount = 9)))
    }

    @Test fun realSearchFailureRetainsRecovery() {
        assertEquals(GallerySearchNotice.QUERY_UNAVAILABLE, gallerySearchNotice(SemanticSearchResult(SemanticSearchStatus.INDEX_FAILED)))
        assertEquals(GallerySearchNotice.QUERY_UNAVAILABLE, gallerySearchNotice(SemanticSearchResult(textModelUnavailable = true)))
        assertEquals(GallerySearchNotice.NO_INDEX, gallerySearchNotice(SemanticSearchResult(SemanticSearchStatus.NO_INDEX)))
        assertEquals(GallerySearchNotice.SEARCHING, gallerySearchNotice(SemanticSearchResult(SemanticSearchStatus.SEARCHING)))
    }

    @Test fun partialMapFailureDoesNotInterruptAnUsableMap() {
        assertEquals(OnlineMapRecovery.NONE, onlineMapRecovery(true, true, loaded = 3, failed = 1, pending = 0))
        assertEquals(OnlineMapRecovery.NONE, onlineMapRecovery(true, false, loaded = 1, failed = 0, pending = 2))
    }

    @Test fun mapRecoveryOnlyWhenMapCannotRender() {
        assertEquals(OnlineMapRecovery.ALL_FAILED, onlineMapRecovery(true, true, 0, 4, 0))
        assertEquals(OnlineMapRecovery.NONE, onlineMapRecovery(true, true, 0, 2, 2))
        assertEquals(OnlineMapRecovery.OFFLINE, onlineMapRecovery(true, false, 0, 0, 4))
        assertEquals(OnlineMapRecovery.NONE, onlineMapRecovery(false, false, 0, 4, 0))
    }
}
