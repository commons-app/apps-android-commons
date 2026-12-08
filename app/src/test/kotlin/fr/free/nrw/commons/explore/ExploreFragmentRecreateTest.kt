package fr.free.nrw.commons.explore

import android.os.Looper
import android.view.View
import androidx.fragment.app.Fragment
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.facebook.drawee.backends.pipeline.Fresco
import com.facebook.soloader.SoLoader
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.contributions.MainActivity
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.media.MediaDetailPagerFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class ExploreFragmentRecreateTest {
    @Before
    fun setUp() {
        OkHttpConnectionFactory.CLIENT = createTestClient()
        // The main screen also starts background jobs (for example the upload count)
        WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext())
        SoLoader.setInTestMode()
        Fresco.initialize(ApplicationProvider.getApplicationContext())
    }

    @Test
    fun exploreUsesTheTabsShownAfterTheScreenIsRecreated() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        controller
            .get()
            .supportFragmentManager
            .beginTransaction()
            .add(R.id.fragmentContainer, ExploreFragment(), "explore")
            .commitNow()
        shadowOf(Looper.getMainLooper()).idle()

        // Switching dark/light mode recreates the screen in the same way
        controller.recreate()
        shadowOf(Looper.getMainLooper()).idle()

        val explore =
            controller
                .get()
                .supportFragmentManager
                .findFragmentByTag("explore") as ExploreFragment
        // Explore must talk to the tabs Android put back on screen, not to new ones nobody shows
        for (tab in listOf("featuredRootFragment", "mobileRootFragment")) {
            val fragment: Fragment = Whitebox.getInternalState(explore, tab)
            assertTrue("$tab is not the tab shown on screen", fragment.isAdded)
        }
        // The map tab is only created when it is near the shown tab, but if Android restored one,
        // Explore must use that one
        val map: ExploreMapRootFragment = Whitebox.getInternalState(explore, "mapRootFragment")
        val restoredMaps = explore.childFragmentManager.fragments.filterIsInstance<ExploreMapRootFragment>()
        assertTrue("Explore made a second map tab", restoredMaps.all { it === map })
        // The restored tab must also know its own list again, or it reports 0 pictures
        val featured: ExploreListRootFragment = Whitebox.getInternalState(explore, "featuredRootFragment")
        val list: Fragment? = Whitebox.getInternalState(featured, "listFragment")
        assertTrue("The restored Featured tab lost its list", list?.isAdded == true)
    }

    @Test
    fun exploreKeepsTheFileOpenWhenTheScreenIsRecreated() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        controller
            .get()
            .supportFragmentManager
            .beginTransaction()
            .add(R.id.fragmentContainer, ExploreFragment(), "explore")
            .commitNow()
        shadowOf(Looper.getMainLooper()).idle()

        // Open a file page on the Featured tab, over its list
        val explore = controller.get().supportFragmentManager.findFragmentByTag("explore") as ExploreFragment
        val featured: ExploreListRootFragment = Whitebox.getInternalState(explore, "featuredRootFragment")
        val list: Fragment = Whitebox.getInternalState(featured, "listFragment")
        featured.setFragment(MediaDetailPagerFragment.newInstance(false, true), list)
        shadowOf(Looper.getMainLooper()).idle()

        controller.recreate()
        shadowOf(Looper.getMainLooper()).idle()

        val restoredExplore =
            controller.get().supportFragmentManager.findFragmentByTag("explore") as ExploreFragment
        val restoredFeatured: ExploreListRootFragment =
            Whitebox.getInternalState(restoredExplore, "featuredRootFragment")
        val restoredDetails =
            restoredFeatured.childFragmentManager.fragments
                .filterIsInstance<MediaDetailPagerFragment>()
                .firstOrNull()
        assertTrue("The file page was closed", restoredDetails?.isAdded == true)
        // The tab must know its file page again, or back and the list updates don't reach it
        val connectedDetails: MediaDetailPagerFragment? = Whitebox.getInternalState(restoredFeatured, "mediaDetails")
        assertSame("The tab lost its file page", restoredDetails, connectedDetails)
        // Same as when a file is opened: no tab strip over the file page
        assertEquals(View.GONE, restoredExplore.binding!!.tabLayout.visibility)
    }
}
