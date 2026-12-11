package fr.free.nrw.commons.bookmarks.pictures

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import fr.free.nrw.commons.bookmarks.models.Bookmark
import io.reactivex.Single

@Dao
abstract class BookmarkPicturesRoomDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun insert(bookmark: BookmarkPictureRoomEntity)

    @Delete
    abstract fun delete(bookmark: BookmarkPictureRoomEntity)

    @Query("SELECT * FROM bookmarks")
    abstract fun getAll(): Single<List<BookmarkPictureRoomEntity>>

    @Query("SELECT EXISTS (SELECT 1 FROM bookmarks WHERE media_name = :mediaName)")
    abstract fun findBookmarkByName(mediaName: String): Boolean

    fun getAllBookmarks(): Single<List<Bookmark>> =
        getAll().map { entities -> entities.map { Bookmark(it.mediaName, it.mediaCreator) } }

    fun findBookmark(bookmark: Bookmark?): Single<Boolean> {
        if (bookmark == null) {
            return Single.just(false)
        }
        return Single.fromCallable { findBookmarkByName(bookmark.mediaName) }
    }

    fun updateBookmark(bookmark: Bookmark): Single<Boolean> =
        Single.fromCallable {
            val entity = BookmarkPictureRoomEntity(bookmark.mediaName, bookmark.mediaCreator)
            val bookmarkExists = findBookmarkByName(bookmark.mediaName)
            if (bookmarkExists) {
                delete(entity)
            } else {
                insert(entity)
            }
            !bookmarkExists
        }
}
