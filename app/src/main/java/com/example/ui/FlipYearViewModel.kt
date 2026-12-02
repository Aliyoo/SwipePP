package com.example.ui

import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import android.content.IntentSender
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.BatchMediaEditor
import com.example.data.CleanupSessionEntity
import com.example.data.CleanupStatsEntity
import com.example.data.CompressionPreset
import com.example.data.FlipYearDatabase
import com.example.data.LocalMediaScanner
import com.example.data.MediaCollection
import com.example.data.MediaScanAccess
import com.example.data.MediaScanAccessException
import com.example.data.MediaScanQueryException
import com.example.data.LocationBatchUpdate
import com.example.data.MediaAccessLevel
import com.example.data.MonthStampEntity
import com.example.data.PhotoItemEntity
import com.example.data.PhotoRepository
import com.example.data.PhotoRestoreSpec
import com.example.data.PhotoStatus
import com.example.data.SimilarityEdgeEntity
import com.example.data.SimilarityGroupEntity
import com.example.data.RecommendationFeedbackAction
import com.example.data.MediaVisibility
import com.example.data.ResolvedGeoLocation
import com.example.data.SameDayLocationMatch
import com.example.data.SystemFavoriteWriteStatus
import com.example.data.CollageBackdropStyle
import com.example.data.CollageExportResult
import com.example.data.CollageSlotTransform
import com.example.data.YearbookCollageExporter
import com.example.data.YearbookCoverConfigEntity
import com.example.data.YearbookCoverMode
import com.example.data.isSafelyCompressibleImage
import com.example.data.smarttag.SmartTagAnalyzer
import com.example.data.smarttag.SmartTaggingPipeline
import com.example.ui.components.resolveSampleDrawable
import com.example.ui.components.CollageTemplate
import com.example.ui.components.buildTimelineClusterLayout
import com.example.ui.domain.LibraryDerivationEngine
import com.example.ui.domain.SimilarPhotoGroupingEngine
import com.example.ui.domain.SimilarityPhotoInput
import com.example.ui.theme.ThemePreferences
import com.example.ui.theme.TimelineSortOrder
import com.example.ui.theme.YearbookCoverStyle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

// Zero-centered semantic lift constants calibrated on Chinese-CLIP RN50 + CLC2 neutral baseline.
// Each photo's Hubness baseline `dot(imgVec, neutralMean)` is subtracted from `dot(imgVec, queryVec)`,
// eliminating document/screenshot/blank-frame bias so true matches sit at +0.026..+0.110 while
// absent-concept queries sit below +0.015.
internal const val SEMANTIC_LIFT_FLOOR = 0.025f
internal const val SEMANTIC_TOP1_MARGIN = 0.036f
internal const val SEMANTIC_MEDIAN_MARGIN = 0.022f
internal const val SEMANTIC_STRONG_LIFT = 0.042f
internal const val SEMANTIC_RAW_FLOOR = 0.435f
internal const val SEMANTIC_MATCH_CAP = 200

internal data class CachedEmbeddingRow(
    val photoId: Long,
    val embeddingFp16: ByteArray,
    val imageBaseline: Float
)

internal data class ScoredSemanticCandidate(
    val photoId: Long,
    val lift: Float,
    val rawCosine: Float
)

/**
 * Pure threshold & ranking filter over debiased semantic candidates. Returns a map of
 * `photoId -> lift` ordered by lift descending, or emptyMap when the query is out-of-library noise.
 */
internal fun selectSemanticMatchesByLift(
    candidates: List<ScoredSemanticCandidate>
): Map<Long, Float> {
    if (candidates.isEmpty()) return emptyMap()
    val sorted = candidates.sortedByDescending { it.lift }
    val top = sorted.first()
    if (top.lift < SEMANTIC_LIFT_FLOOR || top.rawCosine < SEMANTIC_RAW_FLOOR) return emptyMap()

    if (sorted.size >= 6) {
        val mid = sorted.size / 2
        val medianLift = if (sorted.size % 2 == 0) {
            (sorted[mid - 1].lift + sorted[mid].lift) * 0.5f
        } else {
            sorted[mid].lift
        }
        if ((top.lift - medianLift) < SEMANTIC_MEDIAN_MARGIN && top.lift < SEMANTIC_STRONG_LIFT) {
            return emptyMap()
        }
    }

    val cut = (top.lift - SEMANTIC_TOP1_MARGIN).coerceAtLeast(SEMANTIC_LIFT_FLOOR)
    val out = LinkedHashMap<Long, Float>(minOf(sorted.size, SEMANTIC_MATCH_CAP))
    for (item in sorted) {
        if (out.size >= SEMANTIC_MATCH_CAP) break
        if (item.lift < cut) break
        if (item.rawCosine < SEMANTIC_RAW_FLOOR) continue
        out[item.photoId] = item.lift
    }
    return out
}

/**
 * Scores all cached rows against a normalized text query. Large libraries are partitioned across
 * a small number of Default-dispatcher workers so a 10k/50k scan does not occupy one core while
 * the rest of the device remains idle; each worker reuses one decode buffer and emits no per-row
 * decode allocations.
 */
internal suspend fun scoreSemanticCandidates(
    rows: List<CachedEmbeddingRow>,
    queryVec: FloatArray,
    expectedBytes: Int,
    maxWorkers: Int? = null
): List<ScoredSemanticCandidate> = kotlinx.coroutines.coroutineScope {
    if (rows.isEmpty()) return@coroutineScope emptyList()

    fun scoreRange(start: Int, end: Int): List<ScoredSemanticCandidate> {
        val out = ArrayList<ScoredSemanticCandidate>(end - start)
        val v = FloatArray(com.example.data.smarttag.ClipEmbedder.EMBEDDING_DIM)
        for (index in start until end) {
            val row = rows[index]
            if (row.embeddingFp16.size != expectedBytes) continue
            com.example.data.smarttag.decodeEmbeddingFp16Into(row.embeddingFp16, v)
            var dot = 0f
            var normSq = 0f
            for (i in v.indices) {
                dot += queryVec[i] * v[i]
                normSq += v[i] * v[i]
            }
            val rawCosine = if (normSq in 0.99f..1.01f) {
                dot
            } else if (normSq > 0f) {
                dot / kotlin.math.sqrt(normSq)
            } else {
                continue
            }
            out.add(
                ScoredSemanticCandidate(
                    photoId = row.photoId,
                    lift = rawCosine - row.imageBaseline,
                    rawCosine = rawCosine
                )
            )
        }
        return out
    }

    val parallelism = minOf(
        Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
        maxWorkers ?: 4,
        (rows.size / 2048) + 1
    ).coerceAtLeast(1)
    if (parallelism <= 1) {
        return@coroutineScope scoreRange(0, rows.size)
    }
    val chunkSize = (rows.size + parallelism - 1) / parallelism
    val jobs = (0 until parallelism).map { worker ->
        val start = worker * chunkSize
        val end = minOf(rows.size, start + chunkSize)
        if (start >= end) {
            null
        } else {
            async(kotlinx.coroutines.Dispatchers.Default) {
                scoreRange(start, end)
            }
        }
    }.filterNotNull()
    val total = ArrayList<ScoredSemanticCandidate>(rows.size)
    for (part in jobs.awaitAll()) {
        total.addAll(part)
    }
    total
}

sealed interface CleanerSessionStartResult {
    data class Ready(
        val session: ActiveCleanerSession,
        val resumedExisting: Boolean
    ) : CleanerSessionStartResult

    data class Conflict(
        val activeSession: ActiveCleanerSession
    ) : CleanerSessionStartResult
}

class FlipYearViewModel(application: Application) : AndroidViewModel(application) {

    private val database = FlipYearDatabase.getInstance(application)
    private val scanner = LocalMediaScanner(application)
    private val batchEditor = BatchMediaEditor(application)
    private val repository = PhotoRepository(
        dao = database.flipYearDao(),
        scanner = scanner,
        batchEditor = batchEditor,
        cleanupStreakPrefs = application.getSharedPreferences("flipyear_cleanup_progress", android.content.Context.MODE_PRIVATE)
    )

    val recoveryOperations = database.flipYearDao().observeRecoveryOperations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun acknowledgeRecoveryOperation(operationId: String) {
        viewModelScope.launch {
            try {
                val changed = repository.acknowledgeRecoveryOperation(operationId)
                if (changed > 0) showSnackbar(getApplication<Application>().getString(R.string.recovery_record_closed))
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                showSnackbar("无法更新恢复记录，请重试")
            }
        }
    }

    private val undoStack = MutableStateFlow<List<UndoSnapshot>>(emptyList())
    private val cleanerSessionUndoStack = MutableStateFlow<List<UndoSnapshot>>(emptyList())
    private val currentCleanerSessionId = MutableStateFlow<String?>(null)
    private val mediaFilter = MutableStateFlow(MediaFilter.ALL)
    private val timelineSortOrder = MutableStateFlow(
        ThemePreferences(application).userPreferences.value.timelineSortOrder
    )
    private val defaultYearbookCoverStyle = MutableStateFlow(
        ThemePreferences(application).userPreferences.value.yearbookCoverStyle
    )
    private val mediaAccessLevel = MutableStateFlow(repository.checkMediaAccess())
    private val scanAccess = MediaScanAccess(mediaAccessLevel.value)
    private var scanJob: Job? = null
    private var scanRunId = 0L
    private val hasMediaLocationPermission = MutableStateFlow(repository.hasMediaLocationAccess())
    private val isScanningDevice = MutableStateFlow(false)
    private val scanErrorState = MutableStateFlow<ScanErrorState?>(null)
    private val backgroundWorkFailures = MutableStateFlow<Map<BackgroundWorkKind, BackgroundWorkFailure>>(emptyMap())
    private val gpsIndexProgress = MutableStateFlow(GpsIndexProgress())
    private val smartTagProgress = MutableStateFlow(SmartTagIndexProgress())
    private val batchTaskProgress = MutableStateFlow(BatchTaskProgress())
    private val similarityIndexProgress = MutableStateFlow(BatchTaskProgress())
    private val snackbarMessage = MutableStateFlow<SnackbarMessage?>(null)
    private val recentlyStampedMonthKey = MutableStateFlow<String?>(null)
    private val vaultSessionFilterIds = MutableStateFlow<Set<Long>?>(null)
    private val customCleanerSession = MutableStateFlow<CustomCleanerSession?>(null)
    private val treasureGalleryRequest = MutableStateFlow<TreasureGalleryRequest?>(null)
    private var treasureGalleryRequestSerial = 0L
    private val cleanerMutationRejection = MutableStateFlow<CleanerMutationRejection?>(null)
    private var cleanerMutationRejectionSerial = 0L
    private val cleanerSessionUndoNotice = MutableStateFlow<CleanerSessionUndoNotice?>(null)
    private var cleanerSessionUndoNoticeSerial = 0L
    private val cleanerSessionUndoRestoreInProgress = MutableStateFlow(0)
    private data class CleanerSessionMutation(
        val action: suspend () -> Unit,
        val completion: CompletableDeferred<Unit>
    )

    private val cleanerSessionDbMutex = Mutex()
    private val recommendationFeedbackMutex = Mutex()
    private val cleanerSessionMutations = Channel<CleanerSessionMutation>(Channel.UNLIMITED)
    private var gpsBackfillJob: Job? = null
    private var smartTagJob: Job? = null
    private var similarityIndexJob: Job? = null
    @Volatile private var smartTagRerunRequested = false
    private val smartTagAnalyzerLazy = lazy { SmartTagAnalyzer(application) }
    private val smartTagAnalyzer by smartTagAnalyzerLazy
    private val smartTagPipeline by lazy {
        SmartTaggingPipeline(
            dao = database.flipYearDao(),
            analyzer = smartTagAnalyzer,
            drawableResolver = { name -> resolveSampleDrawable(name).takeIf { it != 0 } }
        )
    }
    private var smartTagIndexedOnce = false
    private var interruptedCompressionNoticeShown = false

    // Semantic-search caches. Invalidated automatically by Room's InvalidationTracker whenever
    // photos or photo_embeddings change.
    private var smartTagWarmupDone = false
    private val semanticCacheLock = Any()
    private var semanticCacheRevision = 0L
    private var semanticEmbeddingCache: List<CachedEmbeddingRow>? = null
    private var lastSemanticQuery: Pair<String, FloatArray>? = null

    private fun invalidateSemanticEmbeddingCache() {
        synchronized(semanticCacheLock) {
            semanticCacheRevision++
            semanticEmbeddingCache = null
        }
    }

    private suspend fun semanticRows(expectedBytes: Int): List<CachedEmbeddingRow> {
        val (revision, cached) = synchronized(semanticCacheLock) {
            semanticCacheRevision to semanticEmbeddingCache
        }
        if (cached != null) return cached
        val loaded = loadDebiasedEmbeddingCache(expectedBytes)
        // A database invalidation during a suspend/load must not repopulate a stale cache.
        return synchronized(semanticCacheLock) {
            if (semanticCacheRevision == revision) {
                semanticEmbeddingCache = loaded
                loaded
            } else {
                semanticEmbeddingCache
            }
        } ?: loadDebiasedEmbeddingCache(expectedBytes)
    }

    private var snackbarDismissJob: Job? = null
    private val systemSyncPrefs = application.getSharedPreferences("flipyear_system_sync", Context.MODE_PRIVATE)
    private val pendingFavoriteConsentFlow = MutableStateFlow<PendingFavoriteConsent?>(null)
    val pendingFavoriteConsent: StateFlow<PendingFavoriteConsent?> = pendingFavoriteConsentFlow
    private var favoriteMigrationPromptedThisSession = false

    private var pendingBatchWriteTask: PendingBatchWriteTask? = null
    private var pendingLegacyRetryPhotos: List<PhotoItemEntity> = emptyList()
    private var accumulatedLegacyFreedBytes: Long = 0L
    private var accumulatedLegacyDeletedCount: Int = 0

    private sealed interface PendingBatchWriteTask {
        data class TagLocations(
            val updates: List<Pair<PhotoItemEntity, LocationBatchUpdate>>,
            val summaryLabel: String
        ) : PendingBatchWriteTask
    }

    private data class FavoriteConsentUnit(
        val photos: List<PhotoItemEntity>,
        val favorite: Boolean
    )

    private data class GpsIndexProgress(
        val isIndexing: Boolean = false,
        val processed: Int = 0,
        val total: Int = 0
    )

    private data class SmartTagIndexProgress(
        val isIndexing: Boolean = false,
        val processed: Int = 0,
        val total: Int = 0,
        val tagged: Int = 0,
        val failed: Int = 0,
        val lastError: String? = null,
        val revision: Int = 0
    )

    private data class BatchTaskProgress(
        val message: String? = null,
        val processed: Int = 0,
        val total: Int = 0
    )

    private data class RecoveryMeta(
        val access: MediaAccessLevel,
        val hasLocationPerm: Boolean,
        val scanError: ScanErrorState?,
        val backgroundFailures: Map<BackgroundWorkKind, BackgroundWorkFailure>
    )

    private data class UiMeta(
        val undoDepth: Int,
        val cleanerSessionUndoDepth: Int,
        val access: MediaAccessLevel,
        val hasLocationPerm: Boolean,
        val scanError: ScanErrorState?,
        val backgroundFailures: Map<BackgroundWorkKind, BackgroundWorkFailure>,
        val scanning: Boolean,
        val gpsProgress: GpsIndexProgress,
        val smartTagProgress: SmartTagIndexProgress,
        val batchProgress: BatchTaskProgress,
        val similarityProgress: BatchTaskProgress,
        val snackbar: SnackbarMessage?,
        val recentStamp: String?,
        val vaultSessionFilter: Set<Long>?,
        val customSession: CustomCleanerSession?,
        val activeCleanerSession: ActiveCleanerSession?,
        val treasureRequest: TreasureGalleryRequest?,
        val cleanerRejection: CleanerMutationRejection?,
        val cleanerUndoNotice: CleanerSessionUndoNotice?
    )

    private data class CleanerSessionEvents(
        val treasureRequest: TreasureGalleryRequest?,
        val cleanerRejection: CleanerMutationRejection?,
        val cleanerUndoNotice: CleanerSessionUndoNotice?
    )

    private data class CleanerUndoRollback(
        val sessionId: String,
        val cardKey: String,
        val keptDelta: Int,
        val favoritedDelta: Int,
        val trashedDelta: Int,
        val trashedBytesDelta: Long,
        val trashedPhotoIds: Set<Long>
    )

    private data class DerivedLibraryData(
        val filter: MediaFilter,
        val sortOrder: TimelineSortOrder,
        val allPhotos: List<PhotoItemEntity>,
        val allAccessiblePhotos: List<PhotoItemEntity>,
        val galleryEntries: List<GalleryEntry>,
        val galleryIndex: PrecomputedGalleryIndex,
        val yearbooks: List<YearbookSummary>,
        val monthStamps: Map<String, MonthStampEntity>,
        val trashedPhotos: List<PhotoItemEntity>,
        val locationClusters: List<LocationCluster>,
        val unlocatedPhotos: List<PhotoItemEntity>,
        val stats: CleanupStatsEntity,
        val totalImageCount: Int,
        val totalVideoCount: Int,
        val hasDeviceMedia: Boolean,
        val hasSamplePhotos: Boolean,
        val pendingTrashBytes: Long,
        val inaccessibleMediaIds: Set<Long>,
        val inaccessibleBurstGroupIds: Set<String>
    )

    private val cleanerSessionEventsFlow = combine(
        treasureGalleryRequest,
        cleanerMutationRejection,
        cleanerSessionUndoNotice
    ) { treasureRequest, cleanerRejection, undoNotice ->
        CleanerSessionEvents(treasureRequest, cleanerRejection, undoNotice)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val activeCleanerSessionFlow = database.flipYearDao().observeActiveCleanupSession()
        .flatMapLatest { session ->
            if (session == null) {
                flowOf<ActiveCleanerSession?>(null)
            } else {
                database.flipYearDao().observeCleanupSessionCards(session.sessionId).map { cards ->
                    ActiveCleanerSession(session, cards)
                }
            }
        }

    private val metaFlow = combine(
        combine(undoStack, cleanerSessionUndoStack) { global, session -> global.size to session.size },
        combine(mediaAccessLevel, hasMediaLocationPermission, scanErrorState, backgroundWorkFailures) { access, location, scanError, failures ->
            RecoveryMeta(access, location, scanError, failures)
        },
        combine(isScanningDevice, gpsIndexProgress, smartTagProgress, batchTaskProgress, similarityIndexProgress) { scan, gps, smartTag, batch, similarity ->
            listOf(scan, gps, smartTag, batch, similarity)
        },
        combine(snackbarMessage, recentlyStampedMonthKey, vaultSessionFilterIds, customCleanerSession, cleanerSessionEventsFlow) { snack, stamp, filterIds, custom, events ->
            listOf(snack, stamp, filterIds, custom, events)
        },
        activeCleanerSessionFlow
    ) { undoPair, recoveryMeta, workList, feedbackList, activeCleanerSession ->
        @Suppress("UNCHECKED_CAST")
        UiMeta(
            undoDepth = undoPair.first,
            cleanerSessionUndoDepth = undoPair.second,
            access = recoveryMeta.access,
            hasLocationPerm = recoveryMeta.hasLocationPerm,
            scanError = recoveryMeta.scanError,
            backgroundFailures = recoveryMeta.backgroundFailures,
            scanning = workList[0] as Boolean,
            gpsProgress = workList[1] as GpsIndexProgress,
            smartTagProgress = workList[2] as SmartTagIndexProgress,
            batchProgress = workList[3] as BatchTaskProgress,
            similarityProgress = workList[4] as BatchTaskProgress,
            snackbar = feedbackList[0] as SnackbarMessage?,
            recentStamp = feedbackList[1] as String?,
            vaultSessionFilter = feedbackList[2] as Set<Long>?,
            customSession = feedbackList[3] as CustomCleanerSession?,
            activeCleanerSession = activeCleanerSession,
            treasureRequest = (feedbackList[4] as CleanerSessionEvents).treasureRequest,
            cleanerRejection = (feedbackList[4] as CleanerSessionEvents).cleanerRejection,
            cleanerUndoNotice = (feedbackList[4] as CleanerSessionEvents).cleanerUndoNotice
        )
    }

    /**
     * Heavy O(N) derivations over 10,000+ photos are strictly decoupled from transient UI meta
     * (banners, GPS progress counter, undo depth), conflated during rapid bursts, and executed
     * completely off the main thread on [Dispatchers.Default].
     */
    private val derivedLibraryFlow = combine(
        repository.allActivePhotos,
        repository.trashedPhotos,
        combine(repository.monthStamps, repository.yearbookCovers) { stamps, covers -> stamps to covers },
        repository.cleanupStats,
        combine(mediaFilter, timelineSortOrder, defaultYearbookCoverStyle) { filter, order, coverStyle ->
            Triple(filter, order, coverStyle)
        }
    ) { activePhotos, trashed, stampsAndCovers, stats, filterOrderStyle ->
        val (stamps, coverConfigs) = stampsAndCovers
        val (filter, sortOrder, coverStyle) = filterOrderStyle
        var totalImageCount = 0
        var totalVideoCount = 0
        var hasDeviceMedia = false
        var hasSamplePhotos = false
        val inaccessibleMediaIds = HashSet<Long>()
        val inaccessibleBurstGroupIds = HashSet<String>()
        val accessibleActivePhotos = ArrayList<PhotoItemEntity>(activePhotos.size)
        for (p in activePhotos) {
            if (p.isSample) {
                hasSamplePhotos = true
                accessibleActivePhotos.add(p)
            } else {
                hasDeviceMedia = true
                if (p.mediaVisibilityKind == MediaVisibility.VISIBLE) {
                    accessibleActivePhotos.add(p)
                } else {
                    inaccessibleMediaIds.add(p.id)
                    p.burstGroupId?.let(inaccessibleBurstGroupIds::add)
                    continue
                }
            }
            if (p.isVideo) totalVideoCount++ else totalImageCount++
        }
        if (!hasSamplePhotos) {
            for (t in trashed) {
                if (t.isSample) {
                    hasSamplePhotos = true
                    break
                }
            }
        }

        val filtered = when (filter) {
            MediaFilter.ALL -> accessibleActivePhotos
            MediaFilter.PHOTOS -> accessibleActivePhotos.filter { !it.isVideo }
            MediaFilter.VIDEOS -> accessibleActivePhotos.filter { it.isVideo }
        }

        val stampMap = HashMap<String, MonthStampEntity>(stamps.size * 2)
        for (s in stamps) {
            stampMap[s.yearMonthKey] = s
        }

        val coverConfigMap = HashMap<Int, YearbookCoverConfigEntity>(coverConfigs.size * 2)
        for (c in coverConfigs) {
            coverConfigMap[c.year] = c
        }

        val yearbooks = LibraryDerivationEngine.buildYearbooksLinear(
            photos = filtered,
            stamps = stampMap,
            coverConfigs = coverConfigMap,
            sortOrder = sortOrder,
            defaultCoverStyle = coverStyle
        )

        val visibleGallery = ArrayList<PhotoItemEntity>(filtered.size)
        for (p in filtered) {
            if (p.photoStatus != PhotoStatus.TRASHED) {
                visibleGallery.add(p)
            }
        }

        // Room already emits allActivePhotos ordered by takenAtMillis DESC;
        // reversing in O(1) view for OLDEST_FIRST avoids an extra O(N log N) sort.
        val orderedGallerySource = if (sortOrder == TimelineSortOrder.NEWEST_FIRST) {
            visibleGallery
        } else {
            visibleGallery.asReversed()
        }
        val galleryEntries = LibraryDerivationEngine.buildGalleryEntriesLinear(orderedGallerySource)
        val galleryIndex = buildPrecomputedGalleryIndex(galleryEntries, stampMap)
        val (clusters, unlocated) = LibraryDerivationEngine.buildLocationClustersAndUnlocatedLinear(visibleGallery)

        var pendingBytes = 0L
        for (t in trashed) {
            pendingBytes += t.fileSizeBytes
        }

        DerivedLibraryData(
            filter = filter,
            sortOrder = sortOrder,
            allPhotos = filtered,
            allAccessiblePhotos = accessibleActivePhotos,
            galleryEntries = galleryEntries,
            galleryIndex = galleryIndex,
            yearbooks = yearbooks,
            monthStamps = stampMap,
            trashedPhotos = trashed,
            locationClusters = clusters,
            unlocatedPhotos = unlocated,
            stats = stats,
            totalImageCount = totalImageCount,
            totalVideoCount = totalVideoCount,
            hasDeviceMedia = hasDeviceMedia,
            hasSamplePhotos = hasSamplePhotos,
            pendingTrashBytes = pendingBytes,
            inaccessibleMediaIds = inaccessibleMediaIds,
            inaccessibleBurstGroupIds = inaccessibleBurstGroupIds
        )
    }
        .conflate()
        .flowOn(Dispatchers.Default)

    val uiState: StateFlow<FlipYearUiState> = combine(
        derivedLibraryFlow,
        metaFlow,
        repository.recommendationFeedback,
        repository.similarityGroups
    ) { data, meta, recommendationFeedback, similarityGroups ->
        FlipYearUiState(
            isLoading = false,
            isScanningDevice = meta.scanning,
            scanError = meta.scanError,
            isIndexingGps = meta.gpsProgress.isIndexing,
            gpsIndexedCount = meta.gpsProgress.processed,
            gpsTotalCount = meta.gpsProgress.total,
            mediaAccessLevel = meta.access,
            hasMediaLocationPermission = meta.hasLocationPerm,
            mediaFilter = data.filter,
            timelineSortOrder = data.sortOrder,
            allPhotos = data.allPhotos,
            allAccessiblePhotos = data.allAccessiblePhotos,
            recommendationFeedback = recommendationFeedback,
            similarityGroups = similarityGroups,
            galleryEntries = data.galleryEntries,
            galleryIndex = data.galleryIndex,
            yearbooks = data.yearbooks,
            monthStamps = data.monthStamps,
            trashedPhotos = data.trashedPhotos,
            locationClusters = data.locationClusters,
            unlocatedPhotos = data.unlocatedPhotos,
            stats = data.stats,
            totalImageCount = data.totalImageCount,
            totalVideoCount = data.totalVideoCount,
            hasDeviceMedia = data.hasDeviceMedia,
            hasSamplePhotos = data.hasSamplePhotos,
            pendingTrashBytes = data.pendingTrashBytes,
            inaccessibleMediaCount = data.inaccessibleMediaIds.size,
            inaccessibleMediaIds = data.inaccessibleMediaIds,
            inaccessibleBurstGroupIds = data.inaccessibleBurstGroupIds,
            undoStackDepth = meta.undoDepth,
            cleanerSessionUndoDepth = meta.cleanerSessionUndoDepth,
            snackbarMessage = meta.snackbar,
            feedbackBanner = meta.snackbar?.text,
            recentlyStampedMonthKey = meta.recentStamp,
            vaultSessionFilterIds = meta.vaultSessionFilter,
            customCleanerSession = meta.customSession,
            activeCleanerSession = meta.activeCleanerSession,
            pendingTreasureGalleryRequest = meta.treasureRequest,
            pendingCleanerMutationRejection = meta.cleanerRejection,
            pendingCleanerSessionUndoNotice = meta.cleanerUndoNotice,
            batchTaskMessage = meta.batchProgress.message,
            batchTaskProcessed = meta.batchProgress.processed,
            batchTaskTotal = meta.batchProgress.total,
            isIndexingSmartTags = meta.smartTagProgress.isIndexing,
            smartTagIndexedCount = meta.smartTagProgress.processed,
            smartTagTotalCount = meta.smartTagProgress.total,
            smartTagRevision = meta.smartTagProgress.revision,
            smartTagFailedCount = meta.smartTagProgress.failed,
            smartTagLastError = meta.smartTagProgress.lastError,
            backgroundWorkFailures = meta.backgroundFailures,
            isIndexingSimilarity = meta.similarityProgress.message != null,
            similarityIndexProcessed = meta.similarityProgress.processed,
            similarityIndexTotal = meta.similarityProgress.total
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FlipYearUiState(
            isLoading = true,
            timelineSortOrder = timelineSortOrder.value
        )
    )

    // Registered asynchronously off the UI thread (observer setup can touch the writable
    // database) and unregistered in onCleared so a dead ViewModel is not retained.
    private val semanticInvalidationObserver =
        object : androidx.room.InvalidationTracker.Observer(arrayOf("photos", "photo_embeddings")) {
            override fun onInvalidated(tables: Set<String>) {
                invalidateSemanticEmbeddingCache()
            }
        }

    private fun enqueueCleanerSessionMutation(mutation: suspend () -> Unit): CompletableDeferred<Unit> {
        val completion = CompletableDeferred<Unit>()
        cleanerSessionMutations.trySend(CleanerSessionMutation(mutation, completion))
        return completion
    }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            for (mutation in cleanerSessionMutations) {
                try {
                    cleanerSessionDbMutex.withLock { mutation.action() }
                    mutation.completion.complete(Unit)
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    mutation.completion.completeExceptionally(ce)
                    throw ce
                } catch (t: Throwable) {
                    mutation.completion.completeExceptionally(t)
                    android.util.Log.w("FlipYearViewModel", "cleaner session mutation failed", t)
                }
            }
        }
        // Any write to photos/photo_embeddings (scan, trash, undo, demo removal, purge,
        // backfill upserts — including paths added in the future) invalidates the
        // semantic embedding cache, instead of hooking every mutation site by hand.
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            database.invalidationTracker.addObserver(semanticInvalidationObserver)
        }
        viewModelScope.launch {
            val level = repository.checkMediaAccess()
            mediaAccessLevel.value = level
            hasMediaLocationPermission.value = repository.hasMediaLocationAccess()
            if (level != MediaAccessLevel.NONE) {
                // If Room already has cached device media, let the initial 3D Bookshelf settle at 60/120fps
                // before running the background incremental MediaStore diff scan.
                if (repository.hasCachedDeviceMedia()) {
                    delay(650L)
                }
                scanDeviceMedia(silent = true)
            } else {
                val request = scanAccess.scope
                val recoveryError = runScanRecoveryStep(ScanErrorKind.COMPRESSION_RECOVERY_FAILED)
                if (scanAccess.isCurrent(request) && scanErrorState.value == null) scanErrorState.value = recoveryError
            }
        }
        // Index whatever rows already exist (cached device media or a previously loaded demo
        // archive) even when media permission is missing; the pipeline is idempotent and cheap
        // when there is nothing pending.
        startSmartTagBackfill()
        // Same for the media probe: without it, a permission-less upgrade leaves rows
        // unprobed forever and probe-gated features (compression, EXIF writes) never unlock.
        startMediaProbeBackfill()

        // Include cached inaccessible rows so permission changes cannot skip their cards.
        // Cards that have left the session filter or were confirmed removed can be skipped.
        viewModelScope.launch(Dispatchers.IO) {
            combine(
                activeCleanerSessionFlow,
                repository.allActivePhotos,
                timelineSortOrder
            ) { session, photos, order -> Triple(session, photos, order) }
                .collect { (session, photos, order) ->
                    if (cleanerSessionUndoRestoreInProgress.value > 0) return@collect
                    session ?: return@collect
                    val spec = session.spec
                    val currentKeys = LibraryDerivationEngine.buildArcQueue(
                        allPhotos = photos,
                        year = spec.year,
                        month = spec.month,
                        locationName = spec.locationKey,
                        includeReviewed = spec.includeReviewed,
                        customPhotoIds = spec.customPhotoIds.takeIf { spec.isCustom },
                        sortOrder = order
                    ).mapTo(HashSet()) { it.stableKey }
                    val missingKeys = session.cards
                        .filter { !it.processed && it.cardKey !in currentKeys }
                        .map { it.cardKey }
                    val now = System.currentTimeMillis()
                    if (missingKeys.isNotEmpty()) {
                        database.flipYearDao().skipCleanupSessionCards(session.sessionId, missingKeys, now)
                    }
                    val remainingCount = session.cards.count { !it.processed && it.cardKey !in missingKeys }
                    if (session.cards.isEmpty() || remainingCount == 0) {
                        database.flipYearDao().completeCleanupSession(session.sessionId, now)
                    }
                }
        }
    }

    override fun onCleared() {
        // Removing the last observer makes Room drop its invalidation triggers in a
        // synchronous write transaction — off the main thread, and outside viewModelScope
        // which is already cancelled by the time onCleared runs.
        val tracker = database.invalidationTracker
        val observer = semanticInvalidationObserver
        kotlin.concurrent.thread(isDaemon = true) {
            tracker.removeObserver(observer)
        }
        if (smartTagAnalyzerLazy.isInitialized()) {
            smartTagAnalyzer.close()
        }
        super.onCleared()
    }

    fun requiredMediaPermissions(): Array<String> = repository.requiredMediaPermissions()

    private fun classifyScanError(t: Throwable): ScanErrorKind = when (t) {
        is SecurityException -> if (repository.checkMediaAccess() == MediaAccessLevel.PARTIAL) {
            ScanErrorKind.PERMISSION_PARTIAL
        } else {
            ScanErrorKind.PERMISSION_NONE
        }
        is MediaScanQueryException -> when (t.collection) {
            MediaCollection.IMAGES -> ScanErrorKind.IMAGE_QUERY_FAILED
            MediaCollection.VIDEOS -> ScanErrorKind.VIDEO_QUERY_FAILED
        }
        is java.io.IOException -> ScanErrorKind.IO_FAILED
        is android.database.sqlite.SQLiteException -> ScanErrorKind.QUERY_FAILED
        else -> ScanErrorKind.UNKNOWN
    }

    fun retryScanDeviceMedia() {
        val kind = scanErrorState.value?.kind
        scanDeviceMedia(retryStep = kind?.takeIf {
            it == ScanErrorKind.COMPRESSION_RECOVERY_FAILED || it == ScanErrorKind.TRASH_RECONCILIATION_FAILED
        })
    }

    fun retryFailedBackgroundWork() {
        startFullGpsBackfill()
        startSmartTagBackfill()
        startMediaProbeBackfill()
    }

    private fun recordBackgroundFailure(kind: BackgroundWorkKind, error: String, additionalFailures: Int = 1) {
        val now = System.currentTimeMillis()
        backgroundWorkFailures.value = backgroundWorkFailures.value.toMutableMap().apply {
            val previous = this[kind]
            this[kind] = BackgroundWorkFailure(
                kind = kind,
                failedCount = if (additionalFailures == 1) (previous?.failedCount ?: 0) + 1 else additionalFailures,
                lastError = error,
                occurredAtMillis = now
            )
        }
    }

    private fun clearBackgroundFailure(kind: BackgroundWorkKind) {
        if (kind !in backgroundWorkFailures.value) return
        backgroundWorkFailures.value = backgroundWorkFailures.value - kind
    }

    fun refreshPermissionAndScan(silent: Boolean = false) {
        val prevLocationAccess = hasMediaLocationPermission.value
        val level = repository.checkMediaAccess()
        val nowLocationAccess = repository.hasMediaLocationAccess()
        val scopeChanged = scanAccess.refresh(level, recheckPartialSelection = true)
        if (scopeChanged) scanJob?.cancel()
        mediaAccessLevel.value = level
        hasMediaLocationPermission.value = nowLocationAccess
        val newlyGrantedLocation = !prevLocationAccess && nowLocationAccess
        if (level != MediaAccessLevel.NONE) {
            scanDeviceMedia(silent = silent, forceRescanGps = newlyGrantedLocation)
        } else if (scopeChanged || scanErrorState.value != null) {
            scanErrorState.value = ScanErrorState(ScanErrorKind.PERMISSION_NONE)
        }
    }

    private fun scanDeviceMedia(
        silent: Boolean = false,
        forceRescanGps: Boolean = false,
        retryStep: ScanErrorKind? = null
    ) {
        if (scanJob?.isActive == true) return
        val level = repository.checkMediaAccess()
        scanAccess.refresh(level)
        mediaAccessLevel.value = level
        if (level == MediaAccessLevel.NONE && retryStep != ScanErrorKind.COMPRESSION_RECOVERY_FAILED) {
            scanErrorState.value = ScanErrorState(ScanErrorKind.PERMISSION_NONE)
            return
        }
        val request = scanAccess.scope
        val runId = ++scanRunId
        scanJob = viewModelScope.launch {
            isScanningDevice.value = true
            try {
                scanErrorState.value = null
                if (retryStep != null) {
                    val outcome = runScanRecoveryStep(retryStep)
                    val remaining = if (outcome == null && retryStep == ScanErrorKind.COMPRESSION_RECOVERY_FAILED &&
                        level == MediaAccessLevel.FULL && scanAccess.isCurrent(request)
                    ) runScanRecoveryStep(ScanErrorKind.TRASH_RECONCILIATION_FAILED) else null
                    if (scanAccess.isCurrent(request)) scanErrorState.value = outcome ?: remaining
                    return@launch
                }
                val compressionError = runScanRecoveryStep(ScanErrorKind.COMPRESSION_RECOVERY_FAILED)
                hasMediaLocationPermission.value = repository.hasMediaLocationAccess()
                val systemFavoritesSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                val migrationPending = systemFavoritesSupported && !isSystemFavoriteMigrationComplete()
                val result = repository.syncLocalDeviceMedia(
                    preserveLocalFavorites = migrationPending || !systemFavoritesSupported,
                    isCurrentRequest = { scanAccess.isCurrent(request) }
                )
                scanAccess.verify(request, result.verifiedMediaKeys)
                val trashError = runScanRecoveryStep(ScanErrorKind.TRASH_RECONCILIATION_FAILED)
                if (!scanAccess.isCurrent(request) || repository.checkMediaAccess() != request.level) {
                    throw MediaScanAccessException()
                }
                if (migrationPending && level == MediaAccessLevel.FULL) {
                    migrateLegacyFavoritesIfNeeded(result.favoriteExportCandidates)
                }
                scanErrorState.value = compressionError ?: trashError ?: if (result.totalFound == 0 && level == MediaAccessLevel.PARTIAL) {
                    ScanErrorState(ScanErrorKind.PERMISSION_PARTIAL)
                } else null
                if (!silent) {
                    if (result.totalFound > 0) {
                        showBanner("已扫描本地 ${result.imageCount} 张照片与 ${result.videoCount} 个视频")
                    } else if (level == MediaAccessLevel.FULL) {
                        showBanner(getApplication<Application>().getString(R.string.scan_verified_empty))
                    }
                }
                if (result.totalFound > 0) {
                    startFullGpsBackfill(
                        notifyResult = !silent || forceRescanGps,
                        forceRescan = forceRescanGps
                    )
                }
                startSmartTagBackfill()
                startMediaProbeBackfill()
            } catch (t: Exception) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                if (!scanAccess.isCurrent(request)) return@launch
                android.util.Log.w("FlipYearViewModel", "device media scan failed", t)
                val kind = classifyScanError(t)
                if (t is SecurityException) {
                    val currentLevel = repository.checkMediaAccess()
                    scanAccess.invalidate(currentLevel)
                    mediaAccessLevel.value = currentLevel
                }
                scanErrorState.value = ScanErrorState(kind)
                if (!silent) {
                    showBanner(getApplication<Application>().getString(R.string.scan_recovery_detail_generic))
                }
            } finally {
                if (runId == scanRunId) isScanningDevice.value = false
            }
        }
    }

    private suspend fun runScanRecoveryStep(kind: ScanErrorKind): ScanErrorState? = try {
        if (kind == ScanErrorKind.COMPRESSION_RECOVERY_FAILED) {
            val report = repository.reconcileInterruptedCompressionOperations()
            if (report.unresolvedCount > 0 && !interruptedCompressionNoticeShown) {
                interruptedCompressionNoticeShown = true
                showSnackbar(getApplication<Application>().getString(R.string.scan_compression_recovery_notice), durationMs = 6000L)
            }
            if (report.failedChecks > 0) ScanErrorState(kind) else null
        } else {
            repository.reconcileSystemTrashReleases()
            null
        }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        android.util.Log.w("FlipYearViewModel", "scan recovery failed for $kind", error)
        ScanErrorState(kind)
    }

    fun canActOnMedia(photos: List<PhotoItemEntity>): Boolean {
        if (photos.all { it.isSample }) return true
        val access = repository.checkMediaAccess()
        return photos.all { scanAccess.allows(it, access) }.also { allowed ->
            if (!allowed) showMediaActionPaused()
        }
    }

    fun canActOnSelection(photos: List<PhotoItemEntity>, selectedCount: Int): Boolean {
        if (photos.size == selectedCount) return canActOnMedia(photos)
        showMediaActionPaused()
        return false
    }

    private fun showMediaActionPaused() {
        showSnackbar(getApplication<Application>().getString(R.string.scan_media_action_paused))
    }

    private fun canUndoMediaAction(snapshot: UndoSnapshot): Boolean {
        val ids = snapshot.photoStates.mapTo(HashSet()) { it.photoId }
        val state = uiState.value
        val available = (state.allAccessiblePhotos + state.trashedPhotos)
            .filter { it.id in ids }.distinctBy { it.id }
        if (available.size != ids.size) {
            showMediaActionPaused()
            return false
        }
        return canActOnMedia(available)
    }

    private fun isSystemFavoriteMigrationComplete(): Boolean {
        return systemSyncPrefs.getBoolean(KEY_SYSTEM_FAVORITE_MIGRATION_DONE, false)
    }

    private fun markSystemFavoriteMigrationComplete() {
        systemSyncPrefs.edit().putBoolean(KEY_SYSTEM_FAVORITE_MIGRATION_DONE, true).apply()
    }

    private suspend fun migrateLegacyFavoritesIfNeeded(candidates: List<PhotoItemEntity>) {
        if (candidates.isEmpty()) {
            markSystemFavoriteMigrationComplete()
            return
        }
        if (favoriteMigrationPromptedThisSession) return
        favoriteMigrationPromptedThisSession = true
        writeFavoritesWithOptionalConsent(
            photos = candidates,
            newFavorite = true,
            onApplied = { markSystemFavoriteMigrationComplete() },
            onRejected = {
                showBanner("已有珍藏暂未同步到系统相册，下次启动会再次尝试")
            }
        )
    }

    private suspend fun writeFavoritesWithOptionalConsent(
        photos: List<PhotoItemEntity>,
        newFavorite: Boolean,
        onApplied: suspend () -> Unit,
        onRejected: () -> Unit
    ) {
        if (!canActOnMedia(photos)) {
            onRejected()
            return
        }
        val outcome = repository.writeFavoritesToSystem(photos, newFavorite)
        when (outcome.status) {
            SystemFavoriteWriteStatus.APPLIED,
            SystemFavoriteWriteStatus.LOCAL_ONLY -> if (canActOnMedia(photos)) onApplied() else onRejected()
            SystemFavoriteWriteStatus.NEEDS_CONSENT -> {
                val units = favoriteConsentUnits(photos, newFavorite)
                if (units.isEmpty()) {
                    onApplied()
                } else {
                    queueFavoriteConsentUnits(units, onApplied, onRejected)
                }
            }
        }
    }

    private fun favoriteConsentUnits(
        photos: List<PhotoItemEntity>,
        favorite: Boolean
    ): List<FavoriteConsentUnit> {
        return photos
            .filter { !it.isSample && !it.contentUri.isNullOrBlank() && it.contentUri.startsWith("content://") }
            .chunked(FAVORITE_CONSENT_CHUNK_SIZE)
            .map { FavoriteConsentUnit(it, favorite) }
    }

    private fun queueFavoriteConsentUnits(
        units: List<FavoriteConsentUnit>,
        onApproved: suspend () -> Unit,
        onCancelled: () -> Unit
    ) {
        fun enqueue(index: Int) {
            if (index >= units.size) {
                if (canActOnMedia(units.flatMap { it.photos })) {
                    viewModelScope.launch { onApproved() }
                } else {
                    onCancelled()
                }
                return
            }
            val unit = units[index]
            if (!canActOnMedia(unit.photos)) {
                onCancelled()
                return
            }
            val pendingIntent = repository.buildSystemFavoriteIntent(unit.photos, unit.favorite)
            if (pendingIntent == null) {
                onCancelled()
                return
            }
            pendingFavoriteConsentFlow.value = PendingFavoriteConsent(
                pendingIntent = pendingIntent,
                onApproved = { enqueue(index + 1) },
                onCancelled = onCancelled
            )
        }
        enqueue(0)
    }

    fun confirmPendingFavoriteConsent(granted: Boolean) {
        val pending = pendingFavoriteConsentFlow.value ?: return
        pendingFavoriteConsentFlow.value = null
        if (granted) {
            viewModelScope.launch { pending.onApproved() }
        } else {
            pending.onCancelled()
        }
    }

    private suspend fun runFavoriteMutation(
        photos: List<PhotoItemEntity>,
        newFavorite: Boolean,
        snapshot: UndoSnapshot,
        inCleanerSession: Boolean,
        showFeedback: Boolean,
        successText: String,
        afterFavoriteApplied: suspend () -> Unit = {},
        afterFavoriteRejected: () -> Unit = {},
        applyLocalFavorite: suspend (ids: List<Long>, isFavorite: Boolean, favoritedAtMillis: Long?) -> Unit = { ids, isFavorite, favoritedAtMillis ->
            repository.togglePhotosFavorite(ids, isFavorite, favoritedAtMillis)
        }
    ) {
        val targets = photos.filter { it.isFavorite != newFavorite }
        val operationAtMillis = System.currentTimeMillis()
        if (targets.isEmpty()) {
            pushUndo(snapshot, inCleanerSession = inCleanerSession)
            afterFavoriteApplied()
            if (showFeedback) {
                showSnackbar(text = successText, undoSnapshot = snapshot)
            }
            return
        }
        writeFavoritesWithOptionalConsent(
            photos = targets,
            newFavorite = newFavorite,
            onApplied = {
                applyLocalFavorite(
                    targets.map { it.id },
                    newFavorite,
                    if (newFavorite) operationAtMillis else null
                )
                pushUndo(snapshot, inCleanerSession = inCleanerSession)
                afterFavoriteApplied()
                if (showFeedback) {
                    showSnackbar(text = successText, undoSnapshot = snapshot)
                }
            },
            onRejected = {
                afterFavoriteRejected()
                if (inCleanerSession) {
                    snapshot.cardKey?.let { cardKey ->
                        cleanerMutationRejectionSerial += 1L
                        cleanerMutationRejection.value = CleanerMutationRejection(
                            cardKey = cardKey,
                            requestId = cleanerMutationRejectionSerial
                        )
                    }
                }
                showBanner("未获得系统授权，珍藏状态未变更")
            }
        )
    }

    /**
     * Runs batched background GPS indexing only on device items with `gpsScanned = false`
     * (unless `forceRescan = true`), so visiting Footprint on a 10,000-photo library is instant
     * once initial indexing completes.
     */
    fun startFullGpsBackfill(notifyResult: Boolean = false, forceRescan: Boolean = false) {
        if (gpsBackfillJob?.isActive == true) {
            if (!forceRescan) return
            gpsBackfillJob?.cancel()
        }
        hasMediaLocationPermission.value = repository.hasMediaLocationAccess()
        if (repository.checkMediaAccess() == MediaAccessLevel.NONE) return

        gpsBackfillJob = viewModelScope.launch {
            try {
                val newlyLocated = repository.backfillAllMissingGpsLocations(
                    forceRescanUnlocated = forceRescan
                ) { processed, total, _ ->
                    if (total > 0) {
                        gpsIndexProgress.value = GpsIndexProgress(
                            isIndexing = processed < total,
                            processed = processed,
                            total = total
                        )
                    }
                }
                clearBackgroundFailure(BackgroundWorkKind.GPS)
                if (notifyResult && newlyLocated > 0) {
                    showBanner("已完成全部定位解析，新增 $newlyLocated 项足迹媒体")
                } else if (notifyResult && forceRescan) {
                    showBanner("全部定位检查完成，当前足迹已是最新")
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                android.util.Log.w("FlipYearViewModel", "gps backfill failed", t)
                recordBackgroundFailure(BackgroundWorkKind.GPS, t.message ?: "定位解析失败")
            } finally {
                gpsIndexProgress.value = GpsIndexProgress(isIndexing = false, processed = 0, total = 0)
            }
        }
    }

    /**
     * Background ML content tagging (ML Kit object/scene labels + on-device MobileCLIP
     * zero-shot categories). Idempotent: only rows behind the current taxonomy version
     * are processed, so repeated calls after incremental syncs are cheap.
     */
    private var mediaProbeJob: Job? = null

    /**
     * Background media probe (embedded motion photos / animated WebP). Silent by design:
     * rows are playable progressively as batches land, newest first.
     */
    fun startMediaProbeBackfill() {
        if (mediaProbeJob?.isActive == true) return
        mediaProbeJob = viewModelScope.launch {
            try {
                val result = repository.backfillMediaProbe()
                if (result.failedCount > 0) {
                    recordBackgroundFailure(BackgroundWorkKind.MEDIA_PROBE, "有 ${result.failedCount} 项媒体探测暂时失败", result.failedCount)
                } else {
                    clearBackgroundFailure(BackgroundWorkKind.MEDIA_PROBE)
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                android.util.Log.w("FlipYearViewModel", "media probe backfill failed", t)
                recordBackgroundFailure(BackgroundWorkKind.MEDIA_PROBE, t.message ?: "媒体探测失败")
            }
        }
    }

    fun startSmartTagBackfill() {
        // Warm up the text tower independently of vision indexing (they hold separate mutexes),
        // so semantic search stays snappy even while a large library is still indexing.
        if (!smartTagWarmupDone) {
            smartTagWarmupDone = true
            viewModelScope.launch {
                try {
                    smartTagAnalyzer.neutralConceptBaseline()
                    smartTagAnalyzer.encodeText("照片")
                } catch (t: Throwable) {
                    if (t !is kotlinx.coroutines.CancellationException) {
                        android.util.Log.w("FlipYearViewModel", "semantic warmup failed", t)
                    }
                }
            }
        }
        if (smartTagJob?.isActive == true) {
            // The pipeline caps a run at the pending count sampled when it started; media scanned
            // mid-run would otherwise wait for the next launch. Remember the follow-up request
            // and re-run when the active job finishes.
            smartTagRerunRequested = true
            return
        }
        smartTagJob = viewModelScope.launch {
            try {
                do {
                    smartTagRerunRequested = false
                    var lastReportedProcessed = 0
                    val processed = smartTagPipeline.runPending { progress ->
                        val prev = smartTagProgress.value
                        val bumpedRev = if (progress.processed > lastReportedProcessed &&
                            (progress.processed % 12 == 0 || !progress.isRunning)
                        ) {
                            lastReportedProcessed = progress.processed
                            prev.revision + 1
                        } else {
                            prev.revision
                        }
                        smartTagProgress.value = SmartTagIndexProgress(
                            isIndexing = progress.isRunning && progress.total > 0,
                            processed = progress.processed,
                            total = progress.total,
                            tagged = progress.tagged,
                            failed = progress.failed,
                            lastError = progress.lastError,
                            revision = bumpedRev
                        )
                    }
                    val finalProgress = smartTagProgress.value
                    val completed = processed > 0 &&
                        finalProgress.processed >= finalProgress.total &&
                        finalProgress.failed == 0 &&
                        finalProgress.lastError == null
                    if (completed && !smartTagIndexedOnce) {
                        showBanner("智能标签索引完成，可在筛选中按内容标签查找")
                    }
                    if (completed) smartTagIndexedOnce = true
                } while (smartTagRerunRequested)
                if (smartTagProgress.value.failed == 0 && smartTagProgress.value.lastError == null) {
                    clearBackgroundFailure(BackgroundWorkKind.SMART_TAGS)
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                android.util.Log.w("FlipYearViewModel", "smart tag backfill failed", t)
                val message = t.message ?: "智能标签索引失败"
                recordBackgroundFailure(BackgroundWorkKind.SMART_TAGS, message)
                val prev = smartTagProgress.value
                smartTagProgress.value = prev.copy(lastError = message)
            } finally {
                val prev = smartTagProgress.value
                smartTagProgress.value = prev.copy(isIndexing = false)
            }
        }
    }

    /**
     * Encodes [keyword] with the cn-clip text tower and computes Hubness-debiased zero-centered
     * lift (`dot(imgVec, queryVec) - dot(imgVec, neutralMean)`) against every visible stored
     * embedding. The structured result lets search UI distinguish indexing, unavailable models,
     * missing embeddings, true empty matches, and runtime failures instead of conflating them all
     * with an empty score map.
     */
    suspend fun computeSemanticSearchResult(keyword: String): SemanticSearchResult {
        val trimmed = keyword.trim()
        val progress = smartTagProgress.value
        if (trimmed.isBlank()) return SemanticSearchResult()
        return try {
            val cached = lastSemanticQuery
            val queryVec = if (cached != null && cached.first == trimmed) {
                cached.second
            } else {
                smartTagAnalyzer.encodeText(trimmed)?.also {
                    lastSemanticQuery = trimmed to it
                } ?: return SemanticSearchResult(
                    status = SemanticSearchStatus.MODEL_UNAVAILABLE,
                    indexedCount = progress.processed,
                    totalCount = progress.total,
                    taggedCount = progress.tagged,
                    failedCount = progress.failed,
                    indexError = progress.lastError,
                    errorMessage = "文本语义模型暂不可用"
                )
            }
            val expectedBytes = queryVec.size * 2
            val rows = semanticRows(expectedBytes)
            if (rows.isEmpty()) {
                return SemanticSearchResult(
                    status = if (progress.isIndexing) SemanticSearchStatus.INDEXING else SemanticSearchStatus.NO_INDEX,
                    indexedCount = progress.processed,
                    totalCount = progress.total,
                    taggedCount = progress.tagged,
                    failedCount = progress.failed,
                    indexError = progress.lastError
                )
            }

            val candidates = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                scoreSemanticCandidates(rows, queryVec, expectedBytes)
            }
            val matches = selectSemanticMatchesByLift(candidates)
            SemanticSearchResult(
                status = when {
                    progress.isIndexing -> SemanticSearchStatus.INDEXING
                    matches.isEmpty() -> SemanticSearchStatus.EMPTY_NO_MATCH
                    else -> SemanticSearchStatus.READY
                },
                matches = matches,
                indexedCount = progress.processed.coerceAtLeast(rows.size),
                totalCount = progress.total,
                taggedCount = progress.tagged,
                failedCount = progress.failed,
                indexError = progress.lastError
            )
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            android.util.Log.w("FlipYearViewModel", "semantic search failed", t)
            SemanticSearchResult(
                status = SemanticSearchStatus.MODEL_UNAVAILABLE,
                indexedCount = progress.processed,
                totalCount = progress.total,
                taggedCount = progress.tagged,
                failedCount = progress.failed,
                indexError = progress.lastError,
                errorMessage = t.message ?: "语义搜索失败"
            )
        }
    }

    fun startSimilarityIndexRebuild() {
        if (similarityIndexJob?.isActive == true) return
        similarityIndexJob = viewModelScope.launch {
            val totalHint = uiState.value.allAccessiblePhotos.count {
                it.status != PhotoStatus.TRASHED.name && it.status != PhotoStatus.PURGED.name
            }
            similarityIndexProgress.value = BatchTaskProgress(
                message = "正在读取语义向量",
                processed = 0,
                total = totalHint
            )
            try {
                val embeddingRows = database.flipYearDao().getAllEmbeddings()
                if (embeddingRows.isEmpty()) {
                    similarityIndexProgress.value = BatchTaskProgress()
                    showSnackbar("暂无可用语义向量，请先完成智能识别")
                    return@launch
                }
                val photos = repository.getPhotosByIds(embeddingRows.map { it.photoId })
                val photoById = photos.associateBy { it.id }
                val inputs = kotlinx.coroutines.withContext(Dispatchers.Default) {
                    val out = ArrayList<SimilarityPhotoInput>(embeddingRows.size)
                    embeddingRows.forEachIndexed { index, row ->
                        val photo = photoById[row.photoId] ?: return@forEachIndexed
                        if (photo.isVideo) return@forEachIndexed
                        out += SimilarityPhotoInput(
                            photoId = photo.id,
                            embeddingFp16 = row.embeddingFp16,
                            burstGroupId = photo.burstGroupId,
                            pairedMediaKeys = setOfNotNull(
                                photo.mediaStoreKey,
                                photo.contentUri,
                                photo.pairedMediaStoreKey,
                                photo.motionVideoUri
                            ).filter { it.isNotBlank() }.toSet(),
                            qualityScore = photo.qualityScore,
                            isBestInStack = photo.isBestInStack,
                            isFavorite = photo.isFavorite
                        )
                        if ((index + 1) % 256 == 0 || index + 1 == embeddingRows.size) {
                            similarityIndexProgress.value = BatchTaskProgress(
                                message = "正在比较相似照片",
                                processed = index + 1,
                                total = embeddingRows.size
                            )
                        }
                    }
                    out
                }
                val groups = kotlinx.coroutines.withContext(Dispatchers.Default) {
                    SimilarPhotoGroupingEngine.buildGroups(inputs)
                }
                val now = System.currentTimeMillis()
                val groupEntities = ArrayList<SimilarityGroupEntity>(groups.size)
                val edgeEntities = ArrayList<SimilarityEdgeEntity>()
                for (group in groups) {
                    val groupPhotos = group.photoIds.mapNotNull { photoById[it] }
                    val digest = java.security.MessageDigest.getInstance("SHA-256")
                        .digest(group.photoIds.sorted().joinToString(",").toByteArray())
                        .joinToString("") { "%02x".format(it) }
                        .take(24)
                    val groupId = "sim_v${SimilarPhotoGroupingEngine.ALGORITHM_VERSION}_$digest"
                    groupEntities += SimilarityGroupEntity(
                        groupId = groupId,
                        algorithmVersion = SimilarPhotoGroupingEngine.ALGORITHM_VERSION,
                        representativePhotoId = group.representativePhotoId,
                        photoIdsCsv = group.photoIds.joinToString(","),
                        photoCount = group.photoIds.size,
                        totalBytes = groupPhotos.sumOf { it.fileSizeBytes },
                        updatedAtMillis = now
                    )
                    group.edges.forEach { edge ->
                        edgeEntities += SimilarityEdgeEntity(groupId, edge.firstPhotoId, edge.secondPhotoId, edge.score)
                    }
                }
                similarityIndexProgress.value = BatchTaskProgress(
                    message = "正在写入相似索引",
                    processed = embeddingRows.size,
                    total = embeddingRows.size
                )
                database.flipYearDao().replaceSimilarityIndex(groupEntities, edgeEntities)
                similarityIndexProgress.value = BatchTaskProgress()
                val coverageSuffix = if (embeddingRows.size < totalHint) {
                    "；语义向量覆盖 ${embeddingRows.size}/$totalHint 张"
                } else {
                    ""
                }
                showSnackbar("已发现 ${groupEntities.size} 组相似照片$coverageSuffix")
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                android.util.Log.w("FlipYearViewModel", "similarity index failed", t)
                similarityIndexProgress.value = BatchTaskProgress()
                showSnackbar("相似照片索引失败，请稍后重试")
            }
        }
    }

    fun clearSimilarityIndex() {
        similarityIndexJob?.cancel()
        viewModelScope.launch {
            database.flipYearDao().replaceSimilarityIndex(emptyList(), emptyList())
            similarityIndexProgress.value = BatchTaskProgress()
            showSnackbar("已清除相似照片索引")
        }
    }

    suspend fun computeSemanticMatches(keyword: String): Map<Long, Float> =
        computeSemanticSearchResult(keyword).matches

    private suspend fun loadDebiasedEmbeddingCache(expectedBytes: Int): List<CachedEmbeddingRow> {
        val dao = database.flipYearDao()
        val version = com.example.data.smarttag.SmartTagHeuristics.CONTENT_LABEL_VERSION
        val neutralBaseline = smartTagAnalyzer.neutralConceptBaseline()
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val out = ArrayList<CachedEmbeddingRow>()
            val v = FloatArray(com.example.data.smarttag.ClipEmbedder.EMBEDDING_DIM)
            var afterId = 0L
            while (true) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val page = dao.getVisibleEmbeddingsPage(version, afterId, 512)
                if (page.isEmpty()) break
                for (row in page) {
                    afterId = row.photoId
                    if (row.embeddingFp16.size != expectedBytes) continue
                val base = if (neutralBaseline != null && neutralBaseline.size == v.size) {
                    com.example.data.smarttag.decodeEmbeddingFp16Into(row.embeddingFp16, v)
                    var dot = 0f
                    var normSq = 0f
                    for (i in v.indices) {
                        dot += v[i] * neutralBaseline[i]
                        normSq += v[i] * v[i]
                    }
                    if (normSq in 0.99f..1.01f) {
                        dot
                    } else if (normSq > 0f) {
                        dot / kotlin.math.sqrt(normSq)
                    } else {
                        0f
                    }
                } else {
                    0.43f
                }
                out.add(
                    CachedEmbeddingRow(
                        photoId = row.photoId,
                        embeddingFp16 = row.embeddingFp16,
                        imageBaseline = base
                    )
                )
                }
            }
            out
        }
    }

    fun loadDemoArchive() {
        viewModelScope.launch {
            undoStack.value = emptyList()
            cleanerSessionUndoStack.value = emptyList()
            repository.loadDemoArchive()
            showSnackbar("已加载示例照片与 4K 视频影集")
            startSmartTagBackfill()
            startMediaProbeBackfill()
        }
    }

    fun removeDemoArchive() {
        viewModelScope.launch {
            val removed = repository.removeSamplePhotos()
            undoStack.value = emptyList()
            cleanerSessionUndoStack.value = emptyList()
            if (removed > 0) {
                showSnackbar("已移除示例影集（共 $removed 项）")
            } else {
                showSnackbar("当前没有示例影集")
            }
        }
    }

    fun setVaultSessionFilter(photoIds: Set<Long>?) {
        vaultSessionFilterIds.value = photoIds?.takeIf { it.isNotEmpty() }
    }

    fun resetCleanerSessionUndo() {
        cleanerSessionUndoStack.value = emptyList()
    }

    fun setMediaFilter(filter: MediaFilter) {
        mediaFilter.value = filter
    }

    fun setDefaultYearbookCoverStyle(style: YearbookCoverStyle) {
        if (defaultYearbookCoverStyle.value != style) {
            defaultYearbookCoverStyle.value = style
        }
    }

    fun saveYearbookCover(
        year: Int,
        mode: YearbookCoverMode,
        selectedPhotoIds: List<Long>,
        intervalSeconds: Int,
        collageTemplateId: String = "",
        collageSpacingDp: Float = 4f,
        collageBackdrop: CollageBackdropStyle = CollageBackdropStyle.EDITION,
        slotTransforms: List<CollageSlotTransform> = emptyList()
    ) {
        viewModelScope.launch {
            val sanitizedInterval = intervalSeconds.coerceIn(3, 12)
            repository.saveYearbookCover(
                year = year,
                mode = mode,
                selectedPhotoIds = selectedPhotoIds,
                intervalSeconds = sanitizedInterval,
                collageTemplateId = collageTemplateId,
                collageSpacingDp = collageSpacingDp,
                collageBackdrop = collageBackdrop,
                slotTransforms = slotTransforms
            )
            val msg = when (mode) {
                YearbookCoverMode.SMART_CAROUSEL -> {
                    val label = if (defaultYearbookCoverStyle.value == YearbookCoverStyle.COLLAGE) "智能拼图" else "智能轮播"
                    "${year}年已恢复跟随全局默认（$label）"
                }
                YearbookCoverMode.CUSTOM_COLLAGE -> "已保存 ${year}年专属不规则拼图封面"
                YearbookCoverMode.SINGLE_CUSTOM -> "已锁定 ${year}年专属单图封面"
                YearbookCoverMode.CUSTOM_CAROUSEL -> "已保存 ${year}年 ${selectedPhotoIds.size} 张自选轮播封面"
            }
            showBanner(msg)
        }
    }

    fun resetYearbookCoverToSmart(year: Int) {
        viewModelScope.launch {
            repository.resetYearbookCover(year)
            val label = if (defaultYearbookCoverStyle.value == YearbookCoverStyle.COLLAGE) "智能拼图" else "智能轮播"
            showBanner("${year}年已恢复全局默认（$label）")
        }
    }

    suspend fun exportYearbookCollage(
        year: Int,
        photos: List<PhotoItemEntity>,
        template: CollageTemplate,
        spacingDp: Float,
        backdrop: CollageBackdropStyle,
        editionColorArgb: Int,
        slotTransforms: List<CollageSlotTransform>,
        includeYearWatermark: Boolean
    ): CollageExportResult {
        val result = YearbookCollageExporter.exportCollageToGallery(
            context = getApplication(),
            year = year,
            photos = photos,
            template = template,
            spacingDp = spacingDp,
            backdrop = backdrop,
            editionColorArgb = editionColorArgb,
            slotTransforms = slotTransforms,
            includeYearWatermark = includeYearWatermark
        )
        showBanner(result.message)
        return result
    }

    fun setCustomCleanerSession(title: String, photoIds: Set<Long>, includeReviewed: Boolean = true) {
        customCleanerSession.value = if (photoIds.isEmpty()) {
            null
        } else {
            CustomCleanerSession(
                title = title,
                photoIds = photoIds,
                includeReviewed = includeReviewed
            )
        }
    }

    fun clearCustomCleanerSession() {
        customCleanerSession.value = null
    }

    suspend fun prepareCleanerSession(
        spec: CleanerSessionSpec,
        initialCardKeys: List<String>,
        replaceExisting: Boolean = false
    ): CleanerSessionStartResult {
        val dao = database.flipYearDao()
        val activeEntity = dao.getActiveCleanupSession()
        var reusableActive: ActiveCleanerSession? = null
        if (activeEntity != null && !replaceExisting) {
            val activeCards = dao.getCleanupSessionCards(activeEntity.sessionId)
            val active = ActiveCleanerSession(activeEntity, activeCards)
            if (activeCards.all { it.processed }) {
                dao.completeCleanupSession(activeEntity.sessionId, System.currentTimeMillis())
            } else if (!spec.matches(activeEntity)) {
                return CleanerSessionStartResult.Conflict(active)
            } else {
                reusableActive = active
            }
        }
        if (reusableActive != null) {
            val active = reusableActive
            dao.syncCleanupSessionCards(
                sessionId = active.sessionId,
                cardKeys = initialCardKeys.distinct(),
                updatedAtMillis = System.currentTimeMillis()
            )
            return CleanerSessionStartResult.Ready(
                session = active.copy(cards = dao.getCleanupSessionCards(active.sessionId)),
                resumedExisting = true
            )
        }

        val now = System.currentTimeMillis()
        val entity = spec.toEntity(
            sessionId = UUID.randomUUID().toString(),
            nowMillis = now
        )
        val distinctCardKeys = initialCardKeys.distinct()
        dao.createCleanupSession(entity, distinctCardKeys)
        if (distinctCardKeys.isEmpty()) {
            dao.completeCleanupSession(entity.sessionId, now)
        }
        return CleanerSessionStartResult.Ready(
            session = ActiveCleanerSession(entity, dao.getCleanupSessionCards(entity.sessionId)),
            resumedExisting = false
        )
    }

    fun recordCleanerSessionDecision(
        sessionId: String,
        cardKey: String,
        keptDelta: Int,
        favoritedDelta: Int,
        trashedDelta: Int,
        trashedBytesDelta: Long,
        trashedPhotoIds: Set<Long>
    ) {
        enqueueCleanerSessionMutation {
            database.flipYearDao().recordCleanupSessionDecision(
                sessionId = sessionId,
                cardKey = cardKey,
                keptDelta = keptDelta,
                favoritedDelta = favoritedDelta,
                trashedDelta = trashedDelta,
                trashedBytesDelta = trashedBytesDelta,
                trashedPhotoIds = trashedPhotoIds,
                processedAtMillis = System.currentTimeMillis()
            )
        }
    }

    fun rollbackCleanerSessionDecision(
        sessionId: String,
        cardKey: String,
        keptDelta: Int,
        favoritedDelta: Int,
        trashedDelta: Int,
        trashedBytesDelta: Long,
        trashedPhotoIds: Set<Long>
    ) {
        enqueueCleanerSessionMutation {
            database.flipYearDao().rollbackCleanupSessionDecision(
                sessionId = sessionId,
                cardKey = cardKey,
                keptDelta = keptDelta,
                favoritedDelta = favoritedDelta,
                trashedDelta = trashedDelta,
                trashedBytesDelta = trashedBytesDelta,
                trashedPhotoIds = trashedPhotoIds,
                updatedAtMillis = System.currentTimeMillis()
            )
        }
    }


    fun replaceCleanerSessionDecision(
        sessionId: String,
        supersededCardKey: String,
        supersededKeptDelta: Int,
        supersededFavoritedDelta: Int,
        supersededTrashedDelta: Int,
        supersededTrashedBytesDelta: Long,
        supersededTrashedPhotoIds: Set<Long>,
        cardKey: String,
        keptDelta: Int,
        favoritedDelta: Int,
        trashedDelta: Int,
        trashedBytesDelta: Long,
        trashedPhotoIds: Set<Long>
    ) {
        enqueueCleanerSessionMutation {
            database.flipYearDao().rollbackCleanupSessionDecision(
                sessionId = sessionId,
                cardKey = supersededCardKey,
                keptDelta = supersededKeptDelta,
                favoritedDelta = supersededFavoritedDelta,
                trashedDelta = supersededTrashedDelta,
                trashedBytesDelta = supersededTrashedBytesDelta,
                trashedPhotoIds = supersededTrashedPhotoIds,
                updatedAtMillis = System.currentTimeMillis()
            )
            database.flipYearDao().recordCleanupSessionDecision(
                sessionId = sessionId,
                cardKey = cardKey,
                keptDelta = keptDelta,
                favoritedDelta = favoritedDelta,
                trashedDelta = trashedDelta,
                trashedBytesDelta = trashedBytesDelta,
                trashedPhotoIds = trashedPhotoIds,
                processedAtMillis = System.currentTimeMillis()
            )
        }
    }

    fun syncCleanerSessionQueue(sessionId: String, cardKeys: List<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            database.flipYearDao().syncCleanupSessionCards(
                sessionId = sessionId,
                cardKeys = cardKeys.distinct(),
                updatedAtMillis = System.currentTimeMillis()
            )
        }
    }

    fun completeCleanerSession(sessionId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val dao = database.flipYearDao()
            if (dao.getCleanupSessionCards(sessionId).all { it.processed }) {
                dao.completeCleanupSession(sessionId, System.currentTimeMillis())
            }
        }
    }

    suspend fun abandonCleanerSession(sessionId: String) {
        database.flipYearDao().abandonCleanupSession(sessionId, System.currentTimeMillis())
    }

    fun requestTreasureGalleryView(year: Int?, month: Int?) {
        treasureGalleryRequestSerial += 1L
        treasureGalleryRequest.value = TreasureGalleryRequest(
            year = year,
            month = month,
            requestId = treasureGalleryRequestSerial
        )
    }

    fun consumeTreasureGalleryRequest() {
        treasureGalleryRequest.value = null
    }

    fun consumeCleanerMutationRejection() {
        cleanerMutationRejection.value = null
    }

    fun consumeCleanerSessionUndoNotice() {
        cleanerSessionUndoNotice.value = null
    }

    fun setTimelineSortOrder(order: TimelineSortOrder) {
        timelineSortOrder.value = order
    }

    fun getMonthPagesForYear(
        year: Int,
        state: FlipYearUiState = uiState.value,
        showEmptyMonths: Boolean = false
    ): List<MonthPageModel> {
        return LibraryDerivationEngine.buildMonthPagesForYear(
            year = year,
            allPhotos = state.allPhotos,
            monthStamps = state.monthStamps,
            sortOrder = state.timelineSortOrder,
            showEmptyMonths = showEmptyMonths
        )
    }

    fun buildArcQueue(
        year: Int?,
        month: Int?,
        locationName: String?,
        includeReviewed: Boolean = false,
        state: FlipYearUiState = uiState.value,
        customPhotoIds: Set<Long>? = null
    ): List<CleanupCardItem> {
        return LibraryDerivationEngine.buildArcQueue(
            allPhotos = state.allAccessiblePhotos.filter { it.burstGroupId !in state.inaccessibleBurstGroupIds },
            year = year,
            month = month,
            locationName = locationName,
            includeReviewed = includeReviewed,
            customPhotoIds = customPhotoIds,
            sortOrder = state.timelineSortOrder
        )
    }

    private val memoryReviewUndoScope = "memory_review"

    val memoryReviewUndoAvailable: StateFlow<Boolean> = undoStack
        .map { snapshots -> snapshots.any { it.undoScope == memoryReviewUndoScope } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun undoLastMemoryReviewAction(): Boolean {
        val current = undoStack.value
        val snapshot = current.lastOrNull { it.undoScope == memoryReviewUndoScope } ?: return false
        if (!canUndoMediaAction(snapshot)) return false
        undoStack.value = current.filterNot { it.id == snapshot.id }
        cleanerSessionUndoStack.value = cleanerSessionUndoStack.value.filterNot { it.id == snapshot.id }
        launchUndoSnapshot(snapshot, triggeredByShake = false)
        return true
    }

    fun acceptTreasureRecommendation(photo: PhotoItemEntity) {
        toggleFavoritePhoto(photo, true) {
            recommendationFeedbackMutex.withLock {
                repository.recordRecommendationFeedback(photo.id, RecommendationFeedbackAction.ACCEPTED)
            }
        }
    }

    fun markRecommendationNotInterested(photo: PhotoItemEntity) {
        viewModelScope.launch {
            recommendationFeedbackMutex.withLock {
                repository.recordRecommendationFeedback(photo.id, RecommendationFeedbackAction.NOT_INTERESTED)
            }
        }
    }

    fun undoRecommendationNotInterested(photoId: Long) {
        viewModelScope.launch {
            recommendationFeedbackMutex.withLock {
                repository.clearRecommendationFeedback(photoId)
            }
        }
    }

    fun swipeTrashPhoto(
        photo: PhotoItemEntity,
        fromCleanerSession: Boolean = false,
        showFeedback: Boolean = true,
        fromMemoryReview: Boolean = false
    ) {
        if (!canActOnMedia(listOf(photo))) return
        val mediaNoun = if (photo.isVideo) "视频" else "照片"
        val snapshot = UndoSnapshot(
            photoStates = listOf(
                PhotoStateBackup(
                    photoId = photo.id,
                    year = photo.year,
                    month = photo.month,
                    previousStatus = photo.status,
                    previousFavorite = photo.isFavorite,
                    previousFavoritedAtMillis = photo.favoritedAtMillis,
                    previousBucketName = photo.bucketName
                )
            ),
            description = "已撤回${mediaNoun}移入回收站",
            actionLabel = "撤销：移入回收站 1 项",
            cardKey = "single_${photo.id}"
        )
        val scopedSnapshot = if (fromMemoryReview) snapshot.copy(undoScope = memoryReviewUndoScope) else snapshot
        viewModelScope.launch {
            pushUndo(scopedSnapshot, inCleanerSession = fromCleanerSession)
            val newlyStamped = repository.markPhotoStatus(photo.id, PhotoStatus.TRASHED, photo.year, photo.month)
            if (!fromCleanerSession && showFeedback) {
                showSnackbar(
                    text = "已将 1 项${mediaNoun}移入回收站",
                    undoSnapshot = scopedSnapshot
                )
            }
            if (newlyStamped) triggerMonthStamped(photo.year, photo.month)
        }
    }

    fun keepPhoto(
        photo: PhotoItemEntity,
        markFavorite: Boolean = false,
        fromCleanerSession: Boolean = false,
        showFeedback: Boolean = true,
        fromMemoryReview: Boolean = false,
        onCompleted: (Boolean) -> Unit = {}
    ) {
        if (!canActOnMedia(listOf(photo))) {
            onCompleted(false)
            return
        }
        val actionText = if (markFavorite) "珍藏并保留" else "保留"
        val snapshot = UndoSnapshot(
            photoStates = listOf(
                PhotoStateBackup(
                    photoId = photo.id,
                    year = photo.year,
                    month = photo.month,
                    previousStatus = photo.status,
                    previousFavorite = photo.isFavorite,
                    previousFavoritedAtMillis = photo.favoritedAtMillis,
                    previousBucketName = photo.bucketName,
                    favoriteTouched = markFavorite && !photo.isFavorite
                )
            ),
            description = "已撤回${actionText}操作",
            actionLabel = "撤销：${actionText} 1 项",
            cardKey = "single_${photo.id}"
        )
        val scopedSnapshot = if (fromMemoryReview) snapshot.copy(undoScope = memoryReviewUndoScope) else snapshot
        viewModelScope.launch {
            suspend fun completeKeep() {
                val newlyStamped = repository.markPhotoStatus(photo.id, PhotoStatus.KEPT, photo.year, photo.month)
                if (newlyStamped) triggerMonthStamped(photo.year, photo.month)
            }
            if (markFavorite && !photo.isFavorite) {
                runFavoriteMutation(
                    photos = listOf(photo),
                    newFavorite = true,
                    snapshot = scopedSnapshot,
                    inCleanerSession = fromCleanerSession,
                    showFeedback = showFeedback && !fromCleanerSession,
                    successText = "已收入珍藏并保留 1 项",
                    afterFavoriteApplied = { onCompleted(true) },
                    afterFavoriteRejected = { onCompleted(false) },
                    applyLocalFavorite = { ids, isFavorite, favoritedAtMillis ->
                        val newlyStamped = repository.setPhotosFavoriteAndStatus(
                            ids = ids,
                            isFavorite = isFavorite,
                            favoritedAtMillis = favoritedAtMillis,
                            status = PhotoStatus.KEPT,
                            affectedMonths = setOf(photo.year to photo.month)
                        )
                        if (newlyStamped) triggerMonthStamped(photo.year, photo.month)
                    }
                )
            } else {
                pushUndo(scopedSnapshot, inCleanerSession = fromCleanerSession)
                completeKeep()
                if (!fromCleanerSession && showFeedback) {
                    showSnackbar(
                        text = "已标记保留 1 项",
                        undoSnapshot = scopedSnapshot
                    )
                }
                onCompleted(true)
            }
        }
    }

    fun toggleFavoritePhoto(
        photo: PhotoItemEntity,
        newFavorite: Boolean,
        afterFavoriteAppliedExtra: suspend () -> Unit = {}
    ) {
        if (!canActOnMedia(listOf(photo))) return
        val actionText = if (newFavorite) "珍藏" else "取消珍藏"
        val snapshot = UndoSnapshot(
            photoStates = listOf(
                PhotoStateBackup(
                    photoId = photo.id,
                    year = photo.year,
                    month = photo.month,
                    previousStatus = photo.status,
                    previousFavorite = photo.isFavorite,
                    previousFavoritedAtMillis = photo.favoritedAtMillis,
                    previousBucketName = photo.bucketName,
                    favoriteTouched = newFavorite != photo.isFavorite
                )
            ),
            description = "已撤回${actionText}",
            actionLabel = "撤销：${actionText} 1 项"
        )
        viewModelScope.launch {
            runFavoriteMutation(
                photos = listOf(photo),
                newFavorite = newFavorite,
                snapshot = snapshot,
                inCleanerSession = false,
                showFeedback = true,
                successText = if (newFavorite) "已收入珍藏" else "已移出珍藏",
                afterFavoriteApplied = {
                    val currentPhoto = repository.getPhotosByIds(listOf(photo.id)).firstOrNull() ?: photo
                    if (newFavorite && currentPhoto.photoStatus == PhotoStatus.UNREVIEWED) {
                        val newlyStamped = repository.markPhotoStatus(photo.id, PhotoStatus.KEPT, photo.year, photo.month)
                        if (newlyStamped) triggerMonthStamped(photo.year, photo.month)
                    }
                    afterFavoriteAppliedExtra()
                }
            )
        }
    }

    fun keepEntireBurstStack(
        stack: CleanupCardItem.BurstStack,
        markFavorite: Boolean = false,
        fromCleanerSession: Boolean = true
    ) {
        if (!canActOnMedia(stack.photos)) return
        val actionText = if (markFavorite) "珍藏最佳帧并保留整组" else "保留整组"
        val snapshot = UndoSnapshot(
            photoStates = stack.photos.map {
                PhotoStateBackup(
                    photoId = it.id,
                    year = it.year,
                    month = it.month,
                    previousStatus = it.status,
                    previousFavorite = it.isFavorite,
                    previousFavoritedAtMillis = it.favoritedAtMillis,
                    previousBucketName = it.bucketName,
                    favoriteTouched = markFavorite && it.id == stack.bestPhoto.id && !it.isFavorite
                )
            },
            description = "已撤回${actionText} (${stack.photos.size} 张)",
            actionLabel = "撤销：保留连拍 ${stack.photos.size} 张",
            cardKey = stack.stableKey
        )
        viewModelScope.launch {
            suspend fun completeKeepStack() {
                val months = stack.photos.map { it.year to it.month }.toSet()
                val newlyStamped = repository.markPhotosStatus(
                    ids = stack.photos.map { it.id },
                    status = PhotoStatus.KEPT,
                    affectedMonths = months
                )
                if (newlyStamped) triggerMonthStamped(stack.bestPhoto.year, stack.bestPhoto.month)
            }
            if (markFavorite && !stack.bestPhoto.isFavorite) {
                runFavoriteMutation(
                    photos = listOf(stack.bestPhoto),
                    newFavorite = true,
                    snapshot = snapshot,
                    inCleanerSession = fromCleanerSession,
                    showFeedback = !fromCleanerSession,
                    successText = "已保留整组 ${stack.photos.size} 张连拍照片",
                    afterFavoriteApplied = { completeKeepStack() }
                )
            } else {
                pushUndo(snapshot, inCleanerSession = fromCleanerSession)
                completeKeepStack()
                if (!fromCleanerSession) {
                    showSnackbar(
                        text = "已保留整组 ${stack.photos.size} 张连拍照片",
                        undoSnapshot = snapshot
                    )
                }
            }
        }
    }

    fun keepBestAndTrashStackOthers(
        stack: CleanupCardItem.BurstStack,
        chosenBest: PhotoItemEntity = stack.bestPhoto,
        fromCleanerSession: Boolean = false
    ) {
        if (!canActOnMedia(stack.photos)) return
        val others = stack.photos.filter { it.id != chosenBest.id }
        val snapshot = UndoSnapshot(
            photoStates = stack.photos.map {
                PhotoStateBackup(
                    photoId = it.id,
                    year = it.year,
                    month = it.month,
                    previousStatus = it.status,
                    previousFavorite = it.isFavorite,
                    previousFavoritedAtMillis = it.favoritedAtMillis,
                    previousBucketName = it.bucketName
                )
            },
            description = "已还原 ${stack.photos.size} 张连拍照片",
            actionLabel = "撤销：仅留最佳（移入回收站 ${others.size} 张）",
            cardKey = stack.stableKey
        )
        viewModelScope.launch {
            pushUndo(snapshot, inCleanerSession = fromCleanerSession)
            repository.setBestInStack(stack.groupId, chosenBest.id)
            val newlyStamped = repository.keepBestAndTrashOthers(chosenBest, others)
            showSnackbar(
                text = "已仅留最佳照片，${others.size} 张相似连拍移入回收站",
                undoSnapshot = snapshot
            )
            if (newlyStamped) triggerMonthStamped(chosenBest.year, chosenBest.month)
        }
    }

    fun keepOnlySimilarPhoto(photos: List<PhotoItemEntity>, chosenPhoto: PhotoItemEntity) {
        if (!canActOnMedia(photos)) return
        val distinctPhotos = photos.distinctBy { it.id }
        val others = distinctPhotos.filter { it.id != chosenPhoto.id }
        if (distinctPhotos.isEmpty() || distinctPhotos.none { it.id == chosenPhoto.id }) return
        val snapshot = UndoSnapshot(
            photoStates = distinctPhotos.map {
                PhotoStateBackup(
                    photoId = it.id,
                    year = it.year,
                    month = it.month,
                    previousStatus = it.status,
                    previousFavorite = it.isFavorite,
                    previousFavoritedAtMillis = it.favoritedAtMillis,
                    previousBucketName = it.bucketName
                )
            },
            description = "已还原相似照片组 (${distinctPhotos.size} 张)",
            actionLabel = "撤销：仅留所选（移入回收站 ${others.size} 张）"
        )
        viewModelScope.launch {
            pushUndo(snapshot)
            val newlyStamped = repository.keepBestAndTrashOthers(chosenPhoto, others)
            showSnackbar(
                text = "已保留所选照片，其余 ${others.size} 张移入回收站",
                undoSnapshot = snapshot
            )
            if (newlyStamped) triggerMonthStamped(chosenPhoto.year, chosenPhoto.month)
        }
    }

    fun selectBestInStack(groupId: String, photoId: Long) {
        viewModelScope.launch {
            val photo = repository.getPhotosByIds(listOf(photoId)).singleOrNull() ?: return@launch
            if (!canActOnMedia(listOf(photo))) return@launch
            repository.setBestInStack(groupId, photoId)
        }
    }

    fun buildGalleryEntries(photos: List<PhotoItemEntity>): List<GalleryEntry> {
        return LibraryDerivationEngine.buildGalleryEntries(photos)
    }

    fun keepBestInGalleryBurst(burst: GalleryEntry.Burst, chosenBest: PhotoItemEntity = burst.bestPhoto) {
        keepBestAndTrashStackOthers(
            stack = CleanupCardItem.BurstStack(
                groupId = burst.groupId,
                photos = burst.photos,
                bestPhoto = burst.bestPhoto
            ),
            chosenBest = chosenBest
        )
    }

    fun trashEntireStack(stack: CleanupCardItem.BurstStack, fromCleanerSession: Boolean = true) {
        if (!canActOnMedia(stack.photos)) return
        val snapshot = UndoSnapshot(
            photoStates = stack.photos.map {
                PhotoStateBackup(
                    photoId = it.id,
                    year = it.year,
                    month = it.month,
                    previousStatus = it.status,
                    previousFavorite = it.isFavorite,
                    previousFavoritedAtMillis = it.favoritedAtMillis,
                    previousBucketName = it.bucketName
                )
            },
            description = "已还原整组连拍 (${stack.photos.size} 张)",
            actionLabel = "撤销：移入回收站 ${stack.photos.size} 张",
            cardKey = stack.stableKey
        )
        viewModelScope.launch {
            pushUndo(snapshot, inCleanerSession = fromCleanerSession)
            val months = stack.photos.map { it.year to it.month }.toSet()
            val newlyStamped = repository.markPhotosStatus(
                ids = stack.photos.map { it.id },
                status = PhotoStatus.TRASHED,
                affectedMonths = months
            )
            if (!fromCleanerSession) {
                showSnackbar(
                    text = "已将整组 ${stack.photos.size} 张连拍移入回收站",
                    undoSnapshot = snapshot
                )
            }
            if (newlyStamped) triggerMonthStamped(stack.bestPhoto.year, stack.bestPhoto.month)
        }
    }

    fun bulkTrashPhotos(photos: List<PhotoItemEntity>) {
        if (photos.isEmpty() || !canActOnMedia(photos)) return
        val snapshot = UndoSnapshot(
            photoStates = photos.map {
                PhotoStateBackup(
                    photoId = it.id,
                    year = it.year,
                    month = it.month,
                    previousStatus = it.status,
                    previousFavorite = it.isFavorite,
                    previousFavoritedAtMillis = it.favoritedAtMillis,
                    previousBucketName = it.bucketName
                )
            },
            description = "已撤回移入回收站 (${photos.size} 项)",
            actionLabel = "撤销：移入回收站 ${photos.size} 项"
        )
        viewModelScope.launch {
            pushUndo(snapshot)
            val months = photos.map { it.year to it.month }.toSet()
            val newlyStamped = repository.markPhotosStatus(
                ids = photos.map { it.id },
                status = PhotoStatus.TRASHED,
                affectedMonths = months
            )
            val mb = photos.sumOf { it.fileSizeBytes } / (1024.0 * 1024.0)
            showSnackbar(
                text = String.format("已将 %d 项移入回收站 (%.1f MB)", photos.size, mb),
                undoSnapshot = snapshot
            )
            if (newlyStamped) {
                val first = photos.first()
                triggerMonthStamped(first.year, first.month)
            }
        }
    }

    fun bulkKeepPhotos(photos: List<PhotoItemEntity>, markFavorite: Boolean = false) {
        if (photos.isEmpty() || !canActOnMedia(photos)) return
        val snapshot = UndoSnapshot(
            photoStates = photos.map {
                PhotoStateBackup(
                    photoId = it.id,
                    year = it.year,
                    month = it.month,
                    previousStatus = it.status,
                    previousFavorite = it.isFavorite,
                    previousFavoritedAtMillis = it.favoritedAtMillis,
                    previousBucketName = it.bucketName,
                    favoriteTouched = markFavorite && !it.isFavorite
                )
            },
            description = if (markFavorite) "已撤回批量珍藏 (${photos.size} 项)" else "已撤回批量保留 (${photos.size} 项)",
            actionLabel = if (markFavorite) "撤销：批量珍藏 ${photos.size} 项" else "撤销：保留 ${photos.size} 项"
        )
        viewModelScope.launch {
            val ids = photos.map { it.id }
            suspend fun completeBulkKeep() {
                val months = photos.map { it.year to it.month }.toSet()
                val newlyStamped = repository.markPhotosStatus(
                    ids = ids,
                    status = PhotoStatus.KEPT,
                    affectedMonths = months
                )
                if (newlyStamped) {
                    val first = photos.first()
                    triggerMonthStamped(first.year, first.month)
                }
            }
            if (markFavorite) {
                runFavoriteMutation(
                    photos = photos,
                    newFavorite = true,
                    snapshot = snapshot,
                    inCleanerSession = false,
                    showFeedback = true,
                    successText = "已收入珍藏并保留 ${photos.size} 项媒体",
                    afterFavoriteApplied = { completeBulkKeep() }
                )
            } else {
                pushUndo(snapshot)
                completeBulkKeep()
                showSnackbar(
                    text = "已批量保留 ${photos.size} 项媒体",
                    undoSnapshot = snapshot
                )
            }
        }
    }

    fun bulkMovePhotos(
        photos: List<PhotoItemEntity>,
        targetAlbumName: String?,
        targetYear: Int? = null,
        targetMonth: Int? = null
    ) {
        if (photos.isEmpty() || !canActOnMedia(photos)) return
        val snapshot = UndoSnapshot(
            photoStates = photos.map {
                PhotoStateBackup(
                    photoId = it.id,
                    year = it.year,
                    month = it.month,
                    previousStatus = it.status,
                    previousFavorite = it.isFavorite,
                    previousFavoritedAtMillis = it.favoritedAtMillis,
                    previousBucketName = it.bucketName
                )
            },
            description = "已撤回移动 (${photos.size} 项)",
            actionLabel = "撤销：移动 ${photos.size} 项"
        )
        viewModelScope.launch {
            pushUndo(snapshot)
            repository.movePhotos(
                photos = photos,
                targetAlbumName = targetAlbumName?.trim()?.takeIf { it.isNotBlank() },
                targetYear = targetYear,
                targetMonth = targetMonth
            )
            val destDesc = buildString {
                if (!targetAlbumName.isNullOrBlank()) append("「${targetAlbumName.trim()}」")
                if (targetYear != null && targetMonth != null) {
                    if (isNotEmpty()) append(" · ")
                    append("${targetYear}年${targetMonth}月影集")
                }
            }.ifBlank { "目标相册" }
            showSnackbar(
                text = "已将 ${photos.size} 项移动至 $destDesc",
                undoSnapshot = snapshot
            )
        }
    }

    /**
     * Stage 1.3: Safe non-destructive compression writes a NEW MediaStore file and moves the
     * original photo into FlipYear's Trash Vault, so no destructive overwrite permission dialog
     * is required and originals remain recoverable.
     */
    fun requestBatchCompress(
        photos: List<PhotoItemEntity>,
        preset: CompressionPreset
    ): PendingIntent? {
        val imageTargets = photos.filter { !it.isVideo }
        if (!canActOnMedia(imageTargets)) return null
        if (imageTargets.isEmpty()) {
            showSnackbar("所选项目中暂无可压缩的照片")
            return null
        }
        executeBatchCompress(photos = photos, preset = preset)
        return null
    }

    fun requestBatchManualLocation(
        photos: List<PhotoItemEntity>,
        locationName: String,
        latitude: Double,
        longitude: Double,
        writeExif: Boolean
    ): PendingIntent? {
        val cleanName = locationName.trim()
        if (photos.isEmpty() || cleanName.isEmpty() || !canActOnMedia(photos)) return null
        val updates = photos.map { photo ->
            photo to LocationBatchUpdate(
                id = photo.id,
                locationName = cleanName,
                latitude = latitude,
                longitude = longitude
            )
        }
        val writeIntent = if (writeExif) repository.buildSystemWriteIntent(photos) else null
        return if (writeIntent != null) {
            pendingBatchWriteTask = PendingBatchWriteTask.TagLocations(
                updates = updates,
                summaryLabel = cleanName
            )
            writeIntent
        } else {
            executeBatchLocationUpdates(
                updates = updates,
                writeExif = writeExif,
                summaryLabel = cleanName,
                writeDeclinedFallback = false
            )
            null
        }
    }

    fun requestBatchSameDayLocation(
        matches: List<SameDayLocationMatch>,
        writeExif: Boolean
    ): PendingIntent? {
        if (matches.isEmpty()) return null
        val updates = matches.map { match ->
            match.photo to LocationBatchUpdate(
                id = match.photo.id,
                locationName = match.matchedLocationName,
                latitude = match.matchedLatitude,
                longitude = match.matchedLongitude
            )
        }
        val targetPhotos = matches.map { it.photo }
        if (!canActOnMedia(targetPhotos)) return null
        val writeIntent = if (writeExif) repository.buildSystemWriteIntent(targetPhotos) else null
        return if (writeIntent != null) {
            pendingBatchWriteTask = PendingBatchWriteTask.TagLocations(
                updates = updates,
                summaryLabel = "同日智能推断"
            )
            writeIntent
        } else {
            executeBatchLocationUpdates(
                updates = updates,
                writeExif = writeExif,
                summaryLabel = "同日智能推断",
                writeDeclinedFallback = false
            )
            null
        }
    }

    fun confirmPendingBatchWrite(granted: Boolean) {
        val task = pendingBatchWriteTask ?: return
        pendingBatchWriteTask = null
        when (task) {
            is PendingBatchWriteTask.TagLocations -> {
                if (!canActOnMedia(task.updates.map { it.first })) return
                executeBatchLocationUpdates(
                    updates = task.updates,
                    writeExif = granted,
                    summaryLabel = task.summaryLabel,
                    writeDeclinedFallback = !granted
                )
            }
        }
    }

    suspend fun geocodeLocationQuery(query: String): ResolvedGeoLocation? {
        return repository.geocodeLocationQuery(query)
    }

    private fun executeBatchCompress(
        photos: List<PhotoItemEntity>,
        preset: CompressionPreset
    ) {
        if (batchTaskProgress.value.message != null) {
            showSnackbar("已有批量处理任务正在进行，请稍候")
            return
        }
        viewModelScope.launch {
            val imageCount = photos.count { !it.isVideo && isSafelyCompressibleImage(it) }
            batchTaskProgress.value = BatchTaskProgress(
                message = "正在批量压缩 (0/$imageCount)",
                processed = 0,
                total = imageCount
            )
            try {
                val request = scanAccess.scope
                val hasDevicePhotos = photos.any { !it.isSample && !it.isVideo }
                val result = repository.compressPhotosNearLossless(
                    photos = photos,
                    preset = preset,
                    isAccessCurrent = {
                        !hasDevicePhotos || (scanAccess.isCurrent(request) && repository.checkMediaAccess() == request.level)
                    }
                ) { processed, total, _ ->
                    batchTaskProgress.value = BatchTaskProgress(
                        message = "正在批量压缩 ($processed/$total)",
                        processed = processed,
                        total = total
                    )
                }
                scanAccess.addVerifiedKeys(request, result.compressedUpdates.mapNotNull { it.newCompressedPhoto?.mediaStoreKey })
                val compressedCount = result.compressedUpdates.size
                val savedMb = result.totalSavedBytes / (1024.0 * 1024.0)
                val summary = when {
                    compressedCount > 0 -> buildString {
                        append(String.format("已另存 %d 张压缩照片，预计清理原图后净节省 %.1f MB；原图已移入回收站可随时还原", compressedCount, savedMb))
                        if (result.skippedAlreadyOptimalCount > 0) {
                            append("（${result.skippedAlreadyOptimalCount} 张已是最优跳过）")
                        }
                        if (result.skippedProtectedCount > 0) {
                            append("；已保护 ${result.skippedProtectedCount} 个 Live/特殊格式")
                        }
                    }
                    result.skippedProtectedCount > 0 ->
                        "已保护 ${result.skippedProtectedCount} 个 Live/特殊格式，未进行破坏性压缩"
                    result.skippedAlreadyOptimalCount > 0 ->
                        "所选 ${result.skippedAlreadyOptimalCount} 张照片体积已最优，无需重复压缩"
                    else ->
                        "未能压缩所选照片，请确认存储空间充足"
                }
                showSnackbar(summary, durationMs = 4500L)
                if (result.failedCount > 0) recoverFailedCompression()
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                android.util.Log.w("FlipYearViewModel", "compression commit failed", e)
                showSnackbar(getApplication<Application>().getString(R.string.scan_compression_recovery_notice), durationMs = 4500L)
                recoverFailedCompression()
            } finally {
                batchTaskProgress.value = BatchTaskProgress()
            }
        }
    }

    private suspend fun recoverFailedCompression() {
        val error = runScanRecoveryStep(ScanErrorKind.COMPRESSION_RECOVERY_FAILED)
        if (error != null && scanErrorState.value == null) scanErrorState.value = error
    }

    private fun executeBatchLocationUpdates(
        updates: List<Pair<PhotoItemEntity, LocationBatchUpdate>>,
        writeExif: Boolean,
        summaryLabel: String,
        writeDeclinedFallback: Boolean
    ) {
        if (updates.isEmpty()) return
        if (batchTaskProgress.value.message != null) {
            showSnackbar("已有批量处理任务正在进行，请稍候")
            return
        }
        val snapshot = UndoSnapshot(
            photoStates = updates.map { (photo, _) ->
                PhotoStateBackup(
                    photoId = photo.id,
                    year = photo.year,
                    month = photo.month,
                    previousStatus = photo.status,
                    previousFavorite = photo.isFavorite,
                    previousFavoritedAtMillis = photo.favoritedAtMillis,
                    previousBucketName = photo.bucketName,
                    restoreLocation = true,
                    previousLocationName = photo.locationName,
                    previousLatitude = photo.latitude,
                    previousLongitude = photo.longitude,
                    previousGpsScanned = photo.gpsScanned
                )
            },
            description = "已撤回批量定位更新 (${updates.size} 项)",
            actionLabel = "撤销：定位 ${updates.size} 项"
        )
        viewModelScope.launch {
            pushUndo(snapshot)

            if (writeExif) {
                batchTaskProgress.value = BatchTaskProgress(
                    message = "正在写入照片定位 (0/${updates.size})",
                    processed = 0,
                    total = updates.size
                )
            }

            try {
                val exifWritten = repository.applyManualLocationsBatch(
                    updates = updates,
                    writeExif = writeExif
                ) { processed, total ->
                    if (total > 0) {
                        batchTaskProgress.value = BatchTaskProgress(
                            message = "正在写入照片 EXIF 定位 ($processed/$total)",
                            processed = processed,
                            total = total
                        )
                    }
                }
                val msg = when {
                    writeDeclinedFallback ->
                        "已为 ${updates.size} 项更新影集定位至「$summaryLabel」（未修改原图 EXIF）"
                    writeExif && exifWritten > 0 ->
                        "已为 ${updates.size} 项补全定位「$summaryLabel」（已同步写入 $exifWritten 张原图 EXIF）"
                    else ->
                        "已为 ${updates.size} 项补全定位「$summaryLabel」"
                }
                showSnackbar(text = msg, undoSnapshot = snapshot)
            } finally {
                batchTaskProgress.value = BatchTaskProgress()
            }
        }
    }

    /**
     * Stage 1.4: Message-bound undo restores ONLY the exact snapshot attached to a Snackbar,
     * leaving any other unrelated undo entries intact.
     */
    private fun launchUndoSnapshot(snapshot: UndoSnapshot, triggeredByShake: Boolean) {
        val guardCleanerSession = snapshot.cleanerSessionId != null
        if (guardCleanerSession) {
            cleanerSessionUndoRestoreInProgress.value += 1
        }
        viewModelScope.launch {
            try {
                applyUndoSnapshot(snapshot, triggeredByShake = triggeredByShake)
            } finally {
                if (guardCleanerSession) {
                    cleanerSessionUndoRestoreInProgress.value -= 1
                }
            }
        }
    }

    fun undoBySnapshot(snapshot: UndoSnapshot) {
        if (!canUndoMediaAction(snapshot)) return
        undoStack.value = undoStack.value.filterNot { it.id == snapshot.id }
        cleanerSessionUndoStack.value = cleanerSessionUndoStack.value.filterNot { it.id == snapshot.id }
        dismissBanner()
        launchUndoSnapshot(snapshot, triggeredByShake = false)
    }

    /**
     * Stage 1.4: Shake-to-undo and cleaner undo button operate strictly within the active
     * ArcCleaner session stack (never rolling back unrelated actions from Gallery/Vault).
     * Returns the restored cardKey if any, so ArcCleanerScreen can unmark it in Revisit mode.
     */
    fun undoCleanerSessionAction(triggeredByShake: Boolean = false): String? {
        val current = cleanerSessionUndoStack.value
        if (current.isEmpty()) return null
        val snapshot = current.last()
        if (!canUndoMediaAction(snapshot)) return null
        cleanerSessionUndoStack.value = current.dropLast(1)
        undoStack.value = undoStack.value.filterNot { it.id == snapshot.id }
        launchUndoSnapshot(snapshot, triggeredByShake = triggeredByShake)
        return snapshot.cardKey
    }

    fun undoLastAction(triggeredByShake: Boolean = false): Boolean {
        val current = undoStack.value
        if (current.isEmpty()) return false
        val snapshot = current.last()
        if (!canUndoMediaAction(snapshot)) return false
        undoStack.value = current.dropLast(1)
        cleanerSessionUndoStack.value = cleanerSessionUndoStack.value.filterNot { it.id == snapshot.id }
        launchUndoSnapshot(snapshot, triggeredByShake = triggeredByShake)
        return true
    }

    private suspend fun applyUndoSnapshot(snapshot: UndoSnapshot, triggeredByShake: Boolean) {
        val favoriteBackups = snapshot.photoStates.filter { it.favoriteTouched }
        if (favoriteBackups.isEmpty()) {
            applyUndoSnapshotRestore(snapshot, triggeredByShake)
            return
        }

        val photos = repository.getPhotosByIds(favoriteBackups.map { it.photoId })
        val backupById = favoriteBackups.associateBy { it.photoId }
        val favoriteBatches = photos
            .mapNotNull { photo ->
                val backup = backupById[photo.id] ?: return@mapNotNull null
                photo to backup.previousFavorite
            }
            .groupBy({ it.second }, { it.first })
            .map { (favorite, targets) -> FavoriteConsentUnit(targets, favorite) }
        applyUndoFavoriteBatchesThen(favoriteBatches, 0) {
            applyUndoSnapshotRestore(snapshot, triggeredByShake)
        }
    }

    private suspend fun applyUndoFavoriteBatchesThen(
        batches: List<FavoriteConsentUnit>,
        index: Int,
        onComplete: suspend () -> Unit
    ) {
        if (index >= batches.size) {
            onComplete()
            return
        }
        val batch = batches[index]
        writeFavoritesWithOptionalConsent(
            photos = batch.photos,
            newFavorite = batch.favorite,
            onApplied = {
                applyUndoFavoriteBatchesThen(batches, index + 1, onComplete)
            },
            onRejected = {
                showBanner("未获得系统授权，撤销未执行")
            }
        )
    }

    private suspend fun applyUndoSnapshotRestore(snapshot: UndoSnapshot, triggeredByShake: Boolean) {
        val specs = snapshot.photoStates.map { backup ->
            val targetStatus = runCatching { PhotoStatus.valueOf(backup.previousStatus) }
                .getOrDefault(PhotoStatus.UNREVIEWED)
            PhotoRestoreSpec(
                photoId = backup.photoId,
                status = targetStatus.name,
                trashedAtMillis = if (targetStatus == PhotoStatus.TRASHED) System.currentTimeMillis() else null,
                isFavorite = backup.previousFavorite,
                favoritedAtMillis = backup.previousFavoritedAtMillis,
                bucketName = backup.previousBucketName,
                year = backup.year,
                month = backup.month,
                restoreLocation = backup.restoreLocation,
                locationName = backup.previousLocationName,
                latitude = backup.previousLatitude,
                longitude = backup.previousLongitude,
                gpsScanned = backup.previousGpsScanned
            )
        }
        val cleanerRollback = snapshot.cleanerSessionId?.takeIf { it.isNotEmpty() }?.let { sessionId ->
            snapshot.cardKey?.let { cardKey ->
                val photosBeforeRestore = repository.getPhotosByIds(snapshot.photoStates.map { it.photoId })
                val keptDelta = photosBeforeRestore.count { it.photoStatus == PhotoStatus.KEPT }
                val favoritedDelta = photosBeforeRestore.count { it.photoStatus == PhotoStatus.KEPT && it.isFavorite }
                val trashedPhotos = photosBeforeRestore.filter { it.photoStatus == PhotoStatus.TRASHED }
                CleanerUndoRollback(
                    sessionId = sessionId,
                    cardKey = cardKey,
                    keptDelta = keptDelta,
                    favoritedDelta = favoritedDelta,
                    trashedDelta = trashedPhotos.size,
                    trashedBytesDelta = trashedPhotos.sumOf { it.fileSizeBytes },
                    trashedPhotoIds = trashedPhotos.mapTo(HashSet()) { it.id }
                )
            }
        }
        val affectedMonths = snapshot.photoStates.map { it.year to it.month }.toSet()
        repository.restorePhotoStatesBatch(specs, affectedMonths)
        if (cleanerRollback != null) {
            enqueueCleanerSessionMutation {
                database.flipYearDao().rollbackCleanupSessionDecision(
                    sessionId = cleanerRollback.sessionId,
                    cardKey = cleanerRollback.cardKey,
                    keptDelta = cleanerRollback.keptDelta,
                    favoritedDelta = cleanerRollback.favoritedDelta,
                    trashedDelta = cleanerRollback.trashedDelta,
                    trashedBytesDelta = cleanerRollback.trashedBytesDelta,
                    trashedPhotoIds = cleanerRollback.trashedPhotoIds,
                    updatedAtMillis = System.currentTimeMillis()
                )
            }.await()
            cleanerSessionUndoNoticeSerial += 1L
            cleanerSessionUndoNotice.value = CleanerSessionUndoNotice(
                sessionId = cleanerRollback.sessionId,
                cardKey = cleanerRollback.cardKey,
                requestId = cleanerSessionUndoNoticeSerial
            )
        }
        val msg = if (triggeredByShake) {
            "已摇动撤销 · ${snapshot.description}"
        } else {
            snapshot.description
        }
        showSnackbar(msg)
    }

    fun restoreFromVault(photo: PhotoItemEntity) {
        if (!canActOnMedia(listOf(photo))) return
        val snapshot = UndoSnapshot(
            photoStates = listOf(
                PhotoStateBackup(
                    photoId = photo.id,
                    year = photo.year,
                    month = photo.month,
                    previousStatus = PhotoStatus.TRASHED.name,
                    previousFavorite = photo.isFavorite,
                    previousFavoritedAtMillis = photo.favoritedAtMillis,
                    previousBucketName = photo.bucketName
                )
            ),
            description = "已撤回还原，放回回收站",
            actionLabel = "撤销：还原 1 项"
        )
        viewModelScope.launch {
            pushUndo(snapshot)
            repository.restorePhoto(photo)
            showSnackbar(
                text = "已放回 ${photo.year}年${photo.month}月 影集",
                undoSnapshot = snapshot
            )
        }
    }

    fun restoreAllFromVault(targets: List<PhotoItemEntity> = uiState.value.trashedPhotos) {
        if (targets.isEmpty() || !canActOnMedia(targets)) return
        val snapshot = UndoSnapshot(
            photoStates = targets.map { photo ->
                PhotoStateBackup(
                    photoId = photo.id,
                    year = photo.year,
                    month = photo.month,
                    previousStatus = PhotoStatus.TRASHED.name,
                    previousFavorite = photo.isFavorite,
                    previousFavoritedAtMillis = photo.favoritedAtMillis,
                    previousBucketName = photo.bucketName
                )
            },
            description = "已撤回全部还原 (${targets.size} 项)",
            actionLabel = "撤销：全部还原 ${targets.size} 项"
        )
        viewModelScope.launch {
            pushUndo(snapshot)
            repository.restoreAllTrashed(targets)
            showSnackbar(
                text = "已还原 ${targets.size} 项媒体",
                undoSnapshot = snapshot
            )
        }
    }

    fun notifyVaultPurgeBlocked(message: String) {
        showSnackbar(message, durationMs = 4500L)
    }

    fun buildSystemTrashIntentForVault(targets: List<PhotoItemEntity> = uiState.value.trashedPhotos): PendingIntent? {
        if (!canActOnMedia(targets)) return null
        return repository.buildSystemTrashIntent(targets)
    }

    fun finalizePurgeTrashed(targets: List<PhotoItemEntity> = uiState.value.trashedPhotos) {
        finalizePurgeByIds(targets.map { it.id })
    }

    fun finalizePurgeByIds(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                val outcome = repository.confirmSystemTrash(ids)
                if (outcome.confirmedIds.isNotEmpty()) {
                    undoStack.value = emptyList()
                    cleanerSessionUndoStack.value = emptyList()
                    vaultSessionFilterIds.value = vaultSessionFilterIds.value
                        ?.minus(outcome.confirmedIds)?.takeIf { it.isNotEmpty() }
                }
                val mb = outcome.pendingBytes / (1024.0 * 1024.0)
                val message = if (outcome.unconfirmedCount > 0) {
                    "已确认处理 ${outcome.confirmedIds.size} 项；${outcome.unconfirmedCount} 项尚未获系统状态确认，已保留记录"
                } else {
                    String.format("已确认处理 %d 项（待系统释放 %.1f MB），示例媒体不计入空间", outcome.confirmedIds.size, mb)
                }
                showSnackbar(message, durationMs = 4500L)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                android.util.Log.w("FlipYearViewModel", "system trash confirmation failed", e)
                showSnackbar("无法确认系统回收站状态，请重扫相册检查；未确认记录将保留", durationMs = 4500L)
            }
        }
    }

    /**
     * Stage 1.1: Real deletion path on Android 9 & 10 (SDK < 30).
     * Deletes each item via ContentResolver, triggers API 29 RecoverableSecurityException consent
     * when required, accumulates ONLY actually deleted bytes, and leaves failed items in the Vault.
     */
    fun purgeLegacyPhotos(
        targets: List<PhotoItemEntity>,
        onNeedRecoverableConsent: (IntentSender) -> Unit
    ) {
        if (targets.isEmpty()) return
        pendingLegacyRetryPhotos = emptyList()
        accumulatedLegacyFreedBytes = 0L
        accumulatedLegacyDeletedCount = 0
        runLegacyPurgeBatch(targets, onNeedRecoverableConsent)
    }

    fun continuePendingLegacyPurge(
        granted: Boolean,
        onNeedRecoverableConsent: (IntentSender) -> Unit
    ) {
        val retryList = pendingLegacyRetryPhotos
        pendingLegacyRetryPhotos = emptyList()
        if (retryList.isEmpty()) return
        if (granted) {
            runLegacyPurgeBatch(retryList, onNeedRecoverableConsent)
        } else {
            val failedCount = retryList.size
            val msg = if (accumulatedLegacyDeletedCount > 0) {
                val mb = accumulatedLegacyFreedBytes / (1024.0 * 1024.0)
                String.format(
                    "已永久删除 %d 项（释放 %.1f MB）；%d 项未获系统授权，保留在回收站",
                    accumulatedLegacyDeletedCount,
                    mb,
                    failedCount
                )
            } else {
                "未获得系统删除授权，$failedCount 项保留在回收站"
            }
            accumulatedLegacyFreedBytes = 0L
            accumulatedLegacyDeletedCount = 0
            showSnackbar(msg, durationMs = 4500L)
        }
    }

    private fun runLegacyPurgeBatch(
        targets: List<PhotoItemEntity>,
        onNeedRecoverableConsent: (IntentSender) -> Unit
    ) {
        if (!canActOnMedia(targets)) return
        viewModelScope.launch {
            val result = repository.purgeLegacyDevicePhotos(targets)
            accumulatedLegacyFreedBytes += result.freedBytes
            accumulatedLegacyDeletedCount += result.deletedPhotos.size
            if (result.deletedPhotos.isNotEmpty()) {
                val deletedIds = result.deletedPhotos.map { it.id }.toSet()
                vaultSessionFilterIds.value = vaultSessionFilterIds.value?.minus(deletedIds)?.takeIf { it.isNotEmpty() }
                undoStack.value = emptyList()
                cleanerSessionUndoStack.value = emptyList()
            }

            val consentSender = result.recoverableIntentSender
            if (consentSender != null && result.remainingUnprocessedPhotos.isNotEmpty()) {
                pendingLegacyRetryPhotos = result.remainingUnprocessedPhotos
                onNeedRecoverableConsent(consentSender)
                return@launch
            }

            val totalFreed = accumulatedLegacyFreedBytes
            val totalDeleted = accumulatedLegacyDeletedCount
            accumulatedLegacyFreedBytes = 0L
            accumulatedLegacyDeletedCount = 0

            val mb = totalFreed / (1024.0 * 1024.0)
            val failedCount = result.failedPhotos.size
            val summary = when {
                failedCount == 0 && totalDeleted > 0 ->
                    String.format("已永久删除 %d 项，实际释放 %.1f MB 空间", totalDeleted, mb)
                totalDeleted > 0 && failedCount > 0 -> {
                    val reason = result.failureReason ?: "权限不足"
                    String.format(
                        "已删除 %d 项（释放 %.1f MB）；%d 项删除失败保留在回收站（%s）",
                        totalDeleted,
                        mb,
                        failedCount,
                        reason
                    )
                }
                failedCount > 0 -> {
                    val reason = result.failureReason ?: "系统拒绝删除"
                    "未能删除所选 $failedCount 项（$reason），已保留在回收站"
                }
                else -> "回收站暂无可清理项目"
            }
            showSnackbar(summary, durationMs = 4500L)
        }
    }

    fun dismissBanner() {
        snackbarDismissJob?.cancel()
        snackbarMessage.value = null
    }

    private fun bindUndoSnapshotToCleanerSession(snapshot: UndoSnapshot): UndoSnapshot {
        if (snapshot.cardKey == null || snapshot.cleanerSessionId != null) return snapshot
        val sessionId = currentCleanerSessionId.value
        return if (sessionId == null) snapshot else snapshot.copy(cleanerSessionId = sessionId)
    }

    fun bindCleanerSession(sessionId: String) {
        currentCleanerSessionId.value = sessionId
    }

    fun unbindCleanerSession(sessionId: String) {
        if (currentCleanerSessionId.value == sessionId) currentCleanerSessionId.value = null
    }

    private fun pushUndo(snapshot: UndoSnapshot, inCleanerSession: Boolean = false) {
        val boundSnapshot = if (inCleanerSession) bindUndoSnapshotToCleanerSession(snapshot) else snapshot
        undoStack.value = (undoStack.value + boundSnapshot).takeLast(25)
        if (inCleanerSession) {
            cleanerSessionUndoStack.value = (cleanerSessionUndoStack.value + boundSnapshot).takeLast(25)
        }
    }

    private fun triggerMonthStamped(year: Int, month: Int) {
        recentlyStampedMonthKey.value = PhotoRepository.yearMonthKey(year, month)
    }

    private fun showBanner(message: String) {
        showSnackbar(text = message)
    }

    private fun showSnackbar(
        text: String,
        undoSnapshot: UndoSnapshot? = null,
        durationMs: Long = if (undoSnapshot != null) 4500L else 2800L
    ) {
        val boundUndoSnapshot = undoSnapshot?.let(::bindUndoSnapshotToCleanerSession)
        val msg = SnackbarMessage(
            text = text,
            undoLabel = boundUndoSnapshot?.actionLabel,
            undoSnapshot = boundUndoSnapshot,
            durationMs = durationMs
        )
        snackbarMessage.value = msg
        snackbarDismissJob?.cancel()
        snackbarDismissJob = viewModelScope.launch {
            delay(msg.durationMs)
            if (snackbarMessage.value?.id == msg.id) {
                snackbarMessage.value = null
            }
        }
    }
}

private const val PRECOMPUTED_LARGE_PHOTO_THRESHOLD_BYTES = 3_000_000L
private const val FAVORITE_CONSENT_CHUNK_SIZE = 1_000
private const val KEY_SYSTEM_FAVORITE_MIGRATION_DONE = "system_favorite_migration_done_v1"

/**
 * Single-pass background indexing of Gallery metadata & monthly timeline clusters.
 * Runs off the main thread inside `derivedLibraryFlow` on `Dispatchers.Default` so
 * tapping the Gallery tab mounts in O(1) even on 10,000+ item libraries.
 */
internal fun buildPrecomputedGalleryIndex(
    entries: List<GalleryEntry>,
    monthStamps: Map<String, MonthStampEntity>
): PrecomputedGalleryIndex {
    if (entries.isEmpty()) {
        return PrecomputedGalleryIndex(sourceEntries = entries)
    }
    val albumCounts = HashMap<String, Int>(24)
    val bursts = ArrayList<GalleryEntry.Burst>()
    val treasured = filterTreasuredGalleryEntries(entries)
    val largePhotos = ArrayList<GalleryEntry>()
    val missingLocation = ArrayList<GalleryEntry>()

    for (entry in entries) {
        when (entry) {
            is GalleryEntry.Single -> {
                val photo = entry.photo
                val album = photo.bucketName?.trim()
                if (!album.isNullOrEmpty()) {
                    albumCounts[album] = (albumCounts[album] ?: 0) + 1
                }
                if (!photo.isVideo && photo.fileSizeBytes >= PRECOMPUTED_LARGE_PHOTO_THRESHOLD_BYTES) {
                    largePhotos.add(entry)
                }
                if (photo.locationName.isNullOrBlank() || photo.latitude == null || photo.longitude == null) {
                    missingLocation.add(entry)
                }
            }
            is GalleryEntry.Burst -> {
                bursts.add(entry)
                var hasLarge = false
                var hasMissingLoc = false
                for (photo in entry.photos) {
                    val album = photo.bucketName?.trim()
                    if (!album.isNullOrEmpty()) {
                        albumCounts[album] = (albumCounts[album] ?: 0) + 1
                    }
                    if (!hasLarge && !photo.isVideo && photo.fileSizeBytes >= PRECOMPUTED_LARGE_PHOTO_THRESHOLD_BYTES) {
                        hasLarge = true
                    }
                    if (!hasMissingLoc && (photo.locationName.isNullOrBlank() || photo.latitude == null || photo.longitude == null)) {
                        hasMissingLoc = true
                    }
                }
                if (hasLarge) largePhotos.add(entry)
                if (hasMissingLoc) missingLocation.add(entry)
            }
        }
    }

    val existingAlbums = albumCounts.entries
        .sortedByDescending { it.value }
        .map { it.key }
    val keywordTags = extractDescriptiveKeywordTags(entries)
    val defaultClusterLayout = buildTimelineClusterLayout(entries, monthStamps)

    return PrecomputedGalleryIndex(
        sourceEntries = entries,
        existingAlbums = existingAlbums,
        burstEntries = bursts,
        treasuredEntries = treasured,
        largePhotoEntries = largePhotos,
        missingLocationEntries = missingLocation,
        extractedKeywordTags = keywordTags,
        defaultClusterLayout = defaultClusterLayout
    )
}
