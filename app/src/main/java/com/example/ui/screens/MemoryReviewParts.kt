package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.DateRangeFilter
import com.example.ui.MemoryReviewExclusions
import com.example.ui.MemoryReviewMode
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.DecoSheetHeading
import com.example.ui.components.PhotoArtwork
import com.example.ui.screens.issue.DoubleRule
import com.example.ui.screens.issue.EditorialText
import com.example.ui.screens.issue.MonoLine
import com.example.ui.theme.DecoDataFontFamily
import com.example.ui.theme.DecoDisplayFontFamily
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoGroundDeep
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoVerm
import com.example.ui.theme.DecoVermInk

internal fun MemoryReviewExclusions.hasAnyRule(): Boolean =
    excludeVideos || excludeScreenshots || excludeDocuments || hasBlockedDateRange

@Composable
internal fun MemoryReviewModeSelection(
    reviewYear: Int?,
    hasPhotos: Boolean,
    eligibleRandomCount: Int,
    onThisDayCount: Int,
    randomPreviewPhoto: PhotoItemEntity?,
    onThisDayPreviewPhoto: PhotoItemEntity?,
    showEmptyStartNotice: Boolean,
    hasActiveRules: Boolean,
    onOpenRules: () -> Unit,
    onStart: (MemoryReviewMode) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp)
            .widthIn(max = 560.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MonoLine(
            text = if (reviewYear != null) {
                stringResource(R.string.memory_review_kicker_year, reviewYear)
            } else {
                stringResource(R.string.memory_review_kicker_global)
            },
            color = DecoGold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.memory_review_intro_title),
            style = EditorialText.disp(28.sp, DecoInkOnGround),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        DoubleRule(modifier = Modifier.fillMaxWidth(0.32f), color = DecoGold)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.memory_review_intro_body),
            style = DecoType.Reading,
            color = DecoInkOnGround.copy(alpha = 0.72f),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(26.dp))

        if (reviewYear != null) {
            // Year-scoped review auto-starts whenever candidates exist; reaching here means empty/filtered.
            Surface(
                shape = RoundedCornerShape(3.dp),
                color = DecoMat.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (!hasPhotos) {
                            stringResource(R.string.memory_review_year_empty, reviewYear)
                        } else {
                            stringResource(R.string.memory_review_empty_filtered)
                        },
                        style = DecoType.Heading,
                        color = DecoInkOnGround,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("memory_review_no_candidates_notice")
                    )
                    if (hasPhotos && hasActiveRules) {
                        Surface(
                            onClick = onOpenRules,
                            shape = RoundedCornerShape(3.dp),
                            color = DecoGold.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.72f)),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.memory_review_open_rules),
                                    style = DecoType.Action,
                                    color = DecoGold
                                )
                            }
                        }
                    }
                }
            }
            return@Column
        }

        MemoryReviewEditionCard(
            issueNumber = "01",
            title = stringResource(R.string.memory_review_random_title),
            subtitle = stringResource(R.string.memory_review_random_subtitle),
            badgeText = if (eligibleRandomCount > 0) {
                stringResource(R.string.memory_review_random_pool_count, eligibleRandomCount)
            } else null,
            badgeHighlight = eligibleRandomCount > 0,
            previewPhoto = randomPreviewPhoto,
            enabled = hasPhotos,
            testTag = "memory_review_random_button",
            onClick = { onStart(MemoryReviewMode.RANDOM) }
        )

        Spacer(modifier = Modifier.height(14.dp))

        MemoryReviewEditionCard(
            issueNumber = "02",
            title = stringResource(R.string.memory_review_on_this_day_title),
            subtitle = stringResource(R.string.memory_review_on_this_day_subtitle),
            badgeText = if (onThisDayCount > 0) {
                stringResource(R.string.memory_review_on_this_day_hit_count, onThisDayCount)
            } else {
                stringResource(R.string.memory_review_on_this_day_empty_hint)
            },
            badgeHighlight = onThisDayCount > 0,
            previewPhoto = onThisDayPreviewPhoto,
            enabled = hasPhotos,
            testTag = "memory_review_on_this_day_button",
            onClick = { onStart(MemoryReviewMode.ON_THIS_DAY) }
        )

        if (!hasPhotos) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.memory_review_empty),
                color = DecoInkOnGround.copy(alpha = 0.64f),
                fontFamily = DecoDisplayFontFamily
            )
        } else if (showEmptyStartNotice) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.memory_review_empty_filtered),
                color = DecoVermInk,
                style = DecoType.Meta,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("memory_review_no_candidates_notice")
            )
        }
    }
}

@Composable
private fun MemoryReviewEditionCard(
    issueNumber: String,
    title: String,
    subtitle: String,
    badgeText: String?,
    badgeHighlight: Boolean,
    previewPhoto: PhotoItemEntity?,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(3.dp),
        color = DecoMat.copy(alpha = if (enabled) 0.84f else 0.40f),
        border = BorderStroke(1.dp, DecoGold.copy(alpha = if (enabled && badgeHighlight) 0.72f else 0.34f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 96.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (previewPhoto != null) {
                Box(
                    modifier = Modifier
                        .size(width = 58.dp, height = 70.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(DecoGroundDeep)
                        .border(1.dp, DecoGold.copy(alpha = 0.60f), RoundedCornerShape(2.dp))
                ) {
                    PhotoArtwork(
                        photo = previewPhoto,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        showVideoBadge = false,
                        showFormatBadge = false,
                        downsampleTier = ImageDownsampleTier.GRID_THUMB,
                        targetSizePx = 180,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = 58.dp, height = 70.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(DecoGold.copy(alpha = 0.08f))
                        .border(1.dp, DecoGold.copy(alpha = 0.34f), RoundedCornerShape(2.dp))
                ) {
                    Text(
                        text = issueNumber,
                        style = EditorialText.disp(22.sp, DecoGold.copy(alpha = 0.78f))
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "NO.$issueNumber",
                        style = EditorialText.mono(10.sp, DecoGold)
                    )
                    badgeText?.let { badge ->
                        Text(
                            text = "· $badge",
                            style = DecoType.Meta,
                            color = if (badgeHighlight) DecoGold else DecoInkOnGround.copy(alpha = 0.50f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = title,
                    style = DecoType.Heading,
                    color = DecoInkOnGround,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = DecoType.Meta,
                    color = DecoInkOnGround.copy(alpha = 0.66f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            DecoIcon(
                kind = DecoIconKind.CHEVRON_RIGHT,
                color = DecoGold.copy(alpha = if (enabled) 0.85f else 0.32f),
                iconSize = 18.dp
            )
        }
    }
}

@Composable
internal fun MemoryReviewActionBar(
    canAct: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onKeep: () -> Unit,
    onTreasure: () -> Unit,
    onTrash: () -> Unit,
    onNextOrFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        MemoryPagerCircleControl(
            icon = DecoIconKind.CHEVRON_LEFT,
            contentDescription = stringResource(R.string.memory_review_previous),
            enabled = canAct && hasPrevious,
            testTag = "memory_review_previous_button",
            onClick = onPrevious
        )

        MemorySealControl(
            icon = DecoIconKind.CHECK,
            label = stringResource(R.string.action_keep),
            accent = DecoGold,
            filled = false,
            orbSize = 50.dp,
            enabled = canAct,
            testTag = "memory_review_keep_button",
            onClick = onKeep
        )

        MemorySealControl(
            icon = DecoIconKind.FAVORITE,
            label = stringResource(R.string.action_favorite),
            accent = DecoGold,
            filled = true,
            orbSize = 60.dp,
            enabled = canAct,
            testTag = "memory_review_treasure_button",
            onClick = onTreasure
        )

        MemorySealControl(
            icon = DecoIconKind.DELETE,
            label = stringResource(R.string.action_trash),
            accent = DecoVerm,
            filled = false,
            orbSize = 50.dp,
            enabled = canAct,
            testTag = "memory_review_trash_button",
            onClick = onTrash
        )

        MemoryPagerCircleControl(
            icon = if (hasNext) DecoIconKind.CHEVRON_RIGHT else DecoIconKind.CHECK_CIRCLE,
            contentDescription = stringResource(if (hasNext) R.string.memory_review_next else R.string.memory_review_finish),
            enabled = canAct,
            testTag = "memory_review_next_button",
            onClick = onNextOrFinish
        )
    }
}

@Composable
private fun MemoryPagerCircleControl(
    icon: DecoIconKind,
    contentDescription: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val alpha = if (enabled) 1f else 0.32f
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(bottom = 16.dp)
    ) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            color = DecoMat.copy(alpha = 0.65f * alpha),
            border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.45f * alpha)),
            modifier = Modifier
                .size(48.dp)
                .semantics { this.contentDescription = contentDescription }
                .testTag(testTag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                DecoIcon(
                    kind = icon,
                    color = DecoInkOnGround.copy(alpha = 0.88f * alpha),
                    iconSize = 18.dp
                )
            }
        }
    }
}

@Composable
private fun MemorySealControl(
    icon: DecoIconKind,
    label: String,
    accent: Color,
    filled: Boolean,
    orbSize: Dp,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val alpha = if (enabled) 1f else 0.36f
    val containerColor = when {
        filled -> accent.copy(alpha = 0.92f * alpha)
        accent == DecoVerm -> DecoVerm.copy(alpha = 0.14f * alpha)
        else -> DecoMat.copy(alpha = 0.78f * alpha)
    }
    val iconColor = when {
        filled -> DecoGroundDeep
        accent == DecoVerm -> DecoVermInk.copy(alpha = alpha)
        else -> DecoGold.copy(alpha = alpha)
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            color = containerColor,
            border = BorderStroke(
                width = if (filled) 1.5.dp else 1.dp,
                color = accent.copy(alpha = (if (filled) 1f else 0.72f) * alpha)
            ),
            modifier = Modifier
                .size(orbSize.coerceAtLeast(48.dp))
                .semantics { contentDescription = label }
                .testTag(testTag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (filled) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp)
                            .border(0.8.dp, DecoGroundDeep.copy(alpha = 0.28f), CircleShape)
                    )
                }
                DecoIcon(
                    kind = icon,
                    color = iconColor,
                    iconSize = if (filled) 24.dp else 20.dp
                )
            }
        }
        Text(
            text = label,
            style = DecoType.Meta,
            color = (if (accent == DecoVerm) DecoVermInk else DecoInkOnGround.copy(alpha = 0.82f)).copy(alpha = alpha),
            maxLines = 1
        )
    }
}

@Composable
internal fun MemoryReviewCompletion(
    reviewYear: Int?,
    kept: Int,
    treasured: Int,
    trashed: Int,
    treasuredPhotos: List<PhotoItemEntity>,
    onNextRound: () -> Unit,
    onOpenVault: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp)
            .widthIn(max = 560.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MonoLine(
            text = stringResource(R.string.memory_review_completion_kicker),
            color = DecoGold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.memory_review_round_finished),
            style = EditorialText.disp(28.sp, DecoInkOnGround),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        DoubleRule(modifier = Modifier.fillMaxWidth(0.32f), color = DecoGold)
        Spacer(modifier = Modifier.height(18.dp))

        // Editorial 3-column finale ledger card
        Surface(
            shape = RoundedCornerShape(3.dp),
            color = DecoMat.copy(alpha = 0.86f),
            border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.56f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompletionStatColumn(
                        value = kept,
                        label = stringResource(R.string.memory_review_stat_kept),
                        valueColor = DecoInkOnGround,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(34.dp)
                            .background(DecoGold.copy(alpha = 0.28f))
                    )
                    CompletionStatColumn(
                        value = treasured,
                        label = stringResource(R.string.memory_review_stat_treasured),
                        valueColor = DecoGold,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(34.dp)
                            .background(DecoGold.copy(alpha = 0.28f))
                    )
                    CompletionStatColumn(
                        value = trashed,
                        label = stringResource(R.string.memory_review_stat_trashed),
                        valueColor = if (trashed > 0) DecoVermInk else DecoInkOnGround.copy(alpha = 0.54f),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = stringResource(R.string.memory_review_round_summary, kept, treasured, trashed),
                    style = DecoType.Meta,
                    color = DecoInkOnGround.copy(alpha = 0.68f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("memory_review_summary")
                )

                if (treasuredPhotos.isNotEmpty()) {
                    HorizontalDivider(thickness = 0.8.dp, color = DecoGold.copy(alpha = 0.26f))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        treasuredPhotos.take(4).forEach { photo ->
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(DecoGroundDeep)
                                    .border(1.dp, DecoGold.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
                            ) {
                                PhotoArtwork(
                                    photo = photo,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    showVideoBadge = false,
                                    showFormatBadge = false,
                                    downsampleTier = ImageDownsampleTier.GRID_THUMB,
                                    targetSizePx = 160,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        val nextTitle = if (reviewYear != null) {
            stringResource(R.string.memory_review_another_round_year, reviewYear)
        } else {
            stringResource(R.string.memory_review_next_round)
        }
        val nextSubtitle = if (reviewYear != null) {
            stringResource(R.string.memory_review_another_round_year_subtitle, reviewYear)
        } else {
            stringResource(R.string.memory_review_next_round_subtitle)
        }

        Surface(
            onClick = onNextRound,
            shape = RoundedCornerShape(3.dp),
            color = DecoGold.copy(alpha = 0.90f),
            border = BorderStroke(1.dp, DecoGold),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .testTag("memory_review_next_round_button")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(nextTitle, style = DecoType.Action, fontWeight = FontWeight.Bold, color = DecoGroundDeep)
                Text(nextSubtitle, style = DecoType.Meta, color = DecoGroundDeep.copy(alpha = 0.78f))
            }
        }

        if (trashed > 0) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                onClick = onOpenVault,
                shape = RoundedCornerShape(3.dp),
                color = DecoVerm.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, DecoVerm.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("memory_review_open_vault_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    DecoIcon(DecoIconKind.VAULT, DecoVermInk, iconSize = 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.memory_review_open_vault),
                        style = DecoType.Action,
                        color = DecoVermInk
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        TextButton(
            onClick = onBack,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("memory_review_done_back_button")
        ) {
            Text(stringResource(R.string.cd_back), style = DecoType.Action, color = DecoGold)
        }
    }
}

@Composable
private fun CompletionStatColumn(
    value: Int,
    label: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value.toString(),
            fontFamily = DecoDataFontFamily,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
        Text(
            text = label,
            style = DecoType.Meta,
            color = DecoInkOnGround.copy(alpha = 0.66f)
        )
    }
}

@Composable
internal fun MemoryReviewWaitingForMedia(
    restoring: Boolean = false,
    onContinue: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(if (restoring) R.string.memory_review_restoring_photo else R.string.memory_review_photo_unavailable),
            style = DecoType.Sheet,
            color = DecoInkOnGround,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(if (restoring) R.string.memory_review_restoring_hint else R.string.memory_review_progress_kept),
            style = DecoType.Reading,
            color = DecoInkOnGround.copy(alpha = 0.66f),
            textAlign = TextAlign.Center
        )
        if (onContinue != null) {
            Spacer(modifier = Modifier.height(16.dp))
            TextButton(onClick = onContinue) {
                Text(
                    stringResource(R.string.memory_review_skip_unavailable),
                    style = DecoType.Action,
                    color = DecoGold
                )
            }
        }
    }
}

@Composable
internal fun MemoryReviewEmptySession(onRestart: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            stringResource(R.string.review_access_paused),
            style = DecoType.Page,
            color = DecoInkOnGround,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            stringResource(R.string.memory_review_media_missing),
            style = DecoType.Reading,
            color = DecoInkOnGround.copy(alpha = 0.66f),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(18.dp))
        Surface(
            onClick = onRestart,
            shape = RoundedCornerShape(3.dp),
            color = DecoGold.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.72f)),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("memory_review_restart_button")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                Text(stringResource(R.string.memory_review_restart), style = DecoType.Action, color = DecoGold)
            }
        }
    }
}

@Composable
internal fun MemoryReviewExclusionPanel(
    exclusions: MemoryReviewExclusions,
    onChange: (MemoryReviewExclusions) -> Unit,
    onOpenDatePicker: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp)
            .testTag("memory_review_exclusion_panel"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DecoSheetHeading(
            title = stringResource(R.string.memory_review_block_rules),
            ink = DecoInkOnGround,
            onDismiss = onDismiss
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MemoryReviewToggle(
                label = stringResource(R.string.memory_review_media_video),
                enabled = exclusions.excludeVideos,
                modifier = Modifier.weight(1f),
                testTag = "memory_review_exclude_videos"
            ) {
                onChange(exclusions.copy(excludeVideos = !exclusions.excludeVideos))
            }
            MemoryReviewToggle(
                label = stringResource(R.string.memory_review_media_screenshots),
                enabled = exclusions.excludeScreenshots,
                modifier = Modifier.weight(1f),
                testTag = "memory_review_exclude_screenshots"
            ) {
                onChange(exclusions.copy(excludeScreenshots = !exclusions.excludeScreenshots))
            }
            MemoryReviewToggle(
                label = stringResource(R.string.memory_review_media_documents),
                enabled = exclusions.excludeDocuments,
                modifier = Modifier.weight(1f),
                testTag = "memory_review_exclude_documents"
            ) {
                onChange(exclusions.copy(excludeDocuments = !exclusions.excludeDocuments))
            }
        }
        val dateRangeLabel = if (exclusions.hasBlockedDateRange) {
            val formatted = DateRangeFilter(
                startDateKey = exclusions.blockedStartDateKey,
                endDateKey = exclusions.blockedEndDateKey
            ).formatDisplayLabel()
            stringResource(R.string.memory_review_blocked_dates_range, formatted)
        } else {
            stringResource(R.string.memory_review_set_blocked_dates)
        }
        Surface(
            onClick = onOpenDatePicker,
            shape = RoundedCornerShape(3.dp),
            color = if (exclusions.hasBlockedDateRange) DecoGold.copy(alpha = 0.16f) else DecoMat.copy(alpha = 0.36f),
            border = BorderStroke(1.dp, if (exclusions.hasBlockedDateRange) DecoGold else DecoGold.copy(alpha = 0.36f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("memory_review_blocked_dates_button")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                DecoIcon(DecoIconKind.CALENDAR, DecoGold, iconSize = 16.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = dateRangeLabel,
                    style = DecoType.ActionCompact,
                    fontWeight = if (exclusions.hasBlockedDateRange) FontWeight.Bold else FontWeight.Medium,
                    color = DecoInkOnGround,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (exclusions.hasAnyRule()) {
            TextButton(
                onClick = { onChange(MemoryReviewExclusions()) },
                modifier = Modifier
                    .align(Alignment.End)
                    .heightIn(min = 48.dp)
                    .testTag("memory_review_clear_rules_button")
            ) {
                Text(
                    text = stringResource(R.string.memory_review_clear_rules),
                    style = DecoType.ActionCompact,
                    color = DecoVermInk
                )
            }
        }
    }
}

@Composable
private fun MemoryReviewToggle(
    label: String,
    enabled: Boolean,
    modifier: Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(3.dp),
        color = if (enabled) DecoGold.copy(alpha = 0.20f) else DecoMat.copy(alpha = 0.32f),
        border = BorderStroke(1.dp, if (enabled) DecoGold else DecoGold.copy(alpha = 0.28f)),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = DecoType.ActionCompact,
                fontWeight = if (enabled) FontWeight.Bold else FontWeight.Normal,
                color = if (enabled) DecoGold else DecoInkOnGround,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
