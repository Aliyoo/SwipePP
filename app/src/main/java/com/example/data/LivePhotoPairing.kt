package com.example.data

import kotlin.math.abs

internal data class ScannedMediaItem(
    val photo: PhotoItemEntity,
    val displayName: String
)

internal data class LivePhotoPairingResult(
    val images: List<PhotoItemEntity>,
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

    return LivePhotoPairingResult(images.map { it.photo }, emptySet())
    }

    val videosByBase = HashMap<String, MutableList<ScannedMediaItem>>()
    for (video in videos) {
        val base = normalizedPairBaseName(video.displayName)
        if (base.isNotBlank()) {
            videosByBase.getOrPut(base) { mutableListOf() }.add(video)
        }
    }

    val consumedVideoKeys = HashSet<String>()
    val pairedImages = ArrayList<PhotoItemEntity>(images.size)

    for (imageItem in images) {
        val image = imageItem.photo
        val format = image.imageFormatKind
        val base = normalizedPairBaseName(imageItem.displayName)
        val candidates = videosByBase[base].orEmpty().filter { videoItem ->
            val video = videoItem.photo
            video.mediaStoreKey !in consumedVideoKeys &&
                video.durationMs in 1L..MAX_LIVE_VIDEO_DURATION_MS &&
                bucketMatches(image.bucketName, video.bucketName) &&
                abs(video.takenAtMillis - image.takenAtMillis) <= MAX_LIVE_PAIR_TIME_DELTA_MS
        }
        val pairedVideo = candidates.minByOrNull {
            abs(it.photo.takenAtMillis - image.takenAtMillis)
        }?.photo

        if (pairedVideo != null && format in LIVE_STILL_FORMATS) {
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
