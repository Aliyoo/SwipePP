package com.example.ui.screens.bookshelf

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.YearbookSummary
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.YearbookCollageCanvas
import com.example.ui.components.YearbookCollageTemplates
import com.example.ui.components.transitionSource
import com.example.ui.components.yearbookCoverTransitionKey
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoType
import com.example.ui.theme.EditorialSerifFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily

/**
 * 摩登画报 · 干支纪年（2026 丙午 / 2025 乙巳 / 2024 甲辰 / 2023 癸卯 / 2022 壬寅，公式通推任意年份）。
 */
private val DecoGanChars = arrayOf("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸")
private val DecoZhiChars = arrayOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")

internal fun decoGanzhiOfYear(year: Int): String {
    val gan = DecoGanChars[(year - 4).mod(DecoGanChars.size)]
    val zhi = DecoZhiChars[(year - 4).mod(DecoZhiChars.size)]
    return "$gan$zhi"
}

/**
 * 现代编辑画报年度影集画片：照片保持完整主角，刊号、年份与干支落在下方纸面图注。
 * 交互基线保持不变：滑动轮播、中央卡点击进 Flipbook、封面定制、环境光封面切换。
 */
@Composable
internal fun ModernYearbook3DCard(
    summary: YearbookSummary,
    isFocused: Boolean,
    isCarouselPaused: Boolean,
    onCustomizeCover: () -> Unit,
    onActiveSlideChanged: (PhotoItemEntity?) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gold = DecoGold
    val mat = DecoMat
    val ink = DecoInkOnGround

    val decoShape = RoundedCornerShape(4.dp)
    val photoShape = RoundedCornerShape(2.dp)

    val slides = remember(summary.coverSlides, summary.coverPhoto) {
        summary.coverSlides.ifEmpty { listOfNotNull(summary.coverPhoto) }
    }
    val slideKeys = remember(slides) { slides.map { it.id } }
    var currentSlideIndex by remember(summary.year, slideKeys) { mutableIntStateOf(0) }
    val safeSlideIndex = if (slides.isEmpty()) 0 else currentSlideIndex.coerceIn(0, slides.lastIndex)
    val displayedPhoto = slides.getOrNull(safeSlideIndex) ?: summary.coverPhoto
    val slideProgress = remember(summary.year, slideKeys) { Animatable(0f) }

    val showCollage = summary.effectiveIsCollage && slides.size >= 2
    val collageTemplate = remember(summary.collageTemplateId, summary.year, slides.size) {
        YearbookCollageTemplates.resolveTemplate(
            templateId = summary.collageTemplateId.ifBlank { null },
            year = summary.year,
            availablePhotoCount = slides.size
        )
    }

    val isCarouselActive = !showCollage && isFocused && !isCarouselPaused && slides.size > 1

    LaunchedEffect(displayedPhoto, isFocused) {
        if (isFocused) {
            onActiveSlideChanged(displayedPhoto)
        }
    }

    LaunchedEffect(summary.year, slideKeys, summary.coverIntervalSeconds, isCarouselActive) {
        if (!isCarouselActive) {
            slideProgress.snapTo(0f)
            return@LaunchedEffect
        }
        val durationMs = summary.coverIntervalSeconds.coerceIn(3, 12) * 1000
        while (true) {
            slideProgress.snapTo(0f)
            slideProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
            )
            if (slides.size > 1) {
                currentSlideIndex = (currentSlideIndex + 1) % slides.size
            }
        }
    }

    val bookInteraction = remember { MutableInteractionSource() }
    val isBookPressed by bookInteraction.collectIsPressedAsState()
    val bookPressScaleState = animateFloatAsState(
        targetValue = if (isBookPressed) 0.982f else 1f,
        animationSpec = spring(
            dampingRatio = 0.76f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "book_press_scale"
    )

    BoxWithConstraints(
        modifier = modifier
            .graphicsLayer {
                val scale = bookPressScaleState.value
                scaleX = scale
                scaleY = scale
            }
            .shadow(elevation = 14.dp, shape = decoShape, spotColor = Color.Black.copy(alpha = 0.38f))
            .clip(decoShape)
            .background(mat)
            .border(width = 1.dp, color = gold.copy(alpha = 0.72f), shape = decoShape)
            .transitionSource(yearbookCoverTransitionKey(summary.year))
            .clickable(
                interactionSource = bookInteraction,
                indication = androidx.compose.material3.ripple(color = gold),
                onClick = onClick
            )
    ) {
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val compactCover = maxWidth < 206.dp || maxHeight < 285.dp || fontScale >= 1.25f
        val captionHeight = if (compactCover) 64.dp else 82.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 4.5.dp, top = 4.5.dp, end = 4.5.dp, bottom = captionHeight + 4.5.dp)
                .clip(photoShape)
        ) {
            if (showCollage) {
                YearbookCollageCanvas(
                    photos = slides,
                    template = collageTemplate,
                    spacingDp = summary.collageSpacingDp,
                    backdrop = summary.collageBackdrop,
                    editionColor = mat,
                    slotTransforms = summary.collageSlotTransforms,
                    interactive = false,
                    downsampleTier = ImageDownsampleTier.HERO_CARD,
                    targetSizePx = 560,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("yearbook_collage_cover_${summary.year}")
                )
            } else if (displayedPhoto != null) {
                val panDirection = if (safeSlideIndex % 2 == 0) 1f else -1f

                Crossfade(
                    targetState = displayedPhoto,
                    animationSpec = tween(durationMillis = 820),
                    label = "yearbook_cover_crossfade",
                    modifier = Modifier.fillMaxSize()
                ) { slidePhoto ->
                    PhotoArtwork(
                        photo = slidePhoto,
                        contentDescription = stringResource(R.string.cd_yearbook_cover),
                        showVideoBadge = false,
                        showFormatBadge = false,
                        downsampleTier = ImageDownsampleTier.HERO_CARD,
                        targetSizePx = 768,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (isCarouselActive) {
                                    val progress = slideProgress.value
                                    val kenBurnsScale = lerp(1.00f, 1.07f, progress)
                                    scaleX = kenBurnsScale
                                    scaleY = kenBurnsScale
                                    translationX = lerp(-6f, 6f, progress) * panDirection
                                } else {
                                    scaleX = 1f
                                    scaleY = 1f
                                    translationX = 0f
                                }
                            },
                        containerColor = mat
                    )
                }

                if (isCarouselActive && slides.size > 1) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 7.dp)
                    ) {
                        val indicatorCount = minOf(slides.size, 6)
                        val activeIndicator = safeSlideIndex * indicatorCount / slides.size
                        repeat(indicatorCount) { index ->
                            val active = index == activeIndicator
                            Box(
                                modifier = Modifier
                                    .size(width = if (active) 12.dp else 5.dp, height = 1.5.dp)
                                    .background(
                                        if (active) gold else Color.White.copy(alpha = 0.46f)
                                    )
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ink.copy(alpha = 0.04f))
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(captionHeight + 4.5.dp)
                .padding(start = 4.5.dp, end = 4.5.dp, bottom = 4.5.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(gold.copy(alpha = 0.42f))
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = if (compactCover) 8.dp else 13.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.weight(1f)
                ) {
                    if (!compactCover || fontScale < 1.25f) {
                        Text(
                            text = "VOL. ${summary.year}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = if (compactCover) 8.sp else 9.sp,
                            letterSpacing = 1.1.sp,
                            color = gold.copy(alpha = 0.88f),
                            maxLines = 1
                        )
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = summary.year.toString(),
                            fontFamily = EditorialSerifFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (compactCover) 24.sp else 30.sp,
                            lineHeight = if (compactCover) 26.sp else 32.sp,
                            letterSpacing = (-0.4).sp,
                            color = ink,
                            maxLines = 1
                        )
                        Text(
                            text = decoGanzhiOfYear(summary.year),
                            style = DecoType.EditorialCaption,
                            color = ink.copy(alpha = 0.70f),
                            modifier = Modifier.padding(start = 7.dp, bottom = 2.dp),
                            maxLines = 1
                        )
                    }
                }

                if (isFocused) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .clickable(onClick = onCustomizeCover)
                            .testTag("customize_cover_button_${summary.year}")
                    ) {
                        DecoIcon(
                            kind = DecoIconKind.EDIT,
                            color = ink.copy(alpha = 0.62f),
                            iconSize = 17.dp,
                            contentDescription = stringResource(R.string.cd_customize_cover)
                        )
                    }
                }
            }

        }
    }
}
