package fr.free.nrw.commons.upload

import android.content.Context
import android.net.Uri
import fr.free.nrw.commons.Media
import fr.free.nrw.commons.R
import fr.free.nrw.commons.auth.SessionManager
import fr.free.nrw.commons.contributions.Contribution
import fr.free.nrw.commons.filepicker.UploadableFile
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.location.LatLng
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.settings.Prefs
import fr.free.nrw.commons.upload.FileUtils.getSHA1
import fr.free.nrw.commons.upload.conversion.readSourceVideoMetadata
import fr.free.nrw.commons.upload.mediaDetails.pickedDayToDate
import fr.free.nrw.commons.upload.structure.depictions.DepictedItem
import io.reactivex.Observable
import io.reactivex.disposables.CompositeDisposable
import timber.log.Timber
import java.io.FileInputStream
import java.io.IOException
import java.util.Date
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlin.random.Random

/**
 * Encapsulates license and preference dependencies required by UploadModel.
 */
class UploadModelLicenseDependencies
    @Inject
    constructor(
        @param:Named("licenses") val licenses: List<String>,
        // JsonKvStore is included here because UploadModel uses it
        // specifically for reading and persisting default license preferences
        @param:Named("default_preferences") val store: JsonKvStore,
        @param:Named("licenses_by_name") val licensesByName: Map<String, String>,
    )

/**
 * Encapsulates Android context, session, and service dependencies required by UploadModel.
 */
class UploadModelServiceDependencies
    @Inject
    constructor(
        val context: Context,
        val sessionManager: SessionManager,
        val fileProcessor: FileProcessor,
        val imageProcessingService: ImageProcessingService,
    )

@Singleton
class UploadModel
    @Inject
    internal constructor(
        val licenseDependencies: UploadModelLicenseDependencies,
        val serviceDependencies: UploadModelServiceDependencies,
    ) {
        val licenses: List<String> get() = licenseDependencies.licenses
        val store: JsonKvStore get() = licenseDependencies.store
        val licensesByName: Map<String, String> get() = licenseDependencies.licensesByName
        val context: Context get() = serviceDependencies.context
        val sessionManager: SessionManager get() = serviceDependencies.sessionManager
        val fileProcessor: FileProcessor get() = serviceDependencies.fileProcessor
        val imageProcessingService: ImageProcessingService get() = serviceDependencies.imageProcessingService

        var license: String? = store.getString(Prefs.DEFAULT_LICENSE, Prefs.Licenses.CC_BY_SA_3)
        val items: MutableList<UploadItem> = mutableListOf()
        val compositeDisposable: CompositeDisposable = CompositeDisposable()
        val selectedCategories: MutableList<String> = mutableListOf()
        val selectedDepictions: MutableList<DepictedItem> = mutableListOf()

        /**
         * Optional place where the picture was taken but which it does not really depict.
         * It is uploaded as "location of creation" instead of "depicts".
         */
        var selectedLocationOfCreation: DepictedItem? = null

        /**
         * Pending Wikidata place entered from the Nearby map wizard, created only after upload succeeds.
         */
        var pendingWikidataItem: PendingWikidataItem? = null

        /**
         * Existing depicts which are selected
         */
        var selectedExistingDepictions: MutableList<String> = mutableListOf()
        val count: Int
            get() = items.size

        val uploads: List<UploadItem>
            get() = items

        var selectedLicense: String?
            get() = license
            set(licenseName) {
                license = licensesByName[licenseName]
                if (license == null) {
                    store.remove(Prefs.DEFAULT_LICENSE)
                } else {
                    store.putString(Prefs.DEFAULT_LICENSE, license!!)
                }
            }

        /**
         * cleanup the resources, I am Singleton, preparing for fresh upload
         */
        fun cleanUp() {
            compositeDisposable.clear()
            fileProcessor.cleanup()
            items.clear()
            selectedCategories.clear()
            selectedDepictions.clear()
            selectedLocationOfCreation = null
            pendingWikidataItem = null
            selectedExistingDepictions.clear()
        }

        fun setSelectedCategories(categories: List<String>) {
            selectedCategories.clear()
            selectedCategories.addAll(categories)
        }

        /**
         * pre process a one item at a time
         */
        fun preProcessImage(
            uploadableFile: UploadableFile?,
            place: Place?,
            similarImageInterface: SimilarImageInterface?,
            inAppPictureLocation: LatLng?,
        ): Observable<UploadItem> =
            try {
                // The detail fragment checks the upload list immediately after receiveImage returns.
                val item = createAndAddUploadItem(uploadableFile, place, similarImageInterface, inAppPictureLocation)
                Observable.just(item)
            } catch (e: IOException) {
                Observable.error(e)
            }

        private fun createAndAddUploadItem(
            uploadableFile: UploadableFile?,
            place: Place?,
            similarImageInterface: SimilarImageInterface?,
            inAppPictureLocation: LatLng?,
        ): UploadItem {
            // A converted video loses its date and location, so they are read from the original
            val sourceVideo =
                uploadableFile
                    ?.takeIf { it.convertsFromVideo }
                    ?.let { readSourceVideoMetadata(context, it.contentUri) }
            val dateTimeWithSource = sourceVideo?.date ?: uploadableFile?.getFileCreatedDate(context)
            var fileCreatedDate: Long = -1
            var createdTimestampSource = ""
            var fileCreatedDateString: String? = ""
            if (dateTimeWithSource != null) {
                fileCreatedDate = dateTimeWithSource.epochDate
                fileCreatedDateString = dateTimeWithSource.dateString
                createdTimestampSource = dateTimeWithSource.source
            }
            Timber.d("File created date is %d", fileCreatedDate)
            val imageCoordinates =
                if (sourceVideo != null) {
                    videoCoordinates(sourceVideo.location)
                } else {
                    fileProcessor
                        .processFileCoordinates(
                            similarImageInterface,
                            uploadableFile?.getFilePath(),
                            inAppPictureLocation,
                        )
                }
            val uploadItem =
                UploadItem(
                    Uri.parse(uploadableFile?.getFilePath()),
                    uploadableFile?.getMimeType(context),
                    imageCoordinates,
                    place,
                    fileCreatedDate,
                    createdTimestampSource,
                    uploadableFile?.contentUri,
                    fileCreatedDateString,
                    uploadableFile?.hasUnsupportedFormat ?: false,
                ).apply {
                    convertedFromVideo = sourceVideo != null
                    sourceSha1 = uploadableFile?.sourceSha1
                }

            // If an uploadItem of the same uploadableFile has been created before, we return that.
            // This is to avoid multiple instances of uploadItem of same file passed around.
            if (items.contains(uploadItem)) {
                return items[items.indexOf(uploadItem)]
            }

            val pendingItem = pendingWikidataItem
            uploadItem.uploadMediaDetails[0] =
                if (place == null && pendingItem != null) {
                    UploadMediaDetail(pendingItem)
                } else {
                    UploadMediaDetail(place)
                }
            if (!items.contains(uploadItem)) {
                items.add(uploadItem)
            }
            return uploadItem
        }

        /**
         * The location kept inside a phone video, which then suggests categories and depictions
         * like the location of a photo does. It is left out when the user chose in the settings to
         * remove the location from their uploads, as for photos.
         */
        private fun videoCoordinates(location: LatLng?): ImageCoordinates =
            location
                ?.takeIf { context.getString(R.string.exif_tag_location) !in fileProcessor.getExifTagsToRedact() }
                ?.let { ImageCoordinates(it) }
                ?.takeIf { it.imageCoordsExists }
                ?.also { fileProcessor.prePopulateCategoriesAndDepictionsBy(it) }
                ?: ImageCoordinates(null, null)

        fun buildContributions(): Observable<Contribution> {
            val batchNumber = Random.nextInt(MIN_BATCH_NUMBER, MAX_BATCH_NUMBER + 1)
            val fileNames = numberFilesWithSameName(items.map { it.filename }, batchNumber)
            return Observable.fromIterable(items.withIndex()).map { (index, item) ->
                // A converted video is uploaded as its WebM, not as the video that was shared
                val imageSHA1 =
                    if (item.convertedFromVideo) {
                        getSHA1(FileInputStream(item.mediaUri!!.path!!))
                    } else {
                        item.sourceSha1 ?: getSHA1(
                            context.contentResolver.openInputStream(item.originalContentUri ?: item.contentUri!!)!!,
                        )
                    }
                val contribution =
                    Contribution(
                        item,
                        sessionManager,
                        selectedDepictions.distinctBy { it.id },
                        buildList { addAll(selectedCategories) },
                        imageSHA1,
                        selectedLocationOfCreation,
                        pendingWikidataItem,
                    )
                contribution.media.filename = fileNames[index]

                contribution.setHasInvalidLocation(item.hasInvalidLocation())

                Timber.d(
                    "Created timestamp while building contribution is %s, %s",
                    item.createdTimestamp,
                    item.createdTimestamp?.let { Date(it) },
                )

                if (item.createdTimestamp != -1L) {
                    contribution.dateCreated = item.createdTimestamp?.let { Date(it) }
                    contribution.dateCreatedSource = item.createdTimestampSource
                    // Set the date only if you have it, else the upload service is gonna try it the other way
                }

                // A day picked in the Date field of step 1 replaces the date found in the file
                item.pickedDate?.let {
                    contribution.dateCreated = pickedDayToDate(it)
                    contribution.dateCreatedSource = UploadableFile.DateTimeWithSource.USER_SOURCE
                }

                if (contribution.wikidataPlace != null) {
                    contribution.wikidataPlace!!.isMonumentUpload = item.isWLMUpload
                }
                contribution.countryCode = item.countryCode
                contribution
            }
        }

        fun deletePicture(filePath: String) {
            val iterator = items.iterator()
            while (iterator.hasNext()) {
                if (iterator
                        .next()
                        .mediaUri
                        .toString()
                        .contains(filePath)
                ) {
                    iterator.remove()
                    break
                }
            }
            if (items.isEmpty()) {
                cleanUp()
            }
        }

        fun onDepictItemClicked(
            depictedItem: DepictedItem,
            media: Media?,
        ) {
            if (media == null) {
                if (depictedItem.isSelected) {
                    if (selectedDepictions.none { it.id == depictedItem.id }) {
                        selectedDepictions.add(depictedItem)
                    }
                } else {
                    selectedDepictions.removeAll { it.id == depictedItem.id }
                }
            } else {
                toggleMediaDepiction(depictedItem, media)
            }
        }

        private fun toggleMediaDepiction(
            depictedItem: DepictedItem,
            media: Media,
        ) {
            if (depictedItem.isSelected) {
                if (media.depictionIds.contains(depictedItem.id)) {
                    if (!selectedExistingDepictions.contains(depictedItem.id)) {
                        selectedExistingDepictions.add(depictedItem.id)
                    }
                } else if (selectedDepictions.none { it.id == depictedItem.id }) {
                    selectedDepictions.add(depictedItem)
                }
            } else if (media.depictionIds.contains(depictedItem.id)) {
                selectedExistingDepictions.removeAll { it == depictedItem.id }
            } else {
                selectedDepictions.removeAll { it.id == depictedItem.id }
            }
        }

        fun useSimilarPictureCoordinates(
            imageCoordinates: ImageCoordinates,
            uploadItemIndex: Int,
        ) {
            fileProcessor.prePopulateCategoriesAndDepictionsBy(imageCoordinates)
            items[uploadItemIndex].gpsCoords = imageCoordinates
        }
    }
