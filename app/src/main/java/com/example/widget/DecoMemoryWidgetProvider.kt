package com.example.widget

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.CleanupStatsEntity
import com.example.data.FlipYearDatabase
import com.example.data.PhotoItemEntity
import com.example.data.localEpochDayAtMillis
import com.example.data.visibleCleanupStreak
import com.example.ui.CalendarDay
import com.example.ui.TodayCurator
import com.example.ui.TodayEditionKind
import com.example.ui.TodayHistory
import com.example.ui.DateRangeFilter
import com.example.ui.MemoryReviewExclusions
import com.example.ui.components.formatStorageSize
import com.example.ui.screens.today.todayNearTitle
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.DarkGround
import com.example.ui.theme.darkPaletteFor
import androidx.compose.ui.graphics.toArgb
import android.content.res.ColorStateList
import android.os.Build
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DecoMemoryWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshAsync(context, appWidgetIds, advanceWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        refreshAsync(context, intArrayOf(appWidgetId), advanceWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val editor = context.applicationContext
            .getSharedPreferences(WIDGET_STATE_PREFS, Context.MODE_PRIVATE)
            .edit()
        for (id in appWidgetIds) {
            editor.remove(keyIndex(id)).remove(keyDate(id))
        }
        editor.apply()
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REFRESH,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, DecoMemoryWidgetProvider::class.java))
                refreshAsync(context, ids, advanceWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID)
            }
            ACTION_NEXT_PHOTO -> {
                val widgetId = intent.getIntExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID
                )
                if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    refreshAsync(context, intArrayOf(widgetId), advanceWidgetId = widgetId)
                } else {
                    val manager = AppWidgetManager.getInstance(context)
                    val ids = manager.getAppWidgetIds(ComponentName(context, DecoMemoryWidgetProvider::class.java))
                    refreshAsync(context, ids, advanceWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID)
                }
            }
            else -> super.onReceive(context, intent)
        }
    }

    private fun refreshAsync(context: Context, appWidgetIds: IntArray, advanceWidgetId: Int) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                refreshMutex.withLock {
                    updateWidgets(appContext, appWidgetIds, advanceWidgetId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun updateWidgets(context: Context, appWidgetIds: IntArray, advanceWidgetId: Int) {
        val state = runCatching { loadWidgetState(context) }.getOrNull()
        val manager = AppWidgetManager.getInstance(context)
        val widgetPrefs = context.getSharedPreferences(WIDGET_STATE_PREFS, Context.MODE_PRIVATE)
        val bitmapCache = HashMap<Pair<Long, WidgetSizeTier>, Bitmap?>()

        for (widgetId in appWidgetIds) {
            val options = runCatching { manager.getAppWidgetOptions(widgetId) }.getOrNull()
            val (widthDp, heightDp) = resolveWidgetDimensionsDp(context, options)
            val tier = WidgetCurator.resolveSizeTier(widthDp, heightDp)

            val candidateCount = state?.candidates?.size ?: 0
            val todayKey = state?.todayDateKey ?: 0
            val savedIndex = widgetPrefs.getInt(keyIndex(widgetId), 0)
            val savedDate = widgetPrefs.getInt(keyDate(widgetId), -1)
            val advance = widgetId == advanceWidgetId
            val activeIndex = WidgetCurator.resolveCycledIndex(
                savedIndex = savedIndex,
                savedDateKey = savedDate,
                todayDateKey = todayKey,
                candidateCount = candidateCount,
                advance = advance
            )
            if (advance || savedDate != todayKey) {
                widgetPrefs.edit()
                    .putInt(keyIndex(widgetId), activeIndex)
                    .putInt(keyDate(widgetId), todayKey)
                    .apply()
            }

            val selectedPhoto = state?.candidates?.getOrNull(activeIndex)
            val artwork = selectedPhoto?.let { photo ->
                bitmapCache.getOrPut(photo.id to tier) {
                    WidgetArtworkDecoder.decodeCropped(
                        context = context,
                        photo = photo,
                        targetWidthPx = tier.artworkWidthPx,
                        targetHeightPx = tier.artworkHeightPx
                    )
                }
            }

            val views = buildRemoteViews(
                context = context,
                widgetId = widgetId,
                tier = tier,
                state = state,
                selectedPhoto = selectedPhoto,
                selectedIndex = activeIndex,
                artwork = artwork
            )
            manager.updateAppWidget(widgetId, views)
        }
    }

    private suspend fun loadWidgetState(context: Context): WidgetState {
        val dao = FlipYearDatabase.getInstance(context).flipYearDao()
        val now = Calendar.getInstance()
        val currentYear = now.get(Calendar.YEAR)
        val month = now.get(Calendar.MONTH) + 1
        val day = now.get(Calendar.DAY_OF_MONTH)
        val todayDateKey = DateRangeFilter.encodeDateKey(currentYear, month, day)
        val today = CalendarDay(currentYear, month, day)
        val todayEpochDay = today.epochDay()

        val exclusions = readMemoryReviewExclusions(context)
        val nearSeen = TodayHistory.from(
            dao.getTodayImpressionsSince(todayEpochDay - 7L),
            todayEpochDay,
            offerTidy = true
        ).nearSeen
        val months = listOf(if (month == 1) 12 else month - 1, month, if (month == 12) 1 else month + 1)
        val edition = TodayCurator.curate(
            dao.getTodayNearWidgetPool(
                currentYear = currentYear,
                months = months,
                includeCurrentYearJan = month == 12 && day >= 29
            ),
            today,
            exclusions,
            nearSeen
        )
        val nearEdition = edition?.takeIf {
            it.kind == TodayEditionKind.NEAR_DAYS || it.kind == TodayEditionKind.SAME_MONTH
        }
        val memoryPicks = nearEdition?.picks.orEmpty()
        val candidates = WidgetCurator.todayNearMemoryCandidates(edition)
            ?: WidgetCurator.curateCandidates(dao.getRecentWidgetCandidates(limit = 40), exclusions)

        val stats = dao.getCleanupStatsSync() ?: CleanupStatsEntity()
        val cleanupPrefs = context.getSharedPreferences(CLEANUP_PREFS, Context.MODE_PRIVATE)
        val lastActivityDay = cleanupPrefs.getLong(KEY_LAST_CLEANUP_ACTIVITY_DAY, Long.MIN_VALUE)
            .takeIf { it != Long.MIN_VALUE }

        val themePrefs = context.getSharedPreferences(THEME_PREFS, Context.MODE_PRIVATE)
        val themeMode = AppThemeMode.fromStorageKey(
            themePrefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.storageKey)
        )
        val darkGround = DarkGround.fromStorageKey(themePrefs.getString(KEY_DARK_GROUND, null))
        val cornerStyle = com.example.ui.theme.WidgetCornerStyle.fromStorageKey(
            themePrefs.getString(KEY_WIDGET_CORNER_STYLE, com.example.ui.theme.WidgetCornerStyle.SYSTEM.storageKey)
        )
        val showCleanupStreak = themePrefs.getBoolean(KEY_SHOW_CLEANUP_STREAK, true)
        val isSystemNight = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        return WidgetState(
            currentYear = currentYear,
            month = month,
            day = day,
            todayDateKey = todayDateKey,
            candidates = candidates,
            isMemoryMode = nearEdition != null,
            memoryTotalCount = nearEdition?.totalCount ?: 0,
            kind = nearEdition?.kind,
            pickYears = memoryPicks.map { it.year },
            defaultOffsets = memoryPicks.map { it.defaultOffset },
            freedBytes = stats.totalPurgedBytes,
            cleanupStreakDays = visibleCleanupStreak(
                storedStreak = stats.cleanedStreakDays,
                lastActivityEpochDay = lastActivityDay,
                todayEpochDay = localEpochDayAtMillis(System.currentTimeMillis())
            ),
            showCleanupStreak = showCleanupStreak,
            palette = WidgetCurator.resolvePalette(themeMode, isSystemNight, cornerStyle),
            darkGround = darkGround
        )
    }

    private fun buildRemoteViews(
        context: Context,
        widgetId: Int,
        tier: WidgetSizeTier,
        state: WidgetState?,
        selectedPhoto: PhotoItemEntity?,
        selectedIndex: Int,
        artwork: Bitmap?
    ): RemoteViews {
        val layoutRes = when (tier) {
            WidgetSizeTier.SQUARE_POSTER -> R.layout.widget_deco_memory_square
            WidgetSizeTier.COMPACT_STRIP -> R.layout.widget_deco_memory_compact
            WidgetSizeTier.EDITORIAL_WIDE -> R.layout.widget_deco_memory
            WidgetSizeTier.EDITORIAL_POSTER -> R.layout.widget_deco_memory_poster
        }
        val views = RemoteViews(context.packageName, layoutRes)
        val palette = state?.palette ?: WidgetCurator.resolvePalette(AppThemeMode.SYSTEM, false)
        val isMemoryMode = state?.isMemoryMode == true && state.memoryTotalCount > 0
        val candidateCount = state?.candidates?.size ?: 0
        val dateStamp = if (isMemoryMode && selectedPhoto != null) {
            String.format(Locale.US, "%02d.%02d", selectedPhoto.month, selectedPhoto.day)
        } else if (state != null) {
            String.format(Locale.US, "%02d.%02d", state.month, state.day)
        } else {
            context.getString(R.string.widget_preview_date)
        }

        val memoryTitle = if (isMemoryMode && selectedPhoto != null && state?.kind != null) {
            todayNearTitle(
                context.resources,
                state.kind,
                state.pickYears.getOrNull(selectedIndex) ?: selectedPhoto.year,
                state.defaultOffsets.getOrNull(selectedIndex) ?: 0,
                CalendarDay(state.currentYear, state.month, state.day),
                selectedPhoto
            )
        } else {
            null
        }
        val title = memoryTitle ?: context.getString(
            if (isMemoryMode) R.string.widget_memory_title else R.string.widget_today_title
        )
        val place = selectedPhoto?.locationName?.trim()?.takeIf { it.isNotEmpty() }
        val isSameMonthMode = isMemoryMode && state?.kind == TodayEditionKind.SAME_MONTH
        val headline = when {
            isMemoryMode && tier == WidgetSizeTier.SQUARE_POSTER -> {
                if (place != null) {
                    context.getString(R.string.widget_memory_place_headline, place, state!!.memoryTotalCount)
                } else if (isSameMonthMode) {
                    context.getString(R.string.widget_memory_month_compact_count, state!!.memoryTotalCount)
                } else {
                    context.getString(R.string.widget_memory_compact_count, state!!.memoryTotalCount)
                }
            }
            isSameMonthMode -> context.getString(R.string.widget_memory_month_line, state!!.memoryTotalCount)
            isMemoryMode -> context.getString(R.string.widget_memory_line, state!!.memoryTotalCount)
            selectedPhoto != null -> context.getString(R.string.widget_fallback_line)
            else -> context.getString(R.string.widget_empty_line)
        }

        val freed = formatStorageSize(state?.freedBytes ?: 0L)
        val streak = state?.cleanupStreakDays ?: 0
        val showStreak = state?.showCleanupStreak ?: true
        val statsLine = when {
            tier == WidgetSizeTier.SQUARE_POSTER -> context.getString(R.string.widget_stats_line_freed_only, freed)
            showStreak && streak > 0 -> context.getString(R.string.widget_stats_line, freed, streak)
            !showStreak -> context.getString(R.string.widget_stats_line_freed_only, freed)
            else -> context.getString(R.string.widget_stats_line_no_streak, freed)
        }

        val yearBadge = buildYearBadge(
            context = context,
            photo = selectedPhoto,
            currentYear = state?.currentYear ?: Calendar.getInstance().get(Calendar.YEAR),
            includePlace = tier == WidgetSizeTier.EDITORIAL_POSTER
        )

        // Artwork & visibility
        if (artwork != null) {
            views.setImageViewBitmap(R.id.widget_artwork, artwork)
        } else {
            views.setImageViewResource(R.id.widget_artwork, palette.innerImageClipRes)
        }

        // Tinting RemoteViews backgrounds needs API 31; older launchers keep the ink-green drawable.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && palette.isDark && state != null) {
            val ground = darkPaletteFor(state.darkGround).decoGround.toArgb()
            views.setColorStateList(android.R.id.background, "setBackgroundTintList", ColorStateList.valueOf(ground))
        }

        // Theme styling and tier-specific bindings
        when (tier) {
            WidgetSizeTier.SQUARE_POSTER -> {
                views.setInt(android.R.id.background, "setBackgroundResource", palette.squareBackgroundRes)
                views.setTextViewText(
                    R.id.widget_title,
                    context.getString(R.string.widget_title_with_date, title, dateStamp)
                )
                views.setTextViewText(R.id.widget_memory_line, headline)
                views.setTextViewText(R.id.widget_stats_line, statsLine)
                bindYearBadge(views, yearBadge)
                views.setInt(R.id.widget_next_icon, "setColorFilter", Color.parseColor("#F8F1E3"))
            }
            WidgetSizeTier.COMPACT_STRIP -> {
                views.setInt(android.R.id.background, "setBackgroundResource", palette.rootBackgroundRes)
                views.setInt(R.id.widget_photo_area, "setBackgroundResource", palette.innerImageClipRes)
                views.setTextViewText(R.id.widget_title, title)
                views.setTextColor(R.id.widget_title, palette.kickerColor)
                views.setTextViewText(R.id.widget_date_stamp, dateStamp)
                views.setTextColor(R.id.widget_date_stamp, palette.accentGold)
                views.setTextViewText(R.id.widget_memory_line, headline)
                views.setTextColor(R.id.widget_memory_line, palette.primaryInk)
                views.setTextViewText(R.id.widget_stats_line, statsLine)
                views.setTextColor(R.id.widget_stats_line, palette.secondaryInk)
                views.setInt(R.id.widget_next_pill, "setBackgroundResource", palette.nextPillBackgroundRes)
                views.setInt(R.id.widget_next_icon, "setColorFilter", palette.nextIconTint)
            }
            WidgetSizeTier.EDITORIAL_WIDE -> {
                views.setInt(android.R.id.background, "setBackgroundResource", palette.rootBackgroundRes)
                views.setInt(R.id.widget_photo_area, "setBackgroundResource", palette.innerImageClipRes)
                views.setTextViewText(R.id.widget_title, title)
                views.setTextColor(R.id.widget_title, palette.kickerColor)
                views.setTextViewText(R.id.widget_date_stamp, dateStamp)
                views.setTextColor(R.id.widget_date_stamp, palette.accentGold)
                views.setTextViewText(R.id.widget_memory_line, headline)
                views.setTextColor(R.id.widget_memory_line, palette.primaryInk)
                views.setInt(R.id.widget_divider, "setBackgroundColor", palette.dividerColor)
                views.setTextViewText(R.id.widget_stats_line, statsLine)
                views.setTextColor(R.id.widget_stats_line, palette.secondaryInk)

                val metaText = when {
                    place != null && candidateCount > 1 -> context.getString(
                        R.string.widget_meta_place_index,
                        place,
                        selectedIndex + 1,
                        candidateCount
                    )
                    place != null -> place
                    candidateCount > 1 -> context.getString(
                        R.string.widget_meta_index_only,
                        selectedIndex + 1,
                        candidateCount
                    )
                    else -> ""
                }
                if (metaText.isNotEmpty()) {
                    views.setViewVisibility(R.id.widget_meta_line, View.VISIBLE)
                    views.setTextViewText(R.id.widget_meta_line, metaText)
                    views.setTextColor(R.id.widget_meta_line, palette.secondaryInk)
                } else {
                    views.setViewVisibility(R.id.widget_meta_line, View.GONE)
                }

                views.setTextViewText(
                    R.id.widget_action_line,
                    context.getString(
                        if (isMemoryMode) R.string.widget_action_review_today else R.string.widget_action_continue
                    )
                )
                views.setInt(R.id.widget_action_line, "setBackgroundResource", palette.actionPillBackgroundRes)
                views.setTextColor(R.id.widget_action_line, palette.actionInk)
                bindYearBadge(views, yearBadge)
                views.setInt(R.id.widget_next_icon, "setColorFilter", Color.parseColor("#F8F1E3"))
            }
            WidgetSizeTier.EDITORIAL_POSTER -> {
                views.setInt(android.R.id.background, "setBackgroundResource", palette.rootBackgroundRes)
                views.setInt(R.id.widget_photo_area, "setBackgroundResource", palette.innerImageClipRes)
                views.setTextViewText(R.id.widget_title, title)
                views.setTextColor(R.id.widget_title, palette.kickerColor)
                views.setTextViewText(R.id.widget_date_stamp, dateStamp)
                views.setTextColor(R.id.widget_date_stamp, palette.accentGold)
                views.setTextViewText(R.id.widget_memory_line, headline)
                views.setTextColor(R.id.widget_memory_line, palette.primaryInk)
                views.setTextViewText(R.id.widget_stats_line, statsLine)
                views.setTextColor(R.id.widget_stats_line, palette.secondaryInk)
                views.setTextViewText(
                    R.id.widget_action_line,
                    context.getString(
                        if (isMemoryMode) R.string.widget_action_review_today else R.string.widget_action_continue
                    )
                )
                views.setInt(R.id.widget_action_line, "setBackgroundResource", palette.actionPillBackgroundRes)
                views.setTextColor(R.id.widget_action_line, palette.actionInk)
                bindYearBadge(views, yearBadge)
                if (candidateCount > 1) {
                    views.setViewVisibility(R.id.widget_counter_badge, View.VISIBLE)
                    views.setTextViewText(
                        R.id.widget_counter_badge,
                        context.getString(R.string.widget_counter_badge, selectedIndex + 1, candidateCount)
                    )
                } else {
                    views.setViewVisibility(R.id.widget_counter_badge, View.GONE)
                }
                views.setInt(R.id.widget_next_icon, "setColorFilter", Color.parseColor("#F8F1E3"))
            }
        }

        // Next-photo cycle button (shown only when 2+ curated photos are available)
        if (candidateCount > 1) {
            views.setViewVisibility(R.id.widget_next_button, View.VISIBLE)
            views.setOnClickPendingIntent(R.id.widget_next_button, nextPhotoPendingIntent(context, widgetId))
        } else {
            views.setViewVisibility(R.id.widget_next_button, View.GONE)
        }

        // Deep-link click targets
        val primaryDestination = if (isMemoryMode) DESTINATION_ON_THIS_DAY else DESTINATION_CONTINUE_CLEANUP
        val primaryIntent = launchAppIntent(
            context = context,
            destination = primaryDestination,
            requestCode = 100 + widgetId,
            focusPhotoId = if (isMemoryMode) selectedPhoto?.id else null,
            dateKey = if (isMemoryMode) state?.todayDateKey else null
        )
        val cleanupIntent = launchAppIntent(
            context = context,
            destination = DESTINATION_CONTINUE_CLEANUP,
            requestCode = 200 + widgetId
        )

        views.setOnClickPendingIntent(android.R.id.background, primaryIntent)
        when (tier) {
            WidgetSizeTier.EDITORIAL_WIDE -> {
                views.setOnClickPendingIntent(R.id.widget_photo_area, primaryIntent)
                views.setOnClickPendingIntent(R.id.widget_memory_area, primaryIntent)
                views.setOnClickPendingIntent(
                    R.id.widget_footer_area,
                    if (isMemoryMode) primaryIntent else cleanupIntent
                )
                views.setOnClickPendingIntent(R.id.widget_stats_line, cleanupIntent)
            }
            WidgetSizeTier.EDITORIAL_POSTER -> {
                views.setOnClickPendingIntent(R.id.widget_photo_area, primaryIntent)
                views.setOnClickPendingIntent(R.id.widget_action_line, primaryIntent)
                views.setOnClickPendingIntent(R.id.widget_stats_line, cleanupIntent)
            }
            WidgetSizeTier.COMPACT_STRIP -> {
                views.setOnClickPendingIntent(R.id.widget_photo_area, primaryIntent)
                views.setOnClickPendingIntent(R.id.widget_memory_area, primaryIntent)
            }
            WidgetSizeTier.SQUARE_POSTER -> {
                // Entire poster opens On This Day / continue cleanup (except top-right next button)
            }
        }

        return views
    }

    private fun bindYearBadge(views: RemoteViews, badgeText: String?) {
        if (!badgeText.isNullOrBlank()) {
            views.setViewVisibility(R.id.widget_year_badge, View.VISIBLE)
            views.setTextViewText(R.id.widget_year_badge, badgeText)
        } else {
            views.setViewVisibility(R.id.widget_year_badge, View.GONE)
        }
    }

    private fun buildYearBadge(
        context: Context,
        photo: PhotoItemEntity?,
        currentYear: Int,
        includePlace: Boolean
    ): String? {
        if (photo == null || photo.year <= 0) return null
        val yearsAgo = currentYear - photo.year
        val place = if (includePlace) photo.locationName?.trim()?.takeIf { it.isNotEmpty() } else null
        return when {
            yearsAgo > 0 && place != null -> context.getString(
                R.string.widget_year_ago_place_badge,
                photo.year,
                yearsAgo,
                place
            )
            yearsAgo > 0 -> context.getString(R.string.widget_year_ago_badge, photo.year, yearsAgo)
            place != null -> context.getString(R.string.widget_year_place_badge, photo.year, place)
            else -> context.getString(R.string.widget_year_badge, photo.year)
        }
    }

    private fun resolveWidgetDimensionsDp(context: Context, options: Bundle?): Pair<Int, Int> {
        if (options == null) return 0 to 0
        val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val preferredWidth = if (isLandscape) {
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
        } else {
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        }
        val preferredHeight = if (isLandscape) {
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        } else {
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        }
        val fallbackW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val fallbackH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        return (if (preferredWidth > 0) preferredWidth else fallbackW) to
            (if (preferredHeight > 0) preferredHeight else fallbackH)
    }

    private fun readMemoryReviewExclusions(context: Context): MemoryReviewExclusions {
        val prefs = context.getSharedPreferences(MEMORY_REVIEW_PREFS, Context.MODE_PRIVATE)
        return MemoryReviewExclusions(
            blockedStartDateKey = prefs.getInt(KEY_BLOCK_START, -1).takeIf { it > 0 },
            blockedEndDateKey = prefs.getInt(KEY_BLOCK_END, -1).takeIf { it > 0 },
            excludeVideos = prefs.getBoolean(KEY_EXCLUDE_VIDEOS, false),
            excludeScreenshots = prefs.getBoolean(KEY_EXCLUDE_SCREENSHOTS, false),
            excludeDocuments = prefs.getBoolean(KEY_EXCLUDE_DOCUMENTS, false)
        )
    }

    private fun nextPhotoPendingIntent(context: Context, appWidgetId: Int): PendingIntent {
        val intent = Intent(context, DecoMemoryWidgetProvider::class.java).apply {
            action = ACTION_NEXT_PHOTO
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        }
        return PendingIntent.getBroadcast(
            context,
            3_000 + appWidgetId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    // Explicit launcher intent; suppression also avoids a lint FIR crash in this detector.
    @SuppressLint("UnsafeIntentLaunch")
    private fun launchAppIntent(
        context: Context,
        destination: String,
        requestCode: Int,
        focusPhotoId: Long? = null,
        dateKey: Int? = null
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = "com.example.widget.OPEN_$destination"
            putExtra(EXTRA_WIDGET_DESTINATION, destination)
            if (focusPhotoId != null && focusPhotoId > 0L) {
                putExtra(EXTRA_WIDGET_PHOTO_ID, focusPhotoId)
            }
            if (dateKey != null && dateKey > 0) {
                putExtra(EXTRA_WIDGET_DATE_KEY, dateKey)
            }
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun keyIndex(widgetId: Int) = "cycle_index_$widgetId"
    private fun keyDate(widgetId: Int) = "cycle_date_$widgetId"

    private data class WidgetState(
        val currentYear: Int,
        val month: Int,
        val day: Int,
        val todayDateKey: Int,
        val candidates: List<PhotoItemEntity>,
        val isMemoryMode: Boolean,
        val memoryTotalCount: Int,
        val kind: TodayEditionKind?,
        val pickYears: List<Int>,
        val defaultOffsets: List<Int>,
        val freedBytes: Long,
        val cleanupStreakDays: Int,
        val showCleanupStreak: Boolean,
        val palette: WidgetThemePalette,
        val darkGround: DarkGround
    )

    companion object {
        private const val ACTION_REFRESH = "com.example.widget.action.REFRESH_DECO_MEMORY"
        private const val ACTION_NEXT_PHOTO = "com.example.widget.action.NEXT_DECO_MEMORY"
        const val EXTRA_WIDGET_DESTINATION = "com.example.widget.extra.DESTINATION"
        const val EXTRA_WIDGET_PHOTO_ID = "com.example.widget.extra.PHOTO_ID"
        const val EXTRA_WIDGET_DATE_KEY = "com.example.widget.extra.DATE_KEY"
        const val DESTINATION_ON_THIS_DAY = "on_this_day"
        const val DESTINATION_CONTINUE_CLEANUP = "continue_cleanup"

        private const val CLEANUP_PREFS = "flipyear_cleanup_progress"
        private const val KEY_LAST_CLEANUP_ACTIVITY_DAY = "cleanup_streak_last_activity_epoch_day"
        private const val THEME_PREFS = "flipyear_theme_prefs"
        private const val KEY_THEME_MODE = "app_theme_mode"
        private const val KEY_DARK_GROUND = "dark_ground"
        private const val KEY_WIDGET_CORNER_STYLE = "widget_corner_style"
        private const val KEY_SHOW_CLEANUP_STREAK = "show_cleanup_streak"
        private const val MEMORY_REVIEW_PREFS = "memory_review"
        private const val KEY_BLOCK_START = "block_start"
        private const val KEY_BLOCK_END = "block_end"
        private const val KEY_EXCLUDE_VIDEOS = "exclude_videos"
        private const val KEY_EXCLUDE_SCREENSHOTS = "exclude_screenshots"
        private const val KEY_EXCLUDE_DOCUMENTS = "exclude_documents"
        private const val WIDGET_STATE_PREFS = "flipyear_widget_state"
        private val refreshMutex = Mutex()

        fun requestRefresh(context: Context) {
            val intent = Intent(context, DecoMemoryWidgetProvider::class.java).setAction(ACTION_REFRESH)
            context.sendBroadcast(intent)
        }
    }
}
