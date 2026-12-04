package com.example.engine

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import com.example.audio.formatDurationClock
import com.example.data.InferenceEngineMode
import com.example.data.LocalModelEntity
import com.example.data.MeetingSummaryEntity
import com.example.data.ModelSpeedCalibration
import com.example.data.RecruitTapeRepository
import com.example.data.SettingsRepository
import com.example.data.SpeakerEntity
import com.example.data.SummaryTemplateEntity
import com.example.data.SummaryTemplateSeeder
import com.example.data.TranscriptSegmentEntity
import com.example.data.VadSegmentEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp

private const val TAG = "MeetingSummaryEngine"

enum class SummaryStage {
    LOADING_MODEL,
    READING_TRANSCRIPT,
    ANALYZING_CHUNK,
    WRITING_SUMMARY,
    COMPLETE
}

/**
 * Unified, time-synced progress telemetry spanning the entire Meetily-inspired summary pipeline:
 *  - Stage 1 (LOADING_MODEL): 0% -> 12% only on cold RAM load (skipped instantly when warm).
 *  - Stage 2 (READING_TRANSCRIPT / ANALYZING_CHUNK): Smoothly fills its calibrated slice of the
 *    bar based on exact prompt token count divided by the device's self-calibrated prefill speed.
 *  - Stage 3 (WRITING_SUMMARY): Seamlessly continues from the exact prefill endpoint to 100%,
 *    driven by live generated tokens and observed tok/s.
 *  - Bar fill, percentage, and remaining seconds ALWAYS stay tightly synchronized from a single
 *    unified timeline, and the finished Markdown summary is revealed cleanly all at once.
 */
data class SummaryProgressUpdate(
    val stage: SummaryStage,
    val phaseLabel: String,
    val elapsedSec: Int,
    val progress: Float,
    val estimatedRemainingSec: Int?
)

class MeetingSummaryEngine(
    private val context: Context,
    private val repository: RecruitTapeRepository,
    private val settingsRepository: SettingsRepository,
    private val localBridge: LocalInferenceBridge,
    private val byoApiClient: ByoApiClient
) {
    private val cancelRequested = AtomicBoolean(false)

    private data class ContextBudget(
        val modelBucket: String,
        val maxContextLength: Int,
        val maxSinglePassChars: Int,
        val chunkSizeChars: Int,
        val singlePassMaxTokens: Int,
        val synthesisMaxTokens: Int,
        val estimatedColdLoadSec: Float
    )

    private data class PassResult(
        val text: String,
        val observedPrefillTokPerSec: Float?,
        val observedDecodeCharsPerSec: Float?
    )

    fun cancelActiveGeneration() {
        cancelRequested.set(true)
        localBridge.cancelLlamaGeneration()
        byoApiClient.cancelActiveCall()
    }

    private class UnifiedProgressTracker(
        private val sessionStartMs: Long,
        private val onProgress: (SummaryProgressUpdate) -> Unit
    ) {
        @Volatile
        var currentProgress: Float = 0.01f
            private set

        fun elapsedSeconds(): Int =
            ((System.currentTimeMillis() - sessionStartMs).coerceAtLeast(0L) / 1000L).toInt()

        @Synchronized
        fun emit(
            stage: SummaryStage,
            phaseLabel: String,
            targetProgress: Float,
            estimatedRemainingSec: Int?
        ) {
            val clamped = if (stage == SummaryStage.COMPLETE) {
                1.0f
            } else {
                maxOf(currentProgress, targetProgress.coerceIn(0.01f, 0.99f))
            }
            currentProgress = clamped
            onProgress(
                SummaryProgressUpdate(
                    stage = stage,
                    phaseLabel = phaseLabel,
                    elapsedSec = elapsedSeconds(),
                    progress = clamped,
                    estimatedRemainingSec = estimatedRemainingSec?.coerceAtLeast(if (stage == SummaryStage.COMPLETE) 0 else 1)
                )
            )
        }
    }

    suspend fun generateSummary(
        meetingId: Long,
        templateId: String?,
        onProgress: (SummaryProgressUpdate) -> Unit = {}
    ): Result<MeetingSummaryEntity> = withContext(Dispatchers.IO) {
        cancelRequested.set(false)
        val sessionStartMs = System.currentTimeMillis()
        val tracker = UnifiedProgressTracker(sessionStartMs, onProgress)

        try {
            tracker.emit(
                stage = SummaryStage.LOADING_MODEL,
                phaseLabel = "Preparing transcript…",
                targetProgress = 0.02f,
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
            val vadSegments = repository.getVadSegments(meetingId)
            val settings = settingsRepository.getCurrentSettings()

            val targetTemplateId = templateId?.takeIf { it.isNotBlank() }
                ?: settings.defaultSummaryTemplateId
            val isSmartAuto = targetTemplateId == SummaryTemplateSeeder.AUTO_SMART_TEMPLATE_ID
            val template: SummaryTemplateEntity? = if (isSmartAuto) {
                null
            } else {
                repository.getTemplateById(targetTemplateId)
            }
            val effectiveTemplateId = template?.id ?: SummaryTemplateSeeder.AUTO_SMART_TEMPLATE_ID
            val effectiveTemplateTitle = template?.title ?: SummaryTemplateSeeder.AUTO_SMART_TITLE

            val formattedTranscript = formatCompactSpeakerTranscript(transcript, speakers)
            val bookmarksBlock = buildBookmarksContextBlock(vadSegments, transcript, speakers)
            val speakerRoster = buildSpeakerRosterLine(speakers)
            val durationLabel = formatDurationClock(meeting.durationMs)
            val useLocal = settings.llmMode == InferenceEngineMode.LOCAL_ON_DEVICE

            val llmModel = if (useLocal) {
                repository.resolveLocalLlmModel(settings.selectedLocalLlmModelId)
                    ?: throw IllegalStateException(
                        "No local LLM is downloaded. Open Settings → Local Models to download Gemma 2, Llama 3.2, or Qwen, or switch Meeting Summary to Cloud BYO."
                    )
            } else {
                null
            }

            val budget = resolveContextBudget(useLocal = useLocal, localModel = llmModel)
            val calibration = settingsRepository.getModelSpeedCalibration(budget.modelBucket)

            val systemPrompt = buildSummarySystemPrompt(
                template = template,
                hasBookmarks = bookmarksBlock.isNotBlank(),
                hasSpeakers = speakers.isNotEmpty()
            )
            val needsChunking = formattedTranscript.length > budget.maxSinglePassChars
            val chunks = if (needsChunking) {
                splitTranscriptBoundarySafe(formattedTranscript, budget.chunkSizeChars)
            } else {
                emptyList()
            }

            // Right-size the llama.cpp context window to the actual meeting length so short calls
            // don't waste RAM/prefill time on an oversized 4K–6K KV cache.
            val singlePassPromptPreviewChars = systemPrompt.length + formattedTranscript.length + bookmarksBlock.length + 280
            val requiredTokens = if (!needsChunking) {
                (singlePassPromptPreviewChars / 3.4f).toInt() + budget.singlePassMaxTokens + 256
            } else {
                ((budget.chunkSizeChars + 900) / 3.4f).toInt() + budget.synthesisMaxTokens + 256
            }
            val rightSizedContext = when {
                requiredTokens <= 1900 -> 2048
                requiredTokens <= 2900 -> 3072
                requiredTokens <= 3900 -> 4096
                else -> budget.maxContextLength
            }.coerceAtMost(budget.maxContextLength)

            val modelLabel: String
            val byoKey: String
            val postLoadProgressStart: Float

            // Pre-compute overall run time estimate for synchronized initial countdown
            val estimatedWorkSecAfterLoad = estimateTotalWorkSeconds(
                needsChunking = needsChunking,
                promptChars = singlePassPromptPreviewChars,
                chunks = chunks,
                template = template,
                transcriptChars = formattedTranscript.length,
                calibration = calibration
            )

            if (useLocal) {
                val model = llmModel!!
                val path = model.localFilePath
                    ?: throw IllegalStateException("Selected LLM (${model.name}) has no local file path.")
                val alreadyWarm = localBridge.isLlamaModelWarm(path, rightSizedContext)
                if (!alreadyWarm) {
                    val loadSliceEnd = 0.12f
                    val estLoadSec = budget.estimatedColdLoadSec
                    val loadStartMs = System.currentTimeMillis()
                    val loadPhaseLabel = "Loading ${model.name}…"
                    tracker.emit(
                        stage = SummaryStage.LOADING_MODEL,
                        phaseLabel = loadPhaseLabel,
                        targetProgress = 0.03f,
                        estimatedRemainingSec = ceil(estLoadSec + estimatedWorkSecAfterLoad).toInt()
                    )
                    coroutineScope {
                        val loadTicker = launch {
                            while (isActive && !cancelRequested.get()) {
                                delay(120L)
                                val loadElapsed = (System.currentTimeMillis() - loadStartMs) / 1000f
                                val rawRatio = loadElapsed / estLoadSec.coerceAtLeast(1.2f)
                                val smoothRatio = (1f - exp(-rawRatio * 1.35f)).coerceIn(0.02f, 0.96f)
                                val p = 0.03f + smoothRatio * (loadSliceEnd - 0.03f)
                                val remLoad = (estLoadSec - loadElapsed).coerceAtLeast(1f)
                                tracker.emit(
                                    stage = SummaryStage.LOADING_MODEL,
                                    phaseLabel = loadPhaseLabel,
                                    targetProgress = p,
                                    estimatedRemainingSec = ceil(remLoad + estimatedWorkSecAfterLoad).toInt()
                                )
                            }
                        }
                        try {
                            localBridge.loadLlamaModel(path, rightSizedContext).getOrThrow()
                        } finally {
                            loadTicker.cancel()
                        }
                    }
                    repository.markModelLoaded(model)
                    postLoadProgressStart = loadSliceEnd
                } else {
                    postLoadProgressStart = 0.04f
                }
                modelLabel = model.name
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
                postLoadProgressStart = 0.04f
            }

            val observedPrefillSamples = mutableListOf<Float>()
            val observedDecodeSamples = mutableListOf<Float>()

            val finalMarkdown = if (!needsChunking) {
                val targetChars = estimateTargetSummaryChars(formattedTranscript.length, template).toFloat()
                val userPrompt = buildSinglePassUserPrompt(
                    meetingTitle = meeting.title,
                    durationLabel = durationLabel,
                    speakerRoster = speakerRoster,
                    bookmarksBlock = bookmarksBlock,
                    template = template,
                    formattedTranscript = formattedTranscript
                )
                val promptTokens = ((systemPrompt.length + userPrompt.length) / 3.8f).coerceAtLeast(64f)
                val estPrefillSec = (promptTokens / calibration.prefillTokensPerSec).coerceAtLeast(0.6f)
                val estDecodeSec = (targetChars / calibration.decodeCharsPerSec).coerceAtLeast(1.2f)
                val prefillWeight = (estPrefillSec / (estPrefillSec + estDecodeSec)).coerceIn(0.24f, 0.56f)
                val readEndProgress = postLoadProgressStart + (0.98f - postLoadProgressStart) * prefillWeight

                val passResult = runTimedPass(
                    useLocal = useLocal,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    maxTokens = budget.singlePassMaxTokens,
                    contextLength = rightSizedContext,
                    byoBaseUrl = settings.byoBaseUrl,
                    byoModelId = settings.byoModelId,
                    byoApiKey = byoKey,
                    readStage = SummaryStage.READING_TRANSCRIPT,
                    readLabel = "Reading transcript…",
                    writeStage = SummaryStage.WRITING_SUMMARY,
                    writeLabel = "Writing summary…",
                    passStartProgress = postLoadProgressStart,
                    readEndProgress = readEndProgress,
                    passEndProgress = 0.988f,
                    expectedOutputChars = targetChars,
                    remainingWorkAfterPassSec = 0f,
                    calibration = calibration,
                    tracker = tracker
                )
                passResult.observedPrefillTokPerSec?.let { observedPrefillSamples.add(it) }
                passResult.observedDecodeCharsPerSec?.let { observedDecodeSamples.add(it) }
                passResult.text
            } else {
                // Meetily-inspired gap-free Map-Reduce for long 30–90+ minute recordings
                val mapStart = postLoadProgressStart
                val mapEnd = 0.72f
                val slicePerChunk = (mapEnd - mapStart) / chunks.size.coerceAtLeast(1)
                val perChunkTargetChars = 540f
                val synthTargetChars = estimateTargetSummaryChars(formattedTranscript.length, template).toFloat()
                val partialNotes = mutableListOf<String>()

                val estSynthSec = ((chunks.size * perChunkTargetChars + 900f) / 3.8f) / calibration.prefillTokensPerSec +
                    (synthTargetChars / calibration.decodeCharsPerSec)

                chunks.forEachIndexed { idx, chunkText ->
                    val chunkSystem = """
                        Extract the key discussion points, context, questions and answers, decisions, and action items from this part of the conversation.
                        Keep speaker names and inline [MM:SS] timestamps when helpful. Stay strictly faithful to what was spoken. Output concise Markdown bullets only.
                    """.trimIndent()
                    val chunkUser = "Recording: ${meeting.title} ($durationLabel · Part ${idx + 1}/${chunks.size})\n$speakerRoster\n\n$chunkText"

                    val chunkStartP = mapStart + idx * slicePerChunk
                    val chunkEndP = mapStart + (idx + 1) * slicePerChunk
                    val chunkReadEndP = chunkStartP + slicePerChunk * 0.48f

                    val remainingChunksAfter = (chunks.size - 1 - idx).coerceAtLeast(0)
                    val estOneChunkSec = ((chunkText.length + 350) / 3.8f) / calibration.prefillTokensPerSec +
                        (perChunkTargetChars / calibration.decodeCharsPerSec)
                    val trailingSec = remainingChunksAfter * estOneChunkSec + estSynthSec

                    val chunkRes = runTimedPass(
                        useLocal = useLocal,
                        systemPrompt = chunkSystem,
                        userPrompt = chunkUser,
                        maxTokens = 340,
                        contextLength = rightSizedContext,
                        byoBaseUrl = settings.byoBaseUrl,
                        byoModelId = settings.byoModelId,
                        byoApiKey = byoKey,
                        readStage = SummaryStage.READING_TRANSCRIPT,
                        readLabel = "Reading part ${idx + 1} of ${chunks.size}…",
                        writeStage = SummaryStage.ANALYZING_CHUNK,
                        writeLabel = "Extracting part ${idx + 1} of ${chunks.size}…",
                        passStartProgress = chunkStartP,
                        readEndProgress = chunkReadEndP,
                        passEndProgress = chunkEndP,
                        expectedOutputChars = perChunkTargetChars,
                        remainingWorkAfterPassSec = trailingSec,
                        calibration = calibration,
                        tracker = tracker
                    )
                    chunkRes.observedPrefillTokPerSec?.let { observedPrefillSamples.add(it) }
                    chunkRes.observedDecodeCharsPerSec?.let { observedDecodeSamples.add(it) }
                    partialNotes.add("### Part ${idx + 1}\n${sanitizeMarkdownOutput(chunkRes.text)}")
                }

                val combinedNotes = partialNotes.joinToString("\n\n")
                val synthesisPrompt = buildSynthesisUserPrompt(
                    meetingTitle = meeting.title,
                    durationLabel = durationLabel,
                    speakerRoster = speakerRoster,
                    bookmarksBlock = bookmarksBlock,
                    template = template,
                    combinedNotes = combinedNotes
                )

                val synthRes = runTimedPass(
                    useLocal = useLocal,
                    systemPrompt = systemPrompt,
                    userPrompt = synthesisPrompt,
                    maxTokens = budget.synthesisMaxTokens,
                    contextLength = rightSizedContext,
                    byoBaseUrl = settings.byoBaseUrl,
                    byoModelId = settings.byoModelId,
                    byoApiKey = byoKey,
                    readStage = SummaryStage.ANALYZING_CHUNK,
                    readLabel = "Combining all ${chunks.size} parts…",
                    writeStage = SummaryStage.WRITING_SUMMARY,
                    writeLabel = "Writing final summary…",
                    passStartProgress = mapEnd,
                    readEndProgress = 0.80f,
                    passEndProgress = 0.988f,
                    expectedOutputChars = synthTargetChars,
                    remainingWorkAfterPassSec = 0f,
                    calibration = calibration,
                    tracker = tracker
                )
                synthRes.observedPrefillTokPerSec?.let { observedPrefillSamples.add(it) }
                synthRes.observedDecodeCharsPerSec?.let { observedDecodeSamples.add(it) }
                synthRes.text
            }

            if (cancelRequested.get()) {
                throw CancellationException("Summary generation canceled by user")
            }
            ensureActive()

            // Persist real measured hardware speed so future Reading Transcript & ETA predictions
            // automatically tighten to this exact phone & model.
            val avgPrefill = observedPrefillSamples.takeIf { it.isNotEmpty() }?.average()?.toFloat()
            val avgDecode = observedDecodeSamples.takeIf { it.isNotEmpty() }?.average()?.toFloat()
            if (avgPrefill != null || avgDecode != null) {
                runCatching {
                    settingsRepository.recordModelSpeedSample(
                        modelBucket = budget.modelBucket,
                        observedPrefillTokensPerSec = avgPrefill,
                        observedDecodeCharsPerSec = avgDecode
                    )
                }
            }

            val cleanedMarkdown = sanitizeMarkdownOutput(finalMarkdown)
            if (cleanedMarkdown.isBlank()) {
                throw IllegalStateException("The language model returned an empty summary. Try regenerating or switching models.")
            }

            val existing = repository.getSummaryForMeeting(meetingId)
            val entity = MeetingSummaryEntity(
                id = existing?.id ?: 0L,
                meetingId = meetingId,
                templateId = effectiveTemplateId,
                templateTitle = effectiveTemplateTitle,
                markdownContent = cleanedMarkdown,
                modelUsed = modelLabel,
                updatedAt = System.currentTimeMillis()
            )
            repository.saveSummary(entity)
            settingsRepository.setDefaultSummaryTemplateId(effectiveTemplateId)
            tracker.emit(
                stage = SummaryStage.COMPLETE,
                phaseLabel = "Summary ready",
                targetProgress = 1.0f,
                estimatedRemainingSec = 0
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

    /**
     * Executes one prompt pass (prefill + token decode) with a continuously fluid, non-stalling
     * progress timeline:
     *  - A unified 120ms ticker runs across BOTH reading and writing so the bar, %, and countdown
     *    timer NEVER freeze even during long prompt prefills or slower local 4B decode bursts.
     *  - Live token deltas smoothly re-anchor progress & speed telemetry without abrupt leaps or
     *    stalling at a ceiling before completion.
     */
    private suspend fun runTimedPass(
        useLocal: Boolean,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int,
        contextLength: Int,
        byoBaseUrl: String,
        byoModelId: String,
        byoApiKey: String,
        readStage: SummaryStage,
        readLabel: String,
        writeStage: SummaryStage,
        writeLabel: String,
        passStartProgress: Float,
        readEndProgress: Float,
        passEndProgress: Float,
        expectedOutputChars: Float,
        remainingWorkAfterPassSec: Float,
        calibration: ModelSpeedCalibration,
        tracker: UnifiedProgressTracker
    ): PassResult = coroutineScope {
        val passStartMs = System.currentTimeMillis()
        val promptTokens = ((systemPrompt.length + userPrompt.length) / 3.8f).coerceAtLeast(48f)
        val estPrefillSec = (promptTokens / calibration.prefillTokensPerSec).coerceAtLeast(0.6f)
        val initialDecodeSec = (expectedOutputChars / calibration.decodeCharsPerSec).coerceAtLeast(1.4f)

        val acc = StringBuilder()
        val stateLock = Any()
        var firstTokenAtMs = 0L
        var writeStartProgress = readEndProgress
        var observedPrefillRate: Float? = null
        var smoothedDecodeRate = calibration.decodeCharsPerSec
        var adaptiveExpectedChars = expectedOutputChars.coerceAtLeast(280f)
        var lastTokenAnchorProgress = passStartProgress
        var smoothedEtaSec = estPrefillSec + initialDecodeSec + remainingWorkAfterPassSec

        // Emit immediate start of Reading Transcript stage
        tracker.emit(
            stage = readStage,
            phaseLabel = readLabel,
            targetProgress = passStartProgress,
            estimatedRemainingSec = ceil(smoothedEtaSec).toInt()
        )

        // Unified continuous 120ms fluid ticker spanning BOTH prefill AND token decode
        val fluidTickerJob = launch {
            val readOverflowCeiling = (readEndProgress + (passEndProgress - readEndProgress) * 0.28f)
                .coerceAtMost(passEndProgress - 0.08f)

            while (isActive && !cancelRequested.get()) {
                delay(120L)
                val now = System.currentTimeMillis()
                val currentP = tracker.currentProgress

                val (stageToEmit, labelToEmit, nextProgress, nextEta) = synchronized(stateLock) {
                    if (firstTokenAtMs == 0L) {
                        // Reading / Prefill phase: linear climb through expected duration, then smooth
                        // asymptotic glide toward readOverflowCeiling so it NEVER hard-freezes.
                        val prefillElapsed = (now - passStartMs) / 1000f
                        val targetP = if (prefillElapsed <= estPrefillSec * 0.90f) {
                            val ratio = (prefillElapsed / estPrefillSec).coerceIn(0f, 0.90f)
                            passStartProgress + ratio * (readEndProgress - passStartProgress)
                        } else {
                            val over = (prefillElapsed - estPrefillSec * 0.90f).coerceAtLeast(0f)
                            val base = passStartProgress + 0.90f * (readEndProgress - passStartProgress)
                            val tau = (estPrefillSec * 1.45f).coerceAtLeast(2.4f)
                            val ease = 1f - exp(-over / tau)
                            base + ease * (readOverflowCeiling - base)
                        }
                        // Guarantee gentle visible creep if gap remains
                        val minFluidStep = ((readOverflowCeiling - currentP) * 0.018f).coerceAtLeast(0.0005f)
                        val steppedP = maxOf(targetP, currentP + minFluidStep).coerceAtMost(readOverflowCeiling)

                        // Smoothly adapt ETA when prefill runs longer than expected
                        val remPrefill = if (prefillElapsed < estPrefillSec) {
                            (estPrefillSec - prefillElapsed).coerceAtLeast(0.8f)
                        } else {
                            // Gently estimate remaining prefill tail without locking on 1s
                            (estPrefillSec * 0.35f / (1f + (prefillElapsed - estPrefillSec) / estPrefillSec.coerceAtLeast(2f)))
                                .coerceAtLeast(0.9f)
                        }
                        val rawEta = remPrefill + initialDecodeSec + remainingWorkAfterPassSec
                        smoothedEtaSec = smoothedEtaSec * 0.72f + rawEta * 0.28f

                        Quad(readStage, readLabel, steppedP, ceil(smoothedEtaSec).toInt())
                    } else {
                        // Writing / Decode phase: blend real token anchor with continuous gentle glide
                        val decodeElapsed = ((now - firstTokenAtMs) / 1000f).coerceAtLeast(0.12f)
                        val generated = acc.length.toFloat()

                        if (decodeElapsed >= 0.45f && generated >= 18f) {
                            val liveRate = (generated / decodeElapsed).coerceIn(5f, 1000f)
                            smoothedDecodeRate = smoothedDecodeRate * 0.80f + liveRate * 0.20f
                        }

                        // Softly expand expected chars only when output nears estimate, leaving breathing room
                        if (generated > adaptiveExpectedChars * 0.86f) {
                            adaptiveExpectedChars = maxOf(adaptiveExpectedChars, generated * 1.16f)
                        }

                        val writeSpan = (passEndProgress - writeStartProgress).coerceAtLeast(0.04f)
                        val tokenFraction = (generated / adaptiveExpectedChars).coerceIn(0.01f, 0.96f)
                        val tokenAnchoredP = writeStartProgress + tokenFraction * writeSpan
                        lastTokenAnchorProgress = maxOf(lastTokenAnchorProgress, tokenAnchoredP)

                        // Always creep forward gently toward passEndProgress if waiting on a slow token burst
                        val remainingGap = (passEndProgress - currentP).coerceAtLeast(0f)
                        val gentleCreep = (remainingGap * 0.022f).coerceIn(0.0004f, 0.0045f)
                        val desiredP = maxOf(lastTokenAnchorProgress, currentP + gentleCreep)
                            .coerceAtMost(passEndProgress)
                        // Cap per-tick jump so progress glides silky-smooth without sudden lurches
                        val steppedP = (currentP + (desiredP - currentP).coerceAtMost(0.024f))
                            .coerceAtMost(passEndProgress)

                        // Sync countdown timer smoothly from live decode pace + remaining gap
                        val remainingChars = (adaptiveExpectedChars - generated).coerceAtLeast(18f)
                        val rawDecodeRem = remainingChars / smoothedDecodeRate.coerceAtLeast(4f)
                        val rawEta = (rawDecodeRem + remainingWorkAfterPassSec).coerceAtLeast(1f)
                        smoothedEtaSec = smoothedEtaSec * 0.76f + rawEta * 0.24f

                        Quad(writeStage, writeLabel, steppedP, ceil(smoothedEtaSec).toInt())
                    }
                }

                tracker.emit(
                    stage = stageToEmit,
                    phaseLabel = labelToEmit,
                    targetProgress = nextProgress,
                    estimatedRemainingSec = nextEta
                )
            }
        }

        val handleDelta: (String) -> Unit = { delta ->
            val now = System.currentTimeMillis()
            synchronized(stateLock) {
                if (firstTokenAtMs == 0L) {
                    firstTokenAtMs = now
                    val actualPrefillSec = ((now - passStartMs) / 1000f).coerceAtLeast(0.15f)
                    observedPrefillRate = (promptTokens / actualPrefillSec).coerceIn(4f, 1200f)
                    writeStartProgress = maxOf(tracker.currentProgress, readEndProgress)
                        .coerceAtMost(passEndProgress - 0.06f)
                }
                acc.append(delta)
            }
        }

        val generatedText = try {
            if (useLocal) {
                localBridge.generateLlamaChatStream(
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    maxTokens = maxTokens,
                    contextLength = contextLength,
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
            fluidTickerJob.cancel()
        }

        val finalDecodeRate = synchronized(stateLock) {
            if (firstTokenAtMs > 0L && acc.length >= 40) {
                val totalDecodeSec = ((System.currentTimeMillis() - firstTokenAtMs) / 1000f).coerceAtLeast(0.2f)
                (acc.length.toFloat() / totalDecodeSec).coerceIn(6f, 1000f)
            } else {
                null
            }
        }

        PassResult(
            text = generatedText,
            observedPrefillTokPerSec = observedPrefillRate,
            observedDecodeCharsPerSec = finalDecodeRate
        )
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private fun estimateTotalWorkSeconds(
        needsChunking: Boolean,
        promptChars: Int,
        chunks: List<String>,
        template: SummaryTemplateEntity?,
        transcriptChars: Int,
        calibration: ModelSpeedCalibration
    ): Float {
        val finalChars = estimateTargetSummaryChars(transcriptChars, template).toFloat()
        return if (!needsChunking) {
            val prefillSec = (promptChars / 3.8f) / calibration.prefillTokensPerSec
            val decodeSec = finalChars / calibration.decodeCharsPerSec
            (prefillSec + decodeSec).coerceAtLeast(2f)
        } else {
            val perChunkPrefill = chunks.sumOf { ((it.length + 350) / 3.8).toInt() } / calibration.prefillTokensPerSec
            val perChunkDecode = (chunks.size * 540f) / calibration.decodeCharsPerSec
            val synthPrefill = ((chunks.size * 540f + 900f) / 3.8f) / calibration.prefillTokensPerSec
            val synthDecode = finalChars / calibration.decodeCharsPerSec
            (perChunkPrefill + perChunkDecode + synthPrefill + synthDecode).coerceAtLeast(4f)
        }
    }

    private fun resolveContextBudget(useLocal: Boolean, localModel: LocalModelEntity?): ContextBudget {
        if (!useLocal) {
            return ContextBudget(
                modelBucket = "cloud",
                maxContextLength = 4096,
                maxSinglePassChars = 36_000,
                chunkSizeChars = 24_000,
                singlePassMaxTokens = 960,
                synthesisMaxTokens = 1080,
                estimatedColdLoadSec = 0f
            )
        }

        val totalRamGb = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            memInfo.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
        }.getOrDefault(6.0)

        val descriptor = "${localModel?.id.orEmpty()} ${localModel?.name.orEmpty()}".lowercase()
        val isLargeLocal = descriptor.contains("4b") || descriptor.contains("7b") || descriptor.contains("8b")
        val isSmallLocal = descriptor.contains("1.5b") || descriptor.contains("1b") || descriptor.contains("2b")

        return when {
            isLargeLocal && totalRamGb >= 7.2 -> ContextBudget(
                modelBucket = "large_4b",
                maxContextLength = 6144,
                maxSinglePassChars = 14_400,
                chunkSizeChars = 9_600,
                singlePassMaxTokens = 760,
                synthesisMaxTokens = 820,
                estimatedColdLoadSec = 4.2f
            )
            isLargeLocal -> ContextBudget(
                modelBucket = "large_4b",
                maxContextLength = 4096,
                maxSinglePassChars = 10_400,
                chunkSizeChars = 7_400,
                singlePassMaxTokens = 720,
                synthesisMaxTokens = 780,
                estimatedColdLoadSec = 4.2f
            )
            isSmallLocal -> ContextBudget(
                modelBucket = "small_2b",
                maxContextLength = 4096,
                maxSinglePassChars = 7_200,
                chunkSizeChars = 5_200,
                singlePassMaxTokens = 580,
                synthesisMaxTokens = 640,
                estimatedColdLoadSec = 2.0f
            )
            else -> ContextBudget(
                modelBucket = "mid_3b",
                maxContextLength = 4096,
                maxSinglePassChars = 9_600,
                chunkSizeChars = 6_800,
                singlePassMaxTokens = 680,
                synthesisMaxTokens = 740,
                estimatedColdLoadSec = 3.0f
            )
        }
    }

    private fun estimateTargetSummaryChars(transcriptChars: Int, template: SummaryTemplateEntity?): Int {
        val sections = template?.markdownSections?.trim().orEmpty()
        val sectionCount = if (sections.isBlank()) {
            4
        } else {
            sections.lines().count { it.trim().startsWith("##") }.coerceIn(2, 6)
        }
        val base = sectionCount * 255
        val scaled = (transcriptChars * 0.20f).toInt().coerceIn(520, 1650)
        return ((base + scaled) / 2).coerceIn(620, 1700)
    }

    /**
     * Compact, high-signal system prompts:
     * - When [template] is null (No Template mode): summarizes the conversation naturally and cleanly
     *   in whatever organized structure best fits what was discussed—no fixed template headings.
     * - When an optional [template] is chosen: follows its exact headings & focus tightly.
     */
    private fun buildSummarySystemPrompt(
        template: SummaryTemplateEntity?,
        hasBookmarks: Boolean,
        hasSpeakers: Boolean
    ): String {
        val bookmarkRule = if (hasBookmarks) {
            "Highlight BOOKMARKED MOMENTS with their [MM:SS] timestamps."
        } else {
            "Cite inline [MM:SS] timestamps on key moments, decisions, and next steps where helpful."
        }
        val speakerRule = if (hasSpeakers) {
            "Preserve speaker attribution using the tagged speaker names when relevant."
        } else {
            "Focus on the ideas, decisions, questions, and next steps without inventing speaker labels."
        }

        if (template == null) {
            return """
                You are a clear, thoughtful meeting and conversation summarizer.
                Summarize the conversation naturally and accurately in an organized, easy-to-read flow that best fits what was actually discussed—do NOT force a rigid template or fixed boilerplate headings.
                Guidelines:
                - Choose whatever clean structure fits this conversation best (such as a brief overview followed by topic-based notes, crisp bullets, or short cohesive paragraphs).
                - Use natural Markdown headings only when they genuinely clarify distinct topics. Never include empty or forced sections.
                - Preserve key points, decisions, questions/answers if they happened, and concrete next steps. $speakerRule $bookmarkRule
                - Stay 100% faithful to what was actually spoken; never invent facts, speaker names, roles, or timestamps.
                - Output clean Markdown only—no preamble, no meta-commentary, no code fences.
            """.trimIndent()
        }

        val cleanSections = template.markdownSections.trim()
        if (cleanSections.isEmpty()) {
            val descLine = template.description.trim().takeIf { it.isNotEmpty() }
                ?.let { "\nFocus: $it" }
                .orEmpty()
            return """
                You are a precise meeting analyst. Summarize the transcript into crisp, scannable Markdown strictly matching what was discussed.
                Rules:
                - Follow the template title/focus only; never force unrelated headings unless discussed.
                - Use 3–4 natural ## headings. $speakerRule $bookmarkRule
                - Never invent facts, speakers, or timestamps. Output clean Markdown bullets ("- ") with **bold** labels only — no preamble, no code fences.
                Template: ${template.title}$descLine
            """.trimIndent()
        }

        val hasExplicitHeadings = cleanSections.lines().any { it.trim().startsWith("##") }
        val headingRule = if (hasExplicitHeadings) {
            "Use the exact ## headings from the template below."
        } else {
            "Follow the template instructions below using clear ## headings."
        }
        return """
            You are a precise meeting analyst. Produce concise, high-value Markdown notes strictly grounded in the transcript.
            Rules:
            - $headingRule
            - $speakerRule $bookmarkRule
            - Never invent facts, speakers, or timestamps. Write "- None mentioned." for any empty section.
            - Output clean Markdown bullets ("- ") with **bold** labels only — no preamble, no code fences.
            Template: ${template.title}
            $cleanSections
        """.trimIndent()
    }

    private fun buildSinglePassUserPrompt(
        meetingTitle: String,
        durationLabel: String,
        speakerRoster: String,
        bookmarksBlock: String,
        template: SummaryTemplateEntity?,
        formattedTranscript: String
    ): String {
        val label = template?.title ?: "conversation"
        return buildString {
            appendLine("Meeting: $meetingTitle ($durationLabel)")
            if (speakerRoster.isNotBlank()) appendLine(speakerRoster)
            if (bookmarksBlock.isNotBlank()) {
                appendLine(bookmarksBlock)
            }
            appendLine()
            appendLine("Transcript:")
            appendLine(formattedTranscript)
            appendLine()
            if (template == null) {
                append("Summarize this conversation clearly and naturally in clean Markdown now.")
            } else {
                append("Write the $label summary in clean Markdown now.")
            }
        }
    }

    private fun buildSynthesisUserPrompt(
        meetingTitle: String,
        durationLabel: String,
        speakerRoster: String,
        bookmarksBlock: String,
        template: SummaryTemplateEntity?,
        combinedNotes: String
    ): String {
        val label = template?.title ?: "conversation"
        return buildString {
            appendLine("Meeting: $meetingTitle ($durationLabel)")
            if (speakerRoster.isNotBlank()) appendLine(speakerRoster)
            if (bookmarksBlock.isNotBlank()) {
                appendLine(bookmarksBlock)
            }
            appendLine()
            appendLine("Section notes:")
            appendLine(combinedNotes)
            appendLine()
            if (template == null) {
                append("Merge and deduplicate into a clean, natural, well-organized Markdown summary of the conversation preserving key details, speaker names, and [MM:SS] timestamps.")
            } else {
                append("Merge and deduplicate into the final $label Markdown summary preserving speaker attribution, key answers, and [MM:SS] timestamps.")
            }
        }
    }

    private fun buildSpeakerRosterLine(speakers: List<SpeakerEntity>): String {
        if (speakers.isEmpty()) return ""
        val formatted = speakers.joinToString(", ") { spk ->
            if (spk.roleTag.isNotBlank()) "${spk.displayName} (${spk.roleTag})" else spk.displayName
        }
        return "Speakers: $formatted"
    }

    private fun buildBookmarksContextBlock(
        vadSegments: List<VadSegmentEntity>,
        transcript: List<TranscriptSegmentEntity>,
        speakers: List<SpeakerEntity>
    ): String {
        val bookmarked = vadSegments.filter { it.isBookmarked }
        if (bookmarked.isEmpty()) return ""
        val speakerMap = speakers.associateBy { it.speakerKey }
        val lines = bookmarked.take(8).map { vad ->
            val stamp = formatDurationClock(vad.startMs)
            val nearest = transcript.minByOrNull { seg ->
                when {
                    vad.startMs in seg.startMs..seg.endMs -> 0L
                    else -> minOf(abs(seg.startMs - vad.startMs), abs(seg.endMs - vad.startMs))
                }
            }
            if (nearest != null) {
                val spk = if (nearest.speakerKey.isBlank()) {
                    null
                } else {
                    speakerMap[nearest.speakerKey]?.displayName?.takeIf { it.isNotBlank() }
                        ?: nearest.speakerKey.takeIf { it.isNotBlank() }
                }
                if (spk != null) {
                    "- [$stamp] $spk: \"${nearest.text.trim().take(150)}\""
                } else {
                    "- [$stamp] \"${nearest.text.trim().take(150)}\""
                }
            } else {
                "- [$stamp] Bookmarked moment"
            }
        }
        return "BOOKMARKED MOMENTS:\n" + lines.joinToString("\n")
    }

    private fun formatCompactSpeakerTranscript(
        segments: List<TranscriptSegmentEntity>,
        speakers: List<SpeakerEntity>
    ): String {
        val speakerMap = speakers.associateBy { it.speakerKey }
        val sb = StringBuilder()
        var lastSpeakerKey: String? = null
        var lastTimeMarkerMs = -60_000L

        for (seg in segments) {
            val cleanText = seg.text.trim()
            if (cleanText.isEmpty()) continue
            val hasSpeaker = seg.speakerKey.isNotBlank()
            val spk = if (hasSpeaker) speakerMap[seg.speakerKey] else null
            val name = if (hasSpeaker) {
                buildString {
                    append(spk?.displayName?.takeIf { it.isNotBlank() } ?: seg.speakerKey)
                    if (!spk?.roleTag.isNullOrBlank()) {
                        append(" (")
                        append(spk!!.roleTag)
                        append(")")
                    }
                }
            } else {
                ""
            }

            if (seg.startMs - lastTimeMarkerMs >= 60_000L) {
                if (sb.isNotEmpty()) sb.append("\n")
                sb.append("[").append(formatDurationClock(seg.startMs)).append("]\n")
                lastTimeMarkerMs = seg.startMs
                lastSpeakerKey = null
            }

            if (!hasSpeaker) {
                if (lastSpeakerKey == "" && sb.isNotEmpty() && !sb.endsWith("\n")) {
                    sb.append(" ").append(cleanText)
                } else {
                    if (sb.isNotEmpty() && !sb.endsWith("\n")) sb.append("\n")
                    sb.append(cleanText)
                    lastSpeakerKey = ""
                }
            } else if (seg.speakerKey == lastSpeakerKey) {
                sb.append(" ").append(cleanText)
            } else {
                if (sb.isNotEmpty() && !sb.endsWith("\n")) sb.append("\n")
                sb.append(name).append(": ").append(cleanText)
                lastSpeakerKey = seg.speakerKey
            }
        }
        return sb.toString().trim()
    }

    /**
     * Meetily-inspired gap-free boundary chunker:
     * Splits strictly on speaker-turn/line boundaries (or sentence boundaries for ultra-long turns)
     * and advances strictly from the actual emitted boundary minus a 2-line context overlap so
     * zero spoken content is ever dropped between chunks.
     */
    private fun splitTranscriptBoundarySafe(text: String, chunkSizeChars: Int): List<String> {
        val rawUnits = text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .flatMap { line ->
                if (line.length <= chunkSizeChars) {
                    listOf(line)
                } else {
                    splitLongLineBySentences(line, chunkSizeChars)
                }
            }

        if (rawUnits.isEmpty()) return emptyList()
        val chunks = mutableListOf<String>()
        var startIdx = 0

        while (startIdx < rawUnits.size) {
            val sb = StringBuilder()
            var endIdx = startIdx
            while (endIdx < rawUnits.size) {
                val candidate = rawUnits[endIdx]
                val extra = candidate.length + if (sb.isEmpty()) 0 else 1
                if (sb.isNotEmpty() && sb.length + extra > chunkSizeChars) {
                    break
                }
                if (sb.isNotEmpty()) sb.append('\n')
                sb.append(candidate)
                endIdx++
            }
            chunks.add(sb.toString())
            if (endIdx >= rawUnits.size) break
            // Advance strictly from actual emitted endIdx with 2-line overlap, guaranteeing progress
            val nextStart = (endIdx - 2).coerceAtLeast(startIdx + 1)
            startIdx = nextStart
        }
        return chunks
    }

    private fun splitLongLineBySentences(line: String, maxChars: Int): List<String> {
        val sentences = line.split(Regex("(?<=[.!?])\\s+"))
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        for (s in sentences) {
            if (cur.isNotEmpty() && cur.length + s.length + 1 > maxChars) {
                out.add(cur.toString().trim())
                cur.clear()
            }
            if (s.length > maxChars) {
                var pos = 0
                while (pos < s.length) {
                    val end = (pos + maxChars).coerceAtMost(s.length)
                    out.add(s.substring(pos, end).trim())
                    pos = end
                }
            } else {
                if (cur.isNotEmpty()) cur.append(' ')
                cur.append(s)
            }
        }
        if (cur.isNotEmpty()) out.add(cur.toString().trim())
        return out
    }

    private fun sanitizeMarkdownOutput(raw: String): String {
        var text = raw.trim()
        text = text.replace(Regex("(?s)<think>.*?</think>"), "").trim()
        val unclosedThinkIdx = text.indexOf("<think>")
        if (unclosedThinkIdx >= 0) {
            text = text.substring(0, unclosedThinkIdx).trim()
        }
        if (text.startsWith("```")) {
            text = text.removePrefix("```markdown").removePrefix("```md").removePrefix("```").trim()
            if (text.endsWith("```")) {
                text = text.removeSuffix("```").trim()
            }
        }
        val lines = text.lines()
        if (lines.size >= 2) {
            val firstLower = lines.first().trim().lowercase()
            val isChattyIntro = (firstLower.startsWith("sure") ||
                firstLower.startsWith("here is") ||
                firstLower.startsWith("here's") ||
                firstLower.startsWith("below is")) &&
                !firstLower.startsWith("#")
            if (isChattyIntro && lines.drop(1).any { it.trim().startsWith("#") }) {
                text = lines.drop(1).joinToString("\n").trim()
            }
        }
        return text
    }
}
