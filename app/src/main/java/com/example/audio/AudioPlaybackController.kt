package com.example.audio

import android.media.MediaPlayer
import android.media.PlaybackParams
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "AudioPlaybackCtrl"

data class PlaybackState(
    val loadedFilePath: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val error: String? = null
)

class AudioPlaybackController(
    private val scope: CoroutineScope
) {
    private var player: MediaPlayer? = null
    private var pollJob: Job? = null

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    fun loadFile(filePath: String) {
        if (_state.value.loadedFilePath == filePath && player != null) return
        release()
        val file = File(filePath)
        if (!file.exists()) {
            _state.value = PlaybackState(error = "Audio file not found on device.")
            return
        }
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    _state.update { it.copy(isPlaying = false, positionMs = it.durationMs) }
                }
            }
            player = mp
            _state.value = PlaybackState(
                loadedFilePath = filePath,
                isPlaying = false,
                positionMs = 0L,
                durationMs = mp.duration.toLong().coerceAtLeast(0L),
                playbackSpeed = 1.0f
            )
        }.onFailure { e ->
            Log.e(TAG, "Failed to load audio file", e)
            _state.value = PlaybackState(error = "Unable to open audio: ${e.localizedMessage}")
        }
    }

    fun togglePlayPause() {
        val mp = player ?: return
        if (mp.isPlaying) {
            mp.pause()
            _state.update { it.copy(isPlaying = false, positionMs = mp.currentPosition.toLong()) }
            pollJob?.cancel()
        } else {
            mp.start()
            _state.update { it.copy(isPlaying = true) }
            startPolling()
        }
    }

    fun seekTo(positionMs: Long, autoPlay: Boolean = false) {
        val mp = player ?: return
        val clamped = positionMs.coerceIn(0L, mp.duration.toLong().coerceAtLeast(0L))
        mp.seekTo(clamped.toInt())
        if (autoPlay && !mp.isPlaying) {
            mp.start()
            startPolling()
        }
        _state.update {
            it.copy(
                positionMs = clamped,
                isPlaying = mp.isPlaying
            )
        }
    }

    fun cycleSpeed() {
        val mp = player ?: return
        val speeds = listOf(1.0f, 1.25f, 1.5f, 2.0f)
        val next = speeds[(speeds.indexOf(_state.value.playbackSpeed) + 1) % speeds.size]
        runCatching {
            val wasPlaying = mp.isPlaying
            mp.playbackParams = PlaybackParams().setSpeed(next)
            if (!wasPlaying) mp.pause()
            _state.update { it.copy(playbackSpeed = next) }
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                val mp = player ?: break
                if (mp.isPlaying) {
                    _state.update { it.copy(positionMs = mp.currentPosition.toLong()) }
                } else {
                    break
                }
                delay(100L)
            }
        }
    }

    fun release() {
        pollJob?.cancel()
        pollJob = null
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        _state.value = PlaybackState()
    }
}
