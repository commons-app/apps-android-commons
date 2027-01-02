package fr.free.nrw.commons.bookmarks

import android.content.Context
import androidx.core.os.bundleOf
import androidx.fragment.app.FragmentManager
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class BookmarksPagerAdapterTests {
    @Mock
    private lateinit var bookmarksPagerAdapter: BookmarksPagerAdapter

    @Mock
    private lateinit var fragmentManager: FragmentManager

    @Mock
    private lateinit var context: Context

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        whenever(fragmentManager.fragments).thenReturn(emptyList())
        bookmarksPagerAdapter = BookmarksPagerAdapter(fragmentManager, context, false)
    }

    @Test
    fun checkNotNull() {
        Assert.assertNotNull(bookmarksPagerAdapter)
    }

    @Test
    fun testGetItem() {
        bookmarksPagerAdapter.getItem(0)
        bookmarksPagerAdapter.getItem(1)
    }

    @Test
    fun testGetCount() {
        Assert.assertEquals(bookmarksPagerAdapter.count, 4)
    }

    @Test
    fun testGetPageTitle() {
        bookmarksPagerAdapter.getPageTitle(0)
    }

    @Test
    fun testRestoredRootFragmentsAreReused() {
        val restoredPictures = restoredRoot(PICTURES_PAGE_ORDER)
        val restoredLocations = restoredRoot(LOCATIONS_PAGE_ORDER)
        val restoredItems = restoredRoot(LOCATIONS_PAGE_ORDER, ITEMS_PAGE_ORDER_ITEM)
        val restoredCategories = restoredRoot(CATEGORIES_PAGE_ORDER)
        whenever(fragmentManager.fragments).thenReturn(
            listOf(restoredPictures, restoredLocations, restoredItems, restoredCategories),
        )

        val adapter = BookmarksPagerAdapter(fragmentManager, context, false)

        Assert.assertSame(restoredPictures, adapter.getItem(0))
        Assert.assertSame(restoredLocations, adapter.getItem(1))
        Assert.assertSame(restoredItems, adapter.getItem(2))
        Assert.assertSame(restoredCategories, adapter.getItem(3))
    }

    @Test
    fun testMediaAdapterReturnsNullWhenListFragmentIsMissing() {
        val restoredPictures = restoredRoot(PICTURES_PAGE_ORDER)
        whenever(fragmentManager.fragments).thenReturn(listOf(restoredPictures))

        val adapter = BookmarksPagerAdapter(fragmentManager, context, true)

        Assert.assertNull(adapter.mediaAdapter)
    }

    private fun restoredRoot(
        order: Int,
        orderItem: Int = 0,
    ): BookmarkListRootFragment =
        BookmarkListRootFragment().apply {
            arguments = bundleOf("order" to order, "orderItem" to orderItem)
        }
}
