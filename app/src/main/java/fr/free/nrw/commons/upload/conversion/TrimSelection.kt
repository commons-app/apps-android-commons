package fr.free.nrw.commons.upload.conversion

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.roundToLong

private const val MICROS_PER_MILLI = 1000L
private const val MILLIS_PER_TENTH = 100L
private const val TENTHS_PER_SECOND = 10L

/** [MIN_TRIM_US] in milliseconds, which the trim dialog works in. */
internal const val MIN_TRIM_MS = MIN_TRIM_US / MICROS_PER_MILLI

/**
 * The length the trim dialog offers. The video track can be shorter than the file as a whole,
 * and the conversion cuts against the track, so the track wins. Rounded down to stay inside it.
 */
internal fun trimmableDurationMs(
    videoTrackUs: Long,
    fileMs: Long?,
): Long? = if (videoTrackUs > 0) videoTrackUs / MICROS_PER_MILLI else fileMs

/** [trimmableDurationMs] of [videoUri], falling back to [fileMs] when the track does not say. */
internal fun readTrimmableDurationMs(
    context: Context,
    videoUri: Uri,
    fileMs: Long?,
): Long? {
    val extractor = MediaExtractor()
    val trackUs =
        runCatching {
            extractor.setDataSource(context, videoUri, null)
            findTrack(extractor, "video/")?.let {
                extractor.getTrackFormat(it).longOr(MediaFormat.KEY_DURATION, 0L)
            }
        }.getOrNull() ?: 0L
    extractor.release()
    return trimmableDurationMs(trackUs, fileMs)
}

/** [timeMs] in tenths of a second, rounded to the nearest one. */
internal fun shownTenths(timeMs: Long): Long = (timeMs + MILLIS_PER_TENTH / 2) / MILLIS_PER_TENTH

/** [clock], a time in whole seconds such as 00:01, followed by the tenth of [tenths]. */
internal fun withTenth(
    clock: String,
    tenths: Long,
    locale: Locale,
): String {
    val separator = DecimalFormatSymbols.getInstance(locale).decimalSeparator
    return String.format(locale, "%s%c%d", clock, separator, tenths % TENTHS_PER_SECOND)
}

/** Whether a video of [durationMs] is long enough to be trimmed. */
internal fun canTrim(durationMs: Long?): Boolean = durationMs != null && durationMs >= MIN_TRIM_MS

/** Where the two thumbs start, in milliseconds: at [trim], or at both ends of the video. */
internal fun sliderValues(
    trim: TrimRange?,
    durationMs: Long,
): List<Float> {
    val whole = TrimRange(0L, durationMs * MICROS_PER_MILLI)
    val kept = trim?.within(whole.endUs) ?: whole
    return listOf(kept.startUs, kept.endUs).map { (it / MICROS_PER_MILLI).toFloat() }
}

/**
 * The trim for the thumbs at [startMs] and [endMs], or null when they keep the whole video.
 * Rounding never makes it shorter than [MIN_TRIM_MS]. Only call when [canTrim].
 */
internal fun selectedTrim(
    startMs: Float,
    endMs: Float,
    durationMs: Long,
): TrimRange? {
    val end = endMs.roundToLong().coerceIn(MIN_TRIM_MS, durationMs)
    val start = startMs.roundToLong().coerceIn(0L, end - MIN_TRIM_MS)
    return TrimRange(start * MICROS_PER_MILLI, end * MICROS_PER_MILLI)
        .takeUnless { start == 0L && end == durationMs }
}
