package fr.free.nrw.commons.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class PngExifRedactionTest {
    @Test
    fun redactTagsRemovesCoordinatesFromSavedPng() {
        checkRemoval { file ->
            RandomAccessFileExifWriter.redactTags(
                file,
                setOf(ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LONGITUDE),
            )
        }
    }

    @Test
    fun removeLocationRemovesCoordinatesFromSavedPng() {
        checkRemoval(RandomAccessFileExifWriter::removeLocation)
    }

    private fun checkRemoval(remove: (File) -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File.createTempFile("gps", ".png", context.cacheDir)
        try {
            file.outputStream().use {
                Bitmap
                    .createBitmap(16, 16, Bitmap.Config.ARGB_8888)
                    .compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            ExifInterface(file).apply {
                setLatLong(12.34, 56.78)
                setAttribute(ExifInterface.TAG_MAKE, "Test camera")
                saveAttributes()
            }
            assertNotNull(ExifInterface(file).latLong)

            remove(file)

            val saved = ExifInterface(file)
            assertNull(saved.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
            assertNull(saved.getAttribute(ExifInterface.TAG_GPS_LONGITUDE))
            assertEquals("Test camera", saved.getAttribute(ExifInterface.TAG_MAKE))
            assertNotNull(BitmapFactory.decodeFile(file.path))
        } finally {
            file.delete()
        }
    }
}
