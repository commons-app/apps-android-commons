package fr.free.nrw.commons.utils

import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity

/**
 * Headless fragment that runs [RequestMultiplePermissions] for callers without a pre-registered
 * activity-result launcher.
 */
internal class PermissionRequestFragment : Fragment() {
    private var pendingPermissions: Array<String> = emptyArray()
    private var pendingCallback: ((Map<String, Boolean>) -> Unit)? = null

    private val launcher =
        registerForActivityResult(RequestMultiplePermissions()) { results ->
            val callback = pendingCallback
            pendingCallback = null
            if (isAdded) {
                parentFragmentManager
                    .beginTransaction()
                    .remove(this)
                    .commitAllowingStateLoss()
            }
            callback?.invoke(results)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (pendingPermissions.isNotEmpty() && pendingCallback != null) {
            launcher.launch(pendingPermissions)
        } else if (isAdded) {
            parentFragmentManager
                .beginTransaction()
                .remove(this)
                .commitAllowingStateLoss()
        }
    }

    companion object {
        private const val FRAGMENT_TAG = "PermissionRequestFragment"

        /** Attaches a transient fragment to [activity] and launches [permissions]. */
        fun launch(
            activity: FragmentActivity,
            permissions: Array<String>,
            onResult: (Map<String, Boolean>) -> Unit,
        ) {
            val fragmentManager = activity.supportFragmentManager
            val existing = fragmentManager.findFragmentByTag(FRAGMENT_TAG) as? PermissionRequestFragment
            if (existing != null) {
                fragmentManager.beginTransaction().remove(existing).commitNowAllowingStateLoss()
            }
            val fragment =
                PermissionRequestFragment().apply {
                    pendingPermissions = permissions
                    pendingCallback = onResult
                }
            fragmentManager
                .beginTransaction()
                .add(fragment, FRAGMENT_TAG)
                .commitNowAllowingStateLoss()
        }
    }
}
