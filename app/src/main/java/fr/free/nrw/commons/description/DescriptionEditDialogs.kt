package fr.free.nrw.commons.description

import android.app.ProgressDialog
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import fr.free.nrw.commons.R
import fr.free.nrw.commons.utils.DialogUtil.showAlertDialog

/** Owns the informational and progress dialogs for editing descriptions. */
internal class DescriptionEditDialogs(
    private val activity: ComponentActivity,
) : DefaultLifecycleObserver {
    private var progressDialog: ProgressDialog? = null

    init {
        activity.lifecycle.addObserver(this)
    }

    /**
     * show dialog with info
     * @param titleStringID Title ID
     * @param messageStringId Message ID
     */
    fun showInfoAlert(
        titleStringID: Int,
        messageStringId: Int,
    ) {
        showAlertDialog(
            activity,
            activity.getString(titleStringID),
            activity.getString(messageStringId),
            activity.getString(R.string.ok),
            null,
        )
    }

    /** Shows progress while descriptions and captions are being updated. */
    fun showLoggingProgressBar() {
        if (progressDialog?.isShowing == true) return
        progressDialog = ProgressDialog(activity)
        progressDialog!!.isIndeterminate = true
        progressDialog!!.setTitle(activity.getString(R.string.updating_caption_title))
        progressDialog!!.setMessage(activity.getString(R.string.updating_caption_message))
        progressDialog!!.setCancelable(false)
        progressDialog!!.show()
    }

    /** Hides the progress shown while descriptions and captions are being updated. */
    fun dismissLoggingProgressBar() {
        progressDialog?.dismiss()
        progressDialog = null
    }

    override fun onDestroy(owner: LifecycleOwner) {
        dismissLoggingProgressBar()
    }
}
