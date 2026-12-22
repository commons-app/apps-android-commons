package fr.free.nrw.commons.settings

import android.app.Dialog
import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment

/**
 * Shows the language selection dialog of [SettingsLanguageController].
 * Must be shown with the child fragment manager of [SettingsFragment].
 */
class SettingsLanguageDialogFragment : DialogFragment() {
    private val languageController: SettingsLanguageController
        get() = (requireParentFragment() as SettingsFragment).languageController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isCancelable = false
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = languageController.createLanguageDialog(requireArguments().getString(ARG_PREFERENCE_KEY)!!)
        if (savedInstanceState?.getBoolean(STATE_RECENT_LANGUAGES_HIDDEN) == true) {
            languageController.hideRecentLanguagesSection()
        }
        return dialog
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_RECENT_LANGUAGES_HIDDEN, languageController.isRecentLanguagesSectionHidden)
    }

    companion object {
        const val TAG = "SettingsLanguageDialogFragment"
        private const val ARG_PREFERENCE_KEY = "preferenceKey"
        private const val STATE_RECENT_LANGUAGES_HIDDEN = "recentLanguagesHidden"

        /**
         * Creates the dialog for one of the language settings.
         *
         * @param preferenceKey the key of the language preference to change
         */
        fun newInstance(preferenceKey: String) =
            SettingsLanguageDialogFragment().apply {
                arguments = bundleOf(ARG_PREFERENCE_KEY to preferenceKey)
            }
    }
}
