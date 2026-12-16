package com.example.ui

internal enum class GallerySearchNotice { NONE, SEARCHING, CHECKING_ACCESS, PARTIAL_NO_MATCH, NO_INDEX, QUERY_UNAVAILABLE }

internal fun gallerySearchNotice(result: SemanticSearchResult): GallerySearchNotice = when {
    result.textModelUnavailable || result.status == SemanticSearchStatus.INDEX_FAILED ->
        GallerySearchNotice.QUERY_UNAVAILABLE
    result.status == SemanticSearchStatus.SEARCHING -> GallerySearchNotice.SEARCHING
    result.status == SemanticSearchStatus.CHECKING_ACCESS -> GallerySearchNotice.CHECKING_ACCESS
    result.status == SemanticSearchStatus.NO_INDEX -> GallerySearchNotice.NO_INDEX
    result.status == SemanticSearchStatus.EMPTY_NO_MATCH && result.indexedCount < result.totalCount ->
        GallerySearchNotice.PARTIAL_NO_MATCH
    else -> GallerySearchNotice.NONE
}

internal enum class OnlineMapRecovery { NONE, OFFLINE, ALL_FAILED }

internal fun onlineMapRecovery(
    usesOnlineTiles: Boolean,
    networkAvailable: Boolean,
    loaded: Int,
    failed: Int,
    pending: Int
): OnlineMapRecovery = when {
    !usesOnlineTiles || loaded > 0 -> OnlineMapRecovery.NONE
    !networkAvailable -> OnlineMapRecovery.OFFLINE
    failed > 0 && pending == 0 -> OnlineMapRecovery.ALL_FAILED
    else -> OnlineMapRecovery.NONE
}
