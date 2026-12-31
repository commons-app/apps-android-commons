package fr.free.nrw.commons.upload

import android.os.Looper
import android.view.Menu
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.fakes.RoboMenu

/**
 * Unit tests for [UploadProgressActivity].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class UploadProgressActivityUnitTests {
    private lateinit var activity: UploadProgressActivity
    private lateinit var menu: Menu

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(UploadProgressActivity::class.java).create().get()
        menu = RoboMenu(activity)
        activity.menu = menu
    }

    @Test
    fun testUpdateMenuItemsPendingUnpausedShowsPauseAndCancel() {
        shadowOf(Looper.getMainLooper()).idle()
        activity.isPendingIconsVisible = true
        activity.isPaused = false

        activity.updateMenuItems(0)

        assertNotNull(menu.findItem(R.id.pause_icon))
        assertNotNull(menu.findItem(R.id.cancel_icon))
        assertNull(menu.findItem(R.id.resume_icon))
    }

    @Test
    fun testUpdateMenuItemsPendingPausedShowsResumeOnly() {
        shadowOf(Looper.getMainLooper()).idle()
        activity.isPendingIconsVisible = true
        activity.isPaused = true

        activity.updateMenuItems(0)

        assertNotNull(menu.findItem(R.id.resume_icon))
        assertNull(menu.findItem(R.id.pause_icon))
        assertNull(menu.findItem(R.id.cancel_icon))
    }

    @Test
    fun testUpdateMenuItemsPendingHiddenClearsMenu() {
        shadowOf(Looper.getMainLooper()).idle()
        activity.isPendingIconsVisible = false
        activity.isPaused = false

        activity.updateMenuItems(0)

        assertNull(menu.findItem(R.id.pause_icon))
        assertNull(menu.findItem(R.id.cancel_icon))
        assertNull(menu.findItem(R.id.resume_icon))
    }

    @Test
    fun testUpdateMenuItemsFailedVisibleShowsRetryAndCancel() {
        shadowOf(Looper.getMainLooper()).idle()
        activity.isErrorIconsVisisble = true

        activity.updateMenuItems(1)

        assertNotNull(menu.findItem(R.id.retry_icon))
        assertNotNull(menu.findItem(R.id.cancel_icon))
    }

    @Test
    fun testUpdateMenuItemsFailedHiddenClearsMenu() {
        shadowOf(Looper.getMainLooper()).idle()
        activity.isErrorIconsVisisble = false

        activity.updateMenuItems(1)

        assertNull(menu.findItem(R.id.retry_icon))
        assertNull(menu.findItem(R.id.cancel_icon))
    }
}
