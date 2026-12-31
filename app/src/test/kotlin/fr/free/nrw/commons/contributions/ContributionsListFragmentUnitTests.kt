package fr.free.nrw.commons.contributions

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.os.Looper
import androidx.fragment.app.testing.FragmentScenario
import androidx.fragment.app.testing.launchFragmentInContainer
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.eq
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.upload.WikidataPlace
import io.reactivex.disposables.CompositeDisposable
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.powermock.reflect.Whitebox
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class ContributionsListFragmentUnitTests {
    private lateinit var scenario: FragmentScenario<ContributionsListFragment>
    private lateinit var fragment: ContributionsListFragment

    private val adapter: ContributionsListAdapter = mock()
    private val contribution: Contribution = mock()
    private val media: Media = mock()
    private val wikidataPlace: WikidataPlace = mock()
    private val cameraCoordinator: ContributionCameraCoordinator = mock()

    @Before
    fun setUp() {
        OkHttpConnectionFactory.CLIENT = createTestClient()

        scenario =
            launchFragmentInContainer(
                initialState = Lifecycle.State.RESUMED,
                themeResId = R.style.LightAppTheme,
            ) {
                ContributionsListFragment()
                    .apply {
                        contributionsListPresenter = mock()
                        callback = mock()
                    }.also {
                        fragment = it
                    }
            }

        scenario.onFragment {
            it.adapter = adapter
        }
    }

    @Test
    @Throws(Exception::class)
    fun checkFragmentNotNull() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Assert.assertNotNull(fragment)
    }

    @Test
    @Throws(Exception::class)
    fun testOnDetach() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.onDetach()
    }

    @Test
    @Throws(Exception::class)
    fun testGetContributionStateAt() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        `when`(adapter.getContributionForPosition(anyInt())).thenReturn(contribution)
        fragment.getContributionStateAt(0)
    }

    @Test
    @Throws(Exception::class)
    fun testOnScrollToTop() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.rvContributionsList = mock()
        fragment.scrollToTop()
        verify(fragment.rvContributionsList)?.smoothScrollToPosition(0)
    }

    @Test
    @Throws(Exception::class)
    fun testOnConfirmClicked() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        `when`(contribution.media).thenReturn(media)
        `when`(media.wikiCode).thenReturn("")
        `when`(contribution.wikidataPlace).thenReturn(wikidataPlace)
        fragment.wikipediaHelper.onConfirmClicked(contribution, true)
    }

    @Test
    @Throws(Exception::class)
    fun testGetTotalMediaCount() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.totalMediaCount
    }

    @Test
    @Throws(Exception::class)
    fun testGetMediaAtPositionCaseNonNull() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        `when`(adapter.getContributionForPosition(anyInt())).thenReturn(contribution)
        `when`(contribution.media).thenReturn(media)
        fragment.getMediaAtPosition(0)
    }

    @Test
    @Throws(Exception::class)
    fun testGetMediaAtPositionCaseNull() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        `when`(adapter.getContributionForPosition(anyInt())).thenReturn(null)
        fragment.getMediaAtPosition(0)
    }

    @Test
    @Throws(Exception::class)
    fun testShowAddImageToWikipediaInstructions() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.wikipediaHelper.showAddImageToWikipediaInstructions(contribution)
    }

    @Test
    @Throws(Exception::class)
    fun testAddImageToWikipedia() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.addImageToWikipedia(contribution)
    }

    @Test
    @Throws(Exception::class)
    fun testOpenMediaDetail() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.openMediaDetail(0, true)
    }

    @Test
    @Throws(Exception::class)
    fun testOnViewStateRestored() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.onViewStateRestored(mock())
    }

    @Test
    @Throws(Exception::class)
    fun testOnSaveInstanceState() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.onSaveInstanceState(mock())
    }

    @Test
    @Throws(Exception::class)
    fun testShowNoContributionsUI() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.showNoContributionsUI(true)
    }

    @Test
    @Throws(Exception::class)
    fun testShowProgress() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.showProgress(true)
    }

    @Test
    @Throws(Exception::class)
    fun testShowWelcomeTip() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.showWelcomeTip(true)
    }

    @Test
    @Throws(Exception::class)
    fun testAnimateFAB() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        scenario.onFragment {
            it.requireView().findViewById<FloatingActionButton>(R.id.fab_plus).hide()
        }
        fragment.fabHelper.animateFAB(true)
    }

    @Test
    @Throws(Exception::class)
    fun testAnimateFABCaseShownAndOpen() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        scenario.onFragment {
            it.requireView().findViewById<FloatingActionButton>(R.id.fab_plus).show()
        }
        fragment.fabHelper.animateFAB(true)
    }

    @Test
    @Throws(Exception::class)
    fun testAnimateFABCaseShownAndClose() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        scenario.onFragment {
            it.requireView().findViewById<FloatingActionButton>(R.id.fab_plus).show()
        }
        fragment.fabHelper.animateFAB(false)
    }

    @Test
    @Throws(Exception::class)
    fun testSetListeners() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.fabHelper.setListeners()
    }

    @Test
    @Throws(Exception::class)
    fun testInitializeAnimations() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.fabHelper.initializeAnimations()
    }

    @Test
    @Throws(Exception::class)
    fun testOnConfigurationChanged() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val newConfig: Configuration = mock()
        newConfig.orientation = Configuration.ORIENTATION_LANDSCAPE
        fragment.onConfigurationChanged(newConfig)
    }

    @Test
    @Throws(Exception::class)
    fun testLaunchCustomSelector() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.fabHelper.launchCustomSelector()
    }

    @Test
    fun fabActionsUseMigratedPickers() {
        val imagePicker: ContributionImagePicker = mock()

        scenario.onFragment {
            it.cameraCoordinator = cameraCoordinator
            it.imagePicker = imagePicker
            it.fabHelper.initializeAnimations()
            it.fabHelper.setListeners()
            it.requireView().findViewById<FloatingActionButton>(R.id.fab_video).performClick()
            it.requireView().findViewById<FloatingActionButton>(R.id.fab_camera).performClick()
            it.requireView().findViewById<FloatingActionButton>(R.id.fab_gallery).performClick()
            it.requireView().findViewById<FloatingActionButton>(R.id.fab_custom_gallery).performClick()
        }

        verify(cameraCoordinator).initiateVideoRecord(any<Activity>(), any(), any())
        verify(cameraCoordinator).initiateCameraPick(any<Activity>(), any(), any())
        verify(imagePicker).initiateGalleryPick(any(), any(), eq(true))
        verify(imagePicker).initiateCustomGalleryPickWithPermission(
            any<Activity>(),
            any(),
            eq(false),
        )
    }

    @Test
    @Throws(Exception::class)
    fun testSyncFabOrientation() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.fabHelper.syncFabOrientation(Configuration.ORIENTATION_LANDSCAPE)
        fragment.fabHelper.syncFabOrientation(Configuration.ORIENTATION_PORTRAIT)
    }

    @Test
    fun testContributionsListAdapterGetContributionOutOfBoundsReturnsNull() {
        val listAdapter =
            ContributionsListAdapter(
                mock(),
                mock(),
                mock(),
                CompositeDisposable(),
            )

        Assert.assertNull(listAdapter.getContributionForPosition(0))
        Assert.assertNull(listAdapter.getContributionForPosition(-1))
    }

    @Test
    fun testCheckForNewContributionsTriggersPresenterForSelfWithoutShowingSpinner() {
        val presenter: ContributionsListPresenter = mock()
        val sessionManager: SessionManager = mock()
        `when`(sessionManager.userName).thenReturn("selfUser")

        scenario.onFragment {
            it.contributionsListPresenter = presenter
            it.sessionManager = sessionManager
            Whitebox.setInternalState(it, "userName", "selfUser")

            it.checkForNewContributions()

            Assert.assertFalse(it.binding!!.swipeRefreshLayout.isRefreshing)
        }

        verify(presenter).checkForNewContributions(any())
    }

    @Test
    fun testCheckForNewContributionsSkipsForOtherUser() {
        val presenter: ContributionsListPresenter = mock()
        val sessionManager: SessionManager = mock()
        `when`(sessionManager.userName).thenReturn("selfUser")

        scenario.onFragment {
            it.contributionsListPresenter = presenter
            it.sessionManager = sessionManager
            Whitebox.setInternalState(it, "userName", "otherUser")

            it.checkForNewContributions()
        }

        verify(presenter, never()).checkForNewContributions(any())
    }

    @Test
    fun testCheckForNewContributionsSkipsWhenLoggedOut() {
        val presenter: ContributionsListPresenter = mock()
        val sessionManager: SessionManager = mock()
        `when`(sessionManager.userName).thenReturn(null)

        scenario.onFragment {
            it.contributionsListPresenter = presenter
            it.sessionManager = sessionManager
            Whitebox.setInternalState(it, "userName", null as String?)

            it.checkForNewContributions()
        }

        verify(presenter, never()).checkForNewContributions(any())
    }

    @Test
    fun testCheckForNewContributionsSkipsWhenOffline() {
        val presenter: ContributionsListPresenter = mock()
        val sessionManager: SessionManager = mock()
        `when`(sessionManager.userName).thenReturn("selfUser")

        scenario.onFragment {
            val connectivityManager =
                it.requireContext().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            Shadows.shadowOf(connectivityManager).setActiveNetworkInfo(null)
            it.contributionsListPresenter = presenter
            it.sessionManager = sessionManager
            Whitebox.setInternalState(it, "userName", "selfUser")

            it.checkForNewContributions()
        }

        verify(presenter, never()).checkForNewContributions(any())
    }

    @Test
    fun testRefreshListSetsRefreshingAndDelegatesForSelf() {
        val presenter: ContributionsListPresenter = mock()
        val sessionManager: SessionManager = mock()
        `when`(sessionManager.userName).thenReturn("selfUser")

        scenario.onFragment {
            it.contributionsListPresenter = presenter
            it.sessionManager = sessionManager
            Whitebox.setInternalState(it, "userName", "selfUser")

            it.refreshList()

            Assert.assertTrue(it.binding!!.swipeRefreshLayout.isRefreshing)
            verify(presenter).refreshList(eq(it.binding!!.swipeRefreshLayout), any())
        }
    }

    @Test
    fun testRefreshListSkipsForOtherUser() {
        val presenter: ContributionsListPresenter = mock()
        val sessionManager: SessionManager = mock()
        `when`(sessionManager.userName).thenReturn("selfUser")

        scenario.onFragment {
            it.contributionsListPresenter = presenter
            it.sessionManager = sessionManager
            Whitebox.setInternalState(it, "userName", "otherUser")

            it.refreshList()

            Assert.assertFalse(it.binding!!.swipeRefreshLayout.isRefreshing)
        }

        verify(presenter, never()).refreshList(any(), any())
    }
}
