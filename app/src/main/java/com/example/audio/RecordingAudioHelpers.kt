package com.example.audio

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.tanh

internal fun sanitizeLiveCaptionText(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val lower = trimmed.lowercase()
    if (lower in setOf("[blank_audio]", "(blank_audio)", "[silence]", "(silence)", "thank you.", "you", ".")) {
        return ""
    }
    if (trimmed.startsWith("[") && trimmed.endsWith("]") && trimmed.length < 28) return ""
    if (trimmed.startsWith("(") && trimmed.endsWith(")") && trimmed.length < 28) return ""
    return trimmed.replace(Regex("\\s+"), " ")
}

/**
 * Gentle real-time Automatic Gain Control (AGC) envelope follower that lifts softer laptop /
 * speakerphone voices (up to ~3.6x / +11 dB) while smoothly ducking loud near-end speech to avoid clipping.
 */
internal fun applyGentleVoiceLeveler(
    input: ShortArray,
    output: ShortArray,
    count: Int,
    prevGain: Float
): Float {
    var sumSq = 0.0
    for (i in 0 until count) {
        val s = input[i].toDouble() / 32768.0
        sumSq += s * s
    }
    val rms = sqrt(sumSq / count.coerceAtLeast(1)).toFloat()
    val targetGain = when {
        rms < 0.0022f -> 1.0f
        else -> (0.16f / rms).coerceIn(0.85f, 3.6f)
    }
    val alpha = if (targetGain < prevGain) 0.38f else 0.12f
    val gain = prevGain + (targetGain - prevGain) * alpha

    for (i in 0 until count) {
        val scaled = (input[i].toFloat() / 32768f) * gain
        val soft = if (abs(scaled) > 0.88f) tanh(scaled.toDouble()).toFloat() else scaled
        output[i] = (soft * 32767f).toInt().coerceIn(-32768, 32767).toShort()
    }
    return gain
}

internal class SynchronizedPcmRing(private val capacitySamples: Int) {
    private val ring = ShortArray(capacitySamples)
    private var head = 0
    private var tail = 0
    private var count = 0

    @Synchronized
    fun write(src: ShortArray, length: Int) {
        for (i in 0 until length) {
            ring[tail] = src[i]
            tail = (tail + 1) % capacitySamples
            if (count < capacitySamples) {
                count++
            } else {
                head = (head + 1) % capacitySamples
            }
        }
    }

    @Synchronized
    fun read(dst: ShortArray, requested: Int): Int {
        val toRead = minOf(requested, count)
        for (i in 0 until toRead) {
            dst[i] = ring[head]
            head = (head + 1) % capacitySamples
        }
        count -= toRead
        return toRead
    }

    @Synchronized
    fun drain(requested: Int) {
        val toDrop = minOf(requested, count)
        head = (head + toDrop) % capacitySamples
        count -= toDrop
    }
}

internal class ShortChunkAccumulator(private val maxSamples: Int) {
    private val buf = ShortArray(maxSamples)
    var size: Int = 0
        private set

    fun append(src: ShortArray) {
        val copyLen = minOf(src.size, maxSamples - size)
        if (copyLen > 0) {
            System.arraycopy(src, 0, buf, size, copyLen)
            size += copyLen
        }
    }

    fun appendAll(src: ShortArray) = append(src)

    fun snapshot(): ShortArray = buf.copyOf(size)

    fun toShortArrayAndReset(): ShortArray {
        val out = buf.copyOf(size)
        size = 0
        return out
    }

    fun toShortArrayKeepingTail(tailSamples: Int): ShortArray {
        val out = buf.copyOf(size)
        val keep = minOf(tailSamples, size)
        if (keep > 0) {
            System.arraycopy(buf, size - keep, buf, 0, keep)
            size = keep
        } else {
            size = 0
        }
        return out
    }

    fun reset() {
        size = 0
    }
}

internal class ShortRingPreRoll(private val capacity: Int) {
    private val ring = ShortArray(capacity)
    private var writePos = 0
    private var filled = 0

    fun push(src: ShortArray) {
        for (s in src) {
            ring[writePos] = s
            writePos = (writePos + 1) % capacity
            if (filled < capacity) filled++
        }
    }

    fun snapshot(): ShortArray {
        if (filled == 0) return ShortArray(0)
        val out = ShortArray(filled)
        val start = (writePos - filled + capacity) % capacity
        for (i in 0 until filled) {
            out[i] = ring[(start + i) % capacity]
        }
        return out
    }
}
