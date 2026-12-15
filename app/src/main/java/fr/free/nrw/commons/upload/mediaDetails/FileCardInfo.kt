package fr.free.nrw.commons.upload.mediaDetails

import android.content.ContentResolver
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.DateUtils
import android.text.format.Formatter
import android.view.View
import androidx.lifecycle.LifecycleCoroutineScope
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.FragmentUploadMediaDetailFragmentBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

internal data class FileCardInfo(
    val name: String,
    val durationMs: Long?,
    val sizeBytes: Long,
)

/**
 * Reads the name, length and size of a local file.
 *
 * @param path the app copy of the file
 * @param contentUri where the file was picked or shared from
 */
internal fun readFileCardInfo(
    context: Context,
    path: String,
    contentUri: Uri?,
): FileCardInfo {
    val retriever = MediaMetadataRetriever()
    val durationMs =
        runCatching {
            retriever.setDataSource(path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
        }.getOrNull()?.toLongOrNull()
    runCatching { retriever.release() }
    val file = File(path)
    return FileCardInfo(displayName(context, contentUri) ?: file.name, durationMs, file.length())
}

private fun displayName(
    context: Context,
    contentUri: Uri?,
): String? {
    if (contentUri?.scheme != ContentResolver.SCHEME_CONTENT) {
        return null
    }
    return runCatching {
        context.contentResolver
            .query(contentUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull()
}

/** For example "OGG · 03:12 · 4.2 MB". Leaves out what is unknown. */
internal fun formatFileCardDetails(
    context: Context,
    info: FileCardInfo,
): String =
    buildList {
        val type = info.name.substringAfterLast('.', "").uppercase(Locale.ROOT)
        if (type.isNotEmpty()) {
            add(type)
        }
        info.durationMs?.takeIf { it > 0 }?.let {
            add(DateUtils.formatElapsedTime(TimeUnit.MILLISECONDS.toSeconds(it)))
        }
        if (info.sizeBytes > 0) {
            add(Formatter.formatFileSize(context, info.sizeBytes))
        }
    }.joinToString(" · ")

/**
 * Shows an icon, the file name, the length and the size instead of the picture preview, which
 * stays blank for audio and video. For videos, a frame from the video replaces the icon when
 * Android can read one.
 */
internal fun FragmentUploadMediaDetailFragmentBinding.showFileCard(
    path: String,
    contentUri: Uri?,
    mimeType: String,
    scope: LifecycleCoroutineScope,
) {
    backgroundImage.visibility = View.GONE
    llFileCard.visibility = View.VISIBLE
    val context = root.context.applicationContext
    scope.launch {
        val (info, isAudio) =
            withContext(Dispatchers.IO) {
                readFileCardInfo(context, path, contentUri) to isAudioFile(mimeType, path)
            }
        ivFileType.setImageResource(if (isAudio) R.drawable.ic_audio_file else R.drawable.ic_video_file)
        ivFileType.visibility = View.VISIBLE
        ivVideoFrame.visibility = View.GONE
        tvFileName.text = info.name
        tvFileDetails.text = formatFileCardDetails(context, info)
        if (!isAudio) {
            val screen = context.resources.displayMetrics
            val maxSizePx = maxOf(screen.widthPixels, screen.heightPixels)
            val frame = withContext(Dispatchers.IO) { readVideoFrame(path, maxSizePx) }
            if (frame != null) {
                ivVideoFrame.setImageBitmap(frame)
                ivVideoFrame.visibility = View.VISIBLE
                ivFileType.visibility = View.GONE
            }
        }
    }
}
