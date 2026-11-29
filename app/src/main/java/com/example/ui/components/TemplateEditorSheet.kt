package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.SummaryTemplateEntity
import com.example.ui.theme.RecruitTapeTokens

private val DEFAULT_CUSTOM_SECTIONS = """
## Meeting Overview
2–3 sentence summary of the call.

## Key Details & Clarifications
- Important points and answers clarified by the team.

## Questions Asked & Answers
- Format as **Q:** question → **A:** answer.

## Next Steps
- Follow-ups and action items.
""".trimIndent()

/**
 * Meetily-style Summary Template Manager & Custom Markdown Template Editor.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplateManagerSheet(
    templates: List<SummaryTemplateEntity>,
    activeTemplateId: String,
    onSelectTemplate: (String) -> Unit,
    onSaveCustomTemplate: (existingId: String?, title: String, description: String, markdownSections: String) -> Unit,
    onDuplicateTemplate: (SummaryTemplateEntity) -> Unit,
    onDeleteCustomTemplate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editingMode by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var titleDraft by remember { mutableStateOf("") }
    var descDraft by remember { mutableStateOf("") }
    var sectionsDraft by remember { mutableStateOf(DEFAULT_CUSTOM_SECTIONS) }
    var validationError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!editingMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Summary Templates",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "Choose how AI organizes your meeting notes or create your own sections.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            editingId = null
                            titleDraft = ""
                            descDraft = ""
                            sectionsDraft = DEFAULT_CUSTOM_SECTIONS
                            validationError = null
                            editingMode = true
                        },
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("create_custom_template_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)

                templates.forEach { tpl ->
                    val isSelected = tpl.id == activeTemplateId
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) RecruitTapeTokens.colors.addedContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = if (isSelected) 1.4.dp else 1.dp,
                            color = if (isSelected) {
                                RecruitTapeTokens.colors.addedInk.copy(alpha = 0.5f)
                            } else {
                                RecruitTapeTokens.colors.hairline
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectTemplate(tpl.id)
                                onDismiss()
                            }
                            .testTag("template_item_${tpl.id}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = tpl.title,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    EditorialBadge(
                                        label = if (tpl.isBuiltIn) "BUILT-IN" else "CUSTOM",
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        mono = true
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected template",
                                        tint = RecruitTapeTokens.colors.addedInk,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = tpl.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            // Preview section headings
                            val headings = remember(tpl.markdownSections) {
                                tpl.markdownSections.lines()
                                    .map { it.trim() }
                                    .filter { it.startsWith("## ") }
                                    .map { it.removePrefix("## ").trim() }
                            }
                            if (headings.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = headings.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RecruitTapeTokens.colors.studioAccent
                                )
                            }

                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (tpl.isBuiltIn) {
                                    OutlinedButton(
                                        onClick = { onDuplicateTemplate(tpl) },
                                        modifier = Modifier.height(40.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Duplicate & Edit")
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            editingId = tpl.id
                                            titleDraft = tpl.title
                                            descDraft = tpl.description
                                            sectionsDraft = tpl.markdownSections
                                            validationError = null
                                            editingMode = true
                                        },
                                        modifier = Modifier.height(40.dp)
                                    ) {
                                        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Edit")
                                    }
                                    TextButton(
                                        onClick = { onDeleteCustomTemplate(tpl.id) },
                                        modifier = Modifier.height(40.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete template",
                                            tint = RecruitTapeTokens.colors.removedInk,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Delete", color = RecruitTapeTokens.colors.removedInk)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Custom Template Editor Form
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { editingMode = false }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to templates")
                    }
                    Text(
                        text = if (editingId == null) "Create Summary Template" else "Edit Template",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }

                if (!validationError.isNullOrBlank()) {
                    InlineStatusBanner(
                        message = validationError!!,
                        isError = true,
                        onDismiss = { validationError = null }
                    )
                }

                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it },
                    label = { Text("Template Name") },
                    placeholder = { Text("e.g. Engineering Hiring Brief") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("template_title_input")
                )

                OutlinedTextField(
                    value = descDraft,
                    onValueChange = { descDraft = it },
                    label = { Text("Short Description (optional)") },
                    placeholder = { Text("What this summary focuses on") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = sectionsDraft,
                    onValueChange = { sectionsDraft = it },
                    label = { Text("Markdown Sections & Instructions") },
                    supportingText = {
                        Text("Use ## Heading lines to define each section the AI should generate.")
                    },
                    minLines = 8,
                    maxLines = 14,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("template_sections_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { editingMode = false },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            if (titleDraft.trim().isEmpty()) {
                                validationError = "Enter a template name."
                                return@Button
                            }
                            if (sectionsDraft.trim().isEmpty()) {
                                validationError = "Add at least one ## section heading."
                                return@Button
                            }
                            onSaveCustomTemplate(editingId, titleDraft, descDraft, sectionsDraft)
                            editingMode = false
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_custom_template_button")
                    ) {
                        Text("Save Template")
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
