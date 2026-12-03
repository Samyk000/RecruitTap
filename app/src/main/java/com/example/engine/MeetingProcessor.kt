package com.example.engine

import android.content.Context
import android.util.Log
import com.example.audio.AcousticDiarizer
import com.example.audio.VadWindow
import com.example.audio.WavFileWriter
import com.example.data.InferenceEngineMode
import com.example.data.MeetingProcessingState
import com.example.data.ModelKind
import com.example.data.ModelStatus
import com.example.data.RecruitTapeRepository
import com.example.data.SettingsRepository
import com.example.data.SpeakerEntity
import com.example.data.TranscriptSegmentEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "MeetingProcessor"

/**
 * Post-meeting processing orchestrator:
 * 1. Reads VAD speech segments (skipping long silence while retaining original timestamps).
 * 2. Loads active Whisper GGML model (or routes to BYO Whisper endpoint).
 * 3. Transcribes each merged speech window.
 * 4. Runs AcousticDiarizer to separate Speaker 1 / Speaker 2.
 * 5. Persists transcript & speakers to Room and unloads Whisper to reclaim RAM.
 */
class MeetingProcessor(
    private val context: Context,
    private val repository: RecruitTapeRepository,
    private val settingsRepository: SettingsRepository,
    private val localBridge: LocalInferenceBridge,
    private val byoApiClient: ByoApiClient,
    private val downloadManager: ModelDownloadManager
) {
    suspend fun processMeeting(
        meetingId: Long,
        onStatusUpdate: (String) -> Unit = {}
    ): Result<Unit> = withContext(Dispatchers.IO) {
        var loadedVoiceKind: String? = null
        try {
            val meeting = repository.getMeetingById(meetingId)
                ?: return@withContext Result.failure(IllegalArgumentException("Meeting not found."))
            val pcmFile = File(meeting.pcm16kFilePath)
            if (!pcmFile.exists() || pcmFile.length() <= 44L) {
                return@withContext Result.failure(
                    IllegalStateException("16 kHz audio file is missing on disk.")
                )
            }

            val settings = settingsRepository.getCurrentSettings()
            repository.updateMeetingProcessingState(
                meetingId,
                MeetingProcessingState.TRANSCRIBING,
                "Preparing speech segments…"
            )
            onStatusUpdate("Preparing speech segments…")

            // Build speech chunks with tight pause boundaries + acoustic speaker-change splitting
            val rawVad = repository.getVadSegments(meetingId)
            val baseChunks = buildTranscriptionChunks(
                vadWindows = rawVad.map { VadWindow(it.startMs, it.endMs, it.avgRmsDb, it.isBookmarked) },
                totalDurationMs = meeting.durationMs
            )
            val speechChunks = AcousticDiarizer.refineSpeechChunksForSpeakerTurns(
                pcm16kWavFile = pcmFile,
                chunks = baseChunks,
                maxChunkMs = 12_000L
            )

            // Resolve active transcription engine from user selection
            val useLocal = settings.sttMode == InferenceEngineMode.LOCAL_ON_DEVICE
            val byoKey = if (!useLocal) settingsRepository.getDecryptedByoApiKey() else ""
            var activeLocalVoiceKind: String? = null

            if (useLocal) {
                val voiceModel = repository.resolveLocalVoiceModel(settings.selectedLocalVoiceModelId)
                    ?: throw IllegalStateException(
                        "No local Voice model is downloaded. Open Settings → Local Models to download Parakeet TDT 0.6B or Whisper, or switch Voice to Cloud BYO."
                    )
                var modelPath = voiceModel.localFilePath
                    ?: throw IllegalStateException("Selected Voice model (${voiceModel.name}) has no local file path.")

                if (voiceModel.kind == ModelKind.PARAKEET_ONNX) {
                    val fileOrDir = File(modelPath)
                    if (fileOrDir.isFile && fileOrDir.name.endsWith(".tar.bz2")) {
                        onStatusUpdate("Extracting ${voiceModel.name} ONNX bundle…")
                        repository.updateMeetingProcessingState(
                            meetingId,
                            MeetingProcessingState.TRANSCRIBING,
                            "Extracting ${voiceModel.name}…"
                        )
                        val extractRoot = File(File(context.filesDir, "models"), "${voiceModel.id}_onnx")
                        val extractedDir = downloadManager.extractTarBz2Bundle(fileOrDir, extractRoot)
                        modelPath = extractedDir.absolutePath
                        repository.upsertModel(voiceModel.copy(localFilePath = modelPath))
                        runCatching { fileOrDir.delete() }
                    }
                    onStatusUpdate("Loading ${voiceModel.name} into RAM…")
                    repository.updateMeetingProcessingState(
                        meetingId,
                        MeetingProcessingState.TRANSCRIBING,
                        "Loading ${voiceModel.name}…"
                    )
                    localBridge.loadParakeetModel(modelPath).getOrThrow()
                    repository.markModelLoaded(voiceModel)
                    activeLocalVoiceKind = ModelKind.PARAKEET_ONNX
                    loadedVoiceKind = ModelKind.PARAKEET_ONNX
                } else {
                    onStatusUpdate("Loading ${voiceModel.name} into RAM…")
                    repository.updateMeetingProcessingState(
                        meetingId,
                        MeetingProcessingState.TRANSCRIBING,
                        "Loading ${voiceModel.name}…"
                    )
                    localBridge.loadWhisperModel(modelPath).getOrThrow()
                    repository.markModelLoaded(voiceModel)
                    activeLocalVoiceKind = ModelKind.WHISPER_GGML
                    loadedVoiceKind = ModelKind.WHISPER_GGML
                }
            }

            val tempDir = File(context.cacheDir, "stt_slices").apply { mkdirs() }
            val transcribedInputs = mutableListOf<AcousticDiarizer.AcousticSegmentInput>()
            var rollingWhisperPrompt: String? = null

            speechChunks.forEachIndexed { index, chunk ->
                val progressLabel = "Transcribing segment ${index + 1} of ${speechChunks.size}…"
                onStatusUpdate(progressLabel)
                repository.updateMeetingProcessingState(
                    meetingId,
                    MeetingProcessingState.TRANSCRIBING,
                    progressLabel
                )

                val sliceFile = File(tempDir, "slice_${meetingId}_$index.wav")
                val paddedStartMs = (chunk.startMs - 200L).coerceAtLeast(0L)
                val paddedEndMs = (chunk.endMs + 240L).coerceAtMost(meeting.durationMs.coerceAtLeast(chunk.endMs))
                val sliced = WavFileWriter.slice16kMonoWav(
                    sourceFile = pcmFile,
                    targetFile = sliceFile,
                    startMs = paddedStartMs,
                    endMs = paddedEndMs
                )
                if (!sliced) return@forEachIndexed

                try {
                    val text = if (useLocal) {
                        if (activeLocalVoiceKind == ModelKind.PARAKEET_ONNX) {
                            localBridge.transcribeWavWithParakeet(sliceFile.absolutePath).getOrThrow()
                        } else {
                            localBridge.transcribeWavFile(
                                wavPath = sliceFile.absolutePath,
                                language = "en",
                                initialPrompt = rollingWhisperPrompt
                            ).getOrThrow()
                        }
                    } else {
                        byoApiClient.transcribeWavSegment(
                            baseUrl = settings.byoSttBaseUrl,
                            modelId = settings.byoSttModelId,
                            apiKey = byoKey,
                            wavFile = sliceFile
                        ).getOrThrow()
                    }

                    val cleaned = sanitizeTranscriptChunk(text)
                    if (cleaned.isNotEmpty()) {
                        transcribedInputs.add(
                            AcousticDiarizer.AcousticSegmentInput(
                                startMs = chunk.startMs,
                                endMs = chunk.endMs,
                                text = cleaned
                            )
                        )
                        // Carry last ~35 words forward so Whisper preserves names, jargon & sentence cadence
                        rollingWhisperPrompt = cleaned
                            .split(" ")
                            .takeLast(35)
                            .joinToString(" ")
                            .takeLast(220)
                    }
                } finally {
                    runCatching { sliceFile.delete() }
                }
            }

            if (transcribedInputs.isEmpty()) {
                throw IllegalStateException(
                    "No intelligible speech detected in this recording. Check microphone placement near laptop speakers or lower VAD threshold."
                )
            }

            // Stage 2: Acoustic Speaker Diarization
            onStatusUpdate("Running acoustic speaker diarization…")
            repository.updateMeetingProcessingState(
                meetingId,
                MeetingProcessingState.DIARIZING,
                "Separating speakers…"
            )

            val rawDiarized = AcousticDiarizer.autoDetectAndDiarize(
                pcm16kWavFile = pcmFile,
                segments = transcribedInputs,
                maxSpeakers = 6
            )
            val diarized = coalesceConsecutiveSameSpeakerTurns(rawDiarized)

            val existingSpeakers = repository.getSpeakers(meetingId).associateBy { it.speakerKey }
            val speakerKeys = diarized.map { it.speakerKey }.distinct()
            val speakersToSave = speakerKeys.mapIndexed { idx, key ->
                existingSpeakers[key] ?: SpeakerEntity(
                    meetingId = meetingId,
                    speakerKey = key,
                    displayName = "Speaker ${idx + 1}",
                    roleTag = "",
                    colorIndex = idx
                )
            }

            val segmentsToSave = diarized.map {
                TranscriptSegmentEntity(
                    meetingId = meetingId,
                    speakerKey = it.speakerKey,
                    startMs = it.startMs,
                    endMs = it.endMs,
                    text = it.text
                )
            }

            repository.saveTranscriptAndSpeakers(meetingId, speakersToSave, segmentsToSave)
            Result.success(Unit)
        } catch (ce: CancellationException) {
            repository.updateMeetingProcessingState(
                meetingId,
                MeetingProcessingState.RECORDED,
                "Processing cancelled"
            )
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "Meeting processing failed", e)
            val msg = e.localizedMessage ?: "Processing failed."
            repository.updateMeetingProcessingState(
                meetingId = meetingId,
                state = MeetingProcessingState.ERROR,
                message = null,
                error = msg
            )
            Result.failure(e)
        } finally {
            // Unload local voice model after batch processing to keep RAM free for LLM analysis
            when (loadedVoiceKind) {
                ModelKind.PARAKEET_ONNX -> {
                    localBridge.unloadParakeetModel()
                    repository.unloadModelsOfKind(ModelKind.PARAKEET_ONNX)
                }
                ModelKind.WHISPER_GGML -> {
                    localBridge.unloadWhisperModel()
                    repository.unloadModelsOfKind(ModelKind.WHISPER_GGML)
                }
            }
        }
    }

    /**
     * Merges adjacent VAD windows separated by <= 750ms up to 14s so natural phrases never drop words,
     * while falling back to full-recording coverage if VAD missed softer laptop-speaker playback.
     */
    private fun buildTranscriptionChunks(
        vadWindows: List<VadWindow>,
        totalDurationMs: Long
    ): List<VadWindow> {
        val vadCoveredMs = vadWindows.sumOf { (it.endMs - it.startMs).coerceAtLeast(0L) }
        val vadLikelyMissedQuietAudio = totalDurationMs >= 3_000L &&
            (vadWindows.isEmpty() || vadCoveredMs < totalDurationMs * 0.25)

        if (vadLikelyMissedQuietAudio) {
            // Full coverage fallback: transcribe the entire recording in 12-second windows so zero laptop words are lost
            val chunks = mutableListOf<VadWindow>()
            var pos = 0L
            while (pos < totalDurationMs) {
                val end = (pos + 12_000L).coerceAtMost(totalDurationMs)
                if (end - pos >= 400L) {
                    chunks.add(VadWindow(pos, end, -34f))
                }
                pos = end
            }
            return chunks
        }

        val merged = mutableListOf<VadWindow>()
        var currentStart = vadWindows.first().startMs
        var currentEnd = vadWindows.first().endMs
        var currentDb = vadWindows.first().avgRmsDb

        for (i in 1 until vadWindows.size) {
            val next = vadWindows[i]
            val gap = next.startMs - currentEnd
            val combinedLen = next.endMs - currentStart
            if (gap <= 750L && combinedLen <= 14_000L) {
                currentEnd = maxOf(currentEnd, next.endMs)
            } else {
                merged.add(VadWindow(currentStart, currentEnd, currentDb))
                currentStart = next.startMs
                currentEnd = next.endMs
                currentDb = next.avgRmsDb
            }
        }
        merged.add(VadWindow(currentStart, currentEnd, currentDb))
        return merged
    }

    /**
     * Coalesces consecutive turns attributed to the same speaker when separated by a short pause
     * so solo monologues and multi-sentence answers read smoothly without fragmented 1-line bubbles.
     */
    private fun coalesceConsecutiveSameSpeakerTurns(
        turns: List<AcousticDiarizer.DiarizedSegment>
    ): List<AcousticDiarizer.DiarizedSegment> {
        if (turns.size <= 1) return turns
        val merged = mutableListOf(turns.first())
        for (i in 1 until turns.size) {
            val next = turns[i]
            val prev = merged.last()
            val gapMs = next.startMs - prev.endMs
            val combinedTextLen = prev.text.length + next.text.length + 1
            if (next.speakerKey == prev.speakerKey && gapMs <= 1_800L && combinedTextLen <= 440) {
                merged[merged.lastIndex] = prev.copy(
                    endMs = maxOf(prev.endMs, next.endMs),
                    text = joinDeduplicatingOverlap(prev.text, next.text)
                )
            } else {
                merged.add(next)
            }
        }
        return merged
    }

    private fun joinDeduplicatingOverlap(prevText: String, nextText: String): String {
        val prevWords = prevText.trim().split(Regex("\\s+"))
        val nextWords = nextText.trim().split(Regex("\\s+"))
        if (prevWords.isEmpty()) return nextText.trim()
        if (nextWords.isEmpty()) return prevText.trim()

        val maxOverlap = minOf(3, prevWords.size, nextWords.size)
        for (k in maxOverlap downTo 1) {
            val tail = prevWords.takeLast(k).map { it.lowercase().trim('.', ',', '!', '?') }
            val head = nextWords.take(k).map { it.lowercase().trim('.', ',', '!', '?') }
            if (tail == head) {
                val remainder = nextWords.drop(k).joinToString(" ")
                return if (remainder.isBlank()) prevText.trim() else "${prevText.trim()} $remainder"
            }
        }
        return "${prevText.trim()} ${nextText.trim()}"
    }

    /**
     * Cleans common Whisper / STT silence hallucinations, bracketed audio tags, and repeated
     * phantom phrase loops while keeping legitimate spoken words completely intact.
     */
    private fun sanitizeTranscriptChunk(raw: String): String {
        var cleaned = raw.replace(Regex("\\s+"), " ").trim()
        if (cleaned.isEmpty()) return ""

        // Strip standalone bracketed/parenthesized Whisper noise tokens
        cleaned = cleaned
            .replace(Regex("(?i)\\[(blank_audio|silence|music|applause|laughter|inaudible|noise)]"), "")
            .replace(Regex("(?i)\\((blank_audio|silence|music|applause|laughter|inaudible|noise)\\)"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isEmpty()) return ""

        val lower = cleaned.lowercase()
        val phantomArtifacts = setOf(
            "thank you.",
            "thank you",
            "thanks for watching.",
            "thanks for watching!",
            "you",
            ".",
            "..."
        )
        if (lower in phantomArtifacts) return ""

        // Collapse 3+ consecutive identical short sentence hallucinations (e.g. "Thank you. Thank you. Thank you.")
        cleaned = cleaned.replace(
            Regex("(?i)\\b((?:[a-z']+\\s+){0,4}[a-z']+[.!?]?)(?:\\s+\\1){2,}"),
            "$1"
        ).trim()

        return cleaned
    }
}
