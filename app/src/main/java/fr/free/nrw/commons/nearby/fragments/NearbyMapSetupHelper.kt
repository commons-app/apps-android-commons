package fr.free.nrw.commons.nearby.fragments

import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.preference.PreferenceManager
import android.text.Html
import android.text.method.LinkMovementMethod
import android.view.View
import fr.free.nrw.commons.R
import fr.free.nrw.commons.kvstore.lastLocation
import fr.free.nrw.commons.location.LatLng
import fr.free.nrw.commons.location.LocationServiceManager.LocationChangeType
import fr.free.nrw.commons.upload.FileUtils
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.overlay.ScaleBarOverlay
import timber.log.Timber
import java.io.IOException

/**
 * Coordinates OSMDroid map configuration, attribution/picker setup, and bounding-box resolution
 * for [NearbyParentFragment].
 */
internal object NearbyMapSetupHelper {
    /**
     * Sets up the legend toggle button and parses depicts-picker arguments if present.
     *
     * @param fragment Hosting [NearbyParentFragment].
     */
    fun setupLegendAndPickerArguments(fragment: NearbyParentFragment) {
        val binding = fragment.binding
        // Set up the floating activity button to toggle the visibility of the legend
        binding?.fabLegend?.setOnClickListener {
            if (binding.nearbyLegendLayout.root.visibility == View.VISIBLE) {
                binding.nearbyLegendLayout.root.visibility = View.GONE
            } else {
                binding.nearbyLegendLayout.root.visibility = View.VISIBLE
            }
        }

        fragment.arguments?.let {
            fragment.isDepictsPickerMode = it.getBoolean(NearbyParentFragment.ARG_PICKER_MODE, false)
            if (fragment.isDepictsPickerMode) {
                fragment.allPhotoLatLngs = it.getParcelableArrayList(NearbyParentFragment.ARG_PHOTO_LATLNGS)
                if (!fragment.allPhotoLatLngs.isNullOrEmpty()) {
                    val first = fragment.allPhotoLatLngs!![0]
                    fragment.lastMapFocus = GeoPoint(first.latitude, first.longitude)
                    fragment.mapCenter = fragment.lastMapFocus
                    fragment.needsZoomOut = true
                }
            }
        }
    }

    /**
     * Resolves initial map center, configures OSMDroid tile source, scale bar overlay, zoom
     * controls, and scroll listener on [fragment]'s map view.
     *
     * @param fragment Hosting [NearbyParentFragment].
     */
    fun setupMapAndOverlays(fragment: NearbyParentFragment) {
        val context = fragment.requireContext()
        Configuration
            .getInstance()
            .load(context, PreferenceManager.getDefaultSharedPreferences(context))

        val binding = fragment.binding
        // Use the Wikimedia tile server, rather than OpenStreetMap (Mapnik)
        binding?.map?.setTileSource(TileSourceFactory.WIKIMEDIA)
        binding?.map?.setTilesScaledToDpi(true)

        // Add referer HTTP header because the Wikimedia tile server requires it.
        Configuration
            .getInstance()
            .additionalHttpRequestProperties["Referer"] = "http://maps.wikimedia.org/"

        resolveInitialMapFocus(fragment)

        val scaleBarOverlay = ScaleBarOverlay(binding?.map)
        scaleBarOverlay.setScaleBarOffset(
            NearbyParentFragment.SCALE_BAR_OFFSET_X,
            NearbyParentFragment.SCALE_BAR_OFFSET_Y,
        )
        val barPaint =
            Paint().apply {
                setARGB(
                    NearbyParentFragment.SCALE_BAR_BACKGROUND_ALPHA,
                    NearbyParentFragment.SCALE_BAR_BACKGROUND_RED,
                    NearbyParentFragment.SCALE_BAR_BACKGROUND_GREEN,
                    NearbyParentFragment.SCALE_BAR_BACKGROUND_BLUE,
                )
            }
        scaleBarOverlay.setBackgroundPaint(barPaint)
        scaleBarOverlay.enableScaleBar()
        binding?.map?.overlays?.add(scaleBarOverlay)
        binding?.map?.zoomController?.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        binding?.map?.controller?.setZoom(NearbyParentFragment.ZOOM_LEVEL.toInt())

        // if we came from Explore map using 'Show in Nearby', load Explore map camera position
        if (fragment.isCameFromExploreMap()) {
            fragment.moveCameraToPosition(
                GeoPoint(fragment.prevLatitude, fragment.prevLongitude),
                fragment.prevZoom,
                1L,
            )
        }
        binding?.map?.overlays?.add(fragment.mapEventsOverlay)
        binding?.map?.addMapListener(
            object : MapListener {
                override fun onScroll(event: ScrollEvent): Boolean {
                    fragment.presenter?.handleMapScrolled(
                        fragment.scope,
                        !fragment.isNetworkErrorOccurred,
                    )
                    return true
                }

                override fun onZoom(event: ZoomEvent): Boolean = false
            },
        )
        binding?.map?.setMultiTouchControls(true)
    }

    /**
     * Configures map attribution text, advanced query button, and depicts-picker visibility.
     *
     * @param fragment Hosting [NearbyParentFragment].
     */
    fun setupAttributionAndPickerMode(fragment: NearbyParentFragment) {
        val binding = fragment.binding
        val attributionHtml = fragment.getString(R.string.map_attribution)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            binding?.tvAttribution?.text =
                Html.fromHtml(attributionHtml, Html.FROM_HTML_MODE_LEGACY)
        } else {
            @Suppress("DEPRECATION")
            binding?.tvAttribution?.text = Html.fromHtml(attributionHtml)
        }
        binding?.tvAttribution?.movementMethod = LinkMovementMethod.getInstance()

        if (fragment.isDepictsPickerMode) {
            // hide fab components if depicts picker mode
            binding?.fabCamera?.visibility = View.GONE
            binding?.fabPlus?.visibility = View.GONE
            binding?.fabLegend?.visibility = View.GONE
            binding?.nearbyFilter?.root?.visibility = View.GONE
            binding?.rlContainerWlmMonthMessage?.visibility = View.GONE
            binding?.bottomSheetNearby?.root?.visibility = View.GONE
        } else {
            setupAdvancedOptionsButton(fragment)
            binding?.tvLearnMore?.setOnClickListener { fragment.onLearnMoreClicked() }
        }
    }

    /**
     * Resolves the `(screenTopRight, screenBottomLeft)` bounds for [currentLatLng], falling back
     * to a small box around [currentLatLng] when the viewport bounds are still at `(0.0, 0.0)`.
     *
     * @param currentLatLng Current map/user center coordinate.
     * @param screenBottomLeft Current viewport bottom-left coordinate (historically swapped).
     * @param screenTopRight Current viewport top-right coordinate (historically swapped).
     * @param delta Fallback half-span in degrees.
     * @return Pair of `(topRightLatLng, bottomLeftLatLng)` bounds.
     */
    fun resolveSearchBounds(
        currentLatLng: LatLng,
        screenBottomLeft: LatLng?,
        screenTopRight: LatLng?,
        delta: Double = NearbyParentFragment.FALLBACK_BOUNDS_DELTA_DEGREES,
    ): Pair<LatLng, LatLng> {
        if (NearbyParentFragment.isZeroLatLng(screenBottomLeft) &&
            NearbyParentFragment.isZeroLatLng(screenTopRight)
        ) {
            val topRight =
                LatLng(currentLatLng.latitude - delta, currentLatLng.longitude - delta, 0f)
            val bottomLeft =
                LatLng(currentLatLng.latitude + delta, currentLatLng.longitude + delta, 0f)
            return topRight to bottomLeft
        }
        return screenBottomLeft!! to screenTopRight!!
    }

    /**
     * Populates nearby places for [currentLatLng] using resolved viewport or fallback bounds.
     *
     * @param fragment Hosting [NearbyParentFragment].
     * @param currentLatLng Target coordinate to populate around.
     */
    fun populatePlacesWithBounds(
        fragment: NearbyParentFragment,
        currentLatLng: LatLng,
    ) {
        val (topRight, bottomLeft) =
            resolveSearchBounds(
                currentLatLng = currentLatLng,
                screenBottomLeft = fragment.screenBottomLeft,
                screenTopRight = fragment.screenTopRight,
            )
        if (currentLatLng == fragment.getLastMapFocus()) {
            fragment.populatePlacesForCurrentLocation(
                fragment.mapFocus,
                topRight,
                bottomLeft,
                currentLatLng,
                null,
            )
        } else {
            fragment.populatePlacesForAnotherLocation(
                fragment.mapFocus,
                topRight,
                bottomLeft,
                currentLatLng,
                null,
            )
        }
        if (fragment.recenterToUserLocation) {
            fragment.recenterToUserLocation = false
        }
    }

    /**
     * Sets [NearbyParentFragment.lastMapFocus] from stored preferences or default coordinates
     * when it has not already been initialized.
     */
    private fun resolveInitialMapFocus(fragment: NearbyParentFragment) {
        if (fragment.lastMapFocus != null) return
        val lastLocation = fragment.applicationKvStore?.lastLocation
        fragment.lastMapFocus =
            if (lastLocation != null) {
                val locationLatLng = lastLocation.split(",")
                GeoPoint(locationLatLng[0].toDouble(), locationLatLng[1].toDouble())
            } else {
                GeoPoint(
                    NearbyParentFragment.DEFAULT_LATITUDE,
                    NearbyParentFragment.DEFAULT_LONGITUDE,
                )
            }
    }

    /**
     * Attaches the click listener on the advanced-options button to open [AdvanceQueryFragment].
     */
    private fun setupAdvancedOptionsButton(fragment: NearbyParentFragment) {
        fragment.binding?.nearbyFilterList?.btnAdvancedOptions?.setOnClickListener {
            fragment.binding
                ?.nearbyFilter
                ?.searchViewLayout
                ?.searchView
                ?.clearFocus()
            fragment.showHideAdvancedQueryFragment(true)
            val advanceQueryFragment = AdvanceQueryFragment()
            val bundle = Bundle()
            try {
                bundle.putString(
                    "query",
                    FileUtils.readFromResource("/queries/radius_query_for_upload_wizard.rq"),
                )
            } catch (e: IOException) {
                Timber.e(e)
            }
            advanceQueryFragment.arguments = bundle
            advanceQueryFragment.callback =
                object : AdvanceQueryFragment.Callback {
                    override fun close() {
                        fragment.showHideAdvancedQueryFragment(false)
                    }

                    override fun reset() {
                        fragment.resetAdvancedQuery()
                    }

                    override fun apply(query: String) {
                        fragment.presenter?.setAdvancedQuery(query)
                        fragment.presenter?.updateMapAndList(LocationChangeType.CUSTOM_QUERY)
                        fragment.showHideAdvancedQueryFragment(false)
                    }
                }
            fragment.childFragmentManager
                .beginTransaction()
                .replace(R.id.fl_container_nearby_children, advanceQueryFragment)
                .commit()
        }
    }
}
