package fr.free.nrw.commons.settings.sync

import android.app.Dialog
import android.content.DialogInterface
import android.os.Looper
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.preference.Preference
import com.nhaarman.mockitokotlin2.doReturn
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.times
import com.nhaarman.mockitokotlin2.verify
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.kvstore.loginSkipped
import fr.free.nrw.commons.settings.SettingsActivity
import fr.free.nrw.commons.settings.SettingsFragment
import io.reactivex.subjects.SingleSubject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast
import org.robolectric.util.ReflectionHelpers
import javax.inject.Provider

/**
 * Checks that backing up and restoring the settings survives a rotation, which recreates the
 * activity, both while asking for confirmation and while the sync is running.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class SettingsSyncDialogsRotationTest {
    private val backup = SingleSubject.create<Boolean>()
    private val restore = SingleSubject.create<Boolean>()
    private val syncManager =
        mock<UserSettingsSyncManager> {
            on { backupToUserPage() } doReturn backup
            on { restoreFromUserPage() } doReturn restore
        }

    private lateinit var controller: ActivityController<SettingsActivity>
    private lateinit var originalProvider: Provider<UserSettingsSyncManager>

    private val settingsFragment: SettingsFragment
        get() =
            controller.get().supportFragmentManager.findFragmentById(R.id.settingsFragment)
                as SettingsFragment

    @Before
    fun setUp() {
        controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val handler = settingsFragment.settingsSyncUIHandler
        originalProvider = ReflectionHelpers.getField(handler, PROVIDER_FIELD)
        ReflectionHelpers.setField(handler, PROVIDER_FIELD, Provider { syncManager })
        settingsFragment.defaultKvStore.loginSkipped = false
        settingsFragment.sessionManager.setUserLoggedIn(true)
        // The preferences are only set up for a logged-in user when the screen is created
        rotate()
    }

    @After
    fun tearDown() {
        // The handler is shared with the other tests, so don't leave a sync running
        backup.onSuccess(true)
        restore.onSuccess(true)
        idle()
        settingsFragment.sessionManager.setUserLoggedIn(false)
        ReflectionHelpers.setField(settingsFragment.settingsSyncUIHandler, PROVIDER_FIELD, originalProvider)
        controller.close()
    }

    @Test
    fun backupConfirmationStaysOpenAfterRotation() {
        assertConfirmationStaysOpen(BACKUP)
    }

    @Test
    fun restoreConfirmationStaysOpenAfterRotation() {
        assertConfirmationStaysOpen(RESTORE)
    }

    @Test
    fun cancelledConfirmationDoesNotComeBackAfterRotation() {
        click(BACKUP)
        latestDialog().press(DialogInterface.BUTTON_NEGATIVE)

        assertNull(rotate())
        verify(syncManager, never()).backupToUserPage()
    }

    @Test
    fun backupCanBeStartedAfterRotation() {
        click(BACKUP)
        rotate()!!.press(DialogInterface.BUTTON_POSITIVE)

        verify(syncManager).backupToUserPage()
        verify(syncManager, never()).restoreFromUserPage()
        assertEquals(getString(R.string.sync_in_progress), progressTextOf(latestDialog()))
    }

    @Test
    fun restoreCanBeStartedAfterRotation() {
        click(RESTORE)
        rotate()!!.press(DialogInterface.BUTTON_POSITIVE)

        verify(syncManager).restoreFromUserPage()
        verify(syncManager, never()).backupToUserPage()
    }

    @Test
    fun runningBackupContinuesAfterRotation() {
        start(BACKUP)

        val dialog = rotate()

        assertEquals(getString(R.string.sync_in_progress), progressTextOf(dialog!!))
        assertTrue(backup.hasObservers())
        verify(syncManager, times(1)).backupToUserPage()

        backup.onSuccess(true)
        idle()

        assertFalse(dialog.isShowing)
        assertEquals(getString(R.string.sync_backup_success), ShadowToast.getTextOfLatestToast())
        assertNull(rotate())
    }

    @Test
    fun resultIsShownWhenTheSyncEndsWhileRotating() {
        start(BACKUP)
        ShadowDialog.reset()
        controller.recreate()
        // Not idle yet, so the new screen gets the result right after it is created
        backup.onSuccess(true)
        idle()

        assertFalse(ShadowDialog.getLatestDialog().isShowing)
        assertEquals(1, ShadowToast.shownToastCount())
        assertEquals(getString(R.string.sync_backup_success), ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun failureIsShownAfterRotation() {
        start(BACKUP)
        val dialog = rotate()!!

        backup.onError(IllegalStateException("no network"))
        idle()

        assertFalse(dialog.isShowing)
        assertEquals(
            controller.get().getString(R.string.sync_backup_failed, "no network"),
            ShadowToast.getTextOfLatestToast(),
        )
    }

    @Test
    fun screenIsRecreatedWhenARestoreEndsAfterRotation() {
        start(RESTORE)
        rotate()
        val fragment = settingsFragment

        restore.onSuccess(true)
        idle()

        assertEquals(getString(R.string.sync_restore_success), ShadowToast.getTextOfLatestToast())
        assertNotSame(fragment, settingsFragment)
        assertFalse(latestDialog(expectShowing = false).isShowing)
    }

    @Test
    fun anotherBackupCanBeStartedAfterAFailedOne() {
        start(BACKUP)
        backup.onError(IllegalStateException("no network"))
        idle()

        start(BACKUP)

        verify(syncManager, times(2)).backupToUserPage()
    }

    private fun assertConfirmationStaysOpen(key: String) {
        click(key)
        val message = messageOf(latestDialog())

        assertEquals(message, messageOf(rotate()!!))
        // Twice, as the restored dialog has to remember it too
        assertEquals(message, messageOf(rotate()!!))
    }

    private fun start(key: String) {
        click(key)
        latestDialog().press(DialogInterface.BUTTON_POSITIVE)
    }

    private fun click(key: String) {
        val preference = settingsFragment.findPreference<Preference>(key)!!
        preference.onPreferenceClickListener!!.onPreferenceClick(preference)
        idle()
    }

    /** Recreates the activity and returns the dialog that is shown afterwards, if any. */
    private fun rotate(): Dialog? {
        ShadowDialog.reset()
        controller.recreate()
        idle()
        return ShadowDialog.getLatestDialog()
    }

    private fun latestDialog(expectShowing: Boolean = true): Dialog =
        ShadowDialog.getLatestDialog().also { if (expectShowing) assertTrue(it.isShowing) }

    private fun Dialog.press(button: Int) {
        (this as AlertDialog).getButton(button).performClick()
        idle()
    }

    private fun messageOf(dialog: Dialog) = dialog.findViewById<TextView>(android.R.id.message).text.toString()

    private fun progressTextOf(dialog: Dialog) = dialog.findViewById<TextView>(R.id.progressDialogText).text.toString()

    private fun getString(id: Int) = controller.get().getString(id)

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private companion object {
        const val BACKUP = "backupSettings"
        const val RESTORE = "restoreSettings"
        const val PROVIDER_FIELD = "userSettingsSyncManagerProvider"
    }
}
