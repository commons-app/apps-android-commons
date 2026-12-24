package fr.free.nrw.commons.settings

import android.app.AlertDialog
import android.app.Dialog
import android.net.Uri
import android.os.Bundle
import androidx.fragment.app.DialogFragment
import fr.free.nrw.commons.R
import fr.free.nrw.commons.utils.handleWebUrl

/**
 * On some devices, the new Photo Picker with GET_CONTENT takeover
 * redacts location tags from EXIF metadata
 *
 * Shows a warning to the user when ACTION_GET_CONTENT intent is enabled
 */
class LocationLossWarningDialogFragment : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        AlertDialog
            .Builder(requireActivity())
            .setMessage(R.string.location_loss_warning)
            .setPositiveButton(R.string.ok, null)
            .setNegativeButton(R.string.read_help_link) { _, _ ->
                handleWebUrl(requireContext(), Uri.parse(GET_CONTENT_PICKER_HELP_URL))
            }.create()
            .apply { setCanceledOnTouchOutside(false) }

    companion object {
        const val TAG = "LocationLossWarningDialogFragment"
        private const val GET_CONTENT_PICKER_HELP_URL = "https://commons-app.github.io/docs.html#get-content"
    }
}
