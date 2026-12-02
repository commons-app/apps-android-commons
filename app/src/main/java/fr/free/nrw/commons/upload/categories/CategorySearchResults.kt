package fr.free.nrw.commons.upload.categories

import android.text.TextUtils
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.category.CategoriesModel
import fr.free.nrw.commons.category.CategoryItem
import fr.free.nrw.commons.repository.UploadRepository
import io.reactivex.Observable
import io.reactivex.Scheduler
import io.reactivex.Single

class CategorySearchResults(
    private val repository: UploadRepository,
    private val ioScheduler: Scheduler,
) {
    /**
     * If media is null : Fetches categories from server according to the term
     * Else : Fetches existing categories by their name, fetches categories from server according
     * to the term and combines both in a list
     */
    fun searchResults(
        term: String,
        media: Media?,
    ): Observable<List<CategoryItem>> {
        if (media == null) {
            return repository
                .searchAll(term, getImageTitleList(), repository.getSelectedDepictions())
                .subscribeOn(ioScheduler)
                .map { removeSpam(it, term) }
        } else {
            return Observable
                .zip(
                    repository
                        .getCategories(repository.getSelectedExistingCategories())
                        .map { list ->
                            list.map {
                                CategoryItem(it.name, it.description, it.thumbnail, true)
                            }
                        },
                    repository.searchAll(term, getImageTitleList(), repository.getSelectedDepictions()),
                ) { it1, it2 ->
                    it1 + it2
                }.subscribeOn(ioScheduler)
                .map { removeSpam(it, term) }
                .map { it.filterNot { categoryItem -> categoryItem.thumbnail == "hidden" } }
        }
    }

    /**
     * Suggestions drop year and date categories (#47). A typed search keeps them below the
     * other results, so a ship or film with a year in its name can still be found (#5749).
     */
    private fun removeSpam(
        items: List<CategoryItem>,
        term: String,
    ): List<CategoryItem> =
        if (term.isEmpty()) {
            items.filter { !repository.isSpammyCategory(it.name) }
        } else {
            val wanted = items.filterNot { CategoriesModel.isUnwantedCategory(it.name) && it.name != term }
            yearsLast(wanted, term)
        }

    /**
     * Moves categories with a year below the others, keeping selected ones and an exact match in
     * place. Results arrive in pieces (first search, then next pages), so this is also applied to
     * the whole list once a next page is added.
     */
    fun yearsLast(
        items: List<CategoryItem>,
        term: String,
    ): List<CategoryItem> = items.sortedBy { !it.isSelected && it.name != term && repository.isSpammyCategory(it.name) }

    /**
     * Next page of results for a typed search, with the same filter as [searchResults].
     * Empty only when there are no more pages.
     */
    fun moreResults(term: String): Single<List<CategoryItem>> =
        repository
            .searchMore(term)
            .subscribeOn(ioScheduler)
            .flatMap { page ->
                val kept = removeSpam(page, term)
                // The filter removed the whole page, so get the next one
                if (page.isNotEmpty() && kept.isEmpty()) moreResults(term) else Single.just(kept)
            }

    /**
     * Returns image title list from UploadItem
     * @return
     */
    private fun getImageTitleList(): List<String> =
        repository
            .getUploads()
            .map { it.uploadMediaDetails[0].captionText }
            .filterNot { TextUtils.isEmpty(it) }
}
