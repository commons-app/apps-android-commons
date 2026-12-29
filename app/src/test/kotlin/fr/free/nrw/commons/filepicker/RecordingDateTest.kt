package fr.free.nrw.commons.filepicker

import android.media.MediaMetadataRetriever
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.filepicker.UploadableFile.DateTimeWithSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class RecordingDateTest {
    @Test
    fun theDateInsideASoundIsRead() {
        val path = "/storage/emulated/0/Download/tagged.ogg"
        ShadowMediaMetadataRetriever.addMetadata(path, MediaMetadataRetriever.METADATA_KEY_DATE, "2025-03-01")

        assertEquals("2025-03-01", readRecordingDate(path)?.dateString)
    }

    @Test
    fun aBrokenFileGivesNoDateInsteadOfACrash() {
        // A broken .wav made Android throw "setDataSource failed" and crashed the upload screen
        val path = "/storage/emulated/0/Download/broken.wav"
        ShadowMediaMetadataRetriever.addException(DataSource.toDataSource(path), RuntimeException())

        assertNull(readRecordingDate(path))
    }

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
    fun anMp4WithNoDateGivesNothing() {
        // What Android gives for an MP4 whose date was left empty
        assertNull(parseRecordingDate("19040101T000000.000Z"))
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
