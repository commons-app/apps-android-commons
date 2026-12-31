package fr.free.nrw.commons.filepicker

import android.content.ContentResolver
import android.content.Context
import android.database.MatrixCursor
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.anyOrNull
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
    fun getFileCreatedDateFallsBackWhenExifDateIsTooShort() {
        val image = temporaryFolder.newFile("short-date.jpg")
        File(SAMPLE_IMAGE).copyTo(image, overwrite = true)
        ExifInterface(image.absolutePath).apply {
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2023")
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

    @Test
    fun getFileCreatedDateUsesTheFileNameWhenNothingElseHasADate() {
        val dateTime = getFileCreatedDateWithDateTaken(null, "VID_20250415_101500.webm")

        assertEquals(UploadableFile.DateTimeWithSource.FILENAME_SOURCE, dateTime?.source)
        assertEquals("2025-04-15", dateTime?.dateString)
    }

    @Test
    fun getFileCreatedDatePrefersTheMediaListToTheFileName() {
        val dateTime = getFileCreatedDateWithDateTaken(DATE_TAKEN, "VID_20250415_101500.webm")

        assertEquals(UploadableFile.DateTimeWithSource.CP_SOURCE, dateTime?.source)
        assertEquals(DATE_TAKEN, dateTime?.epochDate)
    }

    @Test
    fun getFileCreatedDateIsNullWhenTheFileNameHasNoDate() {
        assertNull(getFileCreatedDateWithDateTaken(null, "my holiday.webm"))
    }

    @Test
    fun originalFileNameIsTheNameShownByThePhone() {
        val contentUri = Uri.parse("content://media/external/video/media/1")

        assertEquals(
            "VID_20250415_101500.webm",
            originalFileName(contextWith(null, "VID_20250415_101500.webm"), contentUri),
        )
    }

    @Test
    fun originalFileNameFallsBackToThePathWhenThePhoneGivesNoName() {
        val fileUri = Uri.parse("file:///storage/emulated/0/DCIM/Camera/VID_20250415_101500.webm")

        assertEquals("VID_20250415_101500.webm", originalFileName(contextWith(null, null), fileUri))
    }

    @Test
    fun originalFileNameFallsBackToThePathWhenThePhoneRefuses() {
        val fileUri = Uri.parse("file:///storage/emulated/0/DCIM/Camera/VID_20250415_101500.webm")
        val contentResolver = mock<ContentResolver>()
        whenever(contentResolver.query(any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull()))
            .thenThrow(SecurityException("no access"))
        val context = mock<Context>()
        whenever(context.contentResolver).thenReturn(contentResolver)

        assertEquals("VID_20250415_101500.webm", originalFileName(context, fileUri))
    }

    /** A video shared through MediaStore: no EXIF, only a datetaken column, and its shown name */
    private fun getFileCreatedDateWithDateTaken(
        dateTaken: Long?,
        displayName: String? = null,
    ): UploadableFile.DateTimeWithSource? {
        // The app uploads a copy with a random name, like PickedFiles does
        val video = temporaryFolder.newFile("3f2a9c1e.webm")
        val contentUri = Uri.parse("content://media/external/video/media/1")

        return UploadableFile(contentUri, video).getFileCreatedDate(contextWith(dateTaken, displayName))
    }

    /** The phone's media list: datetaken for a full query, the shown name when only that is asked */
    private fun contextWith(
        dateTaken: Long?,
        displayName: String?,
    ): Context {
        val contentResolver = mock<ContentResolver>()
        whenever(contentResolver.query(any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull()))
            .thenAnswer {
                val projection = it.getArgument<Array<String>?>(1)
                when {
                    projection == null ->
                        MatrixCursor(arrayOf("datetaken")).apply { addRow(arrayOf(dateTaken)) }
                    displayName == null -> null
                    else ->
                        MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf(displayName)) }
                }
            }
        val context = mock<Context>()
        whenever(context.contentResolver).thenReturn(contentResolver)
        return context
    }

    private companion object {
        // 4 December 2026
        const val DATE_TAKEN = 1_796_400_000_000L
        const val SAMPLE_IMAGE = "src/test/resources/ImageTest/ok2.jpg"
    }
}
