package fr.free.nrw.commons.bookmarks

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ListAdapter
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentTransaction
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.tabs.TabLayout
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.times
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.bookmarks.pictures.BookmarkPicturesFragment
import fr.free.nrw.commons.category.GridViewAdapter
import fr.free.nrw.commons.contributions.MainActivity
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.databinding.FragmentBookmarksBinding
import fr.free.nrw.commons.databinding.FragmentBookmarksPicturesBinding
import fr.free.nrw.commons.databinding.FragmentFeaturedRootBinding
import fr.free.nrw.commons.explore.ParentViewPager
import fr.free.nrw.commons.media.MediaDetailPagerFragment
import fr.free.nrw.commons.navtab.NavTab
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.powermock.api.mockito.PowerMockito.mock
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.annotation.SQLiteMode
import java.lang.reflect.Field

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class BookmarkListRootFragmentUnitTest {
    private lateinit var fragment: BookmarkListRootFragment
    private lateinit var fragmentManager: FragmentManager
    private lateinit var layoutInflater: LayoutInflater
    private lateinit var context: Context
    private lateinit var activity: MainActivity
    private lateinit var view: View
    private lateinit var bookmarkFragment: BookmarkFragment

    @Mock
    private lateinit var listFragment: Fragment

    @Mock
    private lateinit var mediaDetails: MediaDetailPagerFragment

    @Mock
    private lateinit var childFragmentManager: FragmentManager

    @Mock
    private lateinit var childFragmentTransaction: FragmentTransaction

    @Mock
    private lateinit var bookmarksPagerAdapter: BookmarksPagerAdapter

    @Mock
    private lateinit var bundle: Bundle

    @Mock
    private lateinit var media: Media

    @Mock
    private lateinit var tabLayout: TabLayout

    @Mock
    private lateinit var viewPager: ParentViewPager

    @Mock
    private lateinit var adapter: BookmarksPagerAdapter

    private lateinit var binding: FragmentFeaturedRootBinding

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        OkHttpConnectionFactory.CLIENT = createTestClient()
        activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        context = ApplicationProvider.getApplicationContext()

        fragment = BookmarkListRootFragment()
        fragmentManager = activity.supportFragmentManager
        val fragmentTransaction: FragmentTransaction = fragmentManager.beginTransaction()
        fragmentTransaction.add(fragment, null)
        fragmentTransaction.commitNowAllowingStateLoss()

        bookmarkFragment = BookmarkFragment()
        bookmarkFragment.binding = FragmentBookmarksBinding.inflate(LayoutInflater.from(activity))

        binding = FragmentFeaturedRootBinding.inflate(LayoutInflater.from(activity))

        Whitebox.setInternalState(fragment, "mChildFragmentManager", childFragmentManager)
        Whitebox.setInternalState(fragment, "mParentFragment", bookmarkFragment)
        Whitebox.setInternalState(fragment, "listFragment", listFragment)
        Whitebox.setInternalState(fragment, "mediaDetails", mediaDetails)
        Whitebox.setInternalState(fragment, "bookmarksPagerAdapter", bookmarksPagerAdapter)
        Whitebox.setInternalState(bookmarkFragment.binding, "tabLayout", tabLayout)
        Whitebox.setInternalState(bookmarkFragment.binding, "viewPagerBookmarks", viewPager)
        Whitebox.setInternalState(bookmarkFragment, "adapter", adapter)

        whenever(childFragmentManager.beginTransaction()).thenReturn(childFragmentTransaction)
        whenever(childFragmentTransaction.hide(any())).thenReturn(childFragmentTransaction)
        whenever(childFragmentTransaction.add(ArgumentMatchers.anyInt(), any()))
            .thenReturn(childFragmentTransaction)
        whenever(childFragmentTransaction.addToBackStack(any()))
            .thenReturn(childFragmentTransaction)
        whenever(childFragmentTransaction.show(any())).thenReturn(childFragmentTransaction)
        whenever(childFragmentTransaction.replace(ArgumentMatchers.anyInt(), any()))
            .thenReturn(childFragmentTransaction)
        whenever(childFragmentTransaction.remove(any())).thenReturn(childFragmentTransaction)

        layoutInflater = LayoutInflater.from(activity)
        view = fragment.onCreateView(layoutInflater, null, null) as View
    }

    @Test
    @Throws(Exception::class)
    fun checkFragmentNotNull() {
        Assert.assertNotNull(fragment)
    }

    @Test
    @Throws(Exception::class)
    fun testConstructorCase0() {
        whenever(bundle.getInt("order")).thenReturn(0)
        fragment = BookmarkListRootFragment(bundle, bookmarksPagerAdapter)
        verify(bundle).getString("categoryName")
        verify(bundle).getInt("order")
        verify(bundle).getInt("orderItem")
    }

    @Test
    @Throws(Exception::class)
    fun testConstructorCase2() {
        whenever(bundle.getInt("order")).thenReturn(2)
        whenever(bundle.getInt("orderItem")).thenReturn(2)
        fragment = BookmarkListRootFragment(bundle, bookmarksPagerAdapter)
        verify(bundle).getString("categoryName")
        verify(bundle).getInt("order")
        verify(bundle).getInt("orderItem")
    }

    @Test
    @Throws(Exception::class)
    fun testOnViewCreated() {
        fragment.onViewCreated(view, null)
        verify(childFragmentManager).beginTransaction()
        verify(childFragmentTransaction).hide(mediaDetails)
        verify(childFragmentTransaction).add(R.id.explore_container, listFragment)
        verify(childFragmentTransaction).addToBackStack("CONTRIBUTION_LIST_FRAGMENT_TAG")
        verify(childFragmentTransaction).commit()
        verify(childFragmentManager).executePendingTransactions()
    }

    @Test
    @Throws(Exception::class)
    fun `testSetFragment_Case fragment_isAdded && otherFragment != null`() {
        whenever(mediaDetails.isAdded).thenReturn(true)
        fragment.navigator.setFragment(mediaDetails, listFragment)
        verify(childFragmentManager).beginTransaction()
        verify(childFragmentTransaction).hide(listFragment)
        verify(childFragmentTransaction).show(mediaDetails)
        verify(childFragmentTransaction).addToBackStack("CONTRIBUTION_LIST_FRAGMENT_TAG")
        verify(childFragmentTransaction).commit()
        verify(childFragmentManager).executePendingTransactions()
    }

    @Test
    @Throws(Exception::class)
    fun `testSetFragment_Case fragment_isAdded && otherFragment == null`() {
        whenever(mediaDetails.isAdded).thenReturn(true)
        fragment.navigator.setFragment(mediaDetails, null)
        verify(childFragmentManager).beginTransaction()
        verify(childFragmentTransaction).show(mediaDetails)
        verify(childFragmentTransaction).addToBackStack("CONTRIBUTION_LIST_FRAGMENT_TAG")
        verify(childFragmentTransaction).commit()
        verify(childFragmentManager).executePendingTransactions()
    }

    @Test
    @Throws(Exception::class)
    fun `testSetFragment_Case fragment_isNotAdded && otherFragment != null`() {
        whenever(mediaDetails.isAdded).thenReturn(false)
        fragment.navigator.setFragment(mediaDetails, listFragment)
        verify(childFragmentManager).beginTransaction()
        verify(childFragmentTransaction).hide(listFragment)
        verify(childFragmentTransaction).add(R.id.explore_container, mediaDetails)
        verify(childFragmentTransaction).addToBackStack("CONTRIBUTION_LIST_FRAGMENT_TAG")
        verify(childFragmentTransaction).commit()
        verify(childFragmentManager).executePendingTransactions()
    }

    @Test
    @Throws(Exception::class)
    fun `testSetFragment_Case fragment_isNotAdded && otherFragment == null`() {
        whenever(mediaDetails.isAdded).thenReturn(false)
        fragment.navigator.setFragment(mediaDetails, null)
        verify(childFragmentManager).beginTransaction()
        verify(childFragmentTransaction).replace(R.id.explore_container, mediaDetails)
        verify(childFragmentTransaction).addToBackStack("CONTRIBUTION_LIST_FRAGMENT_TAG")
        verify(childFragmentTransaction).commit()
        verify(childFragmentManager).executePendingTransactions()
    }

    @Test
    @Throws(Exception::class)
    fun testGetMediaAtPositionCaseNull() {
        whenever(bookmarksPagerAdapter.mediaAdapter).thenReturn(null)
        Assert.assertEquals(fragment.getMediaAtPosition(0), null)
    }

    @Test
    @Throws(Exception::class)
    fun testGetMediaAtPositionCaseNonNull() {
        val listAdapter = mock(ListAdapter::class.java)
        whenever(bookmarksPagerAdapter.mediaAdapter).thenReturn(listAdapter)
        whenever(listAdapter.count).thenReturn(1)
        whenever(listAdapter.getItem(0)).thenReturn(media)
        Assert.assertEquals(fragment.getMediaAtPosition(0), media)
    }

    @Test
    fun testGetMediaAtPositionReturnsNullWhenOutOfBoundsOrAdapterMissing() {
        val listAdapter = mock(ListAdapter::class.java)
        whenever(bookmarksPagerAdapter.mediaAdapter).thenReturn(listAdapter)
        whenever(listAdapter.count).thenReturn(0)
        Assert.assertNull(fragment.getMediaAtPosition(0))

        val restoredFragment = BookmarkListRootFragment()
        Assert.assertNull(restoredFragment.getMediaAtPosition(0))
        Assert.assertEquals(0, restoredFragment.getTotalMediaCount())
    }

    @Test
    @Throws(Exception::class)
    fun testGetTotalMediaCountCaseNull() {
        whenever(bookmarksPagerAdapter.mediaAdapter).thenReturn(null)
        Assert.assertEquals(fragment.getTotalMediaCount(), 0)
    }

    @Test
    @Throws(Exception::class)
    fun testGetTotalMediaCountCaseNonNull() {
        val listAdapter = mock(ListAdapter::class.java)
        whenever(bookmarksPagerAdapter.mediaAdapter).thenReturn(listAdapter)
        whenever(listAdapter.count).thenReturn(1)
        Assert.assertEquals(fragment.getTotalMediaCount(), 1)
    }

    @Test
    @Throws(Exception::class)
    fun testGetContributionStateAt() {
        Assert.assertEquals(fragment.getContributionStateAt(0), null)
    }

    @Test
    @Throws(Exception::class)
    fun testRefreshNominatedMedia() {
        whenever(listFragment.isVisible).thenReturn(false)
        fragment.refreshNominatedMedia(0)
        verify(childFragmentManager, times(2)).beginTransaction()
        verify(childFragmentTransaction).remove(mediaDetails)
        verify(childFragmentTransaction, times(2)).commit()
        verify(childFragmentManager, times(2)).executePendingTransactions()
        verify(childFragmentTransaction).hide(listFragment)
        verify(childFragmentTransaction).addToBackStack("CONTRIBUTION_LIST_FRAGMENT_TAG")
    }

    @Test
    @Throws(Exception::class)
    fun testViewPagerNotifyDataSetChanged() {
        fragment.viewPagerNotifyDataSetChanged()
        verify(mediaDetails).notifyDataSetChanged()
    }

    @Test
    @Throws(Exception::class)
    fun testOnMediaClicked() {
        fragment.onMediaClicked(0)
    }

    @Test
    @Throws(Exception::class)
    fun testOnItemClick() {
        fragment.onItemClick(null, view, 0, 0)
        verify(childFragmentManager).beginTransaction()
        verify(childFragmentTransaction).commit()
        verify(childFragmentManager).executePendingTransactions()
        verify(childFragmentTransaction).hide(listFragment)
        verify(childFragmentTransaction).addToBackStack("CONTRIBUTION_LIST_FRAGMENT_TAG")
    }

    @Test
    @Throws(Exception::class)
    fun `testBackPressed Case NonNull isVisible and backButton clicked`() {
        whenever(mediaDetails.isVisible).thenReturn(true)
        Assert.assertEquals(fragment.navigator.backPressed(), false)
        verify(childFragmentTransaction).remove(mediaDetails)
        Assert.assertEquals(View.VISIBLE, bookmarkFragment.binding?.tabLayout?.visibility)
        Assert.assertEquals(
            View.VISIBLE,
            activity.findViewById<View>(R.id.fragment_main_nav_tab_layout).visibility,
        )
    }

    @Test
    @Throws(Exception::class)
    fun `testBackPressed Case NonNull isVisible and backButton not clicked`() {
        val picturesFragment = BookmarkPicturesFragment()
        val picturesBinding = FragmentBookmarksPicturesBinding.inflate(LayoutInflater.from(activity))
        val gridAdapter =
            GridViewAdapter(
                activity,
                R.layout.layout_category_images,
                mutableListOf(media),
            )
        picturesBinding.bookmarkedPicturesList.adapter = gridAdapter
        Whitebox.setInternalState(picturesFragment, "binding", picturesBinding)
        Whitebox.setInternalState(fragment, "listFragment", picturesFragment)
        whenever(mediaDetails.isVisible).thenReturn(true)
        whenever(mediaDetails.removedItems).thenReturn(arrayListOf(0))
        Assert.assertEquals(fragment.navigator.backPressed(), false)
        Assert.assertEquals(0, gridAdapter.count)
        verify(mediaDetails, times(2)).removedItems
    }

    @Test
    @Throws(Exception::class)
    fun `testBackPressed Case NonNull isNotVisible and backButton clicked`() {
        whenever(mediaDetails.isVisible).thenReturn(false)
        Assert.assertEquals(fragment.navigator.backPressed(), false)
        Assert.assertEquals(
            NavTab.CONTRIBUTIONS.code(),
            activity
                .findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(
                    R.id.fragment_main_nav_tab_layout,
                ).selectedItemId,
        )
        Assert.assertEquals(
            View.VISIBLE,
            activity.findViewById<View>(R.id.fragment_main_nav_tab_layout).visibility,
        )
    }

    @Test
    @Throws(Exception::class)
    fun `testBackPressed Case Null`() {
        val field: Field = BookmarkListRootFragment::class.java.getDeclaredField("mediaDetails")
        field.isAccessible = true
        field.set(fragment, null)
        Assert.assertEquals(fragment.navigator.backPressed(), false)
        Assert.assertEquals(
            NavTab.CONTRIBUTIONS.code(),
            activity
                .findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(
                    R.id.fragment_main_nav_tab_layout,
                ).selectedItemId,
        )
    }

    @Test
    fun testOnViewCreatedRestoresOpenMediaDetailsUiState() {
        val picturesFragment = BookmarkPicturesFragment()
        fragment.arguments = Bundle().apply { putInt("order", PICTURES_PAGE_ORDER) }
        whenever(childFragmentManager.fragments).thenReturn(listOf(picturesFragment, mediaDetails))
        whenever(mediaDetails.isHidden).thenReturn(false)

        fragment.onViewCreated(view, Bundle())

        Assert.assertSame(mediaDetails, fragment.mediaDetails)
        Assert.assertSame(picturesFragment, fragment.listFragment)
        verify(tabLayout).setVisibility(View.GONE)
        verify(viewPager).canScroll = false
        Assert.assertEquals(
            View.GONE,
            activity.findViewById<View>(R.id.fragment_main_nav_tab_layout).visibility,
        )
        verify(mediaDetails).notifyDataSetChanged()
    }

    @Test
    fun testOnPicturesLoadFinishedClosesMediaDetailsWhenPendingPageOutOfRange() {
        val listAdapter = mock(ListAdapter::class.java)
        whenever(bookmarksPagerAdapter.mediaAdapter).thenReturn(listAdapter)
        whenever(listAdapter.count).thenReturn(0)
        whenever(mediaDetails.pendingPageToRestore).thenReturn(0)
        whenever(childFragmentManager.isStateSaved).thenReturn(false)

        fragment.onPicturesLoadFinished()

        verify(mediaDetails).notifyDataSetChanged()
        verify(childFragmentTransaction).remove(mediaDetails)
        verify(childFragmentTransaction).show(listFragment)
        verify(childFragmentTransaction).commit()
        verify(tabLayout).setVisibility(View.VISIBLE)
        verify(viewPager).canScroll = true
        Assert.assertNull(fragment.mediaDetails)
        Assert.assertEquals(
            View.VISIBLE,
            activity.findViewById<View>(R.id.fragment_main_nav_tab_layout).visibility,
        )
    }

    @Test
    fun testOnPicturesLoadFinishedKeepsMediaDetailsWhenPendingPageRestored() {
        val listAdapter = mock(ListAdapter::class.java)
        whenever(bookmarksPagerAdapter.mediaAdapter).thenReturn(listAdapter)
        whenever(listAdapter.count).thenReturn(2)
        whenever(mediaDetails.pendingPageToRestore).thenReturn(null)

        fragment.onPicturesLoadFinished()

        verify(mediaDetails).notifyDataSetChanged()
        verify(childFragmentTransaction, never()).remove(any())
        Assert.assertSame(mediaDetails, fragment.mediaDetails)
    }
}
