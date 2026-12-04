package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Transcribe
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.PlaybackState
import com.example.audio.formatDurationClock
import com.example.data.SpeakerEntity
import com.example.data.SummaryTemplateEntity
import com.example.data.SummaryTemplateSeeder
import com.example.data.TranscriptSegmentEntity
import com.example.engine.ModelFitRecommendation
import com.example.engine.ModelFitTier
import com.example.ui.components.EditorialBadge
import com.example.ui.components.EditorialCard
import com.example.ui.components.InlineStatusBanner
import com.example.ui.components.MarkdownSummaryView
import com.example.ui.components.MorphingCopyButton
import com.example.ui.components.ShimmeringSummaryProgressBar
import com.example.ui.components.TemplateManagerSheet
import com.example.ui.components.VadPlaybackTimeline
import com.example.ui.components.pressScale
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily
import com.example.ui.viewmodel.MeetingDetailState
import com.example.ui.viewmodel.MeetingsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class MeetingDetailTab(val label: String) {
    TRANSCRIPT("Transcript"),
    SUMMARY("Summary")
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MeetingDetailScreen(
    viewModel: MeetingsViewModel,
    onBack: (() -> Unit)?,
    onOpenLocalModelsSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val detail by viewModel.detailState.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val templates by viewModel.summaryTemplates.collectAsStateWithLifecycle()
    val defaultTemplateId by viewModel.defaultTemplateId.collectAsStateWithLifecycle()
    val openSummaryTabNonce by viewModel.openSummaryTabNonce.collectAsStateWithLifecycle()
    val meeting = detail.meeting

    if (onBack != null) {
        BackHandler(onBack = onBack)
    }

    LaunchedEffect(meeting?.archiveFilePath) {
        meeting?.let { viewModel.loadAudioForMeeting(it) }
    }

    var activeTab by rememberSaveable(meeting?.id) { mutableStateOf(MeetingDetailTab.TRANSCRIPT) }
    LaunchedEffect(openSummaryTabNonce) {
        if (openSummaryTabNonce > 0) {
            activeTab = MeetingDetailTab.SUMMARY
        }
    }
    var selectedTemplateId by remember(meeting?.id, defaultTemplateId, detail.summary?.templateId) {
        mutableStateOf(detail.summary?.templateId ?: defaultTemplateId)
    }
    var showTemplateSheet by remember { mutableStateOf(false) }
    var copyFeedback by remember { mutableStateOf<String?>(null) }

    var editingSpeaker by remember { mutableStateOf<SpeakerEntity?>(null) }
    var reassigningSegment by remember { mutableStateOf<TranscriptSegmentEntity?>(null) }
    var editingSegmentText by remember { mutableStateOf<TranscriptSegmentEntity?>(null) }
    var renamingMeeting by remember { mutableStateOf(false) }

    if (meeting == null) {
        Box(
            modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
        return
    }

    val dateSubtitle = remember(meeting.createdAt, meeting.durationMs) {
        val d = SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault()).format(Date(meeting.createdAt))
        "$d · ${formatDurationClock(meeting.durationMs)}"
    }
    val palette = RecruitTapeTokens.colors.speakerColors

    // Dialogs
    if (renamingMeeting) {
        var titleDraft by remember(meeting.title) { mutableStateOf(meeting.title) }
        AlertDialog(
            onDismissRequest = { renamingMeeting = false },
            title = { Text("Rename Meeting") },
            text = {
                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it },
                    label = { Text("Meeting title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.renameMeeting(meeting.id, titleDraft)
                    renamingMeeting = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renamingMeeting = false }) { Text("Cancel") }
            }
        )
    }

    editingSpeaker?.let { spk ->
        var nameDraft by remember(spk.id) { mutableStateOf(spk.displayName) }
        var roleDraft by remember(spk.id) { mutableStateOf(spk.roleTag) }
        AlertDialog(
            onDismissRequest = { editingSpeaker = null },
            title = { Text("Name Speaker") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Updating this label renames ${spk.displayName} across the whole transcript and future summaries.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it },
                        label = { Text("Name") },
                        placeholder = { Text("e.g. Alex, Priya, Hiring Manager") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = roleDraft,
                        onValueChange = { roleDraft = it },
                        label = { Text("Role or Note (optional)") },
                        placeholder = { Text("e.g. Hiring Manager, Tech Lead, Me") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Hiring Manager", "Me", "Team Member").forEach { quick ->
                            FilterChip(
                                selected = nameDraft == quick,
                                onClick = { nameDraft = quick },
                                label = { Text(quick) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.renameSpeaker(meeting.id, spk.speakerKey, nameDraft, roleDraft)
                    editingSpeaker = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingSpeaker = null }) { Text("Cancel") }
            }
        )
    }

    reassigningSegment?.let { seg ->
        var newSpeakerDraft by remember(seg.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reassigningSegment = null },
            title = { Text(if (seg.speakerKey.isBlank()) "Tag Speaker (Optional)" else "Change Speaker Tag") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "[${formatDurationClock(seg.startMs)}] \"${seg.text.take(90)}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (detail.speakers.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            detail.speakers.forEach { spk ->
                                val pair = palette[spk.colorIndex % palette.size]
                                val isCurrent = seg.speakerKey == spk.speakerKey
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.reassignSegmentSpeaker(seg.id, spk.speakerKey)
                                            reassigningSegment = null
                                        },
                                    shape = MaterialTheme.shapes.small,
                                    color = if (isCurrent) pair.second else MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, pair.first.copy(alpha = 0.40f))
                                ) {
                                    Text(
                                        text = "${spk.displayName}${if (spk.roleTag.isNotBlank()) " · ${spk.roleTag}" else ""}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = pair.first,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = newSpeakerDraft,
                        onValueChange = { newSpeakerDraft = it },
                        label = { Text("New speaker name") },
                        placeholder = { Text("e.g. Me, Alex, Hiring Manager") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_speaker_name_input")
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Me", "Hiring Manager", "Candidate").forEach { quick ->
                            FilterChip(
                                selected = newSpeakerDraft.equals(quick, ignoreCase = true),
                                onClick = { newSpeakerDraft = quick },
                                label = { Text(quick) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newSpeakerDraft.trim().isNotEmpty(),
                    onClick = {
                        viewModel.addManualSpeakerAndAssign(
                            meetingId = meeting.id,
                            segmentId = seg.id,
                            displayName = newSpeakerDraft
                        )
                        reassigningSegment = null
                    }
                ) { Text("Tag") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (seg.speakerKey.isNotBlank()) {
                        TextButton(
                            onClick = {
                                viewModel.clearSegmentSpeaker(meeting.id, seg.id)
                                reassigningSegment = null
                            }
                        ) {
                            Text("Remove tag", color = RecruitTapeTokens.colors.removedInk)
                        }
                    }
                    TextButton(onClick = { reassigningSegment = null }) { Text("Cancel") }
                }
            }
        )
    }

    editingSegmentText?.let { seg ->
        var textDraft by remember(seg.id) { mutableStateOf(seg.text) }
        AlertDialog(
            onDismissRequest = { editingSegmentText = null },
            title = { Text("Edit Transcript Line") },
            text = {
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = { textDraft = it },
                    label = { Text("Spoken text") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.updateSegmentText(seg.id, textDraft)
                    editingSegmentText = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingSegmentText = null }) { Text("Cancel") }
            }
        )
    }

    if (showTemplateSheet) {
        TemplateManagerSheet(
            templates = templates,
            activeTemplateId = selectedTemplateId,
            onSelectTemplate = { tplId ->
                selectedTemplateId = tplId
                viewModel.selectDefaultTemplate(tplId)
            },
            onSaveCustomTemplate = { existingId, title, desc, sections ->
                viewModel.saveCustomTemplate(existingId, title, desc, sections) { savedId ->
                    selectedTemplateId = savedId
                }
            },
            onDuplicateTemplate = { source ->
                viewModel.duplicateTemplate(source) { copy ->
                    selectedTemplateId = copy.id
                }
            },
            onDeleteCustomTemplate = { tplId ->
                viewModel.deleteCustomTemplate(tplId)
            },
            onDismiss = { showTemplateSheet = false }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Editorial Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("meeting_detail_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to meetings")
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { renamingMeeting = true }
                    .padding(horizontal = 6.dp)
            ) {
                Text(
                    text = dateSubtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = meeting.title,
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { renamingMeeting = true }) {
                Icon(Icons.Outlined.Edit, contentDescription = "Rename meeting")
            }
        }
        HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)

        // Compact Audio Player Strip
        Surface(
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth()
        ) {
            CompactAudioPlayerBar(
                detail = detail,
                playback = playback,
                onTogglePlay = viewModel::togglePlayPause,
                onSeek = { ms -> viewModel.seekTo(ms, autoPlay = false) },
                onCycleSpeed = viewModel::cyclePlaybackSpeed
            )
        }
        HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)

        // Segmented Switcher: Transcript | Summary
        val detailSegColors = SegmentedButtonDefaults.colors(
            activeContainerColor = RecruitTapeTokens.colors.studioAccentContainer,
            activeContentColor = RecruitTapeTokens.colors.studioAccent,
            activeBorderColor = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.55f),
            inactiveContainerColor = MaterialTheme.colorScheme.surface,
            inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            inactiveBorderColor = RecruitTapeTokens.colors.hairline
        )
        Surface(
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth()
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                MeetingDetailTab.entries.forEachIndexed { idx, tab ->
                    val label = when (tab) {
                        MeetingDetailTab.TRANSCRIPT -> if (detail.transcript.isNotEmpty()) {
                            "Transcript (${detail.transcript.size})"
                        } else {
                            "Transcript"
                        }
                        MeetingDetailTab.SUMMARY -> if (detail.summary != null) {
                            "Summary · Ready"
                        } else {
                            "Summary"
                        }
                    }
                    SegmentedButton(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        shape = SegmentedButtonDefaults.itemShape(idx, MeetingDetailTab.entries.size),
                        colors = detailSegColors,
                        modifier = Modifier.testTag("meeting_tab_${tab.name.lowercase()}")
                    ) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)

        val smooth = RecruitTapeTokens.prefs.smoothAnimations
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                if (!smooth) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val slideDir = if (forward) 1 else -1
                    (slideInHorizontally(tween(180)) { width -> slideDir * (width / 14) } +
                        fadeIn(tween(170))) togetherWith
                        (slideOutHorizontally(tween(140)) { width -> -slideDir * (width / 16) } +
                            fadeOut(tween(130)))
                }
            },
            label = "meetingDetailTabTransition",
            modifier = Modifier.weight(1f)
        ) { tab ->
            when (tab) {
                MeetingDetailTab.TRANSCRIPT -> TranscriptTabContent(
                    detail = detail,
                    playback = playback,
                    onProcess = { viewModel.processMeeting(meeting.id) },
                    onCancelProcess = viewModel::cancelProcessing,
                    onSwitchToSummary = { activeTab = MeetingDetailTab.SUMMARY },
                    onEditSpeaker = { editingSpeaker = it },
                    onReassignSegment = { reassigningSegment = it },
                    onEditSegmentText = { editingSegmentText = it },
                    onSeekPlay = { ms -> viewModel.seekTo(ms, autoPlay = true) }
                )

                MeetingDetailTab.SUMMARY -> SummaryTabContent(
                    detail = detail,
                    templates = templates,
                    selectedTemplateId = selectedTemplateId,
                    copyFeedback = copyFeedback,
                    onDismissCopyFeedback = { copyFeedback = null },
                    onSelectTemplate = { tplId ->
                        selectedTemplateId = tplId
                        viewModel.selectDefaultTemplate(tplId)
                    },
                    onManageTemplates = { showTemplateSheet = true },
                    onApplyModelFit = { rec ->
                        viewModel.applyModelFitRecommendation(
                            recommendation = rec,
                            onOpenLocalModelsSettings = onOpenLocalModelsSettings
                        )
                    },
                    onGenerateSummary = { viewModel.generateSummary(meeting.id, selectedTemplateId) },
                    onCancelSummary = viewModel::cancelSummarization,
                    onDismissSummaryError = viewModel::clearSummaryError,
                    onGoTranscribeFirst = {
                        activeTab = MeetingDetailTab.TRANSCRIPT
                        if (!detail.isProcessing) viewModel.processMeeting(meeting.id)
                    },
                    onCopyNotes = {
                        val md = detail.summary?.markdownContent ?: return@SummaryTabContent
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("${meeting.title} Summary", md))
                        copyFeedback = "Copied meeting summary to clipboard."
                    },
                    onShareNotes = {
                        val exportMd = viewModel.buildExportMarkdown(detail)
                        if (exportMd.isNotBlank()) {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "${meeting.title} — Meeting Notes")
                                putExtra(Intent.EXTRA_TEXT, exportMd)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share Meeting Notes"))
                        }
                    },
                    onTimestampClick = { ms -> viewModel.seekTo(ms, autoPlay = true) }
                )
            }
        }
    }
}

@Composable
private fun CompactAudioPlayerBar(
    detail: MeetingDetailState,
    playback: PlaybackState,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onCycleSpeed: () -> Unit
) {
    val totalMs = playback.durationMs.coerceAtLeast(detail.meeting?.durationMs ?: 0L)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VadPlaybackTimeline(
            durationMs = totalMs,
            positionMs = playback.positionMs,
            vadSegments = detail.vadSegments,
            onSeek = onSeek
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${formatDurationClock(playback.positionMs)} / ${formatDurationClock(totalMs)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = TelemetryMonoFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = { onSeek((playback.positionMs - 10_000L).coerceAtLeast(0L)) }) {
                    Icon(Icons.Default.Replay10, contentDescription = "Rewind 10 seconds")
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("playback_play_pause_button"),
                    onClick = onTogglePlay
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playback.isPlaying) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
                IconButton(onClick = { onSeek(playback.positionMs + 10_000L) }) {
                    Icon(Icons.Default.Forward10, contentDescription = "Forward 10 seconds")
                }
            }
            OutlinedButton(
                onClick = onCycleSpeed,
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                Text(
                    text = "${playback.playbackSpeed}x",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = TelemetryMonoFamily)
                )
            }
        }
        if (!playback.error.isNullOrBlank()) {
            Text(
                text = playback.error,
                style = MaterialTheme.typography.bodySmall,
                color = RecruitTapeTokens.colors.removedInk
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TranscriptTabContent(
    detail: MeetingDetailState,
    playback: PlaybackState,
    onProcess: () -> Unit,
    onCancelProcess: () -> Unit,
    onSwitchToSummary: () -> Unit,
    onEditSpeaker: (SpeakerEntity) -> Unit,
    onReassignSegment: (TranscriptSegmentEntity) -> Unit,
    onEditSegmentText: (TranscriptSegmentEntity) -> Unit,
    onSeekPlay: (Long) -> Unit
) {
    val meeting = detail.meeting ?: return
    val speakerMap = remember(detail.speakers) { detail.speakers.associateBy { it.speakerKey } }
    val palette = RecruitTapeTokens.colors.speakerColors

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Transcription Control Card (centered heading & actions for both initial and ready states)
        item {
            EditorialCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Transcribe,
                            contentDescription = null,
                            tint = RecruitTapeTokens.colors.studioAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (detail.transcript.isEmpty()) "Transcribe Meeting" else "Transcript Ready",
                            style = MaterialTheme.typography.titleSmall,
                            textAlign = TextAlign.Center
                        )
                        if (detail.isProcessing) {
                            Spacer(Modifier.width(10.dp))
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = detail.liveStatusMessage
                            ?: if (detail.transcript.isEmpty()) {
                                "Convert this recording into a clean, timestamped transcript."
                            } else if (detail.speakers.isEmpty()) {
                                "${detail.transcript.size} segment${if (detail.transcript.size == 1) "" else "s"} ready · optionally tap any line to tag a speaker."
                            } else {
                                "${detail.transcript.size} segments · ${detail.speakers.size} speaker${if (detail.speakers.size == 1) "" else "s"} tagged."
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (detail.isProcessing && detail.isLocalProcessing) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Running locally on device — phone may slow down briefly.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("transcript_local_slowdown_notice")
                        )
                    }

                    if (!meeting.errorMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(10.dp))
                        InlineStatusBanner(message = meeting.errorMessage, isError = true, onDismiss = {})
                    }

                    Spacer(Modifier.height(14.dp))
                    when {
                        detail.isProcessing -> {
                            OutlinedButton(
                                onClick = onCancelProcess,
                                modifier = Modifier
                                    .height(48.dp)
                                    .widthIn(min = 140.dp)
                            ) {
                                Text("Cancel")
                            }
                        }

                        detail.transcript.isEmpty() -> {
                            Button(
                                onClick = onProcess,
                                contentPadding = PaddingValues(horizontal = 24.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("process_meeting_button")
                            ) {
                                Text(
                                    text = "Transcribe Audio",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        else -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = onProcess,
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("process_meeting_button")
                                ) {
                                    Text(
                                        text = "Re-Transcribe",
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                Button(
                                    onClick = onSwitchToSummary,
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("go_to_summary_tab_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (detail.summary == null) "Summarize Call" else "View Summary",
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Manually Tagged Speakers Directory (shown only when user has tagged >= 1 speaker)
        if (detail.speakers.isNotEmpty()) {
            item {
                EditorialCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Groups,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Tagged Speakers (${detail.speakers.size}) — Tap to Rename",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Tap any speaker to edit their name or role. Tap a line's speaker tag below to reassign or clear it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        detail.speakers.forEach { spk ->
                            val (fg, bg) = palette[spk.colorIndex % palette.size]
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = bg,
                                border = BorderStroke(1.dp, fg.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .clickable { onEditSpeaker(spk) }
                                    .testTag("speaker_chip_${spk.speakerKey}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = spk.displayName, style = MaterialTheme.typography.labelLarge, color = fg)
                                    if (spk.roleTag.isNotBlank()) {
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "· ${spk.roleTag}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = fg.copy(alpha = 0.78f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Clean Chronological Transcript Segments (with optional manual speaker tag)
        items(detail.transcript, key = { it.id }) { segment ->
            val hasSpeakerTag = segment.speakerKey.isNotBlank()
            val speaker = if (hasSpeakerTag) speakerMap[segment.speakerKey] else null
            val (spkFg, spkBg) = palette[(speaker?.colorIndex ?: 0) % palette.size]
            val isPlayingNow = playback.positionMs in segment.startMs..segment.endMs

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("transcript_segment_${segment.id}"),
                shape = MaterialTheme.shapes.medium,
                color = if (isPlayingNow) {
                    RecruitTapeTokens.colors.studioAccentContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isPlayingNow) {
                        RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.45f)
                    } else {
                        RecruitTapeTokens.colors.hairline
                    }
                )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable { onSeekPlay(segment.startMs) }
                            ) {
                                Text(
                                    text = formatDurationClock(segment.startMs),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = TelemetryMonoFamily,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }
                            if (hasSpeakerTag) {
                                EditorialBadge(
                                    label = speaker?.displayName?.takeIf { it.isNotBlank() } ?: segment.speakerKey,
                                    contentColor = spkFg,
                                    containerColor = spkBg,
                                    modifier = Modifier.clickable { onReassignSegment(segment) }
                                )
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairline),
                                    modifier = Modifier
                                        .clickable { onReassignSegment(segment) }
                                        .testTag("tag_speaker_chip_${segment.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "Tag speaker",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        IconButton(
                            onClick = { onEditSegmentText(segment) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Edit transcript line",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = segment.text,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = if (isPlayingNow) FontWeight.Medium else FontWeight.Normal,
                            lineHeight = 23.sp
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.clickable { onSeekPlay(segment.startMs) }
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryTabContent(
    detail: MeetingDetailState,
    templates: List<SummaryTemplateEntity>,
    selectedTemplateId: String,
    copyFeedback: String?,
    onDismissCopyFeedback: () -> Unit,
    onSelectTemplate: (String) -> Unit,
    onManageTemplates: () -> Unit,
    onApplyModelFit: (ModelFitRecommendation) -> Unit,
    onGenerateSummary: () -> Unit,
    onCancelSummary: () -> Unit,
    onDismissSummaryError: () -> Unit,
    onGoTranscribeFirst: () -> Unit,
    onCopyNotes: () -> Unit,
    onShareNotes: () -> Unit,
    onTimestampClick: (Long) -> Unit
) {
    val activeTemplate = templates.firstOrNull { it.id == selectedTemplateId } ?: templates.firstOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!copyFeedback.isNullOrBlank()) {
            item {
                InlineStatusBanner(
                    message = copyFeedback,
                    isError = false,
                    onDismiss = onDismissCopyFeedback
                )
            }
        }

        if (!detail.summaryError.isNullOrBlank()) {
            item {
                InlineStatusBanner(
                    message = detail.summaryError,
                    isError = true,
                    onDismiss = onDismissSummaryError
                )
            }
        }

        // Minimal, quiet auto-dismissing pill when generation is canceled
        item {
            AnimatedVisibility(
                visible = !detail.summaryNotice.isNullOrBlank(),
                enter = fadeIn(tween(180)) + expandVertically(tween(180)),
                exit = fadeOut(tween(220)) + shrinkVertically(tween(200))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairline),
                        modifier = Modifier.testTag("summary_cancel_notice_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = detail.summaryNotice.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // No Template Summary Control Card (with optional collapsible Templates drawer)
        item {
            val isNoTemplate = selectedTemplateId == SummaryTemplateSeeder.AUTO_SMART_TEMPLATE_ID || activeTemplate == null
            var templatesExpanded by rememberSaveable { mutableStateOf(!isNoTemplate) }

            EditorialCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RecruitTapeTokens.colors.studioAccentContainer,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isNoTemplate) Icons.Default.AutoAwesome else Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = RecruitTapeTokens.colors.studioAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (isNoTemplate) "No Template" else activeTemplate!!.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isNoTemplate) "Natural conversation summary" else "Template active",
                                style = MaterialTheme.typography.labelSmall,
                                color = RecruitTapeTokens.colors.studioAccent
                            )
                        }
                    }

                    // Compact toggle chip to reveal optional templates cleanly
                    val toggleInteraction = remember { MutableInteractionSource() }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (templatesExpanded || !isNoTemplate) {
                            RecruitTapeTokens.colors.studioAccentContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (templatesExpanded || !isNoTemplate) {
                                RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.5f)
                            } else {
                                RecruitTapeTokens.colors.hairlineStrong
                            }
                        ),
                        interactionSource = toggleInteraction,
                        onClick = { templatesExpanded = !templatesExpanded },
                        modifier = Modifier
                            .height(36.dp)
                            .pressScale(toggleInteraction)
                            .testTag("toggle_templates_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = null,
                                tint = if (templatesExpanded || !isNoTemplate) {
                                    RecruitTapeTokens.colors.studioAccent
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (templatesExpanded) "Hide Templates" else "Templates",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (templatesExpanded || !isNoTemplate) {
                                    RecruitTapeTokens.colors.studioAccent
                                } else {
                                    MaterialTheme.colorScheme.onBackground
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (isNoTemplate) {
                        "No Template means the AI will give the summary of the conversation."
                    } else {
                        activeTemplate!!.description
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Collapsible Optional Templates Picker
                AnimatedVisibility(
                    visible = templatesExpanded,
                    enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                    exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                        Spacer(Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "MODE OR OPTIONAL TEMPLATE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = onManageTemplates,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("manage_templates_button")
                            ) {
                                Text("Edit / New", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        // No Template chip + all built-in/custom templates in a clean 2-column grid
                        val modeOptions = buildList<Pair<String, String>> {
                            add(SummaryTemplateSeeder.AUTO_SMART_TEMPLATE_ID to "No Template")
                            templates.forEach { add(it.id to it.title) }
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            modeOptions.chunked(2).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowItems.forEach { (optionId, optionTitle) ->
                                        val isSelected = optionId == selectedTemplateId ||
                                            (optionId == SummaryTemplateSeeder.AUTO_SMART_TEMPLATE_ID && isNoTemplate)
                                        val interaction = remember { MutableInteractionSource() }
                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp)
                                                .pressScale(interaction)
                                                .testTag("summary_template_chip_$optionId"),
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isSelected) {
                                                RecruitTapeTokens.colors.studioAccentContainer
                                            } else {
                                                MaterialTheme.colorScheme.background
                                            },
                                            border = BorderStroke(
                                                width = if (isSelected) 1.5.dp else 1.dp,
                                                color = if (isSelected) {
                                                    RecruitTapeTokens.colors.studioAccent
                                                } else {
                                                    RecruitTapeTokens.colors.hairlineStrong
                                                }
                                            ),
                                            interactionSource = interaction,
                                            onClick = { onSelectTemplate(optionId) }
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center,
                                                modifier = Modifier.padding(horizontal = 8.dp)
                                            ) {
                                                if (optionId == SummaryTemplateSeeder.AUTO_SMART_TEMPLATE_ID) {
                                                    Icon(
                                                        imageVector = Icons.Default.AutoAwesome,
                                                        contentDescription = null,
                                                        tint = if (isSelected) {
                                                            RecruitTapeTokens.colors.studioAccent
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Spacer(Modifier.width(5.dp))
                                                }
                                                Text(
                                                    text = optionTitle,
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                                    ),
                                                    color = if (isSelected) {
                                                        RecruitTapeTokens.colors.studioAccent
                                                    } else {
                                                        MaterialTheme.colorScheme.onBackground
                                                    },
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                    if (rowItems.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                // Compact duration-based Model Fit badge + one-tap switch (once transcribed)
                val modelFit = detail.modelFit
                if (modelFit != null && !detail.isSummarizing) {
                    Spacer(Modifier.height(10.dp))
                    CompactModelFitBadge(
                        recommendation = modelFit,
                        onActionClick = { onApplyModelFit(modelFit) }
                    )
                }

                Spacer(Modifier.height(14.dp))

                when {
                    detail.transcript.isEmpty() -> {
                        Button(
                            onClick = onGoTranscribeFirst,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("Transcribe Audio First")
                        }
                    }

                    detail.isSummarizing -> {
                        val rawProgress = detail.summaryProgress.coerceIn(0.01f, 0.99f)
                        val animatedBarProgress by animateFloatAsState(
                            targetValue = rawProgress,
                            animationSpec = tween(durationMillis = 260),
                            label = "summarySyncedBarProgress"
                        )
                        val exactPercent = (animatedBarProgress * 100f).roundToInt().coerceIn(1, 99)
                        val etaLabel = detail.summaryEtaSeconds?.takeIf { it > 0 }?.let { sec ->
                            if (sec < 60) "~${sec}s left" else "~${sec / 60}m ${sec % 60}s left"
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("summary_progress_panel")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = detail.summaryStatusMessage ?: "Reading transcript…",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val subMeta = buildString {
                                            if (etaLabel != null) append(etaLabel)
                                            if (detail.isLocalSummarizing) {
                                                if (isNotEmpty()) append(" · ")
                                                append("On-device AI")
                                            }
                                        }
                                        if (subMeta.isNotEmpty()) {
                                            Text(
                                                text = subMeta,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.testTag("summary_local_slowdown_notice")
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = RecruitTapeTokens.colors.studioAccentContainer,
                                        border = BorderStroke(
                                            width = 1.dp,
                                            color = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.40f)
                                        ),
                                        modifier = Modifier.testTag("summary_progress_readout")
                                    ) {
                                        Text(
                                            text = "$exactPercent%",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = TelemetryMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = RecruitTapeTokens.colors.studioAccent,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                ShimmeringSummaryProgressBar(
                                    progress = animatedBarProgress,
                                    isIndeterminate = false,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("summary_progress_bar")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (detail.isLocalSummarizing) {
                                            "Phone may slow briefly while generating"
                                        } else {
                                            "Formatting structured notes…"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = onCancelSummary,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                        modifier = Modifier
                                            .height(34.dp)
                                            .testTag("cancel_summary_button")
                                    ) {
                                        Text(
                                            text = "Cancel",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        Button(
                            onClick = onGenerateSummary,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RecruitTapeTokens.colors.studioAccent,
                                contentColor = RecruitTapeTokens.colors.onStudioAccent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("generate_summary_button")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            val btnText = when {
                                detail.summary == null -> "Generate Summary"
                                isNoTemplate -> "Regenerate Summary"
                                else -> "Regenerate with Template"
                            }
                            Text(btnText)
                        }
                    }
                }
            }
        }

        // Clean complete-reveal area: compact fluid wave card stands alone while generating -> full summary card at 100%
        item(key = "summary_content_stage") {
            val smooth = RecruitTapeTokens.prefs.smoothAnimations
            AnimatedContent(
                targetState = Triple(detail.isSummarizing, detail.summary, detail.transcript.isNotEmpty()),
                transitionSpec = {
                    if (!smooth) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        fadeIn(tween(240)) togetherWith fadeOut(tween(150))
                    }
                },
                label = "summaryCompleteReveal"
            ) { (isSummarizing, summary, hasTranscript) ->
                when {
                    isSummarizing -> {
                        Spacer(Modifier.height(0.dp))
                    }

                    summary != null -> {
                        EditorialCard(containerColor = MaterialTheme.colorScheme.surface) {
                            // Meetily-inspired top metadata & quick-action toolbar
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                FlowRow(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    EditorialBadge(
                                        label = summary.templateTitle.uppercase(),
                                        contentColor = RecruitTapeTokens.colors.studioAccent,
                                        containerColor = RecruitTapeTokens.colors.studioAccentContainer,
                                        mono = true
                                    )
                                    EditorialBadge(
                                        label = summary.modelUsed,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        mono = true
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = onCopyNotes,
                                        modifier = Modifier.testTag("top_copy_summary_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentCopy,
                                            contentDescription = "Copy summary",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = onShareNotes,
                                        modifier = Modifier.testTag("top_share_summary_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Share,
                                            contentDescription = "Share summary",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            val hasTimestamps = remember(summary.markdownContent) {
                                Regex("""\[\d{1,2}:\d{2}(?::\d{2})?]""").containsMatchIn(summary.markdownContent)
                            }
                            if (hasTimestamps) {
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = RecruitTapeTokens.colors.studioAccent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Tap any timestamp to jump straight to that moment",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))
                            MarkdownSummaryView(
                                markdown = summary.markdownContent,
                                onTimestampClick = onTimestampClick
                            )

                            Spacer(Modifier.height(18.dp))
                            HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                            Spacer(Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MorphingCopyButton(
                                    onCopy = onCopyNotes,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("copy_summary_button")
                                )
                                Button(
                                    onClick = onShareNotes,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .testTag("share_summary_button")
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share / Export")
                                }
                            }
                        }
                    }

                    hasTranscript -> {
                        EditorialCard {
                            Text(
                                text = "Ready to summarize",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Tap Generate Summary above to turn this transcript into clean, structured notes using your chosen template.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    else -> {
                        Spacer(Modifier.height(1.dp))
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun CompactModelFitBadge(
    recommendation: ModelFitRecommendation,
    onActionClick: () -> Unit
) {
    val colors = RecruitTapeTokens.colors
    val isOptimal = recommendation.tier == ModelFitTier.OPTIMAL
    val tint = if (isOptimal) colors.studioAccent else colors.modifiedInk
    val container = if (isOptimal) {
        colors.studioAccentContainer.copy(alpha = 0.72f)
    } else {
        colors.modifiedContainer.copy(alpha = 0.80f)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = container,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.34f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("model_fit_suggestion_badge")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isOptimal) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = recommendation.badgeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = TelemetryMonoFamily,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = tint
                )
                Text(
                    text = recommendation.detailMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            if (!recommendation.actionLabel.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = tint,
                    onClick = onActionClick,
                    modifier = Modifier.testTag("model_fit_switch_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SwapHoriz,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = recommendation.actionLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.surface,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
