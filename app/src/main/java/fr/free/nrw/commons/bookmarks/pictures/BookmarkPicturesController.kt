package fr.free.nrw.commons.bookmarks.pictures

import fr.free.nrw.commons.Media
import fr.free.nrw.commons.bookmarks.models.Bookmark
import fr.free.nrw.commons.media.MediaClient
import io.reactivex.Observable
import io.reactivex.Single
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BookmarkPicturesController
    @Inject
    constructor(
        private val mediaClient: MediaClient,
        private val bookmarkDao: BookmarkPicturesRoomDao,
    ) {
        private var currentBookmarks: List<Bookmark> = listOf()

        /**
         * Loads the Media objects from the raw data stored in DB and the API.
         * @return a list of bookmarked Media object
         */
        fun loadBookmarkedPictures(): Single<List<Media>> =
            bookmarkDao.getAllBookmarks().flatMap { bookmarks ->
                currentBookmarks = bookmarks
                Observable
                    .fromIterable(bookmarks)
                    .flatMap {
                        mediaClient
                            .getMedia(it.mediaName)
                            .toObservable()
                            .onErrorResumeNext(Observable.empty())
                    }.toList()
            }

        fun needRefreshBookmarkedPictures(): Single<Boolean> =
            bookmarkDao.getAllBookmarks().map { it.size != currentBookmarks.size }

        fun stop() = Unit
    }
