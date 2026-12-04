package com.example.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import java.io.File

class RecruitTapeRepository(
    private val db: AppDatabase
) {
    val meetings: Flow<List<MeetingEntity>> = db.meetingDao().observeAllMeetings()
    val jobDescriptions: Flow<List<JobDescriptionEntity>> = db.jobDescriptionDao().observeAllJds()
    val localModels: Flow<List<LocalModelEntity>> = db.localModelDao().observeAllModels()
    val summaryTemplates: Flow<List<SummaryTemplateEntity>> = db.summaryTemplateDao().observeAllTemplates()
    val allSummaries: Flow<List<MeetingSummaryEntity>> = db.meetingSummaryDao().observeAllSummaries()

    suspend fun ensureSummaryTemplatesSeeded() {
        db.withTransaction {
            val builtIns = SummaryTemplateSeeder.builtInTemplates()
            db.summaryTemplateDao().insertAllIfMissing(builtIns)
            builtIns.forEach { tpl ->
                db.summaryTemplateDao().refreshBuiltInIfOutdated(
                    id = tpl.id,
                    title = tpl.title,
                    description = tpl.description,
                    markdownSections = tpl.markdownSections,
                    updatedAt = tpl.updatedAt
                )
            }
        }
    }

    suspend fun ensureModelCatalogSeeded() {
        db.withTransaction {
            val catalog = ModelCatalogSeeder.defaultCatalog()
            db.localModelDao().deleteModelsByIds(ModelCatalogSeeder.obsoleteIds)
            db.localModelDao().insertAllIfMissing(catalog)
            catalog.forEach { m ->
                db.localModelDao().updateCatalogMetadata(
                    id = m.id,
                    name = m.name,
                    family = m.family,
                    quantization = m.quantization,
                    description = m.description,
                    isRecommended = m.isRecommended,
                    downloadUrl = m.downloadUrl
                )
            }
        }
    }

    fun observeMeeting(id: Long): Flow<MeetingEntity?> = db.meetingDao().observeMeeting(id)
    fun observeVadSegments(meetingId: Long): Flow<List<VadSegmentEntity>> =
        db.vadSegmentDao().observeSegments(meetingId)

    fun observeSpeakers(meetingId: Long): Flow<List<SpeakerEntity>> =
        db.speakerDao().observeSpeakers(meetingId)

    fun observeTranscript(meetingId: Long): Flow<List<TranscriptSegmentEntity>> =
        db.transcriptDao().observeTranscript(meetingId)

    fun observeJd(jdId: Long): Flow<JobDescriptionEntity?> = db.jobDescriptionDao().observeJd(jdId)
    fun observeJdRequirements(jdId: Long): Flow<List<JdRequirementEntity>> =
        db.jdRequirementDao().observeRequirements(jdId)

    fun observeDiffsForJd(jdId: Long): Flow<List<RequirementDiffEntity>> =
        db.requirementDiffDao().observeDiffsForJd(jdId)

    suspend fun getMeetingById(id: Long): MeetingEntity? = db.meetingDao().getMeetingById(id)
    suspend fun getVadSegments(meetingId: Long): List<VadSegmentEntity> =
        db.vadSegmentDao().getSegmentsForMeeting(meetingId)

    suspend fun getSpeakers(meetingId: Long): List<SpeakerEntity> =
        db.speakerDao().getSpeakersForMeeting(meetingId)

    suspend fun getTranscript(meetingId: Long): List<TranscriptSegmentEntity> =
        db.transcriptDao().getTranscriptForMeeting(meetingId)

    suspend fun getJdById(jdId: Long): JobDescriptionEntity? = db.jobDescriptionDao().getJdById(jdId)
    suspend fun getJdRequirements(jdId: Long): List<JdRequirementEntity> =
        db.jdRequirementDao().getRequirements(jdId)

    suspend fun getDiffsForJd(jdId: Long): List<RequirementDiffEntity> =
        db.requirementDiffDao().getDiffsForJd(jdId)

    suspend fun saveCompletedRecording(
        meeting: MeetingEntity,
        vadSegments: List<VadSegmentEntity>
    ): Long {
        return db.withTransaction {
            val meetingId = db.meetingDao().insertMeeting(meeting)
            if (vadSegments.isNotEmpty()) {
                db.vadSegmentDao().insertAll(vadSegments.map { it.copy(meetingId = meetingId) })
            }
            meetingId
        }
    }

    suspend fun saveTranscriptAndSpeakers(
        meetingId: Long,
        speakers: List<SpeakerEntity>,
        segments: List<TranscriptSegmentEntity>
    ) {
        db.withTransaction {
            db.speakerDao().deleteForMeeting(meetingId)
            db.transcriptDao().deleteForMeeting(meetingId)
            db.speakerDao().insertAll(speakers.map { it.copy(meetingId = meetingId) })
            db.transcriptDao().insertAll(segments.map { it.copy(meetingId = meetingId) })
            db.meetingDao().updateProcessingState(
                meetingId = meetingId,
                state = MeetingProcessingState.READY,
                message = "Transcript ready (${segments.size} segments)",
                error = null
            )
        }
    }

    suspend fun updateMeetingProcessingState(
        meetingId: Long,
        state: String,
        message: String? = null,
        error: String? = null
    ) {
        db.meetingDao().updateProcessingState(meetingId, state, message, error)
    }

    suspend fun renameMeeting(meetingId: Long, newTitle: String) {
        val cleaned = newTitle.trim()
        if (cleaned.isNotEmpty()) {
            db.meetingDao().renameMeeting(meetingId, cleaned)
        }
    }

    suspend fun linkJdToMeeting(meetingId: Long, jdId: Long?) {
        db.meetingDao().linkJd(meetingId, jdId)
    }

    suspend fun renameSpeaker(
        meetingId: Long,
        speakerKey: String,
        displayName: String,
        roleTag: String
    ) {
        val cleaned = displayName.trim()
        if (cleaned.isNotEmpty()) {
            db.speakerDao().renameSpeaker(meetingId, speakerKey, cleaned, roleTag.trim())
        }
    }

    suspend fun reassignSegmentSpeaker(segmentId: Long, newSpeakerKey: String) {
        db.transcriptDao().reassignSegmentSpeaker(segmentId, newSpeakerKey)
    }

    suspend fun addManualSpeakerAndAssign(
        meetingId: Long,
        segmentId: Long,
        displayName: String,
        roleTag: String = ""
    ) {
        val cleaned = displayName.trim()
        if (cleaned.isEmpty()) return
        db.withTransaction {
            val existing = db.speakerDao().getSpeakersForMeeting(meetingId)
            val matched = existing.firstOrNull { it.displayName.equals(cleaned, ignoreCase = true) }
            val speakerKey = if (matched != null) {
                if (roleTag.isNotBlank() && matched.roleTag.isBlank()) {
                    db.speakerDao().renameSpeaker(meetingId, matched.speakerKey, matched.displayName, roleTag.trim())
                }
                matched.speakerKey
            } else {
                val nextIndex = existing.size
                val key = "manual_${System.currentTimeMillis()}_${nextIndex + 1}"
                db.speakerDao().insert(
                    SpeakerEntity(
                        meetingId = meetingId,
                        speakerKey = key,
                        displayName = cleaned,
                        roleTag = roleTag.trim(),
                        colorIndex = nextIndex
                    )
                )
                key
            }
            db.transcriptDao().reassignSegmentSpeaker(segmentId, speakerKey)
        }
    }

    suspend fun clearSegmentSpeaker(meetingId: Long, segmentId: Long) {
        db.withTransaction {
            db.transcriptDao().reassignSegmentSpeaker(segmentId, "")
            db.speakerDao().deleteUnusedForMeeting(meetingId)
        }
    }

    suspend fun updateTranscriptSegmentText(segmentId: Long, newText: String) {
        db.transcriptDao().updateSegmentText(segmentId, newText.trim())
    }

    suspend fun deleteMeetingWithFiles(meetingId: Long) {
        val existing = db.meetingDao().getMeetingById(meetingId)
        db.meetingDao().deleteMeeting(meetingId)
        existing?.let {
            runCatching { File(it.archiveFilePath).delete() }
            if (it.pcm16kFilePath != it.archiveFilePath) {
                runCatching { File(it.pcm16kFilePath).delete() }
            }
        }
    }

    suspend fun saveJobDescription(
        jd: JobDescriptionEntity,
        requirements: List<JdRequirementEntity>
    ): Long {
        return db.withTransaction {
            val jdId = db.jobDescriptionDao().insertJd(jd)
            db.jdRequirementDao().deleteForJd(jdId)
            if (requirements.isNotEmpty()) {
                db.jdRequirementDao().insertAll(requirements.map { it.copy(jdId = jdId) })
            }
            jdId
        }
    }

    suspend fun deleteJobDescription(jdId: Long) {
        db.jobDescriptionDao().deleteJd(jdId)
    }

    suspend fun replaceDiffsForPair(
        jdId: Long,
        meetingId: Long,
        diffs: List<RequirementDiffEntity>
    ) {
        db.withTransaction {
            db.requirementDiffDao().deleteForPair(jdId, meetingId)
            if (diffs.isNotEmpty()) {
                db.requirementDiffDao().insertAll(
                    diffs.map { it.copy(jdId = jdId, meetingId = meetingId) }
                )
            }
        }
    }

    suspend fun updateDiffReviewStatus(diffId: Long, status: String, editedText: String? = null) {
        db.requirementDiffDao().updateReviewStatus(diffId, status, editedText)
    }

    // Model DAO delegates
    suspend fun getModelById(id: String): LocalModelEntity? = db.localModelDao().getById(id)
    suspend fun getLoadedModel(kind: String): LocalModelEntity? = db.localModelDao().getLoadedModel(kind)
    suspend fun getLoadedOrReadyModel(kind: String): LocalModelEntity? =
        db.localModelDao().getLoadedModel(kind) ?: db.localModelDao().getFirstReadyModel(kind)

    suspend fun resolveLocalVoiceModel(selectedId: String): LocalModelEntity? {
        if (selectedId.isNotBlank()) {
            val chosen = db.localModelDao().getById(selectedId)
            if (chosen != null &&
                (chosen.kind == ModelKind.PARAKEET_ONNX || chosen.kind == ModelKind.WHISPER_GGML) &&
                (chosen.status == ModelStatus.READY || chosen.status == ModelStatus.LOADED)
            ) {
                return chosen
            }
        }
        return db.localModelDao().getBestReadyVoiceModel()
    }

    suspend fun resolveLocalLlmModel(selectedId: String): LocalModelEntity? {
        if (selectedId.isNotBlank()) {
            val chosen = db.localModelDao().getById(selectedId)
            if (chosen != null &&
                chosen.kind == ModelKind.LLM_GGUF &&
                (chosen.status == ModelStatus.READY || chosen.status == ModelStatus.LOADED)
            ) {
                return chosen
            }
        }
        return getLoadedOrReadyModel(ModelKind.LLM_GGUF)
    }

    suspend fun upsertModel(model: LocalModelEntity) = db.localModelDao().upsert(model)
    suspend fun updateModelProgress(id: String, status: String, bytes: Long, error: String? = null) =
        db.localModelDao().updateDownloadProgress(id, status, bytes, error)

    suspend fun markModelComplete(
        id: String,
        status: String,
        filePath: String?,
        bytes: Long,
        verified: Boolean,
        error: String? = null
    ) = db.localModelDao().markDownloadComplete(id, status, filePath, bytes, verified, error)

    suspend fun markModelLoaded(model: LocalModelEntity) {
        db.withTransaction {
            if (model.kind == ModelKind.PARAKEET_ONNX || model.kind == ModelKind.WHISPER_GGML) {
                db.localModelDao().unloadAllVoiceModels()
            } else {
                db.localModelDao().unloadAllOfKind(model.kind)
            }
            db.localModelDao().updateStatus(model.id, ModelStatus.LOADED)
        }
    }

    suspend fun unloadModelsOfKind(kind: String) {
        if (kind == ModelKind.PARAKEET_ONNX || kind == ModelKind.WHISPER_GGML) {
            db.localModelDao().unloadAllVoiceModels()
        } else {
            db.localModelDao().unloadAllOfKind(kind)
        }
    }

    suspend fun deleteCustomModelRecord(id: String) {
        db.localModelDao().deleteCustomModel(id)
    }

    // Summary & Template delegates
    fun observeSummaryForMeeting(meetingId: Long): Flow<MeetingSummaryEntity?> =
        db.meetingSummaryDao().observeSummaryForMeeting(meetingId)

    suspend fun getSummaryForMeeting(meetingId: Long): MeetingSummaryEntity? =
        db.meetingSummaryDao().getSummaryForMeeting(meetingId)

    suspend fun saveSummary(summary: MeetingSummaryEntity) =
        db.meetingSummaryDao().upsertSummary(summary)

    suspend fun getTemplateById(id: String): SummaryTemplateEntity? =
        db.summaryTemplateDao().getById(id)

    suspend fun saveCustomTemplate(template: SummaryTemplateEntity) =
        db.summaryTemplateDao().upsert(template)

    suspend fun deleteCustomTemplate(id: String) =
        db.summaryTemplateDao().deleteCustomTemplate(id)
}
