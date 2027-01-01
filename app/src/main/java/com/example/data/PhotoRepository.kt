package com.example.data

import android.app.PendingIntent
import android.net.Uri
import android.os.Build
import android.content.SharedPreferences
import com.example.data.privatevault.PrivateVaultManager
import com.example.data.subjectcluster.SubjectClusteringConcurrency
import com.example.data.privatevault.PrivateVaultRestoreOutcome
import com.example.data.privatevault.PrivateVaultSecureOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

data class ManualLocationApplyResult(
    val updatedPhotoIds: Set<Long>,
    val exifEligibleCount: Int = 0,
    val exifWrittenCount: Int = 0
)

data class TrashMutationResult(
    val changedPhotos: List<PhotoItemEntity>,
    val newlyStampedMonths: Set<Pair<Int, Int>>
)

data class MediaSyncResult(
    val totalFound: Int,
    val imageCount: Int,
    val videoCount: Int,
    val newlyAddedCount: Int,
    val favoriteExportCandidates: List<PhotoItemEntity> = emptyList(),
    val visibleKeys: Set<String> = emptySet()
)

data class VaultConfirmation(
    val confirmedIds: Set<Long>,
    val confirmedBytes: Long,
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
    private val cleanupStreakPrefs: SharedPreferences? = null,
    private val catalog: DeviceMediaCatalog = scanner
) {
    private val mutationCoordinator = MediaMutationCoordinator(dao, batchEditor)
    private val privateVaultManager = PrivateVaultManager(scanner.context, dao, scanner)

    val allActivePhotos: Flow<List<PhotoItemEntity>> = dao.observeAllActivePhotos()
    val trashedPhotos: Flow<List<PhotoItemEntity>> = dao.observeTrashedPhotos()
    val privateVaultPhotos: Flow<List<PhotoItemEntity>> = dao.observePrivateVaultPhotos()
    val monthStamps: Flow<List<MonthStampEntity>> = dao.observeMonthStamps()
    private val cleanupStreakMidnightTicker = flow {
        while (true) {
            emit(Unit)
            delay(millisUntilNextLocalDay(System.currentTimeMillis()) + 1_000L)
        }
    }

    val cleanupStats: Flow<CleanupStatsEntity> = combine(
        dao.observeCleanupStats(),
        dao.observeCompressionEstimate(),
        cleanupStreakMidnightTicker
    ) { stats, estimate, _ ->
        val entity = stats ?: CleanupStatsEntity()
        entity.copy(totalCompressedSavedBytes = estimate.bytes, totalCompressedCount = estimate.count, cleanedStreakDays = effectiveCleanupStreak(entity.cleanedStreakDays))
    }
    val yearbookCovers: Flow<List<YearbookCoverConfigEntity>> = dao.observeYearbookCovers()
    val recommendationFeedback: Flow<List<RecommendationFeedbackEntity>> = dao.observeRecommendationFeedback()
    val similarityGroups: Flow<List<SimilarityGroupEntity>> = dao.observeSimilarityGroups()
    val similarityEdges: Flow<List<SimilarityEdgeEntity>> = dao.observeSimilarityEdges()

    suspend fun loadTodayImpressions(todayEpochDay: Long): List<TodayImpressionEntity> =
        withContext(Dispatchers.IO) {
            dao.deleteTodayImpressionsBefore(todayEpochDay - 400L)
            dao.getTodayImpressionsSince(todayEpochDay - 90L)
        }

    suspend fun recordTodayImpressions(line: String, ids: List<Long>, epochDay: Long) =
        withContext(Dispatchers.IO) {
            dao.recordTodayImpressions(line, ids, epochDay)
        }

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

    fun checkMediaAccess(): MediaAccessLevel = catalog.checkMediaAccess()

    fun hasMediaLocationAccess(): Boolean = scanner.hasMediaLocationAccess()

    suspend fun hasCachedDeviceMedia(): Boolean = withContext(Dispatchers.IO) {
        dao.getDeviceMediaCount() > 0
    }

    suspend fun syncLocalDeviceMedia(preserveLocalFavorites: Boolean = false, isCurrent: () -> Boolean = { true }): MediaSyncResult =
        mutationCoordinator.withLibraryMutation { syncLocalDeviceMediaLocked(preserveLocalFavorites, isCurrent) }

    private suspend fun syncLocalDeviceMediaLocked(preserveLocalFavorites: Boolean, isCurrent: () -> Boolean): MediaSyncResult = withContext(Dispatchers.IO) {
        val scannedAtMillis = System.currentTimeMillis()
        val accessLevel = catalog.checkMediaAccess()
        fun requireCurrentAccess() {
            if (!isCurrent() || catalog.checkMediaAccess() != accessLevel || accessLevel == MediaAccessLevel.NONE) {
                throw MediaScanAccessException()
            }
        }
        requireCurrentAccess()
        val priorRows = dao.getAllDeviceMediaSyncRowsSync()
        val priorKeys = priorRows.mapTo(hashSetOf()) { it.mediaStoreKey }
        // A scan must not publish a copy whose compression transaction has not committed.
        val interruptedCompressionNames = dao.getUnresolvedMediaOperations()
            .filter { it.operationType == "COMPRESSION" }
            .mapTo(HashSet()) { it.targetDisplayName }
        val discovered = catalog.scanAllLocalPhotosAndVideos { key, displayName, mimeType ->
            key in priorKeys || mimeType != "image/jpeg" || displayName !in interruptedCompressionNames
        }
        requireCurrentAccess()
        val legacy = priorRows.filter { it.mediaStoreKey?.matches(LEGACY_KEY) == true }
        val byLegacyKey = discovered.groupBy { it.mediaStoreKey?.substringAfter('|')?.substringBefore('|') }
        val qualified = mutableMapOf<DeviceMediaSyncRow, PhotoItemEntity>()
        val heldKeys = mutableSetOf<String?>()
        val detachedIds = mutableSetOf<Long>()
        val existingKeys = priorRows.mapTo(hashSetOf()) { it.mediaStoreKey }
        val singleVolume = catalog.mountedVolumes().size == 1
        for (row in legacy) {
            val candidates = byLegacyKey[row.mediaStoreKey].orEmpty()
            if (candidates.isEmpty()) continue
            if (accessLevel != MediaAccessLevel.FULL) {
                candidates.mapTo(heldKeys) { it.mediaStoreKey }
                continue
            }
            val item = candidates.singleOrNull()
            if (singleVolume && item != null && item.mediaStoreKey !in existingKeys &&
                row.takenAtMillis == item.takenAtMillis && row.fileSizeBytes == item.fileSizeBytes &&
                row.widthPx == item.widthPx && row.heightPx == item.heightPx && row.mimeType == item.mimeType) {
                qualified[row] = item
            } else detachedIds += row.id
        }
        // A partial grant can reveal only one side of a previously known pair. Keep both
        // decisions suspended until the scanner can publish the complete logical item.
        if (accessLevel == MediaAccessLevel.PARTIAL) {
            val byKey = discovered.associateBy { it.mediaStoreKey }
            for (row in priorRows) {
                val videoKey = row.pairedMediaStoreKey ?: continue
                if (byKey[row.mediaStoreKey]?.pairedMediaStoreKey != videoKey) {
                    heldKeys.add(row.mediaStoreKey)
                    heldKeys.add(videoKey)
                }
            }
        }
        val scanned = discovered.filter { it.mediaStoreKey !in heldKeys }
        val existingRows = priorRows.filter { it.id !in detachedIds }.map { row ->
            qualified[row]?.let { row.copy(mediaStoreKey = it.mediaStoreKey) } ?: row
        }
        val favoriteTombstones = dao.getFavoriteTimestampTombstones().associateBy { it.mediaStoreKey }
        val existingByKey = HashMap<String, DeviceMediaSyncRow>(existingRows.size * 2)
        existingRows.forEach { row ->
            row.mediaStoreKey?.let { existingByKey[it] = row }
        }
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
                when (catalog.querySystemMediaState(photo, reportQueryFailure = true)) {
                    SystemMediaState.TRASHED -> confirmedSystemTrashIds.add(photo.id)
                    SystemMediaState.ABSENT -> rowsById[photo.id]?.let { externallyDeletedTrashedRows.add(it) }
                    else -> Unit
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
        if (qualified.isNotEmpty() || detachedIds.isNotEmpty() || vanishedIds.isNotEmpty() || newItems.isNotEmpty() || shouldDeleteSamples || metadataUpdates.isNotEmpty() ||
            favoritePlan.favoriteTrueIds.isNotEmpty() || favoritePlan.favoriteFalseIds.isNotEmpty() || restoredVisibleKeys.isNotEmpty() ||
            restoredSystemTrashRows.isNotEmpty() || confirmedSystemTrashIds.isNotEmpty()
        ) {
            val invalidateKeys = (newItems + metadataUpdates).map { yearMonthKey(it.year, it.month) }.distinct()
            requireCurrentAccess()
            dao.syncDeviceMediaBatch(
                vanishedIds = vanishedIds,
                isCurrent = { isCurrent() && catalog.checkMediaAccess() == accessLevel },
                qualifiedLegacyRows = qualified,
                detachedLegacyIds = detachedIds.toList(),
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
                confirmedSystemTrashIds = confirmedSystemTrashIds
            )
        }

        requireCurrentAccess()
        MediaSyncResult(
            totalFound = scanned.size,
            imageCount = imageCount,
            videoCount = videoCount,
            newlyAddedCount = newItems.size,
            visibleKeys = scanned.mapNotNullTo(mutableSetOf()) { it.mediaStoreKey },
            favoriteExportCandidates = favoritePlan.legacyFavoriteExportCandidates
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
        sharedMediaProbeMutex.withLock {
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
                val probedOnlySources = ArrayList<PhotoItemEntity>(batch.size)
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
                                Triple(item, outcome.first, outcome.second)
                            }
                        }.map { it.await() }
                    }
                    for ((source, probe, error) in resolved) {
                        when {
                            error != null -> failedIds.add(source.id)
                            probe != null -> results.add(
                                com.example.data.MediaProbeBatchItem(
                                    id = source.id,
                                    expectedSource = source,
                                    isAnimated = probe.isAnimated,
                                    motionPhotoType = probe.motionPhotoType,
                                    motionVideoUri = probe.motionVideoUri,
                                    motionVideoOffset = probe.motionVideoOffset,
                                    motionVideoLength = probe.motionVideoLength
                                )
                            )
                            else -> probedOnlySources.add(source)
                        }
                    }
                }
                dao.applyMediaProbeBatch(results, probedOnlySources, version)
                processed += results.size + probedOnlySources.size
                onProgress(processed, total)
            }
            MediaProbeBackfillResult(processed, failedIds.size)
        }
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
        sharedGpsBackfillMutex.withLock {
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
    }

    suspend fun privacyIndexSnapshot(): PrivacyIndexSnapshot = withContext(Dispatchers.IO) {
        PrivacyIndexSnapshot(
            smartTaggedMediaCount = dao.countSmartTaggedMedia(),
            embeddingCount = dao.countPhotoEmbeddings(),
            subjectClusterCount = dao.countSubjectClusters(),
            ocrIndexedMediaCount = dao.countPhotoTextIndexRows(),
            locatedMediaCount = dao.countLocatedMedia()
        )
    }

    suspend fun clearSmartTagIndexData() = withContext(Dispatchers.IO) {
        SubjectClusteringConcurrency.mutationLock.withLock {
            dao.clearSmartTagIndexData()
        }
    }

    suspend fun clearPhotoTextIndexData() = withContext(Dispatchers.IO) {
        dao.clearPhotoTextIndexData()
    }

    suspend fun securePhotoInPrivateVault(photo: PhotoItemEntity): PrivateVaultSecureOutcome =
        mutationCoordinator.withLibraryMutation {
            privateVaultManager.securePhoto(photo)
        }

    suspend fun finalizePrivateVaultSecuring(
        photoId: Long,
        sourceDeletionProven: Boolean = false,
        retrySourceRemoval: Boolean = false
    ): Boolean = mutationCoordinator.withLibraryMutation {
        privateVaultManager.finalizeSecuredPhoto(photoId, sourceDeletionProven, retrySourceRemoval)
    }

    suspend fun restorePhotoFromPrivateVault(photo: PhotoItemEntity): PrivateVaultRestoreOutcome =
        mutationCoordinator.withLibraryMutation {
            privateVaultManager.restorePhoto(photo)
        }

    suspend fun cancelPendingPrivateVaultSecuring(photoId: Long): Boolean =
        mutationCoordinator.withLibraryMutation {
            privateVaultManager.cancelPendingSecuring(photoId)
        }

    suspend fun reconcilePrivateVaultOperations(): Int =
        mutationCoordinator.withLibraryMutation {
            privateVaultManager.reconcileInterruptedOperations()
        }

    fun privateVaultManager(): PrivateVaultManager = privateVaultManager

    suspend fun loadDemoArchive() = dao.replaceSampleArchive(
        SampleArchiveSeeder.buildSamplePhotos(), SampleArchiveSeeder.buildInitialStamps()
    )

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

    private fun nextCleanupActivityUpdate(nowMillis: Long, storedStreak: Int): Pair<Int, Long>? {
        val prefs = cleanupStreakPrefs ?: return null
        val today = localEpochDayAtMillis(nowMillis)
        val lastDay = prefs.getLong(KEY_LAST_CLEANUP_ACTIVITY_EPOCH_DAY, MISSING_CLEANUP_ACTIVITY_DAY)
            .takeIf { it != MISSING_CLEANUP_ACTIVITY_DAY }
        return nextCleanupStreak(storedStreak, lastDay, today) to today
    }

    private suspend fun cleanupActivityUpdateFor(status: PhotoStatus): Pair<Int, Long>? {
        if (status != PhotoStatus.KEPT && status != PhotoStatus.TRASHED) return null
        val stats = dao.getCleanupStatsSync() ?: CleanupStatsEntity()
        return nextCleanupActivityUpdate(System.currentTimeMillis(), stats.cleanedStreakDays)
    }

    private fun commitCleanupActivityDay(update: Pair<Int, Long>?) {
        val prefs = cleanupStreakPrefs ?: return
        if (update != null) {
            prefs.edit().putLong(KEY_LAST_CLEANUP_ACTIVITY_EPOCH_DAY, update.second).apply()
        }
    }

    suspend fun recordCleanupActivity(nowMillis: Long = System.currentTimeMillis()) {
        val stats = dao.getCleanupStatsSync() ?: CleanupStatsEntity()
        val update = nextCleanupActivityUpdate(nowMillis, stats.cleanedStreakDays) ?: return
        dao.ensureCleanupStatsRow()
        dao.updateCleanupStreakDays(update.first)
        commitCleanupActivityDay(update)
    }

    suspend fun markPhotoStatus(photoId: Long, status: PhotoStatus, year: Int, month: Int): Boolean {
        val trashedAt = if (status == PhotoStatus.TRASHED) System.currentTimeMillis() else null
        val cleanupUpdate = cleanupActivityUpdateFor(status)
        dao.updatePhotoStatusWithCleanupStreak(photoId, status.name, trashedAt, cleanupUpdate?.first)
        commitCleanupActivityDay(cleanupUpdate)
        return syncMonthStamp(year, month)
    }

    suspend fun markPhotosStatus(ids: List<Long>, status: PhotoStatus, affectedMonths: Set<Pair<Int, Int>>): Boolean {
        if (ids.isEmpty()) return false
        val trashedAt = if (status == PhotoStatus.TRASHED) System.currentTimeMillis() else null
        val cleanupUpdate = cleanupActivityUpdateFor(status)
        dao.updatePhotosStatusWithCleanupStreak(ids, status.name, trashedAt, cleanupUpdate?.first)
        commitCleanupActivityDay(cleanupUpdate)
        var newlyStamped = false
        affectedMonths.forEach { (y, m) ->
            if (syncMonthStamp(y, m)) newlyStamped = true
        }
        return newlyStamped
    }

    suspend fun trashPhotosIfActionable(ids: List<Long>): TrashMutationResult {
        if (ids.isEmpty()) return TrashMutationResult(emptyList(), emptySet())
        val beforeById = dao.getPhotosByIds(ids.distinct()).associateBy { it.id }
        val cleanupUpdate = cleanupActivityUpdateFor(PhotoStatus.TRASHED)
        val changedIds = dao.trashPhotosIfActionable(
            ids = ids,
            trashedAtMillis = System.currentTimeMillis(),
            cleanupStreakDays = cleanupUpdate?.first
        )
        if (changedIds.isEmpty()) return TrashMutationResult(emptyList(), emptySet())
        commitCleanupActivityDay(cleanupUpdate)
        val changedPhotos = changedIds.mapNotNull(beforeById::get)
        val newlyStamped = linkedSetOf<Pair<Int, Int>>()
        changedPhotos.map { it.year to it.month }.toSet().forEach { (year, month) ->
            if (syncMonthStamp(year, month)) newlyStamped += year to month
        }
        return TrashMutationResult(changedPhotos, newlyStamped)
    }


    suspend fun markPhotosStatusWithCleanerDecision(
        ids: List<Long>,
        status: PhotoStatus,
        affectedMonths: Set<Pair<Int, Int>>,
        sessionId: String,
        cardKey: String,
        keptDelta: Int,
        favoritedDelta: Int,
        trashedDelta: Int,
        trashedBytesDelta: Long,
        trashedPhotoIds: Set<Long>,
        action: com.example.data.CleanupSessionActionEntity?,
        keptPhotoIds: List<Long> = emptyList()
    ): Boolean {
        if (ids.isEmpty()) return false
        val trashedAt = if (status == PhotoStatus.TRASHED) System.currentTimeMillis() else null
        val cleanupUpdate = cleanupActivityUpdateFor(status)
        dao.commitCleanupPhotoStatusDecision(
            ids = ids,
            status = status.name,
            trashedAtMillis = trashedAt,
            cleanupStreakDays = cleanupUpdate?.first,
            sessionId = sessionId,
            cardKey = cardKey,
            keptDelta = keptDelta,
            favoritedDelta = favoritedDelta,
            trashedDelta = trashedDelta,
            trashedBytesDelta = trashedBytesDelta,
            trashedPhotoIds = trashedPhotoIds,
            processedAtMillis = System.currentTimeMillis(),
            action = action,
            keptPhotoIds = keptPhotoIds
        )
        commitCleanupActivityDay(cleanupUpdate)
        var newlyStamped = false
        affectedMonths.forEach { (y, m) -> if (syncMonthStamp(y, m)) newlyStamped = true }
        return newlyStamped
    }

    suspend fun markPhotosKeptAndMovedWithCleanerDecision(
        ids: List<Long>,
        targetAlbumName: String?,
        targetYear: Int?,
        targetMonth: Int?,
        affectedMonths: Set<Pair<Int, Int>>,
        sessionId: String,
        cardKey: String,
        keptDelta: Int,
        favoritedDelta: Int,
        action: com.example.data.CleanupSessionActionEntity?
    ): Boolean {
        if (ids.isEmpty()) return false
        val cleanupUpdate = cleanupActivityUpdateFor(PhotoStatus.KEPT)
        dao.commitCleanupPhotoAlbumDecision(
            ids = ids,
            status = PhotoStatus.KEPT.name,
            cleanupStreakDays = cleanupUpdate?.first,
            targetAlbumName = targetAlbumName,
            targetYear = targetYear,
            targetMonth = targetMonth,
            sessionId = sessionId,
            cardKey = cardKey,
            keptDelta = keptDelta,
            favoritedDelta = favoritedDelta,
            processedAtMillis = System.currentTimeMillis(),
            action = action
        )
        commitCleanupActivityDay(cleanupUpdate)
        val monthsToSync = affectedMonths.toMutableSet()
        if (targetYear != null && targetMonth != null) monthsToSync += targetYear to targetMonth
        var newlyStamped = false
        monthsToSync.forEach { (y, m) -> if (syncMonthStamp(y, m)) newlyStamped = true }
        return newlyStamped
    }

    suspend fun setPhotosFavoriteAndStatusWithCleanerDecision(
        ids: List<Long>,
        isFavorite: Boolean,
        favoritedAtMillis: Long?,
        status: PhotoStatus,
        affectedMonths: Set<Pair<Int, Int>>,
        sessionId: String,
        cardKey: String,
        keptDelta: Int,
        favoritedDelta: Int,
        trashedDelta: Int,
        trashedBytesDelta: Long,
        trashedPhotoIds: Set<Long>,
        action: com.example.data.CleanupSessionActionEntity?
    ): Boolean {
        if (ids.isEmpty()) return false
        val trashedAt = if (status == PhotoStatus.TRASHED) System.currentTimeMillis() else null
        val cleanupUpdate = cleanupActivityUpdateFor(status)
        dao.commitCleanupFavoriteStatusDecision(
            ids = ids,
            isFavorite = isFavorite,
            favoritedAtMillis = favoritedAtMillis,
            status = status.name,
            trashedAtMillis = trashedAt,
            cleanupStreakDays = cleanupUpdate?.first,
            sessionId = sessionId,
            cardKey = cardKey,
            keptDelta = keptDelta,
            favoritedDelta = favoritedDelta,
            trashedDelta = trashedDelta,
            trashedBytesDelta = trashedBytesDelta,
            trashedPhotoIds = trashedPhotoIds,
            processedAtMillis = System.currentTimeMillis(),
            action = action
        )
        commitCleanupActivityDay(cleanupUpdate)
        var newlyStamped = false
        affectedMonths.forEach { (y, m) -> if (syncMonthStamp(y, m)) newlyStamped = true }
        return newlyStamped
    }

    suspend fun keepBestAndTrashOthersWithCleanerDecision(
        bestPhoto: PhotoItemEntity,
        others: List<PhotoItemEntity>,
        sessionId: String,
        cardKey: String,
        action: com.example.data.CleanupSessionActionEntity?,
        additionalKeptCount: Int = 0,
        additionalTreasuredKeptCount: Int = 0,
        additionalKeptPhotoIds: List<Long> = emptyList()
    ): Boolean {
        val cleanupUpdate = cleanupActivityUpdateFor(PhotoStatus.TRASHED)
        dao.commitCleanupKeepBestDecision(
            bestPhotoId = bestPhoto.id,
            otherPhotoIds = others.map { it.id },
            trashedAtMillis = System.currentTimeMillis(),
            cleanupStreakDays = cleanupUpdate?.first,
            sessionId = sessionId,
            cardKey = cardKey,
            keptDelta = 1 + additionalKeptCount,
            favoritedDelta = (if (bestPhoto.isFavorite) 1 else 0) + additionalTreasuredKeptCount,
            trashedDelta = others.size,
            trashedBytesDelta = others.filterNot { it.isSample }.sumOf { it.fileSizeBytes },
            trashedPhotoIds = others.mapTo(HashSet()) { it.id },
            processedAtMillis = System.currentTimeMillis(),
            action = action,
            additionalKeptPhotoIds = additionalKeptPhotoIds
        )
        commitCleanupActivityDay(cleanupUpdate)
        return syncMonthStamp(bestPhoto.year, bestPhoto.month)
    }

    suspend fun markPhotosStatusWithFavoriteSubsetAndCleanerDecision(
        ids: List<Long>,
        favoriteIds: List<Long>,
        favoritedAtMillis: Long?,
        status: PhotoStatus,
        affectedMonths: Set<Pair<Int, Int>>,
        sessionId: String,
        cardKey: String,
        keptDelta: Int,
        favoritedDelta: Int,
        action: com.example.data.CleanupSessionActionEntity?
    ): Boolean {
        if (ids.isEmpty()) return false
        val cleanupUpdate = cleanupActivityUpdateFor(status)
        dao.commitCleanupFavoriteSubsetStatusDecision(
            ids = ids,
            favoriteIds = favoriteIds,
            favoritedAtMillis = favoritedAtMillis,
            status = status.name,
            cleanupStreakDays = cleanupUpdate?.first,
            sessionId = sessionId,
            cardKey = cardKey,
            keptDelta = keptDelta,
            favoritedDelta = favoritedDelta,
            trashedDelta = 0,
            trashedBytesDelta = 0L,
            trashedPhotoIds = emptySet(),
            processedAtMillis = System.currentTimeMillis(),
            action = action
        )
        commitCleanupActivityDay(cleanupUpdate)
        var newlyStamped = false
        affectedMonths.forEach { (y, m) -> if (syncMonthStamp(y, m)) newlyStamped = true }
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

    suspend fun rollbackCleanerDecisionAndRestorePhotoStates(
        restores: List<PhotoRestoreSpec>,
        affectedMonths: Set<Pair<Int, Int>>,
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
        if (restores.isEmpty()) return
        dao.rollbackCleanupDecisionAndRestorePhotoStates(
            restores = restores,
            sessionId = sessionId,
            cardKey = cardKey,
            keptDelta = keptDelta,
            favoritedDelta = favoritedDelta,
            trashedDelta = trashedDelta,
            trashedBytesDelta = trashedBytesDelta,
            trashedPhotoIds = trashedPhotoIds,
            snapshotId = snapshotId,
            updatedAtMillis = updatedAtMillis
        )
        affectedMonths.forEach { (y, m) -> syncMonthStamp(y, m) }
    }

    suspend fun getBurstMembers(groupId: String) = dao.getBurstMembers(groupId)

    suspend fun setBestInStack(groupId: String, bestPhotoId: Long) {
        dao.setBestInStack(groupId, bestPhotoId)
    }

    suspend fun keepBestAndTrashOthers(
        bestPhoto: PhotoItemEntity,
        others: List<PhotoItemEntity>,
        additionalKeptPhotoIds: List<Long> = emptyList()
    ): Boolean {
        val cleanupUpdate = cleanupActivityUpdateFor(PhotoStatus.TRASHED)
        dao.keepBestAndTrashOthersWithCleanupStreak(
            bestPhotoId = bestPhoto.id,
            otherPhotoIds = others.map { it.id },
            trashedAtMillis = System.currentTimeMillis(),
            cleanupStreakDays = cleanupUpdate?.first,
            additionalKeptPhotoIds = additionalKeptPhotoIds
        )
        commitCleanupActivityDay(cleanupUpdate)
        return syncMonthStamp(bestPhoto.year, bestPhoto.month)
    }

    suspend fun restorePhoto(photo: PhotoItemEntity): Boolean {
        val restoredIds = dao.restoreTrashedPhotos(listOf(photo.id))
        if (photo.id !in restoredIds) return false
        dao.deleteMonthStamp(yearMonthKey(photo.year, photo.month))
        return true
    }

    suspend fun restoreAllTrashed(photos: List<PhotoItemEntity>): Set<Long> {
        if (photos.isEmpty()) return emptySet()
        val restoredIds = photos.map { it.id }
            .chunked(FlipYearDao.SQLITE_BIND_CHUNK)
            .flatMap { dao.restoreTrashedPhotos(it) }
            .toSet()
        photos.filter { it.id in restoredIds }
            .map { yearMonthKey(it.year, it.month) }.distinct().forEach {
            dao.deleteMonthStamp(it)
        }
        return restoredIds
    }

    suspend fun selectionStillAvailable(expected: List<PhotoItemEntity>): Boolean = withContext(Dispatchers.IO) {
        val rows = expected.map { it.id }.distinct().chunked(FlipYearDao.SQLITE_BIND_CHUNK)
            .flatMap { dao.getPhotosByIds(it) }.associateBy { it.id }
        val level = catalog.checkMediaAccess()
        expected.all { photo ->
            val row = rows[photo.id]
            row != null && row.sameIndexSource(photo) && row.status == photo.status &&
                row.isFavorite == photo.isFavorite && row.trashedAtMillis == photo.trashedAtMillis &&
                row.motionPhotoType == photo.motionPhotoType && row.pairedMediaStoreKey == photo.pairedMediaStoreKey &&
                (row.isSample || (level != MediaAccessLevel.NONE &&
                    row.mediaVisibilityKind == MediaVisibility.VISIBLE &&
                    catalog.querySystemMediaState(row) == SystemMediaState.ACTIVE))
        } && catalog.checkMediaAccess() == level
    }

    fun buildSystemDeleteIntent(photos: List<PhotoItemEntity>): PendingIntent? {
        // Re-check just before requesting consent, including if permissions changed
        // after the UI selected and persisted the operation.
        if (catalog.checkMediaAccess() != MediaAccessLevel.FULL) return null
        if (photos.any { !it.isSample && (it.motionPhotoKind == MotionPhotoType.PAIRED ||
                it.contentUri?.startsWith("content://") != true) }) return null
        val realMediaUris = photos
            .filter { !it.isSample }
            .flatMap { it.physicalMediaUris }
            .filter { it.startsWith("content://") }
            .distinct()
            .map { Uri.parse(it) }
        return scanner.buildSystemDeletePendingIntent(realMediaUris)
    }

    fun buildSystemWriteIntent(photos: List<PhotoItemEntity>): PendingIntent? {
        return batchEditor.buildSystemWritePendingIntent(photos)
    }

    suspend fun compressPhotosNearLossless(
        photos: List<PhotoItemEntity>,
        preset: CompressionPreset,
        isCurrent: () -> Boolean,
        onProgress: (processed: Int, total: Int, savedBytesSoFar: Long) -> Unit
    ): BatchCompressionResult = mutationCoordinator.compressPhotosNearLossless(photos, preset, isCurrent, ::selectionStillAvailable, onProgress)

    internal suspend fun reconcileInterruptedCompressionOperations(): CompressionRecoveryReport =
        mutationCoordinator.reconcileInterruptedCompressionOperations()

    internal suspend fun acknowledgeRecoveryOperation(operationId: String): Int =
        mutationCoordinator.acknowledgeRecoveryOperation(operationId)

    suspend fun removeSamplePhotos(): Int {
        return dao.removeSampleArchive()
    }

    suspend fun applyManualLocationsBatch(
        updates: List<Pair<PhotoItemEntity, LocationBatchUpdate>>,
        writeExif: Boolean,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> },
        onLocationApplied: (Set<Long>) -> Unit = {},
        onExifProgress: (processed: Int, total: Int, written: Int) -> Unit = { _, _, _ -> }
    ): ManualLocationApplyResult = withContext(Dispatchers.IO) {
        if (updates.isEmpty()) return@withContext ManualLocationApplyResult(emptySet())
        val updatedIds = dao.applyManualLocationBatch(updates.map { it.second }).toSet()
        onLocationApplied(updatedIds)
        val changedUpdates = updates.filter { it.first.id in updatedIds }
        val exifResult = if (writeExif && changedUpdates.isNotEmpty()) {
            batchEditor.writeExifLocationToPhotos(changedUpdates) { processed, total, written ->
                onProgress(processed, total)
                onExifProgress(processed, total, written)
            }
        } else {
            ExifLocationWriteResult(eligibleCount = 0, writtenCount = 0)
        }
        ManualLocationApplyResult(
            updatedPhotoIds = updatedIds,
            exifEligibleCount = exifResult.eligibleCount,
            exifWrittenCount = exifResult.writtenCount
        )
    }

    suspend fun geocodeLocationQuery(query: String): ResolvedGeoLocation? {
        return batchEditor.geocodeLocationQuery(query)
    }

    suspend fun reverseGeocodeCoordinates(
        latitude: Double,
        longitude: Double,
        fallbackLabel: String? = null
    ): ResolvedGeoLocation {
        return batchEditor.reverseGeocodeCoordinates(latitude, longitude, fallbackLabel)
    }

    suspend fun vaultTargets(operationId: String): List<PhotoItemEntity> {
        val selected = dao.openVaultSelection(operationId)
        val rows = getPhotosByIds(selected.map { it.photoId }).associateBy { it.id }
        return selected.mapNotNull { item -> rows[item.photoId]?.takeIf(item::matches) }
    }

    suspend fun purgeLegacyDevicePhotos(operationId: String): LegacyDeleteResult = withContext(Dispatchers.IO) {
        val allowedIds = dao.openVaultSelection(operationId).filter { it.consent in setOf("AWAITING", "GRANTED") }.mapTo(hashSetOf()) { it.photoId }
        val targets = vaultTargets(operationId).filter { it.id in allowedIds }
        if (!selectionStillAvailable(targets)) return@withContext LegacyDeleteResult(emptyList(), targets)
        val result = scanner.deleteDevicePhotosLegacy(targets)
        dao.commitVaultEvidence(operationId, result.deletedPhotos.mapTo(hashSetOf()) { it.id }, true, System.currentTimeMillis())
        result
    }

    suspend fun confirmVaultDeletion(operationId: String): VaultConfirmation = withContext(Dispatchers.IO) {
        val eligible = vaultTargets(operationId).filter { photo ->
            photo.isSample || catalog.querySystemMediaState(photo, reportQueryFailure = true) == SystemMediaState.ABSENT
        }
        dao.commitVaultEvidence(operationId, eligible.mapTo(hashSetOf()) { it.id }, true, System.currentTimeMillis())
    }

    /** Reconciles operations granted by older builds that explicitly moved items to system trash. */
    suspend fun confirmSystemTrash(operationId: String): VaultConfirmation = withContext(Dispatchers.IO) {
        val eligible = vaultTargets(operationId).filter { photo ->
            photo.isSample || catalog.querySystemMediaState(photo, reportQueryFailure = true) == SystemMediaState.TRASHED
        }
        dao.commitVaultEvidence(operationId, eligible.mapTo(hashSetOf()) { it.id }, false, System.currentTimeMillis())
    }

    suspend fun reconcileGrantedVaultOperation(operationId: String): VaultConfirmation = withContext(Dispatchers.IO) {
        val selectionSize = dao.openVaultSelection(operationId).size
        val targets = vaultTargets(operationId)
        val states = targets.associateWith { photo ->
            if (photo.isSample) null else catalog.querySystemMediaState(photo, reportQueryFailure = true)
        }
        val deleted = targets.filter { photo ->
            photo.isSample || states[photo] == SystemMediaState.ABSENT
        }
        val trashedByOlderBuild = targets.filter { photo ->
            !photo.isSample && states[photo] == SystemMediaState.TRASHED
        }
        val now = System.currentTimeMillis()
        val deletionResult = if (deleted.isNotEmpty()) {
            dao.commitVaultEvidence(operationId, deleted.mapTo(hashSetOf()) { it.id }, true, now)
        } else null
        val oldTrashResult = if (trashedByOlderBuild.isNotEmpty()) {
            dao.commitVaultEvidence(operationId, trashedByOlderBuild.mapTo(hashSetOf()) { it.id }, false, now)
        } else null
        val confirmedIds = deletionResult?.confirmedIds.orEmpty() + oldTrashResult?.confirmedIds.orEmpty()
        VaultConfirmation(
            confirmedIds = confirmedIds,
            confirmedBytes = (deletionResult?.confirmedBytes ?: 0L) + (oldTrashResult?.confirmedBytes ?: 0L),
            unconfirmedCount = (selectionSize - confirmedIds.size).coerceAtLeast(0)
        )
    }

    suspend fun reconcileSystemTrashReleases(nowMillis: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        if (catalog.checkMediaAccess() != MediaAccessLevel.FULL) return@withContext 0
        val pending = dao.getPendingSystemReleasePhotos()
        val confirmed = ArrayList<Long>()
        val unknown = ArrayList<Long>()
        for (photo in pending) {
            if (photo.contentUri.isNullOrBlank()) continue
            if (photo.motionPhotoKind == MotionPhotoType.PAIRED) continue
            when (catalog.querySystemMediaState(photo, reportQueryFailure = true)) {
                SystemMediaState.ABSENT -> confirmed.add(photo.id)
                SystemMediaState.ACTIVE -> unknown.add(photo.id)
                else -> Unit
            }
        }
        if (catalog.checkMediaAccess() != MediaAccessLevel.FULL) return@withContext 0
        dao.commitConfirmedSystemReleases(confirmed, unknown, nowMillis)
    }

    private suspend fun syncMonthStamp(year: Int, month: Int): Boolean {
        val monthPhotos = dao.getPhotosForMonth(year, month)
        val key = yearMonthKey(year, month)
        val hasUnreviewed = monthPhotos.any { it.photoStatus == PhotoStatus.UNREVIEWED }
        return if (!hasUnreviewed && monthPhotos.isNotEmpty()) {
            val freed = monthPhotos.filter { it.photoStatus == PhotoStatus.TRASHED && !it.isSample }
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
        private val LEGACY_KEY = Regex("(img|vid)_[0-9]+")
        internal const val FULL_SCAN_MISSING_GRACE_MS = 24L * 60L * 60L * 1000L
        internal const val FULL_SCAN_MIN_MISSING_COUNT = 2
        internal const val SYSTEM_TRASH_RETENTION_MS = 30L * 24L * 60L * 60L * 1000L
        private const val MEDIA_PROBE_BATCH_SIZE = 48
        private const val MEDIA_PROBE_CONCURRENCY = 8
        private val sharedMediaProbeMutex = Mutex()
        private val sharedGpsBackfillMutex = Mutex()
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
        } else if (existing.mediaVisibility == MediaVisibility.VISIBLE.name && existing.isFavorite != item.isFavorite) {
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
