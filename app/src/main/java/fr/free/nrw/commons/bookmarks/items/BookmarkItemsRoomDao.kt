package fr.free.nrw.commons.bookmarks.items

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import fr.free.nrw.commons.category.CategoryItem
import fr.free.nrw.commons.upload.structure.depictions.DepictedItem
import fr.free.nrw.commons.utils.arrayToString
import fr.free.nrw.commons.utils.stringToArray
import io.reactivex.Single

@Dao
abstract class BookmarkItemsRoomDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun insert(depictedItem: BookmarkItemsRoomEntity)

    @Delete
    abstract fun delete(depictedItem: BookmarkItemsRoomEntity)

    @Query("SELECT * FROM bookmarksItems")
    abstract fun getAll(): Single<List<BookmarkItemsRoomEntity>>

    @Query("SELECT EXISTS (SELECT 1 FROM bookmarksItems WHERE item_id = :itemId)")
    abstract fun findBookmarkItem(itemId: String?): Boolean

    fun getAllBookmarksItems(): Single<List<DepictedItem>> = getAll().map { entities -> entities.map(::fromEntity) }

    fun findBookmark(itemId: String?): Single<Boolean> = Single.fromCallable { findBookmarkItem(itemId) }

    fun updateBookmarkItem(depictedItem: DepictedItem): Single<Boolean> =
        Single.fromCallable {
            val entity = toEntity(depictedItem)
            val bookmarkExists = findBookmarkItem(depictedItem.id)
            if (bookmarkExists) {
                delete(entity)
            } else {
                insert(entity)
            }
            !bookmarkExists
        }

    private fun fromEntity(entity: BookmarkItemsRoomEntity) =
        DepictedItem(
            entity.name,
            entity.description,
            entity.imageUrl,
            stringToArray(entity.instanceOfs),
            convertToCategoryItems(
                stringToArray(entity.categoryNames),
                stringToArray(entity.categoryDescriptions),
                stringToArray(entity.categoryThumbnails),
            ),
            entity.isSelected,
            entity.id,
        )

    private fun convertToCategoryItems(
        categoryNameList: List<String>,
        categoryDescriptionList: List<String>,
        categoryThumbnailList: List<String>,
    ): List<CategoryItem> =
        categoryNameList.mapIndexed { index, name ->
            CategoryItem(
                name = name,
                description = categoryDescriptionList.getOrNull(index),
                thumbnail = categoryThumbnailList.getOrNull(index),
                isSelected = false,
            )
        }

    private fun toEntity(depictedItem: DepictedItem) =
        BookmarkItemsRoomEntity(
            depictedItem.name,
            depictedItem.description,
            depictedItem.imageUrl,
            arrayToString(depictedItem.instanceOfs).orEmpty(),
            arrayToString(depictedItem.commonsCategories.map { it.name }).orEmpty(),
            arrayToString(depictedItem.commonsCategories.map { it.description }).orEmpty(),
            arrayToString(depictedItem.commonsCategories.map { it.thumbnail }).orEmpty(),
            depictedItem.isSelected,
            depictedItem.id,
        )
}
