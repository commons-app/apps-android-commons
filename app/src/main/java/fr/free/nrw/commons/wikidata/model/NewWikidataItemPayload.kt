package fr.free.nrw.commons.wikidata.model

import com.google.gson.annotations.SerializedName
import fr.free.nrw.commons.wikidata.WikidataProperties
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Input needed to create a new geolocated Wikidata item via `wbeditentity&new=item`.
 */
data class NewWikidataItemRequest(
    val label: String,
    val description: String,
    val languageCode: String,
    val instanceOfQid: String,
    val latitude: Double,
    val longitude: Double,
)

/**
 * JSON payload sent in the `data` field of `wbeditentity&new=item`.
 */
data class NewWikidataItemPayload(
    val labels: Map<String, MonolingualTerm>,
    val descriptions: Map<String, MonolingualTerm>,
    val claims: Map<String, List<ClaimPayload>>,
) {
    /**
     * Language/value pair used for entity labels and descriptions.
     */
    data class MonolingualTerm(
        val language: String,
        val value: String,
    )

    /**
     * Minimal statement object accepted by `wbeditentity`.
     */
    data class ClaimPayload(
        val mainsnak: MainSnakPayload,
        val type: String = "statement",
        val rank: String = "normal",
    )

    /**
     * Mainsnak carrying a typed Wikibase data value.
     */
    data class MainSnakPayload(
        val snaktype: String = "value",
        val property: String,
        val datavalue: DataValuePayload,
    )

    /**
     * Wrapper matching Wikibase's `{ "type": ..., "value": ... }` datavalue shape.
     */
    data class DataValuePayload(
        val type: String,
        val value: Any,
    )

    /**
     * Value payload for a `wikibase-entityid` claim (used for P31 instance of).
     */
    data class EntityIdValue(
        @SerializedName("entity-type")
        val entityType: String = "item",
        val id: String,
    )

    /**
     * Value payload for a `globecoordinate` claim (used for P625 coordinate location).
     */
    data class GlobeCoordinateValue(
        val latitude: Double,
        val longitude: Double,
        val precision: Double = COORDINATE_PRECISION_DEGREES,
        val globe: String = EARTH_GLOBE_URI,
    )

    companion object {
        // Finger presses on a map are not accurate to 1 m; 1e-4 degrees is ~11 m.
        const val COORDINATE_PRECISION_DEGREES: Double = 1e-4
        const val COORDINATE_SCALE_DIGITS: Int = 4
        const val EARTH_GLOBE_URI: String = "http://www.wikidata.org/entity/Q2"

        /**
         * Rounds a coordinate to match [COORDINATE_PRECISION_DEGREES] without binary
         * floating-point artifacts.
         */
        fun roundCoordinate(value: Double): Double =
            BigDecimal
                .valueOf(value)
                .setScale(COORDINATE_SCALE_DIGITS, RoundingMode.HALF_UP)
                .toDouble()

        /**
         * Builds the `wbeditentity` data payload for [request].
         */
        fun fromRequest(request: NewWikidataItemRequest): NewWikidataItemPayload {
            val lang = request.languageCode
            val labels = mapOf(lang to MonolingualTerm(lang, request.label.trim()))
            val descriptions =
                request.description
                    .trim()
                    .takeIf { it.isNotEmpty() }
                    ?.let { mapOf(lang to MonolingualTerm(lang, it)) }
                    ?: emptyMap()
            val instanceOfProperty = WikidataProperties.INSTANCE_OF.propertyName
            val coordsProperty = WikidataProperties.COORDINATE_LOCATION.propertyName
            val claims =
                mapOf(
                    instanceOfProperty to
                        listOf(
                            ClaimPayload(
                                MainSnakPayload(
                                    property = instanceOfProperty,
                                    datavalue =
                                        DataValuePayload(
                                            type = DataValue.EntityId.TYPE,
                                            value = EntityIdValue(id = request.instanceOfQid),
                                        ),
                                ),
                            ),
                        ),
                    coordsProperty to
                        listOf(
                            ClaimPayload(
                                MainSnakPayload(
                                    property = coordsProperty,
                                    datavalue =
                                        DataValuePayload(
                                            type = DataValue.GlobeCoordinatePartial.TYPE,
                                            value =
                                                GlobeCoordinateValue(
                                                    latitude = roundCoordinate(request.latitude),
                                                    longitude = roundCoordinate(request.longitude),
                                                ),
                                        ),
                                ),
                            ),
                        ),
                )
            return NewWikidataItemPayload(labels, descriptions, claims)
        }
    }
}
