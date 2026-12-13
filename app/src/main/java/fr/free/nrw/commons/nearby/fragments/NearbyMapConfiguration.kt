package fr.free.nrw.commons.nearby.fragments

import android.content.Context
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.preference.PreferenceManager
import android.text.Html
import android.text.method.LinkMovementMethod
import android.widget.TextView
import androidx.fragment.app.FragmentManager
import fr.free.nrw.commons.R
import fr.free.nrw.commons.upload.FileUtils
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.ScaleBarOverlay
import timber.log.Timber
import java.io.IOException

private const val NEARBY_ZOOM_LEVEL = 15
private const val SCALE_BAR_OFFSET_X = 15
private const val SCALE_BAR_OFFSET_Y = 25
private const val SCALE_BAR_BACKGROUND_ALPHA = 200
private const val SCALE_BAR_BACKGROUND_RED = 255
private const val SCALE_BAR_BACKGROUND_GREEN = 250
private const val SCALE_BAR_BACKGROUND_BLUE = 250

/**
 * Configures this [MapView] with Wikimedia tiles, scale bar overlay, zoom controls,
 * [eventsOverlay], and a scroll callback [onScrolled] for Nearby map display.
 */
internal fun MapView.configureForNearby(
    context: Context,
    eventsOverlay: MapEventsOverlay,
    onScrolled: () -> Unit,
) {
    Configuration
        .getInstance()
        .load(context, PreferenceManager.getDefaultSharedPreferences(context))

    // Use the Wikimedia tile server, rather than OpenStreetMap (Mapnik)
    setTileSource(TileSourceFactory.WIKIMEDIA)
    setTilesScaledToDpi(true)

    // Add referer HTTP header because the Wikimedia tile server requires it.
    Configuration
        .getInstance()
        .additionalHttpRequestProperties["Referer"] = "http://maps.wikimedia.org/"

    val scaleBarOverlay = ScaleBarOverlay(this)
    scaleBarOverlay.setScaleBarOffset(SCALE_BAR_OFFSET_X, SCALE_BAR_OFFSET_Y)
    val barPaint =
        Paint().apply {
            setARGB(
                SCALE_BAR_BACKGROUND_ALPHA,
                SCALE_BAR_BACKGROUND_RED,
                SCALE_BAR_BACKGROUND_GREEN,
                SCALE_BAR_BACKGROUND_BLUE,
            )
        }
    scaleBarOverlay.setBackgroundPaint(barPaint)
    scaleBarOverlay.enableScaleBar()
    overlays.add(scaleBarOverlay)
    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
    controller.setZoom(NEARBY_ZOOM_LEVEL)
    overlays.add(eventsOverlay)
    addMapListener(
        object : MapListener {
            override fun onScroll(event: ScrollEvent): Boolean {
                onScrolled()
                return true
            }

            override fun onZoom(event: ZoomEvent): Boolean = false
        },
    )
    setMultiTouchControls(true)
}

/**
 * Binds the HTML map attribution text and clickable link movement method to this [TextView].
 */
internal fun TextView.bindMapAttribution() {
    val html = context.getString(R.string.map_attribution)
    text =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY)
        } else {
            @Suppress("DEPRECATION")
            Html.fromHtml(html)
        }
    movementMethod = LinkMovementMethod.getInstance()
}

/**
 * Opens [AdvanceQueryFragment] inside [fragmentManager] with the default radius query and [callback].
 */
internal fun openAdvancedQueryFragment(
    fragmentManager: FragmentManager,
    callback: AdvanceQueryFragment.Callback,
) {
    val fragment = AdvanceQueryFragment()
    val bundle = Bundle()
    try {
        bundle.putString(
            "query",
            FileUtils.readFromResource("/queries/radius_query_for_upload_wizard.rq"),
        )
    } catch (e: IOException) {
        Timber.e(e)
    }
    fragment.arguments = bundle
    fragment.callback = callback
    fragmentManager
        .beginTransaction()
        .replace(R.id.fl_container_nearby_children, fragment)
        .commit()
}
