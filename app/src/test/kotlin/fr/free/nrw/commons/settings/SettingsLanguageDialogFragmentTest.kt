package fr.free.nrw.commons.settings

import android.app.Dialog
import android.os.Looper
import android.view.MotionEvent
import androidx.preference.Preference
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import org.junit.After
import org.junit.Assert.assertFalse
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class SettingsLanguageDialogFragmentTest {
    private lateinit var controller: ActivityController<SettingsActivity>

    @Before
    fun setUp() {
        controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        idle()
    }

    @After
    fun tearDown() {
        controller.close()
    }

    @Test
    fun backClosesTheInterfaceLanguageDialog() = assertBackCloses("appUiDefaultLanguagePref")

    @Test
    fun backClosesTheDescriptionLanguageDialog() = assertBackCloses("descriptionDefaultLanguagePref")

    @Test
    fun touchingOutsideKeepsTheDialogOpen() {
        val dialog = openDialog("appUiDefaultLanguagePref")

        dialog.onTouchEvent(MotionEvent.obtain(0, 0, MotionEvent.ACTION_OUTSIDE, 0f, 0f, 0))
        idle()

        assertTrue(dialog.isShowing)
    }

    @Suppress("DEPRECATION")
    private fun assertBackCloses(preferenceKey: String) {
        val dialog = openDialog(preferenceKey)

        dialog.onBackPressed()
        idle()

        assertFalse(dialog.isShowing)
        assertFalse(controller.get().isFinishing)
    }

    private fun openDialog(preferenceKey: String): Dialog {
        val fragment =
            controller.get().supportFragmentManager.findFragmentById(R.id.settingsFragment)
                as SettingsFragment
        val preference = fragment.findPreference<Preference>(preferenceKey)!!
        preference.onPreferenceClickListener!!.onPreferenceClick(preference)
        idle()
        return ShadowDialog.getLatestDialog().also { assertTrue(it.isShowing) }
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
}
