package fr.free.nrw.commons.category

import android.annotation.SuppressLint
import android.text.TextUtils
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.upload.GpsCategoryModel
import fr.free.nrw.commons.upload.structure.depictions.DepictedItem
import fr.free.nrw.commons.utils.StringSortingUtils
import io.reactivex.Completable
import io.reactivex.Observable
import io.reactivex.Single
import io.reactivex.functions.Function4
import io.reactivex.schedulers.Schedulers
import timber.log.Timber
import java.util.Date
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject

/**
 * The model class for categories in upload
 */
class CategoriesModel
    @Inject
    constructor(
        private val categoryClient: CategoryClient,
        private val categoryDao: CategoryRoomDao,
        private val gpsCategoryModel: GpsCategoryModel,
    ) {
        private val selectedCategories: MutableList<CategoryItem> = mutableListOf()

        /**
         * Existing categories which are selected
         */
        private var selectedExistingCategories: MutableList<String> = mutableListOf()

        /**
         * Whether the next [searchMore] page comes from the full text search or the prefix search
         */
        private var textSearchNext = true

        /**
         * Returns true if an item is considered to be a spammy category which should be ignored
         *
         * @param item a category item that needs to be validated to know if it is spammy or not
         * @return
         */
        fun isSpammyCategory(item: String): Boolean {
            val spammyCategory = isUnwantedCategory(item)

            // checks for
            // dd/mm/yyyy or yy
            // yyyy or yy/mm/dd
            // yyyy or yy/mm
            // mm/yyyy or yy
            // for `yy` it is assumed that 20XX is implicit.
            // with separators [., /, -]
            val isIrrelevantCategory =
                item.contains(
                    (
                        """\d{1,2}[-/.]\d{1,2}[-/.]\d{2,4}|\d{2,4}[-/.]\d{1,2}[-/.]\d{1,2}""" +
                            """|\d{2,4}[-/.]\d{1,2}|\d{1,2}[-/.]\d{2,4}"""
                    ).toRegex(),
                )

            if (spammyCategory) {
                return true
            }

            if (isIrrelevantCategory) {
                return true
            }

            val hasYear = item.matches("(.*\\d{4}.*)".toRegex())
            val validYearsRange = item.matches(".*(20[0-9]{2}).*".toRegex())

            // finally if there's 4 digits year exists in XXXX it should only be in 20XX range.
            return hasYear && !validYearsRange
        }

        /**
         * Updates category count in category dao
         * @param item
         */
        @SuppressLint("CheckResult")
        fun updateCategoryCount(item: CategoryItem) {
            Completable
                .fromAction {
                    var category = categoryDao.find(item.name)

                    // Newly used category...
                    if (category == null) {
                        category =
                            Category(
                                null,
                                item.name,
                                item.description,
                                item.thumbnail,
                                Date(),
                                0,
                            )
                    }
                    category.incTimesUsed()
                    categoryDao.save(category)
                }
                // Not disposed with the screen, so the count is still saved when the user leaves it.
                // single() runs updates one at a time, so two quick taps can't both read the old count.
                .subscribeOn(Schedulers.single())
                .subscribe({}, Timber::e)
        }

        /**
         * Regional category search
         * @param term
         * @param imageTitleList
         * @return
         */
        fun searchAll(
            term: String,
            imageTitleList: List<String>,
            selectedDepictions: List<DepictedItem>,
        ): Observable<List<CategoryItem>> =
            suggestionsOrSearch(term, imageTitleList, selectedDepictions)
                .map { it.map { CategoryItem(it.name, it.description, it.thumbnail, false) } }

        private fun suggestionsOrSearch(
            term: String,
            imageTitleList: List<String>,
            selectedDepictions: List<DepictedItem>,
        ): Observable<List<CategoryItem>> =
            if (TextUtils.isEmpty(term)) {
                val lookups = SuggestionLookups()
                Observable
                    .combineLatest(
                        categoriesFromDepiction(selectedDepictions, lookups),
                        gpsCategoryModel.categoriesFromLocation,
                        titleCategories(imageTitleList, lookups),
                        categoryDao.recentCategories(SEARCH_CATS_LIMIT).toObservable(),
                        Function4(::combine),
                    ).flatMap { found ->
                        lookups.errorIfNothingFound(found)?.let { Observable.error<List<CategoryItem>>(it) }
                            ?: Observable.just(found)
                    }
            } else {
                categoriesMatching(term)
            }

        /**
         * Prefix search is alphabetical and capped, so a short word such as "Cat" does not reach
         * "Cats". Also request the plural form, then rank the combined list by similarity to the
         * text the user typed.
         */
        private fun categoriesMatching(term: String): Observable<List<CategoryItem>> {
            categoryClient.resetTextSearch(term)
            textSearchNext = true
            val searches =
                searchPrefixes(term).map { prefix ->
                    categoryClient
                        .searchCategoriesForPrefix(prefix, SEARCH_CATS_LIMIT)
                        .onErrorReturnItem(emptyList())
                        .toObservable()
                }
            return Observable.zip(searches) { results ->
                results
                    .filterIsInstance<List<CategoryItem>>()
                    .flatten()
                    .distinctBy { it.name }
                    .sortedWith(StringSortingUtils.sortBySimilarity(term))
            }
        }

        /**
         * Next page of results for a typed search, shown when the user scrolls to the end.
         * Alternates the full text search, which ignores case, with the next prefix page (#3179).
         * Empty once both are used up.
         */
        fun searchMore(term: String): Single<List<CategoryItem>> =
            Single.defer {
                val textLeft = categoryClient.hasMoreTextSearchPages(term)
                val prefixLeft = categoryClient.hasMorePrefixPages(term)
                val useText = textLeft && (textSearchNext || !prefixLeft)
                val page =
                    when {
                        useText -> categoryClient.nextTextSearchPage(term, SEARCH_CATS_LIMIT)
                        prefixLeft -> categoryClient.nextPrefixPage(term, SEARCH_CATS_LIMIT)
                        else -> return@defer Single.just(emptyList())
                    }
                page
                    .doOnSuccess { textSearchNext = !useText }
                    // A page can be empty when all of it was hidden categories, so try the next one
                    .flatMap { if (it.isEmpty()) searchMore(term) else Single.just(it) }
            }

        /**
         * Returns the typed prefix, plus a trailing "s" when that can name the plural category.
         */
        private fun searchPrefixes(term: String): List<String> =
            if (term.length >= MIN_PLURAL_PREFIX_LENGTH && !term.endsWith("s", ignoreCase = true)) {
                listOf(term, term + "s")
            } else {
                listOf(term)
            }

        /**
         * Fetches details of every category associated with selected depictions, converts them into
         * CategoryItem and returns them in a list.
         * If a selected depiction has no categories, the categories in which its P18 belongs are
         * returned in the list.
         *
         * @param selectedDepictions selected DepictItems
         * @return List of CategoryItem associated with selected depictions
         */
        private fun categoriesFromDepiction(
            selectedDepictions: List<DepictedItem>,
            lookups: SuggestionLookups,
        ): Observable<MutableList<CategoryItem>>? {
            val observables =
                selectedDepictions.map { depictedItem ->
                    if (depictedItem.commonsCategories.isEmpty()) {
                        if (depictedItem.primaryImage == null) {
                            return@map Observable.just(emptyList<CategoryItem>())
                        }
                        Observable
                            .just(
                                depictedItem.primaryImage,
                            ).map { image ->
                                categoryClient
                                    .getCategoriesOfImage(
                                        image,
                                        SEARCH_CATS_LIMIT,
                                    ).map {
                                        it.map { category ->
                                            CategoryItem(
                                                category.name,
                                                category.description,
                                                category.thumbnail,
                                                category.isSelected,
                                            )
                                        }
                                    }.blockingGet()
                            }.flatMapIterable { it }
                            .toList()
                            .toObservable()
                    } else {
                        Observable
                            .fromIterable(
                                depictedItem.commonsCategories,
                            ).map { categoryItem ->
                                categoryClient
                                    .getCategoriesByName(
                                        categoryItem.name,
                                        categoryItem.name,
                                        SEARCH_CATS_LIMIT,
                                    ).blockingGet()
                            }.filter { it.isNotEmpty() }
                            .map { categories ->
                                val category = categories.first()
                                CategoryItem(
                                    category.name,
                                    category.description,
                                    category.thumbnail,
                                    category.isSelected,
                                )
                            }.toList()
                            .toObservable()
                    }
                }
            return Observable
                .concat(observables.map { lookups.skipOnError(it, mutableListOf()) })
                .scan(mutableListOf<CategoryItem>()) { accumulator, currentList ->
                    accumulator.apply { addAll(currentList) }
                }
        }

        /**
         * Fetches details of every category by their name, converts them into
         * CategoryItem and returns them in a list.
         *
         * @param categoryNames selected Categories
         * @return List of CategoryItem
         */
        fun getCategoriesByName(categoryNames: List<String>): Observable<MutableList<CategoryItem>>? =
            Observable
                .fromIterable(categoryNames)
                .map { categoryName ->
                    buildCategories(categoryName)
                }.filter { categoryItem ->
                    categoryItem.name != "Hidden"
                }.toList()
                .toObservable()

        /**
         * Fetches the categories and converts them into CategoryItem
         */
        fun buildCategories(categoryName: String): CategoryItem =
            categoryClient
                .getCategoriesByName(
                    categoryName,
                    categoryName,
                    SEARCH_CATS_LIMIT,
                ).map {
                    if (it.isNotEmpty()) {
                        CategoryItem(
                            it[0].name,
                            it[0].description,
                            it[0].thumbnail,
                            it[0].isSelected,
                        )
                    } else {
                        CategoryItem(
                            "Hidden",
                            "Hidden",
                            "hidden",
                            false,
                        )
                    }
                }.blockingGet()

        private fun combine(
            depictionCategories: List<CategoryItem>,
            locationCategories: List<CategoryItem>,
            titles: List<CategoryItem>,
            recents: List<CategoryItem>,
        ) = depictionCategories + locationCategories + titles + recents

        /**
         * Returns title based categories
         * @param titleList
         * @return
         */
        private fun titleCategories(
            titleList: List<String>,
            lookups: SuggestionLookups,
        ) = if (titleList.isNotEmpty()) {
            // A multi-upload often has the same caption on every picture, search it once (#5316).
            // Each search blocks its thread, so run up to 3 at a time, the most Wikimedia's API
            // rate limits ask for, instead of one after another (#7438)
            Observable
                .fromIterable(titleList.distinct())
                .concatMapEager(
                    { getTitleCategories(it, lookups).subscribeOn(Schedulers.io()) },
                    MAX_PARALLEL_TITLE_SEARCHES,
                    MAX_PARALLEL_TITLE_SEARCHES,
                ).toList()
                .map { it.flatten() }
                .toObservable()
        } else {
            Observable.just(emptyList())
        }

        /**
         * Return category for single title
         * @param title
         * @return
         */
        private fun getTitleCategories(
            title: String,
            lookups: SuggestionLookups,
        ): Observable<List<CategoryItem>> =
            lookups.skipOnError(
                categoryClient.searchCategories(title, SEARCH_CATS_LIMIT).toObservable(),
                emptyList(),
            )

        /**
         * Handles category item selection
         * @param item
         */
        fun onCategoryItemClicked(
            item: CategoryItem,
            media: Media?,
        ) {
            if (media == null) {
                updateSelection(item)
                return
            }

            val isExistingCategory = media.categories?.contains(item.name) == true
            when {
                item.isSelected && isExistingCategory -> selectedExistingCategories.add(item.name)
                item.isSelected -> updateSelection(item)
                isExistingCategory -> {
                    selectedExistingCategories.remove(item.name)
                    restoreCategoryIfMissing(item, media)
                }
                else -> selectedCategories.remove(item)
            }
        }

        private fun restoreCategoryIfMissing(
            item: CategoryItem,
            media: Media,
        ) {
            val categories = media.categories ?: return
            if (!categories.contains(item.name)) {
                media.categories = listOf(item.name) + categories
            }
        }

        private fun updateSelection(item: CategoryItem) {
            if (item.isSelected) {
                selectedCategories.add(item)
                updateCategoryCount(item)
            } else {
                selectedCategories.remove(item)
            }
        }

        /**
         * Get Selected Categories
         * @return
         */
        fun getSelectedCategories(): List<CategoryItem> = selectedCategories

        /**
         * Cleanup the existing in memory cache's
         */
        fun cleanUp() {
            selectedCategories.clear()
            selectedExistingCategories.clear()
        }

        companion object {
            const val SEARCH_CATS_LIMIT = 25
            private const val MIN_PLURAL_PREFIX_LENGTH = 3
            private const val MAX_PARALLEL_TITLE_SEARCHES = 3

            /**
             * Categories that are never useful for an upload, even when searched for, such as
             * Media_needing_categories_as_of_16_June_2017 (#750) or Photographs taken on 2015-11-08 (#4901)
             */
            fun isUnwantedCategory(item: String): Boolean =
                item.matches("(.*)needing(.*)".toRegex()) ||
                    item.matches("(.*)taken on(.*)".toRegex())
        }

        /**
         * The caption and depiction lookups of one suggestions load. A failed lookup is skipped so
         * it doesn't remove the other suggestions, but its error is kept so that a load which found
         * nothing at all (offline, server down) still shows the load error (#6652).
         */
        private class SuggestionLookups {
            private val firstError = AtomicReference<Throwable>()

            fun <T : Any> skipOnError(
                lookup: Observable<T>,
                nothingFound: T,
            ): Observable<T> =
                lookup.onErrorReturn { error ->
                    firstError.compareAndSet(null, error)
                    nothingFound
                }

            fun errorIfNothingFound(found: List<CategoryItem>): Throwable? =
                firstError.get()?.takeIf {
                    found.isEmpty()
                }
        }

        /**
         * Provides selected existing categories
         *
         * @return selected existing categories
         */
        fun getSelectedExistingCategories(): List<String> = selectedExistingCategories

        /**
         * Initialize existing categories
         *
         * @param selectedExistingCategories existing categories
         */
        fun setSelectedExistingCategories(selectedExistingCategories: MutableList<String>) {
            this.selectedExistingCategories = selectedExistingCategories
        }
    }
