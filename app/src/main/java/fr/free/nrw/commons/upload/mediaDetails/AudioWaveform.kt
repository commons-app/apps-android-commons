package fr.free.nrw.commons.upload.mediaDetails

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import timber.log.Timber
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** How many bars the waveform has */
internal const val WAVEFORM_BARS = 44

// For long files, only this much sound is read for each bar, so a long recording stays quick
private const val MAX_SOUND_PER_BAR_US = 200_000L

// How long to wait for the decoder each time
private const val DECODER_WAIT_US = 10_000L

// Used when the decoder does not say its sample rate
private const val DEFAULT_SAMPLE_RATE = 44_100

private const val MICROS_PER_SECOND = 1_000_000L

// Most pieces of the file given to the decoder before taking out what it has decoded
private const val MAX_INPUTS_AT_ONCE = 8

// Stops if the decoder gives nothing back for this many tries in a row
private const val MAX_EMPTY_TRIES = 300

// Quiet files are made bigger to show their shape, but not past this, so silence stays flat
private const val MIN_LOUDEST = 0.1f

/**
 * Reads how loud each part of a sound file is, as [barCount] values from 0 (silent) to 1
 * (loudest part). Returns null when Android cannot read the sound.
 *
 * @param path The app copy of the file
 * @param onProgress Called on the reading thread with the bars so far and how many are read: first
 *   with none as soon as Android can decode the sound, then each time another bar is read
 */
internal fun readWaveform(
    path: String,
    barCount: Int = WAVEFORM_BARS,
    onProgress: (bars: FloatArray, readCount: Int) -> Unit = { _, _ -> },
): FloatArray? {
    val extractor = MediaExtractor()
    var decoder: MediaCodec? = null
    val peaks =
        try {
            extractor.setDataSource(path)
            val format = selectSoundTrack(extractor)
            val durationUs = format?.durationUs() ?: 0L
            if (format == null || durationUs <= 0) {
                null
            } else {
                decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
                decoder.configure(format, null, null, 0)
                decoder.start()
                onProgress(FloatArray(barCount), 0)
                PeakReader(extractor, decoder, durationUs, format.soundLayout(), barCount, onProgress).read()
            }
        } catch (e: IOException) {
            Timber.w(e, "Could not read the sound")
            null
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "No decoder for this sound")
            null
        } catch (e: IllegalStateException) {
            Timber.w(e, "The decoder stopped")
            null
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    return peaks?.let(::scaleToLoudest)
}

/** Picks the first sound track of the file. Returns its format, or null if it has no sound. */
private fun selectSoundTrack(extractor: MediaExtractor): MediaFormat? {
    val track =
        (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: return null
    extractor.selectTrack(track)
    return extractor.getTrackFormat(track)
}

private fun MediaFormat.durationUs(): Long =
    if (containsKey(MediaFormat.KEY_DURATION)) getLong(MediaFormat.KEY_DURATION) else 0L

/**
 * Decodes the sound and keeps the loudest sample of each bar. For long files it jumps ahead to
 * the next bar after [MAX_SOUND_PER_BAR_US] of sound.
 */
private class PeakReader(
    private val extractor: MediaExtractor,
    private val decoder: MediaCodec,
    durationUs: Long,
    private var layout: SoundLayout,
    private val barCount: Int,
    private val onProgress: (bars: FloatArray, readCount: Int) -> Unit,
) {
    private val peaks = FloatArray(barCount)
    private var readCount = 0
    private val barUs = durationUs / barCount
    private val soundPerBarUs = minOf(barUs, MAX_SOUND_PER_BAR_US)
    private val info = MediaCodec.BufferInfo()
    private var inputDone = false
    private var finished = false
    private var lastJumpBar = 0

    fun read(): FloatArray {
        var emptyTries = 0
        while (!finished && emptyTries < MAX_EMPTY_TRIES) {
            queueInputs()
            val index = decoder.dequeueOutputBuffer(info, DECODER_WAIT_US)
            when {
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> layout = decoder.outputFormat.soundLayout()
                index < 0 -> emptyTries++
                else -> {
                    emptyTries = 0
                    takeOutput(index)
                }
            }
        }
        return peaks
    }

    /**
     * Gives the decoder a few pieces of the file if it has room, without waiting for room. This
     * keeps it busy, so it doesn't sit idle after each jump. Some decoders take pieces as fast as
     * they come, so there's a limit, or the whole file would go in before any sound comes out.
     */
    private fun queueInputs() {
        var given = 0
        var index = if (inputDone) -1 else decoder.dequeueInputBuffer(0)
        while (index >= 0) {
            inputDone = queueInput(index)
            given++
            index = if (inputDone || given >= MAX_INPUTS_AT_ONCE) -1 else decoder.dequeueInputBuffer(0)
        }
    }

    /** Puts the next piece of the file in the decoder's input [index]. Returns true at the end of the file. */
    private fun queueInput(index: Int): Boolean {
        val buffer = decoder.getInputBuffer(index) ?: return false
        val size = extractor.readSampleData(buffer, 0)
        val atEnd = size < 0
        if (atEnd) {
            decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        } else {
            decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
            extractor.advance()
        }
        return atEnd
    }

    private fun takeOutput(index: Int) {
        val bar = barAt(info.presentationTimeUs, barUs, barCount)
        if (info.size > 0) {
            decoder.getOutputBuffer(index)?.let { buffer ->
                buffer.position(info.offset)
                buffer.limit(info.offset + info.size)
                addPeaks(peaks, buffer, info.presentationTimeUs, barUs, layout)
            }
        }
        decoder.releaseOutputBuffer(index, false)
        // Sound comes in order, so the bars before this one are complete
        if (bar > readCount) {
            readCount = bar
            onProgress(scaleToLoudest(peaks), readCount)
        }
        val readEnough = soundPerBarUs < barUs && info.presentationTimeUs >= bar * barUs + soundPerBarUs
        val nextBar = bar + 1
        when {
            info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 -> finished = true
            readEnough && nextBar >= barCount -> finished = true
            // Jumps only forward, so a jump that lands a little early can't repeat forever
            readEnough && nextBar > lastJumpBar -> jumpTo(nextBar)
        }
    }

    private fun jumpTo(bar: Int) {
        lastJumpBar = bar
        extractor.seekTo(bar * barUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        decoder.flush()
        inputDone = false
    }
}

/** How the decoded sound is laid out, to know the time of each sample */
internal class SoundLayout(
    val isFloat: Boolean,
    val channels: Int,
    val sampleRate: Int,
) {
    val frameBytes = (if (isFloat) Float.SIZE_BYTES else Short.SIZE_BYTES) * channels
}

private fun MediaFormat.soundLayout(): SoundLayout {
    val encoding = integerOr(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
    return SoundLayout(
        isFloat = encoding == AudioFormat.ENCODING_PCM_FLOAT,
        channels = integerOr(MediaFormat.KEY_CHANNEL_COUNT, 1),
        sampleRate = integerOr(MediaFormat.KEY_SAMPLE_RATE, DEFAULT_SAMPLE_RATE),
    )
}

private fun MediaFormat.integerOr(
    key: String,
    default: Int,
): Int = if (containsKey(key)) getInteger(key) else default

/**
 * Adds the loudness of a decoded piece of sound, starting at [startUs], to [peaks]. A piece can
 * be longer than a bar, so it is split by the time of its samples. Otherwise the bars it covers
 * after the first one would stay empty.
 */
internal fun addPeaks(
    peaks: FloatArray,
    buffer: ByteBuffer,
    startUs: Long,
    barUs: Long,
    layout: SoundLayout,
) {
    val sampleRate = layout.sampleRate.coerceAtLeast(1).toLong()
    val frames = buffer.remaining() / layout.frameBytes.coerceAtLeast(1)
    var start = 0
    while (start < frames) {
        val timeUs = startUs + start * MICROS_PER_SECOND / sampleRate
        val bar = barAt(timeUs, barUs, peaks.size)
        val framesInBar =
            if (barUs <= 0 || bar == peaks.size - 1) {
                frames - start
            } else {
                val usLeftInBar = (bar + 1) * barUs - timeUs
                ((usLeftInBar * sampleRate + MICROS_PER_SECOND - 1) / MICROS_PER_SECOND).toInt().coerceAtLeast(1)
            }
        val end = minOf(frames, start + framesInBar)
        val part = buffer.duplicate()
        part.position(buffer.position() + start * layout.frameBytes)
        part.limit(buffer.position() + end * layout.frameBytes)
        peaks[bar] = maxOf(peaks[bar], loudestSample(part, layout.isFloat))
        start = end
    }
}

/** Which bar the sound at [timeUs] belongs to */
internal fun barAt(
    timeUs: Long,
    barUs: Long,
    barCount: Int,
): Int = if (barUs <= 0) 0 else (timeUs / barUs).toInt().coerceIn(0, barCount - 1)

/**
 * The loudest sample in [buffer], from 0 to 1. Decoders give 16-bit samples, or 32-bit float
 * samples when [isFloat] is true. The samples are copied out in one go first, because reading
 * them one by one from the buffer was the slowest part of reading a waveform.
 */
internal fun loudestSample(
    buffer: ByteBuffer,
    isFloat: Boolean,
): Float {
    val sound = buffer.slice().order(ByteOrder.nativeOrder())
    val loudest =
        if (isFloat) {
            val samples = FloatArray(sound.remaining() / Float.SIZE_BYTES)
            sound.asFloatBuffer().get(samples)
            samples.fold(0f) { loudest, sample -> maxOf(loudest, abs(sample)) }
        } else {
            val samples = ShortArray(sound.remaining() / Short.SIZE_BYTES)
            sound.asShortBuffer().get(samples)
            samples.fold(0) { loudest, sample -> maxOf(loudest, abs(sample.toInt())) }.toFloat() / Short.MAX_VALUE
        }
    return loudest.coerceAtMost(1f)
}

/**
 * Makes the loudest bar reach the top, so quiet recordings still show their shape. A file that
 * is almost silent stays almost flat, because it is never made more than 10 times bigger.
 */
internal fun scaleToLoudest(peaks: FloatArray): FloatArray {
    val loudest = maxOf(peaks.maxOrNull() ?: 0f, MIN_LOUDEST)
    return FloatArray(peaks.size) { (peaks[it] / loudest).coerceIn(0f, 1f) }
}
