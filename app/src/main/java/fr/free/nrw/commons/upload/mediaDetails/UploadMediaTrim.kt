package fr.free.nrw.commons.upload.mediaDetails

import android.view.View
import fr.free.nrw.commons.kvstore.BasicKvStore
import fr.free.nrw.commons.upload.UploadActivity
import fr.free.nrw.commons.upload.conversion.TrimRange
import fr.free.nrw.commons.upload.conversion.VideoConversions
import fr.free.nrw.commons.utils.ImageUtils
import org.json.JSONException
import org.json.JSONObject
import timber.log.Timber

/** True while a video has no WebM yet after its trim was changed. */
internal val UploadMediaDetailFragment.isTrimPending: Boolean
    get() {
        val file = uploadableFile ?: return false
        // The saved trim still tells after the screen was recreated
        return (hasChangedTrim || file.trim != null) && !file.file.exists()
    }

/** Applies what the user chooses in the trim dialog, also after the screen was recreated. */
internal fun UploadMediaDetailView.listenForTrim() {
    fragment.childFragmentManager.setFragmentResultListener(
        TrimVideoDialogFragment.REQUEST_KEY,
        fragment,
    ) { _, result -> applyTrim(TrimVideoDialogFragment.trimFromResult(result)) }
}

/** Opens the trim dialog for this page's video. */
internal fun UploadMediaDetailView.openTrimDialog() {
    val file = fragment.uploadableFile ?: return
    if (fragment.childFragmentManager.findFragmentByTag(TrimVideoDialogFragment.REQUEST_KEY) != null) return
    // The dialog has its own player, and the phone may only have a few video decoders
    closeCardPlayer()
    TrimVideoDialogFragment
        .newInstance(file.contentUri, file.trim)
        .show(fragment.childFragmentManager, TrimVideoDialogFragment.REQUEST_KEY)
}

/** Converts the video again with [trim], and forgets what was checked on the earlier WebM. */
private fun UploadMediaDetailView.applyTrim(trim: TrimRange?) {
    val file = fragment.uploadableFile ?: return
    if (file.trim == trim) return
    file.trim = trim
    fragment.hasChangedTrim = true
    closeCardPlayer()
    bindingProvider()?.let {
        it.btnPlayFile.visibility = View.GONE
        it.tvCannotPreview.visibility = View.GONE
        // Once a WebM was shown, its length and size describe a file that is now deleted
        if (it.llConversion.tag != null) it.tvFileDetails.text = null
    }
    forgetQualityCheck()
    VideoConversions.restart(fragment.requireContext(), file)
}

/**
 * Makes the next quality check, with its duplicate check, run again. The stored result must go
 * too, or moving between pages would bring it back.
 */
internal fun UploadMediaDetailView.forgetQualityCheck() {
    currentUploadItem()?.imageQuality = ImageUtils.IMAGE_WAIT
    val store = BasicKvStore(fragment.requireContext(), UploadActivity.STORE_NAME_FOR_CURRENT_UPLOAD_IMAGE_SIZE)
    val stored = store.getString(UploadMediaQualityHelper.UPLOAD_QUALITIES_KEY, null) ?: return
    try {
        val qualities = JSONObject(stored)
        qualities.remove("UploadItem${fragment.indexOfFragment}")
        store.putString(UploadMediaQualityHelper.UPLOAD_QUALITIES_KEY, qualities.toString())
    } catch (e: JSONException) {
        Timber.e(e)
    }
}

/** Puts the video frame or icon back in place of the player, and frees the player's decoder. */
private fun UploadMediaDetailView.closeCardPlayer() {
    val binding = bindingProvider() ?: return
    if (binding.pvFilePlayer.visibility != View.VISIBLE) return
    fragment.filePlayer.release()
    binding.pvFilePlayer.visibility = View.GONE
    binding.btnPlayFile.visibility = View.VISIBLE
    if (binding.ivVideoFrame.drawable != null) {
        binding.ivVideoFrame.visibility = View.VISIBLE
    } else {
        binding.ivFileType.visibility = View.VISIBLE
    }
}
