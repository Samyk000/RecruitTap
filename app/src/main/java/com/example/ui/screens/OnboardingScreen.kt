package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Transcribe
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.audio.formatFileSize
import com.example.data.AppSettings
import com.example.data.LocalModelEntity
import com.example.data.ModelKind
import com.example.data.ModelStatus
import com.example.engine.OpenRouterModelOption
import com.example.ui.components.AmbientStudioBackground
import com.example.ui.components.AnimatedHiringQaPrivacyScene
import com.example.ui.components.AnimatedWaveToNotesScene
import com.example.ui.components.ByoSingleLinePresetRow
import com.example.ui.components.ByoTargetOptionRow
import com.example.ui.components.CollapsibleBaseUrlSection
import com.example.ui.components.EditorialBadge
import com.example.ui.components.EditorialCard
import com.example.ui.components.InlineStatusBanner
import com.example.ui.components.OpenRouterModelBrowserPanel
import com.example.ui.components.isOpenRouterBaseUrl
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.viewmodel.ModelsViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    modelsViewModel: ModelsViewModel,
    onEnterApp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { 3 })

    val models by modelsViewModel.models.collectAsStateWithLifecycle()
    val settings by modelsViewModel.settings.collectAsStateWithLifecycle()
    val feedback by modelsViewModel.feedback.collectAsStateWithLifecycle()
    val openRouterModels by modelsViewModel.openRouterModels.collectAsStateWithLifecycle()
    val loadingOpenRouterModels by modelsViewModel.loadingOpenRouterModels.collectAsStateWithLifecycle()
    val openRouterError by modelsViewModel.openRouterError.collectAsStateWithLifecycle()

    var showByoSheet by remember { mutableStateOf(false) }
    var pendingDownloadModel by remember { mutableStateOf<LocalModelEntity?>(null) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        pendingDownloadModel?.let { modelsViewModel.startOrResumeDownload(it) }
        pendingDownloadModel = null
    }

    fun startDownloadWithNotificationPermission(model: LocalModelEntity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownloadModel = model
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            modelsViewModel.startOrResumeDownload(model)
        }
    }

    LaunchedEffect(Unit) {
        modelsViewModel.refreshHardwareProfile(context)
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

    val hasLocalVoiceReady = remember(voiceModels) {
        voiceModels.any { it.status == ModelStatus.READY || it.status == ModelStatus.LOADED }
    }
    val hasLocalLlmReady = remember(llmModels) {
        llmModels.any { it.status == ModelStatus.READY || it.status == ModelStatus.LOADED }
    }

    // Flexible Local / Cloud mixing gate per step
    val voiceReady = hasLocalVoiceReady || settings.byoVoiceConfigured
    val llmReady = hasLocalLlmReady || settings.byoLlmConfigured
    val canEnterApp = voiceReady && llmReady

    AmbientStudioBackground(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            // Editorial Masthead Step Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(RecruitTapeTokens.colors.studioAccent)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "RECRUITTAPE · v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    text = "0${pagerState.currentPage + 1} / 03",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("onboarding_step_indicator")
                )
            }
            HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)

            // Manual Sliding 3-Page Pager
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = true,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("onboarding_pager")
            ) { page ->
                when (page) {
                    0 -> OnboardingUseCasePage(isPageVisible = pagerState.currentPage == 0)
                    1 -> OnboardingAudiencePage(isPageVisible = pagerState.currentPage == 1)
                    2 -> OnboardingModelsPage(
                        voiceModels = voiceModels,
                        llmModels = llmModels,
                        hasLocalVoiceReady = hasLocalVoiceReady,
                        hasLocalLlmReady = hasLocalLlmReady,
                        hasByoVoiceReady = settings.byoVoiceConfigured,
                        hasByoLlmReady = settings.byoLlmConfigured,
                        bannerMessage = feedback.bannerMessage,
                        isBannerError = feedback.isError,
                        onDismissBanner = modelsViewModel::clearBanner,
                        onDownload = ::startDownloadWithNotificationPermission,
                        onPause = modelsViewModel::pauseDownload
                    )
                }
            }

            // Bottom Navigation & Entry Gate Footer
            HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(
                    alpha = if (RecruitTapeTokens.prefs.isDarkTheme) 0.86f else 0.96f
                ),
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Page indicator dots
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(3) { idx ->
                        val active = pagerState.currentPage == idx
                        val dotWidth by animateDpAsState(
                            targetValue = if (active) 24.dp else 8.dp,
                            animationSpec = spring(dampingRatio = 0.75f, stiffness = 400f),
                            label = "onboardingDotWidth"
                        )
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(
                                    if (active) {
                                        RecruitTapeTokens.colors.studioAccent
                                    } else {
                                        RecruitTapeTokens.colors.hairlineStrong
                                    }
                                )
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                if (pagerState.currentPage < 2) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (pagerState.currentPage > 0) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                    }
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("onboarding_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Back")
                            }
                        } else {
                            Text(
                                text = "Swipe to explore",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Button(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("onboarding_next_button")
                        ) {
                            Text(if (pagerState.currentPage == 0) "Continue" else "Set Up AI")
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    // Slide 3: Strict Gate + Tactile Clickable BYO Config Button
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AnimatedVisibility(visible = canEnterApp) {
                            Button(
                                onClick = onEnterApp,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RecruitTapeTokens.colors.studioAccent,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("onboarding_enter_app_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Enter RecruitTape")
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (!canEnterApp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch { pagerState.animateScrollToPage(1) }
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("onboarding_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Button(
                                    onClick = {},
                                    enabled = false,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("onboarding_locked_enter_button")
                                ) {
                                    val missingLabel = when {
                                        !voiceReady && !llmReady -> "Setup 1 Voice + 1 LLM to Enter"
                                        !voiceReady -> "Setup 1 Voice Model to Enter"
                                        else -> "Setup 1 LLM to Enter"
                                    }
                                    Text(missingLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }

                        // Unmistakably clickable Cloud BYO button (opens in-onboarding setup sheet)
                        OutlinedButton(
                            onClick = { showByoSheet = true },
                            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("onboarding_use_byo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudQueue,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "OR Configure BYO / OpenRouter / OpenAI",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
        }
    }

    if (showByoSheet) {
        OnboardingByoConfigSheet(
            settings = settings,
            hasLocalVoiceReady = hasLocalVoiceReady,
            hasLocalLlmReady = hasLocalLlmReady,
            isTesting = feedback.testingConnection,
            bannerMessage = feedback.bannerMessage,
            isBannerError = feedback.isError,
            openRouterModels = openRouterModels,
            loadingOpenRouterModels = loadingOpenRouterModels,
            openRouterError = openRouterError,
            onFetchOpenRouterModels = modelsViewModel::fetchOpenRouterModels,
            onDismissOpenRouterError = modelsViewModel::clearOpenRouterError,
            onDismissBanner = modelsViewModel::clearBanner,
            onTestConnection = modelsViewModel::testByoConnection,
            onSave = { baseUrl, modelId, sttUrl, sttModel, apiKey, applyVoice, applyLlm ->
                modelsViewModel.saveByoConfig(
                    baseUrl = baseUrl,
                    modelId = modelId,
                    sttBaseUrl = sttUrl,
                    sttModelId = sttModel,
                    newApiKey = apiKey,
                    applyToVoice = applyVoice,
                    applyToLlm = applyLlm,
                    onSaved = { showByoSheet = false }
                )
            },
            onDismiss = { showByoSheet = false }
        )
    }
}

@Composable
private fun OnboardingUseCasePage(isPageVisible: Boolean) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val viewportHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .heightIn(min = (viewportHeight - 40.dp).coerceAtLeast(0.dp)),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "CAPTURE TO CLARITY",
                        style = MaterialTheme.typography.labelSmall,
                        color = RecruitTapeTokens.colors.studioAccent
                    )
                    Text(
                        text = "Record any call.\nGet crisp notes.",
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Zero meeting bots. Audio flows seamlessly into speaker-separated notes you can verify in one tap.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(16.dp))
                AnimatedWaveToNotesScene(isActive = isPageVisible)
                Spacer(Modifier.height(16.dp))

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CompactHighlightRow(
                        icon = Icons.Outlined.GraphicEq,
                        title = "One-Tap Studio Capture",
                        subtitle = "Records room & call audio cleanly in the background, even with your screen locked."
                    )
                    CompactHighlightRow(
                        icon = Icons.Outlined.Transcribe,
                        title = "Auto Speaker Split",
                        subtitle = "Separates voices automatically with tap-to-name speaker chips across the transcript."
                    )
                    CompactHighlightRow(
                        icon = Icons.Outlined.AutoAwesome,
                        title = "Smart Auto Notes",
                        subtitle = "Section-wise takeaways with clickable timestamps that jump straight to the exact audio."
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingAudiencePage(isPageVisible: Boolean) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val viewportHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .heightIn(min = (viewportHeight - 40.dp).coerceAtLeast(0.dp)),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "SMART HIRING INTELLIGENCE",
                        style = MaterialTheme.typography.labelSmall,
                        color = RecruitTapeTokens.colors.studioAccent
                    )
                    Text(
                        text = "Every question.\nEvery answer.",
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Automatically identifies the Hiring Manager and pairs every recruiter question with their exact answer.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(16.dp))
                AnimatedHiringQaPrivacyScene(isActive = isPageVisible)
                Spacer(Modifier.height(16.dp))

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CompactHighlightRow(
                        icon = Icons.Outlined.Groups,
                        title = "Auto Hiring Manager Q&A",
                        subtitle = "Detects who answers team questions and organizes each exchange cleanly by topic."
                    )
                    CompactHighlightRow(
                        icon = Icons.Outlined.Badge,
                        title = "No Template Required",
                        subtitle = "Smart Auto works effortlessly out of the box—custom templates stay optional anytime."
                    )
                    CompactHighlightRow(
                        icon = Icons.Outlined.Lock,
                        title = "Private & Local-First",
                        subtitle = "Audio, transcripts, and summaries remain safely on your phone with zero cloud lock-in."
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactHighlightRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    val colors = RecruitTapeTokens.colors
    val isDark = RecruitTapeTokens.prefs.isDarkTheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.78f else 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, colors.hairline),
        shadowElevation = if (isDark) 0.dp else 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.studioAccentContainer,
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.studioAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun OnboardingModelsPage(
    voiceModels: List<LocalModelEntity>,
    llmModels: List<LocalModelEntity>,
    hasLocalVoiceReady: Boolean,
    hasLocalLlmReady: Boolean,
    hasByoVoiceReady: Boolean,
    hasByoLlmReady: Boolean,
    bannerMessage: String?,
    isBannerError: Boolean,
    onDismissBanner: () -> Unit,
    onDownload: (LocalModelEntity) -> Unit,
    onPause: (String) -> Unit
) {
    val voiceReady = hasLocalVoiceReady || hasByoVoiceReady
    val llmReady = hasLocalLlmReady || hasByoLlmReady

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Concise top header
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Set up your AI engines",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Pick one Voice model and one LLM—local or cloud.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!bannerMessage.isNullOrBlank()) {
            item {
                InlineStatusBanner(
                    message = bannerMessage,
                    isError = isBannerError,
                    onDismiss = onDismissBanner
                )
            }
        }

        // Compact 2-step readiness checklist
        item {
            EditorialCard(
                containerColor = if (voiceReady && llmReady) {
                    RecruitTapeTokens.colors.addedContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
                borderColor = if (voiceReady && llmReady) {
                    RecruitTapeTokens.colors.addedInk.copy(alpha = 0.35f)
                } else {
                    RecruitTapeTokens.colors.hairline
                }
            ) {
                ChecklistStepRow(
                    done = voiceReady,
                    label = "1. Voice Model",
                    statusTag = when {
                        hasLocalVoiceReady -> "LOCAL READY"
                        hasByoVoiceReady -> "CLOUD BYO"
                        else -> "REQUIRED"
                    }
                )
                Spacer(Modifier.height(8.dp))
                ChecklistStepRow(
                    done = llmReady,
                    label = "2. Language Model (LLM)",
                    statusTag = when {
                        hasLocalLlmReady -> "LOCAL READY"
                        hasByoLlmReady -> "CLOUD BYO"
                        else -> "REQUIRED"
                    }
                )
            }
        }

        // =====================================================================
        // SECTION 1: VOICE MODELS
        // =====================================================================
        item {
            OnboardingSectionHeading(
                icon = Icons.Outlined.RecordVoiceOver,
                eyebrow = "SECTION 1 · SPEECH-TO-TEXT",
                title = "Voice Models",
                subtitle = "Downloads continue in the status bar if you minimize the app.",
                countLabel = "${voiceModels.size} MODELS",
                isDone = voiceReady
            )
        }
        items(voiceModels, key = { it.id }) { model ->
            OnboardingModelCard(
                model = model,
                onDownload = { onDownload(model) },
                onPause = { onPause(model.id) }
            )
        }

        // =====================================================================
        // SECTION 2: LANGUAGE MODELS (LLM)
        // =====================================================================
        item {
            Spacer(Modifier.height(6.dp))
            OnboardingSectionHeading(
                icon = Icons.Outlined.Psychology,
                eyebrow = "SECTION 2 · MEETING SUMMARIES",
                title = "Language Models (LLM)",
                subtitle = "Condenses multi-speaker transcripts into clean, section-wise notes.",
                countLabel = "${llmModels.size} MODELS",
                isDone = llmReady
            )
        }
        items(llmModels, key = { it.id }) { model ->
            OnboardingModelCard(
                model = model,
                onDownload = { onDownload(model) },
                onPause = { onPause(model.id) }
            )
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun OnboardingSectionHeading(
    icon: ImageVector,
    eyebrow: String,
    title: String,
    subtitle: String,
    countLabel: String,
    isDone: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairlineStrong)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isDone) RecruitTapeTokens.colors.addedInk else RecruitTapeTokens.colors.studioAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = eyebrow,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isDone) RecruitTapeTokens.colors.addedInk else RecruitTapeTokens.colors.studioAccent
                )
            }
            EditorialBadge(
                label = if (isDone) "READY" else countLabel,
                contentColor = if (isDone) RecruitTapeTokens.colors.addedInk else MaterialTheme.colorScheme.onSurfaceVariant,
                containerColor = if (isDone) RecruitTapeTokens.colors.addedContainer else MaterialTheme.colorScheme.surfaceVariant,
                mono = true
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ChecklistStepRow(
    done: Boolean,
    label: String,
    statusTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
                imageVector = if (done) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (done) "Completed" else "Pending",
                tint = if (done) RecruitTapeTokens.colors.addedInk else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (done) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (done) RecruitTapeTokens.colors.addedInk else MaterialTheme.colorScheme.onBackground
            )
        }
        EditorialBadge(
            label = statusTag,
            contentColor = if (done) RecruitTapeTokens.colors.addedInk else MaterialTheme.colorScheme.onSurfaceVariant,
            containerColor = if (done) RecruitTapeTokens.colors.addedContainer else MaterialTheme.colorScheme.surfaceVariant,
            mono = true
        )
    }
}

@Composable
private fun OnboardingModelCard(
    model: LocalModelEntity,
    onDownload: () -> Unit,
    onPause: () -> Unit
) {
    val isReady = model.status == ModelStatus.READY || model.status == ModelStatus.LOADED
    val progress = if (model.sizeBytes > 0L) {
        (model.downloadedBytes.toFloat() / model.sizeBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val colors = RecruitTapeTokens.colors
    val isDark = RecruitTapeTokens.prefs.isDarkTheme

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.86f else 0.98f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isReady) colors.addedInk.copy(alpha = 0.45f) else colors.hairline
        ),
        shadowElevation = if (isDark) 0.dp else 1.5.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Compact aligned main row: model title + metadata on left, centered action button on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = model.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (model.isRecommended) {
                            EditorialBadge(
                                label = "REC",
                                contentColor = colors.studioAccent,
                                containerColor = colors.studioAccentContainer,
                                mono = true
                            )
                        }
                    }
                    Text(
                        text = "${model.family} · ${model.quantization} · ${formatFileSize(model.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Vertically centered, compact, aligned right-side action control
                Box(contentAlignment = Alignment.Center) {
                    when {
                        isReady -> {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = colors.addedContainer,
                                border = BorderStroke(1.dp, colors.addedInk.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Downloaded",
                                        tint = colors.addedInk,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Ready",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.addedInk
                                    )
                                }
                            }
                        }

                        model.status == ModelStatus.NOT_DOWNLOADED || model.status == ModelStatus.FAILED -> {
                            Button(
                                onClick = onDownload,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("onboarding_download_${model.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudDownload,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (model.status == ModelStatus.FAILED) "Retry" else "Get",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

                        model.status == ModelStatus.DOWNLOADING -> {
                            OutlinedButton(
                                onClick = onPause,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("onboarding_pause_${model.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Pause,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Pause", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        model.status == ModelStatus.PAUSED -> {
                            Button(
                                onClick = onDownload,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("onboarding_resume_${model.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Resume", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        model.status == ModelStatus.VERIFYING -> {
                            OutlinedButton(
                                onClick = {},
                                enabled = false,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(40.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("Verifying", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            Text(
                text = model.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (model.status == ModelStatus.DOWNLOADING || model.status == ModelStatus.PAUSED || model.status == ModelStatus.VERIFYING) {
                LinearProgressIndicator(
                    progress = { if (model.status == ModelStatus.VERIFYING) 1f else progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
                Text(
                    text = when (model.status) {
                        ModelStatus.VERIFYING -> "Verifying & preparing model files…"
                        ModelStatus.PAUSED -> "Paused · ${formatFileSize(model.downloadedBytes)} / ${formatFileSize(model.sizeBytes)}"
                        else -> "${(progress * 100).toInt()}% · ${formatFileSize(model.downloadedBytes)} / ${formatFileSize(model.sizeBytes)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!model.errorMessage.isNullOrBlank()) {
                Text(
                    text = model.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.removedInk
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OnboardingByoConfigSheet(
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
                        if (settings.hasByoApiKey) {
                            "API Key (Saved & Encrypted — enter to replace)"
                        } else {
                            "API Key (blank for Local)"
                        }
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

