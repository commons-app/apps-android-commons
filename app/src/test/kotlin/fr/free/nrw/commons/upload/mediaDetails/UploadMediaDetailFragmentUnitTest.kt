package fr.free.nrw.commons.upload.mediaDetails

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.AppCompatImageButton
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentTransaction
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import com.github.chrisbanes.photoview.PhotoView
import com.nhaarman.mockitokotlin2.mock
import fr.free.nrw.commons.CameraPosition
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.kvstore.JsonKvStore
import fr.free.nrw.commons.location.LatLng
import fr.free.nrw.commons.locationpicker.LocationPicker
import fr.free.nrw.commons.locationpicker.LocationPickerActivity
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.settings.Prefs
import fr.free.nrw.commons.upload.ImageCoordinates
import fr.free.nrw.commons.upload.UploadActivity
import fr.free.nrw.commons.upload.UploadItem
import fr.free.nrw.commons.upload.UploadMediaDetail
import fr.free.nrw.commons.upload.UploadMediaDetailAdapter
import fr.free.nrw.commons.upload.mediaDetails.UploadMediaDetailFragment.Companion.LAST_LOCATION
import fr.free.nrw.commons.upload.mediaDetails.UploadMediaDetailFragment.Companion.LAST_ZOOM
import fr.free.nrw.commons.upload.mediaDetails.UploadMediaDetailFragment.Companion.PLACE
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers
import org.mockito.Mock
import org.mockito.Mockito
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowActivity
import org.robolectric.shadows.ShadowIntent
import java.io.File
import java.lang.reflect.Method
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class UploadMediaDetailFragmentUnitTest {
    private lateinit var fragment: UploadMediaDetailFragment
    private lateinit var mediaView: UploadMediaDetailView
    private lateinit var fragmentManager: FragmentManager
    private lateinit var context: Context
    private lateinit var layoutInflater: LayoutInflater
    private lateinit var view: View
    private lateinit var runnable: Runnable

    private lateinit var tvTitle: TextView
    private lateinit var tooltip: ImageView
    private lateinit var rvDescriptions: RecyclerView
    private lateinit var btnPrevious: AppCompatButton
    private lateinit var btnNext: AppCompatButton
    private lateinit var btnCopyToSubsequentMedia: AppCompatButton
    private lateinit var photoViewBackgroundImage: PhotoView
    private lateinit var locationStatusLl: LinearLayout
    private lateinit var locationImageView: ImageView
    private lateinit var locationTextView: TextView
    private lateinit var llContainerMediaDetail: LinearLayout
    private lateinit var ibExpandCollapse: AppCompatImageButton

    @Mock
    private lateinit var savedInstanceState: Bundle

    @Mock
    private lateinit var callback: UploadMediaDetailFragment.UploadMediaDetailFragmentCallback

    @Mock
    private lateinit var presenter: UploadMediaDetailsContract.UserActionListener

    @Mock
    private lateinit var uploadMediaDetailAdapter: UploadMediaDetailAdapter

    @Mock
    private lateinit var uploadItem: UploadItem

    @Mock
    private lateinit var mediaUri: Uri

    @Mock
    private lateinit var place: Place

    @Mock
    private lateinit var location: LatLng

    @Mock
    private lateinit var defaultKvStore: JsonKvStore

    @Mock
    private lateinit var imageCoordinates: ImageCoordinates

    private lateinit var activity: UploadActivity

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)

        context = ApplicationProvider.getApplicationContext()
        OkHttpConnectionFactory.CLIENT = createTestClient()

        activity = Robolectric.buildActivity(UploadActivity::class.java).create().get()
        layoutInflater = LayoutInflater.from(activity)

        view =
            LayoutInflater
                .from(activity)
                .inflate(R.layout.fragment_upload_media_detail_fragment, null) as View

        fragment = UploadMediaDetailFragment()
        mediaView = Whitebox.getInternalState(fragment, "mediaView")
        fragmentManager = activity.supportFragmentManager
        val fragmentTransaction: FragmentTransaction = fragmentManager.beginTransaction()
        fragmentTransaction.add(fragment, null)
        fragmentTransaction.commit()

        tvTitle = view.findViewById(R.id.tv_title)
        tooltip = view.findViewById(R.id.tooltip)
        rvDescriptions = view.findViewById(R.id.rv_descriptions)
        btnPrevious = view.findViewById(R.id.btn_previous)
        btnNext = view.findViewById(R.id.btn_next)
        btnCopyToSubsequentMedia = view.findViewById(R.id.btn_copy_subsequent_media)
        photoViewBackgroundImage = view.findViewById(R.id.backgroundImage)
        locationStatusLl = view.findViewById(R.id.ll_location_status)
        locationImageView = view.findViewById(R.id.location_image_view)
        locationTextView = view.findViewById(R.id.location_text_view)
        llContainerMediaDetail = view.findViewById(R.id.ll_container_media_detail)
        ibExpandCollapse = view.findViewById(R.id.ib_expand_collapse)

        Whitebox.setInternalState(fragment, "uploadMediaDetailAdapter", uploadMediaDetailAdapter)
        Whitebox.setInternalState(fragment, "defaultKvStore", defaultKvStore)
        `when`(defaultKvStore.getString("description_language", "")).thenReturn("en")
    }

    @Test
    @Throws(Exception::class)
    fun checkFragmentNotNull() {
        Assert.assertNotNull(fragment)
    }

    @Test
    @Throws(Exception::class)
    fun testOnCreate() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.onCreate(Bundle())
    }

    @Test
    @Throws(Exception::class)
    fun testOnCreateView() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.onCreateView(layoutInflater, null, savedInstanceState)
    }

    @Test
    fun landscapePreviewStartsAtTheTopWithoutStretching() {
        `when`(defaultKvStore.getString(Prefs.DESCRIPTION_LANGUAGE, "")).thenReturn("en")
        fragment.recentLanguagesDao = mock()
        Whitebox.setInternalState(fragment, "voiceInputResultLauncher", mock<ActivityResultLauncher<Intent>>())

        val preview =
            fragment
                .onCreateView(layoutInflater, null, null)
                .findViewById<PhotoView>(R.id.backgroundImage)
        val widthSpec = View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY)
        preview.setImageBitmap(Bitmap.createBitmap(800, 400, Bitmap.Config.ARGB_8888))
        preview.measure(widthSpec, heightSpec)
        preview.layout(0, 0, 400, 600)

        val bounds = checkNotNull(preview.displayRect)
        Assert.assertEquals(0f, bounds.top, 0.01f)
        Assert.assertEquals(200f, bounds.height(), 0.01f)

        preview.setImageBitmap(Bitmap.createBitmap(300, 600, Bitmap.Config.ARGB_8888))
        preview.measure(widthSpec, heightSpec)
        preview.layout(0, 0, 400, 600)

        val tallBounds = checkNotNull(preview.displayRect)
        Assert.assertEquals(50f, tallBounds.left, 0.01f)
        Assert.assertEquals(350f, tallBounds.right, 0.01f)
    }

    @Test
    @Throws(Exception::class)
    fun testOnViewCreated() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Whitebox.setInternalState(fragment, "presenter", presenter)
        fragment.onViewCreated(view, savedInstanceState)
    }

    @Test
    @Throws(Exception::class)
    fun testShowInfoAlert() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val method: Method =
            UploadMediaDetailDialogs::class.java.getDeclaredMethod(
                "showInfoAlert",
                Int::class.java,
                Int::class.java,
            )
        method.isAccessible = true
        method.invoke(mediaView.dialogs, R.string.media_detail_step_title, R.string.media_details_tooltip)
    }

    @Test
    @Throws(Exception::class)
    fun testShowSimilarImageFragment() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val similar: ImageCoordinates = mock()
        fragment.showSimilarImageFragment("original", "possible", similar)
    }

    @Test
    @Throws(Exception::class)
    fun testOnImageProcessed() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        `when`(uploadItem.mediaUri).thenReturn(mediaUri)
        fragment.onImageProcessed(uploadItem)
    }

    @Test
    @Throws(Exception::class)
    fun testOnNearbyPlaceFound() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.onNearbyPlaceFound(uploadItem, place)
    }

    @Test
    @Throws(Exception::class)
    fun testShowProgress() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.showProgress(true)
    }

    @Test
    @Throws(Exception::class)
    fun testOnImageValidationSuccess() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.onImageValidationSuccess()
    }

    @Test
    @Throws(Exception::class)
    fun testOnBecameVisible() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Whitebox.setInternalState(fragment, "presenter", presenter)
        Whitebox.setInternalState(mediaView.metadata, "showNearbyFound", true)
        Whitebox.setInternalState(mediaView.metadata, "nearbyPlace", place)
        Whitebox.setInternalState(mediaView.metadata, "uploadItem", uploadItem)
        val method: Method =
            UploadMediaDetailFragment::class.java.getDeclaredMethod(
                "onBecameVisible",
            )
        method.isAccessible = true
        method.invoke(fragment)
    }

    @Test
    @Throws(Exception::class)
    fun testShowMessageCaseOne() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.showMessage(R.string.add_caption_toast, R.color.color_error)
    }

    @Test
    @Throws(Exception::class)
    fun testShowMessageCaseTwo() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.showMessage("", R.color.color_error)
    }

    @Test
    @Throws(Exception::class)
    fun testShowDuplicatePicturePopupCaseDefault() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.showDuplicatePicturePopup(uploadItem)
    }

    @Test
    @Throws(Exception::class)
    fun testShowDuplicatePicturePopupCaseFalse() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Whitebox.setInternalState(fragment, "defaultKvStore", defaultKvStore)
        Whitebox.setInternalState(fragment, "presenter", presenter)
        `when`(defaultKvStore.getBoolean("showDuplicatePicturePopup", true)).thenReturn(false)
        fragment.showDuplicatePicturePopup(uploadItem)
    }

    @Test
    @Throws(Exception::class)
    fun testShowConnectionErrorPopupForCaptionCheck() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.showConnectionErrorPopupForCaptionCheck()
    }

    @Test
    @Throws(Exception::class)
    fun testShowExternalMap() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        `when`(uploadItem.gpsCoords).thenReturn(imageCoordinates)
        `when`(imageCoordinates.decLatitude).thenReturn(0.0)
        `when`(imageCoordinates.decLongitude).thenReturn(0.0)
        `when`(imageCoordinates.zoomLevel).thenReturn(16.0)
        fragment.showExternalMap(uploadItem)
    }

    @Test
    @Throws(Exception::class)
    fun testOnCameraPositionCallbackOnMapIconClicked() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Mockito.mock(LocationPicker::class.java)
        val intent = Mockito.mock(Intent::class.java)
        val cameraPosition = Mockito.mock(CameraPosition::class.java)
        val latLng = Mockito.mock(LatLng::class.java)

        Whitebox.setInternalState(cameraPosition, "latitude", latLng.latitude)
        Whitebox.setInternalState(cameraPosition, "longitude", latLng.longitude)
        Whitebox.setInternalState(fragment, "fragmentCallback", callback)
        Whitebox.setInternalState(fragment, "presenter", presenter)
        `when`(callback.getIndexInViewFlipper(fragment)).thenReturn(0)
        `when`(presenter.getUploadItem(0)).thenReturn(uploadItem)

        `when`(LocationPicker.getCameraPosition(intent)).thenReturn(cameraPosition)
        `when`(latLng.latitude).thenReturn(0.0)
        `when`(latLng.longitude).thenReturn(0.0)
        `when`(uploadItem.gpsCoords).thenReturn(imageCoordinates)
        val activityResult = ActivityResult(Activity.RESULT_OK, intent)

        val handleResultMethod =
            UploadMediaLocationController::class.java.getDeclaredMethod(
                "onCameraPosition",
                ActivityResult::class.java,
            )
        handleResultMethod.isAccessible = true

        handleResultMethod.invoke(mediaView.locationController, activityResult)
        Mockito.verify(presenter, Mockito.times(0)).getImageQuality(0, location, activity)
    }

    @Test
    @Throws(Exception::class)
    fun testOnCameraPositionCallbackAddLocationDialog() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Mockito.mock(LocationPicker::class.java)
        val intent = Mockito.mock(Intent::class.java)
        val cameraPosition = Mockito.mock(CameraPosition::class.java)
        val latLng = Mockito.mock(LatLng::class.java)

        Whitebox.setInternalState(fragment, "fragmentCallback", callback)
        Whitebox.setInternalState(cameraPosition, "latitude", latLng.latitude)
        Whitebox.setInternalState(cameraPosition, "longitude", latLng.longitude)
        Whitebox.setInternalState(mediaView.locationController, "isMissingLocationDialog", true)
        Whitebox.setInternalState(fragment, "presenter", presenter)
        `when`(callback.getIndexInViewFlipper(fragment)).thenReturn(0)
        `when`(presenter.getUploadItem(0)).thenReturn(uploadItem)

        `when`(LocationPicker.getCameraPosition(intent)).thenReturn(cameraPosition)
        `when`(latLng.latitude).thenReturn(0.0)
        `when`(latLng.longitude).thenReturn(0.0)
        `when`(uploadItem.gpsCoords).thenReturn(imageCoordinates)

        val activityResult = ActivityResult(Activity.RESULT_OK, intent)

        val handleResultMethod =
            UploadMediaLocationController::class.java.getDeclaredMethod(
                "onCameraPosition",
                ActivityResult::class.java,
            )
        handleResultMethod.isAccessible = true

        handleResultMethod.invoke(mediaView.locationController, activityResult)
        Mockito.verify(presenter, Mockito.times(1)).displayLocDialog(0, null, false)
    }

    @Test
    @Throws(Exception::class)
    fun testOnEditActivityResultAppliesEditAfterFragmentIsRecreated() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        // A recreated fragment only knows its position, not the item that was being edited
        Whitebox.setInternalState(fragment, "fragmentCallback", callback)
        Whitebox.setInternalState(fragment, "presenter", presenter)
        Whitebox.setInternalState(fragment, "indexOfFragment", 1)
        `when`(callback.getIndexInViewFlipper(fragment)).thenReturn(1)
        `when`(presenter.getUploadItem(1)).thenReturn(uploadItem)
        val editedPath = "/cache/blurred_1.jpg"

        invokeOnEditActivityResult(editedPath)

        val editedUri = Uri.fromFile(File(editedPath))
        Mockito.verify(uploadItem).setContentAndMediaUri(editedUri)
        Assert.assertEquals(editedUri, Whitebox.getInternalState<Uri?>(mediaView, "editedImageUri"))
        Mockito.verify(callback).changeThumbnail(1, editedPath)
    }

    @Test
    @Throws(Exception::class)
    fun testOnEditActivityResultWithoutUploadItemDoesNotShowEditedImage() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Whitebox.setInternalState(fragment, "fragmentCallback", callback)
        Whitebox.setInternalState(fragment, "presenter", presenter)
        `when`(callback.getIndexInViewFlipper(fragment)).thenReturn(-1)
        `when`(presenter.getUploadItem(-1)).thenReturn(null)

        invokeOnEditActivityResult("/cache/blurred_1.jpg")

        Assert.assertNull(Whitebox.getInternalState<Uri?>(mediaView, "editedImageUri"))
        Mockito
            .verify(callback, Mockito.never())
            .changeThumbnail(ArgumentMatchers.anyInt(), ArgumentMatchers.anyString())
    }

    private fun invokeOnEditActivityResult(editedPath: String) {
        val data = Intent().putExtra("editedImageFilePath", editedPath)
        val handleResultMethod =
            UploadMediaDetailFragment::class.java.getDeclaredMethod(
                "onEditActivityResult",
                ActivityResult::class.java,
            )
        handleResultMethod.isAccessible = true
        handleResultMethod.invoke(fragment, ActivityResult(Activity.RESULT_OK, data))
    }

    @Test
    @Throws(Exception::class)
    fun testUpdateMediaDetails() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.updateMediaDetails(mock())
    }

    /**
     * Refreshing a recreated upload page must enable navigation from its saved primary caption,
     * even before RecyclerView has bound its caption field.
     */
    @Test
    fun testRefreshAfterViewRecreationEnablesNextForSavedCaption() {
        `when`(defaultKvStore.getString(Prefs.DESCRIPTION_LANGUAGE, "")).thenReturn("en")
        fragment.recentLanguagesDao = mock()
        Whitebox.setInternalState(fragment, "voiceInputResultLauncher", mock<ActivityResultLauncher<Intent>>())
        val firstView = fragment.onCreateView(layoutInflater, null, null)
        fragment.onPrimaryCaptionTextChange(true)
        Assert.assertTrue(firstView.findViewById<View>(R.id.btn_next).isEnabled)

        val recreatedView = fragment.onCreateView(layoutInflater, null, null)
        fragment.updateMediaDetails(listOf(UploadMediaDetail(captionText = "Saved caption")))

        Assert.assertTrue(recreatedView.findViewById<View>(R.id.btn_next).isEnabled)
        Assert.assertTrue(recreatedView.findViewById<View>(R.id.btn_copy_subsequent_media).isEnabled)
    }

    /**
     * An empty primary caption must disable navigation even if another language has a caption.
     */
    @Test
    fun testRefreshWithEmptyPrimaryCaptionDisablesNext() {
        `when`(defaultKvStore.getString(Prefs.DESCRIPTION_LANGUAGE, "")).thenReturn("en")
        fragment.recentLanguagesDao = mock()
        Whitebox.setInternalState(fragment, "voiceInputResultLauncher", mock<ActivityResultLauncher<Intent>>())
        val currentView = fragment.onCreateView(layoutInflater, null, null)
        fragment.onPrimaryCaptionTextChange(true)

        fragment.updateMediaDetails(
            listOf(
                UploadMediaDetail(),
                UploadMediaDetail(captionText = "Secondary caption"),
            ),
        )

        Assert.assertFalse(currentView.findViewById<View>(R.id.btn_next).isEnabled)
        Assert.assertFalse(currentView.findViewById<View>(R.id.btn_copy_subsequent_media).isEnabled)
    }

    @Test
    @Throws(Exception::class)
    fun testUpdateMediaDetailsWithCaptionOnlyClearsShowNearbyFound() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Whitebox.setInternalState(mediaView.metadata, "showNearbyFound", true)
        val details = listOf(UploadMediaDetail(captionText = "Sample Caption", descriptionText = ""))
        fragment.updateMediaDetails(details)
        val showNearbyFound: Boolean = Whitebox.getInternalState(mediaView.metadata, "showNearbyFound")
        Assert.assertFalse(showNearbyFound)
    }

    @Test
    @Throws(Exception::class)
    fun testOnBecameVisibleWithCaptionOnlyDoesNotReapplyNearbyPlace() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        UploadActivity.nearbyPopupAnswers = mutableMapOf(place to true)
        Whitebox.setInternalState(fragment, "fragmentCallback", callback)
        Whitebox.setInternalState(fragment, "presenter", presenter)
        Whitebox.setInternalState(mediaView.metadata, "nearbyPlace", place)
        Whitebox.setInternalState(fragment, "indexOfFragment", 1)
        Whitebox.setInternalState(mediaView.metadata, "showNearbyFound", true)

        val details = listOf(UploadMediaDetail(captionText = "Sample Caption", descriptionText = ""))
        `when`(presenter.fetchTitleAndDescription(1)).thenAnswer {
            fragment.updateMediaDetails(details)
        }

        fragment.onBecameVisible()
        Mockito.verify(presenter, Mockito.never()).onUserConfirmedUploadIsOfPlace(
            ArgumentMatchers.any(),
            ArgumentMatchers.anyInt(),
        )
    }

    @Test
    @Throws(Exception::class)
    fun testOnMediaDetailsChangedPersistsAdapterItemsToUploadItem() {
        // Regression test for #6938: a language row added via "+" must be written back into the
        // UploadItem backing this fragment to ensure it gets uploaded
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Whitebox.setInternalState(fragment, "fragmentCallback", callback)
        Whitebox.setInternalState(fragment, "presenter", presenter)
        val itemsWithSecondLanguage =
            mutableListOf(
                UploadMediaDetail(languageCode = "en", captionText = "test"),
                UploadMediaDetail(languageCode = "ja", captionText = "テスト"),
            )
        `when`(uploadMediaDetailAdapter.items).thenReturn(itemsWithSecondLanguage)

        fragment.onMediaDetailsChanged()

        Mockito
            .verify(presenter)
            .setUploadMediaDetails(itemsWithSecondLanguage, 0)
    }

    @Test
    @Throws(Exception::class)
    fun testOnDestroyView() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.onDestroyView()
    }

    @Test
    @Throws(Exception::class)
    fun testOnPrimaryCaptionTextChange() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.onPrimaryCaptionTextChange(false)
    }

    @Test
    @Throws(Exception::class)
    fun testOnButtonCopyTitleDescToSubsequentMedia() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Whitebox.setInternalState(fragment, "presenter", presenter)
        mediaView.metadata.onButtonCopyTitleDescToSubsequentMedia()
    }

    @Test
    @Throws(Exception::class)
    fun testDisplayAddLocationDialog() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        runnable = Runnable { }
        fragment.displayAddLocationDialog(runnable)
    }

    @Test
    @Throws(Exception::class)
    fun testRememberedZoomLevelOnNull() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Whitebox.setInternalState(fragment, "defaultKvStore", defaultKvStore)
        `when`(uploadItem.gpsCoords).thenReturn(null)
        `when`(defaultKvStore.getString(LAST_ZOOM)).thenReturn("13.0")
        fragment.showExternalMap(uploadItem)
        Mockito.verify(uploadItem, Mockito.times(1)).gpsCoords
        Mockito.verify(defaultKvStore, Mockito.times(2)).getString(LAST_ZOOM)
        val shadowActivity: ShadowActivity = shadowOf(activity)
        val startedIntent = shadowActivity.nextStartedActivity
        val shadowIntent: ShadowIntent = shadowOf(startedIntent)
        Assert.assertEquals(shadowIntent.intentClass, LocationPickerActivity::class.java)
    }

    @Test
    @Throws(Exception::class)
    fun testRememberedZoomLevelOnNotNull() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        `when`(uploadItem.gpsCoords).thenReturn(imageCoordinates)
        `when`(imageCoordinates.decLatitude).thenReturn(8.0)
        `when`(imageCoordinates.decLongitude).thenReturn(-8.0)
        `when`(imageCoordinates.zoomLevel).thenReturn(14.0)
        `when`(defaultKvStore.getString(LAST_ZOOM)).thenReturn(null)
        fragment.showExternalMap(uploadItem)
        Mockito.verify(uploadItem.gpsCoords, Mockito.times(1))?.zoomLevel
        val shadowActivity: ShadowActivity = shadowOf(activity)
        val startedIntent = shadowActivity.nextStartedActivity
        val shadowIntent: ShadowIntent = shadowOf(startedIntent)
        Assert.assertEquals(shadowIntent.intentClass, LocationPickerActivity::class.java)
    }

    @Test
    fun testExternalMapOpensAtLastPickedLocationForImageWithoutLocation() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Whitebox.setInternalState(fragment, "defaultKvStore", defaultKvStore)
        `when`(uploadItem.gpsCoords).thenReturn(null)
        `when`(defaultKvStore.getString(LAST_LOCATION)).thenReturn("35.683,139.76")
        fragment.showExternalMap(uploadItem)
        val startedIntent = shadowOf(activity).nextStartedActivity
        val position = LocationPicker.getCameraPosition(startedIntent)!!
        Assert.assertEquals(35.683, position.latitude, 0.0)
        Assert.assertEquals(139.76, position.longitude, 0.0)
    }

    @Test
    fun testExternalMapSendsNoPositionWhenNoLocationWasPickedBefore() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Whitebox.setInternalState(fragment, "defaultKvStore", defaultKvStore)
        `when`(uploadItem.gpsCoords).thenReturn(null)
        `when`(defaultKvStore.getString(LAST_LOCATION)).thenReturn(null)
        fragment.showExternalMap(uploadItem)
        val startedIntent = shadowOf(activity).nextStartedActivity
        Assert.assertNull(LocationPicker.getCameraPosition(startedIntent))
    }

    /** Verifies that location edits preserve precision and do not depend on the device locale. */
    @Test
    fun testLocationControllerRoundsCoordinatesWithNonEnglishLocale() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val coordinates = ImageCoordinates(exif = null, inAppPictureLocation = null)
        `when`(uploadItem.gpsCoords).thenReturn(coordinates)
        fragment.fragmentCallback = callback
        fragment.presenter = presenter
        `when`(callback.getIndexInViewFlipper(fragment)).thenReturn(0)
        `when`(presenter.getUploadItem(0)).thenReturn(uploadItem)
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.FRANCE)
            mediaView.locationController.editLocation("12.3456789", "-45.1234567", 14.0)

            Assert.assertEquals(12.345679, coordinates.decLatitude, 0.0)
            Assert.assertEquals(-45.123457, coordinates.decLongitude, 0.0)
            Assert.assertEquals("12.345679|-45.123457", coordinates.decimalCoords)
            Assert.assertEquals(14.0, coordinates.zoomLevel, 0.0)
            Assert.assertTrue(coordinates.imageCoordsExists)
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    /** Verifies that cancelling the picker leaves coordinates and navigation untouched. */
    @Test
    fun testLocationControllerIgnoresCancelledResult() {
        val coordinates = ImageCoordinates(exif = null, inAppPictureLocation = null)
        coordinates.decLatitude = 12.0
        coordinates.decLongitude = 34.0
        `when`(uploadItem.gpsCoords).thenReturn(coordinates)
        fragment.fragmentCallback = callback
        fragment.presenter = presenter
        `when`(callback.getIndexInViewFlipper(fragment)).thenReturn(0)
        `when`(presenter.getUploadItem(0)).thenReturn(uploadItem)
        fragment.presenter = presenter

        mediaView.locationController.onCameraPosition(ActivityResult(Activity.RESULT_CANCELED, null))

        Assert.assertEquals(12.0, coordinates.decLatitude, 0.0)
        Assert.assertEquals(34.0, coordinates.decLongitude, 0.0)
        Mockito.verifyNoInteractions(presenter)
    }

    /** Verifies that descriptions alone do not hide a nearby place's caption suggestion. */
    @Test
    fun testMetadataControllerRetainsNearbySuggestionForDescriptionOnly() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        fragment.fragmentCallback = callback
        fragment.presenter = presenter
        fragment.indexOfFragment = 1
        UploadActivity.nearbyPopupAnswers = mutableMapOf(place to true)
        mediaView.metadata.onNearbyPlaceFound(uploadItem, place)
        val details = listOf(UploadMediaDetail(captionText = "", descriptionText = "Description only"))

        mediaView.metadata.updateMediaDetails(details)
        mediaView.metadata.onBecameVisible()

        Mockito.verify(uploadMediaDetailAdapter).items = details
        Mockito.verify(presenter).onUserConfirmedUploadIsOfPlace(place, 1)
    }

    /** Verifies initializeFragment sets button states, location label, and JPEG edit alpha. */
    @Test
    fun testInitializeFragmentConfiguresButtonsLocationAndEditAlpha() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        `when`(defaultKvStore.getString(Prefs.DESCRIPTION_LANGUAGE, "")).thenReturn("en")
        fragment.recentLanguagesDao = mock()
        Whitebox.setInternalState(fragment, "voiceInputResultLauncher", mock<ActivityResultLauncher<Intent>>())
        val root = fragment.onCreateView(layoutInflater, null, null)
        fragment.fragmentCallback = callback
        fragment.presenter = presenter
        `when`(callback.totalNumberOfSteps).thenReturn(5)

        val jpegFile: fr.free.nrw.commons.filepicker.UploadableFile = mock()
        `when`(jpegFile.hasLocation()).thenReturn(true)
        `when`(jpegFile.getFilePath()).thenReturn("/tmp/photo.jpg")
        fragment.uploadableFile = jpegFile
        fragment.indexOfFragment = 0

        fragment.initializeFragment()

        Assert.assertFalse(root.findViewById<View>(R.id.btn_previous).isEnabled)
        Assert.assertEquals(
            context.getString(R.string.edit_location),
            root.findViewById<TextView>(R.id.location_text_view).text.toString(),
        )
        Assert.assertEquals(1.0f, root.findViewById<View>(R.id.ll_edit_image).alpha, 0.01f)
        Assert.assertEquals(View.VISIBLE, root.findViewById<View>(R.id.btn_copy_subsequent_media).visibility)
    }

    /** Verifies initializeFragment dims edit button and hides copy button on the last non-JPEG media. */
    @Test
    fun testInitializeFragmentNonJpegLastMediaDisablesEditAlphaAndHidesCopy() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        `when`(defaultKvStore.getString(Prefs.DESCRIPTION_LANGUAGE, "")).thenReturn("en")
        fragment.recentLanguagesDao = mock()
        Whitebox.setInternalState(fragment, "voiceInputResultLauncher", mock<ActivityResultLauncher<Intent>>())
        val root = fragment.onCreateView(layoutInflater, null, null)
        fragment.fragmentCallback = callback
        fragment.presenter = presenter
        `when`(callback.totalNumberOfSteps).thenReturn(5)

        val pngFile: fr.free.nrw.commons.filepicker.UploadableFile = mock()
        `when`(pngFile.hasLocation()).thenReturn(false)
        `when`(pngFile.getFilePath()).thenReturn("/tmp/photo.png")
        fragment.uploadableFile = pngFile
        fragment.indexOfFragment = 1

        fragment.initializeFragment()

        Assert.assertTrue(root.findViewById<View>(R.id.btn_previous).isEnabled)
        Assert.assertEquals(
            context.getString(R.string.add_location),
            root.findViewById<TextView>(R.id.location_text_view).text.toString(),
        )
        Assert.assertEquals(0.5f, root.findViewById<View>(R.id.ll_edit_image).alpha, 0.01f)
        Assert.assertEquals(View.GONE, root.findViewById<View>(R.id.btn_copy_subsequent_media).visibility)
    @Test
    fun testNearbyPlaceSurvivesSaveAndRestore() {
        val nearbyPlace =
            Place("name", "long description", LatLng(12.0, 34.0, 1f), "category", null, "", "", "Q1")
        `when`(uploadMediaDetailAdapter.items).thenReturn(mutableListOf())
        fragment.place = nearbyPlace

        val savedState = Bundle()
        fragment.onSaveInstanceState(savedState)

        Assert.assertNotNull(savedState.getParcelable(PLACE))

        val restoredFragment = UploadMediaDetailFragment()
        Whitebox.setInternalState(restoredFragment, "mSavedFragmentState", savedState)
        fragmentManager.beginTransaction().add(restoredFragment, "restoredFragment").commitNow()

        Assert.assertEquals("Q1", restoredFragment.place?.entityID)
    }
}
