package com.example.data

import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.location.Geocoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ext.SdkExtensions
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class CompressionPreset(
    val title: String,
    val subtitle: String,
    val jpegQuality: Int,
    val maxLongEdgePx: Int,
    val estimatedSavingsRatio: Float,
    val videoBitrateRatio: Float
) {
    NEAR_LOSSLESS(
        title = "极臻近无损",
        subtitle = "90% JPEG 品质 · 长边最多 4096px · 尽量保留 EXIF",
        jpegQuality = 90,
        maxLongEdgePx = 4096,
        estimatedSavingsRatio = 0.42f,
        videoBitrateRatio = 0.68f
    ),
    BALANCED(
        title = "均衡轻量化",
        subtitle = "长边缩到 2560px · 兼顾高清画质与省空间",
        jpegQuality = 84,
        maxLongEdgePx = 2560,
        estimatedSavingsRatio = 0.62f,
        videoBitrateRatio = 0.50f
    ),
    COMPACT(
        title = "极致省空间",
        subtitle = "长边缩到 1920px · 适合日常浏览，释放最大空间",
        jpegQuality = 76,
        maxLongEdgePx = 1920,
        estimatedSavingsRatio = 0.76f,
        videoBitrateRatio = 0.34f
    )
}

data class CompressedPhotoUpdate(
    val id: Long,
    val newSizeBytes: Long,
    val newWidthPx: Int,
    val newHeightPx: Int,
    val savedBytes: Long,
    val newCompressedPhoto: PhotoItemEntity? = null,
    val journalOperationId: String? = null
)

data class BatchCompressionResult(
    val compressedUpdates: List<CompressedPhotoUpdate>,
    val skippedAlreadyOptimalCount: Int,
    val failedCount: Int,
    val skippedProtectedCount: Int = 0
) {
    val totalSavedBytes: Long
        get() = compressedUpdates.sumOf { it.savedBytes }
}

data class ExifLocationWriteResult(
    val eligibleCount: Int,
    val writtenCount: Int
)

data class LocationPreset(
    val name: String,
    val latitude: Double,
    val longitude: Double
)

val CURATED_LOCATION_PRESETS: List<LocationPreset> = listOf(
    LocationPreset("北京", 39.9042, 116.4074),
    LocationPreset("上海", 31.2304, 121.4737),
    LocationPreset("杭州", 30.2741, 120.1551),
    LocationPreset("成都", 30.5728, 104.0668),
    LocationPreset("深圳", 22.5431, 114.0579),
    LocationPreset("广州", 23.1291, 113.2644),
    LocationPreset("西安", 34.3416, 108.9398),
    LocationPreset("重庆", 29.5630, 106.5516),
    LocationPreset("大理", 25.6065, 100.2679),
    LocationPreset("三亚", 18.2528, 109.5119),
    LocationPreset("香港", 22.3193, 114.1694),
    LocationPreset("东京", 35.6762, 139.6503),
    LocationPreset("京都", 35.0116, 135.7681)
)

data class SameDayLocationMatch(
    val photo: PhotoItemEntity,
    val matchedLocationName: String,
    val matchedLatitude: Double,
    val matchedLongitude: Double,
    val deltaMillis: Long
)

/**
 * Pure heuristic helper that matches unlocated photos against geotagged photos taken within
 * [maxWindowHours] hours (default 24h), picking the chronologically closest geotagged neighbor.
 */
fun inferSameDayLocations(
    targets: List<PhotoItemEntity>,
    allPhotos: List<PhotoItemEntity>,
    maxWindowHours: Int = 24
): List<SameDayLocationMatch> {
    if (targets.isEmpty() || allPhotos.isEmpty()) return emptyList()
    val maxWindowMs = maxWindowHours * 3_600_000L

    val located = allPhotos
        .filter { p ->
            p.photoStatus != PhotoStatus.TRASHED &&
                p.photoStatus != PhotoStatus.PURGED &&
                !p.locationName.isNullOrBlank() &&
                p.latitude != null &&
                p.longitude != null &&
                (abs(p.latitude) > 0.0001 || abs(p.longitude) > 0.0001)
        }
        .sortedBy { it.takenAtMillis }

    if (located.isEmpty()) return emptyList()

    val matches = ArrayList<SameDayLocationMatch>()
    for (target in targets) {
        val ts = target.takenAtMillis
        // Binary search nearest timestamp in sorted geotagged list -> O(N log M)
        var lo = 0
        var hi = located.lastIndex
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (located[mid].takenAtMillis < ts) {
                lo = mid + 1
            } else {
                hi = mid
            }
        }
        var best: PhotoItemEntity? = null
        var bestDelta = Long.MAX_VALUE
        for (idx in (lo - 1)..(lo + 1)) {
            if (idx in located.indices) {
                val cand = located[idx]
                val d = abs(cand.takenAtMillis - ts)
                if (d <= maxWindowMs && d < bestDelta) {
                    bestDelta = d
                    best = cand
                }
            }
        }
        if (best != null && best.latitude != null && best.longitude != null && !best.locationName.isNullOrBlank()) {
            matches += SameDayLocationMatch(
                photo = target,
                matchedLocationName = best.locationName,
                matchedLatitude = best.latitude,
                matchedLongitude = best.longitude,
                deltaMillis = bestDelta
            )
        }
    }
    return matches
}

fun isSafelyCompressibleImage(photo: PhotoItemEntity): Boolean {
    if (photo.isVideo || photo.isLivePhoto || photo.isAnimated) return false
    // Unprobed files may still be undetected embedded-motion photos; an in-place EXIF rewrite
    // (or recompression) would destroy the appended video, so writes wait for the probe.
    if (photo.mediaProbeVersion < com.example.data.MEDIA_PROBE_VERSION) return false
    if (photo.isSample) return true
    return photo.imageFormatKind == ImageFormat.JPEG ||
        (photo.imageFormatKind == ImageFormat.UNKNOWN && photo.mimeType?.equals("image/jpeg", ignoreCase = true) == true)
}


fun isSafelyCompressibleVideo(photo: PhotoItemEntity): Boolean {
    if (!photo.isVideo) return false
    if (photo.isSample) return true
    if (photo.durationMs <= 0L) return false
    return photo.contentUri?.startsWith("content://") == true &&
        photo.mimeType?.startsWith("video/", ignoreCase = true) == true
}

fun isDirectExifWritableImage(photo: PhotoItemEntity): Boolean {
    return isSafelyCompressibleImage(photo) && !photo.isSample
}

/**
 * Handles scoped-storage safe batch image near-lossless compression (preserving EXIF),
 * batch EXIF GPS writing, and forward geocoding for manual location tagging.
 */
class BatchMediaEditor(private val context: Context) {
    internal val compressionArtifacts = MediaStoreCompressionArtifacts(context)

    private fun isPotentiallyExifWritableJpeg(photo: PhotoItemEntity): Boolean {
        if (photo.isVideo || photo.isSample || photo.isLivePhoto || photo.isAnimated) return false
        return photo.imageFormatKind == ImageFormat.JPEG ||
            (photo.imageFormatKind == ImageFormat.UNKNOWN && photo.mimeType?.equals("image/jpeg", ignoreCase = true) == true)
    }

    fun buildSystemWritePendingIntent(photos: List<PhotoItemEntity>): PendingIntent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        // Consent uses a relaxed probe-independent filter: unprobed JPEGs are included so the
        // system grants write access for them; the write path re-verifies each file with an
        // inline probe, so over-consenting is harmless and under-consenting hard-fails writes.
        val uris = photos
            .filter { isPotentiallyExifWritableJpeg(it) && !it.contentUri.isNullOrBlank() && it.contentUri.startsWith("content://") }
            .map { Uri.parse(it.contentUri) }
            .distinct()
        if (uris.isEmpty()) return null
        return runCatching {
            MediaStore.createWriteRequest(context.contentResolver, uris)
        }.getOrNull()
    }

    private fun favoriteCapableUris(photos: List<PhotoItemEntity>): List<Uri> {
        return photos
            .filter { !it.isSample && !it.contentUri.isNullOrBlank() && it.contentUri.startsWith("content://") }
            .map { Uri.parse(it.contentUri) }
            .distinct()
    }

    fun buildSystemFavoritePendingIntent(photos: List<PhotoItemEntity>, value: Boolean): PendingIntent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val uris = favoriteCapableUris(photos)
        if (uris.isEmpty()) return null
        return runCatching {
            MediaStore.createFavoriteRequest(context.contentResolver, uris, value)
        }.getOrNull()
    }

    fun canWriteFavoriteStatusDirectly(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) return true
        return runCatching {
            SdkExtensions.getExtensionVersion(Build.VERSION_CODES.R) >= 16
        }.getOrDefault(false)
    }

    fun writeFavoriteStatusDirectly(photos: List<PhotoItemEntity>, value: Boolean): Boolean {
        if (!canWriteFavoriteStatusDirectly()) return false
        val uris = favoriteCapableUris(photos)
        if (uris.isEmpty()) return true
        return runCatching {
            // Keep the platform and extension guards at the API call sites so
            // Android Lint can prove availability as well as runtime safety.
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA -> {
                    MediaStore.markIsFavoriteStatus(context.contentResolver, uris, value)
                    true
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                    SdkExtensions.getExtensionVersion(Build.VERSION_CODES.R) >= 16 -> {
                    MediaStore.markIsFavoriteStatus(context.contentResolver, uris, value)
                    true
                }
                else -> false
            }
        }.getOrDefault(false)
    }

    suspend fun compressPhotosNearLossless(
        photos: List<PhotoItemEntity>,
        preset: CompressionPreset,
        onProgress: (processed: Int, total: Int, savedBytesSoFar: Long) -> Unit
    ): BatchCompressionResult = compressPhotosWithJournal(photos, preset, null, onProgress)

    internal suspend fun compressPhotosWithJournal(
        photos: List<PhotoItemEntity>,
        preset: CompressionPreset,
        journal: MediaOperationJournal?,
        onProgress: (processed: Int, total: Int, savedBytesSoFar: Long) -> Unit
    ): BatchCompressionResult = withContext(Dispatchers.IO) {
        val mediaTargets = photos.filter {
            if (it.isVideo) isSafelyCompressibleVideo(it) else isSafelyCompressibleImage(it)
        }
        val skippedProtected = photos.size - mediaTargets.size
        val updates = ArrayList<CompressedPhotoUpdate>(mediaTargets.size)
        var skippedOptimal = 0
        var failed = 0
        var processed = 0
        var savedSoFar = 0L

        onProgress(0, mediaTargets.size, 0L)

        for (photo in mediaTargets) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            val outcome = when {
                photo.isSample -> compressSamplePhotoMetadata(photo, preset)
                photo.contentUri?.startsWith("content://") != true -> SingleCompressOutcome.Failed
                photo.isVideo -> compressDeviceVideoSafeCopy(photo, preset, journal)
                else -> compressDevicePhotoSafeCopy(photo, preset, journal)
            }

            when (outcome) {
                is SingleCompressOutcome.Compressed -> {
                    updates += outcome.update
                    savedSoFar += outcome.update.savedBytes
                }
                SingleCompressOutcome.SkippedOptimal -> skippedOptimal++
                SingleCompressOutcome.Failed -> failed++
            }
            processed++
            onProgress(processed, mediaTargets.size, savedSoFar)
        }

        BatchCompressionResult(
            compressedUpdates = updates,
            skippedAlreadyOptimalCount = skippedOptimal,
            failedCount = failed,
            skippedProtectedCount = skippedProtected
        )
    }

    /**
     * Like [isDirectExifWritableImage] but unprobed JPEGs are probed inline, just-in-time:
     * location tagging must not silently skip the EXIF write only because the background
     * probe has not reached the file yet. Embedded-motion positives stay protected; probe
     * IO failures are treated conservatively as unwritable.
     */
    private fun isExifWritableNow(photo: PhotoItemEntity): Boolean {
        if (isDirectExifWritableImage(photo)) return true
        if (photo.isVideo || photo.isSample || photo.isLivePhoto || photo.isAnimated) return false
        if (photo.mediaProbeVersion >= com.example.data.MEDIA_PROBE_VERSION) return false
        val isJpeg = photo.imageFormatKind == ImageFormat.JPEG ||
            (photo.imageFormatKind == ImageFormat.UNKNOWN && photo.mimeType?.equals("image/jpeg", ignoreCase = true) == true)
        if (!isJpeg) return false
        if (photo.contentUri.isNullOrBlank()) return false
        val info = try {
            EmbeddedMotionPhotoDetector(context).detect(
                contentUri = photo.contentUri,
                mimeType = photo.mimeType,
                displayName = photo.caption.takeIf { it.isNotBlank() },
                fileSizeBytes = photo.fileSizeBytes
            )
        } catch (t: Throwable) {
            return false
        }
        return info == null
    }

    /**
     * Writes GPS latitude & longitude into EXIF metadata of real device JPEGs in-place.
     * Returns number of files whose EXIF tags were successfully updated.
     */
    suspend fun writeExifLocationToPhotos(
        updates: List<Pair<PhotoItemEntity, LocationBatchUpdate>>,
        onProgress: (processed: Int, total: Int, written: Int) -> Unit = { _, _, _ -> }
    ): ExifLocationWriteResult = withContext(Dispatchers.IO) {
        val realImages = updates.filter { (photo, loc) ->
            isExifWritableNow(photo) &&
                !photo.contentUri.isNullOrBlank() &&
                photo.contentUri.startsWith("content://") &&
                loc.latitude != null &&
                loc.longitude != null
        }
        var writtenCount = 0
        realImages.forEachIndexed { idx, (photo, loc) ->
            currentCoroutineContext().ensureActive()
            val lat = loc.latitude ?: return@forEachIndexed
            val lon = loc.longitude ?: return@forEachIndexed
            val ok = try {
                val uri = Uri.parse(photo.contentUri)
                context.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                    val exif = ExifInterface(pfd.fileDescriptor)
                    exif.setLatLong(lat, lon)
                    exif.saveAttributes()
                    true
                } ?: false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            if (ok) writtenCount++
            onProgress(idx + 1, realImages.size, writtenCount)
        }
        ExifLocationWriteResult(
            eligibleCount = realImages.size,
            writtenCount = writtenCount
        )
    }

    /**
     * Resolves a user-typed city or landmark name into real coordinates using Android Geocoder,
     * falling back to built-in curated presets if the device is offline.
     */
    suspend fun geocodeLocationQuery(rawQuery: String): ResolvedGeoLocation? = withContext(Dispatchers.IO) {
        val query = rawQuery.trim()
        if (query.isEmpty()) return@withContext null

        // Instant hit against curated preset list
        CURATED_LOCATION_PRESETS.firstOrNull {
            it.name.equals(query, ignoreCase = true) || query.contains(it.name)
        }?.let { preset ->
            return@withContext ResolvedGeoLocation(
                latitude = preset.latitude,
                longitude = preset.longitude,
                locationName = query
            )
        }

        if (!Geocoder.isPresent()) return@withContext null

        runCatching {
            val geocoder = Geocoder(context, Locale.CHINA)
            @Suppress("DEPRECATION")
            val results = geocoder.getFromLocationName(query, 1)
            val first = results?.firstOrNull()
            if (first != null && first.hasLatitude() && first.hasLongitude()) {
                val resolvedName = listOfNotNull(
                    first.locality?.takeIf { it.isNotBlank() },
                    first.subLocality?.takeIf { it.isNotBlank() }
                ).distinct().joinToString(" · ").ifBlank {
                    first.featureName?.takeIf { it.isNotBlank() } ?: query
                }
                ResolvedGeoLocation(
                    latitude = first.latitude,
                    longitude = first.longitude,
                    locationName = if (query.length <= 16) query else resolvedName
                )
            } else {
                null
            }
        }.getOrNull()
    }

    /**
     * Reverse-geocodes a WGS-84 coordinate picked on the map into a human-friendly place name.
     * Falls back to nearby curated preset or formatted coordinates when offline.
     */
    suspend fun reverseGeocodeCoordinates(
        latitude: Double,
        longitude: Double,
        fallbackLabel: String? = null
    ): ResolvedGeoLocation = withContext(Dispatchers.IO) {
        if (Geocoder.isPresent()) {
            val geocoded = runCatching {
                val geocoder = Geocoder(context, Locale.CHINA)
                @Suppress("DEPRECATION")
                val results = geocoder.getFromLocation(latitude, longitude, 1)
                val first = results?.firstOrNull()
                if (first != null) {
                    listOfNotNull(
                        first.locality?.takeIf { it.isNotBlank() },
                        first.subLocality?.takeIf { it.isNotBlank() }
                    ).distinct().joinToString(" · ").ifBlank {
                        first.adminArea?.takeIf { it.isNotBlank() }
                            ?: first.featureName?.takeIf { it.isNotBlank() }
                            ?: first.countryName?.takeIf { it.isNotBlank() }
                    }
                } else {
                    null
                }
            }.getOrNull()
            if (!geocoded.isNullOrBlank()) {
                return@withContext ResolvedGeoLocation(
                    latitude = latitude,
                    longitude = longitude,
                    locationName = geocoded
                )
            }
        }
        val nearestPreset = com.example.ui.domain.SmartLocationInferenceEngine.EXTENDED_OFFLINE_PLACES
            .minByOrNull { preset ->
                com.example.ui.domain.SmartLocationInferenceEngine.haversineMeters(
                    latitude, longitude, preset.latitude, preset.longitude
                )
            }
            ?.takeIf { preset ->
                com.example.ui.domain.SmartLocationInferenceEngine.haversineMeters(
                    latitude, longitude, preset.latitude, preset.longitude
                ) <= 45_000.0
            }
        val resolvedName = nearestPreset?.name
            ?: fallbackLabel?.takeIf { it.isNotBlank() }
            ?: String.format(
                Locale.US,
                "%.2f°%s, %.2f°%s",
                abs(latitude), if (latitude >= 0) "N" else "S",
                abs(longitude), if (longitude >= 0) "E" else "W"
            )
        ResolvedGeoLocation(
            latitude = latitude,
            longitude = longitude,
            locationName = resolvedName
        )
    }

    private sealed interface SingleCompressOutcome {
        data class Compressed(val update: CompressedPhotoUpdate) : SingleCompressOutcome
        data object SkippedOptimal : SingleCompressOutcome
        data object Failed : SingleCompressOutcome
    }

    private fun compressSamplePhotoMetadata(
        photo: PhotoItemEntity,
        preset: CompressionPreset
    ): SingleCompressOutcome {
        val minFloorBytes = 180_000L
        if (photo.fileSizeBytes <= minFloorBytes) {
            return SingleCompressOutcome.SkippedOptimal
        }
        val targetBytes = (photo.fileSizeBytes * (1f - preset.estimatedSavingsRatio))
            .toLong()
            .coerceAtLeast(minFloorBytes)
        if (targetBytes >= photo.fileSizeBytes) {
            return SingleCompressOutcome.SkippedOptimal
        }
        val maxOrigEdge = max(photo.widthPx, photo.heightPx).coerceAtLeast(1)
        val scale = if (maxOrigEdge > preset.maxLongEdgePx) {
            preset.maxLongEdgePx.toFloat() / maxOrigEdge.toFloat()
        } else {
            1f
        }
        val newW = (photo.widthPx * scale).roundToInt().coerceAtLeast(1)
        val newH = (photo.heightPx * scale).roundToInt().coerceAtLeast(1)
        val copyCaption = if (photo.caption.contains("已压缩")) {
            photo.caption
        } else {
            "${photo.caption.ifBlank { "示例照片" }} · 已压缩"
        }
        val newCopy = photo.copy(
            id = 0,
            mediaStoreKey = null,
            fileSizeBytes = targetBytes,
            widthPx = newW,
            heightPx = newH,
            status = PhotoStatus.KEPT.name,
            trashedAtMillis = null,
            trashSource = TrashSource.NONE.name,
            reclaimStage = ReclaimStage.NONE.name,
            systemTrashedAtMillis = null,
            spaceReleaseVerifiedAtMillis = null,
            mediaVisibility = MediaVisibility.VISIBLE.name,
            missingSinceMillis = null,
            missingScanCount = 0,
            lastSeenAtMillis = null,
            contentLabels = "",
            contentLabelVersion = 0,
            mediaProbeVersion = 0,
            caption = copyCaption
        )
        return SingleCompressOutcome.Compressed(
            CompressedPhotoUpdate(
                id = photo.id,
                newSizeBytes = targetBytes,
                newWidthPx = newW,
                newHeightPx = newH,
                savedBytes = (photo.fileSizeBytes - targetBytes).coerceAtLeast(0L),
                newCompressedPhoto = newCopy
            )
        )
    }

    private fun targetVideoBitrate(photo: PhotoItemEntity, preset: CompressionPreset): Int? {
        if (photo.durationMs <= 0L || photo.fileSizeBytes <= 0L) return null
        val totalBitrate = (photo.fileSizeBytes * 8_000L) / photo.durationMs
        val target = (totalBitrate.toDouble() * preset.videoBitrateRatio).toLong() - 128_000L
        return target.coerceIn(450_000L, 12_000_000L).toInt()
    }

    private data class VideoStreamInfo(val width: Int, val height: Int, val durationMs: Long)

    private fun probeVideoInfo(uri: Uri): VideoStreamInfo? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            VideoStreamInfo(
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0,
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0,
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            )
        } finally {
            retriever.release()
        }
    }.getOrNull()

    private suspend fun compressDeviceVideoSafeCopy(
        photo: PhotoItemEntity,
        preset: CompressionPreset,
        journal: MediaOperationJournal?
    ): SingleCompressOutcome {
        val uri = runCatching { Uri.parse(photo.contentUri) }.getOrNull() ?: return SingleCompressOutcome.Failed
        val bitrate = targetVideoBitrate(photo, preset) ?: return SingleCompressOutcome.Failed
        val tempFile = File.createTempFile("swipepp_vcmp_${photo.id}_", ".mp4", context.cacheDir)
        try {
            val transcoded = VideoCompressionEngine(context).transcodeToCache(uri, tempFile, bitrate)
            if (!transcoded) return SingleCompressOutcome.Failed
            val compressedBytes = tempFile.length()
            val transcodedInfo = probeVideoInfo(Uri.fromFile(tempFile))
            val maxDurationDriftMs = max(500L, (photo.durationMs * 0.10).toLong())
            if (transcodedInfo == null || transcodedInfo.durationMs <= 0L ||
                abs(transcodedInfo.durationMs - photo.durationMs) > maxDurationDriftMs
            ) {
                return SingleCompressOutcome.Failed
            }
            if (compressedBytes <= 0L || compressedBytes >= (photo.fileSizeBytes * 0.96).toLong()) {
                return SingleCompressOutcome.SkippedOptimal
            }

            val resolver = context.contentResolver
            val outputInfo = probeVideoInfo(uri)
            val safeBaseName = photo.caption
                .substringBeforeLast('.')
                .replace(Regex("[^A-Za-z0-9_\\-\\u4e00-\\u9fa5]"), "_")
                .take(32)
                .ifBlank { "SwipePP_${photo.id}" }
            val operationId = java.util.UUID.randomUUID().toString()
            val displayName = "${safeBaseName}_vcmp_$operationId.mp4"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.DATE_TAKEN, photo.takenAtMillis)
                put(MediaStore.Video.Media.WIDTH, outputInfo?.width ?: photo.widthPx)
                put(MediaStore.Video.Media.HEIGHT, outputInfo?.height ?: photo.heightPx)
                put(MediaStore.Video.Media.DURATION, outputInfo?.durationMs ?: photo.durationMs)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && photo.isFavorite) {
                    put(MediaStore.MediaColumns.IS_FAVORITE, 1)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val targetFolder = photo.bucketName?.takeIf { it.isNotBlank() } ?: "SwipePP"
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$targetFolder")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }

            journal?.beginCompression(operationId, photo, displayName, "VIDEO_COMPRESSION")
            val newUri = runCatching {
                val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                resolver.insert(collection, values)
            }.getOrNull()
            if (newUri == null) {
                journal?.needsReconciliation(operationId, "MediaStore insert did not return a URI")
                return SingleCompressOutcome.Failed
            }
            val originalRef = MediaStoreMediaRef.parse(uri.toString())
            val targetRef = MediaStoreMediaRef.parse(newUri.toString())
            if (originalRef == null || targetRef == null || originalRef.mayBeSameMedia(targetRef)) {
                journal?.needsReconciliation(operationId, "MediaStore did not return a distinct video URI")
                return SingleCompressOutcome.Failed
            }
            journal?.targetCreated(operationId, newUri.toString())

            suspend fun failCopy(reason: String): SingleCompressOutcome {
                val removed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    runCatching { compressionArtifacts.deleteOwned(newUri.toString(), displayName) }.getOrDefault(false)
                if (removed) journal?.targetRemoved(operationId, newUri.toString(), reason)
                else journal?.needsReconciliation(operationId, reason)
                return SingleCompressOutcome.Failed
            }

            val writeSuccess = runCatching {
                resolver.openOutputStream(newUri, "w")?.use { out ->
                    tempFile.inputStream().use { input -> input.copyTo(out) }
                    out.flush()
                    true
                } ?: false
            }.getOrDefault(false)
            if (!writeSuccess) return failCopy("Compressed video copy write failed")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val published = runCatching {
                    resolver.update(newUri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null) > 0
                }.getOrDefault(false)
                if (!published) return failCopy("Compressed video publication failed")
            }
            val newMediaKey = LocalMediaScanner(context).publishedVideoKey(newUri)
                ?: return failCopy("Compressed video media key unavailable")
            val verified = runCatching {
                val expected = tempFile.inputStream().use { compressionSha256(it) }
                resolver.openInputStream(newUri)?.use { compressionSha256(it).contentEquals(expected) } == true
            }.getOrDefault(false)
            if (!verified) return failCopy("Compressed video content verification failed")
            journal?.fileVerified(operationId, newUri.toString())

            val finalInfo = runCatching { probeVideoInfo(newUri) }.getOrNull() ?: outputInfo
            val suffix = context.getString(R.string.compressed_media_suffix)
            val defaultName = context.getString(R.string.video_default_name)
            val newCopy = photo.copy(
                id = 0,
                mediaStoreKey = newMediaKey,
                retainedCopyBytes = null,
                mimeType = "video/mp4",
                contentUri = newUri.toString(),
                fileSizeBytes = compressedBytes,
                widthPx = finalInfo?.width?.takeIf { it > 0 } ?: photo.widthPx,
                heightPx = finalInfo?.height?.takeIf { it > 0 } ?: photo.heightPx,
                durationMs = finalInfo?.durationMs?.takeIf { it > 0 } ?: photo.durationMs,
                status = PhotoStatus.KEPT.name,
                trashedAtMillis = null,
                trashSource = TrashSource.NONE.name,
                reclaimStage = ReclaimStage.NONE.name,
                systemTrashedAtMillis = null,
                spaceReleaseVerifiedAtMillis = null,
                mediaVisibility = MediaVisibility.VISIBLE.name,
                missingSinceMillis = null,
                missingScanCount = 0,
                lastSeenAtMillis = null,
                contentLabels = "",
                contentLabelVersion = 0,
                mediaProbeVersion = 0,
                caption = if (photo.caption.contains(suffix)) photo.caption else "${photo.caption.ifBlank { defaultName }} · $suffix"
            )
            return SingleCompressOutcome.Compressed(
                CompressedPhotoUpdate(
                    id = photo.id,
                    newSizeBytes = compressedBytes,
                    newWidthPx = newCopy.widthPx,
                    newHeightPx = newCopy.heightPx,
                    savedBytes = (photo.fileSizeBytes - compressedBytes).coerceAtLeast(0L),
                    newCompressedPhoto = newCopy,
                    journalOperationId = operationId.takeIf { journal != null }
                )
            )
        } finally {
            tempFile.delete()
        }
    }

    /**
     * Safe non-destructive compression: writes compressed JPEG + preserved EXIF to a brand-new
     * MediaStore file instead of overwriting the original in place. The original photo is moved
     * into FlipYear's two-stage Trash Vault so the user can always restore the original if needed.
     */
    private suspend fun compressDevicePhotoSafeCopy(
        photo: PhotoItemEntity,
        preset: CompressionPreset,
        journal: MediaOperationJournal?
    ): SingleCompressOutcome {
        val uri = runCatching { Uri.parse(photo.contentUri) }.getOrNull()
            ?: return SingleCompressOutcome.Failed
        val resolver = context.contentResolver

        // 1. Snapshot original EXIF metadata & orientation before decoding
        var savedExifTags = emptyMap<String, String>()
        var orientation = ExifInterface.ORIENTATION_NORMAL
        runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
                val map = HashMap<String, String>(PRESERVED_EXIF_TAGS.size)
                for (tag in PRESERVED_EXIF_TAGS) {
                    val value = exif.getAttribute(tag)
                    if (!value.isNullOrBlank()) {
                        map[tag] = value
                    }
                }
                savedExifTags = map
            }
        }

        // 2. Measure bounds first (OOM-safe decode for 50MP+ photos)
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
        }
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return SingleCompressOutcome.Failed

        var sampleSize = 1
        val rawLongEdge = max(rawW, rawH)
        while ((rawLongEdge / (sampleSize * 2)) >= preset.maxLongEdgePx) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }.getOrNull() ?: return SingleCompressOutcome.Failed

        var workingBitmap: Bitmap = decoded
        try {
            // Apply EXIF rotation so compressed JPEG is stored upright cleanly
            val rotated = applyExifOrientation(workingBitmap, orientation)
            if (rotated !== workingBitmap) {
                workingBitmap.recycle()
                workingBitmap = rotated
            }

            // Precise downscale if long edge still exceeds preset cap
            val curLongEdge = max(workingBitmap.width, workingBitmap.height)
            if (curLongEdge > preset.maxLongEdgePx) {
                val ratio = preset.maxLongEdgePx.toFloat() / curLongEdge.toFloat()
                val targetW = (workingBitmap.width * ratio).roundToInt().coerceAtLeast(1)
                val targetH = (workingBitmap.height * ratio).roundToInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(workingBitmap, targetW, targetH, true)
                if (scaled !== workingBitmap) {
                    workingBitmap.recycle()
                    workingBitmap = scaled
                }
            }

            val finalW = workingBitmap.width
            val finalH = workingBitmap.height

            // 3. Compress into a temporary cache file so we can preserve EXIF & check exact final byte size
            val tempFile = File.createTempFile("swipepp_cmp_${photo.id}_", ".jpg", context.cacheDir)
            try {
                FileOutputStream(tempFile).use { fos ->
                    val ok = workingBitmap.compress(Bitmap.CompressFormat.JPEG, preset.jpegQuality, fos)
                    if (!ok) return SingleCompressOutcome.Failed
                }

                // Restore EXIF tags (normalize orientation to NORMAL since pixels are upright)
                if (savedExifTags.isNotEmpty()) {
                    val exifWritten = runCatching {
                        val outExif = ExifInterface(tempFile)
                        for ((tag, value) in savedExifTags) {
                            outExif.setAttribute(tag, value)
                        }
                        outExif.setAttribute(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL.toString()
                        )
                        outExif.saveAttributes()
                    }.isSuccess
                    if (!exifWritten) return SingleCompressOutcome.Failed
                }

                val compressedBytes = tempFile.length()
                // Strict safety guard: never write if compressed output isn't at least 4% smaller
                if (compressedBytes <= 0L || compressedBytes >= (photo.fileSizeBytes * 0.96).toLong()) {
                    return SingleCompressOutcome.SkippedOptimal
                }

                // 4. Insert a brand-new MediaStore JPEG file (original remains untouched & recoverable)
                val safeBaseName = photo.caption
                    .substringBeforeLast('.')
                    .replace(Regex("[^A-Za-z0-9_\\-\u4e00-\u9fa5]"), "_")
                    .take(32)
                    .ifBlank { "SwipePP_${photo.id}" }
                val operationId = java.util.UUID.randomUUID().toString()
                val displayName = "${safeBaseName}_cmp_$operationId.jpg"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.DATE_TAKEN, photo.takenAtMillis)
                    put(MediaStore.Images.Media.WIDTH, finalW)
                    put(MediaStore.Images.Media.HEIGHT, finalH)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && photo.isFavorite) {
                        put(MediaStore.MediaColumns.IS_FAVORITE, 1)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val targetFolder = photo.bucketName?.takeIf { it.isNotBlank() } ?: "SwipePP"
                        put(
                            MediaStore.Images.Media.RELATIVE_PATH,
                            "${Environment.DIRECTORY_PICTURES}/$targetFolder"
                        )
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }

                journal?.beginCompression(operationId, photo, displayName)
                val newUri = runCatching {
                    val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    resolver.insert(collection, values)
                }.getOrNull()
                if (newUri == null) {
                    journal?.needsReconciliation(operationId, "MediaStore insert did not return a URI")
                    return SingleCompressOutcome.Failed
                }
                val originalRef = MediaStoreMediaRef.parse(uri.toString())
                val targetRef = MediaStoreMediaRef.parse(newUri.toString())
                if (originalRef == null || targetRef == null || originalRef.mayBeSameMedia(targetRef)) {
                    journal?.needsReconciliation(operationId, "MediaStore did not return a distinct image URI")
                    return SingleCompressOutcome.Failed
                }
                journal?.targetCreated(operationId, newUri.toString())

                suspend fun failCopy(reason: String): SingleCompressOutcome {
                    val removed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        runCatching { compressionArtifacts.deleteOwned(newUri.toString(), displayName) }.getOrDefault(false)
                    if (removed) {
                        journal?.targetRemoved(operationId, newUri.toString(), reason)
                    } else {
                        journal?.needsReconciliation(operationId, reason)
                    }
                    return SingleCompressOutcome.Failed
                }

                val writeSuccess = runCatching {
                    resolver.openOutputStream(newUri, "w")?.use { out ->
                        tempFile.inputStream().use { input ->
                            input.copyTo(out)
                        }
                        out.flush()
                        true
                    } ?: false
                }.getOrDefault(false)

                if (!writeSuccess) return failCopy("Compressed copy write failed")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val published = runCatching {
                        val doneValues = ContentValues().apply {
                            put(MediaStore.Images.Media.IS_PENDING, 0)
                        }
                        resolver.update(newUri, doneValues, null, null) > 0
                    }.getOrDefault(false)
                    if (!published) return failCopy("Compressed copy publication failed")
                }

                val newMediaKey = LocalMediaScanner(context).publishedImageKey(newUri)
                if (newMediaKey == null) return failCopy("Compressed copy media key unavailable")
                val verified = runCatching {
                    val expected = tempFile.inputStream().use { compressionSha256(it) }
                    resolver.openInputStream(newUri)?.use {
                        compressionSha256(it).contentEquals(expected)
                    } == true
                }.getOrDefault(false)
                if (!verified) return failCopy("Compressed copy content verification failed")
                journal?.fileVerified(operationId, newUri.toString())
                val newCopy = photo.copy(
                    id = 0,
                    mediaStoreKey = newMediaKey,
                    retainedCopyBytes = null,
                    mimeType = "image/jpeg",
                    imageFormat = ImageFormat.JPEG.name,
                    isAnimated = false,
                    motionPhotoType = MotionPhotoType.NONE.name,
                    motionVideoUri = null,
                    motionVideoDurationMs = 0L,
                    motionVideoOffset = null,
                    motionVideoLength = null,
                    pairedMediaStoreKey = null,
                    contentUri = newUri.toString(),
                    fileSizeBytes = compressedBytes,
                    widthPx = finalW,
                    heightPx = finalH,
                    status = PhotoStatus.KEPT.name,
                    trashedAtMillis = null,
                    trashSource = TrashSource.NONE.name,
                    reclaimStage = ReclaimStage.NONE.name,
                    systemTrashedAtMillis = null,
                    spaceReleaseVerifiedAtMillis = null,
                    mediaVisibility = MediaVisibility.VISIBLE.name,
                    missingSinceMillis = null,
                    missingScanCount = 0,
                    lastSeenAtMillis = null,
                    contentLabels = "",
                    contentLabelVersion = 0,
                    mediaProbeVersion = 0,
                    isBestInStack = photo.isBestInStack,
                    caption = if (photo.caption.contains("已压缩")) photo.caption else "${photo.caption.ifBlank { "照片" }} · 已压缩"
                )

                return SingleCompressOutcome.Compressed(
                    CompressedPhotoUpdate(
                        id = photo.id,
                        newSizeBytes = compressedBytes,
                        newWidthPx = finalW,
                        newHeightPx = finalH,
                        savedBytes = (photo.fileSizeBytes - compressedBytes).coerceAtLeast(0L),
                        newCompressedPhoto = newCopy,
                        journalOperationId = operationId.takeIf { journal != null }
                    )
                )
            } finally {
                tempFile.delete()
            }
        } finally {
            if (!workingBitmap.isRecycled) {
                workingBitmap.recycle()
            }
        }
    }

    private fun compressionSha256(input: java.io.InputStream): ByteArray {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read > 0) digest.update(buffer, 0, read)
        }
        return digest.digest()
    }

    private fun applyExifOrientation(source: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return source
        }
        return runCatching {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        }.getOrDefault(source)
    }

    companion object {
        private val PRESERVED_EXIF_TAGS = listOf(
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
            ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_LENS_MODEL,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
            ExifInterface.TAG_FOCAL_LENGTH,
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP,
            ExifInterface.TAG_GPS_DATESTAMP
        )
    }
}
