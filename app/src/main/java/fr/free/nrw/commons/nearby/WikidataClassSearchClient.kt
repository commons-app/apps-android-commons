package fr.free.nrw.commons.nearby

import fr.free.nrw.commons.upload.depicts.DepictsInterface
import fr.free.nrw.commons.upload.structure.depictions.DepictedItem
import fr.free.nrw.commons.upload.structure.depictions.get
import fr.free.nrw.commons.wikidata.WikidataProperties
import fr.free.nrw.commons.wikidata.model.DepictSearchItem
import io.reactivex.Single
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Searches Wikidata for items that represent classes (`subclass of` / P279) so the new-place
 * wizard does not offer individual instances (such as a specific bridge or a TV series) for P31.
 */
@Singleton
class WikidataClassSearchClient
    @Inject
    constructor(
        private val depictsInterface: DepictsInterface,
    ) {
        /**
         * Searches label matches for [query] and keeps only items with a P279 (`subclass of`)
         * claim, preserving the original `wbsearchentities` relevance order.
         */
        fun searchForClasses(
            query: String,
            limit: Int = DEFAULT_CLASS_SEARCH_LIMIT,
        ): Single<List<DepictedItem>> {
            val language = Locale.getDefault().language
            return depictsInterface
                .searchForDepicts(query, "$limit", language, language, "0")
                .map { response -> response.search.map(DepictSearchItem::id) }
                .flatMap { ids ->
                    if (ids.isEmpty()) {
                        Single.just(emptyList())
                    } else {
                        depictsInterface.getEntities(ids.joinToString("|")).map { entities ->
                            val entityMap = entities.getEntityMap()
                            ids
                                .mapNotNull { id -> entityMap[id] }
                                .filter { entity -> !entity[WikidataProperties.SUBCLASS_OF].isNullOrEmpty() }
                                .map(::DepictedItem)
                        }
                    }
                }
        }

        companion object {
            const val DEFAULT_CLASS_SEARCH_LIMIT: Int = 30
        }
    }
