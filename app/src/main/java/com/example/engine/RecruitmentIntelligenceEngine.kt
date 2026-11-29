package com.example.engine

import android.util.Log
import com.example.audio.formatDurationClock
import com.example.data.DiffChangeType
import com.example.data.DiffReviewStatus
import com.example.data.InferenceEngineMode
import com.example.data.JdRequirementEntity
import com.example.data.JobDescriptionEntity
import com.example.data.ModelKind
import com.example.data.RecruitTapeRepository
import com.example.data.RequirementDiffEntity
import com.example.data.SettingsRepository
import com.example.data.SpeakerEntity
import com.example.data.TranscriptSegmentEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "RecruitmentIntelligence"

class RecruitmentIntelligenceEngine(
    private val repository: RecruitTapeRepository,
    private val settingsRepository: SettingsRepository,
    private val localBridge: LocalInferenceBridge,
    private val byoApiClient: ByoApiClient
) {

    suspend fun analyzeJdAgainstMeeting(
        jdId: Long,
        meetingId: Long,
        onStatus: (String) -> Unit = {}
    ): Result<List<RequirementDiffEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            val jd = repository.getJdById(jdId)
                ?: throw IllegalArgumentException("Job Description not found.")
            val transcript = repository.getTranscript(meetingId)
            if (transcript.isEmpty()) {
                throw IllegalStateException("This meeting has not been transcribed yet. Process the recording first.")
            }
            val speakers = repository.getSpeakers(meetingId).associateBy { it.speakerKey }
            val settings = settingsRepository.getCurrentSettings()

            val formattedTranscript = transcript.joinToString("\n") { seg ->
                val name = speakers[seg.speakerKey]?.displayName ?: seg.speakerKey
                "[${formatDurationClock(seg.startMs)}] $name: ${seg.text}"
            }

            val systemPrompt = """
                You are a senior technical recruitment analyst.
                Compare the Original Job Description against the Hiring Manager intake call transcript.
                Identify concrete requirement changes requested, clarified, added, or removed during the call.
                Respond ONLY with a valid JSON object containing a "changes" array. No markdown fences, no commentary.
                Each object in "changes" must have:
                - "changeType": one of "ADDED", "MODIFIED", "REMOVED", "CLARIFIED"
                - "section": one of "Must-Have Skills", "Nice-to-Have Skills", "Responsibilities", "Compensation & Logistics", "Interview Process", "Overview"
                - "originalText": original requirement text from JD (empty string if ADDED)
                - "proposedText": concise updated requirement wording
                - "priority": one of "Must-Have", "Nice-to-Have", "Logistics", "Core"
                - "evidenceQuote": short verbatim quote from the transcript supporting this change
                - "evidenceSpeaker": speaker name from transcript
                - "evidenceTimestamp": timestamp string from transcript like "04:12"
            """.trimIndent()

            val userPrompt = """
                === ORIGINAL JOB DESCRIPTION (${jd.title}) ===
                ${jd.rawText.take(6500)}

                === INTAKE CALL TRANSCRIPT ===
                ${formattedTranscript.take(12000)}

                Return strict JSON: {"changes": [ ... ]}
            """.trimIndent()

            var loadedLocalLlm = false
            val rawResponse = try {
                if (settings.llmMode == InferenceEngineMode.LOCAL_ON_DEVICE) {
                    val model = repository.resolveLocalLlmModel(settings.selectedLocalLlmModelId)
                        ?: throw IllegalStateException(
                            "No local GGUF LLM is downloaded. Open Settings → Local Models to download Gemma 2 2B, Llama 3.2 3B, Qwen 2.5 3B, or Qwen 3.5 4B—or switch LLM to Cloud BYO."
                        )
                    val path = model.localFilePath
                        ?: throw IllegalStateException("Selected GGUF model file path is missing.")
                    onStatus("Loading ${model.name} into RAM…")
                    localBridge.loadLlamaModel(path).getOrThrow()
                    repository.markModelLoaded(model)
                    loadedLocalLlm = true
                    onStatus("Running on-device recruitment diff with ${model.name}…")
                    localBridge.generateLlamaCompletion("$systemPrompt\n\n$userPrompt").getOrThrow()
                } else {
                    val apiKey = settingsRepository.getDecryptedByoApiKey()
                    onStatus("Analyzing JD vs transcript via ${settings.byoModelId}…")
                    byoApiClient.generateChatCompletion(
                        baseUrl = settings.byoBaseUrl,
                        modelId = settings.byoModelId,
                        apiKey = apiKey,
                        systemPrompt = systemPrompt,
                        userPrompt = userPrompt
                    ).getOrThrow()
                }
            } finally {
                if (loadedLocalLlm) {
                    localBridge.unloadLlamaModel()
                    repository.unloadModelsOfKind(ModelKind.LLM_GGUF)
                }
            }

            val diffs = parseDiffJson(rawResponse, jdId, meetingId)
            if (diffs.isEmpty()) {
                throw IllegalStateException("Analysis returned no structured requirement changes. Try re-running or check transcript clarity.")
            }
            repository.replaceDiffsForPair(jdId, meetingId, diffs)
            diffs
        }.onFailure { err ->
            Log.e(TAG, "Recruitment intelligence analysis failed", err)
        }
    }

    private fun parseDiffJson(
        raw: String,
        jdId: Long,
        meetingId: Long
    ): List<RequirementDiffEntity> {
        val cleaned = raw
            .replace(Regex("```json\\s*", RegexOption.IGNORE_CASE), "")
            .replace("```", "")
            .trim()

        val startObj = cleaned.indexOf('{')
        val startArr = cleaned.indexOf('[')
        val jsonArray: JSONArray = when {
            startObj >= 0 && (startArr < 0 || startObj < startArr) -> {
                val endObj = cleaned.lastIndexOf('}')
                val obj = JSONObject(cleaned.substring(startObj, (endObj + 1).coerceAtLeast(startObj + 1)))
                obj.optJSONArray("changes") ?: JSONArray()
            }
            startArr >= 0 -> {
                val endArr = cleaned.lastIndexOf(']')
                JSONArray(cleaned.substring(startArr, (endArr + 1).coerceAtLeast(startArr + 1)))
            }
            else -> throw IllegalStateException("LLM output did not contain valid JSON.")
        }

        val results = mutableListOf<RequirementDiffEntity>()
        for (i in 0 until jsonArray.length()) {
            val item = jsonArray.optJSONObject(i) ?: continue
            val rawType = item.optString("changeType", DiffChangeType.CLARIFIED).uppercase()
            val validType = when (rawType) {
                DiffChangeType.ADDED, DiffChangeType.MODIFIED, DiffChangeType.REMOVED, DiffChangeType.CLARIFIED -> rawType
                else -> DiffChangeType.CLARIFIED
            }
            val proposed = item.optString("proposedText").trim()
            val original = item.optString("originalText").trim()
            if (proposed.isEmpty() && original.isEmpty()) continue

            results.add(
                RequirementDiffEntity(
                    jdId = jdId,
                    meetingId = meetingId,
                    changeType = validType,
                    section = item.optString("section", "Must-Have Skills").ifBlank { "Must-Have Skills" },
                    originalText = original,
                    proposedText = proposed.ifEmpty { original },
                    priority = item.optString("priority", "Must-Have").ifBlank { "Must-Have" },
                    evidenceQuote = item.optString("evidenceQuote").trim(),
                    evidenceSpeaker = item.optString("evidenceSpeaker").trim(),
                    evidenceTimestampMs = parseTimestampToMs(item.optString("evidenceTimestamp")),
                    status = DiffReviewStatus.PENDING
                )
            )
        }
        return results
    }

    private fun parseTimestampToMs(raw: String): Long {
        val clean = raw.trim().trim('[', ']')
        val parts = clean.split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 0L
        }
    }
}

object JdReportExporter {

    fun buildUpdatedJdMarkdown(
        jd: JobDescriptionEntity,
        baseRequirements: List<JdRequirementEntity>,
        diffs: List<RequirementDiffEntity>
    ): String {
        val approved = diffs.filter {
            it.status == DiffReviewStatus.APPROVED || it.status == DiffReviewStatus.EDITED
        }
        val removedNormals = approved
            .filter { it.changeType == DiffChangeType.REMOVED }
            .map { it.originalText.lowercase().trim() }
            .toSet()
        val modifiedMap = approved
            .filter { it.changeType == DiffChangeType.MODIFIED }
            .associate {
                it.originalText.lowercase().trim() to (it.editedText?.takeIf { e -> e.isNotBlank() } ?: it.proposedText)
            }

        val grouped = linkedMapOf<String, MutableList<String>>()
        for (req in baseRequirements) {
            val key = req.text.lowercase().trim()
            if (removedNormals.any { it.isNotEmpty() && (key.contains(it) || it.contains(key)) }) {
                continue
            }
            val replacement = modifiedMap.entries.firstOrNull {
                it.key.isNotEmpty() && (key.contains(it.key) || it.key.contains(key))
            }?.value
            grouped.getOrPut(req.section) { mutableListOf() }.add(replacement ?: req.text)
        }

        for (diff in approved) {
            val finalText = diff.editedText?.takeIf { it.isNotBlank() } ?: diff.proposedText
            when (diff.changeType) {
                DiffChangeType.ADDED, DiffChangeType.CLARIFIED -> {
                    grouped.getOrPut(diff.section) { mutableListOf() }.add(finalText)
                }
                DiffChangeType.MODIFIED -> {
                    val alreadyApplied = grouped.values.flatten().any { it == finalText }
                    if (!alreadyApplied) {
                        grouped.getOrPut(diff.section) { mutableListOf() }.add(finalText)
                    }
                }
            }
        }

        return buildString {
            appendLine("# ${jd.title}")
            if (jd.companyOrTeam.isNotBlank()) {
                appendLine("**Team / Client:** ${jd.companyOrTeam}")
            }
            appendLine()
            if (grouped.isEmpty()) {
                appendLine(jd.rawText)
            } else {
                for ((section, items) in grouped) {
                    appendLine("## $section")
                    items.distinct().forEach { item ->
                        appendLine("- $item")
                    }
                    appendLine()
                }
            }
        }.trim()
    }

    fun buildEvidenceAuditMarkdown(
        jd: JobDescriptionEntity,
        baseRequirements: List<JdRequirementEntity>,
        diffs: List<RequirementDiffEntity>
    ): String {
        val approved = diffs.filter {
            it.status == DiffReviewStatus.APPROVED || it.status == DiffReviewStatus.EDITED
        }
        val rejected = diffs.filter { it.status == DiffReviewStatus.REJECTED }
        return buildString {
            appendLine(buildUpdatedJdMarkdown(jd, baseRequirements, diffs))
            appendLine()
            appendLine("---")
            appendLine("## Recruitment Intake Evidence & Change Log")
            appendLine("Approved changes: ${approved.size} | Rejected: ${rejected.size} | Pending: ${diffs.count { it.status == DiffReviewStatus.PENDING }}")
            appendLine()
            approved.forEachIndexed { idx, d ->
                val effective = d.editedText?.takeIf { it.isNotBlank() } ?: d.proposedText
                appendLine("### ${idx + 1}. [${d.changeType}] ${d.section} (${d.priority})")
                if (d.originalText.isNotBlank()) {
                    appendLine("- **Original:** ~~${d.originalText}~~")
                }
                appendLine("- **Approved Update:** $effective")
                if (d.evidenceQuote.isNotBlank()) {
                    appendLine("- **Transcript Evidence (${formatDurationClock(d.evidenceTimestampMs)}, ${d.evidenceSpeaker.ifBlank { "Speaker" }}):** \"${d.evidenceQuote}\"")
                }
                appendLine()
            }
        }.trim()
    }

    fun buildAuditJson(
        jd: JobDescriptionEntity,
        diffs: List<RequirementDiffEntity>
    ): String {
        val root = JSONObject().apply {
            put("jobDescriptionTitle", jd.title)
            put("companyOrTeam", jd.companyOrTeam)
            put("changes", JSONArray().apply {
                diffs.forEach { d ->
                    put(
                        JSONObject().apply {
                            put("changeType", d.changeType)
                            put("section", d.section)
                            put("priority", d.priority)
                            put("status", d.status)
                            put("originalText", d.originalText)
                            put("proposedText", d.proposedText)
                            put("finalText", d.editedText?.takeIf { it.isNotBlank() } ?: d.proposedText)
                            put("evidenceQuote", d.evidenceQuote)
                            put("evidenceSpeaker", d.evidenceSpeaker)
                            put("evidenceTimestampMs", d.evidenceTimestampMs)
                        }
                    )
                }
            })
        }
        return root.toString(2)
    }
}
