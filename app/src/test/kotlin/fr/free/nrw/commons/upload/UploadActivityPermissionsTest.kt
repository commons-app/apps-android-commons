package fr.free.nrw.commons.upload

import android.Manifest
import android.content.DialogInterface
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.filepicker.Constants.RequestCodes
import fr.free.nrw.commons.filepicker.UploadableFile
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowAlertDialog

/**
 * Covers the storage-permission result handling extracted from
 * [UploadActivity.onRequestPermissionsResult].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class UploadActivityPermissionsTest {
    private lateinit var activity: UploadActivity
    private lateinit var uploadView: UploadActivityView

    @Before
    fun setUp() {
        OkHttpConnectionFactory.CLIENT = createTestClient()
        val intent = Intent()
        intent.putParcelableArrayListExtra(
            UploadActivity.EXTRA_FILES,
            arrayListOf(mock(UploadableFile::class.java)),
        )
        activity = Robolectric.buildActivity(UploadActivity::class.java, intent).create().get()
        uploadView = Whitebox.getInternalState(activity, "uploadView")
    }

    @Test
    fun storagePermissionResultBeforeMarshmallowIsIgnored() {
        val steps = mock(UploadStepSetup::class.java)
        Whitebox.setInternalState(uploadView, "steps", steps)

        activity.onRequestPermissionsResult(
            RequestCodes.STORAGE,
            arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
            intArrayOf(PackageManager.PERMISSION_GRANTED),
        )

        verify(steps, never()).receiveSharedItems()
    }

    @Test
    @Config(sdk = [23])
    fun nonStoragePermissionResultIsIgnored() {
        val steps = mock(UploadStepSetup::class.java)
        Whitebox.setInternalState(uploadView, "steps", steps)

        activity.onRequestPermissionsResult(
            9999,
            arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
            intArrayOf(PackageManager.PERMISSION_GRANTED),
        )

        verify(steps, never()).receiveSharedItems()
        Assert.assertFalse(activity.isFinishing)
    }

    @Test
    @Config(sdk = [23])
    fun grantedStoragePermissionForwardsToReceiveSharedItems() {
        val steps = mock(UploadStepSetup::class.java)
        Whitebox.setInternalState(uploadView, "steps", steps)

        activity.onRequestPermissionsResult(
            RequestCodes.STORAGE,
            arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
            intArrayOf(PackageManager.PERMISSION_GRANTED),
        )

        verify(steps).receiveSharedItems()
    }

    @Test
    @Config(sdk = [23])
    fun deniedStoragePermissionWithoutRationaleShowsDeniedDialogAndClosesOnOk() {
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        shadowOf(activity.packageManager)
            .setShouldShowRequestPermissionRationale(permission, false)

        activity.onRequestPermissionsResult(
            RequestCodes.STORAGE,
            arrayOf(permission),
            intArrayOf(PackageManager.PERMISSION_DENIED),
        )
        shadowOf(Looper.getMainLooper()).idle()

        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        Assert.assertEquals(
            activity.getString(R.string.storage_permissions_denied),
            shadowOf(dialog).title.toString(),
        )

        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        Assert.assertTrue(activity.isFinishing)
    }

    @Test
    @Config(sdk = [23])
    fun deniedStoragePermissionWithRationaleShowsRationaleDialogAndStaysOnScreen() {
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        shadowOf(activity.packageManager)
            .setShouldShowRequestPermissionRationale(permission, true)

        activity.onRequestPermissionsResult(
            RequestCodes.STORAGE,
            arrayOf(permission),
            intArrayOf(PackageManager.PERMISSION_DENIED),
        )
        shadowOf(Looper.getMainLooper()).idle()

        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        Assert.assertEquals(
            activity.getString(R.string.storage_permission_title),
            shadowOf(dialog).title.toString(),
        )

        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        Assert.assertFalse(activity.isFinishing)
    }
}
