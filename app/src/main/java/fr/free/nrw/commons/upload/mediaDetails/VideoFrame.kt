package fr.free.nrw.commons.upload.mediaDetails

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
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
): Bitmap? {
    val retriever = MediaMetadataRetriever()
    val frame =
        runCatching {
            retriever.setDataSource(path)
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
