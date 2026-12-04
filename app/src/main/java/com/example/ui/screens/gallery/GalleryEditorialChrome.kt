package com.example.ui.screens.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.ActiveCleanerSession
import com.example.ui.components.DecoIcon
import com.example.ui.components.DecoIconKind
import com.example.ui.components.GallerySmartFilter
import com.example.ui.components.displayLabel
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat
import com.example.ui.theme.DecoType

private val mainGalleryTabs = listOf(
    GallerySmartFilter.ALL, GallerySmartFilter.SIMILAR_PHOTOS, GallerySmartFilter.TREASURED
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GalleryEditorialTabs(
    selection: GallerySmartFilter,
    onSelect: (GallerySmartFilter) -> Unit,
    densityControl: @Composable () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 12.dp)
            .testTag("gallery_quick_smart_strip"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FlowRow(
            Modifier.weight(1f).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            mainGalleryTabs.forEach { filter ->
                GalleryEditorialTab(
                    label = filter.displayLabel(),
                    selected = selection == filter,
                    onClick = { onSelect(filter) },
                    modifier = Modifier.testTag("gallery_quick_${filter.name.lowercase()}")
                )
            }
            Box {
                var menuOpen by remember { mutableStateOf(false) }
                val moreSelected = selection !in mainGalleryTabs
                GalleryEditorialTab(
                    label = if (moreSelected) selection.displayLabel() else stringResource(R.string.gallery_more_views),
                    selected = moreSelected,
                    dropdown = true,
                    onClick = { menuOpen = true },
                    modifier = Modifier.testTag("gallery_more_views_button")
                )
                GalleryDecoMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    GallerySmartFilter.entries.filterNot { it in mainGalleryTabs }.forEach { filter ->
                        DropdownMenuItem(
                            text = { Text(filter.displayLabel(), style = DecoType.Action, color = DecoInkOnGround) },
                            trailingIcon = if (filter == selection) {
                                { DecoIcon(DecoIconKind.CHECK, DecoGold) }
                            } else null,
                            onClick = {
                                menuOpen = false
                                onSelect(filter)
                            },
                            modifier = Modifier.testTag("gallery_quick_${filter.name.lowercase()}")
                        )
                    }
                }
            }
        }
        densityControl()
    }
}

@Composable
private fun GalleryEditorialTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dropdown: Boolean = false
) {
    val tint = if (selected) DecoGold else DecoInkOnGround.copy(alpha = 0.82f)
    Box(
        modifier.widthIn(min = 48.dp).heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(vertical = 8.dp)) {
            Text(label, style = DecoType.Action, color = tint)
            if (dropdown) DecoIcon(DecoIconKind.CHEVRON_DOWN, tint, iconSize = 12.dp)
        }
        if (selected) Box(Modifier.align(Alignment.BottomCenter).width(24.dp).height(2.dp).background(DecoGold))
    }
}

@Composable
internal fun GalleryResumeLine(session: ActiveCleanerSession, onClick: () -> Unit) {
    Surface(
        onClick = onClick, color = Color.Transparent, shape = RoundedCornerShape(3.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("continue_cleanup_entry")
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 4.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.gallery_resume_session, session.title),
                    style = DecoType.Action, color = DecoInkOnGround,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(stringResource(R.string.gallery_resume_remaining, session.remainingCount),
                style = DecoType.Meta, color = DecoGold)
            DecoIcon(DecoIconKind.CHEVRON_RIGHT, DecoGold, iconSize = 14.dp)
        }
    }
}


@Composable
internal fun GalleryDecoMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val mat = DecoMat
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(surfaceContainer = mat, surface = mat),
        shapes = MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(3.dp))
    ) {
        DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest, content = content)
    }
}
