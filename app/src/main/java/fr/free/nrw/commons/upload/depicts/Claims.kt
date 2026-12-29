package fr.free.nrw.commons.upload.depicts

import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName
import fr.free.nrw.commons.wikidata.model.StatementPartial
import fr.free.nrw.commons.wikidata.mwapi.MwResponse

data class Claims(
    @SerializedName(value = "claims")
    val claims: Map<String, List<StatementPartial>> = emptyMap(),
) : MwResponse()

/** The current MediaInfo entity returned by wbgetentities when preparing an edit. */
data class EntityForEditResponse(
    val entities: Map<String, EntityForEdit> = emptyMap(),
) : MwResponse()

/** The MediaInfo revision and statements, or the missing flag for a file without structured data. */
data class EntityForEdit(
    @SerializedName("lastrevid") val revisionId: Long? = null,
    @SerializedName(value = "statements", alternate = ["claims"])
    val claims: Map<String, List<ClaimForEdit>>? = null,
    val missing: String? = null,
)

/** Reads only the statement ID and main value. Qualifiers and references stay on the server. */
data class ClaimForEdit(
    val id: String?,
    @SerializedName("mainsnak") private val mainSnak: JsonObject?,
) {
    val itemId: String?
        get() {
            val dataValue = mainSnak?.get("datavalue") as? JsonObject
            val value = dataValue?.get("value") as? JsonObject
            return value?.get("id")?.takeIf { it.isJsonPrimitive }?.asString
        }
}

/** Statements and their revision, so an edit can detect changes made since they were read. */
data class ClaimsForEdit(
    val claims: List<ClaimForEdit>,
    val revisionId: Long?,
)
