package fr.free.nrw.commons.upload.conversion

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.location.LatLng
import fr.free.nrw.commons.upload.ImageCoordinates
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
class SourceVideoMetadataTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun aLocationIsRead() {
        val location = parseIso6709Location("+6.5244+003.3792/")

        assertEquals(6.5244, location!!.latitude, 0.0)
        assertEquals(3.3792, location.longitude, 0.0)
    }

    @Test
    fun aLocationWithAnAltitudeIsRead() {
        val location = parseIso6709Location("+37.4219-122.0840+010.000/")

        assertEquals(37.4219, location!!.latitude, 0.0)
        assertEquals(-122.084, location.longitude, 0.0)
    }

    @Test
    fun noLocationGivesNothing() {
        assertNull(parseIso6709Location(null))
        assertNull(parseIso6709Location(""))
        assertNull(parseIso6709Location("not a location"))
    }

    @Test
    fun aLocationAtZeroZeroIsIgnored() {
        // Phones write 0,0 when they had no location
        assertNull(parseIso6709Location("+0.0000+000.0000/"))
    }

    @Test
    fun aLocationOutOfRangeIsIgnored() {
        assertNull(parseIso6709Location("+95.0000+003.3792/"))
        assertNull(parseIso6709Location("+6.5244+190.0000/"))
    }

    @Test
    fun theDateAndLocationOfAVideoAreRead() {
        val uri = Uri.parse("content://com.example.files/VID_20261221_135716.mp4")
        val source = DataSource.toDataSource(context, uri)
        ShadowMediaMetadataRetriever.addMetadata(
            source,
            MediaMetadataRetriever.METADATA_KEY_DATE,
            "20261221T135716.000Z",
        )
        ShadowMediaMetadataRetriever.addMetadata(
            source,
            MediaMetadataRetriever.METADATA_KEY_LOCATION,
            "+6.5244+003.3792/",
        )

        val metadata = readSourceVideoMetadata(context, uri)

        assertEquals("2026-12-21", metadata.date?.dateString)
        assertEquals(6.5244, metadata.location!!.latitude, 0.0)
    }

    @Test
    fun aVideoThatCantBeReadGivesNothingInsteadOfACrash() {
        val uri = Uri.parse("content://com.example.files/broken.mp4")
        ShadowMediaMetadataRetriever.addException(DataSource.toDataSource(context, uri), RuntimeException())

        val metadata = readSourceVideoMetadata(context, uri)

        assertNull(metadata.date)
        assertNull(metadata.location)
    }

    @Test
    fun coordinatesCanBeMadeFromALocation() {
        val coordinates = ImageCoordinates(LatLng(6.5244, 3.3792, 0f))

        assertTrue(coordinates.imageCoordsExists)
        assertEquals("6.524400|3.379200", coordinates.decimalCoords)
    }

    @Test
    fun noCoordinatesAreMadeFromZeroZero() {
        val coordinates = ImageCoordinates(LatLng(0.0, 0.0, 0f))

        assertFalse(coordinates.imageCoordsExists)
        assertNull(coordinates.decimalCoords)
    }
}
