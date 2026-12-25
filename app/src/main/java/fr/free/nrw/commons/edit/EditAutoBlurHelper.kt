package fr.free.nrw.commons.edit

import android.view.LayoutInflater
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.ActivityEditBinding
import kotlinx.coroutines.delay
import timber.log.Timber
import kotlin.time.Duration.Companion.milliseconds

/**
 * Coordinates automatic face/plate blur detection and its progress dialog for [EditActivity].
 */
internal object EditAutoBlurHelper {
    private const val AUTO_BLUR_DELAY_MS = 700L
    private const val DISMISS_DELAY_MS = 300L

    /**
     * Runs [AutoBlurDetector] on [imagePath] while showing a modal progress dialog, then
     * enters blur mode and adds any detected regions to [binding]. Shows a message instead if
     * the detection library can't run on this device.
     *
     * @param activity Hosting activity used for dialog inflation, UI thread updates, and toasts.
     * @param binding Activity view binding containing the preview image and blur overlay.
     * @param imagePath Path to the image being edited.
     * @param enterBlurMode Callback invoked to switch the editor into blur mode.
     */
    suspend fun runAutoBlur(
        activity: AppCompatActivity,
        binding: ActivityEditBinding,
        imagePath: String,
        enterBlurMode: () -> Unit,
    ) {
        val (progressDialog, progressBar, percentView) = showProgressDialog(activity)
        val detections =
            try {
                AutoBlurDetector(activity.applicationContext).detect(imagePath) { percent ->
                    activity.runOnUiThread {
                        progressBar?.progress = percent
                        percentView?.text = "$percent%"
                    }
                }
            } catch (e: LinkageError) {
                // commons-ml has no native libraries for this device's processor type.
                // The first attempt throws UnsatisfiedLinkError, later ones NoClassDefFoundError.
                Timber.e(e, "AutoBlur: the detection library can't be loaded")
                progressDialog.dismiss()
                Toast
                    .makeText(
                        activity,
                        activity.getString(R.string.autoblur_not_available),
                        Toast.LENGTH_SHORT,
                    ).show()
                return
            }
        if (detections == null) {
            progressDialog.dismiss()
            Toast
                .makeText(
                    activity,
                    activity.getString(R.string.autoblur_failed_to_load),
                    Toast.LENGTH_SHORT,
                ).show()
            Timber.e("AutoBlur: decodedBitmap is null for $imagePath")
            return
        }
        delay(AUTO_BLUR_DELAY_MS.milliseconds)
        progressDialog.dismiss()
        applyDetections(activity, binding, detections, enterBlurMode)
        progressBar?.postDelayed({ progressDialog.dismiss() }, DISMISS_DELAY_MS)
    }

    /**
     * Builds and displays the non-cancelable auto-detect progress dialog.
     *
     * @param activity Hosting activity used to inflate the dialog layout.
     * @return Triple of the shown dialog, progress bar, and percentage text view.
     */
    private fun showProgressDialog(activity: AppCompatActivity): Triple<AlertDialog, ProgressBar?, TextView?> {
        val dialogView =
            LayoutInflater
                .from(activity)
                .inflate(R.layout.dialog_autodetect_progress, null)
        val progressBar = dialogView.findViewById<ProgressBar>(R.id.autodetect_progress)
        val percentView = dialogView.findViewById<TextView>(R.id.autodetect_percent)
        val progressDialog =
            AlertDialog
                .Builder(activity)
                .setView(dialogView)
                .setCancelable(false)
                .create()
        progressDialog.show()
        return Triple(progressDialog, progressBar, percentView)
    }

    /**
     * Switches to blur mode and applies [detections] to [binding] or notifies the user if empty.
     *
     * @param activity Hosting activity for displaying feedback toasts.
     * @param binding Activity view binding containing the preview image and blur overlay.
     * @param detections Detected blur regions from [AutoBlurDetector].
     * @param enterBlurMode Callback invoked to switch the editor into blur mode.
     */
    private fun applyDetections(
        activity: AppCompatActivity,
        binding: ActivityEditBinding,
        detections: AutoBlurDetector.Detections,
        enterBlurMode: () -> Unit,
    ) {
        enterBlurMode()
        val drawable = binding.iv.drawable
        if (detections.bounds.isEmpty()) {
            Toast
                .makeText(
                    activity,
                    activity.getString(R.string.autoblur_no_region_detected),
                    Toast.LENGTH_SHORT,
                ).show()
        } else if (drawable != null) {
            binding.blurOverlay.addRegions(
                detections.scaledTo(drawable.intrinsicWidth, drawable.intrinsicHeight),
            )
        }
    }
}
