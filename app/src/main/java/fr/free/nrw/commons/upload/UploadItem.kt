package fr.free.nrw.commons.upload

import android.net.Uri
import fr.free.nrw.commons.filepicker.MimeTypeMapWrapper.getExtensionFromMimeType
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.utils.ImageUtils
import fr.free.nrw.commons.utils.fixExtension

class UploadItem(
    var mediaUri: Uri?,
    val mimeType: String?,
    var gpsCoords: ImageCoordinates?,
    var place: Place?,
    val createdTimestamp: Long?,
    val createdTimestampSource: String?,
    /**
     * Uri of uploadItem
     * Uri points to image location or name, eg content://media/external/images/camera/10495 (Android 10)
     */
    var contentUri: Uri?,
    // according to EXIF data
    val fileCreatedDateString: String?,
    val hasUnsupportedFormat: Boolean = false,
) {
    /** True for a phone video converted to WebM: [mediaUri] is the WebM, [contentUri] the video. */
    var convertedFromVideo: Boolean = false

    /** Checksum of the original bytes before redaction or editing. */
    var sourceSha1: String? = null

    /**
     * Uri of the image as it was picked, before any in-app edit replaced [contentUri]. Its checksum
     * is what the custom picker uses to recognise the original as already uploaded.
     */
    val originalContentUri: Uri? = contentUri

    var imageQuality: Int = ImageUtils.IMAGE_WAIT

    /**
     * The day the user picked in the Date field of step 1, at midnight UTC as the date picker
     * gives it, or null when they did not pick one.
     */
    var pickedDate: Long? = null
    var uploadMediaDetails: MutableList<UploadMediaDetail> = mutableListOf(UploadMediaDetail())
    var hasInvalidLocation = false
    var isWLMUpload = false
    var countryCode: String? = null

    /**
     * Choose a filename for the media. Currently, the caption is used as a filename. If several
     * languages have been entered, the first language is used.
     */
    val filename: String
        get() =
            fixExtension(
                // Commons saves these characters as "-", so the app checks and uploads that same name
                uploadMediaDetails[0].captionText.replace(ILLEGAL_FILE_NAME_CHARACTERS, "-"),
                getExtensionFromMimeType(mimeType),
            )

    fun hasInvalidLocation(): Boolean = hasInvalidLocation

    /**
     * Sets both the contentUri and mediaUri to the specified Uri.
     * This method allows you to assign the same Uri to both the contentUri and mediaUri
     * properties.
     *
     * @param uri The Uri to be set as both the contentUri and mediaUri.
     */
    fun setContentAndMediaUri(uri: Uri) {
        contentUri = uri
        mediaUri = uri
    }

    override fun equals(other: Any?): Boolean {
        if (other !is UploadItem) {
            return false
        }
        return mediaUri.toString().contains((other).mediaUri.toString())
    }

    override fun hashCode(): Int = mediaUri.hashCode()
}
