package fr.free.nrw.commons.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import fr.free.nrw.commons.R
import fr.free.nrw.commons.location.LatLng
import fr.free.nrw.commons.utils.ViewUtil.showShortToast

/**
 * Util function to handle geo coordinates with specified zoom level. It no longer depends on
 * google maps and any app capable of handling the map intent can handle it
 *
 * @param context   The context for launching intent
 * @param latLng    The latitude and longitude of the location
 * @param zoomLevel The zoom level
 */
fun handleGeoCoordinates(
    context: Context,
    latLng: LatLng,
    zoomLevel: Double = 16.0,
) {
    launchMapIntent(context, latLng.getGmmIntentUri(zoomLevel))
}

/**
 * Opens the given [streetAddress] in the user's installed map application, or shows a toast
 * when no map application is available.
 */
fun handleStreetAddress(
    context: Context,
    streetAddress: String,
) {
    launchMapIntent(context, Uri.parse("geo:0,0?q=${Uri.encode(streetAddress)}"))
}

private fun launchMapIntent(
    context: Context,
    uri: Uri,
) {
    val mapIntent = Intent(Intent.ACTION_VIEW, uri)
    if (mapIntent.resolveActivity(context.packageManager) != null) {
        context.startActivity(mapIntent)
    } else {
        showShortToast(context, context.getString(R.string.map_application_missing))
    }
}
