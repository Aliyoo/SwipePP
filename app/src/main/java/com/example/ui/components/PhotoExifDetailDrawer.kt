package com.example.ui.components

import android.app.Activity
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageFormat
import com.example.data.MediaShareAndExifHelper
import com.example.data.PhotoExifSummary
import com.example.data.PhotoItemEntity
import com.example.data.smarttag.ImageQualityAnalyzer
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PhotoExifDetailDrawer(
    photo: PhotoItemEntity,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exif by remember(photo.id, photo.contentUri) { mutableStateOf<PhotoExifSummary?>(null) }
    var isPreparingShare by remember { mutableStateOf(false) }
    var pendingEditTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(photo.id, photo.contentUri) {
        exif = MediaShareAndExifHelper.readExifSummary(context, photo)
    }

    val shareChooserTitle = stringResource(R.string.lightbox_share_chooser_title)
    val privacyShareTitle = stringResource(R.string.lightbox_privacy_share_chooser_title)
    val editChooserTitle = stringResource(R.string.lightbox_edit_chooser_title)
    val privacyShareFailed = stringResource(R.string.lightbox_privacy_share_failed)
    val editLaunchFailed = stringResource(R.string.lightbox_edit_launch_failed)
    val editPermissionDenied = stringResource(R.string.lightbox_edit_permission_denied)

    fun launchExternalEditor(contentUri: String, mimeType: String, grantWritePermission: Boolean) {
        val launched = MediaShareAndExifHelper.launchEditIntent(
            context, Uri.parse(contentUri), mimeType, editChooserTitle, grantWritePermission
        )
        if (!launched) {
            Toast.makeText(context, editLaunchFailed, Toast.LENGTH_SHORT).show()
        }
    }

    val writePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val target = pendingEditTarget
        pendingEditTarget = null
        if (result.resultCode == Activity.RESULT_OK && target != null) {
            launchExternalEditor(target.first, target.second, grantWritePermission = true)
        } else {
            Toast.makeText(context, editPermissionDenied, Toast.LENGTH_SHORT).show()
        }
    }

    // Keep the cap below the visible sheet viewport after top clearance and sheet chrome;
    // otherwise the content can fit inside the cap while its bottom is still clipped off-screen.
    val sheetMaxHeight = (LocalConfiguration.current.screenHeightDp * 0.58f).dp

    DecoBottomDrawer(
        onDismiss = onDismiss,
        modifier = Modifier.testTag("lightbox_exif_drawer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = sheetMaxHeight)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DecoSheetHeading(
                title = stringResource(R.string.lightbox_exif_sheet_title),
                ink = DecoInkOnGround,
                onDismiss = onDismiss
            )

            // Quick Actions for real device media
            val contentUri = photo.contentUri?.takeIf { !photo.isSample && it.startsWith("content://") }
            if (contentUri != null) {
                val mime = photo.mimeType ?: if (photo.isVideo) "video/*" else "image/*"
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExifQuickActionChip(
                        icon = DecoIconKind.SHARE,
                        label = stringResource(R.string.lightbox_action_share_original),
                        accent = false,
                        enabled = !isPreparingShare,
                        modifier = Modifier.testTag("exif_action_share_original"),
                        onClick = {
                            MediaShareAndExifHelper.launchShareIntent(
                                context, Uri.parse(contentUri), mime, shareChooserTitle
                            )
                        }
                    )
                    if (!photo.isVideo) {
                        ExifQuickActionChip(
                            icon = DecoIconKind.LOCK,
                            label = stringResource(R.string.lightbox_action_share_privacy),
                            accent = true,
                            enabled = !isPreparingShare,
                            modifier = Modifier.testTag("exif_action_share_privacy"),
                            onClick = {
                                isPreparingShare = true
                                scope.launch {
                                    val cleanUri = MediaShareAndExifHelper.preparePrivacyShareUri(context, photo)
                                    isPreparingShare = false
                                    if (cleanUri != null) {
                                        MediaShareAndExifHelper.launchShareIntent(
                                            context, cleanUri, mime, privacyShareTitle
                                        )
                                    } else {
                                        Toast.makeText(context, privacyShareFailed, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )
                    }
                    ExifQuickActionChip(
                        icon = DecoIconKind.EDIT,
                        label = stringResource(R.string.lightbox_action_edit_external),
                        accent = false,
                        enabled = !isPreparingShare,
                        modifier = Modifier.testTag("exif_action_edit_external"),
                        onClick = {
                            val uri = Uri.parse(contentUri)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                val writeRequest = runCatching {
                                    MediaStore.createWriteRequest(context.contentResolver, listOf(uri))
                                }.getOrNull()
                                if (writeRequest != null) {
                                    pendingEditTarget = contentUri to mime
                                    runCatching {
                                        writePermissionLauncher.launch(
                                            IntentSenderRequest.Builder(writeRequest.intentSender).build()
                                        )
                                    }.onFailure {
                                        Toast.makeText(context, editLaunchFailed, Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    launchExternalEditor(contentUri, mime, grantWritePermission = false)
                                }
                            } else {
                                launchExternalEditor(contentUri, mime, grantWritePermission = false)
                            }
                        }
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.lightbox_sample_share_hint),
                    style = DecoType.Meta,
                    color = DecoInkOnGround.copy(alpha = 0.65f)
                )
            }

            // Section 1: Capture EXIF (if available)
            val summary = exif
            if (summary != null && (summary.cameraLabel != null || summary.lensModel != null || summary.exposureSummary != null)) {
                ExifSectionCard(title = stringResource(R.string.lightbox_exif_section_capture)) {
                    summary.cameraLabel?.let {
                        ExifSpecRow(stringResource(R.string.lightbox_exif_camera), it)
                    }
                    summary.lensModel?.let {
                        ExifSpecRow(stringResource(R.string.lightbox_exif_lens), it)
                    }
                    summary.exposureSummary?.let {
                        ExifSpecRow(stringResource(R.string.lightbox_exif_exposure), it, mono = true)
                    }
                }
            }

            // Section 2: File & Quality
            ExifSectionCard(title = stringResource(R.string.lightbox_exif_section_file)) {
                if (photo.widthPx > 0 && photo.heightPx > 0) {
                    ExifSpecRow(
                        stringResource(R.string.lightbox_exif_resolution),
                        "${photo.widthPx} × ${photo.heightPx}",
                        mono = true
                    )
                }
                ExifSpecRow(
                    stringResource(R.string.lightbox_exif_size),
                    formatStorageSize(photo.fileSizeBytes),
                    mono = true
                )
                val photoFormatLabel = when (val format = photo.imageFormatKind) {
                    ImageFormat.UNKNOWN -> stringResource(R.string.lightbox_exif_format_unrecognized)
                    else -> format.name
                }
                val formatLabel = buildString {
                    if (photo.isVideo) {
                        append("VIDEO")
                        if (photo.durationMs > 0) append(" · ${formatVideoDuration(photo.durationMs)}")
                    } else {
                        append(photoFormatLabel)
                        if (photo.isLivePhoto) append(" · LIVE")
                    }
                }
                val formatHasDataGlyphs = photo.isVideo || photo.isLivePhoto || photo.imageFormatKind != ImageFormat.UNKNOWN
                ExifSpecRow(stringResource(R.string.lightbox_exif_format), formatLabel, mono = formatHasDataGlyphs)
                photo.bucketName?.takeIf { it.isNotBlank() }?.let {
                    ExifSpecRow(stringResource(R.string.lightbox_exif_album), it)
                }
                if (!photo.isVideo) {
                    val qualityLabel = when (photo.visualVariant.uppercase(Locale.US)) {
                        ImageQualityAnalyzer.VARIANT_BLURRY -> stringResource(R.string.lightbox_exif_quality_blurry, photo.qualityScore)
                        ImageQualityAnalyzer.VARIANT_DARK -> stringResource(R.string.lightbox_exif_quality_dark, photo.qualityScore)
                        ImageQualityAnalyzer.VARIANT_OVEREXPOSED -> stringResource(R.string.lightbox_exif_quality_overexposed, photo.qualityScore)
                        else -> stringResource(R.string.lightbox_exif_quality_crisp, photo.qualityScore)
                    }
                    ExifSpecRow(stringResource(R.string.lightbox_exif_quality), qualityLabel, mono = true)
                }
            }

            // Section 3: Time & Location
            ExifSectionCard(title = stringResource(R.string.lightbox_exif_section_location)) {
                ExifSpecRow(
                    stringResource(R.string.lightbox_exif_taken_at),
                    formatPhotoDateTime(photo.takenAtMillis),
                    mono = true
                )
                photo.locationName?.takeIf { it.isNotBlank() }?.let {
                    ExifSpecRow(stringResource(R.string.lightbox_exif_place), it)
                }
                val lat = summary?.latitude ?: photo.latitude
                val lon = summary?.longitude ?: photo.longitude
                if (lat != null && lon != null) {
                    ExifSpecRow(
                        stringResource(R.string.lightbox_exif_coordinates),
                        String.format(Locale.US, "%.5f, %.5f", lat, lon),
                        mono = true
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun ExifQuickActionChip(
    icon: DecoIconKind,
    label: String,
    accent: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (accent) DecoVerm else DecoMat
    val fg = if (accent) DecoPaperCream else DecoInkOnGround
    val border = if (accent) DecoVerm else DecoGold.copy(alpha = 0.55f)
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(3.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = modifier.heightIn(min = 44.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DecoIcon(kind = icon, color = fg, iconSize = 15.dp)
            Text(
                text = label,
                style = DecoType.Action,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ExifSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(DecoMat, RoundedCornerShape(3.dp))
            .border(0.9.dp, DecoGold.copy(alpha = 0.40f), RoundedCornerShape(3.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = DecoType.Meta,
            color = DecoGold,
            fontWeight = FontWeight.SemiBold
        )
        HorizontalDivider(thickness = 0.75.dp, color = DecoGold.copy(alpha = 0.25f))
        content()
    }
}

@Composable
private fun ExifSpecRow(
    label: String,
    value: String,
    mono: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = DecoType.Meta,
            color = DecoInkOnGround.copy(alpha = 0.68f),
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            fontFamily = if (mono) JetBrainsMonoFontFamily else DecoType.Reading.fontFamily,
            fontSize = if (mono) 12.sp else 13.sp,
            color = DecoInkOnGround,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
