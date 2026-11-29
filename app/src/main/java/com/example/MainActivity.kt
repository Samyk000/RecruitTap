package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import com.example.data.AppSettings
import com.example.data.AppThemeMode
import com.example.ui.navigation.RecruitTapeShell
import com.example.ui.theme.ArchivalPaper
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.RecruitTapeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as RecruitTapeApp).container
        setContent {
            val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
            val systemDark = isSystemInDarkTheme()
            val isDark = when (settings.themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            SideEffect {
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
                RecruitTapeShell(container = container)
            }
        }
    }
}
