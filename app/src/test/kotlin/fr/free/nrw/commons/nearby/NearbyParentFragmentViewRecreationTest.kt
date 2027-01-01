package fr.free.nrw.commons.nearby

import android.view.LayoutInflater
import android.widget.TextView
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.bookmarks.locations.BookmarkLocationsDao
import fr.free.nrw.commons.contributions.MainActivity
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.databinding.FragmentNearbyParentBinding
import fr.free.nrw.commons.nearby.fragments.NearbyParentFragment
import fr.free.nrw.commons.nearby.presenter.NearbyParentFragmentPresenter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class NearbyParentFragmentViewRecreationTest {
    private lateinit var activity: MainActivity
    private lateinit var fragment: NearbyParentFragment

    @Before
    fun setUp() {
        OkHttpConnectionFactory.CLIENT = createTestClient()
        activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        fragment = NearbyParentFragment()
        activity.supportFragmentManager
            .beginTransaction()
            .add(fragment, null)
            .commitNowAllowingStateLoss()

        val bookmarkLocationDao: BookmarkLocationsDao = mock()
        runBlocking {
            whenever(bookmarkLocationDao.findBookmarkLocation(any())).thenReturn(false)
        }
        Whitebox.setInternalState(fragment, "bookmarkLocationDao", bookmarkLocationDao)
        Whitebox.setInternalState(fragment, "presenter", mock<NearbyParentFragmentPresenter>())
    }

    @Test
    fun `place details are shown in the new view after the view is recreated`() {
        val oldBinding = createView()
        showPlaceDetails("First place")
        assertEquals("First place", titleIn(oldBinding))

        fragment.onDestroyView()
        val newBinding = createView()
        showPlaceDetails("Second place")

        assertEquals("Second place", titleIn(newBinding))
    }

    private fun createView(): FragmentNearbyParentBinding {
        val binding = FragmentNearbyParentBinding.inflate(LayoutInflater.from(activity))
        Whitebox.setInternalState(fragment, "binding", binding)
        return binding
    }

    private fun showPlaceDetails(placeName: String) {
        val place =
            Place().apply {
                name = placeName
                label = Label.UNKNOWN
                longDescription = ""
                pic = ""
            }
        val method =
            NearbyParentFragment::class.java.getDeclaredMethod("passInfoToSheet", Place::class.java)
        method.isAccessible = true
        method.invoke(fragment, place)
    }

    private fun titleIn(binding: FragmentNearbyParentBinding): String {
        val title = binding.root.findViewById<TextView>(R.id.title)
        return title.text.toString()
    }
}
