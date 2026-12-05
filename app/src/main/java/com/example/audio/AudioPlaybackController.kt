package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.util.Log
import androidx.compose.runtime.Immutable
import com.example.domain.AudioPlaybackGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "AudioPlaybackCtrl"

@Immutable
data class PlaybackState(
    val loadedFilePath: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val error: String? = null
)

class AudioPlaybackController(
    private val context: Context,
    private val scope: CoroutineScope
) : AudioPlaybackGateway {
    private var player: MediaPlayer? = null
    private var pollJob: Job? = null
    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null

    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> pauseInternal()
        }
    }

    init {
        // Automatically pause meeting playback the instant a new recording starts
        scope.launch {
            RecordingStateHolder.telemetry
                .map { it.phase }
                .distinctUntilChanged()
                .collectLatest { phase ->
                    if (phase == RecordingPhase.RECORDING) {
                        pauseInternal()
                    }
                }
        }
    }

    override fun loadFile(filePath: String) {
        if (_state.value.loadedFilePath == filePath && player != null) return
        release()
        val file = File(filePath)
        if (!file.exists()) {
            _state.value = PlaybackState(error = "Audio file not found on device.")
            return
        }
        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    abandonAudioFocus()
                    pollJob?.cancel()
                    _state.update { it.copy(isPlaying = false, positionMs = it.durationMs) }
                }
                setOnErrorListener { _, what, extra ->
                    Log.w(TAG, "MediaPlayer error what=$what extra=$extra")
                    abandonAudioFocus()
                    pollJob?.cancel()
                    _state.update { it.copy(isPlaying = false, error = "Audio playback error.") }
                    true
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

    override fun togglePlayPause() {
        val mp = player ?: return
        if (mp.isPlaying) {
            pauseInternal()
        } else {
            requestAudioFocus()
            mp.start()
            _state.update { it.copy(isPlaying = true) }
            startPolling()
        }
    }

    override fun seekTo(positionMs: Long, autoPlay: Boolean) {
        val mp = player ?: return
        val clamped = positionMs.coerceIn(0L, mp.duration.toLong().coerceAtLeast(0L))
        mp.seekTo(clamped.toInt())
        if (autoPlay && !mp.isPlaying) {
            requestAudioFocus()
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

    override fun cycleSpeed() {
        val mp = player ?: return
        val speeds = listOf(1.0f, 1.25f, 1.5f, 2.0f)
        val next = speeds[(speeds.indexOf(_state.value.playbackSpeed) + 1) % speeds.size]
        runCatching {
            val wasPlaying = mp.isPlaying
            mp.playbackParams = PlaybackParams().setSpeed(next)
            if (!wasPlaying) mp.pause()
            _state.update { it.copy(playbackSpeed = next) }
        }.onFailure { err ->
            Log.w(TAG, "Failed to update playback speed to ${next}x", err)
        }
    }

    private fun pauseInternal() {
        val mp = player ?: return
        runCatching {
            if (mp.isPlaying) {
                mp.pause()
                _state.update { it.copy(isPlaying = false, positionMs = mp.currentPosition.toLong()) }
            }
        }
        pollJob?.cancel()
        abandonAudioFocus()
    }

    private fun requestAudioFocus() {
        runCatching {
            val am = audioManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(focusChangeListener)
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    focusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
            }
        }
    }

    private fun abandonAudioFocus() {
        runCatching {
            val am = audioManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(focusChangeListener)
            }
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
                delay(120L)
            }
        }
    }

    override fun release() {
        pollJob?.cancel()
        pollJob = null
        abandonAudioFocus()
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        _state.value = PlaybackState()
    }
}
