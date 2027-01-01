package com.example.ui

import com.example.R
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.content.IntentSender
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BatchMediaEditor
import com.example.data.CleanupSessionActionEntity
import com.example.data.CleanupSessionEntity
import com.example.data.CleanupStatsEntity
import com.example.data.CompressionPreset
import com.example.data.FlipYearDatabase
import com.example.data.LocalMediaScanner
import com.example.data.LibraryPreferenceKeys
import com.example.data.LibraryPrivacyPreferences
import com.example.data.PrivacyIndexSnapshot
import com.example.data.MediaCollection
import com.example.data.MediaScanAccess
import com.example.data.MediaScanAccessException
import com.example.data.MediaScanQueryException
import com.example.data.LocationBatchUpdate
import com.example.data.MediaAccessSnapshot
import com.example.data.MediaAccessLevel
import com.example.data.MonthStampEntity
import com.example.data.PhotoEmbeddingEntity
import com.example.data.PhotoItemEntity
import com.example.data.PhotoRepository
import com.example.data.PhotoRestoreSpec
import com.example.data.PhotoStatus
import com.example.data.PhotoVisualFingerprintEntity
import com.example.data.SimilarityEdgeEntity
import com.example.data.SimilarityEngineSource
import com.example.data.SimilarityGroupEntity
import com.example.data.SimilaritySensitivity
import com.example.data.RecommendationFeedbackAction
import com.example.data.MediaVisibility
import com.example.data.TodayImpressionEntity
import com.example.data.ResolvedGeoLocation
import com.example.data.SameDayLocationMatch
import com.example.data.ocrSourceSignature
import com.example.data.SystemFavoriteWriteStatus
import com.example.data.CollageBackdropStyle
import com.example.data.CollageExportResult
import com.example.data.CollageSlotTransform
import com.example.data.YearbookCollageExporter
import com.example.data.YearbookCoverConfigEntity
import com.example.data.YearbookCoverMode
import com.example.data.isSafelyCompressibleImage
import com.example.data.isSafelyCompressibleVideo
import com.example.data.privatevault.PrivateVaultRestoreOutcome
import com.example.data.privatevault.PrivateVaultSecureOutcome
import androidx.biometric.BiometricManager
import android.app.KeyguardManager
import com.example.data.smarttag.SmartTagAnalyzer
import com.example.data.smarttag.SmartTaggingPipeline
import com.example.data.smarttag.SmartTagHeuristics
import com.example.data.smarttag.ClipEmbedder
import com.example.data.smarttag.VisualFingerprintExtractor
import com.example.data.textindex.MlKitPhotoTextRecognizer
import com.example.data.textindex.OCR_ERROR_BATCH_WRITE_FAILED
import com.example.data.textindex.OCR_ERROR_DECODE_FAILED
import com.example.data.textindex.OCR_DECODE_TARGET_MAX_DIM
import com.example.data.textindex.OCR_ERROR_RECOGNIZER_UNAVAILABLE
import com.example.data.textindex.PhotoTextIndexingPipeline
import com.example.data.textindex.SharedPreferencesPhotoTextFailureStore
import com.example.data.textindex.PhotoTextSearchProcessor
import com.example.ui.components.resolveSampleDrawable
import com.example.ui.components.formatStorageSize
import com.example.work.LibraryIndexingWorker
import com.example.widget.DecoMemoryWidgetProvider
import com.example.ui.components.CollageTemplate
import com.example.ui.components.buildTimelineClusterLayout
import com.example.ui.domain.LibraryDerivationEngine
import com.example.ui.domain.SimilarPhotoGroupingEngine
import com.example.ui.domain.SimilarityPhotoInput
import com.example.ui.domain.SimilarityPhase
import com.example.ui.domain.SmartLocationInferenceEngine
import com.example.ui.domain.SmartLocationInferenceResult
import com.example.ui.theme.ThemePreferences
import com.example.ui.theme.TimelineSortOrder
import com.example.ui.theme.YearbookCoverStyle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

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
internal const val OCR_TEXT_DIRECT_MATCH_SCORE = 1f
// Cleaner queue validation: photos per parallel validation shard. Small enough that
// a year-scale queue spreads across many IO workers, large enough to batch the DB read.
internal const val CLEANER_VALIDATION_CHUNK_SIZE = 64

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

    suspend fun scoreRange(start: Int, end: Int): List<ScoredSemanticCandidate> {
        val context = kotlinx.coroutines.currentCoroutineContext()
        val out = ArrayList<ScoredSemanticCandidate>(end - start)
        val v = FloatArray(com.example.data.smarttag.ClipEmbedder.EMBEDDING_DIM)
        for (index in start until end) {
            context.ensureActive()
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
        cleanupStreakPrefs = application.getSharedPreferences(LibraryPreferenceKeys.CLEANUP_PROGRESS_PREFS, android.content.Context.MODE_PRIVATE)
    )

    val recoveryOperations = database.flipYearDao().observeRecoveryOperations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    suspend fun loadTodayImpressions(todayEpochDay: Long): List<TodayImpressionEntity> =
        repository.loadTodayImpressions(todayEpochDay)

    fun recordTodayImpressions(line: TodayLine, ids: List<Long>, epochDay: Long) {
        if (ids.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.recordTodayImpressions(line.name, ids, epochDay)
            if (line == TodayLine.NEAR) {
                DecoMemoryWidgetProvider.requestRefresh(getApplication<Application>())
            }
        }
    }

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
    private var cleanerBindingGeneration = 0L
    private val mediaFilter = MutableStateFlow(MediaFilter.ALL)
    private val themePreferences = ThemePreferences(application)
    private val privacyPreferences = LibraryPrivacyPreferences(application)
    private val timelineSortOrder = MutableStateFlow(
        themePreferences.userPreferences.value.timelineSortOrder
    )
    private val defaultYearbookCoverStyle = MutableStateFlow(
        themePreferences.userPreferences.value.yearbookCoverStyle
    )
    private val access = MutableStateFlow(MediaAccessSnapshot())
    val mediaAccessSnapshot: StateFlow<MediaAccessSnapshot> = access
    private val mediaAccessLevel = MutableStateFlow(repository.checkMediaAccess())
    private val scanAccess = MediaScanAccess(mediaAccessLevel.value)
    private var scanJob: Job? = null
    private var scanRunId = 0L
    private val hasMediaLocationPermission = MutableStateFlow(repository.hasMediaLocationAccess())
    private val isScanningDevice = MutableStateFlow(false)
    private val scanErrorState = MutableStateFlow<ScanErrorState?>(null)
    private val backgroundWorkFailures = MutableStateFlow<Map<BackgroundWorkKind, BackgroundWorkFailure>>(emptyMap())
    private val isRetryingBackgroundWork = MutableStateFlow(false)
    private var backgroundRetryJob: Job? = null
    private val gpsIndexProgress = MutableStateFlow(GpsIndexProgress())
    private val smartTagProgress = MutableStateFlow(SmartTagIndexProgress())
    private val similarityPrefs = application.getSharedPreferences("swipepp_similarity_prefs", Context.MODE_PRIVATE)
    private val batchTaskProgress = MutableStateFlow(BatchTaskProgress())
    private val similarityIndexProgress = MutableStateFlow(
        BatchTaskProgress(
            sensitivity = SimilaritySensitivity.fromStorageKey(
                similarityPrefs.getString("sensitivity", SimilaritySensitivity.BALANCED.storageKey)
            )
        )
    )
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
    /**
     * Background ML content tagging (ML Kit object/scene labels + on-device MobileCLIP
     * zero-shot categories). Idempotent: only rows behind the current taxonomy version
     * are processed, so repeated calls after incremental syncs are cheap.
     */
    private var smartTagJob: Job? = null
    private var textModelPrefetchJob: Job? = null
    private var photoTextJob: Job? = null
    @Volatile private var photoTextRerunRequested = false
    private var similarityIndexJob: Job? = null
    private var similarityRunId = 0L
    @Volatile private var smartTagRerunRequested = false
    private var smartTagFailureRetryRequested = false
    private val smartTagAnalyzerLazy = lazy { SmartTagAnalyzer(application) }
    private val smartTagAnalyzer by smartTagAnalyzerLazy
    private val smartTagPipeline by lazy {
        SmartTaggingPipeline(
            dao = database.flipYearDao(),
            analyzer = smartTagAnalyzer,
            drawableResolver = { name -> resolveSampleDrawable(name).takeIf { it != 0 } }
        )
    }
    private val photoTextRecognizerLazy = lazy { MlKitPhotoTextRecognizer() }
    private val photoTextRecognizer by photoTextRecognizerLazy
    private val photoTextFailureStore by lazy { SharedPreferencesPhotoTextFailureStore(application) }
    private val photoTextPipeline by lazy {
        PhotoTextIndexingPipeline(
            dao = database.flipYearDao(),
            decodeBitmap = { photo ->
                smartTagAnalyzer.decodeBitmapFor(
                    photo,
                    drawableResolver = { name -> resolveSampleDrawable(name).takeIf { it != 0 } },
                    targetMaxDim = OCR_DECODE_TARGET_MAX_DIM
                )
            },
            recognizeText = { bitmap -> photoTextRecognizer.recognize(bitmap) },
            failureStore = photoTextFailureStore,
            probeRecognizer = {
                val probeBitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                try {
                    photoTextRecognizer.recognize(probeBitmap) != null
                } finally {
                    probeBitmap.recycle()
                }
            }
        )
    }
    private var smartTagIndexedOnce = false
    private var interruptedCompressionNoticeShown = false

    private var smartTagWarmupDone = false
    private val semanticIndex = SemanticSearchIndex(
        countEligible = database.flipYearDao()::countSemanticEligibleMedia,
        countPending = database.flipYearDao()::countPhotosPendingSmartTagging,
        loadPage = database.flipYearDao()::getVisibleEmbeddingsPage,
        loadNeutralBaseline = { smartTagAnalyzer.neutralConceptBaseline() }
    )
    val semanticIndexScope = semanticIndex.scope
    val semanticIndexRowsRevision = semanticIndex.rowsRevision
    private var smartTagRunGeneration = 0L

    private var snackbarDismissJob: Job? = null
    private val systemSyncPrefs = application.getSharedPreferences(LibraryPreferenceKeys.SYSTEM_SYNC_PREFS, Context.MODE_PRIVATE)
    private val pendingFavoriteConsentFlow = MutableStateFlow<PendingFavoriteConsent?>(null)
    val pendingFavoriteConsent: StateFlow<PendingFavoriteConsent?> = pendingFavoriteConsentFlow
    private val pendingPrivateVaultConsentFlow = MutableStateFlow<PendingPrivateVaultConsent?>(null)
    val pendingPrivateVaultConsent: StateFlow<PendingPrivateVaultConsent?> = pendingPrivateVaultConsentFlow
    val privateVaultPhotos = repository.privateVaultPhotos
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private var favoriteMigrationPromptedThisSession = false

    data class PendingPrivateVaultConsent(
        val photoId: Long,
        val pendingIntent: PendingIntent
    )

    private var pendingBatchWriteTask: PendingBatchWriteTask? = null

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
        val failed: Int = 0,
        val lastError: String? = null
    )

    private data class BatchTaskProgress(
        val message: String? = null,
        val processed: Int = 0,
        val total: Int = 0,
        val runId: Long = 0,
        val completed: Boolean = false,
        val sensitivity: SimilaritySensitivity = SimilaritySensitivity.BALANCED,
        val engineSource: SimilarityEngineSource = SimilarityEngineSource.FINGERPRINT_ONLY
    )

    private data class RecoveryMeta(
        val access: MediaAccessLevel,
        val hasLocationPerm: Boolean,
        val scanError: ScanErrorState?,
        val backgroundFailures: Map<BackgroundWorkKind, BackgroundWorkFailure>,
        val isRetryingBackgroundWork: Boolean
    )

    private data class UiMeta(
        val undoDepth: Int,
        val cleanerSessionUndoDepth: Int,
        val access: MediaAccessLevel,
        val hasLocationPerm: Boolean,
        val scanError: ScanErrorState?,
        val backgroundFailures: Map<BackgroundWorkKind, BackgroundWorkFailure>,
        val isRetryingBackgroundWork: Boolean,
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
        val epoch: Long,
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
        combine(mediaAccessLevel, hasMediaLocationPermission, scanErrorState, backgroundWorkFailures, isRetryingBackgroundWork) { access, location, scanError, failures, retrying ->
            RecoveryMeta(access, location, scanError, failures, retrying)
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
            isRetryingBackgroundWork = recoveryMeta.isRetryingBackgroundWork,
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
    @OptIn(ExperimentalCoroutinesApi::class)
    private val derivedLibraryFlow = access.flatMapLatest { scope -> libraryForScope(scope) }

    private fun libraryForScope(scope: MediaAccessSnapshot) = combine(
        repository.allActivePhotos,
        repository.trashedPhotos,
        combine(repository.monthStamps, repository.yearbookCovers) { stamps, covers -> stamps to covers },
        repository.cleanupStats,
        combine(mediaFilter, timelineSortOrder, defaultYearbookCoverStyle) { filter, order, coverStyle ->
            Triple(filter, order, coverStyle)
        }
    ) { activePhotos, allTrashed, stampsAndCovers, stats, filterOrderStyle ->
        val trashed = allTrashed.filter(scope::allows)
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
                if (scope.allows(p)) {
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
        val stagedByMonth = trashed.filterNot { it.isSample }.groupingBy { it.year to it.month }
            .fold(0L) { bytes, item -> bytes + item.fileSizeBytes }
        for (s in stamps) {
            stampMap[s.yearMonthKey] = s.copy(freedBytes = stagedByMonth[s.year to s.month] ?: 0L)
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
            if (!t.isSample) pendingBytes += t.fileSizeBytes
        }

        DerivedLibraryData(
            epoch = scope.epoch,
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
        repository.similarityGroups,
        repository.similarityEdges
    ) { data, meta, recommendationFeedback, similarityGroups, similarityEdges ->
        FlipYearUiState(
            accessEpoch = data.epoch,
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
            similarityEdges = similarityEdges,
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
            smartTagAttemptedCount = meta.smartTagProgress.processed,
            smartTagRunTotalCount = meta.smartTagProgress.total,
            smartTagFailedCount = meta.smartTagProgress.failed,
            smartTagLastError = meta.smartTagProgress.lastError,
            backgroundWorkFailures = meta.backgroundFailures,
            isRetryingBackgroundWork = meta.isRetryingBackgroundWork,
            isIndexingSimilarity = meta.similarityProgress.message != null,
            similarityIndexMessage = meta.similarityProgress.message,
            similarityIndexProcessed = meta.similarityProgress.processed,
            similarityIndexTotal = meta.similarityProgress.total,
            similarityScanCompleted = meta.similarityProgress.completed,
            similaritySensitivity = meta.similarityProgress.sensitivity,
            similarityEngineSource = similarityGroups.firstOrNull()?.engineSourceKind ?: meta.similarityProgress.engineSource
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
        object : androidx.room.InvalidationTracker.Observer(arrayOf("photos", "photo_embeddings", "photo_text_index")) {
            override fun onInvalidated(tables: Set<String>) {
                semanticIndex.onRowsChanged()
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
        // Any write to photos/photo_embeddings invalidates the bounded semantic cache.
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            database.invalidationTracker.addObserver(semanticInvalidationObserver)
        }
        startSmartTagBackfill()
        startMediaProbeBackfill()
        startPhotoTextBackfill()
        refreshPermissionAndScan(silent = true)

        // Only recorded decisions finish a queue. Filtered or inaccessible cards retain their ordinal.
        viewModelScope.launch {
            activeCleanerSessionFlow.collect { session ->
                if (session != null && session.cards.isNotEmpty() && session.cards.all { it.processed }) {
                    database.flipYearDao().completeCleanupSession(session.sessionId, System.currentTimeMillis())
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
        if (photoTextRecognizerLazy.isInitialized()) {
            photoTextRecognizer.close()
        }
        super.onCleared()
    }

    private suspend fun validateSelection(photos: List<PhotoItemEntity>): Boolean {
        val scope = access.value
        val valid = photos.all(scope::allows) && repository.selectionStillAvailable(photos) &&
            scope.epoch == access.value.epoch
        if (!valid) showBanner(getApplication<Application>().getString(R.string.media_selection_changed))
        return valid
    }

    suspend fun validateCleanerQueue(queue: List<CleanupCardItem>, perPhoto: Boolean = false): Boolean {
        if (queue.isEmpty()) return false
        // 逐卡校验会让每张卡各做一轮「数据库读取 + MediaStore IPC 查询」，
        // 年度队列上千张卡时是数千次串行 IPC，点击后长时间无响应。
        // 改为收集全部照片后分片并行批量校验，语义不变（任一照片失效即整体失败）。
        val queuePhotos = ArrayList<PhotoItemEntity>(queue.size)
        val burstGroupIds = LinkedHashSet<String>()
        for (item in queue) {
            when (item) {
                is CleanupCardItem.SinglePhoto -> {
                    queuePhotos.add(item.photo)
                    if (perPhoto) item.photo.burstGroupId?.let(burstGroupIds::add)
                }
                is CleanupCardItem.BurstStack -> {
                    queuePhotos.addAll(item.photos)
                    burstGroupIds.add(item.groupId)
                }
            }
        }
        return coroutineScope {
            val memberPhotos = burstGroupIds.map { groupId ->
                async(Dispatchers.IO) { repository.getBurstMembers(groupId) }
            }.awaitAll().flatten()
            val allPhotos = (queuePhotos + memberPhotos).distinctBy { it.id }
            allPhotos.chunked(CLEANER_VALIDATION_CHUNK_SIZE).map { chunk ->
                async(Dispatchers.IO) { validateSelection(chunk) }
            }.awaitAll().all { it }
        }
    }

    private suspend fun validateBurstSelection(stack: CleanupCardItem.BurstStack): Boolean {
        val members = repository.getBurstMembers(stack.groupId)
        return validateSelection(members) && validateSelection(stack.photos)
    }

    private fun rejectCleanerDecision(cardKey: String?) {
        if (cardKey != null) cleanerMutationRejection.value = CleanerMutationRejection(cardKey, ++cleanerMutationRejectionSerial)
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
        if (backgroundRetryJob?.isActive == true) return
        backgroundRetryJob = viewModelScope.launch {
            isRetryingBackgroundWork.value = true
            try {
                startFullGpsBackfill()
                retryFailedSmartTags()
                startMediaProbeBackfill()
                startPhotoTextBackfill()
                listOfNotNull(gpsBackfillJob, smartTagJob, mediaProbeJob, photoTextJob).forEach { it.join() }
            } finally {
                isRetryingBackgroundWork.value = false
            }
        }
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
        scanAccess.refresh(level, recheckPartialSelection = true)
        if (level != MediaAccessLevel.FULL || access.value.level != level || !silent) {
            access.value = access.value.refreshing(level)
            semanticIndex.setAccess(includeDevice = false, refreshingAccess = level != MediaAccessLevel.NONE)
            scanJob?.cancel()
            scanJob = null
            gpsBackfillJob?.cancel()
            gpsBackfillJob = null
            mediaProbeJob?.cancel()
            mediaProbeJob = null
            photoTextJob?.cancel()
            photoTextJob = null
            photoTextRerunRequested = false
            smartTagRunGeneration++
            smartTagJob?.cancel()
            smartTagJob = null
            smartTagProgress.value = SmartTagIndexProgress()
            cancelSimilarityIndex()
            isScanningDevice.value = false
        }
        mediaAccessLevel.value = level
        hasMediaLocationPermission.value = nowLocationAccess
        val newlyGrantedLocation = !prevLocationAccess && nowLocationAccess
        if (level != MediaAccessLevel.NONE) {
            scanDeviceMedia(silent = silent, forceRescanGps = newlyGrantedLocation)
        } else {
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
            // Device media is unavailable, but bundled/sample archive text remains searchable offline.
            startPhotoTextBackfill()
            return
        }
        val request = scanAccess.scope
        val runId = ++scanRunId
        // Persist the backstop before scanning starts so process death during the scan is still recoverable.
        LibraryIndexingWorker.enqueueIndexingBackstop(getApplication())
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
                runCatching { repository.reconcilePrivateVaultOperations() }
                if (level == MediaAccessLevel.NONE) throw MediaScanAccessException()
                val hadDeviceMediaBeforeScan = uiState.value.hasDeviceMedia
                hasMediaLocationPermission.value = repository.hasMediaLocationAccess()
                val systemFavoritesSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                val migrationPending = systemFavoritesSupported && !isSystemFavoriteMigrationComplete()
                val result = repository.syncLocalDeviceMedia(
                    preserveLocalFavorites = migrationPending || !systemFavoritesSupported,
                    isCurrent = { scanAccess.isCurrent(request) }
                )
                if (!scanAccess.isCurrent(request) || repository.checkMediaAccess() != level) throw MediaScanAccessException()
                scanAccess.verify(request, result.visibleKeys)
                access.value = access.value.copy(keys = result.visibleKeys)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    database.flipYearDao().grantedVaultOperations().forEach { repository.reconcileGrantedVaultOperation(it) }
                }
                val partialIds = if (level == MediaAccessLevel.PARTIAL) {
                    database.flipYearDao().getVisibleDeviceGalleryIds().toSet()
                } else null
                if (!semanticIndexScope.value.includeDevice || partialIds != semanticIndexScope.value.partialDeviceIds) {
                    semanticIndex.setAccess(includeDevice = true, refreshingAccess = false, partialDeviceIds = partialIds)
                }
                val trashError = runScanRecoveryStep(ScanErrorKind.TRASH_RECONCILIATION_FAILED)
                if (!scanAccess.isCurrent(request) || repository.checkMediaAccess() != level) throw MediaScanAccessException()
                if (migrationPending && level == MediaAccessLevel.FULL) {
                    migrateLegacyFavoritesIfNeeded(result.favoriteExportCandidates)
                }
                scanErrorState.value = compressionError ?: trashError ?: if (result.totalFound == 0 && level == MediaAccessLevel.PARTIAL) {
                    ScanErrorState(ScanErrorKind.PERMISSION_PARTIAL)
                } else null
                if (!silent) {
                    if (result.totalFound > 0) {
                        showBanner("已扫描本地 ${result.imageCount} 张照片与 ${result.videoCount} 个视频")
                    } else {
                        showBanner("当前设备相册暂无本地照片或视频，可加载示例影集体验")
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
                startPhotoTextBackfill()
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                android.util.Log.w("FlipYearViewModel", "device media scan failed", t)
                val currentLevel = repository.checkMediaAccess()
                if (currentLevel != level || !scanAccess.isCurrent(request)) {
                    scanAccess.invalidate(currentLevel)
                    scanErrorState.value = if (currentLevel == MediaAccessLevel.NONE) {
                        ScanErrorState(ScanErrorKind.PERMISSION_NONE)
                    } else null
                } else {
                    scanErrorState.value = ScanErrorState(classifyScanError(t), t.message)
                    if (!silent) showBanner("本地媒体扫描失败，已保留现有整理数据；请稍后重试")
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
        return systemSyncPrefs.getBoolean(LibraryPreferenceKeys.SYSTEM_FAVORITE_MIGRATION_DONE, false)
    }

    private fun markSystemFavoriteMigrationComplete() {
        systemSyncPrefs.edit().putBoolean(LibraryPreferenceKeys.SYSTEM_FAVORITE_MIGRATION_DONE, true).apply()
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

    fun securePhotoInPrivateVault(photo: PhotoItemEntity) {
        val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        }
        val canUnlock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.from(getApplication()).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            getApplication<Application>().getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
        }
        if (!canUnlock || !repository.hasMediaLocationAccess() || !canActOnMedia(listOf(photo))) {
            showSnackbar(getApplication<Application>().getString(R.string.private_album_secure_failed))
            return
        }
        viewModelScope.launch {
            when (val outcome = repository.securePhotoInPrivateVault(photo)) {
                PrivateVaultSecureOutcome.Secured -> showSnackbar(
                    getApplication<Application>().getString(R.string.private_album_secure_success)
                )
                is PrivateVaultSecureOutcome.NeedsUserConsent -> {
                    pendingPrivateVaultConsentFlow.value = PendingPrivateVaultConsent(photo.id, outcome.pendingIntent)
                }
                is PrivateVaultSecureOutcome.Failed -> showSnackbar(
                    getApplication<Application>().getString(R.string.private_album_secure_failed)
                )
            }
        }
    }

    fun confirmPendingPrivateVaultRemoval(granted: Boolean) {
        val pending = pendingPrivateVaultConsentFlow.value ?: return
        pendingPrivateVaultConsentFlow.value = null
        viewModelScope.launch {
            val secured = if (granted) {
                repository.finalizePrivateVaultSecuring(
                    pending.photoId,
                    sourceDeletionProven = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
                    retrySourceRemoval = true
                )
            } else {
                false
            }
            if (!granted && !secured) {
                repository.cancelPendingPrivateVaultSecuring(pending.photoId)
            }
            showSnackbar(
                getApplication<Application>().getString(
                    if (secured) R.string.private_album_secure_success else R.string.private_album_secure_cancelled
                )
            )
        }
    }

    fun restorePhotoFromPrivateVault(photo: PhotoItemEntity) {
        viewModelScope.launch {
            val success = repository.restorePhotoFromPrivateVault(photo) is PrivateVaultRestoreOutcome.Restored
            showSnackbar(
                getApplication<Application>().getString(
                    if (success) R.string.private_album_restore_success else R.string.private_album_restore_failed
                )
            )
        }
    }

    private suspend fun runFavoriteMutation(
        photos: List<PhotoItemEntity>,
        newFavorite: Boolean,
        snapshot: UndoSnapshot,
        inCleanerSession: Boolean,
        showFeedback: Boolean,
        successText: String,
        deferUndoUntilCallerCompletes: Boolean = false,
        afterFavoriteApplied: suspend () -> Unit = {},
        afterFavoriteRejected: () -> Unit = {},
        applyLocalFavorite: suspend (ids: List<Long>, isFavorite: Boolean, favoritedAtMillis: Long?) -> Unit = { ids, isFavorite, favoritedAtMillis ->
            repository.togglePhotosFavorite(ids, isFavorite, favoritedAtMillis)
        }
    ) {
        fun rejectStale() {
            afterFavoriteRejected()
            if (inCleanerSession) rejectCleanerDecision(snapshot.cardKey)
        }
        if (!validateSelection(photos)) {
            rejectStale()
            return
        }
        val targets = photos.filter { it.isFavorite != newFavorite }
        val operationAtMillis = System.currentTimeMillis()
        if (targets.isEmpty()) {
            if (!deferUndoUntilCallerCompletes) pushUndo(snapshot, inCleanerSession = inCleanerSession)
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
                if (!validateSelection(photos)) {
                    rejectStale()
                    return@writeFavoritesWithOptionalConsent
                }
                try {
                    applyLocalFavorite(
                        targets.map { it.id },
                        newFavorite,
                        if (newFavorite) operationAtMillis else null
                    )
                } catch (cancelled: CancellationException) {
                    rejectStale()
                    throw cancelled
                } catch (error: Exception) {
                    rejectStale()
                    showSnackbar("珍藏操作未完成：${error.localizedMessage ?: "未知错误"}")
                    return@writeFavoritesWithOptionalConsent
                }
                if (!deferUndoUntilCallerCompletes) pushUndo(snapshot, inCleanerSession = inCleanerSession)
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

    private var mediaProbeJob: Job? = null

    fun applySmartTagIndexingEnabled(enabled: Boolean) {
        if (enabled) {
            startSmartTagBackfill()
        } else {
            smartTagJob?.cancel()
            smartTagProgress.value = SmartTagIndexProgress()
            clearBackgroundFailure(BackgroundWorkKind.SMART_TAGS)
        }
    }

    fun applyOcrTextIndexingEnabled(enabled: Boolean) {
        if (enabled) {
            startPhotoTextBackfill()
        } else {
            photoTextJob?.cancel()
            clearBackgroundFailure(BackgroundWorkKind.OCR_TEXT)
        }
    }

    suspend fun loadPrivacyIndexSnapshot(): PrivacyIndexSnapshot = repository.privacyIndexSnapshot()

    fun requestClearSmartTagIndexData(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                clearSmartTagIndexData()
            } finally {
                onComplete()
            }
        }
    }

    private suspend fun clearSmartTagIndexData() {
        smartTagJob?.cancel()
        smartTagJob?.join()
        try {
            repository.clearSmartTagIndexData()
        } catch (ce: CancellationException) {
            throw ce
        } catch (error: Exception) {
            android.util.Log.w("FlipYearViewModel", "clear smart index failed", error)
            showSnackbar(getApplication<Application>().getString(R.string.privacy_index_clear_failed))
            return
        }
        smartTagProgress.value = SmartTagIndexProgress()
        clearBackgroundFailure(BackgroundWorkKind.SMART_TAGS)
        val rebuild = privacyPreferences.isSmartTagIndexingEnabled()
        showSnackbar(
            getApplication<Application>().getString(
                if (rebuild) R.string.privacy_smart_index_cleared_rebuild else R.string.privacy_smart_index_cleared
            )
        )
        if (rebuild) startSmartTagBackfill()
    }

    fun requestClearPhotoTextIndexData(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                clearPhotoTextIndexData()
            } finally {
                onComplete()
            }
        }
    }

    private suspend fun clearPhotoTextIndexData() {
        photoTextJob?.cancel()
        photoTextJob?.join()
        try {
            repository.clearPhotoTextIndexData()
            photoTextFailureStore.clearAll()
        } catch (ce: CancellationException) {
            throw ce
        } catch (error: Exception) {
            android.util.Log.w("FlipYearViewModel", "clear OCR index failed", error)
            showSnackbar(getApplication<Application>().getString(R.string.privacy_index_clear_failed))
            return
        }
        clearBackgroundFailure(BackgroundWorkKind.OCR_TEXT)
        val rebuild = privacyPreferences.isOcrTextIndexingEnabled()
        showSnackbar(
            getApplication<Application>().getString(
                if (rebuild) R.string.privacy_ocr_index_cleared_rebuild else R.string.privacy_ocr_index_cleared
            )
        )
        if (rebuild) startPhotoTextBackfill()
    }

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

    /** Background on-device OCR text indexing. Silent unless items remain genuinely unreadable. */
    fun startPhotoTextBackfill() {
        if (!privacyPreferences.isOcrTextIndexingEnabled()) {
            clearBackgroundFailure(BackgroundWorkKind.OCR_TEXT)
            return
        }
        val existingJob = photoTextJob
        if (existingJob?.isActive == true && !existingJob.isCancelled) {
            photoTextRerunRequested = true
            return
        }
        photoTextJob = viewModelScope.launch {
            var failedCount = 0
            var lastError: String? = null
            try {
                // Let scan/smart-tag warmup settle first; OCR batches remain incremental after that.
                delay(400L)
                do {
                    photoTextRerunRequested = false
                    photoTextPipeline.runPending(
                        includeDevice = semanticIndexScope.value.includeDevice,
                        shouldContinue = privacyPreferences::isOcrTextIndexingEnabled
                    ) { progress ->
                        failedCount = progress.failed
                        lastError = progress.lastError
                    }
                } while (photoTextRerunRequested)
                if (failedCount > 0) {
                    val app = getApplication<Application>()
                    val detail = when (lastError) {
                        OCR_ERROR_RECOGNIZER_UNAVAILABLE -> app.getString(R.string.ocr_text_recognizer_unavailable)
                        OCR_ERROR_DECODE_FAILED -> app.getString(R.string.ocr_text_decode_failed)
                        OCR_ERROR_BATCH_WRITE_FAILED -> app.getString(R.string.ocr_text_batch_write_failed)
                        else -> lastError ?: app.getString(R.string.ocr_text_partial_failed)
                    }
                    recordBackgroundFailure(BackgroundWorkKind.OCR_TEXT, detail, failedCount)
                } else {
                    clearBackgroundFailure(BackgroundWorkKind.OCR_TEXT)
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                android.util.Log.w("FlipYearViewModel", "photo text backfill failed", t)
                recordBackgroundFailure(BackgroundWorkKind.OCR_TEXT, t.message ?: getApplication<Application>().getString(R.string.ocr_text_index_failed))
            }
        }
    }

    fun startSmartTagBackfill() = runSmartTagBackfill(retryFailuresOnly = false)

    fun requestSmartTagIndexingFromSearch() {
        if (!privacyPreferences.isSmartTagIndexingEnabled()) {
            showSnackbar(getApplication<Application>().getString(R.string.privacy_smart_index_disabled_notice))
        } else {
            startSmartTagBackfill()
        }
    }

    fun retryFailedSmartTags() = runSmartTagBackfill(retryFailuresOnly = true)

    private fun runSmartTagBackfill(retryFailuresOnly: Boolean) {
        if (!privacyPreferences.isSmartTagIndexingEnabled()) {
            smartTagProgress.value = SmartTagIndexProgress()
            clearBackgroundFailure(BackgroundWorkKind.SMART_TAGS)
            return
        }
        // Warm the local category table without downloading the on-demand text model.
        if (!smartTagWarmupDone) {
            smartTagWarmupDone = true
            viewModelScope.launch {
                smartTagAnalyzer.neutralConceptBaseline()
            }
        }
        if (smartTagJob?.isActive == true) {
            if (retryFailuresOnly) smartTagFailureRetryRequested = true
            else smartTagRerunRequested = true
            return
        }
        val generation = ++smartTagRunGeneration
        smartTagJob = viewModelScope.launch {
            var retryOnly = retryFailuresOnly
            try {
                while (true) {
                    smartTagRerunRequested = false
                    smartTagFailureRetryRequested = false
                    val processed = smartTagPipeline.runPending(
                        includeDevice = semanticIndexScope.value.includeDevice,
                        retryFailuresOnly = retryOnly,
                        shouldContinue = privacyPreferences::isSmartTagIndexingEnabled
                    ) { progress ->
                        kotlinx.coroutines.withContext(Dispatchers.Main.immediate) {
                            if (generation == smartTagRunGeneration) {
                                smartTagProgress.value = SmartTagIndexProgress(
                                    isIndexing = progress.isRunning,
                                    processed = progress.attempted,
                                    total = progress.total,
                                    failed = progress.failed,
                                    lastError = progress.lastError
                                )
                            }
                        }
                    }
                    val finalProgress = smartTagProgress.value
                    val completed = !retryOnly && processed > 0 &&
                        finalProgress.processed == finalProgress.total &&
                        finalProgress.failed == 0 && finalProgress.lastError == null
                    if (completed && !smartTagIndexedOnce) {
                        showSnackbar(
                            text = getApplication<Application>().getString(R.string.smart_tag_index_complete_notice),
                            visibleOverMedia = false
                        )
                        smartTagIndexedOnce = true
                    }
                    // A full pass also retries pending failures and takes priority over a
                    // queued failure-only pass. Each tap is coalesced while work is active.
                    if (smartTagRerunRequested) retryOnly = false
                    else if (smartTagFailureRetryRequested) retryOnly = true
                    else break
                }
                if (smartTagProgress.value.lastError == null) {
                    clearBackgroundFailure(BackgroundWorkKind.SMART_TAGS)
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                android.util.Log.w("FlipYearViewModel", "smart tag backfill failed", t)
                val message = t.message ?: "智能标签索引失败"
                recordBackgroundFailure(BackgroundWorkKind.SMART_TAGS, message)
                smartTagProgress.value = smartTagProgress.value.copy(lastError = message)
            } finally {
                if (generation == smartTagRunGeneration) {
                    smartTagProgress.value = smartTagProgress.value.copy(isIndexing = false)
                }
            }
        }
    }

    /** Computes semantic matches through the bounded embedding index, then unions direct OCR FTS hits. */
    suspend fun computeSemanticSearchResult(keyword: String, scope: SemanticIndexScope): SemanticSearchResult {
        val textModelInstalled = smartTagAnalyzer.isTextModelInstalled()
        if (!textModelInstalled) {
            // Do not block OCR/direct matches behind a multi-megabyte model download. Fetch it
            // concurrently; GalleryScreen restarts the semantic pass when the model becomes READY.
            if (textModelPrefetchJob?.isActive != true) {
                textModelPrefetchJob = viewModelScope.launch { smartTagAnalyzer.ensureTextModelReady() }
            }
        }
        val semanticResult = try {
            if (textModelInstalled) {
                semanticIndex.search(scope, SmartTagHeuristics.CONTENT_LABEL_VERSION, keyword) { query ->
                    smartTagAnalyzer.encodeText(query, allowDownload = false)
                }
            } else {
                SemanticSearchResult(
                    status = SemanticSearchStatus.EMPTY_NO_MATCH,
                    textModelUnavailable = true
                )
            }
        } catch (t: Exception) {
            if (t is CancellationException) throw t
            android.util.Log.w("FlipYearViewModel", "semantic index lookup failed", t)
            SemanticSearchResult(status = SemanticSearchStatus.INDEX_FAILED)
        }
        val textMatchIds = try {
            database.flipYearDao().searchPhotoTextIdsMatchingAll(
                PhotoTextSearchProcessor.ftsTerms(keyword)
            )
        } catch (t: Exception) {
            if (t is CancellationException) throw t
            android.util.Log.w("FlipYearViewModel", "OCR text lookup failed", t)
            emptyList()
        }
        if (textMatchIds.isEmpty()) return semanticResult
        val merged = semanticResult.matches.toMutableMap()
        for (id in textMatchIds) {
            // OCR evidence is direct textual evidence, not a weak semantic approximation.
            merged[id] = maxOf(merged[id] ?: 0f, OCR_TEXT_DIRECT_MATCH_SCORE)
        }
        return semanticResult.copy(
            status = SemanticSearchStatus.READY,
            matches = merged
        )
    }

    fun onGalleryExit() {
        semanticIndex.invalidate()
        cancelSimilarityIndex()
    }

    fun setSimilaritySensitivity(sensitivity: SimilaritySensitivity, autoRebuild: Boolean = true) {
        similarityPrefs.edit().putString("sensitivity", sensitivity.storageKey).apply()
        similarityIndexProgress.update { it.copy(sensitivity = sensitivity) }
        if (autoRebuild) {
            if (similarityIndexJob?.isActive == true) {
                cancelSimilarityIndex()
            }
            startSimilarityIndexRebuild(sensitivityOverride = sensitivity)
        }
    }

    fun startSimilarityIndexRebuild(sensitivityOverride: SimilaritySensitivity? = null) {
        if (similarityIndexJob?.isActive == true || semanticIndexScope.value.refreshingAccess) return
        val access = semanticIndexScope.value
        val activeSensitivity = sensitivityOverride ?: similarityIndexProgress.value.sensitivity
        val runId = ++similarityRunId
        val previouslyCompleted = similarityIndexProgress.value.completed
        val previousEngine = similarityIndexProgress.value.engineSource
        similarityIndexProgress.value = BatchTaskProgress(
            message = getApplication<Application>().getString(R.string.gallery_similarity_fingerprints),
            runId = runId,
            completed = previouslyCompleted,
            sensitivity = activeSensitivity,
            engineSource = previousEngine
        )
        similarityIndexJob = viewModelScope.launch {
            val dao = database.flipYearDao()
            val appContext = getApplication<Application>()
            var completed = previouslyCompleted
            var detectedEngine = previousEngine
            try {
                // Phase 0: Incrementally extract zero-model perceptual fingerprints for any visible photos missing them
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    val pendingPhotos = ArrayList<PhotoItemEntity>()
                    var afterId = 0L
                    while (true) {
                        ensureActive()
                        val page = dao.getPendingVisualFingerprintPhotosAfter(
                            VisualFingerprintExtractor.FINGERPRINT_VERSION,
                            afterId,
                            256,
                            access.includeDevice
                        )
                        if (page.isEmpty()) break
                        afterId = page.last().id
                        pendingPhotos.addAll(page)
                    }
                    if (pendingPhotos.isNotEmpty()) {
                        val totalPending = pendingPhotos.size
                        val fpLabel = appContext.getString(R.string.gallery_similarity_fingerprints)
                        similarityIndexProgress.update { progress ->
                            if (progress.runId == runId) progress.copy(message = fpLabel, processed = 0, total = totalPending) else progress
                        }
                        val batch = ArrayList<PhotoVisualFingerprintEntity>(32)
                        pendingPhotos.forEachIndexed { index, photo ->
                            ensureActive()
                            VisualFingerprintExtractor.extract(appContext, photo)?.let { batch.add(it) }
                            if (batch.size >= 32 || index == pendingPhotos.lastIndex) {
                                if (batch.isNotEmpty()) {
                                    dao.upsertVisualFingerprints(batch.toList())
                                    batch.clear()
                                }
                                similarityIndexProgress.update { progress ->
                                    if (progress.runId == runId) progress.copy(
                                        message = fpLabel,
                                        processed = index + 1,
                                        total = totalPending
                                    ) else progress
                                }
                            }
                        }
                    }
                }

                // Phase 1: Assemble dual-engine inputs (visual fingerprints + optional CN-CLIP embeddings)
                similarityIndexProgress.update { progress ->
                    if (progress.runId == runId) progress.copy(
                        message = appContext.getString(R.string.gallery_similarity_reading),
                        processed = 0,
                        total = 0
                    ) else progress
                }
                val (inputs, photoBytes, resolvedEngine) = kotlinx.coroutines.withContext(Dispatchers.Default) {
                    val fpById = HashMap<Long, PhotoVisualFingerprintEntity>()
                    var afterFpId = 0L
                    while (true) {
                        ensureActive()
                        val page = dao.getVisibleVisualFingerprintsPage(
                            VisualFingerprintExtractor.FINGERPRINT_VERSION,
                            afterFpId,
                            512,
                            access.includeDevice
                        )
                        if (page.isEmpty()) break
                        afterFpId = page.last().photoId
                        for (row in page) fpById[row.photoId] = row
                    }

                    val embById = HashMap<Long, ByteArray>()
                    var afterEmbId = 0L
                    while (true) {
                        ensureActive()
                        val page = dao.getVisibleEmbeddingsPage(
                            SmartTagHeuristics.CONTENT_LABEL_VERSION,
                            afterEmbId,
                            512,
                            access.includeDevice
                        )
                        if (page.isEmpty()) break
                        afterEmbId = page.last().photoId
                        for (row in page) {
                            if (row.embeddingFp16.size == ClipEmbedder.EMBEDDING_DIM * 2) {
                                embById[row.photoId] = row.embeddingFp16
                            }
                        }
                    }

                    val allIds = LinkedHashSet<Long>(fpById.size + embById.size).apply {
                        addAll(fpById.keys)
                        addAll(embById.keys)
                    }.toList()

                    val inputs = ArrayList<SimilarityPhotoInput>(allIds.size)
                    val photoBytes = HashMap<Long, Long>(allIds.size)
                    for (chunk in allIds.chunked(512)) {
                        ensureActive()
                        val photos = repository.getPhotosByIds(chunk)
                        for (photo in photos) {
                            ensureActive()
                            if (photo.isVideo) continue
                            val fp = fpById[photo.id]?.takeIf { it.sourceSignature == photo.ocrSourceSignature() }
                            val emb = embById[photo.id]
                            if (fp == null && emb == null) continue
                            photoBytes[photo.id] = photo.fileSizeBytes
                            inputs.add(
                                SimilarityPhotoInput(
                                    photoId = photo.id,
                                    embeddingFp16 = emb,
                                    burstGroupId = photo.burstGroupId,
                                    pairedMediaKeys = setOfNotNull(
                                        photo.mediaStoreKey, photo.contentUri, photo.pairedMediaStoreKey, photo.motionVideoUri
                                    ).filter { it.isNotBlank() }.toSet(),
                                    qualityScore = photo.qualityScore,
                                    isBestInStack = photo.isBestInStack,
                                    isFavorite = photo.isFavorite,
                                    dHash64 = fp?.dHash64,
                                    aHash64 = fp?.aHash64,
                                    colorSignature = fp?.colorSignature,
                                    aspectMilli = fp?.aspectMilli ?: 0,
                                    takenAtMillis = photo.takenAtMillis,
                                    fileSizeBytes = photo.fileSizeBytes,
                                    widthPx = photo.widthPx,
                                    heightPx = photo.heightPx,
                                    hasLocation = !photo.locationName.isNullOrBlank() || (photo.latitude != null && photo.longitude != null),
                                    isKept = photo.photoStatus == PhotoStatus.KEPT,
                                    visualVariant = photo.visualVariant,
                                    mediaSubtype = photo.mediaSubtype
                                )
                            )
                        }
                    }
                    val engine = when {
                        fpById.isNotEmpty() && embById.isNotEmpty() -> SimilarityEngineSource.HYBRID_CLIP
                        fpById.isNotEmpty() -> SimilarityEngineSource.FINGERPRINT_ONLY
                        else -> SimilarityEngineSource.CLIP_ONLY
                    }
                    Triple(inputs, photoBytes, engine)
                }
                detectedEngine = resolvedEngine
                if (inputs.size < 2) {
                    showSnackbar(appContext.getString(R.string.gallery_similarity_no_photos_to_scan))
                    return@launch
                }
                val (groups, edges) = kotlinx.coroutines.withContext(Dispatchers.Default) {
                    val groups = SimilarPhotoGroupingEngine.buildGroups(
                        inputs = inputs,
                        sensitivity = activeSensitivity
                    ) { phase, processed, total ->
                        val label = when (phase) {
                            SimilarityPhase.SIGNATURES -> R.string.gallery_similarity_signatures
                            SimilarityPhase.CANDIDATES -> R.string.gallery_similarity_candidates
                            SimilarityPhase.SCORING -> R.string.gallery_similarity_scoring
                            SimilarityPhase.GROUPING -> R.string.gallery_similarity_grouping
                        }
                        val message = appContext.getString(label)
                        similarityIndexProgress.update { progress ->
                            if (progress.runId == runId) progress.copy(message = message, processed = processed, total = total) else progress
                        }
                    }
                    val now = System.currentTimeMillis()
                    val groupEntities = ArrayList<SimilarityGroupEntity>(groups.size)
                    val edgeEntities = ArrayList<SimilarityEdgeEntity>()
                    for (group in groups) {
                        ensureActive()
                        val digest = java.security.MessageDigest.getInstance("SHA-256")
                            .digest(group.photoIds.sorted().joinToString(",").toByteArray())
                            .joinToString("") { "%02x".format(it) }
                            .take(24)
                        val version = SimilarPhotoGroupingEngine.ALGORITHM_VERSION
                        val groupId = "sim_v${version}_${activeSensitivity.storageKey.lowercase()}_$digest"
                        groupEntities.add(
                            SimilarityGroupEntity(
                                groupId = groupId,
                                algorithmVersion = version,
                                representativePhotoId = group.representativePhotoId,
                                photoIdsCsv = group.photoIds.joinToString(","),
                                photoCount = group.photoIds.size,
                                totalBytes = group.photoIds.sumOf { photoBytes.getValue(it) },
                                updatedAtMillis = now,
                                groupCategory = group.category.storageKey,
                                bestReasonSummary = group.bestReasonSummary,
                                reclaimableBytes = group.reclaimableBytes,
                                engineSource = group.engineSource.storageKey
                            )
                        )
                        for (edge in group.edges) {
                            ensureActive()
                            edgeEntities.add(SimilarityEdgeEntity(groupId, edge.firstPhotoId, edge.secondPhotoId, edge.score))
                        }
                    }
                    groupEntities to edgeEntities
                }
                ensureActive()
                similarityIndexProgress.value = BatchTaskProgress(
                    message = appContext.getString(R.string.gallery_similarity_writing),
                    runId = runId,
                    completed = previouslyCompleted,
                    sensitivity = activeSensitivity,
                    engineSource = detectedEngine
                )
                dao.replaceSimilarityIndex(groups, edges)
                ensureActive()
                completed = true
                showSnackbar("已发现 ${groups.size} 组相似照片")
            } catch (t: Exception) {
                if (t is CancellationException) throw t
                android.util.Log.w("FlipYearViewModel", "similarity index failed", t)
                showSnackbar("相似照片索引失败，请稍后重试")
            } finally {
                similarityIndexProgress.update {
                    if (it.runId == runId) {
                        BatchTaskProgress(
                            completed = completed,
                            sensitivity = activeSensitivity,
                            engineSource = detectedEngine
                        )
                    } else {
                        it
                    }
                }
            }
        }
    }

    fun cancelSimilarityIndex() {
        similarityIndexProgress.update {
            BatchTaskProgress(
                completed = it.completed,
                sensitivity = it.sensitivity,
                engineSource = it.engineSource
            )
        }
        similarityIndexJob?.cancel()
        similarityIndexJob = null
    }

    fun clearSimilarityIndex() {
        cancelSimilarityIndex()
        viewModelScope.launch {
            database.flipYearDao().replaceSimilarityIndex(emptyList(), emptyList())
            similarityIndexProgress.update { it.copy(completed = false) }
            showSnackbar("已清除相似照片索引")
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
            startPhotoTextBackfill()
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
        slotTransforms: List<CollageSlotTransform> = emptyList(),
        onCompleted: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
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
                        val label = getApplication<Application>().getString(defaultYearbookCoverStyle.value.labelRes)
                        "${year}年已恢复跟随全局默认（$label）"
                    }
                    YearbookCoverMode.CUSTOM_COLLAGE -> "已保存 ${year}年专属不规则拼图封面"
                    YearbookCoverMode.SINGLE_CUSTOM -> "已锁定 ${year}年专属单图封面"
                    YearbookCoverMode.CUSTOM_CAROUSEL -> "已保存 ${year}年 ${selectedPhotoIds.size} 张自选轮播封面"
                }
                showBanner(msg)
                onCompleted(true)
            } catch (cancelled: CancellationException) {
                onCompleted(false)
                throw cancelled
            } catch (_: Exception) {
                showBanner("封面保存失败，设置未确认写入；请重试")
                onCompleted(false)
            }
        }
    }

    fun resetYearbookCoverToSmart(year: Int) {
        viewModelScope.launch {
            repository.resetYearbookCover(year)
            val label = getApplication<Application>().getString(defaultYearbookCoverStyle.value.labelRes)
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

    /** Immediate snapshot for entry, rather than the asynchronously derived library UI state. */
    internal suspend fun activeCleanerSessionAtEntry(): ActiveCleanerSession? {
        val dao = database.flipYearDao()
        val active = dao.getActiveCleanupSession() ?: return null
        return ActiveCleanerSession(active, dao.getCleanupSessionCards(active.sessionId))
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
            return CleanerSessionStartResult.Ready(
                session = active,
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

    internal suspend fun cleanupPausedAfter(sessionId: String, openedAtMillis: Long): ActiveCleanerSession? {
        // Let any queued decision/undo reach Room first. A media write already in flight
        // can still commit just after back navigation, so allow one short observation window.
        enqueueCleanerSessionMutation { }.await()
        return withTimeoutOrNull(1_200L) {
            activeCleanerSessionFlow
                .map { it.cleanupPausedAfter(sessionId, openedAtMillis) }
                .firstOrNull { it != null }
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
        customPhotoIds: Set<Long>? = null,
        perPhoto: Boolean = false
    ): List<CleanupCardItem> {
        return LibraryDerivationEngine.buildArcQueue(
            allPhotos = state.allAccessiblePhotos.filter { it.burstGroupId !in state.inaccessibleBurstGroupIds },
            year = year,
            month = month,
            locationName = locationName,
            includeReviewed = includeReviewed,
            customPhotoIds = customPhotoIds,
            perPhoto = perPhoto,
            sortOrder = state.timelineSortOrder
        )
    }

    private val memoryReviewUndoScope = "memory_review"

    val memoryReviewUndoRounds: StateFlow<Set<String>> = undoStack
        .map { snapshots ->
            snapshots.mapNotNull { snapshot ->
                snapshot.undoScope?.takeIf { it.startsWith("$memoryReviewUndoScope:") }
                    ?.substringAfter(':')
            }.toSet()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    fun undoLastMemoryReviewAction(roundId: String, photoId: Long, onCompleted: (Boolean) -> Unit) {
        val current = undoStack.value
        val expectedScope = "$memoryReviewUndoScope:$roundId"
        val snapshot = current.lastOrNull { it.undoScope == expectedScope }
        if (snapshot == null || snapshot.photoStates.singleOrNull()?.photoId != photoId ||
            !canUndoMediaAction(snapshot)
        ) {
            onCompleted(false)
            return
        }
        undoStack.value = current.filterNot { it.id == snapshot.id }
        launchUndoSnapshot(snapshot, triggeredByShake = false, onCompleted = onCompleted)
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
        fromMemoryReview: Boolean = false,
        onCompleted: (Boolean) -> Unit = {},
        memoryReviewRoundId: String? = null
    ) {
        if (!canActOnMedia(listOf(photo))) {
            onCompleted(false)
            return
        }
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
            description = "已撤回${mediaNoun}移出",
            actionLabel = "撤销：移出 1 项",
            cardKey = "single_${photo.id}"
        )
        val scopedSnapshot = if (fromMemoryReview) {
            val roundSuffix = memoryReviewRoundId?.takeIf { it.isNotEmpty() }?.let { ":$it" }.orEmpty()
            snapshot.copy(undoScope = memoryReviewUndoScope + roundSuffix)
        } else snapshot
        viewModelScope.launch {
            if (!validateSelection(listOf(photo))) {
                if (fromCleanerSession) rejectCleanerDecision(snapshot.cardKey)
                onCompleted(false)
                return@launch
            }
            var sessionSnapshot = if (fromCleanerSession) bindUndoSnapshotToCleanerSession(scopedSnapshot) else scopedSnapshot
            try {
                val newlyStampedMonths: Set<Pair<Int, Int>>
                if (fromCleanerSession && sessionSnapshot.cleanerSessionId != null && sessionSnapshot.cardKey != null) {
                    val newlyStamped = repository.markPhotosStatusWithCleanerDecision(
                        ids = listOf(photo.id),
                        status = PhotoStatus.TRASHED,
                        affectedMonths = setOf(photo.year to photo.month),
                        sessionId = sessionSnapshot.cleanerSessionId,
                        cardKey = sessionSnapshot.cardKey,
                        keptDelta = 0,
                        favoritedDelta = 0,
                        trashedDelta = 1,
                        trashedBytesDelta = if (photo.isSample) 0L else photo.fileSizeBytes,
                        trashedPhotoIds = setOf(photo.id),
                        action = cleanerActionEntity(sessionSnapshot)
                    )
                    newlyStampedMonths = if (newlyStamped) setOf(photo.year to photo.month) else emptySet()
                } else {
                    val result = repository.trashPhotosIfActionable(listOf(photo.id))
                    val changedPhoto = result.changedPhotos.singleOrNull()
                    if (changedPhoto == null) {
                        if (fromCleanerSession) rejectCleanerDecision(sessionSnapshot.cardKey)
                        if (showFeedback) showSnackbar("该媒体已变化，本次未重复移出。")
                        onCompleted(false)
                        return@launch
                    }
                    sessionSnapshot = sessionSnapshot.copy(
                        photoStates = listOf(
                            PhotoStateBackup(
                                photoId = changedPhoto.id,
                                year = changedPhoto.year,
                                month = changedPhoto.month,
                                previousStatus = changedPhoto.status,
                                previousFavorite = changedPhoto.isFavorite,
                                previousFavoritedAtMillis = changedPhoto.favoritedAtMillis,
                                previousBucketName = changedPhoto.bucketName
                            )
                        )
                    )
                    newlyStampedMonths = result.newlyStampedMonths
                }
                pushUndo(sessionSnapshot, inCleanerSession = fromCleanerSession)
                if (!fromCleanerSession && showFeedback) {
                    showSnackbar(text = "已将 1 项${mediaNoun}移出", undoSnapshot = sessionSnapshot)
                }
                newlyStampedMonths.forEach { (year, month) -> triggerMonthStamped(year, month) }
                onCompleted(true)
            } catch (cancelled: CancellationException) {
                if (fromCleanerSession) rejectCleanerDecision(sessionSnapshot.cardKey)
                onCompleted(false)
                throw cancelled
            } catch (error: Exception) {
                if (fromCleanerSession) rejectCleanerDecision(sessionSnapshot.cardKey)
                showSnackbar("移出失败，本次未确认成功：${error.localizedMessage ?: "未知错误"}")
                onCompleted(false)
            }
        }
    }

    fun keepPhoto(
        photo: PhotoItemEntity,
        markFavorite: Boolean = false,
        fromCleanerSession: Boolean = false,
        showFeedback: Boolean = true,
        fromMemoryReview: Boolean = false,
        onCompleted: (Boolean) -> Unit = {},
        memoryReviewRoundId: String? = null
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
        val scopedSnapshot = if (fromMemoryReview) {
            val roundSuffix = memoryReviewRoundId?.takeIf { it.isNotEmpty() }?.let { ":$it" }.orEmpty()
            snapshot.copy(undoScope = memoryReviewUndoScope + roundSuffix)
        } else snapshot
        viewModelScope.launch {
            if (!validateSelection(listOf(photo))) {
                if (fromCleanerSession) rejectCleanerDecision(snapshot.cardKey)
                onCompleted(false)
                return@launch
            }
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
                        val sessionSnapshot = if (fromCleanerSession) bindUndoSnapshotToCleanerSession(scopedSnapshot) else scopedSnapshot
                        val sessionId = sessionSnapshot.cleanerSessionId
                        val cardKey = sessionSnapshot.cardKey
                        val newlyStamped = if (fromCleanerSession && sessionId != null && cardKey != null) {
                            repository.setPhotosFavoriteAndStatusWithCleanerDecision(
                                ids = ids,
                                isFavorite = isFavorite,
                                favoritedAtMillis = favoritedAtMillis,
                                status = PhotoStatus.KEPT,
                                affectedMonths = setOf(photo.year to photo.month),
                                sessionId = sessionId,
                                cardKey = cardKey,
                                keptDelta = 1,
                                favoritedDelta = if (markFavorite || photo.isFavorite) 1 else 0,
                                trashedDelta = 0,
                                trashedBytesDelta = 0L,
                                trashedPhotoIds = emptySet(),
                                action = cleanerActionEntity(sessionSnapshot)
                            )
                        } else {
                            repository.setPhotosFavoriteAndStatus(
                                ids = ids,
                                isFavorite = isFavorite,
                                favoritedAtMillis = favoritedAtMillis,
                                status = PhotoStatus.KEPT,
                                affectedMonths = setOf(photo.year to photo.month)
                            )
                        }
                        if (newlyStamped) triggerMonthStamped(photo.year, photo.month)
                    }
                )
            } else {
                val sessionSnapshot = if (fromCleanerSession) bindUndoSnapshotToCleanerSession(scopedSnapshot) else scopedSnapshot
                val sessionId = sessionSnapshot.cleanerSessionId
                val cardKey = sessionSnapshot.cardKey
                try {
                    if (fromCleanerSession && sessionId != null && cardKey != null) {
                        val newlyStamped = repository.markPhotosStatusWithCleanerDecision(
                            ids = listOf(photo.id),
                            status = PhotoStatus.KEPT,
                            affectedMonths = setOf(photo.year to photo.month),
                            sessionId = sessionId,
                            cardKey = cardKey,
                            keptDelta = 1,
                            favoritedDelta = if (markFavorite || photo.isFavorite) 1 else 0,
                            trashedDelta = 0,
                            trashedBytesDelta = 0L,
                            trashedPhotoIds = emptySet(),
                            action = cleanerActionEntity(sessionSnapshot)
                        )
                        if (newlyStamped) triggerMonthStamped(photo.year, photo.month)
                    } else {
                        completeKeep()
                    }
                } catch (cancelled: CancellationException) {
                    if (fromCleanerSession) rejectCleanerDecision(sessionSnapshot.cardKey)
                    onCompleted(false)
                    throw cancelled
                } catch (error: Exception) {
                    if (fromCleanerSession) rejectCleanerDecision(sessionSnapshot.cardKey)
                    showSnackbar("保留未完成，本次没有确认变更：${error.localizedMessage ?: "未知错误"}")
                    onCompleted(false)
                    return@launch
                }
                pushUndo(sessionSnapshot, inCleanerSession = fromCleanerSession)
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
        fromCleanerSession: Boolean = true,
        onCompleted: (Boolean) -> Unit = {}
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
            if (!validateBurstSelection(stack)) {
                onCompleted(false)
                return@launch
            }
            suspend fun completeKeepStack(favoritedAtMillis: Long? = null) {
                val months = stack.photos.map { it.year to it.month }.toSet()
                val sessionSnapshot = if (fromCleanerSession) bindUndoSnapshotToCleanerSession(snapshot) else snapshot
                val sessionId = sessionSnapshot.cleanerSessionId
                val cardKey = sessionSnapshot.cardKey
                val newlyStamped = try { if (fromCleanerSession && sessionId != null && cardKey != null) {
                    val newFavoriteIds = if (markFavorite && !stack.bestPhoto.isFavorite) {
                        listOf(stack.bestPhoto.id)
                    } else {
                        emptyList()
                    }
                    if (newFavoriteIds.isNotEmpty()) {
                        repository.markPhotosStatusWithFavoriteSubsetAndCleanerDecision(
                            ids = stack.photos.map { it.id },
                            favoriteIds = newFavoriteIds,
                            favoritedAtMillis = favoritedAtMillis,
                            status = PhotoStatus.KEPT,
                            affectedMonths = months,
                            sessionId = sessionId,
                            cardKey = cardKey,
                            keptDelta = stack.photos.size,
                            favoritedDelta = stack.photos.count { it.isFavorite } + 1,
                            action = cleanerActionEntity(sessionSnapshot)
                        )
                    } else {
                        repository.markPhotosStatusWithCleanerDecision(
                            ids = stack.photos.map { it.id },
                            status = PhotoStatus.KEPT,
                            affectedMonths = months,
                            sessionId = sessionId,
                            cardKey = cardKey,
                            keptDelta = stack.photos.size,
                            favoritedDelta = stack.photos.count { it.isFavorite },
                            trashedDelta = 0,
                            trashedBytesDelta = 0L,
                            trashedPhotoIds = emptySet(),
                            action = cleanerActionEntity(sessionSnapshot)
                        )
                    }
                } else {
                    repository.markPhotosStatus(
                        ids = stack.photos.map { it.id },
                        status = PhotoStatus.KEPT,
                        affectedMonths = months
                    )
                } } catch (cancelled: CancellationException) {
                    if (fromCleanerSession) rejectCleanerDecision(sessionSnapshot.cardKey)
                    onCompleted(false)
                    throw cancelled
                } catch (error: Exception) {
                    if (fromCleanerSession) rejectCleanerDecision(sessionSnapshot.cardKey)
                    showSnackbar("保留连拍未完成，本次没有确认变更：${error.localizedMessage ?: "未知错误"}")
                    onCompleted(false)
                    return
                }
                pushUndo(sessionSnapshot, inCleanerSession = fromCleanerSession)
                if (newlyStamped) triggerMonthStamped(stack.bestPhoto.year, stack.bestPhoto.month)
                onCompleted(true)
            }
            if (markFavorite && !stack.bestPhoto.isFavorite) {
                var appliedFavoriteAtMillis: Long? = null
                runFavoriteMutation(
                    photos = listOf(stack.bestPhoto),
                    newFavorite = true,
                    snapshot = snapshot,
                    inCleanerSession = fromCleanerSession,
                    showFeedback = !fromCleanerSession,
                    successText = "已保留整组 ${stack.photos.size} 张连拍照片",
                    deferUndoUntilCallerCompletes = true,
                    afterFavoriteRejected = { onCompleted(false) },
                    afterFavoriteApplied = {
                        val others = stack.photos.filter { it.id != stack.bestPhoto.id }
                        if (validateSelection(others)) completeKeepStack(appliedFavoriteAtMillis)
                        else onCompleted(false)
                    },
                    applyLocalFavorite = { ids, isFavorite, favoritedAt ->
                        if (fromCleanerSession) {
                            appliedFavoriteAtMillis = favoritedAt
                        } else {
                            repository.togglePhotosFavorite(ids, isFavorite, favoritedAt)
                        }
                    }
                )
            } else {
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
        explicitTrashIds: Set<Long>? = null,
        fromCleanerSession: Boolean = false,
        onCompleted: (Boolean) -> Unit = {}
    ) {
        if (!canActOnMedia(stack.photos)) return
        val others = if (explicitTrashIds != null) {
            stack.photos.filter { it.id in explicitTrashIds && it.id != chosenBest.id }
        } else {
            stack.photos.filter { it.id != chosenBest.id && !it.isFavorite }
        }
        val targetIds = others.mapTo(HashSet()) { it.id }
        val preservedPhotos = stack.photos.filter { it.id != chosenBest.id && it.id !in targetIds }
        val additionalKeptIdsNeedingStatus = preservedPhotos
            .filter { it.photoStatus != PhotoStatus.KEPT }
            .map { it.id }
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
                    preserveOrganizationOnUndo = true
                )
            },
            description = "已还原 ${stack.photos.size} 张连拍照片",
            actionLabel = "撤销：仅留最佳（移出 ${others.size} 张）",
            cardKey = stack.stableKey
        )
        viewModelScope.launch {
            if (!validateBurstSelection(stack)) {
                onCompleted(false)
                return@launch
            }
            val sessionSnapshot = if (fromCleanerSession) bindUndoSnapshotToCleanerSession(snapshot) else snapshot
            val sessionId = sessionSnapshot.cleanerSessionId
            val cardKey = sessionSnapshot.cardKey
            val newlyStamped = try {
                val stamped = if (fromCleanerSession && sessionId != null && cardKey != null) {
                    repository.keepBestAndTrashOthersWithCleanerDecision(
                        bestPhoto = chosenBest,
                        others = others,
                        sessionId = sessionId,
                        cardKey = cardKey,
                        action = cleanerActionEntity(sessionSnapshot),
                        additionalKeptCount = stack.photos.size - others.size - 1,
                        additionalTreasuredKeptCount = stack.photos.count { photo ->
                            photo.id != chosenBest.id && photo.id !in targetIds && photo.isFavorite
                        },
                        additionalKeptPhotoIds = additionalKeptIdsNeedingStatus
                    )
                } else {
                    repository.keepBestAndTrashOthers(
                        bestPhoto = chosenBest,
                        others = others,
                        additionalKeptPhotoIds = additionalKeptIdsNeedingStatus
                    )
                }
                pushUndo(sessionSnapshot, inCleanerSession = fromCleanerSession)
                repository.setBestInStack(stack.groupId, chosenBest.id)
                stamped
            } catch (cancelled: CancellationException) {
                if (fromCleanerSession) rejectCleanerDecision(sessionSnapshot.cardKey)
                onCompleted(false)
                throw cancelled
            } catch (error: Exception) {
                if (fromCleanerSession) rejectCleanerDecision(sessionSnapshot.cardKey)
                showSnackbar("连拍操作未完成：${error.localizedMessage ?: "未知错误"}")
                onCompleted(false)
                return@launch
            }
            showSnackbar(
                text = if (others.isEmpty()) getApplication<Application>().getString(R.string.cleaner_keep_selection_no_trash) else getApplication<Application>().getString(R.string.cleaner_keep_best_result, others.size),
                undoSnapshot = snapshot
            )
            if (newlyStamped) triggerMonthStamped(chosenBest.year, chosenBest.month)
            onCompleted(true)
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
            actionLabel = "撤销：仅留所选（移出 ${others.size} 张）"
        )
        viewModelScope.launch {
            if (!validateSelection(distinctPhotos)) return@launch
            val newlyStamped = repository.keepBestAndTrashOthers(chosenPhoto, others)
            pushUndo(snapshot)
            showSnackbar(
                text = "已保留所选照片，其余 ${others.size} 张移出",
                undoSnapshot = snapshot
            )
            if (newlyStamped) triggerMonthStamped(chosenPhoto.year, chosenPhoto.month)
        }
    }

    fun selectBestInStack(groupId: String, photoId: Long) {
        viewModelScope.launch {
            val members = repository.getBurstMembers(groupId)
            if (members.any { it.id == photoId } && canActOnMedia(members) && validateSelection(members)) repository.setBestInStack(groupId, photoId)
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

    fun trashEntireStack(
        stack: CleanupCardItem.BurstStack,
        fromCleanerSession: Boolean = true,
        onCompleted: (Boolean) -> Unit = {}
    ) {
        if (!canActOnMedia(stack.photos)) {
            onCompleted(false)
            return
        }
        // 快速整组舍弃仍是批量默认动作：已珍藏帧留在原处；逐帧对比里显式改目标才可覆盖。
        val trashTargets = stack.photos.filter { !it.isFavorite }
        val trashTargetIds = trashTargets.mapTo(HashSet()) { it.id }
        val protectedPhotos = stack.photos.filter { it.id !in trashTargetIds }
        val protectedKeptIdsNeedingStatus = protectedPhotos
            .filter { it.photoStatus != PhotoStatus.KEPT }
            .map { it.id }
        if (trashTargets.isEmpty()) {
            showSnackbar(getApplication<Application>().getString(R.string.cleaner_stack_all_treasured))
            onCompleted(false)
            return
        }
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
                    preserveOrganizationOnUndo = true
                )
            },
            description = getApplication<Application>().getString(R.string.undo_restore_burst_count, trashTargets.size),
            actionLabel = getApplication<Application>().getString(R.string.undo_move_vault_count, trashTargets.size),
            cardKey = stack.stableKey
        )
        viewModelScope.launch {
            if (!validateBurstSelection(stack)) {
                onCompleted(false)
                return@launch
            }
            var sessionSnapshot = if (fromCleanerSession) bindUndoSnapshotToCleanerSession(snapshot) else snapshot
            try {
                val newlyStampedMonths: Set<Pair<Int, Int>>
                if (fromCleanerSession) {
                    val sessionId = sessionSnapshot.cleanerSessionId
                    val cardKey = sessionSnapshot.cardKey
                    if (sessionId == null || cardKey == null) {
                        onCompleted(false)
                        return@launch
                    }
                    val newlyStamped = repository.markPhotosStatusWithCleanerDecision(
                        ids = trashTargets.map { it.id },
                        status = PhotoStatus.TRASHED,
                        affectedMonths = stack.photos.map { it.year to it.month }.toSet(),
                        sessionId = sessionId,
                        cardKey = cardKey,
                        keptDelta = stack.photos.size - trashTargets.size,
                        favoritedDelta = stack.photos.count { it.isFavorite },
                        trashedDelta = trashTargets.size,
                        trashedBytesDelta = trashTargets.filterNot { it.isSample }.sumOf { it.fileSizeBytes },
                        trashedPhotoIds = trashTargets.mapTo(HashSet()) { it.id },
                        action = cleanerActionEntity(sessionSnapshot),
                        keptPhotoIds = protectedKeptIdsNeedingStatus
                    )
                    newlyStampedMonths = if (newlyStamped) stack.photos.map { it.year to it.month }.toSet() else emptySet()
                } else {
                    val result = repository.trashPhotosIfActionable(trashTargets.map { it.id })
                    val changedPhotos = result.changedPhotos
                    if (changedPhotos.isEmpty()) {
                        showSnackbar("连拍成员已变化，本次没有重复移出。")
                        onCompleted(false)
                        return@launch
                    }
                    sessionSnapshot = snapshot.copy(
                        photoStates = changedPhotos.map {
                            PhotoStateBackup(
                                photoId = it.id,
                                year = it.year,
                                month = it.month,
                                previousStatus = it.status,
                                previousFavorite = it.isFavorite,
                                previousFavoritedAtMillis = it.favoritedAtMillis,
                                previousBucketName = it.bucketName,
                                preserveOrganizationOnUndo = true
                            )
                        },
                        description = "已还原整组连拍 (${changedPhotos.size} 张)",
                        actionLabel = "撤销：移出 ${changedPhotos.size} 张"
                    )
                    newlyStampedMonths = result.newlyStampedMonths
                    pushUndo(sessionSnapshot)
                    val changedBytes = changedPhotos.filterNot { it.isSample }.sumOf { it.fileSizeBytes }
                    showSnackbar(
                        text = if (changedPhotos.size == trashTargets.size) {
                            getApplication<Application>().getString(
                                R.string.cleaner_trash_untreasured_result,
                                changedPhotos.size,
                                changedBytes / (1024 * 1024)
                            )
                        } else {
                            getApplication<Application>().getString(
                                R.string.cleaner_trash_untreasured_partial,
                                trashTargets.size,
                                changedPhotos.size,
                                changedBytes / (1024 * 1024)
                            )
                        },
                        undoSnapshot = sessionSnapshot
                    )
                }
                if (fromCleanerSession) pushUndo(sessionSnapshot, inCleanerSession = true)
                newlyStampedMonths.forEach { (year, month) -> triggerMonthStamped(year, month) }
                onCompleted(true)
            } catch (cancelled: CancellationException) {
                if (fromCleanerSession) rejectCleanerDecision(sessionSnapshot.cardKey)
                onCompleted(false)
                throw cancelled
            } catch (error: Exception) {
                if (fromCleanerSession) rejectCleanerDecision(sessionSnapshot.cardKey)
                showSnackbar("移出失败，本次未确认成功：${error.localizedMessage ?: "未知错误"}")
                onCompleted(false)
            }
        }
    }

    fun bulkTrashPhotos(photos: List<PhotoItemEntity>) {
        if (photos.isEmpty() || !canActOnMedia(photos)) return
        viewModelScope.launch {
            if (!validateSelection(photos)) {
                showSnackbar("媒体访问状态已变化，本次操作未执行。")
                return@launch
            }
            try {
                val result = repository.trashPhotosIfActionable(photos.map { it.id })
                val changedPhotos = result.changedPhotos
                if (changedPhotos.isEmpty()) {
                    showSnackbar("没有媒体被移出；列表已保持不变。")
                    return@launch
                }
                val snapshot = UndoSnapshot(
                    photoStates = changedPhotos.map {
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
                    description = "已撤回移出 (${changedPhotos.size} 项)",
                    actionLabel = "撤销：移出 ${changedPhotos.size} 项"
                )
                pushUndo(snapshot)
                val mb = changedPhotos.filterNot { it.isSample }.sumOf { it.fileSizeBytes } / (1024.0 * 1024.0)
                val resultText = if (changedPhotos.size == photos.size) {
                    String.format("已将 %d 项移出 (%.1f MB)", changedPhotos.size, mb)
                } else {
                    String.format("已请求 %d 项，实际移出 %d 项 (%.1f MB)", photos.size, changedPhotos.size, mb)
                }
                showSnackbar(text = resultText, undoSnapshot = snapshot)
                result.newlyStampedMonths.forEach { (year, month) -> triggerMonthStamped(year, month) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                showSnackbar("移出失败，未确认任何媒体状态变化：${error.localizedMessage ?: "未知错误"}")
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
            if (!validateSelection(photos)) return@launch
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

    fun assignCleanerPhotosToAlbum(
        photos: List<PhotoItemEntity>,
        cardKey: String,
        targetAlbumName: String?,
        targetYear: Int? = null,
        targetMonth: Int? = null,
        onCompleted: (Boolean) -> Unit = {}
    ) {
        val albumName = targetAlbumName?.trim()?.takeIf { it.isNotBlank() }
        if (photos.isEmpty() || albumName == null || !canActOnMedia(photos)) {
            onCompleted(false)
            return
        }
        val app = getApplication<Application>()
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
            description = app.getString(R.string.cleaner_assign_description),
            actionLabel = app.getString(R.string.cleaner_assign_action_label, photos.size),
            cardKey = cardKey
        )
        viewModelScope.launch {
            if (!validateSelection(photos)) {
                rejectCleanerDecision(cardKey)
                onCompleted(false)
                return@launch
            }
            val sessionSnapshot = bindUndoSnapshotToCleanerSession(snapshot)
            val sessionId = sessionSnapshot.cleanerSessionId
            val snapshotCardKey = sessionSnapshot.cardKey
            val affectedMonths = photos.map { it.year to it.month }.toSet()
            val ids = photos.map { it.id }
            val newlyStamped = try {
                if (sessionId != null && snapshotCardKey != null) {
                    repository.markPhotosKeptAndMovedWithCleanerDecision(
                        ids = ids,
                        targetAlbumName = albumName,
                        targetYear = targetYear,
                        targetMonth = targetMonth,
                        affectedMonths = affectedMonths,
                        sessionId = sessionId,
                        cardKey = snapshotCardKey,
                        keptDelta = photos.size,
                        favoritedDelta = photos.count { it.isFavorite },
                        action = cleanerActionEntity(sessionSnapshot)
                    )
                } else {
                    val keptStamped = repository.markPhotosStatus(ids, PhotoStatus.KEPT, affectedMonths)
                    repository.movePhotos(photos, albumName, targetYear, targetMonth)
                    keptStamped
                }
            } catch (cancelled: CancellationException) {
                rejectCleanerDecision(snapshotCardKey)
                onCompleted(false)
                throw cancelled
            } catch (error: Exception) {
                rejectCleanerDecision(snapshotCardKey)
                showSnackbar("归档未完成：${error.localizedMessage ?: "未知错误"}")
                onCompleted(false)
                return@launch
            }
            pushUndo(sessionSnapshot, inCleanerSession = true)
            if (newlyStamped) {
                photos.firstOrNull()?.let { triggerMonthStamped(it.year, it.month) }
            }
            showSnackbar(
                text = app.getString(R.string.cleaner_assign_success, photos.size, albumName),
                undoSnapshot = sessionSnapshot
            )
            onCompleted(true)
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
            if (!validateSelection(photos)) return@launch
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
        val mediaTargets = photos.filter {
            if (it.isVideo) isSafelyCompressibleVideo(it) else isSafelyCompressibleImage(it)
        }
        if (!canActOnMedia(mediaTargets)) return null
        if (mediaTargets.isEmpty()) {
            showSnackbar(getApplication<Application>().getString(R.string.compress_no_compressible_media))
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

    suspend fun reverseGeocodeCoordinates(
        latitude: Double,
        longitude: Double,
        fallbackLabel: String? = null
    ): ResolvedGeoLocation {
        return repository.reverseGeocodeCoordinates(latitude, longitude, fallbackLabel)
    }

    /**
     * Multi-signal local location inference combining:
     * 1) Anti-cross-city bracketed spatio-temporal trajectory inference
     * 2) Local visual fingerprint + CN-CLIP scene match against already-located photos
     * 3) Local OCR text index + album/folder clue matching
     */
    suspend fun inferSmartLocations(
        targets: List<PhotoItemEntity>
    ): SmartLocationInferenceResult = kotlinx.coroutines.withContext(Dispatchers.Default) {
        if (targets.isEmpty()) {
            return@withContext SmartLocationInferenceResult(emptyList(), 0, 0)
        }
        val allPhotos = uiState.value.allPhotos
        val dao = database.flipYearDao()
        val locatedIds = allPhotos.asSequence()
            .filter { p ->
                p.photoStatus != PhotoStatus.TRASHED &&
                    p.photoStatus != PhotoStatus.PURGED &&
                    !p.locationName.isNullOrBlank() &&
                    p.latitude != null && p.longitude != null
            }
            .map { it.id }
            .toList()
        val targetIds = targets.map { it.id }
        val relevantIds = (targetIds + locatedIds).distinct()

        val fpMap = HashMap<Long, PhotoVisualFingerprintEntity>()
        val embMap = HashMap<Long, PhotoEmbeddingEntity>()
        for (chunk in relevantIds.chunked(400)) {
            ensureActive()
            dao.getVisualFingerprintsForIds(chunk).forEach { fpMap[it.photoId] = it }
            dao.getEmbeddingsForIds(chunk).forEach { embMap[it.photoId] = it }
        }
        val ocrMap = HashMap<Long, String>()
        for (chunk in targetIds.chunked(400)) {
            ensureActive()
            dao.getPhotoTextIndexForIds(chunk).forEach { row ->
                if (row.ocrText.isNotBlank()) ocrMap[row.photoId] = row.ocrText
            }
        }
        SmartLocationInferenceEngine.infer(
            targets = targets,
            allPhotos = allPhotos,
            fingerprintsByPhotoId = fpMap,
            embeddingsByPhotoId = embMap,
            ocrTextByPhotoId = ocrMap
        )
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
            if (!validateSelection(photos)) return@launch
            val mediaCount = photos.count {
                if (it.isVideo) isSafelyCompressibleVideo(it) else isSafelyCompressibleImage(it)
            }
            batchTaskProgress.value = BatchTaskProgress(
                message = getApplication<Application>().getString(R.string.compress_batch_progress, 0, mediaCount),
                processed = 0,
                total = mediaCount
            )
            try {
                val request = scanAccess.scope
                val hasDevicePhotos = photos.any { !it.isSample }
                val result = repository.compressPhotosNearLossless(
                    photos = photos,
                    preset = preset,
                    isCurrent = {
                        !hasDevicePhotos || (scanAccess.isCurrent(request) && repository.checkMediaAccess() == request.level)
                    }
                ) { processed, total, _ ->
                    batchTaskProgress.value = BatchTaskProgress(
                        message = getApplication<Application>().getString(R.string.compress_batch_progress, processed, total),
                        processed = processed,
                        total = total
                    )
                }
                scanAccess.addVerifiedKeys(request, result.compressedUpdates.mapNotNull { it.newCompressedPhoto?.mediaStoreKey })
                val compressedCount = result.compressedUpdates.size
                if (compressedCount > 0) scanDeviceMedia(silent = true)
                val savedMb = result.totalSavedBytes / (1024.0 * 1024.0)
                val summary = buildString {
                    append(when {
                        compressedCount > 0 -> getApplication<Application>().getString(
                            R.string.compress_estimated_savings,
                            compressedCount,
                            savedMb
                        )
                        result.skippedProtectedCount > 0 -> getApplication<Application>().getString(
                            R.string.compress_only_protected,
                            result.skippedProtectedCount
                        )
                        result.skippedAlreadyOptimalCount > 0 -> getApplication<Application>().getString(
                            R.string.compress_all_optimal,
                            result.skippedAlreadyOptimalCount
                        )
                        else -> getApplication<Application>().getString(R.string.compress_none_failed)
                    })
                    if (compressedCount > 0 && result.skippedAlreadyOptimalCount > 0) {
                        append(getApplication<Application>().getString(
                            R.string.compress_optimal_media_suffix,
                            result.skippedAlreadyOptimalCount
                        ))
                    }
                    if (compressedCount > 0 && result.skippedProtectedCount > 0) {
                        append(getApplication<Application>().getString(
                            R.string.compress_protected_unsupported_suffix,
                            result.skippedProtectedCount
                        ))
                    }
                    if (result.failedCount > 0) {
                        append(getApplication<Application>().getString(
                            R.string.compress_failed_count_suffix,
                            result.failedCount
                        ))
                    }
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
        fun snapshotFor(updatedIds: Set<Long>): UndoSnapshot? {
            val changedPhotos = updates.map { it.first }.filter { it.id in updatedIds }
            if (changedPhotos.isEmpty()) return null
            return UndoSnapshot(
                photoStates = changedPhotos.map { photo ->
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
                description = "已撤回批量定位更新 (${changedPhotos.size} 项)",
                actionLabel = "撤销：定位 ${changedPhotos.size} 项"
            )
        }

        fun reportApplied(updatedIds: Set<Long>, exifEligible: Int, exifWritten: Int, interrupted: Boolean = false) {
            if (updatedIds.isEmpty()) {
                showSnackbar("媒体状态已变化，未更新定位")
                return
            }
            val snapshot = snapshotFor(updatedIds) ?: return
            pushUndo(snapshot)
            val exifSummary = when {
                interrupted -> "；原图 EXIF 写入中断，已核验写入 $exifWritten/$exifEligible 项"
                !writeExif || writeDeclinedFallback -> "；原图 EXIF 未修改"
                exifEligible == 0 -> "；没有可写入的原图 EXIF"
                exifWritten == exifEligible -> "；原图 EXIF 已写入 $exifWritten 张"
                else -> "；原图 EXIF 写入 $exifWritten/$exifEligible 张，失败 ${exifEligible - exifWritten} 张"
            }
            val notEligible = (updatedIds.size - exifEligible).coerceAtLeast(0)
            val unsupportedSummary = if (writeExif && !interrupted && notEligible > 0) {
                "，另有 $notEligible 项不支持或无法访问原图"
            } else {
                ""
            }
            showSnackbar(
                text = "影集定位已更新 ${updatedIds.size} 项至「$summaryLabel」$exifSummary$unsupportedSummary",
                undoSnapshot = snapshot
            )
        }

        viewModelScope.launch {
            if (!validateSelection(updates.map { it.first })) return@launch
            if (writeExif) {
                batchTaskProgress.value = BatchTaskProgress(
                    message = "正在写入照片定位 (0/${updates.size})",
                    processed = 0,
                    total = updates.size
                )
            }

            var appliedIds = emptySet<Long>()
            var exifEligibleSoFar = 0
            var exifWrittenSoFar = 0
            try {
                val result = repository.applyManualLocationsBatch(
                    updates = updates,
                    writeExif = writeExif,
                    onProgress = { processed, total ->
                        if (total > 0) {
                            batchTaskProgress.value = BatchTaskProgress(
                                message = "正在写入照片 EXIF 定位 ($processed/$total)",
                                processed = processed,
                                total = total
                            )
                        }
                    },
                    onLocationApplied = { ids -> appliedIds = ids },
                    onExifProgress = { _, total, written ->
                        exifEligibleSoFar = total
                        exifWrittenSoFar = written
                    }
                )
                appliedIds = result.updatedPhotoIds
                reportApplied(appliedIds, result.exifEligibleCount, result.exifWrittenCount)
            } catch (ce: CancellationException) {
                if (appliedIds.isNotEmpty()) {
                    reportApplied(appliedIds, exifEligibleSoFar, exifWrittenSoFar, interrupted = true)
                }
                throw ce
            } catch (e: Exception) {
                android.util.Log.w("FlipYearViewModel", "batch location update failed", e)
                if (appliedIds.isNotEmpty()) {
                    reportApplied(appliedIds, exifEligibleSoFar, exifWrittenSoFar, interrupted = true)
                } else {
                    showSnackbar("定位未完成，影集位置没有确认更新")
                }
            } finally {
                batchTaskProgress.value = BatchTaskProgress()
            }
        }
    }

    /**
     * Stage 1.4: Message-bound undo restores ONLY the exact snapshot attached to a Snackbar,
     * leaving any other unrelated undo entries intact.
     */
    private fun requeueUndoSnapshot(snapshot: UndoSnapshot) {
        if (undoStack.value.none { it.id == snapshot.id }) {
            undoStack.value = (undoStack.value + snapshot).takeLast(25)
        }
        if (snapshot.cleanerSessionId != null && snapshot.cleanerSessionId == currentCleanerSessionId.value &&
            cleanerSessionUndoStack.value.none { it.id == snapshot.id }) {
            cleanerSessionUndoStack.value = (cleanerSessionUndoStack.value + snapshot).takeLast(25)
        }
    }

    private fun launchUndoSnapshot(
        snapshot: UndoSnapshot,
        triggeredByShake: Boolean,
        onCompleted: (Boolean) -> Unit = {}
    ) {
        val guardCleanerSession = snapshot.cleanerSessionId != null
        if (guardCleanerSession) {
            cleanerSessionUndoRestoreInProgress.value += 1
        }
        viewModelScope.launch {
            try {
                applyUndoSnapshot(snapshot, triggeredByShake, onCompleted)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                requeueUndoSnapshot(snapshot)
                showBanner("撤销未完成，可稍后重试")
                onCompleted(false)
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
    private val quietUndoSnapshotIds: MutableSet<Long> = java.util.Collections.synchronizedSet(mutableSetOf())

    fun undoCleanerSessionAction(triggeredByShake: Boolean = false): String? {
        if (cleanerSessionUndoRestoreInProgress.value != 0) return null
        val sessionId = currentCleanerSessionId.value ?: return null
        val current = cleanerSessionUndoStack.value
        val snapshot = current.lastOrNull()?.takeIf { it.cleanerSessionId == sessionId } ?: return null
        if (!canUndoMediaAction(snapshot)) return null
        cleanerSessionUndoStack.value = current.dropLast(1)
        undoStack.value = undoStack.value.filterNot { it.id == snapshot.id }
        // 整理台自己的撤销小条已经交代了结果，点按撤销不再另弹系统提示；摇一摇没有点在小条上，照旧提示。
        if (!triggeredByShake) quietUndoSnapshotIds += snapshot.id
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

    private suspend fun applyUndoSnapshot(snapshot: UndoSnapshot, triggeredByShake: Boolean, onCompleted: (Boolean) -> Unit) {
        val rows = repository.getPhotosByIds(snapshot.photoStates.map { it.photoId })
        if (rows.size != snapshot.photoStates.distinctBy { it.photoId }.size || !validateSelection(rows)) {
            requeueUndoSnapshot(snapshot)
            onCompleted(false)
            return
        }
        val favoriteBackups = snapshot.photoStates.filter { it.favoriteTouched }
        if (favoriteBackups.isEmpty()) {
            applyUndoSnapshotRestore(snapshot, triggeredByShake, onCompleted)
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
        applyUndoFavoriteBatchesThen(snapshot, favoriteBatches, 0, onRejected = { onCompleted(false) }) {
            applyUndoSnapshotRestore(snapshot, triggeredByShake, onCompleted)
        }
    }

    private suspend fun applyUndoFavoriteBatchesThen(
        snapshot: UndoSnapshot,
        batches: List<FavoriteConsentUnit>,
        index: Int,
        onRejected: () -> Unit,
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
                applyUndoFavoriteBatchesThen(snapshot, batches, index + 1, onRejected, onComplete)
            },
            onRejected = {
                requeueUndoSnapshot(snapshot)
                showBanner("未获得系统授权，撤销未执行")
                onRejected()
            }
        )
    }

    private suspend fun applyUndoSnapshotRestore(snapshot: UndoSnapshot, triggeredByShake: Boolean, onCompleted: (Boolean) -> Unit) {
        // Let the previously queued cleaner decision reach Room before rolling it back.
        if (snapshot.cleanerSessionId != null) enqueueCleanerSessionMutation { }.await()
        val ids = snapshot.photoStates.map { it.photoId }.distinct()
        val rows = repository.getPhotosByIds(ids)
        if (rows.size != ids.size || !validateSelection(rows)) {
            requeueUndoSnapshot(snapshot)
            onCompleted(false)
            return
        }
        val rowsById = rows.associateBy { it.id }
        val specs = snapshot.photoStates.map { backup ->
            val targetStatus = runCatching { PhotoStatus.valueOf(backup.previousStatus) }
                .getOrDefault(PhotoStatus.UNREVIEWED)
            val currentRow = rowsById[backup.photoId]
            PhotoRestoreSpec(
                photoId = backup.photoId,
                status = targetStatus.name,
                trashedAtMillis = if (targetStatus == PhotoStatus.TRASHED) System.currentTimeMillis() else null,
                isFavorite = backup.previousFavorite,
                favoritedAtMillis = backup.previousFavoritedAtMillis,
                // 行已不在时没有「当前整理」可保留，退回到备份里的影集，别把影集清成空。
                bucketName = if (backup.preserveOrganizationOnUndo && currentRow != null) currentRow.bucketName
                    else backup.previousBucketName,
                year = if (backup.preserveOrganizationOnUndo) currentRow?.year ?: backup.year else backup.year,
                month = if (backup.preserveOrganizationOnUndo) currentRow?.month ?: backup.month else backup.month,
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
                    trashedBytesDelta = trashedPhotos.filterNot { it.isSample }.sumOf { it.fileSizeBytes },
                    trashedPhotoIds = trashedPhotos.mapTo(HashSet()) { it.id }
                )
            }
        }
        val affectedMonths = snapshot.photoStates.map { it.year to it.month }.toSet() +
            specs.map { it.year to it.month }.toSet()
        if (cleanerRollback != null) {
            repository.rollbackCleanerDecisionAndRestorePhotoStates(
                restores = specs,
                affectedMonths = affectedMonths,
                sessionId = cleanerRollback.sessionId,
                cardKey = cleanerRollback.cardKey,
                keptDelta = cleanerRollback.keptDelta,
                favoritedDelta = cleanerRollback.favoritedDelta,
                trashedDelta = cleanerRollback.trashedDelta,
                trashedBytesDelta = cleanerRollback.trashedBytesDelta,
                trashedPhotoIds = cleanerRollback.trashedPhotoIds,
                snapshotId = snapshot.id,
                updatedAtMillis = System.currentTimeMillis()
            )
            cleanerSessionUndoNoticeSerial += 1L
            cleanerSessionUndoNotice.value = CleanerSessionUndoNotice(
                sessionId = cleanerRollback.sessionId,
                cardKey = cleanerRollback.cardKey,
                requestId = cleanerSessionUndoNoticeSerial
            )
        } else {
            repository.restorePhotoStatesBatch(specs, affectedMonths)
            snapshot.cleanerSessionId?.let { sessionId ->
                database.flipYearDao().markCleanupSessionActionUndone(
                    sessionId = sessionId,
                    snapshotId = snapshot.id,
                    undoneAtMillis = System.currentTimeMillis()
                )
            }
        }
        val msg = if (triggeredByShake) {
            "已摇动撤销 · ${snapshot.description}"
        } else {
            snapshot.description
        }
        if (!quietUndoSnapshotIds.remove(snapshot.id)) showSnackbar(msg)
        onCompleted(true)
    }

    fun restoreFromVault(photo: PhotoItemEntity) {
        if (!canActOnMedia(listOf(photo))) return
        viewModelScope.launch {
            if (!validateSelection(listOf(photo))) return@launch
            if (!repository.restorePhoto(photo)) {
                showSnackbar("媒体状态已变化，未执行还原")
                return@launch
            }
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
                description = "已撤回还原，放回最近移出",
                actionLabel = "撤销：还原 1 项"
            )
            pushUndo(snapshot)
            showSnackbar(
                text = "已放回 ${photo.year}年${photo.month}月 影集",
                undoSnapshot = snapshot
            )
        }
    }

    fun restoreAllFromVault(targets: List<PhotoItemEntity> = uiState.value.trashedPhotos) {
        if (targets.isEmpty() || !canActOnMedia(targets)) return
        viewModelScope.launch {
            if (!validateSelection(targets)) return@launch
            val restoredIds = repository.restoreAllTrashed(targets)
            if (restoredIds.isEmpty()) {
                showSnackbar("媒体状态已变化，未还原任何项目")
                return@launch
            }
            val restoredTargets = targets.filter { it.id in restoredIds }
            val restoredCount = restoredTargets.size
            val snapshot = UndoSnapshot(
                photoStates = restoredTargets.map { photo ->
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
                description = "已撤回全部还原 ($restoredCount 项)",
                actionLabel = "撤销：全部还原 $restoredCount 项"
            )
            pushUndo(snapshot)
            val resultMessage = if (restoredCount == targets.size) {
                "已还原 $restoredCount 项媒体"
            } else {
                getApplication<Application>().getString(
                    R.string.vault_restore_partial_result,
                    targets.size,
                    restoredCount
                )
            }
            showSnackbar(
                text = resultMessage,
                undoSnapshot = snapshot
            )
        }
    }

    fun notifyVaultPurgeBlocked(message: String) {
        showSnackbar(message, durationMs = 4500L)
    }

    fun buildSystemDeleteIntentForVault(targets: List<PhotoItemEntity> = uiState.value.trashedPhotos): PendingIntent? {
        if (!canActOnMedia(targets)) return null
        return repository.buildSystemDeleteIntent(targets)
    }

    val openVaultSelection = database.flipYearDao().observeOpenVaultSelection()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    suspend fun prepareVaultOperation(targets: List<PhotoItemEntity>): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && targets.any { !it.isSample } &&
            repository.checkMediaAccess() != MediaAccessLevel.FULL
        ) {
            showBanner(getApplication<Application>().getString(R.string.vault_purge_full_access_required))
            return null
        }
        if (!validateSelection(targets)) return null
        val id = UUID.randomUUID().toString()
        return id.takeIf { database.flipYearDao().beginVaultSelection(id, targets) }
    }

    fun failVaultOperationBeforeConsent(operationId: String) {
        viewModelScope.launch {
            // Keep the pending selection retryable; a failed launch is not a user denial.
            if (database.flipYearDao().openVaultSelection(operationId).isNotEmpty()) {
                showBanner(getApplication<Application>().getString(R.string.vault_consent_launch_failed))
            }
        }
    }

    fun finishVaultOperation(operationId: String, granted: Boolean) {
        viewModelScope.launch {
            val dao = database.flipYearDao()
            val changed = dao.recordVaultResult(operationId, if (granted) "GRANTED" else "DENIED")
            if (changed == 0) return@launch
            if (!granted) {
                showBanner(getApplication<Application>().getString(R.string.vault_consent_cancelled))
                return@launch
            }
            val outcome = try {
                repository.confirmVaultDeletion(operationId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.w("FlipYearViewModel", "vault deletion verification failed", error)
                showBanner(getApplication<Application>().getString(R.string.vault_result_verification_failed))
                return@launch
            }
            if (outcome.confirmedIds.isNotEmpty()) {
                undoStack.value = emptyList()
                cleanerSessionUndoStack.value = emptyList()
            }
            showBanner(getApplication<Application>().getString(
                R.string.vault_result_verified,
                outcome.confirmedIds.size,
                formatStorageSize(outcome.confirmedBytes),
                outcome.unconfirmedCount
            ))
        }
    }

    fun runLegacyVaultOperation(operationId: String, onNeedConsent: (Long, IntentSender) -> Unit) {
        viewModelScope.launch {
            val dao = database.flipYearDao()
            val result = try {
                repository.purgeLegacyDevicePhotos(operationId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.w("FlipYearViewModel", "legacy vault deletion failed", error)
                showBanner(getApplication<Application>().getString(R.string.vault_result_verification_failed))
                return@launch
            }
            val deletedCount = dao.countResolvedVaultItems(operationId)
            val sender = result.recoverableIntentSender
            val item = result.remainingUnprocessedPhotos.firstOrNull()
            if (sender != null && item != null &&
                dao.transitionLegacyConsent(operationId, item.id, "AWAITING", "PROMPT") == 1) {
                if (deletedCount > 0) showBanner(
                    getApplication<Application>().getString(R.string.vault_legacy_waiting_for_consent, deletedCount)
                )
                onNeedConsent(item.id, sender)
            } else {
                dao.recordVaultResult(operationId, "REVIEW")
                showBanner(getApplication<Application>().getString(R.string.vault_result_legacy, deletedCount))
            }
            if (deletedCount > 0) {
                undoStack.value = emptyList()
                cleanerSessionUndoStack.value = emptyList()
            }
        }
    }

    fun onLegacyConsent(operationId: String, photoId: Long, granted: Boolean, onNeedConsent: (Long, IntentSender) -> Unit) {
        viewModelScope.launch {
            val dao = database.flipYearDao()
            val changed = dao.transitionLegacyConsent(operationId, photoId, "PROMPT", if (granted) "GRANTED" else "DENIED")
            if (changed == 0) return@launch
            if (granted) runLegacyVaultOperation(operationId, onNeedConsent)
            else {
                dao.recordVaultResult(operationId, "DENIED")
                val deletedCount = dao.countResolvedVaultItems(operationId)
                val message = if (deletedCount > 0) {
                    getApplication<Application>().getString(R.string.vault_consent_denied_partial, deletedCount)
                } else {
                    getApplication<Application>().getString(R.string.vault_consent_denied)
                }
                showBanner(message)
            }
        }
    }

    fun failLegacyVaultConsentLaunch(operationId: String, photoId: Long) {
        viewModelScope.launch {
            val dao = database.flipYearDao()
            val reopened = dao.transitionLegacyConsent(operationId, photoId, "PROMPT", "AWAITING")
            if (reopened > 0) {
                showBanner(getApplication<Application>().getString(R.string.vault_legacy_consent_launch_failed))
            }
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
        // Rebuild each time from committed, non-undone actions. The global undo list
        // may already hold every ID and must never suppress this session's stack.
        val generation = ++cleanerBindingGeneration
        cleanerSessionUndoStack.value = emptyList()
        viewModelScope.launch {
            val restored = kotlinx.coroutines.withContext(Dispatchers.IO) {
                database.flipYearDao().getActiveCleanupSessionActions(sessionId)
                    .takeLast(25).mapNotNull(::undoSnapshotFromCleanupAction)
            }
            if (generation != cleanerBindingGeneration || currentCleanerSessionId.value != sessionId) return@launch
            val recent = cleanerSessionUndoStack.value.filter { it.cleanerSessionId == sessionId }
            cleanerSessionUndoStack.value = (restored + recent).distinctBy { it.id }.takeLast(25)
            undoStack.value = (restored + undoStack.value).distinctBy { it.id }.takeLast(25)
        }
    }

    fun unbindCleanerSession(sessionId: String) {
        if (currentCleanerSessionId.value == sessionId) {
            cleanerBindingGeneration++
            currentCleanerSessionId.value = null
            cleanerSessionUndoStack.value = emptyList()
        }
    }

    private fun pushUndo(snapshot: UndoSnapshot, inCleanerSession: Boolean = false) {
        val boundSnapshot = if (inCleanerSession) bindUndoSnapshotToCleanerSession(snapshot) else snapshot
        undoStack.value = (undoStack.value + boundSnapshot).takeLast(25)
        if (inCleanerSession) {
            if (boundSnapshot.cleanerSessionId != null && boundSnapshot.cleanerSessionId == currentCleanerSessionId.value) {
                cleanerSessionUndoStack.value = (cleanerSessionUndoStack.value + boundSnapshot)
                    .distinctBy { it.id }.takeLast(25)
            }
            persistCleanerUndoSnapshot(boundSnapshot)
        }
    }

    private fun cleanerActionEntity(snapshot: UndoSnapshot): CleanupSessionActionEntity? {
        val sessionId = snapshot.cleanerSessionId ?: return null
        val cardKey = snapshot.cardKey ?: return null
        val actionId = snapshot.id.toString()
        return CleanupSessionActionEntity(
            sessionId = sessionId,
            actionId = actionId,
            snapshotId = snapshot.id,
            cardKey = cardKey,
            operationId = actionId,
            photoStatesJson = serializePhotoStateBackups(snapshot.photoStates),
            description = snapshot.description,
            actionLabel = snapshot.actionLabel,
            undoScope = snapshot.undoScope,
            createdAtMillis = System.currentTimeMillis()
        )
    }

    private fun persistCleanerUndoSnapshot(snapshot: UndoSnapshot) {
        val action = cleanerActionEntity(snapshot) ?: return
        viewModelScope.launch(Dispatchers.IO) {
            database.flipYearDao().upsertCleanupSessionAction(action)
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
        durationMs: Long = if (undoSnapshot != null) 4500L else 2800L,
        visibleOverMedia: Boolean = true
    ) {
        if (!visibleOverMedia && snackbarMessage.value?.undoSnapshot != null) return
        val boundUndoSnapshot = undoSnapshot?.let(::bindUndoSnapshotToCleanerSession)
        val msg = SnackbarMessage(
            text = text,
            undoLabel = boundUndoSnapshot?.actionLabel,
            undoSnapshot = boundUndoSnapshot,
            durationMs = durationMs,
            visibleOverMedia = visibleOverMedia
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

private fun serializePhotoStateBackups(states: List<PhotoStateBackup>): String {
    val array = JSONArray()
    for (state in states) {
        val item = JSONObject()
        item.put("photoId", state.photoId)
        item.put("year", state.year)
        item.put("month", state.month)
        item.put("previousStatus", state.previousStatus)
        item.put("previousFavorite", state.previousFavorite)
        item.put("previousFavoritedAtMillis", state.previousFavoritedAtMillis?.let(JSONObject::wrap) ?: JSONObject.NULL)
        item.put("previousBucketName", state.previousBucketName ?: JSONObject.NULL)
        item.put("restoreLocation", state.restoreLocation)
        item.put("previousLocationName", state.previousLocationName ?: JSONObject.NULL)
        item.put("previousLatitude", state.previousLatitude ?: JSONObject.NULL)
        item.put("previousLongitude", state.previousLongitude ?: JSONObject.NULL)
        item.put("previousGpsScanned", state.previousGpsScanned)
        item.put("favoriteTouched", state.favoriteTouched)
        item.put("preserveOrganizationOnUndo", state.preserveOrganizationOnUndo)
        array.put(item)
    }
    return array.toString()
}

private fun deserializePhotoStateBackups(json: String): List<PhotoStateBackup> {
    val array = JSONArray(json)
    return buildList {
        for (index in 0 until array.length()) {
            val item = array.getJSONObject(index)
            add(
                PhotoStateBackup(
                    photoId = item.getLong("photoId"),
                    year = item.getInt("year"),
                    month = item.getInt("month"),
                    previousStatus = item.getString("previousStatus"),
                    previousFavorite = item.getBoolean("previousFavorite"),
                    previousFavoritedAtMillis = if (item.isNull("previousFavoritedAtMillis")) null else item.getLong("previousFavoritedAtMillis"),
                    previousBucketName = if (item.isNull("previousBucketName")) null else item.getString("previousBucketName"),
                    restoreLocation = item.optBoolean("restoreLocation"),
                    previousLocationName = if (item.isNull("previousLocationName")) null else item.getString("previousLocationName"),
                    previousLatitude = if (item.isNull("previousLatitude")) null else item.getDouble("previousLatitude"),
                    previousLongitude = if (item.isNull("previousLongitude")) null else item.getDouble("previousLongitude"),
                    previousGpsScanned = item.optBoolean("previousGpsScanned"),
                    favoriteTouched = item.optBoolean("favoriteTouched"),
                    preserveOrganizationOnUndo = item.optBoolean("preserveOrganizationOnUndo")
                )
            )
        }
    }
}

private fun undoSnapshotFromCleanupAction(action: CleanupSessionActionEntity): UndoSnapshot? = runCatching {
    UndoSnapshot(
        id = action.snapshotId,
        photoStates = deserializePhotoStateBackups(action.photoStatesJson),
        description = action.description,
        actionLabel = action.actionLabel,
        cardKey = action.cardKey,
        cleanerSessionId = action.sessionId,
        undoScope = action.undoScope
    )
}.getOrNull()

private const val PRECOMPUTED_LARGE_PHOTO_THRESHOLD_BYTES = 3_000_000L
private const val FAVORITE_CONSENT_CHUNK_SIZE = 1_000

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
