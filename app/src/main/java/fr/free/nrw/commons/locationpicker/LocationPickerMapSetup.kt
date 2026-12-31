package fr.free.nrw.commons.locationpicker

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import androidx.preference.PreferenceManager
import fr.free.nrw.commons.utils.MapUtils.ZOOM_LEVEL
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView

private const val MARKER_LIFT = -75f
private const val MARKER_ANIMATION_MS = 250L

/**
 * Sets up the location picker map: osmdroid config, Wikimedia tiles, zoom, and the marker
 * that lifts while the map is dragged.
 */
internal fun MapView.setUpForLocationPicker(markerImage: ImageView) {
    org.osmdroid.config.Configuration
        .getInstance()
        .load(
            context.applicationContext,
            PreferenceManager.getDefaultSharedPreferences(
                context.applicationContext,
            ),
        )

    setTileSource(TileSourceFactory.WIKIMEDIA)
    setTilesScaledToDpi(true)
    setMultiTouchControls(true)

    org.osmdroid.config.Configuration
        .getInstance()
        .additionalHttpRequestProperties["Referer"] =
        "http://maps.wikimedia.org/"
    zoomController?.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
    controller?.setZoom(ZOOM_LEVEL.toDouble())
    liftMarkerWhileDragging(markerImage)
}

@SuppressLint("ClickableViewAccessibility")
private fun MapView.liftMarkerWhileDragging(markerImage: ImageView) {
    setOnTouchListener { _, event ->
        when (event.action) {
            MotionEvent.ACTION_MOVE -> {
                if (markerImage.translationY == 0f) {
                    markerImage
                        .animate()
                        .translationY(MARKER_LIFT)
                        .setInterpolator(OvershootInterpolator())
                        .duration = MARKER_ANIMATION_MS
                }
            }
            MotionEvent.ACTION_UP -> {
                markerImage
                    .animate()
                    .translationY(0f)
                    .setInterpolator(OvershootInterpolator())
                    .duration = MARKER_ANIMATION_MS
            }
        }
        false
    }
}
