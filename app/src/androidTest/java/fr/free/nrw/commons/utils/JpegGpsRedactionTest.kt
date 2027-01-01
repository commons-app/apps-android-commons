package fr.free.nrw.commons.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class JpegGpsRedactionTest {
    @Test
    fun locationPreferenceErasesStoredCoordinates() {
        checkRedaction { file ->
            RandomAccessFileExifWriter.redactTags(
                file,
                setOf(ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LONGITUDE),
            )
        }
    }

    @Test
    fun manualRemovalErasesStoredCoordinates() {
        checkRedaction(RandomAccessFileExifWriter::removeLocation)
    }

    private fun checkRedaction(remove: (File) -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File.createTempFile("location", ".jpg", context.cacheDir)
        try {
            file.outputStream().use {
                Bitmap
                    .createBitmap(32, 32, Bitmap.Config.ARGB_8888)
                    .compress(Bitmap.CompressFormat.JPEG, 95, it)
            }
            ExifInterface(file).apply {
                setLatLong(-12.34, 56.78)
                setAttribute(ExifInterface.TAG_MAKE, "Test camera")
                saveAttributes()
            }
            // Capture both offsets before redaction removes the GPS directory pointer.
            val original = ExifInterface(file)
            val offsets =
                listOf(ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LONGITUDE).map {
                    val range = requireNotNull(original.getAttributeRange(it))
                    assertEquals(24L, range[1])
                    range[0].toInt()
                }
            val before = file.readBytes()
            remove(file)

            val after = file.readBytes()
            assertEquals(before.size, after.size)
            for (offset in offsets) {
                assertArrayEquals(ByteArray(24), after.copyOfRange(offset, offset + 24))
            }
            val saved = ExifInterface(file)
            assertNull(saved.latLong)
            assertEquals("Test camera", saved.getAttribute(ExifInterface.TAG_MAKE))
            assertEquals(32, BitmapFactory.decodeFile(file.path).width)
        } finally {
            file.delete()
        }
    }
}
