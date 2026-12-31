package fr.free.nrw.commons.upload.conversion

import android.media.MediaCodec
import android.media.MediaFormat
import java.nio.ByteBuffer

/**
 * Takes every piece of output [encoder] has ready, not only the first one.
 *
 * An encoder only has a few output buffers. Once they are all full it stops taking frames, and
 * drawing the next frame onto its input surface then waits for room that never comes, because the
 * same thread would have to empty the encoder first. Emptying it completely each time avoids that.
 *
 * @param onFormat called when the encoder says what it outputs, before its first piece
 * @param onSample called with each encoded piece, except the codec setup ones
 * @return true once the encoder has given its last piece
 */
internal fun drainEncoderOutput(
    encoder: MediaCodec,
    info: MediaCodec.BufferInfo,
    onFormat: (MediaFormat) -> Unit,
    onSample: (ByteBuffer, MediaCodec.BufferInfo) -> Unit,
): Boolean {
    // Wait a little for the first piece only, then take what is already there
    var waitUs = CODEC_WAIT_US
    while (true) {
        val index = encoder.dequeueOutputBuffer(info, waitUs)
        waitUs = 0
        when {
            index == MediaCodec.INFO_TRY_AGAIN_LATER -> return false
            index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> onFormat(encoder.outputFormat)
            index >= 0 -> {
                val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                if (!isConfig && info.size > 0) {
                    onSample(checkNotNull(encoder.getOutputBuffer(index)), info)
                }
                val last = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                encoder.releaseOutputBuffer(index, false)
                if (last) {
                    return true
                }
            }
            // Other values, such as the old "output buffers changed", need nothing: keep going
        }
    }
}
