package fr.free.nrw.commons.utils

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.upload.FileSignatureTest.Companion.MP3_START
import fr.free.nrw.commons.upload.FileSignatureTest.Companion.REAL_FILE_STARTS
import fr.free.nrw.commons.upload.FileUtils
import fr.free.nrw.commons.upload.FileUtilsWrapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

class FileUtilsTest {
    @Test
    fun deleteFile() {
        val file = File.createTempFile("testfile", "")
        file.writeText("Hello, World")

        assertEquals(true, file.exists())
        assertEquals(true, FileUtils.deleteFile(file))
        assertEquals(false, file.exists())
    }

    @Test
    fun testSHA1() {
        val fileUtilsWrapper = FileUtilsWrapper(mock())

        assertEquals(
            "907d14fb3af2b0d4f18c2d46abe8aedce17367bd",
            fileUtilsWrapper.getSHA1("Hello, World".byteInputStream()),
        )

        assertEquals(
            "8b971da6347bd126872ea2f4f8d394e70c74073a",
            fileUtilsWrapper.getSHA1("apps-android-commons".byteInputStream()),
        )

        assertEquals(
            "e9d30f5a3a82792b9d79c258366bd53207ceaeb3",
            fileUtilsWrapper.getSHA1("domdomegg was here".byteInputStream()),
        )

        assertEquals(
            "96e733a3e59261c0621ba99be5bd10bb21abe53e",
            fileUtilsWrapper.getSHA1(
                (
                    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQV" +
                        "R42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
                ).byteInputStream(),
            ),
        )
    }

    @Test
    fun isSupportedFileTypeAcceptsHeic() {
        assertEquals(true, isSupportedFileType("image/heic"))
    }

    @Test
    fun isSupportedFileTypeAcceptsHeif() {
        assertEquals(true, isSupportedFileType("image/heif"))
    }

    @Test
    fun isSupportedFileTypeRejectsRaw() {
        assertEquals(false, isSupportedFileType("image/x-adobe-dng"))
    }

    @Test
    fun isSupportedFileTypeAcceptsAudioAndVideoFormats() {
        val types =
            listOf(
                "audio/ogg",
                "application/ogg",
                "audio/flac",
                "application/x-flac",
                "audio/x-wav",
                "audio/wav",
                "audio/midi",
                "video/ogg",
                "video/webm",
                "video/mpeg",
            )
        types.forEach { assertEquals(it, true, isSupportedFileType(it, REAL_FILE_STARTS.getValue(it))) }
    }

    @Test
    fun isSupportedFileTypeRejectsMp3Mp4AndM4a() {
        // Commons accepts MP3 only from Autopatrol users, and does not allow .mp4 or .m4a files
        listOf("audio/mpeg", "video/mp4", "audio/mp4").forEach {
            assertEquals(it, false, isSupportedFileType(it))
        }
    }

    @Test
    fun isSupportedFileTypeRejectsMp3RenamedToOgg() {
        assertEquals(false, isSupportedFileType("audio/ogg", MP3_START))
    }

    @Test
    fun testReadFromResource() {
        val content = FileUtils.readFromResource("/queries/places_query.rq")

        assertTrue(content.isNotEmpty())
    }

    @Test
    fun testReadFromResourceReturnsEmptyContentForMissingResource() {
        assertEquals("", FileUtils.readFromResource("/queries/missing.rq"))
    }

    @Test
    fun getSHA1ReturnsEmptyTextWhenReadingFails() {
        val brokenStream =
            object : InputStream() {
                override fun read(): Int = throw IOException("broken")
            }
        assertEquals("", FileUtils.getSHA1(brokenStream))
    }

    private fun isSupportedFileType(
        mimeType: String,
        firstBytes: ByteArray = ByteArray(0),
    ): Boolean {
        val uri = mock<Uri>()
        whenever(uri.scheme).thenReturn(ContentResolver.SCHEME_CONTENT)
        val contentResolver = mock<ContentResolver>()
        whenever(contentResolver.getType(uri)).thenReturn(mimeType)
        whenever(contentResolver.openInputStream(uri)).thenReturn(ByteArrayInputStream(firstBytes))
        val context = mock<Context>()
        whenever(context.contentResolver).thenReturn(contentResolver)
        return FileUtils.isSupportedFileType(context, uri)
    }
}
