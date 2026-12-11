package fr.free.nrw.commons.explore.recentsearches

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import fr.free.nrw.commons.explore.models.RecentSearch
import io.reactivex.Completable
import io.reactivex.Single

@Dao
abstract class RecentSearchesRoomDao {
    @Query("SELECT * FROM recent_searches ORDER BY last_used DESC LIMIT :limit")
    abstract fun getAll(limit: Int): Single<List<RecentSearchRoomEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun insert(recentSearch: RecentSearchRoomEntity)

    @Query("SELECT * FROM recent_searches WHERE name = :query")
    abstract fun findEntity(query: String): RecentSearchRoomEntity?

    @Query("DELETE FROM recent_searches")
    abstract fun deleteTable(): Completable

    @Query("DELETE FROM recent_searches WHERE name = :query")
    abstract fun delete(query: String): Completable

    fun recentSearches(limit: Int): Single<List<String>> = getAll(limit).map { searches -> searches.map { it.query } }

    fun save(recentSearch: RecentSearch): Completable =
        Completable.fromAction {
            insert(
                RecentSearchRoomEntity(
                    id = findEntity(recentSearch.query)?.id ?: 0,
                    query = recentSearch.query,
                    lastSearched = recentSearch.lastSearched,
                ),
            )
        }
}
