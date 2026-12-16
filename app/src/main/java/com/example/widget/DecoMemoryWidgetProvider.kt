package com.example.widget

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.CleanupStatsEntity
import com.example.data.FlipYearDatabase
import com.example.data.PhotoItemEntity
import com.example.data.localEpochDayAtMillis
import com.example.data.visibleCleanupStreak
import com.example.ui.components.formatStorageSize
import java.util.Calendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DecoMemoryWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshAsync(context, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH) {
            val manager = AppWidgetManager.getInstance(context)
            refreshAsync(context, manager.getAppWidgetIds(android.content.ComponentName(context, DecoMemoryWidgetProvider::class.java)))
        } else {
            super.onReceive(context, intent)
        }
    }

    private fun refreshAsync(context: Context, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                refreshMutex.withLock {
                    updateWidgets(appContext, appWidgetIds)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun updateWidgets(context: Context, appWidgetIds: IntArray) {
        val state = runCatching { loadWidgetState(context) }.getOrNull()
        val manager = AppWidgetManager.getInstance(context)
        val views = buildRemoteViews(context, state)
        for (widgetId in appWidgetIds) {
            manager.updateAppWidget(widgetId, views)
        }
    }

    private suspend fun loadWidgetState(context: Context): WidgetState {
        val dao = FlipYearDatabase.getInstance(context).flipYearDao()
        val now = Calendar.getInstance()
        val year = now.get(Calendar.YEAR)
        val month = now.get(Calendar.MONTH) + 1
        val day = now.get(Calendar.DAY_OF_MONTH)
        val memoryCount = dao.countOnThisDayPhotos(month, day, year)
        val memoryPhoto = dao.getOnThisDayWidgetPhoto(month, day, year)
        val photo = memoryPhoto ?: dao.getLatestWidgetPhoto()
        val stats = dao.getCleanupStatsSync() ?: CleanupStatsEntity()
        val prefs = context.getSharedPreferences(CLEANUP_PREFS, Context.MODE_PRIVATE)
        val lastActivityDay = prefs.getLong(KEY_LAST_CLEANUP_ACTIVITY_DAY, Long.MIN_VALUE)
            .takeIf { it != Long.MIN_VALUE }
        return WidgetState(
            photo = photo,
            isMemoryPhoto = memoryPhoto != null,
            memoryCount = memoryCount,
            freedBytes = stats.totalPurgedBytes,
            cleanupStreakDays = visibleCleanupStreak(
                storedStreak = stats.cleanedStreakDays,
                lastActivityEpochDay = lastActivityDay,
                todayEpochDay = localEpochDayAtMillis(System.currentTimeMillis())
            )
        )
    }

    private fun buildRemoteViews(context: Context, state: WidgetState?): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_deco_memory)
        val title: String
        val memoryLine: String
        if (state?.isMemoryPhoto == true && state.memoryCount > 0) {
            title = context.getString(R.string.widget_memory_title)
            memoryLine = context.getString(R.string.widget_memory_line, state.memoryCount)
        } else if (state?.photo != null) {
            title = context.getString(R.string.widget_today_title)
            memoryLine = context.getString(R.string.widget_fallback_line)
        } else {
            title = context.getString(R.string.widget_today_title)
            memoryLine = context.getString(R.string.widget_empty_line)
        }
        views.setTextViewText(R.id.widget_title, title)
        views.setTextViewText(R.id.widget_memory_line, memoryLine)

        val freed = formatStorageSize(state?.freedBytes ?: 0L)
        val streak = state?.cleanupStreakDays ?: 0
        views.setTextViewText(
            R.id.widget_stats_line,
            if (streak > 0) context.getString(R.string.widget_stats_line, freed, streak)
            else context.getString(R.string.widget_stats_line_no_streak, freed)
        )
        views.setTextViewText(R.id.widget_action_line, context.getString(R.string.widget_action_line))

        val artwork = state?.photo?.let { photo ->
            WidgetArtworkDecoder.decode(context, photo, ARTWORK_DECODE_SIZE)?.let {
                WidgetArtworkDecoder.roundedSquare(it, ARTWORK_SIZE_PX)
            }
        }
        views.setImageViewBitmap(R.id.widget_artwork, artwork)
        views.setOnClickPendingIntent(R.id.widget_root, launchAppIntent(context))
        return views
    }

    // Explicit launcher intent; suppression also avoids a lint FIR crash in this detector.
    @SuppressLint("UnsafeIntentLaunch")
    private fun launchAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private data class WidgetState(
        val photo: PhotoItemEntity?,
        val isMemoryPhoto: Boolean,
        val memoryCount: Int,
        val freedBytes: Long,
        val cleanupStreakDays: Int
    )

    companion object {
        private const val ACTION_REFRESH = "com.example.widget.action.REFRESH_DECO_MEMORY"
        private const val CLEANUP_PREFS = "flipyear_cleanup_progress"
        private const val KEY_LAST_CLEANUP_ACTIVITY_DAY = "cleanup_streak_last_activity_epoch_day"
        private val refreshMutex = Mutex()
        private const val ARTWORK_DECODE_SIZE = 384
        private const val ARTWORK_SIZE_PX = 288

        fun requestRefresh(context: Context) {
            val intent = Intent(context, DecoMemoryWidgetProvider::class.java).setAction(ACTION_REFRESH)
            context.sendBroadcast(intent)
        }
    }
}
