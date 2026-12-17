package fr.free.nrw.commons.nearby.model

import fr.free.nrw.commons.location.LatLng
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for [NearbyQueryParams.resolveSearchBounds].
 */
class NearbyQueryParamsTest {
    @Test
    fun `resolveSearchBounds uses fallback delta when both screen corners are zero`() {
        val current = LatLng(10.0, 20.0, 0f)
        val zero = LatLng(0.0, 0.0, 0f)

        val (topRight, bottomLeft) =
            NearbyQueryParams.resolveSearchBounds(
                currentLatLng = current,
                screenBottomLeft = zero,
                screenTopRight = zero,
                delta = 0.02,
            )

        assertEquals(9.98, topRight!!.latitude, 1e-6)
        assertEquals(19.98, topRight.longitude, 1e-6)
        assertEquals(10.02, bottomLeft!!.latitude, 1e-6)
        assertEquals(20.02, bottomLeft.longitude, 1e-6)
    }

    @Test
    fun `resolveSearchBounds preserves swapped screen bounds when non-zero`() {
        val current = LatLng(10.0, 20.0, 0f)
        val screenBottomLeft = LatLng(1.0, 2.0, 0f)
        val screenTopRight = LatLng(3.0, 4.0, 0f)

        val (topRight, bottomLeft) =
            NearbyQueryParams.resolveSearchBounds(
                currentLatLng = current,
                screenBottomLeft = screenBottomLeft,
                screenTopRight = screenTopRight,
                delta = 0.02,
            )

        assertEquals(screenBottomLeft, topRight)
        assertEquals(screenTopRight, bottomLeft)
    }
}
