package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MeetingDao {
    @Query("SELECT * FROM meetings ORDER BY createdAt DESC")
    fun observeAllMeetings(): Flow<List<MeetingEntity>>

    @Query("SELECT * FROM meetings WHERE id = :id")
    fun observeMeeting(id: Long): Flow<MeetingEntity?>

    @Query("SELECT * FROM meetings WHERE id = :id")
    suspend fun getMeetingById(id: Long): MeetingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeeting(meeting: MeetingEntity): Long

    @Update
    suspend fun updateMeeting(meeting: MeetingEntity)

    @Query("UPDATE meetings SET linkedJdId = :jdId WHERE id = :meetingId")
    suspend fun linkJd(meetingId: Long, jdId: Long?)

    @Query("UPDATE meetings SET title = :title WHERE id = :meetingId")
    suspend fun renameMeeting(meetingId: Long, title: String)

    @Query(
        "UPDATE meetings SET processingState = :state, processingMessage = :message, errorMessage = :error WHERE id = :meetingId"
    )
    suspend fun updateProcessingState(
        meetingId: Long,
        state: String,
        message: String? = null,
        error: String? = null
    )

    @Query("DELETE FROM meetings WHERE id = :meetingId")
    suspend fun deleteMeeting(meetingId: Long)
}

@Dao
interface VadSegmentDao {
    @Query("SELECT * FROM vad_segments WHERE meetingId = :meetingId ORDER BY startMs ASC")
    fun observeSegments(meetingId: Long): Flow<List<VadSegmentEntity>>

    @Query("SELECT * FROM vad_segments WHERE meetingId = :meetingId ORDER BY startMs ASC")
    suspend fun getSegmentsForMeeting(meetingId: Long): List<VadSegmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(segments: List<VadSegmentEntity>)

    @Query("DELETE FROM vad_segments WHERE meetingId = :meetingId")
    suspend fun deleteForMeeting(meetingId: Long)
}

@Dao
interface SpeakerDao {
    @Query("SELECT * FROM speakers WHERE meetingId = :meetingId ORDER BY speakerKey ASC")
    fun observeSpeakers(meetingId: Long): Flow<List<SpeakerEntity>>

    @Query("SELECT * FROM speakers WHERE meetingId = :meetingId ORDER BY speakerKey ASC")
    suspend fun getSpeakersForMeeting(meetingId: Long): List<SpeakerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(speakers: List<SpeakerEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(speaker: SpeakerEntity)

    @Query(
        "UPDATE speakers SET displayName = :displayName, roleTag = :roleTag WHERE meetingId = :meetingId AND speakerKey = :speakerKey"
    )
    suspend fun renameSpeaker(
        meetingId: Long,
        speakerKey: String,
        displayName: String,
        roleTag: String
    )

    @Query("DELETE FROM speakers WHERE meetingId = :meetingId")
    suspend fun deleteForMeeting(meetingId: Long)

    @Query(
        "DELETE FROM speakers WHERE meetingId = :meetingId AND speakerKey NOT IN " +
            "(SELECT DISTINCT speakerKey FROM transcript_segments WHERE meetingId = :meetingId AND speakerKey != '')"
    )
    suspend fun deleteUnusedForMeeting(meetingId: Long)
}

@Dao
interface TranscriptDao {
    @Query("SELECT * FROM transcript_segments WHERE meetingId = :meetingId ORDER BY startMs ASC")
    fun observeTranscript(meetingId: Long): Flow<List<TranscriptSegmentEntity>>

    @Query("SELECT * FROM transcript_segments WHERE meetingId = :meetingId ORDER BY startMs ASC")
    suspend fun getTranscriptForMeeting(meetingId: Long): List<TranscriptSegmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(segments: List<TranscriptSegmentEntity>)

    @Query("UPDATE transcript_segments SET speakerKey = :newSpeakerKey WHERE id = :segmentId")
    suspend fun reassignSegmentSpeaker(segmentId: Long, newSpeakerKey: String)

    @Query("UPDATE transcript_segments SET text = :text WHERE id = :segmentId")
    suspend fun updateSegmentText(segmentId: Long, text: String)

    @Query("DELETE FROM transcript_segments WHERE meetingId = :meetingId")
    suspend fun deleteForMeeting(meetingId: Long)
}

@Dao
interface JobDescriptionDao {
    @Query("SELECT * FROM job_descriptions ORDER BY updatedAt DESC")
    fun observeAllJds(): Flow<List<JobDescriptionEntity>>

    @Query("SELECT * FROM job_descriptions WHERE id = :id")
    fun observeJd(id: Long): Flow<JobDescriptionEntity?>

    @Query("SELECT * FROM job_descriptions WHERE id = :id")
    suspend fun getJdById(id: Long): JobDescriptionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJd(jd: JobDescriptionEntity): Long

    @Update
    suspend fun updateJd(jd: JobDescriptionEntity)

    @Query("DELETE FROM job_descriptions WHERE id = :id")
    suspend fun deleteJd(id: Long)
}

@Dao
interface JdRequirementDao {
    @Query("SELECT * FROM jd_requirements WHERE jdId = :jdId ORDER BY orderIndex ASC")
    fun observeRequirements(jdId: Long): Flow<List<JdRequirementEntity>>

    @Query("SELECT * FROM jd_requirements WHERE jdId = :jdId ORDER BY orderIndex ASC")
    suspend fun getRequirements(jdId: Long): List<JdRequirementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<JdRequirementEntity>)

    @Query("DELETE FROM jd_requirements WHERE jdId = :jdId")
    suspend fun deleteForJd(jdId: Long)
}

@Dao
interface RequirementDiffDao {
    @Query("SELECT * FROM requirement_diffs WHERE jdId = :jdId ORDER BY createdAt DESC, id ASC")
    fun observeDiffsForJd(jdId: Long): Flow<List<RequirementDiffEntity>>

    @Query(
        "SELECT * FROM requirement_diffs WHERE jdId = :jdId AND meetingId = :meetingId ORDER BY id ASC"
    )
    fun observeDiffsForPair(jdId: Long, meetingId: Long): Flow<List<RequirementDiffEntity>>

    @Query("SELECT * FROM requirement_diffs WHERE jdId = :jdId ORDER BY id ASC")
    suspend fun getDiffsForJd(jdId: Long): List<RequirementDiffEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(diffs: List<RequirementDiffEntity>)

    @Query(
        "UPDATE requirement_diffs SET status = :status, editedText = :editedText WHERE id = :diffId"
    )
    suspend fun updateReviewStatus(diffId: Long, status: String, editedText: String?)

    @Query("DELETE FROM requirement_diffs WHERE jdId = :jdId AND meetingId = :meetingId")
    suspend fun deleteForPair(jdId: Long, meetingId: Long)
}

@Dao
interface LocalModelDao {
    @Query("SELECT * FROM local_models ORDER BY kind DESC, sizeBytes ASC")
    fun observeAllModels(): Flow<List<LocalModelEntity>>

    @Query("SELECT * FROM local_models WHERE kind = :kind ORDER BY sizeBytes ASC")
    fun observeModelsByKind(kind: String): Flow<List<LocalModelEntity>>

    @Query("SELECT * FROM local_models WHERE id = :id")
    suspend fun getById(id: String): LocalModelEntity?

    @Query("SELECT * FROM local_models WHERE kind = :kind AND status = 'LOADED' LIMIT 1")
    suspend fun getLoadedModel(kind: String): LocalModelEntity?

    @Query("SELECT * FROM local_models WHERE kind = :kind AND status = 'READY' ORDER BY isRecommended DESC, sizeBytes ASC LIMIT 1")
    suspend fun getFirstReadyModel(kind: String): LocalModelEntity?

    @Query("SELECT * FROM local_models WHERE kind IN ('PARAKEET_ONNX', 'WHISPER_GGML') AND status IN ('LOADED', 'READY') ORDER BY CASE status WHEN 'LOADED' THEN 0 ELSE 1 END, isRecommended DESC, sizeBytes ASC LIMIT 1")
    suspend fun getBestReadyVoiceModel(): LocalModelEntity?

    @Query("SELECT COUNT(*) FROM local_models")
    suspend fun countModels(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIfMissing(models: List<LocalModelEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(model: LocalModelEntity)

    @Query(
        "UPDATE local_models SET name = :name, family = :family, quantization = :quantization, description = :description, isRecommended = :isRecommended, downloadUrl = :downloadUrl WHERE id = :id"
    )
    suspend fun updateCatalogMetadata(
        id: String,
        name: String,
        family: String,
        quantization: String,
        description: String,
        isRecommended: Boolean,
        downloadUrl: String
    )

    @Query(
        "UPDATE local_models SET status = :status, downloadedBytes = :downloadedBytes, errorMessage = :error WHERE id = :id"
    )
    suspend fun updateDownloadProgress(
        id: String,
        status: String,
        downloadedBytes: Long,
        error: String? = null
    )

    @Query(
        "UPDATE local_models SET status = :status, localFilePath = :filePath, downloadedBytes = :downloadedBytes, checksumVerified = :verified, errorMessage = :error WHERE id = :id"
    )
    suspend fun markDownloadComplete(
        id: String,
        status: String,
        filePath: String?,
        downloadedBytes: Long,
        verified: Boolean,
        error: String? = null
    )

    @Query("UPDATE local_models SET status = 'READY' WHERE kind = :kind AND status = 'LOADED'")
    suspend fun unloadAllOfKind(kind: String)

    @Query("UPDATE local_models SET status = 'READY' WHERE kind IN ('PARAKEET_ONNX', 'WHISPER_GGML') AND status = 'LOADED'")
    suspend fun unloadAllVoiceModels()

    @Query("UPDATE local_models SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String)

    @Query("DELETE FROM local_models WHERE id = :id")
    suspend fun deleteCustomModel(id: String)

    @Query("DELETE FROM local_models WHERE id IN (:ids)")
    suspend fun deleteModelsByIds(ids: List<String>)
}

@Dao
interface SummaryTemplateDao {
    @Query("SELECT * FROM summary_templates ORDER BY isBuiltIn DESC, updatedAt DESC")
    fun observeAllTemplates(): Flow<List<SummaryTemplateEntity>>

    @Query("SELECT * FROM summary_templates WHERE id = :id")
    suspend fun getById(id: String): SummaryTemplateEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIfMissing(templates: List<SummaryTemplateEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(template: SummaryTemplateEntity)

    @Query(
        "UPDATE summary_templates SET title = :title, description = :description, markdownSections = :markdownSections, updatedAt = :updatedAt WHERE id = :id AND isBuiltIn = 1 AND updatedAt < :updatedAt"
    )
    suspend fun refreshBuiltInIfOutdated(
        id: String,
        title: String,
        description: String,
        markdownSections: String,
        updatedAt: Long
    )

    @Query("DELETE FROM summary_templates WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomTemplate(id: String)
}

@Dao
interface MeetingSummaryDao {
    @Query("SELECT * FROM meeting_summaries")
    fun observeAllSummaries(): Flow<List<MeetingSummaryEntity>>

    @Query("SELECT * FROM meeting_summaries WHERE meetingId = :meetingId LIMIT 1")
    fun observeSummaryForMeeting(meetingId: Long): Flow<MeetingSummaryEntity?>

    @Query("SELECT * FROM meeting_summaries WHERE meetingId = :meetingId LIMIT 1")
    suspend fun getSummaryForMeeting(meetingId: Long): MeetingSummaryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSummary(summary: MeetingSummaryEntity)

    @Query("DELETE FROM meeting_summaries WHERE meetingId = :meetingId")
    suspend fun deleteForMeeting(meetingId: Long)
}

