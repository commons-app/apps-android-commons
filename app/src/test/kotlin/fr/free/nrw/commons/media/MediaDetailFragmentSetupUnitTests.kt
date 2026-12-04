package fr.free.nrw.commons.media

import android.view.LayoutInflater
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.facebook.drawee.backends.pipeline.Fresco
import com.facebook.soloader.SoLoader
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.databinding.FragmentMediaDetailBinding
import fr.free.nrw.commons.explore.SearchActivity
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.utils.LangCodeUtils.getLocalizedResources
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.util.Locale

/**
 * Tests for the setup steps that [MediaDetailFragment.onCreateView] runs.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class MediaDetailFragmentSetupUnitTests {
    private lateinit var activity: SearchActivity
    private lateinit var fragment: MediaDetailFragment
    private lateinit var binding: FragmentMediaDetailBinding
    private val sessionManager = mock(SessionManager::class.java)
    private val applicationKvStore = mock(JsonKvStore::class.java)

    @Before
    fun setUp() {
        OkHttpConnectionFactory.CLIENT = createTestClient()
        SoLoader.setInTestMode()
        Fresco.initialize(ApplicationProvider.getApplicationContext())
        activity = Robolectric.buildActivity(SearchActivity::class.java).create().get()
        fragment = MediaDetailFragment()
        activity.supportFragmentManager
            .beginTransaction()
            .add(fragment, null)
            .commitNowAllowingStateLoss()
        binding = FragmentMediaDetailBinding.inflate(LayoutInflater.from(activity))
        Whitebox.setInternalState(fragment, "_binding", binding)
        fragment.sessionManager = sessionManager
        fragment.applicationKvStore = applicationKvStore
    }

    @Test
    fun initDeletionReasonsFillsBothListsInTheSameOrder() {
        val ids =
            listOf(
                R.string.deletion_reason_uploaded_by_mistake,
                R.string.deletion_reason_publicly_visible,
                R.string.deletion_reason_not_interesting,
                R.string.deletion_reason_no_longer_want_public,
                R.string.deletion_reason_bad_for_my_privacy,
            )

        fragment.initDeletionReasons()

        Assert.assertEquals(ids.map { fragment.getString(it) }, fragment.reasonList)
        val english = getLocalizedResources(activity, Locale.ENGLISH)
        Assert.assertEquals(ids.map { english.getString(it) }, fragment.reasonListEnglishMappings)
    }

    @Test
    fun editButtonsAreHiddenWhenLoggedOutAndLoginSkipped() {
        `when`(sessionManager.isUserLoggedIn).thenReturn(false)
        `when`(applicationKvStore.getBoolean("login_skipped", false)).thenReturn(true)

        fragment.updateEditButtonsVisibility()

        Assert.assertEquals(View.GONE, binding.categoryEditButton.visibility)
        Assert.assertEquals(View.GONE, binding.descriptionEdit.visibility)
        Assert.assertEquals(View.GONE, binding.depictionsEditButton.visibility)
        Assert.assertEquals(View.GONE, binding.nominateDeletion.visibility)
        Assert.assertEquals(View.GONE, binding.coordinateEdit.visibility)
    }

    @Test
    fun editButtonsAreShownWhenLoggedIn() {
        `when`(sessionManager.isUserLoggedIn).thenReturn(true)
        `when`(applicationKvStore.getBoolean("login_skipped", false)).thenReturn(false)
        val nominateBefore = binding.nominateDeletion.visibility
        val coordinateBefore = binding.coordinateEdit.visibility

        fragment.updateEditButtonsVisibility()

        Assert.assertEquals(View.VISIBLE, binding.categoryEditButton.visibility)
        Assert.assertEquals(View.VISIBLE, binding.descriptionEdit.visibility)
        Assert.assertEquals(View.VISIBLE, binding.depictionsEditButton.visibility)
        Assert.assertEquals(nominateBefore, binding.nominateDeletion.visibility)
        Assert.assertEquals(coordinateBefore, binding.coordinateEdit.visibility)
    }
}
