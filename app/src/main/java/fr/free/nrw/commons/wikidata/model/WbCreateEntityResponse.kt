package fr.free.nrw.commons.wikidata.model

import com.google.gson.annotations.SerializedName
import fr.free.nrw.commons.wikidata.mwapi.MwPostResponse

/**
 * Response from Wikibase `action=wbeditentity&new=item`.
 */
class WbCreateEntityResponse : MwPostResponse() {
    @SerializedName("entity")
    val entity: CreatedEntity? = null

    /**
     * Minimal representation of the created Wikibase entity containing its assigned QID.
     */
    class CreatedEntity(
        @SerializedName("id")
        val id: String? = null,
    )
}
