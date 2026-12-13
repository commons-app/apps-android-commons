package fr.free.nrw.commons.mwapi

import com.google.gson.Gson
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.nearby.model.NearbyQueryParams
import fr.free.nrw.commons.nearby.model.NearbyResponse
import fr.free.nrw.commons.upload.FileUtils
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.IOException
import java.util.Locale

/**
 * Returns the SPARQL query for Nearby, with the position placeholders filled in.
 * A custom query only supports a rectangle; for a radius it gives an empty query.
 */
internal fun buildNearbyQuery(
    queryParams: NearbyQueryParams,
    language: String,
    shouldQueryForMonuments: Boolean,
    customQuery: String?,
): String =
    when (queryParams) {
        is NearbyQueryParams.Rectangular -> {
            val template =
                customQuery ?: FileUtils.readFromResource(
                    if (shouldQueryForMonuments) {
                        "/queries/rectangle_query_for_nearby_monuments.rq"
                    } else {
                        "/queries/rectangle_query_for_nearby.rq"
                    },
                )
            fillInRectangle(template, queryParams, language)
        }

        is NearbyQueryParams.Radial -> {
            if (customQuery != null) {
                Timber.e(
                    "%s%s",
                    "okHttpJsonApiClient.getNearbyPlaces invoked with custom query",
                    "and radial coordinates. This is currently not supported.",
                )
                ""
            } else {
                val template =
                    FileUtils.readFromResource(
                        if (shouldQueryForMonuments) {
                            "/queries/radius_query_for_nearby_monuments.rq"
                        } else {
                            "/queries/radius_query_for_nearby.rq"
                        },
                    )
                template
                    .replace("\${LAT}", String.format(Locale.ROOT, "%.4f", queryParams.center.latitude))
                    .replace("\${LONG}", String.format(Locale.ROOT, "%.4f", queryParams.center.longitude))
                    .replace("\${RAD}", String.format(Locale.ROOT, "%.2f", queryParams.radiusInKm))
            }
        }
    }

private fun fillInRectangle(
    template: String,
    queryParams: NearbyQueryParams.Rectangular,
    language: String,
): String {
    val westCornerLat = queryParams.screenTopRight.latitude
    val westCornerLong = queryParams.screenTopRight.longitude
    val eastCornerLat = queryParams.screenBottomLeft.latitude
    val eastCornerLong = queryParams.screenBottomLeft.longitude
    return template
        .replace("\${LAT_WEST}", String.format(Locale.ROOT, "%.4f", westCornerLat))
        .replace("\${LONG_WEST}", String.format(Locale.ROOT, "%.4f", westCornerLong))
        .replace("\${LAT_EAST}", String.format(Locale.ROOT, "%.4f", eastCornerLat))
        .replace("\${LONG_EAST}", String.format(Locale.ROOT, "%.4f", eastCornerLong))
        .replace("\${LANG}", language)
}

/** Sends [query] to the SPARQL endpoint and returns the JSON of the response. */
@Throws(IOException::class)
internal fun OkHttpClient.runSparqlQuery(
    endpoint: String,
    query: String,
): String {
    val urlBuilder: HttpUrl.Builder =
        endpoint
            .toHttpUrlOrNull()!!
            .newBuilder()
            .addQueryParameter("query", query)
            .addQueryParameter("format", "json")

    val request: Request =
        Request
            .Builder()
            .url(urlBuilder.build())
            .build()

    val response = newCall(request).execute()
    if (response.body != null && response.isSuccessful) {
        return response.body!!.string()
    }
    throw IOException(response.message)
}

internal fun parseNearbyPlaces(
    gson: Gson,
    json: String,
    shouldQueryForMonuments: Boolean,
): List<Place> {
    val nearbyResponse = gson.fromJson(json, NearbyResponse::class.java)
    return nearbyResponse.results.bindings.map { item ->
        Place.from(item).also {
            it.isMonument = shouldQueryForMonuments && item.getMonument() != null
        }
    }
}
