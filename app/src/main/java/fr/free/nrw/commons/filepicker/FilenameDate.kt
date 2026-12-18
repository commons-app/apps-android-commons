package fr.free.nrw.commons.filepicker

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import fr.free.nrw.commons.filepicker.UploadableFile.DateTimeWithSource
import timber.log.Timber
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Names that phone cameras, screen recorders and sound recorders give their files, with the day
 * and time the file was made, such as VID_20261218_141505.webm or 20261218_141505.jpg.
 * Only these known names are read, so a renamed file with a number in it doesn't get a wrong date.
 * The time is required, which leaves out names like VID-20261218-WA0001 (the day it was received).
 */
private val DATED_FILENAME =
    Regex(
        "^(?:(?:IMG|VID|PXL|AUD|REC|Recording|Screenshot|Screenrecorder|Screen_Recording)[_-])?" +
            "(\\d{8})[_-]\\d{6}\\d{0,3}(?!\\d)",
        RegexOption.IGNORE_CASE,
    )

/**
 * Phones only started naming files with the date in the 2000s. An earlier day, such as
 * VID_19700101_000000 from a phone whose clock was reset, is not the real date.
 */
private const val FIRST_POSSIBLE_DAY = "20000101"

/**
 * Reads the day from a file name given by a phone camera or recorder, or null for any other name.
 * Used last, after EXIF, the date inside the file and the phone's media list.
 */
internal fun parseFilenameDate(
    fileName: String?,
    now: Date = Date(),
): DateTimeWithSource? {
    val day = fileName?.let { DATED_FILENAME.find(it.trim()) }?.groupValues?.get(1)
    val date =
        day
            ?.takeIf { it >= FIRST_POSSIBLE_DAY }
            ?.let { parseFilenameDay(it) }
            ?.takeIf { !it.after(now) }
    return date?.let {
        val dateString = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(it)
        DateTimeWithSource(it, dateString, DateTimeWithSource.FILENAME_SOURCE)
    }
}

/**
 * The name the file had on the phone. The app uploads a copy with a random name, so the name
 * is asked from the phone, or taken from the path for files the app made itself.
 */
internal fun originalFileName(
    context: Context,
    uri: Uri,
): String? {
    val shownName =
        try {
            context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (e: SecurityException) {
            Timber.d(e)
            null
        } catch (e: IllegalArgumentException) {
            Timber.d(e)
            null
        }
    return shownName ?: uri.lastPathSegment
}

/** Reads "yyyyMMdd" as a day in the phone's time zone, or null if it isn't a real day. */
private fun parseFilenameDay(day: String): Date? =
    try {
        SimpleDateFormat("yyyyMMdd", Locale.ROOT).apply { isLenient = false }.parse(day)
    } catch (e: ParseException) {
        Timber.d(e)
        null
    }
