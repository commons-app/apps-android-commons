package fr.free.nrw.commons.bookmarks

import android.view.LayoutInflater
import com.google.android.material.tabs.TabLayout
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.contributions.MainActivity
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.databinding.FragmentBookmarksBinding
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class BookmarkFragmentUnitTest {
    private lateinit var activity: MainActivity
    private lateinit var fragment: BookmarkFragment

    @Mock
    private lateinit var adapter: BookmarksPagerAdapter

    @Mock
    private lateinit var tabLayout: TabLayout

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        OkHttpConnectionFactory.CLIENT = createTestClient()
        activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        fragment = BookmarkFragment()
        fragment.binding = FragmentBookmarksBinding.inflate(LayoutInflater.from(activity))
        Whitebox.setInternalState(fragment.binding, "tabLayout", tabLayout)
        Whitebox.setInternalState(fragment, "adapter", adapter)
    }

    @Test
    fun `onBackPressed ignores detached root fragment`() {
        val detachedRoot = BookmarkListRootFragment()
        whenever(tabLayout.selectedTabPosition).thenReturn(0)
        whenever(adapter.getItem(0)).thenReturn(detachedRoot)

        Assert.assertFalse(detachedRoot.isAdded)
        Assert.assertFalse(fragment.onBackPressed())
    }

    @Test
    fun `onBackPressed returns true when bookmark list handles it`() {
        val rootFragment: BookmarkListRootFragment = mock()
        val navigator: BookmarkListNavigator = mock()
        whenever(tabLayout.selectedTabPosition).thenReturn(0)
        whenever(adapter.getItem(0)).thenReturn(rootFragment)
        whenever(rootFragment.isAdded).thenReturn(true)
        whenever(rootFragment.navigator).thenReturn(navigator)
        whenever(navigator.backPressed()).thenReturn(true)

        Assert.assertTrue(fragment.onBackPressed())
        verify(navigator).backPressed()
    }
}
