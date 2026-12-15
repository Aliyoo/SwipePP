package com.example.ui.screens.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.DecoBottomDrawer
import com.example.ui.components.DecoEditorialTab
import com.example.ui.components.DecoEditorialTabDivider
import com.example.ui.components.DecoSheetHeading
import com.example.ui.components.GallerySmartFilter
import com.example.ui.components.displayLabel
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.LocalFlipYearPalette
import kotlinx.coroutines.flow.first

private val galleryTabs = listOf(
    GallerySmartFilter.ALL, GallerySmartFilter.SIMILAR_PHOTOS, GallerySmartFilter.BLURRY_LOW_QUALITY,
    GallerySmartFilter.TREASURED, GallerySmartFilter.BURSTS, GallerySmartFilter.LARGE_PHOTOS,
    GallerySmartFilter.LARGE_VIDEOS, GallerySmartFilter.SCREENSHOTS, GallerySmartFilter.CHAT_SAVES,
    GallerySmartFilter.MISSING_LOCATION, GallerySmartFilter.LIVE_PHOTOS,
    GallerySmartFilter.ANIMATED_IMAGES, GallerySmartFilter.SPECIAL_FORMATS
)

@Composable
internal fun GalleryEditorialTabs(
    selection: GallerySmartFilter,
    onSelect: (GallerySmartFilter) -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(selection) {
        val index = galleryTabs.indexOf(selection)
        if (index < 0) return@LaunchedEffect
        val layout = snapshotFlow { listState.layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
        val selectedItem = layout.visibleItemsInfo.firstOrNull { it.index == index }
        if (selectedItem == null || selectedItem.offset < layout.viewportStartOffset ||
            selectedItem.offset + selectedItem.size > layout.viewportEndOffset) {
            listState.animateScrollToItem(index)
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        val ground = LocalFlipYearPalette.current.decoGround
        Box(Modifier.fillMaxWidth()) {
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxWidth().selectableGroup().testTag("gallery_quick_smart_strip"),
                horizontalArrangement = Arrangement.spacedBy(11.dp),
                contentPadding = PaddingValues(end = 28.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                items(galleryTabs, key = { it.name }) { filter ->
                    DecoEditorialTab(
                        label = filter.displayLabel(),
                        selected = selection == filter,
                        onClick = { onSelect(filter) },
                        modifier = Modifier.widthIn(min = 48.dp).testTag("gallery_quick_${filter.name.lowercase()}")
                    )
                }
            }
            if (listState.canScrollBackward) {
                Box(
                    Modifier.align(Alignment.CenterStart).width(24.dp).matchParentSize()
                        .background(Brush.horizontalGradient(listOf(ground, ground.copy(alpha = 0f))))
                )
            }
            if (listState.canScrollForward) {
                Box(
                    Modifier.align(Alignment.CenterEnd).width(28.dp).matchParentSize()
                        .background(Brush.horizontalGradient(listOf(ground.copy(alpha = 0f), ground)))
                )
            }
        }
        DecoEditorialTabDivider()
    }
}

@Composable
internal fun GalleryActionsDrawer(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    DecoBottomDrawer(onDismiss = onDismiss, modifier = modifier) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp)
                .padding(bottom = 18.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            DecoSheetHeading(title, DecoInkOnGround, onDismiss)
            content()
        }
    }
}


@Composable
internal fun GalleryDrawerAction(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(3.dp),
        color = Color.Transparent,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            leadingIcon?.invoke()
            Column(Modifier.weight(1f)) { text() }
            trailingIcon?.invoke()
        }
    }
}
