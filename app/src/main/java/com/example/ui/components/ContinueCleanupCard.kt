package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.ActiveCleanerSession
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoMat

@Composable
fun ContinueCleanupCard(
    session: ActiveCleanerSession,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onCollapse: (() -> Unit)? = null
) {
    val collapseThresholdPx = with(LocalDensity.current) { 24.dp.toPx() }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(3.dp),
        color = DecoMat.copy(alpha = 0.86f),
        border = BorderStroke(1.dp, DecoGold.copy(alpha = 0.52f)),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(
                if (onCollapse != null) {
                    Modifier.pointerInput(onCollapse, collapseThresholdPx) {
                        var totalDy = 0f
                        detectVerticalDragGestures(
                            onDragStart = { totalDy = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                totalDy += dragAmount
                            },
                            onDragEnd = {
                                if (totalDy < -collapseThresholdPx) onCollapse()
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
            .semantics { role = Role.Button }
            .testTag("continue_cleanup_entry")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.cleanup_resume_title, session.title),
                style = DecoType.Control,
                color = DecoInkOnGround,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.cleanup_resume_remaining, session.remainingCount),
                style = DecoType.Meta,
                color = DecoGold,
                maxLines = 1,
                modifier = Modifier.padding(start = 10.dp)
            )
        }
    }
}
