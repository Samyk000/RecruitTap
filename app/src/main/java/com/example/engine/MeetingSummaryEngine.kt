package com.example.engine

import android.util.Log
import com.example.audio.formatDurationClock
import com.example.data.InferenceEngineMode
import com.example.data.MeetingSummaryEntity
import com.example.data.RecruitTapeRepository
import com.example.data.SettingsRepository
import com.example.data.SpeakerEntity
import com.example.data.SummaryTemplateEntity
import com.example.data.SummaryTemplateSeeder
import com.example.data.TranscriptSegmentEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.roundToInt

private const val TAG = "MeetingSummaryEngine"

data class SummaryProgressUpdate(
    val progress: Float,
    val phaseLabel: String,
    val estimatedRemainingSec: Int?,
    val partialMarkdown: String = ""
)

/**
 * Fast, streaming Meetily-style template-driven meeting summarization engine.
 *
 * Performance techniques:
 * 1. Compact speaker-merged transcript formatting (drops repetitive timestamps, saves ~35% tokens).
 * 2. Native GGUF instruct chat templates + tuned llama.cpp params (flashAttention, batchSize=512,
 *    low temp=0.2, bounded maxTokens) so 2B–4B local models finish cleanly without rambling.
 * 3. Warm RAM model caching: keeps loaded GGUF models resident across regenerations/consecutive calls.
 * 4. Larger single-pass context budget (10K chars local / 32K chars cloud) to avoid unnecessary
 *    multi-pass chunking on normal 15–35 minute meetings.
 * 5. Real token streaming (local LlamaBridge + Cloud SSE) with throughput-calibrated progress & ETA.
 */
class MeetingSummaryEngine(
    private val repository: RecruitTapeRepository,
    private val settingsRepository: SettingsRepository,
    private val localBridge: LocalInferenceBridge,
    private val byoApiClient: ByoApiClient
) {
    private val cancelRequested = AtomicBoolean(false)

    fun cancelActiveGeneration() {
        cancelRequested.set(true)
        localBridge.cancelLlamaGeneration()
        byoApiClient.cancelActiveCall()
    }

    private class MonotonicProgressTracker(
        private val onProgress: (SummaryProgressUpdate) -> Unit
    ) {
        private var highestProgress = 0.04f
        private var lastMarkdown = ""

        @Synchronized
        fun emit(
            progress: Float,
            phaseLabel: String,
            estimatedRemainingSec: Int?,
            partialMarkdown: String? = null
        ) {
            val clamped = progress.coerceIn(0.04f, 1.0f)
            if (clamped > highestProgress) {
                highestProgress = clamped
            }
            if (partialMarkdown != null && partialMarkdown.length >= lastMarkdown.length) {
                lastMarkdown = partialMarkdown
            }
            onProgress(
                SummaryProgressUpdate(
                    progress = highestProgress,
                    phaseLabel = phaseLabel,
                    estimatedRemainingSec = estimatedRemainingSec,
                    partialMarkdown = lastMarkdown
                )
            )
        }

        @Synchronized
        fun currentProgress(): Float = highestProgress
    }

    suspend fun generateSummary(
        meetingId: Long,
        templateId: String?,
        onProgress: (SummaryProgressUpdate) -> Unit = {}
    ): Result<MeetingSummaryEntity> = withContext(Dispatchers.IO) {
        cancelRequested.set(false)
        val tracker = MonotonicProgressTracker(onProgress)
        try {
            tracker.emit(
                progress = 0.04f,
                phaseLabel = "Preparing transcript…",
                estimatedRemainingSec = null
            )
            val meeting = repository.getMeetingById(meetingId)
                ?: return@withContext Result.failure(IllegalArgumentException("Meeting not found."))
            val transcript = repository.getTranscript(meetingId)
            if (transcript.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("Transcribe this meeting first before generating a summary.")
                )
            }
            val speakers = repository.getSpeakers(meetingId)
            val settings = settingsRepository.getCurrentSettings()

            val targetTemplateId = templateId?.takeIf { it.isNotBlank() }
                ?: settings.defaultSummaryTemplateId
            val template = repository.getTemplateById(targetTemplateId)
                ?: SummaryTemplateSeeder.builtInTemplates().first()

            val formattedTranscript = formatCompactSpeakerTranscript(transcript, speakers)
            val useLocal = settings.llmMode == InferenceEngineMode.LOCAL_ON_DEVICE
            val modelLabel: String
            val byoKey: String

            // Baseline initial ETA before real token throughput is observed
            val maxSinglePassChars = if (useLocal) 10_000 else 32_000
            val chunkSizeChars = if (useLocal) 7_500 else 24_000
            val needsChunking = formattedTranscript.length > maxSinglePassChars
            val chunks = if (needsChunking) {
                splitTranscriptChunks(formattedTranscript, chunkSizeChars)
            } else {
                emptyList()
            }

            if (useLocal) {
                val llmModel = repository.resolveLocalLlmModel(settings.selectedLocalLlmModelId)
                    ?: throw IllegalStateException(
                        "No local LLM is downloaded. Open Settings → Local Models to download Gemma 2, Llama 3.2, or Qwen, or switch Meeting Summary to Cloud BYO."
                    )
                val path = llmModel.localFilePath
                    ?: throw IllegalStateException("Selected LLM (${llmModel.name}) has no local file path.")
                val alreadyWarm = localBridge.isLlamaModelWarm(path)
                if (!alreadyWarm) {
                    val totalInitialEta = estimateInitialSeconds(
                        useLocal = true,
                        alreadyWarm = false,
                        transcriptChars = formattedTranscript.length,
                        chunkCount = chunks.size
                    )
                    val loadPhaseLabel = "Loading ${llmModel.name} into RAM…"
                    tracker.emit(
                        progress = 0.06f,
                        phaseLabel = loadPhaseLabel,
                        estimatedRemainingSec = totalInitialEta
                    )
                    coroutineScope {
                        val loadStartMs = System.currentTimeMillis()
                        val loadHeartbeat = launch {
                            while (isActive && !cancelRequested.get()) {
                                delay(250L)
                                val elapsedSec = (System.currentTimeMillis() - loadStartMs) / 1000f
                                // Smooth asymptotic glide from 6% -> 16% during model weights mapping
                                val loadFraction = 1f - exp(-elapsedSec / 3.6f)
                                val p = 0.06f + 0.10f * loadFraction
                                val remaining = (totalInitialEta - elapsedSec.roundToInt()).coerceAtLeast(3)
                                tracker.emit(
                                    progress = p.coerceAtMost(0.16f),
                                    phaseLabel = loadPhaseLabel,
                                    estimatedRemainingSec = remaining
                                )
                            }
                        }
                        try {
                            localBridge.loadLlamaModel(path).getOrThrow()
                        } finally {
                            loadHeartbeat.cancel()
                        }
                    }
                    repository.markModelLoaded(llmModel)
                }
                modelLabel = llmModel.name
                byoKey = ""
            } else {
                byoKey = settingsRepository.getDecryptedByoApiKey()
                val isLocalLoopback = settings.byoBaseUrl.startsWith("http://127.0.0.1") ||
                    settings.byoBaseUrl.startsWith("http://localhost") ||
                    settings.byoBaseUrl.startsWith("http://10.0.2.2")
                if (byoKey.isBlank() && !isLocalLoopback) {
                    throw IllegalStateException(
                        "Cloud BYO API key is missing. Add your API key in Settings → Cloud BYO or switch Meeting Summary to Local On-Device."
                    )
                }
                modelLabel = "Cloud · ${settings.byoModelId}"
            }

            val systemPrompt = buildSummarySystemPrompt(template)
            val finalMarkdown = if (!needsChunking) {
                val expectedChars = estimateTargetSummaryChars(formattedTranscript.length, template)
                val baselineCharsPerSec = if (useLocal) 44f else 170f
                val startRange = maxOf(0.16f, tracker.currentProgress())
                val endRange = 0.96f
                val userPrompt = buildSinglePassUserPrompt(meeting.title, template, formattedTranscript)

                streamWithProgress(
                    useLocal = useLocal,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    maxTokens = if (useLocal) 680 else 960,
                    byoBaseUrl = settings.byoBaseUrl,
                    byoModelId = settings.byoModelId,
                    byoApiKey = byoKey,
                    prefillPhaseLabel = "Reading conversation with $modelLabel…",
                    generatingPhaseLabel = "Writing structured notes…",
                    startProgress = startRange,
                    endProgress = endRange,
                    expectedChars = expectedChars,
                    baselineCharsPerSec = baselineCharsPerSec,
                    emitPartialPreview = true,
                    tracker = tracker
                )
            } else {
                // Multi-pass Map-Reduce for very long 45–90 minute calls
                val totalSteps = chunks.size + 1
                val baseStart = maxOf(0.16f, tracker.currentProgress())
                val stepSpan = (0.96f - baseStart) / totalSteps
                val partialNotes = mutableListOf<String>()
                val baselineCharsPerSec = if (useLocal) 44f else 170f

                chunks.forEachIndexed { idx, chunkText ->
                    val stepStart = baseStart + idx * stepSpan
                    val stepEnd = stepStart + stepSpan
                    val chunkSystem = """
                        Extract every concrete detail, question asked, clarification or answer given, skill, tool, and constraint from this meeting excerpt.
                        Stay strictly faithful to what was spoken. Output concise Markdown bullets only.
                    """.trimIndent()
                    val chunkUser = "Meeting: ${meeting.title} (Part ${idx + 1}/${chunks.size})\n\n$chunkText"
                    val partLabel = "Condensing part ${idx + 1} of ${chunks.size}…"

                    val condensed = streamWithProgress(
                        useLocal = useLocal,
                        systemPrompt = chunkSystem,
                        userPrompt = chunkUser,
                        maxTokens = 360,
                        byoBaseUrl = settings.byoBaseUrl,
                        byoModelId = settings.byoModelId,
                        byoApiKey = byoKey,
                        prefillPhaseLabel = "Reading part ${idx + 1} of ${chunks.size}…",
                        generatingPhaseLabel = partLabel,
                        startProgress = stepStart,
                        endProgress = stepEnd,
                        expectedChars = 650,
                        baselineCharsPerSec = baselineCharsPerSec,
                        extraRemainingChars = (chunks.size - 1 - idx) * 650 + 1300,
                        emitPartialPreview = false,
                        tracker = tracker
                    )
                    partialNotes.add("### Part ${idx + 1}\n$condensed")
                }

                val synthStart = maxOf(baseStart + chunks.size * stepSpan, tracker.currentProgress())
                val combinedNotes = partialNotes.joinToString("\n\n")
                val synthesisPrompt = buildSynthesisUserPrompt(meeting.title, template, combinedNotes)

                streamWithProgress(
                    useLocal = useLocal,
                    systemPrompt = systemPrompt,
                    userPrompt = synthesisPrompt,
                    maxTokens = if (useLocal) 720 else 1024,
                    byoBaseUrl = settings.byoBaseUrl,
                    byoModelId = settings.byoModelId,
                    byoApiKey = byoKey,
                    prefillPhaseLabel = "Synthesizing meeting sections…",
                    generatingPhaseLabel = "Assembling final sections…",
                    startProgress = synthStart,
                    endProgress = 0.96f,
                    expectedChars = 1350,
                    baselineCharsPerSec = baselineCharsPerSec,
                    emitPartialPreview = true,
                    tracker = tracker
                )
            }

            tracker.emit(
                progress = 0.98f,
                phaseLabel = "Finalizing notes…",
                estimatedRemainingSec = 1,
                partialMarkdown = sanitizeMarkdownOutput(finalMarkdown)
            )

            if (cancelRequested.get()) {
                throw CancellationException("Summary generation canceled by user")
            }
            ensureActive()

            val cleanedMarkdown = sanitizeMarkdownOutput(finalMarkdown)
            if (cleanedMarkdown.isBlank()) {
                throw IllegalStateException("The language model returned an empty summary. Try regenerating or switching models.")
            }

            val existing = repository.getSummaryForMeeting(meetingId)
            val entity = MeetingSummaryEntity(
                id = existing?.id ?: 0L,
                meetingId = meetingId,
                templateId = template.id,
                templateTitle = template.title,
                markdownContent = cleanedMarkdown,
                modelUsed = modelLabel,
                updatedAt = System.currentTimeMillis()
            )
            repository.saveSummary(entity)
            settingsRepository.setDefaultSummaryTemplateId(template.id)
            tracker.emit(
                progress = 1.0f,
                phaseLabel = "Summary ready",
                estimatedRemainingSec = 0,
                partialMarkdown = cleanedMarkdown
            )
            Result.success(entity)
        } catch (ce: CancellationException) {
            localBridge.cancelLlamaGeneration()
            byoApiClient.cancelActiveCall()
            throw ce
        } catch (e: Exception) {
            if (cancelRequested.get()) {
                throw CancellationException("Summary generation canceled by user", e)
            }
            Log.e(TAG, "Meeting summarization failed", e)
            Result.failure(e)
        }
    }

    private suspend fun streamWithProgress(
        useLocal: Boolean,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int,
        byoBaseUrl: String,
        byoModelId: String,
        byoApiKey: String,
        prefillPhaseLabel: String,
        generatingPhaseLabel: String,
        startProgress: Float,
        endProgress: Float,
        expectedChars: Int,
        baselineCharsPerSec: Float,
        extraRemainingChars: Int = 0,
        emitPartialPreview: Boolean,
        tracker: MonotonicProgressTracker
    ): String = coroutineScope {
        val acc = StringBuilder()
        val stateLock = Any()

        val stepStartMs = System.currentTimeMillis()
        val span = (endProgress - startProgress).coerceAtLeast(0.05f)
        // Reserve ~22% of this step's span for prompt prefill / cloud time-to-first-token
        val prefillCeiling = startProgress + span * 0.22f
        val estimatedPrefillSec = if (useLocal) {
            (userPrompt.length / 700f).coerceIn(2.5f, 16f)
        } else {
            (1.6f + userPrompt.length / 18_000f).coerceIn(1.8f, 6f)
        }
        val initialGenSec = ceil((expectedChars + extraRemainingChars) / baselineCharsPerSec)
        val initialStepTotalSec = (estimatedPrefillSec + initialGenSec).roundToInt().coerceAtLeast(3)

        var firstTokenAtMs = 0L
        var lastTokenAtMs = 0L
        var genStartProgress = prefillCeiling
        var smoothedRate = baselineCharsPerSec
        var lastCalibratedEtaSec = initialGenSec
        var lastCalibratedAtMs = stepStartMs
        var lastPreviewAtMs = 0L

        tracker.emit(
            progress = startProgress,
            phaseLabel = prefillPhaseLabel,
            estimatedRemainingSec = initialStepTotalSec
        )

        // 250ms monotonic progress & 1s ticking ETA heartbeat — prevents ANY perceived freeze
        val heartbeatJob = launch {
            while (isActive && !cancelRequested.get()) {
                delay(250L)
                val now = System.currentTimeMillis()
                synchronized(stateLock) {
                    if (firstTokenAtMs == 0L) {
                        // Phase A: Smooth asymptotic glide while evaluating prompt / waiting for first token
                        val elapsedSec = (now - stepStartMs) / 1000f
                        val prefillFraction = 1f - exp(-elapsedSec / estimatedPrefillSec)
                        val mapped = startProgress + (prefillCeiling - startProgress) * prefillFraction
                        val remainingSec = (initialStepTotalSec - elapsedSec.roundToInt()).coerceAtLeast(2)
                        tracker.emit(
                            progress = mapped.coerceAtMost(prefillCeiling),
                            phaseLabel = prefillPhaseLabel,
                            estimatedRemainingSec = remainingSec
                        )
                    } else {
                        // Phase B: Smooth inter-token glide + live ticking countdown between token bursts
                        val sinceLastCalibrationSec = (now - lastCalibratedAtMs) / 1000f
                        val tickedEta = (lastCalibratedEtaSec - sinceLastCalibrationSec)
                            .let { ceil(it).toInt() }
                            .coerceAtLeast(1)

                        val sinceLastTokenSec = (now - lastTokenAtMs) / 1000f
                        val currentP = tracker.currentProgress()
                        val softCap = (endProgress - 0.012f).coerceAtLeast(currentP)
                        val nudgedP = if (sinceLastTokenSec >= 0.25f && currentP < softCap) {
                            (currentP + 0.0018f).coerceAtMost(softCap)
                        } else {
                            currentP
                        }
                        tracker.emit(
                            progress = nudgedP,
                            phaseLabel = generatingPhaseLabel,
                            estimatedRemainingSec = tickedEta
                        )
                    }
                }
            }
        }

        val handleDelta: (String) -> Unit = { delta ->
            val now = System.currentTimeMillis()
            var emitProgress = 0f
            var emitEta = 1
            var previewSnapshot: String? = null
            var shouldEmit = false

            synchronized(stateLock) {
                if (firstTokenAtMs == 0L) {
                    firstTokenAtMs = now
                    genStartProgress = tracker.currentProgress().coerceIn(startProgress, prefillCeiling)
                }
                lastTokenAtMs = now
                acc.append(delta)

                if (now - lastPreviewAtMs >= 180L || acc.length <= 20) {
                    lastPreviewAtMs = now
                    val generatedChars = acc.length
                    val elapsedGenSec = ((now - firstTokenAtMs).coerceAtLeast(250L)) / 1000f
                    if (elapsedGenSec >= 0.7f && generatedChars >= 20) {
                        val instantRate = (generatedChars / elapsedGenSec).coerceIn(10f, 520f)
                        smoothedRate = smoothedRate * 0.65f + instantRate * 0.35f
                    }
                    // Adaptive soft ceiling so progress keeps moving smoothly even on longer outputs
                    val dynamicTarget = maxOf(expectedChars.toFloat(), generatedChars * 1.14f)
                    val stepFraction = (generatedChars / dynamicTarget).coerceIn(0.02f, 0.97f)
                    emitProgress = genStartProgress + (endProgress - genStartProgress) * stepFraction

                    val remainingCharsThisStep = (dynamicTarget - generatedChars).coerceAtLeast(35f)
                    val totalRemainingChars = remainingCharsThisStep + extraRemainingChars
                    lastCalibratedEtaSec = (totalRemainingChars / smoothedRate).coerceAtLeast(1f)
                    lastCalibratedAtMs = now
                    emitEta = ceil(lastCalibratedEtaSec).toInt().coerceAtLeast(1)
                    if (emitPartialPreview) {
                        previewSnapshot = sanitizeMarkdownOutput(acc.toString())
                    }
                    shouldEmit = true
                }
            }

            if (shouldEmit) {
                tracker.emit(
                    progress = emitProgress.coerceIn(startProgress, endProgress - 0.005f),
                    phaseLabel = generatingPhaseLabel,
                    estimatedRemainingSec = emitEta,
                    partialMarkdown = previewSnapshot
                )
            }
        }

        try {
            if (useLocal) {
                localBridge.generateLlamaChatStream(
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    maxTokens = maxTokens,
                    onToken = handleDelta
                ).getOrThrow()
            } else {
                byoApiClient.generateChatCompletionStream(
                    baseUrl = byoBaseUrl,
                    modelId = byoModelId,
                    apiKey = byoApiKey,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    maxTokens = maxTokens,
                    onToken = handleDelta
                ).getOrThrow()
            }
        } finally {
            heartbeatJob.cancel()
        }
    }

    private fun estimateTargetSummaryChars(transcriptChars: Int, template: SummaryTemplateEntity): Int {
        val sectionCount = template.markdownSections.lines().count { it.trim().startsWith("##") }.coerceIn(2, 6)
        val base = sectionCount * 280
        val scaled = (transcriptChars * 0.22f).toInt().coerceIn(550, 1750)
        return ((base + scaled) / 2).coerceIn(650, 1800)
    }

    private fun estimateInitialSeconds(
        useLocal: Boolean,
        alreadyWarm: Boolean,
        transcriptChars: Int,
        chunkCount: Int
    ): Int {
        val loadSec = if (useLocal && !alreadyWarm) 6 else 0
        val evalSec = if (useLocal) (transcriptChars / 900).coerceIn(2, 14) else 2
        val genSec = if (useLocal) {
            if (chunkCount > 0) (chunkCount + 1) * 14 else 16
        } else {
            if (chunkCount > 0) (chunkCount + 1) * 4 else 5
        }
        return (loadSec + evalSec + genSec).coerceAtLeast(3)
    }

    private fun buildSummarySystemPrompt(template: SummaryTemplateEntity): String = """
        You are an expert meeting note-taker. Read the multi-speaker transcript and produce concise, scannable Markdown notes capturing every important detail, question asked, and clarification or answer given.

        RULES:
        1. Follow the exact Markdown section headings (## ...) from the template below.
        2. Never invent facts, tools, or answers that were not spoken.
        3. If a section has no relevant items, write "- None mentioned."
        4. Use crisp bullets ("- ") and **bold** labels. Never wrap output in code fences.
        5. Be concise and direct so the reader can update documents quickly.

        TEMPLATE: ${template.title}
        ${template.markdownSections}
    """.trimIndent()

    private fun buildSinglePassUserPrompt(
        meetingTitle: String,
        template: SummaryTemplateEntity,
        formattedTranscript: String
    ): String = """
        Meeting: $meetingTitle
        Template: ${template.title}

        Transcript:
        $formattedTranscript

        Write the structured Markdown summary now using the exact template headings.
    """.trimIndent()

    private fun buildSynthesisUserPrompt(
        meetingTitle: String,
        template: SummaryTemplateEntity,
        combinedNotes: String
    ): String = """
        Meeting: $meetingTitle
        Template: ${template.title}

        Condensed notes from all parts of the meeting:
        $combinedNotes

        Merge and deduplicate into one clean Markdown summary following the exact template headings.
    """.trimIndent()

    /**
     * Compact transcript formatter: merges consecutive turns from the same speaker and adds
     * lightweight periodic time anchors (~every 2 minutes) to cut redundant prompt tokens by ~35%.
     */
    private fun formatCompactSpeakerTranscript(
        segments: List<TranscriptSegmentEntity>,
        speakers: List<SpeakerEntity>
    ): String {
        val speakerMap = speakers.associateBy { it.speakerKey }
        val sb = StringBuilder()
        var lastSpeakerKey: String? = null
        var lastTimeMarkerMs = -120_000L

        for (seg in segments) {
            val cleanText = seg.text.trim()
            if (cleanText.isEmpty()) continue
            val spk = speakerMap[seg.speakerKey]
            val name = buildString {
                append(spk?.displayName ?: seg.speakerKey)
                if (!spk?.roleTag.isNullOrBlank()) {
                    append(" (")
                    append(spk!!.roleTag)
                    append(")")
                }
            }

            if (seg.startMs - lastTimeMarkerMs >= 120_000L) {
                if (sb.isNotEmpty()) sb.append("\n")
                sb.append("[").append(formatDurationClock(seg.startMs)).append("]\n")
                lastTimeMarkerMs = seg.startMs
                lastSpeakerKey = null
            }

            if (seg.speakerKey == lastSpeakerKey) {
                sb.append(" ").append(cleanText)
            } else {
                if (sb.isNotEmpty() && !sb.endsWith("\n")) sb.append("\n")
                sb.append(name).append(": ").append(cleanText)
                lastSpeakerKey = seg.speakerKey
            }
        }
        return sb.toString().trim()
    }

    private fun splitTranscriptChunks(text: String, chunkSizeChars: Int): List<String> {
        val lines = text.lines()
        val chunks = mutableListOf<String>()
        val current = StringBuilder()
        for (line in lines) {
            if (current.length + line.length + 1 > chunkSizeChars && current.isNotEmpty()) {
                chunks.add(current.toString().trim())
                val tail = current.toString().lines().takeLast(2).joinToString("\n")
                current.clear()
                if (tail.isNotBlank()) {
                    current.append(tail).append("\n")
                }
            }
            current.append(line).append("\n")
        }
        if (current.isNotBlank()) {
            chunks.add(current.toString().trim())
        }
        return chunks
    }

    private fun sanitizeMarkdownOutput(raw: String): String {
        var text = raw.trim()
        if (text.startsWith("```")) {
            text = text.removePrefix("```markdown").removePrefix("```md").removePrefix("```").trim()
            if (text.endsWith("```")) {
                text = text.removeSuffix("```").trim()
            }
        }
        return text
    }
}
