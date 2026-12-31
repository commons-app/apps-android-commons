package fr.free.nrw.commons.upload.conversion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrimRangeTest {
    private val trim = TrimRange(2_000_000L, 5_000_000L)

    // 16-bit stereo at 1 kHz: one frame of 4 bytes per millisecond
    private val rate = 1_000
    private val stereoFrame = 4

    @Test
    fun keepsTheStartButNotTheEnd() {
        assertTrue(2_000_000L in trim)
        assertTrue(4_999_999L in trim)
        assertFalse(1_999_999L in trim)
        assertFalse(5_000_000L in trim)
    }

    @Test
    fun endPastTheVideoIsCutToItsLength() {
        assertEquals(TrimRange(2_000_000L, 4_000_000L), trim.within(4_000_000L))
    }

    @Test
    fun negativeStartBecomesZero() {
        assertEquals(TrimRange(0L, 3_000_000L), TrimRange(-500L, 3_000_000L).within(9_000_000L))
    }

    @Test
    fun aRangeShorterThanTheMinimumIsRefused() {
        assertNull(TrimRange(1_000_000L, 1_999_999L).within(9_000_000L))
        assertNull(trim.within(2_500_000L))
        assertNull(TrimRange(5_000_000L, 2_000_000L).within(9_000_000L))
    }

    @Test
    fun anUnknownVideoLengthKeepsTheRange() {
        assertEquals(trim, trim.within(0L))
    }

    @Test
    fun timesAreCountedFromTheStartOfTheTrim() {
        // Sound that started 20 ms after the picture still does
        assertEquals(0L, trim.outputTimeUs(2_000_000L))
        assertEquals(20_000L, trim.outputTimeUs(2_020_000L))
        assertEquals(0L, trim.outputTimeUs(1_900_000L))
    }

    @Test
    fun timesStayWithoutATrim() {
        val whole: TrimRange? = null

        assertEquals(1_234L, whole.outputTimeUs(1_234L))
    }

    @Test
    fun soundStaysWholeWithoutATrim() {
        assertEquals(PcmSlice(0, 400, 7_000L), slicePcm(null, 400, 7_000L, rate, stereoFrame))
    }

    @Test
    fun soundIsCutAtTheStart() {
        // The chunk runs from 1.95 s to 2.05 s
        assertEquals(PcmSlice(200, 200, 0L), slicePcm(trim, 400, 1_950_000L, rate, stereoFrame))
    }

    @Test
    fun soundIsCutAtTheEnd() {
        assertEquals(PcmSlice(0, 200, 2_950_000L), slicePcm(trim, 400, 4_950_000L, rate, stereoFrame))
    }

    @Test
    fun aCutBetweenTwoFramesMovesToTheNextOne() {
        val slice = slicePcm(trim, 400, 1_999_500L, rate, stereoFrame)

        assertEquals(PcmSlice(4, 396, 500L), slice)
    }

    @Test
    fun soundOutsideTheTrimIsDropped() {
        assertNull(slicePcm(trim, 400, 1_000_000L, rate, stereoFrame))
        assertNull(slicePcm(trim, 400, 5_000_000L, rate, stereoFrame))
    }
}
