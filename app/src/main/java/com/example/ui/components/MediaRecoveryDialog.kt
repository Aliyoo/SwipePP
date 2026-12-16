package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MediaOperationJournalEntity
import com.example.data.CompressionRecoveryOutcome
import com.example.R

@Composable
fun MediaRecoveryDialog(
    operations: List<MediaOperationJournalEntity>,
    onAcknowledge: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var error by remember { mutableStateOf<String?>(null) }
    fun openMedia(rawUri: String?) {
        val uri = rawUri?.let(Uri::parse)
        if (uri == null || uri.scheme != "content" || uri.authority != "media") {
            error = context.getString(R.string.media_recovery_path_unavailable)
            return
        }
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "image/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
            error = null
        } catch (e: Exception) {
            error = context.getString(R.string.media_recovery_open_failed)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.media_recovery_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.recovery_compression_detail))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (operations.isEmpty()) Text(stringResource(R.string.media_recovery_none))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(operations, key = { it.operationId }) { entry ->
                        val copyRemoved = entry.lastError == CompressionRecoveryOutcome.REMOVED.name
                        val recoveryLabel = when (entry.lastError) {
                            CompressionRecoveryOutcome.REMOVED.name -> R.string.recovery_copy_removed
                            CompressionRecoveryOutcome.MISSING.name -> R.string.recovery_copy_missing
                            CompressionRecoveryOutcome.INDEXED.name -> R.string.recovery_copy_indexed
                            CompressionRecoveryOutcome.CHECK_FAILED.name -> R.string.recovery_copy_check_failed
                            else -> R.string.recovery_copy_unverified
                        }
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(entry.targetDisplayName, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(recoveryLabel),
                                style = MaterialTheme.typography.bodySmall)
                            Row {
                                TextButton(onClick = { openMedia(entry.sourceContentUri) }) { Text(stringResource(R.string.media_recovery_original)) }
                                if (!copyRemoved && entry.targetContentUri != null) {
                                    TextButton(onClick = { openMedia(entry.targetContentUri) }) { Text(stringResource(R.string.media_recovery_copy)) }
                                }
                            }
                            TextButton(
                                onClick = { onAcknowledge(entry.operationId) },
                                modifier = Modifier.testTag("recovery_acknowledge")
                            ) { Text(stringResource(R.string.recovery_close_record)) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cd_back)) } }
    )
}
