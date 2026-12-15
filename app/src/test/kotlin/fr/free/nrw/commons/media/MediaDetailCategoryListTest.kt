package fr.free.nrw.commons.media

import android.view.LayoutInflater
import android.widget.TextView
import androidx.fragment.app.FragmentTransaction
import androidx.test.core.app.ApplicationProvider
import com.facebook.drawee.backends.pipeline.Fresco
import com.facebook.soloader.SoLoader
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.databinding.FragmentMediaDetailBinding
import fr.free.nrw.commons.explore.SearchActivity
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/**
 * The "None selected" placeholder is shown when a file has no categories, but it must not end up
 * in media.categories, which the category editor sends back as the file's existing categories.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class MediaDetailCategoryListTest {
    private lateinit var fragment: MediaDetailFragment
    private lateinit var binding: FragmentMediaDetailBinding
    private lateinit var media: Media
    private lateinit var noneSelected: String

    @Before
    fun setUp() {
        OkHttpConnectionFactory.CLIENT = createTestClient()
        SoLoader.setInTestMode()
        Fresco.initialize(ApplicationProvider.getApplicationContext())

        val activity = Robolectric.buildActivity(SearchActivity::class.java).create().get()
        fragment = MediaDetailFragment()
        val transaction: FragmentTransaction = activity.supportFragmentManager.beginTransaction()
        transaction.add(fragment, null)
        transaction.commitNowAllowingStateLoss()

        binding = FragmentMediaDetailBinding.inflate(LayoutInflater.from(activity))
        media = Media(filename = "File:Example.jpg")
        Whitebox.setInternalState(fragment, "_binding", binding)
        Whitebox.setInternalState(fragment, "media", media)
        fragment.sessionManager = mock(SessionManager::class.java)
        noneSelected = activity.getString(R.string.detail_panel_cats_none)
    }

    private fun shownCategories(): List<String> {
        val container = binding.mediaDetailCategoryContainer
        return (0 until container.childCount).map {
            container
                .getChildAt(it)
                .findViewById<TextView>(R.id.mediaDetailCategoryItemText)
                .text
                .toString()
        }
    }

    @Test
    fun `a file without categories shows the placeholder but does not store it`() {
        fragment.updateCategoryList("{{Information|description=A bridge}}")

        assertEquals(listOf(noneSelected), shownCategories())
        assertEquals(emptyList<String>(), media.categories)
    }

    @Test
    fun `an edit that leaves no categories shows the placeholder but does not store it`() {
        fragment.refreshCategoryList(emptyList())

        assertEquals(listOf(noneSelected), shownCategories())
        assertEquals(emptyList<String>(), media.categories)
    }

    @Test
    fun `categories added by an edit replace the placeholder`() {
        fragment.updateCategoryList("{{Information|description=A bridge}}")
        fragment.refreshCategoryList(listOf("Bridges"))

        assertEquals(listOf("Bridges"), shownCategories())
        assertEquals(listOf("Bridges"), media.categories)
    }

    @Test
    fun `stored categories keep their sort keys and are shown without them`() {
        fragment.updateCategoryList("[[Category:Bridges|Albi]]\n[[Category:Rivers]]")

        assertEquals(listOf("Bridges", "Rivers"), shownCategories())
        assertEquals(listOf("Bridges|Albi", "Rivers"), media.categories)
    }
}
