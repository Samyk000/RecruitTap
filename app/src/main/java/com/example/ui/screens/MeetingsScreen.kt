package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.formatDurationClock
import com.example.data.MeetingEntity
import com.example.data.MeetingProcessingState
import com.example.ui.components.EditorialBadge
import com.example.ui.components.EditorialCard
import com.example.ui.components.EditorialMasthead
import com.example.ui.components.pressScale
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.viewmodel.MeetingsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeetingsScreen(
    viewModel: MeetingsViewModel,
    isExpandedWidth: Boolean,
    onNavigateToRecord: () -> Unit,
    onOpenLocalModelsSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val meetings by viewModel.meetings.collectAsStateWithLifecycle()
    val summarizedIds by viewModel.summarizedMeetingIds.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedMeetingId by viewModel.selectedMeetingId.collectAsStateWithLifecycle()

    var filterMode by rememberSaveable { mutableStateOf("ALL") }
    var pendingDelete by remember { mutableStateOf<MeetingEntity?>(null) }

    val filteredMeetings = remember(meetings, summarizedIds, filterMode) {
        when (filterMode) {
            "SUMMARIZED" -> meetings.filter { it.id in summarizedIds }
            "READY" -> meetings.filter { it.processingState == MeetingProcessingState.READY }
            "UNPROCESSED" -> meetings.filter { it.processingState != MeetingProcessingState.READY }
            else -> meetings
        }
    }

    if (pendingDelete != null) {
        val target = pendingDelete!!
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Recording?") },
            text = {
                Text("This permanently removes \"${target.title}\", its audio, transcript, and saved summary from your phone.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteMeeting(target.id)
                        pendingDelete = null
                    }
                ) {
                    Text("Delete", color = RecruitTapeTokens.colors.removedInk)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    val smoothAnimations = RecruitTapeTokens.prefs.smoothAnimations

    val listPane: @Composable (Modifier) -> Unit = { paneMod ->
        Column(modifier = paneMod.fillMaxSize()) {
            EditorialMasthead(
                eyebrow = "MEETING ARCHIVE · ${meetings.size} RECORDINGS",
                title = "Meetings"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = viewModel::updateSearchQuery,
                    placeholder = { Text("Search recordings…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("meetings_search_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = filterMode == "ALL",
                        onClick = { filterMode = "ALL" },
                        label = { Text("All (${meetings.size})") }
                    )
                    FilterChip(
                        selected = filterMode == "SUMMARIZED",
                        onClick = { filterMode = "SUMMARIZED" },
                        label = { Text("Summarized") }
                    )
                    FilterChip(
                        selected = filterMode == "READY",
                        onClick = { filterMode = "READY" },
                        label = { Text("Transcribed") }
                    )
                    FilterChip(
                        selected = filterMode == "UNPROCESSED",
                        onClick = { filterMode = "UNPROCESSED" },
                        label = { Text("Recorded") }
                    )
                }
            }

            if (filteredMeetings.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EditorialCard {
                        Icon(
                            imageVector = Icons.Outlined.MicNone,
                            contentDescription = null,
                            tint = RecruitTapeTokens.colors.studioAccent,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (meetings.isEmpty()) "No recordings yet" else "No matching meetings",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (meetings.isEmpty()) {
                                "Tap Record to capture your next team or hiring call. Your audio, transcripts, and structured summaries stay local on your phone."
                            } else {
                                "Try clearing your search or choosing another filter."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (meetings.isEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = onNavigateToRecord,
                                modifier = Modifier.testTag("empty_go_record_button")
                            ) {
                                Text("Start a Recording")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredMeetings, key = { it.id }) { meeting ->
                        MeetingArchiveCard(
                            meeting = meeting,
                            hasSummary = meeting.id in summarizedIds,
                            isSelected = meeting.id == selectedMeetingId,
                            onClick = { viewModel.selectMeeting(meeting.id) },
                            onDelete = { pendingDelete = meeting },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }
    }

    if (isExpandedWidth) {
        Row(modifier = modifier.fillMaxSize()) {
            listPane(Modifier.weight(0.42f))
            VerticalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
            Box(modifier = Modifier.weight(0.58f).fillMaxHeight()) {
                if (selectedMeetingId != null) {
                    MeetingDetailScreen(
                        viewModel = viewModel,
                        onBack = null,
                        onOpenLocalModelsSettings = onOpenLocalModelsSettings
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Outlined.AudioFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Select a meeting to view its transcript and summary",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    } else {
        AnimatedContent(
            targetState = selectedMeetingId,
            transitionSpec = {
                if (!smoothAnimations) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else if (targetState != null) {
                    // Opening detail: slide in gently from the right
                    (slideInHorizontally(tween(240)) { width -> width / 5 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(200)) { width -> -width / 10 } + fadeOut(tween(180)))
                } else {
                    // Returning to list: slide back to the right
                    (slideInHorizontally(tween(240)) { width -> -width / 10 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(200)) { width -> width / 5 } + fadeOut(tween(180)))
                }
            },
            label = "meetingsListDetailTransition",
            modifier = modifier.fillMaxSize()
        ) { activeId ->
            if (activeId != null) {
                MeetingDetailScreen(
                    viewModel = viewModel,
                    onBack = { viewModel.selectMeeting(null) },
                    onOpenLocalModelsSettings = onOpenLocalModelsSettings,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                listPane(Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun MeetingArchiveCard(
    meeting: MeetingEntity,
    hasSummary: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateLabel = remember(meeting.createdAt) {
        SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault()).format(Date(meeting.createdAt))
    }

    val (statusLabel, statusFg, statusBg) = when {
        meeting.processingState == MeetingProcessingState.TRANSCRIBING ||
            meeting.processingState == MeetingProcessingState.DIARIZING -> Triple(
            "PROCESSING",
            RecruitTapeTokens.colors.modifiedInk,
            RecruitTapeTokens.colors.modifiedContainer
        )
        meeting.processingState == MeetingProcessingState.ERROR -> Triple(
            "RETRY NEEDED",
            RecruitTapeTokens.colors.removedInk,
            RecruitTapeTokens.colors.removedContainer
        )
        hasSummary -> Triple(
            "SUMMARIZED",
            RecruitTapeTokens.colors.addedInk,
            RecruitTapeTokens.colors.addedContainer
        )
        meeting.processingState == MeetingProcessingState.READY -> Triple(
            "TRANSCRIBED",
            RecruitTapeTokens.colors.speakerColors.first().first,
            RecruitTapeTokens.colors.speakerColors.first().second
        )
        else -> Triple(
            "RECORDED",
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceVariant
        )
    }

    val cardInteraction = remember { MutableInteractionSource() }
    val isDark = RecruitTapeTokens.prefs.isDarkTheme
    val colors = RecruitTapeTokens.colors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(cardInteraction, pressedScale = 0.98f)
            .testTag("meeting_card_${meeting.id}"),
        shape = MaterialTheme.shapes.medium,
        color = when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer
            isDark -> MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
            else -> MaterialTheme.colorScheme.surface
        },
        border = if (isSelected) {
            BorderStroke(1.5.dp, colors.studioAccent)
        } else {
            BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(listOf(colors.glassBorderTop, colors.glassBorderBottom))
            )
        },
        shadowElevation = if (isDark) 0.dp else 2.dp,
        interactionSource = cardInteraction,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(start = 10.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Subtle left-edge status accent rail for instant visual scanning
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .fillMaxHeight()
                    .padding(vertical = 2.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(statusFg.copy(alpha = if (isSelected) 0.95f else 0.72f))
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = meeting.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete meeting",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorialBadge(
                        label = statusLabel,
                        contentColor = statusFg,
                        containerColor = statusBg,
                        mono = true
                    )
                    EditorialBadge(
                        label = formatDurationClock(meeting.durationMs),
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        mono = true
                    )
                }
            }
        }
    }
}
