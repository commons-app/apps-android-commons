package fr.free.nrw.commons.upload.mediaDetails

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import kotlin.math.roundToInt

// A negative time lets Android pick a frame that represents the video
private const val ANY_FRAME = -1L

/**
 * Reads a frame from a video to show as its preview, no larger than [maxSizePx] on its longest
 * side. Returns null when Android cannot read a frame, for example from .ogv and .mpg files.
 *
 * @param path The app copy of the file
 */
internal fun readVideoFrame(
    path: String,
    maxSizePx: Int,
): Bitmap? = readVideoFrame(maxSizePx) { it.setDataSource(path) }

/** Reads a frame from a video that was shared, such as a phone video that is being converted. */
internal fun readVideoFrame(
    context: Context,
    uri: Uri,
    maxSizePx: Int,
): Bitmap? = readVideoFrame(maxSizePx) { it.setDataSource(context, uri) }

private fun readVideoFrame(
    maxSizePx: Int,
    open: (MediaMetadataRetriever) -> Unit,
): Bitmap? {
    val retriever = MediaMetadataRetriever()
    val frame =
        runCatching {
            open(retriever)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    ANY_FRAME,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    maxSizePx,
                    maxSizePx,
                )
            } else {
                retriever.frameAtTime?.let { scaleDown(it, maxSizePx) }
            }
        }.getOrNull()
    runCatching { retriever.release() }
    return frame
}

/** Makes [bitmap] fit in [maxSizePx] on its longest side, keeping its shape. */
internal fun scaleDown(
    bitmap: Bitmap,
    maxSizePx: Int,
): Bitmap {
    val longestSide = maxOf(bitmap.width, bitmap.height)
    if (longestSide <= maxSizePx) {
        return bitmap
    }
    val scale = maxSizePx.toFloat() / longestSide
    return Bitmap.createScaledBitmap(
        bitmap,
        (bitmap.width * scale).roundToInt().coerceAtLeast(1),
        (bitmap.height * scale).roundToInt().coerceAtLeast(1),
        true,
    )
}
