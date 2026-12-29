package fr.free.nrw.commons.nearby

import fr.free.nrw.commons.location.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Unit tests for the in-memory 50 m duplicate-place check on the Nearby map. */
class NearbyDuplicateCheckerTest {
    private fun placeAt(
        name: String,
        lat: Double,
        lon: Double,
    ): Place =
        Place().apply {
            this.name = name
            this.location = LatLng(lat, lon, 0f)
        }

    @Test
    fun `returns closest place within 50 meters`() {
        val near = placeAt("Near theatre", 35.6581, 139.7016) // ~11 m north
        val closer = placeAt("Closer cafe", 35.65805, 139.7016) // ~5.5 m north
        val far = placeAt("Far station", 35.6600, 139.7016) // ~222 m north

        val found = findNearbyDuplicatePlace(35.6580, 139.7016, listOf(near, far, closer))
        assertEquals("Closer cafe", found?.name)
    }

    @Test
    fun `returns null when all places are farther than 50 meters`() {
        val far = placeAt("Far station", 35.6590, 139.7016) // ~111 m north
        val found = findNearbyDuplicatePlace(35.6580, 139.7016, listOf(far))
        assertNull(found)
    }

    @Test
    fun `ignores places without location`() {
        val noLocation = Place().apply { name = "Unknown" }
        val found = findNearbyDuplicatePlace(35.6580, 139.7016, listOf(noLocation))
        assertNull(found)
    }
}
