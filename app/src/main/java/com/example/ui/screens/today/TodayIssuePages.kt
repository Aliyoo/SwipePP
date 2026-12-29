package com.example.ui.screens.today

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.CalendarDay
import com.example.ui.FlipYearUiState
import com.example.ui.LocalFloatingDockInset
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoSunburst
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.rememberIssuePaletteStrip
import com.example.ui.screens.issue.EditorialText
import com.example.ui.screens.issue.FittedArtText
import com.example.ui.screens.issue.LocalEditorialCoverHandoff
import com.example.ui.screens.issue.TreasureSeal
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoThemeScrim
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.LocalIsDarkTheme

private val DecoActionShape = RoundedCornerShape(3.dp)

/**
 * Ex-Libris Living Colophon: closes the Today Edition with a genuine chromatic palette strip
 * extracted from the photos viewed in this session, a calm monthly Ex-Libris reading seal,
 * and a hardcover Yearbook transition.
 */
@Composable
internal fun EndIssuePage(
    uiState: FlipYearUiState,
    viewedCount: Int,
    movedCount: Int,
    onOpenYearbook: () -> Unit,
    favoritedCount: Int = 0,
    savedBytes: Long = 0L,
    today: CalendarDay = CalendarDay.today(),
    viewedPhotos: List<PhotoItemEntity> = emptyList(),
    monthlyReadCount: Int = 1,
    onBackToCover: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val floatingDockInset = LocalFloatingDockInset.current
    val coverHandoff = LocalEditorialCoverHandoff.current
    val scrim = DecoThemeScrim
    val newest = uiState.yearbooks.maxByOrNull { it.year }
    val paletteSources = remember(viewedPhotos, newest?.coverPhoto) {
        viewedPhotos.ifEmpty { listOfNotNull(newest?.coverPhoto) }
    }
    val issuePalette = rememberIssuePaletteStrip(paletteSources)
    val openNewestYearbook: () -> Unit = {
        newest?.let { coverHandoff?.record(it.year, it.coverPhoto?.id) }
        onOpenYearbook()
    }
    val statsLine = buildString {
        append(stringResource(R.string.today_end_stats, viewedCount))
        if (favoritedCount > 0) {
            append(stringResource(R.string.today_end_favorited, favoritedCount))
        }
        if (movedCount > 0) {
            append(stringResource(R.string.today_end_moved, movedCount))
            if (savedBytes > 0L) {
                append(stringResource(R.string.today_end_saved, Formatter.formatShortFileSize(context, savedBytes)))
            }
        }
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = floatingDockInset)
            .testTag("today_page_end_content")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            Box(
                Modifier
                    .size(4.5.dp)
                    .rotate(45f)
                    .background(DecoGold.copy(alpha = 0.72f))
            )
            Text(
                text = stringResource(R.string.today_end_colophon_date, today.year, today.month, today.day),
                fontFamily = DecoDataFontFamily,
                fontSize = 11.sp,
                letterSpacing = 1.6.sp,
                color = DecoGold.copy(alpha = 0.88f)
            )
            Box(
                Modifier
                    .size(4.5.dp)
                    .rotate(45f)
                    .background(DecoGold.copy(alpha = 0.72f))
            )
        }
        // Calm monthly Ex-Libris reading seal
        if (monthlyReadCount > 0) {
            val sealShape = RoundedCornerShape(2.5.dp)
            Box(
                modifier = Modifier
                    .padding(bottom = 12.dp)
                    .clip(sealShape)
                    .background(DecoMat.copy(alpha = 0.78f))
                    .border(0.75.dp, DecoVerm.copy(alpha = 0.62f), sealShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("today_end_ex_libris")
            ) {
                Text(
                    text = stringResource(R.string.today_end_ex_libris, monthlyReadCount),
                    fontFamily = DecoDataFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.1.sp,
                    color = DecoVerm
                )
            }
        }
        Box(contentAlignment = Alignment.Center) {
            DecoSunburst(
                modifier = Modifier.size(width = 300.dp, height = 300.dp),
                opacity = if (isDark) 0.16f else 0.12f,
                fadeOut = true
            )
            if (newest != null) {
                val coverShape = RoundedCornerShape(3.dp)
                Box(
                    Modifier
                        .size(width = 184.dp, height = 252.dp)
                        .graphicsLayer { rotationZ = -1.6f }
                        .shadow(
                            elevation = if (isDark) 12.dp else 8.dp,
                            shape = coverShape,
                            ambientColor = scrim.copy(alpha = 0.40f),
                            spotColor = scrim.copy(alpha = 0.45f)
                        )
                        .clip(coverShape)
                        .background(DecoGroundDeep)
                        .border(1.dp, DecoGold.copy(alpha = 0.48f), coverShape)
                        .clickable(role = Role.Button, onClick = openNewestYearbook)
                        .testTag("today_end_yearbook_cover")
                ) {
                    newest.coverPhoto?.let { cover ->
                        PhotoArtwork(
                            photo = cover,
                            contentDescription = stringResource(R.string.today_yearbook_cover_cd, newest.year),
                            contentScale = ContentScale.Crop,
                            showFormatBadge = false,
                            showVideoBadge = false,
                            downsampleTier = ImageDownsampleTier.PREVIEW_CARD,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Transparent, scrim.copy(alpha = 0.88f))
                            )
                        )
                    )
                    FittedArtText(
                        text = newest.year.toString(),
                        baseStyle = EditorialText.serif(48.sp),
                        maxFontSize = 48.sp,
                        minFontSize = 24.sp,
                        color = DecoPaperCream,
                        plateInk = DecoGold,
                        modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                    )
                    if (newest.favoriteCount > 0) {
                        TreasureSeal(newest.favoriteCount, Modifier.align(Alignment.TopEnd).padding(9.dp))
                    }
                }
            }
        }
        // Today's Chromatic Palette Strip
        if (issuePalette.isNotEmpty()) {
            TodayChromaticPaletteStrip(
                swatches = issuePalette,
                modifier = Modifier.padding(top = 14.dp)
            )
        }
        Text(
            stringResource(R.string.today_end_title),
            fontFamily = DecoDisplayFontFamily,
            fontSize = 30.sp,
            color = DecoInkOnGround,
            modifier = Modifier.padding(top = 12.dp)
        )
        Text(
            text = statsLine,
            style = DecoType.Reading,
            color = DecoInkOnGround.copy(alpha = 0.78f),
            modifier = Modifier.padding(top = 5.dp, bottom = 16.dp)
        )
        Button(
            onClick = openNewestYearbook,
            shape = DecoActionShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier.heightIn(min = 48.dp).testTag("today_end_open_yearbook")
        ) {
            Text(
                if (newest != null) {
                    stringResource(R.string.today_end_open_yearbook, newest.year)
                } else {
                    stringResource(R.string.today_end_open_yearbooks)
                },
                style = DecoType.Action
            )
        }
        if (onBackToCover != null) {
            TextButton(
                onClick = onBackToCover,
                shape = DecoActionShape,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .heightIn(min = 48.dp)
                    .testTag("today_end_back_to_cover"),
                colors = ButtonDefaults.textButtonColors(contentColor = DecoInkOnGround.copy(alpha = 0.72f))
            ) {
                DecoIcon(
                    kind = DecoIconKind.ARROW_UP,
                    color = DecoGold,
                    iconSize = 14.dp
                )
                Spacer(Modifier.width(5.dp))
                Text(stringResource(R.string.today_end_back_to_cover), style = DecoType.Action)
            }
        }
    }
}

@Composable
private fun TodayChromaticPaletteStrip(
    swatches: List<Color>,
    modifier: Modifier = Modifier
) {
    val label = stringResource(R.string.today_end_palette_label)
    val stripShape = RoundedCornerShape(2.5.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .clip(stripShape)
            .background(DecoMat.copy(alpha = 0.80f))
            .border(0.75.dp, DecoGold.copy(alpha = 0.34f), stripShape)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .testTag("today_end_palette_strip")
    ) {
        Text(
            text = label,
            fontFamily = DecoDataFontFamily,
            fontSize = 10.sp,
            letterSpacing = 1.0.sp,
            color = DecoInkOnGround.copy(alpha = 0.68f)
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            swatches.forEach { swatch ->
                Box(
                    Modifier
                        .size(width = 18.dp, height = 10.dp)
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(swatch)
                        .border(0.5.dp, DecoGold.copy(alpha = 0.38f), RoundedCornerShape(1.5.dp))
                )
            }
        }
    }
}

@Composable
internal fun TodayNextChapterCue(
    nextTitle: String,
    ink: Color,
    gold: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = stringResource(R.string.today_next_chapter_cue, nextTitle)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label }
            .testTag("today_next_chapter_cue")
    ) {
        Box(
            Modifier
                .width(14.dp)
                .height(0.75.dp)
                .background(gold.copy(alpha = 0.45f))
        )
        Spacer(Modifier.width(8.dp))
        DecoIcon(
            kind = DecoIconKind.ARROW_UP,
            color = gold.copy(alpha = 0.90f),
            iconSize = 12.dp
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            fontFamily = DecoDataFontFamily,
            fontSize = 11.sp,
            letterSpacing = 0.8.sp,
            color = ink.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .width(14.dp)
                .height(0.75.dp)
                .background(gold.copy(alpha = 0.45f))
        )
    }
}
