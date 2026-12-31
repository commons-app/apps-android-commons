package fr.free.nrw.commons.nearby

import android.view.View
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentTransaction
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.contributions.MainActivity
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.databinding.FragmentNearbyParentBinding
import fr.free.nrw.commons.nearby.fragments.NearbyParentFragment
import fr.free.nrw.commons.nearby.presenter.NearbyParentFragmentPresenter
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.mock
import org.mockito.MockitoAnnotations
import org.osmdroid.views.MapView
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/**
 * Unit tests verifying [NearbyParentFragment.onResume] preserves root view visibility
 * when the fragment is hidden or visible in [FragmentManager].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class NearbyParentFragmentOnResumeTest {
    @Mock
    private lateinit var mapView: MapView

    @Mock
    private lateinit var presenter: NearbyParentFragmentPresenter

    private lateinit var fragment: NearbyParentFragment
    private lateinit var fragmentManager: FragmentManager
    private lateinit var activity: MainActivity

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        OkHttpConnectionFactory.CLIENT = createTestClient()
        activity = Robolectric.buildActivity(MainActivity::class.java).create().get()

        fragment = NearbyParentFragment()
        fragmentManager = activity.supportFragmentManager
        val fragmentTransaction: FragmentTransaction = fragmentManager.beginTransaction()
        fragmentTransaction.add(fragment, null)
        fragmentTransaction.commitNowAllowingStateLoss()

        Whitebox.setInternalState(fragment, "presenter", presenter)
    }

    @Test
    fun `onResume preserves GONE visibility on coordinatorLayout when fragment is hidden`() {
        val binding = mock(FragmentNearbyParentBinding::class.java)
        val coordinatorLayout = CoordinatorLayout(activity).apply { visibility = View.GONE }
        Whitebox.setInternalState(binding, "map", mapView)
        Whitebox.setInternalState(binding, "coordinatorLayout", coordinatorLayout)
        Whitebox.setInternalState(fragment, "binding", binding)
        fragmentManager.beginTransaction().hide(fragment).commitNowAllowingStateLoss()

        fragment.onResume()

        Assert.assertTrue(fragment.isHidden)
        Assert.assertEquals(View.GONE, coordinatorLayout.visibility)
    }

    @Test
    fun `onResume preserves VISIBLE visibility on coordinatorLayout when fragment is visible`() {
        val binding = mock(FragmentNearbyParentBinding::class.java)
        val coordinatorLayout = CoordinatorLayout(activity).apply { visibility = View.VISIBLE }
        Whitebox.setInternalState(binding, "map", mapView)
        Whitebox.setInternalState(binding, "coordinatorLayout", coordinatorLayout)
        Whitebox.setInternalState(fragment, "binding", binding)

        fragment.onResume()

        Assert.assertFalse(fragment.isHidden)
        Assert.assertEquals(View.VISIBLE, coordinatorLayout.visibility)
    }
}
