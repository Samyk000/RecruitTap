package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.RecordingPhase
import com.example.audio.formatDurationClock
import com.example.ui.components.EditorialBadge
import com.example.ui.components.EditorialCard
import com.example.ui.components.EditorialMasthead
import com.example.ui.components.InlineStatusBanner
import com.example.ui.components.LiveAcousticWaveformCanvas
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily
import com.example.ui.viewmodel.RecorderViewModel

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

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true
        if (micGranted) {
            permissionDeniedNote = null
            archivedToastMessage = null
            viewModel.startRecording(context)
        } else {
            permissionDeniedNote = "Microphone access is required to record your meeting."
        }
    }

    fun requestPermissionsAndStart() {
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            permissionDeniedNote = null
            archivedToastMessage = null
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            viewModel.startRecording(context)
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
        targetValue = if (telemetry.phase == RecordingPhase.RECORDING) 1.05f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "recordButtonScale"
    )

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
                RecordingPhase.RECORDING -> "RECORDING IN PROGRESS"
                RecordingPhase.PAUSED -> "RECORDING PAUSED"
                RecordingPhase.SAVING -> "SAVING RECORDING…"
                RecordingPhase.IDLE -> "MEETING RECORDER"
            },
            title = "RecruitTape",
            isLiveDotVisible = telemetry.phase == RecordingPhase.RECORDING,
            trailing = {
                if (!settings.showConsentChecklist) {
                    IconButton(
                        onClick = { viewModel.restoreConsentChecklist() },
                        modifier = Modifier.testTag("show_setup_guide_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                            contentDescription = "Show placement tip",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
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

                if (!archivedToastMessage.isNullOrBlank() && !isActive) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = RecruitTapeTokens.colors.addedContainer,
                        border = BorderStroke(1.dp, RecruitTapeTokens.colors.addedInk.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = archivedToastMessage!!,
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

                // Clean, Uncluttered Centerpiece Recording Deck
                EditorialCard(
                    borderColor = if (telemetry.phase == RecordingPhase.RECORDING) {
                        RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.45f)
                    } else {
                        RecruitTapeTokens.colors.hairline
                    }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        EditorialBadge(
                            label = when (telemetry.phase) {
                                RecordingPhase.RECORDING -> if (telemetry.isSpeechDetected) "CAPTURING VOICES" else "LISTENING"
                                RecordingPhase.PAUSED -> "PAUSED"
                                RecordingPhase.SAVING -> "SAVING…"
                                RecordingPhase.IDLE -> "READY TO RECORD"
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

                        Spacer(Modifier.height(22.dp))

                        // Clean Tabular Studio Clock
                        Text(
                            text = formatDurationClock(telemetry.elapsedMs),
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontFamily = TelemetryMonoFamily,
                                fontSize = 54.sp,
                                lineHeight = 58.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = if (isActive) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.testTag("recording_timer_text")
                        )

                        if (isActive && telemetry.bookmarkCount > 0) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "${telemetry.bookmarkCount} moment${if (telemetry.bookmarkCount == 1) "" else "s"} marked",
                                style = MaterialTheme.typography.labelSmall,
                                color = RecruitTapeTokens.colors.studioAccent
                            )
                        }

                        Spacer(Modifier.height(22.dp))

                        LiveAcousticWaveformCanvas(
                            bars = telemetry.waveformBars,
                            isRecording = telemetry.phase == RecordingPhase.RECORDING,
                            isSpeechDetected = telemetry.isSpeechDetected
                        )

                        Spacer(Modifier.height(28.dp))

                        // Transport Controls
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isActive) {
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (telemetry.phase == RecordingPhase.PAUSED) {
                                            viewModel.resumeRecording(context)
                                        } else {
                                            viewModel.pauseRecording(context)
                                        }
                                    },
                                    modifier = Modifier
                                        .height(52.dp)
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
                                        }
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (telemetry.phase == RecordingPhase.PAUSED) "Resume" else "Pause")
                                }
                                Spacer(Modifier.width(16.dp))
                            }

                            // Primary Start / Stop Button
                            Surface(
                                modifier = Modifier
                                    .size(84.dp)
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
                                            modifier = Modifier.size(28.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (isActive) Icons.Default.Stop else Icons.Default.Mic,
                                            contentDescription = if (isActive) "Stop recording" else "Start recording",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }
                                }
                            }

                            if (isActive) {
                                Spacer(Modifier.width(16.dp))
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.bookmarkMoment(context)
                                    },
                                    modifier = Modifier
                                        .height(52.dp)
                                        .testTag("bookmark_moment_button"),
                                    shape = CircleShape
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.BookmarkAdd,
                                        contentDescription = "Mark important moment"
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Mark")
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        Text(
                            text = when {
                                isSaving -> "Finishing your audio file…"
                                isActive -> "Keeps recording even if you lock your screen. Tap Stop when done."
                                else -> "Tap the button to start recording. You'll be able to process or archive when you stop."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }

                // Simple, Friendly Desk Tip (Dismissible)
                AnimatedVisibility(visible = settings.showConsentChecklist && !isActive) {
                    EditorialCard(containerColor = MaterialTheme.colorScheme.surface) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "For Best Audio Clarity",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            TextButton(
                                onClick = { viewModel.dismissConsentChecklist() },
                                modifier = Modifier.testTag("dismiss_consent_button")
                            ) {
                                Text("Hide")
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        QuickTipRow(
                            icon = Icons.Outlined.GraphicEq,
                            text = "Place your phone near your laptop speakers (without headphones) so everyone in the call is captured."
                        )
                        Spacer(Modifier.height(8.dp))
                        QuickTipRow(
                            icon = Icons.Outlined.RecordVoiceOver,
                            text = "Let participants know you're recording. Speakers are separated automatically after the call."
                        )
                        Spacer(Modifier.height(8.dp))
                        QuickTipRow(
                            icon = Icons.Outlined.Lock,
                            text = "Recordings stay private on your phone—no bots join your meeting."
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickTipRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = RecruitTapeTokens.colors.studioAccent,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
