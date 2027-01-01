package fr.free.nrw.commons.upload

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import fr.free.nrw.commons.OkHttpConnectionFactory
import fr.free.nrw.commons.TestCommonsApplication
import fr.free.nrw.commons.contributions.ContributionController
import fr.free.nrw.commons.createTestClient
import fr.free.nrw.commons.filepicker.UploadableFile
import fr.free.nrw.commons.upload.mediaDetails.UploadMediaDetailFragment
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.MockitoAnnotations
import org.powermock.reflect.Whitebox
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21], application = TestCommonsApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class UploadActivityStateRestorationTest {
    private lateinit var activity: UploadActivity
    private lateinit var uploadView: UploadActivityView

    @Mock
    private lateinit var presenter: UploadContract.UserActionListener

    @Mock
    private lateinit var contributionController: ContributionController

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        OkHttpConnectionFactory.CLIENT = createTestClient()
        val intent = Intent()
        val list = arrayListOf(UploadableFile(File("initial.jpg")))
        intent.putParcelableArrayListExtra(UploadActivity.EXTRA_FILES, list)
        activity = Robolectric.buildActivity(UploadActivity::class.java, intent).create().get()
        uploadView = Whitebox.getInternalState(activity, "uploadView")

        Whitebox.setInternalState(activity, "presenter", presenter)
        Whitebox.setInternalState(activity, "contributionController", contributionController)

        val config: Configuration = Configuration.Builder().build()
        WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext(), config)
    }

    @Test
    fun testCheckStoragePermissionsReusesRestoredSharedVideoWithoutReReadingIntent() {
        val convertedVideo =
            UploadableFile(Uri.parse("content://example/video.mp4"), File("converted.webm")).apply {
                convertsFromVideo = true
            }
        val savedMedia = mock(UploadMediaDetailFragment::class.java)
        val savedPages =
            mutableListOf<UploadBaseFragment>(
                savedMedia,
                mock(UploadBaseFragment::class.java),
                mock(UploadBaseFragment::class.java),
                mock(UploadBaseFragment::class.java),
            )
        activity.intent = Intent(Intent.ACTION_SEND)
        uploadView.uploadableFiles = mutableListOf(convertedVideo)
        uploadView.fragments = savedPages
        uploadView.isFragmentsSaved = true

        uploadView.input.checkStoragePermissions()

        verify(contributionController, never()).handleExternalImagesPicked(activity, activity.intent)
        val restoredFile = uploadView.uploadableFiles.single()
        Assert.assertEquals(listOf(convertedVideo), uploadView.uploadableFiles)
        Assert.assertEquals("converted.webm", restoredFile.file.name)
    }

    @Test
    fun testOnSaveInstanceStateSavesAndRestoresUploadableFiles() {
        val convertedVideo =
            UploadableFile(Uri.parse("content://example/video.mp4"), File("converted.webm")).apply {
                convertsFromVideo = true
            }
        uploadView.uploadableFiles = mutableListOf(convertedVideo)

        val outState = Bundle()
        val saveMethod = UploadActivity::class.java.getDeclaredMethod("onSaveInstanceState", Bundle::class.java)
        saveMethod.isAccessible = true
        saveMethod.invoke(activity, outState)

        uploadView.uploadableFiles = mutableListOf()
        activity.restoreSavedState(uploadView, outState)

        Assert.assertEquals(1, uploadView.uploadableFiles.size)
        val restoredFile = uploadView.uploadableFiles.single()
        Assert.assertEquals(convertedVideo.file.path, restoredFile.file.path)
        Assert.assertTrue(restoredFile.convertsFromVideo)
    }

    @Test
    fun testOnDestroyDismissesShowingProgressDialog() {
        activity.showProgress(true)
        Assert.assertTrue(uploadView.progressDialog!!.isShowing)

        val method = UploadActivity::class.java.getDeclaredMethod("onDestroy")
        method.isAccessible = true
        method.invoke(activity)

        Assert.assertFalse(uploadView.progressDialog!!.isShowing)
    }
}
