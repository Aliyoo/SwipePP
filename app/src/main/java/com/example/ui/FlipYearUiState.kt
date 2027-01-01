package com.example.ui

import com.example.R
import android.app.PendingIntent
import androidx.compose.runtime.Immutable
import com.example.data.CleanupSessionCardEntity
import com.example.data.CleanupSessionEntity
import com.example.data.CleanupStatsEntity
import com.example.data.CollageBackdropStyle
import com.example.data.CollageSlotTransform
import com.example.data.MediaAccessLevel
import com.example.data.MonthStampEntity
import com.example.data.PhotoItemEntity
import com.example.data.RecommendationFeedbackEntity
import com.example.data.SimilarityEdgeEntity
import com.example.data.SimilarityEngineSource
import com.example.data.SimilarityGroupEntity
import com.example.data.SimilaritySensitivity
import com.example.data.YearbookCoverMode
import com.example.ui.components.TimelineClusterLayout
import com.example.ui.theme.TimelineSortOrder

enum class MediaFilter(val label: String) {
    ALL("全部"),
    PHOTOS("照片"),
    VIDEOS("视频")
}

@Immutable
data class YearbookSummary(
    val year: Int,
    val coverPhoto: PhotoItemEntity?,
    val coverSlides: List<PhotoItemEntity> = listOfNotNull(coverPhoto),
    val coverMode: YearbookCoverMode = YearbookCoverMode.SMART_CAROUSEL,
    val coverIntervalSeconds: Int = YearbookCoverCurator.DEFAULT_INTERVAL_SECONDS,
    val customCoverPhotoIds: List<Long> = emptyList(),
    val effectiveIsCollage: Boolean = false,
    val collageTemplateId: String = "diag_quad_4",
    val collageSpacingDp: Float = 4f,
    val collageBackdrop: CollageBackdropStyle = CollageBackdropStyle.EDITION,
    val collageSlotTransforms: List<CollageSlotTransform> = emptyList(),
    val totalPhotos: Int,
    val videoCount: Int,
    val unreviewedCount: Int,
    val keptCount: Int,
    val trashedCount: Int,
    val cleanedMonthsCount: Int,
    val totalMonthsCount: Int,
    val reclaimableBytes: Long,
    val editionIndex: Int,
    val favoriteCount: Int = 0
) {
    val progressFraction: Float
        get() = if (totalPhotos == 0) 1f else ((totalPhotos - unreviewedCount).toFloat() / totalPhotos.toFloat()).coerceIn(0f, 1f)
}

@Immutable
data class AnnualTreasureMonthGroup(
    val month: Int,
    val photos: List<PhotoItemEntity>
)


@Immutable
data class TreasureRecommendation(
    val photo: PhotoItemEntity,
    val score: Int,
    val reason: String
)

@Immutable
data class MonthPageModel(
    val year: Int,
    val month: Int,
    val photos: List<PhotoItemEntity>,
    val photosByDay: Map<Int, List<PhotoItemEntity>>,
    val cleanedDays: Set<Int>,
    val totalPhotos: Int,
    val videoCount: Int,
    val unreviewedCount: Int,
    val keptCount: Int,
    val trashedCount: Int,
    val burstGroupCount: Int,
    val reclaimableBytes: Long,
    val stamp: MonthStampEntity?,
    val coverPhoto: PhotoItemEntity?
) {
    val isCleaned: Boolean
        get() = stamp != null || (totalPhotos > 0 && unreviewedCount == 0)
}

@Immutable
sealed interface CleanupCardItem {
    val stableKey: String
    val primaryPhoto: PhotoItemEntity
    val totalBytes: Long

    @Immutable
    data class SinglePhoto(
        val photo: PhotoItemEntity
    ) : CleanupCardItem {
        override val stableKey: String = "single_${photo.id}"
        override val primaryPhoto: PhotoItemEntity = photo
        override val totalBytes: Long = photo.fileSizeBytes
    }

    @Immutable
    data class BurstStack(
        val groupId: String,
        val photos: List<PhotoItemEntity>,
        val bestPhoto: PhotoItemEntity
    ) : CleanupCardItem {
        override val stableKey: String = "burst_$groupId"
        override val primaryPhoto: PhotoItemEntity = bestPhoto
        override val totalBytes: Long = photos.sumOf { it.fileSizeBytes }
        val nonBestBytes: Long
            get() = photos.filter { it.id != bestPhoto.id }.sumOf { it.fileSizeBytes }
    }
}

@Immutable
data class LocationCluster(
    val locationName: String,
    val latitude: Double,
    val longitude: Double,
    val photos: List<PhotoItemEntity>,
    val coverPhoto: PhotoItemEntity,
    val unreviewedCount: Int,
    val totalBytes: Long
)

data class UndoSnapshot(
    val id: Long = System.nanoTime(),
    val photoStates: List<PhotoStateBackup>,
    val description: String,
    val actionLabel: String = "撤销",
    val cardKey: String? = null,
    val cleanerSessionId: String? = null,
    val undoScope: String? = null
)

@Immutable
data class SnackbarMessage(
    val id: Long = System.nanoTime(),
    val text: String,
    val undoLabel: String? = null,
    val undoSnapshot: UndoSnapshot? = null,
    val durationMs: Long = if (undoSnapshot != null) 4500L else 2800L,
    val visibleOverMedia: Boolean = true
)

enum class CleanerEntrySource(val routeKey: String, val backLabelRes: Int, val perPhoto: Boolean = false) {
    FLIPBOOK("flipbook", R.string.flipbook_back_calendar),
    BOOKSHELF("bookshelf", R.string.cleanup_back_bookshelf),
    MAP("map", R.string.cleanup_back_map),
    GALLERY("gallery", R.string.cleanup_back_gallery),
    // The persisted source preserves the card shape and keeps comparison tasks
    // distinct from ordinary gallery/month tasks containing the very same IDs.
    GALLERY_COMPARE("gallery_compare", R.string.cleanup_back_gallery, true),
    FLIPBOOK_COMPARE("flipbook_compare", R.string.cleanup_back_chapter, true);

    companion object {
        fun fromRouteKey(key: String?): CleanerEntrySource =
            entries.firstOrNull { it.routeKey == key } ?: BOOKSHELF
    }
}

data class PhotoStateBackup(
    val photoId: Long,
    val year: Int,
    val month: Int,
    val previousStatus: String,
    val previousFavorite: Boolean,
    val previousFavoritedAtMillis: Long? = null,
    val previousBucketName: String? = null,
    val restoreLocation: Boolean = false,
    val previousLocationName: String? = null,
    val previousLatitude: Double? = null,
    val previousLongitude: Double? = null,
    val previousGpsScanned: Boolean = false,
    val favoriteTouched: Boolean = false,
    // Status-only cleanup did not move the photo; undo must not overwrite a later album move.
    val preserveOrganizationOnUndo: Boolean = false
)

data class PendingFavoriteConsent(
    val pendingIntent: PendingIntent,
    val onApproved: suspend () -> Unit,
    val onCancelled: () -> Unit
)

@Immutable
sealed interface GalleryEntry {
    val stableKey: String
    val latestTimestamp: Long
    val primaryPhoto: PhotoItemEntity

    @Immutable
    data class Single(
        val photo: PhotoItemEntity
    ) : GalleryEntry {
        override val stableKey: String = "gal_single_${photo.id}"
        override val latestTimestamp: Long = photo.takenAtMillis
        override val primaryPhoto: PhotoItemEntity = photo
    }

    @Immutable
    data class Burst(
        val groupId: String,
        val photos: List<PhotoItemEntity>,
        val bestPhoto: PhotoItemEntity,
        val preferredRepresentativePhotoId: Long? = null,
        val searchMatchedPhotoIds: Set<Long>? = null
    ) : GalleryEntry {
        override val stableKey: String = "gal_burst_$groupId"
        override val latestTimestamp: Long = photos.maxOf { it.takenAtMillis }
        override val primaryPhoto: PhotoItemEntity = bestPhoto
        val totalBytes: Long = photos.sumOf { it.fileSizeBytes }
        val nonBestBytes: Long = photos.filter { it.id != bestPhoto.id }.sumOf { it.fileSizeBytes }
        val spanSeconds: Long = ((photos.maxOf { it.takenAtMillis } - photos.minOf { it.takenAtMillis }) / 1000L).coerceAtLeast(1L)
        val representativePhoto: PhotoItemEntity
            get() {
                preferredRepresentativePhotoId?.let { preferredId ->
                    photos.firstOrNull { it.id == preferredId }?.let { return it }
                }
                val treasured = photos.filter { it.isFavorite }
                if (treasured.isEmpty()) return bestPhoto
                return treasured.firstOrNull { it.id == bestPhoto.id }
                    ?: treasured.maxWithOrNull(
                        compareBy<PhotoItemEntity> { it.qualityScore }.thenBy { it.takenAtMillis }
                    )
                    ?: bestPhoto
            }
    }
}

internal fun filterTreasuredGalleryEntries(entries: List<GalleryEntry>): List<GalleryEntry> {
    return entries.mapNotNull { entry ->
        when (entry) {
            is GalleryEntry.Single -> entry.takeIf { it.photo.isFavorite }
            is GalleryEntry.Burst -> {
                val treasuredPhotos = entry.photos.filter { it.isFavorite }
                if (treasuredPhotos.isEmpty()) {
                    null
                } else {
                    entry.copy(
                        photos = treasuredPhotos,
                        bestPhoto = entry.bestPhoto.takeIf { it.isFavorite } ?: treasuredPhotos.first()
                    )
                }
            }
        }
    }
}

const val UNLOCATED_LOCATION_KEY = "__UNLOCATED__"

@Immutable
data class CustomCleanerSession(
    val title: String,
    val photoIds: Set<Long>,
    val includeReviewed: Boolean = true
)

@Immutable
data class CleanerSessionSpec(
    val title: String,
    val source: CleanerEntrySource,
    val year: Int? = null,
    val month: Int? = null,
    val day: Int? = null,
    val locationKey: String? = null,
    val includeReviewed: Boolean = false,
    val isCustom: Boolean = false,
    val customPhotoIds: Set<Long> = emptySet()
) {
    fun matches(session: CleanupSessionEntity): Boolean {
        return year == session.year &&
            month == session.month &&
            day == session.day &&
            source.routeKey == session.source &&
            locationKey == session.locationKey &&
            includeReviewed == session.includeReviewed &&
            isCustom == session.isCustom &&
            (!isCustom || customPhotoIds == session.customPhotoIds)
    }

    fun toEntity(sessionId: String, nowMillis: Long): CleanupSessionEntity = CleanupSessionEntity(
        sessionId = sessionId,
        title = title,
        source = source.routeKey,
        year = year,
        month = month,
        day = day,
        locationKey = locationKey,
        includeReviewed = includeReviewed,
        isCustom = isCustom,
        customPhotoIdsCsv = customPhotoIds.sorted().joinToString(","),
        createdAtMillis = nowMillis,
        updatedAtMillis = nowMillis
    )
}

@Immutable
data class ActiveCleanerSession(
    val entity: CleanupSessionEntity,
    val cards: List<CleanupSessionCardEntity>
) {
    val sessionId: String get() = entity.sessionId
    val title: String get() = entity.title
    val processedCount: Int get() = cards.count { it.processed }
    val remainingCount: Int get() = cards.count { !it.processed }
    val totalCount: Int get() = cards.size

    val spec: CleanerSessionSpec
        get() = CleanerSessionSpec(
            title = entity.title,
            source = CleanerEntrySource.fromRouteKey(entity.source),
            year = entity.year,
            month = entity.month,
            day = entity.day,
            locationKey = entity.locationKey,
            includeReviewed = entity.includeReviewed,
            isCustom = entity.isCustom,
            customPhotoIds = entity.customPhotoIds
        )
}

fun restoreCleanerQueueOrder(
    session: ActiveCleanerSession,
    currentQueue: List<CleanupCardItem>
): List<CleanupCardItem> {
    if (session.cards.isEmpty() || currentQueue.isEmpty()) return emptyList()
    val currentByKey = currentQueue.associateBy { it.stableKey }
    return session.cards
        .filter { !it.processed }
        .mapNotNull { currentByKey[it.cardKey] }
}

internal fun cleanupQueuePhotoIds(queue: List<CleanupCardItem>): Set<Long> = buildSet {
    queue.forEach { item ->
        when (item) {
            is CleanupCardItem.SinglePhoto -> add(item.photo.id)
            is CleanupCardItem.BurstStack -> item.photos.forEach { add(it.id) }
        }
    }
}

internal fun filterCleanupQueueByScope(
    queue: List<CleanupCardItem>,
    day: Int?,
    mediaFilter: MediaFilter
): List<CleanupCardItem> {
    fun matches(photo: PhotoItemEntity): Boolean =
        (day == null || photo.day == day) && when (mediaFilter) {
            MediaFilter.ALL -> true
            MediaFilter.PHOTOS -> !photo.isVideo
            MediaFilter.VIDEOS -> photo.isVideo
        }

    return queue.mapNotNull { item ->
        when (item) {
            is CleanupCardItem.SinglePhoto -> item.takeIf { matches(it.photo) }
            is CleanupCardItem.BurstStack -> {
                val members = item.photos.filter(::matches)
                when (members.size) {
                    0 -> null
                    1 -> CleanupCardItem.SinglePhoto(members.single())
                    else -> item.copy(
                        photos = members,
                        bestPhoto = members.firstOrNull { it.id == item.bestPhoto.id } ?: members.first()
                    )
                }
            }
        }
    }
}

/** A new cleanup session carries the exact confirmed media IDs, even for year/month/place scopes. */
internal fun freezeCleanerSessionSpec(
    spec: CleanerSessionSpec,
    queue: List<CleanupCardItem>
): CleanerSessionSpec = spec.copy(
    isCustom = true,
    customPhotoIds = cleanupQueuePhotoIds(queue)
)

@Immutable
data class PrecomputedGalleryIndex(
    val sourceEntries: List<GalleryEntry> = emptyList(),
    val existingAlbums: List<String> = emptyList(),
    val burstEntries: List<GalleryEntry.Burst> = emptyList(),
    val treasuredEntries: List<GalleryEntry> = emptyList(),
    val largePhotoEntries: List<GalleryEntry> = emptyList(),
    val missingLocationEntries: List<GalleryEntry> = emptyList(),
    val extractedKeywordTags: List<String> = emptyList(),
    val defaultClusterLayout: TimelineClusterLayout = TimelineClusterLayout(emptyList(), emptyList())
) {
    fun matches(entries: List<GalleryEntry>): Boolean = sourceEntries === entries

    companion object {
        val EMPTY = PrecomputedGalleryIndex()
    }
}

@Immutable
data class TreasureGalleryRequest(
    val year: Int? = null,
    val month: Int? = null,
    val requestId: Long = 0L
)

@Immutable
data class CleanerMutationRejection(
    val cardKey: String,
    val requestId: Long = 0L
)

@Immutable
data class CleanerSessionUndoNotice(
    val sessionId: String,
    val cardKey: String,
    val requestId: Long = 0L
)

enum class ScanErrorKind {
    PERMISSION_NONE,
    PERMISSION_PARTIAL,
    IMAGE_QUERY_FAILED,
    VIDEO_QUERY_FAILED,
    QUERY_FAILED,
    IO_FAILED,
    COMPRESSION_RECOVERY_FAILED,
    TRASH_RECONCILIATION_FAILED,
    UNKNOWN
}

@Immutable
data class ScanErrorState(
    val kind: ScanErrorKind,
    val detail: String? = null,
    val occurredAtMillis: Long = 0L
)

enum class BackgroundWorkKind {
    GPS,
    SMART_TAGS,
    MEDIA_PROBE,
    OCR_TEXT
}

@Immutable
data class BackgroundWorkFailure(
    val kind: BackgroundWorkKind,
    val failedCount: Int,
    val lastError: String,
    val occurredAtMillis: Long
)

@Immutable
data class FlipYearUiState(
    val accessEpoch: Long = -1,
    val isLoading: Boolean = true,
    val isScanningDevice: Boolean = false,
    val scanError: ScanErrorState? = null,
    val isIndexingGps: Boolean = false,
    val gpsIndexedCount: Int = 0,
    val gpsTotalCount: Int = 0,
    val mediaAccessLevel: MediaAccessLevel = MediaAccessLevel.NONE,
    val hasMediaLocationPermission: Boolean = true,
    val mediaFilter: MediaFilter = MediaFilter.ALL,
    val timelineSortOrder: TimelineSortOrder = TimelineSortOrder.NEWEST_FIRST,
    val allPhotos: List<PhotoItemEntity> = emptyList(),
    val allAccessiblePhotos: List<PhotoItemEntity> = emptyList(),
    val recommendationFeedback: List<RecommendationFeedbackEntity> = emptyList(),
    val similarityGroups: List<SimilarityGroupEntity> = emptyList(),
    val similarityEdges: List<SimilarityEdgeEntity> = emptyList(),
    val galleryEntries: List<GalleryEntry> = emptyList(),
    val galleryIndex: PrecomputedGalleryIndex = PrecomputedGalleryIndex.EMPTY,
    val yearbooks: List<YearbookSummary> = emptyList(),
    val monthStamps: Map<String, MonthStampEntity> = emptyMap(),
    val trashedPhotos: List<PhotoItemEntity> = emptyList(),
    val locationClusters: List<LocationCluster> = emptyList(),
    val unlocatedPhotos: List<PhotoItemEntity> = emptyList(),
    val stats: CleanupStatsEntity = CleanupStatsEntity(),
    val totalImageCount: Int = 0,
    val totalVideoCount: Int = 0,
    val hasDeviceMedia: Boolean = false,
    val hasSamplePhotos: Boolean = false,
    val pendingTrashBytes: Long = 0L,
    val inaccessibleMediaCount: Int = 0,
    val inaccessibleMediaIds: Set<Long> = emptySet(),
    val inaccessibleBurstGroupIds: Set<String> = emptySet(),
    val undoStackDepth: Int = 0,
    val cleanerSessionUndoDepth: Int = 0,
    val snackbarMessage: SnackbarMessage? = null,
    val feedbackBanner: String? = null,
    val recentlyStampedMonthKey: String? = null,
    val vaultSessionFilterIds: Set<Long>? = null,
    val customCleanerSession: CustomCleanerSession? = null,
    val activeCleanerSession: ActiveCleanerSession? = null,
    val pendingTreasureGalleryRequest: TreasureGalleryRequest? = null,
    val pendingCleanerMutationRejection: CleanerMutationRejection? = null,
    val pendingCleanerSessionUndoNotice: CleanerSessionUndoNotice? = null,
    val batchTaskMessage: String? = null,
    val batchTaskProcessed: Int = 0,
    val batchTaskTotal: Int = 0,
    val isIndexingSmartTags: Boolean = false,
    val smartTagAttemptedCount: Int = 0,
    val smartTagRunTotalCount: Int = 0,
    val smartTagFailedCount: Int = 0,
    val smartTagLastError: String? = null,
    val backgroundWorkFailures: Map<BackgroundWorkKind, BackgroundWorkFailure> = emptyMap(),
    val isRetryingBackgroundWork: Boolean = false,
    val isIndexingSimilarity: Boolean = false,
    val similarityIndexMessage: String? = null,
    val similarityIndexProcessed: Int = 0,
    val similarityIndexTotal: Int = 0,
    val similarityScanCompleted: Boolean = false,
    val similaritySensitivity: SimilaritySensitivity = SimilaritySensitivity.BALANCED,
    val similarityEngineSource: SimilarityEngineSource = SimilarityEngineSource.FINGERPRINT_ONLY
) {
    /** Active photos visible under current media access level and mediaFilter. */
    fun activePhotosForCurrentFilter(): List<PhotoItemEntity> {
        val accessibleBase = when {
            allAccessiblePhotos.isNotEmpty() -> allAccessiblePhotos
            inaccessibleMediaIds.isNotEmpty() -> allPhotos.filter { it.id !in inaccessibleMediaIds }
            mediaAccessLevel == MediaAccessLevel.NONE -> allPhotos.filter { it.isSample }
            else -> allPhotos
        }
        return when (mediaFilter) {
            MediaFilter.ALL -> accessibleBase
            MediaFilter.PHOTOS -> accessibleBase.filter { !it.isVideo }
            MediaFilter.VIDEOS -> accessibleBase.filter { it.isVideo }
        }
    }
}
