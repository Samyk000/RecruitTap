package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.audio.AudioPlaybackController
import com.example.audio.PlaybackState
import com.example.audio.formatDurationClock
import com.example.data.MeetingEntity
import com.example.data.MeetingSummaryEntity
import com.example.data.RecruitTapeRepository
import com.example.data.SettingsRepository
import com.example.data.SpeakerEntity
import com.example.data.SummaryTemplateEntity
import com.example.data.SummaryTemplateSeeder
import com.example.data.TranscriptSegmentEntity
import com.example.data.VadSegmentEntity
import com.example.engine.MeetingProcessor
import com.example.engine.MeetingSummaryEngine
import com.example.engine.SummaryProgressUpdate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class MeetingDetailState(
    val meeting: MeetingEntity? = null,
    val vadSegments: List<VadSegmentEntity> = emptyList(),
    val speakers: List<SpeakerEntity> = emptyList(),
    val transcript: List<TranscriptSegmentEntity> = emptyList(),
    val summary: MeetingSummaryEntity? = null,
    val isProcessing: Boolean = false,
    val liveStatusMessage: String? = null,
    val isSummarizing: Boolean = false,
    val summaryStatusMessage: String? = null,
    val summaryProgress: Float = 0f,
    val summaryEtaSeconds: Int? = null,
    val streamingSummaryMarkdown: String = "",
    val summaryNotice: String? = null,
    val summaryError: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class MeetingsViewModel(
    private val repository: RecruitTapeRepository,
    private val settingsRepository: SettingsRepository,
    private val meetingProcessor: MeetingProcessor,
    private val meetingSummaryEngine: MeetingSummaryEngine
) : ViewModel() {

    private val playbackController = AudioPlaybackController(viewModelScope)
    val playbackState: StateFlow<PlaybackState> = playbackController.state

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedMeetingId = MutableStateFlow<Long?>(null)
    val selectedMeetingId: StateFlow<Long?> = _selectedMeetingId.asStateFlow()

    private val _processingMeetingId = MutableStateFlow<Long?>(null)
    private val _liveStatusMessage = MutableStateFlow<String?>(null)
    private var processingJob: Job? = null

    private val _summarizingMeetingId = MutableStateFlow<Long?>(null)
    private val _summaryProgressUpdate = MutableStateFlow<SummaryProgressUpdate?>(null)
    private val _summaryNotice = MutableStateFlow<String?>(null)
    private val _summaryError = MutableStateFlow<String?>(null)
    private var summarizingJob: Job? = null
    private var noticeDismissJob: Job? = null

    val meetings: StateFlow<List<MeetingEntity>> = combine(
        repository.meetings,
        _searchQuery
    ) { all, query ->
        val q = query.trim().lowercase()
        if (q.isEmpty()) all else all.filter { it.title.lowercase().contains(q) }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val summarizedMeetingIds: StateFlow<Set<Long>> = repository.allSummaries
        .map { list -> list.map { it.meetingId }.toSet() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptySet()
        )

    val summaryTemplates: StateFlow<List<SummaryTemplateEntity>> = repository.summaryTemplates
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SummaryTemplateSeeder.builtInTemplates()
        )

    val defaultTemplateId: StateFlow<String> = settingsRepository.settingsFlow
        .map { it.defaultSummaryTemplateId }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SummaryTemplateSeeder.DEFAULT_TEMPLATE_ID
        )

    private val processingStateFlow = combine(_processingMeetingId, _liveStatusMessage) { pId, msg ->
        pId to msg
    }

    private data class SummaryUiOverlay(
        val meetingId: Long?,
        val progress: SummaryProgressUpdate?,
        val notice: String?,
        val error: String?
    )

    private val summaryProgressFlow = combine(
        _summarizingMeetingId,
        _summaryProgressUpdate,
        _summaryNotice,
        _summaryError
    ) { sId, update, notice, err ->
        SummaryUiOverlay(sId, update, notice, err)
    }

    val detailState: StateFlow<MeetingDetailState> = _selectedMeetingId.flatMapLatest { id ->
        if (id == null) {
            flowOf(MeetingDetailState())
        } else {
            val coreFlow = combine(
                repository.observeMeeting(id),
                repository.observeVadSegments(id),
                repository.observeSpeakers(id),
                repository.observeTranscript(id),
                repository.observeSummaryForMeeting(id)
            ) { meeting, vad, speakers, transcript, summary ->
                MeetingDetailState(
                    meeting = meeting,
                    vadSegments = vad,
                    speakers = speakers,
                    transcript = transcript,
                    summary = summary
                )
            }
            combine(coreFlow, processingStateFlow, summaryProgressFlow) { base, procPair, sumOverlay ->
                val isProc = procPair.first == id
                val isSum = sumOverlay.meetingId == id
                val update = if (isSum) sumOverlay.progress else null
                base.copy(
                    isProcessing = isProc,
                    liveStatusMessage = if (isProc) procPair.second else base.meeting?.processingMessage,
                    isSummarizing = isSum,
                    summaryStatusMessage = update?.phaseLabel,
                    summaryProgress = update?.progress ?: 0f,
                    summaryEtaSeconds = update?.estimatedRemainingSec,
                    streamingSummaryMarkdown = update?.partialMarkdown.orEmpty(),
                    summaryNotice = sumOverlay.notice,
                    summaryError = sumOverlay.error
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MeetingDetailState()
    )

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectMeeting(meetingId: Long?) {
        if (_selectedMeetingId.value != meetingId) {
            playbackController.release()
            _summaryError.value = null
            _selectedMeetingId.value = meetingId
        }
    }

    fun loadAudioForMeeting(meeting: MeetingEntity) {
        playbackController.loadFile(meeting.archiveFilePath)
    }

    fun togglePlayPause() = playbackController.togglePlayPause()
    fun seekTo(ms: Long, autoPlay: Boolean = false) = playbackController.seekTo(ms, autoPlay)
    fun cyclePlaybackSpeed() = playbackController.cycleSpeed()

    fun processMeeting(meetingId: Long) {
        if (_processingMeetingId.value != null) return
        _processingMeetingId.value = meetingId
        _liveStatusMessage.value = "Preparing transcription…"
        processingJob = viewModelScope.launch {
            try {
                meetingProcessor.processMeeting(meetingId) { status ->
                    _liveStatusMessage.value = status
                }
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                _processingMeetingId.value = null
                _liveStatusMessage.value = null
            }
        }
    }

    fun cancelProcessing() {
        processingJob?.cancel()
        processingJob = null
    }

    fun generateSummary(meetingId: Long, templateId: String?) {
        if (_summarizingMeetingId.value != null) return
        _summaryError.value = null
        _summaryNotice.value = null
        noticeDismissJob?.cancel()
        _summarizingMeetingId.value = meetingId
        _summaryProgressUpdate.value = SummaryProgressUpdate(
            progress = 0.04f,
            phaseLabel = "Preparing transcript…",
            estimatedRemainingSec = null
        )
        summarizingJob = viewModelScope.launch {
            try {
                meetingSummaryEngine.generateSummary(meetingId, templateId) { update ->
                    if (_summarizingMeetingId.value == meetingId) {
                        _summaryProgressUpdate.value = update
                    }
                }.onFailure { err ->
                    if (err !is CancellationException) {
                        _summaryError.value = err.localizedMessage ?: "Failed to generate summary."
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                if (_summarizingMeetingId.value == meetingId) {
                    _summarizingMeetingId.value = null
                    _summaryProgressUpdate.value = null
                }
            }
        }
    }

    fun cancelSummarization() {
        val wasRunning = _summarizingMeetingId.value != null || summarizingJob?.isActive == true
        meetingSummaryEngine.cancelActiveGeneration()
        summarizingJob?.cancel()
        summarizingJob = null
        _summarizingMeetingId.value = null
        _summaryProgressUpdate.value = null
        _summaryError.value = null
        if (wasRunning) {
            showMinimalSummaryNotice("Generation canceled")
        }
    }

    private fun showMinimalSummaryNotice(message: String) {
        noticeDismissJob?.cancel()
        _summaryNotice.value = message
        noticeDismissJob = viewModelScope.launch {
            delay(2_200L)
            if (_summaryNotice.value == message) {
                _summaryNotice.value = null
            }
        }
    }

    fun clearSummaryError() {
        _summaryError.value = null
    }

    fun selectDefaultTemplate(templateId: String) {
        viewModelScope.launch { settingsRepository.setDefaultSummaryTemplateId(templateId) }
    }

    fun saveCustomTemplate(
        existingId: String?,
        title: String,
        description: String,
        markdownSections: String,
        onSaved: (String) -> Unit = {}
    ) {
        val cleanTitle = title.trim()
        val cleanSections = markdownSections.trim()
        if (cleanTitle.isEmpty() || cleanSections.isEmpty()) return
        val targetId = existingId?.takeIf { it.isNotBlank() }
            ?: "tpl_custom_${UUID.randomUUID().toString().take(8)}"
        viewModelScope.launch {
            repository.saveCustomTemplate(
                SummaryTemplateEntity(
                    id = targetId,
                    title = cleanTitle,
                    description = description.trim().ifEmpty { "Custom meeting summary template." },
                    markdownSections = cleanSections,
                    isBuiltIn = false,
                    updatedAt = System.currentTimeMillis()
                )
            )
            settingsRepository.setDefaultSummaryTemplateId(targetId)
            onSaved(targetId)
        }
    }

    fun duplicateTemplate(source: SummaryTemplateEntity, onDuplicated: (SummaryTemplateEntity) -> Unit = {}) {
        val copy = SummaryTemplateEntity(
            id = "tpl_custom_${UUID.randomUUID().toString().take(8)}",
            title = "${source.title} (Custom)",
            description = source.description,
            markdownSections = source.markdownSections,
            isBuiltIn = false,
            updatedAt = System.currentTimeMillis()
        )
        viewModelScope.launch {
            repository.saveCustomTemplate(copy)
            settingsRepository.setDefaultSummaryTemplateId(copy.id)
            onDuplicated(copy)
        }
    }

    fun deleteCustomTemplate(templateId: String) {
        viewModelScope.launch {
            repository.deleteCustomTemplate(templateId)
            if (defaultTemplateId.value == templateId) {
                settingsRepository.setDefaultSummaryTemplateId(SummaryTemplateSeeder.DEFAULT_TEMPLATE_ID)
            }
        }
    }

    fun renameMeeting(meetingId: Long, title: String) {
        viewModelScope.launch { repository.renameMeeting(meetingId, title) }
    }

    fun renameSpeaker(meetingId: Long, speakerKey: String, displayName: String, roleTag: String) {
        viewModelScope.launch {
            repository.renameSpeaker(meetingId, speakerKey, displayName, roleTag)
        }
    }

    fun reassignSegmentSpeaker(segmentId: Long, newSpeakerKey: String) {
        viewModelScope.launch {
            repository.reassignSegmentSpeaker(segmentId, newSpeakerKey)
        }
    }

    fun updateSegmentText(segmentId: Long, text: String) {
        viewModelScope.launch {
            repository.updateTranscriptSegmentText(segmentId, text)
        }
    }

    fun deleteMeeting(meetingId: Long) {
        viewModelScope.launch {
            if (_selectedMeetingId.value == meetingId) {
                playbackController.release()
                _selectedMeetingId.value = null
            }
            repository.deleteMeetingWithFiles(meetingId)
        }
    }

    fun buildExportMarkdown(detail: MeetingDetailState): String {
        val meeting = detail.meeting ?: return ""
        val dateStr = SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault())
            .format(Date(meeting.createdAt))
        val speakerMap = detail.speakers.associateBy { it.speakerKey }

        return buildString {
            appendLine("# ${meeting.title}")
            appendLine("_Recorded $dateStr · Duration ${formatDurationClock(meeting.durationMs)}_")
            appendLine()
            detail.summary?.let { sum ->
                appendLine("_Template: ${sum.templateTitle} · Model: ${sum.modelUsed}_")
                appendLine()
                appendLine(sum.markdownContent.trim())
                appendLine()
            }
            if (detail.transcript.isNotEmpty()) {
                appendLine("---")
                appendLine()
                appendLine("## Full Transcript")
                appendLine()
                detail.transcript.forEach { seg ->
                    val spk = speakerMap[seg.speakerKey]?.displayName ?: seg.speakerKey
                    appendLine("- **[${formatDurationClock(seg.startMs)}] $spk:** ${seg.text}")
                }
            }
        }.trim()
    }

    override fun onCleared() {
        playbackController.release()
        super.onCleared()
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MeetingsViewModel(
                        container.repository,
                        container.settingsRepository,
                        container.meetingProcessor,
                        container.meetingSummaryEngine
                    ) as T
                }
            }
    }
}
