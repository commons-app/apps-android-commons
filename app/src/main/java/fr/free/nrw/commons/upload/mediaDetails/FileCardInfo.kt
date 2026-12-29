package fr.free.nrw.commons.upload.mediaDetails

import android.content.ContentResolver
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.DateUtils
import android.text.format.Formatter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.LifecycleCoroutineScope
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.FragmentUploadMediaDetailFragmentBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

// How visible Play is when the file can't be played, as for disabled Material buttons
internal const val DISABLED_ALPHA = 0.38f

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
 * @param name the name to show, when it isn't the name of the shared file
 */
internal fun readFileCardInfo(
    context: Context,
    path: String,
    contentUri: Uri?,
    name: String? = null,
): FileCardInfo {
    val retriever = MediaMetadataRetriever()
    val durationMs =
        runCatching {
            retriever.setDataSource(path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
        }.getOrNull()?.toLongOrNull()
    runCatching { retriever.release() }
    val file = File(path)
    return FileCardInfo(name ?: displayName(context, contentUri) ?: file.name, durationMs, file.length())
}

internal fun displayName(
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
 * stays blank for audio and video. A frame from the video, or the waveform of a sound, replaces
 * the icon when Android can read one. [onPlay] is called when the user taps Play, with true
 * for a sound. Play is greyed out until [canPlayFile] finds that the phone can play the file.
 * [name] replaces the name of the shared file, for example for a video converted to WebM.
 */
@Suppress("LongParameterList")
internal fun FragmentUploadMediaDetailFragmentBinding.showFileCard(
    path: String,
    contentUri: Uri?,
    mimeType: String,
    scope: LifecycleCoroutineScope,
    name: String? = null,
    onPlay: (isAudio: Boolean) -> Unit,
) {
    backgroundImage.visibility = View.GONE
    llFileCard.visibility = View.VISIBLE
    val context = root.context.applicationContext
    scope.launch {
        val (info, isAudio) =
            withContext(Dispatchers.IO) {
                readFileCardInfo(context, path, contentUri, name) to isAudioFile(mimeType, path)
            }
        ivFileType.setImageResource(if (isAudio) R.drawable.ic_audio_file else R.drawable.ic_video_file)
        ivFileType.visibility = View.VISIBLE
        ivVideoFrame.visibility = View.GONE
        tvFileName.text = info.name
        tvFileDetails.text = formatFileCardDetails(context, info)
        btnPlayFile.setOnClickListener { onPlay(isAudio) }
        // Grey until the check below finds the file can play, so Play never turns grey after
        // looking ready
        btnPlayFile.isEnabled = false
        btnPlayFile.alpha = DISABLED_ALPHA
        btnPlayFile.visibility = View.VISIBLE
        tvCannotPreview.visibility = View.GONE
        // Checked while the waveform or frame is read
        scope.launch {
            if (canPlayFile(context, path)) {
                btnPlayFile.isEnabled = true
                btnPlayFile.alpha = 1f
            } else {
                showCannotPreview()
            }
        }
        if (isAudio) {
            // The player can't play MIDI, so a waveform would make it look playable
            if (!isMidiFile(mimeType, path)) {
                // Keeps the icon's space empty until Android has opened the sound, so the
                // icon never shows just before the waveform replaces it
                ivFileType.visibility = View.INVISIBLE
                showWaveform(path)
            }
        } else {
            val screen = context.resources.displayMetrics
            val maxSizePx = maxOf(screen.widthPixels, screen.heightPixels)
            val frame = withContext(Dispatchers.IO) { readVideoFrame(path, maxSizePx) }
            if (frame != null) {
                ivVideoFrame.setImageBitmap(frame)
                ivVideoFrame.visibility = View.VISIBLE
                ivFileType.visibility = View.GONE
                fillFilePreviewSpace(true)
            }
        }
    }
}

/**
 * Greys out Play, so the layout stays the same as for files that play, and says under the file
 * details that the file can still be uploaded.
 */
internal fun FragmentUploadMediaDetailFragmentBinding.showCannotPreview() {
    btnPlayFile.isEnabled = false
    btnPlayFile.alpha = DISABLED_ALPHA
    btnPlayFile.visibility = View.VISIBLE
    tvCannotPreview.visibility = View.VISIBLE
}

/**
 * Shows the waveform of a sound in place of the icon, when Android can read the sound. The strip
 * shows as soon as Android can decode the sound, and the bars fill in as they are read.
 */
private suspend fun FragmentUploadMediaDetailFragmentBinding.showWaveform(path: String) =
    coroutineScope {
        val main = this
        val bars =
            withContext(Dispatchers.Default) {
                readWaveform(path) { bars, readCount ->
                    main.launch {
                        ivAudioWaveform.showPartialBars(bars, readCount)
                        flAudioWaveform.visibility = View.VISIBLE
                        ivFileType.visibility = View.GONE
                    }
                }
            }
        // Waits for the bars already sent, so they can't come after the full waveform
        main.coroutineContext.job.children
            .forEach { it.join() }
        if (bars != null) {
            ivAudioWaveform.bars = bars
        } else {
            // Android can't read the sound (or, rarely, failed part way), so the icon shows
            flAudioWaveform.visibility = View.GONE
            ivFileType.visibility = View.VISIBLE
        }
    }

/**
 * Lets the frame or player take all the space above the file name, with the play button in the
 * middle of the frame. Otherwise shrinks the preview to the icon, with the play button under it,
 * so the icon stays next to the file name.
 */
internal fun FragmentUploadMediaDetailFragmentBinding.fillFilePreviewSpace(fill: Boolean) {
    flFilePreview.updateLayoutParams<LinearLayout.LayoutParams> {
        height = if (fill) 0 else ViewGroup.LayoutParams.WRAP_CONTENT
        weight = if (fill) 1f else 0f
    }
    btnPlayFile.updateLayoutParams<FrameLayout.LayoutParams> {
        gravity = if (fill) Gravity.CENTER else Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
    }
}
