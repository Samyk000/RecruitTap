package com.example.ui.viewmodel

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.audio.RecordingForegroundService
import com.example.audio.RecordingPhase
import com.example.audio.RecordingStateHolder
import com.example.audio.RecordingTelemetry
import com.example.data.AppSettings
import com.example.data.AudioCaptureMode
import com.example.data.RecruitTapeRepository
import com.example.data.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RecorderViewModel(
    private val repository: RecruitTapeRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val telemetry: StateFlow<RecordingTelemetry> = RecordingStateHolder.telemetry

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppSettings()
    )

    fun setCaptureMode(mode: AudioCaptureMode) {
        viewModelScope.launch { settingsRepository.setCaptureMode(mode) }
    }

    fun setLiveTranscriptEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setLiveTranscriptEnabled(enabled) }
        val phase = telemetry.value.phase
        if (phase == RecordingPhase.RECORDING || phase == RecordingPhase.PAUSED) {
            RecordingForegroundService.setLiveTranscriptEnabled(context, enabled)
        }
    }

    fun dismissConsentChecklist() {
        viewModelScope.launch { settingsRepository.setShowConsentChecklist(false) }
    }

    fun restoreConsentChecklist() {
        viewModelScope.launch { settingsRepository.setShowConsentChecklist(true) }
    }

    fun startRecording(
        context: Context,
        projectionResultCode: Int = Activity.RESULT_CANCELED,
        projectionData: Intent? = null
    ) {
        val currentSettings = settings.value
        RecordingForegroundService.startRecording(
            context = context,
            title = "",
            linkedJdId = null,
            archiveFormat = currentSettings.archiveFormat,
            vadThresholdDb = currentSettings.vadThresholdDb,
            captureMode = currentSettings.captureMode,
            liveTranscriptEnabled = currentSettings.liveTranscriptEnabled,
            projectionResultCode = projectionResultCode,
            projectionData = projectionData
        )
    }

    fun pauseRecording(context: Context) {
        RecordingForegroundService.sendAction(context, RecordingForegroundService.ACTION_PAUSE)
    }

    fun resumeRecording(context: Context) {
        RecordingForegroundService.sendAction(context, RecordingForegroundService.ACTION_RESUME)
    }

    fun bookmarkMoment(context: Context) {
        RecordingForegroundService.sendAction(context, RecordingForegroundService.ACTION_BOOKMARK)
    }

    fun cancelRecording(context: Context) {
        RecordingForegroundService.sendAction(context, RecordingForegroundService.ACTION_CANCEL)
    }

    fun stopRecording(context: Context) {
        RecordingForegroundService.sendAction(context, RecordingForegroundService.ACTION_STOP)
    }

    fun updateSavedMeetingTitle(meetingId: Long, newTitle: String) {
        val cleaned = newTitle.trim()
        if (cleaned.isNotEmpty()) {
            viewModelScope.launch {
                repository.renameMeeting(meetingId, cleaned)
            }
        }
    }

    fun clearSavedPrompt() {
        RecordingStateHolder.clearLastSaved()
    }

    fun clearCaptureNotice() {
        RecordingStateHolder.clearCaptureNotice()
    }

    fun clearError() {
        RecordingStateHolder.clearError()
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return RecorderViewModel(container.repository, container.settingsRepository) as T
                }
            }
    }
}
