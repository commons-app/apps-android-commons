package fr.free.nrw.commons.utils

import androidx.exifinterface.media.ExifInterface
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Unit tests for [RandomAccessFileExifWriter].
 */
class RandomAccessFileExifWriterTest {

    private val sampleImagePath = "src/test/resources/ImageTest/dark1.jpg"
    private lateinit var testFile: File

    @Before
    fun setUp() {
        val sampleFile = File(sampleImagePath)
        testFile = File.createTempFile("exif_test_", ".jpg")
        sampleFile.copyTo(testFile, overwrite = true)
    }

    @After
    fun tearDown() {
        if (::testFile.isInitialized && testFile.exists()) {
            testFile.delete()
        }
    }

    @Test
    fun `writeTag updates orientation`() {
        RandomAccessFileExifWriter.writeTag(
            testFile, ExifInterface.TAG_ORIENTATION, "6"
        )
        val after = ExifInterface(testFile.absolutePath)
        assertEquals("6", after.getAttribute(ExifInterface.TAG_ORIENTATION))
    }

    @Test
    fun `writeTag removes a tag when value is null`() {
        // Write a tag first to ensure it's set
        RandomAccessFileExifWriter.writeTag(
            testFile, ExifInterface.TAG_ORIENTATION, "6"
        )
        RandomAccessFileExifWriter.writeTag(
            testFile, ExifInterface.TAG_SOFTWARE, "TestSoftware"
        )
        val before = ExifInterface(testFile.absolutePath)
        assertEquals("6", before.getAttribute(ExifInterface.TAG_ORIENTATION))
        assertEquals("TestSoftware", before.getAttribute(ExifInterface.TAG_SOFTWARE))

        // Remove tag by passing null (resets orientation to 1 / normal, software becomes null)
        RandomAccessFileExifWriter.writeTag(
            testFile, ExifInterface.TAG_ORIENTATION, null
        )
        RandomAccessFileExifWriter.writeTag(
            testFile, ExifInterface.TAG_SOFTWARE, null
        )
        val after = ExifInterface(testFile.absolutePath)
        assertEquals("1", after.getAttribute(ExifInterface.TAG_ORIENTATION))
        assertNull(after.getAttribute(ExifInterface.TAG_SOFTWARE))
    }

    @Test
    fun `writeTag does nothing on non-existent file`() {
        val fake = File("src/test/resources/non_existent_file.jpg")
        RandomAccessFileExifWriter.writeTag(fake, ExifInterface.TAG_ORIENTATION, "1")
    }

    @Test
    fun `writeTag does nothing for unknown tag name`() {
        RandomAccessFileExifWriter.writeTag(testFile, "UnknownTagName", "123")
    }

    @Test
    fun `writeTags updates multiple tags at once`() {
        RandomAccessFileExifWriter.writeTags(
            testFile, mapOf(
                ExifInterface.TAG_ORIENTATION to "3",
                ExifInterface.TAG_SOFTWARE to "TestSoftware"
            )
        )

        val after = ExifInterface(testFile.absolutePath)
        assertEquals("3", after.getAttribute(ExifInterface.TAG_ORIENTATION))
        assertEquals("TestSoftware", after.getAttribute(ExifInterface.TAG_SOFTWARE))
    }

    @Test
    fun `writeTags with empty map does nothing`() {
        val sizeBefore = testFile.length()
        RandomAccessFileExifWriter.writeTags(testFile, emptyMap())
        assertEquals(sizeBefore, testFile.length())
    }

    @Test
    fun `removeLocation strips GPS tags`() {
        // Set a GPS tag first
        RandomAccessFileExifWriter.writeTag(
            testFile, ExifInterface.TAG_GPS_LATITUDE_REF, "N"
        )
        val before = ExifInterface(testFile.absolutePath)
        assertNotNull(before.getAttribute(ExifInterface.TAG_GPS_LATITUDE_REF))

        // Remove location
        RandomAccessFileExifWriter.removeLocation(testFile)

        val after = ExifInterface(testFile.absolutePath)
        assertNull(after.getAttribute(ExifInterface.TAG_GPS_LATITUDE_REF))
    }

    @Test
    fun `redactTags removes specified tags`() {
        RandomAccessFileExifWriter.writeTags(
            testFile, mapOf(
                ExifInterface.TAG_ORIENTATION to "6",
                ExifInterface.TAG_SOFTWARE to "TestSoftware"
            )
        )

        RandomAccessFileExifWriter.redactTags(
            testFile, setOf(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.TAG_SOFTWARE
            )
        )

        val after = ExifInterface(testFile.absolutePath)
        assertEquals("1", after.getAttribute(ExifInterface.TAG_ORIENTATION))
        assertNull(after.getAttribute(ExifInterface.TAG_SOFTWARE))
    }

    @Test
    fun `copyExif copies tags from ExifInterface to destination file`() {
        val sampleFile = File(sampleImagePath)
        val dstFile = File.createTempFile("exif_dst_", ".jpg")
        try {
            sampleFile.copyTo(dstFile, overwrite = true)

            // Set tag on source file
            RandomAccessFileExifWriter.writeTag(
                testFile, ExifInterface.TAG_ORIENTATION, "6"
            )

            val srcExif = ExifInterface(testFile.absolutePath)
            RandomAccessFileExifWriter.copyExif(srcExif, dstFile)

            val dstExif = ExifInterface(dstFile.absolutePath)
            assertEquals("6", dstExif.getAttribute(ExifInterface.TAG_ORIENTATION))
        } finally {
            dstFile.delete()
        }
    }

    @Test
    fun `redactTags throws ExifRedactionException when external value offset is outside EXIF segment`() {
        val damagedFile = File.createTempFile("exif_damaged_", ".jpg")
        try {
            // Minimal JPEG with APP1 EXIF header and 1 IFD0 entry (TAG_SOFTWARE = 0x0131)
            // whose 10-byte value offset points past the end of the EXIF segment.
            val tiffPayload = ByteBuffer.allocate(8 + 2 + 12 + 4).order(ByteOrder.BIG_ENDIAN).apply {
                putShort(0x4D4D.toShort()) // "MM" big-endian TIFF
                putShort(42)
                putInt(8) // IFD0 offset
                putShort(1) // 1 entry
                putShort(0x0131.toShort()) // TAG_SOFTWARE
                putShort(2) // ASCII
                putInt(10) // count = 10 (> 4 bytes, external offset)
                putInt(0x7FFF) // offset outside EXIF segment
                putInt(0) // next IFD
            }.array()
            val app1Length = 2 + 6 + tiffPayload.size
            val jpeg = ByteBuffer.allocate(2 + 2 + app1Length + 2).order(ByteOrder.BIG_ENDIAN).apply {
                putShort(0xFFD8.toShort()) // SOI
                putShort(0xFFE1.toShort()) // APP1
                putShort(app1Length.toShort())
                put("Exif\u0000\u0000".toByteArray(Charsets.US_ASCII))
                put(tiffPayload)
                putShort(0xFFD9.toShort()) // EOI
            }.array()
            damagedFile.writeBytes(jpeg)

            assertThrows(ExifRedactionException::class.java) {
                RandomAccessFileExifWriter.redactTags(damagedFile, setOf(ExifInterface.TAG_SOFTWARE))
            }
        } finally {
            damagedFile.delete()
        }
    }
}
