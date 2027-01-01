package fr.free.nrw.commons.media

import android.os.Bundle
import android.os.Parcelable
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentStatePagerAdapter
import fr.free.nrw.commons.media.MediaDetailFragment.Companion.forMedia
import timber.log.Timber

private const val OPTIONS_MENU_INVALIDATION_DELAY_MS = 5L

// FragmentStatePagerAdapter allows user to swipe across collection of images (no. of images undetermined)
class MediaDetailAdapter(
    val mediaDetailPagerFragment: MediaDetailPagerFragment,
    fm: FragmentManager,
) : FragmentStatePagerAdapter(fm) {
    /**
     * Keeps track of the current displayed fragment.
     */
    private var currentFragment: Fragment? = null
    private var currentPosition: Int = 0

    override fun getItem(i: Int): Fragment {
        if (i == 0) {
            // See bug https://code.google.com/p/android/issues/detail?id=27526
            if (mediaDetailPagerFragment.activity == null) {
                Timber.d("Skipping getItem. Returning as activity is destroyed!")
                return Fragment()
            }
            mediaDetailPagerFragment.binding?.mediaDetailsPager?.postDelayed(
                {
                    if (mediaDetailPagerFragment.activity != null) {
                        mediaDetailPagerFragment.requireActivity().invalidateOptionsMenu()
                    }
                },
                OPTIONS_MENU_INVALIDATION_DELAY_MS,
            )
        }
        return if (mediaDetailPagerFragment.isFromFeaturedRootFragment) {
            forMedia(
                mediaDetailPagerFragment.position + i,
                mediaDetailPagerFragment.editable,
                mediaDetailPagerFragment.isFeaturedImage,
                mediaDetailPagerFragment.isWikipediaButtonDisplayed,
            )
        } else {
            forMedia(
                i,
                mediaDetailPagerFragment.editable,
                mediaDetailPagerFragment.isFeaturedImage,
                mediaDetailPagerFragment.isWikipediaButtonDisplayed,
            )
        }
    }

    override fun getCount(): Int {
        if (mediaDetailPagerFragment.activity == null) {
            Timber.d("Skipping getCount. Returning as activity is destroyed!")
            return 0
        }
        return mediaDetailPagerFragment.mediaDetailProvider!!.getTotalMediaCount()
    }

    /**
     * The superclass keeps the state of every page that was swiped past, and all of it ends up in
     * the activity's saved state. After enough swiping that is too large to save and the app crashes
     * with TransactionTooLargeException, so the history is left out. Pages that still exist are
     * restored as before, and other pages are created again when swiped to.
     */
    override fun saveState(): Parcelable? = (super.saveState() as Bundle?)?.apply { remove("states") }

    /**
     * If current fragment is of type MediaDetailFragment, return it, otherwise return null.
     *
     * @return MediaDetailFragment
     */
    val currentMediaDetailFragment: MediaDetailFragment?
        get() = currentFragment as? MediaDetailFragment

    /**
     * Called to inform the adapter of which item is currently considered to be the "primary", that
     * is the one show to the user as the current page.
     */
    override fun setPrimaryItem(
        container: ViewGroup,
        position: Int,
        obj: Any,
    ) {
        // Update the current fragment if changed
        if (currentFragment !== obj) {
            currentMediaDetailFragment?.let {
                mediaDetailPagerFragment.onPrimaryMediaChanging(currentPosition, it)
            }
            currentFragment = (obj as Fragment)
        }
        currentPosition = position
        super.setPrimaryItem(container, position, obj)
    }
}
