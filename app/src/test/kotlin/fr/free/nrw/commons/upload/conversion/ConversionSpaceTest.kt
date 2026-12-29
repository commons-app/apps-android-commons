package fr.free.nrw.commons.upload.conversion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversionSpaceTest {
    private val megabyte = 1024L * 1024

    @Test
    fun oneMinuteAt1080pTakesAbout46Megabytes() {
        // 6 Mbps video plus 128 kbps for the sound, for 60 seconds
        assertEquals(45_960_000L, estimatedWebmBytes(60_000, VideoSize(1080, 1920)))
    }

    @Test
    fun smallVideosUseTheLowestBitrate() {
        // 1 Mbps video plus 128 kbps for the sound, for 8 seconds
        assertEquals(1_128_000L, estimatedWebmBytes(8_000, VideoSize(320, 240)))
    }

    @Test
    fun unknownSizeIsTriedAnyway() {
        assertTrue(hasRoomFor(null, 0))
    }

    @Test
    fun enoughRoomWithSomeToSpare() {
        // 100 MB needs 120 MB plus 50 MB to spare
        assertTrue(hasRoomFor(100 * megabyte, 170 * megabyte))
    }

    @Test
    fun notEnoughRoomWhenNothingWouldBeLeft() {
        assertFalse(hasRoomFor(100 * megabyte, 169 * megabyte))
    }
}
