package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.FlipYearApp
import com.example.ui.WidgetDestinationRequest
import com.example.ui.theme.FlipYearTheme
import com.example.ui.theme.ThemePreferences
import com.example.ui.theme.resolveIsDarkTheme
import com.example.widget.DecoMemoryWidgetProvider

class MainActivity : FragmentActivity() {

    private var pendingWidgetDestination by mutableStateOf<WidgetDestinationRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val themePreferences = ThemePreferences(applicationContext)
        consumeWidgetDestination(intent)
        DecoMemoryWidgetProvider.requestRefresh(applicationContext)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )

        setContent {
            val userPreferences by themePreferences.userPreferences.collectAsStateWithLifecycle()
            val themeMode = userPreferences.themeMode
            val isDark = resolveIsDarkTheme(themeMode, isSystemInDarkTheme())

            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
                onDispose {}
            }

            FlipYearTheme(themeMode = themeMode, darkGround = userPreferences.darkGround) {
                FlipYearApp(
                    themeMode = themeMode,
                    userPreferences = userPreferences,
                    widgetDestinationRequest = pendingWidgetDestination,
                    onConsumeWidgetDestination = { pendingWidgetDestination = null },
                    onSelectThemeMode = { mode ->
                        themePreferences.setThemeMode(mode)
                        DecoMemoryWidgetProvider.requestRefresh(applicationContext)
                    },
                    onSelectDarkGround = { ground ->
                        themePreferences.setDarkGround(ground)
                        DecoMemoryWidgetProvider.requestRefresh(applicationContext)
                    },
                    onSelectWidgetCornerStyle = { style ->
                        themePreferences.setWidgetCornerStyle(style)
                        DecoMemoryWidgetProvider.requestRefresh(applicationContext)
                    },
                    onSelectTimelineSortOrder = themePreferences::setTimelineSortOrder,
                    onSelectDefaultStartTab = themePreferences::setDefaultStartTab,
                    onSelectGalleryGridDensity = themePreferences::setGalleryGridDensity,
                    onSelectYearbookCoverStyle = themePreferences::setYearbookCoverStyle,
                    onToggleShakeUndo = themePreferences::setShakeUndoEnabled,
                    onToggleCleanupStreak = { enabled ->
                        themePreferences.setShowCleanupStreak(enabled)
                        DecoMemoryWidgetProvider.requestRefresh(applicationContext)
                    },
                    onToggleSmartTagIndexing = themePreferences::setSmartTagIndexingEnabled,
                    onToggleOcrTextIndexing = themePreferences::setOcrTextIndexingEnabled
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        DecoMemoryWidgetProvider.requestRefresh(applicationContext)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeWidgetDestination(intent)
    }

    private fun consumeWidgetDestination(intent: Intent?) {
        val destination = intent?.getStringExtra(DecoMemoryWidgetProvider.EXTRA_WIDGET_DESTINATION)
            ?.takeIf { it.isNotBlank() }
            ?: return
        val focusPhotoId = intent.getLongExtra(DecoMemoryWidgetProvider.EXTRA_WIDGET_PHOTO_ID, -1L)
            .takeIf { it > 0L }
        val widgetDateKey = intent.getIntExtra(DecoMemoryWidgetProvider.EXTRA_WIDGET_DATE_KEY, -1)
            .takeIf { it > 0 }
        intent.removeExtra(DecoMemoryWidgetProvider.EXTRA_WIDGET_DESTINATION)
        intent.removeExtra(DecoMemoryWidgetProvider.EXTRA_WIDGET_PHOTO_ID)
        intent.removeExtra(DecoMemoryWidgetProvider.EXTRA_WIDGET_DATE_KEY)
        pendingWidgetDestination = WidgetDestinationRequest(
            token = System.nanoTime(),
            destination = destination,
            focusPhotoId = focusPhotoId,
            widgetDateKey = widgetDateKey
        )
    }
}
