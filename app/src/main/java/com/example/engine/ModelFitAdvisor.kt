package com.example.engine

import androidx.compose.runtime.Immutable
import com.example.data.AppSettings
import com.example.data.InferenceEngineMode
import com.example.data.LocalModelEntity
import com.example.data.ModelKind
import com.example.data.ModelStatus
import com.example.data.TranscriptSegmentEntity
import kotlin.math.roundToInt

enum class ModelFitTier {
    OPTIMAL,
    RECOMMEND_UPGRADE,
    STRONGLY_RECOMMEND_UPGRADE
}

@Immutable
data class ModelFitRecommendation(
    val tier: ModelFitTier,
    val badgeLabel: String,
    val detailMessage: String,
    val actionLabel: String? = null,
    val targetLocalModelId: String? = null,
    val targetLocalModelName: String? = null,
    val switchToCloud: Boolean = false,
    val openLocalModelsSettings: Boolean = false
)

/**
 * Evaluates recording duration and transcribed word count against the active AI summary engine
 * so users know when a small 2B/3B local model may struggle with a long transcript and can switch
 * models in one tap.
 */
object ModelFitAdvisor {

    private enum class TranscriptSize { SHORT, MEDIUM, LONG }
    private enum class LocalSizeTier(val rank: Int, val label: String) {
        SMALL_2B(1, "2B"),
        MEDIUM_3B(2, "3B"),
        LARGE_4B(3, "4B+")
    }

    /**
     * Concise duration-capacity guidance displayed on each Local LLM card in Settings.
     */
    fun capacityHintForLocalLlm(model: LocalModelEntity): String? {
        if (model.kind != ModelKind.LLM_GGUF) return null
        return when (model.id) {
            "gemma-2-2b-q4" -> "Best for short calls (< 10 min) · Small models lose detail on long meetings"
            "llama-3.2-3b-q4", "qwen2.5-3b-q4" -> "Best for short & medium calls (up to ~25 min)"
            "qwen3.5-4b-q4" -> "Best local model for longer meetings (up to ~40 min)"
            else -> when (classifyLocalTier(model)) {
                LocalSizeTier.SMALL_2B -> "Best for short recordings (< 10 min)"
                LocalSizeTier.MEDIUM_3B -> "Best for short & medium calls (up to ~25 min)"
                LocalSizeTier.LARGE_4B -> "Best local model for longer meetings (up to ~40 min)"
            }
        }
    }

    fun evaluate(
        durationMs: Long,
        transcript: List<TranscriptSegmentEntity>,
        settings: AppSettings,
        allModels: List<LocalModelEntity>
    ): ModelFitRecommendation? {
        if (transcript.isEmpty()) return null

        val wordCount = transcript.sumOf { seg ->
            seg.text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
        }
        val durationMin = durationMs / 60_000.0
        val lengthTag = formatLengthTag(durationMs, wordCount)

        val transcriptSize = when {
            durationMin > 25.0 || wordCount > 4_500 -> TranscriptSize.LONG
            durationMin >= 10.0 || wordCount >= 1_800 -> TranscriptSize.MEDIUM
            else -> TranscriptSize.SHORT
        }

        val downloadedLlms = allModels.filter {
            it.kind == ModelKind.LLM_GGUF &&
                (it.status == ModelStatus.READY || it.status == ModelStatus.LOADED)
        }
        val cloudConfigured = settings.hasByoApiKey ||
            settings.byoLlmConfigured ||
            settings.byoBaseUrl.startsWith("http://127.0.0.1") ||
            settings.byoBaseUrl.startsWith("http://localhost") ||
            settings.byoBaseUrl.startsWith("http://10.0.2.2")

        // Cloud BYO handles every duration tier comfortably
        if (settings.llmMode == InferenceEngineMode.BYO_ENDPOINT) {
            return if (cloudConfigured) {
                ModelFitRecommendation(
                    tier = ModelFitTier.OPTIMAL,
                    badgeLabel = "GOOD FIT · CLOUD",
                    detailMessage = "Cloud (${settings.byoModelId}) handles this $lengthTag transcript with full context."
                )
            } else {
                ModelFitRecommendation(
                    tier = ModelFitTier.STRONGLY_RECOMMEND_UPGRADE,
                    badgeLabel = "CLOUD KEY NEEDED",
                    detailMessage = "Add your Cloud API key in Settings or switch to a downloaded local model.",
                    actionLabel = downloadedLlms.maxByOrNull { classifyLocalTier(it).rank }?.let { "Use ${shortModelName(it)}" }
                        ?: "Open Settings",
                    targetLocalModelId = downloadedLlms.maxByOrNull { classifyLocalTier(it).rank }?.id,
                    targetLocalModelName = downloadedLlms.maxByOrNull { classifyLocalTier(it).rank }?.name,
                    openLocalModelsSettings = downloadedLlms.isEmpty()
                )
            }
        }

        // Local On-Device Mode
        val activeLocal = downloadedLlms.firstOrNull { it.id == settings.selectedLocalLlmModelId }
            ?: downloadedLlms.firstOrNull()

        if (activeLocal == null) {
            val recommendedName = when (transcriptSize) {
                TranscriptSize.SHORT -> "Qwen 2.5 3B or Gemma 2 2B"
                TranscriptSize.MEDIUM -> "Qwen 2.5 3B or Qwen 3.5 4B"
                TranscriptSize.LONG -> "Qwen 3.5 4B or Cloud"
            }
            return ModelFitRecommendation(
                tier = ModelFitTier.STRONGLY_RECOMMEND_UPGRADE,
                badgeLabel = "MODEL NEEDED",
                detailMessage = "No local summary model installed. For this $lengthTag transcript, use $recommendedName.",
                actionLabel = if (cloudConfigured) "Use Cloud" else "Get Model",
                switchToCloud = cloudConfigured,
                openLocalModelsSettings = !cloudConfigured
            )
        }

        val activeTier = classifyLocalTier(activeLocal)
        val best4B = downloadedLlms
            .filter { classifyLocalTier(it) == LocalSizeTier.LARGE_4B && it.id != activeLocal.id }
            .firstOrNull()
        val best3B = downloadedLlms
            .filter { classifyLocalTier(it) == LocalSizeTier.MEDIUM_3B && it.id != activeLocal.id }
            .sortedByDescending { it.isRecommended }
            .firstOrNull()

        return when (transcriptSize) {
            TranscriptSize.SHORT -> {
                ModelFitRecommendation(
                    tier = ModelFitTier.OPTIMAL,
                    badgeLabel = "GOOD FIT · ${shortModelName(activeLocal).uppercase()}",
                    detailMessage = "${activeLocal.name} handles this $lengthTag transcript accurately."
                )
            }

            TranscriptSize.MEDIUM -> {
                when (activeTier) {
                    LocalSizeTier.LARGE_4B, LocalSizeTier.MEDIUM_3B -> {
                        ModelFitRecommendation(
                            tier = ModelFitTier.OPTIMAL,
                            badgeLabel = "GOOD FIT · ${shortModelName(activeLocal).uppercase()}",
                            detailMessage = "${activeLocal.name} is well suited for this $lengthTag transcript."
                        )
                    }
                    LocalSizeTier.SMALL_2B -> {
                        val upgradeTarget = best4B ?: best3B
                        when {
                            upgradeTarget != null -> ModelFitRecommendation(
                                tier = ModelFitTier.RECOMMEND_UPGRADE,
                                badgeLabel = "3B–4B ADVISED",
                                detailMessage = "Small 2B models can miss details on $lengthTag transcripts. Switch to ${upgradeTarget.name} for stronger accuracy.",
                                actionLabel = "Switch to ${shortModelName(upgradeTarget)}",
                                targetLocalModelId = upgradeTarget.id,
                                targetLocalModelName = upgradeTarget.name
                            )
                            cloudConfigured -> ModelFitRecommendation(
                                tier = ModelFitTier.RECOMMEND_UPGRADE,
                                badgeLabel = "CLOUD ADVISED",
                                detailMessage = "Small 2B models can miss details on $lengthTag transcripts. Cloud BYO preserves full accuracy.",
                                actionLabel = "Switch to Cloud",
                                switchToCloud = true
                            )
                            else -> ModelFitRecommendation(
                                tier = ModelFitTier.RECOMMEND_UPGRADE,
                                badgeLabel = "3B–4B ADVISED",
                                detailMessage = "Small 2B models can miss details on $lengthTag transcripts. Download a 3B–4B model for cleaner summaries.",
                                actionLabel = "Get 3B / 4B Model",
                                openLocalModelsSettings = true
                            )
                        }
                    }
                }
            }

            TranscriptSize.LONG -> {
                when (activeTier) {
                    LocalSizeTier.LARGE_4B -> {
                        if (durationMin > 40.0 || wordCount > 7_000) {
                            ModelFitRecommendation(
                                tier = if (cloudConfigured) ModelFitTier.RECOMMEND_UPGRADE else ModelFitTier.OPTIMAL,
                                badgeLabel = if (cloudConfigured) "CLOUD RECOMMENDED" else "LONG CALL · 4B LOCAL",
                                detailMessage = if (cloudConfigured) {
                                    "For very long $lengthTag transcripts, Cloud BYO keeps the full context in one pass."
                                } else {
                                    "${activeLocal.name} is your strongest local model and will condense this $lengthTag transcript in parts."
                                },
                                actionLabel = if (cloudConfigured) "Switch to Cloud" else null,
                                switchToCloud = cloudConfigured
                            )
                        } else {
                            ModelFitRecommendation(
                                tier = ModelFitTier.OPTIMAL,
                                badgeLabel = "GOOD FIT · 4B LOCAL",
                                detailMessage = "${activeLocal.name} is well equipped for this $lengthTag transcript."
                            )
                        }
                    }
                    LocalSizeTier.MEDIUM_3B, LocalSizeTier.SMALL_2B -> {
                        val sizeNote = "Small ${activeTier.label} models struggle to keep full accuracy on $lengthTag transcripts."
                        when {
                            cloudConfigured -> ModelFitRecommendation(
                                tier = ModelFitTier.STRONGLY_RECOMMEND_UPGRADE,
                                badgeLabel = "LONG CALL · CLOUD ADVISED",
                                detailMessage = "$sizeNote Switch to Cloud BYO for complete context.",
                                actionLabel = "Switch to Cloud",
                                switchToCloud = true
                            )
                            best4B != null -> ModelFitRecommendation(
                                tier = ModelFitTier.STRONGLY_RECOMMEND_UPGRADE,
                                badgeLabel = "LONG CALL · 4B ADVISED",
                                detailMessage = "$sizeNote Switch to ${best4B.name} for far better accuracy.",
                                actionLabel = "Switch to ${shortModelName(best4B)}",
                                targetLocalModelId = best4B.id,
                                targetLocalModelName = best4B.name
                            )
                            activeTier == LocalSizeTier.SMALL_2B && best3B != null -> ModelFitRecommendation(
                                tier = ModelFitTier.STRONGLY_RECOMMEND_UPGRADE,
                                badgeLabel = "LONG CALL · LARGER MODEL",
                                detailMessage = "$sizeNote Switch to ${best3B.name} or get Qwen 3.5 4B.",
                                actionLabel = "Switch to ${shortModelName(best3B)}",
                                targetLocalModelId = best3B.id,
                                targetLocalModelName = best3B.name
                            )
                            else -> ModelFitRecommendation(
                                tier = ModelFitTier.STRONGLY_RECOMMEND_UPGRADE,
                                badgeLabel = "LONG CALL · 4B OR CLOUD",
                                detailMessage = "$sizeNote Download Qwen 3.5 4B or configure Cloud BYO for reliable results.",
                                actionLabel = "Get 4B Model",
                                openLocalModelsSettings = true
                            )
                        }
                    }
                }
            }
        }
    }

    private fun classifyLocalTier(model: LocalModelEntity): LocalSizeTier {
        val idLower = model.id.lowercase()
        val nameLower = model.name.lowercase()
        return when {
            idLower.contains("4b") || idLower.contains("7b") || idLower.contains("8b") ||
                nameLower.contains("4b") || nameLower.contains("7b") || nameLower.contains("8b") ||
                model.sizeBytes >= 2_400_000_000L -> LocalSizeTier.LARGE_4B
            idLower.contains("3b") || nameLower.contains("3b") ||
                model.sizeBytes >= 1_800_000_000L -> LocalSizeTier.MEDIUM_3B
            else -> LocalSizeTier.SMALL_2B
        }
    }

    private fun shortModelName(model: LocalModelEntity): String = when (model.id) {
        "gemma-2-2b-q4" -> "Gemma 2B"
        "llama-3.2-3b-q4" -> "Llama 3B"
        "qwen2.5-3b-q4" -> "Qwen 3B"
        "qwen3.5-4b-q4" -> "Qwen 4B"
        else -> model.name.removeSuffix(" Instruct").trim()
    }

    private fun formatLengthTag(durationMs: Long, wordCount: Int): String {
        val mins = (durationMs / 60_000.0).roundToInt()
        val durLabel = if (mins >= 1) "${mins}m" else "<1m"
        return "$durLabel · $wordCount words"
    }
}
