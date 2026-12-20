package fr.free.nrw.commons.nearby

import androidx.lifecycle.LifecycleCoroutineScope
import fr.free.nrw.commons.R
import fr.free.nrw.commons.bookmarks.locations.BookmarkLocationsDao
import fr.free.nrw.commons.bookmarks.locations.bookmarkKey
import kotlinx.coroutines.launch
import timber.log.Timber

object NearbyUtil {
    fun getBookmarkLocationExists(
        bookmarksLocationsDao: BookmarkLocationsDao,
        place: Place,
        scope: LifecycleCoroutineScope?,
        bottomSheetAdapter: BottomSheetAdapter,
    ) {
        scope?.launch {
            val isBookmarked = bookmarksLocationsDao.findBookmarkLocation(place.bookmarkKey())
            Timber.i("isBookmarked: $isBookmarked")
            if (isBookmarked) {
                bottomSheetAdapter.updateBookmarkIcon(R.drawable.ic_round_star_filled_24px)
            } else {
                bottomSheetAdapter.updateBookmarkIcon(R.drawable.ic_round_star_border_24px)
            }
        }
    }
}
