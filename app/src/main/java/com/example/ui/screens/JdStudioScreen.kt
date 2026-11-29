package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.formatDurationClock
import com.example.data.DiffChangeType
import com.example.data.DiffReviewStatus
import com.example.data.MeetingProcessingState
import com.example.data.RequirementDiffEntity
import com.example.engine.JdReportExporter
import com.example.ui.components.EditorialBadge
import com.example.ui.components.EditorialCard
import com.example.ui.components.EditorialMasthead
import com.example.ui.components.InlineStatusBanner
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.viewmodel.ExportFormatMode
import com.example.ui.viewmodel.JdStudioViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JdStudioScreen(
    viewModel: JdStudioViewModel,
    preselectedMeetingId: Long?,
    onJumpToMeeting: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val jds by viewModel.jobDescriptions.collectAsStateWithLifecycle()
    val meetings by viewModel.meetings.collectAsStateWithLifecycle()
    val selectedJdId by viewModel.selectedJdId.collectAsStateWithLifecycle()
    val detail by viewModel.detailState.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Diff Review, 1 = Original JD, 2 = Updated Preview
    var showPasteDialog by remember { mutableStateOf(false) }
    var editingDiff by remember { mutableStateOf<RequirementDiffEntity?>(null) }
    var chosenMeetingId by remember(preselectedMeetingId) { mutableStateOf(preselectedMeetingId) }
    var meetingMenuExpanded by remember { mutableStateOf(false) }
    var pendingExportMode by remember { mutableStateOf(ExportFormatMode.CLEAN_UPDATED_JD_MD) }

    LaunchedEffect(jds, selectedJdId) {
        if (selectedJdId == null && jds.isNotEmpty()) {
            viewModel.selectJd(jds.first().id)
        }
    }

    val transcribedMeetings = remember(meetings) {
        meetings.filter { it.processingState == MeetingProcessingState.READY }
    }
    LaunchedEffect(transcribedMeetings, preselectedMeetingId) {
        if (preselectedMeetingId != null) {
            chosenMeetingId = preselectedMeetingId
            selectedTab = 0
        } else if (chosenMeetingId == null && transcribedMeetings.isNotEmpty()) {
            chosenMeetingId = transcribedMeetings.first().id
        }
    }

    // Zero-permission SAF OpenDocument for .txt, .md, .pdf
    val openJdLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importJdFromUri(context, uri)
        }
    }

    // Zero-permission SAF CreateDocument for export
    val exportDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            val content = viewModel.buildExportContent(pendingExportMode)
            viewModel.writeExportToUri(context, uri, content)
        }
    }

    val updatedPreviewText by remember(detail.jd, detail.requirements, detail.diffs) {
        derivedStateOf {
            val jd = detail.jd ?: return@derivedStateOf ""
            JdReportExporter.buildUpdatedJdMarkdown(jd, detail.requirements, detail.diffs)
        }
    }

    // Paste JD Dialog
    if (showPasteDialog) {
        var titleDraft by remember { mutableStateOf("") }
        var teamDraft by remember { mutableStateOf("") }
        var bodyDraft by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text("Paste Job Description") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleDraft,
                        onValueChange = { titleDraft = it },
                        label = { Text("Role Title (optional)") },
                        placeholder = { Text("e.g. Senior Backend Engineer") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = teamDraft,
                        onValueChange = { teamDraft = it },
                        label = { Text("Team / Client (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bodyDraft,
                        onValueChange = { bodyDraft = it },
                        label = { Text("Original Job Description") },
                        placeholder = { Text("Paste sections: Must-Have Skills, Nice-to-Have, Responsibilities…") },
                        minLines = 6,
                        maxLines = 10,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paste_jd_body_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.createJdFromText(titleDraft, teamDraft, bodyDraft)
                        showPasteDialog = false
                    },
                    modifier = Modifier.testTag("save_pasted_jd_button")
                ) { Text("Parse & Save") }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Edit Diff Proposal Dialog
    editingDiff?.let { diff ->
        var textDraft by remember(diff.id) {
            mutableStateOf(diff.editedText?.takeIf { it.isNotBlank() } ?: diff.proposedText)
        }
        AlertDialog(
            onDismissRequest = { editingDiff = null },
            title = { Text("Edit Approved Requirement") },
            text = {
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = { textDraft = it },
                    label = { Text("Updated wording (${diff.section})") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.saveEditedDiff(diff.id, textDraft)
                    editingDiff = null
                }) { Text("Approve Edit") }
            },
            dismissButton = {
                TextButton(onClick = { editingDiff = null }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        EditorialMasthead(
            eyebrow = "RECRUITMENT INTELLIGENCE · ${jds.size} JDS",
            title = "JD Studio",
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = {
                            openJdLauncher.launch(arrayOf("text/plain", "text/markdown", "application/pdf", "*/*"))
                        },
                        modifier = Modifier.testTag("import_jd_file_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.UploadFile,
                            contentDescription = "Import JD file"
                        )
                    }
                    IconButton(
                        onClick = { showPasteDialog = true },
                        modifier = Modifier.testTag("paste_jd_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Paste new Job Description"
                        )
                    }
                }
            }
        )

        if (!detail.errorMessage.isNullOrBlank()) {
            InlineStatusBanner(
                message = detail.errorMessage!!,
                isError = true,
                onDismiss = viewModel::clearMessages,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        } else if (!detail.feedbackMessage.isNullOrBlank()) {
            InlineStatusBanner(
                message = detail.feedbackMessage!!,
                isError = false,
                onDismiss = viewModel::clearMessages,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        if (jds.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                EditorialCard {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = RecruitTapeTokens.colors.studioAccent,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Import your first Job Description",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Upload a .txt, .md, or .pdf document via Android's document picker or paste the original JD text. Then compare it against any transcribed intake call.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                openJdLauncher.launch(arrayOf("text/plain", "text/markdown", "application/pdf", "*/*"))
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Upload File")
                        }
                        OutlinedButton(
                            onClick = { showPasteDialog = true },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Paste Text")
                        }
                    }
                }
            }
            return
        }

        // JD Horizontal Selector Strip
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(jds, key = { it.id }) { jd ->
                FilterChip(
                    selected = jd.id == selectedJdId,
                    onClick = { viewModel.selectJd(jd.id) },
                    label = {
                        Text(
                            text = jd.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }

        val currentJd = detail.jd ?: return

        // Sub-tabs: Diff Review | Original JD | Updated & Export
        val approvedCount = detail.diffs.count {
            it.status == DiffReviewStatus.APPROVED || it.status == DiffReviewStatus.EDITED
        }
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Diff (${detail.diffs.size})") },
                modifier = Modifier.testTag("jd_tab_diff")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Original (${detail.requirements.size})") },
                modifier = Modifier.testTag("jd_tab_original")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Export ($approvedCount)") },
                modifier = Modifier.testTag("jd_tab_export")
            )
        }
        HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    // Meeting pairing & AI Analysis trigger card
                    item {
                        EditorialCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Compare With Intake Transcript",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                IconButton(
                                    onClick = { viewModel.deleteJd(currentJd.id) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete JD",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))

                            val chosenMeeting = meetings.firstOrNull { it.id == chosenMeetingId }
                            Box {
                                OutlinedButton(
                                    onClick = { meetingMenuExpanded = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("select_meeting_for_diff_button"),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(
                                        text = chosenMeeting?.title
                                            ?: if (transcribedMeetings.isEmpty()) {
                                                "No transcribed meetings yet"
                                            } else {
                                                "Select a transcribed meeting"
                                            },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                DropdownMenu(
                                    expanded = meetingMenuExpanded,
                                    onDismissRequest = { meetingMenuExpanded = false }
                                ) {
                                    meetings.forEach { m ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    "${m.title} (${if (m.processingState == MeetingProcessingState.READY) "Transcribed" else "Recorded"})"
                                                )
                                            },
                                            onClick = {
                                                chosenMeetingId = m.id
                                                meetingMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            Button(
                                onClick = {
                                    chosenMeetingId?.let { mId ->
                                        viewModel.runRecruitmentAnalysis(currentJd.id, mId)
                                    }
                                },
                                enabled = !detail.isAnalyzing && chosenMeetingId != null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("run_jd_diff_button")
                            ) {
                                if (detail.isAnalyzing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(detail.analysisStatus ?: "Analyzing…")
                                } else {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Generate Requirement Diff")
                                }
                            }
                        }
                    }

                    if (detail.diffs.isEmpty()) {
                        item {
                            EditorialCard(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                                Text(
                                    text = "No requirement diffs generated yet",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Select a transcribed intake meeting above and run Recruitment Analysis using your loaded local GGUF model or configured BYO endpoint.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(detail.diffs, key = { it.id }) { diff ->
                            RequirementDiffCard(
                                diff = diff,
                                onApprove = { viewModel.approveDiff(diff.id) },
                                onReject = { viewModel.rejectDiff(diff.id) },
                                onEdit = { editingDiff = diff },
                                onOpenEvidence = { onJumpToMeeting(diff.meetingId) }
                            )
                        }
                    }
                }

                1 -> {
                    // Original Parsed JD Sections
                    item {
                        EditorialCard {
                            Text(
                                text = currentJd.title,
                                style = MaterialTheme.typography.headlineMedium
                            )
                            if (currentJd.companyOrTeam.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = currentJd.companyOrTeam,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "SOURCE: ${currentJd.sourceFileName.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val grouped = detail.requirements.groupBy { it.section }
                    grouped.forEach { (section, items) ->
                        item {
                            EditorialCard {
                                Text(
                                    text = section,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Spacer(Modifier.height(8.dp))
                                items.forEach { req ->
                                    Row(
                                        modifier = Modifier.padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = "•",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = RecruitTapeTokens.colors.studioAccent,
                                            modifier = Modifier.padding(end = 8.dp)
                                        )
                                        Text(
                                            text = req.text,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // Live Updated JD Preview & Export Controls
                    item {
                        EditorialCard {
                            Text(
                                text = "Export Updated JD & Evidence",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Only Approved and Edited changes ($approvedCount of ${detail.diffs.size}) are merged into the clean JD below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(12.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ExportFormatMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = pendingExportMode == mode,
                                        onClick = { pendingExportMode = mode },
                                        label = { Text(mode.label) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        val safeName = currentJd.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(36)
                                        exportDocumentLauncher.launch("${safeName}_updated.${pendingExportMode.extension}")
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("export_save_file_button")
                                ) {
                                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Save File")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val payload = viewModel.buildExportContent(pendingExportMode)
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "${currentJd.title} — Updated JD")
                                            putExtra(Intent.EXTRA_TEXT, payload)
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share Updated JD"))
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("export_share_button")
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share")
                                }
                            }
                        }
                    }

                    item {
                        EditorialCard {
                            Text(
                                text = "LIVE UPDATED JD PREVIEW",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = updatedPreviewText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RequirementDiffCard(
    diff: RequirementDiffEntity,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onEdit: () -> Unit,
    onOpenEvidence: () -> Unit
) {
    val (typeFg, typeBg) = when (diff.changeType) {
        DiffChangeType.ADDED -> RecruitTapeTokens.colors.addedInk to RecruitTapeTokens.colors.addedContainer
        DiffChangeType.MODIFIED -> RecruitTapeTokens.colors.modifiedInk to RecruitTapeTokens.colors.modifiedContainer
        DiffChangeType.REMOVED -> RecruitTapeTokens.colors.removedInk to RecruitTapeTokens.colors.removedContainer
        else -> RecruitTapeTokens.colors.speakerColors[0]
    }
    val effectiveText = diff.editedText?.takeIf { it.isNotBlank() } ?: diff.proposedText
    val isApproved = diff.status == DiffReviewStatus.APPROVED || diff.status == DiffReviewStatus.EDITED
    val isRejected = diff.status == DiffReviewStatus.REJECTED

    EditorialCard(
        borderColor = when {
            isApproved -> RecruitTapeTokens.colors.addedInk.copy(alpha = 0.45f)
            isRejected -> RecruitTapeTokens.colors.hairline
            else -> RecruitTapeTokens.colors.hairlineStrong
        }
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EditorialBadge(label = diff.changeType, contentColor = typeFg, containerColor = typeBg, mono = true)
            EditorialBadge(
                label = diff.section,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
            EditorialBadge(
                label = diff.priority,
                contentColor = MaterialTheme.colorScheme.onBackground,
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
            if (diff.status != DiffReviewStatus.PENDING) {
                EditorialBadge(
                    label = diff.status,
                    contentColor = if (isApproved) RecruitTapeTokens.colors.addedInk else RecruitTapeTokens.colors.removedInk,
                    containerColor = if (isApproved) RecruitTapeTokens.colors.addedContainer else RecruitTapeTokens.colors.removedContainer,
                    mono = true
                )
            }
        }

        if (diff.originalText.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = diff.originalText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    textDecoration = TextDecoration.LineThrough
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = effectiveText,
            style = MaterialTheme.typography.bodyLarge,
            color = if (isRejected) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground
        )

        if (diff.evidenceQuote.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenEvidence)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FormatQuote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "\"${diff.evidenceQuote}\"",
                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${diff.evidenceSpeaker.ifBlank { "Transcript" }} · ${formatDurationClock(diff.evidenceTimestampMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onApprove,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("approve_diff_${diff.id}")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isApproved) "Approved" else "Approve")
            }
            OutlinedButton(
                onClick = onEdit,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("edit_diff_${diff.id}")
            ) {
                Icon(Icons.Outlined.Edit, contentDescription = "Edit requirement", modifier = Modifier.size(16.dp))
            }
            OutlinedButton(
                onClick = onReject,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("reject_diff_${diff.id}")
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Reject change",
                    tint = RecruitTapeTokens.colors.removedInk,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
