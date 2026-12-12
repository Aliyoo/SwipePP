package com.example.ui.screens

import com.example.data.MediaVisibility
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.SimilarityGroupEntity

internal fun PhotoItemEntity.canReadCaption() =
    mediaVisibility == MediaVisibility.VISIBLE.name && !isPrivate && contentUri?.startsWith("privatevault:", true) != true &&
        photoStatus != PhotoStatus.TRASHED && photoStatus != PhotoStatus.PURGED

internal fun PhotoItemEntity.hasCaptionDay(): Boolean {
    if (year !in 1..9999 || month !in 1..12 || day !in 1..31 || takenAtMillis <= 0L) return false
    val days = when (month) {
        2 -> if (year % 400 == 0 || year % 4 == 0 && year % 100 != 0) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }
    return day <= days
}

internal data class CaptionSet(val ids: List<Long>, val groupId: String?)

/** Build once per visible result, never from the unfiltered members of a stored group. */
internal class CaptionIndex(photos: List<PhotoItemEntity>, groups: List<SimilarityGroupEntity>) {
    val byId = photos.filter { it.canReadCaption() }.associateBy { it.id }
    private val bursts = byId.values.filter { !it.isVideo && !it.burstGroupId.isNullOrBlank() }
        .groupBy { it.burstGroupId }
    private val similar = buildMap<Long, CaptionSet> {
        for (group in groups) {
            val ids = group.photoIdsCsv.split(',').mapNotNull { it.toLongOrNull() }
                .distinct().filter { it in byId }
            if (ids.size < 2) continue
            val set = CaptionSet(ids, group.groupId)
            for (id in ids) put(id, set)
        }
    }

    fun comparison(id: Long): CaptionSet? {
        val current = byId[id]?.takeIf { it.hasCaptionDay() } ?: return null
        fun sameChapter(photo: PhotoItemEntity) =
            current.year == photo.year && current.month == photo.month && !photo.isVideo && photo.hasCaptionDay()
        val frames = bursts[current.burstGroupId].orEmpty().filter(::sameChapter).map { it.id }
        if (id in frames && frames.size >= 2) return CaptionSet(frames, null)
        val source = similar[id] ?: return null
        val ids = source.ids.filter { byId[it]?.let(::sameChapter) == true }
        return source.copy(ids = ids).takeIf { id in ids && ids.size >= 2 }
    }
}
