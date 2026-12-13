package fr.free.nrw.commons.locationpicker

import android.content.Context
import android.graphics.Canvas
import android.widget.ImageView
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.location.LatLng
import fr.free.nrw.commons.location.LocationServiceManager
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.never
import org.mockito.Mockito.spy
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.osmdroid.api.IMapController
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Robolectric unit tests for GPS marker placement and camera centering in [LocationPickerMapManager].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class LocationPickerMapManagerMarkerUnitTests {
    @Mock
    private lateinit var markerImage: ImageView

    @Mock
    private lateinit var locationManager: LocationServiceManager

    @Mock
    private lateinit var mapController: IMapController

    private lateinit var context: Context
    private lateinit var mapView: MapView
    private lateinit var mapManager: LocationPickerMapManager

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        context = RuntimeEnvironment.getApplication().applicationContext
        mapView = spy(MapView(context))
        doReturn(mapController).`when`(mapView).controller
        mapManager = LocationPickerMapManager(context, mapView, markerImage, locationManager)
    }

    @Test
    fun addLocationMarkerWithMoveToCurrentLocationCentersMapAndInvalidates() {
        val point = GeoPoint(TEST_LATITUDE, TEST_LONGITUDE)
        mapView.overlays.add(createDummyOverlay())

        mapManager.addLocationMarker(point, moveToCurrentLocation = true)

        assertEquals(MARKER_AND_DISK_COUNT, mapView.overlays.size)
        verify(mapController).setCenter(point)
        verify(mapController).animateTo(point)
        verify(mapView).invalidate()
    }

    @Test
    fun addLocationMarkerWithoutMoveToCurrentLocationDoesNotMoveCamera() {
        val point = GeoPoint(TEST_LATITUDE, TEST_LONGITUDE)
        mapView.overlays.add(createDummyOverlay())

        mapManager.addLocationMarker(point, moveToCurrentLocation = false)

        assertEquals(EXISTING_PLUS_MARKER_AND_DISK_COUNT, mapView.overlays.size)
        verifyNoInteractions(mapController)
        verify(mapView).invalidate()
    }

    @Test
    fun addMarkerAtGPSLocationWithMoveToCurrentLocationCentersMapAndResetsMarkerTranslation() {
        val point = GeoPoint(TEST_LATITUDE, TEST_LONGITUDE)
        `when`(locationManager.getLastLocation()).thenReturn(LatLng(TEST_LATITUDE, TEST_LONGITUDE, 0f))

        mapManager.addMarkerAtGPSLocation(moveToCurrentLocation = true)

        verify(mapController).setCenter(point)
        verify(mapController).animateTo(point)
        verify(mapView).invalidate()
        verify(markerImage).translationY = 0f
    }

    @Test
    fun addMarkerAtGPSLocationWithNullLocationDoesNotMoveCamera() {
        `when`(locationManager.getLastLocation()).thenReturn(null)

        mapManager.addMarkerAtGPSLocation(moveToCurrentLocation = true)

        verifyNoInteractions(mapController)
        verify(mapView, never()).invalidate()
    }

    private fun createDummyOverlay(): Overlay =
        object : Overlay() {
            override fun draw(
                canvas: Canvas?,
                mapView: MapView?,
                shadow: Boolean,
            ) = Unit
        }

    private companion object {
        const val TEST_LATITUDE = 51.50550
        const val TEST_LONGITUDE = -0.07520
        const val MARKER_AND_DISK_COUNT = 2
        const val EXISTING_PLUS_MARKER_AND_DISK_COUNT = 3
    }
}
