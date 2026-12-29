package fr.free.nrw.commons.filepicker

import android.media.MediaMetadataRetriever
import fr.free.nrw.commons.filepicker.UploadableFile.DateTimeWithSource
import timber.log.Timber
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val DAY_LENGTH = 8

// MP4 files count time from 1 January 1904, so one with no date says it was recorded then
private const val MP4_NO_DATE = "19040101"

/** True for sounds and videos, the files that keep a recording date instead of EXIF. */
internal fun isAudioOrVideo(mimeType: String?): Boolean =
    mimeType != null &&
        (mimeType.startsWith("audio/") || mimeType.startsWith("video/") || mimeType == "application/ogg")

/**
 * Reads the date a sound or video was recorded, which the file keeps inside it (for example the
 * DATE tag of an Ogg file). Sounds and videos have no EXIF, and the phone's media list often has
 * no date for them. Returns null when the file has no usable date.
 */
internal fun readRecordingDate(path: String): DateTimeWithSource? {
    val retriever = MediaMetadataRetriever()
    // A broken file can make Android throw any RuntimeException here, so it is read like in
    // AudioFile.kt: a file that can't be read has no date, and the upload goes on.
    val date =
        runCatching {
            retriever.setDataSource(path)
            parseRecordingDate(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE))
        }.onFailure { Timber.d(it) }
            .getOrNull()
    runCatching { retriever.release() }
    return date
}

/**
 * Reads a recording date as Android gives it, such as "2025-03-01" (the DATE tag of an Ogg
 * or FLAC file) or "20250301T100000.000Z". Only the day is kept, as for photos.
 */
internal fun parseRecordingDate(value: String?): DateTimeWithSource? {
    val day =
        value
            ?.trim()
            ?.replace("-", "")
            ?.takeWhile { it.isDigit() }
            ?.takeIf { it.length >= DAY_LENGTH }
            ?.take(DAY_LENGTH)
            ?.takeUnless { it == MP4_NO_DATE }
    val date = day?.let { parseDay(it) }
    return date?.let {
        val dateString = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(it)
        DateTimeWithSource(it, dateString, DateTimeWithSource.RECORDING_SOURCE)
    }
}

/** Reads "yyyyMMdd" as a day in the phone's time zone, or null if it isn't a real day. */
private fun parseDay(day: String): Date? =
    try {
        SimpleDateFormat("yyyyMMdd", Locale.ROOT).apply { isLenient = false }.parse(day)
    } catch (e: ParseException) {
        Timber.d(e)
        null
    }
