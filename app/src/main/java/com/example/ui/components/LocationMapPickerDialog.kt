package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.ResolvedGeoLocation
import com.example.ui.LocationCluster
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGround
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

/**
 * Full-screen Editorial Deco map coordinate picker reusing [InteractiveSlippyMap].
 * Automatically translates GCJ-02 <-> WGS-84 when [FootprintMapStyle.AMAP_ZH] is active
 * so returned coordinates are always canonical WGS-84 for Room & EXIF.
 */
@Composable
fun LocationMapPickerDialog(
    existingClusters: List<LocationCluster>,
    initialLatitude: Double? = null,
    initialLongitude: Double? = null,
    initialPlaceName: String = "",
    onReverseGeocode: (suspend (Double, Double) -> ResolvedGeoLocation)? = null,
    onConfirm: (placeName: String, latitude: Double, longitude: Double) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var mapStyleName by rememberSaveable { mutableStateOf(FootprintMapStyle.AMAP_ZH.name) }
    val mapStyle = remember(mapStyleName) {
        runCatching { FootprintMapStyle.valueOf(mapStyleName) }.getOrDefault(FootprintMapStyle.AMAP_ZH)
    }

    val startWgsLat = initialLatitude?.takeIf { it.isFinite() }
        ?: existingClusters.firstOrNull()?.latitude
        ?: CHINA_DEFAULT_LAT
    val startWgsLon = initialLongitude?.takeIf { it.isFinite() }
        ?: existingClusters.firstOrNull()?.longitude
        ?: CHINA_DEFAULT_LON
    val startZoom = if (initialLatitude != null && initialLongitude != null) 11.5f else 5.2f

    val (initDisplayLat, initDisplayLon) = remember(startWgsLat, startWgsLon, mapStyle) {
        if (mapStyle == FootprintMapStyle.AMAP_ZH && isInsideChinaMainland(startWgsLat, startWgsLon)) {
            wgs84ToGcj02(startWgsLat, startWgsLon)
        } else {
            startWgsLat to startWgsLon
        }
    }

    val cameraState = rememberSlippyMapCameraState(
        initialLat = initDisplayLat,
        initialLon = initDisplayLon,
        initialZoom = startZoom
    )

    val rawCenterLat = normYToLat(cameraState.centerY)
    val rawCenterLon = normXToLon(cameraState.centerX)
    val (wgsLat, wgsLon) = remember(rawCenterLat, rawCenterLon, mapStyle) {
        if (mapStyle == FootprintMapStyle.AMAP_ZH && isInsideChinaMainland(rawCenterLat, rawCenterLon)) {
            gcj02ToWgs84(rawCenterLat, rawCenterLon)
        } else {
            rawCenterLat to rawCenterLon
        }
    }

    var placeName by remember { mutableStateOf(initialPlaceName.trim()) }
    var userEditedName by remember { mutableStateOf(false) }
    var isResolving by remember { mutableStateOf(false) }

    val coordKey = remember(wgsLat, wgsLon) {
        String.format(Locale.US, "%.4f,%.4f", wgsLat, wgsLon)
    }

    LaunchedEffect(coordKey) {
        if (onReverseGeocode == null) return@LaunchedEffect
        delay(320L)
        isResolving = true
        try {
            val resolved = try {
                onReverseGeocode(wgsLat, wgsLon)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (resolved != null && (!userEditedName || placeName.isBlank())) {
                placeName = resolved.locationName
            }
        } finally {
            isResolving = false
        }
    }

    val formattedCoords = remember(wgsLat, wgsLon) {
        String.format(
            Locale.US,
            "%.4f°%s  %.4f°%s",
            abs(wgsLat), if (wgsLat >= 0) "N" else "S",
            abs(wgsLon), if (wgsLon >= 0) "E" else "W"
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(onBack = onDismiss)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DecoGround)
                .testTag("location_map_picker")
        ) {
            InteractiveSlippyMap(
                clusters = existingClusters,
                selectedCluster = null,
                cameraState = cameraState,
                mapStyle = mapStyle,
                onSelectCluster = { cluster ->
                    userEditedName = false
                    placeName = cluster.locationName
                    val (targetLat, targetLon) = if (mapStyle == FootprintMapStyle.AMAP_ZH &&
                        isInsideChinaMainland(cluster.latitude, cluster.longitude)
                    ) {
                        wgs84ToGcj02(cluster.latitude, cluster.longitude)
                    } else {
                        cluster.latitude to cluster.longitude
                    }
                    cameraState.animateToLatLng(
                        scope = scope,
                        lat = targetLat,
                        lon = targetLon,
                        targetZoom = cameraState.zoom.coerceAtLeast(10.5f),
                        verticalBiasFraction = 0f
                    )
                },
                onTileStatusChanged = {},
                onSelectGroup = { group ->
                    group.firstOrNull()?.let { cluster ->
                        userEditedName = false
                        placeName = cluster.locationName
                        val (targetLat, targetLon) = if (mapStyle == FootprintMapStyle.AMAP_ZH &&
                            isInsideChinaMainland(cluster.latitude, cluster.longitude)
                        ) {
                            wgs84ToGcj02(cluster.latitude, cluster.longitude)
                        } else {
                            cluster.latitude to cluster.longitude
                        }
                        cameraState.animateToLatLng(
                            scope = scope,
                            lat = targetLat,
                            lon = targetLon,
                            targetZoom = cameraState.zoom.coerceAtLeast(9.5f),
                            verticalBiasFraction = 0f
                        )
                    }
                },
                showJourneyArcs = false,
                modifier = Modifier.fillMaxSize()
            )

            // Fixed center Editorial Gold Crosshair Reticle
            val reticleGold = DecoGold
            val reticleVerm = DecoVerm
            Canvas(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(56.dp)
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val outerR = size.minDimension * 0.36f
                val innerGap = size.minDimension * 0.14f
                val strokePx = 2.dp.toPx()
                val shadowColor = Color.Black.copy(alpha = 0.35f)

                drawCircle(
                    color = shadowColor,
                    radius = outerR + 1.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(width = strokePx + 1.5.dp.toPx())
                )
                drawCircle(
                    color = reticleGold,
                    radius = outerR,
                    center = Offset(cx, cy),
                    style = Stroke(width = strokePx)
                )
                drawLine(reticleGold, Offset(cx, 2.dp.toPx()), Offset(cx, cy - innerGap), strokePx)
                drawLine(reticleGold, Offset(cx, cy + innerGap), Offset(cx, size.height - 2.dp.toPx()), strokePx)
                drawLine(reticleGold, Offset(2.dp.toPx(), cy), Offset(cx - innerGap, cy), strokePx)
                drawLine(reticleGold, Offset(cx + innerGap, cy), Offset(size.width - 2.dp.toPx(), cy), strokePx)
                drawCircle(color = reticleVerm, radius = 3.5.dp.toPx(), center = Offset(cx, cy))
            }

            // Top bar: back + title + style switch
            Surface(
                shape = RoundedCornerShape(3.dp),
                color = DecoGround.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.50f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DecoIconControl(
                        kind = DecoIconKind.ARROW_BACK,
                        contentDescription = stringResource(R.string.action_back),
                        tint = DecoInkOnGround,
                        onClick = onDismiss,
                        modifier = Modifier.testTag("location_map_picker_back")
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.smart_location_map_picker_title),
                            style = DecoType.Section,
                            color = DecoInkOnGround,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.smart_location_map_picker_hint),
                            style = DecoType.Meta,
                            color = DecoInkOnGround.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        onClick = {
                            val nextStyle = when (mapStyle) {
                                FootprintMapStyle.AMAP_ZH -> FootprintMapStyle.GLOBAL
                                FootprintMapStyle.GLOBAL -> FootprintMapStyle.VECTOR
                                else -> FootprintMapStyle.AMAP_ZH
                            }
                            // Preserve physical WGS-84 location across GCJ-02/WGS-84 style switch
                            val (nextLat, nextLon) = if (nextStyle == FootprintMapStyle.AMAP_ZH &&
                                isInsideChinaMainland(wgsLat, wgsLon)
                            ) {
                                wgs84ToGcj02(wgsLat, wgsLon)
                            } else {
                                wgsLat to wgsLon
                            }
                            mapStyleName = nextStyle.name
                            cameraState.centerX = lonToNormX(nextLon)
                            cameraState.centerY = latToNormY(nextLat).coerceIn(0.08, 0.92)
                        },
                        shape = RoundedCornerShape(3.dp),
                        color = DecoGold.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("location_map_picker_style_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Text(
                                text = mapStyle.label,
                                style = DecoType.Action,
                                color = DecoGold
                            )
                        }
                    }
                }
            }

            // Zoom +/- controls on right edge
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = DecoGround.copy(alpha = 0.90f),
                    border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.45f))
                ) {
                    Column {
                        DecoIconControl(
                            kind = DecoIconKind.ADD,
                            contentDescription = stringResource(R.string.cd_map_zoom_in),
                            tint = DecoInkOnGround,
                            onClick = { cameraState.animateZoomBy(scope, 1.2f) },
                            modifier = Modifier.testTag("location_map_picker_zoom_in")
                        )
                        DecoIconControl(
                            kind = DecoIconKind.MINUS,
                            contentDescription = stringResource(R.string.cd_map_zoom_out),
                            tint = DecoInkOnGround,
                            onClick = { cameraState.animateZoomBy(scope, -1.2f) },
                            modifier = Modifier.testTag("location_map_picker_zoom_out")
                        )
                    }
                }
            }

            // Bottom confirmation card
            Surface(
                shape = RoundedCornerShape(3.dp),
                color = DecoMat,
                border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.55f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DecoIcon(DecoIconKind.COMPASS, DecoGold, iconSize = 15.dp)
                            Text(
                                text = formattedCoords,
                                style = DecoType.Data,
                                color = InkPrimary
                            )
                        }
                        if (isResolving) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = DecoGold,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.smart_location_map_picker_resolving),
                                    style = DecoType.Meta,
                                    color = InkSecondary
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = placeName,
                        onValueChange = {
                            placeName = it
                            userEditedName = true
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge,
                        label = {
                            Text(
                                text = stringResource(R.string.smart_location_map_picker_place_label),
                                style = DecoType.Stamp
                            )
                        },
                        leadingIcon = { DecoIcon(DecoIconKind.LOCATION, DecoGold) },
                        shape = RoundedCornerShape(3.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = DecoGold,
                            unfocusedBorderColor = DecoGold.copy(alpha = 0.45f),
                            focusedContainerColor = InkPrimary.copy(alpha = 0.05f),
                            unfocusedContainerColor = InkPrimary.copy(alpha = 0.05f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("location_map_picker_name_input")
                    )

                    val effectiveName = placeName.trim().ifBlank { formattedCoords }
                    Surface(
                        onClick = { onConfirm(effectiveName, wgsLat, wgsLon) },
                        shape = RoundedCornerShape(3.dp),
                        color = DecoVerm,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("location_map_picker_confirm")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            DecoIcon(DecoIconKind.CHECK, DecoPaperCream, iconSize = 18.dp)
                            Text(
                                text = stringResource(R.string.smart_location_map_picker_confirm, effectiveName),
                                style = DecoType.Action,
                                color = DecoPaperCream,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
