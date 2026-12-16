package com.example.work

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.BatchMediaEditor
import com.example.data.FlipYearDatabase
import com.example.data.LibraryPreferenceKeys
import com.example.data.LibraryPrivacyPreferences
import com.example.data.LocalMediaScanner
import com.example.data.MediaAccessLevel
import com.example.data.PhotoRepository
import com.example.data.smarttag.SmartTagAnalyzer
import com.example.data.smarttag.SmartTaggingPipeline
import com.example.data.subjectcluster.MobileFaceEmbedder
import com.example.data.subjectcluster.SubjectClusteringPipeline
import com.example.data.subjectcluster.SubjectEmbeddingCrypto
import com.example.data.textindex.MlKitPhotoTextRecognizer
import com.example.data.textindex.OCR_DECODE_TARGET_MAX_DIM
import com.example.data.textindex.PhotoTextIndexingPipeline
import com.example.data.textindex.SharedPreferencesPhotoTextFailureStore
import com.example.ui.components.resolveSampleDrawable
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

internal enum class LibraryIndexingPhase {
    MEDIA_SYNC,
    MEDIA_PROBE,
    GPS,
    SMART_TAGS,
    SUBJECT_CLUSTERS,
    OCR_TEXT
}

internal enum class LibraryIndexingRunStatus {
    SUCCESS,
    RETRY
}

internal data class LibraryIndexingProgress(
    val phase: LibraryIndexingPhase,
    val processed: Int,
    val total: Int
)

internal data class LibraryIndexingRunResult(
    val status: LibraryIndexingRunStatus,
    val failedPhases: List<LibraryIndexingPhase>
)

internal interface LibraryIndexingOperations {
    fun mediaAccessLevel(): MediaAccessLevel
    suspend fun recoverInterruptedOperations()
    suspend fun syncMedia()
    suspend fun backfillMediaProbe(onProgress: (processed: Int, total: Int) -> Unit)
    suspend fun backfillGps(onProgress: (processed: Int, total: Int) -> Unit)
    suspend fun indexSmartTags(onProgress: (processed: Int, total: Int) -> Unit)
    suspend fun indexSubjectClusters(onProgress: (processed: Int, total: Int) -> Unit)
    suspend fun indexPhotoText(onProgress: (processed: Int, total: Int) -> Unit)
}

/**
 * Runs the already-incremental indexing passes in one WorkManager-friendly sequence.
 * Every phase is independently resumable from Room state, so a retry never restarts media
 * that was already committed before process death or a system-imposed worker stop.
 */
internal class LibraryIndexingRunner(
    private val operations: LibraryIndexingOperations,
    private val onProgress: (LibraryIndexingProgress) -> Unit = {}
) {
    suspend fun run(): LibraryIndexingRunResult {
        val failedPhases = ArrayList<LibraryIndexingPhase>()
        val access = operations.mediaAccessLevel()

        suspend fun attempt(
            phase: LibraryIndexingPhase,
            block: suspend () -> Unit
        ) {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "background indexing phase failed: $phase", error)
                failedPhases.add(phase)
            }
        }

        if (access != MediaAccessLevel.NONE) {
            attempt(LibraryIndexingPhase.MEDIA_SYNC) {
                operations.recoverInterruptedOperations()
                operations.syncMedia()
            }
            attempt(LibraryIndexingPhase.MEDIA_PROBE) {
                operations.backfillMediaProbe { processed, total ->
                    onProgress(LibraryIndexingProgress(LibraryIndexingPhase.MEDIA_PROBE, processed, total))
                }
            }
            attempt(LibraryIndexingPhase.GPS) {
                operations.backfillGps { processed, total ->
                    onProgress(LibraryIndexingProgress(LibraryIndexingPhase.GPS, processed, total))
                }
            }
        }

        attempt(LibraryIndexingPhase.SMART_TAGS) {
            operations.indexSmartTags { processed, total ->
                onProgress(LibraryIndexingProgress(LibraryIndexingPhase.SMART_TAGS, processed, total))
            }
        }

        attempt(LibraryIndexingPhase.SUBJECT_CLUSTERS) {
            operations.indexSubjectClusters { processed, total ->
                onProgress(LibraryIndexingProgress(LibraryIndexingPhase.SUBJECT_CLUSTERS, processed, total))
            }
        }

        attempt(LibraryIndexingPhase.OCR_TEXT) {
            operations.indexPhotoText { processed, total ->
                onProgress(LibraryIndexingProgress(LibraryIndexingPhase.OCR_TEXT, processed, total))
            }
        }

        return LibraryIndexingRunResult(
            status = if (failedPhases.isEmpty()) LibraryIndexingRunStatus.SUCCESS else LibraryIndexingRunStatus.RETRY,
            failedPhases = failedPhases
        )
    }

    private companion object {
        const val TAG = "LibraryIndexingRunner"
    }
}

private class AndroidLibraryIndexingOperations(
    private val context: Context
) : LibraryIndexingOperations {
    private val database = FlipYearDatabase.getInstance(context)
    private val dao = database.flipYearDao()
    private val scanner = LocalMediaScanner(context)
    private val batchEditor = BatchMediaEditor(context)
    private val repository = PhotoRepository(
        dao = dao,
        scanner = scanner,
        batchEditor = batchEditor,
        cleanupStreakPrefs = context.getSharedPreferences(LibraryPreferenceKeys.CLEANUP_PROGRESS_PREFS, Context.MODE_PRIVATE)
    )
    private val systemSyncPrefs = context.getSharedPreferences(LibraryPreferenceKeys.SYSTEM_SYNC_PREFS, Context.MODE_PRIVATE)
    private val privacyPreferences = LibraryPrivacyPreferences(context)
    private val analyzerLazy = lazy { SmartTagAnalyzer(context) }
    private val analyzer by analyzerLazy
    private val smartTagPipeline by lazy {
        SmartTaggingPipeline(
            dao = dao,
            analyzer = analyzer,
            drawableResolver = { name -> resolveSampleDrawable(name).takeIf { it != 0 } }
        )
    }
    private val faceEmbedderLazy = lazy { MobileFaceEmbedder(context) }
    private val subjectClusterPipeline by lazy {
        SubjectClusteringPipeline(
            dao = dao,
            decodeBitmap = { photo ->
                analyzer.decodeBitmapFor(
                    photo,
                    drawableResolver = { name -> resolveSampleDrawable(name).takeIf { it != 0 } },
                    targetMaxDim = 768
                )
            },
            embedSubject = analyzer::embedSubject,
            detectPersons = faceEmbedderLazy.value::embedFaces,
            ensureEmbeddingModelReady = analyzer::ensureVisionModelReady,
            encodeCentroid = SubjectEmbeddingCrypto::encrypt,
            decodeCentroid = SubjectEmbeddingCrypto::decrypt
        )
    }
    private val recognizerLazy = lazy { MlKitPhotoTextRecognizer() }
    private val recognizer by recognizerLazy
    private val photoTextPipeline by lazy {
        PhotoTextIndexingPipeline(
            dao = dao,
            decodeBitmap = { photo ->
                analyzer.decodeBitmapFor(
                    photo,
                    drawableResolver = { name -> resolveSampleDrawable(name).takeIf { it != 0 } },
                    targetMaxDim = OCR_DECODE_TARGET_MAX_DIM
                )
            },
            recognizeText = { bitmap -> recognizer.recognize(bitmap) },
            failureStore = SharedPreferencesPhotoTextFailureStore(context),
            probeRecognizer = {
                val probeBitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                try {
                    recognizer.recognize(probeBitmap) != null
                } finally {
                    probeBitmap.recycle()
                }
            }
        )
    }

    override fun mediaAccessLevel(): MediaAccessLevel = repository.checkMediaAccess()

    private fun preserveLocalFavorites(): Boolean {
        val systemFavoritesSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val migrationComplete = systemSyncPrefs.getBoolean(LibraryPreferenceKeys.SYSTEM_FAVORITE_MIGRATION_DONE, false)
        return !systemFavoritesSupported || !migrationComplete
    }

    override suspend fun recoverInterruptedOperations() {
        repository.reconcileInterruptedCompressionOperations()
        repository.reconcileSystemTrashReleases()
    }

    override suspend fun syncMedia() {
        repository.syncLocalDeviceMedia(preserveLocalFavorites = preserveLocalFavorites())
    }

    override suspend fun backfillMediaProbe(onProgress: (processed: Int, total: Int) -> Unit) {
        repository.backfillMediaProbe(onProgress)
    }

    override suspend fun backfillGps(onProgress: (processed: Int, total: Int) -> Unit) {
        repository.backfillAllMissingGpsLocations { processed, total, _ ->
            onProgress(processed, total)
        }
    }

    override suspend fun indexSmartTags(onProgress: (processed: Int, total: Int) -> Unit) {
        if (!privacyPreferences.isSmartTagIndexingEnabled()) {
            onProgress(0, 0)
            return
        }
        smartTagPipeline.runPending(
            includeDevice = repository.checkMediaAccess() != MediaAccessLevel.NONE,
            shouldContinue = privacyPreferences::isSmartTagIndexingEnabled
        ) { progress ->
            onProgress(progress.attempted, progress.total)
        }
    }

    override suspend fun indexSubjectClusters(onProgress: (processed: Int, total: Int) -> Unit) {
        if (!privacyPreferences.isSmartTagIndexingEnabled()) {
            onProgress(0, 0)
            return
        }
        subjectClusterPipeline.runPending(
            includeDevice = repository.checkMediaAccess() != MediaAccessLevel.NONE,
            shouldContinue = privacyPreferences::isSmartTagIndexingEnabled
        ) { progress ->
            onProgress(progress.processed, progress.total)
        }
    }

    override suspend fun indexPhotoText(onProgress: (processed: Int, total: Int) -> Unit) {
        if (!privacyPreferences.isOcrTextIndexingEnabled()) {
            onProgress(0, 0)
            return
        }
        photoTextPipeline.runPending(
            includeDevice = repository.checkMediaAccess() != MediaAccessLevel.NONE,
            shouldContinue = privacyPreferences::isOcrTextIndexingEnabled
        ) { progress ->
            onProgress(progress.attempted, progress.total)
        }
    }

    fun close() {
        if (analyzerLazy.isInitialized()) analyzer.close()
        if (faceEmbedderLazy.isInitialized()) faceEmbedderLazy.value.close()
        if (recognizerLazy.isInitialized()) recognizer.close()
    }
}

/**
 * Persistent backstop for media indexing. The interactive ViewModel still starts indexing
 * immediately for responsive UI; this worker uses the same committed Room cursors to finish
 * or resume work after process death, and its periodic form discovers newly added media.
 */
class LibraryIndexingWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val operations = AndroidLibraryIndexingOperations(applicationContext)
        return try {
            val runner = LibraryIndexingRunner(operations) { progress ->
                setProgressAsync(
                    workDataOf(
                        KEY_PROGRESS_PHASE to progress.phase.name,
                        KEY_PROGRESS_PROCESSED to progress.processed,
                        KEY_PROGRESS_TOTAL to progress.total
                    )
                )
            }
            val result = runner.run()
            if (result.status == LibraryIndexingRunStatus.SUCCESS) {
                Result.success()
            } else if (runAttemptCount < MAX_WORK_RETRIES) {
                Result.retry()
            } else {
                Result.failure(
                    workDataOf(KEY_FAILED_PHASES to result.failedPhases.joinToString(",") { it.name })
                )
            }
        } finally {
            operations.close()
        }
    }

    companion object {
        const val KEY_FAILED_PHASES = "failed_phases"
        const val KEY_PROGRESS_PHASE = "progress_phase"
        const val KEY_PROGRESS_PROCESSED = "progress_processed"
        const val KEY_PROGRESS_TOTAL = "progress_total"
        const val PERIODIC_WORK_NAME = "library_maintenance_periodic"
        const val BACKSTOP_WORK_NAME = "library_indexing_backstop"
        private const val MAX_WORK_RETRIES = 4

        fun enqueuePeriodicMaintenance(context: Context) {
            val request = PeriodicWorkRequestBuilder<LibraryIndexingWorker>(12, TimeUnit.HOURS)
                .setInitialDelay(12, TimeUnit.HOURS)
                .setConstraints(backgroundConstraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun enqueueIndexingBackstop(context: Context) {
            val request = indexingRequest()
                .setInitialDelay(10, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                BACKSTOP_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }

        /** Starts the resumable indexing pass immediately, replacing stale failed/enqueued backstop work. */
        fun enqueueIndexingNow(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                BACKSTOP_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                indexingRequest().build()
            )
        }

        private fun indexingRequest() = OneTimeWorkRequestBuilder<LibraryIndexingWorker>()
            .setConstraints(backgroundConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)

        private fun backgroundConstraints(): Constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()
    }
}
