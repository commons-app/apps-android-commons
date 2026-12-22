package fr.free.nrw.commons.settings

import android.app.Dialog
import android.os.Looper
import android.view.View
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import androidx.preference.Preference
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.recentlanguages.Language
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

/**
 * Checks that the dialogs of the settings screen are still open after a rotation, which
 * recreates the activity.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class SettingsDialogsRotationTest {
    private lateinit var controller: ActivityController<SettingsActivity>

    private val settingsFragment: SettingsFragment
        get() =
            controller.get().supportFragmentManager.findFragmentById(R.id.settingsFragment)
                as SettingsFragment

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
    fun languageDialogKeepsTheTypedTextAfterRotation() {
        click("appUiDefaultLanguagePref")
        latestDialog().findViewById<EditText>(R.id.search_language).setText("fre")

        val dialog = rotate()

        assertEquals("fre", dialog!!.findViewById<EditText>(R.id.search_language).text.toString())
    }

    @Test
    fun languageCanBeChosenAfterRotation() {
        click("descriptionDefaultLanguagePref")

        val dialog = rotate()!!
        val languages = dialog.findViewById<ListView>(R.id.language_list)
        val position = (0 until languages.adapter.count).first { languages.adapter.isEnabled(it) }
        languages.performItemClick(null, position, 0)
        idle()

        assertFalse(dialog.isShowing)
        assertNotNull(settingsFragment.defaultKvStore.getString(Prefs.DESCRIPTION_LANGUAGE, null))
    }

    @Test
    fun recentLanguagesAreStillShownAfterRotation() {
        addRecentLanguage()
        click("appUiDefaultLanguagePref")
        assertEquals(View.VISIBLE, latestDialog().findViewById<View>(R.id.recent_searches).visibility)

        val dialog = rotate()!!

        assertEquals(View.VISIBLE, dialog.findViewById<View>(R.id.recent_searches).visibility)
    }

    @Test
    fun recentLanguagesStayHiddenAfterClearingTheTextAndRotating() {
        addRecentLanguage()
        click("appUiDefaultLanguagePref")
        latestDialog().findViewById<EditText>(R.id.search_language).apply {
            setText("fre")
            setText("")
        }

        // Twice, as the restored dialog has to remember it too
        assertEquals(View.GONE, rotate()!!.findViewById<View>(R.id.recent_searches).visibility)
        assertEquals(View.GONE, rotate()!!.findViewById<View>(R.id.recent_searches).visibility)
    }

    @Test
    fun dialogIsClosedAfterChoosingARecentInterfaceLanguage() {
        addRecentLanguage()
        click("appUiDefaultLanguagePref")
        val recentLanguages = latestDialog().findViewById<ListView>(R.id.language_history_list)
        ShadowDialog.reset()

        // Choosing the language recreates the activity
        recentLanguages.performItemClick(null, 0, 0)
        idle()

        assertNull(ShadowDialog.getLatestDialog())
    }

    @Test
    fun photoPickerWarningStaysOpenAfterRotation() {
        val preference = settingsFragment.findPreference<Preference>("openDocumentPhotoPickerPref")!!
        preference.onPreferenceChangeListener!!.onPreferenceChange(preference, false)
        idle()
        val message = messageOf(latestDialog())

        assertEquals(message, messageOf(rotate()!!))
    }

    @Test
    fun vanishAccountWarningStaysOpenAfterRotation() {
        click(Prefs.VANISHED_ACCOUNT)
        val message = messageOf(latestDialog())

        assertEquals(message, messageOf(rotate()!!))
    }

    @Test
    fun closedDialogDoesNotComeBackAfterRotation() {
        click(Prefs.VANISHED_ACCOUNT)
        latestDialog().dismiss()
        idle()

        assertNull(rotate())
    }

    private fun addRecentLanguage() {
        val dao = settingsFragment.recentLanguagesDao
        if (!dao.findRecentLanguage("es")) {
            dao.addRecentLanguage(Language("Español", "es"))
        }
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

    private fun latestDialog(): Dialog = ShadowDialog.getLatestDialog().also { assertTrue(it.isShowing) }

    private fun messageOf(dialog: Dialog) = dialog.findViewById<TextView>(android.R.id.message).text.toString()

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
}
