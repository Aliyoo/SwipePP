package com.example.data

import kotlin.math.abs

internal data class ScannedMediaItem(
    val photo: PhotoItemEntity,
    val displayName: String
)

internal data class LivePhotoPairingResult(
    val images: List<PhotoItemEntity>,
    val consumedVideoKeys: Set<String>
)

/**
 * Pairs exported iOS-style Live Photos (`IMG_0001.HEIC` + `IMG_0001.MOV`) into one logical
 * image item. The paired video is intentionally not indexed as a standalone gallery video.
 */
internal fun pairLivePhotoItems(
    images: List<ScannedMediaItem>,
    videos: List<ScannedMediaItem>
): LivePhotoPairingResult {
    if (images.isEmpty() || videos.isEmpty()) {
        return LivePhotoPairingResult(images.map { it.photo }, emptySet())
    }

    val videosByBase = HashMap<String, MutableList<ScannedMediaItem>>()
    for (video in videos) {
        val base = normalizedPairBaseName(video.displayName)
        if (base.isNotBlank()) {
            videosByBase.getOrPut(base) { mutableListOf() }.add(video)
        }
    }

    // Only mutually unique, non-ambiguous candidates may be displayed as a pair.
    // This remains a presentation heuristic, not authority for destructive file operations.
    val candidateLists = images.map { imageItem ->
        val image = imageItem.photo
        val base = normalizedPairBaseName(imageItem.displayName)
        if (base.isBlank() || image.imageFormatKind !in LIVE_STILL_FORMATS) {
            emptyList()
        } else {
            videosByBase[base].orEmpty().filter { videoItem ->
                val video = videoItem.photo
                !video.mediaStoreKey.isNullOrBlank() &&
                    image.mediaStoreKey?.substringBefore('|', "") == video.mediaStoreKey.substringBefore('|', "") &&
                    !video.contentUri.isNullOrBlank() &&
                    video.durationMs in 1L..MAX_LIVE_VIDEO_DURATION_MS &&
                    bucketMatches(image.bucketName, video.bucketName) &&
                    abs(video.takenAtMillis - image.takenAtMillis) <= MAX_LIVE_PAIR_TIME_DELTA_MS
            }
        }
    }
    val candidateCounts = candidateLists.flatten().groupingBy { it.photo.mediaStoreKey }.eachCount()
    val consumedVideoKeys = HashSet<String>()
    val pairedImages = ArrayList<PhotoItemEntity>(images.size)

    for ((index, imageItem) in images.withIndex()) {
        val image = imageItem.photo
        val pairedVideo = candidateLists[index].singleOrNull()?.photo
            ?.takeIf { candidateCounts[it.mediaStoreKey] == 1 }
        if (pairedVideo != null) {
            pairedVideo.mediaStoreKey?.let { consumedVideoKeys.add(it) }
            pairedImages += image.copy(
                isAnimated = true,
                motionPhotoType = MotionPhotoType.PAIRED.name,
                motionVideoUri = pairedVideo.contentUri,
                motionVideoDurationMs = pairedVideo.durationMs,
                motionVideoOffset = null,
                motionVideoLength = null,
                pairedMediaStoreKey = pairedVideo.mediaStoreKey
            )
        } else {
            pairedImages += image
        }
    }

    return LivePhotoPairingResult(
        images = pairedImages,
        consumedVideoKeys = consumedVideoKeys
    )
}

private fun bucketMatches(imageBucket: String?, videoBucket: String?): Boolean {
    val image = imageBucket?.trim().orEmpty()
    val video = videoBucket?.trim().orEmpty()
    return image.isNotEmpty() && video.isNotEmpty() && image.equals(video, ignoreCase = true)
}

private val LIVE_STILL_FORMATS = setOf(
    ImageFormat.JPEG,
    ImageFormat.HEIC,
    ImageFormat.AVIF,
    ImageFormat.PNG
)

private const val MAX_LIVE_PAIR_TIME_DELTA_MS = 1_000L
private const val MAX_LIVE_VIDEO_DURATION_MS = 4_000L
