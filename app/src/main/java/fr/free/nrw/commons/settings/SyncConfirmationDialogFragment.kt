package fr.free.nrw.commons.settings

import android.app.Dialog
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import fr.free.nrw.commons.R
import fr.free.nrw.commons.settings.sync.SyncOperation

/**
 * Asks for confirmation before backing up or restoring the settings.
 * Must be shown with the child fragment manager of [SettingsFragment].
 */
class SyncConfirmationDialogFragment : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val operation = SyncOperation.valueOf(requireArguments().getString(ARG_OPERATION)!!)
        val userName = requireArguments().getString(ARG_USER_NAME)
        return AlertDialog
            .Builder(requireContext())
            .setTitle(operation.titleRes)
            .setMessage(getString(operation.messageRes, userName))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.submit) { _, _ ->
                (requireParentFragment() as SettingsFragment).startSync(operation)
            }.create()
    }

    companion object {
        const val TAG = "SyncConfirmationDialogFragment"
        private const val ARG_OPERATION = "operation"
        private const val ARG_USER_NAME = "userName"

        /**
         * Creates the dialog for one of the sync operations.
         *
         * @param operation what to do when the user confirms
         * @param userName the user whose page is used, shown in the message
         */
        fun newInstance(
            operation: SyncOperation,
            userName: String,
        ) = SyncConfirmationDialogFragment().apply {
            arguments = bundleOf(ARG_OPERATION to operation.name, ARG_USER_NAME to userName)
        }
    }
}
