package fr.free.nrw.commons.nearby.model

import fr.free.nrw.commons.location.LatLng

/**
 * The area to search for nearby places, and whether to only find places that need a photo
 */
sealed class NearbyQueryParams(
    val onlyNeedsPhoto: Boolean,
) {
    class Rectangular
        @JvmOverloads
        constructor(
            val screenTopRight: LatLng,
            val screenBottomLeft: LatLng,
            onlyNeedsPhoto: Boolean = false,
        ) : NearbyQueryParams(onlyNeedsPhoto)

    class Radial
        @JvmOverloads
        constructor(
            val center: LatLng,
            val radiusInKm: Float,
            onlyNeedsPhoto: Boolean = false,
        ) : NearbyQueryParams(onlyNeedsPhoto)

    /**
     * Fills the picture filter of a nearby query: skips places that already have a picture
     * (P18) when [onlyNeedsPhoto] is set, so they are never fetched.
     */
    fun withPictureFilter(query: String): String =
        query.replace(PICTURE_FILTER, if (onlyNeedsPhoto) "MINUS {?item wdt:P18 ?image}" else "")

    companion object {
        const val PICTURE_FILTER = "\${PICTURE_FILTER}"

        /**
         * Resolves the effective search bounds for [populatePlaces].
         *
         * Preserves the historical swap between [screenBottomLeft] and [screenTopRight]. When both
         * screen corner coordinates are `(0.0, 0.0)` (which occurs immediately upon app launch),
         * falls back to a square of `±delta` degrees around [currentLatLng].
         */
        fun resolveSearchBounds(
            currentLatLng: LatLng,
            screenBottomLeft: LatLng?,
            screenTopRight: LatLng?,
            delta: Double,
        ): Pair<LatLng?, LatLng?> {
            if (screenBottomLeft.isOrigin() && screenTopRight.isOrigin()) {
                val westCorner =
                    LatLng(
                        currentLatLng.latitude - delta,
                        currentLatLng.longitude - delta,
                        0f,
                    )
                val eastCorner =
                    LatLng(
                        currentLatLng.latitude + delta,
                        currentLatLng.longitude + delta,
                        0f,
                    )
                return westCorner to eastCorner
            }
            return screenBottomLeft to screenTopRight
        }

        private fun LatLng?.isOrigin(): Boolean = this != null && latitude == 0.0 && longitude == 0.0
    }
}
