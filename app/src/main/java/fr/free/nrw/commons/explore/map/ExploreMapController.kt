/**
 * Suppressed TooGenericExceptionCaught because the blocking network call can surface a variety of
 * IO and parsing failures, and an empty result is preferred over crashing the map.
 */
@file:Suppress("TooGenericExceptionCaught")

package fr.free.nrw.commons.explore.map

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import androidx.vectordrawable.graphics.drawable.VectorDrawableCompat
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.target
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import fr.free.nrw.commons.BaseMarker
import fr.free.nrw.commons.MapController
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.location.LatLng
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.utils.ImageUtils.addRedBorder
import fr.free.nrw.commons.utils.LengthUtils.computeDistanceBetween
import fr.free.nrw.commons.utils.LengthUtils.formatDistanceBetween
import fr.free.nrw.commons.utils.LocationUtils.calculateDistance
import fr.free.nrw.commons.utils.PlaceUtils.mediaToExplorePlace
import timber.log.Timber
import javax.inject.Inject

private const val MAP_MARKER_IMAGE_SIZE = 96

internal fun cropMarkerImage(bitmap: Bitmap): Bitmap {
    val side = minOf(bitmap.width, bitmap.height)
    val cropped =
        Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
    return Bitmap.createScaledBitmap(cropped, MAP_MARKER_IMAGE_SIZE, MAP_MARKER_IMAGE_SIZE, true)
}

class ExploreMapController
    @Inject
    constructor(
        private val exploreMapCalls: ExploreMapCalls,
    ) : MapController() {
        // Can be current and camera target on search this area button is used
        private var latestSearchLocation: LatLng? = null

        // Any last search radius
        private var latestSearchRadius: Double = 0.0

        // Search radius of only searches around current location
        private var currentLocationSearchRadius: Double = 0.0

        // current location of user
        @JvmField
        var currentLocation: LatLng? = null

        /**
         * Takes location as parameter and returns ExplorePlaces info that holds currentLatLng, mediaList,
         * explorePlaceList and boundaryCoordinates
         *
         * @param currentLatLng                     is current geolocation
         * @param searchLatLng                  is the location that we want to search around
         * @param checkingAroundCurrentLocation is a boolean flag. True if we want to check around
         * current location, false if another location
         * @return explorePlacesInfo info that holds currentLatLng, mediaList, explorePlaceList and
         * boundaryCoordinates
         */
        fun loadAttractionsFromLocation(
            currentLatLng: LatLng?,
            searchLatLng: LatLng?,
            checkingAroundCurrentLocation: Boolean,
        ): ExplorePlacesInfo? {
            if (searchLatLng == null) {
                Timber.d("Loading attractions explore map, but search is null")
                return null
            }

            val explorePlacesInfo = ExplorePlacesInfo()
            try {
                explorePlacesInfo.currentLatLng = currentLatLng
                latestSearchLocation = searchLatLng
                val mediaList = exploreMapCalls.callCommonsQuery(searchLatLng)
                val boundaryCoordinates = calculateBoundaryCoordinates(mediaList, searchLatLng)
                explorePlacesInfo.mediaList = mediaList
                explorePlacesInfo.explorePlaceList = mediaToExplorePlace(mediaList)
                explorePlacesInfo.boundaryCoordinates = boundaryCoordinates
                updateLatestSearchRadius(boundaryCoordinates, searchLatLng)
                if (checkingAroundCurrentLocation) {
                    currentLocationSearchRadius = latestSearchRadius
                    currentLocation = currentLatLng
                }
            } catch (e: Exception) {
                Timber.e(e)
            }
            return explorePlacesInfo
        }

        private fun calculateBoundaryCoordinates(
            mediaList: List<Media>,
            searchLatLng: LatLng,
        ): Array<LatLng> {
            val boundaryCoordinates =
                arrayOf(
                    mediaList[0].coordinates!!, // south
                    mediaList[0].coordinates!!, // north
                    mediaList[0].coordinates!!, // west
                    mediaList[0].coordinates!!,
                ) // east, init with a random location

            Timber.d("Sorting places by distance...")
            val distances: MutableMap<Media, Double> = HashMap()
            for (media in mediaList) {
                distances[media] = computeDistanceBetween(media.coordinates!!, searchLatLng)
                // Find boundaries with basic find max approach
                if (media.coordinates!!.latitude < boundaryCoordinates[0]!!.latitude) {
                    boundaryCoordinates[0] = media.coordinates!!
                }
                if (media.coordinates!!.latitude > boundaryCoordinates[1]!!.latitude) {
                    boundaryCoordinates[1] = media.coordinates!!
                }
                if (media.coordinates!!.longitude < boundaryCoordinates[2]!!.longitude) {
                    boundaryCoordinates[2] = media.coordinates!!
                }
                if (media.coordinates!!.longitude > boundaryCoordinates[3]!!.longitude) {
                    boundaryCoordinates[3] = media.coordinates!!
                }
            }
            return boundaryCoordinates
        }

        private fun updateLatestSearchRadius(
            boundaryCoordinates: Array<LatLng>,
            searchLatLng: LatLng,
        ) {
            for ((latitude, longitude) in boundaryCoordinates) {
                val distance =
                    calculateDistance(
                        latitude,
                        longitude,
                        searchLatLng.latitude,
                        searchLatLng.longitude,
                    )
                if (distance > latestSearchRadius) {
                    latestSearchRadius = distance
                }
            }
        }

        interface NearbyBaseMarkerThumbCallback {
            // Callback to notify thumbnails of explore markers are added as icons and ready
            fun onNearbyBaseMarkerThumbsReady(
                baseMarkers: List<BaseMarker>?,
                explorePlacesInfo: ExplorePlacesInfo?,
            )
        }

        companion object {
            private const val MAP_MARKER_BORDER_WIDTH = 6

            /**
             * Loads attractions from location for map view, we need to return places in Place data type
             *
             * @return baseMarkerOptions list that holds nearby places with their icons
             */
            fun loadAttractionsFromLocationToBaseMarkerOptions(
                currentLatLng: LatLng?,
                placeList: List<Place>?,
                context: Context,
                callback: NearbyBaseMarkerThumbCallback,
                explorePlacesInfo: ExplorePlacesInfo?,
            ): List<BaseMarker> {
                val baseMarkerList: MutableList<BaseMarker> = ArrayList()

                if (placeList == null) {
                    return baseMarkerList
                }

                var vectorDrawable: VectorDrawableCompat? = null
                try {
                    vectorDrawable =
                        VectorDrawableCompat.create(
                            context.resources,
                            R.drawable.ic_custom_map_marker_dark,
                            context.theme,
                        )
                } catch (_: Resources.NotFoundException) {
                    // ignore when running tests.
                }
                if (vectorDrawable != null) {
                    for (explorePlace in placeList) {
                        val baseMarker = BaseMarker()
                        val distance = formatDistanceBetween(currentLatLng, explorePlace.location)
                        explorePlace.setDistance(distance)

                        baseMarker.title =
                            explorePlace.name.substring(5, explorePlace.name.lastIndexOf("."))
                        baseMarker.position =
                            LatLng(
                                explorePlace.location.latitude,
                                explorePlace.location.longitude,
                                0f,
                            )
                        baseMarker.place = explorePlace

                        val request =
                            buildMarkerImageRequest(
                                context,
                                explorePlace,
                                baseMarker,
                                baseMarkerList,
                                placeList.size,
                                callback,
                                explorePlacesInfo,
                            )
                        SingletonImageLoader.get(context).enqueue(request)
                    }
                }
                return baseMarkerList
            }

            @Suppress("LongParameterList")
            private fun buildMarkerImageRequest(
                context: Context,
                explorePlace: Place,
                baseMarker: BaseMarker,
                baseMarkerList: MutableList<BaseMarker>,
                placeCount: Int,
                callback: NearbyBaseMarkerThumbCallback,
                explorePlacesInfo: ExplorePlacesInfo?,
            ): ImageRequest =
                ImageRequest
                    .Builder(context)
                    .data(explorePlace.thumb)
                    .size(MAP_MARKER_IMAGE_SIZE, MAP_MARKER_IMAGE_SIZE)
                    .scale(Scale.FILL)
                    .precision(Precision.EXACT)
                    .allowHardware(false)
                    .target(
                        onSuccess = { image ->
                            val bitmap = cropMarkerImage(image.toBitmap())
                            baseMarker.icon =
                                addRedBorder(bitmap, MAP_MARKER_BORDER_WIDTH, context)
                            baseMarkerList.add(baseMarker)
                            if (baseMarkerList.size == placeCount) {
                                callback.onNearbyBaseMarkerThumbsReady(
                                    baseMarkerList,
                                    explorePlacesInfo,
                                )
                            }
                        },
                        onError = {
                            baseMarker.fromResource(context, R.drawable.image_placeholder_96)
                            baseMarkerList.add(baseMarker)
                            if (baseMarkerList.size == placeCount) {
                                callback.onNearbyBaseMarkerThumbsReady(
                                    baseMarkerList,
                                    explorePlacesInfo,
                                )
                            }
                        },
                    ).build()
        }
    }
