package fr.free.nrw.commons.upload.mediaDetails

import android.view.View
import androidx.lifecycle.lifecycleScope
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.FragmentUploadMediaDetailFragmentBinding
import fr.free.nrw.commons.upload.UploadItem
import fr.free.nrw.commons.upload.conversion.VideoConversions
import fr.free.nrw.commons.utils.DialogOptions
import fr.free.nrw.commons.utils.DialogUtil.showAlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Shows a phone video while it is converted to WebM, then the WebM like any other video.
 *
 * @return false if [uploadItem] is not a converted video, so the page shows it as usual
 */
internal fun UploadMediaDetailView.showConversion(
    binding: FragmentUploadMediaDetailFragmentBinding,
    uploadItem: UploadItem,
): Boolean {
    val mimeType = uploadItem.mimeType?.takeIf { uploadItem.convertedFromVideo }
    val path = uploadItem.mediaUri?.toString()
    val videoUri = uploadItem.contentUri
    if (mimeType == null || path == null || videoUri == null) {
        return false
    }
    val scope = fragment.viewLifecycleOwner.lifecycleScope
    binding.btnTrimVideo.visibility = View.VISIBLE
    binding.btnTrimVideo.setOnClickListener { openTrimDialog() }
    binding.followConversion(
        path,
        videoUri,
        scope,
        ConversionActions(
            onCancel = { confirmStopConversion() },
            onRemove = { removeVideo() },
            onConverted = {
                if (fragment.hasChangedTrim || fragment.uploadableFile?.trim != null) forgetQualityCheck()
                checkConvertedVideo()
                scope.launch {
                    val context = fragment.requireContext().applicationContext
                    val name = withContext(Dispatchers.IO) { convertedName(context, videoUri) }
                    bindingProvider()?.showFileCard(path, videoUri, mimeType, scope, name) { isAudio ->
                        fragment.filePlayer.play(path, mimeType, isAudio)
                    }
                }
            },
        ),
    )
    return true
}

/**
 * Checks the converted video like any other file, for example whether it is already on Commons.
 * This waits for the WebM to be complete, because Commons keeps the checksum of the WebM, not of
 * the phone video.
 */
private fun UploadMediaDetailView.checkConvertedVideo() {
    if (fragment.indexOfFragment >= 0) {
        fragment.presenter.getImageQuality(
            fragment.indexOfFragment,
            fragment.inAppPictureLocation,
            fragment.requireActivity(),
        )
    }
}

/** Asks before stopping, because the video is then removed from the upload. */
private fun UploadMediaDetailView.confirmStopConversion() {
    val activity = fragment.requireActivity()
    showAlertDialog(
        activity,
        DialogOptions(
            title = activity.getString(R.string.upload_conversion_stop_title),
            message = activity.getString(R.string.upload_conversion_stop_desc),
            positiveButtonText = activity.getString(R.string.upload_conversion_stop),
            negativeButtonText = activity.getString(R.string.upload_conversion_keep),
            onPositiveBtnClick = { removeVideo() },
        ),
    )
}

/** Stops converting the video, if it still is, and removes it from the upload. */
private fun UploadMediaDetailView.removeVideo() {
    fragment.uploadableFile?.let { VideoConversions.cancel(fragment.requireContext(), it) }
    fragment.fragmentCallback?.deletePictureAtIndex(fragment.indexOfFragment)
}
