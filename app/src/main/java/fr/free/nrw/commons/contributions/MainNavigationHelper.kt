package fr.free.nrw.commons.contributions

import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import fr.free.nrw.commons.R
import fr.free.nrw.commons.bookmarks.BookmarkFragment
import fr.free.nrw.commons.contributions.ContributionsFragment.Companion.newInstance
import fr.free.nrw.commons.contributions.MainActivity.ActiveFragment
import fr.free.nrw.commons.explore.ExploreFragment
import fr.free.nrw.commons.kvstore.loginSkipped
import fr.free.nrw.commons.navtab.MoreBottomSheetFragment
import fr.free.nrw.commons.navtab.MoreBottomSheetLoggedOutFragment
import fr.free.nrw.commons.navtab.NavTab
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.nearby.fragments.NearbyParentFragment
import fr.free.nrw.commons.nearby.fragments.NearbyParentFragment.NearbyParentFragmentInstanceReadyCallback

/**
 * Handles fragment transactions, back-stack navigation, state restoration,
 * and cross-tab map loading for [MainActivity].
 */
class MainNavigationHelper(
    private val activity: MainActivity,
    val tabHandler: MainTabHandler,
) {
    var contributionsFragment: ContributionsFragment? = null
    var nearbyParentFragment: NearbyParentFragment? = null
    var exploreFragment: ExploreFragment? = null
    var bookmarkFragment: BookmarkFragment? = null
    var activeFragment: ActiveFragment? = null

    /**
     * Loads the fragment into the main container, handling tab deduplication,
     * scroll-to-top on reselection, and bottom sheet presentation when fragment is null.
     */
    fun loadFragment(
        fragment: Fragment?,
        showBottom: Boolean,
        args: Bundle? = null,
    ): Boolean {
        if (fragment == null) {
            val isLoggedOut = activity.applicationKvStore?.loginSkipped == true
            val tag = if (isLoggedOut) "MoreBottomSheetLoggedOut" else "MoreBottomSheet"
            val fm = activity.supportFragmentManager
            // The sheet is added at once with showNow, so a second quick tap on "More"
            // finds it and does not open a second sheet on top of it.
            if (showBottom && fm.findFragmentByTag(tag) == null) {
                val bottomSheet =
                    if (isLoggedOut) {
                        MoreBottomSheetLoggedOutFragment()
                    } else {
                        MoreBottomSheetFragment()
                    }
                bottomSheet.showNow(fm, tag)
            }
        } else if (args != null) {
            fragment.arguments = args
            performLoad(fragment, args)
        } else {
            performLoad(fragment, null)
        }
        return fragment != null
    }

    private fun performLoad(
        fragment: Fragment,
        args: Bundle?,
    ) {
        val tag = fragment.javaClass.simpleName
        val fm = activity.supportFragmentManager
        val existing = fm.findFragmentByTag(tag)
        val hasZoom = args?.containsKey("prev_zoom") == true
        if (hasZoom && existing != null) {
            when (existing) {
                is ExploreFragment -> existing.onNearbyMapDataReceived(args)
                is NearbyParentFragment -> existing.onExploreMapDataReceived(args)
            }
        }
        if (isSameTab(fragment)) {
            if (!hasZoom && fragment is ContributionsFragment) {
                contributionsFragment?.scrollToTop()
            }
            return
        }

        val transaction = fm.beginTransaction()
        hideActiveFragment(transaction)

        if (existing != null) {
            transaction.show(existing)
            updateActiveFragment(existing)
        } else {
            transaction.add(R.id.fragmentContainer, fragment, tag)
            updateActiveFragment(fragment)
        }
        transaction.commit()
    }

    private fun hideActiveFragment(transaction: androidx.fragment.app.FragmentTransaction) {
        val current =
            when (activeFragment) {
                ActiveFragment.CONTRIBUTIONS -> contributionsFragment
                ActiveFragment.NEARBY -> nearbyParentFragment
                ActiveFragment.EXPLORE -> exploreFragment
                ActiveFragment.BOOKMARK -> bookmarkFragment
                ActiveFragment.MORE, null -> null
            }
        if (current != null && current.isAdded) {
            transaction.hide(current)
        }
    }

    /**
     * Checks if the fragment represents the currently active tab, scrolling to top if so.
     */
    private fun isSameTab(fragment: Fragment): Boolean {
        if (fragment is ContributionsFragment && activeFragment == ActiveFragment.CONTRIBUTIONS) {
            return true
        }
        return (fragment is NearbyParentFragment && activeFragment == ActiveFragment.NEARBY) ||
            (fragment is ExploreFragment && activeFragment == ActiveFragment.EXPLORE) ||
            (fragment is BookmarkFragment && activeFragment == ActiveFragment.BOOKMARK)
    }

    /**
     * Updates active fragment references and current [ActiveFragment] state.
     */
    private fun updateActiveFragment(fragment: Fragment) {
        when (fragment) {
            is ContributionsFragment -> {
                contributionsFragment = fragment
                activeFragment = ActiveFragment.CONTRIBUTIONS
            }
            is NearbyParentFragment -> {
                nearbyParentFragment = fragment
                activeFragment = ActiveFragment.NEARBY
            }
            is ExploreFragment -> {
                exploreFragment = fragment
                activeFragment = ActiveFragment.EXPLORE
            }
            is BookmarkFragment -> {
                bookmarkFragment = fragment
                activeFragment = ActiveFragment.BOOKMARK
            }
        }
    }

    /**
     * Clears fragment references to prevent memory leaks when switching tabs.
     */
    fun freeUpFragments() {
        nearbyParentFragment = null
        exploreFragment = null
        bookmarkFragment = null
    }

    /**
     * Restores the active tab and fragment from saved instance state.
     */
    fun restoreActiveFragment(fragmentName: String) {
        when (fragmentName) {
            ActiveFragment.CONTRIBUTIONS.name -> {
                activity.title = activity.getString(R.string.contributions_fragment)
                loadFragment(newInstance(), false)
            }
            ActiveFragment.NEARBY.name -> {
                activity.title = activity.getString(R.string.nearby_fragment)
                loadFragment(NearbyParentFragment.newInstance(), false)
            }
            ActiveFragment.EXPLORE.name -> {
                activity.title = activity.getString(R.string.navigation_item_explore)
                loadFragment(ExploreFragment.newInstance(), false)
            }
            ActiveFragment.BOOKMARK.name -> {
                activity.title = activity.getString(R.string.bookmarks)
                loadFragment(BookmarkFragment.newInstance(), false)
            }
        }
    }

    /**
     * Registers and returns an [OnBackPressedCallback] for custom tab back-stack routing.
     */
    fun setupBackNavigation(): OnBackPressedCallback {
        val callback =
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    val dispatchSystemBack = {
                        isEnabled = false
                        activity.onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                    when (activeFragment) {
                        ActiveFragment.CONTRIBUTIONS -> {
                            if (contributionsFragment?.backButtonClicked() != true) {
                                dispatchSystemBack()
                            }
                        }
                        ActiveFragment.NEARBY -> {
                            if (nearbyParentFragment?.backButtonClicked() != true) {
                                nearbyParentFragment?.let {
                                    activity.supportFragmentManager
                                        .beginTransaction()
                                        .remove(it)
                                        .commit()
                                }
                                tabHandler.setSelectedItemId(NavTab.CONTRIBUTIONS.code())
                            }
                        }
                        ActiveFragment.EXPLORE -> {
                            if (exploreFragment?.onBackPressed() != true) {
                                if (activity.applicationKvStore?.loginSkipped == true) {
                                    dispatchSystemBack()
                                } else {
                                    tabHandler.setSelectedItemId(NavTab.CONTRIBUTIONS.code())
                                }
                            }
                        }
                        ActiveFragment.BOOKMARK -> {
                            if (bookmarkFragment?.onBackPressed() != true) {
                                tabHandler.setSelectedItemId(NavTab.CONTRIBUTIONS.code())
                            }
                        }
                        else -> dispatchSystemBack()
                    }
                }
            }
        activity.onBackPressedDispatcher.addCallback(activity, callback)
        return callback
    }

    /**
     * Handles Up navigation from the toolbar.
     */
    fun onSupportNavigateUp(): Boolean {
        if (activeFragment == ActiveFragment.CONTRIBUTIONS) {
            if (contributionsFragment?.backButtonClicked() != true) {
                return false
            }
        } else {
            activity.onBackPressedDispatcher.onBackPressed()
            tabHandler.showTabs()
        }
        return true
    }

    /**
     * Centers the Nearby map on the specified place once the fragment is ready.
     */
    fun centerMapToPlace(place: Place?) {
        tabHandler.setSelectedItemId(NavTab.NEARBY.code())
        nearbyParentFragment?.setNearbyParentFragmentInstanceReadyCallback(
            object : NearbyParentFragmentInstanceReadyCallback {
                override fun onReady() {
                    nearbyParentFragment?.centerMapToPlace(place)
                }
            },
        )
    }
}

/**
 * Launches the Explore map with coordinates and zoom level passed from Nearby.
 */
fun MainNavigationHelper.loadExploreMapFromNearby(
    zoom: Double,
    latitude: Double,
    longitude: Double,
) {
    val bundle =
        Bundle().apply {
            putDouble("prev_zoom", zoom)
            putDouble("prev_latitude", latitude)
            putDouble("prev_longitude", longitude)
        }
    loadFragment(ExploreFragment.newInstance(), false, bundle)
    tabHandler.setSelectedItemId(NavTab.EXPLORE.code())
}

/**
 * Launches the Nearby map with coordinates and zoom level passed from Explore.
 */
fun MainNavigationHelper.loadNearbyMapFromExplore(
    zoom: Double,
    latitude: Double,
    longitude: Double,
) {
    val bundle =
        Bundle().apply {
            putDouble("prev_zoom", zoom)
            putDouble("prev_latitude", latitude)
            putDouble("prev_longitude", longitude)
        }
    loadFragment(NearbyParentFragment.newInstance(), false, bundle)
    tabHandler.setSelectedItemId(NavTab.NEARBY.code())
}
