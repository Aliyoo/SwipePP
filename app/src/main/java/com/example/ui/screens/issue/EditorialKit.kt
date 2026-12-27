package com.example.ui.screens.issue

import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.ui.res.stringResource
import com.example.ui.theme.DecoType
import com.example.R
import com.example.ui.YearbookCoverCurator
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.EditorialSerifFontFamily
import com.example.ui.theme.LocalMotion
import com.example.ui.theme.TabularNumerals
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.abs

/*
 * 画报版共用零件：等宽小字、双金线、朱红「整理」方章、金圈返回钮、条形码、艺术投影字、
 * 捏合退回手势。年鉴、目录、特写、印样、山河图、撤稿、审毕都从这里取，保证一处语法。
 */

object EditorialText {
    /** 保留旧命名；实际与 data 同族，只为纯数字/编号打开等宽数字特性。 */
    fun mono(size: TextUnit = 10.sp, color: Color = Color.Unspecified) =
        data(size, color).copy(letterSpacing = 0.04.em(size))

    fun disp(size: TextUnit, color: Color = Color.Unspecified, spacing: TextUnit = 0.sp) = TextStyle(
        fontFamily = DecoDisplayFontFamily,
        fontSize = size,
        lineHeight = size * 1.25f,
        letterSpacing = spacing,
        color = color
    )

    /** 中英混排的功能性小字：系统等宽数字，不借西文等宽体制造假怀旧感。 */
    fun data(size: TextUnit, color: Color = Color.Unspecified) = TextStyle(
        fontFamily = DecoDataFontFamily,
        fontSize = size,
        lineHeight = size * 1.4f,
        letterSpacing = size * 0.02f,
        fontFeatureSettings = TabularNumerals,
        color = color
    )

    fun serif(size: TextUnit, color: Color = Color.Unspecified, italic: Boolean = false) = TextStyle(
        fontFamily = EditorialSerifFontFamily,
        fontWeight = FontWeight.Bold,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        fontSize = size,
        lineHeight = size * 0.9f,
        letterSpacing = (-0.02).em(size),
        color = color
    )

    private fun Double.em(size: TextUnit): TextUnit = (size.value * this).sp
}

private val STEMS = "甲乙丙丁戊己庚辛壬癸"
private val BRANCHES = "子丑寅卯辰巳午未申酉戌亥"
private val MONTHS_CN = listOf("", "一月", "二月", "三月", "四月", "五月", "六月", "七月", "八月", "九月", "十月", "十一月", "十二月")
private val WEEKDAYS_CN = listOf("一", "二", "三", "四", "五", "六", "日")

/** 干支纪年：1984 = 甲子。 */
fun ganzhiOf(year: Int): String {
    val k = year - 4
    return "${STEMS[((k % 10) + 10) % 10]}${BRANCHES[((k % 12) + 12) % 12]}"
}

fun monthCn(month: Int): String = MONTHS_CN.getOrElse(month) { "${month}月" }

fun weekdayCn(year: Int, month: Int, day: Int): String =
    runCatching {
        val c = Calendar.getInstance().apply { clear(); set(year, month - 1, day) }
        // Calendar: 周日 = 1 … 周六 = 7；换成 周一 = 0 … 周日 = 6
        WEEKDAYS_CN[(c.get(Calendar.DAY_OF_WEEK) + 5) % 7]
    }.getOrDefault("")

/** 按设置里的时间顺序排：最新优先为倒序，最早优先为正序。 */
/** 开篇图：最新的一张竖图，没有竖图就取最新一张；和排序设置无关，保证各页同一张。 */
fun featureOpenerOf(photos: List<PhotoItemEntity>): PhotoItemEntity? {
    return photos.maxWithOrNull(
        compareBy({ YearbookCoverCurator.scoreCoverCandidate(it) }, { it.takenAtMillis }, { it.id })
    )
}

fun List<PhotoItemEntity>.inTimelineOrder(order: com.example.ui.theme.TimelineSortOrder): List<PhotoItemEntity> =
    if (order == com.example.ui.theme.TimelineSortOrder.NEWEST_FIRST) sortedByDescending { it.takenAtMillis }
    else sortedBy { it.takenAtMillis }

fun pad2(n: Int): String = n.toString().padStart(2, '0')

/** 画报里能看到的照片：移出与已删除的不进版面。 */
fun PhotoItemEntity.isLive(): Boolean =
    photoStatus != PhotoStatus.TRASHED && photoStatus != PhotoStatus.PURGED

fun List<PhotoItemEntity>.placesLine(separator: String = " · ", limit: Int = 3): String =
    mapNotNull { it.locationName?.takeIf(String::isNotBlank) }
        .groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }
        .take(limit).joinToString(separator) { it.key }

fun dayRange(days: Collection<Int>): String {
    val sorted = days.sorted()
    if (sorted.isEmpty()) return ""
    return if (sorted.size == 1) "${sorted.first()}" else "${sorted.first()}–${sorted.last()}"
}

/** 展示级大字。[plateInk] 非空时垫一层套印错位，像印刷时第二块色版没有完全对齐；只给年份大字用。 */
@Composable
fun ArtText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    plateInk: Color? = null
) {
    Text(
        text,
        style = style.copy(
            color = color,
            shadow = plateInk?.let {
                val shift = with(LocalDensity.current) { style.fontSize.toPx() } * 0.026f
                androidx.compose.ui.graphics.Shadow(it, Offset(shift, shift), blurRadius = 0f)
            }
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Clip,
        modifier = modifier
    )
}

/** 「珍」字章：朱红只在有珍藏照片时出现。 */
@Composable
fun TreasureSeal(count: Int, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.treasure_seal_cd, count)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(28.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(DecoVerm)
            .padding(2.dp)
            .border(0.75.dp, DecoPaperCream.copy(alpha = 0.72f), RoundedCornerShape(1.dp))
            .semantics { contentDescription = label }
            .testTag("treasure_seal")
    ) {
        Text(stringResource(R.string.treasure_seal), style = EditorialText.disp(15.sp, DecoPaperCream))
    }
}

/** 年度条码：十二根竖线对应十二个月，高度是当月照片量，空月只留一个点。 */
@Composable
fun MonthBarcode(counts: List<Int>, color: Color, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.month_barcode_cd)
    Canvas(modifier.size(width = 58.dp, height = 24.dp).semantics { contentDescription = label }) {
        val peak = counts.maxOrNull()?.coerceAtLeast(1) ?: return@Canvas
        val slot = size.width / counts.size
        val bar = 2.5.dp.toPx()
        counts.forEachIndexed { index, count ->
            // Square root keeps quiet months visible beside a single very busy one.
            val height = if (count == 0) 1.dp.toPx()
            else (kotlin.math.sqrt(count / peak.toFloat()) * size.height).coerceAtLeast(3.dp.toPx())
            drawRect(
                color.copy(alpha = if (count == 0) 0.4f else 0.92f),
                topLeft = Offset(index * slot + (slot - bar) / 2f, size.height - height),
                size = androidx.compose.ui.geometry.Size(bar, height)
            )
        }
    }
}

/**
 * 自适应单行艺术大字：先按容器可用宽度与字符数给出安全的几何字号上限，再结合 [rememberTextMeasurer]
 * 按实际字体字形与系统字体缩放精确校验，彻底避免窄屏或大字体下年份末位被裁切。
 */
@Composable
fun FittedArtText(
    text: String,
    baseStyle: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxFontSize: TextUnit = baseStyle.fontSize,
    minFontSize: TextUnit = 24.sp,
    lineHeightRatio: Float = 0.92f,
    plateInk: Color? = null
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val mergedBase = LocalTextStyle.current.merge(baseStyle)
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val maxWidthPx = constraints.maxWidth
        val fittedStyle = remember(
            text,
            mergedBase,
            maxFontSize,
            minFontSize,
            maxWidthPx,
            density.density,
            density.fontScale
        ) {
            fun styleAt(sizeSp: Float): TextStyle {
                val scale = if (maxFontSize.value > 0f) sizeSp / maxFontSize.value else 1f
                val scaledSpacing = if (mergedBase.letterSpacing.isSp) {
                    (mergedBase.letterSpacing.value * scale).sp
                } else {
                    mergedBase.letterSpacing
                }
                return mergedBase.copy(
                    fontSize = sizeSp.sp,
                    lineHeight = (sizeSp * lineHeightRatio).sp,
                    letterSpacing = scaledSpacing
                )
            }
            if (maxWidthPx <= 0 || text.isEmpty()) {
                styleAt(maxFontSize.value)
            } else {
                val maxWidthDp = maxWidthPx / density.density
                val fontScale = density.fontScale.coerceAtLeast(0.5f)
                val geometricCapSp = (((maxWidthDp - 2f) / (text.length * 0.64f)) / fontScale)
                    .coerceIn(minFontSize.value, maxFontSize.value)
                var candidateSp = geometricCapSp
                repeat(4) {
                    val availPx = (maxWidthPx - with(density) { 2.dp.toPx() }).coerceAtLeast(1f)
                    val style = styleAt(candidateSp)
                    val unconstrained = textMeasurer.measure(
                        text = text,
                        style = style,
                        maxLines = 1,
                        softWrap = false,
                        constraints = Constraints()
                    )
                    val constrained = textMeasurer.measure(
                        text = text,
                        style = style,
                        maxLines = 1,
                        softWrap = true,
                        constraints = Constraints(maxWidth = availPx.toInt().coerceAtLeast(1))
                    )
                    val actualWidthPx = maxOf(
                        unconstrained.size.width.toFloat(),
                        unconstrained.getLineRight(0)
                    ).coerceAtLeast(1f)
                    val overflows = actualWidthPx > availPx ||
                        constrained.hasVisualOverflow ||
                        constrained.lineCount > 1
                    if (!overflows) return@repeat
                    val ratio = if (actualWidthPx > availPx) (availPx / actualWidthPx) * 0.96f else 0.92f
                    candidateSp = (candidateSp * ratio).coerceIn(minFontSize.value, maxFontSize.value)
                }
                styleAt(candidateSp)
            }
        }
        ArtText(
            text = text,
            style = fittedStyle,
            color = color,
            maxLines = 1,
            plateInk = plateInk
        )
    }
}

/** 双金线：上 1.2dp 温金实线 + 下 0.75dp 轻盈细线（原型 .rule2）。 */
@Composable
fun DoubleRule(modifier: Modifier = Modifier, color: Color = DecoGold) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(1.2.dp).background(color.copy(alpha = 0.78f)))
        Spacer(Modifier.height(2.5.dp))
        Box(Modifier.fillMaxWidth().height(0.75.dp).background(color.copy(alpha = 0.32f)))
    }
}

/** 细金线（日分隔、卷分隔）。 */
@Composable
fun HairRule(modifier: Modifier = Modifier, color: Color = DecoGold) {
    Box(modifier.height(1.dp).background(color.copy(alpha = 0.38f)))
}

/** 点线引导（目录里月名到页码）。 */
@Composable
fun DottedLeader(modifier: Modifier = Modifier, color: Color = DecoGold) {
    Canvas(modifier.height(4.dp)) {
        val step = 6.dp.toPx()
        val r = 1.1.dp.toPx()
        var x = r
        while (x < size.width) {
            drawCircle(color.copy(alpha = 0.6f), radius = r, center = Offset(x, size.height / 2f))
            x += step
        }
    }
}

/** 「整理」入口：安静的文字按钮，48dp 命中区。 */
@Composable
fun CleanupSeal(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(3.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { this.contentDescription = contentDescription }
    ) {
        Text(stringResource(R.string.similarity_organize), style = DecoType.Control, color = DecoInkOnGround)
    }
}

/** 金圈返回钮：48dp 命中区、38dp 金圈、左折线。 */
@Composable
fun GoldCircleButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onPhoto: Boolean = false,
    glyph: CircleGlyph = CircleGlyph.BACK
) {
    val ring = if (onPhoto) com.example.ui.theme.DecoGoldOnPhoto else DecoGold
    val fill = if (onPhoto) com.example.ui.theme.DecoThemeScrim.copy(alpha = 0.58f) else Color.Transparent
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = ring),
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription }
    ) {
        Surface(
            shape = CircleShape,
            color = fill,
            border = BorderStroke(1.5.dp, ring),
            modifier = Modifier.size(38.dp)
        ) {
            Canvas(Modifier.size(38.dp).padding(10.dp)) {
                val s = size.width
                val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val path = androidx.compose.ui.graphics.Path()
                when (glyph) {
                    CircleGlyph.BACK -> {
                        path.moveTo(s * 0.625f, s * 0.21f); path.lineTo(s * 0.33f, s * 0.5f); path.lineTo(s * 0.625f, s * 0.79f)
                    }
                    CircleGlyph.CLOSE -> {
                        path.moveTo(s * 0.25f, s * 0.25f); path.lineTo(s * 0.75f, s * 0.75f)
                        path.moveTo(s * 0.75f, s * 0.25f); path.lineTo(s * 0.25f, s * 0.75f)
                    }
                }
                drawPath(path, ring, style = stroke)
            }
        }
    }
}

enum class CircleGlyph { BACK, CLOSE }

/** 「珍」字小方框。 */
@Composable
fun BoxedGlyph(glyph: String, modifier: Modifier = Modifier, color: Color = DecoGold, boxSize: Dp = 30.dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(boxSize)
            .border(1.5.dp, color, RoundedCornerShape(2.dp))
    ) {
        Text(glyph, style = EditorialText.disp(17.sp, color))
    }
}

/** 页脚等宽注记：— 本期完 · 双指捏合回到年鉴 — */
@Composable
fun FolioNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = EditorialText.data(10.sp, DecoInkOnGround.copy(alpha = 0.6f)).copy(
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            lineHeight = 16.sp
        ),
        modifier = modifier.fillMaxWidth()
    )
}

/**
 * 双指捏合退回：单指不碰，滚动与点按照常工作；两指落下后由捏合接管。两指距离缩到起点的 72% 以下松手即退回；
 * 过程中整页随捏合缩小一点、透出底下的纸色，松手未达阈值则弹回。
 */
fun Modifier.pinchToGoBack(enabled: Boolean = true, onPinched: () -> Unit): Modifier = composed {
    val latest by rememberUpdatedState(onPinched)
    val active by rememberUpdatedState(enabled)
    val motion = LocalMotion.current
    val haptic = LocalHapticFeedback.current
    val goldColor = DecoGold
    val scope = rememberCoroutineScope()
    var scale by remember { mutableFloatStateOf(1f) }
    var thresholdCrossed by remember { mutableStateOf(false) }
    this
        // 只建一次手势协程：enabled 变化不重启，避免手势中途被取消、页面停在缩小状态。
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var zoom = 1f
                var pinching = false
                var crossed = false
                try {
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.count { it.pressed }
                        if (active && pressed >= 2) {
                            pinching = true
                            zoom *= event.calculateZoom()
                            // 0.72 是真实触发阈值；视觉只缩到 0.86，让进度在整个手势行程里持续可读。
                            val visualZoom = 1f - ((1f - zoom.coerceIn(0.72f, 1f)) / 0.28f) * 0.14f
                            scale = visualZoom
                            val nowCrossed = zoom < 0.72f
                            thresholdCrossed = nowCrossed
                            if (!crossed && nowCrossed) {
                                crossed = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else if (crossed && !nowCrossed) {
                                crossed = false
                            }
                        }
                        // 两指一旦落下就由捏合接管：子项不再把按住当成长按、也不滚动。
                        if (pinching) event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                } finally {
                    thresholdCrossed = false
                    val startScale = scale
                    scope.launch {
                        animate(startScale, 1f, animationSpec = motion.settleSpec()) { value, _ -> scale = value }
                    }
                }
                if (active && pinching && zoom < 0.72f) latest()
            }
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            alpha = 1f - (1f - scale) * 1.6f
            val pinchFraction = ((1f - scale) / 0.14f).coerceIn(0f, 1f)
            if (!motion.reduced && pinchFraction > 0.001f) {
                clip = true
                shape = RoundedCornerShape((pinchFraction * 20f).dp)
            }
        }
        .drawWithContent {
            drawContent()
            val pinchFraction = ((1f - scale) / 0.14f).coerceIn(0f, 1f)
            if (!motion.reduced && pinchFraction > 0.05f) {
                val radiusPx = (pinchFraction * 20f).dp.toPx()
                val strokeWidth = if (thresholdCrossed) 2.dp.toPx() else 1.dp.toPx()
                val frameAlpha = if (thresholdCrossed) 0.78f else pinchFraction * 0.42f
                drawRoundRect(
                    color = goldColor.copy(alpha = frameAlpha),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = strokeWidth)
                )
            }
        }
}

/** 封面缩放：离中心越远越小（原型 1 − dist·0.08）。 */
fun coverScaleFor(offsetFraction: Float): Float = 1f - abs(offsetFraction).coerceAtMost(1f) * 0.08f

/** 在根布局上加一个测试标签，且可空。 */
fun Modifier.tagged(tag: String?): Modifier = if (tag == null) this else this.testTag(tag)

@Composable
fun MonoLine(text: String, color: Color, modifier: Modifier = Modifier, size: TextUnit = 10.sp) {
    val hasCjk = text.any { it.code in 0x3400..0x9FFF }
    Text(
        text,
        style = if (hasCjk) EditorialText.data(size, color) else EditorialText.mono(size, color),
        modifier = modifier,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
fun SpacerW(w: Dp) = Spacer(Modifier.width(w))

@Composable
fun SpacerH(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun RowCenter(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) { content() }
}

/** 列表滚过刊头后在状态栏下垫一条纸色，避免正文压在时间和电量上。 */
@Composable
fun StatusBarPaper(visible: Boolean, color: Color, modifier: Modifier = Modifier) {
    val motion = LocalMotion.current
    val shown by androidx.compose.animation.core.animateFloatAsState(
        if (visible) 1f else 0f,
        animationSpec = motion.fadeInSpec(),
        label = "status-paper"
    )
    Box(
        modifier.fillMaxWidth()
            .windowInsetsTopHeight(androidx.compose.foundation.layout.WindowInsets.statusBars)
            .graphicsLayer { alpha = shown }
            .background(color)
    )
}

/**
 * 「回滚即现」的报头：滚过页头之后，手指往回推一点，一条纸色细报头就从顶上落下，
 * 带返回钮和栏目名；继续往下读它就收起。回到顶部时把位置还给原页头。
 */
private const val QUICK_RETURN_TRAVEL_PX = 24

@Composable
fun rememberQuickReturnVisible(listState: androidx.compose.foundation.lazy.LazyListState, headItems: Int = 1): Boolean {
    var visible by remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(listState, headItems) {
        var lastIndex = listState.firstVisibleItemIndex
        var lastOffset = listState.firstVisibleItemScrollOffset
        // 按同一方向累计的距离判断，慢慢往回推也能唤出；换方向就重新累计。
        var travel = 0
        androidx.compose.runtime.snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                val delta = if (index == lastIndex) offset - lastOffset else (index - lastIndex) * 4096
                if (delta != 0 && (delta < 0) != (travel < 0)) travel = 0
                travel += delta
                when {
                    index < headItems -> visible = false
                    travel < -QUICK_RETURN_TRAVEL_PX -> visible = true
                    travel > QUICK_RETURN_TRAVEL_PX -> visible = false
                }
                lastIndex = index
                lastOffset = offset
            }
    }
    return visible
}

@Composable
fun QuickReturnMasthead(
    visible: Boolean,
    pastHead: Boolean,
    runningHead: String,
    backDescription: String,
    onBack: () -> Unit,
    ground: Color,
    modifier: Modifier = Modifier
) {
    val motion = LocalMotion.current
    Column(modifier.fillMaxWidth()) {
        StatusBarPaper(visible = pastHead, color = ground)
        androidx.compose.animation.AnimatedVisibility(
            visible = visible && pastHead,
            enter = androidx.compose.animation.slideInVertically(animationSpec = motion.settleSpec()) { -it } +
                androidx.compose.animation.fadeIn(animationSpec = motion.fadeInSpec()),
            exit = androidx.compose.animation.slideOutVertically(animationSpec = motion.fadeOutSpec()) { -it } +
                androidx.compose.animation.fadeOut(animationSpec = motion.fadeOutSpec())
        ) {
            Column(Modifier.fillMaxWidth().background(ground).testTag("quick_return_masthead")) {
                Row(
                    Modifier.fillMaxWidth().height(48.dp).padding(start = 8.dp, end = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GoldCircleButton(onClick = onBack, contentDescription = backDescription, modifier = Modifier.testTag("quick_return_back"))
                    MonoLine(runningHead, DecoGold, size = 11.sp)
                }
                HairRule(Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}
