package com.example.ui.screens.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MediaAccessLevel
import com.example.ui.BackgroundWorkKind
import com.example.ui.FlipYearUiState
import com.example.ui.ScanErrorKind
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoType

internal enum class GalleryStatusRetry {
    SCAN,
    GPS,
    BACKGROUND
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GalleryAccessStatusDrawer(
    uiState: FlipYearUiState,
    unlocatedCountInFilter: Int,
    retryInProgress: GalleryStatusRetry?,
    retryResult: String?,
    onRequestMediaPermission: () -> Unit,
    onRetryScanDeviceMedia: () -> Unit,
    onRetryFailedBackgroundWork: () -> Unit,
    onTriggerGpsBackfill: (Boolean) -> Unit,
    onRetryRequested: (GalleryStatusRetry) -> Unit,
    onDismiss: () -> Unit
) {
    GalleryActionsDrawer(
        title = stringResource(R.string.gallery_access_status_title),
        onDismiss = onDismiss,
        modifier = Modifier.testTag("gallery_access_status_panel")
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val accessLabel = when (uiState.mediaAccessLevel) {
                MediaAccessLevel.NONE -> R.string.gallery_status_access_none
                MediaAccessLevel.PARTIAL -> R.string.gallery_status_access_partial
                MediaAccessLevel.FULL -> R.string.gallery_status_access_full
            }
            Text(
                text = stringResource(accessLabel),
                style = DecoType.Action,
                color = DecoInkOnGround
            )
            if (uiState.mediaAccessLevel != MediaAccessLevel.NONE && uiState.inaccessibleMediaCount > 0) {
                StatusLine(stringResource(R.string.gallery_status_known_unavailable, uiState.inaccessibleMediaCount))
            }

            val scanErrorText = uiState.scanError?.let { error ->
                when (error.kind) {
                    ScanErrorKind.PERMISSION_NONE -> R.string.scan_error_permission_none
                    ScanErrorKind.PERMISSION_PARTIAL -> R.string.scan_error_permission_partial
                    ScanErrorKind.IMAGE_QUERY_FAILED -> R.string.scan_error_images
                    ScanErrorKind.VIDEO_QUERY_FAILED -> R.string.scan_error_videos
                    ScanErrorKind.QUERY_FAILED -> R.string.scan_error_query_failed
                    ScanErrorKind.IO_FAILED -> R.string.scan_error_io_failed
                    ScanErrorKind.COMPRESSION_RECOVERY_FAILED -> R.string.scan_error_compression_recovery
                    ScanErrorKind.TRASH_RECONCILIATION_FAILED -> R.string.scan_error_trash_reconciliation
                    ScanErrorKind.UNKNOWN -> R.string.scan_error_unknown
                }
            }
            if (uiState.isScanningDevice) {
                StatusLine(stringResource(R.string.gallery_media_scan_in_progress))
            } else if (scanErrorText != null) {
                StatusLine(stringResource(scanErrorText))
            }

            if (!uiState.hasMediaLocationPermission) {
                StatusLine(stringResource(R.string.map_location_permission_title))
            } else if (unlocatedCountInFilter > 0) {
                StatusLine(stringResource(R.string.gallery_missing_location_count, unlocatedCountInFilter))
            }

            if (uiState.isIndexingGps) {
                StatusLine(stringResource(R.string.gallery_gps_index_progress, uiState.gpsIndexedCount, uiState.gpsTotalCount))
            }
            if (uiState.isIndexingSmartTags) {
                StatusLine(stringResource(R.string.gallery_smart_tag_index_progress, uiState.smartTagAttemptedCount, uiState.smartTagRunTotalCount))
            }

            uiState.backgroundWorkFailures.values.forEach { failure ->
                val message = when (failure.kind) {
                    BackgroundWorkKind.GPS -> R.string.background_issue_gps
                    BackgroundWorkKind.MEDIA_PROBE -> R.string.background_issue_media_probe
                    BackgroundWorkKind.OCR_TEXT -> R.string.background_issue_ocr_text
                    BackgroundWorkKind.SMART_TAGS -> R.string.gallery_background_index_failed
                }
                StatusLine(stringResource(message, failure.failedCount, failure.lastError))
            }
            if (uiState.smartTagFailedCount > 0 && uiState.backgroundWorkFailures[BackgroundWorkKind.SMART_TAGS] == null) {
                StatusLine(stringResource(R.string.gallery_smart_tag_index_failed, uiState.smartTagFailedCount))
            }

            val hasStatusDetail = uiState.mediaAccessLevel != MediaAccessLevel.FULL ||
                uiState.inaccessibleMediaCount > 0 || uiState.isScanningDevice || uiState.isIndexingGps ||
                uiState.isIndexingSmartTags || uiState.scanError != null || uiState.backgroundWorkFailures.isNotEmpty() ||
                uiState.smartTagFailedCount > 0 || !uiState.hasMediaLocationPermission || unlocatedCountInFilter > 0
            if (!hasStatusDetail) {
                StatusLine(stringResource(R.string.gallery_status_all_clear))
            }

            val isRetryBusy = retryInProgress != null || uiState.isRetryingBackgroundWork
            if (retryInProgress != null || uiState.isRetryingBackgroundWork) {
                val progressLabel = when (retryInProgress) {
                    GalleryStatusRetry.SCAN -> R.string.gallery_status_retry_scan_progress
                    GalleryStatusRetry.GPS -> R.string.gallery_status_retry_gps_progress
                    GalleryStatusRetry.BACKGROUND -> R.string.gallery_status_retry_index_progress
                    null -> R.string.gallery_status_retry_progress
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = DecoGold,
                        strokeWidth = 2.dp
                    )
                    Text(stringResource(progressLabel), style = DecoType.Meta, color = DecoInkOnGround)
                }
            }

            retryResult?.let { result ->
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = DecoGold.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth().testTag("gallery_retry_result")
                ) {
                    Text(
                        result,
                        style = DecoType.Meta,
                        color = DecoInkOnGround,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                if (uiState.mediaAccessLevel != MediaAccessLevel.FULL) {
                    val permissionAction = if (uiState.mediaAccessLevel == MediaAccessLevel.NONE) {
                        R.string.action_grant_media
                    } else R.string.gallery_action_expand_media_access
                    TextButton(
                        onClick = onRequestMediaPermission,
                        modifier = Modifier.testTag("gallery_status_expand_access")
                    ) { Text(stringResource(permissionAction), color = DecoGold) }
                }
                if (!uiState.hasMediaLocationPermission) {
                    TextButton(
                        onClick = onRequestMediaPermission,
                        modifier = Modifier.testTag("gallery_status_location_permission")
                    ) { Text(stringResource(R.string.gallery_action_location_permission), color = DecoGold) }
                } else if ((unlocatedCountInFilter > 0 || BackgroundWorkKind.GPS in uiState.backgroundWorkFailures) &&
                    !uiState.isIndexingGps
                ) {
                    TextButton(
                        onClick = {
                            onRetryRequested(GalleryStatusRetry.GPS)
                            onTriggerGpsBackfill(true)
                        },
                        enabled = !isRetryBusy,
                        modifier = Modifier.testTag("gallery_status_reparse_location")
                    ) { Text(stringResource(R.string.gallery_action_reparse_location), color = DecoGold) }
                }
                if (
                    uiState.scanError != null && !uiState.isScanningDevice &&
                    uiState.scanError.kind != ScanErrorKind.PERMISSION_NONE &&
                    uiState.scanError.kind != ScanErrorKind.PERMISSION_PARTIAL
                ) {
                    TextButton(
                        onClick = {
                            onRetryRequested(GalleryStatusRetry.SCAN)
                            onRetryScanDeviceMedia()
                        },
                        enabled = !isRetryBusy,
                        modifier = Modifier.testTag("gallery_status_retry_scan")
                    ) { Text(stringResource(R.string.action_retry_scan), color = DecoGold) }
                }
                if ((uiState.backgroundWorkFailures.isNotEmpty() || uiState.smartTagFailedCount > 0) &&
                    !uiState.isRetryingBackgroundWork
                ) {
                    TextButton(
                        onClick = {
                            onRetryRequested(GalleryStatusRetry.BACKGROUND)
                            onRetryFailedBackgroundWork()
                        },
                        enabled = !isRetryBusy,
                        modifier = Modifier.testTag("gallery_status_retry_index")
                    ) { Text(stringResource(R.string.action_retry), color = DecoGold) }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun StatusLine(text: String) {
    Text(text, style = DecoType.Meta, color = DecoInkOnGround.copy(alpha = 0.82f))
}
