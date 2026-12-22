package fr.free.nrw.commons.upload.mediaDetails

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.view.View
import androidx.lifecycle.LifecycleCoroutineScope
import fr.free.nrw.commons.R
import fr.free.nrw.commons.databinding.FragmentUploadMediaDetailFragmentBinding
import fr.free.nrw.commons.upload.conversion.ConversionState
import fr.free.nrw.commons.upload.conversion.ConversionWorker
import fr.free.nrw.commons.upload.conversion.VideoConversions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private const val PERCENT = 100

/** What the user can do from the conversion part of the file card. */
internal class ConversionActions(
    /** The user tapped Cancel while the video converts. */
    val onCancel: () -> Unit,
    /** The user tapped Remove after the video could not be converted. */
    val onRemove: () -> Unit,
    /** The WebM is ready, so the card can show it like any other video. */
    val onConverted: () -> Unit,
)

/**
 * Shows a phone video that is being converted to WebM: its frame, name, length and size, and
 * under them the progress, Cancel, and a note saying that the details can be filled in meanwhile.
 * Once converted, [ConversionActions.onConverted] shows the WebM instead.
 *
 * @param path where the WebM is written
 * @param videoUri the phone video that was shared
 */
internal fun FragmentUploadMediaDetailFragmentBinding.followConversion(
    path: String,
    videoUri: Uri,
    scope: LifecycleCoroutineScope,
    actions: ConversionActions,
) {
    backgroundImage.visibility = View.GONE
    llFileCard.visibility = View.VISIBLE
    llConversion.visibility = View.VISIBLE
    btnPlayFile.visibility = View.GONE
    tvCannotPreview.visibility = View.GONE
    val context = root.context.applicationContext
    scope.launch {
        val info = withContext(Dispatchers.IO) { readSharedVideoInfo(context, videoUri) }
        if (llConversion.tag == null) {
            showSharedVideo(context, videoUri, info)
        }
    }
    scope.launch {
        VideoConversions.state(context, File(path)).collect { state ->
            showConversionState(state, actions)
            if (state == ConversionState.Done) {
                // Remembered, so the shared video is not shown again over the WebM
                llConversion.tag = state
                actions.onConverted()
            }
        }
    }
}

private suspend fun FragmentUploadMediaDetailFragmentBinding.showSharedVideo(
    context: Context,
    videoUri: Uri,
    info: FileCardInfo,
) {
    ivFileType.setImageResource(R.drawable.ic_video_file)
    ivFileType.visibility = View.VISIBLE
    tvFileName.text = info.name
    tvFileDetails.text = formatFileCardDetails(context, info)
    val screen = context.resources.displayMetrics
    val maxSizePx = maxOf(screen.widthPixels, screen.heightPixels)
    val frame = withContext(Dispatchers.IO) { readVideoFrame(context, videoUri, maxSizePx) }
    if (frame != null && llConversion.tag == null) {
        ivVideoFrame.setImageBitmap(frame)
        ivVideoFrame.visibility = View.VISIBLE
        ivFileType.visibility = View.GONE
        fillFilePreviewSpace(true)
    }
}

/** Shows the progress, or what went wrong, under the file details. */
internal fun FragmentUploadMediaDetailFragmentBinding.showConversionState(
    state: ConversionState,
    actions: ConversionActions,
) {
    val context = root.context
    when (state) {
        is ConversionState.Converting -> {
            val percent = (state.fraction * PERCENT).roundToInt().coerceIn(0, PERCENT)
            tvConversionStatus.text = context.getString(R.string.upload_conversion_progress, percent)
            pbConversion.visibility = View.VISIBLE
            pbConversion.progress = percent
            btnConversionCancel.visibility = View.VISIBLE
            btnConversionCancel.setText(R.string.cancel)
            btnConversionCancel.setOnClickListener { actions.onCancel() }
            tvConversionNote.setText(R.string.upload_conversion_note)
        }
        ConversionState.Done -> {
            tvConversionStatus.setText(R.string.upload_conversion_done)
            pbConversion.visibility = View.VISIBLE
            pbConversion.progress = PERCENT
            btnConversionCancel.visibility = View.GONE
            tvConversionNote.setText(R.string.upload_conversion_ready)
        }
        is ConversionState.Failed, ConversionState.Cancelled -> {
            tvConversionStatus.setText(R.string.upload_conversion_failed)
            pbConversion.visibility = View.GONE
            btnConversionCancel.visibility = View.VISIBLE
            btnConversionCancel.setText(R.string.upload_conversion_remove)
            btnConversionCancel.setOnClickListener { actions.onRemove() }
            val noSpace = (state as? ConversionState.Failed)?.error == ConversionWorker.ERROR_NO_SPACE
            tvConversionNote.setText(
                if (noSpace) R.string.upload_conversion_failed_no_space else R.string.upload_conversion_failed_desc,
            )
        }
    }
}

/** Reads the name, length and size of the video that was shared, before it is converted. */
internal fun readSharedVideoInfo(
    context: Context,
    videoUri: Uri,
): FileCardInfo {
    val retriever = MediaMetadataRetriever()
    val durationMs =
        runCatching {
            retriever.setDataSource(context, videoUri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
        }.getOrNull()?.toLongOrNull()
    runCatching { retriever.release() }
    val size =
        runCatching {
            context.contentResolver
                .query(videoUri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else 0L }
        }.getOrNull() ?: 0L
    val name = displayName(context, videoUri) ?: videoUri.lastPathSegment.orEmpty()
    return FileCardInfo(name, durationMs, size)
}

/** The name of the shared video with the WebM extension, as it is uploaded. */
internal fun convertedName(
    context: Context,
    videoUri: Uri,
): String? = displayName(context, videoUri)?.let { "${it.substringBeforeLast('.')}.webm" }
