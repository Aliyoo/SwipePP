package com.example.ui.screens.today

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.data.smarttag.SmartCategory
import com.example.sensor.rememberHapticEngine
import com.example.ui.LocalFloatingDockInset
import com.example.ui.ReunionKind
import com.example.ui.TodayReunion
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.formatEditorialPhotoTitle
import com.example.ui.screens.chineseYearCount
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoThemeScrim
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalMotion
import kotlin.math.absoluteValue
import kotlinx.coroutines.launch

private val ReunionActionShape = RoundedCornerShape(3.dp)
private val OnReunionPhoto = Color(0xFFF8F5EE)

/**
 * Time-Bridge Editorial Spread: transforms cross-year reunions from a flat thumbnail grid into
 * a tactile archival print deck linked by a gold chronological timeline bridge.
 */
@Composable
internal fun ReunionIssuePage(
    reunion: TodayReunion,
    onOpenPhoto: (PhotoItemEntity) -> Unit,
    onShuffle: () -> Unit,
    onMute: (String) -> Unit,
    onOpenMap: ((PhotoItemEntity) -> Unit)? = null,
    onActivePhotoChanged: ((PhotoItemEntity) -> Unit)? = null,
    nextTitle: String? = null,
    onNext: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalMotion.current.reduced
    val floatingDockInset = LocalFloatingDockInset.current
    val numerals = stringResource(R.string.today_numerals)
    val haptic = rememberHapticEngine()

    Column(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 56.dp, bottom = 4.dp + floatingDockInset)
        ) {
            AnimatedContent(
                targetState = reunion,
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        (fadeIn(tween(240)) + scaleIn(initialScale = 0.985f, animationSpec = tween(240)))
                            .togetherWith(fadeOut(tween(150)))
                    }
                },
                contentKey = { "${it.themeKey}:${it.photos.joinToString(",") { p -> p.id.toString() }}" },
                label = "today_reunion_shuffle_transition",
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) { activeReunion ->
                val photos = activeReunion.photos
                val pagerState = rememberPagerState(pageCount = { photos.size.coerceAtLeast(1) })
                val scope = rememberCoroutineScope()
                val activePhoto = photos.getOrNull(pagerState.currentPage) ?: photos.firstOrNull()
                LaunchedEffect(activePhoto?.id) {
                    if (activePhoto != null) onActivePhotoChanged?.invoke(activePhoto)
                }

                val years = remember(photos) { photos.map { it.year }.distinct().sorted() }
                val spanYears = remember(years) {
                    if (years.size >= 2) (years.last() - years.first()).coerceAtLeast(1) else 1
                }
                val kicker = when (activeReunion.kind) {
                    ReunionKind.PLACE -> stringResource(R.string.today_reunion_kicker_place)
                    ReunionKind.SCENE -> stringResource(R.string.today_reunion_kicker_scene)
                    ReunionKind.CHANCE -> stringResource(R.string.today_reunion_kicker_chance)
                }
                val title = when (activeReunion.kind) {
                    ReunionKind.CHANCE -> stringResource(R.string.today_reunion_chance_title)
                    ReunionKind.SCENE -> stringResource(
                        R.string.today_reunion_theme_title,
                        chineseYearCount(photos.size, numerals),
                        activeReunion.category?.let { reunionSceneNoun(it) }.orEmpty()
                    )
                    ReunionKind.PLACE -> stringResource(
                        R.string.today_reunion_theme_title,
                        chineseYearCount(photos.size, numerals),
                        activeReunion.place.orEmpty()
                    )
                }
                val subtitle = if (years.size >= 2 && years.last() > years.first()) {
                    stringResource(
                        R.string.today_reunion_narrative_span,
                        spanYears,
                        years.first(),
                        years.last()
                    )
                } else if (years.isNotEmpty()) {
                    stringResource(
                        R.string.today_reunion_subtitle,
                        years.size,
                        years.first(),
                        years.last()
                    )
                } else {
                    ""
                }

                Column(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(bottom = 4.dp)
                        ) {
                            Box(
                                Modifier
                                    .width(14.dp)
                                    .height(0.75.dp)
                                    .background(DecoGold.copy(alpha = 0.72f))
                            )
                            Text(
                                text = kicker,
                                fontFamily = DecoDataFontFamily,
                                fontSize = 11.sp,
                                letterSpacing = 1.4.sp,
                                color = DecoGold
                            )
                        }
                        Text(
                            text = title,
                            fontFamily = DecoDisplayFontFamily,
                            fontSize = 34.sp,
                            lineHeight = 42.sp,
                            color = DecoInkOnGround,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("today_reunion_title")
                        )
                        if (subtitle.isNotEmpty()) {
                            Text(
                                text = subtitle,
                                style = DecoType.Reading.copy(fontSize = 14.sp, lineHeight = 20.sp),
                                color = DecoInkOnGround.copy(alpha = 0.74f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
                            )
                        }
                    }

                    // Interactive tactile archival print deck
                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = 32.dp),
                        pageSpacing = 14.dp,
                        key = { idx -> photos.getOrNull(idx)?.id ?: idx },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("today_reunion_deck")
                    ) { index ->
                        val photo = photos.getOrNull(index) ?: return@HorizontalPager
                        val cardModifier = Modifier.graphicsLayer {
                            if (!reducedMotion) {
                                val distance = pagerState.getOffsetDistanceInPages(index).coerceIn(-1f, 1f)
                                val scale = lerp(1f, 0.91f, distance.absoluteValue)
                                scaleX = scale
                                scaleY = scale
                                rotationZ = -distance * 2.6f
                                alpha = lerp(1f, 0.72f, distance.absoluteValue)
                            }
                        }
                        TimeBridgePrintCard(
                            photo = photo,
                            index = index,
                            total = photos.size,
                            onClick = { onOpenPhoto(photo) },
                            modifier = cardModifier.fillMaxSize()
                        )
                    }

                    // Gold chronological timeline bridge connecting every photo in the reunion
                    TimeBridgeTimelineRail(
                        photos = photos,
                        activeIndex = pagerState.currentPage.coerceIn(0, (photos.size - 1).coerceAtLeast(0)),
                        onSelectIndex = { targetIdx ->
                            haptic.bookshelfDetent()
                            scope.launch {
                                if (reducedMotion) pagerState.scrollToPage(targetIdx)
                                else pagerState.animateScrollToPage(targetIdx)
                            }
                        },
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                    )
                }
            }

            // Editorial action bar
            val mapCandidate = remember(reunion.photos) {
                reunion.photos.firstOrNull {
                    (it.latitude != null && it.longitude != null) || !it.locationName.isNullOrBlank()
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 2.dp)
            ) {
                OutlinedButton(
                    onClick = onShuffle,
                    shape = ReunionActionShape,
                    border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.65f)),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("today_reunion_shuffle")
                ) {
                    DecoIcon(
                        kind = DecoIconKind.REFRESH,
                        color = DecoGold,
                        iconSize = 15.dp
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(stringResource(R.string.today_reunion_shuffle), style = DecoType.Action, color = DecoInkOnGround)
                }
                if (mapCandidate != null && onOpenMap != null) {
                    TextButton(
                        onClick = { onOpenMap(mapCandidate) },
                        shape = ReunionActionShape,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("today_reunion_open_map"),
                        colors = ButtonDefaults.textButtonColors(contentColor = DecoGold)
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.LOCATION,
                            color = DecoGold,
                            iconSize = 14.dp
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            stringResource(R.string.today_reunion_open_map),
                            style = DecoType.Action,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else if (reunion.kind != ReunionKind.CHANCE) {
                    TextButton(
                        onClick = { onMute(reunion.themeKey) },
                        shape = ReunionActionShape,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("today_reunion_mute"),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = DecoInkOnGround.copy(alpha = 0.72f)
                        )
                    ) {
                        Text(stringResource(R.string.today_reunion_mute), style = DecoType.Action)
                    }
                }
            }
            if (mapCandidate != null && onOpenMap != null && reunion.kind != ReunionKind.CHANCE) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    TextButton(
                        onClick = { onMute(reunion.themeKey) },
                        shape = ReunionActionShape,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("today_reunion_mute"),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = DecoInkOnGround.copy(alpha = 0.64f)
                        )
                    ) {
                        Text(stringResource(R.string.today_reunion_mute), style = DecoType.Meta.copy(fontSize = 12.sp))
                    }
                }
            }
            if (nextTitle != null && onNext != null) {
                TodayNextChapterCue(
                    nextTitle = nextTitle,
                    ink = DecoInkOnGround,
                    gold = DecoGold,
                    onClick = onNext,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }
        }
    }
}

@Composable
private fun TimeBridgePrintCard(
    photo: PhotoItemEntity,
    index: Int,
    total: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val scrim = DecoThemeScrim
    val cardShape = RoundedCornerShape(3.dp)
    val cardCd = stringResource(R.string.today_reunion_card_cd, photo.year, photo.month, photo.day)
    val place = photo.locationName?.trim().orEmpty()

    Column(
        modifier = modifier
            .padding(vertical = 6.dp)
            .shadow(
                elevation = if (isDark) 14.dp else 8.dp,
                shape = cardShape,
                ambientColor = scrim.copy(alpha = 0.36f),
                spotColor = scrim.copy(alpha = 0.42f)
            )
            .clip(cardShape)
            .background(DecoMat)
            .border(1.dp, DecoGold.copy(alpha = 0.42f), cardShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = cardCd }
            .testTag("today_reunion_card_${photo.id}")
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 7.dp, end = 7.dp, top = 7.dp)
                .clip(RoundedCornerShape(2.dp))
        ) {
            PhotoArtwork(
                photo = photo,
                contentDescription = formatEditorialPhotoTitle(photo),
                contentScale = ContentScale.Crop,
                showFormatBadge = false,
                showVideoBadge = false,
                downsampleTier = ImageDownsampleTier.PREVIEW_CARD,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, scrim.copy(alpha = 0.72f))
                        )
                    )
            )
            Text(
                text = stringResource(R.string.today_plate_edition, index + 1, photo.year),
                fontFamily = DecoDataFontFamily,
                fontSize = 10.sp,
                letterSpacing = 1.1.sp,
                color = OnReunionPhoto.copy(alpha = 0.90f),
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 9.dp, bottom = 7.dp)
            )
            if (photo.isFavorite) {
                val favCd = stringResource(R.string.today_reunion_favorited_cd)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .size(24.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(DecoVerm.copy(alpha = 0.92f))
                        .semantics { contentDescription = favCd }
                        .testTag("today_reunion_fav_${photo.id}")
                ) {
                    DecoIcon(
                        kind = DecoIconKind.FAVORITE,
                        color = DecoPaperCream,
                        selected = true,
                        iconSize = 13.dp
                    )
                }
            }
        }
        // Archival print bottom margin stamp
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp)
        ) {
            Text(
                text = if (place.isNotEmpty()) {
                    "${photo.year}.${"%02d".format(photo.month)}.${"%02d".format(photo.day)} · $place"
                } else {
                    "${photo.year}.${"%02d".format(photo.month)}.${"%02d".format(photo.day)}"
                },
                fontFamily = DecoDataFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.5.sp,
                color = DecoInkOnGround.copy(alpha = 0.86f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${index + 1} / $total",
                fontFamily = DecoDataFontFamily,
                fontSize = 10.sp,
                color = DecoGold
            )
        }
    }
}

@Composable
private fun TimeBridgeTimelineRail(
    photos: List<PhotoItemEntity>,
    activeIndex: Int,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (photos.isEmpty()) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("today_reunion_timeline")
    ) {
        photos.forEachIndexed { idx, photo ->
            val isSelected = idx == activeIndex
            if (idx > 0) {
                Box(
                    Modifier
                        .width(18.dp)
                        .height(0.85.dp)
                        .background(DecoGold.copy(alpha = 0.42f))
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Tab, onClick = { onSelectIndex(idx) })
                    .semantics { selected = isSelected }
                    .padding(horizontal = 6.dp)
            ) {
                Box(
                    Modifier
                        .size(if (isSelected) 7.dp else 5.dp)
                        .rotate(45f)
                        .background(if (isSelected) DecoGold else DecoInkOnGround.copy(alpha = 0.30f))
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.today_reunion_tile_year, photo.year),
                    fontFamily = DecoDataFontFamily,
                    fontSize = 11.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) DecoGold else DecoInkOnGround.copy(alpha = 0.64f),
                    modifier = Modifier.testTag("today_reunion_year_${photo.id}")
                )
            }
        }
    }
}

@Composable
private fun reunionSceneNoun(category: SmartCategory): String = stringResource(
    when (category) {
        SmartCategory.FOOD -> R.string.today_scene_food
        SmartCategory.DRINK -> R.string.today_scene_drink
        SmartCategory.PET -> R.string.today_scene_pet
        SmartCategory.ANIMAL -> R.string.today_scene_animal
        SmartCategory.NATURE -> R.string.today_scene_nature
        SmartCategory.WATER -> R.string.today_scene_water
        SmartCategory.SNOW -> R.string.today_scene_snow
        SmartCategory.SUNSET -> R.string.today_scene_sunset
        SmartCategory.SKY -> R.string.today_scene_sky
        SmartCategory.CITY -> R.string.today_scene_city
        SmartCategory.NIGHT -> R.string.today_scene_night
        SmartCategory.FLOWER -> R.string.today_scene_flower
        SmartCategory.LANDMARK -> R.string.today_scene_landmark
        SmartCategory.SPORT -> R.string.today_scene_sport
        SmartCategory.ART -> R.string.today_scene_art
        SmartCategory.VEHICLE -> R.string.today_scene_vehicle
        else -> R.string.today_title_reunion
    }
)
