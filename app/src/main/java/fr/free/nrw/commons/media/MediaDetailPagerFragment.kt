package fr.free.nrw.commons.media

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.viewpager.widget.ViewPager
import com.google.android.material.snackbar.Snackbar
import fr.free.nrw.commons.MediaType
import fr.free.nrw.commons.R
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.bookmarks.models.Bookmark
import fr.free.nrw.commons.bookmarks.pictures.BookmarkPicturesContentProvider
import fr.free.nrw.commons.bookmarks.pictures.BookmarkPicturesDao
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.contributions.MainActivity
import fr.free.nrw.commons.databinding.FragmentMediaDetailPagerBinding
import fr.free.nrw.commons.di.CommonsDaggerSupportFragment
import fr.free.nrw.commons.mwapi.OkHttpJsonApiClient
import fr.free.nrw.commons.profile.ProfileActivity
import fr.free.nrw.commons.profile.ProfileActivity.Companion.startYourself
import fr.free.nrw.commons.utils.ClipboardUtils.copy
import fr.free.nrw.commons.utils.DownloadUtils.downloadMedia
import fr.free.nrw.commons.utils.NetworkUtils.isInternetConnectionEstablished
import fr.free.nrw.commons.utils.ViewUtil.showShortSnackbar
import fr.free.nrw.commons.utils.handleWebUrl
import timber.log.Timber
import java.net.MalformedURLException
import java.net.URL
import javax.inject.Inject

class MediaDetailPagerFragment :
    CommonsDaggerSupportFragment(),
    MediaDetailFragment.Callback {
    @JvmField
    @Inject
    var bookmarkDao: BookmarkPicturesDao? = null

    @JvmField
    @Inject
    var okHttpJsonApiClient: OkHttpJsonApiClient? = null

    @JvmField
    @Inject
    var sessionManager: SessionManager? = null

    @JvmField
    @Inject
    var mediaReportHelper: MediaReportHelper? = null

    @JvmField
    @Inject
    var mediaDetailMenuHandler: MediaDetailMenuHandler? = null

    var binding: FragmentMediaDetailPagerBinding? = null
    var editable: Boolean = false
    var isFeaturedImage: Boolean = false
    var isWikipediaButtonDisplayed: Boolean = false
    var adapter: MediaDetailAdapter? = null
    var bookmark: Bookmark? = null
    var mediaDetailProvider: MediaDetailProvider? = null
    var isFromFeaturedRootFragment: Boolean = false
    var position: Int = 0
    private var pageBeforeScroll: Int? = null
    private var mediaFragmentBeforeScroll: MediaDetailFragment? = null
    private var pagerScrollState: Int = ViewPager.SCROLL_STATE_IDLE

    // onDestroyView() sets binding to null, but onSaveInstanceState() can still be called after
    // that. The current page is remembered here so the right page is saved instead of 0.
    private var pageBeforeViewDestroyed: Int = 0

    // After the screen is recreated (for example by a dark/light mode switch), the list may not have
    // its pictures yet, so the pager can't go to the page that was open. It is kept here until then.
    private var pageToRestore: Int? = null

    // Pauses the file that was swiped away, a moment after the swipe ends.
    // It is a field (not a lambda passed to post {}) so onDestroyView() can cancel it with
    // removeCallbacks(). Without that, it could run after binding is set to null and crash.
    private val pauseOutgoingMediaAfterSwipe =
        Runnable {
            if (pagerScrollState == ViewPager.SCROLL_STATE_IDLE) {
                pauseOutgoingMedia()
            }
        }

    var removedItems: ArrayList<Int> = ArrayList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? {
        binding = FragmentMediaDetailPagerBinding.inflate(inflater, container, false)
        binding!!.mediaDetailsPager.addOnPageChangeListener(
            object : ViewPager.SimpleOnPageChangeListener() {
                override fun onPageScrolled(
                    position: Int,
                    positionOffset: Float,
                    positionOffsetPixels: Int,
                ) {
                    if (activity != null) {
                        requireActivity().invalidateOptionsMenu()
                    }
                }

                override fun onPageScrollStateChanged(state: Int) {
                    pagerScrollState = state

                    when (state) {
                        ViewPager.SCROLL_STATE_DRAGGING -> {
                            // Dragging can start again mid-settle, when the current page is
                            // already the one being scrolled to.
                            if (mediaFragmentBeforeScroll == null) {
                                pageBeforeScroll = binding!!.mediaDetailsPager.currentItem
                                mediaFragmentBeforeScroll = adapter?.currentMediaDetailFragment
                            }
                        }
                        ViewPager.SCROLL_STATE_IDLE -> {
                            pauseOutgoingMedia()
                        }
                    }
                }
            },
        )

        adapter = MediaDetailAdapter(this, childFragmentManager)

        // ActionBar is now supported in both activities - if this crashes something is quite wrong
        val actionBar = (activity as AppCompatActivity).supportActionBar
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true)
        } else {
            throw AssertionError("Action bar should not be null!")
        }

        // If fragment is associated with ProfileActivity, then hide the tabLayout
        if (activity is ProfileActivity) {
            (activity as ProfileActivity).setTabLayoutVisibility(false)
        }

        binding!!.mediaDetailsPager.adapter = adapter

        if (savedInstanceState != null) {
            pageToRestore = savedInstanceState.getInt("current-page")
            requireActivity().invalidateOptionsMenu()
        }
        notifyDataSetChanged()

        return binding!!.root
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(
            "current-page",
            pageToRestore ?: binding?.mediaDetailsPager?.currentItem ?: pageBeforeViewDestroyed,
        )
        outState.putBoolean("editable", editable)
        outState.putBoolean("isFeaturedImage", isFeaturedImage)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            editable = savedInstanceState.getBoolean("editable", false)
            isFeaturedImage = savedInstanceState.getBoolean("isFeaturedImage", false)
        }
        setHasOptionsMenu(true)
        if (parentFragment is MediaDetailProvider) {
            mediaDetailProvider = parentFragment as MediaDetailProvider
        } else if (activity is MediaDetailProvider) {
            mediaDetailProvider = activity as MediaDetailProvider?
        } else {
            throw ClassCastException("Parent must implement MediaDetailProvider")
        }
    }

    override fun onDestroyView() {
        adapter = null
        super.onDestroyView()
        if (activity is MainActivity) {
            (activity as MainActivity).showTabs()
        }

        // Before letting go of the views, cancel the pause scheduled after a swipe. It would crash
        // on a null binding and remember the current page for onSaveInstanceState().
        binding?.mediaDetailsPager?.let {
            it.removeCallbacks(pauseOutgoingMediaAfterSwipe)
            pageBeforeViewDestroyed = it.currentItem
        }
        // Drop the reference to the old file page too, so it can be freed with the views
        mediaFragmentBeforeScroll = null
        binding = null
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (activity == null) {
            Timber.d("Returning as activity is destroyed!")
            return true
        }

        val pager = binding?.mediaDetailsPager ?: return true
        val m = mediaDetailProvider!!.getMediaAtPosition(pager.currentItem)
        val mediaDetailFragment = adapter!!.currentMediaDetailFragment
        when (item.itemId) {
            R.id.menu_bookmark_current_image -> {
                val bookmarkExists = bookmarkDao!!.updateBookmark(bookmark!!)
                val snackbar =
                    if (bookmarkExists) {
                        Snackbar.make(
                            requireView(),
                            R.string.add_bookmark,
                            Snackbar.LENGTH_LONG,
                        )
                    } else {
                        Snackbar.make(
                            requireView(),
                            R.string.remove_bookmark,
                            Snackbar.LENGTH_LONG,
                        )
                    }
                snackbar.show()
                mediaDetailMenuHandler?.updateBookmarkState(
                    item,
                    bookmark,
                    binding!!.mediaDetailsPager.currentItem,
                    removedItems,
                )
                return true
            }

            R.id.menu_copy_link -> {
                val uri = m!!.pageTitle.canonicalUri
                copy("shareLink", uri, requireContext())
                Timber.d("Copied share link to clipboard: %s", uri)
                Toast
                    .makeText(
                        requireContext(),
                        getString(R.string.menu_link_copied),
                        Toast.LENGTH_SHORT,
                    ).show()
                return true
            }

            R.id.menu_share_current_image -> {
                val shareIntent = Intent(Intent.ACTION_SEND)
                shareIntent.setType("text/plain")
                shareIntent.putExtra(
                    Intent.EXTRA_TEXT,
                    """${m!!.displayTitle}
${m.pageTitle.canonicalUri}""",
                )
                startActivity(Intent.createChooser(shareIntent, "Share image via..."))

                // Add media detail to backstack when the share button is clicked
                // So that when the share is cancelled or completed the media detail page is on top
                // of back stack fixing:https://github.com/commons-app/apps-android-commons/issues/2296
                val supportFragmentManager = requireActivity().supportFragmentManager
                if (supportFragmentManager.backStackEntryCount < 2) {
                    supportFragmentManager
                        .beginTransaction()
                        .addToBackStack(MediaDetailPagerFragment::class.java.name)
                        .commit()
                    supportFragmentManager.executePendingTransactions()
                }
                return true
            }

            R.id.menu_browser_current_image -> {
                // View in browser
                handleWebUrl(requireContext(), m!!.pageTitle.mobileUri.toUri())
                return true
            }

            R.id.menu_download_current_image -> {
                // Download
                if (!isInternetConnectionEstablished(activity)) {
                    showShortSnackbar(requireView(), R.string.no_internet)
                    return false
                }
                downloadMedia(activity, m!!)
                return true
            }

            R.id.menu_set_as_wallpaper -> {
                // Set wallpaper
                mediaDetailMenuHandler?.setWallpaper(requireActivity(), m!!)
                return true
            }

            R.id.menu_set_as_avatar -> {
                // Set avatar
                mediaDetailMenuHandler?.setAvatar(requireActivity(), m!!)
                return true
            }

            R.id.menu_view_user_page -> {
                if (m?.user != null) {
                    startYourself(
                        requireActivity(),
                        m.user!!,
                        sessionManager!!.userName != m.user,
                    )
                }
                return true
            }

            R.id.menu_view_report -> {
                mediaReportHelper?.showReportDialog(requireActivity(), m)
                mediaDetailFragment?.onImageBackgroundChanged(
                    ContextCompat.getColor(
                        requireContext(),
                        R.color.white,
                    ),
                )
                return true
            }

            R.id.menu_view_set_white_background -> {
                mediaDetailFragment?.onImageBackgroundChanged(
                    ContextCompat.getColor(
                        requireContext(),
                        R.color.white,
                    ),
                )
                return true
            }

            R.id.menu_view_set_black_background -> {
                mediaDetailFragment?.onImageBackgroundChanged(
                    ContextCompat.getColor(
                        requireContext(),
                        R.color.black,
                    ),
                )
                return true
            }

            else -> return super.onOptionsItemSelected(item)
        }
    }

    override fun onCreateOptionsMenu(
        menu: Menu,
        inflater: MenuInflater,
    ) {
        if (!editable) { // Disable menu options for editable views
            menu.clear() // see http://stackoverflow.com/a/8495697/17865
            inflater.inflate(R.menu.fragment_image_detail, menu)
            val pager = binding?.mediaDetailsPager
            if (pager != null) {
                val provider = mediaDetailProvider ?: return
                val position =
                    if (isFromFeaturedRootFragment) {
                        position
                    } else {
                        pager.currentItem
                    }

                val m = provider.getMediaAtPosition(position)
                if (m != null) {
                    // Enable default set of actions, then re-enable different set of actions only if it is a failed
                    // contrib
                    menu.findItem(R.id.menu_browser_current_image).setEnabled(true).setVisible(true)
                    menu.findItem(R.id.menu_copy_link).setEnabled(true).setVisible(true)
                    menu.findItem(R.id.menu_share_current_image).setEnabled(true).setVisible(true)
                    menu
                        .findItem(R.id.menu_download_current_image)
                        .setEnabled(true)
                        .setVisible(true)
                    menu
                        .findItem(R.id.menu_bookmark_current_image)
                        .setEnabled(true)
                        .setVisible(true)
                    val isImage = m.mediaType == MediaType.IMAGE
                    menu
                        .findItem(R.id.menu_set_as_wallpaper)
                        .setEnabled(isImage)
                        .setVisible(isImage)
                    if (m.user != null) {
                        menu.findItem(R.id.menu_view_user_page).setEnabled(true).setVisible(true)
                    }

                    if (isImage) {
                        try {
                            val mediaUrl = URL(m.imageUrl)
                            mediaDetailMenuHandler?.handleBackgroundColorMenuItems({
                                BitmapFactory.decodeStream(
                                    mediaUrl.openConnection().getInputStream(),
                                )
                            }, menu)
                        } catch (e: MalformedURLException) {
                            Timber.e("Cant detect media transparency")
                        }
                    }

                    // Initialize bookmark object
                    bookmark =
                        Bookmark(
                            m.filename,
                            m.getAuthorOrUser(),
                            BookmarkPicturesContentProvider.uriForName(m.filename!!),
                        )
                    mediaDetailMenuHandler?.updateBookmarkState(
                        menu.findItem(R.id.menu_bookmark_current_image),
                        bookmark,
                        binding!!.mediaDetailsPager.currentItem,
                        removedItems,
                    )
                    val contributionState = provider.getContributionStateAt(position)
                    if (contributionState != null) {
                        when (contributionState) {
                            Contribution.STATE_FAILED, Contribution.STATE_IN_PROGRESS, Contribution.STATE_QUEUED -> {
                                menu
                                    .findItem(R.id.menu_browser_current_image)
                                    .setEnabled(false)
                                    .setVisible(false)
                                menu
                                    .findItem(R.id.menu_copy_link)
                                    .setEnabled(false)
                                    .setVisible(false)
                                menu
                                    .findItem(R.id.menu_share_current_image)
                                    .setEnabled(false)
                                    .setVisible(false)
                                menu
                                    .findItem(R.id.menu_download_current_image)
                                    .setEnabled(false)
                                    .setVisible(false)
                                menu
                                    .findItem(R.id.menu_bookmark_current_image)
                                    .setEnabled(false)
                                    .setVisible(false)
                                menu
                                    .findItem(R.id.menu_set_as_wallpaper)
                                    .setEnabled(false)
                                    .setVisible(false)
                            }

                            Contribution.STATE_COMPLETED -> {}
                        }
                    }
                } else {
                    menu
                        .findItem(R.id.menu_browser_current_image)
                        .setEnabled(false)
                        .setVisible(false)
                    menu
                        .findItem(R.id.menu_copy_link)
                        .setEnabled(false)
                        .setVisible(false)
                    menu
                        .findItem(R.id.menu_share_current_image)
                        .setEnabled(false)
                        .setVisible(false)
                    menu
                        .findItem(R.id.menu_download_current_image)
                        .setEnabled(false)
                        .setVisible(false)
                    menu
                        .findItem(R.id.menu_bookmark_current_image)
                        .setEnabled(false)
                        .setVisible(false)
                    menu
                        .findItem(R.id.menu_set_as_wallpaper)
                        .setEnabled(false)
                        .setVisible(false)
                }

                if (m?.mediaType != MediaType.IMAGE || !sessionManager!!.isUserLoggedIn) {
                    menu.findItem(R.id.menu_set_as_avatar).setVisible(false)
                }
            }
        }
    }

    @JvmOverloads
    fun showImage(
        i: Int,
        isWikipediaButtonDisplayed: Boolean = false,
    ) {
        this.isWikipediaButtonDisplayed = isWikipediaButtonDisplayed
        setViewPagerCurrentItem(i)
    }

    /**
     * This function waits for the item to load then sets the item to current item
     * @param position current item that to be shown
     */
    private fun setViewPagerCurrentItem(position: Int) {
        val handler = Handler(Looper.getMainLooper())
        val runnable: Runnable =
            object : Runnable {
                override fun run() {
                    val b = binding ?: return
                    val a = adapter ?: return
                    // Show the ProgressBar while waiting for the item to load
                    b.itemProgressBar.visibility = View.VISIBLE
                    // Check if the adapter has enough items loaded
                    if (a.count > position) {
                        // Set the current item in the ViewPager
                        b.mediaDetailsPager.setCurrentItem(position, false)
                        // Hide the ProgressBar once the item is loaded
                        b.itemProgressBar.visibility = View.GONE
                    } else {
                        // If the item is not ready yet, post the Runnable again
                        handler.post(this)
                    }
                }
            }
        // Start the Runnable
        handler.post(runnable)
    }

    /**
     * The method notify the viewpager that number of items have changed.
     */
    fun notifyDataSetChanged() {
        val currentAdapter = adapter ?: return
        currentAdapter.notifyDataSetChanged()
        // Go to the page that was open before the screen was recreated, once the list has it again
        val page = pageToRestore ?: return
        if (currentAdapter.count > page) {
            binding?.mediaDetailsPager?.setCurrentItem(page, false)
            binding?.itemProgressBar?.visibility = View.GONE
            pageToRestore = null
            // The star, link and other buttons were set up for the page that was shown before
            activity?.invalidateOptionsMenu()
        }
    }

    fun onPrimaryMediaChanging(
        position: Int,
        fragment: MediaDetailFragment,
    ) {
        if (mediaFragmentBeforeScroll == null) {
            pageBeforeScroll = position
            mediaFragmentBeforeScroll = fragment
        }

        binding!!.mediaDetailsPager.post(pauseOutgoingMediaAfterSwipe)
    }

    private fun pauseOutgoingMedia() {
        if (pageBeforeScroll != binding!!.mediaDetailsPager.currentItem) {
            mediaFragmentBeforeScroll?.pauseMedia()
        }

        pageBeforeScroll = null
        mediaFragmentBeforeScroll = null
    }

    /**
     * Enables or disables swiping between media detail pages.
     */
    fun setPagerSwipeEnabled(enabled: Boolean) {
        binding!!.mediaDetailsPager.setPagerSwipeEnabled(enabled)
    }

    /**
     * Called after the media is nominated for deletion
     *
     * @param index item position that has been nominated
     */
    override fun nominatingForDeletion(index: Int) {
        mediaDetailProvider!!.refreshNominatedMedia(index)
    }

    companion object {
        /**
         * Use this factory method to create a new instance of this fragment using the provided
         * parameters.
         *
         * This method will create a new instance of MediaDetailPagerFragment and the arguments will be
         * saved to a bundle which will be later available in the [.onCreate]
         * @param editable
         * @param isFeaturedImage
         * @return
         */
        @JvmStatic
        fun newInstance(
            editable: Boolean,
            isFeaturedImage: Boolean,
        ): MediaDetailPagerFragment {
            val mediaDetailPagerFragment = MediaDetailPagerFragment()
            val args = Bundle()
            args.putBoolean("is_editable", editable)
            args.putBoolean("is_featured_image", isFeaturedImage)
            mediaDetailPagerFragment.arguments = args
            return mediaDetailPagerFragment
        }
    }
}

/**
 * Clears the removed items list for the media detail pager fragment.
 */
fun MediaDetailPagerFragment.clearRemoved() = removedItems.clear()
