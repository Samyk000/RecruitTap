package com.example.ui.screens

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
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppSettings
import com.example.engine.OpenRouterModelOption
import com.example.ui.components.ByoSingleLinePresetRow
import com.example.ui.components.ByoTargetOptionRow
import com.example.ui.components.CollapsibleBaseUrlSection
import com.example.ui.components.InlineStatusBanner
import com.example.ui.components.OpenRouterModelBrowserPanel
import com.example.ui.components.isOpenRouterBaseUrl
import com.example.ui.theme.RecruitTapeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OnboardingByoConfigSheet(
    settings: AppSettings,
    hasLocalVoiceReady: Boolean,
    hasLocalLlmReady: Boolean,
    isTesting: Boolean,
    bannerMessage: String?,
    isBannerError: Boolean,
    openRouterModels: List<OpenRouterModelOption>,
    loadingOpenRouterModels: Boolean,
    openRouterError: String?,
    onFetchOpenRouterModels: (String) -> Unit,
    onDismissOpenRouterError: () -> Unit,
    onDismissBanner: () -> Unit,
    onTestConnection: (String, String) -> Unit,
    onSave: (
        baseUrl: String,
        modelId: String,
        sttBaseUrl: String,
        sttModelId: String,
        apiKey: String?,
        applyToVoice: Boolean,
        applyToLlm: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var applyVoice by remember { mutableStateOf(!hasLocalVoiceReady) }
    var applyLlm by remember { mutableStateOf(!hasLocalLlmReady || !applyVoice) }
    var baseUrl by remember { mutableStateOf(settings.byoBaseUrl) }
    var modelId by remember { mutableStateOf(settings.byoModelId) }
    var sttBaseUrl by remember { mutableStateOf(settings.byoSttBaseUrl) }
    var sttModelId by remember { mutableStateOf(settings.byoSttModelId) }
    var apiKey by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Cloud BYO Setup",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Pick a provider preset and enter your API key. Endpoints are configured automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!bannerMessage.isNullOrBlank()) {
                InlineStatusBanner(
                    message = bannerMessage,
                    isError = isBannerError,
                    onDismiss = onDismissBanner
                )
            }

            // Centered tactile selectable cards: Voice (STT) / LLM
            ByoTargetOptionRow(
                applyVoice = applyVoice,
                applyLlm = applyLlm,
                onToggleVoice = { applyVoice = !applyVoice },
                onToggleLlm = { applyLlm = !applyLlm }
            )

            // Quick Provider Presets — all 4 on ONE single line
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Quick Presets",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ByoSingleLinePresetRow(
                    currentBaseUrl = baseUrl,
                    onSelectPreset = { preset ->
                        baseUrl = preset.llmBaseUrl
                        modelId = preset.defaultLlmModel
                        preset.sttBaseUrl?.let { sttBaseUrl = it }
                        preset.defaultSttModel?.let { sttModelId = it }
                    }
                )
            }

            if (applyLlm) {
                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it },
                    label = { Text("LLM Model ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Live OpenRouter Model Picker ("Get Models" + Search + "free" filter)
                if (isOpenRouterBaseUrl(baseUrl)) {
                    OpenRouterModelBrowserPanel(
                        selectedModelId = modelId,
                        models = openRouterModels,
                        isLoading = loadingOpenRouterModels,
                        errorMessage = openRouterError,
                        onFetchModels = { onFetchOpenRouterModels(apiKey) },
                        onDismissError = onDismissOpenRouterError,
                        onSelectModel = { picked -> modelId = picked.id }
                    )
                }
            }

            if (applyVoice) {
                OutlinedTextField(
                    value = sttModelId,
                    onValueChange = { sttModelId = it },
                    label = { Text("Voice STT Model ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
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
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            imageVector = if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = "Toggle key visibility"
                        )
                    }
                },
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("byo_sheet_api_key_input")
            )

            // Base URLs stay cleanly hidden by default, auto-configured by presets
            CollapsibleBaseUrlSection(
                showLlmUrl = applyLlm,
                llmBaseUrl = baseUrl,
                onLlmBaseUrlChange = { baseUrl = it },
                showSttUrl = applyVoice,
                sttBaseUrl = sttBaseUrl,
                onSttBaseUrlChange = { sttBaseUrl = it }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val testUrl = if (applyLlm) baseUrl else sttBaseUrl
                        onTestConnection(testUrl, apiKey)
                    },
                    enabled = !isTesting && (applyVoice || applyLlm),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text("Test")
                }
                Button(
                    onClick = {
                        onSave(
                            baseUrl,
                            modelId,
                            sttBaseUrl,
                            sttModelId,
                            apiKey.takeIf { it.isNotBlank() },
                            applyVoice,
                            applyLlm
                        )
                    },
                    enabled = applyVoice || applyLlm,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RecruitTapeTokens.colors.studioAccent,
                        contentColor = RecruitTapeTokens.colors.onStudioAccent
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("byo_sheet_save_button")
                ) {
                    Text("Save Cloud Setup")
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
