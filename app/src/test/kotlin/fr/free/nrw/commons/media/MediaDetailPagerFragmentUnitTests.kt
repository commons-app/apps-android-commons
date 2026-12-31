package fr.free.nrw.commons.media

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Looper
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.viewpager.widget.PagerAdapter
import androidx.work.testing.WorkManagerTestInitHelper
import com.facebook.drawee.backends.pipeline.Fresco
import com.facebook.soloader.SoLoader
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.doReturn
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.times
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.MediaType
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.bookmarks.pictures.BookmarkPicturesDao
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.databinding.FragmentMediaDetailPagerBinding
import fr.free.nrw.commons.explore.SearchActivity
import fr.free.nrw.commons.explore.SearchQueryController
import fr.free.nrw.commons.explore.media.SearchMediaFragment
import fr.free.nrw.commons.mwapi.OkHttpJsonApiClient
import io.reactivex.android.plugins.RxAndroidPlugins
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import org.junit.After
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.lang.reflect.Field
import java.util.concurrent.Callable

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class MediaDetailPagerFragmentUnitTests {
    private lateinit var fragment: MediaDetailPagerFragment
    private lateinit var context: Context
    private lateinit var fragmentManager: FragmentManager
    private lateinit var activity: SearchActivity

    private lateinit var binding: FragmentMediaDetailPagerBinding

    @Mock
    private lateinit var outState: Bundle

    @Mock
    private lateinit var media: Media

    @Mock
    internal var sessionManager: SessionManager? = null

    @Mock
    private lateinit var bookmarkDao: BookmarkPicturesDao

    @Mock
    private lateinit var okHttpJsonApiClient: OkHttpJsonApiClient

    @Mock
    private lateinit var menu: Menu

    @Mock
    private lateinit var menuItem: MenuItem

    @Mock
    private lateinit var bitmap: Bitmap

    @Before
    fun setUp() {
        RxAndroidPlugins.setMainThreadSchedulerHandler { Schedulers.trampoline() }
        RxJavaPlugins.setNewThreadSchedulerHandler { Schedulers.trampoline() }

        MockitoAnnotations.openMocks(this)

        context = ApplicationProvider.getApplicationContext()

        WorkManagerTestInitHelper.initializeTestWorkManager(context)

        OkHttpConnectionFactory.CLIENT = createTestClient()

        SoLoader.setInTestMode()

        Fresco.initialize(context)

        activity = Robolectric.buildActivity(SearchActivity::class.java).create().get()
        binding = FragmentMediaDetailPagerBinding.inflate(activity.layoutInflater)

        fragment = MediaDetailPagerFragment.newInstance(false, false)
        fragmentManager = activity.supportFragmentManager
        val fragmentTransaction: FragmentTransaction = fragmentManager.beginTransaction()
        fragmentTransaction.add(fragment, null)
        fragmentTransaction.commit()

        val fieldContext: Field =
            SessionManager::class.java.getDeclaredField("context")
        fieldContext.isAccessible = true
        fieldContext.set(sessionManager, context)

        Whitebox.setInternalState(fragment, "binding", binding)

        val mediaDetailMenuHandler =
            MediaDetailMenuHandler(bookmarkDao, sessionManager!!, okHttpJsonApiClient)
        fragment.mediaDetailMenuHandler = mediaDetailMenuHandler

        doReturn(menuItem).`when`(menu).findItem(any())
        doReturn(menuItem).`when`(menuItem).isEnabled = any()
        doReturn(menuItem).`when`(menuItem).isVisible = any()
    }

    @After
    fun tearDown() {
        RxAndroidPlugins.reset()
        RxJavaPlugins.reset()
    }

    @Test
    @Throws(Exception::class)
    fun checkFragmentNotNull() {
        Assert.assertNotNull(fragment)
    }

    private fun createOptionsMenuFor(
        mediaType: MediaType,
        contributionState: Int? = null,
        withMedia: Boolean = true,
    ): Menu {
        val provider = mock<MediaDetailProvider>()
        doReturn(if (withMedia) media else null).whenever(provider).getMediaAtPosition(any())
        doReturn(contributionState).whenever(provider).getContributionStateAt(any())
        fragment.mediaDetailProvider = provider

        whenever(media.mediaType).thenReturn(mediaType)
        whenever(media.filename).thenReturn("File:Big Buck Bunny medium.ogv")
        whenever(sessionManager!!.isUserLoggedIn).thenReturn(true)
        Whitebox.setInternalState(fragment, "sessionManager", sessionManager)
        Whitebox.setInternalState(fragment, "bookmarkDao", mock<BookmarkPicturesDao>())

        val activity = Robolectric.buildActivity(SearchActivity::class.java).create().get()
        val realMenu = PopupMenu(activity, View(activity)).menu
        fragment.onCreateOptionsMenu(realMenu, activity.menuInflater)

        return realMenu
    }

    @Test
    @Throws(Exception::class)
    fun testWallpaperAndAvatarAreHiddenForVideo() {
        val menu = createOptionsMenuFor(MediaType.VIDEO)

        Assert.assertFalse(menu.findItem(R.id.menu_set_as_wallpaper).isVisible)
        Assert.assertFalse(menu.findItem(R.id.menu_set_as_avatar).isVisible)
    }

    @Test
    @Throws(Exception::class)
    fun testWallpaperAndAvatarAreHiddenForAudio() {
        val menu = createOptionsMenuFor(MediaType.AUDIO)

        Assert.assertFalse(menu.findItem(R.id.menu_set_as_wallpaper).isVisible)
        Assert.assertFalse(menu.findItem(R.id.menu_set_as_avatar).isVisible)
    }

    @Test
    @Throws(Exception::class)
    fun testWallpaperAndAvatarStayVisibleForImages() {
        val menu = createOptionsMenuFor(MediaType.IMAGE)

        Assert.assertTrue(menu.findItem(R.id.menu_set_as_wallpaper).isVisible)
        Assert.assertTrue(menu.findItem(R.id.menu_set_as_avatar).isVisible)
    }

    @Test
    @Throws(Exception::class)
    fun testClearRemoved() {
        fragment.clearRemoved()
    }

    @Test
    @Throws(Exception::class)
    fun testGetRemovedItems() {
        fragment.removedItems
    }

    @Test
    @Throws(Exception::class)
    fun testOnCreateSaveInstanceNotNull() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.onCreate(outState)
    }

    @Test
    @Throws(Exception::class)
    fun testGetMediaDetailProvider() {
        fragment.mediaDetailProvider
    }

    @Test
    @Throws(Exception::class)
    fun testSetWallpaperCaseNull() {
        fragment.mediaDetailMenuHandler?.setWallpaper(activity, media)
    }

    @Test
    @Throws(Exception::class)
    fun testSetWallpaperCaseNonNull() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        `when`(media.imageUrl).thenReturn("url")
        fragment.mediaDetailMenuHandler?.setWallpaper(activity, media)
    }

    @Test
    @Throws(Exception::class)
    fun testSetAvatarCaseNull() {
        fragment.mediaDetailMenuHandler?.setAvatar(activity, media)
    }

    @Test
    @Throws(Exception::class)
    fun testShowImage() {
        fragment.showImage(0, false)
    }

    @Test
    @Throws(Exception::class)
    fun testShowImageSingle() {
        fragment.showImage(0)
    }

    @Test
    @Throws(Exception::class)
    fun testNotifyDataSetChangedCaseNull() {
        fragment.notifyDataSetChanged()
    }

    @Test
    @Throws(Exception::class)
    fun testOnDataSetChanged() {
        fragment.notifyDataSetChanged()
    }

    private fun invokeHandleBackgroundColorMenuItems(getBitmap: Callable<Bitmap>) {
        fragment.mediaDetailMenuHandler?.handleBackgroundColorMenuItems(getBitmap, menu)
    }

    @Test
    fun testShouldDisplayBackgroundColorMenuWithTransparentMedia() {
        doReturn(true).`when`(bitmap).hasAlpha()

        invokeHandleBackgroundColorMenuItems {
            bitmap
        }

        verify(bitmap, times(1)).hasAlpha()
        verify(menu, times(2)).findItem(any())
        verify(menuItem, times(2)).isEnabled = true
        verify(menuItem, times(2)).isVisible = true
    }

    @Test
    fun testShouldNotDisplayBackgroundColorMenuWithOpaqueMedia() {
        doReturn(false).`when`(bitmap).hasAlpha()

        invokeHandleBackgroundColorMenuItems {
            bitmap
        }

        verify(bitmap, times(1)).hasAlpha()
        verify(menu, never()).findItem(any())
        verify(menuItem, never()).isEnabled = true
        verify(menuItem, never()).isVisible = true
    }

    @Test
    fun testDestroyViewReleasesBinding() {
        // When the file page closes, it must let go of it views so they can be freed
        fragment.onDestroyView()

        Assert.assertNull(fragment.binding)
    }

    @Test
    fun testSwipeThenCloseDoesNotCrash() {
        // Let the file page finish opening first (the search screen needs a media tab for that)
        val queryController: SearchQueryController =
            Whitebox.getInternalState(activity, "searchQueryController")
        Whitebox.setInternalState(queryController, "searchMediaFragment", mock<SearchMediaFragment>())
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        // Put the pager on screen, so the work it schedules really runs
        val shownActivity = Robolectric.buildActivity(Activity::class.java).setup().get()
        shownActivity.addContentView(
            fragment.binding!!.root,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )

        // Swipe to another file, then close the file page before the scheduled work runs
        fragment.onPrimaryMediaChanging(1, mock<MediaDetailFragment>())
        fragment.onDestroyView()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun testSavedPageIsKeptAfterViewIsDestroyed() {
        // Give the pager 5 simple pages and move to the 4th one
        val pager = fragment.binding!!.mediaDetailsPager
        pager.adapter =
            object : PagerAdapter() {
                override fun getCount(): Int = 5

                override fun isViewFromObject(
                    view: View,
                    item: Any,
                ): Boolean = view === item

                override fun instantiateItem(
                    container: ViewGroup,
                    position: Int,
                ): Any = View(container.context).also { container.addView(it) }

                override fun destroyItem(
                    container: ViewGroup,
                    position: Int,
                    item: Any,
                ) = container.removeView(item as View)
            }
        pager.setCurrentItem(3, false)

        // The views go away first, then the page saves its state
        fragment.onDestroyView()
        val savedState = Bundle()
        fragment.onSaveInstanceState(savedState)

        Assert.assertEquals(3, savedState.getInt("current-page"))
    }

    private val fileActions =
        listOf(
            R.id.menu_browser_current_image,
            R.id.menu_copy_link,
            R.id.menu_share_current_image,
            R.id.menu_download_current_image,
            R.id.menu_bookmark_current_image,
            R.id.menu_set_as_wallpaper,
        )

    @Test
    fun testFileActionsAreShownForAnUploadedImage() {
        val menu = createOptionsMenuFor(MediaType.IMAGE, Contribution.STATE_COMPLETED)

        fileActions.forEach { Assert.assertTrue(menu.findItem(it).isVisible) }
    }

    @Test
    fun testFileActionsAreHiddenForContributionsNotUploadedYet() {
        listOf(Contribution.STATE_FAILED, Contribution.STATE_IN_PROGRESS, Contribution.STATE_QUEUED).forEach {
            val menu = createOptionsMenuFor(MediaType.IMAGE, it)

            fileActions.forEach { id -> Assert.assertFalse(menu.findItem(id).isVisible) }
        }
    }

    @Test
    fun testFileActionsAreHiddenWhenThereIsNoMedia() {
        val menu = createOptionsMenuFor(MediaType.IMAGE, withMedia = false)

        fileActions.forEach { Assert.assertFalse(menu.findItem(it).isVisible) }
        Assert.assertFalse(menu.findItem(R.id.menu_set_as_avatar).isVisible)
    }

    @Test
    fun testOpenFileComesBackOnceTheListHasItAfterARecreate() {
        // The pager has room for 5 pages, but the list has no files yet, like right after a
        // dark/light mode switch
        var filesInList = 0
        val provider = mock<MediaDetailProvider>()
        whenever(provider.getTotalMediaCount()).thenAnswer { filesInList }
        fragment.mediaDetailProvider = provider
        fragment.adapter = mock<MediaDetailAdapter>().also { whenever(it.count).thenAnswer { filesInList } }
        val pager = fragment.binding!!.mediaDetailsPager
        pager.adapter =
            object : PagerAdapter() {
                override fun getCount(): Int = 5

                override fun isViewFromObject(
                    view: View,
                    item: Any,
                ): Boolean = view === item

                override fun instantiateItem(
                    container: ViewGroup,
                    position: Int,
                ): Any = View(container.context).also { container.addView(it) }

                override fun destroyItem(
                    container: ViewGroup,
                    position: Int,
                    item: Any,
                ) = container.removeView(item as View)
            }
        // The 4th file was open before the switch
        Whitebox.setInternalState(fragment, "pageToRestore", 3)
        fragment.binding!!.itemProgressBar.visibility = View.VISIBLE

        // The list is not back yet: keep waiting, and remember the open file if saved again
        fragment.notifyDataSetChanged()
        Assert.assertEquals(0, pager.currentItem)
        Assert.assertEquals(View.VISIBLE, fragment.binding!!.itemProgressBar.visibility)
        val savedState = Bundle()
        fragment.onSaveInstanceState(savedState)
        Assert.assertEquals(3, savedState.getInt("current-page"))

        // The list has its files again: go to the open file and hide the loading circle
        filesInList = 5
        fragment.notifyDataSetChanged()
        Assert.assertEquals(3, pager.currentItem)
        Assert.assertEquals(View.GONE, fragment.binding!!.itemProgressBar.visibility)
    }

    @Test
    fun testOptionsItemSelectedDoesNotCrashWhenMediaIsNull() {
        val queryController: SearchQueryController =
            Whitebox.getInternalState(activity, "searchQueryController")
        Whitebox.setInternalState(queryController, "searchMediaFragment", mock<SearchMediaFragment>())
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Assert.assertNotNull(fragment.activity)

        val provider = mock<MediaDetailProvider>()
        doReturn(null).whenever(provider).getMediaAtPosition(any())
        fragment.mediaDetailProvider = provider
        fragment.bookmark = null
        fragment.adapter = mock()

        (fileActions + listOf(R.id.menu_set_as_avatar, R.id.menu_view_user_page)).forEach { id ->
            val item = mock<MenuItem>()
            whenever(item.itemId).thenReturn(id)
            fragment.onOptionsItemSelected(item)
        }
    }

    @Test
    fun testOptionsMenuFallsBackToRestoredFragmentMediaWhenProviderReturnsNull() {
        val provider = mock<MediaDetailProvider>()
        doReturn(null).whenever(provider).getMediaAtPosition(any())
        doReturn(null).whenever(provider).getContributionStateAt(any())
        fragment.mediaDetailProvider = provider

        whenever(media.mediaType).thenReturn(MediaType.IMAGE)
        whenever(media.filename).thenReturn("File:Restored.jpg")
        whenever(sessionManager!!.isUserLoggedIn).thenReturn(true)
        Whitebox.setInternalState(fragment, "sessionManager", sessionManager)
        Whitebox.setInternalState(fragment, "bookmarkDao", mock<BookmarkPicturesDao>())

        val restoredDetailFragment = mock<MediaDetailFragment>()
        doReturn(0).whenever(restoredDetailFragment).index
        doReturn(media).whenever(restoredDetailFragment).media
        val detailAdapter = mock<MediaDetailAdapter>()
        doReturn(restoredDetailFragment).whenever(detailAdapter).currentMediaDetailFragment
        fragment.adapter = detailAdapter

        val hostActivity = Robolectric.buildActivity(SearchActivity::class.java).create().get()
        val realMenu = PopupMenu(hostActivity, View(hostActivity)).menu
        fragment.onCreateOptionsMenu(realMenu, hostActivity.menuInflater)

        fileActions.forEach { Assert.assertTrue(realMenu.findItem(it).isVisible) }
    }
}
