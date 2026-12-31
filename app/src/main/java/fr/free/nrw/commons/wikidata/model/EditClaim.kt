package fr.free.nrw.commons.wikidata.model

/** A statement to add or a request to remove an existing statement from an entity. */
sealed interface ClaimEdit

data class EditClaim(
    val claims: List<ClaimEdit>,
) {
    companion object {
        /** Builds one entity edit containing the new statements and any removals. */
        @JvmStatic
        @JvmOverloads
        fun from(
            entityIds: List<String>,
            propertyName: String,
            claimIdsToRemove: List<String> = emptyList(),
        ): EditClaim {
            val list = mutableListOf<ClaimEdit>()
            entityIds.forEach {
                list.add(
                    StatementPartial(
                        mainSnak =
                            SnakPartial(
                                snakType = "value",
                                property = propertyName,
                                dataValue =
                                    DataValue.EntityId(
                                        WikiBaseEntityValue(
                                            entityType = "item",
                                            id = it,
                                            numericId = it.removePrefix("Q").toLong(),
                                        ),
                                    ),
                            ),
                        type = "statement",
                        rank = "preferred",
                    ),
                )
            }
            return EditClaim(list + RemoveClaim.from(claimIdsToRemove).claims)
        }
    }
}
