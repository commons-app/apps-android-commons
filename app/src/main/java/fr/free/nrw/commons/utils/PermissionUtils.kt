package fr.free.nrw.commons.utils

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import fr.free.nrw.commons.R
import fr.free.nrw.commons.upload.UploadActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch


object PermissionUtils {

    @JvmStatic
    val PERMISSIONS_STORAGE: Array<String> = getPermissionsStorage()

    @JvmStatic
    private fun getPermissionsStorage(): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.ACCESS_MEDIA_LOCATION
            )
            Build.VERSION.SDK_INT == Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.ACCESS_MEDIA_LOCATION
            )
            Build.VERSION.SDK_INT > Build.VERSION_CODES.Q -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.ACCESS_MEDIA_LOCATION
            )
            Build.VERSION.SDK_INT == Build.VERSION_CODES.Q -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
                Manifest.permission.ACCESS_MEDIA_LOCATION
            )
            else -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
        }
    }

    /**
     * This method can be used by any activity which requires a permission which has been
     * blocked(marked never ask again by the user) It open the app settings from where the user can
     * manually give us the required permission.
     *
     * @param activity The Activity which requires a permission which has been blocked
     */
    @JvmStatic
    internal fun askUserToManuallyEnablePermissionFromSettings(activity: Activity) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", activity.packageName, null)
        }
        activity.startActivity(intent)
    }

    /**
     * Checks whether the app already has a particular permission
     *
     * @param activity The Activity context to check permissions against
     * @param permissions An array of permission strings to check
     * @return `true if the app has all the specified permissions, `false` otherwise
     */
    @JvmStatic
    fun hasPermission(activity: Activity, permissions: Array<String>): Boolean {
        return permissions.all { permission ->
            ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Shows a rationale dialog explaining why permissions are needed.
     *
     * @param activity The Activity context
     * @param rationaleTitle String resource ID for the dialog title
     * @param rationaleMessage String resource ID for the dialog message
     * @param onPositive Callback when positive button is clicked
     * @param onNegative Optional callback when negative button is clicked
     * @param isForPermanentlyDenied True if showing dialog for permanently denied
     *        permissions (shows "Settings" button instead of "OK")
     */
    internal fun showRationaleDialog(
        activity: Activity,
        rationaleTitle: Int,
        rationaleMessage: Int,
        onPositive: Runnable?,
        onNegative: Runnable? = null,
    ) {
        val isForPermanentlyDenied = onNegative == null
        DialogUtil.showAlertDialog(
            activity = activity,
            options =
                DialogOptions(
                    title = activity.getString(rationaleTitle),
                    message = activity.getString(rationaleMessage),
                    positiveButtonText =
                        activity.getString(
                            if (isForPermanentlyDenied) R.string.navigation_item_settings else R.string.ok,
                        ),
                    negativeButtonText = onNegative?.let { activity.getString(R.string.cancel) },
                    onPositiveBtnClick = onPositive,
                    onNegativeBtnClick = onNegative,
                    cancelable = true,
                    onCancel = onNegative,
                    canceledOnTouchOutside = true,
                ),
        )
    }

    /**
     * Check if the app has partial access permissions.
     */
    @JvmStatic
    fun hasPartialAccess(activity: Activity): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ContextCompat.checkSelfPermission(
                activity, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            ) == PackageManager.PERMISSION_GRANTED &&
                    ContextCompat.checkSelfPermission(
                        activity, Manifest.permission.READ_MEDIA_IMAGES
                    ) == PackageManager.PERMISSION_DENIED
        } else false
    }

    /**
     * Checks for a particular permission and runs the runnable to perform an action when the
     * permission is granted Also, it shows a rationale if needed
     * <p>
     * rationaleTitle and rationaleMessage can be invalid @StringRes. If the value is -1 then no
     * permission rationale will be displayed and permission would be requested
     * <p>
     * Sample usage:
     * <p>
     * PermissionUtils.checkPermissionsAndPerformAction(activity,
     * Manifest.permission.WRITE_EXTERNAL_STORAGE, () -> initiateCameraUpload(activity),
     * R.string.storage_permission_title, R.string.write_storage_permission_rationale);
     * <p>
     * If you don't want the permission rationale to be shown then use:
     * <p>
     * PermissionUtils.checkPermissionsAndPerformAction(activity,
     * Manifest.permission.WRITE_EXTERNAL_STORAGE, () -> initiateCameraUpload(activity), - 1, -1);
     *
     * @param activity            activity requesting permissions
     * @param permissions         the permissions array being requests
     * @param onPermissionGranted the runnable to be executed when the permission is granted
     * @param rationaleTitle      rationale title to be displayed when permission was denied. It can
     *                            be an invalid @StringRes
     * @param rationaleMessage    rationale message to be displayed when permission was denied. It
     *                            can be an invalid @StringRes
     */
    @JvmStatic
    fun checkPermissionsAndPerformAction(
        activity: Activity,
        onPermissionGranted: Runnable,
        rationaleTitle: Int,
        rationaleMessage: Int,
        permissions: Array<String>
    ) {
        if (hasPartialAccess(activity)) {
            CoroutineScope(Dispatchers.Main).launch { onPermissionGranted.run() }
            return
        }
        checkPermissionsAndPerformAction(
            activity, onPermissionGranted, null, rationaleTitle, rationaleMessage, permissions
        )
    }

    /**
     * Checks for a particular permission and runs the corresponding runnables to perform an action
     * when the permission is granted/denied Also, it shows a rationale if needed
     * <p>
     * Sample usage:
     * <p>
     * PermissionUtils.checkPermissionsAndPerformAction(activity,
     * Manifest.permission.WRITE_EXTERNAL_STORAGE, () -> initiateCameraUpload(activity), () ->
     * showMessage(), R.string.storage_permission_title,
     * R.string.write_storage_permission_rationale);
     *
     * @param activity            activity requesting permissions
     * @param permissions         the permissions array being requested
     * @param onPermissionGranted the runnable to be executed when the permission is granted
     * @param onPermissionDenied  the runnable to be executed when the permission is denied(but not
     *                            permanently)
     * @param rationaleTitle      rationale title to be displayed when permission was denied
     * @param rationaleMessage    rationale message to be displayed when permission was denied
     */
    @JvmStatic
    fun checkPermissionsAndPerformAction(
        activity: Activity,
        onPermissionGranted: Runnable,
        onPermissionDenied: Runnable? = null,
        rationaleTitle: Int,
        rationaleMessage: Int,
        permissions: Array<String>
    ) {
        performPermissionCheck(
            activity,
            onPermissionGranted,
            PermissionCheckParameters(
                onPermissionDenied,
                rationaleTitle,
                rationaleMessage,
                permissions.asList(),
            ),
        )
    }

    /**
     * Checks storage permissions from a collection and performs the granted action.
     *
     * @param activity activity requesting permissions
     * @param onPermissionGranted action to run when permissions are granted
     * @param rationaleTitle rationale title to display when permission was denied
     * @param rationaleMessage rationale message to display when permission was denied
     * @param permissions permissions to request
     */
    internal fun checkPermissionsAndPerformActionWithPermissions(
        activity: Activity,
        onPermissionGranted: Runnable,
        rationaleTitle: Int,
        rationaleMessage: Int,
        permissions: Collection<String>,
    ) {
        if (hasPartialAccess(activity)) {
            CoroutineScope(Dispatchers.Main).launch { onPermissionGranted.run() }
            return
        }

        performPermissionCheck(
            activity,
            onPermissionGranted,
            PermissionCheckParameters(null, rationaleTitle, rationaleMessage, permissions),
        )
    }

    /** Requests [permissions] via AndroidX and invokes [onResult] with the grant map. */
    internal fun requestPermissions(
        activity: Activity,
        permissions: Collection<String>,
        onResult: (Map<String, Boolean>) -> Unit,
    ) {
        val fragmentActivity = activity as? FragmentActivity
        if (fragmentActivity == null) {
            onResult(emptyMap())
            return
        }
        PermissionRequestFragment.launch(fragmentActivity, permissions.toTypedArray(), onResult)
    }

    /**
     * Performs the permission request using shared settings.
     */
    private fun performPermissionCheck(
        activity: Activity,
        onPermissionGranted: Runnable,
        request: PermissionCheckParameters,
    ) {
        val shouldShowRationale =
            request.permissions.any {
                ActivityCompat.shouldShowRequestPermissionRationale(activity, it)
            }
        if (shouldShowRationale && request.rationaleTitle != -1 && request.rationaleMessage != -1) {
            showRationaleDialog(
                activity = activity,
                rationaleTitle = request.rationaleTitle,
                rationaleMessage = request.rationaleMessage,
                onPositive =
                    Runnable {
                        if (activity is UploadActivity) {
                            activity.isShowPermissionsDialog = true
                        }
                        launchPermissionRequest(activity, onPermissionGranted, request)
                    },
                onNegative =
                    Runnable {
                        Toast.makeText(
                            activity.applicationContext,
                            R.string.permissions_are_required_for_functionality,
                            Toast.LENGTH_LONG,
                        ).show()
                        if (activity is UploadActivity) {
                            activity.finish()
                        }
                    },
            )
        } else {
            launchPermissionRequest(activity, onPermissionGranted, request)
        }
    }

    /**
     * Stores options shared by the permission request entry points.
     */
    internal data class PermissionCheckParameters(
        val onPermissionDenied: Runnable?,
        val rationaleTitle: Int,
        val rationaleMessage: Int,
        val permissions: Collection<String>,
    )
}

private fun launchPermissionRequest(
    activity: Activity,
    onPermissionGranted: Runnable,
    request: PermissionUtils.PermissionCheckParameters,
) {
    val scope = CoroutineScope(Dispatchers.Main)
    PermissionUtils.requestPermissions(activity, request.permissions) { results ->
        val allGranted = results.isNotEmpty() && results.values.all { it }
        val anyPermanentlyDenied =
            results.entries.any { (permission, granted) ->
                !granted && !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
            }
        when {
            allGranted || PermissionUtils.hasPartialAccess(activity) ->
                scope.launch { onPermissionGranted.run() }
            anyPermanentlyDenied -> {
                PermissionUtils.showRationaleDialog(
                    activity = activity,
                    rationaleTitle = request.rationaleTitle,
                    rationaleMessage = request.rationaleMessage,
                    onPositive =
                        Runnable {
                            PermissionUtils.askUserToManuallyEnablePermissionFromSettings(activity)
                            if (activity is UploadActivity) {
                                activity.isShowPermissionsDialog = true
                            }
                        },
                )
            }
            else -> scope.launch { request.onPermissionDenied?.run() }
        }
    }
}
