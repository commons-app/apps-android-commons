package fr.free.nrw.commons.upload.conversion

private const val PERCENT = 100

/**
 * How much of a video is converted, in percent. The picture and the sound are converted at
 * different speeds (the sound can fall far behind), so this follows whichever is behind. It stays
 * below 100, which only the finished file reaches.
 *
 * @param durationUs how long the video is
 * @param pictureUs how far the picture is converted, or [durationUs] once it is done
 * @param soundUs how far the sound is converted, [durationUs] once it is done, or null when the
 * video has no sound
 * @return the percentage, or null when the length of the video is unknown
 */
internal fun convertedPercent(
    durationUs: Long,
    pictureUs: Long,
    soundUs: Long?,
): Int? {
    if (durationUs <= 0) {
        return null
    }
    val convertedUs = if (soundUs == null) pictureUs else minOf(pictureUs, soundUs)
    return (convertedUs * PERCENT / durationUs).toInt().coerceIn(0, PERCENT - 1)
}
