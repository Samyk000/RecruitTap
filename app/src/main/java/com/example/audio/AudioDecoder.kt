package com.example.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val TAG = "AudioDecoder"

/**
 * Decodes an archived `.wav` or `.m4a` audio file into a 16 kHz mono PCM16 WAV file
 * so Re-Transcribe works seamlessly even after redundant `_16k.wav` caches are pruned.
 */
object AudioDecoder {

    fun decodeTo16kMonoWav(sourceFile: File, targetWavFile: File): Boolean {
        if (!sourceFile.exists() || sourceFile.length() <= 44L) return false
        return if (isRiffWave(sourceFile)) {
            decodeWavTo16kMonoWav(sourceFile, targetWavFile)
        } else {
            decodeCompressedTo16kMonoWav(sourceFile, targetWavFile)
        }
    }

    private fun isRiffWave(file: File): Boolean = runCatching {
        val header = ByteArray(12)
        FileInputStream(file).use { fis ->
            if (fis.read(header) < 12) return false
        }
        String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(header, 8, 4, Charsets.US_ASCII) == "WAVE"
    }.getOrDefault(false)

    private fun decodeWavTo16kMonoWav(sourceFile: File, targetWavFile: File): Boolean {
        return runCatching {
            FileInputStream(sourceFile).use { fis ->
                val header = ByteArray(44)
                if (fis.read(header) < 44) return false
                val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
                val channels = bb.getShort(22).toInt().coerceIn(1, 2)
                val sampleRateHz = bb.getInt(24).coerceAtLeast(8000)

                WavFileWriter(targetWavFile, sampleRateHz = 16000, channels = 1).use { writer ->
                    val chunkBytes = ByteArray(32 * 1024)
                    while (true) {
                        val read = fis.read(chunkBytes)
                        if (read <= 0) break
                        val usableBytes = read - (read % (2 * channels))
                        if (usableBytes <= 0) continue
                        val mono = bytesToMonoShorts(chunkBytes, usableBytes, channels)
                        val resampled = PcmResampler.downsampleTo16k(mono, mono.size, sampleRateHz)
                        writer.writeSamples(resampled, resampled.size)
                    }
                }
            }
            targetWavFile.exists() && targetWavFile.length() > 44L
        }.onFailure { err ->
            Log.e(TAG, "Failed to resample WAV archive to 16kHz", err)
            runCatching { targetWavFile.delete() }
        }.getOrDefault(false)
    }

    private fun decodeCompressedTo16kMonoWav(sourceFile: File, targetWavFile: File): Boolean {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(sourceFile.absolutePath)
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || trackFormat == null) return false

            extractor.selectTrack(audioTrackIndex)
            val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: return false
            var sampleRateHz = trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channelCount = trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(trackFormat, null, null, 0)
                start()
            }

            WavFileWriter(targetWavFile, sampleRateHz = 16000, channels = 1).use { writer ->
                val info = MediaCodec.BufferInfo()
                var sawInputEos = false
                var sawOutputEos = false
                while (!sawOutputEos) {
                    if (!sawInputEos) {
                        val inIdx = codec.dequeueInputBuffer(10_000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                if (sampleSize < 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    sawInputEos = true
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sampleRateHz = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && info.size > 0) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                val pcmBytes = ByteArray(info.size)
                                outBuf.get(pcmBytes)
                                val mono = bytesToMonoShorts(pcmBytes, pcmBytes.size, channelCount)
                                val resampled = PcmResampler.downsampleTo16k(mono, mono.size, sampleRateHz)
                                writer.writeSamples(resampled, resampled.size)
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                sawOutputEos = true
                            }
                        }
                    }
                }
            }
            targetWavFile.exists() && targetWavFile.length() > 44L
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode compressed archive to 16kHz WAV", e)
            runCatching { targetWavFile.delete() }
            false
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun bytesToMonoShorts(bytes: ByteArray, byteCount: Int, channels: Int): ShortArray {
        val frameSize = 2 * channels
        val frames = byteCount / frameSize
        val out = ShortArray(frames)
        val bb = ByteBuffer.wrap(bytes, 0, frames * frameSize).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            var sum = 0
            for (c in 0 until channels) {
                sum += bb.short.toInt()
            }
            out[i] = (sum / channels).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }
}
