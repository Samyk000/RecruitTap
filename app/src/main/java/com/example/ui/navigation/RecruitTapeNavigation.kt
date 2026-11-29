package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.AppContainer
import com.example.ui.screens.MeetingsScreen
import com.example.ui.screens.ModelsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.RecordScreen
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.viewmodel.MeetingsViewModel
import com.example.ui.viewmodel.ModelsViewModel
import com.example.ui.viewmodel.RecorderViewModel

enum class AppDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    RECORD("record", "Record", Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq),
    MEETINGS("meetings", "Meetings", Icons.Filled.FolderCopy, Icons.Outlined.FolderCopy),
    MODELS("models", "Settings", Icons.Filled.Tune, Icons.Outlined.Tune)
}

@Composable
fun RecruitTapeShell(
    container: AppContainer,
    modifier: Modifier = Modifier
) {
    val recorderVm: RecorderViewModel = viewModel(factory = RecorderViewModel.factory(container))
    val meetingsVm: MeetingsViewModel = viewModel(factory = MeetingsViewModel.factory(container))
    val modelsVm: ModelsViewModel = viewModel(factory = ModelsViewModel.factory(container))

    val appSettings by container.settingsRepository.settingsFlow.collectAsState(initial = null)
    var currentDestination by remember { mutableStateOf(AppDestination.RECORD) }

    val loadedSettings = appSettings ?: return

    if (!loadedSettings.onboardingCompleted) {
        OnboardingScreen(
            modelsViewModel = modelsVm,
            onEnterApp = {
                currentDestination = AppDestination.RECORD
                modelsVm.setOnboardingCompleted(true)
            },
            modifier = modifier
        )
        return
    }

    BackHandler(enabled = currentDestination != AppDestination.RECORD) {
        currentDestination = AppDestination.RECORD
    }

    val haptic = LocalHapticFeedback.current
    val uiPrefs = RecruitTapeTokens.prefs

    fun selectDestination(dest: AppDestination) {
        if (currentDestination != dest) {
            if (uiPrefs.hapticsEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            currentDestination = dest
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 720.dp
        val isExpanded = maxWidth >= 840.dp

        val mainContent: @Composable (Modifier) -> Unit = { contentMod ->
            Box(modifier = contentMod) {
                AnimatedContent(
                    targetState = currentDestination,
                    transitionSpec = {
                        if (!uiPrefs.smoothAnimations) {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        } else {
                            val forward = targetState.ordinal >= initialState.ordinal
                            val dir = if (forward) 1 else -1
                            (slideInHorizontally(tween(180)) { w -> dir * (w / 16) } +
                                fadeIn(tween(165))) togetherWith
                                (slideOutHorizontally(tween(140)) { w -> -dir * (w / 18) } +
                                    fadeOut(tween(125)))
                        }
                    },
                    label = "rootDestinationTransition"
                ) { dest ->
                    when (dest) {
                        AppDestination.RECORD -> RecordScreen(
                            viewModel = recorderVm,
                            onProcessNow = { meetingId ->
                                meetingsVm.selectMeeting(meetingId)
                                meetingsVm.processMeeting(meetingId)
                                currentDestination = AppDestination.MEETINGS
                            },
                            onOpenArchive = {
                                currentDestination = AppDestination.MEETINGS
                            }
                        )

                        AppDestination.MEETINGS -> MeetingsScreen(
                            viewModel = meetingsVm,
                            isExpandedWidth = isExpanded,
                            onNavigateToRecord = { currentDestination = AppDestination.RECORD }
                        )

                        AppDestination.MODELS -> ModelsScreen(
                            viewModel = modelsVm
                        )
                    }
                }
            }
        }

        if (useRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface.copy(
                        alpha = if (uiPrefs.isDarkTheme) 0.92f else 0.96f
                    ),
                    modifier = Modifier.fillMaxHeight()
                ) {
                    AppDestination.entries.forEach { dest ->
                        val selected = currentDestination == dest
                        NavigationRailItem(
                            selected = selected,
                            onClick = { selectDestination(dest) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label
                                )
                            },
                            label = { Text(dest.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = RecruitTapeTokens.colors.studioAccent,
                                selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                indicatorColor = RecruitTapeTokens.colors.studioAccentContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag("nav_${dest.route}")
                        )
                    }
                }
                VerticalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.glassBorderTop)
                mainContent(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    Column {
                        HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.glassBorderTop)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface.copy(
                                alpha = if (uiPrefs.isDarkTheme) 0.94f else 0.97f
                            ),
                            tonalElevation = 0.dp
                        ) {
                            AppDestination.entries.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { selectDestination(dest) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = RecruitTapeTokens.colors.studioAccent,
                                        selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                        indicatorColor = RecruitTapeTokens.colors.studioAccentContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                mainContent(
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }
        }
    }
}
