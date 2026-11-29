package com.example.audio

import com.example.data.AudioArchiveFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class RecordingPhase {
    IDLE,
    RECORDING,
    PAUSED,
    SAVING
}

data class RecordingTelemetry(
    val phase: RecordingPhase = RecordingPhase.IDLE,
    val title: String = "",
    val elapsedMs: Long = 0L,
    val speechMs: Long = 0L,
    val currentRmsDb: Float = -65f,
    val peakRmsDb: Float = -65f,
    val isSpeechDetected: Boolean = false,
    val isClipping: Boolean = false,
    val waveformBars: List<Float> = List(56) { 0.06f },
    val vadSegmentCount: Int = 0,
    val bookmarkCount: Int = 0,
    val sampleRateHz: Int = 48000,
    val aecBypassed: Boolean = true,
    val audioSourceLabel: String = "UNPROCESSED (AEC Off)",
    val audioFormat: String = AudioArchiveFormat.M4A_AAC,
    val linkedJdId: Long? = null,
    val lastSavedMeetingId: Long? = null,
    val lastSavedMeetingTitle: String = "",
    val lastSavedDurationMs: Long = 0L,
    val errorMessage: String? = null
)

object RecordingStateHolder {
    private val _telemetry = MutableStateFlow(RecordingTelemetry())
    val telemetry: StateFlow<RecordingTelemetry> = _telemetry.asStateFlow()

    fun update(transform: (RecordingTelemetry) -> RecordingTelemetry) {
        _telemetry.update(transform)
    }

    fun clearLastSaved() {
        _telemetry.update {
            it.copy(
                lastSavedMeetingId = null,
                lastSavedMeetingTitle = "",
                lastSavedDurationMs = 0L
            )
        }
    }

    fun clearError() {
        _telemetry.update { it.copy(errorMessage = null) }
    }
}
