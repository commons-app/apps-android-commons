// Suppressed TooManyFunctions because this is the whole key-value storage API: a getter
// with and without a default and a setter for each supported type, plus contains,
// remove and clearAll.
@file:Suppress("TooManyFunctions")

package fr.free.nrw.commons.kvstore

interface KeyValueStore {
    fun getString(key: String): String?

    fun getBoolean(key: String): Boolean

    fun getLong(key: String): Long

    fun getInt(key: String): Int

    fun getString(
        key: String,
        defaultValue: String?,
    ): String?

    fun getBoolean(
        key: String,
        defaultValue: Boolean,
    ): Boolean

    fun getLong(
        key: String,
        defaultValue: Long,
    ): Long

    fun getInt(
        key: String,
        defaultValue: Int,
    ): Int

    fun putString(
        key: String,
        value: String,
    )

    fun putBoolean(
        key: String,
        value: Boolean,
    )

    fun putLong(
        key: String,
        value: Long,
    )

    fun putInt(
        key: String,
        value: Int,
    )

    fun contains(key: String): Boolean

    fun remove(key: String)

    fun clearAll()
}

object PreferenceKeys {
    const val AUTHOR_NAME = "authorName"
    const val DISPLAY_DELETION_BUTTON = "displayDeletionButton"
    const val DISPLAY_LOCATION_PERMISSION_FOR_CARD_VIEW = "displayLocationPermissionForCardView"
    const val DISPLAY_NEARBY_CARD_VIEW = "displayNearbyCardView"
    const val DO_NOT_ASK_FOR_LOCATION_PERMISSION = "doNotAskForLocationPermission"
    const val FIRST_EDIT_DEPICT = "first_edit_depict"
    const val FIRST_RUN = "firstrun"
    const val HAS_ALREADY_LAUNCHED_BIG_MULTIUPLOAD = "hasAlreadyLaunchedBigMultiupload"
    const val HAS_ALREADY_LAUNCHED_CATEGORIES_DIALOG = "hasAlreadyLaunchedCategoriesDialog"
    const val HAS_USER_MANUALLY_REMOVED_LOCATION = "has_user_manually_removed_location"
    const val IN_APP_CAMERA_FIRST_RUN = "inAppCameraFirstRun"
    const val IN_APP_CAMERA_LOCATION_PREF = "inAppCameraLocationPref"
    const val IS_ANY_IMAGE_CANCELLED = "IsAnyImageCancelled"
    const val IS_USER_LOGGED_IN = "isUserLoggedIn"
    const val LAST_LOCATION = "LastLocation"
    const val LAST_OPENED_NEARBY = "last_opened_nearby"
    const val LOGIN_SKIPPED = "login_skipped"
    const val OPEN_DOCUMENT_PHOTO_PICKER_PREF = "openDocumentPhotoPickerPref"
    const val PICTURE_HAS_CORRECT_LOCATION = "Picture_Has_Correct_Location"
    const val REVERT_COUNT = "revertCount"
    const val SHOW_DUPLICATE_PICTURE_POPUP = "showDuplicatePicturePopup"
    const val UPLOAD_COUNT = "uploadCount"
    const val USE_AUTHOR_NAME = "useAuthorName"
    const val USE_CUSTOM_PICKER_PREF = "useCustomPickerPref"
    const val USE_EXTERNAL_STORAGE = "useExternalStorage"
    const val USER_ACHIEVEMENTS_LEVEL = "userAchievementsLevel"
}

var KeyValueStore.authorName: String
    get() = getString(PreferenceKeys.AUTHOR_NAME, "") ?: ""
    set(value) = putString(PreferenceKeys.AUTHOR_NAME, value)

var KeyValueStore.displayDeletionButton: Boolean
    get() = getBoolean(PreferenceKeys.DISPLAY_DELETION_BUTTON, false)
    set(value) = putBoolean(PreferenceKeys.DISPLAY_DELETION_BUTTON, value)

var KeyValueStore.displayLocationPermissionForCardView: Boolean
    get() = getBoolean(PreferenceKeys.DISPLAY_LOCATION_PERMISSION_FOR_CARD_VIEW, true)
    set(value) = putBoolean(PreferenceKeys.DISPLAY_LOCATION_PERMISSION_FOR_CARD_VIEW, value)

var KeyValueStore.displayNearbyCardView: Boolean
    get() = getBoolean(PreferenceKeys.DISPLAY_NEARBY_CARD_VIEW, true)
    set(value) = putBoolean(PreferenceKeys.DISPLAY_NEARBY_CARD_VIEW, value)

var KeyValueStore.doNotAskForLocationPermission: Boolean
    get() = getBoolean(PreferenceKeys.DO_NOT_ASK_FOR_LOCATION_PERMISSION, false)
    set(value) = putBoolean(PreferenceKeys.DO_NOT_ASK_FOR_LOCATION_PERMISSION, value)

var KeyValueStore.firstEditDepict: Boolean
    get() = getBoolean(PreferenceKeys.FIRST_EDIT_DEPICT, false)
    set(value) = putBoolean(PreferenceKeys.FIRST_EDIT_DEPICT, value)

var KeyValueStore.firstRun: Boolean
    get() = getBoolean(PreferenceKeys.FIRST_RUN, true)
    set(value) = putBoolean(PreferenceKeys.FIRST_RUN, value)

var KeyValueStore.hasAlreadyLaunchedBigMultiupload: Boolean
    get() = getBoolean(PreferenceKeys.HAS_ALREADY_LAUNCHED_BIG_MULTIUPLOAD, false)
    set(value) = putBoolean(PreferenceKeys.HAS_ALREADY_LAUNCHED_BIG_MULTIUPLOAD, value)

var KeyValueStore.hasAlreadyLaunchedCategoriesDialog: Boolean
    get() = getBoolean(PreferenceKeys.HAS_ALREADY_LAUNCHED_CATEGORIES_DIALOG, false)
    set(value) = putBoolean(PreferenceKeys.HAS_ALREADY_LAUNCHED_CATEGORIES_DIALOG, value)

var KeyValueStore.hasUserManuallyRemovedLocation: Boolean
    get() = getBoolean(PreferenceKeys.HAS_USER_MANUALLY_REMOVED_LOCATION, false)
    set(value) = putBoolean(PreferenceKeys.HAS_USER_MANUALLY_REMOVED_LOCATION, value)

var KeyValueStore.inAppCameraFirstRun: Boolean
    get() = getBoolean(PreferenceKeys.IN_APP_CAMERA_FIRST_RUN, false)
    set(value) = putBoolean(PreferenceKeys.IN_APP_CAMERA_FIRST_RUN, value)

var KeyValueStore.inAppCameraLocationPref: Boolean
    get() = getBoolean(PreferenceKeys.IN_APP_CAMERA_LOCATION_PREF, false)
    set(value) = putBoolean(PreferenceKeys.IN_APP_CAMERA_LOCATION_PREF, value)

var KeyValueStore.isAnyImageCancelled: Boolean
    get() = getBoolean(PreferenceKeys.IS_ANY_IMAGE_CANCELLED, false)
    set(value) = putBoolean(PreferenceKeys.IS_ANY_IMAGE_CANCELLED, value)

var KeyValueStore.isUserLoggedIn: Boolean
    get() = getBoolean(PreferenceKeys.IS_USER_LOGGED_IN, false)
    set(value) = putBoolean(PreferenceKeys.IS_USER_LOGGED_IN, value)

var KeyValueStore.lastLocation: String?
    get() = getString(PreferenceKeys.LAST_LOCATION)
    set(value) {
        if (value == null) {
            remove(PreferenceKeys.LAST_LOCATION)
        } else {
            putString(PreferenceKeys.LAST_LOCATION, value)
        }
    }

var KeyValueStore.lastOpenedNearby: Boolean
    get() = getBoolean(PreferenceKeys.LAST_OPENED_NEARBY, false)
    set(value) = putBoolean(PreferenceKeys.LAST_OPENED_NEARBY, value)

var KeyValueStore.loginSkipped: Boolean
    get() = getBoolean(PreferenceKeys.LOGIN_SKIPPED, false)
    set(value) = putBoolean(PreferenceKeys.LOGIN_SKIPPED, value)

var KeyValueStore.useCustomPickerPref: Boolean
    get() = getBoolean(PreferenceKeys.USE_CUSTOM_PICKER_PREF, true)
    set(value) = putBoolean(PreferenceKeys.USE_CUSTOM_PICKER_PREF, value)
var KeyValueStore.openDocumentPhotoPickerPref: Boolean
    get() = getBoolean(PreferenceKeys.OPEN_DOCUMENT_PHOTO_PICKER_PREF, true)
    set(value) = putBoolean(PreferenceKeys.OPEN_DOCUMENT_PHOTO_PICKER_PREF, value)

var KeyValueStore.pictureHasCorrectLocation: Boolean
    get() = getBoolean(PreferenceKeys.PICTURE_HAS_CORRECT_LOCATION, true)
    set(value) = putBoolean(PreferenceKeys.PICTURE_HAS_CORRECT_LOCATION, value)

var KeyValueStore.revertCount: Int
    get() = getInt(PreferenceKeys.REVERT_COUNT, 0)
    set(value) = putInt(PreferenceKeys.REVERT_COUNT, value)

var KeyValueStore.showDuplicatePicturePopup: Boolean
    get() = getBoolean(PreferenceKeys.SHOW_DUPLICATE_PICTURE_POPUP, true)
    set(value) = putBoolean(PreferenceKeys.SHOW_DUPLICATE_PICTURE_POPUP, value)

var KeyValueStore.uploadCount: Int
    get() = getInt(PreferenceKeys.UPLOAD_COUNT, 0)
    set(value) = putInt(PreferenceKeys.UPLOAD_COUNT, value)

var KeyValueStore.useAuthorName: Boolean
    get() = getBoolean(PreferenceKeys.USE_AUTHOR_NAME, false)
    set(value) = putBoolean(PreferenceKeys.USE_AUTHOR_NAME, value)

var KeyValueStore.useExternalStorage: Boolean
    get() = getBoolean(PreferenceKeys.USE_EXTERNAL_STORAGE, true)
    set(value) = putBoolean(PreferenceKeys.USE_EXTERNAL_STORAGE, value)

var KeyValueStore.userAchievementsLevel: String
    get() = getString(PreferenceKeys.USER_ACHIEVEMENTS_LEVEL, "0") ?: "0"
    set(value) = putString(PreferenceKeys.USER_ACHIEVEMENTS_LEVEL, value)
