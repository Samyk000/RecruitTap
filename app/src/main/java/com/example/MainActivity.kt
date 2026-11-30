package com.example

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppThemeMode
import com.example.engine.ProcessingNotificationHelper
import com.example.ui.navigation.NotificationMeetingTarget
import com.example.ui.navigation.RecruitTapeShell
import com.example.ui.theme.ArchivalPaper
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.RecruitTapeTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val pendingNotificationTarget = MutableStateFlow<NotificationMeetingTarget?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(ArchivalPaper.toArgb(), ArchivalPaper.toArgb()),
            navigationBarStyle = SystemBarStyle.light(ArchivalPaper.toArgb(), ArchivalPaper.toArgb())
        )
        configureAdaptiveRefreshRate()
        dispatchNotificationIntent(intent)

        val container = (application as RecruitTapeApp).container
        setContent {
            // Wait cleanly for the real saved AppSettings snapshot before painting theme/onboarding
            // so cold launch never flashes default light/dark or wrong onboarding state.
            val loadedSettings by container.settingsRepository.settingsFlow
                .collectAsStateWithLifecycle(initialValue = null)
            val deepLinkTarget by pendingNotificationTarget.collectAsStateWithLifecycle()

            val settings = loadedSettings
            if (settings == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ArchivalPaper)
                )
                return@setContent
            }

            val systemDark = isSystemInDarkTheme()
            val isDark = when (settings.themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            // Update system bars ONLY when dark/light polarity actually changes (not every recomposition)
            LaunchedEffect(isDark) {
                val barColor = if (isDark) ObsidianCanvas.toArgb() else ArchivalPaper.toArgb()
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(barColor)
                    } else {
                        SystemBarStyle.light(barColor, barColor)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(barColor)
                    } else {
                        SystemBarStyle.light(barColor, barColor)
                    }
                )
            }

            RecruitTapeTheme(
                themeMode = settings.themeMode,
                accentColor = settings.accentColor,
                readingTextScale = settings.readingTextScale,
                hapticsEnabled = settings.hapticsEnabled,
                smoothAnimations = settings.smoothAnimations
            ) {
                RecruitTapeShell(
                    container = container,
                    appSettings = settings,
                    notificationTarget = deepLinkTarget,
                    onConsumeNotificationTarget = { pendingNotificationTarget.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchNotificationIntent(intent)
    }

    private fun dispatchNotificationIntent(intent: Intent?) {
        val meetingId = intent?.getLongExtra(ProcessingNotificationHelper.EXTRA_OPEN_MEETING_ID, -1L) ?: -1L
        if (meetingId > 0L) {
            val openSummary = intent?.getBooleanExtra(ProcessingNotificationHelper.EXTRA_OPEN_SUMMARY_TAB, true) ?: true
            pendingNotificationTarget.value = NotificationMeetingTarget(
                meetingId = meetingId,
                openSummaryTab = openSummary,
                nonce = System.nanoTime()
            )
            intent?.removeExtra(ProcessingNotificationHelper.EXTRA_OPEN_MEETING_ID)
        }
    }

    /**
     * Enables full native display refresh rate (90Hz / 120Hz / 144Hz) when actively rendering
     * while allowing modern LTPO Android displays to adaptively step down during idle frames.
     */
    private fun configureAdaptiveRefreshRate() {
        runCatching {
            val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return

            val currentMode = activeDisplay.mode
            val bestSameResolutionMode = activeDisplay.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
                ?: currentMode

            val attrs = window.attributes
            if (bestSameResolutionMode.refreshRate > 60f) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    // Android 14+ natively negotiates adaptive refresh rates via preferredRefreshRate
                    attrs.preferredRefreshRate = bestSameResolutionMode.refreshRate
                } else {
                    attrs.preferredDisplayModeId = bestSameResolutionMode.modeId
                    attrs.preferredRefreshRate = bestSameResolutionMode.refreshRate
                }
                window.attributes = attrs
            }
        }
    }
}
