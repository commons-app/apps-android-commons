package fr.free.nrw.commons.upload.conversion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversionProgressTest {
    private val duration = 15_600_000L

    @Test
    fun soundThatFallsBehindHoldsTheProgressBack() {
        // The picture is done a third of the way through, while the sound is at 5.2 s of 15.6 s
        assertEquals(33, convertedPercent(duration, pictureUs = duration, soundUs = 5_200_000L))
    }

    @Test
    fun pictureThatFallsBehindHoldsTheProgressBack() {
        assertEquals(25, convertedPercent(duration, pictureUs = 3_900_000L, soundUs = 7_800_000L))
    }

    @Test
    fun aVideoWithoutSoundFollowsThePicture() {
        assertEquals(50, convertedPercent(duration, pictureUs = 7_800_000L, soundUs = null))
    }

    @Test
    fun aFinishedPictureAndSoundStayBelowOneHundred() {
        assertEquals(99, convertedPercent(duration, pictureUs = duration, soundUs = duration))
    }

    @Test
    fun aPositionPastTheEndStaysBelowOneHundred() {
        assertEquals(99, convertedPercent(duration, pictureUs = duration + 40_000L, soundUs = null))
    }

    @Test
    fun anUnknownLengthGivesNoProgress() {
        assertNull(convertedPercent(0L, pictureUs = 1_000_000L, soundUs = 1_000_000L))
    }
}
