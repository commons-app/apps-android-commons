package fr.free.nrw.commons.upload.structure.depictions

import fr.free.nrw.commons.di.CommonsApplicationModule.Companion.IO_THREAD
import fr.free.nrw.commons.explore.depictions.DepictsClient
import fr.free.nrw.commons.explore.depictions.normalizeWikipediaTitle
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.repository.UploadRepository
import io.github.coordinates2country.Coordinates2Country
import io.reactivex.Flowable
import io.reactivex.Scheduler
import io.reactivex.Single
import io.reactivex.processors.BehaviorProcessor
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * The model class for depictions in upload
 */
@Singleton
class DepictModel
    @Inject
    constructor(
        private val depictsClient: DepictsClient,
        @param:Named(IO_THREAD) private val deadlineScheduler: Scheduler,
    ) {
        val nearbyPlaces: BehaviorProcessor<List<Place>> = BehaviorProcessor.createDefault(emptyList())

        companion object {
            private const val SEARCH_DEPICTS_LIMIT = 25
            private const val FALLBACK_DEADLINE_SECONDS = 8L
        }

        /**
         * Search for depictions
         */
        fun searchAllEntities(
            query: String,
            repository: UploadRepository,
        ): Flowable<List<DepictedItem>> =
            if (query.isBlank()) {
                nearbyPlaces.switchMap { places: List<Place> ->
                    val qids = mutableSetOf<String>()
                    for (place in places) {
                        place.wikiDataEntityId?.let { qids.add(it) }
                    }
                    repository.getUploads().forEach { item ->
                        if (item.gpsCoords != null && item.gpsCoords?.imageCoordsExists == true) {
                            Coordinates2Country
                                .countryQID(
                                    item.gpsCoords!!.decLatitude,
                                    item.gpsCoords!!.decLongitude,
                                )?.let { qids.add("Q$it") }
                        }
                    }
                    getPlaceDepictions(ArrayList(qids)).toFlowable()
                }
            } else {
                networkItems(query)
            }

        /**
         * Provides [DepictedItem] instances via a [Single] for a given list of ids, providing an
         * empty list if no places/country are provided or if there is an error
         */
        fun getPlaceDepictions(qids: List<String>): Single<List<DepictedItem>> =
            qids.toIds().let { ids ->
                if (ids.isNotEmpty()) {
                    depictsClient
                        .getEntities(ids)
                        .map {
                            it
                                .getEntityMap()
                                .values
                                .mapIndexed { index, entity -> DepictedItem(entity) }
                        }.onErrorResumeWithEmptyList()
                } else {
                    Single.just(emptyList())
                }
            }

        fun getDepictions(ids: String): Single<List<DepictedItem>> =
            if (ids.isNotEmpty()) {
                depictsClient
                    .getEntities(ids)
                    .map {
                        it
                            .getEntityMap()
                            .values
                            .mapIndexed { _, entity -> DepictedItem(entity) }
                    }.onErrorResumeWithEmptyList()
            } else {
                Single.just(emptyList())
            }

        private fun networkItems(query: String): Flowable<List<DepictedItem>> =
            depictsClient
                .searchForDepictions(query, SEARCH_DEPICTS_LIMIT, 0)
                .onErrorResumeWithEmptyList()
                .flatMapPublisher { results ->
                    val wikidataResults = Flowable.just(results)
                    val normalizedQuery = normalizeWikipediaTitle(query)
                    if (results.any { it.name == normalizedQuery }) {
                        wikidataResults
                    } else {
                        val fallback =
                            depictsClient
                                .searchForUnlinkedWikipediaArticle(query)
                                .timeout(FALLBACK_DEADLINE_SECONDS, TimeUnit.SECONDS, deadlineScheduler)
                                .onErrorResumeWithEmptyList()
                                .map { unlinked -> (unlinked + results).distinctBy(DepictedItem::id) }
                                .filter { merged -> merged.map(DepictedItem::id) != results.map(DepictedItem::id) }
                                .toFlowable()
                        Flowable.concat(wikidataResults, fallback)
                    }
                }

        fun cleanUp() {
            nearbyPlaces.offer(emptyList())
        }
    }

private fun List<String>.toIds() = mapNotNull { it }.joinToString("|")

private fun <T> Single<List<T>>.onErrorResumeWithEmptyList() =
    onErrorResumeNext { t: Throwable ->
        Single.just(emptyList<T>()).also { Timber.e(t) }
    }
