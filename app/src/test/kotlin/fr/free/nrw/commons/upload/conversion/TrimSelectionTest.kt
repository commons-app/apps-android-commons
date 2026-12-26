package fr.free.nrw.commons.upload.conversion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrimSelectionTest {
    @Test
    fun onlyVideosOfTheMinimumLengthCanBeTrimmed() {
        assertFalse(canTrim(null))
        assertFalse(canTrim(0L))
        assertFalse(canTrim(999L))
        assertTrue(canTrim(1_000L))
    }

    @Test
    fun thumbsStartAtTheEndsWithoutATrim() {
        assertEquals(listOf(0f, 4_000f), sliderValues(null, 4_000L))
    }

    @Test
    fun thumbsStartAtTheEarlierTrim() {
        assertEquals(listOf(1_000f, 3_000f), sliderValues(TrimRange(1_000_000L, 3_000_000L), 4_000L))
    }

    @Test
    fun aTrimThatNoLongerFitsIsDropped() {
        assertEquals(listOf(0f, 4_000f), sliderValues(TrimRange(3_500_000L, 9_000_000L), 4_000L))
    }

    @Test
    fun keepingEverythingIsNoTrim() {
        assertNull(selectedTrim(0f, 4_000f, 4_000L))
    }

    @Test
    fun aPartIsATrim() {
        assertEquals(TrimRange(1_000_000L, 3_000_000L), selectedTrim(1_000f, 3_000f, 4_000L))
    }

    @Test
    fun roundingNeverGoesBelowTheMinimum() {
        assertEquals(TrimRange(1_234_000L, 2_234_000L), selectedTrim(1_234.5f, 2_234.4f, 4_000L))
    }

    @Test
    fun theVideoTrackLengthWinsOverTheFileLength() {
        assertEquals(16_999L, trimmableDurationMs(16_999_600L, 17_400L))
    }

    @Test
    fun theFileLengthIsUsedWhenTheTrackHasNone() {
        assertEquals(17_400L, trimmableDurationMs(0L, 17_400L))
        assertNull(trimmableDurationMs(0L, null))
    }

    @Test
    fun theLastSecondFitsTheVideoTrack() {
        val videoUs = 16_999_600L
        val max = trimmableDurationMs(videoUs, 17_400L)!!

        val trim = selectedTrim((max - MIN_TRIM_MS).toFloat(), max.toFloat(), max)!!

        assertEquals(trim, trim.within(videoUs))
    }

    @Test
    fun timesRoundLikeThePlayer() {
        assertEquals(10L, shownSeconds(10_499L))
        assertEquals(11L, shownSeconds(10_500L))
    }
}
