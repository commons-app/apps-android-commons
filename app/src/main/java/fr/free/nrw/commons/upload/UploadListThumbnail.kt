package fr.free.nrw.commons.upload

import android.net.Uri
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import com.facebook.drawee.view.SimpleDraweeView
import com.facebook.imagepipeline.request.ImageRequest
import fr.free.nrw.commons.R
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.upload.mediaDetails.isAudioFile
import java.io.File

/**
 * Shows the file of an upload in the Pending and Failed lists. Sound has no picture to show, so
 * it gets an icon. A video shows a frame from the file, or the icon if none can be read.
 */
internal fun SimpleDraweeView.showUploadThumbnail(contribution: Contribution) {
    val path = contribution.localUriPath?.path
    // A new upload does not save its type, but the app copy of the file keeps its extension
    val mimeType =
        contribution.mimeType
            ?: path?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(File(it).extension.lowercase()) }
    if (mimeType != null && !mimeType.startsWith("image/")) {
        val isAudio = isAudioFile(mimeType, path)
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
