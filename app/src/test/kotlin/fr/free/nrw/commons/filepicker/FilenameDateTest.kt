package fr.free.nrw.commons.filepicker

import fr.free.nrw.commons.filepicker.UploadableFile.DateTimeWithSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class FilenameDateTest {
    private val now = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse("2026-12-18")!!

    private fun dayOf(fileName: String?) = parseFilenameDate(fileName, now)?.dateString

    @Test
    fun aPhoneVideoNameGivesItsDay() {
        val date = parseFilenameDate("VID_20261218_141505.webm", now)

        assertEquals("2026-12-18", date?.dateString)
        assertEquals(DateTimeWithSource.FILENAME_SOURCE, date?.source)
    }

    @Test
    fun cameraAndRecorderNamesGiveTheirDay() {
        assertEquals("2025-03-01", dayOf("IMG_20250301_100000.jpg"))
        assertEquals("2025-03-01", dayOf("PXL_20250301_100000123.webm"))
        assertEquals("2025-03-01", dayOf("20250301_100000.jpg"))
        assertEquals("2025-03-01", dayOf("Recording_20250301_100000.ogg"))
        assertEquals("2025-03-01", dayOf("Screenrecorder-20250301-100000.webm"))
        assertEquals("2025-03-01", dayOf("vid_20250301_100000.webm"))
    }

    @Test
    fun renamedFilesGiveNothing() {
        assertNull(dayOf("my holiday.webm"))
        assertNull(dayOf("lecture_2019_part2.webm"))
        assertNull(dayOf("edited_20250301_100000.webm"))
        assertNull(dayOf("3f2a9c1e-8b7d-4a51-9e0f-2c6d1b7a4e90.webm"))
    }

    @Test
    fun aNameWithoutATimeGivesNothing() {
        // WhatsApp names carry the day the file was received, not recorded
        assertNull(dayOf("VID-20250301-WA0001.mp4"))
        assertNull(dayOf("IMG_20250301.jpg"))
    }

    @Test
    fun anImpossibleOrFutureDayGivesNothing() {
        assertNull(dayOf("VID_20250230_100000.webm"))
        assertNull(dayOf("VID_20270101_100000.webm"))
    }

    @Test
    fun aDayFromAResetClockGivesNothing() {
        // The same 1970 date that #7585 keeps off file pages
        assertNull(dayOf("VID_19700101_000000.webm"))
        assertNull(dayOf("IMG_19991231_235959.jpg"))
        assertEquals("2000-01-01", dayOf("IMG_20000101_000000.jpg"))
    }

    @Test
    fun aLeapDayIsReadOnlyInALeapYear() {
        assertEquals("2024-02-29", dayOf("VID_20240229_100000.webm"))
        assertNull(dayOf("VID_20230229_100000.webm"))
    }

    @Test
    fun noNameGivesNothing() {
        assertNull(dayOf(null))
        assertNull(dayOf(""))
    }
}
