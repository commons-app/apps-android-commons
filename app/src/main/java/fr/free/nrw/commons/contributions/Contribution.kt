package fr.free.nrw.commons.contributions

import android.net.Uri
import android.os.Parcelable
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.upload.PendingWikidataItem
import fr.free.nrw.commons.upload.UploadItem
import fr.free.nrw.commons.upload.UploadMediaDetail
import fr.free.nrw.commons.upload.WikidataPlace
import fr.free.nrw.commons.upload.WikidataPlace.Companion.from
import fr.free.nrw.commons.upload.structure.depictions.DepictedItem
import kotlinx.parcelize.Parcelize
import java.io.File
import java.util.Date

@Entity(tableName = "contribution")
@Parcelize
data class Contribution constructor(
    @Embedded(prefix = "media_") val media: Media,
    @PrimaryKey val pageId: String = media.pageId,
    var state: Int = 0,
    var transferred: Long = 0,
    val decimalCoords: String? = null,
    var dateCreatedSource: String? = null,
    var wikidataPlace: WikidataPlace? = null,
    var chunkInfo: ChunkInfo? = null,
    var errorInfo: String? = null,
    /**
     * @return array list of entityids for the depictions
     *
     * Each depiction loaded in depictions activity is associated with a wikidata entity id, this Id
     * is in turn used to upload depictions to wikibase
     */
    val depictedItems: List<DepictedItem> = ArrayList(),
    /**
     * Optional place where the picture was taken but which it does not really depict. It is saved
     * as "location of creation" (P1071) instead of "depicts" (P180).
     */
    val locationOfCreation: DepictedItem? = null,
    var mimeType: String? = null,
    val localUri: Uri? = null,
    var dataLength: Long = 0,
    var dateCreated: Date? = null,
    var dateCreatedString: String? = null,
    var dateModified: Date? = null,
    var dateUploadStarted: Date? = null,
    var hasInvalidLocation: Int = 0,
    var contentUri: Uri? = null,
    var countryCode: String? = null,
    var imageSHA1: String? = null,
    /**
     * Number of times a contribution has been retried after a failure
     */
    var retries: Int = 0,
    /**
     * Filename the file was published under on Commons, set once the file is uploaded and kept
     * until captions and depicts are saved too
     */
    var uploadedFilename: String? = null,
    /**
     * Time before which a failed upload is not retried automatically, because the server asked to
     * wait or the last tries failed with a server problem
     */
    var retryNotBefore: Date? = null,
    /**
     * New Wikidata item to create after the file upload succeeds on Commons.
     */
    var pendingWikidataItem: PendingWikidataItem? = null,
) : Parcelable {
    fun completeWith(media: Media): Contribution =
        copy(pageId = media.pageId, media = media, state = STATE_COMPLETED, uploadedFilename = null)

    constructor(
        item: UploadItem,
        sessionManager: SessionManager,
        depictedItems: List<DepictedItem>,
        categories: List<String>,
        imageSHA1: String,
        locationOfCreation: DepictedItem? = null,
        pendingWikidataItem: PendingWikidataItem? = null,
    ) : this(
        Media(
            formatCaptions(item.uploadMediaDetails),
            categories,
            item.filename,
            formatDescriptions(item.uploadMediaDetails),
            sessionManager.userName,
            sessionManager.userName,
        ),
        localUri = item.mediaUri,
        decimalCoords = item.gpsCoords?.decimalCoords,
        dateCreatedSource = "",
        depictedItems = depictedItems,
        locationOfCreation = locationOfCreation,
        wikidataPlace = from(item.place),
        contentUri = item.contentUri,
        dateCreatedString = item.fileCreatedDateString,
        imageSHA1 = imageSHA1,
        pendingWikidataItem = pendingWikidataItem,
    )

    /**
     * Set this true when ImageProcessor has said that the location is invalid
     * @param hasInvalidLocation
     */
    fun setHasInvalidLocation(hasInvalidLocation: Boolean) {
        this.hasInvalidLocation = if (hasInvalidLocation) 1 else 0
    }

    fun hasInvalidLocation(): Boolean = hasInvalidLocation == 1

    companion object {
        const val STATE_COMPLETED = -1
        const val STATE_FAILED = 1
        const val STATE_QUEUED = 2
        const val STATE_IN_PROGRESS = 3
        const val STATE_PAUSED = 4

        /**
         * Commons deleted this file. The row stays in the contributions list so it can be shown
         * differently from a normal upload.
         */
        const val STATE_DELETED = 5

        /**
         * The file is on Commons, but its captions, depicts or Nearby picture are not saved yet.
         * It waits in the pending uploads, and a retry saves only those.
         */
        const val STATE_METADATA_PENDING = 6

        /**
         * Formatting captions to the Wikibase format for sending labels
         * @param uploadMediaDetails list of media Details
         */
        fun formatCaptions(uploadMediaDetails: List<UploadMediaDetail>) =
            uploadMediaDetails
                .associate { it.languageCode!! to it.captionText }
                .filter { it.value.isNotBlank() }

        /**
         * Formats the list of descriptions into the format Commons requires for uploads.
         *
         * @param descriptions the list of descriptions, description is ignored if text is null.
         * @return a string with the pattern of {{en|1=descriptionText}}
         */
        fun formatDescriptions(descriptions: List<UploadMediaDetail>) =
            descriptions
                .filter { !it.descriptionText.isNullOrEmpty() }
                .joinToString(separator = "") { "{{${it.languageCode}|1=${it.descriptionText}}}" }
    }

    val fileKey: String? get() = chunkInfo?.uploadResult?.filekey
    val localUriPath: File? get() = localUri?.path?.let { File(it) }

    fun isCompleted(): Boolean = chunkInfo != null && chunkInfo!!.totalChunks == chunkInfo!!.indexOfNextChunkToUpload

    fun dateUploadStartedInMillis(): Long = dateUploadStarted!!.time
}
