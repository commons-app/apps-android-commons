package fr.free.nrw.commons.settings

import android.app.Dialog
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import fr.free.nrw.commons.R
import fr.free.nrw.commons.activity.SingleWebViewActivity
import fr.free.nrw.commons.utils.StringUtil

/**
 * Asks for confirmation before opening the account vanishing request page.
 */
class VanishAccountDialogFragment : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        AlertDialog
            .Builder(requireContext())
            .setTitle(R.string.account_vanish_request_confirm_title)
            .setMessage(StringUtil.fromHtml(getString(R.string.account_vanish_request_confirm)))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.vanish_account) { _, _ ->
                SingleWebViewActivity.showWebView(
                    context = requireActivity(),
                    url = VANISH_ACCOUNT_URL,
                    successUrl = VANISH_ACCOUNT_SUCCESS_URL,
                )
            }.create()

    companion object {
        const val TAG = "VanishAccountDialogFragment"
        private const val VANISH_ACCOUNT_URL = "https://meta.m.wikimedia.org/wiki/Special:Contact/accountvanishapps"
        private const val VANISH_ACCOUNT_SUCCESS_URL =
            "https://meta.m.wikimedia.org/wiki/" +
                "Special:GlobalVanishRequest/vanished"
    }
}
