package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.formatFileSize
import com.example.data.AppSettings
import com.example.data.InferenceEngineMode
import com.example.data.LocalModelEntity
import com.example.data.ModelStatus
import com.example.engine.DeviceHardwareProfile
import com.example.engine.HardwareInspector
import com.example.engine.ModelCompatibility
import com.example.engine.ModelFitAdvisor
import com.example.engine.OpenRouterModelOption
import com.example.ui.components.ByoSingleLinePresetRow
import com.example.ui.components.CollapsibleBaseUrlSection
import com.example.ui.components.EditorialBadge
import com.example.ui.components.EditorialCard
import com.example.ui.components.MorphingDownloadButton
import com.example.ui.components.OpenRouterModelBrowserPanel
import com.example.ui.components.isOpenRouterBaseUrl
import com.example.ui.theme.RecruitTapeTokens

@Composable
internal fun LocalModelsTab(
    voiceModels: List<LocalModelEntity>,
    llmModels: List<LocalModelEntity>,
    settings: AppSettings,
    effectiveVoiceId: String,
    effectiveLlmId: String,
    hardware: DeviceHardwareProfile?,
    onDownload: (LocalModelEntity) -> Unit,
    onPause: (String) -> Unit,
    onSelectModel: (LocalModelEntity) -> Unit,
    onDelete: (LocalModelEntity) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SettingsSectionHeading(
                icon = Icons.Outlined.RecordVoiceOver,
                title = "Voice Models",
                subtitle = "On-device Parakeet & Whisper transcription engines."
            )
        }
        items(voiceModels, key = { it.id }) { model ->
            val isActive = settings.sttMode == InferenceEngineMode.LOCAL_ON_DEVICE && model.id == effectiveVoiceId
            ModelCatalogCard(
                model = model,
                isActiveSelected = isActive,
                hardware = hardware,
                onDownload = { onDownload(model) },
                onPause = { onPause(model.id) },
                onUseModel = { onSelectModel(model) },
                onDelete = { onDelete(model) }
            )
        }

        item {
            Spacer(Modifier.height(6.dp))
            SettingsSectionHeading(
                icon = Icons.Outlined.Psychology,
                title = "Language Models (LLM)",
                subtitle = "On-device 2B–4B GGUF models for structured meeting summaries."
            )
        }
        items(llmModels, key = { it.id }) { model ->
            val isActive = settings.llmMode == InferenceEngineMode.LOCAL_ON_DEVICE && model.id == effectiveLlmId
            ModelCatalogCard(
                model = model,
                isActiveSelected = isActive,
                hardware = hardware,
                onDownload = { onDownload(model) },
                onPause = { onPause(model.id) },
                onUseModel = { onSelectModel(model) },
                onDelete = { onDelete(model) }
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
internal fun SettingsSectionHeading(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = RecruitTapeTokens.colors.studioAccent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun CloudByoTab(
    settings: AppSettings,
    testingConnection: Boolean,
    openRouterModels: List<OpenRouterModelOption>,
    loadingOpenRouterModels: Boolean,
    openRouterError: String?,
    onFetchOpenRouterModels: (String) -> Unit,
    onDismissOpenRouterError: () -> Unit,
    onSaveByo: (String, String, String, String, String?) -> Unit,
    onTestConnection: (String, String) -> Unit,
    onClearApiKey: () -> Unit
) {
    var byoBaseUrl by remember(settings.byoBaseUrl) { mutableStateOf(settings.byoBaseUrl) }
    var byoModelId by remember(settings.byoModelId) { mutableStateOf(settings.byoModelId) }
    var byoSttUrl by remember(settings.byoSttBaseUrl) { mutableStateOf(settings.byoSttBaseUrl) }
    var byoSttModel by remember(settings.byoSttModelId) { mutableStateOf(settings.byoSttModelId) }
    var apiKeyDraft by remember { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            EditorialCard {
                Text(
                    text = "Quick Provider Presets",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Tap a preset to configure the provider endpoint automatically, then save your API key.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                ByoSingleLinePresetRow(
                    currentBaseUrl = byoBaseUrl,
                    onSelectPreset = { preset ->
                        byoBaseUrl = preset.llmBaseUrl
                        byoModelId = preset.defaultLlmModel
                        preset.sttBaseUrl?.let { byoSttUrl = it }
                        preset.defaultSttModel?.let { byoSttModel = it }
                    }
                )
            }
        }

        item {
            EditorialCard {
                Text(
                    text = "Cloud LLM Model",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = byoModelId,
                    onValueChange = { byoModelId = it },
                    label = { Text("LLM Model ID") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("byo_model_id_input")
                )

                if (isOpenRouterBaseUrl(byoBaseUrl)) {
                    Spacer(Modifier.height(10.dp))
                    OpenRouterModelBrowserPanel(
                        selectedModelId = byoModelId,
                        models = openRouterModels,
                        isLoading = loadingOpenRouterModels,
                        errorMessage = openRouterError,
                        onFetchModels = { onFetchOpenRouterModels(apiKeyDraft) },
                        onDismissError = onDismissOpenRouterError,
                        onSelectModel = { picked -> byoModelId = picked.id }
                    )
                }

                Spacer(Modifier.height(16.dp))
                HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                Spacer(Modifier.height(14.dp))

                Text(
                    text = "Cloud Voice (STT) Model",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = byoSttModel,
                    onValueChange = { byoSttModel = it },
                    label = { Text("Voice STT Model ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(16.dp))
                HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                Spacer(Modifier.height(14.dp))

                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    label = {
                        Text(
                            text = if (settings.hasByoApiKey) "API Key (Saved)" else "API Key",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    placeholder = {
                        Text(
                            text = if (settings.hasByoApiKey) {
                                "Enter new key to replace"
                            } else {
                                "Paste key (optional)"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = { Icon(Icons.Outlined.Key, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "Toggle key visibility"
                            )
                        }
                    },
                    visualTransformation = if (showApiKey) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("byo_api_key_input")
                )

                Spacer(Modifier.height(12.dp))
                CollapsibleBaseUrlSection(
                    showLlmUrl = true,
                    llmBaseUrl = byoBaseUrl,
                    onLlmBaseUrlChange = { byoBaseUrl = it },
                    showSttUrl = true,
                    sttBaseUrl = byoSttUrl,
                    onSttBaseUrlChange = { byoSttUrl = it }
                )

                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            onSaveByo(
                                byoBaseUrl,
                                byoModelId,
                                byoSttUrl,
                                byoSttModel,
                                apiKeyDraft.takeIf { it.isNotBlank() }
                            )
                            apiKeyDraft = ""
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_byo_config_button")
                    ) {
                        Text("Save Config")
                    }
                    OutlinedButton(
                        onClick = { onTestConnection(byoBaseUrl, apiKeyDraft) },
                        enabled = !testingConnection,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("test_byo_connection_button")
                    ) {
                        if (testingConnection) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Test Endpoint")
                    }
                }

                if (settings.hasByoApiKey) {
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = onClearApiKey) {
                        Text("Clear saved API key", color = RecruitTapeTokens.colors.removedInk)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelCatalogCard(
    model: LocalModelEntity,
    isActiveSelected: Boolean,
    hardware: DeviceHardwareProfile?,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onUseModel: () -> Unit,
    onDelete: () -> Unit
) {
    val compat = hardware?.let { HardwareInspector.evaluateModel(model, it) }
    val isReady = model.status == ModelStatus.READY || model.status == ModelStatus.LOADED
    val progress = if (model.sizeBytes > 0) {
        (model.downloadedBytes.toFloat() / model.sizeBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    EditorialCard(
        borderColor = if (isActiveSelected && isReady) {
            RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.65f)
        } else {
            RecruitTapeTokens.colors.hairline
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = model.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${model.family} · ${model.quantization} · ${formatFileSize(model.sizeBytes)} · ≥${model.minRamGb} GB RAM",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isReady || model.status == ModelStatus.PAUSED || model.status == ModelStatus.FAILED) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete model file",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = model.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        val capacityHint = remember(model.id, model.kind, model.name) {
            ModelFitAdvisor.capacityHintForLocalLlm(model)
        }
        if (capacityHint != null) {
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Psychology,
                    contentDescription = null,
                    tint = RecruitTapeTokens.colors.studioAccent,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = capacityHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isActiveSelected && isReady) {
                EditorialBadge(
                    label = "ACTIVE ENGINE",
                    contentColor = RecruitTapeTokens.colors.studioAccent,
                    containerColor = RecruitTapeTokens.colors.studioAccentContainer,
                    mono = true
                )
            } else if (isReady) {
                EditorialBadge(
                    label = "READY OFFLINE",
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    mono = true
                )
            }

            if (model.checksumVerified) {
                EditorialBadge(
                    label = "VERIFIED",
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    mono = true
                )
            }

            when (compat) {
                ModelCompatibility.RECOMMENDED -> EditorialBadge(
                    label = "RECOMMENDED",
                    contentColor = RecruitTapeTokens.colors.studioAccent,
                    containerColor = RecruitTapeTokens.colors.studioAccentContainer,
                    mono = true
                )
                ModelCompatibility.HIGH_RAM_WARNING -> EditorialBadge(
                    label = "HIGH RAM",
                    contentColor = RecruitTapeTokens.colors.modifiedInk,
                    containerColor = RecruitTapeTokens.colors.modifiedContainer,
                    mono = true
                )
                else -> {}
            }
        }

        if (model.status == ModelStatus.DOWNLOADING || model.status == ModelStatus.PAUSED) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (model.status == ModelStatus.PAUSED) {
                    "Paused · ${formatFileSize(model.downloadedBytes)} / ${formatFileSize(model.sizeBytes)}"
                } else {
                    "${formatFileSize(model.downloadedBytes)} / ${formatFileSize(model.sizeBytes)} · Status bar active"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (!model.errorMessage.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = model.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = RecruitTapeTokens.colors.removedInk
            )
        }

        Spacer(Modifier.height(12.dp))
        MorphingDownloadButton(
            modelId = model.id,
            status = model.status,
            progress = progress,
            isActiveSelected = isActiveSelected,
            onDownload = onDownload,
            onPause = onPause,
            onUseModel = onUseModel
        )
    }
}
