package com.example.ui.domain

import com.example.data.CURATED_LOCATION_PRESETS
import com.example.data.LocationPreset
import com.example.data.PhotoEmbeddingEntity
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.PhotoVisualFingerprintEntity
import com.example.data.SameDayLocationMatch
import com.example.data.smarttag.VisualFingerprintExtractor
import com.example.data.smarttag.decodeEmbeddingFp16Into
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class LocationSuggestionConfidence {
    HIGH,
    MEDIUM,
    REVIEW_NEEDED
}

enum class LocationSignalSource {
    BRACKETED_STAY,
    NEARBY_ANCHOR,
    TRANSIT_CONFLICT,
    VISUAL_MATCH,
    OCR_TEXT,
    ALBUM_CLUE
}

data class SmartLocationSuggestion(
    val photo: PhotoItemEntity,
    val suggestedLocationName: String,
    val suggestedLatitude: Double,
    val suggestedLongitude: Double,
    val confidence: LocationSuggestionConfidence,
    val source: LocationSignalSource,
    val evidenceText: String,
    val deltaMillis: Long = 0L,
    val referencePhotoId: Long? = null,
    val isTransitWarning: Boolean = false
) {
    fun toSameDayLocationMatch(): SameDayLocationMatch = SameDayLocationMatch(
        photo = photo,
        matchedLocationName = suggestedLocationName,
        matchedLatitude = suggestedLatitude,
        matchedLongitude = suggestedLongitude,
        deltaMillis = deltaMillis
    )
}

data class SmartLocationInferenceResult(
    val suggestions: List<SmartLocationSuggestion>,
    val transitConflictCount: Int,
    val unresolvedCount: Int
) {
    val highConfidence: List<SmartLocationSuggestion>
        get() = suggestions.filter { it.confidence == LocationSuggestionConfidence.HIGH }

    val mediumConfidence: List<SmartLocationSuggestion>
        get() = suggestions.filter { it.confidence == LocationSuggestionConfidence.MEDIUM }

    val reviewNeeded: List<SmartLocationSuggestion>
        get() = suggestions.filter { it.confidence == LocationSuggestionConfidence.REVIEW_NEEDED }
}

/**
 * Pure on-device multi-signal location completion engine.
 *
 * Combines:
 * 1. Anti-cross-city bracketed spatio-temporal trajectory inference (prev/next anchor bracketing
 *    with distance & speed circuit-breaker).
 * 2. Local visual scene matching (dHash/aHash/color fingerprint + optional CN-CLIP cosine).
 * 3. Local OCR text + album/folder name matching against user's existing footprint dictionary
 *    and built-in offline city/destination gazetteer.
 */
object SmartLocationInferenceEngine {

    private const val STAY_MAX_DISTANCE_METERS = 2_000.0
    private const val TRANSIT_DISTANCE_METERS = 15_000.0
    private const val TRANSIT_SPEED_KMH = 60.0
    private const val BRACKET_MAX_WINDOW_MS = 12L * 3_600_000L
    private const val HIGH_SINGLE_ANCHOR_MS = 45L * 60_000L
    private const val MEDIUM_SINGLE_ANCHOR_MS = 4L * 3_600_000L
    private const val REVIEW_SINGLE_ANCHOR_MS = 18L * 3_600_000L
    private const val TRANSIT_EDGE_GRACE_MS = 20L * 60_000L
    private const val VISUAL_CLIP_THRESHOLD = 0.92f
    private const val VISUAL_FP_THRESHOLD = 0.88f

    internal val EXTENDED_OFFLINE_PLACES: List<LocationPreset> = buildList {
        addAll(CURATED_LOCATION_PRESETS)
        val extra = listOf(
            LocationPreset("苏州", 31.2989, 120.5853),
            LocationPreset("南京", 32.0603, 118.7969),
            LocationPreset("厦门", 24.4798, 118.0894),
            LocationPreset("青岛", 36.0671, 120.3826),
            LocationPreset("武汉", 30.5928, 114.3055),
            LocationPreset("长沙", 28.2282, 112.9388),
            LocationPreset("丽江", 26.8721, 100.2299),
            LocationPreset("昆明", 24.8801, 102.8329),
            LocationPreset("桂林", 25.2736, 110.2900),
            LocationPreset("哈尔滨", 45.8038, 126.5349),
            LocationPreset("天津", 39.0842, 117.2009),
            LocationPreset("郑州", 34.7466, 113.6253),
            LocationPreset("宁波", 29.8683, 121.5440),
            LocationPreset("无锡", 31.4912, 120.3119),
            LocationPreset("珠海", 22.2710, 113.5767),
            LocationPreset("福州", 26.0745, 119.2965),
            LocationPreset("济南", 36.6512, 117.1201),
            LocationPreset("沈阳", 41.8057, 123.4315),
            LocationPreset("大连", 38.9140, 121.6147),
            LocationPreset("海口", 20.0440, 110.1999),
            LocationPreset("拉萨", 29.6500, 91.1000),
            LocationPreset("乌鲁木齐", 43.8256, 87.6168),
            LocationPreset("呼和浩特", 40.8426, 111.7492),
            LocationPreset("兰州", 36.0611, 103.8343),
            LocationPreset("贵阳", 26.6470, 106.6302),
            LocationPreset("合肥", 31.8206, 117.2272),
            LocationPreset("南昌", 28.6829, 115.8582),
            LocationPreset("太原", 37.8706, 112.5489),
            LocationPreset("澳门", 22.1987, 113.5439),
            LocationPreset("台北", 25.0330, 121.5654),
            LocationPreset("大阪", 34.6937, 135.5023),
            LocationPreset("札幌", 43.0618, 141.3545),
            LocationPreset("北海道", 43.2203, 142.8635),
            LocationPreset("福冈", 33.5902, 130.4017),
            LocationPreset("冲绳", 26.2124, 127.6809),
            LocationPreset("首尔", 37.5665, 126.9780),
            LocationPreset("釜山", 35.1796, 129.0756),
            LocationPreset("济州", 33.4996, 126.5312),
            LocationPreset("新加坡", 1.3521, 103.8198),
            LocationPreset("曼谷", 13.7563, 100.5018),
            LocationPreset("清迈", 18.7883, 98.9853),
            LocationPreset("普吉", 7.8804, 98.3923),
            LocationPreset("吉隆坡", 3.1390, 101.6869),
            LocationPreset("巴黎", 48.8566, 2.3522),
            LocationPreset("伦敦", 51.5074, -0.1278),
            LocationPreset("罗马", 41.9028, 12.4964),
            LocationPreset("米兰", 45.4642, 9.1900),
            LocationPreset("阿马尔菲", 40.6340, 14.6027),
            LocationPreset("瑞士", 46.8182, 8.2275),
            LocationPreset("苏黎世", 47.3769, 8.5417),
            LocationPreset("纽约", 40.7128, -74.0060),
            LocationPreset("旧金山", 37.7749, -122.4194),
            LocationPreset("洛杉矶", 34.0522, -118.2437),
            LocationPreset("西雅图", 47.6062, -122.3321),
            LocationPreset("悉尼", -33.8688, 151.2093),
            LocationPreset("墨尔本", -37.8136, 144.9631),
            // Famous landmarks & scenic aliases
            LocationPreset("西湖", 30.2429, 120.1487),
            LocationPreset("故宫", 39.9163, 116.3972),
            LocationPreset("外滩", 31.2400, 121.4900),
            LocationPreset("浅草寺", 35.7148, 139.7967),
            LocationPreset("清水寺", 34.9949, 135.7850),
            LocationPreset("富士山", 35.3606, 138.7274),
            LocationPreset("鼓浪屿", 24.4479, 118.0669),
            LocationPreset("兵马俑", 34.3841, 109.2785),
            LocationPreset("洪崖洞", 29.5621, 106.5786),
            LocationPreset("迪士尼", 31.1440, 121.6570)
        )
        val seen = mapTo(HashSet()) { it.name }
        for (item in extra) {
            if (seen.add(item.name)) add(item)
        }
    }

    fun infer(
        targets: List<PhotoItemEntity>,
        allPhotos: List<PhotoItemEntity>,
        fingerprintsByPhotoId: Map<Long, PhotoVisualFingerprintEntity> = emptyMap(),
        embeddingsByPhotoId: Map<Long, PhotoEmbeddingEntity> = emptyMap(),
        ocrTextByPhotoId: Map<Long, String> = emptyMap()
    ): SmartLocationInferenceResult {
        if (targets.isEmpty()) {
            return SmartLocationInferenceResult(emptyList(), transitConflictCount = 0, unresolvedCount = 0)
        }

        val located = allPhotos.filter { p ->
            p.photoStatus != PhotoStatus.TRASHED &&
                p.photoStatus != PhotoStatus.PURGED &&
                !p.locationName.isNullOrBlank() &&
                p.latitude != null &&
                p.longitude != null &&
                (abs(p.latitude) > 0.0001 || abs(p.longitude) > 0.0001)
        }.sortedBy { it.takenAtMillis }

        // Build user footprint place dictionary first so user's exact places take precedence
        val placeDictionary = buildPlaceDictionary(located)

        // Pre-index located photos with fingerprints or embeddings for visual scene matching
        val locatedWithFp = located.mapNotNull { photo ->
            fingerprintsByPhotoId[photo.id]?.let { fp -> photo to fp }
        }
        val locatedWithClip = located.mapNotNull { photo ->
            embeddingsByPhotoId[photo.id]?.takeIf { it.embeddingFp16.size >= 4 && it.embeddingFp16.size % 2 == 0 }
                ?.let { emb -> photo to emb }
        }
        val clipDim = locatedWithClip.firstOrNull()?.second?.embeddingFp16?.size?.div(2) ?: 0
        val decodedLocatedClips: List<Pair<PhotoItemEntity, FloatArray>> = if (clipDim > 0) {
            locatedWithClip.mapNotNull { (photo, emb) ->
                if (emb.embeddingFp16.size != clipDim * 2) null
                else {
                    val vec = FloatArray(clipDim)
                    decodeEmbeddingFp16Into(emb.embeddingFp16, vec)
                    photo to vec
                }
            }
        } else {
            emptyList()
        }
        val targetClipBuf = if (clipDim > 0) FloatArray(clipDim) else FloatArray(0)

        val suggestions = ArrayList<SmartLocationSuggestion>()
        var transitConflictCount = 0
        var unresolvedCount = 0

        for (target in targets) {
            val candidates = ArrayList<SmartLocationSuggestion>(4)

            // Signal 1: Bracketed Spatio-Temporal Inference (with cross-city speed circuit breaker)
            inferSpatioTemporal(target, located)?.let { candidates += it }

            // Signal 2: Visual Scene Matching (fingerprint + CN-CLIP against located photos)
            inferFromVisualMatch(
                target = target,
                targetFp = fingerprintsByPhotoId[target.id],
                targetEmb = embeddingsByPhotoId[target.id],
                locatedWithFp = locatedWithFp,
                locatedWithClip = decodedLocatedClips,
                clipDim = clipDim,
                targetClipBuf = targetClipBuf
            )?.let { candidates += it }

            // Signal 3: Local OCR text clue
            val ocrText = ocrTextByPhotoId[target.id].orEmpty()
            if (ocrText.isNotBlank()) {
                inferFromTextClue(
                    target = target,
                    text = ocrText,
                    dictionary = placeDictionary,
                    source = LocationSignalSource.OCR_TEXT,
                    labelPrefix = "图中文字含"
                )?.let { candidates += it }
            }

            // Signal 4: Album folder / filename clue
            val albumText = listOfNotNull(
                target.bucketName?.takeIf { !isGenericCameraBucket(it) },
                target.caption.takeIf { it.isNotBlank() }
            ).joinToString(" ")
            if (albumText.isNotBlank()) {
                inferFromTextClue(
                    target = target,
                    text = albumText,
                    dictionary = placeDictionary,
                    source = LocationSignalSource.ALBUM_CLUE,
                    labelPrefix = "相册/文件名含"
                )?.let { candidates += it }
            }

            val chosen = pickBestSuggestion(candidates)
            if (chosen != null) {
                suggestions += chosen
                if (chosen.isTransitWarning) transitConflictCount++
            } else {
                unresolvedCount++
            }
        }

        // Order: HIGH first, then MEDIUM, then REVIEW_NEEDED; within same confidence sort by latest takenAt
        val sorted = suggestions.sortedWith(
            compareBy<SmartLocationSuggestion> { it.confidence.ordinal }
                .thenBy { it.source.ordinal }
                .thenByDescending { it.photo.takenAtMillis }
        )

        return SmartLocationInferenceResult(
            suggestions = sorted,
            transitConflictCount = transitConflictCount,
            unresolvedCount = unresolvedCount
        )
    }

    private fun inferSpatioTemporal(
        target: PhotoItemEntity,
        located: List<PhotoItemEntity>
    ): SmartLocationSuggestion? {
        if (located.isEmpty() || target.takenAtMillis <= 0L) return null
        val ts = target.takenAtMillis

        // Binary search insertion point in sorted located list
        var lo = 0
        var hi = located.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (located[mid].takenAtMillis < ts) lo = mid + 1 else hi = mid
        }
        val prev = located.getOrNull(lo - 1)
        val next = located.getOrNull(lo)

        val prevDelta = prev?.let { abs(ts - it.takenAtMillis) } ?: Long.MAX_VALUE
        val nextDelta = next?.let { abs(it.takenAtMillis - ts) } ?: Long.MAX_VALUE

        // Case A: Both previous and next anchors exist within 12h bracket
        if (prev != null && next != null &&
            prevDelta <= BRACKET_MAX_WINDOW_MS &&
            nextDelta <= BRACKET_MAX_WINDOW_MS
        ) {
            val distMeters = haversineMeters(
                prev.latitude!!, prev.longitude!!,
                next.latitude!!, next.longitude!!
            )
            val totalSpanMs = (next.takenAtMillis - prev.takenAtMillis).coerceAtLeast(1L)
            val speedKmh = (distMeters / 1000.0) / (totalSpanMs.toDouble() / 3_600_000.0)
            val samePlaceName = prev.locationName.equals(next.locationName, ignoreCase = true)

            // Stay cluster locked: both anchors within 2 km or same place name and within 10 km
            if (distMeters <= STAY_MAX_DISTANCE_METERS || (samePlaceName && distMeters <= 10_000.0)) {
                val ratio = ((ts - prev.takenAtMillis).toDouble() / totalSpanMs.toDouble()).coerceIn(0.0, 1.0)
                val interpLat = prev.latitude + (next.latitude - prev.latitude) * ratio
                val interpLon = prev.longitude + (next.longitude - prev.longitude) * ratio
                val nearest = if (prevDelta <= nextDelta) prev else next
                val nearestDelta = minOf(prevDelta, nextDelta)
                return SmartLocationSuggestion(
                    photo = target,
                    suggestedLocationName = nearest.locationName!!,
                    suggestedLatitude = interpLat,
                    suggestedLongitude = interpLon,
                    confidence = LocationSuggestionConfidence.HIGH,
                    source = LocationSignalSource.BRACKETED_STAY,
                    evidenceText = "前后 ${formatDurationShort(totalSpanMs)} 均在${nearest.locationName}",
                    deltaMillis = nearestDelta,
                    referencePhotoId = nearest.id
                )
            }

            // Cross-city / high-speed transit circuit breaker
            if (distMeters >= TRANSIT_DISTANCE_METERS || speedKmh >= TRANSIT_SPEED_KMH) {
                val closer = if (prevDelta <= nextDelta) prev else next
                val closerDelta = minOf(prevDelta, nextDelta)
                return if (closerDelta <= TRANSIT_EDGE_GRACE_MS) {
                    SmartLocationSuggestion(
                        photo = target,
                        suggestedLocationName = closer.locationName!!,
                        suggestedLatitude = closer.latitude!!,
                        suggestedLongitude = closer.longitude!!,
                        confidence = LocationSuggestionConfidence.MEDIUM,
                        source = LocationSignalSource.TRANSIT_CONFLICT,
                        evidenceText = "跨城行程中 · 紧邻${closer.locationName}（${formatDurationShort(closerDelta)}）",
                        deltaMillis = closerDelta,
                        referencePhotoId = closer.id,
                        isTransitWarning = true
                    )
                } else {
                    SmartLocationSuggestion(
                        photo = target,
                        suggestedLocationName = closer.locationName!!,
                        suggestedLatitude = closer.latitude!!,
                        suggestedLongitude = closer.longitude!!,
                        confidence = LocationSuggestionConfidence.REVIEW_NEEDED,
                        source = LocationSignalSource.TRANSIT_CONFLICT,
                        evidenceText = "跨城轨迹（${prev.locationName} → ${next.locationName}），建议核对或地图选点",
                        deltaMillis = closerDelta,
                        referencePhotoId = closer.id,
                        isTransitWarning = true
                    )
                }
            }

            // Moderate intra-city movement (2 km..15 km, <60 km/h)
            val closer = if (prevDelta <= nextDelta) prev else next
            val closerDelta = minOf(prevDelta, nextDelta)
            val conf = if (closerDelta <= HIGH_SINGLE_ANCHOR_MS) {
                LocationSuggestionConfidence.HIGH
            } else {
                LocationSuggestionConfidence.MEDIUM
            }
            return SmartLocationSuggestion(
                photo = target,
                suggestedLocationName = closer.locationName!!,
                suggestedLatitude = closer.latitude!!,
                suggestedLongitude = closer.longitude!!,
                confidence = conf,
                source = LocationSignalSource.NEARBY_ANCHOR,
                evidenceText = "同城临近拍摄 · 间隔 ${formatDurationShort(closerDelta)}",
                deltaMillis = closerDelta,
                referencePhotoId = closer.id
            )
        }

        // Case B: Single-sided anchor with strict time decay
        val nearest = when {
            prev == null && next == null -> null
            prev == null -> next
            next == null -> prev
            prevDelta <= nextDelta -> prev
            else -> next
        } ?: return null
        val bestDelta = minOf(prevDelta, nextDelta)
        if (bestDelta > REVIEW_SINGLE_ANCHOR_MS) return null

        val confidence = when {
            bestDelta <= HIGH_SINGLE_ANCHOR_MS -> LocationSuggestionConfidence.HIGH
            bestDelta <= MEDIUM_SINGLE_ANCHOR_MS -> LocationSuggestionConfidence.MEDIUM
            else -> LocationSuggestionConfidence.REVIEW_NEEDED
        }
        val direction = if (nearest.takenAtMillis <= ts) "前" else "后"
        return SmartLocationSuggestion(
            photo = target,
            suggestedLocationName = nearest.locationName!!,
            suggestedLatitude = nearest.latitude!!,
            suggestedLongitude = nearest.longitude!!,
            confidence = confidence,
            source = LocationSignalSource.NEARBY_ANCHOR,
            evidenceText = "${direction} ${formatDurationShort(bestDelta)} 于${nearest.locationName}拍摄",
            deltaMillis = bestDelta,
            referencePhotoId = nearest.id
        )
    }

    private fun inferFromVisualMatch(
        target: PhotoItemEntity,
        targetFp: PhotoVisualFingerprintEntity?,
        targetEmb: PhotoEmbeddingEntity?,
        locatedWithFp: List<Pair<PhotoItemEntity, PhotoVisualFingerprintEntity>>,
        locatedWithClip: List<Pair<PhotoItemEntity, FloatArray>>,
        clipDim: Int,
        targetClipBuf: FloatArray
    ): SmartLocationSuggestion? {
        var bestPhoto: PhotoItemEntity? = null
        var bestScore = 0f
        var matchedByClip = false

        // 1. Visual fingerprint exact/near scene match
        if (targetFp != null && locatedWithFp.isNotEmpty()) {
            for ((cand, candFp) in locatedWithFp) {
                if (cand.id == target.id) continue
                val sim = VisualFingerprintExtractor.compare(
                    dHashA = targetFp.dHash64,
                    aHashA = targetFp.aHash64,
                    colorA = targetFp.colorSignature,
                    aspectMilliA = targetFp.aspectMilli,
                    dHashB = candFp.dHash64,
                    aHashB = candFp.aHash64,
                    colorB = candFp.colorSignature,
                    aspectMilliB = candFp.aspectMilli
                )
                if (sim.aspectRatioCompatible &&
                    (sim.isExactOrNearDuplicate || (sim.visualScore >= VISUAL_FP_THRESHOLD && sim.colorSimilarity >= 0.85f)) &&
                    sim.visualScore > bestScore
                ) {
                    bestScore = sim.visualScore
                    bestPhoto = cand
                    matchedByClip = false
                }
            }
        }

        // 2. CN-CLIP semantic visual match (if embeddings exist)
        if (clipDim > 0 && targetEmb != null && targetEmb.embeddingFp16.size == clipDim * 2 && locatedWithClip.isNotEmpty()) {
            decodeEmbeddingFp16Into(targetEmb.embeddingFp16, targetClipBuf)
            for ((cand, candVec) in locatedWithClip) {
                if (cand.id == target.id) continue
                val cosSim = cosine(targetClipBuf, candVec)
                if (cosSim >= VISUAL_CLIP_THRESHOLD && cosSim > bestScore) {
                    bestScore = cosSim
                    bestPhoto = cand
                    matchedByClip = true
                }
            }
        }

        val matched = bestPhoto ?: return null
        val confidence = if (bestScore >= 0.94f) {
            LocationSuggestionConfidence.HIGH
        } else {
            LocationSuggestionConfidence.MEDIUM
        }
        val pct = (bestScore * 100f).toInt().coerceIn(80, 99)
        val kindText = if (matchedByClip) "视觉语义匹配" else "相似画面匹配"
        return SmartLocationSuggestion(
            photo = target,
            suggestedLocationName = matched.locationName!!,
            suggestedLatitude = matched.latitude!!,
            suggestedLongitude = matched.longitude!!,
            confidence = confidence,
            source = LocationSignalSource.VISUAL_MATCH,
            evidenceText = "$kindText（${pct}%）· 参考 ${matched.month}月${matched.day}日已定位照片",
            deltaMillis = abs(target.takenAtMillis - matched.takenAtMillis),
            referencePhotoId = matched.id
        )
    }

    private fun inferFromTextClue(
        target: PhotoItemEntity,
        text: String,
        dictionary: List<LocationPreset>,
        source: LocationSignalSource,
        labelPrefix: String
    ): SmartLocationSuggestion? {
        val normalized = text.trim()
        if (normalized.length < 2) return null

        // Prefer longest matching place name to avoid sub-string collisions
        var bestMatch: LocationPreset? = null
        for (place in dictionary) {
            val token = place.name.trim()
            if (token.length < 2) continue
            // Match either full location name or its primary city token before "·"
            val primaryToken = token.substringBefore('·').trim()
            val hit = normalized.contains(token, ignoreCase = true) ||
                (primaryToken.length >= 2 && normalized.contains(primaryToken, ignoreCase = true))
            if (hit) {
                if (bestMatch == null || token.length > bestMatch.name.length) {
                    bestMatch = place
                }
            }
        }
        val place = bestMatch ?: return null
        val confidence = if (source == LocationSignalSource.OCR_TEXT && place.name.length >= 2) {
            LocationSuggestionConfidence.MEDIUM
        } else {
            LocationSuggestionConfidence.MEDIUM
        }
        return SmartLocationSuggestion(
            photo = target,
            suggestedLocationName = place.name,
            suggestedLatitude = place.latitude,
            suggestedLongitude = place.longitude,
            confidence = confidence,
            source = source,
            evidenceText = "${labelPrefix}「${place.name}」"
        )
    }

    private fun pickBestSuggestion(candidates: List<SmartLocationSuggestion>): SmartLocationSuggestion? {
        if (candidates.isEmpty()) return null
        // If there is a cross-city transit warning AND a non-spatiotemporal corroborating signal
        // (visual match or OCR/album clue), elevate the corroborating signal!
        val nonTransit = candidates.filter { !it.isTransitWarning }
        val high = nonTransit.filter { it.confidence == LocationSuggestionConfidence.HIGH }
        if (high.isNotEmpty()) {
            return high.minByOrNull { it.source.ordinal }
        }
        val strongVisualOrText = nonTransit.firstOrNull {
            it.source == LocationSignalSource.VISUAL_MATCH ||
                it.source == LocationSignalSource.OCR_TEXT ||
                it.source == LocationSignalSource.ALBUM_CLUE
        }
        val transit = candidates.firstOrNull { it.isTransitWarning }
        if (transit != null && strongVisualOrText != null) {
            return strongVisualOrText
        }
        return candidates.minWithOrNull(
            compareBy<SmartLocationSuggestion> { it.confidence.ordinal }
                .thenBy { it.source.ordinal }
        )
    }

    private fun buildPlaceDictionary(located: List<PhotoItemEntity>): List<LocationPreset> {
        val byName = LinkedHashMap<String, MutableList<Pair<Double, Double>>>()
        for (p in located) {
            val name = p.locationName?.trim()?.takeIf { it.length >= 2 } ?: continue
            val lat = p.latitude ?: continue
            val lon = p.longitude ?: continue
            byName.getOrPut(name) { ArrayList() }.add(lat to lon)
        }
        val result = ArrayList<LocationPreset>(byName.size + EXTENDED_OFFLINE_PLACES.size)
        for ((name, coords) in byName) {
            val avgLat = coords.map { it.first }.average()
            val avgLon = coords.map { it.second }.average()
            result += LocationPreset(name, avgLat, avgLon)
        }
        val existingNames = result.mapTo(HashSet()) { it.name }
        for (preset in EXTENDED_OFFLINE_PLACES) {
            if (preset.name !in existingNames) {
                result += preset
            }
        }
        return result
    }

    private fun isGenericCameraBucket(name: String): Boolean {
        val lower = name.trim().lowercase()
        return lower in setOf(
            "camera", "dcim", "screenshots", "pictures", "download", "downloads",
            "weixin", "wechat", "qq", "tim", "weibo", "xiaohongshu", "swipepp",
            "相册", "相机", "截屏", "截图", "下载", "微信", "图片"
        )
    }

    private fun cosine(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        var an = 0f
        var bn = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
            an += a[i] * a[i]
            bn += b[i] * b[i]
        }
        val denom = sqrt(an) * sqrt(bn)
        return if (denom > 0f) dot / denom else 0f
    }

    internal fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadiusMeters = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusMeters * c
    }

    private fun formatDurationShort(millis: Long): String {
        val minutes = (millis / 60_000L).coerceAtLeast(1L)
        return when {
            minutes < 60L -> "${minutes} 分钟"
            minutes < 24L * 60L -> {
                val hours = minutes / 60L
                val remMin = minutes % 60L
                if (remMin >= 15L) "${hours} 小时 ${remMin} 分" else "${hours} 小时"
            }
            else -> "${minutes / (24L * 60L)} 天"
        }
    }
}
