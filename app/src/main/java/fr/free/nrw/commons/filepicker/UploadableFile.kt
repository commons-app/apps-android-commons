package fr.free.nrw.commons.filepicker

import android.annotation.SuppressLint
import android.content.Context
import android.database.Cursor
import android.database.CursorIndexOutOfBoundsException
import android.net.Uri
import android.os.Parcel
import android.os.Parcelable
import androidx.exifinterface.media.ExifInterface
import fr.free.nrw.commons.upload.FileUtils
import fr.free.nrw.commons.upload.ImageCoordinates
import fr.free.nrw.commons.upload.conversion.TrimRange
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.util.Date
import java.util.Locale

class UploadableFile : Parcelable {
    val contentUri: Uri
    val file: File
    val sourceSha1: String?
    var hasUnsupportedFormat: Boolean = false

    /**
     * True for a phone video (MP4) that the app converts, because Commons doesn't accept MP4.
     * Then [contentUri] is the video and [file] is the WebM, which exists once it is converted.
     */
    var convertsFromVideo: Boolean = false

    /** The part of the video the user chose to keep, or null for all of it. */
    var trim: TrimRange? = null

    constructor(contentUri: Uri, file: File, sourceSha1: String? = null) {
        this.sourceSha1 = sourceSha1
        this.contentUri = contentUri
        this.file = file
    }

    constructor(file: File) {
        sourceSha1 = null
        this.file = file
        this.contentUri = Uri.fromFile(File(file.path))
    }

    private constructor(parcel: Parcel) {
        contentUri = parcel.readParcelable(Uri::class.java.classLoader)!!
        file = parcel.readSerializable() as File
        sourceSha1 = parcel.readString()
        hasUnsupportedFormat = parcel.readInt() == 1
        convertsFromVideo = parcel.readInt() == 1
        if (parcel.readInt() == 1) {
            trim = TrimRange(parcel.readLong(), parcel.readLong())
        }
    }

    fun getFilePath(): String = file.path

    fun getMediaUri(): Uri = Uri.parse(getFilePath())

    fun getMimeType(context: Context): String? = FileUtils.getMimeType(context, getMediaUri())

    override fun describeContents(): Int = 0

    /**
     * First try to get the file creation date from EXIF, then the recording date kept inside a
     * sound or video, else fall back to Content Provider (CP)
     */
    fun getFileCreatedDate(context: Context): DateTimeWithSource? =
        getDateTimeFromExif()
            ?: (if (isAudioOrVideo(getMimeType(context))) readRecordingDate(file.path) else null)
            ?: getFileCreatedDateFromCP(context)
            ?: parseFilenameDate(originalFileName(context, contentUri))

    /**
     * Get filePath creation date from URI using all possible content providers
     */
    private fun getFileCreatedDateFromCP(context: Context): DateTimeWithSource? {
        return try {
            val cursor: Cursor? = context.contentResolver.query(contentUri, null, null, null, null)
            cursor?.use {
                val lastModifiedColumnIndex =
                    cursor
                        .getColumnIndex(
                            "last_modified",
                        ).takeIf { it != -1 }
                        ?: cursor.getColumnIndex("datetaken")
                if (lastModifiedColumnIndex == -1) return null // No valid column found
                cursor.moveToFirst()
                // An empty date is read as 0, which would be written as 1970-01-01
                val date = cursor.getLong(lastModifiedColumnIndex)
                if (cursor.isNull(lastModifiedColumnIndex) || date <= 0) {
                    null
                } else {
                    DateTimeWithSource(date, DateTimeWithSource.CP_SOURCE)
                }
            }
        } catch (e: SecurityException) {
            Timber.tag("UploadableFile").d(e)
            null
        } catch (e: IllegalArgumentException) {
            Timber.tag("UploadableFile").d(e)
            null
        } catch (e: CursorIndexOutOfBoundsException) {
            Timber.tag("UploadableFile").d(e)
            null
        }
    }

    /**
     * Indicates whether the EXIF contains the location (both latitude and longitude).
     */
    fun hasLocation(): Boolean =
        try {
            val exif = ExifInterface(file.absolutePath)
            ImageCoordinates(exif, null).imageCoordsExists
        } catch (e: IOException) {
            Timber.tag("UploadableFile").d(e)
            false
        }

    /**
     * Get filePath creation date from URI using EXIF data
     */
    private fun getDateTimeFromExif(): DateTimeWithSource? =
        try {
            val exif = ExifInterface(file.absolutePath)
            val dateCreatedString =
                parseExifDate(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
            if (dateCreatedString == null) {
                null
            } else {
                @SuppressLint("RestrictedApi")
                val dateTime = exif.dateTimeOriginal
                if (dateTime == null) {
                    null
                } else {
                    DateTimeWithSource(Date(dateTime), dateCreatedString, DateTimeWithSource.EXIF_SOURCE)
                }
            }
        } catch (e: IOException) {
            Timber.tag("UploadableFile").d(e)
            null
        } catch (e: NumberFormatException) {
            Timber.tag("UploadableFile").d(e)
            null
        }

    private fun parseExifDate(dateTimeSubString: String?): String? {
        if (dateTimeSubString == null || dateTimeSubString.length < EXIF_DATE_LENGTH) {
            return null
        }
        val year = dateTimeSubString.substring(0, EXIF_YEAR_END_INDEX).toInt()
        val month = dateTimeSubString.substring(EXIF_MONTH_START_INDEX, EXIF_MONTH_END_INDEX).toInt()
        val day = dateTimeSubString.substring(EXIF_DAY_START_INDEX, EXIF_DATE_LENGTH).toInt()
        val dateCreatedString = "%04d-%02d-%02d".format(Locale.ROOT, year, month, day)
        return dateCreatedString.takeIf { it.length == ISO_DATE_LENGTH }
    }

    override fun writeToParcel(
        parcel: Parcel,
        flags: Int,
    ) {
        parcel.writeParcelable(contentUri, flags)
        parcel.writeSerializable(file)
        parcel.writeString(sourceSha1)
        parcel.writeInt(if (hasUnsupportedFormat) 1 else 0)
        parcel.writeInt(if (convertsFromVideo) 1 else 0)
        val range = trim
        parcel.writeInt(if (range != null) 1 else 0)
        if (range != null) {
            parcel.writeLong(range.startUs)
            parcel.writeLong(range.endUs)
        }
    }

    class DateTimeWithSource {
        companion object {
            const val CP_SOURCE = "contentProvider"
            const val EXIF_SOURCE = "exif"
            const val RECORDING_SOURCE = "recording"
            const val FILENAME_SOURCE = "filename"
            const val USER_SOURCE = "user"
        }

        val epochDate: Long
        var dateString: String? = null
        val source: String

        constructor(epochDate: Long, source: String) {
            this.epochDate = epochDate
            this.source = source
        }

        constructor(date: Date, source: String) {
            epochDate = date.time
            this.source = source
        }

        constructor(date: Date, dateString: String, source: String) {
            epochDate = date.time
            this.dateString = dateString
            this.source = source
        }
    }

    companion object CREATOR : Parcelable.Creator<UploadableFile> {
        private const val EXIF_DATE_LENGTH = 10
        private const val EXIF_YEAR_END_INDEX = 4
        private const val EXIF_MONTH_START_INDEX = 5
        private const val EXIF_MONTH_END_INDEX = 7
        private const val EXIF_DAY_START_INDEX = 8
        private const val ISO_DATE_LENGTH = 10

        override fun createFromParcel(parcel: Parcel): UploadableFile = UploadableFile(parcel)

        override fun newArray(size: Int): Array<UploadableFile?> = arrayOfNulls(size)
    }
}
