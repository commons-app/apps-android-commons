package fr.free.nrw.commons.upload.conversion

import java.io.IOException

/** The shortest part of a video that can be cut out. */
internal const val MIN_TRIM_US = 1_000_000L

private const val MICROS_PER_SECOND = 1_000_000L

/**
 * The part of a video to keep, from [startUs] up to but not including [endUs], both on the
 * timeline of the original video.
 */
data class TrimRange(
    val startUs: Long,
    val endUs: Long,
) {
    /** How long the kept part is. */
    val durationUs: Long get() = endUs - startUs

    /** Whether the kept part is long enough to make a video of. */
    val isLongEnough: Boolean get() = durationUs >= MIN_TRIM_US

    /** Whether the moment [timeUs] of the original video is kept. */
    operator fun contains(timeUs: Long): Boolean = timeUs >= startUs && timeUs < endUs

    /**
     * This range fitted into a video that is [videoUs] long (0 when unknown), or null when what
     * is left is too short.
     */
    fun within(videoUs: Long): TrimRange? {
        val from = startUs.coerceAtLeast(0L)
        val to = if (videoUs > 0) minOf(endUs, videoUs) else endUs
        return TrimRange(from, to).takeIf { it.isLongEnough }
    }
}

/**
 * [TrimRange.within], for a conversion, which cannot go on without enough video.
 *
 * @throws IOException when what is left is too short
 */
internal fun TrimRange.fittedInto(videoUs: Long): TrimRange =
    within(videoUs) ?: throw IOException("The trimmed video would be too short")

/**
 * The time in the converted video of the moment [sourceUs] of the original. Picture and sound
 * move back by the same amount, so any offset between them stays.
 */
internal fun TrimRange?.outputTimeUs(sourceUs: Long): Long =
    if (this == null) sourceUs else (sourceUs - startUs).coerceAtLeast(0L)

/** The part of a chunk of PCM sound to keep, and the time it has in the converted video. */
internal data class PcmSlice(
    val fromByte: Int,
    val byteCount: Int,
    val timeUs: Long,
)

/**
 * Cuts a chunk of 16-bit PCM sound, starting at [chunkTimeUs] in the original video, to [trim].
 * It only cuts between frames of [bytesPerFrame] bytes (2 per channel), so channels never swap.
 *
 * @return the part to keep, or null when the whole chunk lies outside [trim]
 */
internal fun slicePcm(
    trim: TrimRange?,
    byteCount: Int,
    chunkTimeUs: Long,
    sampleRate: Int,
    bytesPerFrame: Int,
): PcmSlice? {
    if (trim == null) {
        return PcmSlice(0, byteCount, chunkTimeUs)
    }
    val frames = byteCount / bytesPerFrame

    // The first frame of the chunk at or after timeUs
    fun frameAt(timeUs: Long): Int =
        (((timeUs - chunkTimeUs) * sampleRate + MICROS_PER_SECOND - 1) / MICROS_PER_SECOND)
            .coerceIn(0L, frames.toLong())
            .toInt()

    val first = frameAt(trim.startUs)
    val kept = frameAt(trim.endUs) - first
    val timeUs = chunkTimeUs + first * MICROS_PER_SECOND / sampleRate
    return PcmSlice(first * bytesPerFrame, kept * bytesPerFrame, trim.outputTimeUs(timeUs))
        .takeIf { kept > 0 }
}
