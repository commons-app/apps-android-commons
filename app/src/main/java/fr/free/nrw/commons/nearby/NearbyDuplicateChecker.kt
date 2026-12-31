package fr.free.nrw.commons.nearby

import fr.free.nrw.commons.location.LatLng
import fr.free.nrw.commons.utils.LengthUtils.computeDistanceBetween

/** Default radius in meters used to warn users before creating a possibly duplicate item. */
const val DUPLICATE_PLACE_WARNING_RADIUS_METERS: Double = 50.0

/**
 * Finds the closest loaded [Place] within [maxDistanceMeters] of ([latitude], [longitude]),
 * or `null` if no loaded place is that close.
 */
fun findNearbyDuplicatePlace(
    latitude: Double,
    longitude: Double,
    places: List<Place>,
    maxDistanceMeters: Double = DUPLICATE_PLACE_WARNING_RADIUS_METERS,
): Place? {
    val target = LatLng(latitude, longitude, 0f)
    return places
        .mapNotNull { place ->
            val location = place.location ?: return@mapNotNull null
            val distance = computeDistanceBetween(target, location)
            if (distance <= maxDistanceMeters) place to distance else null
        }.minByOrNull { it.second }
        ?.first
}
