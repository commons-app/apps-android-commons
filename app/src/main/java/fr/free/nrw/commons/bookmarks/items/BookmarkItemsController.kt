package fr.free.nrw.commons.bookmarks.items

import fr.free.nrw.commons.upload.structure.depictions.DepictedItem
import io.reactivex.Single
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Handles loading bookmarked items from Database
 */
@Singleton
class BookmarkItemsController
    @Inject
    constructor() {
        @JvmField
        @Inject
        var bookmarkItemsDao: BookmarkItemsRoomDao? = null

        /**
         * Load from DB the bookmarked items
         * @return a list of DepictedItem objects.
         */
        fun loadFavoritesItems(): Single<List<DepictedItem>> =
            bookmarkItemsDao?.getAllBookmarksItems() ?: Single.just(emptyList())
    }
