package com.example.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.data.CleanupSessionState
import kotlinx.coroutines.delay

internal const val CLEANUP_RESUME_PREVIEW_MILLIS = 5_000L

internal fun ActiveCleanerSession?.resumableCleanup(): ActiveCleanerSession? =
    this?.takeIf { it.entity.state == CleanupSessionState.ACTIVE.name && it.remainingCount > 0 }

// Merely opening the cleaner or skipping an inaccessible card does not count as organizing.
internal fun ActiveCleanerSession?.cleanupPausedAfter(
    sessionId: String,
    openedAtMillis: Long
): ActiveCleanerSession? = resumableCleanup()?.takeIf { session ->
    session.sessionId == sessionId && session.cards.any { card ->
        card.processed && card.decisionRecorded &&
            (card.processedAtMillis?.let { it >= openedAtMillis } == true)
    }
}

@Composable
internal fun rememberCleanupResumeExpanded(sessionId: String?, homeVisible: Boolean): Boolean {
    var previewSessionId by rememberSaveable { mutableStateOf<String?>(null) }
    var compactSessionId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(sessionId, homeVisible) {
        if (homeVisible && sessionId != null) previewSessionId = sessionId
    }
    // Stay on the same timer across tab changes; returning won't expand the same session again.
    LaunchedEffect(sessionId, previewSessionId, compactSessionId) {
        if (sessionId != null && sessionId == previewSessionId && sessionId != compactSessionId) {
            delay(CLEANUP_RESUME_PREVIEW_MILLIS)
            compactSessionId = sessionId
        }
    }
    return sessionId != null && sessionId != compactSessionId
}
