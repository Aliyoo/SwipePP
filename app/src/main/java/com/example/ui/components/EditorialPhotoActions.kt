package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.DecoGold
import com.example.ui.theme.DecoInkOnGround
import com.example.ui.theme.DecoType
import com.example.ui.theme.DecoVermInk

/** All intentional reading-mode actions live in one drawer, separate from paging and zoom. */
@Composable
internal fun EditorialPhotoActions(
    isFavorite: Boolean,
    onDismiss: () -> Unit,
    onDetails: () -> Unit,
    onFavorite: (() -> Unit)?,
    onKeep: (() -> Unit)?,
    onShare: (() -> Unit)?,
    onSecure: (() -> Unit)?,
    onTrash: (() -> Unit)?
) {
    DecoBottomDrawer(onDismiss, Modifier.testTag("lightbox_reader_actions_drawer")) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            DecoSheetHeading(stringResource(R.string.lightbox_reader_actions_title), DecoInkOnGround, onDismiss)
            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                EditorialAction(DecoIconKind.INFO, stringResource(R.string.lightbox_exif_sheet_title),
                    "lightbox_exif_button", onDetails)
                onFavorite?.let {
                    EditorialAction(DecoIconKind.FAVORITE,
                        stringResource(if (isFavorite) R.string.lightbox_reader_remove_treasure else R.string.action_favorite),
                        "lightbox_favorite_button", it, selected = isFavorite)
                }
                onKeep?.let {
                    EditorialAction(DecoIconKind.CHECK, stringResource(R.string.action_keep),
                        "lightbox_keep_button", it)
                }
                onShare?.let {
                    EditorialAction(DecoIconKind.SHARE, stringResource(R.string.lightbox_action_share_original),
                        "lightbox_share_button", it)
                }
                onSecure?.let {
                    EditorialAction(DecoIconKind.LOCK, stringResource(R.string.private_album_secure_action_cd),
                        "lightbox_private_secure_button", it)
                }
                onTrash?.let {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = DecoGold.copy(alpha = 0.28f))
                    EditorialAction(DecoIconKind.DELETE, stringResource(R.string.action_trash),
                        "lightbox_trash_button", it, danger = true)
                }
            }
        }
    }
}

@Composable
private fun EditorialAction(
    icon: DecoIconKind,
    label: String,
    tag: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    danger: Boolean = false
) {
    val ink = if (danger) DecoVermInk else DecoInkOnGround
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag),
        shape = RoundedCornerShape(3.dp),
        color = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = ink
    ) {
        Row(
            Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DecoIcon(icon, if (selected) DecoGold else ink, selected = selected, iconSize = 20.dp)
            Text(label, style = DecoType.Control, modifier = Modifier.weight(1f))
        }
    }
}
