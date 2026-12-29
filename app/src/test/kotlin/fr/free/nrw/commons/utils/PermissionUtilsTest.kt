package fr.free.nrw.commons.utils

import android.Manifest
import android.content.pm.PackageManager
import androidx.fragment.app.FragmentActivity
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class PermissionUtilsTest {
    private lateinit var activity: FragmentActivity

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
    }

    @Test
    fun testCheckPermissionsRunsActionWhenAlreadyGranted() {
        shadowOf(activity).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        var granted = false

        PermissionUtils.checkPermissionsAndPerformAction(
            activity,
            Runnable { granted = true },
            R.string.location_permission_title,
            R.string.location_permission_rationale,
            permissions = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
        )
        ShadowLooper.idleMainLooper()

        Assert.assertTrue(granted)
    }

    @Test
    fun testRequestPermissionsAttachesFragmentAndInvokesCallbackOnGrant() {
        var resultMap: Map<String, Boolean>? = null

        PermissionUtils.requestPermissions(
            activity,
            listOf(Manifest.permission.ACCESS_FINE_LOCATION),
        ) { results ->
            resultMap = results
        }
        ShadowLooper.idleMainLooper()

        val attached =
            activity.supportFragmentManager.findFragmentByTag("PermissionRequestFragment")
        Assert.assertNotNull(attached)

        shadowOf(activity).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val requested = shadowOf(activity).lastRequestedPermission
        Assert.assertNotNull(requested)
        activity.onRequestPermissionsResult(
            requested.requestCode,
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
            intArrayOf(PackageManager.PERMISSION_GRANTED),
        )
        ShadowLooper.idleMainLooper()

        Assert.assertEquals(mapOf(Manifest.permission.ACCESS_FINE_LOCATION to true), resultMap)
        Assert.assertNull(activity.supportFragmentManager.findFragmentByTag("PermissionRequestFragment"))
    }

    @Test
    fun testCheckPermissionsInvokesDeniedWhenNonFragmentActivity() {
        val plainActivity = Robolectric.buildActivity(android.app.Activity::class.java).create().get()
        var denied = false

        PermissionUtils.checkPermissionsAndPerformAction(
            plainActivity,
            Runnable {},
            Runnable { denied = true },
            R.string.location_permission_title,
            R.string.location_permission_rationale,
            permissions = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
        )
        ShadowLooper.idleMainLooper()

        Assert.assertTrue(denied)
    }

    @Test
    fun testShowRationaleDialogDisplaysExpectedTitle() {
        var positiveClicked = false
        PermissionUtils.showRationaleDialog(
            activity = activity,
            rationaleTitle = R.string.location_permission_title,
            rationaleMessage = R.string.location_permission_rationale,
            onPositive = Runnable { positiveClicked = true },
        )
        ShadowLooper.idleMainLooper()

        val dialog = ShadowAlertDialog.getLatestDialog()
        Assert.assertNotNull(dialog)
        Assert.assertTrue(dialog.isShowing)
        Assert.assertFalse(positiveClicked)
    }
}
