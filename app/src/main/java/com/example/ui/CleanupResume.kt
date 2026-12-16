package com.example.ui

import android.os.SystemClock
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

internal fun cleanupPreviewDeadline(
    sessionId: String?,
    visibleOnHome: Boolean,
    previousSessionId: String?,
    previousDeadline: Long,
    now: Long
): Long = when {
    sessionId == null || !visibleOnHome -> previousDeadline
    sessionId == previousSessionId -> previousDeadline
    else -> now + CLEANUP_RESUME_PREVIEW_MILLIS
}

@Composable
internal fun rememberCleanupResumeExpanded(sessionId: String?, homeVisible: Boolean): Boolean {
    var previewSessionId by rememberSaveable { mutableStateOf<String?>(null) }
    var previewDeadline by rememberSaveable { mutableStateOf(0L) }
    var compactSessionId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(sessionId, homeVisible) {
        if (homeVisible && sessionId != null && sessionId != previewSessionId) {
            previewDeadline = cleanupPreviewDeadline(
                sessionId, homeVisible, previewSessionId, previewDeadline, SystemClock.elapsedRealtime()
            )
            previewSessionId = sessionId
        }
    }
    // Preserve the original deadline across navigation and configuration changes.
    LaunchedEffect(sessionId, previewSessionId, previewDeadline, compactSessionId) {
        if (sessionId != null && sessionId == previewSessionId && sessionId != compactSessionId) {
            delay((previewDeadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
            compactSessionId = sessionId
        }
    }
    return sessionId != null && sessionId != compactSessionId &&
        (sessionId != previewSessionId || SystemClock.elapsedRealtime() < previewDeadline)
}
