package com.example.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DecoMat

/** Standard sheet chrome: paper, a top handle and normal downward dismissal. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DecoBottomDrawer(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
        containerColor = DecoMat,
        dragHandle = { Box(Modifier.testTag("deco_drawer_drag_handle")) { DecoSheetDragHandle() } },
        modifier = modifier.modalSheetTopClearance(),
        content = content
    )
}
