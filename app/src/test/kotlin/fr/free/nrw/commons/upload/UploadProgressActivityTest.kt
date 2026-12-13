package fr.free.nrw.commons.upload

import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.createTestClient
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
class UploadProgressActivityTest {
    @Before
    fun setUp() {
        OkHttpConnectionFactory.CLIENT = createTestClient()
    }

    /**
     * When the screen is recreated, Android restores the tab fragments under the tags the
     * pager used, so the menu must call those instead of fresh instances that were never
     * attached. See #6433.
     */
    @Test
    fun `tabs use the fragments restored after the screen is recreated`() {
        val activity = Robolectric.buildActivity(UploadProgressActivity::class.java).create().get()

        val restoredPending = PendingUploadsFragment()
        val restoredFailed = FailedUploadsFragment()
        activity.supportFragmentManager
            .beginTransaction()
            .add(restoredPending, pagerTag(0))
            .add(restoredFailed, pagerTag(1))
            .commitNow()

        activity.setTabs()

        assertSame(restoredPending, activity.viewPagerAdapter!!.getItem(0))
        assertSame(restoredFailed, activity.viewPagerAdapter!!.getItem(1))
    }

    @Test
    fun `tabs create new fragments when there is nothing to restore`() {
        val activity = Robolectric.buildActivity(UploadProgressActivity::class.java).create().get()
        val pendingOnFirstCreate = activity.viewPagerAdapter!!.getItem(0)
        val failedOnFirstCreate = activity.viewPagerAdapter!!.getItem(1)

        activity.setTabs()

        assertNotSame(pendingOnFirstCreate, activity.viewPagerAdapter!!.getItem(0))
        assertNotSame(failedOnFirstCreate, activity.viewPagerAdapter!!.getItem(1))
    }

    private fun pagerTag(position: Int) = "android:switcher:${R.id.upload_progress_view_pager}:$position"
}
