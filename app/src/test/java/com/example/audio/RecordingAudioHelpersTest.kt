package com.example.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RecordingAudioHelpersTest {

    @Test
    fun `sanitizeLiveCaptionText filters blank hallucinations and collapses whitespace`() {
        assertEquals("", sanitizeLiveCaptionText(""))
        assertEquals("", sanitizeLiveCaptionText(" [BLANK_AUDIO] "))
        assertEquals("", sanitizeLiveCaptionText("(silence)"))
        assertEquals("", sanitizeLiveCaptionText("Thank you."))
        assertEquals("", sanitizeLiveCaptionText("[inaudible]"))
        assertEquals("Hello world today", sanitizeLiveCaptionText("  Hello   world\n today  "))
    }

    @Test
    fun `applyGentleVoiceLeveler boosts soft voice and softly limits loud signal`() {
        val soft = ShortArray(160) { 250 } // very quiet ~0.0076 normalized
        val outSoft = ShortArray(160)
        val gainAfterSoft = applyGentleVoiceLeveler(soft, outSoft, count = 160, prevGain = 1.0f)
        assertTrue("Expected gain increase above 1.0f, got $gainAfterSoft", gainAfterSoft > 1.0f)
        assertTrue("Expected boosted sample > 250", outSoft[0] > 250)

        val loud = ShortArray(160) { 32000 }
        val outLoud = ShortArray(160)
        val gainAfterLoud = applyGentleVoiceLeveler(loud, outLoud, count = 160, prevGain = 3.0f)
        assertTrue("Expected gain to duck from 3.0f, got $gainAfterLoud", gainAfterLoud < 3.0f)
        assertTrue("Soft limiter keeps output within Short range", abs(outLoud[0].toInt()) <= 32767)
    }

    @Test
    fun `SynchronizedPcmRing preserves FIFO order and overwrites oldest on overflow`() {
        val ring = SynchronizedPcmRing(capacitySamples = 5)
        ring.write(shortArrayOf(1, 2, 3), length = 3)
        ring.write(shortArrayOf(4, 5, 6, 7), length = 4) // overwrites 1, 2 -> holds [3,4,5,6,7]

        val firstTwo = ShortArray(2)
        assertEquals(2, ring.read(firstTwo, requested = 2))
        assertArrayEquals(shortArrayOf(3, 4), firstTwo)

        ring.drain(requested = 1) // drops 5 -> holds [6, 7]
        val rest = ShortArray(4)
        assertEquals(2, ring.read(rest, requested = 4))
        assertEquals(6.toShort(), rest[0])
        assertEquals(7.toShort(), rest[1])
    }

    @Test
    fun `ShortChunkAccumulator appends keeps tail and resets cleanly`() {
        val acc = ShortChunkAccumulator(maxSamples = 6)
        acc.appendAll(shortArrayOf(10, 20, 30, 40))
        acc.append(shortArrayOf(50, 60, 70)) // clamped to maxSamples = 6

        assertEquals(6, acc.size)
        assertArrayEquals(shortArrayOf(10, 20, 30, 40, 50, 60), acc.snapshot())

        val flushed = acc.toShortArrayKeepingTail(tailSamples = 2)
        assertArrayEquals(shortArrayOf(10, 20, 30, 40, 50, 60), flushed)
        assertEquals(2, acc.size)
        assertArrayEquals(shortArrayOf(50, 60), acc.snapshot())

        val tailAndReset = acc.toShortArrayAndReset()
        assertArrayEquals(shortArrayOf(50, 60), tailAndReset)
        assertEquals(0, acc.size)
    }

    @Test
    fun `ShortRingPreRoll retains latest N samples in chronological order`() {
        val preRoll = ShortRingPreRoll(capacity = 4)
        preRoll.push(shortArrayOf(1, 2))
        assertArrayEquals(shortArrayOf(1, 2), preRoll.snapshot())

        preRoll.push(shortArrayOf(3, 4, 5, 6))
        assertArrayEquals(shortArrayOf(3, 4, 5, 6), preRoll.snapshot())
    }
}
