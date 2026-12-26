package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PhotoItemEntity
import com.example.ui.GalleryEntry
import com.example.ui.screens.issue.EditorialText
import com.example.ui.screens.issue.ganzhiOf
import com.example.ui.screens.issue.monthCn
import com.example.ui.screens.issue.pad2
import com.example.ui.screens.issue.placesLine
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoInkOnGround

/** 印样里的胶片底色（深底不随主题变，照片的观感靠它托住）。 */
internal val FilmBase = Color(0xFF0B1714)
private val FilmEdge = Color(0x38C9A24A)
private val FilmSprocketHoleColor = Color(0x4DEFE3C8)
private val FilmFrameLabelBackdrop = Color(0x8A0B1714)
private val FilmFrameLabelShape = RoundedCornerShape(1.5.dp)
private val FilmFrameLabelStyle = EditorialText.mono(9.sp, Color(0xFFE2C47A)).copy(
    lineHeight = 11.sp,
    shadow = Shadow(Color(0xF0000000), offset = Offset(0f, 1f), blurRadius = 0f)
)

/** 印样列表的一项：卷头 / 一格照片 / 补齐整行的空片 / 卷尾齿孔。 */
@Immutable
internal sealed interface SheetItem {
    val key: String

    data class Roll(val divider: TimelineGridItem.MonthDivider, val roll: String, val places: String) : SheetItem {
        override val key: String = divider.stableKey
    }

    data class Frame(val item: TimelineGridItem.MediaEntry, val label: String, val fullSpan: Boolean) : SheetItem {
        override val key: String = item.stableKey
    }

    data class Blank(override val key: String) : SheetItem

    data class Tail(override val key: String) : SheetItem
}

/**
 * 把月簇网格改排成印样：每卷（一个月）= 卷头 + 胶片带，格子按 RR·NNA 编号，
 * 卷末不满一行用空片补齐，再收一条齿孔。
 */
internal fun buildContactSheet(
    gridItems: List<TimelineGridItem>,
    columns: Int,
    expandedBurstIds: Set<String>
): List<SheetItem> {
    val keysAsc = gridItems.filterIsInstance<TimelineGridItem.MonthDivider>()
        .map { it.cluster.year * 100 + it.cluster.month }.distinct().sorted()
    val out = ArrayList<SheetItem>(gridItems.size + 16)
    var col = 0
    var frame = 0
    var roll = ""
    var rollKey = ""
    var monthPhotos = ArrayList<PhotoItemEntity>()
    var pendingRoll: Int = -1

    fun closeRoll() {
        if (rollKey.isEmpty()) return
        if (col != 0) {
            for (i in col until columns) out += SheetItem.Blank("blank_${rollKey}_$i")
        }
        out += SheetItem.Tail("tail_$rollKey")
        col = 0
    }

    fun finishPlaces() {
        if (pendingRoll >= 0) {
            val r = out[pendingRoll] as SheetItem.Roll
            out[pendingRoll] = r.copy(places = monthPhotos.placesLine(separator = "·"))
        }
    }

    for (item in gridItems) {
        when (item) {
            is TimelineGridItem.MonthDivider -> {
                closeRoll()
                finishPlaces()
                val c = item.cluster
                roll = pad2(keysAsc.indexOf(c.year * 100 + c.month) + 1)
                rollKey = c.yearMonthKey + "_" + c.firstGridIndex
                frame = 0
                monthPhotos = ArrayList()
                pendingRoll = out.size
                out += SheetItem.Roll(item, roll, "")
            }
            is TimelineGridItem.MediaEntry -> {
                val entry = item.entry
                val full = entry is GalleryEntry.Burst && entry.groupId in expandedBurstIds
                when (entry) {
                    is GalleryEntry.Single -> monthPhotos.add(entry.photo)
                    is GalleryEntry.Burst -> monthPhotos.addAll(entry.photos)
                }
                if (full && col != 0) {
                    for (i in col until columns) out += SheetItem.Blank("blank_${item.stableKey}_$i")
                    col = 0
                }
                frame++
                out += SheetItem.Frame(item, "$roll·${pad2(frame)}A", full)
                col = if (full) 0 else (col + 1) % columns
            }
        }
    }
    closeRoll()
    finishPlaces()
    return out
}

/** 卷头：「2026 · 三月」+ 干支·地名 + 细金线 + ROLL 07 · 18 张，下接胶片带上沿齿孔。 */
@Composable
internal fun ContactRollHeader(
    roll: SheetItem.Roll,
    trailing: (@Composable () -> Unit)? = null
) {
    val c = roll.divider.cluster
    val titleText = remember(c.year, c.month) { "${c.year} · ${monthCn(c.month)}" }
    val subtitleText = remember(c.year, roll.places) {
        val gz = ganzhiOf(c.year)
        if (roll.places.isBlank()) gz else "$gz · ${roll.places}"
    }
    val rollMetaText = remember(roll.roll, c.totalMediaCount) { "ROLL ${roll.roll} · ${c.totalMediaCount} 张" }
    val titleStyle = EditorialText.disp(21.sp, DecoInkOnGround).copy(lineHeight = 28.sp)
    Column(Modifier.fillMaxWidth().testTag("timeline_cluster_header_${c.yearMonthKey}")) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 26.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(titleText, style = titleStyle, maxLines = 1)
            Text(
                subtitleText,
                style = EditorialText.disp(13.sp, DecoGold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Box(Modifier.weight(1f).height(1.dp).background(DecoGold.copy(alpha = 0.38f)))
            Text(
                rollMetaText,
                style = EditorialText.data(10.sp, DecoGold),
                maxLines = 1,
                modifier = Modifier.testTag("contact_roll_${c.yearMonthKey}")
            )
            trailing?.invoke()
        }
        FilmSprockets(top = true)
    }
}

/** 胶片带齿孔一条：深底 + 一排圆角小方孔（drawWithCache 合并单 Path，避免每帧 22 次独立绘制）。 */
@Composable
internal fun FilmSprockets(top: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(12.dp)
            .background(FilmBase)
            .drawWithCache {
                val edge = 1.dp.toPx()
                val edgeTop = if (top) 0f else size.height - edge
                val edgeSize = Size(size.width, edge)
                val holeW = 7.dp.toPx()
                val step = 17.dp.toPx()
                val holeH = 5.dp.toPx()
                val corner = CornerRadius(1.dp.toPx())
                val y = if (top) 7.dp.toPx() - holeH / 2 + 1.dp.toPx() else 5.dp.toPx() - holeH / 2 - 1.dp.toPx()
                val rightLimit = size.width - 6.dp.toPx()
                val holesPath = Path().apply {
                    var x = 6.dp.toPx() + 5.dp.toPx()
                    while (x + holeW < rightLimit) {
                        addRoundRect(
                            RoundRect(
                                left = x,
                                top = y,
                                right = x + holeW,
                                bottom = y + holeH,
                                cornerRadius = corner
                            )
                        )
                        x += step
                    }
                }
                onDrawBehind {
                    drawRect(FilmEdge, topLeft = Offset(0f, edgeTop), size = edgeSize)
                    drawPath(holesPath, FilmSprocketHoleColor)
                }
            }
    )
}

/** 一格胶片：深底留 2dp 片缝，左下角压金色片号（零高斯模糊，亮底照片同样清晰）。 */
@Composable
internal fun FilmFrame(label: String, content: @Composable () -> Unit) {
    Box(Modifier.background(FilmBase).padding(2.dp)) {
        content()
        Text(
            text = label,
            style = FilmFrameLabelStyle,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 3.dp, bottom = 3.dp)
                .background(FilmFrameLabelBackdrop, FilmFrameLabelShape)
                .padding(horizontal = 3.dp, vertical = 0.5.dp)
        )
    }
}

@Composable
internal fun FilmBlank() {
    Box(Modifier.background(FilmBase).padding(2.dp).fillMaxWidth().aspectRatio(GALLERY_TILE_ASPECT))
}

/** 「暗房工具」框：最近移出 / 相似照片。 */
@Composable
fun DarkroomTools(
    trashSub: String,
    similarSub: String,
    onOpenTrash: () -> Unit,
    onOpenSimilar: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 40.dp).testTag("darkroom_tools")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("暗房工具", style = EditorialText.disp(22.sp, DecoInkOnGround).copy(lineHeight = 30.sp))
            Box(Modifier.weight(1f).height(1.dp).background(DecoGold.copy(alpha = 0.38f)))
        }
        Column(
            Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .goldDoubleFrame(DecoGold)
                .padding(4.dp)
        ) {
            DarkroomRow("最近移出", trashSub, verm = true, onClick = onOpenTrash, tag = "darkroom_trash")
            Box(Modifier.padding(start = 62.dp).fillMaxWidth().height(1.dp).background(DecoGold.copy(alpha = 0.3f)))
            DarkroomRow("相似照片", similarSub, verm = false, onClick = onOpenSimilar, tag = "darkroom_similar")
        }
    }
}

@Composable
private fun DarkroomRow(title: String, sub: String, verm: Boolean, onClick: () -> Unit, tag: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(0.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (verm) com.example.ui.theme.DecoVerm else Color.Transparent)
                .then(if (verm) Modifier else Modifier.goldDoubleFrame(DecoGold, single = true))
                .padding(8.dp)
        ) {
            DecoIcon(
                kind = if (verm) DecoIconKind.RESTORE else DecoIconKind.LAYERS,
                color = if (verm) com.example.ui.theme.DecoPaperCream else DecoGold,
                iconSize = 20.dp
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = EditorialText.disp(18.sp, DecoInkOnGround).copy(lineHeight = 24.sp))
            Text(sub, style = EditorialText.disp(12.sp, DecoInkOnGround.copy(alpha = 0.7f)).copy(lineHeight = 17.sp))
        }
        DecoIcon(kind = DecoIconKind.CHEVRON_RIGHT, color = DecoGold, iconSize = 18.dp)
    }
}

/** 双金框：外 1.5dp 金线、内缩 3.5dp 的半透明细线（原型暗房工具框）。 */
internal fun Modifier.goldDoubleFrame(gold: Color, single: Boolean = false): Modifier =
    this.drawBehind {
        val px = density
        drawRoundRect(gold, size = size, cornerRadius = CornerRadius(3 * px), style = Stroke(1.5f * px))
        if (!single) {
            val inset = 3.5f * px
            drawRect(
                gold.copy(alpha = 0.5f),
                topLeft = Offset(inset, inset),
                size = Size(size.width - inset * 2, size.height - inset * 2),
                style = Stroke(1f * px)
            )
        }
    }

/** 卷头右侧的小印章按钮：整理 / 再看 / 全选。 */
@Composable
internal fun ContactRollAction(label: String, filled: Boolean, tag: String, onClick: () -> Unit) {
    val gold = DecoGold
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(if (filled) gold else Color.Transparent)
            .goldDoubleFrame(gold, single = true)
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            label,
            style = EditorialText.disp(12.sp, if (filled) com.example.ui.theme.DecoMat else gold).copy(lineHeight = 16.sp),
            maxLines = 1
        )
    }
}
