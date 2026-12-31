package fr.free.nrw.commons.upload.conversion

import org.junit.Assert.assertEquals
import org.junit.Test

class WebmConversionPlanTest {
    @Test
    fun sidewaysPhoneVideoComesOutUpright() {
        assertEquals(VideoSize(1080, 1920), outputSize(1920, 1080, rotation = 90))
        assertEquals(VideoSize(1080, 1920), outputSize(1920, 1080, rotation = -90))
        assertEquals(VideoSize(1080, 1920), outputSize(1920, 1080, rotation = 270))
    }

    @Test
    fun videoKeepsItsSize() {
        assertEquals(VideoSize(1920, 1080), outputSize(1920, 1080, rotation = 0))
        assertEquals(VideoSize(1920, 1080), outputSize(1920, 1080, rotation = 180))
        assertEquals(VideoSize(640, 360), outputSize(640, 360, rotation = 0))
    }

    @Test
    fun fourKIsShrunkToWhatVp8Takes() {
        assertEquals(VideoSize(2048, 1152), outputSize(3840, 2160, rotation = 0))
        assertEquals(VideoSize(1152, 2048), outputSize(3840, 2160, rotation = 90))
    }

    @Test
    fun sidesAreEven() {
        assertEquals(VideoSize(1080, 720), outputSize(1081, 721, rotation = 0))
    }

    @Test
    fun smallerSizesKeepTheShape() {
        assertEquals(
            listOf(VideoSize(720, 1280), VideoSize(480, 854), VideoSize(360, 640)),
            smallerSizes(VideoSize(1080, 1920)),
        )
        assertEquals(emptyList<VideoSize>(), smallerSizes(VideoSize(640, 360)))
    }

    @Test
    fun bitrateFollowsTheNumberOfPixels() {
        assertEquals(6_000_000, videoBitrate(VideoSize(1920, 1080)))
        assertEquals(2_666_666, videoBitrate(VideoSize(1280, 720)))
        assertEquals(1_000_000, videoBitrate(VideoSize(320, 240)))
        assertEquals(8_000_000, videoBitrate(VideoSize(2048, 2048)))
    }
}
