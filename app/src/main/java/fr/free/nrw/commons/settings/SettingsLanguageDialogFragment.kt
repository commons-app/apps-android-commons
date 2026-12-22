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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isCancelable = false
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        (requireParentFragment() as SettingsFragment)
            .languageController
            .createLanguageDialog(requireArguments().getString(ARG_PREFERENCE_KEY)!!)

    companion object {
        const val TAG = "SettingsLanguageDialogFragment"
        private const val ARG_PREFERENCE_KEY = "preferenceKey"

        fun newInstance(preferenceKey: String) =
            SettingsLanguageDialogFragment().apply {
                arguments = bundleOf(ARG_PREFERENCE_KEY to preferenceKey)
            }
    }
}
