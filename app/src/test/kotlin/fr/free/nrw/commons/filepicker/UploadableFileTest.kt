package fr.free.nrw.commons.filepicker

import android.content.ContentResolver
import android.content.Context
import android.database.MatrixCursor
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class UploadableFileTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    /**
     * The EXIF date string goes into the file page as it is, so it must use Western digits even
     * when the device language writes numbers differently
     */
    @Test
    fun getFileCreatedDateWritesExifDateWithWesternDigits() {
        val image = temporaryFolder.newFile("photo.jpg")
        File(SAMPLE_IMAGE).copyTo(image, overwrite = true)
        ExifInterface(image.absolutePath).apply {
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2023:11:07 10:30:00")
            saveAttributes()
        }

        val defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("bn"))
        try {
            val dateTime = UploadableFile(image).getFileCreatedDate(ApplicationProvider.getApplicationContext())

            assertEquals(UploadableFile.DateTimeWithSource.EXIF_SOURCE, dateTime?.source)
            assertEquals("2023-11-07", dateTime?.dateString)
        } finally {
            Locale.setDefault(defaultLocale)
        }
    }

    @Test
    fun getFileCreatedDateFallsBackWhenExifDateIsMalformed() {
        val image = temporaryFolder.newFile("bad-date.jpg")
        File(SAMPLE_IMAGE).copyTo(image, overwrite = true)
        ExifInterface(image.absolutePath).apply {
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "abcd:11:07 10:30:00")
            saveAttributes()
        }

        val dateTime = UploadableFile(image).getFileCreatedDate(ApplicationProvider.getApplicationContext())

        assertNotEquals(UploadableFile.DateTimeWithSource.EXIF_SOURCE, dateTime?.source)
    }

    @Test
    fun getFileCreatedDateIsNullWhenDateTakenIsEmpty() {
        assertNull(getFileCreatedDateWithDateTaken(null))
    }

    @Test
    fun getFileCreatedDateIsNullWhenDateTakenIsZero() {
        assertNull(getFileCreatedDateWithDateTaken(0L))
    }

    @Test
    fun getFileCreatedDateUsesDateTakenWhenSet() {
        val dateTime = getFileCreatedDateWithDateTaken(DATE_TAKEN)

        assertEquals(DATE_TAKEN, dateTime?.epochDate)
        assertEquals(UploadableFile.DateTimeWithSource.CP_SOURCE, dateTime?.source)
    }

    /** A video shared through MediaStore: no EXIF, and only a datetaken column */
    private fun getFileCreatedDateWithDateTaken(dateTaken: Long?): UploadableFile.DateTimeWithSource? {
        val video = temporaryFolder.newFile("video.webm")
        val contentUri = Uri.parse("content://media/external/video/media/1")
        val cursor = MatrixCursor(arrayOf("datetaken")).apply { addRow(arrayOf(dateTaken)) }
        val contentResolver = mock<ContentResolver>()
        whenever(contentResolver.query(contentUri, null, null, null, null)).thenReturn(cursor)
        val context = mock<Context>()
        whenever(context.contentResolver).thenReturn(contentResolver)

        return UploadableFile(contentUri, video).getFileCreatedDate(context)
    }

    private companion object {
        // 4 December 2026
        const val DATE_TAKEN = 1_796_400_000_000L
        const val SAMPLE_IMAGE = "src/test/resources/ImageTest/ok2.jpg"
    }
}
