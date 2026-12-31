package fr.free.nrw.commons.upload.conversion

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val OPUS_BITRATE = 96_000
private const val OPUS_FALLBACK_RATE = 48_000
private const val BYTES_PER_PCM_SAMPLE = 2
private const val MICROSECONDS_PER_SECOND = 1_000_000L
private const val AUDIO_PREROLL_US = 100_000L

/**
 * Decodes the sound track of [source] to PCM and encodes it again as Opus. Call [step] until
 * [isDone]. Use [open], which gives null when the file has no sound.
 *
 * The Opus encoder is set up once the decoder says what it really gives (some AAC files give
 * twice the sample rate they declare). Sound at a rate Opus does not take is resampled to 48 kHz.
 * With [trim] only the sound in that range is encoded.
 */
internal class AudioPipeline private constructor(
    context: Context,
    source: Uri,
    private val trim: TrimRange?,
) : Closeable {
    private val extractor = MediaExtractor()
    private var decoder: MediaCodec? = null
    private var encoder: MediaCodec? = null
    private var resampler: PcmResampler? = null
    private val info = MediaCodec.BufferInfo()
    private var decodedRate = 0
    private var encoderRate = 0
    private var bytesPerFrame = 0
    private var inputDone = false
    private var decoderDone = false
    private var endSent = false

    // PCM from the decoder that does not fit in the encoder yet
    private var pending: ByteArray? = null
    private var pendingOffset = 0
    private var firstTimeUs = -1L
    private var framesQueued = 0L

    /** The time of the last sound given to the muxer. */
    var lastTimeUs = 0L
        private set

    var isDone = false
        private set

    init {
        runCatching { setUp(context, source) }.onFailure { close() }.getOrThrow()
    }

    /** Moves the sound a little further through decoder and encoder. */
    fun step(muxer: WebmMuxer) {
        val decoder = checkNotNull(decoder)
        if (!inputDone && !decoderDone) {
            inputDone = feedDecoder(extractor, decoder)
        }
        if (pending == null && !decoderDone) {
            takeDecodedSound(decoder)
        }
        // The sound ended before the trimmed part, or starts after it, or the file had none:
        // the muxer must not hold the whole video in memory while it waits for a sound track
        if (decoderDone && firstTimeUs < 0) {
            muxer.expectsAudio = false
            isDone = true
        }
        val encoder = encoder
        if (encoder == null || isDone) {
            return
        }
        if (pending != null || (decoderDone && !endSent)) {
            feedEncoder(encoder)
        }
        drainEncoder(encoder, muxer)
    }

    override fun close() {
        runCatching { decoder?.stop() }
        decoder?.release()
        runCatching { encoder?.stop() }
        encoder?.release()
        extractor.release()
    }

    private fun setUp(
        context: Context,
        source: Uri,
    ) {
        extractor.setDataSource(context, source, null)
        val track = checkNotNull(findTrack(extractor, "audio/"))
        extractor.selectTrack(track)
        trim?.let {
            val from = maxOf(0L, it.startUs - AUDIO_PREROLL_US)
            extractor.seekTo(from, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        }
        val format = extractor.getTrackFormat(track)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: throw IOException("The sound has no type")
        decoder =
            MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }
    }

    /** Sets up the Opus encoder, and a resampler when Opus cannot take the decoder's rate. */
    private fun startEncoder(decoded: MediaFormat) {
        val sampleRate = decoded.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val channels = decoded.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS)
        encoder = codec
        val capabilities = codec.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_AUDIO_OPUS).audioCapabilities
        if (channels > capabilities.maxInputChannelCount) {
            throw IOException("Opus cannot encode sound with $channels channels")
        }
        encoderRate = if (capabilities.isSampleRateSupported(sampleRate)) sampleRate else OPUS_FALLBACK_RATE
        if (encoderRate != sampleRate) {
            resampler = PcmResampler(sampleRate, encoderRate, channels)
        }
        bytesPerFrame = BYTES_PER_PCM_SAMPLE * channels
        decodedRate = sampleRate
        val format =
            MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, encoderRate, channels).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, OPUS_BITRATE)
            }
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
    }

    private fun takeDecodedSound(decoder: MediaCodec) {
        val index = decoder.dequeueOutputBuffer(info, CODEC_WAIT_US)
        if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED && encoder == null) {
            startEncoder(decoder.outputFormat)
        }
        if (index < 0) {
            return
        }
        if (info.size > 0) {
            if (encoder == null) startEncoder(decoder.outputFormat)
            val kept = slicePcm(trim, info.size, info.presentationTimeUs, decodedRate, bytesPerFrame)
            if (kept != null) {
                if (firstTimeUs < 0) firstTimeUs = kept.timeUs
                val buffer = checkNotNull(decoder.getOutputBuffer(index))
                buffer.position(info.offset + kept.fromByte)
                val bytes = ByteArray(kept.byteCount).also { buffer.get(it) }
                pending = resampler?.let { resample(it, bytes) } ?: bytes
                pendingOffset = 0
            }
        }
        val pastEnd = trim != null && info.presentationTimeUs >= trim.endUs
        decoderDone = pastEnd || info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
        decoder.releaseOutputBuffer(index, false)
    }

    private fun resample(
        resampler: PcmResampler,
        bytes: ByteArray,
    ): ByteArray {
        val samples = ShortArray(bytes.size / BYTES_PER_PCM_SAMPLE)
        ByteBuffer
            .wrap(bytes)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
            .get(samples)
        val resampled = resampler.resample(samples)
        val out = ByteBuffer.allocate(resampled.size * BYTES_PER_PCM_SAMPLE).order(ByteOrder.nativeOrder())
        out.asShortBuffer().put(resampled)
        return out.array()
    }

    private fun feedEncoder(encoder: MediaCodec) {
        val index = encoder.dequeueInputBuffer(CODEC_WAIT_US)
        if (index < 0) {
            return
        }
        // Times follow the amount of sound queued, so they never repeat or jump
        val time = maxOf(firstTimeUs, 0L) + framesQueued * MICROSECONDS_PER_SECOND / encoderRate
        val chunk = pending
        if (chunk == null) {
            encoder.queueInputBuffer(index, 0, 0, time, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            endSent = true
            return
        }
        val buffer = checkNotNull(encoder.getInputBuffer(index))
        val count = minOf(buffer.remaining(), chunk.size - pendingOffset) / bytesPerFrame * bytesPerFrame
        buffer.put(chunk, pendingOffset, count)
        encoder.queueInputBuffer(index, 0, count, time, 0)
        framesQueued += count / bytesPerFrame
        pendingOffset += count
        if (pendingOffset >= chunk.size) {
            pending = null
        }
    }

    private fun drainEncoder(
        encoder: MediaCodec,
        muxer: WebmMuxer,
    ) {
        val index = encoder.dequeueOutputBuffer(info, CODEC_WAIT_US)
        if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            muxer.setAudioFormat(encoder.outputFormat)
        } else if (index >= 0) {
            val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
            if (!isConfig && info.size > 0) {
                lastTimeUs = info.presentationTimeUs
                muxer.writeAudio(checkNotNull(encoder.getOutputBuffer(index)), info)
            }
            isDone = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            encoder.releaseOutputBuffer(index, false)
        }
    }

    companion object {
        /** Opens the [trim] part of the sound of [source], or gives null when it has no sound. */
        fun open(
            context: Context,
            source: Uri,
            trim: TrimRange?,
        ): AudioPipeline? {
            val extractor = MediaExtractor()
            val hasSound =
                try {
                    extractor.setDataSource(context, source, null)
                    findTrack(extractor, "audio/") != null
                } finally {
                    extractor.release()
                }
            return if (hasSound) AudioPipeline(context, source, trim) else null
        }
    }
}
