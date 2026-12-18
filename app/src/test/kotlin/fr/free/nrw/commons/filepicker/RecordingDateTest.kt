package fr.free.nrw.commons.filepicker

import fr.free.nrw.commons.filepicker.UploadableFile.DateTimeWithSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingDateTest {
    @Test
    fun aDateTagGivesTheDay() {
        val date = parseRecordingDate("2025-03-01")

        assertEquals("2025-03-01", date?.dateString)
        assertEquals(DateTimeWithSource.RECORDING_SOURCE, date?.source)
    }

    @Test
    fun aTimestampGivesItsDay() {
        assertEquals("2025-03-01", parseRecordingDate("20250301T100000.000Z")?.dateString)
    }

    @Test
    fun aDateWithATimeGivesItsDay() {
        assertEquals("2025-03-01", parseRecordingDate("2025-03-01T10:00:00Z")?.dateString)
    }

    @Test
    fun noDateGivesNothing() {
        assertNull(parseRecordingDate(null))
        assertNull(parseRecordingDate(""))
        assertNull(parseRecordingDate("   "))
    }

    @Test
    fun aYearAloneGivesNothing() {
        // Only a whole day can be written on the file page, as for photos
        assertNull(parseRecordingDate("2025"))
    }

    @Test
    fun anImpossibleDayGivesNothing() {
        assertNull(parseRecordingDate("2025-02-30"))
        assertNull(parseRecordingDate("not a date"))
    }

    @Test
    fun onlySoundsAndVideosHaveARecordingDate() {
        assertTrue(isAudioOrVideo("audio/ogg"))
        assertTrue(isAudioOrVideo("video/webm"))
        assertTrue(isAudioOrVideo("application/ogg"))
        assertFalse(isAudioOrVideo("image/jpeg"))
        assertFalse(isAudioOrVideo(null))
    }
}
