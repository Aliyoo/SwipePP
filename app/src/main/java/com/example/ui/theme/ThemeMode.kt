package com.example.ui.theme

import android.content.Context
import com.example.data.LibraryPrivacyPreferences
import com.example.R
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemeMode(
    val storageKey: String,
    val label: String,
    val subtitle: String
) {
    SYSTEM(
        storageKey = "system",
        label = "跟随系统",
        subtitle = "自动同步设备深浅外观"
    ),
    LIGHT(
        storageKey = "light",
        label = "日光画廊",
        subtitle = "暖白石膏日光画廊质感"
    ),
    DARK(
        storageKey = "dark",
        label = "暗夜暗房",
        subtitle = "深邃曜石暗房沉浸观片"
    );

    companion object {
        fun fromStorageKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: SYSTEM
    }
}

/** Fixed dark grounds; deliberately no free-form colour picker. */
enum class DarkGround(
    val storageKey: String,
    @StringRes val labelRes: Int
) {
    INK_GREEN("ink_green", R.string.dark_ground_ink_green),
    MIRROR_BLACK("mirror_black", R.string.dark_ground_mirror_black),
    WARM_CHARCOAL("warm_charcoal", R.string.dark_ground_warm_charcoal),
    DEEP_INDIGO("deep_indigo", R.string.dark_ground_deep_indigo);

    companion object {
        fun fromStorageKey(key: String?): DarkGround =
            entries.firstOrNull { it.storageKey == key } ?: INK_GREEN
    }
}

enum class TimelineSortOrder(
    val storageKey: String,
    val label: String,
    val shortLabel: String,
    val previewSummary: String
) {
    NEWEST_FIRST(
        storageKey = "newest_first",
        label = "最新优先（倒序）",
        shortLabel = "最新优先",
        previewSummary = "2026 → 2025 · 11月 → 10月 · 新图在前"
    ),
    OLDEST_FIRST(
        storageKey = "oldest_first",
        label = "最早优先（正序）",
        shortLabel = "最早优先",
        previewSummary = "2022 → 2026 · 1月 → 2月 · 旧图在前"
    );

    companion object {
        fun fromStorageKey(key: String?): TimelineSortOrder =
            entries.firstOrNull { it.storageKey == key } ?: NEWEST_FIRST
    }
}

enum class DefaultStartTab(
    val storageKey: String,
    val route: String
) {
    TODAY(storageKey = "today", route = "today"),
    // The pre-Today "bookshelf" key resolves to TODAY, which replaced the yearbook as the home page.
    BOOKSHELF(storageKey = "yearbook", route = "bookshelf"),
    GALLERY(storageKey = "gallery", route = "gallery"),
    MAP(storageKey = "map", route = "footprint_map");

    companion object {
        fun fromStorageKey(key: String?): DefaultStartTab =
            entries.firstOrNull { it.storageKey == key } ?: TODAY
    }
}

enum class GalleryGridDensity(
    val storageKey: String,
    val label: String,
    val columns: Int
) {
    STANDARD(storageKey = "standard", label = "3 列标准", columns = 3),
    COMPACT(storageKey = "compact", label = "4 列紧凑", columns = 4);

    companion object {
        fun fromStorageKey(key: String?): GalleryGridDensity =
            entries.firstOrNull { it.storageKey == key } ?: STANDARD
    }
}

enum class YearbookCoverStyle(
    val storageKey: String,
    @StringRes val labelRes: Int,
    @StringRes val summaryRes: Int
) {
    SINGLE("single", R.string.cover_style_single, R.string.cover_style_single_summary),
    COLLAGE("collage", R.string.cover_style_collage, R.string.cover_style_collage_summary),
    CAROUSEL("carousel", R.string.cover_style_carousel, R.string.cover_style_carousel_summary);

    companion object {
        fun fromStorageKey(key: String?): YearbookCoverStyle =
            entries.firstOrNull { it.storageKey == key } ?: SINGLE
    }
}

enum class WidgetCornerStyle(
    val storageKey: String,
    val outerRadiusDp: Int?,
    val innerRadiusDp: Int?
) {
    SYSTEM(storageKey = "system", outerRadiusDp = null, innerRadiusDp = null),
    SQUARE(storageKey = "square", outerRadiusDp = 0, innerRadiusDp = 0),
    SMALL(storageKey = "small", outerRadiusDp = 12, innerRadiusDp = 4),
    MEDIUM(storageKey = "medium", outerRadiusDp = 20, innerRadiusDp = 12),
    LARGE(storageKey = "large", outerRadiusDp = 28, innerRadiusDp = 20);

    companion object {
        fun fromStorageKey(key: String?): WidgetCornerStyle =
            entries.firstOrNull { it.storageKey == key } ?: SYSTEM
    }
}

@Immutable
data class UserPreferences(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val darkGround: DarkGround = DarkGround.INK_GREEN,
    val widgetCornerStyle: WidgetCornerStyle = WidgetCornerStyle.SYSTEM,
    val timelineSortOrder: TimelineSortOrder = TimelineSortOrder.NEWEST_FIRST,
    val defaultStartTab: DefaultStartTab = DefaultStartTab.TODAY,
    val galleryGridDensity: GalleryGridDensity = GalleryGridDensity.STANDARD,
    val yearbookCoverStyle: YearbookCoverStyle = YearbookCoverStyle.SINGLE,
    val shakeUndoEnabled: Boolean = false,
    val showCleanupStreak: Boolean = true,
    val smartTagIndexingEnabled: Boolean = true,
    val ocrTextIndexingEnabled: Boolean = true
)

fun resolveIsDarkTheme(mode: AppThemeMode, isSystemInDarkTheme: Boolean): Boolean =
    when (mode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

/**
 * Reads Android system Animator Duration Scale so animations (slideshow, Ken Burns drift)
 * gracefully stop when the user enables "Remove animations" / animator scale = 0.
 */
fun isReducedMotionEnabled(context: Context): Boolean {
    val scale = runCatching {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
    }.getOrDefault(1f)
    return scale == 0f
}

/**
 * Lightweight synchronous SharedPreferences store for appearance, timeline ordering,
 * default view preferences, and onboarding state so MainActivity resolves everything
 * before frame 1 with zero white flash or layout jump on cold launch.
 */
class ThemePreferences(context: Context) {
    private val privacyPreferences = LibraryPrivacyPreferences(context)
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val initialThemeMode =
        AppThemeMode.fromStorageKey(prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.storageKey))

    private val _themeMode = MutableStateFlow(initialThemeMode)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _userPreferences = MutableStateFlow(
        UserPreferences(
            themeMode = initialThemeMode,
            widgetCornerStyle = WidgetCornerStyle.fromStorageKey(
                prefs.getString(KEY_WIDGET_CORNER_STYLE, WidgetCornerStyle.SYSTEM.storageKey)
            ),
            darkGround = DarkGround.fromStorageKey(prefs.getString(KEY_DARK_GROUND, null)),
            timelineSortOrder = TimelineSortOrder.fromStorageKey(
                prefs.getString(KEY_TIMELINE_SORT_ORDER, TimelineSortOrder.NEWEST_FIRST.storageKey)
            ),
            defaultStartTab = DefaultStartTab.fromStorageKey(
                prefs.getString(KEY_DEFAULT_START_TAB, DefaultStartTab.TODAY.storageKey)
            ),
            galleryGridDensity = GalleryGridDensity.fromStorageKey(
                prefs.getString(KEY_GALLERY_GRID_DENSITY, GalleryGridDensity.STANDARD.storageKey)
            ),
            yearbookCoverStyle = YearbookCoverStyle.fromStorageKey(
                prefs.getString(KEY_YEARBOOK_COVER_STYLE, YearbookCoverStyle.SINGLE.storageKey)
            ),
            shakeUndoEnabled = prefs.getBoolean(KEY_SHAKE_UNDO_ENABLED, false),
            showCleanupStreak = prefs.getBoolean(KEY_SHOW_CLEANUP_STREAK, true),
            smartTagIndexingEnabled = privacyPreferences.isSmartTagIndexingEnabled(),
            ocrTextIndexingEnabled = privacyPreferences.isOcrTextIndexingEnabled()
        )
    )
    val userPreferences: StateFlow<UserPreferences> = _userPreferences.asStateFlow()

    private val _hasSeenOnboardingGuide = MutableStateFlow(
        prefs.getBoolean(KEY_ONBOARDING_SEEN, false)
    )
    val hasSeenOnboardingGuide: StateFlow<Boolean> = _hasSeenOnboardingGuide.asStateFlow()

    fun setThemeMode(mode: AppThemeMode) {
        if (_themeMode.value == mode && _userPreferences.value.themeMode == mode) return
        _themeMode.value = mode
        _userPreferences.value = _userPreferences.value.copy(themeMode = mode)
        prefs.edit().putString(KEY_THEME_MODE, mode.storageKey).apply()
    }

    fun setDarkGround(ground: DarkGround) {
        if (_userPreferences.value.darkGround == ground) return
        _userPreferences.value = _userPreferences.value.copy(darkGround = ground)
        prefs.edit().putString(KEY_DARK_GROUND, ground.storageKey).apply()
    }

    fun setWidgetCornerStyle(style: WidgetCornerStyle) {
        if (_userPreferences.value.widgetCornerStyle == style) return
        _userPreferences.value = _userPreferences.value.copy(widgetCornerStyle = style)
        prefs.edit().putString(KEY_WIDGET_CORNER_STYLE, style.storageKey).apply()
    }

    fun setTimelineSortOrder(order: TimelineSortOrder) {
        if (_userPreferences.value.timelineSortOrder == order) return
        _userPreferences.value = _userPreferences.value.copy(timelineSortOrder = order)
        prefs.edit().putString(KEY_TIMELINE_SORT_ORDER, order.storageKey).apply()
    }

    fun setDefaultStartTab(tab: DefaultStartTab) {
        if (_userPreferences.value.defaultStartTab == tab) return
        _userPreferences.value = _userPreferences.value.copy(defaultStartTab = tab)
        prefs.edit().putString(KEY_DEFAULT_START_TAB, tab.storageKey).apply()
    }

    fun setGalleryGridDensity(density: GalleryGridDensity) {
        if (_userPreferences.value.galleryGridDensity == density) return
        _userPreferences.value = _userPreferences.value.copy(galleryGridDensity = density)
        prefs.edit().putString(KEY_GALLERY_GRID_DENSITY, density.storageKey).apply()
    }

    fun setYearbookCoverStyle(style: YearbookCoverStyle) {
        if (_userPreferences.value.yearbookCoverStyle == style) return
        _userPreferences.value = _userPreferences.value.copy(yearbookCoverStyle = style)
        prefs.edit().putString(KEY_YEARBOOK_COVER_STYLE, style.storageKey).apply()
    }

    fun setShakeUndoEnabled(enabled: Boolean) {
        if (_userPreferences.value.shakeUndoEnabled == enabled) return
        _userPreferences.value = _userPreferences.value.copy(shakeUndoEnabled = enabled)
        prefs.edit().putBoolean(KEY_SHAKE_UNDO_ENABLED, enabled).apply()
    }

    fun setShowCleanupStreak(enabled: Boolean) {
        if (_userPreferences.value.showCleanupStreak == enabled) return
        _userPreferences.value = _userPreferences.value.copy(showCleanupStreak = enabled)
        prefs.edit().putBoolean(KEY_SHOW_CLEANUP_STREAK, enabled).apply()
    }

    fun setSmartTagIndexingEnabled(enabled: Boolean) {
        if (_userPreferences.value.smartTagIndexingEnabled == enabled) return
        _userPreferences.value = _userPreferences.value.copy(smartTagIndexingEnabled = enabled)
        privacyPreferences.setSmartTagIndexingEnabled(enabled)
    }

    fun setOcrTextIndexingEnabled(enabled: Boolean) {
        if (_userPreferences.value.ocrTextIndexingEnabled == enabled) return
        _userPreferences.value = _userPreferences.value.copy(ocrTextIndexingEnabled = enabled)
        privacyPreferences.setOcrTextIndexingEnabled(enabled)
    }

    fun markOnboardingGuideSeen() {
        if (_hasSeenOnboardingGuide.value) return
        _hasSeenOnboardingGuide.value = true
        prefs.edit().putBoolean(KEY_ONBOARDING_SEEN, true).apply()
    }

    companion object {
        private const val PREFS_NAME = "flipyear_theme_prefs"
        private const val KEY_THEME_MODE = "app_theme_mode"
        private const val KEY_DARK_GROUND = "dark_ground"
        private const val KEY_WIDGET_CORNER_STYLE = "widget_corner_style"
        private const val KEY_TIMELINE_SORT_ORDER = "timeline_sort_order"
        private const val KEY_DEFAULT_START_TAB = "default_start_tab"
        private const val KEY_GALLERY_GRID_DENSITY = "gallery_grid_density"
        private const val KEY_YEARBOOK_COVER_STYLE = "yearbook_cover_style"
        private const val KEY_SHAKE_UNDO_ENABLED = "shake_undo_enabled"
        private const val KEY_SHOW_CLEANUP_STREAK = "show_cleanup_streak"
        private const val KEY_ONBOARDING_SEEN = "has_seen_onboarding_guide_v1"
    }
}
