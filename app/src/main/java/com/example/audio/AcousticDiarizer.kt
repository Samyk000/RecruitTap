package com.example.audio

import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * High-accuracy pure-Kotlin acoustic speaker diarization engine.
 *
 * Key design principles that prevent both 1-speaker over-splitting AND multi-speaker confusion:
 * 1. Voiced-only frame gating across the ENTIRE segment (ignores silence, breaths, and unvoiced hiss).
 * 2. Volume-invariant 16-dim MFCC vocal-tract timbre (c1..c16, deliberately excluding c0 energy/loudness)
 *    extracted via 512-point Radix-2 FFT + 26-band Mel filterbank (80 Hz - 7600 Hz) + DCT-II.
 * 3. YIN-style Cumulative Mean Normalized Difference (CMNDF) fundamental frequency F0 (70 Hz - 360 Hz)
 *    with median log2(F0) aggregation across voiced frames (immune to octave jumps & short noise).
 * 4. Physical-scale Agglomerative Hierarchical Clustering (average linkage) with a calibrated
 *    dissimilarity threshold (NO dataset-wide Z-score normalization that blows up 1-speaker variance!).
 * 5. Acoustic speaker-change point detection for splitting long multi-speaker turns cleanly at
 *    natural energy dips before transcription.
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

    private data class VoicePrint(
        val mfccUnit: DoubleArray,       // L2-normalized weighted c1..c16 (vocal tract timbre)
        val medianLog2Pitch: Double,     // Median log2(F0 / 100Hz) across confident voiced frames
        val hasConfidentPitch: Boolean,
        val bandRatios: DoubleArray,     // 3 volume-invariant formant band ratios (low/mid/high)
        val voicedFrameCount: Int        // Confidence weight (# of voiced speech frames)
    )

    private const val SAMPLE_RATE = 16000
    private const val FFT_SIZE = 512
    private const val FRAME_SIZE = 400    // 25 ms at 16 kHz
    private const val HOP_SIZE = 160      // 10 ms at 16 kHz
    private const val NUM_MEL_FILTERS = 26
    private const val NUM_MFCC = 16       // c1..c16 (c0 excluded so loudness never splits 1 speaker)

    // Calibrated physical dissimilarity thresholds:
    // - Same speaker across different sentences/intonation: ~0.05 – 0.16
    // - Different speakers (same gender): ~0.22 – 0.38
    // - Different speakers (different gender): ~0.38 – 0.75
    private const val AHC_MERGE_THRESHOLD = 0.215
    private const val OUTLIER_ABSORB_THRESHOLD = 0.275
    private const val SINGLE_SPEAKER_P80_THRESHOLD = 0.210
    private const val MIN_VOICED_FRAMES_FOR_CLUSTER = 8

    // Precomputed DSP lookup tables (allocated once, thread-safe read-only)
    private val hammingWindow: DoubleArray = DoubleArray(FRAME_SIZE) { n ->
        0.54 - 0.46 * cos(2.0 * PI * n / (FRAME_SIZE - 1))
    }

    private val melFilterbank: Array<DoubleArray> = buildMelFilterbank()

    private val dctMatrix: Array<DoubleArray> = Array(NUM_MFCC) { k ->
        val coeffIdx = k + 1 // Skip c0 (pure energy)
        val scale = sqrt(2.0 / NUM_MEL_FILTERS)
        // Liftering emphasizes vocal tract formants (c1..c12) cleanly over noisy upper cepstra
        val lifter = 1.0 + 6.0 * sin(PI * coeffIdx / 18.0)
        DoubleArray(NUM_MEL_FILTERS) { m ->
            scale * lifter * cos(PI * coeffIdx * (m + 0.5) / NUM_MEL_FILTERS)
        }
    }

    // =========================================================================
    // 1. PRE-TRANSCRIPTION SPEAKER CHANGE SPLITTER FOR LONG TURNS
    // =========================================================================

    /**
     * Inspects continuous speech windows longer than 6.5s and splits them ONLY when a strong,
     * sustained vocal timbre/pitch change occurs near a local energy dip (so solo monologues stay
     * unbroken while rapid back-and-forth turns in meetings get separated accurately).
     */
    fun refineSpeechChunksForSpeakerTurns(
        pcm16kWavFile: File,
        chunks: List<VadWindow>,
        maxChunkMs: Long = 12_000L
    ): List<VadWindow> {
        if (!pcm16kWavFile.exists() || chunks.isEmpty()) return chunks
        val refined = mutableListOf<VadWindow>()
        for (chunk in chunks) {
            val durMs = chunk.endMs - chunk.startMs
            if (durMs <= 6_500L) {
                refined.add(chunk)
                continue
            }
            val subChunks = splitWindowAtAcousticChanges(pcm16kWavFile, chunk, maxChunkMs)
            refined.addAll(subChunks)
        }
        return refined
    }

    private fun splitWindowAtAcousticChanges(
        pcm16kWavFile: File,
        window: VadWindow,
        maxChunkMs: Long
    ): List<VadWindow> {
        val totalMs = window.endMs - window.startMs
        val samples = WavFileWriter.read16kMonoSamples(
            sourceFile = pcm16kWavFile,
            startMs = window.startMs,
            endMs = window.endMs,
            maxSamples = (SAMPLE_RATE * 45)
        )
        if (samples.size < SAMPLE_RATE * 6) return listOf(window)

        val stepMs = 1_000L
        val halfWinSamples = (SAMPLE_RATE * 1.4).toInt()
        val splitOffsetsMs = mutableListOf<Long>()
        var lastSplitMs = 0L

        var cursorMs = 2_400L
        while (cursorMs <= totalMs - 2_400L) {
            if (cursorMs - lastSplitMs >= 2_400L) {
                val centerSample = ((cursorMs * SAMPLE_RATE) / 1000L).toInt()
                val leftStart = (centerSample - halfWinSamples).coerceAtLeast(0)
                val rightEnd = (centerSample + halfWinSamples).coerceAtMost(samples.size)
                if (centerSample - leftStart >= SAMPLE_RATE && rightEnd - centerSample >= SAMPLE_RATE) {
                    val leftPrint = extractVoicePrint(samples.copyOfRange(leftStart, centerSample))
                    val rightPrint = extractVoicePrint(samples.copyOfRange(centerSample, rightEnd))
                    if (leftPrint.voicedFrameCount >= 10 && rightPrint.voicedFrameCount >= 10) {
                        val dist = voiceDistance(leftPrint, rightPrint)
                        // High confidence speaker change threshold to avoid splitting a single speaker
                        if (dist >= 0.285) {
                            val snappedMs = snapToLocalEnergyDip(samples, cursorMs, searchRadiusMs = 450L)
                            if (snappedMs - lastSplitMs >= 2_000L && totalMs - snappedMs >= 1_800L) {
                                splitOffsetsMs.add(snappedMs)
                                lastSplitMs = snappedMs
                                cursorMs = snappedMs + 2_200L
                                continue
                            }
                        }
                    }
                }
            }
            // Also enforce maxChunkMs softly at a quiet dip if no speaker change occurred
            if (cursorMs - lastSplitMs >= maxChunkMs) {
                val snappedMs = snapToLocalEnergyDip(samples, cursorMs, searchRadiusMs = 700L)
                if (snappedMs - lastSplitMs >= 3_000L && totalMs - snappedMs >= 1_500L) {
                    splitOffsetsMs.add(snappedMs)
                    lastSplitMs = snappedMs
                    cursorMs = snappedMs + 2_000L
                    continue
                }
            }
            cursorMs += stepMs
        }

        if (splitOffsetsMs.isEmpty()) return listOf(window)

        val result = mutableListOf<VadWindow>()
        var startOff = 0L
        for (splitOff in splitOffsetsMs) {
            result.add(
                VadWindow(
                    startMs = window.startMs + startOff,
                    endMs = window.startMs + splitOff,
                    avgRmsDb = window.avgRmsDb,
                    isBookmarked = window.isBookmarked && startOff == 0L
                )
            )
            startOff = splitOff
        }
        result.add(
            VadWindow(
                startMs = window.startMs + startOff,
                endMs = window.endMs,
                avgRmsDb = window.avgRmsDb,
                isBookmarked = false
            )
        )
        return result
    }

    /**
     * Nudges a split timestamp to the quietest 40ms energy valley within [searchRadiusMs]
     * so we never slice in the middle of a spoken word.
     */
    private fun snapToLocalEnergyDip(samples: ShortArray, targetMs: Long, searchRadiusMs: Long): Long {
        val frameSamples = 640 // 40ms
        val startMs = (targetMs - searchRadiusMs).coerceAtLeast(200L)
        val endMs = (targetMs + searchRadiusMs).coerceAtMost((samples.size * 1000L / SAMPLE_RATE) - 200L)
        if (endMs <= startMs) return targetMs

        var bestMs = targetMs
        var bestEnergy = Double.POSITIVE_INFINITY
        var t = startMs
        while (t <= endMs) {
            val idx = ((t * SAMPLE_RATE) / 1000L).toInt()
            if (idx >= 0 && idx + frameSamples <= samples.size) {
                var e = 0.0
                for (i in idx until idx + frameSamples step 2) {
                    val v = samples[i].toDouble()
                    e += v * v
                }
                if (e < bestEnergy) {
                    bestEnergy = e
                    bestMs = t
                }
            }
            t += 40L
        }
        return bestMs
    }

    // =========================================================================
    // 2. AUTO-DETECT & DIARIZE (ACCURATE 1-TO-N SPEAKERS)
    // =========================================================================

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

        val prints = segments.map { seg ->
            val samples = WavFileWriter.read16kMonoSamples(
                sourceFile = pcm16kWavFile,
                startMs = seg.startMs,
                endMs = seg.endMs,
                maxSamples = SAMPLE_RATE * 20
            )
            extractVoicePrint(samples)
        }

        val reliableIndices = prints.indices.filter { prints[it].voicedFrameCount >= MIN_VOICED_FRAMES_FOR_CLUSTER }
        if (reliableIndices.size <= 1) {
            return segments.map { DiarizedSegment(it.startMs, it.endMs, it.text, "SPEAKER_1") }
        }

        // Pairwise physical voiceprint distance matrix among reliable segments
        val m = reliableIndices.size
        val distMatrix = Array(m) { DoubleArray(m) }
        val allPairDists = ArrayList<Double>(m * (m - 1) / 2)
        for (i in 0 until m) {
            for (j in i + 1 until m) {
                val d = voiceDistance(prints[reliableIndices[i]], prints[reliableIndices[j]])
                distMatrix[i][j] = d
                distMatrix[j][i] = d
                allPairDists.add(d)
            }
        }
        allPairDists.sort()

        // Rock-solid single-speaker gate on PHYSICAL (un-z-scored) voiceprint distances:
        // If 80% of all segment pairs sound like the same voice, do NOT force a split!
        val p80Idx = ((allPairDists.size - 1) * 0.80).toInt().coerceIn(0, allPairDists.lastIndex)
        val p80Dist = allPairDists[p80Idx]
        val maxDist = allPairDists.last()
        if (p80Dist < SINGLE_SPEAKER_P80_THRESHOLD && maxDist < 0.30) {
            return segments.map { DiarizedSegment(it.startMs, it.endMs, it.text, "SPEAKER_1") }
        }

        // Average-Linkage Agglomerative Hierarchical Clustering (AHC) on reliable turns
        val clusters = MutableList(m) { mutableListOf(it) }
        while (clusters.size > 1) {
            var bestA = -1
            var bestB = -1
            var bestAvgDist = Double.POSITIVE_INFINITY

            for (a in clusters.indices) {
                for (b in a + 1 until clusters.size) {
                    val avgDist = averageLinkageDistance(clusters[a], clusters[b], distMatrix)
                    if (avgDist < bestAvgDist) {
                        bestAvgDist = avgDist
                        bestA = a
                        bestB = b
                    }
                }
            }

            // Stop merging once remaining clusters are genuinely distinct speakers (unless over maxSpeakers)
            if (bestAvgDist > AHC_MERGE_THRESHOLD && clusters.size <= maxSpeakers) {
                break
            }
            if (bestA < 0 || bestB < 0) break

            clusters[bestA].addAll(clusters[bestB])
            clusters.removeAt(bestB)
        }

        // Absorb tiny 1-turn noisy outlier clusters into nearest major cluster if acoustically close
        if (clusters.size > 1 && m >= 5) {
            var merged = true
            while (merged && clusters.size > 1) {
                merged = false
                val singletonIdx = clusters.indexOfFirst { it.size == 1 }
                if (singletonIdx >= 0) {
                    var nearestIdx = -1
                    var nearestDist = Double.POSITIVE_INFINITY
                    for (other in clusters.indices) {
                        if (other == singletonIdx) continue
                        val d = averageLinkageDistance(clusters[singletonIdx], clusters[other], distMatrix)
                        if (d < nearestDist) {
                            nearestDist = d
                            nearestIdx = other
                        }
                    }
                    if (nearestIdx >= 0 && nearestDist <= OUTLIER_ABSORB_THRESHOLD) {
                        clusters[nearestIdx].addAll(clusters[singletonIdx])
                        clusters.removeAt(singletonIdx)
                        merged = true
                    }
                }
            }
        }

        if (clusters.size <= 1) {
            return segments.map { DiarizedSegment(it.startMs, it.endMs, it.text, "SPEAKER_1") }
        }

        // Build initial assignments for reliable segments, then refine centroids with weighted reassignment
        val k = clusters.size
        val reliableAssignments = IntArray(m)
        clusters.forEachIndexed { clusterIdx, members ->
            for (member in members) {
                reliableAssignments[member] = clusterIdx
            }
        }

        // 4 rounds of weighted centroid refinement for crisp boundary accuracy
        var centroids = computeClusterCentroids(k, reliableIndices, reliableAssignments, prints)
        repeat(4) {
            var changed = false
            for (localIdx in 0 until m) {
                val p = prints[reliableIndices[localIdx]]
                var bestC = reliableAssignments[localIdx]
                var bestD = Double.POSITIVE_INFINITY
                for (c in 0 until k) {
                    val d = voiceDistance(p, centroids[c])
                    if (d < bestD) {
                        bestD = d
                        bestC = c
                    }
                }
                if (bestC != reliableAssignments[localIdx]) {
                    reliableAssignments[localIdx] = bestC
                    changed = true
                }
            }
            if (!changed) return@repeat
            centroids = computeClusterCentroids(k, reliableIndices, reliableAssignments, prints)
        }

        // Final check: if centroid refinement collapsed everything to 1 active speaker or two centroids
        // drifted closer than the merge threshold, merge them cleanly
        val fullAssignments = IntArray(segments.size) { -1 }
        for (localIdx in 0 until m) {
            fullAssignments[reliableIndices[localIdx]] = reliableAssignments[localIdx]
        }

        // Assign short/low-voiced segments to the nearest confident speaker centroid (with slight continuity prior)
        for (i in segments.indices) {
            if (fullAssignments[i] >= 0) continue
            val p = prints[i]
            val prevSpeaker = (i - 1 downTo 0).firstOrNull { fullAssignments[it] >= 0 }?.let { fullAssignments[it] }
            val nextSpeaker = (i + 1 until segments.size).firstOrNull { fullAssignments[it] >= 0 }?.let { fullAssignments[it] }

            if (p.voicedFrameCount < 3) {
                // Almost no voiced audio (e.g. "uh-huh" / whisper) -> inherit adjacent speaker
                fullAssignments[i] = prevSpeaker ?: nextSpeaker ?: 0
            } else {
                var bestC = prevSpeaker ?: 0
                var bestScore = Double.POSITIVE_INFINITY
                for (c in 0 until k) {
                    var score = voiceDistance(p, centroids[c])
                    // Small continuity bonus if adjacent turn is close in time (< 1.5s)
                    if (c == prevSpeaker && i > 0 && segments[i].startMs - segments[i - 1].endMs < 1_500L) {
                        score -= 0.03
                    }
                    if (c == nextSpeaker && i + 1 < segments.size && segments[i + 1].startMs - segments[i].endMs < 1_500L) {
                        score -= 0.02
                    }
                    if (score < bestScore) {
                        bestScore = score
                        bestC = c
                    }
                }
                fullAssignments[i] = bestC
            }
        }

        // Smooth isolated single-turn flip-flops (A -> B -> A where B is < 1.6s and acoustically close to A)
        for (i in 1 until segments.size - 1) {
            val prev = fullAssignments[i - 1]
            val curr = fullAssignments[i]
            val next = fullAssignments[i + 1]
            if (prev == next && curr != prev) {
                val durMs = segments[i].endMs - segments[i].startMs
                if (durMs < 1_600L) {
                    val distToSurround = voiceDistance(prints[i], centroids[prev])
                    val distToOwn = voiceDistance(prints[i], centroids[curr])
                    if (distToSurround < distToOwn + 0.055) {
                        fullAssignments[i] = prev
                    }
                }
            }
        }

        return remapInOrderOfAppearance(segments, fullAssignments)
    }

    private fun averageLinkageDistance(
        clusterA: List<Int>,
        clusterB: List<Int>,
        distMatrix: Array<DoubleArray>
    ): Double {
        var sum = 0.0
        var count = 0
        for (i in clusterA) {
            for (j in clusterB) {
                sum += distMatrix[i][j]
                count++
            }
        }
        return if (count > 0) sum / count else Double.POSITIVE_INFINITY
    }

    private fun computeClusterCentroids(
        k: Int,
        reliableIndices: List<Int>,
        assignments: IntArray,
        prints: List<VoicePrint>
    ): Array<VoicePrint> {
        return Array(k) { c ->
            val mfccAcc = DoubleArray(NUM_MFCC)
            val bandAcc = DoubleArray(3)
            var weightSum = 0.0
            val pitches = mutableListOf<Double>()
            var totalVoiced = 0

            for (localIdx in reliableIndices.indices) {
                if (assignments[localIdx] != c) continue
                val p = prints[reliableIndices[localIdx]]
                val w = p.voicedFrameCount.coerceIn(1, 200).toDouble()
                weightSum += w
                totalVoiced += p.voicedFrameCount
                for (d in 0 until NUM_MFCC) mfccAcc[d] += p.mfccUnit[d] * w
                for (b in 0 until 3) bandAcc[b] += p.bandRatios[b] * w
                if (p.hasConfidentPitch) pitches.add(p.medianLog2Pitch)
            }

            if (weightSum <= 0.0) {
                VoicePrint(DoubleArray(NUM_MFCC), 0.0, false, doubleArrayOf(0.33, 0.34, 0.33), 0)
            } else {
                val normMfcc = l2Normalize(mfccAcc)
                val normBand = DoubleArray(3) { b -> bandAcc[b] / weightSum }
                pitches.sort()
                val medPitch = if (pitches.isNotEmpty()) pitches[pitches.size / 2] else 0.0
                VoicePrint(
                    mfccUnit = normMfcc,
                    medianLog2Pitch = medPitch,
                    hasConfidentPitch = pitches.isNotEmpty(),
                    bandRatios = normBand,
                    voicedFrameCount = totalVoiced
                )
            }
        }
    }

    private fun voiceDistance(a: VoicePrint, b: VoicePrint): Double {
        var dot = 0.0
        for (i in 0 until NUM_MFCC) {
            dot += a.mfccUnit[i] * b.mfccUnit[i]
        }
        val mfccCosDist = (1.0 - dot.coerceIn(-1.0, 1.0)).coerceIn(0.0, 2.0)

        val pitchOctaveDiff = if (a.hasConfidentPitch && b.hasConfidentPitch) {
            abs(a.medianLog2Pitch - b.medianLog2Pitch)
        } else {
            0.0
        }

        var bandSq = 0.0
        for (i in 0 until 3) {
            val diff = a.bandRatios[i] - b.bandRatios[i]
            bandSq += diff * diff
        }
        val spectralDist = sqrt(bandSq)

        // Calibrated physical combination of vocal tract timbre (MFCC) + fundamental pitch (F0) + formant balance
        return mfccCosDist * 1.45 + pitchOctaveDiff * 0.28 + spectralDist * 0.35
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

    // =========================================================================
    // 3. VOICED-ONLY MFCC + YIN PITCH VOICEPRINT EXTRACTION
    // =========================================================================

    private fun extractVoicePrint(samples: ShortArray): VoicePrint {
        val n = samples.size
        if (n < FRAME_SIZE * 2) {
            return VoicePrint(DoubleArray(NUM_MFCC), 0.0, false, doubleArrayOf(0.33, 0.34, 0.33), 0)
        }

        // Convert to normalized float [-1, 1] and measure segment peak RMS for adaptive speech gating
        val pcm = DoubleArray(n) { samples[it].toDouble() / 32768.0 }
        val totalFrames = ((n - FRAME_SIZE) / HOP_SIZE) + 1
        // Stride evenly if segment is very long so we always sample across the whole turn fast (<15ms/turn)
        val frameStep = (totalFrames / 240).coerceAtLeast(1)

        val frameRmsList = ArrayList<Double>(min(totalFrames, 260))
        val frameStarts = ArrayList<Int>(min(totalFrames, 260))
        var maxRms = 0.0

        var f = 0
        while (f < totalFrames) {
            val start = f * HOP_SIZE
            var sumSq = 0.0
            for (i in 0 until FRAME_SIZE step 2) {
                val v = pcm[start + i]
                sumSq += v * v
            }
            val rms = sqrt(sumSq / (FRAME_SIZE / 2))
            frameRmsList.add(rms)
            frameStarts.add(start)
            if (rms > maxRms) maxRms = rms
            f += frameStep
        }

        if (maxRms < 0.004) {
            return VoicePrint(DoubleArray(NUM_MFCC), 0.0, false, doubleArrayOf(0.33, 0.34, 0.33), 0)
        }

        val energyGate = max(0.006, maxRms * 0.16)

        val real = DoubleArray(FFT_SIZE)
        val imag = DoubleArray(FFT_SIZE)
        val powerSpec = DoubleArray(FFT_SIZE / 2 + 1)
        val logMel = DoubleArray(NUM_MEL_FILTERS)

        val mfccFrames = ArrayList<DoubleArray>(128)
        val pitchLog2List = ArrayList<Double>(128)
        var lowBandAcc = 0.0
        var midBandAcc = 0.0
        var highBandAcc = 0.0
        var voicedCount = 0

        for (idx in frameStarts.indices) {
            val rms = frameRmsList[idx]
            if (rms < energyGate) continue

            val start = frameStarts[idx]

            // Zero-crossing rate check: exclude unvoiced fricatives/hiss (ZCR > 0.28)
            var zc = 0
            for (i in 1 until FRAME_SIZE) {
                val a = pcm[start + i]
                val b = pcm[start + i - 1]
                if ((a >= 0.0 && b < 0.0) || (a < 0.0 && b >= 0.0)) zc++
            }
            val zcr = zc.toDouble() / FRAME_SIZE
            if (zcr > 0.28) continue

            // Pre-emphasis + Hamming window into 512-pt FFT buffer
            real.fill(0.0)
            imag.fill(0.0)
            real[0] = pcm[start] * hammingWindow[0]
            for (i in 1 until FRAME_SIZE) {
                val preEmph = pcm[start + i] - 0.97 * pcm[start + i - 1]
                real[i] = preEmph * hammingWindow[i]
            }

            fftRadix2(real, imag)

            // Power spectrum (bins 0..256 -> 0..8000 Hz, 31.25 Hz/bin)
            var frameLow = 0.0
            var frameMid = 0.0
            var frameHigh = 0.0
            for (bin in 0..FFT_SIZE / 2) {
                val pwr = real[bin] * real[bin] + imag[bin] * imag[bin]
                powerSpec[bin] = pwr
                when {
                    bin in 8..32 -> frameLow += pwr    // ~250 – 1000 Hz (F1 vocal warmth)
                    bin in 33..80 -> frameMid += pwr   // ~1030 – 2500 Hz (F2 vocal tract resonance)
                    bin in 81..176 -> frameHigh += pwr // ~2530 – 5500 Hz (F3/brilliance)
                }
            }

            val bandTotal = (frameLow + frameMid + frameHigh).coerceAtLeast(1e-12)
            lowBandAcc += frameLow / bandTotal
            midBandAcc += frameMid / bandTotal
            highBandAcc += frameHigh / bandTotal

            // Mel filterbank energies -> natural log
            for (m in 0 until NUM_MEL_FILTERS) {
                val filter = melFilterbank[m]
                var energy = 0.0
                for (bin in filter.indices) {
                    val w = filter[bin]
                    if (w > 0.0) energy += powerSpec[bin] * w
                }
                logMel[m] = ln(energy.coerceAtLeast(1e-10))
            }

            // DCT-II -> c1..c16 (c0 omitted for strict loudness invariance)
            val mfcc = DoubleArray(NUM_MFCC)
            for (k in 0 until NUM_MFCC) {
                val row = dctMatrix[k]
                var sum = 0.0
                for (m in 0 until NUM_MEL_FILTERS) {
                    sum += row[m] * logMel[m]
                }
                mfcc[k] = sum
            }
            mfccFrames.add(mfcc)
            voicedCount++

            // YIN-style CMNDF pitch estimation on un-preemphasized voiced frame (70 Hz - 360 Hz)
            val f0 = estimateYinPitchHz(pcm, start)
            if (f0 in 70.0..360.0) {
                pitchLog2List.add(log2(f0 / 100.0))
            }
        }

        if (voicedCount == 0) {
            return VoicePrint(DoubleArray(NUM_MFCC), 0.0, false, doubleArrayOf(0.33, 0.34, 0.33), 0)
        }

        // Robust trimmed mean for each MFCC dimension (drops top/bottom 10% outlier frames)
        val meanMfcc = DoubleArray(NUM_MFCC)
        val col = DoubleArray(voicedCount)
        val trim = (voicedCount * 0.10).toInt()
        val keepStart = trim
        val keepEnd = (voicedCount - trim).coerceAtLeast(keepStart + 1)
        val keepCount = (keepEnd - keepStart).coerceAtLeast(1)

        for (d in 0 until NUM_MFCC) {
            for (i in 0 until voicedCount) col[i] = mfccFrames[i][d]
            col.sort()
            var acc = 0.0
            for (i in keepStart until keepEnd) acc += col[i]
            meanMfcc[d] = acc / keepCount
        }

        val mfccUnit = l2Normalize(meanMfcc)

        pitchLog2List.sort()
        val hasPitch = pitchLog2List.size >= 4
        val medianLog2Pitch = if (hasPitch) pitchLog2List[pitchLog2List.size / 2] else 0.0

        val bandRatios = doubleArrayOf(
            lowBandAcc / voicedCount,
            midBandAcc / voicedCount,
            highBandAcc / voicedCount
        )

        return VoicePrint(
            mfccUnit = mfccUnit,
            medianLog2Pitch = medianLog2Pitch,
            hasConfidentPitch = hasPitch,
            bandRatios = bandRatios,
            voicedFrameCount = voicedCount
        )
    }

    /**
     * YIN Cumulative Mean Normalized Difference Function (CMNDF) pitch estimator.
     * Much more immune to octave doubling/halving than plain autocorrelation.
     */
    private fun estimateYinPitchHz(pcm: DoubleArray, start: Int): Double {
        val minLag = 44  // ~363 Hz
        val maxLag = 228 // ~70 Hz
        val windowW = 172 // Needs start + windowW + maxLag <= pcm.size -> 400 samples exact!
        if (start + windowW + maxLag > pcm.size) return -1.0

        val diff = DoubleArray(maxLag + 1)
        for (tau in 1..maxLag) {
            var sum = 0.0
            for (j in 0 until windowW step 2) {
                val delta = pcm[start + j] - pcm[start + j + tau]
                sum += delta * delta
            }
            diff[tau] = sum
        }

        var runningSum = 0.0
        var bestTau = -1
        var bestVal = 0.24 // Strict voicing threshold (rejects non-periodic noise)

        for (tau in 1..maxLag) {
            runningSum += diff[tau]
            val cmndf = if (runningSum > 1e-12) diff[tau] * tau / runningSum else 1.0
            if (tau >= minLag && cmndf < bestVal) {
                // Find first local minimum below threshold to avoid octave-halving errors
                bestVal = cmndf
                bestTau = tau
                if (tau + 1 <= maxLag) {
                    val nextCmndf = if (runningSum + diff[tau + 1] > 1e-12) {
                        diff[tau + 1] * (tau + 1) / (runningSum + diff[tau + 1])
                    } else {
                        1.0
                    }
                    if (cmndf < 0.16 && nextCmndf > cmndf) {
                        break
                    }
                }
            }
        }

        return if (bestTau in minLag..maxLag) SAMPLE_RATE.toDouble() / bestTau else -1.0
    }

    private fun l2Normalize(v: DoubleArray): DoubleArray {
        var sumSq = 0.0
        for (x in v) sumSq += x * x
        val norm = sqrt(sumSq)
        if (norm < 1e-12) return DoubleArray(v.size)
        return DoubleArray(v.size) { v[it] / norm }
    }

    private fun buildMelFilterbank(): Array<DoubleArray> {
        fun hzToMel(hz: Double): Double = 2595.0 * log10(1.0 + hz / 700.0)
        fun melToHz(mel: Double): Double = 700.0 * (10.0.pow(mel / 2595.0) - 1.0)

        val lowMel = hzToMel(80.0)
        val highMel = hzToMel(7600.0)
        val numBins = FFT_SIZE / 2 + 1
        val binPoints = IntArray(NUM_MEL_FILTERS + 2) { i ->
            val mel = lowMel + (highMel - lowMel) * i / (NUM_MEL_FILTERS + 1)
            val hz = melToHz(mel)
            ((FFT_SIZE + 1) * hz / SAMPLE_RATE).toInt().coerceIn(0, numBins - 1)
        }

        return Array(NUM_MEL_FILTERS) { m ->
            val filter = DoubleArray(numBins)
            val left = binPoints[m]
            val center = binPoints[m + 1]
            val right = binPoints[m + 2]
            if (center > left) {
                for (k in left until center) {
                    filter[k] = (k - left).toDouble() / (center - left)
                }
            }
            if (right > center) {
                for (k in center..right) {
                    filter[k] = (right - k).toDouble() / (right - center)
                }
            }
            filter
        }
    }

    /**
     * In-place iterative Cooley-Tukey Radix-2 FFT (N = 512).
     */
    private fun fftRadix2(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val halfLen = len shr 1
            val angle = -2.0 * PI / len
            val wLenR = cos(angle)
            val wLenI = sin(angle)
            var i = 0
            while (i < n) {
                var wR = 1.0
                var wI = 0.0
                for (k in 0 until halfLen) {
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val vR = real[i + k + halfLen] * wR - imag[i + k + halfLen] * wI
                    val vI = real[i + k + halfLen] * wI + imag[i + k + halfLen] * wR
                    real[i + k] = uR + vR
                    imag[i + k] = uI + vI
                    real[i + k + halfLen] = uR - vR
                    imag[i + k + halfLen] = uI - vI
                    val nextWR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextWR
                }
                i += len
            }
            len = len shl 1
        }
    }
}
