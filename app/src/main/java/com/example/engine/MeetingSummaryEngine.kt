package com.example.engine

import android.util.Log
import com.example.audio.formatDurationClock
import com.example.data.InferenceEngineMode
import com.example.data.MeetingSummaryEntity
import com.example.data.ModelKind
import com.example.data.RecruitTapeRepository
import com.example.data.SettingsRepository
import com.example.data.SpeakerEntity
import com.example.data.SummaryTemplateEntity
import com.example.data.SummaryTemplateSeeder
import com.example.data.TranscriptSegmentEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "MeetingSummaryEngine"

/**
 * Meetily-style template-driven meeting summarization engine.
 *
 * Pipeline:
 * 1. Formats the full multi-speaker transcript with timestamps and user-assigned speaker names.
 * 2. Injects the selected Markdown Summary Template (section headings + extraction guidance).
 * 3. Automatically chunks long meetings (map-reduce condense -> final structured synthesis) so
 *    60–90 minute calls stay within local 2B–4B GGUF context windows without truncating details.
 * 4. Runs on either the active on-device GGUF model (loading/unloading RAM automatically) or
 *    the configured Cloud BYO endpoint (OpenRouter / OpenAI / Groq / Local Ollama).
 */
class MeetingSummaryEngine(
    private val repository: RecruitTapeRepository,
    private val settingsRepository: SettingsRepository,
    private val localBridge: LocalInferenceBridge,
    private val byoApiClient: ByoApiClient
) {
    suspend fun generateSummary(
        meetingId: Long,
        templateId: String?,
        onStatusUpdate: (String) -> Unit = {}
    ): Result<MeetingSummaryEntity> = withContext(Dispatchers.IO) {
        var loadedLocalLlm = false
        try {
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

            val formattedTranscript = formatSpeakerTranscript(transcript, speakers)
            val useLocal = settings.llmMode == InferenceEngineMode.LOCAL_ON_DEVICE
            val modelLabel: String
            val byoKey: String

            if (useLocal) {
                val llmModel = repository.resolveLocalLlmModel(settings.selectedLocalLlmModelId)
                    ?: throw IllegalStateException(
                        "No local LLM is downloaded. Open Settings → Local Models to download Gemma 2, Llama 3.2, or Qwen, or switch Meeting Summary to Cloud BYO."
                    )
                val path = llmModel.localFilePath
                    ?: throw IllegalStateException("Selected LLM (${llmModel.name}) has no local file path.")
                onStatusUpdate("Loading ${llmModel.name} into RAM…")
                localBridge.loadLlamaModel(path).getOrThrow()
                repository.markModelLoaded(llmModel)
                loadedLocalLlm = true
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

            // Context budget: keep local 2B-4B prompts comfortably within 4K context; cloud allows larger chunks
            val maxSinglePassChars = if (useLocal) 6_000 else 24_000

            val systemPrompt = buildSummarySystemPrompt(template)
            val finalMarkdown = if (formattedTranscript.length <= maxSinglePassChars) {
                onStatusUpdate("Summarizing with ${modelLabel}…")
                val userPrompt = buildSinglePassUserPrompt(meeting.title, template, formattedTranscript)
                invokeLlm(
                    useLocal = useLocal,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    byoBaseUrl = settings.byoBaseUrl,
                    byoModelId = settings.byoModelId,
                    byoApiKey = byoKey
                )
            } else {
                // Map-Reduce chunking for long 45-90 minute calls
                val chunks = splitTranscriptChunks(formattedTranscript, chunkSizeChars = if (useLocal) 4_800 else 18_000)
                val partialNotes = mutableListOf<String>()
                chunks.forEachIndexed { idx, chunkText ->
                    onStatusUpdate("Condensing part ${idx + 1} of ${chunks.size} with $modelLabel…")
                    val chunkSystem = """
                        You are a meticulous meeting note-taker. Extract every concrete detail, question asked by any participant, clarification or answer given, decision, and follow-up from this transcript excerpt.
                        Stay strictly faithful to what was spoken. Preserve exact tools, skills, numbers, names, and Q&A pairs. Output concise Markdown bullets only.
                    """.trimIndent()
                    val chunkUser = "Meeting: ${meeting.title} (Part ${idx + 1} of ${chunks.size})\n\n$chunkText"
                    val condensed = invokeLlm(
                        useLocal = useLocal,
                        systemPrompt = chunkSystem,
                        userPrompt = chunkUser,
                        byoBaseUrl = settings.byoBaseUrl,
                        byoModelId = settings.byoModelId,
                        byoApiKey = byoKey
                    )
                    partialNotes.add("### Excerpt ${idx + 1}\n$condensed")
                }

                onStatusUpdate("Assembling structured summary sections…")
                val combinedNotes = partialNotes.joinToString("\n\n")
                val synthesisPrompt = buildSynthesisUserPrompt(meeting.title, template, combinedNotes)
                invokeLlm(
                    useLocal = useLocal,
                    systemPrompt = systemPrompt,
                    userPrompt = synthesisPrompt,
                    byoBaseUrl = settings.byoBaseUrl,
                    byoModelId = settings.byoModelId,
                    byoApiKey = byoKey
                )
            }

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
            Result.success(entity)
        } catch (e: Exception) {
            Log.e(TAG, "Meeting summarization failed", e)
            Result.failure(e)
        } finally {
            if (loadedLocalLlm) {
                localBridge.unloadLlamaModel()
                repository.unloadModelsOfKind(ModelKind.LLM_GGUF)
            }
        }
    }

    private suspend fun invokeLlm(
        useLocal: Boolean,
        systemPrompt: String,
        userPrompt: String,
        byoBaseUrl: String,
        byoModelId: String,
        byoApiKey: String
    ): String {
        return if (useLocal) {
            val combinedPrompt = buildString {
                appendLine("### System Instructions")
                appendLine(systemPrompt)
                appendLine()
                appendLine("### Task & Transcript")
                appendLine(userPrompt)
                appendLine()
                appendLine("### Markdown Notes")
            }
            localBridge.generateLlamaCompletion(combinedPrompt).getOrThrow()
        } else {
            byoApiClient.generateChatCompletion(
                baseUrl = byoBaseUrl,
                modelId = byoModelId,
                apiKey = byoApiKey,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt
            ).getOrThrow()
        }
    }

    private fun buildSummarySystemPrompt(template: SummaryTemplateEntity): String = """
        You are an expert meeting note-taker modeled after clean executive minutes.
        Your job is to read a multi-speaker meeting transcript and condense all important details—especially questions asked by team members, follow-ups, and clarifications or answers given—into crisp, scannable Markdown notes.

        STRICT RULES:
        1. Follow the exact Markdown section headings (## ...) specified in the template below.
        2. Never invent facts, requirements, or answers that were not spoken in the transcript.
        3. If a section has no relevant items in the transcript, write "- None mentioned." under that heading.
        4. Use clean Markdown bullets ("- ") and **bold** labels for readability. Do not wrap your response in code fences.
        5. Keep wording concise and actionable so the reader can quickly use these notes to update documents or job descriptions manually.

        TEMPLATE: ${template.title}
        ${template.markdownSections}
    """.trimIndent()

    private fun buildSinglePassUserPrompt(
        meetingTitle: String,
        template: SummaryTemplateEntity,
        formattedTranscript: String
    ): String = """
        Meeting Title: $meetingTitle
        Template: ${template.title}

        Transcript:
        $formattedTranscript

        Write the structured Markdown summary now following the exact headings from the template.
    """.trimIndent()

    private fun buildSynthesisUserPrompt(
        meetingTitle: String,
        template: SummaryTemplateEntity,
        combinedNotes: String
    ): String = """
        Meeting Title: $meetingTitle
        Template: ${template.title}

        Condensed chronological notes from all parts of the meeting:
        $combinedNotes

        Merge and deduplicate these notes into one cohesive, well-organized Markdown summary following the exact headings from the template.
    """.trimIndent()

    private fun formatSpeakerTranscript(
        segments: List<TranscriptSegmentEntity>,
        speakers: List<SpeakerEntity>
    ): String {
        val speakerMap = speakers.associateBy { it.speakerKey }
        return segments.joinToString("\n") { seg ->
            val spk = speakerMap[seg.speakerKey]
            val name = buildString {
                append(spk?.displayName ?: seg.speakerKey)
                if (!spk?.roleTag.isNullOrBlank()) {
                    append(" (")
                    append(spk!!.roleTag)
                    append(")")
                }
            }
            "[${formatDurationClock(seg.startMs)}] $name: ${seg.text}"
        }
    }

    private fun splitTranscriptChunks(text: String, chunkSizeChars: Int): List<String> {
        val lines = text.lines()
        val chunks = mutableListOf<String>()
        val current = StringBuilder()
        for (line in lines) {
            if (current.length + line.length + 1 > chunkSizeChars && current.isNotEmpty()) {
                chunks.add(current.toString().trim())
                // Carry over last 2 lines for conversational continuity across chunk boundaries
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
        // Strip accidental outer ```markdown ... ``` wrappers some LLMs emit
        if (text.startsWith("```")) {
            text = text.removePrefix("```markdown").removePrefix("```md").removePrefix("```").trim()
            if (text.endsWith("```")) {
                text = text.removeSuffix("```").trim()
            }
        }
        return text
    }
}
