package fr.free.nrw.commons.upload.conversion

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri

// Room left for the Opus sound, above its 96 kbps, in bits per second
private const val SOUND_BITRATE = 128_000L
private const val BITS_PER_BYTE = 8L
private const val MILLIS_PER_SECOND = 1000L

// Encoders do not hit their bitrate exactly, so ask for 20% more, plus 50 MB left for the phone
private const val SPACE_PERCENT = 120L
private const val SPARE_BYTES = 50L * 1024 * 1024

/**
 * How big the WebM of a video of [durationMs] will be, converted to [size].
 */
internal fun estimatedWebmBytes(
    durationMs: Long,
    size: VideoSize,
): Long = (videoBitrate(size) + SOUND_BITRATE) * durationMs / MILLIS_PER_SECOND / BITS_PER_BYTE

/**
 * How big the WebM of [source] will be, or null when its length or size cannot be read.
 */
internal fun estimatedWebmBytes(
    context: Context,
    source: Uri,
): Long? =
    runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, source)
            val duration = retriever.number(MediaMetadataRetriever.METADATA_KEY_DURATION)
            val width = retriever.number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val height = retriever.number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            val rotation = retriever.number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) ?: 0L
            if (duration == null || width == null || height == null) {
                null
            } else {
                estimatedWebmBytes(duration, outputSize(width.toInt(), height.toInt(), rotation.toInt()))
            }
        } finally {
            retriever.release()
        }
    }.getOrNull()

/**
 * Whether [freeBytes] are enough for a file of [neededBytes], with some to spare. When the size
 * is not known, the conversion is tried anyway.
 */
internal fun hasRoomFor(
    neededBytes: Long?,
    freeBytes: Long,
): Boolean = neededBytes == null || freeBytes >= neededBytes * SPACE_PERCENT / 100 + SPARE_BYTES

private fun MediaMetadataRetriever.number(key: Int): Long? = extractMetadata(key)?.toLongOrNull()
