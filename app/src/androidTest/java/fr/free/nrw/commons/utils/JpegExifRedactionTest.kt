package fr.free.nrw.commons.utils

import android.content.Context
import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.io.IOException

class JpegExifRedactionTest {
    @Test
    fun redactTagsErasesExternalValuesAndPreservesLocation() {
        val textTags =
            listOf(
                ExifInterface.TAG_MAKE,
                ExifInterface.TAG_MODEL,
                ExifInterface.TAG_LENS_MAKE,
                ExifInterface.TAG_LENS_MODEL,
                ExifInterface.TAG_SOFTWARE,
                ExifInterface.TAG_ARTIST,
                ExifInterface.TAG_CAMERA_OWNER_NAME,
                ExifInterface.TAG_COPYRIGHT,
                ExifInterface.TAG_BODY_SERIAL_NUMBER,
                ExifInterface.TAG_LENS_SERIAL_NUMBER,
            )
        val tags = textTags + ExifInterface.TAG_LENS_SPECIFICATION
        withFixture { file ->
            val original = ExifInterface(file)
            // TIFF payload offsets in the fixture, independent of the reader's tag support.
            val offsets = listOf(128, 144, 350, 366, 160, 176, 286, 192, 302, 382, 318)
            val before = file.readBytes()

            RandomAccessFileExifWriter.redactTags(file, tags.toSet())

            val saved = ExifInterface(file)
            val after = file.readBytes()
            assertEquals(before.size, after.size)
            for ((index, tag) in tags.withIndex()) {
                val start = offsets[index]
                val length = if (tag == ExifInterface.TAG_LENS_SPECIFICATION) 32 else 16
                assertFalse(tag, before.copyOfRange(start, start + length).all { it == 0.toByte() })
                assertArrayEquals(tag, ByteArray(length), after.copyOfRange(start, start + length))
                assertNull(tag, saved.getAttribute(tag))
            }
            assertArrayEquals(original.latLong, saved.latLong, 0.000001)
            assertEquals(32, BitmapFactory.decodeFile(file.path).width)
        }
    }

    @Test
    fun removingAuthorKeepsSerialNumbersAndCopyright() {
        withFixture { file ->
            val author = setOf(ExifInterface.TAG_ARTIST, ExifInterface.TAG_CAMERA_OWNER_NAME)
            RandomAccessFileExifWriter.redactTags(file, author)
            val saved = ExifInterface(file)
            assertEquals("Private-value-7", saved.getAttribute(ExifInterface.TAG_COPYRIGHT))
            assertEquals("Private-value-8", saved.getAttribute(ExifInterface.TAG_BODY_SERIAL_NUMBER))
            val raw = file.readBytes().toString(Charsets.ISO_8859_1)
            assertFalse(raw.contains("Private-value-5"))
            assertFalse(raw.contains("Private-value-6"))
        }
    }

    @Test
    fun invalidOffsetDoesNotOverwriteImageData() {
        withFixture { file ->
            val bytes = file.readBytes()
            // Big-endian TIFF starts at byte 30. Point Make at the last 16 bytes of the JPEG.
            val buffer = java.nio.ByteBuffer.wrap(bytes)
            val tiffBase = 30
            val entry = tiffBase + buffer.getInt(tiffBase + 4) + 2
            assertEquals(0x010F, buffer.getShort(entry).toInt())
            buffer.putInt(entry + 8, bytes.size - 16 - tiffBase)
            file.writeBytes(bytes)

            assertThrows(IOException::class.java) {
                RandomAccessFileExifWriter.redactTags(file, setOf(ExifInterface.TAG_MAKE))
            }
            assertArrayEquals(bytes, file.readBytes())
        }
    }

    private fun withFixture(check: (File) -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File.createTempFile("metadata", ".jpg", context.cacheDir)
        try {
            val assets = InstrumentationRegistry.getInstrumentation().context.assets
            assets.open("jpeg-private-tags.jpg").use { source ->
                file.outputStream().use { source.copyTo(it) }
            }
            check(file)
        } finally {
            file.delete()
        }
    }
}
