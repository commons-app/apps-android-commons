package fr.free.nrw.commons.contributions

import android.app.Activity
import android.content.Intent
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import fr.free.nrw.commons.R
import fr.free.nrw.commons.customselector.helper.CustomSelectorConstants.EXTRA_SYSTEM_PICKER_RESULT
import fr.free.nrw.commons.filepicker.FilePicker
import fr.free.nrw.commons.filepicker.FilePicker.onPictureReturnedFromDocuments
import fr.free.nrw.commons.filepicker.FilePicker.openGallery
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.kvstore.openDocumentPhotoPickerPref
import fr.free.nrw.commons.kvstore.useCustomPickerPref
import fr.free.nrw.commons.utils.PermissionUtils.PERMISSIONS_STORAGE
import fr.free.nrw.commons.utils.PermissionUtils.checkPermissionsAndPerformActionWithPermissions
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Handles gallery and custom-selector selection and gallery-result dispatch.
 */
@Singleton
class ContributionImagePicker
    @Inject
    constructor(
        @param:Named("default_preferences") private val defaultKvStore: JsonKvStore,
    ) {
        /**
         * Initiates gallery selection and applies the requested multiple-selection behavior.
         *
         * @param activity activity launching the gallery
         * @param resultLauncher launcher for the selected gallery
         * @param allowMultipleUploads whether the gallery can select multiple images
         */
        fun initiateGalleryPick(
            activity: Activity,
            resultLauncher: ActivityResultLauncher<Intent>,
            allowMultipleUploads: Boolean,
            singleSelection: Boolean = false,
        ) {
            configureContributionFilePicker(activity, defaultKvStore, allowMultipleUploads)

            if (defaultKvStore.useCustomPickerPref) {
                checkPermissionsAndPerformActionWithPermissions(
                    activity,
                    { FilePicker.openCustomSelector(activity, resultLauncher, 0, singleSelection) },
                    R.string.storage_permission_title,
                    R.string.write_storage_permission_rationale,
                    PERMISSIONS_STORAGE.asList(),
                )
            } else {
                openGallery(
                    activity,
                    resultLauncher,
                    0,
                    defaultKvStore.openDocumentPhotoPickerPref,
                )
            }
        }

        /**
         * Dispatches a gallery activity result to the configured gallery implementation.
         *
         * @param result result returned by the gallery
         * @param activity activity receiving the result
         * @param callbacks callbacks handling the picked image
         */
        fun onPictureReturnedFromGallery(
            result: ActivityResult,
            activity: Activity,
            callbacks: FilePicker.Callbacks,
        ) {
            val isCustomSelectorResult =
                result.data?.hasExtra("Images") == true

            val isSystemPickerResult =
                result.data?.getBooleanExtra(EXTRA_SYSTEM_PICKER_RESULT, false) == true

            if (isCustomSelectorResult || isSystemPickerResult) {
                FilePicker.onPictureReturnedFromCustomSelector(result, activity, callbacks)
            } else if (defaultKvStore.openDocumentPhotoPickerPref) {
                onPictureReturnedFromDocuments(result, activity, callbacks)
            } else {
                FilePicker.onPictureReturnedFromGallery(result, activity, callbacks)
            }
        }
    }
