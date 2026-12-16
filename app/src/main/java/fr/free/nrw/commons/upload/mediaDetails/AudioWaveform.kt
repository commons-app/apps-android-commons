package fr.free.nrw.commons.upload.mediaDetails

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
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

// Stops if the decoder gives nothing back for this many tries in a row
private const val MAX_EMPTY_TRIES = 300

// Quiet files are made bigger to show their shape, but not past this, so silence stays flat
private const val MIN_LOUDEST = 0.1f

// Space between bars, as a share of each bar's slot
private const val BAR_GAP = 0.5f

// Silence gets a thin line, as a share of the picture's height
private const val MIN_BAR_HEIGHT = 0.08f

/**
 * Reads how loud each part of a sound file is, as [barCount] values from 0 (silent) to 1
 * (loudest part). Returns null when Android cannot read the sound, for example from MIDI files.
 *
 * @param path The app copy of the file
 */
internal fun readWaveform(
    path: String,
    barCount: Int = WAVEFORM_BARS,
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
                PeakReader(extractor, decoder, durationUs, barCount).read()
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
    private val barCount: Int,
) {
    private val peaks = FloatArray(barCount)
    private val barUs = durationUs / barCount
    private val soundPerBarUs = minOf(barUs, MAX_SOUND_PER_BAR_US)
    private val info = MediaCodec.BufferInfo()
    private var isFloat = false
    private var inputDone = false
    private var finished = false
    private var lastJumpBar = 0

    fun read(): FloatArray {
        var emptyTries = 0
        while (!finished && emptyTries < MAX_EMPTY_TRIES) {
            if (!inputDone) {
                inputDone = queueInput()
            }
            val index = decoder.dequeueOutputBuffer(info, DECODER_WAIT_US)
            when {
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> isFloat = isFloatSound(decoder.outputFormat)
                index < 0 -> emptyTries++
                else -> {
                    emptyTries = 0
                    takeOutput(index)
                }
            }
        }
        return peaks
    }

    /** Gives the decoder the next piece of the file. Returns true at the end of the file. */
    private fun queueInput(): Boolean {
        val index = decoder.dequeueInputBuffer(DECODER_WAIT_US)
        val buffer = if (index >= 0) decoder.getInputBuffer(index) else null
        if (buffer == null) {
            return false
        }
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
                peaks[bar] = maxOf(peaks[bar], loudestSample(buffer, isFloat))
            }
        }
        decoder.releaseOutputBuffer(index, false)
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

private fun isFloatSound(format: MediaFormat): Boolean =
    format.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
        format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT

/** Which bar the sound at [timeUs] belongs to */
internal fun barAt(
    timeUs: Long,
    barUs: Long,
    barCount: Int,
): Int = if (barUs <= 0) 0 else (timeUs / barUs).toInt().coerceIn(0, barCount - 1)

/**
 * The loudest sample in [buffer], from 0 to 1. Decoders give 16-bit samples, or 32-bit float
 * samples when [isFloat] is true.
 */
internal fun loudestSample(
    buffer: ByteBuffer,
    isFloat: Boolean,
): Float {
    val sound = buffer.slice().order(ByteOrder.nativeOrder())
    var loudest = 0f
    if (isFloat) {
        val samples = sound.asFloatBuffer()
        while (samples.hasRemaining()) {
            loudest = maxOf(loudest, abs(samples.get()))
        }
    } else {
        val samples = sound.asShortBuffer()
        while (samples.hasRemaining()) {
            loudest = maxOf(loudest, abs(samples.get().toFloat()) / Short.MAX_VALUE)
        }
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

/** Draws [bars] as rounded bars, centred top to bottom, on a clear background. */
internal fun drawWaveform(
    bars: FloatArray,
    widthPx: Int,
    heightPx: Int,
    color: Int,
): Bitmap {
    val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    if (bars.isEmpty()) {
        return bitmap
    }
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    val slot = widthPx.toFloat() / bars.size
    val barWidth = slot * (1 - BAR_GAP)
    val middle = heightPx / 2f
    bars.forEachIndexed { index, bar ->
        val half = maxOf(bar, MIN_BAR_HEIGHT) * heightPx / 2
        val left = index * slot + (slot - barWidth) / 2
        canvas.drawRoundRect(left, middle - half, left + barWidth, middle + half, barWidth / 2, barWidth / 2, paint)
    }
    return bitmap
}
