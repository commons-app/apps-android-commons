package fr.free.nrw.commons.upload.conversion

import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Changes interleaved 16-bit PCM sound from [fromRate] to [toRate] samples per second, by
 * drawing a straight line between neighbouring samples. Android's Opus encoder only takes 8, 12,
 * 16, 24 or 48 kHz, while many videos have sound at 44.1 kHz.
 *
 * Sound arrives in chunks; the last frame of each chunk is kept, so there is no click where two
 * chunks meet.
 */
internal class PcmResampler(
    fromRate: Int,
    toRate: Int,
    private val channels: Int,
) {
    // How far to move through the input for each output frame
    private val step = fromRate.toDouble() / toRate

    // Where the next output frame lies, counted in input frames from the start of the next chunk;
    // -1 to 0 means between the kept frame and the first frame of the chunk
    private var position = 0.0
    private var previous: ShortArray? = null

    /** Resamples the next chunk, given as interleaved frames of [channels] samples. */
    fun resample(input: ShortArray): ShortArray {
        val frames = input.size / channels
        if (frames == 0) {
            return ShortArray(0)
        }
        // One frame more than needed, in case of rounding
        val capacity = (((frames - 1 - position) / step).toInt() + 2).coerceAtLeast(0) * channels
        val output = ShortArray(capacity)
        var written = 0
        while (position < frames - 1) {
            val index = floor(position).toInt()
            val fraction = position - index
            for (channel in 0 until channels) {
                val from = sampleAt(input, index, channel)
                val to = sampleAt(input, index + 1, channel)
                output[written++] = (from + (to - from) * fraction).roundToInt().toShort()
            }
            position += step
        }
        position -= frames
        previous = input.copyOfRange((frames - 1) * channels, frames * channels)
        return output.copyOf(written)
    }

    private fun sampleAt(
        input: ShortArray,
        frame: Int,
        channel: Int,
    ): Int =
        if (frame < 0) {
            (previous ?: input)[channel].toInt()
        } else {
            input[frame * channels + channel].toInt()
        }
}
