package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.audio.formatFileSize
import com.example.data.AppAccentColor
import com.example.data.AppSettings
import com.example.data.AppThemeMode
import com.example.data.AudioArchiveFormat
import com.example.data.InferenceEngineMode
import com.example.data.LocalModelEntity
import com.example.data.ModelKind
import com.example.data.ModelStatus
import com.example.data.ReadingTextScale
import com.example.engine.DeviceHardwareProfile
import com.example.engine.HardwareInspector
import com.example.engine.ModelCompatibility
import com.example.engine.ModelFitAdvisor
import com.example.engine.OpenRouterModelOption
import com.example.ui.components.ByoSingleLinePresetRow
import com.example.ui.components.CollapsibleBaseUrlSection
import com.example.ui.components.EditorialBadge
import com.example.ui.components.EditorialCard
import com.example.ui.components.EditorialMasthead
import com.example.ui.components.InlineStatusBanner
import com.example.ui.components.MonoMetricBlock
import com.example.ui.components.MorphingDownloadButton
import com.example.ui.components.OpenRouterModelBrowserPanel
import com.example.ui.components.TemplateManagerSheet
import com.example.ui.components.isOpenRouterBaseUrl
import com.example.ui.components.pressScale
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.previewAccentAuroraColors
import com.example.ui.theme.previewAccentSwatchColor
import com.example.ui.viewmodel.ModelsViewModel

private enum class SettingsTab(val label: String) {
    ACTIVE_SETUP("Setup"),
    LOCAL_MODELS("Local"),
    CLOUD_BYO("Cloud"),
    APPEARANCE("Style")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelsScreen(
    viewModel: ModelsViewModel,
    openLocalModelsSignal: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val models by viewModel.models.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val summaryTemplates by viewModel.summaryTemplates.collectAsStateWithLifecycle()
    val hardware by viewModel.hardwareProfile.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val openRouterModels by viewModel.openRouterModels.collectAsStateWithLifecycle()
    val loadingOpenRouterModels by viewModel.loadingOpenRouterModels.collectAsStateWithLifecycle()
    val openRouterError by viewModel.openRouterError.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableStateOf(SettingsTab.ACTIVE_SETUP) }
    LaunchedEffect(openLocalModelsSignal) {
        if (openLocalModelsSignal > 0) {
            selectedTab = SettingsTab.LOCAL_MODELS
        }
    }
    var pendingDownloadModel by remember { mutableStateOf<LocalModelEntity?>(null) }
    var showTemplatesSheet by remember { mutableStateOf(false) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        pendingDownloadModel?.let { viewModel.startOrResumeDownload(it) }
        pendingDownloadModel = null
    }

    fun startDownloadWithPermission(model: LocalModelEntity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownloadModel = model
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startOrResumeDownload(model)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshHardwareProfile(context)
    }

    val importModelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importLocalModel(uri)
    }

    val voiceModels = remember(models) {
        val orderedIds = listOf(
            "parakeet-tdt-0.6b-v3-int8",
            "whisper-base",
            "whisper-small",
            "whisper-medium"
        )
        models.filter { it.kind == ModelKind.PARAKEET_ONNX || it.kind == ModelKind.WHISPER_GGML }
            .sortedBy { m -> orderedIds.indexOf(m.id).let { if (it < 0) 99 else it } }
    }
    val llmModels = remember(models) {
        val orderedIds = listOf(
            "gemma-2-2b-q4",
            "llama-3.2-3b-q4",
            "qwen2.5-3b-q4",
            "qwen3.5-4b-q4"
        )
        models.filter { it.kind == ModelKind.LLM_GGUF }
            .sortedBy { m -> orderedIds.indexOf(m.id).let { if (it < 0) 99 else it } }
    }

    val downloadedVoiceModels = remember(voiceModels) {
        voiceModels.filter { it.status == ModelStatus.READY || it.status == ModelStatus.LOADED }
    }
    val downloadedLlmModels = remember(llmModels) {
        llmModels.filter { it.status == ModelStatus.READY || it.status == ModelStatus.LOADED }
    }

    val effectiveVoiceId = remember(downloadedVoiceModels, settings.selectedLocalVoiceModelId) {
        downloadedVoiceModels.firstOrNull { it.id == settings.selectedLocalVoiceModelId }?.id
            ?: downloadedVoiceModels.firstOrNull()?.id
            ?: ""
    }
    val effectiveLlmId = remember(downloadedLlmModels, settings.selectedLocalLlmModelId) {
        downloadedLlmModels.firstOrNull { it.id == settings.selectedLocalLlmModelId }?.id
            ?: downloadedLlmModels.firstOrNull()?.id
            ?: ""
    }

    Column(modifier = modifier.fillMaxSize()) {
            EditorialMasthead(
            eyebrow = "MODELS & ENGINE SETTINGS · v${BuildConfig.VERSION_NAME}",
            title = "Settings",
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = { viewModel.setOnboardingCompleted(false) },
                        modifier = Modifier.testTag("replay_onboarding_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Slideshow,
                            contentDescription = "Replay onboarding guide"
                        )
                    }
                    IconButton(
                        onClick = { importModelLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("import_local_model_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.UploadFile,
                            contentDescription = "Import local model file"
                        )
                    }
                }
            }
        )

        // 4 Compact Segmented Tabs: Setup | Local | Cloud | Style
        val haptic = LocalHapticFeedback.current
        val uiPrefs = RecruitTapeTokens.prefs
        val settingsSegColors = SegmentedButtonDefaults.colors(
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
                SettingsTab.entries.forEachIndexed { idx, tab ->
                    SegmentedButton(
                        selected = selectedTab == tab,
                        onClick = {
                            if (selectedTab != tab) {
                                if (uiPrefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                selectedTab = tab
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = idx,
                            count = SettingsTab.entries.size
                        ),
                        colors = settingsSegColors,
                        icon = {},
                        modifier = Modifier.testTag("settings_tab_${tab.name.lowercase()}")
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)

        // Pinned Feedback Banner — ALWAYS visible regardless of scroll position
        if (!feedback.bannerMessage.isNullOrBlank()) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                InlineStatusBanner(
                    message = feedback.bannerMessage!!,
                    isError = feedback.isError,
                    onDismiss = viewModel::clearBanner
                )
            }
        }

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                if (!uiPrefs.smoothAnimations) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val slideDir = if (forward) 1 else -1
                    (slideInHorizontally(tween(220)) { width -> slideDir * (width / 8) } +
                        fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(180)) { width -> -slideDir * (width / 10) } +
                            fadeOut(tween(160)))
                }
            },
            label = "settingsTabTransition",
            modifier = Modifier.weight(1f)
        ) { tab ->
            when (tab) {
                SettingsTab.ACTIVE_SETUP -> ActiveSetupTab(
                    settings = settings,
                    activeTemplateTitle = summaryTemplates.firstOrNull { it.id == settings.defaultSummaryTemplateId }?.title
                        ?: summaryTemplates.firstOrNull()?.title
                        ?: "Hiring Intake & Q&A Brief",
                    templateCount = summaryTemplates.size,
                    hardware = hardware,
                    downloadedVoiceModels = downloadedVoiceModels,
                    downloadedLlmModels = downloadedLlmModels,
                    effectiveVoiceId = effectiveVoiceId,
                    effectiveLlmId = effectiveLlmId,
                    onSelectSttMode = viewModel::setSttMode,
                    onSelectLlmMode = viewModel::setLlmMode,
                    onSelectLocalModel = viewModel::selectLocalModel,
                    onManageTemplates = { showTemplatesSheet = true },
                    onSelectArchiveFormat = viewModel::setArchiveFormat,
                    onGoToLocalModels = { selectedTab = SettingsTab.LOCAL_MODELS },
                    onGoToCloudByo = { selectedTab = SettingsTab.CLOUD_BYO }
                )

                SettingsTab.LOCAL_MODELS -> LocalModelsTab(
                    voiceModels = voiceModels,
                    llmModels = llmModels,
                    settings = settings,
                    effectiveVoiceId = effectiveVoiceId,
                    effectiveLlmId = effectiveLlmId,
                    hardware = hardware,
                    onDownload = ::startDownloadWithPermission,
                    onPause = viewModel::pauseDownload,
                    onSelectModel = viewModel::selectLocalModel,
                    onDelete = viewModel::deleteModel
                )

                SettingsTab.CLOUD_BYO -> CloudByoTab(
                    settings = settings,
                    testingConnection = feedback.testingConnection,
                    openRouterModels = openRouterModels,
                    loadingOpenRouterModels = loadingOpenRouterModels,
                    openRouterError = openRouterError,
                    onFetchOpenRouterModels = viewModel::fetchOpenRouterModels,
                    onDismissOpenRouterError = viewModel::clearOpenRouterError,
                    onSaveByo = { baseUrl, modelId, sttUrl, sttModel, key ->
                        viewModel.saveByoConfig(
                            baseUrl = baseUrl,
                            modelId = modelId,
                            sttBaseUrl = sttUrl,
                            sttModelId = sttModel,
                            newApiKey = key
                        )
                    },
                    onTestConnection = viewModel::testByoConnection,
                    onClearApiKey = viewModel::clearByoApiKey
                )

                SettingsTab.APPEARANCE -> AppearanceTab(
                    settings = settings,
                    onSelectThemeMode = viewModel::setThemeMode,
                    onSelectAccentColor = viewModel::setAccentColor,
                    onSelectReadingScale = viewModel::setReadingTextScale,
                    onToggleHaptics = viewModel::setHapticsEnabled,
                    onToggleSmoothAnimations = viewModel::setSmoothAnimations
                )
            }
        }
    }

    if (showTemplatesSheet) {
        TemplateManagerSheet(
            templates = summaryTemplates,
            activeTemplateId = settings.defaultSummaryTemplateId,
            onSelectTemplate = viewModel::setDefaultSummaryTemplateId,
            onSaveCustomTemplate = viewModel::saveCustomTemplate,
            onDuplicateTemplate = viewModel::duplicateTemplate,
            onDeleteCustomTemplate = viewModel::deleteCustomTemplate,
            onDismiss = { showTemplatesSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActiveSetupTab(
    settings: AppSettings,
    activeTemplateTitle: String,
    templateCount: Int,
    hardware: DeviceHardwareProfile?,
    downloadedVoiceModels: List<LocalModelEntity>,
    downloadedLlmModels: List<LocalModelEntity>,
    effectiveVoiceId: String,
    effectiveLlmId: String,
    onSelectSttMode: (InferenceEngineMode) -> Unit,
    onSelectLlmMode: (InferenceEngineMode) -> Unit,
    onSelectLocalModel: (LocalModelEntity) -> Unit,
    onManageTemplates: () -> Unit,
    onSelectArchiveFormat: (String) -> Unit,
    onGoToLocalModels: () -> Unit,
    onGoToCloudByo: () -> Unit
) {
    val activeLocalVoice = downloadedVoiceModels.firstOrNull { it.id == effectiveVoiceId }
    val activeLocalLlm = downloadedLlmModels.firstOrNull { it.id == effectiveLlmId }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Voice Transcription Selector Card
        item {
            EngineSelectionCard(
                icon = Icons.Outlined.RecordVoiceOver,
                title = "Voice Transcription",
                subtitle = "Converts recorded meetings into timestamped speech segments.",
                mode = settings.sttMode,
                activeBadge = if (settings.sttMode == InferenceEngineMode.LOCAL_ON_DEVICE) {
                    activeLocalVoice?.name ?: "No Local Model"
                } else {
                    "Cloud · ${settings.byoSttModelId}"
                },
                isConfigured = if (settings.sttMode == InferenceEngineMode.LOCAL_ON_DEVICE) {
                    activeLocalVoice != null
                } else {
                    settings.byoVoiceConfigured || settings.hasByoApiKey
                },
                downloadedModels = downloadedVoiceModels,
                selectedLocalId = effectiveVoiceId,
                cloudSummaryTitle = settings.byoSttModelId,
                cloudSummarySubtitle = settings.byoSttBaseUrl,
                modeTagPrefix = "stt",
                emptyLocalCta = "Download Voice Model",
                onModeSelected = onSelectSttMode,
                onSelectLocalModel = onSelectLocalModel,
                onGoToLocalModels = onGoToLocalModels,
                onGoToCloudByo = onGoToCloudByo
            )
        }

        // 2. Meeting Summary (LLM) Selector Card
        item {
            EngineSelectionCard(
                icon = Icons.Outlined.Psychology,
                title = "Meeting Summary (LLM)",
                subtitle = "Condenses multi-speaker transcripts into structured section-wise notes.",
                mode = settings.llmMode,
                activeBadge = if (settings.llmMode == InferenceEngineMode.LOCAL_ON_DEVICE) {
                    activeLocalLlm?.name ?: "No Local Model"
                } else {
                    "Cloud · ${settings.byoModelId}"
                },
                isConfigured = if (settings.llmMode == InferenceEngineMode.LOCAL_ON_DEVICE) {
                    activeLocalLlm != null
                } else {
                    settings.byoLlmConfigured || settings.hasByoApiKey
                },
                downloadedModels = downloadedLlmModels,
                selectedLocalId = effectiveLlmId,
                cloudSummaryTitle = settings.byoModelId,
                cloudSummarySubtitle = settings.byoBaseUrl,
                modeTagPrefix = "llm",
                emptyLocalCta = "Download Language Model",
                onModeSelected = onSelectLlmMode,
                onSelectLocalModel = onSelectLocalModel,
                onGoToLocalModels = onGoToLocalModels,
                onGoToCloudByo = onGoToCloudByo
            )
        }

        // 3. Summary Templates & Audio Preferences Card
        item {
            val formatSegColors = SegmentedButtonDefaults.colors(
                activeContainerColor = RecruitTapeTokens.colors.studioAccentContainer,
                activeContentColor = RecruitTapeTokens.colors.studioAccent,
                activeBorderColor = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.55f),
                inactiveContainerColor = MaterialTheme.colorScheme.background,
                inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                inactiveBorderColor = RecruitTapeTokens.colors.hairlineStrong
            )
            EditorialCard {
                Text(
                    text = "Summary Templates & Audio",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(14.dp))

                // Subsection 1: Default Summary Template
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RecruitTapeTokens.colors.studioAccentContainer,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = RecruitTapeTokens.colors.studioAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Default Summary Template",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "$activeTemplateTitle · $templateCount available",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onManageTemplates,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("settings_manage_templates_button")
                    ) {
                        Text("Manage", style = MaterialTheme.typography.labelLarge)
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                Spacer(Modifier.height(14.dp))

                // Subsection 2: Recording Storage Format (Full-width centered 2-option segmented control)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RecruitTapeTokens.colors.studioAccentContainer,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.GraphicEq,
                                contentDescription = null,
                                tint = RecruitTapeTokens.colors.studioAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Recording Storage Format",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (settings.archiveFormat == AudioArchiveFormat.M4A_AAC) {
                                "Smaller AAC files ideal for long meetings"
                            } else {
                                "Uncompressed lossless PCM audio"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                val formatOptions = listOf(
                    AudioArchiveFormat.M4A_AAC to "M4A (Compact)",
                    AudioArchiveFormat.WAV_PCM to "WAV (Lossless)"
                )
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("audio_format_segmented_row")
                ) {
                    formatOptions.forEachIndexed { idx, (formatCode, label) ->
                        val selected = settings.archiveFormat == formatCode
                        SegmentedButton(
                            selected = selected,
                            onClick = { onSelectArchiveFormat(formatCode) },
                            shape = SegmentedButtonDefaults.itemShape(idx, formatOptions.size),
                            colors = formatSegColors,
                            modifier = Modifier.testTag("audio_format_${formatCode.lowercase()}")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 4. Device Hardware Readiness Card
        hardware?.let { hw ->
            item {
                EditorialCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = hw.deviceModel,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        EditorialBadge(
                            label = if (hw.supportsArm64Native) "NATIVE READY · ${hw.primaryAbi.uppercase()}" else "${hw.primaryAbi.uppercase()} · USE CLOUD",
                            contentColor = if (hw.supportsArm64Native) {
                                RecruitTapeTokens.colors.studioAccent
                            } else {
                                RecruitTapeTokens.colors.modifiedInk
                            },
                            containerColor = if (hw.supportsArm64Native) {
                                RecruitTapeTokens.colors.studioAccentContainer
                            } else {
                                RecruitTapeTokens.colors.modifiedContainer
                            },
                            mono = true
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MonoMetricBlock(
                            label = "RAM (Avail/Tot)",
                            value = String.format("%.1f / %.1f GB", hw.availableRamGb, hw.totalRamGb)
                        )
                        MonoMetricBlock(
                            label = "Free Storage",
                            value = String.format("%.1f GB", hw.freeStorageGb)
                        )
                        MonoMetricBlock(
                            label = "CPU Cores",
                            value = "${hw.cpuCores}"
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EngineSelectionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    mode: InferenceEngineMode,
    activeBadge: String,
    isConfigured: Boolean,
    downloadedModels: List<LocalModelEntity>,
    selectedLocalId: String,
    cloudSummaryTitle: String,
    cloudSummarySubtitle: String,
    modeTagPrefix: String,
    emptyLocalCta: String,
    onModeSelected: (InferenceEngineMode) -> Unit,
    onSelectLocalModel: (LocalModelEntity) -> Unit,
    onGoToLocalModels: () -> Unit,
    onGoToCloudByo: () -> Unit
) {
    EditorialCard(
        borderColor = if (isConfigured) RecruitTapeTokens.colors.hairline else RecruitTapeTokens.colors.modifiedInk.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = RecruitTapeTokens.colors.studioAccent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(text = title, style = MaterialTheme.typography.titleMedium)
            }
            EditorialBadge(
                label = activeBadge,
                contentColor = if (isConfigured) RecruitTapeTokens.colors.studioAccent else RecruitTapeTokens.colors.modifiedInk,
                containerColor = if (isConfigured) RecruitTapeTokens.colors.studioAccentContainer else RecruitTapeTokens.colors.modifiedContainer,
                mono = true
            )
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(12.dp))
        val engineSegColors = SegmentedButtonDefaults.colors(
            activeContainerColor = RecruitTapeTokens.colors.studioAccentContainer,
            activeContentColor = RecruitTapeTokens.colors.studioAccent,
            activeBorderColor = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.55f),
            inactiveContainerColor = MaterialTheme.colorScheme.surface,
            inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            inactiveBorderColor = RecruitTapeTokens.colors.hairline
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = mode == InferenceEngineMode.LOCAL_ON_DEVICE,
                onClick = { onModeSelected(InferenceEngineMode.LOCAL_ON_DEVICE) },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                colors = engineSegColors,
                icon = {
                    Icon(Icons.Outlined.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                modifier = Modifier.testTag("${modeTagPrefix}_mode_local")
            ) {
                Text("Local On-Device")
            }
            SegmentedButton(
                selected = mode == InferenceEngineMode.BYO_ENDPOINT,
                onClick = { onModeSelected(InferenceEngineMode.BYO_ENDPOINT) },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                colors = engineSegColors,
                icon = {
                    Icon(Icons.Outlined.CloudQueue, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                modifier = Modifier.testTag("${modeTagPrefix}_mode_byo")
            ) {
                Text("Cloud BYO")
            }
        }

        Spacer(Modifier.height(12.dp))

        if (mode == InferenceEngineMode.LOCAL_ON_DEVICE) {
            if (downloadedModels.isEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "No local model downloaded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onGoToLocalModels) {
                            Text(emptyLocalCta)
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    downloadedModels.forEach { model ->
                        val isSelected = model.id == selectedLocalId
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (isSelected) {
                                RecruitTapeTokens.colors.studioAccentContainer
                            } else {
                                MaterialTheme.colorScheme.background
                            },
                            border = BorderStroke(
                                width = if (isSelected) 1.2.dp else 1.dp,
                                color = if (isSelected) {
                                    RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.55f)
                                } else {
                                    RecruitTapeTokens.colors.hairline
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectLocalModel(model) }
                                .testTag("active_pick_${model.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) {
                                            Icons.Outlined.RadioButtonChecked
                                        } else {
                                            Icons.Outlined.RadioButtonUnchecked
                                        },
                                        contentDescription = if (isSelected) "Selected" else "Not selected",
                                        tint = if (isSelected) {
                                            RecruitTapeTokens.colors.studioAccent
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = model.name,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                            ),
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Text(
                                            text = "${model.family} · ${formatFileSize(model.sizeBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (isSelected) {
                                    EditorialBadge(
                                        label = "ACTIVE",
                                        contentColor = RecruitTapeTokens.colors.studioAccent,
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        mono = true
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Cloud BYO active summary
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = cloudSummaryTitle.ifBlank { "No Cloud Model Set" },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = cloudSummarySubtitle.ifBlank { "Configure endpoint in Cloud BYO" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = onGoToCloudByo) {
                        Text("Edit")
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalModelsTab(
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
private fun SettingsSectionHeading(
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
private fun CloudByoTab(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppearanceTab(
    settings: AppSettings,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectAccentColor: (AppAccentColor) -> Unit,
    onSelectReadingScale: (ReadingTextScale) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleSmoothAnimations: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val uiPrefs = RecruitTapeTokens.prefs

    fun tick() {
        if (uiPrefs.hapticsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val appearanceSegColors = SegmentedButtonDefaults.colors(
        activeContainerColor = RecruitTapeTokens.colors.studioAccentContainer,
        activeContentColor = RecruitTapeTokens.colors.studioAccent,
        activeBorderColor = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.55f),
        inactiveContainerColor = MaterialTheme.colorScheme.surface,
        inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        inactiveBorderColor = RecruitTapeTokens.colors.hairline
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Theme Mode (System / Light / Dark)
        item {
            EditorialCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (uiPrefs.isDarkTheme) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                        contentDescription = null,
                        tint = RecruitTapeTokens.colors.studioAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(text = "Theme", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Switch between Alabaster Paper light mode, Matte Graphite dark mode, or follow your phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    AppThemeMode.entries.forEachIndexed { idx, mode ->
                        val icon = when (mode) {
                            AppThemeMode.SYSTEM -> Icons.Outlined.BrightnessAuto
                            AppThemeMode.LIGHT -> Icons.Outlined.LightMode
                            AppThemeMode.DARK -> Icons.Outlined.DarkMode
                        }
                        SegmentedButton(
                            selected = settings.themeMode == mode,
                            onClick = {
                                tick()
                                onSelectThemeMode(mode)
                            },
                            shape = SegmentedButtonDefaults.itemShape(idx, AppThemeMode.entries.size),
                            colors = appearanceSegColors,
                            icon = {
                                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                        ) {
                            Text(mode.label, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // 2. Full-App Accent Color Picker (6 Curated Colors · 3 in a Row)
        item {
            EditorialCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Palette,
                        contentDescription = null,
                        tint = RecruitTapeTokens.colors.studioAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(text = "Accent Color", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Personalizes navigation highlights, switches, filters, progress bars, and primary actions across the app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppAccentColor.entries.chunked(3).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { accent ->
                                val isSelected = settings.accentColor == accent
                                val swatchColor = previewAccentSwatchColor(accent, uiPrefs.isDarkTheme)
                                val borderColor by animateColorAsState(
                                    targetValue = if (isSelected) {
                                        RecruitTapeTokens.colors.studioAccent
                                    } else {
                                        RecruitTapeTokens.colors.hairline
                                    },
                                    animationSpec = tween(if (uiPrefs.smoothAnimations) 200 else 0),
                                    label = "accentSwatchBorder"
                                )
                                val tileBgColor by animateColorAsState(
                                    targetValue = if (isSelected) {
                                        RecruitTapeTokens.colors.studioAccentContainer
                                    } else {
                                        MaterialTheme.colorScheme.background
                                    },
                                    animationSpec = tween(if (uiPrefs.smoothAnimations) 200 else 0),
                                    label = "accentSwatchBg"
                                )
                                val interaction = remember { MutableInteractionSource() }

                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(70.dp)
                                        .pressScale(interaction)
                                        .testTag("accent_swatch_${accent.name.lowercase()}"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = tileBgColor,
                                    border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
                                    interactionSource = interaction,
                                    onClick = {
                                        tick()
                                        onSelectAccentColor(accent)
                                    }
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Surface(
                                            modifier = Modifier.size(26.dp),
                                            shape = CircleShape,
                                            color = swatchColor,
                                            border = BorderStroke(
                                                width = 1.dp,
                                                color = if (accent == AppAccentColor.TEAL_CYAN) {
                                                    RecruitTapeTokens.colors.hairlineStrong
                                                } else {
                                                    swatchColor.copy(alpha = 0.25f)
                                                }
                                            )
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = "Selected",
                                                        tint = if (accent == AppAccentColor.TEAL_CYAN) {
                                                            Color(0xFF1A1815)
                                                        } else {
                                                            RecruitTapeTokens.colors.onStudioAccent
                                                        },
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = accent.label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                            ),
                                            color = if (isSelected) {
                                                RecruitTapeTokens.colors.studioAccent
                                            } else {
                                                MaterialTheme.colorScheme.onBackground
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Reading Text Size & Feel (Important Essentials Only)
        item {
            EditorialCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.FormatSize,
                        contentDescription = null,
                        tint = RecruitTapeTokens.colors.studioAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(text = "Reading Text Size", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Adjusts transcript and summary readability across Meetings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ReadingTextScale.entries.forEachIndexed { idx, scale ->
                        SegmentedButton(
                            selected = settings.readingTextScale == scale,
                            onClick = {
                                tick()
                                onSelectReadingScale(scale)
                            },
                            shape = SegmentedButtonDefaults.itemShape(idx, ReadingTextScale.entries.size),
                            colors = appearanceSegColors,
                            modifier = Modifier.testTag("text_scale_${scale.name.lowercase()}")
                        ) {
                            Text(scale.label, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Hiring Manager: \"We need hands-on Kotlin architecture skills and clean API design.\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                Spacer(Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.TouchApp,
                        contentDescription = null,
                        tint = RecruitTapeTokens.colors.studioAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(text = "Interaction & Motion", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(text = "Haptic Feedback", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Subtle tactile confirmation when recording or switching views.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.hapticsEnabled,
                        onCheckedChange = onToggleHaptics,
                        modifier = Modifier.testTag("appearance_haptics_switch")
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(text = "Smooth Animations", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Fluid page transitions, live pulse rings, and press micro-interactions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.smoothAnimations,
                        onCheckedChange = onToggleSmoothAnimations,
                        modifier = Modifier.testTag("appearance_animations_switch")
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
