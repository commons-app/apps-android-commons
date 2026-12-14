package fr.free.nrw.commons.category

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.reactivex.Completable
import io.reactivex.Single

@Dao
abstract class CategoryRoomDao {
    @Query("SELECT * FROM categories ORDER BY last_used DESC LIMIT :limit")
    abstract fun getAll(limit: Int): Single<List<CategoryRoomEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun insert(category: CategoryRoomEntity)

    @Query("SELECT * FROM categories WHERE name = :name")
    abstract fun findEntity(name: String): CategoryRoomEntity?

    @Query("SELECT EXISTS (SELECT 1 FROM categories WHERE name = :name)")
    abstract fun findCategory(name: String): Boolean

    @Query("DELETE FROM categories")
    abstract fun deleteAll(): Completable

    fun recentCategories(limit: Int): Single<List<CategoryItem>> =
        getAll(limit).map { entities ->
            entities.map { CategoryItem(it.name, it.description, it.thumbnail, false) }
        }

    fun find(name: String): Category? =
        findEntity(name)?.let {
            Category(null, it.name, it.description, it.thumbnail, it.lastUsed, it.timesUsed)
        }

    fun save(category: Category) {
        val name = checkNotNull(category.name)
        insert(
            CategoryRoomEntity(
                id = findEntity(name)?.id ?: 0,
                name = name,
                description = category.description,
                thumbnail = category.thumbnail,
                lastUsed = category.lastUsed,
                timesUsed = category.timesUsed,
            ),
        )
    }
}
