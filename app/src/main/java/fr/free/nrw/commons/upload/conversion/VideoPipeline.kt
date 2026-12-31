package fr.free.nrw.commons.upload.conversion

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.Closeable
import java.io.IOException

internal const val CODEC_WAIT_US = 1_000L
private const val DEFAULT_FRAME_RATE = 30
private const val KEY_FRAME_INTERVAL_SECONDS = 1

/**
 * Decodes the video track of [source] and encodes it again as VP8, through a [FrameRenderer] that
 * draws each frame upright. Call [step] until [isDone]. With [requestedTrim] only the frames in
 * that range are encoded, with their times counted from its start.
 */
internal class VideoPipeline(
    context: Context,
    source: Uri,
    requestedTrim: TrimRange?,
) : Closeable {
    private val extractor = MediaExtractor()
    private var decoder: MediaCodec? = null
    private var encoder: MediaCodec? = null
    private var renderer: FrameRenderer? = null
    private val info = MediaCodec.BufferInfo()
    private val encoderInfo = MediaCodec.BufferInfo()
    private var inputDone = false
    private var decoderDone = false

    private var drawnFrames = 0

    /** The requested trim fitted into this video, or null to keep all of it. */
    var trim: TrimRange? = null
        private set

    /** How many frames were decoded but left out because of [trim]. */
    var skippedFrames = 0
        private set

    /** The length of the converted video, or 0 when the file does not say. */
    var durationUs = 0L
        private set

    /** The size the video is encoded at. */
    lateinit var size: VideoSize
        private set

    /** The time of the last frame given to the muxer. */
    var lastTimeUs = 0L
        private set

    var isDone = false
        private set

    init {
        runCatching { setUp(context, source, requestedTrim) }.onFailure { close() }.getOrThrow()
    }

    /** Moves the video a little further through decoder, renderer and encoder. */
    fun step(muxer: WebmMuxer) {
        val decoder = checkNotNull(decoder)
        if (!inputDone && !decoderDone) {
            inputDone = feedDecoder(extractor, decoder)
        }
        if (!decoderDone) {
            drainDecoder(decoder, muxer)
        }
        drainEncoder(checkNotNull(encoder), muxer)
    }

    /**
     * Stops the encoder from another thread, so that drawing a frame which waits for it forever
     * fails instead.
     */
    fun abort() {
        runCatching { encoder?.stop() }
    }

    override fun close() {
        runCatching { decoder?.stop() }
        decoder?.release()
        runCatching { encoder?.stop() }
        encoder?.release()
        renderer?.close()
        extractor.release()
    }

    private fun setUp(
        context: Context,
        source: Uri,
        requestedTrim: TrimRange?,
    ) {
        extractor.setDataSource(context, source, null)
        val track = findTrack(extractor, "video/") ?: throw IOException("The file has no video")
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        val sourceUs = format.longOr(MediaFormat.KEY_DURATION, 0L)
        trim = requestedTrim?.fittedInto(sourceUs)
        durationUs = trim?.durationUs ?: sourceUs
        // Decoding has to start at a key frame; the frames before the start are dropped later
        trim?.let { extractor.seekTo(it.startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC) }
        val wanted =
            outputSize(
                format.getInteger(MediaFormat.KEY_WIDTH),
                format.getInteger(MediaFormat.KEY_HEIGHT),
                format.intOr(MediaFormat.KEY_ROTATION, 0),
            )
        val frameRate = format.intOr(MediaFormat.KEY_FRAME_RATE, DEFAULT_FRAME_RATE)
        val encoder = configureEncoder(wanted, frameRate).also { encoder = it }
        val renderer = FrameRenderer(encoder.createInputSurface(), size).also { renderer = it }
        encoder.start()
        val mime = format.getString(MediaFormat.KEY_MIME) ?: throw IOException("The video has no type")
        decoder =
            MediaCodec.createDecoderByType(mime).apply {
                configure(format, renderer.decoderSurface, null, 0)
                start()
            }
    }

    /**
     * Sets up the VP8 encoder at [wanted], or at a smaller size with the same shape when this
     * phone's encoder refuses it.
     */
    private fun configureEncoder(
        wanted: VideoSize,
        frameRate: Int,
    ): MediaCodec {
        for (candidate in listOf(wanted) + smallerSizes(wanted)) {
            val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_VP8)
            val format = vp8Format(codec, candidate, frameRate)
            val configured =
                runCatching {
                    codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                }.isSuccess
            if (configured) {
                size = candidate
                return codec
            }
            codec.release()
        }
        throw IOException("This phone cannot encode WebM video of ${wanted.width}x${wanted.height}")
    }

    private fun vp8Format(
        codec: MediaCodec,
        size: VideoSize,
        frameRate: Int,
    ) = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_VP8, size.width, size.height).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        setInteger(MediaFormat.KEY_BIT_RATE, videoBitrate(size))
        setInteger(MediaFormat.KEY_FRAME_RATE, frameRate)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, KEY_FRAME_INTERVAL_SECONDS)
        // Android's software VP8 encoder only uses its fastest setting at a constant bitrate
        val cbr = MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR
        val capabilities = codec.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_VP8)
        if (capabilities.encoderCapabilities.isBitrateModeSupported(cbr)) {
            setInteger(MediaFormat.KEY_BITRATE_MODE, cbr)
        }
    }

    private fun drainDecoder(
        decoder: MediaCodec,
        muxer: WebmMuxer,
    ) {
        val index = decoder.dequeueOutputBuffer(info, CODEC_WAIT_US)
        if (index < 0) {
            return
        }
        val hasFrame = info.size > 0
        val time = info.presentationTimeUs
        val range = trim
        // Frames come out of the decoder in display order, so the first one past the end means
        // every earlier one has already come out, B-frames included
        val pastEnd = hasFrame && range != null && time >= range.endUs
        val keep = hasFrame && (range == null || time in range)
        val last = pastEnd || info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
        decoder.releaseOutputBuffer(index, keep)
        if (keep) {
            // Make room in the encoder first, or drawing the frame could wait forever
            drainEncoder(checkNotNull(encoder), muxer)
            checkNotNull(renderer).drawFrame(range.outputTimeUs(time))
            drawnFrames++
        } else if (hasFrame) {
            skippedFrames++
        }
        if (last) {
            if (range != null && drawnFrames == 0) {
                throw IOException("The trimmed part has no video frames")
            }
            checkNotNull(encoder).signalEndOfInputStream()
            decoderDone = true
        }
    }

    private fun drainEncoder(
        encoder: MediaCodec,
        muxer: WebmMuxer,
    ) {
        if (isDone) {
            return
        }
        isDone =
            drainEncoderOutput(encoder, encoderInfo, muxer::setVideoFormat) { buffer, sample ->
                lastTimeUs = sample.presentationTimeUs
                muxer.writeVideo(buffer, sample)
            }
    }
}

/** The first track whose type starts with [prefix], such as "video/", or null. */
internal fun findTrack(
    extractor: MediaExtractor,
    prefix: String,
): Int? =
    (0 until extractor.trackCount).firstOrNull {
        extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith(prefix) == true
    }

/**
 * Gives the next sample of the extractor to the decoder, if it has room.
 *
 * @return true once the end of the track has been signalled
 */
internal fun feedDecoder(
    extractor: MediaExtractor,
    decoder: MediaCodec,
): Boolean {
    val index = decoder.dequeueInputBuffer(CODEC_WAIT_US)
    var ended = false
    if (index >= 0) {
        val size = extractor.readSampleData(checkNotNull(decoder.getInputBuffer(index)), 0)
        ended = size < 0
        if (ended) {
            decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        } else {
            decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
            extractor.advance()
        }
    }
    return ended
}

internal fun MediaFormat.intOr(
    key: String,
    default: Int,
): Int = if (containsKey(key)) getInteger(key) else default

internal fun MediaFormat.longOr(
    key: String,
    default: Long,
): Long = if (containsKey(key)) getLong(key) else default
