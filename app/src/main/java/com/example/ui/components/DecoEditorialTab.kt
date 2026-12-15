package com.example.ui.components

import com.example.ui.theme.MotionTokens
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoDataFontFamily

/** The Bookshelf's editorial media tab, also used by the horizontally scrolling Gallery. */
@Composable
internal fun DecoEditorialTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: String? = null
) {
    val gold = DecoGold
    val ink = DecoInkOnGround
    val labelColor by animateColorAsState(if (selected) ink else ink.copy(alpha = 0.52f),
        tween(MotionTokens.FADE_IN_MS), label = "editorial_tab_color")
    val indicatorAlpha by animateFloatAsState(if (selected) 1f else 0f, tween(MotionTokens.FADE_IN_MS),
        label = "editorial_tab_indicator")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
        modifier = modifier.heightIn(min = 48.dp)
            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(top = 4.dp, bottom = 9.dp)
        ) {
            Text(label, style = DecoType.Navigation, color = labelColor)
            if (count != null) Text(
                count, fontFamily = DecoDataFontFamily, fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) gold else ink.copy(alpha = 0.45f)
            )
        }
        Box(Modifier.width(28.dp).height(2.dp).graphicsLayer { alpha = indicatorAlpha }
            .background(Brush.horizontalGradient(listOf(gold, gold.copy(alpha = 0.35f)))))
    }
}

@Composable
internal fun DecoEditorialTabDivider() {
    HorizontalDivider(thickness = 0.75.dp, color = DecoGold.copy(alpha = 0.30f))
}
