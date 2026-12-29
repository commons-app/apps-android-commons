package fr.free.nrw.commons.upload

import android.net.Uri
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.annotation.VisibleForTesting
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import com.facebook.drawee.view.SimpleDraweeView
import com.facebook.imagepipeline.request.ImageRequest
import fr.free.nrw.commons.R
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.upload.mediaDetails.isAudioFile
import fr.free.nrw.commons.upload.mediaDetails.knownAudioFile
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/** Opens files to see if they are sound only, so the lists do not wait for it while scrolling */
@VisibleForTesting
internal var uploadFileChecks: Executor = Executors.newSingleThreadExecutor()

/**
 * Shows the file of an upload in the Pending and Failed lists. Sound has no picture to show, so
 * it gets an icon. A video shows a frame from the file, or the icon if none can be read.
 */
internal fun SimpleDraweeView.showUploadThumbnail(contribution: Contribution) {
    val path = contribution.localUriPath?.path
    // Lets a check that ends after the row was reused for another upload be ignored
    setTag(R.id.upload_thumbnail_path, path)
    // A new upload does not save its type, but the app copy of the file keeps its extension
    val mimeType =
        contribution.mimeType
            ?: path?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(File(it).extension.lowercase()) }
    if (mimeType != null && !mimeType.startsWith("image/")) {
        val known = knownAudioFile(mimeType, path)
        if (known == null) {
            // The row shows the video icon until the file is checked
            checkFileInBackground(contribution, mimeType, checkNotNull(path))
        }
        val isAudio = known == true
        val icon =
            AppCompatResources
                .getDrawable(context, if (isAudio) R.drawable.ic_audio_file else R.drawable.ic_video_file)
                ?.mutate()
                ?.apply { setTint(ContextCompat.getColor(context, R.color.primaryColor)) }
        hierarchy.setPlaceholderImage(icon)
        hierarchy.setFailureImage(icon)
        if (isAudio) {
            setImageURI(null as Uri?)
            return
        }
    } else {
        // The row may have shown a sound or video file before being reused
        hierarchy.setPlaceholderImage(null)
        hierarchy.setFailureImage(null)
    }
    val source = contribution.localUri?.toString()
    if (!source.isNullOrEmpty()) {
        setImageRequest(
            if (URLUtil.isFileUrl(source)) {
                ImageRequest.fromUri(Uri.parse(source))
            } else {
                ImageRequest.fromFile(File(source))
            },
        )
    } else {
        // The row may have shown another upload's picture before being reused
        setImageURI(null as Uri?)
    }
}

/** Opens the file off the UI thread, then shows the row again if it still shows this upload */
private fun SimpleDraweeView.checkFileInBackground(
    contribution: Contribution,
    mimeType: String,
    path: String,
) {
    uploadFileChecks.execute {
        // The answer is remembered, so showing the row again does not open the file
        isAudioFile(mimeType, path)
        post {
            if (getTag(R.id.upload_thumbnail_path) == path) {
                showUploadThumbnail(contribution)
            }
        }
    }
}
