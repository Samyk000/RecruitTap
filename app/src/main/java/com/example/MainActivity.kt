package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.toArgb
import com.example.ui.navigation.RecruitTapeShell
import com.example.ui.theme.ArchivalPaper
import com.example.ui.theme.RecruitTapeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                ArchivalPaper.toArgb(),
                ArchivalPaper.toArgb()
            ),
            navigationBarStyle = SystemBarStyle.light(
                ArchivalPaper.toArgb(),
                ArchivalPaper.toArgb()
            )
        )
        val container = (application as RecruitTapeApp).container
        setContent {
            RecruitTapeTheme {
                RecruitTapeShell(container = container)
            }
        }
    }
}
