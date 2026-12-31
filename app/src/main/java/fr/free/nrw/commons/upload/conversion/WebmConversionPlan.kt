package fr.free.nrw.commons.upload.conversion

import kotlin.math.roundToInt

// Android's software VP8 encoder accepts at most 2048 pixels on each side
internal const val MAX_VP8_SIDE = 2048

// The bitrate that kept a 1080p phone video looking like the original in tests
private const val FULL_HD_BITRATE = 6_000_000L
private const val FULL_HD_PIXELS = 1920L * 1080L
private const val MIN_VIDEO_BITRATE = 1_000_000L
private const val MAX_VIDEO_BITRATE = 8_000_000L

// Long sides to try, from large to small, when the encoder refuses the original size
private const val LONG_SIDE_1080P = 1920
private const val LONG_SIDE_720P = 1280
private const val LONG_SIDE_480P = 854
private const val LONG_SIDE_360P = 640
private val FALLBACK_LONG_SIDES = listOf(LONG_SIDE_1080P, LONG_SIDE_720P, LONG_SIDE_480P, LONG_SIDE_360P)
private const val HALF_TURN_DEGREES = 180

/** The width and height of a video, in pixels. */
internal data class VideoSize(
    val width: Int,
    val height: Int,
)

/**
 * The size of the converted video: upright, and as large as the original. It is only shrunk to
 * fit [maxSide], since Commons makes smaller copies itself. Both sides are even, as encoders need.
 *
 * @param rotation the rotation flag of the original, in degrees; phones often record sideways
 */
internal fun outputSize(
    width: Int,
    height: Int,
    rotation: Int,
    maxSide: Int = MAX_VP8_SIDE,
): VideoSize {
    val sideways = rotation % HALF_TURN_DEGREES != 0
    val upright = if (sideways) VideoSize(height, width) else VideoSize(width, height)
    return fitLongSide(upright, maxSide)
}

/**
 * Smaller sizes with the same shape, to try when the encoder of a phone refuses [size].
 */
internal fun smallerSizes(size: VideoSize): List<VideoSize> {
    val longSide = maxOf(size.width, size.height)
    return FALLBACK_LONG_SIDES.filter { it < longSide }.map { fitLongSide(size, it) }
}

/**
 * The video bitrate for [size]: 6 Mbps at 1080p, more or less in proportion to the number of
 * pixels, within 1 to 8 Mbps.
 */
internal fun videoBitrate(size: VideoSize): Int =
    (FULL_HD_BITRATE * size.width * size.height / FULL_HD_PIXELS)
        .coerceIn(MIN_VIDEO_BITRATE, MAX_VIDEO_BITRATE)
        .toInt()

private fun fitLongSide(
    size: VideoSize,
    maxLongSide: Int,
): VideoSize {
    val scale = minOf(1.0, maxLongSide.toDouble() / maxOf(size.width, size.height))
    return VideoSize(even(size.width * scale), even(size.height * scale))
}

private fun even(side: Double): Int = maxOf(2, side.roundToInt() / 2 * 2)
