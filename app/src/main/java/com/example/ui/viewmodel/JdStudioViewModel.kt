package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.DiffReviewStatus
import com.example.data.JdRequirementEntity
import com.example.data.JobDescriptionEntity
import com.example.data.MeetingEntity
import com.example.data.RecruitTapeRepository
import com.example.data.RequirementDiffEntity
import com.example.engine.JdDocumentParser
import com.example.engine.JdReportExporter
import com.example.engine.RecruitmentIntelligenceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class JdDetailState(
    val jd: JobDescriptionEntity? = null,
    val requirements: List<JdRequirementEntity> = emptyList(),
    val diffs: List<RequirementDiffEntity> = emptyList(),
    val isAnalyzing: Boolean = false,
    val analysisStatus: String? = null,
    val errorMessage: String? = null,
    val feedbackMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class JdStudioViewModel(
    private val repository: RecruitTapeRepository,
    private val recruitmentEngine: RecruitmentIntelligenceEngine
) : ViewModel() {

    val jobDescriptions: StateFlow<List<JobDescriptionEntity>> = repository.jobDescriptions.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val meetings: StateFlow<List<MeetingEntity>> = repository.meetings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _selectedJdId = MutableStateFlow<Long?>(null)
    val selectedJdId: StateFlow<Long?> = _selectedJdId.asStateFlow()

    private val _isAnalyzing = MutableStateFlow(false)
    private val _analysisStatus = MutableStateFlow<String?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _feedbackMessage = MutableStateFlow<String?>(null)

    val detailState: StateFlow<JdDetailState> = _selectedJdId.flatMapLatest { jdId ->
        if (jdId == null) {
            combine(_errorMessage, _feedbackMessage) { err, fb ->
                JdDetailState(errorMessage = err, feedbackMessage = fb)
            }
        } else {
            combine(
                repository.observeJd(jdId),
                repository.observeJdRequirements(jdId),
                repository.observeDiffsForJd(jdId),
                combine(_isAnalyzing, _analysisStatus) { a, s -> a to s },
                combine(_errorMessage, _feedbackMessage) { e, f -> e to f }
            ) { jd, reqs, diffs, analysisPair, msgPair ->
                JdDetailState(
                    jd = jd,
                    requirements = reqs,
                    diffs = diffs,
                    isAnalyzing = analysisPair.first,
                    analysisStatus = analysisPair.second,
                    errorMessage = msgPair.first,
                    feedbackMessage = msgPair.second
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = JdDetailState()
    )

    fun selectJd(jdId: Long?) {
        _selectedJdId.value = jdId
        _errorMessage.value = null
    }

    fun clearMessages() {
        _errorMessage.value = null
        _feedbackMessage.value = null
    }

    fun importJdFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _errorMessage.value = null
            JdDocumentParser.readUri(context, uri)
                .onSuccess { parsed ->
                    val jd = JobDescriptionEntity(
                        title = parsed.title,
                        companyOrTeam = parsed.companyOrTeam,
                        rawText = parsed.rawText,
                        sourceFileName = parsed.sourceFileName
                    )
                    val newId = repository.saveJobDescription(jd, parsed.requirements)
                    _selectedJdId.value = newId
                    _feedbackMessage.value = "Imported \"${parsed.title}\" (${parsed.requirements.size} requirements parsed)."
                }
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Failed to read document."
                }
        }
    }

    fun createJdFromText(title: String, team: String, rawText: String) {
        if (rawText.isBlank()) {
            _errorMessage.value = "Paste the Job Description text before saving."
            return
        }
        viewModelScope.launch {
            val parsed = JdDocumentParser.parseRawText(
                rawText = rawText,
                explicitTitle = title,
                explicitTeam = team,
                sourceFileName = "Pasted JD"
            )
            val jd = JobDescriptionEntity(
                title = parsed.title,
                companyOrTeam = parsed.companyOrTeam,
                rawText = parsed.rawText,
                sourceFileName = parsed.sourceFileName
            )
            val newId = repository.saveJobDescription(jd, parsed.requirements)
            _selectedJdId.value = newId
            _feedbackMessage.value = "Saved \"${parsed.title}\" (${parsed.requirements.size} requirements parsed)."
        }
    }

    fun deleteJd(jdId: Long) {
        viewModelScope.launch {
            if (_selectedJdId.value == jdId) _selectedJdId.value = null
            repository.deleteJobDescription(jdId)
        }
    }

    fun runRecruitmentAnalysis(jdId: Long, meetingId: Long) {
        if (_isAnalyzing.value) return
        viewModelScope.launch {
            _isAnalyzing.value = true
            _errorMessage.value = null
            _feedbackMessage.value = null
            _analysisStatus.value = "Preparing JD & transcript…"
            try {
                recruitmentEngine.analyzeJdAgainstMeeting(jdId, meetingId) { status ->
                    _analysisStatus.value = status
                }.onSuccess { diffs ->
                    _feedbackMessage.value = "Generated ${diffs.size} evidence-backed requirement changes for review."
                }.onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Recruitment analysis failed."
                }
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                _isAnalyzing.value = false
                _analysisStatus.value = null
            }
        }
    }

    fun approveDiff(diffId: Long) {
        viewModelScope.launch {
            repository.updateDiffReviewStatus(diffId, DiffReviewStatus.APPROVED, null)
        }
    }

    fun rejectDiff(diffId: Long) {
        viewModelScope.launch {
            repository.updateDiffReviewStatus(diffId, DiffReviewStatus.REJECTED, null)
        }
    }

    fun saveEditedDiff(diffId: Long, newText: String) {
        val cleaned = newText.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            repository.updateDiffReviewStatus(diffId, DiffReviewStatus.EDITED, cleaned)
        }
    }

    fun buildExportContent(mode: ExportFormatMode): String {
        val state = detailState.value
        val jd = state.jd ?: return ""
        return when (mode) {
            ExportFormatMode.CLEAN_UPDATED_JD_MD ->
                JdReportExporter.buildUpdatedJdMarkdown(jd, state.requirements, state.diffs)
            ExportFormatMode.FULL_EVIDENCE_AUDIT_MD ->
                JdReportExporter.buildEvidenceAuditMarkdown(jd, state.requirements, state.diffs)
            ExportFormatMode.AUDIT_JSON ->
                JdReportExporter.buildAuditJson(jd, state.diffs)
        }
    }

    fun writeExportToUri(context: Context, uri: Uri, content: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: throw IllegalStateException("Unable to open destination file.")
                }
            }
            result.onSuccess {
                _feedbackMessage.value = "Exported document successfully."
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Failed to export file."
            }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return JdStudioViewModel(container.repository, container.recruitmentEngine) as T
                }
            }
    }
}

enum class ExportFormatMode(val label: String, val extension: String, val mimeType: String) {
    CLEAN_UPDATED_JD_MD("Clean Updated JD (.md)", "md", "text/markdown"),
    FULL_EVIDENCE_AUDIT_MD("Updated JD + Evidence Log (.md)", "md", "text/markdown"),
    AUDIT_JSON("Structured Diff JSON (.json)", "json", "application/json")
}
