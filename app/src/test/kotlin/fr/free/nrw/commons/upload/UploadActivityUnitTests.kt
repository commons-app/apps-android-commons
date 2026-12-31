package fr.free.nrw.commons.upload

import android.Manifest
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.R
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.contributions.ContributionController
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.customselector.helper.CustomSelectorConstants.MAX_IMAGE_COUNT
import fr.free.nrw.commons.filepicker.Constants.RequestCodes
import fr.free.nrw.commons.filepicker.ExternalImagesResult
import fr.free.nrw.commons.filepicker.FakeSharedFilesProvider
import fr.free.nrw.commons.filepicker.UploadableFile
import fr.free.nrw.commons.nearby.Place
import fr.free.nrw.commons.upload.categories.UploadCategoriesFragment
import fr.free.nrw.commons.upload.license.MediaLicenseFragment
import fr.free.nrw.commons.upload.mediaDetails.UploadMediaDetailFragment
import fr.free.nrw.commons.upload.mediaDetails.UploadMediaDetailsContract
import fr.free.nrw.commons.upload.mediaDetails.UploadMediaPresenter
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyBoolean
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mock
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast
import java.io.File
import java.lang.reflect.Method

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class UploadActivityUnitTests {
    private lateinit var activity: UploadActivity
    private lateinit var uploadView: UploadActivityView
    private lateinit var context: Context

    @Mock
    private lateinit var uploadBaseFragment: UploadBaseFragment

    @Mock
    private lateinit var uploadableFile: UploadableFile

    @Mock
    private lateinit var presenter: UploadContract.UserActionListener

    @Mock
    private lateinit var contributionController: ContributionController

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        OkHttpConnectionFactory.CLIENT = createTestClient()
        val intent = Intent()
        val list = ArrayList<UploadableFile>()
        list.add(uploadableFile)
        intent.putParcelableArrayListExtra(UploadActivity.EXTRA_FILES, list)
        activity = Robolectric.buildActivity(UploadActivity::class.java, intent).create().get()
        uploadView = Whitebox.getInternalState(activity, "uploadView")
        context = ApplicationProvider.getApplicationContext()

        Whitebox.setInternalState(uploadView, "fragments", mutableListOf(uploadBaseFragment))
        Whitebox.setInternalState(activity, "presenter", presenter)
        Whitebox.setInternalState(activity, "contributionController", contributionController)

        val config: Configuration = Configuration.Builder().build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)
    }

    @Test
    @Throws(Exception::class)
    fun checkActivityNotNull() {
        Assert.assertNotNull(activity)
    }

    @Test
    @Throws(Exception::class)
    fun testIsLoggedIn() {
        activity.isLoggedIn()
    }

    @Test
    @Throws(Exception::class)
    fun testOnResume() {
        val method: Method =
            UploadActivity::class.java.getDeclaredMethod(
                "onResume",
            )
        method.isAccessible = true
        method.invoke(activity)
    }

    @Test
    @Throws(Exception::class)
    fun testOnStop() {
        val method: Method =
            UploadActivity::class.java.getDeclaredMethod(
                "onStop",
            )
        method.isAccessible = true
        method.invoke(activity)
    }

    @Test
    @Throws(Exception::class)
    fun testShowProgressCaseTrue() {
        activity.showProgress(true)
    }

    @Test
    @Throws(Exception::class)
    fun testShowProgressCaseFalse() {
        activity.showProgress(false)
    }

    @Test
    @Throws(Exception::class)
    fun testGetIndexInViewFlipper() {
        activity.getIndexInViewFlipper(uploadBaseFragment)
    }

    @Test
    @Throws(Exception::class)
    fun testGetTotalNumberOfSteps() {
        activity.totalNumberOfSteps
    }

    @Test
    @Throws(Exception::class)
    fun testIsWLMUpload() {
        activity.isWLMUpload
    }

    @Test
    @Throws(Exception::class)
    fun testShowMessage() {
        activity.showMessage(R.string.uploading_started)
    }

    @Test
    @Throws(Exception::class)
    fun testGetUploadableFiles() {
        activity.getUploadableFiles()
    }

    @Test
    @Throws(Exception::class)
    fun testShowHideTopCard() {
        activity.showHideTopCard(true)
    }

    @Test
    @Throws(Exception::class)
    fun testOnUploadMediaDeleted() {
        Whitebox.setInternalState(uploadView, "uploadableFiles", mutableListOf(uploadableFile))
        activity.onUploadMediaDeleted(0)
    }

    @Test
    fun testHasNonImageFiles() {
        val picture = mock(UploadableFile::class.java)
        val audio = mock(UploadableFile::class.java)
        `when`(picture.getMimeType(activity)).thenReturn("image/jpeg")
        `when`(audio.getMimeType(activity)).thenReturn("audio/ogg")

        uploadView.uploadableFiles = mutableListOf(picture)
        Assert.assertFalse(activity.hasNonImageFiles)

        uploadView.uploadableFiles = mutableListOf(picture, audio)
        Assert.assertTrue(activity.hasNonImageFiles)
    }

    @Test
    fun testMultiUploadNoteSaysFilesForAudio() {
        val audio = mock(UploadableFile::class.java)
        `when`(audio.getMimeType(activity)).thenReturn("audio/ogg")
        uploadView.uploadableFiles = mutableListOf(audio, audio)

        uploadView.dialogs.showAlertDialogForCategories()
        shadowOf(Looper.getMainLooper()).idle()

        val dialog = ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        Assert.assertEquals(
            activity.getString(R.string.multiple_files_depiction_file),
            dialog.findViewById<TextView>(android.R.id.message)?.text.toString(),
        )
        UploadMediaPresenter.isCategoriesDialogShowing = false
    }

    /** The battery note only exists on Android 6 and newer */
    @Test
    @Config(sdk = [33])
    fun testBatteryNoteSaysFilesForAudio() {
        val audio = mock(UploadableFile::class.java)
        `when`(audio.getMimeType(activity)).thenReturn("audio/ogg")
        uploadView.uploadableFiles = mutableListOf(audio, audio, audio, audio)

        uploadView.dialogs.showAlertForBattery()
        shadowOf(Looper.getMainLooper()).idle()

        Assert.assertEquals(
            activity.getString(R.string.suggest_unrestricted_mode_file),
            shadowOf(ShadowAlertDialog.getLatestAlertDialog()).message.toString(),
        )
        UploadMediaPresenter.isBatteryDialogShowing = false
    }

    @Test
    fun testUploadLimitMessageSaysImagesForPictures() {
        val files = (0..MAX_IMAGE_COUNT).map { UploadableFile(File("image$it.jpg")) }

        uploadView.input.limitToMaxImageCount(files)
        shadowOf(Looper.getMainLooper()).idle()

        Assert.assertEquals(
            activity.getString(R.string.upload_limit_exceeded, MAX_IMAGE_COUNT),
            ShadowToast.getTextOfLatestToast(),
        )
    }

    @Test
    fun testUploadLimitMessageSaysFilesForAudio() {
        val audio = mock(UploadableFile::class.java)
        `when`(audio.getMimeType(activity)).thenReturn("audio/ogg")
        val files = (1..MAX_IMAGE_COUNT).map { UploadableFile(File("image$it.jpg")) } + audio

        uploadView.input.limitToMaxImageCount(files)
        shadowOf(Looper.getMainLooper()).idle()

        Assert.assertEquals(
            activity.getString(R.string.upload_limit_exceeded_file, MAX_IMAGE_COUNT),
            ShadowToast.getTextOfLatestToast(),
        )
    }

    @Test
    @Throws(Exception::class)
    fun testUpdateTopCardTitle() {
        activity.updateTopCardTitle()
    }

    @Test
    @Throws(Exception::class)
    fun testMakeUploadRequest() {
        activity.makeUploadRequest()
    }

    @Test
    @Throws(Exception::class)
    fun testReceiveSharedItems() {
        val method: Method =
            UploadStepSetup::class.java.getDeclaredMethod(
                "receiveSharedItems",
            )
        method.isAccessible = true
        method.invoke(uploadView.steps)
    }

    @Test
    @Throws(Exception::class)
    fun testReceiveExternalSharedItems() {
        `when`(contributionController.handleExternalImagesPicked(activity, activity.intent))
            .thenReturn(ExternalImagesResult(emptyList(), 0))
        val method: Method =
            UploadInputController::class.java.getDeclaredMethod(
                "receiveExternalSharedItems",
            )
        method.isAccessible = true
        method.invoke(uploadView.input)
    }

    @Test
    @Throws(Exception::class)
    fun testUnsupportedFormatDialogShownWhenAllSharedFilesWereSkipped() {
        `when`(contributionController.handleExternalImagesPicked(activity, activity.intent))
            .thenReturn(ExternalImagesResult(emptyList(), 2))

        receiveExternalAndSharedItems()

        Assert.assertEquals(
            activity.getString(R.string.unsupported_format_title),
            shadowOf(ShadowAlertDialog.getLatestAlertDialog()).title.toString(),
        )
    }

    @Test
    @Throws(Exception::class)
    fun testSkippedFilesDialogShownWhenSomeSharedFilesWereSkipped() {
        Robolectric.setupContentProvider(FakeSharedFilesProvider::class.java, FakeSharedFilesProvider.AUTHORITY)
        val jpeg = UploadableFile(FakeSharedFilesProvider.uriFor("PXL_1.jpg"), File("PXL_1.jpg"))
        `when`(contributionController.handleExternalImagesPicked(activity, activity.intent))
            .thenReturn(ExternalImagesResult(listOf(jpeg), 1))

        receiveExternalAndSharedItems()

        Assert.assertEquals(
            activity.getString(R.string.unsupported_files_skipped_title),
            shadowOf(ShadowAlertDialog.getLatestAlertDialog()).title.toString(),
        )
    }

    @Test
    fun testTooLargeDialogShownAndUploadContinuesWhenSomeSharedFilesAreTooLarge() {
        Robolectric.setupContentProvider(FakeSharedFilesProvider::class.java, FakeSharedFilesProvider.AUTHORITY)
        val jpeg = UploadableFile(FakeSharedFilesProvider.uriFor("PXL_1.jpg"), File("PXL_1.jpg"))
        `when`(contributionController.handleExternalImagesPicked(activity, activity.intent))
            .thenReturn(ExternalImagesResult(listOf(jpeg), 0, 1))

        receiveExternalAndSharedItems()

        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        Assert.assertEquals(
            activity.getString(R.string.upload_file_too_large_title),
            shadowOf(dialog).title.toString(),
        )
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        Assert.assertFalse(activity.isFinishing)
        Assert.assertEquals(listOf(jpeg), uploadView.uploadableFiles)
    }

    @Test
    fun testUploadScreenClosesWhenAllSharedFilesAreTooLarge() {
        `when`(contributionController.handleExternalImagesPicked(activity, activity.intent))
            .thenReturn(ExternalImagesResult(emptyList(), 0, 2))

        receiveExternalAndSharedItems()

        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        Assert.assertEquals(
            activity.getString(R.string.upload_file_too_large_title),
            shadowOf(dialog).title.toString(),
        )
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        Assert.assertTrue(activity.isFinishing)
    }

    @Test
    fun testMp4DialogShownAndUploadContinuesWhenSomeSharedFilesAreMp4() {
        Robolectric.setupContentProvider(FakeSharedFilesProvider::class.java, FakeSharedFilesProvider.AUTHORITY)
        val jpeg = UploadableFile(FakeSharedFilesProvider.uriFor("PXL_1.jpg"), File("PXL_1.jpg"))
        `when`(contributionController.handleExternalImagesPicked(activity, activity.intent))
            .thenReturn(ExternalImagesResult(listOf(jpeg), 0, mp4Count = 1))

        receiveExternalAndSharedItems()

        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        Assert.assertEquals(
            activity.getString(R.string.upload_mp4_not_accepted_title),
            shadowOf(dialog).title.toString(),
        )
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        Assert.assertFalse(activity.isFinishing)
        Assert.assertEquals(listOf(jpeg), uploadView.uploadableFiles)
    }

    @Test
    fun testUploadScreenClosesWhenAllSharedFilesAreMp4() {
        `when`(contributionController.handleExternalImagesPicked(activity, activity.intent))
            .thenReturn(ExternalImagesResult(emptyList(), 0, mp4Count = 2))

        receiveExternalAndSharedItems()

        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        Assert.assertEquals(
            activity.getString(R.string.upload_mp4_not_accepted_title),
            shadowOf(dialog).title.toString(),
        )
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        Assert.assertTrue(activity.isFinishing)
    }

    @Test
    fun testTooLargeDialogThenMp4DialogWhenSharedFilesAreBoth() {
        `when`(contributionController.handleExternalImagesPicked(activity, activity.intent))
            .thenReturn(ExternalImagesResult(emptyList(), 0, tooLargeCount = 1, mp4Count = 1))

        receiveExternalAndSharedItems()

        val tooLargeDialog = ShadowAlertDialog.getLatestAlertDialog()
        Assert.assertEquals(
            activity.getString(R.string.upload_file_too_large_title),
            shadowOf(tooLargeDialog).title.toString(),
        )
        tooLargeDialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        Assert.assertFalse(activity.isFinishing)

        val mp4Dialog = ShadowAlertDialog.getLatestAlertDialog()
        Assert.assertEquals(
            activity.getString(R.string.upload_mp4_not_accepted_title),
            shadowOf(mp4Dialog).title.toString(),
        )
        mp4Dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        Assert.assertTrue(activity.isFinishing)
    }

    @Test
    fun needsMediaLocationPermissionIsFalseBeforeAndroid10() {
        Assert.assertFalse(uploadView.input.needsMediaLocationPermission())
    }

    @Test
    @Config(sdk = [33])
    fun needsMediaLocationPermissionIsTrueWithoutThePermission() {
        Assert.assertTrue(uploadView.input.needsMediaLocationPermission())
    }

    @Test
    @Config(sdk = [33])
    fun needsMediaLocationPermissionIsFalseWithThePermission() {
        shadowOf(activity.application).grantPermissions(Manifest.permission.ACCESS_MEDIA_LOCATION)

        Assert.assertFalse(uploadView.input.needsMediaLocationPermission())
    }

    @Test
    @Config(sdk = [33])
    fun sharedItemsAreReceivedRightAwayWhenMediaLocationIsGranted() {
        shadowOf(activity.application).grantPermissions(Manifest.permission.ACCESS_MEDIA_LOCATION)
        activity.intent = Intent(Intent.ACTION_SEND)
        `when`(contributionController.handleExternalImagesPicked(activity, activity.intent))
            .thenReturn(ExternalImagesResult(emptyList(), 0))

        uploadView.input.checkStoragePermissions()

        verify(contributionController).handleExternalImagesPicked(activity, activity.intent)
    }

    private fun receiveExternalAndSharedItems() {
        uploadView.input.receiveExternalSharedItems()
        uploadView.steps.receiveSharedItems()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    @Throws(Exception::class)
    fun testReceiveInternalSharedItems() {
        val method: Method =
            UploadInputController::class.java.getDeclaredMethod(
                "receiveInternalSharedItems",
            )
        method.isAccessible = true
        method.invoke(uploadView.input)
    }

    @Test
    @Throws(Exception::class)
    fun testGetIsMultipleFilesSelected() {
        activity.isMultipleFilesSelected
    }

    @Test
    @Throws(Exception::class)
    fun testResetDirectPrefs() {
        activity.resetDirectPrefs()
    }

    @Test
    @Throws(Exception::class)
    fun testHandleNullMedia() {
        val method: Method =
            UploadInputController::class.java.getDeclaredMethod(
                "handleNullMedia",
            )
        method.isAccessible = true
        method.invoke(uploadView.input)
    }

    @Test
    @Throws(Exception::class)
    fun testOnNextButtonClicked() {
        activity.onNextButtonClicked(-1)
    }

    @Test
    @Throws(Exception::class)
    fun testOnNextButtonClickedCaseFalse() {
        activity.onNextButtonClicked(0)
    }

    @Test
    @Throws(Exception::class)
    fun testOnPreviousButtonClicked() {
        activity.onPreviousButtonClicked(1)
    }

    @Test
    @Throws(Exception::class)
    fun testOnDestroy() {
        Whitebox.setInternalState(
            uploadView,
            "mediaLicenseFragment",
            mock(MediaLicenseFragment::class.java),
        )
        Whitebox.setInternalState(
            uploadView,
            "uploadCategoriesFragment",
            mock(
                UploadCategoriesFragment::class.java,
            ),
        )
        val method: Method =
            UploadActivity::class.java.getDeclaredMethod(
                "onDestroy",
            )
        method.isAccessible = true
        method.invoke(activity)
    }

    /** Verifies that the extracted input controller preserves selection order at the upload limit. */
    @Test
    fun testInputControllerLimitsFilesInSelectionOrder() {
        val files = (0..MAX_IMAGE_COUNT).map { UploadableFile(File("image$it.jpg")) }

        val limited = uploadView.input.limitToMaxImageCount(files)

        Assert.assertEquals(files.take(MAX_IMAGE_COUNT), limited)
        Assert.assertEquals(MAX_IMAGE_COUNT + 1, files.size)
    }

    /** Verifies that a small selection is copied without dropping any files. */
    @Test
    fun testInputControllerKeepsFilesBelowLimit() {
        val files = mutableListOf(uploadableFile)
        val limited = uploadView.input.limitToMaxImageCount(files)

        limited.clear()

        Assert.assertEquals(listOf(uploadableFile), files)
    }

    /** Verifies that internal selection metadata remains visible through the activity. */
    @Test
    fun testInputControllerReadsMultipleFiles() {
        val files = arrayListOf(UploadableFile(File("one.jpg")), UploadableFile(File("two.jpg")))
        activity.intent.putParcelableArrayListExtra(UploadActivity.EXTRA_FILES, files)

        uploadView.input.receiveInternalSharedItems()

        Assert.assertEquals(files, activity.getUploadableFiles())
        Assert.assertTrue(activity.isMultipleFilesSelected)
    }

    /** Verifies that deleting an image removes only its file and page. */
    @Test
    fun testViewRemovesDeletedFileAndPage() {
        val remainingFile = UploadableFile(File("remaining.jpg"))
        val remainingPage = mock(UploadBaseFragment::class.java)
        uploadView.uploadableFiles = mutableListOf(uploadableFile, remainingFile)
        uploadView.fragments = mutableListOf(uploadBaseFragment, remainingPage)

        activity.onUploadMediaDeleted(0)

        Assert.assertEquals(listOf(remainingFile), activity.getUploadableFiles())
        Assert.assertEquals(listOf(remainingPage), uploadView.fragments)
        Assert.assertEquals(View.GONE, activity.binding.llContainerTopCard.visibility)
    }

    /** Verifies that navigation submits the upload from the final step. */
    @Test
    fun testNavigationSubmitsFromFinalStep() {
        uploadView.navigation.onNextButtonClicked(0)

        verify(presenter).handleSubmit()
    }

    /** Verifies that expanding the title toggles both the strip and the arrow. */
    @Test
    fun testNavigationTogglesThumbnailStrip() {
        uploadView.isTitleExpanded = true
        val originalRotation = activity.binding.ibToggleTopCard.rotation

        uploadView.navigation.onRlContainerTitleClicked()
        Assert.assertEquals(View.GONE, activity.binding.rvThumbnails.visibility)
        Assert.assertFalse(uploadView.isTitleExpanded)

        uploadView.navigation.onRlContainerTitleClicked()
        Assert.assertEquals(View.VISIBLE, activity.binding.rvThumbnails.visibility)
        Assert.assertTrue(uploadView.isTitleExpanded)
        Assert.assertEquals(originalRotation + 360, activity.binding.ibToggleTopCard.rotation, 0f)
    }

    /** Verifies that closing the delegated view reaches the Android activity implementation. */
    @Test
    fun testViewFinishClosesActivity() {
        uploadView.finish()

        Assert.assertTrue(activity.isFinishing)
    }

    /** Verifies that recreation reattaches existing pages instead of duplicating them. */
    @Test
    fun testStepSetupReattachesSavedPages() {
        Robolectric.setupContentProvider(FakeSharedFilesProvider::class.java, FakeSharedFilesProvider.AUTHORITY)
        val jpeg = UploadableFile(FakeSharedFilesProvider.uriFor("saved.jpg"), File("saved.jpg"))
        val savedMedia = mock(UploadMediaDetailFragment::class.java)
        val savedPages =
            mutableListOf<UploadBaseFragment>(
                savedMedia,
                mock(UploadBaseFragment::class.java),
                mock(UploadBaseFragment::class.java),
                mock(UploadBaseFragment::class.java),
            )
        uploadView.uploadableFiles = mutableListOf(jpeg)
        uploadView.fragments = savedPages
        uploadView.isFragmentsSaved = true

        uploadView.steps.receiveSharedItems()

        Assert.assertSame(savedPages, uploadView.fragments)
        Assert.assertEquals(4, activity.totalNumberOfSteps)
        verify(savedMedia).fragmentCallback =
            any(UploadMediaDetailFragment.UploadMediaDetailFragmentCallback::class.java)
        verify(savedPages[1]).callback = any(UploadBaseFragment.Callback::class.java)
        verify(savedMedia).initializeFragment()
    }

    @Test
    fun testStepSetupRestoresNearbyPlaceOnSavedPages() {
        Robolectric.setupContentProvider(FakeSharedFilesProvider::class.java, FakeSharedFilesProvider.AUTHORITY)
        val jpeg = UploadableFile(FakeSharedFilesProvider.uriFor("saved.jpg"), File("saved.jpg"))
        val savedMedia = mock(UploadMediaDetailFragment::class.java)
        val savedPages =
            mutableListOf<UploadBaseFragment>(
                savedMedia,
                mock(UploadBaseFragment::class.java),
                mock(UploadBaseFragment::class.java),
                mock(UploadBaseFragment::class.java),
            )
        val nearbyPlace = mock(Place::class.java)
        uploadView.uploadableFiles = mutableListOf(jpeg)
        uploadView.fragments = savedPages
        uploadView.isFragmentsSaved = true
        uploadView.place = nearbyPlace

        uploadView.steps.receiveSharedItems()

        verify(savedMedia).place = nearbyPlace
        verify(savedMedia).initializeFragment()
    }

    @Test
    fun testThumbnailTapValidatesCurrentFileBeforeNavigating() {
        val media0 = mock(UploadMediaDetailFragment::class.java)
        val media1 = mock(UploadMediaDetailFragment::class.java)
        val media2 = mock(UploadMediaDetailFragment::class.java)
        val media2Presenter = mock(UploadMediaDetailsContract.UserActionListener::class.java)
        `when`(media2.hasPrimaryCaption).thenReturn(true)
        `when`(media2.presenter).thenReturn(media2Presenter)
        `when`(media2.indexOfFragment).thenReturn(2)
        uploadView.uploadableFiles =
            mutableListOf(
                UploadableFile(File("one.jpg")),
                UploadableFile(File("two.jpg")),
                UploadableFile(File("three.jpg")),
            )
        uploadView.fragments = mutableListOf(media0, media1, media2)
        uploadView.currentSelectedPosition = 2
        uploadView.thumbnailsAdapter?.furthestReachedPosition = 2

        uploadView.navigation.onThumbnailClicked(0)
        verify(media2Presenter).displayLocDialog(2, null, false)
        Assert.assertEquals(0, uploadView.navigation.pendingThumbnailTargetPosition)

        uploadView.navigation.onNextButtonClicked(2)
        Assert.assertEquals(0, activity.binding.vpUpload.currentItem)
        Assert.assertNull(uploadView.navigation.pendingThumbnailTargetPosition)
        verify(media0).onBecameVisible()
    }

    @Test
    fun testThumbnailTapSkipsValidationWhenCurrentFileHasNoCaption() {
        val media0 = mock(UploadMediaDetailFragment::class.java)
        val media1 = mock(UploadMediaDetailFragment::class.java)
        val media2 = mock(UploadMediaDetailFragment::class.java)
        val media2Presenter = mock(UploadMediaDetailsContract.UserActionListener::class.java)
        `when`(media2.hasPrimaryCaption).thenReturn(false)
        `when`(media2.presenter).thenReturn(media2Presenter)
        `when`(media2.indexOfFragment).thenReturn(2)

        uploadView.uploadableFiles =
            mutableListOf(
                UploadableFile(File("one.jpg")),
                UploadableFile(File("two.jpg")),
                UploadableFile(File("three.jpg")),
            )
        uploadView.fragments = mutableListOf(media0, media1, media2)
        uploadView.currentSelectedPosition = 2
        uploadView.thumbnailsAdapter?.furthestReachedPosition = 2

        uploadView.navigation.onThumbnailClicked(0)
        verify(media2Presenter, never()).displayLocDialog(anyInt(), any(), anyBoolean())
        Assert.assertEquals(0, activity.binding.vpUpload.currentItem)
        Assert.assertNull(uploadView.navigation.pendingThumbnailTargetPosition)
        verify(media0).onBecameVisible()
    }

    @Test
    fun testThumbnailTapIgnoresLockedFutureFile() {
        val media0 = mock(UploadMediaDetailFragment::class.java)
        val media1 = mock(UploadMediaDetailFragment::class.java)
        val media2 = mock(UploadMediaDetailFragment::class.java)
        val media1Presenter = mock(UploadMediaDetailsContract.UserActionListener::class.java)
        `when`(media1.presenter).thenReturn(media1Presenter)
        uploadView.uploadableFiles =
            mutableListOf(
                UploadableFile(File("one.jpg")),
                UploadableFile(File("two.jpg")),
                UploadableFile(File("three.jpg")),
            )
        uploadView.fragments = mutableListOf(media0, media1, media2)
        uploadView.currentSelectedPosition = 1
        uploadView.thumbnailsAdapter?.furthestReachedPosition = 1

        uploadView.navigation.onThumbnailClicked(2)

        org.mockito.Mockito.verifyNoInteractions(media1Presenter)
        Assert.assertNull(uploadView.navigation.pendingThumbnailTargetPosition)
    }

    @Test
    fun testMultipleFilesSelectedWhenSeveralFilesAreShared() {
        val files =
            listOf(
                UploadableFile(FakeSharedFilesProvider.uriFor("one.jpg"), File("one.jpg")),
                UploadableFile(FakeSharedFilesProvider.uriFor("two.jpg"), File("two.jpg")),
            )
        `when`(contributionController.handleExternalImagesPicked(activity, activity.intent))
            .thenReturn(ExternalImagesResult(files, 0))

        uploadView.input.receiveExternalSharedItems()

        Assert.assertTrue(uploadView.isMultipleFilesSelected)
    }

    @Test
    fun testMultipleFilesNotSelectedWhenOneFileIsShared() {
        val file = UploadableFile(FakeSharedFilesProvider.uriFor("one.jpg"), File("one.jpg"))
        `when`(contributionController.handleExternalImagesPicked(activity, activity.intent))
            .thenReturn(ExternalImagesResult(listOf(file), 0))

        uploadView.input.receiveExternalSharedItems()

        Assert.assertFalse(uploadView.isMultipleFilesSelected)
    }

    @Test
    fun storagePermissionResultBeforeMarshmallowIsIgnored() {
        val steps = mock(UploadStepSetup::class.java)
        Whitebox.setInternalState(uploadView, "steps", steps)

        activity.onRequestPermissionsResult(
            RequestCodes.STORAGE,
            arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
            intArrayOf(PackageManager.PERMISSION_GRANTED),
        )

        verify(steps, never()).receiveSharedItems()
    }

    @Test
    @Config(sdk = [23])
    fun nonStoragePermissionResultIsIgnored() {
        val steps = mock(UploadStepSetup::class.java)
        Whitebox.setInternalState(uploadView, "steps", steps)

        activity.onRequestPermissionsResult(
            9999,
            arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
            intArrayOf(PackageManager.PERMISSION_GRANTED),
        )

        verify(steps, never()).receiveSharedItems()
        Assert.assertFalse(activity.isFinishing)
    }

    @Test
    @Config(sdk = [23])
    fun grantedStoragePermissionForwardsToReceiveSharedItems() {
        val steps = mock(UploadStepSetup::class.java)
        Whitebox.setInternalState(uploadView, "steps", steps)

        activity.onRequestPermissionsResult(
            RequestCodes.STORAGE,
            arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
            intArrayOf(PackageManager.PERMISSION_GRANTED),
        )

        verify(steps).receiveSharedItems()
    }

    @Test
    @Config(sdk = [23])
    fun deniedStoragePermissionWithoutRationaleShowsDeniedDialogAndClosesOnOk() {
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        shadowOf(activity.packageManager)
            .setShouldShowRequestPermissionRationale(permission, false)

        activity.onRequestPermissionsResult(
            RequestCodes.STORAGE,
            arrayOf(permission),
            intArrayOf(PackageManager.PERMISSION_DENIED),
        )
        shadowOf(Looper.getMainLooper()).idle()

        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        Assert.assertEquals(
            activity.getString(R.string.storage_permissions_denied),
            shadowOf(dialog).title.toString(),
        )

        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        Assert.assertTrue(activity.isFinishing)
    }

    @Test
    @Config(sdk = [23])
    fun deniedStoragePermissionWithRationaleShowsRationaleDialogAndStaysOnScreen() {
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        shadowOf(activity.packageManager)
            .setShouldShowRequestPermissionRationale(permission, true)

        activity.onRequestPermissionsResult(
            RequestCodes.STORAGE,
            arrayOf(permission),
            intArrayOf(PackageManager.PERMISSION_DENIED),
        )
        shadowOf(Looper.getMainLooper()).idle()

        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        Assert.assertEquals(
            activity.getString(R.string.storage_permission_title),
            shadowOf(dialog).title.toString(),
        )

        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        Assert.assertFalse(activity.isFinishing)
    }
}
