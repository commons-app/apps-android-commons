package fr.free.nrw.commons.upload.conversion

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import fr.free.nrw.commons.filepicker.UploadableFile.DateTimeWithSource
import fr.free.nrw.commons.filepicker.parseRecordingDate
import fr.free.nrw.commons.location.LatLng
import timber.log.Timber

private const val MAX_LATITUDE = 90.0
private const val MAX_LONGITUDE = 180.0

/** A number with a sign, such as "+6.5244" or "-003.3792", as ISO 6709 writes coordinates. */
private val ISO_6709_LOCATION = Regex("""^([+-]\d+(?:\.\d+)?)([+-]\d+(?:\.\d+)?)""")

/**
 * The date and the location a phone video was recorded at. A video converted to WebM loses
 * both, so they are read from the original video before it is converted.
 */
data class SourceVideoMetadata(
    val date: DateTimeWithSource?,
    val location: LatLng?,
)

/**
 * Reads the recording date and location of a video, such as an MP4 shared from the camera.
 * Since Android 10 the location of shared media is hidden unless the original file is asked
 * for, which needs the "access media location" permission, so that is tried first.
 * Anything that can't be read is null, and the upload goes on without it.
 */
fun readSourceVideoMetadata(
    context: Context,
    uri: Uri,
): SourceVideoMetadata {
    val retriever = MediaMetadataRetriever()
    val metadata =
        runCatching {
            setDataSource(retriever, context, uri)
            SourceVideoMetadata(
                parseRecordingDate(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)),
                parseIso6709Location(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)),
            )
        }.onFailure { Timber.d(it, "Could not read the date and location of %s", uri) }
            .getOrDefault(SourceVideoMetadata(null, null))
    runCatching { retriever.release() }
    return metadata
}

/** Opens the original file when Android allows it, so that its location is not hidden. */
private fun setDataSource(
    retriever: MediaMetadataRetriever,
    context: Context,
    uri: Uri,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.authority == MediaStore.AUTHORITY) {
        val opened =
            runCatching { retriever.setDataSource(context, MediaStore.setRequireOriginal(uri)) }
                .onFailure { Timber.d(it, "No access to the original file, its location may be hidden") }
        if (opened.isSuccess) return
    }
    retriever.setDataSource(context, uri)
}

/**
 * Reads a location written as ISO 6709, the way MP4 files keep it, for example
 * "+6.5244+003.3792/" or "+37.4219-122.0840+010.000/" (with the altitude, which is ignored).
 * Returns null when there is no location, when it is out of range, or when it is 0,0, which
 * phones write when they had no location.
 */
fun parseIso6709Location(value: String?): LatLng? {
    val match = value?.trim()?.let { ISO_6709_LOCATION.find(it) } ?: return null
    val latitude = match.groupValues[1].toDouble()
    val longitude = match.groupValues[2].toDouble()
    val valid =
        latitude in -MAX_LATITUDE..MAX_LATITUDE &&
            longitude in -MAX_LONGITUDE..MAX_LONGITUDE &&
            !(latitude == 0.0 && longitude == 0.0)
    return if (valid) LatLng(latitude, longitude, 0f) else null
}
