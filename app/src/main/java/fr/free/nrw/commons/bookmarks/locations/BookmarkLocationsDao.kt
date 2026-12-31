package fr.free.nrw.commons.bookmarks.locations

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import fr.free.nrw.commons.nearby.NearbyController
import fr.free.nrw.commons.nearby.Place

/**
 * DAO for managing bookmark locations in the database.
 */
@Dao
abstract class BookmarkLocationsDao {
    /**
     * Adds or updates a bookmark location in the database.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun addBookmarkLocation(bookmarkLocation: BookmarksLocations)

    /**
     * Fetches all bookmark locations from the database.
     */
    @Query("SELECT * FROM bookmarks_locations")
    abstract suspend fun getAllBookmarksLocations(): List<BookmarksLocations>

    /**
     * Checks if a bookmark location exists by its unique key.
     */
    @Query("SELECT EXISTS (SELECT 1 FROM bookmarks_locations WHERE location_key = :key)")
    abstract suspend fun findBookmarkLocation(key: String?): Boolean

    /**
     * Deletes a bookmark location from the database.
     */
    @Delete
    abstract suspend fun deleteBookmarkLocation(bookmarkLocation: BookmarksLocations)

    /**
     * Adds or removes a bookmark location and updates markers.
     * @return `true` if added, `false` if removed.
     */
    suspend fun updateBookmarkLocation(bookmarkLocation: Place): Boolean {
        val bookmark = bookmarkLocation.toBookmarksLocations()
        val exists = findBookmarkLocation(bookmark.locationKey)

        if (exists) {
            deleteBookmarkLocation(bookmark)
            NearbyController.updateMarkerLabelListBookmark(bookmarkLocation, false)
        } else {
            addBookmarkLocation(bookmark)
            NearbyController.updateMarkerLabelListBookmark(bookmarkLocation, true)
        }

        return !exists
    }

    /**
     * Fetches all bookmark locations as `Place` objects.
     */
    suspend fun getAllBookmarksLocationsPlace(): List<Place> = getAllBookmarksLocations().map { it.toPlace() }
}
