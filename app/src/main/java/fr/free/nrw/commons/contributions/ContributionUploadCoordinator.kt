package fr.free.nrw.commons.contributions

import android.app.Activity
import android.content.Intent
import fr.free.nrw.commons.R
import fr.free.nrw.commons.customselector.helper.CustomSelectorConstants.MAX_IMAGE_COUNT
import fr.free.nrw.commons.filepicker.DefaultCallback
import fr.free.nrw.commons.filepicker.FilePicker
import fr.free.nrw.commons.filepicker.FilePicker.HandleActivityResult
import fr.free.nrw.commons.filepicker.UploadableFile
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.upload.PendingWikidataItem
import fr.free.nrw.commons.upload.UploadActivity
import fr.free.nrw.commons.utils.ViewUtil.showLongToast
import fr.free.nrw.commons.utils.ViewUtil.showShortToast
import fr.free.nrw.commons.wikidata.WikidataConstants.PENDING_WIKIDATA_ITEM
import fr.free.nrw.commons.wikidata.WikidataConstants.PLACE_OBJECT
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Owns file-picker result handling and the handoff from selected files to upload activity.
 */
@Singleton
class ContributionUploadCoordinator
    @Inject
    constructor(
        @param:Named("default_preferences") private val defaultKvStore: JsonKvStore,
        private val cameraCoordinator: ContributionCameraCoordinator,
    ) {
        @Volatile
        var isInternalUploadInProgress = false

        /**
         * Attaches callbacks that handle picker cancellation, errors, and successful upload handoff.
         *
         * @param activity activity starting the upload activity
         * @param handleActivityResult file-picker result handler
         */
        fun handleActivityResultWithCallback(
            activity: Activity,
            handleActivityResult: HandleActivityResult,
        ) {
            handleActivityResult.onHandleActivityResult(
                object : DefaultCallback() {
                    /**
                     * Resets upload state and removes the stored nearby place after cancellation.
                     */
                    override fun onCanceled(
                        source: FilePicker.ImageSource,
                        type: Int,
                    ) {
                        super.onCanceled(source, type)
                        isInternalUploadInProgress = false
                        defaultKvStore.remove(PLACE_OBJECT)
                        defaultKvStore.remove(PENDING_WIKIDATA_ITEM)
                    }

                    /**
                     * Shows an error toast when the image picker reports an error.
                     */
                    override fun onImagePickerError(
                        e: Exception,
                        source: FilePicker.ImageSource,
                        type: Int,
                    ) {
                        isInternalUploadInProgress = false
                        showShortToast(activity, R.string.error_occurred_in_picking_images)
                    }

                    /**
                     * Creates the upload intent and starts the upload activity.
                     */
                    override fun onImagesPicked(
                        imagesFiles: List<UploadableFile>,
                        source: FilePicker.ImageSource,
                        type: Int,
                    ) {
                        // enforce the limit here for the internal gallery picks
                        val filesToUpload =
                            if (imagesFiles.size > MAX_IMAGE_COUNT) {
                                showLongToast(
                                    activity,
                                    activity.getString(R.string.upload_limit_exceeded, MAX_IMAGE_COUNT),
                                )
                                imagesFiles.take(MAX_IMAGE_COUNT)
                            } else {
                                imagesFiles
                            }

                        val cameraMetadata = cameraCoordinator.takeUploadMetadata()
                        val shareIntent = Intent(activity, UploadActivity::class.java)
                        shareIntent.setAction(ContributionController.ACTION_INTERNAL_UPLOADS)
                        shareIntent
                            .putParcelableArrayListExtra(
                                UploadActivity.EXTRA_FILES,
                                ArrayList(filesToUpload),
                            )
                        val place = defaultKvStore.getJson<Place>(PLACE_OBJECT, Place::class.java)

                        if (place != null) {
                            shareIntent.putExtra(PLACE_OBJECT, place)
                        }
                        val pendingItem =
                            defaultKvStore.getJson<PendingWikidataItem>(
                                PENDING_WIKIDATA_ITEM,
                                PendingWikidataItem::class.java,
                            )
                        if (pendingItem != null) {
                            shareIntent.putExtra(PENDING_WIKIDATA_ITEM, pendingItem)
                        }

                        if (cameraMetadata.locationBeforeImageCapture != null) {
                            shareIntent.putExtra(
                                UploadActivity.LOCATION_BEFORE_IMAGE_CAPTURE,
                                cameraMetadata.locationBeforeImageCapture,
                            )
                        }

                        shareIntent.putExtra(
                            UploadActivity.IN_APP_CAMERA_UPLOAD,
                            cameraMetadata.isInAppCameraUpload,
                        )
                        isInternalUploadInProgress = false
                        activity.startActivity(shareIntent)
                    }
                },
            )
        }
    }
