package com.example.data

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

enum class PhotoStatus {
    UNREVIEWED,
    KEPT,
    TRASHED,
    PURGED
}

enum class MediaVisibility {
    VISIBLE,
    TEMPORARILY_INACCESSIBLE,
    MISSING_GRACE,
    CONFIRMED_REMOVED
}

enum class ReclaimStage {
    NONE,
    APP_STAGED,
    SYSTEM_TRASH_PENDING,
    FREED_CONFIRMED,
    UNKNOWN
}

enum class TrashSource {
    NONE,
    USER,
    COMPRESSION_ORIGINAL
}

enum class MediaType {
    IMAGE,
    VIDEO
}

enum class ImageFormat {
    JPEG,
    PNG,
    GIF,
    WEBP,
    HEIC,
    AVIF,
    RAW,
    UNKNOWN
}

enum class MediaSubtype {
    STANDARD,
    CAMERA,
    SCREENSHOT,
    LONG_SCREENSHOT,
    SCREEN_RECORD,
    DOCUMENT,
    CHAT_SAVE,
    DOWNLOAD
}

enum class MotionPhotoType {
    NONE,
    EMBEDDED,
    PAIRED
}

@Immutable
@Entity(
    tableName = "photos",
    indices = [
        Index(value = ["mediaStoreKey"], unique = true),
        Index(value = ["status", "takenAtMillis"]),
        Index(value = ["year", "month", "status"]),
        Index(value = ["isSample", "gpsScanned", "status"]),
        Index(value = ["burstGroupId"])
    ]
)
data class PhotoItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mediaStoreKey: String? = null, // volume | typed ID | volume version | identity token
    val mediaType: String = MediaType.IMAGE.name,
    val durationMs: Long = 0L,
    val mimeType: String? = null,
    val imageFormat: String = ImageFormat.UNKNOWN.name,
    val mediaSubtype: String = MediaSubtype.STANDARD.name,
    val isAnimated: Boolean = false,
    val motionPhotoType: String = MotionPhotoType.NONE.name,
    val motionVideoUri: String? = null,
    val motionVideoDurationMs: Long = 0L,
    val motionVideoOffset: Long? = null,
    val motionVideoLength: Long? = null,
    val pairedMediaStoreKey: String? = null,
    val year: Int,
    val month: Int, // 1..12
    val day: Int,   // 1..31
    val takenAtMillis: Long,
    val fileSizeBytes: Long,
    val widthPx: Int,
    val heightPx: Int,
    val drawableName: String? = null,
    val contentUri: String? = null,
    val status: String = PhotoStatus.UNREVIEWED.name,
    val isFavorite: Boolean = false,
    val favoritedAtMillis: Long? = null,
    val burstGroupId: String? = null,
    val qualityScore: Int = 85,
    val isBestInStack: Boolean = false,
    val bestInStackUserPinned: Boolean = false,
    val visualVariant: String = "CRISP",
    val caption: String = "",
    val bucketName: String? = null,
    val locationName: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val trashedAtMillis: Long? = null,
    val trashSource: String = TrashSource.NONE.name,
    val mediaVisibility: String = MediaVisibility.VISIBLE.name,
    val lastSeenAtMillis: Long? = null,
    val missingSinceMillis: Long? = null,
    val missingScanCount: Int = 0,
    val reclaimStage: String = ReclaimStage.NONE.name,
    val systemTrashedAtMillis: Long? = null,
    val spaceReleaseVerifiedAtMillis: Long? = null,
    val retainedCopyBytes: Long? = null,
    val isSample: Boolean = true,
    val gpsScanned: Boolean = false,
    val contentLabels: String = "",
    val contentLabelVersion: Int = 0,
    val ocrReceiptScore: Int = 0,
    val isPrivate: Boolean = false,
    // Version of the media probe pass (embedded motion photo / animated WebP detection).
    // Rows behind the current version are (re-)probed in the background; scan-time inserts
    // and metadata updates reset it to 0.
    val mediaProbeVersion: Int = 0
) {
    // Zero-allocation fast lookup (avoids PhotoStatus.valueOf + runCatching overhead across 10k+ rows)
    val photoStatus: PhotoStatus
        get() = when (status) {
            "UNREVIEWED" -> PhotoStatus.UNREVIEWED
            "KEPT" -> PhotoStatus.KEPT
            "TRASHED" -> PhotoStatus.TRASHED
            "PURGED" -> PhotoStatus.PURGED
            else -> PhotoStatus.UNREVIEWED
        }

    val mediaVisibilityKind: MediaVisibility
        get() = MediaVisibility.entries.firstOrNull { it.name == mediaVisibility } ?: MediaVisibility.VISIBLE

    val reclaimStageKind: ReclaimStage
        get() = ReclaimStage.entries.firstOrNull { it.name == reclaimStage } ?: ReclaimStage.NONE

    val isVideo: Boolean
        get() = mediaType == MediaType.VIDEO.name

    val imageFormatKind: ImageFormat
        get() = ImageFormat.entries.firstOrNull { it.name == imageFormat } ?: ImageFormat.UNKNOWN

    val mediaSubtypeKind: MediaSubtype
        get() = MediaSubtype.entries.firstOrNull { it.name == mediaSubtype } ?: MediaSubtype.STANDARD

    val motionPhotoKind: MotionPhotoType
        get() = MotionPhotoType.entries.firstOrNull { it.name == motionPhotoType } ?: MotionPhotoType.NONE

    val trashSourceKind: TrashSource
        get() = TrashSource.entries.firstOrNull { it.name == trashSource } ?: TrashSource.NONE

    val isLivePhoto: Boolean
        get() = !isVideo && motionPhotoKind != MotionPhotoType.NONE && !motionVideoUri.isNullOrBlank()

    val physicalMediaUris: List<String>
        get() = buildList {
            contentUri?.takeIf { it.isNotBlank() }?.let { add(it) }
            if (motionPhotoKind == MotionPhotoType.PAIRED) {
                motionVideoUri?.takeIf { it.isNotBlank() && it != contentUri }?.let { add(it) }
            }
        }
}

/** An old compression original without copy evidence has no provable net savings. */
internal val PhotoItemEntity.netReleaseBytes: Long
    get() = when {
        isSample -> 0L
        retainedCopyBytes != null -> (fileSizeBytes - retainedCopyBytes).coerceAtLeast(0)
        trashSourceKind == TrashSource.COMPRESSION_ORIGINAL -> 0L
        else -> fileSizeBytes.coerceAtLeast(0)
    }

data class CompressionEstimate(val bytes: Long, val count: Int)

@Entity(tableName = "vault_selection", primaryKeys = ["operationId", "photoId"])
data class VaultSelectionEntity(
    val operationId: String,
    val photoId: Long,
    val mediaStoreKey: String?,
    val stagedAtMillis: Long?,
    val consent: String = "AWAITING",
    val resolved: Boolean = false
) {
    fun matches(row: PhotoItemEntity) = row.id == photoId && row.mediaStoreKey == mediaStoreKey &&
        row.trashedAtMillis == stagedAtMillis && row.photoStatus == PhotoStatus.TRASHED && row.canPurge
}

val PhotoItemEntity.canPurge: Boolean
    get() = motionPhotoKind != MotionPhotoType.PAIRED && (isSample || contentUri?.startsWith("content://") == true)

enum class RecommendationFeedbackAction {
    NOT_INTERESTED,
    ACCEPTED
}

@Entity(tableName = "recommendation_feedback")
data class RecommendationFeedbackEntity(
    @PrimaryKey val photoId: Long,
    val action: String,
    val createdAtMillis: Long
)

@Entity(tableName = "device_favorite_timestamps")
data class DeviceFavoriteTimestampEntity(
    @PrimaryKey val mediaStoreKey: String,
    val favoritedAtMillis: Long,
    val takenAtMillis: Long,
    val fileSizeBytes: Long
)

enum class SimilarityGroupCategory(val storageKey: String) {
    EXACT_DUPLICATE("EXACT_DUPLICATE"),
    SAME_SCENE_RETAKE("SAME_SCENE_RETAKE"),
    VISUAL_LOOKALIKE("VISUAL_LOOKALIKE");

    companion object {
        fun fromStorageKey(key: String?): SimilarityGroupCategory =
            entries.firstOrNull { it.storageKey == key } ?: SAME_SCENE_RETAKE
    }
}

enum class SimilarityEngineSource(val storageKey: String) {
    FINGERPRINT_ONLY("FINGERPRINT_ONLY"),
    HYBRID_CLIP("HYBRID_CLIP"),
    CLIP_ONLY("CLIP_ONLY");

    companion object {
        fun fromStorageKey(key: String?): SimilarityEngineSource =
            entries.firstOrNull { it.storageKey == key } ?: FINGERPRINT_ONLY
    }
}

enum class SimilaritySensitivity(val storageKey: String) {
    STRICT("STRICT"),
    BALANCED("BALANCED"),
    RELAXED("RELAXED");

    companion object {
        fun fromStorageKey(key: String?): SimilaritySensitivity =
            entries.firstOrNull { it.storageKey == key } ?: BALANCED
    }
}

@Entity(tableName = "photo_visual_fingerprints")
data class PhotoVisualFingerprintEntity(
    @PrimaryKey val photoId: Long,
    val sourceSignature: String,
    val dHash64: Long,
    val aHash64: Long,
    val colorSignature: ByteArray,
    val aspectMilli: Int,
    val fingerprintVersion: Int,
    val updatedAtMillis: Long
) {
    override fun equals(other: Any?): Boolean =
        other is PhotoVisualFingerprintEntity &&
            other.photoId == photoId &&
            other.dHash64 == dHash64 &&
            other.aHash64 == aHash64 &&
            other.aspectMilli == aspectMilli &&
            other.fingerprintVersion == fingerprintVersion &&
            other.colorSignature.contentEquals(colorSignature)

    override fun hashCode(): Int {
        var result = photoId.hashCode()
        result = 31 * result + dHash64.hashCode()
        result = 31 * result + aHash64.hashCode()
        result = 31 * result + colorSignature.contentHashCode()
        result = 31 * result + aspectMilli
        result = 31 * result + fingerprintVersion
        return result
    }
}

@Entity(tableName = "similarity_groups")
data class SimilarityGroupEntity(
    @PrimaryKey val groupId: String,
    val algorithmVersion: Int,
    val representativePhotoId: Long,
    val photoIdsCsv: String,
    val photoCount: Int,
    val totalBytes: Long,
    val updatedAtMillis: Long,
    @ColumnInfo(defaultValue = "'SAME_SCENE_RETAKE'") val groupCategory: String = SimilarityGroupCategory.SAME_SCENE_RETAKE.storageKey,
    @ColumnInfo(defaultValue = "''") val bestReasonSummary: String = "",
    @ColumnInfo(defaultValue = "0") val reclaimableBytes: Long = 0L,
    @ColumnInfo(defaultValue = "'CLIP_ONLY'") val engineSource: String = SimilarityEngineSource.CLIP_ONLY.storageKey
) {
    val categoryKind: SimilarityGroupCategory
        get() = SimilarityGroupCategory.fromStorageKey(groupCategory)

    val engineSourceKind: SimilarityEngineSource
        get() = SimilarityEngineSource.fromStorageKey(engineSource)
}

@Entity(
    tableName = "similarity_edges",
    primaryKeys = ["groupId", "firstPhotoId", "secondPhotoId"]
)
data class SimilarityEdgeEntity(
    val groupId: String,
    val firstPhotoId: Long,
    val secondPhotoId: Long,
    val score: Float
)


@Entity(tableName = "subject_clusters")
data class SubjectClusterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val centroidFp16: ByteArray,
    val coverPhotoId: Long? = null,
    val itemCount: Int = 0,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    override fun equals(other: Any?): Boolean = other is SubjectClusterEntity && other.id == id
    override fun hashCode(): Int = id.hashCode()
}

@Entity(
    tableName = "subject_cluster_members",
    primaryKeys = ["clusterId", "photoId"],
    indices = [Index(value = ["photoId"])]
)
data class SubjectClusterMemberEntity(
    val clusterId: Long,
    val photoId: Long,
    val score: Float,
    val faceIndex: Int,
    val updatedAtMillis: Long
)

@Entity(tableName = "subject_photo_index")
data class SubjectPhotoIndexEntity(
    @PrimaryKey val photoId: Long,
    val subjectVersion: Int,
    val scannedAtMillis: Long
)

enum class SubjectKind { PERSON, PET }

@Entity(tableName = "photo_embeddings")
data class PhotoEmbeddingEntity(
    @PrimaryKey val photoId: Long,
    val embeddingFp16: ByteArray,
    val updatedAtMillis: Long
) {
    override fun equals(other: Any?): Boolean =
        other is PhotoEmbeddingEntity && other.photoId == photoId

    override fun hashCode(): Int = photoId.hashCode()
}

@Entity(
    tableName = "photo_text_index",
    indices = [Index(value = ["mediaStoreKey"])]
)
data class PhotoTextIndexEntity(
    @PrimaryKey val photoId: Long,
    val mediaStoreKey: String?,
    val sourceSignature: String,
    val ocrText: String,
    val ocrVersion: Int,
    val updatedAtMillis: Long
)

@Fts4
@Entity(tableName = "photo_text_fts")
data class PhotoTextFtsEntity(
    @PrimaryKey @ColumnInfo(name = "rowid") val rowId: Long,
    val searchText: String
)

data class PhotoTextBatchUpdate(
    val photo: PhotoItemEntity,
    val ocrText: String,
    val receiptScore: Int
)

data class SmartTagBatchUpdate(
    val id: Long,
    val labelsCsv: String,
    val expectedSource: PhotoItemEntity? = null,
    val qualityScore: Int? = null,
    val visualVariant: String? = null
)

/** Compare the content identity, not mutable UI decisions such as favorites. */
internal fun PhotoItemEntity.sameIndexSource(other: PhotoItemEntity): Boolean =
    id == other.id && mediaStoreKey == other.mediaStoreKey && contentUri == other.contentUri &&
        drawableName == other.drawableName && isSample == other.isSample &&
        takenAtMillis == other.takenAtMillis && fileSizeBytes == other.fileSizeBytes &&
        widthPx == other.widthPx && heightPx == other.heightPx && mimeType == other.mimeType &&
        durationMs == other.durationMs

internal fun PhotoItemEntity.ocrSourceSignature(): String = listOf(
    mediaStoreKey.orEmpty(),
    contentUri.orEmpty(),
    drawableName.orEmpty(),
    isSample.toString(),
    takenAtMillis.toString(),
    fileSizeBytes.toString(),
    widthPx.toString(),
    heightPx.toString(),
    durationMs.toString(),
    mimeType.orEmpty()
).joinToString("|")

data class DeviceMediaKeyRow(
    val id: Long,
    val mediaStoreKey: String?
)

// Current media probe taxonomy version; bump when detection logic changes so rows re-probe.
const val MEDIA_PROBE_VERSION = 1

data class MediaProbeBatchItem(
    val id: Long,
    val expectedSource: PhotoItemEntity,
    val isAnimated: Boolean,
    val motionPhotoType: String,
    val motionVideoUri: String?,
    val motionVideoOffset: Long?,
    val motionVideoLength: Long?
)

data class DeviceMediaSyncRow(
    val id: Long,
    val mediaStoreKey: String?,
    val durationMs: Long,
    val mimeType: String?,
    val imageFormat: String,
    val mediaSubtype: String,
    val isAnimated: Boolean,
    val motionPhotoType: String,
    val motionVideoUri: String?,
    val motionVideoDurationMs: Long,
    val motionVideoOffset: Long?,
    val motionVideoLength: Long?,
    val pairedMediaStoreKey: String?,
    val takenAtMillis: Long,
    val fileSizeBytes: Long,
    val widthPx: Int,
    val heightPx: Int,
    val caption: String,
    val bucketName: String?,
    val isFavorite: Boolean,
    val favoritedAtMillis: Long?,
    val mediaVisibility: String = MediaVisibility.VISIBLE.name,
    val missingSinceMillis: Long? = null,
    val missingScanCount: Int = 0,
    val status: String = PhotoStatus.UNREVIEWED.name,
    val reclaimStage: String = ReclaimStage.NONE.name
)

data class LocationBatchUpdate(
    val id: Long,
    val locationName: String?,
    val latitude: Double?,
    val longitude: Double?
)

@Entity(tableName = "month_stamps")
data class MonthStampEntity(
    @PrimaryKey val yearMonthKey: String,
    val year: Int,
    val month: Int,
    val cleanedAtMillis: Long,
    val freedBytes: Long
)

@Entity(tableName = "cleanup_stats")
data class CleanupStatsEntity(
    @PrimaryKey val id: Int = 1,
    val totalPurgedBytes: Long = 0L,
    val totalPurgedCount: Int = 0,
    val cleanedStreakDays: Int = 1,
    val totalCompressedSavedBytes: Long = 0L,
    val totalCompressedCount: Int = 0,
    val pendingSystemTrashBytes: Long = 0L,
    val pendingSystemTrashCount: Int = 0,
    @androidx.room.ColumnInfo(defaultValue = "0") val legacyUnverifiedBytes: Long = 0
)

enum class CleanupSessionState {
    ACTIVE,
    COMPLETED,
    ABANDONED
}

@Entity(tableName = "cleanup_sessions")
data class CleanupSessionEntity(
    @PrimaryKey val sessionId: String,
    val title: String,
    val source: String,
    val year: Int?,
    val month: Int?,
    val day: Int?,
    val locationKey: String?,
    val includeReviewed: Boolean,
    val isCustom: Boolean,
    val customPhotoIdsCsv: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val state: String = CleanupSessionState.ACTIVE.name,
    val keptCount: Int = 0,
    val favoritedCount: Int = 0,
    val trashedCount: Int = 0,
    val trashedBytes: Long = 0L,
    val trashedPhotoIdsCsv: String = ""
) {
    val customPhotoIds: Set<Long>
        get() = customPhotoIdsCsv.split(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .toSet()

    val trashedPhotoIds: Set<Long>
        get() = trashedPhotoIdsCsv.split(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .toSet()
}

@Entity(
    tableName = "cleanup_session_cards",
    primaryKeys = ["sessionId", "cardKey"],
    indices = [Index(value = ["sessionId", "processed"])]
)
data class CleanupSessionCardEntity(
    val sessionId: String,
    val cardKey: String,
    val ordinal: Int,
    val processed: Boolean = false,
    val processedAtMillis: Long? = null,
    val decisionRecorded: Boolean = false
)

@Entity(
    tableName = "cleanup_session_actions",
    primaryKeys = ["sessionId", "actionId"],
    indices = [Index(value = ["sessionId", "createdAtMillis"])]
)
data class CleanupSessionActionEntity(
    val sessionId: String,
    val actionId: String,
    val snapshotId: Long,
    val cardKey: String,
    val operationId: String,
    val photoStatesJson: String,
    val description: String,
    val actionLabel: String,
    val undoScope: String? = null,
    val createdAtMillis: Long,
    val undoneAtMillis: Long? = null
)


enum class YearbookCoverMode(val label: String) {
    SMART_CAROUSEL("智能默认"),
    CUSTOM_COLLAGE("不规则拼图"),
    SINGLE_CUSTOM("单图定格"),
    CUSTOM_CAROUSEL("多图轮播")
}

enum class CollageBackdropStyle(val storageKey: String, val label: String) {
    EDITION("edition", "装帧色"),
    WARM_PAPER("warm_paper", "暖白纸"),
    OBSIDIAN("obsidian", "曜石黑");

    companion object {
        fun fromStorageKey(key: String?): CollageBackdropStyle =
            entries.firstOrNull { it.storageKey == key } ?: EDITION
    }
}

@Immutable
data class CollageSlotTransform(
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
) {
    val isIdentity: Boolean
        get() = scale in 0.99f..1.01f && offsetX in -0.005f..0.005f && offsetY in -0.005f..0.005f
}

fun encodeSlotTransforms(transforms: List<CollageSlotTransform>): String =
    transforms.joinToString(";") { t ->
        "${"%.3f".format(java.util.Locale.US, t.scale.coerceIn(1f, 3f))}:" +
            "${"%.3f".format(java.util.Locale.US, t.offsetX.coerceIn(-0.85f, 0.85f))}:" +
            "${"%.3f".format(java.util.Locale.US, t.offsetY.coerceIn(-0.85f, 0.85f))}"
    }

fun decodeSlotTransforms(encoded: String): List<CollageSlotTransform> {
    if (encoded.isBlank()) return emptyList()
    return encoded.split(';').map { token ->
        val parts = token.split(':')
        if (parts.size >= 3) {
            CollageSlotTransform(
                scale = (parts[0].toFloatOrNull() ?: 1f).coerceIn(1f, 3f),
                offsetX = (parts[1].toFloatOrNull() ?: 0f).coerceIn(-0.85f, 0.85f),
                offsetY = (parts[2].toFloatOrNull() ?: 0f).coerceIn(-0.85f, 0.85f)
            )
        } else {
            CollageSlotTransform()
        }
    }
}

@Immutable
@Entity(tableName = "yearbook_covers")
data class YearbookCoverConfigEntity(
    @PrimaryKey val year: Int,
    val mode: String = YearbookCoverMode.SMART_CAROUSEL.name,
    val selectedPhotoIdsCsv: String = "",
    val intervalSeconds: Int = 5,
    val updatedAtMillis: Long = 0L,
    val collageTemplateId: String = "",
    val collageSpacingDp: Float = 4f,
    val collageBackdrop: String = CollageBackdropStyle.EDITION.storageKey,
    val slotTransformsCsv: String = ""
) {
    val coverMode: YearbookCoverMode
        get() = when (mode) {
            YearbookCoverMode.CUSTOM_COLLAGE.name -> YearbookCoverMode.CUSTOM_COLLAGE
            YearbookCoverMode.SINGLE_CUSTOM.name -> YearbookCoverMode.SINGLE_CUSTOM
            YearbookCoverMode.CUSTOM_CAROUSEL.name -> YearbookCoverMode.CUSTOM_CAROUSEL
            else -> YearbookCoverMode.SMART_CAROUSEL
        }

    val backdropStyle: CollageBackdropStyle
        get() = CollageBackdropStyle.fromStorageKey(collageBackdrop)

    val slotTransforms: List<CollageSlotTransform>
        get() = decodeSlotTransforms(slotTransformsCsv)

    val selectedPhotoIds: List<Long>
        get() = if (selectedPhotoIdsCsv.isBlank()) {
            emptyList()
        } else {
            selectedPhotoIdsCsv
                .split(',')
                .mapNotNull { it.trim().toLongOrNull() }
                .distinct()
    }
}

@Entity(
    tableName = "today_impressions",
    primaryKeys = ["photoId", "line"],
    indices = [Index(value = ["lastShownEpochDay"])]
)
data class TodayImpressionEntity(
    val photoId: Long,
    val line: String,
    val firstShownEpochDay: Long,
    val lastShownEpochDay: Long,
    val shownDays: Int
)
