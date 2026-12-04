package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.R
import kotlinx.coroutines.delay
import com.example.audio.LiveTranscriptEntry
import com.example.audio.RecordingPhase
import com.example.audio.RecordingStateHolder
import com.example.audio.formatDurationClock
import com.example.data.AudioCaptureMode
import com.example.data.InferenceEngineMode
import com.example.ui.components.EditorialBadge
import com.example.ui.components.EditorialCard
import com.example.ui.components.EditorialMasthead
import com.example.ui.components.InlineStatusBanner
import com.example.ui.components.QuickModelSwitcherSheet
import com.example.ui.components.RollingClockText
import com.example.ui.components.SiriLiquidGlassOrb
import com.example.ui.components.pressScale
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily
import com.example.ui.viewmodel.ModelsViewModel
import com.example.ui.viewmodel.RecorderViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordScreen(
    viewModel: RecorderViewModel,
    modelsViewModel: ModelsViewModel,
    onProcessNow: (Long) -> Unit,
    onOpenArchive: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val uiPrefs = RecruitTapeTokens.prefs

    fun triggerHaptic(type: HapticFeedbackType) {
        if (uiPrefs.hapticsEnabled) {
            haptic.performHapticFeedback(type)
        }
    }

    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val allModels by modelsViewModel.models.collectAsStateWithLifecycle()

    var permissionDeniedNote by remember { mutableStateOf<String?>(null) }
    var archivedToastMessage by remember { mutableStateOf<String?>(null) }
    var showCancelConfirmDialog by remember { mutableStateOf(false) }
    var showModelSwitcherSheet by remember { mutableStateOf(false) }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            permissionDeniedNote = null
            archivedToastMessage = null
            viewModel.startRecording(
                context = context,
                projectionResultCode = result.resultCode,
                projectionData = result.data
            )
        } else {
            // User declined internal app audio prompt — stay cleanly in Idle with a friendly note
            permissionDeniedNote = "App audio share was canceled. Switch to Speakerphone / Room or allow audio capture to record Zoom & Teams."
        }
    }

    fun launchCaptureFlow() {
        permissionDeniedNote = null
        archivedToastMessage = null
        triggerHaptic(HapticFeedbackType.LongPress)
        if (settings.captureMode == AudioCaptureMode.APP_AUDIO_AND_MIC &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        ) {
            val mpm = context.getSystemService(MediaProjectionManager::class.java)
            if (mpm != null) {
                mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
                return
            }
        }
        viewModel.startRecording(context)
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true
        if (micGranted) {
            launchCaptureFlow()
        } else {
            permissionDeniedNote = "Microphone access is required to record your call or meeting."
        }
    }

    fun requestPermissionsAndStart() {
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            launchCaptureFlow()
        } else {
            val perms = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            permissionsLauncher.launch(perms)
        }
    }

    val isActive = telemetry.phase == RecordingPhase.RECORDING || telemetry.phase == RecordingPhase.PAUSED
    val isSaving = telemetry.phase == RecordingPhase.SAVING

    // Cancel Active Recording Confirmation Dialog
    if (showCancelConfirmDialog && isActive) {
        AlertDialog(
            onDismissRequest = { showCancelConfirmDialog = false },
            title = { Text("Discard this recording?") },
            text = {
                Text(
                    text = "Canceling deletes the current audio (${formatDurationClock(telemetry.elapsedMs)}) and live transcript without saving it to Meetings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCancelConfirmDialog = false
                        triggerHaptic(HapticFeedbackType.LongPress)
                        viewModel.cancelRecording(context)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RecruitTapeTokens.colors.removedInk,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_cancel_recording_button")
                ) {
                    Text("Discard")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCancelConfirmDialog = false },
                    modifier = Modifier.testTag("keep_recording_button")
                ) {
                    Text("Keep Recording")
                }
            }
        )
    }

    // Post-Stop Action Popup: Process Now vs Save to Archive
    val savedMeetingId = telemetry.lastSavedMeetingId
    if (savedMeetingId != null && telemetry.phase == RecordingPhase.IDLE) {
        var titleDraft by remember(savedMeetingId) {
            mutableStateOf(telemetry.lastSavedMeetingTitle)
        }
        AlertDialog(
            onDismissRequest = { viewModel.clearSavedPrompt() },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Recording Saved",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    if (telemetry.lastSavedDurationMs > 0L) {
                        EditorialBadge(
                            label = "DURATION ${formatDurationClock(telemetry.lastSavedDurationMs)}",
                            contentColor = RecruitTapeTokens.colors.studioAccent,
                            containerColor = RecruitTapeTokens.colors.studioAccentContainer,
                            mono = true
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Transcribe and separate speakers right now, or save this recording to your Meetings archive for later.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = titleDraft,
                        onValueChange = { titleDraft = it },
                        label = { Text("Meeting name (optional)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("post_stop_title_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateSavedMeetingTitle(savedMeetingId, titleDraft)
                        viewModel.clearSavedPrompt()
                        onProcessNow(savedMeetingId)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RecruitTapeTokens.colors.studioAccent,
                        contentColor = RecruitTapeTokens.colors.onStudioAccent
                    ),
                    modifier = Modifier.testTag("post_stop_process_now_button")
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Process Now")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        viewModel.updateSavedMeetingTitle(savedMeetingId, titleDraft)
                        viewModel.clearSavedPrompt()
                        archivedToastMessage = "Saved to Meetings archive. You can transcribe it anytime."
                    },
                    modifier = Modifier.testTag("post_stop_save_archive_button")
                ) {
                    Icon(Icons.Outlined.FolderCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save to Archive")
                }
            }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
            EditorialMasthead(
                eyebrow = when (telemetry.phase) {
                    RecordingPhase.RECORDING -> if (telemetry.internalAudioActive) "APP AUDIO + MIC LIVE" else "RECORDING IN PROGRESS"
                    RecordingPhase.PAUSED -> "RECORDING PAUSED"
                    RecordingPhase.SAVING -> "SAVING RECORDING…"
                    RecordingPhase.IDLE -> "CALL & MEETING RECORDER"
                },
                title = "RecruitTape",
                isLiveDotVisible = telemetry.phase == RecordingPhase.RECORDING,
                leading = {
                    Surface(
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("record_header_app_icon"),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            width = 1.dp,
                            color = RecruitTapeTokens.colors.hairline
                        ),
                        shadowElevation = 0.dp
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_recruittape_app_icon),
                            contentDescription = "RecruitTape app icon",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                },
                trailing = {
                    val switcherInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .pressScale(switcherInteraction, pressedScale = 0.92f)
                            .clickable(
                                interactionSource = switcherInteraction,
                                indication = null,
                                onClick = {
                                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                                    showModelSwitcherSheet = true
                                }
                            )
                            .testTag("record_quick_model_switcher"),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = RecruitTapeTokens.colors.studioAccentContainer,
                            border = BorderStroke(
                                width = 1.dp,
                                color = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.42f)
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Memory,
                                    contentDescription = "Quick switch local models",
                                    tint = RecruitTapeTokens.colors.studioAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val activeError = permissionDeniedNote ?: telemetry.errorMessage
                if (!activeError.isNullOrBlank()) {
                    InlineStatusBanner(
                        message = activeError,
                        isError = true,
                        onDismiss = {
                            permissionDeniedNote = null
                            viewModel.clearError()
                        }
                    )
                }

                if (!telemetry.captureNotice.isNullOrBlank()) {
                    InlineStatusBanner(
                        message = telemetry.captureNotice!!,
                        isError = false,
                        onDismiss = { viewModel.clearCaptureNotice() }
                    )
                }

                AnimatedVisibility(visible = !archivedToastMessage.isNullOrBlank() && !isActive) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = RecruitTapeTokens.colors.studioAccentContainer,
                        border = BorderStroke(1.dp, RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.30f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = archivedToastMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = RecruitTapeTokens.colors.studioAccent,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                archivedToastMessage = null
                                onOpenArchive()
                            }) {
                                Text("Open Meetings", color = RecruitTapeTokens.colors.studioAccent)
                            }
                        }
                    }
                }

                // Centerpiece Obsidian Glass Recording Deck
                EditorialCard(
                    glowAccent = telemetry.phase == RecordingPhase.RECORDING
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Two-Way Mobile Call & Meeting Capture Mode Switcher
                        val modeColors = SegmentedButtonDefaults.colors(
                            activeContainerColor = RecruitTapeTokens.colors.studioAccentContainer,
                            activeContentColor = RecruitTapeTokens.colors.studioAccent,
                            activeBorderColor = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.55f),
                            inactiveContainerColor = MaterialTheme.colorScheme.surface,
                            inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            inactiveBorderColor = RecruitTapeTokens.colors.hairline
                        )
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SegmentedButton(
                                selected = settings.captureMode == AudioCaptureMode.SPEAKERPHONE_ROOM,
                                onClick = { viewModel.setCaptureMode(AudioCaptureMode.SPEAKERPHONE_ROOM) },
                                enabled = !isActive && !isSaving,
                                shape = SegmentedButtonDefaults.itemShape(0, 2),
                                colors = modeColors,
                                icon = {
                                    Icon(
                                        imageVector = Icons.Outlined.PhoneInTalk,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("capture_mode_speakerphone")
                            ) {
                                Text("Speakerphone / Room", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            SegmentedButton(
                                selected = settings.captureMode == AudioCaptureMode.APP_AUDIO_AND_MIC,
                                onClick = { viewModel.setCaptureMode(AudioCaptureMode.APP_AUDIO_AND_MIC) },
                                enabled = !isActive && !isSaving,
                                shape = SegmentedButtonDefaults.itemShape(1, 2),
                                colors = modeColors,
                                icon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Videocam,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("capture_mode_app_audio")
                            ) {
                                Text("Zoom / Teams + Mic", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        Text(
                            text = when {
                                isActive && telemetry.internalAudioActive ->
                                    "Capturing internal call audio + your mic together."
                                settings.captureMode == AudioCaptureMode.APP_AUDIO_AND_MIC ->
                                    "Mobile Zoom & Teams: records internal call voices + your mic (even with earbuds)."
                                else ->
                                    "Phone calls & room meetings: tap Speaker on calls so both voices record clearly."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )

                        Spacer(Modifier.height(12.dp))

                        // Mathematically Dead-Center Rolling Timer + Right-Aligned Listening/Speech Badge
                        val timerFontSize = if (telemetry.elapsedMs >= 3_600_000L) 33.sp else 40.sp
                        val timerLineHeight = if (telemetry.elapsedMs >= 3_600_000L) 38.sp else 44.sp
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp)
                        ) {
                            RollingClockText(
                                text = formatDurationClock(telemetry.elapsedMs),
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontFamily = TelemetryMonoFamily,
                                    fontSize = timerFontSize,
                                    lineHeight = timerLineHeight,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.onBackground
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .testTag("recording_timer_text")
                            )
                            EditorialBadge(
                                label = when (telemetry.phase) {
                                    RecordingPhase.RECORDING -> if (telemetry.isSpeechDetected) "SPEECH" else "LISTENING"
                                    RecordingPhase.PAUSED -> "PAUSED"
                                    RecordingPhase.SAVING -> "SAVING"
                                    RecordingPhase.IDLE -> "READY"
                                },
                                contentColor = when (telemetry.phase) {
                                    RecordingPhase.RECORDING -> RecruitTapeTokens.colors.studioAccent
                                    RecordingPhase.PAUSED -> RecruitTapeTokens.colors.modifiedInk
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                containerColor = when (telemetry.phase) {
                                    RecordingPhase.RECORDING -> RecruitTapeTokens.colors.studioAccentContainer
                                    RecordingPhase.PAUSED -> RecruitTapeTokens.colors.modifiedContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                mono = true,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .testTag("recording_status_badge")
                            )
                        }

                        Spacer(Modifier.height(4.dp))

                        // Dead-Center Liquid Glass Siri Orb + Symmetrical Left/Right Transport Controls
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = isActive,
                                enter = fadeIn(tween(if (uiPrefs.smoothAnimations) 180 else 0)),
                                exit = fadeOut(tween(if (uiPrefs.smoothAnimations) 140 else 0)),
                                modifier = Modifier.align(Alignment.CenterStart)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        triggerHaptic(HapticFeedbackType.TextHandleMove)
                                        showCancelConfirmDialog = true
                                    },
                                    border = BorderStroke(1.dp, RecruitTapeTokens.colors.removedInk.copy(alpha = 0.45f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("cancel_recording_button"),
                                    shape = CircleShape
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Cancel recording",
                                        tint = RecruitTapeTokens.colors.removedInk,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = "Cancel",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RecruitTapeTokens.colors.removedInk,
                                        maxLines = 1
                                    )
                                }
                            }

                            SiriLiquidGlassOrb(
                                audioLevelProvider = RecordingStateHolder::currentAudioLevel,
                                isRecording = telemetry.phase == RecordingPhase.RECORDING,
                                isPaused = telemetry.phase == RecordingPhase.PAUSED,
                                isSpeechDetected = telemetry.isSpeechDetected,
                                isSaving = isSaving,
                                buttonTestTag = if (isActive) "stop_recording_button" else "start_recording_button",
                                onClick = {
                                    if (isActive) {
                                        triggerHaptic(HapticFeedbackType.LongPress)
                                        viewModel.stopRecording(context)
                                    } else {
                                        requestPermissionsAndStart()
                                    }
                                },
                                modifier = Modifier.align(Alignment.Center)
                            )

                            androidx.compose.animation.AnimatedVisibility(
                                visible = isActive,
                                enter = fadeIn(tween(if (uiPrefs.smoothAnimations) 180 else 0)),
                                exit = fadeOut(tween(if (uiPrefs.smoothAnimations) 140 else 0)),
                                modifier = Modifier.align(Alignment.CenterEnd)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        triggerHaptic(HapticFeedbackType.TextHandleMove)
                                        if (telemetry.phase == RecordingPhase.PAUSED) {
                                            viewModel.resumeRecording(context)
                                        } else {
                                            viewModel.pauseRecording(context)
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("pause_resume_button"),
                                    shape = CircleShape
                                ) {
                                    Icon(
                                        imageVector = if (telemetry.phase == RecordingPhase.PAUSED) {
                                            Icons.Default.PlayArrow
                                        } else {
                                            Icons.Default.Pause
                                        },
                                        contentDescription = if (telemetry.phase == RecordingPhase.PAUSED) {
                                            "Resume recording"
                                        } else {
                                            "Pause recording"
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = if (telemetry.phase == RecordingPhase.PAUSED) "Resume" else "Pause",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Collapsible Live Transcript Studio Dropdown (measures exact space for silky open/close)
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val expandedBodyHeight = (maxHeight - 66.dp).coerceIn(136.dp, 360.dp)
                    LiveTranscriptPanel(
                        entries = telemetry.liveTranscriptLines,
                        liveDraftText = telemetry.liveDraftText,
                        isRecording = telemetry.phase == RecordingPhase.RECORDING,
                        isPaused = telemetry.phase == RecordingPhase.PAUSED,
                        isSpeechDetected = telemetry.isSpeechDetected,
                        liveEnabled = settings.liveTranscriptEnabled,
                        statusNote = telemetry.liveTranscriptStatus,
                        expandedBodyHeight = expandedBodyHeight,
                        onToggleLive = { enabled ->
                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                            viewModel.setLiveTranscriptEnabled(context, enabled)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    if (showModelSwitcherSheet) {
        QuickModelSwitcherSheet(
            settings = settings,
            allModels = allModels,
            onSelectLocalVoice = { model -> modelsViewModel.selectLocalModelAndActivate(model) },
            onSelectLocalLlm = { model -> modelsViewModel.selectLocalModelAndActivate(model) },
            onOpenSettings = onOpenSettings,
            onDismiss = { showModelSwitcherSheet = false }
        )
    }
}

@Composable
private fun LiveTranscriptPanel(
    entries: List<LiveTranscriptEntry>,
    liveDraftText: String,
    isRecording: Boolean,
    isPaused: Boolean,
    isSpeechDetected: Boolean,
    liveEnabled: Boolean,
    statusNote: String?,
    expandedBodyHeight: Dp,
    onToggleLive: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val uiPrefs = RecruitTapeTokens.prefs
    val smooth = uiPrefs.smoothAnimations

    val committedWords = remember(entries) {
        entries.flatMap { entry ->
            entry.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        }
    }
    val draftWords = remember(liveDraftText) {
        liveDraftText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    }
    val targetWords = remember(committedWords, draftWords) {
        if (draftWords.isEmpty()) committedWords else committedWords + draftWords
    }
    val committedWordCount = committedWords.size

    // Word-level LCP smooth stream: stable prefix never resets or flickers, newly spoken words glide in softly
    var visibleWords by remember { mutableStateOf(targetWords) }
    var fadeStartIndex by remember { mutableStateOf(targetWords.size) }
    val wordFadeAlpha = remember { Animatable(1f) }

    LaunchedEffect(targetWords, smooth) {
        if (targetWords.isEmpty()) {
            visibleWords = emptyList()
            fadeStartIndex = 0
            wordFadeAlpha.snapTo(1f)
            return@LaunchedEffect
        }
        if (!smooth) {
            visibleWords = targetWords
            fadeStartIndex = targetWords.size
            wordFadeAlpha.snapTo(1f)
            return@LaunchedEffect
        }

        val lcp = commonNormalizedWordPrefix(visibleWords, targetWords)
        if (lcp == targetWords.size && visibleWords.size == targetWords.size) {
            // Exact same words (e.g., draft committed or casing/punctuation refined) — update silently with zero flicker
            visibleWords = targetWords
            fadeStartIndex = targetWords.size
            wordFadeAlpha.snapTo(1f)
            return@LaunchedEffect
        }

        if (targetWords.size > lcp) {
            val delta = targetWords.size - lcp
            val step = if (delta <= 4) 1 else 2
            var cursor = lcp
            // Keep stable prefix intact immediately while stepping new words in smoothly
            visibleWords = targetWords.take(cursor)
            while (cursor < targetWords.size) {
                val nextCursor = (cursor + step).coerceAtMost(targetWords.size)
                fadeStartIndex = cursor
                visibleWords = targetWords.take(nextCursor)
                wordFadeAlpha.snapTo(0.18f)
                wordFadeAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = if (step == 1) 130 else 105,
                        easing = FastOutSlowInEasing
                    )
                )
                cursor = nextCursor
            }
            fadeStartIndex = targetWords.size
        } else {
            // Rare ASR revision shortened the tail — settle softly without flashing the whole body
            fadeStartIndex = lcp
            visibleWords = targetWords
            wordFadeAlpha.snapTo(0.55f)
            wordFadeAlpha.animateTo(1f, animationSpec = tween(140, easing = FastOutSlowInEasing))
            fadeStartIndex = targetWords.size
        }
    }

    val hasAnyText = visibleWords.isNotEmpty()

    LaunchedEffect(visibleWords.size, liveEnabled) {
        if (liveEnabled && hasAnyText) {
            // Respect user scroll-up: auto-follow only when already near the bottom
            val isNearBottom = scrollState.maxValue == 0 || (scrollState.maxValue - scrollState.value) <= 120
            if (isNearBottom) {
                scrollState.animateScrollTo(
                    value = scrollState.maxValue,
                    animationSpec = tween(durationMillis = if (smooth) 190 else 0, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    val dropdownEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val expandProgress by animateFloatAsState(
        targetValue = if (liveEnabled) 1f else 0f,
        animationSpec = if (smooth) {
            tween(
                durationMillis = if (liveEnabled) 320 else 250,
                easing = dropdownEase
            )
        } else {
            tween(0)
        },
        label = "liveTranscriptExpand"
    )

    val chevronRotationState = animateFloatAsState(
        targetValue = if (liveEnabled) 180f else 0f,
        animationSpec = if (smooth) {
            tween(
                durationMillis = if (liveEnabled) 300 else 240,
                easing = dropdownEase
            )
        } else {
            tween(0)
        },
        label = "liveTranscriptChevron"
    )

    Surface(
        modifier = modifier.testTag("live_transcript_card"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isRecording && liveEnabled) {
                RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.52f)
            } else {
                RecruitTapeTokens.colors.hairline
            }
        ),
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Compact Header Bar — stays neatly closed when OFF; tapping header or switch toggles smoothly
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleLive(!liveEnabled) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ClosedCaption,
                        contentDescription = null,
                        tint = if (liveEnabled) {
                            RecruitTapeTokens.colors.studioAccent
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Live Transcript",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = if (liveEnabled) "Collapse live transcript" else "Expand live transcript",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(18.dp)
                                    .graphicsLayer { rotationZ = chevronRotationState.value }
                            )
                        }
                        val subtitle = when {
                            !liveEnabled -> "Off · Turn on for live captions"
                            isRecording -> if (isSpeechDetected) "Listening · streaming live…" else (statusNote ?: "Listening…")
                            isPaused -> "Paused"
                            else -> "Words stream live as you speak"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (liveEnabled) "LIVE" else "OFF",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = TelemetryMonoFamily),
                        color = if (liveEnabled) RecruitTapeTokens.colors.studioAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(
                        checked = liveEnabled,
                        onCheckedChange = onToggleLive,
                        modifier = Modifier.testTag("live_transcript_toggle")
                    )
                }
            }

            // Synchronized clipped height + alpha + subtle vertical glide — silky smooth open & close with zero snap
            if (expandProgress > 0.005f) {
                val animatedHeight = expandedBodyHeight * expandProgress
                val contentAlpha = ((expandProgress - 0.14f) / 0.86f).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(animatedHeight)
                        .clipToBounds()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .requiredHeight(expandedBodyHeight)
                            .graphicsLayer {
                                alpha = contentAlpha
                                translationY = (1f - expandProgress) * (-12.dp.toPx())
                            }
                    ) {
                        HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)

                        if (!hasAnyText) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 20.dp, vertical = 18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isRecording) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            PulsingStatusDot(sizeDp = 7)
                                            Text(
                                                text = if (isSpeechDetected) {
                                                    "Listening…"
                                                } else {
                                                    statusNote ?: "Listening for speech…"
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onBackground
                                            )
                                        }
                                        Text(
                                            text = "Start speaking and words will flow here live.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    } else {
                                        Text(
                                            text = "Live words will appear here",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Text(
                                            text = "Tap the orb above to start recording.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        } else {
                            // Flicker-free flowing transcript: committed prefix stays rock-steady,
                            // live draft shifts softly in accent ink, and only the newest words ease in
                            val primaryInk = MaterialTheme.colorScheme.onBackground
                            val liveWordInk = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.88f)
                            val revealAlpha = wordFadeAlpha.value.coerceIn(0.15f, 1f)

                            val flowingText = remember(
                                visibleWords,
                                committedWordCount,
                                fadeStartIndex,
                                revealAlpha,
                                primaryInk,
                                liveWordInk
                            ) {
                                val total = visibleWords.size
                                val committedEnd = committedWordCount.coerceIn(0, total)
                                val fadeStart = fadeStartIndex.coerceIn(0, total)

                                fun sliceWords(start: Int, end: Int): String =
                                    if (start < end) visibleWords.subList(start, end).joinToString(" ") else ""

                                buildAnnotatedString {
                                    // 1. Stable committed words
                                    val stableCommittedEnd = minOf(committedEnd, fadeStart)
                                    val stableCommitted = sliceWords(0, stableCommittedEnd)
                                    if (stableCommitted.isNotEmpty()) {
                                        withStyle(SpanStyle(color = primaryInk, fontWeight = FontWeight.Normal)) {
                                            append(stableCommitted)
                                        }
                                    }

                                    // 2. Newly fading committed words (if chunk committed while fading in)
                                    if (stableCommittedEnd < committedEnd) {
                                        if (length > 0) append(" ")
                                        withStyle(
                                            SpanStyle(
                                                color = primaryInk.copy(alpha = revealAlpha),
                                                fontWeight = FontWeight.Normal
                                            )
                                        ) {
                                            append(sliceWords(stableCommittedEnd, committedEnd))
                                        }
                                    }

                                    // 3. Stable live draft words
                                    val stableDraftStart = committedEnd
                                    val stableDraftEnd = maxOf(committedEnd, minOf(total, fadeStart))
                                    if (stableDraftStart < stableDraftEnd) {
                                        if (length > 0) append(" ")
                                        withStyle(SpanStyle(color = liveWordInk, fontWeight = FontWeight.Normal)) {
                                            append(sliceWords(stableDraftStart, stableDraftEnd))
                                        }
                                    }

                                    // 4. Newly gliding live draft words
                                    val fadingDraftStart = maxOf(committedEnd, fadeStart)
                                    if (fadingDraftStart < total) {
                                        if (length > 0) append(" ")
                                        withStyle(
                                            SpanStyle(
                                                color = liveWordInk.copy(alpha = liveWordInk.alpha * revealAlpha),
                                                fontWeight = FontWeight.Normal
                                            )
                                        ) {
                                            append(sliceWords(fadingDraftStart, total))
                                        }
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(scrollState)
                                    .padding(horizontal = 18.dp, vertical = 14.dp)
                            ) {
                                Text(
                                    text = flowingText,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 15.5.sp,
                                        lineHeight = 25.sp
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("live_transcript_flowing_text")
                                )
                                // Decoupled live pulse indicator — animates on GPU graphicsLayer without recomposing transcript text
                                if (isRecording) {
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        PulsingStatusDot(sizeDp = 6)
                                        Text(
                                            text = if (isSpeechDetected) "Capturing speech…" else "Listening…",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun commonNormalizedWordPrefix(a: List<String>, b: List<String>): Int {
    val limit = minOf(a.size, b.size)
    var i = 0
    while (i < limit) {
        val normA = a[i].lowercase().trim('.', ',', '!', '?', ';', ':', '"', '\'')
        val normB = b[i].lowercase().trim('.', ',', '!', '?', ';', ':', '"', '\'')
        if (normA != normB) break
        i++
    }
    return i
}

@Composable
private fun PulsingStatusDot(sizeDp: Int) {
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    val alphaState = if (smooth) {
        val transition = rememberInfiniteTransition(label = "liveCaptionDotPulse")
        transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dotAlpha"
        )
    } else {
        remember { mutableStateOf(1f) }
    }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .graphicsLayer { alpha = alphaState.value }
            .background(RecruitTapeTokens.colors.studioAccent, CircleShape)
    )
}
