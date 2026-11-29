package com.example.audio

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.RecruitTapeApp
import com.example.data.AudioArchiveFormat
import com.example.data.MeetingEntity
import com.example.data.MeetingProcessingState
import com.example.data.VadSegmentEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "RecordingFgService"

class RecordingForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var captureJob: Job? = null
    private val isPaused = AtomicBoolean(false)
    private val isStopping = AtomicBoolean(false)
    private var wakeLock: PowerManager.WakeLock? = null
    private var activeVad: EnergyZcrVad? = null
    private var currentElapsedMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                if (captureJob?.isActive == true) return START_STICKY
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
                val linkedJdId = intent.getLongExtra(EXTRA_LINKED_JD_ID, -1L).takeIf { it > 0 }
                val archiveFormat = intent.getStringExtra(EXTRA_ARCHIVE_FORMAT) ?: AudioArchiveFormat.M4A_AAC
                val vadThresholdDb = intent.getFloatExtra(EXTRA_VAD_THRESHOLD_DB, -35f)
                startRecordingSession(title, linkedJdId, archiveFormat, vadThresholdDb)
            }
            ACTION_PAUSE -> {
                isPaused.set(true)
                RecordingStateHolder.update { it.copy(phase = RecordingPhase.PAUSED, isSpeechDetected = false) }
                updateNotification(paused = true, elapsedMs = currentElapsedMs)
            }
            ACTION_RESUME -> {
                isPaused.set(false)
                RecordingStateHolder.update { it.copy(phase = RecordingPhase.RECORDING) }
                updateNotification(paused = false, elapsedMs = currentElapsedMs)
            }
            ACTION_BOOKMARK -> {
                activeVad?.markBookmark(currentElapsedMs)
                RecordingStateHolder.update { it.copy(bookmarkCount = it.bookmarkCount + 1) }
            }
            ACTION_STOP -> {
                isStopping.set(true)
            }
        }
        return START_STICKY
    }

    private fun startRecordingSession(
        requestedTitle: String,
        linkedJdId: Long?,
        archiveFormat: String,
        vadThresholdDb: Float
    ) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            RecordingStateHolder.update {
                it.copy(
                    phase = RecordingPhase.IDLE,
                    errorMessage = "Microphone permission is required to record."
                )
            }
            stopSelf()
            return
        }

        val notification = buildNotification(paused = false, elapsedMs = 0L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        acquireWakeLock()
        isPaused.set(false)
        isStopping.set(false)
        currentElapsedMs = 0L

        val timestampLabel = SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()).format(Date())
        val meetingTitle = requestedTitle.trim().ifEmpty { "Meeting — $timestampLabel" }

        captureJob = serviceScope.launch {
            runCaptureLoop(
                meetingTitle = meetingTitle,
                linkedJdId = linkedJdId,
                archiveFormat = archiveFormat,
                vadThresholdDb = vadThresholdDb
            )
        }
    }

    private suspend fun runCaptureLoop(
        meetingTitle: String,
        linkedJdId: Long?,
        archiveFormat: String,
        vadThresholdDb: Float
    ) {
        val setup = createOptimalAudioRecord()
        if (setup == null) {
            RecordingStateHolder.update {
                it.copy(
                    phase = RecordingPhase.IDLE,
                    errorMessage = "Unable to initialize AudioRecord hardware on this device."
                )
            }
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val (audioRecord, sampleRateHz, sourceLabel, minBufferBytes) = setup
        val recordingsDir = File(filesDir, "recordings").apply { mkdirs() }
        val stamp = System.currentTimeMillis()
        val pcm16kFile = File(recordingsDir, "meeting_${stamp}_16k.wav")

        var effectiveFormat = archiveFormat
        val archiveFile = if (effectiveFormat == AudioArchiveFormat.M4A_AAC) {
            File(recordingsDir, "meeting_${stamp}.m4a")
        } else {
            File(recordingsDir, "meeting_${stamp}_archival.wav")
        }

        val vad = EnergyZcrVad(baseThresholdDb = vadThresholdDb)
        activeVad = vad

        val pcm16kWriter = WavFileWriter(pcm16kFile, sampleRateHz = 16000, channels = 1)
        var wavArchivalWriter: WavFileWriter? = null
        var m4aEncoder: M4aAacEncoder? = null

        if (effectiveFormat == AudioArchiveFormat.M4A_AAC) {
            m4aEncoder = runCatching {
                M4aAacEncoder(archiveFile, sampleRateHz = sampleRateHz, channels = 1)
            }.onFailure { err ->
                Log.w(TAG, "AAC encoder unavailable, falling back to lossless WAV archival", err)
                effectiveFormat = AudioArchiveFormat.WAV_PCM
            }.getOrNull()
        }
        val finalArchiveFile = if (effectiveFormat == AudioArchiveFormat.WAV_PCM && m4aEncoder == null) {
            val fallbackWav = File(recordingsDir, "meeting_${stamp}_archival.wav")
            wavArchivalWriter = WavFileWriter(fallbackWav, sampleRateHz = sampleRateHz, channels = 1)
            fallbackWav
        } else {
            archiveFile
        }

        val waveform = ArrayDeque<Float>(56).apply { repeat(56) { addLast(0.06f) } }
        RecordingStateHolder.update {
            RecordingTelemetry(
                phase = RecordingPhase.RECORDING,
                title = meetingTitle,
                sampleRateHz = sampleRateHz,
                aecBypassed = true,
                audioSourceLabel = sourceLabel,
                audioFormat = effectiveFormat,
                linkedJdId = linkedJdId,
                waveformBars = waveform.toList()
            )
        }

        val readChunkSamples = (sampleRateHz / 20).coerceAtLeast(minBufferBytes / 2) // ~50ms frame
        val buffer = ShortArray(readChunkSamples)
        var recordedSamples = 0L
        var speechAccumMs = 0L
        var lastNotifUpdateMs = 0L

        try {
            audioRecord.startRecording()
            while (serviceScope.isActive && !isStopping.get()) {
                val readCount = audioRecord.read(buffer, 0, buffer.size)
                if (readCount <= 0) continue

                if (isPaused.get()) continue

                // Write intact original audio (never strip silence)
                m4aEncoder?.writeSamples(buffer, readCount)
                wavArchivalWriter?.writeSamples(buffer, readCount)

                // Resample and write 16 kHz mono WAV track for Whisper.cpp
                val resampled = PcmResampler.downsampleTo16k(buffer, readCount, sampleRateHz)
                pcm16kWriter.writeSamples(resampled, resampled.size)

                val frameDurationMs = (readCount * 1000L) / sampleRateHz
                recordedSamples += readCount
                val elapsedMs = (recordedSamples * 1000L) / sampleRateHz
                currentElapsedMs = elapsedMs

                val analysis = vad.processFrame(buffer, readCount, elapsedMs)
                if (analysis.isSpeech) {
                    speechAccumMs += frameDurationMs
                }

                // Detect clipping (>96% full scale)
                var maxAbs = 0
                for (i in 0 until readCount step 4) {
                    val a = kotlin.math.abs(buffer[i].toInt())
                    if (a > maxAbs) maxAbs = a
                }
                val clipping = maxAbs >= 31_400

                if (waveform.size >= 56) waveform.removeFirst()
                waveform.addLast(analysis.normalizedLevel)

                RecordingStateHolder.update { state ->
                    state.copy(
                        elapsedMs = elapsedMs,
                        speechMs = speechAccumMs,
                        currentRmsDb = analysis.rmsDb,
                        peakRmsDb = maxOf(state.peakRmsDb, analysis.rmsDb),
                        isSpeechDetected = analysis.isSpeech,
                        isClipping = clipping,
                        waveformBars = waveform.toList(),
                        vadSegmentCount = analysis.segmentCount
                    )
                }

                if (elapsedMs - lastNotifUpdateMs >= 1000L) {
                    lastNotifUpdateMs = elapsedMs
                    updateNotification(paused = false, elapsedMs = elapsedMs)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Audio capture error", e)
            RecordingStateHolder.update {
                it.copy(errorMessage = "Recording interrupted: ${e.localizedMessage ?: "Audio I/O error"}")
            }
        } finally {
            RecordingStateHolder.update { it.copy(phase = RecordingPhase.SAVING) }
            runCatching { audioRecord.stop() }
            runCatching { audioRecord.release() }
            runCatching { m4aEncoder?.close() }
            runCatching { wavArchivalWriter?.close() }
            runCatching { pcm16kWriter.close() }
            activeVad = null

            val totalMs = (recordedSamples * 1000L) / sampleRateHz
            val vadWindows = vad.finalizeSegments(totalMs)
            val savedId = if (totalMs >= 500L) {
                val repo = (application as RecruitTapeApp).container.repository
                val meeting = MeetingEntity(
                    title = meetingTitle,
                    createdAt = stamp,
                    durationMs = totalMs,
                    speechDurationMs = vadWindows.sumOf { (it.endMs - it.startMs).coerceAtLeast(0L) },
                    archiveFilePath = finalArchiveFile.absolutePath,
                    pcm16kFilePath = pcm16kFile.absolutePath,
                    audioFormat = effectiveFormat,
                    sampleRateHz = sampleRateHz,
                    linkedJdId = linkedJdId,
                    processingState = MeetingProcessingState.RECORDED,
                    processingMessage = "${vadWindows.size} speech segments indexed"
                )
                val entities = vadWindows.map {
                    VadSegmentEntity(
                        meetingId = 0L,
                        startMs = it.startMs,
                        endMs = it.endMs,
                        avgRmsDb = it.avgRmsDb,
                        isBookmarked = it.isBookmarked
                    )
                }
                repo.saveCompletedRecording(meeting, entities)
            } else {
                runCatching { finalArchiveFile.delete() }
                runCatching { pcm16kFile.delete() }
                null
            }

            RecordingStateHolder.update {
                RecordingTelemetry(
                    phase = RecordingPhase.IDLE,
                    lastSavedMeetingId = savedId,
                    lastSavedMeetingTitle = if (savedId != null) meetingTitle else "",
                    lastSavedDurationMs = if (savedId != null) totalMs else 0L,
                    audioFormat = effectiveFormat,
                    linkedJdId = linkedJdId
                )
            }
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private data class AudioRecordSetup(
        val record: AudioRecord,
        val sampleRateHz: Int,
        val sourceLabel: String,
        val bufferSizeBytes: Int
    )

    /**
     * Intentionally prefers UNPROCESSED / MIC and NEVER attaches AcousticEchoCanceler
     * so remote hiring manager voices played over laptop speakers are captured intact.
     */
    private fun createOptimalAudioRecord(): AudioRecordSetup? {
        val sources = listOf(
            MediaRecorder.AudioSource.UNPROCESSED to "UNPROCESSED (AEC Off)",
            MediaRecorder.AudioSource.MIC to "RAW MIC (AEC Off)"
        )
        val rates = listOf(48000, 44100, 16000)

        for ((source, label) in sources) {
            for (rate in rates) {
                val minBuf = AudioRecord.getMinBufferSize(
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuf <= 0) continue
                val bufferSize = (minBuf * 4).coerceAtLeast(rate * 2 / 4)
                try {
                    val ar = AudioRecord(
                        source,
                        rate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufferSize
                    )
                    if (ar.state == AudioRecord.STATE_INITIALIZED) {
                        return AudioRecordSetup(ar, rate, label, bufferSize)
                    } else {
                        ar.release()
                    }
                } catch (_: SecurityException) {
                    return null
                } catch (_: Exception) {
                    // Try next fallback configuration
                }
            }
        }
        return null
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RecruitTape::CaptureWakeLock").apply {
            setReferenceCounted(false)
            acquire(3 * 60 * 60 * 1000L) // 3h safety cap
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.recording_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.recording_channel_description)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(paused: Boolean, elapsedMs: Long) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(paused, elapsedMs))
    }

    private fun buildNotification(paused: Boolean, elapsedMs: Long): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleAction = if (paused) ACTION_RESUME else ACTION_PAUSE
        val toggleLabel = if (paused) getString(R.string.action_resume) else getString(R.string.action_pause)
        val togglePi = PendingIntent.getService(
            this,
            1,
            Intent(this, RecordingForegroundService::class.java).setAction(toggleAction),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopPi = PendingIntent.getService(
            this,
            2,
            Intent(this, RecordingForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (paused) {
            getString(R.string.recording_notification_paused)
        } else {
            getString(R.string.recording_notification_title)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(title)
            .setContentText("Elapsed ${formatDurationClock(elapsedMs)} · Offline Capture · AEC Off")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPi)
            .addAction(0, toggleLabel, togglePi)
            .addAction(0, getString(R.string.action_stop), stopPi)
            .build()
    }

    override fun onDestroy() {
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "recruittape_recording_channel"
        private const val NOTIFICATION_ID = 4041

        const val ACTION_START = "com.example.action.START_RECORDING"
        const val ACTION_PAUSE = "com.example.action.PAUSE_RECORDING"
        const val ACTION_RESUME = "com.example.action.RESUME_RECORDING"
        const val ACTION_BOOKMARK = "com.example.action.BOOKMARK_RECORDING"
        const val ACTION_STOP = "com.example.action.STOP_RECORDING"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_LINKED_JD_ID = "extra_linked_jd_id"
        const val EXTRA_ARCHIVE_FORMAT = "extra_archive_format"
        const val EXTRA_VAD_THRESHOLD_DB = "extra_vad_threshold_db"

        fun startRecording(
            context: Context,
            title: String,
            linkedJdId: Long?,
            archiveFormat: String,
            vadThresholdDb: Float
        ) {
            val intent = Intent(context, RecordingForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
                if (linkedJdId != null) putExtra(EXTRA_LINKED_JD_ID, linkedJdId)
                putExtra(EXTRA_ARCHIVE_FORMAT, archiveFormat)
                putExtra(EXTRA_VAD_THRESHOLD_DB, vadThresholdDb)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, RecordingForegroundService::class.java).setAction(action)
            context.startService(intent)
        }
    }
}
