package com.example.audio

import java.io.File
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure-Kotlin acoustic feature extractor & speaker clustering engine.
 * Separates single-microphone room recordings (e.g. laptop speaker vs near-field recruiter voice)
 * into Speaker 1 / Speaker 2 / Speaker N labels using pitch, sub-band energy, and spectral profiles.
 */
object AcousticDiarizer {

    data class AcousticSegmentInput(
        val startMs: Long,
        val endMs: Long,
        val text: String
    )

    data class DiarizedSegment(
        val startMs: Long,
        val endMs: Long,
        val text: String,
        val speakerKey: String
    )

    fun autoDetectAndDiarize(
        pcm16kWavFile: File,
        segments: List<AcousticSegmentInput>,
        maxSpeakers: Int = 6
    ): List<DiarizedSegment> {
        if (segments.isEmpty()) return emptyList()
        if (segments.size == 1 || !pcm16kWavFile.exists()) {
            return segments.map {
                DiarizedSegment(it.startMs, it.endMs, it.text, "SPEAKER_1")
            }
        }

        val features = segments.map { seg ->
            val samples = WavFileWriter.read16kMonoSamples(pcm16kWavFile, seg.startMs, seg.endMs)
            extractVoiceEmbedding(samples)
        }
        val normalized = normalizeFeatureVectors(features)

        // Check overall voice dispersion first: if all segments are acoustically very close, keep 1 speaker
        val avgPairDist = averagePairwiseDistance(normalized)
        if (avgPairDist < 1.35) {
            return segments.map {
                DiarizedSegment(it.startMs, it.endMs, it.text, "SPEAKER_1")
            }
        }

        val maxK = min(maxSpeakers, (segments.size / 2).coerceAtLeast(2)).coerceIn(2, 6)
        var bestK = 2
        var bestAssignments = clusterKMeans(normalized, 2)
        var bestScore = silhouetteScore(normalized, bestAssignments, 2)

        for (k in 3..maxK) {
            val candidate = clusterKMeans(normalized, k)
            val counts = IntArray(k)
            for (c in candidate) counts[c]++
            // Avoid over-fragmenting into tiny 1-turn noise clusters unless meeting is very short
            if (counts.any { it == 0 }) continue
            if (segments.size >= 8 && counts.count { it <= 1 } > 1) continue

            val score = silhouetteScore(normalized, candidate, k)
            // Slight parsimony bonus so extra speakers require genuine acoustic separation
            val adjustedScore = score - 0.03 * (k - 2)
            if (adjustedScore > bestScore) {
                bestScore = adjustedScore
                bestK = k
                bestAssignments = candidate
            }
        }

        // If even k=2 has weak separation and few segments, fall back to 1 speaker
        if (bestK == 2 && bestScore < 0.14 && segments.size <= 4) {
            return segments.map {
                DiarizedSegment(it.startMs, it.endMs, it.text, "SPEAKER_1")
            }
        }

        return remapInOrderOfAppearance(segments, bestAssignments)
    }

    fun diarizeSegments(
        pcm16kWavFile: File,
        segments: List<AcousticSegmentInput>,
        expectedSpeakers: Int = 2
    ): List<DiarizedSegment> {
        if (segments.isEmpty()) return emptyList()
        val k = expectedSpeakers.coerceIn(1, min(6, segments.size))
        if (k == 1 || !pcm16kWavFile.exists()) {
            return segments.map {
                DiarizedSegment(it.startMs, it.endMs, it.text, "SPEAKER_1")
            }
        }

        val features = segments.map { seg ->
            val samples = WavFileWriter.read16kMonoSamples(pcm16kWavFile, seg.startMs, seg.endMs)
            extractVoiceEmbedding(samples)
        }
        val normalized = normalizeFeatureVectors(features)
        val assignments = clusterKMeans(normalized, k)
        return remapInOrderOfAppearance(segments, assignments)
    }

    private fun remapInOrderOfAppearance(
        segments: List<AcousticSegmentInput>,
        assignments: IntArray
    ): List<DiarizedSegment> {
        val remap = mutableMapOf<Int, Int>()
        var nextLabel = 1
        return segments.mapIndexed { idx, seg ->
            val rawCluster = assignments[idx]
            val stableIndex = remap.getOrPut(rawCluster) { nextLabel++ }
            DiarizedSegment(
                startMs = seg.startMs,
                endMs = seg.endMs,
                text = seg.text,
                speakerKey = "SPEAKER_$stableIndex"
            )
        }
    }

    private fun averagePairwiseDistance(vectors: List<DoubleArray>): Double {
        val n = vectors.size
        if (n < 2) return 0.0
        var sum = 0.0
        var pairs = 0
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                sum += sqrt(sqDist(vectors[i], vectors[j]))
                pairs++
            }
        }
        return if (pairs > 0) sum / pairs else 0.0
    }

    private fun silhouetteScore(vectors: List<DoubleArray>, assignments: IntArray, k: Int): Double {
        val n = vectors.size
        if (n <= k || k < 2) return -1.0
        var total = 0.0
        for (i in 0 until n) {
            val ownCluster = assignments[i]
            var intraSum = 0.0
            var intraCount = 0
            val interSums = DoubleArray(k)
            val interCounts = IntArray(k)

            for (j in 0 until n) {
                if (i == j) continue
                val d = sqrt(sqDist(vectors[i], vectors[j]))
                val c = assignments[j]
                if (c == ownCluster) {
                    intraSum += d
                    intraCount++
                } else {
                    interSums[c] += d
                    interCounts[c]++
                }
            }

            val a = if (intraCount > 0) intraSum / intraCount else 0.0
            var b = Double.POSITIVE_INFINITY
            for (c in 0 until k) {
                if (c != ownCluster && interCounts[c] > 0) {
                    val avg = interSums[c] / interCounts[c]
                    if (avg < b) b = avg
                }
            }
            if (!b.isFinite()) continue
            val denom = maxOf(a, b).coerceAtLeast(1e-6)
            total += (b - a) / denom
        }
        return total / n
    }

    /**
     * Extracts [rmsLog, zcr, pitchHzNorm, lowBandRatio, midBandRatio, highBandRatio]
     * capturing key acoustic differences between close-mic voice and laptop-speaker voice.
     */
    private fun extractVoiceEmbedding(samples: ShortArray): DoubleArray {
        if (samples.size < 320) return DoubleArray(6) { 0.0 }

        var sumSq = 0.0
        var zc = 0
        for (i in 1 until samples.size) {
            val s = samples[i].toDouble() / 32768.0
            sumSq += s * s
            if ((samples[i] >= 0 && samples[i - 1] < 0) || (samples[i] < 0 && samples[i - 1] >= 0)) {
                zc++
            }
        }
        val rms = sqrt(sumSq / samples.size).coerceAtLeast(1e-6)
        val logRms = ln(rms)
        val zcr = zc.toDouble() / samples.size

        // Estimate fundamental pitch via autocorrelation in human voice band (85Hz - 320Hz at 16kHz -> lag 50..188)
        val windowLen = min(samples.size, 4000)
        var bestLag = 100
        var bestCorr = Double.NEGATIVE_INFINITY
        for (lag in 50..188 step 2) {
            var corr = 0.0
            val limit = windowLen - lag
            if (limit <= 0) break
            for (i in 0 until limit step 2) {
                corr += samples[i].toDouble() * samples[i + lag].toDouble()
            }
            if (corr > bestCorr) {
                bestCorr = corr
                bestLag = lag
            }
        }
        val pitchHz = 16000.0 / bestLag

        // 3-band first-order filter energy approximation (captures laptop speaker roll-off <300Hz vs warm near-field voice)
        var lowEnergy = 0.0
        var midEnergy = 0.0
        var highEnergy = 0.0
        var lpState = 0.0
        var lpMidState = 0.0
        val alphaLow = 0.12 // ~320 Hz
        val alphaMid = 0.55 // ~2.2 kHz
        for (i in 0 until windowLen) {
            val x = samples[i].toDouble() / 32768.0
            lpState += alphaLow * (x - lpState)
            lpMidState += alphaMid * (x - lpMidState)
            val low = lpState
            val mid = lpMidState - lpState
            val high = x - lpMidState
            lowEnergy += low * low
            midEnergy += mid * mid
            highEnergy += high * high
        }
        val totalBand = (lowEnergy + midEnergy + highEnergy).coerceAtLeast(1e-9)

        return doubleArrayOf(
            logRms,
            zcr,
            pitchHz,
            lowEnergy / totalBand,
            midEnergy / totalBand,
            highEnergy / totalBand
        )
    }

    private fun normalizeFeatureVectors(vectors: List<DoubleArray>): List<DoubleArray> {
        val dims = 6
        val means = DoubleArray(dims)
        val stds = DoubleArray(dims)
        for (v in vectors) {
            for (d in 0 until dims) means[d] += v[d]
        }
        for (d in 0 until dims) means[d] /= vectors.size.coerceAtLeast(1)
        for (v in vectors) {
            for (d in 0 until dims) {
                val diff = v[d] - means[d]
                stds[d] += diff * diff
            }
        }
        for (d in 0 until dims) {
            stds[d] = sqrt(stds[d] / vectors.size.coerceAtLeast(1)).coerceAtLeast(1e-6)
        }
        return vectors.map { v ->
            DoubleArray(dims) { d -> (v[d] - means[d]) / stds[d] }
        }
    }

    private fun clusterKMeans(vectors: List<DoubleArray>, k: Int): IntArray {
        val n = vectors.size
        val dims = vectors.first().size
        // Deterministic farthest-point initialization (k-means++ style without RNG variance)
        val centroids = mutableListOf(vectors.first().copyOf())
        while (centroids.size < k) {
            var farthestIdx = 0
            var maxDist = -1.0
            for (i in 0 until n) {
                val minDistToCenter = centroids.minOf { sqDist(vectors[i], it) }
                if (minDistToCenter > maxDist) {
                    maxDist = minDistToCenter
                    farthestIdx = i
                }
            }
            centroids.add(vectors[farthestIdx].copyOf())
        }

        val assignments = IntArray(n)
        repeat(16) {
            var changed = false
            for (i in 0 until n) {
                var bestC = 0
                var bestD = Double.POSITIVE_INFINITY
                for (c in 0 until k) {
                    val d = sqDist(vectors[i], centroids[c])
                    if (d < bestD) {
                        bestD = d
                        bestC = c
                    }
                }
                if (assignments[i] != bestC) {
                    assignments[i] = bestC
                    changed = true
                }
            }
            if (!changed) return assignments

            val counts = IntArray(k)
            val sums = Array(k) { DoubleArray(dims) }
            for (i in 0 until n) {
                val c = assignments[i]
                counts[c]++
                for (d in 0 until dims) sums[c][d] += vectors[i][d]
            }
            for (c in 0 until k) {
                if (counts[c] > 0) {
                    for (d in 0 until dims) centroids[c][d] = sums[c][d] / counts[c]
                }
            }
        }
        return assignments
    }

    private fun sqDist(a: DoubleArray, b: DoubleArray): Double {
        var acc = 0.0
        for (i in a.indices) {
            val d = a[i] - b[i]
            acc += d * d
        }
        return acc
    }
}
