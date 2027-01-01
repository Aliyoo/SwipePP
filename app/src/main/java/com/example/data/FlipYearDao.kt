package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.textindex.PhotoTextSearchProcessor
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow

private const val SEMANTIC_MEDIA_SCOPE =
    "p.status NOT IN ('TRASHED', 'PURGED') AND p.mediaVisibility = 'VISIBLE' AND p.isPrivate = 0 AND " +
        "((p.isSample = 1 AND length(trim(p.drawableName)) > 0) OR " +
        "(:includeDevice AND p.isSample = 0 AND length(trim(p.contentUri)) > 0))"

@Dao
interface FlipYearDao {

    @Query("SELECT * FROM photos WHERE status != 'PURGED' AND mediaVisibility != 'CONFIRMED_REMOVED' AND isPrivate = 0 ORDER BY takenAtMillis DESC")
    fun observeAllActivePhotos(): Flow<List<PhotoItemEntity>>

    @Query("SELECT * FROM photos WHERE status = 'TRASHED' AND isPrivate = 0 ORDER BY trashedAtMillis DESC")
    fun observeTrashedPhotos(): Flow<List<PhotoItemEntity>>

    @Query("SELECT * FROM month_stamps ORDER BY year DESC, month DESC")
    fun observeMonthStamps(): Flow<List<MonthStampEntity>>

    @Query("""SELECT COALESCE(SUM(MAX(0, fileSizeBytes - retainedCopyBytes)), 0) AS bytes, COUNT(*) AS count
        FROM photos WHERE isSample = 0 AND isPrivate = 0 AND retainedCopyBytes IS NOT NULL AND
        (status = 'TRASHED' OR reclaimStage IN ('SYSTEM_TRASH_PENDING', 'UNKNOWN'))""")
    fun observeCompressionEstimate(): Flow<CompressionEstimate>

    @Query("SELECT * FROM cleanup_stats WHERE id = 1")
    fun observeCleanupStats(): Flow<CleanupStatsEntity?>

    @Query("SELECT * FROM yearbook_covers")
    fun observeYearbookCovers(): Flow<List<YearbookCoverConfigEntity>>

    @Query("SELECT * FROM recommendation_feedback")
    fun observeRecommendationFeedback(): Flow<List<RecommendationFeedbackEntity>>

    @Query("SELECT * FROM similarity_groups ORDER BY photoCount DESC, totalBytes DESC")
    fun observeSimilarityGroups(): Flow<List<SimilarityGroupEntity>>

    @Query("SELECT * FROM similarity_edges")
    fun observeSimilarityEdges(): Flow<List<SimilarityEdgeEntity>>

    @Query("SELECT * FROM similarity_edges WHERE groupId IN (:groupIds)")
    suspend fun getSimilarityEdgesForGroups(groupIds: List<String>): List<SimilarityEdgeEntity>

    @Query("DELETE FROM similarity_edges")
    suspend fun clearSimilarityEdges()

    @Query("DELETE FROM similarity_groups")
    suspend fun clearSimilarityGroups()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSimilarityGroups(groups: List<SimilarityGroupEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSimilarityEdges(edges: List<SimilarityEdgeEntity>)

    @Transaction
    suspend fun replaceSimilarityIndex(
        groups: List<SimilarityGroupEntity>,
        edges: List<SimilarityEdgeEntity>
    ) {
        currentCoroutineContext().ensureActive()
        clearSimilarityEdges()
        clearSimilarityGroups()
        upsertSimilarityGroups(groups)
        upsertSimilarityEdges(edges)
        currentCoroutineContext().ensureActive()
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVisualFingerprints(rows: List<PhotoVisualFingerprintEntity>)

    @Query("SELECT * FROM photo_visual_fingerprints WHERE photoId IN (:ids)")
    suspend fun getVisualFingerprintsForIds(ids: List<Long>): List<PhotoVisualFingerprintEntity>

    @Query(
        "SELECT f.* FROM photo_visual_fingerprints f INNER JOIN photos p ON f.photoId = p.id " +
            "WHERE $SEMANTIC_MEDIA_SCOPE AND p.mediaType = 'IMAGE' AND f.fingerprintVersion = :version " +
            "AND f.photoId > :afterId ORDER BY f.photoId LIMIT :limit"
    )
    suspend fun getVisibleVisualFingerprintsPage(
        version: Int,
        afterId: Long,
        limit: Int,
        includeDevice: Boolean = true
    ): List<PhotoVisualFingerprintEntity>

    @Query(
        "SELECT p.* FROM photos p LEFT JOIN photo_visual_fingerprints f ON f.photoId = p.id " +
            "WHERE $SEMANTIC_MEDIA_SCOPE AND p.mediaType = 'IMAGE' AND " +
            "(f.photoId IS NULL OR f.fingerprintVersion < :version) AND p.id > :afterId " +
            "ORDER BY p.id LIMIT :limit"
    )
    suspend fun getPendingVisualFingerprintPhotosAfter(
        version: Int,
        afterId: Long,
        limit: Int,
        includeDevice: Boolean = true
    ): List<PhotoItemEntity>

    @Query("DELETE FROM photo_visual_fingerprints")
    suspend fun clearVisualFingerprints()

    @Query("DELETE FROM photo_visual_fingerprints WHERE NOT EXISTS (SELECT 1 FROM photos p WHERE p.id = photo_visual_fingerprints.photoId AND p.status != 'PURGED' AND p.mediaVisibility != 'CONFIRMED_REMOVED')")
    suspend fun deleteOrphanedVisualFingerprints(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecommendationFeedback(feedback: RecommendationFeedbackEntity)

    @Query("DELETE FROM recommendation_feedback WHERE photoId = :photoId")
    suspend fun deleteRecommendationFeedback(photoId: Long)

    @Query("SELECT COUNT(*) FROM photos")
    suspend fun getTotalPhotoCount(): Int

    @Query("SELECT COUNT(*) FROM photos WHERE isSample = 0")
    suspend fun getDeviceMediaCount(): Int

    @Query("SELECT COUNT(*) FROM photos WHERE isSample = 1")
    suspend fun getSamplePhotoCount(): Int

    @Query("""SELECT COUNT(*) FROM photos WHERE month = :month AND day = :day AND year < :currentYear
        AND status NOT IN ('TRASHED', 'PURGED') AND mediaVisibility = 'VISIBLE' AND isPrivate = 0""")
    suspend fun countOnThisDayPhotos(month: Int, day: Int, currentYear: Int): Int

    @Query("""SELECT * FROM photos WHERE month = :month AND day = :day AND year < :currentYear
        AND status NOT IN ('TRASHED', 'PURGED') AND mediaVisibility = 'VISIBLE' AND isPrivate = 0
        ORDER BY isSample ASC, isFavorite DESC, qualityScore DESC, takenAtMillis DESC LIMIT 1""")
    suspend fun getOnThisDayWidgetPhoto(month: Int, day: Int, currentYear: Int): PhotoItemEntity?

    @Query("""SELECT * FROM photos WHERE status NOT IN ('TRASHED', 'PURGED') AND mediaVisibility = 'VISIBLE' AND isPrivate = 0
        ORDER BY isSample ASC, takenAtMillis DESC LIMIT 1""")
    suspend fun getLatestWidgetPhoto(): PhotoItemEntity?

    @Query("""SELECT * FROM photos WHERE month = :month AND day = :day AND year < :currentYear
        AND status NOT IN ('TRASHED', 'PURGED') AND mediaVisibility = 'VISIBLE' AND isPrivate = 0
        ORDER BY isSample ASC, isFavorite DESC, qualityScore DESC, takenAtMillis DESC LIMIT :limit""")
    suspend fun getOnThisDayWidgetCandidates(month: Int, day: Int, currentYear: Int, limit: Int = 40): List<PhotoItemEntity>

    @Query("""SELECT * FROM photos WHERE status NOT IN ('TRASHED', 'PURGED') AND mediaVisibility = 'VISIBLE' AND isPrivate = 0
        ORDER BY isSample ASC, isFavorite DESC, qualityScore DESC, takenAtMillis DESC LIMIT :limit""")
    suspend fun getRecentWidgetCandidates(limit: Int = 40): List<PhotoItemEntity>

    @Query("SELECT * FROM today_impressions WHERE lastShownEpochDay >= :sinceEpochDay")
    suspend fun getTodayImpressionsSince(sinceEpochDay: Long): List<TodayImpressionEntity>

    @Query("DELETE FROM today_impressions WHERE lastShownEpochDay < :epochDay")
    suspend fun deleteTodayImpressionsBefore(epochDay: Long)

    @Query("SELECT * FROM today_impressions WHERE photoId = :photoId AND line = :line LIMIT 1")
    suspend fun getTodayImpression(photoId: Long, line: String): TodayImpressionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTodayImpression(impression: TodayImpressionEntity)

    @Transaction
    suspend fun recordTodayImpressions(line: String, photoIds: List<Long>, epochDay: Long) {
        for (photoId in photoIds.distinct()) {
            val existing = getTodayImpression(photoId, line)
            when {
                existing == null -> upsertTodayImpression(
                    TodayImpressionEntity(
                        photoId = photoId,
                        line = line,
                        firstShownEpochDay = epochDay,
                        lastShownEpochDay = epochDay,
                        shownDays = 1
                    )
                )
                existing.lastShownEpochDay < epochDay -> upsertTodayImpression(
                    existing.copy(
                        lastShownEpochDay = epochDay,
                        shownDays = existing.shownDays + 1
                    )
                )
            }
        }
    }

    @Query("""SELECT * FROM photos WHERE (
            (year < :currentYear AND month IN (:months))
            OR (:includeCurrentYearJan = 1 AND year = :currentYear AND month = 1 AND day <= 3)
        )
        AND status NOT IN ('TRASHED', 'PURGED') AND mediaVisibility = 'VISIBLE' AND isPrivate = 0
        ORDER BY isSample ASC, isFavorite DESC, qualityScore DESC, takenAtMillis DESC""")
    suspend fun getTodayNearWidgetPool(
        currentYear: Int,
        months: List<Int>,
        includeCurrentYearJan: Boolean = false
    ): List<PhotoItemEntity>

    @Query("SELECT id, mediaStoreKey FROM photos WHERE isSample = 0 AND isPrivate = 0")
    suspend fun getAllDeviceMediaKeysSync(): List<DeviceMediaKeyRow>

    @Query(
        "SELECT id, mediaStoreKey, durationMs, mimeType, imageFormat, mediaSubtype, isAnimated, " +
            "motionPhotoType, motionVideoUri, motionVideoDurationMs, motionVideoOffset, motionVideoLength, " +
            "pairedMediaStoreKey, takenAtMillis, fileSizeBytes, widthPx, heightPx, caption, bucketName, isFavorite, favoritedAtMillis, " +
            "mediaVisibility, missingSinceMillis, missingScanCount, status, reclaimStage " +
            "FROM photos WHERE isSample = 0 AND isPrivate = 0"
    )
    suspend fun getAllDeviceMediaSyncRowsSync(): List<DeviceMediaSyncRow>

    @Query(
        "UPDATE photos SET durationMs = :durationMs, mimeType = :mimeType, imageFormat = :imageFormat, " +
            "mediaSubtype = :mediaSubtype, isAnimated = :isAnimated, motionPhotoType = :motionPhotoType, " +
            "motionVideoUri = :motionVideoUri, motionVideoDurationMs = :motionVideoDurationMs, " +
            "motionVideoOffset = :motionVideoOffset, motionVideoLength = :motionVideoLength, " +
            "contentLabels = CASE WHEN fileSizeBytes != :fileSizeBytes OR widthPx != :widthPx OR heightPx != :heightPx OR durationMs != :durationMs OR mimeType IS NOT :mimeType THEN '' ELSE contentLabels END, " +
            "contentLabelVersion = CASE WHEN fileSizeBytes != :fileSizeBytes OR widthPx != :widthPx OR heightPx != :heightPx OR durationMs != :durationMs OR mimeType IS NOT :mimeType THEN 0 ELSE contentLabelVersion END, " +
            "ocrReceiptScore = CASE WHEN fileSizeBytes != :fileSizeBytes OR widthPx != :widthPx OR heightPx != :heightPx OR durationMs != :durationMs OR mimeType IS NOT :mimeType THEN 0 ELSE ocrReceiptScore END, " +
            "pairedMediaStoreKey = :pairedMediaStoreKey, fileSizeBytes = :fileSizeBytes, " +
            "widthPx = :widthPx, heightPx = :heightPx, mediaProbeVersion = 0 " +
            "WHERE mediaStoreKey = :mediaStoreKey AND isSample = 0"
    )
    suspend fun updateDeviceMediaMetadata(
        mediaStoreKey: String,
        durationMs: Long,
        mimeType: String?,
        imageFormat: String,
        mediaSubtype: String,
        isAnimated: Boolean,
        motionPhotoType: String,
        motionVideoUri: String?,
        motionVideoDurationMs: Long,
        motionVideoOffset: Long?,
        motionVideoLength: Long?,
        pairedMediaStoreKey: String?,
        fileSizeBytes: Long,
        widthPx: Int,
        heightPx: Int,
    )

    @Query("SELECT * FROM photos WHERE isSample = 0 AND isPrivate = 0 AND gpsScanned = 0 AND mediaVisibility = 'VISIBLE' AND status != 'PURGED' AND (latitude IS NULL OR longitude IS NULL OR locationName IS NULL OR locationName = '') ORDER BY takenAtMillis DESC")
    suspend fun getDeviceMediaMissingLocationSync(): List<PhotoItemEntity>

    @Query("UPDATE photos SET gpsScanned = 0 WHERE isSample = 0 AND isPrivate = 0 AND status != 'PURGED' AND (latitude IS NULL OR longitude IS NULL OR locationName IS NULL OR locationName = '')")
    suspend fun resetGpsScannedForUnlocated()

    @Query("SELECT * FROM photos WHERE year = :year AND month = :month AND status != 'PURGED' AND isPrivate = 0")
    suspend fun getPhotosForMonth(year: Int, month: Int): List<PhotoItemEntity>

    // ---- Media probe (embedded motion photo / animated WebP detection) ----

    @Query(
        "SELECT * FROM photos WHERE mediaProbeVersion < :version AND mediaVisibility = 'VISIBLE' AND status != 'PURGED' AND isPrivate = 0 " +
            "ORDER BY takenAtMillis DESC LIMIT :limit"
    )
    suspend fun getPhotosPendingMediaProbe(version: Int, limit: Int): List<PhotoItemEntity>

    // Excludes rows that already failed in this pass, so permanently unreadable files at
    // the head of the queue cannot starve every photo behind them.
    @Query(
        "SELECT * FROM photos WHERE mediaProbeVersion < :version AND mediaVisibility = 'VISIBLE' AND status != 'PURGED' AND isPrivate = 0 " +
            "AND id NOT IN (:excludeIds) ORDER BY takenAtMillis DESC LIMIT :limit"
    )
    suspend fun getPhotosPendingMediaProbeExcluding(
        version: Int,
        limit: Int,
        excludeIds: List<Long>
    ): List<PhotoItemEntity>

    @Query("SELECT COUNT(*) FROM photos WHERE mediaProbeVersion < :version AND mediaVisibility = 'VISIBLE' AND status != 'PURGED' AND isPrivate = 0")
    suspend fun countPendingMediaProbe(version: Int): Int

    @Query(
        "UPDATE photos SET isAnimated = :isAnimated, motionPhotoType = :motionPhotoType, " +
            "motionVideoUri = :motionVideoUri, motionVideoOffset = :motionVideoOffset, " +
            "motionVideoLength = :motionVideoLength, mediaProbeVersion = :version " +
            "WHERE id = :id AND mediaProbeVersion < :version AND " +
            "mediaStoreKey IS :expectedMediaStoreKey AND contentUri IS :expectedContentUri AND " +
            "drawableName IS :expectedDrawableName AND isSample = :expectedIsSample AND " +
            "takenAtMillis = :expectedTakenAtMillis AND fileSizeBytes = :expectedFileSizeBytes AND " +
            "widthPx = :expectedWidthPx AND heightPx = :expectedHeightPx AND mimeType IS :expectedMimeType AND " +
            "durationMs = :expectedDurationMs"
    )
    suspend fun applyMediaProbeResult(
        id: Long,
        expectedMediaStoreKey: String?,
        expectedContentUri: String?,
        expectedDrawableName: String?,
        expectedIsSample: Boolean,
        expectedTakenAtMillis: Long,
        expectedFileSizeBytes: Long,
        expectedWidthPx: Int,
        expectedHeightPx: Int,
        expectedMimeType: String?,
        expectedDurationMs: Long,
        isAnimated: Boolean,
        motionPhotoType: String,
        motionVideoUri: String?,
        motionVideoOffset: Long?,
        motionVideoLength: Long?,
        version: Int
    )

    @Query(
        "UPDATE photos SET mediaProbeVersion = :version WHERE id = :id AND mediaProbeVersion < :version AND " +
            "mediaStoreKey IS :expectedMediaStoreKey AND contentUri IS :expectedContentUri AND " +
            "drawableName IS :expectedDrawableName AND isSample = :expectedIsSample AND " +
            "takenAtMillis = :expectedTakenAtMillis AND fileSizeBytes = :expectedFileSizeBytes AND " +
            "widthPx = :expectedWidthPx AND heightPx = :expectedHeightPx AND mimeType IS :expectedMimeType AND " +
            "durationMs = :expectedDurationMs"
    )
    suspend fun markMediaProbed(
        id: Long,
        expectedMediaStoreKey: String?,
        expectedContentUri: String?,
        expectedDrawableName: String?,
        expectedIsSample: Boolean,
        expectedTakenAtMillis: Long,
        expectedFileSizeBytes: Long,
        expectedWidthPx: Int,
        expectedHeightPx: Int,
        expectedMimeType: String?,
        expectedDurationMs: Long,
        version: Int
    )

    @Transaction
    suspend fun applyMediaProbeBatch(
        results: List<MediaProbeBatchItem>,
        probedOnlySources: List<PhotoItemEntity>,
        version: Int
    ) {
        for (item in results) {
            applyMediaProbeResult(
                id = item.id,
                expectedMediaStoreKey = item.expectedSource.mediaStoreKey,
                expectedContentUri = item.expectedSource.contentUri,
                expectedDrawableName = item.expectedSource.drawableName,
                expectedIsSample = item.expectedSource.isSample,
                expectedTakenAtMillis = item.expectedSource.takenAtMillis,
                expectedFileSizeBytes = item.expectedSource.fileSizeBytes,
                expectedWidthPx = item.expectedSource.widthPx,
                expectedHeightPx = item.expectedSource.heightPx,
                expectedMimeType = item.expectedSource.mimeType,
                expectedDurationMs = item.expectedSource.durationMs,
                isAnimated = item.isAnimated,
                motionPhotoType = item.motionPhotoType,
                motionVideoUri = item.motionVideoUri,
                motionVideoOffset = item.motionVideoOffset,
                motionVideoLength = item.motionVideoLength,
                version = version
            )
        }
        probedOnlySources.forEach { source ->
            markMediaProbed(
                id = source.id,
                expectedMediaStoreKey = source.mediaStoreKey,
                expectedContentUri = source.contentUri,
                expectedDrawableName = source.drawableName,
                expectedIsSample = source.isSample,
                expectedTakenAtMillis = source.takenAtMillis,
                expectedFileSizeBytes = source.fileSizeBytes,
                expectedWidthPx = source.widthPx,
                expectedHeightPx = source.heightPx,
                expectedMimeType = source.mimeType,
                expectedDurationMs = source.durationMs,
                version = version
            )
        }
    }

    @Query(
        "SELECT * FROM photos WHERE contentLabelVersion < :version AND status != 'PURGED' AND isPrivate = 0 " +
            "ORDER BY takenAtMillis DESC LIMIT :limit"
    )
    suspend fun getPhotosPendingSmartTagging(version: Int, limit: Int): List<PhotoItemEntity>

    // Stable keyset traversal lets one damaged image remain pending without starving later rows.
    @Query("SELECT p.* FROM photos p WHERE $SEMANTIC_MEDIA_SCOPE AND p.contentLabelVersion < :version AND p.id > :afterId ORDER BY p.id LIMIT :limit")
    suspend fun getPendingSmartTaggingAfter(version: Int, afterId: Long, limit: Int, includeDevice: Boolean = true): List<PhotoItemEntity>

    @Query("SELECT COUNT(*) FROM photos p WHERE $SEMANTIC_MEDIA_SCOPE AND p.contentLabelVersion < :version")
    suspend fun countPhotosPendingSmartTagging(version: Int, includeDevice: Boolean = true): Int

    @Query("SELECT p.* FROM photos p WHERE $SEMANTIC_MEDIA_SCOPE AND p.contentLabelVersion < :version AND p.id IN (:ids) ORDER BY p.id")
    suspend fun getPendingSmartTaggingForIds(version: Int, ids: List<Long>, includeDevice: Boolean): List<PhotoItemEntity>

    @Query("SELECT COUNT(*) FROM photos p WHERE $SEMANTIC_MEDIA_SCOPE")
    suspend fun countSemanticEligibleMedia(includeDevice: Boolean): Int

    @Query("SELECT id FROM photos WHERE isSample = 0 AND isPrivate = 0 AND status NOT IN ('TRASHED', 'PURGED') AND mediaVisibility = 'VISIBLE'")
    suspend fun getVisibleDeviceGalleryIds(): List<Long>

    @Query(
        "UPDATE photos SET contentLabels = :labels, contentLabelVersion = :version, " +
            "qualityScore = COALESCE(:qualityScore, qualityScore), " +
            "visualVariant = COALESCE(:visualVariant, visualVariant) WHERE id = :id"
    )
    suspend fun updatePhotoContentLabels(
        id: Long,
        labels: String,
        version: Int,
        qualityScore: Int? = null,
        visualVariant: String? = null
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEmbeddings(embeddings: List<PhotoEmbeddingEntity>)

    @Query("DELETE FROM photo_embeddings WHERE photoId IN (:ids)")
    suspend fun deleteEmbeddingsByPhotoIds(ids: List<Long>)

    @Query("SELECT * FROM photo_embeddings WHERE photoId IN (:ids)")
    suspend fun getEmbeddingsForIds(ids: List<Long>): List<PhotoEmbeddingEntity>

    @Query("SELECT e.* FROM photo_embeddings e INNER JOIN photos p ON e.photoId = p.id WHERE $SEMANTIC_MEDIA_SCOPE AND p.contentLabelVersion = :version AND e.photoId > :afterId ORDER BY e.photoId LIMIT :limit")
    suspend fun getVisibleEmbeddingsPage(version: Int, afterId: Long, limit: Int, includeDevice: Boolean = true): List<PhotoEmbeddingEntity>

    @Query("DELETE FROM photo_embeddings WHERE NOT EXISTS (SELECT 1 FROM photos p WHERE p.id = photo_embeddings.photoId AND p.status != 'PURGED' AND p.mediaVisibility != 'CONFIRMED_REMOVED')")
    suspend fun deleteOrphanedEmbeddings(): Int

    // ---- People and pet subject clustering ----

    @Query(
        "SELECT p.* FROM photos p LEFT JOIN subject_photo_index s ON s.photoId = p.id " +
            "WHERE $SEMANTIC_MEDIA_SCOPE AND p.mediaType = 'IMAGE' AND p.contentLabelVersion = :contentVersion " +
            "AND (',' || p.contentLabels || ',' LIKE '%,PERSON,%' OR ',' || p.contentLabels || ',' LIKE '%,GROUP,%' OR " +
            "',' || p.contentLabels || ',' LIKE '%,PET,%') " +
            "AND (s.photoId IS NULL OR s.subjectVersion < :subjectVersion) AND p.id > :afterId ORDER BY p.id LIMIT :limit"
    )
    suspend fun getPendingSubjectPhotosAfter(contentVersion: Int, subjectVersion: Int, afterId: Long, limit: Int, includeDevice: Boolean = true): List<PhotoItemEntity>

    @Query(
        "SELECT COUNT(*) FROM photos p LEFT JOIN subject_photo_index s ON s.photoId = p.id " +
            "WHERE $SEMANTIC_MEDIA_SCOPE AND p.mediaType = 'IMAGE' AND p.contentLabelVersion = :contentVersion " +
            "AND (',' || p.contentLabels || ',' LIKE '%,PERSON,%' OR ',' || p.contentLabels || ',' LIKE '%,GROUP,%' OR " +
            "',' || p.contentLabels || ',' LIKE '%,PET,%') " +
            "AND (s.photoId IS NULL OR s.subjectVersion < :subjectVersion)"
    )
    suspend fun countPendingSubjectPhotos(contentVersion: Int, subjectVersion: Int, includeDevice: Boolean = true): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubjectIndex(row: SubjectPhotoIndexEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubjectCluster(cluster: SubjectClusterEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubjectClusters(clusters: List<SubjectClusterEntity>)

    @Query("SELECT * FROM subject_clusters ORDER BY itemCount DESC, updatedAtMillis DESC")
    suspend fun getSubjectClusters(): List<SubjectClusterEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubjectMembers(rows: List<SubjectClusterMemberEntity>)

    @Query("SELECT * FROM subject_cluster_members WHERE clusterId = :clusterId ORDER BY score DESC")
    suspend fun getSubjectMembersForCluster(clusterId: Long): List<SubjectClusterMemberEntity>

    @Query("SELECT * FROM subject_cluster_members WHERE photoId = :photoId")
    suspend fun getSubjectMembershipsForPhoto(photoId: Long): List<SubjectClusterMemberEntity>

    @Query("DELETE FROM subject_cluster_members WHERE photoId = :photoId")
    suspend fun deleteSubjectMembershipsForPhoto(photoId: Long)

    @Query(
        "DELETE FROM subject_cluster_members WHERE NOT EXISTS (" +
            "SELECT 1 FROM photos p WHERE p.id = subject_cluster_members.photoId " +
            "AND p.status NOT IN ('TRASHED', 'PURGED') AND p.mediaVisibility = 'VISIBLE' AND p.isPrivate = 0)"
    )
    suspend fun deleteInvalidSubjectMembers(): Int

    @Query(
        "DELETE FROM subject_photo_index WHERE NOT EXISTS (" +
            "SELECT 1 FROM photos p WHERE p.id = subject_photo_index.photoId " +
            "AND p.status NOT IN ('TRASHED', 'PURGED') AND p.mediaVisibility = 'VISIBLE' AND p.isPrivate = 0)"
    )
    suspend fun deleteInvalidSubjectPhotoIndexes(): Int

    @Query("UPDATE subject_clusters SET itemCount = (SELECT COUNT(*) FROM subject_cluster_members m WHERE m.clusterId = subject_clusters.id)")
    suspend fun recomputeSubjectClusterCounts()

    @Query(
        "UPDATE subject_clusters SET coverPhotoId = (" +
            "SELECT m.photoId FROM subject_cluster_members m WHERE m.clusterId = subject_clusters.id " +
            "ORDER BY m.score DESC, m.updatedAtMillis DESC LIMIT 1)"
    )
    suspend fun recomputeSubjectClusterCovers()

    @Query("DELETE FROM subject_clusters WHERE itemCount = 0 AND NOT EXISTS (SELECT 1 FROM subject_cluster_members m WHERE m.clusterId = subject_clusters.id)")
    suspend fun deleteEmptySubjectClusters(): Int

    @Transaction
    suspend fun pruneInvalidSubjectClusteringData() {
        val removedMembers = deleteInvalidSubjectMembers()
        deleteInvalidSubjectPhotoIndexes()
        if (removedMembers > 0) {
            // Centroid sums cannot subtract a removed member losslessly; rebuild the derived index.
            deleteAllSubjectMembers()
            deleteAllSubjectClusters()
            deleteAllSubjectPhotoIndexes()
        } else {
            recomputeSubjectClusterCounts()
            recomputeSubjectClusterCovers()
            deleteEmptySubjectClusters()
        }
    }

    @Query("DELETE FROM subject_cluster_members")
    suspend fun deleteAllSubjectMembers(): Int

    @Query("DELETE FROM subject_clusters")
    suspend fun deleteAllSubjectClusters(): Int

    @Query("DELETE FROM subject_photo_index")
    suspend fun deleteAllSubjectPhotoIndexes(): Int

    @Transaction
    suspend fun clearSubjectClusteringData() {
        deleteAllSubjectMembers()
        deleteAllSubjectClusters()
        deleteAllSubjectPhotoIndexes()
    }

    @Transaction
    suspend fun commitSubjectPhotoIndexing(
        photoId: Long,
        subjectVersion: Int,
        scannedAtMillis: Long,
        memberships: List<SubjectClusterMemberEntity>,
        clusters: List<SubjectClusterEntity>
    ) {
        if (clusters.isNotEmpty()) upsertSubjectClusters(clusters)
        deleteSubjectMembershipsForPhoto(photoId)
        if (memberships.isNotEmpty()) upsertSubjectMembers(memberships)
        upsertSubjectIndex(SubjectPhotoIndexEntity(photoId, subjectVersion, scannedAtMillis))
    }

    // ---- Privacy center index inventory ----

    @Query("SELECT COUNT(*) FROM photos WHERE length(trim(contentLabels)) > 0")
    suspend fun countSmartTaggedMedia(): Int

    @Query("SELECT COUNT(*) FROM photo_embeddings")
    suspend fun countPhotoEmbeddings(): Int

    @Query("SELECT COUNT(*) FROM subject_clusters")
    suspend fun countSubjectClusters(): Int

    @Query("SELECT COUNT(*) FROM photo_text_index")
    suspend fun countPhotoTextIndexRows(): Int

    @Query("SELECT COUNT(*) FROM photos WHERE latitude IS NOT NULL AND longitude IS NOT NULL")
    suspend fun countLocatedMedia(): Int

    @Query("DELETE FROM photo_embeddings")
    suspend fun deleteAllEmbeddings(): Int

    @Query("UPDATE photos SET contentLabels = '', contentLabelVersion = 0, qualityScore = 85, visualVariant = 'CRISP'")
    suspend fun resetSmartTagIndexFields(): Int

    @Transaction
    suspend fun clearSmartTagIndexData() {
        deleteAllEmbeddings()
        resetSmartTagIndexFields()
        clearSubjectClusteringData()
    }

    // ---- Offline OCR text index ----

    @Query(
        "SELECT p.* FROM photos p LEFT JOIN photo_text_index t ON t.photoId = p.id " +
            "WHERE $SEMANTIC_MEDIA_SCOPE AND p.mediaType = 'IMAGE' AND " +
            "(t.photoId IS NULL OR t.ocrVersion < :version) AND p.id > :afterId " +
            "ORDER BY p.id LIMIT :limit"
    )
    suspend fun getPendingPhotoTextAfter(version: Int, afterId: Long, limit: Int, includeDevice: Boolean = true): List<PhotoItemEntity>

    @Query(
        "SELECT COUNT(*) FROM photos p LEFT JOIN photo_text_index t ON t.photoId = p.id " +
            "WHERE $SEMANTIC_MEDIA_SCOPE AND p.mediaType = 'IMAGE' AND (t.photoId IS NULL OR t.ocrVersion < :version)"
    )
    suspend fun countPhotosPendingPhotoText(version: Int, includeDevice: Boolean = true): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPhotoTextStates(rows: List<PhotoTextIndexEntity>)

    @Query("DELETE FROM photo_text_index WHERE photoId IN (:ids)")
    suspend fun deletePhotoTextStatesForIds(ids: List<Long>)

    @Query("SELECT * FROM photo_text_index WHERE photoId IN (:ids)")
    suspend fun getPhotoTextIndexForIds(ids: List<Long>): List<PhotoTextIndexEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPhotoTextFtsRows(rows: List<PhotoTextFtsEntity>)

    @Query("DELETE FROM photo_text_fts WHERE rowid IN (:ids)")
    suspend fun deletePhotoTextFtsRows(ids: List<Long>)

    @Query("SELECT photoId FROM photo_text_index WHERE mediaStoreKey = :mediaStoreKey AND sourceSignature != :sourceSignature")
    suspend fun getStalePhotoTextIndexIdsForMediaKey(mediaStoreKey: String, sourceSignature: String): List<Long>

    @Query("DELETE FROM photo_text_index WHERE mediaStoreKey = :mediaStoreKey AND sourceSignature != :sourceSignature")
    suspend fun deleteStalePhotoTextIndexForMediaKey(mediaStoreKey: String, sourceSignature: String)

    @Query("DELETE FROM photo_text_index WHERE NOT EXISTS (SELECT 1 FROM photos p WHERE p.id = photo_text_index.photoId)")
    suspend fun deleteOrphanedPhotoTextStates(): Int

    @Query("DELETE FROM photo_text_fts WHERE rowid NOT IN (SELECT id FROM photos)")
    suspend fun deleteOrphanedPhotoTextFtsRows(): Int

    @Query("DELETE FROM photo_text_index")
    suspend fun deleteAllPhotoTextStates(): Int

    @Query("DELETE FROM photo_text_fts")
    suspend fun deleteAllPhotoTextFtsRows(): Int

    @Query("UPDATE photos SET ocrReceiptScore = 0")
    suspend fun resetPhotoOcrReceiptScores(): Int

    @Transaction
    suspend fun clearPhotoTextIndexData() {
        deleteAllPhotoTextStates()
        deleteAllPhotoTextFtsRows()
        resetPhotoOcrReceiptScores()
    }

    @Query("UPDATE photos SET ocrReceiptScore = :score WHERE id = :photoId")
    suspend fun updatePhotoOcrReceiptScore(photoId: Long, score: Int)

    @Query("SELECT rowid FROM photo_text_fts WHERE photo_text_fts MATCH :term")
    suspend fun searchPhotoTextIdsForTerm(term: String): List<Long>

    /**
     * Android SQLite builds do not consistently enable FTS3 boolean operator syntax, so strict
     * multi-term matching is implemented as indexed single-term lookups plus set intersection.
     */
    suspend fun searchPhotoTextIdsMatchingAll(terms: List<String>): List<Long> {
        var intersection: Set<Long>? = null
        for (term in terms.distinct()) {
            if (term.isBlank()) continue
            val hits = searchPhotoTextIdsForTerm(term).toSet()
            intersection = intersection?.intersect(hits) ?: hits
            if (intersection.isEmpty()) break
        }
        return intersection?.toList().orEmpty()
    }

    @Transaction
    suspend fun applyPhotoTextBatch(
        updates: List<PhotoTextBatchUpdate>,
        version: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): List<Long> {
        val expectedById = updates.associateBy { it.photo.id }
        val current = expectedById.keys.chunked(SQLITE_BIND_CHUNK)
            .flatMap { getPhotosByIds(it) }.associateBy { it.id }
        val accepted = updates.filter { update ->
            current[update.photo.id]?.sameIndexSource(update.photo) == true &&
                current.getValue(update.photo.id).photoStatus !in setOf(PhotoStatus.TRASHED, PhotoStatus.PURGED) &&
                current.getValue(update.photo.id).mediaVisibility == MediaVisibility.VISIBLE.name &&
                !current.getValue(update.photo.id).isPrivate
        }
        if (accepted.isEmpty()) return emptyList()
        val now = nowMillis
        upsertPhotoTextStates(
            accepted.map { update ->
                PhotoTextIndexEntity(
                    photoId = update.photo.id,
                    mediaStoreKey = update.photo.mediaStoreKey,
                    sourceSignature = update.photo.ocrSourceSignature(),
                    ocrText = PhotoTextSearchProcessor.cappedOcrText(update.ocrText),
                    ocrVersion = version,
                    updatedAtMillis = now
                )
            }
        )
        val ftsRows = accepted.mapNotNull { update ->
            val document = PhotoTextSearchProcessor.ftsDocument(update.ocrText)
            if (document.isBlank()) null else PhotoTextFtsEntity(update.photo.id, document)
        }
        if (ftsRows.isNotEmpty()) upsertPhotoTextFtsRows(ftsRows)
        val emptyIds = accepted.filter { PhotoTextSearchProcessor.ftsDocument(it.ocrText).isBlank() }.map { it.photo.id }
        emptyIds.chunked(SQLITE_BIND_CHUNK).forEach { deletePhotoTextFtsRows(it) }
        for (update in accepted) {
            updatePhotoOcrReceiptScore(update.photo.id, update.receiptScore)
        }
        return accepted.map { it.photo.id }
    }

    @Transaction
    suspend fun applySmartTagBatch(
        updates: List<SmartTagBatchUpdate>,
        embeddings: List<PhotoEmbeddingEntity>,
        version: Int,
        deleteEmbeddingIds: List<Long> = emptyList()
    ): List<Long> {
        val current = updates.map { it.id }.distinct().chunked(SQLITE_BIND_CHUNK)
            .flatMap { getPhotosByIds(it) }.associateBy { it.id }
        val accepted = updates.distinctBy { it.id }.filter { update ->
            val row = current[update.id] ?: return@filter false
            row.photoStatus !in setOf(PhotoStatus.TRASHED, PhotoStatus.PURGED) &&
                row.mediaVisibility == MediaVisibility.VISIBLE.name &&
                !row.isPrivate &&
                row.contentLabelVersion < version &&
                (update.expectedSource == null || row.sameIndexSource(update.expectedSource))
        }
        val ids = accepted.map { it.id }.toSet()
        for (u in accepted) {
            updatePhotoContentLabels(
                id = u.id,
                labels = u.labelsCsv,
                version = version,
                qualityScore = u.qualityScore,
                visualVariant = u.visualVariant
            )
        }
        deleteEmbeddingIds.filter { it in ids }.chunked(SQLITE_BIND_CHUNK).forEach {
            deleteEmbeddingsByPhotoIds(it)
        }
        val verifiedEmbeddings = embeddings.filter { it.photoId in ids }
        if (verifiedEmbeddings.isNotEmpty()) upsertEmbeddings(verifiedEmbeddings)

        accepted.mapNotNull { current[it.id]?.burstGroupId }.distinct().forEach { groupId ->
            val members = getBurstMembers(groupId)
            if (members.none { it.bestInStackUserPinned }) {
                val activeMembers = members.filter { it.photoStatus != PhotoStatus.TRASHED }
                if (activeMembers.size >= 2) {
                    val maxQuality = activeMembers.maxOf { it.qualityScore }
                    val tied = activeMembers.filter { it.qualityScore == maxQuality }
                    val best = tied.firstOrNull { it.isBestInStack }
                        ?: tied.minByOrNull { it.takenAtMillis }
                    if (best != null && activeMembers.any { it.isBestInStack != (it.id == best.id) }) {
                        setAutoBestInStack(groupId, best.id)
                    }
                }
            }
        }
        return accepted.map { it.id }
    }

    @Query("SELECT * FROM photos WHERE id IN (:ids)")
    suspend fun getPhotosByIds(ids: List<Long>): List<PhotoItemEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPhotosIgnoreConflicts(photos: List<PhotoItemEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCompressedCopiesStrict(photos: List<PhotoItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPhotos(photos: List<PhotoItemEntity>)

    @Query("DELETE FROM photos WHERE id IN (:ids)")
    suspend fun deletePhotosByIds(ids: List<Long>)

    @Query("UPDATE photos SET mediaStoreKey = :newKey, contentUri = :uri WHERE id = :id AND mediaStoreKey = :oldKey")
    suspend fun qualifyLegacyIdentity(id: Long, oldKey: String, newKey: String, uri: String)

    @Query(
        "UPDATE photos SET mediaVisibility = 'VISIBLE', lastSeenAtMillis = :seenAtMillis, " +
            "missingSinceMillis = NULL, missingScanCount = 0 WHERE mediaStoreKey IN (:keys)"
    )
    suspend fun markDeviceMediaVisible(keys: List<String>, seenAtMillis: Long)

    @Query("UPDATE photos SET mediaStoreKey = NULL, mediaVisibility = 'TEMPORARILY_INACCESSIBLE' WHERE id IN (:ids)")
    suspend fun detachAmbiguousRows(ids: List<Long>)

    @Query("UPDATE photos SET mediaVisibility = 'TEMPORARILY_INACCESSIBLE' WHERE id IN (:ids)")
    suspend fun markDeviceMediaTemporarilyInaccessible(ids: List<Long>)

    @Query(
        "UPDATE photos SET mediaVisibility = :visibility, " +
            "missingSinceMillis = COALESCE(missingSinceMillis, :scanAtMillis), " +
            "missingScanCount = missingScanCount + 1 WHERE id IN (:ids)"
    )
    suspend fun markDeviceMediaMissing(ids: List<Long>, visibility: String, scanAtMillis: Long)

    @Query(
        "UPDATE photos SET status = :status, trashedAtMillis = :trashedAtMillis, " +
            "reclaimStage = CASE WHEN :status = 'TRASHED' THEN 'APP_STAGED' WHEN :status = 'PURGED' THEN reclaimStage ELSE 'NONE' END, " +
            "trashSource = CASE WHEN :status = 'TRASHED' THEN 'USER' ELSE trashSource END, " +
            "systemTrashedAtMillis = CASE WHEN :status = 'TRASHED' THEN NULL ELSE systemTrashedAtMillis END, " +
            "spaceReleaseVerifiedAtMillis = CASE WHEN :status = 'TRASHED' THEN NULL ELSE spaceReleaseVerifiedAtMillis END " +
            "WHERE id = :id"
    )
    suspend fun updatePhotoStatus(id: Long, status: String, trashedAtMillis: Long?)

    @Query(
        "UPDATE photos SET status = :status, trashedAtMillis = :trashedAtMillis, " +
            "reclaimStage = CASE WHEN :status = 'TRASHED' THEN 'APP_STAGED' WHEN :status = 'PURGED' THEN reclaimStage ELSE 'NONE' END, " +
            "trashSource = CASE WHEN :status = 'TRASHED' THEN 'USER' ELSE trashSource END, " +
            "systemTrashedAtMillis = CASE WHEN :status = 'TRASHED' THEN NULL ELSE systemTrashedAtMillis END, " +
            "spaceReleaseVerifiedAtMillis = CASE WHEN :status = 'TRASHED' THEN NULL ELSE spaceReleaseVerifiedAtMillis END " +
            "WHERE id IN (:ids) AND (status != :status OR trashedAtMillis IS NOT :trashedAtMillis OR " +
            "(:status = 'TRASHED' AND (reclaimStage != 'APP_STAGED' OR trashSource != 'USER' OR " +
            "systemTrashedAtMillis IS NOT NULL OR spaceReleaseVerifiedAtMillis IS NOT NULL)) OR " +
            "(:status NOT IN ('TRASHED', 'PURGED') AND (reclaimStage != 'NONE' OR " +
            "systemTrashedAtMillis IS NOT NULL OR spaceReleaseVerifiedAtMillis IS NOT NULL)))"
    )
    suspend fun updatePhotosStatus(ids: List<Long>, status: String, trashedAtMillis: Long?): Int

    @Query(
        "UPDATE photos SET status = 'UNREVIEWED', trashedAtMillis = NULL, reclaimStage = 'NONE', " +
            "systemTrashedAtMillis = NULL, spaceReleaseVerifiedAtMillis = NULL " +
            "WHERE id IN (:ids) AND status = 'TRASHED'"
    )
    suspend fun restoreTrashedPhotoIds(ids: List<Long>): Int

    @Transaction
    suspend fun restoreTrashedPhotos(ids: List<Long>): List<Long> {
        val restored = mutableListOf<Long>()
        ids.distinct().chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            val stillTrashed = getPhotosByIds(chunk)
                .filter { it.status == PhotoStatus.TRASHED.name }
                .map { it.id }
            if (stillTrashed.isNotEmpty()) {
                val updatedCount = restoreTrashedPhotoIds(stillTrashed)
                restored += stillTrashed.take(updatedCount)
            }
        }
        return restored
    }

    @Query(
        "UPDATE photos SET status = 'TRASHED', trashedAtMillis = :trashedAtMillis, reclaimStage = 'APP_STAGED', " +
            "trashSource = 'USER', systemTrashedAtMillis = NULL, spaceReleaseVerifiedAtMillis = NULL " +
            "WHERE id IN (:ids) AND status NOT IN ('TRASHED', 'PURGED')"
    )
    suspend fun movePhotosToTrashIfActionable(ids: List<Long>, trashedAtMillis: Long): Int

    @Transaction
    suspend fun trashPhotosIfActionable(
        ids: List<Long>,
        trashedAtMillis: Long,
        cleanupStreakDays: Int?
    ): List<Long> {
        if (ids.isEmpty()) return emptyList()
        val changed = mutableListOf<Long>()
        ids.distinct().forEach { id ->
            if (movePhotosToTrashIfActionable(listOf(id), trashedAtMillis) == 1) changed += id
        }
        if (changed.isNotEmpty() && cleanupStreakDays != null) {
            ensureCleanupStatsRow()
            updateCleanupStreakDays(cleanupStreakDays)
        }
        return changed
    }

    @Transaction
    suspend fun updatePhotoStatusWithCleanupStreak(
        id: Long,
        status: String,
        trashedAtMillis: Long?,
        cleanupStreakDays: Int?
    ) {
        updatePhotoStatus(id, status, trashedAtMillis)
        if (cleanupStreakDays != null) {
            ensureCleanupStatsRow()
            updateCleanupStreakDays(cleanupStreakDays)
        }
    }

    @Transaction
    suspend fun updatePhotosStatusWithCleanupStreak(
        ids: List<Long>,
        status: String,
        trashedAtMillis: Long?,
        cleanupStreakDays: Int?
    ): Int {
        var changed = 0
        ids.distinct().chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            changed += updatePhotosStatus(chunk, status, trashedAtMillis)
        }
        if (changed > 0 && cleanupStreakDays != null) {
            ensureCleanupStatsRow()
            updateCleanupStreakDays(cleanupStreakDays)
        }
        return changed
    }

    @Transaction
    suspend fun keepBestAndTrashOthersWithCleanupStreak(
        bestPhotoId: Long,
        otherPhotoIds: List<Long>,
        trashedAtMillis: Long,
        cleanupStreakDays: Int?,
        additionalKeptPhotoIds: List<Long> = emptyList()
    ) {
        val keptPhotoIds = (listOf(bestPhotoId) + additionalKeptPhotoIds).distinct()
        keptPhotoIds.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            updatePhotosStatus(chunk, PhotoStatus.KEPT.name, null)
        }
        otherPhotoIds.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            updatePhotosStatus(chunk, PhotoStatus.TRASHED.name, trashedAtMillis)
        }
        if (cleanupStreakDays != null) {
            ensureCleanupStatsRow()
            updateCleanupStreakDays(cleanupStreakDays)
        }
    }


    @Transaction
    suspend fun commitCleanupPhotoStatusDecision(
        ids: List<Long>,
        status: String,
        trashedAtMillis: Long?,
        cleanupStreakDays: Int?,
        sessionId: String,
        cardKey: String,
        keptDelta: Int,
        favoritedDelta: Int,
        trashedDelta: Int,
        trashedBytesDelta: Long,
        trashedPhotoIds: Set<Long>,
        processedAtMillis: Long,
        action: CleanupSessionActionEntity?,
        keptPhotoIds: List<Long> = emptyList()
    ) {
        val existingCard = getCleanupSessionCard(sessionId, cardKey)
        check(existingCard == null || (!existingCard.processed && !existingCard.decisionRecorded)) {
            "Cleanup card is already processed"
        }
        val primaryIds = ids.distinct()
        val additionalKeptIds = keptPhotoIds.distinct()
        check(primaryIds.isNotEmpty() && additionalKeptIds.none { it in primaryIds }) {
            "Cleanup decision contains invalid photo targets"
        }
        val requestedIds = (primaryIds + additionalKeptIds).distinct()
        val currentRows = requestedIds.chunked(SQLITE_BIND_CHUNK).flatMap { getPhotosByIds(it) }.associateBy { it.id }
        check(currentRows.size == requestedIds.size &&
            primaryIds.all { currentRows[it]?.status != status } &&
            additionalKeptIds.all {
                currentRows[it]?.status !in setOf(PhotoStatus.KEPT.name, PhotoStatus.TRASHED.name, PhotoStatus.PURGED.name)
            }) {
            "Cleanup decision contains missing or already-decided photos"
        }
        val changedCount = updatePhotosStatusWithCleanupStreak(primaryIds, status, trashedAtMillis, cleanupStreakDays)
        val keptChangedCount = additionalKeptIds.chunked(SQLITE_BIND_CHUNK).sumOf { chunk ->
            updatePhotosStatus(chunk, PhotoStatus.KEPT.name, null)
        }
        check(changedCount == primaryIds.size && keptChangedCount == additionalKeptIds.size) {
            "Cleanup decision did not change every requested photo"
        }
        recordCleanupSessionDecision(
            sessionId, cardKey, keptDelta, favoritedDelta, trashedDelta,
            trashedBytesDelta, trashedPhotoIds, processedAtMillis
        )
        action?.let { upsertCleanupSessionAction(it) }
    }

    @Transaction
    suspend fun commitCleanupPhotoAlbumDecision(
        ids: List<Long>,
        status: String,
        cleanupStreakDays: Int?,
        targetAlbumName: String?,
        targetYear: Int?,
        targetMonth: Int?,
        sessionId: String,
        cardKey: String,
        keptDelta: Int,
        favoritedDelta: Int,
        processedAtMillis: Long,
        action: CleanupSessionActionEntity?
    ) {
        val existingCard = getCleanupSessionCard(sessionId, cardKey)
        check(existingCard == null || (!existingCard.processed && !existingCard.decisionRecorded)) {
            "Cleanup card is already processed"
        }
        val requestedIds = ids.distinct()
        val currentRows = requestedIds.chunked(SQLITE_BIND_CHUNK).flatMap { getPhotosByIds(it) }
        check(currentRows.size == requestedIds.size && currentRows.all { row ->
            row.status != status || row.bucketName != targetAlbumName ||
                (targetYear != null && targetMonth != null && (row.year != targetYear || row.month != targetMonth))
        }) { "Cleanup album decision contains missing or unchanged photos" }
        updatePhotosStatusWithCleanupStreak(ids, status, null, cleanupStreakDays)
        ids.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            if (targetYear != null && targetMonth != null) {
                updatePhotosAlbumAndMonth(chunk, targetAlbumName, targetYear, targetMonth)
            } else {
                updatePhotosAlbum(chunk, targetAlbumName)
            }
        }
        recordCleanupSessionDecision(
            sessionId, cardKey, keptDelta, favoritedDelta, 0,
            0L, emptySet(), processedAtMillis
        )
        action?.let { upsertCleanupSessionAction(it) }
    }

    @Transaction
    suspend fun commitCleanupFavoriteStatusDecision(
        ids: List<Long>,
        isFavorite: Boolean,
        favoritedAtMillis: Long?,
        status: String,
        trashedAtMillis: Long?,
        cleanupStreakDays: Int?,
        sessionId: String,
        cardKey: String,
        keptDelta: Int,
        favoritedDelta: Int,
        trashedDelta: Int,
        trashedBytesDelta: Long,
        trashedPhotoIds: Set<Long>,
        processedAtMillis: Long,
        action: CleanupSessionActionEntity?
    ) {
        val existingCard = getCleanupSessionCard(sessionId, cardKey)
        check(existingCard == null || (!existingCard.processed && !existingCard.decisionRecorded)) {
            "Cleanup card is already processed"
        }
        val requestedIds = ids.distinct()
        val currentRows = requestedIds.chunked(SQLITE_BIND_CHUNK).flatMap { getPhotosByIds(it) }
        check(requestedIds.isNotEmpty() && currentRows.size == requestedIds.size && currentRows.all { row ->
            row.isFavorite != isFavorite || row.favoritedAtMillis != favoritedAtMillis ||
                row.status != status || row.trashedAtMillis != trashedAtMillis
        }) { "Cleanup favorite decision contains missing or unchanged photos" }
        ids.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            updatePhotosFavoriteAndStatus(chunk, isFavorite, favoritedAtMillis, status, trashedAtMillis)
        }
        if (cleanupStreakDays != null) {
            ensureCleanupStatsRow()
            updateCleanupStreakDays(cleanupStreakDays)
        }
        recordCleanupSessionDecision(
            sessionId, cardKey, keptDelta, favoritedDelta, trashedDelta,
            trashedBytesDelta, trashedPhotoIds, processedAtMillis
        )
        action?.let { upsertCleanupSessionAction(it) }
    }


    @Transaction
    suspend fun commitCleanupKeepBestDecision(
        bestPhotoId: Long,
        otherPhotoIds: List<Long>,
        trashedAtMillis: Long,
        cleanupStreakDays: Int?,
        sessionId: String,
        cardKey: String,
        keptDelta: Int,
        favoritedDelta: Int,
        trashedDelta: Int,
        trashedBytesDelta: Long,
        trashedPhotoIds: Set<Long>,
        processedAtMillis: Long,
        action: CleanupSessionActionEntity?,
        additionalKeptPhotoIds: List<Long> = emptyList()
    ) {
        val existingCard = getCleanupSessionCard(sessionId, cardKey)
        check(existingCard == null || (!existingCard.processed && !existingCard.decisionRecorded)) {
            "Cleanup card is already processed"
        }
        val additionalKeptIds = additionalKeptPhotoIds.distinct()
        check(otherPhotoIds.none { it == bestPhotoId || it in additionalKeptIds }) {
            "Cleanup burst decision contains conflicting photo targets"
        }
        val requestedIds = (listOf(bestPhotoId) + additionalKeptIds + otherPhotoIds).distinct()
        val currentRows = requestedIds.chunked(SQLITE_BIND_CHUNK).flatMap { getPhotosByIds(it) }.associateBy { it.id }
        check(requestedIds.isNotEmpty() && currentRows.size == requestedIds.size &&
            currentRows[bestPhotoId]?.status !in setOf(PhotoStatus.KEPT.name, PhotoStatus.TRASHED.name, PhotoStatus.PURGED.name) &&
            additionalKeptIds.all { id ->
                currentRows[id]?.status !in setOf(PhotoStatus.KEPT.name, PhotoStatus.TRASHED.name, PhotoStatus.PURGED.name)
            } &&
            otherPhotoIds.distinct().all { id -> currentRows[id]?.status !in setOf(PhotoStatus.TRASHED.name, PhotoStatus.PURGED.name) }) {
            "Cleanup burst decision contains missing or already-decided photos"
        }
        keepBestAndTrashOthersWithCleanupStreak(
            bestPhotoId = bestPhotoId,
            otherPhotoIds = otherPhotoIds,
            trashedAtMillis = trashedAtMillis,
            cleanupStreakDays = cleanupStreakDays,
            additionalKeptPhotoIds = additionalKeptIds
        )
        recordCleanupSessionDecision(
            sessionId, cardKey, keptDelta, favoritedDelta, trashedDelta,
            trashedBytesDelta, trashedPhotoIds, processedAtMillis
        )
        action?.let { upsertCleanupSessionAction(it) }
    }


    @Transaction
    suspend fun commitCleanupFavoriteSubsetStatusDecision(
        ids: List<Long>,
        favoriteIds: List<Long>,
        favoritedAtMillis: Long?,
        status: String,
        cleanupStreakDays: Int?,
        sessionId: String,
        cardKey: String,
        keptDelta: Int,
        favoritedDelta: Int,
        trashedDelta: Int,
        trashedBytesDelta: Long,
        trashedPhotoIds: Set<Long>,
        processedAtMillis: Long,
        action: CleanupSessionActionEntity?
    ) {
        val existingCard = getCleanupSessionCard(sessionId, cardKey)
        check(existingCard == null || (!existingCard.processed && !existingCard.decisionRecorded)) {
            "Cleanup card is already processed"
        }
        val requestedIds = ids.distinct()
        val favoriteIdSet = favoriteIds.toSet()
        val currentRows = requestedIds.chunked(SQLITE_BIND_CHUNK).flatMap { getPhotosByIds(it) }
        check(requestedIds.isNotEmpty() && currentRows.size == requestedIds.size && currentRows.all { row ->
            row.status != status || (row.id in favoriteIdSet && (!row.isFavorite || row.favoritedAtMillis != favoritedAtMillis))
        }) { "Cleanup favorite subset contains missing or unchanged photos" }
        updatePhotosStatusWithCleanupStreak(ids, status, null, cleanupStreakDays)
        favoriteIds.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            updatePhotosFavorite(chunk, true, favoritedAtMillis)
        }
        recordCleanupSessionDecision(
            sessionId, cardKey, keptDelta, favoritedDelta, trashedDelta,
            trashedBytesDelta, trashedPhotoIds, processedAtMillis
        )
        action?.let { upsertCleanupSessionAction(it) }
    }


    @Query("UPDATE photos SET trashSource = 'COMPRESSION_ORIGINAL' WHERE id IN (:ids)")
    suspend fun markCompressionOriginalTrashSources(ids: List<Long>)

    @Query(
        "UPDATE photos SET status = 'PURGED', trashedAtMillis = NULL, reclaimStage = :stage, " +
            "systemTrashedAtMillis = :systemTrashedAtMillis, spaceReleaseVerifiedAtMillis = NULL WHERE id IN (:ids)"
    )
    suspend fun markPhotosPurgedPendingRelease(ids: List<Long>, stage: String, systemTrashedAtMillis: Long)

    @Query("SELECT * FROM photos WHERE status = 'PURGED' AND reclaimStage IN ('SYSTEM_TRASH_PENDING', 'UNKNOWN') AND isSample = 0")
    suspend fun getPendingSystemReleasePhotos(): List<PhotoItemEntity>

    @Query(
        "UPDATE photos SET reclaimStage = :stage, spaceReleaseVerifiedAtMillis = :verifiedAtMillis WHERE id IN (:ids)"
    )
    suspend fun updatePhotosReclaimStage(ids: List<Long>, stage: String, verifiedAtMillis: Long?)

    @Query(
        "UPDATE photos SET status = 'TRASHED', trashedAtMillis = :restoredAtMillis, reclaimStage = 'APP_STAGED', " +
            "systemTrashedAtMillis = NULL, spaceReleaseVerifiedAtMillis = NULL WHERE id IN (:ids)"
    )
    suspend fun restoreSystemTrashPendingPhotos(ids: List<Long>, restoredAtMillis: Long)

    @Query(
        "UPDATE photos SET status = 'PURGED', trashedAtMillis = NULL, reclaimStage = 'FREED_CONFIRMED', " +
            "spaceReleaseVerifiedAtMillis = :verifiedAtMillis WHERE id IN (:ids)"
    )
    suspend fun markExternallyDeletedPhotosFreed(ids: List<Long>, verifiedAtMillis: Long)

    @Query("UPDATE photos SET isFavorite = :isFavorite, favoritedAtMillis = :favoritedAtMillis WHERE id = :id")
    suspend fun updatePhotoFavorite(id: Long, isFavorite: Boolean, favoritedAtMillis: Long?)

    @Query("UPDATE photos SET isFavorite = :isFavorite, favoritedAtMillis = :favoritedAtMillis WHERE id IN (:ids)")
    suspend fun updatePhotosFavorite(ids: List<Long>, isFavorite: Boolean, favoritedAtMillis: Long?)

    @Query(
        "UPDATE photos SET isFavorite = :isFavorite, favoritedAtMillis = :favoritedAtMillis, " +
            "status = :status, trashedAtMillis = :trashedAtMillis, " +
            "reclaimStage = CASE WHEN :status = 'TRASHED' THEN 'APP_STAGED' WHEN :status = 'PURGED' THEN reclaimStage ELSE 'NONE' END, " +
            "trashSource = CASE WHEN :status = 'TRASHED' THEN 'USER' ELSE trashSource END, " +
            "systemTrashedAtMillis = CASE WHEN :status = 'TRASHED' THEN NULL ELSE systemTrashedAtMillis END, " +
            "spaceReleaseVerifiedAtMillis = CASE WHEN :status = 'TRASHED' THEN NULL ELSE spaceReleaseVerifiedAtMillis END " +
            "WHERE id IN (:ids)"
    )
    suspend fun updatePhotosFavoriteAndStatus(
        ids: List<Long>,
        isFavorite: Boolean,
        favoritedAtMillis: Long?,
        status: String,
        trashedAtMillis: Long?
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavoriteTimestampTombstones(rows: List<DeviceFavoriteTimestampEntity>)

    @Query("SELECT * FROM device_favorite_timestamps")
    suspend fun getFavoriteTimestampTombstones(): List<DeviceFavoriteTimestampEntity>

    @Query("DELETE FROM device_favorite_timestamps WHERE mediaStoreKey IN (:keys)")
    suspend fun deleteFavoriteTimestampTombstones(keys: List<String>)

    @Query("UPDATE photos SET bucketName = :bucketName WHERE id IN (:ids)")
    suspend fun updatePhotosAlbum(ids: List<Long>, bucketName: String?)

    @Query("UPDATE photos SET bucketName = :bucketName, year = :year, month = :month WHERE id IN (:ids)")
    suspend fun updatePhotosAlbumAndMonth(ids: List<Long>, bucketName: String?, year: Int, month: Int)

    @Query("UPDATE photos SET bucketName = :bucketName, year = :year, month = :month WHERE id = :id")
    suspend fun updatePhotoAlbumAndMonth(id: Long, bucketName: String?, year: Int, month: Int)

    @Query(
        "UPDATE photos SET status = :status, trashedAtMillis = :trashedAtMillis, " +
            "isFavorite = :isFavorite, favoritedAtMillis = :favoritedAtMillis, bucketName = :bucketName, year = :year, month = :month, " +
            "reclaimStage = CASE WHEN :status = 'TRASHED' THEN 'APP_STAGED' WHEN :status = 'PURGED' THEN reclaimStage ELSE 'NONE' END, " +
            "systemTrashedAtMillis = CASE WHEN :status = 'TRASHED' THEN NULL ELSE systemTrashedAtMillis END, " +
            "spaceReleaseVerifiedAtMillis = CASE WHEN :status = 'TRASHED' THEN NULL ELSE spaceReleaseVerifiedAtMillis END " +
            "WHERE id = :id"
    )
    suspend fun restorePhotoState(
        id: Long,
        status: String,
        trashedAtMillis: Long?,
        isFavorite: Boolean,
        favoritedAtMillis: Long?,
        bucketName: String?,
        year: Int,
        month: Int
    )

    @Query(
        "UPDATE photos SET status = :status, trashedAtMillis = :trashedAtMillis, " +
            "isFavorite = :isFavorite, favoritedAtMillis = :favoritedAtMillis, bucketName = :bucketName, year = :year, month = :month, " +
            "locationName = :locationName, latitude = :latitude, longitude = :longitude, gpsScanned = :gpsScanned, " +
            "reclaimStage = CASE WHEN :status = 'TRASHED' THEN 'APP_STAGED' WHEN :status = 'PURGED' THEN reclaimStage ELSE 'NONE' END, " +
            "systemTrashedAtMillis = CASE WHEN :status = 'TRASHED' THEN NULL ELSE systemTrashedAtMillis END, " +
            "spaceReleaseVerifiedAtMillis = CASE WHEN :status = 'TRASHED' THEN NULL ELSE spaceReleaseVerifiedAtMillis END " +
            "WHERE id = :id"
    )
    suspend fun restorePhotoStateWithLocation(
        id: Long,
        status: String,
        trashedAtMillis: Long?,
        isFavorite: Boolean,
        favoritedAtMillis: Long?,
        bucketName: String?,
        year: Int,
        month: Int,
        locationName: String?,
        latitude: Double?,
        longitude: Double?,
        gpsScanned: Boolean
    )

    @Query("UPDATE photos SET fileSizeBytes = :fileSizeBytes, widthPx = :widthPx, heightPx = :heightPx WHERE id = :id")
    suspend fun updatePhotoSizeAndDimensions(id: Long, fileSizeBytes: Long, widthPx: Int, heightPx: Int)

    @Query("UPDATE photos SET locationName = :locationName, latitude = :latitude, longitude = :longitude, gpsScanned = 1 WHERE id = :id AND (locationName IS NOT :locationName OR latitude IS NOT :latitude OR longitude IS NOT :longitude OR gpsScanned != 1)")
    suspend fun updatePhotoLocationAndScanned(id: Long, locationName: String?, latitude: Double?, longitude: Double?): Int

    @Query("UPDATE photos SET gpsScanned = 1 WHERE id IN (:ids)")
    suspend fun markPhotosGpsScanned(ids: List<Long>)

    @Query("SELECT * FROM photos WHERE burstGroupId = :groupId AND status != 'PURGED'")
    suspend fun getBurstMembers(groupId: String): List<PhotoItemEntity>

    @Query(
        "UPDATE photos SET isBestInStack = CASE WHEN id = :bestPhotoId THEN 1 ELSE 0 END, " +
            "bestInStackUserPinned = CASE WHEN id = :bestPhotoId THEN 1 ELSE 0 END WHERE burstGroupId = :groupId"
    )
    suspend fun setBestInStack(groupId: String, bestPhotoId: Long)

    @Query(
        "UPDATE photos SET isBestInStack = CASE WHEN id = :bestPhotoId THEN 1 ELSE 0 END, " +
            "bestInStackUserPinned = 0 WHERE burstGroupId = :groupId"
    )
    suspend fun setAutoBestInStack(groupId: String, bestPhotoId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMonthStamp(stamp: MonthStampEntity)

    @Query("DELETE FROM month_stamps WHERE yearMonthKey = :yearMonthKey")
    suspend fun deleteMonthStamp(yearMonthKey: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCleanupStats(stats: CleanupStatsEntity)

    @Query("INSERT OR IGNORE INTO cleanup_stats (id, totalPurgedBytes, totalPurgedCount, cleanedStreakDays, totalCompressedSavedBytes, totalCompressedCount, pendingSystemTrashBytes, pendingSystemTrashCount) VALUES (1, 0, 0, 1, 0, 0, 0, 0)")
    suspend fun ensureCleanupStatsRow()

    @Query("UPDATE cleanup_stats SET cleanedStreakDays = :streakDays WHERE id = 1")
    suspend fun updateCleanupStreakDays(streakDays: Int)

    @Query("SELECT * FROM cleanup_stats WHERE id = 1")
    suspend fun getCleanupStatsSync(): CleanupStatsEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMediaOperation(operation: MediaOperationJournalEntity)

    @Query("SELECT * FROM media_operation_journal WHERE operationId = :operationId")
    suspend fun getMediaOperation(operationId: String): MediaOperationJournalEntity?

    @Query("SELECT COUNT(*) FROM media_operation_journal WHERE stage NOT IN ('COMPLETED', 'FAILED', 'ACKNOWLEDGED')")
    suspend fun countUnresolvedMediaOperations(): Int

    @Query("SELECT * FROM media_operation_journal WHERE stage NOT IN ('COMPLETED', 'FAILED', 'ACKNOWLEDGED') ORDER BY createdAtMillis")
    suspend fun getUnresolvedMediaOperations(): List<MediaOperationJournalEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM photos WHERE contentUri = :targetUri OR mediaStoreKey = :targetKey OR mediaStoreKey LIKE '%|' || :targetKey || '|%')")
    suspend fun isCompressionArtifactIndexed(targetUri: String, targetKey: String): Boolean

    @Query("UPDATE media_operation_journal SET stage = :nextStage, targetContentUri = :targetUri, updatedAtMillis = :now, lastError = :error WHERE operationId = :operationId AND stage = :expectedStage")
    suspend fun transitionMediaOperation(
        operationId: String, expectedStage: String, nextStage: String,
        targetUri: String?, now: Long, error: String?
    ): Int

    @Query("UPDATE media_operation_journal SET stage = 'NEEDS_RECONCILIATION', updatedAtMillis = :now, lastError = :error WHERE operationId = :operationId AND stage NOT IN ('COMPLETED', 'FAILED', 'ACKNOWLEDGED')")
    suspend fun markMediaOperationNeedsReconciliation(operationId: String, now: Long, error: String)

    @Query("SELECT * FROM media_operation_journal WHERE stage = 'NEEDS_RECONCILIATION' ORDER BY createdAtMillis DESC")
    fun observeRecoveryOperations(): Flow<List<MediaOperationJournalEntity>>

    // Acknowledgement only closes the record; it must never mutate the media itself.
    @Query("UPDATE media_operation_journal SET stage = 'ACKNOWLEDGED', updatedAtMillis = :now WHERE operationId = :operationId AND stage = 'NEEDS_RECONCILIATION'")
    suspend fun acknowledgeRecoveryOperation(operationId: String, now: Long): Int

    @Insert
    suspend fun insertVaultSelection(items: List<VaultSelectionEntity>)

    @Query("""SELECT s.* FROM vault_selection s JOIN photos p ON p.id = s.photoId
        WHERE s.resolved = 0 AND p.status = 'TRASHED' AND p.trashedAtMillis IS s.stagedAtMillis
        AND p.mediaStoreKey IS s.mediaStoreKey ORDER BY s.rowid""")
    fun observeOpenVaultSelection(): Flow<List<VaultSelectionEntity>>

    @Query("SELECT * FROM vault_selection WHERE operationId = :operationId AND resolved = 0 ORDER BY rowid")
    suspend fun openVaultSelection(operationId: String): List<VaultSelectionEntity>

    @Query("SELECT COUNT(*) FROM vault_selection WHERE operationId = :operationId AND resolved = 1")
    suspend fun countResolvedVaultItems(operationId: String): Int

    @Query("SELECT DISTINCT operationId FROM vault_selection WHERE resolved = 0 AND consent = 'GRANTED'")
    suspend fun grantedVaultOperations(): List<String>

    @Query("UPDATE vault_selection SET consent = :result WHERE operationId = :operationId AND consent = 'AWAITING' AND resolved = 0")
    suspend fun recordVaultResult(operationId: String, result: String): Int

    @Query("""UPDATE vault_selection SET consent = :result WHERE operationId = :operationId AND
        photoId = :photoId AND consent = :expected AND resolved = 0""")
    suspend fun transitionLegacyConsent(operationId: String, photoId: Long, expected: String, result: String): Int

    @Query("UPDATE vault_selection SET resolved = 1 WHERE photoId IN (:ids) AND resolved = 0")
    suspend fun retireVaultSelection(ids: List<Long>)

    @Transaction
    suspend fun beginVaultSelection(operationId: String, expected: List<PhotoItemEntity>): Boolean {
        val selection = expected.distinctBy { it.id }.map {
            VaultSelectionEntity(operationId, it.id, it.mediaStoreKey, it.trashedAtMillis)
        }
        val rows = selection.map { it.photoId }.chunked(SQLITE_BIND_CHUNK).flatMap { getPhotosByIds(it) }.associateBy { it.id }
        if (selection.isEmpty() || selection.any { item -> rows[item.photoId]?.let(item::matches) != true }) return false
        selection.map { it.photoId }.chunked(SQLITE_BIND_CHUNK).forEach { retireVaultSelection(it) }
        insertVaultSelection(selection)
        return true
    }

    /** Re-read staged identity, consent and timestamps after the provider round trip. */
    @Transaction
    suspend fun commitVaultEvidence(operationId: String, proven: Set<Long>, legacyDelete: Boolean, now: Long): VaultConfirmation {
        val selection = openVaultSelection(operationId)
        val rows = proven.chunked(SQLITE_BIND_CHUNK).flatMap { getPhotosByIds(it) }.associateBy { it.id }
        val confirmed = selection.filter { item ->
            item.photoId in proven && (item.consent == "GRANTED" || (legacyDelete && item.consent == "AWAITING")) &&
                rows[item.photoId]?.let(item::matches) == true
        }.map { it.photoId }.toSet()
        val bytes = commitVaultPurge(confirmed.toList(), legacyDelete, now)
        return VaultConfirmation(confirmed, bytes, selection.size - confirmed.size)
    }

    /** Idempotent local accounting after a successful system trash/delete operation. */
    @Transaction
    suspend fun commitVaultPurge(ids: List<Long>, immediateRelease: Boolean, now: Long): Long {
        val currentRows = ids.distinct().chunked(SQLITE_BIND_CHUNK).flatMap { getPhotosByIds(it) }
        val eligible = currentRows.filter {
            it.status == PhotoStatus.TRASHED.name && it.canPurge
        }
        eligible.map { it.id }.chunked(SQLITE_BIND_CHUNK).forEach { retireVaultSelection(it) }
        val samples = eligible.filter { it.isSample }
        val devices = eligible.filter { !it.isSample }
        samples.map { it.id }.chunked(SQLITE_BIND_CHUNK).forEach {
            markPhotosPurgedPendingRelease(it, ReclaimStage.FREED_CONFIRMED.name, now)
        }
        if (devices.isEmpty()) return 0L
        val bytes = devices.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
        val stage = if (immediateRelease) ReclaimStage.FREED_CONFIRMED else ReclaimStage.SYSTEM_TRASH_PENDING
        devices.map { it.id }.chunked(SQLITE_BIND_CHUNK).forEach {
            markPhotosPurgedPendingRelease(it, stage.name, now)
        }
        val stats = getCleanupStatsSync() ?: CleanupStatsEntity()
        upsertCleanupStats(
            if (immediateRelease) stats.copy(
                totalPurgedBytes = stats.totalPurgedBytes + devices.sumOf { it.netReleaseBytes },
                totalPurgedCount = stats.totalPurgedCount + devices.size
            ) else stats.copy(
                pendingSystemTrashBytes = stats.pendingSystemTrashBytes + bytes,
                pendingSystemTrashCount = stats.pendingSystemTrashCount + devices.size
            )
        )
        return if (immediateRelease) devices.sumOf { it.netReleaseBytes } else bytes
    }

    /** Recheck the state inside the transaction; repeated reconciliation cannot double count. */
    @Transaction
    suspend fun commitConfirmedSystemReleases(confirmedIds: List<Long>, unknownIds: List<Long>, now: Long): Int {
        val pending = getPendingSystemReleasePhotos().associateBy { it.id }
        val unknown = unknownIds.distinct().filter { it in pending && it !in confirmedIds }
        unknown.chunked(SQLITE_BIND_CHUNK).forEach {
            updatePhotosReclaimStage(it, ReclaimStage.UNKNOWN.name, null)
        }
        val confirmed = confirmedIds.distinct().mapNotNull { pending[it] }
        if (confirmed.isEmpty()) return 0
        confirmed.map { it.id }.chunked(SQLITE_BIND_CHUNK).forEach {
            updatePhotosReclaimStage(it, ReclaimStage.FREED_CONFIRMED.name, now)
        }
        val bytes = confirmed.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
        val stats = getCleanupStatsSync() ?: CleanupStatsEntity()
        upsertCleanupStats(stats.copy(
            totalPurgedBytes = stats.totalPurgedBytes + confirmed.sumOf { it.netReleaseBytes },
            totalPurgedCount = stats.totalPurgedCount + confirmed.size,
            pendingSystemTrashBytes = (stats.pendingSystemTrashBytes - bytes).coerceAtLeast(0L),
            pendingSystemTrashCount = (stats.pendingSystemTrashCount - confirmed.size).coerceAtLeast(0)
        ))
        return confirmed.size
    }

    @Query("UPDATE photos SET retainedCopyBytes = COALESCE(retainedCopyBytes, 0) + :copyBytes WHERE id = :id AND isSample = 0")
    suspend fun addRetainedCompressionCopy(id: Long, copyBytes: Long)

    // ---- Resumable cleanup sessions ----

    @Query("SELECT * FROM cleanup_sessions WHERE state = 'ACTIVE' ORDER BY updatedAtMillis DESC LIMIT 1")
    fun observeActiveCleanupSession(): Flow<CleanupSessionEntity?>

    @Query("SELECT * FROM cleanup_sessions WHERE state = 'ACTIVE' ORDER BY updatedAtMillis DESC LIMIT 1")
    suspend fun getActiveCleanupSession(): CleanupSessionEntity?

    @Query("SELECT * FROM cleanup_session_cards WHERE sessionId = :sessionId ORDER BY ordinal")
    fun observeCleanupSessionCards(sessionId: String): Flow<List<CleanupSessionCardEntity>>

    @Query("SELECT * FROM cleanup_session_cards WHERE sessionId = :sessionId ORDER BY ordinal")
    suspend fun getCleanupSessionCards(sessionId: String): List<CleanupSessionCardEntity>

    @Query("SELECT * FROM cleanup_sessions WHERE sessionId = :sessionId")
    suspend fun getCleanupSession(sessionId: String): CleanupSessionEntity?

    @Query("SELECT * FROM cleanup_session_cards WHERE sessionId = :sessionId AND cardKey = :cardKey")
    suspend fun getCleanupSessionCard(sessionId: String, cardKey: String): CleanupSessionCardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCleanupSession(session: CleanupSessionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCleanupSessionCards(cards: List<CleanupSessionCardEntity>)

    @Query("UPDATE cleanup_sessions SET state = 'ABANDONED', updatedAtMillis = :updatedAtMillis WHERE state = 'ACTIVE'")
    suspend fun abandonActiveCleanupSessions(updatedAtMillis: Long)

    @Query("UPDATE cleanup_sessions SET state = 'ABANDONED', updatedAtMillis = :updatedAtMillis WHERE sessionId = :sessionId")
    suspend fun abandonCleanupSession(sessionId: String, updatedAtMillis: Long)

    @Query("UPDATE cleanup_sessions SET state = 'COMPLETED', updatedAtMillis = :updatedAtMillis WHERE sessionId = :sessionId AND NOT EXISTS (SELECT 1 FROM cleanup_session_cards WHERE sessionId = :sessionId AND processed = 0)")
    suspend fun completeCleanupSession(sessionId: String, updatedAtMillis: Long)

    @Query(
        "UPDATE cleanup_sessions SET state = 'ACTIVE', updatedAtMillis = :updatedAtMillis WHERE sessionId = :sessionId AND " +
            "NOT EXISTS (SELECT 1 FROM cleanup_sessions AS other WHERE other.state = 'ACTIVE' AND other.sessionId != :sessionId)"
    )
    suspend fun reopenCleanupSession(sessionId: String, updatedAtMillis: Long)

    @Query("SELECT COALESCE(MAX(ordinal), -1) FROM cleanup_session_cards WHERE sessionId = :sessionId")
    suspend fun getCleanupSessionMaxCardOrdinal(sessionId: String): Int

    @Query("UPDATE cleanup_sessions SET updatedAtMillis = :updatedAtMillis WHERE sessionId = :sessionId")
    suspend fun touchCleanupSession(sessionId: String, updatedAtMillis: Long)

    @Query("UPDATE cleanup_sessions SET trashedPhotoIdsCsv = :trashedPhotoIdsCsv, updatedAtMillis = :updatedAtMillis WHERE sessionId = :sessionId")
    suspend fun updateCleanupSessionTrashedPhotoIds(sessionId: String, trashedPhotoIdsCsv: String, updatedAtMillis: Long)

    @Query("UPDATE cleanup_session_cards SET processed = 1, processedAtMillis = :processedAtMillis WHERE sessionId = :sessionId AND cardKey = :cardKey")
    suspend fun markCleanupSessionCardProcessed(sessionId: String, cardKey: String, processedAtMillis: Long)

    @Query("UPDATE cleanup_session_cards SET processed = 1, processedAtMillis = :processedAtMillis, decisionRecorded = 1 WHERE sessionId = :sessionId AND cardKey = :cardKey")
    suspend fun markCleanupSessionDecisionProcessed(sessionId: String, cardKey: String, processedAtMillis: Long)

    @Query("UPDATE cleanup_session_cards SET processed = 0, processedAtMillis = NULL, decisionRecorded = 0 WHERE sessionId = :sessionId AND cardKey = :cardKey")
    suspend fun markCleanupSessionCardUnprocessed(sessionId: String, cardKey: String)

    @Query("UPDATE cleanup_session_cards SET processed = 1, processedAtMillis = :processedAtMillis WHERE sessionId = :sessionId AND cardKey IN (:cardKeys)")
    suspend fun markCleanupSessionCardsProcessed(sessionId: String, cardKeys: List<String>, processedAtMillis: Long)

    @Transaction
    suspend fun skipCleanupSessionCards(sessionId: String, cardKeys: List<String>, processedAtMillis: Long) {
        cardKeys.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            markCleanupSessionCardsProcessed(sessionId, chunk, processedAtMillis)
        }
    }

    @Query(
        "UPDATE cleanup_sessions SET " +
            "keptCount = MAX(0, keptCount + :keptDelta), " +
            "favoritedCount = MAX(0, favoritedCount + :favoritedDelta), " +
            "trashedCount = MAX(0, trashedCount + :trashedDelta), " +
            "trashedBytes = MAX(0, trashedBytes + :trashedBytesDelta), " +
            "updatedAtMillis = :updatedAtMillis " +
            "WHERE sessionId = :sessionId"
    )
    suspend fun applyCleanupSessionSummaryDelta(
        sessionId: String,
        keptDelta: Int,
        favoritedDelta: Int,
        trashedDelta: Int,
        trashedBytesDelta: Long,
        updatedAtMillis: Long
    )

    @Transaction
    suspend fun createCleanupSession(session: CleanupSessionEntity, cardKeys: List<String>) {
        abandonActiveCleanupSessions(session.createdAtMillis)
        upsertCleanupSession(session)
        insertCleanupSessionCards(
            cardKeys.mapIndexed { index, key ->
                CleanupSessionCardEntity(
                    sessionId = session.sessionId,
                    cardKey = key,
                    ordinal = index
                )
            }
        )
    }

    @Transaction
    suspend fun syncCleanupSessionCards(sessionId: String, cardKeys: List<String>, updatedAtMillis: Long) {
        val existingKeys = getCleanupSessionCards(sessionId).mapTo(HashSet()) { it.cardKey }
        val missingKeys = cardKeys.filter { it !in existingKeys }
        if (missingKeys.isNotEmpty()) {
            val maxOrdinal = getCleanupSessionMaxCardOrdinal(sessionId)
            insertCleanupSessionCards(
                missingKeys.mapIndexed { index, key ->
                    CleanupSessionCardEntity(
                        sessionId = sessionId,
                        cardKey = key,
                        ordinal = maxOrdinal + index + 1
                    )
                }
            )
            touchCleanupSession(sessionId, updatedAtMillis)
        }
    }

    @Transaction
    suspend fun recordCleanupSessionDecision(
        sessionId: String,
        cardKey: String,
        keptDelta: Int,
        favoritedDelta: Int,
        trashedDelta: Int,
        trashedBytesDelta: Long,
        trashedPhotoIds: Set<Long> = emptySet(),
        processedAtMillis: Long
    ) {
        val existingCard = getCleanupSessionCard(sessionId, cardKey)
        if (existingCard == null) {
            insertCleanupSessionCards(
                listOf(
                    CleanupSessionCardEntity(
                        sessionId = sessionId,
                        cardKey = cardKey,
                        ordinal = getCleanupSessionMaxCardOrdinal(sessionId) + 1,
                        processed = true,
                        processedAtMillis = processedAtMillis,
                        decisionRecorded = true
                    )
                )
            )
        } else {
            markCleanupSessionDecisionProcessed(sessionId, cardKey, processedAtMillis)
        }
        if (existingCard?.decisionRecorded == true) return

        val session = getCleanupSession(sessionId)
        if (session != null && trashedPhotoIds.isNotEmpty()) {
            updateCleanupSessionTrashedPhotoIds(
                sessionId = sessionId,
                trashedPhotoIdsCsv = (session.trashedPhotoIds + trashedPhotoIds).joinToString(","),
                updatedAtMillis = processedAtMillis
            )
        }
        applyCleanupSessionSummaryDelta(
            sessionId = sessionId,
            keptDelta = keptDelta,
            favoritedDelta = favoritedDelta,
            trashedDelta = trashedDelta,
            trashedBytesDelta = trashedBytesDelta,
            updatedAtMillis = processedAtMillis
        )
    }

    @Transaction
    suspend fun rollbackCleanupSessionDecision(
        sessionId: String,
        cardKey: String,
        keptDelta: Int,
        favoritedDelta: Int,
        trashedDelta: Int,
        trashedBytesDelta: Long,
        trashedPhotoIds: Set<Long> = emptySet(),
        updatedAtMillis: Long
    ) {
        val existingCard = getCleanupSessionCard(sessionId, cardKey) ?: return
        if (!existingCard.decisionRecorded) return
        markCleanupSessionCardUnprocessed(sessionId, cardKey)
        reopenCleanupSession(sessionId, updatedAtMillis)

        val session = getCleanupSession(sessionId)
        if (session != null && trashedPhotoIds.isNotEmpty()) {
            updateCleanupSessionTrashedPhotoIds(
                sessionId = sessionId,
                trashedPhotoIdsCsv = (session.trashedPhotoIds - trashedPhotoIds).joinToString(","),
                updatedAtMillis = updatedAtMillis
            )
        }
        applyCleanupSessionSummaryDelta(
            sessionId = sessionId,
            keptDelta = -keptDelta,
            favoritedDelta = -favoritedDelta,
            trashedDelta = -trashedDelta,
            trashedBytesDelta = -trashedBytesDelta,
            updatedAtMillis = updatedAtMillis
        )
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun upsertCleanupSessionAction(action: CleanupSessionActionEntity)

    @Query("SELECT * FROM cleanup_session_actions WHERE sessionId = :sessionId AND undoneAtMillis IS NULL ORDER BY createdAtMillis ASC, actionId ASC")
    suspend fun getActiveCleanupSessionActions(sessionId: String): List<CleanupSessionActionEntity>

    @Query("UPDATE cleanup_session_actions SET undoneAtMillis = :undoneAtMillis WHERE sessionId = :sessionId AND snapshotId = :snapshotId AND undoneAtMillis IS NULL")
    suspend fun markCleanupSessionActionUndone(sessionId: String, snapshotId: Long, undoneAtMillis: Long): Int


    @Query("SELECT id FROM photos WHERE isSample = 1")
    suspend fun getSamplePhotoIds(): List<Long>

    @Query("DELETE FROM photos WHERE isSample = 1")
    suspend fun deleteSamplePhotos(): Int

    @Query("""DELETE FROM month_stamps WHERE NOT EXISTS (
        SELECT 1 FROM photos WHERE isSample = 0 AND photos.year = month_stamps.year AND photos.month = month_stamps.month)""")
    suspend fun removeSampleOnlyStamps()

    @Transaction
    suspend fun removeSampleArchive(): Int {
        removeSampleOnlyStamps()
        val sampleIds = getSamplePhotoIds()
        sampleIds.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            deleteEmbeddingsByPhotoIds(chunk)
            deletePhotoTextStatesForIds(chunk)
            deletePhotoTextFtsRows(chunk)
        }
        return deleteSamplePhotos()
    }

    @Transaction
    suspend fun replaceSampleArchive(photos: List<PhotoItemEntity>, stamps: List<MonthStampEntity>) {
        removeSampleArchive()
        insertPhotos(photos)
        for (stamp in stamps) {
            if (getPhotosForMonth(stamp.year, stamp.month).all { it.isSample }) upsertMonthStamp(stamp)
        }
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertYearbookCover(config: YearbookCoverConfigEntity)

    @Query("DELETE FROM yearbook_covers WHERE year = :year")
    suspend fun deleteYearbookCover(year: Int)

    /**
     * Commits an entire MediaStore delta sync inside a single SQLite transaction so Room emits
     * at most ONE Flow invalidation instead of hundreds, and safely chunks IN(...) clauses under 999 params.
     */
    @Transaction
    suspend fun updateDeviceMediaMetadataBatch(items: List<PhotoItemEntity>) {
        for (item in items) {
            val key = item.mediaStoreKey ?: continue
            val staleTextIds = getStalePhotoTextIndexIdsForMediaKey(key, item.ocrSourceSignature())
            if (staleTextIds.isNotEmpty()) {
                deletePhotoTextFtsRows(staleTextIds)
                deleteStalePhotoTextIndexForMediaKey(key, item.ocrSourceSignature())
            }
            updateDeviceMediaMetadata(
                mediaStoreKey = key,
                durationMs = item.durationMs,
                mimeType = item.mimeType,
                imageFormat = item.imageFormat,
                mediaSubtype = item.mediaSubtype,
                isAnimated = item.isAnimated,
                motionPhotoType = item.motionPhotoType,
                motionVideoUri = item.motionVideoUri,
                motionVideoDurationMs = item.motionVideoDurationMs,
                motionVideoOffset = item.motionVideoOffset,
                motionVideoLength = item.motionVideoLength,
                pairedMediaStoreKey = item.pairedMediaStoreKey,
                fileSizeBytes = item.fileSizeBytes,
                widthPx = item.widthPx,
                heightPx = item.heightPx,
            )
        }
    }

    @Transaction
    suspend fun syncDeviceMediaBatch(
        vanishedIds: List<Long>,
        newItems: List<PhotoItemEntity>,
        invalidateMonthKeys: List<String>,
        deleteSamples: Boolean,
        metadataUpdates: List<PhotoItemEntity> = emptyList(),
        favoriteTrueIds: List<Long> = emptyList(),
        favoriteFalseIds: List<Long> = emptyList(),
        favoriteTrueAtMillis: Long? = null,
        favoriteTimestampTombstones: List<DeviceFavoriteTimestampEntity> = emptyList(),
        scannedMediaKeys: List<String> = emptyList(),
        temporarilyInaccessibleIds: List<Long> = emptyList(),
        missingGraceIds: List<Long> = emptyList(),
        confirmedRemovedIds: List<Long> = emptyList(),
        externallyDeletedTrashedIds: List<Long> = emptyList(),
        restoredSystemTrashIds: List<Long> = emptyList(),
        scannedAtMillis: Long = 0L,
        confirmedSystemTrashIds: List<Long> = emptyList(),
        isCurrent: () -> Boolean = { true },
        qualifiedLegacyRows: Map<DeviceMediaSyncRow, PhotoItemEntity> = emptyMap(),
        detachedLegacyIds: List<Long> = emptyList()
    ) {
        check(isCurrent()) { "Authorization changed before scan transaction" }
        for ((old, item) in qualifiedLegacyRows) {
            qualifyLegacyIdentity(old.id, requireNotNull(old.mediaStoreKey), requireNotNull(item.mediaStoreKey), requireNotNull(item.contentUri))
        }
        for (ids in detachedLegacyIds.chunked(SQLITE_BIND_CHUNK)) detachAmbiguousRows(ids)
        if (favoriteTimestampTombstones.isNotEmpty()) {
            upsertFavoriteTimestampTombstones(favoriteTimestampTombstones)
        }
        scannedMediaKeys.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            deleteFavoriteTimestampTombstones(chunk)
        }
        favoriteTrueIds.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            updatePhotosFavorite(chunk, true, favoriteTrueAtMillis)
        }
        favoriteFalseIds.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            updatePhotosFavorite(chunk, false, null)
        }
        if (metadataUpdates.isNotEmpty()) {
            updateDeviceMediaMetadataBatch(metadataUpdates)
        }
        scannedMediaKeys.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            markDeviceMediaVisible(chunk, scannedAtMillis)
        }
        temporarilyInaccessibleIds.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            markDeviceMediaTemporarilyInaccessible(chunk)
        }
        missingGraceIds.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            markDeviceMediaMissing(chunk, "MISSING_GRACE", scannedAtMillis)
        }
        confirmedRemovedIds.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            markDeviceMediaMissing(chunk, "CONFIRMED_REMOVED", scannedAtMillis)
        }
        if (externallyDeletedTrashedIds.isNotEmpty()) {
            val eligible = externallyDeletedTrashedIds.distinct().chunked(SQLITE_BIND_CHUNK)
                .flatMap { getPhotosByIds(it) }
                .filter { !it.isSample && it.status == PhotoStatus.TRASHED.name &&
                    it.mediaVisibility == MediaVisibility.CONFIRMED_REMOVED.name &&
                    it.motionPhotoKind != MotionPhotoType.PAIRED }
            if (eligible.isNotEmpty()) {
                eligible.map { it.id }.chunked(SQLITE_BIND_CHUNK).forEach {
                    markExternallyDeletedPhotosFreed(it, scannedAtMillis)
                    retireVaultSelection(it)
                }
                val current = getCleanupStatsSync() ?: CleanupStatsEntity()
                upsertCleanupStats(current.copy(
                    totalPurgedBytes = current.totalPurgedBytes + eligible.sumOf { it.netReleaseBytes },
                    totalPurgedCount = current.totalPurgedCount + eligible.size
                ))
            }
        }
        if (confirmedSystemTrashIds.isNotEmpty()) commitVaultPurge(confirmedSystemTrashIds, false, scannedAtMillis)
        if (restoredSystemTrashIds.isNotEmpty()) {
            val eligible = restoredSystemTrashIds.distinct().chunked(SQLITE_BIND_CHUNK)
                .flatMap { getPhotosByIds(it) }
                .filter { !it.isSample && it.status == PhotoStatus.PURGED.name &&
                    it.reclaimStage in listOf(ReclaimStage.SYSTEM_TRASH_PENDING.name, ReclaimStage.UNKNOWN.name) }
            if (eligible.isNotEmpty()) {
                eligible.map { it.id }.chunked(SQLITE_BIND_CHUNK).forEach {
                    restoreSystemTrashPendingPhotos(it, scannedAtMillis)
                }
                val current = getCleanupStatsSync() ?: CleanupStatsEntity()
                upsertCleanupStats(current.copy(
                    pendingSystemTrashBytes = (current.pendingSystemTrashBytes - eligible.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }).coerceAtLeast(0L),
                    pendingSystemTrashCount = (current.pendingSystemTrashCount - eligible.size).coerceAtLeast(0)
                ))
            }
        }
        if (newItems.isNotEmpty()) {
            newItems.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
                insertPhotosIgnoreConflicts(chunk)
            }
            invalidateMonthKeys.forEach { key ->
                deleteMonthStamp(key)
            }
        }
        if (deleteSamples) {
            removeSampleArchive()
        }
        if (deleteSamples || confirmedRemovedIds.isNotEmpty()) deleteOrphanedEmbeddings()
        check(isCurrent()) { "Authorization changed during scan transaction" }
    }

    /**
     * Commits a batch of resolved + unlocated GPS scan results in a single SQLite transaction,
     * drastically cutting Room Flow invalidations from O(N) down to O(N / 64).
     */
    @Transaction
    suspend fun applyGpsBatch(
        located: List<LocationBatchUpdate>,
        unlocatedIds: List<Long>
    ) {
        located.forEach { update ->
            updatePhotoLocationAndScanned(
                id = update.id,
                locationName = update.locationName,
                latitude = update.latitude,
                longitude = update.longitude
            )
        }
        if (unlocatedIds.isNotEmpty()) {
            unlocatedIds.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
                markPhotosGpsScanned(chunk)
            }
        }
    }

    /**
     * Atomically restores all photos in an Undo snapshot in a single SQLite transaction
     * so Room emits exactly ONE consistent snapshot update (preventing half-restored burst churn).
     */
    @Transaction
    suspend fun rollbackCleanupDecisionAndRestorePhotoStates(
        restores: List<PhotoRestoreSpec>,
        sessionId: String,
        cardKey: String,
        keptDelta: Int,
        favoritedDelta: Int,
        trashedDelta: Int,
        trashedBytesDelta: Long,
        trashedPhotoIds: Set<Long>,
        snapshotId: Long,
        updatedAtMillis: Long
    ) {
        restorePhotoStatesBatch(restores)
        rollbackCleanupSessionDecision(
            sessionId = sessionId,
            cardKey = cardKey,
            keptDelta = keptDelta,
            favoritedDelta = favoritedDelta,
            trashedDelta = trashedDelta,
            trashedBytesDelta = trashedBytesDelta,
            trashedPhotoIds = trashedPhotoIds,
            updatedAtMillis = updatedAtMillis
        )
        markCleanupSessionActionUndone(
            sessionId = sessionId,
            snapshotId = snapshotId,
            undoneAtMillis = updatedAtMillis
        )
    }

    @Transaction
    suspend fun restorePhotoStatesBatch(
        restores: List<PhotoRestoreSpec>
    ) {
        for (spec in restores) {
            if (spec.restoreLocation) {
                restorePhotoStateWithLocation(
                    id = spec.photoId,
                    status = spec.status,
                    trashedAtMillis = spec.trashedAtMillis,
                    isFavorite = spec.isFavorite,
                    favoritedAtMillis = spec.favoritedAtMillis,
                    bucketName = spec.bucketName,
                    year = spec.year,
                    month = spec.month,
                    locationName = spec.locationName,
                    latitude = spec.latitude,
                    longitude = spec.longitude,
                    gpsScanned = spec.gpsScanned
                )
            } else {
                restorePhotoState(
                    id = spec.photoId,
                    status = spec.status,
                    trashedAtMillis = spec.trashedAtMillis,
                    isFavorite = spec.isFavorite,
                    favoritedAtMillis = spec.favoritedAtMillis,
                    bucketName = spec.bucketName,
                    year = spec.year,
                    month = spec.month
                )
            }
        }
    }

    @Transaction
    suspend fun applyCompressedPhotosBatch(
        updates: List<CompressedPhotoUpdate>
    ) {
        for (u in updates) {
            updatePhotoSizeAndDimensions(
                id = u.id,
                fileSizeBytes = u.newSizeBytes,
                widthPx = u.newWidthPx,
                heightPx = u.newHeightPx
            )
        }
    }

    /**
     * Safe two-stage compression transaction: inserts newly written compressed photo copies
     * and moves the original full-resolution photos into TRASHED so users can restore originals
     * from the Trash Vault at any time before final purge.
     */
    @Transaction
    suspend fun applySafeCompressedPhotosBatch(
        newCompressedPhotos: List<PhotoItemEntity>,
        originalPhotoIdsToTrash: List<Long>,
        trashedAtMillis: Long,
        journalOperationIds: List<String> = emptyList(),
        expectedSources: List<PhotoItemEntity> = emptyList(),
        isCurrent: () -> Boolean = { true }
    ) {
        require(newCompressedPhotos.size == originalPhotoIdsToTrash.size)
        require(journalOperationIds.distinct().size == journalOperationIds.size)
        val operations = journalOperationIds.map { id -> requireNotNull(getMediaOperation(id)) }
        require(operations.map { it.sourcePhotoId }.distinct().size == operations.size)
        require(operations.map { it.targetContentUri }.distinct().size == operations.size)
        for (op in operations) {
            val index = originalPhotoIdsToTrash.indexOf(op.sourcePhotoId)
            check(index >= 0 && op.operationType in listOf("COMPRESSION", "VIDEO_COMPRESSION") &&
                op.stage == MediaOperationStage.FILE_VERIFIED.name &&
                !op.targetContentUri.isNullOrBlank() &&
                op.sourceContentUri != op.targetContentUri &&
                newCompressedPhotos[index].contentUri == op.targetContentUri) {
                "Compression operation evidence mismatch"
            }
        }
        require(originalPhotoIdsToTrash.distinct().size == originalPhotoIdsToTrash.size)
        val sources = originalPhotoIdsToTrash.chunked(SQLITE_BIND_CHUNK).flatMap { getPhotosByIds(it) }
        check(sources.size == originalPhotoIdsToTrash.size && sources.all {
            it.status in listOf(PhotoStatus.UNREVIEWED.name, PhotoStatus.KEPT.name) &&
                it.mediaVisibility == MediaVisibility.VISIBLE.name
        }) { "Compression source changed before commit" }
        val sourcesById = sources.associateBy { it.id }
        check(expectedSources.all { expected -> sourcesById[expected.id]?.sameIndexSource(expected) == true }) {
            "Compression source content changed before commit"
        }
        check(operations.all { sourcesById[it.sourcePhotoId]?.contentUri == it.sourceContentUri }) {
            "Compression source URI changed before commit"
        }
        // A conflicting copy is not proof that the new file is safely registered.
        // Roll back this entire Room transaction instead of staging the original.
        newCompressedPhotos.chunked(SQLITE_BIND_CHUNK).forEach { insertCompressedCopiesStrict(it) }
        originalPhotoIdsToTrash.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            updatePhotosStatus(
                ids = chunk,
                status = PhotoStatus.TRASHED.name,
                trashedAtMillis = trashedAtMillis
            )
            markCompressionOriginalTrashSources(chunk)
        }
        for ((index, id) in originalPhotoIdsToTrash.withIndex()) {
            addRetainedCompressionCopy(id, newCompressedPhotos[index].fileSizeBytes)
        }
        for (op in operations) {
            check(transitionMediaOperation(
                op.operationId, MediaOperationStage.FILE_VERIFIED.name, MediaOperationStage.COMPLETED.name,
                op.targetContentUri, trashedAtMillis, null
            ) == 1) { "Compression journal completion failed" }
        }
        check(isCurrent()) { "Compression access changed before commit" }
    }

    @Transaction
    suspend fun applyManualLocationBatch(
        updates: List<LocationBatchUpdate>
    ): List<Long> {
        val updatedIds = mutableListOf<Long>()
        for (u in updates) {
            val changed = updatePhotoLocationAndScanned(
                id = u.id,
                locationName = u.locationName,
                latitude = u.latitude,
                longitude = u.longitude
            )
            if (changed > 0) updatedIds += u.id
        }
        return updatedIds
    }

    // ---- Private encrypted vault ----

    @Query("SELECT * FROM photos WHERE isPrivate = 1 ORDER BY takenAtMillis DESC")
    fun observePrivateVaultPhotos(): Flow<List<PhotoItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPrivateVaultItem(item: PrivateVaultItemEntity)

    @Query("SELECT * FROM private_vault_items WHERE photoId = :photoId")
    suspend fun getPrivateVaultItem(photoId: Long): PrivateVaultItemEntity?

    @Query("SELECT * FROM private_vault_items WHERE photoId = :photoId")
    fun getPrivateVaultItemBlocking(photoId: Long): PrivateVaultItemEntity?

    @Query("SELECT * FROM private_vault_items WHERE state IN (:states)")
    suspend fun getPrivateVaultItemsInStates(states: List<String>): List<PrivateVaultItemEntity>

    @Query("UPDATE private_vault_items SET state = :state, restoreTargetUri = :restoreTargetUri, restoreDisplayName = :restoreDisplayName, updatedAtMillis = :updatedAtMillis, lastError = :lastError WHERE photoId = :photoId")
    suspend fun updatePrivateVaultItemState(
        photoId: Long,
        state: String,
        updatedAtMillis: Long,
        restoreTargetUri: String? = null,
        restoreDisplayName: String? = null,
        lastError: String? = null
    ): Int

    @Query("DELETE FROM private_vault_items WHERE photoId = :photoId")
    suspend fun deletePrivateVaultItem(photoId: Long)

    @Query(
        "UPDATE photos SET isPrivate = 1, contentUri = :vaultUri, mediaStoreKey = NULL, " +
            "motionVideoUri = CASE WHEN motionVideoUri = :originalContentUri THEN :vaultUri ELSE NULL END, " +
            "contentLabels = '', contentLabelVersion = 0, ocrReceiptScore = 0, " +
            "mediaVisibility = 'VISIBLE', lastSeenAtMillis = NULL, missingSinceMillis = NULL, missingScanCount = 0 " +
            "WHERE id = :photoId AND isPrivate = 0 AND contentUri = :originalContentUri"
    )
    suspend fun markPhotoPrivateSecured(photoId: Long, originalContentUri: String, vaultUri: String): Int

    @Transaction
    suspend fun commitPrivateSecuredPhoto(photoId: Long, originalContentUri: String, vaultUri: String) {
        check(markPhotoPrivateSecured(photoId, originalContentUri, vaultUri) == 1) {
            "Private vault source changed before commit"
        }
        deleteEmbeddingsByPhotoIds(listOf(photoId))
        deletePhotoTextStatesForIds(listOf(photoId))
        deletePhotoTextFtsRows(listOf(photoId))
        // A centroid cannot have one member subtracted losslessly. Clearing the small derived
        // cluster index is safer than letting a private subject keep influencing future clusters.
        clearSubjectClusteringData()
    }

    @Query(
        "UPDATE photos SET isPrivate = 0, contentUri = :restoredUri, mediaStoreKey = :mediaStoreKey, " +
            "motionVideoUri = CASE WHEN motionVideoUri LIKE 'privatevault://media/%' THEN :restoredUri ELSE motionVideoUri END, " +
            "mediaVisibility = 'VISIBLE', lastSeenAtMillis = :restoredAtMillis, missingSinceMillis = NULL, missingScanCount = 0 " +
            "WHERE id = :photoId AND isPrivate = 1"
    )
    suspend fun markPhotoPrivateRestored(
        photoId: Long,
        restoredUri: String,
        mediaStoreKey: String,
        restoredAtMillis: Long
    ): Int

    @Transaction
    suspend fun commitPrivateRestoredPhoto(photoId: Long, restoredUri: String, mediaStoreKey: String, restoredAtMillis: Long) {
        check(markPhotoPrivateRestored(photoId, restoredUri, mediaStoreKey, restoredAtMillis) == 1) {
            "Private vault row changed before restore commit"
        }
        deletePrivateVaultItem(photoId)
    }

    companion object {
        const val SQLITE_BIND_CHUNK = 500
    }
}

data class PhotoRestoreSpec(
    val photoId: Long,
    val status: String,
    val trashedAtMillis: Long?,
    val isFavorite: Boolean,
    val favoritedAtMillis: Long?,
    val bucketName: String?,
    val year: Int,
    val month: Int,
    val restoreLocation: Boolean = false,
    val locationName: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val gpsScanned: Boolean = false
)
