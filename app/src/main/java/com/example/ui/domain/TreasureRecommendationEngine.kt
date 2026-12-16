package com.example.ui.domain

import com.example.data.MediaSubtype
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.RecommendationFeedbackAction
import com.example.data.RecommendationFeedbackEntity
import com.example.data.smarttag.smartCategories
import com.example.ui.TreasureRecommendation
import com.example.ui.YearbookCoverCurator
import com.example.ui.theme.TimelineSortOrder
import java.util.Calendar

/**
 * Deterministic on-device treasure recommendation engine.
 *
 * Uses explicit user curation as the semantic prior: once at least [MIN_TREASURE_CORPUS]
 * treasures exist, smart content labels shared with those treasures become a boost. Quality,
 * location, burst-best status and utility filtering remain the hard safeguards; the engine only
 * recommends and never mutates favorite state itself.
 */

data class TreasureRecommendationCopy(
    val sharedLabelTemplate: String = "与你珍藏的%1\$s相近",
    val burstBest: String = "连拍优选",
    val highQuality: String = "高画质摄影",
    val yearHighlight: String = "年度高光候选"
) {
    fun sharedLabel(label: String): String = sharedLabelTemplate.replace("%1\$s", label)
}

object TreasureRecommendationEngine {
    private data class Candidate(
        val photo: PhotoItemEntity,
        val baseScore: Int,
        val semanticScore: Int,
        val sharedLabel: com.example.data.smarttag.SmartCategory?
    )

    const val MIN_TREASURE_CORPUS = 5
    private const val MIN_QUALITY_SCORE = 72
    private const val MAX_SAME_DAY = 2
    private const val MAX_SAME_CATEGORY = 2
    private const val MAX_SAME_LOCATION = 2
    const val NOT_INTERESTED_COOLDOWN_MILLIS = 90L * 24L * 60L * 60L * 1000L

    fun recommend(
        year: Int,
        allPhotos: List<PhotoItemEntity>,
        maxRecommendations: Int = 9,
        sortOrder: TimelineSortOrder = TimelineSortOrder.NEWEST_FIRST,
        recommendationFeedback: List<RecommendationFeedbackEntity> = emptyList(),
        copy: TreasureRecommendationCopy = TreasureRecommendationCopy(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<TreasureRecommendation> {
        if (allPhotos.isEmpty() || maxRecommendations <= 0) return emptyList()
        val calendar = Calendar.getInstance()

        fun captureYearMonth(photo: PhotoItemEntity): Pair<Int, Int> {
            calendar.timeInMillis = photo.takenAtMillis
            return calendar.get(Calendar.YEAR) to (calendar.get(Calendar.MONTH) + 1)
        }

        val yearPhotos = allPhotos.filter { captureYearMonth(it).first == year }
        if (yearPhotos.isEmpty()) return emptyList()

        val visibleTreasures = yearPhotos.filter {
            it.isFavorite && it.photoStatus != PhotoStatus.TRASHED && it.photoStatus != PhotoStatus.PURGED
        }
        val labelFrequency = HashMap<com.example.data.smarttag.SmartCategory, Int>()
        if (visibleTreasures.size >= MIN_TREASURE_CORPUS) {
            for (treasure in visibleTreasures) {
                for (category in treasure.smartCategories()) {
                    if (category == com.example.data.smarttag.SmartCategory.DOCUMENT ||
                        category == com.example.data.smarttag.SmartCategory.SCREEN
                    ) continue
                    labelFrequency[category] = (labelFrequency[category] ?: 0) + 1
                }
            }
        }

        val rejectedPhotoIds = recommendationFeedback
            .filter {
                it.action == RecommendationFeedbackAction.NOT_INTERESTED.name &&
                    it.createdAtMillis + NOT_INTERESTED_COOLDOWN_MILLIS > nowMillis
            }
            .map { it.photoId }
            .toHashSet()
        val candidates = ArrayList<Candidate>()
        val sortedPool = yearPhotos.sortedWith(
            compareByDescending<PhotoItemEntity> { it.isBestInStack }
                .thenByDescending { it.qualityScore }
                .thenByDescending { it.takenAtMillis }
        )

        for (photo in sortedPool) {
            if (photo.isFavorite) continue
            if (photo.id in rejectedPhotoIds) continue
            if (photo.photoStatus == PhotoStatus.TRASHED || photo.photoStatus == PhotoStatus.PURGED) continue
            if (photo.qualityScore < MIN_QUALITY_SCORE) continue
            if (photo.mediaSubtypeKind != MediaSubtype.STANDARD && photo.mediaSubtypeKind != MediaSubtype.CAMERA) continue
            if (YearbookCoverCurator.isLikelyScreenshotOrUtility(photo)) continue
            var base = photo.qualityScore
            if (photo.photoStatus == PhotoStatus.KEPT) base += 8
            if (!photo.locationName.isNullOrBlank()) base += 6
            if (photo.isBestInStack) base += 6
            if (photo.isVideo) base -= 5
            if (photo.visualVariant.equals("BLURRY", ignoreCase = true)) base -= 28

            val shared = photo.smartCategories()
                .filter { labelFrequency.containsKey(it) }
                .maxByOrNull { labelFrequency[it] ?: 0 }
            val semantic = if (shared == null) {
                0
            } else {
                val overlapCount = photo.smartCategories().count { labelFrequency.containsKey(it) }
                (10 + overlapCount * 5 + (labelFrequency[shared] ?: 0).coerceAtMost(4)).coerceAtMost(24)
            }
            candidates.add(Candidate(photo, base, semantic, shared))
        }

        val scoreComparator = compareByDescending<Candidate> { it.baseScore + it.semanticScore }
            .thenByDescending {
                if (sortOrder == TimelineSortOrder.NEWEST_FIRST) it.photo.takenAtMillis else -it.photo.takenAtMillis
            }
        val rankedByScore = candidates.sortedWith(scoreComparator)
        val preferredByBurst = candidates
            .filter { !it.photo.burstGroupId.isNullOrBlank() }
            .groupBy { it.photo.burstGroupId.orEmpty() }
            .mapValues { (_, group) ->
                group.sortedWith(
                    compareByDescending<Candidate> { it.photo.isBestInStack }
                        .then(scoreComparator)
                ).first()
            }
        val result = ArrayList<TreasureRecommendation>(maxRecommendations)
        val dayCounts = HashMap<Int, Int>()
        val usedBursts = HashSet<String>()
        val categoryCounts = HashMap<com.example.data.smarttag.SmartCategory, Int>()
        val locationCounts = HashMap<String, Int>()
        val deferredBurstCandidates = HashMap<String, MutableList<Candidate>>()
        val settledBurstPreferences = HashSet<String>()
        val urgentCandidates = ArrayList<Candidate>()
        val rankByCandidate = rankedByScore.mapIndexed { index, candidate -> candidate to index }.toMap()

        fun monthDayOf(photo: PhotoItemEntity): Int {
            calendar.timeInMillis = photo.takenAtMillis
            return (calendar.get(Calendar.MONTH) + 1) * 100 + calendar.get(Calendar.DAY_OF_MONTH)
        }

        fun isPermanentlyDiversityBlocked(candidate: Candidate): Boolean {
            val photo = candidate.photo
            if ((dayCounts[monthDayOf(photo)] ?: 0) >= MAX_SAME_DAY) return true
            if (photo.smartCategories().any { (categoryCounts[it] ?: 0) >= MAX_SAME_CATEGORY }) return true
            val locationKey = photo.locationName?.trim()?.takeIf { it.isNotEmpty() }
            return locationKey != null && (locationCounts[locationKey] ?: 0) >= MAX_SAME_LOCATION
        }

        fun appendRecommendation(candidate: Candidate) {
            val photo = candidate.photo
            val total = candidate.baseScore + candidate.semanticScore
            val reason = when {
                candidate.sharedLabel != null -> copy.sharedLabel(candidate.sharedLabel.zhLabel)
                photo.isBestInStack -> copy.burstBest
                photo.qualityScore >= 90 -> copy.highQuality
                !photo.locationName.isNullOrBlank() -> photo.locationName.orEmpty()
                else -> copy.yearHighlight
            }
            result.add(TreasureRecommendation(photo = photo, score = total, reason = reason))
        }

        fun selectIfEligible(candidate: Candidate): Boolean {
            if (result.size >= maxRecommendations) return false
            val photo = candidate.photo
            val burstKey = photo.burstGroupId
            if (!burstKey.isNullOrBlank() && burstKey in usedBursts) return false
            val monthDay = monthDayOf(photo)
            val sameDay = dayCounts[monthDay] ?: 0
            if (sameDay >= MAX_SAME_DAY) return false
            val categories = photo.smartCategories()
            if (categories.any { (categoryCounts[it] ?: 0) >= MAX_SAME_CATEGORY }) return false
            val locationKey = photo.locationName?.trim()?.takeIf { it.isNotEmpty() }
            if (locationKey != null && (locationCounts[locationKey] ?: 0) >= MAX_SAME_LOCATION) return false
            dayCounts[monthDay] = sameDay + 1
            for (category in categories) {
                categoryCounts[category] = (categoryCounts[category] ?: 0) + 1
            }
            if (locationKey != null) {
                locationCounts[locationKey] = (locationCounts[locationKey] ?: 0) + 1
            }
            if (!burstKey.isNullOrBlank()) usedBursts.add(burstKey)
            appendRecommendation(candidate)
            return true
        }

        fun releaseDeferredBurstCandidates(burstKey: String) {
            val released = deferredBurstCandidates.remove(burstKey).orEmpty()
            if (released.isNotEmpty()) {
                urgentCandidates.addAll(released)
                urgentCandidates.sortBy { rankByCandidate[it] ?: Int.MAX_VALUE }
            }
        }

        fun releaseBurstsWhosePreferencesBecameImpossible() {
            for ((burstKey, preferred) in preferredByBurst) {
                if (burstKey in settledBurstPreferences) continue
                if (deferredBurstCandidates[burstKey].isNullOrEmpty()) continue
                if (!isPermanentlyDiversityBlocked(preferred)) continue
                settledBurstPreferences.add(burstKey)
                releaseDeferredBurstCandidates(burstKey)
            }
        }

        var nextCandidateIndex = 0
        while (result.size < maxRecommendations) {
            val candidate = when {
                urgentCandidates.isNotEmpty() -> urgentCandidates.removeAt(0)
                nextCandidateIndex < rankedByScore.size -> rankedByScore[nextCandidateIndex++]
                else -> break
            }
            val burstKey = candidate.photo.burstGroupId
            if (burstKey.isNullOrBlank()) {
                if (selectIfEligible(candidate)) {
                    releaseBurstsWhosePreferencesBecameImpossible()
                }
                continue
            }

            val preferred = preferredByBurst[burstKey]
            if (preferred == null) {
                if (selectIfEligible(candidate)) {
                    releaseBurstsWhosePreferencesBecameImpossible()
                }
                continue
            }

            if (candidate != preferred && burstKey !in settledBurstPreferences) {
                deferredBurstCandidates.getOrPut(burstKey) { mutableListOf() }.add(candidate)
                if (isPermanentlyDiversityBlocked(preferred)) {
                    settledBurstPreferences.add(burstKey)
                    releaseDeferredBurstCandidates(burstKey)
                }
                continue
            }

            if (candidate == preferred && burstKey !in settledBurstPreferences) {
                val selected = selectIfEligible(candidate)
                settledBurstPreferences.add(burstKey)
                if (selected) {
                    deferredBurstCandidates.remove(burstKey)
                    releaseBurstsWhosePreferencesBecameImpossible()
                } else {
                    releaseDeferredBurstCandidates(burstKey)
                }
                continue
            }

            if (selectIfEligible(candidate)) {
                releaseBurstsWhosePreferencesBecameImpossible()
            }
        }

        if (result.size < maxRecommendations) {
            val selectedPhotoIds = result.mapTo(HashSet()) { it.photo.id }
            for (candidate in rankedByScore) {
                if (result.size >= maxRecommendations) break
                val photo = candidate.photo
                if (photo.id in selectedPhotoIds) continue
                val burstKey = photo.burstGroupId
                if (!burstKey.isNullOrBlank() && burstKey in usedBursts) continue
                val monthDay = monthDayOf(photo)
                if ((dayCounts[monthDay] ?: 0) >= MAX_SAME_DAY) continue

                dayCounts[monthDay] = (dayCounts[monthDay] ?: 0) + 1
                if (!burstKey.isNullOrBlank()) usedBursts.add(burstKey)
                appendRecommendation(candidate)
                selectedPhotoIds.add(photo.id)
            }
        }

        return result
    }
}
