package fr.free.nrw.commons.explore.paging

import android.os.Looper
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.contributions.MainActivity
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.explore.ExploreFragment
import fr.free.nrw.commons.explore.categories.media.CategoriesMediaFragment
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class BasePagingFragmentRecreateTest {
    @Before
    fun setUp() {
        OkHttpConnectionFactory.CLIENT = createTestClient()
        // The main screen also starts background jobs (for example the upload count)
        WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext())
    }

    @Test
    fun listKeepsWhatItLoadedWhenTheScreenIsRecreated() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        controller
            .get()
            .supportFragmentManager
            .beginTransaction()
            .add(R.id.fragmentContainer, ExploreFragment(), "explore")
            .commitNow()
        shadowOf(Looper.getMainLooper()).idle()
        val listBefore = featuredList(controller)
        val presenterBefore = listBefore.listPresenter

        // Switching dark/light mode recreates the screen in the same way
        controller.recreate()
        shadowOf(Looper.getMainLooper()).idle()

        val listAfter = featuredList(controller)
        assertNotSame("Android should have made a new list fragment", listBefore, listAfter)
        // The presenter holds what the list loaded, so a new one would load everything again
        assertSame("The list lost what it loaded", presenterBefore, listAfter.listPresenter)
    }

    @Test
    fun listKeepsItsScrollPositionWhenTheConfigurationChanges() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        controller
            .get()
            .supportFragmentManager
            .beginTransaction()
            .add(R.id.fragmentContainer, ExploreFragment(), "explore")
            .commitNow()
        shadowOf(Looper.getMainLooper()).idle()
        val list = featuredList(controller)
        val recyclerView = list.requireView().findViewById<RecyclerView>(R.id.paginatedSearchResultsList)
        val layoutManagerBefore = recyclerView.layoutManager

        // Some phones send this right after a dark/light mode switch
        list.onConfigurationChanged(list.resources.configuration)

        // The layout manager holds the scroll position, so a new one would start again at the top
        assertSame("The list lost its scroll position", layoutManagerBefore, recyclerView.layoutManager)
    }

    /** Returns the Featured list inside Explore's Featured tab. */
    private fun featuredList(controller: ActivityController<MainActivity>): CategoriesMediaFragment {
        val explore =
            controller
                .get()
                .supportFragmentManager
                .findFragmentByTag("explore") as ExploreFragment
        return explore.childFragmentManager.fragments
            .flatMap { it.childFragmentManager.fragments }
            .filterIsInstance<CategoriesMediaFragment>()
            .first { it.arguments?.getString("categoryName") == "Featured_pictures_on_Wikimedia_Commons" }
    }
}
