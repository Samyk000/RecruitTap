package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object AudioArchiveFormat {
    const val M4A_AAC = "M4A_AAC"
    const val WAV_PCM = "WAV_PCM"
}

object MeetingProcessingState {
    const val RECORDED = "RECORDED"
    const val TRANSCRIBING = "TRANSCRIBING"
    const val DIARIZING = "DIARIZING"
    const val READY = "READY"
    const val ERROR = "ERROR"
}

object ModelKind {
    const val PARAKEET_ONNX = "PARAKEET_ONNX"
    const val WHISPER_GGML = "WHISPER_GGML"
    const val LLM_GGUF = "LLM_GGUF"
}

object ModelStatus {
    const val NOT_DOWNLOADED = "NOT_DOWNLOADED"
    const val DOWNLOADING = "DOWNLOADING"
    const val PAUSED = "PAUSED"
    const val VERIFYING = "VERIFYING"
    const val READY = "READY"
    const val LOADED = "LOADED"
    const val FAILED = "FAILED"
}

object DiffChangeType {
    const val ADDED = "ADDED"
    const val MODIFIED = "MODIFIED"
    const val REMOVED = "REMOVED"
    const val CLARIFIED = "CLARIFIED"
}

object DiffReviewStatus {
    const val PENDING = "PENDING"
    const val APPROVED = "APPROVED"
    const val REJECTED = "REJECTED"
    const val EDITED = "EDITED"
}

@Entity(tableName = "meetings")
data class MeetingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val durationMs: Long = 0L,
    val speechDurationMs: Long = 0L,
    val archiveFilePath: String,
    val pcm16kFilePath: String,
    val audioFormat: String = AudioArchiveFormat.M4A_AAC,
    val sampleRateHz: Int = 48000,
    val linkedJdId: Long? = null,
    val processingState: String = MeetingProcessingState.RECORDED,
    val processingMessage: String? = null,
    val errorMessage: String? = null
)

@Entity(
    tableName = "vad_segments",
    foreignKeys = [
        ForeignKey(
            entity = MeetingEntity::class,
            parentColumns = ["id"],
            childColumns = ["meetingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("meetingId")]
)
data class VadSegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val meetingId: Long,
    val startMs: Long,
    val endMs: Long,
    val avgRmsDb: Float,
    val isBookmarked: Boolean = false
)

@Entity(
    tableName = "speakers",
    foreignKeys = [
        ForeignKey(
            entity = MeetingEntity::class,
            parentColumns = ["id"],
            childColumns = ["meetingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["meetingId", "speakerKey"], unique = true)]
)
data class SpeakerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val meetingId: Long,
    val speakerKey: String,
    val displayName: String,
    val roleTag: String = "",
    val colorIndex: Int = 0
)

@Entity(
    tableName = "transcript_segments",
    foreignKeys = [
        ForeignKey(
            entity = MeetingEntity::class,
            parentColumns = ["id"],
            childColumns = ["meetingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("meetingId")]
)
data class TranscriptSegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val meetingId: Long,
    val speakerKey: String,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val confidence: Float = 0.9f
)

@Entity(tableName = "job_descriptions")
data class JobDescriptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val companyOrTeam: String = "",
    val rawText: String,
    val sourceFileName: String = "Pasted JD",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "jd_requirements",
    foreignKeys = [
        ForeignKey(
            entity = JobDescriptionEntity::class,
            parentColumns = ["id"],
            childColumns = ["jdId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("jdId")]
)
data class JdRequirementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val jdId: Long,
    val section: String,
    val text: String,
    val priority: String = "Must-Have",
    val orderIndex: Int = 0
)

@Entity(
    tableName = "requirement_diffs",
    foreignKeys = [
        ForeignKey(
            entity = JobDescriptionEntity::class,
            parentColumns = ["id"],
            childColumns = ["jdId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = MeetingEntity::class,
            parentColumns = ["id"],
            childColumns = ["meetingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("jdId"), Index("meetingId")]
)
data class RequirementDiffEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val jdId: Long,
    val meetingId: Long,
    val changeType: String,
    val section: String,
    val originalText: String = "",
    val proposedText: String,
    val priority: String = "Must-Have",
    val evidenceQuote: String = "",
    val evidenceSpeaker: String = "",
    val evidenceTimestampMs: Long = 0L,
    val status: String = DiffReviewStatus.PENDING,
    val editedText: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "local_models")
data class LocalModelEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val name: String,
    val family: String,
    val quantization: String,
    val sizeBytes: Long,
    val expectedSha256: String = "",
    val downloadUrl: String,
    val localFilePath: String? = null,
    val status: String = ModelStatus.NOT_DOWNLOADED,
    val downloadedBytes: Long = 0L,
    val minRamGb: Int = 4,
    val description: String = "",
    val isRecommended: Boolean = false,
    val checksumVerified: Boolean = false,
    val errorMessage: String? = null
)

@Entity(tableName = "summary_templates")
data class SummaryTemplateEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val markdownSections: String,
    val isBuiltIn: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "meeting_summaries",
    foreignKeys = [
        ForeignKey(
            entity = MeetingEntity::class,
            parentColumns = ["id"],
            childColumns = ["meetingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["meetingId"], unique = true)]
)
data class MeetingSummaryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val meetingId: Long,
    val templateId: String,
    val templateTitle: String,
    val markdownContent: String,
    val modelUsed: String,
    val updatedAt: Long = System.currentTimeMillis()
)

