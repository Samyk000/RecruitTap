package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.LiveTranscriptEntry
import com.example.audio.RecordingPhase
import com.example.audio.formatDurationClock
import com.example.data.AudioCaptureMode
import com.example.ui.components.EditorialBadge
import com.example.ui.components.EditorialCard
import com.example.ui.components.EditorialMasthead
import com.example.ui.components.InlineStatusBanner
import com.example.ui.components.LiveAcousticWaveformCanvas
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily
import com.example.ui.viewmodel.RecorderViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordScreen(
    viewModel: RecorderViewModel,
    onProcessNow: (Long) -> Unit,
    onOpenArchive: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var permissionDeniedNote by remember { mutableStateOf<String?>(null) }
    var archivedToastMessage by remember { mutableStateOf<String?>(null) }
    var showCancelConfirmDialog by remember { mutableStateOf(false) }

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
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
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
    val recordScale by animateFloatAsState(
        targetValue = if (telemetry.phase == RecordingPhase.RECORDING) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "recordButtonScale"
    )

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
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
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
                            contentColor = RecruitTapeTokens.colors.addedInk,
                            containerColor = RecruitTapeTokens.colors.addedContainer,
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
                        contentColor = MaterialTheme.colorScheme.onSecondary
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        EditorialMasthead(
            eyebrow = when (telemetry.phase) {
                RecordingPhase.RECORDING -> if (telemetry.internalAudioActive) "APP AUDIO + MIC LIVE" else "RECORDING IN PROGRESS"
                RecordingPhase.PAUSED -> "RECORDING PAUSED"
                RecordingPhase.SAVING -> "SAVING RECORDING…"
                RecordingPhase.IDLE -> "CALL & MEETING RECORDER"
            },
            title = "RecruitTape",
            isLiveDotVisible = telemetry.phase == RecordingPhase.RECORDING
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
                        color = RecruitTapeTokens.colors.addedContainer,
                        border = BorderStroke(1.dp, RecruitTapeTokens.colors.addedInk.copy(alpha = 0.25f)),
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
                                color = RecruitTapeTokens.colors.addedInk,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                archivedToastMessage = null
                                onOpenArchive()
                            }) {
                                Text("Open Meetings", color = RecruitTapeTokens.colors.addedInk)
                            }
                        }
                    }
                }

                // Compact Centerpiece Recording Deck
                EditorialCard(
                    borderColor = if (telemetry.phase == RecordingPhase.RECORDING) {
                        RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.45f)
                    } else {
                        RecruitTapeTokens.colors.hairline
                    }
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Two-Way Mobile Call & Meeting Capture Mode Switcher
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SegmentedButton(
                                selected = settings.captureMode == AudioCaptureMode.SPEAKERPHONE_ROOM,
                                onClick = { viewModel.setCaptureMode(AudioCaptureMode.SPEAKERPHONE_ROOM) },
                                enabled = !isActive && !isSaving,
                                shape = SegmentedButtonDefaults.itemShape(0, 2),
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

                        // Compact Tabular Studio Clock + Status Badge Row
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = formatDurationClock(telemetry.elapsedMs),
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontFamily = TelemetryMonoFamily,
                                    fontSize = 42.sp,
                                    lineHeight = 46.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.onBackground
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.testTag("recording_timer_text")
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
                                mono = true
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        LiveAcousticWaveformCanvas(
                            bars = telemetry.waveformBars,
                            isRecording = telemetry.phase == RecordingPhase.RECORDING,
                            isSpeechDetected = telemetry.isSpeechDetected
                        )

                        Spacer(Modifier.height(14.dp))

                        // Transport Controls: [Cancel] [Start / Stop] [Pause / Resume]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isActive) {
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showCancelConfirmDialog = true
                                    },
                                    border = BorderStroke(1.dp, RecruitTapeTokens.colors.removedInk.copy(alpha = 0.45f)),
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("cancel_recording_button"),
                                    shape = CircleShape
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Cancel recording",
                                        tint = RecruitTapeTokens.colors.removedInk,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = "Cancel",
                                        color = RecruitTapeTokens.colors.removedInk
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                            }

                            // Primary Start / Stop Button
                            Surface(
                                modifier = Modifier
                                    .size(72.dp)
                                    .scale(recordScale)
                                    .testTag(if (isActive) "stop_recording_button" else "start_recording_button"),
                                shape = CircleShape,
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    RecruitTapeTokens.colors.studioAccent
                                },
                                shadowElevation = 3.dp,
                                enabled = !isSaving,
                                onClick = {
                                    if (isActive) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.stopRecording(context)
                                    } else {
                                        requestPermissionsAndStart()
                                    }
                                }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (isSaving) {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (isActive) Icons.Default.Stop else Icons.Default.Mic,
                                            contentDescription = if (isActive) "Stop recording" else "Start recording",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }
                            }

                            if (isActive) {
                                Spacer(Modifier.width(14.dp))
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (telemetry.phase == RecordingPhase.PAUSED) {
                                            viewModel.resumeRecording(context)
                                        } else {
                                            viewModel.pauseRecording(context)
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 14.dp),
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
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(if (telemetry.phase == RecordingPhase.PAUSED) "Resume" else "Pause")
                                }
                            }
                        }
                    }
                }

                // Live Formatted Transcript Card filling the lower portion of the Record Screen
                LiveTranscriptPanel(
                    entries = telemetry.liveTranscriptLines,
                    isRecording = telemetry.phase == RecordingPhase.RECORDING,
                    isPaused = telemetry.phase == RecordingPhase.PAUSED,
                    isSpeechDetected = telemetry.isSpeechDetected,
                    liveEnabled = settings.liveTranscriptEnabled,
                    statusNote = telemetry.liveTranscriptStatus,
                    onToggleLive = { enabled -> viewModel.setLiveTranscriptEnabled(context, enabled) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }
}

@Composable
private fun LiveTranscriptPanel(
    entries: List<LiveTranscriptEntry>,
    isRecording: Boolean,
    isPaused: Boolean,
    isSpeechDetected: Boolean,
    liveEnabled: Boolean,
    statusNote: String?,
    onToggleLive: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(entries.size) {
        if (entries.isNotEmpty()) {
            listState.animateScrollToItem(entries.size - 1)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "liveCaptionPulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    Surface(
        modifier = modifier.testTag("live_transcript_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isRecording && liveEnabled) {
                RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.30f)
            } else {
                RecruitTapeTokens.colors.hairline
            }
        )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Card Header with Live ON/OFF Switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ClosedCaption,
                        contentDescription = null,
                        tint = if (isRecording && liveEnabled) {
                            RecruitTapeTokens.colors.studioAccent
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Live Transcript",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        val subtitle = when {
                            !liveEnabled -> "Paused to save battery"
                            isRecording -> statusNote ?: "Listening for speech…"
                            isPaused -> "Recording paused"
                            else -> "Formatted captions appear live as you talk"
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

            HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)

            if (entries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isRecording && liveEnabled) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .alpha(pulseAlpha)
                                        .background(RecruitTapeTokens.colors.studioAccent, CircleShape)
                                )
                                Text(
                                    text = if (isSpeechDetected) "Hearing speech—formatting line…" else (statusNote ?: "Listening for voices…"),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            Text(
                                text = "Spoken phrases appear here every few seconds. Full speaker separation runs after you tap Stop.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        } else if (!liveEnabled) {
                            Text(
                                text = "Live transcript is turned off",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Flip the switch above to see real-time formatted captions while recording.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            Text(
                                text = "Ready for your call or meeting",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Works with mobile phone calls (on Speaker), Zoom, Microsoft Teams, and in-person meetings. Spoken text appears formatted right here as you record.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(entries, key = { it.id }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("live_transcript_line_${entry.id}"),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                Text(
                                    text = formatDurationClock(entry.timestampMs),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = TelemetryMonoFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                            Text(
                                text = entry.text,
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (isRecording && liveEnabled) {
                        item(key = "live_listening_footer") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .alpha(pulseAlpha)
                                        .background(RecruitTapeTokens.colors.studioAccent, CircleShape)
                                )
                                Text(
                                    text = if (isSpeechDetected) "Capturing next phrase…" else "Listening…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
