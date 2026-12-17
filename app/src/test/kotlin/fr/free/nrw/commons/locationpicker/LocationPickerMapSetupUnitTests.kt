package fr.free.nrw.commons.locationpicker

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewPropertyAnimator
import android.widget.ImageView
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.utils.MapUtils.ZOOM_LEVEL
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.osmdroid.api.IMapController
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.views.MapView
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class LocationPickerMapSetupUnitTests {
    @Mock
    private lateinit var mapView: MapView

    @Mock
    private lateinit var mapController: IMapController

    @Mock
    private lateinit var markerImage: ImageView

    @Mock
    private lateinit var animator: ViewPropertyAnimator

    private lateinit var context: Context

    @Before
    fun setUp() {
        MockitoAnnotations.initMocks(this)
        context = RuntimeEnvironment.getApplication().applicationContext
        `when`(mapView.context).thenReturn(context)
        `when`(mapView.controller).thenReturn(mapController)
        `when`(markerImage.animate()).thenReturn(animator)
        `when`(animator.translationY(any(Float::class.java))).thenReturn(animator)
        `when`(animator.setInterpolator(any())).thenReturn(animator)
    }

    @Test
    fun setUpForLocationPickerUsesWikimediaTilesAndDefaultZoom() {
        mapView.setUpForLocationPicker(markerImage)

        verify(mapView).setTileSource(TileSourceFactory.WIKIMEDIA)
        verify(mapView).setTilesScaledToDpi(true)
        verify(mapView).setMultiTouchControls(true)
        verify(mapController).setZoom(ZOOM_LEVEL.toDouble())
        Assert.assertEquals(
            "http://maps.wikimedia.org/",
            org.osmdroid.config.Configuration
                .getInstance()
                .additionalHttpRequestProperties["Referer"],
        )
    }

    @Test
    fun draggingTheMapLiftsTheMarkerAndReleasingDropsIt() {
        val listener = setUpAndGetTouchListener()

        Assert.assertFalse(listener.onTouch(mapView, motionEvent(MotionEvent.ACTION_MOVE)))
        verify(animator).translationY(-75f)
        verify(animator).duration = 250L

        Assert.assertFalse(listener.onTouch(mapView, motionEvent(MotionEvent.ACTION_UP)))
        verify(animator).translationY(0f)
    }

    @Test
    fun draggingDoesNotLiftTheMarkerAgainWhenItIsAlreadyLifted() {
        `when`(markerImage.translationY).thenReturn(-75f)
        val listener = setUpAndGetTouchListener()

        listener.onTouch(mapView, motionEvent(MotionEvent.ACTION_MOVE))

        verify(markerImage, never()).animate()
    }

    private fun setUpAndGetTouchListener(): View.OnTouchListener {
        mapView.setUpForLocationPicker(markerImage)
        val captor = ArgumentCaptor.forClass(View.OnTouchListener::class.java)
        verify(mapView).setOnTouchListener(captor.capture())
        return captor.value
    }

    private fun motionEvent(action: Int): MotionEvent = MotionEvent.obtain(0L, 0L, action, 0f, 0f, 0)
}
