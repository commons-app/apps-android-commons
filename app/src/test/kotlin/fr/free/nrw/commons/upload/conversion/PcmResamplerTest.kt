package fr.free.nrw.commons.upload.conversion

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PcmResamplerTest {
    @Test
    fun steadySoundStaysTheSame() {
        val output = PcmResampler(44_100, 48_000, 1).resample(ShortArray(441) { 1000 })

        assertTrue(output.isNotEmpty())
        assertTrue(output.all { it == 1000.toShort() })
    }

    @Test
    fun soundGetsLongerAt48kHz() {
        // One second at 44.1 kHz becomes about one second at 48 kHz
        val resampler = PcmResampler(44_100, 48_000, 1)
        val output = (1..10).sumOf { resampler.resample(ShortArray(4_410)).size }

        assertTrue("got $output", abs(output - 48_000) <= 2)
    }

    @Test
    fun valuesBetweenSamplesAreOnTheLine() {
        // Halving the step puts a new sample half way between each pair
        val output = PcmResampler(1, 2, 1).resample(shortArrayOf(0, 100, 200))

        assertArrayEquals(shortArrayOf(0, 50, 100, 150), output)
    }

    @Test
    fun chunksJoinWithoutAGap() {
        val whole = PcmResampler(1, 2, 1).resample(shortArrayOf(0, 100, 200, 300))
        val split = PcmResampler(1, 2, 1)
        val joined = split.resample(shortArrayOf(0, 100)) + split.resample(shortArrayOf(200, 300))

        assertArrayEquals(whole, joined)
    }

    @Test
    fun stereoChannelsStaySeparate() {
        val output = PcmResampler(1, 2, 2).resample(shortArrayOf(0, 1000, 100, 1000))

        assertArrayEquals(shortArrayOf(0, 1000, 50, 1000), output)
    }

    @Test
    fun emptyChunkGivesNothing() {
        assertEquals(0, PcmResampler(44_100, 48_000, 2).resample(ShortArray(0)).size)
    }
}
