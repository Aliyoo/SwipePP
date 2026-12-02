package com.example.data

import android.app.PendingIntent
import android.net.Uri
import android.os.Build
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext


internal fun favoriteTimestampForScannedItem(
    item: PhotoItemEntity,
    tombstone: DeviceFavoriteTimestampEntity?,
    scannedAtMillis: Long
): Long? {
    if (!item.isFavorite) return item.favoritedAtMillis
    if (item.favoritedAtMillis != null) return item.favoritedAtMillis
    val matchesTombstone = tombstone != null &&
        tombstone.takenAtMillis == item.takenAtMillis &&
        tombstone.fileSizeBytes == item.fileSizeBytes
    return if (matchesTombstone) tombstone.favoritedAtMillis else scannedAtMillis
}

data class MediaProbeBackfillResult(
    val processed: Int,
    val failedCount: Int
)

data class MediaSyncResult(
    val totalFound: Int,
    val imageCount: Int,
    val videoCount: Int,
    val newlyAddedCount: Int,
    val favoriteExportCandidates: List<PhotoItemEntity> = emptyList(),
    val verifiedMediaKeys: Set<String> = emptySet()
)

data class VaultConfirmation(
    val confirmedIds: Set<Long>,
    val pendingBytes: Long,
    val unconfirmedCount: Int
)

enum class SystemFavoriteWriteStatus {
    APPLIED,
    NEEDS_CONSENT,
    LOCAL_ONLY
}

data class SystemFavoriteWriteOutcome(
    val status: SystemFavoriteWriteStatus
)

class PhotoRepository(
    private val dao: FlipYearDao,
    private val scanner: LocalMediaScanner,
    private val batchEditor: BatchMediaEditor,
    private val cleanupStreakPrefs: SharedPreferences? = null
) {
    private val mutationCoordinator = MediaMutationCoordinator(dao, batchEditor)

    val allActivePhotos: Flow<List<PhotoItemEntity>> = dao.observeAllActivePhotos()
    val trashedPhotos: Flow<List<PhotoItemEntity>> = dao.observeTrashedPhotos()
    val monthStamps: Flow<List<MonthStampEntity>> = dao.observeMonthStamps()
    private val cleanupStreakMidnightTicker = flow {
        while (true) {
            emit(Unit)
            delay(millisUntilNextLocalDay(System.currentTimeMillis()) + 1_000L)
        }
    }

    val cleanupStats: Flow<CleanupStatsEntity> = combine(
        dao.observeCleanupStats(),
        cleanupStreakMidnightTicker
    ) { stats, _ ->
        val entity = stats ?: CleanupStatsEntity()
        entity.copy(cleanedStreakDays = effectiveCleanupStreak(entity.cleanedStreakDays))
    }
    val yearbookCovers: Flow<List<YearbookCoverConfigEntity>> = dao.observeYearbookCovers()
    val recommendationFeedback: Flow<List<RecommendationFeedbackEntity>> = dao.observeRecommendationFeedback()
    val similarityGroups: Flow<List<SimilarityGroupEntity>> = dao.observeSimilarityGroups()

    suspend fun saveYearbookCover(
        year: Int,
        mode: YearbookCoverMode,
        selectedPhotoIds: List<Long>,
        intervalSeconds: Int,
        collageTemplateId: String = "",
        collageSpacingDp: Float = 4f,
        collageBackdrop: CollageBackdropStyle = CollageBackdropStyle.EDITION,
        slotTransforms: List<CollageSlotTransform> = emptyList()
    ) = withContext(Dispatchers.IO) {
        val sanitizedInterval = intervalSeconds.coerceIn(3, 12)
        val csv = selectedPhotoIds.distinct().joinToString(",")
        dao.upsertYearbookCover(
            YearbookCoverConfigEntity(
                year = year,
                mode = mode.name,
                selectedPhotoIdsCsv = csv,
                intervalSeconds = sanitizedInterval,
                updatedAtMillis = System.currentTimeMillis(),
                collageTemplateId = collageTemplateId,
                collageSpacingDp = collageSpacingDp.coerceIn(0f, 16f),
                collageBackdrop = collageBackdrop.storageKey,
                slotTransformsCsv = encodeSlotTransforms(slotTransforms)
            )
        )
    }

    suspend fun resetYearbookCover(year: Int) = withContext(Dispatchers.IO) {
        dao.deleteYearbookCover(year)
    }

    suspend fun recordRecommendationFeedback(photoId: Long, action: RecommendationFeedbackAction) = withContext(Dispatchers.IO) {
        dao.upsertRecommendationFeedback(
            RecommendationFeedbackEntity(
                photoId = photoId,
                action = action.name,
                createdAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearRecommendationFeedback(photoId: Long) = withContext(Dispatchers.IO) {
        dao.deleteRecommendationFeedback(photoId)
    }

    fun requiredMediaPermissions(): Array<String> = scanner.requiredPermissions()

    fun checkMediaAccess(): MediaAccessLevel = scanner.checkMediaAccess()

    fun hasMediaLocationAccess(): Boolean = scanner.hasMediaLocationAccess()

    suspend fun hasCachedDeviceMedia(): Boolean = withContext(Dispatchers.IO) {
        dao.getDeviceMediaCount() > 0
    }

    suspend fun syncLocalDeviceMedia(
        preserveLocalFavorites: Boolean = false,
        isCurrentRequest: () -> Boolean = { true }
    ): MediaSyncResult = mutationCoordinator.withLibraryMutation {
        syncLocalDeviceMediaLocked(preserveLocalFavorites, isCurrentRequest)
    }

    private suspend fun syncLocalDeviceMediaLocked(
        preserveLocalFavorites: Boolean,
        isCurrentRequest: () -> Boolean
    ): MediaSyncResult = withContext(Dispatchers.IO) {
        val scannedAtMillis = System.currentTimeMillis()
        val accessLevel = scanner.checkMediaAccess()
        fun requireCurrentAccess() {
            if (!isCurrentRequest() || scanner.checkMediaAccess() != accessLevel || accessLevel == MediaAccessLevel.NONE) {
                throw MediaScanAccessException()
            }
        }
        requireCurrentAccess()
        val existingRows = dao.getAllDeviceMediaSyncRowsSync()
        val existingByKey = HashMap<String, DeviceMediaSyncRow>(existingRows.size * 2)
        existingRows.forEach { row ->
            row.mediaStoreKey?.let { existingByKey[it] = row }
        }
        // A scan must not publish a copy whose compression transaction has not committed.
        val interruptedCompressionNames = dao.getUnresolvedMediaOperations()
            .filter { it.operationType == "COMPRESSION" }
            .mapTo(HashSet()) { it.targetDisplayName }
        val scanned = scanner.scanAllLocalPhotosAndVideos { key, displayName, mimeType ->
            key in existingByKey || mimeType != "image/jpeg" || displayName !in interruptedCompressionNames
        }
        requireCurrentAccess()
        val favoriteTombstones = dao.getFavoriteTimestampTombstones().associateBy { it.mediaStoreKey }

        val scannedKeys = HashSet<String>(scanned.size * 2)
        var imageCount = 0
        var videoCount = 0
        val newItems = ArrayList<PhotoItemEntity>()
        val metadataUpdates = ArrayList<PhotoItemEntity>()
        for (item in scanned) {
            val key = item.mediaStoreKey
            if (key != null) {
                val existing = existingByKey[key]
                scannedKeys.add(key)
                if (existing == null) {
                    newItems.add(
                        item.copy(
                            favoritedAtMillis = favoriteTimestampForScannedItem(
                                item = item,
                                tombstone = favoriteTombstones[key],
                                scannedAtMillis = scannedAtMillis
                            )
                        )
                    )
                } else if (deviceMediaMetadataDiffers(existing, item)) {
                    metadataUpdates.add(item)
                }
            }
            if (item.isVideo) videoCount++ else imageCount++
        }

        // A paired video is physically present even when omitted from the logical gallery.
        // Never infer external deletion merely because pairing hides its standalone row.
        scanned.mapNotNullTo(scannedKeys) { it.pairedMediaStoreKey }

        val vanishedIds = ArrayList<Long>()
        val temporarilyInaccessibleIds = ArrayList<Long>()
        val missingGraceIds = ArrayList<Long>()
        val confirmedRemovedIds = ArrayList<Long>()
        val externallyDeletedTrashedRows = ArrayList<DeviceMediaSyncRow>()
        val restoredSystemTrashRows = ArrayList<DeviceMediaSyncRow>()
        val systemTrashEvidenceCandidates = ArrayList<Long>()
        for (row in existingRows) {
            val key = row.mediaStoreKey
            if (key != null && key !in scannedKeys) {
                vanishedIds.add(row.id)
                when (
                    classifyMissingDeviceMediaVisibility(
                        accessLevel = accessLevel,
                        missingScanCount = row.missingScanCount,
                        missingSinceMillis = row.missingSinceMillis,
                        scannedAtMillis = scannedAtMillis
                    )
                ) {
                    MediaVisibility.TEMPORARILY_INACCESSIBLE -> temporarilyInaccessibleIds.add(row.id)
                    MediaVisibility.MISSING_GRACE -> missingGraceIds.add(row.id)
                    MediaVisibility.CONFIRMED_REMOVED -> {
                        confirmedRemovedIds.add(row.id)
                        if (row.status == PhotoStatus.TRASHED.name) {
                            systemTrashEvidenceCandidates.add(row.id)
                        }
                    }
                    else -> Unit
                }
            } else if (
                key != null &&
                row.status == PhotoStatus.PURGED.name &&
                (row.reclaimStage == ReclaimStage.SYSTEM_TRASH_PENDING.name || row.reclaimStage == ReclaimStage.UNKNOWN.name)
            ) {
                restoredSystemTrashRows.add(row)
            }
        }

        // Missing from a normal gallery query is not proof of permanent deletion.
        val confirmedSystemTrashIds = ArrayList<Long>()
        if (systemTrashEvidenceCandidates.isNotEmpty()) {
            val candidates = systemTrashEvidenceCandidates.chunked(FlipYearDao.SQLITE_BIND_CHUNK)
                .flatMap { dao.getPhotosByIds(it) }
            val rowsById = existingRows.associateBy { it.id }
            for (photo in candidates) {
                if (photo.motionPhotoKind == MotionPhotoType.PAIRED) continue
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    when (scanner.querySystemMediaState(photo)) {
                        SystemMediaState.TRASHED -> confirmedSystemTrashIds.add(photo.id)
                        SystemMediaState.ABSENT -> rowsById[photo.id]?.let { externallyDeletedTrashedRows.add(it) }
                        else -> Unit
                    }
                } else if (photo.contentUri?.let { scanner.checkMediaStoreEntryVisibility(it) } == MediaStoreVisibilityCheck.MISSING) {
                    rowsById[photo.id]?.let { externallyDeletedTrashedRows.add(it) }
                }
            }
        }

        val vanishedIdSet = vanishedIds.toHashSet()
        val favoriteTimestampTombstones = existingRows.mapNotNull { row ->
            val key = row.mediaStoreKey
            val favoritedAtMillis = row.favoritedAtMillis
            if (row.id in vanishedIdSet && key != null && row.isFavorite && favoritedAtMillis != null) {
                DeviceFavoriteTimestampEntity(
                    mediaStoreKey = key,
                    favoritedAtMillis = favoritedAtMillis,
                    takenAtMillis = row.takenAtMillis,
                    fileSizeBytes = row.fileSizeBytes
                )
            } else {
                null
            }
        }

        val favoritePlan = buildFavoriteReconcilePlan(
            scanned = scanned,
            existingByKey = existingByKey,
            preserveLocalFavorites = preserveLocalFavorites
        )
        val totalFound = imageCount + videoCount
        val shouldDeleteSamples = totalFound > 0 && dao.getSamplePhotoCount() > 0
        val restoredVisibleKeys = existingRows.mapNotNull { row ->
            val key = row.mediaStoreKey
            if (key != null && key in scannedKeys && row.mediaVisibility != MediaVisibility.VISIBLE.name) key else null
        }

        // Only write to SQLite if there is an actual diff -> zero wasted Room Flow invalidations on warm start!
        if (vanishedIds.isNotEmpty() || newItems.isNotEmpty() || shouldDeleteSamples || metadataUpdates.isNotEmpty() ||
            favoritePlan.favoriteTrueIds.isNotEmpty() || favoritePlan.favoriteFalseIds.isNotEmpty() || restoredVisibleKeys.isNotEmpty() ||
            restoredSystemTrashRows.isNotEmpty() || confirmedSystemTrashIds.isNotEmpty()
        ) {
            val invalidateKeys = (newItems + metadataUpdates).map { yearMonthKey(it.year, it.month) }.distinct()
            requireCurrentAccess()
            dao.syncDeviceMediaBatch(
                vanishedIds = vanishedIds,
                newItems = newItems,
                invalidateMonthKeys = invalidateKeys,
                deleteSamples = shouldDeleteSamples,
                metadataUpdates = metadataUpdates,
                favoriteTrueIds = favoritePlan.favoriteTrueIds,
                favoriteFalseIds = favoritePlan.favoriteFalseIds,
                favoriteTrueAtMillis = scannedAtMillis,
                favoriteTimestampTombstones = favoriteTimestampTombstones,
                scannedMediaKeys = scannedKeys.toList(),
                temporarilyInaccessibleIds = temporarilyInaccessibleIds,
                missingGraceIds = missingGraceIds,
                confirmedRemovedIds = confirmedRemovedIds,
                externallyDeletedTrashedIds = externallyDeletedTrashedRows.map { it.id },
                restoredSystemTrashIds = restoredSystemTrashRows.map { it.id },
                scannedAtMillis = scannedAtMillis,
                externallyDeletedBytes = externallyDeletedTrashedRows.sumOf { it.fileSizeBytes },
                restoredSystemTrashBytes = restoredSystemTrashRows.sumOf { it.fileSizeBytes },
                confirmedSystemTrashIds = confirmedSystemTrashIds,
                requireCurrentAccess = ::requireCurrentAccess
            )
        }

        requireCurrentAccess()
        MediaSyncResult(
            totalFound = totalFound,
            imageCount = imageCount,
            videoCount = videoCount,
            newlyAddedCount = newItems.size,
            favoriteExportCandidates = favoritePlan.legacyFavoriteExportCandidates,
            verifiedMediaKeys = scannedKeys
        )
    }

    /**
     * Background media probe: detects embedded motion photos and animated WebP files,
     * which were moved off the scan critical path so first-scan rows reach the gallery
     * in seconds. Batched writes keep Room invalidations smooth; rows whose probe finds
     * nothing are still marked probed so the pass terminates.
     */
    suspend fun backfillMediaProbe(
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): MediaProbeBackfillResult = withContext(Dispatchers.IO) {
        val version = MEDIA_PROBE_VERSION
        val total = dao.countPendingMediaProbe(version)
        if (total == 0) return@withContext MediaProbeBackfillResult(0, 0)

        var processed = 0
        val failedIds = ArrayList<Long>()
        onProgress(0, total)
        while (true) {
            val batch = if (failedIds.isEmpty()) {
                dao.getPhotosPendingMediaProbe(version, MEDIA_PROBE_BATCH_SIZE)
            } else {
                dao.getPhotosPendingMediaProbeExcluding(version, MEDIA_PROBE_BATCH_SIZE, failedIds)
            }
            if (batch.isEmpty()) break

            val results = ArrayList<com.example.data.MediaProbeBatchItem>(batch.size)
            val probedOnlyIds = ArrayList<Long>(batch.size)
            for (subChunk in batch.chunked(MEDIA_PROBE_CONCURRENCY)) {
                val resolved = coroutineScope {
                    subChunk.map { item ->
                        async {
                            val outcome = try {
                                scanner.probeImageMedia(item, item.caption.takeIf { it.isNotBlank() }) to null
                            } catch (t: Throwable) {
                                // IO failures (permission not yet granted, transient read errors)
                                // must NOT be recorded as probed — the row stays pending and is
                                // retried on a later pass.
                                null to t
                            }
                            Triple(item.id, outcome.first, outcome.second)
                        }
                    }.map { it.await() }
                }
                for ((id, probe, error) in resolved) {
                    when {
                        error != null -> failedIds.add(id)
                        probe != null -> results.add(
                            com.example.data.MediaProbeBatchItem(
                                id = id,
                                isAnimated = probe.isAnimated,
                                motionPhotoType = probe.motionPhotoType,
                                motionVideoUri = probe.motionVideoUri,
                                motionVideoOffset = probe.motionVideoOffset,
                                motionVideoLength = probe.motionVideoLength
                            )
                        )
                        else -> probedOnlyIds.add(id)
                    }
                }
            }
            dao.applyMediaProbeBatch(results, probedOnlyIds, version)
            processed += results.size + probedOnlyIds.size
            onProgress(processed, total)
        }
        MediaProbeBackfillResult(processed, failedIds.size)
    }

    /**
     * Scans only device photos & videos whose GPS has not yet been scanned (`gpsScanned = 0`),
     * writing results in batched Room transactions so 10,000+ items never flood Flow invalidations
     * and screenshots/non-GPS files are never redundantly re-read on subsequent visits.
     */
    suspend fun backfillAllMissingGpsLocations(
        forceRescanUnlocated: Boolean = false,
        onProgress: (processed: Int, total: Int, newlyLocated: Int) -> Unit
    ): Int = withContext(Dispatchers.IO) {
        if (forceRescanUnlocated) {
            dao.resetGpsScannedForUnlocated()
        }
        val pending = dao.getDeviceMediaMissingLocationSync()
        val total = pending.size
        if (total == 0) {
            onProgress(0, 0, 0)
            return@withContext 0
        }

        var processed = 0
        var newlyLocated = 0
        onProgress(0, total, 0)

        // Start with a snappy 16-item first batch so initial pins populate rapidly,
        // then scale to 64-item transactions to keep SQLite & Room emissions ultra-smooth.
        var cursor = 0
        var isFirstBatch = true
        while (cursor < total) {
            val batchSize = if (isFirstBatch) 16 else 64
            isFirstBatch = false
            val end = (cursor + batchSize).coerceAtMost(total)
            val batch = pending.subList(cursor, end)
            cursor = end

            val locatedUpdates = ArrayList<LocationBatchUpdate>(batch.size)
            val unlocatedIds = ArrayList<Long>(batch.size)

            // Bounded concurrency (6 parallel IO readers) keeps EXIF/video reads fast without starving Coil
            for (subChunk in batch.chunked(6)) {
                val resolvedPairs = coroutineScope {
                    subChunk.map { item ->
                        async {
                            item.id to scanner.resolveLocationForItem(item)
                        }
                    }.map { it.await() }
                }
                for ((id, geo) in resolvedPairs) {
                    processed++
                    if (geo != null) {
                        locatedUpdates.add(
                            LocationBatchUpdate(
                                id = id,
                                locationName = geo.locationName,
                                latitude = geo.latitude,
                                longitude = geo.longitude
                            )
                        )
                        newlyLocated++
                    } else {
                        unlocatedIds.add(id)
                    }
                }
            }

            // Single Room transaction per batch -> 1 Flow invalidation per 64 photos instead of 64!
            dao.applyGpsBatch(located = locatedUpdates, unlocatedIds = unlocatedIds)
            onProgress(processed, total, newlyLocated)
        }
        newlyLocated
    }

    suspend fun loadDemoArchive() {
        dao.deleteSamplePhotos()
        dao.insertPhotos(SampleArchiveSeeder.buildSamplePhotos())
        SampleArchiveSeeder.buildInitialStamps().forEach { dao.upsertMonthStamp(it) }
        if (dao.getCleanupStatsSync() == null) {
            dao.upsertCleanupStats(SampleArchiveSeeder.buildInitialStats())
        }
    }

    private fun effectiveCleanupStreak(storedStreak: Int, nowMillis: Long = System.currentTimeMillis()): Int {
        val lastDay = cleanupStreakPrefs
            ?.getLong(KEY_LAST_CLEANUP_ACTIVITY_EPOCH_DAY, MISSING_CLEANUP_ACTIVITY_DAY)
            ?.takeIf { it != MISSING_CLEANUP_ACTIVITY_DAY }
        return visibleCleanupStreak(
            storedStreak = storedStreak,
            lastActivityEpochDay = lastDay,
            todayEpochDay = localEpochDayAtMillis(nowMillis)
        )
    }

    suspend fun recordCleanupActivity(nowMillis: Long = System.currentTimeMillis()) {
        val prefs = cleanupStreakPrefs ?: return
        val today = localEpochDayAtMillis(nowMillis)
        val lastDay = prefs.getLong(KEY_LAST_CLEANUP_ACTIVITY_EPOCH_DAY, MISSING_CLEANUP_ACTIVITY_DAY)
            .takeIf { it != MISSING_CLEANUP_ACTIVITY_DAY }
        val stats = dao.getCleanupStatsSync() ?: CleanupStatsEntity()
        val nextStreak = nextCleanupStreak(stats.cleanedStreakDays, lastDay, today)
        dao.ensureCleanupStatsRow()
        dao.updateCleanupStreakDays(nextStreak)
        prefs.edit().putLong(KEY_LAST_CLEANUP_ACTIVITY_EPOCH_DAY, today).apply()
    }

    suspend fun markPhotoStatus(photoId: Long, status: PhotoStatus, year: Int, month: Int): Boolean {
        val trashedAt = if (status == PhotoStatus.TRASHED) System.currentTimeMillis() else null
        dao.updatePhotoStatus(photoId, status.name, trashedAt)
        if (status == PhotoStatus.KEPT || status == PhotoStatus.TRASHED) {
            recordCleanupActivity()
        }
        return syncMonthStamp(year, month)
    }

    suspend fun markPhotosStatus(ids: List<Long>, status: PhotoStatus, affectedMonths: Set<Pair<Int, Int>>): Boolean {
        if (ids.isEmpty()) return false
        val trashedAt = if (status == PhotoStatus.TRASHED) System.currentTimeMillis() else null
        ids.chunked(FlipYearDao.SQLITE_BIND_CHUNK).forEach { chunk ->
            dao.updatePhotosStatus(chunk, status.name, trashedAt)
        }
        if (status == PhotoStatus.KEPT || status == PhotoStatus.TRASHED) {
            recordCleanupActivity()
        }
        var newlyStamped = false
        affectedMonths.forEach { (y, m) ->
            if (syncMonthStamp(y, m)) newlyStamped = true
        }
        return newlyStamped
    }

    suspend fun writeFavoritesToSystem(
        photos: List<PhotoItemEntity>,
        isFavorite: Boolean
    ): SystemFavoriteWriteOutcome = withContext(Dispatchers.IO) {
        val devicePhotos = photos.filter {
            !it.isSample && !it.contentUri.isNullOrBlank() && it.contentUri.startsWith("content://")
        }
        if (devicePhotos.isEmpty()) {
            return@withContext SystemFavoriteWriteOutcome(SystemFavoriteWriteStatus.LOCAL_ONLY)
        }
        if (batchEditor.writeFavoriteStatusDirectly(devicePhotos, isFavorite)) {
            return@withContext SystemFavoriteWriteOutcome(SystemFavoriteWriteStatus.APPLIED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            SystemFavoriteWriteOutcome(SystemFavoriteWriteStatus.NEEDS_CONSENT)
        } else {
            // Android 10 and below have no shared MediaStore favorite bit; keep the legacy in-app behavior.
            SystemFavoriteWriteOutcome(SystemFavoriteWriteStatus.LOCAL_ONLY)
        }
    }

    fun buildSystemFavoriteIntent(photos: List<PhotoItemEntity>, isFavorite: Boolean): PendingIntent? {
        return batchEditor.buildSystemFavoritePendingIntent(photos, isFavorite)
    }

    suspend fun getPhotosByIds(ids: List<Long>): List<PhotoItemEntity> = withContext(Dispatchers.IO) {
        ids.distinct().chunked(500).flatMap { dao.getPhotosByIds(it) }
    }

    suspend fun toggleFavorite(photoId: Long, isFavorite: Boolean, favoritedAtMillis: Long?) {
        dao.updatePhotoFavorite(photoId, isFavorite, favoritedAtMillis)
    }

    suspend fun togglePhotosFavorite(ids: List<Long>, isFavorite: Boolean, favoritedAtMillis: Long?) {
        if (ids.isEmpty()) return
        ids.chunked(FlipYearDao.SQLITE_BIND_CHUNK).forEach { chunk ->
            dao.updatePhotosFavorite(chunk, isFavorite, favoritedAtMillis)
        }
    }

    suspend fun setPhotosFavoriteAndStatus(
        ids: List<Long>,
        isFavorite: Boolean,
        favoritedAtMillis: Long?,
        status: PhotoStatus,
        affectedMonths: Set<Pair<Int, Int>>
    ): Boolean {
        if (ids.isEmpty()) return false
        val trashedAt = if (status == PhotoStatus.TRASHED) System.currentTimeMillis() else null
        ids.chunked(FlipYearDao.SQLITE_BIND_CHUNK).forEach { chunk ->
            dao.updatePhotosFavoriteAndStatus(chunk, isFavorite, favoritedAtMillis, status.name, trashedAt)
        }
        if (status == PhotoStatus.KEPT || status == PhotoStatus.TRASHED) {
            recordCleanupActivity()
        }
        var newlyStamped = false
        affectedMonths.forEach { (y, m) ->
            if (syncMonthStamp(y, m)) newlyStamped = true
        }
        return newlyStamped
    }

    suspend fun movePhotos(
        photos: List<PhotoItemEntity>,
        targetAlbumName: String?,
        targetYear: Int?,
        targetMonth: Int?
    ) {
        if (photos.isEmpty()) return
        val ids = photos.map { it.id }
        val affectedMonths = photos.map { it.year to it.month }.toMutableSet()
        if (targetYear != null && targetMonth != null) {
            ids.chunked(FlipYearDao.SQLITE_BIND_CHUNK).forEach { chunk ->
                dao.updatePhotosAlbumAndMonth(chunk, targetAlbumName, targetYear, targetMonth)
            }
            affectedMonths += targetYear to targetMonth
        } else {
            ids.chunked(FlipYearDao.SQLITE_BIND_CHUNK).forEach { chunk ->
                dao.updatePhotosAlbum(chunk, targetAlbumName)
            }
        }
        affectedMonths.forEach { (y, m) -> syncMonthStamp(y, m) }
    }

    suspend fun restorePhotoAlbumAndMonth(
        photoId: Long,
        bucketName: String?,
        year: Int,
        month: Int
    ) {
        dao.updatePhotoAlbumAndMonth(photoId, bucketName, year, month)
        syncMonthStamp(year, month)
    }

    suspend fun restorePhotoStatesBatch(
        restores: List<PhotoRestoreSpec>,
        affectedMonths: Set<Pair<Int, Int>>
    ) {
        if (restores.isEmpty()) return
        dao.restorePhotoStatesBatch(restores)
        affectedMonths.forEach { (y, m) -> syncMonthStamp(y, m) }
    }

    suspend fun setBestInStack(groupId: String, bestPhotoId: Long) {
        dao.setBestInStack(groupId, bestPhotoId)
    }

    suspend fun keepBestAndTrashOthers(
        bestPhoto: PhotoItemEntity,
        others: List<PhotoItemEntity>
    ): Boolean {
        dao.updatePhotoStatus(bestPhoto.id, PhotoStatus.KEPT.name, null)
        if (others.isNotEmpty()) {
            val now = System.currentTimeMillis()
            others.map { it.id }.chunked(FlipYearDao.SQLITE_BIND_CHUNK).forEach { chunk ->
                dao.updatePhotosStatus(
                    ids = chunk,
                    status = PhotoStatus.TRASHED.name,
                    trashedAtMillis = now
                )
            }
        }
        recordCleanupActivity()
        return syncMonthStamp(bestPhoto.year, bestPhoto.month)
    }

    suspend fun restorePhoto(photo: PhotoItemEntity) {
        dao.updatePhotoStatus(photo.id, PhotoStatus.UNREVIEWED.name, null)
        dao.deleteMonthStamp(yearMonthKey(photo.year, photo.month))
    }

    suspend fun restoreAllTrashed(photos: List<PhotoItemEntity>) {
        if (photos.isEmpty()) return
        photos.map { it.id }.chunked(FlipYearDao.SQLITE_BIND_CHUNK).forEach { chunk ->
            dao.updatePhotosStatus(chunk, PhotoStatus.UNREVIEWED.name, null)
        }
        photos.map { yearMonthKey(it.year, it.month) }.distinct().forEach {
            dao.deleteMonthStamp(it)
        }
    }

    fun buildSystemTrashIntent(photos: List<PhotoItemEntity>): PendingIntent? {
        if (photos.any { !it.isSample && (it.motionPhotoKind == MotionPhotoType.PAIRED ||
                it.contentUri?.startsWith("content://") != true) }) return null
        val realMediaUris = photos
            .filter { !it.isSample }
            .flatMap { it.physicalMediaUris }
            .filter { it.startsWith("content://") }
            .distinct()
            .map { Uri.parse(it) }
        return scanner.buildSystemTrashPendingIntent(realMediaUris)
    }

    fun buildSystemWriteIntent(photos: List<PhotoItemEntity>): PendingIntent? {
        return batchEditor.buildSystemWritePendingIntent(photos)
    }

    suspend fun compressPhotosNearLossless(
        photos: List<PhotoItemEntity>,
        preset: CompressionPreset,
        isAccessCurrent: () -> Boolean = { true },
        onProgress: (processed: Int, total: Int, savedBytesSoFar: Long) -> Unit
    ): BatchCompressionResult = mutationCoordinator.compressPhotosNearLossless(photos, preset, isAccessCurrent, onProgress)

    internal suspend fun reconcileInterruptedCompressionOperations(): CompressionRecoveryReport =
        mutationCoordinator.reconcileInterruptedCompressionOperations()

    internal suspend fun acknowledgeRecoveryOperation(operationId: String): Int =
        mutationCoordinator.acknowledgeRecoveryOperation(operationId)

    suspend fun removeSamplePhotos(): Int {
        val removed = dao.deleteSamplePhotos()
        dao.clearAllMonthStamps()
        return removed
    }

    suspend fun applyManualLocationsBatch(
        updates: List<Pair<PhotoItemEntity, LocationBatchUpdate>>,
        writeExif: Boolean,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Int = withContext(Dispatchers.IO) {
        if (updates.isEmpty()) return@withContext 0
        dao.applyManualLocationBatch(updates.map { it.second })
        if (writeExif) {
            batchEditor.writeExifLocationToPhotos(updates, onProgress)
        } else {
            0
        }
    }

    suspend fun geocodeLocationQuery(query: String): ResolvedGeoLocation? {
        return batchEditor.geocodeLocationQuery(query)
    }

    suspend fun purgeLegacyDevicePhotos(photos: List<PhotoItemEntity>): LegacyDeleteResult =
        withContext(Dispatchers.IO) {
            if (photos.isEmpty()) {
                return@withContext LegacyDeleteResult(emptyList(), emptyList())
            }
            val deleteResult = scanner.deleteDevicePhotosLegacy(photos)
            if (deleteResult.deletedPhotos.isNotEmpty()) {
                purgeTrashedPhotos(deleteResult.deletedPhotos, immediateRelease = true)
            }
            deleteResult
        }

    suspend fun purgeTrashedPhotos(photos: List<PhotoItemEntity>, immediateRelease: Boolean = false): Long =
        withContext(Dispatchers.IO) {
            dao.commitVaultPurge(photos.map { it.id }, immediateRelease, System.currentTimeMillis())
        }

    /** Only positive provider evidence can confirm a new system-trash operation. */
    suspend fun confirmSystemTrash(ids: List<Long>): VaultConfirmation = withContext(Dispatchers.IO) {
        val distinctIds = ids.distinct()
        val rows = distinctIds.chunked(FlipYearDao.SQLITE_BIND_CHUNK).flatMap { dao.getPhotosByIds(it) }
        val eligible = rows.filter { photo ->
            photo.isSample || (photo.status == PhotoStatus.TRASHED.name &&
                photo.motionPhotoKind != MotionPhotoType.PAIRED &&
                scanner.querySystemMediaState(photo) == SystemMediaState.TRASHED)
        }
        val bytes = dao.commitVaultPurge(eligible.map { it.id }, false, System.currentTimeMillis())
        val committed = eligible.map { it.id }.chunked(FlipYearDao.SQLITE_BIND_CHUNK)
            .flatMap { dao.getPhotosByIds(it) }.filter { it.status == PhotoStatus.PURGED.name }
        VaultConfirmation(committed.map { it.id }.toSet(), bytes, distinctIds.size - committed.size)
    }

    suspend fun reconcileSystemTrashReleases(nowMillis: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        if (scanner.checkMediaAccess() != MediaAccessLevel.FULL) return@withContext 0
        val pending = dao.getPendingSystemReleasePhotos()
        val expired = pending.filter { photo ->
            photo.systemTrashedAtMillis?.let { nowMillis - it >= SYSTEM_TRASH_RETENTION_MS } == true
        }
        val confirmed = ArrayList<Long>()
        val unknown = ArrayList<Long>()
        for (photo in expired) {
            if (photo.contentUri.isNullOrBlank()) continue
            if (photo.motionPhotoKind == MotionPhotoType.PAIRED) continue
            when (scanner.querySystemMediaState(photo, reportQueryFailure = true)) {
                SystemMediaState.ABSENT -> confirmed.add(photo.id)
                SystemMediaState.ACTIVE -> unknown.add(photo.id)
                else -> Unit
            }
        }
        if (scanner.checkMediaAccess() != MediaAccessLevel.FULL) return@withContext 0
        dao.commitConfirmedSystemReleases(confirmed, unknown, nowMillis)
    }

    private suspend fun syncMonthStamp(year: Int, month: Int): Boolean {
        val monthPhotos = dao.getPhotosForMonth(year, month)
        val key = yearMonthKey(year, month)
        val hasUnreviewed = monthPhotos.any { it.photoStatus == PhotoStatus.UNREVIEWED }
        return if (!hasUnreviewed && monthPhotos.isNotEmpty()) {
            val freed = monthPhotos.filter { it.photoStatus == PhotoStatus.TRASHED }
                .sumOf { it.fileSizeBytes }
            dao.upsertMonthStamp(
                MonthStampEntity(
                    yearMonthKey = key,
                    year = year,
                    month = month,
                    cleanedAtMillis = System.currentTimeMillis(),
                    freedBytes = freed
                )
            )
            true
        } else {
            dao.deleteMonthStamp(key)
            false
        }
    }

    // Probe-owned fields (isAnimated / embedded motion video data) are intentionally excluded:
    // scan rows never carry them anymore, and the background probe rewrites them — comparing
    // them here would retrigger a metadata update (and probe reset) on every single scan.
    private fun deviceMediaMetadataDiffers(existing: DeviceMediaSyncRow, scanned: PhotoItemEntity): Boolean {
        return existing.durationMs != scanned.durationMs ||
            existing.mimeType != scanned.mimeType ||
            existing.imageFormat != scanned.imageFormat ||
            existing.mediaSubtype != scanned.mediaSubtype ||
            existing.pairedMediaStoreKey != scanned.pairedMediaStoreKey ||
            existing.fileSizeBytes != scanned.fileSizeBytes ||
            existing.widthPx != scanned.widthPx ||
            existing.heightPx != scanned.heightPx ||
            existing.caption != scanned.caption ||
            existing.bucketName != scanned.bucketName
    }

    companion object {
        internal const val FULL_SCAN_MISSING_GRACE_MS = 24L * 60L * 60L * 1000L
        internal const val FULL_SCAN_MIN_MISSING_COUNT = 2
        internal const val SYSTEM_TRASH_RETENTION_MS = 30L * 24L * 60L * 60L * 1000L
        private const val MEDIA_PROBE_BATCH_SIZE = 48
        private const val MEDIA_PROBE_CONCURRENCY = 8
        fun yearMonthKey(year: Int, month: Int): String =
            "%04d-%02d".format(year, month)
    }
}

internal fun classifyMissingDeviceMediaVisibility(
    accessLevel: MediaAccessLevel,
    missingScanCount: Int,
    missingSinceMillis: Long?,
    scannedAtMillis: Long
): MediaVisibility? {
    return when (accessLevel) {
        MediaAccessLevel.NONE -> null
        MediaAccessLevel.PARTIAL -> MediaVisibility.TEMPORARILY_INACCESSIBLE
        MediaAccessLevel.FULL -> {
            val nextMissingCount = missingScanCount + 1
            val missingSince = missingSinceMillis ?: scannedAtMillis
            val confirmed = nextMissingCount >= PhotoRepository.FULL_SCAN_MIN_MISSING_COUNT &&
                scannedAtMillis - missingSince >= PhotoRepository.FULL_SCAN_MISSING_GRACE_MS
            if (confirmed) MediaVisibility.CONFIRMED_REMOVED else MediaVisibility.MISSING_GRACE
        }
    }
}

internal data class FavoriteReconcilePlan(
    val favoriteTrueIds: List<Long> = emptyList(),
    val favoriteFalseIds: List<Long> = emptyList(),
    val legacyFavoriteExportCandidates: List<PhotoItemEntity> = emptyList()
)

/**
 * MediaStore is the source of truth after the one-time migration. While that migration is
 * pending, legacy app-only favorites win locally and are exported instead of being erased.
 */
internal fun buildFavoriteReconcilePlan(
    scanned: List<PhotoItemEntity>,
    existingByKey: Map<String, DeviceMediaSyncRow>,
    preserveLocalFavorites: Boolean
): FavoriteReconcilePlan {
    val trueIds = ArrayList<Long>()
    val falseIds = ArrayList<Long>()
    val exportCandidates = ArrayList<PhotoItemEntity>()

    for (item in scanned) {
        val key = item.mediaStoreKey ?: continue
        val existing = existingByKey[key] ?: continue
        if (preserveLocalFavorites && existing.isFavorite && !item.isFavorite) {
            exportCandidates += item.copy(isFavorite = true)
        } else if (existing.isFavorite != item.isFavorite) {
            if (item.isFavorite) {
                trueIds += existing.id
            } else {
                falseIds += existing.id
            }
        }
    }

    return FavoriteReconcilePlan(
        favoriteTrueIds = trueIds,
        favoriteFalseIds = falseIds,
        legacyFavoriteExportCandidates = exportCandidates
    )
}

private const val KEY_LAST_CLEANUP_ACTIVITY_EPOCH_DAY = "cleanup_streak_last_activity_epoch_day"
private const val MISSING_CLEANUP_ACTIVITY_DAY = Long.MIN_VALUE
