package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CURATED_LOCATION_PRESETS
import com.example.data.CompressionPreset
import com.example.data.LocationPreset
import com.example.data.PhotoItemEntity
import com.example.data.ResolvedGeoLocation
import com.example.data.SameDayLocationMatch
import com.example.data.isSafelyCompressibleImage
import com.example.data.isSafelyCompressibleVideo
import com.example.ui.LocationCluster
import com.example.ui.domain.LocationSignalSource
import com.example.ui.domain.LocationSuggestionConfidence
import com.example.ui.domain.SmartLocationInferenceResult
import com.example.ui.domain.SmartLocationSuggestion
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.DecoVermInk
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoType
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.DecoDataFontFamily
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

internal fun shouldApplyLocationResolution(currentInput: String, requestedQuery: String): Boolean =
    currentInput.trim() == requestedQuery

internal fun hasResolvedLocationCoordinates(latitude: Double?, longitude: Double?): Boolean =
    latitude != null && longitude != null

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchCompressBottomSheet(
    selectedPhotos: List<PhotoItemEntity>,
    onDismiss: () -> Unit,
    onConfirmCompress: (preset: CompressionPreset) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedPreset by remember { mutableStateOf(CompressionPreset.NEAR_LOSSLESS) }

    val mediaTargets = remember(selectedPhotos) {
        selectedPhotos.filter { if (it.isVideo) isSafelyCompressibleVideo(it) else isSafelyCompressibleImage(it) }
    }
    val videoTargetCount = mediaTargets.count { it.isVideo }
    val unsupportedCount = selectedPhotos.size - mediaTargets.size
    val totalMediaBytes = remember(mediaTargets) { mediaTargets.sumOf { it.fileSizeBytes } }
    val estimatedSavedBytes = (totalMediaBytes * selectedPreset.estimatedSavingsRatio).toLong()
    val estimatedAfterBytes = (totalMediaBytes - estimatedSavedBytes).coerceAtLeast(0L)
    val targetSummary = stringResource(R.string.batch_compress_target_count, mediaTargets.size) +
        (if (videoTargetCount > 0) stringResource(R.string.batch_compress_video_count, videoTargetCount) else "") +
        (if (unsupportedCount > 0) stringResource(R.string.batch_compress_unsupported_count, unsupportedCount) else "") +
        stringResource(R.string.batch_compress_current_size, formatStorageSize(totalMediaBytes))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DecoMat,
        shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
        dragHandle = { DecoSheetDragHandle() },
        modifier = Modifier
            .modalSheetTopClearance()
            .testTag("batch_compress_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.batch_compress_title),
                        style = DecoType.Sheet,
                        color = InkPrimary
                    )
                    Text(
                        text = targetSummary,
                        fontFamily = DecoDataFontFamily,
                        fontSize = 12.sp,
                        color = InkSecondary
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = DecoGold.copy(alpha = 0.16f),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        DecoIcon(
                            kind = DecoIconKind.COMPRESS,
                            color = DecoGold,
                            iconSize = 21.dp
                        )
                    }
                }
            }

            if (videoTargetCount > 0) {
                Text(
                    text = stringResource(R.string.batch_compress_video_note),
                    style = DecoType.Meta,
                    color = InkTertiary
                )
            }

            // Live estimated savings highlight card
            Surface(
                shape = RoundedCornerShape(3.dp),
                color = DecoGold.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "预计可节省体积",
                            style = MaterialTheme.typography.labelMedium,
                            color = InkSecondary
                        )
                        Text(
                            text = "约 ${formatStorageSize(estimatedSavedBytes)}",
                            fontFamily = DecoDataFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = DecoGold
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "压缩后预估",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary
                        )
                        Text(
                            text = "${formatStorageSize(totalMediaBytes)} → ${formatStorageSize(estimatedAfterBytes)}",
                            fontFamily = DecoDataFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = InkPrimary
                        )
                    }
                }
            }

            // 3 Curated Quality Presets
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CompressionPreset.entries.forEach { preset ->
                    val isSelected = selectedPreset == preset
                    val percentSaved = (preset.estimatedSavingsRatio * 100).toInt()
                    Surface(
                        onClick = { selectedPreset = preset },
                        shape = RoundedCornerShape(3.dp),
                        color = if (isSelected) DecoGold.copy(alpha = 0.14f) else InkPrimary.copy(alpha = 0.05f),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) DecoGold else DecoGold.copy(alpha = 0.40f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("compress_preset_${preset.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            DecoIcon(
                                kind = if (isSelected) DecoIconKind.CHECK_CIRCLE else DecoIconKind.RADIO_UNCHECKED,
                                color = if (isSelected) DecoGold else InkTertiary,
                                iconSize = 20.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = preset.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = InkPrimary
                                    )
                                    if (preset == CompressionPreset.NEAR_LOSSLESS) {
                                        // 朱红推荐章（纸黄压朱红底）
                                        Surface(
                                            shape = RoundedCornerShape(2.dp),
                                            color = DecoVerm,
                                            border = BorderStroke(1.dp, DecoPaperCream.copy(alpha = 0.45f))
                                        ) {
                                            Text(
                                                text = "推荐",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = DecoDisplayFontFamily,
                                                fontSize = 11.sp,
                                                color = DecoPaperCream,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = preset.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary
                                )
                            }
                            Text(
                                text = "-$percentSaved%",
                                fontFamily = DecoDataFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (isSelected) DecoGold else InkSecondary
                            )
                        }
                    }
                }
            }

            // Safety guarantee note
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(3.dp))
                    .background(InkPrimary.copy(alpha = 0.05f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DecoIcon(
                    kind = DecoIconKind.SHIELD,
                    color = DecoGold,
                    iconSize = 16.dp
                )
                Text(
                    text = stringResource(R.string.batch_compress_safety_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary
                )
            }

            GalleryActionButton(
                text = if (mediaTargets.isNotEmpty()) {
                    stringResource(R.string.batch_compress_start_media, mediaTargets.size, selectedPreset.title)
                } else {
                    stringResource(R.string.compress_no_compressible_media)
                },
                leadingIconKind = DecoIconKind.COMPRESS,
                tone = GalleryButtonTone.IMMERSIVE,
                enabled = mediaTargets.isNotEmpty(),
                onClick = { onConfirmCompress(selectedPreset) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("confirm_batch_compress_button")
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BatchLocationEditorSheet(
    targetPhotos: List<PhotoItemEntity>,
    existingClusters: List<LocationCluster>,
    sameDayMatches: List<SameDayLocationMatch>,
    onResolveQuery: suspend (String) -> ResolvedGeoLocation?,
    onApplySameDayInference: (List<SameDayLocationMatch>, writeExif: Boolean) -> Unit,
    onConfirmManualLocation: (locationName: String, latitude: Double, longitude: Double, writeExif: Boolean) -> Unit,
    onDismiss: () -> Unit,
    smartInferenceLoader: (suspend () -> SmartLocationInferenceResult)? = null,
    onReverseGeocode: (suspend (Double, Double) -> ResolvedGeoLocation)? = null,
    initialOpenMapPicker: Boolean = false
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    val quickSuggestions = remember(existingClusters) {
        val fromClusters = existingClusters.map {
            LocationPreset(it.locationName, it.latitude, it.longitude)
        }
        val existingNames = fromClusters.mapTo(HashSet()) { it.name }
        fromClusters + CURATED_LOCATION_PRESETS.filter { it.name !in existingNames }
    }

    val defaultPreset = quickSuggestions.firstOrNull() ?: CURATED_LOCATION_PRESETS.first()
    var locationInput by remember { mutableStateOf(defaultPreset.name) }
    // Coordinates belong to the current text, not to the field's previous value.
    // Keep them nullable so a changed query can never accidentally write stale EXIF.
    var selectedLat by remember { mutableStateOf<Double?>(defaultPreset.latitude) }
    var selectedLon by remember { mutableStateOf<Double?>(defaultPreset.longitude) }
    var isResolving by remember { mutableStateOf(false) }
    var geocodeHint by remember { mutableStateOf<Int?>(null) }
    val locationApplyName = locationInput.trim()
    val paperShape = RoundedCornerShape(3.dp)
    var writeExifToFile by remember { mutableStateOf(true) }
    var showMapPicker by remember { mutableStateOf(initialOpenMapPicker) }

    var smartResult by remember { mutableStateOf<SmartLocationInferenceResult?>(null) }
    var isAnalyzingSmart by remember { mutableStateOf(smartInferenceLoader != null) }
    var reviewSectionExpanded by remember { mutableStateOf(false) }
    var selectedReviewIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    val targetIdsKey = remember(targetPhotos) { targetPhotos.map { it.id } }
    LaunchedEffect(targetIdsKey, smartInferenceLoader) {
        if (smartInferenceLoader == null) {
            smartResult = null
            isAnalyzingSmart = false
            return@LaunchedEffect
        }
        isAnalyzingSmart = true
        val loaded = try {
            smartInferenceLoader()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        smartResult = loaded
        selectedReviewIds = loaded?.mediumConfidence
            ?.mapTo(linkedSetOf()) { it.photo.id }
            .orEmpty()
        isAnalyzingSmart = false
    }

    val missingLocationCount = remember(targetPhotos) {
        targetPhotos.count {
            it.locationName.isNullOrBlank() || it.latitude == null || it.longitude == null
        }
    }
    val hasRealDeviceImages = remember(targetPhotos) {
        targetPhotos.any { !it.isSample && !it.isVideo && !it.contentUri.isNullOrBlank() }
    }

    if (showMapPicker) {
        LocationMapPickerDialog(
            existingClusters = existingClusters,
            initialLatitude = selectedLat,
            initialLongitude = selectedLon,
            initialPlaceName = locationInput,
            onReverseGeocode = onReverseGeocode,
            onConfirm = { pickedName, pickedLat, pickedLon ->
                locationInput = pickedName
                selectedLat = pickedLat
                selectedLon = pickedLon
                geocodeHint = R.string.batch_location_resolved
                showMapPicker = false
            },
            onDismiss = { showMapPicker = false }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DecoMat,
        shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
        dragHandle = { DecoSheetDragHandle() },
        modifier = Modifier
            .modalSheetTopClearance()
            .testTag("batch_location_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DecoSheetHeading(
                    stringResource(R.string.batch_location_title), InkPrimary,
                    onDismiss = onDismiss
                )
                Text(
                    text = stringResource(R.string.batch_location_summary, targetPhotos.size, missingLocationCount),
                    style = DecoType.Meta,
                    color = InkSecondary
                )
            }

            // Multi-signal Smart Local Inference Section (or fallback to sameDayMatches)
            val resolvedSmart = smartResult
            if (isAnalyzingSmart) {
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = InkPrimary.copy(alpha = 0.04f),
                    border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = DecoGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.smart_location_analyzing),
                            style = DecoType.Reading,
                            color = InkSecondary
                        )
                    }
                }
            } else if (resolvedSmart != null && (resolvedSmart.highConfidence.isNotEmpty() || resolvedSmart.mediumConfidence.isNotEmpty() || resolvedSmart.reviewNeeded.isNotEmpty() || resolvedSmart.transitConflictCount > 0)) {
                val reviewItems = remember(resolvedSmart) {
                    resolvedSmart.mediumConfidence + resolvedSmart.reviewNeeded
                }
                if (resolvedSmart.highConfidence.isNotEmpty()) {
                    val highMatches = remember(resolvedSmart.highConfidence) {
                        resolvedSmart.highConfidence.map { it.toSameDayLocationMatch() }
                    }
                    val sourceBadges = remember(resolvedSmart.highConfidence) {
                        resolvedSmart.highConfidence.map { it.source }.distinct()
                    }
                    val previewCities = remember(resolvedSmart.highConfidence) {
                        resolvedSmart.highConfidence.map { it.suggestedLocationName }.distinct().take(3).joinToString("、")
                    }
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = InkPrimary.copy(alpha = 0.05f),
                        border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.50f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("smart_location_high_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DecoIcon(
                                    kind = DecoIconKind.SPARKLE,
                                    color = DecoGold,
                                    iconSize = 18.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.smart_location_high_title, resolvedSmart.highConfidence.size),
                                        style = DecoType.Section,
                                        color = InkPrimary
                                    )
                                    Text(
                                        text = stringResource(R.string.batch_location_infer_hint, resolvedSmart.highConfidence.size, previewCities),
                                        style = DecoType.Reading,
                                        color = InkSecondary
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                sourceBadges.forEach { source ->
                                    SmartLocationSourceBadge(source = source)
                                }
                            }
                            LocationSheetAction(
                                label = stringResource(R.string.smart_location_apply_high, highMatches.size),
                                icon = DecoIconKind.GPS,
                                onClick = { onApplySameDayInference(highMatches, writeExifToFile) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("apply_same_day_location_button")
                            )
                        }
                    }
                }

                if (resolvedSmart.transitConflictCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = DecoVerm.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, DecoVerm.copy(alpha = 0.42f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("smart_location_transit_warning")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DecoIcon(DecoIconKind.INFO, DecoVermInk, iconSize = 16.dp)
                            Text(
                                text = stringResource(
                                    R.string.smart_location_transit_warning,
                                    resolvedSmart.transitConflictCount
                                ),
                                style = DecoType.Reading,
                                color = InkPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (reviewItems.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = InkPrimary.copy(alpha = 0.04f),
                        border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.32f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("smart_location_review_card")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { reviewSectionExpanded = !reviewSectionExpanded }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("smart_location_review_toggle"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.smart_location_review_title, reviewItems.size),
                                        style = DecoType.Section,
                                        color = InkPrimary
                                    )
                                    Text(
                                        text = stringResource(R.string.smart_location_review_subtitle),
                                        style = DecoType.Meta,
                                        color = InkSecondary
                                    )
                                }
                                DecoIcon(
                                    kind = if (reviewSectionExpanded) DecoIconKind.CHEVRON_UP else DecoIconKind.CHEVRON_DOWN,
                                    color = DecoGold,
                                    iconSize = 18.dp
                                )
                            }

                            if (reviewSectionExpanded) {
                                HorizontalDivider(color = DecoGold.copy(alpha = 0.20f))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    reviewItems.take(20).forEach { item ->
                                        val checked = item.photo.id in selectedReviewIds
                                        SmartLocationReviewRow(
                                            suggestion = item,
                                            checked = checked,
                                            onToggle = {
                                                selectedReviewIds = if (checked) {
                                                    selectedReviewIds - item.photo.id
                                                } else {
                                                    selectedReviewIds + item.photo.id
                                                }
                                            }
                                        )
                                    }
                                    val chosenReviewMatches = reviewItems
                                        .filter { it.photo.id in selectedReviewIds }
                                        .map { it.toSameDayLocationMatch() }
                                    if (chosenReviewMatches.isNotEmpty()) {
                                        LocationSheetAction(
                                            label = stringResource(
                                                R.string.smart_location_apply_selected,
                                                chosenReviewMatches.size
                                            ),
                                            icon = DecoIconKind.CHECK,
                                            onClick = { onApplySameDayInference(chosenReviewMatches, writeExifToFile) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("apply_review_location_button")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (sameDayMatches.isNotEmpty()) {
                // Fallback Smart Same-Day GPS Inference Card when smartInferenceLoader is not supplied
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = InkPrimary.copy(alpha = 0.05f),
                    border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DecoIcon(
                                kind = DecoIconKind.SPARKLE,
                                color = DecoGold,
                                iconSize = 18.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.batch_location_infer_title),
                                    style = DecoType.Section,
                                    color = InkPrimary
                                )
                                val previewCities = sameDayMatches
                                    .map { it.matchedLocationName }
                                    .distinct()
                                    .take(3)
                                    .joinToString("、")
                                Text(
                                    text = stringResource(R.string.batch_location_infer_hint, sameDayMatches.size, previewCities),
                                    style = DecoType.Reading,
                                    color = InkSecondary
                                )
                            }
                        }

                        LocationSheetAction(
                            label = stringResource(R.string.batch_location_infer_apply, sameDayMatches.size),
                            icon = DecoIconKind.GPS,
                            onClick = { onApplySameDayInference(sameDayMatches, writeExifToFile) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("apply_same_day_location_button")
                        )
                    }
                }
            }

            // Quick-Pick Existing Footprints + Curated Cities
            Text(
                text = stringResource(R.string.batch_location_presets),
                style = DecoType.Section,
                color = InkSecondary
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(quickSuggestions, key = { it.name }) { preset ->
                    val selected = locationInput.trim() == preset.name
                    DecoLocationPresetChip(
                        label = preset.name,
                        selected = selected,
                        onClick = {
                            locationInput = preset.name
                            selectedLat = preset.latitude
                            selectedLon = preset.longitude
                            geocodeHint = null
                        },
                        modifier = Modifier.testTag("location_preset_${preset.name}")
                    )
                }
            }

            // Custom City / Landmark Search + Real Geocoder Resolution
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = locationInput,
                    onValueChange = {
                        locationInput = it
                        selectedLat = null
                        selectedLon = null
                        geocodeHint = null
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge,
                    label = { Text(stringResource(R.string.batch_location_custom), style = DecoType.Stamp) },
                    placeholder = { Text(stringResource(R.string.batch_location_example), style = DecoType.Reading) },
                    leadingIcon = {
                        DecoIcon(
                            kind = DecoIconKind.LOCATION,
                            color = DecoGold
                        )
                    },
                    shape = RoundedCornerShape(3.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = DecoGold,
                        unfocusedBorderColor = DecoGold.copy(alpha = 0.45f),
                        focusedContainerColor = InkPrimary.copy(alpha = 0.05f),
                        unfocusedContainerColor = InkPrimary.copy(alpha = 0.05f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("batch_location_input")
                )

                Surface(
                    onClick = {
                        val requestedQuery = locationInput.trim()
                        if (!isResolving && requestedQuery.isNotBlank()) {
                            scope.launch {
                                isResolving = true
                                try {
                                    val resolved = try {
                                        onResolveQuery(requestedQuery)
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        null
                                    }
                                    // The user may edit the field while the request is
                                    // in flight. A result for an old query must not
                                    // repopulate coordinates or its status hint.
                                    if (shouldApplyLocationResolution(locationInput, requestedQuery)) {
                                        if (resolved != null) {
                                            selectedLat = resolved.latitude
                                            selectedLon = resolved.longitude
                                            geocodeHint = R.string.batch_location_resolved
                                        } else {
                                            selectedLat = null
                                            selectedLon = null
                                            geocodeHint = R.string.batch_location_resolve_failed
                                        }
                                    }
                                } finally {
                                    isResolving = false
                                }
                            }
                        }
                    },
                    enabled = !isResolving && locationInput.isNotBlank(),
                    shape = paperShape,
                    color = DecoGold.copy(alpha = 0.14f),
                    border = BorderStroke(1.5.dp, DecoGold),
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("batch_location_resolve_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        if (isResolving) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = DecoGold,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                DecoIcon(
                                    kind = DecoIconKind.SEARCH,
                                    color = DecoGold,
                                    iconSize = 16.dp
                                )
                                Text(
                                    text = stringResource(R.string.batch_location_resolve),
                                    style = DecoType.Action,
                                    color = InkPrimary
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (hasResolvedLocationCoordinates(selectedLat, selectedLon)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            DecoIcon(DecoIconKind.COMPASS, InkSecondary, iconSize = 16.dp)
                            Text(
                                text = String.format(
                                    Locale.US, "%.4f°%s  %.4f°%s",
                                    abs(selectedLat ?: 0.0), if ((selectedLat ?: 0.0) >= 0) "N" else "S",
                                    abs(selectedLon ?: 0.0), if ((selectedLon ?: 0.0) >= 0) "E" else "W"
                                ),
                                style = DecoType.Data, color = InkPrimary
                            )
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    Surface(
                        onClick = { showMapPicker = true },
                        shape = paperShape,
                        color = DecoGold.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("batch_location_pick_on_map_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            DecoIcon(DecoIconKind.FOOTPRINT, DecoGold, iconSize = 15.dp)
                            Text(
                                text = stringResource(R.string.smart_location_pick_on_map),
                                style = DecoType.Action,
                                color = InkPrimary
                            )
                        }
                    }
                }
                geocodeHint?.let { Text(stringResource(it), style = DecoType.Reading, color = InkSecondary) }
            }

            if (hasRealDeviceImages) {
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = InkPrimary.copy(alpha = 0.05f),
                    border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { writeExifToFile = !writeExifToFile }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.batch_location_exif),
                                style = DecoType.Place,
                                color = InkPrimary
                            )
                            Text(
                                text = stringResource(R.string.batch_location_exif_hint),
                                style = DecoType.Reading,
                                color = InkSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = writeExifToFile,
                            onCheckedChange = { writeExifToFile = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = DecoPaperCream,
                                checkedTrackColor = DecoGold
                            ),
                            modifier = Modifier.testTag("batch_location_exif_switch")
                        )
                    }
                }
            }

            LocationSheetAction(
                label = stringResource(R.string.batch_location_apply, targetPhotos.size),
                supporting = locationApplyName.ifBlank { stringResource(R.string.batch_location_choose_place) },
                icon = DecoIconKind.CHECK,
                enabled = locationInput.isNotBlank() &&
                    hasResolvedLocationCoordinates(selectedLat, selectedLon) && targetPhotos.isNotEmpty(),
                onClick = {
                    val trimmed = locationInput.trim()
                    val latitude = selectedLat
                    val longitude = selectedLon
                    if (trimmed.isNotEmpty() && latitude != null && longitude != null) {
                        onConfirmManualLocation(trimmed, latitude, longitude, writeExifToFile)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("confirm_batch_location_button")
            )
        }
    }
}

/** 画报地点快选章：金描边纸面小方章（批量补全定位 sheet 内用） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DecoLocationPresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(3.dp),
        color = if (selected) DecoGold.copy(alpha = 0.16f) else InkPrimary.copy(alpha = 0.05f),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) DecoGold else DecoGold.copy(alpha = 0.50f)
        ),
        modifier = modifier.heightIn(min = 48.dp).semantics { this.selected = selected }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
        ) {
            DecoIcon(
                kind = if (selected) DecoIconKind.CHECK else DecoIconKind.LOCATION,
                color = InkPrimary,
                iconSize = 14.dp
            )
            Text(
                text = label,
                style = DecoType.Stamp,
                color = if (selected) InkPrimary else InkPrimary.copy(alpha = 0.85f),
                maxLines = 1
            )
        }
    }
}


@Composable
private fun LocationSheetAction(
    label: String,
    icon: DecoIconKind,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    enabled: Boolean = true
) {
    val ink = if (enabled) InkPrimary else InkPrimary.copy(alpha = 0.55f)
    Surface(
        onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp),
        color = DecoGold.copy(alpha = 0.14f), shape = RoundedCornerShape(3.dp),
        border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.62f))
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DecoIcon(icon, ink, iconSize = DecoIconSize.Field)
            Column {
                Text(label, style = DecoType.Action, color = ink)
                supporting?.let { Text(it, style = DecoType.Place, color = ink, maxLines = 2,
                    overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

@Composable
private fun SmartLocationSourceBadge(source: LocationSignalSource) {
    val labelRes = when (source) {
        LocationSignalSource.BRACKETED_STAY -> R.string.smart_location_source_bracket
        LocationSignalSource.NEARBY_ANCHOR -> R.string.smart_location_source_nearby
        LocationSignalSource.TRANSIT_CONFLICT -> R.string.smart_location_source_transit
        LocationSignalSource.VISUAL_MATCH -> R.string.smart_location_source_visual
        LocationSignalSource.OCR_TEXT -> R.string.smart_location_source_ocr
        LocationSignalSource.ALBUM_CLUE -> R.string.smart_location_source_album
    }
    val isWarning = source == LocationSignalSource.TRANSIT_CONFLICT
    Surface(
        shape = RoundedCornerShape(3.dp),
        color = if (isWarning) DecoVerm.copy(alpha = 0.12f) else DecoGold.copy(alpha = 0.12f),
        border = BorderStroke(
            width = 1.dp,
            color = if (isWarning) DecoVerm.copy(alpha = 0.45f) else DecoGold.copy(alpha = 0.42f)
        )
    ) {
        Text(
            text = stringResource(labelRes),
            style = DecoType.Stamp,
            color = if (isWarning) DecoVermInk else InkPrimary,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun SmartLocationReviewRow(
    suggestion: SmartLocationSuggestion,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(3.dp),
        color = if (checked) DecoGold.copy(alpha = 0.10f) else InkPrimary.copy(alpha = 0.03f),
        border = BorderStroke(
            width = 1.dp,
            color = if (checked) DecoGold.copy(alpha = 0.55f) else DecoGold.copy(alpha = 0.22f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag("smart_location_review_item_${suggestion.photo.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = DecoGold,
                    uncheckedColor = InkSecondary,
                    checkmarkColor = DecoPaperCream
                )
            )
            PhotoArtwork(
                photo = suggestion.photo,
                contentDescription = suggestion.photo.caption.ifBlank { suggestion.suggestedLocationName },
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = suggestion.suggestedLocationName,
                        style = DecoType.Place,
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    SmartLocationSourceBadge(source = suggestion.source)
                }
                Text(
                    text = suggestion.evidenceText,
                    style = DecoType.Meta,
                    color = InkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

