package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.FlipYearPalette
import com.example.ui.theme.LocalFlipYearPalette
import com.example.ui.theme.LocalIsDarkTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh

/**
 * 画报印制质感：全部自动联动当前主题色（日光画廊 + 墨绿/镜黑/暖炭/靛夜 4 套暗房）。
 */
enum class FootprintAtlasFinish(val labelRes: Int, val subtitleRes: Int) {
    /** 默认：与当前画报底纸同纸同墨，保留海陆层次的柔和舆图。 */
    EDITORIAL(R.string.footprint_finish_editorial, R.string.footprint_finish_editorial_desc),
    /** 高反差版画刻本感：深色如金箔漆图，浅色如古董羊皮纸铜版图。 */
    ENGRAVING(R.string.footprint_finish_engraving, R.string.footprint_finish_engraving_desc),
    /** 低饱和素雅原色：保留真实水系、绿地与路网本色，柔和去噪。 */
    NATURAL(R.string.footprint_finish_natural, R.string.footprint_finish_natural_desc)
}

/**
 * 山河图一整套动态配色，100% 源自 [FlipYearPalette]（随日光画廊与 4 套深色地面实时同步）。
 */
@Immutable
internal data class AtlasColors(
    val ground: Color,
    val groundDeep: Color,
    val water: Color,
    val land: Color,
    val landStroke: Color,
    val gold: Color,
    val verm: Color,
    /** 地图上的刊头、筛选字。 */
    val title: Color,
    /** 底部「所有地方」底单和地点目录的纸面。 */
    val sheet: Color,
    val sheetInk: Color,
    val sheetGold: Color,
    val sheetMeta: Color,
    val tileFilter: ColorFilter,
    val isDark: Boolean
)

/**
 * 根据当前 [FlipYearPalette]、明暗状态与 [FootprintAtlasFinish] 实时派生完整的画报舆图配色与瓦片染色矩阵。
 */
internal fun atlasColorsFor(
    palette: FlipYearPalette,
    isDark: Boolean,
    finish: FootprintAtlasFinish = FootprintAtlasFinish.EDITORIAL
): AtlasColors {
    val ground = palette.decoGround
    val groundDeep = palette.decoGroundDeep
    val gold = palette.decoGold
    val verm = palette.decoVerm
    val ink = palette.decoInkOnGround

    val water = if (isDark) {
        lerp(groundDeep, Color.Black, 0.28f)
    } else {
        lerp(groundDeep, Color(0xFFCED6D4), 0.45f)
    }
    val land = if (isDark) {
        lerp(lerp(ground, gold, 0.08f), ink, 0.055f)
    } else {
        lerp(ground, gold, 0.13f)
    }
    val landStroke = gold.copy(alpha = if (isDark) 0.56f else 0.50f)

    val sheetGold = if (isDark) gold else lerp(gold, ink, 0.16f)
    val sheetMeta = ink.copy(alpha = if (isDark) 0.74f else 0.68f)

    return AtlasColors(
        ground = ground,
        groundDeep = groundDeep,
        water = water,
        land = land,
        landStroke = landStroke,
        gold = gold,
        verm = verm,
        title = ink,
        sheet = palette.decoMat,
        sheetInk = ink,
        sheetGold = sheetGold,
        sheetMeta = sheetMeta,
        tileFilter = ColorFilter.colorMatrix(buildAtlasTileColorMatrix(palette, isDark, finish)),
        isDark = isDark
    )
}

/**
 * 生成 4x5 舆图染色矩阵（单次 GPU 矩阵乘法，零运行时开销）：
 * - [FootprintAtlasFinish.EDITORIAL] / [FootprintAtlasFinish.ENGRAVING]：
 *   在亮度双色调的基础上加入水系蓝度判别项 `W = B - 0.65R - 0.35G`，
 *   使中性文字/路网保持清晰主题金或暖墨，而偏蓝海域自然沉降为深一度海色，
 *   彻底解决传统深色反相地图「海洋反而比陆地更亮」与「海陆糊成一片」的痛点。
 * - [FootprintAtlasFinish.NATURAL]：低饱和柔和原色，并融入一丝当前画报底纸温润感。
 */
internal fun buildAtlasTileColorMatrix(
    palette: FlipYearPalette,
    isDark: Boolean,
    finish: FootprintAtlasFinish
): ColorMatrix {
    if (finish == FootprintAtlasFinish.NATURAL) {
        return buildNaturalEditorialMatrix(palette, isDark)
    }

    val isEngraving = finish == FootprintAtlasFinish.ENGRAVING
    val landColor: Color
    val inkColor: Color
    val waterColor: Color
    val contrast: Float
    val pivot: Float
    val waterBlend: Float

    if (isDark) {
        landColor = if (isEngraving) {
            lerp(palette.decoGround, palette.decoInkOnGround, 0.055f)
        } else {
            lerp(palette.decoGround, palette.decoInkOnGround, 0.085f)
        }
        inkColor = if (isEngraving) {
            lerp(palette.decoGold, palette.decoInkOnGround, 0.44f)
        } else {
            lerp(palette.decoGold, palette.decoInkOnGround, 0.28f)
        }
        waterColor = lerp(palette.decoGroundDeep, Color.Black, if (isEngraving) 0.68f else 0.42f)
        contrast = if (isEngraving) 1.24f else 1.08f
        pivot = 0.58f
        waterBlend = if (isEngraving) 0.96f else 0.84f
    } else {
        landColor = if (isEngraving) {
            lerp(palette.decoGround, Color(0xFFF3EBD8), 0.38f)
        } else {
            lerp(palette.decoGround, Color.White, 0.12f)
        }
        inkColor = if (isEngraving) {
            lerp(palette.decoInkOnGround, palette.decoGold, 0.22f)
        } else {
            lerp(palette.decoInkOnGround, palette.decoGold, 0.36f)
        }
        waterColor = if (isEngraving) {
            lerp(palette.decoGroundDeep, Color(0xFFBCC5C0), 0.52f)
        } else {
            lerp(palette.decoGroundDeep, Color(0xFFC8D4D6), 0.56f)
        }
        contrast = if (isEngraving) 1.22f else 1.06f
        pivot = 0.55f
        waterBlend = if (isEngraving) 0.70f else 0.62f
    }

    // Standard ocean pixel in raster tiles sits around L≈0.80, W≈+0.21
    val oceanL = (contrast * (0.80f - pivot) + pivot).coerceIn(0f, 1f)
    val baseOceanR = inkColor.red + (landColor.red - inkColor.red) * oceanL
    val baseOceanG = inkColor.green + (landColor.green - inkColor.green) * oceanL
    val baseOceanB = inkColor.blue + (landColor.blue - inkColor.blue) * oceanL

    val waterShiftR = ((waterColor.red - baseOceanR) / 0.21f) * waterBlend
    val waterShiftG = ((waterColor.green - baseOceanG) / 0.21f) * waterBlend
    val waterShiftB = ((waterColor.blue - baseOceanB) / 0.21f) * waterBlend

    fun row(land: Float, ink: Float, waterShift: Float): FloatArray {
        val slope = (land - ink) * contrast
        val bias = ink + (land - ink) * (1f - contrast) * pivot
        return floatArrayOf(
            slope * 0.299f - waterShift * 0.65f,
            slope * 0.587f - waterShift * 0.35f,
            slope * 0.114f + waterShift * 1.00f,
            0f,
            bias * 255f
        )
    }

    val r = row(landColor.red, inkColor.red, waterShiftR)
    val g = row(landColor.green, inkColor.green, waterShiftG)
    val b = row(landColor.blue, inkColor.blue, waterShiftB)
    return ColorMatrix(
        floatArrayOf(
            r[0], r[1], r[2], r[3], r[4],
            g[0], g[1], g[2], g[3], g[4],
            b[0], b[1], b[2], b[3], b[4],
            0f, 0f, 0f, 1f, 0f
        )
    )
}

private fun buildNaturalEditorialMatrix(
    palette: FlipYearPalette,
    isDark: Boolean
): ColorMatrix {
    val sat = if (isDark) 0.56f else 0.64f
    val invSat = 1f - sat
    val rw = 0.299f * invSat
    val gw = 0.587f * invSat
    val bw = 0.114f * invSat

    val scale = if (isDark) 0.72f else 0.94f
    val tintMix = if (isDark) 0.16f else 0.05f
    val tint = palette.decoGround

    return ColorMatrix(
        floatArrayOf(
            (rw + sat) * scale, gw * scale, bw * scale, 0f, tint.red * tintMix * 255f,
            rw * scale, (gw + sat) * scale, bw * scale, 0f, tint.green * tintMix * 255f,
            rw * scale, gw * scale, (bw + sat) * scale, 0f, tint.blue * tintMix * 255f,
            0f, 0f, 0f, 1f, 0f
        )
    )
}

internal val atlasColors: AtlasColors
    @Composable @ReadOnlyComposable get() = atlasColorsFor(
        palette = LocalFlipYearPalette.current,
        isDark = LocalIsDarkTheme.current,
        finish = FootprintAtlasFinish.EDITORIAL
    )

@Composable
internal fun rememberAtlasColors(finish: FootprintAtlasFinish): AtlasColors {
    val palette = LocalFlipYearPalette.current
    val isDark = LocalIsDarkTheme.current
    return remember(palette, isDark, finish) {
        atlasColorsFor(palette = palette, isDark = isDark, finish = finish)
    }
}

internal val AtlasGround: Color @Composable @ReadOnlyComposable get() = LocalFlipYearPalette.current.decoGround
internal val AtlasGroundDeep: Color @Composable @ReadOnlyComposable get() = LocalFlipYearPalette.current.decoGroundDeep
internal val AtlasLand: Color @Composable @ReadOnlyComposable get() = atlasColors.land
internal val AtlasGold: Color @Composable @ReadOnlyComposable get() = LocalFlipYearPalette.current.decoGold
internal val AtlasVerm: Color @Composable @ReadOnlyComposable get() = LocalFlipYearPalette.current.decoVerm

/** Web Mercator 归一化 Y 还原为纬度（度）。 */
internal fun normYToLat(normY: Double): Double {
    val n = PI * (1.0 - 2.0 * normY.coerceIn(0.01, 0.99))
    return Math.toDegrees(atan(sinh(n)))
}

internal fun formatDegreeLabel(deg: Int, isLatitude: Boolean): String {
    if (deg == 0) return "0°"
    val suffix = if (isLatitude) {
        if (deg > 0) "N" else "S"
    } else {
        if (deg > 0) "E" else "W"
    }
    return "${abs(deg)}°$suffix"
}

@Immutable
internal data class AtlasScaleBarSpec(
    val label: String,
    val barWidthDp: Float,
    val meters: Double
)

private val NICE_SCALE_METERS = doubleArrayOf(
    50.0, 100.0, 200.0, 500.0,
    1_000.0, 2_000.0, 5_000.0, 10_000.0, 20_000.0, 50_000.0,
    100_000.0, 200_000.0, 500_000.0, 1_000_000.0, 2_000_000.0, 5_000_000.0
)

/**
 * 依据当前缩放级别与画面中心纬度，实时换算干净的十进制比例尺规格（48~96dp）。
 */
internal fun computeAtlasScaleBar(
    zoom: Float,
    centerLatDeg: Double,
    tileDp: Float = 256f,
    targetWidthDp: Float = 68f
): AtlasScaleBarSpec {
    val safeLat = centerLatDeg.coerceIn(-80.0, 80.0)
    val earthCircumferenceMeters = 40_075_016.686
    val worldDp = tileDp.toDouble().coerceAtLeast(128.0) * 2.0.pow(zoom.toDouble().coerceIn(0.0, 20.0))
    val metersPerDp = (earthCircumferenceMeters * cos(Math.toRadians(safeLat))) / worldDp
    val idealMeters = (metersPerDp * targetWidthDp).coerceAtLeast(10.0)

    var bestMeters = NICE_SCALE_METERS.first()
    var bestRatio = Double.POSITIVE_INFINITY
    for (candidate in NICE_SCALE_METERS) {
        val ratio = if (candidate >= idealMeters) candidate / idealMeters else idealMeters / candidate
        if (ratio < bestRatio) {
            bestRatio = ratio
            bestMeters = candidate
        }
    }
    val widthDp = (bestMeters / metersPerDp).toFloat().coerceIn(40f, 104f)
    val label = if (bestMeters >= 1_000.0) {
        "${(bestMeters / 1_000.0).roundToInt()} KM"
    } else {
        "${bestMeters.roundToInt()} M"
    }
    return AtlasScaleBarSpec(label = label, barWidthDp = widthDp, meters = bestMeters)
}

/**
 * 按最早拍摄时间顺序为已定位站点生成「行迹金弧」连接对（最多保留 28 段，避免大库图面杂乱）。
 */
internal fun buildChronologicalJourneyEdges(
    metas: List<ProjectedClusterMeta>,
    selectedLocationName: String? = null,
    maxEdges: Int = 28
): List<Pair<Int, Int>> {
    if (metas.size < 2) return emptyList()
    val ordered = metas.indices
        .map { idx ->
            val photos = metas[idx].cluster.photos
            val anchorTime = photos.minOfOrNull { it.takenAtMillis } ?: 0L
            idx to anchorTime
        }
        .sortedBy { it.second }
        .map { it.first }

    val selectedPos = if (selectedLocationName != null) {
        ordered.indexOfFirst { metas[it].cluster.locationName == selectedLocationName }
    } else -1

    val windowed = if (ordered.size <= maxEdges + 1) {
        ordered
    } else if (selectedPos >= 0) {
        val half = maxEdges / 2
        val start = (selectedPos - half).coerceIn(0, ordered.size - (maxEdges + 1))
        ordered.subList(start, start + maxEdges + 1)
    } else {
        ordered.takeLast(maxEdges + 1)
    }

    return buildList(windowed.size - 1) {
        for (i in 0 until windowed.lastIndex) {
            add(windowed[i] to windowed[i + 1])
        }
    }
}

/**
 * 在瓦片层与图钉层之间绘制极淡的主题色四周边缘羽化，让地图自然融入画报纸面。
 */
internal fun DrawScope.drawEditorialAtlasVignette(
    groundColor: Color,
    isDark: Boolean
) {
    val edgeAlpha = if (isDark) 0.44f else 0.30f
    val topH = (size.height * 0.14f).coerceAtLeast(32f)
    val bottomH = (size.height * 0.16f).coerceAtLeast(36f)
    val sideW = (size.width * 0.08f).coerceAtLeast(18f)

    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(groundColor.copy(alpha = edgeAlpha), Color.Transparent),
            startY = 0f,
            endY = topH
        ),
        size = Size(size.width, topH)
    )
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, groundColor.copy(alpha = edgeAlpha)),
            startY = size.height - bottomH,
            endY = size.height
        ),
        topLeft = Offset(0f, size.height - bottomH),
        size = Size(size.width, bottomH)
    )
    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(groundColor.copy(alpha = edgeAlpha * 0.65f), Color.Transparent),
            startX = 0f,
            endX = sideW
        ),
        size = Size(sideW, size.height)
    )
    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, groundColor.copy(alpha = edgeAlpha * 0.65f)),
            startX = size.width - sideW,
            endX = size.width
        ),
        topLeft = Offset(size.width - sideW, 0f),
        size = Size(sideW, size.height)
    )
}

/**
 * 绘制时间串联的「行迹金弧」：未选中时若隐若现；选中某地时高亮其前后相邻两程弧线。
 */
internal fun DrawScope.drawAtlasJourneyArcs(
    metas: List<ProjectedClusterMeta>,
    edges: List<Pair<Int, Int>>,
    selectedLocationName: String?,
    goldColor: Color,
    vermColor: Color,
    isDark: Boolean,
    reusablePath: Path,
    project: (Double, Double) -> Offset
) {
    if (edges.isEmpty()) return
    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()), 0f)
    val baseStrokePx = 1.15.dp.toPx()
    val focusStrokePx = 1.85.dp.toPx()
    val minDistPx = 22.dp.toPx()
    val maxDistPx = hypot(size.width, size.height) * 1.4f

    for ((fromIdx, toIdx) in edges) {
        val fromMeta = metas[fromIdx]
        val toMeta = metas[toIdx]
        val p1 = project(fromMeta.normX, fromMeta.normY)
        val p2 = project(toMeta.normX, toMeta.normY)

        val margin = 120f
        val bothOutside = (p1.x < -margin && p2.x < -margin) ||
            (p1.x > size.width + margin && p2.x > size.width + margin) ||
            (p1.y < -margin && p2.y < -margin) ||
            (p1.y > size.height + margin && p2.y > size.height + margin)
        if (bothOutside) continue

        val dx = p2.x - p1.x
        val dy = p2.y - p1.y
        val dist = hypot(dx, dy)
        if (dist < minDistPx || dist > maxDistPx) continue

        // Gentle northward-biased quadratic Bezier curve
        val midX = (p1.x + p2.x) * 0.5f
        val midY = (p1.y + p2.y) * 0.5f
        val bow = (dist * 0.16f).coerceIn(10.dp.toPx(), 54.dp.toPx())
        val nx = -dy / dist
        val ny = dx / dist
        val sign = if (ny <= 0f) 1f else -1f
        val ctrlX = midX + nx * bow * sign
        val ctrlY = midY + ny * bow * sign

        reusablePath.rewind()
        reusablePath.moveTo(p1.x, p1.y)
        reusablePath.quadraticTo(ctrlX, ctrlY, p2.x, p2.y)

        val touchesSelected = selectedLocationName != null && (
            fromMeta.cluster.locationName == selectedLocationName ||
                toMeta.cluster.locationName == selectedLocationName
            )
        val strokeColor = when {
            touchesSelected -> lerp(goldColor, vermColor, 0.25f).copy(alpha = if (isDark) 0.86f else 0.78f)
            selectedLocationName != null -> goldColor.copy(alpha = if (isDark) 0.18f else 0.16f)
            else -> goldColor.copy(alpha = if (isDark) 0.44f else 0.38f)
        }
        drawPath(
            path = reusablePath,
            color = strokeColor,
            style = Stroke(
                width = if (touchesSelected) focusStrokePx else baseStrokePx,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = if (touchesSelected) null else dashEffect
            )
        )
    }
}

/**
 * Art Deco 舆图双线雕刻内框 + 四角微雕角线 + 随视口实时滑动的经纬度刻度标尺。
 */
internal fun DrawScope.drawAtlasNeatlineAndGraticuleTicks(
    zoom: Float,
    centerX: Double,
    centerY: Double,
    goldColor: Color,
    isDark: Boolean,
    topSafePx: Float,
    bottomSafePx: Float,
    project: (Double, Double) -> Offset
) {
    val inset = 4.5.dp.toPx()
    val cornerLen = 11.dp.toPx()
    val innerStroke = 0.75.dp.toPx()
    val cornerStroke = 1.35.dp.toPx()
    val frameLeft = inset
    val frameTop = inset
    val frameRight = size.width - inset
    val frameBottom = size.height - inset
    if (frameRight <= frameLeft + 40f || frameBottom <= frameTop + 40f) return

    // Inner hairline neatline
    drawRect(
        color = goldColor.copy(alpha = if (isDark) 0.28f else 0.32f),
        topLeft = Offset(frameLeft, frameTop),
        size = Size(frameRight - frameLeft, frameBottom - frameTop),
        style = Stroke(width = innerStroke)
    )

    // Four Art Deco stepped corner accents
    val cornerColor = goldColor.copy(alpha = if (isDark) 0.68f else 0.64f)
    // Top-left
    drawLine(cornerColor, Offset(frameLeft, frameTop + cornerLen), Offset(frameLeft, frameTop), cornerStroke)
    drawLine(cornerColor, Offset(frameLeft, frameTop), Offset(frameLeft + cornerLen, frameTop), cornerStroke)
    // Top-right
    drawLine(cornerColor, Offset(frameRight - cornerLen, frameTop), Offset(frameRight, frameTop), cornerStroke)
    drawLine(cornerColor, Offset(frameRight, frameTop), Offset(frameRight, frameTop + cornerLen), cornerStroke)
    // Bottom-left
    drawLine(cornerColor, Offset(frameLeft, frameBottom - cornerLen), Offset(frameLeft, frameBottom), cornerStroke)
    drawLine(cornerColor, Offset(frameLeft, frameBottom), Offset(frameLeft + cornerLen, frameBottom), cornerStroke)
    // Bottom-right
    drawLine(cornerColor, Offset(frameRight - cornerLen, frameBottom), Offset(frameRight, frameBottom), cornerStroke)
    drawLine(cornerColor, Offset(frameRight, frameBottom - cornerLen), Offset(frameRight, frameBottom), cornerStroke)

    // Dynamic graticule degree ticks along left & bottom-safe / top-safe margins
    val stepDeg = when {
        zoom < 3f -> 30
        zoom < 5f -> 15
        zoom < 7.5f -> 5
        zoom < 10.5f -> 2
        else -> 1
    }
    val tickLen = 4.5.dp.toPx()
    val tickColor = goldColor.copy(alpha = if (isDark) 0.56f else 0.52f)
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = goldColor.copy(alpha = if (isDark) 0.72f else 0.68f).toArgb()
        textSize = 8.5.sp.toPx()
        typeface = Typeface.MONOSPACE
    }

    val safeTop = maxOf(frameTop + 18.dp.toPx(), topSafePx + 10.dp.toPx())
    val safeBottom = minOf(frameBottom - 18.dp.toPx(), size.height - bottomSafePx - 14.dp.toPx())
    val safeLeft = frameLeft + 24.dp.toPx()
    val safeRight = frameRight - 24.dp.toPx()

    // Left edge latitude ticks + labels (only in clear vertical zone)
    var lastLatLabelY = Float.NEGATIVE_INFINITY
    val minLabelGap = 44.dp.toPx()
    for (lat in -60..75 step stepDeg) {
        val ny = latToNormY(lat.toDouble())
        val pt = project(centerX, ny)
        if (pt.y in safeTop..safeBottom) {
            drawLine(
                color = tickColor,
                start = Offset(frameLeft, pt.y),
                end = Offset(frameLeft + tickLen, pt.y),
                strokeWidth = innerStroke
            )
            if (abs(pt.y - lastLatLabelY) >= minLabelGap) {
                lastLatLabelY = pt.y
                val label = formatDegreeLabel(lat, isLatitude = true)
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawText(
                        label,
                        frameLeft + tickLen + 3.dp.toPx(),
                        pt.y + 3.dp.toPx(),
                        labelPaint
                    )
                }
            }
        }
    }

    // Bottom edge longitude ticks (subtle tick marks along neatline bottom)
    var lastLonLabelX = Float.NEGATIVE_INFINITY
    val lonGap = 64.dp.toPx()
    for (lon in -180..180 step stepDeg) {
        if (lon == 180) continue
        val nx = (lon + 180.0) / 360.0
        val pt = project(nx, centerY)
        if (pt.x in safeLeft..safeRight) {
            drawLine(
                color = tickColor,
                start = Offset(pt.x, frameTop),
                end = Offset(pt.x, frameTop + tickLen),
                strokeWidth = innerStroke
            )
            if (pt.x - lastLonLabelX >= lonGap && topSafePx < 44.dp.toPx()) {
                lastLonLabelX = pt.x
                val label = formatDegreeLabel(lon, isLatitude = false)
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawText(
                        label,
                        pt.x + 2.dp.toPx(),
                        frameTop + tickLen + 8.dp.toPx(),
                        labelPaint
                    )
                }
            }
        }
    }
}

/**
 * 画报舆图左下角：极简 Art Deco 八芒罗盘徽 + 实时动态比例尺（零打扰，随底单平滑抬升）。
 */
@Composable
internal fun AtlasCompassAndScaleBadge(
    zoom: Float,
    centerLat: Double,
    atlas: AtlasColors,
    modifier: Modifier = Modifier
) {
    val scaleSpec = remember(zoom.roundToInt(), (centerLat / 5.0).roundToInt(), zoom) {
        computeAtlasScaleBar(zoom = zoom, centerLatDeg = centerLat)
    }
    val shape = RoundedCornerShape(3.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(atlas.ground.copy(alpha = if (atlas.isDark) 0.78f else 0.82f))
            .border(0.75.dp, atlas.gold.copy(alpha = 0.42f), shape)
            .padding(horizontal = 7.dp, vertical = 5.dp)
            .clearAndSetSemantics { }
            .testTag("footprint_atlas_scale_badge"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        ArtDecoCompassRose(
            gold = atlas.gold,
            verm = atlas.verm,
            size = 20.dp
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = scaleSpec.label,
                color = atlas.title.copy(alpha = 0.84f),
                fontFamily = DecoDataFontFamily,
                fontSize = 9.sp,
                lineHeight = 10.sp,
                letterSpacing = 0.7.sp,
                maxLines = 1
            )
            Canvas(
                modifier = Modifier.size(width = scaleSpec.barWidthDp.dp, height = 5.dp)
            ) {
                val stroke = 1.dp.toPx()
                val y = size.height - stroke * 0.5f
                val midX = size.width * 0.5f
                // Left half solid gold bar, right half hairline + end ticks
                drawLine(atlas.gold, Offset(0f, y), Offset(size.width, y), stroke)
                drawLine(atlas.gold, Offset(0f, 0f), Offset(0f, size.height), stroke)
                drawLine(atlas.gold.copy(alpha = 0.65f), Offset(midX, size.height * 0.35f), Offset(midX, size.height), stroke * 0.85f)
                drawLine(atlas.gold, Offset(size.width, 0f), Offset(size.width, size.height), stroke)
            }
        }
    }
}

@Composable
private fun ArtDecoCompassRose(
    gold: Color,
    verm: Color,
    size: Dp
) {
    Canvas(modifier = Modifier.size(size)) {
        val cx = this.size.width * 0.5f
        val cy = this.size.height * 0.5f
        val r = this.size.minDimension * 0.46f
        val rDiag = r * 0.55f
        val ringStroke = 0.8.dp.toPx()

        // Outer hairline ring
        drawCircle(
            color = gold.copy(alpha = 0.52f),
            radius = r * 0.78f,
            center = Offset(cx, cy),
            style = Stroke(width = ringStroke)
        )

        // Diagonal minor rays
        val diagColor = gold.copy(alpha = 0.48f)
        val diagOffset = rDiag * 0.707f
        drawLine(diagColor, Offset(cx - diagOffset, cy - diagOffset), Offset(cx + diagOffset, cy + diagOffset), ringStroke)
        drawLine(diagColor, Offset(cx - diagOffset, cy + diagOffset), Offset(cx + diagOffset, cy - diagOffset), ringStroke)

        // East-West & South cardinal needle in gold
        val halfBase = r * 0.17f
        val cardinalPath = Path().apply {
            // South
            moveTo(cx, cy + r)
            lineTo(cx - halfBase, cy)
            lineTo(cx + halfBase, cy)
            close()
            // West
            moveTo(cx - r, cy)
            lineTo(cx, cy - halfBase * 0.75f)
            lineTo(cx, cy + halfBase * 0.75f)
            close()
            // East
            moveTo(cx + r, cy)
            lineTo(cx, cy - halfBase * 0.75f)
            lineTo(cx, cy + halfBase * 0.75f)
            close()
        }
        drawPath(cardinalPath, color = gold.copy(alpha = 0.82f))

        // North needle in editorial vermilion
        val northPath = Path().apply {
            moveTo(cx, cy - r)
            lineTo(cx - halfBase, cy)
            lineTo(cx + halfBase, cy)
            close()
        }
        drawPath(northPath, color = verm)

        // Center brass pin
        drawCircle(color = gold, radius = 1.4.dp.toPx(), center = Offset(cx, cy))
    }
}
