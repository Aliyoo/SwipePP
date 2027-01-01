package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MediaSubtype
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.ResolvedGeoLocation
import com.example.data.SameDayLocationMatch
import com.example.data.SimilarityGroupCategory
import com.example.data.inferSameDayLocations
import com.example.sensor.rememberHapticEngine
import com.example.ui.FlipYearUiState
import com.example.ui.GalleryEntry
import com.example.ui.components.BatchLocationEditorSheet
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconControl
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoPaperGround
import com.example.ui.components.GallerySmartFilter
import com.example.ui.components.formatStorageSize
import com.example.ui.domain.SmartLocationInferenceResult
import com.example.ui.screens.issue.DoubleRule
import com.example.ui.screens.issue.EditorialText
import com.example.ui.screens.issue.FittedArtText
import com.example.ui.screens.issue.MonoLine
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.DecoVermInk
import kotlinx.coroutines.CancellationException

private val workbenchCorner = RoundedCornerShape(3.dp)
private const val WORKBENCH_LARGE_PHOTO_BYTES = 3_000_000L
private const val WORKBENCH_LARGE_VIDEO_BYTES = 25L * 1024L * 1024L

/**
 * 统一核心清理整理工作台（Editorial Deco）
 * 将「智能相似清理（区别于连拍）」「连拍堆栈优选」「智能位置补全（多信号+地图选点）」
 * 与「模糊/截图/大图/最近移出」汇聚在一处，提供总览与一键直达工作流。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CleanupWorkbenchScreen(
    uiState: FlipYearUiState,
    onBack: () -> Unit,
    onOpenGalleryFilter: (filter: GallerySmartFilter, autoSequentialSimilar: Boolean) -> Unit,
    onStartSimilarityIndex: () -> Unit,
    onCancelSimilarityIndex: () -> Unit,
    onOpenVault: () -> Unit,
    onGeocodeLocation: suspend (String) -> ResolvedGeoLocation?,
    onInferSmartLocations: suspend (List<PhotoItemEntity>) -> SmartLocationInferenceResult,
    onReverseGeocodeLocation: suspend (Double, Double) -> ResolvedGeoLocation,
    onBatchManualLocation: (List<PhotoItemEntity>, String, Double, Double, Boolean) -> Unit,
    onBatchSameDayLocation: (List<SameDayLocationMatch>, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val haptics = rememberHapticEngine()

    val activePhotos = remember(uiState.allAccessiblePhotos) {
        uiState.allAccessiblePhotos.filter {
            it.photoStatus != PhotoStatus.TRASHED && it.photoStatus != PhotoStatus.PURGED
        }
    }
    val activePhotoIds = remember(activePhotos) { activePhotos.mapTo(HashSet()) { it.id } }

    // 相似照片统计（仅保留当前仍活跃且 >=2 张的组）
    val activeSimilarGroups = remember(uiState.similarityGroups, activePhotoIds) {
        uiState.similarityGroups.filter { group ->
            group.photoIdsCsv.split(',').mapNotNull { it.toLongOrNull() }.count { it in activePhotoIds } >= 2
        }
    }
    val similarReclaimableBytes = remember(activeSimilarGroups) {
        activeSimilarGroups.sumOf { it.reclaimableBytes }
    }
    val dupGroupCount = remember(activeSimilarGroups) {
        activeSimilarGroups.count { it.categoryKind == SimilarityGroupCategory.EXACT_DUPLICATE }
    }
    val retakeGroupCount = remember(activeSimilarGroups) {
        activeSimilarGroups.count { it.categoryKind == SimilarityGroupCategory.SAME_SCENE_RETAKE }
    }
    val lookalikeGroupCount = remember(activeSimilarGroups) {
        activeSimilarGroups.count { it.categoryKind == SimilarityGroupCategory.VISUAL_LOOKALIKE }
    }

    // 连拍堆栈统计（与相似照片严格区分）
    val burstEntries = remember(uiState.galleryEntries) {
        uiState.galleryEntries.filterIsInstance<GalleryEntry.Burst>()
    }
    val burstPhotoCount = remember(burstEntries) { burstEntries.sumOf { it.photos.size } }
    val burstReclaimableBytes = remember(burstEntries) {
        burstEntries.sumOf { burst ->
            val bestId = burst.bestPhoto.id
            burst.photos.filter { it.id != bestId }.sumOf { it.fileSizeBytes }
        }
    }

    // 位置补全统计与后台轻量预推断
    val unlocatedPhotos = uiState.unlocatedPhotos
    var smartPreviewResult by remember { mutableStateOf<SmartLocationInferenceResult?>(null) }
    val unlocatedIdsKey = remember(unlocatedPhotos) { unlocatedPhotos.map { it.id } }
    LaunchedEffect(unlocatedIdsKey) {
        if (unlocatedPhotos.isEmpty()) {
            smartPreviewResult = null
            return@LaunchedEffect
        }
        smartPreviewResult = try {
            onInferSmartLocations(unlocatedPhotos)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    // 专项减负统计
    val blurryPhotos = remember(activePhotos) { activePhotos.filter { it.isBlurryOrLowQuality() } }
    val screenshotAndChatPhotos = remember(activePhotos) {
        activePhotos.filter {
            it.mediaSubtypeKind in setOf(MediaSubtype.SCREENSHOT, MediaSubtype.CHAT_SAVE, MediaSubtype.DOWNLOAD)
        }
    }
    val largePhotosCount = remember(activePhotos) {
        activePhotos.count { !it.isVideo && it.fileSizeBytes >= WORKBENCH_LARGE_PHOTO_BYTES }
    }
    val largeVideosCount = remember(activePhotos) {
        activePhotos.count { it.isVideo && it.fileSizeBytes >= WORKBENCH_LARGE_VIDEO_BYTES }
    }
    val largeMediaTotalCount = largePhotosCount + largeVideosCount
    val trashedPending = remember(uiState.trashedPhotos) { uiState.trashedPhotos.filter { !it.isSample } }
    val trashedPendingBytes = remember(trashedPending) { trashedPending.sumOf { it.fileSizeBytes } }

    val totalEstimatedReclaimable = remember(
        similarReclaimableBytes,
        burstReclaimableBytes,
        blurryPhotos,
        trashedPendingBytes
    ) {
        similarReclaimableBytes + burstReclaimableBytes + blurryPhotos.sumOf { it.fileSizeBytes } + trashedPendingBytes
    }

    var showLocationSheet by remember { mutableStateOf(false) }
    var openLocationWithMapPicker by remember { mutableStateOf(false) }

    DecoPaperGround(
        modifier = modifier
            .fillMaxSize()
            .testTag("cleanup_workbench_screen")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .widthIn(max = 640.dp)
                    .align(Alignment.TopCenter)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Masthead
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DecoIconControl(
                        kind = DecoIconKind.ARROW_BACK,
                        contentDescription = stringResource(R.string.workbench_back_cd),
                        tint = DecoInkOnGround,
                        onClick = onBack,
                        modifier = Modifier.testTag("workbench_back_button")
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        MonoLine(
                            text = stringResource(R.string.workbench_kicker),
                            color = DecoGold,
                            size = 10.sp
                        )
                        FittedArtText(
                            text = stringResource(R.string.workbench_title),
                            baseStyle = EditorialText.disp(28.sp, DecoInkOnGround, spacing = 3.sp),
                            color = DecoInkOnGround,
                            maxFontSize = 28.sp,
                            minFontSize = 20.sp
                        )
                    }
                }
                DoubleRule()

                // Hero overview ledger card
                Surface(
                    shape = workbenchCorner,
                    color = DecoGroundDeep,
                    border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.50f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workbench_overview_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.workbench_reclaimable_label),
                            style = DecoType.Meta,
                            color = DecoInkOnGround.copy(alpha = 0.72f)
                        )
                        Text(
                            text = formatStorageSize(totalEstimatedReclaimable),
                            style = EditorialText.disp(32.sp, DecoGold, spacing = 1.sp),
                            color = DecoGold
                        )
                        Text(
                            text = stringResource(
                                R.string.workbench_pending_overview,
                                activeSimilarGroups.size,
                                burstEntries.size,
                                unlocatedPhotos.size
                            ),
                            style = DecoType.Meta,
                            color = DecoInkOnGround.copy(alpha = 0.80f)
                        )
                    }
                }

                // 1. Smart Similar Photo Cleanup Card
                Surface(
                    shape = workbenchCorner,
                    color = DecoInkOnGround.copy(alpha = 0.04f),
                    border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.48f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workbench_card_similar")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = workbenchCorner,
                                color = DecoGold.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.55f)),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    DecoIcon(DecoIconKind.LAYERS, DecoGold, iconSize = 20.dp)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.workbench_card_similar_title),
                                    style = DecoType.Section,
                                    color = DecoInkOnGround
                                )
                                Text(
                                    text = stringResource(R.string.workbench_card_similar_subtitle),
                                    style = DecoType.Meta,
                                    color = DecoInkOnGround.copy(alpha = 0.72f)
                                )
                            }
                        }

                        if (uiState.isIndexingSimilarity) {
                            val total = uiState.similarityIndexTotal.coerceAtLeast(1)
                            val progress = (uiState.similarityIndexProcessed.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = uiState.similarityIndexMessage.orEmpty().ifBlank {
                                        stringResource(R.string.gallery_similarity_fingerprints)
                                    },
                                    style = DecoType.Meta,
                                    color = DecoGold
                                )
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = DecoGold,
                                    trackColor = DecoInkOnGround.copy(alpha = 0.12f),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            val statusLine = when {
                                activeSimilarGroups.isNotEmpty() -> stringResource(
                                    R.string.workbench_card_similar_stats,
                                    activeSimilarGroups.size,
                                    formatStorageSize(similarReclaimableBytes)
                                )
                                !uiState.similarityScanCompleted -> stringResource(
                                    R.string.workbench_card_similar_unscanned
                                )
                                else -> stringResource(R.string.workbench_card_similar_empty)
                            }
                            Text(
                                text = statusLine,
                                style = DecoType.Reading,
                                color = DecoInkOnGround.copy(alpha = 0.88f)
                            )

                            if (activeSimilarGroups.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (dupGroupCount > 0) {
                                        WorkbenchMetricPill(
                                            "${stringResource(R.string.gallery_similarity_cat_duplicate)} $dupGroupCount"
                                        )
                                    }
                                    if (retakeGroupCount > 0) {
                                        WorkbenchMetricPill(
                                            "${stringResource(R.string.gallery_similarity_cat_retake)} $retakeGroupCount"
                                        )
                                    }
                                    if (lookalikeGroupCount > 0) {
                                        WorkbenchMetricPill(
                                            "${stringResource(R.string.gallery_similarity_cat_lookalike)} $lookalikeGroupCount"
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            when {
                                uiState.isIndexingSimilarity -> {
                                    WorkbenchSecondaryButton(
                                        label = stringResource(R.string.action_cancel),
                                        onClick = onCancelSimilarityIndex,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("workbench_similar_cancel_button")
                                    )
                                }
                                activeSimilarGroups.isNotEmpty() -> {
                                    WorkbenchPrimaryButton(
                                        label = stringResource(R.string.workbench_card_similar_action),
                                        icon = DecoIconKind.SPARKLE,
                                        onClick = {
                                            haptics.pageFlipLift()
                                            onOpenGalleryFilter(GallerySmartFilter.SIMILAR_PHOTOS, true)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("workbench_similar_sequential_button")
                                    )
                                    WorkbenchSecondaryButton(
                                        label = stringResource(R.string.gallery_tools_similar),
                                        onClick = {
                                            haptics.pageFlipLift()
                                            onOpenGalleryFilter(GallerySmartFilter.SIMILAR_PHOTOS, false)
                                        },
                                        modifier = Modifier
                                            .weight(0.85f)
                                            .testTag("workbench_similar_browse_button")
                                    )
                                }
                                else -> {
                                    WorkbenchPrimaryButton(
                                        label = stringResource(R.string.workbench_card_similar_scan),
                                        icon = DecoIconKind.REFRESH,
                                        onClick = {
                                            haptics.pageFlipLift()
                                            onStartSimilarityIndex()
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("workbench_similar_scan_button")
                                    )
                                    WorkbenchSecondaryButton(
                                        label = stringResource(R.string.gallery_tools_similar),
                                        onClick = {
                                            haptics.pageFlipLift()
                                            onOpenGalleryFilter(GallerySmartFilter.SIMILAR_PHOTOS, false)
                                        },
                                        modifier = Modifier
                                            .weight(0.85f)
                                            .testTag("workbench_similar_browse_button")
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Burst Stack Best-Shot Card (distinct from similar photos)
                Surface(
                    shape = workbenchCorner,
                    color = DecoInkOnGround.copy(alpha = 0.04f),
                    border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.38f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workbench_card_burst")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = workbenchCorner,
                                color = DecoGold.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.45f)),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    DecoIcon(DecoIconKind.BURST, DecoGold, iconSize = 20.dp)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.workbench_card_burst_title),
                                    style = DecoType.Section,
                                    color = DecoInkOnGround
                                )
                                Text(
                                    text = stringResource(R.string.workbench_card_burst_subtitle),
                                    style = DecoType.Meta,
                                    color = DecoInkOnGround.copy(alpha = 0.72f)
                                )
                            }
                        }
                        Text(
                            text = if (burstEntries.isNotEmpty()) {
                                stringResource(
                                    R.string.workbench_card_burst_stats,
                                    burstEntries.size,
                                    burstPhotoCount
                                )
                            } else {
                                stringResource(R.string.workbench_card_burst_empty)
                            },
                            style = DecoType.Reading,
                            color = DecoInkOnGround.copy(alpha = 0.88f)
                        )
                        WorkbenchSecondaryButton(
                            label = stringResource(R.string.workbench_card_burst_action),
                            enabled = burstEntries.isNotEmpty(),
                            onClick = {
                                haptics.pageFlipLift()
                                onOpenGalleryFilter(GallerySmartFilter.BURSTS, false)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("workbench_burst_action_button")
                        )
                    }
                }

                // 3. Smart Location Completion Card
                Surface(
                    shape = workbenchCorner,
                    color = DecoInkOnGround.copy(alpha = 0.04f),
                    border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.48f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workbench_card_location")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = workbenchCorner,
                                color = DecoGold.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.55f)),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    DecoIcon(DecoIconKind.EDIT_LOCATION, DecoGold, iconSize = 20.dp)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.workbench_card_location_title),
                                    style = DecoType.Section,
                                    color = DecoInkOnGround
                                )
                                Text(
                                    text = stringResource(R.string.workbench_card_location_subtitle),
                                    style = DecoType.Meta,
                                    color = DecoInkOnGround.copy(alpha = 0.72f)
                                )
                            }
                        }

                        val highReadyCount = smartPreviewResult?.highConfidence?.size ?: 0
                        val locationSummary = when {
                            unlocatedPhotos.isEmpty() -> stringResource(R.string.workbench_card_location_empty)
                            highReadyCount > 0 -> stringResource(
                                R.string.workbench_card_location_inferred,
                                unlocatedPhotos.size,
                                highReadyCount
                            )
                            else -> stringResource(R.string.workbench_card_location_stats, unlocatedPhotos.size)
                        }
                        Text(
                            text = locationSummary,
                            style = DecoType.Reading,
                            color = DecoInkOnGround.copy(alpha = 0.88f)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WorkbenchPrimaryButton(
                                label = stringResource(R.string.workbench_card_location_action),
                                icon = DecoIconKind.GPS,
                                enabled = unlocatedPhotos.isNotEmpty(),
                                onClick = {
                                    haptics.pageFlipLift()
                                    openLocationWithMapPicker = false
                                    showLocationSheet = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("workbench_location_smart_button")
                            )
                            WorkbenchSecondaryButton(
                                label = stringResource(R.string.workbench_card_location_map_action),
                                enabled = unlocatedPhotos.isNotEmpty(),
                                onClick = {
                                    haptics.pageFlipLift()
                                    openLocationWithMapPicker = true
                                    showLocationSheet = true
                                },
                                modifier = Modifier
                                    .weight(0.85f)
                                    .testTag("workbench_location_map_button")
                            )
                        }
                    }
                }

                // 4. Secondary 2x2 Specialized Cleanup Tools
                Text(
                    text = stringResource(R.string.workbench_section_space),
                    style = DecoType.Section,
                    color = DecoInkOnGround.copy(alpha = 0.82f),
                    modifier = Modifier.padding(top = 4.dp)
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WorkbenchToolTile(
                            title = stringResource(R.string.workbench_tool_blurry),
                            meta = stringResource(R.string.workbench_tool_count_items, blurryPhotos.size),
                            icon = DecoIconKind.CENTER_FOCUS,
                            onClick = {
                                haptics.pageFlipLift()
                                onOpenGalleryFilter(GallerySmartFilter.BLURRY_LOW_QUALITY, false)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("workbench_tool_blurry")
                        )
                        WorkbenchToolTile(
                            title = stringResource(R.string.workbench_tool_screenshots),
                            meta = stringResource(R.string.workbench_tool_count_items, screenshotAndChatPhotos.size),
                            icon = DecoIconKind.PHONE,
                            onClick = {
                                haptics.pageFlipLift()
                                onOpenGalleryFilter(GallerySmartFilter.SCREENSHOTS, false)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("workbench_tool_screenshots")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WorkbenchToolTile(
                            title = stringResource(R.string.workbench_tool_large_media),
                            meta = stringResource(R.string.workbench_tool_count_items, largeMediaTotalCount),
                            icon = DecoIconKind.COMPRESS,
                            onClick = {
                                haptics.pageFlipLift()
                                val targetFilter = if (largeVideosCount > largePhotosCount) {
                                    GallerySmartFilter.LARGE_VIDEOS
                                } else {
                                    GallerySmartFilter.LARGE_PHOTOS
                                }
                                onOpenGalleryFilter(targetFilter, false)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("workbench_tool_large_media")
                        )
                        WorkbenchToolTile(
                            title = stringResource(R.string.workbench_tool_vault),
                            meta = if (trashedPending.isNotEmpty()) {
                                stringResource(
                                    R.string.workbench_tool_vault_meta,
                                    trashedPending.size,
                                    formatStorageSize(trashedPendingBytes)
                                )
                            } else {
                                stringResource(R.string.workbench_tool_count_items, 0)
                            },
                            icon = DecoIconKind.VAULT,
                            accentVermilion = trashedPending.isNotEmpty(),
                            onClick = {
                                haptics.pageFlipLift()
                                onOpenVault()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("workbench_tool_vault")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showLocationSheet && unlocatedPhotos.isNotEmpty()) {
        val sameDayMatches = remember(unlocatedPhotos, uiState.allPhotos) {
            inferSameDayLocations(unlocatedPhotos, uiState.allPhotos)
        }
        BatchLocationEditorSheet(
            targetPhotos = unlocatedPhotos,
            existingClusters = uiState.locationClusters,
            sameDayMatches = sameDayMatches,
            onResolveQuery = onGeocodeLocation,
            onApplySameDayInference = { matches, writeExif ->
                haptics.swipeKeepConfirm()
                onBatchSameDayLocation(matches, writeExif)
                showLocationSheet = false
            },
            onConfirmManualLocation = { locName, lat, lon, writeExif ->
                haptics.swipeKeepConfirm()
                onBatchManualLocation(unlocatedPhotos, locName, lat, lon, writeExif)
                showLocationSheet = false
            },
            onDismiss = { showLocationSheet = false },
            smartInferenceLoader = { onInferSmartLocations(unlocatedPhotos) },
            onReverseGeocode = onReverseGeocodeLocation,
            initialOpenMapPicker = openLocationWithMapPicker
        )
    }
}

@Composable
private fun WorkbenchMetricPill(text: String) {
    Surface(
        shape = workbenchCorner,
        color = DecoGold.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.35f))
    ) {
        Text(
            text = text,
            style = DecoType.Stamp,
            color = DecoInkOnGround,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun WorkbenchPrimaryButton(
    label: String,
    icon: DecoIconKind,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = workbenchCorner,
        color = if (enabled) DecoVerm else DecoInkOnGround.copy(alpha = 0.12f),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            DecoIcon(
                kind = icon,
                color = if (enabled) DecoPaperCream else DecoInkOnGround.copy(alpha = 0.45f),
                iconSize = 16.dp
            )
            Text(
                text = label,
                style = DecoType.Action,
                color = if (enabled) DecoPaperCream else DecoInkOnGround.copy(alpha = 0.45f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp)
            )
        }
    }
}

@Composable
private fun WorkbenchSecondaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = workbenchCorner,
        color = DecoGold.copy(alpha = if (enabled) 0.12f else 0.04f),
        border = BorderStroke(
            1.dp,
            DecoGold.copy(alpha = if (enabled) 0.58f else 0.22f)
        ),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = DecoType.Action,
                color = if (enabled) DecoInkOnGround else DecoInkOnGround.copy(alpha = 0.45f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun WorkbenchToolTile(
    title: String,
    meta: String,
    icon: DecoIconKind,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentVermilion: Boolean = false
) {
    val accent = if (accentVermilion) DecoVermInk else DecoGold
    Surface(
        onClick = onClick,
        shape = workbenchCorner,
        color = DecoInkOnGround.copy(alpha = 0.04f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.36f)),
        modifier = modifier.heightIn(min = 84.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DecoIcon(icon, accent, iconSize = 18.dp)
                DecoIcon(DecoIconKind.CHEVRON_RIGHT, DecoInkOnGround.copy(alpha = 0.48f), iconSize = 14.dp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = DecoType.Place,
                    color = DecoInkOnGround,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = meta,
                    style = DecoType.Meta,
                    color = DecoInkOnGround.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
