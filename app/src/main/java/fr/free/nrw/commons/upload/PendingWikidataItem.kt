package fr.free.nrw.commons.upload

import android.os.Parcelable
import fr.free.nrw.commons.location.LatLng
import fr.free.nrw.commons.upload.structure.depictions.DepictedItem
import fr.free.nrw.commons.wikidata.WikidataConstants.PENDING_WIKIDATA_PLACE_ID
import fr.free.nrw.commons.wikidata.model.NewWikidataItemRequest
import kotlinx.parcelize.Parcelize

/**
 * Details of a Wikidata place entered by the user on the Nearby map, kept locally until the
 * photo upload succeeds so that no unanchored item is created on failed or cancelled uploads.
 */
@Parcelize
data class PendingWikidataItem(
    val label: String,
    val description: String,
    val languageCode: String,
    val instanceOfQid: String,
    val instanceOfLabel: String,
    val latitude: Double,
    val longitude: Double,
) : Parcelable {
    /**
     * Converts this pending place into the payload input for `wbeditentity&new=item`.
     */
    fun toCreateItemRequest(): NewWikidataItemRequest =
        NewWikidataItemRequest(
            label = label,
            description = description,
            languageCode = languageCode,
            instanceOfQid = instanceOfQid,
            latitude = latitude,
            longitude = longitude,
        )

    /**
     * Builds the locked placeholder shown in the Depicts step before the item has a real QID.
     */
    fun toPlaceholderDepictedItem(): DepictedItem =
        DepictedItem(
            name = label,
            description = description.ifBlank { instanceOfLabel },
            imageUrl = null,
            instanceOfs = listOf(instanceOfQid),
            commonsCategories = emptyList(),
            isSelected = true,
            id = PENDING_WIKIDATA_PLACE_ID,
        )

    /**
     * Converts this pending place into a [WikidataPlace] once Wikidata assigns [newQid].
     */
    fun toWikidataPlace(newQid: String): WikidataPlace =
        WikidataPlace(
            id = newQid,
            name = label,
            imageValue = null,
            wikipediaArticle = "",
            location = LatLng(latitude, longitude, 0f),
        )
}
