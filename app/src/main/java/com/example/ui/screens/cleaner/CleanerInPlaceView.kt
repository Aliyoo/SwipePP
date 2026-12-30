package com.example.ui.screens.cleaner

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.example.R
import com.example.data.ImageDownsampleTier
import com.example.data.PhotoItemEntity
import com.example.ui.components.InlineVideoPlayer
import com.example.ui.components.PhotoArtwork
import com.example.ui.components.PhotoMat
import com.example.ui.components.PhotoMatStyle
import com.example.ui.components.formatPhotoDateTime
import com.example.ui.theme.DecoPaperCream
import com.example.ui.theme.DecoScrimInk
import com.example.ui.theme.DecoType
import com.example.ui.theme.LocalMotion
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp

private const val IN_PLACE_ZOOM = 2.2f
private const val IN_PLACE_MAX_ZOOM = 4f

/**
 * 审稿台「单击原地展开」（交互重构方案 · 决断手势表）。
 *
 * 整理流程里绝不进入查看器：单击当前卡片只是把这张照片在原处放大到整屏，
 * 方便看清细节，再单击就收起回到原来的卡片，期间不能做任何决断。
 * 所以这里没有下拉关闭——下滑在整理台里只代表「留下」，不再与查看器的
 * 「下拉退出」打架。双击放大 / 还原，双指缩放平移；系统返回同样收起。
 *
 * 视频交给内嵌播放器自带的控制条，收起走右上角「收起」或系统返回。
 */
@Composable
internal fun CleanerInPlaceView(
    photo: PhotoItemEntity,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = LocalMotion.current
    val scope = rememberCoroutineScope()
    val reveal = remember(photo.id) { Animatable(0f) }
    val zoom = remember(photo.id) { Animatable(1f) }
    var panX by remember(photo.id) { mutableFloatStateOf(0f) }
    var panY by remember(photo.id) { mutableFloatStateOf(0f) }
    var collapsing by remember(photo.id) { mutableStateOf(false) }

    LaunchedEffect(photo.id) {
        reveal.animateTo(1f, motion.heroSpec())
    }

    fun collapse() {
        if (collapsing) return
        collapsing = true
        scope.launch {
            reveal.animateTo(0f, motion.pageOutSpec())
            onCollapse()
        }
    }

    BackHandler { collapse() }

    val collapseHint = stringResource(R.string.cleaner_inplace_collapse_hint)
    val description = stringResource(R.string.cleaner_inplace_cd)
    val caption = buildString {
        photo.locationName?.takeIf { it.isNotBlank() }?.let {
            append(it)
            append(" · ")
        }
        append(formatPhotoDateTime(photo.takenAtMillis))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = reveal.value }
            .background(DecoScrimInk)
            .semantics { contentDescription = description }
            .testTag("cleaner_inplace_view")
    ) {
        PhotoMat(
            photo = photo,
            style = PhotoMatStyle.DARKROOM_MIST,
            alwaysRender = true,
            testTag = "cleaner_inplace_photo_mat",
            modifier = Modifier.fillMaxSize()
        )
        val mediaModifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                // 从卡片尺度浮起：0.9 → 1，配合透明度，像把画片举到眼前。
                val lift = 0.9f + 0.1f * reveal.value
                scaleX = lift * zoom.value
                scaleY = lift * zoom.value
                translationX = panX
                translationY = panY
            }

        if (photo.isVideo) {
            InlineVideoPlayer(
                photo = photo,
                playWhenReady = true,
                initialMuted = false,
                fillCrop = false,
                showFullControls = true,
                onOpenFullscreen = null,
                modifier = mediaModifier.statusBarsPadding().navigationBarsPadding()
            )
        } else {
            PhotoArtwork(
                photo = photo,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                showVideoBadge = false,
                downsampleTier = ImageDownsampleTier.LIGHTBOX_FULL,
                containerColor = Color.Transparent,
                modifier = mediaModifier
                    .pointerInput(photo.id) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            val next = (zoom.value * gestureZoom).coerceIn(1f, IN_PLACE_MAX_ZOOM)
                            scope.launch { zoom.snapTo(next) }
                            if (next > 1f) {
                                panX += pan.x
                                panY += pan.y
                            } else {
                                panX = 0f
                                panY = 0f
                            }
                        }
                    }
                    .pointerInput(photo.id) {
                        detectTapGestures(
                            onTap = { collapse() },
                            onDoubleTap = { tap: Offset ->
                                scope.launch {
                                    if (zoom.value > 1.05f) {
                                        panX = 0f
                                        panY = 0f
                                        zoom.animateTo(1f, motion.settleSpec())
                                    } else {
                                        // 以手指处为中心放大。
                                        panX = (size.width / 2f - tap.x) * (IN_PLACE_ZOOM - 1f)
                                        panY = (size.height / 2f - tap.y) * (IN_PLACE_ZOOM - 1f)
                                        zoom.animateTo(IN_PLACE_ZOOM, motion.settleSpec())
                                    }
                                }
                            }
                        )
                    }
            )
        }

        // 顶部：右上角「收起」，视频与照片都能看到。
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            TextButton(
                onClick = { collapse() },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cleaner_inplace_collapse")
            ) {
                Text(
                    text = stringResource(R.string.cleaner_inplace_collapse),
                    style = DecoType.Control,
                    color = DecoPaperCream
                )
            }
        }

        // 底部图注：地点 · 时间，以及「单击收起」。
        if (!photo.isVideo) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Text(
                    text = caption,
                    style = DecoType.Place,
                    color = DecoPaperCream,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = collapseHint,
                    style = DecoType.Meta,
                    color = DecoPaperCream.copy(alpha = 0.62f)
                )
            }
        }
    }
}
